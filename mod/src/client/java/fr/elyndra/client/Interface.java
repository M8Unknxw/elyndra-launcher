package fr.elyndra.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.mixin.BossAccessor;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * L'interface comme le joueur l'a rangée : où est chaque module, sa taille, s'il se voit, et ses options. L'écran pour la changer : {@link EcranInterface}.
 *
 * Un module se dessine toujours à sa place habituelle ; {@link #poser} le déplace et le redimensionne d'un coup, avec tout ce qu'il contient. Sans réglage, rien n'est touché.
 * Une place se garde par rapport au bord (ou au milieu) le plus proche, en points d'interface : elle tient quand la fenêtre change de taille.
 * Un clic fait le chemin inverse : {@link #vers}. Tout reste chez le joueur (config/elyndra-disposition.json), le serveur n'en sait rien.
 */
public final class Interface {
	private Interface() {}

	/** rayon : son groupe dans la liste ; embleme : sa case dans icones.png ; plus : absent au départ. */
	record Module(String cle, int rayon, int embleme, boolean plus, String... options) {
		String nom() { return mot("module." + cle); }
		String texte() { return mot("module." + cle + ".aide"); }
	}
	static final Map<String, Module> MODULES = new LinkedHashMap<>();
	private static void m(String cle, int rayon, int embleme, boolean plus, String... options) { MODULES.put(cle, new Module(cle, rayon, embleme, plus, options)); }
	static {
		m("groupe", 0, 6, false, "voie", "chiffres", "distance");
		m("bas", 0, 8, false, "bulles");
		m("boutons", 0, 10, false);
		m("joueur", 0, 9, false, "profondeur");
		m("boss", 0, 4, false);
		m("bonus", 0, 5, false, "temps");
		m("effets", 0, 17, false);
		m("radar", 1, 0, false, "coordonnees");
		m("carte", 1, 20, false);
		m("quetes", 1, 1, false, "etape", "distance");
		m("votes", 1, 3, false);
		m("notifs", 2, 2, false, "gains", "monde", "exploits");
		m("tchat", 2, 7, false, "tera");
		m("annonces", 2, 3, false, "legendaires", "premieres", "son");
		m("fps", 3, 11, true);
		m("lieu", 3, 12, true);
		m("heure", 3, 13, true);
		m("armure", 3, 14, true);
	}

	/** Le réglage d'un module. place faux : là où il est d'habitude. ax, ay : 0 le bord gauche (haut), .5 le milieu, 1 le bord droit (bas) ; dx, dy : l'écart, en points d'interface. */
	record Reglage(boolean place, double ax, double ay, double dx, double dy, int taille, int visible, boolean cache, List<Boolean> options) {
		boolean depart() { return !place && taille == 100 && visible == 100 && !cache; }
		Reglage taille(int t) { return new Reglage(place, ax, ay, dx, dy, borne(t, 50, 160), visible, cache, options); }
		Reglage visible(int v) { return new Reglage(place, ax, ay, dx, dy, taille, borne(v, 30, 100), cache, options); }
		Reglage cache(boolean c) { return new Reglage(place, ax, ay, dx, dy, taille, visible, c, options); }
		Reglage option(int i, boolean oui) { List<Boolean> l = new ArrayList<>(options); l.set(i, oui); return new Reglage(place, ax, ay, dx, dy, taille, visible, cache, List.copyOf(l)); }
		Reglage place(double ax, double ay, double dx, double dy) { return new Reglage(true, ax, ay, dx, dy, taille, visible, cache, options); }
	}
	/** x, y, largeur, hauteur en points d'interface. */
	record Rect(double x, double y, double l, double h) {
		boolean dans(double a, double b) { return a >= x && a < x + l && b >= y && b < y + h; }
		double cx() { return x + l / 2; }
		double cy() { return y + h / 2; }
		double commun(Rect r) { return Math.max(0, Math.min(x + l, r.x + r.l) - Math.max(x, r.x)) * Math.max(0, Math.min(y + h, r.y + r.h) - Math.max(y, r.y)); }
	}
	record Disposition(String nom, Map<String, Reglage> modules) {}

	private static int borne(int v, int a, int b) { return Math.clamp(v, a, b); }
	static String mot(String cle, Object... a) { return Component.translatable("elyndra.interface." + cle, a).getString(); }

	// ------------------------------------------------------------------ état

	static final int MIENNES = 6, NOM_MAX = 20;
	static final String ELYNDRA = "*elyndra", DISCRETE = "*discrete";     // les deux dispositions de toujours ; un joueur ne peut pas écrire d'étoile en premier

	private static Map<String, Reglage> actuels = depart();
	private static String nom = ELYNDRA;                                  // vide : changée depuis, pas enregistrée
	private static final List<Disposition> miennes = new ArrayList<>();
	private static boolean lu, edite;

	static Reglage neuf(Module m) { return new Reglage(false, 0, 0, 0, 0, 100, 100, m.plus, java.util.Collections.nCopies(m.options.length, true)); }
	static Map<String, Reglage> depart() {
		Map<String, Reglage> d = new LinkedHashMap<>();
		for (Module m : MODULES.values()) d.put(m.cle, neuf(m));
		return d;
	}
	/** « Discrète » : plus petite, et moins d'infos. Les places sont celles du croquis (1920 de large, taille d'interface 4). */
	static Map<String, Reglage> discrete() {
		Map<String, Reglage> d = depart();
		d.computeIfPresent("votes", (k, r) -> r.cache(true));
		for (String k : List.of("bonus", "radar", "quetes", "notifs", "tchat", "boss", "bas", "effets", "groupe", "annonces")) d.computeIfPresent(k, (x, r) -> r.taille(k.equals("radar") ? 75 : k.equals("bonus") || k.equals("quetes") || k.equals("groupe") ? 80 : 85));
		d.computeIfPresent("quetes", (k, r) -> r.place(1, 0, 0, 65).option(0, false));
		d.computeIfPresent("groupe", (k, r) -> r.place(0, 0, 3, 30).option(0, false));
		return d;
	}
	static Map<String, Reglage> actuels() { lire(); return actuels; }
	static String nom() { return nom; }
	static List<Disposition> miennes() { return miennes; }
	static Reglage reglage(String cle) { lire(); return actuels.get(cle); }
	static void changer(String cle, Reglage r) { if (r.equals(actuels.get(cle))) return; actuels.put(cle, r); nom = ""; }
	static void mettre(String n, Map<String, Reglage> m) { actuels = new LinkedHashMap<>(m); nom = n; }

	/** Le joueur est en train de ranger son interface : les modules vides montrent un exemple. */
	public static boolean edite() { return edite; }
	static void edite(boolean oui) { edite = oui; }

	/** Une option du module, oui si on ne la connaît pas. */
	static boolean option(String cle, int i) { Reglage r = reglage(cle); return r == null || i >= r.options.size() || r.options.get(i); }
	static boolean visible(String cle) { Reglage r = reglage(cle); return r == null || !r.cache; }
	/** Déplacé, ou caché : il ne prend plus sa place habituelle. */
	static boolean ailleurs(String cle) { Reglage r = reglage(cle); return r != null && (r.place || r.cache); }

	// ------------------------------------------------------------------ où, et comment

	/** Sa place habituelle en ce moment, en points d'interface. Elle ne dépend pas de ce que le joueur a fait des autres modules. */
	static Rect naturel(String cle) {
		Minecraft mc = Minecraft.getInstance();
		int l = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
		return switch (cle) {
			case "bas" -> new Rect(l / 2.0 - 150, h - 76, 300, 76);
			case "boss" -> new Rect(l / 2.0 - 91, 3, 182, 19 * Math.clamp(((BossAccessor) mc.gui.hud.getBossOverlay()).elyndra$barres().size(), 1, Math.max(1, h / 3 / 19)));
			case "groupe" -> { double[] z = Groupe.zone(); yield new Rect(z[0], z[1], z[2], z[3]); }
			case "boutons" -> Raccourcis.zone(l, h);
			case "joueur" -> Rencontre.zone(l, h);
			case "bonus" -> Votes.zoneBonus();
			case "votes" -> new Rect(l / 2.0 - 98, 0, 196, 82);
			case "effets" -> Minicarte.zoneEffets(l);
			case "radar" -> Minicarte.zoneTout(l);
			case "carte" -> Minicarte.zoneVerre(l, h);
			case "quetes" -> Panneau.zone(l, h);
			case "notifs" -> Notifs.zone(l, h);
			case "annonces" -> Annonces.zone(l, h);
			case "tchat" -> {
				if (Chat.actif()) { double q = ChatLignes.hauteurPoints(false); yield new Rect(0, h - 40 - q, ChatLignes.largeurPoints(), q); }
				double w = mc.options.chatWidth().get() * 280 + 40, q = mc.options.chatHeightUnfocused().get() * 160 + 20, s = mc.options.chatScale().get();
				yield new Rect(0, h - 40 - q, w * Math.min(1, s) + 12, q);
			}
			default -> Extras.zone(cle, l, h);
		};
	}

	/** Ce qui fait passer de la place habituelle à celle du joueur : point = (x, y) + taille × point habituel. */
	record Passage(double x, double y, double s) {
		static final Passage RIEN = new Passage(0, 0, 1);
		Rect sur(Rect r) { return new Rect(x + r.x * s, y + r.y * s, r.l * s, r.h * s); }
	}
	static Passage passage(String cle) {
		Reglage r = reglage(cle);
		if (r == null || !r.place && r.taille == 100) return Passage.RIEN;
		return passage(r, naturel(cle));
	}
	private static Passage passage(Reglage r, Rect n) {
		Minecraft mc = Minecraft.getInstance();
		double l = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight(), s = r.taille / 100.0, e = mc.getWindow().getGuiScale();
		double ax = r.place ? r.ax : appui(n.x, n.l, l), ay = r.place ? r.ay : appui(n.y, n.h, h);
		double tx = r.place ? ax * l + r.dx : n.x + ax * n.l, ty = r.place ? ay * h + r.dy : n.y + ay * n.h;
		double x = tx - ax * n.l * s, y = ty - ay * n.h * s;                // son coin en haut à gauche, ramené dans l'écran
		x = Math.max(0, Math.min(l - n.l * s, x));
		y = Math.max(0, Math.min(h - n.h * s, y));
		return new Passage(Math.round((x - n.x * s) * e) / e, Math.round((y - n.y * s) * e) / e, s);   // au pixel près : le texte reste net
	}
	/** Le bord auquel il tient : celui qu'il touche, sinon le plus proche ; .5 : le milieu. */
	private static double appui(double x, double l, double total) {
		boolean a = x < 2, b = x + l > total - 2;
		if (a != b) return a ? 0 : 1;
		double v = x + l / 2;
		return v < total / 3 ? 0 : v > total * 2 / 3 ? 1 : .5;
	}

	/** Où il est vraiment, à l'écran. */
	static Rect ecran(String cle) { return passage(cle).sur(naturel(cle)); }

	/** Le met à cet endroit (son coin en haut à gauche, en points d'interface). */
	static Reglage deplace(String cle, Reglage r, double x, double y) {
		Minecraft mc = Minecraft.getInstance();
		Rect n = naturel(cle);
		double l = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight(), w = n.l * r.taille / 100, k = n.h * r.taille / 100;
		x = Math.max(0, Math.min(l - w, x));
		y = Math.max(0, Math.min(h - k, y));
		double ax = appui(x, w, l), ay = appui(y, k, h);
		return r.place(ax, ay, x + ax * w - ax * l, y + ay * k - ay * h);
	}
	/** Plus grand ou plus petit, autour de son milieu. */
	static Reglage agrandi(String cle, Reglage r, int taille) {
		Rect a = passage(cle).sur(naturel(cle));
		Reglage t = r.taille(taille);
		if (t.taille == r.taille) return r;
		double f = t.taille / (double) r.taille;
		return deplace(cle, t, a.x + a.l * (1 - f) / 2, a.y + a.h * (1 - f) / 2);
	}

	/** Un point de l'écran, vu par le module (là où il croit être). Nul s'il est caché : on ne clique pas ce qu'on ne voit pas. */
	static double @Nullable [] vers(String cle, double x, double y) {
		if (!visible(cle)) return null;
		Passage p = passage(cle);
		return new double[] { (x - p.x) / p.s, (y - p.y) / p.s };
	}
	/** La souris, vue par le module. */
	static double sourisX(String cle) { Minecraft mc = Minecraft.getInstance(); Passage p = passage(cle); return (mc.mouseHandler.getScaledXPos(mc.getWindow()) - p.x) / p.s; }
	static double sourisY(String cle) { Minecraft mc = Minecraft.getInstance(); Passage p = passage(cle); return (mc.mouseHandler.getScaledYPos(mc.getWindow()) - p.y) / p.s; }

	static double gauche(String cle) { Passage p = passage(cle); return -p.x / p.s; }
	/** Le bord droit et le bas de l'écran, vus depuis ce module : pour qu'une bulle n'en sorte jamais. */
	static double droite(String cle) { Passage p = passage(cle); return (Minecraft.getInstance().getWindow().getGuiScaledWidth() - p.x) / p.s; }
	static double bas(String cle) { Passage p = passage(cle); return (Minecraft.getInstance().getWindow().getGuiScaledHeight() - p.y) / p.s; }

	/** Dessine un module à la place voulue par le joueur. */
	static void poser(GuiGraphicsExtractor g, String cle, Runnable dessin) {
		Reglage r = reglage(cle);
		if (r == null || r.depart()) { dessin.run(); return; }
		Passage p = passage(cle);
		double part = r.cache ? edite && !MODULES.get(cle).plus ? .22 : 0 : r.visible / 100.0, avant = Voile.part();
		Voile.mettre(avant * part);
		g.pose().pushMatrix();
		g.pose().translate((float) p.x, (float) p.y);
		g.pose().scale((float) p.s);
		try { dessin.run(); }
		finally { g.pose().popMatrix(); Voile.mettre(avant); }
	}

	private static HudElement autour(String cle, HudElement jeu) {
		return (g, d) -> poser(g, cle, () -> { if (!edite || !Exemples.dessiner(g, cle)) jeu.extractRenderState(g, d); });
	}

	static void preparer() {
		for (Identifier e : new Identifier[] { VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR,
			VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.OVERLAY_MESSAGE }) HudElementRegistry.replaceElement(e, jeu -> autour("bas", jeu));
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, jeu -> autour("boss", jeu));
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, jeu -> autour("effets", jeu));
		HudElementRegistry.replaceElement(VanillaHudElements.CHAT, jeu -> autour("tchat", jeu));
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "extras"), Extras::dessiner);
		EcranInterface.preparer();
	}

	/** Pour les essais : x, y, largeur, hauteur en points d'interface ; où il est, ou sa place habituelle. */
	public static double[] zone(String cle, boolean vraie) { Rect r = vraie ? ecran(cle) : naturel(cle); return new double[] { r.x, r.y, r.l, r.h }; }
	/** Un point du module, là où il est vraiment à l'écran. */
	public static double[] surEcran(String cle, double x, double y) { Passage p = passage(cle); return new double[] { p.x + x * p.s, p.y + y * p.s }; }
	public static String etat(String cle) { Reglage r = reglage(cle); return r.taille + "|" + r.visible + "|" + r.cache + "|" + r.place + "|" + r.options; }
	public static List<String> cles() { return List.copyOf(MODULES.keySet()); }
	public static boolean estVisible(String cle) { return visible(cle); }
	public static void bouger(String cle, double x, double y, int taille) { changer(cle, deplace(cle, reglage(cle).taille(taille), x, y)); }
	public static void optionEssai(String cle, int i, boolean oui) { changer(cle, reglage(cle).option(i, oui)); }
	public static void cacher(String cle) { changer(cle, reglage(cle).cache(true)); }
	public static void remettre() { lire(); actuels = depart(); nom = ELYNDRA; miennes.clear(); ecrire(); }

	// ------------------------------------------------------------------ fichier

	private static Path fichier() { return FabricLoader.getInstance().getConfigDir().resolve("elyndra-disposition.json"); }

	/** Pour les essais : relit le fichier comme au démarrage. */
	public static void relire() { lu = false; lire(); }

	private static void lire() {
		if (lu) return;
		lu = true;
		actuels = depart();
		nom = ELYNDRA;
		miennes.clear();
		try {
			if (!Files.exists(fichier())) return;
			if (Files.size(fichier()) > 256 << 10) throw new IllegalStateException("trop gros");
			JsonObject j = JsonParser.parseString(Files.readString(fichier())).getAsJsonObject();
			Map<String, Reglage> a = modules(j.getAsJsonObject("modules"));
			List<Disposition> l = new ArrayList<>();
			if (j.has("miennes")) for (JsonElement e : j.getAsJsonArray("miennes")) {
				JsonObject o = e.getAsJsonObject();
				String n = nomPropre(o.get("nom").getAsString());
				if (n.isEmpty() || l.size() >= MIENNES || l.stream().anyMatch(d -> d.nom.equalsIgnoreCase(n))) continue;
				l.add(new Disposition(n, modules(o.getAsJsonObject("modules"))));
			}
			String q = j.has("nom") ? j.get("nom").getAsString() : "";
			actuels = a;
			miennes.addAll(l);
			nom = q.equals(ELYNDRA) || q.equals(DISCRETE) || l.stream().anyMatch(d -> d.nom.equals(q)) ? q : "";
		} catch (Exception e) {                                            // abîmé : on repart de l'interface d'Elyndra, sans rien casser
			ElyndraClient.LOG.warn("config/elyndra-disposition.json illisible, l'interface repart de zéro : {}", e.toString());
			actuels = depart();
			nom = ELYNDRA;
			miennes.clear();
		}
	}

	/** Un nom écrit par le joueur : pas de signe caché, vingt lettres. */
	static String nomPropre(String s) {
		StringBuilder b = new StringBuilder();
		for (char c : s.toCharArray()) if (c >= ' ' && (c < 0x7F || c >= 0xA0) && c != '§' && (c < 0x200B || c > 0x200F) && (c < 0x2028 || c > 0x202E) && (c < 0x2060 || c > 0x206F)) b.append(c);
		String r = b.toString().strip();
		while (r.startsWith("*")) r = r.substring(1).strip();
		return r.length() > NOM_MAX ? r.substring(0, NOM_MAX).strip() : r;
	}

	private static double nombre(JsonObject o, String k, double sinon, double a, double b) {
		double v = o.has(k) ? o.get(k).getAsDouble() : sinon;
		return Double.isFinite(v) ? Math.clamp(v, a, b) : sinon;
	}
	private static double ancre(double v) { return v < .25 ? 0 : v > .75 ? 1 : .5; }

	private static Map<String, Reglage> modules(@Nullable JsonObject j) {
		Map<String, Reglage> d = depart();
		if (j == null) return d;
		for (Module m : MODULES.values()) {
			if (!j.has(m.cle)) continue;
			JsonObject o = j.getAsJsonObject(m.cle);
			Reglage r = neuf(m).taille((int) Math.round(nombre(o, "taille", 100, 50, 160) / 5) * 5).visible((int) nombre(o, "visible", 100, 30, 100)).cache(o.has("cache") ? o.get("cache").getAsBoolean() : m.plus);
			if (o.has("dx") && o.has("dy")) r = r.place(ancre(nombre(o, "ax", 0, 0, 1)), ancre(nombre(o, "ay", 0, 0, 1)), nombre(o, "dx", 0, -8000, 8000), nombre(o, "dy", 0, -8000, 8000));
			if (o.has("options")) { JsonArray a = o.getAsJsonArray("options"); for (int i = 0; i < Math.min(a.size(), m.options.length); i++) r = r.option(i, a.get(i).getAsBoolean()); }
			d.put(m.cle, r);
		}
		return d;
	}

	private static JsonObject json(Map<String, Reglage> l) {
		JsonObject j = new JsonObject();
		for (Module m : MODULES.values()) {
			Reglage r = l.get(m.cle);
			if (r == null || r.equals(neuf(m))) continue;
			JsonObject o = new JsonObject();
			if (r.place) { o.addProperty("ax", r.ax); o.addProperty("ay", r.ay); o.addProperty("dx", Math.round(r.dx * 100) / 100.0); o.addProperty("dy", Math.round(r.dy * 100) / 100.0); }
			o.addProperty("taille", r.taille); o.addProperty("visible", r.visible); o.addProperty("cache", r.cache);
			JsonArray a = new JsonArray();
			r.options.forEach(a::add);
			o.add("options", a);
			j.add(m.cle, o);
		}
		return j;
	}

	/** D'un bloc : un fichier neuf, puis renommé. Une panne au milieu ne perd rien. */
	static void ecrire() {
		JsonObject j = new JsonObject();
		j.addProperty("nom", nom);
		j.add("modules", json(actuels));
		JsonArray a = new JsonArray();
		for (Disposition d : miennes) { JsonObject o = new JsonObject(); o.addProperty("nom", d.nom); o.add("modules", json(d.modules)); a.add(o); }
		j.add("miennes", a);
		try {
			Files.createDirectories(fichier().getParent());
			Path n = fichier().resolveSibling("elyndra-disposition.json.neuf");
			Files.writeString(n, j.toString());
			try { Files.move(n, fichier(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
			catch (java.nio.file.AtomicMoveNotSupportedException x) { Files.move(n, fichier(), StandardCopyOption.REPLACE_EXISTING); }
		} catch (Exception e) { ElyndraClient.LOG.warn("Impossible d'écrire config/elyndra-disposition.json : {}", e.toString()); }
	}
}
