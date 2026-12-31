package fr.elyndra.client;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.stream.IntStream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Le pinceau des sorts : des images posées dans le monde, face à la caméra, en ruban, en cercle ou couchées sur le relief.
 * Une image, un paquet : quel que soit le nombre de sorts, il part au plus une douzaine de paquets par image affichée.
 * Les matières viennent de outils/sorts.py. Les réglages de dessin sont ceux des yeux lumineux du jeu (core/entity), que les packs de shaders savent lire.
 */
final class SortsDessin {
	private SortsDessin() {}

	private static RenderPipeline tuyau(String nom, BlendFunction b) {
		return RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET).withLocation(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "pipeline/" + nom)).withVertexShader("core/entity").withFragmentShader("core/entity")
			.withShaderDefine("EMISSIVE").withShaderDefine("NO_OVERLAY").withShaderDefine("NO_CARDINAL_LIGHTING").withBindGroupLayout(BindGroupLayouts.SAMPLER0).withColorTargetState(new ColorTargetState(b)).withCull(false)
			.withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS).withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).build();
	}
	private static final RenderPipeline LUMIERE = tuyau("sorts_lumiere", BlendFunction.LIGHTNING), MATIERE = tuyau("sorts_matiere", BlendFunction.TRANSLUCENT);
	/**
	 * Avec un pack de shaders, Iris ne dessine que ce qu'il connaît : sans cette déclaration, les sorts seraient invisibles. On lui dit « comme les yeux qui brillent » (EYES).
	 * Son interface publique (assignPipeline) choisit d'après le format des sommets et tombe sur un programme sans rapport : couleurs fausses. On copie donc le réglage du jeu, et
	 * l'interface publique ne sert que si cette copie n'existe plus. Tout est appelé par son nom : le mod ne dépend pas d'Iris.
	 */
	static void preparer() {
		if (!FabricLoader.getInstance().isModLoaded("iris")) return;
		try {
			var copier = Class.forName("net.irisshaders.iris.pipeline.IrisPipelines").getMethod("copyPipeline", RenderPipeline.class, RenderPipeline.class);
			copier.invoke(null, RenderPipelines.EYES, LUMIERE); copier.invoke(null, RenderPipelines.EYES, MATIERE);
			ElyndraClient.LOG.info("[Sorts] Iris dessine les sorts comme des yeux qui brillent");
			return;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) { ElyndraClient.LOG.info("[Sorts] copie refusée par Iris ({}), on passe par son interface", e.toString()); }
		try {
			Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), prog = Class.forName("net.irisshaders.iris.api.v0.IrisProgram");
			Object iris = api.getMethod("getInstance").invoke(null), yeux = prog.getField("EMISSIVE_ENTITIES").get(null); var dire = api.getMethod("assignPipeline", RenderPipeline.class, prog);
			dire.invoke(iris, LUMIERE, yeux); dire.invoke(iris, MATIERE, yeux);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) { ElyndraClient.LOG.warn("[Sorts] Iris ne les connaît pas : avec des shaders, les sorts risquent de ne pas se voir ({})", e.toString()); }
	}
	private static @Nullable Method enCours; private static @Nullable Object iris; private static boolean cherche;
	/** Un pack de shaders est actif en ce moment. */
	private static boolean shaders() {
		if (!cherche) { cherche = true; if (FabricLoader.getInstance().isModLoaded("iris")) try { Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"); iris = api.getMethod("getInstance").invoke(null); enCours = api.getMethod("isShaderPackInUse"); } catch (ReflectiveOperationException | LinkageError e) { enCours = null; } }
		try { return enCours != null && (boolean) enCours.invoke(iris); } catch (ReflectiveOperationException e) { return false; }
	}
	/** Les packs de shaders amplifient la lumière (elle déborde, puis blanchit) : la même couleur, plus profonde et moins forte. */
	private static int[] profonde(Couche c, int[] k) {
		boolean feu = c == Couche.FEU || c == Couche.FLAMME || c == Couche.BOOM || c == Couche.LAVE, lumiere = c.tuyau == LUMIERE; double p = lumiere ? 1.7 : 2.1, fort = lumiere ? .52 : 1;
		int[] t = new int[256]; for (int i = 0; i < 256; i++) t[i] = (int) Math.round(255 * Math.pow(i / 255.0, p));
		for (int i = 0; i < k.length; i++) { int q = k[i], ro = t[q >> 16 & 255], ve = t[q >> 8 & 255], bl = t[q & 255]; if (feu) { ve = ve * 170 / 255; bl = bl * 95 / 255; } k[i] = (int) ((q >>> 24) * fort) << 24 | ro << 16 | ve << 8 | bl; }
		return k;
	}
	private static final int CLAIR = 15728880;

	/** Un paquet de quatre-points d'une même image. Dessinés dans cet ordre : ce qui cache, puis ce qui éclaire. */
	enum Couche {
		ROCHE("roche", null, false, false), SOL("sol", MATIERE, false, false), ENCRE_FEU("cercle_feu", MATIERE, false, false), ENCRE_LUMIERE("cercle_lumiere", MATIERE, false, false), FUMEE("fumee", MATIERE, false, true), BOOM("explosion", MATIERE, false, true), FLAMME("feu", MATIERE, false, true),
		LAVE("sol", LUMIERE, false, false), VEINE("roche", LUMIERE, false, false), FEU("feu", LUMIERE, false, false), RUBAN("rubans", LUMIERE, true, false), CERCLE_FEU("cercle_feu", LUMIERE, false, false), CERCLE_LUMIERE("cercle_lumiere", LUMIERE, false, false),
		FORME("formes", LUMIERE, false, false);
		private final String image; private final @Nullable RenderPipeline tuyau; private final boolean boucle, trie;
		private @Nullable RenderType type;
		float[] p = new float[20 * 64]; int[] c = new int[4 * 64]; int n;
		Couche(String image, @Nullable RenderPipeline tuyau, boolean boucle, boolean trie) { this.image = image; this.tuyau = tuyau; this.boucle = boucle; this.trie = trie; }
		RenderType type() {
			if (type == null) {
				Identifier id = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/sorts/" + image + ".png");
				var b = RenderSetup.builder(tuyau == null ? RenderPipelines.ENTITY_CUTOUT : tuyau).withTexture("Sampler0", id, () -> boucle ? RenderSystem.getSamplerCache().getRepeat(FilterMode.LINEAR) : RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
				if (tuyau == null) b = b.useLightmap().useOverlay();
				type = RenderType.create("elyndra_sorts_" + name().toLowerCase(java.util.Locale.ROOT), b.createRenderSetup());
			}
			return type;
		}
		void coin(double x, double y, double z, double u, double v, int coul) {
			if (n == c.length) { p = Arrays.copyOf(p, p.length * 2); c = Arrays.copyOf(c, c.length * 2); }
			int i = n * 5; p[i] = (float) x; p[i + 1] = (float) y; p[i + 2] = (float) z; p[i + 3] = (float) u; p[i + 4] = (float) v; c[n++] = coul;
		}
	}
	private static final int MAX = 12000;                                  // coins par paquet : au-delà, le reste attend l'image suivante
	static boolean plein(Couche c) { return c.n > MAX; }

	/** La caméra : tout est compté depuis elle. Ses axes : à droite, en haut, devant. */
	static double cx, cy, cz; static float dx, dy, dz, hx, hy, hz, fx, fy, fz;
	static void camera(net.minecraft.client.Camera q) {
		var o = q.position(); cx = o.x; cy = o.y; cz = o.z;
		var l = q.leftVector(); dx = -l.x(); dy = -l.y(); dz = -l.z();
		var h = q.upVector(); hx = h.x(); hy = h.y(); hz = h.z();
		var f = q.forwardVector(); fx = f.x(); fy = f.y(); fz = f.z();
	}

	static int coul(int rvb, double a) { return (int) (Math.clamp(a, 0, 1) * 255) << 24 | rvb & 0xFFFFFF; }
	static int melange(int a, int b, double k) {
		k = Math.clamp(k, 0, 1); int r = 0;
		for (int s = 0; s <= 16; s += 8) r |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * k) << s;
		return r;
	}

	// ------------------------------------------------------------------ les gestes

	/** Une image face à la caméra, tournée de r. n : la case, dans une planche de k par k. t : son côté, en blocs. */
	static void face(Couche c, int n, int k, double x, double y, double z, double t, double r, int coul) {
		if (coul >>> 24 < 2 || t <= 0 || plein(c)) return;
		x -= cx; y -= cy; z -= cz;
		if (x * fx + y * fy + z * fz < -t) return;                            // derrière nous
		double co = Math.cos(r) * t / 2, si = Math.sin(r) * t / 2, u0 = (n % k) / (double) k, v0 = (n / k) / (double) k, e = 1.0 / k, b = .002 / k;
		double ax = dx * co + hx * si, ay = dy * co + hy * si, az = dz * co + hz * si, bx = hx * co - dx * si, by = hy * co - dy * si, bz = hz * co - dz * si;
		c.coin(x - ax + bx, y - ay + by, z - az + bz, u0 + b, v0 + b, coul); c.coin(x - ax - bx, y - ay - by, z - az - bz, u0 + b, v0 + e - b, coul);
		c.coin(x + ax - bx, y + ay - by, z + az - bz, u0 + e - b, v0 + e - b, coul); c.coin(x + ax + bx, y + ay + by, z + az + bz, u0 + e - b, v0 + b, coul);
	}
	static void forme(int n, double x, double y, double z, double t, double r, int coul) { face(Couche.FORME, n, 4, x, y, z, t, r, coul); }

	/** Une image étirée d'un point à un autre, large de l, toujours de face autour de son axe. La tête est en b. */
	static void trait(Couche c, int n, int k, double x0, double y0, double z0, double x1, double y1, double z1, double l, int coul) {
		if (coul >>> 24 < 2 || plein(c)) return;
		x0 -= cx; y0 -= cy; z0 -= cz; x1 -= cx; y1 -= cy; z1 -= cz;
		double ax = x1 - x0, ay = y1 - y0, az = z1 - z0, mx = (x0 + x1) / 2, my = (y0 + y1) / 2, mz = (z0 + z1) / 2;
		double nx = ay * mz - az * my, ny = az * mx - ax * mz, nz = ax * my - ay * mx, q = Math.sqrt(nx * nx + ny * ny + nz * nz);
		if (q < 1e-6) return;
		q = l / 2 / q; nx *= q; ny *= q; nz *= q;
		double u0 = (n % k) / (double) k, v0 = (n / k) / (double) k, e = 1.0 / k;
		c.coin(x1 + nx, y1 + ny, z1 + nz, u0, v0, coul); c.coin(x1 - nx, y1 - ny, z1 - nz, u0, v0 + e, coul); c.coin(x0 - nx, y0 - ny, z0 - nz, u0 + e, v0 + e, coul); c.coin(x0 + nx, y0 + ny, z0 + nz, u0 + e, v0, coul);
	}

	/** Un ruban qui suit des points (x, y, z, demi-largeur, présence) ; bande : 0 flamme, 1 soie, 2 éclair, 3 cœur ; pas : longueur de l'image en blocs ; glisse : son défilement. */
	static void ruban(int bande, double[][] q, double pas, double glisse, int ca, int cb) {
		Couche c = Couche.RUBAN;
		if (q.length < 2 || plein(c)) return;
		double long_ = 0, v0 = bande / 4.0 + .004, v1 = (bande + 1) / 4.0 - .004; double[] a = null; int coulA = 0;
		for (int i = 0; i < q.length; i++) {
			double[] m = q[i], av = q[Math.max(0, i - 1)], ap = q[Math.min(q.length - 1, i + 1)];
			double tx = ap[0] - av[0], ty = ap[1] - av[1], tz = ap[2] - av[2], x = m[0] - cx, y = m[1] - cy, z = m[2] - cz;
			double nx = ty * z - tz * y, ny = tz * x - tx * z, nz = tx * y - ty * x, d = Math.sqrt(nx * nx + ny * ny + nz * nz);
			if (d < 1e-7) { nx = hx; ny = hy; nz = hz; d = 1; }
			d = m[3] / d; if (i > 0) long_ += Math.sqrt(sq(m[0] - q[i - 1][0]) + sq(m[1] - q[i - 1][1]) + sq(m[2] - q[i - 1][2]));
			double u = long_ / pas + glisse; int coul = coul(melange(ca, cb, i / (double) (q.length - 1)), m[4]);
			double[] b = { x + nx * d, y + ny * d, z + nz * d, x - nx * d, y - ny * d, z - nz * d, u };
			if (a != null) { c.coin(a[0], a[1], a[2], a[6], v0, coulA); c.coin(a[3], a[4], a[5], a[6], v1, coulA); c.coin(b[3], b[4], b[5], u, v1, coul); c.coin(b[0], b[1], b[2], u, v0, coul); }
			a = b; coulA = coul;
		}
	}
	static double sq(double x) { return x * x; }

	/** Deux axes en travers de n (déjà de longueur 1). */
	static double[] axes(double nx, double ny, double nz) {
		double ax, ay, az; if (Math.abs(ny) > .95) { ax = 1; ay = 0; az = 0; } else { ax = -nz; ay = 0; az = nx; }
		double d = Math.sqrt(ax * ax + ay * ay + az * az); ax /= d; ay /= d; az /= d;
		return new double[] { ax, ay, az, ny * az - nz * ay, nz * ax - nx * az, nx * ay - ny * ax };
	}
	/** Un cercle dans le vide, face à n. trace : la part déjà tracée ; le trait qui avance est plus vif. */
	/** La couleur sous la lumière : sans elle, un trait lumineux blanchit sur un ciel clair. */
	private static @Nullable Couche encre(Couche c) { return c == Couche.CERCLE_FEU ? Couche.ENCRE_FEU : c == Couche.CERCLE_LUMIERE ? Couche.ENCRE_LUMIERE : null; }
	static void cercle(Couche c, int n, int k, double x, double y, double z, double[] ax, double r, double angle, double trace, int rvb, double a) {
		if (a <= .01 || r <= 0 || trace <= 0 || plein(c)) return;
		Couche sous = encre(c); if (sous != null) { cercle(sous, n, k, x, y, z, ax, r, angle, trace, rvb, a * .85); a *= .75; }
		x -= cx; y -= cy; z -= cz;
		int seg = 40, fin = (int) Math.ceil(seg * Math.min(1, trace)); double e = 1.0 / k, uc = (n % k + .5) * e, vc = (n / k + .5) * e, tour = Math.PI * 2;
		for (int i = 0; i < fin; i++) {
			double a0 = i / (double) seg, a1 = Math.min(trace, (i + 1) / (double) seg); int c0 = trait(rvb, a, a0, trace), c1 = trait(rvb, a, a1, trace);
			double[] p0 = bordure(ax, a0 * tour, r, angle), p1 = bordure(ax, a1 * tour, r, angle); double b = e * .498;
			double u0 = uc + p0[3] * b, v0 = vc + p0[4] * b, u1 = uc + p1[3] * b, v1 = vc + p1[4] * b; int m = coul(rvb, a);
			c.coin(x, y, z, uc, vc, m); c.coin(x + p0[0], y + p0[1], z + p0[2], u0, v0, c0); c.coin(x + p1[0], y + p1[1], z + p1[2], u1, v1, c1); c.coin(x, y, z, uc, vc, m);
		}
	}
	private static int trait(int rvb, double a, double ici, double trace) { double v = trace >= 1.25 ? 0 : Math.exp(-Math.max(0, trace - ici) * 9); return coul(melange(rvb, 0xFFFFFF, v * .8), a * (1 + v)); }
	private static double[] bordure(double[] ax, double t, double r, double angle) {
		double c = Math.cos(t + angle) * r, s = Math.sin(t + angle) * r;
		return new double[] { ax[0] * c + ax[3] * s, ax[1] * c + ax[4] * s, ax[2] * c + ax[5] * s, Math.cos(t), Math.sin(t) };
	}

	/** Un voile en tube, debout ou le long de n : une bande de rubans enroulée. r0 au pied, r1 en haut ; défile vers le haut. */
	static void tube(int bande, double x, double y, double z, double[] ax, double nx, double ny, double nz, double r0, double r1, double h, double tour, double pas, double glisse, int rvb, double bas, double haut) {
		Couche c = Couche.RUBAN;
		if (plein(c) || Math.max(bas, haut) < .01) return;
		x -= cx; y -= cy; z -= cz; int seg = 20, et = 4;
		for (int j = 0; j < et; j++) {
			double f0 = j / (double) et, f1 = (j + 1) / (double) et, ra = r0 + (r1 - r0) * f0, rb = r0 + (r1 - r0) * f1; double pa = bas + (haut - bas) * f0, pb = bas + (haut - bas) * f1;
			for (int i = 0; i < seg; i++) {
				double t0 = tour + i * Math.PI * 2 / seg, t1 = tour + (i + 1) * Math.PI * 2 / seg, v0 = bande / 4.0 + .06 + .13 * vague(i, seg), v1 = bande / 4.0 + .06 + .13 * vague(i + 1, seg);
				double u0 = -f0 * h / pas + glisse, u1 = -f1 * h / pas + glisse;
				for (int q = 0; q < 4; q++) { double t = q == 0 || q == 1 ? t0 : t1, r = q == 0 || q == 3 ? ra : rb, l = q == 0 || q == 3 ? f0 * h : f1 * h, co = Math.cos(t), si = Math.sin(t), ex = ax[0] * co + ax[3] * si, ey = ax[1] * co + ax[4] * si, ez = ax[2] * co + ax[5] * si; co *= r; si *= r;
					double mx = x + nx * h / 2, my = y + ny * h / 2, mz = z + nz * h / 2, face = Math.abs(ex * mx + ey * my + ez * mz) / Math.max(.1, Math.sqrt(mx * mx + my * my + mz * mz)), doux = Math.min(1, face * face * 1.6);   // de profil, le voile s'efface : on n'en voit jamais le bord
					c.coin(x + ax[0] * co + ax[3] * si + nx * l, y + ax[1] * co + ax[4] * si + ny * l, z + ax[2] * co + ax[5] * si + nz * l, q == 0 || q == 3 ? u0 : u1, q < 2 ? v0 : v1, coul(rvb, (q == 0 || q == 3 ? pa : pb) * doux)); }
			}
		}
	}
	private static double vague(int i, int n) { return .5 - .5 * Math.cos(i * Math.PI * 8 / n); }

	// ------------------------------------------------------------------ le sol, avec son relief

	/** Le dessus des blocs autour d'un point : une case par colonne. Lu une fois ; ce qui est posé dessus épouse marches et creux. */
	static final class Relief {
		final double x, y, z, r; private final float[] cases; private final int n;
		Relief(ClientLevel m, double x, double y, double z, double r) {
			this.x = x; this.y = y; this.z = z; this.r = r = Math.min(r, 9);
			int x0 = (int) Math.floor(x - r), x1 = (int) Math.floor(x + r), z0 = (int) Math.floor(z - r), z1 = (int) Math.floor(z + r), k = 0; float[] q = new float[(x1 - x0 + 1) * (z1 - z0 + 1) * 3];
			BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(); int haut = (int) Math.floor(y + .3);
			for (int bx = x0; bx <= x1; bx++) for (int bz = z0; bz <= z1; bz++) {
				double ex = Math.max(0, Math.abs(bx + .5 - x) - .5), ez = Math.max(0, Math.abs(bz + .5 - z) - .5);
				if (ex * ex + ez * ez > r * r) continue;
				boolean libre = m.getBlockState(p.set(bx, haut + 2, bz)).getCollisionShape(m, p).isEmpty();
				for (int by = haut + 1; by >= haut - 3; by--) {
					VoxelShape s = m.getBlockState(p.set(bx, by, bz)).getCollisionShape(m, p);
					if (s.isEmpty()) { libre = true; continue; }
					if (libre) { q[k++] = bx; q[k++] = (float) (by + s.max(Direction.Axis.Y)); q[k++] = bz; }
					break;
				}
			}
			cases = q; n = k;
		}
		boolean vide() { return n == 0; }
		/** Pose l'image n (planche de k par k, lu et lv : la part de l'image) centrée ici, de rayon t. ecart : au-dessus du sol. trace : la part tracée, comme un cercle. */
		void poser(Couche c, int num, int kx, int ky, double t, double angle, double trace, double ecart, int rvb, double a) {
			if (a <= .01 || t <= 0 || plein(c)) return;
			Couche sous = encre(c); if (sous != null) { poser(sous, num, kx, ky, t, angle, trace, ecart, rvb, a * .8); a *= .8; }
			double co = Math.cos(angle) / t, si = Math.sin(angle) / t, eu = .5 / kx, ev = .5 / ky, uc = (num % kx + .5) / kx, vc = (num / kx + .5) / ky; double[][] s = new double[4][], w;
			for (int i = 0; i < n; i += 3) {
				double bx = cases[i], by = cases[i + 1], bz = cases[i + 2], ex = Math.max(0, Math.abs(bx + .5 - x) - .5), ez = Math.max(0, Math.abs(bz + .5 - z) - .5);
				if (ex * ex + ez * ez > t * t) continue;
				boolean dedans = true;
				for (int q = 0; q < 4; q++) { double px = bx + (q == 0 || q == 1 ? 0 : 1) - x, pz = bz + (q == 0 || q == 3 ? 0 : 1) - z, u = px * co + pz * si, v = pz * co - px * si; s[q] = new double[] { px, pz, u, v }; dedans &= Math.abs(u) <= 1 && Math.abs(v) <= 1; }
				w = dedans ? s : couper(s); if (w.length < 3) continue;
				double f = a * Math.clamp(1.25 - Math.abs(by - y) * .22, 0, 1), yy = by + ecart - cy;
				for (int q = 1; q + 1 < w.length; q += 2) for (double[] m : new double[][] { w[0], w[q], w[q + 1], w[Math.min(q + 2, w.length - 1)] }) {
					int coul = trace >= 1.25 ? SortsDessin.coul(rvb, f) : SortsDessin.trait(rvb, f * Math.clamp((trace - (Math.atan2(m[3], m[2]) / Math.PI / 2 + .5)) * 12 + 1, 0, 1), Math.atan2(m[3], m[2]) / Math.PI / 2 + .5, trace);
					c.coin(m[0] + x - cx, yy, m[1] + z - cz, uc + m[2] * eu * .996, vc + m[3] * ev * .996, coul);
				}
			}
		}
		/** Ce qui dépasse de l'image est coupé : sinon on verrait la case d'à côté. */
		private static double[][] couper(double[][] s) {
			for (int b = 0; b < 4; b++) {
				java.util.ArrayList<double[]> l = new java.util.ArrayList<>(8); int ax = b < 2 ? 2 : 3; double sg = b % 2 == 0 ? 1 : -1;
				for (int i = 0; i < s.length; i++) {
					double[] p = s[i], q = s[(i + 1) % s.length]; double dp = 1 - sg * p[ax], dq = 1 - sg * q[ax];
					if (dp >= 0) l.add(p);
					if (dp >= 0 != dq >= 0) { double k = dp / (dp - dq); l.add(new double[] { p[0] + (q[0] - p[0]) * k, p[1] + (q[1] - p[1]) * k, p[2] + (q[2] - p[2]) * k, p[3] + (q[3] - p[3]) * k }); }
				}
				s = l.toArray(new double[0][]); if (s.length < 3) break;
			}
			return s;
		}
	}

	// ------------------------------------------------------------------ la roche : une boule taillée, avec ses veines de lave

	private static final double[][][] TAILLES = new double[3][][];
	private static final int RX = 12, RY = 8;
	private static double[][] taille(int n) {
		if (TAILLES[n] == null) {
			double[][] q = new double[(RX + 1) * (RY + 1)][];
			for (int j = 0; j <= RY; j++) for (int i = 0; i <= RX; i++) {
				double t = (i % RX) * Math.PI * 2 / RX, p = j * Math.PI / RY, x = Math.sin(p) * Math.cos(t), y = Math.cos(p), z = Math.sin(p) * Math.sin(t);
				double r = 1 + .17 * Math.sin(x * 3.1 + n * 2.3) * Math.cos(z * 2.7 + n) + .13 * Math.sin(y * 5.3 + x * 4.1 + n * 1.7) + .08 * Math.sin(z * 8.3 + y * 6.7);
				q[j * (RX + 1) + i] = new double[] { x * r, y * r, z * r };
			}
			TAILLES[n] = q;
		}
		return TAILLES[n];
	}
	/** r : son rayon ; a, b : ses deux rotations ; lave : la force des veines ; lumiere : celle du monde à cet endroit. */
	static void roche(int modele, double x, double y, double z, double r, double a, double b, double lave) {
		if (plein(Couche.ROCHE)) return;
		double[][] q = taille(modele % 3); double ca = Math.cos(a), sa = Math.sin(a), cb = Math.cos(b), sb = Math.sin(b); x -= cx; y -= cy; z -= cz;
		double[][] w = new double[q.length][];
		for (int i = 0; i < q.length; i++) { double px = q[i][0] * ca - q[i][2] * sa, pz = q[i][0] * sa + q[i][2] * ca, py = q[i][1] * cb - pz * sb; pz = q[i][1] * sb + pz * cb; w[i] = new double[] { px * r + x, py * r + y, pz * r + z, py }; }
		int v = coul(0xFFFFFF, lave);
		for (int j = 0; j < RY; j++) for (int i = 0; i < RX; i++) {
			int[] k = { j * (RX + 1) + i, (j + 1) * (RX + 1) + i, (j + 1) * (RX + 1) + i + 1, j * (RX + 1) + i + 1 };
			for (int s = 0; s < 4; s++) {
				double[] m = w[k[s]]; double u = (i + (s > 1 ? 1 : 0)) / (double) RX, t = (j + (s == 1 || s == 2 ? 1 : 0)) / (double) RY; int o = (int) (150 + 105 * Math.clamp(.5 + .5 * m[3], 0, 1));
				Couche.ROCHE.coin(m[0], m[1], m[2], u * .498, t, 0xFF000000 | o << 16 | o << 8 | o);
				if (lave > .02) Couche.VEINE.coin(m[0] * .9985, m[1] * .9985, m[2] * .9985, .501 + u * .498, t, v);
			}
		}
	}

	// ------------------------------------------------------------------ l'envoi

	static int envoyes;
	static void vider() { for (Couche c : Couche.values()) c.n = 0; }
	static void envoyer(PoseStack pose, SubmitNodeCollector l, int lumiere) {
		envoyes = 0; int ordre = 1; boolean pack = shaders();
		for (Couche c : Couche.values()) {
			ordre++; int n = c.n / 4 * 4; if (n == 0) continue;
			envoyes += n / 4;
			int[] rang = c.trie ? trier(c, n / 4) : null; float[] p = Arrays.copyOf(c.p, n * 5); int[] k = pack && c != Couche.ROCHE ? profonde(c, Arrays.copyOf(c.c, n)) : Arrays.copyOf(c.c, n); int lum = c == Couche.ROCHE || c == Couche.FUMEE || c == Couche.SOL ? lumiere : CLAIR;
			l.order(ordre).submitCustomGeometry(pose, c.type(), (o, v) -> { for (int i = 0; i < n / 4; i++) { int q = rang == null ? i : rang[i]; for (int s = q * 4; s < q * 4 + 4; s++) sommet(o, v, p, s * 5, k[s], lum); } });
		}
	}
	private static void sommet(PoseStack.Pose o, VertexConsumer v, float[] p, int i, int c, int lum) { v.addVertex(o, p[i], p[i + 1], p[i + 2]).setColor(c).setUv(p[i + 3], p[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lum).setNormal(o, 0, 1, 0); }
	/** Le plus loin d'abord. */
	private static int[] trier(Couche c, int n) {
		double[] d = new double[n];
		for (int i = 0; i < n; i++) { int a = i * 20, b = a + 10; d[i] = sq(c.p[a] + c.p[b]) + sq(c.p[a + 1] + c.p[b + 1]) + sq(c.p[a + 2] + c.p[b + 2]); }
		return IntStream.range(0, n).boxed().sorted((a, b) -> Double.compare(d[b], d[a])).mapToInt(Integer::intValue).toArray();
	}
	static int lumiere(double x, double y, double z) {
		ClientLevel m = Minecraft.getInstance().level; if (m == null) return CLAIR;
		BlockPos p = BlockPos.containing(x, y, z);
		return Math.max(9, m.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p)) << 4 | m.getBrightness(net.minecraft.world.level.LightLayer.SKY, p) << 20;
	}
}
