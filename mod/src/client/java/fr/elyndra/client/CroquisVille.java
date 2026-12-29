package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Croquis de la ville. Croquis.etat : voir ACCUEIL et la suite. Rien n'est branché : des valeurs d'exemple. */
final class CroquisVille extends Croquis.Ecran {
	static final int ACCUEIL = 0, HABITANTS = 1, EXCLURE = 2, TERRITOIRE = 3, GUERRE = 4, PAIX = 5, DECLARER = 6, TRESOR = 7, REGISTRE = 8, REGLAGES = 9, DISSOUDRE = 10, SANS = 11;
	private static final int L = 1280, H = 800, VIOLET = 0xFFB493FF, ROUGE = 0xFFFF7A5E;
	private static final String[] ONGLETS = { "Accueil", "Habitants", "Territoire", "Guerre", "Trésor" }, SIGNES = { "maison", "groupe", "carte", "epees", "coffre" };
	private static final int[] QUEL = { 0, 1, 1, 2, 3, 3, 3, 4, 4, -1, -1, -1 };
	private static final Map<String, Integer> OBJ = new HashMap<>(), SIG = new HashMap<>();
	static {
		for (String s : "couronne deplacer deposer dissoudre etat_ok etat_retard guerre_banniere guerre_banniere_ennemie guerre_bouclier guerre_crane guerre_trophee guerre_drapeau_blanc perm_construire perm_coffres perm_fours perm_portes perm_mecanismes perm_animaux perm_ateliers pnj_voyage sablier territoire carte_coeur residents etrangers inviter onglet_ville onglet_ville_actif voyage_ville prix info baton_claim relique_larme_rose relique_clef_seuils".split(" ")) OBJ.put(s, OBJ.size());
		for (String s : "maison carte epees coffre roue aide livre retour sablier".split(" ")) SIG.put(s, SIG.size());
	}

