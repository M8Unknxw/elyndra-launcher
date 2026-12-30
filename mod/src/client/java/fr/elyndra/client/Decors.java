package fr.elyndra.client;

import static fr.elyndra.client.Ambiance.*;
import static fr.elyndra.client.Tera.p;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Ce qui vit derrière la forge, l'enchanteur, la banque, le courrier, les voyages, la ville et les Voies, et ce qui se passe au bon moment. Même règle que les boutiques (Ambiance) : rien de gardé,
 * une trentaine d'images au plus, et tout s'arrête avec « Particules : minimales ». Les cadres, les lettres et les boutons ne changent pas. Dessins : outils/decors.py.
 */
final class Decors {
	private static final int DUREE = 1300;
	static final int OR = 0xFFD9A94A, PAPIER = 0xFFC9A27A, VENT = 0xFF7FB6C9;
	private final long debut = Echange.maintenant();
	private long moment = Long.MIN_VALUE / 2;

	/** Le bon moment vient d'arriver. Déjà en route : il continue, une rafale de clics ne le fait pas bégayer. */
	void moment() { if (passe() > .45) moment = Echange.maintenant(); }
	/** De 0 à 1 ; 1 : rien en cours. */
	double passe() { return bouge() ? Math.clamp((Echange.maintenant() - moment) / (double) DUREE, 0, 1) : 1; }
	private double t() { return bouge() ? (Echange.maintenant() - debut) / 1000.0 : 4; }
	private static void eclat(GuiGraphicsExtractor g, double x, double y, double taille, int c) { if (c >>> 24 > 3) EcranFenetre.lueur(g, "eclat", (int) x, (int) y, (int) taille, (int) taille, c); }
	/** Dans la fenêtre, sous son en-tête, en pixels de l'écran comme tout le reste (la coupe suit la mise à l'échelle). Le jeu ne coupe qu'à un point entier de l'interface : on arrondit vers l'intérieur. */
	private static void ouvrir(GuiGraphicsExtractor g, int x, int haut, int w, int bas) { int e = Polices.echelle(), un = Suivi.trait(1); g.enableScissor(Math.ceilDiv(x + un, e) * e, Math.ceilDiv(haut, e) * e, (x + w - un) / e * e, (bas - un) / e * e); }

	// ------------------------------------------------------------------ derrière

	void forge(GuiGraphicsExtractor g, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut, v = .9 + .1 * Math.sin(t * 5) * Math.sin(t * 2.3);
		int n = bouge() ? combien(24) : 0;
		ouvrir(g, x, haut, w, bas);
		halo(g, x + w * .5, bas + p(90), w * 1.25, p(640), a(0xFFE0703A, .42 * v));
		halo(g, x + w * .5, bas + p(40), w * .6, p(300), a(0xFFFFB35E, .3 * v));
		for (int i = 0; i < n; i++) braise(g, i, t, x, bas, w, h, 0xFFFFE08A, 0xFFFF5A2A);
		g.disableScissor();
	}
	private static void braise(GuiGraphicsExtractor g, int i, double t, int x, int bas, int w, double h, int jeune, int vieille) {
		double k = frac(t * (.08 + .12 * h(i, 1)) + h(i, 2)), r = p(6 + 7 * h(i, 4));
		halo(g, x + w * h(i, 3) + p(26) * Math.sin(t * 1.4 + i), bas - h * .9 * k, r, r, a(Suivi.melange(jeune, vieille, k), Math.min(1, (1 - k) * 1.6) * .95));
	}

