package fr.elyndra.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;

/** Bouton « verre sombre » du launcher : discret au repos, liseré et texte dorés au survol ou au clavier. */
public final class BoutonElyndra extends Button {
	private final Component libelle;

	public BoutonElyndra(int x, int y, int largeur, int hauteur, Component texte, OnPress action) {
		super(x, y, largeur, hauteur, texte, action, DEFAULT_NARRATION);
		Polices.regler();
		this.libelle = texte.copy().withStyle(s -> s.withFont(Polices.TEXTE));
	}

	@Override
	protected void extractContents(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt) {
		boolean vif = this.isHoveredOrFocused();
		int x0 = getX(), y0 = getY(), x1 = x0 + getWidth(), y1 = y0 + getHeight();
		int bord = vif ? ARGB.color(230, 0xF0, 0xD7, 0x9A) : ARGB.color(70, 255, 255, 255);
		g.fill(x0, y0, x1, y1, ARGB.color(vif ? 215 : 185, 24, 27, 38));
		g.fill(x0, y0, x1, y0 + 1, bord);
		g.fill(x0, y1 - 1, x1, y1, bord);
		g.fill(x0, y0 + 1, x0 + 1, y1 - 1, bord);
		g.fill(x1 - 1, y0 + 1, x1, y1 - 1, bord);
		Font police = Minecraft.getInstance().font;
		g.centeredText(police, libelle, x0 + getWidth() / 2, y0 + (getHeight() - 8) / 2, vif ? ARGB.color(255, 0xF9, 0xD4, 0x5E) : ARGB.color(255, 0xE4, 0xE6, 0xEC));
	}
}
