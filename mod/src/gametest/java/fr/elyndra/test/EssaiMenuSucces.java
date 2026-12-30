package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.Obtention;
import fr.elyndra.client.Serveur;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import org.lwjgl.glfw.GLFW;

/** La page des succès dans le profil, et l'annonce d'une médaille : toutes les pages, les clics, un autre joueur, un nouveau, l'anglais, les tailles, l'attente en combat, les messages abîmés. */
final class EssaiMenuSucces {
	private EssaiMenuSucces() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static void page(String nom) { dire(c, m, message(2, "profil", donnees("profil-" + nom))); c.waitTicks(4); }
	private static void photo(String nom) { c.getInput().setCursorPos(6, 6); c.waitTicks(3); c.takeScreenshot("succes-" + nom); }
	private static void va(String bouton) { demande(); clic(c, bouton); attendre("", bouton); }
	private static boolean la(String bouton) { return c.computeOnClient(mc -> Menus.milieu(bouton)) != null; }
	private static void langue(String l) { c.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4); }
	private static void avis(String json) { dire(c, m, message(4, "succes", JsonParser.parseString(json).getAsJsonObject())); }
	private static int[] etat() { return c.computeOnClient(mc -> Obtention.etat()); }
	private static int[] notifs() { return c.computeOnClient(mc -> Notifs.etat()); }
	private static void net() { c.runOnClient(mc -> { Obtention.vider(); Obtention.figer(-1); Notifs.combatEssai(false); Notifs.vider(); }); c.waitTicks(2); }
	private static String gain(String k, int r, String n, String p, int pts) { return "{\"k\":\"" + k + "\",\"r\":" + r + ",\"n\":\"" + n + "\",\"p\":\"" + p + "\",\"pts\":" + pts + "}"; }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.waitTicks(100);
		net(); demande();
		dire(c, m, message(1, "profil", donnees("profil-succes"))); c.waitTicks(8);
		vrai(ouvert(c).equals("profil") && la("succes.0") && la("recompense.3") && la("dernier.3") && la("presque.2"), "la page des succès ne s'ouvre pas");
		photo("1-page");
		c.getInput().setCursorPos(6, 6);
		double[] r = c.computeOnClient(mc -> Menus.milieu("recompense.5"));
		c.getInput().setCursorPos(r[0] * 4, r[1] * 4); c.waitTicks(4); c.takeScreenshot("succes-1b-recompense");
		for (int i = 1; i <= 7; i++) { va("succes." + i); photo("2-categorie-" + i); }
		va("succes.3"); va("famille.tenir"); photo("2-comme-le-croquis");
		va("famille.seigneurs"); photo("3-unique"); va("famille.fond"); photo("3-termine");
		va("succes.5"); vrai(!la("famille.allure"), "sept familles et un indice : la dernière est plus bas");
		for (int i = 0; i < 9; i++) { c.getInput().scroll(-1); c.waitTicks(1); }
		c.waitTicks(3); vrai(la("famille.allure") && !la("famille.poissons"), "la liste ne défile pas"); photo("3-defile");
		va("succes.8"); photo("4-secrets"); va("succes.9"); photo("5-titres");
		demande(); clic(c, "titre.niveau"); attendre("{\"x\":\"niveau\",\"a\":\"titre\",\"m\":\"profil\"}", "choisir un titre");
		c.waitTicks(6); va("titre.succes_600");
		va("succes.10"); photo("6-statistiques");
		va("succes.0"); va("dernier.2"); vrai(la("famille.relever"), "une médaille mène à sa page"); photo("7-depuis-derniers");
		va("succes.0"); va("presque.0"); vrai(!la("presque.0"), "« Tu y es presque » mène à sa page");
		page("exploits"); vrai(la("titre.niveau") && !la("succes.0"), "l'ancienne page a disparu"); photo("8-ancienne-page");
		page("succes-autre"); photo("9-autre"); va("succes.7"); photo("9-autre-communaute"); for (int i = 0; i < 9; i++) { c.getInput().scroll(-1); c.waitTicks(1); } c.waitTicks(3); vrai(la("famille.boss"), "la fête passée manque"); va("famille.boss"); photo("9-autre-fete");
		va("succes.1"); photo("9-autre-tout-fini"); va("succes.8"); photo("9-autre-secrets"); va("succes.9"); demande(); vrai(!la("titre.niveau"), "on peut choisir le titre d'un autre"); photo("9-autre-titres");
		page("ferme"); vrai(!la("succes.0"), "une page fermée s'affiche"); photo("9-ferme");
		page("succes-neuf"); photo("10-neuf"); va("succes.1"); photo("10-neuf-categorie"); va("succes.8"); photo("10-neuf-secrets"); va("succes.9"); photo("10-neuf-titres"); va("succes.0");
		page("succes"); tailles(c, "succes-page", "cacher"); va("succes.3"); tailles(c, "succes-categorie", "cacher"); va("succes.9"); tailles(c, "succes-titres", "cacher"); va("succes.8"); tailles(c, "succes-secrets", "cacher"); va("succes.0");
		langue("en_us"); page("succes-en"); photo("11-en-page");
		for (int i = 1; i <= 7; i++) { va("succes." + i); photo("11-en-categorie-" + i); }
		va("succes.8"); photo("11-en-secrets"); va("succes.9"); photo("11-en-titres"); va("succes.10"); photo("11-en-statistiques"); va("succes.0"); tailles(c, "succes-en", "cacher");
		langue("fr_fr"); page("succes");
		abimees();
		demande(); c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(4); demande();
		jeu();
		obtention();
	}

	/** Une page abîmée est refusée en entier, celle d'avant reste. */
	private static void abimees() {
		int avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject[] l = new JsonObject[8];
		for (int i = 0; i < l.length; i++) l[i] = donnees("profil-succes");
		p(l[0]).addProperty("succes", 2);
		p(l[1]).getAsJsonArray("cats").remove(0);
		famille(l[2]).addProperty("part", 7);
		famille(l[3]).getAsJsonArray("pal").remove(0);
		p(l[4]).getAsJsonArray("recs").get(1).getAsJsonObject().addProperty("m", "Pas Un Nom");
		famille(l[5]).addProperty("n", "x".repeat(300));
		p(l[6]).addProperty("points", -4);
		p(l[7]).add("titres", new JsonObject());
		for (JsonObject o : l) dire(c, m, message(2, "profil", o));
		int fin = c.computeOnClient(mc -> Menus.ignores());
		vrai(fin == avant + l.length && ouvert(c).equals("profil") && la("succes.0"), "une page de succès abîmée est passée : " + (fin - avant) + " sur " + l.length);
	}
	private static JsonObject p(JsonObject o) { return o.getAsJsonObject("p"); }
	private static JsonObject famille(JsonObject o) { return p(o).getAsJsonArray("cats").get(0).getAsJsonObject().getAsJsonArray("l").get(0).getAsJsonObject(); }

	/** Les succès du jeu de base : ni message en haut à droite, ni leur écran. */
	private static void jeu() {
		ordre(m, "advancement grant @a only minecraft:story/mine_stone");
		c.waitTicks(20); c.takeScreenshot("succes-12-jeu-de-base-muet");
		boolean la = c.computeOnClient(mc -> { mc.gui.setScreen(new AdvancementsScreen(mc.getConnection().getAdvancements())); return mc.gui.screen() instanceof AdvancementsScreen; });
		c.waitTicks(5);
		vrai(!la && c.computeOnClient(mc -> mc.gui.screen() == null), "l'écran des succès du jeu de base s'ouvre encore");
		ordre(m, "advancement revoke @a everything");
	}

	private static void obtention() {
		decor();
		net();
		int[] a = etat();
		avis("{\"l\":[" + gain("cuisine", 3, "Cuillère en bois", "Réussir 20 plats différents", 20) + "]}");
		vrai(etat()[2] == 1 && etat()[1] == a[1] + 1 && notifs()[0] == 0, "une médaille d'or ne se montre pas");
		for (double t : new double[] { .1, .3, 1.2, 4.2 }) { c.runOnClient(mc -> Obtention.figer(t)); c.waitTicks(3); c.takeScreenshot("succes-13-or-" + (int) (t * 10)); }
		c.runOnClient(mc -> Obtention.figer(-1)); c.waitTicks(110); vrai(etat()[2] == 0, "l'animation reste à l'écran");
		avis("{\"l\":[" + gain("fond", 4, "Habitué des profondeurs", "Vaincre 150 gardiens de donjon", 40) + "]}"); fige("14-amethyste");
		avis("{\"l\":[{\"k\":\"secret\",\"r\":0,\"n\":\"Un secret inventé\",\"p\":\"Une phrase inventée pour l'essai\",\"pts\":15,\"secret\":true}]}"); fige("15-secret");
		avis("{\"l\":[" + gain("etabli", 3, "Un nom de succès vraiment très long pour voir s'il tient", "Une phrase elle aussi beaucoup trop longue pour tenir sur une seule ligne au milieu de l'écran, même en grand", 20) + "]}");
		c.runOnClient(mc -> Obtention.figer(1.2)); for (int[] t : new int[][] { { 1366, 768, 3 }, { 854, 480, 2 }, { 2560, 1440, 5 } }) { ecran(c, t[0], t[1], t[2]); c.waitTicks(6); c.takeScreenshot("succes-16-long-" + t[0]); } ecran(c, 1920, 1080, 4); c.waitTicks(4); c.takeScreenshot("succes-16-long"); net();
		// bronze et argent : une carte à droite
		avis("{\"l\":[" + gain("portes", 1, "Derrière la porte", "Vaincre un gardien de donjon", 5) + "]}"); avis("{\"l\":[" + gain("relever", 2, "Main tendue", "Relever 10 alliés", 10) + "]}");
		c.waitTicks(20); vrai(etat()[2] == 0 && notifs()[0] == 2, "bronze et argent : deux cartes, pas d'animation : " + notifs()[0]); c.takeScreenshot("succes-17-cartes"); net();
		// en combat, rien ; après, oui
		c.runOnClient(mc -> Notifs.combatEssai(true)); a = etat();
		avis("{\"l\":[" + gain("monstres", 3, "Nuits agitées", "Vaincre 5 000 monstres", 20) + "]}"); avis("{\"l\":[" + gain("tenir", 1, "Sans tomber", "Vaincre un gardien sans mourir", 5) + "]}"); c.waitTicks(30);
		vrai(etat()[0] == 2 && etat()[2] == 0 && etat()[1] == a[1] && notifs()[0] == 0, "une médaille surgit en plein combat");
		c.runOnClient(mc -> Notifs.combatEssai(false)); c.waitTicks(6); vrai(etat()[2] == 1 && etat()[0] == 1, "la médaille n'arrive pas après le combat");
		c.waitTicks(110); vrai(etat()[0] == 0 && notifs()[0] == 1, "la suivante n'arrive pas"); net();
		// plusieurs d'un coup : la plus belle, les autres dans la cloche
		int cloche = notifs()[1];
		avis("{\"l\":[" + gain("especes", 4, "Tout noter", "Trouver 60 espèces", 40) + "," + gain("poissons", 2, "Patience et hameçons", "Faire 250 prises à la pêche", 10) + "," + gain("cuisine", 1, "Cuillère en bois", "Réussir un plat", 5) + "],\"plus\":4}");
		c.waitTicks(4); vrai(etat()[2] == 1 && notifs()[0] == 0 && notifs()[1] == cloche + 3, "le regroupement : " + java.util.Arrays.toString(notifs())); c.waitTicks(110); c.takeScreenshot("succes-18-cloche"); net();
		avis("{\"titre\":\"Tes succès sont arrivés\",\"detail\":\"23 médailles, + 215 points\"}"); c.waitTicks(20); vrai(etat()[2] == 0 && notifs()[0] == 1, "le premier jour : une seule carte"); c.takeScreenshot("succes-19-premier-jour"); net();
		// derrière une fenêtre, elle attend
		dire(c, m, message(1, "profil", donnees("profil-succes"))); c.waitTicks(4);
		avis("{\"l\":[" + gain("cuisine", 3, "Cuillère en bois", "Réussir 20 plats différents", 20) + "]}"); c.waitTicks(10); vrai(etat()[0] == 1 && etat()[2] == 0, "une médaille surgit derrière une fenêtre");
		c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(6); vrai(etat()[2] == 1, "elle n'arrive pas une fois la fenêtre fermée"); net();
		langue("en_us"); avis("{\"l\":[" + gain("cuisine", 3, "Wooden spoon", "Cook 20 different dishes", 20) + "]}"); fige("20-en"); avis("{\"l\":[" + gain("portes", 1, "Behind the door", "Defeat a dungeon guardian", 5) + "]}"); c.waitTicks(20); c.takeScreenshot("succes-20-en-carte"); net(); langue("fr_fr");
		int avant = c.computeOnClient(mc -> Menus.ignores());
		String[] mauvais = { "{}", "{\"l\":[]}", "{\"l\":[{\"k\":\"x\"}]}", "{\"l\":[" + gain("cuisine", 9, "a", "b", 5) + "]}", "{\"titre\":\"\"}", "{\"l\":7}" };
		for (String s : mauvais) avis(s);
		dire(c, m, message(4, "autre", new JsonObject()));
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + mauvais.length + 1 && etat()[0] == 0 && etat()[2] == 0, "une annonce abîmée est passée");
		avis("{\"l\":[" + gain("pas_dessine", 3, "Un succès tout neuf", "Le mod ne connaît pas encore son image", 20) + "]}"); fige("21-image-inconnue");
		demande();
	}
	private static void fige(String nom) { c.runOnClient(mc -> Obtention.figer(1.2)); c.waitTicks(4); c.takeScreenshot("succes-" + nom); net(); }

	/** Un coin d'Elyndra au crépuscule. */
	private static void decor() {
		for (String s : List.of("gamerule minecraft:advance_time false", "gamerule minecraft:send_command_feedback false", "time set 12350", "tp @a 250.5 -60 0.5 90 -5", "forceload add 205 -22 264 22", "fill 212 -61 -20 262 -61 20 minecraft:grass_block", "fill 212 -61 -1 256 -61 2 minecraft:dirt_path", "tp @a 250.5 -60 0.5 90 -5",
			"item replace entity @a hotbar.1 with minecraft:paper[item_model=\"elyndra:epee_bleue\"]", "place feature minecraft:cherry 236 -60 10", "place feature minecraft:cherry 232 -60 -10", "place feature minecraft:cherry 220 -60 9", "place feature minecraft:cherry 218 -60 -8")) ordre(m, s);
		byte[] q = Captures.uneQuete(true);
		m.getServer().runOnServer(s -> s.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(q))));
		c.waitTicks(80);
	}
}
