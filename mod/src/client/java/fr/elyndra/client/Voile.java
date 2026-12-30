package fr.elyndra.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import fr.elyndra.client.mixin.GuiTextAccessor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.jspecify.annotations.Nullable;

/**
 * La visibilité d'un module ({@link Interface}) : pendant qu'il se dessine, tout ce qu'il pose devient plus transparent, du jeu comme du mod.
 * 1 : rien n'est touché (le cas de presque tout le monde). 0 : rien n'est posé, mais le module calcule quand même sa place, dont d'autres ont besoin.
 */
public final class Voile {
	private Voile() {}

	private static double part = 1;

	static double part() { return part; }
	/** Rend la valeur d'avant, à remettre après. */
	static double mettre(double p) { double a = part; part = Math.clamp(p, 0, 1); return a; }

	public static boolean rien() { return part <= 0; }
	/** Les objets en relief ne savent pas être transparents : presque effacé, un module s'en passe. */
	public static boolean sansObjets() { return part < .3; }

	private static int voiler(int c) { return (int) Math.round((c >>> 24) * part) << 24 | c & 0xFFFFFF; }

	public static GuiElementRenderState sur(GuiElementRenderState e) { return part >= 1 || part <= 0 ? e : new Forme(e, (float) part, e.pipeline() == RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA); }
	public static BlitRenderState sur(BlitRenderState e) {
		return part >= 1 || part <= 0 ? e : new BlitRenderState(e.pipeline(), e.textureSetup(), e.pose(), e.x0(), e.y0(), e.x1(), e.y1(), e.u0(), e.u1(), e.v0(), e.v1(), voiler(e.color()), e.scissorArea(), e.bounds());
	}
	public static GuiTextRenderState sur(GuiTextRenderState e) {
		if (part >= 1 || part <= 0) return e;
		GuiTextAccessor a = (GuiTextAccessor) (Object) e;
		return new GuiTextRenderState(a.elyndra$police(), a.elyndra$texte(), e.pose, a.elyndra$x(), a.elyndra$y(), voiler(a.elyndra$couleur()), voiler(a.elyndra$fond()), a.elyndra$ombre(), a.elyndra$vides(), e.scissor);
	}

	private record Forme(GuiElementRenderState e, float a, boolean multiplie) implements GuiElementRenderState {
		@Override public void buildVertices(VertexConsumer v) { e.buildVertices(new Filtre(v, a, multiplie)); }
		@Override public RenderPipeline pipeline() { return e.pipeline(); }
		@Override public TextureSetup textureSetup() { return e.textureSetup(); }
		@Override public @Nullable ScreenRectangle scissorArea() { return e.scissorArea(); }
		@Override public @Nullable ScreenRectangle bounds() { return e.bounds(); }
	}

	/** Les mêmes coins, une couleur plus transparente. multiplie : le rouge, le vert et le bleu portent déjà la transparence. */
	private record Filtre(VertexConsumer v, float a, boolean multiplie) implements VertexConsumer {
		@Override public VertexConsumer addVertex(float x, float y, float z) { v.addVertex(x, y, z); return this; }
		@Override public VertexConsumer setColor(int r, int g, int b, int q) {
			float m = multiplie ? a : 1;
			v.setColor(Math.round(r * m), Math.round(g * m), Math.round(b * m), Math.round(q * a));
			return this;
		}
		@Override public VertexConsumer setColor(int c) { return setColor(c >> 16 & 255, c >> 8 & 255, c & 255, c >>> 24); }
		@Override public VertexConsumer setUv(float x, float y) { v.setUv(x, y); return this; }
		@Override public VertexConsumer setUv1(int x, int y) { v.setUv1(x, y); return this; }
		@Override public VertexConsumer setUv2(int x, int y) { v.setUv2(x, y); return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { v.setNormal(x, y, z); return this; }
		@Override public VertexConsumer setLineWidth(float l) { v.setLineWidth(l); return this; }
	}
}
