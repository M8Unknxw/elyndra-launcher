package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jspecify.annotations.Nullable;

/**
 * Les compagnons, de la petite case au grand portrait, toujours nets : l'icône du pack (image plate ou petit modèle en cubes) est redessinée une fois à la taille exacte
 * demandée, puis gardée. Une ombre : la même forme, d'une seule couleur. Rien n'est copié dans le mod, tout est lu dans le pack du serveur.
 */
final class Portraits {
	private Portraits() {}
	private static final int OMBRE = 0x1F3347, FIN = 3;                   // FIN : un modèle est calculé trois fois plus grand, puis réduit
	private record Cle(String modele, int cote, boolean ombre) {}
	private record Fait(@Nullable Identifier id, int l, int h) {}
	/** Des pixels : couleur ARVB. */
	private record Pixels(int[] p, int l, int h) {}

	private static final Map<Cle, Fait> FAITS = new HashMap<>();
	private static @Nullable Object pack;
	private static int numero, faits;

	/** À chaque image du jeu, avant de dessiner. */
	static void image() {
		faits = 0;
		Object la = Minecraft.getInstance().getResourceManager();
		if (la != pack || FAITS.size() > 220) { pack = la; vider(); }
	}
	static void vider() { for (Fait f : FAITS.values()) if (f.id != null) Minecraft.getInstance().getTextureManager().release(f.id); FAITS.clear(); }

	/** taille : en mesures du croquis. Au-delà de cent, c'est un grand portrait : il remplit la place au mieux. */
	static void dessiner(GuiGraphicsExtractor g, String modele, int cx, int cy, int taille, boolean ombre) {
		Cle c = new Cle(modele, Suivi.p(taille), ombre);
		Fait f = FAITS.get(c);
		if (f == null) {
			if (++faits > 8) return;                                         // le reste à l'image suivante : pas d'à-coup à l'ouverture
			f = faire(c, taille > 100);
			FAITS.put(c, f);
		}
		if (f.id == null) { Dessins.objet(g, modele, cx, cy, taille > 100 ? taille * 3 / 4 : taille, ombre); return; }
		g.blit(RenderPipelines.GUI_TEXTURED, f.id, cx - f.l / 2, cy - f.h / 2, 0F, 0F, f.l, f.h, f.l, f.h, f.l, f.h, 0xFFFFFFFF);
	}

