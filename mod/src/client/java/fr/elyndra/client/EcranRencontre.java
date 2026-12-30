package fr.elyndra.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** La liste est ouverte : la souris est libre. Le dessin est celui de {@link Rencontre} ; le jeu continue derrière. Chiffres, flèches, molette, souris, ou encore la même touche. */
final class EcranRencontre extends Screen {
	private double ax = -1, ay = -1;
	EcranRencontre() { super(Component.translatable("elyndra.rencontre.titre")); }

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) {}
	/** Rien à dessiner ici : on regarde seulement si la souris a bougé. Posée là par le jeu, elle ne choisit rien. */
	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		double x = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()), y = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
		if (ax >= 0 && Math.abs(x - ax) + Math.abs(y - ay) > .3) Rencontre.choisir(Rencontre.dessous(x, y));
		ax = x; ay = y;
	}
	@Override public void tick() { if (Rencontre.fini()) onClose(); }

	private void faire(int i) { if (Rencontre.faire(i)) onClose(); }

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean deux) {
		int i = Rencontre.dessous(ev.x(), ev.y());
		if (ev.button() != 0 || i == -2) onClose(); else if (i >= 0) faire(i);
		return true;
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0) Rencontre.bouger(v > 0 ? -1 : 1); return true; }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c >= GLFW.GLFW_KEY_1 && c <= GLFW.GLFW_KEY_6) faire(c - GLFW.GLFW_KEY_1);
		else if (c >= GLFW.GLFW_KEY_KP_1 && c <= GLFW.GLFW_KEY_KP_6) faire(c - GLFW.GLFW_KEY_KP_1);
		else if (c == GLFW.GLFW_KEY_UP) Rencontre.bouger(-1);
		else if (c == GLFW.GLFW_KEY_DOWN) Rencontre.bouger(1);
		else if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER || minecraft.options.keySwapOffhand.matches(k)) faire(Rencontre.choix());
		else return super.keyPressed(k);
		return true;
	}
}
