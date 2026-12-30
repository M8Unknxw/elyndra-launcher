'use strict'
// Vrai seulement depuis les sources. Le launcher installé tourne dans app.asar : aucune variable de Windows
// ne peut lui faire croire qu'il est en essai (sinon elle le brancherait sur un faux site).
module.exports = !/[\\/]app\.asar([\\/]|$)/.test(__dirname) && process.env.ELECTRON_IS_DEV !== '0'
