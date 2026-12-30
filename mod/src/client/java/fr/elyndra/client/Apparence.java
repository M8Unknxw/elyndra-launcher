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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import org.jspecify.annotations.Nullable;

/**
 * Un objet tel que le serveur le décrit (ElyndraCore, VueObjet) : sa matière, son modèle, sa teinte. L'image est cherchée dans les packs déjà chargés, au pixel
 * près et à toute taille ; un modèle en relief, teint ou à plusieurs couches est dessiné par le jeu, comme dans un sac.
 */
record Apparence(ItemStack objet, List<Float> nombres, List<String> mots, String cle) {
	static final Apparence RIEN = new Apparence(ItemStack.EMPTY, List.of(), List.of(), "");
	private record Plat(Identifier image, int cote, int haut) {}
	private static final Map<String, @Nullable Plat> PLATS = new HashMap<>();
	private static @Nullable Object pack;

	/** Refuse ce qui est abîmé ; un objet inconnu de ce jeu est vide, pas une erreur. */
	static Apparence lire(@Nullable JsonElement x) {
		if (x == null || !x.isJsonObject() || !x.getAsJsonObject().has("t")) return RIEN;
		JsonObject o = x.getAsJsonObject();
		Identifier t = Identifier.tryParse(EcranMenu.mot(o, "t", 200)), m = o.has("m") ? Identifier.tryParse(EcranMenu.mot(o, "m", 200)) : null;
		if (t == null || o.has("m") && m == null) throw new IllegalStateException("objet");
		if (!BuiltInRegistries.ITEM.containsKey(t)) return RIEN;
		ItemStack s = new ItemStack(BuiltInRegistries.ITEM.getValue(t));
		if (m != null) s.set(DataComponents.ITEM_MODEL, m);
		List<Float> f = new ArrayList<>();
		List<String> l = new ArrayList<>();
		for (JsonElement q : EcranMenu.liste(o, "f", 8)) f.add(q.getAsFloat());
		for (JsonElement q : EcranMenu.liste(o, "s", 8)) l.add(q.getAsString());
		if (!f.isEmpty() || !l.isEmpty()) s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(f, List.of(), l, List.of()));
		if (o.has("c")) s.set(DataComponents.DYED_COLOR, new DyedItemColor(o.get("c").getAsInt() & 0xFFFFFF));
		return new Apparence(s, f, l, t + "|" + m + "|" + f + "|" + l);
	}
	boolean vide() { return objet.isEmpty(); }
	/** Son nom dans la langue du joueur, pour un objet du jeu. */
	String nom() { return vide() ? "" : objet.getHoverName().getString(); }
	/** Armure : l'usure n'y suit pas la même règle que sur une arme. */
	boolean armure() { return cle.contains("_helmet|") || cle.contains("_chestplate|") || cle.contains("_leggings|") || cle.contains("_boots|"); }

	void dessiner(GuiGraphicsExtractor g, int cx, int cy, int taille) {
		if (vide()) return;
		int t = Suivi.p(taille);
		Plat p = plat();
		if (p == null) { Dessins.objet(g, objet, cx, cy, taille); return; }
		int k = Math.max(1, (t + p.cote / 4) / p.cote), c = p.cote * k;
		if (c < t * .8 || c > t * 1.13) c = t;
		g.blit(RenderPipelines.GUI_TEXTURED, p.image, cx - c / 2, cy - c / 2, 0F, 0F, c, c, p.cote, p.cote, p.cote, p.haut, 0xFFFFFFFF);
	}

	private @Nullable Plat plat() {
		Object la = Minecraft.getInstance().getResourceManager();
		if (la != pack || PLATS.size() > 500) { pack = la; PLATS.clear(); }
		if (!PLATS.containsKey(cle)) {
			Plat p = null;
			try { p = chercher(); } catch (IOException | RuntimeException e) { ElyndraClient.LOG.debug("Pas d'image plate pour {}", cle, e); }
			PLATS.put(cle, p);
		}
		return PLATS.get(cle);
	}

	private @Nullable Plat chercher() throws IOException {
		Identifier i = objet.get(DataComponents.ITEM_MODEL);
		JsonObject o = i == null ? null : json(i.withPath(p -> "items/" + p + ".json"));
		String suite = o == null ? null : modele(o.get("model"), 0), image = null;
		for (int k = 0; k < 6 && suite != null; k++) {
			Identifier q = Identifier.parse(suite);
			if (q.getPath().startsWith("builtin/")) break;
			JsonObject x = json(q.withPath(p -> "models/" + p + ".json"));
			if (x == null) break;
			if (x.has("elements")) return null;
			if (image == null && x.get("textures") instanceof JsonObject t) {
				if (t.has("layer1")) return null;
				JsonElement e = t.get("layer0");
				if (e instanceof JsonObject s) e = s.get("sprite");
				if (e != null) image = e.getAsString();
			}
			suite = x.has("parent") ? x.get("parent").getAsString() : null;
		}
		if (image == null || image.startsWith("#")) return null;
		Identifier f = Identifier.parse(image).withPath(p -> "textures/" + p + ".png");
		Resource r = Minecraft.getInstance().getResourceManager().getResource(f).orElse(null);
		if (r == null) return null;
		try (InputStream in = r.open(); NativeImage n = NativeImage.read(in)) { return n.getHeight() < n.getWidth() ? null : new Plat(f, n.getWidth(), n.getHeight()); }
	}

	/** Le modèle que le jeu choisirait pour cet objet posé dans un sac ; nul si c'est trop particulier (teinte, plusieurs pièces, horloge...). */
	private @Nullable String modele(@Nullable JsonElement x, int fond) {
		if (!(x instanceof JsonObject o) || fond > 8 || !o.has("type")) return null;
		String type = court(o.get("type")), de = o.has("property") ? court(o.get("property")) : "";
		int i = o.has("index") ? o.get("index").getAsInt() : 0;
		switch (type) {
			case "model": return o.get("tints") instanceof JsonArray a && !a.isEmpty() ? null : o.get("model").getAsString();
			case "condition": return List.of("using_item", "broken", "damaged", "custom_model_data", "fishing_rod/cast").contains(de) ? modele(o.get("on_false"), fond + 1) : null;
			case "select": {
				if (de.equals("custom_model_data") && i < mots.size()) for (JsonElement c : o.getAsJsonArray("cases")) {
					JsonElement w = c.getAsJsonObject().get("when");
					for (JsonElement q : w instanceof JsonArray l ? l : une(w)) if (q.isJsonPrimitive() && q.getAsString().equals(mots.get(i))) return modele(c.getAsJsonObject().get("model"), fond + 1);
				}
				return de.equals("custom_model_data") || de.equals("trim_material") || de.equals("charge_type") ? modele(o.get("fallback"), fond + 1) : null;
			}
			case "range_dispatch": {
				if (!de.equals("custom_model_data")) return null;
				float v = (i < nombres.size() ? nombres.get(i) : 0) * (o.has("scale") ? o.get("scale").getAsFloat() : 1), mieux = Float.NEGATIVE_INFINITY;
				JsonElement choisi = o.get("fallback");
				for (JsonElement c : o.getAsJsonArray("entries")) { float s = c.getAsJsonObject().get("threshold").getAsFloat(); if (s <= v && s >= mieux) { mieux = s; choisi = c.getAsJsonObject().get("model"); } }
				return modele(choisi, fond + 1);
			}
			default: return null;
		}
	}
	private static JsonArray une(JsonElement e) { JsonArray a = new JsonArray(); a.add(e); return a; }
	private static String court(JsonElement e) { String s = e.getAsString(); return s.startsWith("minecraft:") ? s.substring(10) : s; }
	private static @Nullable JsonObject json(Identifier f) throws IOException {
		Resource r = Minecraft.getInstance().getResourceManager().getResource(f).orElse(null);
		if (r == null) return null;
		try (Reader l = r.openAsReader()) { return JsonParser.parseReader(l).getAsJsonObject(); }
	}
}
