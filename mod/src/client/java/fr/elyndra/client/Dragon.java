package fr.elyndra.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.jspecify.annotations.Nullable;

/**
 * La vie du dragon : son squelette, ses animations (une par palier de la fête des votes) et ce qu'il déclenche (flammes, éclats, bruits, feux d'artifice dans le monde).
 * Tout se compte en points du croquis (1920 de large). Les mouvements se décrivent en étapes : quand, quelle valeur, et comment y aller.
 */
final class Dragon {
	// ce qui bouge : l'œuf (O…), sa coquille du haut (L…), le corps (D…), la tête (H…), le regard, les ailes, les effets, puis sa place dans le ciel (XX, YY, ZZ : ZZ est la distance, 1 devant l'écran). HAU : les ailes levées et tenues, juste avant de s'élancer. JOIE : il saute sur place, heureux
	static final int OY = 0, ORX = 1, ORZ = 2, OSQ = 3, FIS = 4, LY = 5, LX = 6, LZ = 7, LRX = 8, LRZ = 9, ECL = 10, DV = 11, DX = 12, DY = 13, DZ = 14, DS = 15, DRY = 16, DRX = 17, DRZ = 18, COU = 19, HRY = 20, HRX = 21, HRZ = 22, JOU = 23, RX = 24, RY = 25, COL = 26, PAU = 27, MAQ = 28, COR = 29, ORE = 30, BA = 31, AIL = 32, BAT = 33, JAM = 34, FEU = 35, LUM = 36, RAI = 37, BG = 38, BD = 39, NID = 40, NX = 41, SOUF = 42, SEP = 43, TEN = 44, MEC = 45, PAT = 46, BR = 47, XX = 48, YY = 49, ZZ = 50, HAU = 51, JOIE = 52, NB = 53;
	static final double TOUR = 2 * Math.PI, NID_ECHELLE = 4.6, LOIN_ECHELLE = 10, NZ = LOIN_ECHELLE / NID_ECHELLE;   // au nid, il est à la distance NZ
	private static final double OEIL_Y = 400, NID_Y = 150, NY = NID_Y - OEIL_Y;
	private static final char IO = 'x', L = 'l', O = 'o', I = 'i', B = 'b', E = 'e';
	private static final int[] TEINTES = { 0x78CDFF, 0xFFAA3C, 0xFF5428, 0xB264FF }, COEURS = { 0xEBFAFF, 0xFFF6C8, 0xFFE2AA, 0xF6E2FF };

	record Cle(double t, double v, char allure) {}
	private static Cle c(double t, double v) { return new Cle(t, v, IO); }
	private static Cle c(double t, double v, char a) { return new Cle(t, v, a); }
	private static Cle[] seco(double d, double a, double f) {
		List<Cle> l = new ArrayList<>();
		for (double t = 0; t < d; t += 1 / f) l.add(new Cle(t + 1 / f, (l.size() % 2 == 1 ? -1 : 1) * a * (1 - t / d), L));
		l.add(new Cle(d + .05, 0, L));
		return l.toArray(new Cle[0]);
	}
	private static Cle[] suite(Cle[] a, Cle... b) {
		Cle[] r = java.util.Arrays.copyOf(a, a.length + b.length);
		System.arraycopy(b, 0, r, a.length, b.length);
		return r;
	}

	interface Tic { void a(double t, double dt); }
	private record Piste(int quoi, boolean fil, Cle[] cles) {}
	private record Moment(double t, Runnable r) {}

	/** Une animation. */
	static final class Scene {
		final String nom;
		final double duree;
		final List<Piste> pistes = new ArrayList<>();
		final List<Moment> moments = new ArrayList<>();
		@Nullable Tic tic;
		@Nullable Runnable fin;
		double[] depart = new double[NB];
		int faits;
		boolean lache;                                                    // les étapes ne commandent plus rien : la scène est finie, il ne reste que la chute de l'œuf neuf

		Scene(String nom, double duree) { this.nom = nom; this.duree = duree; }
		Scene k(int quoi, Cle... c) { pistes.add(new Piste(quoi, false, c)); return this; }
		/** Passe par tous les points sans jamais s'arrêter : pour voler. */
		Scene fil(int quoi, Cle... c) { pistes.add(new Piste(quoi, true, c)); return this; }
		Scene a(double t, Runnable r) { moments.add(new Moment(t, r)); return this; }
		Scene tic(Tic t) { tic = t; return this; }
		Scene fin(Runnable r) { fin = r; return this; }
	}

	final double[] p = new double[NB];
	final DragonEffets effets = new DragonEffets();
	private final Random h = new Random();
	private final ArrayDeque<java.util.function.Supplier<Scene>> file = new ArrayDeque<>();
	private @Nullable Scene scene;
	private double ts, t, vitesse = 1, remue, aile;                              // aile : où en est le battement
	int stade, vus, coul;
	/** Ce qu'il reste au compte à rebours, en secondes (Votes le dit à chaque image ; 0 : pas de compte). La fusée part à zéro, la même seconde pour tout le monde, qu'on passe le vol ou non. */
	double compteReste;
	private double patience = -1;                                        // depuis quand il attend, la fusée dans la patte
	boolean partie, grande;                                              // la fusée est partie ; c'est celle des 250 votes
	double large = 1920, haut = 1080, plein = .7;                         // l'écran, et la part remplie de la barre
	private double fx = -610, fy = 330;                                   // où il se pose, depuis le milieu du ciel
	private double cx = 960, ox, oy, os = NID_ECHELLE;                    // milieu de l'écran ; où tombe le modèle, et sa taille
	private double dtir = -1;
	private int tirs;
	private boolean tete;
	double[] bouche, meche, fusee;                                       // points du modèle, à l'image précédente
	double[] souffle = { 0, 0, 1 };
	double fuseeX, fuseeY, fuseeV, fuseeT = -1;                           // la fusée en vol

	Dragon() { naitre(); }

	private void naitre() { java.util.Arrays.fill(p, 0); p[DY] = -14; p[DZ] = -1.5; p[DS] = .8; p[OSQ] = 1; p[JOU] = 1; p[COL] = .12; p[COR] = .4; p[ORE] = .3; p[NID] = 1; p[ZZ] = 1; }

	void oublier() { file.clear(); scene = null; vitesse = 1; naitre(); stade = vus = coul = 0; partie = grande = tete = false; dtir = -1; tirs = 0; fuseeT = -1; effets.vider(); }

	boolean occupe() { return scene != null || !file.isEmpty(); }
	boolean joue(String nom) { return scene != null && scene.nom.equals(nom); }
	double temps() { return scene == null ? 0 : ts; }
	double feuGauche() { return p[BG]; }
	double feuDroite() { return p[BD]; }

	void ecran(double l, double ht) { large = l; haut = ht; cx = l / 2; fx = 350 - cx; fy = ht - 350 - OEIL_Y; }

	// ------------------------------------------------------------------ jouer

	private void jouer(java.util.function.Supplier<Scene> s) { if (scene != null) { file.add(s); vitesse = 2.4; } else debut(s.get()); }
	private void debut(Scene s) { scene = s; ts = 0; s.depart = p.clone(); }

	/** Un vote arrive : le combientième de la série. */
	void vote(int n) {
		vus = n;
		if (n == 1) jouer(this::tremble);
		else if (n == 2) jouer(this::fissure);
		else if (n == 3) { stade = 1; jouer(this::sortie); }
		else if (n == 6) { stade = 2; jouer(this::brise); }
		else if (n >= 10) { stade = 3; jouer(this::envol); }
		else { double s = n % 2 == 1 ? 1 : -1; jouer(() -> souffle(s)); }
	}
	void rendormir() { jouer(this::rendort); }
	void fete(boolean g) { jouer(() -> scenefete(g, false)); }
	/** Il arrive tout de suite devant l'écran avec sa fusée : ni ciel, ni caméra, ni nuit. */
	void coucou(boolean g) { jouer(() -> scenefete(g, true)); }

	/** Avance jusqu'au bout de tout ce qui est prévu, sans rien montrer (essais). */
	void sauter() { Sons.muet = true; for (int i = 0; i < 4000 && occupe(); i++) { avancer(.03); poser(new ArrayList<>(), new ArrayList<>()); } effets.vider(); Sons.muet = false; }

	private static double borne(double x) { return Math.clamp(x, 0, 1); }
	private static double allure(char a, double t) {
		return switch (a) {
			case L -> t;
			case O -> 1 - Math.pow(1 - t, 3);
			case I -> t * t * t;
			case B -> 1 + 2.7 * Math.pow(t - 1, 3) + 1.7 * Math.pow(t - 1, 2);
			case E -> t == 0 || t == 1 ? t : Math.pow(2, -9 * t) * Math.sin((t * 9 - .75) * 2.0944) + 1;
			default -> t < .5 ? 2 * t * t : 1 - Math.pow(-2 * t + 2, 2) / 2;
		};
	}

