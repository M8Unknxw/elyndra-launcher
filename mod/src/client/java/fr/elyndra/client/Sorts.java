package fr.elyndra.client;

import static fr.elyndra.client.SortsDessin.coul;
import static fr.elyndra.client.SortsDessin.forme;
import static fr.elyndra.client.SortsDessin.melange;
import static fr.elyndra.client.SortsGrains.al;
import static fr.elyndra.client.SortsGrains.boule;
import static fr.elyndra.client.SortsGrains.grain;

import fr.elyndra.client.SortsDessin.Couche;
import fr.elyndra.client.SortsDessin.Relief;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Les sorts de la baguette, dessinés par le mod. Le serveur (ElyndraCore, SortsMod) dit ce qui part, d'où et vers où, sur elyndra:sorts ; dégâts, portée et cibles restent les siens.
 * On ne lui répond jamais rien. Un message abîmé est ignoré ; sans message, un sort finit de lui-même.
 */
public final class Sorts {
	static final int OCTETS_MAX = 128;
	private static final int EFFETS_MAX = 40;
	/** Par élément : feu, lumière, ombre, nature. */
	static final int[] VIVE = { 0xFF7A2E, 0x4FE6E0, 0xB05CFF, 0x6CCB4A }, CLAIRE = { 0xFFD15C, 0xFFF3A6, 0xE2B8FF, 0xD6FF9C }, SOMBRE = { 0x3A0E04, 0x0F3C48, 0x170826, 0x14300F };
	static final double TAU = Math.PI * 2;

	private Sorts() {}
	private static final List<Effet> effets = new ArrayList<>();
	private static long avant; private static double temps, dernier; private static int ignores;
	/** Pour les essais : l'instant choisi, en secondes (négatif : le vrai temps). */
	public static double essai = -1;

	private static boolean allege, lu; private static long luA;
	/** Relu deux fois par seconde : la question est posée pour chaque grain. */
	static boolean reduit() { long t = System.currentTimeMillis(); if (!lu || t - luA > 500) { lu = true; luA = t; allege = Reglages.oui("effets_reduits", false); } return allege; }
	/**
	 * La part des grains qui naissent. Elle s'adapte toute seule : si un sort fait tomber les images par seconde sous 75, il y en a moins ; dès que ça va mieux, ils reviennent.
	 * Les formes, les cercles et les rubans restent entiers : un sort se reconnaît toujours.
	 */
	static double finesse = 1; private static double lisse = 1 / 120.0;
	private static void adapter(double vrai) {
		if (essai >= 0) { finesse = 1; return; }
		if (vrai <= 0 || vrai > .5) return;
		lisse += (Math.min(vrai, .1) - lisse) * Math.min(1, vrai * 8);
		if (effets.isEmpty()) { finesse = Math.min(1, finesse + vrai * .5); return; }
		double ips = 1 / lisse; finesse = Math.clamp(finesse + (ips < 45 ? -1.6 : ips < 60 ? -.8 : ips < 75 ? -.3 : ips > 90 ? .25 : 0) * vrai, .30, 1);
	}
	static void preparer() {
		SortsDessin.preparer();
		LevelRenderEvents.END_EXTRACTION.register(Sorts::preparerImage);
		LevelRenderEvents.COLLECT_SUBMITS.register(Sorts::image);
	}
	/** Pour les essais : plus rien en cours. */
	public static void vider() { oublier(); }
	static void oublier() { effets.clear(); SortsGrains.oublier(); secousse = 0; }
	/** Pour les essais : sorts en cours, grains, messages ignorés, morceaux dessinés. */
	public static String etat() { return effets.size() + "|" + SortsGrains.nombre() + "|" + ignores + "|" + SortsDessin.envoyes; }

	private static long cout, images, pire;
	/** Pour les essais : temps du processeur par image, en microsecondes : en moyenne, au pire ; puis remis à zéro. */
	public static String couts() { String s = (images == 0 ? 0 : cout / images) + " us par image, au pire " + pire; cout = images = pire = 0; return s; }

	abstract static class Effet {
		final double t0 = temps; boolean fini;
		/** t : son âge, en secondes ; dt : depuis l'image d'avant. */
		abstract void image(ClientLevel m, double t, double dt, float part);
	}
	static void ajouter(Effet e) { if (effets.size() >= EFFETS_MAX) effets.removeFirst(); effets.add(e); }

	private static float partiel; private static @Nullable ClientLevel monde;
	private static void preparerImage(LevelExtractionContext c) { SortsDessin.camera(c.camera()); partiel = c.deltaTracker().getGameTimeDeltaPartialTick(false); }
	private static void image(LevelRenderContext c) {
		ClientLevel m = Minecraft.getInstance().level;
		if (m != monde) { oublier(); monde = m; }
		if (m == null) return;
		long ici = System.nanoTime();
		if (essai >= 0) temps = essai; else if (!Minecraft.getInstance().isPaused()) temps += Math.min(.1, (ici - avant) / 1e9);
		adapter((ici - avant) / 1e9); long debut = ici; avant = ici; double dt = Math.clamp(temps - dernier, 0, .1); dernier = temps;
		if (effets.isEmpty() && SortsGrains.nombre() == 0) return;
		SortsDessin.vider();
		for (int i = effets.size() - 1; i >= 0; i--) {
			Effet e = effets.get(i);
			try { e.image(m, temps - e.t0, dt, partiel); } catch (RuntimeException x) { e.fini = true; if (ignores++ < 3) ElyndraClient.LOG.warn("Sort : effet arrêté", x); }
			if (e.fini) effets.remove(e);
		}
		SortsGrains.avancer(m, dt, temps); SortsGrains.dessiner();
		SortsDessin.envoyer(c.poseStack(), c.submitNodeCollector(), SortsDessin.lumiere(SortsDessin.cx, SortsDessin.cy, SortsDessin.cz));
		long us = (System.nanoTime() - debut) / 1000; cout += us; images++; pire = Math.max(pire, us);
	}

	// ------------------------------------------------------------------ la secousse

	private static double secousse, secoueA;
	static void secouer(double x, double y, double z, double force) {
		if (!Reglages.oui("secousses", true) || reduit()) return;
		double d = Math.sqrt(SortsDessin.sq(x - SortsDessin.cx) + SortsDessin.sq(y - SortsDessin.cy) + SortsDessin.sq(z - SortsDessin.cz)), f = force * Math.clamp(1.25 - d / 34, 0, 1);
		if (f > part()) { secousse = f; secoueA = temps; }
	}
	/** Toujours entre 0 et 3 : une caméra tournée d'une valeur absurde fige le jeu (vu en essai le 31/12, quand l'horloge recule). */
	private static double part() { double age = temps - secoueA; if (age < 0 || age > 5) { secousse = 0; return 0; } double f = secousse * Math.exp(-age * 4.2); return f > 0 ? Math.min(3, f) : 0; }
	/** Ce qui s'ajoute au regard, en degrés : { lacet, tangage }. Nul le reste du temps. */
	public static float @Nullable [] secousse() {
		double f = part(); if (f < .02) return null;
		double t = temps * 1; return new float[] { (float) (f * (Math.sin(t * 61) + .6 * Math.sin(t * 97 + 1))), (float) (f * (Math.sin(t * 71 + 2) + .6 * Math.sin(t * 113))) };
	}

