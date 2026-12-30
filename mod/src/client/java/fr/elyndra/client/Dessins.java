package fr.elyndra.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/**
 * Les objets d'Elyndra dans les menus, d'après leur modèle (« elyndra:sort_boule_de_feu ») : l'image est lue dans le pack du serveur, déjà chargé. Rien n'est copié dans le mod.
 * Une image plate est dessinée au pixel près, à toute taille, en couleur ou éteinte. Un modèle en relief, ou inconnu, est dessiné par le jeu comme dans un sac.
 */
final class Dessins {
	private Dessins() {}

	/** L'image plate d'un modèle : où elle est, son côté, sa hauteur totale (une animation empile ses images). */
	private record Plat(Identifier image, int cote, int haut) {}
	private static final Map<String, @Nullable Plat> PLATS = new HashMap<>();
	private static final Map<String, ItemStack> OBJETS = new HashMap<>();
	private static @Nullable Object pack;

	/** taille : en mesures du croquis. eteint : gris sombre (pas encore à soi). */
	static void objet(GuiGraphicsExtractor g, String modele, int cx, int cy, int taille, boolean eteint) {
		int t = Suivi.p(taille);
		Plat p = plat(modele);
		if (p != null) {
			// un nombre entier de pixels d'écran par pixel d'image quand ça tombe presque juste : jamais de colonne plus large qu'une autre
			int k = Math.max(1, (t + p.cote / 4) / p.cote), c = p.cote * k;
			if (c < t * .8 || c > t * 1.13) c = t;
			g.blit(RenderPipelines.GUI_TEXTURED, p.image, cx - c / 2, cy - c / 2, 0F, 0F, c, c, p.cote, p.cote, p.cote, p.haut, eteint ? 0xFF4A5766 : 0xFFFFFFFF);
			return;
		}
		ItemStack s = OBJETS.computeIfAbsent(modele, Dessins::creer);
		float[] m = TAILLES.computeIfAbsent(modele, k -> mesurer(s));
		objet(g, s, cx - Math.round(m[1] * t * m[0]), cy + Math.round(m[2] * t * m[0]), Math.round(taille * m[0]));
		if (eteint) { g.nextStratum(); Suivi.rect(g, cx - t / 2, cy - t / 2, t, t, 0xA00A131E); }
	}
	static void objet(GuiGraphicsExtractor g, ItemStack s, int cx, int cy, int taille) {
		int t = Suivi.p(taille);
		g.pose().pushMatrix();
		g.pose().translate(cx - t / 2F, cy - t / 2F);
		g.pose().scale(t / 16F);
		g.fakeItem(s, 0, 0);
		g.pose().popMatrix();
	}
	/** Un objet pas encore trouvé : sa seule silhouette, d'une couleur, comme sur les croquis. En relief ou inconnu : dessiné puis éteint. */
	static void ombre(GuiGraphicsExtractor g, String modele, int cx, int cy, int taille, int c) {
		Plat p = plat(modele);
		if (p == null) { objet(g, modele, cx, cy, taille, true); return; }
		Plat o = OMBRES.computeIfAbsent(modele, m -> silhouette(p));
		int t = Suivi.p(taille), k = Math.max(1, (t + p.cote / 4) / p.cote), l = p.cote * k;
		if (l < t * .8 || l > t * 1.13) l = t;
		g.blit(RenderPipelines.GUI_TEXTURED, o.image, cx - l / 2, cy - l / 2, 0F, 0F, l, l, o.cote, o.cote, o.cote, o.haut, c);
	}
	private static final Map<String, Plat> OMBRES = new HashMap<>();
	private static Plat silhouette(Plat p) {
		try (InputStream in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(p.image).open(); NativeImage n = NativeImage.read(in)) {
			NativeImage b = new NativeImage(p.cote, p.cote, true);
			for (int y = 0; y < p.cote; y++) for (int x = 0; x < p.cote; x++) if (n.getPixel(x, y) >>> 24 > 60) b.setPixel(x, y, 0xFFFFFFFF);
			Identifier i = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "ombre/" + p.image.getNamespace() + "/" + p.image.getPath());
			Minecraft.getInstance().getTextureManager().register(i, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Elyndra : ombre", b));
			return new Plat(i, p.cote, p.cote);
		} catch (IOException | RuntimeException e) { return p; }
	}

