/**
 * Elyndra : l'écran principal (thèmes « royaume » et « d »), relié au site.
 *
 * Le site (launcher.php) donne : l'état du serveur, les actualités, le prochain événement,
 * et, si le joueur est connecté, sa fiche (niveau, Voie, votes, amis en jeu).
 * Pour prouver qui est le joueur, le launcher fait comme un serveur Minecraft : le site donne un
 * défi, le launcher l'annonce à Mojang avec son jeton (chez Mojang seulement), puis le site demande
 * à Mojang qui a répondu. Le jeton Minecraft ne part jamais vers le site : celui-ci rend un
 * laissez-passer signé de 30 jours, qui ne sert qu'à lire la fiche du joueur.
 *
 * Accès équipe : un code à usage unique (Panel > Équipe > Launcher) donne un laissez-passer
 * signé par le site. Il ouvre l'aperçu sans compte et le choix du thème. Le thème n'est
 * qu'un habillage : il ne donne accès à rien d'autre.
 */
/* global ConfigManager, switchView, getCurrentView, VIEWS, settingsNavItemListener, setLaunchEnabled:writable, updateSelectedAccount:writable, toggleLaunchArea:writable */

const Elyndra = (() => {
    const got = require('got')
    const net = require('net')
    const { shell, ipcRenderer } = require('electron')

    // ELYNDRA_SITE ne sert qu'aux essais (launcher lancé depuis les sources), jamais dans le .exe.
    const SITE = (require('./assets/js/isdev') && process.env.ELYNDRA_SITE) || 'https://elyndra.strator.gg'
    const API = SITE + '/launcher.php'
    const SESSIONS = (require('./assets/js/isdev') && process.env.ELYNDRA_SESSIONS) || 'https://sessionserver.mojang.com'
    const ADRESSE = 'elyndra.mine.fun'
    const theme = document.documentElement.dataset.theme || 'royaume'
    const $id = id => document.getElementById(id)
    let donnees = null
    let liens = { site: SITE, discord: '' }

    // ---- Petits outils

    function texte(el, t) { if(el) el.textContent = t == null ? '' : String(t) }
    function montrer(el, oui) { if(el) el.hidden = !oui }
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
            const site = new URL(SITE)
            if(a.origin === site.origin) return a.href
            return a.protocol === 'https:' && ['elyndra.strator.gg', 'discord.gg', 'discord.com', 'modrinth.com'].includes(a.hostname) ? a.href : null
        } catch(e) { return null }
    }
    function ouvrir(u) { const s = surSite(u); if(s) shell.openExternal(s) }
    function image(u) { const s = surSite(u); return s ? `url("${s.replace(/["\\]/g, '')}")` : 'none' }
    function poserTete(el, skin) {
        if(!el) return
        const s = surSite(skin)
        el.style.backgroundImage = s ? `url("${s}"), url("${s}")` : ''
    }
    // Adresse complète d'une image du launcher (une url() relative dans une variable CSS
    // serait lue depuis le dossier de la feuille de style, pas depuis la page).
    function local(chemin) { return `url("${new URL(chemin, document.baseURI).href}")` }
    function deuxChiffres(n) { return String(n).padStart(2, '0') }
    function duree(s) {
        s = Math.max(0, Math.floor(s))
        const j = Math.floor(s / 86400), h = Math.floor(s % 86400 / 3600), m = Math.floor(s % 3600 / 60)
        return j > 0 ? `${j} j ${deuxChiffres(h)} h ${deuxChiffres(m)}` : `${deuxChiffres(h)}:${deuxChiffres(m)}:${deuxChiffres(s % 60)}`
    }
    function dateCourte(ts) {
        return new Date(ts * 1000).toLocaleDateString('fr-FR', { day: 'numeric', month: 'short' })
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
    // Le joueur a choisi « Jouer avec le launcher Minecraft » sur l'écran de connexion.
    function officiel() { return !!ConfigManager.getElyndra().officiel }

    async function demanderPasse(code) {
        const r = await got.post(API, { form: { faire: 'code', code }, timeout: { request: 10000 }, throwHttpErrors: false, responseType: 'json' })
        const d = r.body || {}
        if(!d.ok || typeof d.passe !== 'string') throw new Error(d.raison || 'Le site ne répond pas. Réessaie dans un instant.')
        ConfigManager.setElyndra({ passe: d.passe, pseudo: String(d.pseudo || ''), equipe: true })
        ConfigManager.save()
        return d
    }

    function oublierEquipe() {
        ConfigManager.setElyndra({ passe: null, pseudo: '', equipe: false, theme: 'royaume' })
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
    let demandeJoueur = null
    async function passeJoueur(c) {
        if(!c || c.type !== 'microsoft' || typeof c.accessToken !== 'string' || !/^[A-Za-z0-9_]{1,16}$/.test(c.displayName || '')) return null
        const connu = passeJoueurConnu(c)
        if(connu) return connu
        if(demandeJoueur) return demandeJoueur
        demandeJoueur = (async () => {
            const opts = { timeout: { request: 10000 }, retry: { limit: 0 }, throwHttpErrors: false, headers: { 'User-Agent': 'Elyndra-Launcher' } }
            try {
                const d = (await got.post(API, { ...opts, form: { faire: 'defi' }, responseType: 'json' })).body || {}
                if(!d.ok || !/^[0-9a-f]{32}$/.test(d.defi || '')) return null
                // Le jeton part chez Mojang, et seulement là, comme quand le jeu rejoint un serveur.
                const r = await got.post(SESSIONS + '/session/minecraft/join', { ...opts, json: { accessToken: c.accessToken, selectedProfile: sansTirets(c.uuid), serverId: d.defi } })
                if(r.statusCode !== 204 && r.statusCode !== 200) return null
                const j = (await got.post(API, { ...opts, form: { faire: 'joueur', pseudo: c.displayName, defi: d.defi }, responseType: 'json' })).body || {}
                if(!j.ok || typeof j.passe !== 'string' || sansTirets(j.uuid) !== sansTirets(c.uuid)) return null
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

    async function charger() {
        const entetes = { 'User-Agent': 'Elyndra-Launcher' }
        const p = lirePasse()
        if(p && passeValide()) entetes['X-Elyndra-Equipe'] = p.brut
        const c = compte()
        rangerPasses()
        const pj = await passeJoueur(c)
        if(pj) entetes['X-Elyndra-Joueur'] = pj
        try {
            const r = await got(API, { headers: entetes, timeout: { request: 10000 }, responseType: 'json', throwHttpErrors: false })
            if(!r.body || r.body.ok !== true) throw new Error('réponse ' + r.statusCode)
            donnees = r.body
        } catch(e) {
            console.warn('[Elyndra] Site injoignable :', e.message)
            donnees = null
        }
        // Le site décide qui est de l'équipe ; le thème d'essai suit.
        if(donnees) {
            const e = ConfigManager.getElyndra()
            if(e.equipe !== donnees.equipe) {
                ConfigManager.setElyndra({ equipe: !!donnees.equipe })
                if(!donnees.equipe) ConfigManager.setElyndra({ passe: null, theme: 'royaume' })
                ConfigManager.save()
            }
            if(donnees.liens) liens = { site: surSite(donnees.liens.site) || SITE, discord: surSite(donnees.liens.discord) || '' }
        }
        afficher()
        reglageEquipe()
    }

    function afficher() {
        const d = donnees || {}
        document.querySelectorAll('[data-lien="discord"]').forEach(a => montrer(a, !!liens.discord))
        montrer(document.querySelector('[data-lien="actus"]'), !!(d.actus && d.actus.length))
        afficherJoueur(d.joueur)
        afficherActus(d.actus || [])
        afficherEvenement(d.evenement)
        afficherServeur(d.serveur, d.joueur)
        afficherEtat()
    }

    function afficherJoueur(j) {
        const c = compte()
        const p = lirePasse()
        const nom = c ? (c.displayName || c.username) : (apercu() ? (p.pseudo || 'Équipe') : (officiel() ? 'Joueur' : ''))
        if(nom) texte($id('user_text'), nom)
        poserTete($id('elTete'), j && j.skin ? j.skin : (c ? `${SITE}/skin.php?u=${encodeURIComponent(c.uuid)}` : (p ? `${SITE}/skin.php?u=${p.uuid}` : '')))

        const voie = $id('elVoie'), niv = $id('elNiv'), xpt = $id('elXpT'), notifs = $id('elNotifs'), info = $id('elCompteInfo')
        if(voie) voie.replaceChildren()
        if(notifs) notifs.replaceChildren()
        if(j && j.pseudo) {
            texte(niv, 'Nv. ' + j.niveau)
            if(voie && j.voie) {
                const i = cree('img', 'px'); i.alt = ''; const s = surSite(j.voie.blason); if(s) i.src = s
                voie.append(i, j.voie.nom)
            } else texte(voie, 'Pas encore de Voie')
            montrer($id('elXpBarre'), true)
            const x = $id('elXp'); if(x) x.style.width = Math.max(0, Math.min(100, j.progres)) + '%'
            texte(xpt, `Expérience ${j.progres} %`)
            if(notifs) {
                const pastille = (img, n, titre, lien) => {
                    if(!n) return
                    const a = cree('a'); a.title = titre; a.onclick = () => ouvrir(liens.site + lien)
                    const i = cree('img', 'px'); i.src = 'assets/elyndra/img/' + img; i.alt = ''
                    a.append(i, cree('b', null, n > 9 ? '9+' : n)); notifs.append(a)
                }
                pastille('blason_votes.png', j.votes, j.votes > 1 ? `${j.votes} votes disponibles` : '1 vote disponible', '/vote')
                pastille('blason_amis.png', j.demandes, j.demandes > 1 ? `${j.demandes} demandes d'ami` : '1 demande d\'ami', '/profil')
            }
            texte(info, 'Nv. ' + j.niveau + (j.voie ? ' · ' + j.voie.nom : ''))
        } else {
            texte(niv, '')
            montrer($id('elXpBarre'), false)
            if(apercu()) { texte(voie, 'Accès équipe'); texte(xpt, 'Se lance avec le launcher Minecraft'); texte(info, 'Aperçu équipe') }
            else if(!c && officiel()) { texte(voie, 'Launcher Minecraft'); texte(xpt, 'Ton compte reste dans le launcher Minecraft'); texte(info, 'Sans compte ici') }
            else if(j && j.sans_compte) { texte(voie, 'Pas encore venu sur Elyndra'); texte(xpt, ''); texte(info, 'Bienvenue !') }
            else { texte(voie, ''); texte(xpt, ''); texte(info, c ? 'Compte Microsoft' : '') }
        }
    }

    function afficherActus(actus) {
        const boite = $id('elActus')
        if(!boite) return
        boite.replaceChildren()
        montrer($id('elChro'), actus.length > 0)
        if(theme === 'd') {
            for(const a of actus.slice(0, 2)) {
                const carte = cree('a', 'el-carte'); carte.onclick = () => ouvrir(a.lien)
                const im = cree('div', 'im'); im.style.backgroundImage = image(a.image)
                const tx = cree('div', 'tx'); tx.append(cree('small', null, a.date), cree('b', null, a.titre), cree('p', null, a.texte))
                carte.append(im, tx); boite.append(carte)
            }
            return
        }
        if(!actus.length) return
        const [une, ...reste] = actus
        const u = cree('a', 'el-une'); u.style.setProperty('--im', image(une.image)); u.onclick = () => ouvrir(une.lien)
        const t = cree('div'); t.append(cree('small', null, une.date), cree('b', null, une.titre), cree('p', null, une.texte)); u.append(t)
        const ul = cree('ul', 'el-liste')
        for(const a of reste.slice(0, 3)) {
            const li = cree('li'); const l = cree('a'); l.onclick = () => ouvrir(a.lien)
            l.append(cree('span', null, a.titre)); li.append(cree('small', null, dateCourte(a.ts)), l); ul.append(li)
        }
        boite.append(u, ul)
    }

    let minuteur = null
    function afficherEvenement(ev) {
        const boite = $id('elEvt'), liste = $id('elEvts')
        if(liste) {
            liste.replaceChildren()
            if(ev) {
                const li = cree('li'); const l = cree('a'); l.onclick = () => ouvrir(ev.lien)
                l.append(cree('span', null, ev.titre)); li.append(cree('small', null, dateCourte(ev.debut)), l); liste.append(li)
            } else liste.append(cree('li', null, 'Aucun événement prévu pour le moment.'))
        }
        if(!boite) return
        clearInterval(minuteur)
        montrer(boite, !!ev)
        if(!ev) return
        boite.onclick = () => ouvrir(ev.lien)
        const b = $id('elBoss')
        b.classList.toggle('el-embleme', !ev.boss)
        b.style.setProperty('--b', local(ev.boss ? 'assets/elyndra/img/gros-pere-noel.webp' : 'assets/elyndra/img/blason_calendrier.png'))
        texte($id('elEvtTitre'), ev.titre)
        texte($id('elEvtLieu'), ev.quand)
        const tic = () => {
            const n = Date.now() / 1000
            if(n < ev.debut) { texte($id('elEvtEtiquette'), 'Prochain événement'); texte($id('elEvtCompte'), duree(ev.debut - n)) }
            else if(n < ev.fin) { texte($id('elEvtEtiquette'), 'En ce moment'); texte($id('elEvtCompte'), 'encore ' + duree(ev.fin - n)) }
            else { clearInterval(minuteur); montrer(boite, false) }
        }
        tic(); minuteur = setInterval(tic, 1000)
    }

    function afficherServeur(s, j) {
        const on = $id('elOn')
        if(!on) return
        on.classList.remove('en-ligne', 'hors-ligne')
        if(!s) { texte(on, 'Site injoignable'); montrer($id('elN'), false); montrer($id('elPing'), false); montrer($id('elAmis'), false); return }
        on.classList.add(s.en_ligne ? 'en-ligne' : 'hors-ligne')
        const n = $id('elN')
        if(theme === 'd') {
            texte(on, s.en_ligne ? `En ligne · ${s.joueurs} ${s.joueurs > 1 ? 'Elins éveillés' : 'Elin éveillé'}` : 'Serveur fermé')
            return
        }
        texte(on, s.en_ligne ? 'En ligne' : 'Fermé')
        if(n) {
            n.replaceChildren(cree('b', null, s.joueurs), document.createTextNode(`/${s.places || '?'} Elins`))
            montrer(n, s.en_ligne)
        }
        if(s.en_ligne) mesurerPing(); else montrer($id('elPing'), false)
        const amis = $id('elAmis')
        if(amis) {
            amis.replaceChildren()
            const l = j && j.amis_en_jeu ? j.amis_en_jeu : []
            for(const a of l.slice(0, 3)) { const t = cree('i', 'tete'); t.style.setProperty('--t', '16px'); t.title = a.pseudo; poserTete(t, a.skin); amis.append(t) }
            if(l.length) amis.append(cree('b', null, j.nb_amis_en_jeu), document.createTextNode(j.nb_amis_en_jeu > 1 ? ' amis' : ' ami'))
            montrer(amis, l.length > 0)
        }
    }

    // Temps pour joindre le serveur de jeu (une simple ouverture de connexion, refermée aussitôt).
    function mesurerPing() {
        const debut = performance.now()
        const s = net.connect({ host: ADRESSE, port: 25565, timeout: 3000 }, () => {
            texte($id('elPing'), Math.round(performance.now() - debut) + ' ms'); montrer($id('elPing'), true); s.destroy()
        })
        s.on('timeout', () => s.destroy())
        s.on('error', () => montrer($id('elPing'), false))
    }

    function afficherEtat() {
        const e = $id('elEtat')
        if(!e) return
        e.className = ''
        if(!compte() && (apercu() || officiel())) { e.className = 'el-attente'; texte(e, 'Se lance avec le launcher Minecraft') }
        else if(!compte()) texte(e, 'Connecte-toi pour jouer')
        else { e.className = 'el-ok'; texte(e, '✔ Prêt à jouer') }
    }

    // ---- Ce que fait landing.js, complété

    // Pendant un téléchargement, la ligne sous le bouton le dit.
    const zoneOrigine = toggleLaunchArea
    toggleLaunchArea = function(chargement) {
        zoneOrigine(chargement)
        const e = $id('elEtat')
        if(chargement && e) { e.className = ''; texte(e, 'Préparation du jeu…') } else afficherEtat()
    }

    const compteOrigine = updateSelectedAccount
    updateSelectedAccount = function(a) {
        compteOrigine(a)
        afficher()
        charger()
    }

    // ---- Liens

    document.querySelectorAll('.el-accueil [data-lien]').forEach(a => a.addEventListener('click', e => {
        e.preventDefault()
        const quoi = a.dataset.lien
        if(quoi === 'discord') ouvrir(liens.discord)
        else if(quoi === 'actus') ouvrir(liens.site + '/actualites')
        else ouvrir(liens.site)
    }))

    document.querySelectorAll('.el-onglets button').forEach(b => b.addEventListener('click', () => {
        document.querySelectorAll('.el-onglets button').forEach(x => {
            x.classList.toggle('ici', x === b)
            montrer($id(x.dataset.onglet), x === b)
        })
    }))

    // En aperçu, la tête mène aux réglages (pour ajouter un compte quand Mojang aura donné son accord).
    const port = $id('avatarOverlay')
    if(port) port.title = 'Comptes'

    // ---- « Accès équipe » sur l'écran de connexion

    function boiteEquipe() {
        const fond = cree('div', 'el-equipe-boite')
        const f = cree('form', 'g-panel'); f.style.position = 'relative'
        const champ = cree('input'); champ.maxLength = 9; champ.placeholder = 'XXXX-XXXX'; champ.autocomplete = 'off'; champ.spellcheck = false
        const err = cree('p', 'el-erreur')
        const ok = cree('button', 'el-bouton', 'Entrer'); ok.type = 'submit'
        const non = cree('button', 'el-bouton discret', 'Annuler'); non.type = 'button'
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
                switchView(getCurrentView(), VIEWS.landing)
            } catch(x) {
                texte(err, x.message); ok.disabled = false
            }
        }
        document.body.append(fond)
        champ.focus()
    }
    const connexion = $id('loginOptionsContainer')
    if(connexion) {
        const l = cree('button', 'el-equipe-lien', 'Accès équipe')
        l.onclick = boiteEquipe
        connexion.append(l)
    }

    // ---- « Jouer avec le launcher Minecraft » sur l'écran de connexion (en attendant Mojang)

    const actions = document.querySelector('#loginOptionsContainer .loginOptionActions')
    if(actions) {
        const boite = cree('div', 'loginOptionButtonContainer')
        const b = cree('button', 'loginOptionButton el-officiel'); b.id = 'loginOptionOfficiel'; b.type = 'button'
        const ic = cree('img', 'px'); ic.src = 'assets/elyndra/img/icone-32.png'; ic.alt = ''
        b.append(ic, cree('span', null, 'Jouer avec le launcher Minecraft'))
        boite.append(b, cree('small', 'el-officiel-aide', 'Ton compte reste dans le launcher Minecraft officiel.'))
        actions.prepend(boite)
        b.onclick = () => {
            ConfigManager.setElyndra({ officiel: true })
            ConfigManager.save()
            afficher()
            charger()
            setLaunchEnabled(true)
            switchView(getCurrentView(), VIEWS.landing)
        }
    }

    // ---- Réglages > Équipe : choisir le thème (seulement pour l'équipe)

    function reglageEquipe() {
        const e = ConfigManager.getElyndra()
        const nav = $id('elNavEquipe'), groupe = $id('elGroupeEquipe'), boite = $id('elReglageEquipe')
        montrer(nav, !!e.equipe); montrer(groupe, !!e.equipe)
        if(!boite) return
        if(!e.equipe) { boite.replaceChildren(); return }
        if(boite.childElementCount) return
        const choix = cree('div', 'el-themes')
        for(const [v, nom, desc] of [['royaume', 'Royaume', 'Panneaux dorés, chronique et héros.'], ['d', 'Façon Hytale', 'Grandes actualités, compte en haut à droite.']]) {
            const l = cree('label'); const r = cree('input'); r.type = 'radio'; r.name = 'elTheme'; r.value = v; r.checked = (e.theme || 'royaume') === v
            const im = cree('img'); im.src = `assets/elyndra/img/theme-${v}.webp`; im.alt = ''
            l.append(r, im, cree('b', null, nom), cree('span', null, desc)); choix.append(l)
        }
        const carte = cree('section', 'r-carte')
        const corps = cree('div', 'r-corps')
        const p = lirePasse()
        corps.append(choix,
            cree('p', 'r-note', `Thème affiché : ${theme === 'd' ? 'Façon Hytale' : 'Royaume'}. Le changement s'applique au redémarrage du launcher.`),
            cree('p', 'r-note', p && passeValide() ? `Accès équipe ouvert jusqu'au ${new Date(p.fin * 1000).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long' })}.` : 'Reconnu comme membre de l\'équipe par ton compte.'))
        const appliquer = cree('button', 'r-bouton r-plein', 'Appliquer et redémarrer')
        appliquer.onclick = () => {
            const v = (boite.querySelector('input[name="elTheme"]:checked') || {}).value
            ConfigManager.setElyndra({ theme: v === 'd' ? 'd' : 'royaume' }); ConfigManager.save()
            ipcRenderer.send('elyndra-relancer')
        }
        const retirer = cree('button', 'r-bouton', 'Retirer l\'accès équipe')
        montrer(retirer, !!p)
        retirer.onclick = () => { oublierEquipe(); ipcRenderer.send('elyndra-relancer') }
        const bt = cree('div', 'el-boutons'); bt.append(appliquer, retirer)
        corps.append(bt); carte.append(corps); boite.append(carte)
    }

    // ---- Démarrage

    afficher()
    charger()
    setInterval(charger, 60 * 1000)

    // Tête d'un compte pour les listes d'Helios (réglages, choix du compte), dessinée depuis le skin du site.
    function tete(uuid, taille, classe = '') {
        const u = String(uuid || '').replace(/[^0-9a-fA-F-]/g, '')
        const s = `${SITE}/skin.php?u=${u}`
        return `<span class="tete el-tete ${classe}" style="--t:${Number(taille) || 40}px;background-image:url('${s}'),url('${s}')"></span>`
    }

    return { passeValide, apercu, officiel, charger, passeJoueurConnu, tete, surSite, ouvrir, SITE, ADRESSE, reglageEquipe }
})()
