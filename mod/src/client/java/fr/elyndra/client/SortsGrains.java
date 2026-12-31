package fr.elyndra.client;

import fr.elyndra.client.SortsDessin.Couche;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;

/** Les grains des sorts : flammes, fumée, étincelles, braises, éclats de roche, plumes. Ils vivent ici, dans le jeu du joueur ; le serveur n'en sait rien. */
final class SortsGrains {
	private SortsGrains() {}
	static final int FLAMME = 0, BOOM = 1, FUMEE = 2, ETINCELLE = 3, BRAISE = 4, ROCHE = 5, PLUME = 6, POUSSIERE = 7, SPECTRE = 8, OBJET = 9;
	private static final int MAX = 1400, MAX_REDUIT = 350;
	static final Random h = new Random();
	private static final List<Grain> tous = new ArrayList<>();

	static final class Grain {
		int genre, image, c0 = 0xFFFFFF, c1 = 0xFFFFFF; double x, y, z, vx, vy, vz, age, vie, t0, t1, tour, vtour, poids, frein = 1, fort = 1, remous, reste; boolean pose;
		Grain vers(double x, double y, double z) { vx = x; vy = y; vz = z; return this; }
		Grain taille(double a, double b) { t0 = a; t1 = b; return this; }
		Grain coul(int a, int b) { c0 = a; c1 = b; return this; }
		Grain poids(double p, double f) { poids = p; frein = f; return this; }
		Grain fort(double f) { fort = f; return this; }
		Grain remous(double r) { remous = r; return this; }
		/** Quelle case de la planche des objets (feuille 0 à 2, fleur 3 et 4, os 5 et 6, crâne 7, côte 8, feuillage 9 à 11, motte 12, pétale 13, épine 14). */
		Grain objet(int n) { image = n; return this; }
	}
	/** Un grain neuf ; s'il y en a trop, il ne vivra pas. */
	static Grain grain(int genre, double x, double y, double z, double vie) {
		Grain g = new Grain(); g.genre = genre; g.x = x; g.y = y; g.z = z; g.vie = vie; g.tour = h.nextDouble() * Math.PI * 2; g.vtour = (h.nextDouble() - .5) * 2; g.image = h.nextInt(1000);
		if (tous.size() < (Sorts.reduit() ? MAX_REDUIT : MAX) && (Sorts.finesse >= 1 || h.nextDouble() < Sorts.finesse)) tous.add(g);
		return g;
	}
	static double al(double a, double b) { return a + h.nextDouble() * (b - a); }
	static double[] boule() { double u = h.nextDouble() * 2 - 1, t = h.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - u * u); return new double[] { r * Math.cos(t), u, r * Math.sin(t) }; }
	static int nombre() { return tous.size(); }
	static void oublier() { tous.clear(); }

	static void avancer(ClientLevel m, double dt, double temps) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int i = tous.size() - 1; i >= 0; i--) {
			Grain g = tous.get(i); g.age += dt;
			if (g.age >= g.vie) { tous.set(i, tous.getLast()); tous.removeLast(); continue; }
			if (g.pose) continue;
			double f = Math.exp(-g.frein * dt); g.vx *= f; g.vy *= f; g.vz *= f; g.vy -= g.poids * dt; g.tour += g.vtour * dt;
			if (g.remous > 0) { double q = g.image; g.vx += Math.sin(g.y * 1.7 + temps * 2.1 + q) * g.remous * dt; g.vz += Math.cos(g.x * 1.9 - temps * 1.7 + q * 1.3) * g.remous * dt; g.vy += Math.sin(g.z * 1.3 + temps * 2.6 + q * .7) * g.remous * .5 * dt; }
			double nx = g.x + g.vx * dt, ny = g.y + g.vy * dt, nz = g.z + g.vz * dt;
			if ((g.genre == ETINCELLE || g.genre == BRAISE || g.genre == ROCHE || g.genre == OBJET) && g.poids > 0 && !m.getBlockState(p.set((int) Math.floor(nx), (int) Math.floor(ny), (int) Math.floor(nz))).getCollisionShape(m, p).isEmpty()) {
				if (g.vy < 0) { g.vy *= -.38; g.vx *= .6; g.vz *= .6; g.vtour *= .5; ny = g.y; if (Math.abs(g.vy) < .8) g.pose = true; } else { g.vx *= -.3; g.vz *= -.3; g.vy *= .5; }
				nx = g.x; nz = g.z;
			}
			g.x = nx; g.y = ny; g.z = nz;
			if (g.genre == ROCHE && !g.pose && g.t0 > .12 && (g.reste += dt) > .024) { g.reste = 0; grain(FUMEE, g.x - g.vx * al(0, .024), g.y - g.vy * al(0, .024), g.z - g.vz * al(0, .024), al(.5, .95)).taille(g.t0 * 3, g.t0 * 7.5).coul(0x5E5650, 0x45413E).fort(.26).poids(-.4, 1); if (g.age < .6 && h.nextInt(2) == 0) grain(FLAMME, g.x, g.y, g.z, al(.2, .38)).taille(g.t0 * 3, g.t0 * 4); }
		}
	}

	static void dessiner() {
		for (Grain g : tous) {
			double k = g.age / g.vie, t = g.t0 + (g.t1 - g.t0) * (1 - (1 - k) * (1 - k)), a = g.fort; int c = SortsDessin.melange(g.c0, g.c1, k);
			switch (g.genre) {
				case FLAMME -> { int i = Math.min(63, (int) (k * 56)); a *= Math.min(1, k * 10); SortsDessin.face(Couche.FLAMME, i, 8, g.x, g.y, g.z, t, g.tour, SortsDessin.coul(c, a * .75)); if (k < .55) SortsDessin.face(Couche.FEU, i, 8, g.x, g.y, g.z, t * 1.02, g.tour, SortsDessin.coul(c, a * .75 * (1 - k / .55))); }
				case BOOM -> { double q = Math.pow(k, .8); SortsDessin.face(Couche.BOOM, Math.min(63, (int) (q * 63)), 8, g.x, g.y, g.z, t, g.tour, SortsDessin.coul(c, a)); if (k < .34) SortsDessin.face(Couche.FEU, Math.min(63, (int) (k * 130)), 8, g.x, g.y, g.z, t * .9, g.tour, SortsDessin.coul(0xFFFFFF, a * .8 * (1 - k / .34))); }
				case FUMEE -> SortsDessin.face(Couche.FUMEE, Math.min(15, (int) (k * 15)), 4, g.x, g.y, g.z, t, g.tour, SortsDessin.coul(c, a * Math.min(1, k * 8)));
				case ETINCELLE -> { double v = Math.sqrt(g.vx * g.vx + g.vy * g.vy + g.vz * g.vz), l = Math.min(1.1, .03 * v + .05) / Math.max(v, .01); a *= 1 - k * k; if (g.pose || v < .5) SortsDessin.forme(6, g.x, g.y + .03, g.z, t * 2.4, 0, SortsDessin.coul(c, a)); else SortsDessin.trait(Couche.FORME, 4, 4, g.x - g.vx * l, g.y - g.vy * l, g.z - g.vz * l, g.x, g.y, g.z, t, SortsDessin.coul(c, a)); }
				case BRAISE -> { double q = .7 + .3 * Math.sin(g.age * 17 + g.image); SortsDessin.forme(6, g.x, g.y + .04, g.z, t, 0, SortsDessin.coul(c, a * q * Math.min(1, k * 8) * (1 - k * k * k))); }
				case ROCHE -> SortsDessin.roche(g.image, g.x, g.y + (g.pose ? g.t0 * .5 : 0), g.z, g.t0 * Math.min(1, (1 - k) * 5), g.tour * 2, g.tour * 3.1, (1 - k) * .9);
				case PLUME -> { double b = Math.sin(g.age * 2.6 + g.image) * .5; SortsDessin.face(Couche.FORME, 8, 4, g.x + b * .3, g.y, g.z + Math.cos(g.age * 2.1 + g.image) * .15, t, g.tour * .2 + b, SortsDessin.coul(c, a * Math.min(1, k * 7) * (1 - k * k))); SortsDessin.forme(0, g.x + b * .3, g.y, g.z, t * 1.8, 0, SortsDessin.coul(c, .28 * a * (1 - k))); }
				case SPECTRE -> { int i = Math.min(63, (int) (k * 58)); a *= Math.min(1, k * 9); if (g.c1 >>> 24 == 0) SortsDessin.face(Couche.VOILE, i, 8, g.x, g.y, g.z, t, g.tour, SortsDessin.coul(g.c1, a * .8)); if (k < .8) SortsDessin.face(Couche.SPECTRE, i, 8, g.x, g.y, g.z, t * 1.02, g.tour, SortsDessin.coul(g.c0, a * .8 * (1 - k / .8))); }
				case OBJET -> SortsDessin.face(Couche.OBJET, g.image & 15, 4, g.x, g.y + (g.pose ? g.t0 * .12 : 0), g.z, t * Math.min(1, k * 14) * Math.min(1, (1 - k) * 6), g.tour * 1.5, 0xFF000000 | c);
				default -> SortsDessin.forme(1, g.x, g.y, g.z, t * (.7 + .5 * Math.sin(g.age * 11 + g.image)), g.tour, SortsDessin.coul(c, a * Math.min(1, k * 9) * (1 - k * k)));
			}
		}
	}
}
