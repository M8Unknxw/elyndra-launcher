package fr.elyndra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Les gestes de la baguette, calculés à chaque image affichée. Le serveur (ElyndraCore, GestesBaguette) envoie vingt images par seconde : un numéro glissé dans l'objet. On y lit seulement QUEL geste est
 * joué et où il en est ; le mouvement, lui, suit les mêmes courbes sans saut, et un geste coupé par un autre se fond dans le suivant. Les courbes sont celles du serveur : les changer là-bas, c'est les changer ici.
 * Si le pack n'a pas les bâtons, ou pour un gaucher, on laisse l'image du serveur.
 */
public final class GestesMain {
	private GestesMain() {}
	/** Pour les essais : faux, on revoit les images du serveur. */
	public static boolean actif = true;
	private static final List<String> VOIES = List.of("feu", "lumiere", "ombre", "nature");
	/** Par Voie : le milieu de la tête (x, y, z), la hauteur de la poignée, la largeur des anneaux. Mesurés sur les modèles, comme le serveur le fait. */
	private static final float[][] TAILLES = { { -.425F, 16.542F, -.5F, -4.381F, 1.076F }, { -.499F, 15.789F, -.5F, -4.608F, .915F }, { .4F, 17.283F, -.875F, -4.158F, .961F }, { -.336F, 17.521F, -.5F, -4.086F, 1.259F } };

	// ------------------------------------------------------------------ les gestes (mêmes numéros que le serveur)