	private static Fait faire(Cle c, boolean grand) {
		try {
			Pixels p = calculer(c.modele, c.cote, grand);
			if (p == null) return new Fait(null, 0, 0);
			NativeImage im = new NativeImage(p.l, p.h, true);
			for (int y = 0; y < p.h; y++) for (int x = 0; x < p.l; x++) { int v = p.p[y * p.l + x]; im.setPixel(x, y, c.ombre ? v & 0xFF000000 | OMBRE : v); }
			Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "portrait/" + numero++);
			Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(() -> "Elyndra : " + c.modele, im));
			return new Fait(id, p.l, p.h);
		} catch (IOException | RuntimeException e) {
			ElyndraClient.LOG.debug("Portrait de {}", c.modele, e);
			return new Fait(null, 0, 0);
		}
	}

	private static @Nullable Pixels calculer(String modele, int cote, boolean grand) throws IOException {
		Identifier i = Identifier.tryParse(modele);
		if (i == null || i.getNamespace().equals("minecraft")) return null;
		JsonObject o = json(i.withPath(p -> "items/" + p + ".json"));
		if (o == null || !(o.get("model") instanceof JsonObject m) || !m.has("model")) return null;
		String suite = m.get("model").getAsString();
		Map<String, String> images = new HashMap<>();
		JsonArray cubes = null;
		JsonObject vue = null;
		for (int k = 0; k < 8 && suite != null; k++) {
			Identifier q = Identifier.parse(suite);
			JsonObject x = q.getPath().startsWith("builtin/") ? null : json(q.withPath(p -> "models/" + p + ".json"));
			if (x == null) break;
			if (x.get("textures") instanceof JsonObject t) for (String s : t.keySet()) { JsonElement e = t.get(s); if (e instanceof JsonObject z) e = z.get("sprite"); if (e != null) images.putIfAbsent(s, e.getAsString()); }
			if (cubes == null && x.get("elements") instanceof JsonArray a) cubes = a;
			if (vue == null && x.get("display") instanceof JsonObject d && d.get("gui") instanceof JsonObject v) vue = v;
			suite = x.has("parent") ? x.get("parent").getAsString() : null;
		}
		if (cubes != null) return cubes(cubes, images, vue, cote, grand);
		return images.containsKey("layer0") ? plat(pixels(images, "layer0"), cote, grand) : null;
	}

	// ------------------------------------------------------------------ une image plate

	private static Pixels plat(Pixels s, int cote, boolean grand) {
		if (grand) {
			int x0 = s.l, y0 = s.h, x1 = 0, y1 = 0;
			for (int y = 0; y < s.h; y++) for (int x = 0; x < s.l; x++) if (s.p[y * s.l + x] >>> 24 > 8) { x0 = Math.min(x0, x); x1 = Math.max(x1, x + 1); y0 = Math.min(y0, y); y1 = Math.max(y1, y + 1); }
			if (x1 <= x0) return s;
			int k = Math.max(1, cote / Math.max(x1 - x0, y1 - y0)), l = (x1 - x0) * k, h = (y1 - y0) * k;      // chaque pixel de l'icône fait exactement k pixels de l'écran
			int[] p = new int[l * h];
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) p[y * l + x] = s.p[(y0 + y / k) * s.l + x0 + x / k];
			return new Pixels(p, l, h);
		}
		int k = Math.max(1, (cote + s.l / 4) / s.l), c = s.l * k;
		if (c < cote * .88 || c > cote * 1.13) c = cote;
		return reduire(s, c, c);
	}

	/** Change la taille en moyennant les pixels recouverts : pas de colonne plus large qu'une autre. */
	private static Pixels reduire(Pixels s, int l, int h) {
		int[] p = new int[l * h];
		double kx = s.l / (double) l, ky = s.h / (double) h;
		for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
			double x0 = x * kx, x1 = x0 + kx, y0 = y * ky, y1 = y0 + ky, a = 0, r = 0, v = 0, b = 0, n = 0;
			for (int j = (int) y0; j < Math.min(s.h, Math.ceil(y1 - 1e-9)); j++) for (int i = (int) x0; i < Math.min(s.l, Math.ceil(x1 - 1e-9)); i++) {
				double w = (Math.min(x1, i + 1) - Math.max(x0, i)) * (Math.min(y1, j + 1) - Math.max(y0, j));
				int c = s.p[j * s.l + i];
				double t = w * (c >>> 24);
				n += w; a += t; r += t * (c >> 16 & 255); v += t * (c >> 8 & 255); b += t * (c & 255);
			}
			if (a > 0) p[y * l + x] = (int) Math.round(a / n) << 24 | (int) Math.round(r / a) << 16 | (int) Math.round(v / a) << 8 | (int) Math.round(b / a);
		}
		return new Pixels(p, l, h);
	}

	// ------------------------------------------------------------------ un petit modèle en cubes

	/** Une face : son coin haut gauche, vers la droite, vers le bas (x, y à l'écran, z vers nous), son image et sa lumière. */
	private record Face(double[] o, double[] d, double[] b, Pixels im, double[] uv, int tour, double lumiere) {}

	private static @Nullable Pixels cubes(JsonArray cubes, Map<String, String> images, @Nullable JsonObject vue, int cote, boolean grand) throws IOException {
		double[] rot = vue == null ? new double[3] : trois(vue, "rotation", 0), ech = vue == null ? new double[] { 1, 1, 1 } : trois(vue, "scale", 1);
		Map<String, Pixels> lues = new HashMap<>();
		List<Face> faces = new ArrayList<>();
		if (cubes.size() > 800) return null;
		for (JsonElement q : cubes) {
			JsonObject c = q.getAsJsonObject();
			double[] a = trois(c, "from", 0), z = trois(c, "to", 0);
			if (!(c.get("faces") instanceof JsonObject fs)) continue;
			for (String nom : fs.keySet()) {
				double[][] t = switch (nom) {
					case "north" -> new double[][] { { z[0], z[1], a[2] }, { a[0] - z[0], 0, 0 }, { 0, a[1] - z[1], 0 } };
					case "south" -> new double[][] { { a[0], z[1], z[2] }, { z[0] - a[0], 0, 0 }, { 0, a[1] - z[1], 0 } };
					case "east" -> new double[][] { { z[0], z[1], z[2] }, { 0, 0, a[2] - z[2] }, { 0, a[1] - z[1], 0 } };
					case "west" -> new double[][] { { a[0], z[1], a[2] }, { 0, 0, z[2] - a[2] }, { 0, a[1] - z[1], 0 } };
					case "up" -> new double[][] { { a[0], z[1], a[2] }, { z[0] - a[0], 0, 0 }, { 0, 0, z[2] - a[2] } };
					case "down" -> new double[][] { { a[0], a[1], z[2] }, { z[0] - a[0], 0, 0 }, { 0, 0, a[2] - z[2] } };
					default -> null;
				};
				if (t == null) continue;
				JsonObject f = fs.getAsJsonObject(nom);
				String im = f.get("texture").getAsString().substring(1);
				if (!lues.containsKey(im)) lues.put(im, pixels(images, im));
				double[] uv = { 0, 0, 16, 16 };
				if (f.get("uv") instanceof JsonArray u) for (int i = 0; i < 4; i++) uv[i] = u.get(i).getAsDouble();
				double[] o = t[0].clone(), d = t[1], b = t[2];
				if (c.get("rotation") instanceof JsonObject r) {
					double[] p = trois(r, "origin", 8), an = { r.has("x") ? r.get("x").getAsDouble() : 0, r.has("y") ? r.get("y").getAsDouble() : 0, r.has("z") ? r.get("z").getAsDouble() : 0 };
					if (r.has("axis")) an["xyz".indexOf(r.get("axis").getAsString())] = r.get("angle").getAsDouble();
					for (int i = 0; i < 3; i++) o[i] -= p[i];
					tourner(o, an); tourner(d, an); tourner(b, an);
					for (int i = 0; i < 3; i++) o[i] += p[i];
				}
				for (int i = 0; i < 3; i++) { o[i] = (o[i] - 8) * ech[i]; d[i] *= ech[i]; b[i] *= ech[i]; }
				tourner(o, rot); tourner(d, rot); tourner(b, rot);
				o[1] = -o[1]; d[1] = -d[1]; b[1] = -b[1];
				if (d[0] * b[1] - d[1] * b[0] <= 1e-6) continue;                 // vue de dos, ou par la tranche
				double lum = switch (nom) { case "up" -> 1; case "down" -> .55; case "north", "south" -> .88; default -> .74; };
				faces.add(new Face(o, d, b, lues.get(im), uv, f.has("rotation") ? f.get("rotation").getAsInt() : 0, lum));
			}
		}
		if (faces.isEmpty()) return null;
		if (faces.size() == 1 && faces.get(0).im.l == faces.get(0).im.h) return plat(faces.get(0).im, cote, grand);      // une image posée sur une plaque
		double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9;
		for (Face f : faces) for (int i = 0; i < 4; i++) {
			double x = f.o[0] + (i & 1) * f.d[0] + (i >> 1) * f.b[0], y = f.o[1] + (i & 1) * f.d[1] + (i >> 1) * f.b[1];
			x0 = Math.min(x0, x); x1 = Math.max(x1, x); y0 = Math.min(y0, y); y1 = Math.max(y1, y);
		}
		double k = cote * FIN / Math.max(x1 - x0, y1 - y0);
		int l = Math.max(1, (int) Math.ceil((x1 - x0) * k / FIN)) * FIN, h = Math.max(1, (int) Math.ceil((y1 - y0) * k / FIN)) * FIN;
		int[] p = new int[l * h];
		double[] z = new double[l * h];
		Arrays.fill(z, -1e9);
		for (Face f : faces) {
			double ox = (f.o[0] - x0) * k, oy = (f.o[1] - y0) * k, dx = f.d[0] * k, dy = f.d[1] * k, bx = f.b[0] * k, by = f.b[1] * k, det = dx * by - dy * bx;
			int ax = (int) Math.max(0, Math.floor(Math.min(0, dx) + Math.min(0, bx) + ox)), zx = (int) Math.min(l, Math.ceil(Math.max(0, dx) + Math.max(0, bx) + ox)),
				ay = (int) Math.max(0, Math.floor(Math.min(0, dy) + Math.min(0, by) + oy)), zy = (int) Math.min(h, Math.ceil(Math.max(0, dy) + Math.max(0, by) + oy));
			for (int y = ay; y < zy; y++) for (int x = ax; x < zx; x++) {
				double px = x + .5 - ox, py = y + .5 - oy, a = (px * by - py * bx) / det, b = (dx * py - dy * px) / det;
				if (a < 0 || a >= 1 || b < 0 || b >= 1) continue;
				double pr = f.o[2] + a * f.d[2] + b * f.b[2];
				if (pr <= z[y * l + x]) continue;
				double u = f.tour == 90 ? b : f.tour == 180 ? 1 - a : f.tour == 270 ? 1 - b : a, v = f.tour == 90 ? 1 - a : f.tour == 180 ? 1 - b : f.tour == 270 ? a : b;
				int tx = Math.clamp((int) ((f.uv[0] + u * (f.uv[2] - f.uv[0])) / 16 * f.im.l), 0, f.im.l - 1), ty = Math.clamp((int) ((f.uv[1] + v * (f.uv[3] - f.uv[1])) / 16 * f.im.h), 0, f.im.h - 1), c = f.im.p[ty * f.im.l + tx];
				if (c >>> 24 < 26) continue;
				z[y * l + x] = pr;
				p[y * l + x] = c & 0xFF000000 | (int) ((c >> 16 & 255) * f.lumiere) << 16 | (int) ((c >> 8 & 255) * f.lumiere) << 8 | (int) ((c & 255) * f.lumiere);
			}
		}
		return reduire(new Pixels(p, l, h), l / FIN, h / FIN);
	}

	/** Tourne autour des trois axes (degrés) : z d'abord, x à la fin. */
	private static void tourner(double[] v, double[] a) {
		for (int k = 2; k >= 0; k--) {
			if (a[k] == 0) continue;
			double r = Math.toRadians(a[k]), c = Math.cos(r), s = Math.sin(r);
			int i = (k + 1) % 3, j = (k + 2) % 3;
			double p = v[i], q = v[j];
			v[i] = p * c - q * s; v[j] = p * s + q * c;
		}
	}
	private static double[] trois(JsonObject o, String k, double defaut) {
		double[] r = { defaut, defaut, defaut };
		if (o.get(k) instanceof JsonArray a) for (int i = 0; i < 3 && i < a.size(); i++) r[i] = a.get(i).getAsDouble();
		return r;
	}

	// ------------------------------------------------------------------ lecture du pack

	private static Pixels pixels(Map<String, String> images, String nom) throws IOException {
		String s = images.get(nom);
		for (int i = 0; i < 6 && s != null && s.startsWith("#"); i++) s = images.get(s.substring(1));
		if (s == null) throw new IOException("image " + nom);
		Resource r = Minecraft.getInstance().getResourceManager().getResource(Identifier.parse(s).withPath(p -> "textures/" + p + ".png")).orElseThrow(() -> new IOException("image absente"));
		try (InputStream in = r.open(); NativeImage n = NativeImage.read(in)) {
			int l = n.getWidth(), h = n.getHeight() > l && n.getHeight() % l == 0 ? l : n.getHeight();      // une animation : sa première image
			int[] p = new int[l * h];
			for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) p[y * l + x] = n.getPixel(x, y);
			return new Pixels(p, l, h);
		}
	}
	private static @Nullable JsonObject json(Identifier f) throws IOException {
		Resource r = Minecraft.getInstance().getResourceManager().getResource(f).orElse(null);
		if (r == null) return null;
		try (Reader l = r.openAsReader()) { return JsonParser.parseReader(l).getAsJsonObject(); }
	}
}
