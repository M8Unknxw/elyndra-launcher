package fr.elyndra.client;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.PoseStack;
import fr.elyndra.client.mixin.GuiGraphicsAccessor;
import fr.elyndra.client.mixin.TableauAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.jspecify.annotations.Nullable;

/** Dessine un modèle en relief (Modele3D) dans une image à part, deux fois plus fine que l'écran, puis la pose dans le menu : bords lisses, et rien ne sort de son cadre. */
final class Vitrine3D extends PictureInPictureRenderer<Vitrine3D.Etat> {
	private static final int FIN = 2;
	private static final RenderPipeline COULEURS = tuyau("vitrine", false), OMBRE = tuyau("vitrine_ombre", true);
	private static @Nullable Vitrine3D la;

	/** x0 à y1 : en pixels de l'écran ; pose les ramène aux points de l'interface. */
	record Etat(Modele3D.Sujet sujet, int x0, int y0, int x1, int y1, double tour, double pente, float scale, int couleur, boolean ombre, Matrix3x2fc pose, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override public @Nullable ScreenRectangle scissorArea() { return null; }
	}

	private static RenderPipeline tuyau(String nom, boolean ombre) {
		RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GUI_TEXTURED_SNIPPET).withLocation(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "pipeline/" + nom))
			.withFragmentShader(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "core/vitrine")).withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA));
		if (ombre) b.withShaderDefine("OMBRE");
		return b.build();
	}

	static void preparer() { PictureInPictureRendererRegistry.register(c -> la = new Vitrine3D()); }

	static void poser(GuiGraphicsExtractor g, Modele3D.Sujet s, int x, int y, int w, int h, double tour, double pente, double echelle, int teinte, double alpha) {
		if (w <= 0 || h <= 0 || alpha < .01) return;
		Matrix3x2f p = new Matrix3x2f(g.pose());
		int c = (int) Math.round(255 * Math.min(1, alpha)) << 24 | (teinte == 0 ? 0xFFFFFF : teinte & 0xFFFFFF);
		((GuiGraphicsAccessor) g).elyndra$etat().addPicturesInPictureState(new Etat(s, x, y, x + w, y + h, tour, pente, (float) echelle, c, teinte != 0, p, new ScreenRectangle(x, y, w, h).transformMaxBounds(p)));
	}

	/** Rend ses images à la carte graphique : le menu est fermé. */
	static void liberer() {
		if (la == null) return;
		TableauAccessor t = (TableauAccessor) la;
		if (t.elyndra$image() == null) return;
		t.elyndra$vue().close(); t.elyndra$image().close(); t.elyndra$vueFond().close(); t.elyndra$fond().close();
		t.elyndra$vue(null); t.elyndra$image(null); t.elyndra$vueFond(null); t.elyndra$fond(null);
	}

	/** Pour les essais : images dessinées, temps passé (ns), et si l'image est encore en mémoire. */
	static long dessins, temps;
	static boolean garde() { return la != null && ((TableauAccessor) la).elyndra$image() != null; }

	@Override
	public void prepare(Etat e, GuiRenderState g, FeatureRenderDispatcher f, int echelle) {
		long t = System.nanoTime();
		super.prepare(e, g, f, FIN);
		temps += System.nanoTime() - t;
		dessins++;
	}
	@Override
	protected void renderToTexture(Etat e, PoseStack p, SubmitNodeCollector c) {
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		p.last().pose().scale(1, 1, .5F);                                        // moins profond, sans toucher à la lumière : un grand modèle vu de près n'est pas coupé
		e.sujet.dessiner(p, c, e.tour, e.pente);
	}
	@Override
	protected void blitTexture(Etat e, GuiRenderState g) {
		g.addBlitToCurrentLayer(new BlitRenderState(e.ombre ? OMBRE : COULEURS, TextureSetup.singleTexture(((TableauAccessor) this).elyndra$vue(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
			e.pose, e.x0, e.y0, e.x1, e.y1, 0F, 1F, 1F, 0F, e.couleur, null, null));
	}
	@Override protected float getTranslateY(int h, int echelle) { return h / 2F; }
	@Override public Class<Etat> getRenderStateClass() { return Etat.class; }
	@Override protected String getTextureLabel() { return "elyndra modele"; }
}
