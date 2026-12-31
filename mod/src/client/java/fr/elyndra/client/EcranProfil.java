package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Le profil : le sien, ou celui d'un autre. Le serveur (ProfilMod) envoie un onglet à la fois ; une page qu'un joueur garde pour lui arrive seulement « fermée ».
 * Le personnage est le vrai joueur s'il est près d'ici, sinon un double avec sa peau et son armure.
 */
final class EcranProfil extends EcranMenu {
	private static final int L = 1280, H = 800;
	private static final int[] RARETES = { 0xFFC9D2DC, 0xFF7FDC95, 0xFF7FC0FF, 0xFFCB9CFF, 0xFFFFD27A, 0xFFFF8FA8 };
	private static final int[] GENRES = { 0xFFFF8A3D, 0xFFFFD84A, VERT }, RANGS = { 0xFF7F8B97, 0xFFE7A271, 0xFFD6E0EE, 0xFFFFD56C };
	private static final List<String> ONGLETS = List.of("perso", "quetes", "exploits", "collection", "ville", "garde", "joueurs");
	private static final String[] SIGNES = { "perso", "quete", "exploit", "collection", "ville", "garde" }, CLES = { "equipement", "quetes", "exploits", "collection", "ville" };
	private static final String[] RAYONS = { "elyndra:mt_grand_ara", "elyndra:f6_grand_chat_sorcier", "elyndra:insectes/ic_morpho_bleu", "elyndra:peche/poisson_lanterne", "elyndra:plat_steak_marabout" };
	private static final int CUISINE = 4, INSECTES = 2;

	private record Paire(String nom, String valeur) {}
	private record Piece(String nom, ItemStack objet, String modele) {}
	private record Image(String modele, String nom, String texte) {}
	private record Perso(List<Piece> pieces, List<Paire> forces, List<Paire> bonus, List<Image> sorts, List<Image> moment, String devise, String temps, String arrivee, boolean tempsCache, boolean arriveeCache, int titres, @Nullable List<String> portes) {}
	private record But(String texte, long fait, long total) {}
	private record Quete(String id, String nom, int genre, String etape, String texte, String qui, List<But> buts, boolean vue, boolean fixe, boolean rendre, boolean attente) {}
	private record Mission(String nom, long fait, long total, boolean semaine) {}
	private record Quetes(List<Quete> cours, List<Quete> finies, int chapitres, int lus, int services, @Nullable List<Mission> missions) {}
	private record Trophee(String modele, String nom, int rang, String dit, double part, String suite) {}
	private record Titre(String id, String nom, int couleur, boolean la) {}
	private record Exploits(List<Trophee> trophees, List<Paire> combat, List<Paire> chemin, List<Titre> titres) {}
	/** id vide : rien à montrer en relief (un secret, un plat, un serveur plus ancien). */
	private record Carte(String id, String nom, String modele, int rarete, boolean eu, List<Paire> lignes, String ou, String bonus, boolean la, List<String> effets, List<Paire> ingredients, int cuisson, String latin, String texte) {}
	private record Collection(int rayon, int[][] comptes, List<Carte> cartes) {}
	private record Joueur(UUID id, String nom, String peau, boolean la, String texte) {}
	private record Etape(int n, String nom, String etat, long seuil, boolean suit) {}
	private record Velika(String rang, String suivant, long points, long but, double part, long dons, long caisse, List<Etape> etapes) {}
	private record Ville(String nom, String rang, int habitants, int parcelles, String fondee, int gagnees, int perdues, List<Joueur> membres, @Nullable Velika velika) {}
	/** peau : pour une tenue, l'empreinte de la peau qu'elle lui donne ; vide : on ne peut que voir son icône. */
	private record Tenue(String id, String nom, int place, int rarete, boolean eu, boolean la, String modele, ItemStack objet, String texte, String ou, String peau) {
		boolean essayable() { return place < 3 || !peau.isEmpty(); }
	}
	private record Garde(List<String> noms, List<String> portes, List<Tenue> tenues) {}
	private record Joueurs(String cherche, int page, int pages, int ici, int tout, List<Joueur> l) {}

	private boolean moi, la, plein, cachee, ferme;
	private String nom = "", titre = "", peau = "";
	/** D'où il vient : le mot du bouton qui y ramène ; vide, pas de bouton. */
	private String retour = "";
	private UUID qui = new UUID(0, 0);
	/** Ses propres quêtes, en entier. */
	private final JournalQuetes journal = new JournalQuetes(this);
	boolean demanderFiche(String id) { return demander("fiche", "x", id); }
	private int titreC, voie, niveau, onglet, eveil;
	private double part;
	private long reste, argent;
	private @Nullable Object page;
	private final PageSucces succes = new PageSucces(this);
	private @Nullable LivingEntity corps;
	/** Ce qu'il porte vraiment (tête, dos, taille), et ce qu'on essaie sur lui avant de le porter. */
	private List<String> portes = RIEN;
	private static final List<String> RIEN = List.of("", "", "");
	private String essai = "";
	private long repose;                                                                         // l'aperçu se retire à cette heure-là, si ce clic n'était pas le début d'un double
	private net.minecraft.world.entity.player.@Nullable PlayerSkin vraie;
	private long perdue;
	private List<String> surs = RIEN;                                                            // ce que le serveur a dit en dernier
	private long jusque;
	private boolean tire;
	private double tour, tourVu, ampleur, decalage;                                            // tourné à la souris (degrés) ; sa taille et son décalage du moment
	private long vuA;
	/** L'ombre d'un objet pas encore à soi, et le coup d'œil : l'objet demandé, quand il s'est allumé (0 : pas encore), le filtre d'alors. */
	private static final long MONTE = 450, PLEIN = 2000, DESCEND = 650, CALME = 350;
	private String ombreDe = "", coup = "";
	private long ombreA, coupA, coupDemande;
	private int coupFiltre;
	private boolean ombree;
	/** Pour les essais : un instant figé du coup d'œil et du reflet ; négatif, le vrai. */
	static double essaiVrai = -1, essaiReflet = -1;

	// ce qu'on regarde, d'un message à l'autre
	private int attendu = -1, rayonAttendu = -1, filtre, defile, carte, defileCarte, defileTitre;
	private boolean finies;
	private String quete = "", tenue = "", cherche = "", devise = "";
	private boolean ecritDevise, aEnvoyer;
	private long frappe;

	EcranProfil(JsonObject d) { super("profil", d); vitrine = new Modele3D(this); lire(d); }

	// ------------------------------------------------------------------ lecture

