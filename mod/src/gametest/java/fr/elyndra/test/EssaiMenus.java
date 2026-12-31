package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Serveur;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.zip.DeflaterOutputStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import org.lwjgl.glfw.GLFW;

/**
 * Les menus ouverts par le serveur, dans le vrai jeu, avec de vraies données prises sur un vrai Paper (src/gametest/resources/essais/).
 * Un menu de plus : une ligne dans tout(), et sa méthode. ELYNDRA_ESSAI_VOTES=menu-<nom> n'essaie que celui-là.
 */
final class EssaiMenus {
	private EssaiMenus() {}
	/** Ce que le mod a demandé, en JSON. */
	static final List<String> demandes = Collections.synchronizedList(new ArrayList<>());
	/** Le mod se présente trois fois par connexion : seul le premier mot compte comme une demande. */
	private static final List<String> saluts = Collections.synchronizedList(new ArrayList<>());
	private static boolean pret;

	/** Les menus partagés entre les machines de mod.yml (à durée égale : « début » dans le journal donne l'heure de chacun). menus-c joue tout le reste, donc aussi un menu oublié ici. */
	static final Map<String, List<String>> PARTS = Map.of(
		"menus-a", List.of("infos", "ombre", "grimoire", "amis"),
		"menus-b", List.of("profil", "bulles", "activites", "details"),
		"menus-c", List.of(),
		"menus-d", List.of("voies", "sorts", "combat", "retour"),
		"menus-e", List.of("compagnons", "3d", "forge", "cadeaux"),
		"menus-f", List.of("ville", "marchands", "banque"),
		"menus-g", List.of("ambiances", "personnes", "insectes"),
		"menus-h", List.of("cosmo", "courrier", "chat", "apparence", "voyages"),
		"menus-i", List.of("dialogue", "voie", "garde", "annonces"),
		"menus-j", List.of("glyphes", "petits", "annonces2"));
	private static boolean joue(String quoi, String nom) {
		boolean oui = switch (quoi) { case "menus" -> true; case "menus-c" -> PARTS.values().stream().noneMatch(l -> l.contains(nom)); case "menu-decors" -> List.of("forge", "glyphes", "ville", "banque", "courrier", "voyages", "voie", "decors").contains(nom); default -> PARTS.containsKey(quoi) ? PARTS.get(quoi).contains(nom) : quoi.equals("menu-" + nom); };
		if (oui) ElyndraClient.LOG.info("[Essai menus] début : {}", nom);
		return oui;
	}

