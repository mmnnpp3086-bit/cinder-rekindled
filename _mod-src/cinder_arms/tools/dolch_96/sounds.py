import subprocess as s,re,sys
from concurrent.futures import ThreadPoolExecutor as T
H,G=sys.argv[1:]
def mean(f,af='',):
    o=s.run(['ffmpeg','-hide_banner','-i',f,'-af',af+'volumedetect','-f','null','-'],capture_output=True,text=True).stderr
    return float(re.search(r'mean_volume: (\S+)',o)[1]),float(re.search(r'max_volume: (\S+)',o)[1])
M='aformat=channel_layouts=mono,'
tiers=[(9,'0'),(8,'5'),(7,'20'),(6,'50'),(5,'100'),(4,'200'),(3,'350'),(2,'500'),(1,'1000'),(9,'self')]
def go(x):
    i,t=x
    c=mean(f'{H}/c{i}.mp3',M); r=mean(f'{G}/conversion_{t}.ogg'); want=mean(f'{H}/d{i}.mp3',M)[0]+r[0]-c[0]
    g=r[0]-c[0]; out=f'{G}/dolch_96_{t}.ogg'
    for _ in range(4):   # Limiter nimmt etwas weg: nachregeln
        s.run(['ffmpeg','-v','error','-y','-i',f'{H}/d{i}.mp3','-map_metadata','-1','-af',f'{M}volume={g:.2f}dB,alimiter=limit=0.98:level=false:attack=1:release=50','-ar','48000','-c:a','libvorbis','-q:a','5',out],check=True)
        m=mean(out)
        if abs(m[0]-want)<.3: break
        g=min(g+want-m[0],14)
    return f'{t}: gain {g:.1f} mean {m[0]} (want {want:.1f}) max {m[1]} ref {r}'
with T(6) as e:
    for l in e.map(go,tiers): print(l)
