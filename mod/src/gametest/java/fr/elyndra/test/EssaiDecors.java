package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Ce qui vit derrière la forge, l'enchanteur, la banque, le courrier, les voyages, la ville et les Voies, le bon moment de chacun, et « Particules : minimales » qui arrête tout. */
final class EssaiDecors {
	private EssaiDecors() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static String suffixe = "";

	private static void ouvrir(String menu, JsonObject d) { dire(ctx, monde, message(1, menu, d)); ctx.waitTicks(16); demande(); vrai(ouvert(ctx).equals(menu), menu + " ne s'ouvre pas"); }
	private static void photo(String n) { ctx.takeScreenshot("decor-" + n + suffixe); }
	/** Trois images du moment : juste après, au milieu, vers la fin. */
	private static void moment(String n) { photo(n + "-a"); ctx.waitTicks(5); photo(n + "-b"); ctx.waitTicks(7); photo(n + "-c"); demande(); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		tour();
		suffixe = "-calme";
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.MINIMAL));
		tour();
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.ALL));
	}
	private static void tour() {
		ouvrir("forge", donnees("forge-choisir")); clic(ctx, "piece.1"); photo("forge"); dire(ctx, monde, message(2, "forge", donnees("forge-reussi"))); moment("forge");
		ouvrir("enchanteur", donnees("enchanteur")); clic(ctx, "ench.minecraft:sharpness"); photo("severin");
		JsonObject d = donnees("enchanteur"); for (var x : d.getAsJsonArray("pieces").get(0).getAsJsonObject().getAsJsonArray("ench")) { JsonObject o = x.getAsJsonObject(); if (o.get("id").getAsString().equals("minecraft:sharpness")) o.addProperty("n", o.get("n").getAsInt() + 1); }
		dire(ctx, monde, message(2, "enchanteur", d)); moment("severin");
		SimpleContainer coffre = new SimpleContainer(54);
		for (int i = 0; i < 12; i++) coffre.setItem(i * 2, new ItemStack(Items.IRON_INGOT, 12 + i));
		ordre(monde, "clear @a"); ordre(monde, "give @a minecraft:gold_ingot 32"); ordre(monde, "give @a minecraft:oak_log 64");
		JsonObject b = donnees("banque-1"); b.addProperty("bourse", 12480);
		dire(ctx, monde, message(1, "banque", b));
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.openMenu(new SimpleMenuProvider((i, inv, j) -> ChestMenu.sixRows(i, inv, coffre), Component.literal("\uE130 Banque de Honoré")))));
		ctx.waitTicks(14); demande(); photo("banque"); clic(ctx, "sac.0"); moment("banque");
		ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5); demande(); ordre(monde, "clear @a");
		JsonObject l = donnees("courrier"); for (var x : l.getAsJsonArray("lettres")) { JsonObject o = x.getAsJsonObject(); o.addProperty("date", System.currentTimeMillis() + o.get("date").getAsLong()); }
		for (var x : l.getAsJsonObject("ouverte").getAsJsonArray("pieces")) x.getAsJsonObject().remove("b");
		JsonObject ferme = l.deepCopy(); ferme.remove("ouverte");
		ouvrir("courrier", ferme); photo("courrier"); dire(ctx, monde, message(2, "courrier", l)); moment("courrier");
		ouvrir("voyages", donnees("voyages")); clic(ctx, "ligne.4"); photo("voyages"); clic(ctx, "partir"); moment("voyages");
		JsonObject v = donnees("ville-paix"); v.addProperty("t", System.currentTimeMillis());
		ouvrir("ville", v); photo("ville"); clic(ctx, "page.tresor"); ctx.waitTicks(60); photo("tresor");
		JsonObject r = v.deepCopy(); r.addProperty("tresor", v.get("tresor").getAsLong() + 1000); dire(ctx, monde, message(2, "ville", r)); moment("tresor");
		JsonObject g = donnees("ville-guerre"); g.addProperty("t", System.currentTimeMillis()); ouvrir("ville", g); clic(ctx, "page.guerre"); ctx.waitTicks(10); photo("guerre");
		ouvrir("voie", donnees("voie")); for (String n : new String[] { "necro", "nature", "fire" }) { clic(ctx, "voie." + n); ctx.waitTicks(14); photo("voie-" + n); }
		clic(ctx, "choisir"); ctx.waitTicks(20); clic(ctx, "confirmer"); ctx.getInput().holdMouse(0); ctx.waitTicks(29); photo("voie-1"); ctx.waitTicks(4); photo("voie-2"); ctx.waitTicks(5); photo("voie-3"); ctx.getInput().releaseMouse(0);
		dire(ctx, monde, message(0, "voie", new JsonObject())); demande();
	}
}
