"""TwixRPG • native 32px sprite source. Run from project root with Pillow."""
from PIL import Image,ImageDraw,ImageFont,ImageFilter
from math import sin,cos,pi
from io import BytesIO
from zipfile import ZipFile,ZIP_DEFLATED,ZipInfo
import json,hashlib

def pal(s):return ['#'+c for c in s.split()]
G=pal('103337 16654a 22a15f 65dd63 c5ff76 f3ffdb')
A=pal('142849 22518c 157eb1 19d5d6 87fff3 edffff')
Y=pal('492039 95452c db7a2f ffc04b fff49c fffff1')
P=pal('220f41 48206d 7632bc b062ff edaaff fdf1ff')
R=pal('480f39 932553 d53463 ff6368 ffb68e fff4dd')
S=pal('18152f 342958 51487d 847ea9 b2cbe4 fefffd')
K='#100c22'
W='#ffffff'
sprites={}
def reset():
 global im,d
 im=Image.new('RGBA',(32,32))
 d=ImageDraw.Draw(im)
reset()
def L(pts,c,w=1):d.line(pts,c,w,joint='curve')
def B(x,y,u,v,c):d.rectangle((x,y,u,v),c)
def C(x,y,r,c):d.ellipse((x-r,y-r,x+r,y+r),c)
def F(pts,c):d.polygon(pts,c)
def D(x,y,w,h,c):F([(x,y-h),(x+w,y),(x,y+h),(x-w,y)],c)
def star(x,y,p=Y,r=3):
 D(x,y,r-1,r,p[3]);L([x,y-r,x,y+r],p[4]);L([x-r+1,y,x+r-1,y],p[4]);d.point((x,y),W)
def gem(x,y,r,p):
 D(x,y,r,r+1,p[0]);D(x,y,r-1,r,p[2])
 F([(x,y-r),(x-r+1,y),(x,y+1),(x+r-2,y)],p[3])
 F([(x,y-r),(x-r+1,y),(x-1,y)],p[4]);L([x,y+1,x,y+r-1],p[1]);d.point((x-1,y-1),W)
def orb(x,y,r,p):
 for i,(dx,dy,dr) in enumerate([(0,0,0),(0,0,1),(0,-1,2),(-1,-2,3),(-2,-3,5)]):
  if r>dr:C(x+dx,y+dy,r-dr,p[i])
 L([x-r+2,y,x-r+3,y-3,x-r+5,y-4],W,2)
 L([x+2,y+r-2,x+4,y+r-3],p[3])
def leaf(x,y,q=1,p=G,z=1):
 def poly(coords,c):F([(x+q*a,y+z*b) for a,b in coords],c)
 poly([(0,0),(1,-6),(5,-9),(11,-10),(9,-4),(6,-1)],p[1])
 poly([(0,-1),(2,-6),(6,-8),(10,-9),(6,-4)],p[3])
 poly([(0,0),(4,-5),(9,-8),(5,-4)],p[4])
def stem(x,y,p=G):
 L([x,y,x-1,y-6,x+2,y-12],p[1],4);L([x-1,y,x-2,y-6,x+1,y-12],p[4])
 leaf(x,y-6,-1,p);leaf(x,y-3,1,p)
def ring(x,y,r,p):
 for i in range(3):d.arc((x-r+i,y-r+i,x+r-i,y+r-i),0,360,p[[1,3,4][i]])
def save(id):
 # one-pixel silhouette, no semi-transparent edge pixels
 a=im.getchannel('A');out=Image.new('RGBA',im.size,K);out.putalpha(a.filter(ImageFilter.MaxFilter(3)))
 out.alpha_composite(im)
 assert id not in sprites and a.getbbox()
 sprites[id]=out
 reset()
def shaft(p=S,end=22):
 for ofs,col,w in [(0,K,6),(0,p[1],4),(-1,p[3],2),(-2,p[4],1)]:
  L([3,28+ofs,end,31-end+ofs],col,w)
 for a in (5,12,end-3):
  L([a-2,29-a,a+2,33-a],Y[1],3);L([a-2,28-a,a+2,32-a],Y[3],2)
 gem(4,27,3,Y)
