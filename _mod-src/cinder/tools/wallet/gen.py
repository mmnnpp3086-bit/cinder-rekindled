"""Wallet: writes the item model JSON + texture. Run: python3 gen.py  (needs numpy, pillow)"""
import json, os, numpy as np
from PIL import Image
D=os.path.dirname(os.path.abspath(__file__)); A=D+'/pc/assets/cinder'
PX=4; W=128
rng=np.random.default_rng(7)
LEATHER=(122,74,40); DARK=(84,48,26); LIGHT=(150,98,58); THREAD=(206,170,116); BRASS=(206,164,82); PAPER=(168,116,72)
def noise(h,w,a):
    n=rng.normal(0,1,(h,w)); b=rng.normal(0,1,((h+3)//3+1,(w+3)//3+1)).repeat(3,0).repeat(3,1)[:h,:w]
    return (n*.45+b*.75)*a
def leather(col,h,w,amp=4.5,edge=.80,wear=0,grad=.12):
    im=np.ones((h,w,3))*np.array(col,float)
    im+=noise(h,w,amp)[...,None]
    im*=(1+grad/2-grad*np.linspace(0,1,h))[:,None,None]
    if min(h,w)>3:
        for s in (np.s_[0],np.s_[-1],np.s_[:,0],np.s_[:,-1]): im[s]*=edge
        if wear:                       # scuffed lighter leather just inside the border
            m=rng.random((h,w))<wear; b=np.zeros((h,w),bool); b[1:-1,1:-1]=1; b[2:-2,2:-2]=0
            im[m&b]=im[m&b]*.6+np.array((178,126,80))*.4
    return im
def stitch(im,ins=2,col=THREAD,sides='tblr'):
    h,w,_=im.shape
    for x in range(ins,w-ins):
        if (x-ins)%3!=2:
            if 't' in sides: im[ins,x]=col
            if 'b' in sides: im[h-1-ins,x]=col
    for y in range(ins,h-ins):
        if (y-ins)%3!=2:
            if 'l' in sides: im[y,ins]=col
            if 'r' in sides: im[y,w-1-ins]=col
    return im
def cover(f,h,w):                      # front / back cover
    im=leather(LEATHER,h,w,5,wear=.16)
    if f in('north','south'): stitch(im,2)
    return im
def spine(f,h,w):
    im=leather(tuple(int(c*.9) for c in LEATHER),h,w,5,.86)
    if f=='west': im[:,w//2]*=.82
    return im
def inner(f,h,w):                      # card / note layers between the covers
    im=np.ones((h,w,3))*np.array(PAPER,float)+noise(h,w,4)[...,None]
    if f=='up': im[1::2]*=.74
    if f=='east': im[:,1::2]*=.74
    return im
def strap(f,h,w):
    im=leather(DARK,h,w,4,.8,grad=.05)
    return im
def brass(f,h,w):
    im=np.ones((h,w,3))*np.array(BRASS,float)+noise(h,w,4)[...,None]
    im[0]*=1.15; im[-1]*=.72; im[:,-1]*=.85
    return im
def gem(shade):
    def g(f,h,w):                      # emerald facets: light from the upper left
        y,x=np.mgrid[:h,:w]; t=(x/max(1,w-1)+y/max(1,h-1))/2
        c=np.array((96,236,146))*(1-t)[...,None]+np.array((14,132,62))*t[...,None]
        im=c*shade
        if f=='north' and min(h,w)>4: im[1:3,1]=(214,255,226); im[1,2]=(214,255,226)
        return im
    return g
E=[]
def box(a,b,mat,faces='north south east west up down',rot=None): E.append((a,b,mat,faces.split(),rot))
# closed bifold, standing; cover = north, fold = west, opening = east
box((2,3,6.2),(14,12,7.1),cover)                                  # front cover
box((2,3,8.2),(14,12,9.1),cover)                                    # back cover
box((1.4,3.2,6.6),(2,11.8,8.7),spine,'north south west up down')  # rounded fold
box((2,3.5,7.1),(13.5,11.4,8.2),inner,'east up down')               # layers inside
box((13.4,6.6,5.85),(14.3,8.6,9.4),strap,'north south east up down') # closing strap around the open side
box((11.2,6.6,5.85),(13.4,8.6,6.2),strap,'north west up down')
box((11.6,6.6,9.1),(13.4,8.6,9.4),strap,'south west up down')
box((11.7,7.1,5.5),(12.7,8.1,5.85),brass,'north east west up down')   # snap
# the small emerald, set in brass on the cover
box((5.5,6,5.95),(8.3,9,6.2),brass,'north east west up down')
box((5.95,5.6,5.95),(7.85,6,6.2),brass,'north east west down'); box((5.95,9,5.95),(7.85,9.4,6.2),brass,'north east west up')
box((5.8,6.4,5.55),(8,8.6,5.95),gem(.78),'north east west up down')
box((6.2,5.95,5.55),(7.6,6.4,5.95),gem(.62),'north east west down'); box((6.2,8.6,5.55),(7.6,9.05,5.95),gem(.98),'north east west up')
box((6.2,6.75,5.25),(7.6,8.25,5.55),gem(1.08),'north east west up down')
# ---- pack + write
def dims(a,b,f):
    dx,dy,dz=(b[i]-a[i] for i in range(3))
    w,h={'north':(dx,dy),'south':(dx,dy),'east':(dz,dy),'west':(dz,dy),'up':(dx,dz),'down':(dx,dz)}[f]
    return max(1,round(w*PX)),max(1,round(h*PX))
tiles=[]
for i,(a,b,m,fs,r) in enumerate(E):
    for f in fs: tiles.append((i,f,*dims(a,b,f)))
tiles.sort(key=lambda t:(-t[3],-t[2])); tex=np.zeros((W,W,4)); x=y=rowh=0; uv={}
for i,f,w,h in tiles:
    if x+w>W: x=0;y+=rowh;rowh=0
    assert y+h<=W,'texture full'
    im=E[i][2](f,h,w); tex[y:y+h,x:x+w,:3]=im; tex[y:y+h,x:x+w,3]=255
    uv[i,f]=[round(v*16/W,4) for v in (x,y,x+w,y+h)]; x+=w; rowh=max(rowh,h)
print('used rows',y+rowh)
# fill the unused area so mipmaps don't bleed black
tex[...,:3][tex[...,3]==0]=LEATHER; tex[...,3]=255
els=[]
for i,(a,b,m,fs,r) in enumerate(E):
    e={'from':list(a),'to':list(b),'faces':{f:{'uv':uv[i,f],'texture':'#0'} for f in fs}}
    els.append(e)
model={'gui_light':'side','textures':{'0':'cinder:item/wallet','particle':'cinder:item/wallet'},'elements':els,
 'display':{'gui': {'rotation': [18, 204, 0], 'translation': [0, 0.6, 0], 'scale': [1.12, 1.12, 1.12]}, 'fixed': {'translation': [0, 1.8, 0], 'scale': [0.95, 0.95, 0.95]}, 'ground': {'translation': [0, 2.5, 0], 'scale': [0.5, 0.5, 0.5]}, 'head': {'translation': [0, 10, 0]}, 'firstperson_righthand': {'rotation': [4, 196, 0], 'translation': [0, 5, 0], 'scale': [0.45, 0.45, 0.45]}, 'firstperson_lefthand': {'rotation': [4, 196, 0], 'translation': [0, 5, 0], 'scale': [0.45, 0.45, 0.45]}, 'thirdperson_righthand': {'rotation': [10, 185, 0], 'translation': [0, 3, 0], 'scale': [0.5, 0.5, 0.5]}, 'thirdperson_lefthand': {'rotation': [10, 185, 0], 'translation': [0, 3, 0], 'scale': [0.5, 0.5, 0.5]}}}
os.makedirs(A+'/models/item',exist_ok=True); os.makedirs(A+'/textures/item',exist_ok=True)
json.dump(model,open(A+'/models/item/wallet.json','w'),indent=1)
Image.fromarray(np.clip(tex,0,255).astype('uint8')).save(A+'/textures/item/wallet.png')
