package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.mixin.BossAccessor;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.InflaterInputStream;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * Ce que tout le serveur voit quand un joueur obtient quelque chose de super rare, d'après les croquis validés par Brandon (30/12), sans la mascotte.
 * La bannière dorée : un légendaire, six secondes, sans bruit. La grande bannière : une première sur Elyndra, neuf secondes, et un son. En haut, sous les barres de boss, sans rien bloquer.
 *
 * Une seule à la fois, les autres attendent leur tour. En combat, derrière une fenêtre, pendant la fête des votes ou une cinématique : elle attend. Coupée, « ne pas déranger », ou trop tard : dans la cloche.
 * Le serveur (ElyndraCore, annonces) choisit ce que ce joueur a le droit de lire : un nom qu'il ne doit pas connaître n'arrive jamais ici. Un message abîmé est ignoré.
 */
public final class Annonces {
	private Annonces() {}
	static final int OCTETS_MAX = 32 << 10, CLAIR_MAX = 256 << 10;
	private static final int FILE = 4, LEGENDAIRES = 0, PREMIERES = 1, SON = 2, VIOLET = 0xFFC99BFF, CREME = 0xFFFFE9B0, ORVIF = 0xFFFFD98A;
	private static final double DUREE = 6, DUREE_PREMIERE = 9, ENTREE = .5, SORTIE = .6, PATIENCE = 90;

	private static final class Une {
		boolean premiere, mythique;
		String nom = "", objet = "", detail = "", phrase = "";
		Apparence image = Apparence.RIEN;
		Modele3D.@Nullable Sujet modele;
		double age, attend;
		double duree() { return premiere ? DUREE_PREMIERE : DUREE; }
	}
	private static final List<Une> file = new ArrayList<>();
	private static @Nullable Une la;
	private static long image;
	private static int ignores, montrees;
	private static double fige = -1;

	static void oublier() { file.clear(); finir(); }
	private static void finir() { if (la != null && la.modele != null && !(Minecraft.getInstance().gui.screen() instanceof EcranMenu)) Vitrine3D.liberer(); la = null; }
	private static String tr(String cle, Object... a) { return Component.translatable("elyndra.annonces." + cle, a).getString(); }

	/** Pour les essais : { à l'écran (0 rien, 1 légendaire, 2 première), en attente, montrées depuis le début, messages ignorés } ; un instant figé (négatif : le vrai temps) ; où est la bannière. */
	public static int[] etat() { return new int[] { la == null ? 0 : la.premiere ? 2 : 1, file.size(), montrees, ignores }; }
	public static String dite() { return la == null ? "" : la.nom + " | " + la.objet + " | " + la.phrase + " | " + la.detail + " | " + (la.modele != null ? "relief" : la.image.vide() ? "rien" : "image"); }
	public static void figer(double t) { fige = t; }
	public static void vider() { oublier(); }
	public static double[] cadre() { return mesures.clone(); }
	private static double[] mesures = new double[6];

	// ------------------------------------------------------------------ messages

	private static String lu(JsonObject o, String k, int max) {
		StringBuilder b = new StringBuilder();
		for (char c : EcranMenu.mot(o, k, max).toCharArray()) if (c >= ' ' && (c < 0x7F || c >= 0xA0) && (c < 0x200B || c > 0x200F) && (c < 0x2028 || c > 0x202E) && (c < 0x2060 || c > 0x206F)) b.append(c);
		return b.toString().strip();
	}

	public static void recevoir(byte[] m) {
		try {
			if (m.length < 3 || m[0] != 1) throw new IOException("version");
			byte[] clair;
			try (InflaterInputStream z = new InflaterInputStream(new ByteArrayInputStream(m, 1, m.length - 1))) { clair = z.readNBytes(CLAIR_MAX + 1); }
			if (clair.length > CLAIR_MAX) throw new IOException("trop gros");
			lire(JsonParser.parseString(new String(clair, StandardCharsets.UTF_8)).getAsJsonObject());
		} catch (IOException | RuntimeException | StackOverflowError e) {
			if (ignores++ < 3) ElyndraClient.LOG.warn("Annonce ignorée ({})", e.toString());
		}
	}

