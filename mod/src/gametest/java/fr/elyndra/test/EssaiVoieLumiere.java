package fr.elyndra.test;

import static fr.elyndra.test.EssaiSorts.*;

import fr.elyndra.client.ElyndraClient;

/** Les images de la Voie, pour juger. */
final class EssaiVoieLumiere {
	private EssaiVoieLumiere() {}
	private static void note(String n) { ElyndraClient.LOG.info("[Voie lumiere] " + n + " : " + couts()); }
	static void jouer() {
		int id = lanceur(), ci = cible();
		for (int h : new int[] { 13400, 6000 }) {
			String j = h > 9000 ? "nuit" : "jour"; heure(h); vider(); couts();
			camera(.5, -59.2, 55.6, 0, 2); pose(5, 1, 2, .5, -60, 60.5, id, 0, 1, .6, 1.95, 26); avancer(j + "-soin", 1.2, 9); note("soin"); vider();
			pose(5, 1, 2, .5, -60, 60.5, id, 0, 1, .6, 1.95, 14); avancer(j + "-petit", .4, 12); vider();
			pose(6, 1, 2, .5, -60, 60.5, id, 0, 1, .6, 1.95, 60); avancer(j + "-bouclier", .8, 8); avancer(j + "-bouclier", 1.6, 24); note("bouclier"); avancer(j + "-bouclier", .9, 24); vider();
			camera(4, -56.5, 48, -5, 12); pose(7, 1, 2, 4.5, -60, 60.5, -1, 0, 1, 7, 0, 40); avancer(j + "-nova", 2.4, 12); note("nova"); vider();
			camera(4.5, -58.2, 53.5, 0, 0); pose(8, 1, 2, 4.5, -60, 61, -1, 0, 1, 3.6, 1, 44); avancer(j + "-appel", 2.6, 13); note("appel"); vider();
			pose(8, 1, 1, 10.5, -60, 60.5, ci, 0, 1, .9, 1, 36); avancer(j + "-appelpetit", .7, 10); vider();
			camera(4.5, -57.8, 51, 0, -4); pose(9, 1, 2, 4.5, -60, 60.5, -1, 0, 1, 3, 1.8, 70); avancer(j + "-resurrection", 1.5, 9); avancer(j + "-resurrection", 2.8, 21); note("resurrection"); vider();
			camera(4, -55.5, 43, -2, 6); pose(10, 1, 2, 4.5, -60, 60.5, -1, 0, 1, 8, 0, 100); avancer(j + "-sanctuaire", 2.4, 14); avancer(j + "-sanctuaire", 2, 30); note("sanctuaire");
			camera(1, -59.6, 57, -50, -8); avancer(j + "-dedans", .3, 9); vider();
			camera(5.6, -58.9, 53.6, 0, 4); lien(0, 1, 2, 1.4, -58.7, 60.8, 10.5, -58.9, 60.5, ci); avancer(j + "-don", .9, 7); note("don"); vider(); lien(1, 1, 2, 1.4, -58.7, 60.8, 10.5, -58.9, 60.5, ci); avancer(j + "-frappe", .5, 4); note("frappe"); vider();
		}
		// par ses propres yeux
		heure(13400); int moi = moi(); Captures.ordre(monde(), "effect give @a minecraft:absorption 60 4 true"); camera(.5, -60, 57.5, -73, 4);
		pose(5, 1, 2, .5, -60, 57.5, moi, 0, 1, .6, 1.8, 26); avancer("yeux-soin", .8, 12); vider(); pose(6, 1, 2, .5, -60, 57.5, moi, 0, 1, .6, 1.8, 80); avancer("yeux-bouclier", 1.8, 18); vider();
		pose(9, 1, 2, .5, -60, 57.5, moi, 0, 1, 2.7, 1.8, 60); avancer("yeux-resurrection", 1.6, 16); vider(); pose(7, 1, 2, .5, -60, 57.5, -1, 0, 1, 7, 0, 40); avancer("yeux-nova", 1, 10); vider();
		lien(0, 1, 2, 1.1, -58.7, 58, 10.5, -58.9, 60.5, ci); avancer("yeux-don", .8, 8); vider(); lien(1, 1, 2, 1.1, -58.7, 58, 10.5, -58.9, 60.5, ci); avancer("yeux-frappe", .3, 3); vider();
	}
}
