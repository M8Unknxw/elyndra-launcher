package fr.elyndra.client.mixin;

import fr.elyndra.client.SourisLibre;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Touche de la souris tenue : le clic va à l'interface d'Elyndra, au lieu de reprendre la souris et de frapper. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
	private void elyndra$clic(long fenetre, MouseButtonInfo bouton, int action, CallbackInfo ci) {
		if (!SourisLibre.active() || action != 1) return;                 // relâcher passe toujours : sinon un bouton resterait enfoncé
		Minecraft mc = Minecraft.getInstance();
		MouseHandler moi = (MouseHandler) (Object) this;
		if (bouton.button() == 0) SourisLibre.cliquer(mc, moi.getScaledXPos(mc.getWindow()), moi.getScaledYPos(mc.getWindow()));
		ci.cancel();
	}
}
