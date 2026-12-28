package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import fr.elyndra.client.Coffre;
import fr.elyndra.client.Habillage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Un vrai coffre aux couleurs d'Elyndra (Habillage). Les menus des plugins gardent leur image. */
@Mixin(ShulkerBoxScreen.class)
public abstract class ShulkerBoxScreenMixin {
	@WrapOperation(method = "extractBackground", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIII)V"))
	private void elyndra$fond(GuiGraphicsExtractor g, RenderPipeline p, Identifier image, int x, int y, float u, float v, int w, int h, int tw, int th, Operation<Void> suite) {
		if (!Coffre.habille(this)) suite.call(g, p, image, x, y, u, v, w, h, tw, th);
		else if (v == 0) Habillage.coffre(g, (AbstractContainerScreen<?>) (Object) this);      // l'image du coffre est posée en deux fois : la nôtre, une seule
	}
}