	// ------------------------------------------------------------------ messages

	public static void recevoir(byte[] m) { try { lire(m); } catch (IOException | RuntimeException e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Sorts : message ignoré ({})", e.toString()); } }
	private static double nombre(DataInputStream d, double max) throws IOException { double v = d.readFloat(); if (!(Math.abs(v) <= max)) throw new IOException("nombre"); return v; }
	private static double[] point(DataInputStream d) throws IOException {
		double[] p = { d.readDouble(), d.readDouble(), d.readDouble() };
		for (double v : p) if (!(Math.abs(v) < 3e7)) throw new IOException("lieu");
		return p;
	}
	private static int moins(int v, int max) throws IOException { if (v >= max) throw new IOException("choix " + v); return v; }
	private static void lire(byte[] m) throws IOException {
		if (m.length < 3 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != 1) throw new IOException("version");
		Runnable r;
		switch (d.readUnsignedByte()) {
			case 1 -> { int id = d.readInt(), el = moins(d.readUnsignedByte(), 4), f = d.readUnsignedByte(), p = moins(d.readUnsignedByte(), 6); double du = Math.max(1, d.readUnsignedShort()) / 20.0, te = d.readUnsignedShort() / 20.0;
				r = () -> { for (Effet e : effets) if (e instanceof Charge c && c.id == id) e.fini = true; ajouter(new Charge(id, el, (f & 1) != 0, p, Math.min(du, 10), Math.min(te, 10))); }; }
			case 2 -> { int id = d.readInt(); boolean part = d.readUnsignedByte() == 1; r = () -> { for (Effet e : effets) if (e instanceof Charge c && c.id == id) c.finir(part); }; }
			case 3 -> { int n = d.readInt(), el = moins(d.readUnsignedByte(), 4), p = moins(d.readUnsignedByte(), 6); double[] a = point(d); double x = nombre(d, 1.01), y = nombre(d, 1.01), z = nombre(d, 1.01), v = nombre(d, 8), l = nombre(d, 96), t = nombre(d, 8), q = Math.sqrt(x * x + y * y + z * z);
				if (q < .5 || v <= 0 || l <= 0 || t <= 0) throw new IOException("vol"); r = () -> ajouter(new Boule(n, p, a, new double[] { x / q, y / q, z / q }, v * 20, l, t)); }
			case 4 -> { int n = d.readInt(); boolean choc = d.readUnsignedByte() == 1; double[] a = point(d); double f = nombre(d, 10); r = () -> { for (Effet e : List.copyOf(effets)) if (e instanceof Boule b && b.n == n) b.finir(choc, a, f); else if (e instanceof SortsPoses.Projectile b && b.n == n) b.finir(choc, a, f); }; }
			case 5 -> { int p = moins(d.readUnsignedByte(), 6); double[] a = point(d); double ra = nombre(d, 16), t = nombre(d, 10); int du = d.readUnsignedShort(); if (ra <= 0 || t <= 0 || du < 1 || du > 200) throw new IOException("météore"); r = () -> ajouter(new Meteore(p, a, ra, t, du / 20.0)); }
			case 6 -> { int el = moins(d.readUnsignedByte(), 4), p = moins(d.readUnsignedByte(), 6); double[] a = point(d), b = point(d); double l = nombre(d, 8); double q = Math.sqrt(SortsDessin.sq(b[0] - a[0]) + SortsDessin.sq(b[1] - a[1]) + SortsDessin.sq(b[2] - a[2]));
				if (l <= 0 || q > 128) throw new IOException("rayon"); r = () -> { if (q > .3) ajouter(new Rayon(el, p, a, b, l)); }; }
			// 7 à 10 : les autres sorts des quatre Voies (SortsPoses)
			case 7 -> { int n = d.readInt(), quoi = moins(d.readUnsignedByte(), SortsPoses.NOMBRE), el = moins(d.readUnsignedByte(), 4), p = moins(d.readUnsignedByte(), 6); double[] a = point(d); int id = d.readInt(); double x = nombre(d, 1.01), z = nombre(d, 1.01), t = nombre(d, 24), h = nombre(d, 90); int du = d.readUnsignedShort();
				if (t <= 0 || h < 0 || du < 1 || du > 12000) throw new IOException("pose"); double q = Math.sqrt(x * x + z * z); double[] s = q < .05 ? new double[] { 0, 0, 1 } : new double[] { x / q, 0, z / q };
				r = () -> { SortsPoses.Pose e = SortsPoses.creer(quoi, el, p, h); e.regler(n, el, p, a, id, s, t, h, du / 20.0); ajouter(e); }; }
			case 8 -> { int n = d.readInt(); r = () -> { for (Effet e : effets) if (e instanceof SortsPoses.Pose q && q.n == n) q.finir(); }; }
			case 9 -> { int quoi = moins(d.readUnsignedByte(), 3), el = moins(d.readUnsignedByte(), 4), p = moins(d.readUnsignedByte(), 6); double[] a = point(d), b = point(d); int id = d.readInt(); if (SortsDessin.sq(b[0] - a[0]) + SortsDessin.sq(b[1] - a[1]) + SortsDessin.sq(b[2] - a[2]) > 128 * 128) throw new IOException("lien"); r = () -> ajouter(SortsPoses.lien(quoi, el, p, a, b, id)); }
			case 10 -> { int n = d.readInt(), el = moins(d.readUnsignedByte(), 4), st = moins(d.readUnsignedByte(), SortsPoses.STYLES), p = moins(d.readUnsignedByte(), 6); double[] a = point(d); double x = nombre(d, 1.01), y = nombre(d, 1.01), z = nombre(d, 1.01), v = nombre(d, 8), l = nombre(d, 96), t = nombre(d, 8), q = Math.sqrt(x * x + y * y + z * z);
				if (q < .5 || v <= 0 || l <= 0 || t <= 0) throw new IOException("vol"); r = () -> ajouter(SortsPoses.projectile(n, el, st, p, a, new double[] { x / q, y / q, z / q }, v * 20, l, t)); }
			default -> throw new IOException("genre");
		}
		if (d.available() > 0) throw new IOException("trop long");
		if (Minecraft.getInstance().level != null) r.run();
	}

	static double doux(double k) { k = Math.clamp(k, 0, 1); return k * k * (3 - 2 * k); }
	static double sort(double k) { k = 1 - Math.clamp(k, 0, 1); return 1 - k * k * k; }
	/** Tout près des yeux, une lumière remplirait l'écran : elle se fait plus petite. */
	static double pres(double x, double y, double z) { return Math.clamp((Math.sqrt(SortsDessin.sq(x - SortsDessin.cx) + SortsDessin.sq(y - SortsDessin.cy) + SortsDessin.sq(z - SortsDessin.cz)) - .3) / 3, .2, 1); }
	static Couche cercle(int el) { return el == 0 ? Couche.CERCLE_FEU : el == 1 ? Couche.CERCLE_LUMIERE : el == 2 ? Couche.CERCLE_OMBRE : Couche.CERCLE_NATURE; }
	/** L'heure des sorts, en secondes. */
	static double temps() { return temps; }

	// ------------------------------------------------------------------ la charge : le cercle devant la baguette, la lumière qu'elle appelle, et le grand cercle des sorts lourds

	private static final class Charge extends Effet {
		final int id, el, palier; final boolean lourd; final double duree, tenir; double finA = -1; boolean parti; @Nullable Relief sol; final double[][] fils = new double[18][];
		double[] pointe, foyer, regard; double reste;
		Charge(int id, int el, boolean lourd, int palier, double duree, double tenir) {
			this.id = id; this.el = el; this.lourd = lourd; this.palier = palier; this.duree = duree; this.tenir = tenir;
			for (int i = 0; i < fils.length; i++) { double[] b = boule(); fils[i] = new double[] { b[0], b[1] * .8, b[2], i / (double) fils.length + al(0, .05), al(.7, 1.25) }; }
		}
		void finir(boolean part) { if (finA >= 0) return; finA = temps; parti = part; if (part && pointe != null) eclore(); }
		private void eclore() {
			for (int i = 0; i < 14 + 4 * palier; i++) { double[] b = boule(); double v = al(1.5, 4); grain(SortsGrains.ETINCELLE, pointe[0], pointe[1], pointe[2], al(.25, .5)).vers(b[0] * v + regard[0] * 3, b[1] * v + regard[1] * 3, b[2] * v + regard[2] * 3).taille(.07, .02).coul(CLAIRE[el], VIVE[el]).poids(3, 2); }
		}
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			Entity e = m.getEntity(id);
			if (e == null || finA < 0 && t > duree + tenir + 2.5) { fini = true; return; }
			Vec3 o = e.getEyePosition(part), v = e.getViewVector(part); double q = finA < 0 ? 0 : (temps - finA) / (parti ? .32 : .22);
			if (q >= 1) { fini = true; return; }
			double k = Math.min(1, t / duree), h = tenir <= 0 ? 0 : Math.clamp((t - duree) / tenir, 0, 1), la = 1 - q, ouvre = parti ? sort(q) : 0;
			double lx = -v.z, lz = v.x, n = Math.sqrt(lx * lx + lz * lz); if (n < 1e-3) { lx = 1; lz = 0; n = 1; } lx /= n; lz /= n;          // à sa droite
			double ux = -lz * v.y, uy = lz * v.x - lx * v.z, uz = lx * v.y; if (uy < 0) { ux = -ux; uy = -uy; uz = -uz; }
			regard = new double[] { v.x, v.y, v.z };
			pointe = new double[] { o.x + v.x * .9 + lx * .35, o.y + v.y * .9 - .3, o.z + v.z * .9 + lz * .35 };
			foyer = new double[] { o.x + v.x * 2 + lx * .45 - ux * .6, o.y + v.y * 2 - uy * .6, o.z + v.z * 2 + lz * .45 - uz * .6 };
			boolean moi = e == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson();
			// le cercle : trois couches qui s'écartent, tournées à contresens
			double r = (moi ? .50 : .66 + .08 * palier) * (1 + .5 * h) * (1 + (moi ? .5 : .9) * ouvre) * (.6 + .4 * sort(k * 1.6)), a = (moi ? .62 : .95) * la * (1 + .35 * h * Math.sin(t * 22)), tr = k * 1.55; double[] ax = SortsDessin.axes(v.x, v.y, v.z);
			for (int i = 0; i < 3; i++) { double ec = (i - 1) * .11 * k + ouvre * i * .35, tour = t * (i == 1 ? -1.5 : i == 0 ? .8 : 2.6) * (1 + h); int cas = i == 0 ? 0 : i == 1 ? 2 : 3;
				SortsDessin.cercle(cercle(el), cas, 2, foyer[0] + v.x * ec, foyer[1] + v.y * ec, foyer[2] + v.z * ec, ax, r * (i == 1 ? .74 : i == 2 ? 1.16 : 1), tour, tr - i * .2, i == 1 ? CLAIRE[el] : VIVE[el], a); }
			forme(0, foyer[0], foyer[1], foyer[2], r * 2.6, 0, coul(VIVE[el], .20 * k * la));
			// ce qu'elle appelle : des filets de lumière qui filent vers la pointe
			if (finA < 0) for (double[] f : fils) {
				double p = (t * (1.5 + h) + f[3]) % 1, d = f[4] * (1 - p * p), d2 = f[4] * (1 - sqb(Math.max(0, p - .13))), a2 = Math.min(1, p * 5) * (1 - p * .4) * Math.min(1, t * 5) * (moi ? .55 : .85), vr = 2.2 * p, c = Math.cos(vr), s = Math.sin(vr);
				double x = f[0] * c - f[2] * s, z = f[0] * s + f[2] * c, c2 = Math.cos(vr - .3), s2 = Math.sin(vr - .3), x2 = f[0] * c2 - f[2] * s2, z2 = f[0] * s2 + f[2] * c2;
				SortsDessin.trait(Couche.FORME, 4, 4, pointe[0] + x2 * d2, pointe[1] + f[1] * d2, pointe[2] + z2 * d2, pointe[0] + x * d, pointe[1] + f[1] * d, pointe[2] + z * d, .035 + .02 * h, coul(melange(VIVE[el], CLAIRE[el], p), a2));
			}
			// la lumière à la pointe
			double g = (.16 + .30 * sort(k) + .26 * h) * (1 + .08 * Math.sin(t * 31)) * (1 + .8 * ouvre), g2 = moi ? .5 : 1.15;
			forme(0, pointe[0], pointe[1], pointe[2], g * 3 * g2, 0, coul(VIVE[el], .75 * la)); forme(0, pointe[0], pointe[1], pointe[2], g * 1.15 * g2, 0, coul(0xFFFFFF, .95 * la)); forme(1, pointe[0], pointe[1], pointe[2], g * 3.4 * g2 * (1 + .5 * ouvre), t * 1.4, coul(CLAIRE[el], .8 * k * la));
			if (el > 1 && finA < 0 && (reste += dt * (9 + 14 * h)) > 1) { reste = 0; if (el == 2) grain(SortsGrains.SPECTRE, pointe[0], pointe[1], pointe[2], al(.3, .55)).taille(g * 1.2, g * 2.4).vers(al(-.3, .3), al(.3, .9), al(-.3, .3)).coul(VIVE[2], SOMBRE[2]).fort(moi ? .4 : .8); else { double[] b = boule(); grain(SortsGrains.OBJET, pointe[0] + b[0] * .5, pointe[1] + b[1] * .4, pointe[2] + b[2] * .5, al(.5, .9)).objet(SortsGrains.h.nextInt(3)).taille(moi ? .07 : .14, .05).vers(-b[0] * .7, .5, -b[2] * .7).remous(3).vtour = 5; } }
			if (el == 0 && finA < 0 && (reste += dt * (10 + 16 * h)) > 1) { reste = 0; grain(SortsGrains.FLAMME, pointe[0], pointe[1], pointe[2], al(.22, .4)).taille(g * 1.1, g * 1.7).vers(al(-.2, .2), al(.3, .7), al(-.2, .2)).fort(moi ? .5 : .85); }
			if (!lourd) return;
			// sous les pieds
			Vec3 b = e.getPosition(part); double rs = 1.9 + .25 * palier;
			if (sol == null || Math.abs(sol.x - b.x) + Math.abs(sol.z - b.z) + Math.abs(sol.y - b.y) > .02) sol = new Relief(m, b.x, b.y, b.z, rs * 1.2);
			double as = .95 * la; Couche ce = cercle(el);
			sol.poser(Couche.FORME, 0, 4, 4, rs * 1.15, 0, 9, .012, VIVE[el], .30 * k * la);
			sol.poser(ce, 0, 2, 2, rs, t * .7, tr, .020, VIVE[el], as); sol.poser(ce, 1, 2, 2, rs * .80, -t * .5, tr - .25, .024, melange(VIVE[el], CLAIRE[el], .5), as * .8); sol.poser(ce, 2, 2, 2, rs * .46, t * 1.1, tr - .5, .028, CLAIRE[el], as); sol.poser(ce, 3, 2, 2, rs * 1.13, -t * 1.6, tr - .1, .032, VIVE[el], as * .8);
			double[] plat = { 1, 0, 0, 0, 0, 1 }; SortsDessin.tube(0, b.x, b.y + .03, b.z, plat, 0, 1, 0, rs * .98, rs * 1.04, .55 + .9 * k + .5 * h, t * .6, 2.4, -t * .9, VIVE[el], .34 * k * la, 0);
			if (finA < 0 && al(0, 1) < dt * 34) { double an = al(0, TAU), d = rs * Math.sqrt(al(.1, 1)); grain(SortsGrains.BRAISE, b.x + Math.cos(an) * d, b.y + .1, b.z + Math.sin(an) * d, al(.7, 1.4)).vers(0, al(.8, 1.9), 0).taille(.13, .04).coul(CLAIRE[el], VIVE[el]).remous(2); }
		}
		private static double sqb(double x) { return x * x; }
	}

	// ------------------------------------------------------------------ boule de feu

	private static final class Boule extends Effet {
		final int n, palier; final double[] o, d, ax; final double vitesse, portee, r; double fait; @Nullable Relief sol;
		Boule(int n, int palier, double[] o, double[] d, double vitesse, double portee, double taille) { this.n = n; this.palier = palier; this.o = o; this.d = d; this.vitesse = vitesse; this.portee = portee; r = .30 * taille + .06; ax = SortsDessin.axes(d[0], d[1], d[2]); }
		void finir(boolean choc, double[] a, double force) {
			fini = true;
			if (choc) exploser(a[0], a[1], a[2], force * 1.05, d);
			else for (int i = 0; i < 8; i++) { double[] b = boule(); grain(SortsGrains.FLAMME, a[0], a[1], a[2], al(.25, .5)).taille(r * 2, r * 3).vers(b[0] + d[0] * 2, b[1] + 1, b[2] + d[2] * 2); }
		}
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			double s = Math.min(portee, vitesse * t); if (t > portee / vitesse + .6) { fini = true; return; }
			double x = o[0] + d[0] * s, y = o[1] + d[1] * s, z = o[2] + d[2] * s, nait = sort(t / .16), q = r * nait;
			// ce qu'elle sème, selon le chemin parcouru : la traînée est aussi serrée à 30 qu'à 144 images par seconde
			for (double pas = (Sorts.reduit() ? .5 : .17) / Math.sqrt(Sorts.finesse); fait < s; fait += pas) {
				double fx = o[0] + d[0] * fait, fy = o[1] + d[1] * fait, fz = o[2] + d[2] * fait, v = vitesse * .10; double[] b = boule(); double e = r * .35;
				grain(SortsGrains.FLAMME, fx + b[0] * e, fy + b[1] * e, fz + b[2] * e, al(.26, .52)).taille(r * al(2.8, 3.6), r * al(1.7, 2.6)).vers(d[0] * v + b[0] * .5, d[1] * v + b[1] * .5 + .5, d[2] * v + b[2] * .5).remous(3).fort(.9);
				if (al(0, 1) < .42) grain(SortsGrains.FUMEE, fx, fy, fz, al(.7, 1.3)).taille(r * 2, r * 5).vers(d[0] * v * .4 + b[0] * .3, .5 + b[1] * .3, d[2] * v * .4 + b[2] * .3).coul(0x5A4A42, 0x3A3634).fort(.34).remous(1.4);
				if (al(0, 1) < .55) grain(SortsGrains.ETINCELLE, fx, fy, fz, al(.3, .8)).taille(.06, .02).vers(d[0] * v * 2 + b[0] * 2.4, d[1] * v * 2 + b[1] * 2.4 + 1, d[2] * v * 2 + b[2] * 2.4).coul(0xFFE9A0, 0xFF5A1C).poids(6, 1);
			}
			double l = Math.min(s, 2.6 + 6 * r); int np = 14; double[][] qu = new double[np][];
			for (int i = 0; i < np; i++) { double k = i / (np - 1.0), g = l * k, w = q * 2.1 * Math.pow(1 - k, .75) * (1 + .12 * Math.sin(k * 14 - t * 40)); qu[i] = new double[] { x - d[0] * g, y - d[1] * g, z - d[2] * g, w, .85 * (1 - k) }; }
			SortsDessin.ruban(0, qu, 3, t * 5, 0xFFD27A, 0xF03A0C);
			// trois rubans de feu qui s'enroulent autour d'elle
			for (int j = 0; j < 3; j++) {
				double[][] h = new double[46][];
				for (int i = 0; i < 46; i++) { double k = i / 45.0, g = Math.min(s, (1.7 + 5 * r)) * k - r * .7, an = j * TAU / 3 - t * 17 + g * 3.1, ra = q * (.75 + 1.35 * Math.sin(Math.PI * Math.min(1, k * 1.05 + .12))), c = Math.cos(an) * ra, w = Math.sin(an) * ra;
					h[i] = new double[] { x - d[0] * g + ax[0] * c + ax[3] * w, y - d[1] * g + ax[1] * c + ax[4] * w, z - d[2] * g + ax[2] * c + ax[5] * w, q * .30 * (1 - k * .8), .8 * Math.min(1, k * 8) * (1 - k * k) }; }
				SortsDessin.ruban(3, h, 2, 0, 0xFFE59A, 0xFF4A12);
			}
			// le cœur
			forme(0, x, y, z, q * 11, 0, coul(0xFF5A1A, .42)); forme(0, x, y, z, q * 5, 0, coul(0xFF9A3A, .75));
			for (int i = 0; i < 4; i++) SortsDessin.face(Couche.FEU, (int) (t * 38 + i * 5) % 22, 8, x + ax[0] * Math.cos(i * 1.57 + t * 9) * q * .3, y + ax[4] * Math.sin(i * 1.57 + t * 9) * q * .3, z + ax[2] * Math.cos(i * 1.57 + t * 9) * q * .3, q * 5.4, i * 1.6 + t * (i % 2 == 0 ? 7 : -6), coul(0xFFFFFF, .7));
			forme(0, x, y, z, q * 2.6, 0, coul(0xFFF3C8, 1)); forme(1, x, y, z, q * 8 * (1 + .1 * Math.sin(t * 47)), .4 + t * 2, coul(0xFFC868, .65));
			// sa lumière sur le sol qu'elle survole
			if (sol == null || Math.abs(sol.x - x) + Math.abs(sol.z - z) > .8 || Math.abs(sol.y - y) > .8) sol = new Relief(m, x, y, z, 3.4);
			luire(sol, x, y, z, 3.2, 0xFF7A2A, .55 * nait);
		}
	}
	/** Une tache de lumière sous (x, y, z), plus forte de près. Le relief a été lu tout près de là. */
	static void luire(Relief s, double x, double y, double z, double r, int c, double a) { s.poser(Couche.FORME, 0, 4, 4, Math.min(r, s.r), 0, 9, .010, c, a); }

