'use strict'
/**
 * L'adresse du site d'Elyndra. L'ancienne (elyndra.strator.gg) a été rendue le 26/12/2026 : quelqu'un d'autre peut la prendre,
 * elle ne doit donc plus être appelée nulle part.
 * ELYNDRA_SITE ne sert qu'aux essais, jamais dans le launcher installé.
 */
const essai = require('./isdev') && process.env.ELYNDRA_SITE
module.exports = essai ? essai.split(',') : ['https://elyndramc.fr']
