def view(r,t,s): return {'rotation':list(r),'translation':list(t),'scale':[s]*3}
def sides(third,first,ground,fixed,mirror=False):
    m=lambda v:{'rotation':[v['rotation'][0],-v['rotation'][1],-v['rotation'][2]],'translation':v['translation'],'scale':v['scale']}
    return {'thirdperson_righthand':third,'thirdperson_lefthand':m(third) if mirror else third,'firstperson_righthand':first,'firstperson_lefthand':m(first) if mirror else first,'ground':ground,'fixed':fixed}
HANDHELD=sides(view((0,-90,55),(0,4,.5),.85),view((0,-90,25),(1.13,3.2,1.13),.68),view((0,0,0),(0,2,0),.5),view((0,180,0),(0,0,0),1),True)
def thing(lift,third_s,first_r,first_t,first_s,ground_s=.5,fixed_s=.85,third_t=(0,3,1),fixed_r=(0,180,0)):
    return sides(view((lift,0,0),third_t,third_s),view(first_r,(first_t[0]-1.3,first_t[1]-.2,first_t[2]),round(first_s*.86,3)),view((0,0,0),(0,2.5,0),ground_s),view(fixed_r,(0,0,0),fixed_s))
CLS=dict(
 orb=thing(50,.50,(0,-20,0),(0,3.4,0),.60), food=thing(54,.55,(6,-28,0),(0,3.4,0),.62), bowl=thing(60,.60,(12,-20,0),(0,3.6,0),.68),
 bucket=thing(60,.52,(10,-28,0),(0,2.4,0),.62,third_t=(0,1.5,1)), bottle=thing(60,.55,(4,-20,0),(0,3.0,0),.62), bar=thing(70,.5,(10,-40,0),(0,3.4,0),.62),
 gem=thing(66,.5,(0,-25,0),(0,3.2,0),.60), small=thing(66,.5,(4,-30,0),(0,3.2,0),.60), heap=thing(66,.5,(16,-25,0),(0,3.8,0),.66), totem=thing(20,.5,(0,-24,0),(0,3.0,0),.60),
 book=thing(34,.55,(0,-34,0),(0,3.2,0),.66), flat=thing(66,.55,(0,-24,0),(0,3.2,0),.66), ride=thing(66,.5,(14,-40,0),(0,3.2,0),.62), stick=HANDHELD, hand=HANDHELD,
 thing=thing(66,.5,(4,-30,0),(0,3.2,0),.60), block=thing(66,.45,(8,-35,0),(0,3.0,0),.52,fixed_s=.9))

# inventory: a gentle three-quarter view of the real thing
GUI=dict(orb=view((14,-24,0),(0,0,0),1.35),food=view((16,-28,0),(0,0,0),1.12),bowl=view((26,-20,0),(0,1.2,0),1.12),bucket=view((22,-28,0),(0,-.2,0),1.0),bottle=view((12,-20,0),(0,0,0),1.12),bar=view((24,-38,0),(0,.4,0),1.12),
 gem=view((14,-24,0),(0,0,0),1.12),small=view((18,-28,0),(0,.2,0),1.18),heap=view((26,-24,0),(0,2.4,0),1.22),totem=view((8,-22,0),(0,0,0),1.05),book=view((14,-32,0),(0,0,0),1.08),flat=view((8,-18,0),(0,0,0),1.1),ride=view((24,-36,0),(0,1,0),1.0),
 stick=view((0,0,0),(0,0,0),1.0),hand=view((0,0,0),(0,0,0),1.0))
