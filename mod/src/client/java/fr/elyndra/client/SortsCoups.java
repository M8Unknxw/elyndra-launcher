package fr.elyndra.client;

import static fr.elyndra.client.Sorts.CLAIRE;
import static fr.elyndra.client.Sorts.TAU;
import static fr.elyndra.client.Sorts.VIVE;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Ce que la baguette fait sans arrêt : le clic gauche (une braise, un éclat de lumière, une griffe d'ombre, une épine ; le troisième coup est plus fort) et la prise en main.
 * Tout est petit et court : quelques dizaines de morceaux et une dizaine de grains par coup, jamais de lecture du sol pour un tir.
 */
final class SortsCoups {
	private SortsCoups() {}
	private static final int BLANC = 0xFFFFFFFF, NUIT = 0x170826, PROFOND = 0x7A2CE0;

	/** coup : 0, 1 ou 2, sa place dans l'enchaînement. */
	static SortsPoses.Projectile projectile(int el, int coup) { return switch (el) { case 0 -> new Braise(coup); case 1 -> new Eclat(coup); case 2 -> new Griffe(coup); default -> new Epine(coup); }; }

	/** Un ruban et, dessous, la même couleur en matière : de jour, c'est elle qu'on voit. encre : sa présence ; large : sa largeur, par rapport à la lumière. */
	private static void fil(int bande, double[][] q, double pas, double glisse, int ca, int cb, int ea, int eb, double encre, double large) {
		double[][] e = new double[q.length][]; for (int i = 0; i < q.length; i++) e[i] = new double[] { q[i][0], q[i][1], q[i][2], q[i][3] * large, q[i][4] * encre };
		SortsDessin.ruban(Couche.TRACE, bande, e, pas, glisse, ea, eb); SortsDessin.ruban(bande, q, pas, glisse, ca, cb);
	}
	/** Le grain propre à chaque Voie, lancé dans une direction. t : sa taille. */
	private static void semence(int el, double x, double y, double z, double t, double vx, double vy, double vz, double fort) {
		switch (el) {
			case 0 -> grain(SortsGrains.FLAMME, x, y, z, al(.18, .34)).taille(t, t * 1.5).vers(vx, vy + .5, vz).remous(2).fort(fort);
			case 1 -> grain(SortsGrains.POUSSIERE, x, y, z, al(.3, .6)).taille(t * .8, t * .2).vers(vx, vy + .2, vz).coul(CLAIRE[1], VIVE[1]).remous(1).poids(-.1, 1.6).fort(fort);
			case 2 -> grain(SortsGrains.SPECTRE, x, y, z, al(.28, .5)).taille(t * 1.5, t * 2.8).vers(vx, vy + .3, vz).coul(0x5A24A4, NUIT).remous(2).fort(fort);
			default -> { SortsGrains.Grain g = grain(SortsGrains.OBJET, x, y, z, al(.4, .8)).objet(SortsGrains.h.nextInt(3)).taille(t * .8, t * .5).vers(vx, vy + .5, vz).poids(3, 2).remous(2); g.vtour = al(-6, 6); }
		}
	}
	private static void gerbe(int el, double x, double y, double z, int n, double v, double[] d) { for (int i = 0; i < n; i++) { double[] b = boule(); double s = v * al(.45, 1); grain(SortsGrains.ETINCELLE, x, y, z, al(.22, .5)).taille(al(.05, .10), .02).vers(b[0] * s - d[0] * v * .3, b[1] * s - d[1] * v * .3 + .8, b[2] * s - d[2] * v * .3).coul(CLAIRE[el], el == 2 ? PROFOND : VIVE[el]).poids(6, 1.4); } }

	// ------------------------------------------------------------------ le départ, à la pointe

	private static final class Depart extends Sorts.Effet {
		final double[] o, d, ax; final int el, coup; final double r;
		Depart(double[] o, double[] d, double[] ax, int el, int coup, double taille) { this.o = o; this.d = d; this.ax = ax; this.el = el; this.coup = coup; r = (coup == 2 ? .32 : .24) * taille * (.22 + .78 * pres(o[0], o[1], o[2])); }   // petit devant ses propres yeux
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			double k = t / (coup == 2 ? .30 : .20); if (k >= 1) { fini = true; return; }
			double a = 1 - k * k, g = r * (.45 + .75 * sort(k)); Couche c = Sorts.cercle(el);
			forme(1, o[0], o[1], o[2], r * 3.4 * (1 - .4 * k), t * 4, coul(CLAIRE[el], .8 * a));
			if (coup > 0) SortsDessin.cercle(c, coup == 2 ? 0 : 2, 2, o[0] + d[0] * .12, o[1] + d[1] * .12, o[2] + d[2] * .12, ax, g, t * 5, 9, VIVE[el], .9 * a);
			if (coup == 2) SortsDessin.cercle(c, 2, 2, o[0] + d[0] * (.2 + .5 * sort(k)), o[1] + d[1] * (.2 + .5 * sort(k)), o[2] + d[2] * (.2 + .5 * sort(k)), ax, g * .62, -t * 7, 9, CLAIRE[el], .9 * a);
		}
	}

	// ------------------------------------------------------------------ le vol

	private abstract static class Coup extends SortsPoses.Projectile {
		final int coup; double fait; boolean parti;
		Coup(int coup) { this.coup = coup; }
		final boolean fort() { return coup == 2; }
		/** q : sa taille, quand il est né ; s : le chemin parcouru ; p : 1 au loin, moins tout près des yeux. */
		abstract void corps(double t, double x, double y, double z, double s, double q, double p);
		@Override final void toucher(double x, double y, double z, double force) { Sorts.ajouter(new Touche(x, y, z, d, el, coup, force * (.85 + .15 * taille))); }
		@Override final void eteindre(double x, double y, double z) { for (int i = 0; i < 4; i++) { double[] b = boule(); semence(el, x, y, z, .22 * taille, b[0] + d[0] * 2, b[1], b[2] + d[2] * 2, .8); } gerbe(el, x, y, z, 3, 1.6, d); }
		@Override
		final void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {
			if (!parti) { parti = true; Sorts.ajouter(new Depart(o, d, ax, el, coup, taille)); }
			for (double pas = (Sorts.reduit() ? 1.8 : fort() ? .55 : .85) / Math.sqrt(Sorts.finesse); fait < s; fait += pas) {
				if (fait < .7) continue;                                           // rien devant les yeux de celui qui tire
				double fx = o[0] + d[0] * fait, fy = o[1] + d[1] * fait, fz = o[2] + d[2] * fait, v = vitesse * .10; double[] b = boule();
				semence(el, fx + b[0] * .06, fy + b[1] * .06, fz + b[2] * .06, .20 * taille, d[0] * v + b[0] * .6, d[1] * v + b[1] * .6, d[2] * v + b[2] * .6, .75 * pres(fx, fy, fz));
				if (al(0, 1) < .4) grain(SortsGrains.ETINCELLE, fx, fy, fz, al(.2, .45)).taille(.055, .02).vers(d[0] * v * 2 + b[0] * 1.7, d[1] * v * 2 + b[1] * 1.7 + .4, d[2] * v * 2 + b[2] * 1.7).coul(CLAIRE[el], VIVE[el]).poids(4, 1.2);
			}
			corps(t, x, y, z, s, taille * (.35 + .65 * sort(t / .10)), pres(x, y, z));
		}
		/** Une traîne droite derrière la tête : large au bout, fine derrière. */
		final double[][] traine(double x, double y, double z, double l, double w, double a, int n) { double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), g = l * k; q[i] = new double[] { x - d[0] * g, y - d[1] * g, z - d[2] * g, w * Math.pow(1 - k, .7), a * (1 - k) }; } return q; }
		/** Une spirale derrière la tête. */
		final double[][] spire(double x, double y, double z, double l, double r, double angle, double tours, double w, double a, int n) { double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), g = l * k, an = angle + k * tours * TAU, ra = r * (.45 + .85 * k), c = Math.cos(an) * ra, s = Math.sin(an) * ra; q[i] = new double[] { x - d[0] * g + ax[0] * c + ax[3] * s, y - d[1] * g + ax[1] * c + ax[4] * s, z - d[2] * g + ax[2] * c + ax[5] * s, w * (1 - k * .7), a * (1 - k * k) }; } return q; }
	}

	/** Le Feu : une braise vive et sa langue de flamme. */
	private static final class Braise extends Coup {
		Braise(int coup) { super(coup); }
		@Override
		void corps(double t, double x, double y, double z, double s, double q, double p) {
			double r = .17 * q, l = Math.min(s, fort() ? 2.6 : 1.7); double[][] w = traine(x, y, z, l, r * 2.1, .95, 9);
			for (int i = 0; i < 9; i++) w[i][3] *= 1 + .16 * Math.sin(i * 1.7 - t * 48);
			fil(0, w, 2.2, t * 6, 0xFFD27A, 0xF03A0C, 0xFF7A1E, 0xC02A08, .75, 1.05);
			if (fort()) for (int j = 0; j < 2; j++) fil(3, spire(x, y, z, Math.min(s, 2), r * 2.1 * p, j * Math.PI - t * 26, 1.6, r * .62 * p, .95, 28), 2, 0, 0xFFE59A, 0xFF4A12, 0xFF7A1E, 0xC02A08, .6, .8);
			int f = (int) (t * 40 + n * 5) % 22; double tour = t * 9 + n;
			SortsDessin.face(Couche.FLAMME, f, 8, x, y, z, r * 6.6, tour, coul(0xFFFFFF, .85)); forme(0, x, y, z, r * 9 * (.4 + .6 * p), 0, coul(0xFF5A1A, .42 * p));
			SortsDessin.face(Couche.FEU, (f + 6) % 22, 8, x, y, z, r * 6, -tour, coul(0xFFFFFF, .8)); forme(0, x, y, z, r * 3, 0, coul(0xFFF3C8, 1)); forme(1, x, y, z, r * 8 * (.4 + .6 * p), t * 3, coul(0xFFC868, .6));
		}
	}

	/** La Lumière : un éclat à deux pointes ; ses jumeaux tournent autour de lui aux coups suivants. */
	private static final class Eclat extends Coup {
		Eclat(int coup) { super(coup); }
		private void pointe(double x, double y, double z, double av, double ar, double w, int c, double a) {
			SortsDessin.trait(Couche.FORME, 4, 4, x - d[0] * ar, y - d[1] * ar, z - d[2] * ar, x + d[0] * w * .4, y + d[1] * w * .4, z + d[2] * w * .4, w, coul(c, a)); SortsDessin.trait(Couche.FORME, 4, 4, x + d[0] * av, y + d[1] * av, z + d[2] * av, x - d[0] * w * .4, y - d[1] * w * .4, z - d[2] * w * .4, w, coul(c, a));
		}
		@Override
		void corps(double t, double x, double y, double z, double s, double q, double p) {
			double l = Math.min(s, fort() ? 2.4 : 1.6), r = .15 * q; int nb = coup == 0 ? 0 : coup + 1;
			fil(3, traine(x, y, z, l, r * 1.1, .9, 6), 4, 0, CLAIRE[1], VIVE[1], 0x1FA8B8, 0x1FA8B8, .8, 1.2);
			fil(1, spire(x, y, z, Math.min(s, 2.2), .05 * q, t * 10, .7, .16 * q, .75, 12), 2.4, -t * 2, CLAIRE[1], VIVE[1], 0x36BFC8, 0x36BFC8, .4, 1);
			pointe(x, y, z, .55 * q, Math.min(s, 1.1 * q), r * 5, VIVE[1], .95); pointe(x, y, z, .38 * q, Math.min(s, .6 * q), r * 2.6, 0xFFFFFF, 1);
			for (int j = 0; j < nb; j++) { double an = j * TAU / nb + t * 17, c = Math.cos(an) * .24 * q, w = Math.sin(an) * .24 * q, bx = x - d[0] * .18 + ax[0] * c + ax[3] * w, by = y - d[1] * .18 + ax[1] * c + ax[4] * w, bz = z - d[2] * .18 + ax[2] * c + ax[5] * w; pointe(bx, by, bz, .24 * q, .5 * q, r * 2.1, CLAIRE[1], .95); }
			forme(0, x, y, z, 1.3 * q * (.4 + .6 * p), 0, coul(VIVE[1], .45 * p)); forme(1, x, y, z, 1.25 * q * (.4 + .6 * p), .3 * Math.sin(t * 20), coul(CLAIRE[1], .85));
			if (fort()) SortsDessin.cercle(Couche.CERCLE_LUMIERE, 3, 2, x - d[0] * .12, y - d[1] * .12, z - d[2] * .12, ax, .42 * q * p, t * 9, 9, CLAIRE[1], .85 * p);
		}
	}

	/** Trois griffures parallèles, penchées de « roule ». (a), (b) : les deux axes en travers ; de, a : la part tracée, de -1 à 1 ; creux : de combien leurs pointes traînent le long de e. */
	private static void griffures(double x, double y, double z, double[] a, double[] e, double roule, double l, double w, double creux, double de, double fin, double al) {
		if (fin - de < .02 || al < .02) return;
		double c = Math.cos(roule), s = Math.sin(roule); int n = 9;
		for (int g = -1; g < 2; g++) {
			double lg = l * (g == 0 ? 1 : .78), k = g * l * .40; double[][] q = new double[n][], v = new double[n][];
			for (int i = 0; i < n; i++) {
				double u = de + (fin - de) * i / (n - 1.0), m = Math.sqrt(Math.max(0, 1 - u * u)), t = lg * u, o = k + l * .10 * (1 - u * u), f = -creux * l * u * u;
				double px = x + a[0] * (c * t - s * o) + a[3] * (s * t + c * o) + e[0] * f, py = y + a[1] * (c * t - s * o) + a[4] * (s * t + c * o) + e[1] * f, pz = z + a[2] * (c * t - s * o) + a[5] * (s * t + c * o) + e[2] * f;
				q[i] = new double[] { px, py, pz, w * m, al }; v[i] = new double[] { px, py, pz, w * .42 * m, al };
			}
			fil(3, q, 4, 0, VIVE[2], VIVE[2], NUIT, NUIT, .95, 1.35); SortsDessin.ruban(3, v, 4, 0, 0xFFFFFF, CLAIRE[2]);
		}
	}

	/** L'Ombre : trois griffures qui fendent l'air, penchées d'un côté, puis de l'autre ; au troisième coup, elles se croisent. */
	private static final class Griffe extends Coup {
		Griffe(int coup) { super(coup); }
		@Override
		void corps(double t, double x, double y, double z, double s, double q, double p) {
			double l = .52 * q * sort(t / .14), w = .15 * q; 
			fil(0, traine(x, y, z, Math.min(s, fort() ? 2.2 : 1.6), .26 * q, .8, 8), 2.6, t * 5, VIVE[2], PROFOND, NUIT, NUIT, 1, 1.2);
			forme(0, x, y, z, 1.7 * q * (.4 + .6 * p), 0, coul(PROFOND, .5 * p));
			if (coup != 1) griffures(x, y, z, ax, d, .75, l, w, .75, -1, 1, .95); if (coup != 0) griffures(x, y, z, ax, d, -.75, l, w, .75, -1, 1, .95);
		}
	}

	/** La Nature : une épine lancée, deux feuilles à son pied ; au troisième coup, des ronces s'enroulent derrière elle. */
	private static final class Epine extends Coup {
		Epine(int coup) { super(coup); }
		@Override
		void corps(double t, double x, double y, double z, double s, double q, double p) {
			double l = .42 * q;
			fil(1, spire(x, y, z, Math.min(s, 2), .04 * q, t * 9, .6, .16 * q, .9, 12), 2.4, t * 2, CLAIRE[3], VIVE[3], 0x3F9A34, 0x2C7A2A, .7, 1);
			if (fort()) for (int j = 0; j < 2; j++) SortsDessin.liane(0, spire(x - d[0] * l * .5, y - d[1] * l * .5, z - d[2] * l * .5, Math.min(s, 1.5), .15 * q * p, j * Math.PI - t * 20, 1.4, .075 * q * p, 1, 24), .9, BLANC, BLANC);
			forme(0, x, y, z, 1.5 * q * (.4 + .6 * p), 0, coul(VIVE[3], .42 * p));
			SortsDessin.trait(Couche.OBJET, 14, 4, x - d[0] * l, y - d[1] * l, z - d[2] * l, x + d[0] * l, y + d[1] * l, z + d[2] * l, .42 * q, BLANC);
			for (int i = 0; i < 2 + coup; i++) { double an = i * TAU / (2 + coup) + t * 14, c = Math.cos(an) * .17 * q, w = Math.sin(an) * .17 * q, bx = x - d[0] * l * .7, by = y - d[1] * l * .7, bz = z - d[2] * l * .7; SortsDessin.trait(Couche.OBJET, i % 3, 4, bx, by, bz, bx - d[0] * .34 * q + ax[0] * c + ax[3] * w, by - d[1] * .34 * q + ax[1] * c + ax[4] * w, bz - d[2] * .34 * q + ax[2] * c + ax[5] * w, .24 * q, BLANC); }
			forme(1, x + d[0] * l, y + d[1] * l, z + d[2] * l, .85 * q * (.4 + .6 * p), t * 3, coul(CLAIRE[3], .9));
		}
	}

	// ------------------------------------------------------------------ l'impact

	private static final class Touche extends Sorts.Effet {
		final double x, y, z, f, angle = al(0, TAU); final double[] d, ax; final int el, coup; final double[][] dards;
		Touche(double x, double y, double z, double[] d, int el, int coup, double f) {
			this.x = x; this.y = y; this.z = z; this.d = d; this.el = el; this.coup = coup; this.f = f; ax = SortsDessin.axes(d[0], d[1], d[2]); boolean fort = coup == 2; double b = Sorts.reduit() ? .5 : 1;
			gerbe(el, x, y, z, (int) ((fort ? 14 : 6) * b), fort ? 6 : 4, d);
			for (int i = 0; i < (fort ? 7 : 3) * b; i++) { double[] q = boule(); double v = fort ? 2.6 : 1.7; semence(el, x + q[0] * .1, y + q[1] * .1, z + q[2] * .1, (el == 3 ? .24 : .34) * f, q[0] * v - d[0], q[1] * v + .4, q[2] * v - d[2], .9); }
			if (fort) {
				Sorts.secouer(x, y, z, .12 * f);
				if (el == 0) for (int i = 0; i < 3 * b; i++) { double[] q = boule(); grain(SortsGrains.BOOM, x + q[0] * .15, y + q[1] * .15, z + q[2] * .15, al(.4, .65)).taille(.8 * f, 1.7 * f).vers(q[0] * .8, .7, q[2] * .8).poids(-.5, 2.4); }
				if (el == 1) for (int i = 0; i < 3 * b; i++) { double[] q = boule(); grain(SortsGrains.PLUME, x, y, z, al(.8, 1.3)).taille(.30, .26).vers(q[0] * 1.6, Math.abs(q[1]) * 1.4 + .5, q[2] * 1.6).coul(0xFFFFFF, CLAIRE[1]).poids(.8, 1.5).remous(.9); }
				if (el == 3) for (int i = 0; i < 4 * b; i++) { double[] q = boule(); grain(SortsGrains.OBJET, x, y, z, al(.7, 1.1)).objet(13).taille(.20, .14).vers(q[0] * 2.2, Math.abs(q[1]) * 1.8 + .6, q[2] * 2.2).poids(2.6, 1.8).remous(2).vtour = al(-5, 5); }
			}
			int n = el == 1 ? fort ? 7 : 5 : el == 3 ? fort ? 8 : 5 : 0; dards = new double[n][];
			for (int i = 0; i < n; i++) { double an = angle + i * TAU / n + al(-.25, .25), c = Math.cos(an), s = Math.sin(an), r = al(.25, .6); double[] q = new double[4]; double l = 0; for (int j = 0; j < 3; j++) { q[j] = ax[j] * c + ax[j + 3] * s - d[j] * r; l += q[j] * q[j]; } l = Math.sqrt(l); for (int j = 0; j < 3; j++) q[j] /= l; q[3] = al(.75, 1.15); dards[i] = q; }
		}
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			boolean fort = coup == 2; double k = t / (el == 3 ? .50 : fort ? .42 : .32); if (k >= 1) { fini = true; return; }
			double o = sort(k), a = 1 - k, p = .4 + .6 * pres(x, y, z), e = Math.max(0, 1 - t / .12), g = f * (fort ? 1.25 : 1);
			// ce qui restait de la traîne finit d'arriver
			if (e > 0) { double l = 1.5 * e; SortsDessin.trait(Couche.FORME, 4, 4, x - d[0] * l, y - d[1] * l, z - d[2] * l, x, y, z, .34 * f, coul(VIVE[el], .8 * e)); }
			forme(0, x, y, z, (1.6 + 1.6 * o) * g * p, 0, coul(el == 2 ? PROFOND : VIVE[el], .75 * a * a)); if (e > 0) forme(0, x, y, z, 1.1 * g * p, 0, coul(0xFFFFFF, e)); 
			if (el != 2) forme(1, x, y, z, 2.5 * g * p * (1 - .35 * k), angle, coul(CLAIRE[el], a));
			switch (el) {
				case 0 -> { forme(7, x, y, z, 1.6 * g * o, angle, coul(0xFFA050, .8 * a)); if (fort) { forme(5, x, y, z, 2.1 * g * (.5 + .5 * o), angle, coul(0xFFC070, .8 * a)); SortsDessin.cercle(Couche.CERCLE_FEU, 2, 2, x - d[0] * .1, y - d[1] * .1, z - d[2] * .1, ax, .75 * g * o, t * 4, 9, VIVE[0], .8 * a); } }
				case 1 -> {
					forme(2, x, y, z, 2 * g * o, 0, coul(VIVE[1], .9 * a)); if (fort) SortsDessin.cercle(Couche.CERCLE_LUMIERE, 2, 2, x - d[0] * .1, y - d[1] * .1, z - d[2] * .1, ax, 1.05 * g * o, t * 3, 9, CLAIRE[1], .9 * a);
					for (double[] q : dards) { double l0 = .15 * g + .55 * g * o * q[3], l1 = l0 + .5 * g * a; SortsDessin.trait(Couche.FORME, 4, 4, x + q[0] * l0, y + q[1] * l0, z + q[2] * l0, x + q[0] * l1, y + q[1] * l1, z + q[2] * l1, .20 * g, coul(CLAIRE[1], a)); }
				}
				case 2 -> { double[] c = { SortsDessin.dx, SortsDessin.dy, SortsDessin.dz, SortsDessin.hx, SortsDessin.hy, SortsDessin.hz }; double fin = -1 + 2 * sort(k * 2.4), de = -1 + 1.9 * doux((k - .35) / .65), w = .20 * g * (1 - .6 * k); if (coup != 1) griffures(x, y, z, c, d, .75, .85 * g, w, 0, de, fin, Math.min(1, a * 1.6)); if (coup != 0) { double q = Math.max(0, k - (fort ? .14 : 0)); griffures(x, y, z, c, d, Math.PI - .75, .85 * g, w, 0, -1 + 1.9 * doux((q - .35) / .65), -1 + 2 * sort(q * 2.4), Math.min(1, a * 1.6)); } }
				default -> {
					forme(2, x, y, z, 1.8 * g * o, 0, coul(CLAIRE[3], .7 * a)); double sorti = sort(k * 4) * (1 - doux((k - .55) / .45));
					for (double[] q : dards) { double l = .75 * g * q[3] * sorti; SortsDessin.trait(Couche.OBJET, 14, 4, x, y, z, x + q[0] * l, y + q[1] * l, z + q[2] * l, .26 * g * sorti, BLANC); }
					if (fort) { double b = sort(k * 3) * (1 + .3 * Math.sin(Math.PI * Math.min(1, k * 3))) * (1 - doux((k - .7) / .3)); SortsDessin.face(Couche.OBJET, 3, 4, x - d[0] * .15, y - d[1] * .15, z - d[2] * .15, .85 * g * b, angle + k, BLANC); forme(12, x, y, z, 1.9 * g * o, -angle, coul(0xFFB4D2, .6 * a)); }
				}
			}
		}
	}

	// ------------------------------------------------------------------ la baguette prise en main

	/** La pointe de sa baguette, la même que celle du serveur (SpellEngine.wandTip) ; puis son regard. */
	private static double[] pointe(Entity e, float part) {
		Vec3 o = e.getEyePosition(part), v = e.getViewVector(part); double lx = -v.z, lz = v.x, n = Math.sqrt(lx * lx + lz * lz); if (n < 1e-3) { lx = 1; lz = 0; n = 1; }
		return new double[] { o.x + v.x * .9 + lx / n * .35, o.y + v.y * .9 - .3, o.z + v.z * .9 + lz / n * .35, v.x, v.y, v.z };
	}

	/** Le cercle de la Voie s'ouvre sous ses pieds une seconde, puis se vide : ce qu'il tenait monte en tournant et entre dans la baguette. r : le rayon du cercle. */
	static final class Prise extends SortsPoses.Pose {
		private static final double MONTE = .95, ARRIVE = 1.58; private static final int FILETS = 7;
		private @Nullable Relief sol; private boolean arrive; private double reste;
		@Override double retrait() { return .22; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (qui == null || perdu) { fini = perdu; return; }
			boolean moi = moi(); double[] b = pointe(qui, part); int v = VIVE[el], c = CLAIRE[el]; Couche ce = Sorts.cercle(el);
			double ouvre = sort(t / .40), ferme = doux((t - MONTE) / .45), R = r * (.40 + .60 * ouvre) * (1 - .75 * ferme), a = vie * (1 - ferme * ferme);
			if (a > .02) {
				if (sol == null || Math.abs(sol.x - x) + Math.abs(sol.z - z) + Math.abs(sol.y - y) > .02) sol = new Relief(m, x, y, z, r * 1.4);
				double tr = t * 3.4, tour = t + ferme * 2.4;
				sol.poser(Couche.FORME, 0, 4, 4, R * 1.3, 0, 9, .012, v, .55 * a * ouvre);
				sol.poser(ce, 0, 2, 2, R, tour * .7, tr, .020, v, a); sol.poser(ce, 1, 2, 2, R * .79, -tour * .5, tr - .2, .024, SortsDessin.melange(v, c, .5), .8 * a); sol.poser(ce, 2, 2, 2, R * .48, tour * 1.2, tr - .45, .028, c, a); sol.poser(ce, 3, 2, 2, R * 1.16, -tour * 1.5, tr - .1, .032, v, .85 * a);
				double o = (t - .30) / .42; if (o > 0 && o < 1) sol.poser(Couche.FORME, 3, 4, 4, r * (.75 + .6 * sort(o)), 0, 9, .040, c, .75 * (1 - o) * vie);
				SortsDessin.tube(0, x, y + .03, z, new double[] { 1, 0, 0, 0, 0, 1 }, 0, 1, 0, R, R * 1.03, .55 * ouvre + .5 * ferme, t * .6, 2.4, -t * 1.1, v, (moi ? .25 : .42) * a, 0);
				if (t < MONTE + .2 && (reste += dt * (el == 3 ? 12 : 16)) > 1) { reste = 0; double an = al(0, TAU), q = R * Math.sqrt(al(.15, 1)), px = x + Math.cos(an) * q, pz = z + Math.sin(an) * q; if (el == 0) grain(SortsGrains.BRAISE, px, y + .1, pz, al(.5, .9)).vers(0, al(.8, 1.7), 0).taille(.14, .04).coul(c, v).remous(2); else semence(el, px, y + .12, pz, el == 2 ? .26 : .18, 0, al(.8, 1.4), 0, .8); }
			}
			// ce que le cercle tenait monte, en filets qui s'enroulent et se resserrent
			double q = t - MONTE; if (q > 0 && t < ARRIVE + .2) for (int j = 0; j < FILETS; j++) {
				double h = 1.4 * doux((q - j * .02) / .70), q0 = Math.max(0, h - .55), q1 = Math.min(1, h); if (q1 - q0 < .02) continue;
				int n = 14; double[][] w = new double[n][];
				for (int i = 0; i < n; i++) { double k = i / (n - 1.0), u = q0 + (q1 - q0) * k, an = j * TAU / FILETS + u * 4 + t * .8, ra = r * .85 * Math.pow(1 - u, 1.2), e = Math.pow(u, 1.5); w[i] = new double[] { x + (b[0] - x) * e + Math.cos(an) * ra, y + .06 + (b[1] - y - .06) * e, z + (b[2] - z) * e + Math.sin(an) * ra, (moi ? .03 : .085) * (.15 + .85 * k), vie * (.15 + .85 * k) * (moi ? .8 : 1) }; }
				fil(3, w, 4, 0, v, c, v, v, .7, 1.1);
				if (q1 < 1) forme(1, w[n - 1][0], w[n - 1][1], w[n - 1][2], moi ? .16 : .34, t * 5, coul(c, .9 * vie));
			}
			// la pointe se remplit, puis s'éveille
			double s = moi ? .24 : .85, g = doux((t - MONTE - .15) / (ARRIVE - MONTE - .15)), f = (t - ARRIVE) / .32;
			if (g > 0 && f < 1) { double la = vie * (f > 0 ? 1 - f : 1); forme(0, b[0], b[1], b[2], s * (.5 + 1.1 * g + (f > 0 ? .9 * f : 0)), 0, coul(v, .8 * g * la)); forme(0, b[0], b[1], b[2], s * .5 * g, 0, coul(0xFFFFFF, .95 * la)); }
			if (f > 0 && !arrive) { arrive = true; for (int i = 0; i < 9; i++) { double[] e = boule(); grain(SortsGrains.ETINCELLE, b[0], b[1], b[2], al(.25, .5)).taille(moi ? .035 : .07, .02).vers(e[0] * 1.9 + b[3], e[1] * 1.9 + b[4] + .4, e[2] * 1.9 + b[5]).coul(c, v).poids(3, 1.6); } }
			if (f > 0 && f < 1) { double[] ax = SortsDessin.axes(b[3], b[4], b[5]); double e = sort(f), k = (1 - f) * vie; forme(1, b[0], b[1], b[2], s * 3.4 * (1 - .3 * f), .4 + f, coul(c, k)); SortsDessin.cercle(ce, 2, 2, b[0], b[1], b[2], ax, s * .52 * (.35 + .65 * e), t * 4, 9, c, k); SortsDessin.cercle(ce, 3, 2, b[0], b[1], b[2], ax, s * .72 * (.35 + .65 * e), -t * 5, 9, v, k); }
		}
	}
}
