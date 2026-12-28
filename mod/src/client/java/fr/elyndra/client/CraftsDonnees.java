package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.jspecify.annotations.Nullable;

/**
 * Les fiches des crafts : celles de l'Encyclopédie du site (assets/crafts/, écrites par site/encyclopedie/generer.py), avec leur planche d'images.
 * Téléchargées à l'arrivée sur Elyndra et gardées dans config/elyndra-crafts/ : une nouvelle recette n'a pas besoin d'une nouvelle version du mod.
 * Rien n'est exécuté ni envoyé : du texte et une image, aux tailles bornées, et l'image doit avoir l'empreinte annoncée.
 */
public final class CraftsDonnees {
	/** t : etabli, vrac, four, machine, fourneau, ciseau. g : pour chaque case, les objets possibles (vide : rien ; « ? » : à découvrir). */
	public record Recette(String t, List<List<String>> g, List<String> noms, int n, int q, int s, int f, String m) {}
	public record Lieu(String nom, String mot) {}
	public record Fiche(String id, int rang, String nom, String genre, String groupe, String rarete, int niveau, String texte, List<String> plus, List<Lieu> ou, List<String> sert, List<Recette> rec, int ix, int iy, int it, ItemStack[] pile) {
		boolean minecraft() { return id.startsWith("mc-"); }
		/** L'objet de Minecraft lui-même, fabriqué au premier dessin (jamais donné au joueur, jamais envoyé). */
		ItemStack objet() {
			if (pile[0] == null) pile[0] = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id.substring(3))));
			return pile[0];
		}
	}
	private record Lecture(Map<String, Fiche> fiches, String empreinte, int l, int h) {}

	static final Identifier PLANCHE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "crafts_planche");
	private static final int JSON_MAX = 2 << 20, IMAGE_MAX = 6 << 20;

	private static volatile @Nullable Map<String, Fiche> fiches;
	private static volatile String empreinte = "";
	static volatile int largeur = 1, hauteur = 1, version;
	private static volatile boolean enCours;

	private CraftsDonnees() {}

	/** Nul tant que rien n'est arrivé : dans ce cas le livre de recettes de Minecraft reste en place. */
	public static @Nullable Map<String, Fiche> fiches() { return fiches; }

	private static Path dossier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-crafts"); }
	private static String fichier() { return Minecraft.getInstance().options.languageCode.startsWith("fr") ? "crafts" : "crafts-en"; }

	public static synchronized void charger() {
		if (enCours) return;
		enCours = true;
		String nom = fichier();
		CompletableFuture.runAsync(() -> {
			if (fiches == null) garde(nom);                             // d'abord ce qu'on a déjà : la liste est là tout de suite
			demander(nom, 0);
		}).whenComplete((r, t) -> {
			enCours = false;
			if (t != null) ElyndraClient.LOG.warn("Crafts : {}", t.toString());
		});
	}

	private static void garde(String nom) {
		try {
			Path j = dossier().resolve(nom + ".json"), i = dossier().resolve("crafts.png");
			if (!Files.isRegularFile(j) || !Files.isRegularFile(i) || Files.size(j) > JSON_MAX || Files.size(i) > IMAGE_MAX) return;
			poser(lire(Files.readString(j)), Files.readAllBytes(i));
		} catch (Exception e) { ElyndraClient.LOG.warn("Crafts gardés illisibles, ils seront repris du site : {}", e.toString()); }
	}

	private static void demander(String nom, int site) {
		try {
			byte[] json = prendre(site, nom + ".json", JSON_MAX);
			String texte = new String(json, StandardCharsets.UTF_8);
			Lecture l = lire(texte);
			if (l.fiches.isEmpty()) throw new IOException("aucune fiche");
			byte[] image = null;
			Path fi = dossier().resolve("crafts.png");
			if (!l.empreinte.equals(empreinte)) {
				if (Files.isRegularFile(fi) && Files.size(fi) <= IMAGE_MAX) image = Files.readAllBytes(fi);
				if (image == null || !l.empreinte.equals(empreinte(image))) image = prendre(site, "crafts.png", IMAGE_MAX);
			}
			poser(l, image);
			Files.createDirectories(dossier());
			ecrire(dossier().resolve(nom + ".json"), json);
			if (image != null) ecrire(fi, image);
		} catch (Exception e) {
			if (site + 1 < Patchnotes.SITES.length) demander(nom, site + 1);
			else ElyndraClient.LOG.warn("Crafts : {}", e.toString());
		}
	}

	private static void ecrire(Path f, byte[] b) throws IOException {
		Path t = f.resolveSibling(f.getFileName() + ".tmp");
		Files.write(t, b);
		Files.move(t, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
	}

	private static byte[] prendre(int site, String nom, int max) throws Exception {
		HttpRequest q = HttpRequest.newBuilder(URI.create(Patchnotes.SITES[site] + "/assets/crafts/" + nom)).timeout(Duration.ofSeconds(30)).header("User-Agent", "Elyndra-Mod").GET().build();
		HttpResponse<byte[]> r = Patchnotes.HTTP.send(q, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), max));
		if (r.statusCode() != 200) throw new IOException(nom + " : réponse " + r.statusCode());
		return r.body();
	}

	private static String empreinte(byte[] b) throws Exception { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); }

	/** Met les fiches en place, et leur image si elle a changé (nulle : c'est la même). */
	private static void poser(Lecture l, byte @Nullable [] image) throws Exception {
		NativeImage im = null;
		if (image != null) {
			if (!l.empreinte.equals(empreinte(image))) throw new IOException("la planche n'est pas celle annoncée");
			// la taille est lue dans l'en-tête du PNG avant de l'ouvrir : pas d'image géante cachée dans un petit fichier
			ByteBuffer t = ByteBuffer.wrap(image);
			if (image.length < 33 || t.getInt(0) != 0x89504E47 || t.getInt(16) != l.l || t.getInt(20) != l.h) throw new IOException("la planche n'a pas la bonne taille");
			im = NativeImage.read(image);
		}
		NativeImage pose = im;
		Minecraft mc = Minecraft.getInstance();
		mc.execute(() -> {
			if (pose != null) {
				mc.getTextureManager().register(PLANCHE, new DynamicTexture(() -> "Elyndra : crafts", pose));
				largeur = l.l;
				hauteur = l.h;
				empreinte = l.empreinte;
			}
			if (!l.empreinte.equals(empreinte)) return;
			fiches = l.fiches;
			version++;
		});
	}

	// ---- Lecture prudente : seulement ce qu'on attend, aux tailles bornées

	private static Lecture lire(String json) throws IOException {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (nombre(o, "v", 99) != 1) throw new IOException("fiches d'une autre version");
		int l = nombre(o, "l", 4096), h = nombre(o, "h", 8192);
		if (l < 1 || h < 1) throw new IOException("planche sans taille");
		Map<String, Fiche> m = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("objets").entrySet()) {
			if (m.size() >= 3000 || !e.getKey().matches("[a-z0-9_-]{1,80}")) continue;
			JsonObject f = e.getValue().getAsJsonObject();
			List<Lieu> ou = new ArrayList<>();
			for (JsonElement x : liste(f, "ou", 8)) { JsonArray a = x.getAsJsonArray(); ou.add(new Lieu(propre(a.get(0), 90), propre(a.get(1), 160))); }
			List<Recette> rec = new ArrayList<>();
			for (JsonElement x : liste(f, "rec", 8)) {
				JsonObject r = x.getAsJsonObject();
				List<List<String>> g = new ArrayList<>();
				for (JsonElement c : liste(r, "g", 9)) {
					if (c.isJsonArray()) { List<String> k = new ArrayList<>(); for (JsonElement z : c.getAsJsonArray()) if (k.size() < 40) k.add(propre(z, 80)); g.add(List.copyOf(k)); }
					else g.add(c.getAsString().isEmpty() ? List.of() : List.of(propre(c, 80)));
				}
				rec.add(new Recette(texte(r, "t", 12), List.copyOf(g), textes(r, "noms", 9, 60), Math.max(1, nombre(r, "n", 999)), Math.max(1, nombre(r, "q", 999)), nombre(r, "s", 9999), nombre(r, "f", 9999), texte(r, "m", 80)));
			}
			int[] i = new int[3];
			int k = 0;
			for (JsonElement x : liste(f, "i", 3)) i[k++] = Math.clamp(x.getAsInt(), 0, 8192);
			if (i[0] + i[2] > l || i[1] + i[2] > h) i[2] = 0;
			m.put(e.getKey(), new Fiche(e.getKey(), m.size(), texte(f, "n", 80), texte(f, "c", 20), texte(f, "gr", 40), texte(f, "r", 20), nombre(f, "niv", 999), texte(f, "t", 260), textes(f, "x", 6, 90),
				List.copyOf(ou), textes(f, "sert", 200, 80), List.copyOf(rec), i[0], i[1], i[2], new ItemStack[1]));
		}
		return new Lecture(m, texte(o, "image", 64), l, h);
	}

	private static List<JsonElement> liste(JsonObject o, String cle, int max) {
		List<JsonElement> l = new ArrayList<>();
		if (o.has(cle) && o.get(cle).isJsonArray()) for (JsonElement e : o.getAsJsonArray(cle)) if (l.size() < max) l.add(e);
		return l;
	}
	private static List<String> textes(JsonObject o, String cle, int max, int taille) { return liste(o, cle, max).stream().map(e -> propre(e, taille)).toList(); }
	private static String texte(JsonObject o, String cle, int max) { return o.has(cle) && o.get(cle).isJsonPrimitive() ? propre(o.get(cle), max) : ""; }
	private static int nombre(JsonObject o, String cle, int max) { return o.has(cle) && o.get(cle).isJsonPrimitive() ? Math.clamp(o.get(cle).getAsInt(), 0, max) : 0; }
	private static String propre(JsonElement e, int max) {
		String s = e.getAsString().replaceAll("[\\p{Cntrl}§✦]", " ").strip();
		return s.length() > max ? s.substring(0, max) : s;
	}

	// ---- Reconnaître un objet du sac

	/** L'identifiant de fiche de cet objet, ou nul s'il n'est pas dans l'Encyclopédie. Un objet d'Elyndra n'est jamais pris pour le papier ou le fer dont il est fait. */
	static @Nullable String reconnaitre(ItemStack s) {
		Map<String, Fiche> tout = fiches;
		if (tout == null || s.isEmpty()) return null;
		CustomData d = s.get(DataComponents.CUSTOM_DATA);
		if (d != null && !d.isEmpty()) {
			CompoundTag t = d.copyTag(), p = t.getCompoundOrEmpty("PublicBukkitValues");
			String id = p.getStringOr("itemsadder:id", "");
			if (id.isEmpty()) id = t.getCompoundOrEmpty("itemsadder").getStringOr("id", "");
			if (!id.isEmpty()) return connu(tout, id);
			String poisson = p.getStringOr("elyndrapeche:espece", ""), insecte = p.getStringOr("elyndrainsectes:insecte", ""), plat = p.getStringOr("elyndra:plat", "");
			if (!poisson.isEmpty()) return connu(tout, "p-" + poisson);
			if (!insecte.isEmpty()) return connu(tout, "i-" + insecte);
			if (plat.contains(":")) {
				String n = plat.substring(plat.lastIndexOf(':') + 1), r = connu(tout, n);
				if (r == null) r = connu(tout, "plat_" + n);
				if (r != null) return r;
			}
		}
		Identifier jeu = BuiltInRegistries.ITEM.getKey(s.getItem()), modele = s.get(DataComponents.ITEM_MODEL);
		if (modele != null && !modele.equals(jeu)) {
			String n = modele.getPath().substring(modele.getPath().lastIndexOf('/') + 1);
			String id = modele.getNamespace().equals("minecraft") ? null : connu(tout, n);
			return id != null ? id : parNom(tout, s);
		}
		return s.has(DataComponents.CUSTOM_MODEL_DATA) ? parNom(tout, s) : connu(tout, "mc-" + jeu.getPath());
	}

	private static Map<String, String> noms = Map.of();
	private static int nomsVersion = -1;

	/** Dernier recours, pour un objet qui n'est visiblement pas celui de Minecraft mais que rien d'autre ne nomme : le nom affiché. */
	private static @Nullable String parNom(Map<String, Fiche> tout, ItemStack s) {
		if (nomsVersion != version) {
			Map<String, String> m = new HashMap<>();
			for (Fiche f : tout.values()) if (!f.minecraft()) m.putIfAbsent(f.nom(), f.id());
			noms = m;
			nomsVersion = version;
		}
		return noms.get(s.getHoverName().getString().strip());
	}

	private static @Nullable String connu(Map<String, Fiche> tout, String id) { return tout.containsKey(id) ? id : null; }
}
