package fr.elyndra.decors;

import net.minecraft.world.level.block.Rotation;

/** Le village de Noël : la place, le grand sapin, le marché, les maisons à colombages, le château sur la colline. */
final class Village {
	/** Le sapin, au centre de la place. */
	static final int SX = 11, SZ = 42;
	private static final double PLACE = 13.6;
	/** La colline du château. */
	private static final int CHX = -3, CHZ = 103, CHH = 13;

	private final Chantier c;
	/** Les toiles du marché : on les secoue. */
	private final java.util.Set<net.minecraft.core.BlockPos> sansNeige = new java.util.HashSet<>();

	Village(Chantier c) {
		this.c = c;
	}

	record Style(String mur, String base, String poteau, String bois, String toit) {}

	private static final Style CREME = new Style("smooth_sandstone", "stone_bricks", "stripped_dark_oak_log", "dark_oak", "dark_oak");
	private static final Style BLANC = new Style("calcite", "cobblestone", "stripped_spruce_log", "spruce", "spruce");
	private static final Style BRIQUE = new Style("bricks", "stone_bricks", "dark_oak_log", "dark_oak", "dark_oak");
	private static final Style ROSE = new Style("white_terracotta", "stone_bricks", "stripped_mangrove_log", "mangrove", "mangrove");

	void construire() {
		terrain();
		place();
		chateau();
		maison(c.repere(-14, 0, 57, Rotation.NONE), CREME, 11, 11, true);
		maison(c.repere(22, 0, 61, Rotation.NONE), BRIQUE, 11, 11, true);
		maison(c.repere(28, 0, 48, Rotation.CLOCKWISE_90), BLANC, 11, 10, true);
		maison(c.repere(-17, 0, 33, Rotation.COUNTERCLOCKWISE_90), ROSE, 11, 10, true);
		maison(c.repere(-30, 0, 66, Rotation.NONE), BLANC, 9, 9, false);
		maison(c.repere(40, 0, 70, Rotation.NONE), CREME, 9, 9, false);
		sapin();
		etal(c.repere(-5, 0, 37, Rotation.COUNTERCLOCKWISE_90), true);
		etal(c.repere(-3, 0, 48, Rotation.NONE), false);
		etal(c.repere(25, 0, 34, Rotation.CLOCKWISE_90), true);
		for (int z : new int[] { 14, 22 }) {
			lampadaire(chemin(z) - 4, z);
			lampadaire(chemin(z) + 4, z);
		}
		lampadaire(-1, 31);
		lampadaire(22, 30);
		lampadaire(-3, 54);
		lampadaire(24, 55);
		feuDeCamp(-1, 27);
		guirlande(chemin(14) - 4, 4.4, 14, chemin(22) - 4, 4.4, 22, .9, .8, .2);
		guirlande(chemin(22) - 4, 4.4, 22, -1, 4.4, 31, 1, .8, .2);
		guirlande(chemin(22) + 4, 4.4, 22, 22, 4.4, 30, 1.2, .8, .2);
		c.raccorder();
		lumieresDuSapin();
		foret();
	}

	// ------------------------------------------------------------------ le terrain