	private static double valeur(Piste q, double depart, double t) {
		Cle[] c = q.cles;
		int n = c.length;
		if (t >= c[n - 1].t) return c[n - 1].v;
		int i = 0;
		while (t >= c[i].t) i++;
		double t0 = i == 0 ? 0 : c[i - 1].t, v0 = i == 0 ? depart : c[i - 1].v, t1 = c[i].t, v1 = c[i].v, d = t1 - t0, u = d <= 0 ? 1 : borne((t - t0) / d);
		if (!q.fil) return v0 + (v1 - v0) * allure(c[i].allure, u);
		double a = 0, b = 0;                                              // vitesses en entrant et en sortant : la même des deux côtés d'un point
		if (i > 0) { double tp = i == 1 ? 0 : c[i - 2].t, vp = i == 1 ? depart : c[i - 2].v; a = pente(tp, vp, t0, v0, t1, v1); }
		if (i < n - 1) b = pente(t0, v0, t1, v1, c[i + 1].t, c[i + 1].v);
		double u2 = u * u, u3 = u2 * u;
		return (2 * u3 - 3 * u2 + 1) * v0 + (u3 - 2 * u2 + u) * d * a + (-2 * u3 + 3 * u2) * v1 + (u3 - u2) * d * b;
	}
	/** Pente douce qui ne dépasse jamais les points (sinon il traverserait l'écran). */
	private static double pente(double t0, double v0, double t1, double v1, double t2, double v2) {
		double a = (v1 - v0) / (t1 - t0), b = (v2 - v1) / (t2 - t1);
		if (a * b <= 0) return 0;
		double w1 = 2 * (t2 - t1) + (t1 - t0), w2 = (t2 - t1) + 2 * (t1 - t0);
		return (w1 + w2) / (w1 / a + w2 / b);
	}

	/** Avance de dt secondes. */
	void avancer(double dt) {
		dt = Math.min(dt, .25);
		while (dt > 0) { double d = Math.min(dt, 1 / 45.0); pas(d); dt -= d; }
	}

	private void pas(double dt) {
		t += dt;
		remue += dt * p[JOIE];
		double avant = aile;
		aile += dt * (geant() ? 8 + 2.5 * p[BAT] : 8 + (6 * p[BAT]) * (1 - p[JOIE]) + 2 * p[JOIE]);      // tout petit, il bat vite ; vu en grand dans le ciel, plus lentement
		if (p[BAT] > .5 && p[DV] > .5 && Math.floor(avant / TOUR) != Math.floor(aile / TOUR)) son(Sons.AILE, geant() ? Math.clamp(60 / oeilGeant, .08, .8) : Math.min(.5, .42 / (libre() ? distance() : 1.6)) * Math.min(1, p[BAT]), geant() ? .8 : 1.65);
		if (Math.floor(avant / TOUR) != Math.floor(aile / TOUR)) {
			if (geant()) Cinematique.coup(p[BAT] * Math.clamp(90 / oeilGeant, 0, 1.2));      // le joueur sent chaque coup d'ailes, de plus en plus fort quand il approche
			if (p[JOIE] > .6 && p[SEP] > .5) bond();
		}
		Scene s = scene;
		if (s != null) {
			double d = dt * vitesse;
			ts += d;
			if (!s.lache) for (Piste q : s.pistes) p[q.quoi] = valeur(q, s.depart[q.quoi], ts);
			while (s.faits < s.moments.size() && ts >= s.moments.get(s.faits).t) s.moments.get(s.faits++).r.run();
			if (s.tic != null) s.tic.a(ts, d);
			if (ts >= s.duree) {
				scene = null;
				if (s.fin != null) s.fin.run();
				if (scene == null) { var n = file.poll(); if (n != null) debut(n.get()); else vitesse = 1; }
				if (file.isEmpty() && vitesse > 1) vitesse = 1.5;
			}
		}
		if (p[ECL] > 0 && p[ECL] < 3 && !joue("rendort")) p[ECL] += dt * vitesse;
		placer();
		repos(dt);
		souffler(dt);
		voler(dt);
		effets.avancer(dt);
	}

	/** Loin du nid ? Alors sa place dans le ciel donne sa taille à l'écran. */
	boolean libre() { return p[SEP] > .5 && p[DV] > .5; }
	double distance() { return Math.max(.6, p[ZZ]); }
	/** Il est dans le grand ciel du monde, pas devant l'écran. */
	boolean geant() { return joue("fete") && Cinematique.vole(); }
	/** Rien à voir : entre deux plans, ou passé derrière la caméra. */
	boolean cache;
	private double oeilGeant = 170;
	private void placer() {
		cache = false;
		if (geant()) {
			double[] q = Cinematique.projeter(large, haut);
			if (q == null) { cache = true; return; }
			ox = q[0]; oy = q[1]; os = q[2]; oeilGeant = q[3];
			return;
		}
		if (joue("fete") && ts > 1.95 && ts < 10.1) cache = true;
		if (libre()) { double z = distance(); ox = cx + p[XX] / z; oy = OEIL_Y + p[YY] / z; os = LOIN_ECHELLE / z; }
		else { ox = cx; oy = NID_Y; os = NID_ECHELLE; }
	}
	/** Il lâche ses ailes levées : le battement repart du haut, avec un grand coup vers le bas. */
	private void elan(double force) { aile = Math.ceil(aile / TOUR) * TOUR; effets.vent(ox, oy + 6 * os, 26, force); son(Sons.AILE, .9, 1.05); }

	/** Il retombe et repart : des étincelles sous ses pattes, et un petit cri de temps en temps. */
	private void bond() {
		double q = os * 4;
		for (int i = -2; i <= 2; i++) effets.etincelle(ox + i * q * .5, oy + os * 7, i * 55 + (h.nextDouble() - .5) * 40, -60 - h.nextDouble() * 90, 2.2, .35 + h.nextDouble() * .25, i % 2 == 0 ? 0xFFD66B : 0xFFF4D2, 420, 0);
		son(Sons.POSE, .16, 1.9);
		if (Math.floorMod((int) Math.floor(aile / TOUR), 4) == 3) son(Sons.CRI, .32, 1.75);
	}

	double x() { return ox; }
	double y() { return oy; }
	double echelle() { return os; }
	/** L'œil est tout près quand il fonce vers l'écran : ce qui est devant grossit davantage. */
	double oeil() { return geant() ? oeilGeant : libre() ? Math.clamp(35 + 62 * distance(), 78, 170) : 170; }

	static final double PENTE = .17;
	/** Où tombe un point du modèle à l'écran. */
	private double[] vers(double x, double y, double z) {
		double c = geant() ? 1 : Math.cos(PENTE), s = geant() ? 0 : Math.sin(PENTE), b = y * c - z * s, a = y * s + z * c, d = oeil(), q = os * d / Math.max(8, d - a);
		return new double[] { ox + x * q, oy - b * q };
	}
	private double[] vers(double[] v) { return vers(v[0], v[1], v[2]); }

	private void repos(double dt) {
		if (scene != null || p[DV] == 0) return;
		int k = (int) Math.floor(t * .5) % 7;
		double c = new double[] { 0, .8, -.8, 0, .4, 0, -.5 }[k], v = new double[] { 0, .3, .1, -.4, .5, 0, .2 }[k];
		p[RX] += (c - p[RX]) * Math.min(1, dt * 9); p[RY] += (v - p[RY]) * Math.min(1, dt * 9); p[HRY] += (c * .22 - p[HRY]) * Math.min(1, dt * 4);
		p[MAQ] += ((k == 3 ? .22 : .06) - p[MAQ]) * Math.min(1, dt * 6);
	}
	private double clin() { double q = (t + (t > 7 ? .7 : 0)) % 3.7; return q < .16 ? Math.sin(q / .16 * Math.PI) : 0; }

	// ------------------------------------------------------------------ squelette

	private static double[] unite() { return new double[] { 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0 }; }
	private static double[] os(double[] p, double x, double y, double z) { return os(p, x, y, z, 0, 0, 0, 1, 1, 1); }
	private static double[] os(double[] p, double x, double y, double z, double rx, double ry, double rz) { return os(p, x, y, z, rx, ry, rz, 1, 1, 1); }
	private static double[] os(double[] p, double x, double y, double z, double rx, double ry, double rz, double s) { return os(p, x, y, z, rx, ry, rz, s, s, s); }
	private static double[] os(double[] p, double x, double y, double z, double rx, double ry, double rz, double sx, double sy, double sz) {
		double a = Math.cos(ry), b = Math.sin(ry), c = Math.cos(rx), d = Math.sin(rx), e = Math.cos(rz), f = Math.sin(rz);
		double[] r = { a * e + b * d * f, -a * f + b * d * e, b * c, c * f, c * e, -d, -b * e + a * d * f, b * f + a * d * e, a * c }, o = new double[12];
		for (int i = 0; i < 3; i++) {
			double k = p[i * 4], q = p[i * 4 + 1], w = p[i * 4 + 2];
			o[i * 4] = (k * r[0] + q * r[3] + w * r[6]) * sx; o[i * 4 + 1] = (k * r[1] + q * r[4] + w * r[7]) * sy; o[i * 4 + 2] = (k * r[2] + q * r[5] + w * r[8]) * sz;
			o[i * 4 + 3] = k * x + q * y + w * z + p[i * 4 + 3];
		}
		return o;
	}
	private static double[] app(double[] m, double x, double y, double z) {
		return new double[] { m[0] * x + m[1] * y + m[2] * z + m[3], m[4] * x + m[5] * y + m[6] * z + m[7], m[8] * x + m[9] * y + m[10] * z + m[11] };
	}
	private double r3(double a) { return DragonEffets.r3(a); }

