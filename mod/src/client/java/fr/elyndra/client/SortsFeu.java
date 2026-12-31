package fr.elyndra.client;

import static fr.elyndra.client.Sorts.TAU;
import static fr.elyndra.client.Sorts.doux;
import static fr.elyndra.client.Sorts.sort;
import static fr.elyndra.client.SortsDessin.coul;
import static fr.elyndra.client.SortsDessin.forme;
import static fr.elyndra.client.SortsDessin.melange;
import static fr.elyndra.client.SortsGrains.al;
import static fr.elyndra.client.SortsGrains.boule;
import static fr.elyndra.client.SortsGrains.grain;

import fr.elyndra.client.SortsDessin.Couche;
import fr.elyndra.client.SortsDessin.Relief;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** La Voie du Feu : mur de flammes, pluie d'étincelles, élan enflammé, souffle du dragon, phénix. La boule de feu et le météore sont dans {@link Sorts}. */
final class SortsFeu {
	private SortsFeu() {}
	static SortsPoses.Pose creer(int quoi, double plus) {
		return switch (quoi) { case SortsPoses.MUR -> new Mur(); case SortsPoses.PLUIE -> new Pluie(); case SortsPoses.ELAN -> new Elan(); case SortsPoses.SOUFFLE -> new Souffle(); case SortsPoses.PHENIX -> new Phenix(); default -> new SortsPoses.Rien(); };
	}
	private static final double[] PLAT = { 1, 0, 0, 0, 0, 1 };
	private static void etincelles(double x, double y, double z, int n, double v, double haut) { for (int i = 0; i < n; i++) { double[] q = boule(); double s = v * al(.4, 1); grain(SortsGrains.ETINCELLE, x, y, z, al(.4, 1)).taille(al(.05, .10), .02).vers(q[0] * s, Math.abs(q[1]) * s + haut, q[2] * s).coul(0xFFF0B0, 0xFF4A10).poids(11, .8); } }
	/** Les trois couronnes du feu, posées sur le relief. trace : la part déjà tracée. */
	private static void couronnes(Relief s, double r, double t, double trace, double a) {
		s.poser(Couche.CERCLE_FEU, 0, 2, 2, r, t * .5, trace, .020, 0xFF7A2E, a); s.poser(Couche.CERCLE_FEU, 1, 2, 2, r * .79, -t * .4, trace - .2, .024, 0xFF9A3E, .75 * a); s.poser(Couche.CERCLE_FEU, 2, 2, 2, r * .50, t * .9, trace - .4, .028, 0xFFD15C, .9 * a);
	}

	// ------------------------------------------------------------------ mur de flammes : r est sa demi-largeur, (sx, sz) son sens

