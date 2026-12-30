package fr.elyndra.client;

import static fr.elyndra.client.EcranMenu.*;
import static fr.elyndra.client.EcranProfil.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/**
 * Ses quêtes, dans l'onglet Quêtes de son profil (serveur : ElyndraPNJ, PageQuetes). À gauche les listes, à droite tout sur celle qu'on a choisie, demandé une quête à la fois.
 * Le serveur n'envoie que ce que le joueur sait déjà : une étape à venir n'est jamais nommée, un endroit à chercher n'est jamais montré.
 * Le profil de quelqu'un d'autre, et un serveur plus ancien, gardent la page simple d'EcranProfil.
 */
final class JournalQuetes {
	static final int COURS = 0, DISPO = 1, MISSIONS = 2, FINIES = 3;
	private static final String[] NOMS = { "encours", "dispo", "missions", "finies" };
	private static final int[] GENRES = { 0xFFFF8A3D, 0xFFFFD84A, VERT };
	private static final long GARDE = 350;

	private record But(String texte, long fait, long total) { boolean fini() { return fait >= total; } }
	/** etat : -1 en cours ou finie, 0 à prendre, 1 bientôt de retour (à l'heure fin). connue : déjà faite ou déjà commencée. */
	private record Quete(String id, String nom, int genre, String texte, String qui, int niveau, int chapitre, double heures, String etape, List<But> buts, boolean vue, boolean fixe, boolean rendre, String a, long finie, int fois, int etat, long fin, boolean connue) {}
	private record Mission(String nom, String icone, long fait, long but, long or, long xp, int eclats, boolean cle) { boolean finie() { return fait >= but; } }
	private record Missions(List<Mission> jour, @Nullable Mission semaine, int echange, int or, int eclats, long finJour, long finSemaine) {}
	record Donnees(List<Quete> cours, List<Quete> dispo, List<Quete> finies, @Nullable Missions missions, int chapitres, int lus, int services, long decalage, String voir) {}
	private record Gain(String sorte, String nom, long nombre, long base, Apparence v) {}
	private record Fiche(String id, List<String> etapes, boolean suite, String a, boolean groupe, int lieu, boolean abandon, List<String> recit, String fin, String finQui, boolean surprise, List<Gain> gains) {}

	private final EcranProfil e;
	private int onglet, filtre = -1;
	private final String[] choisies = { "", "", "", "" };
	private final double[] defils = new double[4];
	private double defilFiche, defilMax, ficheMax;
	private @Nullable Donnees d;
	/** Les fiches reçues, et celles à redemander parce que la page a bougé : l'ancienne reste affichée en attendant la nouvelle. */
	private final Map<String, Fiche> fiches = new HashMap<>();
	private final java.util.Set<String> vieilles = new java.util.HashSet<>();
	private String attendue = "", vise = "", confirme = "";
	private long attendueA, viseA;
	private boolean cherche, deplie;
	private String mots = "";
	private int vueHaut = Integer.MIN_VALUE, vueBas = Integer.MAX_VALUE, separe;

	JournalQuetes(EcranProfil e) { this.e = e; }

	// ------------------------------------------------------------------ lecture

	static boolean la(JsonObject p) { return p.has("dispo"); }

	static Donnees lire(JsonObject p) {
		Missions m = null;
		if (p.has("missions")) {
			JsonObject o = p.getAsJsonObject("missions");
			List<Mission> l = new ArrayList<>();
			for (JsonElement x : liste(o, "jour", 8)) l.add(mission(x.getAsJsonObject()));
			m = new Missions(l, o.has("semaine") ? mission(o.getAsJsonObject("semaine")) : null, nombre(o, "echange", 0, 99, 0), nombre(o, "bor", 0, 9_999_999, 0), nombre(o, "bec", 0, 9999, 0), somme(o, "finj"), o.has("fins") ? somme(o, "fins") : 0);
		}
		return new Donnees(quetes(p, "cours"), quetes(p, "dispo"), quetes(p, "finies"), m, nombre(p, "chapitres", 0, 9999), nombre(p, "lus", 0, 9999), nombre(p, "services", 0, 9999), somme(p, "t") - System.currentTimeMillis(), mot(p, "voir", 80));
	}
	private static Mission mission(JsonObject o) { return new Mission(mot(o, "n", 120), modele(o, "ic"), somme(o, "f"), Math.max(1, somme(o, "b")), somme(o, "or"), somme(o, "xp"), nombre(o, "ec", 0, 9999, 0), oui(o, "cle")); }
	private static List<Quete> quetes(JsonObject p, String k) {
		List<Quete> l = new ArrayList<>();
		for (JsonElement x : liste(p, k, 500)) {
			JsonObject q = x.getAsJsonObject();
			List<But> b = new ArrayList<>();
			for (JsonElement y : liste(q, "buts", 12)) { JsonArray a = y.getAsJsonArray(); b.add(new But(borne(a.get(0).getAsString(), 240), positif(a.get(1).getAsLong()), Math.max(1, positif(a.get(2).getAsLong())))); }
			double h = q.has("rep") ? q.get("rep").getAsDouble() : 0;
			if (!(h >= 0 && h < 1e6)) throw new IllegalStateException("rep");
			String id = mot(q, "id", 80), nom = mot(q, "n", 120);
			if (id.isEmpty() || nom.isEmpty()) throw new IllegalStateException("quete");
			l.add(new Quete(id, nom, nombre(q, "g", 0, 2), mot(q, "texte", 600), mot(q, "qui", 80), nombre(q, "niv", 0, 9999, 0), nombre(q, "ch", 0, 999, 0), h, mot(q, "etape", 300), List.copyOf(b), oui(q, "vue"), oui(q, "fixe"), oui(q, "rendre"), mot(q, "a", 80),
				q.has("fini") ? somme(q, "fini") : 0, nombre(q, "fois", 0, Integer.MAX_VALUE, 0), nombre(q, "etat", 0, 1, -1), q.has("fin") ? somme(q, "fin") : 0, oui(q, "connue")));
		}
		return List.copyOf(l);
	}
	private static long positif(long n) { if (n < 0) throw new IllegalStateException("compte"); return n; }

	void recevoir(Donnees n) {
		boolean neuf = d == null;
		d = n;
		vieilles.addAll(fiches.keySet());
		attendue = "";
		if (n.missions == null && onglet == MISSIONS) onglet = COURS;
		if (!n.voir.isEmpty()) for (int o : new int[] { COURS, FINIES, DISPO }) for (Quete q : de(o)) if (q.id.equals(n.voir)) { onglet = o; choisies[o] = q.id; filtre = -1; mots = ""; defils[o] = 0; montrer = true; o = 9; break; }
		if (neuf && n.voir.isEmpty()) onglet = COURS;
		if (!confirme.isEmpty() && n.cours.stream().noneMatch(q -> q.id.equals(confirme))) confirme = "";
	}
	private boolean montrer;

