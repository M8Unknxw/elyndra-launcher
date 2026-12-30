package fr.elyndra.client;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.elyndra.client.mixin.GuiGraphicsAccessor;
import fr.elyndra.client.mixin.TableauAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.PictureInPictureRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * L'ombre lumineuse : le personnage avec un cosmétique qu'il n'a pas encore. Il est dessiné deux fois : entier, en vraies couleurs ; puis l'objet seul, dans une autre image, avec la
 * profondeur de la première, donc seulement là où on le voit. Le mélange (core/ombre) met l'ombre à la place exacte de l'objet : plat, en couches, translucide ou lumineux, c'est pareil.
 */
class Ombre extends PictureInPictureRenderer<Ombre.Etat> {
	private static final RenderPipeline TUYAU = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION).withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
		.withLocation(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "pipeline/ombre")).withVertexShader(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "core/ombre")).withFragmentShader(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "core/ombre"))
		.withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)).withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS).build();
	private static final long TOUR = 5200, PASSAGE = 1900, ATTENTE = 350;
	private static @Nullable Ombre la;

	/**
	 * Ce qu'on voit à cet instant. couleur : la rareté ; vrai : de 0 (ombre) à 1 (vraies couleurs) ; reflet : son chemin, de 0 à 1 ; souffle : de 0 à 1 ; fixe : rien ne bouge ;
	 * haut, bas : où est l'objet dans le cadre ; mesure : pixels par mesure.
	 */
	record Moment(int couleur, double vrai, double reflet, double souffle, boolean fixe, double haut, double bas, double mesure) {}
	/** sansTete : l'objet est une peau entière, dont on laisse voir le visage. */
	record Etat(AvatarRenderState tout, AvatarRenderState seul, boolean sansTete, Moment moment, Vector3f decale, Quaternionf tourne, Quaternionf penche, int x0, int y0, int x1, int y1, float scale, Matrix3x2fc pose, ScreenRectangle bounds) implements PictureInPictureRenderState {
		@Override public @Nullable ScreenRectangle scissorArea() { return null; }
	}

	static void preparer() { PictureInPictureRendererRegistry.register(c -> la = new Ombre()); }

	/** Comme GuiGraphicsExtractor.entity, avec l'objet seul en plus. */
	static void poser(GuiGraphicsExtractor g, AvatarRenderState tout, AvatarRenderState seul, boolean sansTete, Moment m, float echelle, Vector3f decale, Quaternionf tourne, Quaternionf penche, int x0, int y0, int x1, int y1) {
		tout.lightCoords = seul.lightCoords = 15728880;
		Matrix3x2f p = new Matrix3x2f();
		((GuiGraphicsAccessor) g).elyndra$etat().addPicturesInPictureState(new Etat(tout, seul, sansTete, m, decale, tourne, penche, x0, y0, x1, y1, echelle, p, new ScreenRectangle(x0, y0, x1 - x0, y1 - y0)));
	}

	/** Les reflets du jeu coupés dans ses réglages d'accessibilité : rien ne bouge ici non plus. */
	static boolean fixe() { var o = Minecraft.getInstance().options; return o.glintSpeed().get() <= 0 || o.glintStrength().get() <= 0; }
	/** Le chemin du reflet, depuis que l'objet est choisi : un passage doux, puis un long repos. */
	static double reflet(long depuis) {
		if (fixe()) return 0;
		double t = Math.clamp((double) Math.floorMod(depuis - ATTENTE, TOUR) / PASSAGE, 0, 1);
		return depuis < ATTENTE ? 0 : t * t * (3 - 2 * t);
	}
	static double souffle(long depuis) { return fixe() ? .6 : .5 - .5 * Math.cos(depuis / 4200.0 * Math.PI * 2); }

	// ------------------------------------------------------------------ l'image de l'objet seul

	private @Nullable GpuTexture image;
	private @Nullable GpuTextureView vue;
	private final SubmitNodeStorage objets = new SubmitNodeStorage();
	private @Nullable FeatureRenderDispatcher dessinateur;
	private int echelle;

	/** Pour les essais : images dessinées, temps passé (ns), et si les images sont encore en mémoire. */
	static long dessins, temps;
	static boolean garde() { return la != null && (la.image != null || ((TableauAccessor) la).elyndra$image() != null); }

	@Override
	public void prepare(Etat e, GuiRenderState g, FeatureRenderDispatcher f, int n) {
		long t = System.nanoTime();
		dessinateur = f; echelle = n;
		super.prepare(e, g, f, n);
		temps += System.nanoTime() - t;
		dessins++;
	}
	@Override protected void renderToTexture(Etat e, PoseStack p, SubmitNodeCollector c) { dessiner(e, e.tout, p, c); }
	private static void dessiner(Etat e, AvatarRenderState s, PoseStack p, SubmitNodeCollector c) {
		Minecraft mc = Minecraft.getInstance();
		mc.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
		p.translate(e.decale.x, e.decale.y, e.decale.z);
		p.mulPose(e.tourne);
		CameraRenderState o = new CameraRenderState();
		o.orientation = e.penche.conjugate(new Quaternionf()).rotateY((float) Math.PI);
		mc.getEntityRenderDispatcher().submit(s, o, 0, 0, 0, p, c);
	}

	@Override
	protected void blitTexture(Etat e, GuiRenderState g) {
		TableauAccessor t = (TableauAccessor) this;
		int w = t.elyndra$image().getWidth(0), h = t.elyndra$image().getHeight(0);
		if (image == null || image.getWidth(0) != w || image.getHeight(0) != h) {
			jeter();
			image = RenderSystem.getDevice().createTexture(() -> "Elyndra : l'objet seul", GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, w, h, 1, 1);
			vue = RenderSystem.getDevice().createTextureView(image);
		}
		RenderSystem.getDevice().createCommandEncoder().clearColorTexture(image, GuiRenderer.CLEAR_COLOR);
		var tete = e.sansTete && Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(e.seul) instanceof LivingEntityRenderer<?, ?, ?> r && r.getModel() instanceof PlayerModel m ? m.head : null;
		RenderSystem.outputColorTextureOverride = vue;
		RenderSystem.outputDepthTextureOverride = t.elyndra$vueFond();
		RenderSystem.getModelViewStack().pushMatrix();
		if (tete != null) tete.visible = false;
		try {
			PoseStack p = new PoseStack();
			p.translate(w / 2F, h / 2F, 0);
			float k = echelle * e.scale;
			p.scale(k, k, -k);
			dessiner(e, e.seul, p, objets);
			dessinateur.renderAllFeatures(objets);
		} finally {
			if (tete != null) tete.visible = true;
			RenderSystem.getModelViewStack().popMatrix();
			RenderSystem.outputColorTextureOverride = null;
			RenderSystem.outputDepthTextureOverride = null;
		}
		g.addGlyphToCurrentLayer(new Toile(e, new TextureSetup(t.elyndra$vue(), vue, null, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), null)));
	}

	private record Toile(Etat e, TextureSetup textureSetup) implements GuiElementRenderState {
		@Override
		public void buildVertices(VertexConsumer v) { coin(v, e.x0, e.y0, 0, 1); coin(v, e.x0, e.y1, 0, 0); coin(v, e.x1, e.y1, 1, 0); coin(v, e.x1, e.y0, 1, 1); }
		private void coin(VertexConsumer v, int x, int y, float a, float b) {
			Moment m = e.moment;
			v.addVertexWith2DPose(e.pose, x, y).setColor(0xFF000000 | m.couleur).setUv(a, b).setUv1(dix(m.vrai), dix(m.reflet)).setUv2(dix(m.haut), dix(m.bas))
				.setNormal((float) ((m.fixe ? -1 : 1) * (.02 + .98 * Math.clamp(m.souffle, 0, 1))), (float) Math.clamp(m.mesure / 8, 0, 1), 0);
		}
		private static int dix(double d) { return (int) Math.round(Math.clamp(d, 0, 1) * 10000); }
		@Override public RenderPipeline pipeline() { return TUYAU; }
		@Override public @Nullable ScreenRectangle scissorArea() { return null; }
		@Override public @Nullable ScreenRectangle bounds() { return e.bounds; }
	}

	private void jeter() { if (image != null) { vue.close(); image.close(); vue = null; image = null; } }
	/** Rend ses images à la carte graphique : le menu est fermé. */
	static void liberer() {
		if (la == null) return;
		la.jeter();
		TableauAccessor t = (TableauAccessor) la;
		if (t.elyndra$image() == null) return;
		t.elyndra$vue().close(); t.elyndra$image().close(); t.elyndra$vueFond().close(); t.elyndra$fond().close();
		t.elyndra$vue(null); t.elyndra$image(null); t.elyndra$vueFond(null); t.elyndra$fond(null);
	}
	@Override public void close() { jeter(); super.close(); }
	@Override protected float getTranslateY(int h, int n) { return h / 2F; }
	@Override public Class<Etat> getRenderStateClass() { return Etat.class; }
	@Override protected String getTextureLabel() { return "elyndra ombre"; }
}
