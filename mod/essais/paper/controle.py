"""Contrôle la réponse du mod à l'analyse (mod.yml). Usage : controle.py <lignes ANALYSE> <version du mod>"""
import json, re, sys
t = open(sys.argv[1], encoding='utf-8').read()
assert 'fausse question=rien' in t, 'le mod répond à une question mal écrite'
o = json.loads(re.search(r'page\(s\) (\{.*\})', t)[1])
assert set(o) == {'n', 'v', 'p', 'd', 's', 'r', 'c', 'm'}, 'champs inattendus : %s' % sorted(o)
assert o['n'] == '0123456789abcdef' and o['v'] == sys.argv[2]
assert dict(zip(o['p'], o['d'])) == {'Pierre invisible.zip': 'essai', 'FULL HD.zip': "X-ray pack d'essai"}, (o['p'], o['d'])
assert o['r'] == ['stone', 'deepslate', 'dirt'], o['r']                # image vide, cube creux, bloc sans face ; tuf et netherrack intacts
assert sorted(o['c']) == ['FULL HD.zip', 'Pierre invisible.zip'], o['c']
m = {x[0]: x for x in o['m']}
f = [x for i, x in m.items() if i.startswith('fabric-')]                # en essai, Fabric API est chargée morceau par morceau
assert 'elyndra' in m and f and all(re.fullmatch('[0-9a-f]{24}', x[3]) for x in f), m
assert not {'java', 'minecraft'} & set(m) and not {'fabricloader', 'mixinextras'} & set(m), 'les composants du jeu ne sont pas des mods'
assert all(len(x) == 7 and not re.search(r'[/\\]', x[6]) for x in o['m']), 'un nom de fichier contient un dossier'
assert m['elyndra'][4] and m['elyndra'][5], m['elyndra']                # description et auteurs
print('Analyse : tout est bon,', len(m), 'mod(s)')
