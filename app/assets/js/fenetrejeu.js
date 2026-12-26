/**
 * La fenêtre du jeu : son écran, sa taille, le plein écran (Paramètres > Jeu > Fenêtre du jeu).
 *
 * La taille et le plein écran vont dans options.txt juste avant de lancer le jeu : c'est là que Minecraft les lit toujours.
 * L'écran va dans config/elyndra-fenetre.txt, lu par le mod Elyndra : tout seul, Minecraft prend toujours l'écran principal.
 */
const fs = require('fs-extra')
const path = require('path')

// ---- Les écrans

// Les largeurs et hauteurs des écrans du commerce.
const COTES = [600, 720, 768, 800, 864, 900, 1024, 1050, 1080, 1152, 1200, 1280, 1360, 1366, 1440, 1504, 1536, 1600, 1664, 1680, 1800, 1824, 1864, 1920, 2000, 2048, 2160,
    2256, 2304, 2400, 2496, 2560, 2736, 2880, 3000, 3072, 3200, 3240, 3440, 3840, 4096, 4320, 5120, 5760, 6016, 7680]
// Combien de fois un nombre se divise par 2 : les autres vraies tailles sont au moins « rondes ».
const rondeur = n => { let k = 0; while(n > 0 && n % 2 === 0) { n /= 2; k++ } return k }

/** La vraie taille en pixels, d'après celle qu'Electron arrondit quand Windows agrandit l'affichage (1707 à 150 % : 2560, pas 2561). */
exports.vraiePixels = function(points, echelle) {
    if(!(echelle > 1)) return Math.round(points * (echelle || 1))
    const cote = COTES.filter(c => c > (points - 1) * echelle && c <= (points + .5) * echelle).sort((a, b) => Math.abs(a - points * echelle) - Math.abs(b - points * echelle))[0]
    if(cote) return cote
    let mieux = Math.round(points * echelle), note = -1
    for(let p = Math.floor((points - 1) * echelle) + 1; p <= points * echelle + .5; p++) if(rondeur(p) >= note) { mieux = p; note = rondeur(p) }
    return mieux
}

/** Les écrans branchés, le principal en premier. « screen » vient d'Electron. */
exports.ecrans = function(screen) {
    const principal = screen.getPrimaryDisplay().id
    return screen.getAllDisplays().map(d => {
        const k = d.scaleFactor || 1, largeur = exports.vraiePixels(d.bounds.width, k), hauteur = exports.vraiePixels(d.bounds.height, k)
        let coin = { x: d.bounds.x * k, y: d.bounds.y * k }
        try { coin = screen.dipToScreenPoint({ x: d.bounds.x, y: d.bounds.y }) } catch(_e) { if(d.nativeOrigin) coin = d.nativeOrigin }
        return {
            id: String(d.id), nom: String(d.label || '').trim(), principal: d.id === principal, echelle: k, largeur, hauteur,
            utileL: Math.min(largeur, Math.round(d.workArea.width * k)), utileH: Math.min(hauteur, Math.round(d.workArea.height * k)),
            centreX: Math.round(coin.x + largeur / 2), centreY: Math.round(coin.y + hauteur / 2)
        }
    }).sort((a, b) => b.principal - a.principal || a.centreX - b.centreX)
}

/** L'écran voulu s'il est branché (même numéro, sinon même nom et même taille), sinon le principal. */
exports.choisir = function(liste, choix) {
    if(choix && choix.id) {
        const e = liste.find(x => x.id === choix.id) || liste.find(x => x.nom && x.nom === choix.nom && x.largeur === choix.largeur && x.hauteur === choix.hauteur)
        if(e) return e
    }
    return liste[0]
}

// ---- Les tailles proposées : les plus connues qui ont la forme de l'écran, sinon des parts de l'écran

const CONNUES = [
    [854, 480], [1024, 576], [1280, 720], [1600, 900], [1920, 1080], [2560, 1440], [3200, 1800], [3840, 2160],      // 16:9
    [960, 600], [1280, 800], [1440, 900], [1680, 1050], [1920, 1200], [2240, 1400], [2560, 1600], [2880, 1800],     // 16:10
    [1080, 720], [1350, 900], [1620, 1080], [1920, 1280], [2160, 1440], [2400, 1600],                               // 3:2
    [800, 600], [1024, 768], [1152, 864], [1280, 960], [1400, 1050],                                                // 4:3
    [1720, 720], [2560, 1080], [3440, 1440], [2560, 720], [3840, 1080]                                              // très larges
]
const BARRE = 32       // la barre de titre de la fenêtre, avant agrandissement de Windows

