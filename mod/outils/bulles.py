#!/usr/bin/env python3
"""Les signes des bulles d'objets (Bulles.java), nets à toutes les tailles d'interface. python3 outils/bulles.py (il faut rsvg-convert).
Un nouveau signe : une ligne à la fin de S, et le même nom à la fin de SIGNES dans Bulles.java."""
import io, subprocess
from pathlib import Path
from PIL import Image
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/bulles'
D.mkdir(parents=True, exist_ok=True)
S = {
 'souris': '<path fill="none" stroke="#fff" stroke-width="1.7" d="M12 1.500a6.500 6.500 0 0 1 6.500 6.500v8a6.500 6.500 0 0 1-13 0V8A6.500 6.500 0 0 1 12 1.500zM5.500 10h13M12 1.500V10"/>',
 'gauche': '<path d="M11 2.500V9H6.500V8A5.500 5.500 0 0 1 11 2.500z"/>',
 'droite': '<path d="M13 2.500V9h4.500V8A5.500 5.500 0 0 0 13 2.500z"/>',
 'etoile': '<path d="M12 1.800l3.100 6.600 7.200.9-5.300 5 1.400 7.200L12 18l-6.400 3.500L7 14.300l-5.300-5 7.200-.9z"/>',
 'glyphe': '<path d="M12 1.500 14.300 9.700 22.500 12 14.300 14.300 12 22.500 9.700 14.300 1.500 12 9.700 9.700z"/>',
 'chasse': '<path fill="none" stroke="#fff" stroke-width="2" stroke-dasharray="3.200 2.400" d="M12 2.500 20.500 12 12 21.500 3.500 12z"/>',
 'lien': '<path fill="none" stroke="#fff" stroke-width="2.400" stroke-linecap="round" d="M10 14a4.500 4.500 0 0 0 6.400 0l3.200-3.200a4.500 4.500 0 0 0-6.400-6.400L12 5.600M14 10a4.500 4.500 0 0 0-6.400 0l-3.200 3.200a4.500 4.500 0 0 0 6.400 6.400L12 18.400"/>',
 'cristal': '<path fill-rule="evenodd" d="M12 1.500 20.500 12 12 22.500 3.500 12zM12 5.200 6.600 12H12z"/>',
}
for e, g in [(e, g) for g in ("", "g") for e in range(1, 11)]:                      # « g » : les grandes fenêtres, un huitième de plus (Suivi.PLUS)
    f = (e / 4 if e >= 3 else .6 if e == 2 else .5) * (1.125 if g else 1)
    for taille in (18, 24, 36):
        c = int(taille * f + .5)
        im = Image.new('RGBA', ((c + 2) * len(S), c), (255, 255, 255, 0))
        for i, d in enumerate(S.values()):
            png = subprocess.run(['rsvg-convert'], input=f'<svg xmlns="http://www.w3.org/2000/svg" width="{c}" height="{c}" viewBox="0 0 24 24" fill="#fff">{d}</svg>'.encode(), capture_output=True, check=True).stdout
            q = Image.open(io.BytesIO(png)).convert('RGBA')
            b = Image.new('RGBA', q.size, (255, 255, 255, 0))
            b.putalpha(q.split()[3])
            im.paste(b, (i * (c + 2), 0))
        im.save(D / f'signes_{taille}_{e}{g}.png', optimize=True)
        (D / f'signes_{taille}_{e}{g}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
