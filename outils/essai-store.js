/**
 * Essai du paquet Microsoft Store (action « Essai Microsoft Store ») : le launcher installé est ouvert comme
 * depuis le menu Démarrer, puis piloté de l'extérieur. Compte inventé, rien ne part chez Microsoft.
 */
const { chromium } = require('playwright-core')
const { execFileSync } = require('child_process')
const fs = require('fs'), path = require('path'), http = require('http')

const attendre = ms => new Promise(r => setTimeout(r, ms))
const ps = c => execFileSync('pwsh', ['-NoProfile', '-Command', c], { encoding: 'utf8' }).trim()
const FAMILLE = ps('(Get-AppxPackage Elyndra.Launcher.Essai).PackageFamilyName')
const VRAI = process.env.APPDATA, PAQUET = path.join(process.env.LOCALAPPDATA, 'Packages', FAMILLE, 'LocalCache', 'Roaming')
const u = '00000000-0000-4000-8000-000000000950', plusTard = Date.now() + 86400000
let mauvais = 0
const dire = (n, x, bon) => { if(bon === false) mauvais++; console.log(bon === undefined ? 'INFO   ' : bon ? 'BON    ' : 'MAUVAIS', n, '→', typeof x === 'string' ? x : JSON.stringify(x)) }
const existe = (d, ...p) => fs.existsSync(path.join(d, ...p))

const OUVRIR = `
Add-Type -TypeDefinition @"
using System; using System.Runtime.InteropServices;
[ComImport, Guid("2e941141-7f97-4756-ba1d-9decde894a3d"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
public interface IAct { [PreserveSig] int ActivateApplication([MarshalAs(UnmanagedType.LPWStr)] string id, [MarshalAs(UnmanagedType.LPWStr)] string args, int options, out uint pid); }
[ComImport, Guid("45BA127D-10A8-46EA-8AB7-56EA9078943C")] public class Act {}
public static class Ouvre { public static string Go(string id, string a) { uint p; int h = ((IAct)new Act()).ActivateApplication(id, a, 0, out p); return h.ToString("X") + " " + p; } }
"@
[Ouvre]::Go('${FAMILLE}!Elyndra', '--remote-debugging-port=9333')`

async function ouvrir(){
    console.log('ouverture :', ps(OUVRIR))
    for(let i = 0; i < 40; i++){
        await attendre(1500)
        try {
            const b = await chromium.connectOverCDP('http://127.0.0.1:9333')
            const w = b.contexts()[0]?.pages()[0]
            if(w) {
                await attendre(10000)
                // Le launcher interdit eval : on passe par le protocole de débogage.
                const s = await b.contexts()[0].newCDPSession(w)
                const js = async c => {
                    const x = await s.send('Runtime.evaluate', { expression: c, awaitPromise: true, returnByValue: true, userGesture: true })
                    if(x.exceptionDetails) throw new Error((x.exceptionDetails.exception?.description || x.exceptionDetails.text).slice(0, 300))
                    return x.result.value
                }
                return { b, w, js }
            }
        } catch(_e) { /* pas encore prêt */ }
    }
    throw new Error('le launcher ne s\'est pas ouvert')
}
const fermer = async (o) => { await o.js('setTimeout(()=>require("@electron/remote").app.quit(),200);0').catch(() => 0); await attendre(1000); await o.b.close().catch(() => 0); await attendre(4000) }

