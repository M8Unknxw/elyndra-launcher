package fr.elyndra.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

/**
 * Polices du mod, à la taille d'interface du joueur (voir outils/polices.py) : chaque pixel de lettre
 * tombe sur un pixel de l'écran, le texte reste net à toutes les tailles.
 * {@link #regler()} est appelé à l'ouverture de l'écran et à chaque changement de taille.
 */
final class Polices {
	static final int MAX = 10;
	private static final String[] NOMS = { "titre", "section", "texte", "gras", "croix", "rubrique", "petit", "petitgras" };
	private static final FontDescription[][] TOUTES = new FontDescription[NOMS.length][MAX + 1];
	static {
		for (int i = 0; i < NOMS.length; i++)
			for (int e = 1; e <= MAX; e++)
				TOUTES[i][e] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, NOMS[i] + "_" + e));
	}

	static FontDescription TITRE = TOUTES[0][3], SECTION = TOUTES[1][3], TEXTE = TOUTES[2][3], GRAS = TOUTES[3][3], CROIX = TOUTES[4][3],
		RUBRIQUE = TOUTES[5][3], PETIT = TOUTES[6][3], PETITGRAS = TOUTES[7][3];
	private static int echelle = 3;

	private Polices() {}

	/** Choisit la variante qui correspond à la taille d'interface actuelle. */
	static void regler() {
		int e = (int) Math.round(Minecraft.getInstance().getWindow().getGuiScale());
		e = Math.max(1, Math.min(MAX, e));
		if (e == echelle) return;
		echelle = e;
		TITRE = TOUTES[0][e]; SECTION = TOUTES[1][e]; TEXTE = TOUTES[2][e]; GRAS = TOUTES[3][e]; CROIX = TOUTES[4][e];
		RUBRIQUE = TOUTES[5][e]; PETIT = TOUTES[6][e]; PETITGRAS = TOUTES[7][e];
	}

	static int echelle() { return echelle; }
}
