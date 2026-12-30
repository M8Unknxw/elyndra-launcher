#!/usr/bin/env python3
"""Fabrique distribution/distribution.json, la liste des fichiers que le launcher installe,
et distribution/distribution-equipe.json, la même liste avec le mod Elyndra à l'essai.

Lancé par l'action GitHub « Distribution » (.github/workflows/distribution.yml) quand
distribution/ change, ou à la main depuis l'onglet Actions pour reprendre les dernières
versions des mods.

  python3 outils/distribution.py           écrit les fichiers, sans rien envoyer
  python3 outils/distribution.py --git     fait aussi les deux commits (l'action pousse ensuite)
  python3 outils/distribution.py --mods    passe d'abord aux dernières versions des mods (écrites dans source.json)

Sécurité : chaque mod est épinglé dans source.json (« version » = identifiant Modrinth, « sha512 »). Un fichier
différent est refusé, et rien ne change chez les joueurs sans que source.json change. Un fichier déjà dans
distribution.json ne peut pas non plus changer de contenu à la même adresse.

Ce qui est téléchargé :
  - Fabric (chargeur et bibliothèques) depuis maven.fabricmc.net ;
  - les mods et shaders depuis Modrinth (jamais hébergés par nous) ;
  - distribution/fichiers/ : réglages imposés, remis à l'identique à chaque lancement ;
  - distribution/premiers/ : réglages de départ, posés une seule fois (le joueur peut les changer).

L'essai de l'équipe : un seul distribution/mods-equipe/elyndra-X.Y.Z.jar, posé par l'action « Mod ». Sans lui
(ou s'il ne va pas avec le reste), les deux listes sont identiques. Elles sont toujours refaites ensemble.

Les fichiers du dépôt sont servis par une adresse liée au commit : une mise à jour en
cours d'envoi ne peut jamais mélanger deux versions.
"""
import hashlib
import io
import json
import os
import re
import subprocess
import sys
import urllib.parse
import urllib.request
import zipfile

RACINE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(RACINE, 'distribution')
DEPOT = os.environ.get('GITHUB_REPOSITORY', 'M8Unknxw/elyndra-launcher')
AGENT = 'M8Unknxw/elyndra-launcher (launcher du serveur Elyndra)'
GIT = '--git' in sys.argv
MODS = '--mods' in sys.argv


def lire(url):
    r = urllib.request.Request(url, headers={'User-Agent': AGENT})
    with urllib.request.urlopen(r, timeout=60) as f:
        if not f.geturl().startswith('https://'):
            sys.exit(f'Adresse refusée : {f.geturl()}')
        return f.read()


def deja_publies():
    # La liste de l'équipe n'est pas relue : elle a les mêmes fichiers de tiers, seul notre mod change.
    try:
        d = json.load(open(os.path.join(DIST, 'distribution.json'), encoding='utf-8'))
    except FileNotFoundError:
        return {}
    r = {}

    def voir(l):
        for m in l:
            r[m['artifact']['url']] = m['artifact']
            voir(m.get('subModules', []))
    voir(d['servers'][0]['modules'])
    return r


def telecharger(url, hotes):
    """Un fichier d'un tiers : hôte prévu, et même contenu que la dernière fois à cette adresse."""
    if urllib.parse.urlsplit(url).scheme != 'https' or urllib.parse.urlsplit(url).hostname not in hotes:
        sys.exit(f'Hôte refusé : {url}')
    d = lire(url)
    a = PUBLIES.get(url)
    if a and (a['MD5'] != hashlib.md5(d).hexdigest() or a.get('SHA256', hashlib.sha256(d).hexdigest()) != hashlib.sha256(d).hexdigest()):
        sys.exit(f'Ce fichier a changé sans changer d\'adresse, refusé : {url}')
    return d


def empreinte(donnees):
    # MD5 : pour les launchers d'avant la 1.0.7 ; SHA256 : à partir de la 1.0.7
    return {'size': len(donnees), 'MD5': hashlib.md5(donnees).hexdigest(), 'SHA256': hashlib.sha256(donnees).hexdigest()}


def git(*a):
    return subprocess.run(['git', *a], cwd=RACINE, check=True, capture_output=True, text=True).stdout.strip()


