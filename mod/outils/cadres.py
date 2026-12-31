#!/usr/bin/env python3
"""Les cadres des boutiques, chacun dans la matière de celui qui la tient : textures/gui/cadre/<ambiance>.png (128 x 128, voir Cadre.java).
Bords (88 de long, 6 d'épais) : haut en (0,0), bas en (0,8), gauche en (96,0), droite en (104,0). Coins 16 x 16 en (0..48, 16). Emblème 24 x 24 en (64,16). Tissu du titre 16 x 16 en (0,40)."""
import os
from PIL import Image
S = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'src/client/resources/assets/elyndra/textures/gui/cadre')
rvb = lambda c, a=255: tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (a,)

# ---- les petits dessins : une lettre, une couleur
PIERRE = ["....ggg....", "...gGGGg...", "..gGpPpGg..", ".gGpPWPpGg.", "gGpPWWPPpGg", "gGpPPPPPvGg", "gGpPPPPvvGg", ".gGpPPvvGg.", "..gGpvvGg..", "...gGGGg...", "....ggg...."]
HUBLOT = ["...bbbbb...", ".bbBBBBBbb.", ".bBLLLBBBb.", "bBLnnnnnBBb", "bBLnwwnnBBb", "bBLnwnnnBBb", "bBBnnnnnBBb", "bBBnnnnnBBb", ".bBBBBBBBb.", ".bbBBBBBbb.", "...bbbbb..."]
CLOU = ["...kkkkk...", ".kkBBBBBkk.", ".kBLLLBBBk.", "kBLLBBBBBbk", "kBLBBBBBBbk", "kBLBBBBBBbk", "kBBBBBBBbbk", "kBBBBBBBbbk", ".kBBBBBbbk.", ".kkbbbbbkk.", "...kkkkk..."]
FEUILLE = ["......kkk..", "....kkaaak.", "..kkaaAAak.", ".kaaAAaAak.", ".kaAAaAAak.", "kaAAaAAaak.", "kaAaAAaak..", "kaaAAaakk..", ".kaaaakk...", "..kkkk.....", ".bb........"]
ETOILE = [".....k.....", "....kLk....", "....kLk....", ".kkkBLBkkk.", "kLLLLWLLLBk", ".kkBLWLBkk.", "..kBLLLBk..", "..kLLBLLk..", ".kLBkkkBLk.", ".kkk...kkk.", "..........."]
CRISTAL = [".....k.....", "....kWk....", "...kWLLk...", "..kWLLBk...", "..kLLLBkk..", ".kkLLBBkLk.", "kWkLLBBkLBk", "kLLkLBkLBBk", "kLBBkBkLBbk", ".kBbkkkBbk.", "..kkk.kkk.."]
ROUAGE = ["....kkk....", ".kk.kBk.kk.", ".kLkBLBkBk.", "..kBLBBBk..", "kkBLBkBBBkk", "kBLBkkkBBBk", "kkBBBkBBbkk", "..kBBBBbk..", ".kBkBBbkbk.", ".kk.kbk.kk.", "....kkk...."]
NOEUD = [".kk.....kk.", "kLBk...kLBk", "kBLBkkkBLBk", "kBBLBkBLBBk", ".kBBkLkBBk.", "..kkLBbkk..", ".kBBkbkBBk.", "kBBbk.kBBbk", "kBbk...kBbk", ".kk.....kk.", "..........."]
SANGLE = ["kkkkkkkkkkk", "kCCCCCCCCCk", "kCgggggggCk", "kCgLCCCgbCk", "kCgCkkkCgCk", "kCgCkLCCgCk", "kCgCkkkCgCk", "kCgCCCCgbCk", "kCgggggggCk", "kCCCCCCCCCk", "kkkkkkkkkkk"]
FIOLE = ["...kkkkk...", "...kcCck...", "....kck....", "....kwk....", "...kw.wk...", "..kw...wk..", ".kwLLLLLwk.", ".kLWLLLBBk.", ".kLLLLBBbk.", "..kBBBbbk..", "...kkkkk..."]
CLE = ["....GGGGG....", "...GgpPpgG...", "..GgpPWPpgG..", "..GgpPPPvgG..", "...GgpvvgG...", "....GGGGG....", ".....gG......", ".....gG......", ".....gGGG....", ".....gG......", ".....gGGG....", ".....gG......"]
ANCRE = [".....BBB.....", "....BLnBb....", ".....BBb.....", "...BBBBBBB...", "......Bb.....", "......Bb.....", ".B....Bb...B.", "BBB...Bb..BBB", ".BB...Bb..Bb.", "..BB..Bb.BBb.", "...BBBBBBBb..", ".....bbbb...."]
PAPILLON = ["oo.........oo", "oOOo..k..oOOo", "oOyOo.k.oOyOo", "oOyyOokoOyyOo", ".oOyyOkOyyOo.", "..oOOOkOOOo..", "...ooOkOoo...", "..oOyOkOyOo..", "..oOyo.oyOo..", "...oo...oo..."]
LANTERNE = ["....kkkkk....", "....k...k....", "...kkkkkkk...", "..kBBBBBBBk..", "..kkkkkkkkk..", "..kLyyWyyLk..", "..kLyWWWyLk..", "..kLyWWWyLk..", "..kLyyWyyLk..", "..kkkkkkkkk..", "..kBBBBBBBk..", "...kkkkkkk..."]
GRELOT = ["......k......", ".....kLk.....", "....kkkkk....", "...kGGGGGk...", "..kGWWGGGgk..", "..kGWGGGGgk..", ".kGGGGGGGGgk.", ".kkkkkkkkkkk.", ".kGGGGGGGggk.", "..kGGkkkggk..", "...kkkgkkk...", ".....kkk....."]
OEIL = [".....kkk.....", "...kkLLLkk...", "..kLLLLLLLk..", ".kLkkkkkkkLk.", "kLkWWnnnWWkLk", "kLkWnnWnnWkLk", "kLkWnnnnnWkLk", ".kLkWnnnWkLk.", "..kLkkkkkLk..", "...kkLLLkk...", ".....kkk....."]
FLOCON = ["......W......", "..W..WWW..W..", ".WWW..L..WWW.", "..WL..L..LW..", "....L.L.L....", ".W...LLL...W.", "WWLLLLWLLLLWW", ".W...LLL...W.", "....L.L.L....", "..WL..L..LW..", ".WWW..L..WWW.", "..W..WWW..W..", "......W......"]
TOURBILLON = ["....kkkkkk...", "..kkPPPPPPkk.", ".kPPvvvvvPPPk", ".kPvkkkkkvPPk", "kPPk.WWPPkvPk", "kPvkWPvvPkvPk", "kPvkPvkWPkPvk", "kPPkPPWPkPPvk", ".kPPkkkkPPvk.", ".kkPPPPPPvkk.", "...kkkkkkk..."]
FLAMME = ["......k......", ".....kok.....", ".....kook....", "....kooook...", "...kooyook.k.", "..kooyyookok.", ".kookyyyoooK.", ".kooyyWyyook.", ".kooyWWWyook.", "..koyWWWyok..", "...koyyyok...", "....kkkkk...."]
MARTEAU = ["..kkkkkkkkk..", ".kLLLLLLLLBk.", ".kLBBBBBBBbk.", ".kLBBBBBBBbk.", ".kBbbbbbbbbk.", "..kkkkckkkk..", ".....kck.....", ".....kCk.....", ".....kck.....", ".....kCk.....", ".....kck.....", ".....kkk....."]
COEUR = ["..kkk...kkk..", ".kRRRk.kRRRk.", "kRWWRRkRRRRrk", "kRWRRRRRRRRrk", "kRRRRRRRRRRrk", ".kRRRRRRRRrk.", "..kRRRRRRrk..", "...kRRRRrk...", "....kRRrk....", ".....krk.....", "......k......"]
CHOPE = ["..WWWWWWWW...", ".WwWWwWWWWW..", ".kWWWWWWWWk..", ".kCWCCWCCckkk", ".kggggggggk.k", ".kCcCCcCCck.k", ".kCcCCcCCck.k", ".kCcCCcCCck.k", ".kggggggggkkk", ".kCcCCcCCck..", ".kkkkkkkkkk.."]
CHAISE = ["..kk.....kk..", "..kCkkkkkCk..", "..kCRRRRRCk..", "..kCRrRrRCk..", "..kCRRRRRCk..", "..kCkkkkkCk..", "..kCCCCCCCk..", ".kRRRRRRRRRk.", ".kCCCCCCCCck.", ".kCkkkkkkkck.", ".kCk.....kck.", ".kkk.....kkk."]
PIECE = ["....kkkkk....", "..kkGGGGGkk..", ".kGGWWWGGGgk.", ".kGWgggggGgk.", "kGWgGGGGGgGgk", "kGWgGgWgGgGgk", "kGGgGgGgGgGgk", "kGGgGGGGGgGgk", ".kGGgggggGgk.", ".kGGGGGGGggk.", "..kkgggggkk..", "....kkkkk...."]

