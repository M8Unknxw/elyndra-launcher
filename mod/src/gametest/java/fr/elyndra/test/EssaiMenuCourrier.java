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
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.Serveur;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.TagParser;
import org.lwjgl.glfw.GLFW;

/** Le courrier : lire, prendre une chose, une lettre, tout, effacer en deux temps, une longue liste, une lettre bien remplie, rien, illisible. Données prises sur un vrai Paper. */
final class EssaiMenuCourrier {
	private EssaiMenuCourrier() {}
	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(4);
	}
	private static void mot(ClientGameTestContext ctx, TestSingleplayerContext monde, String t, boolean bien) { JsonObject o = new JsonObject(); o.addProperty("t", t); o.addProperty("bien", bien); dire(ctx, monde, message(3, "courrier", o)); }
	/** Les dates du fichier sont des âges ; les objets « @nom », ceux de bulles-objets, mis en octets comme le fait le serveur. */
	private static JsonObject pret(JsonObject d) {
		for (var x : d.getAsJsonArray("lettres")) { JsonObject o = x.getAsJsonObject(); long t = o.get("date").getAsLong(); if (t <= 0) o.addProperty("date", System.currentTimeMillis() + t); }
		if (d.has("ouverte")) for (var x : d.getAsJsonObject("ouverte").getAsJsonArray("pieces")) {
			JsonObject o = x.getAsJsonObject();
			if (!o.has("b") || !o.get("b").getAsString().startsWith("@")) continue;
			try {
				ByteArrayOutputStream b = new ByteArrayOutputStream();
				NbtIo.writeCompressed(TagParser.parseCompoundFully(donnees("bulles-objets").get(o.get("b").getAsString().substring(1)).getAsString()), b);
				o.addProperty("b", Base64.getEncoder().encodeToString(b.toByteArray()));
			} catch (IOException | CommandSyntaxException e) { throw new AssertionError(e); }
		}
		return d;
	}
	private static JsonObject lettre(JsonObject d, int i) { for (var x : d.getAsJsonArray("lettres")) if (x.getAsJsonObject().get("i").getAsInt() == i) return x.getAsJsonObject(); throw new AssertionError(i); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		// la notification, et l'enveloppe dans la fenêtre des amis
		ctx.runOnClient(mc -> Notifs.vider());
		for (String n : new String[] { "2", "1" }) {
			monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Notif(("{\"i\":7,\"t\":\"courrier\",\"n\":\"\",\"v\":\"" + n + "\",\"s\":0,\"q\":false}").getBytes(StandardCharsets.UTF_8)))));
			ctx.waitTicks(25); ctx.takeScreenshot("courrier-0-notif-" + n);
			vrai(ctx.computeOnClient(mc -> Notifs.etat()[0]) == 1, "la notification du courrier n'est pas montrée");
		}
		ctx.runOnClient(mc -> Notifs.vider());
		JsonObject amis = donnees("amis"); amis.addProperty("onglet", 0);
		dire(ctx, monde, message(1, "amis", amis)); vrai(!la(ctx, "courrier"), "une enveloppe sans courrier sur le serveur");
		JsonObject n = new JsonObject(); n.addProperty("lettres", 2); dire(ctx, monde, message(2, "amis", n)); survol(ctx, "courrier"); ctx.takeScreenshot("courrier-0-amis");
		clic(ctx, "courrier"); attendre("{\"m\":\"amis\",\"a\":\"courrier\"}", "l'enveloppe des amis");
		demande();

		JsonObject d = pret(donnees("courrier"));
		dire(ctx, monde, message(1, "courrier", d)); ctx.waitTicks(20); demande();
		vrai(ouvert(ctx).equals("courrier"), "le courrier ne s'ouvre pas");
		ctx.takeScreenshot("courrier-1-votes");
		clic(ctx, "effacer"); attendre("", "effacer une lettre pleine ne part pas"); ctx.takeScreenshot("courrier-1-dabord");
		clic(ctx, "piece.2"); attendre("{\"i\":\"11\",\"k\":\"2\",\"j\":\"5\",\"m\":\"courrier\",\"a\":\"prendre\"}", "prendre une seule chose");
		clic(ctx, "prendre"); attendre("", "la réponse n'est pas là : rien de plus ne part");
		// la clé est prise ; le reste ne tient pas
		JsonObject p = d.deepCopy(); p.addProperty("jeton", 6); p.getAsJsonObject("ouverte").getAsJsonArray("pieces").get(1).getAsJsonObject().addProperty("pris", true);
		dire(ctx, monde, message(2, "courrier", p)); mot(ctx, monde, "Ton sac est plein. Le reste t'attend ici.", false); ctx.takeScreenshot("courrier-1-plein");
		vrai(!la(ctx, "piece.2"), "une chose prise se clique encore");
		clic(ctx, "prendre"); attendre("{\"i\":\"11\",\"j\":\"6\",\"m\":\"courrier\",\"a\":\"prendre\"}", "prendre la lettre entière");
		dire(ctx, monde, message(2, "courrier", p)); ctx.waitTicks(5);
		clic(ctx, "tout"); attendre("{\"j\":\"6\",\"m\":\"courrier\",\"a\":\"tout\"}", "tout prendre");

		// une autre lettre : on la demande, elle arrive ; la bulle d'un objet
		dire(ctx, monde, message(2, "courrier", p)); ctx.waitTicks(5);
		clic(ctx, "lettre.12"); attendre("{\"i\":\"12\",\"j\":\"6\",\"m\":\"courrier\",\"a\":\"lire\"}", "lire une lettre");
		JsonObject v = d.deepCopy(); v.addProperty("jeton", 7); v.add("ouverte", donnees("courrier-ventes")); lettre(v, 12).addProperty("lue", true); lettre(v, 11).addProperty("lue", true); lettre(v, 11).remove("reste"); pret(v);
		dire(ctx, monde, message(2, "courrier", v)); ctx.takeScreenshot("courrier-2-ventes");
		survol(ctx, "piece.3"); ctx.takeScreenshot("courrier-2-bulle"); survol(ctx, "piece.4"); ctx.takeScreenshot("courrier-2-bulle-serveur");
		EssaiMenus.tailles(ctx, "courrier", "prendre"); demande();

		// tout est pris : effacer, en deux temps
		JsonObject f = v.deepCopy(); f.addProperty("jeton", 8); lettre(f, 12).remove("reste"); for (var x : f.getAsJsonObject("ouverte").getAsJsonArray("pieces")) x.getAsJsonObject().addProperty("pris", true);
		dire(ctx, monde, message(2, "courrier", f)); mot(ctx, monde, "C'est à toi !", true); ctx.takeScreenshot("courrier-3-pris");
		clic(ctx, "tout"); clic(ctx, "prendre"); attendre("", "plus rien à prendre, rien ne part");
		clic(ctx, "effacer"); attendre("", "effacer demande d'abord"); ctx.takeScreenshot("courrier-3-effacer"); ctx.waitTicks(10); clic(ctx, "effacer"); attendre("{\"i\":\"12\",\"j\":\"8\",\"m\":\"courrier\",\"a\":\"effacer\"}", "effacer");

		// douze choses, un long texte, soixante lettres
		JsonObject g = pret(donnees("courrier")); g.addProperty("jeton", 9);
		JsonArray ps = g.getAsJsonObject("ouverte").getAsJsonArray("pieces"); for (int i = 0; ps.size() < 12; i++) { JsonObject q = ps.get(i % 5).getAsJsonObject().deepCopy(); q.addProperty("k", 20 + i); if (i == 3) q.addProperty("n", 9999999); if (i == 0) q.addProperty("n", 9999999); ps.add(q); }
		g.getAsJsonObject("ouverte").addProperty("texte", "Une longue lettre, avec beaucoup à dire. ".repeat(19).strip() + "\nDernière ligne.");
		for (int i = 0; i < 56; i++) { JsonObject q = lettre(g, 11 + i % 4).deepCopy(); q.addProperty("i", 100 + i); g.getAsJsonArray("lettres").add(q); }
		dire(ctx, monde, message(2, "courrier", g)); clic(ctx, "lettre.11"); demande(); dire(ctx, monde, message(2, "courrier", g)); ctx.waitTicks(4); ctx.takeScreenshot("courrier-4-pleine");
		survol(ctx, "prendre"); for (int i = 0; i < 30; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(4); ctx.takeScreenshot("courrier-4-texte-bas");
		survol(ctx, "lettre.12"); for (int i = 0; i < 80; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(4); vrai(la(ctx, "lettre.155") && !la(ctx, "lettre.11"), "la liste ne défile pas"); ctx.takeScreenshot("courrier-4-liste-bas");
		EssaiMenus.tailles(ctx, "courrier-pleine", "prendre"); demande();
		touche(ctx, GLFW.GLFW_KEY_UP); touche(ctx, GLFW.GLFW_KEY_DOWN); ctx.waitTicks(10); vrai(demande().contains("\"a\":\"lire\""), "les flèches ne lisent rien");

		// abîmés : rien ne change
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject a1 = g.deepCopy(); lettre(a1, 11).addProperty("i", -3); JsonObject a2 = g.deepCopy(); a2.remove("jeton"); JsonObject a3 = g.deepCopy(); a3.getAsJsonObject("ouverte").getAsJsonArray("pieces").get(0).getAsJsonObject().remove("k");
		for (JsonObject x : new JsonObject[] { a1, a2, a3 }) dire(ctx, monde, message(2, "courrier", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3 && ouvert(ctx).equals("courrier"), "un courrier abîmé est passé");
		JsonObject a4 = pret(donnees("courrier")); a4.getAsJsonObject("ouverte").getAsJsonArray("pieces").get(1).getAsJsonObject().addProperty("b", "pas un objet !"); dire(ctx, monde, message(1, "courrier", a4)); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 3, "un objet illisible doit seulement perdre sa bulle");

		// en anglais
		langue(ctx, "en_us"); ctx.takeScreenshot("courrier-5-anglais"); langue(ctx, "fr_fr"); demande();
		// rien, puis illisible
		JsonObject vide = new JsonObject(); vide.addProperty("jeton", 1); vide.add("lettres", new JsonArray());
		dire(ctx, monde, message(1, "courrier", vide)); ctx.waitTicks(20); ctx.takeScreenshot("courrier-6-vide");
		vide.addProperty("abime", true); dire(ctx, monde, message(2, "courrier", vide)); ctx.takeScreenshot("courrier-6-illisible"); demande();
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); attendre("{\"m\":\"courrier\",\"a\":\"fermer\"}", "fermer le dit au serveur");
	}
	private static void langue(ClientGameTestContext ctx, String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(6); }
}
