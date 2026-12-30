package fr.elyndra.client.mixin;

import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Pour refaire l'écran du chat aux couleurs d'Elyndra sans rien perdre de celui du jeu (EcranChat). */
@Mixin(ChatScreen.class)
public interface ChatScreenAccessor {
	@Accessor("initial") String elyndra$debut();
	@Accessor("isDraft") boolean elyndra$brouillon();
	@Accessor("closeOnSubmit") boolean elyndra$ferme();
	@Accessor("commandSuggestions") CommandSuggestions elyndra$aides();
	@Accessor("commandSuggestions") void elyndra$aides(CommandSuggestions c);
	@Invoker("handleComponentClicked") boolean elyndra$clic(Style s, boolean insertion);
}
