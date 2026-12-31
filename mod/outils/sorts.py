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
    C.append(crane(n)); C.append(plume_feuille(n)); C.append(corolle(n))                                                      # 10 crâne, 11 feuille de lumière, 12 corolle
    C.append(np.exp(-((r - .74) / .10) ** 2) * lisse(-.2, .9, x) * fin * 1.2)                                                 # 13 croissant
    C.append(np.exp(-(x / .30) ** 2) * lisse(1, .2, np.abs(y)) * .8 + np.exp(-(x / .08) ** 2) * lisse(1, .1, np.abs(y)) * .6) # 14 colonne
    C.append(np.clip(np.exp(-((r - .55) / .22) ** 2) * (.2 + 1.1 * polaire), 0, 1) * fin)                                     # 15 brume en anneau
    while len(C) < 16: C.append(np.zeros((n, n)))
    a = np.concatenate([np.concatenate(C[i * 4:i * 4 + 4], 1) for i in range(4)], 0); o = np.ones(a.shape + (4,)); o[..., 3] = a; garder('formes', o)

def tracer(n, k=4): i = Image.new('L', (n * k, n * k), 0); return i, ImageDraw.Draw(i), n * k
def crane(n):
    """Une tête de mort sculptée : front haut, arcades en colère, pommettes, dents, mâchoire détachée. Le relief vient d'une carte de hauteur."""
    from scipy.interpolate import splprep, splev
    k = 4; N = n * k
    def forme(pts, lisser=True):
        p = np.array(pts, float); q = np.concatenate([p, [[1 - x, y] for x, y in p[::-1]]])
        if lisser: q = np.concatenate([q, q[:1]]); q = np.array(splev(np.linspace(0, 1, 240), splprep(q.T, s=.0004, per=1)[0])).T
        return q
    def pose(q, i=None):
        i = i or Image.new('L', (N, N), 0); ImageDraw.Draw(i).polygon([(x * N, y * N) for x, y in q], fill=255); return i
    m = lambda i: np.asarray(i).astype(float) / 255
    tete = m(pose(forme([(.47, .06), (.32, .09), (.205, .20), (.18, .34), (.21, .46), (.20, .53), (.245, .61), (.33, .635), (.355, .73), (.42, .755), (.48, .755)])))
    mach = m(pose(forme([(.47, .805), (.40, .80), (.345, .765), (.305, .66), (.272, .66), (.285, .80), (.355, .915), (.43, .945), (.48, .945)])))
    oeil = Image.new('L', (N, N), 0)
    for c in (0, 1):
        q = np.array([(.265, .385), (.34, .395), (.455, .465), (.452, .515), (.405, .56), (.315, .55), (.262, .49)]); q = np.concatenate([q, q[:1]]); q = np.array(splev(np.linspace(0, 1, 120), splprep(q.T, s=.0002, per=1)[0])).T
        if c: q[:, 0] = 1 - q[:, 0]
        pose(q, oeil)
    oeil = m(oeil); nez = Image.new('L', (N, N), 0)
    for c in (0, 1): q = np.array([(.494, .545), (.462, .615), (.452, .645), (.475, .655), (.494, .635)]); q[:, 0] = 1 - q[:, 0] if c else q[:, 0]; pose(q, nez)
    nez = m(nez); trait = Image.new('L', (N, N), 0); d = ImageDraw.Draw(trait)
    for j in range(-3, 4): x = .5 + j * .036; d.line([(x * N, .69 * N), ((.5 + j * .034) * N, .765 * N)], fill=255, width=int(.007 * N)); d.line([((.5 + j * .033) * N, .80 * N), ((.5 + j * .031) * N, .862 * N)], fill=200, width=int(.006 * N))
    for l in ([(.60, .07), (.585, .13), (.61, .17), (.59, .235), (.605, .28)], [(.61, .17), (.655, .20), (.66, .235)]): d.line([(x * N, y * N) for x, y in l], fill=190, width=int(.006 * N))
    trait = nd.gaussian_filter(m(trait), 1.5); plein = np.clip(tete + mach, 0, 1); g = nd.gaussian_filter
    creux = g(oeil, .030 * N) * 1.5 + g(nez, .014 * N) * .7; y, x = np.mgrid[0:N, 0:N] / N; dx = np.abs(x - .5)
    haut = nd.distance_transform_edt(plein) / N; h = g(np.sqrt(np.minimum(haut, .10)), .022 * N) * .34 + .16 * np.sqrt(np.clip(1 - ((x - .5) / .36) ** 2 - ((y - .36) / .36) ** 2, 0, 1)) + .030 * np.exp(-((dx - .20) / .055) ** 2 - ((y - .585) / .032) ** 2) + .034 * np.exp(-((dx - .125) / .085) ** 2 - ((y - .372 - (.12 - dx) * .35) / .026) ** 2) - .030 * np.exp(-((dx - .16) / .04) ** 2 - ((y - .69) / .05) ** 2) - .05 * creux - .010 * trait
    gy, gx = np.gradient(h * N); nz = 1 / np.sqrt(1 + (gx * 1.5) ** 2 + (gy * 1.5) ** 2); lum = np.clip((gy * .93 + gx * .22 + .76) * nz, 0, 1.2); lum = np.maximum(lum, .62 * np.exp(-(dx / .13) ** 4 - ((y - .728) / .035) ** 4))
    v = plein * (.12 + .92 * lum ** 1.6) * (1 - .75 * trait) * (1 - .94 * g(oeil, 3)) * (1 - .92 * g(nez, 2)); v += .16 * plein * np.exp(-(nd.distance_transform_edt(plein) / (.007 * N)) ** 2)
    v = v.reshape(n, k, n, k).mean((1, 3)); p = plein.reshape(n, k, n, k).mean((1, 3)); return np.clip(v + .38 * nd.gaussian_filter(p, n * .035) * (1 - p), 0, 1)
