/**
 * Essai : le launcher ouvre lui-même le vrai Minecraft avec un compte (action « Connexion et lancement »).
 * Le compte est inventé : il sert à vérifier le téléchargement, Java, les mods et la ligne de commande.
 * Aucun serveur ne l'accepterait, et rien de ce fichier ne part dans l'installateur.
 */
const { _electron: electron } = require('playwright-core')
const fs = require('fs'), path = require('path'), os = require('os')

const win = process.platform === 'win32'
const base = win ? process.env.APPDATA : path.join(os.homedir(), '.config')
const donnees = path.join(win ? process.env.APPDATA : os.homedir(), '.elyndra')
const config = path.join(base, 'Elyndra', 'config.json')
const JETONS = ['ESSAI-JETON-MINECRAFT', 'ESSAI-JETON-MICROSOFT', 'ESSAI-JETON-RAFRAICHIR', 'essai-laissez-passer']
const u = '00000000-0000-4000-8000-000000000950', plusTard = Date.now() + 86400000
const attendre = ms => new Promise(r => setTimeout(r, ms))
const journal = () => {
    const trouve = []
    const voir = (d, n) => { if(n > 4 || !fs.existsSync(d)) return; for(const e of fs.readdirSync(d, { withFileTypes: true })) { const p = path.join(d, e.name); if(e.isDirectory()) voir(p, n + 1); else if(e.name === 'latest.log') trouve.push(p) } }
    voir(path.join(donnees, 'instances'), 0)
    return trouve.length ? fs.readFileSync(trouve[0], 'utf8') : ''
}

