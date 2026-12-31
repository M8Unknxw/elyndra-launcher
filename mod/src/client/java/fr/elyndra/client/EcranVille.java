package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La ville : cinq pages (accueil, habitants, territoire, guerre, Trésor), les réglages, ou « pas encore de ville ». Serveur : ElyndraVilles, VilleMod.
 * Il envoie tout à l'ouverture, puis seulement la page regardée. Ici on montre et on demande : chaque droit, chaque prix, chaque place est revérifié là-bas.
 */
final class EcranVille extends EcranMenu {
	private static final int L = 1280, H = 800, VIOLET = 0xFFB493FF, ROUGE = 0xFFFF7A5E, SAUMON = 0xFFFFC9B8, BRIQUE = 0xFF7A3B30, NICHES = 6;
	private static final String[] PAGES = { "accueil", "habitants", "territoire", "guerre", "tresor" }, SIGNES = { "maison", "groupe", "carte", "epees", "coffre" }, RANGS = { "maire", "adjoint", "resident", "equipe" };
	private static final String[] DROITS = { "construire", "coffres", "fours", "portes", "mecanismes", "animaux", "ateliers" };
	private static final int[] DONS = { 100, 500, 1000, 5000 };

	// ---- ce que le serveur dit
	private record Res(String id, String nom, String icone, int stock, int cout) { int jours() { return cout <= 0 ? 99 : stock / cout; } }
	private record Faveur(String id, String nom, String icone, int valeur, long prix, long fin) {}
	private record Malus(int niveau, String nom, String effets) {}
	private record Tete(int id, String nom, String moi, int rang, boolean gere, boolean maire, boolean ici, int niveau, int nmax, int terres, int palier, int suivant, long tresor, long bourse, boolean ouvert, int habitants, int enligne, int max, int offertes, int offtotal, int parhab,
		int victoires, int defaites, long cree, boolean voyage, boolean gardien, boolean montures, int postes, int portees, List<Faveur> faveurs, List<int[]> autres, List<String> autresNoms, List<Res> res, long prochain, int arriere, boolean vulnerable, long dette, List<Malus> malus, int etat, String ennemi) {}
	private record Habitant(String u, UUID id, String nom, int rang, boolean la, long depuis, long don) {}
	private record Attente(String nom, long fin) {}
	private record Carte(String monde, int x, int z, Set<Long> moi, Set<Long> libres, Map<Long, String> non, Map<Long, String> autres, long prix, String ress, boolean sansress, boolean retard, boolean assez, List<String> postes, boolean apactif, int apmax, int apniveau, long apprix, String apress, String apnon) {}
	private record Combat(long le, String qui, String contre, boolean nous, int coup, int rang) {}
	private record Guerre(int n, boolean active, boolean nous, long debut, long fin, int max, int vie, int leur, int eid, String enom, int en, int eterres, List<Combat> combats) {}
	private record Cible(int id, String nom, int n, int terres, String maire, int non, long jusque) {}
	private record Avant(int id, String nom, int fin, long quand) {}
	private record Front(boolean actif, long prix, double duree, long rbase, long rpar, int reserves, int part, double malus, double treve, double treve0, int rendre, int[] degats, int minimum, double age, int vieMax, double anciennete, int terres, long paix, long vaincue, int gobelins, String gmot, @Nullable Guerre g, String non, int attend, List<Cible> villes, List<Avant> avant) {}
	private record Relique(String modele, String nom, int couleur, String effet, String valeur, List<String> lore) {}
	private record Ligne(long le, long somme, String qui, String quoi) {}
	private record Don(String u, UUID id, String nom, long somme) {}
	private record Coffre(long cree, long plafond, long min, long max, List<Relique> reliques, List<Ligne> registre, List<Don> dons) {}
	private record Plus(long prix, int niveau, String non, String reserve, int combien, int max, int nmin, int nmax) {}
	private record Regles(Set<String> res, Set<String> etr, @Nullable Set<String> adj, long banniere, int delai, long bprix, boolean bloque, String garde, @Nullable Plus plus) {}
	private record Invitation(int id, String nom, String qui, int n, long fin) {}
	private record Sans(boolean quete, List<String> mots, long prix, long bourse, int nmin, int nmax, int debut, int offre, String reserve, boolean enmain, List<Invitation> invitations, List<int[]> villes, List<String> noms) {}

	private long decale;
	private @Nullable Tete t;
	private List<Habitant> gens = List.of();
	private List<Attente> attente = List.of();
	private @Nullable Carte carte;
	private @Nullable Front front;
	private @Nullable Coffre coffre;
	private @Nullable Regles regles;
	private @Nullable Sans sans;

	// ---- ce qu'on regarde
	private String page = "accueil", dite = "accueil", choisi = "", ecrit = "", confirme = "", grave = "", saisie = "", gnom = "", gid = "";
	private boolean registre, champ, parti, refus;
	private long confirmeFin, partiA, cherche = Long.MIN_VALUE, vuePrix;
	private int cible, vx, vz;
	private double tx, tz;
	private boolean tire;
	private final Map<String, Integer> defil = new HashMap<>();
	private final Map<String, int[]> listes = new HashMap<>();

	private final Decors decor = new Decors();
	EcranVille(JsonObject d) { super("ville", d); lire(d); }

	// ------------------------------------------------------------------ lecture

