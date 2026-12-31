package fr.elyndra.client;

import static fr.elyndra.client.Sorts.TAU;
import static fr.elyndra.client.Sorts.doux;
import static fr.elyndra.client.Sorts.sort;
import static fr.elyndra.client.SortsDessin.coul;
import static fr.elyndra.client.SortsDessin.forme;
import static fr.elyndra.client.SortsDessin.sq;
import static fr.elyndra.client.SortsGrains.al;
import static fr.elyndra.client.SortsGrains.boule;
import static fr.elyndra.client.SortsGrains.grain;

import fr.elyndra.client.SortsDessin.Couche;
import fr.elyndra.client.SortsDessin.Relief;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** La Voie de la Nature : épine vive, haie de ronces, sève nourricière, bond sylvestre, étreinte des racines, gardien d'écorce, éveil de la forêt. */
final class SortsNature {
	private SortsNature() {}
	private static final int VERT = 0x6CCB4A, TILLEUL = 0xD6FF9C, OR = 0xFFE08A, ROSE = 0xFFB4D2, BLANC = 0xFFFFFFFF, BOIS = 0xE8D8C4;
	private static final double[] PLAT = { 1, 0, 0, 0, 0, 1 };

	static SortsPoses.Pose creer(int quoi, double plus) {
		return switch (quoi) {
			case SortsPoses.MUR -> new Haie();
			case SortsPoses.ELAN -> new Bond();
			case SortsPoses.SEVE, SortsPoses.NOVA, SortsPoses.SANCTUAIRE -> new Seve();
			case SortsPoses.ETREINTE -> new Etreinte();
			case SortsPoses.RACINES -> new Racines();
			case SortsPoses.EVEIL -> new Eveil();
			case SortsPoses.SOIN -> new Soin();
			case SortsPoses.APPEL -> new Appel();
			default -> new SortsPoses.Rien();
		};
	}
	static SortsPoses.Projectile projectile(int style) { return new Epine(); }
	static SortsPoses.Lien lien(int quoi) { return new Courant(quoi == SortsPoses.LIEN_VIE); }

	// ------------------------------------------------------------------ ce que tous les sorts partagent

