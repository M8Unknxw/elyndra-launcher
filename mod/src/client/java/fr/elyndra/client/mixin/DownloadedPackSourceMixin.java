package fr.elyndra.client.mixin;

import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.PackServeur;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.main.GameConfig;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackReloadConfig;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.repository.RepositorySource;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Plus de rechargement complet en rejoignant Elyndra quand le pack du serveur n'a pas changé.
 *
 * - Au démarrage : la dernière copie du pack d'Elyndra (voir PackServeur) est proposée comme pack du
 *   serveur, déjà en place ; elle se charge donc avec le reste, pendant l'écran de chargement.
 * - Quand le serveur envoie un pack : si c'est exactement le même (même empreinte sha1 que celui déjà
 *   chargé), on répond tout de suite « chargé » sans recharger. Sinon : comportement normal de Minecraft.
 * - En quittant le serveur, le pack d'Elyndra reste chargé (pas de rechargement non plus).
 * Au moindre problème, on laisse Minecraft faire exactement comme d'habitude.
 */
@Mixin(DownloadedPackSource.class)
public abstract class DownloadedPackSourceMixin {
	@Shadow
	private RepositorySource packSource;
	@Shadow
	private PackReloadConfig.@Nullable Callbacks pendingReload;
	@Shadow
	private PackSource packType;
	@Shadow
	@Final
	private static PackSelectionConfig DOWNLOADED_PACK_SELECTION;
	@Shadow
	@Final
	private static Component SERVER_NAME;

	@Shadow
	private static RepositorySource configureSource(List<Pack> packs) {
		throw new AssertionError();
	}

	/** Empreinte du pack d'Elyndra actuellement chargé (null : aucun, ou inconnu). */
	@Unique
	private @Nullable String elyndra$charge;
	/** Pack d'Elyndra en cours de chargement normal, à garder s'il réussit. */
	@Unique
	private @Nullable Path elyndra$aGarder;
	@Unique
	private @Nullable String elyndra$aGarderEmpreinte;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void elyndra$prechargement(Minecraft minecraft, Path packCache, GameConfig.UserData user, CallbackInfo ci) {
		// ELYNDRA_ESSAI_DOSSIER_PACK : essais automatiques seulement (le dossier du jeu y est vidé à chaque lancement)
		String essai = System.getenv("ELYNDRA_ESSAI_DOSSIER_PACK");
		PackServeur.dossier = essai != null && !essai.isBlank() ? Path.of(essai) : packCache.resolveSibling("elyndra-pack");
		try {
			Path copie = PackServeur.copieValide(PackServeur.dossier);
			if (copie == null) return;
			PackLocationInfo info = new PackLocationInfo("server/elyndra", SERVER_NAME, PackSource.SERVER, Optional.empty());
			Pack.ResourcesSupplier ressources = new FilePackResources.FileResourcesSupplier(copie);
			Pack.Metadata meta = Pack.readPackMetadata(info, ressources, SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES), PackType.CLIENT_RESOURCES);
			if (meta == null) return;
			this.packSource = configureSource(List.of(new Pack(info, ressources, meta, DOWNLOADED_PACK_SELECTION)));
			String nom = copie.getFileName().toString();
			this.elyndra$charge = nom.substring(0, nom.length() - 4);
			ElyndraClient.LOG.info("[Elyndra] Pack du serveur préchargé au démarrage ({})", this.elyndra$charge);
		} catch (Throwable t) {
			ElyndraClient.LOG.warn("[Elyndra] Préchargement du pack impossible, le jeu fera comme d'habitude", t);
			this.packSource = configureSource(List.of());
			this.elyndra$charge = null;
		}
	}

	@Inject(method = "startReload", at = @At("HEAD"), cancellable = true)
	private void elyndra$eviter(PackReloadConfig.Callbacks callbacks, CallbackInfo ci) {
		this.elyndra$aGarder = null;
		try {
			List<PackReloadConfig.IdAndPath> packs = callbacks.packsToLoad();
			if (this.elyndra$charge != null && this.packType == PackSource.SERVER) {
				boolean depart = packs.isEmpty();
				boolean meme = packs.size() == 1 && this.elyndra$charge.equals(PackServeur.sha1(packs.get(0).path()));
				if (depart || meme) {
					PackServeur.evites++;
					ElyndraClient.LOG.info("[Elyndra] Pack du serveur déjà chargé : pas de rechargement ({})", depart ? "départ" : "même pack");
					this.pendingReload = null;
					callbacks.onSuccess();
					ci.cancel();
					return;
				}
			}
			this.elyndra$charge = null;
			PackServeur.rechargements++;
			ElyndraClient.LOG.info("[Elyndra] Pack du serveur nouveau ou modifié : chargement complet ({} pack(s), Elyndra : {})", packs.size(), PackServeur.deElyndra());
			if (packs.size() == 1 && this.packType == PackSource.SERVER && PackServeur.deElyndra()) {
				this.elyndra$aGarder = packs.get(0).path();
				this.elyndra$aGarderEmpreinte = PackServeur.sha1(this.elyndra$aGarder);
			}
		} catch (Throwable t) {
			ElyndraClient.LOG.warn("[Elyndra] Pack : vérification impossible, chargement habituel", t);
			this.elyndra$charge = null;
			this.elyndra$aGarder = null;
		}
	}

	@Inject(method = "onReloadSuccess", at = @At("HEAD"))
	private void elyndra$reussi(CallbackInfo ci) {
		if (this.pendingReload != null && this.elyndra$aGarder != null && this.elyndra$aGarderEmpreinte != null) {
			this.elyndra$charge = this.elyndra$aGarderEmpreinte;
			PackServeur.garder(this.elyndra$aGarder, this.elyndra$aGarderEmpreinte);
		}
		this.elyndra$aGarder = null;
	}

	/** Un chargement a échoué : si c'était notre copie préchargée, on la retire et on ne la reprendra plus. */
	@Inject(method = "onRecovery", at = @At("HEAD"))
	private void elyndra$echec(CallbackInfo ci) {
		this.elyndra$aGarder = null;
		if (this.pendingReload == null && this.elyndra$charge != null) {
			ElyndraClient.LOG.warn("[Elyndra] Le pack préchargé a fait échouer le chargement : retiré");
			PackServeur.refuser(this.elyndra$charge);
			this.packSource = configureSource(List.of());
		}
		this.elyndra$charge = null;
	}

	@Inject(method = "onRecoveryFailure", at = @At("HEAD"))
	private void elyndra$echecTotal(CallbackInfo ci) {
		this.elyndra$aGarder = null;
		this.elyndra$charge = null;
	}
}
