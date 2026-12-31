package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Un marchand : ce qu'il vend, ce qu'il rachète, une quantité, un total ; et, chez le Chat Noir Pêcheur, l'expertise des prises. Serveur : ElyndraPNJ, MarchandMod (il refait tous les comptes). */
final class EcranMarchand extends EcranEtal {
	private static final int L = 1240, H = 700;
	/** r : son rayon. unique : se débloque une fois. */
	private record Article(int i, Objet o, double prix, int r, boolean unique, Plus x) {}
	/**
	 * Ce que certaines boutiques ajoutent. seul : un à la fois. sur : on redemande. contenu : on peut regarder dedans. reste : combien il peut encore en prendre (-1 : pas de limite). lot : combien on en reçoit.
	 * pret : quand il sera prêt (0 : maintenant). pieces : des pièces en plus. non : pourquoi ce n'est pas pour lui. notes : ce qu'il y a à savoir.
	 */
	private record Plus(boolean seul, boolean sur, boolean contenu, int reste, int lot, long pret, double pieces, String non, List<String> notes) {}
	/** n : combien le joueur en a. apart : trop rare, « Tout vendre » n'y touche pas. */
	private record Vente(int i, Objet o, double prix, int n, boolean apart, boolean sur) {}
	/** Une prise pas encore expertisée, et ce qu'elle était. */
	private record Brut(int i, Objet o) {}
	private record Trouve(Objet o, String rarete, int c, int r, String mesure, int etoiles, double prix, boolean neuve, boolean record) {}
	private record Tenues(String nom, int n, Apparence v) {}

	private String qui = "";
	private List<Article> achats = List.of();
	private List<String> rayons = List.of();
	private List<Vente> ventes = List.of();
	private Set<Integer> deja = Set.of();
	private @Nullable Tenues tenues;
	/** Ce qu'il dit à un sac sans rien pour lui ; vide : la phrase habituelle. */
	private String vide = "";
	/** collection : Barnabé, ses insectes sont aussi dans le profil. */
	private boolean rachete, parler, collection, vendre, sur;
	private @Nullable Ambiance ambiance;
	private @Nullable Monnaie sous;
	/** avoir : ce qu'il a de la monnaie d'ici. part : quand le marchand s'en va (0 : il reste). */
	private double avoir;
	private long part, armeA;
	private int arme = -1;
	/** verbe : à la place d'« Acheter ». parole : ce qu'il dit. */
	private String verbe = "", parole = "", revenir = "";
	/** examine : l'onglet Expertise est ouvert. examen : quand il a commencé (0 : rien en cours). */
	private boolean expert, examine;
	private List<Brut> bruts = List.of();
	private List<Integer> cases = List.of();
	private List<Trouve> trouves = List.of();
	private int brut = -1, dureeE;
	private long examen, trouvesA;
	private double reste = -1;
	private long demandeA;
	private int rayon, achat = -1, vente = -1, haut, vus = 6;

