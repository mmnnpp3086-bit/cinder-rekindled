"""Ember Sight: geo model, body texture (128x128, 4 texels per px), glass, dot, glow, icon."""
import json, os, numpy as np
from PIL import Image, ImageDraw, ImageFilter
OUT='out/assets/cinder_arms'
for d in ('geo/item','textures/item/model','textures/item','models/item'): os.makedirs(f'{OUT}/{d}',exist_ok=True)
rng=np.random.default_rng(7)
TEX=128; D=4                          # texels per model pixel
PAL={'wood':[(92,58,34),(108,70,41),(126,83,49),(76,47,28)],
     'brass':[(150,112,48),(181,139,63),(209,170,88),(118,86,38)],
     'copper':[(146,84,56),(170,102,68),(122,68,47),(94,140,120)],
     'verdigris':[(82,128,110),(98,148,126),(68,108,96),(140,96,66)],
     'paper':[(176,146,92),(190,160,104),(202,174,120),(150,64,44)],'zinc':[(142,146,146),(158,162,160),(180,184,182),(120,122,124)],
     'leather':[(84,50,32),(96,58,37),(110,68,44),(70,42,28)],'wire':[(168,128,44)]*4,'wire2':[(62,82,74)]*4,
     'iron':[(74,72,72),(92,90,90),(110,108,106),(58,56,57)]}