	private static List<Paire> paires(JsonObject o, String k, int max) {
		List<Paire> l = new ArrayList<>();
		for (JsonElement x : liste(o, k, max)) { JsonArray a = x.getAsJsonArray(); l.add(new Paire(borne(a.get(0).getAsString(), 80), borne(a.get(1).getAsString(), 80))); }
		return l;
	}
	static String borne(String s, int max) { if (s.length() > max) throw new IllegalStateException("trop long"); return s.replace("§", ""); }
	static String modele(JsonObject o, String k) { String s = mot(o, k, 120); if (!s.isEmpty() && Identifier.tryParse(s) == null) throw new IllegalStateException("modele"); return s; }
	private static double part(JsonObject o, String k) { double d = o.get(k).getAsDouble(); if (!(d >= 0)) throw new IllegalStateException(k); return Math.min(1, d); }
	private static List<Image> images(JsonObject o, String k, int max) {
		List<Image> l = new ArrayList<>();
		for (JsonElement x : liste(o, k, max)) { JsonObject q = x.getAsJsonObject(); l.add(new Image(modele(q, "m"), mot(q, "n", 120), mot(q, "t", 120))); }
		return l;
	}
	/** Un objet redessiné d'après son matériau, son modèle et sa teinte. n : la case où il se porte (0 tête à 3 pieds, 4 et 5 les mains), -1 si peu importe. */
	private static Piece piece(JsonObject o, int n) {
		String i = modele(o, "i"), m = modele(o, "m");
		if (i.isEmpty()) return new Piece("", ItemStack.EMPTY, "");
		ItemStack s = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Identifier.parse(i)));
		if (s.isEmpty()) return new Piece(mot(o, "n", 120), ItemStack.EMPTY, "");
		if (!m.isEmpty()) s.set(DataComponents.ITEM_MODEL, Identifier.parse(m));
		List<Float> f = new ArrayList<>();
		List<String> t = new ArrayList<>();
		for (JsonElement x : liste(o, "f", 8)) f.add(x.getAsFloat());
		for (JsonElement x : liste(o, "t", 8)) t.add(borne(x.getAsString(), 80));
		if (!f.isEmpty() || !t.isEmpty()) s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(f, List.of(), t, List.of()));
		if (o.has("c")) s.set(DataComponents.DYED_COLOR, new DyedItemColor(nombre(o, "c", 0, 0xFFFFFF)));
		String a = modele(o, "a");
		if (!a.isEmpty() && n >= 0 && n < 4) s.set(DataComponents.EQUIPPABLE, Equippable.builder(CORPS[n]).setAsset(ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.parse(a))).build());
		return new Piece(mot(o, "n", 120), s, m.startsWith("minecraft:") || !f.isEmpty() || !t.isEmpty() ? "" : m);
	}
	private static final EquipmentSlot[] CORPS = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND };
	private static Joueur joueur(JsonObject o) { return new Joueur(UUID.fromString(mot(o, "u", 40)), mot(o, "n", 24), mot(o, "s", 90), oui(o, "la"), mot(o, "t", 60)); }

	@Override
	void lire(JsonObject d) {
		if (d.get("fiche") instanceof JsonObject x) { if (moi && page instanceof JournalQuetes.Donnees) journal.recevoirFiche(x); return; }
		boolean m = oui(d, "moi"), f = oui(d, "ferme");
		String n = mot(d, "nom", 24), ti = mot(d, "titre", 60), pe = mot(d, "s", 90), rt = mot(d, "retour", 60);
		UUID u = UUID.fromString(mot(d, "u", 40));
		int tc = nombre(d, "titrec", 0, 0xFFFFFF, 0xF3D796), v = nombre(d, "voie", 0, 4), ni = nombre(d, "niveau", 0, 9999), ev = nombre(d, "eveil", 0, 9999, 0), o = ONGLETS.indexOf(mot(d, "onglet", 20));
		if (o < 0) throw new IllegalStateException("onglet");
		double pa = part(d, "part");
		long re = somme(d, "reste"), ar = d.has("argent") ? somme(d, "argent") : -1;
		Object p = f ? null : lirePage(o, d.getAsJsonObject("p"));
		boolean autre = !u.equals(qui), change = autre || o != onglet || p instanceof Collection c && page instanceof Collection a && c.rayon != a.rayon || f != ferme;
		moi = m; ferme = f; nom = n; titre = ti; peau = pe; retour = rt; qui = u; titreC = 0xFF000000 | tc; voie = v; niveau = ni; eveil = ev; onglet = o; part = pa; reste = re; argent = ar; la = oui(d, "la"); plein = oui(d, "max"); cachee = oui(d, "cachee");
		page = p; attendu = -1; rayonAttendu = -1;
		if (autre) { corps = null; portes = surs = RIEN; essai = ""; tour = 0; }
		List<String> avant = portes;
		if (p instanceof Garde x) portes = List.copyOf(x.portes.subList(0, 3));
		else if (p instanceof Perso x && x.portes != null) portes = x.portes;
		if (p instanceof Garde || p instanceof Perso) { if (portes != avant || p instanceof Garde) surs = portes; else portes = surs; jusque = 0; }
		if (!(p instanceof Garde)) { essai = ""; coup = ""; }
		if (change) { defile = 0; carte = -1; defileCarte = 0; defileTitre = 0; ecritDevise = false; if (autre) { succes.oublier(); quete = ""; tenue = ""; finies = false; filtre = 0; } }
		if (p instanceof JournalQuetes.Donnees x) journal.recevoir(x);
		if (p instanceof Perso x && !vrai()) habiller(x);
		if (p instanceof Joueurs x && !aEnvoyer) cherche = x.cherche;
		if (p instanceof Collection x && (carte < 0 || carte >= x.cartes.size())) { carte = 0; for (int i = x.cartes.size() - 1; i >= 0; i--) if (x.cartes.get(i).la || x.cartes.get(i).eu && !x.cartes.get(carte).la) carte = i; }
	}

	private static Object lirePage(int o, JsonObject p) {
		switch (o) {
			case 0 -> {
				List<Piece> l = new ArrayList<>();
				for (JsonElement x : liste(p, "pieces", 6)) l.add(piece(x.getAsJsonObject(), l.size()));
				while (l.size() < 6) l.add(new Piece("", ItemStack.EMPTY, ""));
				return new Perso(l, paires(p, "forces", 12), paires(p, "bonus", 12), images(p, "sorts", 8), images(p, "moment", 6), mot(p, "devise", 200), mot(p, "temps", 40), mot(p, "arrivee", 40), oui(p, "temps_cache"), oui(p, "arrivee_cache"), nombre(p, "titres", 0, 999, 0), portes(p));
			}
			case 1 -> {
				if (JournalQuetes.la(p)) return JournalQuetes.lire(p);
				List<Mission> m = null;
				if (p.has("missions")) { m = new ArrayList<>(); for (JsonElement x : liste(p, "missions", 8)) { JsonObject q = x.getAsJsonObject(); m.add(new Mission(mot(q, "n", 120), somme(q, "v"), Math.max(1, somme(q, "m")), oui(q, "sem"))); } }
				return new Quetes(quetes(p, "cours"), quetes(p, "finies"), nombre(p, "chapitres", 0, 9999), nombre(p, "lus", 0, 9999), nombre(p, "services", 0, 9999), m);
			}
			case 2 -> {
				if (p.has("succes")) return PageSucces.lire(p);                       // un serveur d'avant garde l'ancienne page
				List<Trophee> t = new ArrayList<>();
				for (JsonElement x : liste(p, "trophees", 4)) { JsonObject q = x.getAsJsonObject(); t.add(new Trophee(modele(q, "m"), mot(q, "n", 60), nombre(q, "r", 0, 3), mot(q, "dit", 80), part(q, "part"), mot(q, "suite", 60))); }
				List<Titre> l = new ArrayList<>();
				for (JsonElement x : liste(p, "titres", 200)) { JsonObject q = x.getAsJsonObject(); l.add(new Titre(mot(q, "id", 60), mot(q, "n", 80), 0xFF000000 | nombre(q, "c", 0, 0xFFFFFF), oui(q, "la"))); }
				return new Exploits(t, paires(p, "combat", 6), paires(p, "chemin", 6), l);
			}
			case 3 -> {
				JsonArray a = liste(p, "comptes", 5);
				int[][] c = new int[5][2];
				for (int i = 0; i < 5; i++) for (int k = 0; k < 2; k++) c[i][k] = Math.clamp(a.get(i).getAsJsonArray().get(k).getAsInt(), 0, 9999);
				List<Carte> l = new ArrayList<>();
				for (JsonElement x : liste(p, "cartes", 1000)) {
					JsonObject q = x.getAsJsonObject();
					List<String> e = new ArrayList<>();
					for (JsonElement y : liste(q, "effets", 12)) e.add(borne(y.getAsString(), 80));
					l.add(new Carte(mot(q, "id", 80), mot(q, "n", 80), modele(q, "m"), nombre(q, "r", 0, 5, -1), oui(q, "eu"), paires(q, "l", 4), mot(q, "ou", 300), mot(q, "bonus", 160), oui(q, "la"), e, paires(q, "ing", 8), nombre(q, "cuisson", 0, 9999, 0), mot(q, "latin", 80), mot(q, "texte", 300)));
				}
				return new Collection(nombre(p, "rayon", 0, 4), c, l);
			}
			case 4 -> {
				Velika v = null;
				if (p.has("velika")) {
					JsonObject q = p.getAsJsonObject("velika");
					List<Etape> l = new ArrayList<>();
					for (JsonElement x : liste(q, "l", 5)) { JsonObject z = x.getAsJsonObject(); l.add(new Etape(nombre(z, "i", 1, 999), mot(z, "n", 80), mot(z, "e", 20), somme(z, "s"), oui(z, "suit"))); }
					v = new Velika(mot(q, "rang", 60), mot(q, "suivant", 60), q.has("points") ? somme(q, "points") : 0, q.has("but") ? somme(q, "but") : 0, q.has("part") ? part(q, "part") : 0, somme(q, "dons"), somme(q, "caisse"), l);
				}
				if (!p.has("ville")) return new Ville("", "", 0, 0, "", 0, 0, List.of(), v);
				JsonObject q = p.getAsJsonObject("ville");
				List<Joueur> l = new ArrayList<>();
				for (JsonElement x : liste(q, "l", 200)) l.add(joueur(x.getAsJsonObject()));
				return new Ville(mot(q, "n", 60), mot(q, "rang", 40), nombre(q, "hab", 0, 99999), nombre(q, "parc", 0, 999999), mot(q, "fondee", 40), nombre(q, "gagne", 0, 99999), nombre(q, "perdu", 0, 99999), l, v);
			}
			case 5 -> {
				List<String> a = new ArrayList<>(), b = new ArrayList<>();
				for (JsonElement x : liste(p, "places", 4)) { a.add(mot(x.getAsJsonObject(), "n", 30)); b.add(mot(x.getAsJsonObject(), "id", 80)); }
				if (a.size() != 4) throw new IllegalStateException("places");
				List<Tenue> l = new ArrayList<>();
				for (JsonElement x : liste(p, "l", 1000)) {
					JsonObject q = x.getAsJsonObject();
					Piece z = piece(q, -1);
					l.add(new Tenue(mot(q, "id", 80), mot(q, "n", 80), nombre(q, "p", 0, 3), nombre(q, "r", 0, 5), oui(q, "eu"), oui(q, "la"), modele(q, "m"), z.objet, mot(q, "texte", 400), mot(q, "ou", 300), empreinte(q)));
				}
				return new Garde(a, b, l);
			}
			default -> {
				List<Joueur> l = new ArrayList<>();
				for (JsonElement x : liste(p, "l", 24)) l.add(joueur(x.getAsJsonObject()));
				return new Joueurs(mot(p, "q", 16), nombre(p, "page", 0, 99999), nombre(p, "pages", 1, 99999), nombre(p, "ici", 0, 99999), nombre(p, "tout", 0, 9999999), l);
			}
		}
	}
	private static String empreinte(JsonObject o) { String s = mot(o, "s", 90); if (!s.isEmpty() && !Peaux.bonne(s)) throw new IllegalStateException("peau"); return s; }
	/** Les cosmétiques portés : tête, dos, taille. Nul : un serveur plus ancien ne le dit pas. */
	private static @Nullable List<String> portes(JsonObject p) {
		if (!p.has("porte")) return null;
		List<String> l = new ArrayList<>();
		for (JsonElement x : liste(p, "porte", 3)) l.add(borne(x.getAsString(), 80));
		if (l.size() != 3) throw new IllegalStateException("porte");
		return l;
	}
	private static List<Quete> quetes(JsonObject p, String k) {
		List<Quete> l = new ArrayList<>();
		for (JsonElement x : liste(p, k, 400)) {
			JsonObject q = x.getAsJsonObject();
			List<But> b = new ArrayList<>();
			for (JsonElement y : liste(q, "buts", 12)) { JsonArray a = y.getAsJsonArray(); b.add(new But(borne(a.get(0).getAsString(), 240), a.get(1).getAsLong(), a.get(2).getAsLong())); }
			l.add(new Quete(mot(q, "id", 80), mot(q, "n", 120), nombre(q, "g", 0, 2), mot(q, "etape", 300), mot(q, "texte", 600), mot(q, "qui", 80), b, oui(q, "vue"), oui(q, "fixe"), oui(q, "rendre"), oui(q, "attente")));
		}
		return l;
	}

	// ------------------------------------------------------------------ le personnage

	/** Le vrai joueur est-il là, près de nous ? */
	private boolean vrai() {
		if (minecraft == null || minecraft.level == null) return false;
		return moi || minecraft.level.getPlayerByUUID(qui) != null;
	}
	private @Nullable LivingEntity personne() {
		if (moi) return minecraft.player;
		Player p = minecraft.level == null ? null : minecraft.level.getPlayerByUUID(qui);
		if (p != null && !p.isSpectator()) return p;
		if (corps == null && minecraft.level != null) corps = new Peaux.Double(minecraft.level, qui, nom, peau);
		return corps;
	}
	/** Il change de peau : le temps que la nouvelle arrive, le jeu montre celle de base. On garde la précédente jusque-là. */
	private net.minecraft.world.entity.player.PlayerSkin tenir(net.minecraft.world.entity.player.PlayerSkin s) {
		if (!s.body().texturePath().getPath().startsWith("textures/entity/player/")) { vraie = s; perdue = 0; return s; }
		if (vraie == null) return s;
		if (perdue == 0) perdue = Echange.maintenant();
		return Echange.maintenant() - perdue < 5000 ? vraie : s;
	}
	private void habiller(Perso p) {
		corps = null;
		LivingEntity x = personne();
		if (x instanceof Peaux.Double) for (int i = 0; i < 6; i++) x.setItemSlot(CORPS[i], p.pieces.get(i).objet.copy());
	}
	@Override protected void init() { super.init(); if (page instanceof Perso p && !vrai()) habiller(p); }

	/**
	 * Il regarde vers la souris, sans se tordre le cou, et porte ses cosmétiques. Dessiné dans tout le cadre (x0, y0, w, h) : des ailes passent derrière ce qui est posé
	 * dessus, rien n'en sort. Trop large ou trop haut : il recule un peu, et s'écarte des cases de gauche. milieu : sa place habituelle. On le tourne en le tirant avec la souris.
	 */
	private void personnage(GuiGraphicsExtractor g, int x0, int y0, int w, int h, int milieu, double taille, @Nullable Tenue vu) {
		LivingEntity x = personne();
		if (x == null || !(minecraft.getEntityRenderDispatcher().getRenderer(x).createRenderState(x, 1) instanceof AvatarRenderState s)) return;
		zone("corps", milieu - p(90), y0 + p(20), p(180), h - p(40), () -> tire = true);
		s.shadowPieces.clear();
		s.outlineColor = 0;
		s.nameTag = null;
		if (moi) s.skin = tenir(s.skin);
		if (jusque != 0 && Echange.maintenant() > jusque) { portes = surs; jusque = 0; }             // il n'a rien répondu : rien n'a changé
		List<String> l = new ArrayList<>(portes);
		if (vu != null && vu.place < 3) l.set(vu.place, vu.id);
		boolean ombre = vu != null && !vu.eu;
		if (vu != null && vu.place == 3) {                                                    // une tenue : sa vraie peau, sans l'armure qui la cacherait ; une ombre le temps qu'elle arrive
			net.minecraft.world.entity.player.PlayerSkin sienne = Peaux.image(vu.peau);
			s.skin = sienne != null ? sienne : Peaux.ombre(vu.peau.startsWith("~"));
			s.chestEquipment = s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
		}
		AvatarRenderState seul = ombre && minecraft.getEntityRenderDispatcher().getRenderer(x).createRenderState(x, 1) instanceof AvatarRenderState z ? z : null;
		s.boundingBoxWidth /= s.scale; s.boundingBoxHeight /= s.scale; s.scale = 1;
		if (seul != null) {
			seul.boundingBoxWidth = s.boundingBoxWidth; seul.boundingBoxHeight = s.boundingBoxHeight; seul.scale = 1; seul.skin = s.skin; seul.ageInTicks = s.ageInTicks;
			if (vu.place == 3) Habits.denuder(seul); else if (!Habits.seul(seul, x, vu.place, vu.id)) seul = null;
		}
		ombree = seul != null;
		if (seul == null) ombreDe = "";
		Habits.Place q = Habits.vetir(s, x, l.get(0), l.get(1), l.get(2));

		double t = Math.min(p(taille), Math.min((w - p(46)) / (2.0 * q.demi()), (h - p(20)) / (q.haut() + .1)));
		double dx = Math.clamp(milieu - x0, p(40) + q.demi() * t - .5, w - p(6) - q.demi() * t + .5) - w / 2.0, angle = tour + (vu != null && vu.place == 1 && !vu.id.startsWith("ailes_") ? 150 : 0);
		long ici = Echange.maintenant();
		double k = vuA == 0 || ici - vuA > 1000 ? 1 : 1 - Math.exp(-(ici - vuA) / 70.0);
		vuA = ici;
		ampleur += (t / p(1000) - ampleur) * k; decalage += (dx / p(1000) - decalage) * k; tourVu += (angle - tourVu) * k;
		t = ampleur * p(1000); dx = decalage * p(1000);

		float e = Polices.echelle();
		double cx = x0 + w / 2.0 + dx, cy = y0 + h / 2.0;
		float yaw = mx < -1e5 ? -.54F : (float) Math.atan(Math.clamp((cx - mx) / e, -40, 40) / 40), pitch = mx < -1e5 ? .15F : (float) Math.atan(Math.clamp((cy - my) / e, -14, 16) / 40);
		Quaternionf tourne = new Quaternionf().rotateZ((float) Math.PI), penche = new Quaternionf().rotateX(pitch * 20 * (float) (Math.PI / 180));
		tourne.mul(penche);
		s.bodyRot = 180 + yaw * 20 + (float) tourVu;
		s.yRot = yaw * 20;
		s.xRot = s.hasPose(Pose.FALL_FLYING) ? 0 : -pitch * 20;
		int a = Math.round(x0 / e), b = Math.round(y0 / e), c = Math.round((x0 + w) / e), d = Math.round((y0 + h) / e);
		g.pose().pushMatrix();
		g.pose().scale(e);
		Vector3f decale = new Vector3f((float) (dx / t), (Math.max(q.haut(), s.boundingBoxHeight) + (q.haut() > 2 ? 0 : -.09F)) / 2 + .04F, 0);
		if (seul == null) g.entity(s, (float) (t / e), decale, tourne, penche, a, b, c, d);
		else {
			Habits.accorder(s, seul);
			seul.bodyRot = s.bodyRot; seul.yRot = s.yRot; seul.xRot = s.xRot;
			if (!vu.id.equals(ombreDe)) { ombreDe = vu.id; ombreA = ici; }
			double pieds = h / 2.0 + decale.y * t, haut = vu.place == 2 ? 1.35 : vu.place == 3 ? 1.5 : Math.max(1.9, q.haut()), bas = vu.place == 0 ? 1.35 : vu.place == 1 ? .25 : vu.place == 2 ? .3 : 0;
			Ombre.poser(g, s, seul, vu.place == 3, new Ombre.Moment(RARETES[vu.rarete] & 0xFFFFFF, essaiVrai >= 0 ? essaiVrai : allumer(vu, ici), essaiReflet >= 0 ? essaiReflet : Ombre.reflet(ici - ombreA), Ombre.souffle(ici - ombreA), Ombre.fixe(),
				(pieds - haut * t) / h, (pieds - bas * t) / h, p(1000) / 1000.0), (float) (t / e), decale, tourne, penche, a, b, c, d);
		}
		g.pose().popMatrix();
		g.nextStratum();
	}
	// ---- « Entrevoir »

	/** Où en est le coup d'œil : 0 l'ombre, 1 les vraies couleurs. Il commence, et compte, quand l'objet est vraiment à l'écran. */
	private double allumer(Tenue t, long ici) {
		if (!t.id.equals(coup)) return 0;
		if (coupA == 0) {
			if (t.place == 3 && Peaux.image(t.peau) == null) return 0;
			coupA = ici;
			CoupDoeil.noter(qui, t.id);
			minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.15F, .7F));
		}
		return vrai(ici - coupA);
	}
	private static double vrai(long t) {
		double a = t < MONTE ? t / (double) MONTE : t < MONTE + PLEIN ? 1 : Math.max(0, 1 - (t - MONTE - PLEIN) / (double) DESCEND);
		return a * a * (3 - 2 * a);
	}
	/** Fini, ou interrompu : un autre objet, un autre filtre, l'aperçu retiré, l'objet enfin à soi. Rien ne vient au bout de quatre secondes : oublié, et pas compté. */
	private void veiller(@Nullable Tenue vu) {
		if (coup.isEmpty()) return;
		long ici = Echange.maintenant();
		if (vu == null || !vu.id.equals(coup) || vu.eu || filtre != coupFiltre || (coupA == 0 ? ici - coupDemande > 4000 : ici - coupA > MONTE + PLEIN + DESCEND)) coup = "";
	}
	private boolean peutEntrevoir(Tenue t) {
		if (!moi || t.eu || !CoupDoeil.reste(qui, t.id)) return false;
		return t.place == 3 ? !t.peau.isEmpty() : Habits.montrable(t.id, t.place) && (ombree || !t.id.equals(essai));
	}
	private void entrevoir(Tenue t) {
		long ici = Echange.maintenant();
		if (!coup.isEmpty() || !peutEntrevoir(t) || t.id.equals(ombreDe) && t.id.equals(essai) && ici - ombreA < CALME) return;      // pas le second coup du clic qui l'a choisi
		repose = 0; essai = t.id; tenue = t.id; coup = t.id; coupA = 0; coupDemande = ici; coupFiltre = filtre;
	}
	/** Pour les essais : { ombre montrée, vraies couleurs (0 à 1) }. */
	double[] essaiOmbre() { return new double[] { ombree ? 1 : 0, coup.isEmpty() || coupA == 0 ? 0 : vrai(Echange.maintenant() - coupA) }; }
	@Override public void removed() { super.removed(); coup = ""; Ombre.liberer(); Dessins.rendre(); }

	@Override
	public boolean mouseDragged(MouseButtonEvent ev, double dx, double dy) {
		if (!tire) return super.mouseDragged(ev, dx, dy);
		double n = dx * Polices.echelle() * 540 / Math.max(1, p(420));
		tour -= n; tourVu -= n;
		return true;
	}
	@Override public boolean mouseReleased(MouseButtonEvent ev) { tire = false; return super.mouseReleased(ev); }

	// ------------------------------------------------------------------ gestes

	private void aller(int o) {
		if (o == onglet && attendu < 0 && !(o == 6)) return;
		if (demander("onglet", "x", ONGLETS.get(o))) { attendu = o; coup = ""; ecritDevise = false; Echange.clic(1.1F); if (o == 6) cherche = ""; }
	}
	private void rayon(int r) { if (page instanceof Collection c && c.rayon != r && demander("onglet", "x", "collection", "r", String.valueOf(r))) { rayonAttendu = r; Echange.clic(1.1F); } }
	private void revenir() { if (demander("retour")) Echange.clic(1.1F); }
	private void voir(Joueur j) { if (demander("voir", "x", j.nom)) Echange.clic(1.2F); }
	private void cacher() { if (demander("cacher", "x", CLES[onglet], "v", cachee ? "0" : "1")) Echange.clic(1.1F); }
	private void info(String k, boolean cache) { if (demander("info", "x", k, "v", cache ? "0" : "1")) Echange.clic(1.1F); }
	private void suivre(Quete q) { if (q.fixe || q.attente || q.id.isEmpty()) { Echange.clic(.6F); return; } if (demander("quete", "x", q.id)) Echange.clic(1.2F); }
	private void prendre(Titre t) { if (!moi || t.id.isEmpty() || t.la) return; if (demander("titre", "x", t.id)) Echange.clic(1.2F); }
	/** Un clic l'essaie sur le personnage ; un second le repose, et il revient à ce qu'il porte vraiment. */
	private void choisir(Tenue t) {
		if (t.id.equals(tenue) && !essai.isEmpty()) { repose = Echange.maintenant() + 320; Echange.clic(1F); return; }
		repose = 0;
		essai = t.essayable() ? t.id : "";
		if (t.id.equals(tenue) && essai.isEmpty()) return;
		tenue = t.id; taire(); Echange.clic(1.1F);
	}
	/** Un clic à côté : l'aperçu se retire. */
	@Override boolean ailleurs() { if (page instanceof Garde && !essai.isEmpty()) { essai = ""; repose = 0; Echange.clic(1F); } return true; }
	private void porter(Tenue t) {
		repose = 0;
		if (!moi || !t.eu) { Echange.clic(.6F); return; }
		if (!repos(t.id) && demander("porter", "x", t.id, "v", t.la ? "0" : "1")) {
			agi(t.id);
			Echange.clic(1.2F);
			if (t.place < 3) { List<String> l = new ArrayList<>(portes); l.set(t.place, t.la ? "" : t.id); portes = l; jusque = Echange.maintenant() + 1500; }
			if (t.la) essai = ""; else if (t.place == 3 && t.essayable()) essai = t.id;                       // tout de suite ; la réponse du serveur fait foi
		}
	}
	private void ecrire() { if (page instanceof Perso p) { ecritDevise = !ecritDevise; devise = p.devise; Echange.clic(1.1F); } }
	private void finirDevise() { if (demander("devise", "x", devise.strip())) { ecritDevise = false; Echange.clic(1.2F); } }
	private void tourner(int n) { if (page instanceof Joueurs j && j.page + n >= 0 && j.page + n < j.pages && demander("chercher", "x", cherche, "p", String.valueOf(j.page + n))) Echange.clic(1.1F); }

	@Override protected boolean ecrit() { return ecritDevise || onglet == 6 || page instanceof JournalQuetes.Donnees && journal.ecrit(); }
	@Override
	public boolean charTyped(CharacterEvent c) {
		if (!c.isAllowedChatCharacter()) return true;
		String s = c.codepointAsString();
		if (ecritDevise) { if (devise.length() + s.length() <= 120) devise += s; }
		else if (page instanceof JournalQuetes.Donnees) journal.ecrire(s);
		else if (onglet == 6 && cherche.length() < 16 && s.matches("[A-Za-z0-9_.]")) { cherche += s; aEnvoyer = true; frappe = Echange.maintenant(); }
		return true;
	}
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		boolean entree = c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER;
		if (ecritDevise) {
			if (c == GLFW.GLFW_KEY_ESCAPE) ecritDevise = false;
			else if (entree) finirDevise();
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !devise.isEmpty()) devise = devise.substring(0, devise.offsetByCodePoints(devise.length(), -1));
			return true;
		}
		if (onglet == 6) {
			if (c == GLFW.GLFW_KEY_BACKSPACE && !cherche.isEmpty()) { cherche = cherche.substring(0, cherche.length() - 1); aEnvoyer = true; frappe = Echange.maintenant(); return true; }
			if (entree && page instanceof Joueurs j && !aEnvoyer && !j.l.isEmpty() && !cherche.isEmpty()) { voir(j.l.get(0)); return true; }
			if (c == GLFW.GLFW_KEY_PAGE_DOWN || c == GLFW.GLFW_KEY_PAGE_UP) { tourner(c == GLFW.GLFW_KEY_PAGE_DOWN ? 1 : -1); return true; }
		}
		if (page instanceof JournalQuetes.Donnees && journal.touche(c == GLFW.GLFW_KEY_ESCAPE, c == GLFW.GLFW_KEY_BACKSPACE, c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0)) return true;
		int pas = c == GLFW.GLFW_KEY_TAB ? k.hasShiftDown() ? -1 : 1 : onglet == 6 ? 0 : c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : 0;
		if (pas != 0) { aller(Math.floorMod((onglet == 6 ? pas > 0 ? -1 : 0 : onglet) + pas, 6)); return true; }
		int v = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (v != 0 && page instanceof Quetes q) { List<Quete> l = finies ? q.finies : q.cours; if (!l.isEmpty()) { int i = Math.clamp(l.indexOf(choisie(q)) + v, 0, l.size() - 1); choisir(l.get(i), i); defile = Math.clamp(defile, i - 5, i); } return true; }
		return super.keyPressed(k);
	}
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		rompre();
		if (v == 0 || page instanceof Collection && vitrine.molette(v)) return true;
		int n = v > 0 ? -1 : 1;
		if (page instanceof JournalQuetes.Donnees) journal.molette(v, mx);
		else if (page instanceof Joueurs) tourner(n);
		else if (page instanceof Exploits) defileTitre += n;
		else if (page instanceof PageSucces.Page) succes.defiler(n);
		else if (page instanceof Collection || page instanceof Garde) defileCarte += n;
		else defile += n;                                                                       // borné au dessin
		return true;
	}

	private static String cle(Quete q) { return q.id.isEmpty() ? q.nom : q.id; }
	private @Nullable Quete choisie(Quetes q) { List<Quete> l = finies ? q.finies : q.cours; for (Quete x : l) if (cle(x).equals(quete)) return x; return l.isEmpty() ? null : l.get(0); }
	private void choisir(Quete q, int i) { if (!cle(q).equals(quete)) { quete = cle(q); taire(); Echange.clic(1.1F); } }

	// ------------------------------------------------------------------ dessin

	static int lignes(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int pas, int max, int c) { if (!s.isEmpty()) for (String q : Suivi.couper(s, police, w, max)) { texte(g, q, police, x, milieu, c); milieu += pas; } return milieu; }
	static String court(String s, int police, int w) { return s.isEmpty() ? s : Suivi.couper(s, police, w, 1).get(0); }
	/** Un nom en grand, ou en plus petit s'il ne tient pas. */
	static void titre(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int c) { if (large(s, police) <= w) texte(g, s, police, x, milieu, c); else coupe(g, s, Suivi.GRAS, x, milieu, w, c); }
	private static void ligne(GuiGraphicsExtractor g, String a, String b, int x, int y, int w, int c) { int l = large(b, Suivi.GRAS); texte(g, court(a, Suivi.FIN, w - l - p(10)), Suivi.FIN, x, y, DOUX); droite(g, b, Suivi.GRAS, x + w, y, c); }
	static void objet(GuiGraphicsExtractor g, String m, int cx, int cy, int t) { if (!m.isEmpty()) Dessins.objet(g, m, cx, cy, t, false); }
	/** Une petite bulle avec un nom, au-dessus du reste. */
	private @Nullable String bulle;
	void bulle(String s) { bulle = s; }
	private void bulle(GuiGraphicsExtractor g, int le) {
		if (bulle == null) return;
		g.nextStratum();
		int w = large(bulle, Suivi.FIN) + p(24), h = p(32), x = Math.min((int) mx + p(16), le - w - p(6)), y = (int) my - h - p(6);
		Suivi.rect(g, x, y, w, h, 0xFA060B12); cadre(g, x, y, w, h, Suivi.trait(1), BORD);
		texte(g, bulle, Suivi.FIN, x + p(12), y + h / 2, CLAIR);
	}
	/** La barre d'un défilement : où on en est. */
	private static void ascenseur(GuiGraphicsExtractor g, int x, int y, int h, int de, int vus, int tout) {
		if (tout <= vus) return;
		Suivi.rect(g, x, y, p(4), h, 0x60060B12);
		int t = Math.max(p(24), h * vus / tout);
		Suivi.rect(g, x, y + (h - t) * de / Math.max(1, tout - vus), p(4), t, BORD);
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		if (aEnvoyer && Echange.maintenant() - frappe > 260 && onglet == 6 && demander("chercher", "x", cherche, "p", "0")) aEnvoyer = false;
		bulle = null;
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(Math.clamp((he - h) / 2, 1, p(8)), (he - h) / 2 - p(24)), m = p(20), v = VOIES[voie], montre = attendu >= 0 ? attendu : onglet;
		fenetre(g, x, y, w, h, v);
		embleme(g, voie, x + m, y + p(14), p(76));
		int l = texte(g, nom, GROS, x + p(112), y + p(35), CLAIR);
		if (!titre.isEmpty()) coupe(g, titre, Suivi.GRAS, x + p(112) + l + p(16), y + p(38), p(620) - l, titreC);
		l = texte(g, voie == 0 ? tr("profil.sansvoie", niveau) : Tera.voie(voie, niveau), Suivi.BUT, x + p(112), y + p(74), v);
		barre(g, x + p(112) + l + p(20), y + p(70), p(220), p(10), part, eveil > 0 ? OR : v);
		texte(g, plein ? tr("profil.max") : eveil > 0 ? tr("profil.eveil", eveil, Tera.argent(reste)) : tr("profil.reste", Tera.argent(reste), niveau + 1), Suivi.LETTRE, x + p(112) + l + p(254), y + p(75), PALE);
		signe(g, "croix", x + w - p(30), y + p(30), 18, zone("croix", x + w - p(48), y + p(12), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int bw = p(200);
		bouton(g, tr("profil.autres"), "loupe", x + w - p(62) - bw, y + p(16), bw, p(36), montre == 6 ? 1 : 0, zone("autres", x + w - p(62) - bw, y + p(16), bw, p(36), () -> aller(6)));
		if (argent >= 0) { String s = tr("profil.pieces", Tera.argent(argent)); int n = large(s, Suivi.GRAS); texte(g, s, Suivi.GRAS, x + w - m - n, y + p(76), ORCLAIR); Tera.piece(g, x + w - m - n - p(20), y + p(76), 24); }
		int oy = y + p(104), oh = p(50), ow = (w - 2 * m) / 6;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 6; i++) {
			int n = i, ox = x + m + i * ow;
			boolean ici = montre == i, sur = zone("onglet." + ONGLETS.get(i), ox, oy, ow, oh, () -> aller(n));
			String s = tr("profil.onglet." + ONGLETS.get(i));
			int tl = large(s, ici ? Suivi.GRAS : Suivi.BUT), a = ox + (ow - tl - p(34)) / 2;
			if (ici) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			else if (sur) g.fillGradient(ox, oy, ox + ow, oy + oh, 0x00FFFFFF, 0x14FFFFFF);
			signe(g, SIGNES[i], a + p(12), oy + oh / 2, 24, ici ? ORCLAIR : SIGNE);
			texte(g, s, ici ? Suivi.GRAS : Suivi.BUT, a + p(34), oy + oh / 2, ici || sur ? CLAIR : DOUX);
		}
		int cx = x + m, cy = oy + oh + p(18), cw = w - 2 * m, ch = p(566), by = y + h - p(26);
		switch (page) {
			case Perso q -> perso(g, q, cx, cy, cw, ch);
			case Quetes q -> quetes(g, q, cx, cy, cw, ch);
			case JournalQuetes.Donnees q -> journal.dessiner(g, cx, cy, cw, ch);
			case Exploits q -> exploits(g, q, cx, cy, cw, ch);
			case PageSucces.Page q -> succes.dessiner(g, q, moi, nom, cx, cy, cw, ch);
			case Collection q -> collection(g, q, cx, cy, cw, ch);
			case Ville q -> ville(g, q, cx, cy, cw, ch);
			case Garde q -> garde(g, q, cx, cy, cw, ch);
			case Joueurs q -> joueurs(g, q, cx, cy, cw, ch);
			case null, default -> {
				panneau(g, cx, cy, cw, ch, FIN);
				signe(g, "cadenas", cx + cw / 2, cy + ch / 2 - p(40), 34, SIGNE);
				centre(g, tr("profil.privee", nom), Suivi.GRAS, cx + cw / 2, cy + ch / 2 + p(8), CLAIR);
				centre(g, tr("profil.privee2"), Suivi.FIN, cx + cw / 2, cy + ch / 2 + p(38), DOUX);
			}
		}
		int libre = x + w - m;
		if (!retour.isEmpty()) {
			int rl = Math.min(p(340), large(retour, Suivi.GRAS) + p(66)), rx = libre - rl;
			bouton(g, court(retour, Suivi.GRAS, rl - p(50)), "sac", rx, by - p(18), rl, p(36), 0, zone("retour", rx, by - p(18), rl, p(36), this::revenir));
			libre = rx - p(16);
		}
		String non = mot();
		if (non != null) droite(g, court(non, Suivi.FIN, p(retour.isEmpty() ? 640 : 420)), Suivi.FIN, libre, by, motBien() ? VERT : REFUS);
		if (moi && onglet < 5) {
			String a = tr(cachee ? "profil.toiseul" : "profil.toutlemonde"), b = tr(cachee ? "profil.montrer" : "profil.cacher");
			int la = large(a, Suivi.FIN), lb = large(b, Suivi.FIN);
			boolean sur = zone("cacher", x + m, by - p(16), p(34) + la + p(16) + lb, p(32), this::cacher);
			signe(g, cachee ? "cache" : "oeil", x + m + p(12), by, 24, cachee ? GRIS : VERT);
			texte(g, a, Suivi.FIN, x + m + p(34), by, cachee ? DOUX : CLAIR);
			texte(g, b, Suivi.FIN, x + m + p(34) + la + p(16), by, sur ? CLAIR : SIGNE);
		} else if (onglet >= 5) texte(g, tr(onglet == 5 ? "profil.allure" : "profil.clique"), Suivi.FIN, x + m, by, PALE);
		else if (cachee) { signe(g, "cache", x + m + p(12), by, 24, GRIS); texte(g, tr("profil.equipe"), Suivi.FIN, x + m + p(34), by, DOUX); }
		else if (!this.la) texte(g, tr("profil.derniere"), Suivi.FIN, x + m, by, PALE);
		bulle(g, le);
	}

	// ------------------------------------------------------------------ Personnage

	private void cellule(GuiGraphicsExtractor g, Piece q, int x, int y, int k) {
		boolean vide = q.objet.isEmpty();
		Tera.cellule(g, x, y, k, vide ? 0xFF1C2C3D : 0xFF3F627F, false);
		if (vide) return;
		if (q.modele.isEmpty()) Dessins.objet(g, q.objet, x + k / 2, y + k / 2, 48); else Dessins.objet(g, q.modele, x + k / 2, y + k / 2, 48, false);
		if (dessus(x, y, k, k)) bulle = q.nom.isEmpty() ? q.objet.getHoverName().getString() : q.nom;
	}
	private void perso(GuiGraphicsExtractor g, Perso q, int x, int y, int w, int h) {
		int a = p(420), b = p(388), c = w - a - b - 2 * p(16), xb = x + a + p(16), xc = xb + b + p(16), m = p(18), rvb = VOIES[voie] & 0xFFFFFF;
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y + h / 3, x + a, y + h - p(76), rvb, 0x30000000 | rvb);
		personnage(g, x + 1, y + p(6), a - 2, h - p(84), x + a / 2, 190, null);
		int k = p(64);
		for (int i = 0; i < 4; i++) cellule(g, q.pieces.get(i), x + m, y + m + i * p(74), k);
		for (int i = 0; i < 2; i++) cellule(g, q.pieces.get(4 + i), x + a - m - k, y + m + i * p(74), k);
		int by = y + h - p(76);
		Suivi.rect(g, x, by, a, p(76), 0xC0060B12); filet(g, x, by, a);
		texte(g, tr("profil.titre"), Suivi.LETTRE, x + m, by + p(22), PALE);
		coupe(g, titre.isEmpty() ? tr("profil.aucuntitre") : titre, Suivi.GRAS, x + m, by + p(50), a - 2 * m - (moi ? p(124) : 0), titre.isEmpty() ? PALE : titreC);
		if (moi) bouton(g, tr("profil.changer"), null, x + a - m - p(110), by + p(20), p(110), p(36), 0, zone("changer", x + a - m - p(110), by + p(20), p(110), p(36), () -> aller(2)));

		panneau(g, xb, y, b, p(330), FIN);
		partie(g, tr(moi ? "profil.tesforces" : "profil.sesforces"), xb + m, y + p(24), b - 2 * m);
		if (q.forces.isEmpty()) lignes(g, tr("profil.revoir", nom), Suivi.FIN, xb + m, y + p(62), b - 2 * m, p(26), 3, PALE);
		for (int i = 0; i < Math.min(8, q.forces.size()); i++) { int yy = y + p(58) + i * p(33); if (i > 0) filet(g, xb + m, yy - p(17), b - 2 * m); ligne(g, q.forces.get(i).nom, q.forces.get(i).valeur, xb + m, yy, b - 2 * m, CLAIR); }
		int ys = y + p(330) + p(16), hs = h - p(346);
		panneau(g, xb, ys, b, hs, FIN);
		partie(g, tr(moi ? "profil.tessorts" : "profil.sessorts"), xb + m, ys + p(24), b - 2 * m);
		if (q.sorts.isEmpty()) texte(g, tr("profil.aucunsort"), Suivi.FIN, xb + m, ys + p(76), PALE);
		for (int i = 0; i < Math.min(5, q.sorts.size()); i++) {
			int xx = xb + m + i * (b - 2 * m - p(60)) / 4;
			Tera.cellule(g, xx, ys + p(46), p(60), 0xFF3F627F, false);
			objet(g, q.sorts.get(i).modele, xx + p(30), ys + p(76), 48);
			if (dessus(xx, ys + p(46), p(60), p(60))) bulle = q.sorts.get(i).nom;
		}
		for (int i = 0; i < Math.min(3, q.bonus.size()); i++) { Paire z = q.bonus.get(i); ligne(g, z.nom, z.valeur, xb + m, ys + p(130) + i * p(29), b - 2 * m, z.valeur.equals("-") || z.valeur.matches("\\+?0 %") ? PALE : VERT); }

		panneau(g, xc, y, c, p(330), FIN);
		partie(g, tr("profil.moment"), xc + m, y + p(24), c - 2 * m);
		if (q.moment.isEmpty()) lignes(g, tr("profil.rien"), Suivi.FIN, xc + m, y + p(62), c - 2 * m, p(26), 2, PALE);
		for (int i = 0; i < Math.min(4, q.moment.size()); i++) {
			Image z = q.moment.get(i);
			int yy = y + p(48) + i * p(69);
			if (i > 0) filet(g, xc + m, yy, c - 2 * m);
			objet(g, z.modele, xc + m + p(24), yy + p(35), 48);
			coupe(g, z.nom, Suivi.GRAS, xc + m + p(64), yy + p(24), c - 2 * m - p(64), CLAIR);
			coupe(g, z.texte, Suivi.FIN, xc + m + p(64), yy + p(48), c - 2 * m - p(64), PALE);
		}
		panneau(g, xc, ys, c, hs, FIN);
		partie(g, tr("profil.apropos"), xc + m, ys + p(24), c - 2 * m);
		if (ecritDevise) {
			int hh = p(84), yy = ys + p(42);
			Suivi.rect(g, xc + m - p(6), yy, c - 2 * m + p(12), hh, 0xD0050A11); cadre(g, xc + m - p(6), yy, c - 2 * m + p(12), hh, Suivi.trait(1), BORD);
			String s = devise + (Echange.maintenant() / 500 % 2 == 0 ? "_" : "");
			List<String> l = s.isEmpty() ? List.of() : Suivi.couper(s, Suivi.FIN, c - 2 * m - p(40), 9);
			for (int i = Math.max(0, l.size() - 3), n = 0; i < l.size(); i++, n++) texte(g, l.get(i), Suivi.FIN, xc + m, yy + p(17) + n * p(25), CLAIR);
			signe(g, "coche", xc + c - m - p(9), yy + p(18), 18, zone("devise.ok", xc + c - m - p(24), yy, p(30), p(36), this::finirDevise) ? CLAIR : VERT);
			signe(g, "croix", xc + c - m - p(9), yy + p(58), 18, zone("devise.non", xc + c - m - p(24), yy + p(42), p(30), p(36), this::ecrire) ? CLAIR : DOUX);
		} else {
			boolean vide = q.devise.isEmpty();
			lignes(g, vide ? tr(moi ? "profil.sansdevise" : "profil.sansdevise2") : q.devise.startsWith("«") ? q.devise : "« " + q.devise + " »", vide ? Suivi.FIN : Suivi.BUT, xc + m, ys + p(58), c - 2 * m - p(30), p(27), 3, vide ? PALE : CLAIR);
			if (moi) signe(g, "crayon", xc + c - m - p(9), ys + p(58), 18, zone("devise", xc + c - m - p(26), ys + p(42), p(34), p(34), this::ecrire) ? CLAIR : SIGNE);
		}
		for (int i = 0; i < 2; i++) {
			int z = ys + p(146) + i * p(36), o = moi ? p(32) : 0;
			boolean t = i == 0, cache = t ? q.tempsCache : q.arriveeCache;
			String s = t ? q.temps : q.arrivee;
			filet(g, xc + m, z - p(18), c - 2 * m);
			ligne(g, tr(t ? "profil.temps" : "profil.arrivee"), s.isEmpty() ? tr("profil.cache") : s, xc + m, z, c - 2 * m - o, s.isEmpty() || cache ? GRIS : CLAIR);
			if (moi) { boolean sur = zone(t ? "info.temps" : "info.arrivee", xc + c - m - p(26), z - p(17), p(34), p(34), () -> info(t ? "temps" : "arrivee", cache)); signe(g, cache ? "cache" : "oeil", xc + c - m - p(9), z, 18, sur ? CLAIR : cache ? GRIS : VERT); }
		}
	}

	// ------------------------------------------------------------------ Quêtes

	private void quetes(GuiGraphicsExtractor g, Quetes q, int x, int y, int w, int h) {
		int a = p(690), b = w - a - p(16), xb = x + a + p(16), m = p(18), pas = p(84);
		panneau(g, x, y, a, h, FIN);
		int ox = x + m;
		for (int i = 0; i < 2; i++) {
			boolean f = i == 1, ici = finies == f;
			String s = tr(f ? "profil.finies" : "profil.encours");
			int l = large(s, ici ? Suivi.GRAS : Suivi.BUT);
			boolean sur = zone(f ? "finies" : "encours", ox - p(8), y + p(4), l + p(16), p(40), () -> { if (finies != f) { finies = f; defile = 0; quete = ""; Echange.clic(1.1F); } });
			texte(g, s, ici ? Suivi.GRAS : Suivi.BUT, ox, y + p(27), ici || sur ? CLAIR : PALE);
			if (ici) Suivi.rect(g, ox, y + p(43), l, p(3), OR);
			ox += l + p(28);
		}
		droite(g, tr(q.services > 1 ? "profil.chapitres" : "profil.chapitres1", q.lus, q.chapitres, q.services), Suivi.FIN, x + a - m, y + p(27), DOUX);
		filet(g, x, y + p(46), a);
		List<Quete> l = finies ? q.finies : q.cours;
		Quete ch = choisie(q);
		defile = Math.clamp(defile, 0, Math.max(0, l.size() - 6));
		if (l.isEmpty()) centre(g, tr(finies ? "profil.aucunefinie" : "profil.aucuneencours"), Suivi.BUT, x + a / 2, y + h / 2, PALE);
		int avant = -9;
		for (int i = 0; i < 6 && defile + i < l.size(); i++) {
			int n = defile + i, yy = y + p(54) + i * pas;
			Quete z = l.get(n);
			boolean la = z == ch, sur = zone("quete." + n, x + p(8), yy, a - p(16), pas - p(4), () -> choisir(z, n));
			if (la) { avant = i; Suivi.fond(g, x + p(8), yy, a - p(16), pas - p(4), p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), pas - p(4), OR); }
			else { if (sur) Suivi.rect(g, x + p(8), yy, a - p(16), pas - p(4), 0x12FFFFFF); if (i > 0 && i - 1 != avant) filet(g, x + m, yy - p(2), a - 2 * m); }
			objet(g, "elyndra:parchemin_" + (z.genre == 0 ? "histoire" : "service") + (finies ? z.genre == 0 ? "_finie" : "_fini" : z.attente ? "_attente" : "_encours"), x + p(48), yy + p(40), 48);
			String s = court(z.nom, Suivi.GRAS, a - p(320));
			int tl = texte(g, s, Suivi.GRAS, x + p(86), yy + p(27), finies ? DOUX : CLAIR);
			texte(g, tr("profil.genre" + z.genre), Suivi.LETTRE, x + p(86) + tl + p(12), yy + p(28), GENRES[z.genre]);
			coupe(g, finies ? z.texte : z.rendre ? tr("profil.arendre") : z.etape, Suivi.FIN, x + p(86), yy + p(53), a - p(86) - p(150), z.rendre ? VERT : DOUX);
			if (finies) signe(g, "coche", x + a - p(40), yy + p(40), 24, VERT);
			else if (z.vue) { String t = tr("profil.alecran"); int ew = p(50) + large(t, Suivi.FIN); zone("ecran." + n, x + a - p(22) - ew, yy + p(20), ew, p(40), () -> { choisir(z, n); suivre(z); }); etiquette(g, t, "oeil", x + a - p(22), yy + p(40), ORCLAIR, true); }
			else if (moi && !z.attente) signe(g, "cache", x + a - p(40), yy + p(40), 24, zone("ecran." + n, x + a - p(62), yy + p(18), p(44), p(44), () -> { choisir(z, n); suivre(z); }) ? CLAIR : 0xFF4A6178);
		}
		ascenseur(g, x + a - p(7), y + p(54), h - p(62), defile, 6, l.size());

		int hd = moi && q.missions != null ? p(296) : h;
		panneau(g, xb, y, b, hd, FIN);
		if (ch != null) {
			titre(g, ch.nom, GRAND, xb + m, y + p(29), b - 2 * m, Tera.TITRE);
			texte(g, court(ch.qui.isEmpty() ? tr("profil.genre" + ch.genre) : tr("profil.donnee" + ch.genre, ch.qui), Suivi.FIN, b - 2 * m), Suivi.FIN, xb + m, y + p(59), GENRES[ch.genre]);
			boolean haut = hd == h;
			int fin = lignes(g, ch.texte, Suivi.FIN, xb + m, y + p(92), b - 2 * m, p(25), haut ? 9 : finies ? 6 : ch.buts.size() > 1 ? 2 : 3, DOUX), yy = Math.max(fin + p(haut ? 8 : 2), y + p(144));
			if (!finies) {
				filet(g, xb + m, yy, b - 2 * m);
				yy += p(26);
				if (ch.buts.isEmpty()) lignes(g, ch.etape, Suivi.BUT, xb + m, yy, b - 2 * m, p(27), haut ? 6 : 2, ch.rendre ? VERT : CLAIR);
				int max = haut ? 10 : 2;
				for (int i = 0; i < Math.min(max, ch.buts.size()); i++) {
					But z = ch.buts.get(i);
					String n = z.total > 1 ? tr("profil.sur", Tera.argent(z.fait), Tera.argent(z.total)) : "";
					coupe(g, z.texte, Suivi.BUT, xb + m, yy, b - 2 * m - (n.isEmpty() ? 0 : large(n, Suivi.GRAS) + p(14)), ch.rendre ? VERT : CLAIR);
					if (!n.isEmpty()) { droite(g, n, Suivi.GRAS, xb + b - m, yy, ORCLAIR); barre(g, xb + m, yy + p(17), b - 2 * m, p(8), z.fait / (double) z.total, GENRES[ch.genre]); }
					yy += n.isEmpty() ? p(32) : p(48);
				}
			} else texte(g, tr("profil.finie"), Suivi.BUT, xb + m, yy + p(16), VERT);
			if (moi && !finies && !ch.attente) { int yb = y + hd - p(58), bw = b - 2 * m; boolean oui = !ch.fixe; bouton(g, tr(ch.fixe ? "profil.toujours" : ch.vue ? "profil.retirer" : "profil.afficher"), ch.fixe ? "oeil" : ch.vue ? "cache" : "oeil", xb + m, yb, bw, p(42), oui ? 0 : 2, zone("suivre", xb + m, yb, bw, p(42), () -> suivre(ch)) && oui); }
		}
		if (hd == h) return;
		int ym = y + hd + p(16), hm = h - hd - p(16);
		panneau(g, xb, ym, b, hm, FIN);
		int voir = EcranActivites.possible(minecraft) ? large(tr("profil.toutvoir"), Suivi.FIN) + p(12) : 0;
		partie(g, tr("profil.missions"), xb + m, ym + p(24), b - 2 * m - voir);
		if (voir > 0) droite(g, tr("profil.toutvoir"), Suivi.FIN, xb + b - m, ym + p(24), zone("activites", xb + b - m - voir, ym + p(8), voir + p(8), p(32), () -> { Echange.clic(1.2F); EcranActivites.demanderOuverture(minecraft, false); }) ? CLAIR : SIGNE);
		for (int i = 0; i < Math.min(4, q.missions.size()); i++) {
			Mission z = q.missions.get(i);
			int yy = ym + p(58) + i * p(48);
			boolean fini = z.fait >= z.total;
			String n = tr("profil.sur", Tera.argent(z.fait), Tera.argent(z.total)), s = z.semaine ? tr("profil.semaine") : "";
			int nl = fini ? p(20) : large(n, Suivi.FIN), sl = s.isEmpty() ? 0 : large(s, Suivi.LETTRE) + p(12);
			int tl = texte(g, court(z.nom, Suivi.BUT, b - 2 * m - nl - sl - p(12)), Suivi.BUT, xb + m, yy, fini ? VERT : CLAIR);
			if (z.semaine) texte(g, s, Suivi.LETTRE, xb + m + tl + p(12), yy + p(1), ORANGE);
			if (fini) signe(g, "coche", xb + b - m - p(9), yy, 18, VERT); else droite(g, n, Suivi.FIN, xb + b - m, yy, DOUX);
			barre(g, xb + m, yy + p(17), b - 2 * m, p(7), z.fait / (double) z.total, fini ? VERT : z.semaine ? ORANGE : SIGNE);
		}
	}

	// ------------------------------------------------------------------ Exploits

	private void exploits(GuiGraphicsExtractor g, Exploits q, int x, int y, int w, int h) {
		int cw = (w - 3 * p(16)) / 4, hc = p(264);
		for (int i = 0; i < q.trophees.size(); i++) {
			Trophee t = q.trophees.get(i);
			int cx = x + i * (cw + p(16)), mi = cx + cw / 2, c = RANGS[t.rang];
			panneau(g, cx, y, cw, hc, t.rang == 3 ? OR : FIN);
			g.fillGradient(cx, y, cx + cw, y + p(130), 0x30000000 | c & 0xFFFFFF, c & 0xFFFFFF);
			objet(g, t.modele, mi, y + p(68), 96);
			centre(g, tr("profil.rang" + t.rang), Suivi.LETTRE, mi, y + p(130), c);
			centre(g, court(t.nom, Suivi.GRAS, cw - p(16)), Suivi.GRAS, mi, y + p(156), CLAIR);
			centre(g, court(t.dit, Suivi.FIN, cw - p(16)), Suivi.FIN, mi, y + p(183), DOUX);
			if (t.rang == 3) signe(g, "coche", mi, y + p(222), 24, OR);
			else if (!t.suite.isEmpty()) { barre(g, cx + p(24), y + p(208), cw - p(48), p(9), t.part, c); centre(g, t.suite, Suivi.LETTRE, mi, y + p(238), PALE); }
		}
		int yb = y + hc + p(16), hb = h - hc - p(16), bw = (w - 2 * p(16)) / 3, n = p(18);
		for (int i = 0; i < 3; i++) {
			int bx = x + i * (bw + p(16));
			panneau(g, bx, yb, bw, hb, FIN);
			partie(g, tr(i == 0 ? "profil.combat" : i == 1 ? "profil.chemin" : moi ? "profil.testitres" : "profil.sestitres"), bx + n, yb + p(26), bw - 2 * n);
			if (i < 2) { List<Paire> l = i == 0 ? q.combat : q.chemin; for (int k = 0; k < l.size(); k++) { int yy = yb + p(66) + k * p(42); if (k > 0) filet(g, bx + n, yy - p(21), bw - 2 * n); ligne(g, l.get(k).nom, l.get(k).valeur, bx + n, yy, bw - 2 * n, i == 1 && k == l.size() - 1 ? ORCLAIR : CLAIR); } continue; }
			int vus = 3;
			defileTitre = Math.clamp(defileTitre, 0, Math.max(0, q.titres.size() - vus));
			if (q.titres.isEmpty()) texte(g, tr("profil.aucuntitre"), Suivi.BUT, bx + n, yb + p(66), PALE);
			for (int k = 0; k < vus && defileTitre + k < q.titres.size(); k++) {
				Titre t = q.titres.get(defileTitre + k);
				int yy = yb + p(48) + k * p(48);
				boolean choix = moi && !t.id.isEmpty(), sur = choix && zone("titre." + t.id, bx + p(8), yy, bw - p(16), p(44), () -> prendre(t));
				if (t.la) { Suivi.fond(g, bx + p(8), yy, bw - p(16), p(44), p(50), 0xA06B5423); Suivi.rect(g, bx + p(8), yy, p(3), p(44), OR); signe(g, "coche", bx + bw - p(32), yy + p(22), 18, OR); }
				else if (sur) Suivi.rect(g, bx + p(8), yy, bw - p(16), p(44), 0x12FFFFFF);
				String s = t.id.isEmpty() && !t.la ? tr("profil.dequete") : "";
				if (!s.isEmpty()) droite(g, s, Suivi.LETTRE, bx + bw - p(24), yy + p(23), PALE);
				coupe(g, t.nom, t.la ? Suivi.GRAS : Suivi.BUT, bx + p(24), yy + p(22), bw - p(60) - large(s, Suivi.LETTRE), t.la ? t.couleur : choix ? CLAIR : DOUX);
			}
			ascenseur(g, bx + bw - p(7), yb + p(48), p(140), defileTitre, vus, q.titres.size());
			lignes(g, tr(moi ? "profil.titreaide" : "profil.titreaide2"), Suivi.FIN, bx + n, yb + hb - p(62), bw - 2 * n, p(25), 2, PALE);
		}
	}

	// ------------------------------------------------------------------ Collection

	/** De combien les fiches de ce rayon laissent grandir leur modèle en relief sans couper leur texte : la même place pour toutes, le nom ne saute pas d'une carte à l'autre. */
	private int relief(Collection q, Carte z, int h, int w) {
		if (z.id.isEmpty() && q.rayon != INSECTES) return 0;                       // un mythique pas attrapé n'a qu'un « ? », à la même place que les autres
		if (q != placeDe || h != placeH) { placeDe = q; placeH = h; place = p(92); for (Carte c : q.cartes) if (!c.id.isEmpty()) place = Math.min(place, relief(c, h, w)); }
		return place;
	}
	private @Nullable Collection placeDe;
	private int placeH, place;
	private int relief(Carte z, int h, int w) {
		int t = p(214) + dit(z, w).size() * p(25) + z.lignes.size() * p(34) + p(50) + Math.min(4, Suivi.couper(z.ou.isEmpty() ? " " : z.ou, Suivi.FIN, w, 4).size()) * p(26) + (z.la ? p(26) : 0);
		if (!z.effets.isEmpty() || !z.bonus.isEmpty()) t += p(15) + Math.min(3, z.effets.size()) * p(25) + (z.bonus.isEmpty() ? 0 : Suivi.couper(z.bonus, Suivi.FIN, w, 2).size() * p(25));
		return Math.clamp(h - t, 0, p(92));
	}
	/** Ce qu'on raconte de lui, sous son nom. */
	private static List<String> dit(Carte z, int w) { return z.texte.isEmpty() ? List.of() : Suivi.couper(z.texte, Suivi.FIN, w, 3); }
	private void collection(GuiGraphicsExtractor g, Collection q, int x, int y, int w, int h) {
		int montre = rayonAttendu >= 0 ? rayonAttendu : q.rayon, rw = (w - 4 * p(12)) / 5, rh = p(66);
		for (int i = 0; i < 5; i++) {
			int n = i, rx = x + i * (rw + p(12)), a = q.comptes[i][0], t = q.comptes[i][1];
			boolean ici = i == montre, sur = zone("rayon." + i, rx, y, rw, rh, () -> rayon(n));
			Suivi.rect(g, rx, y, rw, rh, sur ? 0x8C16283C : 0x8C0E1927);
			if (ici) g.fillGradient(rx, y, rx + rw, y + rh, 0x606B5423, 0xC06B5423);
			Suivi.encadre(g, rx, y, rw, rh, Suivi.trait(ici ? 2 : 1), ici ? OR : FIN);
			objet(g, RAYONS[i], rx + p(34), y + rh / 2, 48);
			texte(g, tr("profil.rayon" + i), Suivi.GRAS, rx + p(66), y + p(24), ici ? CLAIR : DOUX);
			droite(g, tr("profil.sur", a, t), Suivi.LETTRE, rx + rw - p(12), y + p(25), ici ? ORCLAIR : PALE);
			barre(g, rx + p(66), y + p(43), rw - p(78), p(8), t == 0 ? 0 : a / (double) t, ici ? OR : SIGNE);
		}
		int yb = y + rh + p(14), hb = h - rh - p(14), a = p(826), xb = x + a + p(16), b = w - a - p(16), m = p(18), k = p(70), pas = (a - 2 * m - k) / 9, haut = k + p(12);
		panneau(g, x, yb, a, hb, FIN);
		panneau(g, xb, yb, b, hb, FIN);
		if (q.cartes.isEmpty()) { centre(g, tr("profil.rayonvide"), Suivi.BUT, x + a / 2, yb + hb / 2, PALE); return; }
		int rangees = (q.cartes.size() + 9) / 10, vues = 5;
		defileCarte = Math.clamp(defileCarte, 0, Math.max(0, rangees - vues));
		for (int i = defileCarte * 10; i < Math.min(q.cartes.size(), (defileCarte + vues) * 10); i++) {
			Carte z = q.cartes.get(i);
			int n = i, cx = x + m + i % 10 * pas, cy = yb + m + (i / 10 - defileCarte) * haut, c = z.rarete < 0 ? 0xFFE8A35C : RARETES[z.rarete];
			boolean sur = zone("carte." + i, cx, cy, k, k, () -> { if (carte != n) { carte = n; Echange.clic(1.1F); } });
			Tera.cellule(g, cx, cy, k, z.eu ? Suivi.melange(c, 0xFF0A131E, sur ? 0 : .35) : sur ? BORD : 0xFF1C2C3D, i == carte);
			if (z.modele.isEmpty()) centre(g, "?", GRAND, cx + k / 2, cy + k / 2, 0xFF2F4760);
			else if (z.eu) objet(g, z.modele, cx + k / 2, cy + k / 2, 48);
			else Dessins.ombre(g, z.modele, cx + k / 2, cy + k / 2, 48, 0xFF22374D);
			if (z.eu) Suivi.rect(g, cx + p(4), cy + k - p(6), k - p(8), Suivi.trait(2), c);
		}
		ascenseur(g, x + a - p(7), yb + m, vues * haut - p(12), defileCarte, vues, rangees);

		Carte z = q.cartes.get(Math.clamp(carte, 0, q.cartes.size() - 1));
		int c = z.nom.isEmpty() ? GRIS : z.rarete < 0 ? 0xFFE8A35C : RARETES[z.rarete], mi = xb + b / 2, iw = b - 2 * m;
		g.fillGradient(xb, yb, xb + b, yb + p(180), (z.eu ? 0x3C000000 : 0x18000000) | c & 0xFFFFFF, c & 0xFFFFFF);
		if (z.nom.isEmpty()) {
			centre(g, "?", SOMME, mi, yb + p(82), 0xFF2F4760);
			centre(g, tr("profil.inconnu"), GRAND, mi, yb + p(160), DOUX);
			lignes(g, tr("profil.inconnu2"), Suivi.FIN, xb + m, yb + p(214), iw, p(26), 4, PALE);
			return;
		}
		int vh = p(140) + relief(q, z, hb, iw), milieu = yb + vh / 2 + p(12);
		if (!z.id.isEmpty()) zone("modele", xb + 1, yb + 1, b - 2, vh, vitrine::saisir);
		vitrine.dessiner(g, q.rayon + (q.rayon == INSECTES ? z.id : z.nom), q.rayon, z.id, xb + 1, yb + 1, b - 2, vh, z.eu ? 0 : 0xFF2A425B, () -> { if (z.modele.isEmpty()) centre(g, "?", SOMME, mi, milieu, 0xFF2F4760); else if (z.eu) objet(g, z.modele, mi, milieu, 96); else Dessins.ombre(g, z.modele, mi, milieu, 96, 0xFF2A425B); });
		yb += vh - p(140); hb -= vh - p(140);                                    // le nom et la suite descendent d'autant
		String t = z.nom;
		boolean grand = large(t, GRAND) <= iw;
		centre(g, grand ? t : court(t, Suivi.GRAS, iw), grand ? GRAND : Suivi.GRAS, mi, yb + p(160), z.eu ? CLAIR : DOUX);
		centre(g, !z.eu ? tr(q.rayon == CUISINE ? "profil.pasfait" : "profil.pastrouve") + (z.rarete < 0 ? "" : ", " + tr("profil.rarete" + z.rarete).toLowerCase(java.util.Locale.ROOT)) : z.rarete < 0 ? tr("profil.plat") : tr("profil.rarete" + z.rarete) + (z.latin.isEmpty() ? "" : ", " + z.latin), Suivi.FIN, mi, yb + p(190), z.eu ? c : PALE);
		int yy = yb + p(214);
		for (String s : dit(z, iw)) { centre(g, s, Suivi.FIN, mi, yy + p(4), DOUX); yy += p(25); }
		for (Paire l : z.lignes) { filet(g, xb + m, yy, iw); ligne(g, l.nom, l.valeur, xb + m, yy + p(19), iw, CLAIR); yy += p(34); }
		if (!z.effets.isEmpty() || !z.bonus.isEmpty()) {
			filet(g, xb + m, yy, iw);
			yy += p(19);
			for (String e : z.effets.stream().limit(3).toList()) { coupe(g, e, Suivi.FIN, xb + m, yy, iw, 0xFF9FE4FF); yy += p(25); }
			yy = lignes(g, z.bonus, Suivi.FIN, xb + m, yy, iw, p(25), 2, 0xFFC9A6FF) - p(4);
		}
		yy += p(20);
		partie(g, tr(q.rayon == CUISINE ? "profil.recette" : "profil.ou"), xb + m, yy, iw);
		yy += p(30);
		if (q.rayon == CUISINE) {
			StringBuilder t2 = new StringBuilder();
			for (Paire i : z.ingredients) t2.append(t2.isEmpty() ? "" : ", ").append(i.valeur.equals("1") ? "" : i.valeur + " × ").append(nom(i.nom));
			yy = lignes(g, t2.toString(), Suivi.FIN, xb + m, yy, iw, p(25), Math.clamp((yb + hb - p(26) - yy) / p(25), 1, 4), CLAIR);
			lignes(g, tr("profil.cuisson", z.cuisson), Suivi.FIN, xb + m, yy + p(3), iw, p(24), 1, DOUX);
		} else lignes(g, z.ou, Suivi.FIN, xb + m, yy, iw, p(26), 4, DOUX);
		if (z.la) lignes(g, tr(moi ? "profil.accompagne" : "profil.accompagne2"), Suivi.FIN, xb + m, yb + hb - p(26), iw, p(26), 1, VERT);
	}
	/** « minecraft:potato » : le jeu connaît son nom dans la langue du joueur. */
	private static String nom(String s) {
		if (!s.startsWith("minecraft:")) return s;
		Identifier i = Identifier.tryParse(s);
		return i == null ? s : new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(i)).getHoverName().getString();
	}

	// ------------------------------------------------------------------ Ville

	private void ville(GuiGraphicsExtractor g, Ville q, int x, int y, int w, int h) {
		int a = (w - p(16)) / 2, xb = x + a + p(16), m = p(20), i2 = a - 2 * m;
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y, x + a, y + p(96), 0x384D86B4, 0x004D86B4);
		objet(g, "elyndra:vl_couronne", x + m + p(24), y + p(46), 48);
		if (q.nom.isEmpty()) {
			texte(g, tr("profil.sansville"), GROS, x + m + p(68), y + p(34), CLAIR);
			texte(g, tr(moi ? "profil.sansville1" : "profil.sansville2"), Suivi.FIN, x + m + p(68), y + p(68), DOUX);
			if (moi) lignes(g, tr("profil.sansville3"), Suivi.FIN, x + m, y + p(126), i2, p(26), 4, PALE);
		} else {
			titre(g, q.nom, GROS, x + m + p(68), y + p(34), i2 - p(68), CLAIR);
			String r = switch (q.rang) { case "Maire" -> "maire"; case "Adjoint" -> "adjoint"; default -> "resident"; };
			texte(g, tr("profil." + (moi ? "ta" : "sa") + "ville." + r), Suivi.FIN, x + m + p(68), y + p(68), DOUX);
			String[][] s = { { "habitants", String.valueOf(q.habitants) }, { "parcelles", String.valueOf(q.parcelles) }, { "fondee", q.fondee }, { "gagnees", String.valueOf(q.gagnees) }, { "perdues", String.valueOf(q.perdues) } };
			for (int i = 0; i < 5; i++) { int yy = y + p(120) + i * p(36); if (i > 0) filet(g, x + m, yy - p(18), i2); ligne(g, tr("profil." + s[i][0]), s[i][1], x + m, yy, i2, CLAIR); }
			partie(g, tr("profil.leshabitants"), x + m, y + p(322), i2);
			int rangees = (q.membres.size() + 1) / 2;
			defile = Math.clamp(defile, 0, Math.max(0, rangees - 3));
			for (int i = defile * 2; i < Math.min(q.membres.size(), defile * 2 + 6); i++) joueur(g, q.membres.get(i), x + m + i % 2 * (i2 / 2 + p(6)), y + p(348) + (i / 2 - defile) * p(70), i2 / 2 - p(6), p(60), false);
			ascenseur(g, x + a - p(10), y + p(348), p(200), defile, 3, rangees);
		}
		panneau(g, xb, y, a, h, FIN);
		g.fillGradient(xb, y, xb + a, y + p(96), 0x38E0B85C, 0x00E0B85C);
		objet(g, "elyndra:fg_marteau", xb + m + p(24), y + p(46), 48);
		texte(g, "Velika", GROS, xb + m + p(68), y + p(34), CLAIR);
		texte(g, tr("profil.velika"), Suivi.FIN, xb + m + p(68), y + p(68), DOUX);
		Velika v = q.velika;
		if (v == null) { lignes(g, tr("profil.pasdechantier"), Suivi.FIN, xb + m, y + p(126), i2, p(26), 3, PALE); return; }
		texte(g, tr(moi ? "profil.tonrang" : "profil.sonrang"), Suivi.FIN, xb + m, y + p(120), DOUX);
		droite(g, v.rang, Suivi.GRAS, xb + a - m, y + p(120), Tera.TITRE);
		barre(g, xb + m, y + p(140), i2, p(10), v.part, OR);
		texte(g, v.suivant.isEmpty() ? tr("profil.plushaut") : tr("profil.suivant", v.suivant), Suivi.LETTRE, xb + m, y + p(168), PALE);
		droite(g, v.suivant.isEmpty() ? tr("profil.points", Tera.argent(v.points)) : tr("profil.pointssur", Tera.argent(v.points), Tera.argent(v.but)), Suivi.LETTRE, xb + a - m, y + p(168), PALE);
		filet(g, xb + m, y + p(190), i2);
		ligne(g, tr(moi ? "profil.tesdons" : "profil.sesdons"), tr("profil.pieces", Tera.argent(v.dons)), xb + m, y + p(210), i2, CLAIR);
		filet(g, xb + m, y + p(230), i2);
		ligne(g, tr("profil.caisse"), tr("profil.pieces", Tera.argent(v.caisse)), xb + m, y + p(250), i2, CLAIR);
		partie(g, tr("profil.etapes"), xb + m, y + p(292), i2);
		for (int i = 0; i < v.etapes.size(); i++) {
			Etape e = v.etapes.get(i);
			boolean ok = e.etat.equals("construit"), en = !ok && !e.etat.equals("verrouille");
			int yy = y + p(326) + i * p(40), c = ok ? VERT : en ? ORANGE : e.suit ? ORCLAIR : GRIS, r = p(24);
			Suivi.rect(g, xb + m, yy - r / 2, r, r, 0xFF0A131E); Suivi.encadre(g, xb + m, yy - r / 2, r, r, Suivi.trait(1), c);
			if (ok) signe(g, "coche", xb + m + r / 2, yy, 18, c); else centre(g, String.valueOf(e.n), Suivi.LETTRE, xb + m + r / 2, yy, c);
			String s = ok || en ? tr("profil.etat." + (List.of("finance", "chantier", "ouvert", "construit").contains(e.etat) ? e.etat : "chantier")) : e.suit ? tr("profil.sur", Tera.argent(v.caisse), Tera.argent(e.seuil)) : Tera.argent(e.seuil);
			coupe(g, e.nom, Suivi.BUT, xb + m + p(38), yy, i2 - p(52) - large(s, Suivi.FIN), ok || en || e.suit ? CLAIR : GRIS);
			droite(g, s, Suivi.FIN, xb + a - m, yy, c);
		}
		String s = tr("profil.aider");
		int l = large(s, Suivi.BUT);
		centre(g, s, Suivi.BUT, xb + a / 2, y + h - p(26), zone("capitale", xb + a / 2 - l / 2 - p(10), y + h - p(44), l + p(20), p(36), () -> { if (demander("capitale")) Echange.clic(1.1F); }) ? CLAIR : SIGNE);
	}

	private void joueur(GuiGraphicsExtractor g, Joueur j, int x, int y, int w, int h, boolean annuaire) {
		boolean sur = zone("joueur." + j.nom, x, y, w, h, () -> voir(j));
		Suivi.rect(g, x, y, w, h, sur ? 0xC0122236 : 0xB00A131E); Suivi.encadre(g, x, y, w, h, Suivi.trait(1), sur ? OR : j.la ? 0xFF2F5F86 : 0xFF1C2C3D);
		int t = p(40);
		Peaux.tete(g, j.id, j.nom, j.peau, x + p(12), y + (h - Math.max(8, Math.round(t / 8F) * 8)) / 2, t, j.la ? VERT : 0xFF2B3947);
		coupe(g, j.nom, Suivi.GRAS, x + p(66), y + h / 2 - p(11), w - p(76), j.la ? CLAIR : DOUX);
		coupe(g, j.texte, Suivi.LETTRE, x + p(66), y + h / 2 + p(13), w - p(76), annuaire && j.la ? VERT : PALE);
	}

	// ------------------------------------------------------------------ Garde-robe

	private void image(GuiGraphicsExtractor g, Tenue t, int cx, int cy, int taille, boolean ombre) {
		if (t.objet.isEmpty()) { if (ombre) Dessins.ombre(g, t.modele, cx, cy, taille, taille > 60 ? 0xFF2A425B : 0xFF22374D, RARETES[t.rarete]); else objet(g, t.modele, cx, cy, taille); return; }
		if (t.modele.startsWith("elyndra:")) { if (ombre) Dessins.ombre(g, t.modele, cx, cy, taille, 0xFF22374D, RARETES[t.rarete]); else objet(g, t.modele, cx, cy, taille); return; }
		Dessins.objet(g, t.objet, cx, cy, taille);
		if (ombre) { g.nextStratum(); int q = p(taille); Suivi.rect(g, cx - q / 2, cy - q / 2, q, q, 0xB00A131E); }
	}
	private void garde(GuiGraphicsExtractor g, Garde q, int x, int y, int w, int h) {
		int a = p(420), b = w - a - p(16), xb = x + a + p(16), m = p(18), k = p(64), rvb = VOIES[voie] & 0xFFFFFF;
		panneau(g, x, y, a, h, FIN);
		g.fillGradient(x, y + h / 3, x + a, y + h, rvb, 0x30000000 | rvb);
		if (repose != 0 && Echange.maintenant() > repose) { essai = ""; repose = 0; }
		Tenue vu = null;
		if (moi && !essai.isEmpty()) for (Tenue z : q.tenues) if (z.id.equals(essai) && z.essayable() && (filtre == 0 || z.place == filtre - 1)) vu = z;
		veiller(vu);
		ombree = false;
		personnage(g, x + 1, y + 1, a - 2, h - 2, x + p(250), 205, vu);
		for (int i = 0; i < 4; i++) {
			int yy = y + m + i * p(98);
			Tenue t = null;
			for (Tenue z : q.tenues) if (!q.portes.get(i).isEmpty() && z.id.equals(q.portes.get(i))) t = z;
			Tenue u = t;
			boolean sur = t != null && zone("place." + i, x + m, yy, k, k, () -> { tenue = u.id; essai = ""; filtre = 0; Echange.clic(1.1F); });
			Tera.cellule(g, x + m, yy, k, t == null ? 0xFF22384E : sur ? CLAIR : OR, false);
			if (t != null) { image(g, t, x + m + k / 2, yy + k / 2, 48, false); if (sur) bulle = t.nom; }
			int nl = large(q.noms.get(i), Suivi.LETTRE) + p(10);
			Suivi.rect(g, x + m + (k - nl) / 2, yy + k + p(4), nl, p(20), 0xC00A131E);              // lisible même devant une aile
			centre(g, q.noms.get(i), Suivi.LETTRE, x + m + k / 2, yy + k + p(14), DOUX);
		}
		panneau(g, xb, y, b, h, FIN);
		int fx = xb + m;
		for (int i = 0; i < 5; i++) {
			String s = i == 0 ? tr("profil.tout") : i == 4 ? tr("profil.tenues") : q.noms.get(i - 1);
			int n = i, fw = large(s, Suivi.BUT) + p(34), fh = p(36);
			boolean ici = filtre == i, sur = zone("filtre." + i, fx, y + p(14), fw, fh, () -> { if (filtre != n) { filtre = n; defileCarte = 0; Echange.clic(1.1F); } });
			if (ici) g.fillGradient(fx, y + p(14), fx + fw, y + p(14) + fh, 0xFF6B5423, 0xFF33280D); else if (sur) Suivi.rect(g, fx, y + p(14), fw, fh, 0x14FFFFFF);
			Suivi.encadre(g, fx, y + p(14), fw, fh, Suivi.trait(ici ? 2 : 1), ici ? OR : LISERE);
			centre(g, s, Suivi.BUT, fx + fw / 2, y + p(14) + fh / 2, ici ? 0xFFFFF3D0 : sur ? CLAIR : DOUX);
			fx += fw + p(8);
		}
		List<Tenue> l = q.tenues.stream().filter(z -> filtre == 0 || z.place == filtre - 1).toList();
		if (moi) droite(g, tr("profil.sur", l.stream().filter(z -> z.eu).count(), l.size()), Suivi.FIN, xb + b - m, y + p(32), DOUX);
		if (l.isEmpty()) { centre(g, tr(moi ? "profil.rienici" : la ? "profil.garderobevide" : "profil.rienporte"), Suivi.BUT, xb + b / 2, y + p(220), PALE); return; }
		int kk = p(74), pas = (b - 2 * m - kk) / 8, haut = kk + p(12), rangees = (l.size() + 8) / 9, vues = 4;
		defileCarte = Math.clamp(defileCarte, 0, Math.max(0, rangees - vues));
		Tenue ch = l.get(0);
		for (Tenue z : l) if (z.id.equals(tenue)) ch = z;
		for (int i = defileCarte * 9; i < Math.min(l.size(), (defileCarte + vues) * 9); i++) {
			Tenue z = l.get(i);
			int cx = xb + m + i % 9 * pas, cy = y + p(66) + (i / 9 - defileCarte) * haut;
			boolean sur = zone("tenue." + z.id, cx, cy, kk, kk, () -> cliquer(filtre + z.id, moi && z.eu, () -> choisir(z), () -> { choisir(z); porter(z); }), () -> { choisir(z); porter(z); });
			Tera.cellule(g, cx, cy, kk, z.la ? OR : sur ? BORD : z.eu ? 0xFF3F627F : 0xFF1C2C3D, z == ch);
			image(g, z, cx + kk / 2, cy + kk / 2, 48, !z.eu);
			if (z.la) { int r = p(22); g.nextStratum(); Suivi.rect(g, cx + kk - r, cy, r, r, 0xFF33280D); signe(g, "coche", cx + kk - r / 2, cy + r / 2, 18, OR); }
		}
		ascenseur(g, xb + b - p(9), y + p(66), vues * haut - p(12), defileCarte, vues, rangees);
		int yb = y + h - p(146), hb = p(128), tx = xb + m + p(134), bw = moi ? p(190) : 0;
		Suivi.rect(g, xb + m, yb, b - 2 * m, hb, 0xB0060B12); Suivi.encadre(g, xb + m, yb, b - 2 * m, hb, Suivi.trait(1), LISERE);
		image(g, ch, xb + m + p(66), yb + hb / 2, 96, !ch.eu);
		double lu = ch.id.equals(coup) && coupA != 0 ? vrai(Echange.maintenant() - coupA) : 0;
		if (lu > .01 && !ch.eu) { double v = Voile.mettre(Voile.part() * lu); try { image(g, ch, xb + m + p(66), yb + hb / 2, 96, false); } finally { Voile.mettre(v); } }      // son icône s'allume avec lui
		int tw = b - 2 * m - p(134) - bw - p(40);
		titre(g, ch.nom, GRAND, tx, yb + p(30), tw, ch.eu ? RARETES[ch.rarete] : DOUX);
		texte(g, q.noms.get(ch.place) + ", " + tr("profil.rarete" + ch.rarete).toLowerCase(java.util.Locale.ROOT), Suivi.FIN, tx, yb + p(60), PALE);
		String s = ch.eu || ch.ou.isEmpty() ? ch.texte : ch.ou;
		lignes(g, s, Suivi.FIN, tx, yb + p(86), tw, p(24), 2, ch.eu ? DOUX : REFUS);
		Tenue z = ch;
		int bx = xb + b - m - p(210), by = yb + (hb - p(50)) / 2;
		boolean encours = !ch.eu && ch.id.equals(coup), peut = encours || peutEntrevoir(ch);
		if (peut) {
			boolean sur = zone("entrevoir", bx, by, bw, p(50), () -> entrevoir(z));
			bouton(g, tr("profil.entrevoir"), encours && coupA == 0 ? "sablier" : "oeil", bx, by, bw, p(50), encours ? 2 : 0, sur && !encours);
			if (encours && coupA != 0) {                                                       // le temps qui reste
				double part = 1 - (Echange.maintenant() - coupA) / (double) (MONTE + PLEIN + DESCEND);
				Suivi.rect(g, bx + p(2), by + p(47), (int) Math.round((bw - p(4)) * Math.clamp(part, 0, 1)), Suivi.trait(3), RARETES[ch.rarete]);
			}
			centre(g, tr("profil.pasatoi"), Suivi.LETTRE, bx + bw / 2, yb + hb - p(19), PALE);
		} else if (moi && !ch.eu && !CoupDoeil.reste(qui, ch.id)) centre(g, tr("profil.demain"), Suivi.LETTRE, bx + bw / 2, yb + hb - p(19), PALE);
		if (moi && !peut) bouton(g, tr(!ch.eu ? "profil.pasatoi" : ch.la ? "profil.enlever" : "profil.porter"), ch.eu ? ch.la ? null : "coche" : "cadenas", xb + b - m - p(210), yb + (hb - p(50)) / 2, bw, p(50), ch.eu ? ch.la ? 0 : 1 : 2, zone("porter", xb + b - m - p(210), yb + (hb - p(50)) / 2, bw, p(50), () -> porter(z)) && ch.eu);
		if (moi && ch.eu && !ch.la && novice()) centre(g, tr("double.porter"), Suivi.LETTRE, xb + b - m - p(210) + bw / 2, yb + hb - p(19), PALE);
	}

	// ------------------------------------------------------------------ Autres joueurs

	private void joueurs(GuiGraphicsExtractor g, Joueurs q, int x, int y, int w, int h) {
		int bh = p(48);
		Suivi.rect(g, x, y, w, bh, 0xD0050A11); Suivi.encadre(g, x, y, w, bh, Suivi.trait(1), BORD);
		signe(g, "loupe", x + p(28), y + bh / 2, 24, SIGNE);
		int l = cherche.isEmpty() ? 0 : texte(g, cherche, Suivi.BUT, x + p(54), y + bh / 2, CLAIR);
		if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, x + p(54) + l + (l > 0 ? p(3) : -p(4)), y + p(13), Suivi.trait(2), bh - p(26), SIGNE);
		if (l == 0) texte(g, tr("profil.ecris"), Suivi.BUT, x + p(54), y + bh / 2, PALE);
		String s = tr("profil.enligne", q.ici, q.tout);
		droite(g, s, Suivi.FIN, x + w - p(20), y + bh / 2, DOUX);
		if (q.pages > 1) {
			String t = tr("profil.page", q.page + 1, q.pages);
			int a = x + w - p(44) - large(s, Suivi.FIN), tl = large(t, Suivi.FIN);
			signe(g, "fleche", a - p(12), y + bh / 2, 18, q.page + 1 >= q.pages ? GRIS : zone("suite", a - p(28), y + p(6), p(34), p(36), () -> tourner(1)) ? CLAIR : SIGNE);
			droite(g, t, Suivi.FIN, a - p(32), y + bh / 2, DOUX);
			signe(g, "retour", a - p(50) - tl, y + bh / 2, 18, q.page == 0 ? GRIS : zone("avant", a - p(66) - tl, y + p(6), p(34), p(36), () -> tourner(-1)) ? CLAIR : SIGNE);
		}
		if (q.l.isEmpty()) { centre(g, tr("profil.personne"), Suivi.BUT, x + w / 2, y + h / 2, PALE); return; }
		int cw = (w - 3 * p(14)) / 4, ch = p(74);
		for (int i = 0; i < q.l.size(); i++) joueur(g, q.l.get(i), x + i % 4 * (cw + p(14)), y + bh + p(16) + i / 4 * (ch + p(11)), cw, ch, true);
	}
}
