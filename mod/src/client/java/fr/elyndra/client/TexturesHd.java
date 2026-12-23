package fr.elyndra.client;

import com.mojang.blaze3d.systems.DeviceInfo;
import com.mojang.blaze3d.systems.DeviceType;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.GpuDeviceBackend;
import com.mojang.blaze3d.systems.RenderSystem;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.vulkan.VK10;
import org.lwjgl.vulkan.VkDevice;
import org.lwjgl.vulkan.VkPhysicalDeviceMemoryProperties;

/**
 * Textures HD (pack Faithful 32x) : activées ou non selon le PC du joueur, avant le tout premier chargement des ressources.
 *
 * Le launcher pose Faithful dans « resourcepacks » (nom de fichier contenant « faithful »). Au démarrage, juste avant que
 * Minecraft applique la liste des packs choisis (Options.loadSelectedResourcePacks, voir mixin/TexturesHdMixin), la carte
 * graphique est déjà prête : on regarde ce qu'elle est, puis on ajoute ou retire Faithful de la liste. Le premier chargement
 * se fait donc directement avec le bon choix : aucun rechargement en plus.
 *
 * - Réglage (écrit par le launcher) : config/elyndra-textures.properties, « mode=auto » (défaut), « mode=oui » ou « mode=non ».
 * - Si le joueur active ou retire Faithful lui-même dans les options du jeu, son choix devient le réglage (mode=oui ou non,
 *   avec « choix_jeu= » le même mode, pour savoir d'où vient le réglage) : il n'est plus jamais réécrasé. Si ensuite le
 *   launcher change le mode, « choix_jeu » ne correspond plus et le réglage redevient celui du launcher.
 * - Résultat de chaque lancement : config/elyndra-textures-detection.properties (lu par le Diagnostic du launcher).
 * Sans pack Faithful dans le dossier, rien ne change. Au moindre problème, rien ne change non plus.
 */
public final class TexturesHd {
	public static final String REGLAGE = "elyndra-textures.properties";
	public static final String DETECTION = "elyndra-textures-detection.properties";

	/** Mémoire pour le jeu (Java) en dessous de laquelle Faithful est retiré (-Xmx4G donne un peu moins de 4096 Mo). */
	static final long RAM_MIN_MO = 3800;
	/** Carte dédiée dont la mémoire vidéo est inconnue : Faithful seulement avec au moins 6 Go pour le jeu. */
	static final long RAM_SANS_VRAM_MO = 5700;
	/** Mémoire vidéo totale minimale (une carte « 4 Go » annonce 4096 Mo). */
	static final long VRAM_MIN_MO = 3500;
	/** Cartes AMD : seule la mémoire vidéo LIBRE au démarrage est connue, un peu moins que le total. */
	static final long VRAM_LIBRE_MIN_MO = 3000;

	public enum Type {
		DEDIEE("dediee"), INTEGREE("integree"), LOGICIEL("logiciel"), VIRTUELLE("virtuelle"), INCONNUE("inconnue");

		public final String nom;

		Type(String nom) {
			this.nom = nom;
		}
	}

	public enum Mode {
		AUTO, OUI, NON;

		public String nom() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	/** Ce que le jeu voit du PC. vramMo = -1 si inconnue, ramJavaMo = -1 si sans limite. */
	public record Materiel(String carte, String fabricant, String api, Type type, long vramMo, boolean vramLibre, long ramJavaMo) {}

	public record Decision(boolean active, String raison) {}

	public record Resultat(Materiel materiel, Mode mode, boolean origineJeu, Decision decision, @Nullable String pack) {}

	/** Dernier résultat (sert aux essais automatiques et au choix du joueur en cours de partie). */
	public static volatile @Nullable Resultat dernier;

	private TexturesHd() {}

	// ------------------------------------------------------------------ démarrage

	/** Appelé dans le constructeur de Minecraft, juste avant Options.loadSelectedResourcePacks (fenêtre et carte graphique prêtes). */
	public static void avantChargement(Options options, PackRepository depot, Path dossierPacks) {
		try {
			appliquer(options, depot, dossierPacks);
		} catch (Throwable t) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : erreur inattendue, rien n'a été changé", t);
		}
	}

