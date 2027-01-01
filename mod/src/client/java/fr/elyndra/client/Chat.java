package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.mixin.ChatScreenAccessor;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.jspecify.annotations.Nullable;

/**
 * Le chat façon TERA : ses onglets, son canal, ce qu'on se dit avec le serveur (ElyndraCore, Canaux). L'écran où l'on écrit : {@link EcranChat}.
 *
 * Les lignes restent celles du jeu. Le serveur ne nous envoie que ce que ce joueur a le droit de lire, et glisse dans la ligne elle-même son canal et son auteur
 * (« insertion » du texte) : une ligne ne peut pas être prise pour une autre. Sans ces marques, c'est le jeu ou le serveur qui parle : onglet Système.
 * Ce qui part : un canal, un texte, un pseudo, un numéro de case. Le canal part avec le texte ; le serveur revérifie tout.
 */
public final class Chat {
	private Chat() {}

	enum Canal {
		GENERAL(0xFFFFFFFF, "/gen "), PROCHE(0xFFFFD9A0, "/pr "), GROUPE(0xFF7FB8FF, "/g "), VILLE(0xFF8FE08A, "/vi "), COMMERCE(0xFFFFC65C, "/com "), PRIVE(0xFFFF9EDB, "/r "), EQUIPE(0xFF9FE4FF, "/eq ");
		final int couleur;
		final String court;
		Canal(int c, String court) { couleur = c; this.court = court; }
		String id() { return name().toLowerCase(java.util.Locale.ROOT); }
		String nom() { return tr("canal." + id()); }
	}
	enum Onglet {
		TOUT(0xFFE0B85C), GROUPE(0xFF7FB8FF), VILLE(0xFF8FE08A), PRIVE(0xFFFF9EDB), SYSTEME(0xFFB9CBDB);
		final int couleur;
		Onglet(int c) { couleur = c; }
		String nom() { return tr("onglet." + name().toLowerCase(java.util.Locale.ROOT)); }
	}
	/** Ce que le serveur dit d'une ligne. Pour un message privé, qui : l'autre, que je l'aie écrit (envoye) ou reçu. */
	record Marque(Canal canal, UUID qui, String nom, boolean envoye) {}
	record Qui(UUID id, String nom) {}
	/** la : en jeu, à ce que j'ai le droit de savoir ; ami : 1 déjà, 2 demande partie ; mots : il m'a écrit en privé il y a peu. */
	record Fiche(UUID id, String nom, boolean la, int ami, boolean bloque, boolean avec, boolean mots) {}
	record Mots(Fiche de, List<String> lignes) {}

	private static final String MARQUE = "elyndra:c/", NOM = "elyndra:j/";
	private static Onglet onglet = Onglet.TOUT;
	private static Canal canal = Canal.GENERAL;
	private static @Nullable Qui cible;                                    // à qui part un message privé
	private static boolean groupe, lecture, salue;
	/** Gelé par l'équipe : un seul canal, le sien. */
	private static boolean gele;
	/** Pour l'équipe : les joueurs gelés en jeu, et celui à qui on répond. */
	private static List<String> geles = List.of();
	private static String cibleGele = "";
	/** Ceux que j'ai bloqués : leurs lignes disparaissent, les anciennes aussi. */
	private static java.util.Set<String> bloques = java.util.Set.of();
	private static String ville = "", mot = "";
	private static long motFin;
	private static final int[] nonLus = new int[Onglet.values().length];
	private static @Nullable Fiche fiche;
	private static @Nullable Mots mots;
	private static int ignores;

	static String tr(String k, Object... a) { return Component.translatable("elyndra.chat." + k, a).getString(); }

	// ------------------------------------------------------------------ état

