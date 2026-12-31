package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * Celui qui tient la boutique, debout à côté de sa fenêtre : il respire, il salue, il parle, il suit un peu la souris des yeux. Son modèle, ses gestes, son nom et ses mots viennent du serveur ;
 * le mod ne connaît personne. Tant que son modèle n'est pas là (ou si l'écran est trop étroit), la fenêtre reste seule au milieu, comme avant.
 *
 * Les gestes se jouent comme ModelEngine les joue dans le monde : « idle » tourne sans arrêt, et le geste du moment s'y ajoute.
 */
final class Personnage {
	private static final double TOUR = -22, PENTE = 6, FONDU = 220, LETTRES = 42;
	private static final int ARRIVEE = 420;

	/** Un morceau qui bouge : os, canal (0 tourne, 1 avance, 2 grandit), clés {temps, x, y, z, courbe}. */
	private record Piste(int os, int canal, double[][] cles) {}
	private record Geste(double duree, List<Piste> pistes) {}

	static final class Acteur extends Modele3D.Assemblage {
		private final Map<String, Geste> gestes3d = new HashMap<>();
		private int tete = -1;
		/** À plat, vu sous son angle : gauche, droite, bas, haut, en blocs autour de l'axe de ses pieds. */
		double g, d, b, h;

		static Acteur lire(JsonObject o) {
			Acteur a = Modele3D.os(o, new Acteur());
			if (a.os.isEmpty()) throw new IllegalStateException("personne");
			JsonArray l = o.getAsJsonArray("os");
			for (int i = 0; i < l.size() && a.tete < 0; i++) { String n = l.get(i).getAsJsonArray().get(0).getAsString(); if (n.equals("tete") || n.equals("head")) a.tete = i; }
			JsonObject an = o.getAsJsonObject("an");
			if (an.size() > 12) throw new IllegalStateException("gestes");
			for (String k : an.keySet()) {
				JsonArray q = an.getAsJsonArray(k), ps = q.get(1).getAsJsonArray();
				double t = q.get(0).getAsDouble();
				if (!(t >= .05 && t <= 120) || ps.size() > 400) throw new IllegalStateException("geste " + k);
				List<Piste> r = new ArrayList<>();
				for (JsonElement e : ps) {
					JsonArray z = e.getAsJsonArray();
					int os = z.get(0).getAsInt(), c = z.get(1).getAsInt(), n = (z.size() - 2) / 5;
					if (os < 0 || os >= a.os.size() || c < 0 || c > 2 || n < 1 || n > 600 || z.size() != 2 + 5 * n) throw new IllegalStateException("piste");
					double[][] cles = new double[n][5];
					for (int i = 0; i < n; i++) for (int j = 0; j < 5; j++) { double v = z.get(2 + 5 * i + j).getAsDouble(); if (!(Math.abs(v) <= 7200) || j == 0 && i > 0 && v < cles[i - 1][0]) throw new IllegalStateException("clé"); cles[i][j] = v; }
					r.add(new Piste(os, c, cles));
				}
				a.gestes3d.put(k, new Geste(t, r));
			}
			a.gestes = new float[a.os.size()][9];
			a.prendre(0, null, 0, null, 0, 0, 0, 0);
			// son cadre : la pose de départ, vue sous son angle
			double ct = Math.cos(Math.toRadians(TOUR)), st = Math.sin(Math.toRadians(TOUR)), cp = Math.cos(Math.toRadians(PENTE)), sp = Math.sin(Math.toRadians(PENTE));
			double[] m = { 1e9, -1e9, 1e9, -1e9 };
			for (Vector3f v : a.coins()) {
				double x = -(v.x * ct + v.z * st), z = -v.x * st + v.z * ct, y = v.y * cp + z * sp;
				m[0] = Math.min(m[0], x); m[1] = Math.max(m[1], x); m[2] = Math.min(m[2], y); m[3] = Math.max(m[3], y);
			}
			if (!(m[1] > m[0] && m[3] > m[2])) throw new IllegalStateException("personne");
			a.g = m[0]; a.d = m[1]; a.b = m[2]; a.h = m[3];
			a.x = 0; a.z = 0; a.y = (a.b + a.h) / 2 / cp;
			return a;
		}

