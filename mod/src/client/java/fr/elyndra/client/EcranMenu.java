package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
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
	private boolean fini;
	private @Nullable String mot;
	private boolean bien;
	private long motFin, dernier;

	EcranMenu(String menu, JsonObject d) { super(Component.translatable("elyndra.menu." + menu)); this.menu = menu; }

	/** Lit tout, et ne change ce qui est affiché qu'une fois que tout est lu. Lève une erreur si quelque chose manque. */
	abstract void lire(JsonObject d);
	final void donner(JsonObject d) {
		if (d.get("modele") instanceof JsonObject m) { if (vitrine != null) vitrine.recevoir(m); return; }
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
	@Override public void removed() { if (vitrine != null) vitrine.fermer(); if (!fini) { fini = true; Menus.demander(menu, "fermer", new JsonObject()); } }
	@Override
	public boolean keyPressed(KeyEvent k) {
		if (!ecrit() && minecraft.options.keyInventory.matches(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseReleased(MouseButtonEvent ev) { if (vitrine != null && ev.button() == 0) vitrine.lacher(); return super.mouseReleased(ev); }
	/** Vrai pendant qu'un texte s'écrit : les lettres ne ferment rien. */
	protected boolean ecrit() { return false; }

	// ---- lecture bornée
	static String mot(JsonObject o, String k, int max) { String s = o.has(k) ? o.get(k).getAsString() : ""; if (s.length() > max) throw new IllegalStateException(k + " trop long"); return s.replace("§", ""); }
	static int nombre(JsonObject o, String k, int min, int max) { int n = o.get(k).getAsInt(); if (n < min || n > max) throw new IllegalStateException(k + " " + n); return n; }
	static int nombre(JsonObject o, String k, int min, int max, int defaut) { return o.has(k) ? nombre(o, k, min, max) : defaut; }
	static long somme(JsonObject o, String k) { long n = o.get(k).getAsLong(); if (n < 0) throw new IllegalStateException(k + " " + n); return n; }
	static boolean oui(JsonObject o, String k) { return o.has(k) && o.get(k).getAsBoolean(); }
	static JsonArray liste(JsonObject o, String k, int max) { JsonElement e = o.get(k); JsonArray a = e == null ? new JsonArray() : e.getAsJsonArray(); if (a.size() > max) throw new IllegalStateException(k + " trop long"); return a; }
	static String tr(String k, Object... a) { return Component.translatable("elyndra.menu." + k, a).getString(); }
}
