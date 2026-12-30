package fr.elyndra.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * Les notifications, à droite de l'écran, sous le suivi des quêtes : une demande (groupe, ami, duel, ville, échange) ou une nouvelle (tu peux voter, une récompense attend, un ami arrive).
 * Et ce que le serveur annonce, qui n'est plus dans le tchat (ElyndraCore, menu/Infos) : ses gains, son groupe, ce qui se passe, en carte ; les exploits des autres, en petite ligne qui s'efface.
 * Les nouvelles pareilles se regroupent ; en plein combat, seules les demandes et les alertes se montrent, le reste attend la fin. Chacun coupe ce qu'il veut (Interface, options de « notifs »).
 * À côté de la cloche, le bouton « Activités » ({@link EcranActivites}).
 *
 * Trois cartes au plus ; sans réponse, une carte se range dans la cloche, qui brille jusqu'à ce qu'on l'ouvre ({@link EcranCloche}).
 * La touche est écrite sur le bouton de la première carte. Souris visible (Alt, tchat), tout se clique.
 *
 * Le serveur (ElyndraSite, Notifs) envoie un numéro et de quoi écrire la phrase ; on ne lui répond que « oui » ou « non » à ce numéro. Un message abîmé est ignoré.
 */
public final class Notifs {
	static final int OCTETS_MAX = 2048;
	private static final int MAX = 30, MONTREES = 3;
	private static final URI VOTE = URI.create("https://elyndramc.fr/vote");
	private static final double CALME = .5;                                // secondes avant que les touches comptent : pas de réponse par accident
	/** Ce qu'on sait de chaque sorte : couleur, secondes à l'écran, demande (oui) ou nouvelle (non), et ses deux boutons. */
	record Sorte(int couleur, double duree, boolean demande, String oui, String non) {}
	private static final Map<String, Sorte> SORTES = Map.ofEntries(
		Map.entry("groupe", new Sorte(0xFF7FD6FF, 30, true, "accepter", "refuser")), Map.entry("ami", new Sorte(0xFFA5E08E, 30, true, "accepter", "refuser")), Map.entry("duel", new Sorte(0xFFFF8A72, 30, true, "accepter", "refuser")),
		Map.entry("ville", new Sorte(0xFFF0D79A, 45, true, "rejoindre", "refuser")), Map.entry("argent", new Sorte(0xFFFFD66E, 30, true, "donner", "refuser")), Map.entry("echange", new Sorte(0xFF9FE4FF, 30, true, "accepter", "refuser")),
		Map.entry("vote", new Sorte(0xFFFFD166, 14, false, "voter", "tard")), Map.entry("recompense", new Sorte(0xFFC992FF, 14, false, "prendre", "tard")), Map.entry("enligne", new Sorte(0xFFA5E08E, 6, false, "", "")),
		Map.entry("demande", new Sorte(0xFF7FD6FF, 30, true, "accepter", "refuser")),
		Map.entry("courrier", new Sorte(0xFFF0D79A, 14, false, "ouvrir", "tard")));

	/** Les nouvelles, par famille. */
	private static final Map<String, Sorte> INFOS = Map.of("gain", new Sorte(0xFFFFD66E, 8, false, "", ""), "groupe", new Sorte(0xFF7FD6FF, 6, false, "", ""), "monde", new Sorte(0xFFFFB36E, 10, false, "", ""), "alerte", new Sorte(0xFFFF8A6A, 12, false, "", ""),
		"exploit", new Sorte(0xFFE9C77C, 6, false, "", ""), "breve", new Sorte(0xFFB9CBDB, 6, false, "", ""), "decouverte", new Sorte(0xFFA9DCF5, 14, false, "", ""));
	private static final int GAINS = 0, MONDE = 1, EXPLOITS = 2, LIGNES = 2, LUES = 6;

	static final class Carte {
		String famille = "", paquet = "", detail = "", plusieurs = "", dernier = "";      // une nouvelle ; dernier : qui et quoi, pour ne pas compter deux fois la même
		int combien = 1, metal;
		String medaille = "";                                              // un succès : l'image de sa médaille
		double age;
		boolean lue;                                                       // déjà vue à l'écran : la cloche ne la compte pas
		boolean info() { return !famille.isEmpty(); }
		boolean passe() { return sorte.demande || famille.equals("alerte"); }
		int id, niveau;
		String type = "", nom = "", valeur = "", classe = "";
		Sorte sorte = SORTES.get("groupe");
		double reste, duree, fin, vue, entre;                              // secondes : avant de se ranger, en tout, avant de ne plus valoir, depuis qu'elle est la première ; entre : 0 à 1
		int[] oui = new int[4], non = new int[4];                          // ses boutons (points d'interface), largeur 0 : pas dessinés
		String phrase() { return info() ? valeur : mot((type.equals("recompense") || type.equals("courrier")) && valeur.equals("1") ? type + "_un" : type, valeur); }
		String detail() {
			if (info()) return detail;
			if (type.equals("vote")) return valeur.matches("\\d+") ? mot("vote_sites", valeur) : mot("vote_site", valeur);
			if (type.equals("recompense") || type.equals("courrier")) return mot(type + "_detail");
			String d = classe.isEmpty() ? niveau > 0 ? mot("niveau_seul", niveau) : "" : niveau > 0 ? mot("niveau", classe, niveau) : classe;
			return !type.equals("duel") ? d : !valeur.isEmpty() ? mot("mise", valeur) : (d.isEmpty() ? "" : d + ", ") + mot("sans_mise");   // de l'argent en jeu : c'est ce qu'il faut lire
		}
	}

	/** attente : ce qui se montrera après le combat ; lignes : les petites, sous les cartes. */
	private static final List<Carte> cartes = new ArrayList<>(), cloche = new ArrayList<>(), attente = new ArrayList<>(), lignes = new ArrayList<>();
	private static long coup;                                              // le dernier moment où il se battait
	private static boolean combatEssai;
	private static boolean alerte, tranquille, lu;
	private static @Nullable KeyMapping kOui, kNon, kCloche;
	private static long image, son2;
	private static int sonne, ignores;
	private static final int[] zCloche = new int[4], zActivites = new int[4];
	private static int clocheX, clocheY;                                   // pixels, pour que la liste s'ouvre à côté

	private Notifs() {}

