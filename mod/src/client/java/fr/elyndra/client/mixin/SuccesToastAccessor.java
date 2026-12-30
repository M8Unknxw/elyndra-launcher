package fr.elyndra.client.mixin;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Quel succès du jeu de base ce message annonce (ToastMixin). */
@Mixin(AdvancementToast.class)
public interface SuccesToastAccessor {
	@Accessor("advancement") AdvancementHolder elyndra$succes();
}
