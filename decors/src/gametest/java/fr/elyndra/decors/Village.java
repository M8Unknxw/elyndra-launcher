package fr.elyndra.decors;

import net.minecraft.world.level.block.Rotation;

/** Le village de Noël : la place, le grand sapin, le marché, les maisons à colombages, le château sur la colline. */
final class Village {
	/** Le sapin, au centre de la place. */
	static final int SX = 11, SZ = 42;
	private static final double PLACE = 13.6;

	private final Chantier c;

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
		maison(c.repere(3, 0, 74, Rotation.NONE), ROSE, 9, 9, false);
		maison(c.repere(-30, 0, 66, Rotation.NONE), BLANC, 9, 9, false);
		maison(c.repere(40, 0, 70, Rotation.NONE), CREME, 9, 9, false);
		sapin();
		etal(c.repere(-5, 0, 37, Rotation.COUNTERCLOCKWISE_90), true);
		etal(c.repere(-3, 0, 48, Rotation.NONE), false);
		etal(c.repere(25, 0, 34, Rotation.CLOCKWISE_90), true);
		for (int z : new int[] { 6, 15, 24 }) {
			lampadaire(chemin(z) - 4, z);
			lampadaire(chemin(z) + 4, z);
		}
		lampadaire(-1, 53);
		lampadaire(23, 53);
		c.raccorder();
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
		double ch = Math.hypot((x + 6) / 1.35, z - 116);
		h = Math.max(h, 17 - Math.max(0, ch - 17) * .55);
		if (ch < 17) h = 17;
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
				if (y > 1 || relief(x, z) > 0) {
					c.neige(x, y, z, 1);
					continue;
				}
				if (pavage(x, z) != 0) continue;
				int d = 9;
				for (int a = -3; a <= 3; a++) for (int b = -3; b <= 3; b++) if (pavage(x + a, z + b) != 0) d = Math.min(d, Math.max(Math.abs(a), Math.abs(b)));
				double creux = 2.4 + 1.3 * Math.sin(x * .19 + z * .11) + 1.1 * Math.cos(z * .23 - x * .07);
				int n = d == 1 ? 3 : d == 2 ? 4 : d == 3 ? 3 : (int) Math.round(Math.max(1, Math.min(5, creux)));
				c.neige(x, 1, z, n);
			}
	}

	private void foret() {
		java.util.Random r = c.hasard;
		int n = 0;
		for (int essai = 0; essai < 9000 && n < 620; essai++) {
			int x = -98 + r.nextInt(208), z = -12 + r.nextInt(170), h = relief(x, z);
			if (h < 1 && !(Math.abs(x - 6) > 33 && z > 10)) continue;
			if (Math.hypot((x + 6) / 1.35, z - 116) < 21) continue;
			if (Math.abs(x + 6) < 13 && z > 84 && z < 116) continue;
			c.commande("place feature minecraft:" + (r.nextInt(5) == 0 ? "pine" : "spruce") + " " + (c.cx + x) + " " + (c.sol + h + 1) + " " + (c.cz - z));
			n++;
		}
		for (int[] p : new int[][] { { -13, 16 }, { -19, 21 }, { -24, 27 }, { 18, 14 }, { 24, 19 }, { 31, 25 }, { 36, 33 }, { -22, 50 }, { 18, 66 }, { 36, 58 }, { -2, 70 } })
			c.commande("place feature minecraft:spruce " + (c.cx + p[0]) + " " + (c.sol + 1) + " " + (c.cz - p[1]));
	}

	// ------------------------------------------------------------------ le grand sapin

	private static final double[][] ETAGES = { { 7.4, 7.1, 5.9, 4.8 }, { 6.1, 5.6, 4.4, 3.4 }, { 4.7, 4.1, 3.0 }, { 3.4, 2.7, 1.8 }, { 2.2, 1.4 }, { .8, .5 } };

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
		int[] nombre = { 16, 12, 10, 8, 4 };
		for (double[] e : ETAGES) {
			int bas = y;
			for (double r : e) {
				for (int a = -8; a <= 8; a++)
					for (int b = -8; b <= 8; b++)
						if (Math.hypot(a, b) <= r && c.vide(SX + a, y, SZ + b)) c.met(SX + a, y, SZ + b, "spruce_leaves[persistent=true,distance=1]");
				y++;
			}
			if (etage < nombre.length) {
				int n = nombre[etage];
				for (int i = 0; i < n; i++) {
					double an = 2 * Math.PI * (i + (etage % 2) * .5) / n;
					// sous le bord de l'étage : une lanterne sur deux ; juste au-dessus : une boule rouge ou dorée
					int[] p = bord(an, e[0]), q = bord(an + Math.PI / n, e[1]);
					if (c.vide(SX + p[0], bas - 1, SZ + p[1])) c.met(SX + p[0], bas - 1, SZ + p[1], "lantern[hanging=true]");
					c.met(SX + q[0], bas + 1, SZ + q[1], i % 2 == 0 ? "red_wool" : "gold_block");
				}
			}
			etage++;
		}
		// l'étoile, face à nous
		int h = y + 3;
		String[] dessin = { "...o...", "...o...", "..ooo..", "ooo#ooo", "..ooo..", "...o...", "...o..." };
		for (int l = 0; l < 7; l++)
			for (int k = 0; k < 7; k++) {
				char s = dessin[l].charAt(k);
				if (s != '.') c.met(SX + k - 3, h + 3 - l, SZ, Math.abs(k - 3) + Math.abs(l - 3) <= 1 ? "ochre_froglight" : "gold_block");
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
		f.met(m, haut + 2, devant + 1, "shroomlight");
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
		f.bloc(u, h, v + 1, u + l - 1, h + ht - 1, v + 1, "shroomlight");
	}

	private void cotes(Chantier.Repere f, int u0, int u1, int d, int h) {
		for (int v : new int[] { 2, d - 4 }) {
			f.bloc(u0, h, v, u0, h + 1, v + 1, "glass_pane");
			f.bloc(u0 + 1, h, v, u0 + 1, h + 1, v + 1, "shroomlight");
			f.bloc(u1, h, v, u1, h + 1, v + 1, "glass_pane");
			f.bloc(u1 - 1, h, v, u1 - 1, h + 1, v + 1, "shroomlight");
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
		}
		f.met(1, 3, 1, "lantern[hanging=true]");
		f.met(l - 1, 3, 1, "lantern[hanging=true]");
	}

	private void lampadaire(int x, int z) {
		c.met(x, 1, z, "stone_brick_wall");
		c.pave(x, 2, z, x, 5, z, "dark_oak_fence");
		c.met(x - 1, 5, z, "dark_oak_fence");
		c.met(x + 1, 5, z, "dark_oak_fence");
		c.met(x - 1, 4, z, "lantern[hanging=true]");
		c.met(x + 1, 4, z, "lantern[hanging=true]");
	}

	// ------------------------------------------------------------------ le château

	private void chateau() {
		int b = 17, z = 112;
		// le donjon et la courtine
		boite(-16, b + 1, z + 2, 4, b + 10, z + 16);
		tour(-17, z + 2, 4, 20, b);
		tour(5, z + 2, 4, 20, b);
		tour(-6, z + 12, 5, 30, b);
		tour(-24, z - 4, 3, 13, b);
		tour(12, z - 4, 3, 13, b);
		boite(-24, b + 1, z - 5, 12, b + 6, z - 3);
		// la grande porte
		c.pave(-8, b + 1, z - 5, -4, b + 5, z - 3, "air");
		c.pave(-8, b + 1, z - 4, -4, b + 5, z - 4, "dark_oak_planks");
		c.met(-10, b + 4, z - 6, "wall_torch[facing=south]");
		c.met(-2, b + 4, z - 6, "wall_torch[facing=south]");
		for (int x = -14; x <= 2; x += 4) c.pave(x, b + 6, z + 2, x, b + 8, z + 2, "shroomlight");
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
		for (int y = 5; y < h - 3; y += 6) c.pave(x, b + y, z - r, x, b + y + 1, z - r, "shroomlight");
	}
}
