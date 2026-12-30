package fr.elyndra.client.mixin;

import fr.elyndra.client.Chat;
import fr.elyndra.client.Echange;
import fr.elyndra.client.EcranRejoindre;
import fr.elyndra.client.Menus;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** La liste des serveurs de Minecraft devient la porte d'Elyndra, d'où qu'elle soit ouverte (menu, retour après une déconnexion). */
@Mixin(Gui.class)
public abstract class GuiMixin {
	@ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
	private @Nullable Screen elyndra$porte(@Nullable Screen ecran) {
		return Chat.remplacer(Menus.habiller(Echange.remplacer(EcranRejoindre.remplacer(ecran))));
	}
}
