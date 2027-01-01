package fr.elyndra.client.mixin;

import fr.elyndra.client.GestesMain;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * La baguette en vue à la première personne : ses gestes sont dans ses modèles, faits pour la main de Minecraft. « Hold My Items » (dans le modpack) replace chaque objet à sa façon,
 * et la baguette partait hors de l'écran. Pour elle seule, on garde la main de Minecraft ; tout le reste passe par lui comme avant. Sans lui, rien ne change.
 */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	@Shadow protected abstract void submitArmWithItem(AbstractClientPlayer j, float part, float tangage, InteractionHand main, float coup, ItemStack objet, float hauteur, PoseStack pose, SubmitNodeCollector l, int lumiere);

	@WrapOperation(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;submitArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void elyndra$baguette(ItemInHandRenderer r, AbstractClientPlayer j, float part, float tangage, InteractionHand main, float coup, ItemStack objet, float hauteur, PoseStack pose, SubmitNodeCollector l, int lumiere, Operation<Void> suite) {
		if (main == InteractionHand.MAIN_HAND) {
			// la vraie baguette et son image de geste se remplacent sans arrêt dans la main : une fois levée, elle le reste tant qu'on la tient
			if (elyndra$estBaguette(objet) && elyndra$estBaguette(j.getMainHandItem())) { if (hauteur < .02F) elyndra$levee = true; if (elyndra$levee) hauteur = 0; }
			else elyndra$levee = false;
		}
		if (elyndra$estBaguette(objet) || main == InteractionHand.OFF_HAND && objet.isEmpty() && elyndra$estBaguette(j.getMainHandItem())) submitArmWithItem(j, part, tangage, main, coup, objet, hauteur, pose, l, lumiere);
		else suite.call(r, j, part, tangage, main, coup, objet, hauteur, pose, l, lumiere);
	}
	/** Ses gestes, calculés à chaque image affichée au lieu de vingt fois par seconde (GestesMain). */
	@WrapOperation(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void elyndra$geste(ItemInHandRenderer r, LivingEntity j, ItemStack objet, ItemDisplayContext ou, PoseStack pose, SubmitNodeCollector l, int lumiere, Operation<Void> suite) {
		if (ou != ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || !GestesMain.dessiner(j.getId(), objet, true, pose, l, lumiere, 0)) suite.call(r, j, objet, ou, pose, l, lumiere);
	}
	/** Clic droit tenu : le jeu croit qu'on utilise l'objet cinq fois par seconde, et baisse puis remonte la main à chaque fois. Pas avec la baguette. */
	@Inject(method = "itemUsed", at = @At("HEAD"), cancellable = true)
	private void elyndra$immobile(InteractionHand main, CallbackInfo c) {
		var j = Minecraft.getInstance().player;
		if (j != null && elyndra$estBaguette(j.getItemInHand(main))) c.cancel();
	}
	@Unique private boolean elyndra$levee;
	@Unique
	private static boolean elyndra$estBaguette(ItemStack o) { return GestesMain.voie(o) >= 0; }
}
