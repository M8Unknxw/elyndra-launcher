package fr.elyndra.client.mixin;

import fr.elyndra.client.Cinematique;
import net.minecraft.client.ClientClockManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** La nuit de la cinématique : l'heure affichée avance, chez ce joueur seulement. Celle du serveur ne bouge pas. */
@Mixin(ClientClockManager.class)
public abstract class ClientClockManagerMixin {
	@Inject(method = "getTotalTicks", at = @At("RETURN"), cancellable = true)
	private void elyndra$nuit(CallbackInfoReturnable<Long> r) {
		long d = Cinematique.decalage(r.getReturnValueJ());
		if (d != 0) r.setReturnValue(r.getReturnValueJ() + d);
	}
}
