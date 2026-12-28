"""Contrôle la réponse du mod à l'analyse (mod.yml). Usage : controle.py <lignes ANALYSE> <version du mod>"""
import json, re, sys
t = open(sys.argv[1], encoding='utf-8').read()
assert 'fausse question=rien' in t, 'le mod répond à une question mal écrite'
o = json.loads(re.search(r'page\(s\) (\{.*\})', t)[1])
assert set(o) == {'n', 'v', 'p', 's', 'r', 'm'}, 'champs inattendus : %s' % sorted(o)
assert o['n'] == '0123456789abcdef' and o['v'] == sys.argv[2]
assert o['p'] == ['Pierre invisible.zip'] and o['r'] == ['stone', 'dirt'], (o['p'], o['r'])
m = {x[0]: x for x in o['m']}
f = [x for i, x in m.items() if i.startswith('fabric-')]                # en essai, Fabric API est chargée morceau par morceau
assert 'elyndra' in m and f and all(re.fullmatch('[0-9a-f]{24}', x[3]) for x in f), m
assert not {'java', 'minecraft'} & set(m) and not {'fabricloader', 'mixinextras'} & set(m), 'les composants du jeu ne sont pas des mods'
print('Analyse : tout est bon,', len(m), 'mod(s)')
