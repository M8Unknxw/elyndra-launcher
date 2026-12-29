package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Croquis des compagnons (touche G). Croquis.etat : 0 montures, 1 familiers, 2 un familier dehors, 3 un familier pas encore trouvé, 4 la monture dehors. */
final class CroquisCompagnons extends Croquis.Ecran {
	private static final int L = 1160, H = 756, NORMALE = 0xFFE6E1D6;
	/** nom de l'image, rareté (n : normale), 1 : à moi. « ? » : une image qu'on ne montre pas ici. */
	private static final String[] MONTURES = ("mt_coursier:0:1 profil_mt_cheval:0:1 s_balai_apprenti:0:1 profil_mt_ane:0:0 profil_mt_mulet:0:0 profil_mt_lama:0:0 profil_mt_cochon:0:0 mt_crabe_geant:0:0 ?:0:0 ?:0:0 mt_grand_ara:n:1 profil_mt_lama_marchand:1:0 profil_mt_chameau:1:0 profil_mt_arpenteur:1:0 profil_mt_nautile:1:0 ?:1:0 "
		+ "balai_voyageur:2:0 balai_sorcier:2:0 mt_destrier:2:0 mt_tete_panda:2:0 s_cheval_squelette:2:0 s_cheval_zombie:2:0 s_chameau_momifie:2:0 ?:2:0 balai_braise:3:0 balai_givre:3:1 balai_sylvestre:3:0 profil_mt_ghast_joyeux:3:0 ?:3:0 s_mystere:4:0 s_mystere:4:0 s_mystere:4:0 s_mystere:4:0 mt_renne:5:1").split(" ");
	private static final String[] FAMILIERS = ("slime_plante:0:0 slime_glace:0:0 chataigne:0:1 pomme_de_pin:0:1 vachette:0:1 mouton_nuage:0:1 cochon_truffier:0:1 lapin_fougere:0:1 raton:0:0 poulette:0:1 caneton:0:1 lapin_flocon:0:1 ecureuil:0:1 chat_grelot:0:1 ?:0:0 ?:0:0 "
		+ "slime_feu:2:0 slime_boue:2:0 girolle:2:1 courge:2:0 poney_colline:2:0 chevrette:2:0 herisson:2:0 abeille:2:1 coccinelle:2:1 loutre_roseaux:2:0 chat_chevalier:2:0 chat_lune:2:1 renardeau:2:0 chouette:2:0 ?:2:0 ?:2:0 "
		+ "slime_amethyste:3:0 slime_rose:3:0 navet:3:0 chat_grenouille:3:1 scarabee_azurine:3:0 faon_etoile:3:1 ?:3:0 slime_dore:4:0 chat_sorcier:4:1 rex_os:4:0 chauve_souris:4:0 loutre_or:4:0 phalene_lunaire:4:0 ?:4:0").split(" ");

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(34), m = p(20);
		boolean mont = e == 0 || e == 4;
		fenetre(g, x, y, w, h, OR);
		signe(g, "collection", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, "Compagnons", GRAND, x + p(62), y + p(32), TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, DOUX);
		// les deux onglets
		int a = p(658), oy = y + p(60), oh = p(48), ow = a / 2, by = oy + oh + p(16), bh = h - (by - y) - m;
		String[] on = { "Montures", "Familiers" }, co = { compte(MONTURES), compte(FAMILIERS) };
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 2; i++) {
			boolean la = mont == (i == 0);
			int ox = x + m + i * ow, tl = large(on[i], la ? Suivi.GRAS : Suivi.BUT), cl = large(co[i], Suivi.FIN), d = ox + (ow - tl - cl - p(12)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			texte(g, on[i], la ? Suivi.GRAS : Suivi.BUT, d, oy + oh / 2, la ? CLAIR : DOUX);
			texte(g, co[i], Suivi.FIN, d + tl + p(12), oy + oh / 2, la ? ORCLAIR : PALE);
		}
		// le filtre : à moi, et les raretés
		int k = p(28), fx = x + w - m, fy = oy + (oh - k) / 2;
		for (int i = 5; i >= 0; i--) {
			if (!mont && (i == 1 || i == 5)) continue;                             // les familiers n'ont pas ces raretés
			fx -= k;
			Suivi.rect(g, fx, fy, k, k, 0xFF0A131E); cadre(g, fx, fy, k, k, Suivi.trait(1), LISERE);
			int c = p(12); Suivi.rect(g, fx + (k - c) / 2, fy + (k - c) / 2, c, c, RARETES[i]);
			fx -= p(6);
		}
		fx -= p(12);
		int tl = large("Les miens", Suivi.FIN);
		texte(g, "Les miens", Suivi.FIN, fx - tl, oy + oh / 2, DOUX);
		cadre(g, fx - tl - p(32), oy + oh / 2 - p(11), p(22), p(22), Suivi.trait(1), BORD);

		grille(g, mont ? MONTURES : FAMILIERS, x + m, by, a, bh, mont, e);
		fiche(g, x + m + a + p(16), by, w - 2 * m - a - p(16), bh, e);
	}

	private static String compte(String[] l) { int n = 0; for (String s : l) if (s.endsWith(":1")) n++; return n + " sur " + l.length; }

	private static void grille(GuiGraphicsExtractor g, String[] l, int x, int y, int w, int h, boolean mont, int e) {
		panneau(g, x, y, w, h, FIN);
		int m = p(18), k = p(69), pas = (w - 2 * m - k) / 7, dehors = mont ? 33 : e == 2 ? 40 : -1, choix = e == 0 ? 10 : e == 4 ? 33 : e == 3 ? 41 : 40;
		for (int i = 0; i < l.length; i++) {
			String[] s = l[i].split(":");
			int cx = x + m + i % 8 * pas, cy = y + m + i / 8 * (k + p(8)), c = s[1].equals("n") ? NORMALE : RARETES[s[1].charAt(0) - '0'];
			String q = s[0].equals("?") ? "" : mont ? s[0] : "f6_grand_" + s[0];
			boolean eu = s[2].equals("1");
			cellule(g, cx, cy, k, eu ? Suivi.melange(c, 0xFF0A131E, .3) : Suivi.melange(c, 0xFF0A131E, .78), i == choix);
			if (q.isEmpty() || q.equals("s_mystere")) centre(g, "?", GRAND, cx + k / 2, cy + k / 2, Suivi.melange(c, 0xFF0A131E, .6));
			else objet(g, q, cx + k / 2, cy + k / 2 - p(1), 48, !eu);
			Suivi.rect(g, cx + p(4), cy + k - p(6), k - p(8), Suivi.trait(3), eu ? c : Suivi.melange(c, 0xFF0A131E, .65));
			if (i == dehors) { cadre(g, cx, cy, k, k, Suivi.trait(2), VERT); int r = p(22); Suivi.rect(g, cx + k - r, cy, r, r, 0xFF103322); signe(g, "coche", cx + k - r / 2, cy + r / 2, 18, VERT); }
		}
		// ce qui est dehors, toujours visible
		int by = y + h - p(86), bw = (w - 2 * m - p(12)) / 2;
		filet(g, x + m, by - p(8), w - 2 * m);
		boolean fam = e == 2;
		dehors(g, x + m, by, bw, "mt_renne", "Renne blanc", "Monture dehors", true, e != 4);
		dehors(g, x + m + bw + p(12), by, bw, fam ? "f6_grand_chat_sorcier" : null, fam ? "Chat Sorcier" : "Aucun familier", fam ? "Familier dehors" : "Il se repose", fam, false);
	}
	private static void dehors(GuiGraphicsExtractor g, int x, int y, int w, String quoi, String nom, String sous, boolean la, boolean ranger) {
		int h = p(68);
		Suivi.rect(g, x, y, w, h, 0xB0060B12); cadre(g, x, y, w, h, Suivi.trait(1), la ? 0xFF3F8F5C : FIN);
		if (quoi != null) objet(g, quoi, x + p(38), y + h / 2, 48); else signe(g, "collection", x + p(38), y + h / 2, 34, 0xFF2F4760);
		texte(g, nom, Suivi.GRAS, x + p(76), y + p(23), la ? CLAIR : GRIS);
		texte(g, sous, Suivi.LETTRE, x + p(76), y + p(47), la ? VERT : PALE);
		if (ranger) bouton(g, "Ranger", null, x + w - p(94), y + (h - p(34)) / 2, p(82), p(34), 0, false);
	}

	private static void fiche(GuiGraphicsExtractor g, int x, int y, int w, int h, int e) {
		int m = p(20), i2 = w - 2 * m, mi = x + w / 2, c = e == 0 ? NORMALE : e == 4 ? RARETES[5] : RARETES[4];
		boolean dehors = e == 2 || e == 4, non = e == 3;
		panneau(g, x, y, w, h, dehors ? 0xFF3F8F5C : FIN);
		g.fillGradient(x, y, x + w, y + p(250), 0x40000000 | c & 0xFFFFFF, c & 0xFFFFFF);
		compagnon(g, e == 0 ? "grand_ara" : e == 4 ? "renne" : e == 3 ? "rex" : "chat_sorcier", mi, y + p(127));
		if (dehors) etiquette(g, "Dehors", "coche", x + w - p(14), y + p(28), VERT, true);
		centre(g, new String[] { "Grand Ara d'Azurine", "Chat Sorcier", "Chat Sorcier", "Petit Rex d'Os", "Renne blanc au nez rouge" }[e], GRAND, mi, y + p(264), non ? DOUX : CLAIR);
		centre(g, new String[] { "Normale", "Légendaire", "Légendaire", "Légendaire", "Mythique" }[e], Suivi.FIN, mi, y + p(292), c);
		int yy = y + p(326), bh = p(50), by = y + h - bh - p(16);
		if (non) {
			partie(g, "Ses bonus", x + m, yy + p(6), i2);
			bonus(g, "Force I", null, false, x + m, yy + p(38), i2);
			bonus(g, "Résistance I", null, false, x + m, yy + p(66), i2);
			partie(g, "Où le trouver", x + m, yy + p(108), i2);
			lignes(g, "Au Coffre à Familiers, avec une Clé à Familiers. Séraphine t'en offre une par jour.", Suivi.FIN, x + m, yy + p(140), i2, p(26), 2, DOUX);
			bouton(g, "Pas encore à toi", "cadenas", x + m, by, i2, bh, 2, false);
			return;
		}
		if (e == 1 || e == 2) {
			texte(g, "Niveau 12", Suivi.GRAS, x + m, yy, CLAIR);
			droite(g, "214 sur 390", Suivi.FIN, x + w - m, yy, DOUX);
			barre(g, x + m, yy + p(17), i2, p(10), .55, c);
			bonus(g, "+ 15 % de puissance magique", null, true, x + m, yy + p(48), i2);
			bonus(g, "+ 3 % d'expérience", null, true, x + m, yy + p(75), i2);
			bonus(g, "+ 3 % de puissance magique", "au niveau 15", false, x + m, yy + p(102), i2);
			filet(g, x + m, yy + p(121), i2);
			texte(g, "Repas du jour, 1 sur 3", Suivi.FIN, x + m, yy + p(140), CLAIR);
			texte(g, "Son préféré : le saumon", Suivi.FIN, x + m, yy + p(162), DOUX);
			bouton(g, "Nourrir", null, x + w - m - p(104), yy + p(133), p(104), p(36), 0, false);
			filet(g, x + m, yy + p(180), i2);
			texte(g, "Où le trouver", Suivi.FIN, x + m, yy + p(198), DOUX);
			droite(g, "Coffre à Familiers", Suivi.BUT, x + w - m, yy + p(198), CLAIR);
		} else {
			boolean r = e == 4;
			texte(g, r ? "Lien, niveau 2" : "Lien, niveau 3", Suivi.GRAS, x + m, yy, CLAIR);
			droite(g, r ? "encore 46 h ensemble" : "encore 84 h ensemble", Suivi.FIN, x + w - m, yy, DOUX);
			barre(g, x + m, yy + p(17), i2, p(10), r ? .15 : .22, c);
			String[][] s = r ? new String[][] { { "En vol", "15,6 blocs par seconde" }, { "En accélérant", "25 blocs par seconde" }, { "Bonus du lien", "+ 2 % de vitesse, + 5 % d'énergie" }, { "Touche F", "Galop des neiges" }, { "Où le trouver", "Chez le Lutin, à Noël 2026" } }
				: new String[][] { { "Au pas", "6,4 blocs par seconde" }, { "En courant", "8,6 blocs par seconde" }, { "Bonus du lien", "+ 4 % de vitesse, + 4 % de saut" }, { "Où le trouver", "Coffre à Montures" } };
			int pas = p(r ? 34 : 38);
			for (int i = 0; i < s.length; i++) {
				int z = yy + p(54) + i * pas;
				if (i > 0) filet(g, x + m, z - pas / 2, i2);
				texte(g, s[i][0], Suivi.FIN, x + m, z, DOUX);
				droite(g, s[i][1], Suivi.BUT, x + w - m, z, i == 2 ? VERT : CLAIR);
			}
		}
		bouton(g, dehors ? "Ranger" : "Faire apparaître", null, x + m, by, i2, bh, dehors ? 0 : 1, false);
	}
	private static void bonus(GuiGraphicsExtractor g, String s, String quand, boolean oui, int x, int y, int w) {
		signe(g, oui ? "coche" : "cadenas", x + p(10), y, 18, oui ? VERT : GRIS);
		texte(g, s, oui ? Suivi.GRAS : Suivi.BUT, x + p(30), y, oui ? CLAIR : GRIS);
		if (quand != null) droite(g, quand, Suivi.FIN, x + w, y, GRIS);
	}
}
