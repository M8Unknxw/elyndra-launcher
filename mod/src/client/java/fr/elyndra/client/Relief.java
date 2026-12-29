package fr.elyndra.client;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GlyphRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiTextRenderState;
import org.jspecify.annotations.Nullable;

/** La perspective : ce qui se dessine pendant qu'un plan est posé est tourné dans l'espace, formes, images et lettres. Sans plan, rien n'est touché. */
public final class Relief {
	private Relief() {}

	/** Un panneau tourné autour de la verticale x, vu à la distance d, l'œil à la hauteur y. avance : plus près du joueur. En points d'interface. */
	public record Plan(double x, double y, double d, double cos, double sin, double avance) {
		static Plan de(double x, double y, double d, double degres, double avance) { double a = Math.toRadians(degres); return new Plan(x, y, d, Math.cos(a), Math.sin(a), avance); }
		Plan vers(double plus) { return new Plan(x, y, d, cos, sin, avance + plus); }
		private double k(double px) { return d / Math.max(d * .2, d - (px - x) * sin - avance); }
		double px(double a) { return x + (a - x) * cos * k(a); }
		double py(double a, double b) { return y + (b - y) * k(a); }
		/** Le point du panneau qu'on voit là. */
		double[] inverse(double a, double b) { double o = a - x, u = o * (d - avance) / (d * cos + o * sin); return new double[] { x + u, y + (b - y) / k(x + u) }; }
	}

	private static @Nullable Plan plan;
	private static final Map<Object, Plan> textes = new IdentityHashMap<>();
	public static int lettres;

	static @Nullable Plan mettre(@Nullable Plan p) { Plan a = plan; plan = p; return a; }
	static @Nullable Plan plan() { return plan; }
	static void image() { textes.clear(); }

	public static GuiElementRenderState sur(GuiElementRenderState e) { return plan == null || e instanceof Penche ? e : new Penche(e, plan); }
	public static void texte(GuiTextRenderState e) { if (plan != null) textes.put(e.pose, plan); }
	public static GuiElementRenderState lettre(GuiElementRenderState e) {
		Plan p = textes.isEmpty() || !(e instanceof GlyphRenderState g) ? null : textes.get(g.pose());
		if (p == null) return e;
		lettres++;
		return new Penche(e, p);
	}

	private record Penche(GuiElementRenderState e, Plan p) implements GuiElementRenderState {
		@Override public void buildVertices(VertexConsumer v) { e.buildVertices(new Tourne(v, p)); }
		@Override public RenderPipeline pipeline() { return e.pipeline(); }
		@Override public TextureSetup textureSetup() {
			TextureSetup t = e.textureSetup();
			return t.texure0() == null ? t : new TextureSetup(t.texure0(), t.texure1(), t.texure2(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR), t.sampler1(), t.sampler2());
		}
		@Override public @Nullable ScreenRectangle scissorArea() { return e.scissorArea(); }
		/** La place d'avant et celle d'après : l'ordre des couches ne change pas. */
		@Override public @Nullable ScreenRectangle bounds() {
			ScreenRectangle b = e.bounds();
			if (b == null) return null;
			double x0 = b.left(), x1 = b.right(), y0 = b.top(), y1 = b.bottom();
			for (double a : new double[] { b.left(), b.right() }) { x0 = Math.min(x0, p.px(a)); x1 = Math.max(x1, p.px(a)); for (double c : new double[] { b.top(), b.bottom() }) { y0 = Math.min(y0, p.py(a, c)); y1 = Math.max(y1, p.py(a, c)); } }
			int l = (int) Math.floor(x0), h = (int) Math.floor(y0);
			return new ScreenRectangle(l, h, (int) Math.ceil(x1) - l, (int) Math.ceil(y1) - h);
		}
	}
	private record Tourne(VertexConsumer v, Plan p) implements VertexConsumer {
		@Override public VertexConsumer addVertex(float x, float y, float z) { v.addVertex((float) p.px(x), (float) p.py(x, y), z); return this; }
		@Override public VertexConsumer setColor(int r, int g, int b, int a) { v.setColor(r, g, b, a); return this; }
		@Override public VertexConsumer setColor(int c) { v.setColor(c); return this; }
		@Override public VertexConsumer setUv(float x, float y) { v.setUv(x, y); return this; }
		@Override public VertexConsumer setUv1(int x, int y) { v.setUv1(x, y); return this; }
		@Override public VertexConsumer setUv2(int x, int y) { v.setUv2(x, y); return this; }
		@Override public VertexConsumer setNormal(float x, float y, float z) { v.setNormal(x, y, z); return this; }
		@Override public VertexConsumer setLineWidth(float l) { v.setLineWidth(l); return this; }
	}
}