	private List<DragonModele.Morceau> liste = new ArrayList<>();
	private void m(String f, double[] m) { DragonModele.Forme k = DragonModele.forme(f); if (k != null) liste.add(new DragonModele.Morceau(k, k, m, false)); }
	private void sans(String f, double[] m) { DragonModele.Forme k = DragonModele.forme(f); if (k != null) liste.add(new DragonModele.Morceau(k, null, m, false)); }
	private void coque(String f, double[] m) { DragonModele.Forme k = DragonModele.forme(f); if (k != null) liste.add(new DragonModele.Morceau(k, k, m, true)); }

	/** Met chaque morceau à sa place. Quand il a quitté le nid, son corps va dans l'autre liste. */
	void poser(List<DragonModele.Morceau> nid, List<DragonModele.Morceau> loin) {
		liste = nid;
		boolean cal = scene == null;
		double resp = Math.sin(t * 2.1);
		double[] r = unite();
		m("nid", r);
		double q0 = 1 / Math.sqrt(p[OSQ]);
		double[] b = os(r, p[NX], -13 + p[OY], 0, p[ORX], 0, p[ORZ] + (cal && vus < 3 && p[DV] == 0 ? Math.sin(t * 1.3) * .012 : 0), q0, p[OSQ], q0), e = os(b, 0, 13, 0);
		coque("oeuf1", e);
		double[] lq = os(e, p[LX], 1.6 + p[LY] + (p[DV] > 0 && p[LY] > 1 ? resp * .18 : 0), -7 + p[LZ], p[LRX], 0, p[LRZ]), lb = os(lq, 0, -1.6, 7);
		for (int i = 0; i < 9; i++) {
			if (p[ECL] <= 0) { coque("oeuf" + (i + 2), lb); continue; }
			double k = p[ECL];
			if (k > 1.5) continue;
			double[] g = DragonModele.GERMES[i];
			double vx = g[0] * 2.6 + (r3(i) - .5) * 10, vy = 20 + r3(i + 9) * 16, vz = g[2] * 2 + 10 + r3(i + 4) * 14;
			double[] m = os(r, g[0] + vx * k, g[1] + p[LY] + vy * k - 34 * k * k, g[2] + vz * k, k * (4 + r3(i) * 5), k * 3, k * (r3(i + 2) - .5) * 9, 1 - borne((k - .9) / .6));
			coque("oeuf" + (i + 2), os(m, -g[0], -g[1], -g[2]));
		}
		if (p[DV] < .5) return;
		if (libre()) liste = loin;
		double tenu = p[HAU], vol = p[BAT] * (1 - tenu), porte = Math.sin(aile - 1.3) * vol;      // porte : chaque coup d'ailes le soulève, puis il retombe un peu
		double tour = aile / TOUR - Math.floor(aile / TOUR), bas = .4;     // les ailes descendent vite, grandes ouvertes, et remontent plus lentement, le bout replié
		double coup = tour < bas ? Math.cos(Math.PI * tour / bas) : -Math.cos(Math.PI * (tour - bas) / (1 - bas)), plie = tour < bas ? 0 : Math.sin(Math.PI * (tour - bas) / (1 - bas));
		// la joie : un bond par battement, il s'écrase un peu en touchant, s'étire en montant, se penche d'un côté puis de l'autre, et fait un tour sur lui-même au quatrième
		double joie = p[JOIE], air = borne((tour - .10) / .82), saut = joie * 4 * air * (1 - air), pose = joie * Math.exp(-Math.pow(Math.min(tour, 1 - tour) / .09, 2));
		int nb = Math.floorMod((int) Math.floor(aile / TOUR), 4);
		double cote = (nb % 2 == 0 ? 1 : -1) * saut, pirouette = nb == 3 ? TOUR * air * air * (3 - 2 * air) * (joie > .6 ? 1 : 0) : 0;
		double etire = 1 + .045 * vol * Math.sin(aile - .3) - .11 * tenu + .07 * saut - .15 * pose, serre = p[DS] / Math.sqrt(etire);
		double[] al = geant() ? Cinematique.allure() : null;
		double[] d = al != null ? os(Cinematique.regard(), 0, porte * 2.8, 0, al[0] + .09 * vol * Math.sin(aile - .6), al[1], al[2], serre, p[DS] * etire, serre) : os(r, p[DX], p[DY] + resp * .16 * (1 + vol) + porte * 1.5 * (1 - joie) + saut * 7 - pose * .8, p[DZ], p[DRX], p[DRY] + pirouette, p[DRZ] + p[ORZ] * .6 + cote * .17, serre, p[DS] * etire, serre);
		m("corps", os(d, 0, 0, 0, 0, 0, 0, 1, 1 + resp * .012, 1));
		double[] hh = os(d, 0, 12.6 + p[COU] + resp * .12 - porte * .4, .6, p[HRX] + resp * .02 + .05 * vol * Math.sin(aile - 2.1) + .12 * pose, p[HRY], p[HRZ] - cote * .14);
		double j = p[JOU] - 1;
		double[] h2 = os(hh, 0, -.4, 0, 0, 0, cal ? Math.sin(t * .55) * Math.max(0, Math.sin(t * .23)) * .20 : 0, p[JOU] * 1.08, (1 + j * .35) * 1.08, (1 + j * .2) * 1.08);
		if (grande) m("couronne", os(h2, 0, 14.2, -.6, -.10, 0, 0, 1.12));
		m("tete", h2); m("crane2", h2); m("machoire", os(h2, 0, 2, 1, p[MAQ] * .62, 0, 0));
		for (int s = -1; s <= 1; s += 2) {
			m("dent", os(h2, s * 3.3, 2.9, 8.6, 0, 0, 0, .78));
			if (p[MAQ] > .18) m("croc", os(os(h2, 0, 2, 1, p[MAQ] * .62, 0, 0), s * 2.9, .4, 7.4, 0, 0, 0, .8));
			double[] o = os(h2, s * 4.3, 7.9, 6.35, -.08, s * .40, 0, 1.12);
			double cli = Math.max(p[PAU], clin()), rx = Math.clamp(p[RX], -1, 1), ry = Math.clamp(p[RY], -1, 1);
			sans("orbite", o); sans("blanc", os(o, 0, 0, .5));
			double[] iris = os(o, -s * .45 + rx, -.35 + ry * .7, .8, 0, 0, 0, 1.06 - .2 * p[SOUF]);
			sans("iris", iris);
			if (cli < .5) { sans("eclat", os(iris, -.6, 1.2, .55, 0, 0, 0, 1.12)); sans("eclat", os(iris, .75, -1.45, .55, 0, 0, 0, .5)); }
			if (cli > .03) sans("paupiere", os(o, 0, 4.1, .75, 0, 0, 0, 1, cli, 1));
			if (cli > .9) sans("cils", joie > .5 ? os(o, 0, -.6, 2.0, 0, 0, 0, 1.15, -1.5, 1) : os(o, 0, -1.2, 2.0));      // content : les yeux font « ^ ^ »
			if (p[COL] > .3) sans("sourcil", os(o, -s * .1, 2.9 - .75 * p[COL] - cli * .6, .95, 0, 0, s * (.40 * p[COL] - .12 * (1 - p[COL]))));
			m("corne", os(h2, s * 4.6, 12.4, -1.6, -.12, 0, -s * .34, s * p[COR] * .92, p[COR] * .86, p[COR] * .92));
			m("oreille", os(h2, s * 6.9, 5.6, -1.2, 0, s * (.35 + 1.1 * borne(1 - p[COR] * 1.6)), s * (p[ORE] * .35 - .1 + Math.sin(t * 2.6 + s) * .05 - .35 * joie * Math.sin(aile - .8)), s * (.35 + .65 * borne(p[COR] * 1.25)), .4 + .6 * borne(p[COR] * 1.25), 1));
			if (p[JAM] > 0) {
				double tn = s > 0 ? p[TEN] : 0, pt = Math.max(s < 0 ? p[PAT] : 0, joie * (.45 + .5 * saut));
				double[] a = os(d, s * 5.4, 9, 2.4, -.55 * (1 - tn) - .74 * tn - 1.5 * pt + Math.sin(t * 3 + s) * .1 * (1 - tn), s * (.2 + .62 * tn), s * (.45 - .45 * tn + (1.5 + Math.sin(t * 13) * .35) * pt));
				if (tn > .5 && !partie) {
					double[] f = os(d, 14.0, 10.2 + Math.sin(t * 3) * .3, 8.2, 0, .45, -.10 + Math.sin(t * 2.2) * .03 + p[BR] * Math.sin(t * 46) * .03, grande ? 1.22 : 1);
					fuseeA(f);
					meche = app(f, 0, -5.4 - 1.6 * (1 - p[MEC] * .9), 1.6);
					fusee = app(f, 0, 2, 0);
				}
				m("bras", a);
				for (int g = -1; g <= 1; g++) m("griffe", os(a, g * 2.15, -5.9, 7.3, 0, g * .258, 0, 1.05));
			} else if (p[BA] > .05) {
				double w = s * (.62 - .06 * p[DS]), q = allure(B, borne(p[BA]));
				double[] a = os(e, Math.sin(w) * 9.4, 2.3 - 3.8 * (1 - q), Math.cos(w) * 9.4 - 2 * (1 - q), .3, w, 0, .80 + .14 * (p[DS] - .8) * 4);
				m("patte", a);
				for (int g = -1; g <= 1; g++) m("griffe", os(a, g * 2.15, -.2, 1.5, .35, g * .215, 0, 1.1));
			}
			if (p[AIL] > .02) {
				// Le bras s'écarte sous la tête, la main fait le grand geste : les pointes montent de chaque côté des cornes sans jamais les toucher (mesuré sur tout le vol, outils/dragon-contacts)
				double o1 = p[AIL], n1 = 1 - o1, v = Math.min(1.2, vol), f = coup * v + 1.05 * tenu, q = plie * v, k = Math.min(1, .42 + o1 * .6) * .85, leve = Math.max(0, -p[HRX]);
				double[] w = os(d, s * 4.2, 7.8 - 1.8 * leve, -4.9 - .6 * leve, .12, s * (.20 + .5 * n1 + f * .13), s * (-.95 - .16 * leve - .2 * n1 + f * (.39 - .15 * leve)), s * k, k, .85);
				m("aile1", w);
				m("aile2", os(w, 7, 13, 0, 0, .6 * n1 - .05 + .25 * q, .96 - .6 * n1 - .34 * q + f * .70 + Math.sin(aile - .9) * .16 * v));
			}
			if (p[JAM] > 0) {
				double[] a = os(d, s * 4.9, .8, .8, -.35 + Math.sin(t * 3 + s) * .12 + (geant() ? .8 : libre() ? p[DRX] * .7 : 0) + .24 * vol * Math.sin(aile - 2.4) - .5 * tenu - .7 * saut, s * (.25 + .25 * saut), 0);
				m("jambe", a);
				for (int g = -1; g <= 1; g++) m("griffe", os(a, g * 2.15, -6, 5.4, 0, g * .215, 0, 1.1));
			}
		}
		if (p[JAM] > 0) {
			for (int i = 0; i < 3; i++) m("pointe", os(d, 0, 13.5 - i * 4, -4.3 - i * .9, -1.25 - i * .15, 0, 0));
			double[] q = os(d, 0, 2, -5, .5 - (geant() ? .6 : libre() ? p[DRX] * .5 : 0), Math.sin(t * 2.2) * .25, 0);
			for (int i = 0; i < 5; i++) {
				m("queue" + i, q);
				m("pointe", os(q, 0, 3.4 - i * .55, -2.6, 0, 0, 0, .85 - .1 * i));
				q = os(q, 0, 0, -5.4, -.16 + .05 * Math.sin(t * 3 - i) + .11 * vol * Math.sin(aile - 1.2 - i * .7), Math.sin(t * 2.6 + 6 * remue - i * .8) * .26, 0);
			}
			m("dard", q);
		}
		bouche = app(h2, 0, 2.6, 12.6);
		double[] a = app(h2, 0, 2.6, 30);
		for (int i = 0; i < 3; i++) souffle[i] = (a[i] - bouche[i]) / 17.4 / p[DS];
	}
	private void fuseeA(double[] f) { fuseeA(liste, f); }
	private void fuseeA(List<DragonModele.Morceau> l, double[] f) {
		DragonModele.Forme a = DragonModele.forme(grande ? "fuseeOr" : "fusee"), b = DragonModele.forme(grande ? "fuseeOrT" : "fuseeT");
		if (a != null && b != null) l.add(new DragonModele.Morceau(a, b, f, false));
	}
	/** La fusée en vol, qui tourne sur elle-même. */
	void poserFusee(List<DragonModele.Morceau> l) { double[] r = os(unite(), 0, 0, 0, .15, 0, -Math.atan2(60, Math.max(200, -fuseeV))); fuseeA(l, os(r, 0, 0, 0, 0, fuseeT * 9, 0)); }

