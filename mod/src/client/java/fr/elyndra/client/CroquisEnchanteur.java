package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;
import static fr.elyndra.client.CroquisForge.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis du Maître des glyphes. Croquis.etat : 0 choisir, 1 confirmer, 2 pas assez. */
final class CroquisEnchanteur extends Croquis.Ecran {
	private static final int L = 1240, H = 700, VIOLET = 0xFFC9B8FF;
	/** nom, effet, niveau actuel, niveau le plus haut, prix du suivant (0 : pas possible), poussière. */
	private static final String[][] CHOIX = { { "Tranchant", "Tes coups font plus mal", "2", "3", "315", "2" }, { "Solidité", "Elle s'use moins vite", "1", "3", "250", "1" }, { "Butin", "Les créatures laissent plus d'objets", "0", "3", "135", "1" }, { "Aura de feu", "Enflamme ce que tu frappes", "0", "2", "105", "1" },
		{ "Recul", "Repousse plus loin", "0", "2", "105", "1" }, { "Affilage", "Ton coup large fait plus mal", "0", "3", "105", "1" }, { "Châtiment", "Pas avec Tranchant", "0", "2", "0", "0" }, { "Fléau des arthropodes", "Pas avec Tranchant", "0", "2", "0", "0" } };
	private static final String[] ROMAIN = { "", "I", "II", "III" };

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(34), m = p(20);
		fenetre(g, x, y, w, h, VIOLET);
		marque(g, "glyphe", x + p(38), y + p(32), 24, VIOLET);
		texte(g, "Séverin, Maître des glyphes", GRAND, x + p(62), y + p(32), TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, DOUX);
		// ce qu'on a
		int po = e == 2 ? 1 : 6, l = large("12 480 pièces", Suivi.GRAS), d = x + w - p(62);
		bourse(g, d, y + p(32), "12 480");
		d -= l + p(56);
		String s = po + (po > 1 ? " poussières" : " poussière");
		droite(g, s, Suivi.GRAS, d, y + p(32), 0xFF9FE8FF);
		piece(g, "poussiere", d - large(s, Suivi.GRAS) - p(20), y + p(32), 28);

		int a = p(340), c = p(336), b = w - 2 * m - a - c - 2 * p(14), cy = y + p(66), ch = h - p(66) - m, bx = x + m + a + p(14), rx = bx + b + p(14);
		// ses pièces
		panneau(g, x + m, cy, a, ch, FIN);
		texte(g, "Choisis une pièce", Suivi.GRAS, x + m + p(16), cy + p(23), TITRE);
		String[][] r = { { "epee_bleue", "Lame d'Azurine", "Tranchant II, Solidité I" }, { "heaume", "Grand heaume", "Protection I" }, { "plastron", "Plastron", "Protection II, Solidité III" }, { "cuissots", "Cuissots", "Rien pour l'instant" }, { "sabatons", "Sabatons", "Solidité II" }, { "pioche_rose", "Pic de Rosélune", "Efficacité II" } };
		for (int i = 0; i < 6; i++) rangee(g, r[i][0], r[i][1], r[i][2], i == 3 ? PALE : VIOLET, null, 0, i == 0, x + m + p(14), cy + p(46) + i * p(93), a - p(28), p(84));
		// les enchantements
		panneau(g, bx, cy, b, ch, FIN);
		texte(g, "Choisis un enchantement", Suivi.GRAS, bx + p(16), cy + p(23), TITRE);
		droite(g, "Prix du niveau suivant", Suivi.LETTRE, bx + b - p(16), cy + p(23), PALE);
		int choix = e == 0 ? -1 : 0, rh = p(58), pas = p(62), rw = b - p(28), ax = bx + p(14);
		for (int i = 0; i < CHOIX.length; i++) enchantement(g, CHOIX[i], i == choix, ax, cy + p(46) + i * pas, rw, rh);
		int ly = cy + p(46) + 8 * pas + p(2);
		filet(g, ax, ly - p(4), rw);
		marque(g, "livre", ax + p(22), ly + p(28), 24, VIOLET);
		texte(g, "Lire ton livre : Butin II", Suivi.GRAS, ax + p(46), ly + p(17), CLAIR);
		texte(g, "Le livre disparaît", Suivi.FIN, ax + p(46), ly + p(40), PALE);
		prix(g, "150", null, ax + rw - p(12), ly + p(28), ORCLAIR);

