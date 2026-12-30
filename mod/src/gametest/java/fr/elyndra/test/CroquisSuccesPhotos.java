package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;

import fr.elyndra.client.CroquisSucces;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.Serveur;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

/** Les croquis des succès, photographiés dans le vrai jeu. Rien n'est essayé : ce sont des images à faire valider. */
final class CroquisSuccesPhotos {
	private CroquisSuccesPhotos() {}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		ecran(ctx, 1920, 1080, 4);
		ctx.runOnClient(mc -> Notifs.vider());
		photo(ctx, "succes-1-page", 0, 0); photo(ctx, "succes-2-categorie", 1, 0);
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
		clairiere(monde);
		byte[] m = Captures.uneQuete(true);
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(m))));
		ctx.waitTicks(100);
		ctx.takeScreenshot("succes-0-decor");
		for (int k = 3; k <= 4; k++) { int z = k; ctx.runOnClient(mc -> CroquisSucces.taille = z); photo(ctx, "succes-3-obtention-" + k, 2, .3); }
		photo(ctx, "succes-4-legendaire", 3, .3);
		for (double t : new double[] { 17.0, 18.5, 18.75, 19.2 }) {
			for (int i = 0; i < 4; i++) { int n = i; ctx.runOnClient(mc -> CroquisSucces.feu(n)); }
			ctx.waitTicks(12);
			photo(ctx, "succes-5-premier-" + (int) (t * 100), 4, t);
			ctx.waitTicks(40);
		}
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
	}
	private static void photo(ClientGameTestContext ctx, String nom, int etat, double t) {
		ctx.runOnClient(mc -> CroquisSucces.ouvrir(etat, t));
		ctx.waitTicks(8);
		ctx.takeScreenshot(nom);
	}

	/** Un coin d'Elyndra au crépuscule : un chemin bordé de lanternes, des cerisiers, une vieille arche de pierre blanche. */
	private static void clairiere(TestSingleplayerContext monde) {
		List<String> l = new ArrayList<>(List.of("gamerule minecraft:advance_time false", "gamerule minecraft:send_command_feedback false", "time set 12350", "weather clear", "fill 192 -61 -40 262 -61 40 minecraft:grass_block", "tp @a 250.5 -60 0.5 90 -5",
			"item replace entity @a hotbar.0 with minecraft:paper[item_model=\"elyndra:epee_bleue\"]"));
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
