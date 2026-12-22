package fr.elyndra.test;

import fr.elyndra.client.PatchnoteScreen;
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
		}
	}
}
