package fr.elyndra.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.elyndra.client.mixin.GuiGraphicsAccessor;
import java.io.InputStream;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Des centaines d'étincelles, de flammes et de formes posées d'un seul coup sur l'interface : une seule image (dragon/effets.png), un seul envoi à la carte graphique.
 * « lumière » : la couleur s'ajoute à ce qui est derrière, comme du feu.
 */
final class Quads {
	/** Un morceau de l'image, en parts de 0 à 1. */
	record Bout(float u0, float v0, float u1, float v1) {}

	private static final float L = 1024, H = 768;
	static final Bout[] CASES = new Bout[51];                             // flammes [sorte × 9 + âge × 3 + forme], lueurs 36 à 39, blanc 40, fumées 41 à 43, éclairs 44 à 49, étoile 50
	static final Bout CLE = bout(250, 270, 128, 128), ONDE = bout(382, 270, 128, 128), RAYON = bout(514, 270, 64, 128), TRAIT = bout(582, 270, 64, 24), PLEIN = bout(652, 272, 4, 4);
	/** Les bonus de la fête : XP, butin, récolte, familier, pêche. */
	static final Bout[] BONUS = { bout(1, 520, 120, 120), bout(125, 520, 120, 120), bout(249, 520, 120, 120), bout(373, 520, 120, 120), bout(497, 520, 120, 120) };
	static { for (int i = 0; i < CASES.length; i++) CASES[i] = bout(i % 15 * 66 + 1, i / 15 * 66 + 1, 64, 64); }
	private static Bout bout(int x, int y, int l, int h) { return new Bout((x + .5F) / L, (y + .5F) / H, (x + l - .5F) / L, (y + h - .5F) / H); }

	private static CarteFormes.@Nullable Douce image;

	private float[] p = new float[4096];                                  // x, y, u, v par coin
	private int[] c = new int[1024];
	private int n;                                                        // coins

	static CarteFormes.Douce image() {
		if (image == null) {
			NativeImage im;
			try (InputStream f = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon/effets.png"))) { im = NativeImage.read(f); }
			catch (Exception e) { ElyndraClient.LOG.warn("Images des effets illisibles : {}", e.toString()); im = new NativeImage((int) L, (int) H, true); }
			for (int y = 0; y < im.getHeight(); y++) for (int x = 0; x < im.getWidth(); x++) {
				int v = im.getPixel(x, y), a = v >>> 24;
				im.setPixel(x, y, a << 24 | (v >> 16 & 255) * a / 255 << 16 | (v >> 8 & 255) * a / 255 << 8 | (v & 255) * a / 255);
			}
			image = new CarteFormes.Douce("effets du dragon", im);
			Minecraft.getInstance().getTextureManager().register(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon_effets"), image);
			image.upload();
		}
		return image;
	}

	/** Une couleur 0xRRVVBB prête à poser. */
	static int teinte(int rvb, double alpha, boolean lumiere) { return teinte(rvb, alpha, lumiere ? 0 : 1); }
	/** couvre : 0 la couleur s'ajoute, 1 elle cache ce qui est derrière. Entre les deux, elle reste vive même devant un ciel clair. */
	static int teinte(int rvb, double alpha, double couvre) {
		double a = Math.clamp(alpha, 0, 1);
		int r = (int) Math.round((rvb >> 16 & 255) * a), v = (int) Math.round((rvb >> 8 & 255) * a), b = (int) Math.round((rvb & 255) * a);
		return Math.max(1, (int) Math.round(255 * a * couvre)) << 24 | r << 16 | v << 8 | b;
	}

	private void coin(double x, double y, float u, float v, int couleur) {
		if (n == c.length) { c = Arrays.copyOf(c, n * 2); p = Arrays.copyOf(p, n * 8); }
		int i = n * 4;
		p[i] = (float) x; p[i + 1] = (float) y; p[i + 2] = u; p[i + 3] = v;
		c[n++] = couleur;
	}

	/** Quatre coins, dans l'ordre : haut gauche, bas gauche, bas droite, haut droite. */
	void quatre(Bout b, double x0, double y0, double x1, double y1, double x2, double y2, double x3, double y3, int c0, int c1, int c2, int c3) {
		boolean endroit = (x2 - x0) * (y3 - y1) - (x3 - x1) * (y2 - y0) <= 0;  // vue de dos, une forme ne se dessine pas : on la retourne
		coin(x0, y0, b.u0, b.v0, c0);
		if (endroit) coin(x1, y1, b.u0, b.v1, c1); else coin(x3, y3, b.u1, b.v0, c3);
		coin(x2, y2, b.u1, b.v1, c2);
		if (endroit) coin(x3, y3, b.u1, b.v0, c3); else coin(x1, y1, b.u0, b.v1, c1);
	}

	/** Une image, son milieu en x, y, tournée. l et h : la moitié de sa taille. */
	void image(Bout b, double x, double y, double l, double h, double angle, int couleur) {
		double co = angle == 0 ? 1 : Math.cos(angle), si = angle == 0 ? 0 : Math.sin(angle), ax = l * co, ay = l * si, bx = -h * si, by = h * co;
		quatre(b, x - ax - bx, y - ay - by, x - ax + bx, y - ay + by, x + ax + bx, y + ay + by, x + ax - bx, y + ay - by, couleur, couleur, couleur, couleur);
	}

	int combien() { return n / 4; }

	void poser(GuiGraphicsExtractor g) {
		if (n == 0) return;
		CarteFormes.Douce i = image();
		((GuiGraphicsAccessor) g).elyndra$etat().addGuiElement(new Etat(new Matrix3x2f(g.pose()), p, c, n, TextureSetup.singleTexture(i.getTextureView(), i.getSampler()), new ScreenRectangle(0, 0, g.guiWidth(), g.guiHeight())));
		p = new float[p.length]; c = new int[c.length]; n = 0;            // l'ancien tableau reste à l'image en cours
	}

	private record Etat(Matrix3x2f pose, float[] p, int[] c, int n, TextureSetup textureSetup, ScreenRectangle bounds) implements GuiElementRenderState {
		@Override public void buildVertices(VertexConsumer v) {
			for (int i = 0, j = 0; i < n; i++, j += 4) v.addVertexWith2DPose(pose, p[j], p[j + 1]).setUv(p[j + 2], p[j + 3]).setColor(c[i]);
		}
		@Override public RenderPipeline pipeline() { return RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA; }
		@Override public @Nullable ScreenRectangle scissorArea() { return null; }
	}
}
