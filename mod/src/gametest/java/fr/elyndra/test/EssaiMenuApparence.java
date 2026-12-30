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

import com.google.common.hash.Hashing;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import fr.elyndra.client.Menus;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/**
 * « Qui étais-tu ? », les tenues, la vitrine, et les tenues essayées dans la garde-robe. Données prises sur un vrai Paper ; les empreintes sont inventées, et nos images sont
 * rangées d'avance là où le jeu garde les peaux déjà téléchargées : tout le reste du chemin est le vrai.
 */
final class EssaiMenuApparence {
	private EssaiMenuApparence() {}
	private static final String[] PEAUX = { "femme_1", "femme_2", "femme_3", "femme_4", "femme_5", "femme_6", "homme_1", "homme_2", "homme_3", "homme_4", "homme_5", "homme_6",
		"noble__femme_3", "fete__femme_3", "lavelune__femme_3", "seve__femme_3", "officier__femme_3", "nordique__femme_3", "golem__femme_3", "senechal__femme_3" };
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static String empreinte(String id) { return Hashing.sha256().hashString("essai:" + id, StandardCharsets.UTF_8).toString(); }
	private static void ranger(Minecraft mc) {
		try {
			Path racine = null;
			for (Field f : mc.getSkinManager().getClass().getDeclaredFields()) {
				f.setAccessible(true);
				Object o = f.get(mc.getSkinManager());
				if (o != null) for (Field q : o.getClass().getDeclaredFields()) if (Path.class.isAssignableFrom(q.getType())) { q.setAccessible(true); racine = (Path) q.get(o); }
			}
			vrai(racine != null, "où le jeu garde-t-il les peaux ?");
			for (String id : PEAUX) try (InputStream in = EssaiMenuApparence.class.getResourceAsStream("/essais/peaux/" + id + ".png")) {
				String h = Hashing.sha1().hashUnencodedChars(empreinte(id)).toString();
				Path p = racine.resolve(h.substring(0, 2)).resolve(h);
				Files.createDirectories(p.getParent());
				Files.write(p, in.readAllBytes());
			}
		} catch (IOException e) { throw new UncheckedIOException(e); } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
	}
	private static void touche(int t) { c.getInput().pressKey(t); c.waitTicks(3); }
	private static void souris(double x, double y) { c.getInput().setCursorPos(x, y); c.waitTicks(10); }
	private static void photo(String nom) { souris(1100, 420); c.takeScreenshot("apparence-" + nom); }
	private static void ouvrir(JsonObject d) { dire(c, m, message(1, "apparence", d)); c.waitTicks(8); }
	private static void maj(JsonObject d) { dire(c, m, message(2, "apparence", d)); c.waitTicks(4); }
	private static void langue(String l) { c.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4); }
	private static boolean la(String nom) { return c.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void toutes(String nom, String bas) {                                      // comme tailles(), pour un écran sans croix
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 } }) {
			ecran(c, t[0], t[1], t[2]);
			c.waitTicks(6);
			c.takeScreenshot(nom + "-t-" + t[0]);
			double[] z = c.computeOnClient(mc -> Menus.milieu(bas));
			vrai(z != null && z[1] * t[2] < t[1] - 6, "« " + bas + " » sort de l'écran en " + t[0]);
		}
		ecran(c, 1920, 1080, 4);
		c.waitTicks(6);
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		demande();
		// d'abord sans les images : des ombres, jamais un damier
		JsonObject vide = donnees("apparence-eveil");
		for (String s : new String[] { "femme", "homme" }) for (JsonElement x : vide.getAsJsonArray(s)) { JsonObject o = x.getAsJsonObject(); o.addProperty("s", "~" + empreinte("absente " + o.get("id").getAsString())); }
		ouvrir(vide);
		vrai(ouvert(c).equals("apparence"), "l'Éveil ne s'ouvre pas");
		attendre("{\"m\":\"apparence\",\"a\":\"la\"}", "le mod dit que sa fenêtre est là");
		photo("0-pas-encore-chargee");
		dire(c, m, message(0, "apparence", new JsonObject())); attendre("", "fermé par le serveur");

		c.runOnClient(EssaiMenuApparence::ranger);
		JsonObject eveil = donnees("apparence-eveil");
		ouvrir(eveil); demande(); c.waitTicks(20);
		photo("1-eveil");
		clic(c, "visage.femme_3"); attendre("", "regarder ne demande rien"); photo("2-autre-visage");
		clic(c, "sexe.homme"); photo("3-homme"); clic(c, "visage.homme_2"); attendre("", "homme : rien ne part");
		// Échap, la touche du sac : on ne sort pas
		touche(GLFW.GLFW_KEY_ESCAPE); vrai(ouvert(c).equals("apparence"), "Échap ferme l'Éveil"); photo("4-echap"); touche(GLFW.GLFW_KEY_E); vrai(ouvert(c).equals("apparence"), "E ferme l'Éveil"); attendre("", "ne pas sortir ne dit rien");
		// tourner à la souris, puis un simple clic
		double[] q = c.computeOnClient(mc -> Menus.milieu("corps"));
		c.getInput().setCursorPos(q[0] * 4, q[1] * 4); c.waitTicks(2); c.getInput().holdMouse(0); c.waitTicks(2); c.getInput().setCursorPos(q[0] * 4 + 60, q[1] * 4); c.waitTicks(3); c.getInput().setCursorPos(q[0] * 4 + 110, q[1] * 4); c.waitTicks(3); c.getInput().releaseMouse(0); photo("5-tourne");
		clic(c, "visage.homme_4"); clic(c, "corps"); c.waitTicks(10); photo("6-de-dos"); attendre("", "tourner ne demande rien");
		// clavier
		touche(GLFW.GLFW_KEY_TAB); touche(GLFW.GLFW_KEY_RIGHT); touche(GLFW.GLFW_KEY_LEFT); touche(GLFW.GLFW_KEY_UP);
		clic(c, "visage.femme_5"); clic(c, "principal"); attendre("", "Choisir demande d'abord confirmation"); photo("7-confirmer");
		touche(GLFW.GLFW_KEY_ESCAPE); vrai(ouvert(c).equals("apparence") && la("visage.femme_5"), "Échap revient aux visages");
		clic(c, "principal"); clic(c, "revenir"); vrai(la("visage.femme_5"), "Retour revient aux visages"); attendre("", "rien n'est parti");
		touche(GLFW.GLFW_KEY_ENTER); c.waitTicks(12); touche(GLFW.GLFW_KEY_ENTER); attendre("{\"x\":\"femme_5\",\"m\":\"apparence\",\"a\":\"choisir\"}", "Entrée, puis Entrée : choisi");
		clic(c, "principal"); clic(c, "principal"); attendre("", "un double clic ne redemande pas");
		clic(c, "revenir"); toutes("apparence-eveil", "principal"); clic(c, "principal"); toutes("apparence-confirmer", "principal"); clic(c, "revenir");
		langue("en_us"); photo("8-anglais"); langue("fr_fr");
		JsonObject neuf = eveil.deepCopy(); for (int i = 1; i < 4; i++) { JsonObject o = neuf.getAsJsonArray("homme").get(i).getAsJsonObject().deepCopy(); o.addProperty("id", "femme_" + (6 + i)); o.addProperty("n", "Capucine"); neuf.getAsJsonArray("femme").add(o); }
		maj(neuf); clic(c, "visage.femme_9"); photo("9-neuf-visages");
		// abîmés : une adresse à la place d'une empreinte, un visage sans nom, rien du tout
		int avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject a = eveil.deepCopy(), b = eveil.deepCopy(), d = eveil.deepCopy(), e = eveil.deepCopy(), f = eveil.deepCopy();
		a.getAsJsonArray("femme").get(0).getAsJsonObject().addProperty("s", "http://mechant.example/a.png");
		b.getAsJsonArray("femme").get(0).getAsJsonObject().addProperty("s", empreinte("x") + "/../../a");
		d.getAsJsonArray("homme").get(2).getAsJsonObject().remove("id"); d.getAsJsonArray("homme").get(2).getAsJsonObject().addProperty("id", "../x");
		e.remove("femme"); e.remove("homme"); f.addProperty("genre", "autre");
		for (JsonObject x : new JsonObject[] { a, b, d, e, f }) maj(x);
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + 5 && la("visage.femme_9"), "un message abîmé est passé");
		dire(c, m, message(0, "apparence", new JsonObject())); vrai(ouvert(c).isEmpty(), "le serveur ne ferme pas l'Éveil"); demande();

		// ses tenues
		JsonObject tenues = donnees("apparence-tenues");
		ouvrir(tenues); attendre("", "les tenues ne disent rien"); c.waitTicks(10); photo("10-tenues");
		clic(c, "tenue.lavelune"); c.waitTicks(6); photo("11-tenue-a-soi"); clic(c, "principal"); attendre("{\"x\":\"lavelune\",\"m\":\"apparence\",\"a\":\"porter\"}", "porter");
		clic(c, "tenue.nordique"); c.waitTicks(6); photo("12-tenue-pas-a-soi"); clic(c, "principal"); attendre("", "pas à soi : rien ne part");
		clic(c, "tenue.brisegivre"); photo("13-pas-signee");
		clic(c, "tenue.sans"); photo("14-sans-tenue"); clic(c, "principal"); attendre("{\"m\":\"apparence\",\"a\":\"enlever\"}", "enlever"); clic(c, "tenue.noble"); tailles(c, "apparence-tenues", "principal");
		touche(GLFW.GLFW_KEY_ESCAPE); vrai(ouvert(c).isEmpty(), "les tenues se ferment"); attendre("{\"m\":\"apparence\",\"a\":\"fermer\"}", "fermer le dit");
		// la vitrine d'un marchand
		ouvrir(donnees("apparence-vitrine")); demande(); clic(c, "tenue.officier"); c.waitTicks(6); photo("15-vitrine"); clic(c, "principal"); attendre("{\"x\":\"officier\",\"m\":\"apparence\",\"a\":\"acheter\"}", "acheter");
		maj(donnees("apparence-vitrine2")); photo("16-pas-assez"); clic(c, "principal"); attendre("", "pas assez : rien ne part");
		clic(c, "tenue.seve"); c.waitTicks(6); photo("17-achetee"); clic(c, "principal"); attendre("{\"x\":\"seve\",\"m\":\"apparence\",\"a\":\"porter\"}", "la porter");
		tailles(c, "apparence-vitrine", "principal"); langue("en_us"); photo("18-vitrine-anglais"); langue("fr_fr");
		clic(c, "retour"); attendre("{\"m\":\"apparence\",\"a\":\"retour\"}", "retour à l'étal");
		dire(c, m, message(0, "apparence", new JsonObject())); demande();

		// la garde-robe du profil : une tenue s'essaie enfin
		JsonObject g = donnees("profil-garde");
		for (JsonElement x : g.getAsJsonObject("p").getAsJsonArray("l")) { String id = x.getAsJsonObject().get("id").getAsString(); if (id.startsWith("tenue_")) x.getAsJsonObject().addProperty("s", "~" + empreinte(id.substring(6) + "__femme_3")); }
		Captures.ordre(monde, "item replace entity @a armor.chest with diamond_chestplate");
		dire(c, m, message(1, "profil", g)); c.waitTicks(8); clic(c, "filtre.4"); photo("19-garde-robe");
		clic(c, "tenue.tenue_noble"); c.waitTicks(12); attendre("", "essayer une tenue ne demande rien"); photo("20-garde-robe-essai");
		clic(c, "tenue.tenue_lavelune"); c.waitTicks(12); photo("21-garde-robe-autre"); clic(c, "tenue.tenue_brisegivre"); c.waitTicks(12); photo("22-garde-robe-pas-chargee");
		clic(c, "tenue.tenue_brisegivre"); c.waitTicks(8); photo("23-garde-robe-reposee");
		avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject faux = g.deepCopy(); faux.getAsJsonObject("p").getAsJsonArray("l").get(0).getAsJsonObject().addProperty("s", "https://ailleurs.example/x.png");
		dire(c, m, message(2, "profil", faux)); vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + 1, "une adresse est passée dans la garde-robe");
		dire(c, m, message(0, "profil", new JsonObject())); demande();
	}
}
