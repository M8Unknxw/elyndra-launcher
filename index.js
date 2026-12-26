const remoteMain = require('@electron/remote/main')
remoteMain.initialize()

// Requirements
const { app, BrowserWindow, ipcMain, Menu, screen, session, shell } = require('electron')
const autoUpdater                       = require('electron-updater').autoUpdater
const ejse                              = require('ejs-electron')
const fs                                = require('fs')
const isDev                             = require('./app/assets/js/isdev')
const path                              = require('path')
const semver                            = require('semver')
const { fileURLToPath, pathToFileURL }  = require('url')
const { AZURE_CLIENT_ID, MSFT_OPCODE, MSFT_REPLY_TYPE, MSFT_ERROR, SHELL_OPCODE } = require('./app/assets/js/ipcconstants')
const LangLoader                        = require('./app/assets/js/langloader')
const ConnexionMicrosoft                = require('./app/assets/js/connexionmicrosoft')

// Elyndra : le launcher installé refuse les options qui ouvrent une console dedans (n'importe quel programme pourrait y lire le compte),
// et n'accepte jamais un faux certificat, même si une variable de Windows le demande.
if(app.isPackaged && ['remote-debugging-port', 'remote-debugging-pipe', 'inspect', 'inspect-brk', 'inspect-port', 'inspect-wait'].some(o => app.commandLine.hasSwitch(o))) process.exit(1)
delete process.env.NODE_TLS_REJECT_UNAUTHORIZED

// Setup Lang
LangLoader.setupLanguage()

// Setup auto updater.
// Elyndra : les écouteurs ne sont posés qu'une fois (la fenêtre peut se recharger), et parlent
// toujours à la dernière fenêtre. Le fichier téléchargé est vérifié par electron-updater
// (empreinte sha512 de latest.yml, publié avec la version sur GitHub).
let fenetreMaj = null
let ecouteMaj = false
function envoyerMaj(...args) {
    try { if(fenetreMaj && !fenetreMaj.isDestroyed()) fenetreMaj.send('autoUpdateNotification', ...args) } catch(_e) { /* fenêtre fermée */ }
}
function initAutoUpdater(event, data) {
    fenetreMaj = event.sender

    if(data){
        autoUpdater.allowPrerelease = true
    } else {
        // Defaults to true if application version contains prerelease components (e.g. 0.12.1-alpha.1)
        // autoUpdater.allowPrerelease = true
    }
    
    if(isDev){
        autoUpdater.autoInstallOnAppQuit = false
        autoUpdater.updateConfigPath = path.join(__dirname, 'dev-app-update.yml')
    }
    if(process.platform === 'darwin'){
        autoUpdater.autoDownload = false
    }
    if(ecouteMaj) return
    ecouteMaj = true
    autoUpdater.on('update-available', (info) => envoyerMaj('update-available', info))
    autoUpdater.on('download-progress', (p) => envoyerMaj('download-progress', { percent: p.percent, transferred: p.transferred, total: p.total }))
    autoUpdater.on('update-downloaded', (info) => envoyerMaj('update-downloaded', info))
    autoUpdater.on('update-not-available', (info) => envoyerMaj('update-not-available', info))
    autoUpdater.on('checking-for-update', () => envoyerMaj('checking-for-update'))
    autoUpdater.on('error', (err) => envoyerMaj('realerror', err))
}

// Open channel to listen for update actions.
ipcMain.on('autoUpdateAction', (event, arg, data) => {
    switch(arg){
        case 'initAutoUpdater':
            console.log('Initializing auto updater.')
            initAutoUpdater(event, data)
            event.sender.send('autoUpdateNotification', 'ready')
            break
        case 'checkForUpdate':
            autoUpdater.checkForUpdates()
                .catch(err => {
                    event.sender.send('autoUpdateNotification', 'realerror', err)
                })
            break
        case 'allowPrereleaseChange':
            if(!data){
                const preRelComp = semver.prerelease(app.getVersion())
                if(preRelComp != null && preRelComp.length > 0){
                    autoUpdater.allowPrerelease = true
                } else {
                    autoUpdater.allowPrerelease = data
                }
            } else {
                autoUpdater.allowPrerelease = data
            }
            break
        case 'installUpdateNow':
            // Elyndra : installation sans fenêtre d'installation, puis le launcher se relance tout seul.
            autoUpdater.quitAndInstall(true, true)
            break
        default:
            console.log('Unknown argument', arg)
            break
    }
})
// Redirect distribution index event from preloader to renderer.
ipcMain.on('distributionIndexDone', (event, res) => {
    event.sender.send('distributionIndexDone', res)
})