def brut(sha, chemin):
    return f'https://raw.githubusercontent.com/{DEPOT}/{sha}/' + urllib.parse.quote(chemin)


def maven(nom):
    g, a, v = nom.split(':')[:3]
    return f"{g.replace('.', '/')}/{a}/{v}/{a}-{v}.jar"


SOURCE = os.path.join(DIST, 'source.json')
src = json.load(open(SOURCE, encoding='utf-8'))
SRC_AVANT = json.dumps(src)
PUBLIES = deja_publies()
s = src['serveur']
mc = s['minecraft']

# --- Fabric : le profil donné par Fabric, gardé dans le dépôt (il ne doit plus bouger)
chemin_profil = f"distribution/generes/fabric-loader-{src['fabric']}-{mc}.json"
if os.path.exists(os.path.join(RACINE, chemin_profil)):
    octets_profil = open(os.path.join(RACINE, chemin_profil), 'rb').read()  # déjà relu : on ne le reprend plus chez Fabric
    profil = json.loads(octets_profil)
else:
    profil = json.loads(lire(f"https://meta.fabricmc.net/v2/versions/loader/{mc}/{src['fabric']}/profile/json"))
    os.makedirs(os.path.join(DIST, 'generes'), exist_ok=True)
    octets_profil = json.dumps(profil, indent=2).encode()
    open(os.path.join(RACINE, chemin_profil), 'wb').write(octets_profil)
if profil['id'] != f"fabric-loader-{src['fabric']}-{mc}" or profil['mainClass'] != 'net.fabricmc.loader.impl.launch.knot.KnotClient':
    sys.exit('Profil Fabric inattendu : à relire avant de continuer.')

# --- Mods et shaders depuis Modrinth
def version_modrinth(entree, chargeurs):
    if MODS and not entree.get('pourquoi'):  # « pourquoi » : version gardée exprès, jamais changée toute seule
        q = urllib.parse.urlencode({'loaders': json.dumps(chargeurs), 'game_versions': json.dumps([mc])})
        lv = json.loads(lire(f"https://api.modrinth.com/v2/project/{entree['projet']}/version?{q}"))
        if not lv:
            sys.exit(f"Aucune version de {entree['nom']} ({entree['projet']}) pour Minecraft {mc} ({', '.join(chargeurs)}).")
        v = next((v for v in lv if v['version_type'] == 'release'), lv[0])
        if v['id'] != entree.get('version'):
            print(f"  NOUVELLE VERSION : {entree['nom']} {v['version_number']}")
            entree['version'], entree['sha512'] = v['id'], None
    if not re.fullmatch(r'[A-Za-z0-9]{8}', entree.get('version') or ''):
        sys.exit(f"{entree['nom']} : « version » doit être l'identifiant Modrinth (8 caractères) dans source.json.")
    v = json.loads(lire(f"https://api.modrinth.com/v2/version/{entree['version']}"))
    if v['project_id'] != entree['projet'] or mc not in v['game_versions']:
        sys.exit(f"{entree['nom']} : cette version n'est pas pour ce mod ou pour Minecraft {mc}.")
    f = next((f for f in v['files'] if f.get('primary')), v['files'][0])
    if not re.fullmatch(r'[A-Za-z0-9][A-Za-z0-9 ._+()\[\]-]{0,120}\.(jar|zip)', f['filename']):
        sys.exit(f"{entree['nom']} : nom de fichier refusé ({f['filename']!r}).")
    d = telecharger(f['url'], ('cdn.modrinth.com',))
    s512 = hashlib.sha512(d).hexdigest()
    if s512 != f['hashes']['sha512']:
        sys.exit(f"Fichier abîmé pour {entree['nom']}.")
    if entree.get('sha512') is None and (MODS or f['url'] in PUBLIES):  # nouvelle version demandée, ou fichier que les joueurs ont déjà (MD5 vérifié)
        entree['sha512'] = s512
    if entree.get('sha512') != s512:
        sys.exit(f"{entree['nom']} : empreinte différente de source.json. Fichier refusé.")
    return v, f, d


