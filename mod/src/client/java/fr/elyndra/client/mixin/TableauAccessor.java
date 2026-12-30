package fr.elyndra.client.mixin;

import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Pour poser l'image d'un modèle en relief à notre façon, et la rendre dès que le menu se ferme (Vitrine3D). */
@Mixin(PictureInPictureRenderer.class)
public interface TableauAccessor {
	@Accessor("texture") @Nullable GpuTexture elyndra$image();
	@Accessor("texture") void elyndra$image(@Nullable GpuTexture t);
	@Accessor("textureView") @Nullable GpuTextureView elyndra$vue();
	@Accessor("textureView") void elyndra$vue(@Nullable GpuTextureView t);
	@Accessor("depthTexture") @Nullable GpuTexture elyndra$fond();
	@Accessor("depthTexture") void elyndra$fond(@Nullable GpuTexture t);
	@Accessor("depthTextureView") @Nullable GpuTextureView elyndra$vueFond();
	@Accessor("depthTextureView") void elyndra$vueFond(@Nullable GpuTextureView t);
}
