package fr.elyndra.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** L'icône de la fenêtre du jeu et de la barre des tâches : le poulet d'Elyndra (outils/poulet.py), à la place du bloc d'herbe. */
public final class IconeJeu {
	private static final int[] TAILLES = { 16, 24, 32, 48, 64, 128, 256 };

	private IconeJeu() {}

	/** Vrai si l'icône est posée. Sinon (autre système, image illisible), Minecraft met la sienne. */
	public static boolean poser(long fenetre) {
		int systeme = GLFW.glfwGetPlatform();
		if (systeme != GLFW.GLFW_PLATFORM_WIN32 && systeme != GLFW.GLFW_PLATFORM_X11) return false;
		List<ByteBuffer> images = new ArrayList<>();
		try (MemoryStack pile = MemoryStack.stackPush(); GLFWImage.Buffer liste = GLFWImage.malloc(TAILLES.length)) {
			IntBuffer l = pile.mallocInt(1), h = pile.mallocInt(1), c = pile.mallocInt(1);
			for (int i = 0; i < TAILLES.length; i++) {
				ByteBuffer pixels = lire(TAILLES[i], l, h, c);
				images.add(pixels);
				liste.get(i).set(l.get(0), h.get(0), pixels);
			}
			GLFW.glfwSetWindowIcon(fenetre, liste);
			ElyndraClient.LOG.info("[Elyndra] Icône du jeu posée");
			return true;
		} catch (IOException | RuntimeException e) {
			ElyndraClient.LOG.warn("[Elyndra] Icône du jeu : {}", e.toString());
			return false;
		} finally {
			images.forEach(STBImage::stbi_image_free);
		}
	}

	private static ByteBuffer lire(int taille, IntBuffer l, IntBuffer h, IntBuffer c) throws IOException {
		try (InputStream in = IconeJeu.class.getResourceAsStream("/assets/elyndra/textures/icone/" + taille + ".png")) {
			if (in == null) throw new IOException("icône absente : " + taille);
			byte[] o = in.readAllBytes();
			ByteBuffer b = MemoryUtil.memAlloc(o.length).put(o).flip();
			try {
				ByteBuffer p = STBImage.stbi_load_from_memory(b, l, h, c, 4);
				if (p == null) throw new IOException("icône illisible : " + taille);
				return p;
			} finally {
				MemoryUtil.memFree(b);
			}
		}
	}
}
