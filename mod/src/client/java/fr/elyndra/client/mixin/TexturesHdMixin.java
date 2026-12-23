package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.elyndra.client.TexturesHd;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Textures HD (Faithful) choisies avant le tout premier chargement des ressources (voir TexturesHd).
 *
 * Dans le constructeur de Minecraft 26.2 : fenêtre et carte graphique créées (Window, GpuBackend.createDevice,
 * RenderSystem.initRenderer), puis le dossier des packs relu (PackRepository.reload), puis les packs choisis dans
 * options.txt appliqués (Options.loadSelectedResourcePacks), et seulement ensuite le premier chargement
 * (openAllSelected, createReload). On passe juste avant loadSelectedResourcePacks : la carte est connue, le pack
 * Faithful est déjà vu par le jeu, et rien n'a encore été chargé.
 */
@Mixin(Minecraft.class)
public abstract class TexturesHdMixin {
	@WrapOperation(method = "<init>", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/Options;loadSelectedResourcePacks(Lnet/minecraft/server/packs/repository/PackRepository;)V"))
	private void elyndra$texturesHd(Options options, PackRepository depot, Operation<Void> original) {
		TexturesHd.avantChargement(options, depot, ((Minecraft) (Object) this).getResourcePackDirectory());
		original.call(options, depot);
	}
}