	DragonModele.Regard regard(double echelle, double oeil, double trait, boolean lointain) {
		int k = Math.max(1, coul);
		double pu = borne(.42 + p[LUM] * .75 + .08 * Math.sin(t * 5)), f = Math.max(p[LUM], p[FEU] * 1.1), vb = .85 + .15 * Math.sin(t * 31) * Math.sin(t * 17);
		return new DragonModele.Regard(echelle, oeil, trait, p[FIS], mele(0x46180A, TEINTES[k], pu), mele(fonce(TEINTES[k]), COEURS[k], pu), f > .02 ? Math.min(.95, f * .58) * vb : 0, TEINTES[k],
			p[FEU] > .05 ? souffle[0] * .8 : 0, .1, .62, mele(0x8E9CC8, 0x1B2150, Cinematique.nuit()), !lointain ? 0 : geant() ? borne((oeilGeant - 120) / 500) * .55 : borne((distance() - 2.2) / 16) * .72);
	}
	private static int mele(int a, int b, double t) { return CarteFormes.entre(a, b, t); }
	private static int fonce(int c) { return mele(0, c, .7); }

	// ------------------------------------------------------------------ flammes

	private void souffler(double dt) {
		int k = Math.max(1, coul);
		if (p[FEU] > .02 && bouche != null) {
			double s = os * (libre() ? .62 : 1), dx = souffle[0], dy = -souffle[1] + .05, l = Math.max(.8, Math.hypot(dx, dy)), sp = s * (105 + 50 * p[FEU]);
			double[] m = vers(bouche), vise = joue("fete") && meche != null && !partie ? vers(meche) : null;
			for (double i = h.nextDouble(); i < p[FEU] * dt * 150; i++) {
				if (vise != null) {                                       // il vise la mèche : la flamme s'arrête dessus
					double w = .20 + h.nextDouble() * .10, z = h.nextDouble() * .25, vx = (vise[0] - m[0]) / w * 1.12, vy = (vise[1] - m[1]) / w * 1.12;
					effets.flamme(m[0] + (vise[0] - m[0]) * z, m[1] + (vise[1] - m[1]) * z, vx + (h.nextDouble() - .5) * 50, vy + (h.nextDouble() - .5) * 50, s * .9, s * (3 + 2 * h.nextDouble()), w, k, -60, .6, 1);
					continue;
				}
				double e = (h.nextDouble() - .5) * .34, q = sp * (.75 + h.nextDouble() * .45), ux = dx / l, uy = dy / l;
				effets.flamme(m[0] + ux * h.nextDouble() * 22, m[1] + uy * h.nextDouble() * 22, (ux - uy * e) * q, (uy + ux * e) * q + e * 60, s * 1.1, s * (5 + 4 * p[FEU]) * (.7 + h.nextDouble() * .6), .34 + h.nextDouble() * .3, k, -260, 1.5, 1);
			}
			if (vise == null && h.nextDouble() < p[FEU] * dt * 70) effets.braise(m[0], m[1], dx * sp * (.7 + h.nextDouble() * .6), dy * sp - 60 - h.nextDouble() * 120, 1.5 + h.nextDouble() * 2.6, .6 + h.nextDouble() * .7, k, 160);
		}
		for (int s = -1; s <= 1; s += 2) {
			double q = s < 0 ? p[BG] : p[BD];
			if (q <= .01) continue;
			double l = 340 * Math.max(.03, plein) * q;
			for (double i = h.nextDouble(); i < dt * (40 + l * 1.25); i++) {
				double u = h.nextDouble(), z = (1 - .45 * u) * (1 + .25 * stade);
				effets.flamme(cx + s * (54 + l * u), 159 + (h.nextDouble() - .5) * 8, s * 8 + (h.nextDouble() - .5) * 26, -20 - h.nextDouble() * 50 * z, (13 + h.nextDouble() * 9) * z, (3 + h.nextDouble() * 4) * z, .34 + h.nextDouble() * .40 * z, k, -190 * z, .6, .62);
			}
			if (h.nextDouble() < dt * 7) effets.braise(cx + s * (54 + l * h.nextDouble()), 153, (h.nextDouble() - .5) * 40, -50 - h.nextDouble() * 70, 1.2 + h.nextDouble() * 1.8, .8 + h.nextDouble() * .9, k, -20);
		}
	}

	private void voler(double dt) {
		if (fuseeT < 0) return;
		fuseeT += dt;
		fuseeV -= 1500 * dt;
		fuseeX += 60 * dt;
		fuseeY += fuseeV * dt;
		if (fuseeT > 1.1) { fuseeT = -1; return; }
		for (double i = h.nextDouble(); i < dt * 160; i++) effets.flamme(fuseeX + (h.nextDouble() - .5) * 8, fuseeY + 62 + h.nextDouble() * 20, (h.nextDouble() - .5) * 60, 140, 17, 3, .5, 1, 60, 2.2, 1);
		for (double i = h.nextDouble(); i < dt * 90; i++) effets.etincelle(fuseeX, fuseeY + 64, (h.nextDouble() - .5) * 160, 100 + h.nextDouble() * 200, 1.8, .35 + h.nextDouble() * .3, 0xFFC85A, 300, 0);
	}

	// ------------------------------------------------------------------ les scènes

	/** Un bruit qui vient de là où il est à l'écran. */
	private void son(String s, double force, double hauteur) { Sons.jouer(s, force, hauteur, Math.clamp((ox - cx) / cx * .8, -1, 1)); }

