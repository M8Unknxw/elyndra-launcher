package fr.elyndra.client.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Pour réécrire un texte plus transparent (Voile). */
@Mixin(GuiTextRenderState.class)
public interface GuiTextAccessor {
	@Accessor("font") Font elyndra$police();
	@Accessor("text") FormattedCharSequence elyndra$texte();
	@Accessor("x") int elyndra$x();
	@Accessor("y") int elyndra$y();
	@Accessor("color") int elyndra$couleur();
	@Accessor("backgroundColor") int elyndra$fond();
	@Accessor("dropShadow") boolean elyndra$ombre();
	@Accessor("includeEmpty") boolean elyndra$vides();
}
