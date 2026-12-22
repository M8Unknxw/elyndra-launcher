// Écrit app/assets/elyndra/licences.json : les composants du launcher (avec leur licence)
// et les mods du modpack. Affiché dans Réglages > Mentions légales.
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
    } catch(e) { /* paquet sans package.json lisible */ }
}
const polices = [
    { nom: 'Police Inter (The Inter Project Authors)', version: '', licence: 'OFL-1.1', lien: 'https://github.com/rsms/inter' },
    { nom: 'Police Marcellus (Astigmatic)', version: '', licence: 'OFL-1.1', lien: 'https://fonts.google.com/specimen/Marcellus' },
    { nom: 'Police Alegreya Sans (Huerta Tipográfica)', version: '', licence: 'OFL-1.1', lien: 'https://fonts.google.com/specimen/Alegreya+Sans' }
]
const composants = [{ nom: 'Helios Launcher (Daniel Scalzi)', version: '2.2.1', licence: 'MIT', lien: 'https://github.com/dscalzi/HeliosLauncher' }, ...polices]
    .concat([...vus.values()].sort((a, b) => a.nom.localeCompare(b.nom)))
const src = JSON.parse(fs.readFileSync(path.join(racine, 'distribution', 'source.json'), 'utf-8'))
const mods = [...src.mods, ...(src.shaders || [])].map(m => ({ nom: m.nom, licence: m.licence || '', lien: 'https://modrinth.com/project/' + m.projet }))
fs.writeFileSync(path.join(racine, 'app', 'assets', 'elyndra', 'licences.json'), JSON.stringify({ composants, mods }, null, 1) + '\n')
console.log(`${composants.length} composants, ${mods.length} mods`)
