/**
 * La connexion Microsoft, dans le navigateur du joueur.
 *
 * Le joueur voit l'adresse de Microsoft et le cadenas, et ses moyens habituels marchent (code PIN, empreinte, clé d'accès).
 * Le launcher ne voit que la réponse, que Microsoft renvoie sur ce PC, à http://localhost:<port>.
 *
 * Ce qui protège cette réponse :
 * - on n'écoute que ce PC (127.0.0.1 et ::1), le temps d'une connexion, sur un port choisi au hasard ;
 * - « state » : un secret à usage unique, sans lui la réponse est ignorée (page piégée, réponse d'une autre connexion) ;
 * - PKCE : le code reçu ne vaut rien sans la preuve gardée ici, même si un autre programme arrive à le lire ;
 * - rien de ce qui arrive n'est recopié dans la page ni affiché dans le launcher.
 */
const crypto = require('crypto')
const fs = require('fs')
const http = require('http')
const path = require('path')

const AUTORISER = 'https://login.microsoftonline.com/consumers/oauth2/v2.0/authorize'
const DUREE = 10 * 60 * 1000
const IMAGES = path.join(__dirname, '..', 'elyndra', 'img')

let encours = null

const secret = () => crypto.randomBytes(32).toString('base64url')
function pareil(a, b) {
    const x = Buffer.from(String(a || '')), y = Buffer.from(b)
    return x.length === y.length && crypto.timingSafeEqual(x, y)
}
function echec(raison) { const e = new Error('Connexion Microsoft : ' + raison); e.raison = raison; return e }

// ---- La page que le joueur voit au retour, dans son navigateur

function image(nom) {
    try { return `data:image/${nom.endsWith('.png') ? 'png' : 'webp'};base64,` + fs.readFileSync(path.join(IMAGES, nom)).toString('base64') } catch(_e) { return '' }
}

const TEXTES = {
    bon: ['C\'est bon !', 'Retourne dans le launcher Elyndra : il termine la connexion tout seul.', 'Tu peux fermer cet onglet.'],
    annule: ['Connexion annulée', 'Rien n\'a été partagé avec le launcher Elyndra.', 'Tu peux fermer cet onglet et réessayer depuis le launcher.'],
    perdu: ['Cette page n\'est plus valable', 'Elle ne correspond à aucune connexion en cours.', 'Ferme cet onglet et relance la connexion depuis le launcher.']
}

function page(quoi, noel, nonce) {
    const [titre, texte, suite] = TEXTES[quoi]
    const neige = noel ? '<div class="n loin"><i></i></div><div class="n pres"><i></i></div>' : ''
    return `<!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1"><title>${titre} | Elyndra</title><link rel="icon" href="${image('icone-32.png')}">
<style nonce="${nonce}">
*{box-sizing:border-box}html,body{height:100%;margin:0}
body{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:26px;padding:24px;overflow:hidden;color:#f2f3f5;font:400 16px/1.5 Inter,"Segoe UI",system-ui,sans-serif;text-align:center;background:linear-gradient(#0b0a1c8c,#0b0a1cb8),#0a0d18 url(${image(noel ? 'noel/village-0.webp' : 'fond.webp')}) center/cover fixed}
.logo{width:min(320px,70vw);filter:drop-shadow(0 12px 26px #000d)}
main{position:relative;z-index:1;width:min(440px,100%);padding:28px 26px;border:1px solid #ffffff1a;border-radius:10px;background:linear-gradient(#363842e0,#1e2028eb);box-shadow:0 16px 40px #0009}
h1{margin:0 0 10px;font-size:24px;line-height:1.25;color:${quoi === 'bon' ? '#f9d45e' : '#f2f3f5'}}p{margin:0}p+p{margin-top:8px;color:#a7abb6;font-size:14.5px}
.n{position:fixed;inset:0 -30px;pointer-events:none;animation:b 7s ease-in-out infinite alternate}.n i{position:absolute;left:0;right:0;top:calc(var(--t)*-1);height:calc(100% + var(--t));background:var(--im) 0 0/var(--t) var(--t);image-rendering:pixelated;animation:c var(--d) linear infinite}
.loin{--t:440px;--d:21s;--im:url(${noel ? image('noel/neige-loin.png') : ''})}.pres{--t:800px;--d:12s;--im:url(${noel ? image('noel/neige-pres.png') : ''});animation-direction:alternate-reverse}
@keyframes c{to{transform:translate3d(0,var(--t),0)}}@keyframes b{from{transform:translate3d(-15px,0,0)}to{transform:translate3d(15px,0,0)}}
@media (prefers-reduced-motion:reduce){.n,.n i{animation:none}}
</style></head><body>${neige}<img class="logo" src="${image('logo.webp')}" alt="Elyndra"><main><h1>${titre}</h1><p>${texte}</p><p>${suite}</p></main>
<script nonce="${nonce}">history.replaceState(null, '', '/')</script></body></html>`
}

