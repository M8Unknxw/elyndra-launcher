package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.JsonOps;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.TagValueInput;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Une vitrine : le vrai modèle d'une monture, d'un familier, d'un insecte ou d'un poisson, dans la fiche d'un menu (Compagnons, Collection du profil). Il tourne lentement ;
 * on le prend à la souris pour le tourner, la molette rapproche. Une vitrine par menu, un seul modèle dessiné à la fois (Vitrine3D), et plus rien quand le menu se ferme.
 *
 * Le jeu a déjà chaque morceau, dans le pack du serveur. Le serveur dit comment les assembler, à la demande et un modèle à la fois : {"modele": {"x", "r", "g": "os" | "objets" | "vivant", ...}}.
 * Tant que rien n'est arrivé, ou si un morceau manque au pack, l'icône du menu reste.
 *
 * Repère : celui de Blockbench, en blocs ; la créature regarde le nord (-z), et nous sommes au nord d'elle.
 */
final class Modele3D {
	private static final double DEPART = 32, HAUTEUR = 13, VITESSE = 20, REPRISE = 2500, ZOOM = 2.6;
	private static final int GARDES = 24, OS_MAX = 120;

	/** Ce qui se dessine. Ses points servent au cadrage : {distance à l'axe, hauteur}, autour de son milieu. */
	abstract static class Sujet {
		private final List<double[]> points = new ArrayList<>();
		double x, y, z, rayon;
		abstract void poser(PoseStack p, SubmitNodeCollector c);

		/** Place le milieu, d'après tous ses points. */
		void cadrer(List<Vector3f> l) {
			if (l.isEmpty()) throw new IllegalStateException("modèle vide");
			double[] a = { 1e9, 1e9, 1e9 }, b = { -1e9, -1e9, -1e9 };
			for (Vector3f v : l) for (int i = 0; i < 3; i++) { a[i] = Math.min(a[i], v.get(i)); b[i] = Math.max(b[i], v.get(i)); }
			x = (a[0] + b[0]) / 2; y = (a[1] + b[1]) / 2; z = (a[2] + b[2]) / 2;
			for (Vector3f v : l) { double r = Math.hypot(v.x - x, v.z - z); rayon = Math.max(rayon, r); points.add(new double[] { r, Math.abs(v.y - y) }); }
		}
		/** Pixels par bloc, pour qu'il tienne en entier quel que soit le côté qu'il montre. */
		double echelle(double l, double h, double pente) {
			double c = Math.cos(Math.toRadians(pente)), s = Math.abs(Math.sin(Math.toRadians(pente))), haut = 1e-3;
			for (double[] p : points) haut = Math.max(haut, p[1] * c + p[0] * s);
			return Math.min(l * .47 / Math.max(1e-3, rayon), h * .47 / haut);
		}
		final void dessiner(PoseStack p, SubmitNodeCollector c, double tour, double pente) {
			p.mulPose(new Quaternionf().rotateZ((float) Math.PI).rotateX((float) Math.toRadians(-pente)).rotateY((float) Math.toRadians(tour)));
			p.translate(-x, -y, -z);
			poser(p, c);
		}
	}

	/**
	 * Des modèles du pack attachés les uns aux autres. Chaque os tourne autour de son pivot, dans le repère de son parent ; le milieu du modèle (8, 8, 8) est sur le pivot.
	 * decale et tourne sont ceux du repos : une animation n'aurait qu'à donner les siens à {@link #ranger}.
	 */
	static class Assemblage extends Sujet {
		record Os(@Nullable ItemStack objet, ItemStackRenderState etat, int parent, Vector3f pivot, Vector3f tourne, Vector3f decale, float grossi) {}
		final List<Os> os = new ArrayList<>();
		/** Ce qu'un geste ajoute à chaque os : {rotation x y z en degrés, déplacement x y z en pixels, taille x y z}. Nul : la pose du repos. */
		float @Nullable [][] gestes;
		final List<Matrix4f> places = new ArrayList<>();