		private static double courbe(double[][] k, double t, int j) {
			int n = k.length;
			if (t <= k[0][0]) return k[0][j];
			if (t >= k[n - 1][0]) return k[n - 1][j];
			int i = 0;
			while (i < n - 2 && k[i + 1][0] <= t) i++;
			double a = k[i][j], b = k[i + 1][j], l = k[i + 1][0] - k[i][0], u = l <= 0 ? 1 : (t - k[i][0]) / l;
			if (k[i][4] == 0 && k[i + 1][4] == 0) return a + (b - a) * u;
			double p = i > 0 ? k[i - 1][j] : a, s = i + 2 < n ? k[i + 2][j] : b, v0 = (b - p) / 2, v1 = (s - a) / 2;      // la même courbe que Blockbench
			return ((2 * a - 2 * b + v0 + v1) * u + (-3 * a + 3 * b - 2 * v0 - v1)) * u * u + v0 * u + a;
		}
		private void ajouter(@Nullable Geste q, double t, double part) {
			if (q == null || part <= 0) return;
			for (Piste p : q.pistes) for (int j = 0; j < 3; j++) {
				double v = courbe(p.cles, t, j + 1);
				if (p.canal == 2) gestes[p.os][6 + j] *= (float) (1 + (v - 1) * part); else gestes[p.os][3 * p.canal + j] += (float) (v * part);
			}
		}
		/** repos : où en est « idle », en secondes. Un geste s'en va pendant que l'autre arrive. */
		void prendre(double repos, @Nullable String un, double tu, @Nullable String avant, double ta, double part, double tourne, double penche) {
			for (float[] f : gestes) { java.util.Arrays.fill(f, 0, 6, 0); java.util.Arrays.fill(f, 6, 9, 1); }
			Geste idle = gestes3d.get("idle");
			if (idle != null) ajouter(idle, repos % idle.duree, 1);
			if (un != null) ajouter(gestes3d.get(un), tu, 1);
			if (avant != null) ajouter(gestes3d.get(avant), ta, part);
			if (tete >= 0) { gestes[tete][1] += (float) tourne; gestes[tete][0] += (float) penche; }
			ranger();
		}
		boolean sait(String k) { return gestes3d.containsKey(k); }
		double duree(String k) { Geste q = gestes3d.get(k); return q == null ? 0 : q.duree; }
		@Override void poser(PoseStack p, SubmitNodeCollector c) { super.poser(p, c); }
	}

	private String nom = "", role = "", dit = "", accueil = "salut";
	private List<String> achete = List.of(), vendu = List.of();
	private @Nullable Acteur acteur;
	private long arrive, ditA, gesteA, avantA, avantF;
	private @Nullable String geste, avant;
	private double regardX, regardY, repos;
	private long image;
	private int tirage;
	/** Pour les essais : combien de fois il a été dessiné. */
	private int dessins;

	/** Ce que le serveur dit de lui, à l'ouverture. */
	static @Nullable Personnage lire(JsonObject d, String parole) {
		if (!(d.get("qui3d") instanceof JsonObject o)) return null;
		Personnage p = new Personnage();
		p.nom = EcranMenu.mot(o, "nom", 60);
		p.role = EcranMenu.mot(o, "role", 60);
		String s = EcranMenu.mot(o, "dit", 200);
		p.dit = sansGuillemets(s.isEmpty() ? parole : s);
		p.accueil = o.has("geste") ? EcranMenu.mot(o, "geste", 30) : "salut";
		p.achete = mots(o, "achete");
		p.vendu = mots(o, "vendu");
		return p;
	}
	private static String sansGuillemets(String s) { return s.replaceAll("^[«\\s\\u00A0]+|[»\\s\\u00A0]+$", ""); }
	private static List<String> mots(JsonObject o, String k) { List<String> l = new ArrayList<>(); for (JsonElement e : EcranMenu.liste(o, k, 12)) { String s = e.getAsString().replace("§", ""); if (s.length() > 200) throw new IllegalStateException(k); l.add(sansGuillemets(s)); } return l; }

	/** Son modèle vient d'arriver. Un morceau manque à ce pack : on fait sans lui. */
	void recevoir(JsonObject o) {
		try { acteur = Acteur.lire(o); } catch (RuntimeException e) { if (!Modele3D.manque(e)) throw e; ElyndraClient.LOG.debug("Pas de personnage : {}", e.getMessage()); return; }
		arrive = heure(); ditA = arrive + 260;
		if (acteur.sait(accueil)) { geste = accueil; gesteA = arrive + 180; }
	}
	boolean la() { return acteur != null; }
	private static long heure() { return Ambiance.montre >= 0 ? Ambiance.montre : Echange.maintenant(); }
	/** De 0 à 1 : il entre, et la fenêtre lui fait de la place. */
	double venue() { if (acteur == null) return 0; if (!Ambiance.bouge()) return 1; double k = Math.clamp((heure() - arrive) / (double) ARRIVEE, 0, 1); return 1 - Math.pow(1 - k, 3); }

	/** Il vient de vendre (achat), ou d'acheter. */
	void affaire(boolean achat) {
		List<String> l = achat ? achete : vendu;
		if (!l.isEmpty()) { dit = l.get(tirage++ % l.size()); ditA = heure(); }
		if (acteur == null) return;
		String g = acteur.sait("donner") ? "donner" : "parler";
		if (!acteur.sait(g)) return;
		long t = heure();
		if (geste != null) { avant = geste; avantA = gesteA; avantF = t; }
		geste = g; gesteA = t;
	}
	void dire(String s) { s = sansGuillemets(s); if (s.isEmpty() || s.equals(dit)) return; dit = s; ditA = heure(); }

	/** La place qu'il lui faut à gauche, au moins. */
	static int placeMin() { return p(330); }

