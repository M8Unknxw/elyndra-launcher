package fr.elyndra.client;

import static fr.elyndra.client.Forge.court;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Une conversation avec un habitant : pas de fenêtre, le monde et lui en grand ; ses mots en bas, les réponses à droite, et la quête dont il parle juste au-dessus d'elles.
 * Le serveur (ElyndraPNJ, DialogueMod) mène tout : on lui dit seulement « la troisième », avec le numéro de la réplique affichée, et il revérifie.
 */
final class EcranDialogue extends EcranMenu {
	private static final int LIGNES = 3, MARGE = 170, TEXTE = 960, BOUTON = 500, HAUT = 54, ECART = 7, DROITE = 44;
	private static final int[] GENRES = { 0xFFFF8A3D, 0xFFFFD84A, 0xFF7BE39A };

	private record Lettre(char c, int couleur, boolean gras) {}
	private record Mots(String s, int couleur, boolean gras, int n) {}
	private record Reponse(String texte, String signe) {}
	private record But(String texte, int fait, int total) {}
	private record Gain(String sorte, String nom, long nombre, Apparence v) {}
	private record Quete(String nom, int genre, String texte, List<But> buts, List<Gain> gains, boolean rendre, boolean surprise) {}

	private int jeton = -1;
	private String nom = "", role = "", cadre = "", son = "block.note_block.hat";
	private double hauteur = 1.8, vite = 30;
	private int toutes = 3, sonne;
	private List<Lettre> lettres = List.of();
	private List<Reponse> choix = List.of();
	private @Nullable Quete quete;
	private boolean verrou, suite;

	/** Découpé pour cette largeur : toutes les lignes, par pages de trois. */
	private List<List<Mots>> lignes = List.of();
	private int mesure = -1, page, ici, demandee = -1;
	private double ecrites;
	private long image, finie, demandeA, partA, arrive;
	private boolean lachee = true, dite, connue, passe, notee;

