package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;
import static fr.elyndra.test.EssaiMenus.tailles;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.Ambiance;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ParticleStatus;

/** Les ambiances des boutiques, leurs monnaies, leurs limites et leurs recharges. Des marchands inventés pour l'essai. */
final class EssaiAmbiances {
	private EssaiAmbiances() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	private static JsonObject article(int i, String nom, String objet, double prix, String plus) {
		JsonObject o = JsonParser.parseString("{" + plus + "}").getAsJsonObject(), v = new JsonObject();
		String[] m = objet.split("\\|");
		v.addProperty("t", "minecraft:" + m[0]);
		if (m.length > 1) v.addProperty("m", "elyndra:" + m[1]);
		o.addProperty("nom", nom); o.add("v", v); o.addProperty("i", i); o.addProperty("prix", prix);
		return o;
	}
	private static JsonObject boutique(String style, String qui, String plus, JsonObject... l) {
		JsonObject d = JsonParser.parseString("{" + plus + "}").getAsJsonObject();
		d.addProperty("jeton", 7); d.addProperty("qui", qui); d.addProperty("bourse", 12480); d.addProperty("style", style); d.addProperty("onglet", "acheter");
		JsonArray a = new JsonArray();
		for (JsonObject o : l) a.add(o);
		d.add("achats", a);
		return d;
	}
	private static void ouvrir(JsonObject d) { dire(ctx, monde, message(1, "marchand", d)); ctx.waitTicks(20); demande(); vrai(ouvert(ctx).equals("marchand"), "la boutique ne s'ouvre pas"); }
	private static void achete(JsonObject d, String dit) {
		JsonObject s = d.deepCopy(), f = new JsonObject();
		s.remove("onglet");
		f.addProperty("quoi", "achete"); f.addProperty("n", 1); f.addProperty("total", 0); f.addProperty("nom", ""); f.addProperty("dit", dit);
		s.addProperty("jeton", 8); s.add("fait", f);
		dire(ctx, monde, message(2, "marchand", s));
	}
	private static void photos(String nom, JsonObject d, String dit) {
		FILM.put(nom, new Object[] { d, dit });
		ouvrir(d);
		clic(ctx, "achat.1");
		demande();
		ctx.waitTicks(8);
		ctx.takeScreenshot("amb-" + nom + "-1");
		achete(d, dit);
		ctx.takeScreenshot("amb-" + nom + "-2");
		ctx.waitTicks(6);
		ctx.takeScreenshot("amb-" + nom + "-3");
	}

