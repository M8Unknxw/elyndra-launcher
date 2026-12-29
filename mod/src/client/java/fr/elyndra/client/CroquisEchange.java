package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis de l'échange. Croquis.etat : 0 en cours, 1 elle est d'accord, 2 les deux (compte à rebours), 3 elle a changé son offre. */
final class CroquisEchange extends Croquis.Ecran {
	private record Lot(String quoi, int n) {}
	private static Lot l(String q, int n) { return new Lot(q, n); }
	private static final Lot[] DONNE = { l("epee_rose", 1), l("eclat_rose", 24), l("plat_tourte_doree", 6), l("mc:golden_apple", 2) },
		RECOIT = { l("coeur_braise", 1), l("grand_elixir", 4), l("soie_lavelune", 16) }, CHANGE = { l("sel", 1), l("grand_elixir", 4), l("soie_lavelune", 16) },
		SAC = { l("heaume_veilleur", 1), l("cuissots_veilleur", 1), l("eclat_bleu", 41), l("fil_lavelune", 12), l("mc:diamond", 7), l("mc:iron_ingot", 38), l("nacre", 5), l("plume_animee", 3), l("mc:ender_pearl", 9),
			l("petale_braise", 20), l("clochette_givre", 11), l("tisane_givre", 3), l("elixir_ombrelys", 2), l("girolle", 14), l("myrtilles", 32), null, l("mc:oak_log", 64), l("mc:cobblestone", 64),
			l("croc_dore", 6), null, l("noyau_golem", 1), null, null, l("mc:bread", 12), null, null, null,
			l("jq_baguette", 1), l("epee_bleue", 1), l("pioche_rose", 1), l("mc:torch", 48), l("plat_soupe_carotte", 5), null, null, l("mc:water_bucket", 1), l("ui_grimoire", 1) };
	private static final int L = 1060, H = 706, C = 58, K = 60;

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(14), m = p(18), e = Croquis.etat;
		boolean moi = e == 2, elle = e == 1 || e == 2;
		fenetre(g, x, y, w, h, moi ? VERT : e == 3 ? ORANGE : BORD);
		signe(g, "echange", x + p(36), y + p(31), 24, ORCLAIR);
		texte(g, "Échange avec Lunaria", GRAND, x + p(60), y + p(31), TITRE);
		signe(g, "croix", x + w - p(30), y + p(31), 18, DOUX);
		int pw = (w - 2 * m - p(56)) / 2, ph = p(318), py = y + p(62), dx = x + w - m - pw;
		cote(g, x + m, py, pw, ph, true, "Kael", 1, "Pyromancien, niveau 31", DONNE, 500, moi, e);
		cote(g, dx, py, pw, ph, false, "Lunaria", 2, "Nécromancien, niveau 26", e == 3 ? CHANGE : RECOIT, 1200, elle, e);
		signe(g, "echange", x + w / 2, py + p(178), 34, moi ? VERT : e == 3 ? ORANGE : SIGNE);