	/** Le serveur connaît nos canaux, et le joueur n'a pas préféré le chat du jeu. */
	public static boolean actif() { return ClientPlayNetworking.canSend(Serveur.Parole.TYPE) && Interface.option("tchat", 0); }
	static Onglet onglet() { return onglet; }
	static Canal canal() { return canal; }
	static @Nullable Qui cible() { return cible; }
	static int nonLus(Onglet o) { return nonLus[o.ordinal()]; }
	static boolean lecture() { return lecture; }
	static String ville() { return ville; }
	static @Nullable Fiche fiche() { return fiche; }
	static @Nullable Mots mots() { return mots; }
	static void oublierFiche() { fiche = null; mots = null; }
	static String mot() { return Echange.maintenant() < motFin ? mot : ""; }
	static void dire(String s) { mot = s; motFin = Echange.maintenant() + 4500; }
	static boolean ouvert(Canal c) { return gele ? c == Canal.EQUIPE : c == Canal.EQUIPE ? !geles.isEmpty() : c == Canal.GROUPE ? groupe : c != Canal.VILLE || !ville.isEmpty(); }
	static boolean gele() { return gele; }
	static String cibleGele() { return cibleGele; }
	static boolean estGele(String nom) { return geles.contains(nom); }
	static void repondreA(String nom) { cibleGele = nom; canal = Canal.EQUIPE; }

	static void choisir(Canal c) {
		if (gele) { canal = Canal.EQUIPE; if (c != Canal.EQUIPE) dire(tr("aide.gele")); return; }
		if (!ouvert(c)) { dire(tr(c == Canal.GROUPE ? "pas_de_groupe" : c == Canal.VILLE ? "pas_de_ville" : "pas_de_gele")); return; }
		boolean neuf = c != canal;
		canal = c;
		if (neuf) Minecraft.getInstance().getNarrator().saySystemNow(tr("narrateur", c.nom()));
	}
	static void ecrireA(Qui q) { if (gele) { choisir(Canal.PRIVE); return; } cible = q; canal = Canal.PRIVE; }
	/** Le canal d'après, parmi ceux où l'on peut parler. */
	static void suivant(int sens) {
		Canal[] l = Canal.values();
		for (int i = 1; i <= l.length; i++) {
			Canal c = l[Math.floorMod(canal.ordinal() + i * sens, l.length)];
			if (ouvert(c) && (c != Canal.PRIVE || cible != null)) { choisir(c); return; }
		}
	}
	/** Un onglet : on n'y lit que lui, et on y parle. « Tout » et « Système » ne changent pas le canal : la couleur du champ dit toujours où l'on parle. */
	static void choisir(Onglet o) {
		onglet = o;
		lu();
		if (!gele) {
		if (o == Onglet.GROUPE && groupe) choisir(Canal.GROUPE);
		if (o == Onglet.VILLE && !ville.isEmpty()) choisir(Canal.VILLE);
		if (o == Onglet.PRIVE && cible != null) choisir(Canal.PRIVE);
		}
		Minecraft.getInstance().gui.hud.getChat().rescaleChat();
	}
	/** Le chat est ouvert sur cet onglet : ce qu'il montre est lu. */
	static void lu() {
		if (onglet == Onglet.TOUT) java.util.Arrays.fill(nonLus, 0);
		nonLus[onglet.ordinal()] = 0;
	}

	static void oublier() {
		boolean refaire = onglet != Onglet.TOUT;
		onglet = Onglet.TOUT; canal = Canal.GENERAL; cible = null; groupe = lecture = salue = gele = false; geles = List.of(); cibleGele = ""; bloques = java.util.Set.of(); ville = mot = ""; motFin = 0;
		java.util.Arrays.fill(nonLus, 0);
		oublierFiche();
		vus.clear();
		if (refaire && Minecraft.getInstance().gui != null) Minecraft.getInstance().gui.hud.getChat().rescaleChat();
	}

	static void tic() {
		if (!salue && ClientPlayNetworking.canSend(Serveur.Parole.TYPE)) { salue = true; envoyer(demande("salut")); }
		if (onglet != Onglet.TOUT && !actif()) choisir(Onglet.TOUT);
		ChatLignes.verifier();
	}

