package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis de l'argent, à côté du joueur, un peu tourné comme le menu. Croquis.etat : 0 donner, 1 demander, 2 pas assez, 3 rien d'écrit, 4 demande envoyée. */
final class CroquisArgent extends Croquis.Ecran {
	private static final int L = 420, H = 432, BOURSE = 12_480;

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = Croquis.etat == 4 ? p(236) : p(H), x = le / 2 + p(196), y = (int) (he * .24), k = Polices.echelle();
		Relief.Plan a = Relief.mettre(Relief.Plan.de(x / (double) k, (y + h * .45) / k, p(1100) / (double) k, 13, 0));
		try { tout(g, x, y, w, h, Croquis.etat); } finally { Relief.mettre(a); }
	}

	private static void tout(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		boolean demande = e == 1 || e == 4;
		int somme = e == 2 ? 15_000 : e == 3 ? 0 : 500, mx = x + p(20), mw = w - p(40), v = VOIES[2];
		fenetre(g, x, y, w, h, v);
		embleme(g, 2, x + p(14), y + p(12), p(48));
		texte(g, "Lunaria", Suivi.GRAS, x + p(74), y + p(25), CLAIR);
		texte(g, "Nécromancien, niveau 26", Suivi.FIN, x + p(74), y + p(49), v);
		signe(g, "croix", x + w - p(28), y + p(28), 18, DOUX);
		if (e == 4) {
			signe(g, "attente", x + w / 2, y + p(98), 34, ORCLAIR);
			centre(g, "Tu demandes 500 pièces", Suivi.GRAS, x + w / 2, y + p(132), CLAIR);
			centre(g, "Lunaria n'a pas encore répondu", Suivi.FIN, x + w / 2, y + p(158), DOUX);
			bouton(g, "Laisser tomber", null, mx, y + h - p(58), mw, p(40), 0, false);
			return;
		}
		// donner ou demander
		int oy = y + p(76), oh = p(42), ow = mw / 2;
		for (int i = 0; i < 2; i++) {
			boolean la = demande == (i == 1);
			int ox = mx + i * ow;
			if (la) g.fillGradient(ox, oy, ox + ow, oy + oh, 0xFF6B5423, 0xFF33280D); else Suivi.rect(g, ox, oy, ow, oh, 0xB0060B12);
			centre(g, i == 0 ? "Donner" : "Demander", la ? Suivi.GRAS : Suivi.BUT, ox + ow / 2, oy + oh / 2, la ? 0xFFFFF3D0 : PALE);
		}
		cadre(g, mx, oy, mw, oh, Suivi.trait(1), LISERE);
		cadre(g, mx + (demande ? ow : 0), oy, ow, oh, Suivi.trait(2), OR);
		// la somme
		int sy = oy + oh + p(14), sh = p(76), non = e == 2 ? REFUS : e == 3 ? PALE : ORCLAIR;
		Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
		cadre(g, mx, sy, mw, sh, Suivi.trait(e == 2 ? 2 : 1), e == 2 ? REFUS : BORD);
		objet(g, "gl_piece", mx + p(38), sy + sh / 2, 40);
		int l = texte(g, argent(somme), SOMME, mx + p(72), sy + sh / 2, non);
		Suivi.rect(g, mx + p(72) + l + p(6), sy + p(20), Suivi.trait(2), sh - p(40), SIGNE);
		droite(g, "pièces", Suivi.BUT, mx + mw - p(16), sy + sh / 2, DOUX);
		// les jetons
		String[] j = { "+ 10", "+ 100", "+ 1 000", "Effacer" };
		int jy = sy + sh + p(10), jw = (mw - 3 * p(8)) / 4;
		for (int i = 0; i < 4; i++) bouton(g, j[i], null, mx + i * (jw + p(8)), jy, jw, p(38), i == 3 ? 3 : 0, i == 1 && e == 0);
		// avant, après
		int ay = jy + p(38) + p(26), reste = demande ? BOURSE + somme : BOURSE - somme;
		texte(g, "Dans ta bourse", Suivi.FIN, mx, ay, DOUX);
		droite(g, argent(BOURSE), Suivi.GRAS, mx + mw, ay, CLAIR);
		texte(g, reste < 0 ? "Il te manque" : demande ? "Tu auras" : "Il te restera", Suivi.FIN, mx, ay + p(28), reste < 0 ? REFUS : DOUX);
		droite(g, argent(Math.abs(reste)), Suivi.GRAS, mx + mw, ay + p(28), reste < 0 ? REFUS : ORCLAIR);
		// valider
		int by = ay + p(50), bh = p(48);
		bouton(g, e == 2 ? "Pas assez de pièces" : e == 3 ? "Choisis une somme" : (demande ? "Demander " : "Donner ") + argent(somme) + " pièces", null, mx, by, mw, bh, e == 2 || e == 3 ? 2 : 1, false);
		centre(g, demande ? "Lunaria devra dire oui" : "Lunaria les reçoit tout de suite", Suivi.LETTRE, x + w / 2, by + bh + p(18), PALE);
	}
}
