package fr.elyndra.client.mixin;

import fr.elyndra.client.ElyndraClient;
import java.nio.charset.StandardCharsets;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.network.protocol.cookie.ServerboundCookieResponsePacket;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * À l'entrée, le serveur d'Elyndra demande le « cookie » elyndra:mod : on répond la version de ce mod, et rien d'autre.
 * Le serveur sait ainsi que le joueur vient du launcher et que ses mods sont à jour.
 * La réponse part sans passer par le fil du jeu : il peut être occupé plusieurs secondes à charger le pack.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
public abstract class ReponseServeurMixin {
	@Shadow
	@Final
	protected Connection connection;

	@Inject(method = "handleRequestCookie", at = @At("HEAD"), cancellable = true)
	private void elyndra$repondre(ClientboundCookieRequestPacket demande, CallbackInfo ci) {
		if (!demande.key().getNamespace().equals(ElyndraClient.MOD) || !demande.key().getPath().equals("mod")) return;
		String version = FabricLoader.getInstance().getModContainer(ElyndraClient.MOD)
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("0.0");
		this.connection.send(new ServerboundCookieResponsePacket(demande.key(), ("1|" + version).getBytes(StandardCharsets.US_ASCII)));
		ci.cancel();
	}
}
