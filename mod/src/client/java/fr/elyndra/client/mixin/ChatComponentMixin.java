package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.elyndra.client.Chat;
import fr.elyndra.client.ChatLignes;
import java.util.List;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Les onglets du chat : une ligne d'un autre onglet est gardée, mais pas montrée. Le jeu fait tout le reste (défilement, effacement, liens). */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@Inject(method = "addMessageToDisplayQueue", at = @At("HEAD"), cancellable = true)
	private void elyndra$onglet(GuiMessage m, CallbackInfo ci) { if (!Chat.montre(m)) ci.cancel(); }
	/** Nos lignes, dans notre écriture : coupées, comptées, dessinées et cliquées avec les mêmes mesures (ChatLignes). */
	@WrapOperation(method = "addMessageToDisplayQueue", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/GuiMessage;splitLines(Lnet/minecraft/client/gui/Font;I)Ljava/util/List;"))
	private List<FormattedCharSequence> elyndra$couper(GuiMessage m, Font f, int l, Operation<List<FormattedCharSequence>> jeu) { return Chat.actif() ? ChatLignes.couper(m) : jeu.call(m, f, l); }
	@Inject(method = "getLinesPerPage", at = @At("HEAD"), cancellable = true)
	private void elyndra$page(CallbackInfoReturnable<Integer> cir) { if (Chat.actif()) cir.setReturnValue(ChatLignes.page()); }
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"), cancellable = true)
	private void elyndra$dessiner(GuiGraphicsExtractor g, Font f, int t, int x, int y, ChatComponent.DisplayMode d, boolean insertion, CallbackInfo ci) { if (ChatLignes.dessiner((ChatComponent) (Object) this, g, t, d)) ci.cancel(); }
	@Inject(method = "captureClickableText", at = @At("HEAD"), cancellable = true)
	private void elyndra$chercher(ActiveTextCollector ou, int h, int t, ChatComponent.DisplayMode d, CallbackInfo ci) { if (ChatLignes.chercher((ChatComponent) (Object) this, ou, h, t, d)) ci.cancel(); }
	/** Une ligne neuve, une seule fois. */
	@Inject(method = "addMessageToQueue", at = @At("HEAD"))
	private void elyndra$neuve(GuiMessage m, CallbackInfo ci) { Chat.neuve(m); }
	/** Tous les onglets se partagent la même mémoire : trois cents lignes au lieu de cent, pour qu'un mot privé ne se perde pas sous le Général. */
	@ModifyConstant(method = "addMessageToQueue", constant = @Constant(intValue = 100))
	private int elyndra$memoire(int n) { return 300; }
}
