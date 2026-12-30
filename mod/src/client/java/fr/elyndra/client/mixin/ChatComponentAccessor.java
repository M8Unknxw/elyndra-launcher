package fr.elyndra.client.mixin;

import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Les lignes que le jeu a coupées, la plus récente d'abord, et de combien on est remonté. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
	@Accessor("trimmedMessages") List<GuiMessage.Line> elyndra$lignes();
	@Accessor("chatScrollbarPos") int elyndra$haut();
}
