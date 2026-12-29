package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis de la mise d'un duel, à côté du joueur. Croquis.etat : 0 sans mise, 1 avec mise, 2 trop, 3 demande envoyée, 4 on te défie. */
final class CroquisDuel extends Croquis.Ecran {
	private static final int L = 420, LIMITE = 8_000;
	private static final int[] H = { 416, 440, 440, 270, 434 };

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H[e]), x = le / 2 + p(196), y = (int) (he * .24), k = Polices.echelle();
		Relief.Plan a = Relief.mettre(Relief.Plan.de(x / (double) k, (y + h * .45) / k, p(1100) / (double) k, 13, 0));
		try {
			fenetre(g, x, y, w, h, VOIES[2]);
			embleme(g, 2, x + p(14), y + p(12), p(48));
			texte(g, "Lunaria", Suivi.GRAS, x + p(74), y + p(25), CLAIR);
			texte(g, "Nécromancien, niveau 26", Suivi.FIN, x + p(74), y + p(49), VOIES[2]);
			if (e != 4) signe(g, "croix", x + w - p(28), y + p(28), 18, DOUX);
			if (e < 3) choisir(g, x, y, w, h, e); else if (e == 3) envoyee(g, x, y, w, h); else defi(g, x, y, w, h);
		} finally { Relief.mettre(a); }
	}

	/** Les règles, en trois lignes. */
	private static void regles(GuiGraphicsExtractor g, String[] s, int x, int y) {
		for (int i = 0; i < s.length; i++) { signe(g, "coche", x + p(9), y + i * p(30), 18, VERT); texte(g, s[i], Suivi.FIN, x + p(30), y + i * p(30), CLAIR); }
	}

	private static void choisir(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		boolean mise = e > 0, trop = e == 2;
		int mx = x + p(20), mw = w - p(40), somme = trop ? 15_000 : 500, oy = y + p(76), oh = p(42), ow = mw / 2, m = x + w / 2;
		for (int i = 0; i < 2; i++) {
			boolean la = mise == (i == 1);
			int ox = mx + i * ow;
			if (la) g.fillGradient(ox, oy, ox + ow, oy + oh, 0xFF6B5423, 0xFF33280D); else Suivi.rect(g, ox, oy, ow, oh, 0xB0060B12);
			centre(g, i == 0 ? "Sans mise" : "Avec mise", la ? Suivi.GRAS : Suivi.BUT, ox + ow / 2, oy + oh / 2, la ? 0xFFFFF3D0 : PALE);
		}
		cadre(g, mx, oy, mw, oh, Suivi.trait(1), LISERE);
		cadre(g, mx + (mise ? ow : 0), oy, ow, oh, Suivi.trait(2), OR);
		int sy = oy + oh + p(14), by = y + h - p(82), bh = p(48);
		if (!mise) {
			CroquisGrimoire.sort(g, "duel", mx + p(28), sy + p(30), 48, false);
			texte(g, "Duel de magie", GRAND, mx + p(66), sy + p(19), TITRE);
			texte(g, "Pour l'honneur, rien à perdre", Suivi.FIN, mx + p(66), sy + p(48), DOUX);
			filet(g, mx, sy + p(74), mw);
			regles(g, new String[] { "Vos baguettes, et rien d'autre", "Fini quand il reste un cœur", "Personne ne meurt" }, mx + p(6), sy + p(98));
			bouton(g, "Défier Lunaria", null, mx, by, mw, bh, 1, false);
			centre(g, "Lunaria devra dire oui", Suivi.LETTRE, m, by + bh + p(18), PALE);
			return;
		}
		int sh = p(76);
		Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
		cadre(g, mx, sy, mw, sh, Suivi.trait(trop ? 2 : 1), trop ? REFUS : BORD);
		objet(g, "gl_piece", mx + p(38), sy + sh / 2, 40);
		int l = texte(g, argent(somme), SOMME, mx + p(72), sy + sh / 2, trop ? REFUS : ORCLAIR);
		Suivi.rect(g, mx + p(72) + l + p(6), sy + p(20), Suivi.trait(2), sh - p(40), SIGNE);
		droite(g, "chacun", Suivi.BUT, mx + mw - p(16), sy + sh / 2, DOUX);
		String[] j = { "+ 10", "+ 100", "+ 1 000", "Effacer" };
		int jy = sy + sh + p(10), jw = (mw - 3 * p(8)) / 4, ay = jy + p(38) + p(28);
		for (int i = 0; i < 4; i++) bouton(g, j[i], null, mx + i * (jw + p(8)), jy, jw, p(38), i == 3 ? 3 : 0, i == 1 && !trop);
		texte(g, "Le gagnant emporte", Suivi.FIN, mx, ay, trop ? GRIS : CLAIR);
		if (trop) droite(g, "-", Suivi.GRAS, mx + mw, ay, GRIS); else droite(g, argent(2L * somme), Suivi.GRAS, mx + mw, ay, ORCLAIR);
		texte(g, "Mise la plus haute", Suivi.FIN, mx, ay + p(30), trop ? REFUS : DOUX);
		droite(g, argent(LIMITE), Suivi.GRAS, mx + mw, ay + p(30), trop ? REFUS : CLAIR);
		bouton(g, trop ? "Trop haut" : "Défier pour " + argent(somme) + " pièces", null, mx, by, mw, bh, trop ? 2 : 1, false);
		centre(g, trop ? "Choisis une somme plus petite" : "Rien n'est pris si Lunaria refuse", Suivi.LETTRE, m, by + bh + p(18), PALE);
	}

	private static void temps(GuiGraphicsExtractor g, int x, int y, int w) {
		barre(g, x, y, w, p(8), 18 / 25.0, SIGNE);
		centre(g, "encore 18 secondes", Suivi.LETTRE, x + w / 2, y + p(24), PALE);
	}

	private static void envoyee(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = x + w / 2, mx = x + p(20), mw = w - p(40);
		signe(g, "attente", m, y + p(88), 34, ORCLAIR);
		centre(g, "Tu défies Lunaria, 500 pièces chacun", Suivi.GRAS, m, y + p(118), CLAIR);
		centre(g, "Lunaria n'a pas encore répondu", Suivi.FIN, m, y + p(145), DOUX);
		temps(g, mx, y + p(168), mw);
		bouton(g, "Laisser tomber", null, mx, y + h - p(58), mw, p(40), 0, false);
	}

	private static void defi(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int mx = x + p(20), mw = w - p(40), sy = y + p(78), sh = p(84);
		CroquisGrimoire.sort(g, "duel", mx + p(26), sy + p(22), 48, false);
		texte(g, "Te défie en duel de magie", Suivi.GRAS, mx + p(62), sy + p(22), TITRE);
		sy += p(54);
		Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
		cadre(g, mx, sy, mw, sh, Suivi.trait(1), LISERE);
		texte(g, "Chacun met", Suivi.FIN, mx + p(16), sy + p(25), DOUX);
		droite(g, "500 pièces", Suivi.GRAS, mx + mw - p(16), sy + p(25), CLAIR);
		texte(g, "Le gagnant emporte", Suivi.FIN, mx + p(16), sy + p(58), DOUX);
		int l = large("1 000 pièces", Suivi.GRAS);
		droite(g, "1 000 pièces", Suivi.GRAS, mx + mw - p(16), sy + p(58), ORCLAIR);
		objet(g, "gl_piece", mx + mw - p(16) - l - p(18), sy + p(58), 28);
		regles(g, new String[] { "Vos baguettes, et rien d'autre", "Fini quand il reste un cœur", "Égalité : chacun reprend sa mise" }, mx + p(6), sy + sh + p(26));
		int by = y + h - p(106), bw = (mw - p(12)) / 2;
		bouton(g, "Accepter", "coche", mx, by, bw, p(48), 1, false);
		bouton(g, "Refuser", null, mx + bw + p(12), by, mw - bw - p(12), p(48), 0, false);
		temps(g, mx, by + p(64), mw);
	}
}
