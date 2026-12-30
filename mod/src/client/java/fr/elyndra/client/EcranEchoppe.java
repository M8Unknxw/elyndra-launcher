package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Les échoppes des joueurs : acheter chez quelqu'un, tenir la sienne, louer une place, sa liste et sa réserve. Serveur : ElyndraPNJ, EchoppeMod. */
final class EcranEchoppe extends EcranEtal {
	private static final int ACHAT = 0, MIENNE = 1, LOUER = 2, LISTE = 3, VUES = 6;
	private static final String[] PAGES = { "achat", "mienne", "louer", "liste" };
	/** i : son numéro, nombre : dans la réserve ; place : où est l'échoppe. fin -1 : à lui, sinon le temps qu'il reste. */
	private record Rangee(int i, boolean reserve, Objet o, long nombre, String place, long prix, int lot, boolean ouverte, long fin) {}

	private int page = -1, lot = 1, lotMax = 64, pile = 64, haut, place;
	private long stock, prix = 1, prixMax = 1_000_000, fin = -1, recu, loyer, duree;
	private boolean ouverte, retour;
	private double taxe;
	private String qui = "";
	private Objet objet = Objet.RIEN;
	private Set<Integer> refuses = Set.of();
	private List<Rangee> rangees = List.of();
	/** Ce que le vendeur règle, tant qu'il ne l'a pas confirmé. */
	private long sonPrix = 1;
	private int sonLot = 1;
	private boolean ecrit;
	/** Une action qui demande « certain ? », et depuis quand. */
	private String sur = "";
	private long surA;

	EcranEchoppe(JsonObject d) { super("echoppe", d); lire(d); }

	private static String de(String cle, Object... a) { return tr("echoppe." + cle, a); }

	@Override
	void lire(JsonObject d) {
		int pg = List.of(PAGES).indexOf(mot(d, "page", 20)), j = nombre(d, "jeton", 0, Integer.MAX_VALUE);
		if (pg < 0) throw new IllegalStateException("page");
		double b = montant(d, "bourse"), tx = d.has("taxe") ? montant(d, "taxe") : 0;
		long st = 0, pr = 1, pm = 1_000_000, fi = -1, lo = d.has("loyer") ? somme(d, "loyer") : 0, du = d.has("duree") ? somme(d, "duree") : 0;
		int lt = 1, lm = 64, pi = 64, pl = 0;
		boolean ou = false;
		Objet o = Objet.RIEN;
		Set<Integer> non = new HashSet<>();
		List<Rangee> l = new ArrayList<>();
		if (pg == ACHAT || pg == MIENNE) {
			st = somme(d, "stock"); pr = somme(d, "prix"); lt = nombre(d, "lot", 1, 99); ou = oui(d, "ouverte");
			if (d.has("fin")) fi = somme(d, "fin");
			if (d.has("objet")) o = objet(d.getAsJsonObject("objet"));
			pl = nombre(d, "place", 0, 99999, 0); lm = nombre(d, "lotmax", 1, 99, 64); pi = nombre(d, "pile", 1, 99, 64);
			if (d.has("prixmax")) pm = Math.max(1, somme(d, "prixmax"));
			for (JsonElement x : liste(d, "non", 36)) non.add(x.getAsInt());
		} else if (pg == LISTE) {
			for (JsonElement x : liste(d, "reserve", 200)) { JsonObject q = x.getAsJsonObject(); l.add(new Rangee(nombre(q, "i", 0, 999), true, objet(q), somme(q, "n"), "", 0, 1, false, -1)); }
			for (JsonElement x : liste(d, "echoppes", 200)) { JsonObject q = x.getAsJsonObject(); l.add(new Rangee(nombre(q, "i", 0, 999), false, q.has("v") ? objet(q) : Objet.RIEN, somme(q, "stock"), mot(q, "place", 60), somme(q, "prix"), nombre(q, "lot", 1, 99), oui(q, "ouverte"), q.has("fin") ? somme(q, "fin") : -1)); }
		}
		String q = mot(d, "qui", 40), f = mot(d, "fait", 20);
		boolean re = oui(d, "retour"), change = pg != page, autre = change || !o.nom().equals(objet.nom()) || pr != prix || lt != lot;
		int achete = n * lot;
		String nom = objet.nom();
		page = pg; jeton = j; bourse = b; taxe = tx; stock = st; prix = pr; prixMax = pm; fin = fi; loyer = lo; duree = du; lot = lt; lotMax = lm; pile = pi; place = pl; ouverte = ou; objet = o; refuses = non; rangees = l; qui = q; retour = re;
		recu = Echange.maintenant(); sur = "";
		libre();
		if (change) { neuve(); taire(); haut = 0; quantite(1); }
		if (autre) { sonPrix = prix; sonLot = Math.min(lot, lotMax); ecrit = false; if (page == ACHAT) quantite(1); }
		sonLot = Math.min(sonLot, lotMax);
		haut = Math.clamp(haut, 0, Math.max(0, rangees.size() - VUES));
		switch (f) {
			case "achete" -> { reussi(tr("marchand.achete", achete, nom)); quantite(1); }
			case "vente" -> reussi(de("fait.vente"));
			case "loue" -> reussi(de("fait.loue"));
			default -> {}
		}
	}

