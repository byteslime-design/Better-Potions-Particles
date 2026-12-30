"""Every particle picture for the mod, drawn from small shapes and lit from the upper left."""
import os,sys,numpy as np
from PIL import Image
OUT=sys.argv[1]; os.makedirs(OUT,exist_ok=True); ALLN=[]
h=lambda s:np.array([int(s[i:i+2],16) for i in (0,2,4)],float)
def put(name,im):
    im=np.asarray(im,float); n=max(8,int(2**np.ceil(np.log2(max(im.shape[:2]))))) if name!='streak' else 16
    o=np.zeros((n,n,4)); y=(n-im.shape[0])//2; x=(n-im.shape[1])//2; o[y:y+im.shape[0],x:x+im.shape[1]]=im
    c=o[...,3]==0
    if c.any() and (~c).any(): o[c,:3]=o[~c,:3].mean(0)
    Image.fromarray(np.clip(o,0,255).round().astype(np.uint8),'RGBA').save(f'{OUT}/{name}.png'); ALLN.append(name)
def shape(rows,ramp,line=None,sp={},a=255):
    """ramp = dark, middle, light, brightest. '#' is lit by its place in the shape; letters are fixed colours."""
    R=[h(c) for c in ramp]; H=len(rows); W=max(map(len,rows)); g=[r.ljust(W,'.') for r in rows]; on=lambda x,y:0<=x<W and 0<=y<H and g[y][x]!='.'
    o=np.zeros((H+2,W+2,4))
    for y in range(H):
        for x in range(W):
            c=g[y][x]
            if c=='.': continue
            if c in sp: v=h(sp[c])
            else:
                l=(not on(x,y-1))*1.0+(not on(x-1,y))*.8-(not on(x,y+1))*1.0-(not on(x+1,y))*.8; v=R[1] if abs(l)<.3 else R[2] if l>0 else R[0]
                if l>1.5: v=R[3]
            o[y+1,x+1]=(*v,a)
    if line:
        k=o[...,3]>0; n=np.zeros_like(k); n[1:]|=k[:-1]; n[:-1]|=k[1:]; n[:,1:]|=k[:,:-1]; n[:,:-1]|=k[:,1:]; o[n&~k]=(*h(line),a)
    return o
rng=np.random.default_rng(7)
HEART=['.##.##.','#######','#######','#######','.#####.','..###..','...#...']
put('heart',shape(HEART,('b81e48','ee3f66','ff7f98','ffe9ee'),'6b0d2a'))
put('goldheart',shape(HEART,('c47a10','f7b928','ffe27a','fffbe0'),'6e3c08'))
put('bigheart',shape(['.###...###.','#####.#####','###########','###########','###########','.#########.','..#######..','...#####...','....###....','.....#.....'],('c22a3e','f2525a','ff938c','fff0ea'),'6b0f22'))
put('plus',shape(['..##..','..##..','######','######','..##..','..##..'],('d82a44','ff5a6e','ffa8b0','ffffff'),'7a1028'))
put('fang',shape(['#####','#####','.####','.###.','.###.','..##.','..#..'],('6a1420','a82636','d8545c','ffc0b8'),'2a060e'))
put('spring',shape(['.#####.','##...##','.####..','...####','.####..','##.....','.#####.'],('5a9a10','9be01c','d6ff5a','fbffd8'),'2e5206'))
put('weight',shape(['..##..','.#..#.','..##..','.####.','######','######'],('46586e','6f86a0','a0b6cc','dcebf7'),'222c3a'))
put('chip',shape(['.###.','#####','####.','.##..'],('4a4640','726c62','9c9486','cfc8b8'),'25221e'))
put('plate',shape(['#######','#r###r#','#######','#######','.#####.','..###..','...#...'],('5c6470','8c97a6','bcc8d4','f4faff'),'2c323c',{'r':'e8eef4'}))
put('spark_0',shape(['...##','..##.','.####','..##.','.##..','.#...'],('d88a00','ffd23a','fff39a','ffffff'))); put('spark_1',shape(['.#.','###','.#.'],('ffd23a','ffe97a','fff7c0','ffffff')))
put('ember_0',shape(['.##.','####','####','.##.'],('e8480c','ff8a1e','ffd24a','fff8c8'))); put('ember_1',shape(['.#.','###','.#.'],('d83408','ff7a18','ffc040','ffe890'))); put('ember_2',shape(['##','##'],('a82008','e04a10','ff8a28','ffb050')))
for i,(c) in enumerate((['...#...','...#...','...#...','.##w##.','...#...','...#...','...#...'],)): pass
S=('8ab4ff','c4dcff','eef6ff','ffffff')
put('star_0',shape(['.#.','###','.#.'],S)); put('star_1',shape(['..#..','..#..','##w##','..#..','..#..'],S,None,{'w':'ffffff'})); put('star_2',shape(['...#...','...#...','..www..','##www##','..www..','...#...','...#...'],S,None,{'w':'ffffff'}))
Gn=('c8d8e8','e6f0fa','f6fbff','ffffff'); put('glint_0',shape(['#'],Gn,a=180)); put('glint_1',shape(['..#','.#.','#..'],Gn,a=190)); put('glint_2',shape(['....#','.#.#.','..#..','.#.#.','#....'],Gn,a=210))
def flame(k,pal):
    rows=[['...o...','..oo...','..oyo..','.oyyo..','.oyyyo.','ryywyor','rywwyyr','.rywyr.','..rrr..'],['....o..','...oo..','.o.oyo.','.ooyyo.','.oyyyyr','ryywwyr','rywwwyr','.rywyr.','..rrr..'],['..o....','..oo...','..oyo.o','.oyyyoo','.oyyyor','ryywyyr','rywwwyr','.ryyyr.','..rrr..'],['...o...','.o.oo..','.ooyo..','..oyyo.','.oyyyo.','royywyr','ryywwyr','.rywyr.','..rrr..']][k]
    return shape(rows,('000000',)*4,None,dict(zip('royw',pal)))