	/**
	 * Entre le bord gauche de l'écran (bord : ce qu'on y laisse vide) et sa fenêtre (qui commence à droite, y, haute de h), les pieds derrière sa bulle. cadre : la matière de sa bulle.
	 */
	void dessiner(GuiGraphicsExtractor g, int bord, int droite, int y, int h, int he, String cadre, double mx, double my) {
		if (acteur == null) return;
		long t = heure();
		double k = venue(), dt = Math.clamp((t - image) / 1000.0, 0, .1);
		boolean vit = Ambiance.bouge();
		image = t;
		if (vit) repos += dt;
		if (Ambiance.montre >= 0) repos = t / 1000.0;
		int e = Cadre.connu(cadre) ? 6 * bord() : 0, bw = droite - bord - Cadre.epais() + p(26) - p(14) - 2 * e, bx = bord + p(14) + e;
		List<String> l = Suivi.couper(dit, Suivi.NOM, bw - p(40), 3);
		int bh = p(82) + p(32) * Math.max(1, l.size()), by = Math.min(he - p(16) - e, y + h + p(58)) - bh;

		// lui : aussi grand que la place le permet, sans jamais couvrir ce qui se lit
		double place = droite - bord + p(14) - p(8), haut = by + p(70) - Math.max(p(6), y - p(30)), z = Math.min(place / (acteur.d - acteur.g), haut / (acteur.h - acteur.b));
		z = Math.min(z, p(640) / (acteur.h - acteur.b));
		double cx = bord + p(8) + place / 2 - (acteur.g + acteur.d) / 2 * z - (1 - k) * p(170), cy = by + p(70) - (acteur.h - acteur.b) / 2 * z;
		bouger(t, dt, vit, cx, cy - (acteur.h - acteur.b) * z * .3, mx, my);
		int dw = (int) Math.ceil(Math.max(-acteur.g, acteur.d) * z + p(120)), dh = (int) Math.ceil((acteur.h - acteur.b) / 2 * z + p(90));
		g.nextStratum();
		EcranFenetre.lueur(g, "halo", (int) cx, by + p(60), (int) ((acteur.d - acteur.g) * z * 1.2), p(120), (int) (k * 170) << 24);
		Vitrine3D.poser(g, acteur, (int) cx - dw, (int) cy - dh, 2 * dw, 2 * dh, TOUR, PENTE, z, 0, k * Voile.part());
		dessins++;
		g.nextStratum();
		bulle(g, bx, by, bw, bh, cadre, l, t, k, vit);
	}
	private static int bord() { return Math.max(1, Cadre.pas() - (Cadre.pas() > 2 ? 1 : 0)); }

	private void bouger(long t, double dt, boolean vit, double tx, double ty, double mx, double my) {
		if (geste != null && t - gesteA > acteur.duree(geste) * 1000) geste = null;
		if (avant != null && t - avantF > FONDU) avant = null;
		double vx = 0, vy = 0;
		if (vit && Math.abs(mx) < 1e5) { vx = Math.clamp((mx - tx) / p(1500), -.6, 1); vy = Math.clamp((my - ty) / p(900), -1, 1); }
		double q = 1 - Math.exp(-5 * dt);
		regardX += (vx - regardX) * q; regardY += (vy - regardY) * q;
		boolean parti = geste != null && t >= gesteA && vit;
		double part = avant == null ? 0 : 1 - Math.clamp((t - avantF) / FONDU, 0, 1);
		acteur.prendre(vit ? repos : 0, parti ? geste : null, (t - gesteA) / 1000.0, avant, avant == null ? 0 : (t - avantA) / 1000.0, part, 13 * regardX, -7 * regardY);
	}

	private void bulle(GuiGraphicsExtractor g, int x, int y, int w, int h, String cadre, List<String> l, long t, double k, boolean vit) {
		double v = Voile.mettre(Voile.part() * k);
		try {
			Suivi.rect(g, x, y, w, h, 0xF20B121C);
			if (Cadre.connu(cadre)) Cadre.autour(g, cadre, x, y, w, h, bord(), false); else cadre(g, x, y, w, h, Suivi.trait(2), OR);
			int police = large(nom, GRAND) <= w - p(36) ? GRAND : Suivi.NOM;
			texte(g, court(nom, police, w - p(36)), police, x + p(20), y + p(28), TITRE);
			if (!role.isEmpty()) texte(g, court(role, Suivi.FIN, w - p(36)), Suivi.FIN, x + p(20), y + p(54), DOUX);
			int reste = vit ? (int) Math.max(0, (t - ditA) * LETTRES / 1000) : 9999, ty = y + p(role.isEmpty() ? 62 : 88);
			for (String s : l) {
				if (reste <= 0) break;
				texte(g, reste >= s.length() ? s : s.substring(0, reste), Suivi.NOM, x + p(20), ty, 0xFFFFFFFF);
				reste -= s.length(); ty += p(32);
			}
		} finally { Voile.mettre(v); }
	}

	/** Pour les essais : son nom, ce qu'il dit, son geste, sa venue. */
	String essai() { return nom + "|" + dit + "|" + (geste == null ? "" : geste) + "|" + dessins + "|" + String.format(java.util.Locale.ROOT, "%.2f", venue()); }
}