	private static JsonObject objet(JsonElement e) { return e.getAsJsonObject(); }
	private static int entier(JsonArray a, int i) { return a.get(i).getAsInt(); }
	private static long grand(JsonArray a, int i) { return a.get(i).getAsLong(); }
	private static String mot(JsonArray a, int i, int max) { String s = a.get(i).getAsString().replace("§", ""); if (s.length() > max) throw new IllegalStateException("trop long"); return s; }
	private static JsonArray sur(JsonElement e, int n) { JsonArray a = e.getAsJsonArray(); if (a.size() < n) throw new IllegalStateException("trop court"); return a; }
	private static long cle(int x, int z) { return (long) x << 32 | z & 0xFFFFFFFFL; }
	private static @Nullable UUID uuid(String s) { return s.matches("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}") ? UUID.fromString(s) : null; }
	private static String modele(String s) { if (!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalStateException("modèle"); return s; }
	private static Set<Long> cases(JsonArray a) { Set<Long> l = new HashSet<>(); for (int i = 0; i + 1 < a.size(); i += 2) l.add(cle(entier(a, i), entier(a, i + 1))); return l; }
	private static String melange(JsonArray a) { StringBuilder s = new StringBuilder(); for (JsonElement e : a) { JsonArray q = sur(e, 2); s.append(s.isEmpty() ? "" : ", ").append(entier(q, 1)).append(' ').append(mot(q, 0, 40).toLowerCase(Locale.ROOT)); } return s.toString(); }
	private static double reel(JsonObject o, String k) { double x = o.get(k).getAsDouble(); if (!(x >= 0 && x < 1e7)) throw new IllegalStateException(k); return x; }

	@Override
	void lire(JsonObject d) {
		long dec = d.has("t") ? d.get("t").getAsLong() - System.currentTimeMillis() : decale;
		int id = nombre(d, "id", 0, Integer.MAX_VALUE);
		String o = mot(d, "onglet", 20);
		if (id == 0) {
			Sans s = lireSans(d);
			decale = dec; sans = s; t = null;
		} else {
			boolean meme = t != null && t.id == id;
			Tete n = lireTete(d, id);
			JsonObject g = d.has("gens") ? objet(d.get("gens")) : null;
			List<Habitant> l = new ArrayList<>();
			List<Attente> at = new ArrayList<>();
			if (g != null) {
				for (JsonElement e : liste(g, "l", 500)) { JsonObject q = objet(e); String u = mot(q, "u", 40); l.add(new Habitant(u, uuid(u), mot(q, "nom", 40), nombre(q, "rang", 0, 2), oui(q, "la"), somme(q, "depuis"), somme(q, "don"))); }
				for (JsonElement e : liste(g, "attente", 100)) { JsonArray q = sur(e, 2); at.add(new Attente(mot(q, 0, 40), grand(q, 1))); }
			}
			Carte c = d.has("carte") ? lireCarte(objet(d.get("carte"))) : meme ? carte : null;
			Front f = d.has("guerre") ? lireFront(objet(d.get("guerre"))) : meme ? front : null;
			Coffre q = d.has("coffre") ? lireCoffre(objet(d.get("coffre"))) : meme ? coffre : null;
			Regles r = d.has("reglages") ? lireRegles(objet(d.get("reglages"))) : meme ? regles : null;
			if (c == null || f == null || q == null || r == null || !meme && g == null) throw new IllegalStateException("page manquante");
			if (!meme) { choisi = ""; cherche = Long.MIN_VALUE; vx = vz = 0; cible = 0; registre = false; if (!grave.isEmpty()) fermerGrave(); defil.clear(); }
			if (meme && page.equals("tresor") && n.tresor > t.tresor) decor.moment();
			decale = dec; t = n; sans = null; carte = c; front = f; coffre = q; regles = r;
			if (g != null) { gens = l; attente = at; }
			if (gens.stream().noneMatch(x -> x.u.equals(choisi))) choisi = gens.stream().filter(x -> !x.u.equals(n.moi)).findFirst().or(() -> gens.stream().findFirst()).map(Habitant::u).orElse("");
			if (f.g == null && f.villes.stream().noneMatch(x -> x.id == cible)) cible = f.villes.isEmpty() ? 0 : f.villes.get(0).id;
			if (cherche == Long.MIN_VALUE) cherche = c.libres.stream().min(java.util.Comparator.comparingInt(k -> (int) (Math.abs((k >> 32) - c.x) + Math.abs((int) (long) k - c.z)) * 2 + ((int) (long) k < c.z ? 0 : 1))).orElse(cle(c.x, c.z));
		}
		if (!o.isEmpty()) { page = dite = o; registre = false; champ = false; }
		if (parti) { if (!refus && !grave.isEmpty()) fermerGrave(); parti = false; refus = false; }
	}

	private static Tete lireTete(JsonObject d, int id) {
		List<Faveur> f = new ArrayList<>();
		for (JsonElement e : liste(d, "faveurs", 8)) { JsonObject q = objet(e); f.add(new Faveur(mot(q, "id", 20), mot(q, "nom", 60), modele(mot(q, "icone", 80)), nombre(q, "valeur", 0, 1000), somme(q, "prix"), somme(q, "fin"))); }
		List<int[]> a = new ArrayList<>();
		List<String> noms = new ArrayList<>();
		for (JsonElement e : liste(d, "autres", 40)) { JsonArray q = sur(e, 2); a.add(new int[] { entier(q, 0) }); noms.add(mot(q, 1, 60)); }
		JsonObject x = objet(d.get("entretien"));
		List<Res> r = new ArrayList<>();
		for (JsonElement e : liste(x, "res", 12)) { JsonObject q = objet(e); r.add(new Res(mot(q, "id", 40), mot(q, "nom", 40), modele(mot(q, "icone", 80)), nombre(q, "stock", 0, Integer.MAX_VALUE), nombre(q, "cout", 0, Integer.MAX_VALUE))); }
		List<Malus> m = new ArrayList<>();
		for (JsonElement e : liste(x, "malus", 12)) { JsonArray q = sur(e, 3); m.add(new Malus(entier(q, 0), mot(q, 1, 60), mot(q, 2, 200))); }
		return new Tete(id, mot(d, "nom", 60), mot(d, "moi", 40), nombre(d, "rang", 0, 3), oui(d, "gere"), oui(d, "maire"), oui(d, "ici"), nombre(d, "niveau", 0, 99), nombre(d, "nmax", 1, 99), nombre(d, "terres", 0, 99999), nombre(d, "palier", 0, 99999), nombre(d, "suivant", 0, 99999), somme(d, "tresor"), somme(d, "bourse"), oui(d, "ouvert"),
			nombre(d, "habitants", 0, 9999), nombre(d, "enligne", 0, 9999), nombre(d, "max", 0, 99999), nombre(d, "offertes", 0, 99999), nombre(d, "offtotal", 0, 99999), nombre(d, "parhab", 0, 999), nombre(d, "victoires", 0, 99999), nombre(d, "defaites", 0, 99999), somme(d, "cree"), oui(d, "voyage"), oui(d, "gardien"), oui(d, "montures"), nombre(d, "postes", 0, 999), nombre(d, "portees", 0, 99),
			f, a, noms, r, somme(x, "prochain"), nombre(x, "arriere", 0, 99), oui(x, "vulnerable"), somme(x, "dette"), m, nombre(d, "etat", 0, 2), mot(d, "ennemi", 60));
	}
	private static Carte lireCarte(JsonObject d) {
		Map<Long, String> non = new HashMap<>(), autres = new HashMap<>();
		for (JsonElement e : liste(d, "non", 4000)) { JsonArray q = sur(e, 3); non.put(cle(entier(q, 0), entier(q, 1)), mot(q, 2, 200)); }
		for (JsonElement e : liste(d, "autres", 100)) { JsonArray q = sur(e, 2); String n = mot(q, 0, 60); for (long k : cases(q.get(1).getAsJsonArray())) autres.put(k, n); }
		List<String> ap = new ArrayList<>();
		for (JsonElement e : liste(d, "ap", 40)) { JsonArray q = sur(e, 2); ap.add(tr("ville.poste", mot(q, 0, 60), entier(q, 1))); }
		String m = mot(d, "monde", 60);
		return new Carte(m.matches("[A-Za-z0-9_-]{1,40}") ? m : "", nombre(d, "x", -9999999, 9999999), nombre(d, "z", -9999999, 9999999), cases(liste(d, "moi", 20000)), cases(liste(d, "libres", 20000)), non, autres, somme(d, "prix"), melange(liste(d, "ress", 12)), oui(d, "sansress"), oui(d, "retard"), oui(d, "assez"),
			ap, oui(d, "apactif"), nombre(d, "apmax", 0, 99), nombre(d, "apniveau", 0, 99), somme(d, "apprix"), melange(liste(d, "apress", 12)), mot(d, "apnon", 200));
	}
	private static Front lireFront(JsonObject d) {
		if (!oui(d, "actif")) return new Front(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, new int[3], 0, 0, 100, 0, 0, 0, 0, 0, "", null, "", 0, List.of(), List.of());
		Guerre g = null;
		if (d.has("g")) {
			JsonObject o = objet(d.get("g"));
			List<Combat> l = new ArrayList<>();
			for (JsonElement e : liste(o, "morts", 200)) { JsonArray q = sur(e, 6); l.add(new Combat(grand(q, 0), mot(q, 1, 40), mot(q, 2, 40), q.get(3).getAsBoolean(), entier(q, 4), Math.clamp(entier(q, 5), 0, 2))); }
			g = new Guerre(nombre(o, "n", 0, Integer.MAX_VALUE), oui(o, "active"), oui(o, "nous"), somme(o, "debut"), somme(o, "fin"), nombre(o, "max", 1, 1000000), nombre(o, "vie", 0, 1000000), nombre(o, "leur", 0, 1000000), nombre(o, "eid", 0, Integer.MAX_VALUE), mot(o, "enom", 60), nombre(o, "en", 0, 9999), nombre(o, "eterres", 0, 99999), l);
		}
		List<Cible> v = new ArrayList<>();
		for (JsonElement e : liste(d, "villes", 400)) { JsonArray q = sur(e, 7); v.add(new Cible(entier(q, 0), mot(q, 1, 60), entier(q, 2), entier(q, 3), mot(q, 4, 40), Math.clamp(entier(q, 5), 0, 4), grand(q, 6))); }
		List<Avant> a = new ArrayList<>();
		for (JsonElement e : liste(d, "avant", 60)) { JsonArray q = sur(e, 4); a.add(new Avant(entier(q, 0), mot(q, 1, 60), Math.clamp(entier(q, 2), 0, 3), grand(q, 3))); }
		JsonArray z = sur(d.get("degats"), 3);
		return new Front(true, somme(d, "prix"), reel(d, "duree"), somme(d, "rbase"), somme(d, "rpar"), nombre(d, "reserves", 0, 100), nombre(d, "part", 0, 100), reel(d, "malus"), reel(d, "treve"), reel(d, "treve0"), nombre(d, "rendre", 0, 100), new int[] { entier(z, 0), entier(z, 1), entier(z, 2) }, nombre(d, "minimum", 0, 999), reel(d, "age"), nombre(d, "vieMax", 1, 1000000), reel(d, "anciennete"),
			nombre(d, "terresTotal", 0, 99999), somme(d, "paix"), somme(d, "vaincue"), nombre(d, "gobelins", 0, 2), mot(d, "gmot", 120), g, mot(d, "non", 200), nombre(d, "attend", 0, Integer.MAX_VALUE, 0), v, a);
	}
	private static Coffre lireCoffre(JsonObject d) {
		List<Relique> r = new ArrayList<>();
		for (JsonElement e : liste(d, "reliques", 24)) {
			JsonObject q = objet(e);
			List<String> l = new ArrayList<>();
			for (JsonElement z : liste(q, "lore", 8)) l.add(z.getAsString().replace("§", ""));
			double v = reel(q, "valeur");
			r.add(new Relique(modele(mot(q, "modele", 80)), mot(q, "nom", 60), 0xFF000000 | nombre(q, "couleur", 0, 0xFFFFFF), mot(q, "effet", 20), chiffre(v), l));
		}
		List<Ligne> j = new ArrayList<>();
		for (JsonElement e : liste(d, "registre", 300)) { JsonArray q = sur(e, 4); j.add(new Ligne(grand(q, 0), grand(q, 1), mot(q, 2, 40), mot(q, 3, 120))); }
		List<Don> g = new ArrayList<>();
		for (JsonElement e : liste(d, "dons", 50)) { JsonArray q = sur(e, 3); String u = mot(q, 0, 40); g.add(new Don(u, uuid(u), mot(q, 1, 40), grand(q, 2))); }
		return new Coffre(somme(d, "cree"), somme(d, "plafond"), somme(d, "min"), somme(d, "maxi"), r, j, g);
	}
	private static Regles lireRegles(JsonObject d) {
		Set<String> a = new HashSet<>(), b = new HashSet<>();
		for (JsonElement e : liste(d, "res", 40)) a.add(e.getAsString());
		for (JsonElement e : liste(d, "etr", 40)) b.add(e.getAsString());
		Set<String> ad = d.has("adj") ? new HashSet<>() : null;                     // un serveur d'avant : les adjoints ont tout
		if (ad != null) for (JsonElement e : liste(d, "adj", 40)) ad.add(e.getAsString());
		Plus p = null;
		if (d.has("plus")) { JsonObject q = objet(d.get("plus")); p = new Plus(somme(q, "prix"), nombre(q, "niveau", 0, 99), mot(q, "non", 200), mot(q, "reserve", 60), nombre(q, "combien", 0, 999), nombre(q, "max", 0, 999), nombre(q, "nmin", 1, 40), nombre(q, "nmax", 1, 60)); }
		return new Regles(a, b, ad, d.get("banniere").getAsLong(), nombre(d, "delai", 0, 99999), somme(d, "bprix"), oui(d, "bloque"), mot(d, "garde", 200), p);
	}
	private static Sans lireSans(JsonObject d) {
		List<Invitation> l = new ArrayList<>();
		for (JsonElement e : liste(d, "invitations", 40)) { JsonArray q = sur(e, 5); l.add(new Invitation(entier(q, 0), mot(q, 1, 60), mot(q, 2, 40), entier(q, 3), grand(q, 4))); }
		List<int[]> v = new ArrayList<>();
		List<String> n = new ArrayList<>();
		for (JsonElement e : liste(d, "villes", 400)) { JsonArray q = sur(e, 3); v.add(new int[] { entier(q, 0), entier(q, 2) }); n.add(mot(q, 1, 60)); }
		JsonArray m = sur(d.get("mots"), 3);
		return new Sans(oui(d, "quete"), List.of(mot(m, 0, 80), mot(m, 1, 80), mot(m, 2, 80)), somme(d, "prix"), somme(d, "bourse"), nombre(d, "nmin", 1, 40), nombre(d, "nmax", 1, 60), nombre(d, "debut", 1, 999), nombre(d, "offre", 0, 999), mot(d, "reserve", 60), oui(d, "enmain"), l, v, n);
	}

	// ------------------------------------------------------------------ mots, temps

	private static String v(String k, Object... a) { return tr("ville." + k, a); }
	/** « 1 habitant », « 6 habitants ». */
	private static String n(String k, long n) { return v(k + (n > 1 ? "s" : ""), argent(n)); }
	private static String pieces(long n) { return n("piece", n); }
	private static String chiffre(double x) { return x == Math.rint(x) ? String.valueOf((long) x) : String.valueOf(x).replace('.', ','); }
	private long maintenant() { return System.currentTimeMillis() + decale; }
	private static String temps(long ms) {
		long m = Math.max(0, ms) / 60000, h = m / 60, j = h / 24;
		if (m < 1) return v("instant");
		if (m < 60) return v("min", m);
		if (h < 10 && m % 60 > 0) return v("hmin", h, m % 60 < 10 ? "0" + m % 60 : m % 60);
		if (h < 24) return v("h", h);
		return j > 2 || h % 24 == 0 ? n("jour", j) : v("jourh", n("jour", j), h % 24);
	}
	private String dans(long quand) { return temps(quand - maintenant()); }
	private static String heures(double h) { return h >= 48 && h % 24 == 0 ? n("jour", (long) h / 24) : v("heures", chiffre(h)); }
	private Locale langue() { return Locale.forLanguageTag(minecraft.options.languageCode.replace('_', '-')); }
	private String jour(long quand) {
		ZonedDateTime d = Instant.ofEpochMilli(quand).atZone(ZoneId.systemDefault());
		String s = d.format(DateTimeFormatter.ofPattern(v("formatjour"), langue()));
		if (d.getDayOfMonth() == 1) s = s.replaceFirst("^1 ", v("premier") + " ");
		return d.getYear() == LocalDate.now().getYear() ? s : s + " " + d.getYear();
	}
	private String quand(long le) {
		ZonedDateTime d = Instant.ofEpochMilli(le).atZone(ZoneId.systemDefault());
		LocalDate a = LocalDate.now();
		String h = d.format(DateTimeFormatter.ofPattern(v("formatheure"), langue()));
		return d.toLocalDate().equals(a) ? v("aujourdhui", h) : d.toLocalDate().equals(a.minusDays(1)) ? v("hier", h) : v("le", jour(le));
	}

	// ------------------------------------------------------------------ gestes

	/** Part au serveur, et on attend sa réponse avant le geste suivant : un double clic ne fait rien de plus. */
	private void geste(String action, String... x) {
		if (parti && Echange.maintenant() - partiA < 2500) return;
		if (!demander(action, x)) return;
		parti = true; refus = false; partiA = Echange.maintenant();
		Echange.clic(1.2F);
	}
	@Override void dire(String s, boolean bien) { super.dire(s, bien); if (!bien) refus = true; }
	private void loin() { dire(v("loin"), false); refus = false; }
	private void aller(String p) { if (p.equals(page) && !registre) return; Echange.clic(1); taire(); page = p; registre = champ = false; confirme = ""; }
	private void ouvrirGrave(String quoi) { Echange.clic(1); taire(); grave = quoi; saisie = ""; champ = false; parti = false; refus = false; }
	private void fermerGrave() { grave = ""; saisie = ""; refus = false; }
	private void annuler() { Echange.clic(.9F); taire(); fermerGrave(); }
	/** Deux clics pour ce qui coûte à la ville : le premier demande, le second fait. */
	private void deuxfois(String quoi, Runnable r) { if (quoi.equals(confirme) && Echange.maintenant() < confirmeFin) { confirme = ""; r.run(); } else { Echange.clic(1.1F); confirme = quoi; confirmeFin = Echange.maintenant() + 4000; } }
	private boolean sur(String quoi) { return quoi.equals(confirme) && Echange.maintenant() < confirmeFin; }

	private boolean ecritGrave() { return grave.equals("guerre") || grave.equals("dissoudre") || grave.equals("fonder"); }
	@Override protected boolean ecrit() { return champ || !grave.isEmpty(); }
	@Override
	public boolean charTyped(CharacterEvent c) {
		if (!c.isAllowedChatCharacter()) return true;
		String s = c.codepointAsString();
		if (grave.equals("don")) { if (s.matches("[0-9]") && saisie.length() < 7) { taire(); saisie = saisie.equals("0") ? s : saisie + s; } }
		else if (ecritGrave()) ajouter(s);
		else if (champ && s.matches("[\\w.*]") && ecrit.length() < 20) { taire(); ecrit += s; }
		return true;
	}
	private int place() { return grave.equals("guerre") ? 150 : grave.equals("fonder") ? noms()[1] : 60; }
	private void ajouter(String s) { taire(); for (int i = 0; i < s.length() && saisie.length() < place(); i++) { char q = s.charAt(i); if (q >= ' ' && q != '§' && q != 127) saisie += q; } }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_ESCAPE) { if (!grave.isEmpty()) annuler(); else if (champ) champ = false; else onClose(); return true; }
		boolean entre = c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER;
		if (!grave.isEmpty()) {
			if (c == GLFW.GLFW_KEY_BACKSPACE && !saisie.isEmpty()) { taire(); saisie = (k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : saisie.substring(0, saisie.offsetByCodePoints(saisie.length(), -1)); }
			else if (k.isPaste()) { String s = minecraft.keyboardHandler.getClipboard(); if (ecritGrave()) ajouter(s); else if (grave.equals("don") && s.matches("[0-9]{1,7}")) saisie = s; }
			else if (entre && (grave.equals("don") || grave.equals("fonder"))) oui();
			return true;
		}
		if (champ) {
			if (c == GLFW.GLFW_KEY_BACKSPACE && !ecrit.isEmpty()) { taire(); ecrit = ecrit.substring(0, ecrit.length() - 1); }
			else if (k.isPaste()) { String s = minecraft.keyboardHandler.getClipboard().strip(); if (s.matches("[\\w.*]{1,20}")) ecrit = s; }
			else if (entre) inviter();
			return true;
		}
		int x = c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : 0, y = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (x == 0 && y == 0 || t == null) return super.keyPressed(k);
		if (page.equals("territoire")) bouger(x, y);
		else if (x != 0) { int i = List.of(PAGES).indexOf(page); aller(PAGES[Math.floorMod(i < 0 ? 0 : i + x, PAGES.length)]); }
		return true;
	}
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v == 0 || !grave.isEmpty()) return true;
		for (Map.Entry<String, int[]> e : listes.entrySet()) { int[] q = e.getValue(); if (dessus(q[0], q[1], q[2], q[3])) defil.merge(e.getKey(), v > 0 ? -1 : 1, Integer::sum); }
		return true;
	}
	private int case_() { return p(48); }
	private void bouger(int x, int z) { if (carte == null) return; int[] b = bords(); vx = Math.clamp(vx + x, b[0], b[1]); vz = Math.clamp(vz + z, b[2], b[3]); }
	/** Jusqu'où la carte glisse : la ville et ses abords, pas plus. */
	private int[] bords() {
		int x0 = 0, x1 = 0, z0 = 0, z1 = 0;
		if (carte != null) for (long k : carte.moi) { int x = (int) (k >> 32) - carte.x, z = (int) k - carte.z; x0 = Math.min(x0, x); x1 = Math.max(x1, x); z0 = Math.min(z0, z); z1 = Math.max(z1, z); }
		return new int[] { x0 - 3, x1 + 3, z0 - 3, z1 + 3 };
	}
	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!page.equals("territoire") || !grave.isEmpty() || !listes.containsKey("carte") || !tire && !dessus(listes.get("carte")[0], listes.get("carte")[1], listes.get("carte")[2], listes.get("carte")[3])) return true;
		tire = true;
		tx -= dx * Polices.echelle() / case_(); tz -= dy * Polices.echelle() / case_();
		int x = (int) tx, z = (int) tz;
		if (x != 0 || z != 0) { bouger(x, z); tx -= x; tz -= z; }
		return true;
	}
	@Override public boolean mouseReleased(MouseButtonEvent e) { tire = false; tx = tz = 0; return true; }
	@Override boolean ailleurs() { champ = false; return true; }

	private void inviter() { if (!ecrit.isEmpty()) { geste("inviter", "x", ecrit); if (parti) { ecrit = ""; champ = false; } } }

	// ------------------------------------------------------------------ morceaux de dessin

	private static void vl(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, boolean gris) { Dessins.objet(g, "elyndra:" + nom, cx, cy, taille, gris); }
	private static String court(String s, int police, int w) {
		if (s.isEmpty() || large(s, police) <= w) return s;
		if (police < SOMME) return Suivi.couper(s, police, w, 1).get(0);
		while (s.length() > 1 && large(s + "…", police) > w) s = s.substring(0, s.offsetByCodePoints(s.length(), -1));     // les grandes lettres ne passent pas par Suivi
		return s + "…";
	}
	private static int lignes(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int pas, int max, int c) { if (!s.isEmpty()) for (String q : Suivi.couper(s, police, w, max)) { texte(g, q, police, x, milieu, c); milieu += pas; } return milieu; }
	private static void ligne(GuiGraphicsExtractor g, String a, String b, int x, int y, int w, int c) { int l = texte(g, a, Suivi.FIN, x, y, DOUX); droite(g, court(b, Suivi.GRAS, w - l - p(10)), Suivi.GRAS, x + w, y, c); }
	private static void rang(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord) { Suivi.rect(g, x, y, w, h, 0xB00A131E); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	private static void ressource(GuiGraphicsExtractor g, String modele, int cx, int cy) { int c = p(48); g.fillGradient(cx - c / 2, cy - c / 2, cx + c - c / 2, cy + c - c / 2, 0xFF5B7288, 0xFF34475A); cadre(g, cx - c / 2, cy - c / 2, c, c, Suivi.trait(1), 0xFF7E97AE); Dessins.objet(g, modele, cx, cy, 40, false); }
	private void tete(GuiGraphicsExtractor g, @Nullable UUID u, int x, int y, int taille, int bord) {
		int c = Math.max(8, Math.round(p(taille) / 8F) * 8), b = Suivi.trait(2);
		Suivi.rect(g, x - b, y - b, c + 2 * b, c + 2 * b, bord);
		if (u == null) { g.fillGradient(x, y, x + c, y + c, 0xFF16283C, 0xFF0A1420); signe(g, "perso", x + c / 2, y + c / 2, 18, GRIS); return; }
		PlayerInfo i = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(u);
		Identifier s = (i != null ? i.getSkin() : minecraft.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(u)).playerSkin()).body().texturePath();
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 8F, 8F, c, c, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 40F, 8F, c, c, 8, 8, 64, 64, 0xFFFFFFFF);
	}
	/** style : 0 bleu, 1 or, 2 éteint, 3 discret, 4 grave, 5 grave et discret. */
	private boolean bt(GuiGraphicsExtractor g, String nom, String mot, @Nullable String signe, int x, int y, int w, int h, int style, Runnable r) {
		boolean la = zone(nom, x, y, w, h, style == 2 ? () -> Echange.clic(.6F) : r) && style != 2;
		int[][] c = { { 0xFF1A3850, 0xFF0B1A28, BORD, CLAIR }, { 0xFF7D6229, 0xFF372A0C, OR, 0xFFFFF3D0 }, { 0xFF161E28, 0xFF0E141C, 0xFF2B3947, GRIS }, { 0x00000000, 0x00000000, LISERE, DOUX }, { 0xFF7A2C22, 0xFF35110D, 0xFFE0705A, 0xFFFFE6DE }, { 0x30501812, 0x30501812, 0xFF8A4236, REFUS } };
		int[] k = c[style];
		boolean fin = style == 3 || style == 5;
		g.fillGradient(x, y, x + w, y + h, la ? fin ? 0x18FFFFFF : Suivi.melange(k[0], 0xFFFFFFFF, .14) : k[0], la ? fin ? 0x18FFFFFF : Suivi.melange(k[1], 0xFFFFFFFF, .1) : k[1]);
		cadre(g, x, y, w, h, Suivi.trait(fin ? 1 : 2), k[2]);
		if (mot.isEmpty()) return la;
		int s = signe == null ? 0 : p(18) + p(9), police = style == 1 || style == 4 ? Suivi.GRAS : Suivi.BUT;
		if (large(mot, police) + s > w - p(12)) police = Suivi.FIN;
		String q = court(mot, police, w - s - p(12));
		int l = large(q, police), a = x + (w - l - s) / 2;
		if (signe != null) signe(g, signe, a + p(9), y + h / 2, 18, k[3]);
		texte(g, q, police, a + s, y + h / 2, k[3]);
		return la;
	}
	/** Un mot qu'on clique, aligné à droite. Rend sa largeur. */
	private int lien(GuiGraphicsExtractor g, String nom, String mot, @Nullable String signe, int droite, int milieu, Runnable r) {
		int l = large(mot, Suivi.FIN), s = signe == null ? 0 : p(26);
		boolean la = zone(nom, droite - l - s - p(6), milieu - p(15), l + s + p(12), p(30), r);
		texte(g, mot, Suivi.FIN, droite - l, milieu, la ? CLAIR : SIGNE);
		if (signe != null) signe(g, signe, droite - l - p(16), milieu, 18, la ? CLAIR : SIGNE);
		return l + s;
	}
	/** Une liste qui défile, ligne par ligne. Rend la première à montrer. */
	private int debut(GuiGraphicsExtractor g, String nom, int n, int vues, int x, int y, int w, int h) {
		listes.put(nom, new int[] { x, y, w, h });
		int max = Math.max(0, n - vues), d = Math.clamp(defil.getOrDefault(nom, 0), 0, max);
		defil.put(nom, d);
		if (max > 0) { int b = Math.max(p(24), h * vues / n), l = Suivi.trait(4); Suivi.rect(g, x + w - l, y, l, h, 0x20FFFFFF); Suivi.rect(g, x + w - l, y + (h - b) * d / max, l, b, 0xFF6E93B3); }
		return d;
	}

	// ------------------------------------------------------------------ la fenêtre

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		listes.clear();
		if (t != null) Salle.image(p(L) - 2 * p(20), p(352));                 // la salle se prépare pendant qu'on regarde le reste
		if (!page.equals(dite) && demander("onglet", "x", page)) dite = page;
		double sx = mx, sy = my;
		if (!grave.isEmpty()) mx = my = -1e6;                                // rien ne s'allume dessous
		int[] f = t == null ? sansVille(g, le, he) : ville(g, le, he);
		mx = sx; my = sy;
		if (!grave.isEmpty()) grave(g, f[0], f[1], f[2], f[3]);
	}

	private int[] ville(GuiGraphicsExtractor g, int le, int he) {
		Tete t = this.t;
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(Math.clamp((he - h) / 2, 0, p(8)), (he - h) / 2 - p(24)), m = p(20);
		boolean guerre = page.equals("guerre") && front.g != null, don = page.equals("tresor"), regl = page.equals("reglages");
		fenetre(g, x, y, w, h, guerre || t.vulnerable ? ROUGE : VIOLET);
		decor.ville(g, x, y + p(98), w, y + h, guerre || t.vulnerable);
		Blason.dessiner(g, t.id, x + m, y + p(14), true);
		int tx = x + p(96), l = texte(g, t.nom, GROS, tx, y + p(35), CLAIR), qui = tx + l + p(46);
		signe(g, "couronne", tx + l + p(28), y + p(37), 18, t.rang == 0 ? OR : t.rang == 1 ? SIGNE : GRIS);
		qui += texte(g, v("tu." + RANGS[t.rang]), Suivi.GRAS, qui, y + p(38), t.rang == 0 ? TITRE : t.rang == 1 ? SIGNE : DOUX);
		if (!t.autres.isEmpty()) { String n = v("voir", t.autresNoms.get(0)); int id = t.autres.get(0)[0]; lien(g, "voir", n, "echange", qui + p(54) + large(n, Suivi.FIN), y + p(38), () -> geste("voir", "x", String.valueOf(id))); }
		l = texte(g, v("niveau", t.niveau), Suivi.BUT, tx, y + p(74), VIOLET);
		barre(g, tx + l + p(20), y + p(70), p(220), p(10), t.suivant <= 0 ? 1 : (t.terres - t.palier) / (double) Math.max(1, t.suivant - t.palier), VIOLET);
		texte(g, t.suivant <= 0 ? v("sommet") : v(t.suivant - t.terres > 1 ? "encoreniveaux" : "encoreniveau", Math.max(1, t.suivant - t.terres), t.niveau + 1), Suivi.LETTRE, tx + l + p(254), y + p(75), PALE);
		signe(g, "croix", x + w - p(30), y + p(30), 18, zone("croix", x + w - p(48), y + p(12), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		bt(g, "reglages", v("reglages"), "roue", x + w - p(62) - p(150), y + p(16), p(150), p(36), regl ? 1 : 0, () -> aller("reglages"));
		int a = x + w - m;
		String somme = pieces(don ? t.bourse : t.tresor), dit = v(don ? "tabourse" : "tresor");
		int n = large(somme, Suivi.GRAS);
		texte(g, somme, Suivi.GRAS, a - n, y + p(76), ORCLAIR);
		piece(g, a - n - p(20), y + p(76), 28);
		droite(g, dit, Suivi.FIN, a - n - p(44), y + p(76), DOUX);
		int oy = y + p(104), oh = p(50), ow = (w - 2 * m) / 5;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 5; i++) {
			String o = PAGES[i];
			boolean la = page.equals(o);
			int ox = x + m + i * ow, police = la ? Suivi.GRAS : Suivi.BUT, tl = large(v("page." + o), police), d = ox + (ow - tl - p(34)) / 2;
			boolean s = zone("page." + o, ox, oy, ow, oh, () -> aller(o));
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); } else if (s) g.fillGradient(ox, oy, ox + ow, oy + oh, 0x00FFFFFF, 0x14FFFFFF);
			signe(g, SIGNES[i], d + p(12), oy + oh / 2, 24, la ? ORCLAIR : s ? CLAIR : SIGNE);
			texte(g, v("page." + o), police, d + p(34), oy + oh / 2, la || s ? CLAIR : DOUX);
			if (o.equals("guerre") && t.etat > 0 && !la) signe(g, "alerte", d + p(34) + tl + p(16), oy + oh / 2, 18, ROUGE);
		}
		int cy = oy + oh + p(18), ch = p(566), cx = x + m, cw = w - 2 * m, by = y + h - p(26);
		String pied = "";
		switch (page) {
			case "habitants" -> { habitants(g, t, cx, cy, cw, ch); pied = v("pied.habitants"); }
			case "territoire" -> { territoire(g, t, carte, cx, cy, cw, ch); pied = v(t.gere ? "pied.territoire" : "pied.territoire2"); }
			case "guerre" -> {
				if (!front.actif) { panneau(g, cx, cy, cw, ch, FIN); centre(g, v("guerre.fermee"), Suivi.BUT, cx + cw / 2, cy + ch / 2, DOUX); }
				else if (front.g != null) { guerre(g, t, front, front.g, cx, cy, cw, ch); pied = v("pied.guerre", front.degats[2], front.degats[1], front.degats[0]); }
				else { paix(g, t, front, cx, cy, cw, ch); pied = v("pied.paix"); }
			}
			case "tresor" -> { if (registre) registre(g, coffre, cx, cy, cw, ch); else { tresor(g, t, coffre, cx, cy, cw, ch); pied = v("pied.tresor"); } }
			case "reglages" -> { reglages(g, t, regles, cx, cy, cw, ch); pied = v(regles != null && regles.adj != null ? "pied.reglages3" : "pied.reglages"); }
			default -> { accueil(g, t, cx, cy, cw, ch); pied = v(t.vulnerable ? "pied.vulnerable" : "pied.accueil"); }
		}
		int fin = x + w - m;
		fin -= lien(g, "aide", v("aide"), "aide", fin, by, () -> ouvrirGrave("aide")) + p(28);
		if (regl) fin -= lien(g, "anneaux", v("anneaux"), "exploit", fin, by, () -> geste("anneaux")) + p(28);
		String non = grave.isEmpty() ? mot() : null;
		if (non != null) { signe(g, motBien() ? "coche" : "alerte", x + m + p(9), by, 18, motBien() ? VERT : REFUS); coupe(g, non, Suivi.GRAS, x + m + p(28), by, fin - x - m - p(28), motBien() ? VERT : REFUS); }
		else if (page.equals("tresor") && registre) { boolean la = zone("salle", x + m - p(6), by - p(16), p(210), p(32), () -> { Echange.clic(1); registre = false; }); signe(g, "retour", x + m + p(9), by, 18, la ? CLAIR : SIGNE); texte(g, v("salle.revenir"), Suivi.BUT, x + m + p(28), by, la ? CLAIR : SIGNE); }
		else coupe(g, pied, Suivi.FIN, x + m, by, fin - x - m, PALE);
		return new int[] { x, y, w, h };
	}

	// ------------------------------------------------------------------ accueil

	private record Faire(String icone, String titre, String sous, String bouton, String nom, boolean presse, boolean surplace, Runnable r) {}

	private List<Faire> afaire(Tete t) {
		List<Faire> l = new ArrayList<>();
		if (t.vulnerable) l.add(new Faire("vl_etat_retard", v("faire.dette"), v("faire.dette2", pieces(t.dette)), v("faire.payer"), "dette", true, false, () -> { vuePrix = t.dette; ouvrirGrave("dette"); }));
		else if (t.arriere > 0) l.add(new Faire("vl_etat_retard", v("faire.retard"), t.malus.stream().filter(m -> m.niveau == t.arriere).map(m -> m.nom + " : " + m.effets).findFirst().orElse(v("faire.retard2")), v(t.gere ? "faire.regler" : "faire.deposer"), "retard", true, !t.gere, () -> { if (t.gere) geste("avance"); else geste("deposer", "x", ""); }));
		for (Res r : t.res) if (r.cout > 0 && r.jours() < 2) l.add(new Faire(r.icone, v(r.stock < r.cout ? "faire.plusde" : "faire.bientot", r.nom.toLowerCase(Locale.ROOT)), v(r.stock < r.cout ? "faire.manque" : "faire.unjour", r.cout - r.stock), v("faire.deposer"), "manque." + r.id, true, true, () -> geste("deposer", "x", r.id)));
		if (t.portees > 0) l.add(new Faire("vl_guerre_trophee", v(t.portees > 1 ? "faire.reliques" : "faire.relique"), v("faire.relique2"), v("faire.voir"), "relique", true, false, () -> aller("tresor")));
		if (t.etat > 0) l.add(new Faire("vl_guerre_banniere", v(t.etat == 2 ? "faire.guerre" : "faire.guerre1", t.ennemi), v("faire.guerre2"), v("faire.voir"), "guerre", true, false, () -> aller("guerre")));
		else if (!t.ennemi.isEmpty()) l.add(new Faire("vl_guerre_banniere", v("faire.demande", t.ennemi), v("faire.demande2"), v("faire.voir"), "guerre", false, false, () -> aller("guerre")));
		if (t.offertes > 0 && t.terres < t.max) l.add(new Faire("vl_territoire", n("faire.offerte", t.offertes), v("faire.offerte2"), v(t.gere ? "faire.placer" : "faire.voir"), "offertes", false, false, () -> aller("territoire")));
		if (t.maire && !t.gardien) l.add(new Faire("vl_couronne", v("faire.gardien"), v("faire.gardien2"), v("faire.poser"), "gardien", false, true, () -> geste("gardien")));
		if (t.maire && !t.voyage) l.add(new Faire("vl_pnj_voyage", v("faire.voyage"), v("faire.gardien2"), v("faire.poser"), "voyage", false, true, () -> geste("voyage")));
		return l;
	}

	private void accueil(GuiGraphicsExtractor g, Tete t, int x, int y, int w, int h) {
		int a = (w - p(16)) / 2, xb = x + a + p(16), m = p(18), i2 = a - 2 * m, h1 = p(290), h2 = h - h1 - p(16);
		panneau(g, x, y, a, h1, FIN);
		partie(g, v("afaire"), x + m, y + p(26), i2);
		List<Faire> l = afaire(t);
		if (l.isEmpty()) { vl(g, "vl_etat_ok", x + a / 2, y + p(130), 64, false); centre(g, v("rienafaire"), Suivi.GRAS, x + a / 2, y + p(190), VERT); centre(g, v("rienafaire2"), Suivi.FIN, x + a / 2, y + p(218), DOUX); }
		int d = debut(g, "faire", l.size(), 3, x, y + p(48), a - p(5), h1 - p(60));
		for (int i = 0; i < 3 && d + i < l.size(); i++) {
			Faire f = l.get(d + i);
			int yy = y + p(48) + i * p(77), rh = p(70), bw = p(104);
			boolean loin = f.surplace && !t.ici;
			rang(g, x + m, yy, i2, rh, f.presse ? ORANGE : 0xFF2A4A66);
			if (f.presse) { g.fillGradient(x + m, yy, x + m + i2, yy + rh, 0x30FFB25E, 0x08FFB25E); Suivi.rect(g, x + m, yy, p(3), rh, ORANGE); }
			if (f.icone.contains(":")) ressource(g, f.icone, x + m + p(40), yy + rh / 2); else vl(g, f.icone, x + m + p(40), yy + rh / 2, 48, false);
			coupe(g, f.titre, Suivi.GRAS, x + m + p(76), yy + p(24), i2 - bw - p(96), f.presse ? 0xFFFFD9A8 : CLAIR);
			coupe(g, loin ? v("loin") : f.sous, Suivi.FIN, x + m + p(76), yy + p(48), i2 - bw - p(96), loin ? ORANGE : DOUX);
			bt(g, "faire." + f.nom, f.bouton, null, x + m + i2 - p(14) - bw, yy + (rh - p(38)) / 2, bw, p(38), loin ? 2 : f.presse ? 1 : 0, f.r);
		}
		int yb = y + h1 + p(16);
		panneau(g, x, yb, a, h2, FIN);
		partie(g, v("taville"), x + m, yb + p(26), i2);
		String[][] s = { { v("stat.habitants"), v("stat.enligne", t.habitants, t.enligne) }, { v("stat.parcelles"), v("stat.sur", t.terres, t.max) + (t.postes > 0 ? v("stat.postes", t.postes) : "") }, { v("stat.guerres"), n("gagnee", t.victoires) + ", " + n("perdue", t.defaites) }, { v("stat.voyages"), v(t.voyage ? "stat.pose" : "stat.paspose") }, { v("stat.fondee"), jour(t.cree) } };
		for (int i = 0; i < 5; i++) { int yy = yb + p(64) + i * p(40); if (i > 0) filet(g, x + m, yy - p(20), i2); ligne(g, s[i][0], s[i][1], x + m, yy, i2, CLAIR); }
		// l'entretien
		int h3 = p(354), h4 = h - h3 - p(16), yd = y + h3 + p(16), c = t.vulnerable ? ROUGE : t.arriere > 0 ? ORANGE : VERT;
		panneau(g, xb, y, a, h3, t.vulnerable ? BRIQUE : FIN);
		String et = v(t.vulnerable ? "vulnerable" : t.arriere > 0 ? "enretard" : "ajour");
		partie(g, v("entretien"), xb + m, y + p(26), i2 - large(et, Suivi.GRAS) - p(40));
		droite(g, et, Suivi.GRAS, xb + a - m, y + p(26), c); signe(g, t.vulnerable || t.arriere > 0 ? "alerte" : "coche", xb + a - m - large(et, Suivi.GRAS) - p(16), y + p(26), 18, c);
		texte(g, v("prelevement"), Suivi.FIN, xb + m, y + p(60), DOUX);
		droite(g, v("dans", dans(t.prochain)), Suivi.GRAS, xb + a - m, y + p(60), CLAIR);
		int dr = debut(g, "res", t.res.size(), 3, xb, y + p(80), a - p(5), p(198));
		for (int i = 0; i < 3 && dr + i < t.res.size(); i++) {
			Res r = t.res.get(dr + i);
			int yy = y + p(80) + i * p(66), j = r.jours(), cc = j < 2 ? j < 1 ? ROUGE : ORANGE : VERT;
			boolean la = dessus(xb + m, yy, i2, p(66));
			filet(g, xb + m, yy, i2);
			ressource(g, r.icone, xb + m + p(24), yy + p(33));
			int q = texte(g, r.nom, Suivi.GRAS, xb + m + p(62), yy + p(22), CLAIR);
			if (la && t.ici) {                                                   // la souris dessus : déposer ou reprendre cette ressource seulement
				int bw = p(112), bx = xb + a - m - bw;
				if (t.gere) { bt(g, "retirer." + r.id, v("retirer", Math.min(64, r.stock)), null, bx, yy + p(6), bw, p(30), r.stock > 0 ? 3 : 2, () -> geste("retirer", "x", r.id)); bx -= bw + p(8); }
				bt(g, "deposer." + r.id, v("faire.deposer"), null, bx, yy + p(6), bw, p(30), 0, () -> geste("deposer", "x", r.id));
				coupe(g, v("enreserve", r.stock), Suivi.FIN, xb + m + p(62) + q + p(14), yy + p(22), bx - (xb + m + p(62) + q + p(24)), DOUX);
			} else {
				texte(g, v("reserve", r.stock, r.cout), Suivi.FIN, xb + m + p(62) + q + p(14), yy + p(22), DOUX);
				droite(g, j > 98 ? "" : n("jour", j), Suivi.GRAS, xb + a - m, yy + p(22), cc);
			}
			barre(g, xb + m + p(62), yy + p(43), i2 - p(62), p(9), r.cout <= 0 ? 1 : r.stock / (r.cout * 10.0), cc);
		}
		int bw = (i2 - p(14)) / 2;
		bt(g, "toutdeposer", v(t.ici ? "toutdeposer" : "vadans"), null, xb + m, y + h3 - p(60), bw, p(44), t.ici ? 1 : 2, () -> geste("deposer", "x", ""));
		bt(g, "avance", v(t.arriere > 0 ? "reglerretard" : "avance"), null, xb + m + bw + p(14), y + h3 - p(60), bw, p(44), t.gere ? 0 : 2, () -> geste("avance"));
		// les bénédictions
		panneau(g, xb, yd, a, h4, FIN);
		partie(g, v("encours"), xb + m, yd + p(26), i2);
		List<Faveur> f = t.faveurs.stream().filter(z -> z.fin > maintenant()).toList();
		if (f.isEmpty()) { centre(g, v("sansfaveur"), Suivi.BUT, xb + a / 2, yd + p(100), DOUX); centre(g, v("sansfaveur2"), Suivi.FIN, xb + a / 2, yd + p(128), PALE); }
		int df = debut(g, "faveurs", f.size(), 2, xb, yd + p(48), a - p(5), h4 - p(56));
		for (int i = 0; i < 2 && df + i < f.size(); i++) {
			Faveur z = f.get(df + i);
			int yy = yd + p(48) + i * p(68);
			if (i > 0) filet(g, xb + m, yy, i2);
			Dessins.objet(g, z.icone, xb + m + p(24), yy + p(34), 40, false);
			texte(g, z.nom, Suivi.GRAS, xb + m + p(62), yy + p(23), CLAIR);
			String r = v("encore", temps(z.fin - maintenant()));
			coupe(g, effet(z), Suivi.FIN, xb + m + p(62), yy + p(47), i2 - p(76) - large(r, Suivi.FIN), DOUX);
			droite(g, r, Suivi.FIN, xb + a - m, yy + p(34), VERT);
		}
	}
	private static String effet(Faveur f) { return v("faveur." + f.id, f.valeur); }

	// ------------------------------------------------------------------ habitants

	private void habitants(GuiGraphicsExtractor g, Tete t, int x, int y, int w, int h) {
		int a = p(776), xb = x + a + p(16), b = w - a - p(16), m = p(18), bh = p(48), bb = p(140), cw = a - bb - p(10);
		boolean la = zone("champ", x, y, cw, bh, () -> { if (t.gere) { Echange.clic(1.1F); champ = true; } });
		Suivi.rect(g, x, y, cw, bh, 0xD0050A11); cadre(g, x, y, cw, bh, Suivi.trait(champ ? 2 : 1), champ ? OR : la && t.gere ? CLAIR : BORD);
		signe(g, t.gere ? "loupe" : "cadenas", x + p(26), y + bh / 2, 18, SIGNE);
		int l = ecrit.isEmpty() ? 0 : texte(g, ecrit, Suivi.BUT, x + p(48), y + bh / 2, CLAIR);
		if (ecrit.isEmpty() && !champ) coupe(g, v(t.gere ? "inviter.qui" : "inviter.non"), Suivi.BUT, x + p(48), y + bh / 2, cw - p(60), PALE);
		if (champ && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, x + p(50) + l, y + p(13), Suivi.trait(2), bh - p(26), SIGNE);
		bt(g, "inviter", v("inviter"), "plus", x + a - bb, y, bb, bh, t.gere && !ecrit.isEmpty() ? 1 : t.gere ? 0 : 2, () -> { if (ecrit.isEmpty()) { champ = true; Echange.clic(1.1F); } else inviter(); });
		int yy = y + p(74), rh = p(60);
		partie(g, n("habitant", gens.size()) + ", " + v("enligne", gens.stream().filter(Habitant::la).count()), x, yy, a);
		yy += p(20);
		int d = debut(g, "gens", gens.size(), 6, x, yy, a, 6 * p(67) - p(7)), lw = gens.size() > 6 ? a - p(12) : a;
		for (int i = 0; i < 6; i++, yy += rh + p(7)) {
			if (d + i >= gens.size()) continue;
			Habitant q = gens.get(d + i);
			boolean moi = q.u.equals(t.moi), choix = q.u.equals(choisi), s = zone("gens." + q.nom, x, yy, lw, rh, () -> { Echange.clic(1.1F); taire(); choisi = q.u; });
			rang(g, x, yy, lw, rh, choix ? OR : s ? BORD : q.la ? 0xFF2F5F86 : 0xFF1C2C3D);
			if (choix) Suivi.fond(g, x, yy, lw, rh, p(60), 0x906B5423);
			tete(g, q.id, x + p(12), yy + (rh - Math.round(p(40) / 8F) * 8) / 2, 40, q.la ? VERT : 0xFF2B3947);
			int n = texte(g, court(q.nom, Suivi.GRAS, p(200)), Suivi.GRAS, x + p(70), yy + rh / 2, q.la || choix ? CLAIR : DOUX);
			if (moi) texte(g, v("toi"), Suivi.LETTRE, x + p(70) + n + p(12), yy + rh / 2 + p(1), ORCLAIR);
			if (q.rang < 2) signe(g, "couronne", x + p(322), yy + rh / 2, 18, q.rang == 0 ? OR : SIGNE);
			texte(g, v("rang." + RANGS[q.rang]), Suivi.BUT, x + p(342), yy + rh / 2, q.rang == 0 ? TITRE : q.rang == 1 ? SIGNE : DOUX);
			droite(g, v(q.la ? "enlignela" : "absent"), Suivi.FIN, x + lw - p(20), yy + rh / 2, q.la ? VERT : GRIS);
		}
		// les invitations en attente
		int ih = h - (yy - y);
		Suivi.rect(g, x, yy, a, ih, 0x60060B12); cadre(g, x, yy, a, ih, Suivi.trait(1), 0xFF1F3347);
		List<Attente> at = attente.stream().filter(z -> z.fin > maintenant()).toList();
		signe(g, "sablier", x + p(32), yy + ih / 2, 24, at.isEmpty() ? GRIS : ORANGE);
		if (at.isEmpty()) texte(g, v("attente.aucune"), Suivi.BUT, x + p(70), yy + ih / 2, PALE);
		else {
			String r = v("encore", dans(at.get(0).fin));
			droite(g, r, Suivi.FIN, x + a - p(20), yy + ih / 2, ORANGE);
			coupe(g, at.size() == 1 ? v("attente.un", at.get(0).nom) : v(at.size() == 2 ? "attente.deux" : "attente.plus", at.get(0).nom, at.size() - 1), Suivi.BUT, x + p(70), yy + ih / 2, a - p(110) - large(r, Suivi.FIN), DOUX);
		}
		// celui qu'on regarde
		int hd = p(376), i2 = b - 2 * m;
		panneau(g, xb, y, b, hd, FIN);
		Habitant q = gens.stream().filter(z -> z.u.equals(choisi)).findFirst().orElse(null);
		if (q != null) {
			g.fillGradient(xb, y, xb + b, y + p(100), 0x30B493FF, 0x00B493FF);
			tete(g, q.id, xb + m + p(2), y + p(20), 64, q.la ? VERT : 0xFF2B3947);
			texte(g, court(q.nom, GROS, i2 - p(86)), GROS, xb + m + p(86), y + p(38), CLAIR);
			texte(g, v("rangla", v("rang." + RANGS[q.rang]), v(q.la ? "enlignela" : "absent").toLowerCase(Locale.ROOT)), Suivi.FIN, xb + m + p(86), y + p(70), DOUX);
			String[][] s = { { v("depuis"), q.depuis <= 0 ? "?" : jour(q.depuis) }, { v("donne"), pieces(q.don) } };
			for (int i = 0; i < 2; i++) { filet(g, xb + m, y + p(106) + i * p(38), i2); ligne(g, s[i][0], s[i][1], xb + m, y + p(125) + i * p(38), i2, CLAIR); }
			boolean moi = q.u.equals(t.moi), exclure = !moi && q.rang > 0 && (t.maire || t.gere && q.rang == 2);
			if (moi) {
				if (t.rang > 0) { lignes(g, v("moi"), Suivi.FIN, xb + m, y + p(206), i2, p(25), 3, DOUX); bt(g, "quitter", v("quitter"), "sortie", xb + m, y + hd - p(62), i2, p(44), 5, () -> ouvrirGrave("quitter")); }
				else lignes(g, v("moimaire"), Suivi.FIN, xb + m, y + p(206), i2, p(25), 5, DOUX);
			} else if (t.maire && q.rang > 0) {
				bt(g, "nommer", v(q.rang == 2 ? "nommer" : "rendreresident"), q.rang == 2 ? "couronne" : null, xb + m, y + p(194), i2, p(44), 0, () -> geste(q.rang == 2 ? "promouvoir" : "retrograder", "x", q.u));
				bt(g, "mairie", v("mairie"), null, xb + m, y + p(248), i2, p(44), 3, () -> { gnom = q.nom; gid = q.u; ouvrirGrave("mairie"); });
			} else lignes(g, v(q.rang == 0 ? "lemaire" : exclure ? "auxadjoints" : "auxautres"), Suivi.FIN, xb + m, y + p(206), i2, p(25), 4, PALE);
			if (exclure) bt(g, "exclure", v("exclure"), "sortie", xb + m, y + hd - p(62), i2, p(44), 5, () -> { gnom = q.nom; gid = q.u; ouvrirGrave("exclure"); });
		}
		// les rôles
		int ys = y + hd + p(16), hs = h - hd - p(16);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, v("roles"), xb + m, ys + p(26), i2);
		int[] c = { TITRE, SIGNE, CLAIR };
		for (int i = 0; i < 3; i++) { texte(g, v("rang." + RANGS[i]), Suivi.GRAS, xb + m, ys + p(60) + i * p(38), c[i]); coupe(g, v("role." + RANGS[i]), Suivi.FIN, xb + m + p(98), ys + p(60) + i * p(38), i2 - p(98), DOUX); }
	}

	// ------------------------------------------------------------------ territoire

	private static final int COLS = 15, RANGEES = 11;

	/** Le terrain vu du ciel, le même que sur la carte du monde. Un morceau : 32 parcelles de côté, 8 pixels par parcelle. */
	private static void terrain(GuiGraphicsExtractor g, Carte c, int px0, int pz0, int gx, int gy, int k) {
		CarteTerrain.tour();
		for (int l = 0; l < RANGEES; l++) for (int i = 0; i < COLS; i++) { int q = Math.floorMod((px0 + i) * 7 + (pz0 + l) * 13 + (px0 + i) * (pz0 + l), 5); Suivi.rect(g, gx + i * k, gy + l * k, k, k, q < 3 ? 0xFF26352B : q < 4 ? 0xFF2A3A2E : 0xFF223027); }
		if (c.monde.isEmpty()) return;
		int cote = 32 * k;
		for (int tz = Math.floorDiv(pz0, 32); tz <= Math.floorDiv(pz0 + RANGEES - 1, 32); tz++) for (int tx = Math.floorDiv(px0, 32); tx <= Math.floorDiv(px0 + COLS - 1, 32); tx++) {
			Identifier id = CarteTerrain.texture(c.monde, tx, tz, CarteTerrain.VRAI, 0);
			if (id == null) continue;
			int x0 = Math.max(px0, tx * 32), x1 = Math.min(px0 + COLS, tx * 32 + 32), z0 = Math.max(pz0, tz * 32), z1 = Math.min(pz0 + RANGEES, tz * 32 + 32), w = (x1 - x0) * k, h = (z1 - z0) * k;
			g.blit(RenderPipelines.GUI_TEXTURED, id, gx + (x0 - px0) * k, gy + (z0 - pz0) * k, (float) ((x0 - tx * 32) * k), (float) ((z0 - tz * 32) * k), w, h, w, h, cote, cote, 0xFFE6E6E6);
		}
	}
	private String ou(Carte c, long k) {
		int x = (int) (k >> 32) - c.x, z = (int) k - c.z;
		String s = Math.abs(z) * 2 >= Math.abs(x) ? z < 0 ? "n" : z > 0 ? "s" : "" : "", q = Math.abs(x) * 2 >= Math.abs(z) ? x < 0 ? "o" : x > 0 ? "e" : "" : "";
		return s.isEmpty() && q.isEmpty() ? v("ou.centre") : v("ou." + s + q);
	}

	private void territoire(GuiGraphicsExtractor g, Tete t, Carte c, int x, int y, int w, int h) {
		int a = p(756), xb = x + a + p(16), b = w - a - p(16), m = p(18), k = case_(), gx = x + (a - COLS * k) / 2, gy = y + (h - RANGEES * k) / 2, t1 = Suivi.trait(1), t2 = Suivi.trait(2), px0 = c.x + vx - 7, pz0 = c.z + vz - 5;
		panneau(g, x, y, a, h, FIN);
		listes.put("carte", new int[] { gx, gy, COLS * k, RANGEES * k });
		terrain(g, c, px0, pz0, gx, gy, k);
		for (int l = 0; l < RANGEES; l++) for (int i = 0; i < COLS; i++) {
			int cx = gx + i * k, cy = gy + l * k, q = p(6), n = k - 2 * q;
			long z = cle(px0 + i, pz0 + l);
			boolean moi = c.moi.contains(z), libre = c.libres.contains(z), autre = c.autres.containsKey(z), non = c.non.containsKey(z) && !autre, la = z == cherche, s = zone("parcelle." + i + "." + l, cx, cy, k, k, () -> { if (!tire) { Echange.clic(1.1F); taire(); cherche = z; } });
			if (moi) { Suivi.rect(g, cx, cy, k, k, 0x409A6CFF); Suivi.rect(g, cx, cy, k, t1, 0x40FFFFFF); Suivi.rect(g, cx, cy, t1, k, 0x40FFFFFF); if (la) cadre(g, cx + q, cy + q, n, n, t2, 0xFFFFE7B0); else if (s) Suivi.rect(g, cx, cy, k, k, 0x20FFFFFF); }
			else if (autre) { Suivi.rect(g, cx, cy, k, k, 0x60D8503C); if (la || s) cadre(g, cx, cy, k, k, la ? t2 : t1, 0xFFFFC9B8); }
			else Suivi.rect(g, cx, cy, k, k, libre ? 0x20060B12 : 0x58060B12);
			if (non) { Suivi.rect(g, cx, cy, k, k, 0x90060B12); signe(g, "cadenas", cx + k / 2, cy + k / 2, 18, la ? 0xFFFFFFFF : 0xFFB9C3CE); if (la) cadre(g, cx + q, cy + q, n, n, t2, 0xFFFFE7B0); }
			else if (libre) {
				if (la) Suivi.rect(g, cx + q, cy + q, n, n, 0xC07D6229); else if (s) Suivi.rect(g, cx + q, cy + q, n, n, 0x607D6229);
				cadre(g, cx + q, cy + q, n, n, la ? t2 : t1, la ? 0xFFFFE7B0 : 0xB0E0B85C);
				signe(g, "plus", cx + k / 2, cy + k / 2, 18, la || s ? 0xFFFFFFFF : 0xE0FFE7B0);
			} else if (la && !moi && !autre) cadre(g, cx + q, cy + q, n, n, t1, 0x90FFFFFF);
		}
		for (long z : c.moi) {
			int i = (int) (z >> 32) - px0, l = (int) z - pz0, cx = gx + i * k, cy = gy + l * k, o = 0xFFD9C4FF;
			if (i < 0 || l < 0 || i >= COLS || l >= RANGEES) continue;
			int X = (int) (z >> 32), Z = (int) z;
			if (!c.moi.contains(cle(X, Z - 1))) Suivi.rect(g, cx, cy, k, t2, o);
			if (!c.moi.contains(cle(X, Z + 1))) Suivi.rect(g, cx, cy + k - t2, k, t2, o);
			if (!c.moi.contains(cle(X - 1, Z))) Suivi.rect(g, cx, cy, t2, k, o);
			if (!c.moi.contains(cle(X + 1, Z))) Suivi.rect(g, cx + k - t2, cy, t2, k, o);
		}
		int bi = 7 - vx, bl = 5 - vz;
		if (bi >= 0 && bl >= 0 && bi < COLS && bl < RANGEES) Blason.dessiner(g, t.id, gx + bi * k + (k - p(28)) / 2, gy + bl * k + (k - p(40)) / 2, false);
		cadre(g, gx, gy, COLS * k, RANGEES * k, t1, LISERE);
		int nd = p(34); Suivi.rect(g, gx + p(10), gy + p(10), nd, nd, 0xC8060B12); cadre(g, gx + p(10), gy + p(10), nd, nd, t1, LISERE); centre(g, v("nord"), Suivi.GRAS, gx + p(10) + nd / 2, gy + p(10) + nd / 2, ORCLAIR);
		if (vx != 0 || vz != 0) { int by = gy + p(50); boolean s = zone("recentrer", gx + p(10), by, nd, nd, () -> { Echange.clic(1); vx = vz = 0; }); Suivi.rect(g, gx + p(10), by, nd, nd, 0xC8060B12); cadre(g, gx + p(10), by, nd, nd, t1, s ? CLAIR : LISERE); signe(g, "maison", gx + p(10) + nd / 2, by + nd / 2, 18, s ? CLAIR : SIGNE); }

		// la parcelle choisie
		int i2 = b - 2 * m, h1 = p(228), by = y + h1 - p(62), X = (int) (cherche >> 32), Z = (int) cherche;
		boolean moi = c.moi.contains(cherche), libre = c.libres.contains(cherche), coeur = moi && Math.abs(X - c.x) <= 1 && Math.abs(Z - c.z) <= 1, autre = c.autres.containsKey(cherche);
		String non = c.non.get(cherche), titre = v(coeur ? "parcelle.coeur" : moi ? "parcelle.moi" : libre ? "parcelle.libre" : autre ? "parcelle.autre" : non != null ? "parcelle.non" : "parcelle.loin");
		panneau(g, xb, y, b, h1, libre ? OR : moi ? VIOLET : FIN);
		int teinte = libre ? 0xE0B85C : moi ? 0xB493FF : 0x4D86B4;
		g.fillGradient(xb, y, xb + b, y + p(90), 0x30000000 | teinte, teinte);
		texte(g, titre, GRAND, xb + m, y + p(32), TITRE);
		texte(g, autre ? c.autres.get(cherche) : ou(c, cherche), Suivi.FIN, xb + m, y + p(62), DOUX);
		filet(g, xb + m, y + p(84), i2);
		if (libre) {
			boolean offerte = t.offertes > 0, plein = t.terres >= t.max, ress = !(offerte && c.sansress), pauvre = !offerte && t.bourse < c.prix, court = ress && !c.assez;
			String prix = pieces(c.prix) + (c.ress.isEmpty() ? "" : ", " + c.ress);
			ligne(g, v(offerte ? "prixnormal" : "prix"), prix, xb + m, y + p(104), i2, offerte ? GRIS : pauvre || court ? REFUS : ORCLAIR);
			filet(g, xb + m, y + p(124), i2);
			ligne(g, v(offerte ? "pourtoi" : "tabourse"), offerte ? v("offerte") + (c.sansress || c.ress.isEmpty() ? "" : ", " + c.ress) : pieces(t.bourse), xb + m, y + p(144), i2, offerte ? VERT : pauvre ? REFUS : CLAIR);
			String mot = !t.gere ? v("reserve.gere") : !t.ici ? v("vadans") : t.vulnerable || c.retard ? v("parcelle.retard") : plein ? v("parcelle.plein") : court ? v("parcelle.court") : pauvre ? v("pasassez") : v("parcelle.ajouter");
			boolean ok = t.gere && t.ici && !t.vulnerable && !c.retard && !plein && !court && !pauvre;
			bt(g, "ajouter", mot, ok ? "plus" : null, xb + m, by, i2, p(46), ok ? 1 : 2, () -> geste("parcelle", "x", X + " " + Z, "p", String.valueOf(offerte ? 0 : c.prix)));
		} else if (moi && !coeur) {
			lignes(g, v("parcelle.moi2"), Suivi.FIN, xb + m, y + p(108), i2, p(25), 2, DOUX);
			bt(g, "rendre", v(!t.gere ? "reserve.gere" : t.ici ? "parcelle.rendre" : "vadans"), null, xb + m, by, i2, p(46), t.gere && t.ici ? 5 : 2, () -> { gid = X + " " + Z; ouvrirGrave("rendre"); });
		} else lignes(g, coeur ? v("parcelle.coeur2") : autre ? v("parcelle.autre2") : non != null ? non : v("parcelle.loin2"), Suivi.FIN, xb + m, y + p(110), i2, p(26), 4, DOUX);
		// tout le territoire
		int y2 = y + h1 + p(16), h2 = p(188);
		panneau(g, xb, y2, b, h2, FIN);
		partie(g, v("tonterritoire"), xb + m, y2 + p(26), i2);
		ligne(g, v("stat.parcelles"), v("stat.sur", t.terres, t.max), xb + m, y2 + p(60), i2, CLAIR);
		barre(g, xb + m, y2 + p(78), i2, p(10), t.terres / (double) Math.max(1, t.max), VIOLET);
		ligne(g, v("encoreoffertes"), v("stat.sur", t.offertes, t.offtotal), xb + m, y2 + p(110), i2, t.offertes > 0 ? VERT : GRIS);
		if (t.parhab > 0) lignes(g, v("parhabitant", t.parhab), Suivi.FIN, xb + m, y2 + p(143), i2, p(24), 2, PALE);
		// les avant-postes
		int y3 = y2 + h2 + p(16), h3 = h - (y3 - y), ax = xb + m + p(68), aw = i2 - p(68);
		boolean ouvert = c.apactif && t.niveau >= c.apniveau, achat = c.apnon.isEmpty();
		panneau(g, xb, y3, b, h3, ouvert ? FIN : 0xFF1C2C3D);
		vl(g, "baton_claim", xb + m + p(26), y3 + h3 / 2, 48, false);
		int l = texte(g, v("avantposte"), Suivi.GRAS, ax, y3 + p(28), ouvert ? CLAIR : DOUX);
		if (!ouvert) { signe(g, "cadenas", ax + l + p(18), y3 + p(27), 18, GRIS); lignes(g, c.apactif ? v("avantposte.ferme", c.apniveau, argent(c.apprix)) : v("avantposte.non"), Suivi.FIN, ax, y3 + p(56), aw, p(24), 2, PALE); }
		else {
			droite(g, v("stat.sur", c.postes.size(), c.apmax), Suivi.GRAS, ax + aw, y3 + p(28), CLAIR);
			coupe(g, c.postes.isEmpty() ? achat ? pieces(c.apprix) + (c.apress.isEmpty() ? "" : ", " + c.apress) : c.apnon : String.join(", ", c.postes), Suivi.FIN, ax, y3 + p(54), aw, DOUX);
			if (!c.postes.isEmpty() && !achat) coupe(g, c.apnon, Suivi.FIN, ax, y3 + p(84), aw, PALE);
			else bt(g, "baton", v(!t.gere ? "reserve.gere" : t.ici ? "avantposte.acheter" : "vadans"), null, ax, y3 + p(70), aw, p(38), achat && t.gere && t.ici ? 0 : 2, () -> ouvrirGrave("baton"));
		}
	}

	// ------------------------------------------------------------------ guerre

	private static void camp(GuiGraphicsExtractor g, int x, int y, int w, int id, String nom, String sous, int vie, int max, boolean droite) {
		int c = vie * 100 > max * 60 ? VERT : vie * 100 > max * 30 ? ORANGE : ROUGE, bx = droite ? x + w - p(56) : x, tx = droite ? x + w - p(76) : x + p(76);
		Blason.dessiner(g, id, bx, y, true);
		if (droite) { droite(g, nom, GROS, tx, y + p(24), CLAIR); droite(g, sous, Suivi.FIN, tx, y + p(58), DOUX); } else { texte(g, nom, GROS, tx, y + p(24), CLAIR); texte(g, sous, Suivi.FIN, tx, y + p(58), DOUX); }
		int by = y + p(100), bh = p(22);
		barre(g, x, by, w, bh, vie / (double) max, c);
		for (int s : new int[] { 30, 60 }) Suivi.rect(g, x + w * s / 100, by, Suivi.trait(2), bh, 0xB0060B12);
		texte(g, v("banniere"), Suivi.FIN, x, by + p(42), DOUX);
		droite(g, v("stat.sur", vie, max), Suivi.GRAS, x + w, by + p(42), c);
	}
	private static String moitie(String k, int pct) { return pct == 50 ? v(k + ".moitie") : v(k + ".part", pct); }

	private void guerre(GuiGraphicsExtractor g, Tete t, Front f, Guerre o, int x, int y, int w, int h) {
		int m = p(20), h1 = p(196), cw = p(450);
		panneau(g, x, y, w, h1, BRIQUE);
		g.fillGradient(x, y, x + w, y + h1, 0x38A8321E, 0x00A8321E);
		camp(g, x + m, y + p(20), cw, t.id, t.nom, v("taville"), o.vie, o.max, false);
		camp(g, x + w - m - cw, y + p(20), cw, o.eid, o.enom, n("habitant", o.en) + ", " + n("parcelle", o.eterres), o.leur, o.max, true);
		int mi = x + w / 2;
		signe(g, "epees", mi, y + p(46), 34, SAUMON);
		centre(g, v(o.active ? "guerre.encours" : "guerre.declaree"), Suivi.GRAS, mi, y + p(88), SAUMON);
		centre(g, v(o.active ? "guerre.fin" : "guerre.debut", dans(o.active ? o.fin : o.debut)), Suivi.BUT, mi, y + p(120), CLAIR);
		centre(g, v("guerre.demandee", o.nous ? t.nom : o.enom), Suivi.FIN, mi, y + p(150), PALE);
		int yb = y + h1 + p(16), hb = h - h1 - p(16), a = p(600), xb = x + a + p(16), b = w - a - p(16), n = p(18), ia = a - 2 * n, ib = b - 2 * n;
		panneau(g, x, yb, a, hb, FIN);
		partie(g, v("combats"), x + n, yb + p(26), ia);
		if (o.combats.isEmpty()) { centre(g, v("combats.aucun"), Suivi.BUT, x + a / 2, yb + hb / 2, DOUX); centre(g, v("combats.aucun2", chiffre(f.anciennete)), Suivi.FIN, x + a / 2, yb + hb / 2 + p(30), PALE); }
		int d = debut(g, "combats", o.combats.size(), 5, x, yb + p(48), a - p(5), hb - p(56));
		for (int i = 0; i < 5 && d + i < o.combats.size(); i++) {
			Combat c = o.combats.get(d + i);
			int yy = yb + p(48) + i * p(57), mil = yy + p(28);
			boolean nous = !c.nous;                                              // la victime est à eux : c'est nous qui gagnons
			if (i > 0) filet(g, x + n, yy, ia);
			Blason.dessiner(g, nous ? t.id : o.eid, x + n + p(4), mil - p(20), false);
			String le = v("ilya", temps(maintenant() - c.le)), contre = c.rang == 2 ? c.contre : v((nous ? "leur." : "ton.") + RANGS[c.rang], c.contre);
			int l = texte(g, c.qui, Suivi.GRAS, x + n + p(48), mil, nous ? VERT : REFUS), fin = x + a - n - p(62);
			l += texte(g, " " + v("vaincu") + " ", Suivi.BUT, x + n + p(48) + l, mil, DOUX);
			coupe(g, contre, Suivi.BUT, x + n + p(48) + l, mil, fin - large(le, Suivi.FIN) - p(12) - (x + n + p(48) + l), CLAIR);
			droite(g, le, Suivi.FIN, fin, mil, PALE);
			droite(g, "- " + c.coup, Suivi.GRAS, x + a - n, mil, nous ? VERT : ROUGE);
		}
		// ce qui se joue
		panneau(g, xb, yb, b, hb, FIN);
		partie(g, v("enjeu"), xb + n, yb + p(26), ib);
		String[][] s = { { "elyndra:gl_piece", v("enjeu.pieces", argent(f.rbase + f.rpar * o.eterres)) }, { "minecraft:barrel", moitie("enjeu.reserves", f.reserves) }, { "elyndra:bq_bourse", v("enjeu.tresor", f.part) }, { "elyndra:vl_guerre_trophee", v("enjeu.relique") } };
		for (int i = 0; i < 4; i++) {
			int cx = xb + n + i % 2 * (ib / 2), cy = yb + p(66) + i / 2 * p(44);
			if (i == 0) piece(g, cx + p(16), cy, 28); else Dessins.objet(g, s[i][0], cx + p(16), cy, 28, false);
			coupe(g, s[i][1], Suivi.FIN, cx + p(42), cy, ib / 2 - p(46), CLAIR);
		}
		partie(g, v("enjeu2"), xb + n, yb + p(156), ib);
		lignes(g, v("enjeu3", heures(f.malus), n("jour", Math.round(f.treve))), Suivi.FIN, xb + n, yb + p(188), ib, p(25), 2, DOUX);
		filet(g, xb + n, yb + p(236), ib);
		boolean retirer = !o.active && o.nous;
		texte(g, v(retirer ? "retirer.guerre" : "arreter"), Suivi.GRAS, xb + n, yb + hb - p(65), REFUS);
		coupe(g, v(retirer ? "retirer.guerre2" : f.rendre == 50 ? "arreter2" : "arreter3", f.rendre), Suivi.FIN, xb + n, yb + hb - p(37), ib - p(180), DOUX);
		bt(g, "capituler", v(!t.maire ? "reserve.maire" : retirer ? "retirer.bouton" : "capituler"), null, xb + b - n - p(170), yb + hb - p(74), p(170), p(46), t.maire ? 5 : 2, () -> { gid = o.n + (o.active ? " active" : " declaree"); gnom = o.enom; ouvrirGrave("capituler"); });
	}

	private String pourquoi(Cible c, Front f) { return switch (c.non) { case 1 -> v("non.petite", f.minimum); case 2 -> v("non.jeune", n("jour", Math.round(f.age))); case 3 -> v("non.treve", dans(c.jusque)); default -> v("non.guerre"); }; }

	private void paix(GuiGraphicsExtractor g, Tete t, Front f, int x, int y, int w, int h) {
		int a = p(660), xb = x + a + p(16), b = w - a - p(16), m = p(18), h1 = p(84), ia = a - 2 * m, ib = b - 2 * m;
		boolean vaincue = f.vaincue > maintenant(), treve = f.paix > maintenant(), attend = f.attend > 0, libre = f.non.isEmpty() && !attend;
		int vert = vaincue ? 0xFF7A5E : attend ? 0xFFB25E : 0x7BE39A;
		panneau(g, x, y, a, h1, vaincue ? BRIQUE : attend ? 0xFF7A5A2C : 0xFF2F6A4A);
		g.fillGradient(x, y, x + a, y + h1, 0x30000000 | vert, vert);
		vl(g, vaincue ? "vl_malus" : "vl_guerre_bouclier", x + m + p(24), y + h1 / 2, 48, false);
		String nomA = f.villes.stream().filter(z -> z.id == f.attend).map(Cible::nom).findFirst().orElse("");
		texte(g, vaincue ? v("paix.vaincue") : attend ? v("paix.attend", nomA) : treve ? v("paix.treve") : v("paix"), GRAND, x + m + p(66), y + p(32), vaincue ? SAUMON : attend ? 0xFFFFD9A8 : 0xFFC9F5D5);
		coupe(g, vaincue ? v("paix.vaincue2", dans(f.vaincue)) : attend ? v("paix.attend2") : treve ? v("paix.treve2", dans(f.paix)) : libre ? v("paix2") : f.non, Suivi.FIN, x + m + p(66), y + p(60), ia - p(66), DOUX);
		int yb = y + h1 + p(16), hb = h - h1 - p(16);
		panneau(g, x, yb, a, hb, FIN);
		partie(g, v("autresvilles"), x + m, yb + p(26), ia);
		if (f.villes.isEmpty()) centre(g, v("autresvilles.non"), Suivi.BUT, x + a / 2, yb + hb / 2, DOUX);
		int d = debut(g, "villes", f.villes.size(), 5, x, yb + p(48), a - p(5), hb - p(58));
		for (int i = 0; i < 5 && d + i < f.villes.size(); i++) {
			Cible c = f.villes.get(d + i);
			int yy = yb + p(48) + i * p(80), rh = p(72);
			boolean ok = c.non == 0, la = c.id == cible, s = zone("cible." + c.id, x + m, yy, ia, rh, () -> { Echange.clic(1.1F); taire(); cible = c.id; });
			rang(g, x + m, yy, ia, rh, la ? OR : s ? BORD : ok ? 0xFF2F5F86 : 0xFF1C2C3D);
			if (la) Suivi.fond(g, x + m, yy, ia, rh, p(60), 0x906B5423);
			Blason.dessiner(g, c.id, x + m + p(18), yy + (rh - p(40)) / 2, false);
			texte(g, c.nom, Suivi.GRAS, x + m + p(66), yy + p(25), ok ? CLAIR : GRIS);
			texte(g, n("habitant", c.n) + ", " + n("parcelle", c.terres), Suivi.FIN, x + m + p(66), yy + p(49), ok ? DOUX : GRIS);
			if (ok) { if (la) signe(g, "coche", x + m + ia - p(28), yy + rh / 2, 18, OR); } else { String q = pourquoi(c, f); int l = large(q, Suivi.FIN); texte(g, q, Suivi.FIN, x + m + ia - p(18) - l, yy + rh / 2, PALE); signe(g, "cadenas", x + m + ia - p(36) - l, yy + rh / 2, 18, GRIS); }
		}
		// la guerre qu'on demanderait
		int hd = p(340);
		Cible c = f.villes.stream().filter(z -> z.id == cible).findFirst().orElse(null);
		panneau(g, xb, y, b, hd, c == null ? FIN : BRIQUE);
		if (c != null) {
			g.fillGradient(xb, y, xb + b, y + p(110), 0x38A8321E, 0x00A8321E);
			Blason.dessiner(g, c.id, xb + m, y + p(16), true);
			texte(g, court(c.nom, GROS, ib - p(74)), GROS, xb + m + p(74), y + p(40), CLAIR);
			texte(g, v("sonmaire", c.maire), Suivi.FIN, xb + m + p(74), y + p(74), DOUX);
			boolean pauvre = t.bourse < f.prix;
			String[][] s = { { v("prix"), v("prix.bourse", pieces(f.prix)) }, { v("duree"), v("heures", chiffre(f.duree)) }, { v("accord"), v("accord2") }, { v("agagner"), v("agagner2", argent(f.rbase + f.rpar * c.terres)) } };
			for (int i = 0; i < 4; i++) { int yy = y + p(132) + i * p(38); filet(g, xb + m, yy - p(19), ib); ligne(g, s[i][0], s[i][1], xb + m, yy, ib, i == 0 ? pauvre ? REFUS : ORCLAIR : CLAIR); }
			boolean ok = t.maire && libre && c.non == 0 && !pauvre;
			bt(g, "demander", v(!t.maire ? "reserve.maire" : attend ? "demander.attend" : !libre || c.non != 0 ? "demander.non" : pauvre ? "pasassez" : "demander"), ok ? "epees" : null, xb + m, y + hd - p(64), ib, p(48), ok ? 4 : 2, () -> { gnom = c.nom; gid = String.valueOf(c.id); ouvrirGrave("guerre"); });
		}
		// avant
		int ys = y + hd + p(16), hs = h - hd - p(16);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, v("tesguerres", n("gagnee", t.victoires), n("perdue", t.defaites)), xb + m, ys + p(26), ib);
		if (f.avant.isEmpty()) texte(g, v("tesguerres.non"), Suivi.FIN, xb + m, ys + p(62), PALE);
		int da = debut(g, "avant", f.avant.size(), 3, xb, ys + p(44), b - p(5), p(112));
		for (int i = 0; i < 3 && da + i < f.avant.size(); i++) {
			Avant o = f.avant.get(da + i);
			int yy = ys + p(62) + i * p(38);
			if (i > 0) filet(g, xb + m, yy - p(19), ib);
			String q = v("finguerre." + o.fin, jour(o.quand));
			coupe(g, o.nom, Suivi.BUT, xb + m, yy, ib - large(q, Suivi.FIN) - p(12), CLAIR);
			droite(g, q, Suivi.FIN, xb + b - m, yy, o.fin == 1 ? VERT : o.fin == 0 ? REFUS : DOUX);
		}
		if (f.gobelins > 0) {
			filet(g, xb + m, ys + p(157), ib);
			signe(g, f.gobelins == 1 ? "coche" : "alerte", xb + m + p(9), ys + p(180), 18, f.gobelins == 1 ? VERT : ROUGE);
			coupe(g, f.gmot, Suivi.FIN, xb + m + p(28), ys + p(180), ib - p(28), DOUX);
		}
	}

	// ------------------------------------------------------------------ trésor

	private void tresor(GuiGraphicsExtractor g, Tete t, Coffre c, int x, int y, int w, int h) {
		int hs = p(352), m = p(18);
		g.fillGradient(x, y, x + w, y + hs, 0xFF140F1E, 0xFF0A0810);
		Identifier salle = Salle.image(w, hs);
		if (salle != null) { int al = (int) Math.round(255 * Math.clamp((Echange.maintenant() - Salle.depuis) / 350.0, 0, 1)); g.blit(RenderPipelines.GUI_TEXTURED, salle, x, y, 0F, 0F, w, hs, w, hs, w, hs, al << 24 | 0xFFFFFF); }
		decor.tresor(g, x, y, w, hs);
		Suivi.rect(g, x, y, w, p(68), 0xD8070D15);
		g.fillGradient(x, y + p(68), x + w, y + p(108), 0xD8070D15, 0x00070D15);
		g.fillGradient(x, y + hs - p(120), x + w, y + hs - p(56), 0x00070D15, 0xE0070D15);
		Suivi.rect(g, x, y + hs - p(56), w, p(56), 0xE0070D15);
		int mi = x + w / 2, l = large(argent(t.tresor), SOMME), a = mi - (l + p(56)) / 2;
		piece(g, a + p(20), y + p(38), 40);
		texte(g, argent(t.tresor), SOMME, a + p(56), y + p(38), ORCLAIR);
		texte(g, v("salle"), GRAND, x + m, y + p(30), TITRE);
		texte(g, c.reliques.isEmpty() ? v("salle.aucune") : v(c.reliques.size() > 1 ? "salle.reliques" : "salle.relique", c.reliques.size(), NICHES), Suivi.FIN, x + m, y + p(60), DOUX);
		bt(g, "registre", v("registre"), "livre", x + w - m - p(140), y + p(14), p(140), p(36), 0, () -> { Echange.clic(1); taire(); registre = true; });
		// les niches : ses reliques au milieu, les autres places restent vides
		int nb = Math.min(NICHES, c.reliques.size()), premier = (NICHES - nb) / 2;
		boolean porte = t.portees > 0, place = false;
		Relique vue = null;
		int vuex = 0;
		for (int i = 0; i < NICHES; i++) {
			int cx = mi + p((i - 2.5) * 172), cy = y + p(128), by = y + hs - p(28), r = i - premier;
			if (r < 0 || r >= nb) {
				if (porte && !place) {                                           // il en porte une : la première place vide l'attend
					place = true;
					bt(g, "relique", v(sur("relique") ? "relique.sur" : t.portees > 1 ? "relique.deposers" : "relique.deposer"), null, cx - p(82), by - p(20), p(164), p(38), 1, () -> deuxfois("relique", () -> geste("relique")));
					halo(g, cx, cy + p(40), 0xFFD66E, (int) (90 + 50 * Math.sin(Echange.maintenant() / 400.0)));
				} else centre(g, v("placevide"), Suivi.FIN, cx, by, GRIS);
				continue;
			}
			Relique q = c.reliques.get(r);
			int haut = (int) Math.round(Math.sin(Echange.maintenant() / 900.0 + i) * p(3));
			halo(g, cx, cy, q.couleur, 0xB0);
			Dessins.objet(g, q.modele, cx, cy + haut, 96, false);
			centre(g, court(q.nom, Suivi.GRAS, p(168)), Suivi.GRAS, cx, by - p(11), q.couleur);
			centre(g, court(v("relique." + q.effet, q.valeur), Suivi.LETTRE, p(168)), Suivi.LETTRE, cx, by + p(12), CLAIR);
			if (dessus(cx - p(80), y + p(72), p(160), hs - p(72))) { vue = q; vuex = cx; }
		}
		cadre(g, x, y, w, hs, Suivi.trait(2), 0xFF8A6D30);
		// les bénédictions
		int yb = y + hs + p(14), hb = h - hs - p(14), dw = p(330), nf = Math.max(1, Math.min(4, t.faveurs.size())), bw = (w - dw - nf * p(12)) / nf;
		List<Faveur> l4 = new ArrayList<>(t.faveurs);
		l4.sort(java.util.Comparator.comparing(z -> z.fin <= maintenant()));                  // celles qui veillent déjà d'abord
		for (int i = 0; i < nf && i < l4.size(); i++) {
			Faveur f = l4.get(i);
			int bx = x + i * (bw + p(12)), n = p(14), coup = f.nom.indexOf(' ');
			boolean on = f.fin > maintenant(), pauvre = t.tresor < f.prix;
			panneau(g, bx, yb, bw, hb, on ? 0xFF3F8A5A : FIN);
			if (on) g.fillGradient(bx, yb, bx + bw, yb + hb, 0x387BE39A, 0x087BE39A);
			Dessins.objet(g, f.icone, bx + n + p(20), yb + p(36), 40, false);
			texte(g, coup > 0 ? f.nom.substring(0, coup) : "", Suivi.LETTRE, bx + n + p(46), yb + p(25), PALE);
			coupe(g, f.nom.substring(coup + 1), Suivi.GRAS, bx + n + p(46), yb + p(47), bw - n - p(54), on ? 0xFFC9F5D5 : CLAIR);
			lignes(g, effet(f), Suivi.FIN, bx + n, yb + p(84), bw - 2 * n, p(25), 2, DOUX);
			int yy = yb + hb - p(54), bh = p(42);
			if (on) { signe(g, "coche", bx + n + p(9), yy + bh / 2, 18, VERT); texte(g, v("encoremaj", temps(f.fin - maintenant())), Suivi.GRAS, bx + n + p(28), yy + bh / 2, VERT); continue; }
			boolean ok = t.gere && !pauvre && t.ouvert && t.rang < 3;
			String cle = "faveur." + f.id;
			bt(g, cle, "", null, bx + n, yy, bw - 2 * n, bh, ok ? 1 : 2, () -> deuxfois(cle, () -> geste("faveur", "x", f.id)));
			String ac = v(sur(cle) ? "confirmer" : "activer"), pr = argent(f.prix);
			int k0 = large(ac, Suivi.GRAS), q = k0 + p(40) + large(pr, Suivi.GRAS), o = bx + (bw - q) / 2;
			texte(g, ac, Suivi.GRAS, o, yy + bh / 2, ok ? 0xFFFFF3D0 : GRIS); piece(g, o + k0 + p(21), yy + bh / 2, 28); texte(g, pr, Suivi.GRAS, o + k0 + p(38), yy + bh / 2, ok ? 0xFFFFE7B0 : pauvre ? REFUS : GRIS);
		}
		// donner
		int dx = x + w - dw, n = p(16), k = (dw - 2 * n - p(10)) / 2;
		boolean membre = t.rang < 3 && t.ouvert;
		panneau(g, dx, yb, dw, hb, FIN);
		texte(g, v("don"), Suivi.GRAS, dx + n, yb + p(24), TITRE);
		for (int i = 0; i < 4; i++) { int s = DONS[i]; bt(g, "don." + s, argent(s), null, dx + n + i % 2 * (k + p(10)), yb + p(44) + i / 2 * p(46), k, p(38), membre && t.bourse >= s ? 0 : 2, () -> geste("don", "x", String.valueOf(s))); }
		bt(g, "don.autre", v(t.ouvert ? "don.autre" : "don.ferme"), null, dx + n, yb + hb - p(54), dw - 2 * n, p(42), membre ? 3 : 2, () -> ouvrirGrave("don"));
		if (vue != null && !vue.lore.isEmpty()) bulle(g, vue, vuex, y + p(230), x, x + w);
	}
	private static void halo(GuiGraphicsExtractor g, int cx, int cy, int c, int a) { int s = p(230); g.blit(RenderPipelines.GUI_TEXTURED, Salle.halo(), cx - s / 2, cy - s / 2, 0F, 0F, s, s, s, s, s, s, Math.clamp(a, 0, 255) << 24 | c & 0xFFFFFF); }
	/** Ce qu'on raconte d'une relique, la souris dessus. */
	private static void bulle(GuiGraphicsExtractor g, Relique q, int cx, int y, int x0, int x1) {
		int l = 0;
		for (String s : q.lore) l = Math.max(l, large(s, Suivi.FIN));
		int w = l + p(36), h = p(20) + p(25) * q.lore.size(), x = Math.clamp(cx - w / 2, x0 + p(8), Math.max(x0 + p(8), x1 - w - p(8)));
		g.nextStratum();
		Suivi.rect(g, x, y, w, h, 0xF4060B12); cadre(g, x, y, w, h, Suivi.trait(1), 0xB0000000 | q.couleur & 0xFFFFFF);
		for (int i = 0; i < q.lore.size(); i++) centre(g, q.lore.get(i), Suivi.FIN, x + w / 2, y + p(22) + i * p(25), DOUX);
	}

	private void registre(GuiGraphicsExtractor g, Coffre c, int x, int y, int w, int h) {
		int a = p(776), xb = x + a + p(16), b = w - a - p(16), m = p(18), ia = a - 2 * m, ib = b - 2 * m;
		panneau(g, x, y, a, h, FIN);
		partie(g, v("registre.titre"), x + m, y + p(26), ia);
		if (c.registre.isEmpty()) centre(g, v("registre.vide"), Suivi.BUT, x + a / 2, y + h / 2, DOUX);
		int d = debut(g, "registre", c.registre.size(), 9, x, y + p(46), a - p(5), h - p(56));
		for (int i = 0; i < 9 && d + i < c.registre.size(); i++) {
			Ligne r = c.registre.get(d + i);
			int yy = y + p(74) + i * p(56);
			if (i > 0) filet(g, x + m, yy - p(28), ia);
			coupe(g, quand(r.le), Suivi.FIN, x + m, yy, p(204), PALE);
			coupe(g, r.quoi, Suivi.BUT, x + m + p(210), yy, p(282), CLAIR);
			String s = (r.somme < 0 ? "- " : "+ ") + argent(Math.abs(r.somme));
			if (!r.qui.isEmpty()) coupe(g, r.qui, Suivi.FIN, x + m + p(500), yy, ia - p(510) - large(s, Suivi.GRAS), DOUX);
			droite(g, s, Suivi.GRAS, x + a - m, yy, r.somme < 0 ? REFUS : VERT);
		}
		panneau(g, xb, y, b, p(400), FIN);
		partie(g, v("donateurs"), xb + m, y + p(26), ib);
		if (c.dons.isEmpty()) centre(g, v("donateurs.non"), Suivi.BUT, xb + b / 2, y + p(200), DOUX);
		int dd = debut(g, "dons", c.dons.size(), 5, xb, y + p(48), b - p(5), p(344));
		for (int i = 0; i < 5 && dd + i < c.dons.size(); i++) {
			Don q = c.dons.get(dd + i);
			int yy = y + p(48) + i * p(69), n = dd + i;
			if (i > 0) filet(g, xb + m, yy, ib);
			centre(g, String.valueOf(n + 1), Suivi.GRAS, xb + m + p(12), yy + p(34), n == 0 ? OR : n == 1 ? 0xFFD6E0EE : n == 2 ? 0xFFE7A271 : GRIS);
			tete(g, q.id, xb + m + p(38), yy + p(34) - Math.round(p(40) / 8F) * 4, 40, n == 0 ? OR : 0xFF2B3947);
			coupe(g, q.nom, Suivi.GRAS, xb + m + p(96), yy + p(34), ib - p(200), CLAIR);
			droite(g, argent(q.somme), Suivi.GRAS, xb + b - m, yy + p(34), ORCLAIR);
		}
		int ys = y + p(416), hs = h - p(416);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, v("surboss"), xb + m, ys + p(26), ib);
		ligne(g, v("aujourdhui2"), v("stat.sur", argent(c.cree), argent(c.plafond)), xb + m, ys + p(62), ib, CLAIR);
		barre(g, xb + m, ys + p(80), ib, p(10), c.cree / (double) Math.max(1, c.plafond), OR);
		texte(g, v("surboss2"), Suivi.FIN, xb + m, ys + p(116), PALE);
	}

	// ------------------------------------------------------------------ réglages

	private void reglages(GuiGraphicsExtractor g, Tete t, Regles r, int x, int y, int w, int h) {
		int a = p(640), xb = x + a + p(16), b = w - a - p(16), m = p(18), ia = a - 2 * m, ib = b - 2 * m, n = r.adj == null ? 2 : 3;
		int[] c = n == 3 ? new int[] { x + a - m - p(276), x + a - m - p(160), x + a - m - p(50) } : new int[] { x + a - m - p(170), x + a - m - p(50) };
		String[] qui = n == 3 ? new String[] { "adj", "res", "etr" } : new String[] { "res", "etr" };
		panneau(g, x, y, a, h, FIN);
		texte(g, v("quipeut"), Suivi.GRAS, x + m, y + p(30), TITRE);
		for (int k = 0; k < n; k++) {
			String q = qui[k];
			boolean peut = q.equals("adj") ? t.maire : t.gere;                       // les adjoints : le maire seul
			centre(g, v(q.equals("adj") ? "adjoints" : q.equals("res") ? "residents" : "visiteurs"), Suivi.BUT, c[k], y + p(peut ? 20 : 30), CLAIR);
			if (!peut) continue;
			String s = v(q.equals("etr") ? "toutnon" : "toutoui");
			int l = large(s, Suivi.LETTRE), cx = c[k];
			boolean la = zone("tout." + q, cx - l / 2 - p(4), y + p(32), l + p(8), p(20), () -> geste("tout", "x", q));
			centre(g, s, Suivi.LETTRE, cx, y + p(42), la ? CLAIR : SIGNE);
		}
		for (int i = 0; i < DROITS.length; i++) {
			String d = DROITS[i];
			int yy = y + p(54) + i * p(72), mil = yy + p(36);
			filet(g, x + m, yy, ia);
			vl(g, "vl_perm_" + d, x + m + p(26), mil, 48, false);
			coupe(g, v("droit." + d), Suivi.BUT, x + m + p(68), mil, c[0] - p(28) - (x + m + p(68)), CLAIR);
			for (int k = 0; k < n; k++) {
				String q = qui[k];
				boolean oui = (q.equals("adj") ? r.adj : q.equals("res") ? r.res : r.etr).contains(d), peut = q.equals("adj") ? t.maire : t.gere;
				int z = p(34), cx = c[k] - z / 2;
				boolean la = zone("droit." + q + "." + d, cx - p(8), mil - z / 2 - p(8), z + p(16), z + p(16), () -> { if (peut) geste("droit", "x", q, "d", d, "o", oui ? "0" : "1"); else Echange.clic(.6F); }) && peut;
				Suivi.rect(g, cx, mil - z / 2, z, z, oui ? 0xFF1C4A30 : 0xFF0A131E); if (la) Suivi.rect(g, cx, mil - z / 2, z, z, 0x20FFFFFF);
				cadre(g, cx, mil - z / 2, z, z, Suivi.trait(oui ? 2 : 1), oui ? VERT : la ? CLAIR : 0xFF3A4C5E);
				signe(g, oui ? "coche" : "croix", cx + z / 2, mil, 18, oui ? VERT : 0xFF5A6C7E);
			}
		}
		// le maire
		int h1 = p(410);
		Plus u = r.plus;
		boolean bientot = r.banniere > maintenant(), autre = u != null && (u.non.isEmpty() || !u.reserve.isEmpty()), pauvre = u != null && u.reserve.isEmpty() && t.bourse < u.prix;
		panneau(g, xb, y, b, h1, FIN);
		signe(g, "couronne", xb + m + p(9), y + p(29), 18, OR);
		partie(g, v("aumaire"), xb + m + p(30), y + p(30), ib - p(30));
		record Rang(String nom, String icone, String titre, String sous, int c, String bouton, boolean ok, boolean surplace, Runnable r) {}
		Rang[] l = {
			new Rang("montures", "vl_voyage_destrier", v("montures"), v(t.montures ? "montures.oui" : "montures.non"), t.montures ? VERT : DOUX, v(t.montures ? "refuser" : "accepter"), true, false, () -> geste("montures", "x", t.montures ? "0" : "1")),
			new Rang("voyage", "vl_pnj_voyage", v("voyage"), v(t.voyage ? "voyage.pose" : "voyage.non"), DOUX, v(t.voyage ? "deplacer" : "faire.poser"), true, true, () -> geste("voyage")),
			new Rang("gardien", "vl_couronne", v("gardien"), v(t.gardien ? "voyage.pose" : "voyage.non"), DOUX, v(t.gardien ? "deplacer" : "faire.poser"), true, true, () -> geste("gardien")),
			new Rang("banniere", "vl_onglet_ville_actif", v("labanniere"), r.bloque ? v("labanniere.guerre") : bientot ? v("labanniere.attend", dans(r.banniere)) : r.bprix > 0 ? pieces(r.bprix) : r.delai == 24 ? v("labanniere.jour") : v("labanniere.heures", r.delai), DOUX, v("deplacer"), !r.bloque && !bientot, true, () -> geste("banniere")),
			new Rang("fonder", "vl_onglet_ville", v(u != null && u.combien > 1 ? "autreville" : "deuxieme"), u != null && !u.reserve.isEmpty() ? v("autreville.reserve", u.reserve) : autre ? pieces(u.prix) : u != null && t.niveau >= u.niveau ? u.non : v("deuxieme.niveau", u == null ? t.nmax : u.niveau, u == null ? "?" : argent(u.prix)), autre ? DOUX : GRIS, v(u != null && !u.reserve.isEmpty() ? "reprendre" : "fonder"), autre && !pauvre, false, () -> { if (u != null && !u.reserve.isEmpty()) geste("reprendre"); else { vuePrix = u == null ? 0 : u.prix; ouvrirGrave("fonder"); } }) };
		for (int i = 0; i < 5; i++) {
			Rang z = l[i];
			int yy = y + p(54) + i * p(70), mil = yy + p(35);
			boolean ferme = !t.maire || i == 4 && !autre, loin = z.surplace && !t.ici && !ferme && z.ok;
			filet(g, xb + m, yy, ib);
			vl(g, z.icone, xb + m + p(26), mil, 48, false);
			coupe(g, z.titre, Suivi.GRAS, xb + m + p(68), mil - p(12), ib - p(200), i == 4 && ferme ? GRIS : CLAIR);
			coupe(g, i == 4 && u == null ? v("deuxieme.niveau2", t.nmax) : loin ? v("loin") : z.sous, Suivi.FIN, xb + m + p(68), mil + p(13), ib - p(200), loin ? ORANGE : z.c);
			if (ferme) signe(g, "cadenas", xb + b - m - p(60), mil, 24, GRIS); else bt(g, "maire." + z.nom, z.bouton, null, xb + b - m - p(120), mil - p(19), p(120), p(38), z.ok && !loin ? 0 : 2, z.r);
		}
		// dissoudre, ou partir
		int ys = y + h1 + p(16), hs = h - h1 - p(16);
		boolean chef = t.rang == 0;
		if (t.rang == 3) return;
		panneau(g, xb, ys, b, hs, BRIQUE);
		g.fillGradient(xb, ys, xb + b, ys + hs, 0x30A8321E, 0x10A8321E);
		signe(g, "alerte", xb + m + p(12), ys + p(32), 24, ROUGE);
		texte(g, v(chef ? "dissoudre.titre" : "quitter"), Suivi.GRAS, xb + m + p(36), ys + p(32), SAUMON);
		lignes(g, chef ? r.garde.isEmpty() ? v("dissoudre.texte") : r.garde : v("quitter.texte"), Suivi.FIN, xb + m, ys + p(68), ib - p(190), p(25), 2, DOUX);
		bt(g, chef ? "dissoudre" : "quitter", v(chef ? "dissoudre" : "quitter.bouton"), null, xb + b - m - p(160), ys + hs - p(66), p(160), p(46), chef && !r.garde.isEmpty() ? 2 : 5, () -> ouvrirGrave(chef ? "dissoudre" : "quitter"));
	}

	// ------------------------------------------------------------------ ce qui se confirme

	/** Nom le plus court, nom le plus long d'une ville. */
	private int[] noms() { return sans != null ? new int[] { sans.nmin, sans.nmax } : regles != null && regles.plus != null ? new int[] { regles.plus.nmin, regles.plus.nmax } : new int[] { 3, 20 }; }
	private static String simple(String s) { return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[\\s'’_-]", ""); }
	private long somme() { return saisie.isEmpty() ? 0 : Long.parseLong(saisie); }
	private boolean pret() {
		return switch (grave) {
			case "guerre" -> saisie.strip().length() >= 5;
			case "dissoudre" -> t != null && !simple(saisie).isEmpty() && simple(saisie).equals(simple(t.nom));
			case "fonder" -> saisie.strip().length() >= noms()[0];
			case "don" -> t != null && coffre != null && somme() >= Math.max(1, coffre.min) && somme() <= Math.min(coffre.max, t.bourse);
			case "dette" -> t != null && t.bourse >= vuePrix;
			case "baton" -> t != null && carte != null && t.bourse >= carte.apprix;
			default -> true;
		};
	}
	private void oui() {
		if (!pret()) { Echange.clic(.6F); return; }
		switch (grave) {
			case "exclure" -> geste("exclure", "x", gid);
			case "mairie" -> geste("mairie", "x", gid);
			case "rendre" -> geste("rendre", "x", gid);
			case "capituler" -> geste("capituler", "x", gid);
			case "guerre" -> geste("guerre", "x", gid, "r", saisie.strip());
			case "dissoudre" -> geste("dissoudre", "x", saisie.strip());
			case "quitter" -> geste("quitter");
			case "don" -> geste("don", "x", String.valueOf(somme()));
			case "fonder" -> geste("fonder", "x", saisie.strip(), "p", String.valueOf(vuePrix));
			case "dette" -> geste("dette", "p", String.valueOf(vuePrix));
			case "baton" -> geste("baton");
			case "aide" -> geste("aide");
			default -> annuler();
		}
	}

	private void champ(GuiGraphicsExtractor g, String titre, int x, int y, int w) {
		texte(g, titre, Suivi.FIN, x, y, DOUX);
		int h = p(46), yy = y + p(18), dedans = w - p(36);
		Suivi.rect(g, x, yy, w, h, 0xF0050A11); cadre(g, x, yy, w, h, Suivi.trait(1), BORD);
		String s = saisie;
		while (large(s, Suivi.BUT) > dedans && s.length() > 1) s = s.substring(s.offsetByCodePoints(0, 1));          // on voit toujours la fin
		int l = s.isEmpty() ? 0 : texte(g, s, Suivi.BUT, x + p(16), yy + h / 2, CLAIR);
		if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, x + p(18) + l, yy + p(12), Suivi.trait(2), h - p(24), CLAIR);
	}

	private void grave(GuiGraphicsExtractor g, int fx, int fy, int fw, int fh) {
		g.nextStratum();
		zone("voile", fx - p(4000), fy - p(4000), fw + p(8000), fh + p(8000), () -> {});              // rien ne se clique dessous
		Suivi.rect(g, fx, fy, fw, fh, 0xC0050810);
		if (grave.equals("aide")) { aide(g, fx, fy, fw, fh); return; }
		boolean doux = grave.equals("don") || grave.equals("fonder") || grave.equals("baton") || grave.equals("dette");
		List<String[]> l = new ArrayList<>();                                                            // couleur (n normal, f fin, r rouge), phrase
		String titre, bouton = "", saisir = null;
		String nom = t == null ? "" : t.nom;
		switch (grave) {
			case "exclure" -> { titre = v("g.exclure", gnom); l.add(new String[] { "n", v("g.exclure1", gnom) }); l.add(new String[] { "f", v("g.exclure2") }); bouton = v("g.exclureoui"); }
			case "mairie" -> { titre = v("g.mairie", gnom); l.add(new String[] { "n", v("g.mairie1", gnom, nom) }); l.add(new String[] { "r", v("g.mairie2") }); bouton = v("g.mairieoui"); }
			case "rendre" -> { titre = v("g.rendre"); l.add(new String[] { "n", v("g.rendre1") }); l.add(new String[] { "r", v("g.rendre2") }); bouton = v("g.rendreoui"); }
			case "quitter" -> { titre = v("g.quitter", nom); l.add(new String[] { "n", v("g.quitter1") }); l.add(new String[] { "f", v("g.quitter2") }); bouton = v("g.quitteroui"); }
			case "capituler" -> {
				boolean retirer = gid.endsWith("declaree") && front != null && front.g != null && front.g.nous;
				titre = v(retirer ? "g.retirer" : "g.capituler");
				l.add(new String[] { "n", v(retirer ? "g.retirer1" : "g.capituler1", gnom) });
				l.add(new String[] { "r", front == null ? "" : retirer ? v("g.retirer2", n("jour", Math.round(front.treve0))) : v("g.capituler2", argent((front.rbase + front.rpar * front.terres) * front.rendre / 100)) });
				bouton = v(retirer ? "g.retireroui" : "g.capituleroui");
			}
			case "guerre" -> {
				titre = v("g.guerre");
				l.add(new String[] { "n", v("g.guerre1", nom, gnom, front == null ? "" : v("heures", chiffre(front.duree))) });
				l.add(new String[] { "r", v("g.guerre2", argent(front == null ? 0 : front.rbase + front.rpar * front.terres)) });
				l.add(new String[] { "f", v("g.guerre3", argent(front == null ? 0 : front.prix)) });
				saisir = v("g.guerre4"); bouton = v("g.guerreoui", argent(front == null ? 0 : front.prix));
			}
			case "dissoudre" -> { titre = v("g.dissoudre", nom); l.add(new String[] { "n", v("g.dissoudre1", t == null ? 0 : t.terres) }); l.add(new String[] { "r", v("g.dissoudre2") }); saisir = v("g.dissoudre3"); bouton = v("dissoudre"); }
			case "fonder" -> { titre = v("g.fonder"); l.add(new String[] { "n", v("g.fonder1", noms()[0], noms()[1]) }); l.add(new String[] { "r", v("g.fonder2") }); saisir = v("g.fonder3"); bouton = v("g.fonderoui", argent(vuePrix)); }
			case "dette" -> { titre = v("g.dette"); l.add(new String[] { "n", v("g.dette1", pieces(vuePrix)) }); l.add(new String[] { "f", v("g.dette2", pieces(t == null ? 0 : t.bourse)) }); bouton = v(pret() ? "g.detteoui" : "pasassez"); }
			case "baton" -> { titre = v("g.baton"); l.add(new String[] { "n", v("g.baton1", carte == null ? "" : pieces(carte.apprix) + (carte.apress.isEmpty() ? "" : ", " + carte.apress)) }); l.add(new String[] { "f", v("g.baton2") }); bouton = v(pret() ? "g.batonoui" : "pasassez"); }
			default -> { titre = v("don"); l.add(new String[] { "f", v("g.don", pieces(t == null ? 0 : t.bourse)) }); bouton = somme() <= 0 ? v("g.donchoisis") : somme() < (coffre == null ? 0 : coffre.min) ? v("g.donmin", argent(coffre.min)) : coffre != null && somme() > coffre.max ? v("g.donmax", argent(coffre.max)) : t != null && somme() > t.bourse ? v("pasassez") : v("g.donoui", argent(somme())); }
		}
		boolean don = grave.equals("don");
		int w = p(600), h = p(don ? 330 : saisir == null ? 296 : 326 + 28 * l.size() + (l.size() > 2 ? 20 : 10)), x = fx + (fw - w) / 2, y = fy + (fh - h) / 2, m = p(28), i = w - 2 * m, mi = x + w / 2, teinte = doux ? OR : ROUGE;
		fenetre(g, x, y, w, h, teinte);
		if (!doux) g.fillGradient(x, y, x + w, y + p(120), 0x40A8321E, 0x00A8321E);
		if (don) piece(g, mi, y + p(44), 40); else signe(g, doux ? grave.equals("fonder") ? "crayon" : "coffre" : "alerte", mi, y + p(44), 34, teinte);
		centre(g, court(titre, GROS, i), GROS, mi, y + p(92), CLAIR);
		int by = y + h - p(74), bw = (i - p(14)) / 2, yy = y + p(134);
		for (String[] s : l) {
			int police = s[0].equals("n") ? Suivi.BUT : Suivi.FIN;
			centre(g, court(s[1], police, i + p(20)), police, mi, yy, s[0].equals("n") ? CLAIR : s[0].equals("r") ? REFUS : DOUX);
			yy += s[0].equals("n") ? p(32) : p(28);
		}
		if (don) {
			int sh = p(76);
			boolean trop = t != null && somme() > t.bourse;
			Suivi.rect(g, x + m, yy - p(6), i, sh, 0xD0050A11); cadre(g, x + m, yy - p(6), i, sh, Suivi.trait(trop ? 2 : 1), trop ? REFUS : BORD);
			piece(g, x + m + p(38), yy - p(6) + sh / 2, 40);
			int z = texte(g, argent(somme()), SOMME, x + m + p(72), yy - p(6) + sh / 2, trop ? REFUS : somme() == 0 ? PALE : ORCLAIR);
			if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, x + m + p(78) + z, yy + p(14), Suivi.trait(2), sh - p(40), SIGNE);
		} else if (saisir != null) champ(g, saisir, x + m, yy + p(6), i);
		String non = mot();
		if (non != null && !motBien()) centre(g, court(non, Suivi.FIN, i + p(20)), Suivi.FIN, mi, by - p(16), REFUS);
		boolean ok = pret();
		bt(g, "g.non", v("annuler"), null, x + m, by, bw, p(48), 0, this::annuler);
		bt(g, "g.oui", bouton, null, x + m + bw + p(14), by, bw, p(48), !ok ? 2 : doux ? 1 : 4, this::oui);
	}

	private void aide(GuiGraphicsExtractor g, int fx, int fy, int fw, int fh) {
		int w = p(820), x = fx + (fw - w) / 2, m = p(28), i = w - 2 * m;
		List<String> l = new ArrayList<>();
		String quoi = t == null ? "sans" : page;
		if (t != null) switch (page) {
			case "accueil" -> { l.add(v("aide.accueil1")); l.add(v("aide.accueil2")); for (Malus q : t.malus) l.add(v("aide.malus", q.niveau, q.nom, q.effets)); l.add(v("aide.accueil3")); }
			case "habitants" -> { l.add(v("aide.habitants1")); l.add(v("aide.habitants2")); l.add(v("aide.habitants3", t.parhab)); }
			case "territoire" -> { l.add(v("aide.territoire1")); l.add(v("aide.territoire2")); l.add(v("aide.territoire3")); l.add(v("aide.territoire4")); }
			case "guerre" -> { if (front != null && front.actif) { l.add(v("aide.guerre1", argent(front.prix), chiffre(front.duree))); l.add(v("aide.guerre2", front.degats[2], front.degats[1], front.degats[0], front.vieMax)); l.add(v("aide.guerre3", chiffre(front.anciennete))); l.add(v("aide.guerre4", heures(front.malus))); l.add(v("aide.guerre5", n("jour", Math.round(front.treve0)), n("jour", Math.round(front.treve)))); } }
			case "tresor" -> { l.add(v("aide.tresor1")); l.add(v("aide.tresor2")); l.add(v("aide.tresor3")); l.add(v("aide.tresor4")); }
			default -> { l.add(v("aide.reglages1")); l.add(v("aide.reglages2")); l.add(v("aide.reglages3")); l.add(v("aide.reglages4")); }
		}
		List<List<String>> q = new ArrayList<>();
		int n = 0;
		for (String s : l) { List<String> z = Suivi.couper(s, Suivi.BUT, i - p(30), 3); q.add(z); n += z.size(); }
		int h = p(190) + n * p(28) + l.size() * p(10), y = fy + (fh - h) / 2, yy = y + p(94);
		fenetre(g, x, y, w, h, VIOLET);
		signe(g, "aide", x + m + p(12), y + p(42), 24, VIOLET);
		texte(g, v("aide.titre." + quoi), GRAND, x + m + p(36), y + p(42), TITRE);
		for (List<String> z : q) { signe(g, "coche", x + m + p(9), yy, 18, VIOLET); for (String s : z) { texte(g, s, Suivi.BUT, x + m + p(30), yy, CLAIR); yy += p(28); } yy += p(10); }
		int bw = (i - p(14)) / 2, by = y + h - p(74);
		bt(g, "g.lumi", v("aide.lumi"), null, x + m, by, bw, p(48), 3, this::oui);
		bt(g, "g.non", v("fermer"), null, x + m + bw + p(14), by, bw, p(48), 0, this::annuler);
	}

	// ------------------------------------------------------------------ sans ville

	private int[] sansVille(GuiGraphicsExtractor g, int le, int he) {
		Sans s = sans;
		int w = p(1120), h = p(640), x = (le - w) / 2, y = Math.max(Math.clamp((he - h) / 2, 0, p(8)), (he - h) / 2 - p(30)), m = p(20), n = p(20);
		fenetre(g, x, y, w, h, BORD);
		decor.ville(g, x, y + p(98), w, y + h, false);
		Blason.dessiner(g, 0, x + m, y + p(14), true);
		texte(g, v("sans"), GROS, x + p(96), y + p(36), CLAIR);
		String non = grave.isEmpty() ? mot() : null;
		coupe(g, non != null ? non : v("sans2"), non != null ? Suivi.GRAS : Suivi.BUT, x + p(96), y + p(74), w - p(130), non == null ? DOUX : motBien() ? VERT : REFUS);
		signe(g, "croix", x + w - p(30), y + p(30), 18, zone("croix", x + w - p(48), y + p(12), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int cy = y + p(112), ch = h - p(112) - m, a = (w - 2 * m - p(16)) / 2, xa = x + m, xb = xa + a + p(16), i2 = a - 2 * n;
		// fonder
		panneau(g, xa, cy, a, ch, 0xFF8A6D30);
		g.fillGradient(xa, cy, xa + a, cy + p(100), 0x30E0B85C, 0x00E0B85C);
		vl(g, "vl_onglet_ville_actif", xa + n + p(24), cy + p(44), 64, false);
		texte(g, v("fonder.titre"), GRAND, xa + n + p(72), cy + p(32), TITRE);
		texte(g, v("fonder.titre2"), Suivi.FIN, xa + n + p(72), cy + p(62), DOUX);
		boolean reserve = !s.reserve.isEmpty();
		int etape = !s.quete && !reserve ? 0 : reserve ? 2 : 1;
		String[][] e = { { s.mots.get(0), s.mots.get(1) }, { s.mots.get(2), reserve ? v("etape2c", s.reserve) : v("etape2b", argent(s.prix)) }, { v("etape3"), v("etape3b", s.debut, s.offre) } };
		for (int i = 0; i < 3; i++) {
			int yy = cy + p(100) + i * p(82), r = p(38), mil = yy + p(41), c = i < etape ? VERT : i == etape ? OR : GRIS;
			filet(g, xa + n, yy, i2);
			Suivi.rect(g, xa + n, mil - r / 2, r, r, 0xFF0A131E); cadre(g, xa + n, mil - r / 2, r, r, Suivi.trait(i == etape ? 2 : 1), c);
			if (i < etape) signe(g, "coche", xa + n + r / 2, mil, 18, VERT); else centre(g, String.valueOf(i + 1), Suivi.GRAS, xa + n + r / 2, mil, c);
			coupe(g, e[i][0], Suivi.GRAS, xa + n + p(58), mil - p(13), i2 - p(58), i < etape ? DOUX : CLAIR);
			coupe(g, e[i][1], Suivi.FIN, xa + n + p(58), mil + p(14), i2 - p(58), i < etape ? PALE : DOUX);
		}
		boolean riche = s.bourse >= s.prix;
		texte(g, v("nomfixe"), Suivi.FIN, xa + n, cy + ch - p(92), PALE);
		droite(g, v("tuas", pieces(s.bourse)), Suivi.FIN, xa + a - n, cy + ch - p(92), riche || reserve ? ORCLAIR : REFUS);
		int by = cy + ch - p(70);
		if (reserve) bt(g, "reprendre", v(s.enmain ? "plante" : "reprendre2"), s.enmain ? "coche" : null, xa + n, by, i2, p(50), s.enmain ? 2 : 1, () -> geste("reprendre"));
		else bt(g, "fonder", !s.quete ? s.mots.get(0) : riche ? v("choisirnom", argent(s.prix)) : v("pasassez"), s.quete && riche ? "crayon" : "cadenas", xa + n, by, i2, p(50), s.quete && riche ? 1 : 2, () -> { vuePrix = s.prix; ouvrirGrave("fonder"); });
		// rejoindre
		panneau(g, xb, cy, a, ch, FIN);
		g.fillGradient(xb, cy, xb + a, cy + p(100), 0x304D86B4, 0x004D86B4);
		vl(g, "vl_residents", xb + n + p(24), cy + p(44), 64, false);
		texte(g, v("rejoindre"), GRAND, xb + n + p(72), cy + p(32), TITRE);
		texte(g, v("rejoindre2"), Suivi.FIN, xb + n + p(72), cy + p(62), DOUX);
		List<Invitation> inv = s.invitations.stream().filter(z -> z.fin > maintenant()).toList();
		int yi = cy + p(100), hi = p(128), d = debut(g, "invitations", inv.size(), 1, xb, yi, a - p(5), hi);
		if (inv.isEmpty()) { rang(g, xb + n, yi, i2, hi, 0xFF1F3347); signe(g, "attente", xb + a / 2, yi + p(44), 24, GRIS); centre(g, v("pasinvite"), Suivi.BUT, xb + a / 2, yi + p(82), DOUX); }
		else {
			Invitation q = inv.get(d);
			rang(g, xb + n, yi, i2, hi, OR); g.fillGradient(xb + n, yi, xb + n + i2, yi + hi, 0x40E0B85C, 0x08E0B85C);
			Blason.dessiner(g, q.id, xb + n + p(18), yi + p(16), false);
			coupe(g, q.qui.isEmpty() ? v("tinvite2", q.nom) : v("tinvite", q.qui, q.nom), Suivi.GRAS, xb + n + p(66), yi + p(25), i2 - p(80), CLAIR);
			texte(g, n("habitant", q.n) + ", " + v("pourrepondre", dans(q.fin)), Suivi.FIN, xb + n + p(66), yi + p(50), DOUX);
			int bw = (i2 - p(36) - p(12)) / 2;
			bt(g, "refuser", v("refuser"), null, xb + n + p(18), yi + hi - p(56), bw, p(40), 3, () -> geste("refuser", "x", String.valueOf(q.id)));
			bt(g, "accepter", v("accepter"), "coche", xb + n + p(18) + bw + p(12), yi + hi - p(56), bw, p(40), 1, () -> geste("accepter", "x", String.valueOf(q.id)));
		}
		int yl = yi + hi + p(28);
		partie(g, v("lesvilles"), xb + n, yl, i2);
		if (s.villes.isEmpty()) texte(g, v("lesvilles.non"), Suivi.BUT, xb + n, yl + p(44), DOUX);
		int dv = debut(g, "toutes", s.villes.size(), 4, xb, yl + p(18), a - p(5), p(208));
		for (int i = 0; i < 4 && dv + i < s.villes.size(); i++) {
			int yy = yl + p(18) + i * p(52), mil = yy + p(26);
			if (i > 0) filet(g, xb + n, yy, i2);
			Blason.dessiner(g, s.villes.get(dv + i)[0], xb + n + p(4), mil - p(20), false);
			texte(g, s.noms.get(dv + i), Suivi.BUT, xb + n + p(48), mil, CLAIR);
			droite(g, n("habitant", s.villes.get(dv + i)[1]), Suivi.FIN, xb + a - n, mil, DOUX);
		}
		return new int[] { x, y, w, h };
	}
}