def pose(im, l, pal, x, y, w, miroir=(0, 0)):
    p = Image.new('RGBA', (len(l[0]), len(l)))
    for j, r in enumerate(l):
        assert len(r) == len(l[0]), (l[0], r)
        for i, c in enumerate(r):
            if c in pal: p.putpixel((i, j), rvb(pal[c]))
    if miroir[0]: p = p.transpose(0)
    if miroir[1]: p = p.transpose(1)
    im.paste(p, (x + (w - p.width) // 2, y + (w - p.height) // 2))

# ---- les matières. n : le long du bord ; i : 0 dehors, 5 dedans ; c : 1 du côté de la lumière
def bordure(ext, dedans, coeur): return lambda n, i, c: ext if i == 0 else dedans if i == 5 else coeur(n, i, c)
def bois(tons, larg=5): return lambda n, i, c: tons[(n // larg * 7 + i * 3 + (n // 11)) % len(tons)]
def brode(fil, fond, fond2): return lambda n, i, c: (fil[0] if (d := abs(n % 11 - 5) + abs(i - 2.5)) < 1.6 else fil[1] if d < 2.6 else fond if c else fond2)
def corde(n, i, c): q = (n + i * 2) % 8; return 'f0dfb8' if q < 2 else 'd2b27a' if q < 5 else 'a07c48' if q < 7 else '5e4422'
def bambou(n, i, c): return ['e8d08a', 'cfae5e', 'e0c274', 'b08e44'][(n + i) % 4] if n % 22 < 4 else ['8a5c30', '9b6a38', '7c5028', '8f6034'][(n // 5 + i * 3) % 4]
def cuir(fil, a, b, d): return lambda n, i, c: fil if i == 3 - (not c) and n % 8 < 5 else (a if (n * 3 + i * 5) % 11 < 7 else b) if (n // 22) % 2 else (b if (n * 5 + i) % 9 < 6 else d)
def osier(n, i, c): return ('d9a860' if i in (1, 3) else 'b98640') if (n // 4 + (i - 1) // 2) % 2 else ('8e6230' if i in (1, 3) else '6f4a22')
def fer(l, m, s, rivet): return lambda n, i, c: rivet[0] if n % 22 in (9, 10) and i in (2, 3) and (n % 22, i) != (10, 3) else rivet[1] if n % 22 in (9, 10, 11) and i in (2, 3) else l if i == 1 and c or i == 4 and not c else s if i == 4 or i == 1 else m if (n * 7 + i * 3) % 13 else l
def glace(n, i, c): q = (n + (i * 3 if c else -i * 3)) % 22; return 'f4ffff' if q < 2 else 'c4f2f6' if q < 7 else '8fd6e6' if q < 13 else '5fb0cc' if q < 19 else 'b9ecf4'
def runes(n, i, c):
    R = ["1.1", "111", ".1.", "1.1"], [".1.", "1.1", "11.", ".1."], ["11.", ".1.", ".11", "1.."], ["111", "1..", "11.", "1.."]
    q = n % 11
    if 4 <= q < 7 and 1 <= i <= 4 and R[n // 11 % 4][i - 1][q - 4] == '1': return 'd9b0ff'
    return ['22123a', '2c184a', '1a0e2e'][(n * 5 + i * 7) % 3]
def moellons(n, i, c): b = (n + (11 if i > 2 else 0)) % 22; return '4a525c' if b in (0,) or i == 3 and False else '7c8894' if i in (1, 3) else '66717c' if (n * 3 + i) % 7 else '8fae5a' if n % 44 < 14 else '66717c'
def braise(n, i, c): q = (n * 7 + i * 13) % 29; return 'ffb04a' if q < 2 else 'e0561e' if q < 5 else '8a2a12' if q < 8 else ['2a2422', '352c29', '221c1b'][(n + i) % 3]
def ruban(a, b, d): return lambda n, i, c: a if (n + i) % 11 < 4 else d if (n + i) % 11 in (4, 10) else b
def tonneau(n, i, c): return ('b8bec6' if i == 1 else '8a929c' if i < 4 else '5e6670') if n % 44 < 6 else ('5a3516' if n % 11 == 8 else ['a8692e', 'b8783a', '9a5c26'][(n // 3 + i * 2) % 3])
def velours(clou, a, b): return lambda n, i, c: clou[0] if n % 11 in (4, 5) and i == 2 else clou[1] if n % 11 in (4, 5) and i == 3 else a if (n * 3 + i * 7) % 5 else b
def verre(n, i, c): q = n % 22; return 'dff7ea' if i == 1 and q % 11 < 5 else ('6fd0a0' if (n + i) % 9 else 'e8fff4') if q < 11 else ('8a5cd6' if (n + i) % 9 else 'e6d6ff')

# ---- le tissu derrière le titre : très discret
def tissu(a, b, motif): return lambda x, y: a if motif(x, y) else b
los = lambda x, y: abs(x % 16 - 8) + abs(y % 16 - 8) == 7
ray = lambda x, y: y // 4 % 2 == 0
fil = lambda x, y: (x + y) % 6 == 0 or (x - y) % 6 == 0
pla = lambda x, y: y % 8 == 0 or x % 16 == (0 if y // 8 % 2 else 8)
van = lambda x, y: (x // 4 + y // 2) % 2 == 0
vag = lambda x, y: (y + [0, 0, 1, 2, 2, 1, 0, 0][x % 8]) % 8 == 0

OR = dict(g='7d5a1c', G='ffd772', W='fff6d0', k='3a2408')
STYLES = {
    'cles': (bordure('ffd772', 'a87420', brode(('9a5cf0', 'ffd772'), 'f3eefc', 'dcd2f0')), PIERRE, CLE, dict(OR, p='9a5cf0', P='b98bff', W='f0e4ff', v='6a35c0'), tissu('8a6a2c', '2c1a52', los)),
    'ombre': (bordure('0e0a14', '2a1e36', cuir('c9a86a', '3a2c4c', '2e2240', '4c3a56')), CLOU, LANTERNE, dict(k='140e1a', B='6e6276', L='a89cb4', b='463c50', y='ffb545', W='fff0b8'), tissu('4a3a5c', '20172c', fil)),
    'hotte': (bordure('3a2410', '3a2410', osier), SANGLE, GRELOT, dict(OR, C='8a4a24', L='ffe9a8', b='7d5a1c', g='c08a2c'), tissu('6f4a22', '33210f', van)),
    'veille': (bordure('0c1424', '1a2842', fer('9db4d8', '5a7098', '34466a', ('dfeaff', '1c2840'))), ETOILE, OEIL, dict(k='0c1424', L='c6d8f4', B='7a94c0', W='ffffff', n='3f78d6'), tissu('32496f', '14203a', pla)),
    'aurore': (bordure('2b6a86', '2b6a86', glace), CRISTAL, FLOCON, dict(k='2b6a86', W='ffffff', L='bff4f4', B='7fd0e4', b='4a9cba'), tissu('2f6d7e', '12303c', los)),
    'portail': (bordure('0c0618', '8a4ae0', runes), CRISTAL, TOURBILLON, dict(k='160a28', W='f6e8ff', L='cf9cff', B='9a5cf0', b='5c2ca8', P='b070ff', v='6a35c0'), tissu('4b2a7a', '1b0f30', vag)),
    'golem': (bordure('2c323a', '2c323a', moellons), ROUAGE, ROUAGE, dict(k='2c323a', L='c4d0dc', B='8f9ca8', b='5c6874'), tissu('4c5662', '252c34', pla)),
    'trempe': (bordure('120e0d', '120e0d', braise), CLOU, FLAMME, dict(k='1c1210', K='1c1210', B='4c4542', L='7a706c', b='332d2b', o='e0561e', y='ffb04a', W='fff2b0'), tissu('5a2414', '241614', vag)),
    'eau': (bordure('0c1c38', '0c1c38', corde), HUBLOT, ANCRE, dict(b='8a641c', B='e6b44a', L='fff0b0', n='16325c', w='6fc3e8'), tissu('1b3c6b', '0f2546', ray)),
    'insectes': (bordure('3a2412', '3a2412', bambou), FEUILLE, PAPILLON, dict(k='2c3a16', a='5c8f38', A='86bf55', b='6b4a2a', o='7a3a12', O='f08a2a', y='ffd05a'), tissu('6d5730', '33260f', fil)),
    'forge': (bordure('17181c', '17181c', fer('b4bac4', '737b88', '474e5a', ('e6ebf2', '22262e'))), CLOU, MARTEAU, dict(k='17181c', B='8a93a0', L='d0d8e2', b='59616e', c='a8692e', C='7c4a1e'), tissu('5a3c26', '241c18', pla)),
    'elfe': (bordure('7a2f54', '7a2f54', ruban('fff4f8', 'e8709c', 'b84a78')), NOEUD, COEUR, dict(k='6a2446', L='ffd0e2', B='f08ab4', b='b84a78', R='ff6f9c', r='c23a6c', W='ffe6ef'), tissu('7a3f5c', '3a1a2c', los)),
    'potions': (bordure('2a1a4a', '2a1a4a', verre), FIOLE, FIOLE, dict(k='1e1438', c='8a5a2c', C='c08a4a', w='d8f4ec', L='8af0b4', B='46c088', b='248a5c', W='ffffff'), tissu('3a5c60', '1c2440', vag)),
    'taverne': (bordure('3a2008', '3a2008', tonneau), CLOU, CHOPE, dict(k='3a2008', B='8a929c', L='ccd4dc', b='5e6670', W='fff6e0', w='e8d4a8', C='b8783a', c='8a5222', g='9aa2ac'), tissu('7a5426', '33200e', pla)),
    'meubles': (bordure('4a2a10', '4a2a10', velours(('ffe08a', 'a87420'), '6a3f9c', '7c4eb0')), CLOU, CHAISE, dict(OR, B='e6b44a', L='fff0b0', b='a87420', C='b8783a', c='8a5222', R='8a58c4', r='6a3f9c'), tissu('5a3c78', '281a3a', los)),
    'comptoir': (bordure('ffd772', 'a87420', velours(('fff0b0', 'c08a2c'), '1f3a78', '27468c')), CLOU, PIECE, dict(OR, B='ffd772', L='fff6d0', b='a87420', g='b07c20'), tissu('2c4a8c', '14234a', los)),
}
if __name__ == '__main__':
    os.makedirs(S, exist_ok=True)
    for nom, (m, coin, haut, pal, tis) in STYLES.items():
        im = Image.new('RGBA', (128, 128))
        for n in range(88):
            for i in range(6):
                im.putpixel((n, i), rvb(m(n, i, 1))); im.putpixel((n, 8 + 5 - i), rvb(m(n, i, 0)))
                im.putpixel((96 + i, n), rvb(m(n, i, 1))); im.putpixel((104 + 5 - i, n), rvb(m(n, i, 0)))
        for k in range(4): pose(im, coin, pal, 16 * k, 16, 16, (k % 2, k // 2) if coin is FEUILLE else (0, 0))
        pose(im, haut, pal, 64, 16, 24)
        for x in range(16):
            for y in range(16): im.putpixel((x, 40 + y), rvb(tis(x, y)))
        im.save(os.path.join(S, nom + '.png'), optimize=True)
