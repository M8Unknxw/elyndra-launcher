package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import fr.elyndra.client.IndexPack;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Recherche des fichiers d'un pack par l'index (voir IndexPack) au lieu de relire tout le zip à chaque fois. */
@Mixin(FilePackResources.class)
public abstract class FilePackResourcesMixin {
	@Shadow
	private String addPrefix(String chemin) {
		throw new AssertionError();
	}

	@WrapOperation(method = "listResources", at = @At(value = "INVOKE", target = "Ljava/util/zip/ZipFile;entries()Ljava/util/Enumeration;"))
	private Enumeration<? extends ZipEntry> elyndra$index(ZipFile zip, Operation<Enumeration<? extends ZipEntry>> original, PackType type, String espace, String dossier, PackResources.ResourceOutput sortie) {
		if (!IndexPack.actif) return original.call(zip);
		return IndexPack.commencantPar(zip, this.addPrefix(type.getDirectory() + "/" + espace + "/" + dossier + "/"));
	}
}
