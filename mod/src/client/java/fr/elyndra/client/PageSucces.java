package fr.elyndra.client;

import static fr.elyndra.client.EcranMenu.liste;
import static fr.elyndra.client.EcranMenu.mot;
import static fr.elyndra.client.EcranMenu.nombre;
import static fr.elyndra.client.EcranMenu.oui;
import static fr.elyndra.client.EcranMenu.somme;
import static fr.elyndra.client.EcranMenu.tr;
import static fr.elyndra.client.Medailles.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * L'onglet Succès du profil (serveur : ElyndraCore, SuccesMod) : vue d'ensemble, une page par catégorie, secrets, titres, statistiques. Tout arrive en une fois ; ici on ne fait que
 * regarder, et choisir un titre. Un secret pas trouvé n'est jamais dans le message : seulement un indice.
 */
final class PageSucces {
	private static final int ENSEMBLE = 0, SECRETS = 8, TITRES = 9, STATS = 10, LIGNES = 6;
	private static final String[] SIGNES = { "exploit", "livre", "epees", "coffre", "carte", "collection", "marteau", "groupe", "attente" };

	private record Palier(long n, String phrase, String unite, String quand, boolean eu, int points) {}
	private record Famille(String cle, String nom, List<Palier> paliers, List<String> dit, String rare, long valeur, double part) {
		int gagnes() { int r = 0; for (Palier p : paliers) if (p.eu) r++; return r; }
		/** Le rang le plus haut gagné ; un palier peut manquer en dessous si l'équipe a changé les réglages. */
		int haut() { for (int i = paliers.size(); i > 0; i--) if (paliers.get(i - 1).eu) return i; return 0; }
		boolean seule() { return paliers.size() == 1; }
		int metal(int palier) { return seule() ? 4 : palier; }
		boolean fini() { return haut() == paliers.size(); }
		Palier suivant() { return paliers.get(Math.min(haut(), paliers.size() - 1)); }
	}
	private record Categorie(String nom, int a, int sur, List<Famille> l, String indice, String titre, boolean eu) {}
	private record Recompense(int seuil, String nom, String sorte, boolean titre, boolean eu, String modele) {}
	private record Dernier(String cle, String nom, int metal, String quand) {}
	private record Secret(String nom, String phrase, String quand) {}
	private record Titre(String id, String nom, int couleur, boolean la) {}
	record Page(int points, int medailles, List<Categorie> cats, List<Famille> fetes, List<Recompense> recs, List<Dernier> derniers, int trouves, int pointsSecret, List<Secret> secrets, List<Titre> titres, List<String[]> combat, List<String[]> chemin) {}

	private final EcranProfil e;
	private int choix, defile, vise;
	private String famille = "";
	PageSucces(EcranProfil e) { this.e = e; }
	void oublier() { choix = defile = 0; famille = ""; }
	void defiler(int n) { defile += n; }                                      // borné au dessin

	// ------------------------------------------------------------------ lecture