	void recevoirFiche(JsonObject o) {
		List<String> et = textes(o, "etapes", 60, 300), re = textes(o, "recit", 12, 1200);
		List<Gain> g = new ArrayList<>();
		for (JsonElement x : liste(o, "gains", 40)) { JsonObject q = x.getAsJsonObject(); long n = somme(q, "q"); g.add(new Gain(mot(q, "g", 20), mot(q, "n", 200), n, q.has("b") ? somme(q, "b") : n, Apparence.lire(q.get("v")))); }
		String id = mot(o, "id", 80);
		if (id.isEmpty()) throw new IllegalStateException("fiche");
		Fiche f = new Fiche(id, et, oui(o, "suite"), mot(o, "a", 80), oui(o, "groupe"), nombre(o, "lieu", 0, 2, 0), oui(o, "abandon"), re, mot(o, "fin", 1200), mot(o, "finqui", 80), oui(o, "surprise"), g);
		fiches.put(id, f);
		vieilles.remove(id);
		if (attendue.equals(id)) attendue = "";
	}
	private static List<String> textes(JsonObject o, String k, int max, int long_) { List<String> l = new ArrayList<>(); for (JsonElement x : liste(o, k, max)) l.add(borne(x.getAsString(), long_)); return l; }

	// ------------------------------------------------------------------ gestes

	private List<Quete> de(int o) { return o == COURS ? d.cours : o == DISPO ? d.dispo : o == FINIES ? d.finies : List.of(); }
	private void aller(int o) { if (o == onglet) return; onglet = o; Echange.clic(1.1F); e.taire(); confirme = ""; cherche = false; mots = ""; filtre = -1; defilFiche = 0; deplie = false; }
	private void choisir(Quete q) { if (q.id.equals(choisies[onglet])) return; choisies[onglet] = q.id; defilFiche = 0; confirme = ""; deplie = false; e.taire(); Echange.clic(1.1F); }
	private void suivre(Quete q) { if (q.fixe) { Echange.clic(.6F); return; } if (e.demander("quete", "x", q.id)) Echange.clic(1.2F); }
	private void abandonner(Quete q) { if (e.demander("abandonner", "x", q.id)) { confirme = ""; Echange.clic(.8F); } }
	private void filtrer(int g) { filtre = g; defils[onglet] = 0; Echange.clic(1.1F); }
	private void chercher() { cherche = !cherche; mots = ""; defils[onglet] = 0; Echange.clic(1.1F); }

	boolean ecrit() { return cherche; }
	void ecrire(String s) { if (cherche && mots.length() + s.length() <= 30) { mots += s; defils[onglet] = 0; } }
	/** Vrai : la touche est prise. */
	boolean touche(boolean echap, boolean efface, int fleche) {
		if (cherche) {
			if (echap) { cherche = false; mots = ""; }
			else if (efface) { if (!mots.isEmpty()) mots = mots.substring(0, mots.offsetByCodePoints(mots.length(), -1)); }
			else if (fleche == 0) return true;
			if (fleche == 0) return true;
		}
		if (fleche == 0) return false;
		List<Quete> l = new ArrayList<>();
		for (Object o : rangs()) if (o instanceof Quete q) l.add(q);
		if (l.isEmpty()) return true;
		choisir(l.get(Math.clamp(l.indexOf(choisie()) + fleche, 0, l.size() - 1)));
		montrer = true;
		return true;
	}
	void molette(double v, double mx) { if (mx >= separe) defilFiche = Math.clamp(defilFiche - v * p(54), 0, Math.max(0, ficheMax)); else defils[onglet] = Math.clamp(defils[onglet] - v * p(76), 0, Math.max(0, defilMax)); }

	private @Nullable Quete choisie() {
		if (onglet == MISSIONS) return null;
		Quete premiere = null;
		for (Object o : rangs()) if (o instanceof Quete q) { if (q.id.equals(choisies[onglet])) return q; if (premiere == null) premiere = q; }
		return premiere;
	}

	/** La fiche de la quête choisie : demandée après un court instant (les flèches peuvent en passer dix), et redemandée si la page a changé. */
	private @Nullable Fiche fiche(Quete q) {
		if (q.etat >= 0 && !q.connue) return null;
		Fiche f = fiches.get(q.id);
		long t = Echange.maintenant();
		if (!q.id.equals(vise)) { vise = q.id; viseA = t; }
		if ((f == null || vieilles.contains(q.id)) && (!attendue.equals(q.id) || t - attendueA > 3000) && t - viseA > (f == null ? 60 : GARDE) && e.demanderFiche(q.id)) { attendue = q.id; attendueA = t; }
		return f;
	}

	// ------------------------------------------------------------------ petites aides

