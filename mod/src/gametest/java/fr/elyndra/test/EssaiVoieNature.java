package fr.elyndra.test;

import static fr.elyndra.test.EssaiSorts.*;

/** Les images de la Voie de la Nature, pour juger. */
final class EssaiVoieNature {
	private EssaiVoieNature() {}
	private static void bouge(double x, double y) { Captures.ordre(monde(), "tp @e[type=minecraft:evoker] " + x + " " + y + " 60.5 -90 0"); }
	private static void note(String quoi) { System.out.println("[Voie nature] " + quoi + " : " + couts()); }
	static void jouer() {
		double ox = 1.4, oy = -58.68, oz = 60.85;
		for (int h : new int[] { 13400, 6000 }) {
			String j = h > 9000 ? "nuit" : "jour"; heure(h); vider(); int id = lanceur(), ci = cible();
			camera(5.5, -58.6, 55, 0, 3); dire(charge(id, 3, 0, 2, 12, 0)); avancer(j + "-epine", .5, 15); dire(fin(id, 1)); projectile(70, 3, 3, 2, ox, oy, oz, 1, 0, -.03, 1.2, 26, 1.1); avancer(j + "-epine", .24, 3); dire(choc(70, 9.9, -58.7, 60.5, 1.3)); lien(2, 3, 2, 10.5, -58.8, 60.5, .5, -58.8, 60.5, id); avancer(j + "-epine", .9, 5); vider();
			camera(1.2, -58.8, 57, -58, 3); pose(0, 3, 2, 7, -60, 61, -1, 1, 0, 3.5, 0, 70); avancer(j + "-haie", .4, 6); avancer(j + "-haie", 1.4, 21); note("haie"); vider();
			camera(.5, -56.8, 50, 0, 14); pose(13, 3, 2, .5, -60, 60.5, -1, 0, 1, 5, 0, 60); avancer(j + "-seve", 2.6, 26); note("sève"); vider();
			camera(4, -57.2, 51, -28, 9); pose(14, 3, 2, 10, -60, 61, -1, 0, 1, 5.5, 0, 50); pose(16, 3, 2, 10.5, -60, 60.5, ci, 0, 1, .6, 1.95, 60); avancer(j + "-etreinte", .3, 5); note("étreinte, départ"); avancer(j + "-etreinte", 1.2, 18); note("étreinte"); vider();
			camera(2, -56.6, 44.5, 6, 0); pose(15, 3, 2, .5, -60, 60.5, -1, 0, 1, 8, 0, 130); couts(); avancer(j + "-eveil", 1.2, 12); avancer(j + "-eveil", 2.4, 36); note("éveil"); vider();
			camera(2.2, -58.8, 56.8, 22, 4); pose(5, 3, 2, .5, -60, 60.5, id, 0, 1, .6, 1.95, 26); avancer(j + "-soin", 1.1, 11); vider();
			camera(5, -57.6, 50.5, 0, 5); pose(8, 3, 2, .5, -60, 60.5, -1, 0, 1, 3.6, 2, 44); pose(8, 3, 1, 10.5, -60, 60.5, ci, 0, 1, 1.3, 1, 36); avancer(j + "-appel", 1.3, 39); note("appel"); avancer(j + "-appel", .3, 9); vider();
		}
		heure(13400); int id = lanceur(), ci = cible();
		camera(10.5, -58.8, 57, 0, 5); pose(16, 3, 2, 10.5, -60, 60.5, ci, 0, 1, .6, 1.95, 60); avancer("nuit-racines", 1.2, 18); vider();
		camera(5.5, -57.8, 52.5, 0, 6); pose(2, 3, 2, .5, -60, 60.5, id, 1, 0, 1.8, 0, 14);
		for (int i = 1; i <= 12; i++) { bouge(.5 + i * .75, -60 + Math.sin(i / 12.0 * Math.PI) * 1.2); avancer("nuit-bond", .067, 2); }
		avancer("nuit-bond", 1.2, 12); vider(); bouge(.5, -60);
		int moi = moi(); double z = 57.5; Captures.ordre(monde(), "tp @e[type=minecraft:evoker] .5 -60 60.5 -90 0"); camera(.5, -60, z, -90, 4);
		pose(15, 3, 2, .5, -60, z, -1, 0, 1, 8, 0, 130); avancer("yeux-eveil", 2, 30); vider(); pose(13, 3, 2, .5, -60, z, -1, 0, 1, 5, 0, 60); avancer("yeux-seve", 1.2, 18); vider();
		pose(5, 3, 2, .5, -60, z, moi, 0, 1, .6, 1.8, 26); avancer("yeux-soin", .8, 12); vider(); pose(8, 3, 2, .5, -60, z, -1, 0, 1, 3.6, 2, 44); avancer("yeux-appel", 1, 15); vider();
		heure(6000); pose(15, 3, 2, .5, -60, z, -1, 0, 1, 8, 0, 130); avancer("yeux-jour-eveil", 2, 60); vider();
	}
}
