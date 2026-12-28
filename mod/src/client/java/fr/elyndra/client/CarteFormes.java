package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Les ronds, les traits fins et les dégradés de la carte et de la minicarte. Ils sont dessinés une fois, à la taille exacte des pixels de l'écran, puis gardés :
 * le trait reste net quelle que soit la taille d'interface. Une forme se décrit en points du croquis (1920 de large, taille d'interface 4).
 */
final class CarteFormes {
	private CarteFormes() {}

	/** Une texture qui s'adoucit quand elle est tournée ou agrandie. */
	static final class Douce extends DynamicTexture {
		Douce(String nom, NativeImage im) {
			super(() -> "Elyndra : " + nom, im);
			sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
		}
	}

	record Forme(Identifier id, int l, int h) {}

	private static final Map<String, Forme> FORMES = new HashMap<>();
	private static int echelle;

	/** Pixels de l'écran par point du croquis. */
	static double k() { return Polices.echelle() / 4.0; }

	/** La forme de ce nom, dessinée si elle ne l'est pas encore. l et h : sa taille, en points du croquis. */
	static Forme forme(String nom, double l, double h, Consumer<Toile> dessin) {
		if (echelle != Polices.echelle()) { oublier(); echelle = Polices.echelle(); }
		Forme f = FORMES.get(nom);
		if (f != null) return f;
		double k = k();
		Toile t = new Toile(Math.clamp((int) Math.round(l * k), 1, 1024), Math.clamp((int) Math.round(h * k), 1, 1024), k);
		dessin.accept(t);
		Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "carte_forme/" + nom);
		Minecraft.getInstance().getTextureManager().register(id, new Douce(nom, t.image()));
		f = new Forme(id, t.l, t.h);
		FORMES.put(nom, f);
		return f;
	}

	private static void oublier() {
		for (Forme f : FORMES.values()) Minecraft.getInstance().getTextureManager().release(f.id);
		FORMES.clear();
	}

	/** Pose une forme, son coin en x, y (pixels de l'écran). À appeler après {@link #pixels}. */
	static void poser(GuiGraphicsExtractor g, Forme f, int x, int y) { poser(g, f, x, y, 0xFFFFFFFF); }
	static void poser(GuiGraphicsExtractor g, Forme f, int x, int y, int teinte) { g.blit(RenderPipelines.GUI_TEXTURED, f.id, x, y, 0, 0, f.l, f.h, f.l, f.h, f.l, f.h, teinte); }

	/** La même forme, tournée autour de son milieu (posé en cx, cy). */
	static void tourner(GuiGraphicsExtractor g, Forme f, double cx, double cy, double angle) {
		g.pose().pushMatrix();
		g.pose().translate((float) cx, (float) cy);
		g.pose().rotate((float) angle);
		g.pose().translate(-f.l / 2F, -f.h / 2F);
		poser(g, f, 0, 0);
		g.pose().popMatrix();
	}

	/** Jusqu'à {@link #points}, tout se compte en pixels de l'écran, plus en points d'interface. */
	static void pixels(GuiGraphicsExtractor g) { g.pose().pushMatrix(); g.pose().scale(1F / Polices.echelle()); }
	static void points(GuiGraphicsExtractor g) { g.pose().popMatrix(); }

	/** Une petite feuille où l'on peint avec des bords lissés. Les mesures sont celles du croquis, les couleurs 0xAARRGGBB. */
	static final class Toile {
		final int l, h;
		private final double k;
		private final float[] c;                                           // rouge, vert, bleu (déjà multipliés par la couverture), couverture

		Toile(int l, int h, double k) { this.l = l; this.h = h; this.k = k; c = new float[l * h * 4]; }

		private void point(int x, int y, int couleur, double part) {
			double a = (couleur >>> 24) / 255.0 * part;
			if (a <= 0 || x < 0 || y < 0 || x >= l || y >= h) return;
			int i = (y * l + x) * 4;
			for (int j = 0; j < 3; j++) c[i + j] = (float) (c[i + j] * (1 - a) + (couleur >> 16 - 8 * j & 255) * a);
			c[i + 3] = (float) (c[i + 3] * (1 - a) + a);
		}

		interface Teinte { int en(double distance); }

		/** Un disque dont la couleur change du milieu (0) au bord (1). */
		Toile disque(double cx, double cy, double r, Teinte t) {
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
				double d = Math.hypot(x + .5 - cx * k, y + .5 - cy * k), p = Math.clamp(r * k - d + .5, 0, 1);
				if (p > 0) point(x, y, t.en(Math.min(1, d / (r * k))), p);
			}
			return this;
		}
		Toile disque(double cx, double cy, double r, int couleur) { return disque(cx, cy, r, d -> couleur); }

		Toile anneau(double cx, double cy, double r, double ep, int couleur) {
			double e = Math.max(1, ep * k);
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
				double p = e / 2 - Math.abs(Math.hypot(x + .5 - cx * k, y + .5 - cy * k) - r * k) + .5;
				if (p > 0) point(x, y, couleur, Math.min(1, p));
			}
			return this;
		}

		/** Une ligne brisée : x1, y1, x2, y2… */
		Toile trait(double ep, int couleur, double... p) {
			double e = Math.max(1, ep * k);
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
				double d = 1e9;
				for (int i = 0; i + 3 < p.length; i += 2) d = Math.min(d, distance(x + .5, y + .5, p[i] * k, p[i + 1] * k, p[i + 2] * k, p[i + 3] * k));
				if (d < e / 2 + .5) point(x, y, couleur, Math.min(1, e / 2 - d + .5));
			}
			return this;
		}

		private static double distance(double x, double y, double a, double b, double c, double d) {
			double u = c - a, v = d - b, t = u * u + v * v == 0 ? 0 : Math.clamp(((x - a) * u + (y - b) * v) / (u * u + v * v), 0, 1);
			return Math.hypot(x - a - t * u, y - b - t * v);
		}

		/** Une forme pleine à bords droits. */
		Toile plein(int couleur, double... p) {
			int n = p.length / 2;
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
				int dedans = 0;
				for (int s = 0; s < 16; s++) {
					double a = x + (s % 4 + .5) / 4, b = y + (s / 4 + .5) / 4;
					boolean la = false;
					for (int i = 0, j = n - 1; i < n; j = i++) {
						double xi = p[2 * i] * k, yi = p[2 * i + 1] * k, xj = p[2 * j] * k, yj = p[2 * j + 1] * k;
						if (yi > b != yj > b && a < (xj - xi) * (b - yi) / (yj - yi) + xi) la = !la;
					}
					if (la) dedans++;
				}
				if (dedans > 0) point(x, y, couleur, dedans / 16.0);
			}
			return this;
		}

		interface Fond { int en(double x, double y); }

		/** Chaque pixel demande sa couleur (x et y de 0 à 1). */
		Toile fond(Fond f) {
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) point(x, y, f.en((x + .5) / l, (y + .5) / h), 1);
			return this;
		}

		NativeImage image() {
			NativeImage im = new NativeImage(l, h, false);
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
				int i = (y * l + x) * 4;
				float a = c[i + 3];
				int v = Math.round(a * 255) << 24;
				if (a > 0) for (int j = 0; j < 3; j++) v |= Math.clamp(Math.round(c[i + j] / a), 0, 255) << 16 - 8 * j;
				im.setPixel(x, y, v);
			}
			return im;
		}
	}

	/** Mélange deux couleurs 0xAARRGGBB. */
	static int entre(int a, int b, double t) {
		int r = 0;
		for (int d = 24; d >= 0; d -= 8) r |= (int) Math.round((a >>> d & 255) * (1 - t) + (b >>> d & 255) * t) << d;
		return r;
	}
}
