package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La Forge : améliorer, réparer, sertir. Trois artisans l'ouvrent, chacun ne fait que son métier ; les autres onglets disent chez qui aller. Serveur : MenuForge
 * (Ambroise, Mahaut) et ForgeronMod (Ferréol). Une amélioration peut rater : le serveur tire au sort, on ne le sait qu'après.
 */
final class EcranForge extends EcranMenu {
	private static final int L = 1240, H = 700, AMBROISE = 0, MAHAUT = 1, FERREOL = 2, VUS = 5;
	private static final int PRETE = 0, SERVIR = 1, MATERIAUX = 2, CHEZ_MAHAUT = 3, CHEZ_AMBROISE = 4, SOMMET = 5, HEROS = 6;
	private static final String[] ONGLETS = { "ameliorer", "reparer", "sertir" }, SIGNES = { "marteau", "cle", "glyphe" };

	/** i : 0 casque à 4 main. gain et garde : ce que la pièce donne, en dixièmes de % ; gain2 et garde2 : un cran plus haut. */
	private record Piece(int i, boolean baguette, String nom, Apparence v, int n, int niveau, String cristal, int gain, int garde, int gain2, int garde2, int etat, int pierres, int noyaux, long or, int requis, int chance, int bonus) {}
	private record Cristal(String id, String nom, String texte, int n, int portes, Apparence v) {}
	private record Usee(int s, int genre, String nom, Apparence v, int usure, int max, int m, int cout, int apres) { int etat() { return Math.clamp(Math.round(100F * (max - usure) / max), 0, 99); } int fin() { return Math.clamp(Math.round(100F * (max - apres) / max), 0, 100); } }
	private record Matiere(String nom, int a, Apparence v, long total) {}
	private record Resultat(int i, boolean ok, int de, int chance, int suite) {}

	private int chez, jeton, fin = 35, heros, base = 9, max = 15, essai = 10, pierres, noyaux, parType = 3;
	private long bourse, attente, surgi;
	private String mahaut = "";
	private Apparence vpierre = Apparence.RIEN, vnoyau = Apparence.RIEN;
	private List<Piece> pieces = List.of();
	private List<Cristal> cristaux = List.of();
	private List<Usee> usees = List.of();
	private List<Matiere> matieres = List.of();
	private @Nullable Resultat resultat;

	private int onglet, choix = -1, usee = -1, haut;
	private String cristal = "";
	private boolean sur;

	private final Decors decor = new Decors();

	EcranForge(JsonObject d) { super("forge", d); lire(d); }

	// ------------------------------------------------------------------ données

	@Override
	void lire(JsonObject d) {
		List<Piece> l = new ArrayList<>();
		for (JsonElement x : liste(d, "pieces", 5)) {
			JsonObject o = x.getAsJsonObject();
			Apparence v = Apparence.lire(o.get("v"));
			boolean b = oui(o, "baguette");
			String nom = mot(o, "nom", 120);
			l.add(new Piece(nombre(o, "i", 0, 4), b, b ? tr("forge.tabaguette") : nom.isEmpty() ? v.nom() : nom, v, nombre(o, "n", 0, 99), nombre(o, "niveau", 0, 999), mot(o, "cristal", 40), nombre(o, "gain", 0, 9999), nombre(o, "garde", 0, 9999), nombre(o, "gain2", 0, 9999, 0),
				nombre(o, "garde2", 0, 9999, 0), nombre(o, "etat", 0, 6), nombre(o, "pierres", 0, 9999, 0), nombre(o, "noyaux", 0, 9999, 0), o.has("or") ? somme(o, "or") : 0, nombre(o, "requis", 0, 999, 0), nombre(o, "chance", 1, 100, 100), nombre(o, "bonus", 0, 100, 0)));
		}
		List<Cristal> c = new ArrayList<>();
		for (JsonElement x : liste(d, "cristaux", 5)) { JsonObject o = x.getAsJsonObject(); c.add(new Cristal(mot(o, "id", 40), mot(o, "nom", 60), mot(o, "texte", 160), nombre(o, "n", 0, 9999), nombre(o, "portes", 0, 5), Apparence.lire(o.get("v")))); }
		List<Usee> u = new ArrayList<>();
		List<Matiere> m = new ArrayList<>();
		if (d.has("reparer")) {
			JsonObject r = d.getAsJsonObject("reparer");
			for (JsonElement x : liste(r, "matieres", 41)) { JsonObject o = x.getAsJsonObject(); m.add(new Matiere(mot(o, "nom", 80), nombre(o, "a", 0, 99999), Apparence.lire(o.get("v")), somme(o, "total"))); }
			for (JsonElement x : liste(r, "pieces", 41)) {
				JsonObject o = x.getAsJsonObject();
				Apparence v = Apparence.lire(o.get("v"));
				String nom = mot(o, "nom", 120);
				int mx = nombre(o, "max", 1, 9999999), us = nombre(o, "usure", 0, mx);
				u.add(new Usee(nombre(o, "s", 0, 40), nombre(o, "genre", 0, 7), nom.isEmpty() ? v.nom() : nom, v, us, mx, nombre(o, "m", 0, m.size() - 1), nombre(o, "cout", 0, 99999), nombre(o, "apres", 0, us)));
			}
		}
		Resultat re = null;
		if (d.has("resultat")) { JsonObject o = d.getAsJsonObject("resultat"); re = new Resultat(nombre(o, "i", 0, 4), oui(o, "ok"), nombre(o, "de", 0, 99), nombre(o, "chance", 0, 100), nombre(o, "suite", 0, 100)); }
		int ch = nombre(d, "chez", 0, 2), j = nombre(d, "jeton", 0, Integer.MAX_VALUE), f = nombre(d, "fin", 1, 999, 35), he = nombre(d, "heros", 0, 999, 0), b = nombre(d, "base", 1, 50, 9), mx = nombre(d, "max", 1, 50, 15), es = nombre(d, "essai", 0, 100, 10), pi = nombre(d, "pierres", 0, 99999, 0), no = nombre(d, "noyaux", 0, 99999, 0), pt = nombre(d, "parType", 1, 9, 3), on = nombre(d, "onglet", 0, 2, onglet);
		long bo = somme(d, "bourse");
		String ma = mot(d, "mahaut", 40);
		Apparence vp = Apparence.lire(d.get("vpierre")), vn = Apparence.lire(d.get("vnoyau"));
		boolean neuve = chez != ch || d.has("onglet");
		chez = ch; jeton = j; fin = f; heros = he; base = b; max = mx; essai = es; pierres = pi; noyaux = no; parType = pt; bourse = bo; mahaut = ma; vpierre = vp; vnoyau = vn;
		pieces = l; cristaux = c; usees = u; matieres = m; resultat = re; onglet = on; attente = 0; sur = false;
		if (neuve) { haut = 0; choix = -1; usee = -1; cristal = ""; }
		if (re != null) { choix = re.i; surgi = Echange.maintenant(); if (re.ok) decor.moment(); Echange.clic(re.ok ? 1.6F : .7F); }
		if (choisie() == null) choix = -1;
		if (abimee() == null) usee = usees.isEmpty() ? -1 : usees.get(0).s;
		haut = Math.clamp(haut, 0, Math.max(0, usees.size() - VUS));
	}