for k in range(4):
    put(f'flame_{k}',flame(k,('e0480c','ff8c1a','ffd23c','fffbd0'))); put(f'soulflame_{k}',flame(k,('0c7a9c','22b8d8','7ae8f4','eaffff')))
def ringed(r,col,hi,a=235,n=9,fill=60,thin=False):
    o=np.zeros((n,n,4)); c=(n-1)/2
    for y in range(n):
        for x in range(n):
            d=np.hypot(x-c,y-c)
            if abs(d-r)<.55: o[y,x]=(*(h(hi) if (x-c)+(y-c)<-r*.7 else h(col)),a)
            elif d<r and not thin: o[y,x]=(*h(col),fill)
    if not thin: o[int(c-r*.45),int(c-r*.45)]=(255,255,255,250); o[int(c-r*.45)+1,int(c-r*.45)]=(255,255,255,170)
    return o
def popped(col,n=11):
    o=np.zeros((n,n,4)); c=n//2
    for i in range(8): a=i*np.pi/4; r=4.6 if i%2==0 else 3.9; o[int(round(c+r*np.sin(a))),int(round(c+r*np.cos(a)))]=(*h(col),255)
    return o
for nm,c,hi in (('bubble','5ab4f0','e4f8ff'),('toxic','6cc02a','eaffb0')):
    put(f'{nm}_0',ringed(3,c,hi)); put(f'{nm}_1',ringed(3.4,c,hi)); put(f'{nm}_2',ringed(4,c,hi,190,11,fill=25)); put(f'{nm}_3',popped(hi))
def spiral(n,turns,rot,w,ramp,a=255,r1=None):
    o=np.zeros((n,n,4)); c=(n-1)/2; r1=r1 or c
    for t in np.linspace(0,1,400):
        g=t*turns*2*np.pi+rot; r=.4+t*r1; x,y=c+r*np.cos(g),c+r*np.sin(g); i,j=int(round(y)),int(round(x))
        if 0<=i<n and 0<=j<n: o[i,j]=(*(h(ramp[0])+(h(ramp[1])-h(ramp[0]))*t),a*(1-.55*t**3))
    return o
