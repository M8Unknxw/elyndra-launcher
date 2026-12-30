package fr.elyndra.client.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** La bulle dessinée par-dessus tout le reste, à la fin de l'image (Bulles). */
@Mixin(GuiGraphicsExtractor.class)
public interface BulleAccessor {
	@Accessor("deferredTooltip") @Nullable Runnable elyndra$bulle();
	@Accessor("deferredTooltip") void elyndra$bulle(Runnable r);
}
