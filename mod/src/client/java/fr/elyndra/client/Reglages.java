package fr.elyndra.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Ce que le joueur a choisi dans l'interface, gardé d'une fois sur l'autre (config/elyndra-interface.json). Chacun n'y change que ses propres réglages. */
final class Reglages {
	private Reglages() {}

	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-interface.json"); }

	private static JsonObject tout() {
		try { return JsonParser.parseString(Files.readString(fichier())).getAsJsonObject(); }
		catch (Exception e) { return new JsonObject(); } // premier passage, ou fichier abîmé
	}

	static boolean oui(String cle, boolean sinon) {
		try { return tout().get(cle).getAsBoolean(); } catch (Exception e) { return sinon; }
	}

	static int nombre(String cle, int sinon) {
		try { return tout().get(cle).getAsInt(); } catch (Exception e) { return sinon; }
	}

	/** Une suite « nom, valeur » (oui ou non, ou un nombre). */
	static void ecrire(Object... paires) {
		JsonObject j = tout();
		for (int i = 0; i + 1 < paires.length; i += 2) {
			if (paires[i + 1] instanceof Boolean b) j.addProperty((String) paires[i], b);
			else j.addProperty((String) paires[i], (Number) paires[i + 1]);
		}
		try { Files.createDirectories(fichier().getParent()); Files.writeString(fichier(), j.toString()); }
		catch (Exception e) { ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra-interface.json : {}", e.toString()); }
	}
}