// Handle trash item.
ipcMain.handle(SHELL_OPCODE.TRASH_ITEM, async (event, ...args) => {
    try {
        await shell.trashItem(args[0])
        return {
            result: true
        }
    } catch(error) {
        return {
            result: false,
            error: error
        }
    }
})

// Elyndra : la carte graphique dessine le launcher (Helios la coupait) : la neige ne coûte presque rien au processeur.
// Si un pilote la fait planter, on s'en passe au prochain démarrage, et on réessaie à la version suivante du launcher.
const SANS_CARTE = path.join(app.getPath('userData'), 'sans-carte-graphique')
try { if(fs.readFileSync(SANS_CARTE, 'utf8').trim() === app.getVersion()) app.disableHardwareAcceleration() } catch(_e) { /* pas de souci connu */ }
let chutesCarte = 0
app.on('child-process-gone', (_e, d) => {
    if(d.type !== 'GPU' || !['crashed', 'abnormal-exit', 'launch-failed', 'integrity-failure', 'oom'].includes(d.reason) || ++chutesCarte < 2) return
    try { fs.writeFileSync(SANS_CARTE, app.getVersion()) } catch(_x) { /* tant pis */ }
})


// Connexion Microsoft : dans le navigateur du joueur (voir connexionmicrosoft.js)
const RAISONS = { annule: MSFT_ERROR.NOT_FINISHED, temps: 'ELYNDRA_TEMPS', navigateur: 'ELYNDRA_NAVIGATEUR' }
ipcMain.on(MSFT_OPCODE.OPEN_LOGIN, async (ipcEvent, vueReussite, vueRetour, noel) => {
    if(!AZURE_CLIENT_ID) {
        ipcEvent.reply(MSFT_OPCODE.REPLY_LOGIN, MSFT_REPLY_TYPE.ERROR, 'ELYNDRA_PAS_PRET', vueRetour)
        return
    }
    try {
        const r = await ConnexionMicrosoft.connecter(AZURE_CLIENT_ID, adresse => shell.openExternal(adresse), { noel })
        revenirDevant()
        ipcEvent.reply(MSFT_OPCODE.REPLY_LOGIN, MSFT_REPLY_TYPE.SUCCESS, r, vueReussite, vueRetour)
    } catch(e) {
        // Une nouvelle connexion a pris la place de celle-ci : c'est elle qui répondra.
        if(e.raison === 'remplacee') return
        revenirDevant()
        ipcEvent.reply(MSFT_OPCODE.REPLY_LOGIN, MSFT_REPLY_TYPE.ERROR, RAISONS[e.raison] || 'ELYNDRA_ERREUR', vueRetour)
    }
})
ipcMain.on('elyndra-connexion-rouvrir', () => ConnexionMicrosoft.rouvrir())
ipcMain.on('elyndra-connexion-annuler', () => ConnexionMicrosoft.annuler())

// Remet le launcher devant le navigateur. Windows refuse parfois : l'icône clignote alors dans la barre des tâches.
function revenirDevant() {
    if(!win || win.isDestroyed()) return
    if(win.isMinimized()) win.restore()
    win.show()
    win.setAlwaysOnTop(true)
    win.focus()
    win.setAlwaysOnTop(false)
    if(!win.isFocused()) { win.flashFrame(true); win.once('focus', () => win.flashFrame(false)) }
}

// ---- Sécurité de la fenêtre
// Elle a accès à l'ordinateur (Node.js) : elle ne montre que app.ejs, ne va nulle part ailleurs, n'ouvre aucune autre
// fenêtre, et ne charge que les fichiers du launcher et les images du site.
const PAGE = pathToFileURL(path.join(__dirname, 'app', 'app.ejs')).toString()
const SITE = new URL((isDev && process.env.ELYNDRA_SITE) || 'https://elyndra.strator.gg').origin
function permise(adresse) {
    try {
        const u = new URL(adresse)
        // Seulement les fichiers du dossier « app » : ejs-electron exécute tout fichier .ejs qu'on lui demande.
        if(u.protocol === 'file:') return u.host === '' && path.resolve(fileURLToPath(u)).toLowerCase().startsWith((path.join(__dirname, 'app') + path.sep).toLowerCase())
        return ['data:', 'blob:', 'devtools:'].includes(u.protocol) || u.origin === SITE
    } catch(_e) { return false }
}
app.on('web-contents-created', (_e, contenu) => {
    const refuser = ev => { if(ev.url !== PAGE || !ev.isMainFrame) { console.warn('[Elyndra] Navigation refusée'); ev.preventDefault() } }
    contenu.on('will-navigate', refuser)
    contenu.on('will-frame-navigate', refuser)
    contenu.on('will-redirect', refuser)
    contenu.on('will-attach-webview', ev => ev.preventDefault())
    contenu.setWindowOpenHandler(() => ({ action: 'deny' }))
})
app.on('ready', () => {
    const s = session.defaultSession
    s.setPermissionRequestHandler((_c, _p, repondre) => repondre(false))
    s.setPermissionCheckHandler(() => false)
    s.webRequest.onBeforeRequest((d, suite) => suite({ cancel: !permise(d.url) }))
    s.on('will-download', ev => ev.preventDefault())
})

