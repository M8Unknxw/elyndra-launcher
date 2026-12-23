/**
 * Jouer avec le launcher Minecraft officiel. Solution temporaire, en attendant que Mojang
 * valide la connexion Microsoft du launcher Elyndra.
 *
 * Le launcher Elyndra prépare les fichiers d'Elyndra (mods, réglages, Fabric) dans son propre
 * dossier, puis crée un profil « Elyndra » dans le launcher Minecraft officiel. C'est le launcher
 * officiel qui connecte le joueur à son compte Microsoft et télécharge Minecraft lui-même :
 * aucun identifiant ne passe par Elyndra, et Minecraft n'est pas téléchargé deux fois.
 *
 * Dans le dossier .minecraft, on ne touche qu'à deux choses :
 *   - versions/<version Fabric>/ (la description de Fabric, comme le fait l'installateur Fabric) ;
 *   - l'entrée « elyndra » du fichier des profils. Les autres profils restent tels quels, et une
 *     copie de sécurité du fichier est gardée avant la première écriture (.elyndra-sauvegarde).
 * Si ce fichier est illisible, on n'y écrit pas.
 *
 * Les mods restent dans le dossier du launcher Elyndra : Fabric les charge grâce à la liste
 * elyndra-mods.list, posée dans le dossier de jeu (le launcher officiel lance le jeu depuis ce
 * dossier, d'où un chemin court, sans espace, dans les arguments Java).
 */
