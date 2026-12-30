package fr.elyndra.client.mixin;

import fr.elyndra.client.Bulles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La bulle d'un objet montré ailleurs que dans une case : nos menus, l'échange, le tchat, les villageois. */
@Mixin(GuiGraphicsExtractor.class)
public abstract class BulleMixin {
	@Inject(method = "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V", at = @At("HEAD"), cancellable = true)
	private void elyndra$objet(Font f, ItemStack s, int x, int y, CallbackInfo ci) {
		if (Bulles.montrer((GuiGraphicsExtractor) (Object) this, s, null, null, x, y, () -> Screen.getTooltipFromItem(Minecraft.getInstance(), s))) ci.cancel();
	}
}
