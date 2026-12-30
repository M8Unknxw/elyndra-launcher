package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.sounds.SoundEvents;

/**
 * L'ambiance d'une boutique : une couleur, ce qui vit derrière les objets, et ce qui se passe quand on achète. Le cadre, les lettres et les boutons restent les mêmes partout.
 * Tout se calcule d'après l'heure : rien n'est gardé, une trentaine d'images au plus. « Particules : minimales » dans les options coupe tout ce qui bouge.
 * Le serveur choisit le nom ; un nom inconnu ne montre rien. Dessins : outils/ambiances.py.
 */
public final class Ambiance {
	/** teinte : le haut de la fenêtre. lueur : ce qui brille. signe : devant le titre. */
	private record Style(int teinte, int lueur, String signe) {}
	private static final Map<String, Style> STYLES = Map.ofEntries(
		Map.entry("cles", new Style(0xFFB58CFF, 0xFFE3C8FF, "coffre")), Map.entry("ombre", new Style(0xFF8A5A2C, 0xFFFFB765, "cache")), Map.entry("hotte", new Style(0xFFC98B45, 0xFFE8B86A, "sac")),
		Map.entry("veille", new Style(0xFF4F7FD6, 0xFFBBD4FF, "oeil")), Map.entry("aurore", new Style(0xFF4FD6B0, 0xFF9FF5DC, "glyphe")), Map.entry("portail", new Style(0xFF9A5CFF, 0xFFD0A8FF, "glyphe")),
		Map.entry("golem", new Style(0xFF8F9AA6, 0xFFC9D6E2, "roue")), Map.entry("trempe", new Style(0xFFE0603A, 0xFFFFA25E, "marteau")), Map.entry("eau", new Style(0xFF3FA6C9, 0xFF9FE8FF, "goutte")),
		Map.entry("insectes", new Style(0xFF7FB84A, 0xFFE6F59A, "loupe")), Map.entry("forge", new Style(0xFFD9793A, 0xFFFFB066, "epee")), Map.entry("elfe", new Style(0xFFE08AB4, 0xFFFFD0E4, "coeur")),
		Map.entry("potions", new Style(0xFF6FC48A, 0xFFB8F5C8, "goutte")), Map.entry("taverne", new Style(0xFFE0A24A, 0xFFFFD08A, "maison")), Map.entry("meubles", new Style(0xFFB98A5A, 0xFFE8C79A, "maison")));
	private static final int ACHAT = 1100;

	final String nom;
	private final Style s;
	private final long debut = heure();
	private long achat = Long.MIN_VALUE / 2;
	private int pas = -1;

	private Ambiance(String nom, Style s) { this.nom = nom; this.s = s; }
	static @org.jspecify.annotations.Nullable Ambiance de(String nom) { Style s = STYLES.get(nom); return s == null ? null : new Ambiance(nom, s); }
	int teinte() { return s.teinte; }
	String signe() { return s.signe; }
	void achete() { achat = heure(); }

	/** Pour filmer les essais image par image ; sinon jamais mis. */
	public static long montre = -1;
	private static long heure() { return montre >= 0 ? montre : Echange.maintenant(); }
	private static boolean bouge() { return Minecraft.getInstance().options.particles().get() != ParticleStatus.MINIMAL; }
	private static int combien(int n) { return Minecraft.getInstance().options.particles().get() == ParticleStatus.DECREASED ? n / 2 : n; }
	private double t() { return (heure() - debut) / 1000.0; }
	/** Toujours le même hasard pour la même graine. */
	private static double h(int i, int k) { double v = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453; return v - Math.floor(v); }
	private static double frac(double v) { return v - Math.floor(v); }
	private static int a(int c, double a) { return EcranFenetre.alpha(c, a); }
	/** Un dessin, tourné et étiré, autour de son milieu. */
	private static void image(GuiGraphicsExtractor g, String nom, double cx, double cy, double w, double h, double angle, int c) {
		if (c >>> 24 < 4) return;
		g.pose().pushMatrix();
		g.pose().translate((float) cx, (float) cy);
		if (angle != 0) g.pose().rotate((float) angle);
		g.pose().scale((float) (w / 128), (float) (h / 128));
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/ambiance/" + nom + ".png"), -64, -64, 0F, 0F, 128, 128, 128, 128, 128, 128, c);
		g.pose().popMatrix();
	}
	private static void halo(GuiGraphicsExtractor g, double cx, double cy, double w, double h, int c) { EcranFenetre.lueur(g, "halo", (int) cx, (int) cy, (int) w, (int) h, c); }
	/** Apparaît et disparaît en douceur. */
	private static double vie(double k) { return Math.clamp(Math.min(k, 1 - k) * 5, 0, 1); }

