package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Activités (/activites, /missions, la touche O au départ, ou le bouton à côté de la cloche) : ce qu'il y a à faire maintenant, et trouver un groupe. Serveur : ElyndraPNJ, Activites.
 * Il n'envoie que ce que le joueur connaît déjà : le reste n'est qu'un nombre (« ??? »). Les heures de fin sont celles du serveur, ramenées à l'horloge d'ici.
 */
final class EcranActivites extends EcranMenu {
	private static final int L = 1180, H = 744, MOTS = 6;
	private static final int PRET = 0, ATTENTE = 1, CHASSE = 2, BAS = 3, DEDANS = 4;
	private static final String[] ONGLETS = { "faire", "groupe" };

	private record Mission(String nom, String icone, int fait, int but, long or, long xp, int eclats, boolean cle) { boolean finie() { return fait >= but; } }
	private record Missions(@Nullable List<Mission> jour, @Nullable Mission semaine, int echange, int bonusOr, int bonusEclats, long finJour, long finSemaine, int insignes) {}
	private record Donjon(String id, String nom, int conseille, int entree, int etat, long fin, int pleines, int parJour, boolean seul) {}
	private record Monde(String sorte, String nom, int niveau, int vie, long fin, String mots, String aide, String signe) {}
	private record Joueur(UUID u, String nom, int voie, int niveau, String donjon, int mot, int taille, boolean envoye, boolean invite) {}
	private record Annonce(String donjon, int mot, long fin) {}
	private record Recherche(int taille, int places, boolean droit, @Nullable Annonce moi, List<Joueur> demandes, List<Joueur> l) {}

	private @Nullable Missions missions;
	private @Nullable List<Donjon> donjons;
	private @Nullable List<Monde> monde;
	private @Nullable Recherche recherche;
	private int inconnus, onglet;
	/** L'horloge du serveur moins la nôtre, en ms. */
	private long decalage;

	/** Le donjon choisi à gauche (vide : tous), et le mot qui dira ce qu'on cherche. */
	private String choisi = "";
	private int mot;
	/** La mission qu'on veut échanger alors qu'elle est commencée : on demande d'abord. */
	private int echanger = -1;
	private double defil;
	private int defilMax, defilAvant, taille;
	private int vueHaut = Integer.MIN_VALUE, vueBas = Integer.MAX_VALUE;
	private String aide = "";

	EcranActivites(JsonObject d) { super("activites", d); lire(d); }

	// ------------------------------------------------------------------ la touche (O au départ) et les accès depuis les autres menus

	private static @Nullable KeyMapping touche;
	static void touche(KeyMapping k) { touche = k; }
	static void tic(Minecraft mc) { boolean oui = false; while (touche != null && touche.consumeClick()) oui = true; if (oui && mc.gui.screen() == null) demanderOuverture(mc, false); }
	/** Le serveur connaît-il ce menu ? Sinon, aucun bouton n'y mène. */
	static boolean possible(Minecraft mc) { return mc.getConnection() != null && mc.getConnection().getCommands().getRoot().getChild("activites") != null; }
	/** Le nom de la touche ; vide s'il n'y en a pas. */
	static String nomTouche() { return Notifs.touche(touche); }
	static void demanderOuverture(Minecraft mc, boolean groupe) { if (possible(mc)) { Notifs.connues(); Notifs.oterDecouverte(); } if (possible(mc)) mc.getConnection().sendCommand(groupe ? "activites groupe" : "activites"); }

	// ------------------------------------------------------------------ données

