package fr.elyndra.client;

import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * Les flammes, les étincelles et les feux d'artifice de la fête des votes. Rien n'existe sur le serveur ni dans le monde : ce sont des images posées sur l'écran, jamais plus de {@link #max} à la fois.
 */
final class DragonEffets {
	private static final int FLAMME = 0, BRAISE = 1, ETINCELLE = 2, ECLAIR = 3, COQUILLE = 4, FUMEE = 5, ONDE = 6, ETOILE = 7, CLE = 8, VENT = 9;
	private static final int[] TEINTES = { 0x78CDFF, 0xFFAA3C, 0xFF5428, 0xB264FF }, COEURS = { 0xEBFAFF, 0xFFF6C8, 0xFFE2AA, 0xF6E2FF };
	private static final int[] CIEL = { 0xFFC454, 0xC474FF, 0x6ECDFF, 0xFF6854, 0x78FFB0, 0xFF84CE }, LUEUR = { 1, 3, 0, 2, 4, 5 }, OEUF = { 0x7C23BE, 0xB46BE6, 0x540E8A, 0xFFF0D8 };

	private static final class G { int t, c, s; double x, y, vx, vy, r, r1, vie, a, g, fr, al = 1, q, w; }

	private final List<G> tout = new ArrayList<>();
	private final Random h = new Random();
	private double temps;
	/** Combien au plus. Réglage « effets réduits » : 500. */
	int max = 2000;

	static double r3(double a) { double x = Math.sin(a * 127.1 + 11.7) * 43758.5453; return x - Math.floor(x); }

	void vider() { tout.clear(); }
	int combien() { return tout.size(); }

	private G mettre(int t, double x, double y, double vx, double vy, double r, double vie) {
		G q = new G();
		q.t = t; q.x = x; q.y = y; q.vx = vx; q.vy = vy; q.r = r; q.vie = vie;
		if (tout.size() < max) tout.add(q);
		return q;
	}
	private double z() { return h.nextDouble(); }

	void flamme(double x, double y, double vx, double vy, double r0, double r1, double vie, int k, double monte, double frein, double alpha) {
		G q = mettre(FLAMME, x, y, vx, vy, r0, vie);
		q.r1 = r1; q.c = k; q.g = monte; q.fr = frein; q.al = alpha; q.s = h.nextInt(3); q.q = z() * 6.28; q.w = (z() - .5) * 7;
	}
	void braise(double x, double y, double vx, double vy, double r, double vie, int k, double g) { G q = mettre(BRAISE, x, y, vx, vy, r, vie); q.c = k; q.g = g; }
	void etincelle(double x, double y, double vx, double vy, double r, double vie, int couleur, double g, double frein) { G q = mettre(ETINCELLE, x, y, vx, vy, r, vie); q.c = couleur; q.g = g; q.fr = frein; }
	void eclair(double x, double y, double r, double alpha, double vie, int k) { G q = mettre(ECLAIR, x, y, 0, 0, r, vie); q.al = alpha; q.c = k; }
	void etoile(double x, double y, double r, double vie) { mettre(ETOILE, x, y, 0, 14, r, vie); }
	void cle(double x, double y, double r) { mettre(CLE, x, y, 0, -14, r, 2.3); }
	void onde(double x, double y, int k, double r, double vie) { mettre(ONDE, x, y, 0, 0, r, vie).c = k; }
	void eclats(double x, double y, int n, int k, double f) { for (int i = 0; i < n; i++) { double a = z() * 6.28, v = (60 + z() * 260) * f; braise(x, y, Math.cos(a) * v, Math.sin(a) * v - 90 * f, 1.5 + z() * 3, .5 + z() * .7, k, 420); } }
	void coquille(double x, double y, int n, double f) {
		for (int i = 0; i < n; i++) {
			double a = -z() * Math.PI, v = (50 + z() * 190) * f;
			G q = mettre(COQUILLE, x + (z() - .5) * 50, y + (z() - .5) * 30, Math.cos(a) * v, Math.sin(a) * v, 2 + z() * 3.4, .7 + z() * .6);
			q.q = z() * 6; q.w = (z() - .5) * 16; q.g = 620; q.c = z() < .2 ? 0xFFE9A6 : OEUF[i % 4];
		}
	}
	void fumee(double x, double y, int n) { for (int i = 0; i < n; i++) { G q = mettre(FUMEE, x, y, (z() - .5) * 30, -22 - z() * 26, 4, .9 + z() * .5); q.r1 = 16 + z() * 12; q.s = i % 3; q.q = z() * 6; q.w = 1; } }
	/** Le souffle des ailes : de fins traits clairs qui partent en rond. */
	void vent(double x, double y, int n, double f) {
		for (int i = 0; i < n; i++) { double a = z() * 6.283, v = (260 + z() * 420) * f, d = (30 + z() * 60) * f; G q = mettre(VENT, x + Math.cos(a) * d, y + Math.sin(a) * d * .8, Math.cos(a) * v, Math.sin(a) * v * .8, 1.6 + z() * 1.6, .35 + z() * .3); q.fr = 2.2; q.c = 0xDDE6FF; }
	}

