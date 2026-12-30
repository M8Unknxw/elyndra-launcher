package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.elyndra.client.CarteDonnees;
import fr.elyndra.client.Menus;
import java.nio.charset.StandardCharsets;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** L'onglet Quêtes du profil, le sien : listes, fiches demandées une à une, chapitres, missions, recherche, abandon, carte, messages abîmés. Même forme que sur un vrai Paper ; quêtes inventées ou publiques. */
final class EssaiMenuQuetes {
	private EssaiMenuQuetes() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static void photo(String nom) { c.getInput().setCursorPos(6, 6); c.waitTicks(4); c.takeScreenshot("quetes-" + nom); }
	private static JsonObject fiche(String id) { JsonObject o = new JsonObject(); o.add("fiche", donnees("journal-fiches").get(id)); return o; }
	private static boolean la(String bouton) { return c.computeOnClient(mc -> Menus.milieu(bouton)) != null; }
	/** Attend la demande de cette fiche, seule, puis y répond. */
	private static void repondre(String id) { c.waitTicks(14); attendre("{\"x\":\"" + id + "\",\"a\":\"fiche\",\"m\":\"profil\"}", "fiche de " + id); if (donnees("journal-fiches").has(id)) dire(c, m, message(2, "profil", fiche(id))); demande(); }
	private static void fait(String bouton, String voulu) { c.waitTicks(5); demande(); clic(c, bouton); attendre(voulu.isEmpty() ? "" : "{" + voulu + ",\"m\":\"profil\"}", bouton); }
	private static void choisir(String id) { c.waitTicks(4); demande(); clic(c, "quete." + id); repondre(id); }
	private static void page(int genre, String nom) { dire(c, m, message(genre, "profil", donnees(nom))); c.waitTicks(3); }
	private static void carte(String s) { c.runOnClient(mc -> CarteDonnees.recevoir(s.getBytes(StandardCharsets.UTF_8))); c.waitTicks(3); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.runOnClient(mc -> CarteDonnees.arriver(true));
		carte("{\"m\":[[\"essai\",\"Elyndra\"]],\"l\":[[\"velika\",0,\"velika\",0,180,-120,\"Velika\",\"La future capitale\",\"\",0],[\"moulin\",0,\"ferme\",0,-90,60,\"Le Vieux Moulin\",\"\",\"\",0]]}");
		carte("{\"e\":[\"essai\",\"\",0,0]}");
		carte("{\"q\":[[\"enfer_porte\",\"La liste de Tancrède\",\"Retrouver Tancrède\",0,0,196,-131]]}");
		c.waitTicks(100);
		demande();
		page(1, "journal");
		vrai(ouvert(c).equals("profil"), "le profil ne s'ouvre pas");
		repondre("panier");
		photo("1-a-rendre");
		vrai(!la("abandon"), "une quête à rendre s'abandonne");
		choisir("enfer_porte"); photo("2-histoire");
		vrai(!la("abandon") && la("carte"), "l'histoire s'abandonne, ou n'a pas sa carte");
		fait("suivre", "");
		choisir("sec_tancrede"); photo("3-service");
		c.getInput().setCursorPos(1400, 600); c.getInput().scroll(-9); c.waitTicks(3); photo("4-service-plus-bas");
		vrai(!la("carte"), "un autre monde sur la carte");
		fait("suivre", "\"x\":\"sec_tancrede\",\"a\":\"quete\"");
		fait("abandon", ""); photo("5-abandonner"); fait("abandon.non", ""); vrai(la("suivre"), "les boutons ne reviennent pas");
		fait("abandon", ""); fait("abandon.oui", "\"x\":\"sec_tancrede\",\"a\":\"abandonner\"");
		c.getInput().setCursorPos(700, 700); c.getInput().scroll(-9); c.waitTicks(3); photo("6-liste-en-bas");
		choisir("trois_cles"); photo("7-etapes-repliees"); fait("etapes.toutes", ""); photo("8-surprise");
		clic(c, "chercher"); c.getInput().typeChars("lanternes e"); photo("9-recherche"); vrai(ouvert(c).equals("profil"), "une lettre a fermé le menu");
		c.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); c.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); c.waitTicks(14); demande();
		vrai(la("quete.lanternes") && !la("quete.enfer_porte"), "la recherche ne trie pas");
		c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(3); vrai(ouvert(c).equals("profil") && la("dispo"), "Échap ferme tout au lieu de la recherche");
		c.waitTicks(14); demande(); clic(c, "dispo"); c.waitTicks(14); attendre("", "une quête inconnue demande sa fiche"); photo("10-a-prendre");
		choisir("farm_moisson"); photo("11-bientot");
		fait("missions", ""); photo("12-missions");
		c.waitTicks(4); demande(); clic(c, "finies"); repondre("lanternes"); photo("13-finie");
		clic(c, "filtre.0"); c.waitTicks(16); demande(); photo("14-finies-histoire");
		c.waitTicks(4); clic(c, "filtre.-1"); c.waitTicks(16); demande(); clic(c, "encours"); c.waitTicks(16); demande();
		c.getInput().pressKey(GLFW.GLFW_KEY_UP); c.waitTicks(16); demande();
		clic(c, "ecran.fil_lavande"); String s = demande(); vrai(s.contains("\"a\":\"quete\"") && s.contains("fil_lavande"), "l'œil : " + s);
		JsonObject ouvre = donnees("journal"); ouvre.getAsJsonObject("p").addProperty("voir", "petales"); c.waitTicks(16); demande();
		dire(c, m, message(1, "profil", ouvre)); c.waitTicks(16); vrai(demande().contains("petales") && la("quete.petales"), "ouvert sur une quête précise"); photo("15-celle-la");

		c.getInput().setCursorPos(700, 600); c.getInput().scroll(9); c.waitTicks(4); clic(c, "quete.panier"); c.waitTicks(16); dire(c, m, message(2, "profil", fiche("panier"))); demande();
		tailles(c, "quetes", "suivre");
		c.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		c.waitTicks(20); demande(); photo("16-anglais"); clic(c, "missions"); photo("17-anglais-missions"); clic(c, "encours");
		c.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		c.waitTicks(20);

		int avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject a = donnees("journal"), b = donnees("journal"), d = donnees("journal"), e = fiche("panier"), f = fiche("panier"), g = donnees("journal");
		a.getAsJsonObject("p").getAsJsonArray("cours").get(0).getAsJsonObject().addProperty("g", 7);
		b.getAsJsonObject("p").getAsJsonArray("cours").get(1).getAsJsonObject().getAsJsonArray("buts").get(0).getAsJsonArray().set(1, new JsonPrimitive(-3));
		d.getAsJsonObject("p").remove("t");
		e.getAsJsonObject("fiche").addProperty("lieu", 9);
		f.getAsJsonObject("fiche").getAsJsonArray("gains").get(0).getAsJsonObject().addProperty("q", -1);
		g.getAsJsonObject("p").getAsJsonArray("finies").get(0).getAsJsonObject().remove("id");
		for (JsonObject x : new JsonObject[] { a, b, d, e, f, g }) dire(c, m, message(2, "profil", x));
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant + 6 && ouvert(c).equals("profil"), "une page de quêtes abîmée est passée : " + (c.computeOnClient(mc -> Menus.ignores()) - avant));

		page(2, "journal-debut"); c.waitTicks(16); demande(); photo("18-debut"); clic(c, "dispo"); photo("19-rien-a-prendre"); clic(c, "finies"); photo("20-aucune-finie"); clic(c, "encours");
		page(2, "journal-entre"); photo("21-entre-deux-chapitres"); clic(c, "prochain"); photo("21b-prochain-chapitre"); clic(c, "encours");
		page(2, "journal"); c.waitTicks(16); demande(); clic(c, "quete.enfer_porte"); c.waitTicks(16); dire(c, m, message(2, "profil", fiche("enfer_porte"))); c.waitTicks(3); demande();
		clic(c, "carte"); c.waitTicks(20); vrai(ouvert(c).isEmpty(), "la carte ne s'ouvre pas"); attendre("{\"m\":\"profil\",\"a\":\"fermer\"}", "la carte ferme le profil"); c.takeScreenshot("quetes-22-carte");
		c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(4);
		c.runOnClient(mc -> CarteDonnees.arriver(false));
	}
}
