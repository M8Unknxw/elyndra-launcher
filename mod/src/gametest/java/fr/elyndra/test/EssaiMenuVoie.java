package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.gson.JsonObject;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Le Choix de la Voie : regarder, survoler un sort, confirmer en tenant (souris, touche), lâcher trop tôt, revenir, fermer. Données d'un vrai Paper ; baguettes d'essai. */
final class EssaiMenuVoie {
	private EssaiMenuVoie() {}
	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void survol(ClientGameTestContext ctx, String nom, int ticks) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		vrai(m != null, "pas de « " + nom + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(ticks);
	}
	private static void langue(ClientGameTestContext ctx, String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(4); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		ctx.runOnClient(mc -> mc.options.hideGui = false);
		JsonObject d = donnees("voie");
		dire(ctx, monde, message(1, "voie", d)); ctx.waitTicks(24);
		vrai(ouvert(ctx).equals("voie"), "le menu ne s'ouvre pas");
		ctx.takeScreenshot("voie-1-guerisseur");
		for (String v : new String[] { "necro", "fire", "nature" }) { clic(ctx, "voie." + v); ctx.waitTicks(20); ctx.takeScreenshot("voie-2-" + v); }
		attendre("", "regarder une Voie ne demande rien");
		survol(ctx, "sort.gardien_ecorce", 4); ctx.takeScreenshot("voie-3-sort");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_LEFT); ctx.waitTicks(4); vrai(la(ctx, "sort.meteore"), "la flèche gauche ne revient pas au feu");
		survol(ctx, "voie.necro", 16); ctx.takeScreenshot("voie-4-survol");
		EssaiMenus.tailles(ctx, "voie", "choisir");
		// confirmer : un clic court ne suffit pas, lâcher fait retomber
		clic(ctx, "choisir"); ctx.waitTicks(20); vrai(la(ctx, "confirmer") && !la(ctx, "voie.necro"), "pas de confirmation"); ctx.takeScreenshot("voie-5-confirmer");
		clic(ctx, "confirmer"); ctx.waitTicks(30); attendre("", "un clic court a suffi");
		survol(ctx, "confirmer", 2); ctx.getInput().holdMouse(0); ctx.waitTicks(14); ctx.takeScreenshot("voie-6-maintenir"); ctx.getInput().releaseMouse(0); ctx.waitTicks(30); attendre("", "lâché trop tôt, c'est parti quand même");
		survol(ctx, "confirmer", 2); ctx.getInput().holdMouse(0); ctx.waitTicks(10); survol(ctx, "retour", 30); ctx.getInput().releaseMouse(0); attendre("", "sorti du bouton, c'est parti quand même");
		EssaiMenus.tailles(ctx, "voie-confirmer", "confirmer");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(10); vrai(ouvert(ctx).equals("voie") && la(ctx, "choisir"), "Échap ne revient pas aux Voies"); attendre("", "revenir ne demande rien");
		// au clavier : la touche qui ouvre la confirmation ne confirme pas, même gardée
		ctx.getInput().holdKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(50); ctx.getInput().releaseKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(2); vrai(la(ctx, "confirmer"), "Entrée ne mène pas à la confirmation"); attendre("", "Entrée gardée a choisi toute seule");
		ctx.getInput().holdKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(45); ctx.takeScreenshot("voie-7-parti"); ctx.getInput().releaseKey(GLFW.GLFW_KEY_ENTER); attendre("{\"x\":\"fire\",\"m\":\"voie\",\"a\":\"choisir\"}", "tenir Entrée choisit une fois");
		JsonObject mot = new JsonObject(); mot.addProperty("t", "Pas maintenant."); mot.addProperty("bien", false); dire(ctx, monde, message(3, "voie", mot)); ctx.takeScreenshot("voie-8-refus");
		survol(ctx, "confirmer", 2); ctx.getInput().holdMouse(0); ctx.waitTicks(45); ctx.getInput().releaseMouse(0); attendre("{\"x\":\"fire\",\"m\":\"voie\",\"a\":\"choisir\"}", "tenir la souris choisit une fois");
		dire(ctx, monde, message(0, "voie", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas"); attendre("", "fermé par le serveur, rien à lui dire");
		// fermer sans choisir
		dire(ctx, monde, message(1, "voie", d)); clic(ctx, "croix"); attendre("{\"m\":\"voie\",\"a\":\"fermer\"}", "la croix ferme");
		// anglais, puis cinq Voies venues des données
		langue(ctx, "en_us"); dire(ctx, monde, message(1, "voie", donnees("voie-anglais"))); ctx.waitTicks(20); ctx.takeScreenshot("voie-9-anglais"); clic(ctx, "choisir"); ctx.waitTicks(20); ctx.takeScreenshot("voie-10-anglais-confirmer"); langue(ctx, "fr_fr");
		dire(ctx, monde, message(0, "voie", new JsonObject()));
		dire(ctx, monde, message(1, "voie", donnees("voie-cinq"))); ctx.waitTicks(20); clic(ctx, "voie.givre"); ctx.waitTicks(20); ctx.takeScreenshot("voie-11-cinq");
		// messages abîmés
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject vide = new JsonObject(), faux = d.deepCopy(), role = d.deepCopy();
		faux.getAsJsonArray("voies").get(1).getAsJsonObject().addProperty("id", "../necro");
		role.getAsJsonArray("voies").get(0).getAsJsonObject().addProperty("difficulte", 9);
		for (JsonObject o : new JsonObject[] { vide, faux, role }) dire(ctx, monde, message(2, "voie", o));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3 && ouvert(ctx).equals("voie") && la(ctx, "voie.givre"), "un message abîmé est passé");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); demande();
	}
}
