package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * La carte transparente, faite à partir des morceaux du site : l'eau est retirée, les couleurs pâlissent, un trait clair suit les côtes, et tout s'efface en rond vers le bord.
 * Une seule petite texture (un pixel pour deux blocs), refaite hors du fil d'affichage quand le joueur avance de deux blocs, zoome, ou qu'un morceau arrive.
 */
final class CarteVerre {
	/** La texture : combien de pixels de rayon, et le bloc de son pixel du milieu. vide : rien d'exploré par ici. */
	record Vue(int rayon, int x, int z, String monde, boolean vide) {}

	static final int RAYON_MAX = 126, COTE = 2 * RAYON_MAX + 1;
	static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "carte_verre");
	private static final int MARES = 40, ILOTS = 12;                      // en dessous, une mare reste de la terre, et un îlot disparaît

	private static @Nullable DynamicTexture texture;
	private static @Nullable Vue vue;
	private static String demande = "";
	private static long enCours;                                          // depuis quand on calcule (0 : rien). Une réponse perdue ne bloque pas plus de cinq secondes

	private CarteVerre() {}

	/** Ce qui est prêt à être dessiné (peut dater d'un instant). */
	static @Nullable Vue vue() { return vue; }

	static void oublier() {
		if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
		texture = null;
		vue = null;
		demande = "";
		enCours = 0;
	}

	/** Demande l'image autour de ce bloc. rayon : en pixels de deux blocs. Fil d'affichage. */
	static void suivre(String monde, double bx, double bz, int rayon) {
		int r = Math.clamp(rayon, 20, RAYON_MAX), x = (int) Math.floor(bx / 2), z = (int) Math.floor(bz / 2), v = CarteTerrain.version;
		String cle = monde + "|" + x + "|" + z + "|" + r + "|" + v;
		if (enCours != 0 && System.nanoTime() - enCours < 5_000_000_000L || cle.equals(demande) && enCours == 0) return;
		int a = Math.floorDiv(x - r, 256), b = Math.floorDiv(x + r, 256), c = Math.floorDiv(z - r, 256), d = Math.floorDiv(z + r, 256);
		Map<Long, int[]> m = new HashMap<>();
		for (int i = a; i <= b; i++) for (int j = c; j <= d; j++) { int[] p = CarteTerrain.pixels(monde, i, j); if (p != null) m.put(cle(i, j), p); }
		demande = cle;
		enCours = System.nanoTime();
		CarteTerrain.calculer(() -> {
			int[] p = null;
			try { p = faire(m, x, z, r); } catch (RuntimeException e) { ElyndraClient.LOG.warn("Carte transparente : {}", e.toString()); }
			int[] f = p;
			Minecraft.getInstance().execute(() -> {
				enCours = 0;
				if (f != null && !demande.isEmpty()) poser(f, new Vue(r, x, z, monde, m.isEmpty()));
			});
		});
	}

	private static long cle(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }

	private static void poser(int[] p, Vue v) {
		if (texture == null) {
			texture = new DynamicTexture(() -> "Elyndra : carte transparente", new NativeImage(256, 256, true));
			Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
		}
		NativeImage im = texture.getPixels();
		int n = 2 * v.rayon + 1;
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) im.setPixel(x, y, p[y * n + x]);
		texture.upload();
		vue = v;
	}

	private static int[] faire(Map<Long, int[]> m, int cx, int cz, int r) {
		int n = 2 * r + 1;
		int[] p = new int[n * n];
		byte[] g = new byte[n * n];                                        // 0 inconnu, 1 terre, 2 eau
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int a = cx - r + x, b = cz - r + y;
			int[] t = m.get(cle(Math.floorDiv(a, 256), Math.floorDiv(b, 256)));
			int c = t == null ? 0 : t[Math.floorMod(b, 256) * 256 + Math.floorMod(a, 256)], i = y * n + x;
			if (c >>> 24 < 128) continue;
			p[i] = c;
			int rouge = c >> 16 & 255, vert = c >> 8 & 255, bleu = c & 255;
			g[i] = (byte) (bleu > rouge * 1.25 + 12 && bleu > vert * 1.12 + 8 ? 2 : 1);
		}
		petites(g, n, 2, MARES);
		petites(g, n, 1, ILOTS);
		int[] o = new int[n * n];
		for (int y = 0; y < n; y++) for (int x = 0; x < n; x++) {
			int i = y * n + x;
			if (g[i] != 1) continue;
			double fin = Math.clamp((1 - Math.hypot(x - r, y - r) / r) / .123, 0, 1);
			if (fin <= 0) continue;
			boolean cote = x > 0 && g[i - 1] == 2 || x < n - 1 && g[i + 1] == 2 || y > 0 && g[i - n] == 2 || y < n - 1 && g[i + n] == 2;
			int c = p[i], rouge = c >> 16 & 255, vert = c >> 8 & 255, bleu = c & 255;
			double lu = (rouge * .3 + vert * .59 + bleu * .11) * .45;
			if (cote) o[i] = (int) (190 * fin) << 24 | 0xD2DEDE;
			else o[i] = (int) (150 * fin) << 24 | pale(rouge, lu) << 16 | pale(vert, lu) << 8 | pale(bleu, lu);
		}
		return o;
	}

	private static int pale(int c, double lu) { return Math.min(255, (int) ((c * .55 + lu) * .72 + 58)); }

	/** Les taches d'une sorte trop petites pour compter passent dans l'autre, sauf si elles touchent le bord ou l'inconnu (elles continuent peut-être au-delà). */
	private static void petites(byte[] g, int n, int quoi, int min) {
		boolean[] vu = new boolean[g.length];
		int[] file = new int[g.length];
		for (int d = 0; d < g.length; d++) {
			if (g[d] != quoi || vu[d]) continue;
			int a = 0, b = 0;
			boolean libre = true;
			file[b++] = d;
			vu[d] = true;
			while (a < b) {
				int i = file[a++], x = i % n;
				if (x == 0 || x == n - 1 || i < n || i >= g.length - n) { libre = false; }
				for (int s = 0; s < 4; s++) {
					int j = s == 0 ? i - 1 : s == 1 ? i + 1 : s == 2 ? i - n : i + n;
					if (j < 0 || j >= g.length || s == 0 && x == 0 || s == 1 && x == n - 1) continue;
					if (g[j] == 0) libre = false;
					if (g[j] == quoi && !vu[j]) { vu[j] = true; file[b++] = j; }
				}
			}
			if (libre && b < min) for (int i = 0; i < b; i++) g[file[i]] = (byte) (3 - quoi);
		}
	}
}
