/**
 * Elyndra : l'ouverture. Avant l'heure, un compte à rebours et « Préparer le jeu » (tout est téléchargé, rien n'est lancé) ;
 * à l'heure, « Jouer ». L'équipe passe avant (son compte Microsoft, ou un code du panel : c'est le site qui le vérifie).
 *
 * L'heure de l'ordinateur ne sert JAMAIS : le site dit combien de secondes il reste, et notre chronomètre (performance.now,
 * que changer l'heure de Windows ne touche pas) les compte. À zéro, le launcher n'ouvre rien tout seul : il redemande au site.
 * Si le site ne répond pas, l'heure est prise dans la réponse https de Mojang ou de GitHub.
 * Ce n'est qu'une porte du launcher : le vrai verrou est la liste blanche du serveur de jeu.
 */
/* global ConfigManager */
const ElyndraOuverture = (() => {
    const got = require('got')
    const DEPART = 1798304400      // samedi 26 décembre 2026, 18 h à Paris : sert seulement si le site n'a encore jamais répondu
    const essai = require('./assets/js/isdev') && process.env.ELYNDRA_HEURE
    const HEURES = essai ? [essai] : ['https://sessionserver.mojang.com/', 'https://raw.githubusercontent.com/']
    const $tous = sel => document.querySelectorAll(sel)

    let etat = 'attente'      // attente (on ne sait pas encore), ferme, equipe, ouvert
    let quand = 0, zero = 0   // l'heure d'ouverture (secondes), et le moment de notre chronomètre où elle tombe
    let pret = false, demande = 12000, deblocage = 0, sansReponse = 0

    const reste = () => Math.max(0, Math.ceil((zero - performance.now()) / 1000))
    const peutJouer = () => etat === 'ouvert' || etat === 'equipe'
    const fige = () => etat === 'attente' || (etat === 'ferme' && pret)
    const libelle = () => peutJouer() ? 'Jouer' : etat === 'attente' ? 'Patiente…' : pret ? 'Jeu prêt' : 'Préparer le jeu'
    function phrase() {
        if(peutJouer()) return ''
        if(etat === 'attente') return sansReponse > 1 ? 'Impossible de vérifier l\'heure d\'ouverture. Vérifie ta connexion internet.' : 'Vérification de l\'heure d\'ouverture…'
        return pret ? 'Le jeu est prêt. Tu pourras jouer dès l\'ouverture.' : 'Prépare le jeu dès maintenant : tu n\'auras plus qu\'à jouer à l\'ouverture.'
    }

    function changer(e) {
        const avant = etat
        etat = e
        if(peutJouer()) pret = false
        if(e !== avant) document.dispatchEvent(new CustomEvent('elyndra-ouverture'))
        afficher()
    }
    function poser(a, secondes, equipe) {
        quand = a; zero = performance.now() + secondes * 1000
        changer(secondes <= 0 ? 'ouvert' : equipe ? 'equipe' : 'ferme')
    }

    // La réponse du site (elyndra.js, toutes les minutes et à l'heure dite) ; null s'il ne répond pas.
    async function recevoir(d) {
        if(!d || d.ouverture === false) return secours()      // pas de réponse, ou une réponse abîmée
        sansReponse = 0
        bloquer(d.code_bloque)
        const o = d.ouverture
        if(!o) return poser(0, 0, d.equipe)
        if(ConfigManager.getElyndra().ouverture !== o.a) { ConfigManager.setElyndra({ ouverture: o.a }); ConfigManager.save() }
        poser(o.a, o.ouvert ? 0 : Math.max(1, o.reste), d.equipe)
    }
    // Le site ne répond pas : une panne chez nous ne doit pas fermer la porte après l'heure.
    async function secours() {
        if(etat === 'ouvert' || (etat !== 'attente' && reste() > 0)) return
        const t = await vraieHeure()
        if(etat === 'ouvert' || (etat !== 'attente' && reste() > 0)) return      // le site a répondu entre-temps
        if(!t) { sansReponse++; changer('attente'); return }
        const garde = ConfigManager.getElyndra().ouverture, a = Math.max(DEPART, Number.isInteger(garde) ? garde : 0)
        poser(a, a - t, etat === 'equipe')
    }
    async function vraieHeure() {
        for(const u of HEURES) {
            try {
                const r = await got(u, { method: 'HEAD', timeout: { request: 5000 }, retry: { limit: 0 }, followRedirect: false, throwHttpErrors: false, https: { rejectUnauthorized: true } })
                const t = Math.floor(Date.parse(r.headers.date) / 1000)
                if(t > 1790000000) return t
            } catch(e) { console.warn('[Elyndra] Heure indisponible :', e.message) }
        }
        return 0
    }

    // ---- Deux codes faux : le site bloque dix minutes, le bouton le montre
    function bloquer(s) { deblocage = Number.isFinite(s) && s > 0 ? performance.now() + Math.min(s, 3600) * 1000 : 0; afficherCode() }
    const bloque = () => Math.max(0, Math.ceil((deblocage - performance.now()) / 1000))
    function afficherCode() {
        const s = bloque(), t = s ? `Accès équipe bloqué ${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}` : 'Accès équipe'
        $tous('.js-acces-equipe').forEach(b => { b.disabled = s > 0; if(b.textContent !== t) b.textContent = t })
    }

    // ---- L'affichage
    function titre() {
        const f = (t, o) => new Date(t * 1000).toLocaleString('fr-FR', { timeZone: 'Europe/Paris', ...o })
        const jour = t => f(t, { year: 'numeric', month: '2-digit', day: '2-digit' }), ici = quand - reste()
        const m = f(quand, { minute: '2-digit' }).padStart(2, '0'), H = Number(new Date(quand * 1000).toLocaleString('en-GB', { timeZone: 'Europe/Paris', hour: '2-digit', hour12: false }))
        const h = `${H} h${m === '00' ? '' : ' ' + m}`
        if(jour(quand) === jour(ici)) return `Ouverture ${H >= 17 ? 'ce soir' : 'aujourd\'hui'} à ${h}`
        return jour(quand) === jour(ici + 86400) ? `Ouverture demain à ${h}` : `Ouverture le ${f(quand, { day: 'numeric', month: 'long' })} à ${h}`
    }
    function afficher() {
        const voir = etat === 'ferme' || (etat === 'equipe' && reste() > 0)
        $tous('.js-ouverture').forEach(o => {
            o.toggleAttribute('hidden', !voir)
            if(!voir) return
            const s = reste(), n = [Math.floor(s / 86400), Math.floor(s % 86400 / 3600), Math.floor(s % 3600 / 60), s % 60]
            const p = o.querySelector('p'), t = titre()
            if(p.textContent !== t) p.textContent = t
            o.querySelectorAll('li').forEach((li, i) => {
                const b = li.firstElementChild, x = String(n[i]).padStart(2, '0')
                if(b.textContent !== x) b.textContent = x
                if(i === 0) li.toggleAttribute('hidden', !n[0])
            })
            const e = o.querySelector('.js-deja'); if(e) e.toggleAttribute('hidden', etat !== 'equipe')
            const c = o.querySelector('.js-acces-equipe'); if(c) c.toggleAttribute('hidden', etat === 'equipe')
        })
    }
    setInterval(() => {
        afficher(); afficherCode()
        // L'heure est venue (ou rien ne répondait : réveil du PC, Wi-Fi coupé) : on redemande au site,
        // à un moment un peu au hasard pour que tout le monde n'arrive pas à la même seconde.
        if((etat === 'attente' || (etat !== 'ouvert' && reste() === 0)) && performance.now() > demande) {
            demande = performance.now() + 8000 + Math.random() * 4000
            setTimeout(() => document.dispatchEvent(new CustomEvent('elyndra-redemander')), Math.random() * 3000)
        }
    }, 500)
    // Le site tarde au démarrage : on n'attend pas les dix secondes pour regarder l'heure ailleurs.
    setTimeout(() => { if(etat === 'attente') secours() }, 3000)

    function prepare() { if(!peutJouer()) pret = true; document.dispatchEvent(new CustomEvent('elyndra-ouverture')) }

    return { recevoir, peutJouer, fige, libelle, phrase, prepare, bloquer, bloque }
})()
