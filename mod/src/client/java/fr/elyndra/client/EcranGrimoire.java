package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;

/** Le grimoire : les sorts de sa Voie, ceux qu'on a en main, et la fiche du sort choisi (équiper, retirer, améliorer). Serveur : Spellbook. */
final class EcranGrimoire extends EcranMenu {
	private static final int L = 1160, H = 744;
	private static final String[] VOIE = { "aucune", "feu", "necro", "soin", "nature" }, ROMAIN = { "I", "II", "III" };

	/** ligne : nom affiché, avant, après, nom de base. */
	private record Ligne(String nom, String avant, String apres, String base) {}
	private record Sort(String id, String nom, String texte, int niveau, boolean appris, boolean equipe, int place, boolean apart, int palier, List<Ligne> lignes, List<Ligne> gains, boolean maintien, boolean repete, int pniveau, int cout, boolean pret) {}

	private int voie, niveau, eclats, places;
	private List<Sort> sorts = List.of();
	private String choix = "";

	EcranGrimoire(JsonObject d) { super("grimoire", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		List<Sort> l = new ArrayList<>();
		for (JsonElement x : liste(d, "sorts", 12)) {
			JsonObject o = x.getAsJsonObject();
			String id = mot(o, "id", 40);
			if (!id.matches("[a-z0-9_]+")) throw new IllegalStateException("sort");
			l.add(new Sort(id, mot(o, "nom", 40), mot(o, "texte", 200), nombre(o, "niveau", 0, 999), oui(o, "appris"), oui(o, "equipe"), nombre(o, "place", 0, 9), oui(o, "apart"), nombre(o, "palier", 0, 2),
				lignes(liste(o, "lignes", 30)), lignes(liste(o, "gains", 30)), oui(o, "maintien"), oui(o, "repete"), nombre(o, "pniveau", 0, 999, 0), nombre(o, "cout", 0, 999, 0), oui(o, "pret")));
		}
		if (l.isEmpty()) throw new IllegalStateException("aucun sort");
		int v = nombre(d, "voie", 0, 4), n = nombre(d, "niveau", 0, 999), e = nombre(d, "eclats", 0, 99999), p = nombre(d, "places", 1, 5);
		String c = mot(d, "choix", 40);
		voie = v; niveau = n; eclats = e; places = p; sorts = l;
		if (!c.isEmpty()) choix = c;
		if (sorts.stream().noneMatch(s -> s.id.equals(choix))) choix = sorts.get(0).id;
	}
	private static List<Ligne> lignes(JsonArray a) {
		List<Ligne> l = new ArrayList<>();
		for (JsonElement x : a) { JsonArray q = x.getAsJsonArray(); l.add(new Ligne(q.get(0).getAsString(), minutes(q.get(1).getAsString()), minutes(q.get(2).getAsString()), q.get(3).getAsString())); }
		return l;
	}

	/** « 780 s » se lit mieux « 13 min ». */
	private static String minutes(String s) { return s.matches("\\d{3,5} s") && Integer.parseInt(s.substring(0, s.length() - 2)) % 60 == 0 ? Integer.parseInt(s.substring(0, s.length() - 2)) / 60 + " min" : s; }

	private Sort choisi() { for (Sort s : sorts) if (s.id.equals(choix)) return s; return sorts.get(0); }
	private List<Sort> rang() { return sorts.stream().filter(s -> !s.apart).toList(); }
	private boolean plein() { return sorts.stream().filter(s -> !s.apart && s.equipe).count() >= places; }
	private void choisir(String id) { if (!id.equals(choix)) { taire(); choix = id; Echange.clic(1.1F); } }
	private void equiper() { Sort s = choisi(); if (!s.appris || !s.equipe && !s.apart && plein() || s.id.equals("rappel")) { Echange.clic(.6F); return; } if (demander("equiper", "x", s.id)) Echange.clic(1.2F); }
	private void ameliorer() { Sort s = choisi(); if (!s.pret) { Echange.clic(.6F); return; } if (demander("ameliorer", "x", s.id)) Echange.clic(1.2F); }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (pas != 0) { List<Sort> l = rang(); int i = l.indexOf(choisi()); choisir(l.get(Math.floorMod(i < 0 ? 0 : i + pas, l.size())).id); return true; }
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) { equiper(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0) { List<Sort> l = rang(); int i = l.indexOf(choisi()); choisir(l.get(Math.clamp(i + (v > 0 ? -1 : 1), 0, l.size() - 1)).id); } return true; }