	private @Nullable Piece choisie() { for (Piece p : pieces) if (p.i == choix) return p; return null; }
	private @Nullable Usee abimee() { for (Usee u : usees) if (u.s == usee) return u; return null; }
	private @Nullable Cristal voulu() { for (Cristal c : cristaux) if (c.id.equals(cristal)) return c; return null; }
	private @Nullable Cristal serti(Piece p) { for (Cristal c : cristaux) if (c.id.equals(p.cristal)) return c; return null; }
	private boolean ici() { return onglet == 1 ? chez == FERREOL : onglet == 0 ? chez != FERREOL : chez == AMBROISE; }
	private boolean occupe() { return Echange.maintenant() < attente; }

	// ------------------------------------------------------------------ gestes

	private void aller(int o) { if (o == onglet) return; onglet = o; resultat = null; sur = false; taire(); Echange.clic(1.1F); }
	private void choisir(int i) { if (i == choix && resultat == null) return; choix = i; resultat = null; sur = false; taire(); Echange.clic(1.1F); }
	private void prendre(int s) { if (s == usee) return; usee = s; taire(); Echange.clic(1.1F); }
	private void cristal(String id) { if (id.equals(cristal)) return; cristal = id; sur = false; taire(); Echange.clic(1.1F); }
	private void non() { Echange.clic(.6F); }
	private void envoyer(String action, String... x) {
		if (occupe()) return;
		String[] y = java.util.Arrays.copyOf(x, x.length + 2);
		y[x.length] = "j"; y[x.length + 1] = String.valueOf(jeton);
		if (demander(action, y)) { attente = Echange.maintenant() + 1500; Echange.clic(1.2F); }
	}
	private void ameliorer() { Piece p = choisie(); if (p == null || p.etat != PRETE || Echange.maintenant() - surgi < 700) non(); else envoyer("ameliorer", "x", String.valueOf(p.i)); }
	private void continuer() { resultat = null; Echange.clic(1.1F); }
	private void autre() { resultat = null; choix = -1; Echange.clic(1.1F); }
	private void sertir() {
		Piece p = choisie();
		Cristal c = voulu();
		if (p == null || c == null || c.n <= 0 || c.id.equals(p.cristal)) { non(); return; }
		if (!p.cristal.isEmpty() && !sur) { sur = true; Echange.clic(1.1F); return; }                  // l'ancien sera détruit : on demande ; « garder » prend la place du bouton, un double clic ne détruit rien
		envoyer("sertir", "x", String.valueOf(p.i), "c", c.id);
	}
	private void garder() { sur = false; Echange.clic(1.1F); }
	private void reparer() { Usee u = abimee(); if (u == null || u.apres >= u.usure) non(); else envoyer("reparer", "s", String.valueOf(u.s)); }
	private boolean toutPossible() { return usees.stream().anyMatch(u -> u.apres == 0); }
	private void toutReparer() { if (!toutPossible()) non(); else envoyer("toutreparer"); }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0, cote = c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? 2 : 0;
		if (cote != 0) { aller((onglet + cote) % 3); return true; }
		if (pas != 0 && ici()) {
			if (onglet == 1) { if (!usees.isEmpty()) { int i = Math.floorMod(usees.indexOf(abimee()) + pas, usees.size()); prendre(usees.get(i).s); haut = Math.clamp(haut, Math.max(0, i - VUS + 1), i); } }
			else if (!pieces.isEmpty()) choisir(pieces.get(Math.floorMod(pieces.indexOf(choisie()) + (choix < 0 && pas < 0 ? 0 : pas), pieces.size())).i);
			return true;
		}
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0 && onglet == 1) haut = Math.clamp(haut + (v > 0 ? -1 : 1), 0, Math.max(0, usees.size() - VUS)); return true; }

	// ------------------------------------------------------------------ dessin

	private static String de(String cle, Object... a) { return tr("forge." + cle, a); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		Resultat r = onglet == 0 ? resultat : null;
		fenetre(g, x, y, w, h, r != null && r.ok ? VERT : ORANGE);
		decor.forge(g, x, y + p(60), w, y + h);
		signe(g, "marteau", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, tr("forge"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int a = p(364), oy = y + p(60), cy = oy + p(64), ch = h - (cy - y) - m, c = p(336), b = w - 2 * m - a - c - 2 * p(14);
		onglets(g, x + m, oy, p(720), w - 2 * m);
		bourse(g, x + w - p(62), y + p(32), bourse);
		if (!ici()) { ailleurs(g, x + m, cy, w - 2 * m, ch); return; }
		int bx = x + m + a + p(14), rx = bx + b + p(14);
		panneau(g, x + m, cy, a, ch, FIN);
		panneau(g, bx, cy, b, ch, r == null ? FIN : r.ok ? 0xFF3F8F5C : 0xFF8A6A48);
		panneau(g, rx, cy, c, ch, FIN);
		if (onglet == 1) { useesListe(g, x + m, cy, a, ch); reparer(g, bx, cy, b, ch, rx, c); return; }
		liste(g, x + m, cy, a, ch);
		Piece q = choisie();
		if (onglet == 2) { cristaux(g, bx, cy, b, ch); fiche(g, q, rx, cy, c, ch); return; }
		if (q == null) { accueil(g, bx, cy, b, ch, rx, c); return; }
		milieu(g, q, r, bx, cy, b, ch);
		prix(g, q, r, rx, cy, c, ch);
	}

	private void onglets(GuiGraphicsExtractor g, int x, int y, int w, int large) {
		int h = p(48), o = w / 3;
		Suivi.rect(g, x, y + h, large, Suivi.trait(1), LISERE);
		for (int i = 0; i < 3; i++) {
			int q = i, ox = x + i * o;
			boolean la = i == onglet, dessus = zone("onglet." + ONGLETS[i], ox, y, o, h, () -> aller(q));
			String nom = de(ONGLETS[i]);
			int a = ox + (o - large(nom, la ? Suivi.GRAS : Suivi.BUT) - p(34)) / 2;
			if (la) { g.fillGradient(ox, y, ox + o, y + h, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, y + h - p(2), o, p(3), OR); }
			signe(g, SIGNES[i], a + p(12), y + h / 2, 24, la ? ORCLAIR : SIGNE);
			texte(g, nom, la ? Suivi.GRAS : Suivi.BUT, a + p(34), y + h / 2, la || dessus ? CLAIR : DOUX);
		}
	}

	/** Un métier que cet artisan ne fait pas : chez qui aller. */
	private void ailleurs(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int mi = x + w / 2, yy = y + p(300);
		panneau(g, x, y, w, h, FIN);
		lueur(g, "halo", mi, y + p(170), 380, 0x405B8FB8);
		lueur(g, SIGNES[onglet], mi, y + p(170), 72, 0xFFB98A4A);
		centre(g, de("ailleurs." + ONGLETS[onglet]), GRAND, mi, yy, CLAIR);
		String[][] l = onglet == 0 ? new String[][] { { de("ambroise"), de("ambroise.fait", base) }, { de("mahaut", mahaut), de("mahaut.fait", base + 1, max) } } : new String[][] { { onglet == 1 ? de("ferreol") : de("ambroise"), de(onglet == 1 ? "ferreol.fait" : "ambroise.sertit") } };
		int n = p(460);
		for (String[] q : l) {
			yy += p(62);
			Suivi.rect(g, mi - n / 2, yy - p(24), n, p(50), 0xB0060B12);
			cadre(g, mi - n / 2, yy - p(24), n, p(50), Suivi.trait(1), FIN);
			texte(g, q[0], Suivi.GRAS, mi - n / 2 + p(18), yy, ORCLAIR);
			droite(g, q[1], Suivi.BUT, mi + n / 2 - p(18), yy, DOUX);
		}
	}

	private String etat(Piece p) {
		return switch (p.etat) {
			case PRETE -> de("peut", p.n + 1);
			case SERVIR -> p.baguette ? de("auniveau", p.requis) : de("servir");
			case MATERIAUX -> pierres < p.pierres ? de("manque.pierres") : noyaux < p.noyaux ? de("manque.noyaux") : de("manque.pieces");
			case CHEZ_MAHAUT -> heros < fin ? de("suiteau", fin) : de("suitechez", mahaut);
			case CHEZ_AMBROISE -> de("dabord", base);
			case SOMMET -> de("sommet");
			default -> de("auniveau", fin);
		};
	}

	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(14), k = p(88), pas = p(97);
		texte(g, de("equipement"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		for (int i = 0; i < 5; i++) {
			int n = i, ry = y + p(46) + i * pas;
			Piece q = pieces.stream().filter(z -> z.i == n).findFirst().orElse(null);
			if (q == null) { rangee(g, null, de("place" + i), de("rien"), GRIS, null, 0, false, false, x + m, ry, w - 2 * m, k); continue; }
			boolean dessus = zone("piece." + i, x + m, ry, w - 2 * m, k, () -> choisir(n)), neuf = onglet == 0 && resultat != null && resultat.ok && resultat.i == i;
			Cristal c = serti(q);
			String sous = onglet == 2 ? q.cristal.isEmpty() ? de("sanscristal") : c == null ? q.cristal : c.nom : etat(q);
			rangee(g, q.v, q.nom, sous, onglet == 2 ? q.cristal.isEmpty() ? PALE : VIOLET : q.etat == PRETE ? VERT : PALE, q.n > 0 || onglet == 0 ? "+" + q.n : null, neuf ? VERT : ORCLAIR, i == choix, dessus, x + m, ry, w - 2 * m, k);
		}
	}

	// ---- améliorer

	private void accueil(GuiGraphicsExtractor g, int x, int y, int w, int h, int rx, int rw) {
		int mi = x + w / 2, m = p(18), n = rw - 2 * m, bx = rx + m;
		lueur(g, "halo", mi, y + p(190), 380, 0x50FFB25E);
		lueur(g, "marteau", mi, y + p(190), 72, 0xFFB98A4A);
		centre(g, de("choisis"), GRAND, mi, y + p(300), CLAIR);
		lignes(g, de("chaquecran"), Suivi.BUT, x + p(20), y + p(338), w - p(40), p(28), 1, DOUX, true);
		lignes(g, chez == AMBROISE ? de("jusqua", base, max, fin) : de("jusquachez", base + 1, max, fin), Suivi.BUT, x + p(20), y + p(366), w - p(40), p(28), 2, DOUX, true);
		bandeau(g, bx, y + m, n, p(116), VERT);
		centre(g, de("necasse"), Suivi.GRAS, rx + rw / 2, y + m + p(28), VERT);
		lignes(g, de("peutrater"), Suivi.FIN, bx + p(10), y + m + p(60), n - p(20), p(25), 2, DOUX, true);
		partie(g, de("sac"), bx, y + p(162), n);
		int z = y + p(206);
		ligneSac(g, vpierre, de("pierres"), pierres, bx, z, n);
		if (chez == MAHAUT) ligneSac(g, vnoyau, de("noyaux"), noyaux, bx, z += p(54), n);
		ligneSac(g, null, de("lespieces"), bourse, bx, z + p(54), n);
		trouver(g, bx, z + p(106), n, true);
		bouton(g, de("choisis"), null, bx, y + h - p(68), n, p(50), 2, false);
	}
	private static void ligneSac(GuiGraphicsExtractor g, @Nullable Apparence v, String nom, long n, int x, int z, int w) {
		if (v == null) Tera.piece(g, x + p(22), z, 40); else v.dessiner(g, x + p(22), z, 48);
		texte(g, nom, Suivi.BUT, x + p(56), z, CLAIR);
		droite(g, argent(n), Suivi.GRAS, x + w, z, ORCLAIR);
	}
	private void trouver(GuiGraphicsExtractor g, int x, int y, int w, boolean pierre) {
		partie(g, de(pierre ? "oupierres" : "ounoyaux"), x, y, w);
		lignes(g, de(pierre ? "oupierres2" : "ounoyaux2"), Suivi.FIN, x, y + p(32), w, p(25), 2, DOUX, false);
	}

	private void milieu(GuiGraphicsExtractor g, Piece q, @Nullable Resultat r, int x, int y, int w, int h) {
		int mi = x + w / 2, m = p(20), n = w - 2 * m, oy = y + p(118);
		boolean fait = r != null && r.ok, rate = r != null && !r.ok, suite = q.etat != CHEZ_MAHAUT && q.etat != SOMMET && q.etat != CHEZ_AMBROISE;
		double t = r == null ? 1 : 1 - Math.pow(1 - Math.clamp((Echange.maintenant() - surgi) / 500.0, 0, 1), 3);
		if (fait) lueur(g, "rayons", mi, oy, 300 + 120 * t, (int) (0x90 * t) << 24 | 0xFFD98A);
		lueur(g, "halo", mi, oy, fait ? 220 + 120 * t : 340, fait ? 0x9A7BE39A : rate ? 0x38B9CBDB : q.etat == PRETE ? 0x70FFB25E : 0x405B8FB8);
		q.v.dessiner(g, mi, oy, 176);
		if (fait) decor.etincelles(g, mi, oy + p(40));
		titre(g, q.nom, mi, y + p(234), n, CLAIR);
		if (fait) centre(g, de("reussie"), Suivi.GRAS, mi, y + p(264), VERT);
		else if (rate) centre(g, de("ratee"), Suivi.GRAS, mi, y + p(264), DOUCE);
		else centre(g, de(q.baguette ? "suitniveau" : "niveaupiece", q.niveau), Suivi.FIN, mi, y + p(264), DOUX);
		int de = fait ? r.de : q.n;
		if (fait || suite && !rate) passage(g, "+" + de, "+" + (de + 1), mi, y + p(306), fait ? PALE : CLAIR, fait ? VERT : ORCLAIR);
		else centre(g, "+" + q.n, SOMME, mi, y + p(306), rate ? CLAIR : ORCLAIR);
		// les crans : neuf chez Ambroise, puis ceux de la Forge
		int d0 = chez == MAHAUT && q.n >= base ? base : 0, nb = Math.max(1, (d0 > 0 ? max : base) - d0), k = p(6), s = (n - (nb - 1) * k) / nb, sy = y + p(344);
		for (int i = 0; i < nb; i++) {
			int c = i < de - d0 ? OR : i == de - d0 ? fait ? VERT : suite ? 0xFF6B5423 : 0xFF152232 : 0xFF152232, sx = x + m + i * (s + k);
			Suivi.rect(g, sx, sy, s, p(9), c);
			if (i == de - d0 && !fait && suite) cadre(g, sx, sy, s, p(9), Suivi.trait(1), OR);
		}
		partie(g, de("creatures"), x + m, y + p(388), n);
		int g1 = q.gain, g2 = q.gain2, a1 = q.garde, a2 = q.garde2;
		if (fait) { g1 = avant; a1 = avantGarde; g2 = q.gain; a2 = q.garde; }
		boolean deux = fait ? avant >= 0 : suite;
		compare(g, de("degats"), part(deux ? g1 : q.gain, "+"), deux ? part(g2, "+") : null, x + m, y + p(424), n);
		filet(g, x + m, y + p(443), n);
		compare(g, de("recus"), part(deux ? a1 : q.garde, "−"), deux ? part(a2, "−") : null, x + m, y + p(462), n);
		centre(g, court(de(rate ? "rienperdu" : "quandportes"), Suivi.LETTRE, n), Suivi.LETTRE, mi, y + h - p(28), rate ? DOUX : PALE);
	}
	/** Ce que la pièce donnait juste avant de réussir : gardé au moment de demander. */
	private int avant = -1, avantGarde = -1;

	/** La chance, et ce qu'on risque. Rend la hauteur prise. */
	private int chance(GuiGraphicsExtractor g, int n, int bonus, String mot, int x, int y, int w) {
		if (n >= 100 && bonus <= 0) {
			bandeau(g, x, y, w, p(46), VERT);
			String s = de("sure");
			int l = large(s, Suivi.GRAS) + p(28), a = x + (w - l) / 2;
			signe(g, "coche", a + p(9), y + p(23), 18, VERT);
			texte(g, s, Suivi.GRAS, a + p(28), y + p(23), VERT);
			return p(46);
		}
		int h = p(116), c = n >= 80 ? VERT : n >= 50 ? ORCLAIR : DOUCE;
		bandeau(g, x, y, w, h, c);
		String s = n + " %";
		int a = large(s, SOMME), b = large(mot, Suivi.GRAS), d = x + (w - a - b - p(14)) / 2;
		texte(g, s, SOMME, d, y + p(32), c);
		texte(g, mot, Suivi.GRAS, d + a + p(14), y + p(35), CLAIR);
		centre(g, bonus > 0 ? de("grace", bonus) : de("necassepas"), Suivi.FIN, x + w / 2, y + p(71), bonus > 0 ? VERT : DOUX);
		centre(g, de(n >= 100 ? "necassepas" : "risque"), Suivi.FIN, x + w / 2, y + p(95), DOUX);
		return h;
	}

	private void prix(GuiGraphicsExtractor g, Piece q, @Nullable Resultat r, int x, int y, int w, int h) {
		int m = p(18), n = w - 2 * m, bx = x + m, by = y + h - p(68), mi = x + w / 2, z = y + m;
		boolean fait = r != null && r.ok, rate = r != null && !r.ok, peut = q.etat == PRETE;
		if (fait) {
			bandeau(g, bx, z, n, p(116), VERT);
			signe(g, "coche", mi, z + p(38), 34, VERT);
			centre(g, court(de(q.baguette ? "est.b" : "est" + q.i, q.n), Suivi.GRAS, n - p(16)), Suivi.GRAS, mi, z + p(84), CLAIR);
			z += p(116);
		} else if (q.etat == CHEZ_MAHAUT || q.etat == CHEZ_AMBROISE || q.etat == SOMMET) {
			bandeau(g, bx, z, n, p(116), SIGNE);
			centre(g, q.etat == SOMMET ? de("sommet") : q.etat == CHEZ_MAHAUT ? de("mahaut", mahaut) : de("ambroise"), Suivi.GRAS, mi, z + p(28), ORCLAIR);
			lignes(g, q.etat == SOMMET ? de("sommet2") : q.etat == CHEZ_MAHAUT ? de("mahaut.suite", base + 1, max) : de("ambroise.avant", base), Suivi.FIN, bx + p(10), z + p(60), n - p(20), p(25), 2, DOUX, true);
			z += p(116);
		} else z += chance(g, q.chance, q.bonus, de(rate ? "prochain" : "dereussite"), bx, z, n);
		boolean sansPrix = q.etat == CHEZ_MAHAUT || q.etat == CHEZ_AMBROISE || q.etat == SOMMET;
		if (sansPrix) {
			if (fait && q.etat != SOMMET) z = lignes(g, de("mahaut.suite", base + 1, max), Suivi.FIN, bx, z + p(34), n, p(25), 2, DOUX, false);
			if (q.etat == CHEZ_MAHAUT) { condition(g, heros >= fin, de("toiniveau", fin), de("letien", heros), bx, z + p(34), n); }
			if (fait) bouton(g, de("autre"), null, bx, by, n, p(50), 0, zone("principal", bx, by, n, p(50), this::autre));
			else bouton(g, etat(q), "cadenas", bx, by, n, p(50), 2, zone("principal", bx, by, n, p(50), this::non) && false);
			return;
		}
		partie(g, fait ? de("pourpasser", q.n + 1) : de("faut"), bx, z += p(28), n);
		z += p(22);
		int pas = p(q.noyaux > 0 ? 68 : 70), air = p(q.noyaux > 0 ? 24 : 26);
		besoin(g, vpierre, de("pierres"), q.pierres, pierres, bx, z, n);
		if (q.noyaux > 0) besoin(g, vnoyau, de("noyaux"), q.noyaux, noyaux, bx, z += pas, n);
		besoin(g, null, de("lespieces"), q.or, bourse, bx, z += pas, n);
		boolean niv = chez == MAHAUT ? heros >= q.requis : q.niveau >= q.requis, toi = chez == MAHAUT || q.baguette;
		condition(g, niv, de(toi ? "toiniveau" : "pieceniveau", q.requis), de(toi ? "letien" : "latienne", chez == MAHAUT ? heros : q.niveau), bx, z += pas + p(q.noyaux > 0 ? 16 : 18), n);
		z += air;
		String non = mot();
		int reste = by - z;
		if (non != null) lignes(g, non, Suivi.FIN, bx, z + p(16), n, p(25), 2, motBien() ? VERT : REFUS, false);
		else if (fait) { if (!niv) lignes(g, de(q.baguette ? "conseil.b" : "conseil"), Suivi.FIN, bx, z + p(16), n, p(25), 2, DOUX, false); }
		else if (peut) {
			filet(g, bx, z, n);
			texte(g, de("restera"), Suivi.FIN, bx, z + air, DOUX);
			String s = q.noyaux > 0 ? de("reste3", pierres - q.pierres, noyaux - q.noyaux) : de(pierres - q.pierres > 1 ? "reste2" : "reste1", pierres - q.pierres, argent(bourse - q.or));
			droite(g, court(s, Suivi.BUT, n - large(de("restera"), Suivi.FIN) - p(12)), Suivi.BUT, bx + n, z + air, CLAIR);
			if (q.chance < 100 && reste > p(80)) lignes(g, de("echecdonne", essai), Suivi.FIN, bx, z + p(56), n, p(25), 1, DOUX, false);
		} else if (!niv) {
			if (toi && reste > p(50)) lignes(g, de(chez == MAHAUT ? "conseil.h" : "conseil.b"), Suivi.FIN, bx, z + p(16), n, p(25), 2, DOUX, false);
			else if (!toi) { barre(g, bx, z, n, p(10), q.niveau / (double) Math.max(1, q.requis), OR); lignes(g, de("conseil"), Suivi.FIN, bx, z + p(34), n, p(25), 2, DOUX, false); }
		} else if (reste > p(100) && (pierres < q.pierres || noyaux < q.noyaux)) trouver(g, bx, z + p(18), n, pierres < q.pierres);
		if (fait) { bouton(g, peut ? de("continuer", q.n + 1) : de("autre"), null, bx, by, n, p(50), 0, zone("principal", bx, by, n, p(50), peut ? this::continuer : this::autre)); return; }
		boolean dessus = zone("principal", bx, by, n, p(50), () -> { avant = q.gain; avantGarde = q.garde; ameliorer(); });
		bouton(g, peut ? rate ? de("reessayer") : de("ameliorera", q.n + 1) : q.etat == MATERIAUX ? de("manque.materiaux") : q.baguette || q.etat == HEROS ? de("auniveau", q.requis) : de("servir"), peut || q.etat == MATERIAUX ? null : "cadenas", bx, by, n, p(50), peut && !occupe() ? 1 : 2, dessus && peut);
	}
	private static void condition(GuiGraphicsExtractor g, boolean ok, String quoi, String a, int x, int milieu, int w) {
		signe(g, ok ? "coche" : "croix", x + p(12), milieu, 18, ok ? VERT : REFUS);
		texte(g, quoi, Suivi.BUT, x + p(32), milieu, ok ? CLAIR : REFUS);
		droite(g, a, Suivi.FIN, x + w, milieu, DOUX);
	}

	// ---- sertir

	private void cristaux(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(14), k = p(88), pas = p(97);
		Piece q = choisie();
		texte(g, de("cristaux"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		droite(g, de("tonsac"), Suivi.LETTRE, x + w - p(16), y + p(23), PALE);
		for (int i = 0; i < cristaux.size(); i++) {
			Cristal c = cristaux.get(i);
			int ry = y + p(46) + i * pas, rx = x + m, rw = w - 2 * m, kx = rx + p(10), ky = ry + (k - p(60)) / 2, n = rw - p(82) - p(58);
			boolean la = c.id.equals(cristal), dessus = zone("cristal." + c.id, rx, ry, rw, k, () -> cristal(c.id)), mis = q != null && c.id.equals(q.cristal);
			rang(g, la, dessus, rx, ry, rw, k);
			cellule(g, kx, ky, p(60), c.n > 0 || mis ? 0xFF6E5A9C : 0xFF2B3947, false);
			c.v.dessiner(g, kx + p(30), ky + p(30), 48);
			texte(g, court(c.nom, Suivi.GRAS, n), Suivi.GRAS, rx + p(82), ry + p(22), mis ? VIOLET : c.n > 0 ? CLAIR : 0xFF9AA7B4);
			int yy = ry + p(46);
			for (String s : Suivi.couper(c.texte, Suivi.LETTRE, n, 2)) { texte(g, s, Suivi.LETTRE, rx + p(82), yy, DOUX); yy += p(20); }
			if (mis) signe(g, "coche", rx + rw - p(26), ry + p(24), 18, VIOLET);
			droite(g, "x" + c.n, Suivi.GRAS, rx + rw - p(14), mis ? ry + p(58) : ry + k / 2, c.n > 0 ? ORCLAIR : GRIS);
		}
	}

	private void fiche(GuiGraphicsExtractor g, @Nullable Piece q, int x, int y, int w, int h) {
		int mi = x + w / 2, m = p(18), n = w - 2 * m, bx = x + m, by = y + h - p(68);
		Cristal c = voulu(), la = q == null ? null : serti(q);
		lueur(g, "halo", mi, y + p(76), 250, 0x70A98BFF);
		if (c != null) c.v.dessiner(g, mi, y + p(76), 112); else if (q != null) q.v.dessiner(g, mi, y + p(76), 112); else signe(g, "glyphe", mi, y + p(76), 34, VIOLET);
		if (q == null || c == null) {
			titre(g, q == null ? de("choisis") : de("choisiscristal"), mi, y + p(158), n, CLAIR);
			lignes(g, de("sertir.quoi"), Suivi.FIN, bx, y + p(196), n, p(25), 4, DOUX, true);
			if (q != null) dedans(g, q, la, bx, y + p(320), n);
			bouton(g, q == null ? de("choisis") : de("choisiscristal"), null, bx, by, n, p(50), 2, false);
			return;
		}
		titre(g, c.nom, mi, y + p(158), n, VIOLET);
		lignes(g, c.texte, Suivi.BUT, bx, y + p(192), n, p(27), 2, CLAIR, true);
		dedans(g, q, la, bx, y + p(258), n);
		boolean pareil = c.id.equals(q.cristal), remplace = !q.cristal.isEmpty() && !pareil, peut = c.n > 0 && !pareil;
		String non = mot(), nomLa = la == null ? q.cristal : la.nom;
		int z = y + p(334);
		if (non != null) z = lignes(g, non, Suivi.FIN, bx, z, n, p(25), 2, motBien() ? VERT : REFUS, false);
		else if (remplace && peut) {
			int hh = p(106);
			Suivi.rect(g, bx, z - p(16), n, hh, sur ? 0x50A04A30 : 0x309C5A48);
			cadre(g, bx, z - p(16), n, hh, Suivi.trait(sur ? 2 : 1), sur ? REFUS : 0xFF9C5A48);
			signe(g, "alerte", bx + p(24), z + p(8), 24, REFUS);
			texte(g, court(de(sur ? "certain" : "attention"), Suivi.GRAS, n - p(54)), Suivi.GRAS, bx + p(44), z + p(8), CLAIR);
			lignes(g, de("detruit", nomLa), Suivi.FIN, bx + p(14), z + p(38), n - p(28), p(25), 2, DOUX, false);
			z += p(106);
		} else if (!remplace && peut) z = lignes(g, de("consomme"), Suivi.FIN, bx, z, n, p(25), 2, DOUX, false);
		else if (!pareil) z = lignes(g, de("oucristaux"), Suivi.FIN, bx, z, n, p(25), 3, DOUX, false);
		if (peut && c.portes >= parType && !sur) lignes(g, de("trop", parType), Suivi.FIN, bx, z + p(8), n, p(25), 2, DOUCE, false);
		if (sur && remplace && peut) {
			bouton(g, de("garder"), null, bx, by, n, p(50), 0, zone("garder", bx, by, n, p(50), this::garder));
			bouton(g, de("detruire"), null, bx, by - p(58), n, p(50), occupe() ? 2 : 1, zone("principal", bx, by - p(58), n, p(50), this::sertir));
			return;
		}
		boolean dessus = zone("principal", bx, by, n, p(50), this::sertir);
		bouton(g, pareil ? de("dejala") : c.n <= 0 ? de("tunenaspas") : de(remplace ? "remplacer" : "lesertir"), null, bx, by, n, p(50), peut && !occupe() ? 1 : 2, dessus && peut);
	}
	private void dedans(GuiGraphicsExtractor g, Piece q, @Nullable Cristal la, int x, int y, int w) {
		partie(g, de("danspiece"), x, y, w);
		if (q.cristal.isEmpty()) { texte(g, de("aucunserti"), Suivi.BUT, x, y + p(34), PALE); return; }
		if (la != null) la.v.dessiner(g, x + p(16), y + p(34), 28);
		texte(g, court(la == null ? q.cristal : la.nom, Suivi.GRAS, w - p(40)), Suivi.GRAS, x + p(38), y + p(34), VIOLET);
	}

	// ---- réparer

	private static int couleur(int n) { return n < 25 ? REFUS : n < 60 ? OR : VERT; }

	private void useesListe(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(14), k = p(88), pas = p(97);
		texte(g, de("abimees"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		if (usees.size() > VUS) droite(g, String.valueOf(usees.size()), Suivi.LETTRE, x + w - p(16), y + p(23), PALE);
		for (int i = 0; i < VUS && haut + i < usees.size(); i++) {
			Usee u = usees.get(haut + i);
			int ry = y + p(46) + i * pas, n = u.etat(), c = couleur(n);
			rangee(g, u.v, u.nom, "", DOUX, null, 0, u.s == usee, zone("usee." + u.s, x + m, ry, w - 2 * m, k, () -> prendre(u.s)), x + m, ry, w - 2 * m, k);
			barre(g, x + m + p(82), ry + k / 2 + p(9), p(170), p(10), n / 100.0, c);
			droite(g, n + " %", Suivi.FIN, x + w - m - p(14), ry + k / 2 + p(13), c);
		}
		defile(g, x + w - p(9), y + p(46), VUS * pas - p(9), haut, VUS, usees.size());
	}

	private void reparer(GuiGraphicsExtractor g, int x, int y, int w, int h, int rx, int rw) {
		int mi = x + w / 2, m = p(20), n = w - 2 * m, r = p(18), k = rw - 2 * r, bx = rx + r, by = y + h - p(68), rm = rx + rw / 2;
		Usee u = abimee();
		if (u == null) {
			lueur(g, "halo", mi, y + p(190), 380, 0x407BE39A);
			signe(g, "coche", mi, y + p(190), 34, VERT);
			centre(g, de("toutbon"), GRAND, mi, y + p(300), CLAIR);
			centre(g, de("toutbon2"), Suivi.BUT, mi, y + p(338), DOUX);
			lignes(g, de("plususee"), Suivi.FIN, bx, y + p(40), k, p(25), 3, DOUX, false);
			bouton(g, de("rienareparer"), null, bx, by, k, p(50), 2, false);
			return;
		}
		int n1 = u.etat(), n2 = u.apres >= u.usure ? 100 : u.fin(), c = couleur(n1);
		boolean peut = u.apres < u.usure, entier = u.apres == 0;
		lueur(g, "halo", mi, y + p(118), 340, 0x60FFB25E);
		u.v.dessiner(g, mi, y + p(118), 176);
		titre(g, u.nom, mi, y + p(234), n, CLAIR);
		centre(g, de(n1 < 25 ? "casse" : n1 < 60 ? "abimee" : "usee"), Suivi.FIN, mi, y + p(264), c);
		passage(g, n1 + " %", n2 + " %", mi, y + p(306), c, VERT);
		barre(g, x + m, y + p(340), n, p(14), n1 / 100.0, c);
		partie(g, de("sonetat"), x + m, y + p(388), n);
		compare(g, de("solidite"), argent(u.max - u.usure), argent(peut ? u.max - u.apres : u.max), x + m, y + p(424), n);
		filet(g, x + m, y + p(443), n);
		compare(g, de("gardes"), "", null, x + m, y + p(462), n);
		droite(g, de("gardes2"), Suivi.GRAS, x + w - m, y + p(462), VERT);

		Matiere ma = matieres.get(u.m);
		int z = y + r;
		bandeau(g, bx, z, k, p(74), VERT);
		String s = de("sure");
		int l = large(s, Suivi.GRAS) + p(28), a = rm - l / 2;
		signe(g, "coche", a + p(9), z + p(24), 18, VERT);
		texte(g, s, Suivi.GRAS, a + p(28), z + p(24), VERT);
		centre(g, de(peut && !entier ? "unpeumieux" : "commeneuve"), Suivi.FIN, rm, z + p(52), DOUX);
		partie(g, de("faut"), bx, z += p(102), k);
		besoin(g, ma.v, ma.nom, u.cout, ma.a, bx, z += p(22), k);
		String non = mot();
		lignes(g, non != null ? non : peut && !entier ? de("enpartie") : de("plususee"), Suivi.FIN, bx, z + p(92), k, p(25), 3, non != null ? REFUS : DOUX, false);
		if (usees.size() > 1) {
			filet(g, bx, by - p(132), k);
			texte(g, de("toutdun"), Suivi.BUT, bx, by - p(108), CLAIR);
			int q = bx, vus = 0;
			for (Matiere t : matieres) {
				String v = argent(t.total);
				if (q + p(34) + large(v, Suivi.GRAS) > bx + k - p(150)) break;
				t.v.dessiner(g, q + p(14), by - p(76), 28);
				q += p(34) + texte(g, v, Suivi.GRAS, q + p(34), by - p(76), t.a >= t.total ? ORCLAIR : REFUS) + p(16);
				vus++;
			}
			if (vus < matieres.size()) texte(g, "…", Suivi.GRAS, q - p(6), by - p(76), DOUX);
			boolean dessus = zone("tout", bx + k - p(140), by - p(94), p(140), p(36), this::toutReparer), oui = toutPossible();
			bouton(g, de("toutreparer"), null, bx + k - p(140), by - p(94), p(140), p(36), oui && !occupe() ? 0 : 2, dessus && oui);
		}
		boolean dessus = zone("principal", bx, by, k, p(50), this::reparer);
		bouton(g, peut ? entier ? de("reparer" + u.genre) : de("reparerunpeu") : de("manque.matiere"), null, bx, by, k, p(50), peut && !occupe() ? 1 : 2, dessus && peut);
	}
}
