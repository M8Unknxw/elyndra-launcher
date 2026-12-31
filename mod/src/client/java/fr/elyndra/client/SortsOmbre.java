package fr.elyndra.client;

import static fr.elyndra.client.Sorts.TAU;
import static fr.elyndra.client.Sorts.doux;
import static fr.elyndra.client.Sorts.pres;
import static fr.elyndra.client.Sorts.sort;
import static fr.elyndra.client.SortsDessin.coul;
import static fr.elyndra.client.SortsDessin.forme;
import static fr.elyndra.client.SortsGrains.al;
import static fr.elyndra.client.SortsGrains.boule;
import static fr.elyndra.client.SortsGrains.grain;

import fr.elyndra.client.SortsDessin.Couche;
import fr.elyndra.client.SortsDessin.Relief;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jspecify.annotations.Nullable;

/**
 * La Voie de l'Ombre : toucher funeste, malédiction, drain d'âme, explosion d'os, et les morts qu'on appelle. Une ombre se voit parce qu'elle est noire : chaque sort pose d'abord
 * une matière sombre, puis la borde de violet. De jour, c'est la matière qu'on voit ; de nuit, c'est la lumière.
 */
final class SortsOmbre {
	private SortsOmbre() {}
	private static final int VIF = 0xB05CFF, LILAS = 0xE2B8FF, NUIT = 0x170826, PROFOND = 0x7A2CE0;
	private static final double[] PLAT = { 1, 0, 0, 0, 0, 1 };

	static SortsPoses.Pose creer(int quoi, double plus) {
		return switch (quoi) { case SortsPoses.MARQUE -> new Marque(); case SortsPoses.OS -> new Os(); case SortsPoses.APPEL -> plus >= 32 ? new Roi() : new Appel(); default -> new SortsPoses.Rien(); };
	}
	static SortsPoses.Projectile projectile(int style) { return style == SortsPoses.MALEDICTION ? new Malediction() : style == SortsPoses.AME ? new Ame() : new Toucher(); }
	static SortsPoses.Lien lien(int quoi) { return new Vie(); }

	// ------------------------------------------------------------------ la matière

