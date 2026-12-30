/**
 * Mises à jour du launcher Elyndra (les mods, eux, se mettent à jour à chaque clic sur Jouer).
 * Jamais d'assistant d'installation : la nouvelle version s'installe sans fenêtre, puis le
 * launcher se relance tout seul (index.js, quitAndInstall(true, true)).
 *
 * - Au démarrage : écran « Mise à jour du launcher » avec la barre qui avance, puis relance.
 *   Le joueur peut passer (« Continuer sans attendre »), sauf si la mise à jour est obligatoire.
 * - Launcher déjà ouvert : une vérification toutes les 10 minutes. Le bouton du haut montre le
 *   téléchargement (« Mise à jour du launcher · 45 % », barre dorée), puis devient
 *   « Mise à jour prête · Redémarrer ». Un clic pendant le téléchargement ouvre l'écran.
 * - Mise à jour obligatoire (case « obligatoire » de l'action Launcher : le nom de la version finit
 *   par « (obligatoire) ») : l'écran s'ouvre même launcher ouvert, sans « Continuer », et relance à la fin.
 * - Fermer le launcher avec une mise à jour prête l'installe à la fermeture.
 *
 * Les messages viennent du processus principal (electron-updater) ; en développement, aucun n'arrive.
 */
(() => {
    const { ipcRenderer } = require('electron')
    const bouton = document.getElementById('image_seal_container')
    let demarrage = true     // la toute première vérification, juste après l'ouverture
    let ecranOuvert = false  // l'écran « Mise à jour du launcher » est affiché
    let obligatoire = false
    let pret = false
    let version = ''
    let pourcent = 0

    function nettoyer(t) { return String(t == null ? '' : t).replace(/[^0-9A-Za-z.\-+ ]/g, '') }

    // Le nom de la version porte « (obligatoire) » quand la case de l'action Launcher est cochée.
    // Les notes, elles, peuvent parler de tout : on ne les lit plus pour ça.
    function estObligatoire(info) {
        return /\(obligatoire\)\s*$/i.test(String(info && info.releaseName || ''))
    }

    function ecran(texte, p) {
        const barre = p == null ? '' : `<span class="el-maj-barre"><i style="width:${Math.max(0, Math.min(100, Math.round(p)))}%"></i></span>`
        const titre = obligatoire ? 'Mise à jour obligatoire du launcher' : 'Mise à jour du launcher'
        setOverlayContent(titre, `Version ${nettoyer(version)}<br>${texte}${barre}`, obligatoire ? 'Patiente un instant…' : 'Continuer sans attendre')
        setOverlayHandler(() => {
            if(obligatoire) return  // on attend la fin, le launcher se relancera tout seul
            ecranOuvert = false
            toggleOverlay(false)
            if(!pret) boutonCharge()
        })
        if(!ecranOuvert) toggleOverlay(true)
        ecranOuvert = true
    }

    function installer() {
        ipcRenderer.send('autoUpdateAction', 'installUpdateNow')
    }

    function montrer(texte, titre, classe) {
        if(!bouton) return
        bouton.classList.remove('el-maj-prete', 'el-maj-charge')
        bouton.classList.add(classe)
        bouton.setAttribute('update', true)
        bouton.textContent = texte
        bouton.title = titre
    }

    function boutonCharge() {
        montrer(`Mise à jour du launcher · ${Math.round(pourcent)} %`, 'Téléchargement en cours : tu peux continuer à jouer', 'el-maj-charge')
        if(bouton) {
            bouton.style.setProperty('--p', Math.round(pourcent) + '%')
            bouton.onclick = () => ecran('Téléchargement…', pourcent)
        }
    }

    function boutonPret() {
        montrer('Mise à jour prête · Redémarrer', `Version ${nettoyer(version)} : le launcher se relance tout seul`, 'el-maj-prete')
        if(bouton) bouton.onclick = () => { bouton.disabled = true; bouton.textContent = 'Redémarrage…'; installer() }
    }

    ipcRenderer.on('autoUpdateNotification', (event, arg, info) => {
        switch(arg) {
            case 'update-available': {
                // Une vérification suivante redit « disponible » pour la même version : rien à refaire.
                if(pret && info && info.version === version) break
                version = info && info.version || ''
                obligatoire = estObligatoire(info)
                pourcent = 0
                if(demarrage || obligatoire) ecran('Téléchargement…', 0)
                else boutonCharge()
                demarrage = false
                break
            }
            case 'download-progress':
                if(pret) break
                pourcent = info && typeof info.percent === 'number' ? info.percent : pourcent
                if(ecranOuvert) ecran('Téléchargement…', pourcent)
                else boutonCharge()
                break
            case 'update-downloaded':
                version = info && info.version || version
                pret = true
                if(ecranOuvert || obligatoire) {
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
                if(ecranOuvert && !pret) { ecranOuvert = false; toggleOverlay(false) }
                break
        }
    })
})()
