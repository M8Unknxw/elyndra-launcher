#!/usr/bin/env python3
"""Fabrique distribution/distribution.json, la liste des fichiers que le launcher installe.

Lancé par l'action GitHub « Distribution » (.github/workflows/distribution.yml) quand
distribution/ change, ou à la main depuis l'onglet Actions pour reprendre les dernières
versions des mods.

  python3 outils/distribution.py           écrit les fichiers, sans rien envoyer
  python3 outils/distribution.py --git     fait aussi les deux commits (l'action pousse ensuite)

Ce qui est téléchargé :
  - Fabric (chargeur et bibliothèques) depuis maven.fabricmc.net ;
  - les mods et shaders depuis Modrinth (jamais hébergés par nous) ;
  - distribution/fichiers/ : réglages imposés, remis à l'identique à chaque lancement ;
  - distribution/premiers/ : réglages de départ, posés une seule fois (le joueur peut les changer).

Les fichiers du dépôt sont servis par une adresse liée au commit : une mise à jour en
cours d'envoi ne peut jamais mélanger deux versions.
"""
import hashlib
import json
import os
import subprocess
import sys
import urllib.parse
import urllib.request

RACINE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
DIST = os.path.join(RACINE, 'distribution')
DEPOT = os.environ.get('GITHUB_REPOSITORY', 'UnknowMyNqme/elyndra-launcher')
AGENT = 'UnknowMyNqme/elyndra-launcher (launcher du serveur Elyndra)'
GIT = '--git' in sys.argv


def lire(url):
    r = urllib.request.Request(url, headers={'User-Agent': AGENT})
    with urllib.request.urlopen(r, timeout=60) as f:
        return f.read()


def empreinte(donnees):
    return {'size': len(donnees), 'MD5': hashlib.md5(donnees).hexdigest()}


def git(*a):
    return subprocess.run(['git', *a], cwd=RACINE, check=True, capture_output=True, text=True).stdout.strip()


def brut(sha, chemin):
    return f'https://raw.githubusercontent.com/{DEPOT}/{sha}/' + urllib.parse.quote(chemin)


def maven(nom):
    g, a, v = nom.split(':')[:3]
    return f"{g.replace('.', '/')}/{a}/{v}/{a}-{v}.jar"


src = json.load(open(os.path.join(DIST, 'source.json'), encoding='utf-8'))
s = src['serveur']
mc = s['minecraft']

# --- Fabric : le profil donné par Fabric, gardé dans le dépôt (il ne doit plus bouger)
profil = json.loads(lire(f"https://meta.fabricmc.net/v2/versions/loader/{mc}/{src['fabric']}/profile/json"))
os.makedirs(os.path.join(DIST, 'generes'), exist_ok=True)
chemin_profil = f"distribution/generes/{profil['id']}.json"
octets_profil = json.dumps(profil, indent=2).encode()
open(os.path.join(RACINE, chemin_profil), 'wb').write(octets_profil)

# --- Mods et shaders depuis Modrinth
def version_modrinth(entree, chargeurs):
    q = urllib.parse.urlencode({'loaders': json.dumps(chargeurs), 'game_versions': json.dumps([mc])})
    lv = json.loads(lire(f"https://api.modrinth.com/v2/project/{entree['projet']}/version?{q}"))
    if entree.get('version'):
        lv = [v for v in lv if entree['version'] in (v['id'], v['version_number'])]
    if not lv:
        sys.exit(f"Aucune version de {entree['nom']} ({entree['projet']}) pour Minecraft {mc} ({', '.join(chargeurs)}).")
    v = next((v for v in lv if v['version_type'] == 'release'), lv[0])
    f = next((f for f in v['files'] if f.get('primary')), v['files'][0])
    d = lire(f['url'])
    if hashlib.sha512(d).hexdigest() != f['hashes']['sha512']:
        sys.exit(f"Fichier abîmé pour {entree['nom']}.")
    return v, f, d


mods, shaders = [], []
for e in src['mods']:
    v, f, d = version_modrinth(e, e.get('chargeurs', ['fabric']))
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
    a = {'size': b['size'], 'MD5': b['md5']} if b.get('md5') and b.get('size') else empreinte(lire(url))
    bibs.append({'id': b['name'], 'name': b['name'], 'type': 'Library', 'artifact': {**a, 'url': url}})
url_chargeur = f"https://maven.fabricmc.net/{maven('net.fabricmc:fabric-loader:' + src['fabric'])}"
fabric = {'id': f"net.fabricmc:fabric-loader:{src['fabric']}", 'name': f"Fabric {src['fabric']}", 'type': 'Fabric',
          'artifact': {**empreinte(lire(url_chargeur)), 'url': url_chargeur},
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
            a = empreinte(d) if verifier else {'size': len(d)}  # sans MD5 : posé une fois, jamais écrasé
            sortie.append({'id': rel, 'name': rel, 'type': 'File',
                           'artifact': {**a, 'path': rel, 'url': brut(sha, os.path.relpath(p, RACINE).replace(os.sep, '/'))}})
    return sortie

# --- Nos propres mods (le mod Elyndra), construits par l'action « Mod » et rangés dans distribution/mods/
nos_mods = []
for nom in sorted(os.listdir(os.path.join(DIST, 'mods'))) if os.path.isdir(os.path.join(DIST, 'mods')) else []:
    if not nom.endswith('.jar'):
        continue
    chemin = f'distribution/mods/{nom}'
    d = open(os.path.join(RACINE, chemin), 'rb').read()
    base = nom[:-4]
    nos_mods.append({'id': f"fr.elyndra:{base.split('-')[0]}:{hashlib.md5(d).hexdigest()[:10]}@jar", 'name': base, 'type': 'FabricMod',
                     'artifact': {**empreinte(d), 'url': brut(sha, chemin)}})
    print(f'  {base} (Elyndra)')

modules = [fabric] + mods + nos_mods + fichiers('fichiers', True) + fichiers('premiers', False)

distro = {
    'version': '1.0.0',
    'rss': '',
    'servers': [{
        'id': s['id'], 'name': s['nom'], 'description': s['description'], 'icon': s['icone'],
        'version': s['version'], 'address': s['adresse'], 'minecraftVersion': mc,
        'mainServer': True, 'autoconnect': True, 'javaOptions': src['java'], 'modules': modules,
    }],
}
sortie = os.path.join(DIST, 'distribution.json')
open(sortie, 'w', encoding='utf-8').write(json.dumps(distro, indent=2, ensure_ascii=False) + '\n')
print(f"distribution.json : {len(modules)} modules, fichiers du commit {sha[:8]}")

if GIT:
    git('add', 'distribution/distribution.json')
    if git('status', '--porcelain', 'distribution/distribution.json'):
        git('commit', '-q', '-m', 'Distribution : liste des fichiers mise à jour')
