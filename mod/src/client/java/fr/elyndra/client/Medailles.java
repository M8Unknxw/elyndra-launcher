package fr.elyndra.client;

import static fr.elyndra.client.Tera.p;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** De quoi dessiner les succès : une médaille, sa lumière, ses éclats, une bande de nuit. Images : textures/succes/, faites par outils/medailles.py et le site. */
final class Medailles {
	private Medailles() {}
	/** Bronze, argent, or, améthyste (1 à 4) ; 0 : rien encore. */
	static final int[] TEINTES = { 0xFF4A6178, 0xFFE7A271, 0xFFD6E0EE, 0xFFFFD56C, 0xFFC99BFF };
	static final int VIOLET = 0xFFC99BFF;
	private static final java.util.Set<String> CONNUES = java.util.Set.of("niveau", "temps", "quetes", "histoire", "monstres", "creatures", "demesures", "duels", "portes", "tenir", "ensemble", "fond", "seigneurs", "monde", "lieux", "anneaux", "poissons", "insectes",
		"especes", "montures", "pieces", "familiers", "allure", "cuisine", "forge", "etabli", "ville", "mecene", "votes", "forum", "relever", "groupe", "courrier", "boss", "cadeaux", "secret");

	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/" + n + ".png"); }
	static int alpha(int c, double a) { return (int) Math.round(255 * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }

	/** k : pixels d'écran par pixel d'image, à la taille 4. Une famille que ce mod ne connaît pas encore garde la médaille « ? ». */
	static void medaille(GuiGraphicsExtractor g, String cle, int metal, int cx, int cy, double k, int c) {
		int w = p(34 * k), h = p(42 * k);
		g.blit(RenderPipelines.GUI_TEXTURED, image("succes/" + (CONNUES.contains(cle) ? cle : "secret") + "-" + Math.clamp(metal, 1, 4)), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 34, 42, 34, 42, c);
	}
	static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int w, int h, int c) { g.blit(RenderPipelines.GUI_TEXTURED, image("gui/tera/" + quoi), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 256, 256, 256, 256, c); }
	static void rayons(GuiGraphicsExtractor g, int cx, int cy, int t, double tour, int c) {
		g.pose().pushMatrix(); g.pose().translate(cx, cy); g.pose().rotate((float) tour); lueur(g, "rayons", 0, 0, t, t, c); g.pose().popMatrix();
	}
	/** Les lettres des grands noms, plus grandes : k de 4 (31 points de haut) à 8. */
	static int grand(GuiGraphicsExtractor g, String s, int k, int max, int cx, int milieu, int c) {
		FormattedCharSequence t = Component.literal(s).withStyle(x -> x.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "tera_titre_" + k)))).getVisualOrderText();
		var police = Minecraft.getInstance().font;
		if (k > 2 && police.getSplitter().stringWidth(t) * k > max) return grand(g, s, k - 1, max, cx, milieu, c);      // un nom très long : plus petit
		int w = (int) Math.ceil(police.getSplitter().stringWidth(t) * k), x = cx - w / 2, base = (int) Math.round(milieu + .3 * 31 * k / 4.0) - 7 * k;
		for (int[] o : new int[][] { { -2, 1, 0x60 }, { 2, 1, 0x70 }, { 0, 3, 0xA0 }, { 0, 0, 0 } }) {
			g.pose().pushMatrix(); g.pose().translate(x + o[0], base + o[1]); g.pose().scale(k);
			if (o[2] == 0) { g.text(police, t, 0, 0, c, false); g.text(police, t, 0, 0, c & 0xFFFFFF | 0x70000000, false); } else g.text(police, t, 0, 0, o[2] << 24, false);
			g.pose().popMatrix();
		}
		return w;
	}
	static void losange(GuiGraphicsExtractor g, double x, double y, int s, int c) {
		g.pose().pushMatrix(); g.pose().translate((float) x, (float) y); g.pose().rotate((float) (Math.PI / 4)); Suivi.rect(g, -s / 2, -s / 2, s, s, c); g.pose().popMatrix();
	}
	/** Un trait qui s'éteint vers les deux bouts. */
	static void trait(GuiGraphicsExtractor g, int cx, int y, int demi, int t, int c) {
		int n = 48;
		for (int i = 0; i < n; i++) { int a = demi * i / n, b = demi * (i + 1) / n; int q = alpha(c, (c >>> 24) / 255.0 * Math.pow(1 - i / (double) n, 1.3)); g.fill(cx + a, y, cx + b, y + t, q); g.fill(cx - b, y, cx - a, y + t, q); }
	}
	/** Une bande de nuit, pleine au milieu, qui se fond de chaque côté. */
	static void bande(GuiGraphicsExtractor g, int cx, int y, int plein, int fond, int h, int c, double force) {
		g.fill(cx - plein, y, cx + plein, y + h, alpha(c, force));
		int n = 40;
		for (int i = 0; i < n; i++) { double u = (i + .5) / n, k = 1 - u * u * (3 - 2 * u); int a = plein + fond * i / n, b = plein + fond * (i + 1) / n, q = alpha(c, force * k); g.fill(cx + a, y, cx + b, y + h, q); g.fill(cx - b, y, cx - a, y + h, q); }
	}
	private static double hasard(int i, int k) { double a = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453; return a - Math.floor(a); }
	/** Des éclats qui partent en rond, et des étoiles qui scintillent. u : où en est l'éclat (0 à 1). À poser ensuite (Quads.poser). */
	static void eclats(Quads quads, int cx, int cy, double r, double u, int teinte, int n, double force) {
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * (i + hasard(i, 1) * .8) / n, v = .55 + .75 * hasard(i, 2), d = r * (.42 + v * Math.pow(u, .55)), x = cx + Math.cos(a) * d, y = cy + Math.sin(a) * d * .86 + 26 * u * u, al = Math.pow(1 - u, .7) * (.5 + .5 * hasard(i, 3)) * force;
			if (i % 3 == 0) quads.image(Quads.TRAIT, x, y, p(9 + 14 * v), p(7), a, Quads.teinte(teinte & 0xFFFFFF, al, .6));
			else if (i % 3 == 1) { double s = p(6 + 9 * hasard(i, 4)); quads.image(Quads.CASES[50], x, y, s * 1.6, s * 1.6, 0, Quads.teinte(0xFFFFFF, al, true)); }
			else { double s = p(2.4); quads.image(Quads.CASES[40], x, y, s * 3, s * 3, 0, Quads.teinte(teinte & 0xFFFFFF, al * .7, true)); quads.image(Quads.PLEIN, x, y, s * .6, s * .6, Math.PI / 4, Quads.teinte(0xFFF6D8, al, true)); }
		}
	}
}
