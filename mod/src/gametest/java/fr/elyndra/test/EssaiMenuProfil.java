package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.*;

import com.google.gson.JsonObject;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Le profil : ses onglets, ce qu'il demande, le profil d'un autre, une page qu'il garde pour lui, et des messages abîmés. */
final class EssaiMenuProfil {
	private EssaiMenuProfil() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static void maj(String nom) { dire(c, m, message(2, "profil", donnees("profil-" + nom))); c.waitTicks(4); }
	private static void photo(String nom) { c.getInput().setCursorPos(6, 6); c.waitTicks(3); c.takeScreenshot("profil-" + nom); }
	/** Clique, et vérifie la seule demande partie. */
	private static void fait(String bouton, String voulu) { c.waitTicks(5); demande(); clic(c, bouton); attendre(voulu.isEmpty() ? "" : "{" + voulu + ",\"m\":\"profil\"}", bouton); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		for (String s : new String[] { "item replace entity @a armor.head with netherite_helmet", "item replace entity @a armor.chest with diamond_chestplate", "item replace entity @a armor.feet with golden_boots", "item replace entity @a weapon.mainhand with diamond_sword" }) Captures.ordre(monde, s);
		c.waitTicks(130);                                                                      // les annonces du jeu s'en vont
		demande();
		dire(c, m, message(1, "profil", donnees("profil-perso"))); c.waitTicks(8);
		vrai(ouvert(c).equals("profil"), "le profil ne s'ouvre pas");
		photo("1-personnage");
		fait("info.temps", "\"x\":\"temps\",\"v\":\"1\",\"a\":\"info\"");
		fait("info.arrivee", "\"x\":\"arrivee\",\"v\":\"0\",\"a\":\"info\"");
		fait("cacher", "\"x\":\"equipement\",\"v\":\"1\",\"a\":\"cacher\"");
		fait("devise", ""); for (int i = 0; i < 44; i++) c.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); c.getInput().typeChars("Une devise un peu longue, pour voir si les lignes tiennent dans la case"); photo("2-devise");
		fait("devise.ok", "\"x\":\"Une devise un peu longue, pour voir si les lignes tiennent dans la case\",\"a\":\"devise\"");
		fait("onglet.perso", "");
		fait("onglet.quetes", "\"x\":\"quetes\",\"a\":\"onglet\""); maj("quetes"); photo("3-quetes");
		fait("quete.1", ""); photo("4-quete-choisie");
		fait("suivre", "\"x\":\"pierre_terre\",\"a\":\"quete\""); fait("quete.0", ""); fait("suivre", "");
		c.getInput().scroll(-1); c.waitTicks(1); c.getInput().scroll(-1); photo("5-quetes-plus-bas"); fait("finies", ""); photo("6-finies");
		fait("onglet.exploits", "\"x\":\"exploits\",\"a\":\"onglet\""); maj("exploits"); photo("7-exploits");
		fait("titre.niveau", "\"x\":\"niveau\",\"a\":\"titre\""); fait("titre.eveil", "");
		fait("onglet.collection", "\"x\":\"collection\",\"a\":\"onglet\""); maj("familiers"); photo("8-familiers");
		fait("carte.9", ""); photo("9-familier-pas-trouve"); fait("carte.45", ""); photo("10-mystere");
		fait("rayon.3", "\"x\":\"collection\",\"r\":\"3\",\"a\":\"onglet\""); maj("poissons"); photo("11-poissons");
		maj("montures"); photo("12-montures"); maj("cuisine"); fait("carte.4", ""); photo("13-cuisine"); fait("carte.5", ""); photo("14-plat-pas-fait");
		fait("onglet.ville", "\"x\":\"ville\",\"a\":\"onglet\""); maj("ville"); photo("15-ville"); fait("cacher", "\"x\":\"ville\",\"v\":\"0\",\"a\":\"cacher\"");
		fait("joueur.Lunaria", "\"x\":\"Lunaria\",\"a\":\"voir\""); fait("capitale", "\"a\":\"capitale\"");
		fait("onglet.garde", "\"x\":\"garde\",\"a\":\"onglet\""); maj("garde"); photo("16-garde-robe");
		fait("tenue.couronne_houx", ""); fait("porter", "\"x\":\"couronne_houx\",\"v\":\"1\",\"a\":\"porter\""); photo("17-tenue-choisie");
		fait("place.0", ""); fait("porter", "\"x\":\"bois_renne\",\"v\":\"0\",\"a\":\"porter\""); fait("filtre.2", ""); photo("18-dos"); fait("filtre.0", "");
		fait("autres", "\"x\":\"joueurs\",\"a\":\"onglet\""); maj("joueurs"); photo("19-autres-joueurs");
		fait("suite", "\"x\":\"\",\"p\":\"1\",\"a\":\"chercher\""); c.waitTicks(6);
		c.getInput().typeChars("luna"); c.waitTicks(14); attendre("{\"x\":\"luna\",\"p\":\"0\",\"a\":\"chercher\",\"m\":\"profil\"}", "chercher"); photo("20-recherche");
		fait("joueur.Lunaria", "\"x\":\"Lunaria\",\"a\":\"voir\""); maj("autre"); photo("21-un-autre-joueur");
		vrai(c.computeOnClient(mc -> Menus.milieu("cacher")) == null && c.computeOnClient(mc -> Menus.milieu("devise")) == null && c.computeOnClient(mc -> Menus.milieu("info.temps")) == null, "on peut régler le profil d'un autre");
		maj("secrets"); fait("carte.43", ""); photo("23-poisson-secret-d-un-autre");
		maj("ferme"); photo("22-page-privee");
		maj("perso"); tailles(c, "profil-perso", "cacher"); maj("quetes"); tailles(c, "profil-quetes", "cacher"); maj("cuisine"); tailles(c, "profil-cuisine", "cacher"); maj("garde"); tailles(c, "profil-garde", "porter");
		int avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject a = donnees("profil-perso"), b = donnees("profil-familiers"), d = donnees("profil-joueurs"), e = donnees("profil-ville");
		a.addProperty("onglet", "inconnu"); b.getAsJsonObject("p").getAsJsonArray("cartes").get(0).getAsJsonObject().addProperty("r", 77); d.getAsJsonObject("p").getAsJsonArray("l").get(0).getAsJsonObject().addProperty("u", "pas-un-uuid"); e.remove("p");
		for (JsonObject x : new JsonObject[] { a, b, d, e }) dire(c, m, message(2, "profil", x));
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + 4 && ouvert(c).equals("profil"), "un profil abîmé est passé");
		demande(); c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(4); attendre("{\"m\":\"profil\",\"a\":\"fermer\"}", "fermer");
	}
}
