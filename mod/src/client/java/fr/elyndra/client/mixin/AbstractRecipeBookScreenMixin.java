package fr.elyndra.client.mixin;

import fr.elyndra.client.Crafts;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Un clic sur les panneaux de crafts n'est pas un clic « dehors » : l'objet tenu à la souris ne doit jamais tomber par terre. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class AbstractRecipeBookScreenMixin {
	@Inject(method = "hasClickedOutside", at = @At("RETURN"), cancellable = true)
	private void elyndra$dehors(double x, double y, int gauche, int haut, CallbackInfoReturnable<Boolean> r) {
		if (r.getReturnValueZ() && Crafts.sur(x, y)) r.setReturnValue(false);
	}
}
