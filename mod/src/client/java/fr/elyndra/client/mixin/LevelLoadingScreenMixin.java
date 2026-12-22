package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.elyndra.client.EcranChargement;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** « Chargement du terrain » : la suite du même écran. Les portails du Nether et de l'End gardent leur propre décor. */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {
	@Shadow
	private LevelLoadTracker loadTracker;
	@Shadow
	private LevelLoadingScreen.Reason reason;

	@Unique
	private boolean elyndra$notre() {
		return this.reason != LevelLoadingScreen.Reason.NETHER_PORTAL && this.reason != LevelLoadingScreen.Reason.END_PORTAL;
	}

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void elyndra$fond(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt, CallbackInfo ci) {
		if (elyndra$notre()) {
			EcranChargement.decor(g);
			ci.cancel();
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void elyndra$texte(GuiGraphicsExtractor g, Font police, Component texte, int x, int y, int couleur, Operation<Void> original) {
		if (!elyndra$notre()) {
			original.call(g, police, texte, x, y, couleur);
			return;
		}
		EcranChargement.texte(g, texte);
		if (!this.loadTracker.hasProgress()) EcranChargement.barreAttente(g);
	}

	@WrapOperation(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;drawProgressBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIF)V"))
	private void elyndra$barre(LevelLoadingScreen ecran, GuiGraphicsExtractor g, int x, int y, int w, int h, float progres, Operation<Void> original) {
		if (elyndra$notre()) EcranChargement.barre(g, progres, 1.0F);
		else original.call(ecran, g, x, y, w, h, progres);
	}

	@WrapOperation(method = "extractRenderState", require = 0, at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/LevelLoadingScreen;extractChunksForRendering(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIILnet/minecraft/server/level/progress/ChunkLoadStatusView;)V"))
	private void elyndra$morceaux(GuiGraphicsExtractor g, int x, int y, int taille, int marge, ChunkLoadStatusView vue, Operation<Void> original) {
		if (!elyndra$notre()) original.call(g, x, y, taille, marge, vue);
	}
}