		void ajouter(@Nullable Identifier modele, int parent, Vector3f pivot, Vector3f tourne, Vector3f decale, double taille) {
			ItemStack s = null;
			if (modele != null) {
				if (Minecraft.getInstance().getResourceManager().getResource(modele.withPath(p -> "items/" + p + ".json")).isEmpty()) throw new Absent(modele.toString());
				s = new ItemStack(Items.PAPER);
				s.set(DataComponents.ITEM_MODEL, modele);
			}
			os.add(new Os(s, new ItemStackRenderState(), parent, pivot, tourne, decale, (float) (1 / taille)));
			places.add(new Matrix4f());
		}
		/** Où est chaque os. tourne : en degrés, x puis y puis z ; decale : en pixels. */
		void ranger() {
			for (int i = 0; i < os.size(); i++) {
				Os o = os.get(i);
				Matrix4f m = places.get(i);
				Vector3f p = new Vector3f(o.pivot);
				if (o.parent >= 0) { m.set(places.get(o.parent)); p.sub(os.get(o.parent).pivot); } else m.identity();
				float[] q = gestes == null ? RIEN : gestes[i];
				m.translate(p.add(o.decale).add(q[3], q[4], q[5]).div(16)).rotateZYX((float) Math.toRadians(o.tourne.z + q[2]), (float) Math.toRadians(o.tourne.y + q[1]), (float) Math.toRadians(o.tourne.x + q[0]));
				if (q[6] != 1 || q[7] != 1 || q[8] != 1) m.scale(q[6], q[7], q[8]);
			}
		}
		private static final float[] RIEN = { 0, 0, 0, 0, 0, 0, 1, 1, 1 };
		/** Tous ses points, tels qu'ils sont rangés maintenant. */
		List<Vector3f> coins() {
			List<Vector3f> l = new ArrayList<>();
			for (int i = 0; i < os.size(); i++) {
				Os o = os.get(i);
				if (o.objet == null) continue;
				lire(o);
				Matrix4f m = new Matrix4f(places.get(i)).scale(o.grossi);
				o.etat.visitExtents(v -> l.add(m.transformPosition(new Vector3f(v))));
			}
			return l;
		}
		Assemblage finir() {
			List<Vector3f> l = new ArrayList<>();
			double[] plein = os.size() == 1 ? plate(os.get(0)) : null;
			if (plein != null) {                                                 // elle montre son bon côté au sud ; on la cadre sur ce qui est dessiné, pas sur ses bords vides
				os.get(0).tourne.y += 180;
				ranger();
				for (int i = 0; i < 4; i++) l.add(places.get(0).transformPosition(new Vector3f((float) plein[i % 2 * 2], (float) plein[i / 2 * 2 + 1], 0)));
				cadrer(l);
				return this;
			}
			ranger();
			l.addAll(coins());
			cadrer(l);
			return this;
		}
		/** Une image plate épaissie par le jeu : ses bords dessinés {x0, y0, x1, y1}. null : un modèle en relief. */
		private static double @Nullable [] plate(Os o) {
			lire(o);
			boolean[] relief = { false };
			o.etat.visitExtents(v -> relief[0] |= Math.abs(v.z()) > .035);
			return relief[0] ? null : Dessins.plein(o.objet.get(DataComponents.ITEM_MODEL).toString());
		}
		private static void lire(Os o) { Minecraft mc = Minecraft.getInstance(); mc.getItemModelResolver().updateForTopItem(o.etat, o.objet, ItemDisplayContext.NONE, mc.level, null, 0); }
		@Override
		void poser(PoseStack p, SubmitNodeCollector c) {
			for (int i = 0; i < os.size(); i++) {
				Os o = os.get(i);
				if (o.objet == null) continue;
				lire(o);                                                         // à chaque image, comme le jeu : le pack peut être rechargé
				p.pushPose();
				p.mulPose(places.get(i));
				p.scale(o.grossi, o.grossi, o.grossi);
				o.etat.submit(p, c, 15728880, OverlayTexture.NO_OVERLAY, 0);
				p.popPose();
			}
		}
	}

	/** Une créature du jeu, avec sa robe et sa selle. Elle n'entre jamais dans le monde : ni son, ni particule, ni mouvement. */
	private static final class Vivant extends Sujet {
		private final EntityRenderState etat;