	private static Famille famille(JsonObject o) {
		List<Palier> p = new ArrayList<>();
		for (JsonElement x : liste(o, "pal", 4)) { JsonObject q = x.getAsJsonObject(); p.add(new Palier(somme(q, "n"), mot(q, "p", 160), mot(q, "u", 80), mot(q, "t", 40), oui(q, "eu"), nombre(q, "pts", 0, 99999))); }
		if (p.size() != 4 && p.size() != 1) throw new IllegalStateException("paliers");
		List<String> d = new ArrayList<>();
		for (JsonElement x : liste(o, "dit", 3)) { String s = x.getAsString(); if (s.length() > 120) throw new IllegalStateException("dit"); d.add(s); }
		double part = o.get("part").getAsDouble();
		if (!(part >= 0 && part <= 1)) throw new IllegalStateException("part");
		return new Famille(mot(o, "k", 40), mot(o, "n", 80), p, d, mot(o, "rare", 120), somme(o, "v"), part);
	}
	private static List<Famille> familles(JsonObject o, String k) { List<Famille> l = new ArrayList<>(); for (JsonElement x : liste(o, k, 30)) l.add(famille(x.getAsJsonObject())); return l; }
	private static List<String[]> paires(JsonObject o, String k) {
		List<String[]> l = new ArrayList<>();
		for (JsonElement x : liste(o, k, 6)) { JsonArray a = x.getAsJsonArray(); String s = a.get(0).getAsString(), t = a.get(1).getAsString(); if (s.length() > 80 || t.length() > 80) throw new IllegalStateException(k); l.add(new String[] { s, t }); }
		return l;
	}
	static Page lire(JsonObject p) {
		if (p.get("succes").getAsInt() != 1) throw new IllegalStateException("version");
		List<Categorie> c = new ArrayList<>();
		for (JsonElement x : liste(p, "cats", 7)) { JsonObject o = x.getAsJsonObject(); c.add(new Categorie(mot(o, "n", 40), nombre(o, "a", 0, 999), nombre(o, "sur", 0, 999), familles(o, "l"), mot(o, "indice", 160), mot(o, "titre", 60), oui(o, "eu"))); }
		if (c.size() != 7) throw new IllegalStateException("cats");
		List<Recompense> r = new ArrayList<>();
		for (JsonElement x : liste(p, "recs", 6)) {
			JsonObject o = x.getAsJsonObject();
			String m = mot(o, "m", 120);
			if (!m.isEmpty() && Identifier.tryParse(m) == null) throw new IllegalStateException("modele");
			r.add(new Recompense(nombre(o, "s", 1, 999999), mot(o, "n", 60), mot(o, "g", 60), oui(o, "titre"), oui(o, "eu"), m));
		}
		if (r.size() != 6) throw new IllegalStateException("recs");
		List<Dernier> d = new ArrayList<>();
		for (JsonElement x : liste(p, "derniers", 4)) { JsonObject o = x.getAsJsonObject(); d.add(new Dernier(mot(o, "k", 40), mot(o, "n", 80), nombre(o, "r", 0, 4), mot(o, "t", 40))); }
		List<Secret> s = new ArrayList<>();
		for (JsonElement x : liste(p, "secrets", 50)) { JsonObject o = x.getAsJsonObject(); s.add(new Secret(mot(o, "n", 80), mot(o, "p", 160), mot(o, "t", 40))); }
		List<Titre> t = new ArrayList<>();
		for (JsonElement x : liste(p, "titres", 200)) { JsonObject o = x.getAsJsonObject(); t.add(new Titre(mot(o, "id", 60), mot(o, "n", 80), 0xFF000000 | nombre(o, "c", 0, 0xFFFFFF), oui(o, "la"))); }
		return new Page(nombre(p, "points", 0, 9999999), nombre(p, "medailles", 0, 99999), c, familles(p, "fetes"), r, d, nombre(p, "trouves", 0, 999), nombre(p, "psecret", 0, 99999), s, t, paires(p, "combat"), paires(p, "chemin"));
	}

	// ------------------------------------------------------------------ dessin

	static String nb(long n) {
		if (n < 1_000_000) return argent(n).replaceAll("[\\s\u00A0\u202F]", tr("succes.mille"));
		return n / 1_000_000 + (n < 10_000_000 && n / 100_000 % 10 != 0 ? tr("succes.virgule") + n / 100_000 % 10 : "") + " M";
	}
	private static String court(String s, int police, int w) {
		if (s.isEmpty()) return s;
		if (police < SOMME) return Suivi.couper(s, police, Math.max(1, w), 1).get(0);
		if (large(s, police) <= w) return s;                                  // les grandes polices : Suivi ne les connaît pas
		while (!s.isEmpty() && large(s + "...", police) > w) s = s.substring(0, s.length() - 1);
		return s.strip() + "...";
	}
	private static int bloc(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int pas, int max, int c, boolean aucentre) {
		if (!s.isEmpty()) for (String q : Suivi.couper(s, police, w, max)) { if (aucentre) centre(g, q, police, x, milieu, c); else texte(g, q, police, x, milieu, c); milieu += pas; }
		return milieu;
	}
	private static void ascenseur(GuiGraphicsExtractor g, int x, int y, int h, int de, int vus, int tout) {
		if (tout <= vus) return;
		Suivi.rect(g, x, y, p(4), h, 0x60060B12);
		int t = Math.max(p(24), h * vus / tout);
		Suivi.rect(g, x, y + (h - t) * de / Math.max(1, tout - vus), p(4), t, BORD);
	}

	private void aller(int n, String f) { if (n != choix || !f.equals(famille)) Echange.clic(1.1F); choix = n; defile = 0; famille = f; vise = f.isEmpty() ? 0 : 1; }

	void dessiner(GuiGraphicsExtractor g, Page q, boolean moi, String nom, int x, int y, int w, int h) {
		int nav = p(284), bx = x + nav + p(16), bw = w - nav - p(16);
		rayon(g, q, x, y, nav, h);
		switch (choix) {
			case ENSEMBLE -> ensemble(g, q, moi, bx, y, bw, h);
			case SECRETS -> secrets(g, q, moi, bx, y, bw, h);
			case TITRES -> titres(g, q, moi, bx, y, bw, h);
			case STATS -> stats(g, q, bx, y, bw, h);
			default -> categorie(g, q, q.cats.get(choix - 1), moi, bx, y, bw, h);
		}
	}

