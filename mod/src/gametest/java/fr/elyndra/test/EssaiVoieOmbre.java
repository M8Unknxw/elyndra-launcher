package fr.elyndra.test;

import static fr.elyndra.test.EssaiSorts.*;

/** Les images de la Voie de l'Ombre, pour juger : de nuit, de jour, puis par les yeux du lanceur. */
final class EssaiVoieOmbre {
	private EssaiVoieOmbre() {}
	static void jouer() {
		int id = lanceur(), proie = cible(), n = 0;
		for (int h : new int[] { 13400, 6000 }) {
			String j = h > 9000 ? "nuit" : "jour"; heure(h);
			for (int st = 0; st < 3; st++) {
				String nom = j + (st == 0 ? "-toucher" : st == 1 ? "-malediction" : "-ame"); vider(); camera(5.6, -58.6, 55.6, 0, 2); if (st == 0) { dire(charge(id, 2, 1, 2, 12, 0)); avancer(j + "-charge", .5, 14); dire(fin(id, 1)); }
				projectile(++n, 2, st, 2, 1.4, -58.68, 60.85, 1, 0, -.03, 1.2, 26, st == 2 ? 1.2 : 1.1); avancer(nom, .24, 5); dire(choc(n, 9.9, -58.7, 60.5, st == 2 ? 1.9 : 1.2)); avancer(nom + "-choc", .7, 5);
				if (st == 1) { pose(11, 2, 2, 10.5, -60, 60.5, proie, 0, 1, 1, 1.95, 60); camera(8.5, -58.4, 57, -28, 4); avancer(nom + "-marque", 1.2, 12); }
				if (st == 2) { vider(); lien(2, 2, 2, 10.5, -58.8, 60.5, .5, -58.8, 60.5, id); avancer(j + "-vie", .8, 6); }
			}
			vider(); camera(4, -57.4, 51.5, -28, 8); pose(12, 2, 2, 9.5, -60, 61, -1, 0, 1, 5, 0, 40); avancer(j + "-os", 2.2, 8);
			vider(); camera(1.5, -57.6, 52, 6, 8); pose(8, 2, 2, .5, -60, 60.5, -1, 0, 1, 3.6, 4, 44); avancer(j + "-appel", 2.2, 13);
			vider(); camera(-1.5, -57, 45.5, -7, -8); pose(8, 2, 2, .5, -60, 60.5, -1, 0, 1, 6, 40, 60); avancer(j + "-roi", 3.4, 14);
		}
		// une seule créature
		heure(13400); vider(); camera(9, -58.6, 56.6, -20, 8); pose(8, 2, 1, 10.5, -60, 60.5, proie, 0, 1, 1.1, 1, 36); avancer("nuit-creature", 1.5, 11);
		// par ses propres yeux
		int moi = moi(); vider(); camera(.5, -60, 57.5, -90, 4);
		for (int st = 0; st < 3; st++) { vider(); projectile(++n, 2, st, 2, 1.4, -58.7, 57.85, 1, 0, -.03, 1.2, 26, 1.1); avancer("yeux-" + st, .2, 3); dire(choc(n, 9.9, -58.7, 57.5, 1.3)); lien(2, 2, 2, 10.5, -58.8, 57.5, .5, -58.8, 57.5, moi); avancer("yeux-" + st + "-choc", .5, 7); }
		vider(); pose(8, 2, 2, .5, -60, 57.5, -1, 0, 1, 3.6, 4, 44); avancer("yeux-appel", 1.2, 18); vider(); pose(8, 2, 2, .5, -60, 57.5, -1, 0, 1, 6, 40, 60); avancer("yeux-roi", 1.6, 24); vider(); pose(12, 2, 2, 5.5, -60, 57.5, -1, 0, 1, 5, 0, 40); avancer("yeux-os", .8, 12); vider();
	}
}
