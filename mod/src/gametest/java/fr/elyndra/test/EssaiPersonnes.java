package fr.elyndra.test;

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
import com.google.gson.JsonObject;
import fr.elyndra.client.Ambiance;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ParticleStatus;

/** Celui qui tient la boutique, à côté de sa fenêtre : il arrive, il salue, il parle quand on achète ; sans lui, la fenêtre reste au milieu. Les gestes sont ceux que le serveur envoie vraiment. */
final class EssaiPersonnes {
	private EssaiPersonnes() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	private static String la() { return ctx.computeOnClient(mc -> Menus.personne()); }
	private static double croix() { return ctx.computeOnClient(mc -> Menus.milieu("croix"))[0]; }
	private static void modele(String menu, JsonObject p) { JsonObject d = new JsonObject(); d.add("personne", p); dire(ctx, monde, message(2, menu, d)); }
	private static JsonObject achat(JsonObject d) {
		JsonObject s = d.deepCopy(), f = new JsonObject();
		for (String k : new String[] { "onglet", "achats", "rayons", "tenues", "qui3d" }) s.remove(k);
		f.addProperty("quoi", "achete"); f.addProperty("n", 1); f.addProperty("total", 0); f.addProperty("nom", "");
		s.addProperty("jeton", 90); s.add("fait", f);
		return s;
	}
	private static void temps(long t) { ctx.runOnClient(mc -> Ambiance.montre = t); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		JsonObject tous = donnees("personnes");
		for (String k : tous.keySet()) {
			JsonObject d = tous.getAsJsonObject(k).getAsJsonObject("d"), p = tous.getAsJsonObject(k).getAsJsonObject("p");
			String menu = k.equals("honore") ? "aventuriers" : "marchand";
			dire(ctx, monde, message(1, menu, d)); ctx.waitTicks(14); demande();
			vrai(ouvert(ctx).equals(menu) && la().endsWith("|0.00"), k + " : personne n'est encore là : " + la());
			double seule = croix();
			modele(menu, p); ctx.waitTicks(3); String salut = "";
			for (int i = 0; i < 40 && salut.isEmpty(); i++) { salut = la().split("\\|")[2]; ctx.waitTicks(1); }
			ctx.takeScreenshot("perso-" + k + "-0"); ctx.waitTicks(16);
			vrai(la().endsWith("|1.00") && salut.equals(k.equals("chatnoir") ? "parler" : "salut"), k + " : il n'est pas venu saluer : " + salut + " " + la());
			vrai(Integer.parseInt(la().split("\\|")[3]) > 3, k + " : il n'est pas dessiné : " + la());
			vrai(croix() > seule + 20, k + " : la fenêtre ne lui fait pas de place : " + seule + " " + croix());
			ctx.takeScreenshot("perso-" + k + "-1"); ctx.waitTicks(60); ctx.takeScreenshot("perso-" + k + "-2");
			if (menu.equals("marchand")) {
				clic(ctx, "achat." + d.getAsJsonArray("achats").get(1).getAsJsonObject().get("i").getAsInt()); demande();
				String avant = la();
				dire(ctx, monde, message(2, "marchand", achat(d)));
				String geste = "";
				for (int i = 0; i < 40 && !geste.equals("parler"); i++) { ctx.waitTicks(1); geste = la().split("\\|")[2]; }
				ctx.waitTicks(8);
				vrai(!la().split("\\|")[1].equals(avant.split("\\|")[1]) && geste.equals("parler"), k + " : il ne réagit pas : " + avant + " puis " + la());
				ctx.takeScreenshot("perso-" + k + "-3");
			}
			if (k.equals("seraphine")) tailles(ctx, "perso-seraphine", "principal");
			if (k.equals("honore")) tailles(ctx, "perso-honore", "croix");
		}
		JsonObject s = tous.getAsJsonObject("seraphine"), d = s.getAsJsonObject("d");
		// un clic tombe toujours juste, fenêtre décalée ou non
		dire(ctx, monde, message(1, "marchand", d)); ctx.waitTicks(14); modele("marchand", s.getAsJsonObject("p")); ctx.waitTicks(16); demande();
		clic(ctx, "achat.0"); ctx.waitTicks(12); clic(ctx, "principal"); ctx.waitTicks(12); clic(ctx, "principal");
		attendre("{\"m\":\"marchand\",\"a\":\"acheter\",\"j\":\"7\",\"i\":\"0\",\"n\":\"1\"}", "acheter à côté d'elle");
		ctx.runOnClient(mc -> Menus.modele3dCout()); ctx.waitTicks(60); double us = ctx.computeOnClient(mc -> Menus.modele3dCout()); ElyndraClient.LOG.info("[Personnage] {} us par dessin", us);
		// un morceau que ce pack n'a pas : la fenêtre reste au milieu, rien n'est cassé
		JsonObject manque = s.getAsJsonObject("p").deepCopy(); manque.addProperty("m", "personne_inconnue");
		dire(ctx, monde, message(1, "marchand", d)); ctx.waitTicks(14); double seule = croix(); modele("marchand", manque); ctx.waitTicks(12);
		vrai(la().endsWith("|0.00") && Math.abs(croix() - seule) < 1, "un modèle absent : " + la());
		// abîmé : refusé, et l'écran d'avant reste
		for (int i = 0; i < 4; i++) {
			JsonObject p = s.getAsJsonObject("p").deepCopy();
			JsonArray idle = p.getAsJsonObject("an").getAsJsonArray("idle"), piste = idle.get(1).getAsJsonArray().get(0).getAsJsonArray();
			if (i == 0) idle.set(0, new com.google.gson.JsonPrimitive(-1)); else if (i == 1) piste.set(0, new com.google.gson.JsonPrimitive(999)); else if (i == 2) piste.add(4); else p.remove("os");
			int avant = ctx.computeOnClient(mc -> Menus.ignores());
			modele("marchand", p); ctx.waitTicks(6);
			vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1 && ouvert(ctx).equals("marchand") && la().endsWith("|0.00"), "abîmé " + i + " : " + la());
		}
		// « Particules : minimales » : il est là, il ne bouge pas, ses mots sont entiers
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.MINIMAL));
		dire(ctx, monde, message(1, "marchand", d)); ctx.waitTicks(14); modele("marchand", s.getAsJsonObject("p")); ctx.waitTicks(4); vrai(la().endsWith("|1.00"), "calme : " + la()); ctx.takeScreenshot("perso-calme");
		ctx.runOnClient(mc -> mc.options.particles().set(ParticleStatus.ALL));
		if ("menu-personnes".equals(System.getenv("ELYNDRA_ESSAI_VOTES"))) film(tous);
		demande();
	}

	private static int image;
	/** Son entrée, son salut, un achat : cinq secondes de chacun. */
	private static void film(JsonObject tous) {
		for (String k : List.of("seraphine", "honore", "chatnoir", "barnabe", "potions", "taverne")) {
			JsonObject d = tous.getAsJsonObject(k).getAsJsonObject("d"), p = tous.getAsJsonObject(k).getAsJsonObject("p");
			long t = 1_000_000;
			String menu = k.equals("honore") ? "aventuriers" : "marchand";
			temps(t - 1000);
			dire(ctx, monde, message(1, menu, d)); ctx.waitTicks(16); if (menu.equals("marchand")) clic(ctx, "achat." + d.getAsJsonArray("achats").get(1).getAsJsonObject().get("i").getAsInt()); demande();
			for (int i = 0; i < 165; i++) {
				long q = t + i * 33L;
				temps(q);
				if (i == 8) modele(menu, p);
				if (i > 60 && i < 100) ctx.getInput().setCursorPos(760 + i * 6, 460 + 160 * Math.sin(i / 9.0));
				if (i == 104 && menu.equals("marchand")) dire(ctx, monde, message(2, "marchand", achat(d)));
				ctx.takeScreenshot(String.format("film%04d", image++));
			}
		}
		temps(-1);
	}
}
