package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.fabricmc.loader.api.FabricLoader;
import org.jspecify.annotations.Nullable;

/**
 * « Entrevoir » : une fois par jour, par compte et par objet (config/elyndra-entrevoir.json). Un plaisir, pas une protection : tout reste sur cet ordinateur.
 * Le fichier ne garde que le jour en cours ; abîmé ou trop gros, on repart de zéro.
 */
final class CoupDoeil {
	private CoupDoeil() {}
	private static final int OCTETS_MAX = 1 << 18, COMPTES_MAX = 50, OBJETS_MAX = 2000;
	/** Le jour qu'il est chez le joueur ; les essais le changent. */
	static Supplier<LocalDate> jour = LocalDate::now;
	private static @Nullable String lu;
	private static final Map<UUID, Set<String>> VUS = new HashMap<>();

	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-entrevoir.json"); }

	/** Un autre jour : tout est oublié. */
	private static void suivre() {
		String j = jour.get().toString();
		if (j.equals(lu)) return;
		boolean premier = lu == null;
		lu = j;
		VUS.clear();
		if (!premier) return;
		try {
			Path f = fichier();
			if (!Files.exists(f) || Files.size(f) > OCTETS_MAX) return;
			JsonObject o = JsonParser.parseString(Files.readString(f)).getAsJsonObject();
			if (!o.get("jour").getAsString().equals(j)) return;
			for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("vus").entrySet()) {
				Set<String> s = new HashSet<>();
				for (JsonElement x : e.getValue().getAsJsonArray()) if (s.size() < OBJETS_MAX) s.add(x.getAsString());
				if (VUS.size() < COMPTES_MAX) VUS.put(UUID.fromString(e.getKey()), s);
			}
		} catch (Exception | StackOverflowError e) { VUS.clear(); ElyndraClient.LOG.debug("config/elyndra-entrevoir.json illisible, on repart de zéro", e); }
	}

	static boolean reste(UUID qui, String objet) { suivre(); return !VUS.getOrDefault(qui, Set.of()).contains(objet); }

	static void noter(UUID qui, String objet) {
		suivre();
		if (!VUS.computeIfAbsent(qui, k -> new HashSet<>()).add(objet)) return;
		JsonObject o = new JsonObject(), v = new JsonObject();
		o.addProperty("jour", lu);
		VUS.forEach((k, s) -> { JsonArray a = new JsonArray(); s.forEach(a::add); v.add(k.toString(), a); });
		o.add("vus", v);
		try {
			Path f = fichier(), n = f.resolveSibling("elyndra-entrevoir.json.tmp");
			Files.createDirectories(f.getParent());
			Files.writeString(n, o.toString());
			Files.move(n, f, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) { ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra-entrevoir.json : {}", e.toString()); }
	}
	/** Pour les essais : comme au lancement du jeu. */
	static void relire() { lu = null; VUS.clear(); }
}
