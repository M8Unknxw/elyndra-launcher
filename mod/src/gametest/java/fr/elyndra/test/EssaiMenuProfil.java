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
	private static void demande(String bouton, String voulu) { c.waitTicks(5); demande(); clic(c, bouton); attendre(voulu.isEmpty() ? "" : "{" + voulu + ",\"m\":\"profil\"}", bouton); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		for (String s : new String[] { "item replace entity @a armor.head with netherite_helmet", "item replace entity @a armor.chest with diamond_chestplate", "item replace entity @a armor.feet with golden_boots", "item replace entity @a weapon.mainhand with diamond_sword" }) Captures.ordre(monde, s);
		demande();
		dire(c, m, message(1, "profil", donnees("profil-perso"))); c.waitTicks(8);
		vrai(ouvert(c).equals("profil"), "le profil ne s'ouvre pas");
		photo("1-personnage");
		demande("info.temps", "\"x\":\"temps\",\"v\":\"1\",\"a\":\"info\"");
		demande("info.arrivee", "\"x\":\"arrivee\",\"v\":\"0\",\"a\":\"info\"");
		demande("cacher", "\"x\":\"equipement\",\"v\":\"1\",\"a\":\"cacher\"");
		demande("devise", ""); for (int i = 0; i < 44; i++) c.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); c.getInput().typeChars("Une devise un peu longue, pour voir si les lignes tiennent dans la case"); photo("2-devise");
		demande("devise.ok", "\"x\":\"Une devise un peu longue, pour voir si les lignes tiennent dans la case\",\"a\":\"devise\"");
		demande("onglet.perso", "");
		demande("onglet.quetes", "\"x\":\"quetes\",\"a\":\"onglet\""); maj("quetes"); photo("3-quetes");
		demande("quete.1", ""); photo("4-quete-choisie");
		demande("suivre", "\"x\":\"pierre_terre\",\"a\":\"quete\""); demande("quete.0", ""); demande("suivre", "");
		c.getInput().scroll(-1); c.waitTicks(1); c.getInput().scroll(-1); photo("5-quetes-plus-bas"); demande("finies", ""); photo("6-finies");
		demande("onglet.exploits", "\"x\":\"exploits\",\"a\":\"onglet\""); maj("exploits"); photo("7-exploits");
		demande("titre.niveau", "\"x\":\"niveau\",\"a\":\"titre\""); demande("titre.eveil", "");
		demande("onglet.collection", "\"x\":\"collection\",\"a\":\"onglet\""); maj("familiers"); photo("8-familiers");
		demande("carte.9", ""); photo("9-familier-pas-trouve"); demande("carte.45", ""); photo("10-mystere");
		demande("rayon.3", "\"x\":\"collection\",\"r\":\"3\",\"a\":\"onglet\""); maj("poissons"); photo("11-poissons");
		maj("montures"); photo("12-montures"); maj("cuisine"); demande("carte.4", ""); photo("13-cuisine"); demande("carte.5", ""); photo("14-plat-pas-fait");
		demande("onglet.ville", "\"x\":\"ville\",\"a\":\"onglet\""); maj("ville"); photo("15-ville"); demande("cacher", "\"x\":\"ville\",\"v\":\"0\",\"a\":\"cacher\"");
		demande("joueur.Lunaria", "\"x\":\"Lunaria\",\"a\":\"voir\""); demande("capitale", "\"a\":\"capitale\"");
		demande("onglet.garde", "\"x\":\"garde\",\"a\":\"onglet\""); maj("garde"); photo("16-garde-robe");
		demande("tenue.couronne_houx", ""); demande("porter", "\"x\":\"couronne_houx\",\"v\":\"1\",\"a\":\"porter\""); photo("17-tenue-choisie");
		demande("place.0", ""); demande("porter", "\"x\":\"bois_renne\",\"v\":\"0\",\"a\":\"porter\""); demande("filtre.2", ""); photo("18-dos"); demande("filtre.0", "");
		demande("autres", "\"x\":\"joueurs\",\"a\":\"onglet\""); maj("joueurs"); photo("19-autres-joueurs");
		demande("suite", "\"x\":\"\",\"p\":\"1\",\"a\":\"chercher\""); c.waitTicks(6);
		c.getInput().typeChars("luna"); c.waitTicks(14); attendre("{\"x\":\"luna\",\"p\":\"0\",\"a\":\"chercher\",\"m\":\"profil\"}", "chercher"); photo("20-recherche");
		demande("joueur.Lunaria", "\"x\":\"Lunaria\",\"a\":\"voir\""); maj("autre"); photo("21-un-autre-joueur");
		vrai(c.computeOnClient(mc -> Menus.milieu("cacher")) == null && c.computeOnClient(mc -> Menus.milieu("devise")) == null && c.computeOnClient(mc -> Menus.milieu("info.temps")) == null, "on peut régler le profil d'un autre");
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
