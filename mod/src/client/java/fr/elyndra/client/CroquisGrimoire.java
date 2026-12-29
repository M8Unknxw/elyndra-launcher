package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Croquis du grimoire. Croquis.etat : 0 les sorts, 1 équiper, 2 pas encore appris, 3 une autre Voie, 4 les trois places sont prises. */
final class CroquisGrimoire extends Croquis.Ecran {
	private static final int L = 1160, H = 744;
	private static final List<String> SORTS = List.of("boule_de_feu mur_de_flammes pluie_etincelles dash_enflamme meteore souffle_dragon phenix lueur_apaisante rayon_purificateur soin_de_zone bouclier_lumiere esprit_gardien resurrection sanctuaire foyer rappel duel".split(" ")),
		SIGNES = List.of("goutte", "sablier", "fleche", "soin", "eclair");
	private static final String[] ROMAIN = { "I", "II", "III" };
	private record Sort(String id, String nom, int niveau, int palier) {}
	private static final Sort[] FEU = { new Sort("boule_de_feu", "Boule de feu", 1, 2), new Sort("mur_de_flammes", "Mur de flammes", 5, 1), new Sort("pluie_etincelles", "Pluie d'étincelles", 10, 1), new Sort("dash_enflamme", "Dash enflammé", 15, 0), new Sort("meteore", "Météore", 20, 0), new Sort("souffle_dragon", "Souffle du dragon", 25, 0), new Sort("phenix", "Phénix", 30, 0) },
		LUMIERE = { new Sort("lueur_apaisante", "Lueur apaisante", 1, 2), new Sort("rayon_purificateur", "Rayon purificateur", 5, 1), new Sort("soin_de_zone", "Soin de zone", 10, 1), new Sort("bouclier_lumiere", "Bouclier de lumière", 15, 1), new Sort("esprit_gardien", "Esprit gardien", 20, 0), new Sort("resurrection", "Résurrection", 25, 0), new Sort("sanctuaire", "Sanctuaire sacré", 30, 0) };
	/** gains : ce que change le palier suivant (nom, avant, après). */
	private record Fiche(int i, String texte, String degats, String soin, String mana, String recharge, String[][] plus, String[][] gains, int niveau, int eclats) {}
	private static final Fiche MUR = new Fiche(1, "Dresse un mur de flammes qui brûle les ennemis.", "1,2", null, "28", "6 s", new String[][] { { "Largeur", "5 blocs" }, { "Durée", "4 s" }, { "Dans les flammes", "touche plusieurs fois" } }, new String[][] { { "Dégâts", "1,2", "2" }, { "Recharge", "6 s", "4,2 s" } }, 14, 8),
		METEORE = new Fiche(4, "Appelle un météore qui s'écrase sur la cible.", "3,6", null, "49", "15 s", new String[][] { { "Zone touchée", "3 blocs autour" }, { "Portée", "24 blocs" }, { "Reste appuyé", "plus fort, plus large" } }, new String[][] { { "Dégâts", "3,6", "4,8" }, { "Recharge", "15 s", "11 s" } }, 24, 3),
		SOUFFLE = new Fiche(5, "Libère un souffle de flammes dévastateur.", "0,9", null, "49", "15 s", new String[][] { { "Portée", "6 blocs" }, { "Durée", "2 s" }, { "Dans le souffle", "touche plusieurs fois" } }, null, 0, 0),
		RAYON = new Fiche(1, "Un rayon de lumière qui blesse tes ennemis et soigne tes alliés.", "6,8", "3,8", "25", "3 s", new String[][] { { "Portée", "22 blocs" }, { "Reste appuyé", "plus fort, plus large" } }, new String[][] { { "Dégâts", "6,8", "11,2" }, { "Soin", "3,8", "6,3" } }, 14, 8),
		DASH = new Fiche(3, "Fonce en avant en laissant une traînée de feu.", "1,2", null, "21", "6 s", new String[][] { { "Brûlure", "1 s" }, { "Départ", "tout de suite" } }, new String[][] { { "Dégâts", "1,2", "1,6" }, { "Recharge", "6 s", "4,3 s" } }, 19, 3);

