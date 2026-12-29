package fr.elyndra.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** CROQUIS (29/12), jamais livré tel quel : montures, profil et amis, à gauche de la barre d'objets, chacun avec sa vraie touche. */
public final class Raccourcis {
	private static final String[] TOUCHES = { "G", "C", "H" }, MOTS = { "Montures et familiers", "Mon profil", "Amis" };
	private static final int OR = 0xFFE0B85C, BORD = 0xFF4D86B4;
	public static boolean montre;
	public static int survol = -1, appui = -1, attend;
	private Raccourcis() {}

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		if (!montre) return;
		Suivi.regler();
		int e = Polices.echelle(), le = g.guiWidth() * e, he = g.guiHeight() * e, c = Suivi.p(68), pas = c + Suivi.p(14), y = he - c - Suivi.p(10), x0 = le / 2 - 91 * e - Suivi.p(20) - 3 * pas + Suivi.p(14), b = Suivi.trait(2);
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		for (int i = 0; i < 3; i++) {
			boolean dessus = i == survol, bas = i == appui;
			int x = x0 + i * pas, yy = y + (bas ? Suivi.p(3) : 0);
			Suivi.rect(g, x - b, yy - b, c + 2 * b, c + 2 * b, 0xC004080D);
			g.fillGradient(x, yy, x + c, yy + c, dessus || bas ? 0xF0335C82 : 0xE61B3850, dessus || bas ? 0xF0142C44 : 0xE60A1622);
			Suivi.encadre(g, x, yy, c, c, b, dessus || bas ? OR : BORD);
			Suivi.rect(g, x + b, yy + b, c - 2 * b, Suivi.trait(1), 0x40FFFFFF);
			int s = Math.max(16, Math.round(Suivi.p(48) / 16F) * 16);
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/raccourcis/boutons.png"), x + (c - s) / 2 + Suivi.p(3), yy + (c - s) / 2 + Suivi.p(3), 0F, i * 16F, s, s, 16, 16, 16, 48, 0xFFFFFFFF);
			int k = Suivi.p(24), kx = x - Suivi.p(7), ky = yy - Suivi.p(9);
			Suivi.rect(g, kx - b, ky - b, k + 2 * b, k + 2 * b, 0xFF04080D);
			g.fillGradient(kx, ky, kx + k, ky + k, 0xFFF7FAFC, 0xFFCFDAE4);
			lettre(g, TOUCHES[i], kx + (int) Math.round((k - Suivi.large(TOUCHES[i], Suivi.LETTRE)) / 2), Suivi.base(ky + k / 2.0, 0, 19));
			if (i == 2 && attend > 0) {
				int r = Suivi.p(22), rx = x + c - r + Suivi.p(8), ry = yy - Suivi.p(8);
				Suivi.rect(g, rx - b, ry - b, r + 2 * b, r + 2 * b, 0xFF04080D); Suivi.rect(g, rx, ry, r, r, 0xFFE9C77C);
				String n = String.valueOf(attend);
				lettre(g, n, rx + (int) Math.round((r - Suivi.large(n, Suivi.LETTRE)) / 2), Suivi.base(ry + r / 2.0, 0, 19));
			}
			if (dessus) {
				int w = (int) Math.ceil(Suivi.large(MOTS[i], Suivi.BUT)) + Suivi.p(28), h = Suivi.p(36), bx = x + c / 2 - w / 2, by = y - Suivi.p(24) - h;
				Suivi.rect(g, bx, by, w, h, 0xE6070D15); Suivi.encadre(g, bx, by, w, h, Suivi.trait(1), 0xFF35506A);
				Suivi.ecrire(g, Suivi.suite(MOTS[i], Suivi.BUT), bx + Suivi.p(14), Suivi.base(by + h / 2.0, 0, 23), 0xFFEEF3F8);
			}
		}
		g.pose().popMatrix();
	}
	private static void lettre(GuiGraphicsExtractor g, String s, int x, int base) {
		int e = Polices.echelle();
		g.pose().pushMatrix(); g.pose().translate(x, base - 7 * e); g.pose().scale(e);
		g.text(Minecraft.getInstance().font, Suivi.suite(s, Suivi.LETTRE), 0, 0, 0xFF0A1420, false);
		g.pose().popMatrix();
	}
}
