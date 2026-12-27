package fr.elyndra.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.elyndra.client.Habillage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Le fond aux couleurs d'Elyndra (Habillage). */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
	@Redirect(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void elyndra$fond(GuiGraphicsExtractor g, RenderPipeline p, Identifier image, int x, int y, float u, float v, int w, int h, int tw, int th) {
		Habillage.fond(g, (AbstractContainerScreen<?>) (Object) this, x, y, w, h);
	}

	@ModifyArg(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), index = 1)
	private Component elyndra$titre(Component c) { return Habillage.titre(c); }

	@ModifyArg(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), index = 4)
	private int elyndra$couleur(int c) { return Habillage.couleurTitre(); }
}