	/** Une brume noire au cœur violet. Le dessin n'occupe que 40 % de sa case : les tailles sont élargies ici. */
	private static SortsGrains.Grain brume(double x, double y, double z, double vie, double t0, double t1) { return grain(SortsGrains.SPECTRE, x, y, z, vie).taille(t0 * 1.7, t1 * 1.7).coul(VIF, NUIT); }
	/** La même, presque sans lumière : pour les bouffées, où vingt grains se superposent. */
	private static SortsGrains.Grain nuee(double x, double y, double z, double vie, double t0, double t1) { return brume(x, y, z, vie, t0, t1).coul(0x4A1C8C, NUIT); }
	private static void motte(double x, double y, double z, double vie, double taille, double vx, double vy, double vz) { grain(SortsGrains.OBJET, x, y, z, vie).objet(12).taille(taille, taille).coul(0x8F7FA6, 0x8F7FA6).vers(vx, vy, vz).poids(19, .3).vtour = al(-5, 5); }
	/** Le même chemin, reculé derrière l'objet : la lueur d'un os ou d'une chaîne ne doit pas le couper en deux. */
	private static double[] derriere(double x, double y, double z, double e, double large, double a) { double dx = x - SortsDessin.cx, dy = y - SortsDessin.cy, dz = z - SortsDessin.cz, l = Math.max(.1, Math.sqrt(dx * dx + dy * dy + dz * dz)); return new double[] { x + dx / l * e, y + dy / l * e, z + dz / l * e, large, a }; }
	private static void voile(int n, double x, double y, double z, double t, double r, int c, double a) { SortsDessin.face(Couche.VOILE, n, 8, x, y, z, t * 1.5, r, coul(c, a)); }
	/** Un ruban dont le dessin garde ses proportions : trop serré, il fait des poils. */
	private static void ruban(int bande, double[][] q, double pas, double glisse, int ca, int cb) { double w = 0; for (double[] p : q) w = Math.max(w, p[3]); SortsDessin.ruban(bande, q, Math.max(pas, 14 * w), glisse, ca, cb); }
	private static void fumee(double x, double y, double z, double vie, double t0, double t1, double vx, double vy, double vz) { grain(SortsGrains.FUMEE, x, y, z, vie).taille(t0, t1).vers(vx, vy, vz).coul(0x2C1646, 0x140822).fort(.55).remous(1).poids(-.2, .8); }
	private static void eclats(double x, double y, double z, int n, double v, double haut) { for (int i = 0; i < n; i++) { double[] q = boule(); double s = v * al(.4, 1); grain(SortsGrains.ETINCELLE, x, y, z, al(.35, .8)).taille(al(.05, .11), .02).vers(q[0] * s, q[1] * s * .8 + haut, q[2] * s).coul(LILAS, PROFOND).poids(3, 1.8); } }
	private static void os(double x, double y, double z, int n, double v, double haut, double taille) { for (int i = 0; i < n; i++) { double an = al(0, TAU), s = v * al(.4, 1); int k = SortsGrains.h.nextInt(9); grain(SortsGrains.OBJET, x + Math.cos(an) * .3, y, z + Math.sin(an) * .3, al(1.1, 1.9)).objet(k < 4 ? 5 : k < 6 ? 6 : k < 8 ? 8 : 7).taille(taille * al(.7, 1.15), taille).vers(Math.cos(an) * s, haut * al(.6, 1.1), Math.sin(an) * s).poids(17, .3).vtour = al(-6, 6); } }
	/** Une boule de nuit : la matière d'abord, son liseré ensuite. */
	private static void noyau(double x, double y, double z, double r, double t, double a) {
		forme(0, x, y, z, r * 6.5, 0, coul(PROFOND, .55 * a));
		for (int i = 0; i < 3; i++) voile(6 + (int) (t * 26 + i * 7) % 18, x, y, z, r * 5.6, i * 2.1 + t * (i % 2 == 0 ? 4 : -5), i == 0 ? 0x3A1660 : 0x0C0416, .95 * a);
		SortsDessin.face(Couche.SPECTRE, 8 + (int) (t * 30) % 20, 8, x, y, z, r * 9, -t * 6, coul(VIF, .30 * a)); forme(2, x, y, z, r * 2.9 * (1 + .06 * Math.sin(t * 40)), 0, coul(LILAS, .85 * a));
	}
	/** Un éclair, d'un point à l'autre, avec ses coudes ; graine : le même pendant quelques images. */
	private static void eclair(double[] a, double[] b, double large, double ampleur, long graine, double al) {
		java.util.Random g = new java.util.Random(graine); int n = 9; double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), e = ampleur * Math.sin(Math.PI * k); q[i] = new double[] { a[0] + (b[0] - a[0]) * k + (g.nextDouble() - .5) * e, a[1] + (b[1] - a[1]) * k + (g.nextDouble() - .5) * e, a[2] + (b[2] - a[2]) * k + (g.nextDouble() - .5) * e, large, al }; }
		ruban(3, q, 5, 0, VIF, VIF); for (double[] p : q) p[3] = large * .34; ruban(3, q, 5, 0, 0xFFFFFF, LILAS);
	}
	private static double[] face() { return new double[] { SortsDessin.dx, SortsDessin.dy, SortsDessin.dz, SortsDessin.hx, SortsDessin.hy, SortsDessin.hz }; }
	/** Un point de l'écran autour de (x, y, z) : u vers la droite, v vers le haut. */
	private static double[] pt(double x, double y, double z, double u, double v) { return new double[] { x + SortsDessin.dx * u + SortsDessin.hx * v, y + SortsDessin.dy * u + SortsDessin.hy * v, z + SortsDessin.dz * u + SortsDessin.hz * v }; }
	/** La tête d'un revenant, tournée vers nous : une ombre derrière, l'os de lumière devant, deux braises dans les yeux. */
	private static void tete(double x, double y, double z, double T, double tour, double a, double t) {
		double k = pres(x, y, z); a *= .3 + .7 * k;
		for (int i = 0; i < 2; i++) voile(4 + (int) (t * 18 + i * 9) % 20, x, y, z, T * 2.7, i * 2.4 + t * (i == 0 ? 1.3 : -1.7), i == 0 ? 0x2A1048 : 0x0B0414, .92 * a);
int nf = T > .9 ? 7 : 5; for (int i = 0; i < nf; i++) { double e = (i / (nf - 1.0) * 2 - 1) * .82, L = T * (.62 + .30 * Math.sin(t * 7 + i * 2.3)) * (1.15 - .45 * e * e); double[][] q = new double[6][]; for (int j = 0; j < 6; j++) { double w = j / 5.0; double[] g = pt(x, y, z, T * (.52 * e + .16 * Math.sin(t * 8 - w * 4 + i * 1.7) * w + .10 * e * w), T * (.42 - .30 * e * e) + L * w); q[j] = new double[] { g[0], g[1], g[2], T * .19 * (1 - w * .8), .75 * a * (1 - w) * Math.min(1, w * 3) }; } ruban(0, q, 2, -t * 1.6 + i * .37, VIF, PROFOND); }
		forme(0, x, y, z, T * 2.5, 0, coul(PROFOND, .35 * a)); forme(10, x, y, z, T * 1.35, tour, coul(0xA070E8, .80 * a));
		for (int g = -1; g < 2; g += 2) { double[] p = pt(x, y, z, g * T * .165, T * .055); forme(0, p[0], p[1], p[2], T * .62, 0, coul(0xF04CFF, a)); forme(6, p[0], p[1], p[2], T * .34, 0, coul(0xFFFFFF, a)); }
	}
	/** Une main d'os qui sort de terre, ouverte vers le ciel. k : 0 enfouie, 1 sortie ; vers : où elle penche. */
	private static void main(double x, double y, double z, double T, double k, double vers, double t, double ph) {
		if (k <= .03) return; double cx = Math.cos(vers), cz = Math.sin(vers), h = T * 1.25 * k, rem = .10 * Math.sin(t * 6 + ph), px = x + cx * h * (.22 + rem), py = y - T * .25 + h, pz = z + cz * h * (.22 + rem);
		SortsDessin.liane(2, new double[][] { { x, y - T * .35, z, T * .085 }, { (x + px) / 2 - cx * .03 * T, (y - T * .3 + py) / 2, (z + pz) / 2, T * .075 }, { px, py, pz, T * .10 } }, T * 1.2, 0xFFFFFF, 0xFFFFFF);
		for (int i = 0; i < 5; i++) {
			double e = (i - 2) * .42, ouvre = .55 + .30 * Math.sin(t * 5 + ph + i * .6), l = T * (i == 0 || i == 4 ? .34 : .50) * k, tx = -cz * Math.sin(e), tz = cx * Math.sin(e), ax = .35 * ouvre;
			double[] a = { px + tx * T * .16, py + T * .04, pz + tz * T * .16, T * .050 }, b = { a[0] + tx * l * .5 + cx * ax * l * .3, a[1] + l * .62 * Math.cos(e * .7), a[2] + tz * l * .5 + cz * ax * l * .3, T * .042 }, c = { b[0] + tx * l * .15 + cx * l * .55 * ouvre, b[1] + l * .42 * (1 - ouvre * .4), b[2] + tz * l * .15 + cz * l * .55 * ouvre, T * .014 };
			SortsDessin.liane(2, new double[][] { a, b, c }, T * .8, 0xFFFFFF, 0xFFFFFF);
		}
		forme(0, px, py + T * .2, pz, T * 1.3 * k, 0, coul(PROFOND, .5));
	}
	/** Les couronnes de l'ombre sur le sol, au-dessus d'une flaque de nuit. */
	private static void couronnes(Relief s, double r, double t, double trace, double a) {
		s.poser(Couche.SOL, 1, 2, 1, r * 1.12, .7, 9, .012, 0xC8A0FF, .92 * a * Math.min(1, trace)); s.poser(Couche.FORME, 15, 4, 4, r * 1.25, -t * .5, 9, .016, PROFOND, .75 * a);
		s.poser(Couche.CERCLE_OMBRE, 0, 2, 2, r, t * .5, trace, .022, VIF, a); s.poser(Couche.CERCLE_OMBRE, 1, 2, 2, r * .72, -t * .7, trace - .2, .026, 0x9A48F4, .85 * a); s.poser(Couche.CERCLE_OMBRE, 2, 2, 2, r * .44, t * .9, trace - .4, .030, LILAS, .95 * a); s.poser(Couche.CERCLE_OMBRE, 3, 2, 2, r * 1.12, -t * 1.3, trace - .1, .034, VIF, .8 * a);
	}

	// ------------------------------------------------------------------ un impact : l'ombre se resserre, puis se déchire

	private static final class Dechirure extends Sorts.Effet {
		final double x, y, z, f, angle = al(0, TAU); final double[] ax; final boolean crane; @Nullable Relief sol; boolean lu, ouvert;
		Dechirure(double x, double y, double z, double f, double[] d, boolean crane) { this.x = x; this.y = y; this.z = z; this.f = f; this.crane = crane; ax = SortsDessin.axes(d[0], d[1], d[2]); }
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			if (t > 1.5) { fini = true; return; }
			if (!lu) { lu = true; sol = new Relief(m, x, y, z, Math.min(5, 2.2 * f)); if (sol.vide()) sol = null; for (int i = 0; i < 10 * f; i++) { double[] q = boule(); double g = 1.4 * f; brume(x + q[0] * g, y + q[1] * g, z + q[2] * g, .16, .3 * f, .6 * f).vers(-q[0] * g * 7, -q[1] * g * 7, -q[2] * g * 7).fort(.9); } }
			double av = t / .11;
			if (av < 1) { forme(2, x, y, z, f * 4.6 * (1 - av) + .3, 0, coul(LILAS, .9 * av)); noyau(x, y, z, .16 * f * (1 + av), t, .9); return; }
			if (!ouvert) {
				ouvert = true; Sorts.secouer(x, y, z, .28 * f); eclats(x, y, z, (int) (18 * f), 8 * Math.sqrt(f), 1);
				for (int i = 0; i < 11 * f; i++) { double[] q = boule(); double v = al(2, 5) * Math.sqrt(f); (i % 4 == 0 ? brume(x + q[0] * f * .5, y + q[1] * f * .5, z + q[2] * f * .5, al(.4, .7), f * .6, f * 1.5) : nuee(x + q[0] * f * .4, y + q[1] * f * .4, z + q[2] * f * .4, al(.55, 1), f * .8, f * al(1.5, 2.3))).vers(q[0] * v, Math.abs(q[1]) * v * .8 + .6, q[2] * v).poids(-.5, 3.4).fort(.95); if (i % 2 == 0) fumee(x + q[0] * .3, y + q[1] * .3, z + q[2] * .3, al(.8, 1.5), f, f * 2.8, q[0] * v * .5, .9, q[2] * v * .5); }
			}
			double u = t - .11, e = Math.max(0, 1 - u / .20), k = sort(u / .45), a = Math.max(0, 1 - u / .5);
			if (e > 0) {
				for (int i = 0; i < 2; i++) voile(5 + i * 9, x, y, z, f * (1.6 + 1.6 * (1 - e)), angle + i * 2, i == 0 ? 0x2A1048 : 0x0B0414, .9 * Math.min(1, e * 2)); forme(0, x, y, z, f * (2.4 + 2.4 * (1 - e)), 0, coul(PROFOND, .7 * e)); forme(5, x, y, z, f * (3 + 3.5 * (1 - e)), angle, coul(VIF, .55 * e)); forme(1, x, y, z, f * 3.6, angle, coul(LILAS, .8 * e * e));
				for (int i = 0; i < 5; i++) { double g = f * 2.1; eclair(new double[] { x, y, z }, new double[] { x + Math.cos(angle + i * 1.257) * g, y + Math.sin(angle * 3 + i * 2.1) * .7 * g, z + Math.sin(angle + i * 1.257) * g }, .10 * f, .9 * f, (long) (u * 28) * 31 + i, e); }
			}
			if (a > 0) { SortsDessin.cercle(Couche.CERCLE_OMBRE, 0, 2, x, y, z, ax, (.5 + .8 * f) * k + .1, t * 3, 9, VIF, .9 * a); SortsDessin.cercle(Couche.CERCLE_OMBRE, 2, 2, x, y, z, ax, (.3 + .5 * f) * k + .1, -t * 4, 9, LILAS, .9 * a); }
			if (crane && u < 1) tete(x, y + .4 + u * 1.5, z, f * (.7 + .8 * sort(u / .5)), .1 * Math.sin(u * 9), .95 * (1 - doux((u - .35) / .6)), t);
			if (sol != null) { sol.poser(Couche.FORME, 3, 4, 4, f * 2.1 * sort(u / .5) + .1, 0, 9, .05, VIF, .9 * Math.max(0, 1 - u / .5)); sol.poser(Couche.SOL, 1, 2, 1, f * 1.1, angle, 9, .014, 0xC8A0FF, .8 * (1 - doux((t - .8) / .7))); sol.poser(Couche.FORME, 0, 4, 4, f * 1.9, 0, 9, .02, PROFOND, .8 * Math.exp(-u * 3)); }
		}
	}
	private static void eteinte(double x, double y, double z, double r) { for (int i = 0; i < 7; i++) { double[] q = boule(); brume(x, y, z, al(.3, .6), r * 2, r * 4).vers(q[0], q[1] + .6, q[2]).fort(.8); } eclats(x, y, z, 5, 2, .3); }

	// ------------------------------------------------------------------ toucher funeste : une main d'ombre tendue

	private static final class Toucher extends SortsPoses.Projectile {
		double fait;
		@Override void toucher(double x, double y, double z, double force) { Sorts.ajouter(new Dechirure(x, y, z, force, d, false)); }
		@Override void eteindre(double x, double y, double z) { eteinte(x, y, z, .22 * taille); }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {
			double nait = sort(t / .15), r = (.25 + .13 * taille) * nait, p = pres(x, y, z);
			for (; fait < s; fait += .34) {
				double gx = o[0] + d[0] * fait, gy = o[1] + d[1] * fait, gz = o[2] + d[2] * fait, v = vitesse * .08; double[] b = boule();
				(SortsGrains.h.nextInt(3) == 0 ? brume(gx, gy, gz, al(.35, .6), r * 2, r * 3.6) : nuee(gx + b[0] * r * .5, gy + b[1] * r * .5, gz + b[2] * r * .5, al(.45, .8), r * 2.3, r * 4.2)).vers(d[0] * v + b[0] * .4, d[1] * v + b[1] * .4 + .3, d[2] * v + b[2] * .4).remous(2.5).fort(.9 * p);
				if (al(0, 1) < .5) grain(SortsGrains.ETINCELLE, gx, gy, gz, al(.3, .7)).taille(.06, .02).vers(b[0] * 2 + d[0] * v, b[1] * 2 + d[1] * v, b[2] * 2 + d[2] * v).coul(LILAS, PROFOND).poids(1, 1.5);
			}
			noyau(x, y, z, r, t, p);
			// cinq doigts qui se tendent vers la proie, et se referment
			for (int i = 0; i < 5; i++) {
				double an = i * TAU / 5 + t * 1.6, serre = .75 + .25 * Math.sin(t * 13); int n = 7; double[][] q = new double[n][];
				for (int j = 0; j < n; j++) { double u = j / (n - 1.0), l = r * (-1.2 + 6.2 * u), g = r * (1.0 + 1.5 * Math.sin(Math.PI * Math.min(1, u * 1.15)) * serre) * (1 - .55 * u * u), c = Math.cos(an + u * .5) * g, w = Math.sin(an + u * .5) * g; q[j] = new double[] { x + d[0] * l + ax[0] * c + ax[3] * w, y + d[1] * l + ax[1] * c + ax[4] * w, z + d[2] * l + ax[2] * c + ax[5] * w, r * .52 * (1 - u * .85), p * .95 * Math.min(1, u * 4 + .2) }; }
				ruban(3, q, 3, 0, PROFOND, VIF);
			}
			// des écharpes de soie derrière elle
			double l = Math.min(s, 3.4 + 4 * r); for (int j = 0; j < 3; j++) {
				double[][] q = new double[20][]; for (int i = 0; i < 20; i++) { double k = i / 19.0, g = l * k, an = j * TAU / 3 - t * 11 + g * 1.7, ra = r * (.5 + 1.6 * k), c = Math.cos(an) * ra, w = Math.sin(an) * ra; q[i] = new double[] { x - d[0] * g + ax[0] * c + ax[3] * w, y - d[1] * g + ax[1] * c + ax[4] * w, z - d[2] * g + ax[2] * c + ax[5] * w, r * .85 * (1 - k * .7), p * .9 * (1 - k) * Math.min(1, k * 6 + .3) }; }
				ruban(j == 0 ? 0 : 1, q, 2.4, -t * 2, VIF, PROFOND);
			}
		}
	}

	// ------------------------------------------------------------------ malédiction : le sceau va devant, les chaînes traînent derrière

	private static final class Malediction extends SortsPoses.Projectile {
		double fait;
		@Override void toucher(double x, double y, double z, double force) { Sorts.ajouter(new Dechirure(x, y, z, force * 1.1, d, false)); }
		@Override void eteindre(double x, double y, double z) { eteinte(x, y, z, .24 * taille); }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {
			double nait = sort(t / .18), r = (.20 + .10 * taille) * nait, p = pres(x, y, z), R = (.62 + .36 * taille) * nait * (.5 + .5 * p);
			for (; fait < s; fait += .38) { double gx = o[0] + d[0] * fait, gy = o[1] + d[1] * fait, gz = o[2] + d[2] * fait, an = al(0, TAU), c = Math.cos(an) * R * .7, w = Math.sin(an) * R * .7; brume(gx + ax[0] * c + ax[3] * w, gy + ax[1] * c + ax[4] * w, gz + ax[2] * c + ax[5] * w, al(.35, .6), R * .8, R * 1.4).vers(al(-.3, .3), .5, al(-.3, .3)).remous(2).fort(.75 * p); if (al(0, 1) < .4) fumee(gx, gy, gz, al(.6, 1), R * .7, R * 2, 0, .4, 0); }
			// trois sceaux l'un derrière l'autre ; l'œil au milieu
			for (int i = 0; i < 3; i++) { double g = .45 - i * .30; SortsDessin.cercle(Couche.CERCLE_OMBRE, i == 0 ? 2 : i == 1 ? 0 : 3, 2, x + d[0] * g, y + d[1] * g, z + d[2] * g, ax, R * (i == 0 ? .78 : i == 1 ? 1.12 : 1.4), t * (i == 1 ? -4 : 3), 9, i == 0 ? LILAS : VIF, p * (i == 0 ? 1 : .85)); }
			double vx = x - SortsDessin.cx, vy = y - SortsDessin.cy, vz = z - SortsDessin.cz, cote = 1 - Math.min(1, 1.15 * Math.abs(vx * d[0] + vy * d[1] + vz * d[2]) / Math.max(.1, Math.sqrt(vx * vx + vy * vy + vz * vz))); noyau(x, y, z, r * 1.3, t, p); if (cote > .02) SortsDessin.cercle(Couche.CERCLE_OMBRE, 2, 2, x, y, z, face(), R * .62, -t * 2.5, 9, LILAS, .9 * p * cote); if (cote > .02) SortsDessin.cercle(Couche.CERCLE_OMBRE, 0, 2, x, y, z, face(), R * .92, t * 2, 9, VIF, .8 * p * cote);
			double l = Math.min(s, 3.2); if (l > .4) for (int j = 0; j < 3; j++) {
				double[][] q = new double[16][], b = new double[16][]; for (int i = 0; i < 16; i++) { double k = i / 15.0, g = l * k, an = j * TAU / 3 - t * 7 + g * 1.5, ra = R * (.55 + .55 * k), c = Math.cos(an) * ra, w = Math.sin(an) * ra; q[i] = new double[] { x - d[0] * g + ax[0] * c + ax[3] * w, y - d[1] * g + ax[1] * c + ax[4] * w, z - d[2] * g + ax[2] * c + ax[5] * w, .13 * (1 - k * .4) }; b[i] = derriere(q[i][0], q[i][1], q[i][2], .15, .24, .8 * p * (1 - k)); }
				SortsDessin.liane(3, q, 1.7, 0xE8D8FF, 0xA890D0); ruban(3, b, 4, 0, VIF, PROFOND);
			}
		}
	}

	// ------------------------------------------------------------------ drain d'âme : une tête de revenant et sa longue traîne

	private static final class Ame extends SortsPoses.Projectile {
		double fait;
		@Override void toucher(double x, double y, double z, double force) { Sorts.ajouter(new Dechirure(x, y, z, force, d, true)); }
		@Override void eteindre(double x, double y, double z) { eteinte(x, y, z, .34 * taille); }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {
			double nait = sort(t / .2), T = (.55 + .42 * taille) * nait, p = pres(x, y, z), h = .10 * Math.sin(t * 12);
			for (; fait < s; fait += .30) { double gx = o[0] + d[0] * fait, gy = o[1] + d[1] * fait, gz = o[2] + d[2] * fait, v = vitesse * .06; double[] b = boule(); nuee(gx + b[0] * T * .3, gy + b[1] * T * .3, gz + b[2] * T * .3, al(.45, .85), T * .9, T * 1.7).vers(d[0] * v + b[0] * .5, d[1] * v + b[1] * .5 + .4, d[2] * v + b[2] * .5).remous(3).fort(.85 * p); }
			double l = Math.min(s, 5.5); for (int j = 0; j < 6; j++) {
				int n = 18; double[][] q = new double[n][]; double an = j * TAU / 6, c0 = Math.cos(an), s0 = Math.sin(an);
				for (int i = 0; i < n; i++) { double k = i / (n - 1.0), g = l * k * (.7 + .3 * ((j * 7) % 5) / 4), on = Math.sin(t * 9 - k * 7 + j * 1.9) * .42 * k, ra = T * (.34 - .10 * k) + on * .6, c = c0 * ra - s0 * on, w = s0 * ra + c0 * on; q[i] = new double[] { x - d[0] * g + ax[0] * c + ax[3] * w, y + h - d[1] * g + ax[1] * c + ax[4] * w, z - d[2] * g + ax[2] * c + ax[5] * w, T * .34 * Math.pow(1 - k, .8), p * .8 * (1 - k) * Math.min(1, k * 7) }; }
				ruban(j % 2 == 0 ? 1 : 0, q, 2.6, -t * 2.2 + j * .3, VIF, PROFOND);
			}
			tete(x + d[0] * T * .3, y + h + d[1] * T * .3, z + d[2] * T * .3, T * 1.25, .12 * Math.sin(t * 8), Math.min(1, t * 6), t);
		}
	}

	// ------------------------------------------------------------------ la marque : l'œil au-dessus de la tête, les chaînes autour du corps

	private static final class Marque extends SortsPoses.Pose {
		double seme;
		@Override double retrait() { return .5; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			double nait = sort(t / .3), a = doux(vie), h = Math.max(.6, plus), Y = y + h + .72 + .05 * Math.sin(t * 3), R = (.46 + .05 * Math.sin(t * 8)) * (1 + 1.6 * (1 - nait)) * (1 + .6 * (1 - vie)); double[] f = face(); boolean moi = moi();
			if (!moi) {
				for (int i = 0; i < 2; i++) voile(6 + (int) (t * 16 + i * 11) % 20, x, Y, z, R * 4.2, i * 2 + t * (i == 0 ? 1.4 : -1.1), i == 0 ? 0x2A1048 : 0x0B0414, .9 * a * nait);
				SortsDessin.cercle(Couche.CERCLE_OMBRE, 2, 2, x, Y, z, f, R, .06 * Math.sin(t * 4), t * 4, LILAS, a); SortsDessin.cercle(Couche.CERCLE_OMBRE, 0, 2, x, Y, z, f, R * 1.45, t * 1.6, t * 3, VIF, .95 * a); forme(0, x, Y, z, R * 4.2, 0, coul(PROFOND, .5 * a * nait)); forme(6, x, Y, z, R * 1.1, 0, coul(0xFF5CF0, (.6 + .4 * Math.sin(t * 9)) * a));
			}
			// deux chaînes qui tournent et se resserrent
			double serre = .62 + 1.1 * (1 - sort(t / .45)) + .9 * (1 - vie);
			for (int j = 0; j < 2; j++) {
				int nn = 25; double[][] q = new double[nn][], b = new double[nn][]; double haut = h * (j == 0 ? .38 : .68), pe = j == 0 ? .22 : -.20;
				for (int i = 0; i < nn; i++) { double an = i * TAU / (nn - 1) + t * (j == 0 ? 1.5 : -1.9); q[i] = new double[] { x + Math.cos(an) * serre, y + haut + pe * Math.cos(an + j), z + Math.sin(an) * serre, .085 }; b[i] = derriere(q[i][0], q[i][1], q[i][2], .12, .20, (moi ? .3 : .75) * a); }
				if (vie > .25) SortsDessin.liane(3, q, 1.1, 0xE8D8FF, 0xE8D8FF); ruban(3, b, 4, 0, VIF, VIF);
			}
			if (vie >= 1 && !moi) for (seme += dt * 16; seme > 1; seme--) { double an = al(0, TAU); if (al(0, 1) < .6) brume(x + Math.cos(an) * R * .8, Y + al(-.3, .3), z + Math.sin(an) * R * .8, al(.5, .9), .4, .8).vers(Math.cos(an) * .3, -al(.5, 1.3), Math.sin(an) * .3).fort(.7); else grain(SortsGrains.POUSSIERE, x + Math.cos(an) * .7, y + al(.1, h), z + Math.sin(an) * .7, al(.6, 1.1)).taille(.22, .05).vers(0, al(.6, 1.4), 0).coul(LILAS, PROFOND); }
		}
	}

	// ------------------------------------------------------------------ explosion d'os : une cage thoracique géante se referme, puis vole en éclats

	private static final class Os extends SortsPoses.Pose {
		private static final double CASSE = .78; @Nullable Relief sol; boolean parti, brise; double seme; int nb;
		@Override double retrait() { return .8; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (!parti) {
				parti = true; nb = (int) Math.clamp(Math.round(r * 2.2), 8, 14); sol = new Relief(m, x, y, z, Math.min(9, r * 1.15)); Sorts.secouer(x, y, z, .7); os(x, y + .4, z, 16, 7, 11, .62); eclats(x, y + .6, z, 26, 11, 4);
				for (int i = 0; i < 16; i++) { double an = i * TAU / 16, v = r * al(2, 2.8); nuee(x + Math.cos(an) * .4, y + .4, z + Math.sin(an) * .4, al(.5, .9), 1, 2.3).vers(Math.cos(an) * v, al(.3, 1.2), Math.sin(an) * v).poids(-.5, 3); }
				for (int i = 0; i < 8; i++) motte(x + al(-1, 1), y + .2, z + al(-1, 1), al(.8, 1.3), al(.25, .5), al(-4, 4), al(5, 9), al(-4, 4));
			}
			double a = doux(vie); couronnes(sol, r, t, t * 5, a);
			double o = t / .55; if (o < 1) sol.poser(Couche.FORME, 3, 4, 4, r * 1.1 * sort(o) + .2, 0, 9, .05, LILAS, .95 * (1 - o));
			// le geyser d'ombre et le revenant qui en sort
			if (t < 1.3) { double k = t / 1.3, b = 1 - doux((k - .35) / .65); SortsDessin.tube(0, x, y, z, PLAT, 0, 1, 0, r * .20 + k * .5, r * .34 + k, 4.6 * sort(k * 3), t * 5, 3, -t * 2.6, VIF, .7 * b, 0); SortsDessin.tube(1, x, y, z, PLAT, 0, 1, 0, r * .34 + k * .7, r * .15, 5.4 * sort(k * 3), -t * 4, 6, -t * 3, VIF, .4 * b, 0); tete(x, y + 1 + 2.6 * sort(t / .9), z, r * .42 * sort(t / .3), .1 * Math.sin(t * 7), .95 * b, t); }
			double e = 1 - t / .22; if (e > 0) { forme(0, x, y + 1, z, r * 2.4, 0, coul(VIF, .6 * e)); forme(5, x, y + 1, z, r * 2.2 * (1.3 - .5 * e), .6, coul(VIF, .8 * e)); }
			// les côtes
			if (t < CASSE) for (int i = 0; i < nb; i++) {
				double g = sort((t - .02 - (i % 3) * .035) / .20), an = i * TAU / nb + .2, R = r * .80, fin = Math.clamp((Math.hypot(x + Math.cos(an) * R - SortsDessin.cx, z + Math.sin(an) * R - SortsDessin.cz) - 1.4) / 2.4, 0, 1); if (g <= 0 || fin < .1) continue; double H = r * (.72 + .12 * ((i * 5) % 3)), ferme = sort((t - .20) / .45), tremble = t > CASSE - .16 ? Math.sin(t * 90 + i) * .05 : 0; int nn = 10; double[][] q = new double[nn][], b = new double[nn][];
				for (int j = 0; j < nn; j++) { double u = j / (nn - 1.0) * g, w = R * (1 + .20 * Math.sin(Math.PI * u) - (.50 + .42 * ferme) * u * u), aa = an + tremble + .10 * u; q[j] = new double[] { x + Math.cos(aa) * w, y - .2 + H * Math.sin(u * 1.75) * (1 - .10 * ferme * u), z + Math.sin(aa) * w, .24 * (1 - .82 * j / (nn - 1.0)) * (.8 + .05 * r) * fin }; b[j] = derriere(q[j][0], q[j][1], q[j][2], .45, .62 * fin * (1 - .6 * j / (nn - 1.0)), .8 * (1 - .5 * j / (nn - 1.0))); }
				ruban(1, b, 5, -t, VIF, PROFOND); SortsDessin.liane(2, q, 7, 0xFFFFFF, 0xE8D8FF); if (g < 1) forme(0, q[0][0], y + .3, q[0][2], 1.6, 0, coul(LILAS, .7));
			} else if (!brise) {
				brise = true; Sorts.secouer(x, y, z, .5); eclats(x, y + r * .7, z, 24, 9, 1);
				for (int i = 0; i < nb; i++) { double an = i * TAU / nb + .2; for (int j = 0; j < 3; j++) { double w = r * (.8 - .22 * j); grain(SortsGrains.OBJET, x + Math.cos(an) * w, y + r * (.2 + .28 * j), z + Math.sin(an) * w, al(1, 1.7)).objet(j == 0 ? 6 : j == 1 ? 8 : 5).taille(al(.5, .8), .6).vers(Math.cos(an) * al(1, 5), al(1, 5), Math.sin(an) * al(1, 5)).poids(17, .3).vtour = al(-6, 6); } nuee(x + Math.cos(an) * r * .5, y + r * .5, z + Math.sin(an) * r * .5, al(.5, .8), .9, 2).vers(Math.cos(an) * 3, 1, Math.sin(an) * 3).poids(0, 3); }
			}
			if (vie >= 1) for (seme += dt * 26; seme > 1; seme--) { double an = al(0, TAU), w = r * Math.sqrt(al(.05, 1)); if (al(0, 1) < .5) brume(x + Math.cos(an) * w, y + .2, z + Math.sin(an) * w, al(.6, 1), .6, 1.3).vers(0, al(.6, 1.6), 0).remous(1.5).fort(.7); else grain(SortsGrains.BRAISE, x + Math.cos(an) * w, y + .1, z + Math.sin(an) * w, al(.8, 1.5)).taille(.15, .05).vers(0, al(1, 2.6), 0).coul(LILAS, PROFOND).remous(2); }
		}
	}

	// ------------------------------------------------------------------ l'appel des morts : le grand cercle, ou une seule créature qui sort de terre

	private static final class Appel extends SortsPoses.Pose {
		@Nullable Relief sol; boolean parti; double seme, x0, y0, z0;
		@Override double retrait() { return .8; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean seule = id >= 0; double R = seule ? Math.max(.9, r) : r, a = doux(vie), T = seule ? Math.min(1.1, .55 + .22 * r) : .95;
			if (!parti) { parti = true; x0 = x; y0 = y; z0 = z; sol = new Relief(m, x, y, z, Math.min(9, R * 1.2)); Sorts.secouer(x, y, z, seule ? .12 : .35); for (int i = 0; i < (seule ? 5 : 14); i++) { double an = al(0, TAU), w = R * al(.2, .9); motte(x + Math.cos(an) * w, y + .2, z + Math.sin(an) * w, al(.7, 1.2), al(.16, .34), Math.cos(an) * al(1, 3), al(4, 7), Math.sin(an) * al(1, 3)); } }
			couronnes(sol, R, t, t * (seule ? 4 : 2.8), a);
			// une colonne de brume, bordée de violet
			double k = Math.min(1, t / .5), b = (1 - doux((t - .8) / .9)) * a; if (b > 0) {
				SortsDessin.tube(0, x0, y0, z0, PLAT, 0, 1, 0, R * .98, R * .80, (seule ? 1.3 : 2.0) * sort(k), t * 1.6, 4, -t * 1.2, VIF, .60 * b, 0);
				int nv = seule ? 4 : 9; for (int i = 0; i < nv; i++) { double an = i * TAU / nv + t * .9, v = (t * .7 + i * .37) % 1, h = (seule ? 1.5 : 2.6) * v, f = Math.sin(Math.PI * v) * b, w = R * (.92 - .25 * v), g = (seule ? .8 : 1.5) * (.7 + .6 * v), px = x0 + Math.cos(an) * w, pz = z0 + Math.sin(an) * w, pr = pres(px, y0 + h, pz); voile(4 + (int) (t * 20 + i * 5) % 22, px, y0 + .3 + h, pz, g * 1.5, i * 1.3, 0x140822, .85 * f * pr); SortsDessin.face(Couche.SPECTRE, 4 + (int) (t * 20 + i * 5) % 22, 8, px, y0 + .3 + h, pz, g * 2.4, i * 1.3, coul(PROFOND, .40 * f * pr)); }
			}
			// des mains cherchent la surface, puis redescendent
			int nm = seule ? 3 : (int) Math.clamp(3 + plus, 5, 8); for (int i = 0; i < nm; i++) { double an = i * TAU / nm + 1.1 + (seule ? n : 0), w = R * (seule ? .72 : .58 + .28 * ((i * 3) % 4) / 3), s = t - .12 - i * .07, sorti = sort(s / .30) * (1 - doux((s - (seule ? .75 : 1.2)) / .45)); main(x0 + Math.cos(an) * w, y0, z0 + Math.sin(an) * w, T * (.85 + .25 * ((i * 5) % 3) / 2), sorti, an + 2.6, t, i * 1.7); }
			// des âmes montent en spirale
			if (!seule) for (int i = 0; i < 4; i++) {
				double s = t - .15 - i * .16; if (s < 0 || s > 1.9) continue; double u = s / 1.9, an = i * TAU / 4 + s * 3.2, w0 = R * (.8 - .45 * u), hy = y0 + .4 + 4.4 * u, f = Math.sin(Math.PI * Math.min(1, u * 1.1)); double[][] q = new double[14][];
				for (int j = 0; j < 14; j++) { double w = j / 13.0, aa = an - w * 1.5; q[j] = new double[] { x0 + Math.cos(aa) * (w0 + w * .3), Math.max(y0 + .1, hy - w * 1.3), z0 + Math.sin(aa) * (w0 + w * .3), .30 * (1 - w), .8 * f * (1 - w) * Math.min(1, w * 6) }; }
				ruban(1, q, 2, -t * 2, VIF, PROFOND); tete(x0 + Math.cos(an) * w0, hy, z0 + Math.sin(an) * w0, 1.05, 0, .95 * f, t + i);
			}
			if (vie >= 1) for (seme += dt * (seule ? 20 : 42); seme > 1; seme--) { double an = al(0, TAU), w = R * Math.sqrt(al(.05, 1)), q = al(0, 1); if (q < .55) brume(x0 + Math.cos(an) * w, y0 + .15, z0 + Math.sin(an) * w, al(.6, 1.1), seule ? .5 : .75, seule ? 1.1 : 1.7).vers(-Math.sin(an) * 1.2, al(.8, 2), Math.cos(an) * 1.2).remous(1.5).fort(.85); else if (q < .7) fumee(x0 + Math.cos(an) * w, y0 + .3, z0 + Math.sin(an) * w, al(.8, 1.5), .8, 2.2, 0, 1, 0); else grain(SortsGrains.BRAISE, x0 + Math.cos(an) * w, y0 + .1, z0 + Math.sin(an) * w, al(.8, 1.6)).taille(.15, .05).vers(0, al(1.2, 3), 0).coul(LILAS, PROFOND).remous(2); }
		}
	}

	// ------------------------------------------------------------------ le Seigneur des morts : le ciel s'ouvre, une tête couronnée se lève

	private static final class Roi extends SortsPoses.Pose {
		@Nullable Relief sol; boolean parti; double seme;
		@Override double retrait() { return 1; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			double a = doux(vie), C = y + 9.4;
			if (!parti) { parti = true; sol = new Relief(m, x, y, z, Math.min(9, r * 1.2)); Sorts.secouer(x, y, z, 1.1); eclats(x, y + .5, z, 40, 12, 5); os(x, y + .3, z, 18, 8, 11, .55); for (int i = 0; i < 18; i++) { double an = i * TAU / 18; nuee(x + Math.cos(an), y + .4, z + Math.sin(an), al(.7, 1.1), 1.3, 3.2).vers(Math.cos(an) * 12, .8, Math.sin(an) * 12).poids(-.4, 3); } }
			couronnes(sol, r, t, t * 2.2, a); double o = (t % 1) / .8; if (o < 1 && vie >= 1) sol.poser(Couche.FORME, 3, 4, 4, r * 1.15 * sort(o) + .2, 0, 9, .05, VIF, .75 * (1 - o));
			// la voûte : un second cercle au-dessus, des nuées, des éclairs entre les deux
			double tr = (t - .15) * 2.6; for (int i = 0; i < 3; i++) SortsDessin.cercle(Couche.CERCLE_OMBRE, i == 0 ? 0 : i == 1 ? 1 : 3, 2, x, C - i * .35, z, PLAT, r * (.95 - .22 * i) * (1 + .3 * (1 - vie)), t * (i == 1 ? -.8 : .6), tr - i * .3, i == 1 ? LILAS : VIF, .95 * a);
			for (int j = 0; j < 5; j++) { double[][] q = new double[16][]; for (int i = 0; i < 16; i++) { double k = i / 15.0, an = j * TAU / 5 + t * 1.6 + k * 2.4, w = r * (.20 + .95 * k); q[i] = new double[] { x + Math.cos(an) * w, C - .3 - .8 * (1 - k), z + Math.sin(an) * w, r * .12 * (1 - k * .4), .5 * a * Math.min(1, t * 3) * Math.sin(Math.PI * Math.min(1, k + .1)) }; } ruban(0, q, 3, t, VIF, PROFOND); }
			for (int i = 0; i < 9; i++) { double an = i * TAU / 9 + t * .8, w = r * (.45 + .5 * ((i * 4) % 3) / 2), f = a * Math.min(1, t * 2.5); voile(4 + (int) (t * 12 + i * 7) % 22, x + Math.cos(an) * w, C + .3, z + Math.sin(an) * w, 3.6, i * 1.9 + t * .3, i % 3 == 0 ? 0x2A1048 : 0x0E0618, .9 * f); }
			long pas = (long) (t * 9); java.util.Random g = new java.util.Random(pas * 77 + 5);
			if (t > .25 && vie >= 1) for (int i = 0; i < 4; i++) { double an = g.nextDouble() * TAU, w = r * (.75 + .25 * g.nextDouble()), ec = 1 - (t * 9 - pas) * .75; double[] p = { x + Math.cos(an) * w, y + .1, z + Math.sin(an) * w }; eclair(new double[] { x + Math.cos(an + .5) * r * .75, C - .5, z + Math.sin(an + .5) * r * .75 }, p, .15, 2.0, pas * 131 + i, ec); forme(0, p[0], p[1] + .3, p[2], 3, 0, coul(VIF, .7 * ec)); if (al(0, 1) < dt * 20) eclats(p[0], p[1] + .2, p[2], 5, 5, 2); }
			// la tête : elle monte, regarde, ouvre deux yeux, et se défait en fumée
			double u = t - .30, monte = sort(u / .9), f = doux(u / .4) * (1 - doux((t - duree + .5) / 1.1));
			if (f > 0) {
				double T = r * .74 * (.7 + .3 * monte), Y = y + 1.4 + 3.7 * monte, b = f * (.6 + .4 * Math.sin(t * 16)); 
				// un manteau d'ombre sous elle
				if (!moi()) for (int i = 0; i < 6; i++) { double k = i / 5.0, bal = .35 * Math.sin(t * 1.7 + i * 2.1), gr = T * (1.15 + 1.1 * k), yy = Y - T * .35 - (Y - T * .35 - y - .7) * k; double[] w = derriere(x + bal, yy, z - bal, 1.3, 0, 0); voile(5 + (int) (t * 15 + i * 6) % 20, w[0], w[1], w[2], gr, i * 1.3 + t * (i % 2 == 0 ? .5 : -.4), i % 2 == 0 ? 0x1E0A36 : 0x0B0414, .92 * f); if (i % 2 == 1) SortsDessin.face(Couche.SPECTRE, 5 + (int) (t * 15 + i * 6) % 20, 8, w[0], w[1], w[2], gr * 1.7, i * 1.3 - t * .4, coul(PROFOND, .5 * f)); }
				tete(x, Y, z, T, .07 * Math.sin(t * 2.2), f, t); couronne(x, Y, z, T, f, t);
				for (int s = -1; s < 2; s += 2) { double[] p = pt(x, Y, z, s * T * .165, T * .055); forme(1, p[0], p[1], p[2], T * 1.1 * b, .2, coul(0xFF7CF6, .8 * b)); }
			}
			// deux mains géantes, de part et d'autre
			for (int g2 = -1; g2 < 2; g2 += 2) { double s = t - .45, w = r * .98, bx = x - sz * w * g2, bz = z + sx * w * g2; main(bx, y, bz, 3.3, sort(s / .7) * (1 - doux((t - duree + .5) / .9)), Math.atan2(z - bz, x - bx), t * .5, g2); }
			for (int i = 0; i < 6; i++) { double an = i * TAU / 6 + .4, s = t - .2 - i * .06; main(x + Math.cos(an) * r * .84, y, z + Math.sin(an) * r * .84, 1.45, sort(s / .35) * (1 - doux((s - 1.9) / .5)), an + Math.PI, t, i * 1.3); }
			if (vie >= 1) for (seme += dt * 80; seme > 1; seme--) { double an = al(0, TAU), w = r * Math.sqrt(al(.1, 1)), q = al(0, 1); if (q < .5) brume(x + Math.cos(an) * w, y + .2, z + Math.sin(an) * w, al(.8, 1.4), 1, 2.4).vers(-Math.sin(an) * 2.4, al(1, 2.6), Math.cos(an) * 2.4).remous(2).fort(.85); else if (q < .7) fumee(x + Math.cos(an) * w, C - al(.2, .9), z + Math.sin(an) * w, al(1, 1.8), 1.6, 4, -Math.sin(an) * 2, -.2, Math.cos(an) * 2); else grain(SortsGrains.BRAISE, x + Math.cos(an) * w, y + .1, z + Math.sin(an) * w, al(1, 2)).taille(.18, .05).vers(-Math.sin(an), al(2, 4.5), Math.cos(an)).coul(LILAS, PROFOND).remous(3); }
		}
		/** Sept cornes d'os au-dessus du front, dans le plan de l'écran, comme la tête. */
		private static void couronne(double x, double y, double z, double T, double a, double t) {
			for (int i = 0; i < 7; i++) {
				double c = (i - 3) / 3.0, l = (i % 2 == 1 ? .62 : .40) * (1.1 - .15 * Math.abs(c)) * Math.min(1, a * 1.3), bx = .47 * c, by = .36 - .10 * c * c; if (l < .06) continue; double[][] q = new double[6][];
				for (int j = 0; j < 6; j++) { double k = j / 5.0; double[] p = pt(x, y, z, T * (bx + c * (.30 * k - .16 * k * k) * (l + .3)), T * (by + l * k)); q[j] = new double[] { p[0], p[1], p[2], T * .058 * (1 - k * .9) * Math.min(1, a * 2) }; }
				double[] h = q[5]; SortsDessin.liane(2, q, T * 1.6, 0xFFFFFF, 0xF0D8FF); forme(0, h[0], h[1], h[2], T * .34, 0, coul(VIF, .9 * a)); forme(6, h[0], h[1], h[2], T * .14, 0, coul(0xFFFFFF, a));
			}
			double[][] c = new double[9][]; for (int i = 0; i < 9; i++) { double u = i / 4.0 - 1; double[] p = pt(x, y, z, T * .50 * u, T * (.37 - .10 * u * u)); c[i] = new double[] { p[0], p[1], p[2], T * .07, a }; } ruban(3, c, 5, 0, VIF, VIF);
		}
	}

	// ------------------------------------------------------------------ vol de vie : la force quitte l'un et coule vers l'autre

	private static final class Vie extends SortsPoses.Lien {
		boolean parti; double seme; final double cote = al(-1, 1);
		@Override double duree() { return .95; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double k) {
			double lx = b[0] - a[0], lz = b[2] - a[2], l = Math.max(.3, Math.sqrt(lx * lx + lz * lz)); double[] c = { (a[0] + b[0]) / 2 - lz / l * cote * 1.3, Math.max(a[1], b[1]) + .5 + l * .10, (a[2] + b[2]) / 2 + lx / l * cote * 1.3 };
			if (!parti) { parti = true; eclats(a[0], a[1], a[2], 8, 3, 1); for (int i = 0; i < 4; i++) { double[] q = boule(); brume(a[0] + q[0] * .3, a[1] + q[1] * .3, a[2] + q[2] * .3, al(.4, .7), .6, 1.2).vers(q[0], .8, q[2]).fort(.8); } }
			double avant = sort(k * 1.7), queue = doux((k - .45) / .55), f = 1 - doux((k - .7) / .3), p = pres(b[0], b[1], b[2]); int n = 22;
			for (int j = 0; j < 4; j++) {
				double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double u = queue + (avant - queue) * i / (n - 1.0), an = j * TAU / 3 + u * 9 - t * 9, e = j == 3 ? 0 : .22 * Math.sin(Math.PI * u); double[] w = SortsPoses.courbe(a, c, b, u); double prs = pres(w[0], w[1], w[2]); q[i] = new double[] { w[0] + Math.cos(an) * e, w[1] + Math.sin(an) * e, w[2] + Math.sin(an + 1) * e, j == 3 ? .26 * (.4 + .6 * prs) : .09, f * prs * prs * prs * Math.min(1, Math.min(i, n - 1 - i) / 3.0 + .15) * .95 }; }
				ruban(j == 3 ? 0 : 3, q, 2.2, -t * 4, PROFOND, VIF);
			}
			for (int i = 0; i < 6; i++) { double u = t * 1.7 - i * .12; if (u <= 0 || u >= 1) continue; double[] w = SortsPoses.courbe(a, c, b, u), v = SortsPoses.courbe(a, c, b, Math.max(0, u - .09)); double g = .55 * (.4 + .6 * pres(w[0], w[1], w[2])); SortsDessin.trait(Couche.FORME, 4, 4, v[0], v[1], v[2], w[0], w[1], w[2], g * .6, coul(LILAS, .9 * f)); forme(0, w[0], w[1], w[2], g * 1.5, 0, coul(VIF, .85 * f)); forme(6, w[0], w[1], w[2], g, 0, coul(LILAS, f)); }
			for (seme += dt * 44 * f; seme > 1; seme--) { double[] w = SortsPoses.courbe(a, c, b, al(queue, avant)); if (pres(w[0], w[1], w[2]) > .5) nuee(w[0], w[1], w[2], al(.4, .7), .45, .9).vers(al(-.3, .3), al(.1, .5), al(-.3, .3)).fort(.7); }
			double u = (t - .45) / .4; if (u > 0 && u < 1 && p > .45) { forme(2, b[0], b[1], b[2], 1.8 * (1 - u) + .3, 0, coul(LILAS, .8 * Math.sin(Math.PI * u))); forme(0, b[0], b[1], b[2], 2, 0, coul(VIF, .5 * Math.sin(Math.PI * u))); }
		}
	}
}
