package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.DeflaterOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.Person;
import net.minecraft.client.Minecraft;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jspecify.annotations.Nullable;

/**
 * Ce que l'équipe d'Elyndra peut demander : les mods, les packs de textures et le shader de CE Minecraft. Rien d'autre du PC n'est lu :
 * ni dossiers, ni programmes, ni nom d'ordinateur. Annoncé dans la page Confidentialité du site.
 *
 * Ce n'est pas une preuve : tout ce qui tourne chez le joueur peut être modifié par lui. C'est un indice pour savoir qui regarder.
 *
 * La question est un « cookie » elyndra:analyse/<numéro tiré au hasard>/<page>. La réponse reprend ce numéro : une ancienne ne ressert pas.
 * Une page : version (1 octet), nombre de pages (1 octet), puis un morceau du JSON compressé (un cookie ne dépasse pas 5 120 octets).
 */
public final class Analyse {
	public static final String DEBUT = "analyse/";
	private static final Pattern QUESTION = Pattern.compile("analyse/([0-9a-f]{8,32})/([0-7])");
	private static final int PAGE = 5000, PAGES = 8, MODS_MAX = 400, PACKS_MAX = 40;
	/** Des blocs qu'on voit partout sous terre : si on voit au travers, on voit les minerais (Roches). */
	private static final List<String> ROCHES = List.of("stone", "deepslate", "dirt", "tuff", "netherrack");

	private static final List<String> LOADER = List.of("fabricloader", "mixinextras");

	private static @Nullable CompletableFuture<JsonArray> mods;
	private static String numero = "";
	private static @Nullable CompletableFuture<List<byte[]>> reponse;

	private Analyse() {}

	/** Vrai si la question est comprise : la réponse part plus tard, sans bloquer ni le jeu ni la connexion. */
	public static boolean repondre(Connection connexion, Identifier question) {
		Matcher m = QUESTION.matcher(question.getPath());
		if (!m.matches()) return false;
		int page = m.group(2).charAt(0) - '0';
		preparer(m.group(1)).whenComplete((pages, souci) -> {
			if (souci != null) ElyndraClient.LOG.warn("Analyse : {}", souci.toString());
			connexion.send(new ServerboundCookieResponsePacket(question, pages == null || pages.size() > PAGES || page >= pages.size() ? null : pages.get(page)));
		});
		return true;
	}

	private static synchronized CompletableFuture<List<byte[]>> preparer(String n) {
		if (n.equals(numero) && reponse != null) return reponse;
		if (mods == null) mods = CompletableFuture.supplyAsync(Analyse::lesMods);      // les fichiers des mods ne changent pas pendant le jeu
		numero = n;
		JsonObject o = new JsonObject();
		o.addProperty("n", n);
		o.addProperty("v", FabricLoader.getInstance().getModContainer(ElyndraClient.MOD).map(x -> x.getMetadata().getVersion().getFriendlyString()).orElse("?"));
		Minecraft mc = Minecraft.getInstance();
		reponse = mc.submit(() -> {
			lesPacks(mc, o);
			o.addProperty("s", leShader());
			return mc.getResourceManager();
		}).thenApplyAsync(r -> {
			lesRoches(r, o);
			return o;
		}).thenCombine(mods, (x, l) -> {
			x.add("m", l);
			List<byte[]> pages = decouper(x.toString());
			return pages.size() <= PAGES ? pages : decouper(sansDetails(x).toString());
		});
		return reponse;
	}

	/** Des centaines de mods : la réponse ne tient plus. On garde l'essentiel (qui, quelle version, quelle empreinte) plutôt que de se taire. */
	static JsonObject sansDetails(JsonObject o) {
		JsonArray l = new JsonArray();
		for (JsonElement m : o.getAsJsonArray("m")) {
			JsonArray c = new JsonArray();
			for (int i = 0; i < 4; i++) c.add(m.getAsJsonArray().get(i));
			l.add(c);
		}
		o.add("m", l);
		return o;
	}