	private static void lire(JsonObject o) {
		String g = EcranMenu.mot(o, "g", 12);
		Une u = new Une();
		u.nom = lu(o, "n", 80); u.phrase = lu(o, "v", 160);
		if (u.nom.isEmpty() || u.phrase.isEmpty()) throw new IllegalStateException("vide");
		switch (g) {
			case "ligne" -> { Notifs.exploitCloche(u.nom, u.phrase, ""); return; }
			case "premiere" -> u.premiere = true;
			case "legendaire" -> { u.mythique = EcranMenu.nombre(o, "r", 4, 5) == 5; u.objet = lu(o, "o", 80); if (u.objet.isEmpty()) throw new IllegalStateException("objet"); }
			default -> throw new IllegalStateException("genre");
		}
		u.detail = lu(o, "d", 120);
		u.image = Apparence.lire(o.get("x"));
		if (o.has("m") && o.get("m").isJsonObject()) u.modele = Modele3D.seul(o.getAsJsonObject("m"));
		boolean cloche = o.has("q") && o.get("q").getAsBoolean();
		if (cloche || Notifs.tranquille() || !Interface.visible("annonces") || !Interface.option("annonces", u.premiere ? PREMIERES : LEGENDAIRES) || file.size() >= FILE) { ranger(u); return; }
		file.add(u);
	}
	private static void ranger(Une u) { Notifs.exploitCloche(u.nom, u.phrase, u.premiere ? tr("premiere") : tr(u.mythique ? "mythique" : "legendaire")); }

	// ------------------------------------------------------------------ le temps

	/** Rien ne doit passer devant ce qu'il fait. */
	private static boolean occupe(Minecraft mc) {
		var e = mc.gui.screen();
		return Notifs.combat() || Votes.occupe() || Cinematique.bandes() > 0 || e != null && !(e instanceof ChatScreen);
	}

	private static void avancer(Minecraft mc, double dt) {
		if (la != null) {
			la.age = fige >= 0 ? fige : la.age + dt;
			if (la.age >= la.duree()) finir();
			return;
		}
		if (file.isEmpty()) return;
		boolean occupe = occupe(mc);
		for (Une u : List.copyOf(file)) if ((u.attend += dt) > PATIENCE) { file.remove(u); ranger(u); }           // il se bat depuis trop longtemps : il la lira dans la cloche
		if (occupe || file.isEmpty()) return;
		la = file.remove(0);
		montrees++;
		if (la.premiere && Interface.option("annonces", SON)) Sons.jouer(Sons.TRIOMPHE, .45, 1);
	}

	// ------------------------------------------------------------------ dessin

