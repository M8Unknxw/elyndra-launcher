package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Ce que contient chaque coffre à clé, et les vraies chances, écrites par le serveur (ElyndraCore, CoffresMod). On regarde, on change de coffre ; rien ne s'achète et rien ne s'ouvre ici. */
final class EcranCoffre extends EcranMenu {
	private static final int L = 1240, H = 700, GAUCHE = 226, MILIEU = 344, RANG = 62, TITRE = 40;

	private record Coffre(String id, String nom, int couleur, String corps, String couvercle, int cles) {}
	/** Une ligne de la liste : le titre d'une rareté, ou un lot. */
	private record Ligne(@Nullable Lot lot, Lot groupe, int y) {}

	private List<Coffre> coffres = List.of();
	private String choix = "", retour = "", relief = "";
	private List<String> infos = List.of();
	private List<Lot> lots = List.of();
	private List<Ligne> lignes = List.of();
	private int total, vue;
	private double glisse, glisseVoulu, tour = 24, ouvre;
	private boolean barre, saisi;
	private double prisX;
	private @Nullable CoffreRelief modele;
	private long image, choisiA, touche;

	EcranCoffre(JsonObject d) { super("coffre", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		List<Coffre> c = new ArrayList<>();
		for (JsonElement x : liste(d, "coffres", 12)) { JsonObject o = x.getAsJsonObject(); c.add(new Coffre(cle(o, "id"), mot(o, "nom", 80), 0xFF000000 | nombre(o, "couleur", 0, 0xFFFFFF), Lot.modele(o, "corps"), Lot.modele(o, "couvercle"), nombre(o, "cles", 0, 99999))); }
		String q = cle(d, "choix");
		if (c.stream().noneMatch(x -> x.id.equals(q))) throw new IllegalStateException("choix");
		List<String> i = new ArrayList<>();
		for (JsonElement x : liste(d, "infos", 10)) { String s = x.getAsString(); if (s.length() > 200) throw new IllegalStateException("info"); i.add(s.replace("§", "")); }
		List<Lot> l = new ArrayList<>();
		for (JsonElement x : liste(d, "lots", 300)) l.add(Lot.lire(x.getAsJsonObject()));
		l.sort(Comparator.comparingInt((Lot x) -> -x.rang()));                       // le plus rare d'abord ; dans une rareté, l'ordre du serveur
		String r = mot(d, "retour", 60);
		if (!q.equals(choix)) { glisse = glisseVoulu = 0; choisiA = Echange.maintenant(); }
		coffres = c; choix = q; infos = i; lots = l; retour = r;
		List<Ligne> n = new ArrayList<>();
		int y = 0;
		Lot avant = null;
		for (Lot x : l) {
			if (avant == null || avant.rang() != x.rang()) { n.add(new Ligne(null, x, y)); y += TITRE; }
			n.add(new Ligne(x, x, y));
			y += RANG;
			avant = x;
		}
		lignes = n; total = y;
	}
	private static String cle(JsonObject o, String k) { String s = mot(o, k, 40); if (!s.matches("[a-z0-9_-]+")) throw new IllegalStateException(k); return s; }

	private Coffre la() { for (Coffre c : coffres) if (c.id.equals(choix)) return c; return coffres.get(0); }
	private void voir(String id) { if (!id.equals(choix) && demander("voir", "x", id)) Echange.clic(1.1F); }
	private void defiler(double n) { glisseVoulu = Math.clamp(n, 0, Math.max(0, total - vue)); }

	@Override public boolean mouseScrolled(double x, double y, double h, double v) { defiler(glisseVoulu - v * RANG * 1.5); return true; }
	@Override public boolean mouseReleased(MouseButtonEvent ev) { barre = saisi = false; return super.mouseReleased(ev); }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_DOWN || c == GLFW.GLFW_KEY_UP) { defiler(glisseVoulu + (c == GLFW.GLFW_KEY_DOWN ? RANG : -RANG)); return true; }
		if (c == GLFW.GLFW_KEY_LEFT || c == GLFW.GLFW_KEY_RIGHT) { int i = coffres.indexOf(la()); voir(coffres.get(Math.floorMod(i + (c == GLFW.GLFW_KEY_LEFT ? -1 : 1), coffres.size())).id); return true; }
		return super.keyPressed(k);
	}

	// ------------------------------------------------------------------ dessin

	private static String de(String k, Object... a) { return tr("coffre." + k, a); }
	/** Sur un point entier de l'interface : le jeu ne sait couper un dessin que là. */
	private static int cale(double v) { int e = Polices.echelle(); return (int) Math.round(v / e) * e; }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		long ici = Echange.maintenant();
		double dt = image == 0 ? 16 : Math.min(100, ici - image);
		image = ici;
		Coffre c = la();
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(6), (he - h) / 2 - p(20)), m = p(18), my = y + p(32);
		fenetre(g, x, y, w, h, c.couleur);
		Lot.clef(g, x + p(36), my, 28, ORCLAIR);
		int f = x + p(62);
		f += texte(g, de("titre"), GRAND, f, my, Tera.TITRE);
		signe(g, "croix", x + w - p(30), my, 18, zone("croix", x + w - p(48), my - p(18), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		if (!retour.isEmpty()) { int bw = large(retour, Suivi.BUT) + p(62), bx = x + w - p(62) - bw; bouton(g, retour, "retour", bx, my - p(19), bw, p(38), 3, zone("retour", bx, my - p(19), bw, p(38), () -> { if (demander("retour")) Echange.clic(.9F); })); }

		int cy = y + p(64), ch = h - p(64) - m, gx = x + m, mx0 = gx + p(GAUCHE) + p(12), dx = mx0 + p(MILIEU) + p(12);
		int k = p(10), ph = Math.min(p(108), (ch - k * (coffres.size() - 1)) / Math.max(1, coffres.size()));
		for (int i = 0; i < coffres.size(); i++) onglet(g, coffres.get(i), gx, cy + i * (ph + k), p(GAUCHE), ph);
		coffre(g, c, mx0, cy, p(MILIEU), ch, ici, dt);
		lots(g, dx, cy, x + w - m - dx, ch, dt);
	}

	private void onglet(GuiGraphicsExtractor g, Coffre c, int x, int y, int w, int h) {
		boolean la = c.id.equals(choix), sur = zone("coffre." + c.id, x, y, w, h, () -> voir(c.id));
		g.fillGradient(x, y, x + w, y + h, Suivi.melange(0xFF0B1420, c.couleur, la ? .30 : sur ? .20 : .09), Suivi.melange(0xFF070D15, c.couleur, la ? .12 : .04));
		cadre(g, x, y, w, h, Suivi.trait(la ? 2 : 1), la ? OR : sur ? c.couleur : FIN);
		int cx = x + p(50), mi = y + h / 2;
		EcranFenetre.lueur(g, "halo", cx, mi, p(120), p(110), EcranFenetre.alpha(c.couleur, la ? .5 : sur ? .38 : .2));
		Dessins.objet(g, "elyndra:coffre_" + c.id + "_carte", cx, mi, 74, false);
		int tx = x + p(96), tw = w - p(104);
		List<String> n = Suivi.couper(c.nom, Suivi.BUT, tw, 2);
		int ty = mi - p(n.size() == 2 ? 24 : 12);
		for (String s : n) { texte(g, s, Suivi.BUT, tx, ty, la || sur ? CLAIR : DOUX); ty += p(24); }
		Lot.clef(g, tx + p(8), ty + p(1), 20, c.cles > 0 ? ORCLAIR : 0xFF556475);
		texte(g, c.cles == 0 ? de("aucune") : c.cles == 1 ? de("une") : de("cles", c.cles), Suivi.FIN, tx + p(24), ty + p(1), c.cles > 0 ? ORCLAIR : PALE);
	}

	/** Le coffre en relief : on le fait tourner ; le couvercle s'entrouvre sous la souris. */
	private void coffre(GuiGraphicsExtractor g, Coffre c, int x, int y, int w, int h, long ici, double dt) {
		panneau(g, x, y, w, h, Suivi.melange(c.couleur, 0xFF0E1927, .5));
		int un = Suivi.trait(1), sh = p(300), cx = x + w / 2, sol = y + p(226);
		g.fillGradient(x + un, y + un, x + w - un, y + sh, EcranFenetre.alpha(c.couleur, .20), EcranFenetre.alpha(c.couleur, .02));
		int a = cale(x + un), b = cale(y + un), a1 = cale(x + w - un), b1 = cale(y + sh);
		g.enableScissor(a, b, a1, b1);
		double souffle = .5 + .5 * Math.sin(ici / 1100.0), arrive = Math.clamp((ici - choisiA) / 420.0, 0, 1);
		arrive = 1 - Math.pow(1 - arrive, 3);
		g.pose().pushMatrix();
		g.pose().translate(cx, y + p(146));
		g.pose().rotate((float) (ici % 80000 / 80000.0 * Math.PI * 2));
		EcranFenetre.lueur(g, "rayons", 0, 0, p(520), p(520), EcranFenetre.alpha(c.couleur, .20 + .05 * souffle));
		g.pose().popMatrix();
		EcranFenetre.lueur(g, "halo", cx, y + p(150), p(420), p(300), EcranFenetre.alpha(c.couleur, .34 + .07 * souffle));
		EcranFenetre.lueur(g, "halo", cx, sol + p(4), p(270), p(54), 0xA0000000);
		boolean sur = zone("relief", x, y, w, sh, () -> { saisi = true; prisX = mx; });
		if (saisi) { double q = (mx - prisX) * 220 / w; prisX = mx; tour += q; touche = ici; }
		else if (ici - touche > 2500) { double but = 24 * Math.sin(ici / 2600.0), e = ((but - tour) % 360 + 540) % 360 - 180; tour += e * (1 - Math.exp(-dt / 600)); }
		ouvre += ((sur ? .30 : 0) - ouvre) * (1 - Math.exp(-dt / 140));
		if (!relief.equals(c.id) || modele == null) { modele = CoffreRelief.creer(c.corps, c.couvercle, ""); relief = c.id; }
		if (modele == null) Dessins.objet(g, "elyndra:coffre_" + c.id + "_hub", cx, y + p(150), 170, false);
		else {
			modele.ouvert = ouvre;
			Vitrine3D.poser(g, modele, x, y + p(6), w, sh, tour, 15, p(126) * (.86 + .14 * arrive), 0, arrive * Voile.part());
		}
		g.nextStratum();
		if (ouvre > .02) EcranFenetre.lueur(g, "halo", cx, y + p(124), p(180), p(66), EcranFenetre.alpha(Suivi.melange(c.couleur, 0xFFFFFFFF, .5), ouvre * 1.5));
		g.disableScissor();
		g.fillGradient(x + un, y + sh - p(70), x + w - un, y + sh, 0x00070D15, 0xD0070D15);

		int ty = y + p(280);
		boolean grand = large(c.nom, GRAND) <= w - p(24);
		centre(g, c.nom, grand ? GRAND : Suivi.TITRE, cx, ty, Suivi.melange(c.couleur, 0xFFFFFFFF, .35));
		ty += p(30);
		filet(g, x + p(22), ty, w - p(44));
		ty += p(26);
		int bas = y + h - p(74);
		for (String s : infos) {
			int i = s.indexOf(" : "), n = i < 0 ? 2 : 3;
			if (i < 0) i = s.indexOf(": ");
			String quoi = i < 0 ? s : s.substring(0, i), dit = i < 0 ? "" : s.substring(i + n);
			int police = large(quoi, Suivi.BUT) + large(dit, Suivi.GRAS) + p(14) <= w - p(44) ? Suivi.BUT : Suivi.FIN;
			if (i > 0 && large(quoi, police) + large(dit, Suivi.GRAS) + p(14) <= w - p(44)) {   // « Tes clés : 3 » : à gauche ce que c'est, à droite combien
				texte(g, quoi, police, x + p(22), ty, DOUX);
				droite(g, dit, Suivi.GRAS, x + w - p(22), ty, ORCLAIR);
				ty += p(31);
			} else { for (String q : Suivi.couper(s, Suivi.FIN, w - p(44), 3)) { texte(g, q, Suivi.FIN, x + p(22), ty, DOUX); ty += p(23); } ty += p(8); }
		}
		if (ty > bas) return;                                                          // pas la place : ce que le serveur dit passe d'abord
		filet(g, x + p(22), bas, w - p(44));
		bas += p(24);
		for (String q : Suivi.couper(de("comment"), Suivi.LETTRE, w - p(40), 2)) { centre(g, q, Suivi.LETTRE, cx, bas, PALE); bas += p(22); }
	}

	private void lots(GuiGraphicsExtractor g, int x, int y, int w, int h, double dt) {
		panneau(g, x, y, w, h, FIN);
		texte(g, de("contenu"), Suivi.GRAS, x + p(16), y + p(22), Tera.TITRE);
		droite(g, de("chance"), Suivi.FIN, x + w - p(30), y + p(22), PALE);
		int un = Suivi.trait(1), a = cale(y + p(42)), b = cale(y + h - p(8)), lw = w - p(20);
		vue = (int) ((b - a) * (double) RANG / p(RANG));
		defiler(glisseVoulu);
		glisse += (glisseVoulu - glisse) * (1 - Math.exp(-dt / 60));
		if (Math.abs(glisseVoulu - glisse) < .4) glisse = glisseVoulu;
		g.enableScissor(cale(x), a, cale(x + w), b);
		Lot dessus = null;
		int i = 0;
		for (Ligne l : lignes) {
			int ly = a + (int) Math.round((l.y - glisse) * p(RANG) / RANG), lh = p(l.lot == null ? TITRE : RANG);
			i++;
			if (ly + lh < a || ly > b) continue;
			if (l.lot == null) {
				int c = l.groupe.couleur(), mi = ly + p(24), t = p(9);
				g.pose().pushMatrix(); g.pose().translate(x + p(22), mi); g.pose().rotate((float) (Math.PI / 4)); Suivi.rect(g, -t / 2, -t / 2, t, t, c); g.pose().popMatrix();
				int n = texte(g, l.groupe.rarete(), Suivi.GRAS, x + p(36), mi, c);
				g.fill(x + p(48) + n, mi + p(1), x + lw - p(10), mi + p(1) + un, EcranFenetre.alpha(c, .35));
				continue;
			}
			if (lot(g, l.lot, i, x + p(10), ly, lw - p(14), lh, a, b)) dessus = l.lot;
		}
		g.disableScissor();
		if (glisse > 1) g.fillGradient(x + un, a, x + w - un, a + p(20), 0xE00B1522, 0x000B1522);
		if (glisse < total - vue - 1) g.fillGradient(x + un, b - p(26), x + w - un, b, 0x000B1522, 0xF00B1522);
		if (total > vue) {
			int bx = x + w - p(13), bh = b - a, t = Math.max(p(30), bh * vue / total), ty = a + (int) ((bh - t) * glisse / (total - vue));
			Suivi.rect(g, bx, a, p(5), bh, 0x60060B12);
			boolean sur = zone("barre", bx - p(6), a, p(18), bh, () -> barre = true) || barre;
			Suivi.rect(g, bx, ty, p(5), t, sur ? 0xFFB9CBDB : 0xFF4D6F8E);
			if (barre) { defiler((my() - a - t / 2.0) / (bh - t) * (total - vue)); glisse = glisseVoulu; }
		}
		if (dessus != null) detail(g, dessus, x, w);
	}
	private double my() { return super.my; }

	private boolean lot(GuiGraphicsExtractor g, Lot l, int i, int x, int y, int w, int h, int a, int b) {
		boolean sur = my() >= a && my() < b && dessus(x, y, w, h);
		int c = l.couleur(), q = p(48), qy = y + (h - q) / 2 - p(1), un = Suivi.trait(1);
		if (sur) { g.fillGradient(x, y + p(2), x + w, y + h - p(3), EcranFenetre.alpha(c, .20), EcranFenetre.alpha(c, .05)); Suivi.rect(g, x, y + p(2), Suivi.trait(3), h - p(5), c); }
		else if (i % 2 == 0) Suivi.rect(g, x, y + p(2), w, h - p(5), 0x20081420);
		int qx = x + p(12);
		cellule(g, qx, qy, q, Suivi.melange(c, 0xFF101C2A, .3), false);
		g.fillGradient(qx + un, qy + q / 4, qx + q - un, qy + q - un, c & 0xFFFFFF, EcranFenetre.alpha(c, .38));
		l.dessiner(g, qx + q / 2, qy + q / 2, 38);
		int ch = l.chance().isEmpty() ? 0 : large(l.chance(), Suivi.GRAS), tx = qx + q + p(14), tw = x + w - p(8) - ch - p(16) - tx;
		String d = l.dedans();
		int mi = y + h / 2 - p(1);
		coupe(g, l.nom(), Suivi.GRAS, tx, d.isEmpty() ? mi : mi - p(12), tw, sur ? CLAIR : Suivi.melange(c, 0xFFFFFFFF, .45));
		if (!d.isEmpty()) coupe(g, d, Suivi.FIN, tx, mi + p(13), tw, sur ? DOUX : PALE);
		if (ch > 0) droite(g, l.chance(), Suivi.GRAS, x + w - p(8), mi, sur ? CLAIR : DOUX);
		return sur;
	}

	/** Tout ce que la ligne n'a pas la place de dire, à côté de la souris. Rien si tout y est déjà. */
	private void detail(GuiGraphicsExtractor g, Lot l, int x, int w) {
		String d = l.dedans();
		if (d.isEmpty() || large(d, Suivi.FIN) <= w - p(130) - large(l.chance(), Suivi.GRAS)) return;
		List<String> t = new ArrayList<>();
		for (Lot.Objet o : l.objets()) t.addAll(Suivi.couper(o.dit(), Suivi.FIN, p(380), 2));
		for (String s : l.lignes()) t.addAll(Suivi.couper(s, Suivi.FIN, p(380), 4));
		int bw = large(l.nom(), Suivi.GRAS);
		for (String s : t) bw = Math.max(bw, large(s, Suivi.FIN));
		bw += p(32);
		int bh = p(46) + t.size() * p(24) + p(6), bx = (int) mx - bw - p(18), by = Math.max(p(6), (int) my() - bh / 2);
		by = Math.min(by, g.guiHeight() * Polices.echelle() - bh - p(6));
		if (bx < p(6)) bx = (int) mx + p(18);
		g.nextStratum();
		for (int i = 1; i <= 4; i++) { int o = p(3) * i; Suivi.rect(g, bx - o, by - o, bw + 2 * o, bh + 2 * o, 0x18000000); }
		Suivi.rect(g, bx, by, bw, bh, 0xFA070D15);
		g.fillGradient(bx, by, bx + bw, by + bh / 2, EcranFenetre.alpha(l.couleur(), .2), l.couleur() & 0xFFFFFF);
		cadre(g, bx, by, bw, bh, Suivi.trait(1), l.couleur());
		texte(g, l.nom(), Suivi.GRAS, bx + p(16), by + p(23), Suivi.melange(l.couleur(), 0xFFFFFFFF, .45));
		int ty = by + p(50);
		for (String s : t) { texte(g, s, Suivi.FIN, bx + p(16), ty, DOUX); ty += p(24); }
	}
	@Override public void removed() { super.removed(); Vitrine3D.liberer(); }
}
