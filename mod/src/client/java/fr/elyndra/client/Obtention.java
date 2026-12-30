package fr.elyndra.client;

import static fr.elyndra.client.Medailles.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * Une médaille vient d'être gagnée (serveur : ElyndraCore, SuccesMod). Or, améthyste et secrets : elle apparaît en haut de l'écran avec un éclat, quatre secondes ; bronze et argent :
 * une carte à droite (Notifs). Plusieurs d'un coup : la plus belle seulement, les autres dans la cloche. En combat, en donjon ou derrière une fenêtre, tout attend.
 */
public final class Obtention {
	private record Gain(String cle, int metal, String nom, String phrase, int points, boolean secret) { boolean belle() { return secret || metal >= 3; } }
	private static final double DUREE = 4.4, FILE = 12;
	private static final ArrayDeque<Runnable> attente = new ArrayDeque<>();
	private static final Quads quads = new Quads();
	private static @Nullable Gain ici;
	private static double age;
	private static long image;
	private static int montrees;
	private static double fige = -1;

	private Obtention() {}

	static void oublier() { attente.clear(); ici = null; }
	/** Pour les essais : ce qui attend, combien d'animations jouées, et si une est à l'écran ; un instant figé (négatif : le vrai). */
	public static int[] etat() { return new int[] { attente.size(), montrees, ici == null ? 0 : 1 }; }
	public static void figer(double t) { fige = t; }
	public static void vider() { oublier(); }

	/** Tout lire avant de rien montrer : un message abîmé est refusé en entier. */
	static void recevoir(JsonObject d) {
		if (d.has("titre")) {
			String t = EcranMenu.mot(d, "titre", 120), x = EcranMenu.mot(d, "detail", 200);
			if (t.isEmpty()) throw new IllegalStateException("titre");
			file(() -> { Notifs.succes(t, x, "niveau", 3, false); Sons.jouer(Sons.CARILLON, .5, 1.2); });
			return;
		}
		List<Gain> l = new ArrayList<>();
		for (JsonElement e : EcranMenu.liste(d, "l", 12)) {
			JsonObject o = e.getAsJsonObject();
			boolean s = EcranMenu.oui(o, "secret");
			l.add(new Gain(EcranMenu.mot(o, "k", 40), EcranMenu.nombre(o, "r", s ? 0 : 1, 4), EcranMenu.mot(o, "n", 80), EcranMenu.mot(o, "p", 160), EcranMenu.nombre(o, "pts", 0, 99999), s));
		}
		if (l.isEmpty()) throw new IllegalStateException("vide");
		int plus = EcranMenu.nombre(d, "plus", 0, 999, 0);
		file(() -> {
			Gain g = l.get(0);
			for (int i = l.size() - 1; i > 0; i--) carte(l.get(i), true);
			if (plus > 0) Notifs.succes(tr(plus == 1 ? "autre" : "autres", plus), "", "niveau", 3, true);
			if (g.belle() && !Notifs.tranquille() && Interface.visible("notifs")) { ici = g; age = 0; montrees++; }
			else { carte(g, Notifs.tranquille()); if (!Notifs.tranquille()) Sons.jouer(Sons.CARILLON, .4, g.metal == 1 ? 1 : 1.26); }
		});
	}
	private static void file(Runnable r) { if (attente.size() < FILE) attente.add(r); }
	private static String tr(String k, Object... a) { return Component.translatable("elyndra.succes." + k, a).getString(); }
	private static String metal(Gain g) { return g.secret ? tr("secret") : tr("medaille" + g.metal); }
	private static void carte(Gain g, boolean cloche) { Notifs.succes(g.nom, tr("carte", g.secret ? g.phrase : metal(g), g.points), g.secret ? "secret" : g.cle, g.secret ? 4 : g.metal, cloche); }

