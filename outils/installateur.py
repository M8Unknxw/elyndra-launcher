"""Les deux images de la fenêtre d'installation (build/installer.nsh) : village de Noël, et nuit le reste de l'année.

  python3 outils/installateur.py      (pip install pillow numpy scipy fonttools brotli)

620 x 380 points, dessinés en double. Le texte est dans l'image ; la barre est posée par-dessus par l'installateur.
"""
import io
import os
from fontTools.ttLib import TTFont
from PIL import Image, ImageDraw, ImageFont

RACINE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
E = os.path.join(RACINE, 'app/assets/elyndra')
SORTIE = os.path.join(RACINE, 'build/installateur')
os.makedirs(SORTIE, exist_ok=True)


def police(graisse, taille):
    f = TTFont(os.path.join(E, f'fonts/inter-latin-{graisse}-normal.woff2'))
    f.flavor = None
    b = io.BytesIO()
    f.save(b)
    b.seek(0)
    return ImageFont.truetype(b, taille)


logo = Image.open(os.path.join(E, 'img/logo.webp')).convert('RGBA').resize((600, 402), Image.LANCZOS)
for nom, fond in (('noel', 'img/noel/village-0.webp'), ('nuit', 'img/fond.webp')):
    i = Image.open(os.path.join(E, fond)).convert('RGB')
    k = max(1240 / i.width, 760 / i.height)
    i = i.resize((round(i.width * k), round(i.height * k)), Image.LANCZOS)
    x = (i.width - 1240) // 2
    i = i.crop((x, 0, x + 1240, 760)).convert('RGBA')
    bande = Image.new('RGBA', (1240, 208), (12, 15, 27, 219))
    i.alpha_composite(bande, (0, 552))
    i.alpha_composite(logo, (320, 76))
    d = ImageDraw.Draw(i)
    d.text((64, 668), "Elyndra s'installe…", font=police(600, 34), fill=(255, 255, 255), anchor='ls')
    d.text((1176, 668), "Le launcher s'ouvrira tout seul.", font=police(400, 26), fill=(201, 205, 219), anchor='rs')
    i.convert('RGB').save(os.path.join(SORTIE, nom + '.jpg'), quality=92, subsampling=0)
