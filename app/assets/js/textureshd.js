/**
 * Textures HD (Faithful) : le choix du joueur et ce que le mod Elyndra a décidé au dernier lancement
 * (Paramètres > Jeu > Textures HD, et le rapport de diagnostic).
 *
 * Faithful est posé dans resourcepacks/ par la distribution, sans être activé. Le mod Elyndra l'allume ou non au
 * démarrage du jeu, d'après deux fichiers du dossier de jeu (instances/<serveur>, le même avec le launcher Minecraft officiel) :
 *   - config/elyndra-textures.properties : « mode=auto » (défaut : selon le PC), « mode=oui » ou « mode=non ».
 *     Écrit ici. Le mod le réécrit en oui/non si le joueur change lui-même le pack dans les options du jeu :
 *     on le relit donc à chaque ouverture des Paramètres.
 *   - config/elyndra-textures-detection.properties : écrit par le mod à chaque lancement (carte graphique, décision,
 *     raison). Lu ici, jamais écrit.
 */
const fs = require('fs-extra')
const path = require('path')

const MODES = ['auto', 'oui', 'non']
const NOMS = { auto: 'Automatique', oui: 'Toujours', non: 'Jamais' }
// Dans l'ordre du rapport ; les clés inconnues suivent.
const CLES = ['mode', 'decision', 'raison', 'carte', 'fabricant', 'integree', 'vram_mo', 'ram_java_mo', 'date']
const MAX_OCTETS = 64 * 1024

exports.MODES = MODES
exports.NOMS = NOMS

exports.fichiers = function(dossierJeu) {
    return {
        reglage: path.join(dossierJeu, 'config', 'elyndra-textures.properties'),
        detection: path.join(dossierJeu, 'config', 'elyndra-textures-detection.properties')
    }
}

// ---- Le format .properties de Java (ce qu'écrit Properties.store : « \: », « \u00e9 », etc.)

const desechapper = t => t.replace(/\\(u[0-9a-fA-F]{4}|[\s\S])/g, (_m, c) =>
    c.length === 5 ? String.fromCharCode(parseInt(c.slice(1), 16)) : ({ t: '\t', n: '\n', r: '\r', f: '\f' })[c] ?? c)

// Un nombre impair de « \ » en fin de ligne : la ligne continue sur la suivante.
const continuee = l => (l.match(/\\+$/) || [''])[0].length % 2 === 1

/** Les clés et valeurs d'un texte .properties (« clé=valeur », « clé: valeur », « clé valeur »). */
exports.analyser = function(texte) {
    const res = {}
    const lignes = String(texte).replace(/^\uFEFF/, '').split(/\r\n|\r|\n/)
    for(let i = 0; i < lignes.length; i++) {
        let l = lignes[i].replace(/^[ \t\f]+/, '')
        if(!l || l[0] === '#' || l[0] === '!') continue
        while(continuee(l)) {
            l = l.slice(0, -1)
            if(++i >= lignes.length) break
            l += lignes[i].replace(/^[ \t\f]+/, '')
        }
        let j = 0
        for(; j < l.length; j++) {
            const c = l[j]
            if(c === '\\') { j++; continue }
            if(c === '=' || c === ':' || c === ' ' || c === '\t' || c === '\f') break
        }
        let valeur = l.slice(j).replace(/^[ \t\f]*/, '')
        if(valeur[0] === '=' || valeur[0] === ':') valeur = valeur.slice(1).replace(/^[ \t\f]*/, '')
        res[desechapper(l.slice(0, j))] = desechapper(valeur)
    }
    return res
}

// En UTF-8 si le fichier l'est, sinon en ISO-8859-1 (celui de Properties.store sur un flux d'octets).
function lireTexte(f) {
    let b
    try { b = fs.readFileSync(f) } catch(_e) { return null }
    if(b.length > MAX_OCTETS) b = b.subarray(0, MAX_OCTETS)
    try { return new TextDecoder('utf-8', { fatal: true }).decode(b) } catch(_e) { return b.toString('latin1') }
}

// Une valeur affichable : sans caractères de contrôle, sur une ligne, pas trop longue.
const propre = (t, max = 120) => {
    const s = String(t == null ? '' : t).replace(/[\u0000-\u001f\u007f-\u009f\u2028\u2029]+/g, ' ').replace(/\s+/g, ' ').trim()
    return s.length > max ? s.slice(0, max - 1) + '…' : s
}

// ---- Le choix du joueur

/** « auto », « oui » ou « non » ; « auto » si le fichier manque ou ne dit rien de clair. */
exports.lireMode = function(dossierJeu) {
    const t = lireTexte(exports.fichiers(dossierJeu).reglage)
    if(t == null) return 'auto'
    const m = String(exports.analyser(t).mode || '').trim().toLowerCase()
    return MODES.includes(m) ? m : 'auto'
}

