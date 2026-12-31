package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Un menu ouvert par le serveur (Menus). Chaque menu : lire(données) vérifie et range tout dans ses propres champs, dessin(...) dessine, demander(...) demande.
 * Un message illisible est refusé en entier : l'affichage d'avant reste.
 */
abstract class EcranMenu extends FenetreTera {
	final String menu;
	/** Le modèle en relief de la fiche, pour les menus qui en montrent un. */
	protected @Nullable Modele3D vitrine;
	/** Celui qui tient la boutique, quand le serveur le montre. */
	protected @Nullable Personnage personne;
	private boolean fini;
	private @Nullable String mot;
	private boolean bien;
	private long motFin, dernier;

	EcranMenu(String menu, JsonObject d) { super(Component.translatable("elyndra.menu." + menu)); this.menu = menu; }

	/** Vrai : elle couvre tout l'écran. Sinon elle remonte un peu, pour laisser voir la vie et la barre d'objets. */
	protected boolean toutEcran() { return false; }
	@Override
	void peindre(net.minecraft.client.gui.GuiGraphicsExtractor g, int le, int he) {
		boolean grand = Suivi.entrer(le, he);
		try { dessin(g, le, grand && !toutEcran() ? he - Tera.p(60) : he); } finally { Suivi.sortir(); }
	}
	/** Un clic ou la molette se mesure à la taille de la fenêtre, pas à celle de ce qui a été dessiné après elle. */
	static void ecouter() {
		ScreenEvents.AFTER_INIT.register((mc, s, l, h) -> {
			if (!(s instanceof EcranMenu)) return;
			ScreenMouseEvents.allowMouseClick(s).register((x, c) -> mesurer(x));
			ScreenMouseEvents.allowMouseRelease(s).register((x, c) -> mesurer(x));
			ScreenMouseEvents.allowMouseDrag(s).register((x, c, dx, dy) -> mesurer(x));
			ScreenMouseEvents.allowMouseScroll(s).register((x, a, b, c, v) -> mesurer(x));
			ScreenKeyboardEvents.allowKeyPress(s).register((x, k) -> mesurer(x));
		});
	}
	private static boolean mesurer(net.minecraft.client.gui.screens.Screen s) { Suivi.grande(s.width * Polices.echelle(), s.height * Polices.echelle()); return true; }

	/** Où commence une fenêtre large de w : au milieu, ou décalée si quelqu'un se tient à côté. marge : son cadre. */
	protected final int gauche(int le, int w, int marge) {
		int milieu = (le - w) / 2, loin = le - bord(le) - w - marge - Tera.p(12);
		return personne == null || !personne.la() || loin - bord(le) < Personnage.placeMin() ? milieu : (int) Math.round(milieu + (loin - milieu) * personne.venue());
	}
	/** Un écran très large : lui et sa fenêtre restent ensemble au milieu, comme sur un écran 16:9. Ce qu'on laisse vide de chaque côté. */
	static int bord(int le) { return Math.max(0, (le - Tera.p(1920)) / 2); }
	protected final boolean accompagne(int le, int w, int marge) { return personne != null && personne.la() && le - 2 * bord(le) - w - marge - Tera.p(12) >= Personnage.placeMin(); }

	/** Lit tout, et ne change ce qui est affiché qu'une fois que tout est lu. Lève une erreur si quelque chose manque. */
	abstract void lire(JsonObject d);
	final void donner(JsonObject d) {
		if (d.get("modele") instanceof JsonObject m) { if (vitrine != null) vitrine.recevoir(m); return; }
		if (d.get("personne") instanceof JsonObject q) { if (personne != null) personne.recevoir(q); return; }
		lire(d);
		dernier = 0;
	}

	void dire(String s, boolean bien) { mot = s.length() > 160 ? s.substring(0, 160) : s; this.bien = bien; motFin = Echange.maintenant() + 3500; dernier = 0; if (!bien) Echange.clic(.6F); }
	/** Le mot du serveur, tant qu'il est frais. */
	protected @Nullable String mot() { return mot != null && Echange.maintenant() < motFin ? mot : null; }
	protected void taire() { mot = null; }
	protected boolean motBien() { return bien; }

	/** Une demande au serveur, pas plus de cinq par seconde. Faux : trop tôt, rien n'est parti. */
	protected boolean demander(String action, String... x) {
		long t = Echange.maintenant();
		if (t - dernier < 200) return false;
		dernier = t;
		JsonObject o = new JsonObject();
		for (int i = 0; i + 1 < x.length; i += 2) o.addProperty(x[i], x[i + 1]);
		Menus.demander(menu, action, o);
		mot = null;
		return true;
	}