img=np.zeros((TEX,TEX,4),np.uint8); cur=[0,0,0]
def patch(mat,w,h,shade):
    w=max(2,int(round(w*D))); h=max(2,int(round(h*D)))
    if cur[0]+w>TEX: cur[0]=0; cur[1]+=cur[2]; cur[2]=0
    x,y=cur[0],cur[1]; assert y+h<=TEX,'atlas full'
    p=np.array(PAL[mat],float)
    if mat=='wood':       # grain runs along the longer side
        n=h if w>=h else w
        idx=rng.choice([0,0,1,1,2,3],size=n); a=p[idx]
        a=np.repeat(a[:,None],w,1) if w>=h else np.repeat(a[None,:],h,0)
        a=a+rng.normal(0,2,(h,w,1))
    else:                 # 2x2 patches, worn edges
        idx=rng.choice([0,0,0,1,1,2 if mat in('copper','paper') else 3],size=((h+1)//2,(w+1)//2)); a=p[idx].repeat(2,0).repeat(2,1)[:h,:w].copy()
        if mat=='copper':
            m=rng.random(((h+1)//2,(w+1)//2)).repeat(2,0).repeat(2,1)[:h,:w]>.86; a[m]=p[3]
        if h>3 and w>3:
            a[0]=a[0]*.5+p[2 if mat!='copper' else 1]*.55; a[-1]*=.82
    a=np.clip(a*shade,0,255); img[y:y+h,x:x+w,:3]=a; img[y:y+h,x:x+w,3]=255
    cur[0]+=w; cur[2]=max(cur[2],h); return x,y,w,h
cubes=[]
def cube(o,s,mat,rot=None,piv=None):
    sx,sy,sz=s; uv={}
    for f,(w,h,sh) in {'north':(sx,sy,.92),'south':(sx,sy,1),'east':(sz,sy,.88),'west':(sz,sy,.88),'up':(sx,sz,1.1),'down':(sx,sz,.72)}.items():
        x,y,w,h=patch(mat,w,h,sh); uv[f]={'uv':[x,y],'uv_size':[w,h]}
        if f in('up','down'): uv[f]={'uv':[x+w,y+h],'uv_size':[-w,-h]}
    c={'origin':[round(v,4) for v in o],'size':list(s),'uv':uv}
    if rot: c['rotation']=rot; c['pivot']=piv
    cubes.append(c)
# base: walnut block on a copper clamp
cube([-.55,-1.1,-1.5],[1.1,1.0,3.2],'copper')
cube([-1.1,-.15,-2.3],[2.2,.5,4.7],'wood')
for z in(-1.0,1.5): cube([-1.2,-.22,z],[2.4,.66,.4],'copper')
# frameless pane (straight sides, rounded top corners, leans back 16 deg, drawn by EmberSightRenderer): only a low brass clamp with two screws grips its lower edge
CY,GZ,HW,HH,CR=2.3,-1.75,1.35,1.5,.6      # centre, plane, half width/height, corner radius
cube([-1.0,.35,GZ-.3],[2.0,.7,.22],'brass'); cube([-1.0,.35,GZ+.08],[2.0,.7,.22],'brass'); cube([-1.0,.3,GZ-.3],[2.0,.3,.6],'brass')
for x in(-.8,.55): cube([x,.62,GZ+.3],[.25,.25,.1],'iron')
# ember tube sockets, low in front of the pane
cube([-.3,.35,-1.05],[.6,.5,.25],'copper'); cube([-.3,.35,.1],[.6,.5,.25],'copper')
# flat pack battery lying crosswise at the back, leather strap, two contact tongues
cube([-1.0,.35,.65],[2.0,.62,1.35],'paper'); cube([-1.02,.36,1.62],[2.04,.63,.4],'zinc')
cube([-.2,.33,.6],[.4,.7,1.47],'leather')
cube([-.75,.97,.75],[.3,.12,.55],'brass'); cube([.45,.97,.75],[.3,.12,.55],'brass')
# toggle switch on a small side plate
cube([1.1,-.35,-.45],[.18,.85,.85],'iron'); cube([1.28,-.08,-.18],[.22,.32,.32],'brass'); cube([1.45,.0,-.1],[.62,.16,.16],'zinc',[0,0,-28],[1.45,.08,-.02]); 
# cloth-covered wires: battery to switch, switch to tube
cube([.95,.62,.45],[.12,.12,.4],'wire'); cube([.95,.42,.33],[.12,.32,.12],'wire'); cube([.95,.42,-.3],[.12,.12,.7],'wire'); cube([.3,.42,-.3],[.7,.12,.12],'wire')
cube([-.7,.62,.4],[.12,.12,.4],'wire2'); cube([-.7,.42,.28],[.12,.32,.12],'wire2'); cube([-.7,.42,.18],[.45,.12,.12],'wire2')
geo={'format_version':'1.12.0','minecraft:geometry':[{'description':{'identifier':'geometry.ember_sight','texture_width':TEX,'texture_height':TEX,'visible_bounds_width':2,'visible_bounds_height':2,'visible_bounds_offset':[0,0,0]},'bones':[{'name':'sight','pivot':[0,0,0],'cubes':cubes}]}]}
json.dump(geo,open(f'{OUT}/geo/item/ember_sight.geo.json','w'),indent=1)
Image.fromarray(img).save(f'{OUT}/textures/item/model/ember_sight.png')
# glass 256 (square of half edge HH around the centre): faint warm-green tint, rim light, smudges, two hairline scratches
N=256; y,x=np.mgrid[0:N,0:N]; u=(x+.5)/N*2-1; v=(y+.5)/N*2-1
X=np.abs(u)*HH; Yt=-v*HH; qx=X-(HW-CR); qy=Yt-(HH-CR)                       # distance to the pane edge, negative inside
sd=np.where((qx>0)&(qy>0),np.hypot(qx,qy)-CR,np.maximum(X-HW,np.abs(Yt)-HH))
al=np.full((N,N),15.); al+=70*np.clip(1+sd/.13,0,1)**2
streak=np.exp(-((u+v+.75)/.16)**2)+.6*np.exp(-((u+v+.35)/.06)**2); al+=20*streak
sm=np.array(Image.fromarray((rng.random((10,10))*255).astype(np.uint8)).resize((N,N),Image.BICUBIC),float)/255; al+=9*np.clip(sm-.55,0,1)*2
sc=Image.new('L',(N*2,N*2)); d=ImageDraw.Draw(sc); d.line([(330,120),(400,205)],fill=120,width=2); d.line([(120,330),(150,392)],fill=90,width=2); al+=np.array(sc.resize((N,N),Image.LANCZOS),float)*.35
al[sd>.03]=0
g=np.zeros((N,N,4),np.uint8); g[...,:3]=(214,232,214); g[streak>.3,:3]=(255,248,228); g[...,3]=np.clip(al,0,120)
Image.fromarray(g).save(f'{OUT}/textures/item/model/ember_sight_glass.png')
# dot 256: core radius .14 of the quad, soft halo
q=np.hypot(u,v); core=np.clip((.145-q)/.07,0,1); core=core*core*(3-2*core); halo=.42*np.exp(-(q/.2)**2)+.13*np.exp(-(q/.48)**2); halo*=np.clip((1-q)/.25,0,1)
a=np.clip(core*.95+(1-core)*halo,0,1); hot=np.clip(1-q/.1,0,1)[...,None]
rgb=np.array([255,54,22.])*(1-hot*.75)+np.array([255,186,140.])*hot*.75
Image.fromarray(np.dstack([rgb,a*255]).astype(np.uint8)).save(f'{OUT}/textures/item/model/ember_sight_dot.png')
# glowing tube 32x16: hot filament in amber glass
yy,xx=np.mgrid[0:16,0:32]; f=np.exp(-((yy-7.5+1.3*np.sin(xx*1.1))/1.6)**2)[...,None]; c=np.array([196,74,22.])*(1-f)+np.array([255,214,132.])*f
Image.fromarray(np.dstack([c,150+105*f[...,0]]).astype(np.uint8)).save(f'{OUT}/textures/item/model/ember_sight_tube.png')
# icon 16x16
P={'.':(0,0,0,0),'k':(58,40,24,255),'b':(181,139,63,255),'B':(222,184,102,255),'d':(118,86,38,255),'g':(196,220,204,120),'r':(255,70,36,255),'h':(255,170,140,170),'s':(238,250,242,190),'w':(88,57,34,255),'W':(66,42,26,255),'c':(170,102,68,255),'v':(94,140,120,255),'o':(255,176,84,255)}
rows=['................','....gggggggg....','...ggsggggggg...','...gsgggggggg...','...sggghhgggg...','...ggghrrhggg...','...ggghrrhgsg...','...gggghhgsgg...','...ggggggsggg...','...bBBBBBBBBd...','...bbbbbbbbdd...','..v.cwwwoowwc.k.','.vvvcWwwwwwWcbb.','..v.cWWWWWWWc.k.','......cccc......','................']
assert all(len(r)==16 for r in rows),[len(r) for r in rows]
ic=Image.new('RGBA',(16,16)); ic.putdata([P[c] for r in rows for c in r]); ic.save(f'{OUT}/textures/item/ember_sight_modifier.png')
json.dump({'parent':'minecraft:item/generated','textures':{'layer0':'cinder_arms:item/ember_sight_modifier'}},open(f'{OUT}/models/item/ember_sight_modifier.json','w'),indent=2)
print(len(cubes),'cubes, atlas rows used',cur[1]+cur[2])
