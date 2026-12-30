package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Les cosmétiques sur le personnage du profil : portés, essayés, enlevés, sur soi et sur un autre ; à côté, les mêmes posés dans le monde comme le fait le serveur. */
final class EssaiCosmetiques {
	private EssaiCosmetiques() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static JsonObject garde(String tete, String dos, String taille) {
		JsonObject d = donnees("profil-garde"), p = d.getAsJsonObject("p");
		String[] l = { tete, dos, taille, "" };
		JsonArray a = p.getAsJsonArray("places");
		for (int i = 0; i < 4; i++) { a.get(i).getAsJsonObject().remove("id"); if (!l[i].isEmpty()) a.get(i).getAsJsonObject().addProperty("id", l[i]); }
		for (JsonElement x : p.getAsJsonArray("l")) { JsonObject o = x.getAsJsonObject(); o.remove("la"); for (String s : l) if (o.get("id").getAsString().equals(s)) o.addProperty("la", true); }
		return d;
	}
	private static JsonObject perso(String nom, String... l) {
		JsonObject d = donnees(nom);
		JsonArray a = new JsonArray();
		for (String s : l) a.add(s);
		d.getAsJsonObject("p").add("porte", a);
		return d;
	}
	private static void maj(JsonObject d) { dire(c, m, message(2, "profil", d)); c.waitTicks(4); }
	private static void souris(double x, double y) { c.getInput().setCursorPos(x, y); c.waitTicks(14); }
	private static void photo(String nom) { souris(1100, 330); c.takeScreenshot("cosmo-" + nom); }
	private static void mannequin(double x, int yaw, String tete, String... porte) {
		StringBuilder s = new StringBuilder();
		for (String q : porte) s.append(s.isEmpty() ? "" : ",").append("{id:\"minecraft:armor_stand\",Marker:1b,Invisible:1b,NoGravity:1b,Rotation:[").append(yaw).append("f,0f],equipment:{head:{id:\"minecraft:paper\",components:{\"minecraft:item_model\":\"elyndra:porte/").append(q).append("\"}}}}");
		ordre(m, "summon minecraft:mannequin " + x + " -60 5.5 {NoGravity:1b,immovable:1b,hide_description:1b,Rotation:[" + yaw + "f,0f],equipment:{head:{id:\"minecraft:paper\",components:{\"minecraft:item_model\":\"elyndra:cos_" + tete + "\"}}},Passengers:[" + s + "]}");
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.waitTicks(130);
		// dans le monde, posés comme par le serveur : la référence
		mannequin(-1.2, 180, "bois_renne", "ailes_givre_g", "ailes_givre_d", "bouee_donut");
		mannequin(2.2, 30, "bois_renne", "hotte_cadeaux", "bouee_donut");
		c.waitTicks(20);
		c.takeScreenshot("cosmo-0-monde");
		ordre(monde, "kill @e[type=minecraft:mannequin]"); ordre(monde, "kill @e[type=minecraft:armor_stand]");
		dire(c, m, message(1, "profil", garde("bois_renne", "ailes_givre", "bouee_donut"))); c.waitTicks(8);
		photo("1-les-trois");
		maj(garde("", "", "bouee_donut")); photo("2-bouee");
		maj(garde("bois_renne", "", "")); photo("3-tete");
		maj(garde("", "ailes_givre", "")); photo("4-ailes"); souris(300, 1000); c.takeScreenshot("cosmo-5-ailes-souris-a-gauche");
		maj(garde("", "", "")); photo("6-rien"); demande();
		clic(c, "tenue.bouee_donut"); attendre("", "essayer ne demande rien"); photo("7-apercu-bouee");
		clic(c, "tenue.hotte_cadeaux"); photo("8-apercu-hotte");
		clic(c, "tenue.baleine"); attendre("", "essayer ce qu'on n'a pas ne demande rien"); photo("9-apercu-baleine-pas-a-soi");
		clic(c, "tenue.baleine"); photo("10-apercu-fini");
		clic(c, "tenue.bouee_donut"); clic(c, "porter"); attendre("{\"x\":\"bouee_donut\",\"v\":\"1\",\"a\":\"porter\",\"m\":\"profil\"}", "porter");
		maj(garde("", "", "bouee_donut")); clic(c, "tenue.chapeau_paille"); photo("11-portee-et-autre-choix");
		clic(c, "tenue.bouee_donut"); clic(c, "porter"); attendre("{\"x\":\"bouee_donut\",\"v\":\"0\",\"a\":\"porter\",\"m\":\"profil\"}", "enlever"); c.takeScreenshot("cosmo-12-enlevee-tout-de-suite");
		maj(garde("", "", "")); photo("13-enlevee");
		// on le tourne à la souris
		maj(garde("bois_renne", "hotte_cadeaux", "bouee_donut"));
		double[] q = c.computeOnClient(mc -> Menus.milieu("corps"));
		c.getInput().setCursorPos(q[0] * 4, q[1] * 4); c.waitTicks(2); c.getInput().holdMouse(0); c.waitTicks(2); c.getInput().setCursorPos(q[0] * 4 + 60, q[1] * 4); c.waitTicks(3); c.getInput().setCursorPos(q[0] * 4 + 120, q[1] * 4); c.waitTicks(3); c.getInput().releaseMouse(0); photo("14-tourne");
		// un casque dessous ; puis l'onglet Personnage
		ordre(monde, "item replace entity @a armor.head with netherite_helmet"); ordre(monde, "item replace entity @a armor.chest with diamond_chestplate"); c.waitTicks(6); photo("15-avec-casque");
		dire(c, m, message(0, "profil", new JsonObject())); c.waitTicks(3);
		dire(c, m, message(1, "profil", perso("profil-perso", "bois_renne", "ailes_givre", "bouee_donut"))); c.waitTicks(8); photo("16-personnage");
		maj(perso("profil-perso", "baleine", "", "bouee_donut")); photo("17-personnage-baleine");
		maj(perso("profil-perso", "", "", "")); photo("18-personnage-sans");
		maj(perso("profil-autre", "bois_renne", "ailes_givre", "bouee_donut")); photo("19-un-absent");
		maj(donnees("profil-autre")); c.waitTicks(2); photo("20-serveur-plus-ancien-rien-ne-change");
		int avant = c.computeOnClient(mc -> Menus.ignores());
		maj(perso("profil-autre", "bois_renne")); maj(perso("profil-autre", "x".repeat(90), "", ""));
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + 2, "un message abîmé est passé");
		maj(perso("profil-autre", "inconnu", "../../x", "A b")); photo("21-inconnus");
		maj(garde("bois_renne", "ailes_givre", "bouee_donut")); tailles(c, "cosmo-garde", "porter");
		maj(perso("profil-perso", "bois_renne", "ailes_givre", "bouee_donut")); tailles(c, "cosmo-perso", "cacher");
		dire(c, m, message(0, "profil", new JsonObject())); demande();
	}
}
