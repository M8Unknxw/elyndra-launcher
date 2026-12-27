package fr.elyndra.client.mixin;

import fr.elyndra.client.Habillage;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Les titres de l'établi, lisibles sur le fond d'Elyndra. Les autres écrans (coffres, fours…) ne changent pas. */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin {
	@ModifyArg(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), index = 1)
	private Component elyndra$titre(Component c) { return (Object) this instanceof CraftingScreen ? Habillage.titre(c) : c; }

	@ModifyArg(method = "extractLabels", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;text(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;IIIZ)V"), index = 4)
	private int elyndra$couleur(int c) { return (Object) this instanceof CraftingScreen ? Habillage.couleurTitre() : c; }
}
