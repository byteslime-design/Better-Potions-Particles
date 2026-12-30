"""Sculpting kit: shapes on a 32x32x32 grid -> Minecraft item models with their own textures.

A sculpture is built by adding coloured shapes (coordinates in item pixels, 0..16, y up, z toward the
viewer), carving them, and painting details. save() merges the voxels into as few boxes as possible and
paints every visible voxel face into one small texture, with baked soft shadows and bright edges."""
import json, os, zlib
import numpy as np
N=32
_g=(np.arange(N)+.5)/2
X,Y,Z=np.meshgrid(_g,_g,_g,indexing='ij')
def hexc(c):
    if isinstance(c,str): c=c.lstrip('#'); return tuple(int(c[i:i+2],16)/255 for i in (0,2,4))
    return tuple(c)
# ---- shapes: boolean masks
def ball(x,y,z,r): return (X-x)**2+(Y-y)**2+(Z-z)**2<r*r
def egg(x,y,z,rx,ry,rz): return ((X-x)/rx)**2+((Y-y)/ry)**2+((Z-z)/rz)**2<1
def box(x0,y0,z0,x1,y1,z1): return (X>x0)&(X<x1)&(Y>y0)&(Y<y1)&(Z>z0)&(Z<z1)
def rod(x,z,r,y0,y1,r1=None):
    r1=r if r1 is None else r1; k=np.clip((Y-y0)/max(1e-6,y1-y0),0,1); return ((X-x)**2+(Z-z)**2<(r+(r1-r)*k)**2)&(Y>y0)&(Y<y1)
def disc(x,y,r,z0,z1): return ((X-x)**2+(Y-y)**2<r*r)&(Z>z0)&(Z<z1)
def pill(a,b,r,r1=None):
    a,b=np.array(a,float),np.array(b,float); d=b-a; t=np.clip(((X-a[0])*d[0]+(Y-a[1])*d[1]+(Z-a[2])*d[2])/max(1e-6,d@d),0,1)
    r1=r if r1 is None else r1; R=r+(r1-r)*t; return (X-a[0]-t*d[0])**2+(Y-a[1]-t*d[1])**2+(Z-a[2]-t*d[2])**2<R*R
def slab(a,b,r,z,h):
    """a flat bar from a to b (x,y), r wide, centred on z with half thickness h"""
    m=pill((*a,z),(*b,z),r,None); a,b=np.array(a,float),np.array(b,float); d=b-a; t=np.clip(((X-a[0])*d[0]+(Y-a[1])*d[1])/max(1e-6,d@d),0,1)
    return ((X-a[0]-t*d[0])**2+(Y-a[1]-t*d[1])**2<r*r)&(abs(Z-z)<h)
def ring(x,y,z,R,r,axis='z'):
    if axis=='z': return (np.sqrt((X-x)**2+(Y-y)**2)-R)**2+(Z-z)**2<r*r
    if axis=='y': return (np.sqrt((X-x)**2+(Z-z)**2)-R)**2+(Y-y)**2<r*r
    return (np.sqrt((Z-z)**2+(Y-y)**2)-R)**2+(X-x)**2<r*r
def lathe(x,z,pts):
    ys,rs=zip(*sorted(pts)); R=np.interp(Y,ys,rs,left=0,right=0); return ((X-x)**2+(Z-z)**2<R*R)&(Y>ys[0])&(Y<ys[-1])
def noise(seed,scale=1.0):
    r=np.random.default_rng(seed); n=int(np.ceil(N/ (2*scale)))+2; g=r.random((n,n,n)); u=[np.clip(a/scale,0,n-1.001) for a in (X,Y,Z)]
    i=[a.astype(int) for a in u]; f=[a-b for a,b in zip(u,i)]; f=[a*a*(3-2*a) for a in f]; o=0
    for dx in (0,1):
        for dy in (0,1):
            for dz in (0,1): o=o+g[i[0]+dx,i[1]+dy,i[2]+dz]*(f[0] if dx else 1-f[0])*(f[1] if dy else 1-f[1])*(f[2] if dz else 1-f[2])
    return o
