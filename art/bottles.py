"""Empty glass bottles and their corks, sculpted with the little kit in art/kit. The liquid is drawn by the mod itself."""
import sys,os,json
HERE=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,HERE+'/kit')
from kit import *
from display import CLS,GUI
OUT=HERE+'/out'; NS='better_potions_particles'

from kit import *
def bottle(s,liquid=None,tint=-1,c0='ffffff',c1='d8d8d8',level=8.6,body='round',cork='a8703c',glow=False,neck=None,glass='dff1fb'):
    pts={'round':[(2,2.4),(2.8,3.7),(4.6,4.6),(6.6,4.6),(8.6,3.5),(9.6,1.9),(12.2,1.6),(12.5,2.2),(13,2.2)],'jar':[(2,3.6),(2.6,4.2),(8.6,4.2),(9.8,2.4),(11.6,2.2),(12,2.7),(12.6,2.7)],'flask':[(2,3.9),(2.8,4.5),(4.4,4.2),(8.8,1.9),(12.2,1.6),(12.5,2.2),(13,2.2)]}[body]
    inner=[(y+(.7 if i==0 else 0),max(.3,r-.75)) for i,(y,r) in enumerate(pts)]
    s.add(lathe(8,8,pts),glass,.02,a=.21); 
    if liquid:
        level=2.9+(level-2.9)*s.fill
    if liquid and s.fill<=0: s.cut(lathe(8,8,inner))
    elif liquid:
        s.cut(lathe(8,8,inner)); m=lathe(8,8,inner)&(Y<level); s.add(m,c0,.03,a=1.0,tint=tint,glow=glow); s.fade(m,c1,c0,up(2,level)*.7+noise(5,1.3)*.4,.03); s.spots('ffffff',4,(.3,.5),where=(Y>level-3)&m)
    else: s.cut(lathe(8,8,inner))
    s.paint(lathe(8,8,pts)&~lathe(8,8,inner)&(X<5.2)&(X>4.2)&(Z>10)&(abs(Y-6.2)<1.5),'ffffff',.01,a=.62)
    s.paint((Y>pts[-2][0])&s.on,'eef8ff',.02,a=.55)
    if cork and s.fill==1: s.add(rod(8,8,1.3,11.6,14.2,1.5),cork)
G=bottle
def glass(body,tint='dff1fb',extra=None):
    def f(s):
        s.fill=0; G(s,1,-1,body=body,glass=tint,cork=None)
        if extra: extra(s)
    return f
A={'potion_glass':glass('round'),'splash_potion_glass':glass('flask'),
 'lingering_potion_glass':glass('round','e6dcf8',lambda s:(s.add(ring(8,10,8,2.1,.5,'y'),'8a5ac8'),s.add(rod(8,8,1.3,11.6,13.4),'5a3a86'),s.add(ball(8,14,8,1.3),'c79dff'))),
 'experience_bottle_glass':glass('round','eaf7c8'),'dragon_breath_glass':glass('flask','f6e0f4'),'honey_bottle_glass':glass('jar'),
 'ominous_bottle_glass':glass('round','3a5a6a',lambda s:(s.paint(disc(8,6.4,1.6,11,14),'d9304a',glow=True),s.paint(disc(7.3,6.8,.45,11,14)|disc(8.7,6.8,.45,11,14),'14040a'))),
 'cork':lambda s:s.add(rod(8,8,1.3,11.6,14.2,1.5),'a8703c'),'cork_dark':lambda s:s.add(rod(8,8,1.3,11.6,14.2,1.5),'6a3a2a'),
 'lid':lambda s:(s.add(rod(8,8,2.7,11.8,13.2),'e8d8b0'),s.paint(rod(8,8,3,12.8,14),'c9a878'))}
if __name__=='__main__':
    for n,f in A.items():
        s=Sculpt(n); f(s); s.gloss=.9 if 'glass' in n else .1; e,z=s.save(OUT,{}); print(n,e,z)