const ElyndraOfficiel = (() => {
    const fs = require('fs-extra')
    const path = require('path')
    const os = require('os')
    const { execFile, spawn } = require('child_process')
    const { nativeImage } = require('electron')
    const { fileURLToPath } = require('url')
    const { DistributionIndexProcessor: Index, downloadQueue: telecharger } = require('helios-core/dl')
    const Constructeur = require('./assets/js/processbuilder')
    const FenetreJeu = require('./assets/js/fenetrejeu')
    const journal = require('helios-core').LoggerUtil.getLogger('LauncherMinecraft')

    const ID_PROFIL = 'elyndra'
    const LISTE_MODS = 'elyndra-mods.list'
    const FICHIERS_PROFILS = ['launcher_profiles.json', 'launcher_profiles_microsoft_store.json']
    // Le launcher Minecraft du Microsoft Store / de l'application Xbox
    const PAQUET_STORE = 'Microsoft.4297127D64EC6_8wekyb3d8bbwe'

    function erreur(titre, texte) { const e = new Error(texte); e.titre = titre; e.texte = texte; return e }
    const IMPOSSIBLE = erreur('Profil impossible à créer', 'Le fichier des profils du launcher Minecraft est illisible. Ouvre le launcher Minecraft une fois, ferme-le, puis réessaie.')

    function compte() { try { return ConfigManager.getSelectedAccount() } catch(e) { return null } }

    /** Sans compte Microsoft dans le launcher Elyndra, le bouton Jouer passe par le launcher Minecraft. */
    function actif() { return compte() == null }

    function dossierMinecraft() {
        if(process.platform === 'win32') return path.join(process.env.APPDATA || path.join(os.homedir(), 'AppData', 'Roaming'), '.minecraft')
        if(process.platform === 'darwin') return path.join(os.homedir(), 'Library', 'Application Support', 'minecraft')
        return path.join(os.homedir(), '.minecraft')
    }

    // Lance une commande sans fenêtre ; rend sa sortie, ou '' si elle échoue.
    function sortie(cmd, args, delai = 8000) {
        return new Promise(fin => execFile(cmd, args, { windowsHide: true, timeout: delai }, (err, out) => fin(err ? '' : String(out || ''))))
    }

    // Démarre un programme détaché ; rend vrai s'il a pu démarrer.
    function demarrer(cmd, args = []) {
        return new Promise(fin => {
            try {
                const p = spawn(cmd, args, { detached: true, stdio: 'ignore', windowsHide: false })
                p.once('error', () => fin(false))
                p.once('spawn', () => { p.unref(); fin(true) })
            } catch(e) { fin(false) }
        })
    }

    async function launcherOuvert() {
        if(process.platform !== 'win32') return false
        const liste = await sortie('tasklist', ['/FO', 'CSV', '/NH'])
        return /"(MinecraftLauncher|Minecraft)\.exe"/i.test(liste)
    }

    async function ouvrirLauncher() {
        try {
            if(process.platform === 'win32') {
                // Launcher téléchargé sur minecraft.net
                const bases = [process.env['ProgramFiles(x86)'], process.env.ProgramFiles, process.env.LOCALAPPDATA && path.join(process.env.LOCALAPPDATA, 'Programs')]
                for(const b of bases.filter(Boolean)) {
                    const exe = path.join(b, 'Minecraft Launcher', 'MinecraftLauncher.exe')
                    if(await fs.pathExists(exe) && await demarrer(exe)) return true
                }
                // Launcher du Microsoft Store / de l'application Xbox
                const id = (await sortie('powershell.exe', ['-NoProfile', '-NonInteractive', '-Command',
                    `(Get-StartApps | Where-Object { $_.AppID -like '${PAQUET_STORE}!*' } | Select-Object -First 1 -ExpandProperty AppID)`])).trim()
                if(new RegExp('^' + PAQUET_STORE.replace(/\./g, '\\.') + '![A-Za-z0-9.]+$').test(id)) return await demarrer('explorer.exe', ['shell:AppsFolder\\' + id])
                return false
            }
            if(process.platform === 'darwin') {
                return await new Promise(fin => execFile('open', ['-a', 'Minecraft'], err => fin(!err)))
            }
            return await demarrer('minecraft-launcher')
        } catch(e) {
            journal.warn('Ouverture du launcher Minecraft impossible', e)
            return false
        }
    }

    // Écriture sans risque de fichier à moitié écrit : un fichier à côté, puis on le met à la place.
    async function ecrire(fichier, texte) {
        const tmp = fichier + '.elyndra-tmp'
        await fs.writeFile(tmp, texte, 'utf8')
        await fs.rename(tmp, fichier)
    }

    function icone() {
        try {
            const im = nativeImage.createFromPath(fileURLToPath(new URL('assets/images/SealCircle.png', document.baseURI)))
            if(!im.isEmpty()) return im.resize({ width: 128, height: 128, quality: 'best' }).toDataURL()
        } catch(e) { /* icône par défaut */ }
        return 'Crafting_Table'
    }

    async function ajouterProfil(fichier, profil) {
        let brut
        try { brut = await fs.readFile(fichier, 'utf8') } catch(e) { return false }
        let donnees
        try { donnees = JSON.parse(brut) } catch(e) {
            journal.warn('Fichier des profils illisible, on n\'y touche pas :', fichier)
            return false
        }
        if(donnees == null || typeof donnees !== 'object' || Array.isArray(donnees)) return false
        const sauvegarde = fichier + '.elyndra-sauvegarde'
        if(!await fs.pathExists(sauvegarde)) await fs.writeFile(sauvegarde, brut, 'utf8')
        if(donnees.profiles == null || typeof donnees.profiles !== 'object' || Array.isArray(donnees.profiles)) donnees.profiles = {}
        const ancien = donnees.profiles[ID_PROFIL] && typeof donnees.profiles[ID_PROFIL] === 'object' ? donnees.profiles[ID_PROFIL] : {}
        const maintenant = new Date().toISOString()
        // On garde ce que le joueur a ajouté lui-même à ce profil dans le launcher officiel.
        donnees.profiles[ID_PROFIL] = { ...ancien, ...profil, created: ancien.created || maintenant, lastUsed: maintenant }
        await ecrire(fichier, JSON.stringify(donnees, null, 2))
        return true
    }

    function memoire(v, defaut) { return typeof v === 'string' && /^\d{3,6}M$|^\d{1,3}G$/.test(v) ? v : defaut }

    async function verifier(index) {
        return Object.values(await index.validate(async () => {})).flat()
    }

    /**
     * Prépare tout et ouvre le launcher Minecraft.
     * @param {(texte: string, pourcent?: number) => void} etape
     * @returns {Promise<{ouvert: boolean}>}
     */
    async function preparer(etape) {
        const mc = dossierMinecraft()
        const trouves = FICHIERS_PROFILS.map(f => path.join(mc, f)).filter(f => fs.existsSync(f))
        if(!trouves.length) throw erreur('Launcher Minecraft introuvable',
            'Installe le launcher Minecraft (sur minecraft.net ou dans le Microsoft Store), ouvre-le une fois et connecte-toi à ton compte, puis reviens cliquer sur Jouer.')
        // Avant de télécharger quoi que ce soit : au moins un fichier des profils lisible
        const fichiers = []
        for(const f of trouves) { try { JSON.parse(await fs.readFile(f, 'utf8')); fichiers.push(f) } catch(e) { journal.warn('Fichier des profils illisible :', f) } }
        if(!fichiers.length) throw IMPOSSIBLE
        if(await launcherOuvert()) throw erreur('Ferme le launcher Minecraft',
            'Le launcher Minecraft est déjà ouvert. Ferme-le, puis clique de nouveau sur Jouer : il se rouvrira tout seul avec le profil Elyndra.')

        etape('Chargement du serveur…')
        const distro = await DistroAPI.refreshDistributionOrFallback()
        if(distro == null) throw erreur('Serveur indisponible', 'Impossible de charger la liste des fichiers d\'Elyndra. Vérifie ta connexion internet et réessaie.')
        onDistroRefresh(distro)
        const serv = distro.getServerById(ConfigManager.getSelectedServer())
        if(serv == null) throw erreur('Serveur indisponible', 'Le serveur Elyndra est introuvable dans la liste. Réessaie dans un instant.')
        const sid = serv.rawServer.id

        // Seulement les fichiers d'Elyndra : Minecraft lui-même, c'est le launcher officiel qui s'en charge.
        etape('Vérification des fichiers d\'Elyndra…', 0)
        const index = new Index(ConfigManager.getCommonDirectory(), distro, sid)
        let manquants = await verifier(index)
        if(manquants.length) {
            const total = manquants.reduce((s, a) => s + (a.size || 0), 0) || 1
            etape('Téléchargement des fichiers d\'Elyndra…')
            setDownloadPercentage(0)
            await telecharger(manquants, recu => setDownloadPercentage(Math.min(100, Math.trunc(recu / total * 100))))
            setDownloadPercentage(100)
            try { remote.getCurrentWindow().setProgressBar(-1) } catch(e) { /* rien */ }
            manquants = await verifier(index)
            if(manquants.length) throw erreur('Fichiers abîmés', 'Certains fichiers d\'Elyndra n\'ont pas pu être téléchargés correctement. Réessaie dans un instant.')
        }

        etape('Préparation du profil Elyndra…', 100)
        const version = await index.loadModLoaderVersionJson()
        const id = String(version && version.id || '')
        if(!/^[A-Za-z0-9._-]{1,80}$/.test(id) || id.includes('..')) throw erreur('Fichiers abîmés', 'La version de Fabric est invalide. Réessaie dans un instant.')

        // Les mods activés, chargés par Fabric depuis le dossier du launcher Elyndra
        const jeu = path.join(ConfigManager.getInstanceDirectory(), sid)
        await fs.ensureDir(jeu)
        const cfg = ConfigManager.getModConfiguration(sid)
        const mods = new Constructeur(serv, null, null, null, null).resolveModConfiguration(cfg && cfg.mods ? cfg.mods : {}, serv.modules).fMods
        await ecrire(path.join(jeu, LISTE_MODS), mods.map(m => m.getPath()).join('\n'))

        // La taille de la fenêtre et le plein écran : le launcher officiel ne connaît pas nos réglages, Minecraft les lit ici.
        const largeur = ConfigManager.getGameWidth(), hauteur = ConfigManager.getGameHeight()
        try { FenetreJeu.appliquer(jeu, largeur, hauteur, ConfigManager.getFullscreen()) } catch(e) { journal.warn('Réglages de la fenêtre du jeu', e) }
        const taille = FenetreJeu.taille(largeur, hauteur)

        // La version Fabric, comme l'installe l'installateur Fabric (description + fichier .jar vide)
        const dv = path.join(mc, 'versions', id)
        await fs.ensureDir(dv)
        await ecrire(path.join(dv, id + '.json'), JSON.stringify(version, null, 2))
        if(!await fs.pathExists(path.join(dv, id + '.jar'))) await fs.writeFile(path.join(dv, id + '.jar'), '')

        const jvm = (ConfigManager.getJVMOptions(sid) || []).filter(a => typeof a === 'string' && /^-[A-Za-z0-9:+\-._=]+$/.test(a))
        const profil = {
            name: 'Elyndra',
            type: 'custom',
            lastVersionId: id,
            gameDir: jeu,
            resolution: taille.largeur ? { width: taille.largeur, height: taille.hauteur } : undefined,
            icon: icone(),
            javaArgs: [`-Xmx${memoire(ConfigManager.getMaxRAM(sid), '4G')}`, `-Xms${memoire(ConfigManager.getMinRAM(sid), '2G')}`, ...jvm, `-Dfabric.addMods=@${LISTE_MODS}`].join(' ')
        }
        let ecrits = 0
        for(const f of fichiers) if(await ajouterProfil(f, profil)) ecrits++
        if(!ecrits) throw IMPOSSIBLE
        journal.info(`Profil Elyndra prêt (${id}, ${mods.length} mods) dans ${ecrits} fichier(s).`)

        etape('Ouverture du launcher Minecraft…')
        Elyndra.suivreJeu(jeu)
        return { ouvert: await ouvrirLauncher() }
    }

    let enCours = false

    async function jouer() {
        if(enCours) return
        enCours = true
        toggleLaunchArea(true)
        setLaunchPercentage(0, 100)
        try {
            const r = await preparer((texte, p) => { setLaunchDetails(texte); if(p != null) setLaunchPercentage(p, 100) })
            const choisir = 'choisis l\'installation <b>Elyndra</b> à côté du bouton Jouer, puis clique sur <b>Jouer</b>.'
            setOverlayContent(
                r.ouvert ? 'Le launcher Minecraft s\'ouvre' : 'Profil Elyndra prêt',
                (r.ouvert ? 'Dans le launcher Minecraft, ' + choisir : 'Ouvre le launcher Minecraft, ' + choisir)
                    + '<br><br>La première fois, il télécharge Minecraft 26.2 et peut afficher un avertissement sur les mods : c\'est normal, confirme.'
                    + '<br><br>Tu reviens ici pour les mises à jour : clique sur Jouer avant chaque partie, le launcher Elyndra remet les fichiers à jour.',
                'Compris'
            )
            setOverlayHandler(null)
            toggleOverlay(true)
            toggleLaunchArea(false)
        } catch(e) {
            journal.error('Préparation pour le launcher Minecraft impossible', e)
            showLaunchFailure(e.titre || 'Préparation impossible', e.texte || 'Une erreur est survenue. Vérifie ta connexion internet et réessaie ; si ça continue, fais un diagnostic dans les Paramètres.')
        } finally {
            enCours = false
        }
    }

    return { actif, jouer, dossierMinecraft, _preparer: preparer }
})()
