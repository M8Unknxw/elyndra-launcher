package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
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

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.elyndra.client.Bulles;
import fr.elyndra.client.Echange;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import java.util.Random;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** La banque : les vraies données d'un vrai Paper, et une vraie fenêtre de coffre dessous. Le jeu seul fait bouger les piles ; tout est compté à la fin. */
final class EssaiMenuBanque {
	private EssaiMenuBanque() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static SimpleContainer coffre;

	private static void photo(String n) { ctx.waitTicks(4); ctx.takeScreenshot(n); }
	private static void souris(String zone) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(zone));
		vrai(m != null, "pas de case « " + zone + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(2);
	}
	private static ItemStack objet(ServerPlayer p, JsonObject l, String cle) {
		try { return ItemStack.CODEC.parse(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(l.get(cle).getAsString().replace("@moi", p.getUUID().toString()))).getOrThrow(); }
		catch (CommandSyntaxException e) { throw new AssertionError(cle, e); }
	}
	private static ItemStack de(int i) { return monde.getServer().computeOnServer(q -> i < 54 ? coffre.getItem(i).copy() : q.getPlayerList().getPlayers().get(0).getInventory().getItem(i - 54).copy()); }
	/** Tout ce que le serveur voit : coffre, sac, souris. */
	private static String compte() {
		return monde.getServer().computeOnServer(q -> {
			ServerPlayer p = q.getPlayerList().getPlayers().get(0);
			TreeMap<String, Integer> m = new TreeMap<>();
			java.util.function.Consumer<ItemStack> plus = s -> { if (!s.isEmpty()) m.merge(s.getItem() + "#" + s.getComponentsPatch().hashCode(), s.getCount(), Integer::sum); };
			for (int i = 0; i < 54; i++) plus.accept(coffre.getItem(i));
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) plus.accept(p.getInventory().getItem(i));
			plus.accept(p.containerMenu.getCarried());
			return m.toString();
		});
	}
	private static void fenetre(String titre) {
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.openMenu(new SimpleMenuProvider((i, inv, j) -> ChestMenu.sixRows(i, inv, coffre), Component.literal(titre)))));
		ctx.waitTicks(5);
	}
	private static void ouvrir(JsonObject d) { dire(ctx, monde, message(1, "banque", d)); fenetre("\uE130 Banque de Honoré"); ctx.waitTicks(8); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c;
		monde = m;
		coffre = new SimpleContainer(54);
		JsonObject un = donnees("banque-1"), zero = donnees("banque-0"), sept = donnees("banque-7"), l = donnees("bulles-objets");
		un.addProperty("bourse", 12480); un.addProperty("coffre_prix", 8000); un.addProperty("charge", 96); un.addProperty("limite", 84); un.addProperty("limite2", 104); un.addProperty("pile", 69); un.addProperty("pile2", 74); un.addProperty("sac", 1); un.addProperty("sac_prix", 1000); un.addProperty("pris", 31);
		ordre(monde, "gamemode survival @a"); ordre(monde, "clear @a");
		monde.getServer().runOnServer(q -> {
			ServerPlayer p = q.getPlayerList().getPlayers().get(0);
			String[] s = { "epee_bleue", "plastron_diable", "bassinet_croissant", "coeur_braise", "pierre_affinage", "croc_dore", "eclat_bleu", "potion_mana", "bottes_diable" };
			for (int i = 0; i < s.length; i++) coffre.setItem(i, objet(p, l, s[i]));
			coffre.getItem(3).setCount(6); coffre.getItem(4).setCount(12); coffre.getItem(5).setCount(23); coffre.getItem(6).setCount(41); coffre.getItem(7).setCount(9);
			ItemStack[] x = { new ItemStack(Items.OAK_LOG, 64), new ItemStack(Items.OAK_LOG, 37), new ItemStack(Items.DIAMOND, 14), new ItemStack(Items.AMETHYST_SHARD, 52), new ItemStack(Items.IRON_INGOT, 64), new ItemStack(Items.IRON_INGOT, 21), new ItemStack(Items.GOLD_INGOT, 18), new ItemStack(Items.BOOK, 7), new ItemStack(Items.ENDER_PEARL, 11), new ItemStack(Items.WHEAT, 40), new ItemStack(Items.COOKED_BEEF, 30), new ItemStack(Items.LAPIS_LAZULI, 33) };
			for (int i = 0; i < x.length; i++) coffre.setItem(9 + i + i / 5, x[i]);
			for (int i = 45; i < 54; i++) { ItemStack v = new ItemStack(Items.PAPER); v.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 1); coffre.setItem(i, v); }
			var inv = p.getInventory();
			inv.setItem(0, objet(p, l, "baguette")); inv.setItem(1, objet(p, l, "iron_sword")); inv.getItem(1).setDamageValue(90); inv.setItem(2, new ItemStack(Items.BREAD, 12)); inv.setItem(8, objet(p, l, "potion_mana"));
			inv.setItem(9, new ItemStack(Items.OAK_LOG, 48)); inv.setItem(10, new ItemStack(Items.COBBLESTONE, 64)); inv.setItem(11, new ItemStack(Items.COBBLESTONE, 32)); inv.setItem(12, objet(p, l, "heaume_veilleur")); inv.setItem(13, new ItemStack(Items.STRING, 9)); inv.setItem(20, objet(p, l, "eclat_bleu")); inv.getItem(20).setCount(5); inv.setItem(22, new ItemStack(Items.DIAMOND, 3)); inv.setItem(30, objet(p, l, "pioche_rose"));
		});
		demande();
		// une vraie fenêtre sans réglages reste comme elle est, et des réglages sans fenêtre ne laissent rien traîner
		fenetre("\uE130 Banque de Honoré"); vrai(ouvert(ctx).isEmpty() && ctx.computeOnClient(mc -> Echange.ecran()).equals("ContainerScreen"), "sans réglages, la fenêtre change"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		dire(ctx, monde, message(1, "banque", un)); vrai(ouvert(ctx).equals("banque"), "la banque ne s'ouvre pas"); ctx.waitTicks(70); vrai(ouvert(ctx).isEmpty(), "sans fenêtre du serveur, la banque reste ouverte"); demande();

		ouvrir(un); vrai(ouvert(ctx).equals("banque"), "la fenêtre du serveur n'est pas habillée : " + ctx.computeOnClient(mc -> Echange.ecran()));
		attendre("", "ouvrir ne demande rien");
		String avant = compte();
		ctx.getInput().setCursorPos(5, 5); photo("banque-1");
		// clic : toute la pile, dans les deux sens
		clic(ctx, "sac.10"); vrai(de(54 + 10).isEmpty(), "la pile de pierre n'est pas partie"); clic(ctx, "coffre.0"); vrai(!de(0).is(Items.DIAMOND_SWORD), "l'épée n'est pas sortie du coffre");
		attendre("", "une pile entière passe par un vrai clic"); vrai(compte().equals(avant), "après deux clics : " + compte());
		// clic droit et molette : le serveur le fait
		souris("sac.9"); ctx.getInput().pressMouse(1); ctx.waitTicks(4); int n9 = de(54 + 9).getCount(); attendre("{\"c\":54,\"n\":" + (n9 + 1) / 2 + ",\"g\":0,\"m\":\"banque\",\"a\":\"bouger\"}", "la moitié");
		souris("coffre.4"); for (int i = 0; i < 3; i++) ctx.getInput().scroll(1); ctx.waitTicks(8); String mol = demande(); vrai(mol.contains("\"c\":4,\"n\":") && !mol.contains("bouger bouger"), "la molette : " + mol);
		souris("coffre.8"); photo("banque-2-bulle"); String bulle = ctx.computeOnClient(mc -> Bulles.dit()); ElyndraClient.LOG.info("[Bulle banque] {}", bulle); vrai(!bulle.isEmpty(), "pas de bulle façon TERA");
		// glisser : case vide, case prise, hors des cases, case fermée
		souris("coffre.1"); ctx.getInput().holdMouse(0); ctx.waitTicks(2); souris("coffre.20"); photo("banque-3-glisser"); ctx.getInput().releaseMouse(0); ctx.waitTicks(4); vrai(de(1).isEmpty() && !de(20).isEmpty(), "glisser vers une case vide");
		ItemStack a = de(20), b = de(54 + 22); souris("coffre.20"); ctx.getInput().holdMouse(0); ctx.waitTicks(2); souris("sac.22"); ctx.getInput().releaseMouse(0); ctx.waitTicks(4); vrai(ItemStack.matches(de(54 + 22), a) && ItemStack.matches(de(20), b), "glisser échange les deux objets");
		souris("coffre.2"); ctx.getInput().holdMouse(0); ctx.waitTicks(2); ctx.getInput().setCursorPos(5, 5); ctx.waitTicks(2); ctx.getInput().releaseMouse(0); ctx.waitTicks(4); vrai(!de(2).isEmpty() && compte().equals(avant), "lâcher dehors ne jette rien"); demande();
		// chercher
		clic(ctx, "cherche"); ctx.getInput().typeChars("chene"); ctx.waitTicks(3); photo("banque-4-chercher"); ctx.getInput().pressKey(GLFW.GLFW_KEY_E); ctx.waitTicks(2); vrai(ouvert(ctx).equals("banque"), "écrire un « e » ferme la banque"); clic(ctx, "effacer"); attendre("", "chercher ne demande rien");
		// agrandir : deux clics, puis plus rien avant la réponse
		clic(ctx, "achat.coffre"); attendre("", "le premier clic ne paie pas"); photo("banque-5-confirmer"); ctx.waitTicks(10); clic(ctx, "achat.coffre"); attendre("{\"q\":\"coffre\",\"k\":\"4\",\"m\":\"banque\",\"a\":\"acheter\"}", "agrandir");
		clic(ctx, "page.1"); ctx.waitTicks(6); attendre("{\"n\":\"1\",\"m\":\"banque\",\"a\":\"page\"}", "page 2");
		JsonObject deux = un.deepCopy(); deux.addProperty("page", 1); deux.addProperty("bourse", 900); dire(ctx, monde, message(2, "banque", deux)); photo("banque-6-page-2"); clic(ctx, "achat.coffre"); ctx.waitTicks(10); clic(ctx, "achat.coffre"); attendre("", "pas assez de pièces, rien ne part");
		vrai(ctx.computeOnClient(mc -> Menus.milieu("coffre.18")) == null, "une rangée fermée se clique");
		JsonObject mot = new JsonObject(); mot.addProperty("t", "Cet objet reste avec toi."); mot.addProperty("bien", false); dire(ctx, monde, message(3, "banque", mot)); photo("banque-7-refus");
		dire(ctx, monde, message(2, "banque", un)); tailles(ctx, "banque", "achat.coffre"); demande();
		// des gestes au hasard, comptés chez le serveur du jeu
		avant = compte(); Random r = new Random(7);
		for (int i = 0; i < 160; i++) {
			String x = r.nextBoolean() ? "coffre." + r.nextInt(45) : "sac." + r.nextInt(36), y = r.nextBoolean() ? "coffre." + r.nextInt(45) : "sac." + r.nextInt(36);
			souris(x);
			if (r.nextInt(3) == 0) ctx.getInput().pressMouse(0); else { ctx.getInput().holdMouse(0); ctx.waitTicks(1); souris(y); ctx.getInput().releaseMouse(0); }
			ctx.waitTicks(1);
		}
		ctx.waitTicks(20); vrai(compte().equals(avant), "160 gestes au hasard : " + avant + " puis " + compte()); demande();
		// Échap ferme tout ; le serveur aussi peut fermer
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5); attendre("{\"m\":\"banque\",\"a\":\"fermer\"}", "fermer"); vrai(monde.getServer().computeOnServer(q -> q.getPlayerList().getPlayers().stream().allMatch(p -> p.containerMenu == p.inventoryMenu)), "Échap ne ferme pas le coffre du serveur");
		ouvrir(zero); ctx.getInput().setCursorPos(5, 5); photo("banque-8-debut"); vrai(ctx.computeOnClient(mc -> Menus.milieu("page.1")) == null, "une seule page");
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(ServerPlayer::closeContainer)); ctx.waitTicks(5); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas la banque");
		ouvrir(sept); ctx.getInput().setCursorPos(5, 5); photo("banque-9-fini");
		int ig = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject f1 = un.deepCopy(), f2 = un.deepCopy(), f3 = un.deepCopy(); f1.addProperty("cases", 500); f2.addProperty("page", 5); f3.remove("limite");
		for (JsonObject f : new JsonObject[] { f1, f2, f3, new JsonObject() }) dire(ctx, monde, message(2, "banque", f));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == ig + 4 && ouvert(ctx).equals("banque"), "un message abîmé est passé");
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		dire(ctx, monde, message(2, "banque", un)); photo("banque-anglais");
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5); demande(); ordre(monde, "clear @a");
	}
}