		fiche(g, rx, cy, c, ch, e);
	}

	private static void prix(GuiGraphicsExtractor g, String pieces, String poussiere, int droite, int milieu, int c) {
		if (poussiere != null) { droite(g, poussiere, Suivi.GRAS, droite, milieu, 0xFF9FE8FF); piece(g, "poussiere", droite - p(28), milieu, 28); droite -= p(58); }
		droite(g, pieces, Suivi.GRAS, droite, milieu, c);
		objet(g, "gl_piece", droite - large(pieces, Suivi.GRAS) - p(18), milieu, 28);
	}

	private static void enchantement(GuiGraphicsExtractor g, String[] q, boolean ici, int x, int y, int w, int h) {
		int n = Integer.parseInt(q[2]), mx = Integer.parseInt(q[3]);
		boolean non = q[4].equals("0");
		if (ici) { g.fillGradient(x, y, x + w, y + h, 0xC06B5423, 0x603A2D10); cadre(g, x, y, w, h, Suivi.trait(2), OR); }
		else { Suivi.rect(g, x, y, w, h, non ? 0x40060B12 : 0x90060B12); cadre(g, x, y, w, h, Suivi.trait(1), non ? 0xFF182838 : FIN); }
		int l = texte(g, q[0] + (n > 0 ? " " + ROMAIN[n] : ""), Suivi.GRAS, x + p(14), y + p(19), non ? GRIS : n > 0 ? VIOLET : CLAIR);
		texte(g, q[1], Suivi.FIN, x + p(14), y + p(41), non ? 0xFF66727E : DOUX);
		if (non) { signe(g, "cadenas", x + w - p(22), y + h / 2, 18, 0xFF5A6875); return; }
		for (int i = 0; i < mx; i++) { int c = p(9), cx = x + p(14) + l + p(14) + i * p(14), cy = y + p(20) - c / 2; if (i < n) Suivi.rect(g, cx, cy, c, c, VIOLET); else cadre(g, cx, cy, c, c, Suivi.trait(1), 0xFF5F6F9A); }
		prix(g, q[4], q[5], x + w - p(12), y + h / 2, ORCLAIR);
	}

	private static void fiche(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		int mi = x + w / 2, m = p(18), n = w - 2 * m, bx = x + m, by = y + h - p(68);
		panneau(g, x, y, w, h, FIN);
		lueur(g, "halo", mi, y + p(76), 250, 0x80A98BFF);
		piece(g, "epee_bleue", mi, y + p(76), 112);
		if (e == 0) {
			centre(g, "Lame d'Azurine", GRAND, mi, y + p(158), CLAIR);
			centre(g, "Niveau de la pièce : 10", Suivi.FIN, mi, y + p(188), DOUX);
			partie(g, "Elle a déjà", bx, y + p(230), n);
			compare(g, "Tranchant II", "+ 1,5 dégât", null, bx, y + p(264), n);
			filet(g, bx, y + p(283), n);
			compare(g, "Solidité I", "s'use 2 fois moins", null, bx, y + p(302), n);
			partie(g, "Où trouver de la poussière", bx, y + p(350), n);
			lignes(g, "Les créatures en laissent tomber, surtout les plus fortes.", Suivi.FIN, bx, y + p(382), n, p(25), 3, DOUX);
			bouton(g, "Choisis un enchantement", null, bx, by, n, p(50), 2, false);
			return;
		}
		int la = large("Tranchant II", GRAND), lb = large("III", GRAND), tx = mi - (la + lb + p(52)) / 2;
		texte(g, "Tranchant II", GRAND, tx, y + p(162), CLAIR);
		marque(g, "fleche", tx + la + p(26), y + p(164), 24, SIGNE);
		texte(g, "III", GRAND, tx + la + p(52), y + p(162), VIOLET);
		compare(g, "Dégâts en plus", "+ 1,5", "+ 2", bx, y + p(212), n);
		filet(g, bx, y + p(233), n);
		signe(g, "coche", bx + p(10), y + p(254), 18, VERT);
		texte(g, "Réussite sûre, rien ne casse", Suivi.BUT, bx + p(28), y + p(254), VERT);
		partie(g, "Il te faut", bx, y + p(302), n);
		besoin(g, "gl_piece", "Pièces", 315, 12_480, bx, y + p(324), n);
		besoin(g, "poussiere", "Poussière", 2, e == 2 ? 1 : 6, bx, y + p(394), n);
		if (e == 2) { lignes(g, "Les créatures en laissent tomber, surtout les plus fortes.", Suivi.FIN, bx, y + p(484), n, p(25), 2, DOUX); bouton(g, "Il manque 1 poussière", null, bx, by, n, p(50), 2, false); return; }
		bouton(g, "Passer à Tranchant III", null, bx, by, n, p(50), 1, false);
		centre(g, "Effacer Tranchant, 120 pièces", Suivi.FIN, mi, by - p(30), SIGNE);
	}
}