	/** Un feu d'artifice : boule, saule doré ou anneau. */
	void artifice(double x, double y, double t, int n) {
		int k = n % 6, genre = n % 5 == 3 ? 1 : n % 5 == 4 ? 2 : 0, c = genre == 1 ? CIEL[0] : CIEL[k], c2 = CIEL[(k + 2) % 6], nb = genre == 1 ? 96 : genre == 2 ? 70 : 128;
		if (max < 1000) nb = nb * 2 / 5;
		eclair(x, y, 640 * t, .7, .6, genre == 1 ? 1 : LUEUR[k]);
		etoile(x, y, 90 * t, .25);
		for (int i = 0; i < nb; i++) {
			double a = i / (double) nb * 6.283 + z() * .08, d = genre == 2 ? 1 : Math.sqrt(.12 + .88 * r3(i * 3.1 + n)), v = (genre == 1 ? 620 : 860) * t * d * (.93 + .14 * z());
			etincelle(x, y, Math.cos(a) * v, Math.sin(a) * v * (genre == 2 ? .38 : 1), (2.1 + 1.5 * z()) * Math.sqrt(t), (genre == 1 ? 2.1 : 1.35) + z() * .5, d < .55 && genre == 0 ? c2 : c, genre == 1 ? 210 : 110, genre == 1 ? 1.5 : 2.3);
		}
	}

