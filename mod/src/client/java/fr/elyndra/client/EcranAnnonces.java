package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La Boutique des aventuriers : un tableau de bois où les fiches des joueurs sont épinglées, celles qu'on y accroche soi-même, et ce qui attend d'être récupéré.
 * Une fiche achetée reçoit son tampon et tombe ; une fiche neuve vient s'épingler. Serveur : ElyndraPNJ, AventuriersMod (il revérifie tout).
 */
final class EcranAnnonces extends EcranEtal {
	private static final int L = 1320, H = 700, RECHERCHE = 40;
	private static final String[] CATEGORIES = { "toutes", "armes", "armures", "ressources", "potions", "nourriture", "meubles", "divers" }, ONGLETS = { "annonces", "miennes", "recuperer" };
	private static final int ENCRE = 0xFFF4E6C8, ENCREPALE = 0xFFCDB68E, ROUGE = 0xFFFF9C86;
	/** fin : le temps qu'il lui reste, à la réception. origine, de : d'où vient un objet à récupérer. */
	private record Fiche(int i, Objet o, int n, long prix, long net, String de, boolean mienne, long fin, String origine) {}
	/** Une fiche qui s'en va : où elle était, et si elle vient d'être achetée. */
	private record Chute(Fiche f, double x, double y, int w, int h, boolean vendu, long t0) {}

	/** Ce que le joueur veut voir ; le serveur le rejoint. */
	private String onglet = "annonces", cat = "toutes", q = "";
	private int tri, page, pageR;
	/** Ce que montrent les fiches reçues, et le numéro de la dernière demande de vue. */
	private String recue = "", voulue = "";
	private int vue;
	private long vueA, tapeA, recu;

	private List<Fiche> fiches = List.of();
	private int pages = 1, total, miennes, max = 10, aRecuperer;
	private double taxe, du;
	private long duree, prixMin = 1, prixMax = 1_000_000, prixDefaut = 10;
	private Map<Integer, String> non = Map.of();
	private Map<Integer, Double> moins = Map.of();

	/** La fiche choisie, dans chaque onglet ; la case du sac à vendre. */
	private int choix = -1, slot = -1, haut;
	private long prix = 10;
	/** 0 : rien ne s'écrit, 1 : la recherche, 2 : le prix. */
	private int champ;
	/** Le champ du prix vient de s'ouvrir : le premier chiffre remplace l'ancien prix. */
	private boolean prixNeuf;
	private @Nullable Fiche achete;
	private String sur = "";
	private long surA;

	EcranAnnonces(JsonObject d) { super("aventuriers", d); lire(d); prix = prixDefaut; }

	private static String de(String cle, Object... a) { return tr("aventuriers." + cle, a); }
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/annonces_" + n + ".png"); }

	// ------------------------------------------------------------------ lecture

	/** Un objet du jeu porte le nom que son dessin complet lui donne (« Potion de soin », pas « Potion »). */
	private static Objet nomme(Objet o, JsonObject x) { return mot(x, "nom", 200).isEmpty() && !o.bulle().isEmpty() ? new Objet(o.bulle().getHoverName().getString(), o.v(), o.bulle(), o.quete()) : o; }
	private static Fiche fiche(JsonObject x) {
		return new Fiche(nombre(x, "i", 0, 99_999), nomme(objet(x), x), nombre(x, "n", 1, 999), x.has("prix") ? somme(x, "prix") : 0, x.has("net") ? somme(x, "net") : 0, mot(x, "de", 40), oui(x, "mienne"),
			x.has("fin") ? somme(x, "fin") : x.has("depuis") ? somme(x, "depuis") : 0, mot(x, "origine", 20));
	}

