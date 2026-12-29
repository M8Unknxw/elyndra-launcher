package fr.elyndra.client.mixin;

import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Pour rendre au jeu un appui qui n'était pas pour nous (MinecraftMixin). */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
	@Accessor("clickCount") int elyndra$appuis();
	@Accessor("clickCount") void elyndra$appuis(int n);
}