	private static String simple(String s) { return java.text.Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("œ", "oe"), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").strip(); }
	private static String t(String k, Object... a) { return tr("profil.j." + k, a); }
	/** « 2 jours », « 5 h 12 », « 40 min ». */
	private String reste(long fin) {
		long s = Math.max(0, fin - System.currentTimeMillis() - d.decalage) / 1000, h = s / 3600;
		return h >= 48 ? tr("activites.jours", h / 24) : h >= 24 ? tr("activites.jour", h - 24) : h > 0 ? tr("activites.heures", h, String.format(Locale.ROOT, "%02d", s / 60 % 60)) : tr("activites.minutes", Math.max(1, s / 60));
	}
	/** « chaque jour », « chaque semaine », « tous les 3 jours » ; vide si elle ne revient pas. */
	private static String revient(Quete q) {
		if (q.heures <= 0) return "";
		if (q.heures < 1) return t("souvent");
		return q.heures <= 24 ? t("chaquejour") : q.heures >= 160 && q.heures <= 170 ? t("chaquesemaine") : t("touslesjours", Math.round(q.heures / 24));
	}
	private static String date(long ms) {
		boolean en = !Minecraft.getInstance().options.languageCode.startsWith("fr");
		var j = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
		boolean an = j.getYear() == java.time.LocalDate.now().getYear();
		return j.format(DateTimeFormatter.ofPattern(en ? an ? "MMMM d" : "MMMM d, yyyy" : an ? "d MMMM" : "d MMMM yyyy", en ? Locale.ENGLISH : Locale.FRANCE));
	}
	private static void losange(GuiGraphicsExtractor g, int cx, int cy, int r, int c) { for (int i = -r; i <= r; i++) { int l = r - Math.abs(i); g.fill(cx - l, cy + i, cx + l + 1, cy + i + 1, c); } }
	private static void parchemin(GuiGraphicsExtractor g, Quete q, int cx, int cy, int t) {
		boolean h = q.genre == 0;
		objet(g, "elyndra:parchemin_" + (h ? "histoire" : "service") + (q.finie > 0 || q.fois > 0 ? h ? "_finie" : "_fini" : q.etat >= 0 ? "_attente" : "_encours"), cx, cy, t);
	}
	private boolean zone(String nom, int x, int y, int w, int h, Runnable r) {
		int a = Math.max(y, vueHaut), b = Math.min(y + h, vueBas);
		return b > a && e.zone(nom, x, a, w, b - a, r);
	}
	private boolean dessus(int x, int y, int w, int h) { int a = Math.max(y, vueHaut), b = Math.min(y + h, vueBas); return b > a && e.dessus(x, a, w, b - a); }
	private void vue(GuiGraphicsExtractor g, int x, int y, int w, int h) { vueHaut = y; vueBas = y + h; g.enableScissor(x, y, x + w, y + h); }
	private void finVue(GuiGraphicsExtractor g) { g.disableScissor(); vueHaut = Integer.MIN_VALUE; vueBas = Integer.MAX_VALUE; }
	private static void barreDefil(GuiGraphicsExtractor g, int x, int y, int h, double de, double max) {
		if (max <= 0) return;
		int k = Math.max(p(36), (int) (h * (double) h / (h + max)));
		Suivi.rect(g, x, y, p(4), h, 0x60060B12);
		Suivi.rect(g, x, y + (int) Math.round((h - k) * de / max), p(4), k, BORD);
	}

	// ------------------------------------------------------------------ dessin

	private record Titre(int sorte, String nom, int couleur, String droite) {}
	private record Chapitres() {}
	private record Vide(String texte) {}

	/** Ce que montre la liste ouverte, de haut en bas : des titres de parties et des quêtes. */
	private List<Object> rangs() {
		List<Object> l = new ArrayList<>();
		String m = simple(mots);
		Predicate<Quete> f = q -> (filtre < 0 || q.genre == filtre) && (m.isEmpty() || simple(q.nom).contains(m) || simple(q.qui).contains(m));
		if (onglet == COURS) {
			ajouter(l, 9, t("arendre"), VERT, d.cours.stream().filter(q -> q.rendre).filter(f).toList(), "");
			List<Quete> h = d.cours.stream().filter(q -> !q.rendre && q.genre == 0).filter(f).toList();
			if (m.isEmpty()) {
				l.add(new Titre(0, tr("profil.genre0"), GENRES[0], d.lus < d.chapitres ? t("chapitre", Math.min(d.chapitres, d.lus + 1), d.chapitres) : t("toutlu", d.chapitres)));
				if (d.chapitres > 0) l.add(new Chapitres());
				l.addAll(h);
				if (h.isEmpty() && d.cours.stream().noneMatch(q -> q.genre == 0)) { Quete s = d.dispo.stream().filter(q -> q.genre == 0).findFirst().orElse(null); l.add(new Vide(s != null && !s.qui.isEmpty() ? t("prochain", s.qui) : t("pasdechapitre"))); }
			} else l.addAll(h);
			ajouter(l, 1, t("services"), GENRES[1], d.cours.stream().filter(q -> !q.rendre && q.genre == 1).filter(f).toList(), d.services > 0 ? t(d.services > 1 ? "rendus" : "rendu", d.services) : "");
			ajouter(l, 2, t("taches"), GENRES[2], d.cours.stream().filter(q -> !q.rendre && q.genre == 2).filter(f).toList(), "");
		} else if (onglet == DISPO) {
			for (int g = 0; g < 3; g++) { int k = g; ajouter(l, g, g == 0 ? tr("profil.genre0") : t(g == 1 ? "services" : "taches"), GENRES[g], d.dispo.stream().filter(q -> q.etat == 0 && q.genre == k).filter(f).toList(), ""); }
			ajouter(l, 8, t("bientot"), SIGNE, d.dispo.stream().filter(q -> q.etat == 1).filter(f).toList(), "");
		} else if (onglet == FINIES) d.finies.stream().filter(f).forEach(l::add);
		return l;
	}
	private static void ajouter(List<Object> l, int sorte, String nom, int c, List<Quete> q, String droite) { if (q.isEmpty()) return; l.add(new Titre(sorte, nom, c, droite)); l.addAll(q); }

	private static int haut(Object o, boolean premier) { return o instanceof Titre ? p(premier ? 40 : 52) : o instanceof Chapitres ? p(34) : o instanceof Vide ? p(44) : p(72); }

	void dessiner(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(646), b = w - a - p(16), xb = x + a + p(16), m = p(18);
		separe = xb - p(8);
		panneau(g, x, y, a, h, FIN);
		int ox = x + m;
		boolean loupe = onglet != MISSIONS && de(onglet).size() > 6;
		if (cherche) {
			int lw = a - 2 * m - p(38);
			Suivi.rect(g, ox - p(6), y + p(8), lw, p(32), 0xD0050A11); cadre(g, ox - p(6), y + p(8), lw, p(32), Suivi.trait(1), BORD);
			signe(g, "loupe", ox + p(10), y + p(24), 18, SIGNE);
			if (mots.isEmpty()) texte(g, t("chercher"), Suivi.FIN, ox + p(32), y + p(24), PALE);
			int l = mots.isEmpty() ? 0 : texte(g, court(mots, Suivi.BUT, lw - p(50)), Suivi.BUT, ox + p(30), y + p(24), CLAIR);
			if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, ox + p(31) + l, y + p(15), Suivi.trait(2), p(18), CLAIR);
			signe(g, "croix", x + a - m - p(8), y + p(24), 18, zone("chercher.non", x + a - m - p(26), y + p(6), p(36), p(36), this::chercher) ? CLAIR : DOUX);
		} else {
			for (int i = 0; i < 4; i++) {
				if (i == MISSIONS && d.missions == null) continue;
				int n = i;
				boolean ici = onglet == i;
				String s = i == DISPO ? t("dispo") : i == MISSIONS ? t("missions") : tr("profil." + NOMS[i]), c = i == MISSIONS ? d.missions.jour.stream().filter(Mission::finie).count() + "/" + d.missions.jour.size() : String.valueOf(i == DISPO ? d.dispo.stream().filter(q -> q.etat == 0).count() : de(i).size());
				int l = large(s, ici ? Suivi.GRAS : Suivi.BUT), k = large(c, Suivi.LETTRE);
				boolean sur = zone(NOMS[i], ox - p(8), y + p(4), l + k + p(24), p(40), () -> aller(n));
				texte(g, s, ici ? Suivi.GRAS : Suivi.BUT, ox, y + p(25), ici || sur ? CLAIR : PALE);
				texte(g, c, Suivi.LETTRE, ox + l + p(8), y + p(26), ici ? OR : GRIS);
				if (ici) Suivi.rect(g, ox, y + p(43), l + k + p(8), p(3), OR);
				ox += l + k + p(32);
			}
			if (loupe) signe(g, "loupe", x + a - m - p(8), y + p(24), 18, zone("chercher", x + a - m - p(26), y + p(6), p(36), p(36), this::chercher) ? CLAIR : SIGNE);
		}
		filet(g, x, y + p(46), a);
		if (onglet == MISSIONS) { missions(g, d.missions, x, y + p(47), a, h - p(47)); reglement(g, d.missions, xb, y, b, h); return; }

		int haut = y + p(48), bas = y + h - p(2);
		if (onglet == FINIES && d.finies.size() > 6) {
			int fx = x + m;
			for (int i = -1; i < 3; i++) {
				int n = i;
				String s = i < 0 ? t("tout") : i == 0 ? tr("profil.genre0") : t(i == 1 ? "services" : "taches2");
				int l = large(s, Suivi.FIN) + p(24);
				boolean sur = zone("filtre." + i, fx, haut + p(8), l, p(28), () -> filtrer(n)), ici = filtre == i;
				Suivi.rect(g, fx, haut + p(8), l, p(28), ici ? 0x906B5423 : sur ? 0x18FFFFFF : 0x0CFFFFFF);
				cadre(g, fx, haut + p(8), l, p(28), Suivi.trait(1), ici ? OR : LISERE);
				texte(g, s, Suivi.FIN, fx + p(12), haut + p(22), ici ? ORCLAIR : DOUX);
				fx += l + p(8);
			}
			haut += p(42);
		}
		Missions ms = d.missions;
		if (onglet == COURS && ms != null && !cherche) {
			bas -= p(48);
			boolean sur = zone("missions.bas", x + 1, bas, a - 2, p(48), () -> aller(MISSIONS));
			Suivi.rect(g, x + 1, bas, a - 2, p(48), sur ? 0x30FFFFFF : 0x40060B12); filet(g, x, bas, a);
			signe(g, "sablier", x + m + p(9), bas + p(25), 18, SIGNE);
			int l = texte(g, t("missionsdujour"), Suivi.FIN, x + m + p(28), bas + p(25), sur ? CLAIR : DOUX), k = x + m + p(28) + l + p(20);
			for (Mission z : ms.jour) { losange(g, k, bas + p(24), p(6), z.finie() ? VERT : 0xFF35506A); if (!z.finie()) losange(g, k, bas + p(24), p(4), 0xFF0E1927); k += p(20); }
			droite(g, t("encore", reste(ms.finJour)), Suivi.FIN, x + a - m, bas + p(25), PALE);
		}
		derouler(g, x, haut, a, bas - haut);

		panneau(g, xb, y, b, h, FIN);
		Quete q = choisie();
		if (q != null) fiche(g, q, xb, y, b, h);
		else { objet(g, "elyndra:parchemin_service_attente", xb + b / 2, y + h / 2 - p(30), 96); }
	}

