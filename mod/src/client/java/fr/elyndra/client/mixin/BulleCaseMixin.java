package fr.elyndra.client.mixin;

import fr.elyndra.client.Bulles;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La bulle de la case pointée : sac, coffres, fenêtres du serveur. Un objet tenu à la souris : le jeu fait comme d'habitude. */
@Mixin(AbstractContainerScreen.class)
public abstract class BulleCaseMixin {
	@Shadow protected @Nullable Slot hoveredSlot;
	@Shadow @Final protected AbstractContainerMenu menu;
	@Shadow protected abstract List<Component> getTooltipFromContainerItem(ItemStack s);

	@Inject(method = "extractTooltip", at = @At("HEAD"), cancellable = true)
	private void elyndra$case(GuiGraphicsExtractor g, int x, int y, CallbackInfo ci) {
		Slot c = hoveredSlot;
		if (c == null || !c.hasItem() || !menu.getCarried().isEmpty()) return;
		ItemStack s = c.getItem();
		if (Bulles.montrer(g, s, c, (AbstractContainerScreen<?>) (Object) this, x, y, () -> getTooltipFromContainerItem(s))) ci.cancel();
	}
}
