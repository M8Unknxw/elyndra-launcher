/**
 * Elyndra : l'écran principal (style du launcher de TERA) et l'écran de connexion, reliés au site.
 *
 * Écran principal : barre du haut (serveur, état du jeu), rond du compte, logo, nouveautés en
 * diaporama (flèches, points, défilement tout seul), état et barre de progression en bas avec le
 * temps restant, grand bouton doré et version du launcher.
 * Le site (launcher.php) donne l'état du serveur, les actualités et, si le joueur est connecté, sa fiche.
 * Pour prouver qui est le joueur, le launcher fait comme un serveur Minecraft : le site donne un
 * défi, le launcher l'annonce à Mojang avec son jeton (chez Mojang seulement), puis le site demande
 * à Mojang qui a répondu. Le jeton Minecraft ne part jamais vers le site : celui-ci rend un
 * laissez-passer signé de 30 jours, qui ne sert qu'à lire la fiche du joueur.
 *
 * Accès équipe : un code à usage unique (Panel > Équipe > Launcher) donne un laissez-passer
 * signé par le site. Il ouvre l'écran principal sans compte ; pour jouer, il faut un compte Microsoft.
 */
/* global ConfigManager, switchView, getCurrentView, VIEWS, remote, setLaunchEnabled:writable, updateSelectedAccount:writable, toggleLaunchArea:writable, setLaunchPercentage:writable, setLaunchDetails, ElyndraNoel, validateSelectedAccount, ElyndraOuverture */

