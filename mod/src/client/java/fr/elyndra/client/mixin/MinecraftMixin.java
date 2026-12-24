package fr.elyndra.client.mixin;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** En haut de la fenêtre et dans la barre des tâches : « Elyndra », au lieu de « Minecraft* 26.2 » (demande de Brandon, 24/12/2026). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "createTitle", at = @At("HEAD"), cancellable = true)
	private void elyndra$titre(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue("Elyndra");
	}
}