	private double[] mil() { return new double[] { cx, NID_Y - NID_ECHELLE * 1.5 }; }
	private void eclats(int n, int k, double f) { double[] m = mil(); effets.eclats(m[0], m[1], n, k, f); }
	private void coquille(int n, double f) { double[] m = mil(); effets.coquille(m[0], m[1], n, f); }
	private void onde(int k, double r, double vie) { double[] m = mil(); effets.onde(m[0], m[1], k, NID_ECHELLE * r, vie); }
	private void fumee(int n) { if (bouche != null) { double[] m = vers(bouche); effets.fumee(m[0], m[1], n); } }
	private void tombe(double u) {
		p[OY] = u < .45 ? 34 * (1 - Math.pow(u / .45, 2)) : Math.abs(Math.sin((u - .45) * 8.5)) * 3 * (1 - u);
		p[OSQ] = 1 - (u > .42 ? .12 * Math.exp(-(u - .42) * 7) * Math.cos((u - .42) * 22) : -.05);
	}

	private Scene arrive() { return new Scene("arrive", .8).tic((t, dt) -> tombe(Math.min(1, t / .8))).fin(() -> { p[OY] = 0; p[OSQ] = 1; }); }

	/** 1er vote : l'œuf tremble. */
	private Scene tremble() {
		return new Scene("tremble", .95)
				.k(ORZ, c(.14, .16, O), c(.30, -.15), c(.46, .11), c(.60, -.07), c(.74, .03), c(.9, 0))
				.k(OY, c(.12, 0), c(.26, 2.4, O), c(.42, 0, I), c(.52, .8, O), c(.62, 0, I))
				.k(OSQ, c(.10, .90, O), c(.24, 1.07, O), c(.42, .92, I), c(.58, 1.03, O), c(.75, 1))
				.k(LUM, c(.3, .5, O), c(.95, .12))
				.a(.06, () -> son(Sons.CRAQUE, .45, .8))
				.a(.30, () -> son(Sons.CRAQUE, .35, 1.0))
				.a(.42, () -> { effets.coquille(cx, NID_Y + NID_ECHELLE * 11, 5, .5); son(Sons.POSE, .5, 1.1); });
	}
	/** 2e vote : il se fend. */
	private Scene fissure() {
		return new Scene("fissure", 1.25)
				.k(ORZ, c(.10, .07), c(.2, -.07), c(.32, .02), c(.5, .10), c(.58, -.10), c(.7, .03), c(.9, 0))
				.k(OSQ, c(.12, .95, O), c(.3, 1), c(.5, 1.06, O), c(.7, 1))
				.k(FIS, c(.1, p[FIS]), c(.18, .22, O), c(.48, .24), c(.58, .62, O), c(1.2, .55))
				.k(LUM, c(.1, .1), c(.18, .8, O), c(.45, .2), c(.58, 1.25, O), c(1.2, .35))
				.k(RAI, c(.5, 0), c(.6, .55, O), c(1.2, 0))
				.a(.14, () -> { coul = 1; eclats(10, 1, .7); coquille(6, .7); son(Sons.CRAQUE, .6, .9); })
				.a(.54, () -> { eclats(26, 1, 1); coquille(14, 1); onde(1, 20, .55); son(Sons.FEND, .7, 1.0); son(Sons.CRAQUE, .7, .7); });
	}
	/** 3e vote : il soulève sa coquille, vérifie que personne ne regarde, puis met le feu à la barre. */
	private Scene sortie() {
		return new Scene("sortie", 5.3)
				.k(ORZ, suite(seco(.5,.05,20), c(4.4, 0)))
				.k(FIS, c(.45, 1.05, O))
				.k(LUM, c(.3, .9, O), c(.7, .55), c(2.9, .35), c(3.35, .25), c(3.55, 1.0, O), c(4.7, .7), c(5.3, .3))
				.k(RAI, c(.35, .9, O), c(1.2, .8), c(2.0, .25), c(3, 0))
				.k(DV, c(.40, 0, L), c(.41, 1, L))
				.k(DY, c(.4, -17), c(1.75, -11.3), c(2.75, -11.3), c(2.86, -13.6, O), c(3.02, -10.9, B), c(3.32, -11.4), c(3.50, -6.6, B), c(4.75, -6.6), c(5.2, -9.2))
				.k(DS, c(.1, .74), c(3.32, .74), c(3.5, .86, B), c(5.3, .84))
				.k(DZ, c(.1, -4.2), c(3.32, -4.2), c(3.5, -.8, O), c(4.75, -.8), c(5.2, -1.6))
				.k(LY, c(.45, 0), c(.62, .7, O), c(.80, .5), c(1.75, 6.0), c(2.75, 6.0), c(2.86, 4.2, O), c(3.02, 6.5, B), c(3.32, 6.0), c(3.50, 11.8, B), c(4.75, 11.6), c(5.2, 8.6))
				.k(LRZ, c(.62, .05), c(1.75, -.07), c(2.2, .05), c(2.6, -.06), c(3.02, 0), c(3.5, .13, B), c(4.1, -.12), c(4.7, .10), c(5.2, .06))
				.k(LRX, c(.8, -.02), c(1.75, -.08), c(3.32, -.08), c(3.5, -.20, B), c(5.2, -.10))
				.k(COR, c(.5, .2), c(1.7, .22), c(3.32, .22), c(3.6, .62, B))
				.k(PAU, c(.5, 1), c(1.1, .9), c(1.7, .42), c(1.95, .42), c(2.05, .22), c(2.72, .22), c(2.80, 0, O), c(3.0, 0), c(3.1, .25), c(3.30, 0), c(3.42, .55), c(3.6, .18), c(4.7, .18), c(4.85, .7), c(5.1, 0))
				.k(RX, c(1.75, 0), c(1.92, -1, O), c(2.18, -1), c(2.32, 1, O), c(2.62, 1), c(2.74, 0, O), c(5.3, 0))
				.k(HRY, c(1.8, 0), c(2.0, -.34), c(2.2, -.34), c(2.42, .34), c(2.62, .34), c(2.78, 0), c(3.32, 0), c(3.48, -.55, O), c(3.62, -1.18, O), c(3.95, -1.18), c(4.35, 1.18), c(4.70, 1.18), c(4.95, 0))
				.k(RY, c(1.75, -.2), c(2.74, 0))
				.k(HRX, c(2.8, 0), c(3.32, 0), c(3.46, -.34, O), c(3.60, .10, I), c(4.7, .10), c(5.0, 0))
				.k(JOU, c(3.30, 1), c(3.48, 1.12, O), c(3.58, 1.02), c(4.7, 1), c(5.3, 1))
				.k(COL, c(.5, -.3), c(2.7, -.3), c(2.8, -.7, O), c(3.15, -.1), c(3.32, 1.15, O), c(4.7, 1.0), c(5.1, .05))
				.k(MAQ, c(3.32, 0), c(3.46, .15), c(3.58, 1, O), c(4.66, 1), c(4.8, 0))
				.k(SOUF, c(2.74, 0), c(2.84, 1, O), c(3.2, 0))
				.k(FEU, c(3.56, 0), c(3.66, 1, O), c(4.05, 1), c(4.12, .55), c(4.2, 1), c(4.62, 1), c(4.72, 0))
				.k(BG, c(3.72, 0), c(4.05, 1, O))
				.k(BD, c(4.26, 0), c(4.60, 1, O))
				.k(BA, c(1.15, 0), c(1.5, 1, L), c(2.76, 1), c(2.86, .3), c(3.02, 1), c(5.3, 1))
				.k(OSQ, c(.45, 1.02), c(.6, 1))
				.k(OY, c(5.3, 0))
				.a(.05, () -> { eclats(14, 1, .8); coquille(8, .8); son(Sons.FEND, .6, 1.1); })
				.a(.62, () -> { coquille(10, .6); son(Sons.CRAQUE, .7, .8); })
				.a(1.55, () -> son(Sons.CRI, .35, 1.7))
				.a(2.84, () -> son(Sons.SURPRISE, .5, 1.6))
				.a(3.30, () -> son(Sons.INSPIRE, .5, 1.6))
				.a(3.60, () -> { coul = 1; son(Sons.SOUFFLE, .7, .85); son(Sons.CRACHE, .45, 1.1); })
				.a(4.22, () -> { son(Sons.SOUFFLE, .7, .95); son(Sons.CRACHE, .45, 1.2); })
				.a(4.86, () -> { fumee(5); son(Sons.ETEINT, .25, 1.5); });
	}
	/** Votes 4 et 5, puis 7, 8 et 9 : une petite flamme, d'un côté puis de l'autre. */
	private Scene souffle(double s) {
		double y = p[DY];
		return new Scene("souffle", 1.25)
				.k(DY, c(.12, y-1.2, O), c(.30, y+1.8, B), c(.95, y+1.2), c(1.2, y))
				.k(LY, c(.12, p[LY]-1), c(.30, p[LY]+2.6, B), c(1.2, p[LY]))
				.k(HRY, c(.12, 0), c(.32, s*1.12, O), c(.88, s*1.12), c(1.15, 0))
				.k(HRX, c(.18, -.24, O), c(.34, .08, I), c(.9, .08), c(1.2, 0))
				.k(COL, c(.2, .6), c(.34, 1, O), c(.85, .9), c(1.1, .05))
				.k(JOU, c(.2, 1.12, O), c(.34, 1))
				.k(MAQ, c(.22, .1), c(.34, .9, O), c(.82, .9), c(.95, 0))
				.k(FEU, c(.32, 0), c(.40, .75, O), c(.78, .75), c(.86, 0))
				.k(LUM, c(.3, .4), c(.42, .85, O), c(1.2, .3))
				.k(PAU, c(.2, .4), c(.4, .2), c(1, .35), c(1.2, 0))
				.k(RX, c(.2, s*.8), c(1, s*.8), c(1.2, 0))
				.a(.32, () -> son(Sons.SOUFFLE, .6, 1.15))
				.a(1.0, () -> { fumee(2); son(Sons.CRI, .3, 1.8); });
	}
	/** 6e vote : la coquille éclate, il sort à moitié. */
	private Scene brise() {
		return new Scene("brise", 3.1)
				.k(ORZ, suite(seco(.62,.10,22), c(3, 0)))
				.k(OSQ, c(.55, .86), c(.68, 1.14, O), c(.95, 1, E))
				.k(FIS, c(.5, 1.4))
				.k(LUM, c(.55, 1.2), c(.68, 1.9, O), c(1.1, .5), c(1.5, .6), c(1.62, 1.2, O), c(2.7, .9), c(3.1, .35))
				.k(RAI, c(.55, 1.3), c(.75, 1, O), c(1.2, 0))
				.k(DV, c(.01, 1))
				.k(DY, c(.55, -15), c(.86, -1.6, O), c(1.2, -4.6), c(1.45, -5.4), c(1.62, -3.8, O), c(2.7, -3.8), c(3.0, -4.6))
				.k(DS, c(.6, .8), c(.9, 1, B))
				.k(DZ, c(.6, -1.5), c(.9, -1))
				.k(COR, c(.6, .62), c(.95, 1, B))
				.k(AIL, c(.66, 0), c(.98, .85, B), c(1.5, .5), c(2.7, .62), c(3.0, .30))
				.k(BAT, c(.7, .8, O), c(1.3, .1), c(3, 0))
				.k(BA, c(.6, .2), c(1.15, 1, B))
				.k(HRZ, c(.9, -.2), c(1.1, .22), c(1.28, -.14), c(1.42, 0))
				.k(HRY, c(1.42, 0), c(1.60, -1.2, O), c(1.98, -1.2), c(2.36, 1.2), c(2.66, 1.2), c(2.95, 0))
				.k(HRX, c(.7, -.3), c(1.2, 0), c(1.48, -.40, O), c(1.62, .10, I), c(2.66, .10), c(2.95, 0))
				.k(PAU, c(.6, 1), c(.9, 0), c(1.12, .9), c(1.26, 0), c(1.5, .4), c(2.7, .3), c(2.95, 0))
				.k(MAQ, c(.66, 0), c(.76, .7, O), c(1.15, .2), c(1.5, .2), c(1.62, 1.1, O), c(2.64, 1.1), c(2.8, 0))
				.k(FEU, c(1.58, 0), c(1.68, 1.5, O), c(2.60, 1.5), c(2.72, 0))
				.k(JOU, c(1.38, 1), c(1.52, 1.16, O), c(1.64, 1))
				.k(ORE, c(.7, -.4), c(1, 1, B), c(3, .6))
				.k(COL, c(.6, 0), c(1.4, 0), c(1.55, 1.15, O), c(2.66, 1.05), c(2.95, 0))
				.k(LRZ, c(.3, 0))
				.k(RX, c(3, 0))
				.a(.02, () -> son(Sons.CRAQUE, .6, .9))
				.a(.22, () -> son(Sons.CRAQUE, .7, 1.0))
				.a(.42, () -> son(Sons.FEND, .8, 1.1))
				.a(.60, () -> { p[ECL] = .001; son(Sons.ECLOT, .9, .9); son(Sons.ECLOT2, .9, 1.1); eclats(60, 2, 1.7); coquille(34, 1.7); onde(2, 38, .55); onde(1, 26, .4); })
				.a(1.0, () -> son(Sons.SURPRISE, .55, 1.4))
				.a(1.36, () -> son(Sons.INSPIRE, .55, 1.4))
				.a(1.60, () -> { coul = 2; p[BG] = p[BD] = 1; son(Sons.RUGIT, .35, 1.95); son(Sons.CRACHE, .6, .8); son(Sons.SOUFFLE, .7, .7); })
				.a(2.86, () -> { fumee(6); son(Sons.ETEINT, .3, 1.3); });
	}
	/** 10e vote : il embrase tout en violet, lâche la Clé Diamant. Puis il prend son élan, s'élance d'un grand coup d'ailes, plonge en planant vers le joueur et remonte au loin en battant des ailes. */
	private Scene envol() {
		double fin = 7.9;
		Scene s = new Scene("envol", fin + .75);
		return s
				.k(HRY, c(1.0, 0), c(1.6, -.66, O), c(2.15, -.66), c(2.75, .66), c(3.3, .66), c(3.6, 0), c(4.8, 0), c(5.15, -.40), c(5.6, -.50), c(6.1, 0))      // en plongeant, il regarde le joueur
				.k(HRX, c(.5, -.2), c(1.4, -.42, O), c(1.62, .12, I), c(3.3, .12), c(3.6, 0), c(4.0, 0), c(4.4, .20), c(4.62, .15), c(4.8, -.20), c(5.2, .10), c(5.8, -.25), c(6.5, 0))
				.k(HAU, c(4.0, 0), c(4.35, 1, O), c(4.62, 1), c(4.63, 0, L))
				.k(AIL, c(.35, .2), c(.6, 1, B), c(6, 1))
				.k(JAM, c(.36, 0, L), c(.37, 1, L))
				.k(BA, c(.4, 1), c(.7, .25, O))
				.k(MAQ, c(1.38, 0), c(1.62, 1.2, O), c(3.26, 1.2), c(3.45, .3), c(4, .5), c(4.4, .05), c(4.9, .1), c(5.15, .75, O), c(5.9, .6), c(6.4, .1))
				.k(JOU, c(1.2, 1), c(1.48, 1.20, O), c(1.62, 1))
				.k(PAU, c(1.3, 0), c(1.5, .4), c(3.3, .3), c(3.6, 0), c(4.0, 0), c(4.35, .45), c(4.62, .45), c(4.7, 0), c(5.25, 0), c(5.35, .85), c(5.7, .85), c(5.8, 0))
				.k(FEU, c(1.56, 0), c(1.70, 2.1, O), c(3.18, 2.1), c(3.32, 0))
				.k(RAI, c(.5, .8), c(1, 0))
				.k(ORE, c(1, 1))
				.k(COR, c(1, 1))
				.k(COL, c(1.2, 0), c(1.5, 1.1, O), c(3.3, 1), c(3.6, -.2), c(6, 0))
				.k(RX, c(3.6, 0))
				.k(DY, c(.35, -8), c(.62, 3, O), c(1.0, 1), c(1.45, 3.5), c(1.62, 1.5), c(3.5, 2), c(4.0, 1), c(4.4, -3.5, O), c(4.62, -3.5), c(4.8, 0, O), c(5.4, -4))
				.k(DZ, c(.4, 0), c(.8, 24, O), c(4.4, 24), c(5.4, 0))
				.k(DS, c(.35, .97), c(.8, .98, B), c(5.0, .94))
				.fil(DRX, c(1.0, -.12), c(1.4, -.32), c(1.62, .10), c(3.6, -.1), c(4.4, .26), c(4.62, .26), c(4.82, -.45), c(5.2, .42), c(5.6, -.10), c(5.85, -.55), c(6.6, -.20), c(7.9, .5))
				.fil(DRY, c(1.0, 0), c(1.60, -.62), c(2.15, -.62), c(2.75, .62), c(3.3, .62), c(3.7, 0), c(4.6, 0), c(5.1, .45), c(5.6, .70), c(6.2, 1.9), c(6.9, 2.7), c(7.9, 2.75))
				.fil(DRZ, c(4.7, 0), c(5.15, -.25), c(5.6, -.45), c(6.2, .25), c(7.9, 0))
				.k(BAT, c(.4, 0), c(.6, 1, O), c(4.4, .8), c(4.62, 1.2), c(4.95, 1.2), c(5.15, .10), c(5.5, .10), c(5.7, 1.5), c(6.8, 1.2), c(7.9, 1))
				.k(LUM, c(.4, .6), c(.6, 1.4, O), c(1.5, .7), c(1.7, 1.9, O), c(3.3, 1.2), c(4.6, .7), c(7.9, .15))
				.k(SEP, c(4.60, 0, L), c(4.61, 1, L))
				.fil(XX, c(4.6, 0), c(4.64, 0), c(4.88, 20 * 1.95), c(5.2, 90 * 1.4), c(5.52, 225 * 1.08), c(5.9, 390 * 1.55), c(6.4, 460 * 3.4), c(7.0, 370 * 9), c(7.9, 330 * 26))
				.fil(YY, c(4.6, NY * NZ), c(4.64, NY * NZ), c(4.88, -268 * 1.95), c(5.2, -165 * 1.4), c(5.52, -50 * 1.08), c(5.9, -145 * 1.55), c(6.4, -260 * 3.4), c(7.0, -288 * 9), c(7.9, -250 * 26))
				.fil(ZZ, c(4.6, NZ), c(4.64, NZ), c(4.88, 1.95), c(5.2, 1.4), c(5.52, 1.08), c(5.9, 1.55), c(6.4, 3.4), c(7.0, 9), c(7.9, 26))
				.a(.38, () -> { coquille(16, 1.4); onde(3, 30, .55); })
				.a(1.40, () -> son(Sons.INSPIRE, .6, 1.2))
				.a(1.62, () -> { coul = 3; son(Sons.RUGIT, .5, 1.75); son(Sons.CRACHE, .7, .6); son(Sons.SOUFFLE, .8, .55); })
				.a(3.45, () -> { son(Sons.GAGNE, .6, 1.3); son(Sons.TINTE, .9, 1.2); onde(3, 46, .8); eclats(46, 3, 1.5); effets.cle(cx, NID_Y + NID_ECHELLE * 12, NID_ECHELLE * 15); })
				.a(4.62, () -> elan(1.3))
				.a(5.1, () -> son(Sons.PASSE, .6, 1.2))
				.a(5.3, () -> son(Sons.CRI, .4, 1.7))
				.a(5.66, () -> elan(1.1))
				.a(fin - .05, () -> { effets.etoile(ox, oy, 60, .5); son(Sons.TINTE, .6, 2); })
				.a(fin, () -> { double g = p[BG], d = p[BD]; s.lache = true; naitre(); p[BG] = g; p[BD] = d; p[OY] = 34; stade = vus = 0; })
				.tic((t, dt) -> {
					trainee(t, 4.7, fin);
					if (t < fin) return;
					double u = borne(1 - (t - fin) / .6);
					p[BG] = Math.min(p[BG], u); p[BD] = Math.min(p[BD], u); p[LUM] = .05 + u * .1;
					tombe(Math.min(1, (t - fin) / .75));
				})
				.fin(() -> { coul = 0; p[OY] = 0; p[OSQ] = 1; p[BG] = p[BD] = 0; });
	}
	/** La série s'arrête : il bâille et se rendort. */
	private Scene rendort() {
		boolean b = p[ECL] > 0;
		return new Scene("rendort", 2.3)
				.k(MAQ, c(.25, .1), c(.55, 1), c(.95, .9), c(1.15, 0))
				.k(HRX, c(.55, -.32), c(.95, -.30), c(1.25, .16))
				.k(PAU, c(.45, 1), c(.95, 1), c(1.05, .55), c(1.35, .6), c(1.6, 1))
				.k(HRY, c(.3, 0))
				.k(RX, c(.3, 0))
				.k(DY, c(1.0, p[DY]), c(1.75, -18))
				.k(DS, c(1.0, p[DS]), c(1.7, .8))
				.k(COR, c(1.2, p[COR]), c(1.7, .35))
				.k(AIL, c(.8, 0))
				.k(LY, c(.55, p[LY]+(b ? 0 : 1.5)), c(1.05, b ? 0 : p[LY]), c(1.80, 0), c(1.9, .5, O), c(2.0, 0, I))
				.k(LRZ, c(1.8, 0))
				.k(LRX, c(1.8, 0))
				.k(FIS, c(1.6, p[FIS]), c(2.3, 0))
				.k(BG, c(.7, 0))
				.k(BD, c(.7, 0))
				.k(FEU, c(.1, 0))
				.k(LUM, c(1.5, .3), c(2.3, .05))
				.k(RAI, c(.2, 0))
				.k(BA, c(1, 1), c(1.5, 0))
				.a(.40, () -> son(Sons.CRI, .5, .75))
				.a(1.78, () -> { p[DV] = 0; coul = 0; son(Sons.POSE, .6, .9); })
				.a(2.25, () -> stade = vus = 0)
				.tic((t, dt) -> { if (b && t >= 1.05) p[ECL] = Math.max(0, 1.2 * (1 - (t - 1.05) / .75)); });
	}