		@SuppressWarnings({ "unchecked", "rawtypes" })
		Vivant(Identifier type, JsonObject robe) {
			Minecraft mc = Minecraft.getInstance();
			Entity e = BuiltInRegistries.ENTITY_TYPE.getOptional(type).orElseThrow(() -> new Absent(type.toString())).create(mc.level, EntitySpawnReason.LOAD);
			if (!(e instanceof Mob m)) throw new Absent(type.toString());
			if (JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, robe) instanceof CompoundTag t) m.load(TagValueInput.create(ProblemReporter.DISCARDING, mc.level.registryAccess(), t));
			float face = m instanceof EnderDragon || type.getPath().equals("nautilus") ? 0 : 180;      // ces deux-là sont dessinés à l'envers des autres
			m.setId(-7_700_002);                                                 // comme le double du profil : un numéro que le monde n'utilise pas
			m.setSilent(true);
			if (mc.player != null) m.setPos(mc.player.position());
			m.setYRot(face); m.yRotO = face; m.yBodyRot = face; m.yBodyRotO = face; m.yHeadRot = face; m.yHeadRotO = face;
			m.setXRot(0); m.xRotO = 0;
			var rendu = mc.getEntityRenderDispatcher().getRenderer(m);
			etat = mc.getEntityRenderDispatcher().extractEntity(m, 1F);
			etat.lightCoords = 15728880; etat.shadowPieces.clear(); etat.outlineColor = 0;
			List<Vector3f> l = new ArrayList<>();
			if (rendu instanceof LivingEntityRenderer r) {
				PoseStack p = new PoseStack();
				p.mulPose(new Quaternionf().rotateY((float) Math.toRadians(180 - face)));
				p.scale(-1, -1, 1);
				p.translate(0, -1.501F, 0);
				((Model) r.getModel()).setupAnim(etat);
				r.getModel().root().getExtentsForGui(p, v -> l.add(new Vector3f((org.joml.Vector3fc) v)));
			} else for (float a : new float[] { -1, 1 }) { l.add(new Vector3f(9 * a, -.5F, 0)); l.add(new Vector3f(0, 5, 9 * a)); }      // le dragon
			cadrer(l);
		}
		@Override void poser(PoseStack p, SubmitNodeCollector c) { Minecraft.getInstance().getEntityRenderDispatcher().submit(etat, new CameraRenderState(), 0, 0, 0, p, c); }
	}

	/** Un morceau que ce pack n'a pas (encore) : ce n'est pas un message abîmé, l'icône reste, c'est tout. */
	private static final class Absent extends RuntimeException { Absent(String s) { super(s, null, false, false); } }

	// ------------------------------------------------------------------ lire ce que le serveur dit

	private static double reel(JsonElement e, double max) { double d = e.getAsDouble(); if (!(Math.abs(d) <= max)) throw new IllegalStateException("nombre " + d); return d; }
	private static Vector3f trois(JsonArray a, int i, double max) { return new Vector3f((float) reel(a.get(i), max), (float) reel(a.get(i + 1), max), (float) reel(a.get(i + 2), max)); }
	private static String nom(JsonObject o, String k) { String s = EcranMenu.mot(o, k, 120); if (!s.matches("[a-z0-9_.:/-]+") || Identifier.tryParse(s) == null) throw new IllegalStateException(k); return s; }

	private static Sujet lire(JsonObject o) {
		switch (EcranMenu.mot(o, "g", 20)) {
			case "os" -> { return os(o, new Assemblage()).finir(); }
			case "objets" -> {
				Assemblage a = new Assemblage();
				for (JsonElement e : EcranMenu.liste(o, "l", 12)) {
					JsonObject q = e.getAsJsonObject();
					a.ajouter(Identifier.parse(nom(q, "m")), -1, new Vector3f(), q.has("t") ? trois(q.getAsJsonArray("t"), 0, 3600) : new Vector3f(), new Vector3f(), 1);
				}
				return a.finir();
			}
			case "vivant" -> { return new Vivant(Identifier.parse(nom(o, "e")), o.getAsJsonObject("n")); }
			default -> throw new IllegalStateException("g");
		}
	}

	/** Les os d'un modèle ModelEngine, dans a. */
	static <A extends Assemblage> A os(JsonObject o, A a) {
		String m = nom(o, "m");
		for (JsonElement e : EcranMenu.liste(o, "os", OS_MAX)) {
			JsonArray q = e.getAsJsonArray();
			String n = q.get(0).getAsString();
			int parent = q.get(1).getAsInt();
			double taille = reel(q.get(8), 1);
			if (!n.matches("[a-z0-9_.-]{0,80}") || parent < -1 || parent >= a.os.size() || taille < .01) throw new IllegalStateException("os");
			a.ajouter(n.isEmpty() ? null : Identifier.fromNamespaceAndPath("modelengine", m + "/" + n), parent, trois(q, 2, 2000), trois(q, 5, 3600), q.size() > 9 ? trois(q, 9, 2000) : new Vector3f(), taille);
		}
		return a;
	}
	static boolean manque(RuntimeException e) { return e instanceof Absent; }

	/** Un modèle seul, hors d'un menu (Annonces). Nul : un morceau manque à ce pack. Abîmé : une erreur. */
	static @Nullable Sujet seul(JsonObject o) { try { return lire(o); } catch (Absent e) { return null; } }

	// ------------------------------------------------------------------ demander, garder

	private final EcranMenu ecran;
	/** null : demandé, ou impossible à montrer. */
	private final Map<String, @Nullable Sujet> sujets = new LinkedHashMap<>();
	private final Map<String, int[]> demandes = new HashMap<>();
	private final Map<String, Long> demandeA = new HashMap<>();
	private long derniere;

	Modele3D(EcranMenu ecran) { this.ecran = ecran; }

	/** Une réponse du serveur. Abîmée : une erreur, et rien n'a changé. */
	void recevoir(JsonObject o) {
		String k = EcranMenu.nombre(o, "r", 0, 9) + ":" + EcranMenu.mot(o, "x", 80);
		if (!demandes.containsKey(k)) return;                                    // rien demandé
		Sujet s;
		try { s = lire(o); } catch (Absent e) { ElyndraClient.LOG.debug("Pas de modèle 3D pour {} : {}", k, e.getMessage()); s = null; demandes.get(k)[0] = 9; }
		sujets.put(k, s);
		if (sujets.size() > GARDES) sujets.keySet().removeIf(q -> !q.equals(k) && !q.equals(courant) && sujets.size() > GARDES);
		demandeA.remove(k);
	}
	/** Pas plus de quatre demandes par seconde, et deux essais par modèle. */
	private void demander(String k, int r, String id) {
		long t = Echange.maintenant();
		int[] n = demandes.computeIfAbsent(k, q -> new int[1]);
		if (n[0] >= 2 || t - derniere < 250 || t - demandeA.getOrDefault(k, -10_000L) < 3000) return;
		n[0]++;
		derniere = t;
		demandeA.put(k, t);
		JsonObject o = new JsonObject();
		o.addProperty("x", id);
		o.addProperty("r", r);
		Menus.demander(ecran.menu, "modele", o);
	}
	void fermer() { sujets.clear(); vu = null; if (actif == this) actif = null; Vitrine3D.liberer(); }

	// ------------------------------------------------------------------ montrer

	private String courant = "", groupe = "";
	private @Nullable Sujet vu;
	private double tour = DEPART, pente = HAUTEUR, zoom = 1, zoomVoulu = 1, elan, fondu;
	private boolean saisi, dessus;
	private double sx, sy;
	private long touche, avant, choisiA;

	/**
	 * Dessine le modèle de id dans ce rectangle (pixels de l'écran), ou l'icône s'il n'est pas prêt. animal : tant qu'il ne change pas (une autre robe du même cheval), on garde l'angle.
	 * teinte : 0 en couleurs ; sinon une silhouette de cette couleur, pour ce qu'on n'a pas encore.
	 */
	void dessiner(GuiGraphicsExtractor g, String animal, int rayon, String id, int x, int y, int w, int h, int teinte, Runnable icone) {
		long t = Echange.maintenant();
		double dt = Math.clamp((t - avant) / 1000.0, 0, .1);
		avant = t;
		actif = this;
		String k = rayon + ":" + id;
		if (!k.equals(courant)) {
			courant = k; choisiA = t;
			if (!animal.equals(groupe)) { groupe = animal; vu = null; fondu = sujets.get(k) != null ? 1 : 0; tour = DEPART; pente = rayon == 2 ? 36 : HAUTEUR;      // un insecte se regarde d'un peu plus haut
				 zoom = zoomVoulu = 1; elan = 0; touche = 0; saisi = false; }
		}
		Sujet s = id.isEmpty() ? null : sujets.get(k);
		if (s != null) vu = s;
		else {
			if (!id.isEmpty()) demander(k, rayon, id);
			if (t - choisiA > 1200) vu = null;                                      // l'ancienne robe ne reste pas à la place de la nouvelle
		}
		s = vu;
		if (s == null) { fondu = 0; icone.run(); return; }

		fondu = Math.min(1, fondu + dt / .18);
		if (fondu < 1) { double v = Voile.mettre(Voile.part() * (1 - fondu)); try { icone.run(); } finally { Voile.mettre(v); } }
		dessus = ecran.dessus(x, y, w, h);
		bouger(t, dt, w);
		double e = s.echelle(w, h, pente) * zoom;
		Vitrine3D.poser(g, s, x, y, w, h, tour, pente, e, teinte, fondu * Voile.part());
		mesures = new double[] { tour, pente, zoom, e, fondu, x, y, w, h };
		indice(g, t, x + Suivi.p(15), y + Suivi.p(21));
	}

	private void bouger(long t, double dt, int w) {
		if (saisi) {
			double dx = (ecran.mx - sx) * 230 / w, dy = (ecran.my - sy) * 200 / w;
			sx = ecran.mx; sy = ecran.my;
			tour += dx; pente = Math.clamp(pente + dy, -15, 55);
			elan = dt > 0 ? elan * .6 + Math.clamp(dx / dt, -400, 400) * .4 : elan;
			touche = t;
			if (Math.abs(dx) + Math.abs(dy) > .5) appris();
		} else {
			tour += elan * dt;
			elan *= Math.exp(-5 * dt);
			double r = touche == 0 ? 1 : Math.clamp((t - touche - REPRISE) / 1200.0, 0, 1);
			tour += VITESSE * r * r * (3 - 2 * r) * dt;
		}
		if (tour > 360 || tour < 0) tour = ((tour % 360) + 360) % 360;
		// des butées douces : on les dépasse à peine, puis ça revient
		double borne = Math.clamp(zoomVoulu, 1, ZOOM);
		zoomVoulu = borne + (zoomVoulu - borne) * Math.exp(-7 * dt);
		zoom += (zoomVoulu - zoom) * (1 - Math.exp(-14 * dt));
	}
	/** Un appui de la souris dessus. */
	void saisir() { if (vu == null) return; saisi = true; elan = 0; sx = ecran.mx; sy = ecran.my; touche = Echange.maintenant(); }
	void lacher() { if (saisi) { saisi = false; touche = Echange.maintenant(); } }
	/** Vrai : la molette était pour lui. */
	boolean molette(double v) {
		if (vu == null || !dessus || v == 0 || Echange.maintenant() - avant > 300) return false;
		zoomVoulu = Math.clamp(zoomVoulu * Math.pow(1.18, Math.signum(v)), .9, ZOOM * 1.08);
		touche = Echange.maintenant();
		return true;
	}

	// ------------------------------------------------------------------ l'indice de la première fois

	private static @Nullable Boolean connu;
	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-modele3d.txt"); }
	/** « Glisse pour tourner », tant que le joueur ne l'a jamais fait. */
	private void indice(GuiGraphicsExtractor g, long t, int x, int y) {
		if (connu == null) connu = Files.exists(fichier());
		if (connu || fondu < 1) return;
		double a = Math.clamp((t - choisiA - 500) / 500.0, 0, 1);
		double v = Voile.mettre(Voile.part() * a);
		try { Tera.texte(g, EcranMenu.tr("modele3d.indice"), Suivi.LETTRE, x, y, Tera.PALE); } finally { Voile.mettre(v); }
	}
	private static void appris() {
		if (connu != null && connu) return;
		connu = true;
		try { Files.writeString(fichier(), "Le joueur sait tourner les modèles des menus.\n"); } catch (java.io.IOException e) { ElyndraClient.LOG.debug("config/elyndra-modele3d.txt", e); }
	}

	// ------------------------------------------------------------------ pour les essais

	private static @Nullable Modele3D actif;
	private double[] mesures = new double[9];
	/** {tour, pente, zoom, pixels par bloc, fondu, x, y, l, h} du modèle à l'écran ; null : aucun. */
	static double @Nullable [] essai() { return actif == null || actif.vu == null ? null : actif.mesures.clone(); }
	static void essaiNouveau() { connu = false; }
	static void essaiTourner(double tour, double pente) { if (actif == null) return; actif.tour = tour; actif.pente = pente; actif.elan = 0; actif.touche = Echange.maintenant() + 60_000; }
}
