package fr.elyndra.client.mixin;

import fr.elyndra.client.Crafts;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les effets de potion passent au-dessus de l'inventaire (Crafts) : il n'y a plus de place à côté. */
@Mixin(EffectsInInventory.class)
public abstract class EffectsInInventoryMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
	private void elyndra$ailleurs(GuiGraphicsExtractor g, int x, int y, CallbackInfo c) {
		if (Crafts.affiche()) c.cancel();
	}
}
