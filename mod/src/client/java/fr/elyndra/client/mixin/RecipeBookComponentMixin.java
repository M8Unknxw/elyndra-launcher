package fr.elyndra.client.mixin;

import fr.elyndra.client.Crafts;
import net.minecraft.client.gui.screens.recipebook.CraftingRecipeBookComponent;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Là où la liste des crafts d'Elyndra s'affiche, le livre de recettes de Minecraft reste fermé (celui des fours ne change pas). */
@Mixin(RecipeBookComponent.class)
public abstract class RecipeBookComponentMixin {
	@Shadow private int width;

	@Inject(method = "isVisibleAccordingToBookData", at = @At("HEAD"), cancellable = true)
	private void elyndra$ferme(CallbackInfoReturnable<Boolean> r) {
		if ((Object) this instanceof CraftingRecipeBookComponent && Crafts.possible(width)) r.setReturnValue(false);
	}
}