	// ------------------------------------------------------------------ dessin

	private static void image(GuiGraphicsExtractor g, String id, int cx, int cy, int taille, boolean gris) { Dessins.objet(g, "elyndra:sort_" + id, cx, cy, taille, gris); }
	private static int paliers(GuiGraphicsExtractor g, int palier, int x, int milieu) { for (int i = 0; i < 3; i++) Suivi.rect(g, x + i * p(20), milieu - p(3), p(16), p(6), i <= palier ? OR : 0xFF2B3947); return p(56); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(40)), m = p(20), v = VOIES[voie];
		fenetre(g, x, y, w, h, v);
		embleme(g, voie, x + m, y + p(12), p(60));
		texte(g, tr("grimoire." + VOIE[voie]), GRAND, x + p(96), y + p(29), Tera.TITRE);
		texte(g, Tera.voie(voie, niveau), Suivi.BUT, x + p(96), y + p(59), v);
		signe(g, "croix", x + w - p(30), y + p(30), 18, zone("croix", x + w - p(48), y + p(12), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		String ec = tr("grimoire.eclats", eclats);
		int a = x + w - p(62), n = large(ec, Suivi.FIN);
		texte(g, ec, Suivi.FIN, a - n, y + p(30), CLAIR);
		Dessins.objet(g, "elyndra:eclat_arcanique", a - n - p(20), y + p(30), 28, false);
		int cy = y + p(86), ch = h - p(106), cx = x + m, gw = p(520), fx = cx + gw + p(16), fw = w - 2 * m - gw - p(16);
		equipes(g, cx, cy, gw, p(134));
		liste(g, cx, cy + p(148), gw, ch - p(148));
		fiche(g, choisi(), v, fx, cy, fw, ch);
	}

	/** Les sorts qu'on a en main, dans l'ordre de la touche ; à part, Foyer et Rappel. */
	private void equipes(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		texte(g, tr("grimoire.equipes"), Suivi.GRAS, x + p(18), y + p(22), Tera.TITRE);
		var touche = minecraft.options.keySwapOffhand;
		if (!touche.isUnbound()) droite(g, tr("grimoire.touche", touche.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT)), Suivi.FIN, x + w - p(18), y + p(22), DOUX);
		int k = p(64), yy = y + p(40), i = 0;
		for (; i < places; i++) {
			int xx = x + p(18) + i * p(84), rang = i + 1;
			Sort s = sorts.stream().filter(q -> !q.apart && q.place == rang).findFirst().orElse(null);
			boolean la = zone("place." + rang, xx, yy, k, k, () -> { if (s != null) choisir(s.id); });
			cellule(g, xx, yy, k, s != null || la ? OR : BORD, false);
			if (s != null) { cadre(g, xx, yy, k, k, Suivi.trait(2), OR); image(g, s.id, xx + k / 2, yy + k / 2, 48, false); } else signe(g, "plus", xx + k / 2, yy + k / 2, 24, SIGNE);
			numero(g, rang, xx + k - p(12), yy + k - p(12), s != null);
		}
		List<Sort> l = sorts.stream().filter(Sort::apart).toList();
		if (l.isEmpty()) return;
		int b = x + w - p(2) - l.size() * p(84);
		Suivi.rect(g, b - p(24), yy + p(4), Suivi.trait(1), k - p(8), LISERE);
		for (int j = 0; j < l.size(); j++) {
			Sort s = l.get(j);
			int xx = b + j * p(84);
			boolean la = zone("apart." + s.id, xx, yy, k, k, () -> choisir(s.id));
			cellule(g, xx, yy, k, s.id.equals(choix) ? OR : la ? BORD : s.equipe ? 0xFF3F627F : 0xFF2B3947, false);
			image(g, s.id, xx + k / 2, yy + k / 2, 48, !s.equipe);
			for (String q : Suivi.couper(s.nom, Suivi.LETTRE, p(84), 1)) centre(g, q, Suivi.LETTRE, xx + k / 2, yy + k + p(15), DOUX);
		}
	}
	private static void numero(GuiGraphicsExtractor g, int n, int cx, int cy, boolean plein) {
		int c = p(24);
		Suivi.rect(g, cx - c / 2, cy - c / 2, c, c, plein ? 0xFF4A3813 : 0xFF0B1A28);
		cadre(g, cx - c / 2, cy - c / 2, c, c, Suivi.trait(1), plein ? OR : BORD);
		centre(g, String.valueOf(n), Suivi.LETTRE, cx, cy, plein ? 0xFFFFF3D0 : SIGNE);
	}

	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		List<Sort> l = rang();
		int pas = (h - p(12)) / Math.max(7, l.size()), avant = -9;
		for (int i = 0; i < l.size(); i++) {
			Sort s = l.get(i);
			int yy = y + p(6) + i * pas, mi = yy + pas / 2;
			boolean la = s.id.equals(choix), sur = zone("sort." + s.id, x + p(6), yy, w - p(12), pas - p(2), () -> choisir(s.id));
			if (la) { avant = i; Suivi.fond(g, x + p(6), yy, w - p(12), pas - p(2), p(60), 0xA06B5423); Suivi.rect(g, x + p(6), yy, p(3), pas - p(2), OR); }
			else { if (sur) Suivi.rect(g, x + p(6), yy, w - p(12), pas - p(2), 0x12FFFFFF); if (i > 0 && i - 1 != avant) filet(g, x + p(18), yy - p(1), w - p(36)); }
			image(g, s.id, x + p(48), mi, 48, !s.appris);
			texte(g, s.nom, Suivi.GRAS, x + p(88), mi - p(13), s.appris ? CLAIR : 0xFF9AA7B4);
			if (s.appris) { int t = paliers(g, s.palier, x + p(88), mi + p(14)); texte(g, tr("grimoire.palier", ROMAIN[s.palier]), Suivi.LETTRE, x + p(88) + t + p(10), mi + p(13), PALE); }
			else texte(g, tr("grimoire.pasappris"), Suivi.LETTRE, x + p(88), mi + p(13), 0xFF9AA7B4);
			if (s.place > 0) numero(g, s.place, x + w - p(34), mi, true); else if (!s.appris) signe(g, "cadenas", x + w - p(34), mi, 18, GRIS);
			String nv = s.pret ? tr("grimoire.ameliorable") : tr("grimoire.niveau", s.niveau);
			droite(g, nv, Suivi.FIN, x + w - p(62), mi, s.pret ? VERT : s.appris ? DOUX : REFUS);
		}
	}

	private static void tuile(GuiGraphicsExtractor g, String signe, String nom, String valeur, int c, int x, int y, int w, int h) {
		boolean coeurs = valeur.endsWith("❤");
		String v = valeur.replace("❤", "").strip();
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), FIN);
		String t = court(nom, Suivi.FIN, w - p(36));
		int l = large(t, Suivi.FIN) + p(26), a = x + (w - l) / 2;
		signe(g, signe, a + p(9), y + p(22), 18, c);
		texte(g, t, Suivi.FIN, a + p(26), y + p(22), DOUX);
		int police = large(v, GROS) + (coeurs ? p(30) : 0) > w - p(12) ? Suivi.GRAS : GROS, n = large(v, police) + (coeurs ? p(30) : 0);
		a = x + (w - n) / 2;
		texte(g, v, police, a, y + p(55), CLAIR);
		if (coeurs) signe(g, "coeur", a + n - p(12), y + p(56), 24, 0xFFFF6B6B);
	}
	private static String court(String s, int police, int w) { List<String> l = Suivi.couper(s, police, w, 1); return l.isEmpty() ? s : l.get(0); }

	private void fiche(GuiGraphicsExtractor g, Sort s, int v, int x, int y, int w, int h) {
		int m = p(20), iw = w - 2 * m, ix = x + m, k = p(112), teinte = (s.appris ? v : GRIS) & 0xFFFFFF;
		panneau(g, x, y, w, h, FIN);
		g.fillGradient(x, y, x + w, y + p(170), 0x34000000 | teinte, teinte);
		cellule(g, ix, y + m, k, s.appris ? 0xFF3F627F : 0xFF2B3947, false);
		image(g, s.id, ix + k / 2, y + m + k / 2, 96, !s.appris);
		int tx = ix + k + p(18), tw = iw - k - p(18);
		texte(g, s.nom, GRAND, tx, y + p(36), s.appris ? Tera.TITRE : DOUX);
		if (s.appris && !s.apart) { String t = tr("grimoire.palier", ROMAIN[s.palier]); texte(g, t, Suivi.FIN, tx, y + p(66), CLAIR); paliers(g, s.palier, tx + large(tr("grimoire.palier", "III"), Suivi.FIN) + p(10), y + p(67)); }
		else if (!s.appris) texte(g, s.id.equals("rappel") ? tr("grimoire.potion") : tr("grimoire.niveaumaj", s.niveau), Suivi.FIN, tx, y + p(66), REFUS);
		if (s.equipe) etiquette(g, tr("grimoire.equipe"), "coche", x + w - m, y + p(66), VERT, true);
		int ly = y + p(97);
		for (String q : Suivi.couper(s.texte, Suivi.FIN, tw, 2)) { texte(g, q, Suivi.FIN, tx, ly, DOUX); ly += p(25); }

		// ses chiffres : quatre tuiles au plus, le reste en lignes
		List<Ligne> tuiles = new ArrayList<>(), reste = new ArrayList<>();
		for (Ligne q : s.lignes) (quoi(q) != null && tuiles.stream().noneMatch(z -> quoi(z).equals(quoi(q))) ? tuiles : reste).add(q);
		tuiles.sort(java.util.Comparator.comparingInt(q -> List.of("eclair", "soin", "goutte", "sablier").indexOf(quoi(q))));
		int ty = y + p(150), th = p(80), yy = ty;
		if (!tuiles.isEmpty()) {
			int ew = (iw - (tuiles.size() - 1) * p(10)) / tuiles.size();
			for (int i = 0; i < tuiles.size(); i++) { Ligne q = tuiles.get(i); String sg = quoi(q); tuile(g, sg, q.nom, q.apres, sg.equals("eclair") ? 0xFFFFB27A : sg.equals("soin") ? VERT : sg.equals("goutte") ? 0xFF7FC0FF : SIGNE, ix + i * (ew + p(10)), ty, ew, th); }
			yy = ty + th;
		}
		yy += p(24);
		List<String[]> plus = new ArrayList<>();
		for (Ligne q : reste) plus.add(new String[] { q.nom, q.apres });
		int garde = (s.repete ? 1 : 0) + (s.maintien ? 1 : 0);
		while (plus.size() > 3 - garde) plus.remove(plus.size() - 1);
		if (s.repete) plus.add(new String[] { tr("grimoire.dedans"), tr("grimoire.repete") });
		if (s.maintien) plus.add(new String[] { tr("grimoire.appuye"), tr("grimoire.plusfort") });
		if (!s.apart) for (String[] q : plus) { texte(g, q[0], Suivi.FIN, ix, yy, DOUX); valeur(g, q[1], ix + iw, yy, CLAIR); yy += p(30); }

		// équiper ou retirer
		boolean rappel = s.id.equals("rappel"), pleine = !s.equipe && !s.apart && plein(), oui = s.appris && !pleine && !rappel;
		int bh = p(56), by = y + h - p(46) - bh;
		boolean sur = zone("equiper", ix, by, iw, bh, this::equiper);
		bouton(g, !s.appris ? tr("grimoire.pasappris") : rappel ? tr("grimoire.toujours") : s.equipe ? tr("grimoire.retirer") : pleine ? tr("grimoire.pleine") : tr("grimoire.equiper"), !s.appris ? "cadenas" : oui && !s.equipe ? "coche" : null, ix, by, iw, bh, oui ? 1 : 2, sur && oui);
		String non = mot();
		String sous = non != null ? non : !s.appris ? tr(rappel ? "grimoire.barnabe" : "grimoire.toutseul") : rappel ? "" : s.apart ? tr("grimoire.enplus") : s.equipe ? tr("grimoire.reste") : pleine ? tr("grimoire.retireavant") : tr("grimoire.placera", (int) sorts.stream().filter(q -> !q.apart && q.equipe).count() + 1);
		centre(g, court(sous, Suivi.LETTRE, iw), Suivi.LETTRE, x + w / 2, by + bh + p(20), non == null ? PALE : motBien() ? VERT : REFUS);

		// la suite
		int ph = p(178), py = by - p(18) - ph, px = ix + p(18), pw = iw - p(36);
		if (s.apart) { apart(g, s, ix, yy - p(8), iw, by - p(18) - yy + p(8)); return; }
		Suivi.rect(g, ix, py, iw, ph, 0x90060B12);
		cadre(g, ix, py, iw, ph, Suivi.trait(1), LISERE);
		if (!s.appris) {
			centre(g, tr("grimoire.apprendras", s.niveau), Suivi.GRAS, x + w / 2, py + p(56), CLAIR);
			barre(g, px + p(30), py + p(84), pw - p(60), p(12), niveau / (double) Math.max(1, s.niveau), v);
			centre(g, tr(s.niveau - niveau == 1 ? "grimoire.encoreun" : "grimoire.encore", niveau, s.niveau - niveau), Suivi.FIN, x + w / 2, py + p(122), DOUX);
			return;
		}
		if (s.gains.isEmpty() && s.pniveau == 0) {
			centre(g, tr("grimoire.sommet"), Suivi.GRAS, x + w / 2, py + p(76), 0xFFE6A8FF);
			centre(g, tr("grimoire.sommet2"), Suivi.FIN, x + w / 2, py + p(106), DOUX);
			return;
		}
		partie(g, tr("grimoire.suivant", ROMAIN[Math.min(2, s.palier + 1)]), px, py + p(24), pw);
		List<Ligne> gains = new ArrayList<>(s.gains);
		gains.sort(java.util.Comparator.comparing(q -> quoi(q) == null));                          // dégâts, soin, mana et recharge d'abord
		for (int q = 0; q < gains.size() && q < 2; q++) {
			Ligne z = gains.get(q);
			int gy = py + p(56) + q * p(30);
			texte(g, z.nom, Suivi.FIN, px, gy, DOUX);
			int r = valeur(g, z.apres, px + pw, gy, VERT);
			signe(g, "fleche", r - p(22), gy, 18, PALE);
			droite(g, z.avant.isEmpty() ? tr("grimoire.nouveau") : z.avant.replace("❤", "").strip(), Suivi.GRAS, r - p(44), gy, z.avant.isEmpty() ? 0xFFE6A8FF : DOUX);
		}
		filet(g, px, py + p(108), pw);
		boolean ni = niveau >= s.pniveau, ecl = eclats >= s.cout;
		int qy = py + p(143), bw = p(150);
		signe(g, ni ? "coche" : "croix", px + p(9), qy - p(12), 18, ni ? VERT : REFUS);
		texte(g, tr("grimoire.niveaumaj", s.pniveau), Suivi.FIN, px + p(28), qy - p(12), ni ? CLAIR : REFUS);
		signe(g, ecl ? "coche" : "croix", px + p(9), qy + p(14), 18, ecl ? VERT : REFUS);
		texte(g, ecl ? tr("grimoire.cout", s.cout) : tr("grimoire.manque", s.cout - eclats), Suivi.FIN, px + p(28), qy + p(14), ecl ? CLAIR : REFUS);
		bouton(g, tr("grimoire.ameliorer"), null, px + pw - bw, qy - p(20), bw, p(42), s.pret ? 0 : 2, zone("ameliorer", px + pw - bw, qy - p(20), bw, p(42), this::ameliorer) && s.pret);
	}

	/** Foyer et Rappel : à quoi ils servent, en quelques lignes. */
	private void apart(GuiGraphicsExtractor g, Sort s, int x, int y, int w, int h) {
		Suivi.rect(g, x, y, w, h, 0x90060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), LISERE);
		int yy = y + p(38);
		for (int i = 1; i <= 3; i++) {
			String t = tr("grimoire." + (s.id.equals("rappel") ? "rappel" : "foyer") + i);
			if (t.isEmpty()) continue;
			signe(g, "coche", x + p(27), yy, 18, VERT);
			for (String q : Suivi.couper(t, Suivi.BUT, w - p(72), 2)) { texte(g, q, Suivi.BUT, x + p(48), yy, CLAIR); yy += p(28); }
			yy += p(14);
		}
	}

	/** Une valeur à droite, avec son cœur s'il le faut. Rend son bord gauche. */
	private static int valeur(GuiGraphicsExtractor g, String s, int x, int y, int c) {
		if (s.endsWith("❤")) { s = s.replace("❤", "").strip(); signe(g, "coeur", x - p(9), y, 18, 0xFFFF6B6B); x -= p(24); }
		droite(g, s, Suivi.GRAS, x, y, c);
		return x - large(s, Suivi.GRAS);
	}
	private static @org.jspecify.annotations.Nullable String quoi(Ligne l) {
		return switch (l.base) { case "Dégâts" -> "eclair"; case "Soin", "Soin par seconde", "Bouclier" -> "soin"; case "Mana" -> "goutte"; case "Recharge" -> "sablier"; default -> null; };
	}
}