const Elyndra = (() => {
    const got = require('got')
    const { shell, ipcRenderer } = require('electron')
    const { AZURE_CLIENT_ID } = require('./assets/js/ipcconstants')
    const { versionEssai } = require('./assets/js/distromanager')

    const SITES = require('./assets/js/sites')
    const SITE = SITES[0]
    const SESSIONS = (require('./assets/js/isdev') && process.env.ELYNDRA_SESSIONS) || 'https://sessionserver.mojang.com'
    const TEXTURES = (require('./assets/js/isdev') && process.env.ELYNDRA_TEXTURES) || 'https://textures.minecraft.net'
    const ADRESSE = 'elyndra.mine.fun'
    const $id = id => document.getElementById(id)
    const $tous = sel => document.querySelectorAll(sel)
    let donnees = null

    // ---- Petits outils

    function texte(el, t) { if(el) el.textContent = t == null ? '' : String(t) }
    function montrer(el, oui) { if(el) el.toggleAttribute('hidden', !oui) }
    function cree(balise, classe, contenu) {
        const e = document.createElement(balise)
        if(classe) e.className = classe
        if(contenu != null) e.textContent = contenu
        return e
    }
    // N'accepte que des adresses https vers le site, Discord ou Modrinth : rien d'autre ne s'ouvre.
    function surSite(u) {
        try {
            const a = new URL(u)
            if(SITES.some(s => new URL(s).origin === a.origin)) return a.href
            return a.protocol === 'https:' && ['elyndramc.fr', 'discord.gg', 'discord.com', 'modrinth.com'].includes(a.hostname) ? a.href : null
        } catch(e) { return null }
    }
    function ouvrir(u) { const s = surSite(u); if(s) shell.openExternal(s) }
    function image(u) { const s = surSite(u); return s ? `url("${s.replace(/["\\]/g, '')}")` : 'none' }
    function poserTete(el, skin) {
        if(!el) return
        const s = surSite(skin)
        el.style.backgroundImage = s ? `url("${s}"), url("${s}")` : ''
    }

    // ---- Demandes au site : jamais de redirection, 2 Mo au plus, 10 secondes

    async function demander(methode, url, opts) {
        const r = got(url, { method: methode, timeout: { request: 10000 }, retry: { limit: 0 }, followRedirect: false, throwHttpErrors: false, responseType: 'json', https: { rejectUnauthorized: true }, ...opts, headers: { 'User-Agent': 'Elyndra-Launcher', ...(opts.headers || {}) } })
        r.on('downloadProgress', p => { if(p.transferred > 2 << 20) r.cancel() })
        const d = await r
        return { statusCode: d.statusCode, body: d.body && typeof d.body === 'object' && !Array.isArray(d.body) ? d.body : {} }
    }
    const api = () => SITE + '/launcher.php'
    // La réponse du site, ramenée à la forme attendue : une réponse abîmée ne doit jamais bloquer le launcher.
    function ranger(b) {
        const objet = x => x && typeof x === 'object' && !Array.isArray(x) ? x : null
        const ouverture = o => o && Number.isInteger(o.a) && Number.isInteger(o.reste) ? { a: o.a, reste: Math.max(0, o.reste), ouvert: o.ouvert === true } : null
        return { ...b, equipe: b.equipe === true, repasser: b.repasser === true, noel: Number.isFinite(b.noel) ? b.noel : 0, joueur: objet(b.joueur), serveur: objet(b.serveur), ouverture: b.ouverture === undefined ? null : ouverture(objet(b.ouverture)) || false, code_bloque: Number.isFinite(b.code_bloque) ? b.code_bloque : 0, evenement: objet(b.evenement), liens: objet(b.liens) || {}, actus: (Array.isArray(b.actus) ? b.actus : []).filter(objet).slice(0, 12) }
    }

    // ---- Le skin d'un compte du launcher, demandé à Mojang : il marche aussi sans profil sur le site, et suit les changements

    // Microsoft donne l'identifiant sans tirets, le site et les fichiers du jeu l'écrivent avec.
    function avecTirets(u) {
        const n = String(u || '').replace(/[^0-9a-fA-F]/g, '').toLowerCase()
        return n.length === 32 ? n.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, '$1-$2-$3-$4-$5') : ''
    }
    const skins = {}, skinsVus = {}
    async function demanderSkin(u) {
        if(!u || Date.now() - (skinsVus[u] || 0) < 10 * 60 * 1000) return
        skinsVus[u] = Date.now()
        try {
            const p = (await demander('GET', `${SESSIONS}/session/minecraft/profile/${u.replace(/-/g, '')}`, {})).body
            const t = (Array.isArray(p.properties) ? p.properties : []).find(x => x && x.name === 'textures')
            const adresse = JSON.parse(Buffer.from(String(t && t.value), 'base64').toString('utf8')).textures.SKIN.url
            const m = /^https?:\/\/textures\.minecraft\.net\/texture\/([0-9a-f]{32,80})$/.exec(adresse)
            if(!m) return
            const r = got(`${TEXTURES}/texture/${m[1]}`, { timeout: { request: 10000 }, retry: { limit: 0 }, followRedirect: false, responseType: 'buffer' })
            r.on('downloadProgress', x => { if(x.transferred > 100000) r.cancel() })
            const d = (await r).body
            // Un vrai skin : un PNG de 64 pixels de large, 32 ou 64 de haut
            if(d.length < 33 || d.toString('latin1', 1, 4) !== 'PNG' || d.readUInt32BE(16) !== 64 || ![32, 64].includes(d.readUInt32BE(20))) return
            skins[u] = 'data:image/png;base64,' + d.toString('base64')
            $tous(`[data-tete="${u}"]`).forEach(e => { e.style.backgroundImage = `url("${skins[u]}"), url("${skins[u]}")` })
        } catch(e) { console.warn('[Elyndra] Skin introuvable chez Mojang :', e.message) }
    }

    // ---- Accès équipe

    function lirePasse() {
        const e = ConfigManager.getElyndra()
        const p = typeof e.passe === 'string' ? e.passe.split('.') : []
        if(p.length !== 3 || !/^[0-9a-f-]{36}$/.test(p[0]) || !/^\d+$/.test(p[1])) return null
        return { brut: e.passe, uuid: p[0], fin: Number(p[1]), pseudo: e.pseudo || '' }
    }
    function passeValide() {
        const p = lirePasse()
        return p != null && p.fin > Date.now() / 1000
    }
    function compte() {
        try { return ConfigManager.getSelectedAccount() } catch(e) { return null }
    }
    function apercu() { return compte() == null && passeValide() }

    async function demanderPasse(code) {
        const d = (await demander('POST', api(), { form: { faire: 'code', code } })).body
        if(d.bloque) ElyndraOuverture.bloquer(Number(d.bloque))
        if(!d.ok || typeof d.passe !== 'string') throw new Error(String(d.raison || 'Le site ne répond pas. Réessaie dans un instant.'))
        ConfigManager.setElyndra({ passe: d.passe, pseudo: String(d.pseudo || ''), equipe: true })
        ConfigManager.save()
        return d
    }

    function oublierEquipe() {
        ConfigManager.oublierPassesGardes()
        ConfigManager.setElyndra({ passe: null, pseudo: '', equipe: false })
        ConfigManager.save()
    }

    // ---- Le site

    // ---- Laissez-passer du joueur (voir launcher.php, « defi »)

    const sansTirets = u => String(u || '').replace(/-/g, '').toLowerCase()
    function passesJoueurs() { const j = ConfigManager.getElyndra().joueurs; return j && typeof j === 'object' ? j : {} }
    function passeJoueurConnu(c) {
        const j = c ? passesJoueurs()[sansTirets(c.uuid)] : null
        if(typeof j !== 'string') return null
        const p = j.split('.')
        return p.length === 3 && sansTirets(p[0]) === sansTirets(c.uuid) && Number(p[1]) > Date.now() / 1000 + 86400 ? j : null
    }
    // On ne garde que les laissez-passer des comptes encore présents dans le launcher.
    function rangerPasses(ajout) {
        const comptes = new Set(Object.values(ConfigManager.getAuthAccounts() || {}).map(a => sansTirets(a.uuid)))
        const garde = {}
        for(const [u, v] of Object.entries({ ...passesJoueurs(), ...(ajout || {}) })) if(comptes.has(u)) garde[u] = v
        if(JSON.stringify(garde) !== JSON.stringify(passesJoueurs())) { ConfigManager.setElyndra({ joueurs: garde }); ConfigManager.save() }
    }
    function oublierPasse(c) {
        const j = { ...passesJoueurs() }
        delete j[sansTirets(c.uuid)]
        ConfigManager.setElyndra({ joueurs: j }); ConfigManager.save()
    }
    // Prouve au site qui est le joueur, avec l'accord de Mojang, et rend la réponse du site. null = Mojang ou le site ne suit pas.
    async function prouver(c, faire) {
        const d = (await demander('POST', api(), { form: { faire: 'defi' } })).body
        if(!d.ok || !/^[0-9a-f]{32}$/.test(d.defi || '')) return d.raison ? d : null
        // Le jeton part chez Mojang, et seulement là, comme quand le jeu rejoint un serveur.
        // On n'annonce jamais le défi tel quel : un site piraté pourrait donner celui d'un vrai serveur et y entrer à la place du joueur.
        const annonce = require('crypto').createHash('sha1').update('elyndra-site|' + d.defi).digest('hex')
        const r = await demander('POST', SESSIONS + '/session/minecraft/join', { responseType: 'text', json: { accessToken: c.accessToken, selectedProfile: sansTirets(c.uuid), serverId: annonce } })
        if(r.statusCode !== 204 && r.statusCode !== 200) return null
        return (await demander('POST', api(), { form: { faire, pseudo: c.displayName, defi: d.defi, forme: '2' } })).body
    }

    // « Mon profil » : le site s'ouvre dans le navigateur, avec un lien qui ne sert qu'une fois et ne marche que deux minutes.
    async function ouvrirProfil() {
        if(!await validateSelectedAccount()) return
        const c = compte()
        if(!c) throw new Error('Connecte-toi d\'abord avec ton compte Microsoft.')
        let j = null
        try { j = await prouver(c, 'profil') } catch(e) { console.warn('[Elyndra] Mon profil :', e.message) }
        const lien = j && j.ok && typeof j.lien === 'string' ? surSite(j.lien) : null
        if(!lien || new URL(lien).origin !== new URL(SITE).origin || new URL(lien).pathname !== '/lien') throw new Error((j && j.raison) || 'Le site ne répond pas. Réessaie dans un instant.')
        await shell.openExternal(lien)
    }
    let demandeJoueur = null
    async function passeJoueur(c) {
        if(!c || c.type !== 'microsoft' || typeof c.accessToken !== 'string' || !/^[A-Za-z0-9_]{1,16}$/.test(c.displayName || '')) return null
        const connu = passeJoueurConnu(c)
        if(connu) return connu
        if(demandeJoueur) return demandeJoueur
        demandeJoueur = (async () => {
            try {
                const j = await prouver(c, 'joueur')
                if(!j || !j.ok || typeof j.passe !== 'string' || sansTirets(j.uuid) !== sansTirets(c.uuid)) return null
                rangerPasses({ [sansTirets(c.uuid)]: j.passe })
                return j.passe
            } catch(e) {
                console.warn('[Elyndra] Vérification du compte impossible :', e.message)
                return null
            } finally {
                demandeJoueur = null
            }
        })()
        return demandeJoueur
    }

    async function charger(reprise) {
        const entetes = {}
        const p = lirePasse()
        if(p && passeValide()) entetes['X-Elyndra-Equipe'] = p.brut
        const c = compte()
        rangerPasses()
        const pj = await passeJoueur(c)
        if(pj) entetes['X-Elyndra-Joueur'] = pj
        try {
            const r = await demander('GET', api(), { headers: entetes })
            if(r.body.ok !== true) throw new Error('réponse ' + r.statusCode)
            donnees = ranger(r.body)
            // Laissez-passer annulé (mot de passe changé, « Déconnecter tout ») : on l'oublie et on refait la preuve, une seule fois.
            if(donnees.repasser && pj && c && reprise !== true) { oublierPasse(c); return charger(true) }
        } catch(e) {
            console.warn('[Elyndra] Site injoignable :', e.message)
            donnees = null
        }
        await ElyndraOuverture.recevoir(donnees)
        // La saison de Noël suit la date du site.
        if(donnees) ElyndraNoel.dater(donnees.noel)
        // Le site décide qui est de l'équipe.
        if(donnees) {
            const e = ConfigManager.getElyndra()
            if(e.equipe !== donnees.equipe) {
                ConfigManager.setElyndra({ equipe: !!donnees.equipe })
                if(!donnees.equipe) ConfigManager.setElyndra({ passe: null })
                ConfigManager.save()
            }
        }
        afficher()
        reglageEquipe()
    }

    function afficher() {
        const d = donnees || {}
        afficherCompte(d.joueur)
        afficherNouveautes(d.actus || [])
        afficherServeur(d.serveur)
        afficherRepos()
    }

    // ---- Le rond du compte : la tête du joueur (ou d'un membre de l'équipe), sinon une silhouette
    function afficherCompte(j) {
        const c = compte()
        const p = lirePasse()
        const moi = c ? avecTirets(c.uuid) : ''
        const skin = j && j.skin ? j.skin : (c ? `${SITE}/skin.php?u=${moi}` : (p && passeValide() ? `${SITE}/skin.php?u=${p.uuid}` : ''))
        const t = $id('elTete')
        montrer(t, !!skin); montrer($id('elSilhouette'), !skin)
        if(skin) poserTete(t, skin)
        // Ton skin d'aujourd'hui chez Mojang passe devant celui gardé par le site
        if(t && moi) { t.dataset.tete = moi; if(skins[moi]) t.style.backgroundImage = `url("${skins[moi]}"), url("${skins[moi]}")`; demanderSkin(moi) } else if(t) delete t.dataset.tete
        const rond = $id('avatarOverlay')
        if(rond) rond.title = c ? `${c.displayName || c.username} : compte et réglages` : (apercu() ? 'Accès équipe : réglages' : 'Compte et réglages')
    }

    // ---- Nouveautés : une carte, une à la fois ; flèches, points, et défilement tout seul
    let diapos = [], ici = 0, signature = '', minuteurDiapo = null, survol = false
    function afficherNouveautes(actus) {
        const l = actus.length ? actus.slice(0, 6) : [{ titre: 'Bienvenue sur Elyndra', texte: 'Les nouveautés du serveur s\'afficheront ici.', image: '', lien: '' }]
        const sig = JSON.stringify(l.map(a => [a.titre, a.texte, a.image, a.lien]))
        if(sig === signature) return
        signature = sig
        const boite = $id('elActus'), points = $id('elPoints')
        if(!boite) return
        boite.replaceChildren(); if(points) points.replaceChildren()
        diapos = l.map((a, i) => {
            const d = cree('a', 'el-diapo')
            const im = image(a.image)
            if(im !== 'none') {
                d.style.backgroundImage = im
                // Les icônes en pixels (petites) restent nettes, à droite ; une vraie illustration remplit la carte.
                const essai = new Image()
                essai.onload = () => { if(essai.naturalWidth < 256) { d.style.setProperty('--im', im); d.classList.add('petite') } }
                essai.src = surSite(a.image)
            }
            const tx = cree('div'); tx.append(cree('b', null, a.titre), cree('p', null, a.texte)); d.append(tx)
            if(a.lien) { d.title = 'Lire sur le site'; d.onclick = () => ouvrir(a.lien) } else d.style.cursor = 'default'
            boite.append(d)
            if(points) { const b = cree('button'); b.type = 'button'; b.setAttribute('aria-label', `Nouveauté ${i + 1}`); b.onclick = () => { montrerDiapo(i); relancerDiapo() }; points.append(b) }
            return d
        })
        $id('elNouv')?.classList.toggle('plusieurs', diapos.length > 1)
        montrerDiapo(Math.min(ici, diapos.length - 1))
        relancerDiapo()
    }
    function montrerDiapo(i) {
        if(!diapos.length) return
        ici = (i + diapos.length) % diapos.length
        diapos.forEach((d, k) => d.classList.toggle('ici', k === ici))
        $id('elPoints')?.querySelectorAll('button').forEach((b, k) => b.classList.toggle('ici', k === ici))
    }
    function relancerDiapo() {
        clearInterval(minuteurDiapo)
        if(diapos.length > 1) minuteurDiapo = setInterval(() => { if(!survol && !document.hidden) montrerDiapo(ici + 1) }, 7000)
    }
    const nouv = $id('elNouv')
    if(nouv) {
        nouv.addEventListener('mouseenter', () => { survol = true })
        nouv.addEventListener('mouseleave', () => { survol = false })
        $id('elPrec').onclick = () => { montrerDiapo(ici - 1); relancerDiapo() }
        $id('elSuiv').onclick = () => { montrerDiapo(ici + 1); relancerDiapo() }
    }

    // ---- Barre du haut (accueil et connexion) : serveur et état du jeu
    function afficherServeur(s) {
        $tous('.js-serveur').forEach(e => {
            e.classList.toggle('en-ligne', !!(s && s.en_ligne))
            e.classList.toggle('hors-ligne', !!(s && !s.en_ligne))
        })
        const t = !s ? 'Injoignable' : (s.en_ligne ? `En ligne · ${s.joueurs} ${s.joueurs > 1 ? 'joueurs' : 'joueur'}` : 'Fermé')
        $tous('.js-serveur-texte').forEach(e => texte(e, t))
    }
    let etatJeu = 'arrete'
    function afficherJeu(e) {
        if(e) etatJeu = e
        document.dispatchEvent(new CustomEvent('elyndra-jeu', { detail: etatJeu }))
        const t = { arrete: 'Jeu non lancé', prepa: 'Préparation…', lance: 'En cours' }[etatJeu]
        $tous('.js-jeu').forEach(x => texte(x, t))
    }
    // Suit le jeu jusqu'à sa fermeture ; réglage « Fermer le launcher quand le jeu s'ouvre ».
    const SuiviJeu = require('./assets/js/suivijeu')
    function suivreJeu(dossier) {
        return SuiviJeu.suivre(dossier, {
            demarre: () => { afficherJeu('lance'); afficherRepos() },
            ouvert: () => { if(ConfigManager.getFermerApresLancement()) remote.app.quit() },
            ferme: () => { afficherJeu('arrete'); afficherRepos() }
        })
    }
    // Le jeu lancé par le launcher : en cours jusqu'à sa fermeture.
    try {
        const PB = require('./assets/js/processbuilder')
        const construire = PB.prototype.build
        PB.prototype.build = function(...args) {
            const fini = suivreJeu(this.gameDir)
            const enfant = construire.apply(this, args)
            afficherJeu('lance')
            enfant.on('close', () => { fini(); afficherJeu('arrete'); afficherRepos() })
            return enfant
        }
    } catch(e) { console.warn('[Elyndra] État du jeu indisponible :', e.message) }

    // ---- Bas de l'écran : état, barre, progression et temps restant ; bouton et version
    let enCours = false
    function afficherRepos() {
        if(enCours) return
        const c = compte()
        let t = 'Connecte-toi pour jouer.'
        if(etatJeu === 'lance') t = 'Bon jeu sur Elyndra !'
        else if(c) t = ElyndraOuverture.phrase() || 'Prêt à jouer. Le jeu se met à jour à chaque lancement.'
        setLaunchDetails(t)
        pctOrigine(100)
        texte($id('elProgression'), '100 %'); texte($id('elRestant'), '0 min')
    }

    // « Jouer », ou « Préparer le jeu » avant l'ouverture
    function rafraichirBouton() {
        const b = $id('launch_button'); if(!b) return
        b.disabled = enCours || b.dataset.bloque === '1' || ElyndraOuverture.fige()
        b.textContent = enCours ? 'Patiente…' : ElyndraOuverture.libelle()
    }
    document.addEventListener('elyndra-ouverture', () => { rafraichirBouton(); afficherRepos() })
    document.addEventListener('elyndra-redemander', () => charger())

    // landing.js cache le bouton pendant le chargement ; ici il reste en place, grisé.
    toggleLaunchArea = function(chargement) {
        enCours = !!chargement
        rafraichirBouton()
        if(enCours) { phase = null; afficherJeu(etatJeu === 'lance' ? 'lance' : 'prepa'); texte($id('elProgression'), '0 %'); texte($id('elRestant'), '…') }
        else { if(etatJeu === 'prepa') afficherJeu('arrete'); afficherRepos() }
    }
    const lancerOrigine = setLaunchEnabled
    setLaunchEnabled = function(v) {
        const b = $id('launch_button'); if(b) b.dataset.bloque = v ? '0' : '1'
        lancerOrigine(v && !enCours)
        rafraichirBouton()
    }

    // Temps restant : d'après l'avancée de la phase en cours (vérification, puis téléchargement).
    let phase = null
    const pctOrigine = setLaunchPercentage
    setLaunchPercentage = function(p, max) {
        pctOrigine(p, max)
        if(!enCours) return
        const v = Math.max(0, Math.min(100, Number(p) || 0))
        const t = performance.now()
        if(!phase || v < phase.p0 || v < phase.dernier) phase = { t0: t, p0: v, dernier: v }
        phase.dernier = v
        texte($id('elProgression'), Math.round(v) + ' %')
        const ecoule = (t - phase.t0) / 1000, fait = v - phase.p0
        if(v >= 100) texte($id('elRestant'), '0 min')
        else if(ecoule > 2 && fait > 0.5) {
            const reste = (100 - v) * ecoule / fait
            texte($id('elRestant'), reste < 60 ? 'moins d\'1 min' : `${Math.ceil(reste / 60)} min`)
        } else texte($id('elRestant'), '…')
    }

    const v = $id('elVersion')
    if(v) { try { v.replaceChildren(document.createTextNode('Version du launcher : '), cree('b', null, remote.app.getVersion())) } catch(e) { /* rien */ } }

    const compteOrigine = updateSelectedAccount
    updateSelectedAccount = function(a) {
        compteOrigine(a)
        afficher()
        charger()
    }

    // ---- « Accès équipe » sur l'écran de connexion : un code du panel

    function boiteEquipe() {
        const fond = cree('div', 'el-equipe-boite')
        const f = cree('form')
        const champ = cree('input'); champ.maxLength = 9; champ.placeholder = 'XXXX-XXXX'; champ.autocomplete = 'off'; champ.spellcheck = false
        const err = cree('p', 'el-erreur')
        const ok = cree('button', 'el-or', 'Entrer'); ok.type = 'submit'
        const non = cree('button', 'el-verre', 'Annuler'); non.type = 'button'
        const bt = cree('div', 'el-boutons'); bt.append(non, ok)
        f.append(cree('h2', null, 'Accès équipe'), cree('p', null, 'Le code se trouve dans le panel du site : Équipe, puis Launcher. Il ne sert qu\'une fois.'), champ, err, bt)
        fond.append(f)
        non.onclick = () => fond.remove()
        f.onsubmit = async e => {
            e.preventDefault()
            const code = champ.value.toUpperCase().replace(/[^A-Z0-9]/g, '')
            if(code.length !== 8) { texte(err, 'Le code fait 8 caractères.'); return }
            ok.disabled = true; texte(err, '')
            try {
                await demanderPasse(code)
                fond.remove()
                setLaunchEnabled(true)
                afficher()
                charger()
                if(getCurrentView() !== VIEWS.landing) switchView(getCurrentView(), VIEWS.landing)
            } catch(x) {
                texte(err, x.message); ok.disabled = ElyndraOuverture.bloque() > 0
                if(ok.disabled) { champ.disabled = true; texte(non, 'Fermer') }
            }
        }
        document.body.append(fond)
        champ.focus()
    }
    $tous('.js-acces-equipe').forEach(b => { b.onclick = boiteEquipe })

    // Connexion Microsoft : tant que Mojang n'a pas validé le launcher, un message dans la carte.
    const ms = $id('loginOptionMicrosoft'), alerte = $id('elAlerteConnexion')
    if(ms && !AZURE_CLIENT_ID) {
        ms.onclick = () => {
            texte(alerte, 'La connexion Microsoft ouvrira dès que Mojang aura validé le launcher d\'Elyndra. Merci de ta patience !')
            montrer(alerte, true)
        }
    }

    // « En acheter un » : une seule adresse, écrite ici, celle de la boutique officielle.
    const acheter = $id('elAcheter')
    if(acheter) acheter.onclick = () => shell.openExternal('https://www.minecraft.net/fr-fr/store/minecraft-java-bedrock-edition-pc')

    // L'écran d'attente : d'abord le joueur se connecte dans son navigateur, puis le launcher termine avec Minecraft.
    function attente(etape) {
        const nav = etape === 'navigateur'
        texte($id('elAttenteTitre'), nav ? 'Connecte-toi dans ton navigateur' : 'Connexion à Minecraft…')
        texte($id('elAttenteTexte'), nav ? 'La page de Microsoft vient de s\'y ouvrir.' : 'Encore quelques secondes.')
        montrer($id('elAttenteAdresse'), nav); montrer($id('elAttenteBoutons'), nav)
    }
    if($id('elRouvrir')) $id('elRouvrir').onclick = () => ipcRenderer.send('elyndra-connexion-rouvrir')
    if($id('elAttenteAnnuler')) $id('elAttenteAnnuler').onclick = () => ipcRenderer.send('elyndra-connexion-annuler')
    // La page de retour, dans le navigateur, prend le même décor que le launcher.
    function noel() { return document.body.classList.contains('noel') }

    // ---- Réglages > Accès équipe (seulement pour l'équipe)

    // L'essai du mod : la liste des fichiers change au prochain « Jouer » (distromanager.js).
    let caseEssai = null, motEssai = null
    function carteEssai() {
        const carte = cree('section', 'r-carte'), ligne = cree('label', 'r-ligne'), mots = cree('span', null, 'Essayer les nouveautés avant tout le monde')
        caseEssai = cree('input'); caseEssai.type = 'checkbox'
        caseEssai.onchange = () => { ConfigManager.setElyndra({ essai: caseEssai.checked }); ConfigManager.save(); afficherEssai() }
        motEssai = cree('small'); motEssai.hidden = true
        mots.append(cree('small', null, 'Tu reçois la version d\'essai du mod. Décoche si elle a un souci.'), motEssai)
        const bascule = cree('span', 'toggleSwitch'); bascule.append(caseEssai, cree('span', 'toggleSwitchSlider'))
        ligne.append(mots, bascule); carte.append(ligne)
        return carte
    }
    async function afficherEssai() {
        caseEssai.checked = ConfigManager.getEssaiMod()
        const v = caseEssai.checked ? await versionEssai().catch(() => null) : null
        texte(motEssai, v && `Version d'essai : ${v}`)
        montrer(motEssai, !!v && caseEssai.checked) // décochée pendant la demande
    }

    // ouverture : les Paramètres s'ouvrent, on redemande la version à l'essai (pas toutes les minutes)
    function reglageEquipe(ouverture) {
        const e = ConfigManager.getElyndra()
        const nav = $id('elNavEquipe'), groupe = $id('elGroupeEquipe'), boite = $id('elReglageEquipe')
        montrer(nav, !!e.equipe); montrer(groupe, !!e.equipe)
        if(!boite) return
        if(!e.equipe) { boite.replaceChildren(); return }
        if(boite.childElementCount) { if(ouverture) afficherEssai(); return }
        boite.append(carteEssai())
        afficherEssai()
        const carte = cree('section', 'r-carte')
        const corps = cree('div', 'r-corps')
        const p = lirePasse()
        corps.append(cree('p', 'r-note', p && passeValide()
            ? `Accès équipe ouvert jusqu'au ${new Date(p.fin * 1000).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long' })}. Il permet d'ouvrir le launcher sans compte Microsoft ; pour jouer, il en faut un.`
            : 'Reconnu comme membre de l\'équipe par ton compte.'))
        const retirer = cree('button', 'r-bouton', 'Retirer l\'accès équipe')
        montrer(retirer, !!p)
        retirer.onclick = () => { oublierEquipe(); ipcRenderer.send('elyndra-relancer') }
        const bt = cree('div', 'el-boutons'); bt.append(retirer)
        corps.append(bt); carte.append(corps); boite.append(carte)
    }

    // ---- Démarrage

    rafraichirBouton()
    afficher()
    charger()
    setInterval(charger, 60 * 1000)

    // Tête d'un compte pour les listes d'Helios (réglages, choix du compte), dessinée depuis le skin du site.
    function tete(uuid, taille, classe = '') {
        const u = avecTirets(uuid), s = skins[u] || `${SITE}/skin.php?u=${u}`
        demanderSkin(u)
        return `<span class="tete el-tete ${classe}" data-tete="${u}" style="--t:${Number(taille) || 40}px;background-image:url('${s}'),url('${s}')"></span>`
    }

    return { passeValide, apercu, charger, suivreJeu, passeJoueurConnu, tete, surSite, ouvrir, get SITE() { return SITE }, ADRESSE, reglageEquipe, attente, noel, ouvrirProfil }
})()
