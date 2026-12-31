package fr.elyndra.test;

import static fr.elyndra.test.Captures.gestes;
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
import com.google.gson.JsonPrimitive;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Raccourcis;
import fr.elyndra.client.Serveur;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.lwjgl.glfw.GLFW;

/** La fenêtre « Retour » (foyer, Velika) et sa touche L, la touche Ville qui n'arrive qu'après la quête, les familiers ouverts d'emblée, les touches écrites dans une réplique. */
final class EssaiRetour {
	private EssaiRetour() {}

	private static JsonObject retour(boolean pose, long foyer, long velika) {
		JsonObject d = new JsonObject();
		d.addProperty("pose", pose);
		if (pose) { d.addProperty("x", 1042); d.addProperty("y", 71); d.addProperty("z", -388); }
		d.addProperty("foyer", foyer); d.addProperty("foyerTotal", 780000); d.addProperty("foyerSecondes", 15);
		d.addProperty("velika", velika); d.addProperty("velikaTotal", 600000); d.addProperty("velikaSecondes", 10);
		return d;
	}
	private static void boutons(ClientGameTestContext ctx, TestSingleplayerContext monde, int n) {
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Bouton(n)))); ctx.waitTicks(8);
	}
	private static void presser(ClientGameTestContext ctx, int k, String voulu) { gestes.clear(); ctx.getInput().pressKey(k); ctx.waitTicks(12); vrai(String.join(",", gestes).equals(voulu), "touche " + k + " : " + gestes + " au lieu de " + voulu); }
	private static String a(String quoi, String plus) { return "{\"m\":\"retour\",\"a\":\"" + quoi + "\"" + plus + "}"; }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		ServerPlayNetworking.registerGlobalReceiver(Serveur.Bouton.TYPE, (m, c) -> gestes.add("bouton " + m.n()));
		// avant la quête : ni bouton ni touche Ville ; L ouvre « Retour », jamais les succès
		boutons(ctx, monde, 2);
		ctx.takeScreenshot("retour-boutons-sans-ville");
		presser(ctx, GLFW.GLFW_KEY_X, "");
		presser(ctx, GLFW.GLFW_KEY_L, "bouton 5");
		vrai(ouvert(ctx).isEmpty() && ctx.computeOnClient(mc -> mc.gui.screen() == null), "L a ouvert autre chose");
		boutons(ctx, monde, 1);
		ctx.takeScreenshot("retour-boutons-avec-ville");
		presser(ctx, GLFW.GLFW_KEY_X, "bouton 3");
		double[] m = ctx.computeOnClient(mc -> Raccourcis.milieu(5));
		double e = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		gestes.clear(); ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT); ctx.waitTicks(4);
		ctx.getInput().setCursorPos(m[0] * e, m[1] * e); ctx.waitTicks(6); ctx.takeScreenshot("retour-bouton-souris");
		ctx.getInput().pressMouse(0); ctx.waitTicks(8); ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT); ctx.waitTicks(4);
		vrai(gestes.equals(java.util.List.of("bouton 5")), "le clic sur Retour : " + gestes);

		// pas encore de foyer
		demande();
		dire(ctx, monde, message(1, "retour", retour(false, 0, 0))); ctx.waitTicks(12);
		vrai(ouvert(ctx).equals("retour"), "la fenêtre ne s'ouvre pas"); ctx.takeScreenshot("retour-premier");
		vrai(ctx.computeOnClient(mc -> Menus.milieu("rentrer")) == null, "rentrer sans foyer");
		clic(ctx, "poser"); attendre(a("poser", ",\"sur\":\"0\""), "poser son premier foyer");
		// un foyer : déplacer demande d'abord confirmation
		dire(ctx, monde, message(2, "retour", retour(true, 0, 0))); ctx.waitTicks(8); ctx.takeScreenshot("retour-pret");
		clic(ctx, "poser"); attendre("", "déplacer sans confirmation"); ctx.takeScreenshot("retour-deplacer");
		clic(ctx, "non"); attendre("", "non"); clic(ctx, "poser"); clic(ctx, "oui"); attendre(a("poser", ",\"sur\":\"1\""), "déplacer, confirmé");
		clic(ctx, "rentrer"); attendre(a("rentrer", ""), "rentrer");
		ctx.waitTicks(6); clic(ctx, "velika"); attendre(a("velika", ""), "Velika");
		// en recharge : rien ne part
		dire(ctx, monde, message(2, "retour", retour(true, 402000, 65000))); ctx.waitTicks(8); ctx.takeScreenshot("retour-recharge");
		clic(ctx, "rentrer"); clic(ctx, "velika"); attendre("", "un chemin en recharge");
		JsonObject non = new JsonObject(); non.addProperty("t", "Pas en plein combat contre un joueur."); non.addProperty("bien", false);
		dire(ctx, monde, message(3, "retour", non)); ctx.waitTicks(2); ctx.takeScreenshot("retour-refus");
		EssaiMenus.tailles(ctx, "retour", "velika");
		// abîmé : refusé
		for (int i = 0; i < 4; i++) {
			JsonObject d = retour(true, 0, 0);
			if (i == 0) d.remove("foyer"); else if (i == 1) d.addProperty("velika", -5); else if (i == 2) d.addProperty("x", 99999999); else d.addProperty("foyerSecondes", 0);
			int avant = ctx.computeOnClient(mc -> Menus.ignores());
			dire(ctx, monde, message(2, "retour", d)); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1, "abîmé " + i);
		}
		demande(); ctx.getInput().pressKey(GLFW.GLFW_KEY_L); ctx.waitTicks(4);
		vrai(ouvert(ctx).isEmpty(), "L referme"); attendre(a("fermer", ""), "fermer");

		// Séraphine : l'onglet des familiers d'emblée
		JsonObject c = donnees("compagnons"); c.addProperty("onglet", "familiers");
		dire(ctx, monde, message(1, "compagnons", c)); ctx.waitTicks(12); ctx.takeScreenshot("retour-familiers");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); demande();

		// la leçon d'Élise : ses vraies touches
		JsonObject r = donnees("dialogue").getAsJsonObject("sangles"); r.addProperty("j", 1500);
		JsonArray t = new JsonArray();
		for (String[] s : new String[][] { { "{touche:profil}", "16766574" }, { ", c'est ton profil. ", "-1" }, { "{touche:montures}", "16766574" }, { ", tes montures. ", "-1" }, { "{touche:retour}", "16766574" }, { ", pour rentrer. {touche:Rien !} reste écrit.", "-1" } }) {
			JsonArray q = new JsonArray(); q.add(new JsonPrimitive(s[0])); q.add(Integer.parseInt(s[1])); q.add(0); t.add(q);
		}
		r.add("texte", t);
		dire(ctx, monde, message(1, "dialogue", r)); ctx.waitTicks(4); ctx.getInput().pressKey(GLFW.GLFW_KEY_SPACE); ctx.waitTicks(10); ctx.takeScreenshot("retour-lecon");
		dire(ctx, monde, message(0, "dialogue", new JsonObject())); demande();
		boutons(ctx, monde, 0);
	}
}
