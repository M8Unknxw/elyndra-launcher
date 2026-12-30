package fr.elyndra.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Les bruitages de la fête des votes. Ce sont des sons de Minecraft, joués plus aigus ou plus graves pour donner sa voix au dragon.
 * Ils suivent le curseur « Interface » des options de son. Aucun fichier n'est ajouté.
 */
public final class Sons {
	static final String CRI = "entity.ghastling.ambient", SURPRISE = "entity.ghastling.spawn", RUGIT = "entity.ender_dragon.growl", AILE = "entity.ender_dragon.flap", PASSE = "entity.phantom.swoop",
		CRAQUE = "entity.turtle.egg_crack", FEND = "block.sniffer_egg.crack", ECLOT = "entity.turtle.egg_hatch", ECLOT2 = "block.sniffer_egg.hatch", POSE = "block.sniffer_egg.plop",
		INSPIRE = "entity.breeze.inhale", SOUFFLE = "item.firecharge.use", CRACHE = "entity.blaze.shoot", ETEINT = "block.fire.extinguish", MECHE = "entity.tnt.primed", DEPART = "entity.firework_rocket.launch",
		TINTE = "block.amethyst_block.chime", GAGNE = "entity.player.levelup", VOTE = "entity.experience_orb.pickup", TRIOMPHE = "ui.toast.challenge_complete", ARRIVE = "ui.toast.in",
		HARPE = "block.note_block.harp", CLOCHE = "block.note_block.bell", CARILLON = "block.note_block.chime", BASSE = "block.note_block.bass", CAISSE = "block.note_block.snare", TAMBOUR = "block.note_block.basedrum", FLUTE = "block.note_block.flute", VENT = "entity.breeze.wind_burst";
	/** Pour les essais : chacun doit exister dans le jeu. */
	public static List<String> tous() {
		return List.of(CRI, SURPRISE, RUGIT, AILE, PASSE, CRAQUE, FEND, ECLOT, ECLOT2, POSE, INSPIRE, SOUFFLE, CRACHE, ETEINT, MECHE, DEPART, TINTE, GAGNE, VOTE, TRIOMPHE, ARRIVE, HARPE, CLOCHE, CARILLON, BASSE, CAISSE, TAMBOUR, FLUTE, VENT);
	}

	private record Note(double t, String son, double force, double hauteur) {}

	static boolean muet;
	private static final List<Note> morceau = new ArrayList<>();
	private static double temps;
	private static int joues;

	private Sons() {}

	/** Combien de sons sont partis depuis le début (essais). */
	public static int joues() { return joues; }

