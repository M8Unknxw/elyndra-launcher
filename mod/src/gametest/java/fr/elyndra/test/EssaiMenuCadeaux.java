package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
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
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Envoyer un cadeau : depuis un ami, depuis le courrier, choisir, poser, écrire, confirmer, reprendre ; refuser un cadeau reçu. Données prises sur un vrai Paper. */
final class EssaiMenuCadeaux {
	private EssaiMenuCadeaux() {}
	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(4);
	}
	private static void mot(ClientGameTestContext ctx, TestSingleplayerContext monde, String menu, String t, boolean bien) { JsonObject o = new JsonObject(); o.addProperty("t", t); o.addProperty("bien", bien); dire(ctx, monde, message(3, menu, o)); }
	private static JsonObject pose(int s, int n) { JsonObject o = new JsonObject(); o.addProperty("s", s); o.addProperty("n", n); return o; }
	/** La même page, avec un autre jeton : le serveur a répondu. */
	private static JsonObject suite(ClientGameTestContext ctx, TestSingleplayerContext monde, JsonObject d, int jeton) { d.addProperty("jeton", jeton); dire(ctx, monde, message(2, "cadeau", d)); ctx.waitTicks(10); return d; }
	private static String action(String x, int j, String action) { return "{" + (x.isEmpty() ? "" : x + ",") + "\"j\":\"" + j + "\",\"m\":\"cadeau\",\"a\":\"" + action + "\"}"; }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		for (String x : new String[] { "hotbar.0 with diamond_sword[enchantments={sharpness:3}]", "hotbar.1 with bread 12", "hotbar.2 with golden_apple 3", "hotbar.8 with written_book", "inventory.0 with diamond 30", "inventory.4 with oak_log 64", "inventory.11 with tripwire_hook 2", "inventory.17 with emerald 7" }) ordre(monde, "item replace entity @a " + x);
		ctx.waitTicks(260);                                                                              // les progrès du jeu quittent l'écran
		demande();
		// depuis la ligne d'un ami
		JsonObject amis = donnees("amis"); amis.addProperty("onglet", 0);
		dire(ctx, monde, message(1, "amis", amis)); clic(ctx, "ami.Maelis"); vrai(!la(ctx, "cadeau.Maelis"), "« Offrir » sans que le serveur sache le faire");
		JsonObject oui = new JsonObject(); oui.addProperty("cadeaux", true); dire(ctx, monde, message(2, "amis", oui)); ctx.takeScreenshot("cadeaux-0-ami");
		clic(ctx, "cadeau.Maelis"); vrai(demande().contains("\"a\":\"cadeau\""), "offrir depuis la fiche d'un ami");

		// la lettre reçue : elle se refuse, en deux temps
		JsonObject don = donnees("courrier-don"); for (var x : don.getAsJsonArray("lettres")) { JsonObject o = x.getAsJsonObject(); o.addProperty("date", System.currentTimeMillis() + o.get("date").getAsLong()); }
		dire(ctx, monde, message(1, "courrier", don)); ctx.waitTicks(20); demande(); ctx.takeScreenshot("cadeaux-1-lettre");
		clic(ctx, "effacer"); attendre("", "refuser demande d'abord"); ctx.takeScreenshot("cadeaux-1-refuser"); ctx.waitTicks(10);
		clic(ctx, "effacer"); attendre("{\"i\":\"21\",\"j\":\"3\",\"m\":\"courrier\",\"a\":\"refuser\"}", "refuser");
		don.addProperty("jeton", 4); dire(ctx, monde, message(2, "courrier", don)); ctx.waitTicks(5);
		clic(ctx, "offrir"); attendre("{\"j\":\"4\",\"m\":\"courrier\",\"a\":\"offrir\"}", "le bouton du courrier");

		// à qui
		JsonObject d = donnees("cadeau"); d.addProperty("jeton", 1);
		JsonArray l = d.getAsJsonArray("amis");
		String u = l.get(0).getAsJsonObject().get("u").getAsString(), nom = l.get(0).getAsJsonObject().get("n").getAsString(), jeune = l.get(2).getAsJsonObject().get("n").getAsString();
		dire(ctx, monde, message(1, "cadeau", d)); ctx.waitTicks(20); demande();
		vrai(ouvert(ctx).equals("cadeau"), "la fenêtre des cadeaux ne s'ouvre pas"); ctx.takeScreenshot("cadeaux-2-pourqui");
		clic(ctx, "ami." + jeune); attendre("", "une amitié trop jeune ne part pas"); ctx.takeScreenshot("cadeaux-2-jeune");
		EssaiMenus.tailles(ctx, "cadeaux-amis", "sac.0"); demande();
		clic(ctx, "ami." + nom); attendre(action("\"u\":\"" + u + "\"", 1, "ami"), "choisir un ami");
		d.addProperty("ami", u); suite(ctx, monde, d, 2); ctx.takeScreenshot("cadeaux-3-vide");
		clic(ctx, "envoyer"); attendre("", "rien à envoyer, rien ne part");

		// quoi
		clic(ctx, "sac.9"); attendre(action("\"s\":\"9\",\"n\":\"30\"", 2, "poser"), "toute la pile");
		d.getAsJsonArray("pose").add(pose(9, 30)); suite(ctx, monde, d, 3);
		survol(ctx, "sac.1"); ctx.getInput().scroll(1); ctx.waitTicks(3); attendre(action("\"s\":\"1\",\"n\":\"1\"", 3, "poser"), "un seul, à la molette");
		d.getAsJsonArray("pose").add(pose(1, 4)); d.getAsJsonArray("pose").add(pose(0, 1)); suite(ctx, monde, d, 4);
		clic(ctx, "sac.20"); attendre("", "un objet lié ne part pas"); clic(ctx, "sac.26"); attendre("", "le cadeau est plein"); ctx.takeScreenshot("cadeaux-3-plein"); ctx.waitTicks(75);
		survol(ctx, "sac.0"); ctx.takeScreenshot("cadeaux-3-bulle");

		// un mot : les lettres ne ferment rien, soixante au plus
		clic(ctx, "mot"); ctx.getInput().typeChars("Pour ton épée. Prends soin de toi !"); touche(ctx, GLFW.GLFW_KEY_E); vrai(ouvert(ctx).equals("cadeau"), "une lettre a fermé la fenêtre"); ctx.takeScreenshot("cadeaux-4-pret");
		EssaiMenus.tailles(ctx, "cadeaux", "envoyer"); demande();
		ctx.getInput().typeChars(" et encore beaucoup de mots en trop, bien trop pour un petit mot"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); vrai(ouvert(ctx).equals("cadeau"), "échap quitte d'abord le mot"); ctx.takeScreenshot("cadeaux-4-long");
		clic(ctx, "envoyer"); attendre("", "envoyer demande d'abord"); ctx.takeScreenshot("cadeaux-4-certain"); ctx.waitTicks(12); clic(ctx, "envoyer");
		String parti = demande(); vrai(parti.contains("\"a\":\"envoyer\"") && parti.contains("\"j\":\"4\"") && parti.contains("Pour ton épée. Prends soin de toi ! et encore beaucoup de mo\""), "le départ : " + parti);
		clic(ctx, "envoyer"); attendre("", "la réponse n'est pas là : rien de plus ne part");

		// c'est parti ; reprendre
		JsonObject f = donnees("cadeau"); f.addProperty("reste", 1); f.addProperty("parti", true); f.add("route", donnees("cadeau-route").get("route")); suite(ctx, monde, f, 5); ctx.takeScreenshot("cadeaux-5-parti");
		clic(ctx, "reprendre.0"); attendre("", "reprendre demande d'abord"); ctx.takeScreenshot("cadeaux-5-reprendre"); ctx.waitTicks(12); clic(ctx, "reprendre.0"); attendre(action("\"i\":\"0\"", 5, "reprendre"), "reprendre");
		f.remove("parti"); suite(ctx, monde, f, 6); mot(ctx, monde, "cadeau", "Il t'attend dans ton courrier.", true); clic(ctx, "courrier"); vrai(demande().contains("\"a\":\"courrier\""), "aller au courrier");

		// une longue liste, beaucoup en route
		JsonObject g = donnees("cadeau"); for (int i = 0; i < 40; i++) { JsonObject a = new JsonObject(); a.addProperty("u", new java.util.UUID(7, i).toString()); a.addProperty("n", "Un_Pseudo_Long" + (10 + i)); if (i % 3 == 0) a.addProperty("dans", 6); g.getAsJsonArray("amis").add(a); }
		JsonArray r = donnees("cadeau-route").getAsJsonArray("route"); for (int i = 2; i < 7; i++) { JsonObject v = r.get(i % 2).getAsJsonObject().deepCopy(); v.addProperty("i", i); r.add(v); } g.add("route", r); suite(ctx, monde, g, 7);
		survol(ctx, "ami." + nom); for (int i = 0; i < 60; i++) ctx.getInput().scroll(-1); survol(ctx, "reprendre.0"); for (int i = 0; i < 9; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(4); vrai(la(ctx, "ami.Un_Pseudo_Long49") && la(ctx, "reprendre.6") && !la(ctx, "reprendre.0"), "les listes ne défilent pas"); ctx.takeScreenshot("cadeaux-6-longues");

		// abîmés : rien ne change
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a1 = g.deepCopy(); a1.getAsJsonArray("amis").get(0).getAsJsonObject().addProperty("u", "x"); JsonObject a2 = g.deepCopy(); a2.getAsJsonArray("pose").add(pose(36, 1)); JsonObject a3 = g.deepCopy(); a3.addProperty("max", 99);
		for (JsonObject x : new JsonObject[] { a1, a2, a3 }) dire(ctx, monde, message(2, "cadeau", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3 && la(ctx, "ami.Un_Pseudo_Long49"), "un cadeau abîmé est passé");

		// six objets, en anglais ; fermé ; personne
		d.addProperty("max", 6); langue(ctx, "en_us"); suite(ctx, monde, d, 8); ctx.takeScreenshot("cadeaux-7-anglais"); suite(ctx, monde, f, 9); ctx.takeScreenshot("cadeaux-7-anglais-route"); langue(ctx, "fr_fr");
		JsonObject z = donnees("cadeau"); z.addProperty("ferme", "Tu as envoyé tous tes cadeaux du jour. Reviens demain !"); suite(ctx, monde, z, 10); clic(ctx, "sac.1"); attendre("", "fermé : rien ne part"); ctx.takeScreenshot("cadeaux-7-ferme");
		z.remove("ferme"); z.add("amis", new JsonArray()); suite(ctx, monde, z, 11); ctx.takeScreenshot("cadeaux-7-personne"); demande();
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); attendre("{\"m\":\"cadeau\",\"a\":\"fermer\"}", "fermer le dit au serveur");
		ordre(monde, "clear @a");
	}
	private static void langue(ClientGameTestContext ctx, String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(6); }
}