	private static final java.util.Map<String, Object[]> FILM = new java.util.LinkedHashMap<>();
	private static int image;
	/** Deux secondes de chaque boutique, la souris qui passe, puis un achat. */
	private static void film() {
		for (var e : FILM.entrySet()) {
			JsonObject d = (JsonObject) e.getValue()[0];
			long t = 1_000_000;
			ctx.runOnClient(mc -> Ambiance.montre = 1_000_000 - 4000);
			dire(ctx, monde, message(1, "marchand", d)); ctx.waitTicks(16); clic(ctx, "achat.1"); demande();
			for (int i = 0; i < 84; i++) {
				long q = t + i * 33L;
				ctx.runOnClient(mc -> Ambiance.montre = q);
				if (i < 34) ctx.getInput().setCursorPos(560 + i * 22, 420 + 90 * Math.sin(i / 7.0));
				if (i == 36) { achete(d, (String) e.getValue()[1]); }
				ctx.takeScreenshot(String.format("film%04d", image++));
			}
		}
		ctx.runOnClient(mc -> Ambiance.montre = -1);
	}

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		ordre(monde, "clear @a");
		String marques = "\"monnaie\":{\"quoi\":\"marque\",\"un\":\"Marque\",\"plusieurs\":\"Marques\"},\"avoir\":940", insignes = "\"monnaie\":{\"quoi\":\"insigne\",\"un\":\"insigne\",\"plusieurs\":\"insignes\"},\"avoir\":23";
		String cle = "\"seul\":true,\"sur\":true,\"contenu\":true,\"notes\":";
		JsonObject cles = boutique("cles", "Les clés de Séraphine", marques + ",\"parole\":\"Choisis une clé.\"",
			article(0, "Clé Basique", "paper|cle_basique", 60, cle + "[\"Vivres, épices et minerais\",\"Matériaux pour rebâtir\",\"Des Marques à chaque ouverture\"]"),
			article(1, "Clé à Familiers", "paper|cle_geles", 150, cle + "[\"Un familier à chaque ouverture\",\"Déjà à toi ? Il laisse des Marques\"]"),
			article(2, "Clé à Cosmétiques", "paper|cle_cosmetiques", 300, cle + "[\"Des tenues à porter\"]"), article(3, "Clé à Montures", "paper|cle_prestige", 1200, cle + "[\"Des montures, jamais deux fois la même\"]"),
			article(4, "Clé à Familiers offerte", "paper|cle_geles", 0, "\"seul\":true,\"attente\":7500000"), article(5, "Clé Diamant", "paper|cle_diamant", 0, "\"seul\":true,\"contenu\":true,\"non\":\"Se gagne en quête\""));
		photos("cles", cles, "Clé coulée !");
		// acheter demande deux clics, et un double clic n'achète rien
		ouvrir(cles); clic(ctx, "achat.1"); demande(); ctx.waitTicks(12); clic(ctx, "principal"); attendre("", "le premier clic redemande"); ctx.takeScreenshot("amb-cles-4-sur"); ctx.waitTicks(12); clic(ctx, "principal");
		attendre("{\"m\":\"marchand\",\"a\":\"acheter\",\"j\":\"7\",\"i\":\"1\",\"n\":\"1\"}", "le second achète");
		ouvrir(cles); clic(ctx, "achat.1"); ctx.waitTicks(12); clic(ctx, "contenu"); attendre("{\"m\":\"marchand\",\"a\":\"contenu\",\"j\":\"7\",\"i\":\"1\"}", "voir dedans");
		ouvrir(cles); clic(ctx, "achat.3"); ctx.waitTicks(12); clic(ctx, "principal"); ctx.waitTicks(12); clic(ctx, "principal"); attendre("", "pas assez de Marques"); ctx.takeScreenshot("amb-cles-5-cher");
		clic(ctx, "achat.4"); ctx.waitTicks(12); clic(ctx, "principal"); attendre("", "la gratuite n'est pas prête"); ctx.takeScreenshot("amb-cles-6-attente");
		clic(ctx, "achat.5"); ctx.waitTicks(12); clic(ctx, "principal"); attendre("", "celle-là ne s'achète pas");
		tailles(ctx, "amb-cles", "principal");
		String lot = "\"seul\":true,\"sur\":true,\"reste\":";
		photos("ombre", boutique("ombre", "Marchand de nuit", "\"parole\":\"« Ni reçu, ni garantie. »\"", article(0, "Perles de l'Ender", "ender_pearl", 180, lot + "2,\"lot\":4"), article(1, "Miroir du voyageur", "spyglass", 340, lot + "1"), article(2, "Poudre à canon", "gunpowder", 90, lot + "3,\"lot\":16"), article(3, "Boussole muette", "compass", 260, lot + "0"), article(4, "Livre sans titre", "writable_book", 120, lot + "2"), article(5, "Fiole trouble", "honey_bottle", 75, lot + "4,\"lot\":2")), "Tope là !");
		JsonObject h = boutique("hotte", "Hotte du colporteur", "\"part\":312000,\"parole\":\"« Fais vite, je repars ! »\"", article(0, "Pommes de pin", "sweet_berries", 4, "\"reste\":16"), article(1, "Miel des collines", "honey_bottle", 12, "\"reste\":8"), article(2, "Ficelle", "string", 3, "\"reste\":32"), article(3, "Lanterne", "lantern", 18, "\"reste\":0"), article(4, "Bois de renne", "paper|cos_ic_bois_renne", 4500, "\"seul\":true,\"sur\":true,\"notes\":[\"Pièce unique de ce passage\"]"));
		photos("hotte", h, "2 x Miel des collines, c'est à toi");
		ouvrir(h); clic(ctx, "achat.1"); clic(ctx, "max"); ctx.waitTicks(12); clic(ctx, "principal"); attendre("{\"m\":\"marchand\",\"a\":\"acheter\",\"j\":\"7\",\"i\":\"1\",\"n\":\"8\"}", "pas plus que la limite");
		photos("veille", boutique("veille", "Intendance de la Veille", insignes + ",\"retour\":\"Les missions\"", article(0, "Éclats d'affinage", "amethyst_shard", 4, lot + "3"), article(1, "Clé Basique", "paper|cle_basique", 8, lot + "2"), article(2, "Bourse de 1 000 pièces", "gold_ingot", 12, lot + "1"), article(3, "Savoir du veilleur", "experience_bottle", 30, lot + "1")), "Clé Basique, c'est à toi");
		photos("aurore", boutique("aurore", "Comptoir de l'Aurore", insignes, article(0, "Pierres d'affinage", "echo_shard", 3, lot + "4,\"pieces\":200,\"lot\":2"), article(1, "Cristal du chasseur", "prismarine_crystals", 15, lot + "1,\"pieces\":1500"), article(2, "Cristal au hasard", "amethyst_cluster", 9, lot + "2,\"pieces\":99000")), "Cristal du chasseur, c'est à toi");
		photos("portail", boutique("portail", "Marchand Mystérieux", "\"parole\":\"« Il se souvient de ceux qui l'ont perdu. »\"", article(0, "Portail ancien", "ender_eye", 2500, "\"seul\":true,\"sur\":true,\"notes\":[\"Le portail : 500 pièces\",\"La dimension : 2 000 pièces, une seule fois\"]"), article(1, "Portail des braises", "fire_charge", 9000, "\"seul\":true,\"sur\":true,\"notes\":[\"Le portail : 1 000 pièces\",\"La dimension : 8 000 pièces, une seule fois\"]"), article(2, "???", "gray_dye", 0, "\"seul\":true,\"non\":\"Cette porte-là dort\"")), "Prends-en soin.");
		photos("golem", boutique("golem", "Golem de pierre", "\"verbe\":\"Recevoir\"", article(0, "Pierre", "stone", 0, "\"seul\":true,\"lot\":64"), article(1, "Bûches de chêne", "oak_log", 25, "\"seul\":true,\"lot\":32"), article(2, "Terre", "dirt", 0, "\"seul\":true,\"lot\":64,\"attente\":272000")), "Tiens.");
		photos("trempe", boutique("trempe", "Trempe des Oubliés", "\"verbe\":\"Tremper\",\"monnaie\":{\"quoi\":\"coeur\",\"un\":\"Cœur\",\"plusieurs\":\"Cœurs\"},\"avoir\":1", article(0, "Épée en diamant", "diamond_sword", 1, "\"seul\":true,\"sur\":true,\"notes\":[\"Remise à neuf, elle ne s'usera plus jamais.\"]"), article(1, "Plastron en netherite", "netherite_chestplate", 1, "\"seul\":true,\"sur\":true,\"notes\":[\"Remise à neuf, elle ne s'usera plus jamais.\"]"), article(2, "Pioche en diamant", "diamond_pickaxe", 1, "\"seul\":true,\"sur\":true")), "Il ne s'usera plus jamais.");
		for (String[] s : new String[][] { { "eau", "Chat Noir Pêcheur", "fishing_rod" }, { "insectes", "Barnabé Vrillette", "leather" }, { "forge", "L'armurier", "iron_chestplate" }, { "elfe", "La fleuriste", "pink_petals" }, { "potions", "L'apothicaire", "potion" }, { "taverne", "La taverne", "bread" }, { "meubles", "L'ébéniste", "oak_stairs" } })
			photos(s[0], boutique(s[0], s[1], "", article(0, "Article d'essai", s[2], 40, ""), article(1, "Un autre article", s[2], 120, ""), article(2, "Un article plus cher", s[2], 90000, "")), "C'est à toi");
		// « Particules : minimales » : plus rien ne bouge, tout marche
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.MINIMAL));
		photos("calme", cles, "Clé coulée !");
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.ALL));
		if ("menu-ambiances".equals(System.getenv("ELYNDRA_ESSAI_VOTES"))) { FILM.keySet().retainAll(java.util.List.of("cles", "ombre", "hotte", "veille", "aurore", "portail", "golem", "trempe")); film(); }
		// abîmé : refusé en entier
		for (String x : new String[] { "\"monnaie\":{\"quoi\":\"or\",\"un\":\"a\",\"plusieurs\":\"b\"}", "\"part\":-4", "\"avoir\":-1" }) { int avant = ctx.computeOnClient(mc -> Menus.ignores()); dire(ctx, monde, message(1, "marchand", boutique("cles", "Abîmé", x, article(0, "a", "stone", 1, "")))); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1, "message abîmé passé : " + x); }
		ouvrir(boutique("inconnue", "Sans ambiance", "", article(0, "Pierre", "stone", 1, ""), article(1, "Terre", "dirt", 1, "")));
		demande();
	}
}
