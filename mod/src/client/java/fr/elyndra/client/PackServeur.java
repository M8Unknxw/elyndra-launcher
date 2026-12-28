package fr.elyndra.client;

import com.google.common.hash.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Le pack du serveur d'Elyndra, gardé d'une partie à l'autre pour ne plus tout recharger en rejoignant.
 *
 * Minecraft range lui-même le pack de chaque serveur dans « downloads ». Après un chargement réussi de celui
 * d'Elyndra, on note seulement son empreinte et son emplacement (config/elyndra-pack.txt), sans rien copier.
 * Au lancement suivant, ce fichier est chargé dès le démarrage ; quand le serveur envoie ensuite le même pack (même empreinte), il est déclaré chargé sans
 * rien recharger. Si le pack a changé, ou au moindre doute, Minecraft fait comme d'habitude.
 * Voir mixin/DownloadedPackSourceMixin.
 */
public final class PackServeur {
	private static final Pattern SHA1 = Pattern.compile("^[0-9a-f]{40}$");

	/** Le dossier du jeu. */
	public static @Nullable Path dossier;
	/** Nombre de rechargements faits « comme d'habitude » pour un pack du serveur (sert aux essais). */
	public static int rechargements;
	/** Rechargements évités (même pack, ou départ du serveur). Sert aux essais. */
	public static int evites;
	/** Essais automatiques seulement : faire comme si on était sur Elyndra. */
	public static boolean essai;

	/** Adresse du serveur qui vient d'envoyer un pack (voir mixin/PackEnvoyeMixin). */
	private static volatile @Nullable String serveur;
	/** Essais automatiques seulement : une autre adresse acceptée (le serveur d'essai tourne sur la même machine). */
	private static final @Nullable String HOTE_ESSAI = System.getenv("ELYNDRA_ESSAI_HOTE");

	private PackServeur() {}

	public static void envoyePar(@Nullable String adresse) {
		serveur = adresse;
	}

	/** L'adresse exacte du serveur (avec ou sans port) : « elyndra-gratuit.exemple.fr » n'est pas Elyndra. */
	public static boolean estElyndra(@Nullable String adresse) {
		return adresse != null && adresse.strip().toLowerCase(Locale.ROOT).replaceFirst(":\\d{1,5}$", "").replaceFirst("\\.$", "").equals("elyndra.mine.fun");
	}

	/** Le dernier pack reçu vient-il d'Elyndra ? */
	public static boolean deElyndra() {
		return essai || vientDe(serveur);
	}

	/** Cette adresse est-elle celle d'Elyndra (ou, pendant les essais, celle du serveur d'essai) ? */
	public static boolean vientDe(@Nullable String adresse) {
		return adresse != null && (estElyndra(adresse) || (HOTE_ESSAI != null && !HOTE_ESSAI.isBlank() && adresse.toLowerCase(Locale.ROOT).startsWith(HOTE_ESSAI)));
	}

	public static String sha1(Path fichier) throws IOException {
		return com.google.common.io.Files.asByteSource(fichier.toFile()).hash(Hashing.sha1()).toString();
	}

	private static @Nullable Path memo() {
		return dossier == null ? null : dossier.resolve("config").resolve("elyndra-pack.txt");
	}

	/** Les lignes du mémo : empreinte puis fichier, ou « refuse » puis empreinte. */
	private static List<String> lireMemo() {
		Path m = memo();
		try {
			return m != null && Files.isRegularFile(m) ? Files.readAllLines(m) : List.of();
		} catch (IOException e) {
			return List.of();
		}
	}

	private static void ecrireMemo(String a, String b) throws IOException {
		Path m = memo();
		if (m == null) return;
		Files.createDirectories(m.getParent());
		Path temp = m.resolveSibling("elyndra-pack.tmp");
		Files.write(temp, List.of(a, b));
		Files.move(temp, m, StandardCopyOption.REPLACE_EXISTING);
	}

	/** Empreinte du pack retenu pour le prochain lancement, ou null. */
	public static @Nullable String retenu() {
		List<String> l = lireMemo();
		return l.size() == 2 && SHA1.matcher(l.get(0)).matches() ? l.get(0) : null;
	}

	/** Un pack qui a fait échouer un chargement n'est plus jamais préchargé. */
	public static void refuser(String empreinte) {
		try {
			ecrireMemo("refuse", empreinte);
		} catch (IOException e) {
			ElyndraClient.LOG.warn("[Elyndra] Pack : impossible de noter le refus", e);
		}
	}

	/** Au démarrage : le fichier retenu, s'il est toujours là et n'a pas changé d'un octet. */
	public static @Nullable Path fichierRetenu() throws IOException {
		Path d = dossier;
		if (d == null) return null;
		reprendreAncienDossier(d);
		String empreinte = retenu();
		if (empreinte == null) return null;
		Path f = d.resolve(lireMemo().get(1));
		return Files.isRegularFile(f) && empreinte.equals(sha1(f)) ? f : null;
	}

	/** Après un chargement réussi : on retient quel fichier de Minecraft contient le pack d'Elyndra. Rien n'est copié. */
	public static void retenir(Path source, String empreinte) {
		Path d = dossier;
		if (d == null || !SHA1.matcher(empreinte).matches()) return;
		if (lireMemo().equals(List.of("refuse", empreinte))) return;
		try {
			Path s = source.toAbsolutePath().normalize(), base = d.toAbsolutePath().normalize();
			ecrireMemo(empreinte, (s.startsWith(base) ? base.relativize(s) : s).toString());
			ElyndraClient.LOG.info("[Elyndra] Pack du serveur retenu pour le prochain lancement ({})", empreinte);
		} catch (IOException e) {
			ElyndraClient.LOG.warn("[Elyndra] Pack : impossible de le retenir, le jeu fera comme d'habitude", e);
		}
	}

	/**
	 * Les versions 0.2.0 et 0.2.1 du mod copiaient le pack dans « elyndra-pack ». On retrouve le même fichier
	 * dans « downloads », puis cet ancien dossier (écrit seulement par le mod) est supprimé.
	 */
	private static void reprendreAncienDossier(Path d) {
		Path ancien = d.resolve("elyndra-pack");
		if (!Files.isDirectory(ancien)) return;
		try {
			List<Path> l;
			try (Stream<Path> s = Files.list(ancien)) {
				l = s.filter(Files::isRegularFile).toList();
			}
			for (Path p : l) {
				String n = p.getFileName().toString();
				if (!n.matches("[0-9a-f]{40}\\.(zip|tmp)|refuse-[0-9a-f]{40}")) continue;
				if (n.endsWith(".zip") && retenu() == null && Files.isDirectory(d.resolve("downloads"))) {
					String e = n.substring(0, 40);
					try (Stream<Path> s = Files.walk(d.resolve("downloads"), 2)) {
						s.filter(f -> f.getFileName().toString().equals(e) && Files.isRegularFile(f)).findFirst().ifPresent(f -> retenir(f, e));
					}
				}
				Files.deleteIfExists(p);
			}
			Files.deleteIfExists(ancien);
		} catch (IOException e) {
			ElyndraClient.LOG.warn("[Elyndra] Pack : ancien dossier « elyndra-pack » impossible à supprimer pour l'instant", e);
		}
	}
}
