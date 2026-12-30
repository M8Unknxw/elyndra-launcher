package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Le menu des compagnons, avec des données prises sur un vrai Paper. */
final class EssaiMenuCompagnons {
	private EssaiMenuCompagnons() {}

	private static JsonObject trouver(JsonObject d, String liste, String id) {
		for (JsonElement x : d.getAsJsonArray(liste)) if (x.getAsJsonObject().has("id") && x.getAsJsonObject().get("id").getAsString().equals(id)) return x.getAsJsonObject();
		throw new AssertionError(id);
	}
	private static boolean la(ClientGameTestContext ctx, String zone) { return ctx.computeOnClient(mc -> Menus.milieu(zone) != null); }
	private static void dehors(JsonObject d, String famille, int n) { JsonObject r = trouver(d, "montures", famille).getAsJsonArray("siennes").get(0).getAsJsonObject(); if (n == 0) r.remove("dehors"); else r.addProperty("dehors", n); }

	static void essayer(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		JsonObject tout = donnees("compagnons"), rien = tout.deepCopy();
		trouver(rien, "familiers", "chat_sorcier").remove("dehors");
		dire(ctx, monde, message(1, "compagnons", rien)); ctx.waitTicks(20);
		vrai(ouvert(ctx).equals("compagnons"), "les compagnons ne s'ouvrent pas");
		ctx.takeScreenshot("compagnons-5-monture-dehors");
		clic(ctx, "case.grand_ara"); attendre("", "choisir ne demande rien"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-1-montures");
		clic(ctx, "principal"); attendre("{\"x\":\"grand_ara\",\"m\":\"compagnons\",\"a\":\"apparaitre\"}", "faire apparaître l'ara");
		clic(ctx, "ranger.monture"); attendre("{\"m\":\"compagnons\",\"a\":\"ranger\"}", "ranger le renne");
		clic(ctx, "case.cheval"); clic(ctx, "robe.suivante"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-6-robes");
		clic(ctx, "principal"); attendre("{\"x\":\"cheval_black_white\",\"m\":\"compagnons\",\"a\":\"apparaitre\"}", "la deuxième robe");
		clic(ctx, "case.balai_givre"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-7-balai");
		clic(ctx, "case.chameau"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-8-pas-a-moi"); clic(ctx, "principal"); attendre("", "pas à moi : rien ne part");
		String secret = null;
		JsonArray m = rien.getAsJsonArray("montures");
		for (int i = 0; i < m.size(); i++) if (!m.get(i).getAsJsonObject().has("id")) secret = "case.?" + i;
		clic(ctx, secret); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-9-secret"); clic(ctx, "principal"); attendre("", "un secret : rien ne part");
		clic(ctx, "miens"); vrai(!la(ctx, "case.chameau") && la(ctx, "case.grand_ara"), "« les miens » ne filtre pas"); clic(ctx, "rarete.3"); vrai(!la(ctx, "case.grand_ara") && la(ctx, "case.balai_givre"), "la rareté ne filtre pas");
		ctx.takeScreenshot("compagnons-10-filtres"); clic(ctx, "rarete.3"); clic(ctx, "miens");
		// les familiers
		clic(ctx, "onglet.familiers"); clic(ctx, "case.chat_sorcier"); ctx.waitTicks(6); ctx.takeScreenshot("compagnons-2-familiers");
		clic(ctx, "principal"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"sortir\"}", "sortir le chat");
		clic(ctx, "nourrir"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"nourrir\"}", "nourrir le chat");
		dire(ctx, monde, message(2, "compagnons", tout));
		JsonObject mot = new JsonObject(); mot.addProperty("t", "Chat Sorcier arrive"); mot.addProperty("bien", true);
		dire(ctx, monde, message(3, "compagnons", mot)); ctx.takeScreenshot("compagnons-3-dehors");
		clic(ctx, "principal"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"rentrer\"}", "ranger le chat");
		clic(ctx, "case.courge"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-4-pas-encore");
		clic(ctx, "ranger.familier"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"rentrer\"}", "ranger depuis le bandeau");
		for (String s : new String[] { "vachette", "chat_grenouille", "slime_plante" }) { clic(ctx, "case." + s); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-11-" + s); }
		JsonObject ko = rien.deepCopy(); trouver(ko, "familiers", "girolle").addProperty("repos", 151); dehors(ko, "renne_noel", 0); dehors(ko, "coursier", 2);
		dire(ctx, monde, message(2, "compagnons", ko)); clic(ctx, "case.girolle"); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-12-repos"); clic(ctx, "principal"); attendre("", "il se repose : rien ne part");
		mot.addProperty("t", "Pas assez de place devant toi"); mot.addProperty("bien", false);
		dire(ctx, monde, message(3, "compagnons", mot)); clic(ctx, "dehors.monture"); dire(ctx, monde, message(3, "compagnons", mot)); ctx.takeScreenshot("compagnons-13-oeuf");
		clic(ctx, "principal"); attendre("{\"x\":\"coursier\",\"m\":\"compagnons\",\"a\":\"apparaitre\"}", "son œuf est dans le sac : elle vient");
		// clavier et molette, plus de cases que de place
		JsonObject plein = tout.deepCopy();
		for (int i = 0; i < 20; i++) { JsonObject o = new JsonObject(); o.addProperty("r", i % 6); plein.getAsJsonArray("montures").add(o); }
		dire(ctx, monde, message(2, "compagnons", plein)); ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN); ctx.waitTicks(2); ctx.getInput().scroll(-1); ctx.waitTicks(2); ctx.getInput().scroll(-1); ctx.waitTicks(4); ctx.takeScreenshot("compagnons-14-defile");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_TAB); ctx.waitTicks(2); demande();
		dire(ctx, monde, message(2, "compagnons", tout));
		EssaiMenus.tailles(ctx, "compagnons", "principal");
		// un message abîmé ne change rien
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a = tout.deepCopy(), b = tout.deepCopy(), c = tout.deepCopy();
		trouver(a, "familiers", "girolle").addProperty("r", 9); trouver(b, "montures", "coursier").addProperty("image", "Elyndra:§x"); trouver(c, "montures", "coursier").addProperty("siennes", 3);
		for (JsonObject x : new JsonObject[] { a, b, c }) dire(ctx, monde, message(2, "compagnons", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3 && ouvert(ctx).equals("compagnons"), "un message abîmé est passé");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		attendre("{\"m\":\"compagnons\",\"a\":\"fermer\"}", "fermer le dit au serveur");
	}
}
