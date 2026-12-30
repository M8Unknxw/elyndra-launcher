package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Séverin, Maître des glyphes : une pièce, un enchantement (ou un livre à recopier), et ce que ça coûte. Rien n'y rate. Serveur : MaitreEnchanteur, EnchanteurMod. */
final class EcranEnchanteur extends EcranMenu {
	private static final int L = 1240, H = 700, PIECES = 6, LIGNES = 9;
	private static final String[] ROMAIN = { "", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X" };

	/** or 0 : pas de niveau de plus. contre : l'enchantement qui l'empêche. effacer 0 : rien à effacer. */
	private record Ench(String id, String nom, int n, int max, int or, int poussiere, String contre, int effacer) {
		String titre() { return n > 0 ? nom + " " + romain(n) : nom; }
	}
	private record Livre(int l, List<String> noms, int or) {}
	private record Piece(int s, String nom, Apparence v, int niveau, List<Ench> ench, List<Livre> livres) {}

	private int jeton, poussieres, choix = -1, livre = -1, hautP, hautE;
	private long bourse, attente, demandeA;
	private Apparence vpoussiere = Apparence.RIEN;
	private List<Piece> pieces = List.of();
	private String ench = "";
	private boolean sur;

	EcranEnchanteur(JsonObject d) { super("enchanteur", d); lire(d); }

	private static String romain(int n) { return n >= 0 && n < ROMAIN.length ? ROMAIN[n] : String.valueOf(n); }
	/** Le nom d'un enchantement du jeu dans la langue du joueur, sinon celui du serveur. */
	private static String nommer(String id, String nom) {
		if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalStateException("enchantement");
		return Language.getInstance().getOrDefault("enchantment." + id.replace(':', '.').replace('/', '.'), nom);
	}

	@Override
	void lire(JsonObject d) {
		List<Piece> l = new ArrayList<>();
		for (JsonElement x : liste(d, "pieces", 41)) {
			JsonObject o = x.getAsJsonObject();
			List<Ench> e = new ArrayList<>();
			for (JsonElement y : liste(o, "ench", 60)) {
				JsonObject q = y.getAsJsonObject();
				int n = nombre(q, "n", 0, 255);
				String c = mot(q, "contre", 80);
				e.add(new Ench(mot(q, "id", 80), nommer(mot(q, "id", 80), mot(q, "nom", 80)), n, nombre(q, "max", n, 255), nombre(q, "or", 0, 99999999, 0), nombre(q, "poussiere", 0, 9999, 0), c.isEmpty() ? "" : nommer(c, mot(q, "cnom", 80)), nombre(q, "effacer", 0, 99999999, 0)));
			}
			e.sort(java.util.Comparator.comparingInt((Ench q) -> q.n > 0 ? 0 : q.or > 0 ? 1 : 2));
			List<Livre> b = new ArrayList<>();
			for (JsonElement y : liste(o, "livres", 36)) {
				JsonObject q = y.getAsJsonObject();
				List<String> n = new ArrayList<>();
				for (JsonElement z : liste(q, "noms", 40)) { JsonArray t = z.getAsJsonArray(); n.add(nommer(t.get(0).getAsString(), t.get(1).getAsString()) + " " + romain(t.get(2).getAsInt())); }
				if (n.isEmpty()) throw new IllegalStateException("livre");
				b.add(new Livre(nombre(q, "l", 0, 35), n, nombre(q, "or", 0, 99999999)));
			}
			Apparence v = Apparence.lire(o.get("v"));
			String nom = mot(o, "nom", 120);
			l.add(new Piece(nombre(o, "s", 0, 40), nom.isEmpty() ? v.nom() : nom, v, nombre(o, "niveau", 0, 999), e, b));
		}
		int j = nombre(d, "jeton", 0, Integer.MAX_VALUE), po = nombre(d, "poussieres", 0, 99999);
		long bo = somme(d, "bourse");
		Apparence vp = Apparence.lire(d.get("vpoussiere"));
		jeton = j; poussieres = po; bourse = bo; vpoussiere = vp; pieces = l; attente = 0; sur = false;
		if (piece() == null) { choix = pieces.isEmpty() ? -1 : pieces.get(0).s; ench = ""; livre = -1; hautE = 0; }
		if (voulu() == null) ench = "";
		if (lu() == null) livre = -1;
		borner();
	}

	private @Nullable Piece piece() { for (Piece p : pieces) if (p.s == choix) return p; return null; }
	private @Nullable Ench voulu() { Piece p = piece(); if (p != null) for (Ench e : p.ench) if (e.id.equals(ench)) return e; return null; }
	private @Nullable Livre lu() { Piece p = piece(); if (p != null) for (Livre x : p.livres) if (x.l == livre) return x; return null; }
	private void borner() { Piece p = piece(); hautP = Math.clamp(hautP, 0, Math.max(0, pieces.size() - PIECES)); hautE = Math.clamp(hautE, 0, p == null ? 0 : Math.max(0, p.ench.size() + p.livres.size() - LIGNES)); }

	// ------------------------------------------------------------------ gestes

	private void prendre(int s) { if (s == choix) return; choix = s; ench = ""; livre = -1; hautE = 0; sur = false; taire(); Echange.clic(1.1F); }
	private void choisir(String id) { if (id.equals(ench)) return; ench = id; livre = -1; sur = false; taire(); Echange.clic(1.1F); }
	private void ouvrir(int l) { if (l == livre) return; livre = l; ench = ""; sur = false; taire(); Echange.clic(1.1F); }
	private boolean occupe() { return Echange.maintenant() < attente; }
	private void envoyer(String action, String... x) {
		if (occupe()) return;
		String[] y = java.util.Arrays.copyOf(x, x.length + 4);
		y[x.length] = "s"; y[x.length + 1] = String.valueOf(choix); y[x.length + 2] = "j"; y[x.length + 3] = String.valueOf(jeton);
		if (demander(action, y)) { attente = Echange.maintenant() + 1500; Echange.clic(1.2F); }
	}
	private void eveiller() { Ench e = voulu(); if (e == null || e.or <= 0 || bourse < e.or || poussieres < e.poussiere) Echange.clic(.6F); else envoyer("eveiller", "e", e.id); }
	private void effacer() {
		Ench e = voulu();
		if (e == null || e.effacer <= 0 || bourse < e.effacer) { Echange.clic(.6F); return; }
		long t = Echange.maintenant();
		if (!sur) { sur = true; demandeA = t; Echange.clic(1.1F); return; }
		if (t - demandeA < 500) return;                                                                  // un double clic n'efface rien
		envoyer("effacer", "e", e.id);
	}
	private void lireLivre() { Livre x = lu(); if (x == null || bourse < x.or) Echange.clic(.6F); else envoyer("lire", "l", String.valueOf(x.l)); }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (pas != 0 && !pieces.isEmpty()) { int i = Math.floorMod(pieces.indexOf(piece()) + pas, pieces.size()); prendre(pieces.get(i).s); hautP = Math.clamp(hautP, Math.max(0, i - PIECES + 1), i); return true; }
		return super.keyPressed(k);
	}
	private int listeX, listeW;
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0) { int d = v > 0 ? -1 : 1; if (mx >= listeX && mx < listeX + listeW) hautP += d; else hautE += d; borner(); } return true; }

	// ------------------------------------------------------------------ dessin

	private static String de(String cle, Object... a) { return tr("enchanteur." + cle, a); }
	private static String effet(String id) { String k = "elyndra.menu.enchanteur.e." + id.substring(id.indexOf(':') + 1); return Language.getInstance().has(k) ? Language.getInstance().getOrDefault(k) : ""; }

	/** Ce que ce niveau donne, en chiffres : [quoi, combien] ; nul quand un chiffre ne dirait rien. */
	private static String @Nullable [] chiffre(String id, int n, boolean armure) {
		if (n <= 0) return null;
		return switch (id) {
			case "minecraft:sharpness" -> new String[] { de("c.degats"), "+ " + demi(n + 1) };
			case "minecraft:power" -> new String[] { de("c.degats"), "+ " + 25 * (n + 1) + " %" };
			case "minecraft:unbreaking" -> armure ? null : new String[] { de("c.usure"), de("c.foismoins", n + 1) };
			case "minecraft:protection" -> new String[] { de("c.recus"), "− " + 4 * n + " %" };
			case "minecraft:fire_protection", "minecraft:blast_protection", "minecraft:projectile_protection" -> new String[] { de("c.recus"), "− " + 8 * n + " %" };
			case "minecraft:feather_falling" -> new String[] { de("c.chute"), "− " + 12 * n + " %" };
			default -> null;
		};
	}
	private static String demi(int n) { return n / 2 + (n % 2 == 0 ? "" : tr("forge.virgule") + "5"); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		fenetre(g, x, y, w, h, VIOLET);
		signe(g, "glyphe", x + p(38), y + p(32), 24, VIOLET);
		texte(g, tr("enchanteur"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int d = x + w - p(62);
		bourse(g, d, y + p(32), bourse);
		d -= large(tr("forge.pieces", argent(bourse)), Suivi.GRAS) + p(56);
		String s = de(poussieres > 1 ? "poussieres" : "poussiere", argent(poussieres));
		droite(g, s, Suivi.GRAS, d, y + p(32), CIEL);
		vpoussiere.dessiner(g, d - large(s, Suivi.GRAS) - p(20), y + p(32), 28);

		int a = p(340), c = p(336), b = w - 2 * m - a - c - 2 * p(14), cy = y + p(66), ch = h - p(66) - m, bx = x + m + a + p(14), rx = bx + b + p(14);
		listeX = x + m; listeW = a;
		panneau(g, x + m, cy, a, ch, FIN);
		panneau(g, bx, cy, b, ch, FIN);
		panneau(g, rx, cy, c, ch, FIN);
		texte(g, de("choisispiece"), Suivi.GRAS, x + m + p(16), cy + p(23), Tera.TITRE);
		for (int i = 0; i < PIECES && hautP + i < pieces.size(); i++) {
			Piece q = pieces.get(hautP + i);
			int rxx = x + m + p(14), ry = cy + p(46) + i * p(93), rw = a - p(28), rh = p(84);
			String sous = q.ench.stream().filter(e -> e.n > 0).map(Ench::titre).reduce((u, v) -> u + ", " + v).orElse("");
			rangee(g, q.v, q.nom, sous.isEmpty() ? de("rien") : sous, sous.isEmpty() ? PALE : VIOLET, null, 0, q.s == choix, zone("piece." + q.s, rxx, ry, rw, rh, () -> prendre(q.s)), rxx, ry, rw, rh);
		}
		defile(g, x + m + a - p(9), cy + p(46), p(93) * PIECES - p(9), hautP, PIECES, pieces.size());
		Piece q = piece();
		if (q == null) {
			signe(g, "glyphe", bx + b / 2, cy + p(180), 34, 0xFF6E5A9C);
			centre(g, de("vide"), GRAND, bx + b / 2, cy + p(260), CLAIR);
			lignes(g, de("vide2"), Suivi.BUT, bx + p(30), cy + p(300), b - p(60), p(28), 2, DOUX, true);
			return;
		}
		enchantements(g, q, bx, cy, b, ch);
		fiche(g, q, rx, cy, c, ch);
	}

	private void enchantements(GuiGraphicsExtractor g, Piece q, int x, int y, int w, int h) {
		texte(g, de("choisis"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		droite(g, de("prixsuivant"), Suivi.LETTRE, x + w - p(16), y + p(23), PALE);
		int rh = p(58), pas = p(62), rw = w - p(28), ax = x + p(14), tout = q.ench.size() + q.livres.size();
		for (int i = 0; i < LIGNES && hautE + i < tout; i++) {
			int k = hautE + i, ry = y + p(46) + i * pas;
			if (k < q.ench.size()) { Ench e = q.ench.get(k); enchantement(g, e, zone("ench." + e.id, ax, ry, rw, rh, () -> choisir(e.id)), ax, ry, rw, rh); }
			else {
				Livre v = q.livres.get(k - q.ench.size());
				boolean la = v.l == livre, dessus = zone("livre." + v.l, ax, ry, rw, rh, () -> ouvrir(v.l));
				if (la || dessus) rang(g, la, dessus, ax, ry, rw, rh); else filet(g, ax, ry, rw);
				signe(g, "livre", ax + p(22), ry + rh / 2, 24, VIOLET);
				int n = rw - p(46) - p(100);
				texte(g, court(de("livre", String.join(", ", v.noms)), Suivi.GRAS, n), Suivi.GRAS, ax + p(46), ry + p(19), CLAIR);
				texte(g, de("disparait"), Suivi.FIN, ax + p(46), ry + p(41), PALE);
				prix(g, argent(v.or), null, ax + rw - p(12), ry + rh / 2);
			}
		}
		defile(g, x + w - p(9), y + p(46), pas * LIGNES - p(4), hautE, LIGNES, tout);
	}
	private void prix(GuiGraphicsExtractor g, String pieces, @Nullable String poussiere, int droite, int milieu) {
		if (poussiere != null) { droite(g, poussiere, Suivi.GRAS, droite, milieu, CIEL); vpoussiere.dessiner(g, droite - p(28), milieu, 28); droite -= p(58); }
		droite(g, pieces, Suivi.GRAS, droite, milieu, ORCLAIR);
		Tera.piece(g, droite - large(pieces, Suivi.GRAS) - p(18), milieu, 28);
	}
	private void enchantement(GuiGraphicsExtractor g, Ench e, boolean dessus, int x, int y, int w, int h) {
		boolean ici = e.id.equals(ench), non = e.or <= 0 && e.n == 0;
		if (ici) rang(g, true, false, x, y, w, h);
		else { Suivi.rect(g, x, y, w, h, non ? 0x40060B12 : 0x90060B12); if (dessus) Suivi.rect(g, x, y, w, h, 0x12FFFFFF); cadre(g, x, y, w, h, Suivi.trait(1), dessus ? BORD : non ? 0xFF182838 : FIN); }
		int libre = w - p(28) - p(130), l = texte(g, court(e.titre(), Suivi.GRAS, libre), Suivi.GRAS, x + p(14), y + p(19), non ? GRIS : e.n > 0 ? VIOLET : CLAIR);
		String sous = !e.contre.isEmpty() ? de("pasavec", e.contre) : effet(e.id);
		texte(g, court(sous, Suivi.FIN, libre + (non ? p(90) : 0)), Suivi.FIN, x + p(14), y + p(41), non ? 0xFF66727E : DOUX);
		if (non) { signe(g, "cadenas", x + w - p(22), y + h / 2, 18, 0xFF5A6875); return; }
		for (int i = 0; i < e.max && e.max <= 6; i++) { int c = p(9), cx = x + p(14) + l + p(14) + i * p(14), cy = y + p(20) - c / 2; if (i < e.n) Suivi.rect(g, cx, cy, c, c, VIOLET); else cadre(g, cx, cy, c, c, Suivi.trait(1), 0xFF5F6F9A); }
		if (e.or > 0) prix(g, argent(e.or), String.valueOf(e.poussiere), x + w - p(12), y + h / 2); else droite(g, de("auplushaut"), Suivi.FIN, x + w - p(12), y + h / 2, VERT);
	}

	private void fiche(GuiGraphicsExtractor g, Piece q, int x, int y, int w, int h) {
		int mi = x + w / 2, m = p(18), n = w - 2 * m, bx = x + m, by = y + h - p(68);
		Ench e = voulu();
		Livre v = lu();
		String non = mot();
		lueur(g, "halo", mi, y + p(76), 250, 0x80A98BFF);
		q.v.dessiner(g, mi, y + p(76), 112);
		if (e == null && v == null) {
			titre(g, q.nom, mi, y + p(158), n, CLAIR);
			centre(g, tr("forge.niveaupiece", q.niveau), Suivi.FIN, mi, y + p(188), DOUX);
			partie(g, de("deja"), bx, y + p(230), n);
			List<Ench> l = q.ench.stream().filter(z -> z.n > 0).toList();
			if (l.isEmpty()) texte(g, de("rien"), Suivi.BUT, bx, y + p(264), PALE);
			for (int i = 0; i < l.size() && i < 3; i++) {
				String[] c = chiffre(l.get(i).id, l.get(i).n, q.v.armure());
				if (i > 0) filet(g, bx, y + p(245) + i * p(38), n);
				boolean plus = i == 2 && l.size() > 3;
				compare(g, plus ? de("autres", l.size() - 2) : l.get(i).titre(), plus || c == null ? "" : l.get(i).id.equals("minecraft:sharpness") ? de("c.degat", c[1]) : l.get(i).id.equals("minecraft:unbreaking") ? de("c.sefois", l.get(i).n + 1) : c[1], null, bx, y + p(264) + i * p(38), n);
			}
			int z = y + p(350) + (l.size() > 2 ? p(38) : 0);
			partie(g, de("oupoussiere"), bx, z, n);
			lignes(g, de("oupoussiere2"), Suivi.FIN, bx, z + p(32), n, p(25), 3, DOUX, false);
			if (non != null) lignes(g, non, Suivi.FIN, bx, by - p(44), n, p(25), 2, REFUS, false);
			bouton(g, de("choisis"), null, bx, by, n, p(50), 2, false);
			return;
		}
		if (v != null) {
			titre(g, de("lirelivre"), mi, y + p(162), n, CLAIR);
			partie(g, de("recopie"), bx, y + p(206), n);
			int z = y + p(238);
			for (int i = 0; i < v.noms.size() && i < 3; i++, z += p(28)) texte(g, court(i == 2 && v.noms.size() > 3 ? de("autres", v.noms.size() - 2) : v.noms.get(i), Suivi.GRAS, n), Suivi.GRAS, bx, z, VIOLET);
			surete(g, bx, y + p(326), n);
			partie(g, tr("forge.faut"), bx, y + p(362), n);
			besoin(g, null, tr("forge.lespieces"), v.or, bourse, bx, y + p(384), n);
			lignes(g, non != null ? non : de("disparait2"), Suivi.FIN, bx, y + p(470), n, p(25), 1, non != null ? REFUS : DOUX, false);
			boolean ok = bourse >= v.or, dessus = zone("principal", bx, by, n, p(50), this::lireLivre);
			bouton(g, ok ? de("lire") : tr("forge.manque.pieces"), null, bx, by, n, p(50), ok && !occupe() ? 1 : 2, dessus && ok);
			return;
		}
		boolean suite = e.or > 0;
		if (suite && e.n > 0) {
			String t = e.titre(), b = romain(e.n + 1);
			int police = large(t, GRAND) + large(b, GRAND) + p(52) <= n ? GRAND : Suivi.GRAS;
			t = court(t, police, n - large(b, police) - p(52));
			int la = large(t, police), tx = mi - (la + large(b, police) + p(52)) / 2;
			texte(g, t, police, tx, y + p(162), CLAIR);
			signe(g, "vers", tx + la + p(26), y + p(164), 24, SIGNE);
			texte(g, b, police, tx + la + p(52), y + p(162), VIOLET);
		} else titre(g, suite ? e.nom + " " + romain(1) : e.titre(), mi, y + p(162), n, suite ? VIOLET : CLAIR);
		String[] a = chiffre(e.id, e.n, q.v.armure()), b = chiffre(e.id, e.n + 1, q.v.armure());
		if (suite && b != null) compare(g, b[0], a == null ? b[1] : a[1], a == null ? null : b[1], bx, y + p(212), n);
		else if (!suite && a != null) compare(g, a[0], a[1], null, bx, y + p(212), n);
		else lignes(g, effet(e.id), Suivi.BUT, bx, y + p(212), n, p(26), 1, DOUX, true);
		filet(g, bx, y + p(233), n);
		boolean ok = suite && bourse >= e.or && poussieres >= e.poussiere;
		if (suite) {
			surete(g, bx, y + p(254), n);
			partie(g, tr("forge.faut"), bx, y + p(302), n);
			besoin(g, null, tr("forge.lespieces"), e.or, bourse, bx, y + p(324), n);
			besoin(g, vpoussiere, de("poussierenom"), e.poussiere, poussieres, bx, y + p(394), n);
		} else if (!e.contre.isEmpty()) lignes(g, de("contre2", e.nom, e.contre), Suivi.FIN, bx, y + p(262), n, p(25), 4, DOUX, false);
		else lignes(g, de("auplushaut2"), Suivi.FIN, bx, y + p(262), n, p(25), 3, VERT, false);
		boolean effacable = e.effacer > 0;
		if (non != null) lignes(g, non, Suivi.FIN, bx, y + p(476), n, p(25), 1, REFUS, false);
		else if (suite && poussieres < e.poussiere && !sur && !effacable) lignes(g, de("oupoussiere2"), Suivi.FIN, bx, y + p(484), n, p(25), 2, DOUX, false);
		if (effacable) {
			String s = court(sur ? de("sur") : de("effacer", e.nom, argent(e.effacer)), Suivi.FIN, n);
			boolean dessus = zone("effacer", bx, by - p(44), n, p(30), this::effacer);
			centre(g, s, Suivi.FIN, mi, by - p(30), sur ? REFUS : bourse < e.effacer ? GRIS : dessus ? CLAIR : SIGNE);
		}
		boolean dessus = zone("principal", bx, by, n, p(50), this::eveiller);
		int manque = e.poussiere - poussieres;
		String t = !suite ? e.contre.isEmpty() ? de("auplushaut") : de("pasavec", e.contre) : ok ? e.n == 0 ? de("ajouter", e.nom) : de("passer", e.nom + " " + romain(e.n + 1)) : manque > 0 ? de(manque > 1 ? "manques" : "manque", manque) : tr("forge.manque.pieces");
		bouton(g, court(t, ok ? Suivi.GRAS : Suivi.BUT, n - p(20)), null, bx, by, n, p(50), ok && !occupe() ? 1 : 2, dessus && ok);
	}
	private static void surete(GuiGraphicsExtractor g, int x, int milieu, int w) {
		signe(g, "coche", x + p(10), milieu, 18, VERT);
		texte(g, court(de("sure"), Suivi.BUT, w - p(28)), Suivi.BUT, x + p(28), milieu, VERT);
	}
}
