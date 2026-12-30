package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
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
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** La Forge (trois artisans, trois onglets) et le Maître des glyphes, avec de vraies données d'un vrai Paper. */
final class EssaiMenuForge {
	private EssaiMenuForge() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	private static void ouvrir(String menu, JsonObject d) { dire(ctx, monde, message(1, menu, d)); ctx.waitTicks(6); demande(); }
	private static void maj(String menu, JsonObject d) { d.remove("onglet"); dire(ctx, monde, message(2, menu, d)); ctx.waitTicks(6); }
	private static void photo(String n) { ctx.waitTicks(3); ctx.takeScreenshot(n); }
	private static void part(String action, JsonObject d, String suite) { attendre("{\"m\":\"forge\",\"a\":\"" + action + "\",\"j\":\"" + d.get("jeton").getAsInt() + "\"" + suite + "}", action); }
	private static boolean la(String zone) { return ctx.computeOnClient(mc -> Menus.milieu(zone)) != null; }
	private static JsonObject piece(JsonObject d, int i) { for (var x : d.getAsJsonArray("pieces")) if (x.getAsJsonObject().get("i").getAsInt() == i) return x.getAsJsonObject(); throw new AssertionError("pièce " + i); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c;
		monde = m;
		ameliorer();
		sertir();
		reparer();
		enchanteur();
		anglais();
	}

	private static void ameliorer() {
		JsonObject d = donnees("forge-choisir"), rate = donnees("forge-rate"), reussi = donnees("forge-reussi"), bonus = donnees("forge-bonus"), mahaut = donnees("forge-mahaut");
		ouvrir("forge", d);
		vrai(ouvert(ctx).equals("forge"), "la forge ne s'ouvre pas");
		photo("forge-1-choisir");
		vrai(!la("principal"), "aucune pièce choisie, rien à payer");
		clic(ctx, "piece.1"); attendre("", "choisir ne demande rien"); photo("forge-2-ameliorer");
		tailles(ctx, "forge", "principal");
		clic(ctx, "piece.2"); photo("forge-4-pas-encore"); clic(ctx, "principal"); attendre("", "pas assez servi, rien ne part");
		clic(ctx, "piece.3"); photo("forge-4-chez-mahaut"); clic(ctx, "principal"); attendre("", "+9 chez Ambroise, rien ne part");
		clic(ctx, "piece.4"); photo("forge-5-manque"); clic(ctx, "principal"); attendre("", "pas de pierres, rien ne part");
		JsonObject sur = d.deepCopy(); piece(sur, 0).addProperty("chance", 100);
		maj("forge", sur); clic(ctx, "piece.0"); photo("forge-2-sure");
		clic(ctx, "piece.1"); maj("forge", bonus); photo("forge-2-avec-essais");
		clic(ctx, "principal"); part("ameliorer", bonus, ",\"x\":\"1\"");
		clic(ctx, "principal"); attendre("", "en attendant la réponse, un autre clic ne part pas");
		maj("forge", rate); photo("forge-3-rate");
		tailles(ctx, "forge-rate", "principal");
		JsonObject encore = rate.deepCopy(); encore.addProperty("pierres", 9); encore.addProperty("bourse", 9000); piece(encore, 1).addProperty("etat", 0);
		maj("forge", encore); clic(ctx, "principal"); attendre("", "un double clic ne paie pas deux fois"); photo("forge-3-rate-reessayer"); ctx.waitTicks(20); clic(ctx, "principal"); part("ameliorer", encore, ",\"x\":\"1\"");
		maj("forge", reussi); photo("forge-3-reussi"); clic(ctx, "principal"); attendre("", "après une réussite, le bouton ne paie rien"); photo("forge-3-apres");
		JsonObject mot = new JsonObject(); mot.addProperty("t", "La pièce doit avoir servi jusqu'au niveau 14 (elle est niveau 13)."); mot.addProperty("bien", false);
		clic(ctx, "piece.1"); dire(ctx, monde, message(3, "forge", mot)); photo("forge-5-mot");
		ouvrir("forge", mahaut); clic(ctx, "piece.1"); photo("forge-7-mahaut"); clic(ctx, "principal"); part("ameliorer", mahaut, ",\"x\":\"1\"");
		clic(ctx, "piece.0"); photo("forge-7-dabord-ambroise");
		clic(ctx, "piece.3"); photo("forge-7-mahaut-14");
		clic(ctx, "onglet.reparer"); photo("forge-8-chez-ferreol"); clic(ctx, "onglet.sertir"); photo("forge-8-chez-ambroise"); vrai(!la("principal"), "un métier de l'autre artisan garde son bouton"); demande();
	}

