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

/** Les glyphes de sort de la baguette chez Séverin, avec de vraies données d'un vrai Paper. */
final class EssaiMenuGlyphes {
	private EssaiMenuGlyphes() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	private static void maj(JsonObject d) { dire(ctx, monde, message(2, "enchanteur", d)); ctx.waitTicks(6); demande(); }
	private static void photo(String n) { ctx.waitTicks(3); ctx.takeScreenshot(n); }
	private static void pose(JsonObject d, int place, String g) { attendre("{\"m\":\"enchanteur\",\"a\":\"glyphe\",\"i\":\"" + place + "\",\"g\":\"" + g + "\",\"j\":\"" + d.get("jeton").getAsInt() + "\"}", "poser " + g); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		JsonObject neuf = donnees("glyphes-neuf"), deux = donnees("glyphes-deux"), dort = donnees("glyphes-dort");
		demande();
		dire(ctx, monde, message(1, "enchanteur", neuf)); ctx.waitTicks(6); demande();
		vrai(ouvert(ctx).equals("enchanteur"), "Séverin ne s'ouvre pas");
		photo("glyphes-1-ouvrir");
		clic(ctx, "place.2"); attendre("", "un emplacement fermé ne demande rien");
		clic(ctx, "glyphe.souffle"); attendre("", "choisir ne demande rien"); photo("glyphes-2-souffle");
		tailles(ctx, "glyphes", "principal");
		clic(ctx, "principal"); pose(neuf, 0, "souffle");
		clic(ctx, "principal"); attendre("", "en attendant la réponse, un autre clic ne part pas");
		maj(deux); JsonObject mot = new JsonObject(); mot.addProperty("t", "Le glyphe est posé."); mot.addProperty("bien", true); dire(ctx, monde, message(3, "enchanteur", mot)); photo("glyphes-3-pose");
		ctx.waitTicks(30); clic(ctx, "principal"); attendre("", "déjà posé, rien ne part");
		clic(ctx, "place.1"); clic(ctx, "glyphe.portee"); ctx.waitTicks(80); photo("glyphes-4-remplacer"); clic(ctx, "principal"); pose(deux, 1, "portee");
		JsonObject peu = deux.deepCopy(); peu.addProperty("poussieres", 0); maj(peu); photo("glyphes-5-poussiere"); ctx.waitTicks(30); clic(ctx, "principal"); attendre("", "pas de poussière, rien ne part");
		peu = deux.deepCopy(); peu.addProperty("bourse", 12); maj(peu); photo("glyphes-5-pieces"); clic(ctx, "principal"); attendre("", "pas assez de pièces, rien ne part");
		maj(dort); clic(ctx, "place.1"); clic(ctx, "glyphe.soif"); photo("glyphes-6-autre-voie");
		JsonObject bas = dort.deepCopy();                                     // un Druide de niveau 12 : son glyphe ne sert pas encore
		JsonObject g = bas.getAsJsonObject("baguette").getAsJsonArray("glyphes").get(3).getAsJsonObject();
		g.addProperty("id", "racine"); g.addProperty("nom", "Glyphe de Racine"); g.addProperty("texte", "Tes racines tiennent 30 % plus longtemps."); g.addProperty("mesure", "Racines"); g.addProperty("voie", 4); g.addProperty("utile", 25); g.add("ex", new JsonArray()); g.getAsJsonObject("v").addProperty("m", "elyndra:glyphe_racine");
		maj(bas); clic(ctx, "glyphe.racine"); photo("glyphes-7-trop-tot"); clic(ctx, "principal"); attendre("", "trop tôt, rien ne part");
		JsonObject soin = dort.deepCopy();
		g = soin.getAsJsonObject("baguette").getAsJsonArray("glyphes").get(3).getAsJsonObject();
		g.addProperty("id", "echo"); g.addProperty("nom", "Glyphe d'Écho"); g.addProperty("texte", "Tes soins visés rendent aussi 40 % à un allié proche."); g.addProperty("mesure", "Soin de l'allié proche"); g.addProperty("voie", 3); g.getAsJsonObject("v").addProperty("m", "elyndra:glyphe_echo");
		JsonArray e = new JsonArray(), un = new JsonArray(); un.add("Lueur apaisante"); un.add("0 ❤"); un.add("4,4 ❤"); e.add(un); g.add("ex", e);
		maj(soin); clic(ctx, "place.1"); clic(ctx, "glyphe.echo"); photo("glyphes-8-echo");
		clic(ctx, "piece.0"); photo("glyphes-9-epee"); ctx.getInput().pressKey(GLFW.GLFW_KEY_UP); ctx.waitTicks(3); vrai(ctx.computeOnClient(mc -> Menus.milieu("glyphe.souffle")) != null, "la flèche ne revient pas à la baguette");
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject faux = deux.deepCopy(); faux.getAsJsonObject("baguette").getAsJsonArray("places").remove(0); dire(ctx, monde, message(2, "enchanteur", faux));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1 && ouvert(ctx).equals("enchanteur"), "une baguette abîmée est passée");
		JsonObject sans = deux.deepCopy(); sans.remove("baguette"); maj(sans); vrai(ctx.computeOnClient(mc -> Menus.milieu("piece.baguette")) == null, "la baguette partie reste affichée");
		dire(ctx, monde, message(0, "enchanteur", new JsonObject())); demande();
		dire(ctx, monde, message(1, "grimoire", donnees("glyphes-grimoire"))); ctx.waitTicks(6); clic(ctx, "sort.boule_de_feu"); photo("glyphes-10-grimoire"); dire(ctx, monde, message(0, "grimoire", new JsonObject()));
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		ecran(ctx, 1920, 1080, 4);
		dire(ctx, monde, message(1, "enchanteur", deux)); ctx.waitTicks(6); photo("glyphes-en-1"); clic(ctx, "glyphe.portee"); photo("glyphes-en-2");
		dire(ctx, monde, message(0, "enchanteur", new JsonObject()));
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		demande();
		EssaiBulles.glyphes(ctx, monde);
	}
}
