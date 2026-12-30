#!/usr/bin/env python3
"""Les lueurs et le grand marteau de la forge et de l'enchanteur (Forge.java). python3 outils/forge.py (il faut rsvg-convert)."""
import io, math, subprocess
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/tera'
FLOU = '{"texture": {"blur": true, "clamp": true}}\n'
def garder(nom, alpha):
    o = Image.new('RGBA', alpha.size, (255, 255, 255, 0))
    o.putalpha(alpha)
    o.save(D / f'{nom}.png', optimize=True)
    (D / f'{nom}.png.mcmeta').write_text(FLOU)
n = 256
halo = Image.new('L', (n, n))
for y in range(n):
    for x in range(n):
        halo.putpixel((x, y), int(255 * max(0, 1 - math.hypot(x - 127.5, y - 127.5) / 127.5) ** 1.8))
garder('halo', halo)
r = Image.new('L', (n * 2, n * 2))
d = ImageDraw.Draw(r)
for k in range(14):
    a = k * 2 * math.pi / 14
    w = .075 if k % 2 else .12
    d.polygon([(n, n)] + [(n + n * math.cos(a + s * w), n + n * math.sin(a + s * w)) for s in (-1, 1)], fill=255)
r = r.filter(ImageFilter.GaussianBlur(3)).resize((n, n), Image.LANCZOS)
garder('rayons', Image.composite(r, Image.new('L', (n, n)), halo.point(lambda v: min(255, int(v * 1.3)))))
svg = '<svg xmlns="http://www.w3.org/2000/svg" width="192" height="192" viewBox="0 0 24 24" fill="#fff"><g transform="rotate(-42 12 12)"><path d="M4 2.500h13.500l3 3.700-3 3.800H4z"/><rect x="10.100" y="10" width="3.800" height="13" rx="1.200"/></g></svg>'
garder('marteau', Image.open(io.BytesIO(subprocess.run(['rsvg-convert'], input=svg.encode(), capture_output=True, check=True).stdout)).convert('RGBA').split()[3])