	@Override
	void lire(JsonObject d) {
		int j = nombre(d, "jeton", 0, Integer.MAX_VALUE), v = nombre(d, "v", 0, Integer.MAX_VALUE), nm = nombre(d, "nmiennes", 0, 9999), mx = nombre(d, "max", 1, 9999), nr = nombre(d, "nrecuperer", 0, 99_999), t = nombre(d, "tri", 0, 2), pg = nombre(d, "page", 0, 99_999, 0), pgs = nombre(d, "pages", 1, 99_999, 1), tot = nombre(d, "total", 0, 999_999, 0);
		String o = mot(d, "onglet", 20), c = mot(d, "cat", 20), cherche = mot(d, "q", RECHERCHE);
		if (!List.of(ONGLETS).contains(o) || !List.of(CATEGORIES).contains(c)) throw new IllegalStateException("onglet");
		double b = montant(d, "bourse"), tx = montant(d, "taxe"), doit = d.has("du") ? montant(d, "du") : 0;
		long dr = somme(d, "duree"), pmin = d.has("prixmin") ? somme(d, "prixmin") : prixMin, pmax = d.has("prixmax") ? somme(d, "prixmax") : prixMax, pdef = d.has("prixdefaut") ? somme(d, "prixdefaut") : prixDefaut;
		List<Fiche> l = new ArrayList<>();
		for (JsonElement x : liste(d, "fiches", 60)) l.add(fiche(x.getAsJsonObject()));
		Map<Integer, String> nn = new HashMap<>();
		Map<Integer, Double> mo = new HashMap<>();
		if (d.get("non") instanceof JsonObject x) for (String k : x.keySet()) nn.put(Integer.parseInt(k), mot(x, k, 200));
		if (d.get("moins") instanceof JsonObject x) for (String k : x.keySet()) mo.put(Integer.parseInt(k), montant(x, k));
		Set<Integer> partis = new HashSet<>();
		for (JsonElement x : liste(d, "partis", 60)) partis.add(x.getAsInt());
		String quoi = "";
		int fi = -1, fn = 0;
		double ft = 0;
		Objet fo = Objet.RIEN;
		if (d.has("fait")) { JsonObject f = d.getAsJsonObject("fait"); quoi = mot(f, "quoi", 20); fi = nombre(f, "i", -1, 99_999); fn = nombre(f, "n", 0, 99_999); ft = montant(f, "total"); if (f.get("objet") instanceof JsonObject x) fo = nomme(objet(x), x); }

		Personnage pe = d.has("qui3d") ? Personnage.lire(d, "") : personne;
		// tout est lu : on range
		personne = pe;
		if (pe != null && (quoi.equals("achete") || quoi.equals("vente"))) pe.affaire(quoi.equals("achete"));
		if (j != jeton) { libre(); sur = ""; }
		jeton = j; bourse = b; taxe = tx; miennes = nm; max = mx; aRecuperer = nr; duree = dr;
		if (v < vue || !voulue.isEmpty() && !voulue.equals(demande())) return;   // une réponse à une demande dépassée, ou il veut déjà voir autre chose : la bonne arrive
		long ici = Echange.maintenant();
		boolean memes = recue.equals(cle(o, c, t, cherche, pg));
		if (fi >= 0 && (quoi.equals("achete") || quoi.equals("retire") || quoi.equals("pris"))) tomber(fi, quoi.equals("achete"), ici);
		if (memes) for (int k : partis) if (k != fi) tomber(k, false, ici);
		if (!memes && quoi.isEmpty() && partis.isEmpty()) places.clear();
		fiches = l; pages = pgs; total = tot; non = nn; moins = mo; du = doit; prixMin = Math.max(1, pmin); prixMax = Math.max(prixMin, pmax); prixDefaut = pdef; recu = ici;
		onglet = o; cat = c; tri = t; if (!q.strip().equals(cherche)) q = cherche; if (o.equals("recuperer")) pageR = pg; else if (o.equals("annonces")) page = pg;
		recue = cle(o, c, t, cherche, pg); voulue = demande();
		switch (quoi) {
			case "achete" -> { achete = new Fiche(fi, fo, Math.max(1, fn), Math.round(ft), 0, "", false, 0, ""); reussi(""); taire(); Sons.jouer("ui.cartography_table.take_result", .5, .8); }
			case "vente" -> { reussi(de("fait.vente")); neuves.put(fi, ici); slot = -1; prix = prixDefaut; Sons.jouer("entity.item_frame.place", .7, 1.1); }
			case "retire" -> reussi(de("fait.retire"));
			case "pris" -> reussi(de("fait.pris"));
			case "toutpris" -> reussi(de(fn > 1 ? "fait.toutpris" : "fait.pris", fn));
			default -> {}
		}
		if (achete != null && !onglet.equals("annonces")) achete = null;
		if (choisie() == null) choix = onglet.equals("miennes") || fiches.isEmpty() ? -1 : fiches.get(0).i;
		if (slot >= 0 && (pile(slot).isEmpty() || non.containsKey(slot))) slot = -1;
		haut = Math.clamp(haut, 0, Math.max(0, (fiches.size() + 4) / 5 - 2));
	}
	private static String cle(String o, String c, int t, String q, int p) { return o.equals("miennes") ? o : o.equals("recuperer") ? o + p : o + "|" + c + "|" + t + "|" + p + "|" + q; }
	private String demande() { return cle(onglet, cat, tri, q.strip(), onglet.equals("recuperer") ? pageR : page); }

	/** Demande la vue voulue quand elle n'est pas celle qu'on a ; une seule à la fois, et pas à chaque lettre. */
	private void suivre() {
		String veut = demande();
		long t = Echange.maintenant();
		if (veut.equals(recue) && veut.equals(voulue) || t - tapeA < 260 || veut.equals(voulue) && t - vueA < 900) return;
		if (!demander("voir", "onglet", onglet, "cat", cat, "tri", String.valueOf(tri), "q", q.strip(), "page", String.valueOf(page), "pager", String.valueOf(pageR), "v", String.valueOf(vue + 1))) return;
		vue++; voulue = veut; vueA = t;
	}
	private boolean arrive() { return recue.startsWith(onglet); }

	private @Nullable Fiche choisie() { for (Fiche f : fiches) if (f.i == choix) return f; return null; }
	private ItemStack pile(int s) { return minecraft.player == null || s < 0 || s > 35 ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(s); }
	private boolean vend() { return onglet.equals("miennes") && slot >= 0 && !pile(slot).isEmpty(); }
	@Override int plus() { return vend() ? Math.min(99, pile(slot).getCount()) : 0; }

	// ------------------------------------------------------------------ gestes

	private boolean certain(String quoi) {
		long t = Echange.maintenant();
		if (!sur.equals(quoi)) { sur = quoi; surA = t; taire(); Echange.clic(1.1F); return false; }
		return t - surA >= 500;
	}
	private void change() { sur = ""; taire(); Echange.clic(1.1F); }
	private void onglet(String o) {
		if (o.equals(onglet)) return;
		onglet = o; recue = ""; champ = 0; choix = -1; slot = -1; haut = 0; achete = null; fiches = List.of(); places.clear(); chutes.clear(); neuve(); change();
	}
	private void categorie(String c) { if (c.equals(cat)) return; cat = c; page = 0; achete = null; change(); }
	private void trier() { tri = (tri + 1) % 3; page = 0; change(); }
	private int page() { return onglet.equals("recuperer") ? pageR : page; }
	private void tourner(int d) {
		int a = page(), b = Math.clamp(a + d, 0, pages - 1);
		if (a == b || !demande().equals(recue)) return;
		if (onglet.equals("recuperer")) pageR = b; else page = b;
		achete = null; choix = -1; change();
	}
	private void choisir(int i) { finEcrire(); if (i == choix && achete == null && slot < 0) return; choix = i; achete = null; slot = -1; change(); }
	private void prendre(int s) {
		finEcrire();
		String x = non.get(s);
		if (x != null) { dire(x, false); return; }
		if (slot != s) { slot = s; choix = -1; prix = Math.clamp(prix, prixMin, prixMax); change(); }
		quantite(pile(s).getCount());
	}
	private void valider() {
		finEcrire();
		Fiche f = choisie();
		switch (onglet) {
			case "annonces" -> { if (achete != null) onglet("recuperer"); else if (f == null || !demande().equals(recue)) non(); else if (f.mienne) onglet("miennes"); else if (bourse + 1e-9 < f.prix) non(); else envoyer("acheter", "i", f.i); }
			case "miennes" -> {
				if (vend()) { if (miennes >= max || prix < prixMin || prix > prixMax || n > plus()) non(); else envoyer("vendre", "s", slot, "n", n, "prix", prix); }
				else if (f == null) non(); else if (certain("retirer" + f.i)) envoyer("retirer", "i", f.i);
			}
			default -> { if (f == null) non(); else envoyer("prendre", "i", f.i); }
		}
	}
	private long pas() { return minecraft.hasShiftDown() ? 100 : prix >= 1000 ? 50 : prix >= 100 ? 10 : 1; }
	private void regler(long v) { finEcrire(); long a = prix; prix = Math.clamp(v, prixMin, prixMax); if (a == prix) non(); else Echange.clic(1.1F); }
	private void finEcrire() { if (champ == 2) prix = Math.clamp(prix, prixMin, prixMax); if (champ == 1) tapeA = 0; champ = 0; }

