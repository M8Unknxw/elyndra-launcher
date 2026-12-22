/**
 * Mises à jour du launcher Elyndra (les mods, eux, se mettent à jour à chaque clic sur Jouer).
 *
 * - Au démarrage : si une nouvelle version existe, un écran la télécharge puis le launcher se
 *   réinstalle tout seul et se relance. Le joueur peut passer (« Continuer sans attendre »).
 * - Launcher déjà ouvert : une vérification toutes les 10 minutes ; la nouvelle version se
 *   télécharge en arrière-plan, puis un bouton « Redémarrer » apparaît en haut de l'écran.
 * - Si le joueur ferme le launcher avec une mise à jour prête, elle s'installe à la fermeture.
 *
 * Les messages viennent du processus principal (index.js, electron-updater). Ce fichier ne fait
 * que l'affichage ; en développement, aucun message n'arrive.
 */
(() => {
    const { ipcRenderer } = require('electron')
    const bouton = document.getElementById('image_seal_container')
    let demarrage = true     // la toute première vérification, juste après l'ouverture
    let ecranOuvert = false  // l'écran « Mise à jour du launcher » est affiché
    let version = ''

    function echapper(t) { return String(t == null ? '' : t).replace(/[^0-9A-Za-z.\-+ ]/g, '') }

    function ecran(texte, pourcent) {
        const barre = pourcent == null ? '' :
            `<span class="el-maj-barre"><i style="width:${Math.max(0, Math.min(100, Math.round(pourcent)))}%"></i></span>`
        setOverlayContent('Mise à jour du launcher', `Version ${echapper(version)}<br>${texte}${barre}`, 'Continuer sans attendre')
        setOverlayHandler(() => {
            // Le joueur passe : la mise à jour continue en arrière-plan, le bouton Redémarrer apparaîtra.
            ecranOuvert = false
            toggleOverlay(false)
        })
        if(!ecranOuvert) toggleOverlay(true)
        ecranOuvert = true
    }

    function installer() {
        ipcRenderer.send('autoUpdateAction', 'installUpdateNow')
    }

    function boutonPret() {
        if(!bouton) return
        bouton.textContent = 'Mise à jour prête · Redémarrer'
        bouton.title = `Version ${echapper(version)} : le launcher se relance tout seul`
        bouton.classList.add('el-maj-prete')
        bouton.setAttribute('update', true)
        bouton.onclick = () => { bouton.disabled = true; bouton.textContent = 'Redémarrage…'; installer() }
    }

    ipcRenderer.on('autoUpdateNotification', (event, arg, info) => {
        switch(arg) {
            case 'update-available':
                version = info && info.version || ''
                if(demarrage) ecran('Téléchargement…', 0)
                demarrage = false
                break
            case 'download-progress':
                if(ecranOuvert) ecran('Téléchargement…', info && info.percent)
                break
            case 'update-downloaded':
                version = info && info.version || version
                if(ecranOuvert) {
                    ecran('Installation, le launcher se relance tout seul…', 100)
                    setTimeout(installer, 800)
                } else {
                    boutonPret()
                }
                break
            case 'update-not-available':
                demarrage = false
                break
            case 'realerror':
                // Pas de connexion ou GitHub injoignable : on n'empêche jamais de jouer.
                demarrage = false
                if(ecranOuvert) { ecranOuvert = false; toggleOverlay(false) }
                break
        }
    })
})()