	static void touches(KeyMapping oui, KeyMapping non, KeyMapping c) { kOui = oui; kNon = non; kCloche = c; }
	static boolean toucheCloche(net.minecraft.client.input.KeyEvent k) { return kCloche != null && kCloche.matches(k); }
	static boolean present() { return !cartes.isEmpty() || !cloche.isEmpty(); }
	static void oublier() { cartes.clear(); cloche.clear(); attente.clear(); lignes.clear(); alerte = false; zCloche[2] = zActivites[2] = 0; coup = 0; calmeDepuis = 0; }
	/** Les demandes d'abord, puis les nouvelles. */
	static List<Carte> rangees() { List<Carte> l = new ArrayList<>(); for (Carte c : cloche) if (!c.info()) l.add(c); for (Carte c : cloche) if (c.info()) l.add(c); return l; }
	/** La liste se ferme : les nouvelles qu'on y a lues s'en vont. */
	static void lues(List<Carte> l) { cloche.removeIf(c -> c.info() && l.contains(c)); if (cloche.isEmpty()) alerte = false; }
	static boolean tranquille() { if (!lu) { lu = true; tranquille = Reglages.oui("ne_pas_deranger", false); } return tranquille; }
	static void tranquille(boolean oui) { lu = true; tranquille = oui; Reglages.ecrire("ne_pas_deranger", oui); }
	public static void vider() { oublier(); }
	public static void calme(boolean oui) { tranquille(oui); }
	/** Où est la cloche à l'écran, et le bord gauche et droit de ce qui la porte (pixels) : la liste s'ouvre à côté. */
	static int[] place() {
		int e = Polices.echelle();
		Interface.Passage p = Interface.passage(porteCloche());
		int[] s = clocheSuivi();
		double g = s != null ? s[3] : clocheX - Suivi.p(activites() ? 62 : 56), d = s != null ? Minecraft.getInstance().getWindow().getWidth() : clocheX + Suivi.p(34);
		return new int[] { (int) (p.x() * e + clocheX * p.s()), (int) (p.y() * e + clocheY * p.s()), (int) (p.x() * e + g * p.s()), (int) (p.x() * e + d * p.s()), (int) (Suivi.p(34) * p.s()) };
	}
	/** La cloche est dans le bandeau des quêtes ; les quêtes cachées ou rangées, elle va avec les notifications. */
	private static int @Nullable [] clocheSuivi() { return Interface.visible("quetes") || Interface.edite() ? Suivi.cloche() : null; }
	private static String porteCloche() { return clocheSuivi() != null ? "quetes" : "notifs"; }
	private static int hautCartes = 676, hauteur = 118;                    // les cartes, à leur place habituelle (pixels)
	static Interface.Rect zone(double l, double h) {
		Suivi.regler();
		double e = Polices.echelle(), w = Math.min(Suivi.p(500), l * e * .46) / e;
		return new Interface.Rect(l - w, Math.min(hautCartes / e, h - 30), w, hauteur / e);
	}
	private static final Carte EXEMPLE = new Carte();
	static void vue() { alerte = false; }
	/** Combien de demandes d'ami attendent, à l'écran ou dans la cloche. */
	static int demandesAmi() { int n = 0; for (Carte c : cartes) if (c.type.equals("ami")) n++; for (Carte c : cloche) if (c.type.equals("ami")) n++; return n; }
	/** Pour les essais : cartes à l'écran, dans la cloche, si elle brille, sons joués, messages ignorés. */
	public static int[] etat() { return new int[] { cartes.size(), cloche.size(), alerte ? 1 : 0, sonne, ignores }; }
	/** Pour les essais : petites lignes, ce qui attend la fin du combat, la première carte et la première ligne en clair. */
	public static String[] nouvelles() { return new String[] { String.valueOf(lignes.size()), String.valueOf(attente.size()), cartes.isEmpty() ? "" : dit(cartes.get(0)), lignes.isEmpty() ? "" : dit(lignes.get(0)) }; }
	private static String dit(Carte c) { return (c.nom + " " + c.phrase()).strip() + (c.detail().isEmpty() ? "" : " | " + c.detail()); }
	public static void combatEssai(boolean oui) { combatEssai = oui; coup = 0; }
	public static int[] milieuActivites() { return new int[] { zActivites[0] + zActivites[2] / 2, zActivites[1] + zActivites[3] / 2, zActivites[2] }; }
	/** Pour les essais : comme un joueur qui n'a jamais vu la carte de découverte, arrivé depuis dix secondes. */
	public static void decouverteEssai() { Reglages.ecrire("activites_vu", false); decouverteLue = decouverteVue = false; calmeDepuis = 190; }
	public static void couperEssai(int option, boolean oui) { Interface.changer("notifs", Interface.reglage("notifs").option(option, oui)); }
	/** Pour les essais : le milieu du bouton « oui » (ou « non ») de la première carte. */
	public static int[] bouton(boolean oui) { int[] b = oui ? cartes.get(0).oui : cartes.get(0).non; return new int[] { b[0] + b[2] / 2, b[1] + b[3] / 2 }; }
	public static int[] milieuCloche() { return new int[] { zCloche[0] + zCloche[2] / 2, zCloche[1] + zCloche[3] / 2 }; }

	static String mot(String cle, Object... a) { return Component.translatable("elyndra.notifs." + cle, a).getString(); }

	// ------------------------------------------------------------------ messages

	private static String texte(JsonObject o, String k, int max) {
		String s = o.has(k) ? o.get(k).getAsString() : "";
		StringBuilder b = new StringBuilder();
		for (char c : s.toCharArray()) if (c >= ' ' && (c < 0x7F || c >= 0xA0) && c != '§' && (c < 0x200B || c > 0x200F) && (c < 0x2028 || c > 0x202E) && (c < 0x2060 || c > 0x206F)) b.append(c);
		s = b.toString().strip();
		return s.length() > max ? s.substring(0, max) : s;
	}

	public static void recevoir(byte[] m) {
		try {
			if (m.length < 2 || m.length > OCTETS_MAX) throw new IllegalArgumentException("taille " + m.length);
			JsonObject o = JsonParser.parseString(new String(m, StandardCharsets.UTF_8)).getAsJsonObject();
			if (o.has("r")) { int r = o.get("r").getAsInt(); cartes.removeIf(c -> c.id == r); cloche.removeIf(c -> c.id == r); if (cloche.isEmpty()) alerte = false; return; }
			Carte c = new Carte();
			c.id = o.get("i").getAsInt();
			c.type = o.get("t").getAsString();
			if (c.type.equals("info")) { info(c, o); return; }
			c.sorte = SORTES.get(c.type);
			if (c.sorte == null || c.id <= 0) throw new IllegalArgumentException("sorte");
			c.nom = texte(o, "n", 40); c.valeur = texte(o, "v", 60).replace("◎", mot("pieces")); c.classe = texte(o, "c", 40);
			c.niveau = o.has("l") ? Math.clamp(o.get("l").getAsInt(), 0, 999) : 0;
			int s = o.has("s") ? Math.clamp(o.get("s").getAsInt(), 0, 86_400) : 0;
			c.fin = s == 0 ? Double.MAX_VALUE : s;
			c.duree = c.reste = Math.min(c.sorte.duree, c.fin);
			cartes.removeIf(x -> x.id == c.id); cloche.removeIf(x -> x.id == c.id);
			arriver(c, o.has("q") && o.get("q").getAsBoolean());
		} catch (RuntimeException e) {
			if (ignores++ < 3) ElyndraClient.LOG.warn("Notification ignorée ({})", e.toString());
		}
	}