	/** En lots. */
	@Override
	int plus() {
		if (page != ACHAT || !ouverte || objet.vide()) return 0;
		return (int) Math.min(2304, Math.min(Math.min(stock / lot, place), Math.floor((bourse + 1e-9) / Math.max(1, prix))));
	}

	// ------------------------------------------------------------------ gestes

	/** Vrai au deuxième clic, pas trop vite après le premier. */
	private boolean certain(String quoi) {
		long t = Echange.maintenant();
		if (!sur.equals(quoi)) { sur = quoi; surA = t; taire(); Echange.clic(1.1F); return false; }
		return t - surA >= 500;
	}
	private void acheter() { if (plus() < n) non(); else envoyer("acheter", "n", n); }
	private void louer() { if (bourse + 1e-9 < loyer) non(); else if (certain("louer")) envoyer("louer"); }
	private void rendre() { if (fin < 0 && stock > 0) { non(); dire(de("dabord"), false); } else if (certain("rendre")) envoyer("rendre"); }
	private void deposer(int s, boolean tout) {
		if (refuses.contains(s)) { non(); if (stock > 0) dire(de("unseul"), false); else envoyer("deposer", "s", s, "tout", 0); return; }
		envoyer("deposer", "s", s, "tout", tout ? 1 : 0);
	}
	private boolean change() { return sonPrix != prix || sonLot != lot; }
	private void vente() {
		if (objet.vide() || stock < sonLot || sonPrix < 1 || sonPrix > prixMax) { non(); return; }
		ecrit = false;
		envoyer("vente", "prix", sonPrix, "lot", sonLot);
	}
	private void regler(long v) { long a = sonPrix; sonPrix = Math.clamp(v, 1, prixMax); if (a == sonPrix) non(); else Echange.clic(1.1F); }
	private void reglerLot(int v) { int a = sonLot; sonLot = Math.clamp(v, 1, lotMax); if (a == sonLot) non(); else Echange.clic(1.1F); }
	private long pas() { return minecraft.hasShiftDown() ? 100 : sonPrix >= 1000 ? 50 : sonPrix >= 100 ? 10 : 1; }
	private void finEcrire() { if (!ecrit) return; ecrit = false; sonPrix = Math.clamp(sonPrix, 1, prixMax); }

