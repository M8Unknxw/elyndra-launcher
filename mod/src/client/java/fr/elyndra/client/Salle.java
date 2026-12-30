package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.jspecify.annotations.Nullable;

/** L'image de la salle du Trésor ({@link SalleTresor}), gardée tant que l'écran ne change pas de taille, et la lueur ronde derrière une relique. */
final class Salle {
	private Salle() {}
	private static @Nullable Identifier image, halo;
	private static int large, haut, numero;
	private static boolean enCours;
	/** Quand elle est apparue, pour l'éclairer en douceur. */
	static long depuis;

	/** Nul tant qu'elle n'est pas prête ; si l'écran vient de changer de taille, celle d'avant en attendant. Fil d'affichage. */
	static @Nullable Identifier image(int l, int h) {
		if ((large != l || haut != h) && !enCours) {
			enCours = true;
			Thread t = new Thread(() -> {
				int[] px = null;
				try { px = SalleTresor.peindre(l, h, Salle::lire); } catch (RuntimeException e) { ElyndraClient.LOG.warn("Salle du Trésor : pas d'image", e); }
				int[] p = px;
				Minecraft.getInstance().execute(() -> poser(p, l, h));
			}, "Elyndra-salle");
			t.setDaemon(true);
			t.setPriority(Thread.MIN_PRIORITY);
			t.start();
		}
		return image;
	}
	private static void poser(int @Nullable [] p, int l, int h) {
		enCours = false;
		large = l; haut = h;
		var m = Minecraft.getInstance().getTextureManager();
		if (image != null) m.release(image);
		image = null;
		if (p == null) return;
		NativeImage im = new NativeImage(l, h, false);
		for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) im.setPixel(x, y, p[y * l + x]);
		Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "salle/" + numero++);
		m.register(id, new DynamicTexture(() -> "Elyndra : salle du Trésor", im));
		if (depuis == 0) depuis = Echange.maintenant();
		image = id;
	}
	/** L'image d'un bloc, celle du jeu lui-même : la salle garde son allure quel que soit le pack de textures. */
	private static SalleTresor.@Nullable Image lire(String nom) {
		for (String fin : new String[] { "", "_side", "_0" }) { SalleTresor.Image i = lireUne(nom + fin); if (i != null) return i; }      // le jeu renomme parfois ses images
		ElyndraClient.LOG.warn("Salle du Trésor : l'image {} manque", nom);
		return null;
	}
	private static SalleTresor.@Nullable Image lireUne(String nom) {
		Identifier f = Identifier.withDefaultNamespace("textures/" + nom + ".png");
		try {
			var r = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES, f);
			if (r == null) return null;
			try (InputStream in = r.get(); NativeImage n = NativeImage.read(in)) { return n.getWidth() > 512 || n.getHeight() > 4096 ? null : new SalleTresor.Image(n.getPixels(), n.getWidth(), n.getHeight()); }
		} catch (IOException | RuntimeException e) { ElyndraClient.LOG.debug("Salle du Trésor : {} manque", nom, e); return null; }
	}

	static Identifier halo() {
		if (halo == null) {
			NativeImage im = new NativeImage(128, 128, false);
			for (int y = 0; y < 128; y++) for (int x = 0; x < 128; x++) im.setPixel(x, y, (int) (Math.pow(Math.clamp(1 - Math.hypot(x - 63.5, y - 63.5) / 64, 0, 1), 2.2) * 255) << 24 | 0xFFFFFF);
			halo = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "salle/halo");
			Minecraft.getInstance().getTextureManager().register(halo, new CarteFormes.Douce("lueur", im));
		}
		return halo;
	}
}