mods, shaders, jars = [], [], []
for e in src['mods']:
    v, f, d = version_modrinth(e, e.get('chargeurs', ['fabric']))
    jars.append((e['nom'], d))
    ident = ''.join(c if c.isalnum() else '-' for c in v['version_number'])
    mods.append({'id': f"fr.elyndra.mods:{e['projet'].lower()}:{ident}@jar", 'name': f"{e['nom']} {v['version_number']}",
                 'type': 'FabricMod', 'artifact': {**empreinte(d), 'url': f['url']}})
    print(f"  {e['nom']} {v['version_number']}")
for e in src.get('shaders', []):
    v, f, d = version_modrinth(e, e.get('chargeurs', ['iris']))
    shaders.append(f['filename'])
    mods.append({'id': f"shaderpacks/{f['filename']}", 'name': f"{e['nom']} {v['version_number']}", 'type': 'File',
                 'artifact': {**empreinte(d), 'path': f"shaderpacks/{f['filename']}", 'url': f['url']}})
    print(f"  {e['nom']} {v['version_number']}")

# Le shader choisi au départ : celui de la liste (le nom du fichier change à chaque version)
iris = os.path.join(DIST, 'premiers', 'config', 'iris.properties')
if shaders and os.path.exists(iris):
    t = open(iris, encoding='utf-8').read().splitlines()
    t = [l for l in t if not l.startswith('shaderPack=')] + [f'shaderPack={shaders[0]}']
    os.makedirs(os.path.join(DIST, 'generes', 'premiers', 'config'), exist_ok=True)
    open(os.path.join(DIST, 'generes', 'premiers', 'config', 'iris.properties'), 'w', encoding='utf-8').write('\n'.join(t) + '\n')

if json.dumps(src) != SRC_AVANT:
    open(SOURCE, 'w', encoding='utf-8').write(json.dumps(src, indent=2, ensure_ascii=False) + '\n')

# --- Compatibilité : chaque mod dit, dans son fabric.mod.json, ce qu'il lui faut (depends) et ce qu'il
# refuse (breaks). Fabric fait la même vérification au lancement et refuse de démarrer si ça coince :
# on la fait ici, pour qu'une liste incompatible ne parte jamais chez les joueurs.
def _version(t):
    t = str(t).split('+')[0].strip()
    m = re.fullmatch(r'v?(\d+(?:\.\d+)*)(?:-(.*))?', t)  # « 0.10- » : la toute première pré-version de 0.10
    if not m:
        return None
    return [int(x) for x in m.group(1).split('.')], (m.group(2).split('.') if m.group(2) is not None else None)


def _comparer(a, b):
    (ca, pa), (cb, pb) = a, b
    n = max(len(ca), len(cb))
    ca, cb = ca + [0] * (n - len(ca)), cb + [0] * (n - len(cb))
    if ca != cb:
        return -1 if ca < cb else 1
    if pa is None or pb is None:
        return 0 if pa == pb else (1 if pa is None else -1)
    for x, y in zip(pa, pb):
        if x == y:
            continue
        if x.isdigit() and y.isdigit():
            return -1 if int(x) < int(y) else 1
        if x.isdigit() != y.isdigit():
            return -1 if x.isdigit() else 1
        return -1 if x < y else 1
    return (len(pa) > len(pb)) - (len(pa) < len(pb))


def _accepte(version, predicat):
    if isinstance(predicat, list):
        return any(_accepte(version, p) for p in predicat)
    v = _version(version)
    for p in str(predicat).split():
        if p == '*':
            continue
        op = re.match(r'(>=|<=|>|<|=|\^|~)?', p).group(1) or '='
        cible = p[len(op) if p.startswith(op) else 0:]
        if v is None:  # version hors norme : égalité stricte seulement
            if op != '=' or cible != str(version).split('+')[0]:
                return False
            continue
        if op == '=' and re.search(r'\.[xX*]$|^[xX*]$', cible):
            pre = [int(x) for x in cible.split('.') if x not in ('x', 'X', '*')]
            if v[0][:len(pre)] + [0] * (len(pre) - len(v[0][:len(pre)])) != pre:
                return False
            continue
        c = _version(cible)
        if c is None:
            return False
        r = _comparer(v, c)
        if op == '=' and r != 0 or op == '>=' and r < 0 or op == '<=' and r > 0 or op == '>' and r <= 0 or op == '<' and r >= 0:
            return False
        if op in '^~':
            if r < 0:
                return False
            haut = c[0][:1] if op == '^' else c[0][:2]
            if v[0][:len(haut)] != haut:
                return False
    return True


