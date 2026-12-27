const fs = require('fs-extra')
const path = require('path')
const { DistributionAPI, HeliosDistribution } = require('helios-core/common')
const { LoggerUtil } = require('helios-core')

const ConfigManager = require('./configmanager')

// Old WesterosCraft url.
// exports.REMOTE_DISTRO_URL = 'http://mc.westeroscraft.com/WesterosCraftLauncher/distribution.json'
exports.REMOTE_DISTRO_URL = 'https://raw.githubusercontent.com/M8Unknxw/elyndra-launcher/main/distribution/distribution.json'
// Elyndra : la même liste, avec la version d'essai du mod (outils/distribution.py). Pour l'accès équipe seulement.
exports.EQUIPE_DISTRO_URL = 'https://raw.githubusercontent.com/M8Unknxw/elyndra-launcher/main/distribution/distribution-equipe.json'

const api = new DistributionAPI(
    ConfigManager.getLauncherDirectory(),
    null, // Injected forcefully by the preloader.
    null, // Injected forcefully by the preloader.
    exports.REMOTE_DISTRO_URL,
    false
)

exports.DistroAPI = api

// ---- Elyndra : l'essai de l'équipe
// La liste choisie est toujours écrite dans distribution.json : le processus qui vérifie les fichiers (FullRepair)
// relit celui-là. Tant que c'est celle de l'équipe, celle de tous est gardée à côté, dans distribution-tous.json :
// accès retiré et GitHub injoignable, le launcher revient quand même à la version de tous.

const logger = LoggerUtil.getLogger('DistroManager')
const origine = DistributionAPI.prototype
const COPIE_TOUS = path.join(ConfigManager.getLauncherDirectory(), 'distribution-tous.json')
const ATTENTE_EQUIPE = 10000
const tousAvec = new WeakMap() // liste de l'équipe → celle de tous, reçue en même temps

const tirer = url => origine.pullRemote.call({ remoteUrl: url })
const modElyndra = liste => liste.servers[0].modules.find(m => m.id.startsWith('fr.elyndra:elyndra:'))

// La liste de l'équipe, ou null si elle manque, tarde ou est abîmée.
async function tirerEquipe(tous){
    const { data } = await Promise.race([tirer(exports.EQUIPE_DISTRO_URL), new Promise(r => setTimeout(r, ATTENTE_EQUIPE, {}))])
    try {
        const complet = l => l.every(m => (m.artifact.SHA256 || m.artifact.depart) && complet(m.subModules || []))
        new HeliosDistribution(data, api.commonDir, api.instanceDir) // lève une erreur si la forme n'est pas la bonne
        if(data.servers[0].id === tous.servers[0].id && modElyndra(data) && complet(data.servers[0].modules)) return data
    } catch(_e) { /* abîmée */ }
    logger.warn('Liste de l\'équipe absente ou abîmée : liste de tous.')
    return null
}

api.pullRemote = async function(){
    const tous = await tirer(exports.REMOTE_DISTRO_URL)
    if(tous.data == null || !ConfigManager.getEssaiMod()) return tous
    const equipe = await tirerEquipe(tous.data)
    if(equipe == null || !ConfigManager.getEssaiMod()) return tous // accès retiré entre-temps
    tousAvec.set(equipe, tous.data)
    return { ...tous, data: equipe }
}

api.writeDistributionToDisk = async function(liste){
    const tous = tousAvec.get(liste)
    if(tous) await fs.writeJson(COPIE_TOUS, tous)
    await origine.writeDistributionToDisk.call(this, liste)
    if(!tous) await fs.remove(COPIE_TOUS)
}

api.pullLocal = async function(){
    if(!this.devMode && !ConfigManager.getEssaiMod() && await fs.pathExists(COPIE_TOUS)){
        const tous = await this.readDistributionFromFile(COPIE_TOUS)
        if(tous != null){
            await this.writeDistributionToDisk(tous)
            return tous
        }
    }
    return origine.pullLocal.call(this)
}

/** La version du mod à l'essai (ex. « 0.4.0 »), ou null si l'équipe a la même que tout le monde. Ne change pas la liste en place. */
exports.versionEssai = async function(){
    const tous = ConfigManager.getEssaiMod() ? (await tirer(exports.REMOTE_DISTRO_URL)).data : null
    const equipe = tous && await tirerEquipe(tous)
    if(!equipe || modElyndra(equipe).id === modElyndra(tous)?.id) return null
    return modElyndra(equipe).name.replace(/^elyndra-/, '')
}
