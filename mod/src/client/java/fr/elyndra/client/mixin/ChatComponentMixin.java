package fr.elyndra.client.mixin;

import fr.elyndra.client.Chat;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Les onglets du chat : une ligne d'un autre onglet est gardée, mais pas montrée. Le jeu fait tout le reste (défilement, effacement, liens). */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
	private void elyndra$onglet(GuiMessage m, CallbackInfo ci) { if (!Chat.montre(m)) ci.cancel(); }
	/** Une ligne neuve, une seule fois. */
	@Inject(method = "addMessageToQueue", at = @At("HEAD"))
	private void elyndra$neuve(GuiMessage m, CallbackInfo ci) { Chat.neuve(m); }
	/** Tous les onglets se partagent la même mémoire : trois cents lignes au lieu de cent, pour qu'un mot privé ne se perde pas sous le Général. */
	@ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = 100))
	private int elyndra$memoire(int n) { return 300; }
}