def plume_feuille(n):
    y, x = np.mgrid[0:n, 0:n] / n * 2 - 1; t = np.clip((x + .8) / 1.6, 0, 1); w = .36 * np.sin(np.pi * t ** .8) ** .8 * (np.abs(x) < .8); dd = np.abs(y); a = lisse(1, .82, dd / np.maximum(w, 1e-3)) * (w > .01); nerv = np.exp(-(y / .014) ** 2) + .7 * np.exp(-(((x * 6 - dd * 7) % 1 - .5) / .10) ** 2) * (dd < w); return np.clip(a * .5 + a * nerv * .6, 0, 1)
def corolle(n):
    y, x = np.mgrid[0:n, 0:n] / n * 2 - 1; r = np.hypot(x, y); an = np.arctan2(y, x); b = .52 + .34 * np.abs(np.cos(an * 2.5)) ** .7; a = lisse(1, .86, r / b); return np.clip(a * (.35 + .5 * r / b) + np.exp(-(r / .13) ** 2) + .5 * a * np.abs(np.cos(an * 2.5)) ** 24, 0, 1)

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

def cercles_voies():
    def sauver(nom, l): a = np.concatenate([np.concatenate(l[:2], 1), np.concatenate(l[2:], 1)], 0); o = np.ones(a.shape + (4,)); o[..., 3] = a; garder(nom, o)
    T = 2 * math.pi; g = np.random.default_rng(41); l = []
    d = Dessin(); d.rond(.955, .014); d.rond(.73, .006); d.rond(.70, .012)                                                    # ombre : des crocs, des lunes, une étoile brisée
    for i in range(24): d.signe(.83, i * T / 24, .13, g)
    for i in range(48): a = i * T / 48; d.d.polygon([d.p(.70, a - .035), d.p(.63 if i % 2 else .57, a), d.p(.70, a + .035)], fill=255)
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .008)
    for i in range(3): d.poly(3, .93, .011, i * T / 9)
    d.rond(.46, .012)
    for i in range(9): x, y = d.p(.70, i * T / 9 + T / 18); R = .075 * d.c; ux, uy = math.cos(i * T / 9 + T / 18) * .035 * d.c, math.sin(i * T / 9 + T / 18) * .035 * d.c; d.d.ellipse([x - R, y - R, x + R, y + R], fill=255); d.d.ellipse([x + ux - R * .86, y + uy - R * .86, x + ux + R * .86, y + uy + R * .86], fill=0)
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .016); d.rond(.56, .008)
    for i in range(10):
        a = i * T / 10; q = [d.p(.58, a - .10), d.p(.74, a + .05), d.p(.90, a - .02), d.p(.76, a + .13), d.p(.58, a + .10)]
        for j in range(4): d.trait(q[j], q[j + 1], .011)
    d.poly(5, .56, .013, .3, 2)
    d.d.ellipse([d.c * .80, d.c * .80, d.c * 1.20, d.c * 1.20], outline=255, width=int(.014 * d.c)); d.d.ellipse([d.c * .955, d.c * .82, d.c * 1.045, d.c * 1.18], fill=255)
    l.append(d.fin())
    d = Dessin()
    for i in range(36): d.d.polygon([d.p(.96, i * T / 36 - .03), d.p(.80 if i % 3 == 0 else .89, i * T / 36 + .02), d.p(.96, i * T / 36 + .03)], fill=255)
    for i in range(3): d.d.arc([d.c * .28, d.c * .28, d.c * 1.72, d.c * 1.72], i * 120 + 10, i * 120 + 78, fill=255, width=int(.016 * d.c))
    l.append(d.fin()); sauver('cercle_ombre', l)
    g = np.random.default_rng(58); l = []
    def feuille(d, r, a, h, e, plein=0):
        ux, uy = math.cos(a), math.sin(a); f = lambda t, c: (d.c + (ux * (r + t * h) - uy * c * h) * d.c, d.c + (uy * (r + t * h) + ux * c * h) * d.c); n = 14
        q = [f(i / n, .30 * math.sin(math.pi * (i / n) ** .8)) for i in range(n + 1)] + [f(i / n, -.30 * math.sin(math.pi * (i / n) ** .8)) for i in range(n, -1, -1)]
        if plein: d.d.polygon(q, fill=plein)
        d.d.line(q, fill=255, width=int(e * d.c), joint='curve'); d.trait(f(0, 0), f(.8, 0), e * .7)
    d = Dessin(); d.rond(.80, .006)                                                                                          # nature : deux lianes tressées, des feuilles, des fleurs
    for s0 in (0, math.pi): d.d.line([d.p(.875 + .055 * math.sin(i * T * 12 / 360 + s0), i * T / 360) for i in range(361)], fill=255, width=int(.012 * d.c), joint='curve')
    for i in range(24): feuille(d, .80, i * T / 24 + .06, -.09, .006)
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .008)
    for i in range(8): feuille(d, .16, i * T / 8, .74, .010)
    for i in range(8): feuille(d, .40, i * T / 8 + T / 16, .50, .007)
    d.rond(.15, .012)
    l.append(d.fin())
    d = Dessin(); d.rond(.93, .014); d.rond(.60, .008)
    for i in range(6):
        c = d.p(.765, i * T / 6)
        for j in range(5): x, y = c[0] + math.cos(j * T / 5 + i) * .055 * d.c, c[1] + math.sin(j * T / 5 + i) * .055 * d.c; R = .042 * d.c; d.d.ellipse([x - R, y - R, x + R, y + R], outline=255, width=int(.009 * d.c))
        d.d.ellipse([c[0] - .02 * d.c, c[1] - .02 * d.c, c[0] + .02 * d.c, c[1] + .02 * d.c], fill=255)
        q = [d.p(.60 - .36 * k / 40, i * T / 6 + 1.9 * k / 40) for k in range(41)]; d.d.line(q, fill=255, width=int(.012 * d.c), joint='curve')
    d.rond(.23, .014)
    l.append(d.fin())
    d = Dessin()
    for i in range(12): feuille(d, .84, i * T / 12, .12, .007, 140)
    for i in range(12): d.d.arc([d.c * .10, d.c * .10, d.c * 1.90, d.c * 1.90], i * 30 + 8, i * 30 + 22, fill=255, width=int(.010 * d.c))
    l.append(d.fin()); sauver('cercle_nature', l)

