package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * Ce que les bulles d'objets ne trouvent pas sur l'objet lui-même : rareté, revente, solidité d'origine, pièces d'une panoplie, vrais effets d'un plat.
 * assets/crafts/bulles.json, écrit par site/encyclopedie/generer.py et téléchargé avec les fiches des crafts ({@link CraftsDonnees}). Des identifiants et des nombres, bornés ici.
 * Sans ce fichier, les bulles marchent quand même : elles montrent seulement ce que l'objet dit.
 */
public final class BullesDonnees {
	private BullesDonnees() {}
	static final int MAX = 512 << 10;

	/** rarete : 0 commun à 5 mythique, -1 aucune. revente, usure : 0, on ne sait pas. */
	record Objet(String genre, int rarete, int revente, int usure) {}
	record Panoplie(List<String> pieces, double resistance) {}
	record Plat(int coeurs, int secondes) {}
	record Tout(boolean chasse, Map<String, Objet> objets, List<Panoplie> panoplies, Map<String, Plat> plats) {}

	private static volatile @Nullable Tout tout;
	static volatile int version;

	static @Nullable Objet objet(String id) { Tout t = tout; return t == null ? null : t.objets.get(id); }
	static @Nullable Plat plat(String recette) { Tout t = tout; return t == null ? null : t.plats.get(recette); }
	static boolean chasse() { Tout t = tout; return t != null && t.chasse; }
	static @Nullable Panoplie panoplie(String piece) {
		Tout t = tout;
		if (t != null && !piece.isEmpty()) for (Panoplie p : t.panoplies) if (p.pieces.contains(piece)) return p;
		return null;
	}

	static void poser(Tout t) { tout = t; version++; }
	/** Pour les essais. Nul : comme si le fichier n'était jamais arrivé. */
	public static void essai(@Nullable String json) throws IOException { tout = json == null ? null : lire(json); version++; }

	static Tout lire(String json) throws IOException {
		if (json.length() > MAX) throw new IOException("trop gros");
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (nombre(o, "v", 99) != 1) throw new IOException("bulles d'une autre version");
		Map<String, Objet> l = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("objets").entrySet()) {
			if (l.size() >= 5000 || !nom(e.getKey())) continue;
			JsonObject f = e.getValue().getAsJsonObject();
			String c = f.has("c") ? f.get("c").getAsString() : "";
			l.put(e.getKey(), new Objet(c.matches("[a-z]{1,20}") ? c : "", f.has("r") ? nombre(f, "r", 5) : -1, nombre(f, "v", 1_000_000), nombre(f, "u", 1_000_000)));
		}
		List<Panoplie> pan = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("panoplies")) {
			if (pan.size() >= 100) break;
			List<String> p = new ArrayList<>();
			for (JsonElement x : e.getAsJsonObject().getAsJsonArray("p")) if (p.size() < 8 && nom(x.getAsString())) p.add(x.getAsString());
			double rm = e.getAsJsonObject().get("rm").getAsDouble();
			pan.add(new Panoplie(List.copyOf(p), rm >= 0 && rm <= 100 ? rm : 0));
		}
		Map<String, Plat> plats = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("plats").entrySet()) {
			if (plats.size() >= 500 || !nom(e.getKey())) continue;
			JsonArray a = e.getValue().getAsJsonArray();
			plats.put(e.getKey(), new Plat(Math.clamp(a.get(0).getAsInt(), 0, 100), Math.clamp(a.get(1).getAsInt(), 0, 86400)));
		}
		return new Tout(o.has("chasse") && o.get("chasse").getAsBoolean(), Map.copyOf(l), List.copyOf(pan), Map.copyOf(plats));
	}
	private static boolean nom(String s) { return s.matches("[a-z0-9_-]{1,80}"); }
	private static int nombre(JsonObject o, String k, int max) { return o.has(k) ? Math.clamp(o.get(k).getAsInt(), 0, max) : 0; }
}