	private enum Geste {
		REPOS(0, 1), SORTIR(1, 16), LEVER(17, 4), CHARGE(21, 8), LANCER(29, 10), COUP1(39, 9), COUP1F(48, 9), TENIR1(57, 16), RETOUR1(73, 10), COUP2(83, 9), COUP2R(92, 9), TENIR2(101, 16), RETOUR2(117, 10), COUP3(127, 11), COUP3R(138, 11), RETOUR3(149, 12), PRETE(161, 5), RESPIRE(166, 24);
		final int de, n; Geste(int de, int n) { this.de = de; this.n = n; }
		boolean coup() { return name().startsWith("COUP"); }
		/** Sa durée, en vingtièmes de seconde. */
		double duree() { return this == RESPIRE ? n * 2 : n; }
		Geste suite() { return switch (this) { case LEVER, CHARGE -> CHARGE; case COUP1, COUP1F -> TENIR1; case TENIR1 -> RETOUR1; case COUP2, COUP2R -> TENIR2; case TENIR2 -> RETOUR2; case COUP3, COUP3R -> RETOUR3; case PRETE -> PRETE; case RESPIRE -> RESPIRE; default -> REPOS; }; }
		static Geste de(int i) { for (Geste g : values()) if (i >= g.de && i < g.de + g.n) return g; return REPOS; }
	}
	private static final double[] R = { 0, 0, 0, 0, 0, 0, 1, .6 }, G1 = { -3.6, 1, -1.6, -20, -25, 30, 1.3, 1 }, G1B = { -3.5, 1.15, -1.5, -19, -23, 29, 1.1, .7 }, G2 = { .1, 2, -.2, -10, 18, -15, 1.3, 1 }, G2B = { .05, 2.15, -.15, -9, 16, -14, 1.1, .7 }, F3 = { -.4, .8, -8, -50, -4, 0, 2, 2 },
		ARME1 = { -.2, -1.1, -.3, 4, 0, -5, 1, .8 }, ELAN = { -1.2, -1.7, -.2, 9, 0, 4, .8, 1.4 };
	private static final double[][] FIN1 = { { 4, -1.2, 2, -3.8, -34, -10, 14, 2.2, 2.2 }, { 5, -4.6, .8, -2.4, -26, -32, 40, 1.8, 1.6 }, { 6.5, -3.3, 1.1, -1.4, -18, -22, 27, 1.4, 1.1 } }, FIN2 = { { 4, .2, 2.2, -4, -36, 0, -6, 2.2, 2.2 }, { 5, 1.1, 1.7, -1.8, -18, 26, -22, 1.8, 1.6 }, { 6.5, .3, 2.1, -.1, -9, 17, -14, 1.4, 1.1 } },
		FIN3 = { { 5, -.6, .9, -11, -66, -6, 2, 3, 3 }, { 6, -.3, 1.25, -10.1, -60, -4, -2.5, 2.8, 2.8 }, { 7, -.7, .75, -10.7, -64, -7, 3, 2.6, 2.6 }, { 8, -.5, 1.05, -9.7, -59, -5, -1, 2.4, 2.4 } };
	private static double[] k(double t, double[] p) { double[] r = new double[9]; r[0] = t; System.arraycopy(p, 0, r, 1, 8); return r; }
	private static final Map<Geste, double[][]> CLES = new HashMap<>();
	static {
		CLES.put(Geste.COUP1, new double[][] { k(0, R), k(2, ARME1), FIN1[0], FIN1[1], FIN1[2], k(8, G1) }); CLES.put(Geste.COUP1F, new double[][] { k(0, F3), k(2.5, ARME1), FIN1[0], FIN1[1], FIN1[2], k(8, G1) });
		CLES.put(Geste.TENIR1, new double[][] { k(0, G1), { 8, -3.45, 1.3, -1.5, -19, -23, 28.5, 1.2, .85 }, k(15, G1B) }); CLES.put(Geste.RETOUR1, new double[][] { k(0, G1B), { 5, -1.2, .6, -.5, -7, -8, 10, 1, .62 }, { 8, .25, -.12, .1, 1, 2, -1.5, 1, .6 }, k(9, R) });
		CLES.put(Geste.COUP2, new double[][] { k(0, G1), { 2, -4.4, .6, .4, -6, -34, 38, 1, .8 }, FIN2[0], FIN2[1], FIN2[2], k(8, G2) }); CLES.put(Geste.COUP2R, new double[][] { k(0, R), { 2, -3.2, .7, .2, -8, -28, 30, 1, .8 }, FIN2[0], FIN2[1], FIN2[2], k(8, G2) });
		CLES.put(Geste.TENIR2, new double[][] { k(0, G2), { 8, .08, 2.3, -.15, -9.5, 17, -14.5, 1.2, .85 }, k(15, G2B) }); CLES.put(Geste.RETOUR2, new double[][] { k(0, G2B), { 5, .1, .8, -.05, -3.5, 5, -5, 1, .62 }, { 8, -.2, -.12, .1, 1, -2, 1.5, 1, .6 }, k(9, R) });
		CLES.put(Geste.COUP3, new double[][] { k(0, G2), k(3, ELAN), FIN3[0], FIN3[1], FIN3[2], FIN3[3], k(10, F3) }); CLES.put(Geste.COUP3R, new double[][] { k(0, R), k(3, ELAN), FIN3[0], FIN3[1], FIN3[2], FIN3[3], k(10, F3) });
		CLES.put(Geste.RETOUR3, new double[][] { k(0, F3), { 4, -.2, .5, -3.5, -22, -2, 0, 1.3, 1 }, { 8, .1, -.15, .5, 3, 0, 0, 1, .65 }, { 10, 0, .05, -.1, -.5, 0, 0, 1, .6 }, k(11, R) });
	}
	private static double lisse(double x) { x = Math.clamp(x, 0, 1); return x * x * (3 - 2 * x); }
	private static double rebond(double x) { x = Math.clamp(x, 0, 1) - 1; return 1 + 2.7 * x * x * x + 1.7 * x * x; }
	private static double[] courbe(double[][] k, double t) {
		int n = k.length; if (t <= k[0][0]) return Arrays.copyOfRange(k[0], 1, 9); if (t >= k[n - 1][0]) return Arrays.copyOfRange(k[n - 1], 1, 9);
		int a = 0; while (a < n - 2 && t > k[a + 1][0]) a++;
		double h = k[a + 1][0] - k[a][0], u = (t - k[a][0]) / h, h00 = 2 * u * u * u - 3 * u * u + 1, h10 = u * u * u - 2 * u * u + u, h01 = -2 * u * u * u + 3 * u * u, h11 = u * u * u - u * u; double[] r = new double[8];
		for (int j = 0; j < 8; j++) r[j] = h00 * k[a][j + 1] + h10 * h * pente(k, a, j) + h01 * k[a + 1][j + 1] + h11 * h * pente(k, a + 1, j);
		return r;
	}
	private static double pente(double[][] k, int i, int j) {
		if (i == 0 || i == k.length - 1) return 0;
		double d0 = (k[i][j + 1] - k[i - 1][j + 1]) / (k[i][0] - k[i - 1][0]), d1 = (k[i + 1][j + 1] - k[i][j + 1]) / (k[i + 1][0] - k[i][0]); if (d0 * d1 <= 0) return 0;
		double m = (k[i + 1][j + 1] - k[i - 1][j + 1]) / (k[i + 1][0] - k[i - 1][0]); return Math.signum(m) * Math.min(Math.abs(m), 3 * Math.min(Math.abs(d0), Math.abs(d1)));
	}
	private static double[] charge(double tour, double k) {
		double a = tour * 2 * Math.PI;                                       // la baguette ne bouge pas pendant la charge (demande de Brandon) : seuls les anneaux et la lueur vivent
		return new double[] { k * -1.8, k * 3.2, k * -1.6, k * -13, 0, k * 9, 1 + .55 * k, tour * 90, 0, k > .4 ? 0 : 1, k * 1.15, -tour * 90, -k * 5, 0, .9 + k * (.95 + .3 * Math.sin(2 * a)) };
	}
	/** Où en est l'objet, t vingtièmes de seconde après le début du geste : 0 à 2 place, 3 à 5 angles, puis deux anneaux (taille, tour, hauteur, pâle) et la lueur. */
	private static double[] pose(Geste g, double t) {
		double i = Math.clamp(t / g.duree(), 0, 1) * (g.n - 1);                // du premier au dernier numéro, sans temps mort entre deux gestes
		switch (g) {
			case REPOS -> { return new double[] { 0, 0, 0, 0, 0, 0, 1, 0, 0, 1, 0, 0, 0, 1, .6 }; }
			case SORTIR -> { double k = i / 15, a = rebond(k / .62), o = lisse((k - .35) / .3), f = lisse((k - .72) / .28);
				return new double[] { (1 - a) * 5, (1 - a) * -15, (1 - a) * 3, (1 - a) * 35, (1 - lisse(k / .66)) * 540, (1 - a) * -70, o * (1 + 1.5 * Math.sin(Math.PI * Math.clamp((k - .35) / .5, 0, 1))), k * 300, 2 * Math.sin(Math.PI * k), k > .7 ? 1 : 0, o * (1 - f) * 2.1, -k * 260, -4 * o, k > .75 ? 1 : 0, .3 + 1.8 * Math.sin(Math.PI * k) * o + .6 * f }; }
			case LEVER -> { return charge(0, lisse(t / 4)); }
			case CHARGE -> { return charge(t / 8, 1); }
			case LANCER -> { double k = i / 9, v = k < .34 ? Math.sin(Math.PI * k / .68) : 1 - lisse((k - .34) / .66), r = k < .12 ? -.25 * Math.sin(Math.PI * k / .12) : k < .2 ? v * (k - .12) / .08 : v, o = lisse(k / .7), q = lisse((k - .75) / .2);
				return new double[] { -2.4 * r, 2.2 * r, -7.5 * r, -58 * r, 0, 10 * r, (1.3 + 2.9 * o) * (1 - q) + q, k * 420, 3 * o * (1 - q), k > .38 ? 1 : 0, (1.2 + 1.9 * o) * (1 - lisse((k - .45) / .15)), -k * 300, -2 * o, k > .3 ? 1 : 0, 2.6 + (.9 + 1.2 * (1 - k) - 2.6) * lisse((k - .35) / .2) }; }
			default -> {}
		}
		double[] c; double tour = 0;
		if (g == Geste.PRETE) { double q = i / 4; c = new double[] { 0, 0, 0, 0, 0, 0, 1, .6 + (q < .5 ? lisse(q / .5) : 1 - lisse((q - .5) / .5) * .35) }; }
		else if (g == Geste.RESPIRE) { double a = 2 * Math.PI * t / g.duree(), b = (1 - Math.cos(a)) / 2; c = new double[] { 0, .3 * b, .1 * b, -1.2 * b, 0, .8 * Math.sin(a), 1, 1.25 + .1 * Math.sin(a) }; }
		else { c = courbe(CLES.get(g), i); if (g.coup()) tour = (g == Geste.COUP2 || g == Geste.COUP2R ? -360 : 360) * i / (g.n - 1); }
		return new double[] { c[0], c[1], c[2], c[3], c[4], c[5], c[6], tour, 1.5 * (c[6] - 1), c[6] > 1.5 ? 0 : 1, g == Geste.COUP3 || g == Geste.COUP3R ? Math.max(0, c[6] - 2.2) * 2 : 0, -tour, -2, 0, c[7] };
	}