	// ---- outils
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/ville_" + n + ".png"); }
	private static void vl(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille) { int t = p(taille), n = OBJ.size() * t; g.blit(RenderPipelines.GUI_TEXTURED, image("objets_" + taille + "_" + Polices.echelle()), cx - t / 2, cy - t / 2, (float) (OBJ.get(nom) * t), 0F, t, t, t, t, n, t, 0xFFFFFFFF); }
	private static void sg(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		Integer i = SIG.get(nom);
		if (i == null) { signe(g, nom, cx, cy, taille, c); return; }
		int t = p(taille), n = SIG.size() * (t + 2);
		g.blit(RenderPipelines.GUI_TEXTURED, image("signes_" + taille + "_" + Polices.echelle()), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, n, t, c);
	}
	/** Le blason d'une ville, le même que sur le site. 0 Valbrume, 1 Rochenoire, 2 à 5 d'autres, 6 aucun. */
	private static void blason(GuiGraphicsExtractor g, int i, int x, int y, boolean grand) { int w = p(grand ? 56 : 28), h = p(grand ? 80 : 40); g.blit(RenderPipelines.GUI_TEXTURED, image("blasons_" + (grand ? "grand_" : "petit_") + Polices.echelle()), x, y, (float) (i * w), 0F, w, h, w, h, 7 * w, h, 0xFFFFFFFF); }
	private static void tout(GuiGraphicsExtractor g, String nom, int x, int y, int w, int h) { g.blit(RenderPipelines.GUI_TEXTURED, image(nom + "_" + Polices.echelle()), x, y, 0F, 0F, w, h, w, h, w, h, 0xFFFFFFFF); }
	/** Un bouton avec un signe d'ici. style 4 : une action grave ; 5 : grave, discret. */
	private static void bt(GuiGraphicsExtractor g, String mot, @Nullable String signe, int x, int y, int w, int h, int style) {
		int[][] c = { { 0xFF1A3850, 0xFF0B1A28, BORD, CLAIR }, { 0xFF7D6229, 0xFF372A0C, OR, 0xFFFFF3D0 }, { 0xFF161E28, 0xFF0E141C, 0xFF2B3947, GRIS }, { 0x00000000, 0x00000000, LISERE, DOUX }, { 0xFF7A2C22, 0xFF35110D, 0xFFE0705A, 0xFFFFE6DE }, { 0x30501812, 0x30501812, 0xFF8A4236, REFUS } };
		int[] k = c[style];
		g.fillGradient(x, y, x + w, y + h, k[0], k[1]);
		cadre(g, x, y, w, h, Suivi.trait(style == 3 || style == 5 ? 1 : 2), k[2]);
		int police = style == 1 || style == 4 ? Suivi.GRAS : Suivi.BUT, l = large(mot, police), s = signe == null ? 0 : p(18) + p(9), a = x + (w - l - s) / 2;
		if (signe != null) sg(g, signe, a + p(9), y + h / 2, 18, k[3]);
		texte(g, mot, police, a + s, y + h / 2, k[3]);
	}
	/** Un objet sur un fond clair : le charbon se voit. */
	private static void ressource(GuiGraphicsExtractor g, String nom, int cx, int cy) { int c = p(48); g.fillGradient(cx - c / 2, cy - c / 2, cx + c - c / 2, cy + c - c / 2, 0xFF5B7288, 0xFF34475A); cadre(g, cx - c / 2, cy - c / 2, c, c, Suivi.trait(1), 0xFF7E97AE); objet(g, nom, cx, cy, 40); }
	private static void ligne(GuiGraphicsExtractor g, String a, String b, int x, int y, int w, int c) { texte(g, a, Suivi.FIN, x, y, DOUX); droite(g, b, Suivi.GRAS, x + w, y, c); }
	private static void rang(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord) { Suivi.rect(g, x, y, w, h, 0xB00A131E); cadre(g, x, y, w, h, Suivi.trait(1), bord); }

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(24), m = p(20);
		if (e == SANS) { sansVille(g, le, he); return; }
		boolean guerre = e == GUERRE;
		fenetre(g, x, y, w, h, guerre ? ROUGE : VIOLET);
		blason(g, 0, x + m, y + p(14), true);
		int tx = x + p(96), l = texte(g, "Valbrume", GROS, tx, y + p(35), CLAIR);
		sg(g, "couronne", tx + l + p(28), y + p(37), 18, OR);
		texte(g, "Tu es maire", Suivi.GRAS, tx + l + p(46), y + p(38), TITRE);
		l = texte(g, "Niveau 2", Suivi.BUT, tx, y + p(74), VIOLET);
		barre(g, tx + l + p(20), y + p(70), p(220), p(10), .22, VIOLET);
		texte(g, "encore 7 parcelles pour le niveau 3", Suivi.LETTRE, tx + l + p(254), y + p(75), PALE);
		signe(g, "croix", x + w - p(30), y + p(30), 18, DOUX);
		int bw = p(150);
		bt(g, "Réglages", "roue", x + w - p(62) - bw, y + p(16), bw, p(36), QUEL[e] < 0 ? 1 : 0);
		int a = x + w - m, n, o;
		boolean don = e == TRESOR || e == REGISTRE;
		String somme = don ? "12 480 pièces" : "8 640 pièces", dit = don ? "Ta bourse" : "Trésor";
		n = large(somme, Suivi.GRAS); o = large(dit, Suivi.FIN);
		texte(g, somme, Suivi.GRAS, a - n, y + p(76), ORCLAIR);
		objet(g, "gl_piece", a - n - p(20), y + p(76), 28);
		texte(g, dit, Suivi.FIN, a - n - p(44) - o, y + p(76), DOUX);
		int oy = y + p(104), oh = p(50), ow = (w - 2 * m) / 5;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 5; i++) {
			boolean la = QUEL[e] == i;
			int ox = x + m + i * ow, tl = large(ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT), d = ox + (ow - tl - p(34)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			sg(g, SIGNES[i], d + p(12), oy + oh / 2, 24, la ? ORCLAIR : SIGNE);
			texte(g, ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT, d + p(34), oy + oh / 2, la ? CLAIR : DOUX);
		}
		int cy = oy + oh + p(18), ch = p(566), cx = x + m, cw = w - 2 * m;
		String pied = null;
		switch (e) {
			case ACCUEIL -> { accueil(g, cx, cy, cw, ch); pied = "S'il manque une ressource, creuser devient plus lent en ville, jusqu'à ce qu'elle soit réglée"; }
			case HABITANTS, EXCLURE -> { habitants(g, cx, cy, cw, ch); pied = "Clique un habitant pour voir ce que tu peux faire"; }
			case TERRITOIRE -> { territoire(g, cx, cy, cw, ch); pied = "Clique une parcelle qui touche ta ville pour l'ajouter, ou une à toi pour la rendre"; }
			case GUERRE -> { guerre(g, cx, cy, cw, ch); pied = "Aucun bloc n'est détruit. Un habitant vaincu par l'ennemi coûte 5 à sa bannière, un adjoint 7, le maire 10"; }
			case PAIX, DECLARER -> { paix(g, cx, cy, cw, ch); pied = "Aucun bloc n'est détruit. Seuls les combats entre les deux villes comptent"; }
			case TRESOR -> { tresor(g, cx, cy, cw, ch); pied = "Le Trésor ne se retire jamais : il se dépense en bénédictions pour toute la ville"; }
			case REGISTRE -> registre(g, cx, cy, cw, ch);
			default -> { reglages(g, cx, cy, cw, ch); pied = "Le maire et les adjoints ont toujours tous les droits"; }
		}
		int by = y + h - p(26);
		if (pied != null) texte(g, pied, Suivi.FIN, x + m, by, PALE);
		if (e == REGISTRE) { sg(g, "retour", x + m + p(9), by, 18, SIGNE); texte(g, "Revenir à la salle", Suivi.BUT, x + m + p(28), by, SIGNE); }
		int q = large("Aide", Suivi.FIN);
		texte(g, "Aide", Suivi.FIN, x + w - m - q, by, SIGNE); sg(g, "aide", x + w - m - q - p(16), by, 18, SIGNE);
		if (e == EXCLURE || e == DECLARER || e == DISSOUDRE) grave(g, x, y, w, h, e);
	}

	// ------------------------------------------------------------------ accueil
	private static void accueil(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = (w - p(16)) / 2, xb = x + a + p(16), m = p(18), i2 = a - 2 * m, h1 = p(290), h2 = h - h1 - p(16);
		panneau(g, x, y, a, h1, FIN);
		partie(g, "À faire", x + m, y + p(26), i2);
		String[][] t = { { "mc:coal", "Bientôt plus de charbon", "Il en reste pour un jour", "Déposer" }, { "territoire", "9 parcelles offertes", "Un cadeau de tes habitants", "Placer" }, { "couronne", "Un Gardien pour ton Trésor", "Il n'est pas encore posé dans ta ville", "Poser" } };
		for (int i = 0; i < 3; i++) {
			int yy = y + p(48) + i * p(77), rh = p(70), c = i == 0 ? ORANGE : 0xFF2A4A66;
			rang(g, x + m, yy, i2, rh, c);
			if (i == 0) { g.fillGradient(x + m, yy, x + m + i2, yy + rh, 0x30FFB25E, 0x08FFB25E); Suivi.rect(g, x + m, yy, p(3), rh, ORANGE); }
			if (i == 0) ressource(g, t[i][0], x + m + p(40), yy + rh / 2); else vl(g, t[i][0], x + m + p(40), yy + rh / 2, 48);
			texte(g, t[i][1], Suivi.GRAS, x + m + p(76), yy + p(24), i == 0 ? 0xFFFFD9A8 : CLAIR);
			texte(g, t[i][2], Suivi.FIN, x + m + p(76), yy + p(48), DOUX);
			bt(g, t[i][3], null, x + m + i2 - p(118), yy + (rh - p(38)) / 2, p(104), p(38), i == 0 ? 1 : 0);
		}
		int yb = y + h1 + p(16);
		panneau(g, x, yb, a, h2, FIN);
		partie(g, "Ta ville", x + m, yb + p(26), i2);
		String[][] s = { { "Habitants", "6, dont 3 en ligne" }, { "Parcelles", "18 sur 70" }, { "Guerres", "3 gagnées, 1 perdue" }, { "Voyages", "Le Maître de Voyage est posé" }, { "Fondée le", "20 novembre" } };
		for (int i = 0; i < 5; i++) { int yy = yb + p(64) + i * p(40); if (i > 0) filet(g, x + m, yy - p(20), i2); ligne(g, s[i][0], s[i][1], x + m, yy, i2, CLAIR); }
		// l'entretien
		int h3 = p(354), h4 = h - h3 - p(16), yd = y + h3 + p(16);
		panneau(g, xb, y, a, h3, FIN);
		partie(g, "Entretien", xb + m, y + p(26), i2 - p(120));
		droite(g, "À jour", Suivi.GRAS, xb + a - m, y + p(26), VERT); signe(g, "coche", xb + a - m - large("À jour", Suivi.GRAS) - p(16), y + p(26), 18, VERT);
		texte(g, "Prochain prélèvement", Suivi.FIN, xb + m, y + p(60), DOUX);
		droite(g, "dans 5 h 20", Suivi.GRAS, xb + a - m, y + p(60), CLAIR);
		String[][] r = { { "mc:iron_ingot", "Fer", "64 en réserve, 8 par jour", "8 jours", ".8" }, { "mc:oak_log", "Bois", "198 en réserve, 22 par jour", "9 jours", ".9" }, { "mc:coal", "Charbon", "31 en réserve, 17 par jour", "1 jour", ".1" } };
		for (int i = 0; i < 3; i++) {
			int yy = y + p(80) + i * p(66), c = i == 2 ? ORANGE : VERT;
			filet(g, xb + m, yy, i2);
			ressource(g, r[i][0], xb + m + p(24), yy + p(33));
			int l = texte(g, r[i][1], Suivi.GRAS, xb + m + p(62), yy + p(22), CLAIR);
			texte(g, r[i][2], Suivi.FIN, xb + m + p(62) + l + p(14), yy + p(22), DOUX);
			droite(g, r[i][3], Suivi.GRAS, xb + a - m, yy + p(22), c);
			barre(g, xb + m + p(62), yy + p(43), i2 - p(62), p(9), Double.parseDouble(r[i][4]), c);
		}
		int bw = (i2 - p(14)) / 2;
		bt(g, "Tout déposer", null, xb + m, y + h3 - p(60), bw, p(44), 1);
		bt(g, "Payer un jour d'avance", null, xb + m + bw + p(14), y + h3 - p(60), bw, p(44), 0);
		// les bénédictions
		panneau(g, xb, yd, a, h4, FIN);
		partie(g, "Bénédictions en cours", xb + m, yd + p(26), i2);
		String[][] b = { { "mc:experience_bottle", "Faveur des Archives", "+ 10 % d'expérience, partout", "encore 19 h" }, { "mc:glistering_melon_slice", "Faveur du Foyer", "Tu te soignes en ville, hors combat", "encore 5 h" } };
		for (int i = 0; i < 2; i++) {
			int yy = yd + p(48) + i * p(68);
			if (i > 0) filet(g, xb + m, yy, i2);
			objet(g, b[i][0], xb + m + p(24), yy + p(34), 40);
			texte(g, b[i][1], Suivi.GRAS, xb + m + p(62), yy + p(23), CLAIR);
			texte(g, b[i][2], Suivi.FIN, xb + m + p(62), yy + p(47), DOUX);
			droite(g, b[i][3], Suivi.FIN, xb + a - m, yy + p(34), VERT);
		}
	}

	// ------------------------------------------------------------------ habitants
	private static final String[][] GENS = { { "wide/noor", "Oriane", "Maire", "1" }, { "wide/kai", "Kael", "Adjoint", "1" }, { "slim/sunny", "Lunaria", "Résident", "1" }, { "wide/efe", "Tibor", "Résident", "0" }, { "slim/zuri", "Maelis", "Résident", "0" }, { "wide/ari", "Aubrac", "Résident", "0" } };

	private static void habitants(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(776), xb = x + a + p(16), b = w - a - p(16), m = p(18), bh = p(48), bb = p(140);
		Suivi.rect(g, x, y, a - bb - p(10), bh, 0xD0050A11); cadre(g, x, y, a - bb - p(10), bh, Suivi.trait(1), BORD);
		signe(g, "loupe", x + p(26), y + bh / 2, 18, SIGNE);
		texte(g, "Le pseudo d'un joueur en ligne et sans ville", Suivi.BUT, x + p(48), y + bh / 2, PALE);
		bt(g, "Inviter", "plus", x + a - bb, y, bb, bh, 1);
		int yy = y + p(74), rh = p(60);
		partie(g, "6 habitants, 3 en ligne", x, yy, a);
		yy += p(20);
		for (int i = 0; i < 6; i++) {
			String[] q = GENS[i];
			boolean la = q[3].equals("1"), choisi = i == 3;
			rang(g, x, yy, a, rh, choisi ? OR : la ? 0xFF2F5F86 : 0xFF1C2C3D);
			if (choisi) Suivi.fond(g, x, yy, a, rh, p(60), 0x906B5423);
			tete(g, q[0], x + p(12), yy + (rh - Math.round(p(40) / 8F) * 8) / 2, p(40), la ? VERT : 0xFF2B3947);
			int l = texte(g, q[1], Suivi.GRAS, x + p(70), yy + rh / 2, la || choisi ? CLAIR : DOUX);
			if (i == 0) texte(g, "toi", Suivi.LETTRE, x + p(70) + l + p(12), yy + rh / 2 + p(1), ORCLAIR);
			if (i < 2) signe(g, "couronne", x + p(322), yy + rh / 2, 18, i == 0 ? OR : SIGNE);
			texte(g, q[2], Suivi.BUT, x + p(342), yy + rh / 2, i == 0 ? TITRE : i == 1 ? SIGNE : DOUX);
			droite(g, la ? "En ligne" : "Absent", Suivi.FIN, x + a - p(20), yy + rh / 2, la ? VERT : GRIS);
			yy += rh + p(7);
		}
		// l'invitation en attente
		int ih = h - (yy - y);
		Suivi.rect(g, x, yy, a, ih, 0x60060B12); cadre(g, x, yy, a, ih, Suivi.trait(1), 0xFF1F3347);
		sg(g, "sablier", x + p(32), yy + ih / 2, 24, ORANGE);
		texte(g, "Isild n'a pas encore répondu à ton invitation", Suivi.BUT, x + p(70), yy + ih / 2, DOUX);
		droite(g, "encore 4 min", Suivi.FIN, x + a - p(20), yy + ih / 2, ORANGE);
		// celui qu'on regarde
		int hd = p(376), i2 = b - 2 * m;
		panneau(g, xb, y, b, hd, FIN);
		g.fillGradient(xb, y, xb + b, y + p(100), 0x30B493FF, 0x00B493FF);
		tete(g, "wide/efe", xb + m + p(2), y + p(20), p(64), 0xFF2B3947);
		texte(g, "Tibor", GROS, xb + m + p(86), y + p(38), CLAIR);
		texte(g, "Résident, absent", Suivi.FIN, xb + m + p(86), y + p(70), DOUX);
		String[][] s = { { "Dans la ville depuis le", "2 décembre" }, { "Donné au Trésor", "1 250 pièces" } };
		for (int i = 0; i < 2; i++) { filet(g, xb + m, y + p(106) + i * p(38), i2); ligne(g, s[i][0], s[i][1], xb + m, y + p(125) + i * p(38), i2, CLAIR); }
		bt(g, "Nommer adjoint", "couronne", xb + m, y + p(194), i2, p(44), 0);
		bt(g, "Lui laisser la mairie", null, xb + m, y + p(248), i2, p(44), 3);
		bt(g, "Exclure de la ville", "sortie", xb + m, y + hd - p(62), i2, p(44), 5);
		// les rôles
		int ys = y + hd + p(16), hs = h - hd - p(16);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, "Les rôles", xb + m, ys + p(26), i2);
		String[][] r = { { "Maire", "Décide de tout" }, { "Adjoint", "Aide le maire, sauf pour la guerre" }, { "Résident", "Vit ici, selon les réglages" } };
		int[] c = { TITRE, SIGNE, CLAIR };
		for (int i = 0; i < 3; i++) { texte(g, r[i][0], Suivi.GRAS, xb + m, ys + p(60) + i * p(38), c[i]); texte(g, r[i][1], Suivi.FIN, xb + m + p(98), ys + p(60) + i * p(38), DOUX); }
	}

	// ------------------------------------------------------------------ territoire
	private static final int[][] VILLE = { { 6, 4 }, { 7, 4 }, { 8, 4 }, { 6, 5 }, { 7, 5 }, { 8, 5 }, { 6, 6 }, { 7, 6 }, { 8, 6 }, { 5, 4 }, { 5, 5 }, { 9, 5 }, { 9, 6 }, { 7, 3 }, { 8, 3 }, { 6, 7 }, { 7, 7 }, { 4, 5 } };
	private static boolean ici(int c, int l) { for (int[] v : VILLE) if (v[0] == c && v[1] == l) return true; return false; }

	private static void territoire(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(756), xb = x + a + p(16), b = w - a - p(16), m = p(18), k = p(48), gx = x + (a - 15 * k) / 2, gy = y + (h - 11 * k) / 2, t1 = Suivi.trait(1), t2 = Suivi.trait(2);
		panneau(g, x, y, a, h, FIN);
		tout(g, "carte", gx, gy, 15 * k, 11 * k);
		for (int l = 0; l < 11; l++) for (int c = 0; c < 15; c++) {
			int cx = gx + c * k, cy = gy + l * k;
			boolean moi = ici(c, l), bord = !moi && (ici(c - 1, l) || ici(c + 1, l) || ici(c, l - 1) || ici(c, l + 1)), non = c == 10 && l == 5;
			if (moi) {
				Suivi.rect(g, cx, cy, k, k, 0x409A6CFF);
				Suivi.rect(g, cx, cy, k, t1, 0x40FFFFFF); Suivi.rect(g, cx, cy, t1, k, 0x40FFFFFF);
			} else Suivi.rect(g, cx, cy, k, k, bord ? 0x20060B12 : 0x58060B12);
			if (non) { Suivi.rect(g, cx, cy, k, k, 0x90060B12); signe(g, "cadenas", cx + k / 2, cy + k / 2, 18, 0xFFB9C3CE); }
			else if (bord) {
				boolean la = c == 6 && l == 3;
				int q = p(6), n = k - 2 * q;
				if (la) Suivi.rect(g, cx + q, cy + q, n, n, 0xC07D6229);
				cadre(g, cx + q, cy + q, n, n, la ? t2 : t1, la ? 0xFFFFE7B0 : 0xB0E0B85C);
				signe(g, "plus", cx + k / 2, cy + k / 2, 18, la ? 0xFFFFFFFF : 0xE0FFE7B0);
			}
		}
		for (int[] v : VILLE) {
			int cx = gx + v[0] * k, cy = gy + v[1] * k, o = 0xFFD9C4FF;
			if (!ici(v[0], v[1] - 1)) Suivi.rect(g, cx, cy, k, t2, o);
			if (!ici(v[0], v[1] + 1)) Suivi.rect(g, cx, cy + k - t2, k, t2, o);
			if (!ici(v[0] - 1, v[1])) Suivi.rect(g, cx, cy, t2, k, o);
			if (!ici(v[0] + 1, v[1])) Suivi.rect(g, cx + k - t2, cy, t2, k, o);
		}
		blason(g, 0, gx + 7 * k + (k - p(28)) / 2, gy + 5 * k + (k - p(40)) / 2, false);
		cadre(g, gx, gy, 15 * k, 11 * k, t1, LISERE);
		int nd = p(34); Suivi.rect(g, gx + p(10), gy + p(10), nd, nd, 0xC8060B12); cadre(g, gx + p(10), gy + p(10), nd, nd, t1, LISERE); centre(g, "N", Suivi.GRAS, gx + p(10) + nd / 2, gy + p(10) + nd / 2, ORCLAIR);
		// la parcelle choisie
		int i2 = b - 2 * m, h1 = p(228);
		panneau(g, xb, y, b, h1, OR);
		g.fillGradient(xb, y, xb + b, y + p(90), 0x30E0B85C, 0x00E0B85C);
		texte(g, "Une parcelle libre", GRAND, xb + m, y + p(32), TITRE);
		texte(g, "Au nord de ta ville", Suivi.FIN, xb + m, y + p(62), DOUX);
		filet(g, xb + m, y + p(84), i2);
		ligne(g, "Prix normal", "360 pièces, 2 fer, 6 bois", xb + m, y + p(104), i2, GRIS);
		filet(g, xb + m, y + p(124), i2);
		ligne(g, "Pour toi", "Offerte", xb + m, y + p(144), i2, VERT);
		bt(g, "Ajouter à la ville", "plus", xb + m, y + h1 - p(62), i2, p(46), 1);
		// tout le territoire
		int y2 = y + h1 + p(16), h2 = p(188);
		panneau(g, xb, y2, b, h2, FIN);
		partie(g, "Ton territoire", xb + m, y2 + p(26), i2);
		ligne(g, "Parcelles", "18 sur 70", xb + m, y2 + p(60), i2, CLAIR);
		barre(g, xb + m, y2 + p(78), i2, p(10), 18 / 70.0, VIOLET);
		ligne(g, "Encore offertes", "9 sur 18", xb + m, y2 + p(110), i2, VERT);
		lignes(g, "Un nouvel habitant en offre 3 de plus.", Suivi.FIN, xb + m, y2 + p(143), i2, p(24), 2, PALE);
		// les avant-postes
		int y3 = y2 + h2 + p(16), h3 = h - (y3 - y);
		panneau(g, xb, y3, b, h3, 0xFF1C2C3D);
		vl(g, "baton_claim", xb + m + p(26), y3 + h3 / 2, 48);
		int l = texte(g, "Avant-poste", Suivi.GRAS, xb + m + p(68), y3 + p(28), DOUX);
		signe(g, "cadenas", xb + m + p(68) + l + p(18), y3 + p(27), 18, GRIS);
		lignes(g, "Une parcelle loin de chez toi. S'ouvre au niveau 3, pour 3 000 pièces.", Suivi.FIN, xb + m + p(68), y3 + p(56), i2 - p(68), p(24), 2, PALE);
	}

	// ------------------------------------------------------------------ guerre
	private static void camp(GuiGraphicsExtractor g, int x, int y, int w, int qui, String nom, String sous, int vie, boolean droite) {
		int c = vie > 60 ? VERT : vie > 30 ? ORANGE : ROUGE, bx = droite ? x + w - p(56) : x, tx = droite ? x + w - p(76) : x + p(76);
		blason(g, qui, bx, y, true);
		if (droite) { droite(g, nom, GROS, tx, y + p(24), CLAIR); droite(g, sous, Suivi.FIN, tx, y + p(58), DOUX); } else { texte(g, nom, GROS, tx, y + p(24), CLAIR); texte(g, sous, Suivi.FIN, tx, y + p(58), DOUX); }
		int by = y + p(100), bh = p(22);
		barre(g, x, by, w, bh, vie / 100.0, c);
		for (int s : new int[] { 30, 60 }) Suivi.rect(g, x + w * s / 100, by, Suivi.trait(2), bh, 0xB0060B12);
		texte(g, "Bannière", Suivi.FIN, x, by + p(42), DOUX);
		droite(g, vie + " sur 100", Suivi.GRAS, x + w, by + p(42), c);
	}

	private static void guerre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(20), h1 = p(196), cw = p(450);
		panneau(g, x, y, w, h1, 0xFF7A3B30);
		g.fillGradient(x, y, x + w, y + h1, 0x38A8321E, 0x00A8321E);
		camp(g, x + m, y + p(20), cw, 0, "Valbrume", "Ta ville", 83, false);
		camp(g, x + w - m - cw, y + p(20), cw, 1, "Rochenoire", "9 habitants, 24 parcelles", 63, true);
		int mi = x + w / 2;
		sg(g, "epees", mi, y + p(46), 34, 0xFFFFC9B8);
		centre(g, "Guerre en cours", Suivi.GRAS, mi, y + p(88), 0xFFFFC9B8);
		centre(g, "Fin dans 1 jour et 4 h", Suivi.BUT, mi, y + p(120), CLAIR);
		centre(g, "Rochenoire l'a demandée", Suivi.FIN, mi, y + p(150), PALE);
		int yb = y + h1 + p(16), hb = h - h1 - p(16), a = p(600), xb = x + a + p(16), b = w - a - p(16), n = p(18), ia = a - 2 * n, ib = b - 2 * n;
		panneau(g, x, yb, a, hb, FIN);
		partie(g, "Derniers combats", x + n, yb + p(26), ia);
		// qui gagne, contre qui, ce que perd la bannière, quand, à nous ?
		String[][] c = { { "Kael", "Corvin, leur maire", "- 10", "il y a 12 min", "1" }, { "Bastien", "Tibor", "- 5", "il y a 40 min", "0" }, { "Lunaria", "Selene, leur adjoint", "- 7", "il y a 2 h", "1" }, { "Oriane", "Nerys", "- 5", "il y a 3 h", "1" }, { "Corvin", "Kael, ton adjoint", "- 7", "il y a 5 h", "0" } };
		for (int i = 0; i < 5; i++) {
			int yy = yb + p(48) + i * p(57), mil = yy + p(28);
			boolean nous = c[i][4].equals("1");
			if (i > 0) filet(g, x + n, yy, ia);
			blason(g, nous ? 0 : 1, x + n + p(4), mil - p(20), false);
			int l = texte(g, c[i][0], Suivi.GRAS, x + n + p(48), mil, nous ? VERT : REFUS);
			l += texte(g, " a vaincu ", Suivi.BUT, x + n + p(48) + l, mil, DOUX);
			texte(g, c[i][1], Suivi.BUT, x + n + p(48) + l, mil, CLAIR);
			droite(g, c[i][3], Suivi.FIN, x + a - n - p(62), mil, PALE);
			droite(g, c[i][2], Suivi.GRAS, x + a - n, mil, nous ? VERT : ROUGE);
		}
		// ce qui se joue
		panneau(g, xb, yb, b, hb, FIN);
		partie(g, "Si leur bannière tombe, ta ville gagne", xb + n, yb + p(26), ib);
		String[][] s = { { "gl_piece", "Jusqu'à 1 960 pièces" }, { "mc:barrel", "La moitié de leurs réserves" }, { "bq_bourse", "10 % de leur Trésor" }, { "r", "Une relique, s'ils en ont" } };
		for (int i = 0; i < 4; i++) {
			int cx = xb + n + i % 2 * (ib / 2), cy = yb + p(66) + i / 2 * p(44);
			if (i == 3) vl(g, "relique_clef_seuils", cx + p(16), cy, 32); else objet(g, s[i][0], cx + p(16), cy, 28);
			texte(g, s[i][1], Suivi.FIN, cx + p(42), cy, CLAIR);
		}
		partie(g, "Si la tienne tombe", xb + n, yb + p(156), ib);
		lignes(g, "Ils te prennent la même chose, et ta ville est affaiblie pendant 48 h. Ensuite, 7 jours de trêve.", Suivi.FIN, xb + n, yb + p(188), ib, p(25), 2, DOUX);
		filet(g, xb + n, yb + p(236), ib);
		texte(g, "Arrêter la guerre", Suivi.GRAS, xb + n, yb + hb - p(65), REFUS);
		texte(g, "Tu perds, mais tu paies moitié moins", Suivi.FIN, xb + n, yb + hb - p(37), DOUX);
		bt(g, "Capituler", null, xb + b - n - p(170), yb + hb - p(74), p(170), p(46), 5);
	}

	private static void paix(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(660), xb = x + a + p(16), b = w - a - p(16), m = p(18), h1 = p(84), ia = a - 2 * m, ib = b - 2 * m;
		panneau(g, x, y, a, h1, 0xFF2F6A4A);
		g.fillGradient(x, y, x + a, y + h1, 0x307BE39A, 0x007BE39A);
		vl(g, "guerre_bouclier", x + m + p(24), y + h1 / 2, 48);
		texte(g, "Ta ville est en paix", GRAND, x + m + p(66), y + p(32), 0xFFC9F5D5);
		texte(g, "Tu peux demander une guerre, une seule à la fois", Suivi.FIN, x + m + p(66), y + p(60), DOUX);
		int yb = y + h1 + p(16), hb = h - h1 - p(16);
		panneau(g, x, yb, a, hb, FIN);
		partie(g, "Les autres villes", x + m, yb + p(26), ia);
		String[][] v = { { "Rochenoire", "9 habitants, 24 parcelles", "" }, { "Pont-aux-Ormes", "4 habitants, 13 parcelles", "" }, { "Haut-Sapin", "7 habitants, 31 parcelles", "En trêve, encore 3 jours" }, { "Brisecorne", "5 habitants, 19 parcelles", "Déjà en guerre" }, { "Lys d'Argent", "2 habitants, 9 parcelles", "Fondée il y a moins de 3 jours" } };
		for (int i = 0; i < 5; i++) {
			int yy = yb + p(48) + i * p(80), rh = p(72);
			boolean ok = v[i][2].isEmpty(), la = i == 0;
			rang(g, x + m, yy, ia, rh, la ? OR : ok ? 0xFF2F5F86 : 0xFF1C2C3D);
			if (la) Suivi.fond(g, x + m, yy, ia, rh, p(60), 0x906B5423);
			blason(g, i + 1, x + m + p(18), yy + (rh - p(40)) / 2, false);
			texte(g, v[i][0], Suivi.GRAS, x + m + p(66), yy + p(25), ok ? CLAIR : GRIS);
			texte(g, v[i][1], Suivi.FIN, x + m + p(66), yy + p(49), ok ? DOUX : GRIS);
			if (ok) { if (la) signe(g, "coche", x + m + ia - p(28), yy + rh / 2, 18, OR); } else { int l = large(v[i][2], Suivi.FIN); texte(g, v[i][2], Suivi.FIN, x + m + ia - p(18) - l, yy + rh / 2, PALE); signe(g, "cadenas", x + m + ia - p(36) - l, yy + rh / 2, 18, GRIS); }
		}
		// la guerre qu'on demanderait
		int hd = p(340);
		panneau(g, xb, y, b, hd, 0xFF7A3B30);
		g.fillGradient(xb, y, xb + b, y + p(110), 0x38A8321E, 0x00A8321E);
		blason(g, 1, xb + m, y + p(16), true);
		texte(g, "Rochenoire", GROS, xb + m + p(74), y + p(40), CLAIR);
		texte(g, "Son maire est Corvin", Suivi.FIN, xb + m + p(74), y + p(74), DOUX);
		String[][] s = { { "Prix", "2 500 pièces, de ta bourse" }, { "Durée", "72 heures" }, { "Accord", "L'équipe d'Elyndra décide" }, { "À gagner", "Jusqu'à 1 960 pièces et du butin" } };
		for (int i = 0; i < 4; i++) { int yy = y + p(132) + i * p(38); filet(g, xb + m, yy - p(19), ib); ligne(g, s[i][0], s[i][1], xb + m, yy, ib, i == 0 ? ORCLAIR : CLAIR); }
		bt(g, "Demander la guerre", "epees", xb + m, y + hd - p(64), ib, p(48), 4);
		// avant
		int ys = y + hd + p(16), hs = h - hd - p(16);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, "Tes guerres, 3 gagnées, 1 perdue", xb + m, ys + p(26), ib);
		String[][] o = { { "3", "Haut-Sapin", "Gagnée le 26 décembre", "1" }, { "4", "Brisecorne", "Perdue le 14 décembre", "0" }, { "2", "Pont-aux-Ormes", "Gagnée le 7 décembre", "1" } };
		for (int i = 0; i < 3; i++) {
			int yy = ys + p(62) + i * p(38);
			boolean gagne = o[i][3].equals("1");
			if (i > 0) filet(g, xb + m, yy - p(19), ib);
			texte(g, o[i][1], Suivi.BUT, xb + m, yy, CLAIR);
			droite(g, o[i][2], Suivi.FIN, xb + b - m, yy, gagne ? VERT : REFUS);
		}
		filet(g, xb + m, ys + p(157), ib);
		signe(g, "coche", xb + m + p(9), ys + p(180), 18, VERT);
		texte(g, "Gobelins : le Fortin de la Veille tient bon", Suivi.FIN, xb + m + p(28), ys + p(180), DOUX);
	}

	// ------------------------------------------------------------------ trésor
	private static void tresor(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int hs = p(352), m = p(18);
		tout(g, "salle", x, y, w, hs);
		Suivi.rect(g, x, y, w, p(68), 0xD8070D15);
		g.fillGradient(x, y + p(68), x + w, y + p(108), 0xD8070D15, 0x00070D15);
		g.fillGradient(x, y + hs - p(120), x + w, y + hs - p(56), 0x00070D15, 0xE0070D15);
		Suivi.rect(g, x, y + hs - p(56), w, p(56), 0xE0070D15);
		// le solde
		int mi = x + w / 2, l = large("8 640", SOMME), a = mi - (l + p(56)) / 2;
		objet(g, "gl_piece", a + p(20), y + p(38), 40);
		texte(g, "8 640", SOMME, a + p(56), y + p(38), ORCLAIR);
		texte(g, "La salle du Trésor", GRAND, x + m, y + p(30), TITRE);
		texte(g, "2 reliques sur les 6 d'Elyndra", Suivi.FIN, x + m, y + p(60), DOUX);
		bt(g, "Registre", "livre", x + w - m - p(140), y + p(14), p(140), p(36), 0);
		// les niches
		double pas = 43;
		String[] r = { null, null, "relique_larme_rose", "relique_clef_seuils", null, null }, noms = { "", "", "Larme de la Rose", "Clef des Seuils", "", "" }, eff = { "", "", "+ 3 % d'expérience", "+ 15 % sur les boss", "", "" };
		int[] c = { 0, 0, 0xFFFF8FBF, 0xFFFFD66E, 0, 0 };
		for (int i = 0; i < 6; i++) {
			int cx = mi + (int) Math.round(p(1) * (i - 2.5) * 4 * pas), cy = y + p(128), by = y + hs - p(28);
			if (r[i] == null) { centre(g, "Place vide", Suivi.FIN, cx, by, GRIS); continue; }
			int t = p(230);
			g.blit(RenderPipelines.GUI_TEXTURED, image("halo"), cx - t / 2, cy - t / 2, 0F, 0F, t, t, 128, 128, 128, 128, 0xB0000000 | c[i] & 0xFFFFFF);
			vl(g, r[i], cx, cy, 96);
			centre(g, noms[i], Suivi.GRAS, cx, by - p(11), c[i]);
			centre(g, eff[i], Suivi.LETTRE, cx, by + p(12), CLAIR);
		}
		cadre(g, x, y, w, hs, Suivi.trait(2), 0xFF8A6D30);
		// les bénédictions
		int yb = y + hs + p(14), hb = h - hs - p(14), dw = p(330), bw = (w - dw - 4 * p(12)) / 4;
		String[][] b = { { "mc:experience_bottle", "des Archives", "+ 10 % d'expérience, partout", "19 h" }, { "mc:glistering_melon_slice", "du Foyer", "Tu te soignes en ville, hors combat", "5 h" }, { "mc:gold_nugget", "de l'Abondance", "10 % de chances de doubler un butin", "1 200" }, { "mc:feather", "des Chemins", "+ 10 % de vitesse en ville", "600" } };
		for (int i = 0; i < 4; i++) {
			int bx = x + i * (bw + p(12)), n = p(14);
			boolean on = i < 2;
			panneau(g, bx, yb, bw, hb, on ? 0xFF3F8A5A : FIN);
			if (on) g.fillGradient(bx, yb, bx + bw, yb + hb, 0x387BE39A, 0x087BE39A);
			objet(g, b[i][0], bx + n + p(20), yb + p(36), 40);
			texte(g, "Faveur", Suivi.LETTRE, bx + n + p(46), yb + p(25), PALE);
			texte(g, b[i][1], Suivi.GRAS, bx + n + p(46), yb + p(47), on ? 0xFFC9F5D5 : CLAIR);
			lignes(g, b[i][2], Suivi.FIN, bx + n, yb + p(84), bw - 2 * n, p(25), 2, DOUX);
			int yy = yb + hb - p(54), bh = p(42);
			if (on) { signe(g, "coche", bx + n + p(9), yy + bh / 2, 18, VERT); texte(g, "Encore " + b[i][3], Suivi.GRAS, bx + n + p(28), yy + bh / 2, VERT); }
			else { bt(g, "", null, bx + n, yy, bw - 2 * n, bh, 1); int k0 = large("Activer", Suivi.GRAS), q = k0 + p(40) + large(b[i][3], Suivi.GRAS), o = bx + (bw - q) / 2; texte(g, "Activer", Suivi.GRAS, o, yy + bh / 2, 0xFFFFF3D0); objet(g, "gl_piece", o + k0 + p(21), yy + bh / 2, 28); texte(g, b[i][3], Suivi.GRAS, o + k0 + p(38), yy + bh / 2, 0xFFFFE7B0); }
		}
		// donner
		int dx = x + w - dw, n = p(16), k = (dw - 2 * n - p(10)) / 2;
		panneau(g, dx, yb, dw, hb, FIN);
		texte(g, "Faire un don", Suivi.GRAS, dx + n, yb + p(24), TITRE);
		String[] d = { "100", "500", "1 000", "5 000" };
		for (int i = 0; i < 4; i++) bt(g, d[i], null, dx + n + i % 2 * (k + p(10)), yb + p(44) + i / 2 * p(46), k, p(38), 0);
		bt(g, "Une autre somme", null, dx + n, yb + hb - p(54), dw - 2 * n, p(42), 3);
	}

	private static void registre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(776), xb = x + a + p(16), b = w - a - p(16), m = p(18), ia = a - 2 * m, ib = b - 2 * m;
		panneau(g, x, y, a, h, FIN);
		partie(g, "Registre du Trésor", x + m, y + p(26), ia);
		String[][] r = { { "Aujourd'hui, 18 h 42", "Kael", "Don", "+ 500" }, { "Aujourd'hui, 17 h 05", "Lunaria", "Un Démesuré vaincu", "+ 46" }, { "Aujourd'hui, 14 h 10", "Oriane", "Faveur des Archives", "- 1 500" }, { "Aujourd'hui, 0 h 30", "Oriane", "Faveur du Foyer", "- 800" }, { "Hier, 21 h 16", "Kael", "Le boss mondial vaincu", "+ 172" }, { "Hier, 20 h 02", "Tibor", "Don", "+ 1 000" }, { "Le 26 décembre", "", "Rançon de Haut-Sapin", "+ 1 120" }, { "Le 26 décembre", "", "Butin de guerre sur Haut-Sapin", "+ 430" }, { "Le 25 décembre", "Maelis", "Don", "+ 100" } };
		for (int i = 0; i < 9; i++) {
			int yy = y + p(74) + i * p(56);
			boolean plus = r[i][3].startsWith("+");
			if (i > 0) filet(g, x + m, yy - p(28), ia);
			texte(g, r[i][0], Suivi.FIN, x + m, yy, PALE);
			texte(g, r[i][2], Suivi.BUT, x + m + p(210), yy, CLAIR);
			if (!r[i][1].isEmpty()) texte(g, r[i][1], Suivi.FIN, x + m + p(500), yy, DOUX);
			droite(g, r[i][3], Suivi.GRAS, x + a - m, yy, plus ? VERT : REFUS);
		}
		panneau(g, xb, y, b, p(400), FIN);
		partie(g, "Grands donateurs", xb + m, y + p(26), ib);
		String[][] d = { { "0", "6 400" }, { "1", "4 150" }, { "2", "2 300" }, { "3", "1 250" }, { "4", "600" } };
		for (int i = 0; i < 5; i++) {
			int yy = y + p(48) + i * p(69);
			String[] q = GENS[i];
			if (i > 0) filet(g, xb + m, yy, ib);
			centre(g, String.valueOf(i + 1), Suivi.GRAS, xb + m + p(12), yy + p(34), i == 0 ? OR : i == 1 ? 0xFFD6E0EE : i == 2 ? 0xFFE7A271 : GRIS);
			tete(g, q[0], xb + m + p(38), yy + p(34) - Math.round(p(40) / 8F) * 4, p(40), i == 0 ? OR : 0xFF2B3947);
			texte(g, q[1], Suivi.GRAS, xb + m + p(96), yy + p(34), CLAIR);
			droite(g, d[i][1], Suivi.GRAS, xb + b - m, yy + p(34), ORCLAIR);
		}
		int ys = y + p(416), hs = h - p(416);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, "Gagné sur les boss", xb + m, ys + p(26), ib);
		ligne(g, "Aujourd'hui", "46 sur 690", xb + m, ys + p(62), ib, CLAIR);
		barre(g, xb + m, ys + p(80), ib, p(10), 46 / 690.0, OR);
		texte(g, "Repart de zéro chaque jour", Suivi.FIN, xb + m, ys + p(116), PALE);
	}

	// ------------------------------------------------------------------ réglages
	private static void reglages(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(640), xb = x + a + p(16), b = w - a - p(16), m = p(18), ia = a - 2 * m, ib = b - 2 * m, c1 = x + a - m - p(170), c2 = x + a - m - p(50);
		panneau(g, x, y, a, h, FIN);
		texte(g, "Qui peut faire quoi ?", Suivi.GRAS, x + m, y + p(30), TITRE);
		centre(g, "Résidents", Suivi.BUT, c1, y + p(30), CLAIR);
		centre(g, "Visiteurs", Suivi.BUT, c2, y + p(30), CLAIR);
		String[][] r = { { "construire", "Construire et casser", "10" }, { "coffres", "Ouvrir les coffres", "10" }, { "fours", "Utiliser les fours", "10" }, { "portes", "Ouvrir les portes", "11" }, { "mecanismes", "Boutons et leviers", "10" }, { "animaux", "Animaux et villageois", "10" }, { "ateliers", "Établis et enclumes", "11" } };
		for (int i = 0; i < 7; i++) {
			int yy = y + p(54) + i * p(72), mil = yy + p(36);
			filet(g, x + m, yy, ia);
			vl(g, "perm_" + r[i][0], x + m + p(26), mil, 48);
			texte(g, r[i][1], Suivi.BUT, x + m + p(68), mil, CLAIR);
			for (int k = 0; k < 2; k++) {
				boolean oui = r[i][2].charAt(k) == '1';
				int t = p(34), cx = (k == 0 ? c1 : c2) - t / 2;
				Suivi.rect(g, cx, mil - t / 2, t, t, oui ? 0xFF1C4A30 : 0xFF0A131E); cadre(g, cx, mil - t / 2, t, t, Suivi.trait(oui ? 2 : 1), oui ? VERT : 0xFF3A4C5E);
				if (oui) signe(g, "coche", cx + t / 2, mil, 18, VERT); else signe(g, "croix", cx + t / 2, mil, 18, 0xFF5A6C7E);
			}
		}
		// le maire
		int h1 = p(410);
		panneau(g, xb, y, b, h1, FIN);
		signe(g, "couronne", xb + m + p(9), y + p(29), 18, OR);
		partie(g, "Réservé au maire", xb + m + p(30), y + p(30), ib - p(30));
		String[][] s = { { "destrier", "Montures des visiteurs", "Bienvenues dans ta ville", "Refuser" }, { "pnj_voyage", "Maître de Voyage", "Posé dans la ville", "Déplacer" }, { "couronne", "Gardien du Trésor", "Pas encore posé", "Poser" }, { "onglet_ville_actif", "La bannière", "Se déplace une fois par jour", "Déplacer" }, { "onglet_ville", "Une deuxième ville", "Au niveau 5, pour 10 000 pièces", "" } };
		for (int i = 0; i < 5; i++) {
			int yy = y + p(54) + i * p(70), mil = yy + p(35);
			boolean ferme = s[i][3].isEmpty();
			filet(g, xb + m, yy, ib);
			if (i == 0) objet(g, "mt_destrier", xb + m + p(26), mil, 48); else vl(g, s[i][0], xb + m + p(26), mil, 48);
			texte(g, s[i][1], Suivi.GRAS, xb + m + p(68), mil - p(12), ferme ? GRIS : CLAIR);
			texte(g, s[i][2], Suivi.FIN, xb + m + p(68), mil + p(13), i == 0 ? VERT : ferme ? GRIS : DOUX);
			if (ferme) signe(g, "cadenas", xb + b - m - p(60), mil, 24, GRIS); else bt(g, s[i][3], null, xb + b - m - p(120), mil - p(19), p(120), p(38), 0);
		}
		// dissoudre
		int ys = y + h1 + p(16), hs = h - h1 - p(16);
		panneau(g, xb, ys, b, hs, 0xFF7A3B30);
		g.fillGradient(xb, ys, xb + b, ys + hs, 0x30A8321E, 0x10A8321E);
		signe(g, "alerte", xb + m + p(12), ys + p(32), 24, ROUGE);
		texte(g, "Dissoudre la ville", Suivi.GRAS, xb + m + p(36), ys + p(32), 0xFFFFC9B8);
		lignes(g, "Tout disparaît, pour toujours. Impossible pendant une guerre.", Suivi.FIN, xb + m, ys + p(68), ib - p(190), p(25), 2, DOUX);
		bt(g, "Dissoudre", null, xb + b - m - p(160), ys + hs - p(66), p(160), p(46), 5);
	}

	// ------------------------------------------------------------------ les actions graves
	private static void grave(GuiGraphicsExtractor g, int fx, int fy, int fw, int fh, int e) {
		Suivi.rect(g, fx, fy, fw, fh, 0xC0050810);
		int w = p(600), h = p(e == EXCLURE ? 296 : e == DECLARER ? 430 : 392), x = fx + (fw - w) / 2, y = fy + (fh - h) / 2, m = p(28), i = w - 2 * m, mi = x + w / 2;
		fenetre(g, x, y, w, h, ROUGE);
		g.fillGradient(x, y, x + w, y + p(120), 0x40A8321E, 0x00A8321E);
		String t = e == EXCLURE ? "Exclure Tibor ?" : e == DECLARER ? "Demander la guerre ?" : "Dissoudre Valbrume ?";
		signe(g, "alerte", mi, y + p(44), 34, ROUGE);
		centre(g, t, GROS, mi, y + p(92), CLAIR);
		int by = y + h - p(74), bw = (i - p(14)) / 2, yy = y + p(134);
		String oui = "Oui, exclure";
		boolean pret = true;
		if (e == EXCLURE) {
			centre(g, "Tibor n'aura plus accès à la ville ni au Trésor.", Suivi.BUT, mi, yy, CLAIR);
			centre(g, "Tu pourras toujours l'inviter de nouveau.", Suivi.FIN, mi, yy + p(32), DOUX);
		} else if (e == DECLARER) {
			centre(g, "Valbrume contre Rochenoire, pendant 72 heures", Suivi.BUT, mi, yy, CLAIR);
			centre(g, "Si tu perds, tu paies jusqu'à 1 720 pièces à leur ville.", Suivi.FIN, mi, yy + p(32), REFUS);
			centre(g, "Si l'équipe refuse, tes 2 500 pièces te sont rendues.", Suivi.FIN, mi, yy + p(60), DOUX);
			champ(g, "Dis à l'équipe pourquoi", "Ils attaquent nos marchands sur la route.", x + m, yy + p(94), i);
			oui = "Envoyer, 2 500 pièces";
		} else {
			centre(g, "Tes 18 parcelles, tes réserves et ton Trésor disparaissent.", Suivi.BUT, mi, yy, CLAIR);
			centre(g, "Rien ne sera rendu, et on ne peut pas revenir en arrière.", Suivi.FIN, mi, yy + p(32), REFUS);
			champ(g, "Écris le nom de ta ville pour confirmer", "Valbr", x + m, yy + p(66), i);
			oui = "Dissoudre"; pret = false;
		}
		bt(g, "Annuler", null, x + m, by, bw, p(48), 0);
		bt(g, oui, null, x + m + bw + p(14), by, bw, p(48), pret ? 4 : 2);
	}
	private static void champ(GuiGraphicsExtractor g, String titre, String mot, int x, int y, int w) {
		texte(g, titre, Suivi.FIN, x, y, DOUX);
		int h = p(46), yy = y + p(18);
		Suivi.rect(g, x, yy, w, h, 0xF0050A11); cadre(g, x, yy, w, h, Suivi.trait(1), BORD);
		int l = texte(g, mot, Suivi.BUT, x + p(16), yy + h / 2, CLAIR);
		Suivi.rect(g, x + p(18) + l, yy + p(12), Suivi.trait(2), h - p(24), CLAIR);
	}

	// ------------------------------------------------------------------ sans ville
	private static void sansVille(GuiGraphicsExtractor g, int le, int he) {
		int w = p(1120), h = p(640), x = (le - w) / 2, y = (he - h) / 2 - p(30), m = p(20), n = p(20);
		fenetre(g, x, y, w, h, BORD);
		blason(g, 6, x + m, y + p(14), true);
		texte(g, "Pas encore de ville", GROS, x + p(96), y + p(36), CLAIR);
		texte(g, "Une ville protège tes constructions et tes coffres", Suivi.BUT, x + p(96), y + p(74), DOUX);
		signe(g, "croix", x + w - p(30), y + p(30), 18, DOUX);
		int cy = y + p(112), ch = h - p(112) - m, a = (w - 2 * m - p(16)) / 2, xa = x + m, xb = xa + a + p(16), i2 = a - 2 * n;
		// fonder
		panneau(g, xa, cy, a, ch, 0xFF8A6D30);
		g.fillGradient(xa, cy, xa + a, cy + p(100), 0x30E0B85C, 0x00E0B85C);
		vl(g, "onglet_ville_actif", xa + n + p(24), cy + p(44), 64);
		texte(g, "Fonder ta ville", GRAND, xa + n + p(72), cy + p(32), TITRE);
		texte(g, "Tu en deviens le maire", Suivi.FIN, xa + n + p(72), cy + p(62), DOUX);
		String[][] s = { { "Aide Tancrède, au campement", "Sa quête : « Une terre à ton nom »" }, { "Achète la bannière d'Ysaline", "500 pièces, et tu choisis le nom" }, { "Plante-la où tu veux vivre", "9 parcelles tout de suite, 3 autres offertes" } };
		for (int i = 0; i < 3; i++) {
			int yy = cy + p(100) + i * p(82), r = p(38), mil = yy + p(41), c = i == 0 ? VERT : i == 1 ? OR : GRIS;
			filet(g, xa + n, yy, i2);
			Suivi.rect(g, xa + n, mil - r / 2, r, r, 0xFF0A131E); cadre(g, xa + n, mil - r / 2, r, r, Suivi.trait(i == 1 ? 2 : 1), c);
			if (i == 0) signe(g, "coche", xa + n + r / 2, mil, 18, VERT); else centre(g, String.valueOf(i + 1), Suivi.GRAS, xa + n + r / 2, mil, c);
			texte(g, s[i][0], Suivi.GRAS, xa + n + p(58), mil - p(13), i == 0 ? DOUX : CLAIR);
			texte(g, s[i][1], Suivi.FIN, xa + n + p(58), mil + p(14), i == 0 ? PALE : DOUX);
		}
		texte(g, "Le nom ne changera plus", Suivi.FIN, xa + n, cy + ch - p(92), PALE);
		droite(g, "tu as 1 240 pièces", Suivi.FIN, xa + a - n, cy + ch - p(92), ORCLAIR);
		bt(g, "Choisir le nom, 500 pièces", "crayon", xa + n, cy + ch - p(70), i2, p(50), 1);
		// rejoindre
		panneau(g, xb, cy, a, ch, FIN);
		g.fillGradient(xb, cy, xb + a, cy + p(100), 0x304D86B4, 0x004D86B4);
		vl(g, "residents", xb + n + p(24), cy + p(44), 64);
		texte(g, "Rejoindre une ville", GRAND, xb + n + p(72), cy + p(32), TITRE);
		texte(g, "Un maire ou un adjoint t'invite", Suivi.FIN, xb + n + p(72), cy + p(62), DOUX);
		int yi = cy + p(100), hi = p(128);
		rang(g, xb + n, yi, i2, hi, OR); g.fillGradient(xb + n, yi, xb + n + i2, yi + hi, 0x40E0B85C, 0x08E0B85C);
		blason(g, 0, xb + n + p(18), yi + p(16), false);
		texte(g, "Oriane t'invite à Valbrume", Suivi.GRAS, xb + n + p(66), yi + p(25), CLAIR);
		texte(g, "6 habitants, encore 4 min pour répondre", Suivi.FIN, xb + n + p(66), yi + p(50), DOUX);
		int bw = (i2 - p(36) - p(12)) / 2;
		bt(g, "Refuser", null, xb + n + p(18), yi + hi - p(56), bw, p(40), 3);
		bt(g, "Accepter", "coche", xb + n + p(18) + bw + p(12), yi + hi - p(56), bw, p(40), 1);
		int yl = yi + hi + p(28);
		partie(g, "Les villes d'Elyndra", xb + n, yl, i2);
		String[][] v = { { "Rochenoire", "9 habitants" }, { "Haut-Sapin", "7 habitants" }, { "Valbrume", "6 habitants" }, { "Brisecorne", "5 habitants" } };
		int[] bl = { 1, 3, 0, 4 };
		for (int i = 0; i < 4; i++) {
			int yy = yl + p(18) + i * p(52), mil = yy + p(26);
			if (i > 0) filet(g, xb + n, yy, i2);
			blason(g, bl[i], xb + n + p(4), mil - p(20), false);
			texte(g, v[i][0], Suivi.BUT, xb + n + p(48), mil, CLAIR);
			droite(g, v[i][1], Suivi.FIN, xb + a - n, mil, DOUX);
		}
	}
}
