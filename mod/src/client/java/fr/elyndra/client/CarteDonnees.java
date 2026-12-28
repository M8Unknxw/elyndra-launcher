package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import org.jspecify.annotations.Nullable;

/**
 * Ce que la carte sait : les lieux, les quêtes et le groupe envoyés par le serveur d'Elyndra (canal elyndra:carte, du JSON), plus les repères que le joueur pose lui-même.
 * Le serveur choisit ce qu'il dit ; ici, tout est borné et nettoyé avant d'être gardé. Rien ne vient des créatures ou des joueurs vus par le jeu.
 */
public final class CarteDonnees {
	/** genre : les groupes de la grande carte. */
	enum Genre { QUETE, LIEU, DONJON, VILLE, VELIKA, GROUPE, REPERE }

	/** monde vide : on ne sait pas où, ou pas dans ce monde. niveau : demandé pour entrer (0 : aucun). */
	record Point(String cle, Genre genre, String icone, String monde, double x, double z, String nom, String sous, String texte, int niveau) {
		boolean place() { return !monde.isEmpty(); }
	}
	record Monde(String cle, String nom) {}
	/** Un membre du groupe : sa place d'avant et celle d'après, pour glisser de l'une à l'autre en une seconde. */
	private static final class Ami { final String nom; double x, z, x0, z0; long a; boolean la; Ami(String nom) { this.nom = nom; } }
	/** Un membre du groupe montre un endroit. */
	record Signal(String qui, String monde, int x, int z, long a) {}

	private static final int LIEUX_MAX = 500, REPERES_MAX = 40;
	static final int NOM_MAX = 28;
	private static final long SIGNAL_NS = 45_000_000_000L;
	/** Les images du mod (textures/gui/sprites/carte). Une icône inconnue devient une étoile. */
	private static final Set<String> ICONES = Set.of("repere", "velika", "marche", "forge", "taverne", "cuisine", "ferme", "mine", "garde", "voyage", "statue", "meubles", "botte", "donjon",
		"cles", "pieces", "montures", "insectes", "journal", "ville", "capitale", "rejoindre", "voies", "duel", "amis", "monstres");

	private static boolean elyndra, scene, recu;
	private static List<Monde> mondes = List.of();
	private static List<Point> lieux = List.of(), quetes = List.of();
	private static final Map<String, Ami> amis = new java.util.LinkedHashMap<>();
	private static String monde = "", zone = "";
	private static boolean sansPvp;
	private static @Nullable Signal signal;
	private static @Nullable List<Point> reperes;
	private static String guide = "";
	static int version;                                                 // change avec les listes

	private CarteDonnees() {}

	// ------------------------------------------------------------------ réception

	/** Arrivée sur un serveur : on n'écoute que celui d'Elyndra. */
	public static void arriver(boolean surElyndra) { oublier(); elyndra = surElyndra; }

	private static volatile boolean parti;
	/** Départ. Ce signal vient parfois du fil du réseau, et Minecraft jette alors les tâches qu'on lui confie : on le note, et le prochain tic range tout, sur le fil d'affichage. */
	static void partir() { parti = true; }
	static void ranger() { if (parti) oublier(); }

	static void oublier() {
		parti = false;
		elyndra = scene = recu = sansPvp = false;
		mondes = List.of();
		lieux = quetes = List.of();
		amis.clear();
		monde = zone = guide = "";
		signal = null;
		version++;
		CarteTerrain.oublier();
		CarteVerre.oublier();
	}