	private static void appliquer(Options options, PackRepository depot, Path dossierPacks) {
		Path config = FabricLoader.getInstance().getConfigDir();
		Map<String, String> reglage = lire(config.resolve(REGLAGE));
		Mode mode = mode(reglage.get("mode"));
		String choixJeu = reglage.get("choix_jeu");
		boolean origineJeu = mode != Mode.AUTO && choixJeu != null && mode(choixJeu) == mode;
		Map<String, String> avant = lire(config.resolve(DETECTION));
		Materiel materiel = detecter();

		String pack = plusRecent(depot.getAvailableIds().stream().filter(TexturesHd::estFaithful).toList(), dossierPacks);
		Decision decision;
		if (pack == null) {
			decision = new Decision(false, "le pack Faithful n'est pas installé");
		} else {
			// Faithful ajouté ou retiré depuis le dernier lancement sans passer par nous (options du jeu) : c'est le choix du joueur
			boolean selectionne = options.resourcePacks.stream().anyMatch(TexturesHd::estFaithful);
			String decisionAvant = avant.get("decision");
			if (decisionAvant != null && !avant.getOrDefault("pack", "").isEmpty() && selectionne != "active".equals(decisionAvant)) {
				mode = selectionne ? Mode.OUI : Mode.NON;
				origineJeu = true;
				ecrireReglage(config.resolve(REGLAGE), mode);
				ElyndraClient.LOG.info("[Elyndra] Textures HD : Faithful a été {} dans les options du jeu, ce choix est gardé", selectionne ? "activé" : "retiré");
			}
			decision = decider(materiel, mode, origineJeu);
			Pack p = depot.getPack(pack);
			if (decision.active() && p != null && !p.getCompatibility().isCompatible()) {
				decision = new Decision(false, "le pack Faithful installé n'est pas fait pour cette version du jeu");
			}
			if (choisir(options, pack, decision.active())) options.save();
		}

		Resultat r = new Resultat(materiel, mode, origineJeu, decision, pack);
		dernier = r;
		ecrireDetection(config.resolve(DETECTION), r);
		ElyndraClient.LOG.info("[Elyndra] Textures HD : {} ({}) ; carte « {} » ({}, {}), mémoire vidéo {}, mémoire Java {}, réglage {}, pack {}",
			decision.active() ? "activées" : "désactivées", decision.raison(), materiel.carte(), materiel.fabricant(), materiel.api(),
			materiel.vramMo() < 0 ? "inconnue" : materiel.vramMo() + " Mo" + (materiel.vramLibre() ? " libres" : ""),
			materiel.ramJavaMo() < 0 ? "sans limite" : materiel.ramJavaMo() + " Mo", mode.nom() + (origineJeu ? " (choisi dans le jeu)" : ""),
			pack == null ? "absent" : "« " + pack.substring("file/".length()) + " »");
	}