	/** Ce qui s'est dit depuis l'arrivée sur le serveur, pour le relire. moi : une réponse du joueur. */
	private record Dit(String qui, String texte, boolean moi) {}
	private static final java.util.ArrayDeque<Dit> HISTOIRE = new java.util.ArrayDeque<>();
	private boolean relire;
	private double monte;
	/** Les répliques déjà lues en entier, d'une partie sur l'autre (config/elyndra-lu.txt) : on ne peut passer que celles-là. */
	private static java.util.@Nullable LinkedHashSet<Integer> lues;
	private static final int LUES = 6000;
	private static java.nio.file.Path fichier() { return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("elyndra-lu.txt"); }
	private static java.util.LinkedHashSet<Integer> lues() {
		if (lues != null) return lues;
		lues = new java.util.LinkedHashSet<>();
		try { for (String s : java.nio.file.Files.readAllLines(fichier())) { if (lues.size() >= LUES) break; lues.add(Integer.parseInt(s.trim())); } } catch (Exception e) { /* premier passage, ou fichier abîmé : tout est à relire */ }
		return lues;
	}
	static void oublier() { HISTOIRE.clear(); }
	private static void dit(String qui, String texte, boolean moi) { HISTOIRE.addLast(new Dit(qui, texte, moi)); if (HISTOIRE.size() > 80) HISTOIRE.removeFirst(); }
	private String brut() { StringBuilder b = new StringBuilder(); for (Lettre l : lettres) b.append(l.c); return b.toString(); }
	/** La réplique est lue jusqu'au bout. */
	private void noter() {
		if (notee) return;
		notee = true;
		int h = (nom + "|" + brut()).hashCode();
		java.util.LinkedHashSet<Integer> l = lues();
		if (!l.add(h)) return;
		if (l.size() > LUES) l.remove(l.iterator().next());
		StringBuilder b = new StringBuilder();
		for (int i : l) b.append(i).append('\n');
		try { java.nio.file.Files.writeString(fichier(), b.toString()); } catch (Exception e) { ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra-lu.txt : {}", e.toString()); }
	}

	EcranDialogue(JsonObject d) { super("dialogue", d); lire(d); }

	/** Une conversation est à l'écran : le reste de l'interface s'efface. */
	static boolean la() { return Minecraft.getInstance().gui.screen() instanceof EcranDialogue; }

	private static final java.util.regex.Pattern TOUCHE = java.util.regex.Pattern.compile("\\{touche:([a-z_]{1,24})}");
	/** « {touche:profil} » : la touche qu'il a choisie, écrite comme sur son clavier (Z devient W sur un clavier français). */
	private static String touches(String s) { return s.indexOf('{') < 0 ? s : TOUCHE.matcher(s).replaceAll(m -> java.util.regex.Matcher.quoteReplacement(net.minecraft.network.chat.Component.keybind("key.elyndra." + m.group(1)).getString())); }
	@Override
	void lire(JsonObject d) {
		int j = nombre(d, "j", 0, Integer.MAX_VALUE);
		String n = mot(d, "nom", 80), r = mot(d, "role", 80), c = mot(d, "cadre", 20), so = d.has("son") ? mot(d, "son", 80) : "";
		if (so.startsWith("minecraft:")) so = so.substring(10);
		if (!so.matches("[a-z0-9_./]*")) throw new IllegalStateException("son");
		double h = d.has("hauteur") ? d.get("hauteur").getAsDouble() : 1.8, v = d.has("vite") ? d.get("vite").getAsDouble() : 30;
		if (!(h > 0 && h < 4) || !(v >= 4 && v <= 400)) throw new IllegalStateException("voix");
		int to = nombre(d, "toutes", 1, 60, 3);
		List<Lettre> l = new ArrayList<>();
		for (JsonElement x : liste(d, "texte", 200)) {
			JsonArray a = x.getAsJsonArray();
			String s = touches(a.get(0).getAsString()).replace("§", "");
			int co = a.get(1).getAsInt(), al = a.get(2).getAsInt();
			if (l.size() + s.length() > 4000) throw new IllegalStateException("trop long");
			int q = co < 0 ? (al & 2) != 0 ? 0xFFC9D6E4 : 0xFFFFFFFF : lisible(0xFF000000 | co);
			for (int i = 0; i < s.length(); i++) l.add(new Lettre(s.charAt(i), q, (al & 1) != 0));
		}
		List<Reponse> re = new ArrayList<>();
		for (JsonElement x : liste(d, "choix", 40)) { JsonObject o = x.getAsJsonObject(); String si = mot(o, "s", 20); re.add(new Reponse(mot(o, "t", 300), Tera.connu(si) ? si : "bulle")); }
		Quete q = d.get("quete") instanceof JsonObject o ? quete(o) : null;
		boolean ve = oui(d, "verrou"), su = oui(d, "suite");
		// tout est lu
		nom = n; role = r; cadre = Cadre.connu(c) ? c : ""; hauteur = h; vite = v; toutes = to; son = so.isEmpty() ? "block.note_block.hat" : so;
		choix = List.copyOf(re); quete = q; verrou = ve; suite = su;
		demandee = -1; partA = 0;
		if (j == jeton) return;
		jeton = j; dite = false; lettres = l; mesure = -1; page = 0; ici = 0; ecrites = 0; sonne = 0; finie = 0; arrive = 0; notee = false;
		connue = lues().contains((nom + "|" + brut()).hashCode());
		if (!connue) passe = false;                                                                // on ne passe jamais ce qu'il n'a pas encore lu
		dit(nom, brut(), false);
	}
	private static Quete quete(JsonObject o) {
		List<But> b = new ArrayList<>();
		for (JsonElement x : liste(o, "buts", 12)) { JsonArray a = x.getAsJsonArray(); String s = a.get(0).getAsString(); if (s.length() > 300) throw new IllegalStateException("but"); b.add(new But(s.replace("§", ""), Math.max(0, a.get(1).getAsInt()), Math.max(1, a.get(2).getAsInt()))); }
		List<Gain> g = new ArrayList<>();
		for (JsonElement x : liste(o, "gains", 40)) { JsonObject z = x.getAsJsonObject(); g.add(new Gain(mot(z, "g", 20), mot(z, "n", 200), somme(z, "q"), Apparence.lire(z.get("v")))); }
		return new Quete(mot(o, "n", 120), nombre(o, "g", 0, 2), mot(o, "texte", 600), List.copyOf(b), List.copyOf(g), oui(o, "rendre"), oui(o, "surprise"));
	}
	/** Une couleur trop sombre pour ce fond est éclaircie : on doit toujours pouvoir lire. */
	private static int lisible(int c) {
		double k = (.299 * (c >> 16 & 255) + .587 * (c >> 8 & 255) + .114 * (c & 255)) / 255;
		return k >= .62 ? c : Suivi.melange(c, 0xFFFFFFFF, Math.min(.8, (.62 - k) / Math.max(.05, 1 - k)));
	}

	// ------------------------------------------------------------------ gestes

	private int pages() { return Math.max(1, Math.ceilDiv(lignes.size(), LIGNES)); }
	private int lettresPage() { int n = 0; for (int i = page * LIGNES; i < Math.min(lignes.size(), (page + 1) * LIGNES); i++) for (Mots m : lignes.get(i)) n += m.n; return n; }
	private boolean ecrite() { return mesure >= 0 && ecrites >= lettresPage(); }
	/** Les réponses sont là, et depuis assez longtemps pour qu'un appui qui traîne n'en prenne aucune. */
	private boolean pret() { return ecrite() && page == pages() - 1 && finie > 0 && Echange.maintenant() - finie > 260 && demandee < 0; }

	/** Espace, Entrée, un clic à côté : finir d'écrire, tourner la page, passer à la suite. choisir : ou prendre la réponse choisie. */
	private void avancer(boolean choisir) {
		if (mesure < 0 || partA > 0) return;
		if (!ecrite()) { if (!verrou) { ecrites = lettresPage(); sonne = Integer.MAX_VALUE; } return; }
		if (page < pages() - 1) { page++; ecrites = 0; sonne = 0; finie = 0; Echange.clic(1.4F); return; }
		if (!pret()) return;
		if (choix.isEmpty()) prendre(-1); else if (choisir) prendre(ici);
	}
	private void prendre(int i) {
		if (!pret() || i >= choix.size() || i < 0 != choix.isEmpty() || !demander("choisir", "j", String.valueOf(jeton), "i", String.valueOf(i))) return;
		if (i >= 0) dit("", choix.get(i).texte, true);
		demandee = Math.max(0, i); demandeA = Echange.maintenant();
		Echange.clic(1.2F);
	}
	/** Passer ce qu'il a déjà lu : les répliques défilent jusqu'à la première réponse à donner, ou la première qu'il ne connaît pas. */
	private void passer() { if (!connue || verrou || passe || !choix.isEmpty() && page == pages() - 1) return; passe = true; Echange.clic(1.3F); }
	private void relire(boolean oui) { if (relire == oui) return; relire = oui; monte = 0; Echange.clic(oui ? 1.2F : .9F); }
	private void viser(int i) { if (i == ici || i < 0 || i >= choix.size() || !pret()) return; ici = i; Echange.clic(1.6F); }
	/** On demande à partir ; s'il ne répond pas, un second appui ferme quand même. */
	private void partir() {
		if (verrou) { Echange.clic(.6F); return; }
		long t = Echange.maintenant();
		if (partA > 0 && t - partA > 1500) { super.onClose(); return; }
		if (partA == 0 && demander("partir")) partA = t;
	}
	@Override public void onClose() { partir(); }
	@Override boolean ailleurs() { if (relire) relire(false); else avancer(false); return true; }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_H) { relire(!relire); return true; }
		if (relire) {
			if (c == GLFW.GLFW_KEY_ESCAPE) relire(false);
			else if (c == GLFW.GLFW_KEY_UP || c == GLFW.GLFW_KEY_DOWN) monte += c == GLFW.GLFW_KEY_UP ? 2 : -2;
			return true;
		}
		if (c == GLFW.GLFW_KEY_P) { passer(); return true; }
		if (c == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keySprint.matches(k)) { partir(); return true; }
		if (c == GLFW.GLFW_KEY_SPACE || c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) { if (lachee) { lachee = false; avancer(true); } return true; }
		int n = c >= GLFW.GLFW_KEY_1 && c <= GLFW.GLFW_KEY_9 ? c - GLFW.GLFW_KEY_1 : c >= GLFW.GLFW_KEY_KP_1 && c <= GLFW.GLFW_KEY_KP_9 ? c - GLFW.GLFW_KEY_KP_1 : -1;
		if (n >= 0) { if (n < choix.size() && pret()) { ici = n; prendre(n); } return true; }
		boolean haut = c == GLFW.GLFW_KEY_UP || minecraft.options.keyUp.matches(k), bas = c == GLFW.GLFW_KEY_DOWN || minecraft.options.keyDown.matches(k);
		if (haut || bas) { tourner(haut ? -1 : 1); return true; }
		return true;                                                                 // aucune autre touche n'ouvre ni ne ferme rien pendant qu'on parle
	}
	@Override public boolean keyReleased(KeyEvent k) { int c = k.key(); if (c == GLFW.GLFW_KEY_SPACE || c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) lachee = true; return super.keyReleased(k); }
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (relire) monte += v * 3; else if (v != 0) tourner(v > 0 ? -1 : 1); return true; }
	private void tourner(int d) { if (choix.size() > 1) viser(Math.floorMod(ici + d, choix.size())); }

	// ------------------------------------------------------------------ mise en lignes

	private static double large(StringBuilder b, boolean gras) { return Tera.large(b.toString(), gras ? DITGRAS : DIT); }
	private void couper(int w) {
		mesure = w;
		List<List<Mots>> l = new ArrayList<>();
		List<Lettre> ligne = new ArrayList<>(), mot = new ArrayList<>();
		double x = 0;
		for (int i = 0; i <= lettres.size(); i++) {
			char c = i == lettres.size() ? '\n' : lettres.get(i).c;
			if (c != ' ' && c != '\n') { mot.add(lettres.get(i)); continue; }
			double lm = largeur(mot);
			if (!ligne.isEmpty() && x + lm > w) { l.add(mots(ligne)); ligne.clear(); x = 0; }
			ligne.addAll(mot); x += lm; mot.clear();
			if (c == '\n') { if (!ligne.isEmpty()) l.add(mots(ligne)); ligne.clear(); x = 0; }
			else if (!ligne.isEmpty()) { ligne.add(lettres.get(i)); x += largeur(List.of(lettres.get(i))); }
		}
		lignes = l;
		page = Math.min(page, pages() - 1);
	}
	private static double largeur(List<Lettre> l) { double w = 0; for (Mots m : mots(l)) w += Tera.large(m.s, m.gras ? DITGRAS : DIT); return w; }
	private static List<Mots> mots(List<Lettre> l) {
		List<Mots> r = new ArrayList<>();
		StringBuilder b = new StringBuilder();
		for (int i = 0; i < l.size(); i++) {
			Lettre a = l.get(i);
			b.append(a.c);
			if (i + 1 == l.size() || l.get(i + 1).couleur != a.couleur || l.get(i + 1).gras != a.gras) { r.add(new Mots(b.toString(), a.couleur, a.gras, b.length())); b.setLength(0); }
		}
		return r;
	}

	// ------------------------------------------------------------------ dessin

	@Override protected boolean toutEcran() { return true; }
	/** Un dégradé doux du haut vers le bas, en quelques bandes. */
	private static void ombre(GuiGraphicsExtractor g, int le, int y0, int y1, double a, double b) {
		int n = 6;
		for (int i = 0; i < n; i++) {
			double u = i / (double) n, v = (i + 1) / (double) n, p = a + (b - a) * u * u * (3 - 2 * u), q = a + (b - a) * v * v * (3 - 2 * v);
			g.fillGradient(0, y0 + (int) ((y1 - y0) * u), le, y0 + (int) ((y1 - y0) * v), (int) (p * 255) << 24 | 0x060A12, (int) (q * 255) << 24 | 0x060A12);
		}
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		long t = Echange.maintenant();
		if (!dite) { dite = true; Menus.demander(menu, "vu", new JsonObject()); }                 // il sait que la fenêtre est venue ; sinon, il reprend l'ancien panneau
		if (arrive == 0) arrive = t;
		double dt = image == 0 ? .016 : Math.clamp((t - image) / 1000.0, 0, .25);
		image = t;
		if (demandee >= 0 && t - demandeA > 1800) demandee = -1;                                   // pas de réponse : on peut redemander
		if (partA > 0 && t - partA > 6000) partA = 0;
		int x = p(MARGE), bx = le - p(DROITE) - p(BOUTON), tw = Math.min(p(TEXTE), le - 2 * x);
		if (mesure != tw) couper(tw);

		ombre(g, le, 0, p(96), .8, 0);
		ombre(g, le, he - p(395), he - p(205), 0, .86);
		ombre(g, le, he - p(205), he, .86, .98);

		// lui
		int by = he - p(268);
		int pn = Tera.large(nom, NOM) <= tw - p(180) ? NOM : GRAND, nl = texte(g, court(nom, pn, tw), pn, x, by, TITRE);
		if (!role.isEmpty()) texte(g, court(role, Suivi.BUT, tw - nl - p(20)), Suivi.BUT, x + nl + p(20), by + p(7), 0xFFC6D6E4);
		int fy = he - p(236);
		if (cadre.isEmpty()) for (int i = 0; i < 48; i++) Suivi.rect(g, x + tw * i / 48, fy + p(6), tw / 48 + 1, Suivi.trait(2), (int) (255 * Math.pow(1 - i / 48.0, 1.5)) << 24 | 0xE6B95A);
		else Cadre.filet(g, cadre, x, fy, tw);

		// ce qu'il dit
		int n = lettresPage();
		if (ecrites < n && t - arrive > 120) {
			ecrites = Math.min(n, ecrites + vite * dt);
			if ((int) ecrites >= sonne) { Sons.jouer(son, .22, hauteur * (.96 + .08 * Math.random())); sonne = (int) ecrites + toutes; }
		}
		if (passe && page == pages() - 1 && !choix.isEmpty()) passe = false;
		if (passe && ecrites < n) { ecrites = n; sonne = Integer.MAX_VALUE; }
		if (ecrites >= n && finie == 0) finie = t;
		if (ecrites >= n && page == pages() - 1) noter();
		if (passe && t - finie > 280) { if (page < pages() - 1) { page++; ecrites = 0; finie = 0; n = lettresPage(); } else if (pret()) avancer(false); }
		int reste = (int) ecrites, ty = he - p(182);
		for (int i = page * LIGNES; i < Math.min(lignes.size(), (page + 1) * LIGNES) && reste > 0; i++, ty += p(41)) {
			int xx = x;
			for (Mots m : lignes.get(i)) {
				if (reste <= 0) break;
				String s = reste >= m.n ? m.s : m.s.substring(0, reste);
				texte(g, s, m.gras ? DITGRAS : DIT, xx, ty, m.couleur);
				xx += Tera.large(m.s, m.gras ? DITGRAS : DIT);
				reste -= m.n;
			}
		}
		boolean fini = ecrite(), derniere = page == pages() - 1;
		if (fini && (!derniere || choix.isEmpty())) {                                             // il y a une suite : une petite flèche qui bat
			int fx = x + tw - p(16), f = he - p(66) + (Ambiance.bouge() ? (int) (p(4) * Math.sin(t / 220.0)) : 0), q = Math.max(1, p(2));
			for (int i = 0; i < 6; i++) Suivi.rect(g, fx - (6 - i) * q, f + i * q, 2 * (6 - i) * q, q, OR);
		}
		touches(g, x, he - p(38), fini, derniere);
		if (relire) histoire(g, x, p(70), Math.min(tw, bx - x - p(24)), he - p(312) - p(70));

		// ce qu'on peut répondre
		if (choix.isEmpty()) { if (quete != null && fini && derniere) quete(g, quete, bx, he - p(330), p(BOUTON)); return; }
		if (!fini || !derniere) return;
		int[] h = new int[choix.size()];
		int tout = 0, lw = p(BOUTON) - p(66) - p(52);
		List<List<String>> textes = new ArrayList<>();
		for (int i = 0; i < h.length; i++) { textes.add(Suivi.couper(choix.get(i).texte, Suivi.GRAS, lw, 2)); h[i] = textes.get(i).size() > 1 ? p(HAUT + 18) : p(HAUT); tout += h[i] + (i > 0 ? p(ECART) : 0); }
		int bas = he - p(312), y = bas - tout, y0 = p(100);
		// trop de réponses pour cet écran : la liste suit celle qu'on regarde
		if (y < y0) { int avant = 0; for (int i = 0; i < ici; i++) avant += h[i] + p(ECART); y = Math.clamp(y0 + (bas - y0) / 2 - avant - h[ici] / 2, bas - tout, y0); }
		int premier = y;
		for (int i = 0; i < h.length; i++) {
			if (y + h[i] > y0 - p(60) && y < bas + p(8)) reponse(g, i, textes.get(i), bx, y, p(BOUTON), h[i], t);
			y += h[i] + p(ECART);
		}
		if (quete != null) quete(g, quete, bx, premier - p(14), p(BOUTON));
	}

	private void reponse(GuiGraphicsExtractor g, int i, List<String> l, int x, int y, int w, int h, long t) {
		double k = Ambiance.bouge() ? 1 - Math.pow(1 - Math.clamp((t - finie - 45 * i) / 240.0, 0, 1), 3) : 1;
		if (k <= 0) return;
		boolean sur = zone("reponse." + i, x, y, w, h, () -> { ici = i; prendre(i); });
		if (sur && (mx != vx || my != vy)) { vx = mx; vy = my; viser(i); }
		boolean la = i == ici, prise = demandee == i;
		double v = Voile.mettre(Voile.part() * k * (demandee >= 0 && !prise ? .45 : 1));
		try {
			x += (int) ((1 - k) * p(46));
			int c = la ? 0x6E5118 : 0x08101C;
			for (int q = 0; q < 12; q++) { double a = la ? .96 - .5 * q / 11.0 : .9 - .32 * q / 11.0; Suivi.rect(g, x + w * q / 12, y, w * (q + 1) / 12 - w * q / 12, h, (int) (255 * a) << 24 | c); }
			Suivi.rect(g, x, y, Suivi.trait(la ? 4 : 2), h, la ? OR : 0xFF5B8FB8);
			if (la) { trait(g, x, y, w, Suivi.trait(1), 0xD0FFD772); trait(g, x, y + h - Suivi.trait(1), w, Suivi.trait(1), 0xD0FFD772); }
			int mi = y + h / 2;
			signe(g, choix.get(i).signe, x + p(35), mi, 24, choix.get(i).signe.equals("quete") ? 0xFFFFC23A : la ? 0xFFFFE9B0 : 0xFF9CC3E4);
			for (int q = 0; q < l.size(); q++) texte(g, l.get(q), la ? Suivi.GRAS : Suivi.BUT, x + p(64), mi + (l.size() == 1 ? 0 : (2 * q - 1) * p(12)), la ? 0xFFFFF3CF : 0xFFF0F4FA);
			if (i < 9) touche(g, String.valueOf(i + 1), x + w - p(46), mi, p(28));
		} finally { Voile.mettre(v); }
	}
	private double vx, vy;
	private static int touche(GuiGraphicsExtractor g, String s, int x, int mi, int mini) {
		int w = Math.max(mini, Tera.large(s, Suivi.LETTRE) + p(16)), h = p(28);
		Suivi.rect(g, x, mi - h / 2, w, h, 0xA0000000);
		cadre(g, x, mi - h / 2, w, h, Suivi.trait(1), 0xA0B9C8D8);
		centre(g, s, Suivi.LETTRE, x + w / 2, mi, 0xFFFFFFFF);
		return w;
	}
	private void touches(GuiGraphicsExtractor g, int x, int mi, boolean fini, boolean derniere) {
		if (verrou && !fini) return;
		x = aide(g, x, mi, tr("dialogue.espace"), tr(!fini ? "dialogue.passer" : derniere && !choix.isEmpty() ? "dialogue.choisir" : derniere && !suite ? "dialogue.finir" : "dialogue.suite"));
		if (fini && derniere && choix.size() > 1) x = aide(g, x, mi, tr("dialogue.molette"), tr("dialogue.changer"));
		if (connue && !verrou && !passe && !(derniere && !choix.isEmpty())) x = bouton(g, "passer", x, mi, "P", tr("dialogue.sauter"), this::passer);
		x = bouton(g, "historique", x, mi, "H", tr("dialogue.historique"), () -> relire(!relire));
		if (!verrou) {
			String s = minecraft.options.keySprint.getTranslatedKeyMessage().getString();
			bouton(g, "partir", x, mi, s, tr("dialogue.partir"), this::partir);
		}
	}
	private int bouton(GuiGraphicsExtractor g, String cle, int x, int mi, String s, String mot, Runnable quoi) { int f = aide(g, x, mi, s, mot); zone(cle, x, mi - p(16), f - p(20) - x, p(32), quoi); return f; }
	/** Ce qui s'est dit, le plus récent en bas ; la molette remonte. */
	private void histoire(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Suivi.rect(g, x, y, w, h, 0xF2080F1A);
		cadre(g, x, y, w, h, Suivi.trait(1), 0xFF8A6A2C);
		Suivi.rect(g, x, y, w, Suivi.trait(3), OR);
		texte(g, tr("dialogue.historique"), GRAND, x + p(24), y + p(32), TITRE);
		int m = p(24), l0 = p(26), haut = y + p(62), place = (y + h - p(16) - haut) / l0;
		List<Runnable> r = new ArrayList<>();
		int[] yy = { 0 };
		for (Dit d : HISTOIRE) {
			int dx = d.moi ? p(36) : 0, c = d.moi ? 0xFFFFE08A : 0xFFF0F4FA;
			if (!d.moi) r.add(() -> texte(g, court(d.qui, Suivi.GRAS, w - 2 * m), Suivi.GRAS, x + m, yy[0], TITRE));
			boolean un = true;
			for (String p : d.texte.split("\n")) for (String s : Suivi.couper(p, Suivi.BUT, w - 2 * m - dx, 40)) {
				boolean premier = un && d.moi;
				un = false;
				r.add(() -> { if (premier) signe(g, "bulle", x + m + p(14), yy[0], 18, 0xFFFFC23A); texte(g, s, Suivi.BUT, x + m + dx, yy[0], c); });
			}
			r.add(() -> {});
		}
		if (!r.isEmpty()) r.removeLast();
		int max = Math.max(0, r.size() - place);
		monte = Math.clamp(monte, 0, max);
		int de = max - (int) monte;
		for (int i = de; i < Math.min(r.size(), de + place); i++) { yy[0] = haut + (i - de) * l0 + l0 / 2; r.get(i).run(); }
		if (max > 0) { int bh = h - p(76), t = Math.max(p(24), bh * place / r.size()); Suivi.rect(g, x + w - p(12), haut, p(4), bh, 0x50FFFFFF); Suivi.rect(g, x + w - p(12), haut + (bh - t) * de / max, p(4), t, OR); }
	}
	private static int aide(GuiGraphicsExtractor g, int x, int mi, String s, String mot) { x += touche(g, s, x, mi, p(28)) + p(9); return x + texte(g, mot, Suivi.FIN, x, mi, 0xFFD2DDE8) + p(24); }

	/** La quête dont il parle, posée au-dessus des réponses : ce qu'il y a à faire, ce qu'on y gagne. bas : là où elle s'arrête. */
	private void quete(GuiGraphicsExtractor g, Quete q, int x, int bas, int w) {
		int m = p(22), iw = w - 2 * m, haut = p(24), c = GENRES[q.genre];
		// ce qui tient : d'abord les récompenses et les objectifs, puis l'histoire
		int gains = q.surprise ? 1 : Math.min(q.gains.size(), 6), cases = p(46) + p(7), hg = gains == 0 ? 0 : p(38) + (q.surprise ? 1 : Math.ceilDiv(gains, 2)) * cases;
		List<List<String>> buts = new ArrayList<>();
		int hb = 0;
		for (But b : q.buts) { List<String> l = Suivi.couper(b.texte, Suivi.BUT, iw - p(26) - (b.total > 1 ? p(70) : 0), 2); buts.add(l); hb += l.size() * p(24) + p(6); }
		if (hb > 0) hb += p(38);
		if (q.rendre) hb = p(38);
		List<String> dit = List.of();
		int fixe = p(92) + hg + hb + p(16), libre = bas - haut - fixe;
		for (int n = 3; n > 0 && dit.isEmpty(); n--) if (libre >= n * p(25) + p(8)) dit = Suivi.couper(q.texte, Suivi.BUT, iw, n);
		int h = fixe + (dit.isEmpty() ? 0 : dit.size() * p(25) + p(8)), y = bas - h;
		if (y < p(4)) { y = p(4); }
		double k = Ambiance.bouge() ? Math.clamp((Echange.maintenant() - finie) / 260.0, 0, 1) : 1, v = Voile.mettre(Voile.part() * k);
		try {
			Suivi.rect(g, x, y, w, bas - y, 0xE80A121E);
			cadre(g, x, y, w, bas - y, Suivi.trait(1), 0xFF8A6A2C);
			Suivi.rect(g, x, y, w, Suivi.trait(3), OR);
			int yy = y + p(28);
			texte(g, tr("dialogue.genre" + q.genre), Suivi.LETTRE, x + m, yy, c);
			texte(g, court(q.nom, GRAND, iw), GRAND, x + m, yy += p(33), TITRE);
			yy += p(36);
			for (String s : dit) { texte(g, s, Suivi.BUT, x + m, yy, 0xFFD9E3EE); yy += p(25); }
			if (!dit.isEmpty()) yy += p(8);
			if (q.rendre) { signe(g, "coche", x + m + p(9), yy, 18, 0xFF7BE39A); texte(g, tr("dialogue.toutfait"), Suivi.GRAS, x + m + p(28), yy, 0xFF9BEFB4); yy += p(38); }
			else if (hb > 0) {
				texte(g, tr("dialogue.afaire"), Suivi.GRAS, x + m, yy, TITRE); yy += p(32);
				for (int i = 0; i < buts.size() && yy < bas - p(12); i++) {
					But b = q.buts.get(i);
					boolean fait = b.fait >= b.total;
					if (fait) signe(g, "coche", x + m + p(8), yy, 18, 0xFF7BE39A); else { int r = p(9); cadre(g, x + m + p(8) - r / 2, yy - r / 2, r, r, Suivi.trait(2), c); }
					if (b.total > 1) droite(g, b.fait + " / " + b.total, Suivi.GRAS, x + w - m, yy, fait ? 0xFF9BEFB4 : ORCLAIR);
					for (String s : buts.get(i)) { texte(g, s, Suivi.BUT, x + m + p(26), yy, fait ? 0xFFA9BBC8 : 0xFFFFFFFF); yy += p(24); }
					yy += p(6);
				}
				yy += p(6);
			}
			if (gains == 0) return;
			texte(g, tr("dialogue.gains"), Suivi.GRAS, x + m, yy, TITRE); yy += p(20);
			if (q.surprise) { signe(g, "coffre", x + m + p(14), yy + p(20), 24, OR); texte(g, tr("dialogue.surprise"), Suivi.BUT, x + m + p(38), yy + p(20), 0xFFD9E3EE); return; }
			int cw = (iw - p(8)) / 2, ch = p(46);
			for (int i = 0; i < gains; i++) {
				Gain z = q.gains.get(i);
				int cx = x + m + i % 2 * (cw + p(8)), cy = yy + i / 2 * cases, mi = cy + ch / 2;
				Suivi.rect(g, cx, cy, cw, ch, 0x78101E30); cadre(g, cx, cy, cw, ch, Suivi.trait(1), 0xFF33506E);
				if (i == gains - 1 && q.gains.size() > gains) { centre(g, tr("dialogue.encore", q.gains.size() - gains + 1), Suivi.BUT, cx + cw / 2, mi, 0xFFD9E3EE); break; }
				String s;
				switch (z.sorte) {
					case "or" -> { piece(g, cx + p(26), mi, 30); s = argent(z.nombre); }
					case "xp" -> { Dessins.objet(g, "elyndra:jq_xp", cx + p(26), mi, 30, false); s = z.nombre == 0 ? tr("dialogue.sansxp") : tr("dialogue.xp", argent(z.nombre)); }
					case "niveau" -> { Dessins.objet(g, "elyndra:jq_xp", cx + p(26), mi, 30, false); s = "+ " + z.nombre; }
					case "titre" -> { Dessins.objet(g, "elyndra:jq_titre", cx + p(26), mi, 30, false); s = z.nom; }
					default -> { if (z.v.vide()) signe(g, "coffre", cx + p(26), mi, 24, OR); else z.v.dessiner(g, cx + p(26), mi, 30); s = (z.nombre > 1 ? z.nombre + " × " : "") + z.nom; }
				}
				List<String> l = Suivi.couper(s, Suivi.FIN, cw - p(56), 2);
				for (int j = 0; j < l.size(); j++) texte(g, l.get(j), Suivi.FIN, cx + p(49), mi + (l.size() == 1 ? 0 : (2 * j - 1) * p(10)), 0xFFFFFFFF);
			}
		} finally { Voile.mettre(v); }
	}
	/** Pour les essais : jeton, réponse regardée, page, tout est écrit, prêt à répondre. */
	String essai() { return jeton + "|" + ici + "|" + page + "/" + pages() + "|" + ecrite() + "|" + pret() + "|" + nom + "|" + relire + "|" + connue + "|" + passe + "|" + HISTOIRE.size(); }
}
