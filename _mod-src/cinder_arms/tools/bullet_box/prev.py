"""Tiny z-buffer renderer for the vanilla item model -> preview/bullet_box.png"""
import json,os,numpy as np
from PIL import Image
D=os.path.dirname(os.path.abspath(__file__));A=D+'/pc/assets'
M=json.load(open(A+'/irons_artifice/models/item/bullet_box.json'));T=np.asarray(Image.open(A+'/cinder_arms/textures/item/bullet_box.png').convert('RGB')).astype(np.float32)
def rot(rx,ry):
    rx,ry=np.radians([rx,ry]);c,s=np.cos(rx),np.sin(rx);X=np.array([[1,0,0],[0,c,-s],[0,s,c]]);c,s=np.cos(ry),np.sin(ry)
    return X@np.array([[c,0,s],[0,1,0],[-s,0,c]])
def corners(a,b,f):  # order: uv (0,0),(1,0),(0,1) as seen from outside
    x0,y0,z0=a;x1,y1,z1=b
    return {'north':((x1,y1,z0),(x0,y1,z0),(x1,y0,z0)),'south':((x0,y1,z1),(x1,y1,z1),(x0,y0,z1)),
     'west':((x0,y1,z0),(x0,y1,z1),(x0,y0,z0)),'east':((x1,y1,z1),(x1,y1,z0),(x1,y0,z1)),
     'up':((x0,y1,z0),(x1,y1,z0),(x0,y1,z1)),'down':((x0,y0,z1),(x1,y0,z1),(x0,y0,z0))}[f]
N={'north':(0,0,-1),'south':(0,0,1),'west':(-1,0,0),'east':(1,0,0),'up':(0,1,0),'down':(0,-1,0)}
L=[np.array((.2,1,.7)),np.array((-.2,1,.7))];L=[l/np.linalg.norm(l) for l in L]
def render(rx,ry,S,scale,ss=3,cy=6.2):
    H=S*ss;k=scale*ss;R=rot(rx,ry);img=np.zeros((H,H,4),np.float32);Z=np.full((H,H),-1e9,np.float32)
    for e in M['elements']:
        for f,d in e['faces'].items():
            n=R@np.array(N[f],float)
            if n[2]<=1e-3: continue
            P=[R@(np.array(p)-np.array((8,cy,8))) for p in corners(e['from'],e['to'],f)]
            s=[np.array((H/2+p[0]*k,H/2-p[1]*k)) for p in P];u,v=s[1]-s[0],s[2]-s[0]
            pts=np.array([s[0],s[1],s[2],s[1]+v]);lo=np.maximum(np.floor(pts.min(0)).astype(int),0);hi=np.minimum(np.ceil(pts.max(0)).astype(int)+1,H)
            if (hi<=lo).any(): continue
            yy,xx=np.mgrid[lo[1]:hi[1],lo[0]:hi[0]];q=np.stack([xx+.5-s[0][0],yy+.5-s[0][1]]);det=u[0]*v[1]-u[1]*v[0]
            a=(q[0]*v[1]-q[1]*v[0])/det;b=(u[0]*q[1]-u[1]*q[0])/det
            z=P[0][2]+a*(P[1][2]-P[0][2])+b*(P[2][2]-P[0][2]);sl=np.s_[lo[1]:hi[1],lo[0]:hi[0]]
            m=(a>=0)&(a<1)&(b>=0)&(b<1)&(z>Z[sl])
            t=[c/16*T.shape[0] for c in d['uv']]
            tx=np.clip((t[0]+a*(t[2]-t[0])).astype(int),0,T.shape[1]-1);ty=np.clip((t[1]+b*(t[3]-t[1])).astype(int),0,T.shape[0]-1)
            br=min(1,.4+.6*sum(max(0,n@l) for l in L))
            c=np.concatenate([T[ty,tx]*br,np.full(tx.shape+(1,),255)],-1);img[sl][m]=c[m];Z[sl][m]=z[m]
    im=Image.fromarray(np.clip(img,0,255).astype('uint8'),'RGBA')
    return im.resize((S,S),Image.LANCZOS)
C=Image.new('RGB',(1320,520),(52,55,62))
for i,(rx,ry) in enumerate(((18,205),(18,150),(25,20))):
    im=render(rx,ry,430,25);C.paste(im,(i*400-10,40),im)
g=M['display']['gui'];ic=render(*g['rotation'][:2],16*4,4*g['scale'][0],cy=8-g['translation'][1]/g['scale'][1])
for y in (90,230): C.paste((139,139,139),(1215,y,1215+72,y+72))
C.paste(ic,(1219,94),ic); ic=ic.resize((32,32),Image.LANCZOS); C.paste(ic,(1235,250),ic)
C.save(D+'/preview/bullet_box.png')
