package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import fr.elyndra.client.EcranJeu;
import fr.elyndra.client.IconeJeu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** La fenêtre du jeu s'ouvre sur l'écran choisi dans le launcher, avec l'icône d'Elyndra. Ne bloque jamais le démarrage (require = 0). */
@Mixin(Window.class)
public class WindowMixin {
	@Shadow @Final private long handle;
	@Shadow private int x;
	@Shadow private int y;
	@Shadow private boolean fullscreen;

	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwGetPrimaryMonitor()J"), require = 0)
	private long elyndra$ecranChoisi(Operation<Long> origine) {
		return EcranJeu.moniteur(origine.call());
	}

	@Inject(method = "<init>", at = @At("TAIL"), require = 0)
	private void elyndra$placer(CallbackInfo ci) {
		EcranJeu.placer(handle, x, y, fullscreen);
	}

	/** Le poulet d'Elyndra à la place du bloc d'herbe. */
	@Inject(method = "setIcon", at = @At("HEAD"), cancellable = true, require = 0)
	private void elyndra$icone(CallbackInfo ci) {
		if (IconeJeu.poser(handle)) ci.cancel();
	}
}
