package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.elyndra.client.GestesMain;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La baguette dans la main des joueurs, vue de l'extérieur : les mêmes gestes fluides (GestesMain). */
@Mixin(ItemInHandLayer.class)
abstract class ItemInHandLayerMixin {
	@WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
	private void elyndra$geste(ItemStackRenderState i, PoseStack pose, SubmitNodeCollector l, int lumiere, int dessus, int contour, Operation<Void> suite, @Local(argsOnly = true) ArmedEntityRenderState s, @Local(argsOnly = true) ItemStack objet, @Local(argsOnly = true) HumanoidArm bras) {
		if (bras != HumanoidArm.RIGHT || !(s instanceof AvatarRenderState a) || !GestesMain.dessiner(a.id, objet, false, pose, l, lumiere, contour)) suite.call(i, pose, l, lumiere, dessus, contour);
	}
}
