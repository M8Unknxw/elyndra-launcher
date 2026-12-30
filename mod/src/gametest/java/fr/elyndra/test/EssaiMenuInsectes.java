package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.elyndra.client.Bulles;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Les insectes : le rayon du profil à la place de l'encyclopédie, et la boutique de Barnabé, de l'un à l'autre, avec de vraies données d'un vrai Paper. */
final class EssaiMenuInsectes {
	private EssaiMenuInsectes() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static void ouvrir(String menu, String nom) { dire(c, m, message(1, menu, donnees("insectes-" + nom))); c.waitTicks(10); demande(); vrai(ouvert(c).equals(menu), nom + " ne s'ouvre pas"); }
	private static void photo(String nom) { c.getInput().setCursorPos(6, 6); c.waitTicks(4); c.takeScreenshot("insectes-" + nom); }
	private static boolean la(String zone) { return c.computeOnClient(mc -> Menus.milieu(zone)) != null; }
	private static void carte(String d, String nom, String photo) {
		JsonArray l = donnees("insectes-" + d).getAsJsonObject("p").getAsJsonArray("cartes");
		for (int i = 0; i < l.size(); i++) if (l.get(i).getAsJsonObject().get("m").getAsString().endsWith("_" + nom)) { clic(c, "carte." + i); c.waitTicks(12); photo(photo); return; }
		throw new AssertionError(nom);
	}
	private static void part(String action, String d, String suite) { attendre("{\"m\":\"marchand\",\"a\":\"" + action + "\",\"j\":\"" + donnees("insectes-" + d).get("jeton").getAsInt() + "\"" + suite + "}", action); }
	private static int num(String d, String liste, String nom) {
		for (var x : donnees("insectes-" + d).getAsJsonArray(liste)) if (x.getAsJsonObject().get("nom").getAsString().equals(nom)) return x.getAsJsonObject().get("i").getAsInt();
		throw new AssertionError(nom);
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		Captures.ordre(monde, "clear @a");
		c.waitTicks(100);
		ouvrir("profil", "rien"); photo("1-rien-attrape"); vrai(!la("retour"), "par /insectes, pas de bouton de retour"); carte("rien", "machaon", "1-ombre"); clic(c, "carte.15"); c.waitTicks(8); photo("1-mythique");
		ouvrir("profil", "profil"); photo("2-profil");
		for (String s : new String[] { "morpho_bleu", "rhinoceros", "flambe", "mante", "grillon", "coccinelle", "lucane", "grand_paon", "libellule" }) carte("profil", s, "3-" + s);
		JsonObject mot = new JsonObject(); mot.addProperty("t", "Tu es trop loin."); mot.addProperty("bien", false);
		c.waitTicks(5); demande(); clic(c, "retour"); attendre("{\"m\":\"profil\",\"a\":\"retour\"}", "revenir à la boutique"); dire(c, m, message(3, "profil", mot)); photo("4-trop-loin");
		carte("profil", "rhinoceros", "4-long"); tailles(c, "insectes-profil", "retour");

		ouvrir("marchand", "vendre"); photo("5-vendre"); vrai(la("onglet.acheter") && la("collection"), "deux onglets, et le lien vers la collection");
		clic(c, "vente." + num("vendre", "ventes", "Lucane d'Or")); photo("6-mythique"); clic(c, "vente." + num("vendre", "ventes", "Citron")); clic(c, "max"); photo("6-citrons"); demande();
		clic(c, "principal"); part("vendre", "vendre", ",\"i\":\"" + num("vendre", "ventes", "Citron") + "\",\"n\":\"70\""); tailles(c, "insectes-vendre", "principal");
		ouvrir("marchand", "vendre"); clic(c, "tout"); attendre("", "tout vendre demande d'abord"); photo("7-tout"); c.waitTicks(14); clic(c, "tout"); part("toutvendre", "vendre", "");
		dire(c, m, message(2, "marchand", donnees("insectes-vendu"))); photo("8-vendu");
		ouvrir("marchand", "vendre"); c.waitTicks(10); clic(c, "collection"); part("collection", "vendre", "");
		ouvrir("marchand", "filets"); photo("9-filets"); clic(c, "achat.1"); photo("9-aventurier"); clic(c, "plus"); clic(c, "principal"); part("acheter", "filets", ",\"i\":\"1\",\"n\":\"2\"");
		double[] z = c.computeOnClient(mc -> Menus.milieu("achat.2")); double k = c.computeOnClient(mc -> (double) mc.getWindow().getGuiScale()); c.getInput().setCursorPos(z[0] * k, z[1] * k); c.waitTicks(4); c.takeScreenshot("insectes-9-bulle"); vrai(Bulles.dit().contains("mythique"), "la bulle d'un filet : " + Bulles.dit());
		c.waitTicks(10); clic(c, "onglet.vendre"); photo("10-rien-a-vendre"); attendre("", "changer d'onglet ne demande rien");
		ouvrir("marchand", "achete"); photo("11-achete");

		c.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4);
		ouvrir("profil", "anglais"); carte("anglais", "flambe", "20-anglais"); carte("anglais", "rhinoceros", "20-anglais-long"); ouvrir("marchand", "anglais-vendre"); photo("21-anglais-vendre"); clic(c, "vente." + num("anglais-vendre", "ventes", "Golden Stag Beetle")); photo("21-anglais-mythique"); demande();
		c.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4);
		dire(c, m, message(0, "marchand", new JsonObject())); vrai(ouvert(c).isEmpty(), "le serveur ne ferme pas la boutique"); demande();
	}
}