def crown(p,t):
 if t==0:
  leaf(17,14,-1,G);leaf(19,15,1,G,-1)
 elif t==1:
  for x,y in [(12,9),(23,20),(16,5),(27,16)]:gem(x,y,3,S)
 elif t==2:
  ring(21,10,8,Y);star(12,5,A);star(27,18,A)
 elif t==3:
  for x,y in [(12,7),(25,20)]:gem(x,y,4,A)
  D(21,10,9,9,A[2]);D(21,10,7,7,S[0])
 else:
  F([(7,4),(11,16),(16,20),(27,23),(30,15),(24,18),(14,9),(15,2),(10,9)],P[1])
  L([7,4,12,15,17,19,27,22,30,15],R[3],2);star(18,3,R)
 L([13,8,15,15,23,18,27,14],Y[2],3);L([12,7,16,14,24,17,27,14],Y[4])
 gem(22,9,6,p);star(24,6,p,2)
for t,(name,metal,p) in enumerate(zip(['wood','stone','iron','diamond','netherite'],[Y,S,S,A,P],[G,P,R,A,R])):
 shaft(metal,18);crown(p,t);save('mage/staff_'+name)
B(4,6,27,28,S[0]);B(6,4,25,26,S[2]);B(8,6,23,24,P[0])
for x in (4,24):
 B(x,6,x+3,27,S[3]);B(x,6,x,26,S[4])
 for y in (6,23):B(x-1,y,x+4,y+2,Y[3])
B(3,4,28,6,S[3]);L([4,4,27,4],S[5]);B(5,26,26,28,S[1])
F([(8,21),(9,15),(13,18),(16,9),(21,17),(23,14),(22,22),(17,24),(12,24)],A[2])
gem(16,18,5,A);star(16,18,A,3);D(16,7,5,4,Y[3]);D(16,7,3,3,P[2]);star(16,7,P,2)
save('mage/furnace')
for axe in (False,True):
 shaft(Y,23)
 F([(6,9),(12,4),(21,6),(25,10),(22,13),(15,9)],G[2])
 L([6,9,12,4,21,6,26,11],G[4],2)
 if axe:
  F([(9,3),(20,7),(27,18),(21,21),(13,19),(7,13),(5,7)],G[1])
  F([(8,5),(17,8),(23,18),(15,16),(9,11)],G[3])
  L([5,6,8,14,14,19,21,21,27,18],A[4],3);L([5,5,9,13,15,18,23,19],W)
 else:
  F([(21,8),(27,11),(28,20),(24,24),(24,15),(19,12)],G[3]);L([27,11,28,20,24,24],A[5],2)
 gem(21,10,4,Y);star(6,16,G);save('botanic/'+('axe2' if axe else 'hoe2'))
orb(16,14,11,A);leaf(15,26,-1);leaf(16,26);gem(16,24,4,Y);star(17,13,G,6);star(27,6)
save('botanic/nature_sphere')
for x in (11,18):leaf(x,14,1 if x>15 else -1)
B(5,12,26,28,Y[0])
for x in range(6,26,5):
 B(x,14,x+3,27,Y[1]);B(x,14,x+1,24,Y[2])
for y in (12,23):B(4,y,27,y+2,Y[3]);L([5,y,26,y],Y[4])
gem(16,19,5,G);save('botanic/compost')
for id,p in [('life_juice',R),('herbal_shield',G)]:
 orb(16,19,11,A);B(12,5,20,14,A[3]);B(13,2,19,7,Y[2]);B(10,7,22,9,A[4])
 C(16,20,9,p[1]);C(16,19,8,p[2]);B(10,14,22,17,p[3]);L([8,19,9,16,11,14],W,2)
 if p==R:F([(12,18),(14,17),(16,19),(18,17),(20,18),(20,21),(16,25),(12,21)],p[5])
 else:F([(12,18),(16,16),(20,18),(19,23),(16,25),(13,23)],G[4]);D(16,20,2,3,G[2])
 leaf(20,11);star(5,10,p);save('botanic/'+id)
for x in (9,16,23):
 L([x,9,15,28],Y[3],2)
 for y in range(6,16,4):D(x,y,3,4,Y[2]);D(x-1,y-1,2,2,Y[4])