	/** La tête du dragon en étincelles (points préparés d'avance, dragon/tete.bin). */
	void teteDansLeCiel(double x, double y, double taille) {
		try (DataInputStream f = new DataInputStream(new java.io.BufferedInputStream(Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon/tete.bin"))))) {
			double k = taille / 520;
			for (int i = f.readShort(); i > 0; i--) {
				double vx = f.readShort() / 8.0 * k, vy = f.readShort() / 8.0 * k;
				int c = f.readUnsignedByte() << 16 | f.readUnsignedByte() << 8 | f.readUnsignedByte();
				etincelle(x, y, vx, vy, f.readUnsignedByte() / 20.0 * Math.max(.8, k), 3.3 + z() * .7, c, 5, 2.6);
			}
		} catch (Exception e) { ElyndraClient.LOG.warn("La tête dans le ciel : {}", e.toString()); }
		eclair(x, y, taille * 1.3, .75, 1, 3);
		eclair(x, y, taille * .95, .35, 3.2, 3);
	}

	void avancer(double dt) {
		temps += dt;
		int j = 0;
		for (int i = 0; i < tout.size(); i++) {
			G q = tout.get(i);
			q.a += dt;
			if (q.a >= q.vie) continue;
			double f = Math.exp(-q.fr * dt);
			q.vx *= f; q.vy = q.vy * f + q.g * dt; q.x += q.vx * dt; q.y += q.vy * dt; q.q += q.w * dt;
			tout.set(j++, q);
		}
		if (j < tout.size()) tout.subList(j, tout.size()).clear();
	}

	private static double borne(double x) { return Math.clamp(x, 0, 1); }

	void dessiner(Quads d) {
		for (int i = 0, n = tout.size(); i < n; i++) {
			G q = tout.get(i);
			double u = q.a / q.vie;
			switch (q.t) {
				case FLAMME -> {
					double r = q.r + (q.r1 - q.r) * (1 - Math.pow(1 - u, 3)), al = borne(u * 12) * (1 - u * u) * q.al;
					int age = u < .16 ? 0 : u < .52 ? 1 : 2;
					Quads.Bout b = Quads.CASES[q.c * 9 + age * 3 + q.s];
					if (age > 0) d.image(b, q.x, q.y, r, r, q.q, Quads.teinte(0xFFFFFF, al * .72, false));
					d.image(b, q.x, q.y, r, r, q.q, Quads.teinte(0xFFFFFF, al * (age == 0 ? .55 : .42), true));
				}
				case BRAISE -> {
					double r = q.r * (1 - u * .5), al = 1 - u * u;
					d.image(Quads.CASES[36 + q.c], q.x, q.y, r * 2.6, r * 2.6, 0, Quads.teinte(0xFFFFFF, al * .35, true));
					d.image(Quads.PLEIN, q.x, q.y, r / 2, r / 2, 0, Quads.teinte(u < .35 ? COEURS[q.c] : TEINTES[q.c], al, true));
				}
				case ETINCELLE, VENT -> {
					double v = Math.hypot(q.vx, q.vy), k = .055 + .05 * u, l = v * k * 1.3 + q.r * 1.2, al = (1 - u * u * u) * (u > .55 && z() < .4 ? .35 : 1), a = Math.atan2(q.vy, q.vx), ex = q.r * 3.2;
					if (q.t == VENT) al = .5 * (1 - u);
					double mx = q.x - Math.cos(a) * l / 2, my = q.y - Math.sin(a) * l / 2;
					d.image(Quads.TRAIT, mx, my, l / 2 + q.r, ex, a, Quads.teinte(q.c, al, q.t == VENT ? 0 : .8));
					if (u < .22 && q.t == ETINCELLE) d.image(Quads.TRAIT, mx, my, l / 2 + q.r, ex * .6, a, Quads.teinte(0xFFFCF0, al * .7 * (1 - u / .22), true));
				}
				case ECLAIR -> { double r = q.r * (.6 + .4 * u); d.image(Quads.CASES[44 + q.c], q.x, q.y, r, r, 0, Quads.teinte(0xFFFFFF, (1 - u) * (1 - u) * q.al, true)); }
				case COQUILLE -> d.image(Quads.PLEIN, q.x, q.y, q.r, q.r * .7, q.q, Quads.teinte(q.c, 1 - u * u * u, false));
				case FUMEE -> { double r = q.r + (q.r1 - q.r) * u; d.image(Quads.CASES[41 + q.s], q.x, q.y, r, r, q.q, Quads.teinte(0xFFFFFF, (1 - u) * .5, false)); }
				case ONDE -> { double r = q.r * (1 - Math.pow(1 - u, 3)) * 1.1; d.image(Quads.ONDE, q.x, q.y, r, r * .55, 0, Quads.teinte(TEINTES[q.c], (1 - u) * .75, true)); }
				case ETOILE -> d.image(Quads.CASES[50], q.x, q.y, q.r, q.r, 0, Quads.teinte(0xFFFFFF, Math.sin(borne(u) * Math.PI), true));
				case CLE -> {
					double e = borne(u * 4), r = q.r * Math.min(1.1, 1 + 2.7 * Math.pow(e - 1, 3) + 1.7 * Math.pow(e - 1, 2)), al = borne((1 - u) * 5);
					d.image(Quads.CASES[39], q.x, q.y, r * 1.5, r * 1.5, 0, Quads.teinte(0xFFFFFF, al * .9, true));
					d.image(Quads.CLE, q.x, q.y, r / 2 * Math.cos(temps * 3.4), r / 2, 0, Quads.teinte(0xFFFFFF, al, false));
				}
				default -> {}
			}
		}
	}

	/** La lueur chaude autour de l'œuf et les rayons qui en sortent, derrière lui. */
	void lueurs(Quads d, double x, double y, double s, double lum, double rayons, double leve, int k) {
		if (lum > .02) d.image(Quads.CASES[36 + k], x, y, s * 34, s * 34, 0, Quads.teinte(0xFFFFFF, lum * .75, true));
		if (rayons <= .02) return;
		double b = y - s * (1.6 + leve * .5);
		for (int i = 0; i < 11; i++) {
			double a = -3.05 + i * .295 + Math.sin(temps * .9 + i * 2) * .09, l = s * (24 + 9 * Math.sin(temps * 2.3 + i * 1.7)) * (.5 + rayons * .5);
			d.image(Quads.RAYON, x + Math.cos(a) * l / 2, b + Math.sin(a) * l / 2, l * .16, l / 2, a - Math.PI / 2, Quads.teinte(CarteFormes.entre(TEINTES[k], COEURS[k], .5), rayons * .5, true));
		}
	}
}
