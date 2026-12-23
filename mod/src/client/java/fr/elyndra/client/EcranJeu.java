package fr.elyndra.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWVidMode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Ouvre Minecraft sur l'écran choisi dans le launcher Elyndra (Paramètres > Jeu > Fenêtre du jeu).
 * Minecraft prend toujours l'écran principal. Le launcher écrit son choix dans config/elyndra-fenetre.txt avant chaque lancement :
 * le milieu de l'écran voulu (centre-x, centre-y, en vrais pixels) et s'il faut agrandir la fenêtre (agrandie).
 * Sans fichier, ou si l'écran n'est plus branché : l'écran principal, comme d'habitude.
 */
public final class EcranJeu {
	private static final Logger JOURNAL = LoggerFactory.getLogger("Elyndra");
	/** Écart accepté entre le milieu donné par le launcher et celui vu par le jeu (Windows arrondit quand l'affichage est agrandi). */
	private static final int TOLERANCE = 200;
	private static Properties choix;
	private static boolean ailleurs;

	private EcranJeu() {}

	private static Properties choix() {
		if (choix != null) return choix;
		Properties p = new Properties();
		Path f = FabricLoader.getInstance().getConfigDir().resolve("elyndra-fenetre.txt");
		try {
			if (Files.isRegularFile(f)) try (var r = Files.newBufferedReader(f)) { p.load(r); }
		} catch (IOException | RuntimeException e) {
			JOURNAL.warn("[Elyndra] Réglage de l'écran illisible : {}", e.toString());
			p.clear();
		}
		return choix = p;
	}

	private static Integer nombre(String cle) {
		try {
			return Integer.valueOf(choix().getProperty(cle, "").trim());
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** L'écran où créer la fenêtre : celui du launcher s'il est branché, sinon l'écran principal. */
	public static long moniteur(long principal) {
		try {
			Integer cx = nombre("centre-x"), cy = nombre("centre-y");
			if (cx == null || cy == null) return principal;
			PointerBuffer tous = GLFW.glfwGetMonitors();
			if (tous == null) return principal;
			long mieux = principal;
			double distance = Double.MAX_VALUE;
			int[] x = new int[1], y = new int[1];
			for (int i = 0; i < tous.limit(); i++) {
				long m = tous.get(i);
				GLFWVidMode v = GLFW.glfwGetVideoMode(m);
				if (v == null) continue;
				GLFW.glfwGetMonitorPos(m, x, y);
				double d = Math.hypot(x[0] + v.width() / 2.0 - cx, y[0] + v.height() / 2.0 - cy);
				if (d < distance) {
					distance = d;
					mieux = m;
				}
			}
			if (distance > TOLERANCE) {
				JOURNAL.info("[Elyndra] L'écran choisi n'est pas branché : écran principal.");
				return principal;
			}
			ailleurs = mieux != principal;
			if (ailleurs) JOURNAL.info("[Elyndra] Fenêtre du jeu sur l'écran choisi : {}", GLFW.glfwGetMonitorName(mieux));
			return mieux;
		} catch (RuntimeException e) {
			JOURNAL.warn("[Elyndra] Choix de l'écran : {}", e.toString());
			return principal;
		}
	}

	/**
	 * Minecraft crée sa fenêtre cachée, puis la montre. Windows garde sa position ; sous Linux, il faut la redonner,
	 * sinon le bureau la remet au milieu de l'écran principal.
	 */
	public static void placer(long fenetre, int x, int y, boolean pleinEcran) {
		if (ailleurs && !pleinEcran) GLFW.glfwSetWindowPos(fenetre, x, y);
	}

	/** Fenêtre à la taille de l'écran : agrandie, une fois Minecraft prêt à changer de taille (la barre des tâches reste visible). */
	public static void agrandir(long fenetre, boolean pleinEcran) {
		if (!pleinEcran && Boolean.parseBoolean(choix().getProperty("agrandie", "false").trim())) GLFW.glfwMaximizeWindow(fenetre);
	}
}
