package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.elyndra.client.BoutonElyndra;
import fr.elyndra.client.EcranChargement;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** « Connexion au serveur… », « Entrée dans le monde… » : le même décor que l'écran de chargement d'Elyndra. */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin extends Screen {
	protected ConnectScreenMixin(Component titre) {
		super(titre);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt) {
		EcranChargement.decor(g);
	}

	/** Le bouton « Annuler » garde son action, sous la barre et dans le style du launcher. */
	@Inject(method = "init", at = @At("TAIL"))
	private void elyndra$bouton(CallbackInfo ci) {
		for (Object o : List.copyOf(this.children())) {
			if (o instanceof Button b && !(b instanceof BoutonElyndra)) {
				this.removeWidget(b);
				this.addRenderableWidget(new BoutonElyndra(this.width / 2 - 60, EcranChargement.sousBarre(this.height), 120, 18, b.getMessage(), x -> b.onPress(null)));
			}
		}
	}

	@WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;centeredText(Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;III)V"))
	private void elyndra$texte(GuiGraphicsExtractor g, Font police, Component texte, int x, int y, int couleur, Operation<Void> original) {
		EcranChargement.texte(g, texte);
		EcranChargement.barreAttente(g);
	}
}
