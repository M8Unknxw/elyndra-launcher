import sys,math
from pathlib import Path
from PIL import Image, ImageDraw
D=Path(sys.argv[1]);D.mkdir(parents=True,exist_ok=True);S=16
def ligne(d,l,w=2.6,f=255):
    p=[(x*S,y*S) for x,y in l];d.line(p,fill=f,width=int(w*S),joint='curve')
    for x,y in p:d.ellipse([x-w*S/2,y-w*S/2,x+w*S/2,y+w*S/2],fill=f)
def poly(d,l,f=255):d.polygon([(x*S,y*S) for x,y in l],fill=f)
def rond(d,x,y,r,f=255):d.ellipse([(x-r)*S,(y-r)*S,(x+r)*S,(y+r)*S],fill=f)
def echange(d):
    ligne(d,[(6,12.5),(24,12.5)],3);poly(d,[(22,5.5),(31,12.5),(22,19.5)]);ligne(d,[(12,24.5),(30,24.5)],3);poly(d,[(14,17.5),(5,24.5),(14,31.5)])
def argent(d):
    rond(d,22,22.5,9.5);rond(d,22,22.5,6.8,0);rond(d,22,22.5,4.6)
    rond(d,14,13.5,11.3,0);rond(d,14,13.5,9.5);rond(d,14,13.5,6.8,0);poly(d,[(14,8.6),(18,13.5),(14,18.4),(10,13.5)])
def duel(d):
    # deux baguettes croisées, une étincelle au milieu
    ligne(d,[(7,31),(24,11)],3);ligne(d,[(29,31),(12,11)],3)
    for x in(26.5,9.5):
        poly(d,[(x,2.5),(x+4.6,8),(x,13.5),(x-4.6,8)])
def groupe(d):
    for x in(8.5,27.5):rond(d,x,13,4);d.pieslice([(x-7)*S,19*S,(x+7)*S,37*S],180,360,fill=255)
    rond(d,18,11,7.4,0);d.pieslice([6.5*S,17.5*S,29.5*S,43*S],180,360,fill=0);rond(d,18,11,5.6);d.pieslice([8.5*S,19.5*S,27.5*S,42*S],180,360,fill=255);d.rectangle([0,30.8*S,36*S,36*S],fill=0)
def ami(d):
    rond(d,14,11.5,5.8);d.pieslice([4*S,20*S,24*S,42*S],180,360,fill=255);d.rectangle([0,31*S,36*S,36*S],fill=0);ligne(d,[(28,12),(28,22)],3);ligne(d,[(23,17),(33,17)],3)
def profil(d):
    ligne(d,[(8,4.5),(28,4.5),(28,31.5),(8,31.5),(8,4.5)],2.6);rond(d,18,13,3.8);d.pieslice([12*S,18*S,24*S,30*S],180,360,fill=255);ligne(d,[(13,27.5),(23,27.5)],2)
for e in range(1,11):
    f=e/4 if e>=3 else .6 if e==2 else .5;c=max(8,int(32*f+.5));L=(echange,argent,duel,groupe,ami,profil);im=Image.new('RGBA',(c*len(L),c),(255,255,255,0))
    for i,q in enumerate(L):
        m=Image.new('L',(36*S,36*S),0);q(ImageDraw.Draw(m));m=m.resize((c,c),Image.LANCZOS);t=Image.new('RGBA',(c,c),(255,)*4);t.putalpha(m);im.paste(t,(i*c,0))
    im.save(D/f'signes_{e}.png',optimize=True);(D/f'signes_{e}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
