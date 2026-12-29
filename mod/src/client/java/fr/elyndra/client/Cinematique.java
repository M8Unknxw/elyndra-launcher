package fr.elyndra.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * La cinématique des 50 et 250 votes : la nuit tombe, la caméra se lève derrière le joueur, et le dragon, géant, traverse le ciel, passe au-dessus de lui, fait un grand tour et plonge vers l'écran.
 * Tout est chez le joueur : le serveur ne sait rien, l'heure du vrai monde ne change pas, le personnage reste où il est et peut bouger.
 * Jamais en danger : créature hostile proche, coup reçu, chute, monture ou menu ouvert, la caméra ne part pas (ou revient aussitôt). S'accroupir la coupe.
 */
public final class Cinematique {
	/** Le vol dans le ciel, en secondes depuis le début de la scène. */
	static final double VOL = 2.3, PLONGE = 9.95;
	private static final double TAILLE = .36;                             // blocs par unité du modèle : vingt-deux blocs d'une aile à l'autre
	private static final double[][] CHEMIN = {                            // quand, puis à droite, en hauteur, devant (en blocs, depuis le joueur)
		{ 1.4, 46, 38, 112 }, { 2.3, 34, 33, 86 }, { 3.3, 10, 25, 54 }, { 4.2, -3, 17, 27 }, { 4.8, 0, 12, 7 }, { 5.3, 5, 13, -14 }, { 6.0, -14, 17, -20 }, { 6.7, -28, 16, 6 }, { 7.4, -18, 13, 29 }, { 8.1, 6, 14, 36 }, { 8.7, 19, 15, 28 }, { 9.2, 12, 11, 17 }, { 9.65, 3, 5.8, 5 }, { 9.95, 0, 2.6, -5 }, { 10.3, -2, 2, -16 } };
	private static final double[][] CAMERA = { { 1.1, 0, 0, 0 }, { 1.7, 0, .7, -2.6 }, { 3.0, 0, 1.3, -5.5 }, { 4.8, 0, -.7, -7 }, { 6.6, 2.2, .6, -7.5 }, { 8.4, -.6, .3, -6.8 }, { 9.8, 0, .2, -5 }, { 10.7, 0, .1, -2.4 }, { 11.1, 0, 0, 0 } };

	private static double t = -1, prise, bandes, nuit, retour, yaw, pitch, lacet0;
	private static boolean grande;
	private static boolean passee;                                        // le joueur a choisi de passer : la nuit reste pour les feux d'artifice
	private static boolean voulue, active;                                // la caméra est permise ; la scène tourne
	private static @Nullable Vec3 ancre;
	private static @Nullable CameraType avant;
	private static long vu;
	private static int coups;
	private static double coupA = -9, coupF;                                // le dernier coup d'ailes du dragon géant, et sa force

	private Cinematique() {}

	// ------------------------------------------------------------------ marche