	static List<byte[]> decouper(String json) {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		try (DeflaterOutputStream d = new DeflaterOutputStream(b)) { d.write(json.getBytes(StandardCharsets.UTF_8)); }
		catch (IOException e) { throw new IllegalStateException(e); }
		byte[] tout = b.toByteArray();
		int n = (tout.length + PAGE - 1) / PAGE;
		List<byte[]> l = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			byte[] morceau = Arrays.copyOfRange(tout, i * PAGE, Math.min(tout.length, (i + 1) * PAGE)), p = new byte[morceau.length + 2];
			p[0] = 1;
			p[1] = (byte) n;
			System.arraycopy(morceau, 0, p, 2, morceau.length);
			l.add(p);
		}
		return l;
	}

	private static String court(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }

	/** Les mods chargés : identifiant, nom, version, empreinte, description, auteurs et nom du fichier (jamais son dossier). Ceux contenus dans un autre mod comptent avec lui ; Java, Minecraft et Fabric Loader ne sont pas des mods. */
	private static JsonArray lesMods() {
		JsonArray l = new JsonArray();
		for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
			if (l.size() >= MODS_MAX || c.getContainingMod().isPresent() || c.getMetadata().getType().equals("builtin") || LOADER.contains(c.getMetadata().getId())) continue;
			JsonArray m = new JsonArray();
			m.add(court(c.getMetadata().getId(), 64));
			m.add(court(c.getMetadata().getName(), 60));
			m.add(court(c.getMetadata().getVersion().getFriendlyString(), 40));
			m.add(empreinte(c));
			m.add(court(c.getMetadata().getDescription(), 160));
			m.add(court(String.join(", ", c.getMetadata().getAuthors().stream().map(Person::getName).toList()), 80));
			m.add(nomFichier(c));
			l.add(m);
		}
		return l;
	}

	private static String nomFichier(ModContainer c) {
		if (c.getOrigin().getKind() != ModOrigin.Kind.PATH || c.getOrigin().getPaths().isEmpty()) return "";
		Path f = c.getOrigin().getPaths().get(0).getFileName();
		return f == null ? "" : court(f.toString(), 80);
	}

	private static String empreinte(ModContainer c) {
		try {
			if (c.getOrigin().getKind() != ModOrigin.Kind.PATH || c.getOrigin().getPaths().size() != 1) return "";
			Path f = c.getOrigin().getPaths().get(0);
			if (!Files.isRegularFile(f)) return "";
			MessageDigest h = MessageDigest.getInstance("SHA-256");
			byte[] b = new byte[1 << 16];
			try (InputStream i = Files.newInputStream(f)) { for (int n; (n = i.read(b)) > 0; ) h.update(b, 0, n); }
			return HexFormat.of().formatHex(h.digest()).substring(0, 24);
		} catch (Exception e) { return ""; }
	}

	/** Les packs que le joueur a activés lui-même (p) et leur description (d) : ni ceux de Minecraft et des mods, ni celui du serveur. */
	private static void lesPacks(Minecraft mc, JsonObject o) {
		JsonArray l = new JsonArray(), d = new JsonArray();
		for (Pack p : mc.getResourcePackRepository().getSelectedPacks()) {
			if (l.size() >= PACKS_MAX || !p.getId().startsWith("file/")) continue;
			l.add(court(p.getId().substring(5), 80));
			d.add(court(p.getDescription().getString(), 120));                         // le fichier se renomme en un clic, sa description beaucoup moins
		}
		o.add("p", l);
		o.add("d", d);
	}

	/** Le nom du shader allumé, vide s'il n'y en a pas. Iris n'est pas obligatoire : tout passe par son nom. */
	private static String leShader() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return "";
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
			if (!(boolean) api.getMethod("isShaderPackInUse").invoke(api.getMethod("getInstance").invoke(null))) return "";
			Object nom = Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPackName").invoke(null);
			return nom == null ? "?" : court(nom.toString(), 80);
		} catch (ReflectiveOperationException | LinkageError e) { return "?"; }
	}

	/** Les roches qu'on voit au travers (r), et les packs du joueur qui en sont la cause (c). */
	private static void lesRoches(ResourceManager r, JsonObject o) {
		Roches voir = new Roches(new Roches.Packs() {
			@Override public Roches.@Nullable Lu<JsonObject> json(String espace, String chemin) {
				Resource f = fichier(r, espace, chemin);
				if (f == null) return null;
				try (Reader t = f.openAsReader()) { return new Roches.Lu<>(JsonParser.parseReader(t).getAsJsonObject(), f.sourcePackId()); }
				catch (IOException | RuntimeException e) { return null; }
			}

			@Override public Roches.@Nullable Lu<boolean[]> image(String espace, String chemin) {
				Resource f = fichier(r, espace, chemin);
				if (f == null) return null;
				try (InputStream i = f.open(); NativeImage im = NativeImage.read(i)) {
					int c = Math.min(im.getWidth(), im.getHeight());                 // une image animée empile ses dessins : le premier suffit
					boolean[] b = new boolean[256];
					for (int n = 0; n < 256; n++) b[n] = (im.getPixel((n % 16 * 2 + 1) * c / 32, (n / 16 * 2 + 1) * c / 32) >>> 24) >= 200;
					return new Roches.Lu<>(b, f.sourcePackId());
				} catch (IOException | RuntimeException e) { return null; }
			}
		});
		JsonArray l = new JsonArray(), c = new JsonArray();
		for (String b : ROCHES) if (voir.transparente(b)) l.add(b);
		for (String p : voir.sources) if (p.startsWith("file/") && c.size() < PACKS_MAX) c.add(court(p.substring(5), 80));
		o.add("r", l);
		o.add("c", c);
	}

	private static @Nullable Resource fichier(ResourceManager r, String espace, String chemin) {
		Identifier i = Identifier.tryBuild(espace, chemin);
		return i == null ? null : r.getResource(i).orElse(null);
	}
}