	// ------------------------------------------------------------------ où en est chacun

	private static final int TRACE = 12;
	private static final class Etat { int image = -1; Geste g = Geste.REPOS; double t, vu, tourne, dt; double[] ecart = new double[15]; final double[][] avant = new double[TRACE][]; final double[] quand = new double[TRACE], vif = { .45, .45 }; int ou; double tenue = 1, nue = -1; }
	private static final Map<Integer, Etat> etats = new HashMap<>();
	private static double heure() { return Sorts.essai >= 0 ? Sorts.essai : System.nanoTime() / 1e9; }
	private static double[] vue(Etat e) { double[] p = pose(e.g, e.t); for (int j = 0; j < 15; j++) p[j] += e.ecart[j]; return p; }
	private static void changer(Etat e, Geste g, double t) {
		double[] a = vue(e), b = pose(g, t); e.g = g; e.t = t;
		for (int j = 0; j < 15; j++) e.ecart[j] = j == 7 || j == 9 || j == 11 || j == 13 ? 0 : j == 4 ? Math.IEEEremainder(a[j] - b[j], 360) : a[j] - b[j];   // ce qui manque pour ne pas sauter ; il fond en un dixième de seconde
	}
	private static Etat suivre(int id, int image) {
		double ici = heure(); if (etats.size() > 200) etats.values().removeIf(x -> Math.abs(ici - x.vu) > 5);
		Etat e = etats.computeIfAbsent(id, k -> new Etat()); double dt = ici - e.vu; e.vu = ici; if (dt < 0 || dt > .5) { e.image = -1; dt = 0; }
		e.t += dt * 20; e.tourne += dt; e.dt = dt; double f = Math.exp(-dt * 16); for (int j = 0; j < 15; j++) e.ecart[j] *= f;
		// après chaque clic droit, le serveur renvoie la vraie baguette, sans geste (image 0), avant de reprendre : on n'y croit que si ça dure
		boolean nue = image == 0 && e.image > 0 && e.g != Geste.REPOS;
		if (!nue) e.nue = -1; else if (e.nue < 0) e.nue = ici;
		if (image != e.image && !(nue && ici - e.nue < .15)) {
			Geste g = Geste.de(image); double t = (image - g.de) * (g == Geste.RESPIRE ? 2 : 1); boolean neuf = e.image < 0;
			if (neuf) { e.g = g; e.t = t; Arrays.fill(e.ecart, 0); Arrays.fill(e.avant, null); }
			else if (g != e.g) { if (g.suite() != e.g || e.t > 4 || g == e.g.suite()) { if (g == e.g.suite() && e.t > e.g.duree() - 3) t = Math.max(0, e.t - e.g.duree()); changer(e, g, t); } }   // en avance d'un souffle sur le serveur : on continue
			else if (g != Geste.CHARGE && g != Geste.RESPIRE) { double d = t - e.t; if (d < -Math.max(4, g.n / 2.0)) changer(e, g, t); else if (Math.abs(d) > 1.5) e.t += d * .2; }
			e.image = image;
		}
		while (e.t >= e.g.duree() && e.g != Geste.REPOS && e.g != Geste.PRETE) { double r = e.t - e.g.duree(); if (e.g.suite() == e.g) e.t = r; else changer(e, e.g.suite(), r); }
		return e;
	}