	// ------------------------------------------------------------------ lignes

	/** De quel canal et de qui est cette ligne ; nul : le serveur ou le jeu. */
	static @Nullable Marque marque(Component c) {
		return c.visit((s, t) -> s.getInsertion() != null && s.getInsertion().startsWith(MARQUE) ? Optional.ofNullable(lire(s.getInsertion())) : Optional.<Marque>empty(), Style.EMPTY).orElse(null);
	}
	private static @Nullable Marque lire(String s) {
		String[] m = s.substring(MARQUE.length()).split("/");
		try { return m.length < 3 || !m[2].matches("[\\w.*]{1,20}") ? null : new Marque(Canal.valueOf(m[0].toUpperCase(java.util.Locale.ROOT)), UUID.fromString(m[1]), m[2], m.length > 3 && m[3].equals("1")); }
		catch (IllegalArgumentException e) { return null; }
	}
	/** Le pseudo sous la souris, si c'en est un. */
	static @Nullable Qui pseudo(@Nullable Style s) {
		if (s == null || s.getInsertion() == null || !s.getInsertion().startsWith(NOM)) return null;
		String[] m = s.getInsertion().substring(NOM.length()).split("/");
		try { return m.length != 2 || !m[1].matches("[\\w.*]{1,20}") ? null : new Qui(UUID.fromString(m[0]), m[1]); } catch (IllegalArgumentException e) { return null; }
	}
	// ---- « @Pseudo » : tout se passe ici, le message reste un texte comme un autre
	private static final java.util.regex.Pattern APPEL = java.util.regex.Pattern.compile("(?<![\\w@.])@([\\w.*]{2,20})");
	private static final java.util.Map<String, Qui> vus = new java.util.HashMap<>();
	private static List<Qui> essai = List.of();
	private static long sonne;
	/** Ceux que la liste des joueurs montre. Un joueur caché n'y est pas. */
	static List<Qui> presents() {
		List<Qui> l = new ArrayList<>(essai);
		var c = Minecraft.getInstance().getConnection();
		if (c != null) for (var p : c.getListedOnlinePlayers()) if (p.getProfile().name().matches("[\\w.*]{2,20}")) l.add(new Qui(p.getProfile().id(), p.getProfile().name()));
		l.sort(java.util.Comparator.comparing(q -> q.nom.toLowerCase(java.util.Locale.ROOT)));
		return l;
	}
	/** Un joueur tagué : où c'est écrit, et qui. */
	record Appel(int debut, int fin, Qui qui) {}
	static List<Appel> appels(String t) {
		if (t.indexOf('@') < 0) return List.of();
		List<Appel> l = new ArrayList<>();
		var m = APPEL.matcher(t);
		boolean lus = false;
		while (m.find()) {
			if (!lus) { lus = true; if (vus.size() > 2000) vus.clear(); for (Qui q : presents()) vus.put(q.nom.toLowerCase(java.util.Locale.ROOT), q); }      // gardés : le tag reste quand il est parti
			String n = m.group(1).toLowerCase(java.util.Locale.ROOT);
			while (n.endsWith(".") && !vus.containsKey(n)) n = n.substring(0, n.length() - 1);
			if (vus.containsKey(n)) l.add(new Appel(m.start(), m.start() + 1 + n.length(), vus.get(n)));
		}
		return l;
	}
	static boolean moi(Qui q) { var p = Minecraft.getInstance().player; return p != null && q.id.equals(p.getUUID()); }
	static String marqueDe(Qui q) { return NOM + q.id + "/" + q.nom; }
	/** On m'a tagué : un son doux, une fois toutes les trois secondes au plus. */
	private static void appele(GuiMessage m, Marque q) {
		if (q.canal == Canal.EQUIPE || q.envoye || moi(new Qui(q.qui, q.nom)) || bloques.contains(q.qui.toString()) || appels(m.content().getString()).stream().noneMatch(a -> moi(a.qui))) return;
		appelsRecus++;
		if (Echange.maintenant() - sonne < 3000) return;
		sonne = Echange.maintenant();
		Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, 1.3F, 1.0F));
	}
	private static int appelsRecus;
	/** Pour les essais. */
	public static int appelsRecus() { return appelsRecus; }
	public static void essaiJoueurs(java.util.Map<UUID, String> l) { essai = l.entrySet().stream().map(x -> new Qui(x.getKey(), x.getValue())).toList(); }

	/** Ce texte est une de nos marques : Maj + clic ne doit pas l'écrire dans le champ. */
	static boolean aNous(@Nullable String insertion) { return insertion != null && (insertion.startsWith(MARQUE) || insertion.startsWith(NOM) || insertion.startsWith(ChatLignes.RANG)); }

	private static Onglet rayon(GuiMessage m, @Nullable Marque q) {
		if (q == null) return m.source() == GuiMessageSource.PLAYER ? Onglet.TOUT : Onglet.SYSTEME;
		return switch (q.canal) { case GROUPE -> Onglet.GROUPE; case VILLE -> Onglet.VILLE; case PRIVE -> Onglet.PRIVE; default -> Onglet.TOUT; };
	}
	/** Ce que dit l'équipe à un gelé, ou lui à elle, se voit dans tous les onglets. */
	public static boolean montre(GuiMessage m) {
		if (onglet == Onglet.TOUT && bloques.isEmpty()) return true;
		Marque q = marque(m.content());
		if (q != null && q.canal == Canal.EQUIPE) return true;
		return (q == null || !bloques.contains(q.qui.toString())) && (onglet == Onglet.TOUT || rayon(m, q) == onglet);
	}

	public static void neuve(GuiMessage m) {
		Marque q = marque(m.content());
		if (q == null) return;
		appele(m, q);
		Onglet o = rayon(m, q);
		if (q.canal == Canal.EQUIPE) { if (geles.contains(q.nom) && (cibleGele.isEmpty() || canal != Canal.EQUIPE)) cibleGele = q.nom; return; }
		if (q.canal == Canal.PRIVE) { if (cible == null || canal != Canal.PRIVE) cible = new Qui(q.qui, q.nom); if (q.envoye) return; }      // sinon : on est en train d'écrire à quelqu'un d'autre
		else if (Minecraft.getInstance().player != null && q.qui.equals(Minecraft.getInstance().player.getUUID())) return;
		if (o == Onglet.TOUT || Minecraft.getInstance().gui.screen() instanceof EcranChat && (onglet == o || onglet == Onglet.TOUT)) return;
		nonLus[o.ordinal()]++;
	}

	// ------------------------------------------------------------------ le serveur

	private static JsonObject demande(String a) { JsonObject o = new JsonObject(); o.addProperty("a", a); return o; }
	private static void envoyer(JsonObject o) { if (ClientPlayNetworking.canSend(Serveur.Parole.TYPE)) ClientPlayNetworking.send(new Serveur.Parole(o.toString().getBytes(StandardCharsets.UTF_8))); }

	/** Vrai s'il est parti. Le Général n'y passe pas : c'est le chat signé du jeu. */
	static boolean parler(String texte) {
		if (canal == Canal.PRIVE && cible == null) { dire(tr("a_qui")); return false; }
		JsonObject o = demande("dire");
		o.addProperty("c", canal.id());
		if (canal == Canal.PRIVE) o.addProperty("q", cible.nom);
		if (canal == Canal.EQUIPE && !gele) o.addProperty("q", cibleGele);
		o.addProperty("t", texte);
		envoyer(o);
		return true;
	}
	static void demanderQui(UUID u) { fiche = null; mots = null; JsonObject o = demande("qui"); o.addProperty("u", u.toString()); envoyer(o); }
	static void faire(String quoi, UUID u) { JsonObject o = demande("faire"); o.addProperty("q", quoi); o.addProperty("u", u.toString()); envoyer(o); }
	static void signaler(UUID u, boolean ok) { JsonObject o = demande("signaler"); o.addProperty("u", u.toString()); o.addProperty("ok", ok); envoyer(o); }

	public static void recevoir(byte[] m) {
		try {
			JsonObject o = JsonParser.parseString(new String(m, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.has("e")) {
				JsonObject e = o.getAsJsonObject("e");
				boolean g = e.get("g").getAsBoolean(), l = e.get("l").getAsBoolean();
				String v = court(e.get("v").getAsString(), 60);
				boolean z = e.has("z") && e.get("z").getAsBoolean();
				List<String> f = new ArrayList<>();
				if (e.has("f")) for (var x : e.getAsJsonArray("f")) if (f.size() < 50 && x.getAsString().matches("[\\w.*]{1,20}")) f.add(x.getAsString());
				groupe = g; ville = v; lecture = l; geles = List.copyOf(f);
				if (!geles.contains(cibleGele)) cibleGele = geles.isEmpty() ? "" : geles.getFirst();
				if (z && !gele) { gele = true; canal = Canal.EQUIPE; }
				else if (!z && gele) { gele = false; canal = Canal.GENERAL; }
				if (!ouvert(canal)) { canal = Canal.GENERAL; dire(tr("revenu")); }       // plus de groupe : on ne parle pas dans le vide sans le savoir
			} else if (o.has("m")) dire(court(o.get("m").getAsString(), 200));
			else if (o.has("b")) {
				java.util.Set<String> b = new java.util.HashSet<>();
				for (var x : o.getAsJsonArray("b")) if (b.size() < 500) b.add(UUID.fromString(x.getAsString()).toString());
				if (!b.equals(bloques)) { bloques = b; Minecraft.getInstance().gui.hud.getChat().rescaleChat(); }
			}
			else if (o.has("q")) fiche = fiche(o.getAsJsonObject("q"));
			else if (o.has("s")) {
				Fiche f = fiche(o.getAsJsonObject("s"));
				JsonArray a = o.getAsJsonObject("s").getAsJsonArray("l");
				List<String> l = new ArrayList<>();
				for (int i = 0; i < Math.min(a.size(), 20); i++) l.add((a.get(i).getAsJsonArray().get(0).getAsBoolean() ? tr("moi") : f.nom) + " » " + court(a.get(i).getAsJsonArray().get(1).getAsString(), 400));
				mots = new Mots(f, l);
			} else throw new IllegalStateException("genre");
		} catch (RuntimeException | StackOverflowError e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Chat : message ignoré ({})", e.toString()); }
	}
	private static Fiche fiche(JsonObject o) {
		String n = o.get("n").getAsString();
		if (!n.matches("[\\w.*]{1,20}")) throw new IllegalStateException("pseudo");
		return new Fiche(UUID.fromString(o.get("u").getAsString()), n, o.get("la").getAsBoolean(), Math.clamp(o.get("ami").getAsInt(), 0, 2), o.get("bloque").getAsBoolean(), o.get("avec").getAsBoolean(), o.get("mots").getAsBoolean());
	}
	private static String court(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }

	// ------------------------------------------------------------------ écran

	/** L'écran du chat du jeu devient le nôtre. Celui du lit, et ceux d'autres mods, restent comme ils sont. */
	public static @Nullable Screen remplacer(@Nullable Screen s) {
		if (s == null || s.getClass() != ChatScreen.class || !actif()) return s;
		ChatScreenAccessor a = (ChatScreenAccessor) s;
		return new EcranChat(a.elyndra$debut(), a.elyndra$brouillon(), a.elyndra$ferme());
	}

	// ---- chat fermé : ce qu'on a manqué, un refus, et l'onglet s'il ne montre pas tout
	private static final int[] pastille = new int[4];                      // en pixels, vus du module
	static boolean present() { return pastille[2] > 0 && Interface.visible("tchat"); }
	static boolean clic(double x, double y) {
		double[] p = present() ? Interface.vers("tchat", x, y) : null;
		if (p == null) return false;
		double e = Polices.echelle(), a = p[0] * e, b = p[1] * e;
		if (a < pastille[0] || a >= pastille[0] + pastille[2] || b < pastille[1] || b >= pastille[1] + pastille[3]) return false;
		if (nonLus(Onglet.PRIVE) > 0) choisir(Onglet.PRIVE);
		Minecraft.getInstance().gui.setScreen(new ChatScreen("", false));
		return true;
	}

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker d) {
		pastille[2] = 0;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !actif() || Interface.edite() || mc.gui.screen() instanceof ChatScreen || Cinematique.bandes() >= .3) return;
		Suivi.regler();
		Interface.poser(g, "tchat", () -> {
			int e = Polices.echelle(), x = Suivi.p(8), y = (g.guiHeight() - 39) * e, h = Suivi.p(34), n = nonLus(Onglet.PRIVE);
			g.pose().pushMatrix();
			g.pose().scale(1F / e);
			if (!mot().isEmpty()) x += etiquette(g, mot(), null, x, y, h, Tera.REFUS) + Suivi.p(8);
			if (n > 0) {
				int w = etiquette(g, n == 1 ? tr("prive1") : tr("prives", Math.min(n, 99)), "lettre", x, y, h, Canal.PRIVE.couleur);
				pastille[0] = x; pastille[1] = y; pastille[2] = w; pastille[3] = h;
				x += w + Suivi.p(8);
			}
			if (onglet != Onglet.TOUT) etiquette(g, onglet.nom(), null, x, y, h, onglet.couleur);
			g.pose().popMatrix();
		});
	}
	static int etiquette(GuiGraphicsExtractor g, String s, @Nullable String signe, int x, int y, int h, int c) {
		int k = signe == null ? 0 : Suivi.p(26), w = Tera.large(s, Suivi.FIN) + k + Suivi.p(24);
		Suivi.rect(g, x, y, w, h, 0xE6070D15);
		Suivi.encadre(g, x, y, w, h, Suivi.trait(1), 0xB0000000 | c & 0xFFFFFF);
		if (signe != null) Tera.signe(g, signe, x + Suivi.p(22), y + h / 2, 18, c);
		Tera.texte(g, s, Suivi.FIN, x + k + Suivi.p(12), y + h / 2, c);
		return w;
	}

	/** Pour les essais. */
	public static String etat() { return onglet + "|" + canal + "|" + (cible == null ? "" : cible.nom) + "|" + nonLus[Onglet.PRIVE.ordinal()] + "|" + nonLus[Onglet.GROUPE.ordinal()] + "|" + groupe + "|" + ville + "|" + mot() + "|" + gele + "|" + cibleGele; }
	public static double @Nullable [] milieu(String nom) { return Minecraft.getInstance().gui.screen() instanceof EcranChat c ? c.milieu(nom) : null; }
	public static String champ() { return Minecraft.getInstance().gui.screen() instanceof EcranChat c ? c.texte() : ""; }
	/** Où se trouve un pseudo dans les lignes montrées, à l'écran. */
	public static double @Nullable [] pseudo(String nom) { return Minecraft.getInstance().gui.screen() instanceof EcranChat c ? c.chercher(nom) : null; }
	public static double @Nullable [] pastille() { double e = Polices.echelle(); return present() ? Interface.surEcran("tchat", (pastille[0] + pastille[2] / 2.0) / e, (pastille[1] + pastille[3] / 2.0) / e) : null; }
	public static double @Nullable [] objet() { return Minecraft.getInstance().gui.screen() instanceof EcranChat c ? c.objet() : null; }
	public static int ignores() { return ignores; }
}
