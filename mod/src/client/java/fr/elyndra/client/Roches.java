package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Voit-on au travers d'une roche ? Un pack X-ray peut vider l'image du bloc, retirer ses faces, ou le remplacer par un cube creux dont il ne reste
 * que le contour. On regarde donc ce qui est vraiment dessiné : la forme du bloc et la transparence de ses images, côté par côté, sans se fier au nom.
 *
 * Sans rien de Minecraft ici : le code se vérifie seul, contre un vrai pack.
 */
final class Roches {
	/** Un fichier des packs, vu par le jeu. source : le pack d'où il vient. image : 256 cases (16 × 16), vraies si on ne voit pas au travers. */
	record Lu<T>(T contenu, String source) {}

	interface Packs {
		@Nullable Lu<JsonObject> json(String espace, String chemin);
		@Nullable Lu<boolean[]> image(String espace, String chemin);
	}

	private static final List<String> COTES = List.of("up", "down", "north", "south", "east", "west");
	/** En dessous de 60 % d'un côté couvert, on voit au travers. Une vraie pierre est à 100 %, un cube creux, presque rien. */
	private static final int COUVERT = 256 * 60 / 100, PARENTS = 16, MODELES = 32;

	/** Un modèle vu de ses six côtés. reel : ce qui est caché ; plein : pareil si toutes les images étaient opaques. Et d'où viennent la forme et les images trouées. */
	private static final class Vue {
		final boolean[][] reel = new boolean[6][256], plein = new boolean[6][256];
		final Set<String> formes = new LinkedHashSet<>(), images = new LinkedHashSet<>();
	}

	private final Packs packs;
	private final Map<String, @Nullable Lu<boolean[]>> vus = new HashMap<>();
	/** Les packs dont un fichier sert à dessiner une roche transparente. */
	final Set<String> sources = new LinkedHashSet<>();

	Roches(Packs packs) { this.packs = packs; }

	boolean transparente(String bloc) {
		Vue vue = new Vue();
		Lu<JsonObject> etat = packs.json("minecraft", "blockstates/" + bloc + ".json");
		if (etat == null) return false;
		vue.formes.add(etat.source);
		boolean oui = false;
		try {
			JsonObject o = etat.contenu;
			if (o.has("multipart")) {                                                // les morceaux se dessinent l'un sur l'autre
				for (JsonElement e : o.getAsJsonArray("multipart")) if (!ajouter(vue, modele(e.getAsJsonObject().get("apply"), 0))) return false;
				oui = troue(vue.reel);
			} else if (o.has("variants")) {
				Set<String> modeles = new LinkedHashSet<>();
				for (Map.Entry<String, JsonElement> v : o.getAsJsonObject("variants").entrySet())
					for (int i = 0, n = v.getValue().isJsonArray() ? v.getValue().getAsJsonArray().size() : 1; i < n && modeles.size() < MODELES; i++) modeles.add(modele(v.getValue(), i));
				for (String m : modeles) {
					vue = new Vue();
					vue.formes.add(etat.source);
					if (ajouter(vue, m) && troue(vue.reel)) { oui = true; break; }
				}
			}
		} catch (RuntimeException e) { return false; }                               // un fichier mal écrit : le jeu dessine son bloc « manquant », bien opaque
		if (oui) sources.addAll(troue(vue.plein) ? vue.formes : vue.images);           // la forme est creuse, ou l'image est trouée : pas le même pack fautif
		return oui;
	}

	private static String modele(JsonElement v, int i) { return (v.isJsonArray() ? v.getAsJsonArray().get(i) : v).getAsJsonObject().get("model").getAsString(); }

	private static boolean troue(boolean[][] tout) {
		for (boolean[] c : tout) {
			int n = 0;
			for (boolean b : c) if (b) n++;
			if (n < COUVERT) return true;
		}
		return false;
	}

	private static String[] nom(String s) {
		int i = s.indexOf(':');
		return i < 0 ? new String[] { "minecraft", s } : new String[] { s.substring(0, i), s.substring(i + 1) };
	}

