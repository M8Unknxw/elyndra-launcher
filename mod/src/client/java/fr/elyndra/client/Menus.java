package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.InflaterInputStream;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * Les menus façon TERA que le serveur ouvre (ElyndraCore, MenuMod). Il envoie les données, on les dessine, on renvoie des demandes : il revérifie tout.
 * À l'arrivée, on lui dit les menus qu'on sait dessiner ; pour les autres, il garde ses anciennes fenêtres.
 */
public final class Menus {
	static final int OCTETS_MAX = 256 << 10, CLAIR_MAX = 1 << 20;
	private static final Map<String, Function<JsonObject, EcranMenu>> ECRANS = new LinkedHashMap<>();
	static {
		ECRANS.put("grimoire", EcranGrimoire::new);
		ECRANS.put("amis", EcranAmis::new);
		ECRANS.put("compagnons", EcranCompagnons::new);
		ECRANS.put("forge", EcranForge::new);
		ECRANS.put("enchanteur", EcranEnchanteur::new);
		ECRANS.put("profil", EcranProfil::new);
		ECRANS.put("ville", EcranVille::new);
		ECRANS.put("activites", EcranActivites::new);
		ECRANS.put("marchand", EcranMarchand::new);
		ECRANS.put("echoppe", EcranEchoppe::new);
		ECRANS.put("banque", EcranBanque::new);
		ECRANS.put("courrier", EcranCourrier::new);
		ECRANS.put("apparence", EcranApparence::new);
		ECRANS.put("voyages", EcranVoyages::new);
		ECRANS.put("voie", EcranVoie::new);
		ECRANS.put("cadeau", EcranCadeau::new);
		ECRANS.put("coffre", EcranCoffre::new);
		ECRANS.put("ouverture", EcranOuverture::new);
		ECRANS.put("fenetre", EcranFenetre::new);
		ECRANS.put("aventuriers", EcranAnnonces::new);
		ECRANS.put("dialogue", EcranDialogue::new);
		ECRANS.put("retour", EcranRetour::new);
	}
	private static int ignores;

	private Menus() {}

	/** Pour les essais : messages ignorés ; le menu ouvert ; où est un bouton ; ce que le menu dit de lui. */
	public static int ignores() { return ignores; }
	public static String ouvert() { return Minecraft.getInstance().gui.screen() instanceof EcranMenu m ? m.menu : ""; }
	/** Pour les essais : où en est la conversation affichée. */
	public static String dialogue() { return Minecraft.getInstance().gui.screen() instanceof EcranDialogue e ? e.essai() : "|||||||||"; }
	/** Pour les essais : celui qui tient la fenêtre ouverte. */
	public static String personne() { return net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof EcranMenu e && e.personne != null ? e.personne.essai() : "|||0|0.00"; }
	public static double @Nullable [] milieu(String nom) { return Minecraft.getInstance().gui.screen() instanceof EcranMenu m ? m.milieu(nom) : null; }
	/** Pour les essais : { ombre montrée, vraies couleurs } dans la garde-robe ; un instant figé (négatif : le vrai) ; un autre jour ; le fichier relu ; ce qui reste en mémoire, et le coût. */
	public static double @Nullable [] ombre() { return Minecraft.getInstance().gui.screen() instanceof EcranProfil e ? e.essaiOmbre() : null; }
	public static void ombreFigee(double vrai, double reflet) { EcranProfil.essaiVrai = vrai; EcranProfil.essaiReflet = reflet; }
	public static void ombreAiles(long quand) { Habits.essaiBattement = quand; }
	public static void ombreJour(int plus) { CoupDoeil.jour = () -> java.time.LocalDate.now().plusDays(plus); }
	public static void ombreRelire() { CoupDoeil.relire(); }
	public static boolean ombreGardee() { return Ombre.garde() || Dessins.lueurs() > 0; }
	public static double ombreCout() { double u = Ombre.dessins == 0 ? 0 : Ombre.temps / 1000.0 / Ombre.dessins; Ombre.dessins = Ombre.temps = 0; return u; }
	/** Pour les essais : le modèle en relief à l'écran (Modele3D.essai), son coût, ce qui reste en mémoire. */
	public static double @Nullable [] modele3d() { return Modele3D.essai(); }
	public static void modele3dTourner(double tour, double pente) { Modele3D.essaiTourner(tour, pente); }
	public static void modele3dNouveau() { Modele3D.essaiNouveau(); }
	public static boolean modele3dGarde() { return Vitrine3D.garde(); }
	/** Temps moyen d'un dessin, en microsecondes, depuis la dernière fois. */
	public static double modele3dCout() { double c = Vitrine3D.dessins == 0 ? 0 : Vitrine3D.temps / 1000.0 / Vitrine3D.dessins; Vitrine3D.temps = Vitrine3D.dessins = 0; return c; }
	/** Pour les essais : l'ouverture d'un coffre à clé, figée à cet instant, en ms (négatif : le vrai temps). */
	public static void ouvertureFigee(double t) { EcranOuverture.essai = t; }
	/** Pour les essais : les fiches du tableau d'annonces, figées à cet instant ; et le temps moyen d'un dessin, en microsecondes. */
	public static void annoncesFigees(long t) { EcranAnnonces.essai = t; }
	public static double annoncesCout() { double c = EcranAnnonces.dessins == 0 ? 0 : EcranAnnonces.temps / 1000.0 / EcranAnnonces.dessins; EcranAnnonces.temps = EcranAnnonces.dessins = 0; return c; }
	public static String[] connus() { return ECRANS.keySet().toArray(String[]::new); }

