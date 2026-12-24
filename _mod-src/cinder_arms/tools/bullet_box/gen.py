"""Bullet Box (Iron's Artifice) as a brown leather cartridge pouch: writes model override + texture into pc/assets.
Run: python3 gen.py  (needs numpy, pillow), then prev.py for the preview."""
import json, os, numpy as np
from PIL import Image
D=os.path.dirname(os.path.abspath(__file__)); A=D+'/pc/assets'
PX=4; W=256
rng=np.random.default_rng(11)
TAN=(172,84,42); FLAP=(188,103,54); EDGE=(88,44,27); THREAD=(222,178,104); STEEL=(188,190,194)
def noise(h,w,a):
    n=rng.normal(0,1,(h,w)); b=rng.normal(0,1,(h//4+2,w//4+2)); b=np.asarray(Image.fromarray(b.astype('float32')).resize((w,h),Image.BILINEAR))
    return (n*.35+b)*a
def leather(col,h,w,amp=5,edge=.86,grad=.14):
    im=np.ones((h,w,3))*np.array(col,float); im*=(1+noise(h,w,amp)/100)[...,None]
    for _ in range(h*w//260):                            # dark scuffs
        y,x=rng.integers(0,h),rng.integers(0,w); im[y,x:x+int(rng.integers(1,4))]*=.84
    im*=(1+grad/2-grad*np.linspace(0,1,h))[:,None,None]
    if min(h,w)>4:
        for s in (np.s_[0],np.s_[-1],np.s_[:,0],np.s_[:,-1]): im[s]*=edge
    return im
def body(f,h,w): return leather(TAN,h,w)
def bulge(f,h,w): return leather(tuple(c*1.05 for c in TAN),h,w,edge=.93)
def dark(f,h,w): return leather(EDGE,h,w,4,1)
def welt(f,h,w):                                         # sewn seam: dark cut edge, light thread
    if f not in('north','south'): return dark(f,h,w)
    im=leather(tuple(c*.88 for c in TAN),h,w,edge=1)
    for s in (np.s_[0],np.s_[-1],np.s_[:,0],np.s_[:,-1]): im[s]=EDGE
    for x in range(1,w-1):
        im[h-2,x]=THREAD if x%3 else np.array(EDGE)
    for y in range(1,h-1):
        for x in (1,w-2): im[y,x]=THREAD if y%3 else np.array(EDGE)
    return im
FX0,FX1,FT=2.5,13.5,9.1                                  # flap front: one picture, cut into columns along a curve
def bottom(x): t=abs((x-8)/5.5); return round((4.9+3.1*t**2.6)*PX)/PX
FW,FH=round((FX1-FX0)*PX),round((FT-4.9)*PX)
FL=leather(FLAP,FH,FW,edge=1,grad=.2)
for p in range(FW):
    e=round((FT-bottom(FX0+(p//2+.5)*2/PX))*PX); FL[e-1,p]=np.array(EDGE)*1.15; FL[e-2,p]*=.88
FL[:,0]*=.75; FL[:,-1]*=.75
cy,cx=FH-7,FW//2                                         # small sewn square
for k in range(-3,3):
    for y,x in ((cy-3,cx+k),(cy+2,cx+k),(cy+k,cx-3),(cy+k,cx+2)): FL[y,x]=THREAD if k%2 else np.array(FLAP)*.6
def cut(x0):
    p=round((x0-FX0)*PX)
    def m(f,h,w):
        if f=='north': return FL[:h,FW-p-w:FW-p].copy()  # north face is seen mirrored in x
        return leather(FLAP if f=='up' else tuple(c*1.25 for c in EDGE),h,w,4,1)
    return m
def flap(f,h,w): return leather(FLAP if f in('up','south','north') else tuple(c*1.25 for c in EDGE),h,w,edge=.94,grad=.05)
def strap(f,h,w):
    if f!='north': return dark(f,h,w)
    im=leather(tuple(c*.97 for c in FLAP),h,w,grad=.05,edge=1); im[:,0]=im[:,-1]=np.array(EDGE)*1.1
    if h>6: im[1:3,w//2-1]=EDGE                          # slit above the stud
    else: im[-1]=np.array(EDGE)*1.1
    return im
def loop(f,h,w): return leather(tuple(c*.8 for c in FLAP),h,w,edge=.6) if f=='south' else dark(f,h,w)
def stud(f,h,w):
    im=np.ones((h,w,3))*np.array(STEEL,float); im[0]*=1.2; im[-1]*=.7; im[:,-1]*=.85
    return im
E=[]
def box(a,b,mat,faces='north south east west up down'): E.append((a,b,mat,faces.split()))
box((2.25,.8,9.75),(13.75,8.9,10.5),welt)                                    # back with the sewn seam
box((3,1.55,6.25),(13,8.75,9.75),body,'north east west up down')             # pouch
box((3.4,1.95,5.65),(12.6,8.6,6.25),bulge,'north east west up down')         # softer front edge
n=round((FX1-FX0)*2); cols=[(FX0+i*.5,bottom(FX0+i*.5+.25)) for i in range(n)]
i=0
while i<n:                                                                   # curved flap front
    j=i
    while j<n and cols[j][1]==cols[i][1]: j+=1
    box((cols[i][0],cols[i][1],5.15),(FX0+j*.5,FT,5.65),cut(cols[i][0])); i=j
box((2.5,8.6,5.4),(13.5,9.35,10.75),flap)                                    # flap over the top, rounded in steps
box((2.5,9.35,6),(13.5,9.65,10.2),flap,'north south east west up')
box((2.5,5.5,10.5),(13.5,8.6,10.75),flap,'south east west down')             # sewn to the back
box((7.1,2.5,5.3),(8.9,5.75,5.65),strap,'north east west down')              # closing tab with stud
box((7.35,2,5.3),(8.65,2.5,5.65),strap,'north east west down')
box((7.45,3.3,4.85),(8.55,4.4,5.3),stud,'north east west up down')
box((7.75,3.6,4.7),(8.25,4.1,4.85),stud,'north east west up down')
for x in (4.25,10): box((x,2.75,10.75),(x+1.75,8,11.2),loop,'north south east west up down')  # belt loops
# ---- pack + write
def dims(a,b,f):
    dx,dy,dz=(b[i]-a[i] for i in range(3))
    w,h={'north':(dx,dy),'south':(dx,dy),'east':(dz,dy),'west':(dz,dy),'up':(dx,dz),'down':(dx,dz)}[f]
    return max(1,round(w*PX)),max(1,round(h*PX))
tiles=[(i,f,*dims(a,b,f)) for i,(a,b,m,fs) in enumerate(E) for f in fs]
tiles.sort(key=lambda t:(-t[3],-t[2])); tex=np.zeros((W,W,3)); tex[:]=TAN; x=y=rowh=0; uv={}
for i,f,w,h in tiles:
    if x+w>W: x=0;y+=rowh;rowh=0
    assert y+h<=W,'texture full'
    tex[y:y+h,x:x+w]=E[i][2](f,h,w); uv[i,f]=[round(v*16/W,4) for v in (x,y,x+w,y+h)]; x+=w; rowh=max(rowh,h)
print('used rows',y+rowh,'elements',len(E))
r=lambda t:[round(v,3) for v in t]
els=[{'from':r(a),'to':r(b),'faces':{f:{'uv':uv[i,f],'texture':'#0'} for f in fs}} for i,(a,b,m,fs) in enumerate(E)]
hand={'rotation':[4,196,0],'translation':[0,5,0],'scale':[.45]*3}; third={'rotation':[10,185,0],'translation':[0,3,0],'scale':[.5]*3}
model={'gui_light':'side','textures':{'0':'cinder_arms:item/bullet_box','particle':'cinder_arms:item/bullet_box'},'elements':els,
 'display':{'gui':{'rotation':[20,207,0],'translation':[0,2.6,0],'scale':[1.14]*3},'fixed':{'translation':[0,1.8,0],'scale':[.95]*3},
  'ground':{'translation':[0,2.5,0],'scale':[.5]*3},'head':{'translation':[0,10,0]},
  'firstperson_righthand':hand,'firstperson_lefthand':hand,'thirdperson_righthand':third,'thirdperson_lefthand':third}}
m,t=A+'/irons_artifice/models/item/',A+'/cinder_arms/textures/item/'
os.makedirs(m,exist_ok=True); os.makedirs(t,exist_ok=True)
json.dump(model,open(m+'bullet_box.json','w'),indent=1)
Image.fromarray(np.clip(tex,0,255).astype('uint8')).save(t+'bullet_box.png')