	// ------------------------------------------------------------------ le dessin

	private static final Map<String, ItemStack> objets = new HashMap<>();
	private static boolean la; private static long luA;
	/** Le pack a-t-il les bâtons ? Relu toutes les deux secondes : il peut changer en route. */
	private static boolean pack() { long t = System.currentTimeMillis(); if (t - luA > 2000) { luA = t; la = true; for (String v : VOIES) la &= Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "items/baton_" + v + ".json")).isPresent(); } return la; }
	private static ItemStack objet(String modele) { return objets.computeIfAbsent(modele, m -> { ItemStack s = new ItemStack(Items.STICK); s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, m)); return s; }); }
	private static void poser(String modele, PoseStack p, SubmitNodeCollector l, int lumiere, int contour) {
		Minecraft mc = Minecraft.getInstance(); ItemStackRenderState s = new ItemStackRenderState(); mc.getItemModelResolver().updateForTopItem(s, objet(modele), ItemDisplayContext.NONE, mc.level, null, 0); s.submit(p, l, lumiere, OverlayTexture.NO_OVERLAY, contour);
	}
	/** La Voie de cette baguette, ou -1 si ce n'en est pas une. */
	public static int voie(ItemStack o) {
		Identifier m = o.isEmpty() ? null : o.get(DataComponents.ITEM_MODEL); if (m == null || !m.getNamespace().equals(ElyndraClient.MOD)) return -1;
		return switch (m.getPath()) { case "baguette/fire", "baton_feu" -> 0; case "baguette/healing", "baton_lumiere" -> 1; case "baguette/necro", "baton_ombre" -> 2; case "baguette/nature", "baton_nature" -> 3; default -> -1; };
	}
	private static int image(ItemStack o) { var c = o.get(DataComponents.CUSTOM_MODEL_DATA); Float f = c == null || c.floats().isEmpty() ? null : c.floats().getFirst(); return f == null || !(f >= 0 && f < 190) ? 0 : f.intValue(); }

	private record Place(Vector3f t, Quaternionf r, Quaternionf droit) {}
	/** Vu de l'extérieur, le bras ne suit pas le geste : la tête du bâton passerait sous la main. Il s'arme donc plus haut, et s'arrête avant de pointer vers le sol. */
	private static float dehors(double x) { return (float) (x < 0 ? -16 * Math.tanh(-x / 16) : 30 * Math.tanh(x / 10)); }
	/** La taille du bâton dans sa propre main. */
	private static final float MIEN = .56F;
	/**
	 * En première personne, la cible est au milieu de l'écran : le geste reste à droite du viseur, et la baguette se range dès que le coup est parti.
	 * Les anneaux s'ouvrent moins (sauf quand on la sort) : calculé pour qu'aucun n'atteigne le viseur.
	 */
	private static void dedans(Etat e, double[] q) {
		boolean range = switch (e.g) { case TENIR1, TENIR2, RETOUR1, RETOUR2 -> true; default -> false; };
		e.tenue += ((range ? .12 : 1) - e.tenue) * (1 - Math.exp(-e.dt * (range ? 9 : 25)));
		if (e.g == Geste.SORTIR) return;
		if (e.g == Geste.LANCER && e.t < 2.5) { q[0] = Math.min(q[0], -1.8); q[2] = Math.min(q[2], -1.6); q[3] = Math.min(q[3], -13); q[5] = Math.max(q[5], 9); }      // de la charge au tir sans reculer
		double a = Math.max(-60, q[3]) * .8;
		q[0] = ((q[0] < 0 ? q[0] * .1 : q[0]) + 5.2 * (1 - Math.cos(Math.toRadians(a))) - a * .045) * e.tenue; q[1] *= (e.g == Geste.LEVER || e.g == Geste.CHARGE || e.g == Geste.LANCER ? .1 : .5) * e.tenue; q[2] *= .7 * e.tenue; q[3] = a * e.tenue; q[5] *= (q[5] > 0 ? .15 : .7) * e.tenue;
		for (int i = 6; i < 11; i += 4) if (q[i] > 1) q[i] = 1 + .35 * Math.tanh((q[i] - 1) / .8);
		if (q[14] > 1) q[14] = 1 + .6 * Math.tanh((q[14] - 1) / .8);
	}
	/** La même règle que GestesBaguette.placer : l'objet tourne autour de sa poignée. */
	private static Place placer(double[] v, boolean moi, float[] m) {
		float k = (float) (Math.PI / 180), q = moi ? 1 : .7F, s = moi ? MIEN : 1; Vector3f bt = moi ? new Vector3f(-.2F, -2.9F, -2.2F) : new Vector3f(0, -.25F, 1.5F); Quaternionf br = moi ? new Quaternionf().rotationXYZ(-4 * k, -55 * k, 0) : new Quaternionf().rotationXYZ(20 * k, -73 * k, 0);
		Vector3f ancre = new Vector3f(0, m[3], 0).mul(s).rotate(br).add(bt); Quaternionf ra = new Quaternionf().rotationXYZ((moi ? (float) v[3] : dehors(v[3] * q)) * k, 0, (float) v[5] * k * q);
		Vector3f t = new Vector3f(bt).sub(ancre).rotate(ra).add(ancre).add((float) v[0] * q, (float) (moi ? v[1] : Math.max(-6, v[1])) * q, (float) v[2] * (moi ? 1 : .28F));
		return new Place(t, new Quaternionf(ra).mul(br).mul(new Quaternionf().rotationY((float) v[4] * k)), new Quaternionf(ra).mul(br));
	}
	private static Vector3f tete(Place l, float[] m, float s, double h) { return new Vector3f(m[0], m[1] + (float) h, m[2]).mul(s).rotate(l.droit).add(l.t); }
	private static void avec(PoseStack p, Vector3f t, @Nullable Quaternionf r, float s, Runnable f) {
		p.pushPose(); p.translate(t.x / 16, t.y / 16, t.z / 16);
		if (r != null) p.mulPose(r);
		else {                                                                 // face à celui qui regarde : la lueur n'a pas de profil
			Matrix4f m = p.last().pose(); float e = m.getScale(new Vector3f()).x; Vector3f o = m.getTranslation(new Vector3f()); m.identity().translation(o).scale(e); m.rotate(new Quaternionf().setFromNormalized(new Matrix3f(SortsDessin.dx, SortsDessin.dy, SortsDessin.dz, SortsDessin.hx, SortsDessin.hy, SortsDessin.hz, -SortsDessin.fx, -SortsDessin.fy, -SortsDessin.fz)));
		}
		p.scale(s, s, s); f.run(); p.popPose();
	}
	/** Une image de lumière, à plat (anneau) ou debout (lueur), avec les matières des sorts : l'éclairage du jeu ne la ternit pas. n : sa case, dans une planche de k par k. */
	private static void lumiere(SortsDessin.Couche c, int n, int k, boolean debout, int coul, PoseStack p, SubmitNodeCollector l) {
		if (coul >>> 24 < 3) return;
		float e = 1F / k, u0 = n % k * e, v0 = n / k * e; l.order(c.ordinal() + 2).submitCustomGeometry(p, c.type(), (o, v) -> {
			for (int i = 0; i < 4; i++) { float x = i < 2 ? -.5F : .5F, y = i == 0 || i == 3 ? .5F : -.5F; v.addVertex(o, x, debout ? y : 0, debout ? 0 : y).setColor(coul).setUv(u0 + (x + .5F) * e, v0 + (.5F - y) * e).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(o, 0, 1, 0); }
		});
	}
	private static void lueur(int el, double a, PoseStack p, SubmitNodeCollector l) { lumiere(SortsDessin.Couche.FORME, 0, 4, true, SortsDessin.coul(Sorts.VIVE[el], .42 * a), p, l); lumiere(SortsDessin.Couche.FORME, 1, 4, true, SortsDessin.coul(Sorts.CLAIRE[el], .6 * a), p, l); }

	/** Dessine la baguette à la place de l'image du serveur. Faux : à lui de le faire. */
	public static boolean dessiner(int id, ItemStack o, boolean moi, PoseStack p, SubmitNodeCollector l, int lumiere, int contour) {
		int el = voie(o); if (!actif || el < 0 || !pack() || Minecraft.getInstance().level == null) return false;
		String v = VOIES.get(el); float[] m = TAILLES[el]; float s = moi ? MIEN : 1, large = m[4]; Etat e = suivre(moi ? -1 - id : id, image(o)); double[] q = vue(e); if (moi) dedans(e, q); Place a = placer(q, moi, m);
		avec(p, a.t, a.r, s, () -> poser("baton_" + v, p, l, lumiere, contour));
		for (int i = 0; i < 2; i++) {
			double t = q[6 + 4 * i], tour = q[7 + 4 * i] + e.tourne * (i == 0 ? 24 : -40); e.vif[i] += ((q[9 + 4 * i] > .5 ? .38 : moi && e.g != Geste.SORTIR ? .55 : 1) - e.vif[i]) * (1 - Math.exp(-e.dt * 12)); double al = e.vif[i] * Math.min(1, t * 4); int n = i * 2;
			if (t > .03) avec(p, tete(a, m, s, q[8 + 4 * i]), new Quaternionf(a.droit).rotateY((float) Math.toRadians(tour)), (float) (s * large * t), () -> { lumiere(SortsDessin.Couche.values()[SortsDessin.Couche.ENCRE_FEU.ordinal() + el], n, 2, false, SortsDessin.coul(Sorts.VIVE[el], .85 * al), p, l); lumiere(Sorts.cercle(el), n, 2, false, SortsDessin.coul(n == 0 ? Sorts.VIVE[el] : Sorts.CLAIRE[el], .8 * al), p, l); });
		}
		Vector3f c = tete(a, m, s, 0); if (q[14] > .03) avec(p, c, null, (float) (s * large * q[14] * 1.1), () -> lueur(el, Math.min(1, .25 + .4 * q[14]), p, l));
		// la traînée d'un coup : des lueurs là où la pointe vient de passer
		double ici = heure();
		if (e.g.coup() && !Sorts.reduit()) { int der = Math.floorMod(e.ou - 1, TRACE); if (e.avant[der] == null || ici - e.quand[der] > .016) { e.avant[e.ou] = new double[] { c.x, c.y, c.z }; e.quand[e.ou] = ici; e.ou = (e.ou + 1) % TRACE; } }
		for (int i = 0; i < TRACE; i++) { double[] z = e.avant[i]; if (z == null) continue; double age = ici - e.quand[i]; if (age < 0 || age > .15) { e.avant[i] = null; continue; } double loin = Math.sqrt(c.distanceSquared((float) z[0], (float) z[1], (float) z[2])), t = (1 - age / .15) * .6 * Math.min(1, loin / 2.5); if (t > .04) avec(p, new Vector3f((float) z[0], (float) z[1], (float) z[2]), null, (float) (s * large * t), () -> lueur(el, .7, p, l)); }
		return true;
	}
}
