// Écrit app/assets/elyndra/licences.json : les composants du launcher (avec leur licence)
// et les mods, shaders et packs du modpack. Affiché dans Réglages > Mentions légales.
// Lancé avant chaque construction (action « Launcher ») ; à relancer si les dépendances changent.
const { execSync } = require('child_process')
const fs = require('fs')
const path = require('path')

const racine = path.join(__dirname, '..')
const chemins = execSync('npm ls --omit=dev --all --parseable', { cwd: racine, encoding: 'utf-8', maxBuffer: 1 << 24 })
    .split(/\r?\n/).filter(Boolean).slice(1)
const vus = new Map()
for(const c of chemins) {
    try {
        const p = JSON.parse(fs.readFileSync(path.join(c, 'package.json'), 'utf-8'))
        const lic = typeof p.license === 'string' ? p.license : (p.license && p.license.type) || 'Inconnue'
        vus.set(p.name + '@' + p.version, { nom: p.name, version: p.version, licence: lic })
    } catch(_e) { /* paquet sans package.json lisible */ }
}
const polices = [
    { nom: 'Police Inter (The Inter Project Authors)', version: '', licence: 'OFL-1.1', lien: 'https://github.com/rsms/inter' }
]
const composants = [{ nom: 'Helios Launcher (Daniel Scalzi)', version: '2.2.1', licence: 'MIT', lien: 'https://github.com/dscalzi/HeliosLauncher' }, ...polices]
    .concat([...vus.values()].sort((a, b) => a.nom.localeCompare(b.nom)))
const src = JSON.parse(fs.readFileSync(path.join(racine, 'distribution', 'source.json'), 'utf-8'))
// Mods, shaders et packs de ressources. Certaines licences demandent un crédit, un lien vers le site
// et un lien vers la licence (ex. Faithful) : champs « credit », « site » et « lienLicence » de source.json.
const mods = [...src.mods, ...(src.shaders || []), ...(src.packs || [])].map(m => {
    const x = { nom: m.nom, licence: m.licence || '', lien: 'https://modrinth.com/project/' + m.projet }
    for(const k of ['credit', 'site', 'lienLicence']) if(m[k]) x[k] = m[k]
    return x
})
fs.writeFileSync(path.join(racine, 'app', 'assets', 'elyndra', 'licences.json'), JSON.stringify({ composants, mods }, null, 1) + '\n')
console.log(`${composants.length} composants, ${mods.length} mods`)
