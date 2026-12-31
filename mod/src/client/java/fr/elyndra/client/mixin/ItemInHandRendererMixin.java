package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * La baguette en vue à la première personne : ses gestes sont dans ses modèles, faits pour la main de Minecraft. « Hold My Items » (dans le modpack) replace chaque objet à sa façon,
 * et la baguette partait hors de l'écran. Pour elle seule, on garde la main de Minecraft ; tout le reste passe par lui comme avant. Sans lui, rien ne change.
 */
@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
	@Shadow protected abstract void submitArmWithItem(AbstractClientPlayer j, float part, float tangage, InteractionHand main, float coup, ItemStack objet, float hauteur, PoseStack pose, SubmitNodeCollector l, int lumiere);

	@WrapOperation(method = "submitHandsWithItems", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;submitArmWithItem(Lnet/minecraft/client/player/AbstractClientPlayer;FFLnet/minecraft/world/InteractionHand;FLnet/minecraft/world/item/ItemStack;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
	private void elyndra$baguette(ItemInHandRenderer r, AbstractClientPlayer j, float part, float tangage, InteractionHand main, float coup, ItemStack objet, float hauteur, PoseStack pose, SubmitNodeCollector l, int lumiere, Operation<Void> suite) {
		if (elyndra$estBaguette(objet) || main == InteractionHand.OFF_HAND && objet.isEmpty() && elyndra$estBaguette(j.getMainHandItem())) submitArmWithItem(j, part, tangage, main, coup, objet, hauteur, pose, l, lumiere);
		else suite.call(r, j, part, tangage, main, coup, objet, hauteur, pose, l, lumiere);
	}
	@Unique
	private static boolean elyndra$estBaguette(ItemStack o) {
		Identifier m = o.isEmpty() ? null : o.get(DataComponents.ITEM_MODEL); if (m == null || !m.getNamespace().equals("elyndra")) return false;
		return m.getPath().startsWith("baguette/") || switch (m.getPath()) { case "baton_feu", "baton_lumiere", "baton_ombre", "baton_nature" -> true; default -> false; };
	}
}