	/** Ajoute ce que dessine ce modèle, côté par côté. Faux s'il manque un fichier : le jeu montre alors un bloc opaque, on n'accuse pas. */
	private boolean ajouter(Vue vue, String modele) {
		Map<String, String> images = new HashMap<>();
		JsonArray formes = null;
		String m = modele;
		for (int k = 0; m != null && k < PARENTS; k++) {
			String[] n = nom(m);
			Lu<JsonObject> f = packs.json(n[0], "models/" + n[1] + ".json");
			if (f == null) {
				if (n[1].startsWith("builtin/")) break;
				return false;
			}
			vue.formes.add(f.source);
			JsonObject o = f.contenu;
			if (o.has("textures")) for (Map.Entry<String, JsonElement> t : o.getAsJsonObject("textures").entrySet()) {
				JsonElement v = t.getValue().isJsonObject() ? t.getValue().getAsJsonObject().get("sprite") : t.getValue();
				if (v != null) images.putIfAbsent(t.getKey(), v.getAsString());
			}
			if (formes == null && o.has("elements")) formes = o.getAsJsonArray("elements");
			m = o.has("parent") ? o.get("parent").getAsString() : null;
		}
		if (formes == null) return true;                                             // rien à dessiner : complètement invisible
		for (JsonElement e : formes) {
			JsonObject f = e.getAsJsonObject();
			if (!f.has("faces") || f.has("rotation") && penche(f.get("rotation"))) continue;
			double[] a = trois(f.getAsJsonArray("from")), b = trois(f.getAsJsonArray("to"));
			for (Map.Entry<String, JsonElement> c : f.getAsJsonObject("faces").entrySet()) {
				int cote = COTES.indexOf(c.getKey());
				if (cote >= 0) couvrir(vue, cote, a, b, c.getValue().getAsJsonObject(), images);
			}
		}
		return true;
	}

	private static boolean penche(JsonElement r) { return !r.isJsonObject() || !r.getAsJsonObject().has("angle") || r.getAsJsonObject().get("angle").getAsDouble() != 0; }

	private static double[] trois(JsonArray a) { return new double[] { a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble() }; }

	/** Une face, vue de son côté : quelles cases de 1/16 de bloc cache-t-elle ? */
	private void couvrir(Vue vue, int cote, double[] a, double[] b, JsonObject face, Map<String, String> images) {
		double x0, x1, y0, y1;
		switch (cote) {                                                              // comme l'image par défaut de Minecraft : gauche-droite, haut-bas
			case 0 -> { x0 = a[0]; x1 = b[0]; y0 = a[2]; y1 = b[2]; }
			case 1 -> { x0 = a[0]; x1 = b[0]; y0 = 16 - b[2]; y1 = 16 - a[2]; }
			case 2 -> { x0 = 16 - b[0]; x1 = 16 - a[0]; y0 = 16 - b[1]; y1 = 16 - a[1]; }
			case 3 -> { x0 = a[0]; x1 = b[0]; y0 = 16 - b[1]; y1 = 16 - a[1]; }
			case 4 -> { x0 = 16 - b[2]; x1 = 16 - a[2]; y0 = 16 - b[1]; y1 = 16 - a[1]; }
			default -> { x0 = a[2]; x1 = b[2]; y0 = 16 - b[1]; y1 = 16 - a[1]; }
		}
		if (x1 <= x0 || y1 <= y0) return;
		double u0 = x0, v0 = y0, u1 = x1, v1 = y1;
		if (face.has("uv")) {
			JsonArray uv = face.getAsJsonArray("uv");
			u0 = uv.get(0).getAsDouble(); v0 = uv.get(1).getAsDouble(); u1 = uv.get(2).getAsDouble(); v1 = uv.get(3).getAsDouble();
		}
		boolean[] image = image(face.has("texture") ? face.get("texture").getAsString() : "", images, vue.images);
		for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
			double cx = x + .5, cy = y + .5;                                         // le milieu de la case : un contour plus fin ne la remplit pas
			if (cx < x0 || cx > x1 || cy < y0 || cy > y1) continue;
			int u = borne(u0 + (cx - x0) / (x1 - x0) * (u1 - u0)), v = borne(v0 + (cy - y0) / (y1 - y0) * (v1 - v0));
			vue.plein[cote][y * 16 + x] = true;
			if (image == null || image[v * 16 + u]) vue.reel[cote][y * 16 + x] = true;
		}
	}

	private static int borne(double d) { return Math.max(0, Math.min(15, (int) Math.floor(d))); }

	/** Nul si l'image manque : le jeu met alors le damier violet, opaque. */
	private boolean @Nullable [] image(String t, Map<String, String> images, Set<String> trouees) {
		for (int k = 0; t != null && t.startsWith("#") && k < PARENTS; k++) t = images.get(t.substring(1));
		if (t == null || t.isEmpty() || t.startsWith("#")) return null;
		String[] n = nom(t);
		String cle = n[0] + ":" + n[1];
		if (!vus.containsKey(cle)) vus.put(cle, packs.image(n[0], "textures/" + n[1] + ".png"));
		Lu<boolean[]> i = vus.get(cle);
		if (i == null) return null;
		for (boolean opaque : i.contenu) if (!opaque) { trouees.add(i.source); break; }
		return i.contenu;
	}
}
