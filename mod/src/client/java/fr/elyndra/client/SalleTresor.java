package fr.elyndra.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

/**
 * La salle du Trésor d'une ville, dessinée par le calcul : une petite scène de blocs (murs, colonnes, six niches, coffres, tas d'or), un rayon par pixel, des lumières.
 * Les images des blocs sont celles du jeu, déjà chez le joueur : rien n'est copié dans le mod. Tout se passe hors du fil d'affichage, une seule fois ({@link EcranVille} garde le résultat).
 * Cette classe ne connaît pas le jeu : elle reçoit « donne-moi l'image de ce bloc » et rend des pixels.
 */
final class SalleTresor {
	private SalleTresor() {}

	/** Une image de bloc : couleurs 0xAARRGGBB, carrée ou plus haute (animée : on prend le haut). */
	record Image(int[] px, int l, int h) {}

	// ---- la caméra de la photo d'origine : fov 40 (44 en vol), 1920 sur 1080, bande de 1240 sur 352
	private static final double CX = .5, CY = -56.5, CZ = 100.3, PENCHE = Math.toRadians(4), TAN = Math.tan(Math.toRadians(20)) * 1.1, LARGE = 16 / 9.0, BANDE = 1920.0 * 352 / 1240 / 1080;
	private static final int X0 = -16, X1 = 16, Y0 = -62, Y1 = -48, Z0 = 98, Z1 = 124, NX = X1 - X0 + 1, NY = Y1 - Y0 + 1, NZ = Z1 - Z0 + 1;
	private static final int[] NICHES = { -10, -6, -2, 2, 6, 10 }, COLONNES = { -12, -8, -4, 0, 4, 8, 12 };

	private static final class Scene {
		final Function<String, Image> images;
		final List<Image> tex = new ArrayList<>();
		final List<String> noms = new ArrayList<>();
		final byte[] grille = new byte[NX * NY * NZ];                       // 0 : vide ; sinon 1 + numéro du bloc
		final List<int[]> blocs = new ArrayList<>();                       // côté, dessus
		final List<Boite> boites = new ArrayList<>();
		final List<double[]> lumieres = new ArrayList<>();                 // x, y, z, r, v, b, portée
		Scene(Function<String, Image> f) { images = f; }
		int t(String n) {
			int i = noms.indexOf(n);
			if (i >= 0) return i;
			Image m = images.apply(n);
			noms.add(n);
			tex.add(m == null || m.l < 1 || m.h < m.l || m.px.length < m.l * m.h ? new Image(new int[] { 0xFF4A4350 }, 1, 1) : m);
			return noms.size() - 1;
		}
		byte bloc(String cote, String dessus) { blocs.add(new int[] { t(cote), t(dessus) }); return (byte) blocs.size(); }
		void mettre(int x, int y, int z, int x2, int y2, int z2, byte b) { for (int k = z; k <= z2; k++) for (int j = y; j <= y2; j++) for (int i = x; i <= x2; i++) grille[((k - Z0) * NY + j - Y0) * NX + i - X0] = b; }
		byte la(int x, int y, int z) { return x < X0 || x > X1 || y < Y0 || y > Y1 || z < Z0 || z > Z1 ? 0 : grille[((z - Z0) * NY + y - Y0) * NX + x - X0]; }
	}
	/** Une boîte tournée ou non : coin, trois axes, tailles ; une image par côté (bas, haut, nord, sud, ouest, est) et son cadre en pixels. */
	private static final class Boite {
		double x, y, z, a, b, c;                                           // coin et tailles
		double[] m = { 1, 0, 0, 0, 1, 0, 0, 0, 1 };                        // colonnes : les axes
		int[] tex = new int[6];
		double[][] uv = new double[6][];
		boolean plat;                                                      // posé au sol, percé là où l'image est transparente
		double eclat;                                                      // 1 : brille tout seul
		int px0, px1, py0, py1;
		Boite(double x, double y, double z, double a, double b, double c, int t) { this.x = x; this.y = y; this.z = z; this.a = a; this.b = b; this.c = c; java.util.Arrays.fill(tex, t); double[] tout = { 0, 0, 16, 16 }; for (int i = 0; i < 6; i++) uv[i] = tout; }
		Boite cadre(int f, int t, double u0, double v0, double u1, double v1) { tex[f] = t; uv[f] = new double[] { u0, v0, u1, v1 }; return this; }
		Boite tourner(double qx, double qy, double qz, double qw) {
			double n = Math.sqrt(qx * qx + qy * qy + qz * qz + qw * qw); qx /= n; qy /= n; qz /= n; qw /= n;
			m = new double[] { 1 - 2 * (qy * qy + qz * qz), 2 * (qx * qy + qz * qw), 2 * (qx * qz - qy * qw), 2 * (qx * qy - qz * qw), 1 - 2 * (qx * qx + qz * qz), 2 * (qy * qz + qx * qw), 2 * (qx * qz + qy * qw), 2 * (qy * qz - qx * qw), 1 - 2 * (qx * qx + qy * qy) };
			return this;
		}
	}

