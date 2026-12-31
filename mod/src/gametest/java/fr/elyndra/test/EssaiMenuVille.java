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
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.elyndra.client.Menus;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import org.lwjgl.glfw.GLFW;

/** Le menu de la ville, avec les données d'un vrai Paper (des villes et des pseudos inventés). */
final class EssaiMenuVille {
	private EssaiMenuVille() {}

	/** Les dates prises au serveur glissent jusqu'à maintenant : « il y a 12 min » reste vrai. */
	private static JsonElement glisser(JsonElement e, long de) {
		if (e instanceof JsonObject o) { JsonObject n = new JsonObject(); for (Map.Entry<String, JsonElement> x : o.entrySet()) n.add(x.getKey(), glisser(x.getValue(), de)); return n; }
		if (e instanceof JsonArray a) { JsonArray n = new JsonArray(); for (JsonElement x : a) n.add(glisser(x, de)); return n; }
		return e instanceof JsonPrimitive p && p.isNumber() && p.getAsDouble() > 1e12 ? new JsonPrimitive(p.getAsLong() + de) : e;
	}
	private static JsonObject ville(String nom) { JsonObject d = donnees("ville-" + nom); return glisser(d, System.currentTimeMillis() - d.get("t").getAsLong()).getAsJsonObject(); }
	private static void carte() {
		Path f = FabricLoader.getInstance().getConfigDir().resolve("elyndra-carte/monde");
		try {
			Files.createDirectories(f);
			for (String n : new String[] { "-1.-1", "-1.0", "0.-1", "0.0" }) try (InputStream in = EssaiMenuVille.class.getResourceAsStream("/essais/carte/" + n + ".png")) { Files.write(f.resolve(n + ".png"), in.readAllBytes()); }
		} catch (IOException e) { throw new UncheckedIOException(e); }
	}
	private static void mot(ClientGameTestContext ctx, TestSingleplayerContext monde, String s, boolean bien) { JsonObject m = new JsonObject(); m.addProperty("t", s); m.addProperty("bien", bien); dire(ctx, monde, message(3, "ville", m)); }
	private static void page(ClientGameTestContext ctx, String p) { clic(ctx, "page." + p); ctx.waitTicks(4); attendre("{\"x\":\"" + p + "\",\"m\":\"ville\",\"a\":\"onglet\"}", "changer de page le dit au serveur"); }
	private static void non(ClientGameTestContext ctx, String nom, String souci) { clic(ctx, nom); attendre("", souci); }
	/** Ce que le serveur répond toujours après une demande. */
	private static void reponse(ClientGameTestContext ctx, TestSingleplayerContext monde, JsonObject d) { JsonObject r = d.deepCopy(); for (String k : new String[] { "gens", "carte", "guerre", "coffre", "reglages" }) r.remove(k); r.addProperty("t", System.currentTimeMillis()); dire(ctx, monde, message(2, "ville", r)); }
	private static void geste(ClientGameTestContext ctx, TestSingleplayerContext monde, JsonObject d, String nom, String voulu) { clic(ctx, nom); attendre(voulu, nom); reponse(ctx, monde, d); ctx.waitTicks(4); }
	private static void ecrire(ClientGameTestContext ctx, String s) { ctx.getInput().typeChars(s); ctx.waitTicks(3); }

