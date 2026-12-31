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
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** La Voie de la Lumière : soins, bouclier, onde de soin, esprit gardien, résurrection, sanctuaire, et les liens de lumière. Le rayon purificateur est dans {@link Sorts}. */
final class SortsLumiere {
	private SortsLumiere() {}
	private static final int EAU = 0x4FE6E0, OR = 0xFFF3A6, MIEL = 0xFFD978, BLANC = 0xFFFFFF;
	private static final double[] PLAT = { 1, 0, 0, 0, 0, 1 };

	static SortsPoses.Pose creer(int quoi, double plus) {
		return switch (quoi) {
			case SortsPoses.SOIN -> new Soin(); case SortsPoses.BOUCLIER -> new Bouclier(); case SortsPoses.NOVA -> new Nova();
			case SortsPoses.APPEL -> new Appel(); case SortsPoses.RESURRECTION -> new Resurrection(); case SortsPoses.SANCTUAIRE -> new Sanctuaire();
			default -> new SortsPoses.Rien();
		};
	}
	static SortsPoses.Lien lien(int quoi) { return quoi == SortsPoses.LIEN_FRAPPE ? new Frappe() : new Don(); }

	// ------------------------------------------------------------------ les gestes communs à la Voie

	private static Relief couronne(Relief s, int num, double r, double angle, double trace, double ecart, int rvb, double a) { s.poser(Couche.CERCLE_LUMIERE, num, 2, 2, r, angle, trace, ecart, rvb, a); return s; }
	/** Les trois couronnes de la Voie, posées sur le relief. */
	private static void couronnes(Relief s, double r, double t, double trace, double a) {
		couronne(s, 0, r, t * .35, trace, .020, EAU, a); couronne(s, 1, r * .80, -t * .25, trace - .2, .024, melange(EAU, OR, .4), .60 * a); couronne(s, 2, r * .52, t * .6, trace - .4, .028, OR, .9 * a);
	}
	private static void halo(Relief s, double r, double a) { s.poser(Couche.FORME, 0, 4, 4, r, 0, 9, .010, EAU, a); }
	private static void onde(Relief s, double r, int rvb, double a) { s.poser(Couche.FORME, 3, 4, 4, r, 0, 9, .040, rvb, a); }

