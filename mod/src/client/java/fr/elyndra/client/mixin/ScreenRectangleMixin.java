package fr.elyndra.client.mixin;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2fc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Nos traits font un pixel d'écran, moins qu'un point d'interface : leur place, arrondie, pouvait être vide. Le jeu croyait alors qu'ils ne touchaient rien et les
 * rangeait sous le fond posé juste avant : des carrés sans bord droit (Brandon, 30/12). Une place vide compte donc pour un point ; le dessin, lui, ne change pas.
 */
@Mixin(ScreenRectangle.class)
abstract class ScreenRectangleMixin {
	@Inject(method = "transformMaxBounds", at = @At("RETURN"), cancellable = true)
	private void elyndra$jamaisVide(Matrix3x2fc pose, CallbackInfoReturnable<ScreenRectangle> r) {
		ScreenRectangle q = r.getReturnValue();
		if (q.width() < 1 || q.height() < 1) r.setReturnValue(new ScreenRectangle(q.position(), Math.max(1, q.width()), Math.max(1, q.height())));
	}
}