# ------------------------------------------------------------------ la brume des esprits : comme le feu, mais sans couleur (chaque Voie met la sienne)
def spectre():
    def c(t, d, k):
        o = np.ones(t.shape + (4,)); v = np.clip(.42 + .75 * t + .15 * d, 0, 1); o[..., :3] = v[..., None]; o[..., 3] = np.maximum(lisse(.02, .34, t), .75 * lisse(.04, .6, d)) * (1 - lisse(.6, 1, k)); return o
    garder('spectre', planche(film(31, 64, 128, 192, .18, 2.3, .16, 1.0, .030, .05, .34, c), 8))

# ------------------------------------------------------------------ les objets : 4 x 4 cases de 128, en couleurs, à bord net
def objets():
    n, k = 128, 6; N = n * k; g = np.random.default_rng(19); T = 2 * math.pi
    def neuf(): i = Image.new('RGBA', (N, N), (0, 0, 0, 0)); return i, ImageDraw.Draw(i)
    def feuille(d, cx, cy, l, w, a, c, bord, nerv):
        ux, uy = math.cos(a), math.sin(a); f = lambda t, s: ((cx + ux * (t - .5) * l - uy * s) * N, (cy + uy * (t - .5) * l + ux * s) * N); m = 24; q = [f(i / m, w * math.sin(math.pi * (i / m) ** .75)) for i in range(m + 1)] + [f(i / m, -w * math.sin(math.pi * (i / m) ** .75)) for i in range(m, -1, -1)]
        d.polygon(q, fill=c); d.polygon([f(i / m, 0) for i in range(m + 1)] + [f(i / m, -w * math.sin(math.pi * (i / m) ** .75)) for i in range(m, -1, -1)], fill=tuple(int(v * .82) for v in c[:3]) + (255,)); d.line(q, fill=bord, width=int(.008 * N)); d.line([f(-.08, 0), f(.95, 0)], fill=nerv, width=int(.012 * N))
        for i in range(2, 9): t = i / 10; s = w * math.sin(math.pi * t ** .75) * .8; d.line([f(t, 0), f(min(1, t + .12), s)], fill=nerv, width=int(.006 * N)); d.line([f(t, 0), f(min(1, t + .12), -s)], fill=nerv, width=int(.006 * N))
    C = []
    for c in ((92, 158, 58), (128, 184, 66), (62, 128, 56)): i, d = neuf(); feuille(d, .5, .5, .84, .20, -.2, c + (255,), tuple(int(v * .55) for v in c) + (255,), tuple(min(255, int(v * 1.35)) for v in c) + (255,)); C.append(i)
    def fleur(p, p2, coeur):
        i, d = neuf()
        for j in range(5):
            a = j * T / 5 - T / 4; x, y = .5 + math.cos(a) * .23, .5 + math.sin(a) * .23; d.ellipse([(x - .17) * N, (y - .17) * N, (x + .17) * N, (y + .17) * N], fill=p, outline=p2, width=int(.012 * N))
        for j in range(5): a = j * T / 5 - T / 4; d.line([(.5 * N, .5 * N), ((.5 + math.cos(a) * .28) * N, (.5 + math.sin(a) * .28) * N)], fill=p2, width=int(.014 * N))
        d.ellipse([.40 * N, .40 * N, .60 * N, .60 * N], fill=coeur, outline=p2, width=int(.010 * N)); return i
    C.append(fleur((255, 176, 206, 255), (214, 104, 150, 255), (255, 214, 96, 255))); C.append(fleur((236, 248, 255, 255), (150, 190, 214, 255), (255, 226, 120, 255)))
    OS, OSO = (232, 224, 200, 255), (150, 138, 112, 255)
    def os_(casse):
        i, d = neuf(); f = .30 if casse else .12; d.line([(f * N, .5 * N), (.84 * N, .5 * N)], fill=OSO, width=int(.17 * N)); d.line([(f * N, .49 * N), (.84 * N, .49 * N)], fill=OS, width=int(.12 * N))
        for x in ((.86,) if casse else (.14, .86)):
            for y in (.41, .59): d.ellipse([(x - .10) * N, (y - .10) * N, (x + .10) * N, (y + .10) * N], fill=OSO); d.ellipse([(x - .08) * N, (y - .085) * N, (x + .08) * N, (y + .07) * N], fill=OS)
        if casse: d.polygon([(.22 * N, .38 * N), (.36 * N, .44 * N), (.28 * N, .50 * N), (.37 * N, .55 * N), (.22 * N, .62 * N)], fill=(0, 0, 0, 0))
        return i
    C.append(os_(False)); C.append(os_(True))
    i, d = neuf(); e = lambda x, y, a, b, v: d.ellipse([(x - a) * N, (y - b) * N, (x + a) * N, (y + b) * N], fill=v)                                                     # 7 crâne
    e(.5, .43, .335, .325, OSO); d.rounded_rectangle([.315 * N, .55 * N, .685 * N, .84 * N], .07 * N, fill=OSO); e(.5, .42, .305, .30, OS); d.rounded_rectangle([.345 * N, .56 * N, .655 * N, .81 * N], .05 * N, fill=OS); N2 = (34, 20, 44, 255); e(.375, .47, .09, .10, N2); e(.625, .47, .09, .10, N2); d.polygon([(.5 * N, .56 * N), (.45 * N, .65 * N), (.55 * N, .65 * N)], fill=N2)
    for q in range(1, 5): d.line([((.345 + q * .062) * N, .71 * N), ((.345 + q * .062) * N, .82 * N)], fill=N2, width=int(.014 * N))
    C.append(i)
    i, d = neuf(); q = [(.12 + .76 * t, .72 - .5 * math.sin(math.pi * .5 * t) - .0) for t in np.linspace(0, 1, 20)]; d.line([(x * N, y * N) for x, y in q], fill=OSO, width=int(.15 * N), joint='curve'); d.line([(x * N, (y - .01) * N) for x, y in q], fill=OS, width=int(.10 * N), joint='curve'); C.append(i)   # 8 côte
    for v in range(3):                                                                                                                                                       # 9 à 11 : des bouquets de feuillage
        i, d = neuf(); l = [(math.sqrt(g.random()) * .34, g.random() * T, g.uniform(.20, .30)) for _ in range(46)]; l.sort(key=lambda q: -q[0])
        for r, a, h in l:
            x, y = .5 + math.cos(a) * r, .5 + math.sin(a) * r * .9; b = .62 + .5 * (1 - y) + g.uniform(-.12, .12); c = tuple(int(np.clip(w * b, 0, 255)) for w in ((96, 160, 58), (120, 176, 62), (74, 142, 62))[(v + int(g.integers(0, 2))) % 3]); feuille(d, x, y, h, h * .26, a + g.uniform(-.7, .7), c + (255,), tuple(int(w * .6) for w in c) + (255,), tuple(min(255, int(w * 1.25)) for w in c) + (255,))
        if v == 2:
            for _ in range(5): x, y = .5 + g.uniform(-.26, .26), .5 + g.uniform(-.26, .26); [d.ellipse([(x + math.cos(j * T / 5) * .035 - .03) * N, (y + math.sin(j * T / 5) * .035 - .03) * N, (x + math.cos(j * T / 5) * .035 + .03) * N, (y + math.sin(j * T / 5) * .035 + .03) * N], fill=(255, 190, 214, 255)) for j in range(5)]; d.ellipse([(x - .02) * N, (y - .02) * N, (x + .02) * N, (y + .02) * N], fill=(255, 222, 110, 255))
        C.append(i)
    i, d = neuf(); q = [(.5 + math.cos(j * T / 11) * g.uniform(.26, .40), .5 + math.sin(j * T / 11) * g.uniform(.26, .40)) for j in range(11)]; d.polygon([(x * N, y * N) for x, y in q], fill=(112, 78, 50, 255), outline=(66, 44, 28, 255)); [d.ellipse([(.5 + a - .04) * N, (.5 + b - .03) * N, (.5 + a + .04) * N, (.5 + b + .03) * N], fill=c) for a, b, c in ((-.1, -.1, (140, 100, 66, 255)), (.12, .02, (86, 58, 36, 255)), (-.04, .14, (136, 96, 62, 255)))]; C.append(i)   # 12 motte
    i, d = neuf(); feuille(d, .5, .5, .7, .24, .4, (255, 190, 214, 255), (222, 120, 160, 255), (255, 224, 236, 255)); C.append(i)                                             # 13 pétale
    i, d = neuf(); d.polygon([(.06 * N, .5 * N), (.80 * N, .36 * N), (.94 * N, .5 * N), (.80 * N, .64 * N)], fill=(92, 122, 48, 255), outline=(48, 66, 26, 255)); d.polygon([(.06 * N, .5 * N), (.80 * N, .40 * N), (.86 * N, .5 * N)], fill=(158, 190, 88, 255)); C.append(i)   # 14 épine, la pointe à gauche
    C.append(neuf()[0])
    a = [np.asarray(i.resize((n, n), Image.LANCZOS)).astype(float) / 255 for i in C]
    for q in a: m = q[..., 3:] > .02; q[..., :3] = np.where(m, q[..., :3] / np.maximum(1e-3, 1), q[..., :3]); q[..., 3] = q[..., 3] > .5
    garder('objets', np.concatenate([np.concatenate(a[i * 4:i * 4 + 4], 1) for i in range(4)], 0))