	static void essai(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		carte();
		demande();
		JsonObject d = ville("guerre");
		dire(ctx, monde, message(1, "ville", d)); ctx.waitTicks(10);
		vrai(ouvert(ctx).equals("ville"), "la ville ne s'ouvre pas");
		ctx.takeScreenshot("ville-1-accueil");
		// un double clic ne part qu'une fois ; le suivant attend la réponse
		clic(ctx, "faire.manque.charbon"); clic(ctx, "faire.manque.charbon"); attendre("{\"x\":\"charbon\",\"m\":\"ville\",\"a\":\"deposer\"}", "déposer le charbon, une fois");
		mot(ctx, monde, "Rien à déposer dans ton sac.", false); reponse(ctx, monde, d); ctx.takeScreenshot("ville-1b-mot");
		geste(ctx, monde, d, "toutdeposer", "{\"x\":\"\",\"m\":\"ville\",\"a\":\"deposer\"}");
		geste(ctx, monde, d, "avance", "{\"m\":\"ville\",\"a\":\"avance\"}");
		double[] m = ctx.computeOnClient(mc -> Menus.milieu("toutdeposer"));
		ctx.getInput().setCursorPos(m[0] * 4 + 200, m[1] * 4 - 200); ctx.waitTicks(3); ctx.takeScreenshot("ville-1c-ressource");
		geste(ctx, monde, d, "retirer.fer", "{\"x\":\"fer\",\"m\":\"ville\",\"a\":\"retirer\"}");
		clic(ctx, "aide"); ctx.takeScreenshot("ville-1d-aide"); non(ctx, "page.guerre", "rien ne se clique sous une fenêtre"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3); vrai(ouvert(ctx).equals("ville"), "Échap ferme d'abord la petite fenêtre");

		page(ctx, "habitants");
		clic(ctx, "gens.Tibor"); ctx.waitTicks(20); ctx.takeScreenshot("ville-2-habitants");
		clic(ctx, "exclure"); attendre("", "exclure demande d'abord"); ctx.takeScreenshot("ville-2-exclure");
		clic(ctx, "g.non"); attendre("", "annuler ne demande rien");
		clic(ctx, "exclure"); clic(ctx, "g.oui"); String t = demande(); vrai(t.contains("\"a\":\"exclure\"") && t.contains("\"x\":\""), "exclure : " + t); reponse(ctx, monde, d);
		clic(ctx, "mairie"); ctx.takeScreenshot("ville-2-mairie"); clic(ctx, "g.non");
		clic(ctx, "nommer"); t = demande(); vrai(t.contains("\"promouvoir\""), "nommer : " + t); reponse(ctx, monde, d);
		clic(ctx, "gens.Oriane"); ctx.takeScreenshot("ville-2-moi");
		clic(ctx, "champ"); ecrire(ctx, "Isi ld<e"); ctx.takeScreenshot("ville-2-inviter"); vrai(ouvert(ctx).equals("ville"), "écrire un pseudo avec un « e » a fermé le menu");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3); attendre("{\"x\":\"Isilde\",\"m\":\"ville\",\"a\":\"inviter\"}", "inviter"); reponse(ctx, monde, d);