// Keep a global reference of the window object, if you don't, the window will
// be closed automatically when the JavaScript object is garbage collected.
let win

ipcMain.on('elyndra-relancer', () => {
    app.relaunch()
    app.exit(0)
})

function createWindow() {

    win = new BrowserWindow({
        width: 1100,
        height: 680,
        useContentSize: true,
        resizable: false,
        maximizable: false,
        icon: getPlatformIcon('SealCircle'),
        frame: false,
        webPreferences: {
            preload: path.join(__dirname, 'app', 'assets', 'js', 'preloader.js'),
            nodeIntegration: true,
            contextIsolation: false,
            // Pas de console (outils de développement) dans le launcher des joueurs : seulement depuis les sources.
            devTools: isDev
        },
        backgroundColor: '#0a0d18'
    })
    remoteMain.enable(win.webContents)

    const data = {
        bkid: Math.floor((Math.random() * fs.readdirSync(path.join(__dirname, 'app', 'assets', 'images', 'backgrounds')).length)),
        site: SITE,
        lang: (str, placeHolders) => LangLoader.queryEJS(str, placeHolders)
    }
    Object.entries(data).forEach(([key, val]) => ejse.data(key, val))

    win.loadURL(PAGE)

    /*win.once('ready-to-show', () => {
        win.show()
    })*/

    win.removeMenu()

    win.resizable = false

    // Fenêtre réduite : le décor s'arrête (elyndra-noel.js)
    win.on('minimize', () => win && win.webContents.send('elyndra-reduite', true))
    win.on('restore', () => win && win.webContents.send('elyndra-reduite', false))

    win.on('closed', () => {
        win = null
    })
}

function createMenu() {
    
    if(process.platform === 'darwin') {

        // Extend default included application menu to continue support for quit keyboard shortcut
        let applicationSubMenu = {
            label: 'Application',
            submenu: [{
                label: 'About Application',
                selector: 'orderFrontStandardAboutPanel:'
            }, {
                type: 'separator'
            }, {
                label: 'Quit',
                accelerator: 'Command+Q',
                click: () => {
                    app.quit()
                }
            }]
        }

        // New edit menu adds support for text-editing keyboard shortcuts
        let editSubMenu = {
            label: 'Edit',
            submenu: [{
                label: 'Undo',
                accelerator: 'CmdOrCtrl+Z',
                selector: 'undo:'
            }, {
                label: 'Redo',
                accelerator: 'Shift+CmdOrCtrl+Z',
                selector: 'redo:'
            }, {
                type: 'separator'
            }, {
                label: 'Cut',
                accelerator: 'CmdOrCtrl+X',
                selector: 'cut:'
            }, {
                label: 'Copy',
                accelerator: 'CmdOrCtrl+C',
                selector: 'copy:'
            }, {
                label: 'Paste',
                accelerator: 'CmdOrCtrl+V',
                selector: 'paste:'
            }, {
                label: 'Select All',
                accelerator: 'CmdOrCtrl+A',
                selector: 'selectAll:'
            }]
        }

        // Bundle submenus into a single template and build a menu object with it
        let menuTemplate = [applicationSubMenu, editSubMenu]
        let menuObject = Menu.buildFromTemplate(menuTemplate)

        // Assign it to the application
        Menu.setApplicationMenu(menuObject)

    }

}

function getPlatformIcon(filename){
    let ext
    switch(process.platform) {
        case 'win32':
            ext = 'ico'
            break
        case 'darwin':
        case 'linux':
        default:
            ext = 'png'
            break
    }

    return path.join(__dirname, 'app', 'assets', 'images', `${filename}.${ext}`)
}

app.on('ready', createWindow)
// Un écran branché, débranché ou réglé autrement : les Paramètres se mettent à jour (elyndra-reglages.js)
app.on('ready', () => {
    for(const quoi of ['display-added', 'display-removed', 'display-metrics-changed']) screen.on(quoi, () => { if(win) win.webContents.send('elyndra-ecrans') })
})
app.on('ready', createMenu)

app.on('window-all-closed', () => {
    // On macOS it is common for applications and their menu bar
    // to stay active until the user quits explicitly with Cmd + Q
    if (process.platform !== 'darwin') {
        app.quit()
    }
})

app.on('activate', () => {
    // On macOS it's common to re-create a window in the app when the
    // dock icon is clicked and there are no other windows open.
    if (win === null) {
        createWindow()
    }
})
