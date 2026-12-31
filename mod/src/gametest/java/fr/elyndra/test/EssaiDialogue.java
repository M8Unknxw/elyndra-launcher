package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Parler à un habitant : le texte s'écrit, on répond à la souris, à la molette ou au clavier, la quête est dans la scène. Les répliques sont celles que le serveur envoie vraiment. */
final class EssaiDialogue {
	private EssaiDialogue() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	/** jeton | réponse regardée | page/pages | écrit | prêt | nom */
	private static String[] la() { return ctx.computeOnClient(mc -> Menus.dialogue()).split("\\|", -1); }
	private static void touche(int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static String choix(int j, int i) { return "{\"m\":\"dialogue\",\"a\":\"choisir\",\"j\":\"" + j + "\",\"i\":\"" + i + "\"}"; }
	private static int j(JsonObject d) { return d.get("j").getAsInt(); }
	private static void montre(JsonObject d) { dire(ctx, monde, message(2, "dialogue", d)); }
	private static void neuf(JsonObject d) { dire(ctx, monde, message(1, "dialogue", d)); }
	private static void pret() { for (int i = 0; i < 400 && !la()[4].equals("true"); i++) { if (la()[3].equals("true") && !la()[2].split("/")[0].equals(String.valueOf(Integer.parseInt(la()[2].split("/")[1]) - 1))) touche(GLFW.GLFW_KEY_SPACE); ctx.waitTicks(2); } vrai(la()[4].equals("true"), "jamais prêt : " + String.join("|", la())); ctx.waitTicks(12); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		JsonObject t = donnees("dialogue"), ren = t.getAsJsonObject("rencontre"), ret = t.getAsJsonObject("quetes-offertes"), q = t.getAsJsonObject("quete"), san = t.getAsJsonObject("sangles");
		demande();
		neuf(ren); ctx.waitTicks(2);
		attendre("{\"m\":\"dialogue\",\"a\":\"vu\"}", "la fenêtre n'a pas dit qu'elle est venue");
		vrai(ouvert(ctx).equals("dialogue") && la()[3].equals("false"), "elle devrait être en train d'écrire : " + String.join("|", la()));
		// trop tôt : ni chiffre ni clic ne répondent
		touche(GLFW.GLFW_KEY_1); attendre("", "une réponse avant la fin du texte");
		ctx.takeScreenshot("dialogue-ecrit");
		touche(GLFW.GLFW_KEY_SPACE); vrai(la()[3].equals("true"), "Espace affiche tout");
		attendre("", "Espace qui affiche tout ne répond pas");
		pret(); ctx.takeScreenshot("dialogue-rencontre");
		// un clic à côté n'engage à rien
		ctx.getInput().setCursorPos(300, 300); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(4); attendre("", "un clic à côté a répondu");
		touche(GLFW.GLFW_KEY_E); vrai(ouvert(ctx).equals("dialogue"), "E ne ferme pas une conversation");
		touche(GLFW.GLFW_KEY_9); attendre("", "la réponse 9 n'existe pas");
		touche(GLFW.GLFW_KEY_2); attendre(choix(j(ren), 1), "la touche 2");
		touche(GLFW.GLFW_KEY_1); attendre("", "une seule réponse à la fois");
		// la suite, sans réponse
		montre(san); ctx.waitTicks(2); demande(); touche(GLFW.GLFW_KEY_SPACE); pret(); ctx.takeScreenshot("dialogue-suite"); demande();
		touche(GLFW.GLFW_KEY_SPACE); attendre(choix(j(san), -1), "la suite");
		// la molette, puis Entrée
		montre(ret); ctx.waitTicks(2); touche(GLFW.GLFW_KEY_SPACE); pret(); demande();
		ctx.getInput().setCursorPos(400, 300); ctx.waitTicks(2);
		ctx.getInput().scroll(-1); ctx.waitTicks(3); ctx.getInput().scroll(-1); ctx.waitTicks(3); vrai(la()[1].equals("2"), "molette vers le bas : " + la()[1]);
		ctx.getInput().scroll(1); ctx.waitTicks(3); vrai(la()[1].equals("1"), "molette vers le haut : " + la()[1]);
		touche(GLFW.GLFW_KEY_UP); touche(GLFW.GLFW_KEY_UP); vrai(la()[1].equals(String.valueOf(ret.getAsJsonArray("choix").size() - 1)), "la liste tourne : " + la()[1]);
		ctx.takeScreenshot("dialogue-reponses");
		touche(GLFW.GLFW_KEY_ENTER); attendre(choix(j(ret), ret.getAsJsonArray("choix").size() - 1), "Entrée");
		// la quête, dans la scène
		montre(q); ctx.waitTicks(2); touche(GLFW.GLFW_KEY_SPACE); pret(); demande(); ctx.takeScreenshot("dialogue-quete");
		clic(ctx, "reponse.0"); attendre(choix(j(q), 0), "accepter à la souris");
		for (int[] e : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 3440, 1440, 4 }, { 2560, 1440, 5 } }) {
			ecran(ctx, e[0], e[1], e[2]); ctx.waitTicks(8);
			ctx.takeScreenshot("dialogue-quete-t-" + e[0]);
			double[] r = ctx.computeOnClient(mc -> Menus.milieu("reponse.2"));
			vrai(r != null && r[1] * e[2] < e[1] - 20 && r[0] * e[2] < e[0], "la réponse 3 sort de l'écran en " + e[0]);
		}
		ecran(ctx, 1920, 1080, 4); ctx.waitTicks(8);
		for (String k : new String[] { "acceptee", "suivi", "rendre", "gardien_cles", "chat_noir" }) { montre(t.getAsJsonObject(k)); ctx.waitTicks(2); touche(GLFW.GLFW_KEY_SPACE); pret(); ctx.takeScreenshot("dialogue-" + k); }
		// un très long texte, vingt réponses : tout reste lisible, page par page
		JsonObject gros = ret.deepCopy(); gros.addProperty("j", 900);
		JsonArray l = new JsonArray();
		for (int i = 0; i < 20; i++) { JsonObject o = new JsonObject(); o.addProperty("t", "Réponse " + (i + 1) + (i % 3 == 0 ? ", et celle-ci est vraiment très longue pour voir si elle passe bien sur deux lignes sans déborder" : "")); o.addProperty("s", "bulle"); l.add(o); }
		gros.add("choix", l); gros.getAsJsonArray("texte").get(0).getAsJsonArray().set(0, new JsonPrimitive("Voici une très longue histoire, avec des mots et encore des mots. ".repeat(12)));
		montre(gros); ctx.waitTicks(2); touche(GLFW.GLFW_KEY_SPACE); vrai(Integer.parseInt(la()[2].split("/")[1]) > 2, "plusieurs pages : " + la()[2]);
		ctx.takeScreenshot("dialogue-long-1"); pret(); demande(); ctx.takeScreenshot("dialogue-long-2");
		for (int i = 0; i < 14; i++) touche(GLFW.GLFW_KEY_DOWN);
		vrai(la()[1].equals("14"), "la quinzième : " + la()[1]); ctx.takeScreenshot("dialogue-long-3");
		// une scène qu'on ne quitte pas
		JsonObject ver = ren.deepCopy(); ver.addProperty("j", 901); ver.addProperty("verrou", true);
		montre(ver); ctx.waitTicks(2); demande(); touche(GLFW.GLFW_KEY_SPACE); vrai(la()[3].equals("false"), "elle ne se passe pas"); touche(GLFW.GLFW_KEY_ESCAPE);
		vrai(ouvert(ctx).equals("dialogue"), "elle ne se quitte pas"); attendre("", "rien n'est demandé");
		// abîmé : refusé, l'écran d'avant reste
		for (int i = 0; i < 5; i++) {
			JsonObject d = ren.deepCopy(); d.addProperty("j", 950 + i);
			if (i == 0) d.addProperty("vite", 0); else if (i == 1) d.addProperty("son", "Pas un son !"); else if (i == 2) d.remove("j"); else if (i == 3) d.addProperty("texte", "non"); else { JsonArray a = new JsonArray(), b = new JsonArray(); b.add("a".repeat(5000)); b.add(-1); b.add(0); a.add(b); d.add("texte", a); }
			int avant = ctx.computeOnClient(mc -> Menus.ignores());
			montre(d); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1 && la()[0].equals("901"), "abîmé " + i + " : " + la()[0]);
		}
		// déjà lue : elle se passe, jusqu'à la première réponse à donner ; jamais lue : non
		JsonObject lu = san.deepCopy(), neuve = san.deepCopy(); lu.addProperty("j", 910); neuve.addProperty("j", 911);
		neuve.getAsJsonArray("texte").get(0).getAsJsonArray().set(0, new JsonPrimitive("Celle-ci, tu ne l'as jamais entendue."));
		montre(lu); ctx.waitTicks(2); demande(); vrai(la()[7].equals("true"), "déjà lue"); touche(GLFW.GLFW_KEY_P); ctx.waitTicks(30);
		attendre(choix(910, -1), "passer va à la suite");
		montre(neuve); ctx.waitTicks(4); demande(); vrai(la()[7].equals("false") && la()[8].equals("false") && la()[3].equals("false"), "une réplique neuve arrête tout : " + String.join("|", la()));
		touche(GLFW.GLFW_KEY_P); ctx.waitTicks(10); attendre("", "une réplique neuve ne se passe pas");
		// l'historique
		montre(ret); ctx.waitTicks(4); touche(GLFW.GLFW_KEY_SPACE); pret(); demande(); touche(GLFW.GLFW_KEY_H); ctx.waitTicks(4); vrai(la()[6].equals("true") && Integer.parseInt(la()[9]) > 8, "l'historique : " + String.join("|", la())); ctx.takeScreenshot("dialogue-historique");
		String ici = la()[1]; for (int i = 0; i < 8; i++) { ctx.getInput().scroll(1); ctx.waitTicks(1); } ctx.takeScreenshot("dialogue-historique-haut"); touche(GLFW.GLFW_KEY_1); touche(GLFW.GLFW_KEY_SPACE);
		vrai(la()[1].equals(ici), "la molette n'y change pas la réponse"); attendre("", "rien ne part pendant qu'on relit"); touche(GLFW.GLFW_KEY_ESCAPE); vrai(la()[6].equals("false") && ouvert(ctx).equals("dialogue"), "Échap ferme l'historique, pas la conversation"); attendre("", "Échap dans l'historique");
		// partir
		demande(); touche(GLFW.GLFW_KEY_ESCAPE); attendre("{\"m\":\"dialogue\",\"a\":\"partir\"}", "partir");
		vrai(ouvert(ctx).equals("dialogue"), "elle attend le serveur");
		dire(ctx, monde, message(0, "dialogue", new JsonObject())); vrai(!ouvert(ctx).equals("dialogue"), "fermée"); ctx.waitTicks(6); demande();
		ctx.takeScreenshot("dialogue-fini");
	}
}
