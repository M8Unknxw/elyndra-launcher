#!/usr/bin/env python3
"""Les matières des sorts : flammes et explosions simulées (petit fluide 2D), cercles magiques, rubans, fissures, roche.
   python3 outils/sorts.py [nom...]   -> src/client/resources/assets/elyndra/textures/sorts/
   Couleur dans RVB, présence dans l'alpha : la même image sert en lumière (additif) et en matière (mélange)."""
import sys, os, math
import numpy as np
from scipy import ndimage as nd
from PIL import Image, ImageDraw, ImageFilter
ICI = os.path.dirname(os.path.abspath(__file__)); SORTIE = os.path.join(ICI, '../src/client/resources/assets/elyndra/textures/sorts')
lisse = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))

def garder(nom, a):
    Image.fromarray((np.clip(a, 0, 1) * 255 + .5).astype('uint8'), 'RGBA').save(os.path.join(SORTIE, nom + '.png'), optimize=True)
    print(nom, a.shape, os.path.getsize(os.path.join(SORTIE, nom + '.png')) // 1024, 'Ko')

def bruit(n, k, g, boucle=True):
    """Bruit fractal qui boucle, entre 0 et 1."""
    f = np.fft.fftfreq(n)[:, None] ** 2 + np.fft.fftfreq(n)[None] ** 2
    s = np.fft.ifft2(np.fft.fft2(g.standard_normal((n, n))) / np.maximum(np.sqrt(f), k / n) ** 1.9).real
    s -= s.min(); return s / s.max()

def rampe(x, pts):
    xs = [p[0] for p in pts]; return np.stack([np.interp(x, xs, [p[1][i] for p in pts]) for i in range(3)], -1)
FEU = [(0, (.30, .03, .01)), (.18, (.62, .09, .01)), (.38, (.98, .30, .03)), (.6, (1, .62, .12)), (.8, (1, .87, .42)), (1, (1, .98, .86))]

# ------------------------------------------------------------------ le fluide
class Fluide:
    def __init__(s, n, g):
        s.n = n; s.g = g; s.u = np.zeros((n, n)); s.v = np.zeros((n, n)); s.t = np.zeros((n, n)); s.d = np.zeros((n, n))
        kx = np.fft.fftfreq(n) * 2 * np.pi; s.kx, s.ky = np.meshgrid(kx, kx); s.k2 = s.kx ** 2 + s.ky ** 2; s.k2[0, 0] = 1
        s.y, s.x = np.mgrid[0:n, 0:n].astype(float)
    def suivre(s, q, dt): return nd.map_coordinates(q, [s.y - s.v * dt, s.x - s.u * dt], order=1, mode='constant')
    def pas(s, dt, monte, tourbillon, froid, dilate=0.):
        w = np.gradient(s.v, axis=1) - np.gradient(s.u, axis=0); a = np.abs(w); gy, gx = np.gradient(a); m = np.hypot(gx, gy) + 1e-5
        s.u += dt * tourbillon * gy / m * w; s.v -= dt * tourbillon * gx / m * w
        s.v -= dt * monte * s.t
        U, V = np.fft.fft2(s.u), np.fft.fft2(s.v); div = 1j * s.kx * U + 1j * s.ky * V - np.fft.fft2(dilate * s.t); div[0, 0] = 0
        p = -div / s.k2; s.u = np.fft.ifft2(U - 1j * s.kx * p).real; s.v = np.fft.ifft2(V - 1j * s.ky * p).real
        q = [s.suivre(z, dt) for z in (s.u, s.v, s.t, s.d)]; s.u, s.v, s.t, s.d = q
        s.u *= .995; s.v *= .995; s.t *= math.exp(-froid * dt); s.t = np.maximum(0, s.t - .012 * froid * dt * 4)

def bord(n, a=.80, b=.98): y, x = np.mgrid[0:n, 0:n]; r = np.hypot(x - n / 2 + .5, y - n / 2 + .5) / (n / 2); return 1 - lisse(a, b, r)

def film(graine, images, cote, sim, rayon, elan, monte, tourbillon, froid, dilate, dt, couleur):
    g = np.random.default_rng(graine); f = Fluide(sim, g); r = np.hypot(f.x - sim / 2, f.y - sim / 2) / sim; b = bruit(sim, 6, g)
    f.t = lisse(rayon, rayon * .35, r + (b - .5) * rayon * 1.3) * (0.7 + .6 * b); f.d = f.t.copy()
    an = np.arctan2(f.y - sim / 2, f.x - sim / 2); c = bruit(sim, 9, g) - .5; e = bruit(sim, 9, g) - .5
    jets = 1 + .7 * np.sin(an * 5 + g.uniform(0, 6)) * np.sin(an * 3 + g.uniform(0, 6))
    f.u = (np.cos(an) * elan * jets + c * elan * 3) * lisse(rayon * 1.6, 0, r); f.v = (np.sin(an) * elan * jets + e * elan * 3) * lisse(rayon * 1.6, 0, r)
    out = []; m = bord(sim)
    for i in range(images):
        for _ in range(3): f.pas(dt, monte, tourbillon, froid, dilate * math.exp(-i / 5))
        im = couleur(f.t, f.d, i / (images - 1)); im[..., 3] *= m
        q = nd.zoom(im, (cote / sim, cote / sim, 1), order=1) if cote != sim else im
        out.append(q)
    return out
def planche(l, k): return np.concatenate([np.concatenate(l[i * k:(i + 1) * k], 1) for i in range(k)], 0)

def feu():
    def c(t, d, k):
        x = np.clip(t * (1.15 - .25 * k), 0, 1); o = np.zeros(t.shape + (4,)); o[..., :3] = rampe(x ** .8, FEU); o[..., 3] = lisse(.02, .30, t) * (1 - lisse(.8, 1, k)); return o
    garder('feu', planche(film(4, 64, 128, 192, .19, 1.9, .30, .75, .036, .05, .30, c), 8))
def explosion():
    def c(t, d, k):
        o = np.zeros(t.shape + (4,)); chaud = lisse(.03, .32, t)[..., None]; som = np.clip(d, 0, 1)
        gris = np.stack([.13 + .10 * som, .115 + .085 * som, .11 + .075 * som], -1)
        o[..., :3] = gris * (1 - chaud) + rampe(np.clip(t * 1.1, 0, 1) ** .75, FEU) * chaud
        o[..., 3] = np.maximum(lisse(.02, .28, t), lisse(.03, .42, d) * .92) * (1 - lisse(.62, 1, k)); return o
    garder('explosion', planche(film(11, 64, 128, 192, .17, 4.2, .10, .95, .030, .10, .42, c), 8))
def fumee():
    def c(t, d, k): o = np.ones(t.shape + (4,)); som = nd.gaussian_filter(d, 1.2); gy, gx = np.gradient(som); o[..., :3] = np.clip(.72 - 5 * gy + 2 * gx, .35, 1)[..., None]; o[..., 3] = lisse(.02, .55, d) * .9 * (1 - lisse(.55, 1, k)); return o
    garder('fumee', planche(film(23, 16, 128, 192, .22, 1.6, .03, .8, .012, .05, 1.1, c), 4))

# ------------------------------------------------------------------ formes simples : 4 x 4 cases de 256
def formes():
    n = 256; y, x = np.mgrid[0:n, 0:n]; x = (x - n / 2 + .5) / (n / 2); y = (y - n / 2 + .5) / (n / 2); r = np.hypot(x, y); an = np.arctan2(y, x); g = np.random.default_rng(3); fin = 1 - lisse(.86, .99, r)
    B = bruit(n, 7, g); polaire = nd.map_coordinates(B, [(np.log(r + .06) * 60) % n, (an / np.pi / 2 + .5) * n], order=1, mode='wrap')
    C = []
    C.append((np.exp(-r * r * 7) * .75 + np.exp(-r * r * 40) * .5) * fin)                                                   # 0 lueur
    e = lambda a: np.exp(-np.abs(np.cos(a) * x + np.sin(a) * y) * 46) * np.exp(-np.abs(-np.sin(a) * x + np.cos(a) * y) * 3.4)
    C.append((e(0) + e(np.pi / 2) + .55 * e(np.pi / 4) + .55 * e(-np.pi / 4) + np.exp(-r * r * 30)) * fin)                    # 1 étoile
    C.append((np.exp(-((r - .80) / .018) ** 2) + .35 * np.exp(-((r - .80) / .06) ** 2)) * fin)                               # 2 anneau fin
    C.append(lisse(.35, .86, r) ** 2.2 * (1 - lisse(.86, .95, r)) * (.55 + .75 * polaire))                                   # 3 onde de choc
    C.append(np.exp(-(y / (.10 * np.clip(1 - x, 0, 2) + .004)) ** 2) * lisse(-1, -.6, x) * (1 - lisse(.5, .98, x)))           # 4 étincelle étirée
    C.append(np.clip(np.abs(np.sin(an * 9 + 2 * polaire)) ** 10 + .5 * np.abs(np.sin(an * 14 + 1.3)) ** 24, 0, 1) * np.exp(-r * 2.6) * fin * 1.5)   # 5 rayons
    C.append(np.clip(np.exp(-r * r * 120) * 1.3 + np.exp(-r * r * 14) * .35, 0, 1) * fin)                                    # 6 braise
    C.append(lisse(.2, 1, r) ** 3 * (1 - lisse(.93, 1, r)) * (.35 + .9 * polaire))                                            # 7 coquille
    pl = np.zeros((n, n));                                                                                                    # 8 plume
    ax = np.clip((x + .85) / 1.7, 0, 1); large = .30 * np.sin(np.pi * ax ** .75) ** .9; tige = np.exp(-((y - .10 * np.sin(ax * 2.4)) / .012) ** 2); dy = np.abs(y - .10 * np.sin(ax * 2.4))
    pl = (dy < large) * (.45 + .55 * np.abs(np.sin((x * 30 - dy * 46)))) * lisse(1.0, .55, dy / np.maximum(large, 1e-3)); C.append(np.clip(nd.gaussian_filter(pl, 1) + tige * (np.abs(x) < .88), 0, 1) * (np.abs(x) < .92))
    C.append(np.clip(1 - np.abs(y), 0, 1) ** 1.6 * 1.0)                                                                      # 9 mur : dégradé vertical (haut et bas à zéro)
    while len(C) < 16: C.append(np.zeros((n, n)))
    a = np.concatenate([np.concatenate(C[i * 4:i * 4 + 4], 1) for i in range(4)], 0); o = np.ones(a.shape + (4,)); o[..., 3] = a; garder('formes', o)

# ------------------------------------------------------------------ rubans : quatre bandes de 128, qui bouclent en largeur
def rubans():
    L, H = 1024, 128; g = np.random.default_rng(8); y = np.linspace(-1, 1, H)[:, None]; N = [bruit(1024, k, g) for k in (5, 9, 14, 20)]
    def tirer(b, etire, haut): return b[(np.arange(H) * haut).astype(int) % 1024][:, (np.arange(L) * etire).astype(int) % 1024]
    a = tirer(N[0], 1, 2) * .6 + tirer(N[2], 2, 4) * .4; bordn = tirer(N[1], 1, 1)
    flamme = lisse(1.0, .1, np.abs(y) + (bordn - .5) * .9) * np.clip(.25 + 1.5 * (a - .25), 0, 1)
    x = np.arange(L) / L * 2 * np.pi
    soie = sum(np.exp(-((y - .55 * np.sin(x * k + p) * m) / e) ** 2) * f for k, p, m, e, f in ((1, 0, .8, .10, .9), (2, 1.3, .7, .05, .8), (3, 2.7, .55, .035, .7), (1, 4, .9, .30, .28))) * lisse(1, .7, np.abs(y))
    eclair = np.zeros((H, L)); c = np.zeros(L)
    for k in range(1, 60): c += np.cos(x * k + g.uniform(0, 7)) * g.uniform(.2, 1) / k ** .85
    c /= np.abs(c).max(); eclair = np.exp(-np.abs(y - .7 * c) * 30) + .3 * np.exp(-np.abs(y - .7 * c) * 7)
    coeur = np.exp(-(y / .16) ** 2) + .42 * np.exp(-(y / .45) ** 2) * (.6 + .6 * tirer(N[1], 1, 0.02)); coeur = coeur * lisse(1, .75, np.abs(y))
    a = np.clip(np.concatenate([flamme, soie, eclair, coeur], 0), 0, 1); o = np.ones(a.shape + (4,)); o[..., 3] = a
    o[:H, :, :3] = 1; garder('rubans', o)

# ------------------------------------------------------------------ cercles magiques : quatre cases de 512
class Dessin:
    def __init__(s, n=512, k=4): s.n = n; s.k = k; s.i = Image.new('L', (n * k, n * k), 0); s.d = ImageDraw.Draw(s.i); s.c = n * k / 2
    def p(s, r, a): return (s.c + math.cos(a) * r * s.c, s.c + math.sin(a) * r * s.c)
    def rond(s, r, e, v=255): R = r * s.c; s.d.ellipse([s.c - R, s.c - R, s.c + R, s.c + R], outline=v, width=max(1, int(e * s.c)))
    def trait(s, a, b, e, v=255): s.d.line([a, b], fill=v, width=max(1, int(e * s.c)))
    def poly(s, n, r, e, t=0, saut=1, v=255):
        q = [s.p(r, t + i * 2 * math.pi / n) for i in range(n)]
        for i in range(n): s.trait(q[i], q[(i + saut) % n], e, v)
    def signe(s, r, a, h, g, v=255):
        """Un glyphe inventé : une hampe et quelques traits, jamais une vraie lettre."""
        ux, uy = math.cos(a), math.sin(a); e = h * .12
        def courbe(l): s.d.line([(s.c + (ux * (r + y * h) - uy * x * h) * s.c, s.c + (uy * (r + y * h) + ux * x * h) * s.c) for x, y in l], fill=v, width=max(1, int(e * s.c)), joint='curve')
        arc = lambda x, y, R, a0, a1: [(x + R * math.cos(a0 + (a1 - a0) * i / 14), y + R * math.sin(a0 + (a1 - a0) * i / 14)) for i in range(15)]
        z = g.choice([-1, 1]); k = g.integers(0, 5); P = math.pi
        if k == 0: courbe(arc(0, .08, .34, P * .15, P * 1.55)); courbe(arc(0, .08, .12, 0, 2 * P))
        elif k == 1: courbe(arc(0, -.12, .32, P * .1, P * .9)); courbe(arc(0, .30, .20, 0, 2 * P))
        elif k == 2: courbe(arc(.02 * z, .22, .24, -P * .5 * z, P * .9 * z)); courbe(arc(.02 * z, -.22, .24, P * .5 * z, P * 1.9 * z))
        elif k == 3: courbe(arc(0, 0, .40, P * .3, P * 1.1)); courbe(arc(0, 0, .22, P * 1.2, P * 2.1)); courbe(arc(0, 0, .05, 0, 2 * P))
        else: courbe(arc(-.16, 0, .30, -P * .45, P * .45)); courbe(arc(.20, 0, .30, P * .55, P * 1.45)); courbe(arc(.02, .42, .05, 0, 2 * P))
    def fin(s, halo=.9): a = np.asarray(s.i.resize((s.n, s.n), Image.LANCZOS)).astype(float) / 255; return np.clip(a + halo * .55 * nd.gaussian_filter(a, 3.5) + halo * .5 * nd.gaussian_filter(a, 11), 0, 1)
def flamme(d, r, a, h, e, v=255):
    q = [(-.55, 0), (-.42, .42), (-.10, .62), (.06, 1.05), (.20, .60), (.46, .40), (.50, 0)]; ux, uy = math.cos(a), math.sin(a)
    l = [(d.c + (ux * (r + y * h) - uy * x * h) * d.c, d.c + (uy * (r + y * h) + ux * x * h) * d.c) for x, y in q]
    for i in range(len(l) - 1): d.trait(l[i], l[i + 1], e, v)
def cercles():
    def sauver(nom, l): a = np.concatenate([np.concatenate(l[:2], 1), np.concatenate(l[2:], 1)], 0); o = np.ones(a.shape + (4,)); o[..., 3] = a; garder(nom, o)
    T = 2 * math.pi; g = np.random.default_rng(77); l = []
    d = Dessin(); d.rond(.955, .012); d.rond(.925, .005); d.rond(.76, .008)                                                    # feu : la couronne de signes
    for i in range(30): d.signe(.842, i * T / 30, .105, g)
    for i in range(6): flamme(d, .955 - .045, i * T / 6 + T / 60, .055, .006)
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .008); d.poly(14, .93, .009, 0, 5); d.poly(7, .93, .006, 0, 1, 150); d.rond(.535, .010); d.rond(.50, .004)
    for i in range(7): x, y = d.p(.93, i * T / 7); R = .035 * d.c; d.d.ellipse([x - R, y - R, x + R, y + R], fill=0, outline=255, width=int(.009 * d.c))
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .016); d.rond(.62, .008)
    for i in range(12): flamme(d, .64, i * T / 12, .26, .012)
    d.poly(9, .62, .011, 0, 4); d.rond(.22, .016)
    for i in range(6): flamme(d, .23, i * T / 6, .16, .012)
    l.append(d.fin())
    d = Dessin()                                                                                                             # marques au bord : elles tournent seules
    for i in range(48): d.trait(d.p(.90 if i % 4 else .84, i * T / 48), d.p(.96, i * T / 48), .006 if i % 4 else .014)
    for i in range(4): d.d.arc([d.c * .22, d.c * .22, d.c * 1.78, d.c * 1.78], i * 90 + 8, i * 90 + 62, fill=255, width=int(.014 * d.c))
    l.append(d.fin()); sauver('cercle_feu', l)
    g = np.random.default_rng(12); l = []
    d = Dessin(); d.rond(.955, .010); d.rond(.80, .005); d.rond(.775, .010)                                                   # lumière : fine, ronde, en pétales
    for i in range(36): d.signe(.875, i * T / 36, .082, g) if i % 3 else d.d.ellipse([d.p(.875, i * T / 36)[0] - .02 * d.c, d.p(.875, i * T / 36)[1] - .02 * d.c, d.p(.875, i * T / 36)[0] + .02 * d.c, d.p(.875, i * T / 36)[1] + .02 * d.c], fill=255)
    l.append(d.fin())
    d = Dessin(); d.rond(.94, .007)
    for i in range(12):
        c = d.p(.47, i * T / 12); R = .47 * d.c; d.d.ellipse([c[0] - R, c[1] - R, c[0] + R, c[1] + R], outline=190, width=int(.007 * d.c))
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .012); d.rond(.40, .012)
    for i in range(16):
        a = i * T / 16; h = .93 if i % 2 == 0 else .72; w = T / 40; q = [d.p(.42, a - w), d.p(h, a), d.p(.42, a + w)]; d.trait(q[0], q[1], .010); d.trait(q[1], q[2], .010)
    d.poly(8, .40, .010, 0, 3)
    l.append(d.fin())
    d = Dessin()
    for i in range(72): d.trait(d.p(.92 if i % 6 else .86, i * T / 72), d.p(.96, i * T / 72), .005 if i % 6 else .010)
    for i in range(8): c = d.p(.80, i * T / 8); R = .045 * d.c; d.d.ellipse([c[0] - R, c[1] - R, c[0] + R, c[1] + R], outline=255, width=int(.010 * d.c))
    l.append(d.fin()); sauver('cercle_lumiere', l)

