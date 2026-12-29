package fr.elyndra.client;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import fr.elyndra.client.mixin.GuiGraphicsAccessor;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.zip.GZIPInputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.DynamicUniforms;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * Le dragon du logo, l'œuf, le nid et la fusée, sur la carte graphique. Les formes y sont envoyées une seule fois ; ensuite, à chaque image, seules les positions des morceaux changent.
 * Un modèle se dessine d'abord dans une petite image transparente ({@link Vue}), posée ensuite sur l'interface.
 */
final class DragonModele {
	record Forme(int sommet, int debut, int retourne, int combien) {}
	/** Un morceau à dessiner : quelle forme, où (matrice de 12 nombres), et s'il porte les fissures. trait : la forme qui sert au contour (null : sans contour). */
	record Morceau(Forme forme, @Nullable Forme trait, double[] m, boolean fissure) {}

	private static final RenderPipeline PLEIN = tuyau("dragon", false), TRAIT = tuyau("dragon_trait", true);
	private static @Nullable GpuBuffer sommets, indices;
	private static final Map<String, Forme> FORMES = new HashMap<>();
	private static boolean casse;
	static final double[][] GERMES = new double[9][3];

	private DragonModele() {}

	private static RenderPipeline tuyau(String nom, boolean trait) {
		Identifier s = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "core/dragon");
		RenderPipeline.Builder b = RenderPipeline.builder().withLocation(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "pipeline/" + nom)).withVertexShader(s).withFragmentShader(s)
			.withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION).withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
			.withDepthStencilState(DepthStencilState.DEFAULT).withCull(true).withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL));
		if (trait) b.withShaderDefine("TRAIT");
		return b.build();
	}

	static Forme forme(String nom) { return FORMES.get(nom); }

	/** Vrai quand le modèle est prêt. Un fichier abîmé ne casse pas le jeu : le dragon ne s'affiche pas, c'est tout. */
	static boolean pret() {
		if (sommets != null) return true;
		if (casse) return false;
		try { lire(); } catch (Exception e) { casse = true; ElyndraClient.LOG.warn("Le dragon ne se charge pas : {}", e.toString()); }
		return sommets != null;
	}

	private static void lire() throws Exception {
		try (DataInputStream f = new DataInputStream(new BufferedInputStream(new GZIPInputStream(Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon/modele.bin")))));
			ByteBufferBuilder tas = new ByteBufferBuilder(1 << 21)) {
			BufferBuilder b = new BufferBuilder(tas, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
			List<int[]> suites = new ArrayList<>();
			int n = f.readShort(), sommet = 0, total = 0;
			for (int i = 0; i < n; i++) {
				String nom = new String(f.readNBytes(f.readUnsignedByte()), java.nio.charset.StandardCharsets.UTF_8);
				int v = f.readInt(), t = f.readInt();
				for (int j = 0; j < v; j++) {
					float x = f.readShort() / 1000F, y = f.readShort() / 1000F, z = f.readShort() / 1000F, nx = f.readByte() / 127F, ny = f.readByte() / 127F, nz = f.readByte() / 127F;
					int r = f.readUnsignedByte(), g = f.readUnsignedByte(), bl = f.readUnsignedByte(), creux = f.readUnsignedByte(), propre = f.readUnsignedByte(), fente = f.readUnsignedByte();
					b.addVertex(x, y, z).setUv(propre / 255F, fente / 255F).setColor(r, g, bl, creux).setNormal(nx, ny, nz);
				}
				int[] s = new int[t];
				for (int j = 0; j < t; j++) s[j] = f.readInt();
				suites.add(s);
				FORMES.put(nom, new Forme(sommet, total, total + t, t));
				sommet += v;
				total += 2 * t;
			}
			f.readShort();
			for (double[] g : GERMES) for (int k = 0; k < 3; k++) g[k] = f.readShort() / 1000.0;
			ByteBuffer o = MemoryUtil.memAlloc(total * 4);
			try (MeshData m = b.buildOrThrow()) {
				for (int[] s : suites) {
					for (int k : s) o.putInt(k);
					for (int k = 0; k < s.length; k += 3) o.putInt(s[k]).putInt(s[k + 2]).putInt(s[k + 1]);
				}
				o.flip();
				indices = RenderSystem.getDevice().createBuffer(() -> "Elyndra : dragon, faces", GpuBuffer.USAGE_INDEX, o);
				sommets = RenderSystem.getDevice().createBuffer(() -> "Elyndra : dragon", GpuBuffer.USAGE_VERTEX, m.vertexBuffer());
			} finally { MemoryUtil.memFree(o); }
		}
	}

	/** Comment on le regarde : pixels par unité, distance de l'œil, éclairage du feu, brume du lointain. */
	record Regard(double echelle, double distance, double trait, double fis, int fente, int fond, double feu, int teinteFeu, double fx, double fy, double fz, int brume, double partBrume) {}

	private static Vector4f v4(int c, double w) { return new Vector4f((c >> 16 & 255) / 255F, (c >> 8 & 255) / 255F, (c & 255) / 255F, (float) w); }

	/** Une petite image où l'on dessine un modèle. */
	static final class Vue {
		private final String nom;
		private int l, h;
		private @Nullable GpuTexture couleur, fond;
		private @Nullable GpuTextureView vCouleur, vFond;
		private final Projection projection = new Projection();
		private @Nullable ProjectionMatrixBuffer matrice;

		Vue(String nom) { this.nom = nom; }

		void fermer() {
			if (couleur == null) return;
			vCouleur.close(); vFond.close(); couleur.close(); fond.close(); matrice.close();
			couleur = null; fond = null; vCouleur = null; vFond = null; matrice = null; l = h = 0;
		}

		private void taille(int nl, int nh) {
			if (couleur != null && nl == l && nh == h) return;
			fermer();
			l = nl; h = nh;
			var d = RenderSystem.getDevice();
			couleur = d.createTexture(() -> "Elyndra : " + nom, GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, l, h, 1, 1);
			fond = d.createTexture(() -> "Elyndra : " + nom + ", profondeur", GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_COPY_DST, GpuFormat.D32_FLOAT, l, h, 1, 1);
			vCouleur = d.createTextureView(couleur);
			vFond = d.createTextureView(fond);
			matrice = new ProjectionMatrixBuffer("Elyndra : " + nom);
			projection.setupOrtho(-1000F, 1000F, l, h, true);
		}

		/** Dessine. tl, th : la taille de l'image ; mx, my : où tombe le milieu du modèle ; pente : la caméra regarde un peu d'en haut. */
		void dessiner(int tl, int th, double mx, double my, double pente, Regard r, List<Morceau> liste) {
			taille(tl, th);
			DynamicUniforms.Transform[] t = new DynamicUniforms.Transform[liste.size()];
			double c = Math.cos(pente), s = Math.sin(pente);
			Matrix4f sans = params(r, 0), avec = params(r, r.fis);
			Vector4f csans = new Vector4f(0, (float) r.feu, (float) mx, (float) my), cavec = new Vector4f((float) r.fis, (float) r.feu, (float) mx, (float) my);
			Vector3f lum = new Vector3f((float) r.fx, (float) r.fy, (float) r.fz);
			for (int i = 0; i < t.length; i++) {
				Morceau q = liste.get(i);
				double[] m = q.m;
				Matrix4f k = new Matrix4f(
					(float) m[0], (float) (m[4] * c - m[8] * s), (float) (m[4] * s + m[8] * c), 0,
					(float) m[1], (float) (m[5] * c - m[9] * s), (float) (m[5] * s + m[9] * c), 0,
					(float) m[2], (float) (m[6] * c - m[10] * s), (float) (m[6] * s + m[10] * c), 0,
					(float) m[3], (float) (m[7] * c - m[11] * s), (float) (m[7] * s + m[11] * c), 1);
				t[i] = new DynamicUniforms.Transform(k, q.fissure ? cavec : csans, lum, q.fissure ? avec : sans);
			}
			GpuBufferSlice[] u = t.length == 0 ? new GpuBufferSlice[0] : RenderSystem.getDynamicUniforms().writeTransforms(t);
			GpuBufferSlice proj = matrice.getBuffer(projection);
			try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "Elyndra : " + nom, vCouleur, Optional.<Vector4fc>of(new Vector4f(0, 0, 0, 0)), vFond, OptionalDouble.of(RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE))) {
				for (int passe = 0; passe < 2; passe++) {
					if (passe == 1 && r.trait <= 0) break;
					p.setPipeline(passe == 0 ? PLEIN : TRAIT);
					p.setUniform("Projection", proj);
					p.setVertexBuffer(0, sommets.slice());
					p.setIndexBuffer(indices, IndexType.INT);
					for (int i = 0; i < t.length; i++) {
						Morceau q = liste.get(i);
						Forme f = passe == 0 ? q.forme : q.trait;
						if (f == null) continue;
						double[] m = q.m;
						boolean miroir = m[0] * (m[5] * m[10] - m[6] * m[9]) - m[1] * (m[4] * m[10] - m[6] * m[8]) + m[2] * (m[4] * m[9] - m[5] * m[8]) < 0;
						p.setUniform("DynamicTransforms", u[i]);
						p.drawIndexed(f.combien, 1, miroir != (passe == 1) ? f.retourne : f.debut, f.sommet, 0);
					}
				}
			}
		}

		private static Matrix4f params(Regard r, double fis) {
			return new Matrix4f(v4(r.fente, r.echelle), v4(r.fond, r.distance), v4(r.teinteFeu, r.trait), v4(r.brume, r.partBrume));
		}

		/** Pose l'image (ou son coin en haut à gauche, de pl sur ph pixels) sur l'interface. */
		void poser(GuiGraphicsExtractor g, double x, double y, double tl, double th, int pl, int ph, double alpha) {
			if (vCouleur == null || alpha <= .004) return;
			int a = (int) Math.round(255 * Math.min(1, alpha));
			g.pose().pushMatrix();
			g.pose().translate((float) x, (float) y);
			g.pose().scale((float) (tl / pl), (float) (th / ph));
			((GuiGraphicsAccessor) g).elyndra$etat().addGuiElement(new BlitRenderState(RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
				TextureSetup.singleTexture(vCouleur, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)), new Matrix3x2f(g.pose()), 0, 0, pl, ph, 0F, pl / (float) l, 1F, 1F - ph / (float) h, a << 24 | a << 16 | a << 8 | a, null));
			g.pose().popMatrix();
		}
	}
}