	/** La vraie fenêtre d'un coffre que le serveur vient d'annoncer (banque, coffre trouvé, sacoche) se glisse sous notre dessin ; toutes les autres restent comme elles sont. */
	public static net.minecraft.client.gui.screens.@Nullable Screen habiller(net.minecraft.client.gui.screens.@Nullable Screen s) { return EcranFenetre.remplacer(EcranBanque.remplacer(succes(s))); }
	/** L'écran des succès du jeu de base (touche L, menu Échap) : sur Elyndra, ce sont les nôtres. Le serveur ouvre la page. */
	private static net.minecraft.client.gui.screens.@Nullable Screen succes(net.minecraft.client.gui.screens.@Nullable Screen s) {
		if (!salue || !(s instanceof net.minecraft.client.gui.screens.advancements.AdvancementsScreen)) return s;
		var c = Minecraft.getInstance().getConnection();
		if (c != null) c.sendCommand("succes");
		return null;
	}
	/** Sur Elyndra, les succès du jeu de base ne surgissent plus. Ceux d'un autre pack restent. */
	public static boolean taire(Identifier succes) { return salue && succes.getNamespace().equals("minecraft"); }

	/** Le personnage renvoyé dans le même monde, et bien vivant (sa peau a changé) : le menu ouvert reste. Jamais pour une mort, un voyage ou une arrivée. */
	public static boolean reste(net.minecraft.client.multiplayer.ClientLevel monde) {
		Minecraft mc = Minecraft.getInstance();
		return mc.gui.screen() instanceof EcranMenu && mc.player != null && !mc.player.isDeadOrDying() && mc.player.level() == monde;
	}