	/** À gauche : les catégories, où on en est dans chacune, puis les titres et les statistiques. */
	private void rayon(GuiGraphicsExtractor g, Page q, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		int pas = p(48), yy = y + p(8), hl = pas - p(4), droite = x + w - p(20);
		for (int i = 0; i <= SECRETS; i++, yy += pas) {
			boolean la = i == choix, haut = i == ENSEMBLE || i == SECRETS;
			int n = i;
			boolean sur = e.zone("succes." + i, x + p(8), yy, w - p(16), hl, () -> aller(n, ""));
			if (la) { Suivi.fond(g, x + p(8), yy, w - p(16), hl, p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), hl, OR); } else if (sur) Suivi.rect(g, x + p(8), yy, w - p(16), hl, 0x12FFFFFF);
			signe(g, SIGNES[i], x + p(34), yy + p(22), 24, la ? ORCLAIR : i == SECRETS ? VIOLET : SIGNE);
			Categorie c = haut ? null : q.cats.get(i - 1);
			String s = i == ENSEMBLE ? tr("succes.ensemble") : i == SECRETS ? tr("succes.secrets") : c.nom, d = i == ENSEMBLE ? nb(q.points) : i == SECRETS ? q.trouves == 0 ? "" : tr(q.trouves == 1 ? "succes.trouve" : "succes.trouves", q.trouves) : tr("profil.sur", c.a, c.sur);
			if (!d.isEmpty()) droite(g, d, Suivi.LETTRE, droite, yy + p(haut ? 23 : 18), i == SECRETS ? VIOLET : la || i == ENSEMBLE ? ORCLAIR : PALE);
			int police = la ? Suivi.GRAS : Suivi.BUT;
			texte(g, court(s, police, w - p(88) - (d.isEmpty() ? 0 : large(d, Suivi.LETTRE))), police, x + p(58), yy + p(haut ? 22 : 17), la || sur ? CLAIR : DOUX);
			if (c != null) barre(g, x + p(58), yy + p(33), w - p(78), p(6), c.a / (double) Math.max(1, c.sur), la ? OR : SIGNE);
		}
		filet(g, x + p(18), yy + p(8), w - p(36));
		yy += p(16);
		for (int i = TITRES; i <= STATS; i++, yy += p(42)) {
			boolean la = i == choix;
			int n = i;
			boolean sur = e.zone("succes." + i, x + p(8), yy, w - p(16), p(40), () -> aller(n, ""));
			if (la) { Suivi.fond(g, x + p(8), yy, w - p(16), p(40), p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), p(40), OR); } else if (sur) Suivi.rect(g, x + p(8), yy, w - p(16), p(40), 0x12FFFFFF);
			signe(g, i == TITRES ? "couronne" : "pied", x + p(34), yy + p(20), 24, la ? ORCLAIR : SIGNE);
			texte(g, tr(i == TITRES ? "succes.titres" : "succes.stats"), la ? Suivi.GRAS : Suivi.BUT, x + p(58), yy + p(20), la || sur ? CLAIR : DOUX);
			if (i == TITRES && !q.titres.isEmpty()) droite(g, String.valueOf(q.titres.size()), Suivi.LETTRE, droite, yy + p(21), la ? ORCLAIR : PALE);
		}
	}

	private int sou = -1;
	private void ensemble(GuiGraphicsExtractor g, Page q, boolean moi, int x, int y, int w, int h) {
		int haut = p(206), n = q.recs.size(), suiv = 0;
		while (suiv < n && q.recs.get(suiv).eu) suiv++;
		panneau(g, x, y, w, haut, 0xFF6B5423);
		g.fillGradient(x, y, x + w, y + haut, 0x386B5423, 0x046B5423);
		int cx = x + p(120), cy = y + p(88);
		g.enableScissor(x + 1, y + 1, x + p(250), y + haut - 1);
		rayons(g, cx, cy, p(330), .3, 0x30FFD98A);
		lueur(g, "halo", cx, cy, p(260), p(210), 0x48FFC860);
		g.disableScissor();
		centre(g, nb(q.points), SOMME, cx, cy - p(6), 0xFFFFF0C8);
		centre(g, tr(q.points == 1 ? "succes.points1" : "succes.points"), Suivi.FIN, cx, y + p(130), DOUX);
		centre(g, tr(q.medailles == 1 ? "succes.medaille" : "succes.medailles", nb(q.medailles)), Suivi.LETTRE, cx, y + p(158), PALE);
		// le chemin des récompenses ; la souris sur l'une d'elles la nomme
		int tx = x + p(256), tw = w - p(256) - p(26), vue = sou >= 0 ? sou : Math.min(suiv, n - 1);
		Recompense r = q.recs.get(vue);
		boolean tout = suiv == n && sou < 0;
		String gauche = tr(tout ? "succes.toutes" : r.eu ? "succes.gagnee" : vue == suiv ? "succes.prochaine" : "succes.plustard"), d = r.eu ? "" : tr(r.seuil - q.points == 1 ? "succes.encore1" : "succes.encore", nb(Math.max(1, r.seuil - q.points)));
		texte(g, court(gauche, Suivi.FIN, tw - p(12) - large(d, Suivi.GRAS)), Suivi.FIN, tx, y + p(26), DOUX);
		if (!d.isEmpty()) droite(g, d, Suivi.GRAS, x + w - p(26), y + p(28), ORCLAIR);
		String grand = court(r.nom, GRAND, tw);
		int nl = texte(g, grand, GRAND, tx, y + p(56), TITRE);
		if (nl + p(16) + large(r.sorte, Suivi.FIN) <= tw) texte(g, r.sorte, Suivi.FIN, tx + nl + p(16), y + p(59), PALE);
		int ly = y + p(128), c0 = tx + p(30), pas = (tw - p(60)) / (n - 1), avant = suiv == 0 ? 0 : q.recs.get(suiv - 1).seuil;
		double part = suiv == n ? 0 : Math.clamp((q.points - avant) / (double) Math.max(1, q.recs.get(suiv).seuil - avant), 0, 1);
		int lu = suiv == 0 ? 0 : (int) (pas * Math.min(n - 1, suiv - 1 + part));
		Suivi.rect(g, c0, ly - p(4), pas * (n - 1), p(8), 0xFF050A11);
		g.fillGradient(c0, ly - p(3), c0 + lu, ly + p(3), 0xFFFFE08A, 0xFFB8862E);
		cadre(g, c0, ly - p(4), pas * (n - 1), p(8), Suivi.trait(1), LISERE);
		if (lu > 0 && suiv < n) lueur(g, "halo", c0 + lu, ly, p(40), p(40), 0xB0FFE9A8);
		sou = -1;
		for (int i = 0; i < n; i++) {
			Recompense o = q.recs.get(i);
			boolean la = i == suiv;
			int px = c0 + i * pas, t = p(la ? 68 : 52);
			if (e.zone("recompense." + i, px - t / 2, ly - t / 2, t, t, () -> {})) sou = i;
			if (la) lueur(g, "halo", px, ly, p(170), p(170), 0x70FFC860);
			Suivi.rect(g, px - t / 2, ly - t / 2, t, t, 0xFF0A131E);
			cellule(g, px - t / 2, ly - t / 2, t, o.eu ? 0xFFB8903F : 0xFF35506A, la);
			if (o.modele.isEmpty()) signe(g, o.titre ? "couronne" : "garde", px, ly, 24, o.eu ? ORCLAIR : la ? OR : 0xFF4A6178);
			else if (o.eu) Dessins.objet(g, o.modele, px, ly, 44, false);
			else Dessins.ombre(g, o.modele, px, ly, la ? 48 : 44, 0xFF27405A, la ? 0xFFFFD27A : 0xFF7FA8D0);
			if (o.eu) { Suivi.rect(g, px + t / 2 - p(17), ly - t / 2, p(17), p(17), 0xD0101E14); signe(g, "coche", px + t / 2 - p(8), ly - t / 2 + p(9), 18, VERT); }
			centre(g, nb(o.seuil), la ? Suivi.GRAS : Suivi.LETTRE, px, ly + p(la ? 54 : 48), la ? ORCLAIR : o.eu ? DOUX : PALE);
		}
		// les cadres en dernier, au-dessus de tout : certains côtés passaient sous le reste (Brandon, 30/12)
		g.nextStratum();
		for (int i = 0; i < n; i++) { boolean la = i == suiv; int t = p(la ? 68 : 52); cadre(g, c0 + i * pas - t / 2, ly - t / 2, t, t, Suivi.trait(la ? 2 : 1), la ? OR : q.recs.get(i).eu ? 0xFFB8903F : 0xFF35506A); }
		// les derniers obtenus
		int y2 = y + haut + p(28), gap = p(14), cw = (w - 3 * gap) / 4, hc = p(172), yc = y2 + p(20);
		partie(g, tr("succes.derniers"), x, y2, w);
		if (q.derniers.isEmpty()) { panneau(g, x, yc, w, hc, FIN); centre(g, tr(moi ? "succes.rien" : "succes.rien2"), Suivi.BUT, x + w / 2, yc + hc / 2, PALE); }
		for (int i = 0; i < q.derniers.size(); i++) {
			Dernier o = q.derniers.get(i);
			int px = x + i * (cw + gap), mi = px + cw / 2, m = o.metal == 0 ? 4 : o.metal, c = TEINTES[m];
			boolean sur = e.zone("dernier." + i, px, yc, cw, hc, () -> montrer(q, o.cle));
			panneau(g, px, yc, cw, hc, i == 0 ? c : sur ? BORD : FIN);
			g.fillGradient(px + 1, yc + 1, px + cw - 1, yc + p(112), alpha(c, i == 0 ? .26 : sur ? .22 : .15), alpha(c, 0));
			if (i == 0) lueur(g, "halo", mi, yc + p(54), p(170), p(150), alpha(c, .4));
			medaille(g, o.cle, m, mi, yc + p(54), 2, 0xFFFFFFFF);
			centre(g, court(o.nom, Suivi.GRAS, cw - p(14)), Suivi.GRAS, mi, yc + p(118), CLAIR);
			centre(g, court((o.metal == 0 ? tr("succes.secret") : tr("succes.metal" + o.metal)) + ", " + o.quand, Suivi.FIN, cw - p(10)), Suivi.FIN, mi, yc + p(146), i == 0 ? c : DOUX);
		}
		// ceux qui sont tout près
		int y3 = yc + hc + p(26), pw = (w - 2 * gap) / 3, yp = y3 + p(20), hp = y + h - yp;
		partie(g, tr(moi ? "succes.presque" : "succes.presque2"), x, y3, w);
		List<Famille> l = new ArrayList<>();
		for (Categorie c : q.cats) for (Famille f : c.l) if (!f.fini() && !f.seule() && f.part > 0) l.add(f);
		l.sort(Comparator.comparingDouble((Famille f) -> -f.part));
		if (l.isEmpty()) { panneau(g, x, yp, w, hp, FIN); centre(g, tr("succes.depart"), Suivi.BUT, x + w / 2, yp + hp / 2, PALE); }
		for (int i = 0; i < Math.min(3, l.size()); i++) {
			Famille f = l.get(i);
			int px = x + i * (pw + gap), m = Math.min(4, f.haut() + 1), c = TEINTES[m], tx3 = px + p(88), l3 = pw - p(88) - p(16);
			boolean sur = e.zone("presque." + i, px, yp, pw, hp, () -> montrer(q, f.cle));
			panneau(g, px, yp, pw, hp, sur ? BORD : FIN);
			medaille(g, f.cle, m, px + p(46), yp + hp / 2, 2, 0xFF6F7C8C);
			texte(g, court(f.nom, Suivi.GRAS, l3), Suivi.GRAS, tx3, yp + p(24), CLAIR);
			barre(g, tx3, yp + p(43), l3, p(9), f.part, c);
			String s = tr("profil.sur", nb(f.valeur), nb(f.suivant().n));
			droite(g, s, Suivi.LETTRE, tx3 + l3, yp + p(70), DOUX);
			texte(g, court(tr("succes.metal" + m), Suivi.LETTRE, l3 - large(s, Suivi.LETTRE) - p(6)), Suivi.LETTRE, tx3, yp + p(70), c);
		}
	}

	/** Va à la page de cette famille, sur elle. */
	private void montrer(Page q, String cle) {
		if (cle.equals("secret")) { aller(SECRETS, ""); return; }
		for (int i = 0; i < q.cats.size(); i++) for (Famille f : lignes(q, i)) if (f.cle.equals(cle)) { aller(i + 1, cle); return; }
	}
	/** Les fêtes passées vont avec la Communauté. */
	private static List<Famille> lignes(Page q, int cat) {
		if (cat != 6 || q.fetes.isEmpty()) return q.cats.get(cat).l;
		List<Famille> l = new ArrayList<>(q.cats.get(cat).l);
		l.addAll(q.fetes);
		return l;
	}

	private void categorie(GuiGraphicsExtractor g, Page q, Categorie k, boolean moi, int x, int y, int w, int h) {
		int a = p(566), xb = x + a + p(14), b = w - a - p(14), pas = (h + p(8)) / LIGNES, hl = pas - p(8);
		List<Famille> l = lignes(q, choix - 1);
		int n = l.size() + (k.indice.isEmpty() ? 0 : 1), ou = 0;
		for (int i = 0; i < l.size(); i++) if (l.get(i).cle.equals(famille)) ou = i;
		if (vise > 0) { defile = Math.max(0, ou - LIGNES + 2); vise = 0; }        // celle qu'on vient de demander, à l'écran
		defile = Math.clamp(defile, 0, Math.max(0, n - LIGNES));
		int large = n > LIGNES ? a - p(12) : a;
		for (int i = 0; i < Math.min(LIGNES, n); i++) {
			int yy = y + i * pas, rang = defile + i, tx = x + p(92), lt = large - p(92) - p(18), bord = x + large - p(18);
			if (rang >= l.size()) { indice(g, k.indice, x, yy, large, hl); continue; }
			Famille f = l.get(rang);
			boolean la = rang == ou, fete = q.fetes.contains(f), fini = f.fini();
			boolean sur = e.zone("famille." + f.cle, x, yy, large, hl, () -> { if (!f.cle.equals(famille)) Echange.clic(1.1F); famille = f.cle; });
			int r = f.haut();
			panneau(g, x, yy, large, hl, la ? OR : fini ? 0xFF6E4E9A : sur ? BORD : FIN);
			if (la) g.fillGradient(x + 1, yy + 1, x + large - 1, yy + hl - 1, 0x706B5423, 0x306B5423);
			else if (fini) Suivi.rect(g, x + 1, yy + 1, large - 2, hl - 2, alpha(VIOLET, .10));
			medaille(g, f.cle, r == 0 ? f.metal(1) : f.metal(r), x + p(48), yy + hl / 2, 2, r == 0 ? 0xFF5B6674 : 0xFFFFFFFF);
			String d = fete ? tr("succes.fete") : fini ? tr("succes.termine") : f.seule() ? tr("succes.surcombien", nb(f.valeur)) : tr("profil.sur", nb(f.valeur), nb(f.suivant().n));
			int pd = fini || fete ? Suivi.FIN : Suivi.GRAS, ld = large(d, pd) + (fini && !fete ? p(28) : 0);
			texte(g, court(f.nom, Suivi.GRAS, lt - ld - p(12)), Suivi.GRAS, tx, yy + p(25), CLAIR);
			if (fini && !fete) { signe(g, "coche", bord - p(9), yy + p(25), 24, VIOLET); droite(g, d, pd, bord - p(28), yy + p(25), VIOLET); }
			else droite(g, d, pd, bord, yy + p(25), la ? ORCLAIR : fete ? PALE : DOUX);
			if (fini || fete) { texte(g, court(f.paliers.get(Math.max(1, r) - 1).phrase, Suivi.FIN, lt), Suivi.FIN, tx, yy + p(57), DOUX); continue; }
			texte(g, court(f.suivant().phrase, Suivi.FIN, lt), Suivi.FIN, tx, yy + p(50), DOUX);
			barre(g, tx, yy + p(68), lt, p(8), f.part, f.seule() ? VIOLET : TEINTES[Math.min(4, r + 1)]);
		}
		ascenseur(g, x + a - p(4), y, LIGNES * pas - p(8), defile, LIGNES, n);
		if (!l.isEmpty()) fiche(g, l.get(ou), moi, q.fetes.contains(l.get(ou)), xb, y, b, h);
	}
	private static void indice(GuiGraphicsExtractor g, String s, int x, int yy, int a, int hl) {
		int tx = x + p(92), lt = a - p(92) - p(18);
		panneau(g, x, yy, a, hl, FIN);
		Suivi.rect(g, x + 1, yy + 1, a - 2, hl - 2, alpha(VIOLET, .04));
		medaille(g, "secret", 4, x + p(48), yy + hl / 2, 2, 0xFF8C86A0);
		texte(g, "???", Suivi.GRAS, tx, yy + p(25), VIOLET);
		droite(g, tr("succes.secret"), Suivi.LETTRE, x + a - p(18), yy + p(26), VIOLET);
		boolean deux = large(s, Suivi.FIN) > lt;
		bloc(g, s, Suivi.FIN, tx, yy + p(deux ? 48 : 57), lt, p(22), 2, DOUX, false);
	}

	/** Le fond d'une fiche : lumière et rayons derrière la médaille. */
	private static int fond(GuiGraphicsExtractor g, String cle, int metal, boolean eu, String nom, int x, int y, int w, int h) {
		int mi = x + w / 2, c = eu ? TEINTES[metal] : 0xFF6F8CA8;
		panneau(g, x, y, w, h, FIN);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + p(200), alpha(c, .20), alpha(c, 0));
		g.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
		rayons(g, mi, y + p(88), p(400), .2, alpha(c, .14));
		lueur(g, "halo", mi, y + p(88), p(240), p(230), alpha(c, .34));
		g.disableScissor();
		medaille(g, cle, metal, mi, y + p(84), 3, eu ? 0xFFFFFFFF : 0xFF6F7C8C);
		if (large(nom, GRAND) <= w - p(20)) centre(g, nom, GRAND, mi, y + p(174), TITRE); else centre(g, court(nom, Suivi.NOM, w - p(16)), Suivi.NOM, mi, y + p(174), TITRE);
		return mi;
	}
	private static void fiche(GuiGraphicsExtractor g, Famille f, boolean moi, boolean fete, int x, int y, int w, int h) {
		int r = f.haut(), m = p(18), mi = fond(g, f.cle, f.metal(Math.max(1, r)), r > 0, f.nom, x, y, w, h), yd = y + p(206);
		if (f.dit.size() == 1) bloc(g, f.dit.get(0), Suivi.FIN, mi, yd, w - p(16), p(25), 2, DOUX, true);
		else for (int i = 0; i < Math.min(2, f.dit.size()); i++, yd += p(25)) centre(g, court(f.dit.get(i), Suivi.FIN, w - p(10)), Suivi.FIN, mi, yd, i == 0 ? DOUX : PALE);
		int n = f.paliers.size(), bx = x + w - m;
		for (int i = 1; i <= n; i++) {
			Palier o = f.paliers.get(i - 1);
			int yy = y + p(256) + (i - 1) * p(60), k = f.metal(i);
			boolean ici = !o.eu && i == r + 1 && !fete;
			filet(g, x + m, yy, w - 2 * m);
			medaille(g, f.cle, k, x + m + p(20), yy + p(30), 1, o.eu ? 0xFFFFFFFF : 0xFF5B6674);
			String pts = tr(o.points == 1 ? "succes.plus1" : "succes.plus", o.points);
			droite(g, pts, Suivi.FIN, bx, yy + p(20), o.eu ? VERT : ici ? CLAIR : GRIS);
			texte(g, court(tr("succes.metal" + k), Suivi.GRAS, w - 2 * m - p(58) - large(pts, Suivi.FIN)), Suivi.GRAS, x + m + p(50), yy + p(20), o.eu || ici ? TEINTES[k] : PALE);
			int lq = o.eu ? large(o.quand, Suivi.LETTRE) + p(8) : ici && !f.seule() ? p(128) : 0;
			texte(g, court(o.unite, Suivi.FIN, w - 2 * m - p(50) - lq), Suivi.FIN, x + m + p(50), yy + p(43), o.eu || ici ? DOUX : GRIS);
			if (o.eu) droite(g, o.quand, Suivi.LETTRE, bx, yy + p(43), PALE);
			else if (ici && !f.seule()) barre(g, bx - p(120), yy + p(39), p(120), p(8), f.part, TEINTES[k]);
		}
		filet(g, x + m, y + p(256) + n * p(60), w - 2 * m);
		if (f.rare.isEmpty()) return;
		int lr = w - 2 * m - p(36), yr = y + p(256) + n * p(60) + p(34);
		boolean deux = large(f.rare, Suivi.FIN) > lr;
		signe(g, "groupe", x + m + p(12), yr, 24, SIGNE);
		bloc(g, f.rare, Suivi.FIN, x + m + p(36), yr - (deux ? p(11) : 0), lr, p(22), 2, DOUX, false);
	}

	private void secrets(GuiGraphicsExtractor g, Page q, boolean moi, int x, int y, int w, int h) {
		int a = p(566), xb = x + a + p(14), b = w - a - p(14), pas = (h + p(8)) / LIGNES, hl = pas - p(8), n = q.secrets.size() + 1;
		defile = Math.clamp(defile, 0, Math.max(0, n - LIGNES));
		int large = n > LIGNES ? a - p(12) : a, tx = x + p(92), lt = large - p(110);
		for (int i = 0; i < Math.min(LIGNES, n); i++) {
			int yy = y + i * pas;
			if (defile + i == q.secrets.size()) { indice(g, tr(moi ? "succes.mystere" : q.trouves > q.secrets.size() ? "succes.mystere2" : "succes.mystere"), x, yy, large, hl); continue; }
			Secret s = q.secrets.get(defile + i);
			panneau(g, x, yy, large, hl, 0xFF6E4E9A);
			Suivi.rect(g, x + 1, yy + 1, large - 2, hl - 2, alpha(VIOLET, .10));
			medaille(g, "secret", 4, x + p(48), yy + hl / 2, 2, 0xFFFFFFFF);
			droite(g, s.quand, Suivi.LETTRE, x + large - p(18), yy + p(26), PALE);
			texte(g, court(s.nom, Suivi.GRAS, lt - large(s.quand, Suivi.LETTRE) - p(12)), Suivi.GRAS, tx, yy + p(25), CLAIR);
			texte(g, court(s.phrase, Suivi.FIN, lt), Suivi.FIN, tx, yy + p(57), DOUX);
		}
		ascenseur(g, x + a - p(4), y, LIGNES * pas - p(8), defile, LIGNES, n);
		int mi = fond(g, "secret", 4, q.trouves > 0, q.trouves == 0 ? tr("succes.secrets") : tr(q.trouves == 1 ? "succes.trouve" : "succes.trouves", q.trouves), xb, y, b, h), m = p(18);
		int yy = bloc(g, tr("succes.secretsdit"), Suivi.FIN, mi, y + p(210), b - 2 * m, p(25), 3, DOUX, true) + p(8);
		filet(g, xb + m, yy, b - 2 * m);
		bloc(g, tr("succes.secretspoints", q.pointsSecret), Suivi.FIN, mi, yy + p(26), b - 2 * m, p(25), 2, PALE, true);
	}

	private void titres(GuiGraphicsExtractor g, Page q, boolean moi, int x, int y, int w, int h) {
		int a = (w - p(14)) / 2, xb = x + a + p(14), n = p(18), pas = p(48), vus = (h - p(110)) / pas;
		panneau(g, x, y, a, h, FIN); panneau(g, xb, y, a, h, FIN);
		partie(g, tr(moi ? "profil.testitres" : "profil.sestitres"), x + n, y + p(26), a - 2 * n);
		defile = Math.clamp(defile, 0, Math.max(0, q.titres.size() - vus));
		if (q.titres.isEmpty()) texte(g, tr("profil.aucuntitre"), Suivi.BUT, x + n, y + p(66), PALE);
		for (int k = 0; k < vus && defile + k < q.titres.size(); k++) {
			Titre t = q.titres.get(defile + k);
			int yy = y + p(48) + k * pas, hl = p(44);
			boolean peut = moi && !t.id.isEmpty(), sur = peut && e.zone("titre." + t.id, x + p(8), yy, a - p(20), hl, () -> { if (!t.la && e.demander("titre", "x", t.id)) Echange.clic(1.2F); });
			if (t.la) { Suivi.fond(g, x + p(8), yy, a - p(20), hl, p(50), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), hl, OR); signe(g, "coche", x + a - p(36), yy + p(22), 18, OR); } else if (sur) Suivi.rect(g, x + p(8), yy, a - p(20), hl, 0x12FFFFFF);
			String s = t.id.isEmpty() && !t.la ? tr("profil.dequete") : "";
			if (!s.isEmpty()) droite(g, s, Suivi.LETTRE, x + a - p(28), yy + p(23), PALE);
			int police = t.la ? Suivi.GRAS : Suivi.BUT;
			texte(g, court(t.nom, police, a - p(70) - large(s, Suivi.LETTRE)), police, x + p(24), yy + p(22), t.la ? t.couleur : peut ? CLAIR : DOUX);
		}
		ascenseur(g, x + a - p(8), y + p(48), vus * pas, defile, vus, q.titres.size());
		bloc(g, tr(moi ? "profil.titreaide" : "profil.titreaide2"), Suivi.FIN, x + n, y + h - p(38), a - 2 * n, p(22), 2, PALE, false);
		// ceux que les succès donnent
		partie(g, tr("succes.agagner"), xb + n, y + p(26), a - 2 * n);
		int yy = y + p(66);
		List<String[]> l = new ArrayList<>();
		for (Recompense r : q.recs) if (r.titre) l.add(new String[] { r.nom, tr("succes.apoints", nb(r.seuil)), r.eu ? "1" : "" });
		for (Categorie c : q.cats) if (!c.titre.isEmpty()) l.add(new String[] { c.titre, c.nom, c.eu ? "1" : "" });
		for (String[] t : l) {
			boolean eu = !t[2].isEmpty();
			if (yy > y + p(66)) filet(g, xb + n, yy - p(21), a - 2 * n);
			signe(g, eu ? "coche" : "couronne", xb + n + p(10), yy, 18, eu ? VERT : 0xFF4A6178);
			droite(g, t[1], Suivi.LETTRE, xb + a - n, yy + p(1), PALE);
			texte(g, court(t[0], Suivi.BUT, a - 2 * n - p(38) - large(t[1], Suivi.LETTRE)), Suivi.BUT, xb + n + p(28), yy, eu ? ORCLAIR : DOUX);
			yy += p(42);
		}
		bloc(g, tr("succes.orpartout"), Suivi.FIN, xb + n, y + h - p(38), a - 2 * n, p(22), 2, PALE, false);
	}

	private static void stats(GuiGraphicsExtractor g, Page q, int x, int y, int w, int h) {
		int a = (w - p(14)) / 2, n = p(18);
		for (int i = 0; i < 2; i++) {
			int bx = x + i * (a + p(14));
			List<String[]> l = i == 0 ? q.combat : q.chemin;
			panneau(g, bx, y, a, h, FIN);
			partie(g, tr(i == 0 ? "profil.combat" : "profil.chemin"), bx + n, y + p(26), a - 2 * n);
			for (int k = 0; k < l.size(); k++) {
				int yy = y + p(70) + k * p(46);
				if (k > 0) filet(g, bx + n, yy - p(23), a - 2 * n);
				droite(g, l.get(k)[1], Suivi.GRAS, bx + a - n, yy, i == 1 && k == l.size() - 1 ? ORCLAIR : CLAIR);
				texte(g, court(l.get(k)[0], Suivi.FIN, a - 2 * n - p(10) - large(l.get(k)[1], Suivi.GRAS)), Suivi.FIN, bx + n, yy, DOUX);
			}
		}
	}
}
