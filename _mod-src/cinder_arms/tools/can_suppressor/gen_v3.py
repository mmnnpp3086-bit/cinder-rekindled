"""Can (Energy-Drink-Silencer), Version 2: eckige Dose mit Logo. Erzeugt Geo, Texturen und Icon nach out/assets/cinder_arms.
Mündung bei z=0, Dose nach -z. Maße in Modell-Pixeln."""
import json, os, numpy as np
from PIL import Image
OUT=os.path.join(os.path.dirname(os.path.abspath(__file__)),'out/assets/cinder_arms')
K=6                                                             # Texel pro Pixel
BLUE,SILVER,STEEL=np.array([28,62,150.]),np.array([192,199,208.]),np.array([84,88,96.])
INK={'R':(206,28,34),'r':(146,16,26),'o':(214,140,14),'y':(250,200,30),'Y':(255,232,120)}
def logo(sun,wing,at):
    """gelber Kreis mit zwei roten Flügeln, aufrecht; wing = rechter Flügel ab Zeile at, links gespiegelt"""
    n,w=len(sun),len(wing[0]); g=[['.']*(n+2*w) for _ in range(n)]
    for y,row in enumerate(sun): g[y][w:w+n]=row
    for y,row in enumerate(wing): g[at+y][w+n:]=row; g[at+y][:w]=row[::-1]
    return np.array([[(*INK[c],255) if c!='.' else (0,0,0,0) for c in row] for row in g],float)
BIG=logo(['..oooo..','.oyyyyo.','oyYYyyyo','oyYyyyyo','oyyyyyyo','oyyyyyyo','.oyyyyo.','..oooo..'],['...RR','.RRRR','RRRRR','RRRRr','RRRR.','RRr..','R....'],0)
SMALL=logo(['.oooo.','oyYyyo','oYyyyo','oyyyyo','oyyyyo','.oooo.'],['..RR','.RRR','RRRr','RRR.','RR..'],0)
def label(w,h):
    """weißes Feld mit angedeuteter Zutatenliste: Überschrift, Textzeilen, kleine Nährwerttabelle, Strichcode"""
    rng=np.random.default_rng(3); t=np.zeros((h,w,4)); t[...]=(240,242,240,255); ink=(70,76,92,255); soft=(128,134,148,255)
    t[0]=t[-1]=(206,211,216,255); t[:,0]=t[:,-1]=(206,211,216,255)
    t[2:4,2:2+int(w*.55)]=(28,62,150,255)
    y,table=6,h-11
    while y<table-1:
        x,end=2,(w-2 if y+2<table-1 else w-2-int(w*.35))
        while x<end:
            n=int(rng.integers(2,5)); t[y,x:min(x+n,end)]=ink if rng.random()<.6 else soft; x+=n+1
        y+=2
    for k in range(3): t[table+k*2,2:2+int(w*.4)]=soft; t[table+k*2,w-4:w-2]=ink
    t[h-4:h-2,2:w-2:2]=ink; return t
