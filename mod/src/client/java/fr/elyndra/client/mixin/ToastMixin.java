package fr.elyndra.client.mixin;

import fr.elyndra.client.Menus;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les succès du jeu de base ne surgissent plus en haut à droite : Elyndra a les siens (Obtention). */
@Mixin(ToastManager.class)
public abstract class ToastMixin {
	@Inject(method = "addToast", at = @At("HEAD"), cancellable = true, require = 0)
	private void elyndra$chut(Toast t, CallbackInfo c) {
		if (t instanceof SuccesToastAccessor a && Menus.taire(a.elyndra$succes().id())) c.cancel();
	}
}
