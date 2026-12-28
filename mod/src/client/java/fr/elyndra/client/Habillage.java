package fr.elyndra.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;

/**
 * L'inventaire, l'établi et les coffres du jeu aux couleurs d'Elyndra : seul le fond change (dessiné ici, sans image). Les cases restent exactement à leur place.
 * Les cadres et les cases des panneaux de crafts viennent d'ici aussi.
 */
public final class Habillage {
	static final int OR = 0xFFF0D79A, OR_VIF = 0xFFFFF6D8, ANCIEN = 0xFFB08A45, BRUN = 0xFF5E3C12, NUIT = 0xFF050B12, CASE = 0xFF0A1622, TRAIT = 0xFF2A4C6E,
		CLAIR = 0xFFC6D8EA, PAROLE = 0xFFF1F5FA, DOUX = 0xFFA9BFD6, FLECHE = 0xFFA9BFD6;
	private static final Identifier COIN = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "patchnote/coin");

	private Habillage() {}

	/** Le cadre d'Elyndra : un liseré brun, or, nuit, puis le fond bleu nuit. */
	static void cadre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x40000000);
		g.fill(x, y, x + w, y + h, BRUN);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, ANCIEN);
		g.fill(x + 2, y + 2, x + w - 2, y + h - 2, NUIT);
		g.fillGradient(x + 3, y + 3, x + w - 3, y + h - 3, 0xFF0D1F33, 0xFF060C14);
		for (int i = 0; i < 4; i++) g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, i % 2 == 0 ? x - 2 : x + w - 7, i < 2 ? y - 2 : y + h - 7, 9, 9);
	}

	/** Une case de c points de côté. */
	static void casier(GuiGraphicsExtractor g, int x, int y, int c, int bord, int fond) {
		g.fill(x, y, x + c, y + c, bord);
		g.fill(x + 1, y + 1, x + c - 1, y + c - 1, fond);
	}

	/** La flèche en pixels du croquis, 13 x 10. */
	static void fleche(GuiGraphicsExtractor g, int x, int y, int couleur) {
		g.fill(x, y + 4, x + 8, y + 6, couleur);
		for (int i = 0; i < 5; i++) g.fill(x + 8 + i, y + (i == 0 ? 1 : i), x + 9 + i, y + (i == 0 ? 9 : 10 - i), couleur);
	}

	/** Le fond de l'inventaire ou de l'établi, à la place de l'image de Minecraft. */
	public static void fond(GuiGraphicsExtractor g, AbstractContainerScreen<?> ecran, int x, int y, int w, int h) {
		Polices.regler();
		boolean etabli = ecran instanceof CraftingScreen;
		cadre(g, x, y, w, h);
		if (!etabli) { g.fill(x + 25, y + 7, x + 76, y + 79, TRAIT); g.fill(x + 26, y + 8, x + 75, y + 78, NUIT); }
		for (Slot s : ecran.getMenu().slots) {
			if (!s.isActive()) continue;
			if (etabli && s.index == 0) casier(g, x + s.x - 5, y + s.y - 5, 26, ANCIEN, CASE);
			else casier(g, x + s.x - 1, y + s.y - 1, 18, TRAIT, CASE);
		}
		if (etabli) fleche(g, x + 94, y + 38, FLECHE);
		else fleche(g, x + 137, y + 32, FLECHE);
	}

	/** Le fond d'un coffre, d'un tonneau ou d'une boîte de Shulker. */
	public static void coffre(GuiGraphicsExtractor g, AbstractContainerScreen<?> ecran) {
		Polices.regler();
		fr.elyndra.client.mixin.SacAccessor a = (fr.elyndra.client.mixin.SacAccessor) ecran;
		cadre(g, a.elyndra$x(), a.elyndra$y(), a.elyndra$l(), a.elyndra$h());
		for (Slot s : ecran.getMenu().slots) if (s.isActive()) casier(g, a.elyndra$x() + s.x - 1, a.elyndra$y() + s.y - 1, 18, TRAIT, CASE);
	}

	/** Les titres écrits sur ces fonds (« Fabrication », « Inventaire ») : dorés, dans la police d'Elyndra. */
	public static Component titre(Component c) { return c.copy().withStyle(s -> s.withFont(Polices.RUBRIQUE)); }
	public static int couleurTitre() { return OR; }
}
