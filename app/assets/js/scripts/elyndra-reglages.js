/**
 * Elyndra : le menu Paramètres (comptes, jeu, équipe, diagnostic, mises à jour, mentions légales).
 * La sauvegarde reste celle d'Helios (attributs cValue, lus et écrits par settings.js) ;
 * ce fichier ajoute la recherche, la glissière de RAM, l'écran et la taille du jeu, les textures HD, le diagnostic et les licences.
 */
/* global ConfigManager, DistroAPI, Elyndra, prepareSettings:writable, saveSettingsValues:writable, updateRangedSlider, calculateRangeSliderMeta, settingsNavItemListener */

;(() => {
    const os = require('os')
    const fs = require('fs')
    const path = require('path')
    const net = require('net')
    const got = require('got')
    const { clipboard } = require('electron')
    const remote = require('@electron/remote')
    const { REMOTE_DISTRO_URL } = require('./assets/js/distromanager')

    const $id = id => document.getElementById(id)
    const Go = 1073741824
    const cree = (b, c, t) => { const e = document.createElement(b); if(c) e.className = c; if(t != null) e.textContent = t; return e }

    // ---- Recherche : ne garde que les rubriques et les cartes qui parlent du mot cherché

    const recherche = $id('elRecherche')
    const sansAccent = t => t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase()
    recherche.addEventListener('input', () => {
        const q = sansAccent(recherche.value.trim())
        const items = Array.from(document.querySelectorAll('#settingsNavItemsContent .settingsNavItem')).filter(b => !b.hidden)
        let premier = null
        for(const b of items) {
            const onglet = $id(b.getAttribute('rSc'))
            const ok = !q || sansAccent(b.textContent + ' ' + onglet.textContent).includes(q)
            b.classList.toggle('r-ecarte', !ok)
            if(ok && !premier) premier = b
            onglet.querySelectorAll('.r-carte').forEach(c => c.classList.toggle('r-ecarte', !!q && !sansAccent(c.textContent).includes(q)))
        }
        const actuel = items.find(b => b.hasAttribute('selected'))
        if(premier && actuel && actuel.classList.contains('r-ecarte')) settingsNavItemListener(premier, false)
    })

    // ---- RAM : une glissière simple, branchée sur celle d'Helios (cachée) qui garde la sauvegarde

    const ram = $id('elRam'), helios = $id('settingsMaxRAMRange')
    function afficherRam() {
        const v = Number(ram.value)
        $id('elRamValeur').replaceChildren(document.createTextNode(String(v).replace('.', ',') + ' '), cree('small', null, 'Go'))
        const pc = (v - ram.min) / ((ram.max - ram.min) || 1) * 100
        ram.style.setProperty('--pc', pc + '%')
        const libre = os.freemem() / Go, total = os.totalmem() / Go
        const alerte = $id('elRamAlerte')
        if(v > total * 0.75) { alerte.textContent = `Trop pour ton PC (${total.toFixed(0)} Go au total) : le jeu et Windows vont manquer de mémoire.`; alerte.hidden = false }
        else if(v > libre) { alerte.textContent = `Au-delà de la RAM libre en ce moment (${libre.toFixed(1).replace('.', ',')} Go) : risque de ralentissements.`; alerte.hidden = false }
        else alerte.hidden = true
        ram.classList.toggle('r-danger', !alerte.hidden)
        $id('elRamValeur').classList.toggle('r-danger', !alerte.hidden)
    }
    function preparerRam() {
        const min = Number(helios.getAttribute('min')), max = Math.max(min, Number(helios.getAttribute('max')))
        ram.min = min; ram.max = max; ram.step = helios.getAttribute('step') || 0.5
        ram.value = Number(helios.getAttribute('value')) || min
        const g = $id('elRamGraduations'); g.replaceChildren()
        const pas = max - min > 8 ? 2 : 1
        for(let n = Math.ceil(min); n <= max; n += pas) {
            const s = cree('span', null, n); s.style.left = ((n - min) / ((max - min) || 1) * 100) + '%'; g.append(s)
        }
        afficherRam()
    }
    ram.addEventListener('input', () => {
        const m = calculateRangeSliderMeta(helios)
        const v = Number(ram.value)
        updateRangedSlider(helios, v, ((v - m.min) / m.step) * m.inc)
        afficherRam()
    })

    // ---- Fenêtre du jeu : l'écran où elle s'ouvre, et des tailles qui vont à cet écran

    const FenetreJeu = require('./assets/js/fenetrejeu')
    const larg = $id('settingsGameWidth'), haut = $id('settingsGameHeight'), auto = $id('elTailleAuto')
    const pleinEcran = document.querySelector('#settingsTabMinecraft [cValue="Fullscreen"]')
    let ecrans = [], choixEcran = null      // null : l'écran principal

    const ici = () => FenetreJeu.choisir(ecrans, choixEcran)
    const poserTaille = t => { larg.value = t.largeur; haut.value = t.hauteur }
    const nomEcran = (e, i) => e.principal ? 'Écran principal' : (e.nom || `Écran ${i + 1}`)

    function dessinerEcrans() {
        const actuel = ici(), plusieurs = ecrans.length > 1
        $id('elEcransRang').hidden = !plusieurs
        $id('elEcranMot').textContent = plusieurs ? 'Où et à quelle taille le jeu s\'ouvre.' : `À quelle taille le jeu s'ouvre. Ton écran : ${actuel.largeur} × ${actuel.hauteur}.`
        $id('elEcrans').replaceChildren(...ecrans.map((e, i) => {
            const b = cree('button', e === actuel ? 'ici' : ''); b.type = 'button'
            b.setAttribute('role', 'radio'); b.setAttribute('aria-checked', e === actuel)
            const dessin = cree('span', 'r-ecran', i + 1); dessin.style.aspectRatio = `${e.largeur} / ${e.hauteur}`
            const tx = cree('span', 'r-ecran-mot'); tx.append(cree('b', null, nomEcran(e, i)), cree('small', null, `${e.largeur} × ${e.hauteur}`))
            b.append(dessin, tx)
            b.onclick = () => changerEcran(e)
            return b
        }))
        const choix = FenetreJeu.tailles(actuel).map(t => [`${t.largeur}×${t.hauteur}`, t])
        choix.push([`${actuel.largeur}×${actuel.hauteur}`, { largeur: actuel.largeur, hauteur: actuel.hauteur }])
        const bAuto = cree('button', null, 'Automatique'); bAuto.type = 'button'; bAuto.dataset.r = 'auto'; bAuto.title = 'Environ les trois quarts de l\'écran'
        bAuto.onclick = () => { auto.checked = true; marquerTaille() }
        $id('elResolutions').replaceChildren(bAuto, ...choix.map(([mot, t]) => {
            const b = cree('button', null, mot); b.type = 'button'; b.dataset.r = `${t.largeur}x${t.hauteur}`
            b.onclick = () => { auto.checked = false; poserTaille(t); marquerTaille() }
            return b
        }))
    }
    function marquerTaille() {
        const e = ici()
        if(auto.checked) poserTaille(FenetreJeu.auto(e))
        const r = auto.checked ? 'auto' : `${larg.value}x${haut.value}`, l = Number(larg.value), h = Number(haut.value)
        document.querySelectorAll('#elResolutions button').forEach(b => b.classList.toggle('ici', b.dataset.r === r))
        let mot = ''
        if(pleinEcran.checked) mot = 'Le jeu prend tout l\'écran. Cette taille sert quand tu quittes le plein écran avec F11.'
        else if(l < 320 || h < 240) mot = 'Trop petit : le jeu prendra la taille automatique.'
        else if(l >= e.largeur || h >= e.hauteur) mot = 'Le jeu s\'ouvre agrandi, la barre des tâches reste visible. Pour la cacher aussi, active le plein écran.'
        $id('elFenetreMot').textContent = mot; $id('elFenetreMot').hidden = !mot
    }
    // La taille suit l'écran : la même part de l'écran que sur l'ancien.
    function changerEcran(e) {
        const avant = ici()
        choixEcran = e.principal ? null : e
        if(!auto.checked && e !== avant) poserTaille(FenetreJeu.adapter(avant, e, Number(larg.value), Number(haut.value)))
        dessinerEcrans(); marquerTaille()
    }
    function preparerFenetre() {
        try { ecrans = FenetreJeu.ecrans(remote.screen) } catch(e) { console.warn('[Elyndra] Écrans :', e.message) }
        if(!ecrans.length) return
        dessinerEcrans(); marquerTaille()
    }
    pleinEcran.addEventListener('change', marquerTaille)
    for(const c of [larg, haut]) c.addEventListener('input', () => { auto.checked = false; marquerTaille() })
    // Écran branché ou débranché pendant que les Paramètres sont ouverts
    require('electron').ipcRenderer.on('elyndra-ecrans', preparerFenetre)
    const enregistrerOrigine = saveSettingsValues
    saveSettingsValues = function() { enregistrerOrigine(); ConfigManager.setEcranJeu(choixEcran) }

    // ---- Textures HD (Faithful) : le choix va dans config/elyndra-textures.properties du dossier de jeu,
    // lu par le mod Elyndra à chaque démarrage (avec ce launcher comme avec le launcher Minecraft officiel).

    const TexturesHD = require('./assets/js/textureshd')
    let dossierTextures = null, packPrevu = null

    // Le dossier de jeu : instances/<serveur>, comme processbuilder.js et elyndra-officiel.js.
    // Dit aussi si Faithful est dans la liste des fichiers du jeu (null : liste pas encore chargée).
    async function dossierJeu() {
        let id = ConfigManager.getSelectedServer(), s = null
        try { const d = await DistroAPI.getDistribution(); s = d && ((id && d.getServerById(id)) || d.getMainServer()) } catch(_e) { /* hors ligne */ }
        if(s) {
            id = s.rawServer.id
            packPrevu = s.modules.some(m => /^resourcepacks\/[^/]*faithful/i.test((m.rawModule.artifact && m.rawModule.artifact.path) || ''))
        }
        return id ? path.join(ConfigManager.getInstanceDirectory(), id) : null
    }
    function afficherTextures() {
        let mode = 'auto', det = null
        if(dossierTextures) {
            try { mode = TexturesHD.lireMode(dossierTextures); det = TexturesHD.lireDetection(dossierTextures) } catch(e) { console.warn('[Elyndra] Textures HD :', e.message) }
        }
        document.querySelectorAll('#elTextures button').forEach(b => {
            const ici = b.dataset.mode === mode
            b.classList.toggle('ici', ici); b.setAttribute('aria-checked', ici); b.disabled = !dossierTextures
        })
        const e = dossierTextures ? TexturesHD.etat(mode, det, packPrevu) : { texte: 'Le choix sera possible une fois la liste des fichiers du jeu chargée.', detail: '' }
        $id('elTexturesEtat').textContent = e.texte
        $id('elTexturesDetail').textContent = e.detail; $id('elTexturesDetail').hidden = !e.detail
        if(det && det.quand) $id('elTexturesEtat').title = 'Le ' + det.quand.toLocaleString('fr-FR')
        else $id('elTexturesEtat').removeAttribute('title')
    }
    async function preparerTextures() {
        try { dossierTextures = await dossierJeu() } catch(e) { console.warn('[Elyndra] Textures HD :', e.message) }
        afficherTextures()
    }
    document.querySelectorAll('#elTextures button').forEach(b => b.addEventListener('click', () => {
        if(!dossierTextures) return
        try { TexturesHD.ecrireMode(dossierTextures, b.dataset.mode) } catch(e) {
            console.warn('[Elyndra] Textures HD :', e.message)
            afficherTextures()
            $id('elTexturesEtat').textContent = 'Impossible d\'enregistrer ce choix. Ferme le jeu s\'il est ouvert, puis réessaie.'
            return
        }
        afficherTextures()
    }))
    // Le mod réécrit le choix si le joueur change le pack dans les options du jeu : on relit en revenant au launcher.
    window.addEventListener('focus', () => { if(dossierTextures) afficherTextures() })

    // ---- Comptes : nombre et liste vide

    function marquerComptes() {
        const n = Object.keys(ConfigManager.getAuthAccounts()).length
        $id('elNbComptes').textContent = n || ''
        $id('elAucunCompte').hidden = n > 0
        if(!n) $id('settingsCurrentMicrosoftAccounts').replaceChildren()
    }

    // ---- Mentions légales

    function licences() {
        const ul = $id('elLicences')
        if(ul.childElementCount) return
        let d
        try { d = JSON.parse(fs.readFileSync(require('url').fileURLToPath(new URL('assets/elyndra/licences.json', document.baseURI)), 'utf-8')) } catch(e) { return }
        const ligne = (x, lien) => {
            const li = cree('li')
            const a = cree(lien ? 'a' : 'span', null, x.nom)
            if(lien) a.onclick = () => Elyndra.ouvrir(lien)
            li.append(a, cree('small', null, (x.version ? x.version + ' · ' : '') + x.licence))
            return li
        }
        ul.append(cree('li', 'r-sous-titre', 'Mods, shaders et textures du modpack (téléchargés depuis Modrinth)'))
        d.mods.forEach(m => {
            ul.append(ligne(m, m.lien))
            // Crédit, site et licence quand la licence les demande (ex. Faithful)
            if(!m.credit && !m.site && !m.lienLicence) return
            const li = cree('li', 'r-licence-plus')
            if(m.credit) li.append(cree('span', null, m.credit))
            if(m.site) { const a = cree('a', null, m.site.replace(/^https:\/\//, '').replace(/\/$/, '') + ' ↗'); a.onclick = () => Elyndra.ouvrir(m.site); li.append(a) }
            if(m.lienLicence) { const a = cree('a', null, 'Licence ↗'); a.onclick = () => Elyndra.ouvrir(m.lienLicence); li.append(a) }
            ul.append(li)
        })
        ul.append(cree('li', 'r-sous-titre', 'Composants du launcher'))
        d.composants.forEach(c => ul.append(ligne(c, c.lien || 'https://www.npmjs.com/package/' + c.nom)))
        $id('elNbLicences').textContent = `${d.mods.length} mods, shaders et textures, et ${d.composants.length} composants open source.`
    }
    document.querySelectorAll('#settingsTabLegal [data-site]').forEach(a => a.addEventListener('click', () => Elyndra.ouvrir(Elyndra.SITE + a.dataset.site)))

    // ---- Diagnostic

    const etapes = $id('elDiagEtapes')
    let rapport = []
    let pire = 'ok'
    const rang = { ok: 0, attention: 1, probleme: 2 }
    function etape(titre) {
        const li = cree('li', 'r-etape en-cours')
        const num = cree('span', 'r-num', etapes.childElementCount + 1)
        const tx = cree('div'); const b = cree('b', null, titre); const det = cree('small', null, 'Vérification…'); tx.append(b, det)
        const et = cree('em', null, '…')
        li.append(num, tx, et); etapes.append(li)
        return (etat, detail, lignes = []) => {
            li.className = 'r-etape ' + etat
            num.textContent = etat === 'ok' ? '✓' : etat === 'attention' ? '!' : '✕'
            det.textContent = detail
            et.textContent = etat === 'ok' ? 'Bon' : etat === 'attention' ? 'À voir' : 'Problème'
            if(rang[etat] > rang[pire]) pire = etat
            rapport.push(`[${et.textContent}] ${titre} : ${detail}`, ...lignes.map(l => '    ' + l))
        }
    }
    const chrono = async f => { const t = performance.now(); await f(); return Math.round(performance.now() - t) }
    function ping(hote, port) {
        return new Promise(r => {
            const t = performance.now()
            const s = net.connect({ host: hote, port, timeout: 4000 }, () => { r(Math.round(performance.now() - t)); s.destroy() })
            s.on('timeout', () => { s.destroy(); r(null) }); s.on('error', () => r(null))
        })
    }
    async function diagnostic() {
        const bouton = $id('elDiagLancer')
        bouton.disabled = true; bouton.textContent = 'Diagnostic en cours…'
        etapes.replaceChildren(); $id('elDiagFin').hidden = true
        rapport = [`Rapport Elyndra du ${new Date().toLocaleString('fr-FR')}`, `Launcher ${remote.app.getVersion()}`, '']
        pire = 'ok'

        let fin = etape('Ton PC')
        const total = os.totalmem() / Go, libre = os.freemem() / Go
        const cpu = os.cpus()
        fin(total < 6 ? 'attention' : 'ok', `${os.type()} ${os.release()} (${os.arch()}), ${total.toFixed(1)} Go de RAM dont ${libre.toFixed(1)} Go libres`,
            [`Processeur : ${cpu.length ? cpu[0].model.trim() : '?'} (${cpu.length} cœurs)`, `RAM donnée au jeu : ${ConfigManager.getMaxRAM(ConfigManager.getSelectedServer())}`])

        fin = etape('Java')
        const serveur = ConfigManager.getSelectedServer()
        const java = serveur ? ConfigManager.getJavaExecutable(serveur) : null
        if(java && fs.existsSync(java)) fin('ok', 'Java est installé')
        else if(!ConfigManager.getSelectedAccount() && (Elyndra.officiel() || Elyndra.apercu())) fin('ok', 'Fourni par le launcher Minecraft')
        else fin('attention', 'Pas encore installé : le launcher le fera au premier lancement')

        fin = etape('Connexion')
        const lignes = []; let souci = 0
        const essai = async (nom, url) => {
            // Une réponse, quelle qu'elle soit, veut dire que le service est joignable.
            try { const ms = await chrono(() => got.head(url, { timeout: { request: 8000 }, retry: { limit: 0 }, throwHttpErrors: false, headers: { 'User-Agent': 'Elyndra-Launcher' } })); lignes.push(`${nom} : ${ms} ms`) }
            catch(e) { souci++; lignes.push(`${nom} : injoignable (${e.code || e.message})`) }
        }
        await essai('Site d\'Elyndra', Elyndra.SITE + '/launcher.php')
        await essai('Liste des fichiers (GitHub)', REMOTE_DISTRO_URL)
        await essai('Mods (Modrinth)', 'https://api.modrinth.com/')
        const ms = await ping(Elyndra.ADRESSE, 25565)
        if(ms == null) { souci++; lignes.push('Serveur de jeu : injoignable (fermé ou bloqué par un pare-feu)') } else lignes.push(`Serveur de jeu : ${ms} ms`)
        fin(souci ? (souci > 1 ? 'probleme' : 'attention') : 'ok', souci ? `${souci} service${souci > 1 ? 's' : ''} injoignable${souci > 1 ? 's' : ''}` : 'Tout répond', lignes)

        fin = etape('Compte')
        const c = ConfigManager.getSelectedAccount()
        if(!c) fin('attention', 'Aucun compte connecté')
        else {
            const exp = c.expiresAt ? new Date(c.expiresAt) : null
            fin('ok', `${c.displayName} (compte ${c.type === 'microsoft' ? 'Microsoft' : c.type})`,
                [exp && exp > new Date() ? `Connexion valable jusqu'au ${exp.toLocaleString('fr-FR')}` : 'Connexion renouvelée au prochain lancement'])
        }

        fin = etape('Fichiers du jeu')
        try {
            const d = await DistroAPI.getDistribution()
            const s = d.getServerById(serveur) || d.getMainServer()
            let n = 0; const manquants = [], abimes = []
            const voir = mods => { for(const m of mods) {
                n++
                const p = m.getPath(), a = m.rawModule.artifact
                if(!fs.existsSync(p)) manquants.push(m.rawModule.name)
                else if(a.MD5 && a.size && fs.statSync(p).size !== a.size) abimes.push(m.rawModule.name)
                if(m.subModules && m.subModules.length) voir(m.subModules)
            } }
            voir(s.modules)
            const l = [`Modpack ${s.rawServer.version}, ${n} fichiers`, ...manquants.slice(0, 10).map(x => 'Manquant : ' + x), ...abimes.slice(0, 10).map(x => 'À retélécharger : ' + x)]
            if(manquants.length === n) fin('attention', 'Pas encore installé : tout se télécharge au premier lancement', l)
            else if(manquants.length || abimes.length) fin('attention', `${manquants.length + abimes.length} fichier(s) à retélécharger : ce sera fait au prochain lancement`, l)
            else fin('ok', `Les ${n} fichiers sont en place`, l)
        } catch(e) {
            fin('probleme', 'Liste des fichiers introuvable', [e.message])
        }

        // Ce que le mod Elyndra a vu (carte graphique) et décidé au dernier lancement
        fin = etape('Textures HD (Faithful)')
        try {
            const dj = await dossierJeu()
            const r = dj ? TexturesHD.rapport(TexturesHD.lireMode(dj), TexturesHD.lireDetection(dj)) : { detail: 'Dossier du jeu inconnu', lignes: [] }
            fin('ok', r.detail, r.lignes)
        } catch(e) {
            fin('ok', 'Fichiers des textures illisibles', [String(e.message).slice(0, 200)])
        }

        await envoyer()
        $id('elDiagFin').hidden = false
        // Pas de diagnostics en rafale : le bouton revient au bout de 30 secondes.
        let reste = 30
        const attendre = () => {
            if(reste <= 0) { bouton.disabled = false; bouton.textContent = 'Relancer le diagnostic'; return }
            bouton.textContent = `Relancer dans ${reste} s`; reste--; setTimeout(attendre, 1000)
        }
        attendre()
    }
    // Dernier rapport envoyé : relancer dans les 30 minutes le remplace (même code) au lieu d'en créer un autre.
    let dernier = null

    // Le rapport part au site ; l'équipe le retrouve dans le panel (Joueurs > Diagnostics) avec le code.
    async function envoyer() {
        const li = cree('li', 'r-etape en-cours r-code')
        const num = cree('span', 'r-num', etapes.childElementCount + 1)
        const tx = cree('div'); const b = cree('b', null, 'Envoi à l\'équipe'); const det = cree('small', null, 'Envoi du rapport…'); tx.append(b, det)
        const droite = cree('strong'); li.append(num, tx, droite); etapes.append(li)
        const entetes = { 'User-Agent': 'Elyndra-Launcher' }
        // Le laissez-passer du joueur, s'il en a un (jamais le jeton Minecraft)
        const pj = Elyndra.passeJoueurConnu(ConfigManager.getSelectedAccount())
        if(pj) entetes['X-Elyndra-Joueur'] = pj
        try {
            const form = { faire: 'diagnostic', etat: pire, rapport: rapport.join('\n') }
            if(dernier && Date.now() - dernier.t < 29 * 60 * 1000) { form.remplace = dernier.code; form.cle = dernier.cle }
            const r = await got.post(Elyndra.SITE + '/launcher.php', { form, headers: entetes, timeout: { request: 10000 }, retry: { limit: 0 }, throwHttpErrors: false, responseType: 'json' })
            const d = r.body || {}
            if(!d.ok || !/^[A-Z0-9]{4}-[A-Z0-9]{4}$/.test(d.code || '')) throw new Error(d.raison || 'Le site ne répond pas.')
            if(/^[0-9a-f]{32}$/.test(d.cle || '')) dernier = { code: d.code, cle: d.cle, t: Date.now() }
            li.className = 'r-etape ok r-code'; num.textContent = '✓'
            b.textContent = 'Terminé'; det.textContent = 'Code à donner à l\'équipe (sur le Discord d\'Elyndra)'
            const code = cree('button', 'r-le-code', d.code); code.title = 'Copier le code'
            code.onclick = () => { clipboard.writeText(d.code); code.classList.add('copie'); setTimeout(() => code.classList.remove('copie'), 1500) }
            droite.append(code)
            $id('elDiagMot').textContent = 'Clique sur le code pour le copier. Le rapport reste disponible 30 jours.'
        } catch(e) {
            li.className = 'r-etape attention r-code'; num.textContent = '!'
            b.textContent = 'Envoi impossible'; det.textContent = e.message
            $id('elDiagMot').textContent = 'Copie le rapport et colle-le sur le Discord d\'Elyndra, dans le salon d\'aide.'
        }
    }
    $id('elDiagLancer').addEventListener('click', diagnostic)
    $id('elDiagCopier').addEventListener('click', () => {
        clipboard.writeText(rapport.join('\n'))
        const b = $id('elDiagCopier'); b.textContent = 'Rapport copié ✓'; setTimeout(() => { b.textContent = 'Copier le rapport' }, 2500)
    })

    // ---- À chaque ouverture des réglages

    const preparerOrigine = prepareSettings
    prepareSettings = async function(premiere = false) {
        await preparerOrigine(premiere)
        recherche.value = ''; recherche.dispatchEvent(new Event('input'))
        preparerRam()
        choixEcran = ConfigManager.getEcranJeu()
        preparerFenetre()
        marquerComptes()
        preparerTextures()
        licences()
        Elyndra.reglageEquipe()
    }
})()
