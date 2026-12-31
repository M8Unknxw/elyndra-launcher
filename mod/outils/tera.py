#!/usr/bin/env python3
"""Les signes des fenêtres façon TERA (Tera.java), nets à toutes les tailles d'interface. python3 outils/tera.py (il faut rsvg-convert).
Un nouveau signe : une ligne à la fin de S, et le même nom à la fin de SIGNES dans Tera.java."""
import io, subprocess
from pathlib import Path
from PIL import Image
D = Path(__file__).resolve().parent.parent / 'src/client/resources/assets/elyndra/textures/gui/tera'
D.mkdir(parents=True, exist_ok=True)
S = {
 'perso': '<circle cx="12" cy="7" r="4.2"/><path d="M3.5 21c0-5.2 3.6-8 8.5-8s8.5 2.8 8.5 8z"/>',
 'quete': '<path fill-rule="evenodd" d="M6 2h11.5A2.5 2.5 0 0 1 20 4.500V7h-3v12.500A2.500 2.500 0 0 1 14.500 22H5a3 3 0 0 1-3-3v-1.500h3V4.500zM8 7v1.800h6V7zm0 4v1.800h6V11zm0 4v1.800h4V15z"/>',
 'exploit': '<path d="M7 2h10v2h4v3c0 3-1.800 5-4.500 5.300A5.500 5.500 0 0 1 13.200 15v3H17v3.500H7V18h3.800v-3a5.500 5.500 0 0 1-3.300-2.700C4.800 12 3 10 3 7V4h4zM5 6v1c0 1.500.7 2.600 2 3.100V6zm14 0h-2v4.100c1.300-.5 2-1.600 2-3.100z" fill-rule="evenodd"/>',
 'collection': '<ellipse cx="6" cy="10" rx="2.200" ry="2.900"/><ellipse cx="18" cy="10" rx="2.200" ry="2.900"/><ellipse cx="9.600" cy="5.300" rx="2.100" ry="2.900"/><ellipse cx="14.400" cy="5.300" rx="2.100" ry="2.900"/><path d="M12 11c3 0 6.500 4.200 6.500 7.300 0 2-1.500 3-3.200 3-1.300 0-2-.7-3.300-.7s-2 .7-3.300.7c-1.700 0-3.200-1-3.200-3C5.500 15.200 9 11 12 11z"/>',
 'ville': '<path d="M2 21V9l2.200-2V4h2v2h1.600V4h2v5h4.400V4h2v2h1.600V4h2v3L22 9v12h-7v-4.500a3 3 0 0 0-6 0V21z"/>',
 'garde': '<path fill="none" stroke="#fff" stroke-width="2.200" stroke-linecap="round" stroke-linejoin="round" d="M9 6.500a3 3 0 1 1 4.500 2.600c-1 .6-1.500 1-1.500 2.200L21.500 18a1.200 1.200 0 0 1-.7 2.200H3.200a1.200 1.200 0 0 1-.7-2.200L12 11.300"/>',
 'loupe': '<path fill="none" stroke="#fff" stroke-width="2.800" stroke-linecap="round" d="M15.500 15.500 21 21"/><circle cx="10" cy="10" r="6.600" fill="none" stroke="#fff" stroke-width="2.500"/>',
 'croix': '<path fill="none" stroke="#fff" stroke-width="2.800" stroke-linecap="round" d="M5 5l14 14M19 5L5 19"/>',
 'coche': '<path fill="none" stroke="#fff" stroke-width="3.300" stroke-linecap="round" stroke-linejoin="round" d="M4 12.800l5.300 5.300L20 6.800"/>',
 'oeil': '<path fill-rule="evenodd" d="M12 5c5 0 8.700 3.600 10.500 7-1.800 3.400-5.500 7-10.500 7S3.300 15.400 1.500 12C3.300 8.600 7 5 12 5zm0 2.800a4.200 4.200 0 1 0 0 8.400 4.200 4.200 0 0 0 0-8.400z"/><circle cx="12" cy="12" r="2.200"/>',
 'cache': '<path fill="none" stroke="#fff" stroke-width="2.300" stroke-linecap="round" d="M2.500 9.500C5 13 8.300 15 12 15s7-2 9.500-5.500M12 15v4M6.300 13.600 4.500 17M17.700 13.600l1.800 3.400"/>',
 'attente': '<circle cx="5" cy="12" r="2.300"/><circle cx="12" cy="12" r="2.300"/><circle cx="19" cy="12" r="2.300"/>',
 'crayon': '<path d="M3 21l1.200-5L15.500 4.700l3.800 3.800L8 19.800zM16.900 3.300l1.200-1.200a1.500 1.500 0 0 1 2.100 0l1.700 1.700a1.500 1.500 0 0 1 0 2.100l-1.200 1.200z"/>',
 'cadenas': '<path fill-rule="evenodd" d="M7 10V7.500a5 5 0 0 1 10 0V10h1.500A1.500 1.500 0 0 1 20 11.500v8a1.500 1.500 0 0 1-1.500 1.500h-13A1.500 1.500 0 0 1 4 19.500v-8A1.500 1.500 0 0 1 5.500 10zm2.400 0h5.200V7.500a2.600 2.600 0 0 0-5.200 0z"/>',
 'alerte': '<path fill-rule="evenodd" d="M12 2.500 23 21.500H1zM10.800 9v6h2.400V9zm0 7.500v2.400h2.400v-2.400z"/>',
 'echange': '<path d="M15 3l7 5-7 5V9.500H2v-3h13zM9 11l-7 5 7 5v-3.500h13v-3H9z"/>',
 'epee': '<path d="M20.500 2.500 21 7 11 16.500 13 18.500 11.500 20 8.500 17.500 5 21.500 2.500 19 6.500 15.500 4 12.500 5.500 11 7.500 13 17 3z"/>',
 'pied': '<path d="M8 2h7v9l6 4c1 .7 1.500 1.700 1.500 3V20H6.500c-.3-6 1.500-9 1.500-13z"/>',
 'sac': '<path fill-rule="evenodd" d="M8 6V5a4 4 0 0 1 8 0v1h2.500l2 13.500A2 2 0 0 1 18.500 22h-13a2 2 0 0 1-2-2.500L5.500 6zm2 0h4V5a2 2 0 0 0-4 0z"/>',
 'bulle': '<path d="M4 3h16a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2h-8l-6 5v-5H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z"/>',
 'couronne': '<path d="M2 7l5 4 5-7 5 7 5-4-2 11H4zM4 19.500h16V22H4z"/>',
 'plus': '<path fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" d="M12 4v16M4 12h16"/>',
 'groupe': '<circle cx="8" cy="7.500" r="3.600"/><path d="M1 20c0-4.600 3-7 7-7s7 2.400 7 7z"/><circle cx="17" cy="8.500" r="2.900"/><path d="M16.500 20c0-2.800-.8-5-2.200-6.600.8-.4 1.700-.6 2.700-.6 3.500 0 6 2.200 6 6.200v1z"/>',
 'sortie': '<path fill="none" stroke="#fff" stroke-width="2.600" stroke-linecap="round" stroke-linejoin="round" d="M10 3H5v18h5M10 12h11M17 7.500 21.500 12 17 16.500"/>',
 'coeur': '<path d="M12 21C5 16 2 12.500 2 8.500A5.300 5.300 0 0 1 7.300 3 5.600 5.600 0 0 1 12 5.700 5.600 5.600 0 0 1 16.700 3 5.300 5.300 0 0 1 22 8.500C22 12.500 19 16 12 21z"/>',
 'goutte': '<path d="M12 1.500C16 7 19.500 11 19.500 15a7.500 7.500 0 0 1-15 0C4.500 11 8 7 12 1.500z"/>',
 'sablier': '<path fill-rule="evenodd" d="M4 2h16v3h-1.500c0 3.500-2 5.300-4 7 2 1.700 4 3.500 4 7H20v3H4v-3h1.500c0-3.500 2-5.300 4-7-2-1.700-4-3.500-4-7H4zM8.300 5c.2 1.700 1.500 3.200 3.700 4.900C14.200 8.200 15.500 6.700 15.700 5zM12 14.500c-1.700 1.300-3 2.700-3.500 4.500h7c-.5-1.800-1.800-3.200-3.500-4.500z"/>',
 'fleche': '<path d="M13 4l9 8-9 8v-5.500H2v-5h11z"/>',
 'soin': '<path d="M8.500 2h7v6.500H22v7h-6.500V22h-7v-6.500H2v-7h6.500z"/>',
 'eclair': '<path d="M14 1 4 13.500h6L8.500 23 20 9.500h-7z"/>',
 'maison': '<path d="M12 2.500 1.500 12H5v9.500h5v-6h4v6h5V12h3.500z"/>',
 'carte': '<path d="M2 5.500 8 3v15.500L2 21zM9.500 3l5 2.500V21l-5-2.500zM16 5.500 22 3v15.500L16 21z"/>',
 'epees': '<path d="M2 2l3.500.5L21 17.500l-1.800 1.800 2.300 2.300-1.400 1.400-2.300-2.300-1.800 1.800-1.700-1.700 1.600-1.700L2.500 5.500zM22 2l-3.500.5-5.300 5.200 2.800 2.800 5.500-5zM9.300 11.700 7 14l1.600 1.700L7 17.400 6.900 21 5 19.300 3.900 23l-1.400-1.400 2.300-2.300L3 17.500 5.500 15z"/>',
 'coffre': '<path fill-rule="evenodd" d="M6 4h12a4 4 0 0 1 4 4v3.500h-7.500V10h-5v1.500H2V8a4 4 0 0 1 4-4zM2 13h7.500v2.500h5V13H22v7.500H2zM11 11.500h2V14h-2z"/>',
 'roue': '<path fill-rule="evenodd" d="M10 1.500h4l.6 3 1.700.8 2.700-1.500 2.700 2.900-1.500 2.600.5 1.500 2.800.7v3.600l-2.900.7-.6 1.600 1.500 2.600-2.700 2.700-2.700-1.500-1.500.6-.6 2.700h-4l-.6-2.800-1.600-.6-2.600 1.500-2.700-2.700L4 17l-.6-1.500-2.900-.7v-3.600l2.900-.7.6-1.500L2.500 6.500 5.200 3.800l2.600 1.500 1.600-.7zM12 8.300a3.900 3.900 0 1 0 0 7.800 3.900 3.900 0 0 0 0-7.800z"/>',
 'aide': '<path fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" d="M7.500 8.200C7.500 5.300 9.500 3.500 12 3.500s4.600 1.700 4.600 4.200c0 3.300-4.600 3.600-4.600 7"/><circle cx="12" cy="19.800" r="2"/>',
 'livre': '<path d="M11 5C9 3.500 6 3 2 3v15.500c4 0 7 .5 9 2zM13 5c2-1.500 5-2 9-2v15.500c-4 0-7 .5-9 2z"/>',
 'retour': '<path fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" d="M20 12H4M10.500 5.500 4 12l6.500 6.500"/>',
 'marteau': '<g transform="rotate(-42 12 12)"><path d="M4 2.500h13.500l3 3.700-3 3.800H4z"/><rect x="10.100" y="10" width="3.800" height="13" rx="1.200"/></g>',
 'cle': '<path d="M21.500 6.500a5.800 5.800 0 0 1-7.700 6.800L6.200 21A2.300 2.300 0 0 1 3 17.800l7.700-7.600A5.800 5.800 0 0 1 17.500 2.500L14 6l.8 3.200L18 10z"/>',
 'glyphe': '<path d="M12 1.500 14.300 9.700 22.500 12 14.300 14.300 12 22.500 9.700 14.300 1.500 12 9.700 9.700z"/>',
 'vers': '<path fill="none" stroke="#fff" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" d="M3 12h17M13.500 5l7 7-7 7"/>',
 'lettre': '<path d="M3 4.500h18a1.500 1.500 0 0 1 1.400 1L12 13 1.600 5.500A1.500 1.500 0 0 1 3 4.500z"/><path d="M1.500 8.200 12 15.700 22.500 8.200V18a1.500 1.500 0 0 1-1.500 1.500H3A1.500 1.500 0 0 1 1.500 18z"/>',
 'lettreouverte': '<path fill-rule="evenodd" d="M12 1.500 22.500 9v11a1.500 1.500 0 0 1-1.500 1.500H3A1.500 1.500 0 0 1 1.500 20V9zM12 4.300 5.200 9.200 12 14l6.800-4.800z"/>',
}
for e, g in [(e, g) for g in ("", "g") for e in range(1, 11)]:                      # « g » : les grandes fenêtres, un huitième de plus (Suivi.PLUS)
    f = (e / 4 if e >= 3 else .6 if e == 2 else .5) * (1.125 if g else 1)
    for taille in (18, 24, 34):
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
