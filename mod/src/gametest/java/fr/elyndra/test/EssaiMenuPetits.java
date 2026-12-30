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
import fr.elyndra.client.Echange;
import fr.elyndra.client.Menus;
import java.util.Random;
import java.util.TreeMap;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

/** Les coffres à clé (contenu, ouverture) et les vraies fenêtres habillées (coffres trouvés, sacoches). Données d'un vrai Paper ; tout ce qui bouge est compté chez le serveur du jeu. */
final class EssaiMenuPetits {
	private EssaiMenuPetits() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static SimpleContainer coffre;

	private static void photo(String n) { ctx.waitTicks(3); ctx.takeScreenshot(n); }
	private static void souris(String zone) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(zone));
		vrai(m != null, "pas de zone « " + zone + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(2);
	}
	private static void ailleurs() { ctx.getInput().setCursorPos(5, 5); ctx.waitTicks(2); }
	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(4); }

	/** Le serveur d'un donjon : on prend, on ne range rien ; un geste refusé est remis comme avant, comme le fait Paper. */
	private static final class Donjon extends ChestMenu {
		Donjon(int i, Inventory v, SimpleContainer c) { super(MenuType.GENERIC_9x3, i, v, c, 3); }
		@Override
		public void clicked(int c, int b, ContainerInput quoi, Player p) {
			boolean haut = c >= 0 && c < 27, non = switch (quoi) {
				case PICKUP -> haut && !getCarried().isEmpty();
				case SWAP -> haut;
				case QUICK_MOVE -> !haut;
				case QUICK_CRAFT -> true;
				default -> false;
			};
			if (non) { sendAllDataToRemote(); return; }
			super.clicked(c, b, quoi, p);
		}
	}

	private static ServerPlayer joueur(net.minecraft.server.MinecraftServer q) { return q.getPlayerList().getPlayers().get(0); }
	private static void fenetre(boolean donjon) {
		monde.getServer().runOnServer(q -> joueur(q).openMenu(new SimpleMenuProvider((i, v, j) -> donjon ? new Donjon(i, v, coffre) : ChestMenu.threeRows(i, v, coffre), Component.literal("Coffre d'essai"))));
		ctx.waitTicks(5);
	}
	private static JsonObject reglages(String titre, int couleur, boolean prendre, String mot) {
		JsonObject d = new JsonObject();
		d.addProperty("titre", titre); d.addProperty("couleur", couleur); d.addProperty("rangs", 3); d.addProperty("prendre", prendre);
		if (!mot.isEmpty()) d.addProperty("mot", mot);
		return d;
	}
	private static void ouvrir(JsonObject d, boolean donjon) { dire(ctx, monde, message(1, "fenetre", d)); fenetre(donjon); ctx.waitTicks(14); }
	private static ItemStack de(int i) { return monde.getServer().computeOnServer(q -> i < 27 ? coffre.getItem(i).copy() : joueur(q).getInventory().getItem(i - 27).copy()); }
	private static int pleines() { return monde.getServer().computeOnServer(q -> { int n = 0; for (int i = 0; i < 27; i++) if (!coffre.getItem(i).isEmpty()) n++; return n; }); }
	private static String compte() {
		return monde.getServer().computeOnServer(q -> {
			TreeMap<String, Integer> m = new TreeMap<>();
			Consumer<ItemStack> plus = s -> { if (!s.isEmpty()) m.merge(s.getItem() + "#" + s.getComponentsPatch().hashCode(), s.getCount(), Integer::sum); };
			for (int i = 0; i < 27; i++) plus.accept(coffre.getItem(i));
			for (int i = 0; i < joueur(q).getInventory().getContainerSize(); i++) plus.accept(joueur(q).getInventory().getItem(i));
			plus.accept(joueur(q).containerMenu.getCarried());
			return m.toString();
		});
	}
	private static ItemStack objet(ServerPlayer p, JsonObject l, String cle) {
		try { return ItemStack.CODEC.parse(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(l.get(cle).getAsString().replace("@moi", p.getUUID().toString()))).getOrThrow(); }
		catch (CommandSyntaxException e) { throw new AssertionError(cle, e); }
	}
	private static void garnir() {
		JsonObject l = donnees("bulles-objets");
		monde.getServer().runOnServer(q -> {
			ServerPlayer p = joueur(q);
			coffre.clearContent();
			p.getInventory().clearContent();
			coffre.setItem(2, objet(p, l, "eclat_bleu")); coffre.getItem(2).setCount(5);
			coffre.setItem(4, new ItemStack(Items.GOLD_INGOT, 9)); coffre.setItem(7, objet(p, l, "potion_mana"));
			coffre.setItem(11, objet(p, l, "epee_bleue")); coffre.setItem(13, new ItemStack(Items.BREAD, 6)); coffre.setItem(15, objet(p, l, "croc_dore")); coffre.getItem(15).setCount(3);
			coffre.setItem(20, new ItemStack(Items.AMETHYST_SHARD, 14)); coffre.setItem(22, objet(p, l, "coeur_braise")); coffre.setItem(24, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE));
			var v = p.getInventory();
			v.setItem(0, objet(p, l, "baguette")); v.setItem(1, new ItemStack(Items.IRON_SWORD)); v.setItem(2, new ItemStack(Items.BREAD, 12)); v.setItem(9, new ItemStack(Items.OAK_LOG, 48)); v.setItem(10, new ItemStack(Items.COBBLESTONE, 64)); v.setItem(12, objet(p, l, "heaume_veilleur")); v.setItem(20, objet(p, l, "eclat_bleu")); v.getItem(20).setCount(2);
		});
		ctx.waitTicks(3);
	}

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m; coffre = new SimpleContainer(27);
		ordre(monde, "gamemode survival @a");
		demande();
		contenu();
		ouverture();
		fenetres();
		ordre(monde, "clear @a");
	}

	private static void contenu() {
		dire(ctx, monde, message(1, "coffre", donnees("coffre-basique"))); vrai(ouvert(ctx).equals("coffre"), "le contenu ne s'ouvre pas"); ailleurs(); ctx.waitTicks(12); photo("petits-1-coffre-basique");
		attendre("", "ouvrir ne demande rien");
		souris("relief"); ctx.waitTicks(10); photo("petits-2-entrouvert");
		ctx.getInput().holdMouse(0); ctx.waitTicks(2); double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale()), x = ctx.computeOnClient(mc -> Menus.milieu("relief"))[0] * k; ctx.getInput().setCursorPos(x + 120, 420); ctx.waitTicks(3); ctx.getInput().releaseMouse(0); photo("petits-2-tourne");
		ctx.getInput().setCursorPos(1300, 420); ctx.waitTicks(2); for (int i = 0; i < 6; i++) { ctx.getInput().scroll(-1); ctx.waitTicks(1); } ctx.waitTicks(10); photo("petits-3-defile");
		for (int i = 0; i < 30; i++) ctx.getInput().scroll(-1); ctx.waitTicks(12); photo("petits-3-fin");
		attendre("", "regarder ne demande rien");
		clic(ctx, "coffre.geles"); attendre("{\"x\":\"geles\",\"m\":\"coffre\",\"a\":\"voir\"}", "voir un autre coffre");
		clic(ctx, "coffre.basique"); attendre("", "le coffre déjà montré ne se redemande pas");
		dire(ctx, monde, message(2, "coffre", donnees("coffre-geles"))); ailleurs(); ctx.waitTicks(12); photo("petits-4-familiers"); ctx.getInput().setCursorPos(1300, 520); photo("petits-4-detail");
		JsonObject d = donnees("coffre-diamant"); d.addProperty("retour", "Retour à l'étal"); dire(ctx, monde, message(2, "coffre", d)); ailleurs(); ctx.waitTicks(12); photo("petits-5-diamant");
		clic(ctx, "retour"); attendre("{\"m\":\"coffre\",\"a\":\"retour\"}", "retour à l'étal"); ailleurs();
		tailles(ctx, "petits-coffre", "coffre.diamant");
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a = donnees("coffre-basique"), b = a.deepCopy(), e = a.deepCopy(), f = a.deepCopy();
		a.addProperty("choix", "inconnu"); b.getAsJsonArray("lots").get(3).getAsJsonObject().addProperty("r", -2); e.getAsJsonArray("coffres").get(0).getAsJsonObject().addProperty("corps", "../../x y"); f.remove("choix");
		for (JsonObject o : new JsonObject[] { a, b, e, f }) dire(ctx, monde, message(2, "coffre", o));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 4 && ouvert(ctx).equals("coffre"), "un message abîmé est passé");
		// une chance que le serveur ne donne pas n'est pas montrée
		JsonObject s = donnees("coffre-diamant"); s.getAsJsonArray("lots").forEach(o -> o.getAsJsonObject().remove("chance")); dire(ctx, monde, message(2, "coffre", s)); photo("petits-5-sans-chance");
		langue("en_us"); dire(ctx, monde, message(2, "coffre", donnees("coffre-basique"))); ailleurs(); photo("petits-6-anglais"); langue("fr_fr");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); attendre("{\"m\":\"coffre\",\"a\":\"fermer\"}", "Échap ferme"); vrai(!ctx.computeOnClient(mc -> Menus.modele3dGarde()), "le relief reste en mémoire");
	}

	/** Des instants figés, en ms depuis le début. */
	private static void figer(String quoi, int... quand) {
		ctx.runOnClient(mc -> Menus.ouvertureFigee(quand[0]));
		dire(ctx, monde, message(1, "ouverture", donnees("ouverture-" + quoi)));
		for (int t : quand) { ctx.runOnClient(mc -> Menus.ouvertureFigee(t)); ctx.waitTicks(2); ctx.takeScreenshot("petits-o-" + quoi + "-" + (t < 1000 ? "0" : "") + t); }
		ctx.runOnClient(mc -> Menus.ouvertureFigee(-1));
		dire(ctx, monde, message(0, "ouverture", new JsonObject()));
		demande();
	}
	private static void jouer(String quoi) { dire(ctx, monde, message(1, "ouverture", donnees("ouverture-" + quoi))); vrai(ouvert(ctx).equals("ouverture"), "l'ouverture ne s'ouvre pas"); }
	/** Attend, en vrai temps, qu'elle se ferme ; rend les millisecondes. */
	private static long fermee() { long t = System.nanoTime(); for (int i = 0; i < 400 && !ouvert(ctx).isEmpty(); i++) ctx.waitTicks(1); return (System.nanoTime() - t) / 1_000_000; }
	private static void ouverture() {
		ailleurs(); demande();
		figer("commun", 250, 650, 1100, 1260, 1450, 1600, 2000, 3000, 4300, 5400, 5900, 6150, 6300, 6700, 7600);
		for (String q : new String[] { "legendaire", "mythique" }) figer(q, 1330, 2500, 4800, 5950, 6350, 7600);
		for (String q : new String[] { "familier", "trois" }) figer(q, 1150, 1330, 2000, 2420, 3600);
		jouer("commun"); long duree = fermee(); vrai(ouvert(ctx).isEmpty() && duree > 7500 && duree < 11000, "elle dure " + duree + " ms"); ctx.waitTicks(2); attendre("{\"m\":\"ouverture\",\"a\":\"fermer\"}", "elle le dit au serveur, et rien d'autre");
		// un clic mène au lot, un autre ferme
		jouer("legendaire"); ctx.waitTicks(6); ctx.getInput().pressMouse(0); ctx.waitTicks(4); attendre("{\"m\":\"ouverture\",\"a\":\"passer\"}", "un clic passe"); ctx.waitTicks(10); vrai(ouvert(ctx).equals("ouverture"), "passer a tout fermé");
		ctx.getInput().pressMouse(0); ctx.waitTicks(12); vrai(ouvert(ctx).isEmpty(), "le second clic ne ferme pas"); attendre("{\"m\":\"ouverture\",\"a\":\"fermer\"}", "fermer");
		jouer("commun"); ctx.waitTicks(6); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); vrai(ouvert(ctx).isEmpty(), "Échap"); attendre("{\"m\":\"ouverture\",\"a\":\"fermer\"}", "Échap ferme");
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 854, 480, 2 }, { 2560, 1440, 5 }, { 1280, 720, 2 } }) { ecran(ctx, t[0], t[1], t[2]); ctx.runOnClient(mc -> Menus.ouvertureFigee(3600)); dire(ctx, monde, message(1, "ouverture", donnees("ouverture-trois"))); ctx.takeScreenshot("petits-o-t-" + t[0]); dire(ctx, monde, message(1, "ouverture", donnees("ouverture-commun"))); ctx.waitTicks(2); ctx.takeScreenshot("petits-o-r-" + t[0]); ctx.runOnClient(mc -> Menus.ouvertureFigee(-1)); dire(ctx, monde, message(0, "ouverture", new JsonObject())); }
		ecran(ctx, 1920, 1080, 4); demande();
		langue("en_us"); jouer("mythique"); langue("fr_fr"); dire(ctx, monde, message(0, "ouverture", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas"); demande();
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a = donnees("ouverture-commun"), b = a.deepCopy(); a.remove("lot"); b.addProperty("revele", 10);
		JsonObject x = donnees("ouverture-commun"), y = x.deepCopy(), z = x.deepCopy(); x.getAsJsonObject("roulette").getAsJsonArray("s").add(60); y.getAsJsonObject("roulette").addProperty("bonne", 46); z.getAsJsonObject("roulette").addProperty("arrete", 9000);
		for (JsonObject o : new JsonObject[] { a, b, x, y, z }) dire(ctx, monde, message(1, "ouverture", o));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 5 && ouvert(ctx).isEmpty(), "une ouverture abîmée s'ouvre");
	}

	private static void fenetres() {
		garnir();
		// une fenêtre sans réglages, ou d'une autre taille, reste comme elle est ; des réglages seuls ne laissent rien
		fenetre(false); vrai(ouvert(ctx).isEmpty(), "sans réglages, la fenêtre change"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		JsonObject grand = reglages("Essai", 0xFFFFFF, true, ""); grand.addProperty("rangs", 6); dire(ctx, monde, message(1, "fenetre", grand)); fenetre(false); vrai(ouvert(ctx).isEmpty() && ctx.computeOnClient(mc -> Echange.ecran()).equals("ContainerScreen"), "une autre taille est habillée"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		dire(ctx, monde, message(1, "fenetre", reglages("Essai", 0xFFFFFF, true, ""))); ctx.waitTicks(70); vrai(ouvert(ctx).isEmpty(), "sans fenêtre du serveur, elle reste ouverte"); demande();

		// un coffre où l'on ne fait que prendre
		JsonObject d = reglages("Coffre du temple", 0xCFE8C8, true, "+ 60 ◎");
		String avant = compte();
		ailleurs(); dire(ctx, monde, message(1, "fenetre", d)); fenetre(true); ctx.takeScreenshot("petits-f-1-arrive"); ctx.waitTicks(12); photo("petits-f-2-coffre"); vrai(ouvert(ctx).equals("fenetre"), "la fenêtre n'est pas habillée"); attendre("", "ouvrir ne demande rien");
		clic(ctx, "coffre.4"); vrai(de(4).isEmpty() && compte().equals(avant), "prendre une pile"); clic(ctx, "sac.10"); vrai(!de(27 + 10).isEmpty(), "ranger est refusé");
		souris("coffre.20"); ctx.getInput().pressMouse(1); ctx.waitTicks(4); vrai(de(20).getCount() == 7 && compte().equals(avant), "la moitié : " + de(20)); ctx.getInput().scroll(1); ctx.waitTicks(4); vrai(de(20).getCount() == 7, "un par un, d'un coffre qui ne reprend rien : refusé ici");
		souris("coffre.13"); ctx.getInput().pressKey(GLFW.GLFW_KEY_5); ctx.waitTicks(4); vrai(de(27 + 4).is(Items.BREAD) && de(13).isEmpty(), "touche 5"); souris("coffre.11"); ctx.getInput().pressKey(GLFW.GLFW_KEY_1); ctx.waitTicks(4); vrai(!de(11).isEmpty(), "touche 1, case prise : rien");
		souris("coffre.11"); photo("petits-f-3-bulle"); ctx.getInput().holdMouse(0); ctx.waitTicks(2); souris("sac.22"); photo("petits-f-4-glisser"); ctx.getInput().releaseMouse(0); ctx.waitTicks(4); vrai(!de(27 + 22).isEmpty() && de(11).isEmpty(), "glisser vers le sac");
		souris("sac.22"); ctx.getInput().holdMouse(0); ctx.waitTicks(2); souris("coffre.0"); ctx.getInput().releaseMouse(0); ctx.waitTicks(4); vrai(de(0).isEmpty(), "glisser vers le coffre : refusé");
		vrai(compte().equals(avant), "compte : " + avant + " puis " + compte());
		hasard("coffre à prendre", 11); ailleurs();
		clic(ctx, "tout"); ctx.waitTicks(3); ctx.takeScreenshot("petits-f-5-tout"); ctx.waitTicks(30); vrai(pleines() == 0 && compte().equals(avant), "tout prendre : " + pleines()); ctx.waitTicks(12); vrai(ouvert(ctx).isEmpty(), "vidé, il se ferme"); attendre("{\"m\":\"fenetre\",\"a\":\"fermer\"}", "fermer");
		vrai(monde.getServer().computeOnServer(q -> joueur(q).containerMenu == joueur(q).inventoryMenu), "la vraie fenêtre reste ouverte");
		// sac plein
		garnir(); monde.getServer().runOnServer(q -> { for (int i = 0; i < 35; i++) if (joueur(q).getInventory().getItem(i).isEmpty()) joueur(q).getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64)); }); ctx.waitTicks(3); avant = compte();
		ouvrir(d, true); ailleurs(); clic(ctx, "tout"); ctx.waitTicks(30); vrai(pleines() > 0 && compte().equals(avant) && ouvert(ctx).equals("fenetre"), "sac plein : rien ne se perd, le coffre reste ouvert"); photo("petits-f-6-plein"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); demande();

		// un coffre où l'on range aussi, et une sacoche
		garnir(); avant = compte(); JsonObject r = reglages("Sacoches du voyageur", 0xE0B070, false, ""); r.addProperty("signe", "sac"); ouvrir(r, false); ailleurs(); photo("petits-f-7-sacoche");
		clic(ctx, "sac.10"); vrai(de(27 + 10).isEmpty() && compte().equals(avant), "ranger une pile"); souris("sac.9"); for (int i = 0; i < 3; i++) { ctx.getInput().scroll(1); ctx.waitTicks(3); } vrai(de(27 + 9).getCount() == 45 && compte().equals(avant), "trois, un par un : " + de(27 + 9)); souris("coffre.24"); ctx.getInput().pressKey(GLFW.GLFW_KEY_2); ctx.waitTicks(4); vrai(de(24).is(Items.IRON_SWORD) && de(28).is(Items.ENCHANTED_GOLDEN_APPLE), "touche 2 : échangés");
		hasard("sacoche", 23); tailles(ctx, "petits-f", "tout"); demande();
		// le serveur ferme ; le coffre d'un autre lieu, déjà vide
		monde.getServer().runOnServer(q -> joueur(q).closeContainer()); ctx.waitTicks(5); vrai(ouvert(ctx).isEmpty(), "le serveur ferme"); demande();
		monde.getServer().runOnServer(q -> coffre.clearContent()); ouvrir(reglages("Coffre en ruine", 0xD8B98A, false, "Ce coffre a été pillé... il se remplira dans 45 min."), false); ailleurs(); photo("petits-f-8-vide"); ctx.getInput().pressKey(GLFW.GLFW_KEY_SPACE); ctx.waitTicks(4); vrai(ouvert(ctx).equals("fenetre"), "vide, il reste ouvert");
		int ig = ctx.computeOnClient(mc -> Menus.ignores()); JsonObject f = reglages("Essai", 1, true, ""); f.addProperty("rangs", 40); dire(ctx, monde, message(2, "fenetre", f)); dire(ctx, monde, message(2, "fenetre", new JsonObject())); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == ig + 2, "réglages abîmés");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); demande();
		garnir(); langue("en_us"); ouvrir(reglages("Temple chest", 0xCFE8C8, true, "+ 60 ◎ · your share, yours alone"), true); ailleurs(); photo("petits-f-9-anglais"); langue("fr_fr"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); demande();
	}
	/** Des gestes au hasard, comptés chez le serveur du jeu. */
	private static void hasard(String quoi, int graine) {
		String avant = compte();
		Random r = new Random(graine);
		int[] touches = { GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_4, GLFW.GLFW_KEY_9 };
		for (int i = 0; i < 130; i++) {
			String x = r.nextBoolean() ? "coffre." + r.nextInt(27) : "sac." + r.nextInt(36), y = r.nextBoolean() ? "coffre." + r.nextInt(27) : "sac." + r.nextInt(36);
			souris(x);
			switch (r.nextInt(5)) {
				case 0 -> ctx.getInput().pressMouse(0);
				case 1 -> ctx.getInput().pressMouse(1);
				case 2 -> ctx.getInput().scroll(1);
				case 3 -> ctx.getInput().pressKey(touches[r.nextInt(3)]);
				default -> { ctx.getInput().holdMouse(0); ctx.waitTicks(1); souris(y); ctx.getInput().releaseMouse(0); }
			}
			ctx.waitTicks(1);
		}
		ctx.waitTicks(20);
		vrai(compte().equals(avant), quoi + ", 130 gestes au hasard : " + avant + " puis " + compte());
		vrai(monde.getServer().computeOnServer(q -> joueur(q).containerMenu.getCarried().isEmpty()), quoi + " : il reste un objet à la souris");
	}
}