	static void sort(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, boolean gris) {
		int t = p(taille), i = SORTS.indexOf(nom);
		if (i < 0) throw new IllegalArgumentException(nom);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/sorts_" + taille + "_" + Polices.echelle() + ".png"), cx - t / 2, cy - t / 2, (float) (i * t), gris ? (float) t : 0F, t, t, t, t, SORTS.size() * t, 2 * t, 0xFFFFFFFF);
	}
	private static void marque(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int t = p(taille), i = SIGNES.indexOf(nom);
		if (i < 0) { signe(g, nom, cx, cy, taille, c); return; }
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/signesd_" + taille + "_" + Polices.echelle() + ".png"), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, SIGNES.size() * (t + 2), t, c);
	}
	/** Trois traits : les paliers gagnés. Rend la largeur. */
	private static int paliers(GuiGraphicsExtractor g, int palier, int x, int milieu) {
		for (int i = 0; i < 3; i++) Suivi.rect(g, x + i * p(20), milieu - p(3), p(16), p(6), i <= palier ? OR : 0xFF2B3947);
		return p(56);
	}

	@Override void dessin(GuiGraphicsExtractor g, int le, int he) {
		int e = Croquis.etat, w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(40), m = p(20);
		boolean soin = e == 3;
		int voie = soin ? 3 : 1, v = VOIES[voie], niveau = soin ? 34 : 22, eclats = soin ? 5 : 11;
		Sort[] s = soin ? LUMIERE : FEU;
		int[] places = soin ? new int[] { 0, 1, 3 } : e == 1 ? new int[] { 0, 1, -1 } : new int[] { 0, 1, 4 };
		Fiche f = switch (e) { case 1 -> METEORE; case 2 -> SOUFFLE; case 3 -> RAYON; case 4 -> DASH; default -> MUR; };
		fenetre(g, x, y, w, h, v);
		embleme(g, voie, x + m, y + p(12), p(60));
		texte(g, soin ? "Grimoire de la Lumière" : "Grimoire du Feu", GRAND, x + p(96), y + p(29), TITRE);
		texte(g, (soin ? "Guérisseur" : "Pyromancien") + ", niveau " + niveau, Suivi.BUT, x + p(96), y + p(59), v);
		signe(g, "croix", x + w - p(30), y + p(30), 18, DOUX);
		String ec = eclats + " éclats arcaniques";
		int a = x + w - p(62), n = large(ec, Suivi.FIN);
		texte(g, ec, Suivi.FIN, a - n, y + p(30), CLAIR);
		objet(g, "eclat_arcanique", a - n - p(20), y + p(30), 28);

		int cy = y + p(86), ch = h - p(106), cx = x + m, gw = p(520), fx = cx + gw + p(16), fw = w - 2 * m - gw - p(16);
		equipes(g, s, places, cx, cy, gw, p(134));
		liste(g, s, places, f.i, niveau, cx, cy + p(148), gw, ch - p(148));
		fiche(g, s[f.i], f, places, niveau, eclats, e, v, fx, cy, fw, ch);
	}

	/** Les sorts qu'on a en main, dans l'ordre de la touche. */
	private static void equipes(GuiGraphicsExtractor g, Sort[] s, int[] places, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		texte(g, "Tes sorts équipés", Suivi.GRAS, x + p(18), y + p(22), TITRE);
		droite(g, "F : sort suivant", Suivi.FIN, x + w - p(18), y + p(22), DOUX);
		int k = p(64), yy = y + p(40);
		for (int i = 0; i < 5; i++) {
			int xx = x + p(18) + i * p(84) + (i > 2 ? p(84) : 0);
			boolean plein = i > 2 || places[i] >= 0;
			cellule(g, xx, yy, k, i > 2 ? 0xFF3F627F : plein ? OR : BORD, false);
			if (i < 3 && plein) cadre(g, xx, yy, k, k, Suivi.trait(2), OR);
			if (plein) sort(g, i == 3 ? "foyer" : i == 4 ? "rappel" : s[places[i]].id, xx + k / 2, yy + k / 2, 48, false); else signe(g, "plus", xx + k / 2, yy + k / 2, 24, SIGNE);
			if (i > 2) centre(g, i == 3 ? "Foyer" : "Rappel", Suivi.LETTRE, xx + k / 2, yy + k + p(15), DOUX);
			else numero(g, i + 1, xx + k - p(12), yy + k - p(12), plein);
		}
		Suivi.rect(g, x + p(18) + 3 * p(84) + p(32), yy + p(4), Suivi.trait(1), k - p(8), LISERE);
	}
	private static void numero(GuiGraphicsExtractor g, int n, int cx, int cy, boolean plein) {
		int c = p(24);
		Suivi.rect(g, cx - c / 2, cy - c / 2, c, c, plein ? 0xFF4A3813 : 0xFF0B1A28);
		cadre(g, cx - c / 2, cy - c / 2, c, c, Suivi.trait(1), plein ? OR : BORD);
		centre(g, String.valueOf(n), Suivi.LETTRE, cx, cy, plein ? 0xFFFFF3D0 : SIGNE);
	}
	private static int place(int[] places, int i) { for (int k = 0; k < 3; k++) if (places[k] == i) return k + 1; return 0; }

