package fr.elyndra.client.mixin;

import fr.elyndra.client.Raccourcis;
import fr.elyndra.client.Rencontre;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** En haut de la fenêtre et dans la barre des tâches : « Elyndra », au lieu de « Minecraft* 26.2 » (demande de Brandon, 24/12/2026). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "createTitle", at = @At("HEAD"), cancellable = true)
	private void elyndra$titre(CallbackInfoReturnable<String> cir) {
		cir.setReturnValue("Elyndra");
	}
	/** La touche d'échange des mains, un joueur en face : elle ouvre sa liste au lieu d'échanger les mains ou de lancer un sort. */
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void elyndra$rencontre(CallbackInfo ci) {
		KeyMapping k = ((Minecraft) (Object) this).options.keySwapOffhand;
		if (((KeyMappingAccessor) k).elyndra$appuis() > 0 && Rencontre.touche()) ((KeyMappingAccessor) k).elyndra$appuis(0);
		KeyMapping l = ((Minecraft) (Object) this).options.keyAdvancements;
		if (((KeyMappingAccessor) l).elyndra$appuis() > 0 && Raccourcis.prendre(l)) ((KeyMappingAccessor) l).elyndra$appuis(0);
	}
}