	/** Fermé par le serveur : on ne le lui répète pas. */
	final void fermer() { fini = true; minecraft.gui.setScreen(null); }
	final void remplacer() { fini = true; }
	@Override public void removed() { if (vitrine != null) vitrine.fermer(); if (personne != null) { personne = null; Vitrine3D.liberer(); } if (!fini) { fini = true; Menus.demander(menu, "fermer", new JsonObject()); } }
	@Override
	public boolean keyPressed(KeyEvent k) {
		if (!ecrit() && minecraft.options.keyInventory.matches(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseReleased(MouseButtonEvent ev) { if (vitrine != null && ev.button() == 0) vitrine.lacher(); return super.mouseReleased(ev); }

	// ---- le double-clic : un raccourci pour un bouton, jamais par accident
	private static final int DOUBLE = 300, REPOS = 500;
	private static final java.util.Map<String, Boolean> CONNUS = new java.util.HashMap<>();
	private String vise = "", acte = "";
	private long viseA, finA = Long.MIN_VALUE / 2, acteA = Long.MIN_VALUE / 2;
	private int clics, viseN;
	private double visX, visY;
	@Override public boolean mouseClicked(MouseButtonEvent ev, boolean deux) { clics++; return super.mouseClicked(ev, deux); }

	/**
	 * Un clic gauche sur une case : le premier choisit ; un second aussitôt, sur la même case, sans bouger ni rien toucher d'autre, agit (sien : c'est à lui ; sinon un petit refus).
	 * Les clics de trop, juste après, ne font rien.
	 */
	protected final void cliquer(String cle, boolean sien, Runnable choisir, Runnable agir) {
		long t = Echange.maintenant();
		boolean meme = cle.equals(vise);
		if (meme && t - finA < REPOS) return;
		boolean deux = meme && clics == viseN + 1 && t - viseA <= DOUBLE && Math.hypot(mx - visX, my - visY) <= Math.max(4, Tera.p(6));
		vise = cle; viseA = t; viseN = clics; visX = mx; visY = my;
		if (!deux) { choisir.run(); return; }
		finA = t;
		if (!sien) Echange.clic(.6F);
		else if (t - acteA >= REPOS) { if (novice()) { CONNUS.put(geste(), true); Reglages.ecrire("double_" + geste(), true); } agir.run(); }
	}
	/** Quelque chose a bougé sous la souris : le clic d'avant ne compte plus. */
	protected final void rompre() { vise = ""; }
	/** Une demande est partie pour cette case ; son bouton se repose aussi un instant. */
	protected final void agi(String cle) { acte = cle; acteA = Echange.maintenant(); }
	protected final boolean repos(String cle) { return cle.equals(acte) && Echange.maintenant() - acteA < REPOS; }
	/** Ce que fait le double-clic ici, et s'il ne l'a encore jamais fait : on le lui souffle. */
	protected String geste() { return "porter"; }
	protected final boolean novice() { return !CONNUS.computeIfAbsent(geste(), k -> Reglages.oui("double_" + k, false)); }

	/** Vrai pendant qu'un texte s'écrit : les lettres ne ferment rien. */
	protected boolean ecrit() { return false; }

	// ---- lecture bornée
	static String mot(JsonObject o, String k, int max) { String s = o.has(k) ? o.get(k).getAsString() : ""; if (s.length() > max) throw new IllegalStateException(k + " trop long"); return s.replace("§", "").replaceAll("\\s*[\\r\\n]+\\s*", " "); }
	static int nombre(JsonObject o, String k, int min, int max) { int n = o.get(k).getAsInt(); if (n < min || n > max) throw new IllegalStateException(k + " " + n); return n; }
	static int nombre(JsonObject o, String k, int min, int max, int defaut) { return o.has(k) ? nombre(o, k, min, max) : defaut; }
	static long somme(JsonObject o, String k) { long n = o.get(k).getAsLong(); if (n < 0) throw new IllegalStateException(k + " " + n); return n; }
	static boolean oui(JsonObject o, String k) { return o.has(k) && o.get(k).getAsBoolean(); }
	static JsonArray liste(JsonObject o, String k, int max) { JsonElement e = o.get(k); JsonArray a = e == null ? new JsonArray() : e.getAsJsonArray(); if (a.size() > max) throw new IllegalStateException(k + " trop long"); return a; }
	static String tr(String k, Object... a) { return Component.translatable("elyndra.menu." + k, a).getString(); }
}