	private static final class Mur extends SortsPoses.Pose {
		private record Langue(double s, double haut, double large, double phase, double recul, double pied) {}
		private final List<Langue> langues = new ArrayList<>(); private final List<Relief> sols = new ArrayList<>(); double seme, semeB; boolean pret;
		@Override double retrait() { return .7; }
		private void preparer(ClientLevel m) {
			pret = true; int n = (int) Math.max(5, r * 2 / .50);
			for (double s = -r + .6; s <= r - .5; s += 1.5) { Relief q = new Relief(m, x - sz * s, y, z + sx * s, 1.7); if (!q.vide()) sols.add(q); }
			for (int i = 0; i <= n; i++) { double s = -r + 2 * r * i / n, bord = 1 - .35 * SortsDessin.sq(s / r); langues.add(new Langue(s, al(1.7, 2.7) * bord * (1 + .08 * palier), al(.42, .62), al(0, 9), al(-.22, .22), sol(s))); }
			Sorts.secouer(x, y, z, .30);
		}
		private double sol(double s) { double b = y, d = 9; for (Relief q : sols) { double e = Math.abs(q.x - (x - sz * s)) + Math.abs(q.z - (z + sx * s)); if (e < d) { d = e; b = q.y; } } return b; }
		private double[] ou(double s, double av) { return new double[] { x - sz * s + sx * av, z + sx * s + sz * av }; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (!pret) preparer(m);
			double front = r * 1.05 * sort(t / .34), a = doux(vie * 1.4);
			// la terre s'ouvre : brûlure, lave, lueur
			for (int i = 0; i < sols.size(); i++) { Relief s = sols.get(i); double d = Math.hypot(s.x - x, s.z - z), k = Math.clamp((front - d + .6) * 1.5, 0, 1); if (k <= 0) continue;
				s.poser(Couche.SOL, 1, 2, 1, 1.35, i * 1.9, 9, .014, 0xFFFFFF, .9 * k * a); s.poser(Couche.LAVE, 0, 2, 1, 1.35, i * 1.9, 9, .022, 0xFFFFFF, k * a * (.75 + .2 * Math.sin(t * 9 + i * 2))); s.poser(Couche.FORME, 0, 4, 4, 1.7, 0, 9, .010, 0xFF6A20, .55 * k * a); }
			// un rideau de feu : des langues qui montent et se tordent, sur deux rangs
			for (Langue l : langues) {
				double k = Math.clamp((front - Math.abs(l.s)) * 2.2, 0, 1); if (k <= 0) continue;
				double jaillit = t < .9 ? 1 + .55 * Math.exp(-Math.max(0, t - Math.abs(l.s) / r * .3) * 5) : 1, h = l.haut * k * jaillit * (.88 + .16 * Math.sin(t * 7 + l.phase) + .08 * Math.sin(t * 17 + l.phase * 2)) * (.15 + .85 * vie); int n = 7; double[][] q = new double[n][], c = new double[n][];
				for (int i = 0; i < n; i++) { double u = i / (n - 1.0), b = (Math.sin(t * 5.5 - u * 4 + l.phase) * .24 + Math.sin(t * 9 - u * 7 + l.phase * 1.7) * .10) * u; double[] p = ou(l.s + b, l.recul + b * .4); double w = l.large * Math.pow(1 - u, .55) * (.75 + .5 * Math.sin(Math.PI * Math.min(1, u * 1.6 + .2))); q[i] = new double[] { p[0], l.pied + .02 + h * u, p[1], w, .82 * a * (1 - u * u * .7) }; c[i] = new double[] { p[0], l.pied + .02 + h * .62 * u, p[1], w * .52, .75 * a * (1 - u) }; }
				SortsDessin.ruban(0, q, 1.7, -t * 1.9 + l.phase, 0xFFA83E, 0xE8300A); SortsDessin.ruban(0, c, 1.5, -t * 2.6 + l.phase, 0xFFF0B8, 0xFF9A30);
			}
			// une ligne de lumière au pied
			int n = 12; double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double s = (-1 + 2.0 * i / (n - 1)) * Math.min(front, r); double[] p = ou(s, 0); q[i] = new double[] { p[0], sol(s) + .12, p[1], .34, .8 * a }; } SortsDessin.ruban(3, q, 4, 0, 0xFFC860, 0xFFC860);
			for (double s = -r + 1; s < r; s += 2) if (Math.abs(s) < front) { double[] p = ou(s, 0); forme(0, p[0], sol(s) + 1, p[1], 4.2, 0, coul(0xFF5A1A, .26 * a)); }
			if (vie < 1) return;
			// ce qu'il crache
			for (seme += dt * (10 + 9 * r); seme > 1; seme--) { double s = al(-1, 1) * Math.min(front, r); double[] p = ou(s, al(-.25, .25)); double b = sol(s); grain(SortsGrains.FLAMME, p[0], b + al(.1, .7), p[1], al(.40, .70)).taille(al(1.0, 1.5), al(1.2, 1.9)).vers(al(-.3, .3), al(2.4, 4), al(-.3, .3)).remous(2.4).fort(.85); }
			for (semeB += dt * (6 + 3 * r); semeB > 1; semeB--) { double s = al(-1, 1) * Math.min(front, r); double[] p = ou(s, al(-.4, .4)); double b = sol(s); if (al(0, 1) < .35) grain(SortsGrains.FUMEE, p[0], b + al(1.8, 2.6), p[1], al(.9, 1.5)).taille(.8, 2.4).vers(al(-.2, .2), al(.9, 1.6), al(-.2, .2)).coul(0x4A423E, 0x33302F).fort(.24).remous(1); else grain(SortsGrains.BRAISE, p[0], b + al(.3, 1.6), p[1], al(.9, 2)).taille(.14, .04).vers(al(-.5, .5), al(1.2, 3), al(-.5, .5)).coul(0xFFD070, 0xFF3A0A).remous(4); }
			if (t < .34 && al(0, 1) < dt * 50) for (int g = -1; g < 2; g += 2) { double[] p = ou(front * g, 0); etincelles(p[0], sol(front * g) + .3, p[1], 3, 5, 2.5); }
		}
	}

	// ------------------------------------------------------------------ pluie d'étincelles : un cercle dans le ciel, des comètes qui tombent dessous

	private static final class Pluie extends SortsPoses.Pose {
		private static final class Goutte { double x0, y0, z0, x1, y1, z1, age, vie, taille; }
		private final List<Goutte> gouttes = new ArrayList<>(); @Nullable Relief sol; double seme, semeB, haut;
		@Override double retrait() { return .7; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (sol == null) { sol = new Relief(m, x, y, z, r * 1.15); haut = 7; for (int i = 3; i < 8; i++) if (!m.getBlockState(net.minecraft.core.BlockPos.containing(x, y + i, z)).isAir()) { haut = i - .4; break; } }
			double tr = t * 2.6, a = doux(vie), c = y + haut; double[] ax = PLAT;
			couronnes(sol, r, t, tr, .8 * a); sol.poser(Couche.CERCLE_FEU, 3, 2, 2, r * 1.12, -t * 1.3, tr - .1, .032, 0xFF8A34, .8 * a); sol.poser(Couche.FORME, 0, 4, 4, r * 1.1, 0, 9, .012, 0xFF5A1C, .45 * a * Math.min(1, t * 2));
			// la voûte : trois couronnes l'une sous l'autre, un tourbillon de feu en son milieu
			for (int i = 0; i < 3; i++) SortsDessin.cercle(Couche.CERCLE_FEU, i == 0 ? 0 : i == 1 ? 1 : 2, 2, x, c - i * .28, z, ax, r * (.96 - .24 * i) * (1 + .25 * (1 - vie)), t * (i == 1 ? -.9 : .7), tr - i * .3, i == 2 ? 0xFFD15C : 0xFF7A2E, .95 * a);
			forme(0, x, c, z, r * 2.6, 0, coul(0xFF5A1C, .30 * a * Math.min(1, t * 3))); 
			for (int j = 0; j < 4; j++) { int n = 16; double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), an = j * TAU / 4 + t * 2.4 + k * 2.6, g = r * (.12 + .75 * k); q[i] = new double[] { x + Math.cos(an) * g, c - .15 - .5 * (1 - k), z + Math.sin(an) * g, r * .09 * (1 - k * .5), .42 * a * Math.min(1, t * 3) * Math.sin(Math.PI * Math.min(1, k + .12)) }; } SortsDessin.ruban(0, q, 7, t * .8, 0xFF9A3A, 0xE8380C); }
			// les comètes
			if (vie >= 1) for (seme += dt * (t < .25 ? 0 : 8 + 3.6 * r); seme > 1; seme--) {
				Goutte g = new Goutte(); double an = al(0, TAU), d = Math.sqrt(al(0, 1)) * r * .92; g.x1 = x + Math.cos(an) * d; g.z1 = z + Math.sin(an) * d; g.y1 = y; g.x0 = x + Math.cos(an) * d * .72 - 1.2; g.z0 = z + Math.sin(an) * d * .72; g.y0 = c - .2; g.vie = al(.34, .46); g.taille = al(1.0, 1.7); gouttes.add(g);
				forme(1, g.x0, g.y0, g.z0, 1.4, an, coul(0xFFE7B0, .9));
			}
			for (int i = gouttes.size() - 1; i >= 0; i--) {
				Goutte g = gouttes.get(i); g.age += dt; double k = g.age / g.vie;
				if (k >= 1) { gouttes.remove(i); eclater(g); continue; }
				double e = k * k * .5 + k * .5, px = g.x0 + (g.x1 - g.x0) * e, py = g.y0 + (g.y1 - g.y0) * e, pz = g.z0 + (g.z1 - g.z0) * e, l = Math.hypot(g.x1 - g.x0, Math.hypot(g.y1 - g.y0, g.z1 - g.z0)), dx = (g.x1 - g.x0) / l, dy = (g.y1 - g.y0) / l, dz = (g.z1 - g.z0) / l, lt = Math.min(3.8, l * e);
				double[][] q = new double[6][]; for (int j = 0; j < 6; j++) { double u = j / 5.0; q[j] = new double[] { px - dx * lt * u, py - dy * lt * u, pz - dz * lt * u, .40 * g.taille * Math.pow(1 - u, .7), .95 * (1 - u) }; }
				SortsDessin.ruban(0, q, 5, t * 4, 0xFFE0A0, 0xF04A10); forme(0, px, py, pz, 2.1 * g.taille, 0, coul(0xFF7A2A, .75)); forme(0, px, py, pz, .85 * g.taille, 0, coul(0xFFF6D8, 1));
				if (al(0, 1) < dt * 26) grain(SortsGrains.ETINCELLE, px, py, pz, al(.25, .5)).taille(.06, .02).vers(al(-1.5, 1.5), al(-1, 1), al(-1.5, 1.5)).coul(0xFFE9A0, 0xFF5A1C).poids(4, 1);
			}
			// et une bruine d'or tout autour
			if (vie >= 1) for (semeB += dt * (12 + 5 * r); semeB > 1; semeB--) { double an = al(0, TAU), d = Math.sqrt(al(0, 1)) * r; grain(SortsGrains.ETINCELLE, x + Math.cos(an) * d, c - .3, z + Math.sin(an) * d, al(.6, 1.2)).taille(al(.04, .08), .02).vers(al(-.4, .4), al(-6, -3), al(-.4, .4)).coul(0xFFF0B0, 0xFF6A20).poids(7, .2); }
		}
		private void eclater(Goutte g) {
			double f = g.taille; for (int i = 0; i < 2; i++) { double[] q = boule(); grain(SortsGrains.BOOM, g.x1 + q[0] * .2, g.y1 + .25, g.z1 + q[2] * .2, al(.38, .6)).taille(.8 * f, 1.9 * f).vers(q[0] * .8, 1.1, q[2] * .8).poids(-.6, 2); }
			etincelles(g.x1, g.y1 + .2, g.z1, 6, 4.5, 1.5); Sorts.ajouter(new Tache(g.x1, g.y1, g.z1, f));
		}
	}
	/** La petite marque d'une comète : un éclair, un anneau, un rond qui rougeoie. Trop léger pour lire le relief. */
	private static final class Tache extends Sorts.Effet {
		final double x, y, z, f; Tache(double x, double y, double z, double f) { this.x = x; this.y = y; this.z = z; this.f = f; }
		@Override void image(ClientLevel m, double t, double dt, float part) {
			if (t > .7) { fini = true; return; } double e = Math.max(0, 1 - t / .18), k = sort(t / .4);
			if (e > 0) { forme(0, x, y + .3, z, 2.6 * f, 0, coul(0xFFB060, .8 * e)); forme(1, x, y + .3, z, 2.4 * f, .4, coul(0xFFF0C0, e)); }
			SortsDessin.cercle(Couche.FORME, 3, 4, x, y + .05, z, PLAT, 1.15 * f * k + .1, 0, 9, 0xFFA048, .8 * Math.max(0, 1 - t / .4)); SortsDessin.cercle(Couche.FORME, 0, 4, x, y + .04, z, PLAT, .9 * f, 0, 9, 0xFF5A18, .8 * (1 - t / .7));
		}
	}

	// ------------------------------------------------------------------ élan enflammé

	private static final class Elan extends SortsPoses.Pose {
		private record Pas(double x, double y, double z, double t) {}
		private final List<Pas> trace = new ArrayList<>(); private final List<Relief> pieds = new ArrayList<>(); private final List<Double> quand = new ArrayList<>(); double fait; boolean parti; double x0, y0, z0;
		@Override double retrait() { return 1.5; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean moi = moi(); double my = y + .95; int nf = trace.size();
			if (!parti) { parti = true; x0 = x; y0 = y; z0 = z; depart(); }
			// au départ : une porte de feu qu'il crève
			if (t < .6) { double k = sort(t / .45), a = 1 - doux((t - .1) / .5); double[] ax = { -sz, 0, sx, 0, 1, 0 }; for (int i = 0; i < 3; i++) SortsDessin.cercle(Couche.CERCLE_FEU, i == 0 ? 0 : i == 1 ? 2 : 3, 2, x0 + sx * i * .5 * k, y0 + 1.1, z0 + sz * i * .5 * k, ax, (.5 + 1.1 * k) * (1.1 - .25 * i), t * (i == 1 ? -5 : 4), 9, i == 1 ? 0xFFD15C : 0xFF7A2E, a); forme(0, x0, y0 + 1, z0, 3.5 + 2 * k, 0, coul(0xFF8A34, .8 * Math.max(0, 1 - t / .3))); }
			if (t <= duree && !perdu) {
				Pas av = nf == 0 ? null : trace.get(nf - 1);
				if (av == null || SortsDessin.sq(av.x - x) + SortsDessin.sq(av.y - my) + SortsDessin.sq(av.z - z) > .02) trace.add(new Pas(x, my, z, t));
				double d = av == null ? 0 : Math.sqrt(SortsDessin.sq(av.x - x) + SortsDessin.sq(av.y - my) + SortsDessin.sq(av.z - z));
				for (fait += d; fait > .22; fait -= .22) { double[] q = boule(); double e = moi ? .9 : .35; grain(SortsGrains.FLAMME, x - sx * e + q[0] * .3, my - .2 + q[1] * .6, z - sz * e + q[2] * .3, al(.4, .75)).taille(al(1.6, 2.2), al(2.2, 3.2)).vers(q[0] * .7 - sx * 1.5, .9 + q[1] * .5, q[2] * .7 - sz * 1.5).remous(3).fort(.85); if (al(0, 1) < .7) grain(SortsGrains.ETINCELLE, x - sx * e, my + q[1] * .7, z - sz * e, al(.4, .9)).taille(.08, .02).vers(q[0] * 3 - sx * 3, q[1] * 2 + 2, q[2] * 3 - sz * 3).coul(0xFFF0B0, 0xFF4A10).poids(9, 1); }
				if (pieds.isEmpty() || Math.hypot(pieds.getLast().x - x, pieds.getLast().z - z) > 1.1) { Relief s = new Relief(m, x, y, z, 1.3); if (!s.vide() && pieds.size() < 14) { pieds.add(s); quand.add(t); } }
				// deux ailes de feu couchées vers l'arrière
				if (!moi) for (int g = -1; g < 2; g += 2) { double[][] q = new double[7][]; for (int i = 0; i < 7; i++) { double u = i / 6.0, l = 1.9 * u; q[i] = new double[] { x - sx * l * .9 - sz * g * (.25 + l * .55), my + .25 + .35 * Math.sin(u * 3 + t * 20) * u, z - sz * l * .9 + sx * g * (.25 + l * .55), .42 * Math.pow(1 - u, .6), .9 * (1 - u) }; } SortsDessin.ruban(0, q, 1.6, t * 5, 0xFFD070, 0xF0400E); }
			}
			// son sillage
			nf = trace.size(); if (nf > 2) for (int b = 0; b < 3; b++) {
				double[][] q = new double[nf + 1][]; for (int i = 0; i <= nf; i++) { Pas p = i == nf ? new Pas(x, my, z, Math.min(t, duree)) : trace.get(i); double age = t - p.t, a = Math.max(0, 1 - age / (b == 0 ? .75 : .5)), k = age * 1.1; q[nf - i] = new double[] { p.x - sz * (b - 1) * .3 * (b == 0 ? 0 : 1 + k), p.y + (b == 0 ? -.1 : .1) + k * .5, p.z + sx * (b - 1) * .3 * (b == 0 ? 0 : 1 + k), (b == 0 ? .75 : .16) * (.35 + .65 * a), (moi && i > nf - 3 ? .2 : 1) * (b == 0 ? .75 : .9) * a }; }
				SortsDessin.ruban(b == 0 ? 0 : 3, q, b == 0 ? 7 : 4, t * 2, b == 0 ? 0xFFC45A : 0xFFE9B0, b == 0 ? 0xE0300A : 0xFF5A18);
			}
			for (int i = 0; i < pieds.size(); i++) { Relief s = pieds.get(i); double u = t - quand.get(i), a = doux(u / .08) * (1 - doux((u - .7) / 1)); s.poser(Couche.SOL, 1, 2, 1, .85, i * 2.1, 9, .014, 0xFFFFFF, .75 * a); s.poser(Couche.LAVE, 0, 2, 1, .85, i * 2.1, 9, .020, 0xFFFFFF, a * Math.exp(-u * 1.8)); s.poser(Couche.FORME, 0, 4, 4, 1.2, 0, 9, .010, 0xFF6A20, .7 * a * Math.exp(-u * 2)); if (al(0, 1) < dt * 5 * a) grain(SortsGrains.FLAMME, s.x + al(-.4, .4), s.y + .15, s.z + al(-.4, .4), al(.3, .5)).taille(.5, .9).vers(0, 1.4, 0); }
		}
		private void depart() { Sorts.secouer(x, y, z, .25); etincelles(x, y + .8, z, 26, 8, 1.5); for (int i = 0; i < 10; i++) { double an = i * TAU / 10; grain(SortsGrains.BOOM, x + Math.cos(an) * .3, y + .3, z + Math.sin(an) * .3, al(.4, .7)).taille(.9, 1.9).vers(Math.cos(an) * 4 - sx * 2, .5, Math.sin(an) * 4 - sz * 2).poids(-.6, 3); } }
	}

	// ------------------------------------------------------------------ souffle du dragon : r est sa portée, plus son demi-angle

	private static final class Souffle extends SortsPoses.Pose {
		double seme, loin, relu = -1; @Nullable Relief sol; 
		@Override double retrait() { return .45; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (qui == null) return; boolean moi = moi();
			Vec3 o = qui.getEyePosition(part), v = qui.getViewVector(part); double[] ax = SortsDessin.axes(v.x, v.y, v.z); double large = Math.tan(Math.toRadians(Math.min(60, plus))) * .62, bouche = moi ? 1.5 : .7, bas = moi ? .42 : .15;
			if (t - relu > .05 || relu < 0) { relu = t; HitResult h = m.clip(new ClipContext(o, o.add(v.scale(r)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, qui)); loin = h.getType() == HitResult.Type.MISS ? r : Math.max(1.5, h.getLocation().distanceTo(o)); if (h.getType() != HitResult.Type.MISS || sol == null) { double g = h.getType() == HitResult.Type.MISS ? r * .6 : loin; sol = new Relief(m, o.x + v.x * g, o.y + v.y * g, o.z + v.z * g, 3.2); } }
			double bx = o.x + v.x * bouche, by = o.y + v.y * bouche - bas, bz = o.z + v.z * bouche, monte = sort(t / .25), a = doux(vie), force = 1 + .10 * Math.sin(t * 31) + .07 * Math.sin(t * 53);
			// la gueule : des couronnes qui grandissent vers l'avant, comme un gosier de feu
			for (int i = 0; i < 4; i++) { double g = .15 + i * .42, rr = (.32 + .30 * i) * monte * (moi ? .8 : 1) * (1 + .10 * palier); SortsDessin.cercle(Couche.CERCLE_FEU, i == 3 ? 0 : i == 0 ? 2 : i, 2, bx + v.x * g, by + v.y * g, bz + v.z * g, ax, rr, t * (i % 2 == 0 ? 2.4 : -3), t * 5 - i * .4, i % 2 == 0 ? 0xFF8A34 : 0xFFD15C, (moi ? .45 : .9) * a * (1 - i * .14)); }
			forme(0, bx, by, bz, (moi ? 1.6 : 3) * force, 0, coul(0xFFA040, (moi ? .45 : .8) * a)); if (!moi) forme(1, bx, by, bz, 3.4 * force, t * 2, coul(0xFFF0C0, .7 * a));
			// le cœur du jet : trois torsades serrées, et un trait blanc à la sortie
			for (int j = 0; j < 4; j++) { int n = 12; double[][] q = new double[n][]; double an = j * TAU / 3 + t * 5; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), g = loin * .8 * k * monte, e = j == 3 ? 0 : g * large * .34, c = Math.cos(an + k * 3.2) * e, s = Math.sin(an + k * 3.2) * e; q[i] = new double[] { bx + v.x * g + ax[0] * c + ax[3] * s, by + v.y * g + ax[1] * c + ax[4] * s, bz + v.z * g + ax[2] * c + ax[5] * s, (.10 + g * large * (j == 3 ? .30 : .20)) * force, (moi ? Math.min(1, k * 3) : 1) * .9 * a * Math.pow(1 - k, .7) }; } SortsDessin.ruban(j == 3 ? 3 : 0, q, j == 3 ? 6 : 7, -t * 2.6 - j * .3, j == 3 ? 0xFFF3C8 : 0xFFC050, j == 3 ? 0xFF8A20 : 0xF04A0C); }
			// les flammes : elles vont jusqu'au bout de la portée, ou jusqu'au mur
			if (vie >= 1) for (seme += dt * 150; seme > 1; seme--) {
				double c = al(0, TAU), e = Math.sqrt(al(0, 1)) * large * .95, vi = r / al(.36, .50), dx = v.x + (ax[0] * Math.cos(c) + ax[3] * Math.sin(c)) * e, dy = v.y + (ax[1] * Math.cos(c) + ax[4] * Math.sin(c)) * e, dz = v.z + (ax[2] * Math.cos(c) + ax[5] * Math.sin(c)) * e, du = loin / vi * al(.80, 1.12), d0 = al(0, dt) * vi;
				double q = al(0, 1);
				if (q < .72) grain(SortsGrains.FLAMME, bx + dx * d0, by + dy * d0, bz + dz * d0, Math.max(.14, du)).taille(.7, al(.46, .66) * loin * (.5 + large)).vers(dx * vi, dy * vi, dz * vi).poids(-1.2, 0).fort(moi ? .65 : 1);
				else if (q < .90) grain(SortsGrains.ETINCELLE, bx, by, bz, du * al(1, 1.7)).taille(al(.05, .10), .02).vers(dx * vi, dy * vi, dz * vi).coul(0xFFF0B0, 0xFF4A10).poids(6, .4);
				else if (q < .95) grain(SortsGrains.FUMEE, bx + dx * loin * .8, by + dy * loin * .8, bz + dz * loin * .8, al(.6, 1.0)).taille(1.4, 3.6).vers(dx * 2, dy * 2 + 1.3, dz * 2).coul(0x4A423E, 0x33302F).fort(.20).remous(1);
			}
			// là où il lèche le sol ou le mur
			if (sol != null && !sol.vide()) { sol.poser(Couche.FORME, 0, 4, 4, 3.2, 0, 9, .012, 0xFF6A20, .8 * a * force * monte); sol.poser(Couche.LAVE, 0, 2, 1, 1.9, 1.1, 9, .020, 0xFFFFFF, .7 * a * Math.min(1, t * 1.5)); }
			double fx = bx + v.x * loin * .95, fy = by + v.y * loin * .95, fz = bz + v.z * loin * .95; if (loin < r - .2) { forme(0, fx, fy, fz, 5 * force, 0, coul(0xFF7A2A, .55 * a)); if (vie >= 1 && al(0, 1) < dt * 22) { double[] q = boule(); grain(SortsGrains.BOOM, fx, fy, fz, al(.4, .65)).taille(1.2, 2.6).vers(q[0] * 3 - v.x * 2, Math.abs(q[1]) * 3 + 1, q[2] * 3 - v.z * 2).poids(-.6, 2.4); } }
		}
	}

	// ------------------------------------------------------------------ phénix : r est le rayon de sa ronde

	private static final class Phenix extends SortsPoses.Pose {
		@Nullable Relief sol; double sx0 = 1e9, sz0, seme, semeB; private final double[] fait = new double[2]; boolean envol;
		@Override double retrait() { return 1.1; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean moi = moi(); double a = doux(vie), nait = sort(t / .7);
			if (sol == null || Math.abs(sol.x - x) + Math.abs(sol.z - z) + Math.abs(sol.y - y) > .5) sol = new Relief(m, x, y, z, Math.min(9, r));
			if (!envol) { envol = true; Sorts.secouer(x, y, z, .8); etincelles(x, y + .5, z, 40, 10, 5); for (int i = 0; i < 14; i++) { double an = i * TAU / 14; grain(SortsGrains.BOOM, x + Math.cos(an), y + .3, z + Math.sin(an), al(.5, .9)).taille(1.4, 3).vers(Math.cos(an) * 7, 1, Math.sin(an) * 7).poids(-.6, 3); } }
			double rr = Math.min(sol.r, r); sol.poser(Couche.FORME, 0, 4, 4, rr, 0, 9, .010, 0xFF5A1C, .42 * a * nait); 
			for (int i = 0; i < 1; i++) { sol.poser(Couche.CERCLE_FEU, 0, 2, 2, rr * .98, t * .35, t < .8 ? 1.24 * sort(t / .8) : 9, .020, 0xFF7A2E, .75 * a); sol.poser(Couche.CERCLE_FEU, 2, 2, 2, rr * .62, -t * .5, t < 1 ? 1.24 * sort(t - .1) : 9, .026, 0xFFC45A, .7 * a); }
			// au départ, une colonne d'où il s'envole
			if (t < 1.1) { double k = t / 1.1, b = (1 - k) * (1 - k); SortsDessin.tube(0, x, y, z, PLAT, 0, 1, 0, 1.4 + k, .7 + k, 7 * sort(k * 2.4), t * 4, 4, -t * 2.4, 0xFF6A1C, .85 * b * (moi ? .3 : 1), 0); forme(0, x, y + 1.5, z, 9, 0, coul(0xFF8A34, .7 * b * (moi ? .4 : 1))); }
			// une ronde de flammes au bord
			for (int j = 0; j < 3; j++) { int n = 18; double[][] q = new double[n][]; for (int i = 0; i < n; i++) { double k = i / (n - 1.0), an = j * TAU / 3 + t * 2.1 - k * 1.7; q[i] = new double[] { x + Math.cos(an) * r * .96, y + .55 + .25 * Math.sin(k * 9 + t * 6), z + Math.sin(an) * r * .96, .62 * Math.pow(1 - k, .5) * nait, .7 * a * (1 - k) }; } SortsDessin.ruban(0, q, 9, t * .9, 0xFFC45A, 0xE83008); }
			int nb = palier >= 1 && !Sorts.reduit() ? 2 : 1; for (int i = 0; i < nb; i++) oiseau(t, dt, i, (i == 0 ? 1 : .72) * (moi ? .85 : 1), a, vie, moi);
			if (vie >= 1) { for (seme += dt * (8 + 3 * r); seme > 1; seme--) { double an = al(0, TAU), d = r * Math.sqrt(al(.05, 1)); grain(SortsGrains.BRAISE, x + Math.cos(an) * d, y + .1, z + Math.sin(an) * d, al(1, 2.2)).taille(.16, .05).vers(-Math.sin(an) * 1.8, al(1, 2.6), Math.cos(an) * 1.8).coul(0xFFD070, 0xFF3A0A).remous(3); }
				for (semeB += dt * (5 + 1.6 * r); semeB > 1; semeB--) { double an = al(0, TAU), d = r * al(.88, 1); grain(SortsGrains.FLAMME, x + Math.cos(an) * d, y + .25, z + Math.sin(an) * d, al(.45, .8)).taille(1.6, 2.6).vers(-Math.sin(an) * 3, 1.7, Math.cos(an) * 3).fort(.8); } }
		}
		/** Un grand oiseau de feu : deux ailes de plumes, un corps qui brûle, une crête, une longue traîne. */
		private void oiseau(double t, double dt, int i, double g, double a, double vie, boolean moi) {
			double nait = sort((t - .15) / .8); if (nait <= 0) return; double fin = 1 - vie, an = i * Math.PI + t * 1.75, d = r * (moi ? .95 : .66) * nait * (1 - (moi ? .1 : .5) * fin), haut = (moi ? 3.3 : 2.2) + .5 * Math.sin(t * 1.9 + i * 2) + 3.4 * fin * fin + (1 - nait) * -1 + i * .7;
			double px = x + Math.cos(an) * d, pz = z + Math.sin(an) * d, py = y + haut, T = (1.5 + .22 * palier) * g * nait * (1 + .3 * fin), mt = .5 * Math.cos(t * 1.9 + i * 2) * .22 + fin * 1.1;
			double[] v = { -Math.sin(an), mt, Math.cos(an) }; double q = Math.sqrt(1 + mt * mt); for (int k = 0; k < 3; k++) v[k] /= q;
			// il penche vers le centre de sa ronde
			double ci = .42, ix = -Math.cos(an), iz = -Math.sin(an); double[] h = { ix * Math.sin(ci), Math.cos(ci), iz * Math.sin(ci) }; double p = h[0] * v[0] + h[1] * v[1] + h[2] * v[2]; for (int k = 0; k < 3; k++) h[k] -= v[k] * p; q = Math.sqrt(h[0] * h[0] + h[1] * h[1] + h[2] * h[2]); for (int k = 0; k < 3; k++) h[k] /= q;
			double[] c = { v[1] * h[2] - v[2] * h[1], v[2] * h[0] - v[0] * h[2], v[0] * h[1] - v[1] * h[0] }; double b = t * 6.2 + i, bat = .30 + .62 * Math.sin(b), bout = .30 + .95 * Math.sin(b - .9);
			// lumière, puis ailes : une plume sombre et brûlante dessous, l'or par-dessus
			forme(0, px, py, pz, T * 7, 0, coul(0xFF5A1A, .36 * a)); forme(0, px, py, pz, T * 3, 0, coul(0xFFA040, .5 * a));
			for (int s = -1; s < 2; s += 2) { double[] e = { px + v[0] * T * .35 + c[0] * s * T * .14, py + v[1] * T * .35 + c[1] * s * T * .14, pz + v[2] * T * .35 + c[2] * s * T * .14 }; SortsDessin.aile(e, v, h, c, s, T * 2.1, bat, bout, 0, 0xFF6A1E, .95 * a, 0xFF9A30, .75 * a);
				// le bout des ailes laisse un fil d'or
				double lx = Math.cos((bat + bout) / 2) * T * 2, ly = Math.sin((bat + bout) / 2) * T * 2, wx = e[0] + c[0] * s * lx + h[0] * ly, wy = e[1] + c[1] * s * lx + h[1] * ly, wz = e[2] + c[2] * s * lx + h[2] * ly; if (al(0, 1) < dt * 30 * vie) grain(SortsGrains.FLAMME, wx - v[0] * T * .5, wy - v[1] * T * .5, wz - v[2] * T * .5, al(.4, .7)).taille(T * 1.0, T * 1.5).vers(v[0] * 2, .4, v[2] * 2).fort(.75); }
			// le corps, le cou, la tête et son bec, d'une seule courbe
			double[][] co = new double[11][], cl = new double[11][]; for (int k = 0; k < 11; k++) { double u = k / 10.0, l = T * (1.15 - 2.0 * u), m = T * (.34 * Math.pow(Math.max(0, 1 - u * 2.6), 1.4) + .05 * Math.sin(b - u * 3)), w = T * (u < .1 ? .05 + .9 * u : u < .26 ? .14 : u < .7 ? .12 + .22 * Math.sin((u - .26) / .44 * Math.PI) : .13 * (1 - (u - .7) / .3) + .05); co[k] = new double[] { px + v[0] * l + h[0] * m, py + v[1] * l + h[1] * m, pz + v[2] * l + h[2] * m, w * 1.7, .95 * a }; cl[k] = new double[] { co[k][0], co[k][1], co[k][2], w * .9, a }; }
			SortsDessin.ruban(0, co, T * 1.6, -t * 3, 0xFFB040, 0xF04A10); SortsDessin.ruban(3, cl, 4, 0, 0xFFF6D0, 0xFFB040);
			double tx = px + v[0] * T * 1.05 + h[0] * T * .34, ty = py + v[1] * T * 1.05 + h[1] * T * .34, tz = pz + v[2] * T * 1.05 + h[2] * T * .34; forme(0, tx, ty, tz, T * .75, 0, coul(0xFFF0C0, .95 * a));
			SortsDessin.trait(Couche.FORME, 4, 4, tx, ty, tz, tx + v[0] * T * .42 - h[0] * T * .10, ty + v[1] * T * .42 - h[1] * T * .10, tz + v[2] * T * .42 - h[2] * T * .10, T * .22, coul(0xFFE08A, a));
			for (int k = 0; k < 3; k++) { double u = .10 * (k - 1); SortsDessin.trait(Couche.FORME, 4, 4, tx, ty, tz, tx - v[0] * T * (.42 - u) + h[0] * T * (.30 + u), ty - v[1] * T * (.42 - u) + h[1] * T * (.30 + u), tz - v[2] * T * (.42 - u) + h[2] * T * (.30 + u), T * .16, coul(0xFFB040, .9 * a)); }
			// trois plumes de queue, le long de sa ronde
			for (int k = 0; k < 3; k++) { int n = 14; double[][] w = new double[n][]; for (int j = 0; j < n; j++) { double u = j / (n - 1.0), l = T * (.7 + 3.4 * u), aa = an - l / Math.max(1, d), e = (k - 1) * T * .34 * u; w[j] = new double[] { x + Math.cos(aa) * (d + e), py - v[1] * l * .5 + Math.sin(t * 5 - u * 5 + k) * T * .16 * u, z + Math.sin(aa) * (d + e), T * (k == 1 ? .30 : .20) * (1 - u * .75), .85 * a * (1 - u * .8) }; } SortsDessin.ruban(k == 1 ? 0 : 1, w, T * 2.2, t * 2.2, 0xFFD070, 0xE8300A); double[] z1 = w[n - 1]; forme(0, z1[0], z1[1], z1[2], T * .8, 0, coul(0xFF8A30, .8 * a)); forme(6, z1[0], z1[1], z1[2], T * .9, 0, coul(0xFFF0C0, a)); }
			if (vie >= 1) for (fait[i] += dt * 26; fait[i] > 1; fait[i]--) { double[] w = boule(); if (al(0, 1) < .6) grain(SortsGrains.FLAMME, px - v[0] * T + w[0] * .2, py - v[1] * T + w[1] * .2, pz - v[2] * T + w[2] * .2, al(.4, .8)).taille(T * 1.4, T * 2.0).vers(v[0] * 2.5, .3, v[2] * 1.5).remous(3).fort(.8); else grain(SortsGrains.BRAISE, px + w[0] * T, py + w[1] * T * .4, pz + w[2] * T, al(1, 2.2)).taille(.16, .05).vers(w[0], -al(.2, 1), w[2]).coul(0xFFD070, 0xFF3A0A).remous(3); }
		}
	}
}