def _fiches(d, nom):
    z = zipfile.ZipFile(io.BytesIO(d))
    try:
        j = json.loads(z.read('fabric.mod.json').decode('utf-8'), strict=False)
    except Exception as x:
        sys.exit(f"Impossible de lire le fabric.mod.json de {nom} : {x}")
    yield j
    for imbrique in j.get('jars', []):  # mods inclus dans le mod (ex. les modules de Fabric API)
        try:
            yield from _fiches(z.read(imbrique['file']), nom)
        except KeyError:
            pass


def incompatibles(jars):
    presents, regles = {'fabricloader': src['fabric']}, []
    for nom, d in jars:
        for i, j in enumerate(_fiches(d, nom)):
            presents[j['id']] = j.get('version', '0')
            for autre in j.get('provides', []):
                presents.setdefault(autre, j.get('version', '0'))
            if i == 0:
                regles.append((nom, j))
    problemes = []
    for nom, j in regles:
        for dep, pred in j.get('depends', {}).items():
            if dep in ('minecraft', 'java'):  # déjà filtrés : on ne prend que des versions pour Minecraft {mc}
                continue
            if dep not in presents:
                problemes.append(f"{nom} a besoin de « {dep} », absent de la liste.")
            elif not _accepte(presents[dep], pred):
                problemes.append(f"{nom} demande {dep} {pred}, mais la liste a {presents[dep]}.")
        for dep, pred in j.get('breaks', {}).items():
            if dep in presents and _accepte(presents[dep], pred):
                problemes.append(f"{nom} refuse {dep} {pred}, et la liste a {presents[dep]}.")
    return problemes


# --- Nos propres mods (le mod Elyndra), construits par l'action « Mod » : distribution/mods/ pour tous,
# distribution/mods-equipe/ pour la version que l'équipe essaie avant tout le monde
def nos_jars(dossier):
    d = os.path.join(DIST, dossier)
    return [(f'distribution/{dossier}/{n}', open(os.path.join(d, n), 'rb').read())
            for n in (sorted(os.listdir(d)) if os.path.isdir(d) else []) if n.endswith('.jar')]


def nom_jar(chemin):
    return os.path.basename(chemin)[:-4]


def liste_equipe():
    """Nos mods pour l'équipe. Un essai qui ne va pas est laissé de côté : il ne doit jamais bloquer la liste de tous."""
    essais = nos_jars('mods-equipe')
    if not essais:
        return A_NOUS
    try:
        if len(essais) > 1:
            raise ValueError('un seul jar à la fois')
        chemin, d = essais[0]
        fiche = next(_fiches(d, nom_jar(chemin)))
        if fiche['id'] != 'elyndra' or nom_jar(chemin) != f"elyndra-{fiche['version']}" or not re.fullmatch(r'\d+\.\d+\.\d+', fiche['version']):
            raise ValueError('ce n\'est pas elyndra-X.Y.Z.jar')
        liste = [(c, o) for c, o in A_NOUS if nom_jar(c).split('-')[0] != 'elyndra'] + essais
        p = incompatibles(jars + [(nom_jar(c), o) for c, o in liste])
        if p:
            raise ValueError(' '.join(p))
        return liste
    except (Exception, SystemExit) as x:
        print(f"::warning::Mod à l'essai laissé de côté, l'équipe garde la version de tous : {x}")
        return A_NOUS


A_NOUS = nos_jars('mods')
problemes = incompatibles(jars + [(nom_jar(c), d) for c, d in A_NOUS])
if problemes:
    print('Mods incompatibles : Fabric refuserait de lancer le jeu.')
    for p in problemes:
        print('  - ' + p)
    print('Garder les versions d\'avant dans distribution/source.json pour les mods en cause.')
    sys.exit(1)
print(f'  compatibilité vérifiée ({len(jars) + len(A_NOUS)} mods)')
A_NOUS_EQUIPE = liste_equipe()

# Premier commit : le profil Fabric et les réglages générés, pour que leurs adresses existent
if GIT:
    git('add', 'distribution')
    if git('status', '--porcelain', 'distribution'):
        git('commit', '-q', '-m', 'Distribution : fichiers générés')
