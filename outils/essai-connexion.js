/**
 * Essai : l'écoute de la connexion Microsoft (app/assets/js/connexionmicrosoft.js), sans Microsoft ni navigateur.
 * Sort en erreur si une réponse qui ne vient pas de la connexion en cours est acceptée.
 */
const http = require('http')
const Connexion = require('../app/assets/js/connexionmicrosoft')

const dodo = t => new Promise(r => setTimeout(r, t))
const demander = (adresse, ip, hote) => new Promise(ok => {
    const a = new URL(adresse)
    http.get({ host: ip, port: a.port, path: a.pathname + a.search, headers: { Host: hote || a.host } }, r => { r.resume(); r.on('end', () => ok(r.statusCode)) }).on('error', e => ok(e.code))
})
let mauvais = 0
function voir(nom, vu, attendu) { const bon = attendu.includes(vu); if(!bon) mauvais++; console.log(bon ? 'BON    ' : 'MAUVAIS', nom, ':', vu) }

;(async () => {
    for(const ip of ['127.0.0.1', '::1']) {
        let a
        const fin = Connexion.connecter('client', async u => { a = new URL(u) }).then(r => r.code, e => e.raison)
        await dodo(200)
        const retour = a.searchParams.get('redirect_uri'), etat = a.searchParams.get('state')
        const premier = await demander(retour + '/', ip)
        if(ip === '::1' && ['EADDRNOTAVAIL', 'EAFNOSUPPORT'].includes(premier)) { console.log('pas d\'IPv6 sur cette machine'); Connexion.annuler(); await fin; continue }
        voir(ip + ' sans secret', premier, [400])
        voir(ip + ' mauvais secret', await demander(retour + '/?code=x&state=faux', ip), [400])
        voir(ip + ' autre site (Host)', await demander(retour + '/?code=x&state=' + etat, ip, 'pirate.example'), [404])
        voir(ip + ' autre page', await demander(retour + '/autre?code=x&state=' + etat, ip), [404])
        voir(ip + ' vraie réponse', await demander(retour + '/?code=LE-CODE&state=' + etat, ip), [200])
        voir(ip + ' code reçu', await fin, ['LE-CODE'])
        voir(ip + ' plus rien n\'écoute', await demander(retour + '/?code=x&state=' + etat, ip), ['ECONNREFUSED'])
    }
    voir('délai dépassé', await Connexion.connecter('client', async () => {}, { duree: 300 }).catch(e => e.raison), ['temps'])
    process.exit(mauvais ? 1 : 0)
})()
