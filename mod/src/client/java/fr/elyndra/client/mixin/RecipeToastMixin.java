package fr.elyndra.client.mixin;

import fr.elyndra.client.CraftsDonnees;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** « Nouvelle recette ! Voir le livre de recettes » : le livre est remplacé par la liste des crafts, ce message n'a plus de sens. */
@Mixin(RecipeToast.class)
public abstract class RecipeToastMixin {
	@Inject(method = "addOrUpdate", at = @At("HEAD"), cancellable = true, require = 0)
	private static void elyndra$chut(CallbackInfo c) {
		if (CraftsDonnees.fiches() != null) c.cancel();
	}
}