leaf(15,24,-1);leaf(16,24);B(11,21,20,24,R[2]);gem(16,22,3,Y)
save('botanic/herbal_feed')
shaft(P,17)
L([10,10,11,17,15,21,22,22],P[2],4)
L([10,10,11,17,15,21,22,22],P[4])
for x,y in [(19,3),(29,13),(27,5)]:
 L([x-9,y+9,x-1,y+1],S[1],4);L([x-9,y+8,x-1,y],P[3],2)
 F([(x+1,y-1),(x-6,y+1),(x-1,y+6)],P[2])
 L([x-5,y+1,x+1,y-1,x-1,y+4],P[4])
 L([x-4,y+4,x,y],W)
gem(14,18,4,R);star(6,8,P);save('shadow/trident')
# Magic glyphs
def heart(x,y,p):
 for i in range(3):
  r=5-i
  for u in (-5,5):C(x+u,y-3,r,p[1+i])
  F([(x-10+i,y-2),(x+10-i,y-2),(x,y+10-i*2)],p[1+i])
 L([x-8,y-3,x-6,y-6,x-4,y-6],p[5],2)
def shield(p):
 for a in range(4):
  F([(5+a,7+a),(16,3+a),(27-a,7+a),(25-a,20),(16,29-a),(7+a,20)],p[[1,4,3,1][a]])
 F([(16,7),(23,9),(21,19),(16,24)],p[2])
def wings(p):
 for q in (-1,1):
  for i in range(3):
   x=16+q*(14-2*i);y=3+i*6
   F([(16,14+i*3),(x,y),(x-q,y+7),(16,25)],p[1])
   L([16,13+i*4,x,y,x-q,y+4],p[3],2)
   L([16,13+i*4,x,y],p[4])
def feather(p):
 F([(5,25),(7,14),(16,5),(28,3),(25,15),(17,23)],p[2])
 F([(6,23),(8,14),(16,5),(28,3)],p[4])
 for a in (10,15,20):L([a,33-a,a+6,35-a],K,2)
 L([3,29,13,17,23,8],p[1],3);L([3,28,13,16,23,8],W)
def eye(p):
 F([(2,16),(10,8),(20,7),(29,15),(22,23),(11,24)],p[1])
 L([2,16,10,8,20,7,29,15],p[4],2);L([2,16,11,24,22,23,29,15],p[3],2)
 C(16,15,7,p[3]);D(16,15,3,7,p[0]);star(19,12,p,2)
def flower(x,y,p):
 for i in range(6):
  u=x+round(8*cos(i*pi/3));v=y+round(8*sin(i*pi/3))
  C(u,v,5,p[1]);C(u,v-1,4,p[3]);C(u-1,v-2,2,p[4])
 gem(x,y,6,Y)
def plus(x,y,p):
 for i in range(3):
  B(x-4+i,y-10+i,x+4-i,y+10-i,p[i+1]);B(x-10+i,y-4+i,x+10-i,y+4-i,p[i+1])
 L([x-8,y-2,x-2,y-2,x-2,y-8],W)
def boot(p):
 F([(15,5),(27,5),(23,22),(18,27),(4,27),(4,22),(13,18)],p[1])
 F([(17,8),(25,8),(21,21),(6,24),(14,18)],p[3])
 L([5,25,17,25,22,22],p[4],2);B(13,4,28,8,p[2]);L([13,4,28,4],p[4]);gem(19,14,4,Y)
def streak(p):
 for i in range(3):L([2,7+i*4,12-i*2,7+i*4],p[3+i%2],2)
def sword(p):
 shaft(S,13)
 F([(9,18),(21,5),(29,2),(26,11),(14,23)],p[1])
 F([(10,18),(21,5),(29,2),(13,20)],p[3]);L([11,20,28,3],p[5],2)
 L([5,12,9,19,18,26],Y[2],4);L([4,11,10,18,19,25],Y[4])
 gem(12,19,4,p)
def tree(x,y,p):
 L([x,y-12,x,y],Y[1],4)
 for i in range(3):
  r=8-i*2
  F([(x-r,y-4-i*5),(x,y-14-i*4),(x+r,y-4-i*5)],p[1+i])
  L([x-r,y-4-i*5,x,y-14-i*4],p[4],2)
