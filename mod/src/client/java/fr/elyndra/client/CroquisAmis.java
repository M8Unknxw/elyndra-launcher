package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis des amis et du groupe (touche H). Croquis.etat : 0 amis, 1 demandes, 2 groupe, 3 pas de groupe, 4 aucun ami. */
final class CroquisAmis extends Croquis.Ecran {
	private static final int L = 820, H = 716;
	private static final String[] METIERS = { "Elin éveillé", "Pyromancien", "Nécromancien", "Guérisseur", "Druide" };

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(34), m = p(20), quel = e == 1 ? 1 : e == 2 || e == 3 ? 2 : 0;
		fenetre(g, x, y, w, h, BORD);
		signe(g, "groupe", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, "Amis et groupe", GRAND, x + p(62), y + p(32), TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, DOUX);
		String[] on = { "Amis", "Demandes", "Groupe" };
		int oy = y + p(60), oh = p(48), ow = (w - 2 * m) / 3, cw = w - 2 * m;
		Suivi.rect(g, x + m, oy + oh, cw, Suivi.trait(1), LISERE);
		for (int i = 0; i < 3; i++) {
			boolean la = quel == i, pastille = i == 1 && e != 4;
			int ox = x + m + i * ow, tl = large(on[i], la ? Suivi.GRAS : Suivi.BUT), d = ox + (ow - tl - (pastille ? p(34) : 0)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			texte(g, on[i], la ? Suivi.GRAS : Suivi.BUT, d, oy + oh / 2, la ? CLAIR : DOUX);
			if (pastille) { int r = p(24), px = d + tl + p(10); Suivi.rect(g, px, oy + (oh - r) / 2, r, r, 0xFFB3402E); centre(g, "2", Suivi.LETTRE, px + r / 2, oy + oh / 2, 0xFFFFFFFF); }
		}
		int by = oy + oh + p(16), bh = h - (by - y) - m, bx = x + m;
		switch (e) {
			case 0 -> amis(g, bx, by, cw, bh);
			case 1 -> demandes(g, bx, by, cw, bh);
			case 2 -> groupe(g, bx, by, cw, bh);
			case 3 -> vide(g, bx, by, cw, bh, "groupe", "Tu joues en solo", "En groupe, les soins passent, les coups non.", "Inviter un ami");
			default -> { ajouter(g, bx, by, cw); vide(g, bx, by + p(62), cw, bh - p(62), "perso", "Ta liste est vide", "Ajoute les joueurs avec qui tu aimes partir à l'aventure.", null); }
		}
	}