	private static Scene batir(Function<String, Image> f) {
		Scene s = new Scene(f);
		byte sol = s.bloc("block/polished_blackstone", "block/polished_blackstone"), mur = s.bloc("block/deepslate_tiles", "block/deepslate_tiles"), brique = s.bloc("block/polished_blackstone_bricks", "block/polished_blackstone_bricks"),
			dore = s.bloc("block/gilded_blackstone", "block/gilded_blackstone"), taille = s.bloc("block/chiseled_polished_blackstone", "block/polished_blackstone"), pleurs = s.bloc("block/crying_obsidian", "block/crying_obsidian"),
			colonne = s.bloc("block/purpur_pillar", "block/purpur_pillar_top"), or = s.bloc("block/gold_block", "block/gold_block"), quartz = s.bloc("block/chiseled_quartz_block", "block/chiseled_quartz_block_top");
		s.mettre(-15, -61, 98, 15, -61, 124, sol);
		s.mettre(-15, -60, 98, -15, -49, 124, mur); s.mettre(15, -60, 98, 15, -49, 124, mur); s.mettre(-15, -49, 98, 15, -49, 124, mur); s.mettre(-14, -60, 120, 14, -50, 123, mur);
		s.mettre(-14, -56, 120, 14, -56, 120, brique); s.mettre(-14, -55, 120, 14, -55, 120, dore); s.mettre(-14, -60, 120, 14, -60, 120, taille); s.mettre(-13, -54, 119, 13, -54, 119, brique);
		int jaune = s.t("block/yellow_wool"), violet = s.t("block/purple_wool"), bt = s.t("block/polished_blackstone_bricks");
		for (int z = 99; z < 120; z++) for (int x = -2; x <= 2; x++) s.boites.add(new Boite(x, -60, z, 1, 1 / 16.0, 1, Math.abs(x) == 2 ? jaune : violet));
		for (int c : NICHES) {
			s.mettre(c - 1, -59, 120, c + 1, -57, 120, (byte) 0);
			s.mettre(c - 1, -59, 121, c + 1, -57, 121, pleurs);
			s.mettre(c, -59, 120, c, -59, 120, quartz);
			for (int k = -1; k <= 1; k += 2) {
				s.boites.add(new Boite(c + k, -56.5, 120, 1, .5, 1, bt).cadre(2, bt, 0, 0, 16, 8));
				s.boites.add(new Boite(k < 0 ? c - 1 : c + 1.5, -57, 120, .5, .5, 1, bt).cadre(2, bt, 0, 8, 8, 16));
				bougies(s, "block/purple_candle_lit", c + k, -59, 120, k < 0 ? 3 : 4);
			}
			s.lumieres.add(new double[] { c + .5, -57.2, 119.7, .84, .80, .66, 2.5 });
		}
		Random h = new Random(7);
		int bloc = s.t("block/gold_block"), brut = s.t("block/raw_gold_block");
		String[] jetes = { "item/gold_nugget", "item/gold_ingot", "item/gold_ingot", "item/emerald", "item/amethyst_shard" };
		for (int c : COLONNES) {
			s.mettre(c, -60, 119, c, -60, 119, taille); s.mettre(c, -59, 119, c, -57, 119, colonne); s.mettre(c, -56, 119, c, -56, 119, or); s.mettre(c, -55, 119, c, -55, 119, brique);
			s.lumieres.add(new double[] { c + .5, -56.6, 115.6, 1.0, .92, .78, 5.0 });
			if (c == 0) continue;
			for (int i = 0; i < 46; i++) {
				double t = .22 + h.nextDouble() * .3, r = Math.abs(h.nextGaussian()) * .8, w = h.nextDouble() * Math.PI * 2, x = c + .5 + Math.cos(w) * r * 1.15, z = 117.9 + Math.sin(w) * r * .55, y = -60 + Math.max(0, .85 - r * .75) * h.nextDouble() - .08, q = h.nextDouble() * Math.PI, k = h.nextDouble() * .5 - .25;
				s.boites.add(new Boite(x, y, z, t, t * .6, t, h.nextInt(6) == 0 ? brut : bloc).tourner(k * .5, Math.sin(q / 2), 0, Math.cos(q / 2)));
				s.boites.get(s.boites.size() - 1).eclat = .30 + .40 * ((i * 7) % 10) / 10.0;
			}
			for (int i = 0; i < 16; i++) {
				double x = c + .5 + h.nextGaussian() * 1.3, z = 116.6 + h.nextGaussian() * .7;
				Boite b = new Boite(x, -59.93 + i * .0012, z, .46, .001, .46, s.t(jetes[h.nextInt(5)])).tourner(0, Math.sin(i), 0, Math.cos(i));
				b.plat = true;
				b.eclat = .8;
				s.boites.add(b);
			}
		}
		int cf = s.t("entity/chest/normal"), pot = s.t("entity/decorated_pot/decorated_pot_side");
		for (int c : new int[] { -10, 10 }) {
			coffre(s, cf, c + 1 / 16.0, -60, 118 + 1 / 16.0, 10, 33);
			coffre(s, cf, c + 1 / 16.0, -60 + 9 / 16.0, 118 + 1 / 16.0, 5, 14);
			s.boites.add(new Boite(c + 7 / 16.0, -60 + 7 / 16.0, 118, 2 / 16.0, 4 / 16.0, 1 / 16.0, cf).cadre(2, cf, 1, 5, 3, 1).cadre(1, cf, 1, 0, 3, 1).cadre(4, cf, 0, 5, 1, 1).cadre(5, cf, 3, 5, 4, 1));
		}
		for (int c : new int[] { -6, 6 }) {
			Boite b = new Boite(c + 1 / 16.0, -60, 118 + 1 / 16.0, 14 / 16.0, 1, 14 / 16.0, pot);
			for (int i = 2; i < 6; i++) b.cadre(i, pot, 1, 0, 15, 16);
			s.boites.add(b.cadre(1, pot, 1, 1, 15, 3));
			s.boites.add(new Boite(c + 5 / 16.0, -59, 118 + 5 / 16.0, 6 / 16.0, 1 / 16.0, 6 / 16.0, pot).cadre(2, pot, 5, 10, 11, 11));
			s.boites.add(new Boite(c + 4 / 16.0, -59 + 1 / 16.0, 118 + 4 / 16.0, .5, 3 / 16.0, .5, pot).cadre(2, pot, 4, 0, 12, 3).cadre(1, pot, 4, 0, 12, 2));
		}
		for (int c : new int[] { -2, 2 }) bougies(s, "block/candle_lit", c, -60, 118, 4);
		return s;
	}
	private static void coffre(Scene s, int t, double x, double y, double z, int h, int v) {
		s.boites.add(new Boite(x, y, z, 14 / 16.0, h / 16.0, 14 / 16.0, t).cadre(2, t, 42, v + h, 56, v).cadre(3, t, 14, v + h, 28, v).cadre(4, t, 0, v + h, 14, v).cadre(5, t, 28, v + h, 42, v).cadre(1, t, 28, v - 14, 42, v).cadre(0, t, 14, v - 14, 28, v));
	}
	/** Trois ou quatre bougies allumées dans un bloc, leur flamme et leur lueur. */
	private static void bougies(Scene s, String nom, int x, int y, int z, int n) {
		int t = s.t(nom);
		double[][] o = n == 3 ? new double[][] { { 7, 3, 7 }, { 5, 5, 6 }, { 8, 6, 9 } } : new double[][] { { 6, 3, 8 }, { 9, 5, 8 }, { 5, 5, 5 }, { 8, 6, 5 } };
		for (double[] b : o) {
			Boite c = new Boite(x + b[0] / 16, y, z + b[2] / 16, 2 / 16.0, b[1] / 16, 2 / 16.0, t).cadre(1, t, 0, 6, 2, 8);
			for (int i = 2; i < 6; i++) c.cadre(i, t, 0, 8, 2, 8 + b[1]);
			c.eclat = .55;
			s.boites.add(c);
			Boite f = new Boite(x + b[0] / 16 + .035, y + b[1] / 16 + .05, z + b[2] / 16 + .035, .055, .12, .055, -1);
			f.eclat = 1;
			s.boites.add(f);
		}
		s.lumieres.add(new double[] { x + .5, y + .7, z + .3, 1.0, .66, .30, 1.3 });
	}