	// ---- les nouvelles

	private static void info(Carte c, JsonObject o) {
		c.famille = texte(o, "f", 12);
		c.sorte = INFOS.get(c.famille);
		if (c.sorte == null || c.id <= 0 || c.famille.equals("decouverte")) throw new IllegalArgumentException("famille");
		c.paquet = texte(o, "g", 24); c.nom = texte(o, "n", 40); c.valeur = texte(o, "v", 90).replace("◎", mot("pieces")); c.detail = texte(o, "d", 140).replace("◎", mot("pieces")); c.plusieurs = texte(o, "p", 90);
		if (c.valeur.isEmpty()) throw new IllegalArgumentException("vide");
		c.dernier = c.nom + "|" + c.valeur;
		int s = o.has("s") ? Math.clamp(o.get("s").getAsInt(), 0, 86_400) : 0;
		c.fin = s == 0 ? Double.MAX_VALUE : s;
		c.duree = c.reste = Math.min(c.sorte.duree, c.fin);
		passer(c);
	}
	/** Une médaille de succès, en carte (Obtention) : son image à la place du signe. cloche : directement dans la cloche. */
	static void succes(String titre, String detail, String cle, int metal, boolean cloche) {
		Carte c = new Carte();
		c.type = "info"; c.famille = "gain"; c.sorte = INFOS.get("gain");
		c.id = 1 + (int) (Math.random() * 1e9);
		c.valeur = titre; c.detail = detail; c.dernier = "|" + titre; c.medaille = cle; c.metal = metal;
		c.fin = Double.MAX_VALUE; c.duree = c.reste = c.sorte.duree;
		if (cloche) ranger(c, false); else passer(c);
	}
	private static void passer(Carte c) {
		boolean ligne = c.famille.equals("exploit") || c.famille.equals("breve"), calme = !tranquille() && Interface.visible("notifs");
		if (ligne) {
			if (!calme || Votes.occupe() || !Interface.option("notifs", c.famille.equals("exploit") ? EXPLOITS : MONDE) || regrouper(lignes, c)) return;
			lignes.add(c);
			while (lignes.size() > 8) lignes.remove(LIGNES);                 // celles qu'on lit restent, la plus vieille qui attendait s'en va
			return;
		}
		if (c.famille.equals("monde") && !Interface.option("notifs", MONDE)) return;
		if (c.famille.equals("gain") && !Interface.option("notifs", GAINS)) { c.lue = true; garder(c); return; }                  // coupé : il le retrouve dans la cloche, sans un signe
		if (regrouper(cartes, c) || regrouper(attente, c)) return;
		if (!c.paquet.isEmpty()) cloche.removeIf(x -> x.info() && x.famille.equals(c.famille) && x.paquet.equals(c.paquet));         // la suite de la même histoire
		if (!calme || Votes.occupe() && !c.famille.equals("groupe")) { ranger(c, true); return; }
		if (combat() && !c.passe()) { attente.add(c); return; }
		if (cartes.size() + 1 > MAX) { ranger(c, true); return; }
		placer(c);
		if (!Votes.occupe() && (c.famille.equals("groupe") || c.famille.equals("monde"))) sonner(false);     // un gain ou un redémarrage : le serveur joue déjà le sien
	}
	/** Ce qu'un autre a réussi, sans rien montrer : il était occupé, ou ne veut pas de bannière. Il le lit dans la cloche ({@link Annonces}). */
	static void exploitCloche(String nom, String phrase, String detail) {
		if (!Interface.option("notifs", EXPLOITS)) return;
		Carte c = new Carte();
		c.type = "info"; c.famille = "exploit"; c.sorte = INFOS.get("exploit"); c.nom = nom; c.valeur = phrase; c.detail = detail; c.dernier = nom + "|" + phrase;
		c.fin = Double.MAX_VALUE; c.duree = c.reste = c.sorte.duree;
		cloche.removeIf(x -> x.info() && x.dernier.equals(c.dernier));
		garder(c);
		int n = 0;
		for (Carte x : List.copyOf(cloche)) if (x.famille.equals("exploit") && ++n > LUES) cloche.remove(x);      // les plus récents seulement : une longue séance de donjon n'en laisse pas vingt
	}
	/** Une nouvelle du même paquet est déjà là : « 3 joueurs ont rejoint », ou la dernière remplace l'autre. */
	private static boolean regrouper(List<Carte> l, Carte n) {
		if (!n.paquet.isEmpty()) for (Carte c : l) if (c.famille.equals(n.famille) && c.paquet.equals(n.paquet)) {
			if (n.dernier.equals(c.dernier)) return true;                    // la même, dite deux fois
			c.dernier = n.dernier;
			c.fin = n.fin; c.age = 0;
			c.duree = c.reste = n.duree;
			if (n.plusieurs.isEmpty()) { c.nom = n.nom; c.valeur = n.valeur; c.combien = 1; }
			else { c.combien++; c.nom = ""; c.valeur = n.plusieurs.replace("{n}", String.valueOf(c.combien)); }
			c.detail = n.detail;
			return true;
		}
		return false;
	}
	/** Les demandes passent devant, puis les alertes. */
	private static void placer(Carte c) {
		int i = 0;
		while (i < cartes.size() && (cartes.get(i).sorte.demande || !c.sorte.demande && (!c.passe() || cartes.get(i).passe()))) i++;
		cartes.add(i, c);
	}
	/** Dans la cloche sans la faire briller. */
	private static void garder(Carte c) {
		c.entre = c.vue = 0;
		cloche.add(0, c);
		int n = 0;
		for (Carte x : List.copyOf(cloche)) if (x.lue && ++n > LUES) cloche.remove(x);
	}

