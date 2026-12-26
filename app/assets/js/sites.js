'use strict'
/**
 * Les adresses du site d'Elyndra : son domaine, puis l'adresse d'avant (26/12/2026, à retirer dans une prochaine version).
 * L'ancienne ne sert que tant que le domaine n'a jamais répondu : une fois libérée, quelqu'un d'autre pourrait la prendre.
 * ELYNDRA_SITE (une ou deux adresses séparées par une virgule) ne sert qu'aux essais, jamais dans le launcher installé.
 */
const essai = require('./isdev') && process.env.ELYNDRA_SITE
module.exports = essai ? essai.split(',') : ['https://elyndramc.fr', 'https://elyndra.strator.gg']
