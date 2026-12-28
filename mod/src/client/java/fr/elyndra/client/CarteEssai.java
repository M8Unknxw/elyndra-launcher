package fr.elyndra.client;

/** Pour les essais automatiques seulement : ce que la carte a en tête, sans rien pouvoir y changer. */
public final class CarteEssai {
	private CarteEssai() {}
	public static String site() { return Patchnotes.SITES[0]; }
	/** Morceaux gardés, textures gardées. */
	public static int[] memoire() { return new int[] { CarteTerrain.morceaux(), CarteTerrain.textures() }; }
	public static boolean verrePret() { return CarteVerre.vue() != null; }
	public static String monde() { return CarteDonnees.monde(); }
	public static int lieux() { return CarteDonnees.lieux().size(); }
	public static String guide() { CarteDonnees.Point p = CarteDonnees.guide(); return p == null ? "" : p.cle(); }
	public static String nom(String cle) { CarteDonnees.Point p = CarteDonnees.trouver(cle); return p == null ? "" : p.nom(); }
}