	private record Lueur(Identifier image, int cote) {}
	private static final Map<String, @Nullable Lueur> LUEURS = new HashMap<>();
	private static final int LUEURS_MAX = 600;
	private static long peintes;
	private static int combien;
	/**
	 * La même ombre, comme l'aperçu en grand (Ombre) : une nuit à peine teintée, un liseré et une lueur de la couleur donnée. Faite au pixel de l'écran, une fois par taille ;
	 * quelques-unes par image seulement, pour que rien ne saccade. En attendant, l'ombre simple.
	 */
	static void ombre(GuiGraphicsExtractor g, String modele, int cx, int cy, int taille, int c, int rarete) {
		Plat p = plat(modele);
		if (p == null) { ombre(g, modele, cx, cy, taille, c); return; }
		int t = Suivi.p(taille), k = Math.max(1, (t + p.cote / 4) / p.cote), l = p.cote * k;
		if (l < t * .8 || l > t * 1.13) l = t;
		String cle = modele + " " + l + " " + rarete;
		if (!LUEURS.containsKey(cle)) {
			long ici = Echange.maintenant();
			if (ici - peintes > 12) { peintes = ici; combien = 0; }
			if (combien++ >= 4 || l > 512) { ombre(g, modele, cx, cy, taille, c); return; }
			if (LUEURS.size() >= LUEURS_MAX) rendre();
			LUEURS.put(cle, peindre(p, cle, l, rarete, t / (double) taille));
		}
		Lueur u = LUEURS.get(cle);
		if (u == null) { ombre(g, modele, cx, cy, taille, c); return; }
		g.blit(RenderPipelines.GUI_TEXTURED, u.image, cx - u.cote / 2, cy - u.cote / 2, 0F, 0F, u.cote, u.cote, u.cote, u.cote, u.cote, u.cote, 0xFFFFFFFF);
	}
	private static @Nullable Lueur peindre(Plat p, String cle, int l, int rarete, double mesure) {
		try (InputStream in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(p.image).open(); NativeImage n = NativeImage.read(in)) {
			boolean grand = l > 70 * mesure;
			double s = Math.max(.6, mesure * (grand ? 1.5 : 1));
			int m = (int) Math.ceil(6 * s), c = l + 2 * m, r = m;
			boolean[] plein = new boolean[c * c];
			for (int y = 0; y < l; y++) for (int x = 0; x < l; x++) plein[(y + m) * c + x + m] = n.getPixel(x * p.cote / l, y * p.cote / l) >>> 24 > 60;
			double cr = (rarete >> 16 & 255) / 255.0, cv = (rarete >> 8 & 255) / 255.0, cb = (rarete & 255) / 255.0;
			NativeImage b = new NativeImage(c, c, true);
			for (int y = 0; y < c; y++) for (int x = 0; x < c; x++) {
				boolean la = plein[y * c + x];
				int d2 = r * r + 1;                                                 // le plus proche de l'autre côté du bord
				for (int j = Math.max(0, y - r); j <= Math.min(c - 1, y + r); j++) for (int i = Math.max(0, x - r); i <= Math.min(c - 1, x + r); i++)
					if (plein[j * c + i] != la) d2 = Math.min(d2, (i - x) * (i - x) + (j - y) * (j - y));
				double d = Math.sqrt(d2);
				if (!la) { double a = (grand ? .36 : .20) * Math.exp(-(d - 1) / (2.2 * s)) * Math.clamp((r + 1 - d) / 2, 0, 1); b.setPixel(x, y, (int) (a * 255) << 24 | rarete & 0xFFFFFF); continue; }
				double bas = (y - m) / (double) l, e = (grand ? .66 : .40) * Math.clamp(1.4 * s - d + 1, 0, 1) + (grand ? .32 : .24) * Math.exp(-(d - 1) / (3 * s)), t = .17 * (1 - .4 * bas) + e;
				b.setPixel(x, y, 0xFF000000 | octet(.055 + cr * t) << 16 | octet(.075 + cv * t) << 8 | octet(.12 + cb * t));
			}
			Identifier i = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "lueur/" + Integer.toHexString(cle.hashCode()) + "_" + LUEURS.size());
			Minecraft.getInstance().getTextureManager().register(i, new net.minecraft.client.renderer.texture.DynamicTexture(() -> "Elyndra : lueur", b));
			return new Lueur(i, c);
		} catch (IOException | RuntimeException e) { ElyndraClient.LOG.debug("Pas de lueur pour {}", cle, e); return null; }
	}
	private static int octet(double d) { return (int) Math.round(255 * Math.clamp(d, 0, 1)); }
	/** Rend les images des lueurs : le menu est fermé, ou le pack a changé. */
	static void rendre() {
		for (Lueur u : LUEURS.values()) if (u != null) Minecraft.getInstance().getTextureManager().release(u.image);
		LUEURS.clear();
	}
	/** Pour les essais. */
	static int lueurs() { return LUEURS.size(); }

	private static final Map<String, float[]> TAILLES = new HashMap<>();
	/** Un modèle qui déborde exprès de sa case (les grandes images des fenêtres du serveur) : de combien le réduire, et où est son milieu. */
	private static float[] mesurer(ItemStack s) {
		try {
			var e = new net.minecraft.client.renderer.item.ItemStackRenderState();
			Minecraft mc = Minecraft.getInstance();
			mc.getItemModelResolver().updateForTopItem(e, s, net.minecraft.world.item.ItemDisplayContext.GUI, mc.level, null, 0);
			if (!e.isOversizedInGui()) return new float[] { 1, 0, 0 };
			var b = e.getModelBoundingBox();
			double c = Math.max(b.getXsize(), b.getYsize());
			if (c <= 1.05 || c > 20) return new float[] { 1, 0, 0 };
			return new float[] { (float) (1 / c), (float) b.getCenter().x, (float) b.getCenter().y };
		} catch (RuntimeException e) { return new float[] { 1, 0, 0 }; }
	}

	private static ItemStack creer(String modele) {
		Identifier i = Identifier.tryParse(modele);
		if (i == null) return ItemStack.EMPTY;
		if (i.getNamespace().equals("minecraft")) return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(i));
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, i);
		return s;
	}

	private static @Nullable Plat plat(String modele) {
		Object la = Minecraft.getInstance().getResourceManager();
		if (la != pack) { pack = la; PLATS.clear(); OMBRES.clear(); TAILLES.clear(); rendre(); }
		if (!PLATS.containsKey(modele)) {
			Plat p = null;
			try { p = chercher(modele); } catch (IOException | RuntimeException e) { ElyndraClient.LOG.debug("Pas d'image plate pour {}", modele, e); }
			PLATS.put(modele, p);
		}
		return PLATS.get(modele);
	}
	private static final Map<String, Identifier> NOMS = new HashMap<>();
	private static @Nullable Object nomsDe;
	/**
	 * Le fichier d'une image citée par un modèle. Le pack du serveur est protégé par ItemsAdder : ses modèles disent « ia:357 », et seule la table des planches du jeu
	 * (atlases/items, atlases/blocks) sait quel fichier c'est. Sans elle, l'image était introuvable et le jeu dessinait l'objet trois fois trop grand.
	 */
	static Identifier fichier(String image) {
		Identifier i = Identifier.parse(image), f = i.withPath(p -> "textures/" + p + ".png");
		var pack = Minecraft.getInstance().getResourceManager();
		if (pack.getResource(f).isPresent()) return f;
		if (nomsDe != pack) {
			nomsDe = pack;
			NOMS.clear();
			for (String a : new String[] { "blocks", "items" }) for (Resource r : pack.getResourceStack(Identifier.withDefaultNamespace("atlases/" + a + ".json"))) try (Reader l = r.openAsReader()) {
				for (JsonElement e : JsonParser.parseReader(l).getAsJsonObject().getAsJsonArray("sources")) {
					JsonObject o = e.getAsJsonObject();
					if (o.has("resource") && o.has("sprite")) NOMS.put(o.get("sprite").getAsString(), Identifier.parse(o.get("resource").getAsString()).withPath(p -> "textures/" + p + ".png"));
				}
			} catch (IOException | RuntimeException e) { ElyndraClient.LOG.debug("Planche d'images illisible : {}", a, e); }
		}
		return NOMS.getOrDefault(i.toString(), f);
	}

	/** Ce qui est vraiment dessiné dans une image plate, en blocs autour de son milieu : {x0, y0, x1, y1}, y vers le haut. L'image entière si on ne sait pas. */
	static double[] plein(String modele) {
		double[] r = { -.5, -.5, .5, .5 };
		Plat p = plat(modele);
		if (p == null) return r;
		try (InputStream in = Minecraft.getInstance().getResourceManager().getResourceOrThrow(p.image).open(); NativeImage n = NativeImage.read(in)) {
			int x0 = p.cote, y0 = p.cote, x1 = 0, y1 = 0;
			for (int y = 0; y < p.cote; y++) for (int x = 0; x < p.cote; x++) if (n.getPixel(x, y) >>> 24 > 25) { x0 = Math.min(x0, x); x1 = Math.max(x1, x + 1); y0 = Math.min(y0, y); y1 = Math.max(y1, y + 1); }
			double c = p.cote;
			return x1 <= x0 ? r : new double[] { x0 / c - .5, .5 - y1 / c, x1 / c - .5, .5 - y0 / c };
		} catch (IOException | RuntimeException e) { return r; }
	}
	/** Le pack a été rechargé. */
	static void oublier() { PLATS.clear(); OMBRES.clear(); rendre(); TAILLES.clear(); nomsDe = null; }

	private static @Nullable Plat chercher(String modele) throws IOException {
		Identifier i = Identifier.tryParse(modele);
		if (i == null || i.getNamespace().equals("minecraft")) return null;
		JsonObject o = lire(i.withPath(p -> "items/" + p + ".json"));
		if (o == null || !(o.get("model") instanceof JsonObject m) || !m.has("model")) return null;
		String suite = m.get("model").getAsString(), image = null;
		for (int k = 0; k < 6 && suite != null; k++) {
			Identifier q = Identifier.parse(suite);
			if (q.getPath().startsWith("builtin/")) break;
			JsonObject x = lire(q.withPath(p -> "models/" + p + ".json"));
			if (x == null) break;
			if (x.has("elements")) { image = plaque(x); if (image == null) return null; break; }
			if (image == null && x.get("textures") instanceof JsonObject t) {
				if (t.has("layer1")) return null;
				JsonElement e = t.get("layer0");
				if (e instanceof JsonObject s) e = s.get("sprite");
				if (e != null) image = e.getAsString();
			}
			suite = x.has("parent") ? x.get("parent").getAsString() : null;
		}
		if (image == null || image.startsWith("#")) return null;
		Identifier f = fichier(image);
		Resource r = Minecraft.getInstance().getResourceManager().getResource(f).orElse(null);
		if (r == null) return null;
		try (InputStream in = r.open(); NativeImage n = NativeImage.read(in)) {
			return n.getHeight() < n.getWidth() ? null : new Plat(f, n.getWidth(), n.getHeight());
		}
	}
	/** Un modèle fait d'une seule plaque entière (les slimes : une image, grossie trois fois dans un sac) est une image plate. */
	private static @Nullable String plaque(JsonObject x) {
		var l = x.getAsJsonArray("elements");
		if (l.size() != 1 || !(x.get("textures") instanceof JsonObject t)) return null;
		JsonObject e = l.get(0).getAsJsonObject();
		var a = e.getAsJsonArray("from"); var b = e.getAsJsonArray("to");
		if (a.get(0).getAsDouble() != 0 || a.get(1).getAsDouble() != 0 || b.get(0).getAsDouble() != 16 || b.get(1).getAsDouble() != 16 || a.get(2).getAsDouble() != b.get(2).getAsDouble()) return null;
		for (var f : e.getAsJsonObject("faces").entrySet()) { String c = f.getValue().getAsJsonObject().get("texture").getAsString().replace("#", ""); if (t.has(c)) return t.get(c).getAsString(); }
		return null;
	}
	private static @Nullable JsonObject lire(Identifier f) throws IOException {
		Resource r = Minecraft.getInstance().getResourceManager().getResource(f).orElse(null);
		if (r == null) return null;
		try (Reader l = r.openAsReader()) { return JsonParser.parseReader(l).getAsJsonObject(); }
	}
}
