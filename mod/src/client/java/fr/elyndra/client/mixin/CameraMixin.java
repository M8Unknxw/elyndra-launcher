package fr.elyndra.client.mixin;

import fr.elyndra.client.Cinematique;
import fr.elyndra.client.Sorts;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant la cinématique de la fête des votes, la caméra suit le dragon (Cinematique) ; un gros sort la fait trembler (Sorts). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private float xRot;
	@Shadow private float yRot;
	@Shadow protected abstract void setRotation(float lacet, float tangage);
	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void elyndra$cinematique(float part, CallbackInfo ci) {
		float[] s = Sorts.secousse();
		if (s != null && !Cinematique.prise()) setRotation(yRot + s[0], xRot + s[1]);
		if (!Cinematique.prise() || entity == null) return;
		double[] c = Cinematique.camera(entity, part);
		setRotation((float) c[3], (float) c[4]);
		setPosition(c[0], c[1], c[2]);
	}
}
