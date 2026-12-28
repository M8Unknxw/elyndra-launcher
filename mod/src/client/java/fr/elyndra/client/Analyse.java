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
	/** Des blocs qu'on voit partout sous terre : s'ils sont transparents, on voit les minerais au travers. */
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
			connexion.send(new ServerboundCookieResponsePacket(question, pages == null || page >= pages.size() ? null : pages.get(page)));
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
			o.add("p", lesPacks(mc));
			o.addProperty("s", leShader());
			return mc.getResourceManager();
		}).thenApplyAsync(r -> {
			o.add("r", rochesTransparentes(r));
			return o;
		}).thenCombine(mods, (x, l) -> {
			x.add("m", l);
			return decouper(x.toString());
		});
		return reponse;
	}

	static List<byte[]> decouper(String json) {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		try (DeflaterOutputStream d = new DeflaterOutputStream(b)) { d.write(json.getBytes(StandardCharsets.UTF_8)); }
		catch (IOException e) { throw new IllegalStateException(e); }
		byte[] tout = b.toByteArray();
		int n = (tout.length + PAGE - 1) / PAGE;
		if (n > PAGES) throw new IllegalStateException("réponse trop longue");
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

	/** Les mods chargés : identifiant, nom, version et empreinte du fichier. Ceux contenus dans un autre mod comptent avec lui ; Java, Minecraft et Fabric Loader ne sont pas des mods. */
	private static JsonArray lesMods() {
		JsonArray l = new JsonArray();
		for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
			if (l.size() >= MODS_MAX || c.getContainingMod().isPresent() || c.getMetadata().getType().equals("builtin") || LOADER.contains(c.getMetadata().getId())) continue;
			JsonArray m = new JsonArray();
			m.add(court(c.getMetadata().getId(), 64));
			m.add(court(c.getMetadata().getName(), 60));
			m.add(court(c.getMetadata().getVersion().getFriendlyString(), 40));
			m.add(empreinte(c));
			l.add(m);
		}
		return l;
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

	/** Les packs que le joueur a activés lui-même : ni ceux de Minecraft et des mods, ni celui du serveur. */
	private static JsonArray lesPacks(Minecraft mc) {
		JsonArray l = new JsonArray();
		for (Pack p : mc.getResourcePackRepository().getSelectedPacks()) if (l.size() < PACKS_MAX && p.getId().startsWith("file/")) l.add(court(p.getId().substring(5), 80));
		return l;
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

	private static JsonArray rochesTransparentes(ResourceManager r) {
		JsonArray l = new JsonArray();
		for (String b : ROCHES) if (imageVide(r, b) || modeleVide(r, b)) l.add(b);
		return l;
	}

	private static boolean imageVide(ResourceManager r, String bloc) {
		Resource f = r.getResource(Identifier.withDefaultNamespace("textures/block/" + bloc + ".png")).orElse(null);
		if (f == null) return false;
		try (InputStream i = f.open(); NativeImage im = NativeImage.read(i)) {
			int vides = 0, pas = Math.max(1, im.getWidth() / 16), n = 0;
			for (int y = 0; y < Math.min(im.getHeight(), im.getWidth()); y += pas) for (int x = 0; x < im.getWidth(); x += pas, n++) if ((im.getPixel(x, y) >>> 24) < 128) vides++;
			return vides * 10 > n * 4;
		} catch (IOException | RuntimeException e) { return false; }
	}

	/** Le bloc est-il dessiné par un modèle sans aucune face ? */
	private static boolean modeleVide(ResourceManager r, String bloc) {
		JsonObject etat = json(r, "blockstates/" + bloc + ".json");
		if (etat == null || !etat.has("variants")) return false;
		try {
			JsonElement v = etat.getAsJsonObject("variants").entrySet().iterator().next().getValue();
			Identifier m = Identifier.parse((v.isJsonArray() ? v.getAsJsonArray().get(0) : v).getAsJsonObject().get("model").getAsString());
			if (m.getPath().endsWith("block/air")) return true;
			Resource f = r.getResource(Identifier.fromNamespaceAndPath(m.getNamespace(), "models/" + m.getPath() + ".json")).orElse(null);
			if (f == null) return false;
			try (Reader t = f.openAsReader()) {
				JsonObject o = JsonParser.parseReader(t).getAsJsonObject();
				return o.has("elements") ? o.getAsJsonArray("elements").isEmpty() : o.has("parent") && o.get("parent").getAsString().endsWith("block/air");
			}
		} catch (Exception e) { return false; }
	}

	private static @Nullable JsonObject json(ResourceManager r, String chemin) {
		Resource f = r.getResource(Identifier.withDefaultNamespace(chemin)).orElse(null);
		if (f == null) return null;
		try (Reader t = f.openAsReader()) { return JsonParser.parseReader(t).getAsJsonObject(); }
		catch (Exception e) { return null; }
	}
}