/** Le texte du fichier de réglage avec ce mode ; les autres lignes (commentaires, autres clés) sont gardées. */
exports.poserMode = function(texte, mode) {
    if(!MODES.includes(mode)) throw new Error('Mode inconnu : ' + mode)
    if(texte == null || texte.trim() === '') {
        return '# Textures HD (Faithful) : auto = selon le PC (recommandé), oui = toujours, non = jamais.\n'
            + '# Réglé dans le launcher Elyndra (Paramètres > Jeu) ; lu par le mod Elyndra à chaque lancement du jeu.\n'
            + `mode=${mode}\n`
    }
    const saut = texte.includes('\r\n') ? '\r\n' : '\n'
    let pose = false
    const lignes = []
    for(const l of texte.replace(/(\r?\n)+$/, '').split(/\r?\n/)) {
        const t = l.replace(/^[ \t\f]+/, '')
        const cle = t && t[0] !== '#' && t[0] !== '!' ? Object.keys(exports.analyser(t))[0] : null
        if(cle !== 'mode') { lignes.push(l); continue }
        if(!pose) { lignes.push(`mode=${mode}`); pose = true }
    }
    if(!pose) lignes.push(`mode=${mode}`)
    return lignes.join(saut) + saut
}

/** Enregistre le choix (un fichier à côté, puis mis à la place : jamais de fichier à moitié écrit). */
exports.ecrireMode = function(dossierJeu, mode) {
    const f = exports.fichiers(dossierJeu).reglage
    const avant = lireTexte(f)
    const texte = exports.poserMode(avant, mode)
    if(avant === texte) return false
    fs.ensureDirSync(path.dirname(f))
    fs.writeFileSync(f + '.elyndra-tmp', texte, 'utf8')
    fs.moveSync(f + '.elyndra-tmp', f, { overwrite: true })
    return true
}

// ---- Ce que le mod a vu et décidé au dernier lancement

/** null si le jeu n'a pas encore été lancé avec le mod ; sinon les clés du fichier (texte brut) et la date. */
exports.lireDetection = function(dossierJeu) {
    const f = exports.fichiers(dossierJeu).detection
    const t = lireTexte(f)
    if(t == null) return null
    const d = exports.analyser(t)
    let date = d.date ? new Date(d.date) : null
    if(!date || isNaN(date)) { try { date = fs.statSync(f).mtime } catch(_e) { date = null } }
    return { ...d, quand: date }
}

// 8188 Mo (ce que rendent souvent les pilotes) : « 8 Go » ; 1536 Mo : « 1,5 Go ».
const taille = mo => {
    if(mo < 1024) return `${mo} Mo`
    const go = mo / 1024
    return (Math.abs(go - Math.round(go)) < 0.1 ? String(Math.round(go)) : go.toFixed(1).replace('.', ',')) + ' Go'
}

/** « Dernier lancement : Intel UHD Graphics, carte intégrée → textures HD désactivées » */
exports.phrase = function(d) {
    const carte = propre(d.carte, 80) || 'carte graphique inconnue'
    const integree = String(d.integree || '').trim().toLowerCase()
    const vram = Number(String(d.vram_mo || '').trim())
    let genre = integree === 'true' ? ', carte intégrée' : integree === 'false' ? ', carte dédiée' : ''
    if(integree === 'false' && vram > 0) genre += ` (${taille(Math.round(vram))})`
    const decision = String(d.decision || '').trim().toLowerCase()
    const fin = decision === 'active' ? 'textures HD activées' : decision === 'desactive' ? 'textures HD désactivées' : 'décision inconnue'
    return `Dernier lancement : ${carte}${genre} → ${fin}`
}

/**
 * Ce qu'affiche la carte des Paramètres.
 * @param {string} mode le choix actuel
 * @param {object|null} d la dernière détection (lireDetection)
 * @param {boolean|null} prevu le pack est-il dans la liste des fichiers du jeu ? (null : on ne sait pas)
 * @returns {{texte: string, detail: string}}
 */
exports.etat = function(mode, d, prevu) {
    if(d) {
        const avant = String(d.mode || '').trim().toLowerCase()
        const change = MODES.includes(avant) && avant !== mode ? 'Ton nouveau choix comptera au prochain lancement.' : ''
        return { texte: exports.phrase(d), detail: [propre(d.raison, 200), change].filter(Boolean).join(' ') }
    }
    if(prevu === false) return { texte: 'Les textures HD arrivent avec une prochaine mise à jour du jeu. Ton choix est gardé.', detail: '' }
    if(mode === 'oui') return { texte: 'Textures HD activées au prochain lancement.', detail: '' }
    if(mode === 'non') return { texte: 'Textures HD désactivées au prochain lancement.', detail: '' }
    return { texte: 'Le jeu choisira au prochain lancement, selon ta carte graphique.', detail: '' }
}

/**
 * Pour le rapport de diagnostic : une phrase et le contenu du fichier de détection, lisible et de taille bornée
 * (le site garde 12 000 caractères par rapport).
 * @returns {{detail: string, lignes: string[]}}
 */
exports.rapport = function(mode, d) {
    const lignes = [`Choix dans le launcher : ${NOMS[mode] || mode} (mode=${mode})`]
    if(!d) return { detail: 'Pas encore de détection : le jeu choisira au prochain lancement', lignes }
    const cles = [...CLES.filter(k => k in d), ...Object.keys(d).filter(k => k !== 'quand' && !CLES.includes(k))].slice(0, 20)
    let n = lignes[0].length
    for(const k of cles) {
        const l = `${propre(k, 40)}=${propre(d[k], 150)}`
        if(n + l.length > 1500) { lignes.push('(suite coupée)'); break }
        lignes.push(l); n += l.length
    }
    return { detail: exports.phrase(d), lignes }
}