	/** Coupe un morceau de la scène, pendant qu'on ne le voit pas. */
	private void sauterA(Scene s, double t) { ts = t; while (s.faits < s.moments.size() && s.moments.get(s.faits).t < t) s.faits++; }
	private static final double PAUSE = 12.45;                           // posé, la fusée dans la patte, il regarde le joueur
	/** Le vol a été passé : il a de l'avance. Il attend que le compte à rebours le rattrape : il le regarde, puis sa fusée, et trépigne de plus en plus. */
	private void patienter(double t, double dt, double depart) {
		double trop = compteReste - (depart - t);
		if (patience < 0) {
			if (t < PAUSE || t > PAUSE + .5 || trop < .15) return;
			patience = 0;
		}
		if (trop <= 0) { patience = -1; return; }
		patience += dt;
		ts = PAUSE;
		double w = patience, reste = trop, a = borne(w / .5) * borne(reste / .5), c = w % 4.2;
		double barre = a * bosse(c, .3, 1.7), fusee = a * bosse(c, 2.0, 3.3), saut = a * borne((w - 1) / 3) * Math.abs(Math.sin(w * 7.2));
		p[HRY] += .62 * barre + .85 * fusee;                              // le compte à rebours est en haut, à côté de lui ; la fusée, dans sa patte
		p[HRX] += -.42 * barre + .16 * fusee - .06 * saut;
		p[HRZ] += a * .16 * Math.sin(w * 2.1);
		p[RX] += (.9 - p[RX]) * Math.max(barre, fusee); p[RY] += ((barre > fusee ? .8 : -.6) - p[RY]) * Math.max(barre, fusee);
		p[YY] -= 15 * saut;
		p[DRZ] += a * .05 * Math.sin(w * 3.6);
		p[MAQ] = Math.max(p[MAQ], .1 + .45 * fusee);
		double cil = w % 2.7; if (cil > 2.5) p[PAU] = 1;
		if (w - dt < 1 && w >= 1 || Math.floor((w - 2.2) / 4.2) > Math.floor((w - dt - 2.2) / 4.2)) son(Sons.CRI, .35, 1.6);
	}
	private static double bosse(double x, double de, double a) { double u = borne((x - de) / .35) * borne((a - x) / .35); return u * u * (3 - 2 * u); }
	/** Combien dure le compte à rebours de cette fête, du dernier vote à la fusée. */
	static double compte(boolean g) { return g ? 16 : 16 - (8.55 - 5.35); }