	/** Le moment est-il bon ? */
	private static boolean calme(Minecraft mc) { return mc.player != null && !Notifs.combat() && !Votes.occupe() && Cinematique.bandes() <= 0 && (mc.gui.screen() == null || mc.gui.screen() instanceof ChatScreen); }

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.1, (t - image) / 1e9);
		image = t;
		if (ici == null && !attente.isEmpty() && calme(mc)) {
			attente.poll().run();
			if (ici != null) { Sons.jouer(Sons.CARILLON, .6, 1); Sons.jouer(Sons.CLOCHE, .35, ici.secret ? .84 : 1); }
		}
		if (ici == null) return;
		double avant = age;
		age += dt;
		if (avant < .16 && age >= .16) Sons.jouer(Sons.CARILLON, .6, ici.metal == 4 || ici.secret ? 1.5 : 1.33);
		if (avant < .34 && age >= .34) Sons.jouer(Sons.CARILLON, .6, 2);
		if (age > DUREE && fige < 0) { ici = null; return; }
		if (mc.player == null || Cinematique.bandes() > 0) return;
		Suivi.regler();
		int e = Polices.echelle();
		double a = fige >= 0 ? fige : age;
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		double voile = Voile.mettre(Voile.part() * Math.clamp(a / .22, 0, 1) * Math.clamp((DUREE - a) / .5, 0, 1));
		try { montrer(g, ici, g.guiWidth() * e / 2, a); } finally { Voile.mettre(voile); g.pose().popMatrix(); }
	}

	private static void montrer(GuiGraphicsExtractor g, Gain q, int cx, double a) {
		int m = q.secret ? 4 : q.metal, c = TEINTES[m], cy = p(146), y = p(212), h = p(136), lum = m == 4 ? 0xE0C0FF : 0xFFE3A0, bord = m == 4 ? VIOLET : OR;
		double z = .75, u = Math.clamp(a / 4.0, 0, 1), arrive = 1 - Math.pow(1 - Math.clamp(a / .38, 0, 1), 3), rebond = 1 + .35 * Math.exp(-a * 7) * Math.cos(a * 15), large = .35 + .65 * arrive;
		bande(g, cx, y, p(250 * large), p(260 * large), h, 0x060B12, .74);
		Medailles.trait(g, cx, y, p(460 * large), Suivi.trait(2), alpha(bord, .95)); Medailles.trait(g, cx, y + h - Suivi.trait(2), p(460 * large), Suivi.trait(2), alpha(bord, .75));
		lueur(g, "halo", cx, cy, p(420 * z), p(400 * z), alpha(c, .42 + .3 * Math.exp(-a * 3)));
		rayons(g, cx, cy, p(470 * z * (.7 + .3 * arrive)), .35 + a * .22, alpha(lum, .34));
		double onde = Math.clamp(a / 1.4, 0, 1);
		if (onde < 1) quads.image(Quads.ONDE, cx, cy, p((96 + 190 * onde) * z), p((96 + 190 * onde) * z), 0, Quads.teinte(lum, .7 * (1 - onde), true));
		eclats(quads, cx, cy, p(150 * z), u, m == 4 ? 0xD8A8FF : 0xFFD070, 54, 1);
		quads.poser(g);
		medaille(g, q.secret ? "secret" : q.cle, m, cx, cy, 3 * Math.max(.2, arrive * rebond), 0xFFFFFFFF);
		double s1 = .55 + .45 * Math.sin(a * 5), s2 = .55 + .45 * Math.sin(a * 5 + 2);
		quads.image(Quads.CASES[50], cx + p(40 * z), cy - p(38 * z), p(34 * s1), p(34 * s1), 0, Quads.teinte(0xFFFFFF, .95 * arrive, true));
		quads.image(Quads.CASES[50], cx - p(48 * z), cy + p(46 * z), p(22 * s2), p(22 * s2), 0, Quads.teinte(0xFFFFFF, .7 * arrive, true));
		quads.poser(g);
		losange(g, cx, y + h - 1, p(9), bord);
		int k = Math.clamp((int) Math.round(1.5 * Polices.echelle()), 2, 10);
		grand(g, q.nom, k, p(700), cx, y + p(46), m == 4 ? 0xFFF0E2FF : 0xFFFFF0C8);
		centre(g, Suivi.couper(q.phrase, Suivi.BUT, p(620), 1).get(0), Suivi.BUT, cx, y + p(82), CLAIR);
		String x1 = metal(q), x2 = tr("points", q.points);
		int la = Tera.large(x1, Suivi.GRAS), lb = Tera.large(x2, Suivi.GRAS), e = p(30), x = cx - (la + lb + e) / 2;
		texte(g, x1, Suivi.GRAS, x, y + p(112), c); losange(g, x + la + e / 2.0, y + p(113), p(6), 0xFF8FA5B8); texte(g, x2, Suivi.GRAS, x + la + e, y + p(112), VERT);
	}
}
