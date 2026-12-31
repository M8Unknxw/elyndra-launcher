package fr.elyndra.client;

import static fr.elyndra.client.Tera.p;

import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Le cadre d'une boutique, dans la matière de celui qui la tient : broderie, corde, bambou, cuir... Le même nom que son ambiance. Dessins : outils/cadres.py. */
final class Cadre {
	private Cadre() {}
	private static final Set<String> CONNUS = Set.of("cles", "ombre", "hotte", "veille", "aurore", "portail", "golem", "trempe", "eau", "insectes", "forge", "elfe", "potions", "taverne", "meubles", "comptoir");
	static boolean connu(String nom) { return CONNUS.contains(nom); }
	/** Un gros pixel du cadre, en pixels de l'écran : toujours un nombre entier, pour rester net. */
	static int pas() { return Math.max(1, (int) Math.round(p(1000) * 3.5 / 1000)); }
	/** Son épaisseur, tout autour de la fenêtre. */
	static int epais() { return 6 * pas(); }

	private static void morceau(GuiGraphicsExtractor g, Identifier i, int x, int y, int u, int v, int w, int h, int z, int c) { g.blit(RenderPipelines.GUI_TEXTURED, i, x, y, (float) u, (float) v, w * z, h * z, w, h, 128, 128, c); }
	/** Un morceau dont la fin peut être coupée : l, son vrai bout en pixels de l'écran. */
	private static void bout(GuiGraphicsExtractor g, Identifier i, int x, int y, int u, int v, int l, boolean debout, int z) {
		int n = Math.ceilDiv(l, z);                                              // en gros pixels ; ce qui dépasse passe sous le coin
		if (debout) morceau(g, i, x, y, u, v, 6, n, z, -1); else morceau(g, i, x, y, u, v, n, 6, z, -1);
	}

	/** Autour de (x, y, w, h). coins : les coins et l'emblème du haut. */
	static void autour(GuiGraphicsExtractor g, String nom, int x, int y, int w, int h, int z, boolean coins) {
		Identifier i = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/cadre/" + nom + ".png");
		int e = 6 * z, l = 88 * z, x0 = x - e, y0 = y - e, lw = w + 2 * e;
		for (int a = 0; a < h; a += l) { int r = Math.min(l, h - a); bout(g, i, x0, y + a, 96, 0, r, true, z); bout(g, i, x + w, y + a, 104, 0, r, true, z); }
		for (int a = 0; a < lw; a += l) { int r = Math.min(l, lw - a); bout(g, i, x0 + a, y0, 0, 0, r, false, z); bout(g, i, x0 + a, y + h, 0, 8, r, false, z); }
		if (!coins) return;
		int k = 16 * z, m = e / 2;
		for (int q = 0; q < 4; q++) morceau(g, i, (q % 2 == 0 ? x - m : x + w + m) - k / 2, (q < 2 ? y - m : y + h + m) - k / 2, 16 * q, 16, 16, 16, z, -1);
		morceau(g, i, x + w / 2 - 12 * z, y - m - 12 * z, 64, 16, 24, 24, z, -1);
	}
	/** Un filet dans sa matière, sous le nom de celui qui parle : il s'efface vers la droite. */
	static void filet(GuiGraphicsExtractor g, String nom, int x, int y, int w) {
		int z = pas(), l = 4 * z;
		Identifier i = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/cadre/" + nom + ".png");
		for (int a = 0; a + l <= w; a += l) {
			double k = Math.min(1, (w - a) / (.75 * w));
			morceau(g, i, x + a, y, a / z % 88, 0, 4, 6, z, (int) (255 * k * k) << 24 | 0xFFFFFF);
		}
	}
	/** Son tissu derrière le titre, seulement là où rien n'est écrit : de a à b, il apparaît et s'efface en douceur. */
	static void tissu(GuiGraphicsExtractor g, String nom, int a, int b, int y, int h) {
		int z = pas(), l = 16 * z, fondu = p(90);
		if (b - a < 2 * fondu) return;
		Identifier i = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/cadre/" + nom + ".png");
		g.enableScissor(a, y, b, y + h);
		int pas = 2 * z;
		for (int x = a; x < b; x += pas) {
			double v = Math.min(1, Math.min(x - a, b - x) / (double) fondu);
			int c = (int) (v * 200) << 24 | 0xFFFFFF, u = (x - a) / z % 16;
			if (c >>> 24 < 4) continue;
			for (int q = y; q < y + h; q += l) morceau(g, i, x, q, u, 40, 2, 16, z, c);
		}
		g.disableScissor();
	}
}