		page(ctx, "territoire"); ctx.waitTicks(40); ctx.takeScreenshot("ville-3-territoire");
		clic(ctx, "ajouter"); t = demande(); vrai(t.contains("\"parcelle\"") && t.contains("\"p\":\"0\""), "ajouter une parcelle offerte : " + t); reponse(ctx, monde, d);
		clic(ctx, "parcelle.7.5"); ctx.takeScreenshot("ville-3-coeur"); clic(ctx, "parcelle.4.5"); ctx.takeScreenshot("ville-3-a-moi");
		clic(ctx, "rendre"); attendre("", "rendre demande d'abord"); ctx.takeScreenshot("ville-3-rendre"); clic(ctx, "g.oui"); attendre("{\"x\":\"-3 0\",\"m\":\"ville\",\"a\":\"rendre\"}", "rendre"); reponse(ctx, monde, d);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT); ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN); ctx.waitTicks(3); ctx.takeScreenshot("ville-3-glisse"); clic(ctx, "recentrer"); attendre("", "glisser la carte ne demande rien");

		page(ctx, "guerre"); ctx.takeScreenshot("ville-4-guerre");
		clic(ctx, "capituler"); attendre("", "capituler demande d'abord"); ctx.takeScreenshot("ville-4-capituler"); clic(ctx, "g.oui"); attendre("{\"x\":\"5 active\",\"m\":\"ville\",\"a\":\"capituler\"}", "capituler"); reponse(ctx, monde, d);

		page(ctx, "tresor"); ctx.waitTicks(100); ctx.takeScreenshot("ville-5-tresor");
		clic(ctx, "faveur.butin"); attendre("", "une bénédiction demande deux clics"); ctx.takeScreenshot("ville-5-confirmer"); geste(ctx, monde, d, "faveur.butin", "{\"x\":\"butin\",\"m\":\"ville\",\"a\":\"faveur\"}");
		clic(ctx, "don.1000"); clic(ctx, "don.1000"); attendre("{\"x\":\"1000\",\"m\":\"ville\",\"a\":\"don\"}", "deux clics, un don"); reponse(ctx, monde, d);
		clic(ctx, "don.autre"); ecrire(ctx, "a7-50"); ctx.takeScreenshot("ville-5-somme"); clic(ctx, "g.oui"); attendre("{\"x\":\"750\",\"m\":\"ville\",\"a\":\"don\"}", "une autre somme"); mot(ctx, monde, "Merci ! Ton don est au Trésor.", true); reponse(ctx, monde, d);
		clic(ctx, "don.autre"); ecrire(ctx, "9999999"); ctx.takeScreenshot("ville-5-trop"); non(ctx, "g.oui", "plus que sa bourse ne part pas"); clic(ctx, "g.non");
		m = ctx.computeOnClient(mc -> Menus.milieu("registre")); double[] q = ctx.computeOnClient(mc -> Menus.milieu("page.territoire"));
		ctx.getInput().setCursorPos(q[0] * 4 - 86, m[1] * 4 + 130); ctx.waitTicks(3); ctx.takeScreenshot("ville-5-relique");
		clic(ctx, "registre"); ctx.waitTicks(4); ctx.takeScreenshot("ville-5-registre"); clic(ctx, "salle"); attendre("", "le registre ne demande rien");
		JsonObject porte = ville("guerre"); porte.addProperty("portees", 1); dire(ctx, monde, message(2, "ville", porte)); ctx.waitTicks(4); ctx.takeScreenshot("ville-5-je-porte");
		clic(ctx, "relique"); attendre("", "poser une relique demande deux clics"); geste(ctx, monde, d, "relique", "{\"m\":\"ville\",\"a\":\"relique\"}");

		clic(ctx, "reglages"); ctx.waitTicks(4); attendre("{\"x\":\"reglages\",\"m\":\"ville\",\"a\":\"onglet\"}", "les réglages"); ctx.takeScreenshot("ville-6-reglages");
		geste(ctx, monde, d, "droit.etr.coffres", "{\"x\":\"etr\",\"d\":\"coffres\",\"o\":\"1\",\"m\":\"ville\",\"a\":\"droit\"}");
		geste(ctx, monde, d, "droit.res.portes", "{\"x\":\"res\",\"d\":\"portes\",\"o\":\"0\",\"m\":\"ville\",\"a\":\"droit\"}");
		geste(ctx, monde, d, "tout.etr", "{\"x\":\"etr\",\"m\":\"ville\",\"a\":\"tout\"}");
		geste(ctx, monde, d, "maire.montures", "{\"x\":\"1\",\"m\":\"ville\",\"a\":\"montures\"}");
		geste(ctx, monde, d, "maire.gardien", "{\"m\":\"ville\",\"a\":\"gardien\"}");
		non(ctx, "dissoudre", "en guerre, on ne dissout pas");
		JsonObject paix = ville("paix");
		dire(ctx, monde, message(2, "ville", paix)); ctx.waitTicks(4);
		// les adjoints : le maire règle leur colonne ; un adjoint la voit, sans pouvoir y toucher
		ctx.takeScreenshot("ville-6-adjoints");
		geste(ctx, monde, paix, "droit.adj.coffres", "{\"x\":\"adj\",\"d\":\"coffres\",\"o\":\"1\",\"m\":\"ville\",\"a\":\"droit\"}");
		geste(ctx, monde, paix, "tout.adj", "{\"x\":\"adj\",\"m\":\"ville\",\"a\":\"tout\"}");
		JsonObject adjoint = paix.deepCopy(); adjoint.addProperty("maire", false); adjoint.addProperty("rang", 1);
		dire(ctx, monde, message(2, "ville", adjoint)); ctx.waitTicks(4); ctx.takeScreenshot("ville-6-vu-par-un-adjoint");
		clic(ctx, "droit.adj.coffres"); ctx.waitTicks(12); attendre("", "un adjoint ne règle pas les adjoints"); vrai(ctx.computeOnClient(mc -> Menus.milieu("tout.adj")) == null, "pas de « tout » pour lui");
		dire(ctx, monde, message(2, "ville", paix)); ctx.waitTicks(4);
		clic(ctx, "dissoudre"); ecrire(ctx, "Valbr"); ctx.takeScreenshot("ville-6-dissoudre"); non(ctx, "g.oui", "un nom à moitié écrit ne part pas");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3); attendre("", "Entrée ne dissout jamais"); ecrire(ctx, "ume"); clic(ctx, "g.oui"); attendre("{\"x\":\"Valbrume\",\"m\":\"ville\",\"a\":\"dissoudre\"}", "dissoudre");
		mot(ctx, monde, "Impossible de dissoudre la ville pendant une guerre.", false); reponse(ctx, monde, paix); ctx.takeScreenshot("ville-6-refus"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);

		page(ctx, "guerre"); clic(ctx, "cible.19"); ctx.takeScreenshot("ville-4-en-paix");
		clic(ctx, "cible.344"); non(ctx, "demander", "une ville en trêve ne s'attaque pas"); clic(ctx, "cible.19");
		clic(ctx, "demander"); ecrire(ctx, "Ils attaquent nos marchands sur la route."); ctx.takeScreenshot("ville-4-demander-la-guerre"); clic(ctx, "g.oui"); attendre("{\"x\":\"19\",\"r\":\"Ils attaquent nos marchands sur la route.\",\"m\":\"ville\",\"a\":\"guerre\"}", "demander la guerre"); reponse(ctx, monde, paix);

		// loin de la ville : ce qui se pose ou se dépose ne part pas, et le dit
		dire(ctx, monde, message(1, "ville", ville("loin"))); ctx.waitTicks(4); clic(ctx, "page.accueil"); ctx.waitTicks(4); demande(); ctx.takeScreenshot("ville-8-loin");
		non(ctx, "toutdeposer", "déposer de loin"); non(ctx, "faire.gardien", "poser de loin"); page(ctx, "territoire"); clic(ctx, "parcelle.6.3"); ctx.takeScreenshot("ville-8-loin-territoire"); non(ctx, "ajouter", "ajouter de loin"); clic(ctx, "reglages"); ctx.waitTicks(4); demande(); ctx.takeScreenshot("ville-8-loin-reglages"); non(ctx, "maire.banniere", "déplacer de loin");
		// en dette ; un résident ; une ville en anglais
		dire(ctx, monde, message(1, "ville", ville("dette"))); ctx.waitTicks(4); clic(ctx, "page.accueil"); ctx.waitTicks(4); demande(); ctx.takeScreenshot("ville-9-dette"); clic(ctx, "faire.dette"); ctx.takeScreenshot("ville-9-payer"); clic(ctx, "g.oui"); t = demande(); vrai(t.contains("\"dette\"") && t.contains("\"p\""), "payer la dette : " + t); reponse(ctx, monde, ville("dette"));
		dire(ctx, monde, message(1, "ville", ville("resident"))); ctx.waitTicks(4); clic(ctx, "page.habitants"); ctx.waitTicks(4); ctx.takeScreenshot("ville-10-resident"); page2(ctx, "tresor"); ctx.takeScreenshot("ville-10-resident-tresor"); non(ctx, "faveur.butin", "un résident n'active rien"); clic(ctx, "reglages"); ctx.waitTicks(4); demande(); ctx.takeScreenshot("ville-10-resident-reglages"); non(ctx, "droit.etr.coffres", "un résident ne règle rien");
		// les tailles d'écran
		dire(ctx, monde, message(1, "ville", ville("guerre"))); ctx.waitTicks(4);
		for (String p : new String[] { "accueil", "tresor" }) { clic(ctx, "page." + p); ctx.waitTicks(6); tailles(ctx, "ville-" + p, "aide"); ctx.waitTicks(40); }
		for (String p : new String[] { "habitants", "territoire", "guerre" }) { clic(ctx, "page." + p); ctx.waitTicks(6); ecran(ctx, 1366, 768, 3); ctx.waitTicks(6); ctx.takeScreenshot("ville-" + p + "-t-1366"); ecran(ctx, 1920, 1080, 4); ctx.waitTicks(6); }
		demande();
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); attendre("{\"m\":\"ville\",\"a\":\"fermer\"}", "fermer le dit au serveur");

		// pas encore de ville
		JsonObject s = ville("sans");
		dire(ctx, monde, message(1, "ville", s)); ctx.waitTicks(8); ctx.takeScreenshot("ville-7-sans-ville");
		clic(ctx, "accepter"); attendre("{\"x\":\"16\",\"m\":\"ville\",\"a\":\"accepter\"}", "accepter"); dire(ctx, monde, message(2, "ville", s));
		clic(ctx, "fonder"); ecrire(ctx, "Br"); non(ctx, "g.oui", "nom trop court"); ecrire(ctx, "umeval"); ctx.takeScreenshot("ville-7-nom"); clic(ctx, "g.oui"); attendre("{\"x\":\"Brumeval\",\"p\":\"500\",\"m\":\"ville\",\"a\":\"fonder\"}", "fonder");
		mot(ctx, monde, "Une ville porte déjà ce nom.", false); dire(ctx, monde, message(2, "ville", s)); ctx.takeScreenshot("ville-7-nom-pris"); vrai(ctx.computeOnClient(mc -> Menus.milieu("g.oui")) != null, "un nom refusé garde la fenêtre ouverte"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		tailles(ctx, "ville-sans", "fonder");
		// il entre dans la ville : le même menu devient le sien
		dire(ctx, monde, message(1, "ville", ville("resident"))); vrai(ctx.computeOnClient(mc -> Menus.milieu("page.accueil")) != null, "le menu ne devient pas celui de la ville");
		// messages abîmés : l'affichage d'avant reste
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a = ville("guerre"), b = ville("guerre"), c = ville("guerre"), e = ville("guerre"), f = ville("sans");
		a.remove("entretien"); b.getAsJsonObject("coffre").getAsJsonArray("reliques").get(0).getAsJsonObject().addProperty("modele", "../../x"); c.addProperty("tresor", -5); e.addProperty("id", 77); e.remove("carte"); f.getAsJsonArray("villes").add(new JsonArray());
		for (JsonObject x : new JsonObject[] { a, b, c, e, f }) dire(ctx, monde, message(2, "ville", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 5 && ctx.computeOnClient(mc -> Menus.milieu("page.accueil")) != null, "un message abîmé est passé : " + (ctx.computeOnClient(mc -> Menus.ignores()) - avant));
		dire(ctx, monde, message(0, "ville", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas la ville"); demande();
	}
	private static void page2(ClientGameTestContext ctx, String p) { clic(ctx, "page." + p); ctx.waitTicks(4); demande(); }
}
