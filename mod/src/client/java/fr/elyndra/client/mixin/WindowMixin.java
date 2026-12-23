package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.platform.Window;
import fr.elyndra.client.EcranJeu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** La fenêtre du jeu s'ouvre sur l'écran choisi dans le launcher. Ne bloque jamais le démarrage (require = 0). */
@Mixin(Window.class)
public class WindowMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE", target = "Lorg/lwjgl/glfw/GLFW;glfwGetPrimaryMonitor()J"), require = 0)
	private long elyndra$ecranChoisi(Operation<Long> origine) {
		return EcranJeu.moniteur(origine.call());
	}
}