def b(i):save('botanic/skill_'+str(i))
stem(15,28);star(18,7,G,5);star(6,8);b(1)
for y in (24,18,12):L([5,y,14,y+3,25,y-2],Y[2],4);L([5,y-2,14,y+1,25,y-4],Y[4])
leaf(15,12);star(8,6,G);b(2)
for x,y,q,p in [(15,28,-1,G),(15,21,1,A),(14,15,-1,G),(15,12,1,G)]:leaf(x,y,q,p)
L([13,29,16,11],G[4],2);b(3)
for x in (5,15,25):L([16,18,x,25,x+1,29],Y[3],2)
eye(G);star(15,4);b(4)
shield(G);stem(16,23,Y);b(5)
for x in (10,21):C(x,10,6,A[2]);C(x,9,5,A[4])
orb(15,19,9,Y)
for x in (11,18):B(x,12,x+2,26,S[0])
B(22,17,24,19,K);star(27,10,Y);b(6)
for x,y,p in [(8,19,Y),(21,19,G),(16,8,Y)]:
 D(x,y,6,7,p[1]);D(x,y-1,5,5,p[3]);L([x-3,y,x,y-3],p[5],2)
b(7)
feather(G);streak(Y);b(8)
B(13,4,19,18,A[4]);F([(13,12),(4,25),(6,28),(26,28),(28,25),(19,12)],A[3])
F([(11,18),(6,25),(25,25),(21,18)],P[3]);B(11,4,21,6,Y[3]);star(17,21,P,4);leaf(20,12);b(9)
wings(G);orb(16,12,8,A);D(16,22,5,7,G[3])
for x in (12,19):B(x,11,x+1,15,K)
star(16,5,G);b(10)
B(12,14,20,27,Y[3]);B(13,14,16,26,Y[5]);F([(3,17),(6,8),(13,4),(20,4),(27,10),(29,17)],R[2])
for x,y in [(9,12),(16,8),(22,13)]:C(x,y,2,Y[5])
leaf(18,28);star(6,22,G);b(11)
stem(15,29)
for x,y in [(16,6),(8,9),(25,8)]:star(x,y,Y,4)
L([4,26,16,29,27,26],Y[2],2);b(12)
shield(G);C(16,14,6,P[3]);B(13,17,19,21,P[4])
for x in (12,18):B(x,13,x+2,15,K)
L([5,26,27,5],G[4],3);b(13)
shield(A);leaf(10,21);star(20,10,G,3);b(14)
flower(16,16,R);star(5,6,Y);b(15)
heart(15,16,G)
for x,y in [(9,14),(14,11),(20,13)]:C(x,y,2,Y[4])
C(15,18,4,Y[4]);star(26,6,Y);b(16)
B(5,12,26,26,G[1]);B(4,11,27,15,G[3]);B(14,11,18,26,Y[3]);leaf(15,12,-1,Y);leaf(16,12,1,Y);gem(16,15,4,R);b(17)
tree(16,27,G);star(7,8,Y);star(24,12,Y);L([5,28,26,28],G[3],2);b(18)
heart(16,16,R);plus(19,18,G);star(5,6,Y);b(19)
ring(16,16,13,Y);leaf(15,25,-1,G);leaf(16,25,1,G);gem(16,13,8,A);star(16,12,Y,5);b(20)
tree(9,29,A);tree(22,29,G);tree(16,25,G);star(16,5,Y);save('botanic/forest')
orb(16,16,13,A);stem(16,26);star(17,8,Y);save('botanic/growth')
def m(name):save('mage/'+name)
wings(A);orb(16,19,8,Y);C(16,10,5,P[1]);star(16,20,Y,5);star(26,23);star(6,25);m('firefly')
F([(4,18),(6,6),(10,12),(15,1),(18,10),(29,3),(24,20)],R[2])
orb(14,19,10,R);C(14,19,7,Y[2]);C(13,20,5,Y[3]);L([9,21,12,17,15,17],Y[5],2);star(23,12);m('fireball')
wings(A);B(10,12,22,24,Y[2]);B(11,19,15,22,Y[3]);B(18,14,20,17,Y[3]);L([10,12,22,12,22,24],Y[4],2);L([11,18,21,18],Y[1],2);L([16,13,16,18],Y[1],2);star(16,6,P);m('build_flight')
feather(A);star(6,10,P);star(23,23,P,4);m('feather')
ring(16,16,11,P);orb(16,16,7,A)
for x,y in [(6,11),(24,7),(22,25)]:gem(x,y,4,Y)
m('magnet')
wings(R);gem(16,14,6,P);L([16,16,16,29],R[4],2);star(16,11,R);m('combat_flight')
shield(P);gem(16,15,6,A);star(16,15,A);star(25,6,P);m('barrier')
ring(16,16,11,R);F([(21,1),(7,15),(15,16),(9,30),(25,13),(17,13)],P[2]);L([21,1,11,14,17,15,9,30],P[4],2);star(24,22,R);m('rift')
D(16,16,13,14,P[1]);D(16,16,11,12,P[3]);D(16,16,9,10,K);L([16,26,16,7,21,13,11,18],R[4],2);star(16,4,R);m('rune')
for i in range(3):
 for q in (-1,1):
  x=16+q*(5+i*4);L([x-3*q,10-3*i,x,15,x-3*q,20+3*i],A[i+2],2)