/** Les tailles de fenêtre qui vont à cet écran, de la plus petite à la plus grande (sans celle de l'écran entier). */
exports.tailles = function(e) {
    const debout = e.hauteur > e.largeur, forme = debout ? 16 / 9 : e.largeur / e.hauteur
    const tient = (l, h) => l <= e.utileL && h + BARRE * e.echelle <= e.utileH && l >= 640 && h >= 360
    const part = (l, h) => debout ? l / e.largeur : h / e.hauteur
    const garde = []
    const ajouter = (l, h, ecart) => { if(tient(l, h) && part(l, h) >= .45 && !garde.some(g => Math.abs(part(...g) - part(l, h)) < ecart)) garde.push([l, h]) }
    CONNUES.filter(([l, h]) => Math.abs(l / h / forme - 1) < .02).sort((a, b) => b[0] - a[0]).forEach(([l, h]) => ajouter(l, h, .07))
    for(const p of [.75, .9, .6, .5, .85, .7]) {
        if(garde.length >= 3) break
        const l = Math.round(e.largeur * p / 2) * 2
        ajouter(l, Math.round((debout ? l / forme : e.hauteur * p) / 2) * 2, .1)
    }
    return garde.sort((a, b) => a[0] - b[0]).slice(-4).map(([largeur, hauteur]) => ({ largeur, hauteur }))
}

/** La taille choisie toute seule : environ les trois quarts de l'écran. */
exports.auto = function(e) {
    const l = exports.tailles(e)
    if(!l.length) return { largeur: Math.max(640, Math.round(e.utileL * .75 / 2) * 2), hauteur: Math.max(360, Math.round(e.utileH * .75 / 2) * 2) }
    const ecart = t => Math.abs((e.hauteur > e.largeur ? t.largeur / e.largeur : t.hauteur / e.hauteur) - .76)
    return l.reduce((a, b) => ecart(b) <= ecart(a) ? b : a)
}

const valide = (l, h) => Number.isInteger(l) && Number.isInteger(h) && l >= 320 && h >= 240 && l <= 15360 && h <= 8640

/** Ce que le jeu doit ouvrir sur cet écran. Une taille aussi grande que l'écran devient une fenêtre agrandie. */
exports.calculer = function(e, auto, largeur, hauteur) {
    const l = Number.parseInt(largeur), h = Number.parseInt(hauteur)
    if(auto || !valide(l, h)) return { ...exports.auto(e), agrandie: false }
    if(l >= e.largeur || h >= e.hauteur) return { largeur: e.utileL, hauteur: Math.max(360, Math.round(e.utileH - BARRE * e.echelle)), agrandie: true }
    return { largeur: l, hauteur: h, agrandie: false }
}

/** Changer d'écran : la même part de l'écran, dans les tailles du nouveau. */
exports.adapter = function(avant, apres, largeur, hauteur) {
    if(largeur >= avant.largeur || hauteur >= avant.hauteur) return { largeur: apres.largeur, hauteur: apres.hauteur }
    const p = hauteur / avant.hauteur, l = exports.tailles(apres)
    const ecart = t => Math.abs(t.hauteur / apres.hauteur - p)
    return l.length ? l.reduce((a, b) => ecart(b) <= ecart(a) + 1e-6 ? b : a) : exports.auto(apres)
}

// ---- Les fichiers du jeu

/** Le texte d'options.txt avec nos trois réglages ; tout le reste est gardé tel quel. */
exports.poser = function(texte, largeur, hauteur, plein) {
    const voulu = { overrideWidth: largeur, overrideHeight: hauteur, fullscreen: !!plein }
    const saut = texte.includes('\r\n') ? '\r\n' : '\n'
    const lignes = texte === '' ? [] : texte.replace(/(\r?\n)+$/, '').split(/\r?\n/)
    for(const [cle, valeur] of Object.entries(voulu)) {
        const i = lignes.findIndex(l => l.startsWith(cle + ':'))
        if(i >= 0) lignes[i] = `${cle}:${valeur}`; else lignes.push(`${cle}:${valeur}`)
    }
    return lignes.join(saut) + saut
}

/**
 * Chat discret, façon TERA (26/12/2026, Brandon : les boîtes de dialogue du serveur passent sous le chat) : plus petit, plus étroit,
 * presque transparent. Coché (par défaut) : posé à chaque lancement. Décoché : le chat de Minecraft d'origine est remis une fois,
 * puis le joueur règle ce qu'il veut dans le jeu.
 */