function envoyer(rep, code, quoi, noel) {
    const nonce = secret()
    rep.writeHead(code, {
        'Content-Type': 'text/html; charset=utf-8', 'Cache-Control': 'no-store', 'Referrer-Policy': 'no-referrer', 'X-Content-Type-Options': 'nosniff', 'X-Frame-Options': 'DENY', Connection: 'close',
        'Content-Security-Policy': `default-src 'none'; img-src data:; style-src 'nonce-${nonce}'; script-src 'nonce-${nonce}'; base-uri 'none'; form-action 'none'; frame-ancestors 'none'`
    })
    rep.end(page(quoi, noel, nonce))
}

// ---- L'écoute, sur ce PC seulement

function ecouter(serveur, port, hote) {
    return new Promise((bon, mauvais) => {
        serveur.once('error', mauvais)
        serveur.listen({ port, host: hote, exclusive: true }, () => { serveur.off('error', mauvais); serveur.on('error', () => {}); bon(serveur.address().port) })
    })
}

// Le navigateur peut traduire « localhost » par 127.0.0.1 ou par ::1 : il nous faut le même port sur les deux.
async function ouvrirEcoute(repondre) {
    for(let essai = 0; ; essai++) {
        const v4 = http.createServer(repondre), v6 = http.createServer(repondre)
        const port = await ecouter(v4, 0, '127.0.0.1')
        try {
            await ecouter(v6, port, '::1')
            return { port, serveurs: [v4, v6] }
        } catch(e) {
            // PC sans IPv6 : 127.0.0.1 suffit. Port déjà pris sur ::1 : on en choisit un autre.
            if(e.code !== 'EADDRINUSE') return { port, serveurs: [v4] }
            v4.close()
            if(essai >= 9) throw e
        }
    }
}

/**
 * Ouvre la page de Microsoft dans le navigateur et attend la réponse.
 * @param {string} client L'ID (public) de l'application dans Azure
 * @param {(adresse: string) => Promise<void>} ouvrir Ouvre une adresse dans le navigateur
 * @param {{noel?: boolean, duree?: number}} options
 * @returns {Promise<{code: string, preuve: string, retour: string}>} refusée avec `raison` : annule, temps, navigateur, erreur, remplacee
 */
exports.connecter = async function(client, ouvrir, options = {}) {
    if(encours) encours.finir(echec('remplacee'))
    const etat = secret(), preuve = secret(), noel = options.noel === true
    let regler, finie = false, serveurs = [], minuteur = null, retour = ''
    const promesse = new Promise((bon, mauvais) => { regler = { bon, mauvais } })
    const moi = {
        adresse: '',
        finir(resultat) {
            if(finie) return
            finie = true
            clearTimeout(minuteur)
            // La page de retour finit de partir, puis plus rien n'écoute.
            serveurs.forEach(s => s.close())
            if(encours === moi) encours = null
            if(resultat instanceof Error) regler.mauvais(resultat); else regler.bon(resultat)
        }
    }
    encours = moi
    promesse.catch(() => {})

    const repondre = (req, rep) => {
        let u
        try { u = new URL(req.url, 'http://localhost') } catch(_e) { u = null }
        if(!u || req.method !== 'GET' || u.pathname !== '/' || 'http://' + req.headers.host !== retour) { rep.writeHead(404, { Connection: 'close' }); rep.end(); return }
        const code = u.searchParams.get('code')
        if(finie || !pareil(u.searchParams.get('state'), etat)) { envoyer(rep, 400, 'perdu', noel); return }
        if(code && code.length < 8192) {
            envoyer(rep, 200, 'bon', noel)
            moi.finir({ code, preuve, retour })
        } else {
            envoyer(rep, 200, 'annule', noel)
            moi.finir(echec(u.searchParams.get('error') === 'access_denied' ? 'annule' : 'erreur'))
        }
    }

    try {
        const e = await ouvrirEcoute(repondre)
        serveurs = e.serveurs
        if(finie) { serveurs.forEach(s => s.close()); return promesse }
        retour = 'http://localhost:' + e.port
        minuteur = setTimeout(() => moi.finir(echec('temps')), options.duree || DUREE)
        moi.adresse = AUTORISER + '?' + new URLSearchParams({
            client_id: client, response_type: 'code', redirect_uri: retour, scope: 'XboxLive.signin offline_access', prompt: 'select_account',
            state: etat, code_challenge: crypto.createHash('sha256').update(preuve).digest('base64url'), code_challenge_method: 'S256'
        })
        moi.ouvrir = () => ouvrir(moi.adresse)
        await moi.ouvrir()
    } catch(_e) {
        moi.finir(echec('navigateur'))
    }
    return promesse
}

/** Rouvre la page de la connexion en cours (onglet fermé par erreur). */
exports.rouvrir = function() { if(encours && encours.ouvrir) encours.ouvrir().catch(() => {}) }

/** Abandonne la connexion en cours. */
exports.annuler = function() { if(encours) encours.finir(echec('annule')) }
