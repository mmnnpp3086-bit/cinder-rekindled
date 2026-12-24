"""Can (Energy-Drink-Silencer): erzeugt Geo, Textur und Icon nach out/assets/cinder_arms. Mündung bei z=0, Dose nach -z, Länge 11 px wie Iron's Suppressor."""
import json, os, numpy as np
from PIL import Image
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'out/assets/cinder_arms')
T=np.tan(np.pi/8)
def build(name, cans, D):
    """cans: x-Mitten; D: Durchmesser der Dose (flach zu flach)"""
    N=256; img=np.zeros((N,N,4),np.uint8); cur=[0,0,0]; cache={}; cubes=[]; rng=np.random.default_rng(7)
    def alloc(w,h):
        if cur[0]+w>N: cur[0]=0; cur[1]+=cur[2]; cur[2]=0
        r=(cur[0],cur[1]); cur[0]+=w; cur[2]=max(cur[2],h); assert cur[1]+h<=N; return r
    # Farbe aus Winkel a (0 oben) und Position z: schlichtes Blau, ein schräges Metallband, dünne Metalllinie
    BLUE=np.array([28,62,150.]); SILVER=np.array([190,197,206.]); STEEL=np.array([84,88,96.])
    def sheen(a): return 1+.13*np.cos(2*(a-.5))+.05*np.cos(5*a+1)
    def paint(kind,a,z):
        if kind=='body':
            d=z+5.75-1.5*np.cos(a-.6); c=np.where((np.abs(d)<1.45)[...,None],SILVER,BLUE)
            c=np.where((np.abs(d-2.15)<.24)[...,None],SILVER*.97,c)
        elif kind=='steel': c=np.broadcast_to(STEEL,a.shape+(3,))
        elif kind=='bright': c=np.broadcast_to(SILVER*1.1,a.shape+(3,))
        else: c=np.broadcast_to(SILVER*.9,a.shape+(3,))
        return c*sheen(a)[...,None]*(1+rng.uniform(-.025,.025,a.shape))[...,None]
    def ring(key,cx,d,z0,z1,kind):
        """achteckiger Ring: vier gedrehte Boxen, nur Mantelflächen"""
        s=d*T; w,h=5,max(1,round((z1-z0)*3))
        for i in range(4):
            faces={}
            for f in('up','down'):
                k=(key,i,f)
                if k not in cache:
                    u,v=alloc(w,h); cache[k]=(u,v)
                    U,V=np.meshgrid((np.arange(w)+.5)/w-.5,(np.arange(h)+.5)/h)
                    # up: u=0 bei x=-s/2 (Bildschirmkoordinaten), v=0 bei z1; down: v=0 bei z0
                    # beide Flächen: u=0 bei Bildschirm-x=+s/2; Winkel im Uhrzeigersinn ab oben, GeckoLib dreht +z gegen den Uhrzeigersinn
                    a=-i*np.pi/4+(-np.arctan(U*2*T) if f=='up' else np.pi+np.arctan(U*2*T)); z=z1+(z0-z1)*V if f=='up' else z0+(z1-z0)*V
                    img[v:v+h,u:u+w]=np.dstack([paint(kind,a,z).clip(0,255),np.full((h,w),255)])
                faces[f]={'uv':list(cache[k]),'uv_size':[w,h]}
            cubes.append({'origin':[round(cx-s/2,4),round(-d/2,4),z0],'size':[round(s,4),round(d,4),round(z1-z0,4)],'pivot':[cx,0,0],'rotation':[0,0,45*i],'uv':faces})
    def disc(key,cx,d,z,face,paintf,k=8):
        n=max(8,round(d*k)); 
        if key not in cache:
            u,v=alloc(n,n); cache[key]=(u,v); c=(np.arange(n)+.5)/n*d-d/2; X,Y=np.meshgrid(c,-c)
            o=np.maximum(np.maximum(abs(X),abs(Y)),(abs(X)+abs(Y))/2**.5)*2/d      # 1 am Achteckrand
            img[v:v+n,u:u+n]=np.dstack([paintf(X/d*2,Y/d*2,o).clip(0,255),np.where(o<=1.0,255,0)])
        cubes.append({'origin':[round(cx-d/2,4),round(-d/2,4),z],'size':[round(d,4),round(d,4),0],'uv':{face:{'uv':list(cache[key]),'uv_size':[n,n]}}})
    def flat(c,sh=1.): return lambda X,Y,o: np.broadcast_to(np.array(c)*sh,X.shape+(3,))*(1+.05*Y[...,None])
    def lid(X,Y,o):
        r=np.hypot(X,Y); c=np.broadcast_to(SILVER,X.shape+(3,))*(1+.07*Y+.05*X)[...,None]
        c=np.where((o>.84)[...,None],SILVER*1.18,c); c=np.where(((o>.72)&(o<=.84))[...,None],SILVER*.62,c)
        c=np.where((r<.36)[...,None],SILVER*.7,c); return np.where((r<.29)[...,None],np.array([16,17,20.]),c)
    q=D/4
    for cx in cans:
        ring('collar',cx,2.5*min(1,q*1.15),-1.0,0.0,'steel'); disc('collarback',cx,2.5*min(1,q*1.15),0.0,'south',flat(STEEL,.9))
        ring('foot',cx,3.3*q,-1.25,-.8,'silver'); disc('footback',cx,3.3*q,-.8,'south',flat(SILVER,.85))
        ring('foot2',cx,3.72*q,-1.6,-1.25,'silver'); disc('foot2back',cx,3.72*q,-1.25,'south',flat(SILVER,.95))
        ring('body',cx,D,-10.0,-1.6,'body'); disc('bodyback',cx,D,-1.6,'south',flat(SILVER,1.0)); disc('bodyfront',cx,D,-10.0,'north',flat(SILVER,1.0))
        ring('sh1',cx,3.66*q,-10.35,-10.0,'silver'); disc('sh1f',cx,3.66*q,-10.35,'north',flat(SILVER,.95))
        ring('neck',cx,3.15*q,-10.85,-10.35,'silver')
        ring('rim',cx,3.45*q,-11.15,-10.85,'bright'); disc('rimback',cx,3.45*q,-10.85,'south',flat(SILVER,.8)); disc('lid',cx,3.45*q,-11.15,'north',lid)
        # Lasche über dem Loch
        u,v=cache.get('tab') or cache.setdefault('tab',alloc(6,6)); t=np.tile(SILVER*.86,(6,6,1)); t[0]*=1.12; t[1:3,2:4]=SILVER*.4
        img[v:v+6,u:u+6]=np.dstack([t.clip(0,255),np.full((6,6),255)]); w=.95*q
        cubes.append({'origin':[round(cx-w/2,4),round(.58*q,4),-11.27],'size':[round(w,4),round(.72*q,4),.12],'uv':{**{f:{'uv':[u,v+4],'uv_size':[6,1]} for f in('up','down','east','west')},'north':{'uv':[u,v],'uv_size':[6,6]}}})
    geo={'format_version':'1.21.0','minecraft:geometry':[{'description':{'identifier':'geometry.'+name,'texture_width':N,'texture_height':N,'visible_bounds_width':2,'visible_bounds_height':1.5,'visible_bounds_offset':[0,.25,0]},'bones':[{'name':'bb_main','pivot':[0,0,0],'cubes':cubes}]}]}
    for d in('geo/item','textures/item/model','models/item'): os.makedirs(f'{OUT}/{d}',exist_ok=True)
    json.dump(geo,open(f'{OUT}/geo/item/{name}.geo.json','w'),separators=(',',':')); Image.fromarray(img).save(f'{OUT}/textures/item/model/{name}.png'); print(name,len(cubes),'cubes, v',cur[1]+cur[2])