exports.CHAT_DISCRET = { chatScale: 0.7, chatWidth: 0.55, chatHeightUnfocused: 0.3, chatHeightFocused: 0.6, textBackgroundOpacity: 0.12, chatOpacity: 0.9 }
exports.CHAT_ORIGINE = { chatScale: 1.0, chatWidth: 1.0, chatHeightUnfocused: 0.4375, chatHeightFocused: 1.0, textBackgroundOpacity: 0.5, chatOpacity: 1.0 }

/** Le texte d'options.txt avec ces réglages (clé: valeur) ; tout le reste est gardé tel quel. */
exports.reglages = function(texte, voulu) {
    const saut = texte.includes('\r\n') ? '\r\n' : '\n'
    const lignes = texte === '' ? [] : texte.replace(/(\r?\n)+$/, '').split(/\r?\n/)
    for(const [cle, valeur] of Object.entries(voulu)) {
        const i = lignes.findIndex(l => l.startsWith(cle + ':'))
        if(i >= 0) lignes[i] = `${cle}:${valeur}`; else lignes.push(`${cle}:${valeur}`)
    }
    return lignes.join(saut) + saut
}

/** La taille d'interface voulue par Brandon (26/12/2026) : 5. Minecraft la réduit seul quand l'écran est trop petit (4 au plus en 1920 x 1080). Seul le réglage d'usine (0, « auto ») est remplacé : un choix du joueur reste. */
exports.interfaceDepart = function(texte) {
    if(/^guiScale:/m.test(texte)) return texte.replace(/^guiScale:0(\r?)$/m, 'guiScale:5$1')
    return texte + 'guiScale:5' + (texte.includes('\r\n') ? '\r\n' : '\n')
}

/** Le texte lu par le mod Elyndra (EcranJeu.java) : le milieu de l'écran voulu, sauf si c'est le principal, et s'il faut agrandir. */
exports.pourLeMod = function(ecran, agrandie) {
    return '# Écrit par le launcher Elyndra à chaque lancement (Paramètres > Jeu > Fenêtre du jeu)\n'
        + (ecran && !ecran.principal ? `centre-x=${ecran.centreX}\ncentre-y=${ecran.centreY}\n` : '') + `agrandie=${!!agrandie}\n`
}

// Un fichier à côté, puis mis à la place : jamais de fichier à moitié écrit.
function ecrire(f, texte) {
    if(fs.existsSync(f) && fs.readFileSync(f, 'utf8') === texte) return
    fs.ensureDirSync(path.dirname(f))
    fs.writeFileSync(f + '.elyndra-tmp', texte, 'utf8')
    fs.moveSync(f + '.elyndra-tmp', f, { overwrite: true })
}

/**
 * Règle la fenêtre juste avant de lancer le jeu, d'après les Paramètres et les écrans branchés à ce moment-là.
 * @returns {{largeur: number, hauteur: number}} la taille choisie
 */
exports.appliquer = function(dossier, config, screen) {
    const e = exports.choisir(exports.ecrans(screen), config.getEcranJeu())
    const t = exports.calculer(e, config.getTailleAuto(), config.getGameWidth(), config.getGameHeight())
    const f = path.join(dossier, 'options.txt')
    const texte = exports.poser(fs.existsSync(f) ? fs.readFileSync(f, 'utf8') : '', t.largeur, t.hauteur, config.getFullscreen())
    // Une seule fois par launcher : ensuite, le joueur qui remet « auto » dans le jeu le garde.
    const premiere = config.getElyndra().interfaceReglee !== true
    ecrire(f, premiere ? exports.interfaceDepart(texte) : texte)
    if(premiere) { config.setElyndra({ interfaceReglee: true }); config.save() }
    // Chat discret (Paramètres > Jeu) : à chaque lancement tant que c'est coché ; décoché, le chat d'origine revient une seule fois.
    const discret = typeof config.getChatDiscret === 'function' ? config.getChatDiscret() : true
    const pose = config.getElyndra().chatDiscretPose === true
    if(discret || pose) {
        const t2 = fs.readFileSync(f, 'utf8')
        ecrire(f, exports.reglages(t2, discret ? exports.CHAT_DISCRET : exports.CHAT_ORIGINE))
        if(pose !== discret) { config.setElyndra({ chatDiscretPose: discret }); config.save() }
    }
    ecrire(path.join(dossier, 'config', 'elyndra-fenetre.txt'), exports.pourLeMod(e, t.agrandie))
    return t
}
