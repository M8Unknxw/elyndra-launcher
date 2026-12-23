/**
 * Suivre le jeu une fois lancé, par ce launcher ou par le launcher Minecraft officiel.
 *
 * Le launcher officiel ne nous dit rien : on lit donc le journal du jeu (logs/latest.log), que Minecraft recommence à
 * chaque démarrage. Trois moments : le jeu démarre, sa fenêtre est ouverte, le jeu est fermé.
 */
const fs = require('fs')
const path = require('path')
const { execFile } = require('child_process')

const DEPART = 3000, TOUR = 5000, ATTENTE = 30 * 60 * 1000

function lire(f, debut, taille) {
    let d
    try {
        d = fs.openSync(f, 'r')
        const total = fs.fstatSync(d).size
        const b = Buffer.alloc(Math.min(taille, total))
        const n = fs.readSync(d, b, 0, b.length, debut ? 0 : total - b.length)
        return b.toString('utf8', 0, n)
    } catch(_e) { return '' } finally { if(d !== undefined) try { fs.closeSync(d) } catch(_e) { /* rien */ } }
}

// Le jeu tourne-t-il encore ? (s'il a planté, il n'a pas écrit sa fin dans le journal). Dans le doute : oui.
function vivant() {
    return new Promise(fin => {
        if(process.platform === 'win32') execFile('tasklist', ['/FO', 'CSV', '/NH'], { windowsHide: true, timeout: 8000, maxBuffer: 4 << 20 }, (err, out) => fin(!!err || /"javaw?\.exe"/i.test(out)))
        else execFile('pgrep', ['-f', 'elyndra-mods.list|fabric.addMods'], { timeout: 8000 }, err => fin(!err || err.code !== 1))
    })
}

let arreter = () => {}

/**
 * À appeler juste avant d'ouvrir le jeu (ou le launcher officiel).
 * @param {string} dossier Le dossier du jeu
 * @param {{demarre: Function, ouvert: Function, ferme: Function}} dire
 * @returns {Function} pour arrêter le suivi
 */
exports.suivre = function(dossier, dire) {
    arreter()
    const f = path.join(dossier, 'logs', 'latest.log')
    const avant = lire(f, true, 300), debut = Date.now()
    let etape = 'attente', minuteur = null, tours = 0, fini = false
    const stop = () => { fini = true; clearTimeout(minuteur) }
    arreter = stop
    async function tour() {
        if(fini) return
        if(etape === 'attente') {
            const tete = lire(f, true, 300)
            if(tete.length > 20 && tete !== avant) { etape = 'demarrage'; dire.demarre() }
            else if(Date.now() - debut > ATTENTE) return stop()
        }
        if(etape === 'demarrage' && /Reloading ResourceManager/.test(lire(f, true, 1 << 20))) { etape = 'ouvert'; dire.ouvert(); if(fini) return }
        if(etape !== 'attente') {
            const clos = /\]:? (\([^)]*\) )?Stopping!\s*$/m.test(lire(f, false, 4096)) || (++tours % 6 === 0 && !await vivant())
            if(fini) return
            if(clos) { stop(); dire.ferme(); return }
        }
        minuteur = setTimeout(tour, etape === 'ouvert' ? TOUR : DEPART)
    }
    minuteur = setTimeout(tour, 1000)
    return stop
}
