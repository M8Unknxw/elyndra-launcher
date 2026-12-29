package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis du profil. Croquis.etat : 0 personnage, 1 quêtes, 2 exploits, 3 familiers, 4 poissons, 5 ville, 6 garde-robe, 7 autres joueurs, 8 le profil d'un autre, 9 une page qu'il garde pour lui. */
final class CroquisProfil extends Croquis.Ecran {
	private static final int L = 1280, H = 800;
	private static final String[] ONGLETS = { "Personnage", "Quêtes", "Exploits", "Collection", "Ville", "Garde-robe" }, SIGNES = { "perso", "quete", "exploit", "collection", "ville", "garde" };
	private static final int[] QUEL = { 0, 1, 2, 3, 3, 4, 5, -1, 0, 1 };

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(24), m = p(20);
		boolean moi = e < 8;
		int voie = moi ? 1 : 2, v = VOIES[voie];
		fenetre(g, x, y, w, h, v);
		embleme(g, voie, x + m, y + p(14), p(76));
		int l = texte(g, moi ? "Kael" : "Lunaria", GROS, x + p(112), y + p(35), CLAIR);
		texte(g, moi ? "Fléau des Seigneurs" : "Elin éveillé", Suivi.GRAS, x + p(112) + l + p(16), y + p(38), TITRE);
		l = texte(g, moi ? "Pyromancien, niveau 31" : "Nécromancien, niveau 26", Suivi.BUT, x + p(112), y + p(74), v);
		barre(g, x + p(112) + l + p(20), y + p(70), p(220), p(10), moi ? .62 : .35, v);
		texte(g, moi ? "encore 2 480 pour le niveau 32" : "encore 1 900 pour le niveau 27", Suivi.LETTRE, x + p(112) + l + p(254), y + p(75), PALE);
		signe(g, "croix", x + w - p(30), y + p(30), 18, DOUX);
		int bw = p(200);
		bouton(g, "Autres joueurs", "loupe", x + w - p(62) - bw, y + p(16), bw, p(36), e == 7 ? 1 : 0, false);
		if (moi) {
			int a = x + w - m, n = large("12 480 pièces", Suivi.GRAS);
			texte(g, "12 480 pièces", Suivi.GRAS, a - n, y + p(76), ORCLAIR);
			objet(g, "gl_piece", a - n - p(20), y + p(76), 28);
		}
		// les onglets
		int oy = y + p(104), oh = p(50), ow = (w - 2 * m) / 6;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 6; i++) {
			boolean la = QUEL[e] == i;
			int ox = x + m + i * ow, tl = large(ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT), a = ox + (ow - tl - p(34)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			signe(g, SIGNES[i], a + p(12), oy + oh / 2, 24, la ? ORCLAIR : SIGNE);
			texte(g, ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT, a + p(34), oy + oh / 2, la ? CLAIR : DOUX);
		}
		int cy = oy + oh + p(18), ch = p(566), cx = x + m, cw = w - 2 * m;
		switch (e) {
			case 0, 8 -> personnage(g, cx, cy, cw, ch, moi);
			case 1 -> quetes(g, cx, cy, cw, ch);
			case 2 -> exploits(g, cx, cy, cw, ch);
			case 3, 4 -> collection(g, cx, cy, cw, ch, e == 4);
			case 5 -> ville(g, cx, cy, cw, ch);
			case 6 -> garde(g, cx, cy, cw, ch);
			case 7 -> joueurs(g, cx, cy, cw, ch);
			default -> {
				panneau(g, cx, cy, cw, ch, FIN);
				signe(g, "cadenas", cx + cw / 2, cy + ch / 2 - p(40), 34, SIGNE);
				centre(g, "Lunaria garde cette page privée", Suivi.GRAS, cx + cw / 2, cy + ch / 2 + p(8), CLAIR);
				centre(g, "Tu peux regarder les autres onglets", Suivi.FIN, cx + cw / 2, cy + ch / 2 + p(38), DOUX);
			}
		}
		// qui peut voir
		int by = y + h - p(26);
		if (moi && e != 6 && e != 7) {
			boolean cache = e == 5;
			signe(g, cache ? "cache" : "oeil", x + m + p(12), by, 24, cache ? GRIS : VERT);
			l = texte(g, cache ? "Toi seul vois cette page" : "Tout le monde voit cette page", Suivi.FIN, x + m + p(34), by, cache ? DOUX : CLAIR);
			texte(g, cache ? "La montrer" : "La cacher", Suivi.FIN, x + m + p(34) + l + p(16), by, SIGNE);
		} else if (e == 6) texte(g, "Une tenue change ton allure, jamais ta force", Suivi.FIN, x + m, by, PALE);
		else if (e == 7) texte(g, "Clique un joueur pour voir son profil", Suivi.FIN, x + m, by, PALE);
	}

	// ------------------------------------------------------------------ personnage
	private static void ligne(GuiGraphicsExtractor g, String a, String b, int x, int y, int w, int c) { texte(g, a, Suivi.FIN, x, y, DOUX); droite(g, b, Suivi.GRAS, x + w, y, c); }

	private static void personnage(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean moi) {
		int a = p(420), b = p(388), c = w - a - b - 2 * p(16), xb = x + a + p(16), xc = xb + b + p(16), m = p(18);
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y + h / 3, x + a, y + h - p(76), 0x00000000 | VOIES[moi ? 1 : 2] & 0xFFFFFF, 0x30000000 | VOIES[moi ? 1 : 2] & 0xFFFFFF);
		Croquis.personnage(g, moi ? Croquis.moi : Croquis.autre, x + p(84), y + p(14), a - p(168), h - p(100), 190, moi ? 24 : -24);
		String[] pi = moi ? new String[] { "heaume_veilleur", "plastron_veilleur", "cuissots_veilleur", "sabatons_veilleur" } : new String[] { "chapeau_lavelune", "robe_lavelune", "pantalon_lavelune", "bottes_lavelune" };
		int k = p(64);
		for (int i = 0; i < 4; i++) { cellule(g, x + m, y + m + i * p(74), k, 0xFF3F627F, false); objet(g, pi[i], x + m + k / 2, y + m + i * p(74) + k / 2, 48); }
		String[] mains = { "jq_baguette", moi ? null : "nacre" };
		for (int i = 0; i < 2; i++) { cellule(g, x + a - m - k, y + m + i * p(74), k, mains[i] == null ? 0xFF1C2C3D : 0xFF3F627F, false); if (mains[i] != null) objet(g, mains[i], x + a - m - k / 2, y + m + i * p(74) + k / 2, 48); }
		int by = y + h - p(76);
		Suivi.rect(g, x, by, a, p(76), 0xC0060B12); filet(g, x, by, a);
		texte(g, "Titre affiché", Suivi.LETTRE, x + m, by + p(22), PALE);
		texte(g, moi ? "Fléau des Seigneurs" : "Elin éveillé", Suivi.GRAS, x + m, by + p(50), TITRE);
		if (moi) bouton(g, "Changer", null, x + a - m - p(110), by + p(20), p(110), p(36), 0, false);

		// ses forces
		panneau(g, xb, y, b, p(330), FIN);
		partie(g, "Ses forces".replace("Ses", moi ? "Tes" : "Ses"), xb + m, y + p(24), b - 2 * m);
		String[][] s = { { "Vie", "26" }, { "Attaque", "9" }, { "Critique", "12 %" }, { "Vol de vie", "3 %" }, { "Armure", "18" }, { "Robustesse", "8" }, { "Résistance magique", "14 %" }, { "Vitesse", "100 %" } };
		for (int i = 0; i < 8; i++) { int yy = y + p(58) + i * p(33); if (i > 0) filet(g, xb + m, yy - p(17), b - 2 * m); ligne(g, s[i][0], s[i][1], xb + m, yy, b - 2 * m, CLAIR); }
		// sorts
		int ys = y + p(330) + p(16), hs = h - p(346);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, moi ? "Tes sorts" : "Ses sorts", xb + m, ys + p(24), b - 2 * m);
		String[] so = moi ? new String[] { "sort_boule_de_feu", "sort_mur_de_flammes", "sort_dash_enflamme", "sort_meteore", "sort_souffle_dragon" } : new String[] { "sort_toucher_funeste", "sort_squelette_serviteur", "sort_malediction", "sort_explosion_os", "sort_drain_ame" };
		for (int i = 0; i < 5; i++) { int xx = xb + m + i * (b - 2 * m - p(60)) / 4; cellule(g, xx, ys + p(46), p(60), 0xFF3F627F, false); objet(g, so[i], xx + p(30), ys + p(76), 48); }
		String[][] bo = { { "Magie", "+ 18 %" }, { "Expérience", "+ 5 %" }, { "Récolte double", "4 %" } };
		for (int i = 0; i < 3; i++) ligne(g, bo[i][0], bo[i][1], xb + m, ys + p(130) + i * p(29), b - 2 * m, VERT);

		// en ce moment
		panneau(g, xc, y, c, p(330), FIN);
		partie(g, "En ce moment", xc + m, y + p(24), c - 2 * m);
		String[][] t = moi ? new String[][] { { "parchemin_histoire_encours", "Une présence obscure", "Quête suivie" }, { "vl_couronne", "Valbrume", "Ville, adjoint du maire" }, { "mt_grand_ara", "Grand Ara d'Azurine", "Monture" }, { "f6_grand_chat_sorcier", "Chat Sorcier", "Familier, niveau 12" } }
			: new String[][] { { "parchemin_histoire_encours", "La liste de Tancrède", "Quête suivie" }, { "vl_couronne", "Valbrume", "Ville, résident" }, { "mt_renne", "Renne blanc au nez rouge", "Monture" }, { "f6_grand_chat_lune", "Chat de Lune", "Familier, niveau 20" } };
		for (int i = 0; i < 4; i++) {
			int yy = y + p(48) + i * p(69);
			if (i > 0) filet(g, xc + m, yy, c - 2 * m);
			objet(g, t[i][0], xc + m + p(24), yy + p(35), 48);
			coupe(g, t[i][1], Suivi.GRAS, xc + m + p(64), yy + p(24), c - 2 * m - p(64), CLAIR);
			texte(g, t[i][2], Suivi.FIN, xc + m + p(64), yy + p(48), PALE);
		}
		panneau(g, xc, ys, c, hs, FIN);
		partie(g, "À propos", xc + m, ys + p(24), c - 2 * m);
		int yy = lignes(g, moi ? "« Toujours partant pour un donjon. »" : "« Je dors le jour. »", Suivi.BUT, xc + m, ys + p(58), c - 2 * m - p(30), p(27), 2, CLAIR);
		if (moi) signe(g, "crayon", xc + c - m - p(9), ys + p(58), 18, SIGNE);
		String[][] q = { { "Temps de jeu", moi ? "142 h" : "Caché" }, { "Arrivée", moi ? "12 novembre" : "3 décembre" }, };
		for (int i = 0; i < 2; i++) {
			int z = ys + p(146) + i * p(36), o = moi ? p(32) : 0;
			filet(g, xc + m, z - p(18), c - 2 * m);
			ligne(g, q[i][0], q[i][1], xc + m, z, c - 2 * m - o, !moi && i == 0 ? GRIS : CLAIR);
			if (moi) signe(g, i == 0 ? "oeil" : "cache", xc + c - m - p(9), z, 18, i == 0 ? VERT : GRIS);
		}
	}

	// ------------------------------------------------------------------ quêtes
	private static void quetes(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(690), b = w - a - p(16), xb = x + a + p(16), m = p(18);
		panneau(g, x, y, a, h, FIN);
		texte(g, "En cours", Suivi.GRAS, x + m, y + p(27), CLAIR);
		int l = large("En cours", Suivi.GRAS);
		Suivi.rect(g, x + m, y + p(43), l, p(3), OR);
		texte(g, "Finies", Suivi.BUT, x + m + l + p(28), y + p(27), PALE);
		droite(g, "8 chapitres sur 14, 23 services rendus", Suivi.FIN, x + a - m, y + p(27), DOUX);
		filet(g, x, y + p(46), a);
		String[][] q = { { "parchemin_histoire_encours", "Une présence obscure", "Suivre les traces au nord de Velika", "0", "1" }, { "parchemin_service_encours", "Une plume dans le noir", "Suivre les plumes lumineuses", "1", "1" }, { "parchemin_service_encours", "Les glyphes endormis", "Parler à l'enchanteur", "1", "0" },
			{ "parchemin_service_encours", "Au fil de la lavande", "Cueillir des brins de Lavelune", "1", "0" }, { "parchemin_service_encours", "PIERRE... Terre ?", "Parler au golem coincé dans le buisson", "1", "0" }, { "parchemin_service_attente", "Des bruits sous les pavés", "Revient chaque jour", "2", "0" } };
		int[] c = { 0xFFFF8A3D, 0xFFFFD84A, VERT };
		String[] n = { "Histoire", "Service", "Tâche" };
		int pas = p(84);
		for (int i = 0; i < q.length; i++) {
			int yy = y + p(54) + i * pas, t = Integer.parseInt(q[i][3]);
			boolean la = i == 1, vue = q[i][4].equals("1");
			if (la) { Suivi.fond(g, x + p(8), yy, a - p(16), pas - p(4), p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), pas - p(4), OR); }
			else if (i > 0 && i != 2) filet(g, x + m, yy - p(2), a - 2 * m);
			objet(g, q[i][0], x + p(48), yy + p(40), 48);
			int tl = texte(g, q[i][1], Suivi.GRAS, x + p(86), yy + p(27), CLAIR);
			texte(g, n[t], Suivi.LETTRE, x + p(86) + tl + p(12), yy + p(28), c[t]);
			texte(g, q[i][2], Suivi.FIN, x + p(86), yy + p(53), DOUX);
			if (vue) etiquette(g, "À l'écran", "oeil", x + a - p(22), yy + p(40), ORCLAIR, true); else signe(g, "cache", x + a - p(40), yy + p(40), 24, 0xFF4A6178);
		}
		// celle qu'on regarde
		int hd = p(296);
		panneau(g, xb, y, b, hd, FIN);
		texte(g, "Une plume dans le noir", GRAND, xb + m, y + p(29), TITRE);
		texte(g, "Service, donné par Églantine", Suivi.FIN, xb + m, y + p(59), c[1]);
		lignes(g, "Un oiseau bleu, trop lourd pour s'envoler, s'est perdu. Il sème ses plumes.", Suivi.FIN, xb + m, y + p(92), b - 2 * m, p(25), 3, DOUX);
		filet(g, xb + m, y + p(144), b - 2 * m);
		texte(g, "Suivre les plumes lumineuses", Suivi.BUT, xb + m, y + p(170), CLAIR);
		droite(g, "4 sur 6", Suivi.GRAS, xb + b - m, y + p(170), ORCLAIR);
		barre(g, xb + m, y + p(190), b - 2 * m, p(10), 4 / 6.0, c[1]);
		bouton(g, "Retirer de l'écran", "cache", xb + m, y + hd - p(62), b - 2 * m, p(42), 0, false);
		// missions
		int ym = y + hd + p(16), hm = h - hd - p(16);
		panneau(g, xb, ym, b, hm, FIN);
		partie(g, "Missions de Tancrède", xb + m, ym + p(24), b - 2 * m);
		String[][] mi = { { "Vaincre des monstres", "14 sur 20", ".7" }, { "Pêcher des poissons", "6 sur 6", "1" }, { "Voyager en selle", "300 sur 1 500", ".2" }, { "Extraire des minerais", "96 sur 220", ".44" } };
		for (int i = 0; i < 4; i++) {
			int yy = ym + p(58) + i * p(48) + (i == 3 ? p(2) : 0);
			boolean fini = mi[i][2].equals("1");
			int tl = texte(g, mi[i][0], Suivi.BUT, xb + m, yy, fini ? VERT : CLAIR);
			if (i == 3) texte(g, "cette semaine", Suivi.LETTRE, xb + m + tl + p(12), yy + p(1), ORANGE);
			if (fini) signe(g, "coche", xb + b - m - p(9), yy, 18, VERT); else droite(g, mi[i][1], Suivi.FIN, xb + b - m, yy, DOUX);
			barre(g, xb + m, yy + p(17), b - 2 * m, p(7), Double.parseDouble(mi[i][2]), fini ? VERT : i == 3 ? ORANGE : SIGNE);
		}
	}

	// ------------------------------------------------------------------ exploits
	private static void exploits(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int[] m = { 0xFF7F8B97, 0xFFE7A271, 0xFFD6E0EE, 0xFFFFD56C };
		String[] rang = { "À gagner", "Bronze", "Argent", "Or" };
		String[][] t = { { "trophee_golem_3", "Le Golem Sans-Nom", "Tombé, les gardes sont saufs", "3", "1", "" }, { "trophee_monstre_2", "Plus forte créature", "Vaincue : niveau 24", "2", ".8", "Or au niveau 30" }, { "trophee_duels_2", "Duels gagnés", "17 duels", "2", ".34", "Or à 50" }, { "trophee_services_2", "Services rendus", "23 services", "2", ".77", "Or à 30" } };
		int cw = (w - 3 * p(16)) / 4, hc = p(264);
		for (int i = 0; i < 4; i++) {
			int cx = x + i * (cw + p(16)), mi = cx + cw / 2, r = Integer.parseInt(t[i][3]), c = m[r];
			panneau(g, cx, y, cw, hc, r == 3 ? OR : FIN);
			g.fillGradient(cx, y, cx + cw, y + p(130), 0x30000000 | c & 0xFFFFFF, c & 0xFFFFFF);
			objet(g, t[i][0], mi, y + p(68), 96);
			centre(g, rang[r], Suivi.LETTRE, mi, y + p(130), c);
			centre(g, t[i][1], Suivi.GRAS, mi, y + p(156), CLAIR);
			centre(g, t[i][2], Suivi.FIN, mi, y + p(183), DOUX);
			if (r < 3) { barre(g, cx + p(24), y + p(208), cw - p(48), p(9), Double.parseDouble(t[i][4]), c); centre(g, t[i][5], Suivi.LETTRE, mi, y + p(238), PALE); }
			else signe(g, "coche", mi, y + p(222), 24, OR);
		}
		int yb = y + hc + p(16), hb = h - hc - p(16), bw = (w - 2 * p(16)) / 3, n = p(18);
		String[] noms = { "Combat et travail", "Chemin parcouru", "Tes titres" };
		String[][][] s = { { { "Monstres vaincus", "3 214" }, { "Duels perdus", "9" }, { "Blocs minés", "48 902" }, { "Blocs posés", "21 377" } }, { { "À pied", "212 km" }, { "En selle", "96 km" }, { "En bateau", "14 km" }, { "À la nage", "8 km" }, { "En tout", "330 km" } } };
		for (int i = 0; i < 3; i++) {
			int bx = x + i * (bw + p(16));
			panneau(g, bx, yb, bw, hb, FIN);
			partie(g, noms[i], bx + n, yb + p(26), bw - 2 * n);
			if (i < 2) for (int k = 0; k < s[i].length; k++) { int yy = yb + p(66) + k * p(42); if (k > 0) filet(g, bx + n, yy - p(21), bw - 2 * n); ligne(g, s[i][k][0], s[i][k][1], bx + n, yy, bw - 2 * n, i == 1 && k == 4 ? ORCLAIR : CLAIR); }
			else {
				String[] ti = { "Fléau des Seigneurs", "Elin éveillé", "Aucun titre" };
				for (int k = 0; k < 3; k++) {
					int yy = yb + p(48) + k * p(48);
					if (k == 0) { Suivi.fond(g, bx + p(8), yy, bw - p(16), p(44), p(50), 0xA06B5423); Suivi.rect(g, bx + p(8), yy, p(3), p(44), OR); }
					texte(g, ti[k], k == 0 ? Suivi.GRAS : Suivi.BUT, bx + p(24), yy + p(22), k == 0 ? TITRE : k == 2 ? PALE : CLAIR);
					if (k == 0) { signe(g, "coche", bx + bw - p(32), yy + p(22), 18, OR); }
				}
				lignes(g, "Le titre choisi s'affiche avec ton pseudo. Certaines quêtes en donnent un.", Suivi.FIN, bx + n, yb + hb - p(62), bw - 2 * n, p(25), 2, PALE);
			}
		}
	}

	// ------------------------------------------------------------------ collection
	private static void collection(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean peche) {
		String[][] r = { { "mt_grand_ara", "Montures", "6 sur 24", ".25" }, { "f6_grand_chat_sorcier", "Familiers", "18 sur 46", "0.39" }, { "ic_morpho_bleu", "Insectes", "11 sur 16", ".69" }, { "poisson_lanterne", "Poissons", "9 sur 44", ".21" } };
		int la = peche ? 3 : 1, rw = (w - 3 * p(12)) / 4, rh = p(66);
		for (int i = 0; i < 4; i++) {
			int rx = x + i * (rw + p(12));
			boolean ici = i == la;
			Suivi.rect(g, rx, y, rw, rh, 0x8C0E1927);
			if (ici) g.fillGradient(rx, y, rx + rw, y + rh, 0x606B5423, 0xC06B5423);
			Suivi.encadre(g, rx, y, rw, rh, Suivi.trait(ici ? 2 : 1), ici ? OR : FIN);
			objet(g, r[i][0], rx + p(38), y + rh / 2, 48);
			texte(g, r[i][1], Suivi.GRAS, rx + p(74), y + p(24), ici ? CLAIR : DOUX);
			droite(g, r[i][2], Suivi.FIN, rx + rw - p(16), y + p(24), ici ? ORCLAIR : PALE);
			barre(g, rx + p(74), y + p(43), rw - p(90), p(8), Double.parseDouble(r[i][3]), ici ? OR : SIGNE);
		}
		int yb = y + rh + p(14), hb = h - rh - p(14), a = p(826), xb = x + a + p(16), b = w - a - p(16), m = p(18), k = p(70), pas = (a - 2 * m - k) / 9;
		panneau(g, x, yb, a, hb, FIN);
		String[] f = peche ? "anchois_opale vairon_dore gardon_brume sardine_lune perche_tigree crevette_corail carpe_lavande brochet_mousse tetra_neon clown_corail crabe_braise truitile_amethyste epinoche_givre hippocampe_nacre poisson_lanterne".split(" ")
			: "f6_grand_chataigne f6_grand_pomme_de_pin f6_grand_vachette f6_grand_mouton_nuage f6_grand_cochon_truffier f6_grand_lapin_fougere f6_grand_raton f6_grand_yokibird_orange f6_grand_yokibird_sable f6_grand_poulette f6_grand_caneton f6_grand_lapin_flocon f6_grand_ecureuil f6_grand_chat_grelot f6_grand_girolle f6_grand_courge f6_grand_poney_colline f6_grand_chevrette f6_grand_herisson f6_grand_abeille f6_grand_coccinelle f6_grand_yokibird_vert f6_grand_yokibird_bleu f6_grand_loutre_roseaux f6_grand_chat_chevalier f6_grand_chat_lune f6_grand_renardeau f6_grand_chouette f6_grand_navet f6_grand_chat_grenouille f6_grand_scarabee_azurine f6_grand_faon_etoile f6_grand_yokibird_blanc f6_grand_chat_sorcier f6_grand_rex_os f6_grand_yokibird_noir f6_grand_chauve_souris f6_grand_loutre_or f6_grand_phalene_lunaire".split(" ");
		String ra = peche ? "000000001111222" : "000000000000002222222222222233333444444", ok = peche ? "110110110101001" : "111111000111111000011000010001010100000";
		int choix = peche ? 14 : 33, total = peche ? 44 : 46, vus = Math.min(50, total);
		for (int i = 0; i < vus; i++) {
			int cx = x + m + i % 10 * pas, cy = yb + m + i / 10 * (k + p(12));
			boolean image = i < f.length && connu(f[i]), eu = image && ok.charAt(i) == '1';
			int c = i < f.length ? RARETES[ra.charAt(i) - '0'] : 0xFF1C2C3D;
			cellule(g, cx, cy, k, eu ? Suivi.melange(c, 0xFF0A131E, .35) : 0xFF1C2C3D, i == choix);
			if (image) objet(g, f[i], cx + k / 2, cy + k / 2, 48, !eu); else centre(g, "?", GRAND, cx + k / 2, cy + k / 2, 0xFF2F4760);
			if (eu) Suivi.rect(g, cx + p(4), cy + k - p(6), k - p(8), Suivi.trait(2), c);
		}
		// celui qu'on regarde
		panneau(g, xb, yb, b, hb, FIN);
		int rar = peche ? 2 : 4, c = RARETES[rar], mi = xb + b / 2;
		g.fillGradient(xb, yb, xb + b, yb + p(180), 0x3C000000 | c & 0xFFFFFF, c & 0xFFFFFF);
		objet(g, f[choix], mi, yb + p(82), 96);
		centre(g, peche ? "Poisson-Lanterne" : "Chat Sorcier", GRAND, mi, yb + p(160), CLAIR);
		centre(g, peche ? "Rare" : "Légendaire", Suivi.FIN, mi, yb + p(190), c);
		String[][] d = peche ? new String[][] { { "Attrapés", "7" }, { "Ton record", "2,4 kg" } } : new String[][] { { "Niveau", "12" }, { "Famille", "Chats habillés" } };
		for (int i = 0; i < 2; i++) { filet(g, xb + m, yb + p(214) + i * p(38), b - 2 * m); ligne(g, d[i][0], d[i][1], xb + m, yb + p(233) + i * p(38), b - 2 * m, CLAIR); }
		partie(g, "Où le trouver", xb + m, yb + p(312), b - 2 * m);
		lignes(g, peche ? "En mer, à la canne à pêche." : "Dans le Coffre à Familiers, avec une Clé à Familiers.", Suivi.FIN, xb + m, yb + p(344), b - 2 * m, p(26), 3, DOUX);
		if (!peche) lignes(g, "Il t'accompagne en ce moment", Suivi.FIN, xb + m, yb + hb - p(34), b - 2 * m, p(26), 1, VERT);
	}

	// ------------------------------------------------------------------ ville
	private static void ville(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = (w - p(16)) / 2, xb = x + a + p(16), m = p(20), i2 = a - 2 * m;
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y, x + a, y + p(96), 0x384D86B4, 0x004D86B4);
		objet(g, "vl_couronne", x + m + p(24), y + p(46), 48);
		texte(g, "Valbrume", GROS, x + m + p(68), y + p(34), CLAIR);
		texte(g, "Ta ville, tu es adjoint du maire", Suivi.FIN, x + m + p(68), y + p(68), DOUX);
		String[][] s = { { "Habitants", "6" }, { "Parcelles", "18" }, { "Fondée le", "20 novembre" }, { "Guerres gagnées", "3" }, { "Guerres perdues", "1" } };
		for (int i = 0; i < 5; i++) { int yy = y + p(120) + i * p(36); if (i > 0) filet(g, x + m, yy - p(18), i2); ligne(g, s[i][0], s[i][1], x + m, yy, i2, CLAIR); }
		partie(g, "Les habitants", x + m, y + p(322), i2);
		String[][] q = { { "wide/noor", "Oriane", "Maire", "1" }, { "wide/kai", "Kael", "Adjoint", "1" }, { "slim/sunny", "Lunaria", "Résident", "1" }, { "wide/efe", "Tibor", "Résident", "0" }, { "slim/zuri", "Maelis", "Résident", "0" }, { "wide/ari", "Aubrac", "Résident", "0" } };
		for (int i = 0; i < 6; i++) joueur(g, q[i], x + m + i % 2 * (i2 / 2 + p(6)), y + p(348) + i / 2 * p(70), i2 / 2 - p(6), p(60));

		panneau(g, xb, y, a, h, FIN);
		g.fillGradient(xb, y, xb + a, y + p(96), 0x38E0B85C, 0x00E0B85C);
		objet(g, "marteau_fer", xb + m + p(24), y + p(46), 48);
		texte(g, "Velika", GROS, xb + m + p(68), y + p(34), CLAIR);
		texte(g, "La capitale que tout le monde construit", Suivi.FIN, xb + m + p(68), y + p(68), DOUX);
		texte(g, "Ton rang", Suivi.FIN, xb + m, y + p(120), DOUX);
		droite(g, "Charpentier", Suivi.GRAS, xb + a - m, y + p(120), TITRE);
		barre(g, xb + m, y + p(140), i2, p(10), .44, OR);
		texte(g, "Suivant : Compagnon du chantier", Suivi.LETTRE, xb + m, y + p(168), PALE);
		droite(g, "520 points sur 800", Suivi.LETTRE, xb + a - m, y + p(168), PALE);
		filet(g, xb + m, y + p(190), i2);
		ligne(g, "Tes dons", "4 200 pièces", xb + m, y + p(210), i2, CLAIR);
		filet(g, xb + m, y + p(230), i2);
		ligne(g, "La caisse", "131 400 pièces", xb + m, y + p(250), i2, CLAIR);
		partie(g, "Les étapes", xb + m, y + p(292), i2);
		String[] n = { "Les premiers toits", "La place restaurée", "La taverne et la forge", "Le quartier des habitants", "Les murailles" }, et = { "Construit", "En chantier", "131 400 sur 250 000", "500 000", "1 000 000" };
		for (int i = 0; i < 5; i++) {
			int yy = y + p(326) + i * p(40), c = i == 0 ? VERT : i == 1 ? ORANGE : i == 2 ? ORCLAIR : GRIS, r = p(24);
			Suivi.rect(g, xb + m, yy - r / 2, r, r, 0xFF0A131E); Suivi.encadre(g, xb + m, yy - r / 2, r, r, Suivi.trait(1), c);
			if (i == 0) signe(g, "coche", xb + m + r / 2, yy, 18, c); else centre(g, String.valueOf(i + 1), Suivi.LETTRE, xb + m + r / 2, yy, c);
			texte(g, n[i], Suivi.BUT, xb + m + p(38), yy, i < 3 ? CLAIR : GRIS);
			droite(g, et[i], Suivi.FIN, xb + a - m, yy, c);
		}
		centre(g, "Pour aider : /capitale", Suivi.BUT, xb + a / 2, y + h - p(26), SIGNE);
	}

	private static void joueur(GuiGraphicsExtractor g, String[] q, int x, int y, int w, int h) {
		boolean la = q[3].equals("1");
		Suivi.rect(g, x, y, w, h, 0xB00A131E); Suivi.encadre(g, x, y, w, h, Suivi.trait(1), la ? 0xFF2F5F86 : 0xFF1C2C3D);
		int t = p(40);
		tete(g, q[0], x + p(12), y + (h - Math.round(t / 8F) * 8) / 2, t, la ? VERT : 0xFF2B3947);
		coupe(g, q[1], Suivi.GRAS, x + p(66), y + h / 2 - p(11), w - p(76), la ? CLAIR : DOUX);
		texte(g, q[2], Suivi.LETTRE, x + p(66), y + h / 2 + p(13), la && q[2].equals("En ligne") ? VERT : PALE);
	}

	// ------------------------------------------------------------------ garde-robe
	private static void garde(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(420), b = w - a - p(16), xb = x + a + p(16), m = p(18), k = p(64);
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y + h / 3, x + a, y + h, VOIES[1] & 0xFFFFFF, 0x30000000 | VOIES[1] & 0xFFFFFF);
		Croquis.personnage(g, Croquis.moi, x + p(100), y + p(14), a - p(120), h - p(40), 205, 24);
		String[][] pl = { { "cos_ic_couronne_houx", "Tête" }, { "cos_ic_ailes_givre", "Dos" }, { null, "Taille" }, { null, "Tenue" } };
		for (int i = 0; i < 4; i++) {
			int yy = y + m + i * p(98);
			cellule(g, x + m, yy, k, pl[i][0] == null ? 0xFF22384E : OR, false);
			if (pl[i][0] != null) objet(g, pl[i][0], x + m + k / 2, yy + k / 2, 48);
			centre(g, pl[i][1], Suivi.LETTRE, x + m + k / 2, yy + k + p(14), DOUX);
		}
		panneau(g, xb, y, b, h, FIN);
		String[] f = { "Tout", "Tête", "Dos", "Taille", "Tenues" };
		int fx = xb + m;
		for (int i = 0; i < 5; i++) {
			int fw = large(f[i], Suivi.BUT) + p(34), fh = p(36);
			if (i == 0) g.fillGradient(fx, y + p(14), fx + fw, y + p(14) + fh, 0xFF6B5423, 0xFF33280D);
			Suivi.encadre(g, fx, y + p(14), fw, fh, Suivi.trait(i == 0 ? 2 : 1), i == 0 ? OR : LISERE);
			centre(g, f[i], Suivi.BUT, fx + fw / 2, y + p(14) + fh / 2, i == 0 ? 0xFFFFF3D0 : DOUX);
			fx += fw + p(8);
		}
		droite(g, "11 sur 40", Suivi.FIN, xb + b - m, y + p(32), DOUX);
		String[] c = "couronne_houx ailes_givre bonnet_lutin bois_renne hotte_cadeaux boule_neige chapeau_paille bouee_donut masque_plongee tenue_noble tenue_lavelune ailes_sapin ailes_polaire ailes_etoile_nord planche_couchant carapace_tortue bernard_ermite baleine meduse couronne_corail bouee_canard queue_renard chapeau_elfe echarpe_braise tenue_brisegivre tenue_fete".split(" ");
		int kk = p(74), pas = (b - 2 * m - kk) / 8;
		for (int i = 0; i < c.length; i++) {
			int cx = xb + m + i % 9 * pas, cy = y + p(66) + i / 9 * (kk + p(12));
			boolean eu = i < 11, porte = i < 2;
			cellule(g, cx, cy, kk, porte ? OR : eu ? 0xFF3F627F : 0xFF1C2C3D, i == 3);
			objet(g, "cos_ic_" + c[i], cx + kk / 2, cy + kk / 2, 48, !eu);
			if (porte) { int r = p(22); Suivi.rect(g, cx + kk - r, cy, r, r, 0xFF33280D); signe(g, "coche", cx + kk - r / 2, cy + r / 2, 18, OR); }
		}
		int yb = y + h - p(146), hb = p(128);
		Suivi.rect(g, xb + m, yb, b - 2 * m, hb, 0xB0060B12); Suivi.encadre(g, xb + m, yb, b - 2 * m, hb, Suivi.trait(1), LISERE);
		objet(g, "cos_ic_bois_renne", xb + m + p(66), yb + hb / 2, 96);
		texte(g, "Bois de Renne", GRAND, xb + m + p(134), yb + p(42), 0xFFE0A070);
		texte(g, "Tête, collection de Noël", Suivi.FIN, xb + m + p(134), yb + p(78), DOUX);
		bouton(g, "Porter", "coche", xb + b - m - p(210), yb + (hb - p(50)) / 2, p(190), p(50), 1, false);
	}

	// ------------------------------------------------------------------ autres joueurs
	private static void joueurs(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int bh = p(48);
		Suivi.rect(g, x, y, w, bh, 0xD0050A11); Suivi.encadre(g, x, y, w, bh, Suivi.trait(1), BORD);
		signe(g, "loupe", x + p(28), y + bh / 2, 24, SIGNE);
		texte(g, "Écris un pseudo", Suivi.BUT, x + p(54), y + bh / 2, PALE);
		droite(g, "8 en ligne, 146 en tout", Suivi.FIN, x + w - p(20), y + bh / 2, DOUX);
		String[] n = "Lunaria Oriane Tibor Maelis Aubrac Isild Corvin Selene Bastien Nerys Hadrien Mirabelle Oswin Fleur Galaad Liselotte Roderic Ysee Thalia Perrin Eloi Capucine Davin Melisande".split(" "), s = "slim/sunny wide/noor wide/efe slim/zuri wide/zuri slim/ari wide/kai slim/alex wide/steve".split(" "), v = { "hier", "le 27 décembre", "le 26 décembre", "le 24 décembre" };
		int cw = (w - 3 * p(14)) / 4, ch = p(74);
		for (int i = 0; i < 24; i++) joueur(g, new String[] { s[i % 9], n[i], i < 8 ? "En ligne" : "Vu " + v[(i - 8) / 4], i < 8 ? "1" : "0" }, x + i % 4 * (cw + p(14)), y + bh + p(16) + i / 4 * (ch + p(11)), cw, ch);
	}
}
