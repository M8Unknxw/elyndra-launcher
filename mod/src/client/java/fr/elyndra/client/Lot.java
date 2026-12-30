package fr.elyndra.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;

/** Un lot de coffre à clé, tel que le serveur le montre : son image, son nom, sa rareté, ce qu'il contient et, dans la liste, sa chance, écrite par lui (vide : il ne la donne pas). */
record Lot(Apparence image, String nom, int rang, String rarete, int couleur, List<Objet> objets, List<String> lignes, String chance) {
	/** n : « 3 », ou « 8-12 » quand la quantité se tire au sort. */
	record Objet(Apparence image, String n, String nom) {
		String dit() { return n + " × " + nom; }
	}

	static Lot lire(JsonObject o) {
		List<Objet> l = new ArrayList<>();
		for (JsonElement x : EcranMenu.liste(o, "objets", 27)) {
			JsonObject q = x.getAsJsonObject();
			Apparence a = Apparence.lire(q.get("o"));
			String nom = EcranMenu.mot(q, "nom", 200);
			l.add(new Objet(a, EcranMenu.mot(q, "n", 12), nom.isEmpty() ? a.nom() : nom));
		}
		List<String> m = new ArrayList<>();
		for (JsonElement x : EcranMenu.liste(o, "lignes", 12)) { String s = x.getAsString(); if (s.length() > 200) throw new IllegalStateException("ligne"); m.add(pieces(s.replace("§", ""))); }
		return new Lot(Apparence.lire(o.get("o")), EcranMenu.mot(o, "nom", 200), EcranMenu.nombre(o, "r", 0, 20), EcranMenu.mot(o, "rl", 60), 0xFF000000 | EcranMenu.nombre(o, "c", 0, 0xFFFFFF), List.copyOf(l), List.copyOf(m), EcranMenu.mot(o, "chance", 20));
	}
	/** Ce qu'il contient, en une ligne ; vide si son nom dit déjà tout. */
	String dedans() {
		List<String> l = new ArrayList<>();
		for (Objet x : objets) if (objets.size() > 1 || !x.n.equals("1")) l.add(x.dit());
		l.addAll(lignes);
		return String.join("  ·  ", l);
	}
	/** « 800 ◎ » : nos lettres n'ont pas cette pièce, on l'écrit. */
	static String pieces(String s) { return s.replaceAll("[ \u00A0\u202F]?◎", " " + EcranMenu.tr("coffre.pieces")); }
	void dessiner(GuiGraphicsExtractor g, int cx, int cy, int taille) { dessiner(g, image, cx, cy, taille); }
	/** Un objet du pack est mesuré avant d'être dessiné : ni trop grand, ni décalé. */
	static void dessiner(GuiGraphicsExtractor g, Apparence a, int cx, int cy, int taille) {
		Identifier m = a.vide() ? null : a.objet().get(DataComponents.ITEM_MODEL);
		if (m != null && a.objet().is(Items.PAPER) && !m.getNamespace().equals("minecraft") && a.nombres().isEmpty() && a.mots().isEmpty()) Dessins.objet(g, m.toString(), cx, cy, taille, false);
		else a.dessiner(g, cx, cy, taille);
	}
	/** Une clé de serrure. */
	static void clef(GuiGraphicsExtractor g, int cx, int cy, int taille, int c) {
		int t = Suivi.p(taille);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/clef.png"), cx - t / 2, cy - t / 2, 0F, 0F, t, t, 48, 48, 48, 48, c);
	}
	static String modele(JsonObject o, String k) { String s = EcranMenu.mot(o, k, 120); if (!s.matches("[a-z0-9_.:/-]*")) throw new IllegalStateException(k); return s; }
}