gem(16,15,4,R);star(16,25,R);m('resonance')
def s(name):save('shadow/'+name)
for mode in ('','void_'):
 p=R if mode else P
 if mode:ring(15,15,12,P)
 for i in range(2):
  x=3+i*5;y=22+i*5
  F([(x,y),(x+5,y-12),(x+14,y-17),(28,3+i*5),(x+12,y-11)],p[2])
  L([x,y,x+7,y-9,28,3+i*5],p[4],2)
 star(9,20,p);s(mode+'slash')
 if mode:ring(15,15,12,P)
 for x,y in [(15,3),(27,15),(25,5)]:
  L([x-12,y+12,x,y],p[2],3);F([(x-8,y+3),(x+2,y-1),(x-2,y+8)],p[3]);L([x-11,y+11,x+2,y-1],p[5])
 s(mode+'spear')
 if mode: wings(P)
 sword(p);star(6,6,p);star(24,22,p,4);s(mode+'blade')
sword(S);s('sword')
boot(P);streak(P);s('speed')
for x in (4,14):
 L([x,5,x+11,15,x,26],P[2],6);L([x+2,4,x+13,15,x+2,26],P[4],2)
s('dash')
feather(P);L([5,28,26,28],P[3],2);s('landing')
for x,y in [(10,22),(21,11)]:
 C(x,y-3,5,P[3]);B(x-3,y,x+3,y+6,P[2]);B(x-2,y+3,x+2,y+3,P[4])
star(7,7,P);s('step')
eye(P);D(16,15,3,7,R[3]);star(16,6,R);s('mark')
for i in range(6):
 x=round(12*cos(pi*i/3));y=round(12*sin(pi*i/3))
 L([16,16,16+x,16+y],A[4],2);gem(16+round(x*.74),16+round(y*.74),3,P)
gem(16,16,5,A);s('slow')
boot(R);leaf(14,15,-1,P);s('haste')
wings(P);D(16,16,8,14,Y[3]);D(16,16,7,12,P[1]);gem(16,16,6,R);star(16,16,Y,4);s('awakening')

# Navigation emblems
def menu(id):save('menu/'+id)
def book(p):
 B(4,6,26,27,p[0]);B(5,5,26,25,Y[4]);B(5,4,26,22,p[1]);B(7,3,25,20,p[2])
 B(7,3,9,21,p[3]);L([6,4,25,4,25,20],p[4]);L([6,25,24,25],Y[2])
 for y in (7,16):B(4,y,10,y+2,Y[3])
def disk(p):
 C(16,16,13,p[1]);C(16,15,12,p[3]);C(16,15,10,p[0]);d.arc((4,3,28,27),185,305,p[5],2)
def crystal(p):
 F([(16,3),(26,18),(25,24),(18,29),(10,27),(6,21),(7,16)],p[1])
 F([(16,4),(23,18),(22,23),(15,27),(9,23),(8,17)],p[3])
 F([(16,5),(15,19),(9,22),(9,17)],p[4]);star(16,19,p,5)
for mode in ('back','next'):
 def arrow(pts,c):F([(31-x if mode=='next' else x,y) for x,y in pts],c)
 arrow([(2,16),(16,3),(16,10),(27,10),(29,16),(27,22),(16,22),(16,29)],P[1])
 arrow([(3,15),(15,4),(15,11),(27,11),(27,19),(15,19),(15,26)],P[3])
 arrow([(3,15),(15,4),(15,11),(27,11),(27,14)],P[4])
 gem(10 if mode=='next' else 21,15,4,Y);menu(mode)