	/** Le dessus du sol près de y, ou NaN s'il n'y en a pas. */
	private static double sol(ClientLevel m, double x, double y, double z) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(); int bx = (int) Math.floor(x), bz = (int) Math.floor(z), h = (int) Math.floor(y + .3);
		for (int by = h + 1; by >= h - 3; by--) { VoxelShape s = m.getBlockState(p.set(bx, by, bz)).getCollisionShape(m, p); if (!s.isEmpty()) return by + s.max(Direction.Axis.Y); }
		return Double.NaN;
	}
	private static double pied(ClientLevel m, double x, double y, double z) { double s = sol(m, x, y, z); return Double.isNaN(s) ? y : s; }

	private interface Courbe { double[] a(double u); }
	/** Une tige qui pousse : ronce (0), écorce (1). Ses points sont calculés une fois ; feuilles, fleurs et épines s'ouvrent à son passage. */
	private static final class Brin {
		final int bande; final double w, t0, pousse; boolean effile; final double[][] p; final List<double[]> pris = new ArrayList<>();
		Brin(int bande, double w, double t0, double pousse, int n, Courbe c) { this.bande = bande; this.w = w; this.t0 = t0; this.pousse = pousse; p = new double[n][]; for (int i = 0; i < n; i++) p[i] = c.a(i / (n - 1.0)); }
		/** Accroche en u un objet : case de la planche, taille, écart autour de la tige. */
		void porte(double u, int objet, double taille, double ecart) { double[] b = boule(); pris.add(new double[] { u, objet, taille, b[0] * ecart, b[1] * ecart * .7, b[2] * ecart, al(0, TAU) }); }
		void epine(double u, double taille) { double[] b = boule(); pris.add(new double[] { u, -1, taille, b[0], Math.abs(b[1]) * .8, b[2], 0 }); }
		double[] en(double u) { double q = Math.clamp(u, 0, 1) * (p.length - 1); int i = Math.min(p.length - 2, (int) q); double f = q - i; return new double[] { p[i][0] + (p[i + 1][0] - p[i][0]) * f, p[i][1] + (p[i + 1][1] - p[i][1]) * f, p[i][2] + (p[i + 1][2] - p[i][2]) * f }; }
		/** (ox, oy, oz) : l'origine des points ; vie : 1, puis 0 quand la tige rentre sous terre ; lueur : la sève qui brille dedans. */
		void dessiner(double t, double vie, double ox, double oy, double oz, double lueur, int seve, int teinte) {
			double g = sort((t - t0) / pousse) * doux(vie); if (t <= t0 || g <= .02) return;
			int n = Math.min(p.length, Math.max(2, (int) Math.ceil(g * (p.length - 1)) + 1)); double[][] q = new double[n][], v = lueur > .02 && (Sorts.finesse > .5 || bande == 1) ? new double[n][] : null;
			for (int i = 0; i < n; i++) {
				double u = Math.min(g, i / (p.length - 1.0)); double[] a = en(u); double l = w * Math.min(1, (g - u) * 5 + .10) * (1 - .55 * u) * (.35 + .65 * Math.min(1, vie * 1.5)), px = a[0] + ox, py = a[1] + oy, pz = a[2] + oz, vx = SortsDessin.cx - px, vy = SortsDessin.cy - py, vz = SortsDessin.cz - pz, dc = Math.max(.05, Math.sqrt(vx * vx + vy * vy + vz * vz));
				if (w > .07) l *= Math.clamp((dc - .6) / Math.max(1.6, w * 11), .22, 1); if (effile) l *= Math.min(1, .12 + u * 5); q[i] = new double[] { px, py, pz, l, 1 }; double d = Math.min(.4, l * .25 + .02) / dc;
				if (v != null) v[i] = new double[] { px + vx * d, py + vy * d, pz + vz * d, l * .6, lueur * Math.max(0, .40 + .60 * Math.sin(u * 9 - t * 5 + t0 * 20)) * Math.min(1, dc / 2.5) };
			}
			SortsDessin.liane(bande, q, 16 * w, teinte, teinte); if (v != null) SortsDessin.ruban(3, v, Math.max(1.2, 9 * w), 0, seve, seve);
			for (double[] a : pris) {
				double k = Math.min(1, (g - a[0]) * 6); if (k <= 0) continue; double[] c = en(a[0]); double x = c[0] + ox, y = c[1] + oy, z = c[2] + oz; if (sq(x - SortsDessin.cx) + sq(y - SortsDessin.cy) + sq(z - SortsDessin.cz) < 1.2) continue;
				if (a[1] < 0) { double l = a[2] * sort(k); SortsDessin.trait(Couche.OBJET, 14, 4, x, y, z, x + a[3] * l, y + a[4] * l, z + a[5] * l, l * .34, BLANC); continue; }
				double s = a[2] * k * (1 + .35 * Math.sin(Math.PI * k)); int o = (int) a[1]; SortsDessin.face(Couche.OBJET, o, 4, x + a[3], y + a[4], z + a[5], s, a[6] + .10 * Math.sin(t * 2.3 + a[6] * 3), BLANC);
				if ((o == 3 || o == 4) && lueur > .02) forme(0, x + a[3], y + a[4], z + a[5], s * 1.9, 0, coul(o == 3 ? ROSE : TILLEUL, .24 * lueur));
			}
		}
	}
	private static int feuille() { return SortsGrains.h.nextInt(3); }
	private static void feuilles(double x, double y, double z, int n, double v, double haut, double large) {
		for (int i = 0; i < n; i++) { double[] q = boule(); double s = v * al(.4, 1); SortsGrains.Grain g = grain(SortsGrains.OBJET, x + q[0] * large, y + q[1] * large * .5, z + q[2] * large, al(.9, 1.9)).objet(al(0, 1) < .82 ? feuille() : 13).taille(al(.20, .40), .16).vers(q[0] * s, Math.abs(q[1]) * s * .7 + haut, q[2] * s).poids(2.2, 1.9).remous(3); g.vtour = al(-5, 5); }
	}
	private static void mottes(double x, double y, double z, int n, double v) {
		for (int i = 0; i < n; i++) { double an = al(0, TAU), s = v * al(.3, 1); SortsGrains.Grain g = grain(SortsGrains.OBJET, x, y + .1, z, al(.7, 1.4)).objet(12).taille(al(.12, .28), .10).vers(Math.cos(an) * s * .6, s * al(.7, 1.2), Math.sin(an) * s * .6).poids(16, .3); g.vtour = al(-6, 6); }
	}
	private static void terre(double x, double y, double z, double t) { grain(SortsGrains.FUMEE, x, y + .15, z, al(.6, 1.1)).taille(t * .6, t * 1.7).vers(al(-.6, .6), al(.5, 1.1), al(-.6, .6)).coul(0x7A6048, 0x5A4838).fort(.42).remous(.8); }
	private static void pollen(double x, double y, double z, double vie, double haut) { grain(SortsGrains.BRAISE, x, y, z, vie).taille(al(.14, .26), .05).vers(al(-.3, .3), haut, al(-.3, .3)).coul(al(0, 1) < .35 ? OR : TILLEUL, VERT).remous(2.4).poids(-.1, .7); }
	private static void eclat(double x, double y, double z, double f, double a) { forme(0, x, y, z, f * 3, 0, coul(VERT, .7 * a)); forme(0, x, y, z, f * 1.1, 0, coul(0xFFFFFF, .85 * a)); forme(1, x, y, z, f * 3.6, .3, coul(TILLEUL, .9 * a)); }
	private static double trace(double t, double d) { return t < d ? 1.24 * sort(t / d) : 9; }
	private static void couronnes(Relief s, double r, double t, double trace, double a) {
		s.poser(Couche.CERCLE_NATURE, 0, 2, 2, r, t * .22, trace, .020, VERT, a); s.poser(Couche.CERCLE_NATURE, 1, 2, 2, r * .74, -t * .18, trace > 1.3 ? 9 : trace - .2, .024, 0x9BE36A, .65 * a); s.poser(Couche.CERCLE_NATURE, 2, 2, 2, r * .46, t * .4, trace > 1.3 ? 9 : trace - .4, .028, OR, .75 * a);
	}
	/** Une fleur plantée : une tige, deux feuilles, une corolle qui s'ouvre avec un petit rebond. k : de 0 (graine) à 1 (ouverte). */
	private static void fleur(double x, double y, double z, double h, double k, int objet, double t, double phase) {
		if (k <= .02) return; double g = Math.min(1, k * 1.6), o = Math.clamp((k - .4) / .6, 0, 1), pl = .10 * Math.sin(t * 1.9 + phase), hh = h * sort(g); double[][] q = new double[4][];
		for (int i = 0; i < 4; i++) { double u = i / 3.0; q[i] = new double[] { x + pl * u * u, y + hh * u, z + pl * .6 * u * u, .035, 1 }; } SortsDessin.liane(0, q, .56, BLANC, BLANC);
		for (int s = -1; s < 2; s += 2) SortsDessin.face(Couche.OBJET, 1, 4, x + s * .10, y + hh * .38, z + s * .05, .26 * g, s > 0 ? .5 : Math.PI - .5, BLANC);
		if (o > 0) { double b = o < 1 ? 1 + .4 * Math.sin(Math.PI * o) : 1; SortsDessin.face(Couche.OBJET, objet, 4, x + pl, y + hh, z + pl * .6, .42 * o * b, phase + pl, BLANC); forme(0, x + pl, y + hh, z + pl * .6, .85 * o, 0, coul(objet == 3 ? ROSE : TILLEUL, .26)); }
	}

	// ------------------------------------------------------------------ épine vive

	private static final class Epine extends SortsPoses.Projectile {
		double fait;
		@Override void eteindre(double x, double y, double z) { feuilles(x, y, z, 6, 2, .4, .1); for (int i = 0; i < 6; i++) pollen(x, y, z, al(.4, .9), .5); }
		@Override
		void toucher(double x, double y, double z, double f) {
			Sorts.secouer(x, y, z, .28 * f); feuilles(x, y, z, (int) (16 * f), 5.5, 1.5, .2);
			for (int i = 0; i < 18 * f; i++) { double[] q = boule(); double v = al(3, 7); grain(SortsGrains.ETINCELLE, x, y, z, al(.3, .7)).taille(al(.05, .10), .02).vers(q[0] * v - d[0] * 2, q[1] * v + 1, q[2] * v - d[2] * 2).coul(TILLEUL, VERT).poids(7, 1.2); }
			for (int i = 0; i < 6 * f; i++) { double[] q = boule(); grain(SortsGrains.SPECTRE, x + q[0] * .2, y + q[1] * .2, z + q[2] * .2, al(.4, .7)).taille(1.2 * f, 3.2 * f).vers(q[0] * 1.6, q[1] * 1.2 + .5, q[2] * 1.6).coul(0x8EE05A, 0x1E4A1C).fort(.7).poids(0, 2); }
			Sorts.ajouter(new Herisson(x, y, z, f, d));
		}
		@Override
		void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {
			double q = (.62 + .55 * taille) * sort(t / .12), tour = t * 16;
			for (; fait < s; fait += .34) {
				double fx = o[0] + d[0] * fait, fy = o[1] + d[1] * fait, fz = o[2] + d[2] * fait; double[] b = boule();
				if (al(0, 1) < .55) { SortsGrains.Grain g = grain(SortsGrains.OBJET, fx + b[0] * .15, fy + b[1] * .15, fz + b[2] * .15, al(.5, 1.1)).objet(al(0, 1) < .85 ? feuille() : 13).taille(al(.14, .24), .10).vers(d[0] * 2 + b[0] * 1.6, d[1] * 2 + b[1] * 1.4 + .4, d[2] * 2 + b[2] * 1.6).poids(2.4, 2).remous(3); g.vtour = al(-6, 6); }
				else pollen(fx, fy, fz, al(.4, .9), .2);
			}
			double l = Math.min(s, 3.4); int n = 12; double[][] w = new double[n][];
			for (int i = 0; i < n; i++) { double k = i / (n - 1.0); w[i] = new double[] { x - d[0] * l * k, y - d[1] * l * k, z - d[2] * l * k, .40 * taille * (1 - k * .7), .75 * (1 - k) }; }
			SortsDessin.ruban(1, w, 5.6, t * 2, TILLEUL, VERT);
			for (int j = 0; j < 2; j++) {
				int c = 26; double[][] h = new double[c][];
				for (int i = 0; i < c; i++) { double k = i / (c - 1.0), g = Math.min(s, 2.6) * k, an = j * Math.PI - tour + g * 3.6, ra = .26 * taille * (.5 + 1.1 * k), co = Math.cos(an) * ra, si = Math.sin(an) * ra; h[i] = new double[] { x - d[0] * g + ax[0] * co + ax[3] * si, y - d[1] * g + ax[1] * co + ax[4] * si, z - d[2] * g + ax[2] * co + ax[5] * si, .075 * taille * (1 - k * .6), .95 * (1 - k * k) }; }
				SortsDessin.ruban(3, h, 3, 0, j == 0 ? TILLEUL : OR, VERT);
			}
			// le dard, la pointe devant, et sa collerette de feuilles
			double pt = q * .75; SortsDessin.trait(Couche.OBJET, 14, 4, x - d[0] * pt, y - d[1] * pt, z - d[2] * pt, x + d[0] * pt, y + d[1] * pt, z + d[2] * pt, q * .42, BLANC);
			for (int i = 0; i < 4; i++) { double an = i * TAU / 4 + tour * .5, co = Math.cos(an) * q * .24, si = Math.sin(an) * q * .24, bx = x - d[0] * pt * .7, by = y - d[1] * pt * .7, bz = z - d[2] * pt * .7; SortsDessin.trait(Couche.OBJET, i % 3, 4, bx, by, bz, bx - d[0] * q * .42 + ax[0] * co + ax[3] * si, by - d[1] * q * .42 + ax[1] * co + ax[4] * si, bz - d[2] * q * .42 + ax[2] * co + ax[5] * si, q * .30, BLANC); }
			forme(0, x, y, z, q * 2.4, 0, coul(VERT, .45)); forme(1, x + d[0] * pt, y + d[1] * pt, z + d[2] * pt, q * 1.3, t * 3, coul(TILLEUL, .8));
		}
	}
	/** Là où l'épine touche : des dards jaillissent, des vrilles s'ouvrent, puis tout se fane. */
	private static final class Herisson extends Sorts.Effet {
		final double x, y, z, f; final double[] ax; final double[][] dards = new double[13][]; final List<Brin> vrilles = new ArrayList<>();
		Herisson(double x, double y, double z, double f, double[] d) {
			this.x = x; this.y = y; this.z = z; this.f = f; double[] e = SortsDessin.axes(d[0], d[1], d[2]); ax = e;
			for (int i = 0; i < dards.length; i++) { double[] b = boule(); double p = b[0] * d[0] + b[1] * d[1] + b[2] * d[2]; for (int k = 0; k < 3; k++) b[k] -= d[k] * (p + .35); double q = Math.max(.01, Math.sqrt(b[0] * b[0] + b[1] * b[1] + b[2] * b[2])); dards[i] = new double[] { b[0] / q, b[1] / q, b[2] / q, al(.8, 1.4) * f, al(0, .06) }; }
			for (int i = 0; i < 5; i++) {
				double an = i * TAU / 5 + al(-.3, .3), l = al(.7, 1.1) * f;
				Brin b = new Brin(0, .05 * f, .02, .25, 10, u -> { double ra = l * Math.sin(u * 2.2), h = l * .9 * u * (1 - u * .4), a = an + u * 1.7, co = Math.cos(a) * ra, si = Math.sin(a) * ra; return new double[] { e[0] * co + e[3] * si - d[0] * h, e[1] * co + e[4] * si - d[1] * h, e[2] * co + e[5] * si - d[2] * h }; });
				b.porte(.6, feuille(), .24, .05); b.porte(.97, i % 2 == 0 ? 3 : 4, .30, 0); vrilles.add(b);
			}
		}
		@Override
		void image(ClientLevel m, double t, double dt, float part) {
			if (t > 1.15) { fini = true; return; } double e = Math.max(0, 1 - t / .22), v = 1 - doux((t - .7) / .45), k = sort(t / .4);
			if (e > 0) eclat(x, y, z, 1.4 * f, e);
			SortsDessin.cercle(Couche.CERCLE_NATURE, 1, 2, x, y, z, ax, .95 * f * k + .05, t * 1.8, 9, TILLEUL, .8 * Math.max(0, 1 - t / .7)); SortsDessin.cercle(Couche.FORME, 3, 4, x, y, z, ax, 1.5 * f * sort(t / .4) + .1, 0, 9, VERT, .6 * Math.max(0, 1 - t / .4));
			for (double[] q : dards) { double l = q[3] * sort((t - q[4]) / .10) * v; if (t <= q[4] || l < .05) continue; SortsDessin.trait(Couche.OBJET, 14, 4, x, y, z, x + q[0] * l, y + q[1] * l, z + q[2] * l, .24 * f * v, BLANC); SortsDessin.trait(Couche.FORME, 4, 4, x, y, z, x + q[0] * l * 1.05, y + q[1] * l * 1.05, z + q[2] * l * 1.05, .10 * f, coul(TILLEUL, .7 * v)); }
			for (Brin b : vrilles) b.dessiner(t, v, x, y, z, .5, TILLEUL, BLANC);
			forme(0, x, y, z, 2.4 * f, 0, coul(VERT, .35 * v));
		}
	}

	// ------------------------------------------------------------------ haie de ronces : r est sa demi-largeur

	private static final class Haie extends SortsPoses.Pose {
		private final List<Brin> brins = new ArrayList<>(); private final List<double[]> touffes = new ArrayList<>(); private final List<Relief> sols = new ArrayList<>(); boolean pret; double seme;
		@Override double retrait() { return .8; }
		private void preparer(ClientLevel m) {
			pret = true; Sorts.secouer(x, y, z, .35); int n = (int) Math.max(8, r * 2 / .36);
			for (double s = -r + .6; s <= r - .5; s += 1.5) { Relief q = new Relief(m, x - sz * s, y, z + sx * s, 1.7); if (!q.vide()) sols.add(q); }
			for (int i = 0; i < n; i++) {
				double s = -r + 2 * r * (i + .5) / n, l = al(1.1, 2.1) * (i % 2 == 0 ? 1 : -1), h = al(1.9, 3.1) * (1 - .30 * sq(s / r)) * (1 + .06 * palier), av = al(-.30, .30), av2 = al(-.45, .45), ph = al(0, 9), t0 = .06 + Math.abs(s) / r * .26 + al(0, .08);
				double s1 = Math.clamp(s + l, -r, r), h0 = pied(m, x - sz * s, y, z + sx * s) - y - .1, h1 = pied(m, x - sz * s1, y, z + sx * s1) - y - .1; boolean arche = i % 3 != 2;
				Brin b = new Brin(0, al(.13, .21), t0, al(.34, .5), 15, u -> {
					double q = arche ? s + (s1 - s) * u + Math.sin(u * 7 + ph) * .13 : s + Math.sin(u * 5 + ph) * .34 * u + l * .3 * u * u, f = av + (av2 - av) * u + Math.sin(u * 9 + ph * 2) * .14, e = arche ? h0 + (h1 - h0) * u + h * Math.sin(Math.PI * u * .96) : h0 + h * 1.05 * Math.pow(u, .8);
					return new double[] { -sz * q + sx * f, e, sx * q + sz * f };
				});
				for (int k = 0; k < 7; k++) b.porte(.10 + k * .125, feuille(), al(.30, .46), .13);
				for (int k = 0; k < 4; k++) b.epine(.15 + k * .2, al(.30, .5));
				b.porte(al(.35, .65), 3, al(.38, .56), .16); if (i % 3 == 0) b.porte(arche ? .8 : .97, i % 2 == 0 ? 4 : 3, .36, .06);
				brins.add(b);
			}
			for (int g = -1; g < 2; g += 2) for (double s = -r + .2; s < r; s += .62) { double q = s + al(-.15, .15), f = g * al(.22, .42), px = -sz * q + sx * f, pz = sx * q + sz * f; touffes.add(new double[] { px, pied(m, x + px, y, z + pz) - y, pz, al(.85, 1.25), 9 + SortsGrains.h.nextInt(3), Math.abs(s) / r * .30 + .10, al(0, 6) }); }
		}
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (!pret) preparer(m); double front = r * 1.05 * sort(t / .40), a = doux(vie * 1.3);
			for (int i = 0; i < sols.size(); i++) { Relief s = sols.get(i); double k = Math.clamp((front - Math.hypot(s.x - x, s.z - z) + .6) * 1.5, 0, 1); if (k <= 0) continue; s.poser(Couche.SOL, 1, 2, 1, 1.35, i * 1.9, 9, .014, 0xFFFFFF, .55 * k * a); s.poser(Couche.FORME, 0, 4, 4, 1.7, 0, 9, .018, VERT, .55 * k * a); s.poser(Couche.CERCLE_NATURE, 0, 2, 2, 1.25, t * (i % 2 == 0 ? .5 : -.5), 9, .024, TILLEUL, .7 * k * a); }
			for (Brin b : brins) b.dessiner(t, vie, x, y, z, .55 * a, TILLEUL, BLANC);
			for (double[] q : touffes) { double k = t > q[5] ? sort((t - q[5]) / .30) * doux(vie) : 0; if (k > .02) { double s = q[3] * k; SortsDessin.face(Couche.OBJET, (int) q[4], 4, x + q[0], y + q[1] + s * .36, z + q[2], s, .12 * Math.sin(t * 1.6 + q[6]), BLANC); } }
			for (double s = -r + 1; s < r; s += 2) if (Math.abs(s) < front) forme(0, x - sz * s, y + .9, z + sx * s, 3.2, 0, coul(VERT, .14 * a));
			if (t < .5) for (seme += dt * 90; seme > 1; seme--) { double s = (al(0, 1) < .5 ? -1 : 1) * front * al(.75, 1), px = x - sz * s, pz = z + sx * s; if (Math.abs(s) > r) continue; double b = pied(m, px, y, pz); if (al(0, 1) < .55) mottes(px, b, pz, 1, 6); else if (al(0, 1) < .5) terre(px, b, pz, 1); else feuilles(px, b + .5, pz, 1, 3, 2.5, .3); }
			else if (vie >= 1) for (seme += dt * (5 + 2 * r); seme > 1; seme--) { double s = al(-1, 1) * r, px = x - sz * s + al(-.4, .4), pz = z + sx * s + al(-.4, .4); if (al(0, 1) < .22) feuilles(px, y + al(1, 2.2), pz, 1, .6, .2, .2); else pollen(px, y + al(.2, 1.8), pz, al(.9, 1.8), al(.3, .9)); }
			else if (al(0, 1) < dt * 40) { double s = al(-1, 1) * r; feuilles(x - sz * s, y + al(.4, 1.8), z + sx * s, 1, 1.6, .5, .3); }
		}
	}

	// ------------------------------------------------------------------ bond sylvestre

	private static final class Bond extends SortsPoses.Pose {
		private record Pas(double x, double y, double z, double t) {}
		private final List<Pas> trace = new ArrayList<>(); private final List<double[]> fleurs = new ArrayList<>(); double fait, lx = 1e9, lz, x0, y0, z0; boolean parti;
		@Override double retrait() { return 2; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean moi = moi(); double my = y + .95;
			if (!parti) { parti = true; x0 = x; y0 = y; z0 = z; Sorts.secouer(x, y, z, .2); feuilles(x, y + .8, z, 22, 6, 1.2, .4); mottes(x, y, z, 7, 5); for (int i = 0; i < 4; i++) terre(x + al(-.5, .5), y, z + al(-.5, .5), 1.3); }
			if (t < .7) {
				double k = sort(t / .5), a = (1 - doux((t - .15) / .55)) * (moi ? .5 : 1); double[] ax = { -sz, 0, sx, 0, 1, 0 };
				for (int i = 0; i < 3; i++) SortsDessin.cercle(Couche.CERCLE_NATURE, i == 2 ? 3 : i, 2, x0 + sx * i * .45 * k, y0 + 1.1, z0 + sz * i * .45 * k, ax, (.5 + 1.1 * k) * (1.1 - .22 * i), t * (i == 1 ? -4 : 3), 9, i == 1 ? TILLEUL : VERT, a);
				if (!moi) forme(0, x0, y0 + 1, z0, 3 + 2 * k, 0, coul(VERT, .7 * Math.max(0, 1 - t / .3)));
			}
			if (t <= duree && !perdu) {
				Pas av = trace.isEmpty() ? null : trace.getLast(); double e = av == null ? 0 : Math.sqrt(sq(av.x - x) + sq(av.y - my) + sq(av.z - z)); if (av == null || e > .14) { int c = av == null ? 1 : (int) Math.clamp(Math.ceil(e / .16), 1, 10); for (int i = 1; i <= c; i++) { double u = (double) i / c; trace.add(av == null ? new Pas(x, my, z, t) : new Pas(av.x + (x - av.x) * u, av.y + (my - av.y) * u, av.z + (z - av.z) * u, av.t + (t - av.t) * u)); } fait += e; }
				for (; fait > .30; fait -= .30) { double[] q = boule(); double g = moi ? .9 : .3; SortsGrains.Grain f = grain(SortsGrains.OBJET, x - sx * g + q[0] * .4, my + q[1] * .6, z - sz * g + q[2] * .4, al(.7, 1.4)).objet(al(0, 1) < .75 ? feuille() : 13).taille(al(.16, .28), .12).vers(q[0] * 1.6 - sx * 2, q[1] + .8, q[2] * 1.6 - sz * 2).poids(2.2, 1.7).remous(4); f.vtour = al(-6, 6); pollen(x - sx * g, my + q[1] * .6, z - sz * g, al(.5, 1.1), .3); }
				if (Math.hypot(lx - x, lz - z) > .55 && fleurs.size() < 48) { lx = x; lz = z; for (int i = 0; i < 3; i++) { double px = x + al(-.65, .65), pz = z + al(-.65, .65), b = sol(m, px, y, pz); if (!Double.isNaN(b)) fleurs.add(new double[] { px, b, pz, t + al(.02, .18), al(.35, .75), i == 1 ? 4 : 3, al(0, 6) }); } }
			}
			int nf = trace.size();
			if (nf > 2) for (int b = 0; b < 4; b++) {
				double[][] q = new double[nf + 1][]; double lon = 0; Pas pr = null;
				for (int i = 0; i <= nf; i++) { Pas p = i < nf ? trace.get(i) : t <= duree ? new Pas(x, my, z, t) : trace.getLast(); if (pr != null) lon += Math.sqrt(sq(p.x - pr.x) + sq(p.y - pr.y) + sq(p.z - pr.z)); pr = p; double age = t - p.t, a = Math.max(0, 1 - age / (b == 0 ? .9 : .7)), an = lon * 2.6 + b * TAU / 3 - t * 3, ra = b == 0 ? 0 : .34 + age * .7; q[nf - i] = new double[] { p.x - sz * Math.cos(an) * ra, p.y + Math.sin(an) * ra - (b == 0 ? .1 : 0), p.z + sx * Math.cos(an) * ra, b == 0 ? .62 * (.4 + .6 * a) : .10, (moi && i > nf - 4 ? .15 : 1) * (b == 0 ? .60 : .95) * a }; }
				SortsDessin.ruban(b == 0 ? 1 : 3, q, b == 0 ? 7.5 : 4, t, b == 1 ? OR : TILLEUL, VERT);
			}
			double fin = duree + retrait(); for (double[] f : fleurs) fleur(f[0], f[1], f[2], f[4], t > f[3] ? sort((t - f[3]) / .35) * (1 - doux((t - fin + .5) / .5)) : 0, (int) f[5], t, f[6]);
		}
	}

	// ------------------------------------------------------------------ sève nourricière

	private static final class Seve extends SortsPoses.Pose {
		@Nullable Relief sol; private final List<Brin> ronde = new ArrayList<>(); private final List<double[]> fleurs = new ArrayList<>(); double seme, onde;
		@Override double retrait() { return .8; }
		private void preparer(ClientLevel m) {
			sol = new Relief(m, x, y, z, Math.min(9, r * 1.1)); double rr = r;
			for (int j = 0; j < 10; j++) {
				double a0 = j * TAU / 10, larg = TAU / 5 * .92, ph = al(0, 9), h = al(.35, .8), e = j % 2 == 0 ? 1 : -1;
				Brin b = new Brin(0, .10, .1 + al(0, .15), .6, 14, u -> { double an = a0 + larg * u * e, d = rr * (.95 + .05 * Math.sin(u * 8 + ph)), px = Math.cos(an) * d, pz = Math.sin(an) * d; return new double[] { px, pied(m, x + px, y, z + pz) - y - .06 + h * Math.sin(Math.PI * u) * (.7 + .3 * Math.sin(u * 13 + ph)), pz }; });
				for (int k = 0; k < 6; k++) b.porte(.1 + k * .15, feuille(), al(.24, .36), .10); b.porte(.5, j % 2 == 0 ? 3 : 4, .36, .08); ronde.add(b);
			}
			for (int i = 0; i < 22; i++) { double an = i * 2.4, d = r * (.32 + .60 * Math.sqrt((i + .5) / 22)), px = x + Math.cos(an) * d, pz = z + Math.sin(an) * d, b = SortsNature.sol(m, px, y, pz); if (!Double.isNaN(b)) fleurs.add(new double[] { px, b, pz, .25 + d / r * .5 + al(0, .15), al(.35, .8), i % 3 == 0 ? 4 : 3, al(0, 6) }); }
		}
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (sol == null) preparer(m); double a = doux(vie), rr = Math.min(sol.r, r), nait = Math.min(1, t * 2), loin = Math.clamp((Math.hypot(x - SortsDessin.cx, z - SortsDessin.cz) - .6) / 2, .05, 1);
			sol.poser(Couche.FORME, 0, 4, 4, rr, 0, 9, .012, VERT, .36 * a * nait); couronnes(sol, rr * .96, t, trace(t, .8), .85 * a);
			for (double o = 0; o <= Math.min(t, duree - .05); o += 1) { double k = t - o; if (k < 1) { sol.poser(Couche.FORME, 3, 4, 4, rr * sort(k) + .1, 0, 9, .036, TILLEUL, .7 * (1 - k) * a); if (o >= onde && vie >= 1) { onde = o + 1; for (int i = 0; i < 12; i++) { double an = i * TAU / 12; pollen(x + Math.cos(an) * .8, y + .2, z + Math.sin(an) * .8, .9, 2.4); } } } }
			for (Brin b : ronde) b.dessiner(t, vie, x, y, z, .6 * a, TILLEUL, BLANC);
			for (double[] f : fleurs) fleur(f[0], f[1], f[2], f[4], t > f[3] ? sort((t - f[3]) / .45) * a : 0, (int) f[5], t, f[6]);
			// la source : des arcs de sève jaillissent du milieu et retombent
			double g = t > .15 ? sort((t - .15) / .6) : 0;
			if (g > .02) for (int j = 0; j < 7; j++) {
				double an = j * TAU / 7 + t * .5, h = 2.5 + .3 * Math.sin(t * 3 + j * 2), d = r * .36; int n = 13; double[][] q = new double[n][];
				for (int i = 0; i < n; i++) { double u = i / (n - 1.0) * g, w = u * .92 + .04, e = .12 + d * u, av = an + u * .7; q[i] = new double[] { x + Math.cos(av) * e, y + .1 + h * 4 * w * (1 - w), z + Math.sin(av) * e, .19 * (1 - .4 * u), .8 * a * loin * Math.min(1, u * 6 + .2) * (1 - u * u * .6) }; }
				SortsDessin.ruban(j % 2 == 0 ? 3 : 1, q, 2.4, -t * 1.6, j % 2 == 0 ? OR : TILLEUL, j % 2 == 0 ? VERT : 0x9BE36A);
			}
			forme(0, x, y + .5, z, 2.4, 0, coul(TILLEUL, .4 * a * loin)); forme(14, x, y + 1.6, z, 4.2, 0, coul(VERT, .4 * a * loin * nait));
			if (vie >= 1) for (seme += dt * (14 + 4 * r); seme > 1; seme--) { double an = al(0, TAU), d = r * Math.sqrt(al(.03, 1)); if (al(0, 1) < .12) feuilles(x + Math.cos(an) * d, y + .4, z + Math.sin(an) * d, 1, .5, 1.6, .1); else pollen(x + Math.cos(an) * d, y + .1, z + Math.sin(an) * d, al(1, 2), al(.7, 1.7)); }
		}
	}

	// ------------------------------------------------------------------ étreinte des racines

	private static final class Etreinte extends SortsPoses.Pose {
		@Nullable Relief sol; private final List<Brin> racines = new ArrayList<>(); private final List<double[]> pieds = new ArrayList<>(); double seme;
		@Override double retrait() { return .9; }
		private void preparer(ClientLevel m) {
			sol = new Relief(m, x, y, z, Math.min(9, r * 1.15)); Sorts.secouer(x, y, z, 1.1); int n = 17; double rr = r;
			for (int i = 0; i < n; i++) {
				double an = i * 2.4 + al(-.2, .2), d = r * (.22 + .74 * Math.sqrt((i + .5) / n)), px = Math.cos(an) * d, pz = Math.sin(an) * d, b = pied(m, x + px, y, z + pz) - y, h = al(1.7, 3.5) * (1 - .25 * d / r), l = al(.9, 1.9), cour = al(-.8, .8), t0 = .02 + d / r * .28, ph = al(0, 9), ux = -Math.cos(an + cour), uz = -Math.sin(an + cour);
				// elle monte, se courbe vers le milieu, puis sa pointe s'enroule
				Brin q = new Brin(1, al(.20, .36), t0, .30, 17, u -> {
					boolean bas = u < .72; double v = bas ? u / .72 : (u - .72) / .28, f = bas ? Math.sin(v * 1.45) : Math.sin(1.45) + .16 * Math.sin(v * 4.4), av = l * (bas ? Math.pow(v, 1.9) : 1 + .30 * Math.sin(v * 2.6));
					return new double[] { px + ux * av + Math.sin(u * 9 + ph) * .10, b - .15 + h * f - (bas ? 0 : (u - .72) * h * .75), pz + uz * av + Math.cos(u * 8 + ph) * .10 };
				});
				for (int k = 0; k < 4; k++) { q.epine(.18 + k * .17, al(.35, .6)); q.porte(.35 + k * .17, feuille(), al(.26, .42), .22); } if (i % 3 == 0) q.porte(.62, 3, .42, .2);
				racines.add(q); pieds.add(new double[] { px, b, pz, t0, 0 });
				if (i % 2 == 0) { double tour = al(0, 6); Brin v = new Brin(0, .075, t0 + .15, .35, 16, u -> { double[] c = q.en(u * .8); double e = .34 * (1 - u * .4), aa = u * 13 + tour; return new double[] { c[0] + Math.cos(aa) * e, c[1] + Math.sin(aa * .7) * .10, c[2] + Math.sin(aa) * e }; }); for (int k = 0; k < 4; k++) v.porte(.2 + k * .2, feuille(), .24, .06); racines.add(v); }
			}
			for (int i = 0; i < 9; i++) { double an = i * TAU / 9 + al(-.2, .2), ph = al(0, 9); racines.add(new Brin(1, .17, 0, .30, 12, u -> { double d = rr * 1.02 * u, aa = an + .35 * Math.sin(u * 5 + ph), px = Math.cos(aa) * d, pz = Math.sin(aa) * d; return new double[] { px, pied(m, x + px, y, z + pz) - y + .05 + .12 * Math.abs(Math.sin(u * 9 + ph)), pz }; })); }
		}
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (sol == null) preparer(m); double a = doux(vie), rr = Math.min(sol.r, r), e = Math.max(0, 1 - t / .3);
			sol.poser(Couche.SOL, 1, 2, 1, rr * 1.02, .7, 9, .012, 0xFFFFFF, .6 * a * Math.min(1, t * 6)); sol.poser(Couche.FORME, 0, 4, 4, rr * 1.05, 0, 9, .016, VERT, (.38 + .4 * e) * a); couronnes(sol, rr, t, trace(t, .35), .8 * a);
			if (t < .55) sol.poser(Couche.FORME, 3, 4, 4, rr * 1.1 * sort(t / .5) + .1, 0, 9, .05, TILLEUL, .9 * (1 - t / .55));
			for (Brin b : racines) b.dessiner(t, vie, x, y, z, .55 * a, b.bande == 1 ? 0x9BE36A : TILLEUL, b.bande == 1 ? BOIS : BLANC);
			for (double[] p : pieds) { if (p[4] == 0 && t > p[3]) { p[4] = 1; mottes(x + p[0], y + p[1], z + p[2], 4, 7.5); terre(x + p[0], y + p[1], z + p[2], 1.5); feuilles(x + p[0], y + p[1] + .5, z + p[2], 2, 4, 2.5, .3); } forme(0, x + p[0], y + p[1] + .35, z + p[2], 1.5, 0, coul(VERT, .22 * a * Math.min(1, t * 3))); }
			if (e > 0) { forme(0, x, y + .8, z, r * 1.8, 0, coul(VERT, .5 * e)); forme(1, x, y + .9, z, r * 1.5, .3, coul(TILLEUL, .8 * e)); }
			if (vie >= 1) for (seme += dt * 26; seme > 1; seme--) { double an = al(0, TAU), d = r * Math.sqrt(al(0, 1)); if (al(0, 1) < .2) feuilles(x + Math.cos(an) * d, y + al(1, 2.6), z + Math.sin(an) * d, 1, .7, .3, .2); else pollen(x + Math.cos(an) * d, y + al(.1, 2), z + Math.sin(an) * d, al(.8, 1.6), al(.4, 1.1)); }
			else if (al(0, 1) < dt * 40) { double[] p = pieds.get(SortsGrains.h.nextInt(pieds.size())); terre(x + p[0], y + p[1], z + p[2], 1); }
		}
	}

	// ------------------------------------------------------------------ racines autour d'une créature : r sa largeur, plus sa hauteur

	private static final class Racines extends SortsPoses.Pose {
		private final List<Brin> brins = new ArrayList<>(); boolean pret;
		@Override double retrait() { return .55; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			double ra = Math.max(.45, r * .72 + .12), h = Math.max(.9, plus * .86), a = doux(vie);
			if (!pret) {
				pret = true; mottes(x, y, z, 8, 5); for (int i = 0; i < 3; i++) terre(x + al(-.4, .4), y, z + al(-.4, .4), 1.1);
				for (int i = 0; i < 7; i++) {
					double an = i * TAU / 7 + al(-.2, .2), tour = al(3.4, 5.2) * (i % 2 == 0 ? 1 : -1), hh = h * al(.80, 1.18), ph = al(0, 9); boolean ecorce = i % 3 == 0;
					Brin b = new Brin(ecorce ? 1 : 0, (ecorce ? .14 : .10) * (.7 + .3 * ra / .5), i * .025, .38, 20, u -> { double e = ra * (u < .16 ? 1.9 - 5.6 * u : 1 + .06 * Math.sin(u * 17 + ph)) * (1 - .12 * u), aa = an + tour * u; return new double[] { Math.cos(aa) * e, -.12 + (hh + .1) * Math.pow(u, .9), Math.sin(aa) * e }; });
					for (int k = 0; k < 5; k++) b.porte(.25 + k * .16, feuille(), al(.20, .32), .07); b.epine(.4, .28); b.epine(.7, .24); b.porte(.98, i % 2 == 0 ? 3 : 4, .32, .03); brins.add(b);
				}
			}
			for (Brin b : brins) b.dessiner(t, vie, x, y, z, .65 * a, TILLEUL, b.bande == 1 ? BOIS : BLANC);
			double n = a * Math.min(1, t * 4); SortsDessin.cercle(Couche.CERCLE_NATURE, 0, 2, x, y + .05, z, PLAT, ra * 2, t * .8, 9, VERT, .8 * n); SortsDessin.cercle(Couche.CERCLE_NATURE, 2, 2, x, y + .06, z, PLAT, ra * 1.25, -t, 9, OR, .6 * n); forme(0, x, y + h * .45, z, h * 1.4, 0, coul(VERT, .20 * a));
			if (vie >= 1) { if (al(0, 1) < dt * 12) pollen(x + al(-ra, ra), y + al(0, h), z + al(-ra, ra), al(.6, 1.2), .6); } else if (al(0, 1) < dt * 40) feuilles(x, y + al(.2, h), z, 1, 2.4, .4, ra);
		}
	}

	// ------------------------------------------------------------------ éveil de la forêt : l'ultime

	private static final class Eveil extends SortsPoses.Pose {
		@Nullable Relief sol; private final List<Brin> bois = new ArrayList<>(); private final List<double[]> houppe = new ArrayList<>(), lampes = new ArrayList<>(), fleurs = new ArrayList<>(); double seme, semeB, onde, H, C;
		@Override double retrait() { return 1.3; }
		private void preparer(ClientLevel m) {
			sol = new Relief(m, x, y, z, Math.min(9, r)); Sorts.secouer(x, y, z, 1.3); H = 5.4 + .35 * palier; C = 4.1 + .25 * palier; int n = 7;
			// le tronc : sept grandes racines espacées qui montent en se tressant et ne se rejoignent qu'au-dessus des têtes. On voit, et on marche, entre elles.
			for (int i = 0; i < n; i++) {
				double a0 = i * TAU / n, tour = 1.5, ph = al(0, 9), a1 = a0 + tour, l = C * al(.75, 1), hb = al(.6, 1.9), hh = H;
				Brin b = new Brin(1, al(.40, .52), .02 * i, .85, 26, u -> {
					boolean bas = u < .62; double k = bas ? u / .62 : (u - .62) / .38, e = bas ? 2.35 - 1.95 * Math.pow(k, .62) + .05 * Math.sin(k * 9 + ph) : .40 + (l - .40) * Math.pow(k, .9), aa = bas ? a0 + tour * Math.pow(k, 1.15) : a1 + (u - .62) * .5;
					return new double[] { Math.cos(aa) * e, (bas ? hh * k : hh + hb * Math.sin(k * 1.7)) - .15, Math.sin(aa) * e };
				});
				b.porte(.30, feuille(), .4, .35); b.porte(.42, feuille(), .4, .35); b.porte(.5, 3, .5, .3); bois.add(b);
				for (int j = 0; j < 2; j++) { double da = al(-1, 1), lb = al(1, 1.8), mo = al(.5, 1.6); double[] o = b.en(.66 + j * .13); bois.add(new Brin(1, .17, .55 + .05 * i, .45, 8, u -> { double aa = a1 + da; return new double[] { o[0] + Math.cos(aa) * lb * u, o[1] + mo * Math.sin(u * 1.5), o[2] + Math.sin(aa) * lb * u }; })); }
				double sp = al(0, 6); Brin v = new Brin(0, .09, .35 + .02 * i, .8, 22, u -> { double[] c = b.en(u * .60); double e = .46 * (1 - u * .3), aa = u * 15 + sp; return new double[] { c[0] + Math.cos(aa) * e, c[1] + .1, c[2] + Math.sin(aa) * e }; });
				for (int k = 0; k < 6; k++) v.porte(.1 + k * .15, feuille(), al(.26, .40), .06); v.porte(.55, 3, .36, .1); v.porte(.9, 4, .36, .1); bois.add(v);
			}
			for (int i = 0; i < 10; i++) {
				double an = i * TAU / 10 + al(-.15, .15), ph = al(0, 9), l = r * al(.66, .92);
				Brin b = new Brin(1, .28, .05, .7, 13, u -> { double d = 2 + (l - 2) * u, aa = an + .30 * Math.sin(u * 4 + ph), px = Math.cos(aa) * d, pz = Math.sin(aa) * d; return new double[] { px, pied(m, x + px, y, z + pz) - y + .04 + .34 * sq(1 - u) - .55 * Math.max(0, 1 - u * 6) + .10 * Math.abs(Math.sin(u * 8 + ph)), pz }; });
				b.effile = true; b.porte(.4, feuille(), .34, .2); b.porte(.7, 3, .36, .2); bois.add(b);
			}
			// la houppe : un grand dôme de feuillage, plus clair en haut
			for (int i = 0; i < 82; i++) { double k = (i + .5) / 82, v = 1 - 1.18 * k, an = i * 2.39996, e = Math.sqrt(Math.max(0, 1 - v * v)) * C * 1.08; houppe.add(new double[] { Math.cos(an) * e, H + 1.75 + v * C * .66, Math.sin(an) * e, al(1.9, 2.8), i % 7 == 0 ? 11 : 9 + (i & 1), .60 + .30 * (v + .18) / 1.18 + .32 * e / C + al(0, .10), al(0, TAU), v }); }
			for (int i = 0; i < 9; i++) { double an = i * TAU / 9 + .3, d = C * (i % 2 == 0 ? .82 : .5); lampes.add(new double[] { Math.cos(an) * d, H + .35 - al(.3, 1.1), Math.sin(an) * d, al(0, 6), H + 1.1 }); }
			for (int i = 0; i < 34; i++) { double an = i * TAU / 34 + al(-.05, .05), d = r * (i % 2 == 0 ? .94 : al(.5, .86)), px = x + Math.cos(an) * d, pz = z + Math.sin(an) * d, b = SortsNature.sol(m, px, y, pz); if (!Double.isNaN(b)) fleurs.add(new double[] { px, b, pz, .6 + al(0, .6), al(.45, 1), i % 3 == 0 ? 4 : 3, al(0, 6) }); }
			mottes(x, y, z, 20, 8); feuilles(x, y + 1, z, 26, 8, 3, .8); for (int i = 0; i < 12; i++) { double an = i * TAU / 12; terre(x + Math.cos(an) * 2.2, y, z + Math.sin(an) * 2.2, 2); }
		}
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (sol == null) preparer(m); double a = doux(vie), rr = Math.min(sol.r, r), e = Math.max(0, 1 - t / .5);
			sol.poser(Couche.FORME, 0, 4, 4, rr, 0, 9, .012, VERT, (.34 + .4 * e) * a); couronnes(sol, rr * .97, t * .6, trace(t, 1), .85 * a); sol.poser(Couche.CERCLE_NATURE, 3, 2, 2, rr * .84, -t * .3, 9, .032, TILLEUL, .7 * a * Math.min(1, t));
			for (double o = 0; o <= Math.min(t, duree - .05); o += 1) { double k = (t - o) / 1.1; if (k < 1) { sol.poser(Couche.FORME, 3, 4, 4, rr * sort(k) + .1, 0, 9, .04, TILLEUL, .75 * (1 - k) * a); if (o >= onde && vie >= 1) { onde = o + 1; for (int i = 0; i < 10; i++) { double an = al(0, TAU), d = r * .9; feuilles(x + Math.cos(an) * d, y + .3, z + Math.sin(an) * d, 1, 1, 3, .2); } } } }
			for (Brin b : bois) b.dessiner(t, vie, x, y, z, (b.bande == 1 ? .38 : .5) * a, b.bande == 1 ? 0xA8E070 : TILLEUL, b.bande == 1 ? BOIS : BLANC);
			for (double[] h : houppe) {
				double k = Math.clamp((t - h[5]) / .32, 0, 1) * a; if (k <= .02) continue; double s = h[3] * k * (1 + .28 * Math.sin(Math.PI * k)); int c = 0xFF000000 | SortsDessin.melange(0x86A07C, 0xFFFFFF, .25 + .75 * (.5 + .5 * h[7]));
				SortsDessin.face(Couche.OBJET, (int) h[4], 4, x + h[0] + .10 * Math.sin(t * 1.1 + h[6]), y + h[1] + .07 * Math.sin(t * 1.5 + h[6] * 2), z + h[2], s, h[6] + .07 * Math.sin(t * 1.3 + h[6]), c);
			}
			double lum = t > .8 ? a * sort((t - .8) / .8) : 0, loin = Math.clamp(Math.hypot(x - SortsDessin.cx, z - SortsDessin.cz) / 9, .35, 1);
			if (lum > .01) {
				forme(0, x, y + H + 1.8, z, C * 3.2, 0, coul(0x9BE36A, .20 * lum));
				// de longs rayons traversent les feuilles
				for (int i = 0; i < 7; i++) {
					double an = i * TAU / 7 + t * .06, d0 = C * .45, d1 = r * (.45 + .15 * (i % 3)); double[][] q = new double[5][];
					for (int j = 0; j < 5; j++) { double u = j / 4.0, d = d0 + (d1 - d0) * u; q[j] = new double[] { x + Math.cos(an) * d, y + H + .8 - (H + .7) * u, z + Math.sin(an) * d, .35 + .45 * u, .20 * lum * loin * (.7 + .3 * Math.sin(t * .9 + i * 2)) * Math.sin(Math.PI * Math.min(1, u * .85 + .12)) }; }
					SortsDessin.ruban(3, q, 9, 0, OR, TILLEUL);
				}
				// des lanternes de sève pendues aux branches
				for (double[] l : lampes) { double b = .12 * Math.sin(t * 1.4 + l[3]), px = x + l[0] + b, py = y + l[1], pz = z + l[2] + b * .6, p = .8 + .2 * Math.sin(t * 2.6 + l[3]); SortsDessin.liane(0, new double[][] { { x + l[0], y + l[4], z + l[2], .025, 1 }, { px, py + .12, pz, .025, 1 } }, .5, BLANC, BLANC); forme(0, px, py, pz, 1.6, 0, coul(0xFFC860, .5 * lum * p)); forme(12, px, py, pz, .62, t * .5 + l[3], coul(OR, lum)); forme(0, px, py, pz, .45, 0, coul(0xFFFFFF, .8 * lum * p)); }
			}
			for (double[] f : fleurs) fleur(f[0], f[1], f[2], f[4], t > f[3] ? sort((t - f[3]) / .5) * a : 0, (int) f[5], t, f[6]);
			// au départ, la sève monte d'un coup
			if (t < 1.3) { double k = t / 1.3, b = sq(1 - k); SortsDessin.tube(1, x, y, z, PLAT, 0, 1, 0, 2.5, 1.1, H * 1.3 * sort(Math.min(1, k * 2)) + .1, t * 2, 5, -t * 2.4, TILLEUL, .7 * b, 0); forme(1, x, y + H * sort(Math.min(1, k * 1.6)), z, 6 * b, .3, coul(TILLEUL, .8 * b)); }
			if (vie >= 1) {
				if (t > 1) for (seme += dt * 17; seme > 1; seme--) { double an = al(0, TAU), d = C * 1.15 * Math.sqrt(al(.02, 1)); SortsGrains.Grain g = grain(SortsGrains.OBJET, x + Math.cos(an) * d, y + H + al(-.2, .9), z + Math.sin(an) * d, al(3, 4.6)).objet(al(0, 1) < .68 ? feuille() : 13).taille(al(.18, .30), .18).vers(al(-.5, .5), -al(.4, .9), al(-.5, .5)).poids(1.1, .8).remous(2.4); g.vtour = al(-2.5, 2.5); }
				for (semeB += dt * (12 + 2.4 * r); semeB > 1; semeB--) { double an = al(0, TAU), d = r * Math.sqrt(al(.04, 1)); pollen(x + Math.cos(an) * d, y + al(.1, 1.4), z + Math.sin(an) * d, al(1.4, 2.6), al(.4, 1.2)); }
			} else if (al(0, 1) < dt * 70) { double[] h = houppe.get(SortsGrains.h.nextInt(houppe.size())); feuilles(x + h[0], y + h[1], z + h[2], 2, 2, -.4, .8); }
		}
	}

	// ------------------------------------------------------------------ soin sur une créature

	private static final class Soin extends SortsPoses.Pose {
		double seme; boolean pret;
		@Override double retrait() { return .35; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean petit = duree < 1, moi = moi(); double h = Math.max(1, plus), ra = Math.max(.5, r * .75 + .18), k = Math.min(1, t / duree), a = Math.sin(Math.PI * Math.min(1, k * .85 + .12)) * vie, f = moi ? .4 : 1;
			if (!pret) { pret = true; if (!moi) feuilles(x, y + .3, z, petit ? 3 : 9, 1.6, 2.2, ra); }
			SortsDessin.cercle(Couche.CERCLE_NATURE, petit ? 1 : 0, 2, x, y + .05, z, PLAT, ra * (petit ? 1.5 : 2.1) * sort(t / .3) + .05, t * .9, 9, VERT, .9 * a);
			if (!petit) { SortsDessin.cercle(Couche.CERCLE_NATURE, 2, 2, x, y + .06, z, PLAT, ra * 1.35 * sort(t / .4) + .05, -t * 1.2, 9, OR, .8 * a); SortsDessin.cercle(Couche.FORME, 3, 4, x, y + .07, z, PLAT, ra * 3 * sort(t / .6) + .1, 0, 9, TILLEUL, .7 * Math.max(0, 1 - t / .6)); }
			// des tiges de lumière s'enroulent en montant, une feuille au bout de chacune
			int nb = petit ? 2 : 4;
			for (int j = 0; j < nb; j++) {
				int n = 18; double[][] q = new double[n][]; double tete = sort(Math.min(1, k * 1.25)), an = j * TAU / nb;
				for (int i = 0; i < n; i++) { double u = tete * (1 - .62 * i / (n - 1.0)), aa = an + u * 6.4 * (j % 2 == 0 ? 1 : -1), e = ra * (1.05 - .25 * u) * (moi ? 2 : 1); q[i] = new double[] { x + Math.cos(aa) * e, y + .1 + h * (moi ? .45 : 1.12) * u, z + Math.sin(aa) * e, (moi ? .035 : .10) * (1 - .7 * i / (n - 1.0)), .95 * a * f * (1 - i / (double) n) * (moi ? Math.min(1, i / 5.0) : 1) }; }
				SortsDessin.ruban(3, q, 3, 0, j % 2 == 0 ? TILLEUL : OR, VERT);
				if (!moi) { SortsDessin.face(Couche.OBJET, j % 3, 4, q[0][0], q[0][1], q[0][2], .30 * Math.min(1, a * 2), t * 4 + j, BLANC); forme(0, q[0][0], q[0][1], q[0][2], .7, 0, coul(TILLEUL, .6 * a)); }
			}
			if (!moi) { forme(0, x, y + h * .5, z, h * 1.6, 0, coul(VERT, .30 * a)); if (!petit) { forme(14, x, y + h * .75, z, h * 1.7, 0, coul(TILLEUL, .45 * a)); for (int i = 0; i < 2; i++) { double u = k * 1.5 - i * .35; if (u > 0 && u < 1) SortsDessin.cercle(Couche.CERCLE_NATURE, 3 - i * 3, 2, x, y + h * 1.1 * u, z, PLAT, ra * (1.45 - .35 * u), t * 3, 9, i == 0 ? TILLEUL : OR, .9 * Math.sin(Math.PI * u) * vie); } } }
			for (seme += dt * (petit ? 10 : moi ? 44 : 24) * vie; seme > 1; seme--) { double an = al(0, TAU), e = ra * al(.7, 1.2) * (moi ? 2.4 : 1); if (moi && al(0, 1) < .4) { SortsGrains.Grain g = grain(SortsGrains.OBJET, x + Math.cos(an) * e, y + al(.1, .8), z + Math.sin(an) * e, al(.8, 1.4)).objet(al(0, 1) < .7 ? feuille() : 13).taille(al(.12, .20), .08).vers(-Math.sin(an) * 1.6, al(1, 2), Math.cos(an) * 1.6).poids(0, .8).remous(1.5); g.vtour = al(-4, 4); continue; } pollen(x + Math.cos(an) * e, y + al(0, h * .7), z + Math.sin(an) * e, al(.6, 1.2), al(.9, 1.9)); }
		}
	}

	// ------------------------------------------------------------------ gardien d'écorce : le grand appel sous le lanceur, puis un cocon par créature

	private static final class Appel extends SortsPoses.Pose {
		@Nullable Relief sol; private final List<Brin> brins = new ArrayList<>(); boolean ouvert; double seme;
		@Override double retrait() { return .7; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean petit = id >= 0; double a = doux(vie), h = petit ? 2.5 : 3.6, ra = petit ? Math.max(.9, r * .85) : r * .62, eclot = petit ? .95 : 1.15;
			if (sol == null) {
				sol = new Relief(m, x, y, z, Math.min(9, petit ? 2.4 : r * 1.2)); Sorts.secouer(x, y, z, petit ? .25 : .5); mottes(x, y, z, petit ? 9 : 14, 6.5); for (int i = 0; i < (petit ? 4 : 7); i++) { double an = i * TAU / 7; terre(x + Math.cos(an) * ra, y, z + Math.sin(an) * ra, 1.4); }
				int n = petit ? 7 : 9;
				for (int i = 0; i < n; i++) {
					double an = i * TAU / n, tour = petit ? 1.9 : 1.5, hh = h * al(.92, 1.08); boolean ecorce = i % 2 == 0;
					Brin b = new Brin(ecorce ? 1 : 0, ecorce ? (petit ? .17 : .24) : .12, i * .02, petit ? .5 : .7, 18, u -> { double e = ra * (petit ? 1.25 - .15 * u : 1.15) * Math.pow(Math.sin(Math.PI * (.32 + .66 * u)), .8) + .06, aa = an + tour * u; return new double[] { Math.cos(aa) * e, -.12 + hh * u, Math.sin(aa) * e }; });
					for (int k = 0; k < 5; k++) b.porte(.2 + k * .16, feuille(), al(.26, .42), .14); if (i % 3 == 0) b.porte(.6, 3, .38, .12); b.porte(.97, i % 2 == 0 ? 3 : 4, .42, .05); if (ecorce) { b.epine(.35, .4); b.epine(.6, .35); } brins.add(b);
				}
			}
			double loin = petit ? 1 : Math.clamp((Math.hypot(x - SortsDessin.cx, z - SortsDessin.cz) - .5) / 2.5, .12, 1), rr = petit ? ra * 1.7 : Math.min(sol.r, r);
			sol.poser(Couche.FORME, 0, 4, 4, Math.min(sol.r, rr * 1.15), 0, 9, .012, VERT, .42 * a); sol.poser(Couche.SOL, 1, 2, 1, rr * .8, .5, 9, .010, 0xFFFFFF, .45 * a); couronnes(sol, rr, t * 1.6, trace(t, .45), .9 * a);
			// le cocon monte, se ferme, puis éclate en feuilles
			double c = t < eclot ? 1 : Math.max(0, 1 - (t - eclot) / .35), p = Math.min(1, t / eclot); if (c > 0) for (Brin b : brins) b.dessiner(t, c * vie, x, y, z, .65 * (.4 + .6 * p), TILLEUL, b.bande == 1 ? BOIS : BLANC);
			double k = p * c * loin * a; forme(0, x, y + h * .45, z, h * (.6 + .7 * p), 0, coul(TILLEUL, .45 * k)); forme(14, x, y + h * .6, z, h * 1.7, 0, coul(VERT, .5 * k));
			if (!ouvert && t >= eclot) { ouvert = true; feuilles(x, y + h * .5, z, petit ? 34 : 60, 8, 2, .7); for (int i = 0; i < 16; i++) pollen(x + al(-.6, .6), y + al(.4, h), z + al(-.6, .6), al(.8, 1.6), al(.5, 2)); }
			if (ouvert) { double u = t - eclot, e = Math.max(0, 1 - u / .35); if (e > 0) { forme(0, x, y + h * .5, z, h * (2.2 - e), 0, coul(TILLEUL, .7 * e * loin)); forme(1, x, y + h * .5, z, h * 1.7, .4, coul(0xFFFFFF, .7 * e * loin)); } if (u < .6) sol.poser(Couche.FORME, 3, 4, 4, Math.min(sol.r, rr * 1.5) * sort(u / .6) + .1, 0, 9, .05, TILLEUL, .85 * (1 - u / .6)); }
			for (seme += dt * (petit ? 14 : 24) * vie; seme > 1; seme--) { double an = al(0, TAU), d = rr * Math.sqrt(al(.1, 1)); pollen(x + Math.cos(an) * d, y + .1, z + Math.sin(an) * d, al(.7, 1.4), al(1, 2.6)); }
		}
	}

	// ------------------------------------------------------------------ un courant de sève, d'un être à l'autre

	private static final class Courant extends SortsPoses.Lien {
		final boolean vol; final double cote = al(-1, 1), haut = al(.6, 1.3); double seme; boolean arrive;
		Courant(boolean vol) { this.vol = vol; }
		@Override double duree() { return .75; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double k) {
			double dx = b[0] - a[0], dz = b[2] - a[2], l = Math.max(.1, Math.hypot(dx, dz)), tete = sort(Math.min(1, k * 1.7)), queue = k > .35 ? sort((k - .35) / .65) : 0, f = 1 - doux((k - .7) / .3), pr = Sorts.pres(b[0], b[1], b[2]); if (tete - queue < .01) return;
			double[] c = { (a[0] + b[0]) / 2 - dz * cote * .22, (a[1] + b[1]) / 2 + haut * Math.min(1.6, .3 + l * .18), (a[2] + b[2]) / 2 + dx * cote * .22 };
			for (int j = 0; j < 3; j++) {
				int n = 20; double[][] q = new double[n][];
				for (int i = 0; i < n; i++) { double u = tete + (queue - tete) * i / (n - 1.0); double[] p = SortsPoses.courbe(a, c, b, u); double an = u * 11 - t * 14 + j * Math.PI, e = j == 0 ? 0 : .17 * Math.sin(Math.PI * u); q[i] = new double[] { p[0] + Math.cos(an) * e, p[1] + Math.sin(an) * e, p[2] - Math.cos(an) * e * .6, (j == 0 ? .22 : .07) * (1 - .6 * i / n), .85 * f * (u > .8 ? Math.max(pr, .2) : 1) }; }
				SortsDessin.ruban(j == 0 ? 1 : 3, q, 3.2, -t * 2, j == 1 ? OR : TILLEUL, vol && j == 0 ? 0xE86A8A : VERT);
			}
			double[] p = SortsPoses.courbe(a, c, b, tete); if (tete < .98) { forme(0, p[0], p[1], p[2], .95, 0, coul(TILLEUL, .8 * pr)); SortsDessin.face(Couche.OBJET, 1, 4, p[0], p[1], p[2], .30 * pr, t * 9, BLANC); }
			for (seme += dt * 34; seme > 1; seme--) { double[] w = SortsPoses.courbe(a, c, b, queue + (tete - queue) * al(0, 1)); if (al(0, 1) < .2) { SortsGrains.Grain g = grain(SortsGrains.OBJET, w[0], w[1], w[2], al(.5, .9)).objet(al(0, 1) < .6 ? feuille() : 13).taille(.16, .08).vers(al(-.8, .8), al(-.2, .8), al(-.8, .8)).poids(1.8, 1.5); g.vtour = al(-5, 5); } else pollen(w[0], w[1], w[2], al(.3, .8), .2); }
			if (!arrive && tete > .97) { arrive = true; for (int i = 0; i < 8; i++) { double[] w = boule(); grain(SortsGrains.ETINCELLE, b[0], b[1], b[2], al(.25, .5)).taille(.07, .02).vers(w[0] * 3, w[1] * 3, w[2] * 3).coul(TILLEUL, VERT).poids(3, 2); } }
			if (arrive) forme(1, b[0], b[1], b[2], 1.6 * pr, t * 3, coul(TILLEUL, .8 * f * pr));
		}
	}
}