	// ------------------------------------------------------------------ l'explosion

	static void exploser(double x, double y, double z, double f, double @Nullable [] sens) {
		double b = Sorts.reduit() ? .35 : 1; secouer(x, y, z, .45 * f);
		double rx = sens == null ? 0 : -sens[0] * .8, rz = sens == null ? 0 : -sens[2] * .8;
		for (int i = 0; i < (5 + 5 * f) * b; i++) { double[] q = boule(); double v = al(.6, 2.2) * f; grain(SortsGrains.BOOM, x + q[0] * f * .3, y + Math.abs(q[1]) * f * .3, z + q[2] * f * .3, al(.65, 1.1)).taille(f * al(1.7, 2.4), f * al(3.4, 4.8)).vers(q[0] * v * 1.6 + rx, Math.abs(q[1]) * v * 1.2 + .7, q[2] * v + rz).poids(-.6, 2.6); }
		for (int i = 0; i < 8 * f * b; i++) { double[] q = boule(); double v = al(3, 6.5) * Math.sqrt(f); grain(SortsGrains.FLAMME, x, y, z, al(.28, .55)).taille(f * .9, f * 1.7).vers(q[0] * v + rx, Math.abs(q[1]) * v + .8, q[2] * v + rz).poids(0, 4); }
		for (int i = 0; i < 26 * f * b; i++) { double[] q = boule(); double v = al(4, 11) * Math.sqrt(f); grain(SortsGrains.ETINCELLE, x, y, z, al(.5, 1.3)).taille(al(.05, .11), .02).vers(q[0] * v + rx * 2, Math.abs(q[1]) * v + 2, q[2] * v + rz * 2).coul(0xFFF0B0, 0xFF4A10).poids(13, .7); }
		for (int i = 0; i < 12 * f * b; i++) { double[] q = boule(); grain(SortsGrains.BRAISE, x + q[0] * f, y + al(0, 1) * f, z + q[2] * f, al(1.3, 2.8)).taille(.15, .05).vers(q[0] * 1.2, al(.5, 1.7), q[2] * 1.2).coul(0xFFC45A, 0xFF3A0A).remous(3).poids(-.15, .8); }
		for (int i = 0; i < 4 * f * b; i++) { double[] q = boule(); grain(SortsGrains.FUMEE, x + q[0] * f * .4, y + .3 * f, z + q[2] * f * .4, al(1.1, 1.9)).taille(f * 1.2, f * 3.2).vers(q[0] * .5, al(.7, 1.4), q[2] * .5).coul(0x4A423E, 0x33302F).fort(.30).remous(.8).poids(-.2, .8); }
		ajouter(new Choc(x, y, z, f));
	}
	/** Ce qui reste d'une explosion : l'éclair, l'onde, la brûlure et ses fissures qui refroidissent. */
	private static final class Choc extends Effet {
		final double x, y, z, f, angle = al(0, TAU); @Nullable Relief sol; boolean lu;
		Choc(double x, double y, double z, double f) { this.x = x; this.y = y; this.z = z; this.f = f; }
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			double vie = 3.2 + 1.2 * f; if (t > vie) { fini = true; return; }
			if (!lu) { lu = true; sol = new Relief(m, x, y, z, Math.min(9, f * 3.6)); if (sol.vide()) sol = null; }
			double e = 1 - t / .26, o = t / .5;
			if (e > 0) { forme(0, x, y, z, f * (5 + 6 * (1 - e)), 0, coul(0xFFB060, .9 * e)); forme(0, x, y, z, f * 3.4, 0, coul(0xFFFFFF, e * e)); forme(1, x, y, z, f * 7.5 * (.6 + .4 * e), angle, coul(0xFFE7B0, e)); forme(5, x, y, z, f * (3 + 5 * (1 - e)), angle * 2, coul(0xFFC070, .8 * e)); }
			if (t < .42) { double k = sort(t / .42); forme(7, x, y, z, f * 6.4 * k, angle, coul(0xFFB46A, .55 * (1 - k))); }
			if (sol == null) return;
			if (o < 1) { double k = sort(o); sol.poser(Couche.FORME, 3, 4, 4, f * 3.4 * k + .2, 0, 9, .05, 0xFFB060, .95 * (1 - o)); sol.poser(Couche.FORME, 2, 4, 4, f * 2.6 * sort(o * 1.5) + .1, 0, 9, .055, 0xFFE9C0, .9 * (1 - o)); }
			sol.poser(Couche.FORME, 0, 4, 4, Math.min(sol.r, f * 3.4), 0, 9, .045, 0xFF7A2A, .8 * Math.exp(-t * 3.2));
			double a = doux(t / .05) * (1 - doux((t - vie * .55) / (vie * .45)));
			sol.poser(Couche.SOL, 1, 2, 1, f * 1.45, angle, 9, .014, 0xFFFFFF, .95 * a);
			sol.poser(Couche.LAVE, 0, 2, 1, f * 1.45 * sort(t / .12), angle, 9, .022, melange(0xFFFFFF, 0xFF7A4A, t / 2), Math.exp(-t * (1.5 / (1 + .5 * f))) * (.9 + .12 * Math.sin(t * 13)));
		}
	}

	// ------------------------------------------------------------------ météore

	private static final class Meteore extends Effet {
		final int palier; final double x, y, z, r, taille, duree, dist; final double[] d, ax; @Nullable Relief sol; double fait; final boolean[] passe = new boolean[3]; boolean tombe; double tombeA; final double[] portes = { .16, .36, .55 };
		Meteore(int palier, double[] c, double rayon, double taille, double duree) {
			this.palier = palier; x = c[0]; y = c[1]; z = c[2]; r = rayon; this.taille = .36 * taille + .16 * rayon; this.duree = duree;
			double q = Math.sqrt(6 * 6 + 16 * 16); d = new double[] { 6 / q, -16 / q, 0 }; dist = 27; ax = SortsDessin.axes(d[0], d[1], d[2]);
		}
		private double[] ou(double k) { double g = dist * (1 - k); return new double[] { x - d[0] * g, y - d[1] * g, z - d[2] * g }; }
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			if (sol == null) sol = new Relief(m, x, y, z, Math.min(9, r * 2.2));
			double k = Math.min(1, t / duree), av = Math.pow(k, 1.7), a = tombe ? Math.max(0, 1 - (t - tombeA) / .35) : 1; Couche ce = Couche.CERCLE_FEU;
			// l'avertissement : un grand cercle se trace, un anneau se referme, tout rougit
			if (a > 0) {
				double ouvre = tombe ? sort((t - tombeA) / .35) : 0, rg = r * 1.12 * (1 + .35 * ouvre), tr = k * 3.2; int vif = melange(0xFF7A2E, 0xFFE2A0, k * k);
				sol.poser(Couche.FORME, 0, 4, 4, Math.min(sol.r, r * 1.7), 0, 9, .012, 0xFF4A14, (.25 + .65 * k * k) * a);
				sol.poser(ce, 0, 2, 2, rg, t * .8, tr, .020, vif, a); sol.poser(ce, 1, 2, 2, rg * .79, -t * .6, tr - .35, .024, 0xFF9A3E, .85 * a); sol.poser(ce, 2, 2, 2, rg * .52, t * 1.5, tr - .7, .028, 0xFFD98A, a); sol.poser(ce, 3, 2, 2, rg * 1.15, -t * 2, tr - .2, .032, 0xFF8A34, .9 * a);
				if (!tombe) sol.poser(Couche.FORME, 2, 4, 4, r * (2.1 - 1.7 * k) / .8 * .8, 0, 9, .036, 0xFFF0C0, .35 + .65 * k);
				SortsDessin.tube(0, x, y + .03, z, new double[] { 1, 0, 0, 0, 0, 1 }, 0, 1, 0, rg, rg * 1.05, 1.2 + 2.2 * k, t * .5, 3, -t * 1.2, 0xFF7A2E, (.22 + .35 * k) * a, 0);
			}
			// trois portes empilées dans le ciel
			for (int i = 0; i < 3; i++) {
				double[] p = ou(portes[i]); double q = t / (duree * .30) - i * .3, sorti = passe[i] ? (av - portes[i]) * 3.4 + (tombe ? (t - tombeA) * 2.5 : 0) : 0, b = Math.clamp(1 - sorti, 0, 1), rp = r * (1.45 - .30 * i) * (1 + .6 * sort(sorti));
				if (q <= 0 || b <= 0) continue;
				SortsDessin.cercle(ce, 0, 2, p[0], p[1], p[2], ax, rp, t * (i % 2 == 0 ? .9 : -.9), q * 1.3, 0xFF7A2E, .95 * b); SortsDessin.cercle(ce, i == 1 ? 1 : 2, 2, p[0] + d[0] * .25, p[1] + d[1] * .25, p[2], ax, rp * .76, t * (i % 2 == 0 ? -1.4 : 1.4), q * 1.3 - .3, 0xFFD15C, .95 * b); SortsDessin.cercle(ce, 3, 2, p[0] - d[0] * .2, p[1] - d[1] * .2, p[2], ax, rp * 1.16, t * 2.2, q * 1.3 - .1, 0xFFA04A, .8 * b);
				forme(0, p[0], p[1], p[2], rp * 3.6, 0, coul(0xFF5A1C, .34 * b * Math.min(1, q)));
			}
			if (!tombe) {
				if (al(0, 1) < dt * 60 * k) { double an = al(0, TAU), g = r * al(.3, 1.5); grain(SortsGrains.BRAISE, x + Math.cos(an) * g, y + .1, z + Math.sin(an) * g, al(.5, 1.1)).vers(-Math.cos(an) * 1.5, al(2, 5) * k, -Math.sin(an) * 1.5).taille(.16, .05).coul(0xFFE08A, 0xFF5A1C).remous(3); }
				double[] p = ou(av); double R = taille, nait = doux(t / .12), s = dist * av;
				for (int i = 0; i < 3; i++) if (!passe[i] && av >= portes[i]) { passe[i] = true; double[] g = ou(portes[i]); for (int j = 0; j < 22; j++) { double an = j * TAU / 22, c = Math.cos(an), w = Math.sin(an), v = al(6, 11); grain(SortsGrains.ETINCELLE, g[0], g[1], g[2], al(.3, .6)).taille(.13, .03).vers((ax[0] * c + ax[3] * w) * v, (ax[1] * c + ax[4] * w) * v, (ax[2] * c + ax[5] * w) * v).coul(0xFFF0B0, 0xFF6A20).poids(3, 2); } }
				for (double pas = (Sorts.reduit() ? .8 : .24) / Math.sqrt(Sorts.finesse); fait < s; fait += pas) {
					double[] g = ou(fait / dist), b = boule(); double e = R * .8;
					for (int j = 0; j < 2; j++) { b = boule(); grain(SortsGrains.FLAMME, g[0] + b[0] * e, g[1] + b[1] * e, g[2] + b[2] * e, al(.4, .8)).taille(R * al(2.6, 3.6), R * al(1.6, 2.6)).vers(b[0] * 1.6 + d[0] * 4, b[1] * 1.6 + d[1] * 4, b[2] * 1.6).remous(5); }
					if (al(0, 1) < .5) grain(SortsGrains.FUMEE, g[0] + b[0] * e, g[1] + b[1] * e, g[2] + b[2] * e, al(.8, 1.5)).taille(R * 2, R * 5).vers(b[0], b[1] + .5, b[2]).coul(0x4E413A, 0x35302E).fort(.40).remous(1.5);
					if (al(0, 1) < .8) grain(SortsGrains.ETINCELLE, g[0], g[1], g[2], al(.5, 1)).taille(.12, .03).vers(b[0] * 5, b[1] * 5, b[2] * 5).coul(0xFFE9A0, 0xFF4A12).poids(5, .8);
				}
				double l = Math.min(s, 5 + 5 * R); double[][] qu = new double[14][];
				for (int c = 0; c < 2; c++) { for (int i = 0; i < 14; i++) { double q = i / 13.0, g = l * q * (c == 0 ? 1 : .6) - R * .5; qu[i] = new double[] { p[0] - d[0] * g, p[1] - d[1] * g, p[2] - d[2] * g, R * (c == 0 ? 2.6 : 1.5) * Math.pow(1 - q, .6) * nait, (c == 0 ? .8 : 1) * (1 - q) }; } SortsDessin.ruban(0, qu, 5, t * (c == 0 ? 3.5 : 5), c == 0 ? 0xFF8A34 : 0xFFE9B0, c == 0 ? 0xD02A08 : 0xFF6A1C); }
				for (int j = 0; j < 4; j++) { double[][] h = new double[52][]; for (int i = 0; i < 52; i++) { double q = i / 51.0, g = l * .8 * q - R * .9, an = j * TAU / 4 - t * 9 + g * 1.1, ra = R * (1.15 + .9 * q), c = Math.cos(an) * ra, w = Math.sin(an) * ra; h[i] = new double[] { p[0] - d[0] * g + ax[0] * c + ax[3] * w, p[1] - d[1] * g + ax[1] * c + ax[4] * w, p[2] - d[2] * g + ax[2] * c + ax[5] * w, R * .22 * (1 - q * .8), .75 * nait * Math.min(1, q * 7) * (1 - q * q) }; } SortsDessin.ruban(3, h, 3, 0, 0xFFE59A, 0xFF3E0C); }
				forme(0, p[0], p[1], p[2], R * 13, 0, coul(0xFF4E16, .5 * nait));
				SortsDessin.roche(0, p[0], p[1], p[2], R * nait, t * 5, t * 3.4, 1);
				double[] av2 = { p[0] + d[0] * R * .75, p[1] + d[1] * R * .75, p[2] + d[2] * R * .75 };
				for (int i = 0; i < 4; i++) SortsDessin.face(Couche.FEU, (int) (t * 34 + i * 6) % 24, 8, av2[0], av2[1], av2[2], R * 5, i * 1.6 + t * (i % 2 == 0 ? 5 : -4), coul(0xFFFFFF, .5 * nait));
				forme(0, av2[0], av2[1], av2[2], R * 3.6, 0, coul(0xFFC070, .75 * nait)); forme(1, av2[0], av2[1], av2[2], R * 9, .5 + t, coul(0xFFE0A0, .55 * nait));
				secouer(x, y, z, .28 * k * k * k);
				if (k >= 1) { tombe = true; tombeA = t; frapper(); }
			}
			if (!tombe) return;
			// après : la colonne de feu, puis le sol qui brûle
			double u = t - tombeA; if (u > 2.8) { fini = true; return; }
			double[] plat = { 1, 0, 0, 0, 0, 1 }; double c = u / .95;
			if (c < 1) {
				double h = (4.5 + 2.1 * r) * sort(c * 2.6), b = (1 - c) * (1 - c * c);
				SortsDessin.tube(0, x, y, z, plat, 0, 1, 0, r * (.80 + .3 * c), r * (.40 + .4 * c), h * .8, u * 4, 5, -u * 2.6, 0xFF5A18, .8 * b, 0); SortsDessin.tube(0, x, y, z, plat, 0, 1, 0, r * .50, r * .14, h, -u * 6, 4, -u * 3.8, 0xFFB050, .9 * b, 0);
				forme(0, x, y + h * .3, z, r * 6.5, 0, coul(0xFF8A3A, .6 * b)); forme(1, x, y + 1, z, r * 6 * (1 - .5 * c), .3, coul(0xFFE0B0, b));
				if (u < .4 && al(0, 1) < dt * 90) { double g = al(0, .35) * r, an = al(0, TAU); grain(SortsGrains.FLAMME, x + Math.cos(an) * g, y + al(.2, 1.5), z + Math.sin(an) * g, al(.5, .9)).taille(r * .7, r * 1.3).vers(al(-1, 1), al(7, 14), al(-1, 1)).poids(0, 1.6).remous(5); }
			}
			if (u < .75) { double q = sort(u / .75); sol.poser(Couche.FORME, 3, 4, 4, sol.r * q, 0, 9, .06, 0xFFC27A, .9 * (1 - u / .75)); }
			if (al(0, 1) < dt * 26 * (1 - u / 2.8)) { double an = al(0, TAU), g = r * Math.sqrt(al(0, 1)); grain(SortsGrains.FLAMME, x + Math.cos(an) * g, y + .25, z + Math.sin(an) * g, al(.4, .8)).taille(al(.5, 1), al(.8, 1.5)).vers(0, al(.7, 1.5), 0).remous(2); }
		}
		private void frapper() {
			double b = Sorts.reduit() ? .3 : 1; secouer(x, y, z, 1.9 + .25 * palier);
			exploser(x, y + .5, z, Math.min(3.2, r * .72), null);
			for (int i = 0; i < 18 * b; i++) { double an = i * TAU / (18 * b), c = Math.cos(an), s = Math.sin(an), v = al(8, 14); grain(SortsGrains.BOOM, x + c * r * .3, y + .4, z + s * r * .3, al(.7, 1.15)).taille(r * .9, r * al(1.3, 1.9)).vers(c * v, al(.4, 1.8), s * v).poids(-.5, 2.8); }
			for (int i = 0; i < 9 * b; i++) { double g = al(0, .5) * r, an = al(0, TAU); grain(SortsGrains.BOOM, x + Math.cos(an) * g, y + 1 + i * .5, z + Math.sin(an) * g, al(.8, 1.35)).taille(r * 1.1, r * al(1.8, 2.5)).vers(al(-1, 1), al(4, 10), al(-1, 1)).poids(-.5, 1.7); }
			for (int i = 0; i < 16 * b; i++) { double an = al(0, TAU), v = al(4, 9); grain(SortsGrains.ROCHE, x + Math.cos(an) * r * .3, y + .6, z + Math.sin(an) * r * .3, al(1.6, 3)).taille(al(.09, .26), .1).vers(Math.cos(an) * v, al(6, 12), Math.sin(an) * v).poids(19, .2).vtour = al(-7, 7); }
			for (int i = 0; i < 70 * b; i++) { double an = al(0, TAU), g = r * 1.6 * Math.sqrt(al(0, 1)); grain(SortsGrains.BRAISE, x + Math.cos(an) * g, y + al(.5, 6), z + Math.sin(an) * g, al(1.8, 4)).taille(.2, .06).vers(al(-1, 1), al(-.2, 1.6), al(-1, 1)).coul(0xFFC45A, 0xFF3A0A).remous(4).poids(.1, .7); }
		}
	}

	// ------------------------------------------------------------------ rayon purificateur

	private static final class Rayon extends Effet {
		private static final double VIE = .85;
		final int el, palier; final double[] a, b, d, ax; final double l, w; @Nullable Relief sol; boolean seme;
		Rayon(int el, int palier, double[] a, double[] b, double large) { this.el = el; this.palier = palier; this.a = a; this.b = b; w = .20 + .20 * large; double x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2]; l = Math.sqrt(x * x + y * y + z * z); d = new double[] { x / l, y / l, z / l }; ax = SortsDessin.axes(d[0], d[1], d[2]); }
		private double[] ou(double g) { return new double[] { a[0] + d[0] * g, a[1] + d[1] * g, a[2] + d[2] * g }; }
		private void semer() {
			double r = Sorts.reduit() ? .35 : 1; int v = VIVE[el], c = CLAIRE[el]; secouer(b[0], b[1], b[2], .35);
			for (double g = .6; g < l; g += .22 / r) { double[] p = ou(g), q = boule(); double e = w * al(.3, 1.4); grain(SortsGrains.POUSSIERE, p[0] + q[0] * e, p[1] + q[1] * e, p[2] + q[2] * e, al(.6, 1.7)).taille(al(.12, .34), .03).vers(q[0] * .5 + d[0], q[1] * .5 + .3, q[2] * .5 + d[2]).coul(c, v).remous(1.2).poids(-.15, 1.4); }
			for (int i = 0; i < 34 * r; i++) { double[] q = boule(); double s = al(3, 9); grain(SortsGrains.ETINCELLE, b[0], b[1], b[2], al(.35, .8)).taille(al(.06, .13), .02).vers(q[0] * s - d[0] * 3, q[1] * s - d[1] * 3 + 1, q[2] * s - d[2] * 3).coul(0xFFFFFF, i % 2 == 0 ? c : v).poids(4, 2); }
			for (int i = 0; i < 11 * r; i++) { double[] q = boule(); grain(SortsGrains.PLUME, b[0] + q[0] * .5, b[1] + .5 + q[1] * .4, b[2] + q[2] * .5, al(1.6, 3)).taille(al(.28, .55), .3).vers(q[0] * 2.6, al(.2, 4), q[2] * 2.6).coul(0xFFFFFF, c).poids(1.1, 1.5).remous(1.2); }
		}
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			if (t > VIE) { fini = true; return; }
			if (!seme) { seme = true; semer(); sol = new Relief(m, b[0], b[1], b[2], 4.4); }
			int v = VIVE[el], c = CLAIRE[el]; double file = Math.min(1, t / .07), lo = l * file, f = Math.min(1, t / .06) * (t < .36 ? 1 : Math.pow(Math.max(0, 1 - (t - .36) / .40), 1.6)), bat = 1 + .10 * Math.sin(t * 70); double pa = pres(a[0], a[1], a[2]);
			// le faisceau : un cœur blanc, une gaine turquoise, un voile d'or
			int n = 26; double[][] q = new double[n][];
			for (double[] o : new double[][] { { 3.4, .42, v, 3, 9, -1.5 }, { 2.0, .85, v, 1, 5, -3.4 }, { 1.7, .7, c, 1, 3.3, -5.5 }, { 1.15, 1, c, 3, 8, -2 }, { .55, 1, 0xFFFFFF, 3, 8, -2 }, { 1.5, .75, 0xFFFFFF, 2, 6, -4 + Math.floor(t * 24) * .37 } }) {
				for (int i = 0; i < n; i++) { double k = Math.pow(i / (n - 1.0), 1.6); double[] p = ou(lo * k); q[i] = new double[] { p[0], p[1], p[2], w * o[0] * f * bat * (pa * .5 + (1 - pa * .5) * Math.min(1, lo * k / 4)), o[1] * Math.min(1, f * 1.4) * (i == 0 ? 0 : pa + (1 - pa) * Math.min(1, lo * k / 4)) }; }
				SortsDessin.ruban((int) o[3], q, o[4], t * o[5], (int) o[2], (int) o[2]);
			}
			// des rubans d'or qui s'enroulent et s'ouvrent quand la lumière retombe
			int seg = (int) Math.clamp(lo * 9, 24, 200);
			for (int j = 0; j < 4; j++) {
				double[][] h = new double[seg][]; double ouvre = 1 + 1.6 * sort((t - .15) / .7), fin = Math.pow(1 - t / VIE, .8), sens = j < 2 ? 1 : -1;
				for (int i = 0; i < seg; i++) { double k = Math.pow(i / (seg - 1.0), 1.5), g = lo * k, an = j * Math.PI + (j > 1 ? .8 : 0) + sens * (g * (j < 2 ? 1.5 : 1.05) - t * 15), ra = w * (j < 2 ? 1.5 : 2.3) * ouvre * Math.min(1, .2 + g * .5), co = Math.cos(an) * ra, si = Math.sin(an) * ra; double[] p = ou(g); h[i] = new double[] { p[0] + ax[0] * co + ax[3] * si, p[1] + ax[1] * co + ax[4] * si, p[2] + ax[2] * co + ax[5] * si, w * .30 * fin, fin * (j < 2 ? 1 : .7) * Math.min(1, g / (pa < .9 ? 3.5 : 1)) }; }
				SortsDessin.ruban(3, h, 4, 0, j < 2 ? c : v, j < 2 ? 0xFFE27A : v);
			}
			// la porte d'où il sort, et les anneaux qu'il pousse devant lui
			double op = sort(t / .16), fe = 1 - doux((t - .4) / .45), rp = (.62 + .10 * palier + .5 * w) * Math.min(1, pa * 1.6), loin = pa < .5 ? 1.1 : 0; double[] p = ou(.55 + loin);
			for (int i = 0; i < 3; i++) { double[] o = ou(.45 + loin + i * .32 * op); SortsDessin.cercle(Couche.CERCLE_LUMIERE, i == 0 ? 0 : i == 1 ? 2 : 3, 2, o[0], o[1], o[2], ax, rp * op * (i == 0 ? 1.25 : i == 1 ? .85 : .55), t * (i == 1 ? -3 : 2.2), 9, i == 1 ? c : v, .9 * fe); }
			forme(0, p[0], p[1], p[2], 6 * w * pa, 0, coul(v, .5 * f)); forme(1, p[0], p[1], p[2], 3.2 * pa, t * 1.5, coul(0xFFFFFF, .7 * f));
			for (int i = 0; i < 6; i++) { double k = t * 1.9 - i * .11; if (k <= 0 || k >= 1) continue; double[] o = ou(1 + (l - 1) * sort(k)); if (l > 2) SortsDessin.cercle(i % 2 == 0 ? Couche.CERCLE_LUMIERE : Couche.FORME, i % 2 == 0 ? 3 : 2, i % 2 == 0 ? 2 : 4, o[0], o[1], o[2], ax, w * (2 + 2.6 * k), t * 4, 9, i % 2 == 0 ? c : v, .9 * (1 - k)); }
			// là où il frappe
			if (file < 1) return;
			double u = t - .07, e = Math.max(0, 1 - u / .3), op2 = sort(u / .25), fi = 1 - doux((u - .35) / .42); double[] o = ou(l - .12);
			forme(0, b[0], b[1], b[2], 3 + 3.5 * (1 - e), 0, coul(v, .5 * f + .5 * e)); forme(0, b[0], b[1], b[2], 1.7, 0, coul(0xFFFFFF, Math.max(f, e))); forme(1, b[0], b[1], b[2], 5.5 * (.7 + .3 * f), .2, coul(c, Math.max(.8 * f, e))); forme(5, b[0], b[1], b[2], 2 + 4 * (1 - e), t * 2, coul(c, .7 * e));
			SortsDessin.cercle(Couche.CERCLE_LUMIERE, 1, 2, o[0], o[1], o[2], ax, 1.7 * op2, t * 1.2, 9, v, .75 * fi); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 0, 2, o[0], o[1], o[2], ax, 2.1 * op2, -t * 1.6, 9, c, .95 * fi); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 2, 2, o[0], o[1], o[2], ax, 1.1 * op2, t * 2.4, 9, 0xFFFFFF, .8 * fi);
			if (sol != null && !sol.vide()) { sol.poser(Couche.FORME, 3, 4, 4, 4 * sort(u / .6), 0, 9, .04, v, .8 * Math.max(0, 1 - u / .6)); sol.poser(Couche.FORME, 0, 4, 4, 3.6, 0, 9, .012, melange(v, c, .5), .75 * Math.max(f, e)); }
		}
	}
}