F([(3,20),(8,15),(13,3),(23,2),(17,7),(24,15),(29,20)],P[2])
L([4,19,27,19],P[4],4);L([9,14,22,14],Y[3],3);gem(16,14,4,A)
for x in (11,19):B(x,22,x+2,25,A[4])
star(26,6,R);menu('mage')
leaf(15,27,-1);leaf(16,27);stem(16,23);gem(16,10,7,G);star(16,9,Y,4);menu('botanic')
shield(P);sword(S);star(6,5,P);menu('swordsman')
for x,y,p in [(7,17,G),(24,17,R),(16,12,P)]:
 C(x,y+6,5,p[1]);C(x,y,5,p[3]);L([x-2,y-2,x,y-3],p[5],2)
star(16,4,Y);menu('classes')
book(P);gem(17,12,6,A);star(17,11,Y);menu('spells')
book(Y);feather(A);menu('guide')
for x,y in [(6,8),(16,6),(26,8)]:L([16,24,16,18,x,y],G[2],3);gem(x,y,4,G)
gem(16,23,5,Y);menu('branches')
for x in (5,13,21):
 for y in (5,13,21):
  B(x,y,x+6,y+6,Y[1]);B(x,y,x+5,y+4,Y[3]);L([x,y,x+5,y],Y[4])
L([5,27,22,10],S[0],6);L([5,27,22,10],S[3],3)
F([(12,6),(16,2),(29,15),(25,20)],A[2]);L([13,6,16,3,28,15],A[5],2);gem(20,11,3,Y);menu('craft')
orb(16,19,10,G);B(12,6,20,11,A[4]);B(13,3,19,6,Y[2]);B(10,7,22,9,Y[3]);star(16,19,Y,6);star(26,9,G);menu('xp')
for i in range(3):
 x=5+8*i;y=19-i*5;B(x,y,x+5,26,P[2]);B(x,y,x+2,24,P[3]);B(x,y,x+5,y+1,P[4])
L([4,13,11,7,14,10,22,3],Y[3],2);star(23,4,Y);menu('levels')
disk(Y)
for x,y in [(16,7),(16,23),(8,15),(24,15)]:D(x,y,1,1,Y[4])
L([16,9,16,15,21,18],A[4],2);gem(16,15,3,P);menu('clock')
disk(S);F([(7,24),(13,12),(25,6),(19,18)],R[3]);F([(7,24),(13,12),(19,18)],A[4]);gem(16,15,3,Y);menu('compass')
for status,p in [('locked',R),('unlocked',G)]:
 x=16 if p==R else 10
 d.arc((x-7,3,x+7,20),180,360,S[4],4);L([x-6,11,x-6,17],S[4],4)
 if p==R:L([22,11,22,16],S[4],4)
 B(6,13,26,27,p[1]);B(7,13,25,24,p[3]);L([7,13,25,13],p[4],2)
 if p==R:C(16,18,3,K);B(15,18,17,23,K)
 else:L([10,18,14,22,22,15],W,3)
 menu(status)
shield(G);gem(16,15,6,Y);star(16,14,G);menu('bound')
F([(3,8),(11,15),(16,4),(21,15),(29,8),(25,26),(7,26)],Y[2])
L([3,8,11,15,16,4,21,15,29,8],Y[4],2);B(7,22,25,24,Y[4]);gem(16,19,5,R);menu('milestone')
for x in (9,16,23):
 L([x,9,15,28],G[3],2)
 for y in range(6,19,4):D(x,y,3,4,Y[2]);D(x-1,y-1,2,2,Y[4])