	/** Peut-on prendre la caméra sans mettre le joueur en danger ? */
	private static boolean sure(Minecraft mc, boolean debut) {
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null || mc.gui.screen() != null || p.isPassenger() || p.isDeadOrDying() || p.isSleeping() || p.isSpectator() || p.hurtTime > 0 || mc.options.keyShift.isDown()) return false;
		if (!debut) return true;
		if (!p.onGround() || p.isInWater() || p.isInLava() || p.isOnFire() || coups > 0) return false;
		return mc.level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(16), e -> e instanceof Enemy && e.isAlive()).isEmpty();
	}

	/** Peut-on lui ouvrir une fenêtre sans le mettre en danger ? */
	static boolean tranquille(Minecraft mc) { return !Votes.occupe() && Votes.temps() < 0 && Votes.compteReste() < 0 && sure(mc, true); }

	static void commencer(boolean g) {
		Minecraft mc = Minecraft.getInstance();
		if (Sons.muet || mc.player == null) return;
		active = true;
		passee = false;
		grande = g;
		voulue = sure(mc, true);
		ancre = mc.player.position();
		lacet0 = mc.player.getYRot();
		yaw = lacet0;
		pitch = mc.player.getXRot();
		retour = 0;
	}

	/** À chaque image. temps : où en est la scène de la fête, ou -1 si elle ne joue pas. */
	static void image(double temps, double dt) {
		Minecraft mc = Minecraft.getInstance();
		vu = System.nanoTime();
		t = active ? temps : -1;
		if (active && temps < 0) { active = false; }
		if (voulue && (!active || !sure(mc, false))) { passee = active && mc.options.keyShift.isDown(); voulue = false; }
		double veut = voulue ? rampe(t, 1.3, 2.4) * (1 - rampe(t, 10.0, 11.0)) : 0;
		prise += Math.clamp(veut - prise, -dt / .45, dt / .5);
		if (voulue && veut < prise) prise = veut;
		double b = voulue ? rampe(t, 1.1, 2.0) * (1 - rampe(t, 10.2, 11.0)) : 0;
		bandes += Math.clamp(b - bandes, -dt / .4, dt / .4);
		// La nuit : elle tombe avec la caméra, reste pour les feux d'artifice, et le jour revient quand il repart. Le temps avance toujours, il ne recule jamais.
		boolean garde = active && t < 21.8 && (voulue || passee || t > 11 && nuit > .5);
		if (garde && retour == 0) nuit = Math.min(1, nuit + (t > 1 ? dt / 2.2 : 0));
		else if (nuit > 0) { retour += dt / 2.6; if (retour >= 1) nuit = retour = 0; }
		if (ancre != null && active && t > 0) viser(mc, dt);
		// Vue de dos seulement pendant qu'elle est prise : le corps du joueur se voit, sa main ne flotte pas devant l'écran
		double loin = 0;
		for (double x : courbe(CAMERA, Math.max(t, 0))) loin += x * x;
		boolean dehors = Math.sqrt(loin) * prise * prise * (3 - 2 * prise) > 1.15;   // tant que la caméra est dans sa tête, on reste dans ses yeux
		if (dehors && avant == null) { avant = mc.options.getCameraType(); mc.options.setCameraType(CameraType.THIRD_PERSON_BACK); }
		else if (!dehors && avant != null) rendre(mc);
	}

	private static void rendre(Minecraft mc) { if (avant != null) mc.options.setCameraType(avant); avant = null; }

	/** Tout s'arrête net (déconnexion). */
	static void oublier() { active = voulue = false; t = -1; coupA = -9; prise = bandes = nuit = retour = 0; ancre = null; filantes.clear(); rendre(Minecraft.getInstance()); }
	/** La scène est coupée : la caméra et le jour reviennent en douceur. */
	static void couper() { active = voulue = false; }

	/** Vingt fois par seconde : on se souvient des coups reçus, et le dragon laisse une traînée. */
	static void tic(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		if (mc.player.hurtTime > 0) coups = 160; else if (coups > 0) coups--;
		filantes(mc);
		if (!vole()) return;
		ClientLevel m = mc.level;
		double[] p = lieu(t), v = vitesse(t);
		double l = Math.hypot(v[0], v[2]) + 1e-6, rx = v[2] / l, rz = -v[0] / l;   // vers le bout de ses ailes
		for (int i = 0; i < 8; i++) {
			double s = i % 2 == 0 ? 6.2 : -6.2, u = i / 8.0 * .05, q = i > 5 ? 0 : 1;
			Particle e = mc.particleEngine.createParticle(ParticleTypes.END_ROD, p[0] + rx * s * q - v[0] * u + (m.getRandom().nextDouble() - .5) * .7, p[1] + 1.5 - v[1] * u + (m.getRandom().nextDouble() - .5) * .7, p[2] + rz * s * q - v[2] * u + (m.getRandom().nextDouble() - .5) * .7, 0, -.01, 0);
			if (e == null) continue;
			e.setLifetime(26 + m.getRandom().nextInt(22));
			e.scale(2.2F);
			if (e instanceof SimpleAnimatedParticle a) a.setColor(grande ? (i % 4 == 0 ? 0xFFD66B : i % 4 == 1 ? 0xC474FF : i % 4 == 2 ? 0xEBD8FF : 0x8C3CF5) : i % 2 == 0 ? 0xFFD66B : 0xFFF4D2);
		}
		if (t > 3.9 && t < 5.7 && t - coupA < .1 || t > 4.7 && t < 5.1) for (int i = 0; i < 14; i++) {                // le vent de ses ailes, au sol
			double a = m.getRandom().nextDouble() * Math.PI * 2, d = 1.2 + m.getRandom().nextDouble() * 2;
			m.addParticle(ParticleTypes.CLOUD, mc.player.getX() + Math.cos(a) * d, mc.player.getY() + .15, mc.player.getZ() + Math.sin(a) * d, Math.cos(a) * .35, .02, Math.sin(a) * .35);
		}
	}

	private static final java.util.List<double[]> filantes = new java.util.ArrayList<>();
	/** 250 votes : des étoiles filantes, tant que la nuit dure. */
	private static void filantes(Minecraft mc) {
		var h = mc.level.getRandom();
		if (active && grande && nuit() > .8 && t < 21 && ancre != null && h.nextInt(9) == 0) {
			double a = Math.toRadians(lacet0) + (h.nextDouble() - .5) * 2.4, d = 45 + h.nextDouble() * 35, s = h.nextBoolean() ? 1 : -1;
			filantes.add(new double[] { ancre.x - Math.sin(a) * d, ancre.y + 34 + h.nextDouble() * 22, ancre.z + Math.cos(a) * d, Math.cos(a) * 3.2 * s, -1.1, Math.sin(a) * 3.2 * s, 11 });
		}
		filantes.removeIf(f -> {
			for (int i = 0; i < 4; i++) {
				Particle p = mc.particleEngine.createParticle(ParticleTypes.END_ROD, f[0] + f[3] * i / 4, f[1] + f[4] * i / 4, f[2] + f[5] * i / 4, 0, 0, 0);
				if (p == null) continue;
				p.setLifetime(9 + i);
				p.scale(3.4F);
				if (p instanceof SimpleAnimatedParticle a) a.setColor(0xF4ECFF);
			}
			f[0] += f[3]; f[1] += f[4]; f[2] += f[5];
			return --f[6] <= 0;
		});
	}

	// ------------------------------------------------------------------ le chemin

	private static double rampe(double x, double a, double b) { double u = Math.clamp((x - a) / (b - a), 0, 1); return u * u * (3 - 2 * u); }

	/** Une courbe qui passe par tous les points sans s'arrêter. */
	private static double[] courbe(double[][] c, double x) {
		int n = c.length, i = 0;
		while (i < n - 2 && x > c[i + 1][0]) i++;
		double[] a = c[i], b = c[i + 1], r = new double[3];
		double d = b[0] - a[0], u = Math.clamp((x - a[0]) / d, 0, 1), u2 = u * u, u3 = u2 * u;
		for (int k = 1; k < 4; k++) {
			double va = i == 0 ? (b[k] - a[k]) / d : (b[k] - c[i - 1][k]) / (b[0] - c[i - 1][0]), vb = i == n - 2 ? (b[k] - a[k]) / d : (c[i + 2][k] - a[k]) / (c[i + 2][0] - a[0]);
			r[k - 1] = (2 * u3 - 3 * u2 + 1) * a[k] + (u3 - 2 * u2 + u) * d * va + (-2 * u3 + 3 * u2) * b[k] + (u3 - u2) * d * vb;
		}
		return r;
	}
	/** De « à droite, en haut, devant » au monde. */
	private static double[] monde(double[] c) {
		double a = Math.toRadians(lacet0), fx = -Math.sin(a), fz = Math.cos(a);
		return new double[] { c[0] * -fz + c[2] * fx, c[1], c[0] * fx + c[2] * fz };
	}

	/** La caméra suit-elle le grand vol ? Sinon il n'y a rien à y voir : le dragon vient tout de suite se poser devant l'écran (Dragon). */
	static boolean suivie() { return voulue; }

	static boolean vole() { return active && t >= VOL && t < PLONGE && ancre != null; }
	static double[] lieu(double x) { double[] m = monde(courbe(CHEMIN, x)); return new double[] { ancre.x + m[0], ancre.y + m[1], ancre.z + m[2] }; }
	private static double[] vitesse(double x) { double[] a = lieu(x - .04), b = lieu(x + .04); return new double[] { (b[0] - a[0]) / .08, (b[1] - a[1]) / .08, (b[2] - a[2]) / .08 }; }

	/** Comment il se tient : penché en avant, tourné, incliné dans le virage. */
	static double[] allure() {
		double[] v = vitesse(t), a = vitesse(t - .12), b = vitesse(t + .12);
		double cap = Math.atan2(v[0], v[2]), vire = Math.atan2(b[0], b[2]) - Math.atan2(a[0], a[2]);
		vire -= 2 * Math.PI * Math.round(vire / (2 * Math.PI));
		double monte = Math.atan2(v[1], Math.hypot(v[0], v[2]));
		return new double[] { Math.clamp(1.12 - monte * .9, .4, 1.9), cap, Math.clamp(-vire / .24 * .42, -1, 1) };
	}

	/** Où il est à l'écran : x, y, pixels par unité, distance de l'œil en unités (croquis de l × h points). Nul s'il est derrière la caméra. */
	static double @Nullable [] projeter(double l, double h) {
		var cam = Minecraft.getInstance().gameRenderer.mainCamera();
		double[] p = lieu(t);
		Vec3 c = cam.position();
		org.joml.Vector3f v = new org.joml.Vector3f((float) (p[0] - c.x), (float) (p[1] - c.y), (float) (p[2] - c.z));
		v.mulDirection(cam.getViewRotationMatrix(new org.joml.Matrix4f()));
		double z = -v.z;
		if (z < 2.2) return null;
		double f = h / 2 / Math.tan(Math.toRadians(cam.getFov()) / 2);
		return new double[] { l / 2 + v.x / z * f, h / 2 - v.y / z * f, f * TAILLE / z, z / TAILLE };
	}
	/** La rotation de la caméra, en matrice de 12 nombres. */
	static double[] regard() {
		org.joml.Matrix4f m = Minecraft.getInstance().gameRenderer.mainCamera().getViewRotationMatrix(new org.joml.Matrix4f());
		return new double[] { m.m00(), m.m10(), m.m20(), 0, m.m01(), m.m11(), m.m21(), 0, m.m02(), m.m12(), m.m22(), 0 };
	}

	// ------------------------------------------------------------------ la caméra

	private static void viser(Minecraft mc, double dt) {
		double vy = lacet0, vp = -24;
		if (t > VOL - .5 && t < 9.7 && mc.player != null) {
			double[] c = courbe(CHEMIN, Math.max(t, 1.4)), o = courbe(CAMERA, t);
			double dx = c[0] - o[0], dy = c[1] - o[1] - 1.6, dz = c[2] - o[2];
			if (dz > 4) { vy = lacet0 + Math.clamp(Math.toDegrees(Math.atan2(dx, dz)), -75, 75); vp = Math.clamp(-Math.toDegrees(Math.atan2(dy, Math.hypot(dx, dz))) * .82, -58, 4); }
			else { vy = yaw; vp = Math.max(pitch, -50); }                      // il est passé derrière : on ne se retourne pas, il va revenir
		} else if (t >= 9.7) { vy = lacet0; vp = -6; }
		double k = 1 - Math.exp(-dt * 5.5);
		yaw += (vy - yaw) * k;
		pitch += (vp - pitch) * k;
	}

	/** Il vient de donner un coup d'ailes : l'air pousse la caméra. */
	static void coup(double force) { coupA = t; coupF = Math.clamp(force, 0, 1.4); }

	/** Vrai quand la caméra est à nous. Si l'interface ne se dessine plus (F1), on la rend. */
	public static boolean prise() { return prise > .001 && ancre != null && System.nanoTime() - vu < 300_000_000L; }

	/** Place de la caméra : x, y, z, lacet, tangage. */
	public static double[] camera(Entity joueur, float part) {
		Vec3 e = joueur.getEyePosition(part);
		double w = prise * prise * (3 - 2 * prise);
		double[] o = monde(courbe(CAMERA, Math.max(t, 0)));
		Vec3 but = e.add(o[0], o[1], o[2]);
		if (but.distanceToSqr(e) > .01) {                                    // jamais dans un mur
			BlockHitResult r = joueur.level().clip(new ClipContext(e, but, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, joueur));
			if (r.getType() != HitResult.Type.MISS) but = e.add(r.getLocation().subtract(e).scale(.88));
		}
		Vec3 p = e.add(but.subtract(e).scale(w));
		double jy = joueur.getViewYRot(part), jp = joueur.getViewXRot(part), d = yaw - jy;
		d -= 360 * Math.round(d / 360);
		double x = System.nanoTime() / 1e9, s = (1.7 * Math.exp(-Math.pow((t - 4.95) / .38, 2)) + 1.5 * Math.exp(-Math.pow((t - 9.8) / .25, 2))) * w;
		double q = Math.max(0, t - coupA) / .11, pousse = q < 9 ? 1.5 * coupF * q * Math.exp(1 - q) * w : 0;
		return new double[] { p.x, p.y - pousse * .10, p.z, jy + d * w + s * Math.sin(x * 47), Math.clamp(jp + (pitch - jp) * w + s * Math.sin(x * 61 + 1) + pousse, -90, 90) };
	}

	/** 0 : rien, 1 : les bandes noires sont là et l'interface est cachée. */
	public static double bandes() { return bandes; }
	static double nuit() { return retour > 0 ? 1 - retour : nuit; }
	public static double temps() { return t; }
	/** Pour les essais. */
	public static String etat() { return "caméra " + Math.round(prise * 100) + " %, bandes " + Math.round(bandes * 100) + " %, nuit " + Math.round(nuit() * 100) + " %"; }

	/** De combien avancer l'heure affichée (chez le joueur seulement), pour que la nuit tombe puis que le jour revienne. */
	public static long decalage(long heure) {
		if (nuit <= 0) return 0;
		long jour = Math.floorMod(heure, 24000L), but = grande ? 18000 : 13150, o = jour > 13100 && jour < 22500 ? 0 : Math.floorMod(but - jour, 24000L);   // 250 : pleine nuit ; 50 : le soleil se couche, les premières étoiles sont là
		if (o == 0) return 0;
		double u = rampe(nuit, 0, 1), r = rampe(retour, 0, 1);
		return Math.round(o * u + (24000 - o) * r * (retour > 0 ? 1 : 0));
	}
}
