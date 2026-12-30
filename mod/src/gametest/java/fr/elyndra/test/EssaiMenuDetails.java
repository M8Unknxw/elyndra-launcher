package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;
import static fr.elyndra.test.EssaiMenus.tailles;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.elyndra.client.Bulles;
import fr.elyndra.client.Menus;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import org.lwjgl.glfw.GLFW;

/** Les objets de quête repérés dans la banque et chez un marchand : données d'un vrai Paper (une quête connue de tous), plus un souvenir inventé pour l'essai. */
final class EssaiMenuDetails {
	private EssaiMenuDetails() {}
	private static ClientGameTestContext ctx;

	private static void photo(String n) { ctx.waitTicks(4); ctx.takeScreenshot(n); }
	private static void souris(String zone) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(zone));
		vrai(m != null, "pas de case « " + zone + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
	}
	private static void marque(JsonObject d, int c, int etat, String nom) { JsonObject o = new JsonObject(); o.addProperty("c", c); o.addProperty("qe", etat); o.addProperty("qn", nom); d.getAsJsonArray("quetes").add(o); }
	private static String bulle(String zone) { souris(zone); return ctx.computeOnClient(mc -> Bulles.dit()); }
	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext monde) {
		ctx = c;
		SimpleContainer coffre = new SimpleContainer(54);
		JsonObject d = donnees("banque-quetes");
		d.addProperty("bourse", 12480);
		marque(d, 2, 1, "Cinq notes envolées");
		marque(d, 5, 2, "Un souvenir d'essai");
		ordre(monde, "gamemode survival @a"); ordre(monde, "clear @a");
		monde.getServer().runOnServer(q -> {
			var inv = q.getPlayerList().getPlayers().get(0).getInventory();
			ItemStack vieux = new ItemStack(Items.TRIPWIRE_HOOK);
			vieux.set(DataComponents.ITEM_NAME, Component.literal("Vieille clé"));
			vieux.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Elle n'ouvre plus rien."), Component.literal("✦ Objet de quête"))));
			ItemStack[] x = { new ItemStack(Items.DIAMOND, 14), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.STRING, 21), new ItemStack(Items.BOOK, 7), new ItemStack(Items.WHEAT, 40), vieux, new ItemStack(Items.AMETHYST_SHARD, 52), new ItemStack(Items.COOKED_BEEF, 30) };
			for (int i = 0; i < x.length; i++) coffre.setItem(i, x[i]);
			for (int i = 45; i < 54; i++) { ItemStack v = new ItemStack(Items.PAPER); v.set(DataComponents.MAX_STACK_SIZE, 1); coffre.setItem(i, v); }
			inv.setItem(0, new ItemStack(Items.OAK_LOG, 8)); inv.setItem(1, new ItemStack(Items.STRING, 9)); inv.setItem(2, new ItemStack(Items.APPLE, 3)); inv.setItem(3, new ItemStack(Items.BREAD, 2)); inv.setItem(9, new ItemStack(Items.COBBLESTONE, 64)); inv.setItem(12, new ItemStack(Items.ENDER_PEARL, 5));
		});
		demande();
		dire(ctx, monde, message(1, "banque", d));
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.openMenu(new SimpleMenuProvider((i, inv, j) -> ChestMenu.sixRows(i, inv, coffre), Component.literal("\uE130 Banque de Honoré")))));
		ctx.waitTicks(16);
		vrai(ouvert(ctx).equals("banque"), "la banque ne s'ouvre pas");
		ctx.getInput().setCursorPos(5, 5); photo("details-1-banque");
		String b = bulle("sac.0"); photo("details-2-bulle"); vrai(b.contains("Objet de quête | Cinq notes envolées"), "bulle du bois : " + b);
		b = bulle("coffre.5"); photo("details-3-garde"); vrai(b.contains("Gardé d'une quête finie | Un souvenir d'essai") && !b.contains("* Objet de quête"), "bulle du souvenir : " + b);
		b = bulle("coffre.0"); vrai(!b.contains("quête"), "bulle du diamant : " + b);
		// la marque suit l'objet, avant même que le serveur ne réponde
		clic(ctx, "sac.0"); ctx.getInput().setCursorPos(5, 5); ctx.waitTicks(3); b = bulle("coffre.8"); vrai(b.contains("Objet de quête"), "la marque ne suit pas le bois : " + b);
		b = bulle("coffre.1"); vrai(!b.contains("quête"), "le fer est marqué : " + b);
		clic(ctx, "quetes"); ctx.getInput().setCursorPos(5, 5); photo("details-4-filtre"); attendre("", "le filtre ne demande rien");
		tailles(ctx, "details", "achat.coffre");
		clic(ctx, "quetes");
		// plus rien de marqué, puis des messages abîmés
		JsonObject sans = d.deepCopy(); sans.add("quetes", new JsonArray()); dire(ctx, monde, message(2, "banque", sans)); ctx.waitTicks(14);
		b = bulle("coffre.8"); vrai(!b.contains("Objet de quête"), "la marque reste : " + b);
		clic(ctx, "quetes"); photo("details-5-aucun");
		int ig = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject f1 = d.deepCopy(), f2 = d.deepCopy(), f3 = d.deepCopy(); marque(f1, 90, 1, "x"); marque(f2, 3, 3, "x"); marque(f3, 3, 1, "x".repeat(400));
		for (JsonObject f : new JsonObject[] { f1, f2, f3 }) dire(ctx, monde, message(2, "banque", f));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == ig + 3 && ouvert(ctx).equals("banque"), "un message abîmé est passé");
		// un serveur plus ancien n'en parle pas
		JsonObject vieux = d.deepCopy(); vieux.remove("quetes"); vieux.remove("quetes_ailleurs"); dire(ctx, monde, message(2, "banque", vieux)); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == ig + 3, "un ancien serveur est refusé");
		JsonObject la = d.deepCopy(); la.remove("quetes"); la.add("quetes", new JsonArray()); marque(la, 8, 1, "Five Lost Notes"); marque(la, 5, 2, "A test keepsake"); marque(la, 2, 1, "Five Lost Notes"); marque(la, 82, 1, "Five Lost Notes");
		langue("en_us"); dire(ctx, monde, message(2, "banque", la)); ctx.waitTicks(14); b = bulle("coffre.8"); photo("details-6-anglais"); vrai(b.contains("Quest item | Five Lost Notes"), "en anglais : " + b); langue("fr_fr");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5); demande();
		// chez un marchand : le même repère
		JsonObject m = donnees("marchand-quetes");
		dire(ctx, monde, message(1, "marchand", m)); ctx.waitTicks(14); demande(); vrai(ouvert(ctx).equals("marchand"), "le marchand ne s'ouvre pas");
		int i = -1; for (var e : m.getAsJsonArray("ventes")) if (e.getAsJsonObject().has("qe")) i = e.getAsJsonObject().get("i").getAsInt();
		b = bulle("vente." + i); photo("details-7-marchand"); vrai(b.contains("Objet de quête"), "bulle chez le marchand : " + b);
		tailles(ctx, "details-marchand", "principal");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5); demande(); ordre(monde, "clear @a");
	}
}