for k in range(4): put(f'spiral_{k}',spiral(13,1.9,-k*np.pi/2,1,('e8b8ff','7a2ea8'))); put(f'swirl_{k}',spiral(13,1.25,-k*np.pi/2,1,('ffffff','b8d4f0'),225))
def cloud(n,seed,puffs,spread,rad,hole=0):
    r=np.random.default_rng(seed); y,x=np.mgrid[:n,:n]+.5; f=np.zeros((n,n)); c=n/2
    P=[(c,c,rad*1.15)]+[(c+spread*np.cos(a)*r.uniform(.7,1.1),c+spread*np.sin(a)*r.uniform(.7,1.1),rad*r.uniform(.7,1.05)) for a in np.linspace(0,2*np.pi,puffs,endpoint=False)+r.uniform(0,6)]
    lit=np.zeros((n,n))
    for px,py,pr in P:
        d=np.hypot(x-px,y-py); m=d<pr; z=np.sqrt(np.maximum(pr*pr-d*d,0)); lit=np.where(m&(z>f),(-(x-px)*.45-(y-py)*.75)/pr*.5+.5,lit); f=np.maximum(f,z)
    on=f>0
    if hole>0:
        q=r.random((n//2+1,n//2+1)); q=np.kron(q,np.ones((2,2)))[:n,:n]; e=np.hypot(x-c,y-c)/c; on&=(q*.65+(1-e)*.55)>hole
    return on,np.clip(lit,0,1)
def puff(name,frames,n,ramp,seed,a=235,spread=.24,rad=.24,puffs=6,dis=.78):
    for k in range(frames):
        t=k/max(1,frames-1); on,l=cloud(n,seed+ (k//2),puffs,n*spread*(1+.10*t),n*rad*(1-.06*t),hole=max(0,(t-.22)/.78)*dis); o=np.zeros((n,n,4)); q=np.clip((l*len(ramp)).astype(int),0,len(ramp)-1)
        for i,c in enumerate(ramp): o[on&(q==i)]=(*h(c),a)
        put(f'{name}_{k}',o)
puff('ink',4,14,('0a0a14','161624','262638','3a3a52'),3); puff('mist',4,16,('c6ccd4','dde2e8','f0f3f7','ffffff'),11,a=150)
puff('boom',8,24,('8c8c8c','b4b4b4','d8d8d8','f8f8f8'),21,a=250,dis=.98); 
put('bone',shape(['##.....','###....','.###...','..###..','...###.','....###','.....##'],('b09a72','dccaa0','f4ead0','fffdf4'),'5e4a2c'))
put('ash_0',shape(['.#..','###.','.###','..#.'],('55555c','83838c','aeaeb8','d6d6de'))); put('ash_1',shape(['..#','###','.#.'],('4c4c54','74747e','a0a0aa','c8c8d2')))
put('petal_0',shape(['.##..','####.','#####','.####','..##.'],('100c12','2a2030','4a3a54','7a6488'),'060408')); put('petal_1',shape(['..#..','.###.','#####','.###.'],('100c12','2a2030','4a3a54','7a6488'),'060408'))
put('wheat',shape(['.....g.','..g.gg.','..ggg.g','g.gg.gg','gggs.g.','.gsgg..','gs.g...','s......'],('c08a20',)*4,'6e480c',{'g':'f2c84a','s':'b8862a'}))
put('shell',shape(['..#..','.###.','##p##','.###.','..#..'],('b8a8d0','e6dcf4','f8f4ff','ffffff'),'6a5484',{'p':'9a5ad0'}))
CL=['.##.##.','###d###','###d###','.dd.dd.','###d###','###d###','.##d##.','....d..','.....d.']
put('clover',shape(CL,('2a9a34','4ccc4a','8af07a','e6ffd8'),'0f4c1c',{'d':'1f7a2a'})); put('wilted',shape(['.##....','###d...','.##dd#.','..dd###','###d.#.','.##d...','...d...','....d..'],('6a4a22','94702f','b89a50','dcc888'),'382410',{'d':'4e3414'}))
put('feather',shape(['........##.','......####.','.....####s.','....###s##.','...###s##..','..###s###..','..##s###...','.##s###....','.#s##......','.s.........','s..........'],('d8ccb0','f2ead8','fffaf0','ffffff'),None,{'s':'a8946a'}))
put('nautilus',shape(['..####..','.a##a##.','##ccc#a#','#a#w#c##','##c##ca#','.a###ooo','..##o.oo'],('c8744a','f0a878','ffd8b0','fff4e4'),'5c2c18',{'a':'a84a2c','c':'d8845a','w':'fff4e4','o':'7ae0d8'}))
D=['..#..','..#..','.###.','#####','#####','.###.']; put('drop',shape(D,('2a78d8','56a8f4','a4d8ff','ffffff'),'123c7a'))
FACE=['#...#','##.##','#####','#e#e#','#####','.#.#.']
for nm,r,l,e in (('omen',('0c3a3c','14605e','2a8c84','6ad0c0'),'041618','7affe0'),('trial',('123a8a','1c60c8','4a9cf0','b0e0ff'),'06163c','eaffff'),('raid',('6a1420','a82434','e0505a','ffa8a0'),'26060c','ffe070')):
    put(f'{nm}_0',shape(FACE,r,l,{'e':e})); put(f'{nm}_1',shape([x.replace('e','#') for x in FACE],r,l))
EM=['.###.','#####','##w##','#####','.###.','..#..']; put('emerald_0',shape(EM,('0f9a48','24d068','7af4a0','e8fff0'),'06502a',{'w':'24d068'})); put('emerald_1',shape(EM,('24d068','7af4a0','c8ffd8','ffffff'),'06502a',{'w':'ffffff'}))
o=np.zeros((13,13,4)); 
for i in range(13):
    for j in range(13):
        x,y=j-6,i-6; d=max(abs(x),abs(y)) if False else abs(x)+abs(y)
        if x==0 or y==0 or abs(x)==abs(y) and abs(x)<5: o[i,j]=(238,240,246,215)
        elif d in (4,8) and max(abs(x),abs(y))<6: o[i,j]=(214,220,232,190)
put('web',o)
put('slime',shape(['######','######','##kk##','##kk##','######','######'],('4a9a38','78cc58','aef08a','eaffd8'),'2c6420',{'k':'3c8430'},a=225))
put('bug_0',shape(['.#.#.#.','#######','######e','.#.#.#.'],('5c6068','8a9098','b8c0c8','e4eaf0'),'2a2c32',{'e':'101014'})); put('bug_1',shape(['#.#.#..','#######','######e','#.#.#..'],('5c6068','8a9098','b8c0c8','e4eaf0'),'2a2c32',{'e':'101014'}))
W=('a8a8a8','d8d8d8','f4f4f4','ffffff'); put('orb_0',shape(['.###.','#####','#####','#####','.###.'],W)); put('orb_1',shape(['.##.','####','####','.##.'],W)); put('orb_2',shape(['##','##'],W))
put('drop_tint',shape(['.##.','####','####','.##.'],W)); put('cork',shape(['.####.','######','######','######','.####.'],('8a5628','b47c42','d8a468','f0c894'),'4e2e12'))
o=np.zeros((3,16,4))
for x in range(16): k=np.sin((x+.5)/16*np.pi)**.8; o[1,x]=(255,255,255,250*k); o[0,x]=o[2,x]=(190,240,255,90*k if 4<x<12 else 0)
put('streak',o)
for k,s in enumerate((3,5,7)):
    y,x=np.mgrid[:s,:s]-(s-1)/2; d=np.hypot(x,y)/(s/2); o=np.zeros((s,s,4)); o[...,:3]=(255,250,210); o[...,3]=np.clip(1.15-d,0,1)*255; put(f'mote_{k}',o)
# splashes: a ring, a flash, puddles
y,x=np.mgrid[:32,:32]-15.5; d=np.hypot(x,y); o=np.zeros((32,32,4)); o[...,:3]=255; o[...,3]=np.where(d<15.5,np.clip((d-9.5)/5,0,1)**2*255,0); put('ring',o)
a=np.arctan2(y,x); o=np.zeros((32,32,4)); o[...,:3]=255; o[...,3]=np.clip(1.25-d/(9.5+5.5*np.abs(np.cos(a*2))**3+1.6*np.cos(a*7)),0,1)**.7*255; put('flash',(o//8)*8)
def splat(name,k,kind):
    """kind 0 = soft and round, 1 = in between, 2 = hit hard, all points"""
    n=32; r=np.random.default_rng(40+k+kind*17); y,x=np.mgrid[:n,:n]+.5; f=np.zeros((n,n))
    p,cut=((1.3,1.0),(2.2,1.0),(2.6,1.0))[kind]; far=[]
    if kind==0:                                             # a few round pools run together
        B=[(16,16,8.6)]+[(16+r.uniform(5,7)*np.cos(t),16+r.uniform(5,7)*np.sin(t),r.uniform(3.4,5.0)) for t in np.linspace(0,6.28,6)[:-1]+r.uniform(-.4,.4,5)]
        far=[(16+14.2*np.cos(t),16+14.2*np.sin(t),r.uniform(.8,1.3)) for t in r.uniform(0,6.28,2)]
        q=11.2/max(np.hypot(u-16,w-16)+z for u,w,z in B); B=[(16+(u-16)*q,16+(w-16)*q,z*q) for u,w,z in B]
    else:
        B=[(16,16,4.9 if kind==2 else 5.6)]; turn=r.uniform(0,6.28)
        for t in np.linspace(0,6.28,int(r.integers(8,11)) if kind==2 else int(r.integers(6,8)),endpoint=False)+turn:
            t+=r.uniform(-.2,.2); L=r.uniform(6.5,12.2) if kind==2 else r.uniform(6.5,10); w0,w1=(2.5,1.25) if kind==2 else (3.2,1.1)
            for q in np.linspace(.35,1,5): B.append((16+L*q*np.cos(t),16+L*q*np.sin(t),w0-w1*q+(.55 if q==1 else 0)))
            if r.random()<.65 and kind==2: B.append((16+(L+2.7)*np.cos(t),16+(L+2.7)*np.sin(t),.8))
            elif r.random()<.35: far.append((16+(L+3.6)*np.cos(t),16+(L+3.6)*np.sin(t),1.1))
    for bx,by,br in B: f+=((br*br)/((x-bx)**2+(y-by)**2+.01))**p
    for bx,by,br in far: f=np.maximum(f,np.where(np.hypot(x-bx,y-by)<br,2.5,0))
    on=(f>cut)&(np.hypot(x-16,y-16)<15.6); e=f-cut; o=np.zeros((n,n,4)); rim=(.42,.7,.9)[kind]; v=np.where(e<rim,205,232)
    v=np.where((np.roll(on,1,0)==0)&on|(np.roll(on,1,1)==0)&on,255,v); v=np.where((np.roll(on,-1,0)==0)&on|(np.roll(on,-1,1)==0)&on,182,v)
    o[...,0]=o[...,1]=o[...,2]=v; o[...,3]=np.where(on,np.where(e<rim,205,232),0)
    for q in range(3): gx,gy=int(r.uniform(11,18)),int(r.uniform(10,17)); o[gy,gx:gx+int(r.integers(2,5))]=(255,255,255,255)
    put(f'{name}_{k}',o)
for k in range(4): splat('soft',k,0); splat('splat',k,1); splat('burst',k,2)
def glass(pts):
    n=8; o=np.zeros((n,n,4)); c=np.array(pts,float)
    for y in range(n):
        for x in range(n):
            p=np.array([x+.5,y+.5]); m=min(((b-a)[0]*(p-a)[1]-(b-a)[1]*(p-a)[0])/np.hypot(*(b-a)) for a,b in zip(c,np.roll(c,-1,0)))
            if m>0: o[y,x]=(255,255,255,238) if m<1 else (228,243,255,150) if (x+y)%5 else (255,255,255,215)
    return o
for i,p in enumerate([[(1,1),(7,3),(3,7.5)],[(.5,3),(4,.5),(7.5,5),(3,6.5)],[(2,.5),(5,1.5),(6.5,7.5)],[(1,2),(6.5,.5),(7.5,3.5),(4,7)],[(.5,.5),(7.5,2),(5,6.5),(1.5,5)]]): put(f'shard_{i}',glass(p))
# better versions of the game's own
put('crit',shape(['...#...','...#...','..#w#..','##www##','..#w#..','...#...','...#...'],('c88a3a','ffc86a','ffe9b0','ffffff'),None,{'w':'ffffff'})); put('magic',shape(['...#...','.#.#.#.','..#w#..','##www##','..#w#..','.#.#.#.','...#...'],('5a3ad8','8a7aff','c0d0ff','ffffff'),None,{'w':'f4faff'}))
put('storm',shape(['..###..','.#####.','#######','#######','...yy..','..yy...','..y....'],('2c2c38','4a4a5a','6e6e82','a0a0b4'),'14141c',{'y':'ffd83a'}))
for k,r in enumerate((['..##','.###','###.','##..'],['####','####','####'],['.#.','###','###','.#.'],['.##.','#..#','..##','.##.'])): put(f'confetti_{k}',shape(r,W))
hot=('ffffff',)*4; put('hot',shape(['.#.','###','.#.'],hot))
print(len(ALLN),'sprites')
if len(sys.argv)>2:
    names=sorted(ALLN); C=15; q=72; s=Image.new('RGB',(C*q,(len(names)//C+1)*(q+12)),(70,84,110)); from PIL import ImageDraw; d=ImageDraw.Draw(s)
    for i,n in enumerate(names):
        im=Image.open(f'{OUT}/{n}.png'); k=max(1,64//im.width); im=im.resize((im.width*k,im.height*k),0); X,Y=i%C*q+4,i//C*(q+12)+2; s.paste(im,(X,Y),im); d.text((X,Y+66),n[:12],fill=(255,255,255))
    s.save(sys.argv[2])