	private void derouler(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		List<Object> l = rangs();
		Quete la = choisie();
		int total = p(4), m = p(18);
		for (int i = 0; i < l.size(); i++) { if (montrer && l.get(i) == la) { montrer = false; int r = haut(la, false); defils[onglet] = Math.clamp(defils[onglet], total + r - h + p(8), Math.max(0, total - p(i > 0 && l.get(i - 1) instanceof Titre ? 48 : 4))); } total += haut(l.get(i), i == 0); }
		montrer = false;
		defilMax = Math.max(0, total + p(4) - h);
		double de = defils[onglet] = Math.clamp(defils[onglet], 0, defilMax);
		if (l.stream().noneMatch(Quete.class::isInstance) && (onglet != COURS || !mots.isEmpty())) {
			centre(g, !mots.isEmpty() || filtre >= 0 ? t("rientrouve") : onglet == DISPO ? t("riendispo") : tr("profil.aucunefinie"), Suivi.BUT, x + w / 2, y + h / 2 - p(14), DOUX);
			if (onglet == DISPO && mots.isEmpty()) for (String s : Suivi.couper(t("riendispo2"), Suivi.FIN, w - p(120), 2)) centre(g, s, Suivi.FIN, x + w / 2, y + h / 2 + p(16), PALE);
			return;
		}
		vue(g, x + 1, y, w - 2, h);
		int yy = y + p(4) - (int) Math.round(de);
		for (int i = 0; i < l.size(); i++) {
			Object o = l.get(i);
			int k = haut(o, i == 0);
			if (yy + k > y && yy < y + h) switch (o) {
				case Titre t -> {
					int mi = yy + k - p(20), tl = texte(g, t.nom, Suivi.GRAS, x + m, mi, t.couleur), dl = t.droite.isEmpty() ? 0 : large(t.droite, Suivi.FIN) + p(12);
					g.fillGradient(x + m + tl + p(12), mi + p(1), x + w - m - dl, mi + p(1) + Suivi.trait(1), t.couleur & 0xFFFFFF | 0x60000000, t.couleur & 0xFFFFFF | 0x60000000);
					if (dl > 0) droite(g, t.droite, Suivi.FIN, x + w - m, mi, DOUX);
				}
				case Chapitres c -> chapitres(g, x + m, yy + p(12), w - 2 * m);
				case Vide v -> {
					boolean suite = d.dispo.stream().anyMatch(q -> q.genre == 0);
					texte(g, court(v.texte, Suivi.BUT, w - 2 * m), Suivi.BUT, x + m, yy + p(18), !suite ? PALE : zone("prochain", x + m, yy, w - 2 * m, p(36), () -> aller(DISPO)) ? CLAIR : SIGNE);
				}
				case Quete q -> rang(g, q, x + p(8), yy, w - p(20), k - p(4), q == la);
				default -> {}
			}
			yy += k;
		}
		finVue(g);
		barreDefil(g, x + w - p(7), y + p(4), h - p(8), de, defilMax);
	}

	/** Un losange par chapitre : lu, en cours, à venir (sans son nom). */
	private void chapitres(GuiGraphicsExtractor g, int x, int y, int w) {
		int n = d.chapitres, pas = n < 2 ? 0 : Math.min(p(38), (w - p(16)) / (n - 1)), r = p(6), x0 = x + p(8);
		for (int i = 0; i < n; i++) {
			int c = i + 1, cx = x0 + i * pas;
			Quete q = null, enCours = null;
			for (Quete z : d.finies) if (z.chapitre == c) q = z;
			for (Quete z : d.cours) if (z.chapitre == c) enCours = z;
			if (i > 0) Suivi.rect(g, cx - pas + r + p(3), y, pas - 2 * r - p(5), Suivi.trait(1), q != null || enCours != null ? 0xA0FF8A3D : 0x5035506A);
			if (enCours != null) {
				double b = .5 + .5 * Math.sin(Echange.maintenant() / 420.0);
				losange(g, cx, y, r + p(4), (int) (40 + 70 * b) << 24 | 0xFF8A3D);
				losange(g, cx, y, r, 0xFFFFE7B0); losange(g, cx, y, r - p(3), 0xFFFF8A3D);
			} else if (q != null) losange(g, cx, y, r, 0xFFFF8A3D);
			else { losange(g, cx, y, r, 0xFF35506A); losange(g, cx, y, r - p(2), 0xFF0B1521); }
			Quete z = q != null ? q : enCours;
			if (dessus(cx - pas / 2, y - p(12), Math.max(p(16), pas), p(24))) e.bulle(z == null ? t("chapitreavenir", c) : t("chapitrenom", c, z.nom));
		}
	}