	/** Le serveur n'envoie que les parties qui ont changé ; à l'ouverture, toutes. */
	@Override
	void lire(JsonObject d) {
		long t = somme(d, "t");
		Missions m = missions;
		if (d.has("missions")) {
			JsonObject o = d.getAsJsonObject("missions");
			List<Mission> j = o.has("jour") ? tous(o, "jour", 8, EcranActivites::mission) : null;
			m = new Missions(j, o.has("semaine") ? mission(o.getAsJsonObject("semaine")) : null, nombre(o, "echange", 0, 99, 0), nombre(o, "bor", 0, 9_999_999, 0), nombre(o, "bec", 0, 9999, 0), o.has("finj") ? somme(o, "finj") : 0, o.has("fins") ? somme(o, "fins") : 0, nombre(o, "insignes", 0, 99_999_999, -1));
		}
		List<Donjon> l = donjons;
		int inc = inconnus;
		if (d.has("donjons")) {
			JsonObject o = d.getAsJsonObject("donjons");
			l = tous(o, "l", 20, x -> new Donjon(mot(x, "id", 40), mot(x, "n", 80), nombre(x, "c", 0, 9999), nombre(x, "e", 0, 9999), nombre(x, "etat", 0, 4), x.has("fin") ? somme(x, "fin") : 0, nombre(x, "p", 0, 99), nombre(x, "pm", 1, 99), oui(x, "seul")));
			inc = nombre(o, "inconnus", 0, 99);
		}
		List<Monde> w = !d.has("monde") ? monde : tous(d, "monde", 8, x -> new Monde(mot(x, "k", 20), mot(x, "n", 80), nombre(x, "niv", 0, 9999, 0), nombre(x, "vie", 0, 100, 0), x.has("fin") ? somme(x, "fin") : 0, mot(x, "mots", 60), mot(x, "aide", 160), mot(x, "signe", 20)));
		Recherche r = recherche;
		if (d.has("recherche")) {
			JsonObject o = d.getAsJsonObject("recherche"), a = o.has("moi") ? o.getAsJsonObject("moi") : null;
			r = new Recherche(nombre(o, "taille", 1, 40), nombre(o, "places", 1, 40), oui(o, "droit"), a == null ? null : new Annonce(mot(a, "d", 40), nombre(a, "mot", 0, MOTS - 1), somme(a, "fin")), tous(o, "demandes", 40, EcranActivites::joueur), tous(o, "l", 200, EcranActivites::joueur));
		}
		int on = nombre(d, "onglet", 0, 1, onglet);
		if (m == null || l == null || w == null || r == null) throw new IllegalStateException("incomplet");
		boolean neuf = recherche == null;
		missions = m; donjons = l; inconnus = inc; monde = w; recherche = r;
		decalage = t - System.currentTimeMillis();
		if (d.has("onglet")) aller(on);
		if (neuf && r.moi != null) mot = r.moi.mot;
		if (!choisi.isEmpty() && donjon(choisi) == null) choisi = "";
		if (echanger >= 0 && (m.echange == 0 || m.jour == null || echanger >= m.jour.size())) echanger = -1;
	}
	private static <T> List<T> tous(JsonObject o, String k, int max, Function<JsonObject, T> f) { List<T> l = new ArrayList<>(); for (JsonElement x : liste(o, k, max)) l.add(f.apply(x.getAsJsonObject())); return List.copyOf(l); }
	private static Mission mission(JsonObject o) { return new Mission(mot(o, "n", 120), mot(o, "ic", 120), nombre(o, "f", 0, Integer.MAX_VALUE), nombre(o, "b", 1, Integer.MAX_VALUE), somme(o, "or"), somme(o, "xp"), nombre(o, "ec", 0, 9999, 0), oui(o, "cle")); }
	private static Joueur joueur(JsonObject o) { return new Joueur(UUID.fromString(mot(o, "u", 36)), mot(o, "n", 40), nombre(o, "v", 0, 4), nombre(o, "niv", 0, 99999), mot(o, "d", 40), nombre(o, "mot", 0, MOTS - 1, 0), nombre(o, "taille", 1, 40, 1), oui(o, "envoye"), oui(o, "invite")); }
	private @Nullable Donjon donjon(String id) { for (Donjon d : donjons) if (d.id.equals(id)) return d; return null; }

	// ------------------------------------------------------------------ gestes

	private void aller(int i) { onglet = i; defil = 0; echanger = -1; }
	private void onglet(int i) { if (i == onglet) return; Echange.clic(1.1F); taire(); aller(i); }
	private void choisir(String id) { Echange.clic(1.1F); taire(); choisi = id; defil = 0; }
	private void non(String k) { Echange.clic(.6F); dire(tr("activites." + k), false); }
	private void geste(String action, String... x) { if (demander(action, x)) { Echange.clic(1.2F); echanger = -1; } }
	/** Un clic sur un donjon du premier onglet : chercher un groupe pour lui. */
	private void vers(Donjon d) { if (d.seul) { non("enseul"); return; } onglet(1); choisi = d.id; }