;(async () => {
    // Deux cas : un joueur tout neuf (par défaut), ou un joueur qui a déjà la version .exe (« exe ») :
    // ses réglages et son compte sont alors déjà dans le vrai AppData.
    const exe = process.argv[2] === 'exe'
    const COMPTE = { type: 'microsoft', accessToken: 'ESSAI-JETON-MINECRAFT', username: 'EssaiElyndra', uuid: u, displayName: 'EssaiElyndra', expiresAt: plusTard, microsoft: { access_token: 'ESSAI-JETON-MICROSOFT', refresh_token: 'ESSAI-JETON-RAFRAICHIR', expires_at: plusTard } }
    if(exe) {
        fs.mkdirSync(path.join(VRAI, 'Elyndra'), { recursive: true })
        fs.writeFileSync(path.join(VRAI, 'Elyndra', 'config.json'), JSON.stringify({ selectedAccount: u, authenticationDatabase: { [u]: COMPTE } }))
    }

    let o = await ouvrir(); const js = c => o.js(c)
    await o.w.screenshot({ path: 'store-1.png' })
    dire('version Store reconnue', await js('String(require("@electron/remote").process.windowsStore)'), await js('require("@electron/remote").process.windowsStore === true'))
    dire('version', await js('require("@electron/remote").app.getVersion()'))
    dire('dossier annoncé des réglages', await js('require("@electron/remote").app.getPath("userData")'))
    dire('dossier annoncé du jeu', await js('ConfigManager.getDataDirectory()'))
    if(!exe) await js(`ConfigManager.addMicrosoftAuthAccount('${u}','ESSAI-JETON-MINECRAFT','EssaiElyndra',${plusTard},'ESSAI-JETON-MICROSOFT','ESSAI-JETON-RAFRAICHIR',${plusTard});0`)
    dire(exe ? 'compte de la version .exe repris' : 'compte ajouté', await js('(ConfigManager.getSelectedAccount()||{}).displayName||"aucun"'), await js('(ConfigManager.getSelectedAccount()||{}).displayName') === 'EssaiElyndra')
    dire('coffre du système', await js('String(require("@electron/remote").safeStorage.isEncryptionAvailable())'), await js('require("@electron/remote").safeStorage.isEncryptionAvailable()'))
    await js('ConfigManager.save()'); await attendre(1000)
    const lu = d => { try { return fs.readFileSync(path.join(d, 'Elyndra', 'config.json'), 'utf8') } catch(_e) { return '' } }
    dire('réglages écrits dans le vrai AppData', { la: !!lu(VRAI), chiffre: !lu(VRAI).includes('ESSAI-JETON') }); dire('réglages écrits dans le dossier du paquet', { la: !!lu(PAQUET), chiffre: !lu(PAQUET).includes('ESSAI-JETON') })
    dire('mise à jour par le Store seulement', await js('String(document.getElementById("image_seal_container").hasAttribute("update"))'), await js('!document.getElementById("image_seal_container").hasAttribute("update")'))

    // Retour de connexion Microsoft : le navigateur, hors du paquet, doit joindre le launcher sur ce PC.
    await js('(()=>{window.__a="";const r=require("@electron/remote");r.require(r.app.getAppPath()+"/app/assets/js/connexionmicrosoft").connecter(require("./assets/js/ipcconstants").AZURE_CLIENT_ID,x=>{window.__a=String(x)},{}).then(()=>0,()=>0);return 0})()').catch(e => console.log('connexion', e.message))
    await attendre(3000); const a = await js('window.__a')
    if(a){
        const r = new URL(a), retour = new URL(r.searchParams.get('redirect_uri')); console.log('adresse demandée :', r.host, retour.host)
        const rep = await new Promise(f => http.get({ host: '127.0.0.1', port: retour.port, path: '/?error=access_denied&state=' + r.searchParams.get('state'), headers: { Host: retour.host } }, x => { let t = ''; x.on('data', d => t += d); x.on('end', () => f({ code: x.statusCode, page: /Elyndra/.test(t) })) }).on('error', e => f({ erreur: e.message })))
        dire('retour de connexion reçu', rep, rep.code === 200 && rep.page)
    } else dire('retour de connexion', 'adresse non captée', false)

    // Un programme lancé par le launcher survit-il à sa fermeture ? (le jeu, avec « Fermer le launcher »)
    const pid = await js('(()=>{const c=require("child_process").spawn("ping",["-n","90","127.0.0.1"],{detached:true,stdio:"ignore"});c.unref();return c.pid})()')
    await fermer(o); await attendre(4000)
    let vit = false; try { process.kill(pid, 0); vit = true } catch(_e) { /* arrêté */ }
    dire('le jeu continue si le launcher se ferme', String(vit), vit)

    // Deuxième ouverture : le compte est gardé, puis le jeu.
    o = await ouvrir()
    dire('compte gardé à la réouverture', await js('(ConfigManager.getSelectedAccount()||{}).displayName||"aucun"'), await js('(ConfigManager.getSelectedAccount()||{}).accessToken') === 'ESSAI-JETON-MINECRAFT')
    const sorties = []; o.w.on('console', m => { const t = m.text(); sorties.push(t); if(/error|Launch|Exited|java/i.test(t) && !/Asset Requires|\.jar/.test(t)) console.log('[launcher]', t.slice(0, 300)) })
    await js('document.getElementById("launch_button").click()')
    const journal = () => { for(const d of [VRAI, PAQUET]) { const t = []; const voir = (x, n) => { if(n > 4 || !fs.existsSync(x)) return; for(const e of fs.readdirSync(x, { withFileTypes: true })) { const p = path.join(x, e.name); if(e.isDirectory()) voir(p, n + 1); else if(e.name === 'latest.log') t.push(p) } }; voir(path.join(d, '.elyndra', 'instances'), 0); if(t.length) return { ou: t[0], texte: fs.readFileSync(t[0], 'utf8') } } return { ou: '', texte: '' } }
    let fin = '', vu = false, diag = false
    for(let i = 0; i < 150 && !fin; i++){
        await attendre(4000)
        const e = await js('({t:document.getElementById("launch_details_text")?.innerText||"",p:document.getElementById("launch_progress_label")?.innerText||"",v:getComputedStyle(document.getElementById("overlayContainer")).display!=="none"?document.getElementById("overlayContent")?.innerText||"":""})').catch(() => null)
        if(e && (i % 6 === 0 || e.v)) console.log(i * 4 + ' s', JSON.stringify(e).slice(0, 300))
        if(e && e.v) await js('document.getElementById("overlayAcknowledge").click()').catch(() => 0)
        const l = journal().texte
        if(!vu && e && /bon jeu/.test(e.t)) {
            vu = true
            dire('Java choisi', await js('(()=>{const j=ConfigManager.getJavaExecutable(ConfigManager.getSelectedServer())||"aucun";const x=require("child_process").spawnSync(j.replace(/javaw\.exe$/,"java.exe"),["-version"],{encoding:"utf8"});return j+" | "+String(x.stderr||x.error).split("\\n")[0]+" | JAVA_HOME="+(process.env.JAVA_HOME||"")+" | JAVA_TOOL_OPTIONS="+(process.env.JAVA_TOOL_OPTIONS||"")})()').catch(x => x.message))
        }
        if(vu && !diag) {
            diag = true
            console.log('diagnostic :', await js(`(()=>{
                const cp=require('child_process'),fs=require('fs'),path=require('path'),j=ConfigManager.getJavaExecutable(ConfigManager.getSelectedServer()),n=j.replace(/javaw\\.exe$/,'java.exe'),jeu=path.join(ConfigManager.getInstanceDirectory(),ConfigManager.getSelectedServer()),r=[]
                const e=(nom,x,a,o)=>{const s=cp.spawnSync(x,a,{encoding:'utf8',timeout:20000,...o});r.push(nom+' : code '+s.status+' '+String((s.stderr||'')+(s.stdout||'')+(s.error||'')).split('\\n').filter(l=>/version|java.home|Unrec|Error|error/.test(l)).slice(0,4).join(' / '))}
                const f=['--sun-misc-unsafe-memory-access=allow'],v=['-XshowSettings:properties','-version']
                e('java',n,v);e('java + option',n,[...f,...v]);e('javaw + option',j,[...f,...v]);e('java + option + dossier du jeu',n,[...f,...v],{cwd:jeu});e('javaw + tout',j,[...f,...v],{cwd:jeu,detached:true})
                r.push('dossier du jeu : '+fs.existsSync(jeu)+' '+(fs.existsSync(jeu)?fs.readdirSync(jeu).join(','):''))
                r.push('release : '+(()=>{try{return fs.readFileSync(path.join(path.dirname(path.dirname(j)),'release'),'utf8').split('\\n').slice(0,3).join(' ')}catch(x){return x.message}})())
                return r.join('\\n')})()`).catch(x => x.message))
        }
        if(/Sound engine started/.test(l)) fin = 'menu du jeu'; else if(/Driver does not support OpenGL/.test(l)) fin = 'fenêtre du jeu (pas de carte graphique ici)'; else if(sorties.some(s => /Exited with code|Failed to locate library|Unrecognized option/.test(s))) fin = 'arrêté'
    }
    const l = journal()
    dire('jeu lancé jusqu\'à', fin || 'rien', /menu|fenêtre/.test(fin)); dire('utilisateur et Fabric', [(l.texte.match(/Setting user: .*/) || ['?'])[0], (l.texte.match(/Loading Minecraft .*/) || ['?'])[0]])
    if(!/menu|fenêtre/.test(fin)) console.log(l.texte.slice(-3000), sorties.filter(s => /java/i.test(s) && !/classpath|\.jar|Asset Requires/i.test(s)).slice(-25).map(s => s.slice(0, 300)).join('\n'))
    dire('le jeu est rangé dans', l.ou.replace(process.env.USERPROFILE, '~'))
    dire('dossier du jeu visible par l\'Explorateur au chemin annoncé', String(existe(VRAI, '.elyndra', 'instances')))
    await o.w.screenshot({ path: 'store-2.png' }).catch(() => 0)
    await fermer(o)
    console.log(mauvais ? `=== ${mauvais} MAUVAIS` : '=== TOUT EST BON'); process.exit(mauvais ? 1 : 0)
})().catch(e => { console.log('ERREUR', e); process.exit(1) })