sha = git('rev-parse', 'HEAD') if GIT or os.environ.get('GITHUB_SHA') else 'main'

# --- Fabric : chargeur, bibliothèques, profil
bibs = []
for b in profil['libraries']:
    if b['name'].startswith('net.fabricmc:fabric-loader:'):
        continue
    url = b.get('url', 'https://maven.fabricmc.net/').rstrip('/') + '/' + maven(b['name'])
    d = telecharger(url, ('maven.fabricmc.net',))
    if b.get('sha256') and hashlib.sha256(d).hexdigest() != b['sha256'] or b.get('md5') and hashlib.md5(d).hexdigest() != b['md5']:
        sys.exit(f"Bibliothèque différente du profil Fabric : {b['name']}")
    a = empreinte(d)
    bibs.append({'id': b['name'], 'name': b['name'], 'type': 'Library', 'artifact': {**a, 'url': url}})
url_chargeur = f"https://maven.fabricmc.net/{maven('net.fabricmc:fabric-loader:' + src['fabric'])}"
fabric = {'id': f"net.fabricmc:fabric-loader:{src['fabric']}", 'name': f"Fabric {src['fabric']}", 'type': 'Fabric',
          'artifact': {**empreinte(telecharger(url_chargeur, ('maven.fabricmc.net',))), 'url': url_chargeur},
          'subModules': [{'id': profil['id'], 'name': 'Fabric (version.json)', 'type': 'VersionManifest',
                          'artifact': {**empreinte(octets_profil), 'url': brut(sha, chemin_profil)}}] + bibs}

# --- Les fichiers du dépôt
def fichiers(dossier, verifier):
    sortie = []
    base = os.path.join(DIST, dossier)
    for r, _, noms in sorted(os.walk(base)):
        for n in sorted(noms):
            p = os.path.join(r, n)
            rel = os.path.relpath(p, base).replace(os.sep, '/')
            reel = os.path.join(DIST, 'generes', dossier, rel)
            if os.path.exists(reel):  # version générée (ex. iris.properties avec le bon shader)
                p = reel
            d = open(p, 'rb').read()
            # sans MD5 ni SHA256 : posé une fois, jamais écrasé. « depart » : contrôlé quand il est téléchargé (1.0.7)
            a = empreinte(d) if verifier else {'size': len(d), 'depart': hashlib.sha256(d).hexdigest()}
            sortie.append({'id': rel, 'name': rel, 'type': 'File',
                           'artifact': {**a, 'path': rel, 'url': brut(sha, os.path.relpath(p, RACINE).replace(os.sep, '/'))}})
    return sortie

def modules_a_nous(liste):
    return [{'id': f"fr.elyndra:{nom_jar(c).split('-')[0]}:{hashlib.md5(d).hexdigest()[:10]}@jar", 'name': nom_jar(c), 'type': 'FabricMod',
             'artifact': {**empreinte(d), 'url': brut(sha, c)}} for c, d in liste]


reglages = fichiers('fichiers', True) + fichiers('premiers', False)


def ecrire(nom, liste):
    modules = [fabric] + mods + modules_a_nous(liste) + reglages
    distro = {
        'version': '1.0.0',
        'rss': '',
        'servers': [{
            'id': s['id'], 'name': s['nom'], 'description': s['description'], 'icon': s['icone'],
            'version': s['version'], 'address': s['adresse'], 'minecraftVersion': mc,
            'mainServer': True, 'autoconnect': True, 'javaOptions': src['java'], 'modules': modules,
        }],
    }
    open(os.path.join(DIST, nom), 'w', encoding='utf-8').write(json.dumps(distro, indent=2, ensure_ascii=False) + '\n')
    print(f"{nom} : {len(modules)} modules ({', '.join(nom_jar(c) for c, _ in liste)}), fichiers du commit {sha[:8]}")


ecrire('distribution.json', A_NOUS)
ecrire('distribution-equipe.json', A_NOUS_EQUIPE)

if GIT:
    listes = ('distribution/distribution.json', 'distribution/distribution-equipe.json')
    git('add', *listes)
    if git('status', '--porcelain', *listes):
        git('commit', '-q', '-m', 'Distribution : liste des fichiers mise à jour')
