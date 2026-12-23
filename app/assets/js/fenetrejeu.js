/**
 * La taille de la fenêtre du jeu et le plein écran (Paramètres > Jeu > Résolution).
 *
 * On les écrit dans le fichier options.txt du jeu juste avant de le lancer. C'est le seul endroit que Minecraft lit
 * toujours, qu'il soit ouvert par ce launcher ou par le launcher Minecraft officiel (qui, lui, ne connaît pas nos réglages).
 */
const fs = require('fs-extra')
const path = require('path')

const nombre = (v, min, max) => { const n = Number.parseInt(v); return Number.isInteger(n) && n >= min && n <= max ? n : 0 }

/** Largeur et hauteur utilisables, ou 0 et 0 : Minecraft choisit. */
exports.taille = function(largeur, hauteur) {
    const l = nombre(largeur, 320, 15360), h = nombre(hauteur, 240, 8640)
    return l && h ? { largeur: l, hauteur: h } : { largeur: 0, hauteur: 0 }
}

/** Le texte d'options.txt avec nos trois réglages ; tout le reste est gardé tel quel. */
exports.poser = function(texte, largeur, hauteur, plein) {
    const t = exports.taille(largeur, hauteur)
    const voulu = { overrideWidth: t.largeur, overrideHeight: t.hauteur, fullscreen: !!plein }
    const saut = texte.includes('\r\n') ? '\r\n' : '\n'
    const lignes = texte === '' ? [] : texte.replace(/(\r?\n)+$/, '').split(/\r?\n/)
    for(const [cle, valeur] of Object.entries(voulu)) {
        const i = lignes.findIndex(l => l.startsWith(cle + ':'))
        if(i >= 0) lignes[i] = `${cle}:${valeur}`; else lignes.push(`${cle}:${valeur}`)
    }
    return lignes.join(saut) + saut
}

/** Écrit les réglages dans le dossier du jeu (fichier à côté, puis mis à la place : jamais de fichier à moitié écrit). */
exports.appliquer = function(dossier, largeur, hauteur, plein) {
    const f = path.join(dossier, 'options.txt'), tmp = f + '.elyndra-tmp'
    const avant = fs.existsSync(f) ? fs.readFileSync(f, 'utf8') : ''
    const apres = exports.poser(avant, largeur, hauteur, plein)
    if(apres === avant) return
    fs.ensureDirSync(dossier)
    fs.writeFileSync(tmp, apres, 'utf8')
    fs.moveSync(tmp, f, { overwrite: true })
}
