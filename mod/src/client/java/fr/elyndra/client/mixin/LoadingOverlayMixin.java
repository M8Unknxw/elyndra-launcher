package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.elyndra.client.EcranChargement;
import java.util.function.IntSupplier;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Remplace le dessin de l'écran de chargement de Minecraft (« Mojang Studios » sur fond rouge)
 * par celui d'Elyndra : le fond, le logo et la barre. Le rechargement lui-même ne change pas ;
 * une fois qu'il est fini, l'écran s'efface en une demi-seconde au lieu de deux.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {
	@Shadow
	private float currentProgress;

	@Inject(method = "registerTextures", at = @At("TAIL"))
	private static void elyndra$images(TextureManager textures, CallbackInfo ci) {
		EcranChargement.enregistrer(textures);
	}

	/** La couleur de fond (rouge, ou noir avec l'option « logo monochrome ») devient le bleu nuit d'Elyndra. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"))
	private int elyndra$couleur(IntSupplier fournisseur, Operation<Integer> original) {
		return EcranChargement.COULEUR_FOND;
	}

	/** Première moitié du logo de Mojang : on dessine à la place le décor et le logo d'Elyndra. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 0,
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
	private void elyndra$logo(GuiGraphicsExtractor g, RenderPipeline p, Identifier t, int x, int y, float u, float v, int w, int h, int sw, int sh, int tw, int th, int couleur, Operation<Void> original) {
		EcranChargement.dessiner(g, ARGB.alpha(couleur) / 255.0F);
	}

	/** Seconde moitié du logo de Mojang : plus rien. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", ordinal = 1,
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"))
	private void elyndra$logoFin(GuiGraphicsExtractor g, RenderPipeline p, Identifier t, int x, int y, float u, float v, int w, int h, int sw, int sh, int tw, int th, int couleur, Operation<Void> original) {
	}

	/** Fondu de fin : un quart de seconde par moitié au lieu d'une seconde (le menu ne répond qu'une fois l'écran effacé). */
	@ModifyExpressionValue(method = "extractRenderState", at = @At(value = "CONSTANT", args = "floatValue=1000.0"), require = 0)
	private float elyndra$fondu(float ms) {
		return EcranChargement.FONDU_MS;
	}

	/** La barre blanche devient la barre dorée d'Elyndra. Pendant le fondu, elle finit de se remplir. */
	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;extractProgressBar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIIIF)V"))
	private void elyndra$barre(LoadingOverlay ecran, GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float fondu, Operation<Void> original) {
		EcranChargement.barre(g, 1.0F - (1.0F - this.currentProgress) * fondu, fondu);
	}
}
