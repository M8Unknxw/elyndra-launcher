package fr.elyndra.client;

import com.google.common.hash.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Le pack du serveur d'Elyndra, gardé d'une partie à l'autre pour ne plus tout recharger en rejoignant.
 *
 * Après un chargement réussi du pack envoyé par Elyndra, une copie est rangée dans le dossier du jeu,
 * sous « elyndra-pack/&lt;empreinte sha1&gt;.zip ». Au lancement suivant, cette copie est chargée dès le
 * démarrage ; quand le serveur envoie ensuite le même pack (même empreinte), il est déclaré chargé sans
 * rien recharger. Si le pack a changé, ou au moindre doute, Minecraft fait comme d'habitude.
 * Voir mixin/DownloadedPackSourceMixin.
 */
public final class PackServeur {
	private static final Pattern SHA1 = Pattern.compile("^[0-9a-f]{40}$");

	/** Dossier des copies (à côté de « downloads », dans le dossier du jeu). */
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

	/** Le dernier pack reçu vient-il d'Elyndra ? */
	public static boolean deElyndra() {
		String s = serveur;
		if (essai) return true;
		if (s == null) return false;
		s = s.toLowerCase(Locale.ROOT);
		return s.contains("elyndra") || (HOTE_ESSAI != null && !HOTE_ESSAI.isBlank() && s.startsWith(HOTE_ESSAI));
	}

	public static String sha1(Path fichier) throws IOException {
		return com.google.common.io.Files.asByteSource(fichier.toFile()).hash(Hashing.sha1()).toString();
	}

	private static String nom(Path p) {
		String n = p.getFileName().toString();
		return n.endsWith(".zip") ? n.substring(0, n.length() - 4) : n;
	}

	/** Un pack déjà refusé (il avait fait échouer un chargement) n'est plus jamais préchargé. */
	private static boolean refuse(Path dossier, String empreinte) {
		return Files.exists(dossier.resolve("refuse-" + empreinte));
	}

	public static void refuser(String empreinte) {
		if (dossier == null) return;
		try {
			Files.createDirectories(dossier);
			Files.writeString(dossier.resolve("refuse-" + empreinte), "Ce pack a fait échouer le chargement : il ne sera plus préchargé.\n");
		} catch (IOException e) {
			ElyndraClient.LOG.warn("[Elyndra] Pack : impossible de noter le refus", e);
		}
	}

	/**
	 * Au démarrage : la copie la plus récente dont le contenu correspond bien à son empreinte.
	 * Les autres copies (anciennes versions, fichiers temporaires) sont supprimées : rien n'est encore ouvert.
	 */
	public static @Nullable Path copieValide(Path dossier) throws IOException {
		if (!Files.isDirectory(dossier)) return null;
		List<Path> copies;
		try (Stream<Path> s = Files.list(dossier)) {
			copies = s.filter(Files::isRegularFile).sorted(Comparator.comparingLong(PackServeur::date).reversed()).toList();
		}
		Path garde = null;
		for (Path p : copies) {
			String n = p.getFileName().toString();
			if (n.startsWith("refuse-")) continue;
			boolean candidat = garde == null && n.endsWith(".zip") && SHA1.matcher(nom(p)).matches() && !refuse(dossier, nom(p));
			if (candidat && nom(p).equals(sha1(p))) {
				garde = p;
			} else {
				try {
					Files.deleteIfExists(p);
				} catch (IOException e) {
					ElyndraClient.LOG.warn("[Elyndra] Pack : ancienne copie impossible à supprimer ({}), elle le sera plus tard", n);
				}
			}
		}
		return garde;
	}

	private static long date(Path p) {
		try {
			return Files.getLastModifiedTime(p).toMillis();
		} catch (IOException e) {
			return 0L;
		}
	}

	/** Après un chargement réussi : copie du pack d'Elyndra, en arrière-plan (fichier temporaire puis renommage). */
	public static void garder(Path source, String empreinte) {
		Path d = dossier;
		if (d == null || !SHA1.matcher(empreinte.toLowerCase(Locale.ROOT)).matches()) return;
		Thread.ofPlatform().daemon().name("Elyndra pack").start(() -> {
			try {
				Files.createDirectories(d);
				Path cible = d.resolve(empreinte + ".zip");
				if (Files.exists(cible)) {
					Files.setLastModifiedTime(cible, java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
					return;
				}
				Path temp = d.resolve(empreinte + ".tmp");
				Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
				if (!empreinte.equals(sha1(temp))) {
					Files.deleteIfExists(temp);
					ElyndraClient.LOG.warn("[Elyndra] Pack : la copie ne correspond pas, ignorée");
					return;
				}
				Files.move(temp, cible, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				ElyndraClient.LOG.info("[Elyndra] Pack du serveur gardé pour le prochain lancement ({})", empreinte);
			} catch (IOException e) {
				ElyndraClient.LOG.warn("[Elyndra] Pack : copie impossible, le jeu fera comme d'habitude", e);
			}
		});
	}
}