	private void rang(GuiGraphicsExtractor g, Quete q, int x, int y, int w, int h, boolean la) {
		boolean fini = onglet == FINIES, attend = q.etat == 1, sur = zone("quete." + q.id, x, y, w, h, () -> choisir(q));
		if (la) { Suivi.fond(g, x, y, w, h, p(60), 0xA06B5423); Suivi.rect(g, x, y, p(3), h, OR); }
		else if (q.rendre) { Suivi.fond(g, x, y, w, h, p(60), sur ? 0x60307A48 : 0x40307A48); Suivi.rect(g, x, y, p(3), h, VERT); }
		else if (sur) Suivi.rect(g, x, y, w, h, 0x12FFFFFF);
		int tx = x + p(74), fin = x + w - p(12);
		parchemin(g, q, x + p(38), y + h / 2, 48);
		if (onglet == COURS && !q.rendre || q.rendre) {
			boolean ici = zone("ecran." + q.id, fin - p(32), y + p(14), p(40), h - p(28), () -> { choisir(q); suivre(q); });
			signe(g, q.vue ? "oeil" : "cache", fin - p(12), y + h / 2, 24, q.vue ? ici && !q.fixe ? CLAIR : ORCLAIR : ici ? CLAIR : 0xFF4A6178);
			if (ici) e.bulle(q.fixe ? tr("profil.toujours") : q.vue ? tr("profil.retirer") : tr("profil.afficher"));
			fin -= p(46);
			if (!q.rendre) {
				long a = q.buts.stream().filter(But::fini).count(), n = q.buts.size();
				if (n == 1) { a = q.buts.get(0).fait; n = q.buts.get(0).total; }
				if (n > 1) {
					String s = tr("profil.sur", argent(a), argent(n));
					int l = Math.max(p(72), large(s, Suivi.FIN));
					droite(g, s, Suivi.FIN, fin, y + h / 2 - p(7), a > 0 ? CLAIR : DOUX);
					barre(g, fin - l, y + h / 2 + p(9), l, p(6), a / (double) n, GENRES[q.genre]);
					fin -= l + p(16);
				}
			}
		} else if (fini) { if (q.finie > 0) { String s = date(q.finie); droite(g, s, Suivi.FIN, fin, y + h / 2, PALE); fin -= large(s, Suivi.FIN) + p(16); } }
		else if (attend) { String s = tr("activites.dans", reste(q.fin)); droite(g, s, Suivi.FIN, fin, y + h / 2, SIGNE); signe(g, "sablier", fin - large(s, Suivi.FIN) - p(16), y + h / 2, 18, SIGNE); fin -= large(s, Suivi.FIN) + p(40); }
		String niv = q.niveau > 0 && !fini ? t("niv", q.niveau) : "", rep = onglet == DISPO && !attend ? revient(q) : "";
		int nl = niv.isEmpty() ? 0 : large(niv, Suivi.LETTRE) + p(12), rl = rep.isEmpty() ? 0 : large(rep, Suivi.LETTRE) + p(12);
		String nom = court(q.nom, Suivi.GRAS, fin - tx - nl - rl);
		int l = texte(g, nom, Suivi.GRAS, tx, y + p(23), fini || attend ? DOUX : CLAIR) + p(12);
		if (nl > 0) { texte(g, niv, Suivi.LETTRE, tx + l, y + p(24), PALE); l += nl; }
		if (rl > 0) texte(g, rep, Suivi.LETTRE, tx + l, y + p(24), GENRES[2]);
		String s = q.rendre ? t("retourne", q.a) : fini ? q.texte : attend ? q.qui + (revient(q).isEmpty() ? "" : ", " + revient(q)) : q.etat >= 0 ? q.qui.isEmpty() ? q.texte : t("vavoir", q.qui) : q.etape.isEmpty() && !q.buts.isEmpty() ? q.buts.get(0).texte : q.etape;
		coupe(g, s, Suivi.FIN, tx, y + p(47), fin - tx, q.rendre ? VERT : fini || attend ? PALE : DOUX);
	}

	// ---- la fiche

	private void fiche(GuiGraphicsExtractor g, Quete q, int x, int y, int w, int h) {
		Fiche f = fiche(q);
		int m = p(20), iw = w - 2 * m, c = GENRES[q.genre];
		boolean fini = onglet == FINIES;
		g.fillGradient(x + 1, y + 1, x + w - 1, y + p(92), 0x38000000 | c & 0xFFFFFF, c & 0xFFFFFF);
		parchemin(g, q, x + m + p(28), y + p(46), 64);
		int tx = x + m + p(72), tw = w - m - p(72) - m;
		if (q.niveau > 0) {
			String s = t("niveau", q.niveau);
			int l = large(s, Suivi.FIN) + p(20);
			Suivi.rect(g, x + w - m - l, y + p(16), l, p(26), 0x70060B12); cadre(g, x + w - m - l, y + p(16), l, p(26), Suivi.trait(1), LISERE);
			texte(g, s, Suivi.FIN, x + w - m - l + p(10), y + p(29), DOUX);
			tw -= l + p(12);
		}
		int bas = 0;
		if (large(q.nom, GRAND) <= tw) texte(g, q.nom, GRAND, tx, y + p(32), Tera.TITRE);
		else { List<String> n = Suivi.couper(q.nom, Suivi.GRAS, tw, 2); for (int i = 0; i < n.size(); i++) texte(g, n.get(i), Suivi.GRAS, tx, y + p(n.size() == 1 ? 32 : 22 + 24 * i), Tera.TITRE); bas = n.size() > 1 ? p(9) : 0; }
		String s = q.chapitre > 0 ? t("histoirech", q.chapitre) : tr("profil.genre" + q.genre), r = revient(q);
		int l = texte(g, s, Suivi.FIN, tx, y + p(62) + bas, c);
		String suite = (r.isEmpty() ? "" : ", " + r) + (q.qui.isEmpty() ? "" : ", " + t("confie" + q.genre, q.qui));
		if (!suite.isEmpty()) coupe(g, suite, Suivi.FIN, tx + l, y + p(62) + bas, w - m - p(72) - m - l, DOUX);
		filet(g, x, y + p(92), w);

		boolean actif = onglet == COURS, sur = actif && confirme.equals(q.id);
		int pied = actif ? p(sur ? 104 : 66) : 0, haut = y + p(93), hh = h - p(94) - pied;
		vue(g, x + 1, haut, w - 2, hh);
		int de = (int) Math.round(defilFiche), fin = corps(g, q, f, fini, x + m, haut + p(16) - de, iw) + de;
		finVue(g);
		ficheMax = Math.max(0, fin + p(10) - haut - hh);
		defilFiche = Math.clamp(defilFiche, 0, ficheMax);
		barreDefil(g, x + w - p(7), haut + p(4), hh - p(8), defilFiche, ficheMax);
		if (defilFiche < ficheMax - 1) g.fillGradient(x + 1, haut + hh - p(26), x + w - p(8), haut + hh, 0x000B1521, 0xE00B1521);
		if (!actif) return;
		int yb = y + h - pied;
		filet(g, x, yb, w);
		if (sur) {
			texte(g, t("abandonsur"), Suivi.BUT, x + m, yb + p(24), CLAIR);
			int bw = (iw - p(12)) / 2;
			bouton(g, t("abandonoui"), "croix", x + m, yb + p(48), bw, p(40), 0, zone("abandon.oui", x + m, yb + p(48), bw, p(40), () -> abandonner(q)));
			bouton(g, t("abandonnon"), null, x + m + bw + p(12), yb + p(48), bw, p(40), 1, zone("abandon.non", x + m + bw + p(12), yb + p(48), bw, p(40), () -> { confirme = ""; Echange.clic(1.1F); }));
			return;
		}
		boolean ab = f != null && f.abandon;
		int aw = ab ? large(t("abandonner"), Suivi.BUT) + p(56) : 0, bw = iw - (ab ? aw + p(12) : 0);
		bouton(g, tr(q.fixe ? "profil.toujours" : q.vue ? "profil.retirer" : "profil.afficher"), !q.fixe && q.vue ? "cache" : "oeil", x + m, yb + p(13), bw, p(40), q.fixe ? 2 : 0, zone("suivre", x + m, yb + p(13), bw, p(40), () -> suivre(q)) && !q.fixe);
		if (ab) bouton(g, t("abandonner"), "croix", x + m + bw + p(12), yb + p(13), aw, p(40), 3, zone("abandon", x + m + bw + p(12), yb + p(13), aw, p(40), () -> { confirme = q.id; Echange.clic(1F); }));
	}