;(async () => {
    fs.mkdirSync(path.dirname(config), { recursive: true })
    fs.writeFileSync(config, JSON.stringify({ elyndra: { passe: `${u}.${Math.floor(plusTard / 1000)}.${JETONS[3]}`, pseudo: 'EssaiElyndra', equipe: true }, selectedAccount: u, authenticationDatabase: { [u]: { type: 'microsoft', accessToken: JETONS[0], username: 'EssaiElyndra', uuid: u, displayName: 'EssaiElyndra', expiresAt: plusTard, microsoft: { access_token: JETONS[1], refresh_token: JETONS[2], expires_at: plusTard } } } }))
    // Un faux site, pour l'ouverture : fermé d'abord (« Préparer le jeu »), puis ouvert (« Jouer »).
    let ouvert = false
    require('http').createServer((q, r) => { r.setHeader('Content-Type', 'application/json'); r.end(q.method === 'POST' ? '{"ok":false}' : JSON.stringify({ ok: true, actus: [], noel: 0, equipe: false, ouverture: { a: 1798304400, reste: ouvert ? 0 : 5000, ouvert } })) }).listen(8199, '127.0.0.1')
    const app = await electron.launch({ executablePath: require('electron'), args: ['.', '--no-sandbox'], env: { ...process.env, ELECTRON_IS_DEV: '1', ELYNDRA_SITE: 'http://127.0.0.1:8199' } })
    const w = await app.firstWindow()
    const sorties = []
    w.on('console', m => { const t = m.text(); sorties.push(t); if(/error|Launch|Java|Exited/i.test(t)) console.log('[launcher]', t.slice(0, 400)) })
    w.on('pageerror', e => console.log('[erreur]', e.message))
    await attendre(12000)
    const js = c => app.evaluate(({ BrowserWindow }, x) => BrowserWindow.getAllWindows()[0].webContents.executeJavaScript(x), c)
    console.log('coffre :', await app.evaluate(({ safeStorage }) => safeStorage.isEncryptionAvailable()))
    await js('ConfigManager.save()')
    const disque = fs.readFileSync(config, 'utf8')
    const enClair = JETONS.filter(j => disque.includes(j)).length
    console.log('jetons en clair sur le disque :', enClair, '| comptes gardés :', Object.keys(JSON.parse(disque).authenticationDatabase).length)
    console.log('compte :', await js('(ConfigManager.getSelectedAccount()||{}).displayName'))
    if(!win) await js('ConfigManager.setFermerApresLancement(true)')
    const bouton = () => js('document.getElementById(\'launch_button\').textContent')
    console.log('avant l\'ouverture, le bouton dit :', await bouton())
    await js('document.getElementById(\'launch_button\').click()')
    let prepare = false
    for(let i = 0; i < 200 && !prepare; i++) {
        await attendre(3000)
        const v = await js('getComputedStyle(document.getElementById(\'overlayContainer\')).display!==\'none\'?document.getElementById(\'overlayTitle\').innerText:\'\'').catch(() => '')
        if(v) { console.log('[fenêtre]', v); await js('document.getElementById(\'overlayAcknowledge\').click()').catch(() => 0) }
        prepare = await bouton() === 'Jeu prêt'
    }
    await attendre(10000)
    console.log('préparé :', prepare ? 'oui' : 'NON', '| jeu lancé avant l\'heure :', journal() || sorties.some(s => s.includes('Launch Arguments')) ? 'OUI' : 'non')
    if(!prepare || journal() || sorties.some(s => s.includes('Launch Arguments'))) { await w.screenshot({ path: 'essai-launcher.png' }).catch(() => 0); console.log('=== RATÉ : la porte'); process.exit(1) }
    ouvert = true
    await js('Elyndra.charger(); 1'); await attendre(2500)
    console.log('à l\'ouverture, le bouton dit :', await bouton())
    await js('document.getElementById(\'launch_button\').click()')
    let bon = false, sansCarte = false, dernier = ''
    for(let i = 0; i < 200 && !bon; i++) {
        await attendre(4000)
        const e = await js('({t:document.getElementById(\'launch_details_text\')?.innerText||\'\',p:document.getElementById(\'launch_progress_label\')?.innerText||\'\',v:getComputedStyle(document.getElementById(\'overlayContainer\')).display!==\'none\'?document.getElementById(\'overlayTitle\').innerText+\' / \'+document.getElementById(\'overlayDesc\').innerText:\'\'})').catch(() => null)
        if(e) {
            const l = JSON.stringify(e); if(l !== dernier && (i % 5 === 0 || e.v)) console.log(i * 4 + ' s', l); dernier = l
            if(e.v) await js('document.getElementById(\'overlayAcknowledge\').click()').catch(() => 0)
        }
        bon = /Sound engine started|Created: .*atlas/.test(journal())
        // Les machines Windows de GitHub n'ont pas de carte graphique : le jeu ne peut pas aller plus loin que sa fenêtre.
        if(!bon && win && /Driver does not support OpenGL/.test(journal())) { sansCarte = true; break }
        if(!bon && sorties.some(s => /Exited with code|Failed to locate library/.test(s))) break
    }
    await attendre(8000)
    const l = journal()
    console.log('--- journal du jeu\n' + l.split('\n').slice(0, 25).join('\n').slice(0, 4000) + '\n…\n' + l.split('\n').slice(-25).join('\n').slice(-4000))
    console.log('utilisateur du jeu :', (l.match(/Setting user: .*/) || ['?'])[0], '| Fabric :', (l.match(/Loading Minecraft .*/) || ['?'])[0])
    const args = sorties.find(s => s.includes('Launch Arguments')) || ''
    console.log('jeton dans le journal du launcher :', args.includes(JETONS[0]) ? 'OUI' : 'non', '| arguments non remplis :', (args.match(/\$\{[a-z_]+\}/g) || []).join(' ') || 'aucun')
    await w.screenshot({ path: 'essai-launcher.png' }).catch(() => 0)
    if(bon) {
        // « Fermer le launcher quand le jeu s'ouvre » : le launcher est parti, le jeu continue.
        const { execFileSync } = require('child_process')
        const la = m => { try { return execFileSync('pgrep', ['-fc', m]).toString().trim() !== '0' } catch(_e) { return false } }
        await attendre(15000)
        const seul = la('KnotClient'), parti = !la('type=renderer')
        console.log('launcher fermé tout seul :', parti ? 'oui' : 'NON', '| jeu toujours ouvert :', seul ? 'oui' : 'NON')
        bon = seul && parti
    }
    console.log(bon ? '=== BON : le jeu est ouvert' : sansCarte ? '=== BON jusqu\'à la fenêtre (pas de carte graphique ici)' : '=== PAS OUVERT')
    await app.close().catch(() => 0)
    process.exit((bon || sansCarte) && !enClair && !args.includes(JETONS[0]) ? 0 : 1)
})().catch(e => { console.log('ERREUR', e); process.exit(1) })
