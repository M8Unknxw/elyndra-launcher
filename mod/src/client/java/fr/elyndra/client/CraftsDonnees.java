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
 * Les recettes de base du jeu (essentiels.json, onglet « Essentiels ») s'y ajoutent : rien que des identifiants, les noms viennent du jeu, dans la langue du joueur.
 * Rien n'est exécuté ni envoyé : du texte et une image, aux tailles bornées, et l'image doit avoir l'empreinte annoncée.
 */
public final class CraftsDonnees {
	/** t : etabli, vrac, four, machine, fourneau, ciseau, forgeron. g : pour chaque case, les objets possibles (vide : rien ; « ? » : à découvrir). */
	public record Recette(String t, List<List<String>> g, List<String> noms, int n, int q, int s, int f, String m) {}
	/** dessin : patte, feuille, peche, coffre, mine, piece, four, outil, lieu. */
	public record Lieu(String nom, String mot, String dessin) {}
	public record Fiche(String id, int rang, String nom, String genre, String groupe, String rarete, int niveau, String texte, List<String> plus, List<Lieu> ou, List<String> sert, List<Recette> rec, int ix, int iy, int it, ItemStack[] pile, Base base) {
		boolean minecraft() { return id.startsWith("mc-"); }
		/** Une recette d'Elyndra (les autres viennent du jeu de base). */
		boolean perso() { return !rec.isEmpty() && base.recettes < rec.size(); }
		boolean essentiel() { return base.recettes > 0; }
		String famille() { return base.famille; }
		/** L'objet de Minecraft lui-même, fabriqué au premier dessin (jamais donné au joueur, jamais envoyé). */
		ItemStack objet() {
			if (pile[0] == null) pile[0] = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(id.substring(3))));
			return pile[0];
		}
	}
	/** Ce qui vient du jeu de base : combien de recettes, leur groupe, la famille (vide : tout seul) et son rang dans la liste. */
	public record Base(int recettes, String groupe, String famille, int rang) { static final Base RIEN = new Base(0, "", "", 0); }
	/** Une famille tient sur une ligne : les douze planches, les seize laines… sorte : b (bois), c (couleurs), s (autres). */
	public record Famille(String nom, String sorte, List<Fiche> membres) {}
	private record Objet(int groupe, int famille, int niveau, List<Recette> rec) {}
	private record Essentiels(List<String> groupes, List<String[]> familles, Map<String, Lieu> ou, Map<String, Objet> objets) {}
	private record Lecture(Map<String, Fiche> fiches, String empreinte, int l, int h) {}

	static final Identifier PLANCHE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "crafts_planche");
	private static final int JSON_MAX = 2 << 20, IMAGE_MAX = 6 << 20;

	private static volatile @Nullable Map<String, Fiche> fiches;
	private static volatile String empreinte = "";
	private static volatile @Nullable Essentiels essentiels;
	private static volatile Map<String, Famille> familles = Map.of();
	static volatile int largeur = 1, hauteur = 1, version;
	private static volatile boolean enCours;

	private CraftsDonnees() {}

	/** Nul tant que rien n'est arrivé : dans ce cas le livre de recettes de Minecraft reste en place. */
	public static @Nullable Map<String, Fiche> fiches() { return fiches; }
	public static @Nullable Famille famille(Fiche f) { return f.famille().isEmpty() ? null : familles.get(f.famille()); }
	public static boolean aEssentiels() { return essentiels != null; }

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
			Path b = dossier().resolve("essentiels.json");
			if (Files.isRegularFile(b) && Files.size(b) <= JSON_MAX) essentiels = lireEssentiels(Files.readString(b));
			Path u = dossier().resolve("bulles.json");
			if (Files.isRegularFile(u) && Files.size(u) <= BullesDonnees.MAX) try { BullesDonnees.poser(BullesDonnees.lire(Files.readString(u))); } catch (Exception e) { ElyndraClient.LOG.warn("Bulles gardées illisibles : {}", e.toString()); }
			Path j = dossier().resolve(nom + ".json"), i = dossier().resolve("crafts.png");
			if (!Files.isRegularFile(j) || !Files.isRegularFile(i) || Files.size(j) > JSON_MAX || Files.size(i) > IMAGE_MAX) return;
			poser(lire(Files.readString(j)), Files.readAllBytes(i));
		} catch (Exception e) { ElyndraClient.LOG.warn("Crafts gardés illisibles, ils seront repris du site : {}", e.toString()); }
	}

	private static void demander(String nom, int site) {
		try {
			try {                                                          // sans elles, il manque seulement leur onglet
				byte[] b = prendre(site, "essentiels.json", JSON_MAX);
				essentiels = lireEssentiels(new String(b, StandardCharsets.UTF_8));
				Files.createDirectories(dossier());
				ecrire(dossier().resolve("essentiels.json"), b);
			} catch (Exception e) { ElyndraClient.LOG.warn("Essentiels : {}", e.toString()); }
			try {                                                          // sans elles, les bulles d'objets en disent un peu moins
				byte[] b = prendre(site, "bulles.json", BullesDonnees.MAX);
				BullesDonnees.poser(BullesDonnees.lire(new String(b, StandardCharsets.UTF_8)));
				Files.createDirectories(dossier());
				ecrire(dossier().resolve("bulles.json"), b);
			} catch (Exception e) { ElyndraClient.LOG.warn("Bulles : {}", e.toString()); }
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
			fiches = fusion(l.fiches);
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
			for (JsonElement x : liste(f, "ou", 8)) { JsonArray a = x.getAsJsonArray(); ou.add(new Lieu(propre(a.get(0), 90), propre(a.get(1), 160), a.size() > 2 ? propre(a.get(2), 12) : "lieu")); }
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
				List.copyOf(ou), textes(f, "sert", 200, 80), List.copyOf(rec), i[0], i[1], i[2], new ItemStack[1], Base.RIEN));
		}
		return new Lecture(m, texte(o, "image", 64), l, h);
	}

	/** Les recettes de base. Les noms sont en français ou en anglais selon le jeu ; un objet inconnu de ce Minecraft est laissé de côté plus loin. */
	private static Essentiels lireEssentiels(String json) throws IOException {
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		if (nombre(o, "v", 99) != 1) throw new IOException("recettes de base d'une autre version");
		int en = fichier().equals("crafts") ? 0 : 1;
		List<String> gr = new ArrayList<>();
		for (JsonElement x : liste(o, "gr", 40)) gr.add(propre(x.getAsJsonArray().get(en), 40));
		List<String[]> fam = new ArrayList<>();
		for (JsonElement x : liste(o, "fam", 200)) { JsonArray a = x.getAsJsonArray(); fam.add(new String[] { propre(a.get(en), 50), propre(a.get(2), 1) }); }
		Map<String, List<String>> choix = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("choix").entrySet()) if (choix.size() < 1000) {
			List<String> l = new ArrayList<>();
			for (JsonElement x : e.getValue().getAsJsonArray()) if (l.size() < 60) l.add("mc-" + identifiant(x));
			choix.put(e.getKey(), List.copyOf(l));
		}
		Map<String, String> noms = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("noms").entrySet()) noms.put(e.getKey(), propre(e.getValue().getAsJsonArray().get(en), 60));
		Map<String, Lieu> ou = new HashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("ou").entrySet()) { JsonArray a = e.getValue().getAsJsonArray(); ou.put("mc-" + e.getKey(), new Lieu(propre(a.get(1 + 2 * en), 90), propre(a.get(2 + 2 * en), 160), propre(a.get(0), 12))); }
		Map<String, Objet> objets = new LinkedHashMap<>();
		for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("obj").entrySet()) {
			if (objets.size() >= 3000 || !e.getKey().matches("[a-z0-9_]{1,80}")) continue;
			JsonObject f = e.getValue().getAsJsonObject();
			List<Recette> rec = new ArrayList<>();
			for (JsonElement x : liste(f, "rec", 6)) {
				JsonObject q = x.getAsJsonObject();
				List<List<String>> g = new ArrayList<>();
				List<String> n = new ArrayList<>();
				for (JsonElement c : liste(q, "g", 9)) {
					String k = c.getAsString();
					boolean plusieurs = k.startsWith("#");
					g.add(k.isEmpty() ? List.of() : plusieurs ? choix.getOrDefault(k.substring(1), List.of()) : List.of("mc-" + identifiant(c)));
					n.add(plusieurs ? noms.getOrDefault(k.substring(1), "") : "");
				}
				rec.add(new Recette(texte(q, "t", 12), List.copyOf(g), List.copyOf(n), Math.max(1, nombre(q, "n", 64)), 1, 0, 0, ""));
			}
			int k = f.has("f") ? nombre(f, "f", 999) : -1;
			objets.put("mc-" + e.getKey(), new Objet(Math.min(nombre(f, "gr", 99), gr.size() - 1), k < fam.size() ? k : -1, nombre(f, "niv", 999), List.copyOf(rec)));
		}
		return new Essentiels(gr, fam, ou, objets);
	}

	private static String identifiant(JsonElement e) { String s = e.getAsString(); return s.matches("[a-z0-9_]{1,80}") ? s : "air"; }
	private static boolean existe(String id) { return BuiltInRegistries.ITEM.containsKey(Identifier.withDefaultNamespace(id.substring(3))); }

	/** Nos fiches, plus celles du jeu de base. Un objet qui est des deux côtés garde sa fiche et gagne ses recettes ordinaires, après les nôtres. */
	private static Map<String, Fiche> fusion(Map<String, Fiche> nous) {
		Essentiels b = essentiels;
		familles = Map.of();
		if (b == null) return nous;
		Map<String, List<String>> sert = new HashMap<>();
		java.util.Set<String> dejaFamille = new java.util.HashSet<>(), utiles = new java.util.LinkedHashSet<>();
		for (Map.Entry<String, Objet> e : b.objets.entrySet()) for (Recette q : e.getValue().rec) for (List<String> c : q.g()) for (String x : c) {
			utiles.add(x);
			int k = e.getValue().famille;                                  // une famille ne compte qu'une fois dans « Sert à fabriquer »
			if (k >= 0 && !dejaFamille.add(x + "|" + k)) continue;
			List<String> l = sert.computeIfAbsent(x, y -> new ArrayList<>());
			if (l.size() < 200 && !l.contains(e.getKey())) l.add(e.getKey());
		}
		Map<String, Fiche> m = new LinkedHashMap<>(nous);
		int rang = 0;
		for (Map.Entry<String, Objet> e : b.objets.entrySet()) {
			if (!existe(e.getKey())) continue;
			Objet o = e.getValue();
			m.put(e.getKey(), complete(nous.get(e.getKey()), e.getKey(), o.rec, new Base(o.rec.size(), b.groupes.get(o.groupe), o.famille < 0 ? "" : "f" + o.famille, rang++), o.niveau, b.ou.get(e.getKey()), sert.getOrDefault(e.getKey(), List.of())));
		}
		utiles.addAll(b.ou.keySet());
		for (String x : utiles) if (!b.objets.containsKey(x) && existe(x)) m.put(x, complete(nous.get(x), x, List.of(), Base.RIEN, 0, b.ou.get(x), sert.getOrDefault(x, List.of())));
		Map<String, Famille> fam = new HashMap<>();
		for (Fiche f : m.values()) if (!f.famille().isEmpty()) { String[] n = b.familles.get(Integer.parseInt(f.famille().substring(1))); fam.computeIfAbsent(f.famille(), k -> new Famille(n[0], n[1], new ArrayList<>())).membres.add(f); }
		familles = fam;
		return m;
	}

	private static Fiche complete(@Nullable Fiche f, String id, List<Recette> rec, Base base, int niveau, @Nullable Lieu ou, List<String> sert) {
		if (f == null) f = new Fiche(id, 0, "", "jeu", "", "", niveau, "", List.of(), List.of(), List.of(), List.of(), 0, 0, 0, new ItemStack[1], Base.RIEN);
		List<Recette> r = new ArrayList<>(f.rec);
		r.addAll(rec);
		List<Lieu> l = new ArrayList<>();
		if (ou != null) l.add(ou);
		l.addAll(f.ou);
		List<String> s = new ArrayList<>(f.sert);
		for (String x : sert) if (!s.contains(x)) s.add(x);
		Fiche n = new Fiche(id, f.rang, "", f.genre, f.groupe, f.rarete, Math.max(f.niveau, niveau), f.texte, f.plus, List.copyOf(l), List.copyOf(s), List.copyOf(r), f.ix, f.iy, f.it, f.pile, base);
		return new Fiche(id, n.rang, n.objet().getHoverName().getString(), n.genre, n.groupe, n.rarete, n.niveau, n.texte, n.plus, n.ou, n.sert, n.rec, n.ix, n.iy, n.it, n.pile, base);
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
		return s.has(DataComponents.CUSTOM_MODEL_DATA) || s.has(DataComponents.CUSTOM_NAME) ? parNom(tout, s) : connu(tout, "mc-" + jeu.getPath());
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