	private static double doux(double x) { x = Math.clamp(x, 0, 1); return 1 - Math.pow(1 - x, 3); }
	/** Arrive un peu trop loin, puis se pose. */
	private static double ressort(double x) { x = Math.clamp(x, 0, 1); double c = 1.9, y = x - 1; return 1 + (c + 1) * y * y * y + c * y * y; }
	private static int alpha(int c, double a) { return (int) Math.round(255 * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }

	/** Où elle se pose, en points d'interface : les barres de boss la poussent vers le bas. */
	static Interface.Rect zone(double l, double h) {
		Suivi.regler();
		double e = Polices.echelle(), w = Math.min(l, Suivi.p(1100) / e);
		return new Interface.Rect((l - w) / 2, Suivi.p(la != null && la.premiere ? 8 : 14) / e, w, Suivi.p(la != null && la.premiere ? 322 : 166) / e);
	}
	private static int barres(Minecraft mc) { return Interface.ailleurs("annonces") ? 0 : Math.min(3, ((BossAccessor) mc.gui.hud.getBossOverlay()).elyndra$barres().size()) * 19; }

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.25, (t - image) / 1e9);
		image = t;
		if (mc.player == null) return;
		avancer(mc, dt);
		Une u = la != null ? la : Interface.edite() && Interface.ailleurs("annonces") ? exemple() : null;       // à sa place habituelle, l'exemple serait sous la barre des votes : son cadre suffit
		if (u == null || Cinematique.bandes() >= .3) return;
		Suivi.regler();
		int e = Polices.echelle(), le = Math.min(g.guiWidth() * e, mc.getWindow().getWidth()), bas = barres(mc) * e;
		double sortie = Math.clamp((u.duree() - u.age) / SORTIE, 0, 1), avant = Voile.part();
		Interface.poser(g, "annonces", () -> {
			double la = Voile.mettre(Voile.part() * sortie * sortie * (3 - 2 * sortie));
			g.pose().pushMatrix();
			g.pose().scale(1F / e);
			g.pose().translate(0, bas - (float) ((1 - sortie) * p(16)));
			try { if (u.premiere) premiere(g, u, le); else legendaire(g, u, le); }
			finally { g.pose().popMatrix(); Voile.mettre(la); }
		});
		Voile.mettre(avant);
	}

	private static final Une EXEMPLE = new Une();
	private static Une exemple() {
		EXEMPLE.nom = "Lunaria"; EXEMPLE.objet = tr("exemple"); EXEMPLE.detail = tr("exemple.detail"); EXEMPLE.age = 2;
		return EXEMPLE;
	}

	private static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int w, int h, int c) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + quoi + ".png"), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 256, 256, 256, 256, c);
	}
	private static void rayons(GuiGraphicsExtractor g, int cx, int cy, int t, double tour, int c) {
		g.pose().pushMatrix(); g.pose().translate(cx, cy); g.pose().rotate((float) tour); lueur(g, "rayons", 0, 0, t, t, c); g.pose().popMatrix();
	}
	private static void losange(GuiGraphicsExtractor g, double x, double y, int s, int c) {
		g.pose().pushMatrix(); g.pose().translate((float) x, (float) y); g.pose().rotate((float) (Math.PI / 4)); Suivi.rect(g, -s / 2, -s / 2, s, s, c); g.pose().popMatrix();
	}
	/** Un trait qui s'éteint vers les deux bouts. */
	private static void trait(GuiGraphicsExtractor g, int cx, int y, int demi, int t, int c) {
		int n = 48;
		for (int i = 0; i < n; i++) { int a = demi * i / n, b = demi * (i + 1) / n; if (a == b) continue; int q = alpha(c, (c >>> 24) / 255.0 * Math.pow(1 - i / (double) n, 1.3)); g.fill(cx + a, y, cx + b, y + t, q); g.fill(cx - b, y, cx - a, y + t, q); }
	}
	/** Une bande de nuit, pleine au milieu, qui se fond de chaque côté. */
	private static void bande(GuiGraphicsExtractor g, int cx, int y, int plein, int fond, int h, int c, double force) {
		g.fill(cx - plein, y, cx + plein, y + h, alpha(c, force));
		int n = 40;
		for (int i = 0; i < n; i++) { double v = (i + .5) / n, k = 1 - v * v * (3 - 2 * v); int a = plein + fond * i / n, b = plein + fond * (i + 1) / n; if (a == b) continue; int q = alpha(c, force * k); g.fill(cx + a, y, cx + b, y + h, q); g.fill(cx - b, y, cx - a, y + h, q); }
	}
	/** Un reflet qui traverse la bande, une seule fois. u : 0 à 1. */
	private static void reflet(GuiGraphicsExtractor g, int cx, int y, int demi, int h, double u, int c, double force) {
		if (u <= 0 || u >= 1) return;
		int l = p(150), x = (int) Math.round(cx - demi + (2 * demi + l) * u - l), n = 24;
		double f = force * Math.sin(Math.PI * u);
		for (int i = 0; i < n; i++) { int a = x + l * i / n, b = x + l * (i + 1) / n; g.fill(a, y, b, y + h, alpha(c, f * Math.pow(Math.sin(Math.PI * (i + .5) / n), 2))); }
	}
	private static double hasard(int i, int k) { double a = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453; return a - Math.floor(a); }

	private static final Quads quads = new Quads();
	/** À l'arrivée, des éclats partent en rond ; ensuite, quelques étoiles scintillent autour. */
	private static void eclats(GuiGraphicsExtractor g, int cx, int cy, double r, double age, int teinte, int n) {
		double u = Math.clamp(age / 1.3, 0, 1);
		if (u < 1) for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * (i + hasard(i, 1) * .8) / n, v = .55 + .75 * hasard(i, 2), d = r * (.42 + v * Math.pow(u, .55)), x = cx + Math.cos(a) * d, y = cy + Math.sin(a) * d * .86 + p(26) * u * u;
			double al = Math.pow(1 - u, .7) * (.5 + .5 * hasard(i, 3));
			if (i % 3 == 0) quads.image(Quads.TRAIT, x, y, p(9 + 14 * v), p(7), a, Quads.teinte(teinte & 0xFFFFFF, al, .6));
			else if (i % 3 == 1) { double s = p(6 + 9 * hasard(i, 4)); quads.image(Quads.CASES[50], x, y, s * 1.6, s * 1.6, 0, Quads.teinte(0xFFFFFF, al, true)); }
			else { double s = p(2.4); quads.image(Quads.CASES[40], x, y, s * 3, s * 3, 0, Quads.teinte(teinte & 0xFFFFFF, al * .7, true)); quads.image(Quads.PLEIN, x, y, s * .6, s * .6, Math.PI / 4, Quads.teinte(0xFFF6D8, al, true)); }
		}
		for (int i = 0; i < n / 2; i++) {
			double k = Math.sin(age * (1.6 + 1.6 * hasard(i, 5)) + 6.28 * hasard(i, 6)), al = Math.max(0, k) * Math.clamp(age - .3, 0, 1);
			if (al < .05) continue;
			double a = Math.PI * 2 * (i + hasard(i, 7)) / (n / 2.0), d = r * (.72 + .5 * hasard(i, 8)), s = p(7 + 8 * hasard(i, 9)) * (.6 + .4 * al);
			quads.image(Quads.CASES[50], cx + Math.cos(a) * d, cy + Math.sin(a) * d * .9, s * 1.5, s * 1.5, 0, Quads.teinte(i % 2 == 0 ? 0xFFFFFF : teinte & 0xFFFFFF, al * .85, true));
		}
		quads.poser(g);
	}

	/** L'objet dans son losange : en relief quand c'est possible, sinon son image ; un secret : rien qu'un signe. t : sa taille, en mesures du croquis. */
	private static void joyau(GuiGraphicsExtractor g, Une u, int cx, int cy, double t, int[][] bords, int lueur) {
		double pose = ressort((u.age - .12) / .55);
		if (pose <= .02) return;
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale((float) pose);
		for (int[] z : bords) losange(g, 0, 0, p(t * z[0] / 100.0), z[1]);
		lueur(g, "halo", 0, 0, p(t * 1.34), p(t * 1.34), lueur);
		if (u.modele != null && !(Minecraft.getInstance().gui.screen() instanceof EcranMenu)) {
			g.nextStratum();
			int w = p(t * 1.75), h = p(t * 1.41);
			Vitrine3D.poser(g, u.modele, -w / 2, -h / 2 - p(4), w, h, 14 + 20 * Math.sin((u.age - 1) * .8), 8, u.modele.echelle(w, h, 8), 0, Voile.part());
		} else if (!u.image.vide()) {
			g.nextStratum();
			if (!Voile.sansObjets()) u.image.dessiner(g, 0, 0, (int) Math.round(t * .8));
		} else {
			g.pose().scale((float) (t * .55 / 34));
			signe(g, u.premiere ? "couronne" : "exploit", 0, 0, 34, u.premiere ? 0xFFE6CCFF : 0xFFFFDC8A);
		}
		g.pose().popMatrix();
		g.nextStratum();
	}

	private static final int[][] CADRE_OR = { { 112, 0xFF1A1206 }, { 106, 0xFFFFE08A }, { 101, 0xFF9A6A1C }, { 97, 0xFF0B1320 } }, CADRE_ROSE = { { 112, 0xFF1A0612 }, { 106, 0xFFFFB3CF }, { 101, 0xFF9A2F5C }, { 97, 0xFF160B1C } },
		CADRE_VIOLET = { { 116, 0xFF120822 }, { 110, 0xFFFFE3A0 }, { 105, 0xFFB98A3A }, { 101, 0xFF1B0E33 }, { 98, 0xFFC99BFF }, { 95, 0xFF150B28 } };

	/** Une bannière dorée, en haut, quelques secondes (rosée pour un mythique : la couleur de sa rareté). */
	private static void legendaire(GuiGraphicsExtractor g, Une u, int le) {
		double ouvre = doux(u.age / ENTREE), mots = doux((u.age - .28) / .45);
		int y = p(46), h = p(104), cx = le / 2, vif = u.mythique ? 0xFFFF7FAE : 0xFFFFC94A, or = u.mythique ? 0xFFE88AB0 : OR, place = Math.min(le - p(60), p(1040));
		// ce qui tient : le nom et l'objet, l'un après l'autre ; trop long, l'objet se coupe
		int ln = large(u.nom, GROS), lo = large(u.objet, GROS), total = ln + p(40) + lo, max = place - p(200);
		String objet = u.objet;
		if (total > max) { objet = coupe(objet, Math.max(p(120), max - ln - p(40))); lo = large(objet, GROS); total = ln + p(40) + lo; }
		int ecart = Math.max(0, total - p(560)) / 2, ox = cx - p(290) - ecart, oy = y + h / 2, x = cx - p(182) - ecart, demi = Math.min(le / 2, Math.max(p(540), total / 2 + p(250)));
		if (ox < p(100)) { x += p(100) - ox; ox = p(100); }
		int f = (int) Math.round(demi * ouvre);
		bande(g, cx, y, f * 33 / 56, f * 23 / 56, h, 0x0A0D12, .80);
		bande(g, cx, y, f * 20 / 56, f * 36 / 56, h, u.mythique ? 0x7A1E4A : 0x6B4E16, .26);
		reflet(g, cx, y, demi, h, (u.age - .7) / 1.3, u.mythique ? 0xFFD0E2 : 0xFFF0C0, .22);
		trait(g, cx, y, f, Suivi.trait(2), or); trait(g, cx, y + h - Suivi.trait(2), f, Suivi.trait(2), or);
		lueur(g, "halo", ox, oy, p(330), p(310), alpha(u.mythique ? 0xFF6FA0 : 0xFFC24A, .44 * ouvre));
		rayons(g, ox, oy, p(330), .5 + u.age * .16, alpha(u.mythique ? 0xFFB8D2 : 0xFFDF9A, .33 * ouvre));
		joyau(g, u, ox, oy, 108, u.mythique ? CADRE_ROSE : CADRE_OR, 0x707FB8FF);
		eclats(g, ox, oy, p(100), u.age - .15, u.mythique ? 0xFF9AC0 : 0xFFD070, 26);
		double v = Voile.mettre(Voile.part() * mots);
		x += (int) Math.round((1 - mots) * -p(22));
		int l = texte(g, tr(u.mythique ? "mythique" : "legendaire"), Suivi.GRAS, x, y + p(24), vif);
		for (int i = 0; i < (u.mythique ? 4 : 3); i++) losange(g, x + l + p(18 + 13 * i), y + p(25), p(6), or);
		boolean seul = u.detail.isEmpty();
		int n = texte(g, u.nom, GROS, x, y + p(seul ? 63 : 55), u.mythique ? 0xFFFFD9E6 : CREME);
		losange(g, x + n + p(20), y + p(seul ? 65 : 57), p(9), or);
		texte(g, objet, GROS, x + n + p(40), y + p(seul ? 63 : 55), 0xFFFFFFFF);
		if (!seul) Tera.coupe(g, u.detail, Suivi.FIN, x, y + p(84), place - p(200), DOUX);
		Voile.mettre(v);
		mesures = new double[] { ox - p(76), y - p(26), x + n + p(40) + lo, y + h + p(26), le, large(u.nom, GROS) };
	}
	private static String coupe(String s, int w) {
		if (large(s, GROS) <= w) return s;
		while (s.length() > 1 && large(s + "…", GROS) > w) s = s.substring(0, s.length() - 1).stripTrailing();
		return s + "…";
	}

	/** Les lettres des grands noms (Marcellus), plus grandes : k de 4 (31 points de haut) à 10. */
	private static FormattedCharSequence lettres(String s, int k) { return Component.literal(s).withStyle(x -> x.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "tera_titre_" + k)))).getVisualOrderText(); }
	private static int largeur(String s, int k) { return (int) Math.ceil(Minecraft.getInstance().font.getSplitter().stringWidth(lettres(s, k)) * k); }
	private static void grand(GuiGraphicsExtractor g, String s, int k, int cx, int milieu, int c) {
		FormattedCharSequence t = lettres(s, k);
		var police = Minecraft.getInstance().font;
		int x = cx - largeur(s, k) / 2, base = (int) Math.round(milieu + .3 * 31 * k / 4.0) - 7 * k;
		for (int[] o : new int[][] { { -2, 1, 0x60 }, { 2, 1, 0x70 }, { 0, 3, 0xA0 }, { 0, 0, 0 } }) {
			g.pose().pushMatrix(); g.pose().translate(x + o[0], base + o[1]); g.pose().scale(k);
			if (o[2] == 0) { g.text(police, t, 0, 0, c, false); g.text(police, t, 0, 0, c & 0xFFFFFF | 0x70000000, false); } else g.text(police, t, 0, 0, o[2] << 24, false);
			g.pose().popMatrix();
		}
	}

	/** La première fois que ça arrive sur Elyndra : une grande bannière, l'objet au centre, et son nom. */
	private static void premiere(GuiGraphicsExtractor g, Une u, int le) {
		double ouvre = doux(u.age / ENTREE), mots = doux((u.age - .35) / .5), nom = doux((u.age - .5) / .6);
		int y = p(138), h = p(184), cx = le / 2, cy = p(86), demi = Math.min(le / 2, Math.min(p(720), (int) (le * .37))), f = (int) Math.round(demi * ouvre), place = Math.min((int) (le * .66), p(1080));
		bande(g, cx, y, f * 40 / 73, f * 33 / 73, h, 0x0A0716, .82);
		bande(g, cx, y, f * 22 / 68, f * 46 / 68, h, 0x4A1F86, .36);
		reflet(g, cx, y, demi, h, (u.age - .9) / 1.6, 0xE8D4FF, .20);
		for (int s = 0; s < 2; s++) { int yy = s == 0 ? y : y + h - p(3); trait(g, cx, yy, f, Math.max(1, p(3)), ORVIF); trait(g, cx, yy + (s == 0 ? p(7) : -p(5)), f * 4 / 5, Suivi.trait(1), 0xA0C99BFF); }
		double bat = .5 + .5 * Math.sin(u.age * 1.7);
		lueur(g, "halo", cx, cy, p(480), p(330), alpha(0xA05CFF, (.44 + .08 * bat) * ouvre));
		rayons(g, cx, cy, p(440), .4 + u.age * .11, alpha(0xE8C8FF, .36 * ouvre)); rayons(g, cx, cy, p(340), 1.1 - u.age * .15, alpha(0xFFE3A0, .30 * ouvre));
		double onde = Math.clamp((u.age - .2) / .9, 0, 1);
		if (onde > 0 && onde < 1) { double r = p(60 + 190 * onde); quads.image(Quads.ONDE, cx, cy, r, r, 0, Quads.teinte(0xE2C4FF, .55 * (1 - onde), true)); quads.poser(g); }
		joyau(g, u, cx, cy, 104, CADRE_VIOLET, 0x70B98CFF);
		eclats(g, cx, cy, p(150), u.age - .2, 0xE0B8FF, 54);
		losange(g, cx, y + h - p(2), p(11), ORVIF);
		double v = Voile.mettre(Voile.part() * mots);
		centre(g, tr("premiere"), Suivi.GRAS, cx, y + p(54), ORVIF);
		Voile.mettre(v);
		int k = Math.clamp(Math.round(p(200) / 25F), 1, 10);
		while (k > 1 && k > p(100) / 25 && largeur(u.nom, k) > place - p(140)) k--;
		String s = u.nom;
		while (s.length() > 1 && largeur(s, k) > place - p(140)) s = s.substring(0, s.length() - (s.endsWith("…") ? 2 : 1)).stripTrailing() + "…";
		v = Voile.mettre(Voile.part() * nom);
		int l = largeur(s, k), m = y + p(94), r = (int) Math.round((1 - nom) * p(40));
		grand(g, s, k, cx, m, 0xFFFFFFFF);
		for (int c = -1; c <= 1; c += 2) {
			double a = cx + c * (l / 2.0 + p(34) + r);
			losange(g, a, m + p(2), p(9), VIOLET); losange(g, a + c * p(18), m + p(2), p(6), ORVIF);
			filet(g, (int) (a + c * p(34)), m + p(2), c * Math.min(p(150), Math.max(0, demi - p(180) - l / 2)));
		}
		String fait = u.phrase;
		int police = large(fait, Suivi.NOM) <= place ? Suivi.NOM : Suivi.GRAS;
		centre(g, Suivi.couper(fait, police, place, 1).get(0), police, cx, y + p(135), CLAIR);
		if (!u.detail.isEmpty()) centre(g, Suivi.couper(u.detail, Suivi.FIN, place, 1).get(0), Suivi.FIN, cx, y + p(162), 0xFFD9C2F5);
		Voile.mettre(v);
		mesures = new double[] { cx - Math.max(l / 2.0 + p(60), Math.min(place, large(fait, police)) / 2.0), cy - p(84), cx + Math.max(l / 2.0 + p(60), Math.min(place, large(fait, police)) / 2.0), y + h + p(8), le, l };
	}
	/** Un filet d'or qui s'éteint en s'éloignant du nom. w négatif : vers la gauche. */
	private static void filet(GuiGraphicsExtractor g, int x, int y, int w) {
		int n = 20, t = Suivi.trait(1);
		for (int i = 0; i < n; i++) { int a = x + w * i / n, b = x + w * (i + 1) / n; if (a != b) g.fill(Math.min(a, b), y, Math.max(a, b), y + t, alpha(ORVIF, .55 * (1 - i / (double) n))); }
	}
}
