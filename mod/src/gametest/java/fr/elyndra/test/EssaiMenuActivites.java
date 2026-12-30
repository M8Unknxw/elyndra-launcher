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
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Activités : missions, donjons, événements, et la recherche de groupe de bout en bout. Données prises sur un vrai Paper. */
final class EssaiMenuActivites {
	private EssaiMenuActivites() {}

	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
	}
	private static void ailleurs(ClientGameTestContext ctx) { ctx.getInput().setCursorPos(4, 4); ctx.waitTicks(3); }
	private static void mot(ClientGameTestContext ctx, TestSingleplayerContext monde, String t, boolean bien) { JsonObject o = new JsonObject(); o.addProperty("t", t); o.addProperty("bien", bien); dire(ctx, monde, message(3, "activites", o)); }
	private static JsonObject qui(JsonObject d, String liste, String nom) { for (var x : d.getAsJsonObject("recherche").getAsJsonArray(liste)) if (x.getAsJsonObject().get("n").getAsString().equals(nom)) return x.getAsJsonObject(); throw new AssertionError(nom); }
	private static String voulu(JsonObject d, String liste, String nom, String action) { return "{\"u\":\"" + qui(d, liste, nom).get("u").getAsString() + "\",\"m\":\"activites\",\"a\":\"" + action + "\"}"; }
	/** Une partie seule, comme le serveur les renvoie. */
	private static JsonObject partie(JsonObject d, String nom) { JsonObject o = new JsonObject(); o.add("t", d.get("t")); o.add(nom, d.get(nom)); return o; }
	private static JsonObject json(String s) { return JsonParser.parseString(s).getAsJsonObject(); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		// Iris garde I et K pour lui : on les libère, sans toucher à ce que le joueur a choisi
		ctx.runOnClient(mc -> {
			var a = new net.minecraft.client.KeyMapping("iris.keybind.shaderPackSelection", com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_I, net.minecraft.client.KeyMapping.Category.MISC);
			var b = new net.minecraft.client.KeyMapping("iris.keybind.toggleShaders", com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM, org.lwjgl.glfw.GLFW.GLFW_KEY_K, net.minecraft.client.KeyMapping.Category.MISC);
			b.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_F9));
			vrai(ElyndraClient.libererTouches(mc) == 1 && a.isUnbound() && !b.isUnbound(), "la touche I d'Iris reste prise, ou son autre touche est perdue");
			vrai(ElyndraClient.libererTouches(mc) == 0, "libérer deux fois");
			b.setKey(b.getDefaultKey()); vrai(ElyndraClient.libererTouches(mc) == 1 && b.isUnbound(), "la touche K d'Iris reste prise");
		});
		demande();
		JsonObject d = donnees("activites"), chef = donnees("activites-demandes");
		d.addProperty("onglet", 0);
		dire(ctx, monde, message(1, "activites", d)); ailleurs(ctx); ctx.waitTicks(20);
		vrai(ouvert(ctx).equals("activites"), "le menu Activités ne s'ouvre pas");
		ctx.takeScreenshot("activites-1-faire");
		survol(ctx, "donjon.nid"); ctx.takeScreenshot("activites-1-survol");
		clic(ctx, "donjon.nid"); attendre("", "le Nid se fait seul : rien ne part"); vrai(la(ctx, "donjon.nid"), "le Nid ne mène pas à la recherche");
		clic(ctx, "veille"); attendre("{\"m\":\"activites\",\"a\":\"veille\"}", "l'intendance");
		vrai(!la(ctx, "changer.1"), "plus d'échange aujourd'hui, mais le bouton est là");

		// échanger : tout de suite si rien n'est fait, sinon on demande d'abord
		JsonObject m = d.deepCopy(); m.getAsJsonObject("missions").addProperty("echange", 1); m.getAsJsonObject("missions").getAsJsonArray("jour").get(2).getAsJsonObject().addProperty("f", 21);
		dire(ctx, monde, message(2, "activites", partie(m, "missions")));
		vrai(!la(ctx, "changer.0"), "une mission finie ne s'échange pas");
		clic(ctx, "changer.1"); attendre("{\"i\":\"1\",\"m\":\"activites\",\"a\":\"changer\"}", "échanger la deuxième");
		clic(ctx, "changer.2"); attendre("", "commencée : on demande d'abord"); ailleurs(ctx); ctx.takeScreenshot("activites-1-echanger");
		clic(ctx, "non"); attendre("", "non"); clic(ctx, "changer.2"); clic(ctx, "oui"); attendre("{\"i\":\"2\",\"m\":\"activites\",\"a\":\"changer\"}", "échanger quand même");
		mot(ctx, monde, "Nouvelle mission.", true); ctx.takeScreenshot("activites-1-mot");
		EssaiMenus.tailles(ctx, "activites", "veille");
		ctx.waitTicks(70);

		// trouver un groupe
		clic(ctx, "onglet.1"); attendre("", "changer d'onglet ne demande rien"); ailleurs(ctx); ctx.takeScreenshot("activites-2-groupe");
		clic(ctx, "chercher"); attendre("", "sans donjon choisi, rien ne part"); ctx.waitTicks(70);
		clic(ctx, "pour.caveau"); clic(ctx, "mot.3"); attendre("", "choisir ne demande rien"); ailleurs(ctx); ctx.takeScreenshot("activites-2-choisi");
		vrai(la(ctx, "demander.Selene") && !la(ctx, "demander.Lunaria"), "la liste ne suit pas le donjon choisi");
		clic(ctx, "chercher"); attendre("{\"d\":\"caveau\",\"mot\":\"3\",\"m\":\"activites\",\"a\":\"chercher\"}", "se mettre en recherche");
		clic(ctx, "demander.Selene"); attendre(voulu(d, "l", "Selene", "demander"), "inviter Selene");
		JsonObject r = d.deepCopy(), rr = r.getAsJsonObject("recherche"); qui(r, "l", "Selene").addProperty("envoye", true); qui(r, "l", "Isild").addProperty("taille", 3);
		rr.add("moi", json("{\"d\":\"caveau\",\"mot\":3,\"fin\":" + (d.get("t").getAsLong() + 14 * 60000) + "}"));
		dire(ctx, monde, message(2, "activites", partie(r, "recherche"))); mot(ctx, monde, "Demande envoyée.", true); ailleurs(ctx); ctx.takeScreenshot("activites-2-en-recherche");
		clic(ctx, "demander.Selene"); attendre("", "déjà envoyée, rien ne part");
		clic(ctx, "demander.Isild"); attendre(voulu(d, "l", "Isild", "demander"), "rejoindre le groupe d'Isild");
		clic(ctx, "arreter"); attendre("{\"m\":\"activites\",\"a\":\"arreter\"}", "arrêter");
		ctx.waitTicks(70);

		// chef d'un groupe, deux demandes
		chef.addProperty("onglet", 1);
		dire(ctx, monde, message(1, "activites", chef)); clic(ctx, "pour."); vrai(!la(ctx, "demander.Maelis"), "celle qui attend une réponse est deux fois dans la liste"); ailleurs(ctx); ctx.takeScreenshot("activites-3-demandes"); demande();
		clic(ctx, "accepter.Maelis"); attendre(voulu(chef, "demandes", "Maelis", "accepter"), "accepter Maelis");
		clic(ctx, "refuser.Oriane"); attendre(voulu(chef, "demandes", "Oriane", "refuser"), "refuser Oriane");
		EssaiMenus.tailles(ctx, "activites-groupe", "arreter");
		// une longue liste défile ; pas le chef ; groupe plein ; plus personne
		JsonObject g = chef.deepCopy(), gr = g.getAsJsonObject("recherche"); gr.remove("moi"); gr.add("demandes", new JsonArray()); JsonArray l = gr.getAsJsonArray("l");
		for (int i = 0; i < 20; i++) { JsonObject j = l.get(i % 2).getAsJsonObject().deepCopy(); j.addProperty("u", new java.util.UUID(9, i).toString()); j.addProperty("n", "Un_Pseudo_Long" + (10 + i)); j.addProperty("mot", i % 6); j.addProperty("taille", 1 + i % 5); l.add(j); }
		dire(ctx, monde, message(2, "activites", partie(g, "recherche"))); survol(ctx, "demander.Maelis"); ctx.takeScreenshot("activites-3-longue");
		for (int i = 0; i < 40; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(4); ctx.takeScreenshot("activites-3-longue-bas"); vrai(la(ctx, "demander.Un_Pseudo_Long29") && !la(ctx, "demander.Maelis"), "la liste ne défile pas");
		clic(ctx, "demander.Un_Pseudo_Long29"); attendre("", "déjà en groupe : on ne rejoint pas un autre groupe");
		gr.addProperty("droit", false); gr.add("l", new JsonArray());
		dire(ctx, monde, message(2, "activites", partie(g, "recherche"))); ailleurs(ctx); ctx.waitTicks(70); ctx.takeScreenshot("activites-3-pas-chef"); vrai(!la(ctx, "chercher"), "chercher sans être le chef");
		demande();

		// tout début : rien n'est connu ; puis tout à la fois
		JsonObject debut = json("{\"t\":" + d.get("t") + ",\"onglet\":0,\"missions\":{},\"donjons\":{\"l\":[],\"inconnus\":7},\"monde\":[],\"recherche\":{\"taille\":1,\"places\":5,\"droit\":true,\"demandes\":[],\"l\":[]}}");
		dire(ctx, monde, message(1, "activites", debut)); ailleurs(ctx); ctx.takeScreenshot("activites-4-debut");
		clic(ctx, "onglet.1"); ailleurs(ctx); ctx.takeScreenshot("activites-4-debut-groupe");
		JsonObject plein = d.deepCopy(); JsonArray w = plein.getAsJsonArray("monde"); w.add(json("{\"k\":\"attaque\"}")); w.add(json("{\"k\":\"votes\"}"));
		plein.getAsJsonObject("donjons").addProperty("inconnus", 2);
		for (var x : plein.getAsJsonObject("missions").getAsJsonArray("jour")) x.getAsJsonObject().add("f", x.getAsJsonObject().get("b"));
		JsonArray dl = plein.getAsJsonObject("donjons").getAsJsonArray("l"); dl.get(5).getAsJsonObject().addProperty("etat", 3); dl.get(4).getAsJsonObject().addProperty("etat", 4);
		dire(ctx, monde, message(1, "activites", plein)); ailleurs(ctx); ctx.takeScreenshot("activites-4-plein");

		// en anglais
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		ctx.takeScreenshot("activites-5-anglais"); clic(ctx, "donjon.enfer"); ailleurs(ctx); ctx.takeScreenshot("activites-5-anglais-groupe");
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });

		// une partie abîmée ne change rien
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject x1 = partie(d.deepCopy(), "recherche"); x1.getAsJsonObject("recherche").getAsJsonArray("l").get(0).getAsJsonObject().addProperty("u", "zut");
		JsonObject x2 = partie(d.deepCopy(), "donjons"); x2.getAsJsonObject("donjons").getAsJsonArray("l").get(0).getAsJsonObject().addProperty("etat", 9);
		JsonObject x3 = partie(d.deepCopy(), "missions"); x3.remove("t");
		for (JsonObject x : new JsonObject[] { x1, x2, x3 }) dire(ctx, monde, message(2, "activites", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3 && la(ctx, "pour.enfer"), "une partie abîmée est passée");
		demande();
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); attendre("{\"m\":\"activites\",\"a\":\"fermer\"}", "fermer le dit au serveur");

		// l'accès discret : le serveur d'essai a une commande « activites », les deux boutons apparaissent
		monde.getServer().runOnServer(q -> {
			q.getCommands().getDispatcher().register(net.minecraft.commands.Commands.literal("activites").executes(c -> { recu = "activites"; return 1; }).then(net.minecraft.commands.Commands.literal("groupe").executes(c -> { recu = "activites groupe"; return 1; })));
			q.getPlayerList().getPlayers().forEach(p -> q.getCommands().sendCommands(p));
		});
		ctx.waitTicks(10);
		JsonObject vide = donnees("amis-vide"), amis = donnees("amis"); vide.addProperty("onglet", 2); amis.addProperty("onglet", 2);
		dire(ctx, monde, message(1, "amis", vide)); ailleurs(ctx); ctx.waitTicks(20); ctx.takeScreenshot("activites-6-acces-solo");
		clic(ctx, "trouver"); ctx.waitTicks(5); vrai("activites groupe".equals(recu), "« Trouver un groupe » ne demande rien : " + recu);
		dire(ctx, monde, message(1, "amis", amis)); ailleurs(ctx); ctx.waitTicks(10); ctx.takeScreenshot("activites-6-acces-groupe");
		dire(ctx, monde, message(1, "profil", donnees("profil-quetes"))); ailleurs(ctx); ctx.waitTicks(20); ctx.takeScreenshot("activites-6-acces-profil");
		clic(ctx, "activites"); ctx.waitTicks(5); vrai("activites".equals(recu), "« Tout voir » ne demande rien : " + recu);
		ctx.runOnClient(mc -> mc.gui.setScreen(null)); ctx.waitTicks(4); demande();
	}
	private static volatile String recu = "";
}
