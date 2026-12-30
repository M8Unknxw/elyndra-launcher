package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** La bannière d'une ville : la même que sur le site (inclus/villes.php), calculée d'après son numéro. 14 sur 20 petits carrés, douze couleurs, dix dessins. */
final class Blason {
	private Blason() {}
	private static final int[][] COULEURS = { { 0x7A4FD0, 0xF0D79A }, { 0xA82A3C, 0xF6E7C8 }, { 0x1F6F8F, 0xD6FBFF }, { 0x2F7A45, 0xFFE07A }, { 0xC9772A, 0x3A1A10 }, { 0x2C2C54, 0x9FF5E8 }, { 0x8C2F6B, 0xFFD0EA }, { 0x4A5568, 0xF0D79A }, { 0xB03A2E, 0xFFC93C }, { 0x24506E, 0xF4FFFF }, { 0x5B3A1E, 0xFFCF7A }, { 0x3D1E6D, 0xC9A4FF } };
	/** Dix dessins de 8 sur 10, une ligne = un octet. */
	private static final int[][] DESSINS = {
		{ 0, 0x18, 0x3C, 0x66, 0xC3, 0x18, 0x3C, 0x66, 0xC3, 0 }, { 0x18, 0x18, 0x18, 0x18, 0xFF, 0xFF, 0x18, 0x18, 0x18, 0x18 }, { 0, 0x18, 0x18, 0xFF, 0x7E, 0x3C, 0x7E, 0x66, 0x42, 0 }, { 0, 0x38, 0x60, 0xC0, 0xC0, 0xC0, 0xC0, 0x60, 0x38, 0 },
		{ 0xF0, 0xF0, 0xF0, 0xF0, 0xF0, 0x0F, 0x0F, 0x0F, 0x0F, 0x0F }, { 0, 0x99, 0xBD, 0xFF, 0xFF, 0xFF, 0xFF, 0x7E, 0, 0 }, { 0x81, 0xC3, 0x66, 0x3C, 0x18, 0x18, 0x3C, 0x66, 0xC3, 0x81 }, { 0, 0x18, 0x3C, 0x3C, 0x7E, 0x7E, 0x3C, 0x18, 0x18, 0 },
		{ 0, 0xFF, 0, 0xFF, 0, 0xFF, 0, 0xFF, 0, 0 }, { 0, 0x24, 0x7E, 0xDB, 0xFF, 0x7E, 0x24, 0x42, 0, 0 } };
	private static final int GARDES = 160;
	private static final Map<String, Identifier> FAITS = new LinkedHashMap<>(16, .75F, true);
	private static int numero;

	/** Les 14 x 20 carrés, 0xAARRGGBB. ville 0 : « pas encore de ville », grise et sans dessin. */
	static int[] carres(int ville) {
		int h = 0;
		try {
			byte[] b = MessageDigest.getInstance("SHA-256").digest((Math.max(1, ville) + "|elyndra").getBytes(StandardCharsets.UTF_8));
			h = (b[0] & 255) << 20 | (b[1] & 255) << 12 | (b[2] & 255) << 4 | (b[3] & 255) >> 4;
		} catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
		int[] c = COULEURS[h % 12], m = DESSINS[h / 12 % 10], o = new int[280];
		int nuit = 0xFF0C0710, a = 0xFF000000 | c[0];
		for (int[] r : new int[][] { { 0, 0, 14, 2, nuit }, { 1, 2, 12, 15, nuit }, { 2, 17, 4, 2, nuit }, { 8, 17, 4, 2, nuit }, { 2, 17, 10, 1, nuit }, { 0, 0, 14, 1, 0xFFA8731F }, { 1, 0, 12, 1, 0xFFFFD76A }, { 0, 1, 1, 1, 0xFFFFD76A }, { 13, 1, 1, 1, 0xFFFFD76A }, { 2, 2, 10, 14, a }, { 2, 16, 4, 1, a }, { 8, 16, 4, 1, a }, { 3, 17, 3, 1, a }, { 8, 17, 3, 1, a } })
			for (int y = r[1]; y < r[1] + r[3]; y++) for (int x = r[0]; x < r[0] + r[2]; x++) o[y * 14 + x] = r[4];
		for (int y = 2; y < 16; y++) { o[y * 14 + 2] = Suivi.melange(o[y * 14 + 2], 0xFFFFFFFF, .16); o[y * 14 + 11] = Suivi.melange(o[y * 14 + 11], 0xFF000000, .22); }
		for (int x = 2; x < 12; x++) o[2 * 14 + x] = Suivi.melange(o[2 * 14 + x], 0xFF000000, .22);
		if (ville > 0) { for (int y = 0; y < 10; y++) for (int x = 0; x < 8; x++) if ((m[y] >> 7 - x & 1) != 0) o[(y + 4) * 14 + x + 3] = 0xFF000000 | c[1]; }
		else for (int i = 0; i < o.length; i++) if (o[i] != 0) { int g = (int) (((o[i] >> 16 & 255) * .3 + (o[i] >> 8 & 255) * .59 + (o[i] & 255) * .11) * .75) + 20; o[i] = 0xFF000000 | g << 16 | g << 8 | g; }
		return o;
	}

	/** grand : 56 sur 80 en mesures du croquis ; sinon 28 sur 40. */
	static void dessiner(GuiGraphicsExtractor g, int ville, int x, int y, boolean grand) {
		int w = Math.max(14, Suivi.p(grand ? 56 : 28)), h = Math.max(20, Suivi.p(grand ? 80 : 40));
		Identifier id = FAITS.computeIfAbsent(ville + "/" + w, k -> creer(ville, w, h));
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0F, 0F, w, h, w, h, w, h, 0xFFFFFFFF);
		if (FAITS.size() > GARDES) { var i = FAITS.entrySet().iterator(); Identifier vieux = i.next().getValue(); i.remove(); Minecraft.getInstance().getTextureManager().release(vieux); }
	}
	/** Réduit ou agrandi à la taille exacte : chaque pixel prend la moyenne des carrés qu'il couvre. */
	private static Identifier creer(int ville, int w, int h) {
		int[] c = carres(ville);
		NativeImage im = new NativeImage(w, h, false);
		int n = 6;
		for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
			int r = 0, v = 0, b = 0, a = 0;
			for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
				int q = c[(int) ((y + (j + .5) / n) * 20 / h) * 14 + (int) ((x + (i + .5) / n) * 14 / w)];
				if (q == 0) continue;
				r += q >> 16 & 255; v += q >> 8 & 255; b += q & 255; a++;
			}
			im.setPixel(x, y, a == 0 ? 0 : a * 255 / (n * n) << 24 | r / a << 16 | v / a << 8 | b / a);
		}
		Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "blason/" + numero++);
		Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Elyndra : blason", im));
		return id;
	}
}