	void glyphes(GuiGraphicsExtractor g, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut;
		boolean vit = bouge();
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, 0x300B1238, 0x403B2A86);
		image(g, "cercle", x + w * .5, haut + h * .55, p(640), p(640), t * .05, a(0xFF9FB4FF, .2));
		for (int i = 0; i < (vit ? combien(12) : 6); i++) {
			double k = frac(t * (.03 + .025 * h(i, 1)) + h(i, 2)), r = p(26 + 26 * h(i, 3));
			image(g, "rune" + i % 3, x + w * h(i, 4) + p(18) * Math.sin(t * .6 + i), bas - (h + r) * k, r, r, .3 * Math.sin(t * .4 + i), a(i % 2 == 0 ? 0xFF9FE8FF : 0xFFC9B8FF, .5 * vie(k)));
		}
		for (int i = 0; i < (vit ? combien(16) : 0); i++) halo(g, x + w * frac(h(i, 5) + t * .006 * (1 + h(i, 6))), haut + h * frac(h(i, 7) - t * .015), p(9), p(9), a(0xFF9FE8FF, .4 + .35 * Math.sin(t * (1 + h(i, 8)) + i)));
		g.disableScissor();
	}

	void banque(GuiGraphicsExtractor g, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut, k = passe(), tour = t * .06 + (k < 1 ? 1.4 * doux(k) : 0);
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, a(OR, .03), a(OR, .17));
		image(g, "volant", x + w * .5, haut + h * .47, p(560), p(560), tour, a(0xFFFFE3A0, .17));
		if (bouge()) {
			double b = frac(t / 7) * 1.6 - .3;                                       // un reflet passe sur la porte du coffre
			g.pose().pushMatrix(); g.pose().translate((float) (x + w * b), (float) (haut + h / 2)); g.pose().rotate(.4F); halo(g, 0, 0, p(150), h * 1.7, a(0xFFFFE9B8, .2)); g.pose().popMatrix();
			for (int i = 0; i < combien(16); i++) { double q = frac(t / (3 + 3 * h(i, 1)) + h(i, 2)); eclat(g, x + w * h(i, 3), haut + h * h(i, 4), p(26), a(0xFFFFE3A0, .7 * Math.pow(Math.sin(Math.PI * q), 5))); }
		}
		g.disableScissor();
	}

	void courrier(GuiGraphicsExtractor g, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut;
		int n = bouge() ? combien(16) : 7;
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, a(PAPIER, .03), a(PAPIER, .15));
		for (int i = 0; i < n; i++) {
			double k = frac(t * (.028 + .022 * h(i, 1)) + h(i, 2)), r = p(26 + 20 * h(i, 3)), px = x + w * h(i, 4), py = haut - r + (h + 2 * r) * k;
			if (i % 3 == 0) image(g, "enveloppe", x - r + (w + 2 * r) * k, haut + h * (.15 + .75 * h(i, 5)) + p(24) * Math.sin(k * 9 + i), r * 1.25, r * 1.25, .16 * Math.sin(t * .8 + i), a(0xFFF0DDB8, .34));
			else image(g, "plume", px + p(50) * Math.sin(k * 8 + i), py, r, r, .9 * Math.sin(k * 8 + i + 1), a(i % 2 == 0 ? 0xFFF4ECDD : 0xFFBFD3E6, .4));
		}
		g.disableScissor();
	}

	void voyages(GuiGraphicsExtractor g, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut;
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, a(VENT, .03), a(VENT, .16));
		image(g, "rose", x + w * .83, haut + h * .74, p(420), p(420), .06 * Math.sin(t * .5), a(0xFFE7D3A6, .16));
		vent(g, x, haut, w, h, t, bouge() ? combien(10) : 0, .22);
		g.disableScissor();
	}
	private static void vent(GuiGraphicsExtractor g, int x, int haut, int w, double h, double t, int n, double force) {
		for (int i = 0; i < n; i++) { double k = frac(t * (.09 + .08 * h(i, 1)) + h(i, 2)), l = p(150 + 170 * h(i, 3)); halo(g, x - l / 2 + (w + l) * k, haut + h * h(i, 4) + p(18) * Math.sin(k * 6 + i), l, p(7), a(0xFFE4F6FF, force * vie(k) * 1.6)); }
	}
	/** Sur la carte, sous les noms : quelques nuages, leur ombre, et la rose des vents dans un coin. Déjà dans la coupe de la carte. */
	void nuages(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean papier) {
		double t = t(), k = passe();
		image(g, "rose", x + p(66), y + h - p(66), p(96), p(96), .05 * Math.sin(t * .6), papier ? 0x903B2410 : 0x80B9D6EA);
		if (!bouge()) return;
		double pousse = k < 1 ? 2.2 * doux(k) : 0;                                     // au départ, tout file
		for (int i = 0; i < combien(6); i++) {
			double q = frac(t * (.006 + .005 * h(i, 1)) + h(i, 2) + pousse * (.3 + .2 * h(i, 5))), r = p(150 + 120 * h(i, 3)), cx = x - r / 2 + (w + r) * q, cy = y + h * (.08 + .84 * h(i, 4)), v = vie(q);
			image(g, "vapeur", cx + p(16), cy + p(26), r * 1.5, r * .7, 0, a(0xFF20180E, .16 * v));
			image(g, "vapeur", cx, cy, r * 1.5, r * .7, 0, a(papier ? 0xFFFFF3DA : 0xFFE4EEF6, .3 * v));
		}
		if (k < 1) vent(g, x, y, w, h, Echange.maintenant() / 260.0, 12, .5 * Math.sin(Math.PI * k));
	}

	/** guerre : les lanternes laissent la place aux braises. */
	void ville(GuiGraphicsExtractor g, int x, int haut, int w, int bas, boolean guerre) {
		double t = t(), h = bas - haut;
		boolean vit = bouge();
		int c = guerre ? 0xFFC2452F : 0xFF8F7BE0;
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, a(c, .02), a(c, .15));
		for (int i = 0; i < 6; i++) {                                                // les bannières de la ville, au-dessus de tout
			double px = x + w * (i + .5) / 6, r = p(190), o = .035 * Math.sin(t * .9 + i * 1.4);
			g.pose().pushMatrix(); g.pose().translate((float) px, haut - p(8)); g.pose().rotate((float) o);
			image(g, "banniere", 0, r / 2, r, r, 0, a(i % 2 == 0 ? c : 0xFFE0B85C, .2));
			g.pose().popMatrix();
		}
		if (guerre) for (int i = 0; i < (vit ? combien(20) : 0); i++) braise(g, i, t, x, bas, w, h, 0xFFFFC98A, 0xFFD0301C);
		else for (int i = 0; i < (vit ? combien(9) : 5); i++) {
			double k = frac(t * (.018 + .014 * h(i, 1)) + h(i, 2)), r = p(28 + 20 * h(i, 3)), px = x + w * h(i, 4) + p(22) * Math.sin(t * .4 + i), py = bas + r - (h + 2 * r) * k, f = .85 + .15 * Math.sin(t * 5 + i * 2);
			halo(g, px, py, r * 3.6, r * 3.6, a(0xFFFFB85C, .34 * vie(k) * f));
			image(g, "lanterne", px, py, r, r, .08 * Math.sin(t * .8 + i), a(0xFFFFD9A0, .55 * vie(k)));
		}
		g.disableScissor();
	}
	/** De la poussière d'or dans la salle du Trésor ; un don en fait une pluie. */
	void tresor(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!bouge()) return;
		double t = t(), k = passe();
		ouvrir(g, x, y, w, y + h);
		for (int i = 0; i < combien(24); i++) { double q = frac(t * (.025 + .03 * h(i, 1)) + h(i, 2)), r = p(7 + 8 * h(i, 3)); if (i % 5 == 0) eclat(g, x + w * h(i, 4), y + h * h(i, 5), p(26), a(0xFFFFE9B0, .8 * Math.pow(Math.sin(Math.PI * q), 5))); else halo(g, x + w * h(i, 4) + p(22) * Math.sin(t * .5 + i), y + h * q, r, r, a(0xFFFFD66E, .75 * vie(q))); }
		if (k < 1) pluie(g, x + w / 2.0, y + p(38), w * .22, h * .75, k);
		g.disableScissor();
	}

	/** L'élément de la Voie qu'on regarde, dans toute la fenêtre. */
	void voie(GuiGraphicsExtractor g, String effet, int c, int x, int haut, int w, int bas) {
		double t = t(), h = bas - haut;
		int n = bouge() ? combien(18) : 0;
		ouvrir(g, x, haut, w, bas);
		g.fillGradient(x, haut, x + w, bas, a(c, .02), a(c, .16));
		for (int i = 0; i < n; i++) {
			double k = frac(t * (.03 + .03 * h(i, 1)) + h(i, 2)), px = x + w * h(i, 3) + p(30) * Math.sin(k * 7 + i);
			switch (effet) {
				case "braises" -> braise(g, i, t, x, bas, w, h, 0xFFFFE08A, c);
				case "feuilles" -> { double r = p(18 + 12 * h(i, 4)); image(g, "feuille", px, haut - r + (h + 2 * r) * k, r, r * (.45 + .55 * Math.abs(Math.sin(t + i))), t * .7 + i, a(Suivi.melange(c, 0xFFDDF58A, h(i, 5) * .5), .5)); }
				case "ombres" -> { double r = p(110 + 130 * k); image(g, "vapeur", px, bas - h * .9 * k, r, r, i + t * .1, a(Suivi.melange(c, 0xFF1A0E33, .3), .4 * vie(k))); }
				default -> { double b = Math.pow(Math.sin(Math.PI * frac(t * (.2 + .15 * h(i, 6)) + h(i, 7))), 3); eclat(g, x + w * h(i, 3), haut + h * h(i, 4), p(34), a(Suivi.melange(c, 0xFFFFFFFF, .4), .7 * b)); }
			}
		}
		g.disableScissor();
	}

	// ------------------------------------------------------------------ le bon moment

	/** Des étincelles jaillissent de l'enclume et retombent. */
	void etincelles(GuiGraphicsExtractor g, int cx, int cy) {
		double k = passe();
		if (k >= 1) return;
		g.nextStratum();
		if (k < .25) halo(g, cx, cy, p(420), p(420), a(0xFFFFF0C8, .7 * (1 - k * 4)));
		for (int i = 0; i < combien(30); i++) {
			double an = -Math.PI * (.08 + .84 * h(i, 1)), v = p(150 + 190 * h(i, 2)), q = Math.min(1, k * (1 + .5 * h(i, 3))), px = cx + Math.cos(an) * v * doux(q), py = cy + Math.sin(an) * v * doux(q) + p(260) * q * q, r = p(9 + 6 * h(i, 4));
			int c = a(Suivi.melange(0xFFFFF3C0, 0xFFFF6A2A, q), (1 - q) * 1.5);
			if (i % 4 == 0) eclat(g, px, py, r * 3, c); else halo(g, px, py, r, r, c);
		}
	}
	/** Le glyphe s'allume : un cercle s'ouvre, les runes tournent autour. */
	void gravure(GuiGraphicsExtractor g, int cx, int cy) {
		double k = passe();
		if (k >= 1) return;
		double d = doux(k), f = Math.sin(Math.PI * Math.min(1, k * 1.1));
		g.nextStratum();
		image(g, "cercle", cx, cy, p(120 + 150 * d), p(120 + 150 * d), k * 2.4, a(0xFF9FE8FF, .9 * f));
		for (int i = 0; i < 6; i++) { double an = i * Math.PI / 3 + k * 3; image(g, "rune" + i % 3, cx + Math.cos(an) * p(60 + 70 * d), cy + Math.sin(an) * p(60 + 70 * d), p(26), p(26), 0, a(0xFFDFF6FF, f)); }
		for (int i = 0; i < combien(12); i++) { double an = i * 2.4, r = p(40 + 100 * h(i, 1)) * d; eclat(g, cx + Math.cos(an) * r, cy + Math.sin(an) * r, p(28), a(0xFFC9B8FF, 1 - k)); }
	}
	/** Des pièces tombent là, et tintent. */
	void depot(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		double k = passe();
		if (k >= 1) return;
		g.nextStratum();
		ouvrir(g, x, y, w, y + h);
		pluie(g, x + w / 2.0, y + p(30), w * .38, h * .8, k);
		g.disableScissor();
	}
	private static void pluie(GuiGraphicsExtractor g, double cx, double y, double large, double h, double k) {
		for (int i = 0; i < combien(12); i++) {
			double q = Math.clamp(k * 1.7 - .55 * h(i, 1), 0, 1), px = cx + large * (2 * h(i, 2) - 1), py = y + h * q * q, r = p(20 + 8 * h(i, 3)), face = Math.max(.15, Math.abs(Math.cos(q * 9 + i)));
			if (q <= 0 || q >= 1) continue;
			g.pose().pushMatrix(); g.pose().translate((float) px, (float) py); g.pose().scale((float) face, 1);
			double v = Voile.mettre(Voile.part() * Math.min(1, (1 - q) * 3)); Tera.piece(g, 0, 0, (int) Math.round(r / (double) Math.max(1, p(1)))); Voile.mettre(v);
			g.pose().popMatrix();
			if (q > .6) eclat(g, px, py, p(30), a(0xFFFFE9B0, 1 - q));
		}
	}
	void tinter() { if (passe() <= .45) return; moment(); if (bouge()) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, .7F, .08F)); }
	/** Le sceau de cire se brise. */
	void sceau(GuiGraphicsExtractor g, int cx, int cy) {
		double k = passe();
		if (k >= 1) return;
		double q = k < .22 ? 0 : (k - .22) / .78, tremble = k < .22 ? p(3) * Math.sin(k * 150) : 0, f = Math.min(1, (1 - q) * 1.8), r = p(92);
		g.nextStratum();
		halo(g, cx, cy, p(200), p(200), a(0xFFFFE3B0, .45 * (1 - k)));
		image(g, "cachet_g", cx + tremble - p(60) * doux(q), cy + p(110) * q * q, r, r, -1.1 * q, a(0xFFC2352B, f));
		image(g, "cachet_d", cx + tremble + p(60) * doux(q), cy + p(120) * q * q, r, r, 1.2 * q, a(0xFFB02B24, f));
		if (q > 0) for (int i = 0; i < combien(10); i++) { double an = i * .63 + h(i, 1), d = p(40 + 70 * h(i, 2)) * doux(q); halo(g, cx + Math.cos(an) * d, cy + Math.sin(an) * d + p(90) * q * q, p(10), p(10), a(0xFFE05A48, f)); }
	}
	/** Sa Voie est choisie : son élément éclate autour de lui. */
	void choisie(GuiGraphicsExtractor g, String effet, int c, int cx, int cy) {
		double k = passe();
		if (k >= 1) return;
		double d = doux(k), f = 1 - k;
		String quoi = switch (effet) { case "feuilles" -> "feuille"; case "ombres" -> "vapeur"; default -> ""; };
		g.nextStratum();
		EcranFenetre.lueur(g, "anneau", cx, cy, (int) p(120 + 620 * d), (int) p(120 + 620 * d), a(c, f));
		for (int i = 0; i < combien(26); i++) {
			double an = i * 2.4, r = p(120 + 300 * h(i, 1)) * d, px = cx + Math.cos(an) * r, py = cy + Math.sin(an) * r - (effet.equals("braises") ? p(90) * k : 0), z = p(quoi.equals("vapeur") ? 110 : quoi.isEmpty() ? 34 : 26);
			int co = a(i % 3 == 0 ? Suivi.melange(c, 0xFFFFFFFF, .5) : c, Math.min(1, f * 1.6) * (quoi.equals("vapeur") ? .5 : 1));
			if (quoi.isEmpty()) eclat(g, px, py, z, co); else image(g, quoi, px, py, z, z, an + k * 4, co);
		}
	}
}
