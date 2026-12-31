package fr.elyndra.test;

import fr.elyndra.client.EcranInterface;
import fr.elyndra.client.Interface;
import fr.elyndra.client.CarteDonnees;
import fr.elyndra.client.CarteEcran;
import fr.elyndra.client.CarteEssai;
import fr.elyndra.client.Crafts;
import fr.elyndra.client.Cinematique;
import fr.elyndra.client.Coffre;
import fr.elyndra.client.CraftsDonnees;
import fr.elyndra.client.EcranRejoindre;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Groupe;
import fr.elyndra.client.IndexPack;
import fr.elyndra.client.PackServeur;
import fr.elyndra.client.Minicarte;
import fr.elyndra.client.Panneau;
import fr.elyndra.client.Serveur;
import fr.elyndra.client.Notifs;
import fr.elyndra.client.SourisLibre;
import fr.elyndra.client.Sons;
import fr.elyndra.client.Suivi;
import fr.elyndra.client.Votes;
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
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import java.util.zip.ZipOutputStream;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ReloadInstance;
import fr.elyndra.client.TriPolices;
import fr.elyndra.client.Patchnotes;
import fr.elyndra.client.Rencontre;
import fr.elyndra.client.Raccourcis;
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
		if (System.getenv("ELYNDRA_ESSAI_CRAFTS") != null) {
			essaiCrafts(ctx);
			return;
		}
		if (System.getenv("ELYNDRA_ESSAI_CARTE") != null) {
			essaiCarte(ctx);
			essaiPanneau(ctx);                                                 // le suivi des quêtes seul, sans minicarte : rien n'a bougé
			return;
		}
		if (System.getenv("ELYNDRA_ESSAI_VOTES") != null) {
			String quoi = System.getenv("ELYNDRA_ESSAI_VOTES");
			if (quoi.equals("rencontre")) essaiRencontre(ctx, true); else if (quoi.equals("troc")) essaiRencontre(ctx, false); else if (quoi.startsWith("menu")) EssaiMenus.tout(ctx, quoi); else if (quoi.equals("notifs")) essaiNotifs(ctx); else if (quoi.equals("groupe")) essaiGroupe(ctx); else if (quoi.equals("interface")) essaiInterface(ctx); else if (quoi.equals("vrais")) essaiVrais(ctx); else { essaiGroupe(ctx); essaiVotes(ctx); }
			return;
		}
		if (System.getenv("ELYNDRA_ESSAI_SUIVI") != null) {
			essaiSuivi(ctx);
			return;
		}
		// les essais se partagent entre plusieurs machines (mod.yml) ; sans part, tout est joué
		String part = System.getenv("ELYNDRA_ESSAI_PART");
		if (part != null && !List.of("base", "ecrans", "fetes", "interface", "menus-a", "menus-b", "menus-c", "menus-d").contains(part)) throw new AssertionError("part d'essais inconnue : " + part);
		if ("ecrans".equals(part)) { essaiPanneau(ctx); essaiSuivi(ctx); essaiCrafts(ctx); return; }
		if ("fetes".equals(part)) { essaiVotes(ctx); essaiNotifs(ctx); essaiGroupe(ctx); return; }
		if ("interface".equals(part)) { essaiInterface(ctx); essaiVrais(ctx); essaiRencontre(ctx, false); return; }
		if (part != null && part.startsWith("menus-")) { EssaiMenus.tout(ctx, part); return; }
		boolean second = System.getenv("ELYNDRA_ESSAI_DEMARRAGE") != null;
		if (!second) essaiPack(ctx);
		essaiServeur(ctx, second);
		if (second) return;
		essaiVitesse(ctx);
		essaiMesure(ctx);
		if (part == null) {
			essaiPanneau(ctx);
			essaiSuivi(ctx);
			essaiCrafts(ctx);
			essaiVotes(ctx);
			essaiNotifs(ctx);
			essaiGroupe(ctx);
			essaiInterface(ctx);
			essaiVrais(ctx);
			essaiRencontre(ctx, false);
			EssaiMenus.tout(ctx, "menus");
		}
		porteFermee(ctx);
		ecransConnexion(ctx);
		essaiNoteDirect(ctx);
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

	/** Un pack qui rend la pierre invisible, et un autre au nom innocent qui creuse l'ardoise (il n'en reste que le contour, comme les vrais packs X-ray), activés comme le ferait un joueur : l'analyse doit le voir, sans accuser les autres roches. */
	private static void packTransparent(ClientGameTestContext ctx) {
		boolean[] pret = new boolean[1];
		ctx.runOnClient(mc -> {
			java.nio.file.Path f = mc.gameDirectory.toPath().resolve("resourcepacks").resolve("Pierre invisible.zip");
			try {
				java.nio.file.Files.createDirectories(f.getParent());
				var vide = new java.io.ByteArrayOutputStream();
				javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 16, java.awt.image.BufferedImage.TYPE_INT_ARGB), "png", vide);
				try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(f))) {
					z.putNextEntry(new java.util.zip.ZipEntry("pack.mcmeta"));
					z.write("{\"pack\":{\"description\":\"essai\",\"pack_format\":88,\"min_format\":65,\"max_format\":999}}".getBytes());
					z.putNextEntry(new java.util.zip.ZipEntry("assets/minecraft/textures/block/stone.png"));
					z.write(vide.toByteArray());
					z.putNextEntry(new java.util.zip.ZipEntry("assets/minecraft/models/block/dirt.json"));
					z.write("{\"elements\":[],\"textures\":{\"particle\":\"block/dirt\"}}".getBytes());
				}
				try (var z = new java.util.zip.ZipOutputStream(java.nio.file.Files.newOutputStream(f.resolveSibling("FULL HD.zip")))) {
					String mince = "{\"from\":[0,0,%s],\"to\":[16,16,%s],\"faces\":{\"east\":{\"texture\":\"#side\"},\"west\":{\"texture\":\"#side\"},\"up\":{\"texture\":\"#end\"},\"down\":{\"texture\":\"#end\"}}}";
					z.putNextEntry(new java.util.zip.ZipEntry("pack.mcmeta"));
					z.write("{\"pack\":{\"description\":\"X-ray pack d'essai\",\"pack_format\":88,\"min_format\":65,\"max_format\":999}}".getBytes());
					z.putNextEntry(new java.util.zip.ZipEntry("assets/minecraft/blockstates/deepslate.json"));
					z.write("{\"variants\":{\"\":[{\"model\":\"block/creux/ardoise\"},{\"model\":\"block/creux/ardoise\",\"y\":180}]}}".getBytes());
					z.putNextEntry(new java.util.zip.ZipEntry("assets/minecraft/models/block/creux/ardoise.json"));
					z.write("{\"parent\":\"block/creux/cube\",\"textures\":{\"end\":\"block/deepslate_top\",\"side\":\"block/deepslate\"}}".getBytes());
					z.putNextEntry(new java.util.zip.ZipEntry("assets/minecraft/models/block/creux/cube.json"));
					z.write(("{\"parent\":\"block/block\",\"elements\":[" + mince.formatted("0", "0.5") + "," + mince.formatted("15.5", "16") + "]}").getBytes());
				}
			} catch (java.io.IOException e) { throw new AssertionError(e); }
			mc.getResourcePackRepository().reload();
			vrai(mc.getResourcePackRepository().addPack("file/Pierre invisible.zip"), "le pack d'essai n'est pas proposé");
			vrai(mc.getResourcePackRepository().addPack("file/FULL HD.zip"), "le 2e pack d'essai n'est pas proposé");
			mc.reloadResourcePacks().thenRun(() -> pret[0] = true);
		});
		ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
	}

	/**
	 * Un vrai serveur Paper (mod/essais/paper) pose la question d'Elyndra à l'entrée.
	 * 1re connexion : la réponse du mod est bonne, on entre. 2e : le serveur refuse, on regarde l'écran que verra un joueur sans launcher.
	 */
	private static void essaiPaper(ClientGameTestContext ctx) {
		ctx.getInput().resizeWindow(1920, 1080);
		vrai(!PackServeur.vientDe("pirate.fr") && !PackServeur.vientDe("elyndra.mine.fun.pirate.fr") && !PackServeur.vientDe(null) && PackServeur.vientDe("elyndra.mine.fun:25565"), "l'analyse répondrait à un autre serveur");
		packTransparent(ctx);
		porteOuverte(ctx);
		ctx.waitTicks(40);
		ctx.takeScreenshot("paper-entre");
		ctx.waitTicks(140);                                                 // le temps de répondre à l'analyse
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

	// ---- Le suivi façon TERA : les messages du serveur (ElyndraPNJ, SuiviMod), écrits ici de la même façon

	/** Une quête : numéro, genre, état (1 suivie, 2 à rendre), nom, étape, à qui parler, buts « texte|valeur|total », lieu. */
	private record Q(int id, int genre, int etat, String nom, String etape, String qui, String[] buts, int... lieu) {
		Q suivie(boolean oui) { return new Q(id, genre, etat & 2 | (oui ? 1 : 0), nom, etape, qui, buts, lieu); }
	}
	/** Pour EssaiMenuInfos : une quête suivie, ou plus rien. */
	static byte[] uneQuete(boolean oui) { return oui ? suivi(0, new String[0][], new Q(1, 0, 1, "Les béliers de Clodomir", "La laine du moulin", "", new String[] { "Tondre les béliers|4|8" }, 1, 0, -190)) : suivi(0, new String[0][]); }
	private static byte[] suivi(int autres, String[][] entetes, Q... quetes) {
		try (var b = new java.io.ByteArrayOutputStream(); var o = new java.io.DataOutputStream(b)) {
			o.writeByte(1);
			o.writeByte(entetes.length);
			for (String[] x : entetes) { mot(o, x[0]); mot(o, x[1]); o.writeByte(Integer.parseInt(x[2])); o.writeInt(Integer.parseInt(x[3], 16)); mot(o, x[4]); o.writeInt(Integer.parseInt(x[5], 16)); }
			o.writeByte(quetes.length);
			for (Q q : quetes) {
				o.writeInt(q.id); o.writeByte(q.genre); o.writeByte(q.etat); mot(o, q.nom); mot(o, q.etape); mot(o, q.qui); o.writeByte(q.buts.length);
				for (String x : q.buts) { String[] c = x.split("\\|"); mot(o, c[0]); o.writeInt(Integer.parseInt(c[1])); o.writeInt(Integer.parseInt(c[2])); }
				o.writeByte(q.lieu.length == 0 ? 0 : q.lieu[0]);
				for (int i = 1; i < q.lieu.length; i++) o.writeInt(q.lieu[i]);
			}
			o.writeByte(autres);
			return b.toByteArray();
		} catch (IOException e) { throw new AssertionError(e); }
	}
	private static void mot(java.io.DataOutputStream o, String s) throws IOException { byte[] b = s.getBytes(StandardCharsets.UTF_8); o.writeShort(b.length); o.write(b); }

	private static volatile int suivre;
	private static volatile Q[] enCours = new Q[0];

	private static void envoyer(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, byte[] m) {
		s.runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(m))));
		ctx.waitTicks(4);
	}

	/** Le panneau tient dans l'écran, et ne passe pas sur la barre du bas. */
	private static void dansLEcran(ClientGameTestContext ctx, String ou) {
		int[] z = ctx.computeOnClient(mc -> { int[] p = Suivi.zone(-1); return new int[] { p[0], p[1], p[2], p[3], mc.getWindow().getWidth(), mc.getWindow().getHeight(), (int) mc.getWindow().getGuiScale() }; });
		ElyndraClient.LOG.info("[Essai suivi] {} : {}", ou, java.util.Arrays.toString(z));
		vrai(z[0] >= 0 && z[1] >= 0 && z[0] + z[2] <= z[4] && z[1] + z[3] <= z[5], "le suivi sort de l'écran : " + ou);
		vrai(z[0] + z[2] * 0.05 > z[4] / 2.0 + 91 * z[6] || z[1] + z[3] <= z[5] - 40 * z[6], "le suivi passe sur la barre du bas : " + ou);
	}

	private static void pointer(ClientGameTestContext ctx, int n) {
		int[] z = ctx.computeOnClient(mc -> Suivi.zone(n));
		ctx.getInput().setCursorPos(z[0] + z[2] / 2.0, z[1] + z[3] / 2.0);
		ctx.waitTicks(3);
	}

	private static void essaiSuivi(ClientGameTestContext ctx) {
		// le vrai serveur répond pareil : il change la quête suivie, puis renvoie tout, la suivie d'abord
		ServerPlayNetworking.registerGlobalReceiver(Serveur.Suivre.TYPE, (m, c) -> {
			suivre = m.quete();
			Q[] l = new Q[enCours.length];
			for (int i = 0; i < l.length; i++) l[i] = enCours[i].suivie(enCours[i].id == suivre);
			java.util.Arrays.sort(l, java.util.Comparator.comparingInt(q -> q.genre == 0 ? 0 : (q.etat & 1) != 0 ? 1 : 2));
			ServerPlayNetworking.send(c.player(), new Serveur.Quetes(suivi(0, new String[0][], l)));
		});
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); });
		boolean[] pret = new boolean[1];
		ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
		ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			var s = monde.getServer();
			taille(ctx, 1920, 1080, 4);
			s.runCommand("gamerule doDaylightCycle false");
			s.runCommand("time set 12600");
			s.runCommand("execute as @a at @s run tp @s 0 ~ 0 0 0");
			ctx.waitTicks(20);
			vrai(ctx.computeOnClient(mc -> !Suivi.present() && !Panneau.present()), "un panneau s'affiche sans rien recevoir");
			if (!ctx.computeOnClient(mc -> Panneau.ouvert())) { ligneSuivi(s); ctx.waitFor(mc -> Panneau.present(), 100); ctx.getInput().pressKey(GLFW.GLFW_KEY_J); ctx.waitTicks(3); s.runCommand("scoreboard objectives remove elyndra_suivi"); ctx.waitTicks(15); }

			// 1. le croquis (le but est derrière : le joueur regarde vers +z)
			Q a = new Q(1, 0, 1, "La liste de Tancrède", "Le rendez-vous", "", new String[] { "Retrouver Tancrède Brisefer à Velika|0|1" }, 1, 0, -257),
				b = new Q(2, 1, 0, "Avant le commencement", "Celui qui écrit l'Histoire", "", new String[] { "Parler des Registres à Archibald, l'historien|0|1" }, 1, 0, -210),
				c = new Q(3, 2, 0, "Le creuset a faim", "Creuser pour le creuset", "", new String[] { "Extraire du minerai de charbon|0|48" });
			enCours = new Q[] { a, b, c };
			String[][] sans = new String[0][];
			envoyer(ctx, s, suivi(0, sans, a, b, c));
			vrai(ctx.computeOnClient(mc -> Suivi.present() && Panneau.present()), "le suivi reçu ne s'affiche pas");
			ctx.waitTicks(20);
			ctx.takeScreenshot("suivi-01-croquis-aide");
			ctx.waitTicks(140);
			ctx.takeScreenshot("suivi-02-croquis");
			dansLEcran(ctx, "croquis");

			// 2. « ça avance » ; la flèche tourne avec le regard, sans refaire la mise en page
			Q fini = new Q(1, 0, 3, "La liste de Tancrède", "Le rendez-vous", "Tancrède Brisefer", new String[0], 1, -2, 4), c31 = new Q(3, 2, 0, c.nom, c.etape, "", new String[] { "Extraire du minerai de charbon|31|48" });
			envoyer(ctx, s, suivi(0, sans, fini, new Q(2, 1, 0, b.nom, b.etape, "", b.buts, 1, 49, 17), c31));
			ctx.takeScreenshot("suivi-03-avance-en-route");
			ctx.waitTicks(30);
			ctx.takeScreenshot("suivi-04-avance");
			int refaites = ctx.computeOnClient(mc -> Suivi.refaites);
			for (int i = 1; i <= 3; i++) { int angle = i * 60; ctx.runOnClient(mc -> mc.player.setYRot(angle)); ctx.waitTicks(2); }
			ctx.waitTicks(10);
			ctx.takeScreenshot("suivi-05-regard-tourne");
			vrai(ctx.computeOnClient(mc -> Suivi.refaites) == refaites, "la mise en page est refaite sans raison");
			ctx.runOnClient(mc -> mc.player.setYRot(0));

			// 3. Alt tenu : survol, puis clic sur la deuxième quête
			envoyer(ctx, s, suivi(0, sans, a, b, c31));
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> SourisLibre.active()), "Alt ne montre pas la souris avec le nouveau suivi");
			pointer(ctx, 2);
			ctx.takeScreenshot("suivi-06-survol");
			suivre = 0;
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(10);
			vrai(suivre == 3, "le serveur n'a pas reçu la bonne quête : " + suivre);
			vrai(ctx.computeOnClient(mc -> Suivi.zone(0)[4] == 1 && Suivi.zone(1)[4] == 2 && Suivi.zone(2)[4] == 3 && Suivi.zone(2)[5] == 1 && Suivi.zone(0)[5] == 0), "la quête cliquée n'est pas suivie, ou les rangées ont bougé");
			ctx.takeScreenshot("suivi-07-autre-suivie");
			suivre = 0;
			ctx.getInput().pressMouse(0);                                       // déjà suivie : rien ne part
			ctx.waitTicks(10);
			vrai(suivre == 0, "un clic sur la quête suivie envoie une demande");
			pointer(ctx, 0);
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(10);
			vrai(suivre == 1 && ctx.computeOnClient(mc -> Suivi.zone(0)[5] == 1), "la première quête ne se suit pas de nouveau");
			// le bouton du bandeau range le panneau, la languette le ressort
			viser(ctx);
			ctx.waitTicks(3);
			ctx.takeScreenshot("suivi-08-bouton");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> !Panneau.ouvert()), "le bouton du bandeau ne range pas le panneau");
			ctx.takeScreenshot("suivi-09-range-alt");
			viser(ctx);
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> Panneau.ouvert()), "la languette ne ressort pas le panneau");
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			// tchat ouvert : un clic suit aussi
			ctx.setScreen(() -> new ChatScreen("", false));
			ctx.waitTicks(4);
			pointer(ctx, 1);
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(10);
			vrai(suivre == 2, "le clic dans le tchat ne suit pas la quête");
			ctx.takeScreenshot("suivi-10-tchat");
			ctx.setScreen(() -> null);
			ctx.waitTicks(3);

			// 4. J : rangé, il brille quand une quête avance, puis il revient
			envoyer(ctx, s, suivi(0, sans, a, b, c31));
			ctx.waitTicks(20);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			for (int i = 1; i < 5; i++) { ctx.waitTicks(1); ctx.takeScreenshot("suivi-11-glisse-" + i); }
			ctx.waitTicks(20);
			vrai(ctx.computeOnClient(mc -> !Panneau.ouvert() && !Panneau.brille()), "J ne range pas le suivi, ou il brille sans raison");
			ctx.takeScreenshot("suivi-12-range");
			envoyer(ctx, s, suivi(0, sans, a.suivie(false), b.suivie(true), c31));
			ctx.waitTicks(25);
			vrai(ctx.computeOnClient(mc -> !Panneau.brille()), "changer de quête suivie fait briller la languette");
			ctx.waitTicks(100);
			envoyer(ctx, s, suivi(0, sans, a, b, new Q(3, 2, 0, c.nom, c.etape, "", new String[] { "Extraire du minerai de charbon|32|48" })));
			ctx.waitFor(mc -> Panneau.brille(), 60);
			ctx.waitTicks(6);
			ctx.takeScreenshot("suivi-13-brille");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			ctx.waitTicks(20);
			vrai(ctx.computeOnClient(mc -> Panneau.ouvert()), "J ne ressort pas le suivi");

			// 5. messages abîmés : l'affichage d'avant reste, personne n'est déconnecté
			byte[] bon = suivi(0, sans, a, b, c31);
			int ignores = ctx.computeOnClient(mc -> Suivi.ignores);
			byte[][] mauvais = { {}, { 1 }, { 9, 0, 0, 0 }, java.util.Arrays.copyOf(bon, bon.length - 7), java.util.Arrays.copyOf(bon, bon.length + 3), { 1, 0, 120, 0 }, new byte[60_000],
				suivi(0, sans, a, a), suivi(0, sans, new Q(-5, 0, 0, "x", "", "", new String[0])), suivi(0, sans, new Q(5, 0, 0, "x".repeat(300), "", "", new String[0])), suivi(0, sans, new Q(5, 0, 0, "x", "", "", new String[0], 1, 2_000_000_000, 5)) };
			for (byte[] m : mauvais) envoyer(ctx, s, m);
			int vus = ctx.computeOnClient(mc -> Suivi.ignores) - ignores;
			vrai(vus == mauvais.length && ctx.computeOnClient(mc -> mc.level != null && Suivi.present() && Suivi.zone(2)[4] == 3), "messages abîmés : " + vus + " ignorés sur " + mauvais.length);
			ctx.runOnClient(mc -> {
				java.util.Random h = new java.util.Random(7);
				for (int i = 0; i < 20000; i++) { byte[] m = bon.clone(); for (int k = 1 + h.nextInt(4); k > 0; k--) m[h.nextInt(m.length)] = (byte) h.nextInt(256); Suivi.recevoir(m); }
			});
			ctx.waitTicks(5);
			envoyer(ctx, s, suivi(0, sans, new Q(6, 1, 1, "§4§lPas de §ccouleur\nni ligne", "", "", new String[] { "§kIllisible ?|0|1" }, 2)));
			ctx.takeScreenshot("suivi-14-codes-ignores");

			// 6. textes longs, prime et événement, plusieurs buts, autres quêtes
			String[][] entetes = { { "⚔", "minecraft:default", "8", "FFB48A", "Prime : 120 pièces", "FFD66E" }, { "★", "minecraft:default", "8", "FFFFFF", "Fête de l'Hiver : 14 flocons rapportés à la hotte du marché", "F2E3B8" } };
			Q long1 = new Q(11, 0, 1, "Les très longues nuits de garde du vieux rempart oublié", "Une garde, ça mange, et ça mange même beaucoup quand il fait aussi froid", "", new String[] { "Cuisiner des plats réussis au fourneau derrière Mireille, puis les lui donner un par un|1|2", "Tuer des monstres, n'importe lesquels, n'importe où|12|25" }, 1, 1200, 2400),
				long2 = new Q(12, 1, 0, "Chaussure à son pied", "Fiacre le cordonnier", "", new String[] { "Rapporter du cuir souple|3|12", "Rapporter de la ficelle|0|6", "Parler à Fiacre|0|1" }),
				long3 = new Q(13, 2, 2, "La moisson", "Rentrer les gerbes", "Séraphine, la gardienne des clés", new String[0]);
			envoyer(ctx, s, suivi(2, entetes, long1, long2, long3));
			ctx.waitTicks(20);
			ctx.takeScreenshot("suivi-15-long");
			dansLEcran(ctx, "long");
			// une quête proposée, un autre monde, « ici ! », une distance seule
			envoyer(ctx, s, suivi(0, sans, new Q(0, 1, 0, "Les glyphes endormis", "Séverin, Maître des glyphes", "", new String[] { "Une nouvelle quête t'attend.|0|1" }, 1, 80, 60)));
			ctx.takeScreenshot("suivi-16-proposee");
			envoyer(ctx, s, suivi(0, sans, new Q(21, 0, 1, "Ailleurs", "Le portail", "", new String[] { "Rejoindre l'Enfer|0|1" }, 2), new Q(22, 0, 0, "Tout près", "La place", "", new String[] { "Parler à Élise|0|1" }, 1, 1, 1), new Q(23, 0, 0, "Sans flèche", "Au loin", "", new String[] { "Marcher|0|1" }, 3, 1840)));
			ctx.takeScreenshot("suivi-17-lieux");

			// 7. toutes les tailles, avec le croquis et avec les textes longs ; et sous la minicarte
			int[][] tailles = { { 1920, 1080, 4 }, { 1920, 1080, 3 }, { 1920, 1080, 2 }, { 1920, 1080, 1 }, { 2560, 1600, 5 }, { 1280, 720, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 854, 480, 1 }, { 1280, 960, 4 }, { 640, 480, 2 } };
			for (int[] t : tailles) {
				taille(ctx, t[0], t[1], t[2]);
				String nom = t[0] + "x" + t[1] + "-" + t[2];
				envoyer(ctx, s, suivi(0, sans, a, b, c31));
				ctx.waitTicks(12);
				ctx.takeScreenshot("suivi-20-taille-" + nom);
				dansLEcran(ctx, nom);
				envoyer(ctx, s, suivi(2, entetes, long1, long2, long3));
				ctx.waitTicks(8);
				ctx.takeScreenshot("suivi-21-long-" + nom);
				dansLEcran(ctx, nom + " long");
			}
			taille(ctx, 1920, 1080, 4);
			envoyer(ctx, s, suivi(0, sans, a, b, c31));                          // sous la minicarte : voir les captures « ensemble » de l'essai de la carte
			taille(ctx, 854, 480, 2);
			// des messages dans le tchat, fermé puis ouvert, dans de petites fenêtres
			for (int i = 0; i < 14; i++) s.runCommand("say Un message assez long pour remplir toute la largeur du tchat, ligne " + i + ", et encore un peu");
			ctx.waitTicks(4);
			ctx.takeScreenshot("suivi-22-messages-854");
			taille(ctx, 1280, 960, 4);
			ctx.waitTicks(2);
			ctx.takeScreenshot("suivi-22-messages-1280x960");
			taille(ctx, 1280, 720, 3);
			ctx.setScreen(() -> new ChatScreen("Bonjour", false));
			ctx.waitTicks(4);
			ctx.takeScreenshot("suivi-22-tchat-ouvert-1280");
			ctx.setScreen(() -> null);
			taille(ctx, 1920, 1080, 4);
			s.runCommand("effect give @a speed 60");
			s.runCommand("effect give @a slowness 60");
			ctx.waitTicks(12);
			ctx.takeScreenshot("suivi-23-effets");
			s.runCommand("effect clear @a");

			// 8. une fiche de dialogue : le serveur vide le suivi et reprend la barre latérale ; l'ancien panneau marche comme avant
			envoyer(ctx, s, suivi(0, sans));
			vrai(ctx.computeOnClient(mc -> !Suivi.present()), "le suivi vidé reste affiché");
			ctx.waitTicks(12);
			ctx.takeScreenshot("suivi-24-vide");
			ligneSuivi(s);
			ctx.waitFor(mc -> Panneau.present(), 100);
			ctx.waitTicks(5);
			ctx.takeScreenshot("suivi-25-ancienne-barre");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> !Panneau.ouvert()), "J ne range pas l'ancienne barre");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_J);
			ctx.waitTicks(15);
			s.runCommand("scoreboard objectives remove elyndra_suivi");

			// 9. en anglais
			ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); });
			pret[0] = false;
			ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
			ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
			envoyer(ctx, s, suivi(2, sans, new Q(1, 0, 3, "Tancrède's list", "The meeting", "Tancrède Brisefer", new String[0], 1, 900, 900), new Q(2, 1, 0, "Before the beginning", "The one who writes History", "", new String[] { "Talk about the Registers with Archibald, the historian|0|1" }), new Q(3, 2, 0, "The crucible is hungry", "Digging for the crucible", "", new String[] { "Mine coal ore|31|48" })));
			ctx.waitTicks(20);
			ctx.takeScreenshot("suivi-26-anglais");
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); });
			pret[0] = false;
			ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
			ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
			taille(ctx, 1920, 1080, 3);
		}
		vrai(ctx.computeOnClient(mc -> !Suivi.present()), "le suivi reste après le départ");
		ElyndraClient.LOG.info("[Essai suivi] tout est bon");
	}

	private static void ligneSuivi(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s) {
		s.runCommand("scoreboard objectives add elyndra_suivi dummy {text:\"! La liste de Tancrède          \",color:\"#F7C64A\"}");
		s.runCommand("scoreboard objectives modify elyndra_suivi numberformat blank");
		ligne(s, "elyndra_suivi", "a", 50, "Parler à Honoré <2/5>", "#DEDEDE");
		ligne(s, "elyndra_suivi", "b", 49, "Rapporte les sangles", "#F1EBA2");
		s.runCommand("scoreboard objectives setdisplay sidebar elyndra_suivi");
	}

	/**
	 * Les crafts à côté de l'inventaire, avec les vraies fiches du site. Des objets marqués comme ceux d'ItemsAdder sont mis dans le sac.
	 * À vérifier surtout : l'objet tenu à la souris ne tombe jamais, et écrire dans la recherche ne ferme rien.
	 */
	private static volatile byte[] demande;
	private static volatile int tri = -1;

	/** Ce que fait le serveur d'Elyndra (ElyndraCore, EtabliRempli), en plus simple : seulement pour l'essai. */
	private static void fauxServeur(Serveur.Etabli m, ServerPlayer p) {
		byte[] b = m.cases();
		demande = b;
		AbstractContainerMenu menu = p.containerMenu;
		int cote = b[1];
		ItemStack[] modele = new ItemStack[cote];
		for (int i = 0; i < cote; i++) modele[i] = b[i + 2] < 0 ? ItemStack.EMPTY : (b[i + 2] < 36 ? p.getInventory().getItem(b[i + 2]) : menu.getSlot(1 + b[i + 2] - Serveur.GRILLE).getItem()).copy();
		for (int i = 0; i < cote; i++) { ItemStack x = menu.getSlot(1 + i).getItem().copy(); menu.getSlot(1 + i).set(ItemStack.EMPTY); if (!x.isEmpty()) p.getInventory().add(x); }
		for (int i = 0; i < cote; i++) {
			if (modele[i].isEmpty()) continue;
			int reste = b[0];
			for (int k = 0; k < 36 && reste > 0; k++) { ItemStack x = p.getInventory().getItem(k); if (ItemStack.isSameItemSameComponents(x, modele[i])) { int t = Math.min(reste, x.getCount()); x.shrink(t); reste -= t; } }
			if (reste > 0) throw new AssertionError("le mod demande plus que ce que le joueur a");
			modele[i].setCount(b[0]);
			menu.getSlot(1 + i).set(modele[i]);
		}
		menu.broadcastChanges();
	}

	private static void essaiCrafts(ClientGameTestContext ctx) {
		ServerPlayNetworking.registerGlobalReceiver(Serveur.Etabli.TYPE, (m, c) -> fauxServeur(m, c.player()));
		ServerPlayNetworking.registerGlobalReceiver(Serveur.Trier.TYPE, (m, c) -> tri = m.quoi());
		ctx.getInput().resizeWindow(1920, 1080);
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); });
		boolean[] pret = new boolean[1];
		ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
		ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			var s = monde.getServer();
			s.runCommand("gamemode survival @a");
			taille(ctx, 1920, 1080, 4);
			ctx.waitTicks(5);
			// sans fiches : l'inventaire garde le livre de recettes de Minecraft
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(8);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() instanceof InventoryScreen && !Crafts.affiche()), "les crafts s'affichent sans fiches");
			ctx.takeScreenshot("crafts-0-sans-fiches");
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> CraftsDonnees.charger());
			for (int i = 0; i < 60 && !ctx.computeOnClient(mc -> CraftsDonnees.fiches() != null); i++) ctx.waitTicks(20);
			if (!ctx.computeOnClient(mc -> CraftsDonnees.fiches() != null)) {
				ElyndraClient.LOG.warn("[Essai crafts] le site ne répond pas : essai passé");
				System.out.println("::warning::Essai des crafts passé : elyndramc.fr ne répond pas");
				return;
			}
			int combien = ctx.computeOnClient(mc -> CraftsDonnees.fiches().size());
			ElyndraClient.LOG.info("[Essai crafts] {} fiches", combien);
			ia(s, "plaque_seuil", "iron_nugget", 5); ia(s, "fil_soie_epaisse", "string", 4); ia(s, "peau_epaisse", "leather", 1);
			for (String x : new String[] { "iron_ingot 14", "stick 12", "carrot 9", "bowl 2", "coal 21", "oak_log 6", "diamond_sword", "bread 5" }) s.runCommand("give @a " + x);
			// du papier marqué par un autre plugin : ni du papier, ni une fiche
			s.runCommand("give @a paper[item_model=\"minecraft:emerald\",custom_data={PublicBukkitValues:{\"itemsadder:id\":\"objet_inconnu\"}}] 3");
			// un objet que seul son nom affiché trahit
			s.runCommand("give @a feather[item_model=\"autre:chose\",item_name=\"Dent de loup\"] 2");
			s.runCommand("effect give @a speed 600 1"); s.runCommand("effect give @a night_vision 600"); s.runCommand("effect give @a regeneration 90");
			ctx.waitTicks(10);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(10);
			vrai(ctx.computeOnClient(mc -> Crafts.affiche() && Crafts.ouverts()), "la liste des crafts ne s'ouvre pas");
			int[] n = ctx.computeOnClient(mc -> new int[] { Crafts.dansLeSac("plaque_seuil"), Crafts.dansLeSac("mc-iron_nugget"), Crafts.dansLeSac("mc-stick"), Crafts.dansLeSac("mc-paper"), Crafts.trouves() });
			vrai(n[0] == 5 && n[1] == 0 && n[2] == 12 && n[3] == 0 && n[4] > 40, "le sac est mal lu : " + java.util.Arrays.toString(n));
			vrai(ctx.computeOnClient(mc -> Crafts.dansLeSac("dent_loup")) == 2, "un objet n'est pas reconnu à son nom");
			ctx.waitTicks(100);
			ctx.takeScreenshot("crafts-1-ouvert");
			cliquer(ctx, "chercher", 0);
			ctx.getInput().typeChars("brigandine");
			ctx.waitTicks(4);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);                          // la touche de l'inventaire, pendant qu'on écrit
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> Crafts.affiche() && Crafts.ecrit()), "« e » ferme l'inventaire pendant qu'on écrit");
			vrai(ctx.computeOnClient(mc -> Crafts.trouves()) >= 1, "la recherche ne trouve rien : " + ctx.computeOnClient(mc -> Crafts.cherche()));
			ctx.takeScreenshot("crafts-2-recherche");
			cliquer(ctx, "objet:brigandine_seuil", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.choisi().equals("brigandine_seuil") && !Crafts.faisable("brigandine_seuil")), "la fiche ne s'ouvre pas, ou elle est dite faisable avec une peau sur deux");
			ctx.takeScreenshot("crafts-3-fiche-manque");
			ia(s, "peau_epaisse", "leather", 1);
			ctx.waitTicks(15);
			vrai(ctx.computeOnClient(mc -> Crafts.faisable("brigandine_seuil")), "la fiche ne voit pas l'objet reçu");
			ctx.takeScreenshot("crafts-4-fiche-complete");
			cliquer(ctx, "besoin:peau_epaisse", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.choisi().equals("peau_epaisse")), "un ingrédient ne s'ouvre pas");
			ctx.takeScreenshot("crafts-5-trouver");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_U);                          // la souris est sur la fiche : rien à pointer, rien ne casse
			ctx.waitTicks(4);
			ctx.takeScreenshot("crafts-6-utiliser");
			cliquer(ctx, "retour", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.choisi().equals("brigandine_seuil")), "Retour ne revient pas");
			cliquer(ctx, "effacer", 0);
			cliquer(ctx, "seulement", 0);
			ctx.takeScreenshot("crafts-7-faisables");
			cliquer(ctx, "seulement", 0);
			for (String r : new String[] { "combat", "cuisine", "blocs", "autres" }) { cliquer(ctx, "rayon:" + r, 0); ctx.takeScreenshot("crafts-8-rayon-" + r); }

			// l'objet tenu à la souris : prendre les bâtons, cliquer partout sur les panneaux, rien ne doit tomber
			int[] c = ctx.computeOnClient(mc -> {
				InventoryScreen e = (InventoryScreen) mc.gui.screen();
				for (var x : e.getMenu().slots) if (x.getItem().is(net.minecraft.world.item.Items.STICK)) return new int[] { ((fr.elyndra.client.mixin.SacAccessor) e).elyndra$x() + x.x + 8, (mc.getWindow().getGuiScaledHeight() - 166) / 2 + x.y + 8 };
				return null;
			});
			ctx.getInput().setCursorPos(c[0] * 4, c[1] * 4);
			ctx.waitTicks(2);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_R);                          // R sur les bâtons : leur recette
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> Crafts.choisi().equals("mc-stick")) || ctx.computeOnClient(mc -> !CraftsDonnees.fiches().containsKey("mc-stick")), "R n'ouvre pas la recette de l'objet pointé");
			ctx.takeScreenshot("crafts-9-touche-r");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(4);
			vrai(tenu(ctx) == 12, "l'objet n'est pas pris à la souris");
			for (String z : new String[] { "rayon:cuisine", "groupe:Plats", "groupe:Plats", "seulement", "chercher", "rayon:combat" }) { cliquer(ctx, z, 0); cliquer(ctx, z, 1); }
			ctx.takeScreenshot("crafts-10-objet-tenu");
			vrai(tenu(ctx) == 12, "l'objet tenu est parti en cliquant sur les panneaux");
			// appuyer sur l'inventaire, relâcher sur le panneau
			int[] p = ctx.computeOnClient(mc -> Crafts.zone("chercher"));
			ctx.getInput().setCursorPos(c[0] * 4, c[1] * 4);
			ctx.getInput().holdMouse(0);
			ctx.waitTicks(2);
			ctx.getInput().setCursorPos(p[0] * 4, p[1] * 4);
			ctx.waitTicks(2);
			ctx.getInput().releaseMouse(0);
			ctx.waitTicks(6);
			vrai(ctx.computeOnClient(mc -> { int k = 0; for (var e : mc.level.entitiesForRendering()) if (e instanceof net.minecraft.world.entity.item.ItemEntity) k++; return k; }) == 0, "un objet est tombé par terre");
			vrai(ctx.computeOnClient(mc -> Crafts.dansLeSac("mc-stick")) == 12, "des bâtons ont disparu");

			// refermer, rouvrir : le choix est gardé
			cliquer(ctx, "fermer", 0);
			vrai(ctx.computeOnClient(mc -> !Crafts.ouverts()), "la croix ne ferme pas la liste");
			vrai(ctx.computeOnClient(mc -> ((fr.elyndra.client.mixin.SacAccessor) mc.gui.screen()).elyndra$x() == (mc.getWindow().getGuiScaledWidth() - 176) / 2), "l'inventaire ne revient pas au milieu");
			ctx.takeScreenshot("crafts-11-ferme");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(5);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Échap ne ferme pas l'inventaire");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(8);
			vrai(ctx.computeOnClient(mc -> !Crafts.ouverts() && Crafts.zone("ouvrir") != null), "la liste est revenue toute seule");
			cliquer(ctx, "ouvrir", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.ouverts()), "la languette n'ouvre pas la liste");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);

			// des recettes de chaque genre
			for (String[] x : new String[][] { { "plat_curry_circus", "cuisine" }, { "plat_bouillon_nacre", "cuisine" }, { "fil_lavelune", "autres" }, { "taille_pierre_pavee", "blocs" }, { "verre_cristal", "blocs" }, { "forge_ferreol", "outils" } }) {
				ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
				ctx.waitTicks(4);
				String nom = ctx.computeOnClient(mc -> CraftsDonnees.fiches().containsKey(x[0]) ? CraftsDonnees.fiches().get(x[0]).nom() : null);
				if (nom != null) {
					cliquer(ctx, "chercher", 0);
					ctx.getInput().pressKey(GLFW.GLFW_KEY_DELETE);
					ctx.getInput().typeChars(nom);
					ctx.waitTicks(4);
					cliquer(ctx, "objet:" + x[0], 0);
					ctx.takeScreenshot("crafts-genre-" + x[0]);
					cliquer(ctx, "chercher", 0);
					ctx.getInput().pressKey(GLFW.GLFW_KEY_DELETE);
					ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
				}
				ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
				ctx.waitTicks(3);
			}

			// la barre de défilement se tire à la souris, celle de la liste et celle du détail
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(4);
			cliquer(ctx, "rayon:combat", 0);
			for (int k = 1; k <= 2; k++) {
				int b = k;
				int[] h = ctx.computeOnClient(mc -> Crafts.poignee(b));
				if (h == null) { if (k == 1) throw new AssertionError("pas de barre pour la liste"); continue; }
				double[] d0 = ctx.computeOnClient(mc -> Crafts.defilement());
				ctx.getInput().setCursorPos(h[0] * 4, h[1] * 4);
				ctx.waitTicks(1);
				ctx.getInput().holdMouse(0);
				ctx.waitTicks(2);
				double[] d1 = ctx.computeOnClient(mc -> Crafts.defilement());
				vrai(Math.abs(d1[k * 2 - 2] - d0[k * 2 - 2]) < 12, "la barre " + k + " saute quand on la prend");
				ctx.getInput().setCursorPos(h[0] * 4, h[1] * 4 + 120);
				ctx.waitTicks(2);
				double[] d2 = ctx.computeOnClient(mc -> Crafts.defilement());
				vrai(d2[k * 2 - 2] > d1[k * 2 - 2] + 5, "la barre " + k + " ne suit pas la souris");
				ctx.getInput().setCursorPos(500, 1070);                         // la souris sort de la fenêtre : la barre reste tenue
				ctx.waitTicks(2);
				vrai(ctx.computeOnClient(mc -> { double[] d = Crafts.defilement(); return d[b * 2 - 2] == d[b * 2 - 1]; }), "la barre " + k + " ne va pas au bout");
				ctx.takeScreenshot("crafts-12-barre-" + k);
				ctx.getInput().releaseMouse(0);
				ctx.waitTicks(1);
				ctx.getInput().setCursorPos(500, 300);
				ctx.waitTicks(2);
				vrai(ctx.computeOnClient(mc -> { double[] d = Crafts.defilement(); return d[b * 2 - 2] == d[b * 2 - 1]; }), "la barre " + k + " reste collée à la souris");
			}

			// un ingrédient au choix : l'image ne change plus toute seule, la bulle donne les noms
			String[] choix = ctx.computeOnClient(mc -> { for (var f : CraftsDonnees.fiches().values()) for (var x : f.rec()) for (var q : x.g()) if (q.size() > 3 && f.genre().equals("cuisine")) return new String[] { f.nom(), f.id(), q.get(0) }; return null; });
			if (choix != null) {
				cliquer(ctx, "chercher", 0);
				ctx.getInput().typeChars(choix[0]);
				ctx.waitTicks(4);
				cliquer(ctx, "objet:" + choix[1], 0);
				for (int i = 0; i < 4; i++) { ctx.waitTicks(15); vrai(ctx.computeOnClient(mc -> Crafts.zone("ingredient:" + choix[2]) != null || Crafts.zone("besoin:" + choix[2]) != null), "l'ingrédient au choix change tout seul"); }
				int[] z = ctx.computeOnClient(mc -> Crafts.zone("besoin:" + choix[2]));
				if (z != null) { ctx.getInput().setCursorPos(z[0] * 4, z[1] * 4); ctx.waitTicks(3); }
				ctx.takeScreenshot("crafts-13-au-choix");
				cliquer(ctx, "effacer", 0);
			}
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);

			// à un vrai établi : combien, puis les ingrédients rangés dans la grille
			s.runCommand("clear @a");
			ia(s, "plaque_seuil", "iron_nugget", 25); ia(s, "peau_epaisse", "leather", 9); ia(s, "fil_soie_epaisse", "string", 20);
			s.runCommand("give @a iron_ingot 40"); s.runCommand("give @a stick 12"); s.runCommand("give @a oak_planks 10");
			s.runCommand("execute at @p run setblock ~1 ~ ~ crafting_table");
			ctx.waitTicks(5);
			s.runOnServer(x -> { ServerPlayer j = x.getPlayerList().getPlayers().get(0); BlockPos ou = j.blockPosition().offset(1, 0, 0); j.openMenu(new SimpleMenuProvider((id, inv, q) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(j.level(), ou)), Component.translatable("container.crafting"))); });
			ctx.waitTicks(10);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() instanceof CraftingScreen && Crafts.affiche()), "l'établi ne s'ouvre pas");
			cliquer(ctx, "objet:brigandine_seuil", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.zone("placer") != null), "pas de bouton pour placer à l'établi");
			cliquer(ctx, "plus", 0);
			ctx.takeScreenshot("crafts-14-etabli-choisir");
			vrai(ctx.computeOnClient(mc -> Crafts.combien()) == 2, "« + » ne compte pas");
			cliquer(ctx, "placer", 0);
			ctx.waitTicks(8);
			vrai(demande != null && demande[0] == 2 && demande[1] == 9 && demande.length == 11, "la demande est mal faite : " + java.util.Arrays.toString(demande));
			ctx.takeScreenshot("crafts-15-etabli-place");
			vrai(ctx.computeOnClient(mc -> { int k = 0; for (int i = 1; i < 10; i++) { var x = ((CraftingScreen) mc.gui.screen()).getMenu().getSlot(i).getItem(); if (!x.isEmpty() && x.getCount() != 2) return -1; if (!x.isEmpty()) k++; } return k; }) > 1, "les ingrédients ne sont pas dans la grille");
			vrai(ctx.computeOnClient(mc -> Crafts.faisable("brigandine_seuil") && Crafts.zone("placer") != null), "ce qui est dans la grille n'est plus compté");
			cliquer(ctx, "max", 0);
			cliquer(ctx, "placer", 0);
			ctx.waitTicks(8);
			ElyndraClient.LOG.info("[Essai crafts] demande max : {}", java.util.Arrays.toString(demande));
			vrai(demande[0] > 2, "« Max » ne prend pas tout");
			ctx.takeScreenshot("crafts-16-etabli-max");
			// pas encore son niveau : annoncé, pas de bouton, pas compté
			s.runOnServer(x -> ServerPlayNetworking.send(x.getPlayerList().getPlayers().get(0), new Serveur.Niveau(5)));
			ctx.waitTicks(8);
			vrai(ctx.computeOnClient(mc -> Serveur.niveau() == 5 && !Crafts.faisable("brigandine_seuil") && Crafts.zone("placer") == null), "le niveau n'est pas pris en compte");
			ctx.takeScreenshot("crafts-17-niveau");
			s.runOnServer(x -> ServerPlayNetworking.send(x.getPlayerList().getPlayers().get(0), new Serveur.Niveau(12)));
			ctx.waitTicks(8);
			vrai(ctx.computeOnClient(mc -> Crafts.zone("placer") != null), "le bouton ne revient pas au bon niveau");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(4);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(6);
			vrai(ctx.computeOnClient(mc -> Crafts.zone("placer") == null), "le bouton est là dans l'inventaire pour une recette de 3 cases");
			ctx.takeScreenshot("crafts-18-inventaire-grande");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);

			// les Essentiels : une ligne par famille, le choix du bois, la recherche en deux parties
			vrai(ctx.computeOnClient(mc -> CraftsDonnees.aEssentiels()), "les recettes de base ne sont pas arrivées");
			s.runOnServer(x -> { ServerPlayer j = x.getPlayerList().getPlayers().get(0); BlockPos ou = j.blockPosition().offset(1, 0, 0); j.openMenu(new SimpleMenuProvider((id, inv, q) -> new CraftingMenu(id, inv, ContainerLevelAccess.create(j.level(), ou)), Component.translatable("container.crafting"))); });
			ctx.waitTicks(10);
			cliquer(ctx, "rayon:essentiels", 0);
			ElyndraClient.LOG.info("[Essai essentiels] {} lignes, {} fiches", ctx.computeOnClient(mc -> Crafts.trouves()), ctx.computeOnClient(mc -> CraftsDonnees.fiches().size()));
			vrai(ctx.computeOnClient(mc -> Crafts.trouves()) > 250 && ctx.computeOnClient(mc -> Crafts.trouves()) < 500, "les familles ne sont pas regroupées");
			ctx.takeScreenshot("essentiels-1-liste");
			cliquer(ctx, "chercher", 0);
			ctx.getInput().typeChars("escaliers en bois");
			ctx.waitTicks(5);
			vrai(ctx.computeOnClient(mc -> Crafts.trouves()) == 1, "la famille ne se trouve pas par son nom : " + ctx.computeOnClient(mc -> Crafts.trouves()));
			cliquer(ctx, "objet:mc-oak_stairs", 0);
			ctx.takeScreenshot("essentiels-2-famille");
			vrai(ctx.computeOnClient(mc -> Crafts.zone("placer") != null), "pas de bouton pour l'escalier");
			cliquer(ctx, "sorte:mc-cherry_stairs", 0);
			vrai(ctx.computeOnClient(mc -> Crafts.choisi().equals("mc-cherry_stairs") && Crafts.zone("placer") == null), "le bois choisi ne change pas la recette");
			ctx.takeScreenshot("essentiels-3-autre-bois");
			cliquer(ctx, "chercher", 0);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_DELETE);
			ctx.getInput().typeChars("pierre");
			ctx.waitTicks(5);
			ctx.takeScreenshot("essentiels-4-recherche");
			cliquer(ctx, "chercher", 0);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_DELETE);
			ctx.getInput().typeChars("torche");
			ctx.waitTicks(5);
			cliquer(ctx, "objet:mc-torch", 0);
			ctx.getInput().setCursorPos(20, 1060);
			ctx.waitTicks(3);
			ctx.takeScreenshot("essentiels-5-torche");
			cliquer(ctx, "effacer", 0);
			for (String[] k : new String[][] { { "rayon:cuisine", "objet:plat_bouillon_nacre", "ou-1-lieux" } }) { cliquer(ctx, k[0], 0); if (ctx.computeOnClient(mc -> Crafts.zone("objet:plat_bouillon_nacre") != null)) cliquer(ctx, k[1], 0); else { cliquer(ctx, "chercher", 0); ctx.getInput().typeChars("Bouillon de Nacre"); ctx.waitTicks(4); cliquer(ctx, k[1], 0); } ctx.getInput().setCursorPos(20, 1060); ctx.waitTicks(3); ctx.takeScreenshot(k[2]); }
			if (ctx.computeOnClient(mc -> Crafts.zone("lien:mc-cod") != null)) { cliquer(ctx, "lien:mc-cod", 0); ctx.getInput().setCursorPos(20, 1060); ctx.waitTicks(3); ctx.takeScreenshot("ou-2-poissons"); vrai(ctx.computeOnClient(mc -> Crafts.zone("choix:mc-salmon") != null), "la liste des poissons ne s'ouvre pas"); cliquer(ctx, "lien:mc-cod", 0); }
			else throw new AssertionError("pas de lien pour voir les poissons");
			if (ctx.computeOnClient(mc -> Crafts.zone("lien:nacre") != null)) { cliquer(ctx, "lien:nacre", 0); ctx.getInput().setCursorPos(20, 1060); ctx.waitTicks(3); ctx.takeScreenshot("ou-3-nacre"); }
			if (ctx.computeOnClient(mc -> Crafts.zone("effacer") != null)) cliquer(ctx, "effacer", 0);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);

			// un vrai coffre : habillé, et le bouton seulement quand le serveur l'a dit
			s.runCommand("execute at @p run setblock ~1 ~ ~ chest{Items:[{Slot:0b,id:\"minecraft:cobblestone\",count:40},{Slot:5b,id:\"minecraft:bread\",count:7},{Slot:13b,id:\"minecraft:iron_sword\",count:1},{Slot:22b,id:\"minecraft:cobblestone\",count:31}]}");
			ctx.waitTicks(3);
			s.runOnServer(x -> { ServerPlayer j = x.getPlayerList().getPlayers().get(0); j.openMenu((net.minecraft.world.MenuProvider) j.level().getBlockEntity(j.blockPosition().offset(1, 0, 0))); });
			ctx.waitTicks(10);
			vrai(ctx.computeOnClient(mc -> Coffre.habille(mc.gui.screen()) && Coffre.bouton(0) == null), "le coffre n'est pas habillé, ou le bouton vient sans le serveur");
			s.runOnServer(x -> ServerPlayNetworking.send(x.getPlayerList().getPlayers().get(0), new Serveur.Ouvert(1)));
			ctx.waitTicks(6);
			for (int quoi = 0; quoi < 2; quoi++) {
				int b = quoi;
				int[] ou = ctx.computeOnClient(mc -> Coffre.bouton(b));
				vrai(ou != null, "pas de bouton Trier " + quoi);
				ctx.getInput().setCursorPos(ou[0] * 4, ou[1] * 4);
				ctx.waitTicks(3);
				if (quoi == 0) ctx.takeScreenshot("coffre-1-trier");
				tri = -1;
				ctx.getInput().pressMouse(0);
				ctx.waitTicks(8);
				vrai(tri == quoi, "la demande de tri n'arrive pas : " + tri);
			}
			tri = -1;
			ctx.getInput().pressKey(GLFW.GLFW_KEY_B);
			ctx.waitTicks(8);
			vrai(tri == 0, "la touche ne trie pas le coffre");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(4);
			// un menu de plugin : ni habillé, ni bouton
			s.runOnServer(x -> x.getPlayerList().getPlayers().get(0).openMenu(new SimpleMenuProvider((id, inv, q) -> net.minecraft.world.inventory.ChestMenu.threeRows(id, inv), Component.literal("Boutique"))));
			ctx.waitTicks(10);
			vrai(ctx.computeOnClient(mc -> !Coffre.habille(mc.gui.screen()) && Coffre.bouton(0) == null && Coffre.bouton(1) == null), "un menu de plugin est pris pour un coffre");
			ctx.takeScreenshot("coffre-2-menu-de-plugin");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(4);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
			ctx.waitTicks(6);
			vrai(ctx.computeOnClient(mc -> Coffre.bouton(1) != null && Coffre.bouton(0) == null), "pas de bouton Trier dans l'inventaire");
			ctx.takeScreenshot("coffre-3-sac");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(3);

			// l'établi, puis d'autres tailles d'écran
			ctx.setScreen(() -> { var mc = net.minecraft.client.Minecraft.getInstance(); return new CraftingScreen(new CraftingMenu(0, mc.player.getInventory()), mc.player.getInventory(), Component.translatable("container.crafting")); });
			ctx.waitTicks(8);
			vrai(ctx.computeOnClient(mc -> Crafts.affiche()), "pas de crafts à l'établi");
			ctx.takeScreenshot("crafts-etabli");
			ctx.setScreen(() -> null);
			for (int[] t : new int[][] { { 1920, 1080, 2 }, { 1920, 1080, 3 }, { 2560, 1600, 5 }, { 1280, 720, 3 }, { 854, 480, 2 }, { 1920, 1080, 5 }, { 1920, 1080, 6 }, { 1024, 768, 3 } }) {
				taille(ctx, t[0], t[1], t[2]);
				ctx.getInput().pressKey(GLFW.GLFW_KEY_E);
				ctx.waitTicks(8);
				ctx.takeScreenshot("crafts-taille-" + t[0] + "-x" + t[2]);
				if (ctx.computeOnClient(mc -> Crafts.zone("objet:heaume_seuil") != null && Crafts.zone("besoin:plaque_seuil") == null)) { cliquer(ctx, "objet:heaume_seuil", 0); ctx.takeScreenshot("crafts-taille-" + t[0] + "-x" + t[2] + "-fiche"); if (ctx.computeOnClient(mc -> Crafts.zone("liste") != null)) cliquer(ctx, "liste", 0); }
				ctx.setScreen(() -> null);
				ctx.waitTicks(2);
			}
			taille(ctx, 1920, 1080, 3);
		}
	}

	// ------------------------------------------------------------------ la carte et la minicarte

	private static volatile byte[] montre;
	private static final java.util.Map<String, byte[]> MORCEAUX = new java.util.concurrent.ConcurrentHashMap<>();
	private static final String LIEUX = """
		{"m":[["elyndra","Elyndra"],["elyndra_nether","Le Nether"]],"l":[
		["velika",0,"velika",0,1051,-212,"Velika","La future capitale","Un campement dans de vieilles ruines, que tout le serveur relève pierre après pierre.",0],
		["ici:arene",0,"duel",0,914,-358,"L'Arène","Duels entre joueurs","Les gradins sont pleins, le sable est propre. Viens défier quelqu'un à la loyale.",0],
		["ici:phare",0,"voyage",0,990,2,"Le phare","Au bord de l'eau","Un lieu inventé pour l'essai.",0],
		["donjon:chateau",1,"donjon",0,1109,-328,"Le Château des Noces","Donjon, niveau 30 conseillé","Une tour noire aux toits rouges. Approche, et la porte s'ouvre, un vieux majordome sort du noir, et te parle d'un si beau couple qui t'attend. Seul ou à plusieurs, dès le niveau 26.",26],
		["donjon:tour",1,"donjon",0,641,-425,"La Tour d'essai","Donjon, niveau 20 demandé","Un donjon inventé pour l'essai.",20],
		["ville:1",2,"ville",0,439,-248,"Deltarune","Ville de niveau 3","",0],["ville:2",2,"ville",0,216,-265,"Yaenami","Ville de niveau 2","",0],["ville:3",2,"ville",0,1564,-137,"Ratsovia","Ville de niveau 1","",0],
		["pnj:a",3,"forge",0,1040,-230,"La forge de Ferréol","Forgeron","Il répare tes armes et ton armure.",0],["pnj:b",3,"taverne",0,1062,-190,"La taverne d'Octave","Tavernier","Une chope, une histoire.",0],["pnj:c",3,"marche",0,1075,-222,"Le comptoir de Philibert","Marchand","",0],
		["donjon:forteresse",1,"donjon",1,120,80,"La Forteresse aux Griffes","Donjon du Nether","",18]]}""";

	private static void dire(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, String... m) {
		for (String x : m) dire(s, x.getBytes(StandardCharsets.UTF_8));
		ctx.waitTicks(4);
	}
	private static void dire(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, byte[] m) {
		s.runOnServer(x -> { for (ServerPlayer p : x.getPlayerList().getPlayers()) ServerPlayNetworking.send(p, new Serveur.Carte(m)); });
	}

	/** Un terrain inventé (îles, bois, montagnes), pour quand le vrai site ne répond pas. */
	private static byte[] terrain(int mx, int mz) throws IOException {
		java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(256, 256, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for (int j = 0; j < 256; j++) for (int i = 0; i < 256; i++) {
			double x = mx * 256 + i, z = mz * 256 + j, h = Math.sin(x / 61) + Math.sin(z / 47 + 2) + .6 * Math.sin((x + z) / 23) + .35 * Math.sin(x / 9.1) * Math.cos(z / 7.7);
			int c = h < .15 ? 0x1E3C82 + (h < -.8 ? -0x080C18 : 0) : h < .35 ? 0xD8C98E : h > 1.9 ? 0xE8ECF2 : Math.floorMod((int) x * 7 + (int) z * 13, 11) < 3 ? 0x3E6B2A : 0x5C8A3C;
			im.setRGB(i, j, 0xFF000000 | c);
		}
		java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", o);
		return o.toByteArray();
	}

	/** Le site d'essai : les vrais morceaux publics d'elyndramc.fr, ou le terrain inventé s'il ne répond pas ; le Nether est vierge, et un monde sert des fichiers abîmés. */
	private static byte[] morceau(java.net.http.HttpClient http, String q) throws Exception {
		java.util.Map<String, String> p = new java.util.HashMap<>();
		for (String x : q.split("&")) p.put(x.split("=")[0], x.split("=")[1]);
		int x = Integer.parseInt(p.get("x")), z = Integer.parseInt(p.get("z"));
		if (p.get("monde").equals("abime")) return Math.floorMod(x + z, 3) == 0 ? new byte[2000] : Math.floorMod(x + z, 3) == 1 ? image(64) : java.util.Arrays.copyOf(terrain(x, z), 900);
		if (!p.get("monde").equals("elyndra")) return new byte[0];
		var r = http.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("https://elyndramc.fr/carte.php?" + q)).timeout(java.time.Duration.ofSeconds(15)).header("User-Agent", "Elyndra-Mod").build(), java.net.http.HttpResponse.BodyHandlers.ofByteArray());
		return r.statusCode() == 200 ? r.body() : r.statusCode() == 404 ? new byte[0] : terrain(x, z);
	}

	private static void essaiCarte(ClientGameTestContext ctx) {
		HttpServer web = null;
		try {
			web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			var http = java.net.http.HttpClient.newHttpClient();
			web.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(4, r -> { Thread t = new Thread(r); t.setDaemon(true); return t; }));
			web.createContext("/carte.php", x -> {
				byte[] b = MORCEAUX.computeIfAbsent(x.getRequestURI().getQuery(), q -> { try { return morceau(http, q); } catch (Exception e) { try { return terrain(q.hashCode() % 9, q.length()); } catch (IOException i) { return new byte[0]; } } });
				x.sendResponseHeaders(b.length == 0 ? 404 : 200, b.length == 0 ? -1 : b.length);
				try (OutputStream o = x.getResponseBody()) { o.write(b); }
			});
			web.start();
			System.setProperty("elyndra.site", "http://127.0.0.1:" + web.getAddress().getPort());
			vrai(ctx.computeOnClient(mc -> CarteEssai.site()).startsWith("http://127.0.0.1"), "le site d'essai n'est pas pris");
			ServerPlayNetworking.registerGlobalReceiver(Serveur.Carte.TYPE, (m, c) -> montre = m.octets());
			ctx.getInput().resizeWindow(1920, 1080);
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); });
			boolean[] pret = new boolean[1];
			ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
			ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
			try (TestSingleplayerContext monde = ctx.worldBuilder().create()) { essaiCarte(ctx, monde); }
			ctx.waitTicks(5);
			vrai(ctx.computeOnClient(mc -> !Minicarte.presente() && CarteEssai.memoire()[0] == 0), "la carte reste en mémoire après le départ");
			ElyndraClient.LOG.info("[Essai carte] tout est bon");
		} catch (IOException e) {
			throw new RuntimeException(e);
		} finally {
			if (web != null) web.stop(0);
		}
	}

	private static void cliquerMini(ClientGameTestContext ctx, String nom) {
		double[] p = ctx.computeOnClient(mc -> { double[] z = Minicarte.zone(nom); return z == null ? null : new double[] { z[0] * mc.getWindow().getGuiScale(), z[1] * mc.getWindow().getGuiScale() }; });
		vrai(p != null, "bouton absent de la minicarte : " + nom);
		ctx.getInput().setCursorPos(p[0], p[1]);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(3);
	}

	private static void cliquerCarte(ClientGameTestContext ctx, String nom) {
		double[] p = ctx.computeOnClient(mc -> { int[] z = ((CarteEcran) mc.gui.screen()).zone(nom); return z == null ? null : new double[] { z[0] * mc.getWindow().getGuiScale(), z[1] * mc.getWindow().getGuiScale() }; });
		vrai(p != null, "absent de la carte : " + nom);
		ctx.getInput().setCursorPos(p[0], p[1]);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(4);
	}

	/** La fenêtre d'abord, puis l'échelle : Minecraft refuse une échelle trop grande pour la fenêtre du moment. */
	/** Attend ce moment de la scène en cours, puis prend une capture. */
	private static void scene(ClientGameTestContext ctx, String nom, double t) {
		for (int i = 0; i < 1200 && ctx.computeOnClient(mc -> Votes.temps() >= 0 && Votes.temps() < t); i++) ctx.waitTick();
		ctx.takeScreenshot("votes-" + nom + "-" + String.valueOf(t).replace('.', '_'));
		ElyndraClient.LOG.info("[Essai votes] {} {} : {}", nom, t, ctx.computeOnClient(mc -> Votes.etat() + ", " + Cinematique.etat()));
	}

	/** La fête des votes : chaque scène du dragon, dans un vrai monde. */
	/** Une notification comme le serveur l'envoie. */
	private static String notif(int id, String type, String nom, String valeur, int secondes, String plus) { return "{\"i\":" + id + ",\"t\":\"" + type + "\",\"n\":\"" + nom + "\",\"v\":\"" + valeur + "\",\"s\":" + secondes + plus + "}"; }
	private static final java.util.List<String> reponses = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
	private static boolean notifsPrets;

	/** Un message du groupe : « pseudo Voie niveau état vie max loin » par compagnon. */
	private static byte[] groupe(String... l) {
		var b = new java.io.ByteArrayOutputStream();
		try (var o = new java.io.DataOutputStream(b)) {
			o.writeByte(1); o.writeByte(l.length);
			for (String x : l) {
				String[] m = x.split(" ");
				byte[] n = m[0].getBytes(java.nio.charset.StandardCharsets.UTF_8);
				o.writeByte(n.length); o.write(n); o.writeByte(Integer.parseInt(m[1])); o.writeShort(Integer.parseInt(m[2])); o.writeByte(Integer.parseInt(m[3]));
				for (int i = 4; i < 7; i++) o.writeShort(Integer.parseInt(m[i]));
			}
		} catch (java.io.IOException e) { throw new IllegalStateException(e); }
		return b.toByteArray();
	}

	static void ordre(TestSingleplayerContext monde, String c) { monde.getServer().runCommand(c); }

	// ---- l'échange et l'argent : un faux serveur tient la table, le vrai écran du mod la montre
	private static boolean trocPret;
	private static final java.util.List<long[]> trocs = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
	private static byte[] troc(int genre, java.util.function.Consumer<java.nio.ByteBuffer> quoi) {
		java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(600).put((byte) 1).put((byte) genre);
		quoi.accept(b);
		return java.util.Arrays.copyOf(b.array(), b.position());
	}
	private static void fiche(java.nio.ByteBuffer b, int voie, int niveau, String nom) { byte[] n = nom.getBytes(StandardCharsets.UTF_8); b.put((byte) voie).putShort((short) niveau).putShort((short) n.length).put(n); }
	private static byte[] table(int offre, int compte, int accords, int reste, long bourse, long a, long c, int... cases) {
		return troc(1, b -> { b.putInt(7).putInt(offre).put((byte) compte).put((byte) (accords | 4)).putShort((short) reste).putLong(bourse).putLong(a).putLong(c).put((byte) (cases.length / 2)); for (int x : cases) b.put((byte) x); fiche(b, 1, 31, "Kael"); fiche(b, 2, 26, "Lunaria"); });
	}
	private static void essaiEchange(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		if (!trocPret) {
			trocPret = true;
			ServerPlayNetworking.registerGlobalReceiver(Serveur.Troc.TYPE, (m, c) -> { var b = java.nio.ByteBuffer.wrap(m.octets()); int l = m.octets().length, x = b.get(1); trocs.add(l == 22 ? new long[] { l, x, b.getInt(2), b.getInt(6), b.getInt(10), b.getLong(14) } : new long[] { l, x, b.getLong(2), b.getLong(10), b.getLong(18) }); });
		}
		trocs.clear();
		int e = 4;
		java.util.function.Consumer<byte[]> dire = x -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Troc(x)))); ctx.waitTicks(4); };
		java.util.function.Supplier<String> ou = () -> ctx.computeOnClient(mc -> fr.elyndra.client.Echange.ecran());
		java.util.function.BiConsumer<String, Integer> clic = (nom, bouton) -> {
			double[] m = ctx.computeOnClient(mc -> fr.elyndra.client.Echange.milieu(nom));
			vrai(m != null, "pas de bouton « " + nom + " » dans " + ou.get());
			ctx.getInput().setCursorPos(m[0] * ctx.computeOnClient(mc -> mc.getWindow().getGuiScale()), m[1] * ctx.computeOnClient(mc -> mc.getWindow().getGuiScale())); ctx.waitTicks(2); ctx.getInput().pressMouse(bouton); ctx.waitTicks(3);
		};
		java.util.function.Supplier<String> dit = () -> { StringBuilder s = new StringBuilder(); synchronized (trocs) { for (long[] t : trocs) s.append(java.util.Arrays.toString(t)); trocs.clear(); } return s.toString(); };
		for (String c : new String[] { "clear @a", "item replace entity @a container.9 with minecraft:golden_apple 24", "item replace entity @a container.10 with minecraft:diamond 7", "item replace entity @a container.12 with minecraft:ender_pearl 9", "item replace entity @a container.20 with minecraft:amethyst_shard 41", "item replace entity @a container.31 with minecraft:oak_log 64", "item replace entity @a container.0 with minecraft:diamond_sword", "item replace entity @a container.1 with minecraft:bread 12", "item replace entity @a container.8 with minecraft:potion[potion_contents=healing]" }) ordre(monde, c);
		net.minecraft.world.SimpleContainer table = new net.minecraft.world.SimpleContainer(54);
		Runnable ouvrir = () -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.openMenu(new SimpleMenuProvider((i, inv, j) -> net.minecraft.world.inventory.ChestMenu.sixRows(i, inv, table), Component.literal("\uE131 Échange d'objets"))))); ctx.waitTicks(4); };
		java.util.function.BiConsumer<Integer, ItemStack> mettre = (i, s) -> { monde.getServer().runOnServer(q -> table.setItem(i, s)); ctx.waitTicks(3); };
		// la fenêtre du serveur devient la nôtre ; sans nouvelles, l'ancienne revient
		ouvrir.run();
		vrai(ou.get().equals("echange"), "l'échange n'est pas habillé : " + ou.get());
		ctx.waitTicks(50);
		vrai(ou.get().equals("ContainerScreen"), "sans nouvelles du serveur, l'ancienne fenêtre ne revient pas : " + ou.get());
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);
		ouvrir.run();
		dire.accept(table(1, 0, 0, 0, 12480, 0, 0));
		vrai(ou.get().equals("echange"), "l'échange ne s'ouvre pas : " + ou.get());
		clic.accept("accepter", 0);
		vrai(dit.get().isEmpty(), "un accord part sur une table vide");
		// son sac : gauche toute la pile, droit un seul, molette un de plus
		clic.accept("sac.9", 0); vrai(dit.get().equals("[22, 5, 7, 1, 9, 24]"), "clic gauche dans le sac");
		clic.accept("sac.20", 1); vrai(dit.get().equals("[22, 5, 7, 1, 20, 1]"), "clic droit dans le sac");
		clic.accept("sac.15", 0); vrai(dit.get().isEmpty(), "une case vide envoie quelque chose");
		monde.getServer().runOnServer(q -> { table.setItem(9, new ItemStack(net.minecraft.world.item.Items.GOLDEN_APPLE, 24)); table.setItem(10, new ItemStack(net.minecraft.world.item.Items.AMETHYST_SHARD, 5)); table.setItem(14, new ItemStack(net.minecraft.world.item.Items.BLAZE_POWDER, 1)); table.setItem(15, new ItemStack(net.minecraft.world.item.Items.GHAST_TEAR, 4)); });
		dire.accept(table(5, 0, 0, 0, 12480, 500, 1200, 9, 24, 20, 5));
		ctx.waitTicks(90);
		ctx.takeScreenshot("echange-1-en-cours");
		clic.accept("moi.1", 1); vrai(dit.get().equals("[22, 5, 7, 5, 20, 4]"), "clic droit sur la table");
		clic.accept("moi.0", 0); vrai(dit.get().equals("[22, 5, 7, 5, 9, 0]"), "clic gauche sur la table");
		ctx.getInput().scroll(-1); ctx.waitTicks(2); vrai(dit.get().equals("[22, 5, 7, 5, 9, 23]"), "molette sur la table");
		// la somme : au clavier, bornée par la bourse
		clic.accept("changer", 0);
		for (int i = 0; i < 4; i++) { ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); ctx.waitTicks(1); }
		ctx.getInput().typeChars("99999"); ctx.waitTicks(3); ctx.takeScreenshot("echange-2-trop"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3);
		vrai(dit.get().isEmpty(), "une somme trop grande est partie");
		for (int i = 0; i < 2; i++) { ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); ctx.waitTicks(1); }
		ctx.getInput().typeChars("a"); ctx.waitTicks(1); ctx.takeScreenshot("echange-3-somme"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3);
		vrai(dit.get().equals("[22, 3, 7, 5, 0, 999]"), "la somme");
		clic.accept("changer", 0); ctx.getInput().typeChars("1"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		vrai(dit.get().isEmpty() && ou.get().equals("echange"), "Échap pendant la somme ferme l'échange");
		// elle est d'accord, puis elle retire un objet : c'est montré, et l'accord attend
		dire.accept(table(5, 0, 2, 0, 12480, 999, 1200, 9, 24, 20, 5)); ctx.waitTicks(2); ctx.takeScreenshot("echange-4-un-accord");
		monde.getServer().runOnServer(q -> { table.setItem(14, new ItemStack(net.minecraft.world.item.Items.SUGAR, 1)); });
		dire.accept(table(6, 0, 0, 1500, 12480, 999, 1200, 9, 24, 20, 5));
		clic.accept("accepter", 0); vrai(dit.get().isEmpty(), "un accord part juste après un changement");
		ctx.takeScreenshot("echange-5-offre-changee");
		ctx.waitTicks(34); clic.accept("accepter", 0); vrai(dit.get().equals("[22, 1, 7, 6, 0, 0]"), "l'accord");
		dire.accept(table(6, 0, 1, 0, 12480, 999, 1200, 9, 24, 20, 5)); ctx.takeScreenshot("echange-6-moi");
		clic.accept("sac.10", 0);
		dit.get();
		dire.accept(table(6, 2, 3, 0, 12480, 999, 1200, 9, 24, 20, 5)); ctx.takeScreenshot("echange-7-compte-a-rebours");
		clic.accept("avis", 0); vrai(dit.get().equals("[22, 2, 7, 6, 0, 0]"), "changer d'avis");
		// un mot du serveur, une bulle, des messages abîmés
		dire.accept(table(7, 0, 0, 0, 12480, 999, 1200, 9, 24, 20, 5));
		dire.accept(troc(2, b -> { byte[] t = "Ton sac est trop plein pour tout recevoir.".getBytes(StandardCharsets.UTF_8); b.putShort((short) t.length).put(t); })); ctx.takeScreenshot("echange-8-refus");
		double[] bulle = ctx.computeOnClient(mc -> fr.elyndra.client.Echange.milieu("sac.0")); ctx.getInput().setCursorPos(bulle[0] * e, bulle[1] * e); ctx.waitTicks(80); ctx.takeScreenshot("echange-9-bulle");
		int av = ctx.computeOnClient(mc -> fr.elyndra.client.Echange.ignores());
		byte[] bon = table(8, 0, 0, 0, 12480, 0, 0);
		for (byte[] m : new byte[][] { {}, { 1 }, { 2, 0 }, { 1, 9 }, { 1, 0, 0 }, java.util.Arrays.copyOf(bon, bon.length - 1), java.util.Arrays.copyOf(bon, bon.length + 1), table(8, 0, 0, 0, -5, 0, 0), table(8, 0, 0, 0, 5, 0, 0, 99, 1), new byte[4000] }) dire.accept(m);
		vrai(ctx.computeOnClient(mc -> fr.elyndra.client.Echange.ignores()) == av + 10 && ou.get().equals("echange"), "un message abîmé est passé");
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 } }) { ecran(ctx, t[0], t[1], t[2]); ctx.waitTicks(6); ctx.takeScreenshot("echange-t-" + t[0]); double[] z = ctx.computeOnClient(mc -> fr.elyndra.client.Echange.milieu("annuler")); vrai(z != null && z[1] * t[2] < t[1] - 4, "« Annuler » sort de l'écran en " + t[0]); }
		ecran(ctx, 1920, 1080, 4); ctx.waitTicks(6);
		// fermer ferme vraiment la fenêtre du serveur
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(5);
		vrai(ou.get().equals("rien") && monde.getServer().computeOnServer(q -> q.getPlayerList().getPlayers().stream().allMatch(p -> p.containerMenu == p.inventoryMenu)), "Échap ne ferme pas l'échange chez le serveur");
		// une autre fenêtre du serveur n'est pas touchée
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.openMenu(new SimpleMenuProvider((i, inv, j) -> net.minecraft.world.inventory.ChestMenu.sixRows(i, inv, table), Component.literal("Banque"))))); ctx.waitTicks(4);
		vrai(ou.get().equals("ContainerScreen"), "une autre fenêtre est habillée : " + ou.get());
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);

		// l'argent
		dit.get();
		long lui = 0x1122334455667788L, elle = 42;
		byte[] argent = troc(3, b -> { b.putLong(lui).putLong(elle).putLong(12480).putLong(1000000); fiche(b, 2, 26, "Lunaria"); });
		dire.accept(argent); ctx.waitTicks(8);
		vrai(ou.get().equals("argent"), "le panneau d'argent ne s'ouvre pas : " + ou.get());
		ctx.takeScreenshot("argent-1-choisis");
		clic.accept("valider", 0); vrai(dit.get().isEmpty(), "zéro pièce est parti");
		clic.accept("plus.100", 0); clic.accept("plus.1000", 0); clic.accept("effacer", 0); clic.accept("plus.10", 0);
		ctx.getInput().typeChars("5"); ctx.waitTicks(2); ctx.takeScreenshot("argent-2-donner");
		clic.accept("valider", 0); clic.accept("valider", 0);
		vrai(dit.get().equals("[26, 7, " + lui + ", 42, 105]"), "donner 105 pièces, une seule fois");
		ctx.waitTicks(26); ctx.getInput().typeChars("000"); ctx.waitTicks(2); ctx.takeScreenshot("argent-3-pas-assez"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3);
		vrai(dit.get().isEmpty(), "plus que sa bourse");
		clic.accept("demander", 0); ctx.takeScreenshot("argent-4-demander"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3);
		vrai(dit.get().equals("[26, 8, " + lui + ", 42, 105000]"), "demander");
		dire.accept(troc(4, b -> b.putLong(105000))); ctx.waitTicks(3); ctx.takeScreenshot("argent-5-attend");
		clic.accept("tomber", 0); vrai(dit.get().equals("[26, 9, " + lui + ", 42, 0]") && ou.get().equals("rien"), "laisser tomber");
		dire.accept(argent); dire.accept(troc(0, b -> {})); vrai(ou.get().equals("rien"), "le serveur ne ferme pas le panneau");
		ecran(ctx, 854, 480, 2); dire.accept(argent); ctx.waitTicks(8); ctx.takeScreenshot("argent-6-petit"); clic.accept("croix", 0); vrai(ou.get().equals("rien") && dit.get().isEmpty(), "la croix");
		ecran(ctx, 1920, 1080, 4);
		ctx.runOnClient(mc -> fr.elyndra.client.Interface.optionEssai("joueur", 0, false)); dire.accept(argent); ctx.waitTicks(8); clic.accept("plus.100", 0); ctx.takeScreenshot("argent-7-a-plat"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		ctx.runOnClient(mc -> fr.elyndra.client.Interface.remettre());

		// le duel de magie : choisir la mise
		dit.get();
		byte[] choix = troc(5, b -> { b.putLong(lui).putLong(elle).putLong(12480); fiche(b, 2, 26, "Lunaria"); });
		dire.accept(choix); ctx.waitTicks(8);
		vrai(ou.get().equals("duel"), "le défi ne s'ouvre pas : " + ou.get());
		ctx.takeScreenshot("duel-1-sans-mise");
		clic.accept("defier", 0); clic.accept("defier", 0);
		vrai(dit.get().equals("[26, 10, " + lui + ", 42, 0]"), "défier sans mise, une seule fois");
		dire.accept(troc(6, b -> b.putLong(0).putInt(25000))); ctx.waitTicks(3); ctx.takeScreenshot("duel-2-parti-honneur");
		clic.accept("tomber", 0); vrai(dit.get().equals("[26, 9, " + lui + ", 42, 0]") && ou.get().equals("rien"), "laisser tomber le défi");
		dire.accept(choix); ctx.waitTicks(8);
		clic.accept("avec", 0); clic.accept("defier", 0); vrai(dit.get().isEmpty(), "une mise de zéro est partie");
		ctx.takeScreenshot("duel-3-mise-vide");
		clic.accept("plus.1000", 0); clic.accept("effacer", 0); clic.accept("plus.100", 0); ctx.getInput().typeChars("0"); ctx.waitTicks(2); ctx.takeScreenshot("duel-4-mise");
		ctx.getInput().typeChars("00"); ctx.waitTicks(2); ctx.takeScreenshot("duel-5-trop-haut");
		clic.accept("defier", 0); vrai(dit.get().isEmpty(), "une mise au-dessus de sa bourse est partie");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); ctx.waitTicks(1); ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); ctx.waitTicks(1);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3);
		vrai(dit.get().equals("[26, 10, " + lui + ", 42, 1000]"), "défier pour 1 000");
		dire.accept(troc(2, b -> { byte[] t = "Lunaria ne peut pas se battre maintenant.".getBytes(StandardCharsets.UTF_8); b.putShort((short) t.length).put(t); })); ctx.waitTicks(3); ctx.takeScreenshot("duel-6-refus");
		vrai(ou.get().equals("duel"), "un refus ferme le panneau");
		dire.accept(troc(6, b -> b.putLong(1000).putInt(25000))); ctx.waitTicks(3); ctx.takeScreenshot("duel-7-parti");
		dire.accept(troc(0, b -> {})); vrai(ou.get().equals("rien") && dit.get().isEmpty(), "le serveur ne ferme pas le défi");
		// un défi reçu : on lit avant d'accepter, et le clic qui ouvre n'accepte jamais
		byte[] recu = troc(7, b -> { b.putLong(lui).putLong(elle).putLong(500).putInt(20000); fiche(b, 2, 26, "Lunaria"); });
		dire.accept(recu); clic.accept("oui", 0); vrai(dit.get().isEmpty() && ou.get().equals("duel"), "un accord part tout de suite");
		ctx.waitTicks(16); ctx.takeScreenshot("duel-8-recu");
		clic.accept("oui", 0); clic.accept("oui", 0); vrai(dit.get().equals("[26, 11, " + lui + ", 42, 500]"), "accepter la mise lue");
		dire.accept(troc(0, b -> {}));
		dire.accept(troc(7, b -> { b.putLong(lui).putLong(elle).putLong(0).putInt(20000); fiche(b, 3, 31, "Un_Pseudo_Tres_L"); })); ctx.waitTicks(16); ctx.takeScreenshot("duel-9-recu-honneur");
		clic.accept("non", 0); vrai(dit.get().equals("[26, 12, " + lui + ", 42, 0]"), "refuser");
		dire.accept(troc(0, b -> {}));
		dire.accept(recu); clic.accept("croix", 0); vrai(ou.get().equals("rien") && dit.get().isEmpty(), "fermer un défi répond à sa place");
		dire.accept(troc(7, b -> { b.putLong(lui).putLong(elle).putLong(500).putInt(600); fiche(b, 2, 26, "Lunaria"); })); ctx.waitTicks(16); vrai(ou.get().equals("rien"), "un défi fini reste affiché");
		int av2 = ctx.computeOnClient(mc -> fr.elyndra.client.Echange.ignores());
		for (byte[] m : new byte[][] { java.util.Arrays.copyOf(choix, choix.length - 1), java.util.Arrays.copyOf(recu, recu.length + 1), troc(6, b -> b.putLong(5)), troc(6, b -> b.putLong(5).putInt(-1)), troc(7, b -> { b.putLong(lui).putLong(elle).putLong(-5).putInt(20000); fiche(b, 2, 26, "Lunaria"); }) }) dire.accept(m);
		vrai(ctx.computeOnClient(mc -> fr.elyndra.client.Echange.ignores()) == av2 + 5 && ou.get().equals("rien"), "un défi abîmé est passé");
		for (int[] t : new int[][] { { 854, 480, 2 }, { 1366, 768, 3 }, { 2560, 1440, 5 } }) { ecran(ctx, t[0], t[1], t[2]); dire.accept(choix); ctx.waitTicks(8); clic.accept("avec", 0); clic.accept("plus.100", 0); ctx.takeScreenshot("duel-t-" + t[0]); clic.accept("croix", 0); }
		ecran(ctx, 1920, 1080, 4);
		dit.get();
		ordre(monde, "clear @a");
		ElyndraClient.LOG.info("[Essai échange] tout est bon");
	}

	private static byte[] face(int voie, int niveau, int duel, int groupe, int demande, String somme, String nom) {
		byte[] n = nom.getBytes(java.nio.charset.StandardCharsets.UTF_8), q = somme.getBytes(java.nio.charset.StandardCharsets.UTF_8);
		return java.nio.ByteBuffer.allocate(26 + n.length + q.length).put((byte) 1).put((byte) 1).putLong(0x1122334455667788L).putLong(nom.hashCode()).put((byte) voie).putShort((short) niveau).put((byte) duel).put((byte) groupe).put((byte) demande)
			.put((byte) q.length).put(q).put((byte) n.length).put(n).array();
	}
	private static boolean facePrete;
	static final java.util.List<String> gestes = java.util.Collections.synchronizedList(new java.util.ArrayList<>());

	/** Un joueur en face : plaque, touche, liste (souris, chiffres, molette), refus, demande verte, réglage de la profondeur, messages abîmés ; puis les trois boutons du bas. Avec « rencontre », un film en plus. */
	private static void essaiRencontre(ClientGameTestContext ctx, boolean film) {
		if (!facePrete) {
			facePrete = true;
			ServerPlayNetworking.registerGlobalReceiver(Serveur.Face.TYPE, (m, c) -> gestes.add("face " + m.octets().length + " " + m.octets()[1]));
			ServerPlayNetworking.registerGlobalReceiver(Serveur.Bouton.TYPE, (m, c) -> gestes.add("bouton " + m.n()));
		}
		gestes.clear();
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			for (String c : new String[] { "gamerule minecraft:spawn_mobs false", "time set 13000", "fill -8 -61 -5 9 -61 12 minecraft:spruce_planks", "fill -8 -60 -5 9 -55 12 minecraft:spruce_planks hollow", "fill -7 -60 -4 8 -56 11 minecraft:air", "fill -8 -61 -5 9 -61 12 minecraft:spruce_planks",
				"fill -7 -60 11 8 -57 11 minecraft:bookshelf", "fill -7 -60 -4 -7 -57 11 minecraft:bookshelf", "fill 8 -60 -4 8 -57 11 minecraft:bookshelf",
				"fill -7 -60 11 -7 -56 11 minecraft:stripped_dark_oak_log", "fill -3 -60 11 -3 -56 11 minecraft:stripped_dark_oak_log", "fill 2 -60 11 2 -56 11 minecraft:stripped_dark_oak_log", "fill 6 -60 11 6 -56 11 minecraft:stripped_dark_oak_log",
				"fill -1 -60 10 1 -60 10 minecraft:campfire", "fill -2 -60 10 -2 -58 10 minecraft:stone_bricks", "fill 2 -60 10 2 -58 10 minecraft:stone_bricks", "fill -2 -57 10 2 -57 10 minecraft:stone_brick_slab",
				"fill -3 -56 0 -3 -56 11 minecraft:stripped_dark_oak_log[axis=z]", "fill 4 -56 0 4 -56 11 minecraft:stripped_dark_oak_log[axis=z]", "setblock -3 -57 6 minecraft:lantern[hanging=true]", "setblock 4 -57 6 minecraft:lantern[hanging=true]", "setblock -3 -57 1 minecraft:lantern[hanging=true]", "setblock 4 -57 1 minecraft:lantern[hanging=true]", "setblock 0 -57 8 minecraft:lantern[hanging=true]",
				"fill -2 -60 1 3 -60 8 minecraft:red_carpet", "setblock -5 -60 7 minecraft:barrel", "setblock -5 -59 7 minecraft:candle[candles=3,lit=true]", "setblock 6 -60 7 minecraft:enchanting_table", "setblock 6 -60 4 minecraft:lectern[facing=west]", "setblock -5 -60 4 minecraft:potted_azalea_bush",
				"summon minecraft:mannequin 0.5 -60 6.0 {Tags:[\"lui\"],Rotation:[180f,0f],NoGravity:1b,immovable:1b,hide_description:1b,profile:{texture:\"minecraft:entity/player/slim/makena\"},equipment:{chest:{id:\"minecraft:leather_chestplate\",count:1,components:{\"minecraft:dyed_color\":4006498}},legs:{id:\"minecraft:leather_leggings\",count:1,components:{\"minecraft:dyed_color\":2302788}},feet:{id:\"minecraft:leather_boots\",count:1,components:{\"minecraft:dyed_color\":2302788}},mainhand:{id:\"minecraft:blaze_rod\",count:1}}}",
				"summon minecraft:mannequin -4.2 -60 8.6 {Rotation:[210f,0f],immovable:1b,hide_description:1b,profile:{texture:\"minecraft:entity/player/wide/noor\"}}", "weather clear", "tp @a 0.5 -60 0.5 0 0" }) ordre(monde, c);
			ctx.runOnClient(mc -> { fr.elyndra.client.Interface.remettre(); mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); mc.options.fov().set(70); });
			ecran(ctx, 1920, 1080, 4);
			ctx.waitTicks(30);
			ctx.runOnClient(mc -> { for (var x : mc.level.entitiesForRendering()) if (x.getType().getDescriptionId().endsWith("mannequin") && Math.abs(x.getX() - .5) < .3) Rencontre.essai = x; });
			vrai(ctx.computeOnClient(mc -> Rencontre.essai != null), "personne dans la taverne");
			java.util.function.Consumer<byte[]> dire = x -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Face(x)))); ctx.waitTicks(20); };
			// le serveur le déplace aussi : sinon il le ramènerait
			java.util.function.BiConsumer<Double, Float> place = (z, y) -> { ordre(monde, String.format(java.util.Locale.ROOT, "tp @a %.3f -60 %.3f %.2f 4", .5 + (3.2 - Math.min(3.2, z)) * .02, z, y)); ctx.runOnClient(mc -> { double x = .5 + (3.2 - Math.min(3.2, z)) * .02; mc.player.setPos(x, -60, z); mc.player.xo = x; mc.player.zo = z; mc.player.yo = -60; mc.player.setYRot(y); mc.player.setXRot(4); mc.player.yRotO = y; mc.player.xRotO = 4; mc.player.setDeltaMovement(0, 0, 0); }); };
			java.util.function.Supplier<int[]> etat = () -> ctx.computeOnClient(mc -> Rencontre.etat());
			java.util.function.Supplier<Boolean> libre = () -> ctx.computeOnClient(mc -> mc.gui.screen() == null);
			int e = 4, f = GLFW.GLFW_KEY_F;
			place.accept(3.0, -6F); ctx.waitTicks(5);
			// personne en face : la touche reste celle du jeu, rien ne part
			ctx.getInput().pressKey(f); ctx.waitTicks(4);
			vrai(libre.get() && gestes.isEmpty() && etat.get()[0] == 0, "F sans personne : " + gestes);
			dire.accept(face(2, 26, 0, 0, 0, "", "Lunaria"));
			vrai(etat.get()[0] == 100 && etat.get()[1] == 0, "la plaque n'arrive pas : " + java.util.Arrays.toString(etat.get()) + ctx.computeOnClient(mc -> Rencontre.pourquoi()));
			vrai(ctx.computeOnClient(mc -> fr.elyndra.client.Relief.lettres) > 20, "les lettres ne sont pas inclinées");
			ctx.takeScreenshot("rencontre-1-plaque");
			// la touche ouvre la liste, et le dit
			ctx.getInput().pressKey(f); ctx.waitTicks(14);
			vrai(!libre.get() && etat.get()[1] == 100 && gestes.equals(java.util.List.of("face 18 8")), "la liste ne s'ouvre pas : " + gestes);
			ctx.takeScreenshot("rencontre-2-liste");
			// la souris choisit la bonne ligne, dans le panneau tourné
			for (int i : new int[] { 5, 3, 1 }) {
				double[] m = ctx.computeOnClient(mc -> Rencontre.ligne(i));
				ctx.getInput().setCursorPos(m[0] * e - 3, m[1] * e); ctx.waitTicks(1); ctx.getInput().setCursorPos(m[0] * e, m[1] * e); ctx.waitTicks(3);
				vrai(etat.get()[2] == i, "la souris sur la ligne " + i + " choisit " + etat.get()[2]);
			}
			ctx.getInput().scroll(-1); ctx.waitTicks(2);
			vrai(etat.get()[2] == 2, "la molette : " + etat.get()[2]);
			double[] clic = ctx.computeOnClient(mc -> Rencontre.ligne(3));
			ctx.getInput().setCursorPos(clic[0] * e, clic[1] * e); ctx.waitTicks(2); ctx.getInput().pressMouse(0); ctx.waitTicks(4);
			vrai(libre.get() && gestes.size() == 2 && gestes.get(1).equals("face 18 4"), "le clic sur « Inviter en groupe » : " + gestes);
			// un chiffre ; un duel impossible ici, un joueur déjà dans le groupe
			dire.accept(face(4, 8, 1, 1, 0, "", "UnPseudoTresLong"));
			ctx.getInput().pressKey(f); ctx.waitTicks(14);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_3); ctx.waitTicks(3); ctx.getInput().pressKey(GLFW.GLFW_KEY_4); ctx.waitTicks(3);
			vrai(!libre.get() && gestes.size() == 3, "une ligne grisée a servi : " + gestes);
			ctx.takeScreenshot("rencontre-3-hors-velika");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_1); ctx.waitTicks(3);
			vrai(libre.get() && gestes.size() == 4 && gestes.get(3).equals("face 18 1"), "le chiffre 1 : " + gestes);
			// déjà ami, ou demande déjà envoyée : la ligne le dit et ne sert plus ; « Voir son profil » ouvre le menu du jeu
			java.util.List<String> ordres = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
			net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.COMMAND.register(ordres::add);
			for (int ami : new int[] { 2, 4 }) {
				int avant = gestes.size();
				dire.accept(face(2, 26, 0, ami, 0, "", "Lunaria"));
				ctx.getInput().pressKey(f); ctx.waitTicks(14);
				ctx.getInput().pressKey(GLFW.GLFW_KEY_5); ctx.waitTicks(3);
				vrai(!libre.get() && gestes.size() == avant + 1, "ajouter un ami qu'on a déjà : " + gestes);
				double[] loin = ctx.computeOnClient(mc -> Rencontre.ligne(0)); ctx.getInput().setCursorPos(loin[0] * e - 3, loin[1] * e); ctx.waitTicks(1); ctx.getInput().setCursorPos(loin[0] * e, loin[1] * e); ctx.waitTicks(6);
				ctx.takeScreenshot(ami == 2 ? "rencontre-3-deja-ami" : "rencontre-3-demande-envoyee");
				if (ami == 2) { ctx.getInput().pressKey(GLFW.GLFW_KEY_6); ctx.waitTicks(4); vrai(libre.get() && ordres.equals(java.util.List.of("profil Lunaria")), "voir son profil : " + ordres); }
				else { ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(8); }
			}
			gestes.clear(); for (int i = 0; i < 4; i++) gestes.add("avant");
			dire.accept(face(4, 8, 1, 1, 0, "", "UnPseudoTresLong"));
			// Échap ferme sans rien faire
			ctx.getInput().pressKey(f); ctx.waitTicks(8); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(8);
			vrai(libre.get() && gestes.size() == 5, "Échap : " + gestes);
			// il s'éloigne : la liste se ferme
			ctx.getInput().pressKey(f); ctx.waitTicks(8); place.accept(-2.5, -6F); ctx.waitTicks(6);
			vrai(libre.get(), "la liste reste ouverte quand il est loin");
			place.accept(3.0, -6F); ctx.waitTicks(10);
			// une demande : verte, et l'accord ne part pas dans la première seconde
			gestes.clear();
			monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Face(face(2, 26, 0, 0, 3, "500 ◎", "Lunaria"))))); ctx.waitTicks(4);
			ctx.getInput().pressKey(f); ctx.waitTicks(3);
			vrai(gestes.isEmpty() && libre.get(), "accepté par accident : " + gestes);
			ctx.waitTicks(30);
			ctx.takeScreenshot("rencontre-4-demande");
			ctx.getInput().pressKey(f); ctx.waitTicks(3); ctx.getInput().pressKey(f); ctx.waitTicks(3);
			vrai(gestes.equals(java.util.List.of("face 18 7")) && libre.get(), "la touche n'accepte pas : " + gestes);
			// abîmés : l'affichage d'avant reste
			byte[] bon = face(2, 26, 0, 0, 0, "", "Lunaria");
			dire.accept(bon);
			for (byte[] m : new byte[][] { {}, { 2, 0 }, { 1, 5 }, java.util.Arrays.copyOf(bon, bon.length - 2), java.util.Arrays.copyOf(bon, bon.length + 1), face(1, 1, 0, 0, 0, "", "<b>a"), face(1, 1, 0, 0, 9, "", "Kael"), new byte[4000] }) dire.accept(m);
			vrai(etat.get()[3] == 8 && etat.get()[0] == 100, "un message abîmé change la plaque : " + java.util.Arrays.toString(etat.get()));
			// tout près, petit écran, sans profondeur, puis déplacé par le joueur
			place.accept(4.7, -6F); ctx.waitTicks(3); ctx.getInput().pressKey(f); ctx.waitTicks(14); ctx.takeScreenshot("rencontre-5-tout-pres"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			place.accept(3.0, -6F); ecran(ctx, 1366, 768, 3); ctx.waitTicks(8); ctx.getInput().pressKey(f); ctx.waitTicks(14); ctx.takeScreenshot("rencontre-6-petit-ecran"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ecran(ctx, 1920, 1080, 4); ctx.waitTicks(8);
			ctx.runOnClient(mc -> fr.elyndra.client.Interface.optionEssai("joueur", 0, false));
			ctx.getInput().pressKey(f); ctx.waitTicks(14); ctx.takeScreenshot("rencontre-7-a-plat");
			double[] plat = ctx.computeOnClient(mc -> Rencontre.ligne(4)); ctx.getInput().setCursorPos(plat[0] * e - 3, plat[1] * e); ctx.waitTicks(1); ctx.getInput().setCursorPos(plat[0] * e, plat[1] * e); ctx.waitTicks(3);
			vrai(etat.get()[2] == 4, "à plat, la souris choisit " + etat.get()[2]);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(6);
			ctx.runOnClient(mc -> { fr.elyndra.client.Interface.optionEssai("joueur", 0, true); fr.elyndra.client.Interface.bouger("joueur", 40, 60, 80); });
			ctx.getInput().pressKey(f); ctx.waitTicks(14);
			double[] mis = ctx.computeOnClient(mc -> Rencontre.ligne(5)); ctx.getInput().setCursorPos(mis[0] * e - 3, mis[1] * e); ctx.waitTicks(1); ctx.getInput().setCursorPos(mis[0] * e, mis[1] * e); ctx.waitTicks(3);
			ctx.takeScreenshot("rencontre-8-deplace");
			vrai(etat.get()[2] == 5 && mis[0] < 220, "déplacé, la souris choisit " + etat.get()[2]);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.runOnClient(mc -> fr.elyndra.client.Interface.remettre()); ctx.waitTicks(4);
			// caché par le joueur : la touche redevient celle du jeu
			gestes.clear();
			ctx.runOnClient(mc -> fr.elyndra.client.Interface.cacher("joueur")); ctx.getInput().pressKey(f); ctx.waitTicks(4);
			vrai(libre.get() && gestes.isEmpty(), "caché, la touche sert encore : " + gestes);
			ctx.runOnClient(mc -> fr.elyndra.client.Interface.remettre());
			dire.accept(new byte[] { 1, 0 });
			vrai(etat.get()[0] == 0, "la plaque reste sans personne");

			// les trois boutons : rien tant que le serveur ne dit rien, puis chacun sa touche
			for (int k : new int[] { GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_Z }) { ctx.getInput().pressKey(k); ctx.waitTicks(8); }
			vrai(gestes.isEmpty(), "un bouton part sans le serveur : " + gestes);
			monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Bouton(1)))); ctx.waitTicks(6);
			for (int k : new int[] { GLFW.GLFW_KEY_G, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_H, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_Z }) { ctx.getInput().pressKey(k); ctx.waitTicks(12); }
			vrai(gestes.equals(java.util.List.of("bouton 0", "bouton 1", "bouton 2", "bouton 3", "bouton 4")) && libre.get(), "les touches G, C, H, X, Z : " + gestes);
			ctx.takeScreenshot("raccourcis-1-normal");
			monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Notif(notif(77, "ami", "Kael", "", 0, "").getBytes(java.nio.charset.StandardCharsets.UTF_8))))); ctx.waitTicks(8);
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT); ctx.waitTicks(4);
			double[] b = ctx.computeOnClient(mc -> Raccourcis.milieu(0));
			ctx.getInput().setCursorPos(b[0] * e, b[1] * e); ctx.waitTicks(4); ctx.takeScreenshot("raccourcis-2-souris");
			ctx.getInput().pressMouse(0); ctx.waitTicks(8);
			vrai(gestes.size() == 6 && gestes.get(5).equals("bouton 0"), "le clic sur les montures : " + gestes);
			double[] fer = ctx.computeOnClient(mc -> Raccourcis.milieu(4)); ctx.getInput().setCursorPos(fer[0] * e, fer[1] * e); ctx.waitTicks(8); ctx.takeScreenshot("raccourcis-4-derniere"); ctx.getInput().pressMouse(0); ctx.waitTicks(8);
			vrai(gestes.size() == 7 && gestes.get(6).equals("bouton 4"), "le clic sur la dernière monture : " + gestes);
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT); ctx.waitTicks(4);
			// une main gauche occupée : ils se décalent
			ordre(monde, "item replace entity @a weapon.offhand with minecraft:shield"); ctx.waitTicks(6); ctx.takeScreenshot("raccourcis-3-main-gauche");
			ordre(monde, "item replace entity @a weapon.offhand with minecraft:air");
			ElyndraClient.LOG.info("[Essai rencontre] tout est bon");
			essaiEchange(ctx, monde);
			if (film) {
				ctx.runOnClient(mc -> { Notifs.vider(); Rencontre.pas = .05; });
				for (int i = 0; i < 230; i++) {
					double t = i / 20.0, q = Math.clamp(t / 1.6, 0, 1); q = q * q * (3 - 2 * q);
					float y = -6 + (t > 5.4 && t < 7.6 ? (float) (5 * Math.sin((t - 5.4) / 2.2 * 2 * Math.PI)) : 0);
					if (i == 26) monde.getServer().runOnServer(z -> z.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Face(bon))));
					if (i == 48) ctx.getInput().pressKey(f);
					if (i >= 62 && i <= 92 && i % 6 == 2) ctx.getInput().pressKey(GLFW.GLFW_KEY_DOWN);
					if (i == 160) ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
					if (i == 172) monde.getServer().runOnServer(z -> z.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Face(face(2, 26, 0, 0, 3, "", "Lunaria")))));
					place.accept(-1.5 + 4.6 * q, y); ctx.waitTicks(1); place.accept(-1.5 + 4.6 * q, y);
					ctx.takeScreenshot(String.format("film%03d", i));
				}
			}
		} finally {
			ctx.runOnClient(mc -> { Rencontre.essai = null; Rencontre.pas = 0; mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		}
	}

	private static void essaiGroupe(ClientGameTestContext ctx) {
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			String avant = ctx.computeOnClient(mc -> mc.options.languageCode);
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
			ecran(ctx, 1920, 1080, 4);
			java.util.function.Consumer<byte[]> dire = x -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Allies(x)))); ctx.waitTicks(15); };
			String[] tous = { "Kael 2 26 1 44 51 0", "Mira 3 23 0 39 42 0", "Brume 1 31 0 27 57 62", "Orso 4 25 0 9 48 0", "Selma 3 28 2 0 46 0", "Tibo 2 19 4 0 0 0" };
			dire.accept(groupe(tous));
			vrai(ctx.computeOnClient(mc -> Groupe.etat()[0]) == 6, "le groupe n'arrive pas");
			ctx.takeScreenshot("votes-groupe-tous");
			dire.accept(groupe("Un_Pseudo_Tres_L 2 45 1 1200 1200 1480", "Zoe 0 0 0 1 20 0", "Nyx 4 12 8 20 20 0"));
			ctx.takeScreenshot("votes-groupe-longs");
			// abîmé : l'affichage d'avant reste
			byte[] bon = groupe(tous);
			for (byte[] m : new byte[][] { {}, { 2, 0 }, { 1, 9 }, java.util.Arrays.copyOf(bon, bon.length - 3), java.util.Arrays.copyOf(bon, bon.length + 1), groupe("<b>a 1 1 0 1 1 0"), new byte[5000] }) dire.accept(m);
			vrai(ctx.computeOnClient(mc -> Groupe.etat()[0] == 3 && Groupe.etat()[1] == 7), "un message abîmé change le groupe : " + java.util.Arrays.toString(Groupe.etat()));
			dire.accept(groupe("Kael 2 26 1 44 51 0", "Mira 3 23 0 39 42 0", "Orso 4 25 0 9 48 62"));
			for (int[] e : new int[][] { { 1920, 1080, 3 }, { 1280, 720, 2 }, { 1366, 768, 3 }, { 2560, 1440, 4 } }) { ecran(ctx, e[0], e[1], e[2]); ctx.waitTicks(5); ctx.takeScreenshot("votes-groupe-" + e[0] + "-" + e[2]); }
			ecran(ctx, 1920, 1080, 4);
			dire.accept(new byte[] { 1, 0 });
			vrai(ctx.computeOnClient(mc -> !Groupe.present()), "le groupe quitté reste à l'écran");
			ctx.runOnClient(mc -> { mc.options.languageCode = avant; mc.getLanguageManager().setSelected(avant); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		}
	}

	/** Les notifications : arrivée, touches, clics, cloche, liste, donjon, messages abîmés, et ce qui part vraiment vers le serveur. */
	private static void essaiNotifs(ClientGameTestContext ctx) {
		if (!notifsPrets) { notifsPrets = true; ServerPlayNetworking.registerGlobalReceiver(Serveur.Notif.TYPE, (m, c) -> { StringBuilder b = new StringBuilder(); for (byte x : m.octets()) b.append(x).append(' '); reponses.add(b.toString().strip()); }); }
		reponses.clear();
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
			ecran(ctx, 1920, 1080, 4);
			String moi = ctx.computeOnClient(mc -> mc.player.getName().getString());
			java.util.function.Consumer<String> dire = x -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Notif(x.getBytes(java.nio.charset.StandardCharsets.UTF_8))))); ctx.waitTicks(4); };
			java.util.function.Supplier<int[]> etat = () -> ctx.computeOnClient(mc -> Notifs.etat());
			// sans suivi des quêtes
			dire.accept(notif(258, "groupe", moi, "", 60, ",\"l\":24,\"c\":\"Guérisseur\""));
			dire.accept(notif(7, "vote", "", "2", 0, ""));
			vrai(etat.get()[0] == 2 && etat.get()[3] == 2, "les notifications n'arrivent pas : " + java.util.Arrays.toString(etat.get()));
			ctx.waitTicks(20);
			ctx.takeScreenshot("votes-notifs-deux");
			// Y accepte la première, et elle seule
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_Y);
			ctx.waitTicks(5);
			vrai(reponses.equals(java.util.List.of("1 0 0 1 2 1")), "mauvaise réponse : " + reponses);
			vrai(etat.get()[0] == 1, "la carte reste");
			// U : « plus tard » pour le vote, rangé sans rien envoyer
			ctx.waitTicks(20);
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_U);
			ctx.waitTicks(5);
			vrai(reponses.size() == 1 && etat.get()[0] == 0 && etat.get()[1] == 1 && etat.get()[2] == 0, "« plus tard » : " + reponses + java.util.Arrays.toString(etat.get()));
			// une réponse trop rapide ne compte pas
			dire.accept(notif(9, "duel", "Nyxara", "500 ◎", 20, ",\"l\":26,\"c\":\"Nécromancien\""));
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_Y);
			ctx.waitTicks(2);
			vrai(reponses.size() == 1 && etat.get()[0] == 1, "une touche appuyée par accident répond");
			// avec le suivi des quêtes et la file
			monde.getServer().runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(suivi(0, new String[0][], new Q(1, 0, 1, "Les béliers de Clodomir", "La laine du moulin", "", new String[] { "Tondre les béliers|4|8" }, 1, 0, -190))))));
			dire.accept(notif(10, "ville", "Rodric", "Valombre", 300, ",\"l\":31"));
			dire.accept(notif(11, "echange", "UnPseudoTresLong", "", 30, ",\"l\":8,\"c\":\"Druide\""));
			dire.accept(notif(12, "argent", "Kael", "2 500 ◎", 30, ""));
			dire.accept(notif(13, "ami", "Lunaria", "", 0, ""));
			ctx.waitTicks(20);
			ctx.takeScreenshot("votes-notifs-file");
			// la même chose retirée par le serveur
			dire.accept("{\"r\":10}");
			vrai(etat.get()[0] == 4, "retirer ne retire pas");
			// souris : tchat ouvert, clic sur « refuser »
			ctx.setScreen(() -> new net.minecraft.client.gui.screens.ChatScreen("", false));
			ctx.waitTicks(5);
			int[] b = ctx.computeOnClient(mc -> Notifs.bouton(false));
			int ech = ctx.computeOnClient(mc -> (int) mc.getWindow().getGuiScale());
			ctx.getInput().setCursorPos(b[0] * ech + 1, b[1] * ech + 1);
			ctx.waitTicks(3);
			ctx.takeScreenshot("votes-notifs-tchat");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(5);
			vrai(reponses.size() == 2 && reponses.get(1).equals("1 0 0 0 9 0"), "le clic sur refuser : " + reponses);
			ctx.setScreen(() -> null);
			// en donjon : seul le groupe reste, sans bruit
			ctx.runOnClient(mc -> Votes.occuperEssai(true));
			ctx.waitTicks(4);
			vrai(etat.get()[0] == 0 && etat.get()[2] == 1, "les demandes restent en donjon : " + java.util.Arrays.toString(etat.get()));
			int sons = etat.get()[3];
			dire.accept(notif(20, "groupe", "Lunaria", "", 60, ""));
			dire.accept(notif(21, "enligne", "Kael", "", 10, ""));
			vrai(etat.get()[0] == 1 && etat.get()[3] == sons, "en donjon : " + java.util.Arrays.toString(etat.get()));
			ctx.waitTicks(16);
			ctx.takeScreenshot("votes-notifs-donjon");
			ctx.runOnClient(mc -> Votes.occuperEssai(false));
			// la liste, avec la touche K, puis une réponse dedans
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_K);
			ctx.waitTicks(10);
			vrai(etat.get()[2] == 0, "la cloche brille encore, liste ouverte");
			ctx.takeScreenshot("votes-notifs-liste");
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_K);
			ctx.waitTicks(5);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "K ne referme pas la liste");
			// ne pas déranger
			ctx.runOnClient(mc -> Notifs.calme(true));
			int avant = etat.get()[0];
			dire.accept(notif(30, "ami", "Kael", "", 0, ""));
			vrai(etat.get()[0] == avant && etat.get()[2] == 1, "« ne pas me déranger » dérange");
			ctx.runOnClient(mc -> Notifs.calme(false));
			// messages abîmés : rien ne bouge
			int[] e1 = etat.get();
			for (String x : new String[] { "", "{", "[]", "{\"i\":5}", "{\"i\":5,\"t\":\"inconnu\"}", "{\"i\":-5,\"t\":\"ami\"}", "{\"i\":\"x\",\"t\":\"ami\"}", "x".repeat(5000) }) dire.accept(x);
			int[] e2 = etat.get();
			vrai(e1[0] == e2[0] && e1[1] == e2[1] && e2[4] == 8, "message abîmé : " + java.util.Arrays.toString(e2));
			// du texte piégé reste du texte
			dire.accept(notif(40, "groupe", "§4Rouge\\n<b>", "", 60, ""));
			ecran(ctx, 1280, 720, 2);
			ctx.waitTicks(20);
			ctx.takeScreenshot("votes-notifs-petit");
			vrai(reponses.size() == 2, "une réponse est partie toute seule : " + reponses);
			ElyndraClient.LOG.info("[Essai notifs] tout est bon, {}", reponses);
		} finally {
			ctx.runOnClient(mc -> { Notifs.calme(false); mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		}
	}

	private static void essaiVotes(ClientGameTestContext ctx) {
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			ecran(ctx, 1920, 1080, 4);
			ctx.waitTicks(20);
			ctx.takeScreenshot("votes-rien");
			// la première fois, une bulle explique la barre ; la deuxième, plus rien
			String langue = ctx.computeOnClient(mc -> mc.options.languageCode);
			for (String q : new String[] { "fr_fr", langue }) {
				ctx.runOnClient(mc -> { mc.options.languageCode = q; mc.getLanguageManager().setSelected(q); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); Votes.revoirAide(); Votes.essai(1); });
				ctx.waitTicks(80);
				ctx.takeScreenshot("votes-aide-" + q);
				for (int n : new int[] { 3, 6, 10 }) { ctx.runOnClient(mc -> Votes.essai(n)); ctx.waitTicks(50); ctx.takeScreenshot("votes-mots-" + n + "-" + q); }
				ctx.runOnClient(mc -> Votes.essai(2)); ctx.waitTicks(190); ctx.takeScreenshot("votes-petite-" + q);
			}
			for (Object[] s : System.getenv("ELYNDRA_ESSAI_VOTES") == null ? new Object[][] { { 3, 4.0 }, { 250, 4.4, 18.4 } } : new Object[][] { { 3, 4.0 }, { 10, 4.4, 5.1, 5.45, 5.9, 6.4 }, { 50, .9, 1.4, 2.8, 4.0, 4.5, 8.9, 9.5, 10.6, 12.4, 17.6, 18.0, 18.6, 19.9 }, { 250, 1.3, 2.8, 3.8, 4.5, 6.8, 7.7, 9.3, 9.7, 15.0, 17.4, 20.4, 22.7 } }) {
				int n = (Integer) s[0];
				ctx.runOnClient(mc -> Votes.essai(n));
				ctx.waitTick();
				for (int i = 1; i < s.length; i++) scene(ctx, "" + n, (Double) s[i]);
			}
			for (int i = 0; i < 200 && ctx.computeOnClient(mc -> Votes.temps() >= 0); i++) ctx.waitTick();
			ctx.waitTicks(40);
			ctx.takeScreenshot("votes-bonus");
			String bilan = ctx.computeOnClient(mc -> Votes.bilan());
			ElyndraClient.LOG.info("[Essai votes] {}", bilan);
			vrai(ctx.computeOnClient(mc -> Sons.tous().stream().allMatch(x -> mc.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.withDefaultNamespace(x)) != null)), "un bruitage n'existe pas dans le jeu");
			// la même chose demandée par le serveur, pour toute l'équipe ; puis un message abîmé, qui ne doit rien faire
			ctx.runOnClient(mc -> Votes.arreter());
			monde.getServer().runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Fete(6, "Lumoonia"))));
			ctx.waitTicks(20);
			scene(ctx, "serveur", 2.0);
			vrai(ctx.computeOnClient(mc -> Votes.temps() >= 0), "le message du serveur ne lance rien");
			ctx.runOnClient(mc -> Votes.arreter());
			monde.getServer().runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> { ServerPlayNetworking.send(p, new Serveur.Fete(999, "Lumoonia")); ServerPlayNetworking.send(p, new Serveur.Fete(6, "<b>pas un pseudo")); }));
			ctx.waitTicks(10);
			vrai(ctx.computeOnClient(mc -> Votes.temps() < 0), "un message abîmé lance quelque chose");
			// en donjon : rien pour les votes, une ligne pour la fête, sans un bruit ; à la sortie, le dragon passe
			java.util.function.IntConsumer dire = n -> { monde.getServer().runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Fete(n, "")))); ctx.waitTicks(10); };
			ctx.runOnClient(mc -> Votes.essai(250));
			ctx.waitTicks(80);
			dire.accept(1001);
			vrai(ctx.computeOnClient(mc -> Votes.occupe() && Votes.ligne() && Votes.temps() < 0), "la fête continue alors qu'il entre en donjon");
			int avant = ctx.computeOnClient(mc -> Sons.joues());
			ctx.waitTicks(30);
			ctx.takeScreenshot("votes-donjon-250");
			dire.accept(6);
			vrai(ctx.computeOnClient(mc -> Votes.temps() < 0), "la barre se montre en donjon");
			dire.accept(50);
			ctx.waitTicks(20);
			ctx.takeScreenshot("votes-donjon-50");
			vrai(ctx.computeOnClient(mc -> Votes.ligne() && Votes.temps() < 0 && Sons.joues() == avant), "la fête fait du bruit en donjon");
			ctx.waitTicks(160);
			vrai(ctx.computeOnClient(mc -> !Votes.ligne()), "la ligne reste à l'écran");
			ctx.takeScreenshot("votes-donjon-apres");
			dire.accept(1000);
			for (int i = 0; i < 400 && ctx.computeOnClient(mc -> Votes.temps() < 13.8); i++) ctx.waitTick();
			vrai(ctx.computeOnClient(mc -> Votes.temps() >= 13 && fr.elyndra.client.Cinematique.temps() < 0), "le dragon ne passe pas à la sortie, ou la caméra bouge");
			ctx.takeScreenshot("votes-sortie-coucou");
			for (int i = 0; i < 200 && ctx.computeOnClient(mc -> Votes.temps() >= 0 && Votes.temps() < 18); i++) ctx.waitTick();
			ctx.takeScreenshot("votes-sortie-feux");
			ctx.runOnClient(mc -> Votes.arreter());
			ecran(ctx, 1280, 720, 2);
			ctx.runOnClient(mc -> Votes.essai(3));
			ctx.waitTick();
			vrai(ctx.computeOnClient(mc -> Votes.temps() >= 0), "trois votes ne lancent rien");
			scene(ctx, "petit-3", 4.0);
			ecran(ctx, 1920, 1080, 3);
			ctx.runOnClient(mc -> Votes.essai(50));
			ctx.waitTick();
			scene(ctx, "echelle3-50", 6.9);
			ctx.runOnClient(mc -> Votes.arreter());
			ctx.waitTicks(3);
			ctx.takeScreenshot("votes-fini");
			vrai(ctx.computeOnClient(mc -> Votes.temps() < 0), "le dragon est encore là après « stop »");
		}
	}

	private static double[] place(ClientGameTestContext ctx, String cle, boolean vraie) { return ctx.computeOnClient(mc -> Interface.zone(cle, vraie)); }
	private static String reglage(ClientGameTestContext ctx, String cle) { return ctx.computeOnClient(mc -> Interface.etat(cle)); }
	private static String editeur(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> mc.gui.screen() instanceof EcranInterface e ? e.etat() : "fermé"); }
	private static double[] zoneEditeur(ClientGameTestContext ctx, String nom) {
		double[] z = ctx.computeOnClient(mc -> ((EcranInterface) mc.gui.screen()).zone(nom));
		vrai(z != null, "absent de l'éditeur : " + nom);
		return z;
	}
	/** Fait défiler la liste à la molette, comme un joueur, jusqu'à voir cette ligne. */
	private static void derouler(ClientGameTestContext ctx, String nom) {
		String premier = ctx.computeOnClient(mc -> { EcranInterface e = (EcranInterface) mc.gui.screen(); for (String c : Interface.cles()) if (e.zone("module." + c) != null) return "module." + c; return ""; });
		double[] z = zoneEditeur(ctx, premier);
		ctx.getInput().setCursorPos(z[0], z[1]);
		ctx.getInput().scroll(40);
		ctx.waitTicks(3);
		for (int i = 0; i < 40 && ctx.computeOnClient(mc -> ((EcranInterface) mc.gui.screen()).zone(nom)) == null; i++) { ctx.getInput().scroll(-1); ctx.waitTicks(2); }
	}
	private static void cliquerEditeur(ClientGameTestContext ctx, String nom) {
		double[] z = zoneEditeur(ctx, nom);
		ctx.getInput().setCursorPos(z[0], z[1]);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(0);
		ctx.waitTicks(3);
	}
	/** Glisse d'un point à l'autre, en pixels, par petits pas comme une vraie main. */
	private static void glisser(ClientGameTestContext ctx, double x0, double y0, double x1, double y1) {
		ctx.getInput().setCursorPos(x0, y0);
		ctx.waitTicks(2);
		ctx.getInput().holdMouse(0);
		ctx.waitTicks(1);
		for (int i = 1; i <= 6; i++) { ctx.getInput().setCursorPos(x0 + (x1 - x0) * i / 6, y0 + (y1 - y0) * i / 6); ctx.waitTicks(1); }
	}
	private static void pres(double a, double b, String quoi) { vrai(Math.abs(a - b) < 1.3, quoi + " : " + a + " au lieu de " + b); }

	private static byte[] vraiVote(int jauge, int grande, int serie, int offerts, int sec, String de) {
		byte[] n = de.getBytes(java.nio.charset.StandardCharsets.UTF_8), m = new byte[8 + n.length];
		m[0] = 2; m[2] = (byte) jauge; m[3] = (byte) grande; m[4] = (byte) serie; m[5] = (byte) offerts; m[6] = (byte) sec; m[7] = (byte) n.length;
		System.arraycopy(n, 0, m, 8, n.length);
		return m;
	}
	private static byte[] vraieFete(int rang, boolean jouer, int boosts, int reste) { return new byte[] { 2, 1, (byte) rang, (byte) (jouer ? 1 : 0), (byte) boosts, (byte) (reste >> 8), (byte) reste }; }

	/** Les vrais votes et les vraies fêtes, envoyés par le serveur : les bons chiffres, les bons boosts, et rien qui se lance tout seul. */
	private static void essaiVrais(ClientGameTestContext ctx) {
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			String avant = ctx.computeOnClient(mc -> mc.options.languageCode);
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); Votes.arreter(); });
			ecran(ctx, 1920, 1080, 4);
			java.util.function.Consumer<byte[]> dire = x -> { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Fete(x)))); ctx.waitTicks(5); };
			java.util.function.Supplier<String> etat = () -> ctx.computeOnClient(mc -> Votes.vraiEtat());
			// il arrive au milieu d'une série : 3e vote, un vote pour le dragon en plus
			dire.accept(vraiVote(23, 173, 3, 1, 80, "Lunaria"));
			vrai(etat.get().startsWith("23/3/3/"), "le vote du serveur : " + etat.get());
			ctx.waitTicks(100);
			ctx.takeScreenshot("votes-vrais-serie3");
			// hors bornes ou abîmé : rien ne bouge
			for (byte[] m : new byte[][] { { 2 }, { 2, 0, 1 }, { 2, 9, 1, 1, 1, 1, 1 }, vraiVote(60, 10, 1, 0, 10, "Kael"), vraiVote(10, 10, 11, 0, 10, "Kael"), vraiVote(10, 10, 1, 0, 10, "<b>x"), vraieFete(6, true, 1, 900), vraieFete(1, true, 1, 9000), new byte[39] }) dire.accept(m);
			vrai(etat.get().startsWith("23/3/3/"), "un message abîmé change la jauge : " + etat.get());
			// le 50e vote : la jauge est pleine et attend ; rien ne se lance sans le serveur
			dire.accept(vraiVote(50, 200, 4, 0, 80, "Kael"));
			ctx.waitTicks(160);
			vrai(etat.get().startsWith("50/3/4/") && ctx.computeOnClient(mc -> fr.elyndra.client.Cinematique.temps() < 0), "la fête part toute seule : " + etat.get());
			// la fête arrive, avec le boost des poissons ; un vote pendant la scène
			dire.accept(vraieFete(4, true, 16, 1795));
			ctx.waitTicks(20);
			vrai(ctx.computeOnClient(mc -> Votes.temps() >= 0), "la fête du serveur ne se joue pas");
			dire.accept(vraiVote(1, 201, 5, 0, 85, "Mira"));
			for (int i = 0; i < 900 && !etat.get().endsWith("[4]"); i++) ctx.waitTick();
			vrai(etat.get().startsWith("1/4/") && etat.get().endsWith("[4]"), "après la fête : " + etat.get());
			ctx.waitTicks(40);
			ctx.takeScreenshot("votes-vrais-boost");
			// il passe la cinématique : le dragon arrive tout de suite et attend, la nuit reste, le compte à rebours ne saute pas
			for (int rang : new int[] { 3, 5 }) {
				ctx.runOnClient(mc -> Votes.arreter());
				ctx.waitTicks(80);
				dire.accept(vraieFete(rang, true, rang == 5 ? 7 : 1, 1795));
				for (int i = 0; i < 200 && ctx.computeOnClient(mc -> Votes.temps()) < 3.4; i++) ctx.waitTick();
				String cam = ctx.computeOnClient(mc -> fr.elyndra.client.Cinematique.etat());
				double avantReste = ctx.computeOnClient(mc -> Votes.compteReste());
				ctx.getInput().holdKeyFor(org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT, 4);
				ctx.waitTicks(3);
				vrai(ctx.computeOnClient(mc -> Votes.temps()) >= 10 && ctx.computeOnClient(mc -> Votes.temps()) < 11.5, "passer ne mène pas au dragon : " + ctx.computeOnClient(mc -> Votes.temps()) + ", avant : " + cam);
				double apresReste = ctx.computeOnClient(mc -> Votes.compteReste());
				vrai(avantReste - apresReste >= 0 && avantReste - apresReste < 1.2, "passer fait sauter le compte à rebours : " + avantReste + " puis " + apresReste);
				for (int i = 0; i < 80 && ctx.computeOnClient(mc -> Votes.temps()) < 12.4; i++) ctx.waitTick();
				for (int i = 0; i < 3; i++) { ctx.waitTicks(rang == 5 ? 28 : 16); ctx.takeScreenshot("votes-vrais-passe-" + rang + "-attend-" + i); }
				for (int i = 0; i < 400 && ctx.computeOnClient(mc -> Votes.temps()) < 13.6; i++) ctx.waitTick();
				double juste = ctx.computeOnClient(mc -> Votes.compteReste() - (16 - Votes.temps()));
				vrai(Math.abs(juste) < .25, "la fusée ne part pas à zéro : " + juste);
				ctx.takeScreenshot("votes-vrais-passe-" + rang + "-compte");
				for (int i = 0; i < 200 && ctx.computeOnClient(mc -> Votes.temps()) < 17.8; i++) ctx.waitTick();
				ctx.takeScreenshot("votes-vrais-passe-" + rang + "-feux");
				ElyndraClient.LOG.info("[Essai passer] avant : {} ; pendant les feux : {}", cam, ctx.computeOnClient(mc -> fr.elyndra.client.Cinematique.etat()));
			}
			// il se reconnecte pendant une Grande Fête : ses trois boosts, sans la scène
			ctx.runOnClient(mc -> Votes.arreter());
			dire.accept(vraieFete(5, false, 0b01011, 2400));
			ctx.waitTicks(50);
			vrai(etat.get().endsWith("[0, 1, 3]") && ctx.computeOnClient(mc -> Votes.temps() < 0), "boosts en cours : " + etat.get());
			ctx.takeScreenshot("votes-vrais-trois");
			ctx.waitTicks(60);
			ctx.takeScreenshot("votes-vrais-aide");
			// Alt tenu, la souris sur un bonus : sa bulle ; relâché : elle part
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(3);
			vrai(ctx.computeOnClient(mc -> SourisLibre.active()), "Alt ne libère pas la souris pour les bonus");
			for (int n = 0; n < 3; n++) {
				int q = n;
				double[] ou = ctx.computeOnClient(mc -> { double[] b = Votes.essaiBonus(); double e = mc.getWindow().getGuiScale(); return new double[] { b[0] * e, b[1] * e, b[4 + q] * e }; });
				ctx.getInput().setCursorPos(ou[2] + ou[0], ou[1]);
				ctx.waitTicks(12);
				vrai(ctx.computeOnClient(mc -> Votes.essaiBonus()[2] >= 1 && (int) Votes.essaiBonus()[3] == q), "pas de bulle sur le bonus " + n);
				ctx.takeScreenshot("votes-vrais-bulle-" + n);
			}
			// les bonus rangés en bas à droite : la bulle s'ouvre au-dessus et reste dans l'écran
			ctx.runOnClient(mc -> Interface.bouger("bonus", mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight(), 100));
			ctx.waitTicks(3);
			double[] coin = ctx.computeOnClient(mc -> { double[] b = Votes.essaiBonus(); double e = mc.getWindow().getGuiScale(); double[] q = Interface.surEcran("bonus", b[6] + b[0], b[1]); return new double[] { q[0] * e, q[1] * e }; });
			ctx.getInput().setCursorPos(coin[0], coin[1]);
			ctx.waitTicks(12);
			vrai(ctx.computeOnClient(mc -> Votes.essaiBonus()[2] >= 1 && (int) Votes.essaiBonus()[3] == 2), "pas de bulle quand les bonus sont en bas à droite");
			ctx.takeScreenshot("votes-vrais-bulle-coin");
			ctx.runOnClient(mc -> Interface.bouger("bonus", 0, 0, 100));
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(12);
			vrai(ctx.computeOnClient(mc -> Votes.essaiBonus()[2] == 0 && !SourisLibre.active()), "la bulle reste après Alt");
			// en donjon : une ligne, avec le vrai boost ; puis la fête s'arrête
			ctx.runOnClient(mc -> { Votes.arreter(); Votes.occuperEssai(true); });
			dire.accept(vraieFete(2, true, 4, 1800));
			ctx.waitTicks(25);
			vrai(ctx.computeOnClient(mc -> Votes.ligne()), "pas de ligne en donjon");
			ctx.takeScreenshot("votes-vrais-donjon");
			dire.accept(vraieFete(2, false, 0, 0));
			vrai(etat.get().endsWith("[]"), "la fête finie laisse ses boosts : " + etat.get());
			ctx.runOnClient(mc -> { Votes.occuperEssai(false); Votes.arreter(); mc.options.languageCode = avant; mc.getLanguageManager().setSelected(avant); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		}
	}

	/** Une note sort pendant qu'il joue : rien tant qu'il y a un monstre, puis elle s'ouvre toute seule, une seule fois. */
	private static void essaiNoteDirect(ClientGameTestContext ctx) {
		var id = new java.util.concurrent.atomic.AtomicInteger(900001);
		HttpServer web = null;
		try {
			web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
			web.createContext("/", x -> {
				String n = "" + id.get(), r = String.valueOf(x.getRequestURI().getQuery()).equals("quoi=note") ? "{\"ok\":true,\"id\":" + n + "}" : "{\"ok\":true,\"notes\":[{\"id\":" + n + ",\"version\":\"1.9\",\"titre\":\"Essai " + n + "\",\"intro\":\"\",\"date\":\"\",\"ts\":1,\"blocs\":[]}]}";
				byte[] b = r.getBytes(StandardCharsets.UTF_8);
				x.sendResponseHeaders(200, b.length);
				try (OutputStream o = x.getResponseBody()) { o.write(b); }
			});
			web.start();
			String url = "http://127.0.0.1:" + web.getAddress().getPort();
			try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
				monde.getConnection().waitForChunksRender();
				ctx.runOnClient(mc -> { Patchnotes.marquerVu(900001); Patchnotes.essaiSite(url); });
				ctx.waitFor(mc -> Patchnotes.notes() != null, 200);
				ctx.runOnClient(mc -> ElyndraClient.essaiNote());
				ctx.waitTicks(80);
				vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "une note déjà lue s'ouvre toute seule");
				monde.getServer().runCommand("gamemode survival @a");
				monde.getServer().runCommand("execute at @p run summon minecraft:zombie ~6 ~ ~ {NoAI:1b,PersistenceRequired:1b,equipment:{head:{id:\"minecraft:stone_button\"}}}");
				ctx.waitTicks(20);
				id.set(900002);
				ctx.runOnClient(mc -> ElyndraClient.essaiNote());
				ctx.waitTicks(120);
				vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null && Patchnotes.notes().get(0).id() == 900002), "la note s'ouvre à côté d'un monstre, ou n'est pas arrivée");
				monde.getServer().runCommand("kill @e[type=minecraft:zombie]");
				ctx.waitFor(mc -> mc.gui.screen() instanceof PatchnoteScreen, 260);
				ctx.setScreen(() -> null);
				ctx.runOnClient(mc -> ElyndraClient.essaiNote());
				ctx.waitTicks(100);
				vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "la note s'ouvre deux fois");
			}
		} catch (IOException e) { throw new RuntimeException(e); }
		finally { ctx.runOnClient(mc -> ElyndraClient.finEssaiNote()); if (web != null) web.stop(0); }
	}

	/** « Mon interface » : rien ne bouge sans réglage ; glisser, tailler, cacher, annuler, enregistrer, relire, fichier abîmé, et des clics qui suivent un module déplacé. */
	private static void essaiInterface(ClientGameTestContext ctx) {
		java.nio.file.Path f = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("elyndra-disposition.json");
		String[] tous = { "groupe", "bas", "boss", "bonus", "effets", "radar", "carte", "quetes", "votes", "notifs", "tchat" };
		ctx.runOnClient(mc -> Interface.remettre());
		try (TestSingleplayerContext monde = ctx.worldBuilder().create()) {
			monde.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
			ecran(ctx, 1920, 1080, 4);
			var s = monde.getServer();
			s.runCommand("gamemode survival @a");
			s.runCommand("item replace entity @a armor.head with minecraft:iron_helmet[damage=140]");
			s.runCommand("item replace entity @a armor.chest with minecraft:diamond_chestplate");
			s.runCommand("give @a minecraft:diamond_sword"); s.runCommand("give @a minecraft:bread 12");
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> mc.gui.toastManager().clear());
			ctx.waitTicks(4);
			for (String c : tous) vrai(java.util.Arrays.equals(place(ctx, c, true), place(ctx, c, false)), "sans réglage, un module a bougé : " + c);
			ctx.takeScreenshot("interface-00-jeu");
			// le menu Échap
			ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("interface-01-echap");
			int[] b = ctx.computeOnClient(mc -> EcranInterface.boutonMenu());
			ctx.getInput().setCursorPos(b[0] * 4, b[1] * 4);
			ctx.waitTicks(2);
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(6);
			vrai(!editeur(ctx).equals("fermé"), "le bouton du menu n'ouvre rien");
			ctx.getInput().setCursorPos(1900, 700);
			ctx.waitTicks(10);
			ctx.takeScreenshot("interface-02-vide");
			// avec de vraies données : carte, quêtes
			ctx.runOnClient(mc -> CarteDonnees.arriver(true));
			dire(ctx, s, LIEUX, "{\"e\":[\"elyndra\",\"Velika\",1,0]}");
			s.runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Allies(groupe("Kael 2 26 1 44 51 0", "Brume 1 31 0 27 57 62", "Selma 3 28 2 0 46 0")))));
			s.runOnServer(x -> x.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Quetes(suivi(0, new String[0][], new Q(1, 0, 1, "Les béliers de Clodomir", "La laine du moulin", "", new String[] { "Tondre les béliers|4|8" }, 1, 0, -190), new Q(2, 1, 0, "Avant le commencement", "Celui qui écrit l'Histoire", "", new String[] { "Parler à Archibald|0|0" }, 1, 60, 60))))));
			ctx.waitTicks(12);
			for (String c : tous) vrai(java.util.Arrays.equals(place(ctx, c, true), place(ctx, c, false)), "sans réglage, un module a bougé en ouvrant l'éditeur : " + c);
			ctx.takeScreenshot("interface-03-edition");
			// glisser les quêtes à gauche
			double[] q = place(ctx, "quetes", true);
			double gx = (q[0] + q[2] / 2) * 4, gy = (q[1] + q[3] / 2) * 4;
			glisser(ctx, gx, gy, gx - 1300, gy + 40);
			ctx.takeScreenshot("interface-04-glisse");
			ctx.getInput().releaseMouse(0);
			ctx.waitTicks(4);
			double[] r = place(ctx, "quetes", true);
			vrai(Math.abs(r[0] - (q[0] - 325)) < 4 && Math.abs(r[1] - (q[1] + 10)) < 4, "les quêtes ne suivent pas la souris : " + java.util.Arrays.toString(r));
			for (String c : tous) if (!c.equals("quetes") && !c.equals("carte")) vrai(java.util.Arrays.equals(place(ctx, c, true), place(ctx, c, false)), "déplacer les quêtes a bougé : " + c);
			vrai(editeur(ctx).endsWith("|1|"), "la disposition se dit encore enregistrée : " + editeur(ctx));
			// la molette : deux crans, un seul pas pour annuler
			ctx.getInput().setCursorPos((r[0] + r[2] / 2) * 4, (r[1] + r[3] / 2) * 4);
			ctx.waitTicks(2);
			ctx.getInput().scroll(1); ctx.waitTicks(1); ctx.getInput().scroll(1); ctx.waitTicks(3);
			vrai(reglage(ctx, "quetes").startsWith("110|100|false|true"), "la molette : " + reglage(ctx, "quetes"));
			cliquerEditeur(ctx, "annuler");
			vrai(reglage(ctx, "quetes").startsWith("100|"), "annuler ne rend pas la taille : " + reglage(ctx, "quetes"));
			// l'aimant : le radar vers le milieu
			double[] ra = place(ctx, "radar", true);
			double ax = (ra[0] + 10) * 4, ay = (ra[1] + ra[3] / 2) * 4, bx = (240 - ra[2] / 2 + 10) * 4 + 6;
			glisser(ctx, ax, ay, bx, ay + 420);
			ctx.takeScreenshot("interface-05-aimant");
			ctx.getInput().releaseMouse(0);
			ctx.waitTicks(3);
			ra = place(ctx, "radar", true);
			pres(ra[0] + ra[2] / 2, 240, "l'aimant ne colle pas au milieu");
			cliquerEditeur(ctx, "annuler");
			// l'œil
			cliquerEditeur(ctx, "oeil.votes");
			vrai(reglage(ctx, "votes").equals("100|100|true|false|[]"), "l'œil ne cache pas : " + reglage(ctx, "votes"));
			cliquerEditeur(ctx, "oeil.bas");
			ctx.getInput().setCursorPos(1900, 700);
			ctx.waitTicks(6);
			ctx.takeScreenshot("interface-06-fantome");
			cliquerEditeur(ctx, "oeil.bas");
			// la liste
			cliquerEditeur(ctx, "tous");
			ctx.waitTicks(4);
			derouler(ctx, "module.quetes");
			cliquerEditeur(ctx, "module.quetes");
			cliquerEditeur(ctx, "option.0");
			vrai(reglage(ctx, "quetes").endsWith("[false, true]"), "l'option ne change pas : " + reglage(ctx, "quetes"));
			double[] z = zoneEditeur(ctx, "visible");
			glisser(ctx, z[0], z[1], z[0] - 40, z[1]);
			ctx.getInput().releaseMouse(0);
			ctx.waitTicks(3);
			String v = reglage(ctx, "quetes");
			int part = Integer.parseInt(v.split("\\|")[1]);
			vrai(part >= 45 && part <= 65, "la visibilité ne se règle pas : " + v);
			ctx.takeScreenshot("interface-07-liste");
			double[] dans = zoneEditeur(ctx, "module.quetes");
			ctx.getInput().setCursorPos(dans[0], dans[1]);
			ctx.getInput().scroll(-20);
			ctx.waitTicks(4);
			for (String c : new String[] { "fps", "lieu", "heure", "armure" }) cliquerEditeur(ctx, "oeil." + c);
			ctx.takeScreenshot("interface-08-liste-bas");
			cliquerEditeur(ctx, "fermer");
			ctx.waitTicks(4);
			ctx.takeScreenshot("interface-09-extras");
			// le groupe : sa fiche et ses options
			cliquerEditeur(ctx, "tous");
			ctx.waitTicks(3);
			derouler(ctx, "module.groupe");
			cliquerEditeur(ctx, "module.groupe");
			cliquerEditeur(ctx, "option.0"); cliquerEditeur(ctx, "option.1"); cliquerEditeur(ctx, "option.2");
			ctx.waitTicks(4);
			ctx.takeScreenshot("interface-09b-groupe");
			vrai(reglage(ctx, "groupe").endsWith("[false, false, false]"), "les options du groupe : " + reglage(ctx, "groupe"));
			for (int i = 0; i < 3; i++) cliquerEditeur(ctx, "option." + i);
			cliquerEditeur(ctx, "fermer");
			ctx.waitTicks(3);
			// une disposition à moi
			cliquerEditeur(ctx, "dispos");
			ctx.getInput().typeChars("*Donjon §4");
			ctx.waitTicks(3);
			cliquerEditeur(ctx, "enregistrer");
			vrai(editeur(ctx).endsWith("|Donjon 4"), "le nom : " + editeur(ctx));
			ctx.waitTicks(3);
			ctx.takeScreenshot("interface-10-dispos");
			String mien = reglage(ctx, "quetes");
			cliquerEditeur(ctx, "dispo.1");
			vrai(reglage(ctx, "votes").contains("|true|") && editeur(ctx).endsWith("|*discrete"), "« Discrète » : " + editeur(ctx));
			ctx.getInput().setCursorPos(1900, 700);
			ctx.waitTicks(6);
			ctx.takeScreenshot("interface-11-discrete-edition");
			cliquerEditeur(ctx, "dispo.0");
			vrai(reglage(ctx, "quetes").equals("100|100|false|false|[true, true]"), "« Elyndra » : " + reglage(ctx, "quetes"));
			cliquerEditeur(ctx, "dispo.2");
			vrai(reglage(ctx, "quetes").equals(mien), "ma disposition n'est pas revenue : " + reglage(ctx, "quetes"));
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
			ctx.waitTicks(2);
			vrai(editeur(ctx).startsWith("|"), "Échap ferme tout d'un coup");
			cliquerEditeur(ctx, "terminer");
			vrai(editeur(ctx).equals("fermé"), "« Terminer » ne ferme pas");
			ctx.waitTicks(8);
			ctx.takeScreenshot("interface-12-en-jeu");
			// gardé d'une fois sur l'autre
			ctx.runOnClient(mc -> Interface.relire());
			vrai(reglage(ctx, "quetes").equals(mien) && ctx.computeOnClient(mc -> Interface.estVisible("fps")), "la disposition n'est pas gardée");
			// les clics suivent : le bouton du radar déplacé et rapetissé, la deuxième quête
			ctx.runOnClient(mc -> { Interface.remettre(); Interface.bouger("radar", 60, 90, 75); Interface.bouger("quetes", 200, 60, 80); });
			ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(4);
			double[] pl = ctx.computeOnClient(mc -> { double[] w = Minicarte.zone("plier"); return Interface.surEcran("radar", w[0], w[1]); });
			ctx.getInput().setCursorPos(pl[0] * 4, pl[1] * 4);
			ctx.waitTicks(3);
			ctx.takeScreenshot("interface-13-clics");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(3);
			vrai(ctx.computeOnClient(mc -> !Minicarte.radarOuvert()), "le clic ne suit pas le radar déplacé");
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> Interface.cacher("radar"));
			boolean avant = ctx.computeOnClient(mc -> Minicarte.radarOuvert());
			ctx.getInput().pressMouse(0);
			ctx.waitTicks(3);
			vrai(avant == ctx.computeOnClient(mc -> Minicarte.radarOuvert()), "un module caché se clique encore");
			int[] cl = ctx.computeOnClient(mc -> Notifs.milieuCloche());
			double[] cloche = ctx.computeOnClient(mc -> Interface.surEcran("quetes", cl[0], cl[1]));
			ctx.getInput().setCursorPos(cloche[0] * 4, cloche[1] * 4);
			ctx.waitTicks(2);
			ctx.getInput().pressMouse(0);
			ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
			ctx.waitTicks(5);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() != null), "la cloche déplacée ne s'ouvre pas");
			ctx.takeScreenshot("interface-14-cloche");
			ctx.setScreen(() -> null);
			// fichiers abîmés : l'interface d'Elyndra, jamais de plantage
			for (String x : new String[] { "", "{", "[]", "{\"modules\":3}", "{\"modules\":{\"quetes\":{\"dx\":\"loin\",\"dy\":1}}}", "{\"miennes\":{}}", "{\"miennes\":[{\"nom\":\"a\"},3]}" }) {
				try { Files.writeString(f, x); } catch (IOException e) { throw new RuntimeException(e); }
				ctx.runOnClient(mc -> Interface.relire());
				vrai(reglage(ctx, "quetes").equals("100|100|false|false|[true, true]"), "fichier abîmé : " + x + " donne " + reglage(ctx, "quetes"));
			}
			// des nombres absurdes sont ramenés dans l'écran
			try { Files.writeString(f, "{\"modules\":{\"quetes\":{\"ax\":9,\"ay\":-3,\"dx\":1e300,\"dy\":-1e300,\"taille\":100000,\"visible\":-4}}}"); } catch (IOException e) { throw new RuntimeException(e); }
			ctx.runOnClient(mc -> Interface.relire());
			ctx.waitTicks(3);
			double[] w = place(ctx, "quetes", true);
			vrai(w[0] >= -.3 && w[1] >= -.3 && w[0] + w[2] < 481 && reglage(ctx, "quetes").startsWith("160|30|"), "un nombre absurde sort de l'écran : " + java.util.Arrays.toString(w) + reglage(ctx, "quetes"));
			// les autres tailles
			ctx.runOnClient(mc -> Interface.remettre());
			for (int[] t : new int[][] { { 1920, 1080, 3 }, { 1920, 1080, 2 }, { 1280, 720, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 4 } }) {
				ecran(ctx, t[0], t[1], t[2]);
				ctx.setScreen(EcranInterface::new);
				ctx.getInput().setCursorPos(2, 2);
				ctx.waitTicks(8);
				ctx.takeScreenshot("interface-20-" + t[0] + "x" + t[1] + "-" + t[2]);
				if (t[1] != 1080) { cliquerEditeur(ctx, "tous"); ctx.waitTicks(4); ctx.takeScreenshot("interface-21-" + t[0] + "x" + t[1] + "-" + t[2] + "-liste"); }
				ctx.setScreen(() -> null);
			}
			// une place gardée par rapport au bord tient quand la fenêtre change
			ecran(ctx, 1920, 1080, 4);
			ctx.runOnClient(mc -> Interface.bouger("notifs", 340, 200, 100));
			double[] t1 = place(ctx, "notifs", true);
			ecran(ctx, 1280, 720, 2);
			double[] t2 = place(ctx, "notifs", true);
			pres(640 - t2[0] - t2[2], 480 - t1[0] - t1[2], "l'écart au bord droit");
			ctx.runOnClient(mc -> { Interface.remettre(); });
			ecran(ctx, 1920, 1080, 3);
		}
	}

	static void ecran(ClientGameTestContext ctx, int l, int h, int echelle) {
		ctx.getInput().resizeWindow(l, h + 1);
		ctx.waitTicks(2);
		taille(ctx, l, h, echelle);
		vrai(ctx.computeOnClient(mc -> (int) mc.getWindow().getGuiScale()) == echelle, "échelle " + echelle + " refusée");
	}

	private static void essaiCarte(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		monde.getConnection().waitForChunksRender();
		var s = monde.getServer();
		ecran(ctx, 1920, 1080, 4);
		s.runCommand("gamemode creative @a");
		s.runCommand("time set 6000");
		s.runCommand("tp @a 869.5 140 -223.5 0 8");
		ctx.waitTicks(40);
		s.runCommand("fill 859 138 -234 879 138 -214 stone");
		s.runCommand("tp @a 869.5 139 -223.5 180 8");
		ctx.waitTicks(60);
		// un serveur qui ne parle pas de carte, ou qui n'est pas Elyndra : rien
		dire(ctx, s, "{\"e\":[\"elyndra\",\"Velika\",1,0]}");
		vrai(ctx.computeOnClient(mc -> !Minicarte.presente()), "la minicarte s'affiche hors d'Elyndra");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
		ctx.waitTicks(4);
		vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "M ouvre une carte hors d'Elyndra");
		ctx.runOnClient(mc -> CarteDonnees.arriver(true));
		vrai(ctx.computeOnClient(mc -> !Minicarte.presente()), "la minicarte s'affiche sans nouvelle du serveur");
		ctx.takeScreenshot("carte-00-rien");

		String quetes = "{\"q\":[[\"beliers\",\"Les béliers de Clodomir\",\"Tondre les béliers (4/8)\",1,0,676,-214],[\"secret\",\"La liste de Tancrède\",\"Parler à Honoré (2/5)\",0,0]]}";
		dire(ctx, s, LIEUX, "{\"e\":[\"elyndra\",\"Velika\",1,0]}", "{\"g\":[[\"Kael\",793,-248],[\"Mirabelle\",1228,-180],[\"Loin\"]]}", quetes);
		vrai(ctx.computeOnClient(mc -> Minicarte.presente() && Minicarte.radarOuvert() && !Minicarte.verrePose()), "la minicarte n'est pas là, ou la carte transparente n'est pas cachée au départ");
		String nom = "elyndra_suivi";
		s.runCommand("scoreboard objectives add " + nom + " dummy {text:\"! Les béliers de Clodomir\",color:\"#F7C64A\"}");
		s.runCommand("scoreboard objectives modify " + nom + " numberformat blank");
		String[][] l = { { "a", "Tondre les béliers <4/8>", "#A5E08E" }, { "b", "dans le pré, à l'ouest", "#F1EBA2" }, { "c", " ", "#FFFFFF" }, { "d", "! La liste de Tancrède", "#8FE6B0" }, { "e", "Parler à Honoré <2/5>", "#DEDEDE" }, { "f", "Rapporte les sangles", "#F1EBA2" }, { "h", "au banquier", "#F1EBA2" } };
		for (int i = 0; i < l.length; i++) ligne(s, nom, l[i][0], 50 - i, l[i][1], l[i][2]);
		s.runCommand("scoreboard objectives setdisplay sidebar " + nom);
		ctx.waitTicks(20);
		ctx.takeScreenshot("carte-01-radar");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_V);
		for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> CarteEssai.verrePret()); i++) ctx.waitTicks(10);
		ctx.waitTicks(80);
		vrai(ctx.computeOnClient(mc -> Minicarte.verrePose() && CarteEssai.verrePret()), "V ne montre pas la carte transparente");
		ctx.takeScreenshot("carte-02-verre");
		// rangée par le joueur : plus petite, en bas à gauche ; cachée, V la remontre
		double[] zv = ctx.computeOnClient(mc -> Interface.zone("carte", true));
		vrai(java.util.Arrays.equals(zv, ctx.computeOnClient(mc -> Interface.zone("carte", false))), "sans réglage, la carte a bougé");
		ctx.runOnClient(mc -> Interface.bouger("carte", 0, 9999, 60));
		ctx.waitTicks(5);
		double[] zp = ctx.computeOnClient(mc -> Interface.zone("carte", true));
		vrai(Math.abs(zp[2] - zv[2] * .6) < 1 && zp[0] < 1, "la carte ne rapetisse pas ou ne va pas à gauche : " + java.util.Arrays.toString(zp));
		ctx.takeScreenshot("carte-02b-rangee");
		ctx.runOnClient(mc -> Interface.bouger("carte", 9999, 0, 70));
		ctx.waitTicks(5);
		ctx.takeScreenshot("carte-02c-rangee-droite");
		ctx.runOnClient(mc -> Interface.cacher("carte"));
		ctx.waitTicks(3);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_V);
		ctx.waitTicks(3);
		vrai(ctx.computeOnClient(mc -> Interface.estVisible("carte") && Minicarte.verrePose()), "V ne remontre pas la carte cachée");
		ctx.runOnClient(mc -> Interface.remettre());
		int[][] tailles = { { 1920, 1080, 3 }, { 1920, 1080, 2 }, { 2560, 1600, 5 }, { 1280, 720, 3 }, { 1280, 720, 2 }, { 854, 480, 2 } };
		for (int[] t : tailles) { ecran(ctx, t[0], t[1], t[2]); ctx.waitTicks(25); ctx.takeScreenshot("carte-03-verre-" + t[0] + "x" + t[1] + "-" + t[2]); }
		ecran(ctx, 1920, 1080, 4);
		s.runCommand("effect give @a speed 600 1"); s.runCommand("effect give @a night_vision 600");
		s.runCommand("tp @a 872 139 -218 70 8");
		dire(ctx, s, "{\"g\":[[\"Kael\",820,-200]]}", "{\"s\":[\"Kael\",905,-290]}", "{\"s\":[\"Inconnu\",869,-224]}");
		ctx.waitTicks(25);
		ctx.takeScreenshot("carte-04-tourne-signal-effets");
		s.runCommand("effect clear @a");

		// Alt tenu : les boutons se cliquent
		ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_ALT);
		ctx.waitTicks(4);
		int z0 = ctx.computeOnClient(mc -> Minicarte.zoom());
		cliquerMini(ctx, "plus");
		cliquerMini(ctx, "plus");
		vrai(ctx.computeOnClient(mc -> Minicarte.zoom()) == z0 - 2, "+ n'agrandit pas");
		ctx.waitTicks(30);
		ctx.takeScreenshot("carte-05-alt-agrandi");
		cliquerMini(ctx, "moins");
		cliquerMini(ctx, "verre");
		vrai(ctx.computeOnClient(mc -> !Minicarte.verrePose()), "le bouton ne cache pas la carte transparente");
		cliquerMini(ctx, "plier");
		ctx.waitTicks(10);
		vrai(ctx.computeOnClient(mc -> !Minicarte.radarOuvert()), "le radar ne se replie pas");
		ctx.takeScreenshot("carte-06-repli");
		cliquerMini(ctx, "plier");
		cliquerMini(ctx, "carte");
		ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_ALT);
		ctx.waitFor(mc -> mc.gui.screen() instanceof CarteEcran, 40);

		// la grande carte
		for (int i = 0; i < 40 && ctx.computeOnClient(mc -> CarteEssai.memoire()[1]) < 6; i++) ctx.waitTicks(10);
		ctx.waitTicks(100);
		ctx.takeScreenshot("carte-10-grande");
		cliquerCarte(ctx, "ligne:l:donjon:chateau");
		ctx.waitTicks(25);
		vrai(CarteEcran.choisi().equals("l:donjon:chateau"), "un clic dans la liste ne choisit pas");
		s.runOnServer(x -> { for (ServerPlayer p : x.getPlayerList().getPlayers()) ServerPlayNetworking.send(p, new Serveur.Niveau(24)); });
		ctx.waitTicks(4);
		cliquerCarte(ctx, "guider");
		vrai(ctx.computeOnClient(mc -> CarteEssai.guide()).equals("l:donjon:chateau"), "« Me guider » ne guide pas");
		ctx.waitTicks(10);
		ctx.takeScreenshot("carte-11-choisi-guide");
		cliquerCarte(ctx, "montrer");
		ctx.waitTicks(5);
		vrai(montre != null && montre.length == 8 && java.nio.ByteBuffer.wrap(montre).getInt() == 1109, "« Montrer à mon groupe » n'envoie pas l'endroit");
		cliquerCarte(ctx, "parchemin");
		ctx.getInput().setCursorPos(960, 1060);
		ctx.waitTicks(60);
		vrai(!CarteEcran.parchemin(), "le parchemin ne se retire pas");
		ctx.takeScreenshot("carte-12-couleurs");
		cliquerCarte(ctx, "parchemin");
		// molette et déplacement
		int[] c = ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).vue());
		ctx.getInput().setCursorPos(c[0] * 4, c[1] * 4);
		double e0 = ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).echelle());
		ctx.getInput().scroll(4);
		ctx.waitTicks(40);
		vrai(ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).echelle()) > e0 * 1.8, "la molette ne zoome pas");
		cliquerCarte(ctx, "ligne:l:velika");
		ctx.waitTicks(60);
		ctx.takeScreenshot("carte-13-zoom-velika");
		double[] m0 = ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).centre());
		ctx.getInput().setCursorPos(c[0] * 4 + 150, c[1] * 4 + 130);
		ctx.getInput().holdMouse(0);
		ctx.waitTicks(2);
		ctx.getInput().setCursorPos(c[0] * 4 - 100, c[1] * 4 + 30);
		ctx.waitTicks(2);
		ctx.getInput().releaseMouse(0);
		double[] m1 = ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).centre());
		vrai(m1[0] > m0[0] + 40 && m1[1] > m0[1] + 10, "la carte ne se tire pas : " + java.util.Arrays.toString(m0) + " " + java.util.Arrays.toString(m1));
		ctx.getInput().scroll(-14);
		ctx.waitTicks(120);
		ctx.takeScreenshot("carte-14-loin");
		int[] mem = ctx.computeOnClient(mc -> CarteEssai.memoire());
		ElyndraClient.LOG.info("[Essai carte] {} morceaux, {} textures", mem[0], mem[1]);
		vrai(mem[0] <= 130 && mem[1] <= 180, "trop de morceaux ou de textures gardés");
		cliquerCarte(ctx, "moi");
		ctx.getInput().scroll(5);
		ctx.waitTicks(40);
		// un repère au clic droit, son nom, puis on le retire
		ctx.getInput().setCursorPos(c[0] * 4 + 40, c[1] * 4 - 200);
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(1);
		ctx.waitTicks(3);
		ctx.getInput().typeChars("Ma maison");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(20);
		ctx.takeScreenshot("carte-15-repere");
		vrai(CarteEcran.choisi().startsWith("r:") && ctx.computeOnClient(mc -> CarteEssai.nom(CarteEcran.choisi())).equals("Ma maison"), "le repère n'est pas posé ou pas nommé");
		cliquerCarte(ctx, "retirer");
		cliquerCarte(ctx, "chercher");
		ctx.getInput().typeChars("tour");
		ctx.waitTicks(5);
		vrai(ctx.computeOnClient(mc -> mc.gui.screen() instanceof CarteEcran e && e.zone("ligne:l:donjon:tour") != null && e.zone("ligne:l:velika") == null), "la recherche ne trie pas, ou « m » ferme la carte pendant qu'on écrit");
		ctx.takeScreenshot("carte-16-recherche");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		cliquerCarte(ctx, "chercher");
		for (int i = 0; i < 4; i++) ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(3);
		cliquerCarte(ctx, "ligne:q:secret");
		ctx.waitTicks(10);
		ctx.takeScreenshot("carte-16b-quete-sans-lieu");
		vrai(ctx.computeOnClient(mc -> ((CarteEcran) mc.gui.screen()).zone("guider")) == null, "on peut être guidé vers une quête sans endroit");
		cliquerCarte(ctx, "monde:elyndra_nether");
		ctx.waitTicks(30);
		ctx.takeScreenshot("carte-17-nether-vierge");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(4);
		vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "Échap ne ferme pas la carte");
		for (int[] t : tailles) {
			ecran(ctx, t[0], t[1], t[2]);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
			ctx.waitTicks(40);
			ctx.takeScreenshot("carte-18-grande-" + t[0] + "x" + t[1] + "-" + t[2]);
			ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
			ctx.waitTicks(4);
			vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "M ne referme pas la carte");
		}
		ecran(ctx, 1920, 1080, 4);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_V);
		ctx.waitTicks(30);
		ctx.takeScreenshot("carte-20-guide-sur-la-minicarte");
		// le nouveau suivi des quêtes sous la minicarte : jamais l'un sur l'autre, jamais hors de l'écran
		envoyer(ctx, monde.getServer(), suivi(0, new String[0][], new Q(1, 0, 1, "La liste de Tancrède", "Le rendez-vous", "", new String[] { "Retrouver Tancrède Brisefer à Velika|0|1" }, 1, 1051, -212),
			new Q(2, 1, 0, "Avant le commencement", "Celui qui écrit l'Histoire", "", new String[] { "Parler des Registres à Archibald, l'historien|0|1" }, 1, 869, -434),
			new Q(3, 2, 0, "Le creuset a faim", "Creuser pour le creuset", "", new String[] { "Extraire du minerai de charbon|31|48" })));
		for (int[] t : new int[][] { { 1920, 1080, 4 }, { 1920, 1080, 3 }, { 1920, 1080, 2 }, { 2560, 1600, 5 }, { 1280, 720, 3 }, { 1280, 720, 2 }, { 854, 480, 2 } }) {
			ecran(ctx, t[0], t[1], t[2]);
			ctx.waitTicks(25);
			ctx.takeScreenshot("ensemble-" + t[0] + "x" + t[1] + "-" + t[2]);
			vrai(ctx.computeOnClient(mc -> { int[] z = Suivi.zone(-1); return z != null && z[1] >= Minicarte.bas() * t[2] && z[1] + z[3] <= t[1]; }), "le suivi touche la minicarte ou sort de l'écran en " + t[0] + "x" + t[1] + " échelle " + t[2]);
		}
		ecran(ctx, 1920, 1080, 4);
		envoyer(ctx, monde.getServer(), suivi(0, new String[0][]));
		ctx.waitTicks(5);

		// une autre touche : son nom change sous le radar ; tchat ouvert : les boutons se cliquent
		ctx.runOnClient(mc -> { for (var k : mc.options.keyMappings) if (k.getName().equals("key.elyndra.carte_transparente")) k.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F7)); net.minecraft.client.KeyMapping.resetMapping(); });
		ctx.getInput().pressKey(GLFW.GLFW_KEY_T);
		ctx.waitTicks(5);
		cliquerMini(ctx, "verre");
		ctx.waitTicks(10);
		vrai(ctx.computeOnClient(mc -> !Minicarte.verrePose() && mc.gui.screen() instanceof ChatScreen), "tchat ouvert, le bouton ne se clique pas");
		ctx.takeScreenshot("carte-21-tchat-autre-touche");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(4);

		// données abîmées ou démesurées : rien ne casse, ce qu'on savait reste
		for (String x : new String[] { "", "{", "null", "[]", "{\"e\":[]}", "{\"e\":[\"../../x\",\"\",0,0]}", "{\"e\":[1]}", "{\"q\":{}}", "{\"q\":[[1]]}", "{\"g\":[[\"Kael\",1e300,5]]}", "{\"g\":[[\"<b>\",1,5]]}", "{\"m\":[[\"a/b\",\"x\"]],\"l\":[[\"a\",9,\"x\",0,1,1,\"x\",\"\",\"\",0]]}", "[".repeat(100_000), "{\"s\":[\"Kael\"]}" }) dire(s, x.getBytes(StandardCharsets.UTF_8));
		dire(s, new byte[600 << 10]);
		ctx.waitTicks(10);
		vrai(ctx.computeOnClient(mc -> Minicarte.presente() && CarteEssai.monde().equals("elyndra")), "un message abîmé a changé la carte");
		StringBuilder gros = new StringBuilder("{\"m\":[[\"abime\",\"Abîmé\"]],\"l\":[");
		for (int i = 0; i < 3000; i++) gros.append(i > 0 ? "," : "").append("[\"l").append(i).append("\",0,\"inconnue\",0,").append(i % 60 * 20).append(",").append(i / 60 * -20).append(",\"Lieu §c").append(i).append(" avec un nom vraiment beaucoup trop long pour tenir où que ce soit sur la carte\",\"\",\"\",0]");
		dire(ctx, s, gros.append("]}").toString(), "{\"e\":[\"abime\",\"Une zone au nom bien trop long pour le bandeau\",0,0]}");
		vrai(ctx.computeOnClient(mc -> CarteEssai.lieux()) == 500, "la liste des lieux n'est pas bornée");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_F7);
		ctx.waitTicks(40);
		ctx.takeScreenshot("carte-22-abime");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
		ctx.waitTicks(40);
		ctx.takeScreenshot("carte-23-abime-grande");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
		// dans un donjon : pas de carte, mais le radar et le groupe ; puis une scène : plus rien
		dire(ctx, s, LIEUX, "{\"e\":[\"\",\"Le Château des Noces\",1,0]}", "{\"g\":[[\"Kael\",880,-240]]}", "{\"q\":[]}");
		ctx.waitTicks(20);
		ctx.takeScreenshot("carte-24-donjon");
		dire(ctx, s, "{\"e\":[\"elyndra\",\"Velika\",1,1]}");
		ctx.waitTicks(5);
		vrai(ctx.computeOnClient(mc -> !Minicarte.presente()), "la minicarte reste pendant une scène");
		String moi = ctx.computeOnClient(mc -> mc.player.getGameProfile().name());
		dire(ctx, s, "{\"e\":[\"elyndra\",\"\",0,0]}", "{\"g\":[[\"" + moi + "\",905,-190]]}");
		ctx.waitTicks(15);
		ctx.takeScreenshot("carte-25-biome");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_M);
		ctx.waitTicks(40);
		cliquerCarte(ctx, "point:g:" + moi);
		ctx.waitTicks(20);
		vrai(CarteEcran.choisi().equals("g:" + moi), "un membre du groupe ne se choisit pas sur la carte");
		ctx.takeScreenshot("carte-26-tete");
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); });
		boolean[] pret = new boolean[1];
		ctx.runOnClient(mc -> mc.reloadResourcePacks().thenRun(() -> pret[0] = true));
		ctx.waitFor(mc -> pret[0] && mc.gui.overlay() == null, 6000);
		ctx.waitTicks(30);
		ctx.takeScreenshot("carte-27-anglais");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(20);
		ctx.takeScreenshot("carte-28-anglais-minicarte");
	}

	private static void ia(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, String id, String base, int n) {
		s.runCommand("give @a " + base + "[item_model=\"elyndra:item/" + id + "\",custom_data={PublicBukkitValues:{\"itemsadder:id\":\"" + id + "\",\"itemsadder:namespace\":\"elyndra\"}}] " + n);
	}

	private static int tenu(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> mc.player.containerMenu.getCarried().getCount()); }

	private static void taille(ClientGameTestContext ctx, int l, int h, int echelle) {
		ctx.getInput().resizeWindow(l, h + 1);                                // d'abord : une taille d'interface trop grande pour la fenêtre serait refusée
		ctx.runOnClient(mc -> mc.options.guiScale().set(echelle));
		ctx.getInput().resizeWindow(l, h);
		ctx.waitTicks(3);
	}

	/** Un vrai clic sur une zone des crafts, à sa place à l'écran. */
	private static void cliquer(ClientGameTestContext ctx, String zone, int bouton) {
		int[] p = ctx.computeOnClient(mc -> { int[] z = Crafts.zone(zone); int e = (int) mc.getWindow().getGuiScale(); return z == null ? null : new int[] { z[0] * e, z[1] * e }; });
		if (p == null) throw new AssertionError("rien à cliquer : " + zone);
		ctx.getInput().setCursorPos(p[0], p[1]);
		ctx.waitTicks(1);
		ctx.getInput().pressMouse(bouton);
		ctx.waitTicks(4);
	}

	private static void ligne(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext s, String objectif, String qui, int rang, String texte, String couleur) {
		s.runCommand("scoreboard players set " + qui + " " + objectif + " " + rang);
		s.runCommand("scoreboard players display name " + qui + " " + objectif + " {text:\"" + texte + "\",color:\"" + couleur + "\"}");
	}

	private static void viser(ClientGameTestContext ctx) {
		int[] p = ctx.computeOnClient(mc -> { int[] l = Panneau.languette(); int e = (int) mc.getWindow().getGuiScale(); return new int[] { l[0] * e, l[1] * e }; });
		ctx.getInput().setCursorPos(p[0], p[1]);
	}

	static void vrai(boolean b, String souci) {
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
