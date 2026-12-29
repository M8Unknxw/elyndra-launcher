package fr.elyndra.client.mixin;

import fr.elyndra.client.Relief;
import fr.elyndra.client.Voile;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Un module de l'interface plus ou moins visible, ou caché : tout ce qu'il pose passe par ici (Voile). Sans réglage du joueur, rien n'est touché. */
@Mixin(GuiRenderState.class)
public abstract class GuiRenderStateMixin {
	@Inject(method = "addGuiElement", at = @At("HEAD"), cancellable = true)
	private void elyndra$forme(GuiElementRenderState e, CallbackInfo ci) { if (Voile.rien()) ci.cancel(); }
	@Inject(method = "addBlitToCurrentLayer", at = @At("HEAD"), cancellable = true)
	private void elyndra$image(BlitRenderState e, CallbackInfo ci) { if (Voile.rien()) ci.cancel(); }
	@Inject(method = "addText", at = @At("HEAD"), cancellable = true)
	private void elyndra$texte(GuiTextRenderState e, CallbackInfo ci) { if (Voile.rien()) ci.cancel(); }
	@Inject(method = "addItem", at = @At("HEAD"), cancellable = true)
	private void elyndra$objet(GuiItemRenderState e, CallbackInfo ci) { if (Voile.sansObjets()) ci.cancel(); }
	@Inject(method = "addPicturesInPictureState", at = @At("HEAD"), cancellable = true)
	private void elyndra$tableau(PictureInPictureRenderState e, CallbackInfo ci) { if (Voile.sansObjets()) ci.cancel(); }

	@ModifyVariable(method = "addGuiElement", at = @At("HEAD"), argsOnly = true)
	private GuiElementRenderState elyndra$voileForme(GuiElementRenderState e) { return Relief.sur(Voile.sur(e)); }
	@ModifyVariable(method = "addGlyphToCurrentLayer", at = @At("HEAD"), argsOnly = true)
	private GuiElementRenderState elyndra$lettre(GuiElementRenderState e) { return Relief.lettre(e); }
	@ModifyVariable(method = "addBlitToCurrentLayer", at = @At("HEAD"), argsOnly = true)
	private BlitRenderState elyndra$voileImage(BlitRenderState e) { return Voile.sur(e); }
	@ModifyVariable(method = "addText", at = @At("HEAD"), argsOnly = true)
	private GuiTextRenderState elyndra$voileTexte(GuiTextRenderState e) { GuiTextRenderState t = Voile.sur(e); Relief.texte(t); return t; }
}