	/** ou : -1 à gauche, 0 au milieu, 1 à droite. */
	static void jouer(String son, double force, double hauteur, double ou) {
		if (muet || force < .02) return;
		joues++;
		double x = Math.clamp(ou, -1, 1);
		Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(Identifier.withDefaultNamespace(son), SoundSource.UI, (float) Math.min(1, force), (float) Math.clamp(hauteur, .5, 2),
			RandomSource.create(), false, 0, SoundInstance.Attenuation.NONE, x, 0, -1, true));
	}
	static void jouer(String son, double force, double hauteur) { jouer(son, force, hauteur, 0); }

	// ------------------------------------------------------------------ la petite musique de la fête (composée pour Elyndra, en ré majeur)

	private static void note(double t, String son, double force, int demiTon) { morceau.add(new Note(t, son, force, Math.pow(2, (demiTon - 12) / 12.0))); }
	private static void accord(double t, double force, int... n) { for (int i = 0; i < n.length; i++) note(t + i * .022, HARPE, force, n[i]); }

	/** Pendant le grand vol : si mineur, sol, ré, la, de plus en plus fort, jusqu'au plongeon. */
	static void epopee(boolean grande) {
		if (muet) return;
		morceau.clear();
		temps = 0;
		int[][] a = { { 5, 8, 12, 17, 20, 17, 12, 8 }, { 1, 5, 8, 13, 17, 13, 8, 5 }, { 3, 8, 12, 15, 20, 15, 12, 8 }, { 3, 7, 10, 15, 19, 22, 19, 15 } };
		int[][] m = { { 17, 20 }, { 17, 13 }, { 15, 20 }, { 22, 19 } };
		int[] b = { 5, 1, 8, 3 };
		double mesure = 1.92;
		int de = grande ? 0 : 2;                                          // 50 votes : la moitié du morceau
		for (int i = de; i < 4; i++) {
			double t0 = (i - de) * mesure, f = .22 + i * .07;
			for (int j = 0; j < 8; j++) note(t0 + j * mesure / 8, HARPE, f, a[i][j]);
			note(t0, BASSE, .42 + i * .06, b[i]); note(t0 + mesure / 2, BASSE, .34 + i * .06, b[i]);
			note(t0, CLOCHE, f + .05, m[i][0]); note(t0 + mesure / 2, CLOCHE, f + .05, m[i][1]);
			note(t0, FLUTE, f, m[i][0]); note(t0 + mesure / 2, FLUTE, f, m[i][1]);
			for (int j = 0; j < (i < 2 ? 2 : 4); j++) note(t0 + j * mesure / (i < 2 ? 2 : 4), TAMBOUR, .30 + i * .07, 8);
		}
		for (int j = 0; j < 8; j++) note((3 - de) * mesure + mesure / 2 + j * mesure / 16, CAISSE, .10 + j * .03, 12);
	}

	static void fanfare(boolean grande) {
		if (muet) return;
		morceau.clear();
		temps = 0;
		double[] t = { 0, .18, .36, .72, .90, 1.08, 1.44 };
		int[] m = { 15, 15, 20, 17, 20, 22, 24 };
		for (int i = 0; i < t.length; i++) { note(t[i], CLOCHE, .42, m[i]); note(t[i], FLUTE, .34, m[i]); }
		accord(0, .40, 3, 8, 12); accord(.72, .40, 1, 5, 8); accord(1.08, .40, 3, 7, 10); accord(1.44, .48, 8, 12, 15, 20);
		note(0, BASSE, .5, 8); note(.36, BASSE, .4, 8); note(.72, BASSE, .5, 1); note(1.08, BASSE, .5, 3); note(1.44, BASSE, .6, 8);
		for (double b : new double[] { 0, .72, 1.44 }) note(b, TAMBOUR, .45, 12);
		for (double b : new double[] { .36, 1.08, 1.20, 1.32 }) note(b, CAISSE, .22, 14);
		if (!grande) { note(1.62, CARILLON, .34, 20); note(1.80, CARILLON, .30, 24); return; }
		double[] u = { 1.80, 1.98, 2.16, 2.52, 2.70, 2.88, 3.24 };
		int[] v = { 20, 22, 24, 22, 20, 22, 24 };
		for (int i = 0; i < u.length; i++) { note(u[i], CLOCHE, .45, v[i]); note(u[i], FLUTE, .38, v[i]); note(u[i], CARILLON, .22, v[i] - 12); }
		accord(1.80, .42, 5, 8, 12); accord(2.16, .42, 1, 5, 8, 13); accord(2.52, .42, 3, 7, 10, 15); accord(3.24, .52, 8, 12, 15, 20, 24);
		note(1.80, BASSE, .5, 5); note(2.16, BASSE, .5, 1); note(2.52, BASSE, .5, 3); note(2.88, BASSE, .5, 3); note(3.24, BASSE, .65, 8);
		for (double b : new double[] { 1.80, 2.16, 2.52, 3.24 }) note(b, TAMBOUR, .48, 12);
		for (double b : new double[] { 1.98, 2.70, 2.88, 3.00, 3.12 }) note(b, CAISSE, .24, 14);
		morceau.add(new Note(3.30, TRIOMPHE, .55, 1));
	}

	static void avancer(double dt) {
		if (morceau.isEmpty()) return;
		temps += dt;
		morceau.removeIf(n -> { if (n.t > temps) return false; jouer(n.son, n.force, n.hauteur); return true; });
	}

	static void oublier() { morceau.clear(); }
}
