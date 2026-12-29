package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/** Les notes de mise à jour, lues sur le site d'Elyndra (actualités de genre « Mise à jour »). */
public final class Patchnotes {
	public record Bloc(String genre, String texte) {}
	public record Note(int id, String version, String titre, String intro, String date, long ts, List<Bloc> blocs) {}

	/** Le site d'Elyndra (plusieurs adresses possibles, séparées par une virgule, pour les essais). */
	static final String[] SITES = System.getProperty("elyndra.site", "https://elyndramc.fr").split(",");
	static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NEVER).build();

	private static volatile List<Note> notes;
	private static volatile String erreur;
	private static volatile boolean enCours;
	private static volatile long chargeA;

	private Patchnotes() {}

	public static List<Note> notes() { return notes; }
	public static String erreur() { return erreur; }
	public static boolean enCours() { return enCours; }

	/** Recharge si rien n'est encore là, ou si la dernière lecture a plus de 5 minutes. */
	public static void chargerSiBesoin() {
		if (!enCours && (notes == null || System.currentTimeMillis() - chargeA > 5 * 60_000)) charger();
	}

	public static synchronized void charger() {
		if (enCours) return;
		enCours = true;
		erreur = null;
		demander(0);
	}

	private static void demander(int i) {
		HttpRequest requete = HttpRequest.newBuilder(URI.create(SITES[i] + "/launcher.php?quoi=patchnotes"))
			.timeout(Duration.ofSeconds(12)).header("User-Agent", "Elyndra-Mod").GET().build();
		HTTP.sendAsync(requete, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), 1 << 20)).whenComplete((reponse, probleme) -> {
			boolean autre = false;
			try {
				if (probleme != null) throw probleme;
				if (reponse.statusCode() != 200) throw new IOException("réponse " + reponse.statusCode());
				notes = lire(reponse.body());
				chargeA = System.currentTimeMillis();
			} catch (Throwable t) {
				if (i + 1 < SITES.length) {
					autre = true;
					demander(i + 1);
					return;
				}
				erreur = "Impossible de joindre le site d'Elyndra.";
				ElyndraClient.LOG.warn("Notes de mise à jour : {}", t.toString());
			} finally {
				if (!autre) enCours = false;
			}
		});
	}

	// ---- Une note qui sort pendant qu'on joue

	private static volatile boolean demandeNumero;
	/** Demande au site le numéro de la dernière note (quelques octets) ; plus grand que celui qu'on a : on recharge les notes. */
	static void guetter() {
		List<Note> l = notes;
		if (enCours || demandeNumero || l == null) return;
		demandeNumero = true;
		HttpRequest requete = HttpRequest.newBuilder(URI.create(SITES[0] + "/launcher.php?quoi=note")).timeout(Duration.ofSeconds(10)).header("User-Agent", "Elyndra-Mod").GET().build();
		HTTP.sendAsync(requete, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8), 1 << 12)).whenComplete((r, probleme) -> {
			try {
				if (probleme != null || r.statusCode() != 200) return;             // pas grave : on redemande plus tard
				JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
				if (o.has("id") && o.get("id").getAsInt() > (l.isEmpty() ? 0 : l.get(0).id())) charger();
			} catch (RuntimeException e) {
				ElyndraClient.LOG.warn("Notes de mise à jour, numéro : {}", e.toString());
			} finally {
				demandeNumero = false;
			}
		});
	}
	/** Pour les essais : un autre site. */
	public static void essaiSite(String url) { SITES[0] = url; notes = null; enCours = false; charger(); }

	/** Lecture prudente : on ne garde que ce qu'on attend, avec des tailles bornées. */
	static List<Note> lire(String json) {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		List<Note> l = new ArrayList<>();
		if (!o.has("notes") || !o.get("notes").isJsonArray()) return l;
		for (JsonElement e : o.getAsJsonArray("notes")) {
			if (l.size() >= 20 || !e.isJsonObject()) break;
			JsonObject n = e.getAsJsonObject();
			List<Bloc> blocs = new ArrayList<>();
			JsonArray b = n.has("blocs") && n.get("blocs").isJsonArray() ? n.getAsJsonArray("blocs") : new JsonArray();
			for (JsonElement x : b) {
				if (blocs.size() >= 150 || !x.isJsonObject()) break;
				blocs.add(new Bloc(texte(x.getAsJsonObject(), "genre", 10), texte(x.getAsJsonObject(), "texte", 300)));
			}
			l.add(new Note(n.has("id") ? n.get("id").getAsInt() : 0, texte(n, "version", 15), texte(n, "titre", 90), texte(n, "intro", 240),
				texte(n, "date", 40), n.has("ts") ? n.get("ts").getAsLong() : 0, List.copyOf(blocs)));
		}
		return List.copyOf(l);
	}

	private static String texte(JsonObject o, String cle, int max) {
		if (!o.has(cle) || !o.get(cle).isJsonPrimitive()) return "";
		String s = o.get(cle).getAsString().replaceAll("[\\p{Cntrl}]", " ").strip();
		return s.length() > max ? s.substring(0, max) : s;
	}

	// ---- La dernière note déjà lue (dans config/elyndra.json)

	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra.json"); }

	public static int dernierVu() {
		try {
			JsonObject o = JsonParser.parseString(Files.readString(fichier())).getAsJsonObject();
			return o.has("patchnote_vu") ? o.get("patchnote_vu").getAsInt() : 0;
		} catch (Exception e) {
			return 0;
		}
	}

	public static void marquerVu(int id) {
		if (id <= dernierVu()) return;
		try {
			JsonObject o = new JsonObject();
			try { o = JsonParser.parseString(Files.readString(fichier())).getAsJsonObject(); } catch (Exception e) { /* premier passage */ }
			o.addProperty("patchnote_vu", id);
			Files.writeString(fichier(), o.toString());
		} catch (IOException e) {
			ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra.json : {}", e.toString());
		}
	}

	/** Pour les essais automatiques (captures d'écran) : des notes d'exemple, sans site. */
	public static void essai() {
		chargeA = System.currentTimeMillis() + 86_400_000L;
		notes = List.of(
			new Note(3, "1.9", "Les clés de Séraphine", "Tout le détail des nouveautés se trouve dans le wiki du site.", "18 décembre 2026",
				System.currentTimeMillis() / 1000 - 3 * 86400, List.of(
				new Bloc("section", "Ajouts"),
				new Bloc("ligne", "Votes à paliers : six paliers chaque mois, avec des clés et des récompenses exclusives"),
				new Bloc("ligne", "Le Château des Noces ouvre ses portes à Velika"),
				new Bloc("ligne", "La Forteresse aux Griffes, un nouveau donjon au cœur du Nether"),
				new Bloc("ligne", "Séraphine garde les coffres : sept familiers et une garde-robe à débloquer, avec des Marques d'Elyndra qui servent enfin à quelque chose"),
				new Bloc("ligne", "Le Gros Père Noël, boss mondial à combattre tous ensemble jusqu'au 5 janvier"),
				new Bloc("section", "Changements"),
				new Bloc("ligne", "Top Serveurs : on peut revoter toutes les 2 heures"),
				new Bloc("ligne", "Les votes faits directement sur les sites sont maintenant comptés"),
				new Bloc("section", "Corrections"),
				new Bloc("ligne", "Le vote sur Serveur Minecraft Vote n'affiche plus « autre pseudo » par erreur"),
				new Bloc("ligne", "Les familiers ne restent plus coincés dans les portes de Velika"))),
			new Note(2, "1.3", "La pêche aux cadeaux perdus", "La hotte de Pimprenel Grelot était trouée.", "12 décembre 2026",
				System.currentTimeMillis() / 1000 - 9 * 86400, List.of(
				new Bloc("section", "Ajouts"),
				new Bloc("ligne", "Pimprenel Grelot et ses cadeaux perdus, à retrouver dans tout Elyndra"))),
			new Note(1, "1.2", "Le chantier de Velika", "", "5 décembre 2026", System.currentTimeMillis() / 1000 - 16 * 86400, List.of(
				new Bloc("texte", "Velika se reconstruit avec vous."))));
	}
}
