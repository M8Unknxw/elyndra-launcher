package fr.elyndra.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * L'écran de chargement d'Elyndra, à la place de « Mojang Studios » sur fond rouge :
 * le décor de nuit du launcher, le logo et une barre dorée. Il sert au démarrage du jeu
 * et quand le pack du serveur s'applique en rejoignant Elyndra (voir mixin/LoadingOverlayMixin).
 *
 * Les images sont lues directement dans le mod (comme Minecraft le fait pour son logo),
 * parce que les packs de ressources sont justement en train de se recharger.
 */
public final class EcranChargement {
	/** Couleur de fond (nuit), visible juste avant l'image et pendant les fondus. */
	public static final int COULEUR_FOND = ARGB.color(255, 10, 13, 24);
	/** Durée de chaque moitié du fondu de fin, en millisecondes. */
	public static final float FONDU_MS = 250.0F;

	private static final Identifier FOND = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/chargement/fond.png");
	static final Identifier LOGO = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/chargement/logo.png");
	private static final int FOND_L = 1280, FOND_H = 791, LOGO_L = 900, LOGO_H = 603;

	private EcranChargement() {}

	public static void enregistrer(TextureManager textures) {
		textures.registerAndLoad(FOND, new ImageDuMod(FOND, "/assets/elyndra/textures/chargement/fond.png"));
		textures.registerAndLoad(LOGO, new ImageDuMod(LOGO, "/assets/elyndra/textures/chargement/logo.png"));
		EcranRejoindre.enregistrer(textures);
	}

	/** Hauteur du logo en points d'interface (comme Minecraft : selon la plus petite dimension). */
	private static int hauteurLogo(GuiGraphicsExtractor g) {
		return (int) (Math.min(g.guiWidth() * 0.75, g.guiHeight()) * 0.5);
	}

	/** Le décor (qui couvre tout l'écran) puis le logo, avec la transparence du fondu de Minecraft. */
	public static void dessiner(GuiGraphicsExtractor g, float opacite) {
		int l = g.guiWidth(), h = g.guiHeight();
		int couleur = ARGB.white(Mth.clamp(opacite, 0.0F, 1.0F));
		float e = Math.max(l / (float) FOND_L, h / (float) FOND_H);
		int fl = Mth.ceil(FOND_L * e), fh = Mth.ceil(FOND_H * e);
		g.blit(RenderPipelines.GUI_TEXTURED, FOND, (l - fl) / 2, (h - fh) / 2, 0.0F, 0.0F, fl, fh, FOND_L, FOND_H, FOND_L, FOND_H, couleur);
		int lh = hauteurLogo(g);
		int ll = lh * LOGO_L / LOGO_H;
		g.blit(RenderPipelines.GUI_TEXTURED, LOGO, (l - ll) / 2, (int) (h * 0.42) - lh / 2, 0.0F, 0.0F, ll, lh, LOGO_L, LOGO_H, LOGO_L, LOGO_H, couleur);
	}

	/** La barre de progression dorée, de la largeur du logo, à la hauteur de celle de Minecraft. */
	public static void barre(GuiGraphicsExtractor g, float progres, float fondu) {
		int l = g.guiWidth(), h = g.guiHeight();
		int largeur = hauteurLogo(g) * LOGO_L / LOGO_H;
		int x0 = (l - largeur) / 2, x1 = x0 + largeur;
		int y0 = (int) (h * 0.8325) - 2, y1 = y0 + 5;
		int a = Math.round(Mth.clamp(fondu, 0.0F, 1.0F) * 255.0F);
		g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, ARGB.color(a * 30 / 255, 255, 255, 255));
		g.fill(x0, y0, x1, y1, ARGB.color(a * 170 / 255, 0, 0, 0));
		int fin = x0 + Mth.ceil(largeur * Mth.clamp(progres, 0.0F, 1.0F));
		if (fin > x0) g.fillGradient(x0, y0, fin, y1, ARGB.color(a, 0xF9, 0xD4, 0x5E), ARGB.color(a, 0xE3, 0xA8, 0x15));
	}

	/** Le décor complet, sans fondu, pour les écrans de connexion : la suite visuelle de l'écran de chargement. */
	public static void decor(GuiGraphicsExtractor g) {
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), COULEUR_FOND);
		dessiner(g, 1.0F);
	}

	/** Où en est la connexion, entre le logo et la barre. */
	public static void texte(GuiGraphicsExtractor g, Component texte) {
		Polices.regler();
		Component c = texte.copy().withStyle(s -> s.withFont(Polices.SECTION));
		Font police = Minecraft.getInstance().font;
		int x = g.guiWidth() / 2, y = (int) (g.guiHeight() * 0.8325) - 20;
		g.centeredText(police, c, x, y, ARGB.color(255, 0xF2, 0xF3, 0xF5));
	}

	/** Haut du bouton placé sous la barre. */
	public static int sousBarre(int hauteur) {
		return Math.min((int) (hauteur * 0.8325) + 13, hauteur - 20);
	}

	/** Barre d'attente quand l'avancée est inconnue : un reflet doré qui va et vient. */
	public static void barreAttente(GuiGraphicsExtractor g) {
		barre(g, 0.0F, 1.0F);
		int largeur = hauteurLogo(g) * LOGO_L / LOGO_H, x0 = (g.guiWidth() - largeur) / 2;
		int y0 = (int) (g.guiHeight() * 0.8325) - 2, y1 = y0 + 5;
		double t = (System.nanoTime() / 1.0e9) % 2.4 / 2.4;
		double va = 0.5 - 0.5 * Math.cos(t * Math.PI * 2.0);
		int morceau = largeur * 3 / 10, d = x0 + (int) Math.round((largeur - morceau) * va);
		g.fillGradient(d, y0, d + morceau, y1, ARGB.color(255, 0xF9, 0xD4, 0x5E), ARGB.color(255, 0xE3, 0xA8, 0x15));
	}

	/** Une image du mod, lue dans son .jar et non dans les packs de ressources. */
	static final class ImageDuMod extends ReloadableTexture {
		private final String chemin;

		ImageDuMod(Identifier id, String chemin) {
			super(id);
			this.chemin = chemin;
		}

		@Override
		public TextureContents loadContents(ResourceManager ressources) throws IOException {
			try (InputStream in = EcranChargement.class.getResourceAsStream(chemin)) {
				if (in == null) throw new IOException("Image absente du mod : " + chemin);
				return new TextureContents(NativeImage.read(in), new TextureMetadataSection(true, true, MipmapStrategy.MEAN, 0.0F));
			}
		}
	}
}