		// mon sac
		int by = py + ph + p(14), bh = h - (by - y) - m, bw = p(9 * C + 28);
		panneau(g, x + m, by, bw, bh, FIN);
		texte(g, "Ton sac", Suivi.GRAS, x + m + p(16), by + p(20), TITRE);
		if (!moi) droite(g, "Clique un objet pour le poser", Suivi.LETTRE, x + m + bw - p(16), by + p(20), PALE);
		for (int i = 0; i < 36; i++) {
			int cx = x + m + p(14) + i % 9 * p(C), cy = by + p(38) + i / 9 * p(C) + (i >= 27 ? p(8) : 0);
			cellule(g, cx, cy, p(C) - p(4), 0xFF263A50, false);
			lot(g, SAC[i], cx, cy, p(C) - p(4));
		}
		action(g, x + m + bw + p(14), by, w - 2 * m - bw - p(14), bh, e);
		if (e == 1) bulle(g, dx + p(24) + p(18), py + p(106) + p(K) + p(2), "Cœur de braise", 4, "Il bat encore, chaud comme une forge");
	}

	private static void lot(GuiGraphicsExtractor g, Lot l, int x, int y, int c) {
		if (l == null) return;
		objet(g, l.quoi, x + c / 2, y + c / 2, 48);
		nombre(g, l.n, x, y, c);
	}

	/** Un côté de la table. */
	private static void cote(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean moi, String nom, int voie, String sous, Lot[] lots, int pieces, boolean accord, int e) {
		boolean change = !moi && e == 3;
		int c = accord ? VERT : change ? ORANGE : VOIES[voie], tete = p(66);
		panneau(g, x, y, w, h, accord || change ? c : LISERE);
		if (accord) Suivi.encadre(g, x, y, w, h, Suivi.trait(2), c);
		g.fillGradient(x, y, x + w, y + tete, 0x42000000 | c & 0xFFFFFF, 0x06000000 | c & 0xFFFFFF);
		embleme(g, voie, x + p(12), y + p(9), p(48));
		texte(g, nom, Suivi.GRAS, x + p(72), y + p(22), CLAIR);
		texte(g, sous, Suivi.FIN, x + p(72), y + p(46), VOIES[voie]);
		etiquette(g, accord ? "D'accord" : moi ? "À toi" : "Réfléchit", accord ? "coche" : "attente", x + w - p(14), y + p(33), accord ? VERT : DOUX, accord);
		texte(g, moi ? "Tu donnes" : "Tu reçois", Suivi.FIN, x + p(24), y + p(86), DOUX);
		droite(g, lots.length + " sur 12", Suivi.LETTRE, x + w - p(24), y + p(86), PALE);
		int k = p(K), pas = (w - 2 * p(24) - k) / 5;
		for (int i = 0; i < 12; i++) {
			int cx = x + p(24) + i % 6 * pas, cy = y + p(106) + i / 6 * (k + p(10));
			boolean neuf = change && i == 0;
			cellule(g, cx, cy, k, i < lots.length ? 0xFF3F627F : 0xFF1C2C3D, false);
			if (neuf) { Suivi.rect(g, cx, cy, k, k, 0x38FFB25E); Suivi.encadre(g, cx, cy, k, k, Suivi.trait(3), ORANGE); }
			if (i < lots.length) lot(g, lots[i], cx, cy, k);
			if (neuf) { int r = p(24); Suivi.rect(g, cx + k - r + p(6), cy - p(8), r, r, 0xFF2A1A08); Suivi.encadre(g, cx + k - r + p(6), cy - p(8), r, r, Suivi.trait(1), ORANGE); signe(g, "alerte", cx + k - r / 2 + p(6), cy - p(8) + r / 2, 18, ORANGE); }
		}
		int ly = y + h - p(62), lh = p(46), lx = x + p(24), lw = w - p(48);
		Suivi.rect(g, lx, ly, lw, lh, 0xB0060B12);
		Suivi.encadre(g, lx, ly, lw, lh, Suivi.trait(1), FIN);
		objet(g, "gl_piece", lx + p(26), ly + lh / 2, 28);
		texte(g, argent(pieces) + " pièces", Suivi.GRAS, lx + p(50), ly + lh / 2, ORCLAIR);
		if (moi && !accord) { int bw = p(112), bh = p(30); bouton(g, "Changer", null, lx + lw - bw - p(8), ly + (lh - bh) / 2, bw, bh, 0, false); }
	}

	/** Où on en est, et les deux boutons. */
	private static void action(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		int c = e == 2 ? VERT : e == 3 ? ORANGE : LISERE, m = x + w / 2, bx = x + p(20), bw = w - p(40);
		panneau(g, x, y, w, h, e == 2 || e == 3 ? c : FIN);
		texte(g, "Dans ta bourse", Suivi.FIN, bx, y + p(24), DOUX);
		int l = large("12 480", Suivi.GRAS);
		droite(g, "12 480", Suivi.GRAS, x + w - p(20), y + p(24), ORCLAIR);
		objet(g, "gl_piece", x + w - p(20) - l - p(18), y + p(24), 28);
		filet(g, bx, y + p(46), bw);
		int hb = p(50), by = y + h - p(54) - hb;
		if (e == 2) {
			centre(g, "Échange dans", Suivi.BUT, m - p(24), y + p(97), CLAIR);
			texte(g, "2", SOMME, m - p(24) + large("Échange dans", Suivi.BUT) / 2 + p(14), y + p(95), VERT);
			barre(g, bx, y + p(136), bw, p(10), .62, VERT);
			bouton(g, "Attends, je change d'avis", null, bx, by, bw, hb, 0, false);
		} else {
			String[] t = e == 0 ? new String[] { "Posez ce que vous échangez", "Rien ne part avant l'accord des deux" } : e == 1 ? new String[] { "Lunaria est d'accord", "Regarde ce que tu reçois, puis accepte" } : new String[] { "Lunaria a changé son offre", "Retiré : Cœur de braise" };
			int tc = e == 0 ? CLAIR : e == 1 ? VERT : ORANGE, tl = large(t[0], Suivi.GRAS), s = e == 0 ? 0 : p(34);
			if (e > 0) signe(g, e == 1 ? "coche" : "alerte", m - (tl + s) / 2 + p(12), y + p(84), 24, tc);
			texte(g, t[0], Suivi.GRAS, m - (tl + s) / 2 + s, y + p(84), tc);
			centre(g, t[1], Suivi.FIN, m, y + p(114), e == 3 ? CLAIR : DOUX);
			bouton(g, e == 3 ? "Regarde bien..." : "Accepter l'échange", e == 3 ? null : "coche", bx, by, bw, hb, e == 3 ? 2 : 1, e == 1);
			if (e == 3) { int b = Suivi.trait(2); Suivi.rect(g, bx + b, by + hb - b - p(5), (int) ((bw - 2 * b) * .45), p(5), ORANGE); }
		}
		centre(g, "Annuler", Suivi.FIN, m, y + h - p(27), DOUX);
	}
}