	/** Une ligne de l'histoire d'une quête : son point sur le fil (0 faite, 1 en cours, 2 à venir), puis son texte. */
	private static int point(GuiGraphicsExtractor g, int x, int y, int sorte, String s, int w, boolean encore) {
		int cx = x + p(9), n = 0;
		List<String> l = Suivi.couper(s, sorte == 1 ? Suivi.GRAS : Suivi.BUT, w - p(30), 3);
		if (encore) Suivi.rect(g, cx - Suivi.trait(1) / 2, y + p(11), Suivi.trait(1), l.size() * p(26) - p(14), 0xFF35506A);
		if (sorte == 0) signe(g, "coche", cx, y, 18, VERT);
		else if (sorte == 1) { losange(g, cx, y, p(8), 0x50E0B85C); losange(g, cx, y, p(5), OR); }
		else { losange(g, cx, y, p(6), 0xFF4A6178); losange(g, cx, y, p(4), 0xFF0E1927); }
		for (String z : l) texte(g, z, sorte == 1 ? Suivi.GRAS : Suivi.BUT, x + p(30), y + n++ * p(26), sorte == 0 ? DOUX : sorte == 1 ? CLAIR : PALE);
		return y + l.size() * p(26) + p(6);
	}

	private int corps(GuiGraphicsExtractor g, Quete q, @Nullable Fiche f, boolean fini, int x, int y, int w) {
		if (q.rendre) {
			Suivi.fond(g, x, y, w, p(64), p(40), 0x50307A48); cadre(g, x, y, w, p(64), Suivi.trait(1), 0x807BE39A);
			signe(g, "coche", x + p(28), y + p(32), 24, VERT);
			texte(g, t("toutfait"), Suivi.GRAS, x + p(56), y + p(20), VERT);
			coupe(g, t("retourne", q.a), Suivi.BUT, x + p(56), y + p(44), w - p(66), CLAIR);
			y += p(82);
		}
		if (q.etat == 0 && !q.connue) {                                                      // il n'en connaît que le nom : le reste se dit de vive voix
			int mi = x + w / 2;
			parchemin(g, q, mi, y + p(110), 96);
			centre(g, court(q.qui.isEmpty() ? t("aprendre") : t("vavoir", q.qui), Suivi.GRAS, w), Suivi.GRAS, mi, y + p(196), CLAIR);
			for (String s : Suivi.couper(t("devivevoix"), Suivi.BUT, w - p(80), 2)) { centre(g, s, Suivi.BUT, mi, y + p(230), DOUX); y += p(26); }
			return y + p(230);
		}
		if (q.etat == 0) {
			Suivi.fond(g, x, y, w, p(52), p(40), 0x503A2F18); cadre(g, x, y, w, p(52), Suivi.trait(1), 0x80E0B85C);
			signe(g, "bulle", x + p(26), y + p(26), 24, OR);
			coupe(g, q.qui.isEmpty() ? t("aprendre") : t("reprendre", q.qui), Suivi.BUT, x + p(52), y + p(26), w - p(62), CLAIR);
			y += p(74);
		} else if (q.etat == 1) { signe(g, "sablier", x + p(9), y + p(10), 18, SIGNE); coupe(g, t("revientdans", reste(q.fin)), Suivi.BUT, x + p(30), y + p(10), w - p(30), CLAIR); y += p(40); }
		if (fini) {
			signe(g, "coche", x + p(9), y + p(10), 18, VERT);
			String s = q.finie > 0 ? t("finiele", date(q.finie)) : tr("profil.finie");
			if (q.fois > 1) s += ", " + t("fois", q.fois);
			texte(g, s, Suivi.BUT, x + p(30), y + p(10), VERT);
			y += p(40);
		}
		if (!q.texte.isEmpty()) y = lignes(g, q.texte, Suivi.BUT, x, y + p(8), w, p(27), 8, DOUX) + p(12);
		if (f == null) {
			if (q.etat < 0 || q.connue) texte(g, t("unmoment"), Suivi.FIN, x, y + p(14), PALE);
			return y + p(30);
		}

		if (q.rendre) return recit(g, f, x, etapes(g, q, f, fini, x, gains(g, f, fini, x, f.lieu > 0 ? lieu(g, q, f, x, y, w) : y, w), w), w);
		y = etapes(g, q, f, fini, x, y, w);
		if (q.etat < 0 && !fini && f.lieu > 0) y = lieu(g, q, f, x, y, w);
		return recit(g, f, x, gains(g, f, fini, x, y, w), w);
	}

