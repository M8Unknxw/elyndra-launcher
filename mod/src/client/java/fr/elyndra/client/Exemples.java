package fr.elyndra.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;

/** Pendant que le joueur range son interface, ce qu'un module du jeu montrerait s'il avait quelque chose à dire. */
final class Exemples {
	private Exemples() {}

	/** Vrai : l'exemple remplace le module. */
	static boolean dessiner(GuiGraphicsExtractor g, String cle) {
		Minecraft mc = Minecraft.getInstance();
		Interface.Rect r = Interface.naturel(cle);
		switch (cle) {
			case "boss" -> {
				if (!((fr.elyndra.client.mixin.BossAccessor) mc.gui.hud.getBossOverlay()).elyndra$barres().isEmpty()) return false;
				int x = g.guiWidth() / 2 - 91;
				g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("boss_bar/red_background"), x, 12, 182, 5);
				g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("boss_bar/red_progress"), 182, 5, 0, 0, x, 12, 117, 5);
				g.centeredText(mc.font, Component.literal(Interface.mot("exemple.boss")), g.guiWidth() / 2, 3, 0xFFFFFFFF);
				return true;
			}
			case "effets" -> {
				if (mc.player != null) for (var e : mc.player.getActiveEffects()) if (e.showIcon()) return false;
				int i = 0;
				for (var e : java.util.List.of(MobEffects.SPEED, MobEffects.REGENERATION)) {
					int x = (int) r.x() + 1 + 25 * i++, y = (int) r.y() + 1;
					g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/effect_background"), x, y, 24, 24);
					g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(e), x + 3, y + 3, 18, 18);
				}
				return true;
			}
			case "tchat" -> {
				if (Chat.actif()) {
					java.util.List<Component> l = new java.util.ArrayList<>();
					for (int i = 1; i <= 5; i++) l.add(Component.literal(Interface.mot("exemple.tchat" + i)).withStyle(i == 1 || i == 4 ? net.minecraft.ChatFormatting.GRAY : net.minecraft.ChatFormatting.WHITE));
					ChatLignes.exemple(g, l);
					return true;
				}
				Font f = mc.font;
				int n = Math.max(1, Math.min(5, (int) (r.h() / 9))), bas = (int) (r.y() + r.h()), l = (int) r.l();
				for (int i = 0; i < n; i++) {
					int y = bas - 9 * (n - i);
					g.fill(0, y, l, y + 9, 0x80000000);
					String s = Interface.mot("exemple.tchat" + (i + 1));
					while (s.length() > 4 && f.width(s) > l - 8) s = s.substring(0, s.length() - 1);
					g.text(f, s, 4, y + 1, i % 3 == 0 ? 0xFF8FC7FF : 0xFFFFFFFF, true);
				}
				return true;
			}
			default -> { return false; }
		}
	}
}