	private static void liste(GuiGraphicsExtractor g, Sort[] s, int[] places, int choix, int niveau, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		int pas = (h - p(12)) / s.length;
		for (int i = 0; i < s.length; i++) {
			int yy = y + p(6) + i * pas, mi = yy + pas / 2, pl = place(places, i);
			boolean appris = niveau >= s[i].niveau, la = i == choix;
			if (la) { Suivi.fond(g, x + p(6), yy, w - p(12), pas - p(2), p(60), 0xA06B5423); Suivi.rect(g, x + p(6), yy, p(3), pas - p(2), OR); }
			else if (i > 0 && i - 1 != choix) filet(g, x + p(18), yy - p(1), w - p(36));
			sort(g, s[i].id, x + p(48), mi, 48, !appris);
			texte(g, s[i].nom, Suivi.GRAS, x + p(88), mi - p(13), appris ? CLAIR : 0xFF9AA7B4);
			if (appris) { int l = paliers(g, s[i].palier, x + p(88), mi + p(14)); texte(g, "Palier " + ROMAIN[s[i].palier], Suivi.LETTRE, x + p(88) + l + p(10), mi + p(13), PALE); }
			else texte(g, "Pas encore appris", Suivi.LETTRE, x + p(88), mi + p(13), 0xFF9AA7B4);
			if (pl > 0) numero(g, pl, x + w - p(34), mi, true); else if (!appris) signe(g, "cadenas", x + w - p(34), mi, 18, GRIS);
			droite(g, "niveau " + s[i].niveau, Suivi.FIN, x + w - p(62), mi, appris ? DOUX : REFUS);
		}
	}