	/** Il se bat : on vient de le frapper, ou il frappe quelque chose. Ça dure cinq secondes de plus. */
	static boolean combat() { return combatEssai || coup != 0 && System.nanoTime() - coup < 5_000_000_000L; }
	private static int tour;
	private static void surveiller(Minecraft mc) {
		if (mc.player == null || mc.level == null) return;
		boolean oui = mc.player.hurtTime > 0 && mc.player.getLastDamageSource() != null && mc.player.getLastDamageSource().getEntity() != null;
		if (!oui && ++tour % 5 == 0 && (mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) && mc.gui.screen() == null)
			oui = !mc.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, mc.player.getBoundingBox().inflate(20), x -> x instanceof net.minecraft.world.entity.monster.Enemy && x.isAlive()).isEmpty()
				|| mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h && h.getEntity() instanceof net.minecraft.world.entity.player.Player;
		if (oui) coup = System.nanoTime();
	}

	// ---- la carte de découverte des activités : une seule fois

	private static boolean decouverteLue, decouverteVue;
	private static int calmeDepuis;
	/** Il sait où elles sont (il a vu la carte, ou les a ouvertes) : plus jamais. */
	static void connues() {
		if (decouverteLue && decouverteVue) return;
		decouverteLue = decouverteVue = true;
		if (!Reglages.oui("activites_vu", false)) Reglages.ecrire("activites_vu", true);
	}
	static void oterDecouverte() { cartes.removeIf(c -> c.famille.equals("decouverte")); }
	private static void decouvrir(Minecraft mc) {
		if (!decouverteLue) { decouverteLue = true; decouverteVue = Reglages.oui("activites_vu", false); }
		if (decouverteVue) return;
		for (Carte c : cartes) if (c.famille.equals("decouverte")) { if (c.duree - c.reste > 4) connues(); return; }
		if (!activites() || mc.gui.screen() != null || !cartes.isEmpty() || combat() || tranquille() || Votes.occupe() || !Interface.visible("notifs") || Cinematique.bandes() > 0) return;
		if (++calmeDepuis < 200) return;                                    // dix secondes tranquilles : l'arrivée a déjà assez de messages
		calmeDepuis = 0;
		Carte c = new Carte();
		c.famille = "decouverte"; c.type = "info"; c.sorte = INFOS.get("decouverte");
		String k = EcranActivites.nomTouche();
		c.valeur = k.isEmpty() ? mot("decouverte_sans") : mot("decouverte", k);
		c.detail = mot("decouverte_detail");
		c.duree = c.reste = c.sorte.duree; c.fin = Double.MAX_VALUE;
		cartes.add(c);
		sonner(false);
	}
	/** Le bouton « Activités » est là si le serveur connaît le menu. */
	static boolean activites() { return EcranActivites.possible(Minecraft.getInstance()); }

	private static void arriver(Carte c, boolean muette) {
		boolean passe = !tranquille() && Interface.visible("notifs") && !muette && (!Votes.occupe() || c.type.equals("groupe"));
		if (!passe || cartes.size() + 1 > MAX) { ranger(c, true); return; }
		if (c.type.equals("enligne") && cartes.size() >= MONTREES) return;    // ça ne vaut pas la peine d'attendre son tour
		if (combat() && !c.sorte.demande) { attente.add(c); return; }
		if (c.sorte.demande) placer(c); else cartes.add(c);
		if (!Votes.occupe()) sonner(c.sorte.demande);
	}

	/** Dans la cloche. « Un ami arrive » n'a plus d'intérêt après coup. */
	private static void ranger(Carte c, boolean brille) {
		if (c.type.equals("enligne")) return;
		if (c.info()) {
			boolean vu = c.entre > 0;
			if (c.famille.equals("decouverte") || vu && !c.famille.equals("gain") && !c.famille.equals("monde")) return;       // lue, elle n'apprend plus rien
			c.lue = vu;
			garder(c);
			alerte |= !vu && c.famille.equals("alerte");
			return;
		}
		c.entre = c.vue = 0;
		cloche.add(0, c);
		while (cloche.size() > MAX) cloche.remove(cloche.size() - 1);
		alerte |= brille;
	}

	/** Une demande : deux notes de harpe qui montent. Une nouvelle : une seule petite note. */
	private static void sonner(boolean demande) {
		sonne++;
		if (demande) { Sons.jouer(Sons.HARPE, .55, Math.pow(2, 3 / 12.0), .5); son2 = System.nanoTime() + 120_000_000L; }
		else Sons.jouer(Sons.CARILLON, .28, Math.pow(2, 3 / 12.0), .5);
	}

	static void repondre(Carte c, boolean oui) {
		if (c.type.equals("vote") && oui) Util.getPlatform().openUri(VOTE);     // toujours cette adresse : le serveur ne la choisit pas
		boolean garde = !oui && !c.sorte.demande;
		boolean etait = cartes.remove(c) | cloche.remove(c);
		if (!etait) return;
		if (garde) ranger(c, false);                                       // « Plus tard »
		else if (!c.type.equals("vote")) Serveur.repondre(c.id, oui);
		if (cloche.isEmpty()) alerte = false;
	}

	// ------------------------------------------------------------------ touches et clics

	private static @Nullable Carte premiere() {
		for (int i = 0; i < Math.min(MONTREES, cartes.size()); i++) if (!cartes.get(i).sorte.oui.isEmpty()) return cartes.get(i);
		return null;
	}

	static void tic(Minecraft mc) {
		surveiller(mc);
		decouvrir(mc);
		if (kOui == null || kNon == null || kCloche == null) return;
		Carte c = premiere();
		boolean pret = c != null && Interface.visible("notifs") && c.vue > CALME && mc.gui.screen() == null;
		int oui = 0, non = 0, k = 0;
		while (kOui.consumeClick()) oui++;
		while (kNon.consumeClick()) non++;
		while (kCloche.consumeClick()) k++;
		if (pret && oui > 0) repondre(c, true); else if (pret && non > 0) repondre(c, false);
		if (k > 0 && mc.gui.screen() == null && mc.player != null) mc.gui.setScreen(new EcranCloche());
	}

	private static boolean dans(int[] z, double x, double y) { return z[2] > 0 && x >= z[0] && x < z[0] + z[2] && y >= z[1] && y < z[1] + z[3]; }

	static boolean clic(double x, double y) {
		double[] q = Interface.vers(porteCloche(), x, y), p = Interface.vers("notifs", x, y);
		if (q != null && dans(zCloche, q[0], q[1])) { Minecraft.getInstance().gui.setScreen(new EcranCloche()); return true; }
		if (q != null && dans(zActivites, q[0], q[1])) { EcranActivites.demanderOuverture(Minecraft.getInstance(), false); return true; }
		for (int i = 0; i < Math.min(MONTREES, cartes.size()); i++) {
			Carte c = cartes.get(i);
			if (p == null) break;
			if (dans(c.oui, p[0], p[1])) { repondre(c, true); return true; }
			if (dans(c.non, p[0], p[1])) { repondre(c, false); return true; }
		}
		return false;
	}

	// ------------------------------------------------------------------ dessin (mêmes mesures et mêmes lettres que le suivi des quêtes)

	private static final int NUIT = 0xE0070D15, DETAIL = 0xFFB9CBDB, PAROLE = 0xFFEEF3F8, BORD = 0xFF4D86B4, OR = 0xFFE0B85C;
	private static final int S_CLOCHE = 0, S_VOTE = 1, S_CADEAU = 2, S_QUELQU_UN = 3;

	static void signe(GuiGraphicsExtractor g, int n, int x, int y, int c) {
		int s = Math.max(8, Suivi.p(36));
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/notifs/signes_" + Polices.echelle() + ".png"), x - s / 2, y - s / 2, (float) (n * s), 0F, s, s, s, s, s * 4, s, c);
	}

	/** La tête du joueur, ou un signe, dans un cadre de la couleur de la carte. */
	static void medaille(GuiGraphicsExtractor g, Carte c, int x, int y, int taille) {
		int b = Suivi.trait(2), t = Math.max(8, Math.round(taille / 8F) * 8);
		Suivi.rect(g, x - 2 * b, y - 2 * b, t + 4 * b, t + 4 * b, c.sorte.couleur);
		Suivi.rect(g, x - b, y - b, t + 2 * b, t + 2 * b, 0xFF04080D);
		var co = Minecraft.getInstance().getConnection();
		PlayerInfo i = co == null || c.nom.isEmpty() ? null : co.getPlayerInfo(c.nom);
		if (i == null) {
			g.fillGradient(x, y, x + t, y + t, 0xFF16283C, 0xFF0A1420);
			if (!c.medaille.isEmpty()) { Medailles.medaille(g, c.medaille, c.metal, x + t / 2, y + t / 2, t * .92 / Suivi.p(42), 0xFFFFFFFF); return; }
			if (c.info()) {
				String s = switch (c.famille) { case "gain" -> ""; case "groupe" -> "groupe"; case "alerte" -> "alerte"; case "monde" -> c.paquet.equals("palier") ? "marteau" : "epees"; case "exploit" -> "exploit"; default -> "quete"; };
				if (s.isEmpty()) signe(g, S_CADEAU, x + t / 2, y + t / 2, c.sorte.couleur); else Tera.signe(g, s, x + t / 2, y + t / 2, 34, c.sorte.couleur);
				return;
			}
			if (c.type.equals("courrier")) { Tera.signe(g, "lettre", x + t / 2, y + t / 2, 34, c.sorte.couleur); return; }
			signe(g, c.type.equals("vote") ? S_VOTE : c.type.equals("recompense") ? S_CADEAU : S_QUELQU_UN, x + t / 2, y + t / 2, c.sorte.couleur);
			return;
		}
		Identifier s = i.getSkin().body().texturePath();
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 8, 8, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 40, 8, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
	}

	private static int largeTouche(String k) { return k.isEmpty() ? 0 : Math.max(Suivi.p(25), (int) Math.ceil(Suivi.large(k, Suivi.LETTRE)) + Suivi.p(10)); }
	static int largeBouton(String touche, String mot) { int kl = largeTouche(touche); return (kl > 0 ? kl + Suivi.p(6) + Suivi.p(9) : Suivi.p(14)) + (int) Math.ceil(Suivi.large(mot, Suivi.BUT)) + Suivi.p(14); }

	/** Un bouton, avec sa touche dans un petit carré clair s'il en a une. Rend sa largeur. */
	static int bouton(GuiGraphicsExtractor g, String touche, String mot, int x, int y, boolean or, boolean dessus) {
		int h = Suivi.p(34), b = Suivi.trait(2), kl = largeTouche(touche), l = largeBouton(touche, mot);
		g.fillGradient(x, y, x + l, y + h, or ? dessus ? 0xFF8A6D30 : 0xFF6B5423 : dessus ? 0xFF24507A : 0xFF1A3850, or ? dessus ? 0xFF463611 : 0xFF2F2409 : dessus ? 0xFF12293F : 0xFF0B1A28);
		Suivi.encadre(g, x, y, l, h, b, or ? OR : BORD);
		int tx = x + Suivi.p(14);
		if (kl > 0) {
			int kh = Suivi.p(24), ky = y + (h - kh) / 2, kx = x + Suivi.p(6);
			Suivi.rect(g, kx, ky, kl, kh, 0xFFEEF3F8);
			lettre(g, touche, kx + (int) Math.round((kl - Suivi.large(touche, Suivi.LETTRE)) / 2), Suivi.base(ky + kh / 2.0, 0, 19));
			tx = kx + kl + Suivi.p(9);
		}
		Suivi.ecrire(g, Suivi.suite(mot, Suivi.BUT), tx, Suivi.base(y + h / 2.0, 0, 23), PAROLE);
		return l;
	}
	/** La touche, en sombre sur clair, sans ombre. */
	private static void lettre(GuiGraphicsExtractor g, String s, int x, int base) {
		int e = Polices.echelle();
		g.pose().pushMatrix();
		g.pose().translate(x, base - 7 * e);
		g.pose().scale(e);
		g.text(Minecraft.getInstance().font, Suivi.suite(s, Suivi.LETTRE), 0, 0, 0xFF0A1420, false);
		g.pose().popMatrix();
	}

	static String touche(@Nullable KeyMapping k) {
		String l = k == null || k.isUnbound() ? "" : k.getTranslatedKeyMessage().getString();
		return l.length() > 6 ? "" : l;
	}

	/** « Lunaria t'invite dans son groupe » : le nom en couleur, et la suite à la ligne si la place manque. Rend le bas. */
	static int phrase(GuiGraphicsExtractor g, Carte c, int x, int y, int l) { return phrase(g, c, x, y, l, true); }
	/** serre : une nouvelle tient sur une ligne (la cloche) ; sinon, deux au plus. */
	private static int phrase(GuiGraphicsExtractor g, Carte c, int x, int y, int l, boolean serre) {
		String s = c.phrase();
		boolean titre = c.nom.isEmpty();
		double wn = titre ? 0 : Suivi.large(c.nom, Suivi.GRAS) + Suivi.p(7), w = Suivi.large(s, titre ? Suivi.GRAS : Suivi.BUT);
		int h = Suivi.p(28);
		if (!titre) Suivi.ecrire(g, Suivi.suite(c.nom, Suivi.GRAS), x, Suivi.base(y + h / 2.0, 0, 23), c.sorte.couleur);
		boolean ligne = !titre && wn + w > l;
		if (ligne) { y += h; wn = 0; }
		for (String q : Suivi.couper(s, titre ? Suivi.GRAS : Suivi.BUT, l - wn, titre && c.info() && !serre ? 2 : 1)) { Suivi.ecrire(g, Suivi.suite(q, titre ? Suivi.GRAS : Suivi.BUT), x + (int) Math.round(wn), Suivi.base(y + h / 2.0, 0, 23), titre ? c.sorte.couleur : PAROLE); y += h; }
		return y;
	}

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.25, (t - image) / 1e9);
		image = t;
		if (son2 > 0 && t > son2) { son2 = 0; Sons.jouer(Sons.HARPE, .5, Math.pow(2, 10 / 12.0), .5); Sons.jouer(Sons.CLOCHE, .22, Math.pow(2, -2 / 12.0), .5); }
		avancer(dt);
		zCloche[2] = zActivites[2] = 0;
		for (Carte c : cartes) c.oui[2] = c.non[2] = 0;
		if (mc.player == null || Cinematique.bandes() >= .3) return;
		boolean ecran = mc.gui.screen() instanceof EcranCloche, souris = SourisLibre.active() || mc.gui.screen() instanceof ChatScreen;
		boolean activites = activites();
		if (cartes.isEmpty() && cloche.isEmpty() && lignes.isEmpty() && !activites && !souris && !ecran && !Interface.edite() && Suivi.cloche() == null) return;
		Suivi.regler();
		int e = Polices.echelle(), l = Math.min(g.guiWidth() * e, mc.getWindow().getWidth()), h = Math.min(g.guiHeight() * e, mc.getWindow().getHeight());
		int[] suivi = clocheSuivi(), naturel = Suivi.cloche();
		int haut = (Minicarte.bas() == 0 ? 54 : Minicarte.bas() + 4) * e, bas = suivi != null ? suivi[2] : haut, cote = Suivi.p(34);
		clocheX = suivi != null ? suivi[0] : l - Suivi.p(12) - cote - (Panneau.present() ? 24 * e : 0);
		clocheY = suivi != null ? suivi[1] : haut + Suivi.p(5);
		if (naturel != null) bas = naturel[2]; else if (suivi == null) bas = clocheY + cote;
		String porte = porteCloche();
		Interface.poser(g, porte, () -> {
			g.pose().pushMatrix();
			g.pose().scale(1F / e);
			double sx = souris ? Interface.sourisX(porte) : -1, sy = souris ? Interface.sourisY(porte) : -1;
			cloche(g, t, sx, sy, e, cote);
			if (activites) activites(g, sx, sy, e, cote, suivi != null ? Suivi.avantCloche() : 0, porte);
			g.pose().popMatrix();
		});
		if (!ecran || !lignes.isEmpty()) {
			List<Carte> cartes = ecran ? List.of() : !Notifs.cartes.isEmpty() || !Interface.edite() ? Notifs.cartes : List.of(exemple());
			int larg = Math.min(Suivi.p(500), (int) (l * .46)), y = bas + Suivi.p(12), droite = l, fin = h - 24 * e;
			if (y + Suivi.p(130) > fin && naturel != null) { droite = naturel[3] - Suivi.p(8); y = naturel[1] - Suivi.p(5); }   // le suivi prend toute la hauteur : à sa gauche
			hautCartes = y;
			int dr = droite, y0 = y;
			Interface.poser(g, "notifs", () -> cartes(g, cartes, dr, y0, larg, fin, souris ? Interface.sourisX("notifs") : -1, souris ? Interface.sourisY("notifs") : -1, e));
		}
	}
	private static Carte exemple() {
		EXEMPLE.type = "groupe"; EXEMPLE.nom = "Lunaria"; EXEMPLE.classe = mot("exemple"); EXEMPLE.niveau = 26; EXEMPLE.duree = 30; EXEMPLE.reste = 24; EXEMPLE.entre = 1;
		return EXEMPLE;
	}
	private static void cartes(GuiGraphicsExtractor g, List<Carte> cartes, int droite, int y, int larg, int fin, double mx, double my, int e) {
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		int y0 = y;
		Carte un = premiere() == null && !cartes.isEmpty() ? cartes.get(0) : premiere();
		int n = 0;
		for (int i = 0; i < Math.min(MONTREES, cartes.size()); i++) {
			Carte c = cartes.get(i);
			int hc = carte(g, c, droite, y, larg, c == un, mx, my, e, i > 0 ? fin : Integer.MAX_VALUE);
			if (hc == 0) break;
			y += hc + Suivi.p(10);
			n++;
		}
		int bas = y;
		int autres = cartes.size() - n;
		if (autres > 0) {
			String s = mot(autres > 1 ? "attendent" : "attend", autres);
			int w = (int) Math.ceil(Suivi.large(s, Suivi.FIN)) + Suivi.p(18) + Suivi.p(40);
			Suivi.fond(g, droite - w, y, w, Suivi.p(32), Suivi.p(40), 0xC4070D15);
			Suivi.ecrire(g, Suivi.suite(s, Suivi.FIN), droite - w + Suivi.p(40), Suivi.base(y + Suivi.p(16), 0, 21), PAROLE);
			y += Suivi.p(42);
		}
		for (int i = 0; i < Math.min(LIGNES, lignes.size()) && y + Suivi.p(34) <= fin; i++) y += ligne(g, lignes.get(i), droite, y, larg) + Suivi.p(6);
		if (!cartes.isEmpty()) hauteur = Math.max(Suivi.p(60), bas - y0 - Suivi.p(10));
		g.pose().popMatrix();
	}

	private static void avancer(double dt) {
		for (List<Carte> l : List.of(cartes, cloche, attente)) l.removeIf(c -> { if (c.fin != Double.MAX_VALUE) c.fin -= dt; return c.fin <= 0; });
		if (cloche.isEmpty()) alerte = false;
		if (Votes.occupe()) for (Carte c : List.copyOf(cartes)) if (!c.type.equals("groupe") && !c.famille.equals("groupe")) { cartes.remove(c); ranger(c, true); }
		var ouvert = Minecraft.getInstance().gui.screen();
		boolean combat = combat(), cache = ouvert != null && !(ouvert instanceof ChatScreen);                // derrière une fenêtre, on ne lit pas : une nouvelle attend
		if (combat) for (Carte c : List.copyOf(cartes)) if (!c.passe()) { cartes.remove(c); attente.add(c); }
		attente.removeIf(c -> { c.age += dt; return c.age > 30 && (c.type.equals("enligne") || c.famille.equals("groupe") || c.famille.equals("decouverte")); });      // trop tard pour ça
		if (Votes.occupe()) { for (Carte c : attente) ranger(c, true); attente.clear(); lignes.clear(); }
		else if (!combat && !attente.isEmpty()) { for (Carte c : attente) placer(c); attente.clear(); if (dt > 0) sonner(false); }
		lignes.removeIf(c -> (c.age += dt) > 60);
		if (!combat) for (int i = 0; i < Math.min(LIGNES, lignes.size()); i++) { Carte c = lignes.get(i); c.entre = Math.min(1, c.entre + dt / .4); if (!cache) c.reste -= dt; }
		lignes.removeIf(c -> c.reste <= 0);
		if (Minecraft.getInstance().gui.screen() instanceof EcranCloche) return;   // il lit la liste : le temps des cartes attend
		Carte un = premiere();
		for (int i = 0; i < Math.min(MONTREES, cartes.size()); i++) {
			Carte c = cartes.get(i);
			c.entre = Math.min(1, c.entre + dt / .34);
			if (!cache || !c.info()) c.reste -= dt;
			if (c == un) c.vue += dt;
		}
		for (Carte c : List.copyOf(cartes)) if (c.reste <= 0) { cartes.remove(c); ranger(c, true); }
	}

	/** La cloche. Quelque chose attend : elle brille et remue, avec sa touche à côté. */
	private static void cloche(GuiGraphicsExtractor g, long t, double mx, double my, int e, int cote) {
		int x = clocheX, y = clocheY, b = Suivi.trait(2);
		boolean dessus = mx >= x / e && mx < (x + cote) / e + 1 && my >= y / e && my < (y + cote) / e + 1;
		double s = t / 1e9 % 1.6 / 1.6, lueur = alerte ? .5 - .5 * Math.cos(s * 2 * Math.PI) : 0;
		if (lueur > 0) for (int i = 1; i <= 5; i++) { int d = b + i * Suivi.trait(3); Suivi.rect(g, x - d, y - d, cote + 2 * d, cote + 2 * d, (int) (lueur * 34) << 24 | 0xFFCF5C); }
		Suivi.rect(g, x - b, y - b, cote + 2 * b, cote + 2 * b, 0xFF04080D);
		g.fillGradient(x, y, x + cote, y + cote, dessus ? 0xFF24507A : 0xFF16324D, dessus ? 0xFF12293F : 0xFF0A1826);
		Suivi.encadre(g, x, y, cote, cote, b, Suivi.melange(dessus ? 0xFF8CC4EE : BORD, 0xFFFFE08A, lueur));
		double a = alerte && s > .6 ? Math.sin((s - .6) / .4 * Math.PI * 4) * .28 * (1 - s) / .4 : 0;
		g.pose().pushMatrix();
		g.pose().translate(x + cote / 2F, y + cote * .25F);
		g.pose().rotate((float) a);
		g.pose().scale(.62F);
		signe(g, S_CLOCHE, 0, Math.round(cote * .25F / .62F), Suivi.melange(0xFFDFF3FF, 0xFFFFE08A, lueur));
		g.pose().popMatrix();
		long neuves = cloche.stream().filter(c -> !c.lue).count();
		if (neuves > 0) {
			String n = String.valueOf(neuves);
			int w = Math.max(Suivi.p(21), (int) Math.ceil(Suivi.large(n, Suivi.LETTRE)) + Suivi.p(8)), h = Suivi.p(21), px = x + cote - w + Suivi.p(9), py = y - Suivi.p(9);
			Suivi.rect(g, px, py, w, h, 0xFFE9C77C);
			lettre(g, n, px + (int) Math.round((w - Suivi.large(n, Suivi.LETTRE)) / 2), Suivi.base(py + h / 2.0, 0, 19));
		}
		String k = touche(kCloche);
		if (alerte && !k.isEmpty()) coin(g, k, x, y + cote - Suivi.p(4));                    // en bas : en haut à droite, il y a le nombre
		zCloche[0] = x / e; zCloche[1] = y / e; zCloche[2] = zCloche[3] = Math.max(1, cote / e + 1);
	}

	/** Une touche dans un petit carré clair, à cheval sur le coin gauche d'un bouton. */
	private static void coin(GuiGraphicsExtractor g, String k, int x, int y) {
		int w = Math.max(Suivi.p(22), (int) Math.ceil(Suivi.large(k, Suivi.LETTRE)) + Suivi.p(8)), h = Suivi.p(22), px = x - Suivi.p(9), py = y - Suivi.p(9);
		Suivi.rect(g, px, py, w, h, 0xFFEEF3F8);
		lettre(g, k, px + (int) Math.round((w - Suivi.large(k, Suivi.LETTRE)) / 2), Suivi.base(py + h / 2.0, 0, 19));
	}

	/** « Activités », à gauche de la cloche : sa touche et son mot s'il y a la place, sinon un carré comme la cloche. libre : la place dans le bandeau (0 : hors du bandeau). */
	private static void activites(GuiGraphicsExtractor g, double mx, double my, int e, int cote, int libre, String porte) {
		String k = EcranActivites.nomTouche(), nom = mot("activites");
		boolean entier = largeBouton(k, nom) <= libre;
		int l = entier ? largeBouton(k, nom) : cote, x = clocheX - Suivi.p(entier ? 16 : 20) - l, y = clocheY, b = Suivi.trait(2);
		boolean dessus = mx * e >= x && mx * e < x + l && my * e >= y && my * e < y + cote;
		Suivi.rect(g, x - b, y - b, l + 2 * b, cote + 2 * b, 0xFF04080D);
		if (entier) bouton(g, k, nom, x, y, false, dessus);
		else {
			g.fillGradient(x, y, x + cote, y + cote, dessus ? 0xFF24507A : 0xFF16324D, dessus ? 0xFF12293F : 0xFF0A1826);
			Suivi.encadre(g, x, y, cote, cote, b, dessus ? 0xFF8CC4EE : BORD);
			Tera.signe(g, "quete", x + cote / 2, y + cote / 2, 24, 0xFFDFF3FF);
			if (!k.isEmpty()) coin(g, k, x, y);
		}
		zone(zActivites, x, y, l, cote, e);
		if (!dessus) return;
		String s = mot(entier ? "activites_bulle" : "activites_bulle_nom");
		int w = (int) Math.ceil(Suivi.large(s, Suivi.BUT)) + Suivi.p(28), h = Suivi.p(36), by = y + cote + Suivi.p(12), bx = Math.max((int) Math.ceil(Interface.gauche(porte) * e) + Suivi.p(4), Math.min(x + l / 2 - w / 2, (int) (Interface.droite(porte) * e) - Suivi.p(8) - w));
		Suivi.rect(g, bx, by, w, h, 0xF2070D15); Suivi.encadre(g, bx, by, w, h, Suivi.trait(1), 0xFF35506A);
		Suivi.ecrire(g, Suivi.suite(s, Suivi.BUT), bx + Suivi.p(14), Suivi.base(by + h / 2.0, 0, 23), PAROLE);
	}

	/** Une petite ligne : discrète, sans bouton ni temps qui passe ; elle apparaît et s'efface. Rend sa hauteur. */
	private static int ligne(GuiGraphicsExtractor g, Carte c, int droite, int y, int larg) {
		int gauche = Suivi.p(40), texte = gauche + Suivi.p(28), lm = larg - texte - Suivi.p(14), pas = Suivi.p(26);
		double wn = c.nom.isEmpty() ? 0 : Suivi.large(c.nom, Suivi.BUT) + Suivi.p(7);
		boolean deux = wn > 0 && wn + Suivi.large(c.phrase(), Suivi.FIN) > lm;
		List<String> t = Suivi.couper(c.phrase(), Suivi.FIN, deux ? lm : lm - wn, wn > 0 ? 1 : 2);
		double plus = wn;
		for (int i = 0; i < t.size(); i++) plus = Math.max(plus, Suivi.large(t.get(i), Suivi.FIN) + (deux ? 0 : wn));
		int n = t.size() + (deux ? 1 : 0), h = n * pas + Suivi.p(8), w = texte + (int) Math.ceil(plus) + Suivi.p(14), x = droite - w, yy = y + Suivi.p(4);
		double u = 1 - Math.pow(1 - c.entre, 3), avant = Voile.mettre(Voile.part() * u * Math.clamp(c.reste / .7, 0, 1));
		x += (int) Math.round((1 - u) * Suivi.p(26));
		Suivi.fond(g, x, y, w, h, Suivi.p(60), 0xA8070D15);
		Tera.signe(g, c.famille.equals("exploit") ? "exploit" : "attente", x + gauche + Suivi.p(9), y + h / 2, 18, c.sorte.couleur);
		if (wn > 0) Suivi.ecrire(g, Suivi.suite(c.nom, Suivi.BUT), x + texte, Suivi.base(yy + pas / 2.0, 0, 23), c.sorte.couleur);
		if (deux) yy += pas;
		for (String q : t) { Suivi.ecrire(g, Suivi.suite(q, Suivi.FIN), x + texte + (deux ? 0 : (int) Math.round(wn)), Suivi.base(yy + pas / 2.0, 0, 21), DETAIL); yy += pas; }
		Voile.mettre(avant);
		return h;
	}

	/** Une carte, bord droit en « droite ». Rend sa hauteur, ou 0 si elle ne tient pas au-dessus de « fin ». */
	private static int carte(GuiGraphicsExtractor g, Carte c, int droite, int y, int l, boolean touches, double mx, double my, int e, int fin) {
		int gauche = Suivi.p(40), tete = Math.max(8, Math.round(Suivi.p(64) / 8F) * 8), mots = gauche + tete + Suivi.p(18), lm = l - mots - Suivi.p(16);
		boolean boutons = !c.sorte.oui.isEmpty(), deux = !c.nom.isEmpty() && Suivi.large(c.nom, Suivi.GRAS) + Suivi.p(7) + Suivi.large(c.phrase(), Suivi.BUT) > lm;
		String d = c.detail();
		List<String> dits = d.isEmpty() ? List.of() : Suivi.couper(d, Suivi.FIN, lm, c.info() ? 2 : 1);
		int rangs = c.info() && c.nom.isEmpty() ? Suivi.couper(c.phrase(), Suivi.GRAS, lm, 2).size() : deux ? 2 : 1;
		int h = Math.max(Suivi.p(12) + Suivi.p(28) * rangs + Suivi.p(25) * dits.size() + (boutons ? Suivi.p(8) + Suivi.p(34) : 0) + Suivi.p(15), tete + Suivi.p(32));
		if (y + h > fin) return 0;
		double u = 1 - Math.pow(1 - c.entre, 3);
		int x = droite - l + (int) Math.round((1 - u) * (l + Suivi.p(24))), f16 = (int) (l * .16), un = Suivi.trait(1);
		Suivi.fond(g, x, y, l, h, f16, NUIT);
		Suivi.fond(g, x, y, l, un, f16, 0xFF35506A);
		medaille(g, c, x + gauche, y + Suivi.p(14), Suivi.p(64));
		int yy = phrase(g, c, x + mots, y + Suivi.p(10), lm, false);
		for (String q : dits) { Suivi.ecrire(g, Suivi.suite(q, Suivi.FIN), x + mots, Suivi.base(yy + Suivi.p(12), 0, 21), DETAIL); yy += Suivi.p(25); }
		if (boutons) {
			yy += Suivi.p(8);
			int bx = x + mots, bh = Suivi.p(34);
			for (int i = 0; i < 2; i++) {
				int[] z = i == 0 ? c.oui : c.non;
				String k = touches ? touche(i == 0 ? kOui : kNon) : "", m = mot(i == 0 ? c.sorte.oui : c.sorte.non);
				boolean dessus = mx * e >= bx && mx * e < bx + largeBouton(k, m) && my * e >= yy && my * e < yy + bh;
				int w = bouton(g, k, m, bx, yy, i == 0, dessus);
				zone(z, bx, yy, w, bh, e);
				bx += w + Suivi.p(12);
			}
		}
		int filet = Suivi.trait(3), lf = l - gauche, plein = (int) Math.round(lf * Math.clamp(c.reste / c.duree, 0, 1));
		Suivi.rect(g, x + gauche, y + h - filet, lf, filet, 0x1FFFFFFF);
		Suivi.rect(g, x + l - plein, y + h - filet, plein, filet, c.sorte.couleur);
		return h;
	}
	private static void zone(int[] z, int x, int y, int w, int h, int e) { z[0] = x / e; z[1] = y / e; z[2] = Math.max(1, w / e); z[3] = Math.max(1, h / e); }
}
