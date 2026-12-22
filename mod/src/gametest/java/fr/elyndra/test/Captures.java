package fr.elyndra.test;

import fr.elyndra.client.PatchnoteScreen;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import fr.elyndra.client.Patchnotes;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Ouvre les écrans du mod dans un vrai Minecraft (sans écran, sur GitHub) et prend des captures. */
public class Captures implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext ctx) {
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