	private static double lisse(double t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private static double vagues(double x, double z) {
		return Math.sin(x * .061 + 1.3) * Math.cos(z * .053 - .4) + .5 * Math.sin(x * .13 - z * .09 + 2) + .25 * Math.sin(x * .21 + z * .24);
	}

	/** Le relief : le village à plat, puis des collines tout autour, et le château sur la sienne. */
	static int relief(int x, int z) {
		double cote = lisse((Math.abs(x - 6) - 40) / 34.0), fond = lisse((z - 84) / 40.0);
		double h = Math.max(cote * 15, fond * 13) + vagues(x, z) * 3 * Math.max(cote, fond);
		double ch = Math.hypot((x - CHX) / 1.35, z - CHZ);
		h = Math.max(h, CHH - Math.max(0, ch - 17) * 1.15 + (ch > 17 ? vagues(x, z) * .8 : 0));
		if (ch <= 17) h = CHH;
		return (int) Math.round(Math.max(0, h));
	}

	private void terrain() {
		for (int x = -100; x <= 112; x++)
			for (int z = -14; z <= 160; z++) {
				int h = relief(x, z), haut = c.dessus(x, z);
				for (int y = haut; y > h; y--) if (!c.vide(x, y, z)) c.monde.setBlock(c.pos(x, y, z), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2 | 16);
				for (int y = Math.min(h, haut) - 4; y <= h; y++) c.monde.setBlock(c.pos(x, y, z), c.etat(y == h ? "snow_block" : y > h - 3 ? "dirt" : "stone"), 2 | 16);
			}
	}

	static int chemin(int z) {
		return (int) Math.round(-2 + 8 * lisse((z + 2) / 32.0));
	}

	/** 0 = neige, 1 = pavé, 2 = bordure. */
	static int pavage(int x, int z) {
		double r = Math.hypot(x - SX, z - SZ);
		if (r <= PLACE - 1) return 1;
		if (r <= PLACE) return 2;
		if (z < SZ && z > -14) {
			int d = Math.abs(x - chemin(z));
			if (d <= 1) return 1;
			if (d == 2) return 2;
		}
		if (z >= 50 && z < 57 && Math.abs(x + 9) <= 1 || z >= 49 && z <= 51 && x >= -10 && x < 0) return 1;
		if (z >= 52 && z < 61 && Math.abs(x - 27) <= 1 || z >= 51 && z <= 53 && x >= 20 && x <= 28) return 1;
		if (Math.abs(z - 43) <= 1 && x > 20 && x < 28) return 1;
		if (Math.abs(z - 38) <= 1 && x > -17 && x < 0) return 1;
		return 0;
	}

	private void place() {
		for (int x = -20; x <= 34; x++)
			for (int z = -13; z <= 62; z++) {
				int p = pavage(x, z);
				if (p == 0) continue;
				double r = Math.hypot(x - SX, z - SZ);
				String s;
				if (p == 2 || r > 8.6 && r <= 9.6) s = "polished_andesite";
				else {
					double t = c.hasard.nextDouble();
					s = t < .82 ? "stone_bricks" : t < .92 ? "cracked_stone_bricks" : "andesite";
				}
				c.met(x, 0, z, s);
			}
	}

	/** La neige, en dernier : partout où le ciel se voit, plus épaisse au bord des allées qu'on a déneigées. */
	void neiger() {
		for (int x = -100; x <= 112; x++)
			for (int z = -14; z <= 160; z++) {
				int y = c.dessus(x, z);
				if (sansNeige.contains(c.pos(x, 0, z))) continue;
				if (y > 1 || relief(x, z) > 0) {
					c.neige(x, y, z, 1);
					continue;
				}
				if (pavage(x, z) != 0) continue;
				int d = 9;
				for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (pavage(x + a, z + b) != 0) d = Math.min(d, Math.max(Math.abs(a), Math.abs(b)));
				int n = d == 1 ? 3 : 2;
				c.neige(x, 1, z, n);
			}
	}

	private void foret() {
		java.util.Random r = c.hasard;
		int n = 0;
		for (int essai = 0; essai < 9000 && n < 620; essai++) {
			int x = -98 + r.nextInt(208), z = -12 + r.nextInt(170), h = relief(x, z);
			if (h < 1 && !(Math.abs(x - 6) > 33 && z > 10)) continue;
			if (Math.hypot((x - CHX) / 1.35, z - CHZ) < 19) continue;
			if (Math.abs(x - CHX) < 12 && z > 76 && z < CHZ) continue;
			c.commande("place feature minecraft:" + (r.nextInt(5) == 0 ? "pine" : "spruce") + " " + (c.cx + x) + " " + (c.sol + h + 1) + " " + (c.cz - z));
			n++;
		}
		for (int[] p : new int[][] { { -17, 15 }, { -21, 23 }, { -24, 27 }, { 18, 14 }, { 24, 19 }, { 31, 25 }, { 36, 33 }, { -22, 50 }, { 18, 66 }, { 36, 58 } })
			c.commande("place feature minecraft:spruce " + (c.cx + p[0]) + " " + (c.sol + 1) + " " + (c.cz - p[1]));
	}

	// ------------------------------------------------------------------ le grand sapin

	private static final double[][] ETAGES = { { 7.4, 7.1, 5.9, 4.8 }, { 6.1, 5.6, 4.4, 3.4 }, { 4.7, 4.1, 3.0 }, { 3.4, 2.7, 1.8 }, { 2.2, 1.4 }, { .8, .5 } };

	private static final int[] NOMBRE = { 16, 12, 10, 8, 4 };
	private final int[] bases = new int[NOMBRE.length];

	/** Les lanternes pendues à leur chaîne, les festons de lumières, les étoiles, et la lumière qu'ils jettent sur les branches. */
	private void lumieresDuSapin() {
		for (int e = 0; e < NOMBRE.length; e++) {
			int n = NOMBRE[e], bas = bases[e];
			double rayon = ETAGES[e][1] + .72;
			for (int i = 0; i < n; i++) {
				double an = 2 * Math.PI * (i + (e % 2) * .5) / n, suivant = an + 2 * Math.PI / n;
				if (e < 4 && i % 2 == 0) {
					int[] p = bord(an, ETAGES[e][0]);
					if (c.vide(SX + p[0], bas - 1, SZ + p[1]) && c.vide(SX + p[0], bas - 2, SZ + p[1])) {
						c.met(SX + p[0], bas - 1, SZ + p[1], "iron_chain[axis=y]");
						c.met(SX + p[0], bas - 2, SZ + p[1], "lantern[hanging=true]");
					}
				}
				double r = ETAGES[e][1] + 1.6;
				int a = (int) Math.round(r * Math.cos(an)), b = (int) Math.round(r * Math.sin(an));
				for (int h = 0; h <= 2; h++) if (c.vide(SX + a, bas + h, SZ + b)) c.met(SX + a, bas + h, SZ + b, "light[level=14]");
				// un feston de lumières d'une attache à l'autre, en haut de l'étage
				double y = bas + 2.35;
				guirlande(SX + rayon * Math.cos(an), y, SZ + rayon * Math.sin(an), SX + rayon * Math.cos(suivant), y, SZ + rayon * Math.sin(suivant), .75, .62, .2);
				if (i % 2 == 1 || e == 4) etoile(SX + (rayon + .12) * Math.cos(an), y + .1, SZ + (rayon + .12) * Math.sin(an), 1.25);
			}
		}
	}

	/** Les ampoules sont réparties en quatre groupes, pour qu'elles clignotent à tour de rôle. */
	private int ampoules;

	private static String f(double v) {
		return String.format(java.util.Locale.ROOT, "%.4ff", v);
	}

	/** Un câble qui pend entre deux points, avec une ampoule tous les « pas ». Faits d'entités d'affichage du jeu. */
	private void guirlande(double x0, double y0, double z0, double x1, double y1, double z1, double creux, double pas, double taille) {
		double l = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
		int n = Math.max(2, (int) Math.round(l / pas));
		double[] avant = null;
		for (int i = 0; i <= n; i++) {
			double t = i / (double) n;
			double[] p = { x0 + (x1 - x0) * t, y0 + (y1 - y0) * t - creux * 4 * t * (1 - t), z0 + (z1 - z0) * t };
			if (avant != null) cable(avant, p);
			if (i < n || creux > 1) affiche("ochre_froglight", p[0], p[1] - taille * .6, p[2], taille, taille * 1.25, taille, null);
			avant = p;
		}
	}

	private void cable(double[] a, double[] b) {
		// dans le monde, le nord est à -z : notre z s'inverse
		double dx = b[0] - a[0], dy = b[1] - a[1], dz = -(b[2] - a[2]), l = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 1e-4) return;
		dx /= l; dy /= l; dz /= l;
		// la rotation qui amène l'axe X sur la direction du câble
		double w = 1 + dx, qx = 0, qy = -dz, qz = dy;
		if (w < 1e-5) { w = 0; qy = 1; qz = 0; }
		double k = Math.sqrt(w * w + qx * qx + qy * qy + qz * qz);
		affiche("black_concrete", (a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2, l * 1.04, .045, .045, new double[] { qx / k, qy / k, qz / k, w / k });
	}

	private void affiche(String bloc, double x, double y, double z, double tx, double ty, double tz, double[] q) {
		double[] m = { -tx / 2, -ty / 2, -tz / 2 };
		if (q != null) {
			// le centre reste au milieu après rotation
			double[] v = m.clone();
			double ux = q[0], uy = q[1], uz = q[2], s = q[3];
			double cx = uy * v[2] - uz * v[1] + s * v[0], cy = uz * v[0] - ux * v[2] + s * v[1], cz = ux * v[1] - uy * v[0] + s * v[2];
			m[0] = v[0] + 2 * (uy * cz - uz * cy);
			m[1] = v[1] + 2 * (uz * cx - ux * cz);
			m[2] = v[2] + 2 * (ux * cy - uy * cx);
		}
		boolean lumiere = !bloc.equals("black_concrete");
		c.commande("summon block_display " + c.ou(x, y + .5, z) + " {block_state:{Name:\"minecraft:" + bloc + "\"}" + (lumiere ? ",brightness:{sky:15,block:15},Tags:[\"ampoule" + ampoules++ % 4 + "\"]" : "")
			+ ",view_range:4f,transformation:{left_rotation:" + (q == null ? "[0f,0f,0f,1f]" : "[" + f(q[0]) + "," + f(q[1]) + "," + f(q[2]) + "," + f(q[3]) + "]")
			+ ",right_rotation:[0f,0f,0f,1f],translation:[" + f(m[0]) + "," + f(m[1]) + "," + f(m[2]) + "],scale:[" + f(tx) + "," + f(ty) + "," + f(tz) + "]}}");
	}

	/** Une étoile du Nether, tournée vers nous. */
	private void etoile(double x, double y, double z, double taille) {
		c.commande("summon item_display " + c.ou(x, y + .5, z) + " {item:{id:\"minecraft:nether_star\",count:1},billboard:\"center\",item_display:\"fixed\",brightness:{sky:15,block:15},view_range:4f,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:["
			+ f(taille) + "," + f(taille) + "," + f(taille) + "]}}");
	}

	private void sapin() {
		// la jardinière
		for (int a = -4; a <= 4; a++)
			for (int b = -4; b <= 4; b++) {
				double r = Math.hypot(a, b);
				if (r <= 3.2) c.met(SX + a, 1, SZ + b, "podzol");
				else if (r <= 4.3) c.met(SX + a, 1, SZ + b, "stone_bricks");
			}
		c.pave(SX, 1, SZ, SX, 20, SZ, "spruce_log[axis=y]");
		for (int[] k : new int[][] { { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 } }) c.pave(SX + k[0], 2, SZ + k[1], SX + k[0], 5, SZ + k[1], "spruce_log[axis=y]");
		int y = 4, etage = 0;
		for (double[] e : ETAGES) {
			int bas = y;
			for (double r : e) {
				for (int a = -8; a <= 8; a++)
					for (int b = -8; b <= 8; b++)
						if (Math.hypot(a, b) <= r && c.vide(SX + a, y, SZ + b)) c.met(SX + a, y, SZ + b, "spruce_leaves[persistent=true,distance=1]");
				y++;
			}
			if (etage < NOMBRE.length) {
				int n = NOMBRE[etage];
				for (int i = 0; i < n; i++) {
					// juste au-dessus du bord de l'étage, entre deux lanternes : une boule rouge, une boule dorée…
					int[] q = bord(2 * Math.PI * (i + (etage % 2) * .5 + .5) / n, e[1]);
					c.met(SX + q[0], bas + 1, SZ + q[1], i % 2 == 0 ? "red_wool" : "gold_block");
				}
				bases[etage] = bas;
			}
			etage++;
		}
		// l'étoile, face à nous
		int h = y + 2;
		c.pave(SX, y, SZ, SX, h, SZ, "spruce_leaves[persistent=true,distance=1]");
		String[] dessin = { "...o...", "...o...", "ooo#ooo", ".o###o.", "..o#o..", ".oo.oo.", ".o...o." };
		for (int l = 0; l < 7; l++)
			for (int k = 0; k < 7; k++) {
				char s = dessin[l].charAt(k);
				if (s != '.') c.met(SX + k - 3, h + 3 - l, SZ, s == '#' ? "ochre_froglight" : "shroomlight");
			}
		// les cadeaux : les vrais coffres de Noël de Minecraft
		int[][] cadeaux = { { -6, -3 }, { -5, -5 }, { -3, -6 }, { 0, -7 }, { 3, -6 }, { 5, -5 }, { 6, -3 }, { -7, 0 } };
		for (int i = 0; i < cadeaux.length; i++) c.met(SX + cadeaux[i][0], 1, SZ + cadeaux[i][1], i % 3 == 1 ? "trapped_chest[facing=south]" : "chest[facing=south]");
		c.met(SX - 1, 1, SZ - 7, "chest[facing=south,type=right]");
		c.met(SX - 2, 1, SZ - 7, "chest[facing=south,type=left]");
		c.met(SX + 4, 1, SZ - 6, "red_shulker_box");
		c.met(SX - 4, 1, SZ - 6, "green_shulker_box");
	}

	/** La case de feuilles la plus au bord dans une direction. */
	private static int[] bord(double an, double r) {
		for (double q = r + .5; q > 0; q -= .1) {
			int a = (int) Math.round(q * Math.cos(an)), b = (int) Math.round(q * Math.sin(an));
			if (Math.hypot(a, b) <= r) return new int[] { a, b };
		}
		return new int[] { 0, 0 };
	}

	// ------------------------------------------------------------------ les maisons

	private void maison(Chantier.Repere f, Style s, int w, int d, boolean etage) {
		int m = w / 2, fin = w - 1, fond = d - 1;
		String y = "[axis=y]", x = "[axis=x]", z = "[axis=z]";
		f.bloc(0, 0, 0, fin, 0, fond, s.base);
		murs(f, s, 0, fin, 0, fond, 1, 4);
		f.bloc(1, 1, 0, fin - 1, 1, 0, s.base);
		f.bloc(1, 1, fond, fin - 1, 1, fond, s.base);
		f.bloc(0, 1, 1, 0, 1, fond - 1, s.base);
		f.bloc(fin, 1, 1, fin, 1, fond - 1, s.base);
		// la porte et son encadrement
		for (int u : new int[] { m - 1, m + 1 }) f.bloc(u, 1, 0, u, 3, 0, s.poteau + y);
		f.bloc(m - 1, 4, 0, m + 1, 4, 0, s.poteau + x);
		f.met(m, 3, 0, s.mur);
		f.met(m, 1, 0, s.bois + "_door[facing=north,half=lower,hinge=left]");
		f.met(m, 2, 0, s.bois + "_door[facing=north,half=upper,hinge=left]");
		// les fenêtres du bas, volets et jardinières de houx
		int g = m - 3;
		for (int u : new int[] { g, m + 2 }) {
			fenetre(f, u, 2, 0, 2, 2);
			for (int h = 2; h <= 3; h++) {
				f.met(u - 1, h, -1, s.bois + "_trapdoor[facing=south,open=true,half=bottom]");
				f.met(u + 2, h, -1, s.bois + "_trapdoor[facing=south,open=true,half=bottom]");
			}
			f.bloc(u, 1, -1, u + 1, 1, -1, "podzol");
			f.bloc(u, 1, -2, u + 1, 1, -2, s.bois + "_trapdoor[facing=south,open=true,half=bottom]");
			f.met(u - 1, 1, -1, s.bois + "_trapdoor[facing=west,open=true,half=bottom]");
			f.met(u + 2, 1, -1, s.bois + "_trapdoor[facing=east,open=true,half=bottom]");
			f.bloc(u, 2, -1, u + 1, 2, -1, "sweet_berry_bush[age=3]");
		}
		cotes(f, 0, fin, d, 2);
		// la poutre d'étage
		ceinture(f, s, 0, fin, 0, fond, 5);
		int haut = 5, devant = 0;
		if (etage) {
			devant = -1;
			f.bloc(0, 5, -1, fin, 5, -1, s.poteau + x);
			for (int u : new int[] { 0, fin }) f.met(u, 4, -1, s.bois + "_stairs[facing=north,half=top]");
			f.met(m, 4, -1, "lantern[hanging=true]");
			murs(f, s, 0, fin, -1, fond, 6, 8);
			for (int u : new int[] { m - 2, m + 2 }) f.bloc(u, 6, -1, u, 8, -1, s.poteau + y);
			fenetre(f, m - 1, 7, -1, 3, 2);
			f.bloc(m - 1, 6, -2, m + 1, 6, -2, s.bois + "_trapdoor[facing=south,open=true,half=bottom]");
			cotes(f, 0, fin, d, 7);
			ceinture(f, s, 0, fin, -1, fond, 9);
			haut = 9;
		} else {
			f.met(m, 4, -1, s.bois + "_fence");
			f.met(m, 3, -1, "lantern[hanging=true]");
		}
		// le pignon
		for (int v : new int[] { devant, fond })
			for (int u = 1; u < fin; u++) {
				int k = Math.min(u, fin - u);
				for (int h = haut + 1; h <= haut + k; h++) f.met(u, h, v, u == m ? s.poteau + y : s.mur);
			}
		fenetre(f, m - 1, haut + 1, devant, 3, 1);
		f.met(m, haut + 2, devant, "glass_pane");
		f.met(m, haut + 2, devant + 1, "ochre_froglight");
		// le toit : une rangée de bois au bord, puis la neige bien lisse
		String bord = s.toit + "_stairs", neige = "smooth_quartz_stairs";
		for (int v = devant - 1; v <= fond + 1; v++) {
			boolean rive = v == devant - 1 || v == fond + 1;
			for (int q = 0; q <= m; q++) {
				String b = q == 0 || rive ? bord : neige;
				f.met(q - 1, haut + q, v, b + "[facing=east,half=bottom]");
				f.met(w - q, haut + q, v, b + "[facing=west,half=bottom]");
				if (rive && q < m) {
					f.met(q, haut + q, v, bord + "[facing=west,half=top]");
					f.met(fin - q, haut + q, v, bord + "[facing=east,half=top]");
				}
			}
			f.met(m, haut + m, v, s.toit + "_planks");
			f.met(m, haut + m + 1, v, rive ? s.toit + "_slab[type=bottom]" : "smooth_quartz_slab[type=bottom]");
		}
		// des lanternes sous les gouttières, la cheminée qui fume
		for (int v = 1; v < fond; v += 3) {
			f.met(-1, haut - 1, v, "lantern[hanging=true]");
			f.met(w, haut - 1, v, "lantern[hanging=true]");
		}
		int cu = fin - 2, cv = fond - 2;
		f.bloc(cu, haut, cv, cu, haut + m + 2, cv, "bricks");
		f.met(cu, haut + m + 3, cv, "campfire[lit=true,signal_fire=false]");
		f.met(cu - 1, haut + m + 3, cv, "spruce_trapdoor[facing=west,open=true]");
		f.met(cu + 1, haut + m + 3, cv, "spruce_trapdoor[facing=east,open=true]");
		f.met(cu, haut + m + 3, cv - 1, "spruce_trapdoor[facing=south,open=true]");
		f.met(cu, haut + m + 3, cv + 1, "spruce_trapdoor[facing=north,open=true]");
	}

	private void murs(Chantier.Repere f, Style s, int u0, int u1, int v0, int v1, int h0, int h1) {
		for (int h = h0; h <= h1; h++)
			for (int u = u0; u <= u1; u++)
				for (int v = v0; v <= v1; v++) {
					boolean bu = u == u0 || u == u1, bv = v == v0 || v == v1;
					if (bu && bv) f.met(u, h, v, s.poteau + "[axis=y]");
					else if (bu || bv) f.met(u, h, v, s.mur);
				}
	}

	private void ceinture(Chantier.Repere f, Style s, int u0, int u1, int v0, int v1, int h) {
		f.bloc(u0, h, v0, u1, h, v1, s.bois + "_planks");
		f.bloc(u0, h, v0, u1, h, v0, s.poteau + "[axis=x]");
		f.bloc(u0, h, v1, u1, h, v1, s.poteau + "[axis=x]");
		f.bloc(u0, h, v0 + 1, u0, h, v1 - 1, s.poteau + "[axis=z]");
		f.bloc(u1, h, v0 + 1, u1, h, v1 - 1, s.poteau + "[axis=z]");
	}

	/** Des vitres, et derrière une lumière chaude. */
	private void fenetre(Chantier.Repere f, int u, int h, int v, int l, int ht) {
		f.bloc(u, h, v, u + l - 1, h + ht - 1, v, "glass_pane");
		f.bloc(u, h, v + 1, u + l - 1, h + ht - 1, v + 1, "ochre_froglight");
	}

	private void cotes(Chantier.Repere f, int u0, int u1, int d, int h) {
		for (int v : new int[] { 2, d - 4 }) {
			f.bloc(u0, h, v, u0, h + 1, v + 1, "glass_pane");
			f.bloc(u0 + 1, h, v, u0 + 1, h + 1, v + 1, "ochre_froglight");
			f.bloc(u1, h, v, u1, h + 1, v + 1, "glass_pane");
			f.bloc(u1 - 1, h, v, u1 - 1, h + 1, v + 1, "ochre_froglight");
		}
	}

	// ------------------------------------------------------------------ le marché

	private void etal(Chantier.Repere f, boolean gourmand) {
		int l = 6;
		for (int u : new int[] { 0, l }) {
			f.bloc(u, 1, 0, u, 2, 0, "spruce_fence");
			f.bloc(u, 1, 3, u, 3, 3, "spruce_fence");
		}
		f.bloc(0, 1, 3, l, 2, 3, "spruce_planks");
		f.bloc(1, 1, 0, l - 1, 1, 0, "barrel[facing=up]");
		f.bloc(0, 1, -1, l, 1, -1, "spruce_trapdoor[facing=south,open=true,half=bottom]");
		String[] a = { "cake", "red_candle[candles=3,lit=true]", "potted_spruce_sapling", "white_candle[candles=4,lit=true]", "cake" };
		String[] b = { "potted_spruce_sapling", "lantern", "potted_poppy", "green_candle[candles=3,lit=true]", "potted_spruce_sapling" };
		for (int u = 1; u < l; u++) f.met(u, 2, 0, (gourmand ? a : b)[u - 1]);
		// l'auvent rouge et blanc, en pente douce
		for (int u = -1; u <= l + 1; u++) {
			String t = (u & 1) == 0 ? "mangrove_slab" : "smooth_quartz_slab";
			f.met(u, 3, -1, t + "[type=bottom]");
			f.met(u, 3, 0, t + "[type=top]");
			f.met(u, 4, 1, t + "[type=bottom]");
			f.met(u, 4, 2, t + "[type=bottom]");
			f.met(u, 4, 3, t + "[type=top]");
			for (int v = -1; v <= 3; v++) sansNeige.add(f.sol(u, v));
		}
		f.met(1, 3, 1, "lantern[hanging=true]");
		f.met(l - 1, 3, 1, "lantern[hanging=true]");
	}

	private void lampadaire(int x, int z) {
		c.met(x, 1, z, "stone_brick_wall");
		c.pave(x, 2, z, x, 3, z, "dark_oak_fence");
		c.met(x, 4, z, "lantern[hanging=false]");
	}

	/** Un feu, des rondins pour s'asseoir autour. */
	private void feuDeCamp(int x, int z) {
		for (int a = -2; a <= 2; a++) for (int b = -2; b <= 2; b++) if (Math.abs(a) + Math.abs(b) < 4) {
			c.met(x + a, 0, z + b, a == 0 && b == 0 ? "stone_bricks" : "cobblestone");
			sansNeige.add(c.pos(x + a, 0, z + b));
		}
		c.met(x, 1, z, "campfire[lit=true,facing=south]");
		c.pave(x - 3, 1, z - 1, x - 3, 1, z + 1, "stripped_spruce_log[axis=z]");
		c.pave(x + 3, 1, z - 1, x + 3, 1, z + 1, "stripped_spruce_log[axis=z]");
		c.pave(x - 1, 1, z + 3, x + 1, 1, z + 3, "stripped_spruce_log[axis=x]");
	}

	// ------------------------------------------------------------------ le château

	private void chateau() {
		int b = CHH, x = CHX, z = CHZ;
		boite(x - 10, b + 1, z + 2, x + 10, b + 11, z + 13);
		for (int k = -8; k <= 8; k += 4) if (k != 0) fente(x + k, b + 6, z + 2);
		tour(x - 11, z + 2, 4, 19, b);
		tour(x + 11, z + 2, 4, 19, b);
		tour(x, z + 9, 5, 29, b);
		tour(x - 18, z - 6, 3, 12, b);
		tour(x + 18, z - 6, 3, 12, b);
		boite(x - 18, b + 1, z - 7, x + 18, b + 6, z - 5);
		// la porte de la courtine, entre deux torches
		c.pave(x - 2, b + 1, z - 7, x + 2, b + 4, z - 5, "air");
		c.pave(x - 1, b + 5, z - 7, x + 1, b + 5, z - 5, "air");
		c.pave(x - 2, b + 1, z - 5, x + 2, b + 5, z - 5, "dark_oak_planks");
		for (int k : new int[] { -4, 4 }) c.met(x + k, b + 3, z - 8, "wall_torch[facing=south]");
		for (int k : new int[] { -12, -8, 8, 12 }) fente(x + k, b + 3, z - 7);
	}

	private void fente(int x, int y, int z) {
		c.pave(x, y, z, x, y + 1, z, "glass_pane");
		c.pave(x, y, z + 1, x, y + 1, z + 1, "ochre_froglight");
	}

	private void boite(int x0, int y0, int z0, int x1, int y1, int z1) {
		c.pave(x0, y0, z0, x1, y1, z1, "stone_bricks");
		c.pave(x0, y1 + 1, z0 - 1, x1, y1 + 1, z0 - 1, "stone_brick_slab[type=top]");
		for (int x = x0; x <= x1; x += 2) c.met(x, y1 + 1, z0, "stone_bricks");
	}

	private void tour(int x, int z, int r, int h, int b) {
		for (int y = 1; y <= h; y++)
			for (int a = -r - 1; a <= r + 1; a++)
				for (int d = -r - 1; d <= r + 1; d++) {
					double q = Math.hypot(a, d);
					if (q <= r + .4 + (y > h - 2 ? 1 : 0)) c.met(x + a, b + y, z + d, y == h - 2 ? "polished_andesite" : "stone_bricks");
				}
		int ht = r * 3;
		for (int y = 0; y <= ht; y++)
			for (int a = -r - 2; a <= r + 2; a++)
				for (int d = -r - 2; d <= r + 2; d++)
					if (Math.hypot(a, d) <= (r + 1.8) * (1 - y / (double) (ht + 1))) c.met(x + a, b + h + 1 + y, z + d, "deepslate_tiles");
		c.met(x, b + h + ht + 2, z, "lightning_rod[facing=up]");
		for (int y = 5; y < h - 3; y += 6) fente(x, b + y, z - r);
	}
}