	private void chercher() {
		Donjon d = donjon(choisi);
		if (d == null) non("choisisdonjon");
		else if (d.etat == BAS) non("tropbas");
		else geste("chercher", "d", d.id, "mot", String.valueOf(mot));
	}
	/** Pourquoi on ne peut pas inviter ou rejoindre ce joueur ; vide : on peut. */
	private String empeche(Joueur j) {
		Donjon d = donjon(j.donjon);
		if (d == null || d.etat == BAS) return "tropbas";
		if (j.taille > 1) return recherche.taille > 1 ? "quittedabord" : "";
		return !recherche.droit ? "chefseul" : recherche.taille >= recherche.places ? "complet" : "";
	}

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_RIGHT || c == GLFW.GLFW_KEY_LEFT) { onglet(1 - onglet); return true; }
		if (touche != null && touche.matches(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { defil = Math.max(0, defil - v * p(62)); return true; }
	@Override boolean ailleurs() { echanger = -1; return true; }

	// ------------------------------------------------------------------ dessin

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(24)), m = p(20);
		aide = "";
		defilMax = 0;
		fenetre(g, x, y, w, h, BORD);
		signe(g, "quete", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, tr("activites"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int oy = y + p(60), oh = p(48), cw = w - 2 * m, ow = cw / 2;
		Suivi.rect(g, x + m, oy + oh, cw, Suivi.trait(1), LISERE);
		for (int i = 0; i < 2; i++) {
			int n = i, ox = x + m + i * ow, combien = i == 1 ? recherche.demandes.size() : 0;
			boolean la = onglet == i, survol = zone("onglet." + i, ox, oy, ow, oh, () -> onglet(n));
			String nom = tr("activites." + ONGLETS[i]), chiffre = String.valueOf(combien);
			int police = la ? Suivi.GRAS : Suivi.BUT, tl = large(nom, police), r = Math.max(p(24), large(chiffre, Suivi.LETTRE) + p(12)), d = ox + (ow - tl - (combien > 0 ? r + p(10) : 0)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			texte(g, nom, police, d, oy + oh / 2, la || survol ? CLAIR : DOUX);
			if (combien > 0) { int px = d + tl + p(10), k = p(24); Suivi.rect(g, px, oy + (oh - k) / 2, r, k, 0xFFB3402E); centre(g, chiffre, Suivi.LETTRE, px + r / 2, oy + oh / 2, 0xFFFFFFFF); }
		}
		int by = oy + oh + p(16), bas = y + h - p(44), bx = x + m;
		if (onglet == 0) faire(g, bx, by, cw, bas - by); else groupe(g, bx, by, cw, bas - by);
		String s = mot() != null ? mot() : !aide.isEmpty() ? aide : tr(onglet == 0 ? "activites.piedfaire" : "activites.piedgroupe");
		for (String q : Suivi.couper(s, Suivi.FIN, cw, 1)) centre(g, q, Suivi.FIN, x + w / 2, y + h - p(22), mot() == null ? PALE : motBien() ? VERT : REFUS);
	}
	private void aide(boolean dessus, String k, Object... a) { if (dessus) aide = tr("activites." + k, a); }

	/** Le temps qui reste : « 2 j 4 h », « 3 h 12 », « 12 min », « 40 s ». */
	private String reste(long fin) {
		long s = Math.max(1, (fin - System.currentTimeMillis() - decalage + 999) / 1000);
		return s >= 172800 ? tr("activites.jours", s / 86400) : s >= 86400 ? tr("activites.jour", s % 86400 / 3600) : s >= 3600 ? tr("activites.heures", s / 3600, String.format("%02d", s % 3600 / 60)) : s >= 60 ? tr("activites.minutes", (s + 59) / 60) : tr("activites.secondes", s);
	}
	private void titre(GuiGraphicsExtractor g, String s, String droite, int x, int milieu, int w) {
		int d = droite.isEmpty() ? 0 : large(droite, Suivi.FIN) + p(12);
		partie(g, s, x, milieu, w - d);
		if (d > 0) droite(g, droite, Suivi.FIN, x + w, milieu, PALE);
	}

	// ---- premier onglet : que faire ?

	private void faire(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(560), e = p(16), n = p(18), b = w - a - e, xb = x + a + e;
		if (missions.jour == null) {
			panneau(g, x, y, a, h, FIN);
			signe(g, "quete", x + a / 2, y + h / 2 - p(60), 34, SIGNE);
			centre(g, tr("activites.pasdemissions"), GRAND, x + a / 2, y + h / 2 - p(8), CLAIR);
			int yy = y + h / 2 + p(30);
			for (String s : Suivi.couper(tr("activites.pasdemissions2"), Suivi.FIN, a - p(80), 3)) { centre(g, s, Suivi.FIN, x + a / 2, yy, DOUX); yy += p(26); }
		} else {
			int hs = missions.semaine == null ? 0 : p(154), hv = missions.insignes < 0 ? 0 : p(42), hj = h - (hs > 0 ? hs + e : 0) - (hv > 0 ? hv + p(12) : 0);
			panneau(g, x, y, a, hj, FIN);
			titre(g, tr("activites.dujour"), tr("activites.encore", reste(missions.finJour)), x + n, y + p(24), a - 2 * n);
			int nb = Math.max(1, missions.jour.size()), pas = (hj - p(44) - p(44)) / nb, faites = 0;
			for (int i = 0; i < missions.jour.size(); i++) { Mission m = missions.jour.get(i); if (m.finie()) faites++; mission(g, m, i, x + n, y + p(44) + i * pas, a - 2 * n, pas); }
			int yy = y + hj - p(24);
			filet(g, x + n, y + hj - p(44), a - 2 * n);
			for (int i = 0; i < nb; i++) pastille(g, x + n + p(7) + i * p(20), yy, i < faites);
			coupe(g, tr(faites >= nb ? "activites.bonusfait" : "activites.bonus", argent(missions.bonusOr), missions.bonusEclats), Suivi.FIN, x + n + nb * p(20) + p(8), yy, a - 2 * n - nb * p(20) - p(8), faites >= nb ? VERT : ORCLAIR);
			if (hs > 0) {
				int ys = y + hj + e;
				panneau(g, x, ys, a, hs, 0xFF6B5423);
				titre(g, tr("activites.semaine"), tr("activites.encore", reste(missions.finSemaine)), x + n, ys + p(24), a - 2 * n);
				mission(g, missions.semaine, -1, x + n, ys + p(44), a - 2 * n, hs - p(50));
			}
			if (hv > 0) {
				int yv = y + h - hv;
				boolean la = zone("veille", x, yv, a, hv, () -> geste("veille"));
				Suivi.rect(g, x, yv, a, hv, la ? 0x601A3850 : 0x60060B12);
				cadre(g, x, yv, a, hv, Suivi.trait(1), la ? BORD : FIN);
				signe(g, "coffre", x + n + p(9), yv + hv / 2, 18, la ? CLAIR : SIGNE);
				texte(g, tr("activites.veille"), Suivi.BUT, x + n + p(30), yv + hv / 2, la ? CLAIR : DOUX);
				droite(g, tr(missions.insignes > 1 ? "activites.insignes" : "activites.insigne", argent(missions.insignes)), Suivi.GRAS, x + a - n, yv + hv / 2, ORCLAIR);
				aide(la, "aideveille");
			}
		}

		int yb = y;
		if (!monde.isEmpty()) {
			int hm = p(48) + monde.size() * p(44);
			panneau(g, xb, yb, b, hm, FIN);
			titre(g, tr("activites.encemoment"), "", xb + n, yb + p(24), b - 2 * n);
			for (int i = 0; i < monde.size(); i++) evenement(g, monde.get(i), xb + n, yb + p(62) + i * p(44), b - 2 * n);
			yb += hm + e;
		}
		int hd = y + h - yb, nb = donjons.size() + (inconnus > 0 ? 1 : 0), pas = nb == 0 ? 0 : Math.min(p(58), (hd - p(50)) / nb);
		panneau(g, xb, yb, b, hd, FIN);
		titre(g, tr("activites.donjons"), "", xb + n, yb + p(24), b - 2 * n);
		if (nb == 0) centre(g, tr("activites.aucundonjon"), Suivi.BUT, xb + b / 2, yb + hd / 2, PALE);
		for (int i = 0; i < donjons.size(); i++) donjon(g, donjons.get(i), xb + p(8), yb + p(44) + i * pas, b - p(16), pas, i > 0);
		if (inconnus > 0) {
			int yy = yb + p(44) + donjons.size() * pas, mi = yy + pas / 2;
			if (!donjons.isEmpty()) filet(g, xb + n, yy, b - 2 * n);
			rond(g, "?", xb + p(18), mi, 0xFF2B3947, GRIS);
			int l = texte(g, "???", Suivi.GRAS, xb + p(68), mi, GRIS);
			texte(g, tr(inconnus > 1 ? "activites.inconnus" : "activites.inconnu", inconnus), Suivi.FIN, xb + p(68) + l + p(14), mi, PALE);
		}
	}
	/** Un petit losange plein (doré) ou vide. */
	private static void pastille(GuiGraphicsExtractor g, int cx, int cy, boolean plein) {
		int r = p(6);
		for (int i = -r; i <= r; i++) { int l = r - Math.abs(i); if (plein || l < Suivi.trait(2)) Suivi.rect(g, cx - l, cy + i, 2 * l + 1, 1, plein ? OR : 0xFF5F7488); else { Suivi.rect(g, cx - l, cy + i, Suivi.trait(2), 1, 0xFF5F7488); Suivi.rect(g, cx + l + 1 - Suivi.trait(2), cy + i, Suivi.trait(2), 1, 0xFF5F7488); } }
	}
	/** Le niveau d'un donjon dans son petit carré. x : bord gauche. */
	private static void rond(GuiGraphicsExtractor g, String s, int x, int milieu, int bord, int c) {
		int k = p(36);
		g.fillGradient(x, milieu - k / 2, x + k, milieu - k / 2 + k, 0xFF0A131E, 0xFF142030);
		cadre(g, x, milieu - k / 2, k, k, Suivi.trait(1), bord);
		centre(g, s, Suivi.GRAS, x + k / 2, milieu, c);
	}
	private static String gain(Mission m) {
		StringBuilder b = new StringBuilder(tr("activites.pieces", argent(m.or)));
		if (m.xp > 0) b.append(", ").append(tr("activites.xp", argent(m.xp)));
		if (m.eclats > 0) b.append(", ").append(tr("activites.eclats", m.eclats));
		if (m.cle) b.append(", ").append(tr("activites.cle"));
		return b.toString();
	}
	/** i : sa place dans la liste du jour, -1 pour celle de la semaine. */
	private void mission(GuiGraphicsExtractor g, Mission m, int i, int x, int y, int w, int h) {
		int c = p(52), mi = y + h / 2, tx = x + c + p(16), tw = x + w - tx;
		boolean fini = m.finie(), sur = i >= 0 && !fini && missions.echange > 0, demande = echanger == i && i >= 0;
		if (i > 0) filet(g, x, y, w);
		cellule(g, x, mi - c / 2, c, fini ? 0xFF3E7A52 : LISERE, false);
		Dessins.objet(g, m.icone, x + c / 2, mi, 32, false);
		if (demande) {
			texte(g, tr("activites.perdu"), Suivi.FIN, tx, mi, ORANGE);
			int d = petit(g, "non", tr("activites.non"), null, x + w, mi - p(18), p(36), p(70), p(36), 3, () -> { Echange.clic(1); echanger = -1; });
			petit(g, "oui", tr("activites.echanger"), null, d, mi - p(18), p(36), p(100), p(36), 0, () -> geste("changer", "i", String.valueOf(i)));
			return;
		}
		String n = tr("activites.sur", argent(m.fait), argent(m.but));
		int nl = fini ? p(20) : large(n, Suivi.GRAS), un = mi - p(24), trois = mi + p(25);
		coupe(g, m.nom, Suivi.GRAS, tx, un, tw - nl - p(12), fini ? VERT : CLAIR);
		if (fini) signe(g, "coche", x + w - p(9), un, 18, VERT); else droite(g, n, Suivi.GRAS, x + w, un, ORCLAIR);
		barre(g, tx, mi - p(4), tw, p(9), m.fait / (double) m.but, fini ? VERT : i < 0 ? OR : SIGNE);
		coupe(g, fini ? tr("activites.payee") : gain(m), Suivi.FIN, tx, trois, tw - (sur ? p(40) : 0), fini ? PALE : DOUX);
		if (sur) {
			int k = p(28);
			boolean la = zone("changer." + i, x + w - k, trois - k / 2, k, k, () -> { if (m.fait > 0) { Echange.clic(1); taire(); echanger = i; } else geste("changer", "i", String.valueOf(i)); });
			signe(g, "echange", x + w - k / 2, trois, 18, la ? CLAIR : SIGNE);
			aide(la, "aidechanger");
		}
	}
	private void evenement(GuiGraphicsExtractor g, Monde m, int x, int milieu, int w) {
		if (m.sorte.equals("fete")) { fete(g, m, x, milieu, w); return; }
		boolean boss = m.sorte.equals("boss"), bientot = m.sorte.equals("bientot");
		int c = boss || bientot ? 0xFFFF8A72 : m.sorte.equals("attaque") ? ORANGE : 0xFFC992FF;
		signe(g, boss || bientot ? "epees" : m.sorte.equals("attaque") ? "alerte" : "couronne", x + p(18), milieu, 24, c);
		String s = boss || bientot ? m.nom : tr("activites." + m.sorte), d = boss ? tr("activites.vie", m.vie, reste(m.fin)) : bientot ? tr("activites.dans", reste(m.fin)) : tr("activites." + m.sorte + "2");
		int dl = large(d, Suivi.FIN);
		coupe(g, s, Suivi.GRAS, x + p(50), milieu, w - p(62) - dl, CLAIR);
		droite(g, d, Suivi.FIN, x + w, milieu, DOUX);
	}
	/** Noël, le Nouvel An : son nom, ce qu'il y a à faire, le temps qui reste ; la phrase entière en bas de la fenêtre quand on la vise. */
	private void fete(GuiGraphicsExtractor g, Monde m, int x, int milieu, int w) {
		if (zone("fete." + m.nom, x, milieu - p(21), w, p(42), () -> {}) && !m.aide.isEmpty()) aide = m.aide;
		if (m.signe.equals("cadeau")) { g.pose().pushMatrix(); g.pose().translate(x + p(18), milieu); g.pose().scale(.78F); Notifs.signe(g, 2, 0, 0, 0xFFA5E08E); g.pose().popMatrix(); }
		else signe(g, "glyphe", x + p(18), milieu, 24, 0xFFFFE08A);
		String d = m.fin > 0 ? tr("activites.encore", reste(m.fin)) : "";
		int dl = large(d, Suivi.FIN), libre = w - p(62) - dl;
		String s = court(m.nom, Suivi.GRAS, libre);
		int l = texte(g, s, Suivi.GRAS, x + p(50), milieu, CLAIR);
		if (libre - l > p(60)) coupe(g, m.mots, Suivi.FIN, x + p(50) + l + p(14), milieu, libre - l - p(14), ORCLAIR);
		droite(g, d, Suivi.FIN, x + w, milieu, DOUX);
	}
	private void donjon(GuiGraphicsExtractor g, Donjon d, int x, int y, int w, int h, boolean trait) {
		int mi = y + h / 2, bord = x + w - p(10);
		boolean bas = d.etat == BAS, la = zone("donjon." + d.id, x, y + p(2), w, h - p(4), () -> vers(d));
		if (trait) filet(g, x + p(10), y, w - p(20));
		if (la) Suivi.rect(g, x, y + p(2), w, h - p(4), 0x12FFFFFF);
		rond(g, String.valueOf(d.conseille), x + p(10), mi, bas ? 0xFF2B3947 : 0xFF6B5423, bas ? GRIS : ORCLAIR);
		String s = switch (d.etat) { case ATTENTE -> reste(d.fin); case CHASSE -> tr("activites.chasse", reste(d.fin)); case BAS -> tr("activites.niveau", d.entree); case DEDANS -> tr("activites.dedans"); default -> tr("activites.pret"); };
		int c = switch (d.etat) { case ATTENTE -> DOUX; case CHASSE -> ORANGE; case BAS -> GRIS; case DEDANS -> ORCLAIR; default -> VERT; };
		int e = etiquette(g, s, switch (d.etat) { case ATTENTE -> "sablier"; case CHASSE -> "epee"; case BAS -> "cadenas"; case DEDANS -> "pied"; default -> "coche"; }, bord, mi, c, false), px = bord - e - p(16);
		if (!bas && d.parJour <= 5) { for (int i = 0; i < d.parJour; i++) pastille(g, px - p(7) - (d.parJour - 1 - i) * p(18), mi, i < d.pleines); px -= d.parJour * p(18) + p(12); }
		int tw = px - x - p(60);
		int l = texte(g, court(d.nom, Suivi.GRAS, d.seul ? tw - p(28) : tw), Suivi.GRAS, x + p(60), mi, bas ? GRIS : CLAIR);
		if (d.seul) signe(g, "perso", x + p(60) + l + p(18), mi, 18, PALE);
		if (la) aide = d.etat == BAS ? tr("activites.aidebas", d.entree) : d.etat == CHASSE ? tr("activites.aidechasse") : tr(d.pleines > 1 ? "activites.aidepleines" : d.pleines == 1 ? "activites.aidepleine" : "activites.aidevide", d.pleines);
		if (la && d.seul) aide = tr("activites.enseul") + " " + aide;
	}
	private static String court(String s, int police, int w) { List<String> l = Suivi.couper(s, police, w, 1); return l.isEmpty() ? "" : l.get(0); }

	// ---- second onglet : trouver un groupe

	private void groupe(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(388), e = p(16), n = p(18), b = w - a - e, xb = x + a + e;
		List<Donjon> l = donjons.stream().filter(d -> !d.seul).toList();
		panneau(g, x, y, a, h, FIN);
		titre(g, tr("activites.pourou"), "", x + n, y + p(24), a - 2 * n);
		int pas = Math.min(p(56), (h - p(52)) / (l.size() + 1));
		for (int i = -1; i < l.size(); i++) {
			Donjon d = i < 0 ? null : l.get(i);
			String id = d == null ? "" : d.id;
			int yy = y + p(44) + (i + 1) * pas, mi = yy + pas / 2, combien = (int) recherche.l.stream().filter(j -> d == null || j.donjon.equals(id)).count();
			boolean ici = choisi.equals(id), bas = d != null && d.etat == BAS, la = zone("pour." + id, x + p(8), yy, a - p(16), pas - p(4), () -> choisir(id));
			if (ici) { Suivi.fond(g, x + p(8), yy, a - p(16), pas - p(4), p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), pas - p(4), OR); }
			else if (la) Suivi.rect(g, x + p(8), yy, a - p(16), pas - p(4), 0x12FFFFFF);
			mi -= p(2);
			if (d != null) rond(g, String.valueOf(d.conseille), x + p(20), mi, bas ? 0xFF2B3947 : ici ? OR : 0xFF6B5423, bas ? GRIS : ORCLAIR);
			else signe(g, "groupe", x + p(38), mi, 24, ici ? ORCLAIR : SIGNE);
			coupe(g, d == null ? tr("activites.tous") : d.nom, ici ? Suivi.GRAS : Suivi.BUT, x + p(68), mi, a - p(68) - p(combien > 0 ? 46 : 20), bas ? GRIS : ici || la ? CLAIR : DOUX);
			if (combien > 0) droite(g, String.valueOf(combien), Suivi.GRAS, x + a - n - p(6), mi, VERT);
		}

		int hm = moi(g, xb, y, b), yl = y + hm + e, hl = h - hm - e;
		liste(g, xb, yl, b, hl);
	}
	/** Le panneau de sa propre recherche. Rend sa hauteur. */
	private int moi(GuiGraphicsExtractor g, int x, int y, int w) {
		int n = p(18);
		Annonce a = recherche.moi;
		if (a != null) {
			int h = p(88);
			Donjon d = donjon(a.donjon);
			panneau(g, x, y, w, h, 0xFF3E7A52);
			g.fillGradient(x, y, x + w, y + h, 0x207BE39A, 0x007BE39A);
			signe(g, "loupe", x + p(36), y + h / 2, 24, VERT);
			int bw = Math.max(p(130), large(tr("activites.arreter"), Suivi.BUT) + p(28)), tw = w - p(66) - bw - 2 * n;
			coupe(g, tr("activites.tucherches", d == null ? "???" : d.nom), Suivi.GRAS, x + p(66), y + p(30), tw, CLAIR);
			coupe(g, tr("activites.mot" + a.mot) + ", " + tr("activites.encore", reste(a.fin)), Suivi.FIN, x + p(66), y + p(58), tw, DOUX);
			bouton(g, tr("activites.arreter"), null, x + w - n - bw, y + p(23), bw, p(42), 3, zone("arreter", x + w - n - bw, y + p(23), bw, p(42), () -> geste("arreter")));
			return h;
		}
		if (!recherche.droit || recherche.taille >= recherche.places) {
			int h = p(64);
			panneau(g, x, y, w, h, FIN);
			signe(g, "groupe", x + p(36), y + h / 2, 24, SIGNE);
			coupe(g, tr(recherche.droit ? "activites.complet" : "activites.chefseul"), Suivi.BUT, x + p(66), y + h / 2, w - p(84), DOUX);
			return h;
		}
		int h = p(196), k = (w - 2 * n - 2 * p(10)) / 3, ch = p(38);
		panneau(g, x, y, w, h, FIN);
		titre(g, tr("activites.tarecherche"), "", x + n, y + p(24), w - 2 * n);
		for (int i = 0; i < MOTS; i++) {
			int m = i, cx = x + n + i % 3 * (k + p(10)), cy = y + p(44) + i / 3 * (ch + p(8));
			boolean ici = mot == i, la = zone("mot." + i, cx, cy, k, ch, () -> { Echange.clic(1.1F); mot = m; });
			g.fillGradient(cx, cy, cx + k, cy + ch, ici ? 0xFF3A2F18 : la ? 0xFF1A2C3F : 0xFF0E1927, ici ? 0xFF1B170E : 0xFF0A131E);
			cadre(g, cx, cy, k, ch, Suivi.trait(ici ? 2 : 1), ici ? OR : la ? BORD : LISERE);
			String s = court(tr("activites.mot" + i), Suivi.FIN, k - p(16));
			centre(g, s, Suivi.FIN, cx + k / 2, cy + ch / 2, ici ? ORCLAIR : la ? CLAIR : DOUX);
		}
		Donjon d = donjon(choisi);
		boolean oui = d != null && d.etat != BAS;
		int by = y + h - p(54), bw = Math.max(p(190), large(tr("activites.chercher"), Suivi.GRAS) + p(56));
		coupe(g, d == null ? tr("activites.choisisdonjon") : !oui ? tr("activites.tropbas") : d.nom, oui ? Suivi.GRAS : Suivi.FIN, x + n, by + p(21), w - 2 * n - bw - p(16), oui ? CLAIR : PALE);
		bouton(g, tr("activites.chercher"), "loupe", x + w - n - bw, by, bw, p(42), oui ? 1 : 2, zone("chercher", x + w - n - bw, by, bw, p(42), this::chercher) && oui);
		return h;
	}

	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		List<Joueur> l = recherche.l.stream().filter(j -> (choisi.isEmpty() || j.donjon.equals(choisi)) && recherche.demandes.stream().noneMatch(q -> q.u.equals(j.u))).toList(), r = recherche.demandes;       // celui qui attend une réponse est déjà en haut
		if (l.isEmpty() && r.isEmpty()) {
			panneau(g, x, y, w, h, FIN);
			int c = y + h / 2 + p(12);
			signe(g, "groupe", x + w / 2, c - p(58), 34, SIGNE);
			centre(g, tr("activites.personne"), GRAND, x + w / 2, c - p(8), CLAIR);
			centre(g, tr("activites.personne2"), Suivi.FIN, x + w / 2, c + p(28), DOUX);
			return;
		}
		int rh = p(60), pas = rh + p(6), total = (r.isEmpty() ? 0 : p(32) + r.size() * pas + p(8)) + (l.isEmpty() ? 0 : p(32) + l.size() * pas) - p(6);
		int yy = y + defiler(g, x, y, w, h, total), lw = defilMax > 0 ? w - p(14) : w;
		if (!r.isEmpty()) {
			partie(g, tr("activites.repondre"), x, yy + p(12), lw);
			yy += p(32);
			for (Joueur j : r) { if (!cache(yy, rh)) demande(g, j, x, yy, lw, rh); yy += pas; }
			yy += p(8);
		}
		if (!l.isEmpty()) {
			partie(g, tr("activites.ilscherchent", l.size()), x, yy + p(12), lw);
			yy += p(32);
			for (Joueur j : l) { if (!cache(yy, rh)) quelquun(g, j, x, yy, lw, rh); yy += pas; }
		}
		finir(g, x, y, w, h);
	}
	private void demande(GuiGraphicsExtractor g, Joueur j, int x, int y, int w, int h) {
		rang(g, x, y, w, h, 0xFF8A6D30, false);
		tete(g, j.u, x + p(12), y, h, 40, OR);
		int d = petit(g, "refuser." + j.nom, tr("activites.refuser"), null, x + w - p(12), y, h, p(110), p(38), 3, () -> geste("refuser", "u", j.u.toString()));
		d = petit(g, "accepter." + j.nom, tr("activites.accepter"), "coche", d, y, h, p(130), p(38), 1, () -> geste("accepter", "u", j.u.toString()));
		int tw = d - x - p(68);
		int l = texte(g, court(j.nom, Suivi.GRAS, tw), Suivi.GRAS, x + p(68), y + p(19), CLAIR);
		coupe(g, voie(j.voie, j.niveau), Suivi.FIN, x + p(68) + l + p(12), y + p(20), tw - l - p(12), VOIES[j.voie]);
		coupe(g, tr(j.invite ? "activites.tinvite" : "activites.veutvenir"), Suivi.FIN, x + p(68), y + p(42), tw, ORCLAIR);
	}
	private void quelquun(GuiGraphicsExtractor g, Joueur j, int x, int y, int w, int h) {
		String non = empeche(j);
		boolean rejoindre = j.taille > 1, eteint = j.envoye || !non.isEmpty();
		rang(g, x, y, w, h, 0xFF2A4A66, dessus(x, Math.max(y, vueHaut), w, Math.min(y + h, vueBas) - Math.max(y, vueHaut)));
		tete(g, j.u, x + p(12), y, h, 40, VOIES[j.voie]);
		int d = petit(g, "demander." + j.nom, tr(j.envoye ? "activites.envoye" : rejoindre ? "activites.rejoindre" : "activites.inviter"), null, x + w - p(12), y, h, p(120), p(38), eteint ? 2 : 0, () -> { if (j.envoye) non("dejaenvoye"); else if (!non.isEmpty()) non(non); else geste("demander", "u", j.u.toString()); });
		if (rejoindre) { String s = tr("activites.sur", j.taille, recherche.places); int l = large(s, Suivi.GRAS); texte(g, s, Suivi.GRAS, d - p(4) - l, y + h / 2, CLAIR); signe(g, "groupe", d - p(18) - l, y + h / 2, 18, SIGNE); d -= l + p(36); }
		int m = x + p(300), tw = m - x - p(80);
		coupe(g, j.nom, Suivi.GRAS, x + p(68), y + p(19), tw, CLAIR);
		coupe(g, voie(j.voie, j.niveau), Suivi.FIN, x + p(68), y + p(42), tw, VOIES[j.voie]);
		Donjon q = donjon(j.donjon);
		boolean lequel = choisi.isEmpty();                                                 // un donjon choisi à gauche : inutile de le redire
		coupe(g, tr("activites.mot" + j.mot), Suivi.BUT, m, lequel ? y + p(19) : y + h / 2, d - m - p(8), ORCLAIR);
		if (lequel) coupe(g, q == null ? "???" : q.nom, Suivi.FIN, m, y + p(42), d - m - p(8), PALE);
	}

	// ---- les mêmes petites pièces que la fenêtre des amis

	private boolean bouge(String nom, int x, int y, int w, int h, Runnable r) {
		int a = Math.max(y, vueHaut), b = Math.min(y + h, vueBas);
		return b > a && zone(nom, x, a, w, b - a, r);
	}
	private boolean cache(int y, int h) { return y + h <= vueHaut || y >= vueBas; }
	private int defiler(GuiGraphicsExtractor g, int x, int y, int w, int h, int total) {
		defilMax = total > h ? total - h + p(6) : 0;
		if (taille != p(1000) && defilAvant > 0) defil = defil * defilMax / defilAvant;
		taille = p(1000);
		defilAvant = defilMax;
		defil = Math.min(defil, defilMax);
		vueHaut = y; vueBas = y + h;
		g.enableScissor(x - p(4), y, x + w + p(4), y + h);
		return -(int) Math.round(defil);
	}
	private void finir(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.disableScissor();
		vueHaut = Integer.MIN_VALUE; vueBas = Integer.MAX_VALUE;
		if (defilMax <= 0) return;
		int b = p(5), t = Math.max(p(40), (int) ((long) h * h / (h + defilMax)));
		Suivi.rect(g, x + w - b, y, b, h, 0x60060B12);
		Suivi.rect(g, x + w - b, y + (int) Math.round((h - t) * defil / defilMax), b, t, BORD);
	}
	private static void rang(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord, boolean dessus) { Suivi.rect(g, x, y, w, h, 0x8C0E1927); if (dessus) Suivi.rect(g, x, y, w, h, 0x0CFFFFFF); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	/** Un bouton dans une ligne ; on donne son bord droit. Rend le bord droit du suivant. */
	private int petit(GuiGraphicsExtractor g, String nom, String mot, @Nullable String signe, int droite, int y, int rh, int w, int h, int style, Runnable r) {
		w = Math.max(w, large(mot, style == 1 ? Suivi.GRAS : Suivi.BUT) + p(signe == null ? 24 : 51));
		int x = droite - w, yy = y + (rh - h) / 2;
		boolean la = bouge(nom, x, yy, w, h, r);
		bouton(g, mot, signe, x, yy, w, h, style, la && style != 2);
		return x - p(10);
	}
	private void tete(GuiGraphicsExtractor g, UUID u, int x, int y, int rh, int taille, int bord) {
		int t = Math.max(8, Math.round(p(taille) / 8F) * 8), b = Suivi.trait(2), yy = y + (rh - t) / 2;
		PlayerInfo i = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(u);
		Identifier s = (i != null ? i.getSkin() : minecraft.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(u)).playerSkin()).body().texturePath();
		Suivi.rect(g, x - b, yy - b, t + 2 * b, t + 2 * b, bord);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, yy, 8F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, yy, 40F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
	}
}