	/** La salle, en 0xAARRGGBB. Long (une fraction de seconde) : à appeler hors du fil d'affichage. */
	static int[] peindre(int l, int h, Function<String, Image> images) {
		Scene s = batir(images);
		int k = 2, L = l * k, H = h * k;                                    // deux rayons de large et de haut par pixel : pas d'escaliers
		double co = Math.cos(PENCHE), si = Math.sin(PENCHE);
		List<List<Boite>> rangs = new ArrayList<>();
		for (int i = 0; i <= H / 16; i++) rangs.add(new ArrayList<>());
		for (Boite b : s.boites) {                                          // où elle tombe à l'écran : on ne la cherche que là
			double x0 = 1e9, x1 = -1e9, y0 = 1e9, y1 = -1e9;
			for (int i = 0; i < 8; i++) {
				double p = (i & 1) * b.a, q = (i >> 1 & 1) * b.b, r = (i >> 2) * b.c, x = b.x + b.m[0] * p + b.m[3] * q + b.m[6] * r - CX, y = b.y + b.m[1] * p + b.m[4] * q + b.m[7] * r - CY, z = b.z + b.m[2] * p + b.m[5] * q + b.m[8] * r - CZ;
				double yy = y * co + z * si, zz = Math.max(.05, z * co - y * si), u = (1 - x / zz / (TAN * LARGE)) * L / 2, v = (1 - yy / zz / TAN / BANDE) * H / 2;   // on regarde vers le sud : l'est est à gauche
				x0 = Math.min(x0, u); x1 = Math.max(x1, u); y0 = Math.min(y0, v); y1 = Math.max(y1, v);
			}
			b.px0 = (int) Math.floor(x0) - 1; b.px1 = (int) Math.ceil(x1) + 1; b.py0 = (int) Math.floor(y0) - 1; b.py1 = (int) Math.ceil(y1) + 1;
			for (int i = Math.max(0, b.py0) / 16; i <= Math.min(H - 1, b.py1) / 16; i++) rangs.get(i).add(b);
		}
		int[] o = new int[l * h];
		double[] c = new double[3], som = new double[3];
		for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) {
			som[0] = som[1] = som[2] = 0;
			for (int j = 0; j < k; j++) for (int i = 0; i < k; i++) {
				int X = x * k + i, Y = y * k + j;
				double a = (1 - (X + .5) * 2 / L) * TAN * LARGE, b = (1 - (Y + .5) * 2 / H) * BANDE * TAN;
				rayon(s, rangs.get(Y / 16), X, Y, a, b * co - si, co + b * si, c);
				som[0] += c[0]; som[1] += c[1]; som[2] += c[2];
			}
			double xx = Math.abs(x * 2.0 / l - 1), yy = Math.abs(y * 2.0 / h - 1), v = Math.max(0, 1.12 - .42 * Math.pow(xx, 2.4) - .16 * yy * yy * yy) * 1.12 / (k * k);
			o[y * l + x] = 0xFF000000 | ton(som[0] * v * 1.06) << 16 | ton(som[1] * v) << 8 | ton(som[2] * v * 1.02);
		}
		return o;
	}
	private static int ton(double x) { return (int) Math.clamp(x * 255, 0, 255); }

	private static void rayon(Scene s, List<Boite> boites, int X, int Y, double dx, double dy, double dz, double[] o) {
		double n = 1 / Math.sqrt(dx * dx + dy * dy + dz * dz); dx *= n; dy *= n; dz *= n;
		// les blocs : de case en case
		int x = (int) Math.floor(CX), y = (int) Math.floor(CY), z = (int) Math.floor(CZ), sx = dx < 0 ? -1 : 1, sy = dy < 0 ? -1 : 1, sz = dz < 0 ? -1 : 1, face = -1;
		double ax = Math.abs(1 / dx), ay = Math.abs(1 / dy), az = Math.abs(1 / dz), tx = (dx < 0 ? CX - x : x + 1 - CX) * ax, ty = (dy < 0 ? CY - y : y + 1 - CY) * ay, tz = (dz < 0 ? CZ - z : z + 1 - CZ) * az, t = 1e9;
		byte b = 0;
		for (int i = 0; i < 90; i++) {
			double d;
			if (tx < ty && tx < tz) { x += sx; d = tx; tx += ax; face = dx < 0 ? 5 : 4; } else if (ty < tz) { y += sy; d = ty; ty += ay; face = dy < 0 ? 1 : 0; } else { z += sz; d = tz; tz += az; face = dz < 0 ? 3 : 2; }
			b = s.la(x, y, z);
			if (b != 0) { t = d; break; }
			if (z > Z1 || y < Y0 || y > Y1) break;
		}
		int couleur = 0xFF08060C;
		double nx = 0, ny = 0, nz = -1, eclat = 0, coin = 1;
		if (b != 0) {
			double px = CX + dx * t, py = CY + dy * t, pz = CZ + dz * t, u, v;
			nx = face == 4 ? -1 : face == 5 ? 1 : 0; ny = face == 0 ? -1 : face == 1 ? 1 : 0; nz = face == 2 ? -1 : face == 3 ? 1 : 0;
			if (face < 2) { u = px - x; v = pz - z; } else if (face < 4) { u = face == 2 ? x + 1 - px : px - x; v = y + 1 - py; } else { u = face == 5 ? z + 1 - pz : pz - z; v = y + 1 - py; }
			int[] q = s.blocs.get(b - 1);
			couleur = lire(s.tex.get(q[face < 2 ? 1 : 0]), u * 16, v * 16);
			if (q[0] == s.noms.indexOf("block/crying_obsidian")) eclat = .8;
			coin = coins(s, x + (int) nx, y + (int) ny, z + (int) nz, face, px, py, pz);
		}
		for (int i = 0; i < boites.size(); i++) {
			Boite q = boites.get(i);
			if (X < q.px0 || X > q.px1 || Y < q.py0 || Y > q.py1) continue;
			double ox = CX - q.x, oy = CY - q.y, oz = CZ - q.z, a = q.m[0] * ox + q.m[1] * oy + q.m[2] * oz, e = q.m[3] * ox + q.m[4] * oy + q.m[5] * oz, g = q.m[6] * ox + q.m[7] * oy + q.m[8] * oz,
				p = q.m[0] * dx + q.m[1] * dy + q.m[2] * dz, r = q.m[3] * dx + q.m[4] * dy + q.m[5] * dz, w = q.m[6] * dx + q.m[7] * dy + q.m[8] * dz;
			double x0 = -a / p, x1 = (q.a - a) / p, y0 = -e / r, y1 = (q.b - e) / r, z0 = -g / w, z1 = (q.c - g) / w, in = Math.min(x0, x1), iy = Math.min(y0, y1), iz = Math.min(z0, z1), fin = Math.min(Math.max(x0, x1), Math.min(Math.max(y0, y1), Math.max(z0, z1))), d = Math.max(in, Math.max(iy, iz));
			if (d > fin || d <= 0 || d >= t) continue;
			int f = d == in ? p > 0 ? 4 : 5 : d == iy ? r > 0 ? 0 : 1 : w > 0 ? 2 : 3;
			double lx = (a + p * d) / q.a, ly = (e + r * d) / q.b, lz = (g + w * d) / q.c, u, v;
			if (f < 2) { u = lx; v = lz; } else if (f < 4) { u = f == 2 ? 1 - lx : lx; v = 1 - ly; } else { u = f == 5 ? 1 - lz : lz; v = 1 - ly; }
			int col;
			if (q.tex[f] < 0) col = 0xFFFFE9A8;
			else { double[] j = q.uv[f]; col = lire(s.tex.get(q.tex[f]), j[0] + (j[2] - j[0]) * Math.clamp(u, 0, .9999), j[1] + (j[3] - j[1]) * Math.clamp(v, 0, .9999)); }
			if (col >>> 24 < 128) { if (q.plat) continue; col |= 0xFF000000; }
			t = d; couleur = col; eclat = q.eclat; coin = q.plat ? .95 : 1;
			int m = f < 2 ? 3 : f < 4 ? 6 : 0; double g1 = f % 2 == 0 ? -1 : 1;
			nx = q.m[m] * g1; ny = q.m[m + 1] * g1; nz = q.m[m + 2] * g1;
			if (!q.plat && ly < .5 && f > 1 && q.y < -59.5) coin *= .72 + .56 * ly;                       // le pied des choses, plus sombre
		}
		// la lumière : un fond violet sombre, puis chaque lampe, douce et sans ombre portée
		double px = CX + dx * t, py = CY + dy * t, pz = CZ + dz * t, lr = .10, lv = .085, lb = .12;
		for (double[] l : s.lumieres) {
			double ex = l[0] - px, ey = l[1] - py, ez = l[2] - pz, d2 = ex * ex + ey * ey + ez * ez, p = l[6] * l[6];
			if (d2 > p * 14) continue;
			double d = Math.sqrt(d2) + 1e-6, face2 = .45 + .55 * Math.max(0, (nx * ex + ny * ey + nz * ez) / d), f = face2 * .43 / (1 + d2 / p * 2.2) * Math.min(1, (p * 14 - d2) / (p * 6));
			lr += l[3] * f; lv += l[4] * f; lb += l[5] * f;
		}
		double ombre = (Math.abs(ny) > .7 ? ny > 0 ? 1 : .5 : Math.abs(nz) > .7 ? .86 : .66) * coin;
		lr = lr * ombre; lv = lv * ombre; lb = lb * ombre;
		lr = Math.max(lr, eclat); lv = Math.max(lv, eclat); lb = Math.max(lb, eclat);
		o[0] = (couleur >> 16 & 255) / 255.0 * Math.min(1.25, lr); o[1] = (couleur >> 8 & 255) / 255.0 * Math.min(1.25, lv); o[2] = (couleur & 255) / 255.0 * Math.min(1.25, lb);
	}

	private static int lire(Image m, double u, double v) { int k = m.h >= m.l * 2 && m.h % m.l == 0 || m.l < 16 ? m.l : 0, l = m.l, h = k > 0 ? k : m.h; double e = l >= 16 && l < 64 ? l / 16.0 : l >= 64 ? l / 64.0 : l / 16.0; int x = Math.clamp((int) (u * e), 0, l - 1), y = Math.clamp((int) (v * e), 0, h - 1); return m.px[y * l + x]; }

	/** L'ombre douce des coins, comme dans le jeu : les blocs voisins de la face assombrissent ses bords. */
	private static double coins(Scene s, int x, int y, int z, int face, double px, double py, double pz) {
		int[] a = face < 2 ? new int[] { 1, 0, 0 } : face < 4 ? new int[] { 1, 0, 0 } : new int[] { 0, 0, 1 }, b = face < 2 ? new int[] { 0, 0, 1 } : new int[] { 0, 1, 0 };
		double u = face < 4 ? px - Math.floor(px) : pz - Math.floor(pz), v = face < 2 ? pz - Math.floor(pz) : py - Math.floor(py), r = 0;
		for (int i = 0; i < 4; i++) {
			int p = i % 2 * 2 - 1, q = i / 2 * 2 - 1;
			boolean c1 = s.la(x + a[0] * p, y + a[1] * p, z + a[2] * p) != 0, c2 = s.la(x + b[0] * q, y + b[1] * q, z + b[2] * q) != 0, c3 = s.la(x + a[0] * p + b[0] * q, y + a[1] * p + b[1] * q, z + a[2] * p + b[2] * q) != 0;
			double o = c1 && c2 ? .34 : 1 - .22 * ((c1 ? 1 : 0) + (c2 ? 1 : 0) + (c3 ? 1 : 0));
			r += o * (p < 0 ? 1 - u : u) * (q < 0 ? 1 - v : v);
		}
		return r;
	}
}