leaf(15,26,-1);leaf(16,26);menu('harvest')
B(5,22,26,27,Y[1]);L([5,22,26,22],Y[3],2);stem(15,21);star(16,5,G);menu('seed')
for x in (6,24):C(x,10,4,Y[1]);D(x,6,2,3,Y[4])
B(6,8,25,24,S[4]);B(7,8,16,20,Y[1]);B(9,14,11,16,K);B(20,14,22,16,K)
B(9,19,22,26,R[4]);B(11,21,13,23,R[1]);B(18,21,20,23,R[1]);menu('animals')
F([(3,10),(10,14),(17,7),(25,10),(29,17),(23,23),(14,22),(10,18),(3,23)],A[2])
L([4,11,10,15,17,8,24,10],A[4],2);L([13,19,22,21,27,17],Y[4],3);C(22,14,2,K);star(9,6,A);menu('fish')
heart(15,13,R);leaf(15,27,-1);leaf(16,27);menu('breed')
L([5,5,25,25],R[3],6);L([4,4,25,25],R[5],2);L([16,26,26,16],Y[3],3);sword(A);menu('pvp')
for p,id in [(G,'monster'),(P,'elite')]:
 if id=='elite':
  for x in (5,26):D(x,10,3,8,Y[3])
 B(6,7,25,26,p[1]);B(6,6,24,23,p[3]);B(6,6,24,10,p[2])
 for x in (9,18):B(x,14,x+4,16,p[0]);L([x,14,x+3,14],R[4],2)
 B(13,19,18,23,p[1]);B(15,18,16,20,K)
 if id=='elite':gem(16,8,4,R)
 menu(id)
crystal(A);menu('water')
for y in (6,13,20):
 B(5,y,26,y+6,Y[0]);B(5,y,25,y+4,Y[2]);L([6,y,25,y],Y[4])
leaf(17,18);menu('wood')
D(16,16,12,14,P[2]);D(16,16,10,12,P[1]);L([9,17,16,10,23,17],Y[3],4);B(14,12,18,23,Y[4]);star(16,7,Y);menu('upgrade')
crystal(P);star(16,18,A,5);star(6,9,R);star(25,6,P);menu('passive')

def png(img):
 buf=BytesIO();img.save(buf,format='PNG');return buf.getvalue()
pack='TwixRPG-1.21.11.zip'
with ZipFile(pack,'w') as z:
 def write(path,data):
  if isinstance(data,dict):data=json.dumps(data,ensure_ascii=False).encode()
  z.writestr(ZipInfo(path),data,compress_type=ZIP_DEFLATED)
 write('pack.mcmeta',{'pack':{'min_format':[75,0],'max_format':[75,0],'description':'§dTwixRPG §7✦ §fМаг • Мечник • Ботаник §8/ §b32×'}})
 write('pack.png',png(sprites['shadow/awakening'].resize((128,128),0)))
 for id,img in sprites.items():
  prefix='assets/twixrpg/'
  model='twixrpg:item/'+id
  handheld=id.startswith('mage/staff_') or id in ['botanic/hoe2','botanic/axe2','shadow/trident']
  write(prefix+'textures/item/'+id+'.png',png(img))
  write(prefix+'items/'+id+'.json',{'model':{'type':'minecraft:model','model':model}})
  write(prefix+'models/item/'+id+'.json',{'parent':'minecraft:item/'+('handheld' if handheld else 'generated'),'textures':{'layer0':model}})
print(len(sprites),hashlib.sha1(open(pack,'rb').read()).hexdigest())
sheet=Image.new('RGB',(1100,1600),'#100f20')
draw=ImageDraw.Draw(sheet)
def label(x,y,txt,size,color):
 draw.text((x,y),txt,font=ImageFont.truetype('DejaVuSans-Bold.ttf',size),fill=color)
label(42,22,'TwixRPG',36,'#fff0cb');label(780,38,'1.21.11   /   32 × 32 px',20,'#ada5d2')
y=92
for name,group,c in [('ПРЕДМЕТЫ',list(sprites)[:14],'#ffc965'),('БОТАНИК',list(sprites)[14:36],'#86f1b9'),('МАГ',list(sprites)[36:46],'#fe9aa5'),('МЕЧНИК',list(sprites)[46:61],'#c39aff'),('МЕНЮ',list(sprites)[61:],'#ffd585')]:
 label(44,y,name,21,c);y+=42
 for i,id in enumerate(group):
  x=44+i%11*93;v=y+i//11*96
  draw.rounded_rectangle((x,v,x+85,v+85),12,'#242138','#37344d')
  sheet.paste(sprites[id].resize((80,80),0),(x+3,v+3),sprites[id].getchannel('A').resize((80,80),0))
 y+=((len(group)+10)//11)*96+24
sheet.crop((0,0,1100,y+10)).save('TwixRPG-preview.png')
