"""Des tuiles de flocons façon Minecraft : petites formes en pixels, répétables sans raccord visible."""
import numpy as np
from PIL import Image
F=[["#"],["#"],["##"],["#","#"],["##","##"],[".#.","###",".#."],["#.#",".#.","#.#"],["##.","###",".#."],[".##","##."]]
def tuile(l,h,n,formes,alpha,g):
    r=np.random.default_rng(g);a=np.zeros((h,l,4),np.uint8);a[...,:3]=(244,248,255);pts=[]
    while len(pts)<n:
        x,y=int(r.integers(l)),int(r.integers(h))
        if all(min(abs(x-p),l-abs(x-p))**2+min(abs(y-q),h-abs(y-q))**2>(l*h/n)*.42 for p,q in pts):pts.append((x,y))
    for x,y in pts:
        f=F[formes[int(r.integers(len(formes)))]];v=int(255*alpha*(.72+.28*r.random()))
        for j,li in enumerate(f):
            for i,c in enumerate(li):
                if c=='#':a[(y+j)%h,(x+i)%l]=(244,248,255,v)
    return Image.fromarray(a)
import sys
d=sys.argv[1]
tuile(220,220,80,[0,1,2,3],.55,3).save(d+'/neige-loin.png')
tuile(200,200,36,[2,3,4,5],.78,5).save(d+'/neige-milieu.png')
tuile(200,200,13,[4,5,7,8],.92,8).save(d+'/neige-pres.png')