	private static boolean salue;
	static void oublier() { salue = false; }
	/** Dès que le serveur connaît nos messages, une fois par connexion. */
	/** Dit trois fois (tout de suite, après trois secondes, après quinze) : un serveur qui démarre peut manquer le premier mot, et resterait alors aux anciennes fenêtres. */
	static void tic() {
		if (!salue) { if (ClientPlayNetworking.canSend(Serveur.Menu.TYPE)) { salue = true; depuis = 0; saluer(); } return; }
		if (depuis < 300 && (++depuis == 60 || depuis == 300)) saluer();
	}
	private static int depuis;
	private static void saluer() {
		JsonArray l = new JsonArray();
		ECRANS.keySet().forEach(l::add);
		l.add("infos");                                                      // pas un menu : « je sais montrer les nouvelles à droite » (Notifs) ; sans ce mot, le serveur les laisse dans le tchat
		l.add("annonces");                                                   // ni celui-ci : « je sais montrer les bannières des trouvailles rares » (Annonces) ; sans ce mot, une ligne
		l.add("succes");                                                     // la page des succès dans le profil, et l'annonce d'une médaille (genre 4) ; sans ce mot, l'ancienne page et une ligne de tchat
		l.add("reste");                                                      // ni celui-ci : « un menu ouvert le reste quand ma peau change » ; sans ce mot, le serveur le rouvre
		l.add("insectes");                                                   // « je sais revenir du profil à la boutique de Barnabé, et d'elle au profil » ; sans ce mot, le serveur garde l'ancienne boîte de collection
		l.add("expertise");                                                  // « la fenêtre des marchands sait expertiser » (le Chat Noir Pêcheur) ; sans ce mot, son ancienne fenêtre
		l.add("personnes");                                                  // « elle sait montrer celui qui tient la boutique, avec ses gestes et ses mots » (Personnage)
		l.add("etals");                                                      // « elle sait aussi les autres monnaies, les limites, les recharges et les ambiances » ; sans ce mot, les anciennes fenêtres
		JsonObject o = new JsonObject();
		o.add("menus", l);
		envoyer(o);
	}

	static void demander(String menu, String action, JsonObject o) {
		o.addProperty("m", menu);
		o.addProperty("a", action);
		envoyer(o);
	}
	private static void envoyer(JsonObject o) { if (ClientPlayNetworking.canSend(Serveur.Menu.TYPE)) ClientPlayNetworking.send(new Serveur.Menu(o.toString().getBytes(StandardCharsets.UTF_8))); }

	public static void recevoir(byte[] m) {
		try { lire(m); } catch (IOException | RuntimeException | StackOverflowError e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Menu : message ignoré ({})", e.getCause() == null ? e.toString() : e + " : " + e.getCause()); }
	}

	private static void lire(byte[] m) throws IOException {
		if (m.length < 3 || m[0] != 1) throw new IOException("version");
		byte[] clair;
		try (InflaterInputStream z = new InflaterInputStream(new ByteArrayInputStream(m, 2, m.length - 2))) { clair = z.readNBytes(CLAIR_MAX + 1); }
		if (clair.length > CLAIR_MAX) throw new IOException("trop gros");
		JsonElement x = JsonParser.parseString(sansIcones(new String(clair, StandardCharsets.UTF_8)));
		String menu = x.getAsJsonObject().get("m").getAsString();
		JsonObject d = x.getAsJsonObject().getAsJsonObject("d");
		Minecraft mc = Minecraft.getInstance();
		EcranMenu la = mc.gui.screen() instanceof EcranMenu e && e.menu.equals(menu) ? e : null;
		switch (m[1]) {
			case 0 -> { if (la != null) la.fermer(); }
			case 1 -> {
				Function<JsonObject, EcranMenu> f = ECRANS.get(menu);
				if (f == null) throw new IOException("menu inconnu");
				if (la != null) la.donner(d);
				else {
					EcranMenu e = f.apply(d);
					if (mc.gui.screen() instanceof EcranMenu autre) autre.remplacer();
					mc.gui.setScreen(e);
				}
			}
			case 2 -> { if (la != null) la.donner(d); }
			case 4 -> { if (menu.equals("succes")) Obtention.recevoir(d); else throw new IOException("avis"); }
			case 3 -> { if (la != null) la.dire(d.get("t").getAsString(), d.get("bien").getAsBoolean()); }
			default -> throw new IOException("genre");
		}
	}

	/** Les petites icônes de la police du serveur (la zone privée d'Unicode) n'existent pas dans la nôtre : elles feraient un carré. L'espace d'avant part avec. */
	static String sansIcones(String s) { return s.replaceAll("[ \\u00A0]?(?:[\\uE000-\\uF8FF]|\\\\u(?:[eE][0-9a-fA-F]{3}|[fF][0-8][0-9a-fA-F]{2}))", ""); }
}
