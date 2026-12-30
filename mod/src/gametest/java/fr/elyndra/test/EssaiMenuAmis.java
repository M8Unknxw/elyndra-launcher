package fr.elyndra.test;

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

/** Amis et groupe : les trois onglets, chaque bouton, les confirmations, l'écriture, une longue liste, les mises à jour par morceaux. Données prises sur un vrai Paper. */
final class EssaiMenuAmis {
	private EssaiMenuAmis() {}

	private static JsonObject qui(JsonObject d, String liste, String nom) { for (var x : liste.equals("membres") ? d.getAsJsonObject("groupe").getAsJsonArray(liste) : liste.equals("amis") ? d.getAsJsonArray(liste) : d.getAsJsonObject("demandes").getAsJsonArray(liste)) if (x.getAsJsonObject().get("n").getAsString().equals(nom)) return x.getAsJsonObject(); throw new AssertionError(nom); }
	private static String voulu(JsonObject d, String liste, String nom, String action) { return "{\"u\":\"" + qui(d, liste, nom).get("u").getAsString() + "\",\"m\":\"amis\",\"a\":\"" + action + "\"}"; }
	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
	}
	private static void mot(ClientGameTestContext ctx, TestSingleplayerContext monde, String t, boolean bien) { JsonObject o = new JsonObject(); o.addProperty("t", t); o.addProperty("bien", bien); dire(ctx, monde, message(3, "amis", o)); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		JsonObject d = donnees("amis"), vide = donnees("amis-vide");
		d.addProperty("onglet", 0);
		dire(ctx, monde, message(1, "amis", d)); ctx.waitTicks(20);
		vrai(ouvert(ctx).equals("amis"), "la fenêtre des amis ne s'ouvre pas");
		survol(ctx, "inviter.Tibor"); ctx.takeScreenshot("amis-1-liste");

		// inviter, profil
		clic(ctx, "inviter.Tibor"); attendre(voulu(d, "amis", "Tibor", "groupe"), "inviter Tibor");
		JsonObject inv = d.deepCopy(), maj = new JsonObject(); qui(inv, "amis", "Tibor").addProperty("invite", true); maj.add("amis", inv.get("amis"));
		dire(ctx, monde, message(2, "amis", maj)); mot(ctx, monde, "Invitation envoyée à Tibor.", true); ctx.takeScreenshot("amis-1-invite");
		clic(ctx, "inviter.Tibor"); attendre("", "déjà invité, rien ne part");
		clic(ctx, "profil.Selene"); attendre("{\"u\":\"" + qui(d, "amis", "Selene").get("u").getAsString() + "\",\"o\":\"0\",\"m\":\"amis\",\"a\":\"profil\"}", "le profil de Selene");
		// retirer : deux temps
		clic(ctx, "retirer.Aubrac"); attendre("", "retirer demande d'abord"); ctx.takeScreenshot("amis-1-retirer");
		clic(ctx, "non"); attendre("", "non"); vrai(!la(ctx, "oui"), "la confirmation reste");
		clic(ctx, "retirer.Aubrac"); clic(ctx, "oui"); attendre(voulu(d, "amis", "Aubrac", "retirer"), "retirer Aubrac");
		// une ligne dépliée : message, bloquer
		clic(ctx, "ami.Maelis"); ctx.takeScreenshot("amis-1-plus"); clic(ctx, "bloquer.Maelis"); attendre("", "bloquer demande d'abord"); ctx.takeScreenshot("amis-1-bloquer"); clic(ctx, "oui"); attendre(voulu(d, "amis", "Maelis", "bloquer"), "bloquer Maelis");
		clic(ctx, "ami.Maelis"); clic(ctx, "message.Maelis"); ctx.getInput().typeChars("On part au Nid, tu viens ?"); ctx.waitTicks(3); ctx.takeScreenshot("amis-1-message");
		touche(ctx, GLFW.GLFW_KEY_ENTER); attendre("{\"u\":\"" + qui(d, "amis", "Maelis").get("u").getAsString() + "\",\"t\":\"On part au Nid, tu viens ?\",\"m\":\"amis\",\"a\":\"message\"}", "le message");
		// ajouter : les lettres ne ferment rien, ce qui n'est pas un pseudo ne s'écrit pas
		clic(ctx, "champ"); ctx.getInput().typeChars("thé e-lo_1"); touche(ctx, GLFW.GLFW_KEY_E); touche(ctx, GLFW.GLFW_KEY_H); vrai(ouvert(ctx).equals("amis"), "une lettre a fermé la fenêtre"); ctx.takeScreenshot("amis-1-pas-trouve");
		touche(ctx, GLFW.GLFW_KEY_BACKSPACE); clic(ctx, "ajouter"); attendre("{\"n\":\"thelo_\",\"m\":\"amis\",\"a\":\"ajouter\"}", "ajouter par pseudo");
		mot(ctx, monde, "Ce joueur n'est jamais venu sur Elyndra.", false); ctx.takeScreenshot("amis-1-refus");
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); vrai(ouvert(ctx).equals("amis") && la(ctx, "ami.Tibor"), "échap vide d'abord le champ"); demande();
		ctx.waitTicks(80);

		// demandes
		clic(ctx, "onglet.1"); attendre("", "changer d'onglet ne demande rien"); ctx.takeScreenshot("amis-2-demandes");
		clic(ctx, "accepter.Isild"); attendre(voulu(d, "recues", "Isild", "accepter"), "accepter");
		clic(ctx, "refuser.Corvin"); attendre(voulu(d, "recues", "Corvin", "refuser"), "refuser");
		clic(ctx, "annuler.Thalia"); attendre(voulu(d, "parties", "Thalia", "annuler"), "annuler");
		clic(ctx, "demande.Corvin"); ctx.takeScreenshot("amis-2-plus"); clic(ctx, "bloquer.Corvin"); clic(ctx, "non"); attendre("", "bloquer, non");

		// groupe
		clic(ctx, "onglet.2"); ctx.takeScreenshot("amis-3-groupe");
		clic(ctx, "exclure.Lunaria"); attendre("", "exclure demande d'abord"); ctx.takeScreenshot("amis-3-exclure"); clic(ctx, "oui"); attendre(voulu(d, "membres", "Lunaria", "exclure"), "exclure");
		clic(ctx, "quitter"); attendre("", "quitter demande d'abord"); ctx.takeScreenshot("amis-3-quitter"); clic(ctx, "oui"); attendre("{\"m\":\"amis\",\"a\":\"quitter\"}", "quitter");
		// la vie change toute seule ; pas le chef : ni exclure, ni inviter ; quelqu'un qu'on ne connaît pas ; à terre ; autre monde
		JsonObject g = d.deepCopy().getAsJsonObject("groupe"), seul = new JsonObject(); seul.add("groupe", g);
		g.addProperty("droit", false);
		JsonObject faux = new JsonObject(); faux.add("groupe", g);
		JsonArray l = g.getAsJsonArray("membres");
		l.get(0).getAsJsonObject().addProperty("etat", 0); l.get(1).getAsJsonObject().addProperty("etat", 3); l.get(1).getAsJsonObject().addProperty("vie", 0); l.get(2).getAsJsonObject().addProperty("etat", 8); l.get(2).getAsJsonObject().addProperty("inconnu", true); l.get(3).getAsJsonObject().addProperty("niv", 0);
		dire(ctx, monde, message(2, "amis", seul)); survol(ctx, "ajouter.Oriane"); ctx.takeScreenshot("amis-3-pas-chef"); vrai(!la(ctx, "exclure.Lunaria") && !la(ctx, "inviterami"), "exclure ou inviter sans être le chef");
		clic(ctx, "ajouter.Oriane"); attendre(voulu(d, "membres", "Oriane", "ajouter"), "ajouter un compagnon du groupe");
		EssaiMenus.tailles(ctx, "amis-groupe", "quitter");
		// un groupe bien plus grand que prévu tient encore
		JsonObject gros = d.deepCopy(); JsonObject gg = gros.getAsJsonObject("groupe"); gg.addProperty("places", 8); for (int i = 0; i < 4; i++) { JsonObject m = gg.getAsJsonArray("membres").get(1 + i % 2).getAsJsonObject().deepCopy(); m.addProperty("n", "Un_Pseudo_Long1" + i); gg.getAsJsonArray("membres").add(m); }
		dire(ctx, monde, message(2, "amis", gros)); clic(ctx, "onglet.2"); ctx.takeScreenshot("amis-3-huit");

		// longue liste
		JsonObject long1 = d.deepCopy(); JsonArray la = long1.getAsJsonArray("amis");
		for (int i = 0; i < 40; i++) { JsonObject a = la.get(6).getAsJsonObject().deepCopy(); a.addProperty("u", new java.util.UUID(7, i).toString()); a.addProperty("n", "Un_Pseudo_Long" + (10 + i)); a.addProperty("vu", new int[] { -1, 0, 12, 300, 1440, 14400 }[i % 6]); la.add(a); }
		long1.addProperty("onglet", 0);
		dire(ctx, monde, message(2, "amis", long1)); demande(); survol(ctx, "ami.Tibor"); ctx.takeScreenshot("amis-4-longue");
		for (int i = 0; i < 60; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(4); ctx.takeScreenshot("amis-4-longue-bas"); vrai(la(ctx, "ami.Un_Pseudo_Long49") && !la(ctx, "ami.Tibor"), "la liste ne défile pas");
		clic(ctx, "retirer.Un_Pseudo_Long49"); clic(ctx, "oui"); vrai(demande().contains(new java.util.UUID(7, 39).toString()), "la dernière ligne ne se clique pas");
		EssaiMenus.tailles(ctx, "amis", "ami.Un_Pseudo_Long49");

		// une partie abîmée ne change rien
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject abime = new JsonObject(); JsonArray casse = d.deepCopy().getAsJsonArray("amis"); casse.get(2).getAsJsonObject().addProperty("u", "pas-un-uuid"); abime.add("amis", casse);
		dire(ctx, monde, message(2, "amis", abime)); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1 && la(ctx, "ami.Un_Pseudo_Long49"), "une liste abîmée est passée");
		touche(ctx, GLFW.GLFW_KEY_H); attendre("{\"m\":\"amis\",\"a\":\"fermer\"}", "H referme");

		// personne, pas de groupe
		dire(ctx, monde, message(1, "amis", vide)); ctx.waitTicks(20); ctx.takeScreenshot("amis-5-aucun-ami");
		touche(ctx, GLFW.GLFW_KEY_RIGHT); ctx.takeScreenshot("amis-5-aucune-demande"); touche(ctx, GLFW.GLFW_KEY_RIGHT);
		JsonObject dem = new JsonObject(); dem.add("demandes", d.get("demandes")); dire(ctx, monde, message(2, "amis", dem)); ctx.takeScreenshot("amis-5-solo");
		clic(ctx, "inviterami"); vrai(la(ctx, "champ"), "inviter un ami mène à la liste");
		dire(ctx, monde, message(0, "amis", new JsonObject())); demande();
	}
}
