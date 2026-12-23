package fr.elyndra.client.mixin;

import fr.elyndra.client.TexturesHd;
import java.util.List;
import net.minecraft.client.Options;
import net.minecraft.server.packs.repository.PackRepository;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Le joueur valide l'écran des packs de ressources (seul appelant de Options.updateResourcePacks) : s'il a activé ou
 * retiré Faithful lui-même, son choix devient le réglage des textures HD et n'est plus réécrasé (voir TexturesHd).
 * À ce moment, resourcePacks est encore l'ancienne liste et le dépôt a déjà la nouvelle.
 */
@Mixin(Options.class)
public abstract class OptionsTexturesMixin {
	@Shadow
	public List<String> resourcePacks;

	@Inject(method = "updateResourcePacks", at = @At("HEAD"))
	private void elyndra$choixJoueur(PackRepository depot, CallbackInfo ci) {
		TexturesHd.choixDuJoueur(this.resourcePacks, depot.getSelectedIds());
	}
}
