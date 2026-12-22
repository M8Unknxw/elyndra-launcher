package fr.elyndra.client.mixin;

import fr.elyndra.client.PackServeur;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Retient quel serveur envoie le pack. Le pack arrive pendant la connexion, avant l'entrée dans le monde :
 * à ce moment-là Minecraft.getCurrentServer() ne répond encore rien, seule la connexion connaît l'adresse.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class PackEnvoyeMixin {
	@Shadow
	@Final
	protected @Nullable ServerData serverData;

	@Inject(method = "handleResourcePackPush", at = @At("HEAD"))
	private void elyndra$serveur(ClientboundResourcePackPushPacket paquet, CallbackInfo ci) {
		PackServeur.envoyePar(this.serverData == null ? null : this.serverData.ip);
	}
}
