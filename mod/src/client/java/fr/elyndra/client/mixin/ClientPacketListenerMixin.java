package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import fr.elyndra.client.Menus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Une nouvelle peau : le serveur renvoie le personnage, au même endroit. Un menu d'Elyndra ouvert le reste ; le jeu charge derrière lui comme d'habitude. */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@WrapWithCondition(method = "startWaitingForNewLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Minecraft;setScreenAndShow(Lnet/minecraft/client/gui/screens/Screen;)V"))
	private boolean elyndra$garder(Minecraft mc, Screen chargement, LocalPlayer neuf, ClientLevel monde, LevelLoadingScreen.Reason pourquoi) {
		return !Menus.reste(monde);
	}
}
