package fr.elyndra.client.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.font.GlyphProvider;
import fr.elyndra.client.TriPolices;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Tri des caractères de chaque police sans recherches inutiles (voir TriPolices). */
@Mixin(FontSet.class)
public abstract class FontSetMixin {
	@Shadow @Final private Int2ObjectMap<IntList> glyphsByWidth;

	@WrapMethod(method = "selectProviders")
	private List<GlyphProvider> elyndra$trier(List<GlyphProvider.Conditional> sources, Set<FontOption> options, Operation<List<GlyphProvider>> jeu) {
		return TriPolices.trier(sources, options, this.glyphsByWidth, () -> jeu.call(sources, options));
	}
}