# ------------------------------------------------------------------ le sol : fissures (lave) et brûlure
def sol():
    n = 512; g = np.random.default_rng(5); y, x = np.mgrid[0:n, 0:n]; X = (x - n / 2) / (n / 2); Y = (y - n / 2) / (n / 2); r = np.hypot(X, Y); B = bruit(n, 5, g); C = bruit(n, 12, g)
    im = Image.new('L', (n * 2, n * 2), 0); d = ImageDraw.Draw(im)
    def branche(px, py, a, e, long, prof):
        while long > 0 and e > .8:
            q = g.uniform(14, 34); nx, ny = px + math.cos(a) * q, py + math.sin(a) * q; d.line([px, py, nx, ny], fill=255, width=int(e)); d.ellipse([nx - e / 2, ny - e / 2, nx + e / 2, ny + e / 2], fill=255)
            px, py = nx, ny; a += g.uniform(-.55, .55); e *= .93; long -= q
            if prof and g.random() < .34: branche(px, py, a + g.choice([-1, 1]) * g.uniform(.5, 1.1), e * .7, long * .6, prof - 1)
    for i in range(11): branche(n + g.uniform(-20, 20), n + g.uniform(-20, 20), i * 2 * math.pi / 11 + g.uniform(-.2, .2), g.uniform(13, 22), g.uniform(330, 500), 2)
    f = np.asarray(im.resize((n, n), Image.LANCZOS)).astype(float) / 255; coeur = f * (1 - lisse(.75, .98, r)); halo = nd.gaussian_filter(coeur, 5) * 1.5 + nd.gaussian_filter(coeur, 16) * 1.3
    x1 = np.clip(coeur * (1.1 - .5 * r) + halo * .55 * (.5 + C) , 0, 1); lave = np.zeros((n, n, 4)); lave[..., :3] = rampe(x1, FEU); lave[..., 3] = np.clip(coeur + halo * .6, 0, 1) * (1 - lisse(.8, .99, r))
    br = lisse(1.0, .15, r + (B - .5) * .7 + (C - .5) * .25); bru = np.zeros((n, n, 4)); bru[..., :3] = (.05 + .05 * C)[..., None] * np.array([1, .85, .75]); bru[..., 3] = np.clip(br * .88 + coeur * .5, 0, .94) * (1 - lisse(.86, .99, r))
    garder('sol', np.concatenate([lave, bru], 1))

