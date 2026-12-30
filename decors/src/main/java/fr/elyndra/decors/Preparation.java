package fr.elyndra.decors;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Avant le démarrage, copie dans le dossier du jeu les réglages et les shaders préparés par l'action (DECORS_JEU). */
public class Preparation implements PreLaunchEntrypoint {
	@Override
	public void onPreLaunch() {
		String source = System.getenv("DECORS_JEU");
		if (source == null) return;
		Path de = Path.of(source), vers = FabricLoader.getInstance().getGameDir();
		try (Stream<Path> s = Files.walk(de)) {
			for (Path p : s.toList()) {
				Path c = vers.resolve(de.relativize(p).toString());
				if (Files.isDirectory(p)) Files.createDirectories(c);
				else Files.copy(p, c, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}
}
