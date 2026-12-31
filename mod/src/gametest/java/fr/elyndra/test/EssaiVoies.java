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
		switch (voie) { case "feu" -> feu(); case "lumiere" -> EssaiVoieLumiere.jouer(); case "ombre" -> EssaiVoieOmbre.jouer(); case "nature" -> EssaiVoieNature.jouer(); default -> throw new AssertionError(voie); }
		ElyndraClient.LOG.info("[Voie " + voie + "] " + couts());
	}
	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		commencer(c, m, 1280, 720); camera(5.6, -57, 48, 0, 14);
		for (int el = 0; el < 4; el++) for (int quoi = 0; quoi < 17; quoi++) { vider(); int n = pose(quoi, el, 2, 8, -60, 61, quoi == 3 || quoi == 2 || quoi == 4 ? lanceur() : quoi == 5 || quoi == 6 || quoi == 11 || quoi == 16 ? cible() : -1, 1, 0, quoi == 3 ? 9 : 4, quoi == 3 ? 30 : quoi == 8 ? 4 : 1.8, 40); avancer("voies", .7, 999); finPose(n); avancer("voies", .3, 999); }
		vrai(la()[2].equals("0"), "un sort des Voies a été refusé ou a planté : " + String.join("|", la()));
		vider(); avancer("fin", .2, 999); vrai(la()[0].equals("0"), "il reste un effet : " + la()[0]);
	}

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