	// ------------------------------------------------------------------ derrière les objets

	/** Sur les panneaux, sous tout le reste. (x, y, w, h) : la fenêtre ; haut : sous le titre et les onglets. */
	void fond(GuiGraphicsExtractor g, int x, int y, int w, int h, int haut, double mx, double my) {
		int un = Suivi.trait(1);
		boolean vit = bouge();
		double t = vit ? t() : 4;
		int bas = y + h - un, n = vit ? combien(18) : 0;
		g.enableScissor(x + un, haut, x + w - un, bas);                           // en pixels du panneau : l'échelle est déjà posée
		int hh = bas - haut;
		switch (nom) {
			case "cles" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .13));
				for (int i = 0; i < 9; i++) {                                    // des clés pendues, plus vives quand la souris passe
					double kx = x + w * (i + .5) / 9 + p(20) * (h(i, 1) - .5), l = hh * (.42 + .4 * h(i, 2)), pres = Math.clamp(1 - Math.abs(mx - kx) / p(170), 0, 1);
					double o = Math.sin(t * (1 + .5 * h(i, 3)) + i * 2) * (.035 + .06 * pres), tx = kx - Math.sin(o) * l, ty = haut + Math.cos(o) * l, k = p(46 + 26 * h(i, 4));
					g.pose().pushMatrix(); g.pose().translate((float) kx, haut); g.pose().rotate((float) o); g.fill(0, 0, un, (int) l, a(s.lueur, .16)); g.pose().popMatrix();
					image(g, "cle", tx, ty + k * .42, k, k, o * 2.2, a(i % 3 == 0 ? 0xFFFFD98A : s.lueur, .2 + .3 * pres));
				}
				for (int i = 0; i < n; i++) { double k = frac(t / (3 + 3 * h(i, 5)) + h(i, 6)); EcranFenetre.lueur(g, "eclat", (int) (x + w * h(i, 7)), (int) (haut + hh * h(i, 8)), p(24), p(24), a(0xFFFFE9B0, .5 * Math.pow(Math.sin(Math.PI * k), 6))); }
			}
			case "ombre" -> {
				double f = 1 - .1 * Math.abs(Math.sin(t * 7.3) * Math.sin(t * 3.1)), tour = t % 19;
				if (vit && tour > 15 && tour < 17.4) f *= 1 - .72 * Math.sin(Math.PI * (tour - 15) / 2.4);     // quelqu'un passe dans la ruelle
				if (vit) marcher(tour);
				g.fillGradient(x, haut, x + w, bas, 0x50000000, 0xA0000000);
				double lx = Math.clamp(mx, x, x + w), ly = Math.clamp(my, haut, bas);
				if (mx < x - w || !vit) { lx = x + w * .4; ly = haut + hh * .45; }
				halo(g, lx, ly, p(1150), p(980), a(s.lueur, .5 * f));
				halo(g, lx, ly, p(520), p(460), a(0xFFFFE0A8, .34 * f));
				for (int i = 0; i < n; i++) {
					double px = x + w * frac(h(i, 1) + t * .008 * (1 + h(i, 2))), py = haut + hh * frac(h(i, 3) - t * .012), d = Math.hypot(px - lx, py - ly) / p(330);
					halo(g, px, py, p(9), p(9), a(0xFFFFE7C0, Math.max(0, 1 - d) * .55 * f));
				}
			}
			case "hotte" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .03), a(s.teinte, .15));
				for (int i = 0; i < n; i++) {                                    // le vent, par bouffées
					double k = frac(t * (.05 + .04 * h(i, 1)) + .02 * Math.sin(t * .7) + h(i, 2)), px = x - p(40) + (w + p(80)) * k, py = haut + hh * (h(i, 3) + .12 * Math.sin(k * 9 + i)) ;
					image(g, "feuille", px, py, p(20 + 16 * h(i, 4)), p((20 + 16 * h(i, 4)) * (.45 + .55 * Math.abs(Math.sin(t * 1.4 + i)))), t * (.6 + h(i, 5)) + i, a(i % 3 == 0 ? 0xFFD9683A : i % 3 == 1 ? 0xFFE8B05A : 0xFF9BA84A, .5));
				}
			}
			case "veille" -> {
				g.fillGradient(x, haut, x + w, bas, 0x700A1230, a(s.teinte, .16));
				for (int i = 0; i < 34; i++) { double c = .3 + .5 * Math.pow(.5 + .5 * Math.sin(t * (.7 + h(i, 1)) + i * 3), 3); EcranFenetre.lueur(g, i % 6 == 0 ? "eclat" : "halo", (int) (x + w * h(i, 2)), (int) (haut + hh * h(i, 3)), p(i % 6 == 0 ? 22 : 8), p(i % 6 == 0 ? 22 : 8), a(s.lueur, c)); }
				double o = Math.sin(t * .8) * .06, lx = x + w * .36 - Math.sin(o) * hh, ly = haut + hh * .82;     // la lanterne du veilleur
				halo(g, lx, ly, p(560), p(420), a(0xFFFFC777, .13 + .02 * Math.sin(t * 6)));
			}
			case "aurore" -> {
				g.fillGradient(x, haut, x + w, bas, 0x500A1A30, 0x100A1A30);
				for (int i = 0; i < 12; i++) {
					double px = x + w * (i + .5) / 12 + p(46) * Math.sin(t * .33 + i * 1.3), l = hh * (.8 + .16 * Math.sin(t * .27 + i * .8)), v = .24 + .16 * Math.pow(Math.sin(t * .41 + i * .9), 2) + (acheter() < 1 ? .2 * Math.sin(Math.PI * acheter()) : 0);
					image(g, "voile", px, haut + l * .5 + p(34) * Math.sin(t * .3 + i * .55), p(270), l, .04 * Math.sin(t * .4 + i), a(Suivi.melange(0xFF5CF2B8, 0xFFB08CFF, .5 + .5 * Math.sin(i * .7 + t * .2)), v));
				}
				for (int i = 0; i < 20; i++) halo(g, x + w * h(i, 2), haut + hh * h(i, 3), p(6), p(6), a(0xFFFFFFFF, .25 + .3 * Math.sin(t * (.6 + h(i, 1)) + i)));
			}
			case "portail" -> {
				g.fillGradient(x, haut, x + w, bas, 0x60120626, a(s.teinte, .14));
				double cx = x + w * .36, cy = haut + hh * .62, v = acheter() < 1 ? 1 + .3 * Math.sin(Math.PI * acheter()) : 1;
				image(g, "spirale", cx, cy, p(620) * v, p(620) * v, -t * .22, a(s.teinte, .24));
				image(g, "spirale", cx, cy, p(380) * v, p(380) * v, -t * .4, a(s.lueur, .2));
				for (int i = 0; i < n + 6 && vit; i++) { double k = frac(t * (.07 + .05 * h(i, 1)) + h(i, 2)), r = p(360) * (1 - k), q = i * 2.4 + k * 5; halo(g, cx + Math.cos(q) * r, cy + Math.sin(q) * r * .8, p(9), p(9), a(s.lueur, vie(k) * .8)); }
			}
			case "golem" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .16));
				double q = Math.floor(t) + Math.min(1, frac(t) * 4);             // un cran par seconde, comme une vieille machine
				double[][] r = { { .06, .92, 260, 1 }, { .235, .81, 170, -1 }, { .36, .95, 210, 1 }, { .93, .04, 210, -1 }, { .53, .87, 120, -1 } };
				for (double[] e : r) image(g, "rouage", x + w * e[0], haut + hh * e[1], p(e[2]), p(e[2]), q * .16 * e[3] * 200 / e[2], a(s.lueur, .13));
				for (int i = 0; i < n; i++) { double k = frac(t * (.05 + .05 * h(i, 1)) + h(i, 2)); halo(g, x + w * h(i, 3), haut + hh * k, p(7), p(7), a(s.lueur, .35 * vie(k))); }
			}
			case "trempe", "forge" -> {
				double v = .9 + .1 * Math.sin(t * 5) * Math.sin(t * 2.3);
				halo(g, x + w * .4, bas + p(40), w * 1.5, p(820), a(s.teinte, .6 * v)); halo(g, x + w * .4, bas + p(40), w * .9, p(420), a(s.lueur, .34 * v));
				for (int i = 0; i < n + 8 && vit; i++) { double k = frac(t * (.1 + .14 * h(i, 1)) + h(i, 2)); halo(g, x + w * h(i, 3) + p(26) * Math.sin(t * 1.4 + i), bas - hh * .8 * k, p(11 + 13 * h(i, 4)), p(11 + 13 * h(i, 4)), a(Suivi.melange(0xFFFFE08A, 0xFFFF5A2A, k), Math.min(1, (1 - k) * 1.6) * .95)); }
			}
			case "eau" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .04), a(s.teinte, .22));
				for (int i = 0; i < 9; i++) halo(g, x + w * (h(i, 1) + .06 * Math.sin(t * .4 + i)), haut + hh * h(i, 2), p(380), p(40 + 18 * Math.sin(t * .8 + i * 2)), a(s.lueur, .1 + .05 * Math.sin(t * .9 + i)));
				for (int i = 0; i < n; i++) { double k = frac(t * (.05 + .06 * h(i, 3)) + h(i, 4)), r = p(10 + 20 * h(i, 5)); image(g, "bulle", x + w * h(i, 6) + p(10) * Math.sin(t * 2 + i), bas - (hh + p(30)) * k, r, r, 0, a(s.lueur, .45 * vie(k))); }
			}
			case "insectes" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .15));
				for (int i = 0; i < n; i++) { double c = Math.pow(.5 + .5 * Math.sin(t * (1 + h(i, 1)) + i * 2), 3), r = p(14); halo(g, x + w * h(i, 2) + p(40) * Math.sin(t * .4 + i), haut + hh * h(i, 3) + p(26) * Math.cos(t * .5 + i * 2), r, r, a(s.lueur, c)); }
				for (int i = 0; i < (vit ? combien(4) : 2); i++) {
					double px = x + w * (.5 + .48 * Math.sin(t * (.11 + .03 * i) + i * 2.1)), py = haut + hh * (.55 + .36 * Math.sin(t * (.23 + .05 * i) + i) + .03 * Math.sin(t * 3 + i)), b = .25 + .75 * Math.abs(Math.sin(t * 6 + i)), r = p(34 + 6 * i);
					int c = a(i % 3 == 0 ? 0xFFFFC65C : i % 3 == 1 ? 0xFF9FD8FF : 0xFFF0A0D0, .7);
					double q = .3 * Math.sin(t * .9 + i);
					image(g, "aile", px - r * .5 * b, py, r * b, r, q, c); image(g, "aile2", px + r * .5 * b, py, r * b, r, -q, c);
				}
			}
			case "elfe" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .13));
				for (int i = 0; i < n; i++) { double k = frac(t * (.04 + .03 * h(i, 1)) + h(i, 2)), r = p(16 + 10 * h(i, 3)); image(g, "petale", x + w * h(i, 4) + p(60) * Math.sin(k * 7 + i), haut - r + (hh + 2 * r) * k, r * (.4 + .6 * Math.abs(Math.cos(t + i))), r, t * .7 + i, a(i % 2 == 0 ? 0xFFFF9CC4 : s.lueur, .62)); }
			}
			case "potions" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .15));
				for (int i = 0; i < (vit ? combien(12) : 5); i++) { double k = frac(t * (.05 + .03 * h(i, 1)) + h(i, 2)), r = p(240 + 300 * k); image(g, "vapeur", x + w * h(i, 3) + p(40) * Math.sin(k * 5 + i), bas - hh * .75 * k, r, r, i + t * .1, a(i % 2 == 0 ? s.teinte : 0xFFA884E0, .2 * vie(k))); }
				for (int i = 0; i < n / 2; i++) { double k = frac(t * (.12 + .1 * h(i, 5)) + h(i, 6)), r = p(8 + 9 * h(i, 7)); image(g, "bulle", x + w * h(i, 8), bas - hh * .45 * k, r, r, 0, a(s.lueur, .6 * vie(k))); }
			}
			case "taverne" -> {
				double v = .9 + .1 * Math.sin(t * 6.1) * Math.sin(t * 2.7);
				halo(g, x + w * .12, haut + hh * .9, p(700), p(620), a(s.lueur, .42 * v)); halo(g, x + w * .12, haut + hh * .9, p(300), p(280), a(0xFFFFE6B0, .3 * v)); halo(g, x + w * .8, haut + hh * .2, p(700), p(600), a(s.lueur, .2 * v));
				for (int i = 0; i < n; i++) halo(g, x + w * frac(h(i, 1) + t * .006), haut + hh * frac(h(i, 2) - t * .01), p(7), p(7), a(s.lueur, .3 + .2 * Math.sin(t + i)));
			}
			case "meubles" -> {
				g.fillGradient(x, haut, x + w, bas, a(s.teinte, .02), a(s.teinte, .15));
				for (int i = 0; i < n; i++) { double k = frac(t * (.05 + .04 * h(i, 1)) + h(i, 2)), r = p(20 + 18 * h(i, 3)); image(g, "copeau", x + w * h(i, 4) + p(24) * Math.sin(k * 8 + i), haut - r + (hh + 2 * r) * k, r, r * (.5 + .5 * Math.abs(Math.sin(t + i))), t * .9 + i, a(s.lueur, .42)); }
			}
			default -> {}
		}
		g.disableScissor();
	}
	/** Quatre pas étouffés, une fois par passage. */
	private void marcher(double tour) {
		int k = tour > 15 && tour < 17 ? (int) ((tour - 15) * 2) : -1;
		if (k == pas) return;
		pas = k;
		if (k >= 0) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.STONE_STEP, .7F + k % 2 * .06F, .12F));
	}

	// ------------------------------------------------------------------ les objets

	/** Un objet de la liste, sous la souris : les clés se balancent, les objets du portail flottent. */
	void objet(GuiGraphicsExtractor g, boolean la, int i, int cx, int cy, Runnable dessin) {
		double t = t(), tourne = 0, dy = 0;
		if (bouge()) {
			if (nom.equals("cles") && la) tourne = .2 * Math.sin(t * 5);
			else if (nom.equals("portail")) dy = p(3) * Math.sin(t * 1.7 + i);
		}
		g.pose().pushMatrix();
		g.pose().translate(cx, (float) (cy - p(24) + dy)); g.pose().rotate((float) tourne); g.pose().translate(-cx, -(cy - p(24)));
		dessin.run();
		g.pose().popMatrix();
	}

	/** Où en est l'achat, de 0 à 1 ; 1 : rien en cours. */
	double acheter() { return bouge() ? Math.clamp((heure() - achat) / (double) ACHAT, 0, 1) : 1; }
	private static double doux(double k) { k = Math.clamp(k, 0, 1); return 1 - Math.pow(1 - k, 3); }

	/** Le grand objet de la fiche ; quand on vient d'acheter, il fait ce que fait cette boutique. */
	void vitrine(GuiGraphicsExtractor g, Apparence v, int mi, int cy, int taille, int x, int y, int w, int h) {
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);                    // rien ne déborde sur le titre
		vitrine(g, v, mi, cy, taille);
		g.disableScissor();
	}
	private void vitrine(GuiGraphicsExtractor g, Apparence v, int mi, int cy, int taille) {
		double k = acheter(), t = t(), sx = 1, sy = 1, dx = 0, dy = 0, tourne = 0;
		boolean vit = bouge(), neuf = k < 1;
		halo(g, mi, cy, p(250), p(250), a(s.lueur, .36));
		if (neuf) switch (nom) {
			case "cles" -> { sx = Math.cos(k * Math.PI * 4); double r = p(330) * doux(k * 2); g.pose().pushMatrix(); g.pose().translate(mi, cy); g.pose().rotate((float) t); EcranFenetre.lueur(g, "rayons", 0, 0, (int) r, (int) r, a(0xFFFFD98A, .8 * (1 - k))); g.pose().popMatrix(); }
			case "portail" -> { double q = Math.abs(2 * k - 1); sx = sy = Math.max(.02, q); tourne = (1 - q) * 5; image(g, "spirale", mi, cy, p(260), p(260), -t * 6, a(s.lueur, .9 * Math.sin(Math.PI * k))); }
			case "golem" -> { double q = k * 1.5; dy = q < .5 ? -p(170) * (1 - 4 * q * q) : -p(26) * Math.abs(Math.sin((q - .5) * Math.PI * 2)) * Math.max(0, 1.5 - q); }
			case "trempe" -> dy = k < .3 ? -p(30) * doux(k / .3) : k < .45 ? -p(30) + p(56) * (k - .3) / .15 : p(26) * (1 - doux((k - .45) / .4));
			case "ombre" -> { sx = sy = 1 - .25 * Math.sin(Math.PI * k); dx = p(40) * Math.sin(Math.PI * k); }
			case "eau", "potions" -> dy = -p(20) * Math.sin(Math.PI * k);
			case "forge" -> tourne = .5 * Math.sin(k * Math.PI * 3) * (1 - k);
			default -> sx = sy = 1 + .16 * Math.sin(Math.PI * Math.min(1, k * 1.6));
		}
		else if (vit && nom.equals("cles")) tourne = .07 * Math.sin(t * 1.6);
		else if (vit && (nom.equals("portail") || nom.equals("aurore"))) dy = p(5) * Math.sin(t * 1.5);
		if (nom.equals("trempe") && neuf) halo(g, mi, cy + dy, p(230), p(230), a(k < .4 ? 0xFFFF5A20 : 0xFF9FD8FF, .95 * (k < .4 ? k / .4 : 1 - k)));
		g.pose().pushMatrix();
		g.pose().translate((float) (mi + dx), (float) (cy + dy)); g.pose().rotate((float) tourne);
		g.pose().scale((float) (Math.abs(sx) < .02 ? .02 : Math.abs(sx)), (float) sy); g.pose().translate(-mi, -cy);
		v.dessiner(g, mi, cy, taille);
		g.pose().popMatrix();
		if (neuf) { g.nextStratum(); gerbe(g, mi, cy, k); }
	}
	/** Ce qui jaillit devant l'objet. */
	private void gerbe(GuiGraphicsExtractor g, int mi, int cy, double k) {
		double d = doux(k), f = 1 - k;
		if (nom.equals("veille")) {                                               // le sceau tombe, frappe, et reste un instant
			double q = Math.min(1, k * 5), r = p(96) * (2.6 - 1.6 * q * q);
			if (q >= 1) EcranFenetre.lueur(g, "anneau", mi + p(56), cy + p(22), (int) (p(60) + p(190) * d), (int) (p(60) + p(190) * d), a(s.lueur, f * .8));
			image(g, "sceau", mi + p(56), cy + p(22), r * .8, r * .8, -.2, a(0xFFC2352B, Math.min(q, f * 4)));
			return;
		}
		if (nom.equals("ombre")) { double q = p(190) * k; g.pose().pushMatrix(); Tera.piece(g, (int) (mi - p(70) + q * .8), (int) (cy + p(40) - p(120) * Math.sin(Math.PI * k)), 34); g.pose().popMatrix(); return; }
		if (nom.equals("trempe") && k < .4) return;
		String quoi = switch (nom) { case "hotte" -> "feuille"; case "elfe" -> "petale"; case "eau", "potions" -> "bulle"; case "meubles" -> "copeau"; case "insectes" -> "aile"; case "trempe" -> "vapeur"; case "cles", "aurore" -> "eclat"; default -> "halo"; };
		if (nom.equals("eau")) for (int i = 0; i < 3; i++) { double q = Math.clamp(k * 1.6 - i * .2, 0, 1); EcranFenetre.lueur(g, "anneau", mi, cy + p(44), (int) (p(240) * q), (int) (p(80) * q), a(s.lueur, q > 0 ? 1 - q : 0)); }
		for (int i = 0; i < combien(16); i++) {
			double an = i * Math.PI * 2 / 16 + h(i, 9), r = p(60 + 90 * h(i, 1)) * d, px = mi + Math.cos(an) * r, py = cy + Math.sin(an) * r * .8 + (nom.equals("trempe") ? -p(90) * d : p(40) * k * k), c = p(nom.equals("trempe") ? 70 + 70 * k : quoi.equals("halo") ? 11 : quoi.equals("eclat") ? 34 : 22);
			int co = nom.equals("trempe") ? a(0xFFE8F4FF, f * .5) : a(i % 2 == 0 ? s.lueur : s.teinte, Math.min(1, f * 2));
			if (quoi.equals("eclat") || quoi.equals("halo")) EcranFenetre.lueur(g, quoi, (int) px, (int) py, (int) c, (int) c, co); else image(g, quoi, px, py, c, c, an + k * 3, co);
		}
	}

	/** Une monnaie qui n'est pas la pièce : insigne, marque ou coeur. */
	static void jeton(GuiGraphicsExtractor g, String quoi, int cx, int cy, int taille) {
		int c = switch (quoi) { case "insigne" -> 0xFF9DBEF5; case "marque" -> 0xFFC9A2FF; default -> 0xFFB79CFF; };
		image(g, quoi, cx + p(1), cy + p(2), p(taille * .82), p(taille * .82), 0, 0xB0000000);
		image(g, quoi, cx, cy, p(taille * .82), p(taille * .82), 0, c);
	}
	static boolean connue(String quoi) { return quoi.equals("insigne") || quoi.equals("marque") || quoi.equals("coeur"); }
}
