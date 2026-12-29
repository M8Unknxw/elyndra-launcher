package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Croquis de la forge. Croquis.etat : 0 choisir, 1 améliorer, 2 réussi, 3 pas encore prêt, 4 il manque des matériaux, 5 réparer. */
final class CroquisForge extends Croquis.Ecran {
	private static final int L = 1180, H = 700;
	private static final List<String> OBJETS = List.of("epee_bleue", "plastron", "heaume", "sabatons", "cuissots", "pioche_rose", "eclat_bleu", "baguette", "pierre", "poussiere", "ectoplasme"), SIGNES = List.of("fleche", "marteau", "cle", "glyphe", "livre");

	// ---- outils partagés avec le Maître des glyphes
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/forge_" + n + ".png"); }
	/** Un objet de la planche de la forge (28, 48, 112, 176), sinon de la planche commune. */
	static void piece(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille) {
		int i = OBJETS.indexOf(nom), t = p(taille);
		if (i < 0) { objet(g, nom, cx, cy, taille); return; }
		g.blit(RenderPipelines.GUI_TEXTURED, image("objets_" + taille + "_" + Polices.echelle()), cx - t / 2, cy - t / 2, (float) (i * t), 0F, t, t, t, t, OBJETS.size() * t, t, 0xFFFFFFFF);
	}
	static void marque(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int i = SIGNES.indexOf(nom), t = p(taille);
		if (i < 0) { signe(g, nom, cx, cy, taille, c); return; }
		g.blit(RenderPipelines.GUI_TEXTURED, image("signes_" + taille + "_" + Polices.echelle()), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, SIGNES.size() * (t + 2), t, c);
	}
	static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int taille, int c) { int t = p(taille); g.blit(RenderPipelines.GUI_TEXTURED, image(quoi), cx - t / 2, cy - t / 2, 0F, 0F, t, t, 256, 256, 256, 256, c); }
	/** « avant, flèche, après » centré. */
	static void passage(GuiGraphicsExtractor g, String a, String b, int cx, int milieu, int ca, int cb) {
		int la = large(a, SOMME), lb = large(b, SOMME), f = p(34), e = p(18), x = cx - (la + lb + f + 2 * e) / 2;
		texte(g, a, SOMME, x, milieu, ca);
		marque(g, "fleche", x + la + e + f / 2, milieu + p(2), 34, SIGNE);
		texte(g, b, SOMME, x + la + 2 * e + f, milieu, cb);
	}
	/** Une ligne d'avant et d'après. */
	static void compare(GuiGraphicsExtractor g, String quoi, String a, @Nullable String b, int x, int milieu, int w) {
		texte(g, quoi, Suivi.BUT, x, milieu, DOUX);
		if (b == null) { droite(g, a, Suivi.GRAS, x + w, milieu, CLAIR); return; }
		droite(g, b, Suivi.GRAS, x + w, milieu, VERT);
		int d = x + w - p(78);
		marque(g, "fleche", d, milieu + p(1), 18, SIGNE);
		droite(g, a, Suivi.GRAS, d - p(18), milieu, CLAIR);
	}
	/** Une chose à payer : ce qu'il faut, ce qu'on a. */
	static void besoin(GuiGraphicsExtractor g, String image, String nom, long faut, long a, int x, int y, int w) {
		boolean ok = a >= faut;
		int h = p(62), my = y + h / 2;
		Suivi.rect(g, x, y, w, h, 0xB0060B12); cadre(g, x, y, w, h, Suivi.trait(1), ok ? FIN : 0xFF9C5A48);
		piece(g, image, x + p(34), my, image.equals("gl_piece") ? 40 : 48);
		texte(g, nom, Suivi.BUT, x + p(68), my - p(12), CLAIR);
		texte(g, "Tu en as " + argent(a), Suivi.FIN, x + p(68), my + p(12), ok ? DOUX : REFUS);
		signe(g, ok ? "coche" : "croix", x + w - p(20), my, 18, ok ? VERT : REFUS);
		droite(g, argent(faut), Suivi.GRAS, x + w - p(38), my, ok ? ORCLAIR : REFUS);
	}
	/** La réussite, toujours sûre, et ce qu'on risque. */
	static void promesse(GuiGraphicsExtractor g, String mot, String suite, int x, int y, int w) {
		int h = p(116);
		g.fillGradient(x, y, x + w, y + h, 0x3C1F6B3C, 0x101F6B3C); cadre(g, x, y, w, h, Suivi.trait(1), 0xFF3F8F5C);
		int a = large("100 %", SOMME), b = large(mot, Suivi.GRAS), d = x + (w - a - b - p(14)) / 2;
		texte(g, "100 %", SOMME, d, y + p(38), VERT);
		texte(g, mot, Suivi.GRAS, d + a + p(14), y + p(41), CLAIR);
		centre(g, suite, Suivi.FIN, x + w / 2, y + p(86), DOUX);
	}
	static void onglets(GuiGraphicsExtractor g, String[] noms, String[] signes, int la, int x, int y, int w, int large) {
		int h = p(48), o = w / noms.length;
		Suivi.rect(g, x, y + h, large, Suivi.trait(1), LISERE);
		for (int i = 0; i < noms.length; i++) {
			boolean ici = i == la;
			int ox = x + i * o, a = ox + (o - large(noms[i], ici ? Suivi.GRAS : Suivi.BUT) - p(34)) / 2;
			if (ici) { g.fillGradient(ox, y, ox + o, y + h, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, y + h - p(2), o, p(3), OR); }
			marque(g, signes[i], a + p(12), y + h / 2, 24, ici ? ORCLAIR : SIGNE);
			texte(g, noms[i], ici ? Suivi.GRAS : Suivi.BUT, a + p(34), y + h / 2, ici ? CLAIR : DOUX);
		}
	}
	static void bourse(GuiGraphicsExtractor g, int droite, int milieu, String n) {
		int l = large(n + " pièces", Suivi.GRAS);
		texte(g, n + " pièces", Suivi.GRAS, droite - l, milieu, ORCLAIR);
		objet(g, "gl_piece", droite - l - p(20), milieu, 28);
	}
	/** Une pièce de la liste de gauche. */
	static void rangee(GuiGraphicsExtractor g, String image, String nom, String sous, int c, @Nullable String fin, int cf, boolean ici, int x, int y, int w, int h) {
		if (ici) { g.fillGradient(x, y, x + w, y + h, 0xC06B5423, 0x603A2D10); cadre(g, x, y, w, h, Suivi.trait(2), OR); }
		else { Suivi.rect(g, x, y, w, h, 0x90060B12); cadre(g, x, y, w, h, Suivi.trait(1), FIN); }
		int k = p(60), kx = x + p(10), ky = y + (h - k) / 2, l = fin == null ? 0 : large(fin, GROS);
		cellule(g, kx, ky, k, 0xFF3F627F, false);
		piece(g, image, kx + k / 2, ky + k / 2, 48);
		coupe(g, nom, Suivi.GRAS, x + p(82), y + h / 2 - p(13), w - p(82) - l - p(18), CLAIR);
		coupe(g, sous, Suivi.FIN, x + p(82), y + h / 2 + p(13), w - p(82) - l - p(18), c);
		if (fin != null) droite(g, fin, GROS, x + w - p(14), y + h / 2, cf);
	}

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(34), m = p(20);
		fenetre(g, x, y, w, h, e == 2 ? VERT : ORANGE);
		marque(g, "marteau", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, "La Forge", GRAND, x + p(62), y + p(32), TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, DOUX);
		int a = p(364), oy = y + p(60), cy = oy + p(64), ch = h - (cy - y) - m, c = p(336), b = w - 2 * m - a - c - 2 * p(14);
		onglets(g, new String[] { "Améliorer", "Réparer" }, new String[] { "marteau", "cle" }, e == 5 ? 1 : 0, x + m, oy, p(480), w - 2 * m);
		bourse(g, x + w - m, oy + p(24), e == 2 ? "2 680" : "12 480");
		liste(g, x + m, cy, a, ch, e);
		int bx = x + m + a + p(14), rx = bx + b + p(14);
		panneau(g, bx, cy, b, ch, e == 2 ? 0xFF3F8F5C : FIN);
		panneau(g, rx, cy, c, ch, FIN);
		if (e == 0) { accueil(g, bx, cy, b, ch, rx, c); return; }
		if (e == 5) { reparer(g, bx, cy, b, ch, rx, c); return; }
		milieu(g, bx, cy, b, ch, e);
		prix(g, rx, cy, c, ch, e);
	}

	private static void liste(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		panneau(g, x, y, w, h, FIN);
		int m = p(14), k = p(88), pas = p(97);
		texte(g, e == 5 ? "Ce qui est abîmé" : "Ton équipement", Suivi.GRAS, x + p(16), y + p(23), TITRE);
		if (e == 5) {
			String[][] r = { { "plastron", "Plastron du Veilleur", "45" }, { "cuissots", "Cuissots du Veilleur", "28" }, { "sabatons", "Sabatons du Veilleur", "62" }, { "epee_bleue", "Lame d'Azurine", "70" } };
			for (int i = 0; i < 4; i++) {
				int ry = y + p(46) + i * pas, n = Integer.parseInt(r[i][2]), c = n < 25 ? REFUS : n < 60 ? OR : VERT;
				rangee(g, r[i][0], r[i][1], "", DOUX, null, 0, i == 0, x + m, ry, w - 2 * m, k);
				barre(g, x + m + p(82), ry + k / 2 + p(9), p(170), p(10), n / 100.0, c);
				droite(g, n + " %", Suivi.FIN, x + w - m - p(14), ry + k / 2 + p(13), c);
			}
			return;
		}
		boolean fait = e == 2;
		String[][] r = { { "heaume", "Grand heaume du Veilleur", fait ? "Il manque des pierres" : "Peut passer à +6", "+5" }, { "plastron", "Plastron du Veilleur", fait ? "Doit encore servir" : "Peut passer à +7", fait ? "+7" : "+6" }, { "cuissots", "Cuissots du Veilleur", "Doit encore servir", "+6" },
			{ "sabatons", "Sabatons du Veilleur", "La suite au niveau 35", "+9" }, { "baguette", "Ta baguette", "Il manque des matériaux", "+8" } };
		int choix = e == 0 ? -1 : e == 3 ? 2 : e == 4 ? 4 : 1;
		for (int i = 0; i < 5; i++) rangee(g, r[i][0], r[i][1], r[i][2], r[i][2].startsWith("Peut") ? VERT : PALE, r[i][3], fait && i == 1 ? VERT : ORCLAIR, i == choix, x + m, y + p(46) + i * pas, w - 2 * m, k);
	}

	private static void accueil(GuiGraphicsExtractor g, int x, int y, int w, int h, int rx, int rw) {
		int mi = x + w / 2, m = p(18), n = rw - 2 * m;
		lueur(g, "halo", mi, y + p(190), 380, 0x50FFB25E);
		marque(g, "marteau", mi, y + p(190), 72, 0xFFB98A4A);
		centre(g, "Choisis une pièce", GRAND, mi, y + p(300), CLAIR);
		lignes(g, "Chaque cran la rend un peu plus forte.", Suivi.BUT, mi - large("Chaque cran la rend un peu plus forte.", Suivi.BUT) / 2, y + p(338), w, p(26), 1, DOUX);
		centre(g, "Jusqu'à +9, puis jusqu'à +15 au niveau 35.", Suivi.BUT, mi, y + p(366), DOUX);
		promesse(g, "de réussite", "Ta pièce ne casse jamais.", rx + m, y + m, n);
		partie(g, "Dans ton sac", rx + m, y + p(162), n);
		String[][] s = { { "pierre", "Pierres d'affinage", "8" }, { "gl_piece", "Pièces", "12 480" } };
		for (int i = 0; i < 2; i++) { int z = y + p(206) + i * p(54); piece(g, s[i][0], rx + m + p(22), z, i == 0 ? 48 : 40); texte(g, s[i][1], Suivi.BUT, rx + m + p(56), z, CLAIR); droite(g, s[i][2], Suivi.GRAS, rx + rw - m, z, ORCLAIR); }
		trouver(g, rx + m, y + p(312), n);
		bouton(g, "Choisis une pièce", null, rx + m, y + h - p(68), n, p(50), 2, false);
	}
	private static void trouver(GuiGraphicsExtractor g, int x, int y, int w) {
		partie(g, "Où trouver des pierres", x, y, w);
		lignes(g, "Pendant la Veille, sur les Démesurés et dans les donjons.", Suivi.FIN, x, y + p(32), w, p(25), 2, DOUX);
	}

	private static void milieu(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		int mi = x + w / 2, m = p(20), n = w - 2 * m, de = e == 4 ? 8 : 6;
		boolean fait = e == 2;
		int oy = y + p(118);
		if (fait) lueur(g, "rayons", mi, oy, 420, 0x90FFD98A);
		lueur(g, "halo", mi, oy, 340, fait ? 0x9A7BE39A : e == 1 ? 0x70FFB25E : 0x405B8FB8);
		piece(g, e == 3 ? "cuissots" : e == 4 ? "baguette" : "plastron", mi, oy, 176);
		centre(g, e == 3 ? "Cuissots du Veilleur" : e == 4 ? "Ta baguette" : "Plastron du Veilleur", GRAND, mi, y + p(234), CLAIR);
		if (fait) centre(g, "Amélioration réussie", Suivi.GRAS, mi, y + p(264), VERT);
		else if (e != 4) centre(g, "Niveau de la pièce : " + (e == 3 ? 13 : 15), Suivi.FIN, mi, y + p(264), DOUX);
		passage(g, "+" + de, "+" + (de + 1), mi, y + p(306), fait ? PALE : CLAIR, fait ? VERT : ORCLAIR);
		// les neuf crans
		int k = p(6), s = (n - 8 * k) / 9, sy = y + p(344);
		for (int i = 0; i < 9; i++) {
			int c = i < de ? OR : i == de ? fait ? VERT : 0xFF6B5423 : 0xFF152232, sx = x + m + i * (s + k);
			Suivi.rect(g, sx, sy, s, p(9), c);
			if (i == de && !fait) cadre(g, sx, sy, s, p(9), Suivi.trait(1), OR);
		}
		String[] d = de == 8 ? new String[] { "+ 3,2 %", "+ 3,6 %", "− 2,4 %", "− 2,7 %" } : new String[] { "+ 2,4 %", "+ 2,8 %", "− 1,8 %", "− 2,1 %" };
		partie(g, "Face aux créatures", x + m, y + p(388), n);
		compare(g, "Tes dégâts", d[0], d[1], x + m, y + p(424), n);
		filet(g, x + m, y + p(443), n);
		compare(g, "Dégâts reçus", d[2], d[3], x + m, y + p(462), n);
		centre(g, "Ce que cette pièce ajoute quand tu la portes", Suivi.LETTRE, mi, y + h - p(28), PALE);
	}

	private static void prix(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		int m = p(18), n = w - 2 * m, bx = x + m, by = y + h - p(68), pi = e == 2 ? 1 : 8, or = e == 2 ? 2680 : 12_480;
		if (e == 2) {
			g.fillGradient(bx, y + m, bx + n, y + m + p(116), 0x3C1F6B3C, 0x101F6B3C); cadre(g, bx, y + m, n, p(116), Suivi.trait(1), 0xFF3F8F5C);
			signe(g, "coche", x + w / 2, y + m + p(38), 34, VERT);
			centre(g, "Ton plastron est à +7", Suivi.GRAS, x + w / 2, y + m + p(84), CLAIR);
		} else promesse(g, "de réussite", "Elle ne casse pas, ne recule pas.", bx, y + m, n);
		partie(g, e == 2 ? "Pour passer à +8" : "Il te faut", bx, y + p(162), n);
		besoin(g, "pierre", "Pierres d'affinage", e == 2 ? 8 : e == 4 ? 9 : 7, pi, bx, y + p(184), n);
		besoin(g, "gl_piece", "Pièces", e == 2 ? 12_800 : e == 4 ? 16_200 : 9_800, or, bx, y + p(254), n);
		int niv = e == 2 ? 16 : 14, est = e == 3 ? 13 : 15;
		boolean ok = e == 4 || est >= niv;
		int z = y + p(342);
		signe(g, ok ? "coche" : "croix", bx + p(12), z, 18, ok ? VERT : REFUS);
		texte(g, e == 4 ? "Toi au niveau 30" : "Pièce au niveau " + niv, Suivi.BUT, bx + p(32), z, ok ? CLAIR : REFUS);
		droite(g, e == 4 ? "tu es 31" : "elle est " + est, Suivi.FIN, bx + n, z, DOUX);
		if (e == 1) {
			filet(g, bx, y + p(368), n);
			texte(g, "Il te restera", Suivi.FIN, bx, y + p(394), DOUX);
			droite(g, "1 pierre, 2 680 pièces", Suivi.BUT, bx + n, y + p(394), CLAIR);
			bouton(g, "Améliorer à +7", null, bx, by, n, p(50), 1, false);
		} else if (e == 2) {
			lignes(g, "Garde-le sur toi au combat, il gagne des niveaux.", Suivi.FIN, bx, y + p(378), n, p(25), 2, DOUX);
			bouton(g, "Choisir une autre pièce", null, bx, by, n, p(50), 0, false);
		} else if (e == 3) {
			barre(g, bx, y + p(366), n, p(10), .62, OR);
			lignes(g, "Garde-les sur toi au combat, ils gagnent des niveaux.", Suivi.FIN, bx, y + p(400), n, p(25), 2, DOUX);
			bouton(g, "Doit encore servir", "cadenas", bx, by, n, p(50), 2, false);
		} else {
			trouver(g, bx, y + p(384), n);
			bouton(g, "Il manque des matériaux", null, bx, by, n, p(50), 2, false);
		}
	}

	private static void reparer(GuiGraphicsExtractor g, int x, int y, int w, int h, int rx, int rw) {
		int mi = x + w / 2, m = p(20), n = w - 2 * m, r = p(18), k = rw - 2 * r, bx = rx + r;
		lueur(g, "halo", mi, y + p(118), 340, 0x60FFB25E);
		piece(g, "plastron", mi, y + p(118), 176);
		centre(g, "Plastron du Veilleur", GRAND, mi, y + p(234), CLAIR);
		centre(g, "Abîmé", Suivi.FIN, mi, y + p(264), OR);
		passage(g, "45 %", "100 %", mi, y + p(306), OR, VERT);
		barre(g, x + m, y + p(340), n, p(14), .45, OR);
		partie(g, "Son état", x + m, y + p(388), n);
		compare(g, "Solidité restante", "288", "640", x + m, y + p(424), n);
		filet(g, x + m, y + p(443), n);
		texte(g, "Renfort et enchantements", Suivi.BUT, x + m, y + p(462), DOUX);
		droite(g, "gardés", Suivi.GRAS, x + w - m, y + p(462), VERT);
		promesse(g, "de réussite", "Elle revient comme neuve.", bx, y + r, k);
		partie(g, "Il te faut", bx, y + p(162), k);
		besoin(g, "ectoplasme", "Ectoplasmes", 7, 20, bx, y + p(184), k);
		lignes(g, "Plus une pièce est usée, rare ou enchantée, plus elle en demande.", Suivi.FIN, bx, y + p(276), k, p(25), 3, DOUX);
		int by = y + h - p(68);
		filet(g, bx, by - p(132), k);
		texte(g, "Tout réparer d'un coup", Suivi.BUT, bx, by - p(108), CLAIR);
		piece(g, "ectoplasme", bx + p(14), by - p(76), 28); int l = texte(g, "14", Suivi.GRAS, bx + p(34), by - p(76), ORCLAIR);
		piece(g, "eclat_bleu", bx + p(34) + l + p(34), by - p(76), 28); texte(g, "1", Suivi.GRAS, bx + p(34) + l + p(54), by - p(76), ORCLAIR);
		bouton(g, "Tout réparer", null, bx + k - p(140), by - p(94), p(140), p(36), 0, false);
		bouton(g, "Réparer le plastron", null, bx, by, k, p(50), 1, false);
	}
}
