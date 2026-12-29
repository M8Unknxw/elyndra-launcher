#!/usr/bin/env python3
"""Les petits signes des fenêtres façon TERA (Tera.java), nets à toutes les tailles d'interface. python3 outils/tera.py"""
from pathlib import Path
from PIL import Image, ImageDraw
D=Path(__file__).resolve().parent.parent/'src/client/resources/assets/elyndra/textures/gui/tera';D.mkdir(parents=True,exist_ok=True);S=16
def ligne(d,l,w,f=255):
    p=[(x*S,y*S) for x,y in l];d.line(p,fill=f,width=int(w*S),joint='curve')
    for x,y in p:d.ellipse([x-w*S/2,y-w*S/2,x+w*S/2,y+w*S/2],fill=f)
def poly(d,l,f=255):d.polygon([(x*S,y*S) for x,y in l],fill=f)
def rond(d,x,y,r,f=255):d.ellipse([(x-r)*S,(y-r)*S,(x+r)*S,(y+r)*S],fill=f)
def echange(d):ligne(d,[(6,12.5),(24,12.5)],3);poly(d,[(22,5.5),(31,12.5),(22,19.5)]);ligne(d,[(12,24.5),(30,24.5)],3);poly(d,[(14,17.5),(5,24.5),(14,31.5)])
def croix(d):ligne(d,[(7,7),(29,29)],3.4);ligne(d,[(29,7),(7,29)],3.4)
def coche(d):ligne(d,[(5,19.5),(13.5,28),(31,8.5)],4)
def attente(d):[rond(d,x,18,3.1) for x in(7,18,29)]
def alerte(d):poly(d,[(18,4),(33.5,31),(2.5,31)]);ligne(d,[(18,13.5),(18,21.5)],3.2,0);rond(d,18,26.5,1.9,0)
for e in range(1,11):
    f=e/4 if e>=3 else .6 if e==2 else .5
    for taille in(18,24,34):
        c=int(taille*f+.5);L=(echange,croix,coche,attente,alerte);im=Image.new('RGBA',((c+2)*len(L),c),(255,255,255,0))
        for i,q in enumerate(L):
            m=Image.new('L',(36*S,36*S),0);q(ImageDraw.Draw(m));m=m.resize((c,c),Image.LANCZOS);t=Image.new('RGBA',(c,c),(255,)*4);t.putalpha(m);im.paste(t,(i*(c+2),0))
        im.save(D/f'signes_{taille}_{e}.png',optimize=True);(D/f'signes_{taille}_{e}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