	/** Un message du serveur. Abîmé, il est laissé de côté en entier : ce qu'on savait reste. */
	public static void recevoir(byte[] b) {
		if (!elyndra || b.length < 2) return;
		try {
			JsonObject o = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.has("l") && o.has("m")) lireLieux(o);
			if (o.has("e")) lireEtat(o.getAsJsonArray("e"));
			if (o.has("q")) lireQuetes(o.getAsJsonArray("q"));
			if (o.has("g")) lireGroupe(o.getAsJsonArray("g"));
			if (o.has("s")) lireSignal(o.getAsJsonArray("s"));
		} catch (RuntimeException | StackOverflowError e) { ElyndraClient.LOG.warn("Carte : message illisible ({})", e.getClass().getSimpleName()); }
	}

	private static void lireLieux(JsonObject o) {
		List<Monde> m = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("m")) {
			if (m.size() >= 8) break;
			JsonArray a = e.getAsJsonArray();
			String cle = a.get(0).getAsString();
			if (cle.matches("[A-Za-z0-9_-]{1,40}")) m.add(new Monde(cle, mot(a.get(1), 24)));
		}
		List<Point> l = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("l")) {
			if (l.size() >= LIEUX_MAX) break;
			JsonArray a = e.getAsJsonArray();
			int g = a.get(1).getAsInt(), k = a.get(3).getAsInt();
			if (g < 0 || g > 3 || k < 0 || k >= m.size() || !bon(a.get(4)) || !bon(a.get(5))) continue;
			String nom = mot(a.get(6), 60);
			if (nom.isEmpty()) continue;
			l.add(new Point("l:" + mot(a.get(0), 80), Genre.values()[g + 1], icone(a.get(2).getAsString()), m.get(k).cle, a.get(4).getAsInt() + .5, a.get(5).getAsInt() + .5, nom, mot(a.get(7), 80), mot(a.get(8), 400), Math.clamp(a.get(9).getAsInt(), 0, 200)));
		}
		mondes = List.copyOf(m);
		lieux = List.copyOf(l);
		version++;
	}

	private static void lireEtat(JsonArray a) {
		String m = a.get(0).getAsString();
		boolean p = a.get(2).getAsInt() == 1, s = a.get(3).getAsInt() == 1;
		String z = mot(a.get(1), 40);
		if (!m.isEmpty() && !m.matches("[A-Za-z0-9_-]{1,40}")) return;
		if (!m.equals(monde)) { amis.clear(); signal = null; quetes = List.of(); version++; }           // leurs places étaient dans l'autre monde
		monde = m;
		zone = z;
		sansPvp = p;
		scene = s;
		recu = true;
	}

	private static void lireQuetes(JsonArray q) {
		List<Point> l = new ArrayList<>();
		for (JsonElement e : q) {
			if (l.size() >= 5) break;
			JsonArray a = e.getAsJsonArray();
			boolean la = a.size() >= 7 && bon(a.get(5)) && bon(a.get(6));
			l.add(new Point("q:" + mot(a.get(0), 80), Genre.QUETE, "journal", la ? ici() : "", la ? a.get(5).getAsInt() + .5 : 0, la ? a.get(6).getAsInt() + .5 : 0, mot(a.get(1), 60), "", mot(a.get(2), 300), 0));
		}
		quetes = List.copyOf(l);
		version++;
	}

	private static void lireGroupe(JsonArray g) {
		Map<String, Ami> neuf = new java.util.LinkedHashMap<>();
		long t = System.nanoTime();
		for (JsonElement e : g) {
			if (neuf.size() >= 20) break;
			JsonArray a = e.getAsJsonArray();
			String nom = a.get(0).getAsString();
			if (!nom.matches("\\w{1,16}")) continue;
			Ami n = new Ami(nom), v = amis.get(nom);
			n.la = a.size() >= 3 && bon(a.get(1)) && bon(a.get(2));
			if (n.la) {
				n.x = a.get(1).getAsInt() + .5;
				n.z = a.get(2).getAsInt() + .5;
				double[] o = v != null && v.la ? ou(v, t) : null;
				boolean glisse = o != null && Math.hypot(o[0] - n.x, o[1] - n.z) < 60;      // plus loin : il s'est téléporté
				n.x0 = glisse ? o[0] : n.x;
				n.z0 = glisse ? o[1] : n.z;
				n.a = t;
			}
			neuf.put(nom, n);
		}
		if (!neuf.keySet().equals(amis.keySet())) version++;
		amis.clear();
		amis.putAll(neuf);
	}

	private static double[] ou(Ami a, long t) {
		double k = Math.clamp((t - a.a) / 1.05e9, 0, 1);
		return new double[] { a.x0 + (a.x - a.x0) * k, a.z0 + (a.z - a.z0) * k };
	}

	private static void lireSignal(JsonArray a) {
		String qui = a.get(0).getAsString();
		if (!amis.containsKey(qui) || !bon(a.get(1)) || !bon(a.get(2))) return;
		signal = new Signal(qui, ici(), a.get(1).getAsInt(), a.get(2).getAsInt(), System.nanoTime());
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null) p.playSound(net.minecraft.sounds.SoundEvents.EXPERIENCE_ORB_PICKUP, .5F, 1.4F);
	}

	private static boolean bon(JsonElement e) { double d = e.getAsDouble(); return Math.abs(d) <= 30_000_000 && d == Math.rint(d); }
	private static String icone(String i) { return ICONES.contains(i) ? i : "repere"; }
	private static String mot(JsonElement e, int max) {
		String s = e.getAsString();
		if (s.length() > 4 * max) s = s.substring(0, 4 * max);
		s = s.replaceAll("[\\p{Cntrl}\\p{Cf}\\p{Co}§]", " ").strip();
		return s.length() > max ? s.substring(0, max) : s;
	}

	// ------------------------------------------------------------------ lecture

	/** Le serveur d'Elyndra a parlé, et aucune scène n'occupe l'écran. */
	static boolean active() { return elyndra && recu && !parti; }
	static boolean scene() { return scene; }
	static List<Monde> mondes() { return mondes; }
	static boolean sansPvp() { return sansPvp; }
	static String zone() { return zone; }
	/** Le monde dessiné où se tient le joueur, ou vide (l'intérieur d'un donjon, un monde que le site ne montre pas). */
	static String monde() { return monde; }
	/** Le monde où il se tient, même s'il n'est pas dessiné : « . » veut dire « ici, sans carte ». */
	static String ici() { return monde.isEmpty() ? "." : monde; }
	static List<Point> lieux() { return lieux; }
	static List<Point> quetes() { return quetes; }
	static boolean groupe() { return !amis.isEmpty(); }

	/** Les membres du groupe, là où ils sont à cet instant. */
	static List<Point> amis() {
		List<Point> l = new ArrayList<>();
		long t = System.nanoTime();
		for (Ami a : amis.values()) {
			double[] o = a.la ? ou(a, t) : new double[2];
			l.add(new Point("g:" + a.nom, Genre.GROUPE, "amis", a.la ? ici() : "", o[0], o[1], a.nom, "", "", 0));
		}
		return l;
	}

	static @Nullable Signal signal() {
		if (signal != null && System.nanoTime() - signal.a > SIGNAL_NS) signal = null;
		return signal;
	}

	static @Nullable Point trouver(String cle) {
		if (cle.isEmpty()) return null;
		for (List<Point> l : List.of(quetes, lieux, amis(), reperes())) for (Point p : l) if (p.cle.equals(cle)) return p;
		return null;
	}

	// ------------------------------------------------------------------ le guide

	static @Nullable Point guide() { return trouver(guide); }
	static boolean guide(Point p) { return p.cle.equals(guide); }
	static void guider(@Nullable Point p) { guide = p == null ? "" : p.cle; }

	/** Arrivé : le guide s'arrête tout seul. */
	static void tic(LocalPlayer p) {
		Point g = guide();
		if (g != null && g.genre != Genre.GROUPE && g.monde.equals(ici()) && Math.hypot(g.x - p.getX(), g.z - p.getZ()) < 6) guide = "";
	}

	// ------------------------------------------------------------------ les repères du joueur (config/elyndra-reperes.json) : à lui seul, jamais envoyés

	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-reperes.json"); }

	static List<Point> reperes() {
		if (reperes != null) return reperes;
		List<Point> l = new ArrayList<>();
		try {
			Path f = fichier();
			if (Files.isRegularFile(f) && Files.size(f) < 64 << 10) for (JsonElement e : JsonParser.parseString(Files.readString(f)).getAsJsonArray()) {
				JsonArray a = e.getAsJsonArray();
				String m = a.get(1).getAsString();
				if (l.size() < REPERES_MAX && m.matches("[A-Za-z0-9_-]{1,40}") && bon(a.get(2)) && bon(a.get(3))) l.add(repere(a.get(0).getAsInt(), m, a.get(2).getAsInt(), a.get(3).getAsInt(), mot(a.get(4), NOM_MAX)));
			}
		} catch (Exception e) { ElyndraClient.LOG.warn("Repères illisibles : {}", e.toString()); }
		return reperes = l;
	}

	private static Point repere(int n, String monde, int x, int z, String nom) { return new Point("r:" + n, Genre.REPERE, "repere", monde, x + .5, z + .5, nom, "", "", 0); }

	static @Nullable Point poserRepere(String monde, double x, double z, String nom) {
		List<Point> l = reperes();
		if (l.size() >= REPERES_MAX || monde.isEmpty()) return null;
		int n = 1;
		for (Point p : l) n = Math.max(n, Integer.parseInt(p.cle.substring(2)) + 1);
		Point p = repere(n, monde, (int) Math.floor(x), (int) Math.floor(z), nom);
		l.add(p);
		ecrire();
		return p;
	}

	static void renommer(Point p, String nom) {
		List<Point> l = reperes();
		for (int i = 0; i < l.size(); i++) if (l.get(i).cle.equals(p.cle)) l.set(i, repere(Integer.parseInt(p.cle.substring(2)), p.monde, (int) Math.floor(p.x), (int) Math.floor(p.z), nom));
		ecrire();
	}

	static void retirer(Point p) { reperes().removeIf(x -> x.cle.equals(p.cle)); ecrire(); }

	private static void ecrire() {
		version++;
		JsonArray l = new JsonArray();
		for (Point p : reperes()) {
			JsonArray a = new JsonArray();
			a.add(Integer.parseInt(p.cle.substring(2)));
			a.add(p.monde);
			a.add((int) Math.floor(p.x));
			a.add((int) Math.floor(p.z));
			a.add(p.nom);
			l.add(a);
		}
		try { Files.createDirectories(fichier().getParent()); Files.writeString(fichier(), l.toString()); }
		catch (Exception e) { ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra-reperes.json : {}", e.toString()); }
	}
}