F0,F1=-8.7,-1.1                                                 # Dosenkörper
def build(name,cans,D):
    N=128; img=np.zeros((N,N,4),np.uint8); cur=[0,0,0]; cache={}; cubes=[]; rng=np.random.default_rng(7); q=D/3.4
    def store(key,rgb):
        if key not in cache:
            h,w=rgb.shape[:2]
            if cur[0]+w>N: cur[0]=0; cur[1]+=cur[2]; cur[2]=0
            u,v=cur[0],cur[1]; cur[0]+=w; cur[2]=max(cur[2],h); assert v+h<=N
            img[v:v+h,u:u+w,:3]=(rgb*(1+rng.uniform(-.02,.02,(h,w,1)))).clip(0,255); img[v:v+h,u:u+w,3]=255; cache[key]=(u,v,w,h)
        u,v,w,h=cache[key]; return {'uv':[u,v],'uv_size':[w,h]}
    def plain(c,w,h): # flaches Blech mit heller oberer und dunkler unterer Kante
        t=np.tile(np.asarray(c,float),(h,w,1)); t[0]*=1.1; t[-1]*=.88; return t
    def side(kind,deco=None,flip=False):
        """Mantelfläche, Zeile = Umfang (oben = Dosenoberkante), Spalte = Länge; schräges Metallfeld auf Blau, Logo um 90 Grad gedreht (Deckel = oben)"""
        w,h=round((F1-F0)*K),round(D*K); X,Y=np.meshgrid(np.arange(w)+.5-w/2,np.arange(h)+.5-h/2)
        o={'side':0,'top':-round(.42*h/2),'bottom':round(.42*h/2)}[kind]; d=X+(.42*Y if kind=='side' else o)
        t=np.where((np.abs(d)<8.5)[...,None],SILVER,BLUE)
        t=t*(1+.10*np.exp(-((Y+h*.28)/(h*.12))**2))[...,None]; t[0]*=1.12; t[-1]*=.86
        
        if flip: t=t[:,::-1].copy()
        if deco is not None: # Aufdruck aufrecht, wenn die Dose steht: Deckel ist Spalte 0, bei flip die letzte
            g=np.rot90(deco,-1 if flip else 1); lh,lw=g.shape[:2]; y,x=(h-lh)//2,(w-lw)//2; a=g[...,3:]/255; t[y:y+lh,x:x+lw]=t[y:y+lh,x:x+lw]*(1-a)+g[...,:3]*a
        return t
    def box(cx,s,z0,z1,faces): cubes.append({'origin':[round(cx-s/2,4),round(-s/2,4),z0],'size':[round(s,4),round(s,4),round(z1-z0,4)],'uv':faces})
    def step(key,cx,s,z0,z1,c,north=None):
        n=max(2,round(s*K)); l=max(2,round((z1-z0)*K)); f=lambda k,w,h,m=1: store((key,k),plain(c*m,w,h))
        box(cx,s,z0,z1,{**{k:f('s',l,n) for k in('east','west')},**{k:f('t',n,l) for k in('up','down')},'south':f('b',n,n,.95),'north':store((key,'n'),north(n)) if north else f('b',n,n,.95)})
    def lid(n):
        X,Y=np.meshgrid(np.arange(n)+.5-n/2,np.arange(n)+.5-n/2); o=np.maximum(abs(X),abs(Y))/n*2; t=np.tile(SILVER*.96,(n,n,1))
        t=np.where((o>.84)[...,None],SILVER*1.2,t); t=np.where(((o>.68)&(o<=.84))[...,None],SILVER*.62,t)
        r=np.maximum(abs(X),abs(Y)); t=np.where((r<n*.2)[...,None],SILVER*.68,t); return np.where((r<n*.135)[...,None],np.array([16,17,20.]),t)
    for cx in cans:
        step('collar',cx,2.2*q,-.8,0.0,STEEL); step('foot',cx,2.7*q,F1,-.6,SILVER*.9)
        # Seiten: u läuft entlang z; oben/unten ist die Textur um 90° gedreht (u=Breite, v=Länge)
        L=side('side',BIG if D>3 else SMALL); I=side('side',label(round(D*K)-4,34),True); t,b=np.rot90(side('top')),np.rot90(side('bottom'),-1); n=round(D*K); cap=plain(SILVER,n,n)
        box(cx,D,F0,F1,{'west':store('w',L),'east':store('e',I),'up':store('u',t),'down':store('d',b),'north':store('c',cap),'south':store('c',cap)})
        step('shoulder',cx,3.0*q,-9.0,F0,SILVER*.92); step('neck',cx,2.6*q,-9.2,-9.0,SILVER*.6); step('rim',cx,2.8*q,-9.5,-9.2,SILVER*1.12,lid)
        w=.8*q; m=plain(SILVER*1.05,4,4); m[1,1:3]=SILVER*.4
        tab=store('tab',m); cubes.append({'origin':[round(cx-w/2,4),round(.34*q,4),-9.62],'size':[round(w,4),round(.62*q,4),.12],'uv':{k:tab for k in('north','up','down','east','west')}})
    geo={'format_version':'1.21.0','minecraft:geometry':[{'description':{'identifier':'geometry.'+name,'texture_width':N,'texture_height':N,'visible_bounds_width':2,'visible_bounds_height':1.5,'visible_bounds_offset':[0,.25,0]},'bones':[{'name':'bb_main','pivot':[0,0,0],'cubes':cubes}]}]}
    for d in('geo/item','textures/item/model','models/item'): os.makedirs(f'{OUT}/{d}',exist_ok=True)
    json.dump(geo,open(f'{OUT}/geo/item/{name}.geo.json','w'),separators=(',',':')); Image.fromarray(img).save(f'{OUT}/textures/item/model/{name}.png'); print(name,len(cubes),'cubes, v',cur[1]+cur[2])
build('can_suppressor',[0],3.4)
build('can_suppressor_gallup',[1.25,-1.25],2.4)                 # eine Dose pro Lauf
P={'.':(0,0,0,0),'k':(38,42,52,255),'w':(232,237,242,255),'s':(192,199,208,255),'d':(132,140,152,255),'b':(34,74,176,255),'B':(24,52,128,255),'o':(16,17,20,255),'r':(206,28,34,255),'R':(146,16,26,255),'y':(250,200,30,255),'Y':(255,232,120,255),'a':(214,140,14,255)}
rows=['................',
      '....wwwwssdd....',
      '....wsoossdk....',
      '...wwwwsssddd...',
      '..wbbbbbbbbbBB..',
      '..wbbbbbbbbwwd..',
      '..wbbbbwwwwssd..',
      '..wrrwsssssRRd..',
      '..wrrrYyyarrRd..',
      '..wsrrYyyarrsd..',
      '..wssryyyarssd..',
      '..wwssaaaasbBB..',
      '..wsssbbbbbbBB..',
      '..wbbbbbbbbbBB..',
      '...dssssssddk...',
      '....kkkkkkkk....']
assert all(len(r)==16 for r in rows) and len(rows)==16
Image.fromarray(np.array([[P[c] for c in r] for r in rows],np.uint8)).save(f'{OUT}/textures/item/can_suppressor_modifier.png')
open(f'{OUT}/models/item/can_suppressor_modifier.json','w').write('{\n  "parent": "minecraft:item/generated",\n  "textures": {\n    "layer0": "cinder_arms:item/can_suppressor_modifier"\n  }\n}\n')