	EcranMarchand(JsonObject d) { super("marchand", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		List<Article> a = achats;
		List<String> rs = rayons;
		Tenues te = tenues;
		String vi = vide;
		Ambiance am = ambiance;
		Monnaie so = sous;
		String ve = verbe, rv = revenir;
		boolean pa = parler, co = collection, neuf = d.has("achats") || d.has("onglet");               // ouvert : rien ne reste du marchand d'avant
		if (neuf) {
			a = new ArrayList<>();
			rs = new ArrayList<>();
			for (JsonElement x : liste(d, "rayons", 40)) { String s = x.getAsString(); if (s.length() > 60) throw new IllegalStateException("rayon"); rs.add(s); }
			for (JsonElement x : liste(d, "achats", 2000)) { JsonObject o = x.getAsJsonObject(); a.add(new Article(nombre(o, "i", 0, 9999), objet(o), montant(o, "prix"), nombre(o, "r", 0, Math.max(0, rs.size() - 1), 0), oui(o, "unique"), plus(o))); }
			String st = mot(d, "style", 20);
			if (am == null || !am.nom.equals(st)) am = Ambiance.de(st);
			so = null;
			if (d.has("monnaie")) { JsonObject o = d.getAsJsonObject("monnaie"); String qu = mot(o, "quoi", 20); if (!Ambiance.connue(qu)) throw new IllegalStateException("monnaie"); so = new Monnaie(qu, mot(o, "un", 30), mot(o, "plusieurs", 30)); }
			ve = mot(d, "verbe", 30);
			rv = mot(d, "retour", 40);
			te = null;
			if (d.has("tenues")) { JsonObject o = d.getAsJsonObject("tenues"); te = new Tenues(mot(o, "nom", 60), nombre(o, "n", 1, 999), Apparence.lire(o.get("v"))); }
			pa = oui(d, "parler");
			co = oui(d, "collection");
			vi = mot(d, "vide", 160);
		}
		List<Vente> v = new ArrayList<>(), sans = new ArrayList<>();
		for (JsonElement x : liste(d, "ventes", 500)) {
			JsonObject o = x.getAsJsonObject();
			Vente q = new Vente(nombre(o, "i", 0, 9999), objet(o), montant(o, "prix"), nombre(o, "n", 0, 9999), oui(o, "apart"), oui(o, "sur"));
			(q.n > 0 ? v : sans).add(q);
		}
		v.addAll(sans);
		Set<Integer> dj = new HashSet<>();
		for (JsonElement x : liste(d, "deja", 2000)) dj.add(x.getAsInt());
		boolean ra = d.has("ventes"), ex = d.has("expertises");
		List<Brut> br = new ArrayList<>();
		for (JsonElement x : liste(d, "expertises", 64)) { JsonObject o = x.getAsJsonObject(); br.add(new Brut(nombre(o, "i", 0, 99), objet(o))); }
		List<Integer> cs = new ArrayList<>();
		int dure = 0;
		if (d.has("examen")) { JsonObject o = d.getAsJsonObject("examen"); dure = nombre(o, "ms", 50, 60_000); for (JsonElement x : liste(o, "cases", 64)) cs.add(x.getAsInt()); }
		List<Trouve> tr = new ArrayList<>();
		for (JsonElement x : liste(d, "resultats", 64)) {
			JsonObject o = x.getAsJsonObject();
			tr.add(new Trouve(objet(o), mot(o, "rarete", 40), 0xFF000000 | nombre(o, "c", 0, 0xFFFFFF), nombre(o, "r", 0, 9), mot(o, "poids", 30) + ", " + mot(o, "taille", 30), nombre(o, "etoiles", 0, 3), montant(o, "prix"), oui(o, "neuve"), oui(o, "record")));
		}
		long pt = d.has("part") ? Echange.maintenant() + nombre(d, "part", 0, 86_400_000) : 0;
		double av = d.has("avoir") ? montant(d, "avoir") : 0;
		String pl = d.has("parole") ? mot(d, "parole", 200) : neuf ? "" : parole;
		Personnage pe = d.has("onglet") && neuf ? Personnage.lire(d, pl) : personne;
		String onglet = mot(d, "onglet", 20), q = mot(d, "qui", 80), dit = null;
		if (d.has("fait")) {
			JsonObject f = d.getAsJsonObject("fait");
			int k = nombre(f, "n", 0, 99999);
			String nom = mot(f, "nom", 200);
			boolean achete = mot(f, "quoi", 20).equals("achete");
			if (nom.isEmpty()) nom = achete ? acheteNom() : venduNom(k);
			String mots = mot(f, "dit", 200);
			if (achete && am != null) am.achete();
			if (pe != null) pe.affaire(achete);
			dit = !mots.isEmpty() ? mots : achete ? de("achete", k, nom) : de("vendu", k, nom, pieces(montant(f, "total")));
		}
		int j = nombre(d, "jeton", 0, Integer.MAX_VALUE);
		double b = montant(d, "bourse"), re = d.has("reste") ? montant(d, "reste") : -1;
		if (pe != null && !neuf && d.has("parole")) pe.dire(pl);
		personne = pe;
		jeton = j; bourse = b; reste = re; qui = q; achats = a; rayons = rs; tenues = te; parler = pa; collection = co; vide = vi; ventes = v; rachete = ra; deja = dj;
		ambiance = am; sous = so; verbe = ve; revenir = rv; avoir = av; part = pt; parole = pl; arme = -1;
		expert = ex; bruts = br; cases = cs; dureeE = dure; examen = dure > 0 ? Echange.maintenant() : 0;
		if (neuf) trouves = List.of();
		if (!tr.isEmpty()) { trouves = tr; trouvesA = Echange.maintenant(); haut = 0; }
		libre(); sur = false;
		if (!onglet.isEmpty()) oublier();
		if (!onglet.isEmpty()) { vendre = onglet.equals("vendre"); examine = ex && onglet.equals("expertise"); haut = 0; rayon = 0; achat = vente = -1; quantite(1); }
		if (examine && !expert) examine = false;
		if (vendre && !rachete) vendre = false;
		if (brutVu() == null) brut = bruts.isEmpty() ? -1 : bruts.get(0).i;
		if (!examine && !vendre && achats.isEmpty() && tenues == null && rachete) vendre = true;
		if (article() == null) { achat = vusA().isEmpty() ? -1 : vusA().get(0).i; if (!vendre) quantite(1); }
		if (vendable() == null || vendable().n == 0) { int avant = vente; vente = ventes.isEmpty() ? -1 : ventes.get(0).i; if (vendre && avant != vente) quantite(1); }
		if (dit != null) { reussi(dit); quantite(vendre ? n : 1); }
		borner();
	}
	private static Plus plus(JsonObject o) {
		List<String> l = new ArrayList<>();
		for (JsonElement x : liste(o, "notes", 6)) { String s = x.getAsString().replace("§", "").replace("◎", tr("marchand.mot")); if (s.length() > 120) throw new IllegalStateException("note"); l.add(s); }
		int at = nombre(o, "attente", 0, Integer.MAX_VALUE, 0);
		return new Plus(oui(o, "seul"), oui(o, "sur"), oui(o, "contenu"), o.has("reste") ? nombre(o, "reste", 0, 99999) : -1, nombre(o, "lot", 1, 9999, 1), at == 0 ? 0 : Echange.maintenant() + at, o.has("pieces") ? montant(o, "pieces") : 0, mot(o, "non", 120), l);
	}
	/** À vendre, il paie toujours en pièces. */
	@Override protected double fonds() { return sous == null || vendre ? bourse : avoir; }
	private String acheteNom() { Article a = article(); return a == null ? "" : a.o.nom(); }
	private String venduNom(int k) { Vente v = vendable(); return tout || v == null ? de(k > 1 ? "objets" : "objet") : v.o.nom(); }
	private boolean tout;

	private @Nullable Article article() { for (Article a : achats) if (a.i == achat) return a; return null; }
	private @Nullable Brut brutVu() { for (Brut b : bruts) if (b.i == brut) return b; return null; }
	private @Nullable Vente vendable() { for (Vente v : ventes) if (v.i == vente) return v; return null; }
	/** Les articles du rayon ouvert. */
	private List<Article> vusA() { return rayons.isEmpty() ? achats : achats.stream().filter(a -> a.r == rayon).toList(); }
	private boolean onglets() { return expert || rachete && (!achats.isEmpty() || tenues != null); }
	/** Chez le Chat Noir : expertiser, vendre, acheter, dans l'ordre où l'on fait les choses. */
	private List<String> volets() { return expert ? List.of("expertise", "vendre", "acheter") : List.of("acheter", "vendre"); }
	private String volet() { return examine ? "expertise" : vendre ? "vendre" : "acheter"; }
	/** La case des tenues passe devant. */
	private int avant() { return !vendre && tenues != null && rayon == 0 ? 1 : 0; }
	private int nombreCases() { return examine ? trouves.isEmpty() ? bruts.size() : trouves.size() : vendre ? ventes.size() : vusA().size() + avant(); }
	private void borner() { haut = Math.clamp(haut, 0, Math.max(0, (nombreCases() + 1) / 2 - vus)); }

	@Override
	int plus() {
		if (examine) return 0;
		if (vendre) { Vente v = vendable(); return v == null ? 0 : reste < 0 || v.prix <= 0 ? v.n : (int) Math.min(v.n, Math.floor(reste / v.prix + 1e-9)); }
		Article a = article();
		if (a == null || deja.contains(a.i)) return 0;
		if (!a.x.non.isEmpty() || a.x.reste == 0 || Echange.maintenant() < a.x.pret || a.x.pieces > bourse + 1e-9) return 0;
		if (a.unique || a.x.seul) return a.prix <= fonds() + 1e-9 ? 1 : 0;
		int m = (int) Math.min(place(a.o), a.prix <= 0 ? 9999 : Math.floor((fonds() + 1e-9) / a.prix));
		return a.x.reste < 0 ? m : Math.min(m, a.x.reste);
	}
	@Override protected boolean compte() { Article a = article(); return super.compte() && (vendre || a != null && !a.unique && !a.x.seul); }

	// ------------------------------------------------------------------ gestes

	private void change() { quantite(1); sur = false; arme = -1; taire(); Echange.clic(1.1F); }
	private void onglet(String v) {
		if (v.equals(volet()) || examen > 0) return;
		vendre = v.equals("vendre"); examine = v.equals("expertise"); haut = 0; trouves = List.of(); change();
	}
	private void examiner(boolean tout) {
		if (examen > 0 || bruts.isEmpty()) { non(); return; }
		if (tout) envoyer("toutexpertiser"); else envoyer("expertiser", "i", brut);
	}
	private void continuer() { trouves = List.of(); haut = 0; if (bruts.isEmpty() && !ventes.isEmpty()) onglet("vendre"); else change(); }
	private void rayon(int r) { if (r == rayon) return; rayon = r; haut = 0; achat = vusA().isEmpty() ? -1 : vusA().get(0).i; change(); }
	private void prendre(int i) { if (examine) { if (i == brut || examen > 0) return; brut = i; } else if (vendre) { if (i == vente) return; vente = i; } else { if (i == achat) return; achat = i; } change(); }
	private void valider() {
		if (plus() < n) { non(); return; }
		tout = false;
		Article a = article();
		Vente v = vendable();
		if (vendre ? v != null && v.sur : a != null && a.x.sur) {
			long t = Echange.maintenant();
			if (!arme()) { arme = vendre ? vente : achat; armeA = t; Echange.clic(1.1F); return; }
			if (t - armeA < 450) return;                                          // un double clic n'achète rien
		}
		if (vendre) envoyer("vendre", "i", vente, "n", n); else envoyer("acheter", "i", achat, "n", n);
	}
	private boolean arme() { return arme >= 0 && arme == (vendre ? vente : achat) && Echange.maintenant() - armeA < 5000; }
	private double toutVaut() { double t = 0; for (Vente v : ventes) if (!v.apart) t += v.n * v.prix; return t; }
	private void toutVendre() {
		if (toutVaut() <= 0 || reste == 0) { non(); return; }
		long t = Echange.maintenant();
		if (!sur) { sur = true; demandeA = t; Echange.clic(1.1F); return; }
		if (t - demandeA < 500) return;                                          // un double clic ne vide pas le sac
		tout = true;
		envoyer("toutvendre");
	}

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_DOWN ? 2 : c == GLFW.GLFW_KEY_UP ? -2 : c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : 0;
		if (c == GLFW.GLFW_KEY_TAB && onglets()) { List<String> v = volets(); onglet(v.get((v.indexOf(volet()) + 1) % v.size())); return true; }
		if (examine && (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER)) { if (trouves.isEmpty()) examiner(false); else continuer(); return true; }
		if (examine && !trouves.isEmpty() && pas != 0) return true;
		if (pas != 0) {
			List<Integer> l = examine ? bruts.stream().map(Brut::i).toList() : vendre ? ventes.stream().map(Vente::i).toList() : vusA().stream().map(Article::i).toList();
			if (l.isEmpty()) return true;
			int i = Math.clamp(l.indexOf(examine ? brut : vendre ? vente : achat) + pas, 0, l.size() - 1), r = (i + avant()) / 2;
			prendre(l.get(i));
			haut = Math.clamp(haut, Math.max(0, r - vus + 1), r);
			return true;
		}
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0 && !moletteQuantite(v)) { haut += v > 0 ? -1 : 1; borner(); } return true; }

	// ------------------------------------------------------------------ dessin

	private static String de(String cle, Object... a) { return tr("marchand." + cle, a); }

	@Override
	void page(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), marge = ambiance != null && Cadre.connu(ambiance.nom) ? Cadre.epais() : 0, x = gauche(le, w, marge), y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		boolean deux = onglets();
		monnaie = vendre ? null : sous;
		if (part > 0 && Echange.maintenant() >= part) { onClose(); return; }
		fenetre(g, x, y, w, h, ambiance == null ? OR : ambiance.teinte(), marge == 0);
		if (marge > 0) {
			Cadre.tissu(g, ambiance.nom, x + p(92) + large(court(qui, GRAND, w / 2), GRAND), x + w - p(100) - large(pieces(fonds()), Suivi.GRAS) - (parler || collection || !revenir.isEmpty() || part > 0 ? p(230) : p(40)), y + Suivi.trait(2), p(58));
			Cadre.autour(g, ambiance.nom, x, y, w, h, Cadre.pas(), true);
		}
		int d = entete(g, ambiance == null ? "sac" : ambiance.signe(), qui, x, y, w, true), cy = y + p(66);
		if (parler) lien(g, "parler", de("parler"), d, y + p(32), SIGNE, () -> envoyer("parler"));
		if (collection) lien(g, "collection", de("collection"), d, y + p(32), SIGNE, () -> envoyer("collection"));
		if (!revenir.isEmpty()) lien(g, "retour", revenir, d, y + p(32), SIGNE, () -> envoyer("retour"));
		if (part > 0) { long q = (part - Echange.maintenant()) / 1000; d -= lienMot(g, de("part", q / 60, String.format(java.util.Locale.ROOT, "%02d", q % 60)), d, y + p(32), q < 60 ? ORANGE : DOUX); }
		if (deux) {
			int oy = y + p(60), o = p(240), oh = p(48);
			Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
			List<String> vs = volets();
			for (int i = 0; i < vs.size(); i++) {
				String v = vs.get(i), nom = de(v);
				boolean la = v.equals(volet()), dessus = zone("onglet." + v, x + m + i * o, oy, o, oh, () -> onglet(v));
				int ox = x + m + i * o, a = ox + (o - large(nom, la ? Suivi.GRAS : Suivi.BUT) - p(34)) / 2;
				if (la) { g.fillGradient(ox, oy, ox + o, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), o, p(3), OR); }
				signe(g, v.equals("expertise") ? "loupe" : v.equals("vendre") ? "echange" : "sac", a + p(12), oy + oh / 2, 24, la ? ORCLAIR : SIGNE);
				texte(g, nom, la ? Suivi.GRAS : Suivi.BUT, a + p(34), oy + oh / 2, la || dessus ? CLAIR : DOUX);
			}
			cy = oy + p(64);
		}
		int ch = y + h - m - cy, c = p(336), rx = x + w - m - c, bx = x + m, b = rx - p(14) - bx;
		boolean ray = !vendre && !examine && !rayons.isEmpty();
		if (ambiance != null) ambiance.fond(g, x, y, w, h, cy - p(6), mx, my);
		if (ray) {
			int a = p(248);
			pan(g, bx, cy, a, ch);
			texte(g, de("rayons"), Suivi.GRAS, bx + p(16), cy + p(23), Tera.TITRE);
			int pas = Math.min(p(52), (ch - p(56)) / rayons.size()), rh = pas - p(6);
			for (int i = 0; i < rayons.size(); i++) {
				int q = i, ry = cy + p(46) + i * pas;
				boolean la = i == rayon, dessus = zone("rayon." + i, bx + p(14), ry, a - p(28), rh, () -> rayon(q));
				rang(g, la, dessus, bx + p(14), ry, a - p(28), rh);
				texte(g, court(rayons.get(i), Suivi.BUT, a - p(52)), Suivi.BUT, bx + p(26), ry + rh / 2, la || dessus ? CLAIR : DOUX);
			}
			bx += a + p(14); b -= a + p(14);
		}
		pan(g, bx, cy, b, ch);
		pan(g, rx, cy, c, ch);
		if (examine) { prises(g, bx, cy, b, ch); expertise(g, rx, cy, c, ch); }
		else { liste(g, bx, cy, b, ch); fiche(g, rx, cy, c, ch); }
		if (accompagne(le, w, marge)) personne.dessiner(g, bord(le), x, y, h, he, ambiance == null ? "" : ambiance.nom, mx, my);
	}

	/** Un panneau ; plus clair s'il y a quelque chose à voir derrière. */
	private void pan(GuiGraphicsExtractor g, int x, int y, int w, int h) { if (ambiance == null) { panneau(g, x, y, w, h, FIN); return; } Suivi.rect(g, x, y, w, h, 0x300E1927); cadre(g, x, y, w, h, Suivi.trait(1), FIN); }
	private static int lienMot(GuiGraphicsExtractor g, String s, int droite, int milieu, int c) { int l = large(s, Suivi.FIN); texte(g, s, Suivi.FIN, droite - l, milieu, c); signe(g, "sablier", droite - l - p(16), milieu, 18, c); return l + p(44); }
	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		texte(g, vendre ? de("tonsac") : rayons.isEmpty() ? de(verbe.isEmpty() ? "etal" : "choix") : rayons.get(rayon), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		double t = vendre ? toutVaut() : 0;
		if (!vendre && !parole.isEmpty() && (personne == null || !personne.la())) droite(g, court(parole, Suivi.FIN, w - p(60) - large(de("etal"), Suivi.GRAS)), Suivi.FIN, x + w - p(18), y + p(23), PALE);
		if (t > 0 && reste != 0) lien(g, "tout", sur ? de("sur") : de("tout", pieces(reste < 0 ? t : Math.min(t, reste))), x + w - p(18), y + p(23), sur ? ORANGE : SIGNE, this::toutVendre);
		int total = nombreCases(), rh = p(84), pas = p(93), e = p(10), rw = (w - p(28) - e - (total > 0 ? p(4) : 0)) / 2;
		vus = Math.max(1, (h - p(48)) / pas);
		borner();
		if (total == 0) {
			signe(g, "sac", x + w / 2, y + p(180), 34, 0xFF7A6A48);
			centre(g, de(vendre ? "rienavendre" : "rienaacheter"), GRAND, x + w / 2, y + p(250), CLAIR);
			if (vendre) lignes(g, vide.isEmpty() ? de("rienavendre2") : vide, Suivi.BUT, x + p(60), y + p(292), w - p(120), p(28), 2, DOUX, true);
			return;
		}
		List<Article> l = vendre ? List.of() : vusA();
		for (int k = haut * 2; k < Math.min(total, (haut + vus) * 2); k++) {
			int rx = x + p(14) + k % 2 * (rw + e), ry = y + p(46) + (k / 2 - haut) * pas, i = k - avant();
			if (i < 0) {
				boolean la = zone("tenues", rx, ry, rw, rh, () -> envoyer("tenues"));
				rang(g, false, la, rx, ry, rw, rh);
				image(g, tenues.v, true, rx, ry, rh);
				texte(g, court(tenues.nom, Suivi.GRAS, rw - p(96)), Suivi.GRAS, rx + p(82), ry + rh / 2 - p(13), ORCLAIR);
				texte(g, court(de("tenues"), Suivi.FIN, rw - p(96)), Suivi.FIN, rx + p(82), ry + rh / 2 + p(13), DOUX);
			} else if (vendre) {
				Vente v = ventes.get(i);
				boolean la = zone("vente." + v.i, rx, ry, rw, rh, () -> prendre(v.i));
				rang(g, v.i == vente, la, rx, ry, rw, rh);
				viser(v.o, la);
				ligne(g, v.o, v.n > 0, v.n > 0 ? de("tuenas", argent(v.n)) : de("tunenaspas"), v.prix, v.n > 0 ? ORCLAIR : GRIS, rx, ry, rw, rh);
			} else {
				Article a = l.get(i);
				boolean la = zone("achat." + a.i, rx, ry, rw, rh, () -> prendre(a.i)), mien = deja.contains(a.i);
				rang(g, a.i == achat, la, rx, ry, rw, rh);
				viser(a.o, la);
				long at = a.x.pret - Echange.maintenant();
				boolean dispo = !mien && a.x.non.isEmpty() && a.x.reste != 0 && at <= 0;
				String mot = mien ? de("deja") : !a.x.non.isEmpty() ? a.x.non : at > 0 ? de("dans", compte(at)) : a.x.reste == 0 ? de("plus") : a.x.reste > 0 ? a.x.lot > 1 ? de("lotencore", a.x.lot, a.x.reste) : de("encore", a.x.reste) : a.x.lot > 1 ? de("lot", a.x.lot) : "";
				ligne(g, a.o, mien || dispo, mot, mien || !a.x.non.isEmpty() ? -1 : a.prix, !dispo ? GRIS : fonds() + 1e-9 >= a.prix ? ORCLAIR : REFUS, rx, ry, rw, rh, la, i);
			}
		}
		defile(g, x + w - p(9), y + p(46), vus * pas - p(9), haut, vus, (total + 1) / 2);
	}
	/** « 4:32 », « 1 h 05 » */
	private static String compte(long ms) { long s = (ms + 999) / 1000; return s >= 3600 ? duree(ms) : s / 60 + ":" + String.format(java.util.Locale.ROOT, "%02d", s % 60); }
	private static void image(GuiGraphicsExtractor g, Apparence v, boolean la, int x, int y, int h) {
		int k = p(60), kx = x + p(10), ky = y + (h - k) / 2;
		cellule(g, kx, ky, k, la ? 0xFF3F627F : 0xFF2B3947, false);
		v.dessiner(g, kx + k / 2, ky + k / 2, 48);
	}
	/** Un nom (sur deux lignes s'il le faut), un mot, un prix. prix négatif : pas de prix. */
	private void ligne(GuiGraphicsExtractor g, Objet o, boolean la, String sous, double prix, int c, int x, int y, int w, int h) { ligne(g, o, la, sous, prix, c, x, y, w, h, false, 0); }
	private void ligne(GuiGraphicsExtractor g, Objet o, boolean la, String sous, double prix, int c, int x, int y, int w, int h, boolean dessus, int rang) {
		if (ambiance == null || vendre) image(g, o.v(), la, x, y, h);
		else { int k = p(60), kx = x + p(10), ky = y + (h - k) / 2; cellule(g, kx, ky, k, la ? 0xFF3F627F : 0xFF2B3947, false); ambiance.objet(g, dessus, rang, kx + k / 2, ky + k / 2, () -> o.v().dessiner(g, kx + k / 2, ky + k / 2, 48)); }
		if (o.quete() != null) o.quete().marquer(g, x + p(10), y + (h - p(60)) / 2, p(60));
		int tx = x + p(82), n = w - p(94), my = y + h / 2;
		List<String> l = Suivi.couper(o.nom(), Suivi.GRAS, n, 2);
		boolean deux = l.size() > 1;
		for (int i = 0; i < l.size(); i++) texte(g, l.get(i), Suivi.GRAS, tx, my + (deux ? p(-27 + 22 * i) : -p(14)), la ? CLAIR : GRIS);
		int by = my + p(deux ? 23 : 14);
		if (prix == 0) { droite(g, de("gratuit"), Suivi.GRAS, x + w - p(12), by, la ? VERT : GRIS); if (!sous.isEmpty()) texte(g, court(sous, Suivi.FIN, n - p(80)), Suivi.FIN, tx, by, la ? DOUX : ORANGE); return; }
		if (sous.isEmpty()) { sommeGauche(g, prix(prix), Suivi.GRAS, tx - p(1), by, c); return; }
		texte(g, court(sous, Suivi.FIN, n - (prix < 0 ? 0 : p(80))), Suivi.FIN, tx, by, prix < 0 && la ? VERT : la ? DOUX : GRIS);
		if (prix >= 0) sommeDroite(g, prix(prix), Suivi.GRAS, x + w - p(12), by, c);
	}

	private void fiche(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int mi = x + w / 2, m = p(18), k = w - 2 * m, bx = x + m, by = y + h - p(68), u = plus();
		Article a = vendre ? null : article();
		Vente v = vendre ? vendable() : null;
		Objet o = a != null ? a.o : v != null ? v.o : null;
		sansQuantite();
		if (o == null) { if (!nouvelle(g, bx, y + p(60), k, 4)) lignes(g, de(vendre ? "choisisvente" : "choisis"), Suivi.FIN, bx, y + p(60), k, p(25), 3, DOUX, true); return; }
		double prix = a != null ? a.prix : v.prix;
		boolean mien = a != null && deja.contains(a.i), unique = a != null && a.unique, manque = a != null && !mien && fonds() + 1e-9 < prix;
		boolean seul = a != null && a.x.seul;
		long at = a == null ? 0 : a.x.pret - Echange.maintenant();
		if (ambiance == null || vendre) { lueur(g, "halo", mi, y + p(76), 250, 0x60FFD98A); o.v().dessiner(g, mi, y + p(76), 112); }
		else ambiance.vitrine(g, o.v(), mi, y + p(76), 112, x, y, w, h);
		viser(o, dessus(mi - p(62), y + p(14), p(124), p(124)));
		List<String> nom = large(o.nom(), GRAND) <= k ? List.of(o.nom()) : Suivi.couper(o.nom(), Suivi.GRAS, k, 2);
		int z = y + p(156);
		for (String s : nom) { centre(g, s, nom.size() == 1 && large(s, GRAND) <= k ? GRAND : Suivi.GRAS, mi, z, CLAIR); z += p(26); }
		z += p(8);
		if (a != null && a.x.lot > 1) { centre(g, de("lot", a.x.lot), Suivi.FIN, mi, z, DOUX); z += p(25); }
		int fin = by - p(seul ? a.x.contenu ? 170 : 114 : 172);                                                  // au-dessus de la quantité
		if (v != null) { centre(g, v.n > 0 ? de("tuenas", argent(v.n)) : de("tunenaspas"), Suivi.FIN, mi, z, DOUX); z += p(28); }
		int place = Math.max(1, (fin - z) / p(25) + 1);
		if (!nouvelle(g, bx, z, k, place)) {
			if (v != null) {
				if (v.apart) lignes(g, de("apart"), Suivi.FIN, bx, z, k, p(25), place, PALE, true);
				else if (reste >= 0) lignes(g, u < v.n && reste < v.prix ? de("plusrien", qui) : de("reste", pieces(reste)), Suivi.FIN, bx, z, k, p(25), place, u < v.n ? ORANGE : PALE, true);
			} else for (String s : a.x.notes.isEmpty() ? o.description(3) : a.x.notes) {
				if (place <= 0) break;
				List<String> l = Suivi.couper(s, Suivi.FIN, k, Math.min(2, place));
				for (String q : l) { centre(g, q, Suivi.FIN, mi, z, DOUX); z += p(25); }
				place -= l.size();
			}
		}
		if (unique) lignes(g, de("unefois"), Suivi.FIN, bx, by - p(130), k, p(25), 2, PALE, true);
		else if (seul) {
			if (a.x.contenu) { boolean la = zone("contenu", bx, by - p(136), k, p(44), () -> envoyer("contenu", "i", achat)); bouton(g, de("contenu"), null, bx, by - p(136), k, p(44), 0, la); }
		} else {
			quantite(g, bx, by - p(156), k);
			texte(g, de("unite"), Suivi.BUT, bx, by - p(94), DOUX);
			sommeDroite(g, prix(prix), Suivi.GRAS, bx + k, by - p(94), ORCLAIR);
		}
		boolean ok = u >= n && u > 0;
		total(g, de("total"), a != null ? a.x.pieces > 0 ? de("etpieces", tr("marchand.pieces", prix(a.x.pieces))) : de("tuas", prix(fonds())) : de("turecois"), prix * n, !manque, bx, by - p(76), k);
		String t = mien ? de("dejaatoi") : a != null && !a.x.non.isEmpty() ? a.x.non : at > 0 ? de("dans", compte(at)) : a != null && a.x.reste == 0 ? de("plus") : ok && arme() ? de("sur1") : ok && a != null && !verbe.isEmpty() ? verbe : ok && a != null && a.prix == 0 ? de("prendre") : ok ? unique ? de("debloquer") : n > 1 ? de(vendre ? "vendren" : "achetern", argent(n)) : de(vendre ? "vendre" : "acheter")
			: manque ? de("manque", pieces(prix - fonds())) : a != null && a.x.pieces > bourse + 1e-9 ? de("manque", tr("marchand.pieces", prix(a.x.pieces - bourse))) : v == null ? de("sacplein") : v.n == 0 ? de("tunenaspas") : de("demain");
		boolean dessus = zone("principal", bx, by, k, p(50), this::valider);
		bouton(g, court(t, Suivi.GRAS, k - p(20)), null, bx, by, k, p(50), ok && !occupe() ? 1 : 2, dessus && ok);
	}

	// ------------------------------------------------------------------ expertise

	private double avance() { return examen == 0 ? 0 : Math.clamp((Echange.maintenant() - examen) / (double) Math.max(1, dureeE), 0, 1); }
	private static double sort(double k) { k = Math.clamp(k, 0, 1); return 1 - Math.pow(1 - k, 3); }
	private static int alpha(int c, double a) { return EcranFenetre.alpha(c, a); }

	/** À gauche : ce qu'il a rapporté ; ou ce que le Chat Noir vient d'y trouver. */
	private void prises(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean fini = !trouves.isEmpty();
		texte(g, de(fini ? "trouves" : "prises"), Suivi.GRAS, x + p(16), y + p(23), Tera.TITRE);
		int total = nombreCases(), rh = p(84), pas = p(93), e = p(10), rw = (w - p(28) - e - (total > 0 ? p(4) : 0)) / 2;
		vus = Math.max(1, (h - p(48)) / pas);
		borner();
		if (total == 0) {
			signe(g, "loupe", x + w / 2, y + p(180), 34, 0xFF7A6A48);
			centre(g, de("rienaexpertiser"), GRAND, x + w / 2, y + p(250), CLAIR);
			lignes(g, de("rienaexpertiser2"), Suivi.BUT, x + p(60), y + p(292), w - p(120), p(28), 2, DOUX, true);
			return;
		}
		long t = Echange.maintenant() - trouvesA;
		for (int k = haut * 2; k < Math.min(total, (haut + vus) * 2); k++) {
			int rx = x + p(14) + k % 2 * (rw + e), ry = y + p(46) + (k / 2 - haut) * pas;
			if (fini) { double a = sort((t - 70.0 * (k - haut * 2)) / 320); if (a > 0) trouve(g, trouves.get(k), rx, ry + (int) (p(12) * (1 - a)), rw, rh, a); continue; }
			Brut b = bruts.get(k);
			boolean pris = cases.contains(b.i), la = zone("brut." + b.i, rx, ry, rw, rh, () -> prendre(b.i));
			rang(g, examen > 0 ? pris : b.i == brut, la && examen == 0, rx, ry, rw, rh);
			if (pris) { double z = avance(); g.fillGradient(rx + 1, ry + 1, rx + (int) ((rw - 2) * z), ry + rh - 1, 0x207ACFE8, 0x487ACFE8); }
			image(g, b.o.v(), la || pris, rx, ry, rh);
			texte(g, court(b.o.nom(), Suivi.GRAS, rw - p(96)), Suivi.GRAS, rx + p(82), ry + rh / 2 - p(13), CLAIR);
			texte(g, court(de(pris ? "encours" : "aexpertiser"), Suivi.FIN, rw - p(96)), Suivi.FIN, rx + p(82), ry + rh / 2 + p(13), pris ? 0xFF7ACFE8 : DOUX);
		}
		defile(g, x + w - p(9), y + p(46), vus * pas - p(9), haut, vus, (total + 1) / 2);
	}

	private void trouve(GuiGraphicsExtractor g, Trouve q, int x, int y, int w, int h, double a) {
		double v = Voile.mettre(Voile.part() * a);
		rang(g, false, false, x, y, w, h);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + h - 1, alpha(q.c, .05), alpha(q.c, .26));
		Suivi.rect(g, x, y, p(4), h, q.c);
		if (q.r >= 3) lueur(g, "halo", x + p(40), y + h / 2, 120, alpha(q.c, .6));
		image(g, q.o.v(), true, x, y, h);
		int tx = x + p(82), n = w - p(94);
		String mot = q.neuve ? de("neuve") : q.record ? de("record") : "";
		texte(g, court(q.o.nom(), Suivi.GRAS, n), Suivi.GRAS, tx, y + p(20), Suivi.melange(q.c, 0xFFFFFFFF, .35));
		int l = texte(g, court(q.mesure, Suivi.FIN, n), Suivi.FIN, tx, y + p(43), DOUX);
		for (int i = 0; i < q.etoiles; i++) lueur(g, "eclat", tx + l + p(16) + i * p(17), y + p(43), 30, 0xFFFFD66E);
		if (!mot.isEmpty()) texte(g, court(mot, Suivi.LETTRE, n - p(80)), Suivi.LETTRE, tx, y + p(65), q.neuve ? 0xFFC88AFF : ORCLAIR);
		else texte(g, court(q.rarete, Suivi.LETTRE, n - p(80)), Suivi.LETTRE, tx, y + p(65), q.c);
		sommeDroite(g, prix(q.prix), Suivi.GRAS, x + w - p(12), y + p(65), ORCLAIR);
		Voile.mettre(v);
	}

	/** À droite : la prise sous la loupe, puis ce que tout cela vaut. */
	private void expertise(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int mi = x + w / 2, m = p(18), k = w - 2 * m, bx = x + m, by = y + h - p(68), oy = y + p(120);
		sansQuantite();
		if (!trouves.isEmpty()) {
			Trouve top = trouves.get(0);
			double tout = 0;
			for (Trouve q : trouves) { tout += q.prix; if (q.r > top.r || q.r == top.r && q.prix > top.prix) top = q; }
			long t = Echange.maintenant() - trouvesA;
			double a = sort(t / 420.0);
			g.pose().pushMatrix(); g.pose().translate(mi, oy); g.pose().rotate((float) (t / 5200.0)); lueur(g, "rayons", 0, 0, 300 * a, alpha(top.c, .5)); g.pose().popMatrix();
			lueur(g, "halo", mi, oy, 260, alpha(top.c, .55));
			top.o.v().dessiner(g, mi, oy, 128);
			int z = y + p(218);
			for (String s : Suivi.couper(top.o.nom(), Suivi.TITRE, k, 2)) { centre(g, s, Suivi.TITRE, mi, z, Suivi.melange(top.c, 0xFFFFFFFF, .35)); z += p(30); }
			centre(g, top.rarete, Suivi.FIN, mi, z, top.c);
			if (!nouvelle(g, bx, z + p(34), k, 2)) centre(g, top.mesure, Suivi.FIN, mi, z + p(30), DOUX);
			total(g, de(trouves.size() > 1 ? "valenttout" : "vaut"), "", tout, true, bx, by - p(76) - p(60), k);
			boolean v = zone("vendretrouves", bx, by - p(60), k, p(50), () -> onglet("vendre")), c = zone("continuer", bx, by, k, p(50), this::continuer);
			bouton(g, de("allervendre"), null, bx, by - p(60), k, p(50), 1, v);
			bouton(g, de("continuer"), null, bx, by, k, p(50), 0, c);
			return;
		}
		Brut b = brutVu();
		if (examen > 0) for (Brut q : bruts) if (!cases.isEmpty() && q.i == cases.get(Math.min(cases.size() - 1, (int) (avance() * cases.size())))) b = q;
		if (b == null) { if (!nouvelle(g, bx, y + p(60), k, 4)) lignes(g, de("choisisprise"), Suivi.FIN, bx, y + p(60), k, p(25), 3, DOUX, true); return; }
		lueur(g, "halo", mi, oy, 260, examen > 0 ? 0x907ACFE8 : 0x50FFD98A);
		b.o.v().dessiner(g, mi, oy, 128);
		centre(g, court(b.o.nom(), GRAND, k), GRAND, mi, y + p(226), CLAIR);
		if (examen > 0) {
			// la loupe passe et repasse sur la prise
			double t = (Echange.maintenant() - examen) / 1000.0, z = avance();
			g.nextStratum();
			int lx = mi + (int) (p(46) * Math.sin(t * 3.1)), ly = oy + (int) (p(34) * Math.sin(t * 4.3 + 1));
			lueur(g, "halo", lx, ly, 120, 0x80DDF6FF);
			signe(g, "loupe", lx + p(6), ly + p(6), 34, 0xFFFFFFFF);
			centre(g, de("etape" + Math.min(3, 1 + (int) (z * 3))), Suivi.FIN, mi, y + p(262), 0xFF7ACFE8);
			barre(g, bx, by - p(30), k, p(12), z, 0xFF7ACFE8);
		} else if (!nouvelle(g, bx, y + p(262), k, 4)) lignes(g, de("expliquer"), Suivi.FIN, bx, y + p(262), k, p(25), 4, DOUX, true);
		boolean deux = bruts.size() > 1 && examen == 0;
		if (deux) { boolean la = zone("toutexpertiser2", bx, by - p(60), k, p(50), () -> examiner(true)); bouton(g, de("toutexpertiser", bruts.size()), null, bx, by - p(60), k, p(50), 0, la); }
		boolean la = zone("principal", bx, by, k, p(50), () -> examiner(false));
		bouton(g, de(examen > 0 ? "encours" : "expertiser"), null, bx, by, k, p(50), examen > 0 || occupe() ? 2 : 1, la && examen == 0);
	}
}
