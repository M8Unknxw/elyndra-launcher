package fr.elyndra.client.mixin;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Le serveur permet des tas de 99 ; le jeu, lui, croit que le maximum est 64. Dans un sac, il remplaçait un tas trop grand par du vide,
 * puis plantait (« Stack must be non-empty », MC-306072, pas corrigé par Mojang en 26.2). On lui rend le tas tel que le serveur l'a envoyé.
 */
@Mixin(ItemStackTemplate.class)
public abstract class ItemStackTemplateMixin {
	@Shadow @Final private Holder<Item> item;
	@Shadow @Final private int count;
	@Shadow @Final private DataComponentPatch components;

	@Inject(method = "create()Lnet/minecraft/world/item/ItemStack;", at = @At("RETURN"), cancellable = true)
	private void elyndra$entier(CallbackInfoReturnable<ItemStack> c) {
		if (!c.getReturnValue().isEmpty() || count <= 0) return;
		ItemStack s = new ItemStack(item, count, components);
		if (!s.isEmpty()) c.setReturnValue(s);
	}
}