	@Override protected boolean ecrit() { return ecrit; }
	@Override boolean ailleurs() { finEcrire(); return true; }
	@Override public boolean charTyped(CharacterEvent c) { if (!ecrit) return super.charTyped(c); if (c.codepoint() >= '0' && c.codepoint() <= '9') sonPrix = Echange.chiffre(sonPrix, c.codepoint() - '0'); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (ecrit) {
			if (c == GLFW.GLFW_KEY_ESCAPE || c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) finEcrire();
			else if (c == GLFW.GLFW_KEY_BACKSPACE || c == GLFW.GLFW_KEY_DELETE) sonPrix = Echange.ecrire(sonPrix, c);
			return true;
		}
		return super.keyPressed(k);
	}
	private int px, py, pw, lx, ly;
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v == 0 || moletteQuantite(v)) return true;
		int d = v > 0 ? 1 : -1;
		if (page == LISTE) haut = Math.clamp(haut - d, 0, Math.max(0, rangees.size() - VUES));
		else if (page == MIENNE && !ecrit) { if (dessus(px, py, pw, p(44))) regler(sonPrix + d * pas()); else if (dessus(lx, ly, pw, p(44))) reglerLot(sonLot + d); }
		return true;
	}

	// ------------------------------------------------------------------ dessin

	@Override
	void page(GuiGraphicsExtractor g, int le, int he) {
		sansQuantite();
		switch (page) { case ACHAT -> achat(g, le, he); case MIENNE -> mienne(g, le, he); case LOUER -> location(g, le, he); default -> liste(g, le, he); }
	}
	private static String prixLot(long prix, int lot) { return lot > 1 ? de("leslot", pieces(prix), lot) : pieces(prix); }
	private long reste() { return Math.max(0, fin - (Echange.maintenant() - recu)); }

	private void achat(GuiGraphicsExtractor g, int le, int he) {
		int w = p(800), h = p(590), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		fenetre(g, x, y, w, h, OR);
		entete(g, "sac", de("de", qui), x, y, w, true);
		int cy = y + p(66), ch = h - p(66) - m, c = p(336), a = w - 2 * m - c - p(14), ax = x + m, rx = ax + a + p(14), mi = ax + a / 2, bx = rx + p(18), k = c - p(36), by = cy + ch - p(68);
		panneau(g, ax, cy, a, ch, FIN);
		panneau(g, rx, cy, c, ch, FIN);
		boolean rien = objet.vide() || !ouverte;
		lueur(g, "halo", mi, cy + p(120), 340, rien ? 0x305B8FB8 : 0x60FFD98A);
		if (rien) {
			signe(g, ouverte || objet.vide() && stock > 0 ? "attente" : "sablier", mi, cy + p(120), 34, SIGNE);
			centre(g, de("prepare"), GRAND, mi, cy + p(250), CLAIR);
			lignes(g, de("prepare2", qui), Suivi.BUT, ax + p(24), cy + p(292), a - p(48), p(28), 3, DOUX, true);
			nouvelle(g, bx, cy + p(60), k, 4);
			bouton(g, de("rien"), null, bx, by, k, p(50), 2, false);
			return;
		}
		objet.v().dessiner(g, mi, cy + p(120), 176);
		viser(objet, dessus(mi - p(96), cy + p(24), p(192), p(192)));
		int z = cy + p(242);
		List<String> nom = large(objet.nom(), GRAND) <= a - p(30) ? List.of(objet.nom()) : Suivi.couper(objet.nom(), Suivi.GRAS, a - p(30), 2);
		for (String s : nom) { centre(g, s, large(objet.nom(), GRAND) <= a - p(30) ? GRAND : Suivi.GRAS, mi, z, CLAIR); z += p(27); }
		z += p(6);
		int n0 = 4;
		for (String s : objet.description(4)) for (String q : Suivi.couper(s, Suivi.FIN, a - p(40), 2)) if (n0-- > 0) { centre(g, q, Suivi.FIN, mi, z, DOUX); z += p(25); }
		partie(g, de("etal"), ax + p(20), cy + ch - p(106), a - p(40));
		compare(g, de("enstock"), argent(stock), null, ax + p(20), cy + ch - p(70), a - p(40));
		filet(g, ax + p(20), cy + ch - p(51), a - p(40));
		compare(g, de("vendupar"), qui, null, ax + p(20), cy + ch - p(32), a - p(40));

		int u = plus(), tot = n * lot;
		boolean epuise = stock < lot, manque = !epuise && bourse + 1e-9 < prix, ok = u >= n && u > 0;
		texte(g, de("prix"), Suivi.GRAS, bx, cy + p(26), Tera.TITRE);
		sommeGauche(g, prix(prix), SOMME, bx + p(4), cy + p(76), ORCLAIR);
		if (lot > 1) texte(g, de("pour", lot), Suivi.BUT, bx + p(48) + large(prix(prix), SOMME), cy + p(82), DOUX);
		if (!nouvelle(g, bx, cy + p(136), k, 4) && epuise) lignes(g, de("epuise2"), Suivi.FIN, bx, cy + p(136), k, p(25), 3, DOUX, true);
		if (lot > 1) texte(g, de("combienlots", lot), Suivi.FIN, bx, by - p(166), DOUX); else texte(g, de("combien"), Suivi.FIN, bx, by - p(166), DOUX);
		quantite(g, bx, by - p(144), k);
		total(g, tr("marchand.total"), tr("marchand.tuas", prix(bourse)), (double) prix * n, !manque, bx, by - p(82), k);
		boolean dessus = zone("principal", bx, by, k, p(50), this::acheter);
		String t = epuise ? de("epuise") : ok ? tot > 1 ? tr("marchand.achetern", argent(tot)) : tr("marchand.acheter") : manque ? tr("marchand.manque", pieces(prix - bourse)) : tr("marchand.sacplein");
		bouton(g, court(t, Suivi.GRAS, k - p(20)), null, bx, by, k, p(50), ok && !occupe() ? 1 : 2, dessus && ok);
	}

	private void mienne(GuiGraphicsExtractor g, int le, int he) {
		int w = p(1060), h = p(660), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(24)), m = p(20), pas = p(58);
		fenetre(g, x, y, w, h, ouverte ? VERT : OR);
		entete(g, "sac", de(fin >= 0 ? "maplace" : "mienne"), x, y, w, true);
		int cy = y + p(66), ch = h - p(66) - m, a = 9 * pas + p(28), ah = p(38) + 4 * pas + p(20), ax = x + m, rx = ax + a + p(14), c = x + w - m - rx;
		panneau(g, ax, cy, a, ah, FIN);
		texte(g, de("tonsac"), Suivi.GRAS, ax + p(16), cy + p(20), Tera.TITRE);
		droite(g, de("aidesac"), Suivi.LETTRE, ax + a - p(16), cy + p(20), PALE);
		for (int i = 0; i < 36; i++) {
			int s = i < 27 ? i + 9 : i - 27, qx = ax + p(14) + i % 9 * pas, qy = cy + p(38) + i / 9 * pas + (i >= 27 ? p(8) : 0), q = pas - p(4);
			ItemStack it = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(s);
			boolean plein = !it.isEmpty(), non = refuses.contains(s), la = plein && zone("sac." + s, qx, qy, q, q, () -> deposer(s, false), () -> deposer(s, true));
			cellule(g, qx, qy, q, la && !non ? BORD : 0xFF263A50, false);
			if (!plein) continue;
			int t = p(48);
			g.pose().pushMatrix();
			g.pose().translate(qx + (q - t) / 2F, qy + (q - t) / 2F);
			g.pose().scale(t / 16F);
			g.fakeItem(it, 0, 0);
			g.pose().popMatrix();
			g.nextStratum();
			if (non) Suivi.rect(g, qx + Suivi.trait(1), qy + Suivi.trait(1), q - 2 * Suivi.trait(1), q - 2 * Suivi.trait(1), 0xB80A131E);
			else Tera.nombre(g, it.getCount(), qx, qy, q);
			if (la) viser(it);
		}

		int dy = cy + ah + p(14), dh = cy + ch - dy, dx = ax + p(20), dw = a - p(40);
		panneau(g, ax, dy, a, dh, FIN);
		if (fin >= 0) {
			boolean peu = reste() < 6 * 3_600_000L;
			signe(g, "sablier", dx + p(10), dy + p(30), 24, peu ? ORANGE : SIGNE);
			texte(g, de("encore", duree(reste())), Suivi.GRAS, dx + p(32), dy + p(30), peu ? ORANGE : CLAIR);
			boolean la = zone("prolonger", ax + a - p(20) - p(250), dy + p(12), p(250), p(36), this::louer), oui = bourse + 1e-9 >= loyer;
			bouton(g, sur.equals("louer") ? de("certain") : de("prolonger", pieces(loyer)), null, ax + a - p(20) - p(250), dy + p(12), p(250), p(36), oui && !occupe() ? 0 : 2, la && oui);
			filet(g, dx, dy + p(62), dw);
			lignes(g, de("argentseul"), Suivi.FIN, dx, dy + p(84), dw, p(25), 2, DOUX, false);
		} else {
			texte(g, de("comment"), Suivi.GRAS, dx, dy + p(26), Tera.TITRE);
			lignes(g, de("argentseul"), Suivi.FIN, dx, dy + p(58), dw, p(25), 3, DOUX, false);
		}
		int bas = dy + dh - p(54);
		boolean dl = zone("liste", dx, bas, p(210), p(38), () -> envoyer("liste"));
		bouton(g, de("mesechoppes"), null, dx, bas, p(210), p(38), 0, dl);
		lien(g, "rendre", sur.equals("rendre") ? de("certain") : de(fin >= 0 ? "rendre" : "remballer"), ax + a - p(24), bas + p(19), sur.equals("rendre") ? REFUS : DOUX, this::rendre);

		reglages(g, rx, cy, c, ch);
	}

	/** À droite : ce qu'il vend, son prix, et le bouton. */
	private void reglages(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(20), bx = x + m, k = w - 2 * m, by = y + h - p(68);
		panneau(g, x, y, w, h, ouverte ? 0xFF3F8F5C : FIN);
		if (objet.vide() || stock == 0) {
			int mi = x + w / 2;
			lueur(g, "halo", mi, y + p(150), 300, 0x405B8FB8);
			signe(g, "sac", mi, y + p(150), 34, SIGNE);
			centre(g, de("quoi"), GRAND, mi, y + p(256), CLAIR);
			if (!nouvelle(g, bx, y + p(296), k, 3)) lignes(g, de("quoi2"), Suivi.BUT, bx, y + p(296), k, p(28), 3, DOUX, true);
			bouton(g, de("posedabord"), null, bx, by, k, p(50), 2, false);
			return;
		}
		int q = p(84);
		cellule(g, bx, y + p(18), q, 0xFF6B5423, false);
		objet.v().dessiner(g, bx + q / 2, y + p(18) + q / 2, 64);
		viser(objet, dessus(bx, y + p(18), q, q));
		int tx = bx + q + p(16), tw = k - q - p(16);
		List<String> nom = Suivi.couper(objet.nom(), Suivi.GRAS, tw, 2);
		int z = y + p(nom.size() > 1 ? 30 : 38);
		for (String s : nom) { texte(g, s, Suivi.GRAS, tx, z, CLAIR); z += p(24); }
		texte(g, de("endepot", argent(stock)), Suivi.FIN, tx, z + p(4), DOUX);
		etiquette(g, de(ouverte ? "envente" : "pasenvente"), ouverte ? "coche" : "attente", bx + k, y + p(88), ouverte ? VERT : DOUX, ouverte);
		texte(g, de("reprendre"), Suivi.FIN, bx, y + p(128), DOUX);
		int r = bx + large(de("reprendre"), Suivi.FIN) + p(12);
		int l1 = large(de("unepile"), Suivi.BUT) + p(24), l2 = large(de("tout"), Suivi.BUT) + p(24);
		petit(g, "pile", de("unepile"), r, y + p(112), l1, p(32), true, () -> envoyer("retirer", "tout", 0));
		petit(g, "toutreprendre", de("tout"), r + l1 + p(8), y + p(112), l2, p(32), true, () -> envoyer("retirer", "tout", 1));

		partie(g, de("tonprix"), bx, y + p(178), k);
		int c = p(48), e = p(6), hh = p(44), v = k - 2 * c - 2 * e;
		texte(g, de("combienpieces"), Suivi.FIN, bx, y + p(208), DOUX);
		px = bx; py = y + p(226); pw = k;
		petit(g, "prix.moins", "−", bx, py, c, hh, sonPrix > 1, () -> { finEcrire(); regler(sonPrix - pas()); });
		boolean trop = sonPrix > prixMax || sonPrix < 1;
		zone("prix", bx + c + e, py, v, hh, () -> { if (!ecrit) { ecrit = true; Echange.clic(1); } });
		Suivi.rect(g, bx + c + e, py, v, hh, 0xB0060B12);
		cadre(g, bx + c + e, py, v, hh, Suivi.trait(ecrit ? 2 : 1), trop && ecrit ? REFUS : ecrit ? OR : LISERE);
		String s = argent(sonPrix);
		int mi = bx + c + e + v / 2, ls = large(s, GROS);
		Tera.piece(g, mi - ls / 2 - p(6), py + hh / 2, 28);
		texte(g, s, GROS, mi - ls / 2 + p(14), py + hh / 2, trop ? REFUS : ORCLAIR);
		if (ecrit && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, mi + ls / 2 + p(18), py + p(10), Suivi.trait(2), hh - p(20), SIGNE);
		petit(g, "prix.plus", "+", bx + c + v + 2 * e, py, c, hh, sonPrix < prixMax, () -> { finEcrire(); regler(sonPrix + pas()); });
		texte(g, de("combienlot"), Suivi.FIN, bx, y + p(294), DOUX);
		lx = bx; ly = y + p(312);
		petit(g, "lot.moins", "−", bx, ly, c, hh, sonLot > 1, () -> reglerLot(sonLot - 1));
		Suivi.rect(g, bx + c + e, ly, v, hh, 0xB0060B12);
		cadre(g, bx + c + e, ly, v, hh, Suivi.trait(1), LISERE);
		centre(g, String.valueOf(sonLot), GROS, mi, ly + hh / 2, CLAIR);
		petit(g, "lot.plus", "+", bx + c + v + 2 * e, ly, c, hh, sonLot < lotMax, () -> reglerLot(sonLot + 1));

		int ty = y + p(384);
		if (!nouvelle(g, bx, ty, k, 3)) {
			boolean peu = stock < sonLot;
			lignes(g, peu ? de("peu", sonLot) : taxe > 0 ? de("touches", pieces(Math.floor(sonPrix * (1 - taxe) * 100 + 1e-6) / 100), prix(taxe * 100)) : de("touchestout"), Suivi.FIN, bx, ty, k, p(25), 3, peu ? REFUS : DOUX, true);
		}
		boolean peut = stock >= sonLot && !trop;
		if (ouverte && !change()) {
			boolean la = zone("pause", bx, by, k, p(50), () -> envoyer("pause"));
			bouton(g, de("pause"), null, bx, by, k, p(50), occupe() ? 2 : 0, la);
		} else {
			boolean la = zone("vente", bx, by, k, p(50), this::vente);
			bouton(g, court(de(ouverte ? "changer" : "vendre"), Suivi.GRAS, k - p(20)), null, bx, by, k, p(50), peut && !occupe() ? 1 : 2, la && peut);
		}
	}

	private void location(GuiGraphicsExtractor g, int le, int he) {
		int w = p(560), h = p(500), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(24), k = w - 2 * m, bx = x + m, by = y + h - m - p(50);
		fenetre(g, x, y, w, h, OR);
		entete(g, "sac", de("alouer"), x, y, w, true);
		lignes(g, de("alouer2"), Suivi.BUT, bx, y + p(92), k, p(29), 3, CLAIR, false);
		partie(g, de("cequetuloues"), bx, y + p(192), k);
		compare(g, de("duree"), duree(duree), null, bx, y + p(228), k);
		filet(g, bx, y + p(247), k);
		compare(g, de("alafin"), de("alafin2"), null, bx, y + p(266), k);
		if (!nouvelle(g, bx, y + p(312), k, 2)) lignes(g, de("alafin3"), Suivi.FIN, bx, y + p(312), k, p(25), 2, PALE, false);
		boolean ok = bourse + 1e-9 >= loyer;
		total(g, de("loyer"), tr("marchand.tuas", prix(bourse)), loyer, ok, bx, by - p(76), k);
		boolean la = zone("principal", bx, by, k, p(50), this::louer);
		bouton(g, !ok ? tr("marchand.manque", pieces(loyer - bourse)) : sur.equals("louer") ? de("certain") : de("louer"), null, bx, by, k, p(50), ok && !occupe() ? 1 : 2, la && ok);
	}

	private void liste(GuiGraphicsExtractor g, int le, int he) {
		int lignes = Math.clamp(rangees.size(), 3, VUES), w = p(860), h = p(130 + 93 * lignes), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(30)), m = p(20), pas = p(93), k = p(84), rw = w - 2 * m - p(28), rx = x + m + p(14);
		fenetre(g, x, y, w, h, OR);
		int d = entete(g, "sac", de("mesechoppes"), x, y, w, true), cy = y + p(66), ch = h - p(66) - m;
		if (retour) lien(g, "retour", de("retour"), d, y + p(32), SIGNE, () -> envoyer("retour"));
		panneau(g, x + m, cy, w - 2 * m, ch, FIN);
		if (rangees.isEmpty()) {
			signe(g, "sac", x + w / 2, cy + p(90), 34, 0xFF7A6A48);
			centre(g, de("aucune"), GRAND, x + w / 2, cy + p(152), CLAIR);
			lignes(g, de("aucune2"), Suivi.BUT, x + p(80), cy + p(194), w - p(160), p(28), 3, DOUX, true);
			return;
		}
		nouvelle(g, rx, y + h - m - p(16), rw, 1);
		for (int i = 0; i < VUES && haut + i < rangees.size(); i++) {
			Rangee r = rangees.get(haut + i);
			int ry = cy + p(14) + i * pas, bl = p(256), bh = p(40), bx = rx + rw - bl - p(14), by = ry + (k - bh) / 2;
			boolean bouton = r.reserve || r.fin >= 0;
			rang(g, false, false, rx, ry, rw, k);
			cellule(g, rx + p(10), ry + p(12), p(60), r.o.vide() ? 0xFF2B3947 : 0xFF3F627F, false);
			r.o.v().dessiner(g, rx + p(40), ry + p(42), 48);
			viser(r.o, dessus(rx, ry, rw - (bouton ? bl + p(20) : 0), k));
			int tx = rx + p(82), tw = rw - p(96) - (bouton ? bl + p(20) : 0);
			texte(g, court(r.o.vide() ? de("vide") : r.o.nom(), Suivi.GRAS, tw), Suivi.GRAS, tx, ry + k / 2 - p(14), r.o.vide() ? GRIS : CLAIR);
			String s = r.reserve ? de("enreserve", argent(r.nombre)) : (r.fin >= 0 ? de("aumarche", r.place) : de("chezmoi", r.place)) + (r.o.vide() ? "" : ", " + de("detail", argent(r.nombre), prixLot(r.prix, r.lot)));
			texte(g, court(s, Suivi.FIN, tw), Suivi.FIN, tx, ry + k / 2 + p(13), r.reserve ? VIOLET : DOUX);
			if (r.reserve) petit(g, "reprendre." + r.i, de("reprendre2"), bx, by, bl, bh, true, () -> envoyer("reprendre", "i", r.i));
			else if (r.fin >= 0) {
				long reste = Math.max(0, r.fin - (Echange.maintenant() - recu));
				String cle = "louer" + r.i;
				petit(g, "prolonger." + r.i, sur.equals(cle) ? de("certain") : de("prolonger", pieces(loyer)), bx, ry + p(34), bl, bh, bourse + 1e-9 >= loyer, () -> { if (certain(cle)) envoyer("louer", "i", r.i); });
				centre(g, de("encore", duree(reste)), Suivi.LETTRE, bx + bl / 2, ry + p(19), reste < 6 * 3_600_000L ? ORANGE : DOUX);
			}
		}
		defile(g, x + w - m - p(9), cy + p(14), VUES * pas - p(9), haut, VUES, rangees.size());
	}
}
