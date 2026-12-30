"""Rejoue les scènes du dragon hors du jeu, avec le vrai Dragon.java (les autres classes sont remplacées par bouchons/), et cherche les images où une aile traverse la tête.
   python3 contacts.py [pas en secondes]      (pip install numpy python-fcl ; Java 21 ou plus ; jspecify.jar dans JSPECIFY)"""
import glob, gzip, os, shutil, struct, subprocess, sys, tempfile
import fcl, numpy as np
ICI = os.path.dirname(os.path.abspath(__file__)); MOD = ICI + '/../../src/client/'
b, o, F = gzip.open(MOD + 'resources/assets/elyndra/dragon/modele.bin').read(), 0, {}
def lit(q):
    global o
    v = struct.unpack_from('>' + q, b, o)[0]; o += struct.calcsize('>' + q); return v
for _ in range(lit('h')):
    n = lit('B'); nom = b[o:o + n].decode(); o += n; v, t = lit('i'), lit('i')
    a = np.frombuffer(b, dtype=[('p', '>i2', 3), ('r', 'u1', 9)], count=v, offset=o); o += v * 15
    F[nom] = a['p'] / 1000.0, np.frombuffer(b, dtype='>i4', count=t, offset=o).reshape(-1, 3).astype(int); o += 4 * t
T = tempfile.mkdtemp(); J, JS = os.environ.get('JAVA_HOME', '/usr/lib/jvm/java-25-openjdk-amd64') + '/bin/', os.environ['JSPECIFY']
subprocess.run([J + 'javac', '-nowarn', '-cp', JS, '-d', T, MOD + 'java/fr/elyndra/client/Dragon.java', *glob.glob(ICI + '/bouchons/*.java')], check=True, stderr=subprocess.DEVNULL)
def images(scene, pas, dec):
    L = []
    for l in subprocess.run([J + 'java', '-cp', T + ':' + JS, 'fr.elyndra.client.Banc', scene, str(pas), str(dec)], capture_output=True, text=True, check=True).stdout.splitlines():
        q = l.split()
        if q[0] == 'T': L.append((list(map(float, q[1:])), []))
        else: L[-1][1].append((q[0], np.array(list(map(float, q[1:]))).reshape(3, 4)))
    return L
def objet(n, m):
    v, t = F[n]; m3 = fcl.BVHModel(); m3.beginModel(len(v), len(t)); m3.addSubModel(v @ m[:, :3].T + m[:, 3], t); m3.endModel(); return fcl.CollisionObject(m3)
if __name__ == '__main__':
    pas, mal = float(sys.argv[1]) if len(sys.argv) > 1 else .06, 0
    for scene in ('brise', 'envol', 'fete50', 'fete250'):
        n, ou = 0, {}
        for h, M in images(scene, pas, 0):
            n += 1
            A = [(q, objet(q, m)) for q, m in M if q.startswith('aile')]; B = [(q, objet(q, m)) for q, m in M if q in ('corne', 'oreille', 'tete', 'crane2', 'couronne')]
            for q, x in A:
                for r, y in B:
                    if fcl.collide(x, y, fcl.CollisionRequest(), fcl.CollisionResult()): ou.setdefault((r, q), []).append(h[0])
        mal += len(ou); print(scene, n, 'images', {k: (len(v), v[:8]) for k, v in ou.items()} or 'aucun contact', flush=True)
    shutil.rmtree(T); sys.exit(mal > 0)