	private static void tuile(GuiGraphicsExtractor g, String signe, String nom, String valeur, boolean coeurs, int c, int x, int y, int w, int h) {
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), FIN);
		int l = large(nom, Suivi.FIN) + p(26), a = x + (w - l) / 2;
		marque(g, signe, a + p(9), y + p(22), 18, c);
		texte(g, nom, Suivi.FIN, a + p(26), y + p(22), DOUX);
		int n = large(valeur, GROS) + (coeurs ? p(30) : 0);
		a = x + (w - n) / 2;
		texte(g, valeur, GROS, a, y + p(55), CLAIR);
		if (coeurs) signe(g, "coeur", a + n - p(12), y + p(56), 24, 0xFFFF6B6B);
	}

	private static void fiche(GuiGraphicsExtractor g, Sort s, Fiche f, int[] places, int niveau, int eclats, int e, int v, int x, int y, int w, int h) {
		boolean appris = niveau >= s.niveau, pris = places[0] >= 0 && places[1] >= 0 && places[2] >= 0;
		int m = p(20), iw = w - 2 * m, ix = x + m, pl = place(places, f.i), k = p(112);
		panneau(g, x, y, w, h, FIN);
		int teinte = (appris ? v : GRIS) & 0xFFFFFF;
		g.fillGradient(x, y, x + w, y + p(170), 0x34000000 | teinte, teinte);
		cellule(g, ix, y + m, k, appris ? 0xFF3F627F : 0xFF2B3947, false);
		sort(g, s.id, ix + k / 2, y + m + k / 2, 96, !appris);
		int tx = ix + k + p(18), tw = iw - k - p(18);
		texte(g, s.nom, GRAND, tx, y + p(36), appris ? TITRE : DOUX);
		if (appris) {
			texte(g, "Palier " + ROMAIN[s.palier], Suivi.FIN, tx, y + p(66), CLAIR);
			paliers(g, s.palier, tx + large("Palier III", Suivi.FIN) + p(10), y + p(67));
			if (pl > 0) etiquette(g, "Équipé", "coche", x + w - m, y + p(66), VERT, true);
		} else texte(g, "Niveau " + s.niveau, Suivi.FIN, tx, y + p(66), REFUS);
		lignes(g, f.texte, Suivi.FIN, tx, y + p(97), tw, p(25), 2, DOUX);

		// ses chiffres
		int nb = f.soin == null ? 3 : 4, ty = y + p(150), th = p(80), ew = (iw - (nb - 1) * p(10)) / nb, i = 0;
		tuile(g, "eclair", "Dégâts", f.degats, true, 0xFFFFB27A, ix + i++ * (ew + p(10)), ty, ew, th);
		if (f.soin != null) tuile(g, "soin", "Soin", f.soin, true, VERT, ix + i++ * (ew + p(10)), ty, ew, th);
		tuile(g, "goutte", "Mana", f.mana, false, 0xFF7FC0FF, ix + i++ * (ew + p(10)), ty, ew, th);
		tuile(g, "sablier", "Recharge", f.recharge, false, SIGNE, ix + i * (ew + p(10)), ty, ew, th);
		int yy = ty + th + p(24);
		for (String[] q : f.plus) { texte(g, q[0], Suivi.FIN, ix, yy, DOUX); droite(g, q[1], Suivi.GRAS, ix + iw, yy, CLAIR); yy += p(30); }

		// le bouton
		int bh = p(56), by = y + h - p(46) - bh;
		String mot = !appris ? "Pas encore appris" : pl > 0 ? "Retirer" : pris ? "Tes trois places sont prises" : "Équiper", sous = !appris ? "Il s'apprend tout seul, sans rien payer" : pl > 0 ? "Il reste appris, tu pourras le remettre" : pris ? "Retire d'abord un sort" : "Il prendra la place 3";
		bouton(g, mot, appris && !(pris && pl == 0) && pl == 0 ? "coche" : !appris ? "cadenas" : null, ix, by, iw, bh, !appris || pris && pl == 0 ? 2 : 1, false);
		centre(g, sous, Suivi.LETTRE, x + w / 2, by + bh + p(20), PALE);

		// la suite
		int ph = p(178), py = by - p(18) - ph;
		Suivi.rect(g, ix, py, iw, ph, 0x90060B12);
		cadre(g, ix, py, iw, ph, Suivi.trait(1), LISERE);
		int px = ix + p(18), pw = iw - p(36);
		if (!appris) {
			int reste = s.niveau - niveau;
			centre(g, "Tu l'apprendras au niveau " + s.niveau, Suivi.GRAS, x + w / 2, py + p(56), CLAIR);
			barre(g, px + p(30), py + p(84), pw - p(60), p(12), niveau / (double) s.niveau, v);
			centre(g, "Tu es niveau " + niveau + ", encore " + reste + " niveaux", Suivi.FIN, x + w / 2, py + p(122), DOUX);
			return;
		}
		partie(g, "Palier suivant : " + ROMAIN[s.palier + 1], px, py + p(24), pw);
		for (int q = 0; q < f.gains.length; q++) {
			int gy = py + p(56) + q * p(30);
			texte(g, f.gains[q][0], Suivi.FIN, px, gy, DOUX);
			boolean c = !f.gains[q][0].equals("Recharge");
			int r = px + pw, l = large(f.gains[q][2], Suivi.GRAS);
			if (c) { signe(g, "coeur", r - p(9), gy, 18, 0xFFFF6B6B); r -= p(24); }
			droite(g, f.gains[q][2], Suivi.GRAS, r, gy, VERT);
			marque(g, "fleche", r - l - p(22), gy, 18, PALE);
			droite(g, f.gains[q][1], Suivi.GRAS, r - l - p(44), gy, DOUX);
		}
		filet(g, px, py + p(108), pw);
		boolean ni = niveau >= f.niveau, ecl = eclats >= f.eclats;
		int qy = py + p(143), bw = p(150);
		signe(g, ni ? "coche" : "croix", px + p(9), qy - p(12), 18, ni ? VERT : REFUS);
		texte(g, "Niveau " + f.niveau, Suivi.FIN, px + p(28), qy - p(12), ni ? CLAIR : REFUS);
		signe(g, ecl ? "coche" : "croix", px + p(9), qy + p(14), 18, ecl ? VERT : REFUS);
		texte(g, ecl ? f.eclats + " éclats" : "Il te manque " + (f.eclats - eclats) + " éclats", Suivi.FIN, px + p(28), qy + p(14), ecl ? CLAIR : REFUS);
		bouton(g, "Améliorer", null, px + pw - bw, qy - p(20), bw, p(42), ni && ecl ? 0 : 2, false);
	}
}