	private static void sertir() {
		JsonObject d = donnees("forge-choisir"), s = donnees("forge-sertie");
		ouvrir("forge", d);
		clic(ctx, "onglet.sertir"); photo("sertir-1-choisir");
		clic(ctx, "piece.1"); photo("sertir-2-piece"); clic(ctx, "cristal.rage"); photo("sertir-3-cristal");
		clic(ctx, "principal"); part("sertir", d, ",\"x\":\"1\",\"c\":\"rage\"");
		maj("forge", s); photo("sertir-4-deja"); clic(ctx, "principal"); attendre("", "déjà serti, rien ne part");
		clic(ctx, "cristal.chasse"); photo("sertir-5-aucun"); clic(ctx, "principal"); attendre("", "aucun cristal, rien ne part");
		clic(ctx, "cristal.seve"); photo("sertir-6-remplacer"); clic(ctx, "principal"); attendre("", "remplacer demande d'abord"); photo("sertir-7-certain");
		tailles(ctx, "sertir", "garder");
		clic(ctx, "garder"); vrai(!la("garder"), "garder n'annule pas"); clic(ctx, "principal"); clic(ctx, "principal"); part("sertir", s, ",\"x\":\"1\",\"c\":\"seve\"");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); attendre("{\"m\":\"forge\",\"a\":\"fermer\"}", "fermer le dit au serveur");
	}

	private static void reparer() {
		JsonObject d = donnees("forge-reparer");
		ouvrir("forge", d);
		clic(ctx, "usee.38"); photo("forge-6-reparer");
		tailles(ctx, "reparer", "principal");
		clic(ctx, "principal"); part("reparer", d, ",\"s\":\"38\"");
		maj("forge", d); ctx.waitTicks(5); clic(ctx, "tout"); part("toutreparer", d, "");
		JsonObject peu = d.deepCopy(); JsonObject r = peu.getAsJsonObject("reparer"); r.getAsJsonArray("matieres").get(0).getAsJsonObject().addProperty("a", 2);
		for (var x : r.getAsJsonArray("pieces")) { JsonObject o = x.getAsJsonObject(); if (o.get("s").getAsInt() == 38) o.addProperty("apres", 248); }
		JsonArray l = r.getAsJsonArray("pieces"); for (int i = 0; i < 5; i++) { JsonObject o = l.get(i).getAsJsonObject().deepCopy(); o.addProperty("s", 10 + i); l.add(o); }
		maj("forge", peu); photo("forge-6-un-peu"); ctx.getInput().scroll(-3); ctx.waitTicks(3); photo("forge-6-defile");
		JsonObject vide = d.deepCopy(); vide.getAsJsonObject("reparer").add("pieces", new JsonArray());
		maj("forge", vide); photo("forge-6-rien"); vrai(!la("principal"), "rien à réparer, rien à payer");
		clic(ctx, "onglet.ameliorer"); photo("forge-8-chez-qui"); clic(ctx, "croix"); demande(); vrai(ouvert(ctx).isEmpty(), "la croix ne ferme pas");
	}

	private static void dit(String action, JsonObject d, String suite) { attendre("{\"m\":\"enchanteur\",\"a\":\"" + action + "\",\"j\":\"" + d.get("jeton").getAsInt() + "\"" + suite + "}", action); }
	private static void enchanteur() {
		JsonObject d = donnees("enchanteur");
		ouvrir("enchanteur", d);
		vrai(ouvert(ctx).equals("enchanteur"), "Séverin ne s'ouvre pas");
		photo("enchanteur-1-choisir");
		clic(ctx, "ench.minecraft:sharpness"); attendre("", "choisir ne demande rien"); photo("enchanteur-2-confirmer");
		tailles(ctx, "enchanteur", "principal");
		clic(ctx, "effacer"); attendre("", "effacer demande d'abord"); photo("enchanteur-4-effacer"); ctx.waitTicks(12); clic(ctx, "effacer"); dit("effacer", d, ",\"s\":\"0\",\"e\":\"minecraft:sharpness\"");
		maj("enchanteur", d); ctx.waitTicks(5); clic(ctx, "principal"); dit("eveiller", d, ",\"s\":\"0\",\"e\":\"minecraft:sharpness\"");
		maj("enchanteur", d); clic(ctx, "ench.minecraft:smite"); photo("enchanteur-5-conflit"); clic(ctx, "principal"); attendre("", "en conflit, rien ne part");
		clic(ctx, "ench.minecraft:fire_aspect"); photo("enchanteur-5-nouveau");
		clic(ctx, "livre.5"); photo("enchanteur-6-livre"); clic(ctx, "principal"); dit("lire", d, ",\"s\":\"0\",\"l\":\"5\"");
		JsonObject peu = d.deepCopy(); peu.addProperty("poussieres", 1);
		maj("enchanteur", peu); clic(ctx, "ench.minecraft:sharpness"); photo("enchanteur-3-pas-assez"); clic(ctx, "principal"); attendre("", "pas assez de poussière, rien ne part");
		clic(ctx, "piece.38"); photo("enchanteur-7-plastron");
		JsonObject vide = d.deepCopy(); vide.add("pieces", new JsonArray());
		maj("enchanteur", vide); photo("enchanteur-8-vide");
		dire(ctx, monde, message(0, "enchanteur", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas Séverin"); demande();
	}

	/** Les mots anglais sont plus longs par endroits : rien ne doit déborder. */
	private static void anglais() {
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		ecran(ctx, 1920, 1080, 4);
		ouvrir("forge", donnees("forge-bonus")); clic(ctx, "piece.1"); photo("en-forge"); clic(ctx, "onglet.sertir"); clic(ctx, "cristal.rage"); photo("en-sertir");
		clic(ctx, "onglet.ameliorer"); maj("forge", donnees("forge-rate")); photo("en-rate");
		ouvrir("enchanteur", donnees("enchanteur")); clic(ctx, "ench.minecraft:sharpness"); photo("en-enchanteur");
		dire(ctx, monde, message(0, "enchanteur", new JsonObject()));
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		demande();
	}
}