# ------------------------------------------------------------------ les lianes : quatre bandes de 64 qui bouclent (ronce, écorce, os, chaîne)
def lianes():
    L, H = 512, 64; g = np.random.default_rng(27); y = np.linspace(-1, 1, H)[:, None]; x = np.arange(L)[None]; B = bruit(512, 10, g); F = B[:H][:, (np.arange(L) * 1) % 512]; S = B[(np.arange(H) * 6) % 512][:, (np.arange(L) // 2) % 512]
    def bande(large, c0, c1, tex): v = np.sqrt(np.clip(1 - (y / large) ** 2, 0, 1)) * np.ones((H, L)); lum = np.clip(.35 + .65 * np.clip(v * .8 - y * .35, 0, 1.2), 0, 1.2)[..., None] * (.75 + .5 * tex[..., None]); o = np.zeros((H, L, 4)); o[..., :3] = np.clip((np.array(c0) * (1 - tex[..., None]) + np.array(c1) * tex[..., None]) * lum, 0, 1); o[..., 3] = np.abs(y) < large; return o
    r = bande(.46, (.20, .30, .11), (.42, .56, .20), S)
    for i in range(16):                                                                                                      # les épines
        px = i * 32 + 9; s = 1 if i % 2 else -1
        for yy in range(H):
            q = (y[yy, 0] * s - .40) / .58
            if 0 <= q <= 1: w = 8 * (1 - q); a = int(px + 7 * q - w); b = int(px + 7 * q + w); r[yy, [k % L for k in range(a, b + 1)]] = (.62 - .15 * q, .58 - .2 * q, .30 - .1 * q, 1)
    e = bande(.98, (.20, .13, .08), (.46, .33, .20), np.clip(S * 1.25 - .1, 0, 1)); o = bande(.60, (.66, .62, .50), (.95, .92, .82), F)
    for i in range(4): c = i * 128 + 64; m = np.exp(-((x - c) / 11.0) ** 2); large = .60 + .36 * m; o = np.where((np.abs(y) < large)[..., None], np.concatenate([np.clip(np.array([.90, .86, .74]) * (.55 + .45 * np.sqrt(np.clip(1 - (y / large) ** 2, 0, 1)))[..., None] - .10 * (np.abs(np.abs(x - c) - 13) < 2)[..., None], 0, 1), np.ones((H, L, 1))], -1) if i == 0 else o, o) if i == 0 else o
    ch = np.zeros((H, L, 4))
    for i in range(16):
        c = i * 32 + 16
        if i % 2 == 0: q = np.hypot(np.minimum(np.abs(x - c), L - np.abs(x - c)) / 23.0, y / .74); m = (q < 1) & (q > .52)
        else: m = (np.abs(x - c) < 22) & (np.abs(y) < .20)
        lum = (.55 + .45 * np.clip(-y * 1.1 + .4, 0, 1)) * np.ones((H, L)); ch[m] = np.stack([.42 * lum, .36 * lum, .52 * lum, np.ones((H, L))], -1)[m]
    garder('lianes', np.concatenate([r, e, o, ch], 0))

# ------------------------------------------------------------------ une aile déployée, attache à gauche, bord d'attaque en haut : phénix et anges
def aile():
    n, k = 512, 3; N = n * k; im = np.zeros((N, N)); al = np.zeros((N, N)); y, x = np.mgrid[0:N, 0:N] / N; x = x * 1.36; y = y * 1.06   # de la place au bout : aucune plume coupée
    bras = lambda t: (.03 + .90 * t, .40 - .30 * math.sin(math.pi * min(1, t * 1.15) * .55) + .10 * t * t)
    for rang, (m, l0, l1, w0, lum) in enumerate(((17, .30, .60, .050, .80), (15, .20, .34, .046, .92), (12, .11, .17, .044, 1.05))):
        for i in range(m):
            t = (i + .5) / m; px, py = bras(t); a = math.pi * (.50 - .47 * t ** 1.5) + .12; l = (l0 + (l1 - l0) * math.sin(math.pi * (.15 + .75 * t))); ux, uy = math.cos(a), math.sin(a)
            u = ((x - px) * ux + (y - py) * uy) / l; v = (-(x - px) * uy + (y - py) * ux) / w0; w = np.where((u > 0) & (u < 1), np.sin(np.pi * np.clip(u, 0, 1) ** .55) ** .5 * (1 - .15 * u), 0); m0 = np.abs(v) < w
            f = lum * (.52 + .40 * u + .20 * np.clip(v / np.maximum(w, 1e-3), -1, 1)) + .30 * np.exp(-(v / .10) ** 2) + .07 * np.sin((u * 40 + np.abs(v) * 5)); im = np.where(m0, f, im); al = np.where(m0, 1, al)
    for i in range(60): px, py = bras(i / 59); q = np.hypot(x - px, y - py) < .030 * (1 - .6 * i / 59) + .006; im = np.where(q, 1.0, im); al = np.where(q, 1, al)
    red = lambda q: q.reshape(n, k, n, k).mean((1, 3)); al = red(al); im = red(im) / 1.0; o = np.zeros((n, n, 4)); o[..., :3] = np.clip(im, 0, 1)[..., None]; o[..., 3] = np.clip(al + .35 * nd.gaussian_filter(al, 6) * (1 - al), 0, 1); o[..., :3] = np.where((al > .02)[..., None], o[..., :3], .8); garder('aile', o)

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

TOUT = dict(feu=feu, explosion=explosion, fumee=fumee, formes=formes, rubans=rubans, cercles=cercles, sol=sol, roche=roche, cercles_voies=cercles_voies, spectre=spectre, objets=objets, lianes=lianes, aile=aile)
if __name__ == '__main__':
    os.makedirs(SORTIE, exist_ok=True)
    for q in sys.argv[1:] or TOUT: TOUT[q]()