	/** Des petites étincelles derrière lui, d'autant plus petites qu'il est loin. */
	private void trainee(double t, double de, double a) {
		if (t < de || t > a || h.nextDouble() > .55) return;
		double s = Math.min(1.2, 1 / distance());
		effets.etoile(ox + (h.nextDouble() - .5) * 260 * s, oy + (h.nextDouble() - .3) * 160 * s, 4 + 13 * s, .7);
	}

	/** 50 et 250 votes : il part au loin, revient droit vers l'écran, se pose à gauche avec une fusée, l'allume, et le ciel s'illumine. */
	private Scene scenefete(boolean g, boolean court) {
		double depart = 16;
		if (!court) Cinematique.commencer(g);
		else p[ECL] = Math.max(p[ECL], .001);
		patience = -1;
		partie = tete = false; grande = g; dtir = -1; tirs = 0;
		Scene s = new Scene("fete", 24.8);
		if (court) s.a(0, () -> sauterA(s, 10.1));
		if (g) s.k(FEU, c(6.75, 0), c(6.95, 1.7, O), c(8.25, 1.7), c(8.45, 0), c(13.38, 0), c(13.46, .42, O), c(13.84, .42), c(13.94, 0));   // il crache son feu violet pendant le grand tour
		else s.k(FEU, c(13.38, 0), c(13.46, .42, O), c(13.84, .42), c(13.94, 0));
		return s
				.k(DV, c(.01, 1))
				.k(DS, c(.6, .94, B), c(24.2, .94))
				.k(AIL, c(.5, 1, B), c(24.2, 1))
				.k(JAM, c(.3, 0, L), c(.31, 1, L))
				.k(BA, c(.5, .3))
				.k(COR, c(.6, 1, B))
				.k(FIS, c(.3, 1.4))
				.k(MEC, c(14.05, 0), c(15.95, 1, L))
				.k(BR, c(14.2, 0), c(15.9, 1.6, L), c(16, 0, L))
				.k(COL, c(.5, 0), c(13, 0), c(13.2, .9, O), c(13.9, .9), c(14.2, -.5), c(24.2, -.3))
				.k(PAU, c(.3, 0), c(11.7, 0), c(11.8, 1), c(11.95, 1), c(12.05, 0), c(13.3, .3), c(13.9, .25), c(14.3, 0), c(14.9, 1, O), c(15.95, 1), c(16.25, 0, O), c(17.3, 0), c(17.4, .95), c(18.1, .95), c(18.2, 0), c(19.6, 0), c(19.7, .95), c(20.4, .95), c(20.5, 0))
				.k(RX, c(11.2, -.3), c(11.5, .3), c(12.3, .3), c(12.6, 1), c(14.6, 1), c(16.4, .6), c(22.2, 0))
				.k(RY, c(11.2, 0), c(12.6, -.6), c(14.6, -.6), c(16.4, 1), c(22, 1), c(22.3, 0))
				.k(HRZ, c(11.6, 0), c(12, .2), c(12.4, 0), c(14.7, -.12), c(16.1, 0), c(18, .14), c(20, -.14), c(22, 0))
				.k(JOU, c(12.9, 1), c(13.2, 1.13, O), c(13.36, 1))
				.k(MAQ, c(.7, .4), c(1.2, .1), c(11.4, .12), c(11.8, .4), c(12.6, .1), c(13.36, .7, O), c(13.85, .7), c(14.1, 0), c(16.1, .1), c(16.5, 1.15, O), c(21.9, 1.05), c(22.3, .35), c(24, .2))
				.k(ORE, c(14.6, .4), c(14.9, -1.1, O), c(16, -1.1), c(16.4, .8, B))
				.k(LUM, c(.4, 1.2), c(.9, .5), c(1.9, .12), c(13.4, .2), c(13.5, .7, O), c(14.1, .25), c(15.9, .4), c(16, 1.2, O), c(16.6, .3))
				.k(PAT, c(22, 0), c(22.2, 1, O), c(22.75, 1), c(22.9, 0))
				.k(BG, c(.6, p[BG]), c(1.8, 0))
				.k(BD, c(.6, p[BD]), c(1.8, 0))
				.k(DY, c(.3, -13), c(.62, 0, O), c(.95, -2.5), c(1.5, -4))
				.k(DZ, c(.3, 0), c(.7, 20, O), c(1.0, 20), c(1.7, 0))
				.k(SEP, c(.95, 0, L), c(.96, 1, L))
				// il jaillit du nid vers le haut de l'écran ; suit le grand vol dans le ciel (Cinematique) ; puis il redescend devant l'écran, freine et se pose
				.fil(XX, c(.95, 0), c(1.15, 0), c(1.5, 40 * 1.7), c(1.95, 90 * 1.2), c(10.1, 420 * .6), c(10.55, -120 * .7), c(11.0, (fx - 40) * .74), c(11.7, fx), c(22.4, fx), c(22.75, fx), c(23.2, (fx + 120) * 2.2), c(23.9, (fx + 430) * 8), c(24.8, (fx + 520) * 26))
				.fil(YY, c(.95, NY * NZ), c(1.15, NY * NZ), c(1.5, (NY - 160) * 1.7), c(1.95, (NY - 660) * 1.2), c(10.1, -820 * .6), c(10.55, -260 * .7), c(11.0, (fy - 60) * .74), c(11.7, fy), c(22.4, fy), c(22.75, fy + 36), c(23.2, (fy - 380) * 2.2), c(23.9, (NY + 10) * 8), c(24.8, (NY - 20) * 26))
				.fil(ZZ, c(.95, NZ), c(1.15, NZ), c(1.5, 1.7), c(1.95, 1.2), c(10.1, .6), c(10.55, .7), c(11.0, .74), c(11.7, 1), c(22.4, 1), c(22.75, .96), c(23.2, 2.2), c(23.9, 8), c(24.8, 26))
				.fil(DRX, c(.7, .2), c(1.05, -.25), c(1.5, -.30), c(1.95, -.30), c(10.1, .60), c(10.6, .30), c(10.95, -.38), c(11.7, 0), c(22.4, 0), c(22.75, .18), c(23.1, -.35), c(23.8, .45), c(24.8, .5))
				.fil(DRY, c(1.05, 0), c(1.5, .35), c(1.95, .5), c(10.1, -.5), c(10.6, -.25), c(11.2, .30), c(11.9, .10), c(12.4, .10), c(13.0, .22), c(16.3, .22), c(16.8, .35), c(22.3, .10), c(22.8, .1), c(23.4, 2.3), c(24.0, 2.8), c(24.8, 2.8))
				.fil(DRZ, c(1.05, 0), c(1.5, -.15), c(1.95, -.25), c(10.1, .40), c(10.75, -.16), c(11.7, 0), c(22.8, 0), c(23.5, -.3), c(24.3, 0))
				.fil(BAT, c(.6, 1), c(1.1, 1.4), c(2.3, 1), c(4.2, 1), c(4.6, .12), c(5.2, .12), c(5.7, 1.2), c(8.8, 1), c(9.2, .1), c(10.1, .3), c(10.5, 1.25), c(11.2, 1.15), c(12.0, .6), c(22.4, .6), c(22.8, 1.3), c(24.8, 1))
				.k(HAU, c(.62, 0), c(.85, 1, O), c(1.05, 1), c(1.06, 0, L), c(22.35, 0), c(22.6, 1, O), c(22.74, 1), c(22.75, 0, L))
				.k(JOIE, c(16.55, 0), c(16.8, 1), c(21.75, 1), c(22.0, 0))     // les feux d'artifice : il saute de joie
				.k(TEN, c(10.0, 0, L), c(10.01, 1, L), c(16.0, 1), c(16.35, 0, O))
				.k(HRY, c(1.05, 0), c(11.4, .10), c(12.4, .05), c(12.75, .92), c(14.2, .92), c(14.7, -.62), c(15.95, -.62), c(16.4, .30, O), c(18, -.12), c(19.6, .35), c(21.2, 0), c(22.2, 0))
				.k(HRX, c(1.2, 0), c(2.2, -.75, L), c(9.9, -.75), c(10.1, -.45), c(10.9, .12), c(11.6, 0), c(12.4, .05), c(12.8, .20), c(13.15, -.22, O), c(13.36, .44, I), c(13.9, .44), c(14.7, .22), c(15.95, .25), c(16.45, -.46, O), c(21.9, -.40), c(22.3, .05))
				.a(.3, () -> { if (p[ECL] <= 0) p[ECL] = .001; eclats(40, 1, 1.6); coquille(30, 1.6); onde(1, 36, .55); son(Sons.ECLOT, .9, .9); son(Sons.ECLOT2, .9, 1.1); })
				.a(.7, () -> son(Sons.SURPRISE, .5, 1.4))
				.a(1.05, () -> { elan(1.3); son(Sons.PASSE, .45, 1.3); })
				.a(2.1, () -> Sons.epopee(g))
				.a(5.35, () -> { if (!g) sauterA(s, 8.55); })                // 50 votes : pas de grand tour, il revient tout de suite
				.a(6.7, () -> { Sons.jouer(Sons.RUGIT, .8, .95, -.6); Sons.jouer(Sons.CRACHE, .9, .5, -.6); Sons.jouer(Sons.SOUFFLE, .9, .5, -.6); })
				.a(3.0, () -> Sons.jouer(Sons.RUGIT, .55, 1.15))
				.a(4.35, () -> Sons.jouer(Sons.PASSE, 1, .65))
				.a(4.75, () -> { Sons.jouer(Sons.AILE, 1, .6); Sons.jouer(Sons.VENT, .8, .7); })
				.a(7.2, () -> Sons.jouer(Sons.CRI, .5, .9, -.7))
				.a(9.35, () -> Sons.jouer(Sons.PASSE, 1, .75))
				.a(9.95, () -> { effets.vent(cx, haut * .45, 120, 3.4); Sons.jouer(Sons.VENT, 1, .9); })
				.a(10.6, () -> { effets.vent(ox, oy, 40, 1.8); son(Sons.AILE, .8, 1.1); })
				.a(11.75, () -> son(Sons.CRI, .55, 1.4))
				.a(13.38, () -> son(Sons.SOUFFLE, .5, 1.3))
				.a(13.6, () -> { son(Sons.MECHE, .7, 1.15); if (meche != null) { double[] e = vers(meche); effets.eclats(e[0], e[1], 16, 1, .7); } })
				.a(depart, () -> {
					double[] e = fusee == null ? new double[] { ox, oy } : vers(fusee);
					partie = true;
					son(Sons.DEPART, 1, .9);
					effets.fumee(e[0], e[1] + 60, 14); effets.eclats(e[0], e[1] + 40, 30, 1, 1.2);
					fuseeX = e[0]; fuseeY = e[1]; fuseeV = -200; fuseeT = 0;
				})
				.a(16.9, () -> Sons.fanfare(g))
				.a(22.1, () -> son(Sons.CRI, .55, 1.55))
				.a(22.74, () -> elan(1.2))
				.a(22.95, () -> { effets.vent(ox, oy, 30, 1.4); son(Sons.PASSE, .6, 1.1); })
				.a(24.74, () -> { effets.etoile(ox, oy, 70, .5); son(Sons.TINTE, .6, 2); })
				.tic((t, dt) -> {
					if (!court && t > 1.95 && t < 9.9 && !Sons.muet && !Cinematique.suivie()) {      // passé, ou la caméra n'est pas partie : on arrive au moment où il se pose
						Sons.oublier();
						sauterA(s, 10.1);
						return;
					}
					patienter(t, dt, depart);
					coul = g && t < 9.5 ? 3 : 1;
					trainee(t, 1.0, 1.9); trainee(t, 10.2, 11.6); trainee(t, 22.8, 24.7);
					if (t > 13.6 && t < depart && meche != null) {
						double[] e = vers(meche);
						for (double i = h.nextDouble(); i < dt * 170; i++) { double a = h.nextDouble() * TOUR, v = 60 + h.nextDouble() * 190; effets.etincelle(e[0], e[1], Math.cos(a) * v, Math.sin(a) * v, 1.6, .16 + h.nextDouble() * .2, 0xFFC85A, 300, 0); }
						if (h.nextDouble() < dt * 25) effets.eclair(e[0], e[1], 46, .8, .12, 1);
					}
					double u = t - depart - .35;
					if (u < 0 || t > 21.6) return;
					if (g && !tete && u > 2.9) { tete = true; FeuxMonde.tete(); }
					if (dtir < 0 || u - dtir > (g ? .30 : .50)) {             // les vrais feux d'artifice, dans le monde
						if (g && u > 2.4 && u < 4.4) return;                  // un silence, pour bien voir sa tête
						dtir = u;
						FeuxMonde.tir(tirs++, g);
					}
				})
				.fin(() -> { naitre(); p[OY] = 34; stade = vus = coul = 0; partie = grande = false; meche = fusee = null; debut(arrive()); });
	}
}
