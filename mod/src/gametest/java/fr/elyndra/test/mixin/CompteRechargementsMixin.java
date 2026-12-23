package fr.elyndra.test.mixin;

import fr.elyndra.test.EssaiTextures;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.ReloadableResourceManager;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.Unit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Essais seulement : compte les chargements complets des ressources (il ne doit y en avoir qu'un au démarrage). */
@Mixin(ReloadableResourceManager.class)
public abstract class CompteRechargementsMixin {
	@Inject(method = "createReload", at = @At("HEAD"))
	private void elyndraEssai$compter(Executor a, Executor b, CompletableFuture<Unit> c, List<PackResources> packs, CallbackInfoReturnable<ReloadInstance> ci) {
		EssaiTextures.RECHARGEMENTS.incrementAndGet();
	}
}