def roche():
    n = 256; g = np.random.default_rng(9); pts = g.uniform(0, n, (46, 2)); y, x = np.mgrid[0:n, 0:n]; ds = []
    for px, py in pts: dx = np.abs(x - px); dy = np.abs(y - py); ds.append(np.hypot(np.minimum(dx, n - dx), np.minimum(dy, n - dy)))
    ds = np.sort(np.stack(ds), 0); fente = ds[1] - ds[0]; B = bruit(n, 6, g); C = bruit(n, 24, g); fente = fente + (C - .5) * 7
    gris = .13 + .16 * B + .10 * C - .07 * (1 - lisse(0, 7, fente)); r = np.ones((n, n, 4)); r[..., :3] = gris[..., None] * np.array([1.06, .93, .86])
    k = np.clip(1 - lisse(-2, 5.5, fente), 0, 1) * lisse(.35, .6, B) * .8; k = np.clip(k + .5 * nd.gaussian_filter(k, 4, mode='wrap') * 1.4, 0, 1); l = np.zeros((n, n, 4)); l[..., :3] = rampe(k ** .8, FEU); l[..., 3] = k
    garder('roche', np.concatenate([r, l], 1))

TOUT = dict(feu=feu, explosion=explosion, fumee=fumee, formes=formes, rubans=rubans, cercles=cercles, sol=sol, roche=roche)
if __name__ == '__main__':
    os.makedirs(SORTIE, exist_ok=True)
    for q in sys.argv[1:] or TOUT: TOUT[q]()
