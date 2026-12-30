package fr.elyndra.client.mixin;

import java.util.Map;
import net.minecraft.client.gui.components.BossHealthOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Combien de barres de boss sont à l'écran (Interface). */
@Mixin(BossHealthOverlay.class)
public interface BossAccessor {
	@Accessor("events") Map<?, ?> elyndra$barres();
}