	@Override protected boolean ecrit() { return champ != 0; }
	@Override boolean ailleurs() { finEcrire(); return true; }
	private void ajouter(String s) { for (int i = 0; i < s.length() && q.length() < RECHERCHE; i++) { char c = s.charAt(i); if (c >= ' ' && c != '§' && c != 127) q += c; } tapeA = Echange.maintenant(); page = 0; achete = null; }
	@Override
	public boolean charTyped(CharacterEvent c) {
		if (champ == 1) ajouter(c.codepointAsString());
		else if (champ == 2) { if (c.codepoint() >= '0' && c.codepoint() <= '9') { prix = Echange.chiffre(prixNeuf ? 0 : prix, c.codepoint() - '0'); prixNeuf = false; } }
		else return super.charTyped(c);
		return true;
	}
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		boolean entree = c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER;
		if (champ != 0) {
			if (c == GLFW.GLFW_KEY_ESCAPE || entree) finEcrire();
			else if (champ == 2) { if (c == GLFW.GLFW_KEY_BACKSPACE || c == GLFW.GLFW_KEY_DELETE) { prix = Echange.ecrire(prix, c); prixNeuf = false; } }
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !q.isEmpty()) { q = (k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : q.substring(0, q.offsetByCodePoints(q.length(), -1)); tapeA = Echange.maintenant(); page = 0; }
			else if (k.isPaste()) ajouter(minecraft.keyboardHandler.getClipboard());
			return true;
		}
		if (c == GLFW.GLFW_KEY_TAB) { onglet(ONGLETS[(List.of(ONGLETS).indexOf(onglet) + (minecraft.hasShiftDown() ? 2 : 1)) % 3]); return true; }
		int large = onglet.equals("miennes") ? 5 : 4, d = c == GLFW.GLFW_KEY_DOWN ? large : c == GLFW.GLFW_KEY_UP ? -large : c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : 0;
		if (d != 0) {
			if (fiches.isEmpty()) return true;
			int i = 0;
			while (i < fiches.size() && fiches.get(i).i != choix) i++;
			i = i == fiches.size() ? 0 : i + d;
			if (i >= 0 && i < fiches.size()) { choisir(fiches.get(i).i); if (large == 5) haut = Math.clamp(haut, i / 5 - 1, i / 5); }
			return true;
		}
		if (c == GLFW.GLFW_KEY_PAGE_DOWN || c == GLFW.GLFW_KEY_PAGE_UP) { tourner(c == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1); return true; }
		return super.keyPressed(k);
	}
	private int px, py, pw;
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v == 0 || moletteQuantite(v)) return true;
		int d = v > 0 ? -1 : 1;
		if (!onglet.equals("miennes")) tourner(d);
		else if (vend() && champ == 0 && dessus(px, py, pw, p(44))) regler(prix - d * pas());
		else haut = Math.clamp(haut + d, 0, Math.max(0, (fiches.size() + 4) / 5 - 2));
		return true;
	}

	// ------------------------------------------------------------------ dessin

	@Override
	void page(GuiGraphicsExtractor g, int le, int he) {
		long debut = System.nanoTime();
		suivre();
		sansQuantite();
		int w = p(L), h = p(H), marge = Cadre.epais(), x = gauche(le, w, marge), y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20), oy = y + p(60), o = p(252), oh = p(48);
		fenetre(g, x, y, w, h, OR, false);
		Cadre.tissu(g, "comptoir", x + p(92) + large(de("titre"), GRAND), x + w - p(140) - large(pieces(fonds()), Suivi.GRAS), y + Suivi.trait(2), p(58));
		Cadre.autour(g, "comptoir", x, y, w, h, Cadre.pas(), true);
		entete(g, "bulle", de("titre"), x, y, w, true);
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 3; i++) {
			String v = ONGLETS[i], nom = i == 0 ? de("annonces") : i == 1 ? de("miennes", miennes, max) : aRecuperer > 0 ? de("recupererN", aRecuperer) : de("recuperer");
			int ox = x + m + i * o, police = v.equals(onglet) ? Suivi.GRAS : Suivi.BUT, a = ox + (o - large(nom, police) - p(34)) / 2;
			boolean la = v.equals(onglet), dessus = zone("onglet." + v, ox, oy, o, oh, () -> onglet(v)), attend = i == 2 && aRecuperer > 0 && !la;
			if (la) { g.fillGradient(ox, oy, ox + o, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), o, p(3), OR); }
			if (attend) lueur(g, "halo", a + p(12), oy + oh / 2, 84, EcranFenetre.alpha(VERT, .28 + .14 * Math.sin(Echange.maintenant() / 420.0)));
			signe(g, i == 0 ? "lettreouverte" : i == 1 ? "crayon" : "coffre", a + p(12), oy + oh / 2, 24, la ? ORCLAIR : attend ? VERT : SIGNE);
			texte(g, nom, police, a + p(34), oy + oh / 2, la || dessus ? CLAIR : attend ? VERT : DOUX);
		}
		int cy = y + p(124), ch = y + h - m - cy, c = p(336), rx = x + w - m - c, bx = x + m, b = rx - p(14) - bx;
		panneau(g, rx, cy, c, ch, FIN);
		switch (onglet) {
			case "annonces" -> { rayons(g, bx, cy, p(196), ch); int a = p(210); tableau(g, bx + a, cy, b - a, ch); fiche(g, rx, cy, c, ch); }
			case "miennes" -> { miennes(g, bx, cy, b, ch); vente(g, rx, cy, c, ch); }
			default -> { attente(g, bx, cy, b, ch); aPrendre(g, rx, cy, c, ch); }
		}
		if (accompagne(le, w, marge)) personne.dessiner(g, bord(le), x, y, h, he, "comptoir", mx, my);
		temps += System.nanoTime() - debut; dessins++;
	}

	private void rayons(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		texte(g, de("categories"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		for (int i = 0; i < CATEGORIES.length; i++) {
			String c = CATEGORIES[i];
			int ry = y + p(46) + i * p(52), rh = p(46), l = w - p(24);
			boolean la = c.equals(cat), dessus = zone("cat." + c, x + p(12), ry, l, rh, () -> { finEcrire(); categorie(c); });
			rang(g, la, dessus, x + p(12), ry, l, rh);
			texte(g, court(de("cat." + c), Suivi.BUT, l - p(20)), Suivi.BUT, x + p(24), ry + rh / 2, la || dessus ? CLAIR : DOUX);
		}
	}

	/** Les planches, leur cadre, et l'ombre du haut. */
	private static void bois(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int t = p(560);
		for (int bx = x; bx < x + w; bx += t) for (int by = y; by < y + h; by += t) { int l = Math.min(t, x + w - bx), k = Math.min(t, y + h - by); g.blit(RenderPipelines.GUI_TEXTURED, image("bois"), bx, by, 0F, 0F, l, k, t, t, 0xFFFFFFFF); }
		int o = p(26);
		g.fillGradient(x, y, x + w, y + p(60), 0xA0060404, 0x00060404);
		g.fillGradient(x, y + h - o, x + w, y + h, 0x00060404, 0x80060404);
		g.nextStratum();                                                         // un trait fin posé sur plusieurs couches se perd
		cadre(g, x, y, w, h, Suivi.trait(2), 0xFF5A4326);
		cadre(g, x + Suivi.trait(2), y + Suivi.trait(2), w - 2 * Suivi.trait(2), h - 2 * Suivi.trait(2), Suivi.trait(1), 0xFF140D09);
	}

	private void tableau(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		bois(g, x, y, w, h);
		// la recherche
		int sx = x + p(12), sy = y + p(10), sw = p(270), sh = p(36), my = sy + sh / 2;
		boolean la = zone("chercher", sx, sy, sw, sh, () -> { champ = 1; Echange.clic(1); });
		Suivi.rect(g, sx, sy, sw, sh, 0xD0060B12);
		cadre(g, sx, sy, sw, sh, Suivi.trait(champ == 1 ? 2 : 1), champ == 1 ? OR : la ? BORD : LISERE);
		signe(g, "loupe", sx + p(20), my, 18, champ == 1 ? ORCLAIR : SIGNE);
		String s = q;
		while (!s.isEmpty() && large(s, Suivi.BUT) > sw - p(76)) s = s.substring(1);
		int l = 0;
		if (q.isEmpty() && champ != 1) texte(g, de("chercher"), Suivi.BUT, sx + p(38), my, PALE); else l = s.isEmpty() ? 0 : texte(g, s, Suivi.BUT, sx + p(38), my, CLAIR);
		if (champ == 1 && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, sx + p(40) + l, sy + p(8), Suivi.trait(2), sh - p(16), SIGNE);
		if (!q.isEmpty()) signe(g, "croix", sx + sw - p(20), my, 18, zone("effacer", sx + sw - p(38), sy, p(38), sh, () -> { q = ""; tapeA = 0; page = 0; achete = null; champ = 0; change(); }) ? CLAIR : DOUX);
		int d = x + w - p(18);
		lien(g, "tri", de("tri." + tri), d, my, SIGNE, () -> { finEcrire(); trier(); });
		pages(g, sx + sw + p(26), my);
		if (rien(g, x, y, w, h)) grille(g, x + p(12), y + p(60), w - p(24), 3, 4, p(164), p(152), false, 0);
	}
	private void pages(GuiGraphicsExtractor g, int x, int my) {
		if (pages < 2 || !arrive()) return;
		int a = page(), c = p(34);
		petit(g, "page.moins", "<", x, my - p(17), c, p(34), a > 0, () -> tourner(-1));
		String s = de("page", a + 1, pages);
		centre(g, s, Suivi.BUT, x + c + p(38), my, ENCRE);
		petit(g, "page.plus", ">", x + c + p(76), my - p(17), c, p(34), a < pages - 1, () -> tourner(1));
	}
	/** Vrai : il y a des fiches (ou elles arrivent). Sinon, pourquoi le tableau est vide. */
	private boolean rien(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (!fiches.isEmpty() || !chutes.isEmpty() || !arrive()) return true;
		boolean cherche = onglet.equals("annonces") && (!q.isBlank() || !cat.equals("toutes"));
		String k = onglet.equals("annonces") ? cherche ? "rien.cherche" : "rien.annonces" : "rien." + onglet;
		int mi = x + w / 2, my = y + h / 2;
		signe(g, cherche ? "loupe" : onglet.equals("recuperer") ? "coffre" : "crayon", mi, my - p(48), 34, 0xFFB08D55);
		centre(g, de(k), GRAND, mi, my + p(6), ENCRE);
		lignes(g, de(k + "2"), Suivi.BUT, x + p(40), my + p(44), w - p(80), p(28), 2, ENCREPALE, true);
		return false;
	}

	// ------------------------------------------------------------------ les fiches épinglées

	/** Où chaque fiche est dessinée en ce moment (coin haut gauche), et à quel point elle s'est redressée. */
	private final Map<Integer, double[]> places = new HashMap<>();
	private final List<Chute> chutes = new ArrayList<>();
	/** Les fiches qu'on vient d'accrocher, et quand. */
	private final Map<Integer, Long> neuves = new HashMap<>();
	/** Pour les essais : les gestes figés à cet instant, en ms (négatif : le vrai temps) ; ce que coûte un dessin. */
	static long essai = -1, temps;
	static int dessins;
	private static double depuis(long t, long t0) { return essai >= 0 ? essai : t - t0; }
	private long image0;
	private int taille0;

	private void tomber(int i, boolean vendu, long t) {
		double[] a = places.remove(i);
		if (a == null) return;
		for (Fiche f : fiches) if (f.i == i && chutes.size() < 12) chutes.add(new Chute(f, a[0], a[1], (int) a[3], (int) a[4], vendu, t));
	}
	/** Un petit penché, toujours le même pour la même fiche. */
	private static double penche(int i) { int k = (i * 7919 + 3) % 7 - 3; return Math.toRadians((k == 0 ? 1.5 : k) * .42); }

	private void grille(GuiGraphicsExtractor g, int x, int y, int w, int rangees, int colonnes, int pas, int fh, boolean petite, int premier) {
		long t = Echange.maintenant();
		double dt = image0 == 0 ? 16 : Math.min(100, t - image0), k = 1 - Math.exp(-dt / 85);
		image0 = t;
		if (taille0 != w * 31 + x) { places.clear(); chutes.clear(); taille0 = w * 31 + x; }
		chutes.removeIf(c -> depuis(t, c.t0) > (c.vendu ? 1500 : 650));
		boolean fige = false;                                                   // les autres attendent que la fiche soit tombée pour prendre sa place
		for (Chute c : chutes) if (depuis(t, c.t0) < (c.vendu ? 1000 : 260)) fige = true;
		int cw = w / colonnes, fw = cw - p(10);
		Fiche dessus = null;
		for (int j = premier; j < fiches.size() && j - premier < rangees * colonnes; j++) {
			Fiche f = fiches.get(j);
			double vx = x + (j - premier) % colonnes * cw + p(5), vy = y + (j - premier) / colonnes * pas;
			double[] a = places.computeIfAbsent(f.i, q -> new double[] { vx, vy, 0, fw, fh });
			if (!fige) { a[0] += (vx - a[0]) * k; a[1] += (vy - a[1]) * k; if (Math.abs(vx - a[0]) + Math.abs(vy - a[1]) < .7) { a[0] = vx; a[1] = vy; } }
			boolean la = zone("fiche." + f.i, (int) a[0], (int) a[1], fw, fh, () -> choisir(f.i)), ici = f.i == choix && achete == null;
			a[2] += ((la || ici ? 1 : 0) - a[2]) * k;
			if (a[2] > .995) a[2] = 1; else if (a[2] < .005) a[2] = 0;
			if (la) { dessus = f; viser(f.o, true); continue; }
			poser(g, f, a, petite, ici, false, t);
		}
		if (dessus != null) { g.nextStratum(); poser(g, dessus, places.get(dessus.i), petite, dessus.i == choix && achete == null, true, t); }
		for (Chute c : chutes) chute(g, c, petite, t);
	}
	private void poser(GuiGraphicsExtractor g, Fiche f, double[] a, boolean petite, boolean ici, boolean dessus, long t) {
		Long n = neuves.get(f.i);
		double feuille = penche(f.i) * (1 - a[2]), angle = 0, z = 1, dy = 0, epingle = 1, opaque = 1;
		if (n != null) {
			double u = depuis(t, n);
			if (u > 900) neuves.remove(f.i);
			else {
				double v = Math.clamp(u / 260, 0, 1), s = 1 - Math.pow(1 - v, 3);
				dy = -p(46) * (1 - s); opaque = s; z = 1 + .10 * (1 - s);
				epingle = u < 230 ? 0 : 1 + 1.6 * Math.pow(1 - Math.clamp((u - 230) / 120, 0, 1), 2);
				if (u > 300) angle += Math.toRadians(5) * Math.sin((u - 300) / 62) * Math.exp(-(u - 300) / 170);
			}
		}
		carte(g, f, a[0], a[1] + dy, (int) a[3], (int) a[4], angle + feuille, angle, z, opaque, epingle, petite, ici, dessus);
	}
	/** Vendue : le tampon frappe, la punaise saute, la fiche tombe. Reprise : elle tombe tout de suite. */
	private void chute(GuiGraphicsExtractor g, Chute c, boolean petite, long t) {
		double u = depuis(t, c.t0), d = c.vendu ? 800 : 60, v = Math.max(0, u - d) / 1000, secousse = c.vendu && u > 170 && u < 420 ? p(3) * Math.sin(u / 14) * (1 - (u - 170) / 250) : 0;
		double angle = v == 0 ? 0 : (c.f.i % 2 == 0 ? 1 : -1) * v * v * 2.6, y = c.y + v * v * p(1500) + v * p(20), a = 1 - Math.clamp((u - d - 260) / 300, 0, 1);
		g.nextStratum();
		carte(g, c.f, c.x + secousse, y, c.w, c.h, angle, angle, 1, a, v == 0 ? 1 : 0, petite, false, true);
		if (v > 0 && a > 0) {
			double b = v * 1000 / 420;                                          // la punaise part de son côté
			if (b < 1) punaise(g, c.x + c.w / 2.0 + p(60) * b * (c.f.i % 2 == 0 ? -1 : 1), c.y + p(4) + p(190) * b * b - p(70) * b, 1, 1 - b * b);
		}
		if (!c.vendu) return;
		double s = Math.clamp((u - 40) / 130, 0, 1), z = 1 + 1.1 * (1 - s * s);
		if (s <= 0) return;
		g.nextStratum();
		double avant = Voile.mettre(Voile.part() * a * s);
		int tw = Math.min(p(156), c.w), th = tw * 240 / 420;
		g.pose().pushMatrix();
		g.pose().translate((float) (c.x + secousse + c.w / 2.0), (float) (y + p(2)));
		g.pose().rotate((float) angle);
		g.pose().translate(0, c.h / 2F);
		g.pose().scale((float) z);
		g.blit(RenderPipelines.GUI_TEXTURED, image("tampon_" + (de("tampon").equals("en") ? "en" : "fr")), -tw / 2, -th / 2, 0F, 0F, tw, th, tw, th, 0xFFFFFFFF);
		g.pose().popMatrix();
		Voile.mettre(avant);
	}
	private static void punaise(GuiGraphicsExtractor g, double x, double y, double z, double a) {
		int t = p(30 * z);
		g.blit(RenderPipelines.GUI_TEXTURED, image("punaise"), (int) Math.round(x - t / 2.0), (int) Math.round(y - t * .46), 0F, 0F, t, t, t, t, EcranFenetre.alpha(0xFFFFFFFF, a));
	}

	/** Une fiche : son ombre, le parchemin, l'objet, son nom, son prix (ou d'où il vient), et la punaise. Elle tourne autour de la punaise ; au repos, la feuille seule est penchée (contenu : ce qu'elle porte), l'écriture reste droite et nette. */
	private void carte(GuiGraphicsExtractor g, Fiche f, double x, double y, int w, int h, double angle, double contenu, double z, double a, double epingle, boolean petite, boolean ici, boolean leve) {
		if (a <= .01) return;
		double avant = Voile.mettre(Voile.part() * a);
		g.pose().pushMatrix();
		g.pose().translate((float) Math.round(x + w / 2.0), (float) Math.round(y + p(4)));
		if (angle != 0) g.pose().rotate((float) angle);
		if (z != 1) g.pose().scale((float) z);
		int gx = -w / 2, gy = -p(4), b = w * 10 / 384, o = p(leve ? 8 : 4), bw = w + 2 * b, bh = h + 2 * b;
		g.blit(RenderPipelines.GUI_TEXTURED, image("ombre"), gx - b + o / 2, gy - b + o, 0F, 0F, bw, bh, bw, bh, EcranFenetre.alpha(0xFFFFFFFF, leve ? .8 : .95));
		g.blit(RenderPipelines.GUI_TEXTURED, image("fiche"), gx - b, gy - b, 0F, 0F, bw, bh, bw, bh, ici ? 0xFFFFFFFF : leve ? 0xFFF6F2EA : 0xFFDDD6CB);
		if (contenu != angle) g.pose().rotate((float) (contenu - angle));
		if (ici) { lueur(g, "halo", 0, gy + p(petite ? 40 : 54), petite ? 110 : 150, 0x55FFD98A); cadre(g, gx, gy, w, h, Suivi.trait(2), OR); }
		int c = petite ? 38 : 60, oy = gy + p(petite ? 34 : 47);
		objet(g, f.o, 0, oy, c);
		if (f.n > 1) {
			g.nextStratum();
			String s = "x" + f.n;
			int l = large(s, Suivi.FIN), nx = p(c) / 2 - p(4), ny = oy + p(c) / 2 - p(10);
			Suivi.rect(g, nx - p(3), ny - p(10), l + p(7), p(20), 0xB0120C08);
			texte(g, s, Suivi.FIN, nx, ny, ENCRE);
		}
		int n = w - p(18);
		List<String> l = petite ? List.of(court(f.o.nom(), Suivi.FIN, n)) : Suivi.couper(f.o.nom(), Suivi.FIN, n, 2);
		int ny = gy + (petite ? p(66) : l.size() > 1 ? p(87) : p(98));
		for (String s : l) { centre(g, s, Suivi.FIN, 0, ny, ENCRE); ny += p(20); }
		int by = gy + h - p(petite ? 16 : 18);
		if (f.prix > 0) {
			String s = prix(f.prix);
			int t = large(s, Suivi.GRAS) + p(30), c1 = f.mienne || bourse + 1e-9 >= f.prix ? ORCLAIR : ROUGE;
			Tera.piece(g, -t / 2 + p(12), by, 26);
			texte(g, s, Suivi.GRAS, -t / 2 + p(30), by, c1);
			if (f.mienne && !petite) signe(g, "perso", gx + w - p(18), gy + p(20), 18, VERT);
		} else centre(g, court(origine(f), Suivi.LETTRE, n), Suivi.LETTRE, 0, by, teinte(f));
		if (epingle > 0) punaise(g, 0, 0, epingle, Math.min(1, 1.6 - epingle * .5));
		g.pose().popMatrix();
		Voile.mettre(avant);
	}
	/** Une potion garde sa couleur : le jeu la dessine d'après l'objet entier. */
	private static void objet(GuiGraphicsExtractor g, Objet o, int cx, int cy, int taille) {
		if (!o.bulle().isEmpty() && o.bulle().has(DataComponents.POTION_CONTENTS)) Dessins.objet(g, o.bulle(), cx, cy, taille); else o.v().dessiner(g, cx, cy, taille);
	}
	private static String origine(Fiche f) { return f.origine.equals("achat") ? de("origine.achat", f.de) : de("origine." + (Set.of("invendu", "annule", "retire").contains(f.origine) ? f.origine : "rendu")); }
	private static int teinte(Fiche f) { return switch (f.origine) { case "achat" -> VERT; case "invendu" -> ORANGE; case "retire" -> ROUGE; default -> ENCREPALE; }; }

	// ------------------------------------------------------------------ à droite

	/** L'objet en grand et son nom. Rend le milieu de la ligne d'après. */
	private int enTete(GuiGraphicsExtractor g, Objet o, int n, int x, int y, int w) {
		int mi = x + w / 2, k = w - p(36);
		lueur(g, "halo", mi, y + p(76), 250, 0x60FFD98A);
		objet(g, o, mi, y + p(76), 112);
		viser(o, dessus(mi - p(62), y + p(14), p(124), p(124)));
		String nom = n > 1 ? de("combien", n, o.nom()) : o.nom();
		boolean un = large(nom, GRAND) <= k;
		int z = y + p(156);
		for (String s : un ? List.of(nom) : Suivi.couper(nom, Suivi.GRAS, k, 2)) { centre(g, s, un ? GRAND : Suivi.GRAS, mi, z, CLAIR); z += p(26); }
		return z + p(6);
	}
	private void principal(GuiGraphicsExtractor g, String mot, boolean ok, int style, int x, int y, int w) {
		boolean la = zone("principal", x, y, w, p(50), ok ? this::valider : EcranEtal::non);
		bouton(g, court(mot, Suivi.GRAS, w - p(20)), null, x, y, w, p(50), ok && !occupe() ? style : 2, la && ok);
	}
	private long reste(Fiche f) { return Math.max(0, f.fin - (Echange.maintenant() - recu)); }

	private void fiche(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(18), k = w - 2 * m, bx = x + m, by = y + h - p(68), mi = x + w / 2;
		if (achete != null) {
			int z = enTete(g, achete.o, achete.n, x, y, w);
			g.nextStratum();
			int tw = p(156), th = tw * 240 / 420;
			g.blit(RenderPipelines.GUI_TEXTURED, image("tampon_" + (de("tampon").equals("en") ? "en" : "fr")), mi + p(66) - tw / 2, y + p(112) - th / 2, 0F, 0F, tw, th, tw, th, 0xF0FFFFFF);
			centre(g, de("atoi"), GRAND, mi, z + p(22), VERT);
			lignes(g, de("atoi2"), Suivi.BUT, bx, z + p(62), k, p(28), 3, DOUX, true);
			boolean la = zone("continuer", bx, by - p(60), k, p(50), () -> { achete = null; change(); });
			bouton(g, de("continuer"), null, bx, by - p(60), k, p(50), 0, la);
			principal(g, de("recupererla"), true, 1, bx, by, k);
			return;
		}
		Fiche f = choisie();
		if (f == null || !arrive()) { if (!nouvelle(g, bx, y + p(60), k, 4)) lignes(g, de("choisis"), Suivi.FIN, bx, y + p(60), k, p(25), 3, DOUX, true); return; }
		int z = enTete(g, f.o, f.n, x, y, w), bas = by - p(f.n > 1 ? 188 : 160), place = Math.max(1, (bas - z) / p(25));
		if (!nouvelle(g, bx, z, k, place)) for (String s : f.o.description(4)) {
			if (place <= 0) break;
			List<String> l = Suivi.couper(s, Suivi.FIN, k, Math.min(2, place));
			for (String v : l) { centre(g, v, Suivi.FIN, mi, z, DOUX); z += p(25); }
			place -= l.size();
		}
		int ly = by - p(98), e = p(28);
		compare(g, de("encore"), duree(reste(f)), null, bx, ly, k);
		filet(g, bx, ly - e / 2, k);
		compare(g, de("vendeur"), f.mienne ? de("toi") : f.de, null, bx, ly - e, k);
		if (f.n > 1) { filet(g, bx, ly - e - e / 2, k); compare(g, de("unite"), pieces(Math.ceil(100.0 * f.prix / f.n) / 100), null, bx, ly - 2 * e, k); }
		boolean ok = bourse + 1e-9 >= f.prix;
		total(g, de("prix"), f.mienne ? de("turecevras", prix(f.net)) : tr("marchand.tuas", prix(bourse)), f.prix, ok || f.mienne, bx, by - p(76), k);
		if (f.mienne) principal(g, de("voirmiennes"), true, 0, bx, by, k);
		else principal(g, ok ? f.n > 1 ? tr("marchand.achetern", f.n) : tr("marchand.acheter") : tr("marchand.manque", pieces(f.prix - bourse)), ok, 1, bx, by, k);
	}

	private void miennes(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int bh = p(286), pas = p(52);
		bois(g, x, y, w, bh);
		texte(g, de("tontableau"), Suivi.GRAS, x + p(18), y + p(23), ENCRE);
		droite(g, de("places", Math.max(0, max - miennes)), Suivi.FIN, x + w - p(18), y + p(23), miennes >= max ? ROUGE : ENCREPALE);
		int ligne = p(118);
		if (rien(g, x, y + p(14), w, bh)) grille(g, x + p(12), y + p(48), w - p(24), 2, 5, ligne, p(108), true, haut * 5);
		defile(g, x + w - p(10), y + p(48), 2 * ligne - p(10), haut, 2, (fiches.size() + 4) / 5);

		int sy = y + bh + p(12), sh = h - bh - p(12), sw = 9 * pas + p(28);
		panneau(g, x, sy, sw, sh, FIN);
		texte(g, de("tonsac"), Suivi.GRAS, x + p(16), sy + p(20), Tera.TITRE);
		droite(g, de("aidesac"), Suivi.LETTRE, x + sw - p(16), sy + p(20), PALE);
		for (int i = 0; i < 36; i++) {
			int s = i < 27 ? i + 9 : i - 27, qx = x + p(14) + i % 9 * pas, qy = sy + p(36) + i / 9 * pas + (i >= 27 ? p(6) : 0), c = pas - p(4);
			ItemStack it = pile(s);
			boolean plein = !it.isEmpty(), interdit = non.containsKey(s), la = plein && zone("sac." + s, qx, qy, c, c, () -> prendre(s), () -> prendre(s));
			cellule(g, qx, qy, c, la && !interdit ? BORD : 0xFF263A50, s == slot);
			if (!plein) continue;
			Dessins.objet(g, it, qx + c / 2, qy + c / 2, 42);
			g.nextStratum();
			int un = Suivi.trait(1);
			if (interdit) Suivi.rect(g, qx + un, qy + un, c - 2 * un, c - 2 * un, 0xB80A131E); else Tera.nombre(g, it.getCount(), qx, qy, c);
			if (la) viser(it);
		}
		int ax = x + sw + p(12), aw = w - sw - p(12), k = aw - p(36), z = sy + p(56);
		panneau(g, ax, sy, aw, sh, FIN);
		texte(g, de("comment"), Suivi.GRAS, ax + p(18), sy + p(20), Tera.TITRE);
		for (String s : new String[] { de("comment1", duree(duree)), de("comment2"), de("comment3", prix(taxe * 100)) }) {
			Suivi.rect(g, ax + p(20), z - p(3), p(6), p(6), OR);
			z = lignes(g, s, Suivi.FIN, ax + p(38), z, k - p(20), p(24), 3, DOUX, false) + p(10);
		}
		if (du > 0) lignes(g, de("du", pieces(du)), Suivi.FIN, ax + p(18), sy + sh - p(40), k, p(24), 2, ORANGE, false);
	}

	private void vente(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(18), k = w - 2 * m, bx = x + m, by = y + h - p(68), mi = x + w / 2;
		Fiche f = choisie();
		if (!vend() && f != null) {
			int z = enTete(g, f.o, f.n, x, y, w);
			nouvelle(g, bx, z, k, 3);
			int ly = by - p(98), e = p(28);
			compare(g, de("encore"), duree(reste(f)), null, bx, ly, k);
			filet(g, bx, ly - e / 2, k);
			compare(g, de("prix"), pieces(f.prix), null, bx, ly - e, k);
			lignes(g, de("retirer2"), Suivi.FIN, bx, ly - e - p(68), k, p(25), 2, PALE, true);
			total(g, de("turecevras1"), "", f.net, true, bx, by - p(76), k);
			principal(g, sur.equals("retirer" + f.i) ? tr("echoppe.certain") : de("retirer"), true, 0, bx, by, k);
			return;
		}
		if (!vend()) {
			lueur(g, "halo", mi, y + p(150), 300, 0x40FFD98A);
			signe(g, "crayon", mi, y + p(150), 34, ORCLAIR);
			centre(g, tr("echoppe.quoi"), GRAND, mi, y + p(236), CLAIR);
			if (!nouvelle(g, bx, y + p(276), k, 3)) lignes(g, de("quoi2"), Suivi.BUT, bx, y + p(276), k, p(28), 3, DOUX, true);
			bouton(g, de("choisisdabord"), null, bx, by, k, p(50), 2, false);
			return;
		}
		ItemStack it = pile(slot);
		int c = p(76), tx = bx + c + p(14), tw = k - c - p(14), z;
		cellule(g, bx, y + p(18), c, 0xFF6B5423, false);
		Dessins.objet(g, it, bx + c / 2, y + p(18) + c / 2, 58);
		if (dessus(bx, y + p(18), c, c)) viser(it);
		List<String> nom = Suivi.couper(it.getHoverName().getString(), Suivi.GRAS, tw, 2);
		z = y + p(nom.size() > 1 ? 32 : 42);
		for (String s : nom) { texte(g, s, Suivi.GRAS, tx, z, CLAIR); z += p(24); }
		texte(g, tr("marchand.tuenas", it.getCount()), Suivi.FIN, tx, z + p(2), DOUX);
		texte(g, tr("echoppe.combien"), Suivi.FIN, bx, y + p(122), DOUX);
		quantite(g, bx, y + p(138), k);
		texte(g, de(n > 1 ? "prixtout" : "prixun", n), Suivi.FIN, bx, y + p(206), DOUX);
		int a = p(48), e = p(6), hh = p(48), v = k - 2 * a - 2 * e, vx = bx + a + e;
		px = bx; py = y + p(222); pw = k;
		boolean faux = prix > prixMax || prix < prixMin;
		petit(g, "prix.moins", "−", bx, py, a, hh, prix > prixMin, () -> regler(prix - pas()));
		boolean la = zone("prix", vx, py, v, hh, () -> { if (champ != 2) { champ = 2; prixNeuf = true; Echange.clic(1); } });
		Suivi.rect(g, vx, py, v, hh, 0xB0060B12);
		cadre(g, vx, py, v, hh, Suivi.trait(champ == 2 ? 2 : 1), faux ? REFUS : champ == 2 ? OR : la ? BORD : LISERE);
		String s = argent(prix);
		int ls = large(s, GROS), pm = vx + v / 2, my = py + hh / 2;
		Tera.piece(g, pm - ls / 2 - p(6), my, 28);
		texte(g, s, GROS, pm - ls / 2 + p(14), my, faux ? REFUS : ORCLAIR);
		if (champ == 2 && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, pm + ls / 2 + p(18), py + p(10), Suivi.trait(2), hh - p(20), SIGNE);
		petit(g, "prix.plus", "+", vx + v + e, py, a, hh, prix < prixMax, () -> regler(prix + pas()));
		z = y + p(296);
		if (faux) z = lignes(g, de("bornes", argent(prixMin), argent(prixMax)), Suivi.FIN, bx, z, k, p(25), 2, REFUS, true);
		else if (!nouvelle(g, bx, z, k, 3)) {
			if (n > 1) { centre(g, de("soit", pieces(Math.round(100.0 * prix / n) / 100.0)), Suivi.FIN, mi, z, DOUX); z += p(26); }
			Double u = moins.get(slot);
			boolean cher = u != null && prix / (double) n > u + .005;
			lignes(g, u == null ? de("personne") : de("ailleurs", pieces(u)), Suivi.FIN, bx, z, k, p(25), 2, u == null ? PALE : cher ? ORANGE : VERT, true);
		}
		long part = Math.round(prix * Math.clamp(taxe, 0, 1));
		total(g, de("turecevras1"), de("part", prix(part)), Math.max(0, prix - part), !faux, bx, by - p(76), k);
		boolean plein = miennes >= max;
		principal(g, plein ? de("plein") : tr("echoppe.vendre"), !plein && !faux, 1, bx, by, k);
	}

	private void attente(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		bois(g, x, y, w, h);
		texte(g, de("garde"), Suivi.GRAS, x + p(18), y + p(28), ENCRE);
		pages(g, x + w - p(18) - p(144), y + p(28));
		if (rien(g, x, y, w, h)) grille(g, x + p(12), y + p(60), w - p(24), 3, 4, p(164), p(152), false, 0);
	}
	private void aPrendre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(18), k = w - 2 * m, bx = x + m, by = y + h - p(68), mi = x + w / 2;
		Fiche f = choisie();
		if (f == null || !arrive()) { if (!nouvelle(g, bx, y + p(60), k, 4)) lignes(g, de("recuperer2"), Suivi.FIN, bx, y + p(60), k, p(25), 4, DOUX, true); return; }
		int z = enTete(g, f.o, f.n, x, y, w), place = 6;
		if (!nouvelle(g, bx, z, k, 3)) for (String s : f.o.description(4)) for (String v : Suivi.couper(s, Suivi.FIN, k, 2)) if (place-- > 0) { centre(g, v, Suivi.FIN, mi, z, DOUX); z += p(25); }
		boolean deux = aRecuperer > 1;
		int ly = by - p(deux ? 86 : 26);
		filet(g, bx, ly - p(54), k);
		centre(g, court(origine(f), Suivi.GRAS, k), Suivi.GRAS, mi, ly - p(30), teinte(f));
		centre(g, de("depuis", duree(f.fin + Echange.maintenant() - recu)), Suivi.FIN, mi, ly - p(4), PALE);
		boolean tient = place(f.o) >= f.n;
		if (deux) { boolean la = zone("toutprendre", bx, by - p(60), k, p(50), () -> envoyer("toutprendre")); bouton(g, de("toutprendre", aRecuperer), null, bx, by - p(60), k, p(50), occupe() ? 2 : 0, la); }
		principal(g, tient ? de("prendre") : tr("marchand.sacplein"), tient, 1, bx, by, k);
	}
}
