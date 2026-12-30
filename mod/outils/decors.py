#!/usr/bin/env python3
"""Les petits dessins derrière la forge, l'enchanteur, la banque, le courrier, les voyages, la ville et les Voies (Decors.java), blancs, rangés avec ceux d'ambiances.py. python3 outils/decors.py (il faut rsvg-convert)."""
import io, math, subprocess
from pathlib import Path
from PIL import Image
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/ambiance'
def rond(r, n, f): return ' '.join(f(i * 360 / n) for i in range(n))
trait = 'fill="none" stroke="#fff" stroke-linecap="round" stroke-linejoin="round"'
barbe = ' '.join(f'M{30 + i * 9} {100 - i * 9}L{(22 if i % 2 else 26) + i * 10} {66 - i * 7}' for i in range(7))
S = {
 'plume': '<path d="M14 118C16 70 44 22 114 10 112 40 104 50 94 56L106 56C96 74 84 80 72 82L82 86C66 98 48 98 34 94Z" opacity=".85"/><path d="M8 124C30 90 60 56 100 24" fill="none" stroke="#fff" stroke-width="4" stroke-linecap="round"/>',
 'enveloppe': f'<rect x="10" y="28" width="108" height="74" rx="6" opacity=".5"/><g {trait} stroke-width="5"><rect x="10" y="28" width="108" height="74" rx="6"/><path d="M12 32L64 74 116 32M14 100L48 64M114 100L80 64"/></g>',
 'rose': '<g>' + rond(0, 4, lambda a: f'<path d="M64 2L74 54 64 64Z" transform="rotate({a} 64 64)"/><path d="M64 2L54 54 64 64Z" opacity=".45" transform="rotate({a} 64 64)"/>') + rond(0, 4, lambda a: f'<path d="M64 26L71 57 57 57Z" opacity=".6" transform="rotate({a + 45} 64 64)"/>') + f'</g><circle cx="64" cy="64" r="44" {trait} stroke-width="2.5"/><circle cx="64" cy="64" r="50" {trait} stroke-width="1.5"/>',
 'banniere': '<rect x="26" y="4" width="76" height="6" rx="3"/><path fill-rule="evenodd" d="M34 10H94V108L64 90 34 108ZM64 30L71 45 87 47 75 58 78 74 64 66 50 74 53 58 41 47 57 45Z"/>',
 'lanterne': f'<path d="M40 40H88L96 100H32Z" opacity=".55"/><g {trait} stroke-width="5"><path d="M40 40H88L96 100H32ZM50 26H78L88 40H40ZM54 26C54 10 74 10 74 26M64 40V100"/></g><ellipse cx="64" cy="74" rx="11" ry="17"/>',
 'volant': f'<g {trait}><circle cx="64" cy="64" r="56" stroke-width="2"/><circle cx="64" cy="64" r="46" stroke-width="4"/><circle cx="64" cy="64" r="13" stroke-width="4"/></g><circle cx="64" cy="64" r="6"/>' + rond(0, 6, lambda a: f'<g transform="rotate({a + 30} 64 64)"><rect x="62.4" y="18" width="3.2" height="33"/><circle cx="64" cy="12" r="4"/></g>'),
 'cercle': f'<g {trait}><circle cx="64" cy="64" r="60" stroke-width="2"/><circle cx="64" cy="64" r="48" stroke-width="2"/><rect x="30" y="30" width="68" height="68" stroke-width="1.8"/><rect x="30" y="30" width="68" height="68" stroke-width="1.8" transform="rotate(45 64 64)"/></g>' + rond(0, 12, lambda a: f'<circle cx="64" cy="10" r="2.6" transform="rotate({a} 64 64)"/>'),
 'rune0': f'<path d="M30 34C30 8 98 8 98 34 98 60 30 68 30 94 30 120 98 120 98 94M64 50V78" {trait} stroke-width="10"/>',
 'rune1': f'<path d="M24 40C44 12 84 12 104 40M24 88C44 116 84 116 104 88M24 64H104M64 40V88" {trait} stroke-width="10"/>',
 'rune2': f'<path d="M64 12L98 62 64 114 30 62ZM64 44V82" {trait} stroke-width="10"/>',
 'cachet_g': '<path d="M62 8L50 34 66 58 48 80 60 120C44 114 34 116 26 102 8 94 16 78 6 64 14 48 8 34 26 26 34 10 48 14 62 8Z"/>',
 'cachet_d': '<path d="M66 8C80 14 92 8 100 24 118 32 112 48 122 62 114 78 118 92 102 100 94 118 80 112 66 120L54 80 72 58 56 34Z"/>',
}
for nom, corps in S.items():
    svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="128" height="128" viewBox="0 0 128 128" fill="#fff">{corps}</svg>'
    a = Image.open(io.BytesIO(subprocess.run(['rsvg-convert'], input=svg.encode(), capture_output=True, check=True).stdout)).convert('RGBA').split()[3]
    o = Image.new('RGBA', a.size, (255, 255, 255, 0)); o.putalpha(a); o.save(D / f'{nom}.png', optimize=True)
    (D / f'{nom}.png.mcmeta').write_text('{"texture": {"blur": true, "clamp": true}}\n')
p = Image.new('RGB', (len(S) * 110, 110), (14, 25, 39))
for i, f in enumerate(S): im = Image.open(D / f'{f}.png').resize((100, 100)); p.paste(im, (i * 110 + 5, 5), im)
p.save('/tmp/planche-decors.png')
