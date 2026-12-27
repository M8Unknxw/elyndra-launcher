package fr.elyndra.test;

import fr.elyndra.client.EcranRejoindre;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.IndexPack;
import fr.elyndra.client.PackServeur;
import fr.elyndra.client.Panneau;
import fr.elyndra.client.SourisLibre;
import fr.elyndra.client.PatchnoteScreen;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ReloadInstance;
import fr.elyndra.client.TriPolices;
import fr.elyndra.client.Patchnotes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Ouvre les écrans du mod dans un vrai Minecraft (sans écran, sur GitHub) et prend des captures. */
public class Captures implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
		if (System.getenv("ELYNDRA_ESSAI_PAPER") != null) {
			essaiPaper(ctx);
			return;
		}
		if (System.getenv("ELYNDRA_ESSAI_MENU") != null) {
			essaiMenu(ctx);
			return;
		}
		boolean second = System.getenv("ELYNDRA_ESSAI_DEMARRAGE") != null;
		if (!second) essaiPack(ctx);
		essaiServeur(ctx, second);
		if (second) return;
		essaiVitesse(ctx);
		essaiMesure(ctx);
		essaiPanneau(ctx);
		porteFermee(ctx);
		ecransConnexion(ctx);
		Patchnotes.essai();
		ctx.getInput().resizeWindow(1920, 1080);
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			for (int echelle : new int[] {3, 2, 4}) {
				ctx.runOnClient(mc -> mc.options.guiScale().set(echelle));
				ctx.getInput().resizeWindow(1920, 1081);
				ctx.getInput().resizeWindow(1920, 1080);
				ctx.setScreen(() -> new PatchnoteScreen(0));
				ctx.waitTicks(10);
				ctx.takeScreenshot("patchnote-echelle-" + echelle);
			}
			ctx.runOnClient(mc -> mc.options.guiScale().set(3));
			ctx.getInput().resizeWindow(1920, 1081);
			ctx.getInput().resizeWindow(1920, 1080);
			ctx.setScreen(() -> new PatchnoteScreen(0));
			ctx.waitTicks(5);
			ctx.getInput().setCursorPos(960, 640);
			ctx.getInput().scroll(-20);
			ctx.waitTicks(5);
			ctx.takeScreenshot("patchnote-defile");
			ctx.setScreen(() -> new PatchnoteScreen(2));
			ctx.waitTicks(5);
			ctx.takeScreenshot("patchnote-ancienne");
			// survol du bouton « Plus ancienne » et de la croix (échelle 3 : 640 x 360 points d'interface)
			ctx.setScreen(() -> new PatchnoteScreen(0));
			ctx.waitTicks(8);
			ctx.getInput().setCursorPos(1440, 960);
			ctx.waitTicks(6);
			ctx.takeScreenshot("patchnote-survol");
			// petite fenêtre (1280 x 720, échelle automatique)
			ctx.runOnClient(mc -> mc.options.guiScale().set(0));
			ctx.getInput().resizeWindow(1280, 720);
			ctx.setScreen(() -> new PatchnoteScreen(0));
			ctx.waitTicks(8);
			ctx.takeScreenshot("patchnote-1280");
			ctx.setScreen(() -> null);

			// Écran de chargement d'Elyndra : comme au démarrage (sans fondu), puis comme en rejoignant le serveur (fondu)
			ctx.getInput().resizeWindow(1920, 1080);
			ctx.runOnClient(mc -> mc.gui.setOverlay(new LoadingOverlay(mc, new FausseRecharge(0.62F), e -> {}, false)));
			ctx.waitTicks(90);
			ctx.takeScreenshot("chargement-demarrage");
			ctx.runOnClient(mc -> mc.gui.setOverlay(null));
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> mc.options.guiScale().set(2));
			ctx.getInput().resizeWindow(1280, 720);
			ctx.runOnClient(mc -> mc.gui.setOverlay(new LoadingOverlay(mc, new FausseRecharge(0.35F), e -> {}, true)));
			ctx.waitTicks(60);
			ctx.takeScreenshot("chargement-rejoindre-1280");
			ctx.runOnClient(mc -> mc.gui.setOverlay(null));
			ctx.waitTicks(5);
		}
	}

	/**
	 * Le vrai parcours : un vrai serveur Minecraft qui impose son pack pendant la connexion, comme Elyndra.
	 * Premier lancement : 1re connexion = chargement et copie ; départ et 2e connexion = plus rien à recharger.
	 * Second lancement : pack chargé au démarrage, et rien à recharger dès la 1re connexion.
	 */
	private static void essaiServeur(ClientGameTestContext ctx, boolean second) {
		HttpServer web = null;
		try {
			Path zip = pack(Files.createTempDirectory("elyndra-serveur").resolve("serveur.zip"), "SERVEUR");
			String h = PackServeur.sha1(zip);
			byte[] contenu = Files.readAllBytes(zip);
			web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			web.createContext("/", x -> {
				x.sendResponseHeaders(200, contenu.length);
				try (OutputStream o = x.getResponseBody()) { o.write(contenu); }
			});
			web.start();
			Properties p = new Properties();
			p.setProperty("server-port", "25599");
			p.setProperty("resource-pack", "http://127.0.0.1:" + web.getAddress().getPort() + "/serveur.zip");
			p.setProperty("resource-pack-sha1", h);
			p.setProperty("require-resource-pack", "true");
			boolean precharge = ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains("server/elyndra"));
			ElyndraClient.LOG.info("[Essai serveur] préchargé au démarrage : {}", precharge);
			if (second && Files.exists(PackServeur.dossier.resolve("elyndra-pack"))) throw new AssertionError("l'ancien dossier elyndra-pack est resté");
			if (second && !precharge) throw new AssertionError("le pack du serveur n'a pas été chargé au démarrage");
			int r0 = PackServeur.rechargements, e0 = PackServeur.evites;
			try (TestDedicatedServerContext serveur = ctx.worldBuilder().createServer(p)) {
				rejoindre(ctx);
				if (second) {
					verifier(r0, e0 + 1, "vrai serveur, dès la 1re connexion après un redémarrage du jeu");
				} else {
					ctx.waitFor(mc -> h.equals(PackServeur.retenu()), 1200);
					verifier(r0 + 1, e0, "vrai serveur, 1re connexion");
					quitter(ctx);
					verifier(r0 + 1, e0 + 1, "vrai serveur, départ");
					rejoindre(ctx);
					verifier(r0 + 1, e0 + 2, "vrai serveur, 2e connexion");
				}
				quitter(ctx);
			}
			ElyndraClient.LOG.info("[Essai serveur] tout est bon");
		} catch (IOException e) {
			throw new RuntimeException(e);
		} finally {
			if (web != null) web.stop(0);
		}
	}

	/** Un pack aussi gros que celui d'Elyndra : l'index doit rendre exactement les mêmes fichiers, bien plus vite. */
	/** Un pack qui ressemble à celui d'Elyndra (images, modèles, polices) : que fait le jeu pendant qu'il l'applique ? */
	private static void essaiMesure(ClientGameTestContext ctx) {
		try {
			Path zip = Files.createTempDirectory("elyndra-mesure").resolve("mesure.zip");
			try (OutputStream o = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(o)) {
				ecrire(z, "pack.mcmeta", "{\"pack\":{\"description\":\"Mesure\",\"pack_format\":84,\"supported_formats\":[32,64],\"min_format\":32,\"max_format\":9999}}".getBytes(StandardCharsets.UTF_8));
				byte[] petite = image(32), grande = image(512), police = image(128);
				for (int i = 0; i < 4000; i++) {
					ecrire(z, "assets/essai/textures/item/t" + i + ".png", petite);
					ecrire(z, "assets/essai/models/item/m" + i + ".json", ("{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"essai:item/t" + i + "\"}}").getBytes(StandardCharsets.UTF_8));
					ecrire(z, "assets/essai/items/o" + i + ".json", ("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"essai:item/m" + i + "\"}}").getBytes(StandardCharsets.UTF_8));
				}
				for (int i = 0; i < 80; i++) ecrire(z, "assets/essai/textures/item/g" + i + ".png", grande);
				ecrire(z, "assets/essai/textures/font/p.png", police);
				for (int i = 0; i < 370; i++) {
					StringBuilder c = new StringBuilder();
					for (int y = 0; y < 8; y++) {
						c.append(y > 0 ? ",\"" : "\"");
						for (int x = 0; x < 16; x++) c.append(String.format("\\u%04x", 0xE000 + y * 16 + x));
						c.append('"');
					}
					ecrire(z, "assets/essai/font/f" + i + ".json", ("{\"providers\":[{\"type\":\"bitmap\",\"file\":\"essai:font/p.png\",\"ascent\":7,\"height\":8,\"chars\":[" + c + "]},{\"type\":\"space\",\"advances\":{\" \":4}}]}").getBytes(StandardCharsets.UTF_8));
				}
				// des images ajoutées à la police normale du jeu, une source par image
				StringBuilder d = new StringBuilder("{\"providers\":[");
				for (int i = 0; i < 100; i++) d.append(i > 0 ? "," : "").append("{\"type\":\"bitmap\",\"file\":\"essai:font/p.png\",\"ascent\":7,\"height\":8,\"chars\":[\"").append(String.format("\\u%04x", 0xE800 + i)).append("\"]}");
				ecrire(z, "assets/minecraft/font/default.json", d.append("]}").toString().getBytes(StandardCharsets.UTF_8));
			}
			PackServeur.envoyePar(null);
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().allowServerPacks());
			long debut = System.nanoTime();
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(UUID.randomUUID(), zip));
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null, 6000);
			ElyndraClient.LOG.info("[Essai mesure] pack ressemblant à celui d'Elyndra chargé en {} ms", (System.nanoTime() - debut) / 1000000);
			// après un chargement, l'écran s'efface vite (Minecraft : deux secondes)
			long[] fin = new long[1];
			ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> fin[0] = System.nanoTime()));
			ctx.waitFor(mc -> fin[0] != 0 && mc.gui.overlay() == null, 6000);
			long fondu = (System.nanoTime() - fin[0]) / 1000000;
			ElyndraClient.LOG.info("[Essai mesure] écran de chargement effacé en {} ms", fondu);
			if (fondu > 1500) throw new AssertionError("le fondu de fin est resté long");
			// le tri des polices : même résultat que Minecraft, police par police
			TriPolices.verifier = true;
			boolean[] fait = new boolean[1];
			ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> fait[0] = true));
			ctx.waitFor(mc -> fait[0] && mc.gui.overlay() == null, 6000);
			TriPolices.verifier = false;
			ElyndraClient.LOG.info("[Essai polices] {} polices comparées, {} différentes ; Minecraft {} ms, Elyndra {} ms", TriPolices.compares, TriPolices.differents, TriPolices.nsJeu / 1000000, TriPolices.nsTri / 1000000);
			if (TriPolices.compares < 370 || TriPolices.differents > 0) throw new AssertionError("le tri des polices ne donne pas le même résultat");
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().popAll());
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null, 6000);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	private static void ecrire(ZipOutputStream z, String nom, byte[] contenu) throws IOException {
		z.putNextEntry(new ZipEntry(nom));
		z.write(contenu);
	}

	private static byte[] image(int cote) throws IOException {
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(cote, cote, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < cote; y++) for (int x = 0; x < cote; x++) im.setRGB(x, y, 0xFF000000 | (x * 7 + y * 13) << 8 | (x ^ y));
		java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", o);
		return o.toByteArray();
	}

	private static void essaiVitesse(ClientGameTestContext ctx) {
		try {
			Path zip = Files.createTempDirectory("elyndra-gros").resolve("gros.zip");
			String[] dossiers = { "models/item", "models/block", "textures/essai", "items", "font", "sounds/essai" };
			try (OutputStream o = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(o)) {
				z.putNextEntry(new ZipEntry("pack.mcmeta"));
				z.write("{\"pack\":{\"description\":\"Gros\",\"pack_format\":84,\"supported_formats\":[32,64],\"min_format\":32,\"max_format\":9999},\"overlays\":{\"entries\":[{\"directory\":\"o1\",\"formats\":[42,64],\"min_format\":42,\"max_format\":9999},{\"directory\":\"o2\",\"formats\":[42,64],\"min_format\":42,\"max_format\":9999},{\"directory\":\"o3\",\"formats\":[42,64],\"min_format\":42,\"max_format\":9999},{\"directory\":\"o4\",\"formats\":[42,64],\"min_format\":42,\"max_format\":9999},{\"directory\":\"o5\",\"formats\":[42,64],\"min_format\":42,\"max_format\":9999}]}}".getBytes(StandardCharsets.UTF_8));
				for (int i = 0; i < 24000; i++) {
					String d = dossiers[i % dossiers.length];
					z.putNextEntry(new ZipEntry((i % 50 == 0 ? "o" + (1 + i % 5) + "/" : "") + "assets/essai" + (i % 35) + "/" + d + "/f" + i + ".txt"));
					z.write('x');
				}
			}
			PackServeur.envoyePar(null);
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().allowServerPacks());
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(UUID.randomUUID(), zip));
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null, 6000);
			long[] ms = new long[4];
			List<Set<String>> vus = new ArrayList<>();
			for (int tour = 0; tour < 4; tour++) {
				int n = tour;
				boolean index = tour % 2 == 1;
				if (index && !ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().stream().anyMatch(x -> x.startsWith("server/")))) throw new AssertionError("le gros pack n'est pas chargé");
				IndexPack.actif = index;
				long t = System.nanoTime();
				ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> ms[n] = (System.nanoTime() - t) / 1000000));
				ctx.waitFor(mc -> ms[n] > 0 && mc.gui.overlay() == null, 6000);
				Set<String> s = new TreeSet<>();
				for (String d : new String[] { "models", "textures", "items", "font", "sounds", "blockstates" })
					ctx.runOnClient(mc -> mc.getResourceManager().listResources(d, x -> true).forEach((k, v) -> s.add(k + " " + v.sourcePackId())));
				vus.add(s);
			}
			IndexPack.actif = true;
			ElyndraClient.LOG.info("[Essai vitesse] rechargement avec 24 000 fichiers : {} puis {} ms sans index, {} puis {} ms avec ; {} fichiers trouvés", ms[0], ms[2], ms[1], ms[3], vus.get(0).size());
			if (!vus.get(0).equals(vus.get(1)) || vus.get(0).size() < 20000) throw new AssertionError("l'index ne rend pas les mêmes fichiers");
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().popAll());
			ctx.waitTicks(5);
			ctx.waitFor(mc -> mc.gui.overlay() == null, 6000);
		} catch (IOException e) {
			throw new RuntimeException(e);
		}
	}

	/**
	 * Un vrai serveur Paper (mod/essais/paper) pose la question d'Elyndra à l'entrée.
	 * 1re connexion : la réponse du mod est bonne, on entre. 2e : le serveur refuse, on regarde l'écran que verra un joueur sans launcher.
	 */
	private static void essaiPaper(ClientGameTestContext ctx) {
		ctx.getInput().resizeWindow(1920, 1080);
		porteOuverte(ctx);
		ctx.waitTicks(40);
		ctx.takeScreenshot("paper-entre");
		quitter(ctx);
		connecter(ctx);
		ctx.waitFor(mc -> mc.gui.screen() instanceof DisconnectedScreen, 1200);
		int[][] tailles = { { 1920, 1080, 3 }, { 1280, 720, 2 }, { 854, 480, 2 } };
		for (int[] t : tailles) {
			ctx.runOnClient(mc -> mc.options.guiScale().set(t[2]));
			ctx.getInput().resizeWindow(t[0], t[1] + 1);
			ctx.getInput().resizeWindow(t[0], t[1]);
			ctx.waitTicks(6);
			ctx.takeScreenshot("paper-refus-" + t[0]);
		}
		ctx.setScreen(TitleScreen::new);
		ctx.waitTicks(5);
	}

	/** Le suivi des quêtes : une barre latérale au même nom que celle du serveur, qu'on ferme, qu'on rouvre et sur laquelle on clique. */
	private static void essaiPanneau(ClientGameTestContext ctx) {
		ctx.getInput().resizeWindow(1920, 1080);
		ctx.runOnClient(mc -> mc.options.guiScale().set(3));
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> mc.options.guiScale().set(3));
			ctx.getInput().resizeWindow(1920, 1081);
			ctx.getInput().resizeWindow(1920, 1080);
			var s = monde.getServer();
			String nom = "elyndra_suivi";
			// une autre barre latérale ne doit jamais bouger
			s.runCommand("scoreboard objectives add autre dummy \"Autre tableau\"");
			s.runCommand("scoreboard players set ligne autre 3");
			s.runCommand("scoreboard objectives setdisplay sidebar autre");
			ctx.waitTicks(20);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			ctx.waitTicks(12);
			vrai(ctx.computeOnClient(mc -> !Panneau.present() && Panneau.ouvert()), "J agit sur un autre tableau que celui des quêtes");
			s.runCommand("scoreboard objectives add " + nom + " dummy {text:\"! La liste de Tancrède          \",color:\"#F7C64A\"}");
			s.runCommand("scoreboard objectives modify " + nom + " numberformat blank");
			String[][] l = { { "a", "Parler à Honoré <2/5>", "#DEDEDE" }, { "b", "Rapporte les sangles", "#F1EBA2" }, { "c", "au banquier <0/3>", "#F1EBA2" }, { "d", " ", "#FFFFFF" },
				{ "e", "! Les béliers de Clodomir", "#8FE6B0" }, { "f", "Tondre les béliers <4/8>", "#DEDEDE" }, { "g", "dans le pré du moulin", "#F1EBA2" } };
			for (int i = 0; i < l.length; i++) ligne(s, nom, l[i][0], 50 - i, l[i][1], l[i][2]);
			s.runCommand("scoreboard objectives setdisplay sidebar " + nom);
			ctx.waitFor(mc -> Panneau.present(), 100);
			ctx.waitTicks(25);
			ctx.takeScreenshot("panneau-1-ouvert-premiere-fois");
			ctx.waitTicks(150);
			ctx.takeScreenshot("panneau-2-ouvert");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			for (int i = 1; i < 6; i++) { ctx.waitTicks(1); ctx.takeScreenshot("panneau-3-glisse-" + i); }
			ctx.waitTicks(20);
			vrai(ctx.computeOnClient(mc -> !Panneau.ouvert() && !Panneau.brille()), "J n'a pas fermé le panneau, ou il brille sans raison");
			ctx.takeScreenshot("panneau-4-ferme");
			// la distance change sans arrêt : elle ne doit pas faire briller ; un compteur qui monte, si
			s.runCommand("scoreboard players display name b " + nom + " [{text:\"Rapporte les sangles\",color:\"#F1EBA2\"},{text:\"  120 m\",color:\"#AABEFF\"}]");
			ctx.waitTicks(25);
			vrai(ctx.computeOnClient(mc -> !Panneau.brille()), "la distance fait briller la languette");
			ligne(s, nom, "c", 48, "au banquier <1/3>", "#F1EBA2");
			ctx.waitFor(mc -> Panneau.brille(), 60);
			ctx.waitTicks(6);
			ctx.takeScreenshot("panneau-5-brille");
			ctx.waitTicks(140);
			vrai(ctx.computeOnClient(mc -> !Panneau.brille() && !Panneau.ouvert()), "la languette ne s'arrête pas de briller");
			// Alt tenu : la souris, puis un clic sur la languette ; relâché : la souris repart
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> SourisLibre.active() && !mc.mouseHandler.isMouseGrabbed() && mc.gui.screen() == null), "Alt ne montre pas la souris");
			ctx.takeScreenshot("panneau-6-alt-ferme");
			// souris visible, on marche toujours, et la vue ne bouge pas
			double[] avant = ctx.computeOnClient(mc -> new double[] { mc.player.getX(), mc.player.getZ(), mc.player.getYRot() });
			ctx.getInput().holdKeyFor(GLFW.GLFW_KEY_W, 20);
			double[] apres = ctx.computeOnClient(mc -> new double[] { mc.player.getX(), mc.player.getZ(), mc.player.getYRot() });
			vrai(Math.hypot(apres[0] - avant[0], apres[1] - avant[1]) > 1, "on ne marche plus avec Alt tenu");
			viser(ctx);
			ctx.waitTicks(3);
			ctx.takeScreenshot("panneau-7-alt-survol");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> Panneau.ouvert() && SourisLibre.active() && !mc.mouseHandler.isMouseGrabbed()), "le clic sur la languette n'ouvre pas le panneau");
			ctx.takeScreenshot("panneau-8-alt-ouvert");
			ctx.getInput().setCursorPos(600, 500);
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(3);
			vrai(ctx.computeOnClient(mc -> SourisLibre.active() && Panneau.ouvert() && !mc.options.keyAttack.isDown()), "un clic à côté fait quelque chose");
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> !SourisLibre.active() && mc.mouseHandler.isMouseGrabbed()), "la souris ne revient pas au jeu");
			// frapper, puis Alt, puis lâcher le clic : le bouton ne doit pas rester enfoncé
			ctx.getInput().holdMouse(0);
			ctx.waitTicks(2);
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(3);
			ctx.getInput().releaseMouse(0);
			ctx.waitTicks(2);
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> !mc.options.keyAttack.isDown() && mc.mouseHandler.isMouseGrabbed()), "le clic reste enfoncé");
			// tchat ouvert : la lettre J s'écrit, la languette se clique
			ctx.setScreen(() -> new ChatScreen("", false));
			ctx.waitTicks(8);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			ctx.waitTicks(3);
			vrai(ctx.computeOnClient(mc -> Panneau.ouvert()), "J ferme le panneau pendant qu'on écrit");
			viser(ctx);
			ctx.waitTicks(3);
			ctx.takeScreenshot("panneau-9-tchat");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> !Panneau.ouvert() && mc.gui.screen() instanceof ChatScreen), "le clic dans le tchat ne ferme pas le panneau");
			ctx.setScreen(() -> null);
			ctx.waitTicks(5);
			try {
				String choix = java.nio.file.Files.readString(net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("elyndra-interface.json"));
				vrai(choix.contains("\"quetes\":false"), "le choix du joueur n'est pas gardé : " + choix);
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			// petites et grandes tailles
			int[][] tailles = { { 2560, 1600, 5 }, { 1280, 720, 2 }, { 1920, 1080, 5 } };
			for (boolean ouvert : new boolean[] { false, true }) {
				if (ouvert) ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
				for (int[] t : tailles) {
					ctx.runOnClient(mc -> mc.options.guiScale().set(t[2]));
					ctx.getInput().resizeWindow(t[0], t[1] + 1);
					ctx.getInput().resizeWindow(t[0], t[1]);
					ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
					ctx.waitTicks(12);
					ctx.takeScreenshot("panneau-taille-" + t[0] + "-x" + t[2] + (ouvert ? "-ouvert" : "-ferme"));
					ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
					ctx.waitTicks(4);
				}
			}
			ctx.runOnClient(mc -> mc.options.guiScale().set(3));
			ctx.getInput().resizeWindow(1920, 1080);
		}
	}

	private static void ligne(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, String objectif, String qui, int rang, String texte, String couleur) {
		s.runCommand("scoreboard players set " + qui + " " + objectif + " " + rang);
		s.runCommand("scoreboard players display name " + qui + " " + objectif + " {text:\"" + texte + "\",color:\"" + couleur + "\"}");
	}

	private static void viser(ClientGameTestContext ctx) {
		int[] p = ctx.computeOnClient(mc -> { int[] l = Panneau.languette(); int e = (int) mc.getWindow().getGuiScale(); return new int[] { l[0] * e, l[1] * e }; });
		ctx.getInput().setCursorPos(p[0], p[1]);
	}

	private static void vrai(boolean b, String souci) {
		if (!b) throw new AssertionError(souci);
	}

	private static final int[][] TAILLES_PORTE = { { 1920, 1080, 3 }, { 2560, 1600, 4 }, { 1280, 720, 2 }, { 854, 480, 2 } };

	private static void porte(ClientGameTestContext ctx, String adresse) {
		EcranRejoindre.adresseEssai = adresse;
		// comme le bouton du menu : la liste des serveurs de Minecraft, qui doit devenir la porte
		ctx.setScreen(() -> new JoinMultiplayerScreen(new TitleScreen()));
		ctx.waitTick();
		if (!ctx.computeOnClient(mc -> mc.gui.screen() instanceof EcranRejoindre)) throw new AssertionError("la liste des serveurs s'est ouverte à la place de la porte");
	}

	private static void capturerPorte(ClientGameTestContext ctx, String nom) {
		for (int[] t : TAILLES_PORTE) {
			ctx.runOnClient(mc -> mc.options.guiScale().set(t[2]));
			ctx.getInput().resizeWindow(t[0], t[1] + 1);
			ctx.getInput().resizeWindow(t[0], t[1]);
			ctx.waitTicks(6);
			ctx.takeScreenshot("porte-" + nom + "-" + t[0]);
		}
	}

	/** Le menu du modpack, avec FancyMenu : son bouton « Rejoindre Elyndra » ouvre la porte. */
	private static void essaiMenu(ClientGameTestContext ctx) {
		EcranRejoindre.adresseEssai = "localhost:25598";
		ctx.runOnClient(mc -> mc.options.guiScale().set(2));
		ctx.getInput().resizeWindow(1280, 721);
		ctx.getInput().resizeWindow(1280, 720);
		ctx.setScreen(TitleScreen::new);
		ctx.waitTicks(60);
		ctx.takeScreenshot("menu-modpack");
		titre(ctx);
		ctx.getInput().setCursorPos(640, 414);
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(12);
		ctx.takeScreenshot("menu-porte");
		if (!ctx.computeOnClient(mc -> mc.gui.screen() instanceof EcranRejoindre)) throw new AssertionError("le bouton du menu n'ouvre pas la porte");
		ctx.getInput().setCursorPos(828, 544);
		ctx.waitTicks(3);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(5);
		if (!ctx.computeOnClient(mc -> mc.gui.screen() instanceof TitleScreen)) throw new AssertionError("« Retour » ne ramène pas au menu du modpack");
	}

	private static boolean porteEst(ClientGameTestContext ctx, EcranRejoindre.Etat e) {
		return ctx.computeOnClient(mc -> mc.gui.screen() instanceof EcranRejoindre p && p.etat() == e);
	}

	/** Personne ne répond à cette adresse : « Fermé », et le bouton devient « Actualiser ». */
	private static void porteFermee(ClientGameTestContext ctx) {
		porte(ctx, "localhost:25598");
		ctx.waitFor(mc -> mc.gui.screen() instanceof EcranRejoindre p && p.etat() == EcranRejoindre.Etat.FERME, 400);
		capturerPorte(ctx, "fermee");
		ctx.runOnClient(mc -> ((EcranRejoindre) mc.gui.screen()).agir());
		ctx.waitTicks(40);
		if (!porteEst(ctx, EcranRejoindre.Etat.FERME)) throw new AssertionError("« Actualiser » a quitté la porte");
		ctx.runOnClient(mc -> mc.gui.screen().onClose());
		ctx.waitTicks(3);
		if (!ctx.computeOnClient(mc -> mc.gui.screen() instanceof TitleScreen)) throw new AssertionError("« Retour » ne ramène pas au menu");
	}

	/** Un vrai Paper : « Ouvert », puis « Entrer dans Elyndra » mène dans le monde. */
	private static void porteOuverte(ClientGameTestContext ctx) {
		porte(ctx, "localhost:25599");
		ctx.waitFor(mc -> mc.gui.screen() instanceof EcranRejoindre p && p.etat() == EcranRejoindre.Etat.OUVERT, 400);
		capturerPorte(ctx, "ouverte");
		ctx.getInput().resizeWindow(1920, 1080);
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> ((EcranRejoindre) mc.gui.screen()).agir());
		ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.overlay() == null && mc.gui.screen() == null, 3600);
		ctx.waitTicks(20);
		titre(ctx);
	}

	/** Le nom en haut de la fenêtre, tel que le système l'affiche. */
	private static void titre(ClientGameTestContext ctx) {
		String t = ctx.computeOnClient(mc -> org.lwjgl.glfw.GLFW.glfwGetWindowTitle(mc.getWindow().handle()));
		if (!"Elyndra".equals(t)) throw new AssertionError("titre de la fenêtre : " + t);
		fr.elyndra.client.ElyndraClient.LOG.info("[Elyndra] Titre de la fenêtre : {}", t);
	}

	private static void connecter(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			ServerData s = new ServerData("Essai", "localhost:25599", ServerData.Type.OTHER);
			s.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
			ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(s.ip), s, false, null);
		});
	}

	private static void rejoindre(ClientGameTestContext ctx) {
		connecter(ctx);
		ctx.waitFor(mc -> mc.level != null && mc.player != null && mc.gui.overlay() == null && mc.gui.screen() == null, 3600);
		ctx.waitTicks(20);
	}

	private static void quitter(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> mc.disconnectFromWorld(Component.literal("Essai")));
		ctx.waitFor(mc -> mc.level == null && mc.gui.overlay() == null, 1200);
		ctx.waitTicks(10);
		ctx.setScreen(TitleScreen::new);
		ctx.waitTicks(5);
	}

	/** Les écrans vus en rejoignant le serveur, à plusieurs tailles. */
	private static void ecransConnexion(ClientGameTestContext ctx) {
		int[][] tailles = { { 1920, 1080, 3 }, { 1280, 720, 2 }, { 854, 480, 2 } };
		for (int[] t : tailles) {
			ctx.runOnClient(mc -> mc.options.guiScale().set(t[2]));
			ctx.getInput().resizeWindow(t[0], t[1] + 1);
			ctx.getInput().resizeWindow(t[0], t[1]);
			ctx.runOnClient(mc -> {
				ServerData s = new ServerData("Essai", "10.255.255.1", ServerData.Type.OTHER);
				ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(s.ip), s, false, null);
			});
			ctx.waitTicks(12);
			if (t[0] == 1920) { ctx.getInput().setCursorPos(960, 940); ctx.waitTicks(3); }
			ctx.takeScreenshot("connexion-" + t[0]);
			ctx.clickScreenButton("gui.cancel");
			ctx.waitTicks(5);
			ctx.setScreen(() -> new LevelLoadingScreen(new LevelLoadTracker(), LevelLoadingScreen.Reason.OTHER));
			ctx.waitTicks(4);
			ctx.takeScreenshot("terrain-" + t[0]);
			ctx.setScreen(TitleScreen::new);
			ctx.waitTicks(3);
		}
	}

	/**
	 * Le pack du serveur gardé d'une partie à l'autre (PackServeur et DownloadedPackSourceMixin), sans serveur :
	 * on envoie des packs comme le ferait un serveur et on compte les rechargements.
	 * Second passage (ELYNDRA_ESSAI_DEMARRAGE) : le pack gardé au premier passage doit être chargé dès le démarrage.
	 */
	private static void essaiPack(ClientGameTestContext ctx) {
		try {
			PackServeur.essai = true;
			Path d = Files.createTempDirectory("elyndra-essai");
			Path a = pack(d.resolve("a.zip"), "A"), a2 = pack(d.resolve("a2.zip"), "A"), b = pack(d.resolve("b.zip"), "B");
			String ha = PackServeur.sha1(a), hb = PackServeur.sha1(b);
			if (!ha.equals(PackServeur.sha1(a2)) || ha.equals(hb)) throw new AssertionError("packs d'essai mal construits");
			boolean demarrage = System.getenv("ELYNDRA_ESSAI_DEMARRAGE") != null;
			boolean precharge = ctx.computeOnClient(mc -> mc.getResourcePackRepository().getSelectedIds().contains("server/elyndra"));
			ElyndraClient.LOG.info("[Essai pack] préchargé au démarrage : {} ; dossier {}", precharge, PackServeur.dossier);
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().allowServerPacks());
			int r0 = PackServeur.rechargements, e0 = PackServeur.evites;
			if (demarrage) {
				if (!precharge) throw new AssertionError("le pack gardé n'a pas été chargé au démarrage");
				ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(UUID.randomUUID(), b));
				ctx.waitTicks(40);
				verifier(r0, e0 + 1, "même pack que celui préchargé : rien à recharger");
				ctx.takeScreenshot("pack-demarrage");
				return;
			}
			// 1. Premier envoi : chargement habituel, puis copie gardée
			UUID id = UUID.randomUUID();
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(id, a));
			ctx.waitFor(mc -> ha.equals(PackServeur.retenu()), 2400);
			verifier(r0 + 1, e0, "premier envoi");
			// 2. Le serveur renvoie le même pack (autre fichier, même contenu) : pas de rechargement
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(id, a2));
			ctx.waitTicks(40);
			verifier(r0 + 1, e0 + 1, "même pack");
			// 3. Départ du serveur : le pack reste, pas de rechargement
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().popAll());
			ctx.waitTicks(40);
			verifier(r0 + 1, e0 + 2, "départ");
			// 4. Pack changé : chargement habituel, nouvelle copie
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().pushLocalPack(UUID.randomUUID(), b));
			ctx.waitFor(mc -> hb.equals(PackServeur.retenu()), 2400);
			verifier(r0 + 2, e0 + 2, "pack changé");
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> mc.getDownloadedPackSource().popAll());
			ctx.waitTicks(10);
			ElyndraClient.LOG.info("[Essai pack] tout est bon");
		} catch (IOException e) {
			throw new RuntimeException(e);
		} finally {
			PackServeur.essai = false;
		}
	}

	private static void verifier(int rechargements, int evites, String etape) {
		ElyndraClient.LOG.info("[Essai pack] {} : rechargements {} (attendu {}), évités {} (attendu {})", etape, PackServeur.rechargements, rechargements, PackServeur.evites, evites);
		if (PackServeur.rechargements != rechargements || PackServeur.evites != evites) throw new AssertionError("Essai pack, étape « " + etape + " » : compte inattendu");
	}

	/** Un petit pack de ressources valide : pack.mcmeta (anciens et nouveaux champs) et un fichier qui le distingue. */
	private static Path pack(Path chemin, String marque) throws IOException {
		try (OutputStream o = Files.newOutputStream(chemin); ZipOutputStream z = new ZipOutputStream(o)) {
			ZipEntry m = new ZipEntry("pack.mcmeta");
			m.setTime(0);
			z.putNextEntry(m);
			z.write("{\"pack\":{\"description\":\"Essai Elyndra\",\"pack_format\":15,\"supported_formats\":[15,999],\"min_format\":15,\"max_format\":999}}".getBytes(StandardCharsets.UTF_8));
			ZipEntry t = new ZipEntry("assets/elyndra_essai/marque.txt");
			t.setTime(0);
			z.putNextEntry(t);
			z.write(marque.getBytes(StandardCharsets.UTF_8));
		}
		Files.setLastModifiedTime(chemin, java.nio.file.attribute.FileTime.fromMillis(0));
		return chemin;
	}

	/** Un rechargement qui ne finit jamais, pour garder l'écran de chargement le temps de la capture. */
	private record FausseRecharge(float avancement) implements ReloadInstance {
		@Override
		public CompletableFuture<?> done() {
			return new CompletableFuture<>();
		}

		@Override
		public float getActualProgress() {
			return avancement;
		}
	}
}