	private int etapes(GuiGraphicsExtractor g, Quete q, Fiche f, boolean fini, int x, int y, int w) {
		boolean actif = q.etat < 0 && !fini;
		if (!f.etapes.isEmpty() || actif && !q.rendre) {
			partie(g, t("etapes"), x, y + p(12), w);
			y += p(46);
			int cachees = !fini && !deplie && f.etapes.size() > 3 ? f.etapes.size() - 2 : 0;
			boolean ensuite = actif && !q.rendre;
			if (cachees > 0) {
				boolean sur = zone("etapes.toutes", x, y - p(14), w, p(28), () -> { deplie = true; Echange.clic(1.1F); });
				signe(g, "coche", x + p(9), y, 18, VERT);
				texte(g, t("etapesfaites", cachees), Suivi.BUT, x + p(30), y, sur ? CLAIR : SIGNE);
				Suivi.rect(g, x + p(9) - Suivi.trait(1) / 2, y + p(11), Suivi.trait(1), p(12), 0xFF35506A);
				y += p(32);
			}
			for (int i = cachees; i < f.etapes.size(); i++) y = point(g, x, y, 0, f.etapes.get(i), w, ensuite || i + 1 < f.etapes.size());
			if (ensuite) {
				boolean apres = f.suite || !f.a.isEmpty();
				int y0 = y;
				y = point(g, x, y, 1, q.etape.isEmpty() ? t("maintenant") : q.etape, w, false);
				for (But z : q.buts) {
					String n = z.total > 1 ? tr("profil.sur", argent(z.fait), argent(z.total)) : "";
					int nl = n.isEmpty() ? 0 : large(n, Suivi.GRAS) + p(14);
					List<String> l = Suivi.couper(z.texte, Suivi.BUT, w - p(52) - nl, 3);
					if (z.fini()) signe(g, "coche", x + p(38), y, 18, VERT); else cadre(g, x + p(33), y - p(5), p(11), p(11), Suivi.trait(1), SIGNE);
					if (nl > 0) droite(g, n, Suivi.GRAS, x + w, y, z.fini() ? VERT : ORCLAIR);
					for (String s : l) { texte(g, s, Suivi.BUT, x + p(52), y, z.fini() ? PALE : CLAIR); y += p(26); }
					if (z.total > 1 && !z.fini()) { barre(g, x + p(52), y - p(8), w - p(52), p(8), z.fait / (double) z.total, GENRES[q.genre]); y += p(16); }
					y += p(4);
				}
				if (f.groupe) { signe(g, "groupe", x + p(38), y + p(2), 18, SIGNE); y = lignes(g, t("groupe"), Suivi.FIN, x + p(52), y + p(2), w - p(52), p(24), 2, SIGNE) + p(6); }
				if (apres) {
					y += p(4);
					Suivi.rect(g, x + p(9) - Suivi.trait(1) / 2, y0 + p(12), Suivi.trait(1), y - y0 - p(20), 0xFF35506A);
					y = point(g, x, y, 2, f.suite ? t("suite") : t("puis", f.a), w, false);
				}
			}
			y += p(12);
		}
		return y;
	}

	private static int recit(GuiGraphicsExtractor g, Fiche f, int x, int y, int w) {
		if (!f.recit.isEmpty() || !f.fin.isEmpty()) {
			partie(g, t("recit"), x, y + p(12), w);
			y += p(46);
			for (String s : f.recit) y = lignes(g, s, Suivi.BUT, x, y, w, p(27), 20, DOUX) + p(8);
			if (!f.fin.isEmpty()) {
				y += p(4);
				int y0 = y;
				y = lignes(g, "« " + f.fin + " »", Suivi.BUT, x + p(18), y, w - p(18), p(27), 20, CLAIR);
				texte(g, f.finQui, Suivi.FIN, x + p(18), y + p(2), OR);
				Suivi.rect(g, x, y0 - p(12), p(3), y - y0 + p(26), OR);
				y += p(28);
			}
		}
		return y;
	}

	/** Où aller : seulement ce que la carte montre déjà. */
	private int lieu(GuiGraphicsExtractor g, Quete q, Fiche f, int x, int y, int w) {
		CarteDonnees.Point pt = f.lieu == 1 && CarteDonnees.active() ? CarteDonnees.trouver("q:" + q.id) : null;
		if (pt != null && (!pt.place() || CarteDonnees.monde().isEmpty())) pt = null;
		partie(g, t("ou"), x, y + p(12), w);
		y += p(46);
		signe(g, "carte", x + p(12), y, 24, SIGNE);
		String s;
		int bw = 0;
		if (pt != null) {
			var j = Minecraft.getInstance().player;
			CarteDonnees.Point pres = null;
			double mieux = 70;
			for (CarteDonnees.Point z : CarteDonnees.lieux()) if (z.monde().equals(pt.monde())) { double k = Math.hypot(z.x() - pt.x(), z.z() - pt.z()); if (k < mieux) { mieux = k; pres = z; } }
			long blocs = j == null ? 0 : Math.round(Math.hypot(pt.x() - j.getX(), pt.z() - j.getZ()));
			s = pres != null ? t("pres", pres.nom(), argent(blocs)) : t("blocs", argent(blocs));
			String b = t("carte");
			bw = large(b, Suivi.BUT) + p(30);
			String cle = pt.cle();
			bouton(g, b, null, x + w - bw, y - p(18), bw, p(36), 0, zone("carte", x + w - bw, y - p(18), bw, p(36), () -> { Echange.clic(1.2F); CarteEcran.montrer(cle); }));
			bw += p(12);
		} else s = t(f.lieu == 2 ? "ailleurs" : q.vue ? "pasdecarte" : "affichela");
		List<String> l = Suivi.couper(s, Suivi.BUT, w - p(38) - bw, 2);
		int yy = y - (l.size() - 1) * p(13);
		for (String z : l) { texte(g, z, Suivi.BUT, x + p(38), yy, DOUX); yy += p(26); }
		return y + p(l.size() > 1 ? 44 : 34);
	}

