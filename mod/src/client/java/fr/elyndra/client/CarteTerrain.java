package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Le terrain, tel que le site le publie (carte.php?monde=&x=&z=) : un morceau = 512 blocs de côté, une image de 256 pixels. Seuls les endroits déjà explorés et montrés par le site
 * existent ; ailleurs le site répond « rien », et la carte reste vierge. Tout se télécharge et se calcule hors du fil d'affichage.
 * Bornes : 110 morceaux en mémoire, 160 textures, 64 Mo sur le disque (config/elyndra-carte/), deux demandes à la fois. L'image doit être un PNG de 256 sur 256, vérifié avant de l'ouvrir.
 */
final class CarteTerrain {
	static final int COTE = 256, BLOCS = 512;
	/** Les deux façons de peindre. */
	static final int VRAI = 0, PARCHEMIN = 1;
	private static final int PNG_MAX = 400 << 10, MORCEAUX = 110, TEXTURES = 160;
	private static final long DISQUE_MAX = 64L << 20, FRAIS = 6 * 3_600_000L, REVOIR = 10 * 60_000L;

	private record Cle(String monde, int x, int z) {}
	private static final class Morceau {
		volatile int @Nullable [] px;                                      // 0xAARRGGBB ; transparent : jamais exploré
		volatile boolean pret, enCours;                                    // pret : on a la réponse, même « rien ici »
		volatile long luA, reessai;
		volatile int essais;
		long vu;
	}
	private static final class Image { @Nullable Identifier id; long enCours; long vu; }

	private static final Map<Cle, Morceau> MORCEAUX_LUS = new HashMap<>();
	private static final Map<String, Image> IMAGES = new HashMap<>();
	private static final Deque<Runnable> A_POSER = new ArrayDeque<>();
	private static final ExecutorService OUVRIERS = Executors.newFixedThreadPool(2, r -> { Thread t = new Thread(r, "Elyndra-carte"); t.setDaemon(true); t.setPriority(Thread.MIN_PRIORITY); return t; });
	/** Change à chaque morceau arrivé : la carte transparente se refait. */
	static volatile int version;
	private static int numero;
	private static boolean range;

	private CarteTerrain() {}

	static void calculer(Runnable r) { OUVRIERS.execute(r); }
	static int morceaux() { return MORCEAUX_LUS.size(); }
	static int textures() { return IMAGES.size(); }

	/** Une fois par image : pose au plus quatre textures, et libère ce qui ne sert plus. Fil d'affichage. */
	static void tour() {
		for (int i = 0; i < 4 && !A_POSER.isEmpty(); i++) A_POSER.poll().run();
		if (IMAGES.size() > TEXTURES) vider(IMAGES, TEXTURES * 3 / 4, i -> i.enCours != 0 ? Long.MAX_VALUE : i.vu, i -> { if (i.id != null) Minecraft.getInstance().getTextureManager().release(i.id); });
		if (MORCEAUX_LUS.size() > MORCEAUX) vider(MORCEAUX_LUS, MORCEAUX * 3 / 4, m -> m.enCours ? Long.MAX_VALUE : m.vu, m -> {});
	}

	private static <K, V> void vider(Map<K, V> m, int garder, java.util.function.ToLongFunction<V> age, java.util.function.Consumer<V> fin) {
		List<Map.Entry<K, V>> l = new ArrayList<>(m.entrySet());
		l.sort(Comparator.comparingLong(e -> age.applyAsLong(e.getValue())));
		for (int i = 0; i < l.size() - garder; i++) if (age.applyAsLong(l.get(i).getValue()) != Long.MAX_VALUE) { fin.accept(l.get(i).getValue()); m.remove(l.get(i).getKey()); }
	}

	/** Départ du serveur : tout est rendu. */
	static void oublier() {
		for (Image i : IMAGES.values()) if (i.id != null) Minecraft.getInstance().getTextureManager().release(i.id);
		IMAGES.clear();
		MORCEAUX_LUS.clear();
		A_POSER.clear();
		version++;
	}

	// ------------------------------------------------------------------ les morceaux

	/** Les pixels de ce morceau, ou nul : pas encore là, ou rien à montrer. Fil d'affichage. */
	static int @Nullable [] pixels(String monde, int x, int z) {
		Morceau m = morceau(monde, x, z);
		return m == null ? null : m.px;
	}

	/** 0 : il arrive, 1 : le voilà, 2 : le site n'a rien ici, 3 : le site ne répond pas. */
	static int etat(String monde, int x, int z) {
		Morceau m = morceau(monde, x, z);
		return m == null || m.pret && m.px == null ? 2 : m.px != null ? 1 : m.essais > 0 ? 3 : 0;
	}

