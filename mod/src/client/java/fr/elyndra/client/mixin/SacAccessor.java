package fr.elyndra.client.mixin;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.Slot;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Où est l'inventaire à l'écran, et la case que pointe la souris. */
@Mixin(AbstractContainerScreen.class)
public interface SacAccessor {
	@Accessor("leftPos") int elyndra$x();
	@Accessor("leftPos") void elyndra$poserX(int x);
	@Accessor("topPos") int elyndra$y();
	@Accessor("imageWidth") int elyndra$l();
	@Accessor("imageHeight") int elyndra$h();
	@Accessor("hoveredSlot") @Nullable Slot elyndra$case();
}