	/** Le joueur vient de valider l'écran des packs de ressources (Options.updateResourcePacks, voir mixin/OptionsTexturesMixin). */
	public static void choixDuJoueur(List<String> avant, Collection<String> apres) {
		try {
			boolean a = avant.stream().anyMatch(TexturesHd::estFaithful), b = apres.stream().anyMatch(TexturesHd::estFaithful);
			ElyndraClient.LOG.info("[Elyndra] Textures HD : packs validés dans les options (Faithful avant : {}, après : {})", a, b);
			if (a == b) return;
			Path config = FabricLoader.getInstance().getConfigDir();
			Mode mode = b ? Mode.OUI : Mode.NON;
			ecrireReglage(config.resolve(REGLAGE), mode);
			Resultat r = dernier;
			if (r != null) {
				String pack = apres.stream().filter(TexturesHd::estFaithful).findFirst().orElse(r.pack());
				r = new Resultat(r.materiel(), mode, true, decider(r.materiel(), mode, true), pack);
				dernier = r;
				ecrireDetection(config.resolve(DETECTION), r);
			}
			ElyndraClient.LOG.info("[Elyndra] Textures HD : {} par le joueur dans les options du jeu, ce choix est gardé (réglage « {} »)", b ? "activées" : "désactivées", mode.nom());
		} catch (Throwable t) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : choix du joueur impossible à noter", t);
		}
	}

	// ------------------------------------------------------------------ décision

	public static Decision decider(Materiel m, Mode mode, boolean origineJeu) {
		if (mode == Mode.OUI) return new Decision(true, origineJeu ? "tu les as activées toi-même dans les options du jeu" : "tu as choisi « Toujours » dans le launcher");
		if (mode == Mode.NON) return new Decision(false, origineJeu ? "tu les as désactivées toi-même dans les options du jeu" : "tu as choisi « Jamais » dans le launcher");
		switch (m.type()) {
			case LOGICIEL: return new Decision(false, "pas de vraie carte graphique pour le jeu (rendu logiciel)");
			case VIRTUELLE: return new Decision(false, "le jeu tourne dans une machine virtuelle");
			case INTEGREE: return new Decision(false, "ta carte graphique est intégrée au processeur");
			case INCONNUE: return new Decision(false, "ta carte graphique n'a pas été reconnue");
			default: break;
		}
		if (m.ramJavaMo() >= 0 && m.ramJavaMo() < RAM_MIN_MO) return new Decision(false, "le jeu n'a que " + go(m.ramJavaMo()) + " de mémoire (il en faut 4 Go)");
		String libre = m.vramLibre() ? " libre" : "";
		if (m.vramMo() >= 0) {
			if (m.vramMo() < (m.vramLibre() ? VRAM_LIBRE_MIN_MO : VRAM_MIN_MO)) return new Decision(false, "ta carte graphique n'a que " + go(m.vramMo()) + " de mémoire vidéo" + libre + " (il en faut 4 Go)");
			return new Decision(true, "carte graphique dédiée avec " + go(m.vramMo()) + " de mémoire vidéo" + libre);
		}
		if (m.ramJavaMo() < 0 || m.ramJavaMo() >= RAM_SANS_VRAM_MO) return new Decision(true, "carte graphique dédiée et assez de mémoire pour le jeu");
		return new Decision(false, "mémoire vidéo inconnue et moins de 6 Go de mémoire pour le jeu");
	}

	/** « 3 Go », « 1,5 Go ». */
	static String go(long mo) {
		double g = Math.round(mo / 1024.0 * 10) / 10.0;
		return (g == Math.rint(g) ? String.valueOf((long) g) : String.valueOf(g).replace('.', ',')) + " Go";
	}

	// ------------------------------------------------------------------ détection

	private static final Pattern ARC_DEDIEE = Pattern.compile("arc(\\(tm\\))?\\s+(pro\\s+)?[ab]\\d{2,3}");
	private static final Pattern AMD_INTEGREE = Pattern.compile(
		"vega\\s+(3|6|7|8|9|10|11)\\s+graphics"         // Ryzen 2000 à 5000 : « Radeon(TM) Vega 8 Graphics », « Radeon RX Vega 11 Graphics »
		+ "|radeon\\s*(\\(tm\\))?\\s+graphics"           // « AMD Radeon(TM) Graphics », « AMD Radeon Graphics (radeonsi, renoir, ...) »
		+ "|radeon\\s*(\\(tm\\))?\\s+\\d{3}m\\b"         // 610M, 680M, 780M, 890M
		+ "|radeon\\s*(\\(tm\\))?\\s+\\d{4}s\\b"         // 8060S
		+ "|radeon\\s*(\\(tm\\))?\\s+r[2-8]\\s+graphics" // anciens APU « Radeon R7 Graphics »
		+ "|\\bhd\\s*\\d{4}[dg]\\b"                      // anciens APU « HD 7660G »
		+ "|renoir|cezanne|lucienne|picasso|raven|rembrandt|phoenix|vangogh|van gogh|mendocino|raphael|barcelo|strix|krackan|hawk point"
		+ "|gfx90c|gfx1035|gfx1036|gfx1037|gfx1103|gfx1150|gfx1151|gfx1152");
	private static final Pattern AMD_DEDIEE = Pattern.compile("\\brx\\s*\\d|radeon\\s+pro|firepro|\\br9\\s|\\br7\\s+\\d|\\bhd\\s*\\d{4}\\b|vega\\s*(56|64)|\\bvega\\d{2}\\b|\\brx\\s+vega\\b|radeon\\s+vii|\\bfury\\b|navi\\d|polaris|tahiti|hawaii|ellesmere|baffin|lexa");

	/** Le type de carte, d'après son nom (GL_RENDERER, GL_VENDOR) et ce qu'en dit le jeu. Minecraft, en OpenGL, ne reconnaît qu'Intel. */
	public static Type classer(String carte, String fabricant, @Nullable DeviceType typeJeu, boolean vulkan) {
		String c = carte == null ? "" : carte.toLowerCase(Locale.ROOT), t = c + " " + (fabricant == null ? "" : fabricant.toLowerCase(Locale.ROOT));
		if (typeJeu == DeviceType.CPU || contient(t, "llvmpipe", "softpipe", "swrast", "software rasterizer", "lavapipe", "swiftshader", "microsoft basic render", "gdi generic", "mesa offscreen")) return Type.LOGICIEL;
		if (typeJeu == DeviceType.VIRTUAL || contient(t, "virtualbox", "vmware", "svga3d", "virgl", "parallels", "hyper-v", "qxl", "virtio")) return Type.VIRTUELLE;
		if (vulkan && typeJeu == DeviceType.INTEGRATED) return Type.INTEGREE; // en Vulkan, le pilote le dit lui-même
		if (vulkan && typeJeu == DeviceType.DISCRETE) return Type.DEDIEE;
		if (contient(t, "nvidia", "geforce", "quadro", "rtx", "gtx")) return c.contains("tegra") ? Type.INTEGREE : Type.DEDIEE;
		if (t.contains("intel")) return ARC_DEDIEE.matcher(c).find() ? Type.DEDIEE : Type.INTEGREE;
		if (contient(t, "amd", "ati technologies", "radeon")) {
			if (AMD_INTEGREE.matcher(c).find()) return Type.INTEGREE;
			if (AMD_DEDIEE.matcher(c).find()) return Type.DEDIEE;
			return Type.INCONNUE;
		}
		if (contient(t, "adreno", "qualcomm", "mali", "powervr", "apple m", "apple gpu", "videocore", "tegra")) return Type.INTEGREE;
		if (typeJeu == DeviceType.INTEGRATED) return Type.INTEGREE;
		if (typeJeu == DeviceType.DISCRETE) return Type.DEDIEE;
		return Type.INCONNUE;
	}

	private static boolean contient(String t, String... mots) {
		for (String m : mots) if (t.contains(m)) return true;
		return false;
	}

	/** Sur le fil de rendu, carte graphique déjà créée. Ne lève jamais d'exception. */
	static Materiel detecter() {
		long max = Runtime.getRuntime().maxMemory();
		long ram = max == Long.MAX_VALUE ? -1 : max / (1024 * 1024);
		String carte = "inconnue", fabricant = "inconnu", api = "inconnue";
		DeviceType typeJeu = null;
		long vram = -1;
		boolean libre = false;
		try {
			GpuDevice device = RenderSystem.tryGetDevice();
			if (device != null) {
				DeviceInfo info = device.getDeviceInfo();
				carte = propre(info.name());
				fabricant = propre(info.vendorName());
				api = propre(info.backendName());
				typeJeu = info.type();
				if (api.toLowerCase(Locale.ROOT).contains("vulkan")) {
					vram = Vulkan.memoireVideo(device);
				} else {
					long[] v = memoireVideoGl();
					if (v != null) {
						vram = v[0];
						libre = v[1] != 0;
					}
				}
			}
		} catch (Throwable t) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : carte graphique illisible ({})", t.toString());
		}
		Type type;
		try {
			type = classer(carte, fabricant, typeJeu, api.toLowerCase(Locale.ROOT).contains("vulkan"));
		} catch (Throwable t) {
			type = Type.INCONNUE;
		}
		// rendu logiciel ou machine virtuelle : la « mémoire vidéo » annoncée n'a pas de sens (c'est celle du PC)
		if (type == Type.LOGICIEL || type == Type.VIRTUELLE) vram = -1;
		return new Materiel(carte, fabricant, api, type, vram, libre, ram);
	}

	/** Mémoire vidéo en OpenGL : totale sur NVIDIA (GL_NVX_gpu_memory_info), libre sur AMD (GL_ATI_meminfo). {Mo, libre ? 1 : 0} ou null. */
	private static long[] memoireVideoGl() {
		try {
			GLCapabilities caps = GL.getCapabilities();
			if (caps.GL_NVX_gpu_memory_info) {
				int ko = GL11C.glGetInteger(0x9047); // GL_GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX
				viderErreurs();
				if (ko > 0) return new long[] { ko / 1024, 0 };
			}
			if (caps.GL_ATI_meminfo) {
				int[] v = new int[4];
				GL11C.glGetIntegerv(0x87FC, v); // GL_TEXTURE_FREE_MEMORY_ATI
				viderErreurs();
				if (v[0] > 0) return new long[] { v[0] / 1024, 1 };
			}
		} catch (Throwable t) {
			ElyndraClient.LOG.info("[Elyndra] Textures HD : mémoire vidéo inconnue ({})", t.toString());
		}
		return null;
	}

	private static void viderErreurs() {
		for (int i = 0; i < 16 && GL11C.glGetError() != 0; i++) {}
	}

	/** Mémoire vidéo en Vulkan : le plus grand tas « local » de la carte. Classe à part : rien de Vulkan n'est chargé en OpenGL. */
	private static final class Vulkan {
		static long memoireVideo(GpuDevice device) {
			try {
				Object backend = null;
				for (Field f : GpuDevice.class.getDeclaredFields()) {
					if (GpuDeviceBackend.class.isAssignableFrom(f.getType())) {
						f.setAccessible(true);
						backend = f.get(device);
					}
				}
				if (backend == null) return -1;
				VkDevice vk = (VkDevice) backend.getClass().getMethod("vkDevice").invoke(backend);
				try (MemoryStack pile = MemoryStack.stackPush()) {
					VkPhysicalDeviceMemoryProperties p = VkPhysicalDeviceMemoryProperties.malloc(pile);
					VK10.vkGetPhysicalDeviceMemoryProperties(vk.getPhysicalDevice(), p);
					long max = 0;
					for (int i = 0; i < p.memoryHeapCount(); i++) {
						if ((p.memoryHeaps(i).flags() & VK10.VK_MEMORY_HEAP_DEVICE_LOCAL_BIT) != 0) max = Math.max(max, p.memoryHeaps(i).size());
					}
					return max > 0 ? max / (1024 * 1024) : -1;
				}
			} catch (Throwable t) {
				ElyndraClient.LOG.info("[Elyndra] Textures HD : mémoire vidéo Vulkan inconnue ({})", t.toString());
				return -1;
			}
		}
	}

	private static String propre(@Nullable String s) {
		if (s == null) return "inconnue";
		s = s.replaceAll("[\\r\\n\\t]+", " ").trim();
		return s.isEmpty() ? "inconnue" : s;
	}

	// ------------------------------------------------------------------ packs

	/** Un pack Faithful du dossier « resourcepacks » (identifiant « file/… » dont le nom contient « faithful »). */
	public static boolean estFaithful(@Nullable String id) {
		return id != null && id.startsWith("file/") && id.toLowerCase(Locale.ROOT).contains("faithful");
	}

	/** Le plus récent des packs Faithful présents (date du fichier), ou null. */
	static @Nullable String plusRecent(List<String> ids, Path dossier) {
		String mieux = null;
		long date = Long.MIN_VALUE;
		for (String id : ids) {
			long d;
			try {
				d = Files.getLastModifiedTime(dossier.resolve(id.substring("file/".length()))).toMillis();
			} catch (IOException | RuntimeException e) {
				d = Long.MIN_VALUE + 1;
			}
			if (mieux == null || d > date || d == date && id.compareTo(mieux) > 0) {
				mieux = id;
				date = d;
			}
		}
		return mieux;
	}

	/**
	 * Met Faithful (un seul : le plus récent) dans la liste des packs choisis, ou l'en retire. Il garde sa place s'il y était
	 * déjà ; sinon il va en haut des packs du joueur, comme quand il était dans le pack du serveur. true si la liste a changé.
	 */
	static boolean choisir(Options options, String pack, boolean active) {
		List<String> avant = options.resourcePacks, apres = new ArrayList<>();
		int place = -1;
		for (String id : avant) {
			if (estFaithful(id)) {
				if (place < 0) place = apres.size();
			} else {
				apres.add(id);
			}
		}
		if (active) apres.add(place < 0 ? apres.size() : place, pack);
		List<String> incompatibles = new ArrayList<>(options.incompatibleResourcePacks);
		boolean inc = incompatibles.removeIf(TexturesHd::estFaithful);
		if (apres.equals(avant) && !inc) return false;
		options.resourcePacks = apres;
		options.incompatibleResourcePacks = incompatibles;
		return true;
	}

	// ------------------------------------------------------------------ fichiers

	static Mode mode(@Nullable String s) {
		if (s == null) return Mode.AUTO;
		return switch (s.trim().toLowerCase(Locale.ROOT)) {
			case "oui", "true", "on", "yes", "1", "toujours" -> Mode.OUI;
			case "non", "false", "off", "no", "0", "jamais" -> Mode.NON;
			default -> Mode.AUTO;
		};
	}

	/** Le texte d'un fichier : UTF-8, ou Windows-1252 à défaut (fichier modifié à la main). */
	private static String texte(Path f) throws IOException {
		byte[] octets = Files.readAllBytes(f);
		try {
			return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(octets)).toString();
		} catch (CharacterCodingException e) {
			return new String(octets, Charset.forName("windows-1252"));
		}
	}

	/** Fichier « clé=valeur ». Vide s'il n'existe pas ou est illisible. */
	public static Map<String, String> lire(Path f) {
		Map<String, String> r = new HashMap<>();
		try {
			if (!Files.isRegularFile(f)) return r;
			for (String l : texte(f).split("\\R")) {
				l = l.replace("\uFEFF", "").trim();
				if (l.isEmpty() || l.startsWith("#") || l.startsWith("!")) continue;
				int i = l.indexOf('=');
				if (i <= 0) continue;
				r.put(l.substring(0, i).trim().toLowerCase(Locale.ROOT), l.substring(i + 1).trim());
			}
		} catch (IOException | RuntimeException e) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : {} illisible ({})", f.getFileName(), e.toString());
		}
		return r;
	}

	/** Écrit « mode=… » et « choix_jeu=… » (choix fait dans le jeu) dans le réglage, en gardant les autres lignes. */
	static void ecrireReglage(Path f, Mode mode) {
		try {
			List<String> lignes = new ArrayList<>();
			if (Files.isRegularFile(f)) {
				for (String l : texte(f).split("\\R")) {
					l = l.replace("\uFEFF", "");
					int i = l.indexOf('=');
					String cle = i > 0 ? l.substring(0, i).trim().toLowerCase(Locale.ROOT) : "";
					if (cle.equals("mode") || cle.equals("choix_jeu")) continue;
					if (!l.isBlank()) lignes.add(l);
				}
			} else {
				lignes.add("# Textures HD (pack Faithful) : auto = selon ton PC, oui = toujours, non = jamais. Se règle dans le launcher (Paramètres > Jeu).");
			}
			lignes.add("mode=" + mode.nom());
			lignes.add("choix_jeu=" + mode.nom());
			ecrire(f, String.join("\n", lignes) + "\n");
		} catch (IOException | RuntimeException e) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : réglage impossible à écrire ({})", e.toString());
		}
	}

	private static void ecrireDetection(Path f, Resultat r) {
		Materiel m = r.materiel();
		String integree = switch (m.type()) {
			case DEDIEE -> "false";
			case INTEGREE -> "true";
			default -> "inconnu";
		};
		StringBuilder s = new StringBuilder("# Écrit par le mod Elyndra à chaque lancement : ce que le jeu voit de ton PC, et la décision pour les textures HD (Faithful).\n");
		ligne(s, "carte", m.carte());
		ligne(s, "fabricant", m.fabricant());
		ligne(s, "api", m.api());
		ligne(s, "type", m.type().nom);
		ligne(s, "integree", integree);
		ligne(s, "vram_mo", m.vramMo() < 0 ? "" : String.valueOf(m.vramMo()));
		ligne(s, "vram_libre", m.vramMo() < 0 ? "" : String.valueOf(m.vramLibre()));
		ligne(s, "ram_java_mo", m.ramJavaMo() < 0 ? "" : String.valueOf(m.ramJavaMo()));
		ligne(s, "mode", r.mode().nom());
		ligne(s, "origine", r.origineJeu() ? "jeu" : "launcher");
		ligne(s, "decision", r.decision().active() ? "active" : "desactive");
		ligne(s, "raison", r.decision().raison());
		ligne(s, "pack", r.pack() == null ? "" : r.pack().substring("file/".length()));
		ligne(s, "date", OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).toString());
		try {
			ecrire(f, s.toString());
		} catch (IOException | RuntimeException e) {
			ElyndraClient.LOG.warn("[Elyndra] Textures HD : résultat impossible à écrire ({})", e.toString());
		}
	}

	private static void ligne(StringBuilder s, String cle, String valeur) {
		s.append(cle).append('=').append(valeur.replaceAll("[\\r\\n]+", " ")).append('\n');
	}

	private static void ecrire(Path f, String contenu) throws IOException {
		Files.createDirectories(f.getParent());
		Path temp = f.resolveSibling(f.getFileName() + ".tmp");
		Files.writeString(temp, contenu, StandardCharsets.UTF_8);
		try {
			Files.move(temp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(temp, f, StandardCopyOption.REPLACE_EXISTING);
		}
	}
}
