package fr.elyndra.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.elyndra.client.Habillage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Le fond aux couleurs d'Elyndra (Habillage). */
@Mixin(CraftingScreen.class)
public abstract class CraftingScreenMixin {
	@Redirect(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void elyndra$fond(GuiGraphicsExtractor g, RenderPipeline p, Identifier image, int x, int y, float u, float v, int w, int h, int tw, int th) {
		Habillage.fond(g, (AbstractContainerScreen<?>) (Object) this, x, y, w, h);
	}
}
