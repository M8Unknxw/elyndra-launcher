package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;

import com.google.gson.JsonObject;
import fr.elyndra.client.EcranInterface;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.Panneau;
import fr.elyndra.client.Serveur;
import fr.elyndra.client.Votes;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.Commands;
import org.lwjgl.glfw.GLFW;

/** Les nouvelles à droite de l'écran (cartes et petites lignes), le bouton « Activités », sa carte de découverte, et Noël dans « En ce moment ». Messages pris sur un vrai Paper. */
final class EssaiMenuInfos {
	private EssaiMenuInfos() {}
	private static final AtomicInteger ouvertures = new AtomicInteger();
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static JsonObject vrais;
	private static int id = 1000;

	private static final java.util.List<String> soucis = new java.util.ArrayList<>();
	/** Un souci n'arrête pas l'essai : tout est essayé et photographié, et tout est dit à la fin. */
	private static void vrai(boolean oui, String souci) { if (oui) return; soucis.add(souci); fr.elyndra.client.ElyndraClient.LOG.error("[Essai infos] SOUCI {}", souci); }
	private static void envoyer(String x) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Notif(x.getBytes(StandardCharsets.UTF_8))))); ctx.waitTicks(3); }
	/** Un vrai message du serveur, par son nom dans infos.json. */
	private static void vraie(String nom) { JsonObject o = vrais.getAsJsonObject(nom).deepCopy(); o.addProperty("i", ++id); envoyer(o.toString()); }
	private static void info(String famille, String paquet, String nom, String texte, String detail, String plusieurs) {
		JsonObject o = new JsonObject();
		o.addProperty("i", ++id); o.addProperty("t", "info"); o.addProperty("f", famille); o.addProperty("g", paquet); o.addProperty("n", nom); o.addProperty("v", texte); o.addProperty("d", detail); o.addProperty("p", plusieurs); o.addProperty("s", 0);
		envoyer(o.toString());
	}
	private static int[] etat() { return ctx.computeOnClient(mc -> Notifs.etat()); }
	private static String[] dites() { return ctx.computeOnClient(mc -> Notifs.nouvelles()); }
	private static void vider() { ctx.runOnClient(mc -> Notifs.vider()); ctx.waitTicks(2); }
	private static void photo(String nom) { ctx.waitTicks(14); ctx.takeScreenshot("infos-" + nom); }
	private static void souris(int[] m) { int k = ctx.computeOnClient(mc -> (int) mc.getWindow().getGuiScale()); ctx.getInput().setCursorPos(m[0] * k + 1, m[1] * k + 1); ctx.waitTicks(3); }
	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(4); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		vrais = donnees("infos");
		demande();
		vider();
		// sans le menu sur le serveur : ni bouton, ni carte de découverte
		ctx.waitTicks(4);
		vrai(ctx.computeOnClient(mc -> Notifs.milieuActivites())[2] == 0, "le bouton Activités est là sans le menu");
		ctx.runOnClient(mc -> Notifs.decouverteEssai()); ctx.waitTicks(30);
		vrai(etat()[0] == 0, "la découverte arrive sans le menu");

		quetes(true);
		monde.getServer().runOnServer(q -> {
			q.getCommands().getDispatcher().register(Commands.literal("activites").executes(x -> { ouvertures.incrementAndGet(); return 1; }));
			q.getPlayerList().getPlayers().forEach(p -> q.getCommands().sendCommands(p));
		});
		// la carte de découverte, une seule fois
		ctx.waitTicks(30);
		vrai(etat()[0] == 1 && dites()[2].startsWith("I ouvre tes activités"), "pas de carte de découverte : " + Arrays.toString(dites()));
		photo("1-decouverte");
		ctx.waitTicks(90);
		vider();
		ctx.waitTicks(230);
		vrai(etat()[0] == 0, "la découverte revient");
		photo("1-bouton");
		// la touche, puis le clic, souris libre
		ctx.getInput().pressKey(GLFW.GLFW_KEY_I); ctx.waitTicks(6);
		// aucune autre touche du jeu ni du mod au même endroit (key.debug : seulement avec F3 tenue)
		String pareilles = ctx.computeOnClient(mc -> { var k = Arrays.stream(mc.options.keyMappings).filter(x -> x.getName().equals("key.elyndra.activites")).findFirst().get(); return String.join(" ", Arrays.stream(mc.options.keyMappings).filter(x -> x != k && !x.getName().startsWith("key.debug.") && x.getDefaultKey().equals(k.getDefaultKey())).map(x -> x.getName()).toList()); });
		vrai(pareilles.isEmpty(), "la touche sert déjà : " + pareilles);
		vrai(ouvertures.get() == 1, "I n'ouvre pas les activités : " + ouvertures);
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false)); ctx.waitTicks(4);
		souris(ctx.computeOnClient(mc -> Notifs.milieuActivites())); ctx.takeScreenshot("infos-1-survol");
		ctx.getInput().pressMouse(0); ctx.waitTicks(6);
		vrai(ouvertures.get() == 2, "le clic n'ouvre pas les activités : " + ouvertures);
		ctx.setScreen(() -> null); ctx.waitTicks(3);
		// quêtes rangées : le bouton reste, en petit
		ctx.runOnClient(mc -> Panneau.basculer()); ctx.waitTicks(20);
		vrai(ctx.computeOnClient(mc -> Notifs.milieuActivites())[2] > 0, "quêtes rangées, plus de bouton"); ctx.takeScreenshot("infos-1-range");
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false)); ctx.waitTicks(4);
		souris(ctx.computeOnClient(mc -> Notifs.milieuActivites())); ctx.takeScreenshot("infos-1-range-survol"); ctx.setScreen(() -> null);
		ctx.runOnClient(mc -> Panneau.basculer()); ctx.waitTicks(20);
		// la touche changée se lit partout
		ctx.runOnClient(mc -> { for (var k : mc.options.keyMappings) if (k.getName().equals("key.elyndra.activites")) k.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F6)); net.minecraft.client.KeyMapping.resetMapping(); Notifs.decouverteEssai(); });
		ctx.waitTicks(20);
		vrai(dites()[2].startsWith("F6 ouvre"), "la carte ne suit pas la touche : " + dites()[2]); photo("1-touche-f6");
		ctx.runOnClient(mc -> { for (var k : mc.options.keyMappings) if (k.getName().equals("key.elyndra.activites")) k.setKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN); net.minecraft.client.KeyMapping.resetMapping(); Notifs.vider(); Notifs.decouverteEssai(); });
		ctx.waitTicks(20); photo("1-sans-touche");
		ctx.runOnClient(mc -> { for (var k : mc.options.keyMappings) if (k.getName().equals("key.elyndra.activites")) k.setKey(k.getDefaultKey()); net.minecraft.client.KeyMapping.resetMapping(); });
		ctx.waitTicks(80); vider();

		// ses gains, son groupe, ce qui se passe
		vraie("maitrise"); vraie("demesure"); vraie("velika"); photo("2-gains");
		vrai(etat()[0] == 3 && etat()[1] == 0, "trois cartes : " + Arrays.toString(etat()));
		vider();
		vraie("rejoint"); vrai(dites()[2].contains("a rejoint le groupe"), dites()[2]); photo("2-rejoint");
		vraie("rejoint"); vrai(dites()[2].contains("a rejoint"), "la même, deux fois : " + dites()[2]);
		info("groupe", "rejoint", "Maelis", "a rejoint le groupe", "", "{n} joueurs ont rejoint le groupe"); info("groupe", "rejoint", "Oriane", "a rejoint le groupe", "", "{n} joueurs ont rejoint le groupe");
		vrai(etat()[0] == 1 && dites()[2].equals("3 joueurs ont rejoint le groupe"), "pas regroupé : " + dites()[2]);
		vraie("redemarrage"); photo("2-groupe");
		vrai(dites()[2].startsWith("Redémarrage"), "l'alerte ne passe pas devant : " + dites()[2]);
		// une demande passe devant tout
		envoyer("{\"i\":500,\"t\":\"groupe\",\"n\":\"Lunaria\",\"v\":\"\",\"s\":60,\"q\":false,\"l\":24,\"c\":\"Guérisseur\"}");
		vrai(dites()[2].startsWith("Lunaria t'invite"), "la demande ne passe pas devant : " + dites()[2]);
		for (int i = 0; i < 3; i++) info("gain", "", "", "Nouveau cosmétique : Couronne des Noces numéro " + i, "Dans ta garde-robe, depuis ton profil", "");
		photo("2-pleine");
		ctx.waitTicks(200);
		// les gains vus vont dans la cloche sans la faire briller, le groupe non
		vider(); vraie("maitrise"); vraie("rejoint"); ctx.waitTicks(190);
		vrai(etat()[0] == 0 && etat()[1] == 1 && etat()[2] == 0, "après coup : " + Arrays.toString(etat()));

		// les petites lignes : sans son, jamais dans la cloche
		vider(); int sons = etat()[3];
		vraie("peche"); vraie("menage"); photo("3-lignes");
		vrai(dites()[0].equals("2") && etat()[0] == 0 && etat()[3] == sons, "lignes : " + Arrays.toString(dites()) + Arrays.toString(etat()));
		info("exploit", "peche", "Isild", "a pêché un poisson légendaire de 8,2 kg", "", "{n} poissons légendaires pêchés"); vrai(dites()[3].equals("2 poissons légendaires pêchés"), dites()[3]);
		info("exploit", "", "UnPseudoTresLong", "a gagné la monture Cerf des brumes argentées dans un coffre", "", ""); vraie("velika"); photo("3-lignes-carte");
		ctx.waitTicks(330);
		vrai(dites()[0].equals("0") && etat()[1] == 1, "les lignes restent : " + Arrays.toString(dites()) + Arrays.toString(etat()));

		// en plein combat : seules demandes et alertes
		vider(); vraie("maitrise"); ctx.runOnClient(mc -> Notifs.combatEssai(true)); ctx.waitTicks(4);
		vraie("rejoint"); vraie("peche"); vraie("redemarrage"); envoyer("{\"i\":501,\"t\":\"duel\",\"n\":\"Kael\",\"v\":\"\",\"s\":60,\"q\":false,\"l\":31}");
		vrai(etat()[0] == 2 && dites()[1].equals("2"), "en combat : " + Arrays.toString(etat()) + Arrays.toString(dites())); photo("4-combat");
		ctx.runOnClient(mc -> Notifs.combatEssai(false)); ctx.waitTicks(4);
		vrai(etat()[0] == 4 && dites()[1].equals("0"), "après le combat : " + Arrays.toString(etat()) + Arrays.toString(dites())); photo("4-apres");
		// un vrai coup reçu
		vider();
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> { p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); var z = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND); z.setPos(p.getX() + 1, p.getY(), p.getZ()); z.setNoAi(true); p.level().addFreshEntity(z); p.hurtServer(p.level(), p.damageSources().mobAttack(z), 1F); }));
		ctx.waitTicks(5); vraie("maitrise");
		vrai(etat()[0] == 0 && dites()[1].equals("1"), "frappé, la carte n'attend pas : " + Arrays.toString(dites()));
		monde.getServer().runOnServer(q -> { q.getCommands().performPrefixedCommand(q.createCommandSourceStack(), "kill @e[type=zombie]"); q.getPlayerList().getPlayers().forEach(p -> p.setGameMode(net.minecraft.world.level.GameType.CREATIVE)); });
		ctx.waitTicks(130); vrai(etat()[0] == 1, "cinq secondes après, elle n'est pas là : " + Arrays.toString(etat()));

		// en donjon : la cloche, sauf le groupe
		vider(); ctx.runOnClient(mc -> Votes.occuperEssai(true)); ctx.waitTicks(4);
		vraie("maitrise"); vraie("rejoint"); vraie("peche");
		vrai(etat()[0] == 1 && etat()[1] == 1 && dites()[0].equals("0"), "en donjon : " + Arrays.toString(etat()) + Arrays.toString(dites()));
		ctx.runOnClient(mc -> Votes.occuperEssai(false));
		// la cloche : les nouvelles se lisent, puis s'en vont ; les demandes restent
		envoyer("{\"i\":502,\"t\":\"ami\",\"n\":\"Kael\",\"v\":\"\",\"s\":0,\"q\":true}"); vraie("part"); ctx.waitTicks(190);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_K); ctx.waitTicks(8); ctx.takeScreenshot("infos-5-cloche"); ctx.getInput().pressKey(GLFW.GLFW_KEY_K); ctx.waitTicks(4);
		vrai(etat()[1] == 1, "la cloche garde ce qui est lu : " + Arrays.toString(etat()));

		// chacun coupe ce qu'il veut
		vider(); for (int i = 0; i < 3; i++) { int n = i; ctx.runOnClient(mc -> Notifs.couperEssai(n, false)); }
		vraie("maitrise"); vraie("velika"); vraie("peche"); vraie("menage"); vraie("rejoint");
		vrai(etat()[0] == 1 && etat()[1] == 1 && etat()[2] == 0 && dites()[0].equals("0"), "coupées : " + Arrays.toString(etat()) + Arrays.toString(dites()));
		for (int i = 0; i < 3; i++) { int n = i; ctx.runOnClient(mc -> Notifs.couperEssai(n, true)); }
		vider();

		// messages abîmés ou piégés
		int[] a = etat();
		for (String x : new String[] { "{\"i\":5,\"t\":\"info\"}", "{\"i\":5,\"t\":\"info\",\"f\":\"rien\",\"v\":\"x\"}", "{\"i\":5,\"t\":\"info\",\"f\":\"decouverte\",\"v\":\"x\"}", "{\"i\":5,\"t\":\"info\",\"f\":\"gain\",\"v\":\"\"}", "{\"i\":-5,\"t\":\"info\",\"f\":\"gain\",\"v\":\"x\"}", "{\"i\":5,\"t\":\"info\",\"f\":\"gain\",\"v\":{}}" }) envoyer(x);
		vrai(etat()[0] == a[0] && etat()[1] == a[1] && etat()[4] == a[4] + 6, "message abîmé : " + Arrays.toString(etat()));
		info("gain", "", "", "§4Un texte beaucoup trop long pour tenir sur une seule ligne, coupé avant de déborder de sa carte", "Et un détail lui aussi très long, qui doit s'arrêter à la deuxième ligne sans jamais sortir du cadre, quoi qu'on y mette dedans", "");
		photo("6-long");

		// petites et grandes fenêtres, et l'anglais
		vraie("peche"); vraie("velika");
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 } }) { ecran(ctx, t[0], t[1], t[2]); vider(); vraie("maitrise"); vraie("velika"); vraie("peche"); photo("7-t-" + t[0]); }
		ecran(ctx, 1920, 1080, 4); vider();
		langue("en_us"); ctx.runOnClient(mc -> Notifs.decouverteEssai()); ctx.waitTicks(20); vraie("maitrise-en"); vraie("peche-en"); photo("7-anglais"); langue("fr_fr"); vider();
		quetes(false);

		// Mon interface : les trois interrupteurs
		ctx.setScreen(() -> new EcranInterface()); ctx.waitTicks(8); photo("8-interface");
		vrai(reglages().indexOf("effets_reduits\":true") < 0, "les effets sont déjà réduits : " + reglages());
		clicInterface("effets"); photo("8-effets"); clicInterface("effets.secousses"); vrai(reglages().contains("secousses\":false"), "la secousse ne se coupe pas : " + reglages()); clicInterface("effets.secousses");
		clicInterface("effets.reduits"); photo("8-effets-reduits"); vrai(reglages().contains("effets_reduits\":true") && reglages().contains("secousses\":true"), "les effets ne se réduisent pas : " + reglages());
		vrai(ctx.computeOnClient(mc -> ((EcranInterface) mc.gui.screen()).zone("effets.secousses")) == null, "la secousse se règle encore avec les effets réduits"); clicInterface("effets.reduits"); vrai(reglages().contains("effets_reduits\":false"), "les effets restent réduits : " + reglages());
		for (int[] t : new int[][] { { 1280, 720, 2 }, { 854, 480, 2 } }) { ecran(ctx, t[0], t[1], t[2]); photo("8-effets-" + t[0]); } ecran(ctx, 1920, 1080, 4);
		ctx.setScreen(() -> null); ctx.waitTicks(4);

		// Activités : Noël et le Nouvel An
		JsonObject d = donnees("activites-noel"); d.addProperty("onglet", 0);
		dire(ctx, monde, message(1, "activites", d)); ctx.waitTicks(20); ctx.takeScreenshot("infos-9-noel");
		double[] z = ctx.computeOnClient(mc -> Menus.milieu("fete.Noël")); vrai(z != null, "Noël n'est pas dans les activités");
		int k = ctx.computeOnClient(mc -> (int) mc.getWindow().getGuiScale()); ctx.getInput().setCursorPos(z[0] * k, z[1] * k); ctx.waitTicks(4); ctx.takeScreenshot("infos-9-noel-survol");
		EssaiMenus.tailles(ctx, "infos-9-noel", "fete.Noël");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_I); ctx.waitTicks(4); vrai(EssaiMenus.ouvert(ctx).isEmpty(), "I ne referme pas les activités"); demande();
		if (!soucis.isEmpty()) throw new AssertionError(String.join("\n", soucis));
	}

	/** Le suivi des quêtes, comme en jeu : une quête suivie. */
	private static void quetes(boolean oui) { byte[] m = Captures.uneQuete(oui); monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(m)))); ctx.waitTicks(6); }

	private static String reglages() { try { return java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("elyndra-interface.json")); } catch (java.io.IOException e) { return ""; } }
	private static void clicInterface(String nom) {
		double[] z = ctx.computeOnClient(mc -> ((EcranInterface) mc.gui.screen()).zone(nom)); vrai(z != null, "absent de « Mon interface » : " + nom); if (z == null) return;
		ctx.getInput().setCursorPos(z[0], z[1]); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(4);
	}
}
