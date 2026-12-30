package fr.elyndra.client.mixin;

import fr.elyndra.client.Cinematique;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Pendant la cinématique de la fête des votes, la caméra suit le dragon (Cinematique). */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow protected abstract void setRotation(float lacet, float tangage);
	@Shadow protected abstract void setPosition(double x, double y, double z);

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void elyndra$cinematique(float part, CallbackInfo ci) {
		if (!Cinematique.prise() || entity == null) return;
		double[] c = Cinematique.camera(entity, part);
		setRotation((float) c[3], (float) c[4]);
		setPosition(c[0], c[1], c[2]);
	}
}