	private static @Nullable Morceau morceau(String monde, int x, int z) {
		if (monde.isEmpty() || Math.abs(x) > 60_000 || Math.abs(z) > 60_000) return null;
		Cle c = new Cle(monde, x, z);
		Morceau m = MORCEAUX_LUS.computeIfAbsent(c, k -> new Morceau());
		long t = System.currentTimeMillis();
		m.vu = System.nanoTime();
		boolean vieux = m.pret && t - m.luA > (m.px == null ? REVOIR : FRAIS);
		if (!m.enCours && (!m.pret || vieux) && t >= m.reessai) {
			m.enCours = true;
			OUVRIERS.execute(() -> charger(c, m));
		}
		return m;
	}

	private static Path dossier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-carte"); }

	private static void charger(Cle c, Morceau m) {
		Path f = dossier().resolve(c.monde).resolve(c.x + "." + c.z + ".png");
		try {
			ranger();
			if (!m.pret && Files.isRegularFile(f) && Files.size(f) <= PNG_MAX) try {     // d'abord ce qu'on a déjà
				poser(m, lire(Files.readAllBytes(f)));
				if (System.currentTimeMillis() - Files.getLastModifiedTime(f).toMillis() < FRAIS) { m.luA = Files.getLastModifiedTime(f).toMillis(); return; }
			} catch (IOException e) { Files.deleteIfExists(f); }
			byte[] b = demander(c);
			if (b == null) {                                               // le site ne montre rien ici (ou plus) : on ne garde pas l'ancienne image
				Files.deleteIfExists(f);
				poser(m, null);
			} else {
				poser(m, lire(b));
				Files.createDirectories(f.getParent());
				Path t = f.resolveSibling(f.getFileName() + ".tmp");
				Files.write(t, b);
				Files.move(t, f, StandardCopyOption.REPLACE_EXISTING);
			}
			m.luA = System.currentTimeMillis();
			m.essais = 0;
		} catch (Exception e) {
			m.essais++;
			m.reessai = System.currentTimeMillis() + Math.min(600_000L, 15_000L << Math.min(6, m.essais - 1));   // site injoignable : on insiste de moins en moins
			if (m.essais == 1) ElyndraClient.LOG.info("Carte : morceau {} {} indisponible ({})", c.x, c.z, e.toString());
		} finally { m.enCours = false; }
	}

	private static void poser(Morceau m, int @Nullable [] px) {
		if (m.pret && java.util.Arrays.equals(m.px, px)) return;
		m.px = px;
		m.pret = true;
		version++;
	}

	/** Nul : le site n'a rien à montrer ici. */
	private static byte @Nullable [] demander(Cle c) throws Exception {
		Exception souci = null;
		for (String site : Patchnotes.SITES) try {
			HttpRequest q = HttpRequest.newBuilder(URI.create(site + "/carte.php?monde=" + c.monde + "&x=" + c.x + "&z=" + c.z)).timeout(Duration.ofSeconds(20)).header("User-Agent", "Elyndra-Mod").GET().build();
			HttpResponse<byte[]> r = Patchnotes.HTTP.send(q, HttpResponse.BodyHandlers.limiting(HttpResponse.BodyHandlers.ofByteArray(), PNG_MAX));
			if (r.statusCode() == 200) return r.body();
			if (r.statusCode() == 404) return null;
			throw new IOException("réponse " + r.statusCode());
		} catch (Exception e) { souci = e; }
		throw souci == null ? new IOException("aucun site") : souci;
	}

	/** La taille est lue dans l'en-tête avant d'ouvrir l'image : pas d'image géante cachée dans un petit fichier. */
	private static int[] lire(byte[] b) throws IOException {
		ByteBuffer t = ByteBuffer.wrap(b);
		if (b.length < 33 || t.getInt(0) != 0x89504E47 || t.getInt(4) != 0x0D0A1A0A || t.getInt(16) != COTE || t.getInt(20) != COTE) throw new IOException("ce n'est pas un morceau de carte");
		try (NativeImage im = NativeImage.read(b)) {
			int[] p = im.getPixels();
			if (p.length != COTE * COTE) throw new IOException("mauvaise taille");
			return p;
		}
	}

