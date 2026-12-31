package fr.elyndra.test;

import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiSorts.*;

import fr.elyndra.client.ElyndraClient;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/** Les sorts des quatre Voies, un par un. « menu-voie-feu » (lumiere, ombre, nature) n'en joue qu'une ; « voies » les joue toutes, vite, sans rien juger d'autre que : ça se dessine, ça finit, rien ne plante. */
final class EssaiVoies {
	private EssaiVoies() {}
	static void seule(ClientGameTestContext c, TestSingleplayerContext m, String voie) {
		commencer(c, m, 1280, 720);
		switch (voie) { case "feu" -> feu(); case "lumiere" -> EssaiVoieLumiere.jouer(); case "ombre" -> EssaiVoieOmbre.jouer(); case "nature" -> EssaiVoieNature.jouer(); case "film" -> film(); case "coups" -> coups(); default -> throw new AssertionError(voie); }
		ElyndraClient.LOG.info("[Voie " + voie + "] " + couts());
	}
	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		commencer(c, m, 0, 0); String avant = la()[2]; camera(5.6, -57, 48, 0, 14);
		for (int el = 0; el < 4; el++) for (int quoi = 0; quoi < 18; quoi++) { vider(); int n = pose(quoi, el, 2, 8, -60, 61, quoi == 3 || quoi == 2 || quoi == 4 || quoi == 17 ? lanceur() : quoi == 5 || quoi == 6 || quoi == 11 || quoi == 16 ? cible() : -1, 1, 0, quoi == 3 ? 9 : 4, quoi == 3 ? 30 : quoi == 8 ? 4 : 1.8, 40); avancer("voies", .7, 999); finPose(n); avancer("voies", .3, 999); }
		for (int el = 0; el < 4; el++) for (int k = 0; k < 3; k++) { vider(); coup(el, k, 1.4, -58.68, 60.85, .3, "voies"); avancer("voies", .6, 999); projectile(60, el, 4 + k, 1, 1.4, -58.68, 60.85, 1, 0, 0, 1.4, 16, 1); avancer("voies", .1, 999); eteint(60, 4, -58.7, 60.5); avancer("voies", .1, 999); }
		vrai(la()[2].equals(avant), "un sort des Voies a été refusé ou a planté : " + String.join("|", la()));
		vider(); avancer("fin", .2, 999); vrai(la()[0].equals("0"), "il reste un effet : " + la()[0]);
	}

	/** La vidéo : un plan par grand sort, de nuit, puis quelques-uns de jour. */
	private static void film() {
		int id = lanceur(), ci = cible(); EssaiSorts.film = true;
		for (int h : new int[] { 13400, 6000 }) {
			heure(h); boolean nuit = h > 9000; vider();
			if (nuit) { camera(4.5, -57.6, 51.5, -4, 8); pose(3, 0, 2, .5, -60, 60.5, id, 1, 0, 9, 50, 40); plan(1.9); camera(1.5, -57.2, 50, -35, 4); pose(1, 0, 2, 10, -60, 62, -1, 0, 1, 5, 0, 50); plan(2.6); }
			camera(.5, -56, 48.5, 0, 14); pose(4, 0, 2, .5, -60, 60.5, id, 0, 1, 6, 0, 60); plan(3);
			if (nuit) { camera(4.5, -58.2, 53, 0, -3); pose(8, 1, 2, 4.5, -60, 61, -1, 0, 1, 3.6, 1, 44); plan(2.3); camera(4.5, -57.8, 51, 0, -4); pose(9, 1, 2, 4.5, -60, 60.5, -1, 0, 1, 3, 1.8, 60); plan(3); }
			camera(4, -55.5, 43, -2, 6); pose(10, 1, 2, 4.5, -60, 60.5, -1, 0, 1, 8, 0, 60); plan(3.2);
			if (nuit) { camera(5.6, -58.6, 55.6, 0, 2); projectile(900, 2, 2, 2, 1.4, -58.68, 60.85, 1, 0, -.03, 1.2, 26, 1.2); plan0(.24); dire(choc(900, 9.9, -58.7, 60.5, 1.9)); plan(1.1); camera(4, -57.4, 51.5, -28, 8); pose(12, 2, 2, 9.5, -60, 61, -1, 0, 1, 5, 0, 40); plan(2.2); }
			camera(-1.5, -57, 45.5, -7, -8); pose(8, 2, 2, .5, -60, 60.5, -1, 0, 1, 6, 40, 60); plan(3.3);
			if (nuit) { camera(1.2, -58.8, 57, -58, 3); pose(0, 3, 2, 7, -60, 61, -1, 1, 0, 3.5, 0, 45); plan(2.4); camera(4, -57.2, 51, -28, 9); pose(14, 3, 2, 10, -60, 61, -1, 0, 1, 5.5, 0, 50); pose(16, 3, 2, 10.5, -60, 60.5, ci, 0, 1, .6, 1.95, 50); plan(2.6); }
			camera(2, -56.6, 44.5, 6, 0); pose(15, 3, 2, .5, -60, 60.5, -1, 0, 1, 8, 0, 65); plan(3.6);
		}
		EssaiSorts.film = false;
	}
	/** Un clic gauche : le tir part, vole, touche. k : sa place dans l'enchaînement. */
	private static void coup(int el, int k, double x, double y, double z, double vol, String nom) { int n = 50 + el * 3 + k; double t = k == 2 ? 1.6 : 1.1; projectile(n, el, 4 + k, 1, x, y, z, 1, 0, 0, 1.4, 16, t); avancer(nom, vol, 999); dire(choc(n, x + 28 * vol, y, z, k == 2 ? 1.4 : 1)); }
	/** Le film du clic gauche et de la prise en main : chaque Voie, vue de côté puis par ses propres yeux, de nuit ; puis de côté, de jour. */
	private static void coups() {
		EssaiSorts.film = true; EssaiSorts.ips = 60; int id = lanceur();
		for (int h : new int[] { 13400, 6000 }) for (int el = 0; el < 4; el++) {
			heure(h); vider(); Captures.ordre(monde(), "tp @e[type=minecraft:husk] 7.6 -60 60.5 90 0"); camera(3.9, -59.4, 56.3, 0, 6); pose(17, el, 1, .5, -60, 60.5, id, 0, 1, 1.5, 0, 36); plan0(1.9);
			for (int k = 0; k < 3; k++) { coup(el, k, 1.4, -58.68, 60.85, .2, "v"); plan0(k == 2 ? .8 : .4); }
			if (h < 9000) continue;
			vider(); Captures.ordre(monde(), "tp @e[type=minecraft:husk] 10.5 -60 60.5 90 0"); camera(3.5, -60, 60.5, -90, 6); int moi = moi(); pose(17, el, 1, 3.5, -60, 60.5, moi, 0, 1, 1.5, 0, 36); plan0(1.9);
			for (int k = 0; k < 3; k++) { coup(el, k, 4.4, -58.68, 60.85, .2, "v"); plan0(k == 2 ? .8 : .45); }
		}
		vider(); EssaiSorts.film = false; EssaiSorts.ips = 30;
	}
	private static void plan0(double s) { avancer("v", s, 99999); }
	private static void plan(double s) { plan0(s); vider(); }

	private static void feu() {
		double ox = 1.4, oy = -58.68, oz = 60.85; int id = lanceur();
		for (int h : new int[] { 13400, 6000 }) {
			String j = h > 9000 ? "nuit" : "jour"; heure(h); vider();
			camera(4.5, -58.2, 53.5, -8, 6); pose(0, 0, 2, 7, -60, 61, -1, 1, 0, 3.5, 0, 90); avancer(j + "-mur", 2, 15); vider();
			camera(1.5, -57.2, 50, -35, 4); pose(1, 0, 2, 10, -60, 62, -1, 0, 1, 5, 0, 80); avancer(j + "-pluie", 2.4, 18); vider();
			camera(4.5, -57.6, 51.5, -4, 8); int n = pose(3, 0, 2, .5, -60, 60.5, id, 1, 0, 9, 50, 60); avancer(j + "-souffle", 1.2, 12); finPose(n); avancer(j + "-souffle", .3, 9); vider();
			camera(.5, -56, 48.5, 0, 14); pose(4, 0, 2, .5, -60, 60.5, id, 0, 1, 6, 0, 90); avancer(j + "-phenix", 3, 15); vider();
		}
		// l'élan : celui qui le fait bouge, on le déplace
		heure(13400); camera(5.5, -57.8, 52.5, 0, 6); pose(2, 0, 2, .5, -60, 60.5, id, 1, 0, 1.8, 0, 14);
		for (int i = 1; i <= 12; i++) { Captures.ordre(monde(), "tp @e[type=minecraft:evoker] " + (.5 + i * .75) + " " + (-60 + Math.sin(i / 12.0 * Math.PI) * 1.2) + " 60.5"); avancer("nuit-elan", .067, 2); } avancer("nuit-elan", 1, 10); vider(); Captures.ordre(monde(), "tp @e[type=minecraft:evoker] 0.5 -60 60.5 -90 0");
		// par ses propres yeux
		int moi = moi(); camera(.5, -60, 57.5, -90, 4); pose(3, 0, 2, .5, -60, 57.5, moi, 1, 0, 9, 50, 60); avancer("yeux-souffle", .9, 13); vider(); pose(4, 0, 2, .5, -60, 57.5, moi, 0, 1, 6, 0, 90); avancer("yeux-phenix", 1.6, 16); vider();
		pose(0, 0, 2, 5.5, -60, 57.5, -1, 1, 0, 3.5, 0, 90); avancer("yeux-mur", 1, 15); vider();
	}
	private static TestSingleplayerContext monde() { return EssaiSorts.monde(); }
}
