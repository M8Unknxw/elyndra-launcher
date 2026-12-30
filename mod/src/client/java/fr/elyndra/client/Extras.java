package fr.elyndra.client;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Les petits modules en plus, absents tant que le joueur ne les demande pas : images par seconde, coordonnées, heure, usure des armures. */
final class Extras {
	private Extras() {}

	private static final EquipmentSlot[] PIECES = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };

	private static String texte(String cle) {
		Minecraft mc = Minecraft.getInstance();
		switch (cle) {
			case "fps" -> {
				PlayerInfo i = mc.getConnection() == null || mc.player == null ? null : mc.getConnection().getPlayerInfo(mc.player.getUUID());
				int ms = i == null ? 0 : i.getLatency();
				return ms > 0 ? Interface.mot("fps_ping", mc.getFps(), ms) : Interface.mot("fps", mc.getFps());
			}
			case "lieu" -> { return mc.player == null ? "" : "X " + CarteDessin.nombre(mc.player.getBlockX()) + "   Y " + CarteDessin.nombre(mc.player.getBlockY()) + "   Z " + CarteDessin.nombre(mc.player.getBlockZ()); }
			case "heure" -> { return LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")); }
			default -> { return ""; }
		}
	}

	/** En pixels : le bas de l'écran, à droite. */
	private static int large(String cle) { return cle.equals("armure") ? Suivi.p(254) : (int) Math.ceil(Suivi.large(texte(cle), Suivi.GRAS)) + Suivi.p(28); }
	static Interface.Rect zone(String cle, double l, double h) {
		Suivi.regler();
		double e = Polices.echelle();
		int w = large(cle), k = Suivi.p(cle.equals("armure") ? 80 : 40), droite = Suivi.p(switch (cle) { case "lieu" -> 252; case "heure" -> 530; default -> 10; }), bas = Suivi.p(cle.equals("armure") ? 70 : 10);
		return new Interface.Rect(l - (droite + w) / e, h - (bas + k) / e, w / e, k / e);
	}

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker d) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || Cinematique.bandes() >= .3) return;
		for (String cle : new String[] { "fps", "lieu", "heure", "armure" }) if (Interface.visible(cle)) Interface.poser(g, cle, () -> { if (cle.equals("armure")) armure(g, mc); else ligne(g, cle); });
	}

	private static void ligne(GuiGraphicsExtractor g, String cle) {
		Interface.Rect r = Interface.naturel(cle);
		int e = Polices.echelle(), x = (int) Math.round(r.x() * e), y = (int) Math.round(r.y() * e), w = large(cle), h = Suivi.p(40);
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		Suivi.rect(g, x, y, w, h, 0xD0070D15);
		Suivi.rect(g, x, y + h - Suivi.trait(2), w, Suivi.trait(2), 0xFFB98A44);
		Suivi.ecrire(g, Suivi.suite(texte(cle), Suivi.GRAS), x + Suivi.p(14), Suivi.base(y + h / 2.0 - Suivi.p(1), 0, 23), 0xFFEEF3F8);
		g.pose().popMatrix();
	}

	/** Chaque pièce portée et ce qui lui reste, en rouge sous un quart. */
	private static void armure(GuiGraphicsExtractor g, Minecraft mc) {
		ItemStack[] p = new ItemStack[4];
		boolean nu = true;
		for (int i = 0; i < 4; i++) { p[i] = mc.player.getItemBySlot(PIECES[i]); nu &= p[i].isEmpty(); }
		if (nu && !Interface.edite()) return;
		if (nu) p = new ItemStack[] { new ItemStack(Items.IRON_HELMET), new ItemStack(Items.IRON_CHESTPLATE), new ItemStack(Items.IRON_LEGGINGS), new ItemStack(Items.IRON_BOOTS) };
		Interface.Rect r = Interface.naturel("armure");
		double e = Polices.echelle(), pas = r.l() / 4, k = r.h() * .62 / 16;
		for (int i = 0; i < 4; i++) {
			if (p[i].isEmpty()) continue;
			double cx = r.x() + pas * (i + .5);
			g.pose().pushMatrix();
			g.pose().translate((float) (cx - 8 * k), (float) r.y());
			g.pose().scale((float) k);
			g.item(p[i], 0, 0);
			g.pose().popMatrix();
			if (!p[i].isDamageableItem()) continue;
			int v = (int) Math.ceil(100.0 * (p[i].getMaxDamage() - p[i].getDamageValue()) / p[i].getMaxDamage());
			String s = Interface.mot("pourcent", v);
			g.pose().pushMatrix();
			g.pose().scale((float) (1 / e));
			Suivi.ecrire(g, Suivi.suite(s, Suivi.LETTRE), (int) Math.round(cx * e - Suivi.large(s, Suivi.LETTRE) / 2), (int) Math.round((r.y() + r.h()) * e) - Suivi.p(5), v < 25 ? 0xFFFF8D72 : 0xFFA5E88A);
			g.pose().popMatrix();
		}
	}
}
