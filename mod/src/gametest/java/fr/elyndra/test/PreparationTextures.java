package fr.elyndra.test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/**
 * Essais des textures HD : avant le démarrage du jeu (le dossier du jeu d'essai vient d'être vidé), on pose ce que le
 * launcher et les lancements précédents auraient laissé. ELYNDRA_ESSAI_TEXTURES choisit la situation :
 *  - oui    : réglage « Toujours », premier lancement ;
 *  - auto   : réglage automatique, Faithful (ancienne version) activé au lancement précédent ;
 *  - manuel : réglage automatique, mais le joueur avait activé Faithful lui-même dans les options du jeu.
 * Deux faux packs Faithful : un ancien et un récent (c'est le récent qui doit être pris). Leur diamant fait 32 pixels.
 */
public class PreparationTextures implements PreLaunchEntrypoint {
	public static final String RECENT = "Faithful 32x - essai.zip";
	public static final String ANCIEN = "Faithful 32x - ancien.zip";

	@Override
	public void onPreLaunch() {
		String situation = System.getenv("ELYNDRA_ESSAI_TEXTURES");
		if (situation == null || situation.isBlank()) return;
		try {
			Path jeu = FabricLoader.getInstance().getGameDir(), config = FabricLoader.getInstance().getConfigDir();
			Path packs = jeu.resolve("resourcepacks");
			Files.createDirectories(packs);
			Files.createDirectories(config);
			pack(packs.resolve(ANCIEN), 0xFF2080FF);
			Files.setLastModifiedTime(packs.resolve(ANCIEN), FileTime.fromMillis(System.currentTimeMillis() - 30L * 24 * 3600 * 1000));
			pack(packs.resolve(RECENT), 0xFFFF00FF);
			switch (situation) {
				case "oui" -> ecrire(config.resolve("elyndra-textures.properties"), "mode=oui\n");
				case "auto" -> {
					ecrire(config.resolve("elyndra-textures.properties"), "mode=auto\n");
					options(jeu, ANCIEN);
					ecrire(config.resolve("elyndra-textures-detection.properties"), "decision=active\npack=" + ANCIEN + "\n");
				}
				case "manuel" -> {
					ecrire(config.resolve("elyndra-textures.properties"), "mode=auto\n");
					options(jeu, RECENT);
					ecrire(config.resolve("elyndra-textures-detection.properties"), "decision=desactive\npack=" + RECENT + "\n");
				}
				default -> throw new IllegalArgumentException("ELYNDRA_ESSAI_TEXTURES inconnu : " + situation);
			}
			System.out.println("[Essai textures] situation « " + situation + " » préparée dans " + jeu);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static void ecrire(Path f, String texte) throws IOException {
		Files.writeString(f, texte, StandardCharsets.UTF_8);
	}

	/** options.txt avec Faithful parmi les packs choisis (on ne touche qu'à cette ligne si le fichier existe déjà). */
	private static void options(Path jeu, String pack) throws IOException {
		Path f = jeu.resolve("options.txt");
		String ligne = "resourcePacks:[\"vanilla\",\"file/" + pack + "\"]";
		List<String> lignes = new ArrayList<>();
		if (Files.isRegularFile(f)) {
			for (String l : Files.readAllLines(f, StandardCharsets.UTF_8)) if (!l.startsWith("resourcePacks:")) lignes.add(l);
		} else {
			String v = versionDonnees();
			if (v != null) lignes.add("version:" + v);
			lignes.add("onboardAccessibility:false");
		}
		lignes.add(ligne);
		Files.write(f, lignes, StandardCharsets.UTF_8);
	}

	/** La version des données du jeu (même valeur que la ligne « version » d'options.txt), lue dans version.json. */
	private static String versionDonnees() {
		try (InputStream in = PreparationTextures.class.getClassLoader().getResourceAsStream("version.json")) {
			if (in == null) return null;
			Matcher m = Pattern.compile("\"world_version\"\\s*:\\s*(\\d+)").matcher(new String(in.readAllBytes(), StandardCharsets.UTF_8));
			return m.find() ? m.group(1) : null;
		} catch (IOException e) {
			return null;
		}
	}

	/** Un faux Faithful : pack.mcmeta et un diamant de 32 x 32 pixels. */
	private static void pack(Path chemin, int couleur) throws IOException {
		try (OutputStream o = Files.newOutputStream(chemin); ZipOutputStream z = new ZipOutputStream(o)) {
			z.putNextEntry(new ZipEntry("pack.mcmeta"));
			z.write("{\"pack\":{\"description\":\"Faithful (essai Elyndra)\",\"pack_format\":84,\"supported_formats\":[32,9999],\"min_format\":32,\"max_format\":9999}}".getBytes(StandardCharsets.UTF_8));
			z.putNextEntry(new ZipEntry("assets/minecraft/textures/item/diamond.png"));
			z.write(image(32, couleur));
		}
	}

	private static byte[] image(int cote, int couleur) throws IOException {
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(cote, cote, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < cote; y++) for (int x = 0; x < cote; x++) im.setRGB(x, y, (x + y) % 8 < 4 ? couleur : 0xFFFFFFFF);
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", o);
		return o.toByteArray();
	}
}