	private static void ajouter(GuiGraphicsExtractor g, int x, int y, int w) {
		int h = p(46), b = p(130);
		Suivi.rect(g, x, y, w - b - p(10), h, 0xD0050A11); cadre(g, x, y, w - b - p(10), h, Suivi.trait(1), BORD);
		signe(g, "loupe", x + p(26), y + h / 2, 18, SIGNE);
		texte(g, "Le pseudo d'un joueur", Suivi.BUT, x + p(48), y + h / 2, PALE);
		bouton(g, "Ajouter", "plus", x + w - b, y, b, h, 0, false);
	}
	private static void vide(GuiGraphicsExtractor g, int x, int y, int w, int h, String signe, String a, String b, String bouton) {
		panneau(g, x, y, w, h, FIN);
		int mi = x + w / 2, c = y + h / 2 - (bouton == null ? p(6) : p(40));
		signe(g, signe, mi, c - p(50), 34, SIGNE);
		centre(g, a, GRAND, mi, c, CLAIR);
		centre(g, b, Suivi.FIN, mi, c + p(36), DOUX);
		if (bouton != null) bouton(g, bouton, "plus", mi - p(130), c + p(74), p(260), p(50), 1, false);
	}
	private static void rang(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord) { Suivi.rect(g, x, y, w, h, 0x8C0E1927); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	private static void icone(GuiGraphicsExtractor g, String s, int x, int y, int h, int c) { int k = p(36); cadre(g, x, y + (h - k) / 2, k, k, Suivi.trait(1), 0xFF2B4258); signe(g, s, x + k / 2, y + h / 2, 18, c); }

	/** peau, pseudo, Voie, niveau, état (« ! » : en jeu, « + » : dans mon groupe, sinon depuis quand). */
	private static final String[][] AMIS = { { "slim/sunny", "Lunaria", "2", "26", "+" }, { "wide/noor", "Oriane", "3", "34", "+" }, { "wide/efe", "Tibor", "1", "19", "!" }, { "slim/zuri", "Maelis", "4", "22", "!" }, { "wide/ari", "Aubrac", "0", "7", "!" }, { "slim/alex", "Selene", "", "", "hier" }, { "wide/steve", "Bastien", "", "", "il y a 2 jours" } };

	private static void amis(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		ajouter(g, x, y, w);
		int yy = y + p(68), rh = p(56);
		partie(g, "En jeu, 5", x, yy, w);
		yy += p(18);
		for (int i = 0; i < AMIS.length; i++) {
			String[] a = AMIS[i];
			if (i == 5) { partie(g, "Absents, 2", x, yy + p(16), w); yy += p(34); }
			boolean la = i < 5, avec = a[4].equals("+");
			rang(g, x, yy, w, rh, la ? 0xFF2A4A66 : 0xFF1A2938);
			tete(g, a[0], x + p(10), yy + (rh - Math.round(p(36) / 8F) * 8) / 2, p(36), la ? VERT : 0xFF2B3947);
			texte(g, a[1], Suivi.GRAS, x + p(62), yy + p(18), la ? CLAIR : GRIS);
			texte(g, la ? METIERS[a[2].charAt(0) - '0'] + ", niveau " + a[3] : "Vu " + a[4], Suivi.FIN, x + p(62), yy + p(40), la ? VOIES[a[2].charAt(0) - '0'] : PALE);
			int d = x + w - p(8) - p(36);
			signe(g, "croix", d + p(18), yy + rh / 2, 18, 0xFF4A6178);
			icone(g, "perso", d -= p(40), yy, rh, SIGNE);
			if (avec) { etiquette(g, "En groupe", "coche", d - p(12), yy + rh / 2, VERT, false); }
			else if (la) bouton(g, "Inviter", null, d - p(122), yy + (rh - p(36)) / 2, p(110), p(36), 0, i == 2);
			yy += rh + p(6);
		}
	}

	private static void demandes(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		partie(g, "Reçues, 2", x, y + p(12), w);
		String[][] r = { { "slim/ari", "Isild", "0" }, { "wide/kai", "Corvin", "0" }, { "slim/noor", "Thalia", "1" } };
		int yy = y + p(34), rh = p(68);
		for (int i = 0; i < 3; i++) {
			boolean env = i == 2;
			if (env) { partie(g, "Envoyée, 1", x, yy + p(26), w); yy += p(48); }
			rang(g, x, yy, w, rh, env ? 0xFF1A2938 : 0xFF2A4A66);
			tete(g, r[i][0], x + p(14), yy + (rh - Math.round(p(40) / 8F) * 8) / 2, p(40), env ? 0xFF2B3947 : OR);
			texte(g, r[i][1], Suivi.GRAS, x + p(72), yy + p(23), CLAIR);
			texte(g, env ? "N'a pas encore répondu" : "Veut être ton ami", Suivi.FIN, x + p(72), yy + p(47), env ? PALE : ORCLAIR);
			int bh = p(40), b = yy + (rh - bh) / 2;
			if (env) bouton(g, "Annuler", null, x + w - p(126), b, p(112), bh, 3, false);
			else { bouton(g, "Refuser", null, x + w - p(126), b, p(112), bh, 3, false); bouton(g, "Accepter", "coche", x + w - p(276), b, p(140), bh, 1, false); }
			yy += rh + p(8);
		}
		centre(g, "Un refus ne prévient personne", Suivi.FIN, x + w / 2, y + h - p(14), PALE);
	}

	private static void groupe(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		partie(g, "Ton groupe, 4 sur 5", x, y + p(12), w);
		// pseudo, Voie, niveau, vie, vie en tout, état
		String[][] r = { { "Kael", "1", "31", "26", "26", "Toi" }, { "Lunaria", "2", "26", "9", "24", "Tout près" }, { "Oriane", "3", "34", "28", "28", "À 45 blocs" }, { "Bastien", "4", "20", "", "", "Absent, sa place est gardée" } };
		int yy = y + p(34), rh = p(78);
		for (int i = 0; i < 4; i++) {
			String[] a = r[i];
			boolean la = !a[3].isEmpty();
			int v = a[1].charAt(0) - '0';
			rang(g, x, yy, w, rh, i == 0 ? 0xFF8A6D30 : la ? 0xFF2A4A66 : 0xFF1A2938);
			embleme(g, v, x + p(12), yy + (rh - p(54)) / 2, p(54));
			int tl = texte(g, a[0], Suivi.GRAS, x + p(80), yy + p(26), la ? CLAIR : GRIS);
			if (i == 0) signe(g, "couronne", x + p(80) + tl + p(20), yy + p(25), 18, OR);
			texte(g, METIERS[v] + ", niveau " + a[2], Suivi.FIN, x + p(80), yy + p(52), la ? VOIES[v] : GRIS);
			int bx = x + p(330), bw = p(270);
			if (la) {
				double part = Double.parseDouble(a[3]) / Double.parseDouble(a[4]);
				texte(g, a[5], Suivi.FIN, bx, yy + p(26), i == 0 ? ORCLAIR : DOUX);
				droite(g, a[3] + " sur " + a[4], Suivi.FIN, bx + bw, yy + p(26), CLAIR);
				barre(g, bx, yy + p(43), bw, p(14), part, part < .4 ? 0xFFFF7A5E : VERT);
			} else texte(g, a[5], Suivi.FIN, bx, yy + rh / 2, GRIS);
			if (i > 0) bouton(g, "Exclure", null, x + w - p(114), yy + (rh - p(36)) / 2, p(100), p(36), 3, false);
			yy += rh + p(8);
		}
		// la place libre
		int bh = p(50);
		Suivi.rect(g, x, yy, w, bh, 0x60060B12); cadre(g, x, yy, w, bh, Suivi.trait(1), 0xFF1F3347);
		String s = "Inviter un ami";
		int l = large(s, Suivi.BUT);
		signe(g, "plus", x + (w - l) / 2 - p(18), yy + bh / 2, 18, SIGNE);
		texte(g, s, Suivi.BUT, x + (w - l) / 2, yy + bh / 2, SIGNE);
		int q = p(180), by = y + h - p(42);
		texte(g, "Entre vous, les soins passent, les coups non", Suivi.FIN, x, by + p(21), PALE);
		bouton(g, "Quitter le groupe", null, x + w - q, by, q, p(42), 0, false);
	}
}