build('can_suppressor',[0],4.1)
build('can_suppressor_gallup',[1.42,-1.42],2.8)      # eine Dose pro Lauf
P={'.':(0,0,0,0),'k':(38,42,52,255),'w':(232,237,242,255),'s':(190,197,206,255),'d':(132,140,152,255),'b':(34,74,176,255),'B':(24,52,128,255),'l':(74,120,220,255),'o':(16,17,20,255)}
rows=['................',
      '.....wwwwss.....',
      '....wsoossdd....',
      '....ddddddkk....',
      '....wwsssddd....',
      '...wlbbbbbbBd...',
      '...lbbbbbbbBB...',
      '...lbbbbbbwsd...',
      '...lbbbbwssdd...',
      '...lbbwwsssdB...',
      '...wwwssssbBB...',
      '...wwsssbbbBB...',
      '...wsbbbbbbBB...',
      '...dlbbbbbbBk...',
      '....dssssddk....',
      '.....kkkkkk.....']
assert all(len(r)==16 for r in rows)
Image.fromarray(np.array([[P[c] for c in r] for r in rows],np.uint8)).save(f'{OUT}/textures/item/can_suppressor_modifier.png')
open(f'{OUT}/models/item/can_suppressor_modifier.json','w').write('{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "cinder_arms:item/can_suppressor_modifier"\n  }\n}\n')