FACES=[('east',0,1),('west',0,-1),('up',1,1),('down',1,-1),('south',2,1),('north',2,-1)]
class Sculpt:
    def __init__(s,name,seed=None):
        s.name=name; s.on=np.zeros((N,)*3,bool); s.col=np.zeros((N,)*3+(3,)); s.a=np.ones((N,)*3); s.tint=np.full((N,)*3,-1); s.glow=np.zeros((N,)*3,bool)
        s.rng=np.random.default_rng(zlib.crc32((seed or name.split('_used')[0]).encode())); s.extra=[]; s.gloss=.12; s.fill=1.0
    def tone(s,c,grain,shape=None):
        c=np.array(hexc(c)); v=s.rng.random((N,)*3)-.5; return np.clip(c*(1+v[...,None]*2*grain),0,1)
    def add(s,m,c,grain=.05,a=1.0,tint=-1,glow=False):
        s.on|=m; return s.paint(m,c,grain,a,tint,glow)
    def paint(s,m,c,grain=.05,a=None,tint=None,glow=None):
        m=m&s.on; t=s.tone(c,grain); s.col[m]=t[m]
        if a is not None: s.a[m]=a
        if tint is not None: s.tint[m]=tint
        if glow is not None: s.glow[m]=glow
        return s
    def fade(s,m,c0,c1,k,grain=.05):
        """colour runs from c0 to c1 with k (0..1 field), in small dithered steps like pixel art"""
        m=m&s.on; k=np.clip(np.round((k+(s.rng.random((N,)*3)-.5)*.22)*5)/5,0,1)[...,None]; t=np.array(hexc(c0))*(1-k)+np.array(hexc(c1))*k; t=np.clip(t*(1+(s.rng.random((N,)*3)-.5)[...,None]*2*grain),0,1); s.col[m]=t[m]; return s
    def cut(s,m): s.on&=~m; return s
    def skin(s,depth=1):
        """voxels that touch the outside"""
        p=np.pad(s.on,1); return s.on&~(p[2:,1:-1,1:-1]&p[:-2,1:-1,1:-1]&p[1:-1,2:,1:-1]&p[1:-1,:-2,1:-1]&p[1:-1,1:-1,2:]&p[1:-1,1:-1,:-2])
    def spots(s,c,n,r=(.4,.9),where=None,grain=.05,seed=0):
        idx=np.argwhere(s.skin()&(where if where is not None else True)); 
        if len(idx)==0: return s
        for k in s.rng.choice(len(idx),n): i=idx[k]; q=(i+.5)/2; s.paint(ball(*q,s.rng.uniform(*r)),c,grain)
        return s
    def bite(s,count,flesh,core=None):
        """Takes round bites out of it, one more each time: tooth marks along the rim, the inside showing, the skin left as a thin edge."""
        from scipy.ndimage import label
        skin=s.skin(); pts=np.argwhere(s.on); lo,hi=(pts.min(0)+.0)/2,(pts.max(0)+1.0)/2; c,e=(lo+hi)/2,(hi-lo)/2; m=(e[0]+e[1])/2; near=np.zeros_like(s.on)
        flat=[(-.86,.52,.50,.66),(-.80,-.50,.35,.64),(-.05,.92,.45,.66),(-.45,.05,.80,.70)]; solid=[(-.88,.40,.66,.62),(-.30,-.10,1.05,.60),(-.80,-.45,.30,.62),(-.10,.78,.60,.62),(.05,-.05,.55,.62)]
        for k,(dx,dy,dz,r) in enumerate(flat[:(1,2,4)[count-1]] if e[2]<.48*m else solid[:(1,3,5)[count-1]]):
            p=c+np.array([dx,dy,dz])*e*np.array([1,1,1.1]); d=np.sqrt((X-p[0])**2+(Y-p[1])**2+((Z-p[2])*.85)**2); ang=np.arctan2(Y-p[1],X-p[0]); teeth=.30*np.abs(np.sin(ang*4.5+k))
            R=r*m+teeth; s.cut(d<R); near|=(d<R+1.0)
        keep,n=label(s.on)
        if n>1: s.on&=keep==1+np.argmax(np.bincount(keep.ravel())[1:])                     # no crumbs left hanging in the air
        near&=s.on&~skin; s.fade(near,tuple(v*.90 for v in hexc(flesh)),tuple(min(1,v*1.06) for v in hexc(flesh)),noise(6,.8),.04)
        if core: s.paint(near&(((X-c[0])**2+(Y-c[1])**2+(Z-c[2])**2)<2.4),core)
        return s
    # ---- output
    def boxes(s):
        left=s.on.copy(); key=(s.a<.999).astype(int)*8+(s.tint+1); out=[]
        order=np.argwhere(left)
        def grow(i,ax):
            lo=list(i); hi=[v+1 for v in i]; k=key[tuple(i)]
            for a in ax:
                for d in (1,-1):
                    while True:
                        t=[slice(l,h) for l,h in zip(lo,hi)]; p=hi[a] if d==1 else lo[a]-1
                        if p<0 or p>=N: break
                        t[a]=slice(p,p+1); t=tuple(t)
                        if not left[t].all() or (key[t]!=k).any(): break
                        if d==1: hi[a]+=1
                        else: lo[a]-=1
            return lo,hi
        while left.any():
            c=np.argwhere(left); best=None
            pick=c[s.rng.choice(len(c),min(len(c),26),replace=False)]
            for i in pick:
                for ax in ((0,1,2),(1,0,2),(2,1,0),(0,2,1),(1,2,0)):
                    lo,hi=grow(i,ax); v=np.prod([h-l for l,h in zip(lo,hi)])
                    if best is None or v>best[0]: best=(v,lo,hi)
            _,lo,hi=best; left[tuple(slice(l,h) for l,h in zip(lo,hi))]=False; out.append((lo,hi,key[tuple(lo)]))
        return sorted(out,key=lambda b:b[2]>=8)      # see-through boxes are drawn last, over what is inside them
    def light(s,rgb):
        """Paints real light onto the sculpture: a warm sun from the upper left, shadows it throws on itself,
        soft dark creases, rounded shading that follows the form, bright rims and a glossy highlight."""
        from scipy.ndimage import gaussian_filter as blur, map_coordinates
        P=12; f=np.pad(s.on.astype(np.float32),P); full=np.pad((s.on&(s.a>.999)).astype(np.float32),P); I=(slice(P,-P),)*3
        soft=blur(f,1.7); g=np.stack(np.gradient(soft),-1); n=-g/np.maximum(np.linalg.norm(g,axis=-1,keepdims=True),1e-6)       # which way the surface faces, smoothed
        L=np.array([-.50,.72,.48]); L/=np.linalg.norm(L); sun=np.clip((n@L)*.62+.38,0,1)
        # walk toward the sun and see how much of the object is in the way: soft self-shadows
        fs=blur(full,.8); G=np.stack(np.meshgrid(*[np.arange(q) for q in f.shape],indexing='ij'),0).astype(np.float32); hit=G[:,P:-P,P:-P,P:-P]; b=np.zeros((N,)*3,np.float32)
        for d in np.arange(2.2,17,1.1): b=np.maximum(b,map_coordinates(fs,hit+(L*d)[:,None,None,None],order=1)*(1-.45*d/17))
        shadow=1-np.clip((b-.25)*1.5,0,1)*.62
        crease=1-np.clip(blur(f,1.1)[I]-.56,0,1)*1.15-np.clip(blur(f,3.0)[I]-.50,0,1)*.75      # contact shadows, small and large
        rim=np.clip(.44-blur(f,.9)[I],0,1)*1.05                                                  # thin edges catch the light
        ys=np.where(s.on.any((0,2)))[0]; h=(np.arange(N)-ys.min())/max(1,ys.max()-ys.min()); sky=.90+.15*h[None,:,None]
        k=(.44+.86*sun[I]*shadow)*np.clip(crease,.45,1.1)*sky+rim*.5
        k=np.round(k*15+(s.rng.random((N,)*3)-.5)*.55)/15; k=np.clip(k,.34,1.36); k=np.where(s.glow,np.clip(k,.96,1.15),k)     # small steps keep it looking like pixel art
        # shadows get deeper and richer (never grey), light leans warm, like a painter would
        k=np.where(s.glow,k,k*1.13); dark=np.clip(1-k,0,1)[...,None]; warm=np.clip(k-1,0,1)[...,None]
        l=rgb.mean(-1,keepdims=True); rgb=np.clip(l+(rgb-l)*1.12,0,1)
        out=np.power(rgb,1+dark*.55)*np.minimum(k,1)[...,None]**.92*(1+dark*np.array([-.03,-.04,.10])*(l>.25)*(np.ptp(rgb,axis=-1,keepdims=True)<.3))
        out=out+(1-out)*warm*np.array([1.05,.97,.78])*1.0
        H=L+np.array([0,.25,.97]); H/=np.linalg.norm(H); shine=np.clip((n[I]@H),0,1)**22*(shadow>.7)*s.skin()*s.gloss; out=out+(1-out)*np.round(shine*4)[...,None]/4*.85
        return np.clip(out,0,1)
    def save(s,out,display,tex_name=None,max_atlas=128):
        rgb=s.light(s.col); bx=s.boxes(); faces=[]
        solid=s.on&(s.a>.999)
        for e,(lo,hi,ky) in enumerate(bx):
            clear=ky>=8
            for f,ax,d in FACES:
                sl=[slice(l,h) for l,h in zip(lo,hi)]; pl=hi[ax]-1 if d==1 else lo[ax]; sl[ax]=slice(pl,pl+1); nb=list(sl); q=pl+d; 
                block=s.on if clear else solid
                if 0<=q<N: nb[ax]=slice(q,q+1); 
                if 0<=q<N and block[tuple(nb)].all(): continue
                c=np.concatenate([rgb[tuple(sl)],s.a[tuple(sl)][...,None]],-1).squeeze(ax)      # axes: remaining two in x,y,z order
                o={0:lambda a:a[:,::-1],1:lambda a:a.transpose(1,0,2),2:lambda a:a.transpose(1,0,2)[::-1]}[ax](c if ax else c.transpose(0,1,2))
                if ax==0:   # c[y,z] -> rows top to bottom
                    o=c[::-1]; o=o[:,::-1] if d==1 else o                  # east: u grows toward -z, west: toward +z
                elif ax==1: # c[x,z] -> rows are z
                    o=c.transpose(1,0,2); o=o if d==1 else o[::-1]
                else:       # c[x,y] -> rows top to bottom
                    o=c.transpose(1,0,2)[::-1]; o=o if d==1 else o[:,::-1]
                faces.append((e,f,o))
        size=32; faces.sort(key=lambda t:(-t[2].shape[0],-t[2].shape[1]))
        while True:
            pos=pack([(f[2].shape[1],f[2].shape[0]) for f in faces],size,[f[2].tobytes() for f in faces])
            if pos: break
            size*=2
            if size>max_atlas: raise SystemExit(f'{s.name}: too many faces for {max_atlas}')
        img=np.zeros((size,size,4)); els=[{'from':[v/2 for v in lo],'to':[v/2 for v in hi],'faces':{}} for lo,hi,_ in bx]; u=16/size
        for (e,f,o),(x,y) in zip(faces,pos):
            h,w=o.shape[:2]; img[y:y+h,x:x+w]=o; d={'uv':[round(x*u,4),round(y*u,4),round((x+w)*u,4),round((y+h)*u,4)],'texture':'#t'}
            t=bx[e][2]%8-1
            if t>=0: d['tintindex']=int(t)
            els[e]['faces'][f]=d
        # empty texels borrow a neighbour's colour (fully clear) so distant mipmaps never show dark fringes
        fill=img[...,3]==0
        if fill.any() and not fill.all(): img[fill,:3]=img[~fill,:3].mean(0)
        els=[e for e in els if e['faces']]
        for e in els:
            for v in ('from','to'): e[v]=[int(q) if float(q).is_integer() else q for q in e[v]]
        tn=tex_name or s.name; os.makedirs(f'{out}/textures/item/sculpt',exist_ok=True); os.makedirs(f'{out}/models/item',exist_ok=True)
        from PIL import Image
        Image.fromarray((img*255+.5).astype(np.uint8),'RGBA').save(f'{out}/textures/item/sculpt/{tn}.png')
        m={'gui_light':'side','textures':{'t':f'better_potions_particles:item/{tn}','particle':f'better_potions_particles:item/{tn}'},'display':display,'elements':els+s.extra}
        if s.extra: 
            for e in s.extra: m['textures'].update(e.pop('_tex',{}))
        json.dump(m,open(f'{out}/models/item/{s.name}_3d.json','w'),separators=(',',':')); return len(els),size
def pack(rects,size,ids):
    """shelf packing; identical pictures share one spot"""
    x=y=h=0; pos=[]; seen={}
    for (w,t),i in zip(rects,ids):
        k=(w,t,i)
        if k in seen: pos.append(seen[k]); continue
        if w>size: return None
        if x+w>size: x=0; y+=h; h=0
        if y+t>size: return None
        pos.append((x,y)); seen[k]=(x,y); x+=w; h=max(h,t)
    return pos
