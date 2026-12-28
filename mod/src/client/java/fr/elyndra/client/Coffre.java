package fr.elyndra.client;

import fr.elyndra.client.mixin.SacAccessor;
import java.util.Locale;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/**
 * Le bouton « Trier » des coffres et du sac (demande de Brandon, 28/12), avec les coffres aux couleurs de l'Artisanat.
 * Le mod ne range rien : il demande, et c'est le serveur qui trie. Le bouton d'un coffre n'apparaît que si le serveur a dit que celui-ci se trie,
 * donc jamais dans une boutique, une banque ou un autre menu.
 */
public final class Coffre {
	private static @Nullable KeyMapping touche;
	private static @Nullable AbstractContainerScreen<?> ecran;
	private static int signale = -1;                                    // le coffre ouvert que le serveur sait trier
	private static boolean appui;

	private Coffre() {}

	static void touche(KeyMapping k) { touche = k; }

	static void preparer() {
		ScreenEvents.AFTER_INIT.register((mc, e, l, h) -> {
			if (!(e instanceof ContainerScreen) && !(e instanceof ShulkerBoxScreen) && !(e instanceof InventoryScreen)) return;
			AbstractContainerScreen<?> s = (AbstractContainerScreen<?>) e;
			ecran = s;
			appui = false;
			ScreenEvents.afterBackground(e).register((x, g, mx, my, dt) -> dessiner(g, s, mx, my));
			ScreenMouseEvents.allowMouseClick(e).register((x, c) -> !clic(s, c.x(), c.y(), c.button()));
			ScreenMouseEvents.allowMouseRelease(e).register((x, c) -> { boolean a = appui; appui = false; return !a; });
			ScreenKeyboardEvents.allowKeyPress(e).register((x, k) -> {
				if (touche == null || !touche.matches(k) || Crafts.ecrit()) return true;
				if (coffre(s)) trier(0); else if (sac(s)) trier(1); else return true;
				return false;
			});
			ScreenEvents.remove(e).register(x -> { if (ecran == s) { ecran = null; signale = -1; } });
		});
	}

	/** Le serveur annonce que le coffre qui vient de s'ouvrir se trie. */
	static void signaler(boolean oui) {
		Minecraft mc = Minecraft.getInstance();
		signale = oui && mc.player != null ? mc.player.containerMenu.containerId : -1;
	}

	private static boolean coffre(AbstractContainerScreen<?> s) { return !(s instanceof InventoryScreen) && signale >= 0 && s.getMenu().containerId == signale && Serveur.saitTrier(); }
	private static boolean sac(AbstractContainerScreen<?> s) { return Serveur.saitTrier() && (s instanceof InventoryScreen || coffre(s)); }

	/** Un vrai coffre du jeu ? Les menus d'un plugin ont un titre écrit à la main, et gardent leur dessin. */
	public static boolean habille(Object o) {
		if (!(o instanceof ContainerScreen) && !(o instanceof ShulkerBoxScreen)) return false;
		AbstractContainerScreen<?> s = (AbstractContainerScreen<?>) o;
		if (signale >= 0 && s.getMenu().containerId == signale) return true;
		return s.getTitle().getContents() instanceof TranslatableContents t && t.getKey().matches("container\\.(\\w*chest\\w*|barrel|shulkerBox\\w*)");
	}

	private static void trier(int quoi) {
		if (Serveur.trier(quoi)) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
	}

	private static String mot() { return Component.translatable("elyndra.coffre.trier").getString(); }
	private static int large() { return Minecraft.getInstance().font.width(Component.literal(mot()).withStyle(x -> x.withFont(Polices.PETITGRAS))) + 19; }

	/** Où est le bouton : x, y, largeur, hauteur (nul : pas de bouton). */
	private static int @Nullable [] place(AbstractContainerScreen<?> s, int quoi) {
		if (quoi == 0 ? !coffre(s) : !sac(s)) return null;
		SacAccessor a = (SacAccessor) s;
		int w = large(), x = a.elyndra$x() + a.elyndra$l() - 7 - w;
		if (quoi == 0) return new int[] { x, a.elyndra$y() + 4, w, 12 };
		return new int[] { x, a.elyndra$y() + a.elyndra$h() - (s instanceof InventoryScreen ? 97 : 96), w, 12 };
	}
	/** Milieu d'un bouton, pour les essais. */
	public static int @Nullable [] bouton(int quoi) {
		int[] p = ecran == null ? null : place(ecran, quoi);
		return p == null ? null : new int[] { p[0] + p[2] / 2, p[1] + p[3] / 2 };
	}

	private static boolean dans(int @Nullable [] p, double x, double y) { return p != null && x >= p[0] && x < p[0] + p[2] && y >= p[1] && y < p[1] + p[3]; }

	private static boolean clic(AbstractContainerScreen<?> s, double x, double y, int b) {
		for (int quoi = 0; quoi < 2; quoi++) if (dans(place(s, quoi), x, y)) {
			appui = true;
			if (b == 0) trier(quoi);
			return true;
		}
		return false;
	}

	private static void dessiner(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, int mx, int my) {
		Polices.regler();
		Font police = Minecraft.getInstance().font;
		for (int quoi = 0; quoi < 2; quoi++) {
			int[] p = place(s, quoi);
			if (p == null) continue;
			int x = p[0], y = p[1];
			boolean d = dans(p, mx, my);
			g.fillGradient(x, y, x + p[2], y + p[3], 0xFF3F8FE0, 0xFF1A57A3);
			g.fill(x, y, x + p[2], y + 1, 0x50FFFFFF);
			if (d) g.fill(x, y, x + p[2], y + p[3], 0x24FFFFFF);
			for (int i = 0; i < 3; i++) g.fill(x + 4, y + 3 + i * 2, x + 11 - i * 2, y + 4 + i * 2, 0xFFFFFFFF);
			g.text(police, Component.literal(mot()).withStyle(z -> z.withFont(Polices.PETITGRAS)), x + 14, y + 2, 0xFFFFFFFF, false);
			if (d && touche != null && !touche.isUnbound()) g.setTooltipForNextFrame(police, Component.translatable("elyndra.coffre.aide", touche.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT)), mx, my);
		}
	}
}
