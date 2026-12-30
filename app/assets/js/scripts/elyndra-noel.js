/**
 * Elyndra : le décor de Noël du launcher.
 *
 * Quand : tant que la saison dure sur le site (launcher.php, « noel » : date de fin réglée dans Panel > Réglages > Apparence).
 *   La dernière date connue est gardée : sans connexion, le décor s'éteint quand même le bon jour.
 * Léger : images et neige ne bougent qu'en CSS. Tout s'arrête quand le réglage est coupé, quand la fenêtre est réduite,
 *   quand le jeu tourne, dans les Paramètres, et une minute après que le joueur est passé sur une autre fenêtre.
 */
/* global ConfigManager, getCurrentView, VIEWS, switchView:writable, remote */

const ElyndraNoel = (() => {
    const FIN = Date.UTC(2027, 0, 31, 22, 59, 59) / 1000     // 31 janvier 2027 au soir, si le site n'a encore jamais répondu
    const IMAGES = 'assets/elyndra/img/noel/'
    const corps = document.body, scene = document.getElementById('elScene')
    const calme = matchMedia('(prefers-reduced-motion: reduce)')
    let fin = lireFin(), jeu = false, reduite = false, ailleurs = false, minuteurAilleurs = null

    function lireFin() { const n = ConfigManager.getElyndra().noel; return Number.isInteger(n) && n >= 0 ? n : FIN }
    const saison = () => Date.now() / 1000 <= fin

    // Sans carte graphique, c'est le processeur qui dessine : une neige plus simple, 20 images par seconde, et le reste immobile.
    let leger = false
    function voirCarte() { try { leger = !/^enabled/.test(remote.app.getGPUFeatureStatus().gpu_compositing || '') } catch(e) { /* on garde ce qu'on sait */ } }
    const FORMES = ['#', '##', '#/#', '##/##', '.#./###/.#.', '##./###/.#.'].map(f => f.split('/').flatMap((r, y) => [...r].flatMap((k, x) => k === '#' ? [[x, y]] : [])))
    const RIDEAUX = [{ u: 2, f: [0, 0, 1, 2], v: 24, o: .45, n: 90 }, { u: 3, f: [1, 2, 3, 4], v: 42, o: .72, n: 36 }, { u: 4, f: [3, 4, 5], v: 66, o: .9, n: 12 }]
    let toile = null, pinceau = null, flocons = [], boucle = null
    function neigeLegere(oui) {
        if(!oui) { clearTimeout(boucle); boucle = null; if(toile) toile.hidden = true; return }
        if(boucle) return
        if(!toile) {
            toile = document.createElement('canvas'); toile.width = innerWidth; toile.height = innerHeight
            document.getElementById('elDecor').append(toile); pinceau = toile.getContext('2d')
            flocons = RIDEAUX.flatMap(r => Array.from({ length: r.n }, () => ({ r, f: FORMES[r.f[Math.floor(Math.random() * r.f.length)]], x: Math.random() * toile.width, y: Math.random() * toile.height })))
        }
        toile.hidden = false
        let avant = performance.now()
        const image = () => {
            boucle = setTimeout(image, 50)
            const t = performance.now(), s = Math.min(.2, (t - avant) / 1000); avant = t
            pinceau.clearRect(0, 0, toile.width, toile.height); pinceau.fillStyle = '#f4f8ff'
            for(const p of flocons) {
                p.y += p.r.v * s; if(p.y > toile.height) { p.y = -12; p.x = Math.random() * toile.width }
                const x = Math.round(p.x + Math.sin(t / 1600 + p.r.u) * 9), y = Math.round(p.y)
                pinceau.globalAlpha = p.r.o
                for(const [a, b] of p.f) pinceau.fillRect(x + a * p.r.u, y + b * p.r.u, p.r.u, p.r.u)
            }
        }
        image()
    }

    // ---- Le mot dans la barre du haut
    function mot() {
        const t = Date.now(), d = new Date(t), an = d.getMonth() < 6 ? d.getFullYear() - 1 : d.getFullYear()
        const quand = (a, m, j) => new Date(a, m, j).getTime()
        const reste = f => {
            const s = Math.max(0, f - t) / 1000, j = Math.floor(s / 86400), h = Math.floor(s % 86400 / 3600), m = Math.floor(s % 3600 / 60)
            return j ? `${j} j ${h} h` : h ? `${h} h ${String(m).padStart(2, '0')}` : `${Math.max(1, m)} min`
        }
        if(t < quand(an, 11, 25)) return `Noël dans ${reste(quand(an, 11, 25))}`
        if(t < quand(an, 11, 27)) return 'Joyeux Noël !'
        if(t >= quand(an, 11, 31) && t < quand(an + 1, 0, 1)) return `${an + 1} dans ${reste(quand(an + 1, 0, 1))}`
        if(t >= quand(an + 1, 0, 1) && t < quand(an + 1, 0, 4)) return `Bonne année ${an + 1} !`
        return `Noël jusqu'au ${new Date(fin * 1000).toLocaleDateString('fr-FR', { day: 'numeric', month: 'long', timeZone: 'Europe/Paris' })}`
    }

    // ---- Allumer, éteindre, mettre au repos
    function regler() {
        const oui = saison()
        voirCarte()
        const nav = document.getElementById('elNavAffichage'); if(nav) nav.toggleAttribute('hidden', !oui)
        corps.classList.toggle('noel', oui)
        document.querySelectorAll('.el-noel').forEach(e => { const m = oui ? mot() : ''; if(e.textContent !== m) e.textContent = m })
        if(!oui) { neigeLegere(false); return }
        const anime = ConfigManager.getAnimations() && !calme.matches
        document.querySelectorAll('#elDecor img[data-src]').forEach((im, i) => { if(i === 0 || (anime && !leger)) { im.src = IMAGES + im.dataset.src; im.removeAttribute('data-src') } })
        corps.classList.toggle('noel-fixe', !anime)
        corps.classList.toggle('noel-leger', leger)
        const repos = !anime || jeu || reduite || ailleurs || document.hidden || getCurrentView() === VIEWS.settings
        corps.classList.toggle('noel-repos', repos)
        corps.classList.toggle('noel-jeu', jeu)
        neigeLegere(leger && !repos)
    }

    // ---- Le décor suit doucement la souris ; rien ne tourne quand elle ne bouge pas
    let but = [0, 0], vue = [0, 0], tourne = false
    function suivre() {
        vue = vue.map((v, i) => v + (but[i] - v) * .08)
        scene.style.transform = `scale(1.02) translate3d(${(-vue[0] * .7).toFixed(3)}%, ${(-vue[1] * .6).toFixed(3)}%, 0)`
        tourne = Math.abs(vue[0] - but[0]) + Math.abs(vue[1] - but[1]) > .002
        if(tourne) requestAnimationFrame(suivre)
    }
    addEventListener('pointermove', e => {
        if(leger || !corps.classList.contains('noel') || corps.classList.contains('noel-repos')) return
        but = [e.clientX / innerWidth * 2 - 1, e.clientY / innerHeight * 2 - 1]
        if(!tourne) { tourne = true; requestAnimationFrame(suivre) }
    }, { passive: true })

    // ---- Ce qui met au repos
    document.addEventListener('visibilitychange', regler)
    require('electron').ipcRenderer.on('elyndra-reduite', (_e, oui) => { reduite = oui; regler() })
    document.addEventListener('elyndra-jeu', e => { jeu = e.detail === 'lance'; regler() })
    addEventListener('blur', () => { clearTimeout(minuteurAilleurs); minuteurAilleurs = setTimeout(() => { ailleurs = true; regler() }, 60 * 1000) })
    addEventListener('focus', () => { clearTimeout(minuteurAilleurs); ailleurs = false; regler() })
    calme.addEventListener('change', regler)
    const changerVue = switchView
    switchView = function(...a) { changerVue(...a); regler() }

    // La date de fin donnée par le site (0 : pas de saison en ce moment)
    function dater(n) {
        if(!Number.isInteger(n) || n < 0) return
        if(n !== ConfigManager.getElyndra().noel) { ConfigManager.setElyndra({ noel: n }); ConfigManager.save() }
        fin = n; regler()
    }

    regler()
    setTimeout(regler, 4000)
    setInterval(regler, 30 * 1000)
    return { regler, dater }
})()
