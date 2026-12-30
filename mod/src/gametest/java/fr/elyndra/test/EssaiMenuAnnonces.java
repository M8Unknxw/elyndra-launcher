package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.EssaiMenus.donnees;

import com.google.gson.JsonObject;
import fr.elyndra.client.Annonces;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Interface;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.Serveur;
import fr.elyndra.client.Sons;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.DeflaterOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.lwjgl.glfw.GLFW;

/** Les bannières des trouvailles rares et des premières sur Elyndra. Messages repris d'un vrai Paper (pseudos inventés). */
final class EssaiMenuAnnonces {
	private EssaiMenuAnnonces() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static JsonObject vrais;
	private static final List<String> soucis = new ArrayList<>();
	private static void vrai(boolean oui, String souci) { if (oui) return; soucis.add(souci); ElyndraClient.LOG.error("[Essai annonces] SOUCI {}", souci); }

	private static byte[] serre(String s) {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		b.write(1);
		try (DeflaterOutputStream z = new DeflaterOutputStream(b)) { z.write(s.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { throw new UncheckedIOException(e); }
		return b.toByteArray();
	}
	private static void brut(byte[] m) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Annonce(m)))); ctx.waitTicks(3); }
	private static void dire(String nom) { brut(serre(vrais.getAsJsonObject(nom).toString())); }
	private static int[] etat() { return ctx.computeOnClient(mc -> Annonces.etat()); }
	private static void figer(double t) { ctx.runOnClient(mc -> Annonces.figer(t)); ctx.waitTicks(3); }
	private static void vider() { ctx.runOnClient(mc -> { Annonces.vider(); Notifs.vider(); Annonces.figer(-1); }); ctx.waitTicks(2); }
	/** Montre ce message à cet instant de son animation, et vérifie que rien ne sort de l'écran. */
	private static void photo(String message, double quand, String nom) {
		vider();
		ctx.runOnClient(mc -> Annonces.figer(quand));
		dire(message);
		ctx.waitTicks(4);
		ctx.takeScreenshot("annonces-" + nom);
		double[] c = ctx.computeOnClient(mc -> Annonces.cadre());
		if (quand > 1) vrai(c[0] >= 0 && c[2] <= c[4], nom + " sort de l'écran : " + Arrays.toString(c));
	}
	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(4); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		vrais = donnees("annonces");
		soucis.clear();
		ecran(ctx, 1920, 1080, 4);
		vrai(List.of(Interface.cles().toArray()).contains("annonces"), "pas de réglage");
		clairiere(monde);
		byte[] quete = Captures.uneQuete(true);
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(quete))));
		ctx.waitTicks(100);

		// le dessin
		photo("dore", 2.2, "1-legendaire");
		for (double t : new double[] { .12, .3, .5, .8, 1.3, 5.7 }) photo("dore", t, "1-film-" + (int) (t * 100));
		photo("secret", 2, "2-secret");
		photo("mythique", 2, "3-mythique");
		photo("premiere", 3, "4-premiere");
		for (double t : new double[] { .15, .35, .6, 1, 1.6, 8.7 }) photo("premiere", t, "4-film-" + (int) (t * 100));
		photo("groupe", 3, "5-groupe");
		photo("inconnue", 3, "6-inconnue");
		vider();
		ctx.runOnClient(mc -> Annonces.figer(3));
		JsonObject ailes = vrais.getAsJsonObject("occupe").deepCopy(); ailes.addProperty("q", false); ailes.addProperty("v", "porte les Ailes de Givre"); ailes.add("m", vrais.getAsJsonObject("dore").get("m"));
		brut(serre(ailes.toString())); ctx.waitTicks(4); ctx.takeScreenshot("annonces-7-premiere-relief");
		vrai(ctx.computeOnClient(mc -> Annonces.dite()).endsWith("relief"), "pas en relief : " + ctx.computeOnClient(mc -> Annonces.dite()));
		// des noms trop longs
		for (String g : new String[] { "legendaire", "premiere" }) {
			vider(); ctx.runOnClient(mc -> Annonces.figer(3));
			JsonObject o = vrais.getAsJsonObject(g.equals("premiere") ? "groupe" : "dore").deepCopy(); o.addProperty("n", "WWWWWWWWWWWWWWWW, MMMMMMMMMMMMMMMM et 12 autres".substring(0, g.equals("premiere") ? 47 : 16)); if (g.equals("legendaire")) o.addProperty("o", "Le Très Grand Dragon d'Obsidienne des Montagnes Oubliées du Nord"); else o.addProperty("v", "ont trouvé ensemble absolument tout ce qu'il y avait à trouver dans les profondeurs d'Elyndra");
			brut(serre(o.toString())); ctx.waitTicks(4); ctx.takeScreenshot("annonces-8-long-" + g);
			double[] k = ctx.computeOnClient(mc -> Annonces.cadre()); vrai(k[0] >= 0 && k[2] <= k[4], "trop long, sort de l'écran : " + Arrays.toString(k));
		}
		// une barre de boss : la bannière descend
		ordre(monde, "bossbar add essai:b \"Le Kraken\""); ordre(monde, "bossbar set essai:b players @a"); ordre(monde, "bossbar set essai:b value 60");
		photo("dore", 2.2, "9-sous-une-barre"); photo("premiere", 3, "9-premiere-sous-une-barre"); ordre(monde, "bossbar remove essai:b");
		// toutes les tailles
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 }, { 1920, 1080, 2 } }) {
			ecran(ctx, t[0], t[1], t[2]);
			ctx.waitTicks(6);
			photo("dore", 2.2, "t-" + t[0] + "-" + t[2] + "-legendaire"); photo("mythique", 2.2, "t-" + t[0] + "-" + t[2] + "-mythique"); photo("groupe", 3, "t-" + t[0] + "-" + t[2] + "-premiere");
		}
		ecran(ctx, 1920, 1080, 4); ctx.waitTicks(6);
		langue("en_us"); photo("dore_en", 2.2, "en-legendaire"); photo("premiere_en", 3, "en-premiere"); langue("fr_fr");

		// le temps : six et neuf secondes, une à la fois, un seul son
		vider();
		int sons = ctx.computeOnClient(mc -> Sons.joues()), vues = etat()[2];
		dire("dore"); ctx.waitTicks(6); vrai(etat()[0] == 1, "la bannière n'est pas là"); vrai(ctx.computeOnClient(mc -> Sons.joues()) == sons, "la bannière dorée fait du bruit");
		dire("premiere"); ctx.waitTicks(4); vrai(etat()[0] == 1 && etat()[1] == 1, "la suivante n'attend pas : " + Arrays.toString(etat()));
		ctx.waitTicks(150); vrai(etat()[0] == 2 && etat()[1] == 0, "la première ne vient pas après : " + Arrays.toString(etat())); vrai(ctx.computeOnClient(mc -> Sons.joues()) == sons + 1, "pas un seul son");
		ctx.waitTicks(200); vrai(etat()[0] == 0 && etat()[2] == vues + 2, "elle ne s'en va pas : " + Arrays.toString(etat()));

		// en combat, derrière une fenêtre : elle attend
		ctx.runOnClient(mc -> Notifs.combatEssai(true)); dire("dore"); ctx.waitTicks(20); vrai(etat()[0] == 0 && etat()[1] == 1, "en combat, elle s'affiche"); ctx.runOnClient(mc -> Notifs.combatEssai(false)); ctx.waitTicks(6); vrai(etat()[0] == 1, "après le combat, rien"); vider();
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player)); ctx.waitTicks(3); dire("dore"); ctx.waitTicks(20); vrai(etat()[0] == 0 && etat()[1] == 1, "derrière une fenêtre, elle s'affiche"); ctx.setScreen(() -> null); ctx.waitTicks(6); vrai(etat()[0] == 1, "la fenêtre fermée, rien"); vider();
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false)); ctx.waitTicks(3); dire("dore"); ctx.waitTicks(20); vrai(etat()[0] == 1, "tchat ouvert, elle attend"); ctx.setScreen(() -> null); vider();

		// seulement dans la cloche : occupé, ne pas déranger, coupé, caché
		dire("occupe"); dire("ligne"); ctx.waitTicks(4); vrai(etat()[0] == 0 && etat()[1] == 0 && Notifs(1) == 2 && Notifs(2) == 0, "occupé : " + Arrays.toString(etat()) + " cloche " + Notifs(1));
		ctx.getInput().pressKey(GLFW.GLFW_KEY_K); ctx.waitTicks(8); ctx.takeScreenshot("annonces-10-cloche"); ctx.setScreen(() -> null); vider();
		ctx.runOnClient(mc -> Notifs.calme(true)); dire("dore"); vrai(etat()[0] == 0 && Notifs(1) == 1, "ne pas déranger ne suffit pas"); ctx.runOnClient(mc -> Notifs.calme(false)); vider();
		for (int i = 0; i < 2; i++) { int k = i; ctx.runOnClient(mc -> Interface.optionEssai("annonces", k, false)); dire(i == 0 ? "dore" : "premiere"); vrai(etat()[0] == 0 && Notifs(1) == 1, "coupée, elle s'affiche : " + i); vider(); dire(i == 0 ? "premiere" : "dore"); ctx.waitTicks(4); vrai(etat()[0] > 0, "l'autre est coupée aussi : " + i); vider(); ctx.runOnClient(mc -> Interface.optionEssai("annonces", k, true)); }
		ctx.runOnClient(mc -> Interface.optionEssai("annonces", 2, false)); sons = ctx.computeOnClient(mc -> Sons.joues()); dire("premiere"); ctx.waitTicks(6); vrai(etat()[0] == 2 && ctx.computeOnClient(mc -> Sons.joues()) == sons, "le son coupé se joue"); vider(); ctx.runOnClient(mc -> Interface.optionEssai("annonces", 2, true));
		ctx.runOnClient(mc -> Interface.cacher("annonces")); dire("dore"); vrai(etat()[0] == 0 && Notifs(1) == 1, "cachée, elle s'affiche"); vider(); ctx.runOnClient(mc -> Interface.remettre());
		// déplacée et plus petite
		ctx.runOnClient(mc -> Interface.bouger("annonces", 10, 120, 70)); photo("dore", 2.2, "11-deplacee"); ctx.runOnClient(mc -> Interface.remettre()); vider();
		// l'écran « Interface » en montre un exemple
		ctx.setScreen(fr.elyndra.client.EcranInterface::new); ctx.waitTicks(12); ctx.takeScreenshot("annonces-12-reglages"); ctx.setScreen(() -> null); ctx.waitTicks(4);

		// une rafale : quatre attendent, le reste dans la cloche ; messages abîmés
		ctx.runOnClient(mc -> Notifs.combatEssai(true)); for (int i = 0; i < 9; i++) dire("dore"); vrai(etat()[1] == 4, "file sans fin : " + etat()[1]); ctx.runOnClient(mc -> Notifs.combatEssai(false)); vider();
		int avant = etat()[3];
		String bon = vrais.getAsJsonObject("dore").toString();
		byte[] coupe = Arrays.copyOf(serre(bon), 60);
		byte[][] abimes = { {}, { 1 }, { 2, 5, 5, 5 }, { 1, 9, 9, 9 }, coupe, serre("[]"), serre("{}"), serre("[".repeat(100000)), serre(bon.replace("legendaire", "autre")), serre(bon.replace("\"r\":4", "\"r\":9")), serre(bon.replace("Lunaria", "x".repeat(200))), serre(bon.replace("\"g\":\"objets\"", "\"g\":\"zzz\"")), serre(bon.replace("elyndra:porte/ailes_givre_g", "PAS UN MODELE")), serre(" ".repeat(300 << 10)), new byte[40 << 10] };
		for (byte[] x : abimes) brut(x);
		vrai(etat()[3] == avant + abimes.length && etat()[0] == 0, "un message abîmé est passé : " + (etat()[3] - avant) + " sur " + abimes.length);
		// un modèle que ce pack n'a pas : l'image à la place
		brut(serre(bon.replace("ailes_givre_g", "pas_la"))); ctx.waitTicks(4); vrai(ctx.computeOnClient(mc -> Annonces.dite()).endsWith("image"), "modèle absent : " + ctx.computeOnClient(mc -> Annonces.dite())); vider();
		vrai(!ctx.computeOnClient(mc -> Menus.modele3dGarde()), "l'image du relief reste en mémoire");
		// le coût d'une bannière
		dire("dore"); ctx.waitTicks(40); double cout = ctx.computeOnClient(mc -> Menus.modele3dCout()); ElyndraClient.LOG.info("[Essai annonces] relief : {} µs par image", cout); vider();
		if (!soucis.isEmpty()) throw new AssertionError("[Essai annonces] " + soucis.size() + " soucis : " + String.join(" ; ", soucis));
	}
	private static int Notifs(int i) { return ctx.computeOnClient(mc -> Notifs.etat())[i]; }

	/** Un coin d'Elyndra au crépuscule : un chemin bordé de lanternes, des cerisiers, une vieille arche de pierre blanche. */
	private static void clairiere(TestSingleplayerContext monde) {
		List<String> l = new ArrayList<>(List.of("gamerule minecraft:advance_time false", "gamerule minecraft:send_command_feedback false", "time set 12350", "weather clear", "fill 192 -61 -40 262 -61 40 minecraft:grass_block", "tp @a 250.5 -60 0.5 90 -5",
			"item replace entity @a hotbar.1 with minecraft:paper[item_model=\"elyndra:epee_bleue\"]"));
		Random h = new Random(11);
		for (int x = 196; x <= 256; x++) {
			int c = (int) Math.round(2.2 * Math.sin(x / 7.0)) ;
			for (int z = c - 1; z <= c + 2; z++) l.add("setblock " + x + " -61 " + z + " minecraft:" + (h.nextInt(5) == 0 ? "gravel" : h.nextInt(3) == 0 ? "coarse_dirt" : "dirt_path"));
		}
		for (int x = 246; x >= 200; x -= 8) for (int s = -1; s <= 1; s += 2) {
			int z = (int) Math.round(2.2 * Math.sin(x / 7.0)) + (s < 0 ? -3 : 4);
			l.add("setblock " + x + " -60 " + z + " minecraft:stone_brick_wall"); l.add("setblock " + x + " -59 " + z + " minecraft:dark_oak_fence"); l.add("setblock " + x + " -58 " + z + " minecraft:lantern");
		}
		for (int i = 0; i < 700; i++) {
			int x = 194 + h.nextInt(60), z = -26 + h.nextInt(52), c = (int) Math.round(2.2 * Math.sin(x / 7.0));
			if (z >= c - 3 && z <= c + 4) continue;
			l.add("setblock " + x + " -60 " + z + " minecraft:" + switch (h.nextInt(9)) { case 0 -> "allium"; case 1 -> "pink_tulip"; case 2 -> "pink_petals[flower_amount=4]"; case 3 -> "pink_petals[flower_amount=3]"; case 4 -> "azure_bluet"; case 5 -> "fern"; default -> "short_grass"; } + " keep");
		}
		// l'arche, au bout du chemin
		for (int s = -1; s <= 1; s += 2) {
			int z = s * 6;
			l.add("fill 209 -60 " + (z - 1) + " 211 -60 " + (z + 1) + " minecraft:polished_diorite"); l.add("fill 209 -59 " + (z - 1) + " 211 -50 " + (z + 1) + " minecraft:calcite");
			l.add("fill 210 -59 " + (z - 1) + " 210 -51 " + (z + 1) + " minecraft:quartz_pillar"); l.add("fill 209 -49 " + (z - 1) + " 211 -49 " + (z + 1) + " minecraft:smooth_quartz");
			l.add("setblock 210 -48 " + z + " minecraft:amethyst_block"); l.add("setblock 210 -47 " + z + " minecraft:amethyst_cluster"); l.add("setblock 212 -53 " + z + " minecraft:wall_torch[facing=east]");
		}
		l.add("fill 209 -49 -5 211 -48 5 minecraft:smooth_quartz"); l.add("fill 209 -50 -4 211 -50 -3 minecraft:calcite"); l.add("fill 209 -50 3 211 -50 4 minecraft:calcite"); l.add("fill 210 -47 -2 210 -47 2 minecraft:purpur_block"); l.add("setblock 210 -46 0 minecraft:amethyst_block"); l.add("setblock 210 -45 0 minecraft:amethyst_cluster"); l.add("setblock 210 -51 0 minecraft:soul_lantern[hanging=true]"); l.add("setblock 210 -50 0 minecraft:calcite");
		int[][] arbres = { { 240, -11 }, { 236, 12 }, { 228, -16 }, { 226, 10 }, { 218, -12 }, { 217, 15 }, { 204, -14 }, { 203, 13 }, { 244, 19 }, { 243, -22 }, { 197, -4 }, { 196, 6 }, { 230, 24 }, { 212, -24 }, { 198, 22 } };
		for (int i = 0; i < arbres.length; i++) l.add("place feature minecraft:" + (i % 4 == 3 ? "fancy_oak" : "cherry") + " " + arbres[i][0] + " -60 " + arbres[i][1]);
		l.add("summon minecraft:mannequin 233.5 -60 1.5 {Rotation:[-60f,0f],NoGravity:1b,immovable:1b,hide_description:1b,profile:{texture:\"minecraft:entity/player/slim/sunny\"}}");
		l.add("summon minecraft:mannequin 231.5 -60 3.8 {Rotation:[-140f,0f],NoGravity:1b,immovable:1b,hide_description:1b,profile:{texture:\"minecraft:entity/player/wide/kai\"}}");
		ordre(monde, "tp @a 250.5 -60 0.5 90 -5");
		ordre(monde, "forceload add 190 -40 262 40");
		for (String c : l) ordre(monde, c);
	}
}