	static void tout(ClientGameTestContext ctx, String quoi) {
		if (!pret) { pret = true; EssaiMenuChat.preparer(); ServerPlayNetworking.registerGlobalReceiver(Serveur.Menu.TYPE, (m, c) -> { String s = new String(m.octets(), StandardCharsets.UTF_8); if (s.startsWith("{\"menus\"")) { saluts.add(s); if (saluts.size() > 1) return; } if (!EssaiModele3D.recu(s, c.player())) demandes.add(s); }); }
		demandes.clear(); saluts.clear();
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			for (String c : new String[] { "gamerule minecraft:spawn_mobs false", "time set 13000", "weather clear", "fill -8 -61 -5 9 -61 12 minecraft:spruce_planks", "fill -8 -60 -5 9 -55 12 minecraft:spruce_planks hollow", "fill -7 -60 11 8 -57 11 minecraft:bookshelf",
				"fill -2 -60 1 3 -60 8 minecraft:red_carpet", "setblock -3 -57 6 minecraft:lantern", "setblock 4 -57 6 minecraft:lantern", "setblock 0 -57 3 minecraft:lantern", "tp @a 0.5 -60 0.5 0 0" }) ordre(monde, c);
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
			ecran(ctx, 1920, 1080, 4);
			ctx.waitTicks(20);
			vrai(demandes.size() == 1 && demandes.get(0).contains("\"menus\":[\"grimoire\""), "le mod n'annonce pas ses menus : " + demandes);
			if (joue(quoi, "infos")) EssaiMenuInfos.tout(ctx, monde);   // en premier : elle vérifie ce qui se passe avant que le serveur connaisse /activites
			if (joue(quoi, "ombre")) EssaiMenuOmbre.tout(ctx, monde);   // tôt : elle compare des couleurs, il faut un personnage que rien n'a encore habillé
			if (joue(quoi, "grimoire")) grimoire(ctx, monde);
			if (joue(quoi, "amis")) EssaiMenuAmis.tout(ctx, monde);
			if (joue(quoi, "compagnons")) EssaiMenuCompagnons.essayer(ctx, monde);
			if (joue(quoi, "3d")) EssaiModele3D.essai(ctx, monde);
			if (joue(quoi, "forge")) EssaiMenuForge.tout(ctx, monde);
			if (joue(quoi, "glyphes")) EssaiMenuGlyphes.tout(ctx, monde);
			if (joue(quoi, "profil")) EssaiMenuProfil.tout(ctx, monde);
			if (joue(quoi, "cosmo")) EssaiCosmetiques.tout(ctx, monde);
			if (joue(quoi, "bulles")) EssaiBulles.tout(ctx, monde);
			if (joue(quoi, "ville")) EssaiMenuVille.essai(ctx, monde);
			if (joue(quoi, "activites")) EssaiMenuActivites.tout(ctx, monde);
			if (joue(quoi, "marchands")) EssaiMenuMarchands.tout(ctx, monde);
			if (joue(quoi, "ambiances")) EssaiAmbiances.tout(ctx, monde);
			if (joue(quoi, "dialogue")) EssaiDialogue.tout(ctx, monde);
			if (joue(quoi, "retour")) EssaiRetour.tout(ctx, monde);
			if (joue(quoi, "combat")) EssaiCombat.tout(ctx, monde);
			if (joue(quoi, "sorts")) EssaiSorts.tout(ctx, monde);
			if (quoi.startsWith("menu-voie-")) { EssaiVoies.seule(ctx, monde, quoi.substring(10)); return; }
			if (joue(quoi, "voies")) EssaiVoies.tout(ctx, monde);
			if (quoi.equals("menu-shaders")) { EssaiSorts.shaders(ctx, monde); return; }
			if (joue(quoi, "personnes")) EssaiPersonnes.tout(ctx, monde);
			if (joue(quoi, "banque")) EssaiMenuBanque.tout(ctx, monde);
			if (joue(quoi, "details")) EssaiMenuDetails.tout(ctx, monde);
			if (joue(quoi, "courrier")) EssaiMenuCourrier.tout(ctx, monde);
			if (joue(quoi, "chat")) EssaiMenuChat.tout(ctx, monde);
			if (joue(quoi, "apparence")) EssaiMenuApparence.tout(ctx, monde);
			if (joue(quoi, "voyages")) EssaiMenuVoyages.tout(ctx, monde);
			if (joue(quoi, "voie")) EssaiMenuVoie.tout(ctx, monde);
			if (joue(quoi, "decors")) EssaiDecors.tout(ctx, monde);
			if (joue(quoi, "cadeaux")) EssaiMenuCadeaux.tout(ctx, monde);
			if (joue(quoi, "garde")) EssaiMenuGarde.tout(ctx, monde);
			if (joue(quoi, "insectes")) EssaiMenuInsectes.tout(ctx, monde);
			if (joue(quoi, "petits")) EssaiMenuPetits.tout(ctx, monde);
			if (joue(quoi, "quetes")) EssaiMenuQuetes.tout(ctx, monde);
			if (joue(quoi, "annonces")) EssaiMenuAnnonces.tout(ctx, monde);
			if (joue(quoi, "annonces2")) EssaiMenuAventuriers.tout(ctx, monde);
			if (joue(quoi, "succes")) EssaiMenuSucces.tout(ctx, monde);
			abimes(ctx, monde);
		}
		ElyndraClient.LOG.info("[Essai menus] tout est bon");
	}

	// ---- aides
	static JsonObject donnees(String nom) {
		try (InputStream in = EssaiMenus.class.getResourceAsStream("/essais/" + nom + ".json")) { return JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject(); }
		catch (IOException e) { throw new UncheckedIOException(e); }
	}
	static byte[] message(int genre, String menu, JsonObject d) {
		JsonObject o = new JsonObject();
		o.addProperty("m", menu);
		o.add("d", d);
		return brut(genre, o.toString());
	}
	static byte[] brut(int genre, String s) {
		ByteArrayOutputStream b = new ByteArrayOutputStream();
		b.write(1);
		b.write(genre);
		try (DeflaterOutputStream z = new DeflaterOutputStream(b)) { z.write(s.getBytes(StandardCharsets.UTF_8)); } catch (IOException e) { throw new UncheckedIOException(e); }
		return b.toByteArray();
	}
	/** genre : 0 fermer, 1 ouvrir, 2 mettre à jour, 3 un mot. */
	static void dire(ClientGameTestContext ctx, TestSingleplayerContext monde, byte[] m) {
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Menu(m))));
		ctx.waitTicks(6);
	}
	static String ouvert(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> Menus.ouvert()); }
	static void clic(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		vrai(m != null, "pas de bouton « " + nom + " » dans « " + ouvert(ctx) + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(5);
	}
	/** La seule demande partie depuis la dernière fois, vide s'il n'y en a pas. */
	static String demande() { synchronized (demandes) { String s = String.join(" ", demandes); demandes.clear(); return s; } }
	static void attendre(String voulu, String souci) { String d = demande(); vrai(voulu.isEmpty() ? d.isEmpty() : JsonParser.parseString(d.isEmpty() ? "{}" : d).equals(JsonParser.parseString(voulu)), souci + " : " + d); }
	/** Le menu tient à l'écran à toutes les tailles courantes ; une capture de chaque. */
	static void tailles(ClientGameTestContext ctx, String nom, String bas) {
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 }, { 3440, 1440, 4 } }) {
			ecran(ctx, t[0], t[1], t[2]);
			ctx.waitTicks(6);
			ctx.takeScreenshot(nom + "-t-" + t[0]);
			double[] z = ctx.computeOnClient(mc -> Menus.milieu(bas)), c = ctx.computeOnClient(mc -> Menus.milieu("croix"));
			vrai(z != null && z[1] * t[2] < t[1] - 6 && c != null && c[1] > 2, "« " + bas + " » ou la croix sort de l'écran en " + t[0]);
		}
		ecran(ctx, 1920, 1080, 4);
		ctx.waitTicks(6);
	}

	// ---- un par menu
	private static void grimoire(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		JsonObject feu = donnees("grimoire-feu"), soin = donnees("grimoire-soin");
		dire(ctx, monde, message(1, "grimoire", feu)); ctx.waitTicks(6);
		vrai(ouvert(ctx).equals("grimoire"), "le grimoire ne s'ouvre pas");
		ctx.takeScreenshot("grimoire-1");
		clic(ctx, "sort.meteore"); attendre("", "choisir un sort ne demande rien"); ctx.takeScreenshot("grimoire-2-meteore");
		clic(ctx, "equiper"); attendre("", "trois places prises, rien ne part");
		clic(ctx, "sort.phenix"); ctx.takeScreenshot("grimoire-3-pas-encore"); clic(ctx, "equiper"); attendre("", "un sort pas appris ne part pas");
		clic(ctx, "place.2"); clic(ctx, "equiper"); attendre("{\"x\":\"mur_de_flammes\",\"m\":\"grimoire\",\"a\":\"equiper\"}", "retirer le mur");
		clic(ctx, "sort.boule_de_feu"); clic(ctx, "ameliorer"); attendre("{\"x\":\"boule_de_feu\",\"m\":\"grimoire\",\"a\":\"ameliorer\"}", "améliorer la boule de feu");
		JsonObject mot = new JsonObject(); mot.addProperty("t", "Ta barre est pleine : retire d'abord un sort"); mot.addProperty("bien", false);
		dire(ctx, monde, message(3, "grimoire", mot)); ctx.takeScreenshot("grimoire-4-mot");
		clic(ctx, "apart.foyer"); ctx.takeScreenshot("grimoire-5-foyer"); clic(ctx, "apart.rappel"); ctx.takeScreenshot("grimoire-6-rappel"); demande();
		ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN); ctx.waitTicks(2); ctx.getInput().scroll(-1); ctx.waitTicks(2);
		tailles(ctx, "grimoire", "equiper");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		attendre("{\"m\":\"grimoire\",\"a\":\"fermer\"}", "fermer le dit au serveur");
		soin.addProperty("choix", "rayon_purificateur");
		dire(ctx, monde, message(1, "grimoire", soin)); ctx.waitTicks(6); ctx.takeScreenshot("grimoire-7-lumiere");
		dire(ctx, monde, message(0, "grimoire", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas le grimoire"); attendre("", "fermé par le serveur, rien à lui dire");
	}

	/** Un message abîmé ne ferme rien, ne change rien, ne fait rien planter. */
	private static void abimes(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		JsonObject bon = donnees("grimoire-feu");
		dire(ctx, monde, message(1, "grimoire", bon));
		int avant = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject sans = bon.deepCopy(); sans.remove("sorts");
		JsonObject faux = bon.deepCopy(); faux.addProperty("niveau", -4);
		byte[] coupe = message(2, "grimoire", bon);
		byte[][] l = { {}, { 1 }, { 2, 1, 0 }, { 1, 1, 5, 5, 5 }, java.util.Arrays.copyOf(coupe, coupe.length / 2), message(1, "inconnu", bon), message(9, "grimoire", bon), message(2, "grimoire", sans), message(2, "grimoire", faux), brut(1, "[]"), brut(1, "{\"m\":\"grimoire\"}"), brut(1, "[".repeat(200000)), new byte[300000] };
		for (byte[] m : l) dire(ctx, monde, m);
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + l.length && ouvert(ctx).equals("grimoire"), "un message abîmé est passé : " + (ctx.computeOnClient(mc -> Menus.ignores()) - avant) + " sur " + l.length);
		dire(ctx, monde, message(0, "grimoire", new JsonObject()));
		demande();
	}
}