	private static void plume(double x, double y, double z, double vx, double vy, double vz, double vie, double t) { grain(SortsGrains.PLUME, x, y, z, vie).taille(t, t * .9).vers(vx, vy, vz).coul(BLANC, OR).poids(.55, 1.3).remous(.9); }
	private static void poussiere(double x, double y, double z, double vy, double vie, double t) { grain(SortsGrains.POUSSIERE, x, y, z, vie).taille(t, t * .3).vers(al(-.25, .25), vy, al(-.25, .25)).coul(al(0, 1) < .6 ? OR : BLANC, EAU).remous(1).poids(-.1, .6); }
	private static void gerbe(double x, double y, double z, int n, double v, double haut) {
		for (int i = 0; i < n; i++) { double[] q = boule(); double s = v * al(.4, 1); grain(SortsGrains.ETINCELLE, x, y, z, al(.35, .85)).taille(al(.06, .13), .02).vers(q[0] * s, q[1] * s + haut, q[2] * s).coul(BLANC, i % 2 == 0 ? OR : EAU).poids(3, 1.8); }
	}
	/** Un ruban dont l'image garde ses proportions, quelle que soit sa largeur. */
	private static void bande(int b, double[][] q, double w, double glisse, int ca, int cb) { SortsDessin.ruban(b, q, Math.max(1.6, 14 * w), glisse, ca, cb); }
	/** Un fût de lumière debout : une gaine turquoise, un cœur d'or, une soie qui monte. bas, haut : la présence au pied et au sommet. */
	private static void fut(double x, double y, double z, double h, double w, double t, double bas, double haut, boolean soie) {
		if (h <= .05) return;
		int n = 6; double[][] a = new double[n][], b = new double[n][], c = new double[n][];
		for (int i = 0; i < n; i++) { double k = i / (n - 1.0), e = bas + (haut - bas) * k, yy = y + h * k; a[i] = new double[] { x, yy, z, w * 2.2, .42 * e }; b[i] = new double[] { x, yy, z, w * .75, .90 * e }; c[i] = new double[] { x, yy, z, w * 1.7, .65 * e }; }
		bande(3, a, w * 2.2, 0, EAU, EAU); bande(3, b, w * .75, 0, BLANC, OR); if (soie) bande(1, c, w * 1.7, -t * .5, OR, EAU);
	}
	/** Un ruban qui s'enroule en montant autour d'un axe debout. k0, k1 : la part du chemin montrée ; la tête est en k1. */
	private static void spire(double x, double y, double z, double r0, double r1, double h, double angle, double tours, double k0, double k1, double w, int ca, int cb, double a) {
		if (k1 <= k0 || a <= .01) return;
		int n = 26; double[][] q = new double[n][];
		for (int i = 0; i < n; i++) { double u = i / (n - 1.0), k = k0 + (k1 - k0) * u, an = angle + k * tours * TAU, r = r0 + (r1 - r0) * k; q[i] = new double[] { x + Math.cos(an) * r, y + h * k, z + Math.sin(an) * r, w * (.25 + .75 * u), a * u }; }
		bande(3, q, w, 0, cb, ca);
	}
	/** Le dessus du sol sous un point, à trois blocs près ; sinon sa propre hauteur. */
	private static double sous(ClientLevel m, double x, double y, double z) {
		int by = (int) Math.floor(y + .3) + 2;
		for (int i = 0; i < 6; i++, by--) { BlockPos p = BlockPos.containing(x, by, z); VoxelShape s = m.getBlockState(p).getCollisionShape(m, p); if (!s.isEmpty()) return by + s.max(Direction.Axis.Y); }
		return y;
	}
	/** Vers qui regarder : la caméra, à plat. */
	private static double[] face(double x, double z) { double dx = SortsDessin.cx - x, dz = SortsDessin.cz - z, q = Math.hypot(dx, dz); return q < .5 ? new double[] { 0, 1 } : new double[] { dx / q, dz / q }; }
	/** Deux ailes d'ange debout derrière (x, y, z), tournées vers f. ouvre : 0 repliées, 1 déployées ; leve : l'angle des bras au-dessus de l'épaule. */
	private static void ailes(double x, double y, double z, double[] f, double envergure, double ouvre, double leve, double bat, double a) {
		if (a <= .02 || ouvre <= .02) return;
		for (int s = -1; s < 2; s += 2) {
			double lx = f[1] * s, lz = -f[0] * s, an = leve * ouvre - (1 - ouvre) * .9, co = Math.cos(an), si = Math.sin(an);
			double[] c = { lx * co, si, lz * co }, d = { -lx * si, co, -lz * si }, h = { f[0], 0, f[1] }, e = { x - f[0] * .28 + lx * .14, y, z - f[1] * .28 + lz * .14 };
			SortsDessin.aile(e, d, h, c, 1, envergure * (.35 + .65 * ouvre), -.18 + bat * .35, -.42 + bat, (1 - ouvre) * .8, 0xE4FAFF, .9 * a, melange(EAU, OR, .55), .38 * a);
		}
	}
	/** Une auréole penchée vers celui qui regarde, pour qu'on en voie l'anneau. */
	private static void aureole(double x, double y, double z, double[] f, double r, double t, double a) {
		if (a <= .01 || r <= .02) return;
		double[] ax = SortsDessin.axes(f[0] * .42, .9075, f[1] * .42); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 0, 2, x, y, z, ax, r, t * 1.2, 9, OR, a); SortsDessin.cercle(Couche.FORME, 2, 4, x, y, z, ax, r * 1.12, 0, 9, MIEL, .9 * a);
	}
	/** L'esprit gardien : une robe de lumière, une tête, deux paires d'ailes et une auréole. (x, y, z) : ses épaules. */
	private static void ange(double x, double y, double z, double[] f, double g, double ouvre, double t, double a) {
		if (a <= .02) return;
		double bat = .16 * Math.sin(t * 3.6); ailes(x, y - .25 * g, z, f, 1.7 * g, ouvre, -.10, -bat * .7, .8 * a); ailes(x, y, z, f, 2.6 * g, ouvre, .36, bat, a);
		int n = 14; double[][] robe = new double[n][], coeur = new double[n][];
		for (int i = 0; i < n; i++) {
			double k = i / (n - 1.0), on = .16 * k * k * Math.sin(t * 2.4 - k * 5), p = a * ouvre * Math.min(1, k * 6) * (1 - k * k * k), l = (.17 + .10 * Math.sin(Math.min(1, k * 3.5) * Math.PI) + .34 * k * k) * g, px = x + f[1] * on, py = y + (.34 - 2.3 * k) * g, pz = z - f[0] * on;
			robe[i] = new double[] { px, py, pz, l * 2, .60 * p }; coeur[i] = new double[] { px, py, pz, l * .95, .9 * p };
		}
		SortsDessin.ruban(3, robe, 9, 0, OR, EAU); SortsDessin.ruban(3, coeur, 9, 0, BLANC, OR); forme(0, x, y + .52 * g, z, .85 * g, 0, coul(OR, .9 * a * ouvre)); forme(0, x, y + .52 * g, z, .5 * g, 0, coul(BLANC, a * ouvre));
		aureole(x, y + .95 * g, z, f, .42 * g * ouvre, t, .95 * a);
	}
	/** Ce qui se dresse au milieu s'efface quand on est dedans : 0 sur nous, 1 à trois blocs. */
	private static double dehors(double x, double z) { return doux((Math.hypot(SortsDessin.cx - x, SortsDessin.cz - z) - .8) / 2.4); }
	private static boolean bouge(@Nullable Relief s, double x, double y, double z, double seuil) { return s == null || Math.abs(s.x - x) + Math.abs(s.y - y) + Math.abs(s.z - z) > seuil; }

	// ------------------------------------------------------------------ soin : r est la largeur de celui qui le reçoit, plus sa hauteur

	private static final class Soin extends SortsPoses.Pose {
		@Nullable Relief sol; boolean seme; double reste;
		@Override double retrait() { return .5; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean petit = duree < 1, moi = moi(); double a = doux(vie), h = Math.max(1, plus), rr = Math.max(.55, r * .5) + (petit ? .35 : .62);
			if (bouge(sol, x, y, z, .05)) sol = new Relief(m, x, y, z, Math.max(rr * 1.8, moi ? 1.7 : 0));
			double ouvre = sort(t / .3), rc = rr * 1.45 * (.5 + .5 * ouvre) * (1 + .2 * (1 - vie)), on = t / .55;
			halo(sol, rr * 1.6, .45 * a * ouvre); couronne(sol, 0, rc, t * 1.1, t * 4.5, .020, EAU, .95 * a); if (!petit) couronne(sol, 1, rc * .78, -t * .9, t * 4.5 - .3, .026, OR, .8 * a);
			if (on < 1) onde(sol, rr * (.6 + 1.1 * sort(on)), OR, .8 * (1 - on));
			if (!moi) {
				// la lumière monte autour du corps, en rubans qui se croisent
				double k = t / (petit ? .5 : .8);
				for (int i = 0; i < (petit ? 2 : 4); i++) { double q = k - (i / 2) * .28; spire(x, y + .05, z, rr * 1.1, rr * .55, h * 1.25, i * Math.PI + t * 1.5, 1.35 * (i < 2 ? 1 : -1), Math.max(0, q - .62), Math.min(1, q), petit ? .09 : .14, i % 2 == 0 ? OR : EAU, i % 2 == 0 ? MIEL : EAU, .95 * a * Math.clamp(1.6 - q, 0, 1)); }
				double b = sort(t / .22) * a * Math.max(0, 1 - t / (duree + .3)), e = Math.max(0, 1 - Math.abs(t - (petit ? .32 : .62)) / .32), f = petit ? .7 : 1;
				fut(x, y, z, h * (petit ? 1.3 : 2.1), rr * .45, t, .40 * b, 0, !petit);
				if (e > 0) { forme(0, x, y + h * .62, z, (1.6 + h * .5) * f, 0, coul(EAU, .40 * e)); forme(1, x, y + h * 1.12, z, 2.1 * f * (.6 + .4 * e), t * 1.2, coul(OR, .95 * e)); }
			}
			else if (!petit) {
				// par nos propres yeux : le cercle au loin, deux rubans qui passent au bord de la vue
				couronne(sol, 3, Math.min(sol.r, 1.65), t * .7, t * 4, .030, EAU, .8 * a); double k = t / .8;
				for (int i = 0; i < 2; i++) spire(x, y + .1, z, 2.3, 2.0, 1.15, i * Math.PI + t * 1.3, 1.1, Math.max(0, k - .55), Math.min(1, k), .045, i == 0 ? OR : EAU, i == 0 ? MIEL : EAU, .6 * a * Math.clamp(1.6 - k, 0, 1));
			}
			if (!seme) { seme = true; if (!petit) for (int i = 0; i < 9; i++) { double an = moi ? i * TAU / 9 : al(0, TAU), v = al(.8, 1.7), d = moi ? al(2, 2.8) : rr * .7; plume(x + Math.cos(an) * d, y + h * al(.6, 1.2), z + Math.sin(an) * d, Math.cos(an) * v, al(.8, 1.9), Math.sin(an) * v, al(1.2, 2), al(.30, .48)); } }
			if (vie >= 1) for (reste += dt * (petit ? 16 : 34); reste > 1; reste--) { double an = al(0, TAU), d = rr * al(moi ? 1.1 : .5, 1.4); poussiere(x + Math.cos(an) * d, y + al(0, moi ? .4 : h * .6), z + Math.sin(an) * d, al(.8, 2), al(.6, 1.2), al(.16, .38) * (moi ? .6 : 1)); }
		}
	}

	// ------------------------------------------------------------------ bouclier : des sceaux qui se referment en coque autour du corps

	private static final class Bouclier extends SortsPoses.Pose {
		private static final int N = 13; private static final double[][] FACES = new double[N][];
		static { for (int i = 0; i < N; i++) { double v = 1 - 2 * (i + .5) / N, q = Math.sqrt(1 - v * v), an = i * 2.39996; FACES[i] = new double[] { Math.cos(an) * q, v, Math.sin(an) * q }; } }
		@Nullable Relief sol; boolean ferme, brise; double reste;
		@Override double retrait() { return .5; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			// l'absorption n'est connue du client que pour les joueurs : pour une autre créature, on attend la fin prévue
			if (t > 1 && finA < 0 && qui instanceof Player p && p.getAbsorptionAmount() <= 0) finir();
			boolean moi = moi(); double a = doux(vie), h = Math.max(.8, plus), R = Math.max(r, h) * .5 + .42, cy = y + h * .5, calme = doux((t - 1.1) / .8), nait = sort(t / .42), bat = .5 + .5 * Math.sin(t * 2.6), ouvre = 1 + .55 * (1 - vie), pied = Math.min(1.75, R * 1.15);
			if (bouge(sol, x, y, z, .05)) sol = new Relief(m, x, y, z, 1.9);
			couronne(sol, 0, pied, t * .6, t * 4, .020, EAU, (.95 - .45 * calme) * a); halo(sol, pied * 1.05, (.5 - .25 * calme) * a * nait);
			// au début, toute la coque ; ensuite, quelques sceaux qui tournent et veillent
			double tour = t * (1.3 - .8 * calme) + 3 * (1 - nait), c = Math.cos(tour), s = Math.sin(tour);
			for (int i = 0; i < N; i++) {
				double[] q = FACES[i]; boolean veille = i % 3 == 1 && Math.abs(q[1]) < .75, pair = i % 2 == 0; double k = (veille ? 1 - .5 * calme : 1 - calme) * (moi ? .22 * (1 - .7 * calme) : 1); if (k < .03) continue;
				double nx = q[0] * c - q[2] * s, ny = q[1], nz = q[0] * s + q[2] * c, loin = R * ouvre * (1 + 1.6 * (1 - sort((t - i * .015) / .4)));
				if (nx * (SortsDessin.cx - x) + ny * (SortsDessin.cy - cy) + nz * (SortsDessin.cz - z) < 0) k *= .45;
				SortsDessin.cercle(Couche.CERCLE_LUMIERE, pair ? 1 : 2, 2, x + nx * loin, cy + ny * loin * 1.05, z + nz * loin, SortsDessin.axes(nx, ny, nz), R * .50 * (.4 + .6 * nait), t * (pair ? .9 : -1.1), t * 4 - i * .04, pair ? EAU : OR, .78 * k * a);
			}
			if (!moi) {
				double e = Math.max(0, 1 - Math.abs(t - .42) / .28), coque = (.50 - .22 * calme + .10 * bat * calme) * a * nait;
				double vx = SortsDessin.cx - x, vy = SortsDessin.cy - cy, vz = SortsDessin.cz - z, l = Math.sqrt(vx * vx + vy * vy + vz * vz), av = Math.min(R, l * .5) / l, g = 1 - av, bx = x + vx * av, by = cy + vy * av, bz = z + vz * av;
				forme(7, bx, by, bz, R * 2.5 * ouvre * g, t * .3, coul(EAU, coque)); forme(2, bx, by, bz, R * 2.62 * ouvre * g, 0, coul(OR, .7 * coque));
				if (e > 0) { forme(0, x, cy, z, R * 4, 0, coul(EAU, .4 * e)); forme(1, x, cy + R * .4, z, R * 3.2, .3, coul(BLANC, .8 * e)); }
			}
			if (!ferme && t > .4) { ferme = true; if (!moi) eclats(26, R, cy, 2.4, false); }
			if (vie < 1 && !brise) { brise = true; eclats(moi ? 8 : 24, R, cy, 3, true); }
			if (vie >= 1) for (reste += dt * (t < 1.2 ? 26 : 5); reste > 1; reste--) { double[] q = boule(); poussiere(x + q[0] * R * 1.05, moi ? y + .2 : cy + q[1] * R, z + q[2] * R * 1.05, al(.2, .8), al(.6, 1.2), al(.14, .30)); }
		}
		private void eclats(int n, double R, double cy, double v, boolean plumes) {
			for (int i = 0; i < n; i++) { double[] q = boule(); double px = x + q[0] * R, py = cy + q[1] * R, pz = z + q[2] * R; if (plumes && i % 3 == 0) plume(px, py, pz, q[0] * v, q[1] * v + .6, q[2] * v, al(.8, 1.3), .36); else grain(SortsGrains.ETINCELLE, px, py, pz, al(.3, .7)).taille(.11, .02).vers(q[0] * v, q[1] * v, q[2] * v).coul(BLANC, i % 2 == 0 ? OR : EAU).poids(1.5, 2); }
		}
	}

	// ------------------------------------------------------------------ onde de soin : r est son rayon

	private static final class Nova extends SortsPoses.Pose {
		@Nullable Relief sol; boolean seme; double reste;
		@Override double retrait() { return .8; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			if (sol == null) sol = new Relief(m, x, y, z, Math.min(9, r * 1.05));
			double a = doux(vie), R = Math.min(sol.r, r); halo(sol, R, .40 * a * sort(t / .4)); couronnes(sol, R * .97, t, t * 2.8, .85 * a); couronne(sol, 3, R, -t * .8, t * 2.8 - .1, .032, OR, .8 * a);
			// l'onde : un mur de soie qui s'écarte, et un second souffle derrière lui
			for (int i = 0; i < 2; i++) { double q = (t - i * .32) / .85; if (q <= 0 || q >= 1) continue; double rr = R * sort(q) + .3, e = (1 - q) * (1 - q * q); onde(sol, Math.min(sol.r, rr * 1.12), i == 0 ? OR : EAU, e); SortsDessin.tube(1, x, y + .05, z, PLAT, 0, 1, 0, rr, rr * 1.06, 2.4 * (1 - .4 * q), t * .7 * (i == 0 ? 1 : -1), 6, -t * .7, i == 0 ? OR : EAU, .9 * e, 0); }
			// au centre, la source
			double b = sort(t / .18) * (1 - doux((t - .7) / 1.1)) * dehors(x, z);
			if (b > .01) {
				fut(x, y, z, 10 * sort(t / .3), .50, t, .85 * b, 0, true); for (int i = 0; i < 3; i++) spire(x, y, z, .9, 1.7, 6, i * TAU / 3 + t * 2.4, 1.1, Math.max(0, t * 1.3 - .8), Math.min(1, t * 1.6), .15, i == 1 ? EAU : OR, i == 1 ? EAU : MIEL, .9 * b);
				forme(0, x, y + 1.3, z, 5, 0, coul(EAU, .40 * b)); forme(1, x, y + 1.5, z, 7 * (.7 + .3 * b), t, coul(OR, .85 * b));
			}
			// une couronne de fûts jaillit quand l'onde les touche
			int n = (int) Math.clamp(r * 1.8, 8, 16);
			for (int i = 0; i < n; i++) { double an = i * TAU / n + .2, q = t - .42 - .05 * (i % 3); if (q <= 0) continue; double e = Math.min(1, q / .12) * (1 - doux((q - .35) / .9)) * a; if (e > .01) fut(x + Math.cos(an) * R * .93, y, z + Math.sin(an) * R * .93, (3.2 + (i % 3) * .9) * sort(q / .3), .15, t, .9 * e, 0, false); }
			if (!seme) { seme = true; Sorts.secouer(x, y, z, .15); gerbe(x, y + 1, z, 22, 7, 2.5); for (int i = 0; i < 28; i++) { double an = al(0, TAU), d = R * Math.sqrt(al(.03, .9)); plume(x + Math.cos(an) * d, y + al(1.6, 4.6), z + Math.sin(an) * d, Math.cos(an) * .7, al(-.2, .8), Math.sin(an) * .7, al(1.8, 3), al(.40, .66)); } }
			if (vie >= 1) for (reste += dt * 46; reste > 1; reste--) { double an = al(0, TAU), d = R * Math.sqrt(al(0, 1)); poussiere(x + Math.cos(an) * d, y + .1, z + Math.sin(an) * d, al(1.2, 2.8), al(.9, 1.7), al(.20, .44)); }
		}
	}

	// ------------------------------------------------------------------ appel : l'esprit gardien descend, ou une créature apparaît (petit)

	private static final class Appel extends SortsPoses.Pose {
		@Nullable Relief sol; boolean eclos; double reste; double[] f = { 0, 1 };
		@Override double retrait() { return .7; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean petit = id >= 0; double a = doux(vie), R = petit ? Math.clamp(r, .9, 4) : Math.min(4, r);
			if (sol == null) { sol = new Relief(m, x, y, z, R * 1.2); f = face(x, z); }
			halo(sol, R * 1.1, .45 * a * sort(t / .4)); couronnes(sol, R, t * 1.6, t * 3.4, .95 * a);
			double hb = petit ? 1.1 : 3.1, eclat = petit ? .45 : .75, k = Math.min(1, t / eclat), e = Math.max(0, 1 - Math.abs(t - eclat) / .30); int n = petit ? 3 : 6;
			// des rubans montent du cercle et se nouent en un cœur de lumière
			if (t < eclat + .35) { double b = 1 - Math.clamp((t - eclat) / .35, 0, 1); for (int i = 0; i < n; i++) spire(x, y + .05, z, R * .85, .06, hb, i * TAU / n + t * 2, .8, Math.max(0, k * 1.25 - .8), k, petit ? .08 : .15, i % 2 == 0 ? OR : EAU, i % 2 == 0 ? BLANC : EAU, .95 * b); }
			double de = petit ? 1 : dehors(x, z), g = (petit ? .5 : 1.1) * sort(k) * (t > eclat ? Math.max(0, 1 - (t - eclat) / (petit ? .9 : .5)) : 1); forme(0, x, y + hb, z, g * 4, 0, coul(EAU, .45 * a)); forme(0, x, y + hb, z, g * 1.5, 0, coul(BLANC, .95 * a)); forme(1, x, y + hb, z, g * 5, t * 1.5, coul(OR, .85 * a));
			if (e > 0) { forme(5, x, y + hb, z, (petit ? 2.4 : 6) * (1.4 - .4 * e), t, coul(OR, .7 * e)); forme(2, x, y + hb, z, (petit ? 1.2 : 3) * (2.2 - 1.6 * e), 0, coul(BLANC, .7 * e)); }
			if (!petit) {
				fut(x, y, z, 9 * sort(t / .35), .32, t, .5 * a * de * (1 - doux((t - .8) / .6)), 0, true);
				// l'esprit gardien se déploie
				double o = sort((t - eclat) / .5); if (o > 0) ange(x, y + hb + .30 * (t - eclat), z, f, 1.25, o, t, a);
			}
			if (!eclos && t > eclat) { eclos = true; gerbe(x, y + hb, z, petit ? 10 : 30, petit ? 3.5 : 7, 1); for (int i = 0; i < (petit ? 4 : 16); i++) { double an = al(0, TAU), v = al(.8, 2.6); plume(x, y + hb + al(-.3, .4), z, Math.cos(an) * v, al(.5, 2.2), Math.sin(an) * v, al(1.4, 2.6), al(.32, .58)); } }
			if (t < eclat + .8) for (reste += dt * (petit ? 14 : 40); reste > 1; reste--) { double an = al(0, TAU), d = R * Math.sqrt(al(.1, 1)); poussiere(x + Math.cos(an) * d, y + .1, z + Math.sin(an) * d, al(1.4, 3), al(.6, 1.2), al(.16, .36)); }
		}
	}

	// ------------------------------------------------------------------ résurrection : le ciel s'ouvre, les ailes se déploient, il se relève

	private static final class Resurrection extends SortsPoses.Pose {
		@Nullable Relief sol; boolean frappe; double reste, restePlume; double[] f = { 0, 1 };
		@Override double retrait() { return 1; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			boolean moi = moi(); double a = doux(vie), h = Math.max(1.2, plus), R = Math.max(2.4, r);
			if (bouge(sol, x, y, z, .3)) { if (sol == null) f = face(x, z); sol = new Relief(m, x, y, z, R * 1.7); }
			// la lumière tombe du ciel
			double tombe = .34, u = t - tombe, C = 17, desc = sort(t / tombe), jour = u < 0 ? desc : 1 - .72 * doux((u - .15) / .5), pied = u < 0 ? C * (1 - desc) : 0, fm = moi ? .22 : 1; int n = 8; double[][] g = new double[n][], c = new double[n][], s = new double[n][];
			for (int i = 0; i < n; i++) { double k = i / (n - 1.0), yy = y + pied + (C - pied) * k, e = a * jour * (1 - k * k) * fm * (i == 0 && u < 0 ? 0 : 1); g[i] = new double[] { x, yy, z, R * (.80 + .35 * k), .24 * e }; c[i] = new double[] { x, yy, z, R * .20, .80 * e }; s[i] = new double[] { x, yy, z, R * .75, .42 * e }; }
			bande(3, g, R, 0, EAU, EAU); bande(3, c, R * .22, 0, BLANC, OR); bande(1, s, R * .6, t * .5, OR, EAU);
			if (u < 0 && !moi) { forme(0, x, y + pied + 1.3, z, 4.5, 0, coul(EAU, .6 * desc)); forme(1, x, y + pied + 1.3, z, 6, t * 2, coul(OR, .95 * desc)); }
			// quatre sceaux descendent l'un après l'autre et s'arrêtent, étagés
			for (int i = 0; i < 4; i++) { boolean pair = i % 2 == 0; double q = sort((t - .08 * i) / .6), yy = y + .9 + i * (h * .55 + .35) + 9 * (1 - q), e = a * Math.min(1, t * 5 - i * .4) * (moi ? i > 2 ? .6 : 0 : .85); if (e > .02) SortsDessin.cercle(Couche.CERCLE_LUMIERE, pair ? 0 : 2, 2, x, yy + .1 * Math.sin(t * 2 + i), z, PLAT, R * (.80 - .13 * i) * (1 + .4 * (1 - vie)), t * (pair ? .8 : -1), 9, pair ? EAU : OR, e * (i == 0 ? .7 : 1)); }
			double trace = Math.max(0, u) * 3.2; halo(sol, R * 1.6, .55 * a * sort(u / .3)); couronnes(sol, R * 1.45, t * .8, trace, a); couronne(sol, 3, R * 1.62, -t, trace, .032, OR, .9 * a);
			if (u > 0) {
				if (!frappe) { frappe = true; Sorts.secouer(x, y, z, .5); if (!moi) gerbe(x, y + .6, z, 34, 9, 3); for (int i = 0; i < 32; i++) { double an = al(0, TAU), v = al(1.5, 5), d = moi ? 1.6 : .7; plume(x + Math.cos(an) * d, y + al(.3, h * 1.3), z + Math.sin(an) * d, Math.cos(an) * v, al(.8, 4), Math.sin(an) * v, al(1.8, 3.4), al(.40, .72)); } }
				double e = Math.max(0, 1 - u / .35); if (!moi && e > 0) { forme(0, x, y + h * .6, z, 9 - 3 * e, 0, coul(EAU, .55 * e)); forme(0, x, y + h * .6, z, 4, 0, coul(BLANC, .9 * e)); forme(5, x, y + h * .6, z, 6 + 7 * (1 - e), .4, coul(OR, .8 * e)); }
				for (int i = 0; i < 2; i++) { double q = (u - i * .22) / .8; if (q > 0 && q < 1) onde(sol, .4 + R * 1.5 * sort(q), i == 0 ? OR : EAU, 1 - q); }
			}
			// les ailes s'ouvrent, battent une fois, puis montent avec la lumière
			if (!moi) {
				double o = sort((u - .18) / .75), monte = doux((t - duree + .5) / 1.2), hy = y + h * .92 + .3 * o + 2.4 * monte, bat = .16 * Math.sin(u * 3.4) - .35 * Math.exp(-Math.abs(u - .95) * 6), oa = sort((u - .5) / .4) * a, ha = y + h + .75 + 2.4 * monte;
				double env = 3.5 + .3 * palier, va = a * (1 - monte * .5); ailes(x, hy - .30, z, f, env * .60, sort((u - .34) / .7), -.05, -bat * .7, .85 * va); ailes(x, hy, z, f, env, o, .30 + .08 * Math.sin(u * 2.2), bat, va); if (o > 0) forme(0, x - f[0] * .6, hy + .4, z - f[1] * .6, 6, 0, coul(EAU, .20 * o * a));
				aureole(x, ha, z, f, .62, t, oa);
				for (int i = 0; i < 3; i++) { double q = u * .8 - i * .12; if (q > 0) spire(x, y, z, R * .75, .5, h * 2.4, i * TAU / 3 + t, 1.6, Math.max(0, q - .7), Math.min(1, q), .12, i == 1 ? EAU : OR, i == 1 ? EAU : MIEL, .85 * a * Math.clamp(1.7 - q, 0, 1)); }
			}
			if (vie < 1) return;
			for (reste += dt * 44; reste > 1; reste--) { double an = al(0, TAU), d = R * 1.3 * Math.sqrt(al(moi ? .35 : .02, 1)); poussiere(x + Math.cos(an) * d, y + al(0, 1.5), z + Math.sin(an) * d, al(1, 3), al(.8, 1.6), al(.20, .46)); }
			for (restePlume += dt * 9; restePlume > 1; restePlume--) { double an = al(0, TAU), d = R * 1.2 * Math.sqrt(al(.1, 1)); plume(x + Math.cos(an) * d, y + al(4, 8), z + Math.sin(an) * d, al(-.3, .3), al(-1.6, -.8), al(-.3, .3), al(2, 3.4), al(.40, .66)); }
		}
	}

	// ------------------------------------------------------------------ sanctuaire : une cathédrale de lumière ; r est son rayon

	private static final class Sanctuaire extends SortsPoses.Pose {
		@Nullable Relief sol; double[] pieds = {}; double reste, restePlume; int vague = -1;
		@Override double retrait() { return 1.1; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, float part, double vie) {
			double R = Math.min(r, 12) * .95; int n = R > 7 ? 12 : 8; boolean leger = Sorts.reduit();
			if (sol == null) { sol = new Relief(m, x, y, z, Math.min(9, r)); pieds = new double[n]; for (int i = 0; i < n; i++) { double an = i * TAU / n; pieds[i] = sous(m, x + Math.cos(an) * R, y, z + Math.sin(an) * R); } Sorts.secouer(x, y, z, .35); }
			double a = doux(vie), rs = Math.min(sol.r, r), pouls = t % 1, coup = Math.exp(-pouls * 4), H = 4.6, F = H + 2.2 + R * .42, mur = (.62 + .30 * coup) * a;
			halo(sol, rs, (.28 + .12 * coup) * a * sort(t / .6)); couronnes(sol, rs * .98, t * .5, t * 2, (t < 1 ? 1 : .72) * a); couronne(sol, 3, rs * .66, -t * .5, t * 2 - .3, .034, MIEL, .7 * a); if (t > .8 && vie >= 1) onde(sol, .3 + (rs - .3) * sort(pouls), OR, .6 * sq(1 - pouls));
			// les piliers se lèvent l'un après l'autre
			double[][] tete = new double[n + 1][];
			for (int i = 0; i < n; i++) {
				double an = i * TAU / n, px = x + Math.cos(an) * R, pz = z + Math.sin(an) * R, k = sort((t - .10 - .035 * i) / .55), b = pieds[i], haut = (y + H - b) * k; tete[i] = new double[] { px, b + haut, pz }; if (k <= 0) continue;
				fut(px, b, pz, haut, .15, t, mur, .8 * mur, i % 2 == 0 && !leger); forme(0, px, b + .15, pz, 1.3, 0, coul(EAU, .5 * a * k)); if (k > .9) forme(1, px, b + haut, pz, 1.1 + .6 * coup, t * .6 + i, coul(OR, .8 * a));
			}
			tete[n] = tete[0];
			// les ogives d'un pilier à l'autre, puis les nervures jusqu'à la clef de voûte
			double og = sort((t - .62) / .5), ne = sort((t - .8) / .6), cl = y + F; double[] clef = { x, cl, z };
			if (og > 0) for (int i = 0; i < n; i++) {
				double[] p = tete[i], q = tete[i + 1], mi = { (p[0] + q[0]) / 2, y + H + R * .40, (p[2] + q[2]) / 2 };
				for (int s = 0; s < 2; s++) { double[] d = s == 0 ? p : q, c = { d[0] * .92 + mi[0] * .08, y + H + R * .24, d[2] * .92 + mi[2] * .08 }; double[][] w = new double[9][]; for (int j = 0; j < 9; j++) { double[] v = SortsPoses.courbe(d, c, mi, j / 8.0 * og); w[j] = new double[] { v[0], v[1], v[2], .13, .80 * mur }; } bande(3, w, .13, 0, OR, EAU); }
			}
			if (ne > 0) for (int i = 0; i < n; i++) {
				double[] p = tete[i], c = { x + (p[0] - x) * .72, cl - .2, z + (p[2] - z) * .72 }; int g = 12; double[][] w = new double[g][], v = new double[g][];
				for (int j = 0; j < g; j++) { double u = j / (g - 1.0) * ne; double[] q = SortsPoses.courbe(p, c, clef, u * .9); w[j] = new double[] { q[0], q[1], q[2], .16 - .05 * u, .80 * mur * (1 - .8 * u * u) }; v[j] = new double[] { q[0], q[1], q[2], .42, .32 * a * (1 - .7 * u) }; }
				bande(3, w, .15, 0, OR, BLANC); if (i % 2 == 0 && !leger) bande(1, v, .42, t * .25 + i * .3, EAU, OR);
			}
			// la rosace, à la clef de voûte, et ses rais qui tournent doucement
			double ro = sort((t - 1.1) / .6), rr = R * .40 * ro * (1 + .3 * (1 - vie));
			if (ro > 0) {
				SortsDessin.cercle(Couche.CERCLE_LUMIERE, 1, 2, x, cl - .5, z, PLAT, rr, t * .3, 9, EAU, .9 * a); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 2, 2, x, cl - .7, z, PLAT, rr * .72, -t * .4, 9, OR, .9 * a); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 0, 2, x, cl - .4, z, PLAT, rr * 1.2, -t * .2, 9, MIEL, .8 * a);
				forme(0, x, cl - .5, z, 2.6, 0, coul(OR, .30 * a)); forme(1, x, cl - .5, z, 4 + 1.5 * coup, t * .3, coul(OR, .7 * a));
				for (int i = 0; i < (leger ? 0 : 5); i++) { double an = i * TAU / 5 + t * .16, d = R * (.42 + .12 * Math.sin(t * .7 + i * 2)); double[][] w = new double[5][]; for (int j = 0; j < 5; j++) { double u = j / 4.0, l = rr * .5 + (d - rr * .5) * u; w[j] = new double[] { x + Math.cos(an) * l, cl - .6 - (F - .6) * u, z + Math.sin(an) * l, .30 + u, .15 * a * ro * (1 - .55 * u) }; } bande(3, w, 1, 0, OR, EAU); }
			}
			if (vie < 1) return;
			if (vague != (int) t && t > .8) { vague = (int) t; for (int i = 0; i < n; i += 2) gerbe(tete[i][0], tete[i][1], tete[i][2], 2, 2.5, .8); }
			for (reste += dt * 24; reste > 1; reste--) { double an = al(0, TAU), d = R * Math.sqrt(al(.03, 1)); poussiere(x + Math.cos(an) * d, y + al(0, .6), z + Math.sin(an) * d, al(.7, 1.8), al(1.4, 2.6), al(.18, .40)); }
			for (restePlume += dt * 10; restePlume > 1; restePlume--) { double an = al(0, TAU), d = R * .9 * Math.sqrt(al(.03, 1)); plume(x + Math.cos(an) * d, y + al(H, F - .6), z + Math.sin(an) * d, al(-.3, .3), al(-1, -.4), al(-.3, .3), al(3, 4.6), al(.40, .68)); }
		}
		private static double sq(double v) { return v * v; }
	}

	// ------------------------------------------------------------------ le don : une arche de lumière jusqu'à l'allié

	private static final class Don extends SortsPoses.Lien {
		double reste; boolean recu; double @Nullable [] cote;
		@Override double duree() { return .95; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double k) {
			double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.sqrt(dx * dx + dy * dy + dz * dz); if (l < .4) return; if (cote == null) cote = new double[] { -dz / l, 0, dx / l };
			double[] c = { (a[0] + b[0]) / 2 + cote[0] * l * .12, (a[1] + b[1]) / 2 + .5 + l * .20, (a[2] + b[2]) / 2 + cote[2] * l * .12 }; double te = sort(t / .32), qu = doux((t - .30) / .55), fin = 1 - doux((t - .6) / .35); int n = 30;
			for (int j = 0; j < 4; j++) {
				double large = j == 0 ? .60 : j == 1 ? .20 : .12; double[][] q = new double[n][];
				for (int i = 0; i < n; i++) { double f = i / (n - 1.0), u = qu + (te - qu) * f, an = u * l * 1.1 - t * 9 + j * Math.PI, e = j < 2 ? 0 : (.20 + .08 * j) * Math.sin(Math.PI * u) + .03, g = Math.min(1, u * l / 2.4 + .08); double[] p = SortsPoses.courbe(a, c, b, u); q[i] = new double[] { p[0] + cote[0] * Math.cos(an) * e, p[1] + Math.sin(an) * e, p[2] + cote[2] * Math.cos(an) * e, large * (.45 + .55 * f), (j == 0 ? .5 : .95) * fin * g * (.25 + .75 * f) }; }
				bande(j == 0 ? 1 : 3, q, large, -t * 1.2, j == 1 ? OR : j == 2 ? MIEL : EAU, j == 1 ? BLANC : j == 2 ? OR : EAU);
			}
			double[] p = SortsPoses.courbe(a, c, b, te); if (te < .999) { double g = Sorts.pres(p[0], p[1], p[2]); forme(0, p[0], p[1], p[2], 1.5 * g, 0, coul(EAU, .7)); forme(1, p[0], p[1], p[2], 2.6 * g, t * 3, coul(OR, .95)); }
			for (reste += dt * 60 * fin; reste > 1; reste--) { double u = al(qu, te); double[] q = SortsPoses.courbe(a, c, b, u); if (u * l > 1.2) poussiere(q[0] + al(-.15, .15), q[1] + al(-.15, .15), q[2] + al(-.15, .15), al(-.2, .5), al(.4, .9), al(.13, .28)); }
			if (te > .97) { if (!recu) { recu = true; gerbe(b[0], b[1], b[2], 9, 2.6, .8); } double e = Math.clamp(1 - (t - .28) / .4, 0, 1); forme(0, b[0], b[1], b[2], 2.4, 0, coul(EAU, .5 * e)); forme(2, b[0], b[1], b[2], .6 + 1.9 * (1 - e), 0, coul(OR, .9 * e)); }
		}
	}

	// ------------------------------------------------------------------ la frappe : un trait droit, une croix d'éclats

	private static final class Frappe extends SortsPoses.Lien {
		boolean touche; final double angle = al(0, TAU);
		@Override double duree() { return .55; }
		@Override
		void dessiner(ClientLevel m, double t, double dt, double k) {
			double dx = b[0] - a[0], dy = b[1] - a[1], dz = b[2] - a[2], l = Math.sqrt(dx * dx + dy * dy + dz * dz); if (l < .3) return; dx /= l; dy /= l; dz /= l;
			double te = Math.min(1, t / .08), fin = Math.pow(1 - k, 1.4), qu = doux((t - .12) / .4) * .8; int n = 14; double[] ax = SortsDessin.axes(dx, dy, dz); double[][] q = new double[n][], c = new double[n][], e = new double[n][];
			for (int i = 0; i < n; i++) { double g = l * (qu + (te - qu) * i / (n - 1.0)), f = Math.min(1, g / 2.5 + .05) * fin, px = a[0] + dx * g, py = a[1] + dy * g, pz = a[2] + dz * g; q[i] = new double[] { px, py, pz, .34, .5 * f }; c[i] = new double[] { px, py, pz, .11, f }; e[i] = new double[] { px, py, pz, .42, .8 * f }; }
			bande(3, q, .34, 0, EAU, EAU); bande(3, c, .11, 0, OR, BLANC); bande(2, e, .42, Math.floor(t * 26) * .37, OR, EAU);
			for (int i = 0; i < 3; i++) { double u = t * 4.5 - i * .22, g = 1 + (l - 1) * u; if (u > 0 && u < 1 && l > 2) SortsDessin.cercle(Couche.CERCLE_LUMIERE, 3, 2, a[0] + dx * g, a[1] + dy * g, a[2] + dz * g, ax, .30 + .35 * u, t * 5, 9, i == 1 ? OR : EAU, .9 * (1 - u)); }
			if (te < 1) return;
			if (!touche) {
				touche = true; Sorts.secouer(b[0], b[1], b[2], .10);
				for (int i = 0; i < 18; i++) { double[] w = boule(); double s = al(2, 6.5); grain(SortsGrains.ETINCELLE, b[0], b[1], b[2], al(.25, .6)).taille(al(.07, .13), .02).vers(w[0] * s + dx * 2, w[1] * s + 1, w[2] * s + dz * 2).coul(BLANC, i % 2 == 0 ? OR : EAU).poids(5, 2); }
				for (int i = 0; i < 3; i++) { double[] w = boule(); plume(b[0], b[1], b[2], w[0] * 2, 1.2, w[2] * 2, al(.9, 1.5), .38); }
			}
			double u = (t - .08) / .4, ec = Math.clamp(1 - u, 0, 1), ouvre = sort(u); forme(0, b[0], b[1], b[2], 2.6, 0, coul(EAU, .55 * ec)); forme(0, b[0], b[1], b[2], 1.1, 0, coul(BLANC, ec)); forme(1, b[0], b[1], b[2], 3.6 * (.6 + .4 * ec), angle, coul(OR, ec));
			forme(13, b[0], b[1], b[2], 1.2 + 1.4 * ouvre, angle, coul(BLANC, .8 * ec)); forme(13, b[0], b[1], b[2], 1.2 + 1.4 * ouvre, angle + Math.PI, coul(EAU, .8 * ec)); SortsDessin.cercle(Couche.CERCLE_LUMIERE, 2, 2, b[0] - dx * .3, b[1] - dy * .3, b[2] - dz * .3, ax, .35 + .75 * ouvre, t * 3, 9, OR, .95 * ec);
		}
	}
}