	private int gains(GuiGraphicsExtractor g, Fiche f, boolean fini, int x, int y, int w) {
		if (f.surprise) { partie(g, t("recompenses"), x, y + p(12), w); signe(g, "coffre", x + p(12), y + p(46), 24, OR); return lignes(g, t("surprise"), Suivi.BUT, x + p(38), y + p(46), w - p(38), p(26), 2, DOUX) + p(14); }
		if (f.gains.isEmpty()) return y;
		partie(g, t(fini ? "sesrecompenses" : "recompenses"), x, y + p(12), w);
		y += p(34);
		int cw = (w - p(12)) / 2, k = p(52), n = 0;
		for (Gain z : f.gains) {
			boolean xp = z.sorte.equals("xp"), vide = xp && z.nombre == 0;
			int cx = x + n % 2 * (cw + p(12)), cy = y + n / 2 * (k + p(8));
			Suivi.rect(g, cx, cy, cw, k, 0x50060B12); cadre(g, cx, cy, cw, k, Suivi.trait(1), FIN);
			int ix = cx + p(28), iy = cy + k / 2;
			switch (z.sorte) {
				case "or" -> piece(g, ix, iy, 32);
				case "xp", "niveau" -> objet(g, "elyndra:jq_xp", ix, iy, 32);
				case "titre" -> objet(g, "elyndra:jq_titre", ix, iy, 32);
				default -> { if (z.v.vide()) signe(g, "coffre", ix, iy, 24, OR); else z.v.dessiner(g, ix, iy, 32); }
			}
			String a = xp ? vide ? t("xpfini") : argent(z.nombre) : z.sorte.equals("or") ? argent(z.nombre) : z.sorte.equals("niveau") ? "+ " + z.nombre : z.nom, b = xp ? t(vide ? "xpfini2" : "xp") : z.sorte.equals("or") ? t("or") : z.sorte.equals("niveau") ? t(z.nombre > 1 ? "niveaux" : "unniveau") : z.sorte.equals("titre") ? t("titre") : "";
			int p2 = a.lastIndexOf(" (");
			if (b.isEmpty() && p2 > 0 && a.endsWith(")")) { b = a.substring(p2 + 2, a.length() - 1); a = a.substring(0, p2); }
			boolean objet = z.sorte.equals("objet");
			String q = objet && z.nombre > 1 ? "× " + argent(z.nombre) : "";
			int tw = cw - p(62) - (q.isEmpty() ? 0 : large(q, Suivi.GRAS) + p(8));
			if (!q.isEmpty()) droite(g, q, Suivi.GRAS, cx + cw - p(12), iy, ORCLAIR);
			if (b.isEmpty()) {
				List<String> l = Suivi.couper(a, Suivi.FIN, tw, 2);
				for (int i = 0; i < l.size(); i++) texte(g, l.get(i), Suivi.FIN, cx + p(54), iy + (l.size() == 1 ? 0 : (2 * i - 1) * p(11)), CLAIR);
			} else { coupe(g, a, vide ? Suivi.FIN : Suivi.GRAS, cx + p(54), iy - p(11), tw, vide ? DOUX : objet ? CLAIR : ORCLAIR); coupe(g, b, Suivi.LETTRE, cx + p(54), iy + p(12), tw, PALE); }
			if (dessus(cx, cy, cw, k)) { if (xp && !vide && z.nombre > z.base) e.bulle(t("xpbonus", argent(z.nombre - z.base))); else if (objet || z.sorte.equals("titre")) e.bulle(z.nombre > 1 ? z.nombre + " × " + z.nom : z.nom); }
			n++;
		}
		return y + (n + 1) / 2 * (k + p(8)) + p(14);
	}

	// ---- les missions de Tancrède

	private void missions(GuiGraphicsExtractor g, Missions q, int x, int y, int w, int h) {
		int m = p(20), yy = titreMissions(g, t("aujourdhui"), q.finJour, x + m, y + p(28), w - 2 * m);
		for (Mission z : q.jour) yy = mission(g, z, SIGNE, x + m, yy, w - 2 * m);
		if (q.semaine != null) { yy = titreMissions(g, t("cettesemaine"), q.finSemaine, x + m, yy + p(22), w - 2 * m); mission(g, q.semaine, ORANGE, x + m, yy, w - 2 * m); }
	}
	private int titreMissions(GuiGraphicsExtractor g, String s, long fin, int x, int y, int w) {
		String r = t("encore", reste(fin));
		int l = large(r, Suivi.FIN);
		partie(g, s, x, y, w - l - p(34));
		signe(g, "sablier", x + w - l - p(14), y, 18, SIGNE);
		droite(g, r, Suivi.FIN, x + w, y, DOUX);
		return y + p(24);
	}
	private int mission(GuiGraphicsExtractor g, Mission z, int c, int x, int y, int w) {
		int h = p(80);
		boolean f = z.finie();
		Suivi.rect(g, x, y, w, h, f ? 0x40307A48 : 0x50060B12); cadre(g, x, y, w, h, Suivi.trait(1), f ? 0x807BE39A : FIN);
		if (!z.icone.isEmpty()) objet(g, z.icone, x + p(38), y + h / 2, 48);
		int tx = x + p(76), fin = x + w - p(18);
		String n = tr("profil.sur", argent(z.fait), argent(z.but)), s = f ? t("payee") : gain(z);
		if (f) signe(g, "coche", fin - p(12), y + h / 2, 24, VERT); else droite(g, n, Suivi.GRAS, fin, y + p(24), CLAIR);
		coupe(g, z.nom, Suivi.GRAS, tx, y + p(24), fin - tx - large(n, Suivi.GRAS) - p(14), f ? VERT : CLAIR);
		if (!f) barre(g, tx, y + p(38), fin - tx, p(8), z.fait / (double) z.but, c);
		coupe(g, s, Suivi.FIN, tx, y + p(f ? 52 : 62), fin - tx - (f ? p(40) : 0), f ? DOUX : PALE);
		return y + h + p(10);
	}
	private static String gain(Mission z) {
		String s = tr("activites.pieces", argent(z.or));
		if (z.xp > 0) s += ", " + tr("activites.xp", argent(z.xp));
		if (z.eclats > 0) s += ", " + tr("activites.eclats", z.eclats);
		return z.cle ? s + ", " + tr("activites.cle") : s;
	}
	private void reglement(GuiGraphicsExtractor g, Missions q, int x, int y, int w, int h) {
		int m = p(20), iw = w - 2 * m;
		panneau(g, x, y, w, h, FIN);
		g.fillGradient(x + 1, y + 1, x + w - 1, y + p(92), 0x389CC6E6, 0x009CC6E6);
		signe(g, "epees", x + m + p(24), y + p(46), 34, SIGNE);
		titre(g, tr("profil.missions"), GRAND, x + m + p(66), y + p(34), iw - p(66), Tera.TITRE);
		texte(g, t("missions2"), Suivi.FIN, x + m + p(66), y + p(64), DOUX);
		filet(g, x, y + p(92), w);
		int yy = lignes(g, t("regle"), Suivi.BUT, x + m, y + p(122), iw, p(27), 4, DOUX) + p(16);
		partie(g, t("bonus"), x + m, yy, iw);
		yy += p(40);
		int k = x + m + p(10);
		for (Mission z : q.jour) { losange(g, k, yy, p(9), z.finie() ? VERT : 0xFF4A6178); if (!z.finie()) losange(g, k, yy, p(6), 0xFF0E1927); k += p(30); }
		long n = q.jour.stream().filter(Mission::finie).count();
		texte(g, tr("profil.sur", n, q.jour.size()), Suivi.GRAS, k + p(4), yy, n >= q.jour.size() ? VERT : CLAIR);
		yy = lignes(g, tr(n >= q.jour.size() ? "activites.bonusfait" : "activites.bonus", argent(q.or), q.eclats), Suivi.BUT, x + m, yy + p(36), iw, p(27), 3, CLAIR) + p(16);
		if (q.echange > 0 && n < q.jour.size()) { partie(g, tr("activites.echanger"), x + m, yy, iw); yy = lignes(g, t("echange"), Suivi.BUT, x + m, yy + p(36), iw, p(27), 3, DOUX); }
		if (EcranActivites.possible(Minecraft.getInstance())) bouton(g, t("activites"), "vers", x + m, y + h - p(60), iw, p(42), 0, zone("activites", x + m, y + h - p(60), iw, p(42), () -> { Echange.clic(1.2F); EcranActivites.demanderOuverture(Minecraft.getInstance(), false); }));
	}
}