	/** Une fois par partie : les images les plus anciennes partent quand le dossier devient trop gros. */
	private static synchronized void ranger() {
		if (range) return;
		range = true;
		try (Stream<Path> s = Files.isDirectory(dossier()) ? Files.walk(dossier(), 2) : Stream.empty()) {
			List<Path> l = new ArrayList<>(s.filter(Files::isRegularFile).toList());
			Map<Path, FileTime> age = new HashMap<>();
			long total = 0;
			for (Path p : l) { age.put(p, Files.getLastModifiedTime(p)); total += Files.size(p); }
			l.sort(Comparator.comparing(age::get));
			for (Iterator<Path> i = l.iterator(); total > DISQUE_MAX && i.hasNext(); ) { Path p = i.next(); total -= Files.size(p); Files.delete(p); }
		} catch (IOException e) { ElyndraClient.LOG.warn("Carte : dossier non rangé ({})", e.toString()); }
	}

	// ------------------------------------------------------------------ les textures de la grande carte

	/** La texture de ce morceau, réduite « niveau » fois de moitié, ou nul tant qu'elle n'est pas prête. Fil d'affichage. */
	static @Nullable Identifier texture(String monde, int x, int z, int style, int niveau) {
		Morceau m = morceau(monde, x, z);
		int[] px = m == null ? null : m.px;
		if (px == null) return null;
		Image i = IMAGES.computeIfAbsent(monde + "/" + x + "/" + z + "/" + style + niveau + "/" + System.identityHashCode(px), k -> new Image());
		i.vu = System.nanoTime();
		if (i.id != null || i.enCours != 0 && i.vu - i.enCours < 8_000_000_000L) return i.id;
		i.enCours = i.vu;
		OUVRIERS.execute(() -> {
			NativeImage im = peindre(px, style, niveau);
			Minecraft.getInstance().execute(() -> A_POSER.add(() -> {
				i.enCours = 0;
				if (i.id != null || !IMAGES.containsValue(i)) { im.close(); return; }          // parti entre-temps
				Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "carte_morceau/" + numero++);
				Minecraft.getInstance().getTextureManager().register(id, style == PARCHEMIN || niveau > 0 ? new CarteFormes.Douce("morceau de carte", im) : new DynamicTexture(() -> "Elyndra : morceau de carte", im));
				i.id = id;
			}));
		});
		return null;
	}

	private static NativeImage peindre(int[] px, int style, int niveau) {
		int n = 1 << niveau, c = COTE / n;
		NativeImage im = new NativeImage(c, c, false);
		for (int y = 0; y < c; y++) for (int x = 0; x < c; x++) {
			int r = 0, v = 0, b = 0, a = 0;
			for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) {
				int p = px[(y * n + j) * COTE + x * n + i];
				if (p >>> 24 < 128) continue;
				r += p >> 16 & 255; v += p >> 8 & 255; b += p & 255; a++;
			}
			int t = 0;
			if (a > 0) { t = r / a << 16 | v / a << 8 | b / a; t = (style == PARCHEMIN ? parchemin(t) : t) & 0xFFFFFF | a * 255 / (n * n) << 24; }
			else if (style == PARCHEMIN) t = CarteEcran.VIERGE & 0xFFFFFF;
			im.setPixel(x, y, t);
		}
		return im;
	}

	private static double borne(double x) { return Math.clamp(x, 0, 1); }

	/** La couleur d'encre du croquis : un sépia chaud, un peu délavé (les mêmes calculs qu'un navigateur : sepia .88, saturate .95, contrast .86, brightness 1.22, hue-rotate -6°). */
	static int parchemin(int p) {
		double r = (p >> 16 & 255) / 255.0, v = (p >> 8 & 255) / 255.0, b = (p & 255) / 255.0, s = .88, q = 1 - s;
		double r1 = borne(r * (.393 * s + q) + v * .769 * s + b * .189 * s), v1 = borne(r * .349 * s + v * (.686 * s + q) + b * .168 * s), b1 = borne(r * .272 * s + v * .534 * s + b * (.131 * s + q));
		double g = (r1 * .213 + v1 * .715 + b1 * .072) * .05;
		r1 = borne(borne((r1 * .95 + g - .5) * .86 + .5) * 1.22);
		v1 = borne(borne((v1 * .95 + g - .5) * .86 + .5) * 1.22);
		b1 = borne(borne((b1 * .95 + g - .5) * .86 + .5) * 1.22);
		double c = .99452, d = -.10453;
		r = borne(r1 * (.213 + c * .787 - d * .213) + v1 * (.715 - c * .715 - d * .715) + b1 * (.072 - c * .072 + d * .928));
		v = borne(r1 * (.213 - c * .213 + d * .143) + v1 * (.715 + c * .285 + d * .14) + b1 * (.072 - c * .072 - d * .283));
		b = borne(r1 * (.213 - c * .213 - d * .787) + v1 * (.715 - c * .715 + d * .715) + b1 * (.072 + c * .928 + d * .072));
		return (int) (r * 255) << 16 | (int) (v * 255) << 8 | (int) (b * 255);
	}
}
