package fr.elyndra.client;

import static fr.elyndra.client.CarteDessin.*;

import fr.elyndra.client.CarteDonnees.Genre;
import fr.elyndra.client.CarteDonnees.Point;
import fr.elyndra.client.CarteFormes.Forme;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * La minicarte façon TERA, en haut à droite : un bandeau fin (coordonnées, Sans PvP, nom de la zone), un radar rond presque vide, quatre boutons ronds,
 * et la carte transparente posée sur l'écran, cachée tant que le joueur ne la demande pas (touche V, écrite sous le radar).
 * Le nord est en haut. Le radar ne montre que ce que le serveur dit : quêtes, lieux, groupe. Jamais une créature, jamais un autre joueur.
 * Les mesures sont celles du croquis (1920 de large, taille d'interface 4) ; {@link #p} les change en pixels de l'écran.
 */
public final class Minicarte {
	private record Zone(double x, double y, double l, double h, String nom, Runnable action) {
		boolean dans(double a, double b) { return a >= x && a < x + l && b >= y && b < y + h; }
	}
	private static final int[] RAYONS = { 72, 90, 112, 140, 175, 206, 250 };   // blocs visibles sur la carte transparente, du plus près au plus loin
	private static final int PORTEE = 160, LOIN = 1500;                       // le radar, puis jusqu'où un lieu reste accroché au bord
	private static final double BORD = 112;                                   // où s'accrochent les icônes
	private static final long FONDU_NS = 160_000_000L;

	private static @Nullable KeyMapping kCarte, kVerre;
	private static boolean lu, radar = true, verre;
	private static int zoom = 5;
	private static double fondu;                                             // 0 : carte transparente cachée, 1 : posée
	private static long image;
	private static final List<Zone> zones = new ArrayList<>();
	private static double bas;                                               // où elle finit, en points d'interface (0 : absente)
	private static String biome = "";
	private static int compte;

	private Minicarte() {}

	static void touches(KeyMapping carte, KeyMapping transparente) { kCarte = carte; kVerre = transparente; }

	/** Affichée en ce moment ? */
	public static boolean presente() {
		Minecraft mc = Minecraft.getInstance();
		return CarteDonnees.active() && Cinematique.bandes() < .3 && !CarteDonnees.scene() && mc.player != null && !mc.getDebugOverlay().showDebugScreen();
	}
	public static boolean radarOuvert() { return radar; }
	public static boolean verrePose() { return verre; }
	public static int zoom() { return zoom; }
	/** Milieu d'un bouton, en points d'interface, pour les essais. */
	public static double @Nullable [] zone(String nom) {
		for (Zone z : zones) if (z.nom.equals(nom)) return new double[] { z.x + z.l / 2, z.y + z.h / 2 };
		return null;
	}
	private static double basAvant = 84, large = 86;                                       // du bandeau, la dernière fois
	/** Tout le module, bandeau et radar, à sa place habituelle. */
	static Interface.Rect zoneTout(double l) { double w = Math.max(large, radar ? 82 : 0), h = basAvant; return new Interface.Rect(l - w, 0, w, h); }
	/** Les effets de potion, deux rangées au plus. */
	static Interface.Rect zoneEffets(double l) {
		int n = 0;
		var j = Minecraft.getInstance().player;
		if (j != null) for (var x : j.getActiveEffects()) if (x.showIcon()) n++;
		if (n == 0) n = 2;
		if (!presente()) return new Interface.Rect(l - 25 * n - 1, 0, 25 * n + 1, 53);
		Suivi.regler();
		double e = Polices.echelle(), d = radar ? 84 : 0, w = (Suivi.p(60) * Math.min(8, n) + Suivi.p(6)) / e;
		return new Interface.Rect(l - d - w, Suivi.p(64) / e, w, (Suivi.p(72) + (n - 1) / 8 * Suivi.p(84)) / e);
	}
	/** Le radar tout seul, pour ranger l'interface là où la carte n'existe pas. */
	static void exemple(GuiGraphicsExtractor g) {
		Polices.regler();
		CarteFormes.pixels(g);
		int l = g.guiWidth() * Polices.echelle();
		Forme f = CarteFormes.forme("radar_exemple", 280, 280, z -> z.disque(140, 140, 130, 0xB40A1A24).anneau(140, 140, 130, 9, 0xFF04090E).anneau(140, 140, 127, 2.5, 0xFF5FB3C4).anneau(140, 140, 84, 1.5, 0x605FB3C4).anneau(140, 140, 38, 1.5, 0x8C5FB3C4).plein(0xFFD9F6FF, 140, 128, 148, 148, 140, 144, 132, 148));
		CarteFormes.poser(g, f, l - q(172) - f.l() / 2, q(180) - f.h() / 2);
		CarteFormes.points(g);
	}
	/** La ligne où le suivi des quêtes peut commencer, en points d'interface. */
	public static int bas() { return presente() ? (int) Math.ceil(bas) : 0; }

	private static void lire() {
		lu = true;
		radar = Reglages.oui("minicarte", true);
		verre = Reglages.oui("carte_transparente", false);
		zoom = Math.clamp(Reglages.nombre("carte_zoom", 5), 0, RAYONS.length - 1);
	}
	private static void ecrire() { Reglages.ecrire("minicarte", radar, "carte_transparente", verre, "carte_zoom", zoom); }

	static boolean toucheCarte(net.minecraft.client.input.KeyEvent k) { return kCarte != null && kCarte.matches(k); }

	static void basculerVerre() {
		if (!presente()) return;
		verre = montrerVerre() || !verre;
		ecrire();
	}
	/** Cachée dans « Mon interface » : la touche et les boutons la remontrent. */
	private static boolean montrerVerre() {
		if (Interface.visible("carte")) return false;
		Interface.changer("carte", Interface.reglage("carte").cache(false));
		Interface.ecrire();
		return true;
	}
	private static void plier() { radar = !radar; ecrire(); }
	/** Agrandir montre aussi la carte : le bouton fait toujours quelque chose. */
	private static void zoomer(int sens) { if (verre) zoom = Math.clamp(zoom + sens, 0, RAYONS.length - 1); verre = true; montrerVerre(); ecrire(); }
	private static void ouvrir() { Minecraft mc = Minecraft.getInstance(); mc.execute(() -> mc.gui.setScreen(new CarteEcran())); }

	static void tic(Minecraft mc) {
		CarteDonnees.ranger();
		if (!lu) lire();
		while (kVerre != null && kVerre.consumeClick()) basculerVerre();
		while (kCarte != null && kCarte.consumeClick()) if (CarteDonnees.active() && mc.gui.screen() == null) mc.gui.setScreen(new CarteEcran());
		if (mc.player == null || mc.level == null || !CarteDonnees.active()) return;
		CarteDonnees.tic(mc.player);
		if (++compte % 10 != 1) return;
		biome = "";
		if (CarteDonnees.zone().isEmpty() && !CarteDonnees.monde().isEmpty()) mc.level.getBiome(mc.player.blockPosition()).unwrapKey().ifPresent(k -> {
			String c = "biome." + k.identifier().getNamespace() + "." + k.identifier().getPath().replace('/', '.');
			String n = Component.translatable(c).getString();
			biome = n.equals(c) ? "" : n;
		});
	}

	/** Un clic gauche, souris visible (points d'interface). Vrai : il était pour nous. */
	static boolean clic(double x, double y) {
		if (!presente()) return false;
		double[] p = Interface.vers("radar", x, y);
		if (p != null) for (Zone z : zones) if (z.dans(p[0], p[1])) { z.action.run(); return true; }
		return false;
	}

	/** Les effets, les mauvais bordés de rouge, chacun avec le temps qui lui reste. */
	private static void effets(GuiGraphicsExtractor g) {
		var j = Minecraft.getInstance().player;
		if (j == null) return;
		java.util.List<net.minecraft.world.effect.MobEffectInstance> l = new java.util.ArrayList<>();
		for (var x : j.getActiveEffects()) if (x.showIcon()) l.add(x);
		if (l.isEmpty()) return;
		l.sort(java.util.Comparator.comparing((net.minecraft.world.effect.MobEffectInstance x) -> x.getEffect().value().isBeneficial()).reversed().thenComparing(x -> x.getEffect().getRegisteredName()));
		Suivi.regler();
		int e = Polices.echelle(), c = Suivi.p(48), pas = Suivi.p(60), droite = (g.guiWidth() - (radar ? 84 : 0)) * e - Suivi.p(6), n = l.size(), rang = Math.max(1, Math.min(8, n));
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		for (int i = 0; i < n; i++) {
			var x = l.get(i);
			boolean mal = !x.getEffect().value().isBeneficial();
			int cx = droite - (Math.min(rang, n - i / rang * rang) - i % rang) * pas + pas - c, cy = Suivi.p(66) + i / rang * Suivi.p(84);
			Suivi.rect(g, cx - Suivi.trait(2), cy - Suivi.trait(2), c + 2 * Suivi.trait(2), c + 2 * Suivi.trait(2), 0xC004080D);
			g.fillGradient(cx, cy, cx + c, cy + c, 0xF0183248, 0xF0081220);
			Suivi.encadre(g, cx, cy, c, c, Suivi.trait(2), mal ? 0xFFD8574A : 0xFF3E6C93);
			int q = Suivi.p(36);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, net.minecraft.client.gui.Hud.getMobEffectSprite(x.getEffect()), cx + (c - q) / 2, cy + (c - q) / 2, q, q);
			if (x.getAmplifier() > 0 && x.getAmplifier() < 10) ecrire(g, String.valueOf(x.getAmplifier() + 1), cx + c - Suivi.p(4), cy + c - Suivi.p(9), 0xFFFFE7B0, 1);
			if (x.isInfiniteDuration()) continue;
			int s = x.getDuration() / 20;
			ecrire(g, s >= 3600 ? s / 3600 + " h" : s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60, cx + c / 2, cy + Suivi.p(62), s < 10 ? 0xFFFFB3A6 : 0xFFFFFFFF, .5);
		}
		g.pose().popMatrix();
	}
	private static void ecrire(GuiGraphicsExtractor g, String s, int x, int milieu, int c, double ou) { Suivi.ecrire(g, Suivi.suite(s, Suivi.LETTRE), (int) Math.round(x - Suivi.large(s, Suivi.LETTRE) * ou), Suivi.base(milieu, 0, 19), c); }
	/** Les effets de potion du jeu sont dans le même coin : ils se rangent à gauche du radar. */
	static HudElement effets(HudElement jeu) {
		return (g, d) -> {
			if (!presente()) { jeu.extractRenderState(g, d); return; }
			effets(g);
		};
	}

	// ------------------------------------------------------------------ dessin

	private static double p(double croquis) { return croquis * CarteFormes.k(); }
	private static int q(double croquis) { return (int) Math.round(p(croquis)); }
	private static void zone(double x, double y, double l, double h, String nom, Runnable r) { int e = Polices.echelle(); zones.add(new Zone(x / e, y / e, l / e, h / e, nom, r)); }

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		zones.clear();
		bas = 0;
		if (!presente()) { fondu = 0; if (Interface.edite()) { Interface.poser(g, "carte", () -> exempleVerre(g)); Interface.poser(g, "radar", () -> exemple(g)); } return; }
		if (!lu) lire();
		Minecraft mc = Minecraft.getInstance();
		Polices.regler();
		CarteTerrain.tour();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(1e8, t - image);
		image = t;
		fondu = Math.clamp(fondu + (verre || Interface.edite() ? dt : -dt) / FONDU_NS, 0, 1);
		float part = delta.getGameTimeDeltaPartialTick(false);
		Vec3 moi = mc.player.getPosition(part);
		double angle = Math.toRadians(mc.player.getViewYRot(part) + 180);
		boolean souris = SourisLibre.active() || mc.gui.screen() instanceof ChatScreen;
		int e = Polices.echelle();
		double mx = souris ? Interface.sourisX("radar") * e : -1, my = souris ? Interface.sourisY("radar") * e : -1;
		CarteFormes.pixels(g);
		double l = g.guiWidth() * e, h = g.guiHeight() * e;
		CarteFormes.points(g);
		if (fondu > 0) Interface.poser(g, "carte", () -> {                 // la touche V ; pendant qu'on range l'interface, elle se montre toujours
			CarteFormes.pixels(g);
			boolean vue = verre(g, l, h, moi, angle, t);
			CarteFormes.points(g);
			if (!vue && Interface.edite()) exempleVerre(g);
		});
		Interface.poser(g, "radar", () -> {
			CarteFormes.pixels(g);
			bandeau(g, l, moi, mx, my);
			if (radar) radar(g, l, moi, angle, t, mx, my);
			CarteFormes.points(g);
		});
		basAvant = bas;
	}

	// ---- le bandeau

	private static void bandeau(GuiGraphicsExtractor g, double l, Vec3 moi, double mx, double my) {
		int h = q(50), e = Polices.echelle(), marge = q(20);
		String coord = nombre((int) Math.floor(moi.x)) + ", " + nombre((int) Math.floor(moi.z)), nom = CarteDonnees.zone().isEmpty() ? biome : CarteDonnees.zone();
		nom = court(nom, Polices.TEXTE, 88);
		int lc = Math.max(large(coord, chiffre()), 26) * e, ln = nom.isEmpty() ? 0 : Math.max(large(nom, Polices.TEXTE) * e, q(170)), lp = CarteDonnees.sansPvp() ? large(tr("sans_pvp"), Polices.PETIT) * e : 0;
		boolean ou = Interface.option("radar", 0);
		int c = q(36), x = (int) l - q(10) - c, y = (h - c) / 2;
		double large = l - x + q(10) + (ln > 0 ? ln + 2 * marge : 0) + (lp > 0 ? lp + 2 * marge : 0) + (ou ? lc + 2 * marge : 0) + q(40);
		Minicarte.large = large / e;
		Forme f = CarteFormes.forme("bandeau", 512, 50, z -> z.fond((a, b) -> (int) (224 * Math.min(1, a / .14)) << 24 | (b > .955 ? 0x2F5F86 : 0x070D15)));
		g.blit(RenderPipelines.GUI_TEXTURED, f.id(), (int) (l - large), 0, 0, 0, (int) large + 1, h, f.l(), f.h(), f.l(), f.h(), 0xFFFFFFFF);
		carre(g, x, y, c, radar, mx, my);
		zone(x - q(6), 0, l - x + q(6), h, "plier", Minicarte::plier);
		x -= q(10);
		if (ln > 0) {
			trait(g, x, h);
			x -= marge + ln;
			pxTexte(g, nom, Polices.TEXTE, x + (ln - large(nom, Polices.TEXTE) * e) / 2.0, h / 2.0 - 4.6 * e, 0xFFEEF3F8, false);
			x -= marge;
		}
		if (lp > 0) {
			trait(g, x, h);
			x -= marge + lp;
			pxTexte(g, tr("sans_pvp"), Polices.PETIT, x, h / 2.0 - 4.9 * e, 0xFFA5E08E, false);
			x -= marge;
		}
		if (ou) {
			trait(g, x, h);
			x -= marge + lc;
			pxTexte(g, coord, chiffre(), x + lc - large(coord, chiffre()) * e, h / 2.0 - 4.9 * e, 0xFFB9CBDB, false);
		}
		bas = h / (double) e;
	}

	private static void trait(GuiGraphicsExtractor g, int x, int h) { g.fill(x, q(12), x + Math.max(1, q(1.5)), h - q(12), 0xFF35506A); }

	private static void carre(GuiGraphicsExtractor g, int x, int y, int c, boolean haut, double mx, double my) {
		boolean d = mx >= x - q(6) && my >= 0 && my < y + c + q(6);
		int b = Math.max(1, q(2));
		g.fill(x - b, y - b, x + c + b, y + c + b, 0xFF04080D);
		g.fill(x, y, x + c, y + c, d ? 0xFF8CC4EE : 0xFF4D86B4);
		g.fillGradient(x + b, y + b, x + c - b, y + c - b, d ? 0xFF25527D : 0xFF16324D, d ? 0xFF14304A : 0xFF0A1826);
		Forme f = CarteFormes.forme(haut ? "chevron_haut" : "chevron_bas", 22, 22, z -> { if (haut) z.trait(3, 0xFFA9DCF5, 5, 13.5, 11, 7.5, 17, 13.5); else z.trait(3, 0xFFA9DCF5, 5, 8.5, 11, 14.5, 17, 8.5); });
		CarteFormes.poser(g, f, x + (c - f.l()) / 2, y + (c - f.h()) / 2);
	}

	// ---- le radar

	private static void radar(GuiGraphicsExtractor g, double l, Vec3 moi, double angle, long t, double mx, double my) {
		double cx = Math.round(l - p(172)), cy = Math.round(p(206));
		int e = Polices.echelle();
		Forme f = CarteFormes.forme("radar", 280, 280, z -> {
			z.disque(140, 140, 130, d -> d < .72 ? CarteFormes.entre(0x800A1A24, 0x9E071019, d / .72) : CarteFormes.entre(0x9E071019, 0xDB14404E, (d - .72) / .28));
			z.anneau(140, 140, 130, 9, 0xFF04090E).anneau(140, 140, 127, 2.5, 0xFF5FB3C4).anneau(140, 140, 133.5, 1.5, 0xFF2B6675);
			for (int i = 0; i < 24; i++) {
				double a = i * Math.PI / 12, r = i % 3 == 0 ? 114 : 117, s = i % 3 == 0 ? 124 : 122;
				if (i != 0) z.trait(1.5, 0x995FB3C4, 140 + r * Math.sin(a), 140 - r * Math.cos(a), 140 + s * Math.sin(a), 140 - s * Math.cos(a));
			}
			z.anneau(140, 140, 38, 1.5, 0x8C5FB3C4).anneau(140, 140, 84, 1.5, 0x385FB3C4);
			z.trait(1.5, 0x805FB3C4, 140, 68, 140, 120).trait(1.5, 0x805FB3C4, 140, 160, 140, 212).trait(1.5, 0x805FB3C4, 68, 140, 120, 140).trait(1.5, 0x805FB3C4, 160, 140, 212, 140);
		});
		CarteFormes.poser(g, f, (int) cx - f.l() / 2, (int) cy - f.h() / 2);
		CarteFormes.tourner(g, CarteFormes.forme("regard", 230, 230, z -> cone(z, 115, 110, 0x1F7FE3FF)), cx, cy, angle);

		String ici = CarteDonnees.ici();
		double k = BORD / PORTEE;
		for (Point s : CarteDonnees.lieux()) if (s.genre() == Genre.VELIKA && s.monde().equals(ici)) {      // les échoppes : de petits losanges
			double x = (s.x() - moi.x) * k, z = (s.z() - moi.z) * k;
			if (Math.hypot(x, z) < 104) losange(g, cx + p(x), cy + p(z), 255);
		}
		List<double[]> mis = new ArrayList<>();
		Point guide = CarteDonnees.guide();
		for (Point s : aMontrer(moi, ici, 3)) {
			double x = (s.x() - moi.x) * k, z = (s.z() - moi.z) * k, d = Math.hypot(x, z);
			boolean vise = s == guide || guide != null && s.cle().equals(guide.cle());
			if (d > BORD) { x *= BORD / d; z *= BORD / d; }
			if (s.genre() == Genre.GROUPE && d > BORD) {                      // au bord, son point se décale plutôt que de couvrir une icône
				double a = Math.atan2(z, x);
				for (int i = 1; i < 7; i++) { boolean pris = false; for (double[] m : mis) pris |= Math.hypot(m[0] - x, m[1] - z) < 21; if (!pris) break; double b = a + (i % 2 == 0 ? -1 : 1) * (i + 1) / 2 * .2; x = BORD * Math.cos(b); z = BORD * Math.sin(b); }
			}
			if (s.genre() == Genre.GROUPE) { ami(g, cx + p(x), cy + p(z), 5.5, 255); if (vise) halo(g, cx + p(x), cy + p(z), 13, t); continue; }
			if (d < 9 && !vise) continue;                                   // on y est
			boolean gene = false;
			for (double[] m : mis) gene |= Math.hypot(m[0] - x, m[1] - z) < 25;
			if (gene && !vise) continue;
			mis.add(new double[] { x, z });
			if (vise) halo(g, cx + p(x), cy + p(z), 21, t);
			pxIcone(g, s.icone(), cx + p(x), cy + p(z), facteur(1), 255);
		}
		CarteDonnees.Signal signal = CarteDonnees.signal();
		if (signal != null && signal.monde().equals(ici)) {
			double x = (signal.x() + .5 - moi.x) * k, z = (signal.z() + .5 - moi.z) * k, d = Math.hypot(x, z);
			if (d > BORD) { x *= BORD / d; z *= BORD / d; }
			ondes(g, cx + p(x), cy + p(z), t, 255);
		}
		CarteFormes.tourner(g, CarteFormes.forme("moi_petit", 24, 24, z -> z.plein(0xFF04202C, 12, -1, 21.5, 21.5, 12, 17, 2.5, 21.5).plein(0xFFD9F6FF, 12, 3.5, 18, 18.5, 12, 15, 6, 18.5)), cx, cy, angle);
		pxTexte(g, "N", Polices.PETITGRAS, cx - large("N", Polices.PETITGRAS) * e / 2.0, cy - p(110) - 4.9 * e, 0xFF7FD6EA, true);

		// la touche, écrite sous le radar ; sous la souris, ce que fait le bouton
		String mot = tr(verre && Interface.visible("carte") ? "cacher" : "voir"), touche = nomTouche(kVerre), m = nomTouche(kCarte);
		if (rond(g, "carte", cx - p(115), cy - p(101), false, mx, my, Minicarte::ouvrir)) { mot = tr("aide.carte"); touche = m; }
		if (m.isEmpty() || m.length() > 2) losange(g, cx - p(115), cy - p(101), 255);
		else pxTexte(g, m, Polices.GRAS, cx - p(115) - large(m, Polices.GRAS) * e / 2.0, cy - p(101) - 4.6 * e, 0xFFDFF3FF, false);
		rond(g, "verre", cx - p(97), cy + p(103), verre, mx, my, Minicarte::basculerVerre);
		Forme plan = CarteFormes.forme("plan", 26, 26, z -> z.trait(2.2, 0xFFDFF3FF, 4, 7, 10, 4, 16, 7, 22, 4, 22, 19, 16, 22, 10, 19, 4, 22, 4, 7).trait(2, 0xFFDFF3FF, 10, 4, 10, 19).trait(2, 0xFFDFF3FF, 16, 7, 16, 22));
		CarteFormes.poser(g, plan, (int) Math.round(cx - p(97) - plan.l() / 2.0), (int) Math.round(cy + p(103) - plan.h() / 2.0));
		if (rond(g, "plus", cx - p(43), cy + p(134), false, mx, my, () -> zoomer(-1))) { mot = tr("aide.plus"); touche = ""; }
		signe(g, cx - p(43), cy + p(134), true);
		if (rond(g, "moins", cx + p(13), cy + p(138), false, mx, my, () -> zoomer(1))) { mot = tr("aide.moins"); touche = ""; }
		signe(g, cx + p(13), cy + p(138), false);

		CarteVerre.Vue v = CarteVerre.vue();
		if (mot.equals(tr("cacher")) && (CarteDonnees.monde().isEmpty() || v != null && v.vide())) { mot = tr("pas_ici"); touche = ""; }

		int lt = touche.isEmpty() ? 0 : Math.max(q(30), large(touche, Polices.PETITGRAS) * e + q(14)), lm = large(mot, Polices.PETIT) * e, ecart = lt == 0 ? 0 : q(9), y = (int) Math.round(cy + p(168)), h = q(34), b = Math.max(1, q(2));
		int x = (int) Math.round(Math.min(cx - (lt + ecart + lm) / 2.0, l - lt - ecart - lm - p(8)));
		if (lt > 0) {
			g.fill(x, y, x + lt, y + h, 0xFF4D86B4);
			g.fill(x + b, y + b, x + lt - b, y + h - b, 0xFF0A1826);
			pxTexte(g, touche, Polices.PETITGRAS, x + (lt - large(touche, Polices.PETITGRAS) * e) / 2.0, y + h / 2.0 - 4.9 * e, 0xFFDFF3FF, false);
		}
		pxTexte(g, mot, Polices.PETIT, x + lt + ecart, y + h / 2.0 - 4.9 * e, 0xFFEEF3F8, true);
		zone(x, y, lt + ecart + lm, h, "mot", Minicarte::basculerVerre);
		bas = (y + h) / (double) e;
	}

	/** Ce qui mérite sa place : la cible du guide, les quêtes, le groupe, puis les lieux les plus proches. */
	private static List<Point> aMontrer(Vec3 moi, String ici, int lieux) {
		List<Point> l = new ArrayList<>(), pres = new ArrayList<>();
		Point guide = CarteDonnees.guide();
		if (guide != null && guide.monde().equals(ici)) l.add(guide);
		for (Point s : CarteDonnees.quetes()) if (s.monde().equals(ici) && !CarteDonnees.guide(s)) l.add(s);
		for (List<Point> k : List.of(CarteDonnees.lieux(), CarteDonnees.reperes())) for (Point s : k)
			if (s.genre() != Genre.VELIKA && s.monde().equals(ici) && !CarteDonnees.guide(s) && loin(s, moi) < (s.genre() == Genre.REPERE ? PORTEE : LOIN)) pres.add(s);
		pres.sort(Comparator.comparingDouble(s -> loin(s, moi)));
		l.addAll(pres.subList(0, Math.min(lieux, pres.size())));
		for (Point s : CarteDonnees.amis()) if (s.monde().equals(ici) && !CarteDonnees.guide(s)) l.add(s);
		return l;
	}
	private static double loin(Point s, Vec3 moi) { return Math.hypot(s.x() - moi.x, s.z() - moi.z); }

	/** Ce que le joueur a sous les yeux : un cône pâle, vers le haut de la feuille. */
	private static void cone(CarteFormes.Toile z, double c, double r, int couleur) {
		double[] a = new double[2 * 14];
		a[0] = a[1] = c;
		for (int i = 0; i < 13; i++) { double o = Math.toRadians(-28 + 56.0 * i / 12); a[2 + 2 * i] = c + r * Math.sin(o); a[3 + 2 * i] = c - r * Math.cos(o); }
		z.plein(couleur, a);
	}

	private static boolean rond(GuiGraphicsExtractor g, String nom, double cx, double cy, boolean allume, double mx, double my, Runnable r) {
		boolean d = Math.hypot(mx - cx, my - cy) < p(26);
		Forme f = CarteFormes.forme("rond" + (allume ? "_or" : "") + (d ? "_vif" : ""), 58, 62, z -> {
			for (int i = 5; i > 0; i--) z.disque(29, 31, 25 + i, 0x18000000);
			z.disque(29, 29, 26, 0xFF05090E);
			z.disque(29, 29, 23, x -> CarteFormes.entre(d ? 0xFF3A7DA6 : 0xFF24506F, d ? 0xFF10273A : 0xFF07121C, Math.min(1, x / .8)));
			z.anneau(29, 29, 22, 2, allume ? 0xFFF0D79A : 0xFF6FB4CF);
		});
		CarteFormes.poser(g, f, (int) Math.round(cx - p(29)), (int) Math.round(cy - p(29)));
		zone(cx - p(25), cy - p(25), p(50), p(50), nom, r);
		return d;
	}

	private static void signe(GuiGraphicsExtractor g, double cx, double cy, boolean plus) {
		int x = (int) Math.round(cx), y = (int) Math.round(cy), a = Math.max(2, q(7)), b = Math.max(1, q(1.6));
		g.fill(x - a, y - b, x + a, y + b, 0xFFDFF3FF);
		if (plus) g.fill(x - b, y - a, x + b, y + a, 0xFFDFF3FF);
	}

	private static void losange(GuiGraphicsExtractor g, double x, double y, int alpha) {
		Forme f = CarteFormes.forme("losange", 16, 16, z -> z.plein(0xFF1A1204, 8, .5, 15.5, 8, 8, 15.5, .5, 8).plein(0xFFF3C969, 8, 3, 13, 8, 8, 13, 3, 8));
		CarteFormes.poser(g, f, (int) Math.round(x - f.l() / 2.0), (int) Math.round(y - f.h() / 2.0), alpha << 24 | 0xFFFFFF);
	}

	private static void ami(GuiGraphicsExtractor g, double x, double y, double r, int alpha) {
		Forme f = CarteFormes.forme("ami" + r, 2 * r + 6, 2 * r + 6, z -> z.disque(r + 3, r + 3, r + 2, 0xFF06210A).disque(r + 3, r + 3, r, 0xFF7EE06A));
		CarteFormes.poser(g, f, (int) Math.round(x - f.l() / 2.0), (int) Math.round(y - f.h() / 2.0), alpha << 24 | 0xFFFFFF);
	}

	/** La cible du guide : un anneau doré qui respire. */
	static void halo(GuiGraphicsExtractor g, double x, double y, double r, long t) {
		Forme f = CarteFormes.forme("halo" + r, 2 * r + 8, 2 * r + 8, z -> z.anneau(r + 4, r + 4, r, 5, 0x60F0D79A).anneau(r + 4, r + 4, r, 2.5, 0xFFFFE9B0));
		CarteFormes.poser(g, f, (int) Math.round(x - f.l() / 2.0), (int) Math.round(y - f.h() / 2.0), (int) (190 + 65 * Math.sin(t / 3.2e8)) << 24 | 0xFFFFFF);
	}

	/** L'endroit qu'un ami montre : des ronds qui s'élargissent. */
	static void ondes(GuiGraphicsExtractor g, double x, double y, long t, int alpha) {
		Forme f = CarteFormes.forme("onde", 64, 64, z -> z.anneau(32, 32, 28, 4, 0xFF9DF08A));
		for (int i = 0; i < 2; i++) {
			double a = (t / 1.6e9 + i * .5) % 1;
			g.pose().pushMatrix();
			g.pose().translate((float) x, (float) y);
			g.pose().scale((float) (.2 + .8 * a));
			g.pose().translate(-f.l() / 2F, -f.h() / 2F);
			CarteFormes.poser(g, f, 0, 0, (int) (alpha * (1 - a)) << 24 | 0xFFFFFF);
			g.pose().popMatrix();
		}
	}

	private static String nomTouche(@Nullable KeyMapping k) { return k == null || k.isUnbound() ? "" : k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT); }

	// ---- la carte transparente

	/** Son rond, à sa place habituelle, en pixels : milieu x, milieu y, rayon. */
	private static double[] rondVerre(double l, double h) {
		double k = CarteFormes.k(), r = Math.min(280 * k, h * .29);
		return new double[] { Math.round(Math.clamp(l - Panneau.largeur() * Polices.echelle() - r - 24 * k, l * .4, Math.max(l * .4, l - 630 * k))), Math.round(Math.min(490 * k, h * .47)), r };
	}
	static Interface.Rect zoneVerre(double l, double h) {
		double e = Polices.echelle();
		double[] c = rondVerre(l * e, h * e);
		return new Interface.Rect((c[0] - c[2]) / e, (c[1] - c[2]) / e, 2 * c[2] / e, 2 * c[2] / e);
	}
	/** Un rond vide, pour la ranger là où rien n'est encore exploré. */
	private static void exempleVerre(GuiGraphicsExtractor g) {
		Polices.regler();
		CarteFormes.pixels(g);
		int e = Polices.echelle();
		double[] c = rondVerre(g.guiWidth() * e, g.guiHeight() * e);
		double z = c[2] / CarteFormes.k();
		Forme f = CarteFormes.forme("verre_exemple", (int) (2 * z), (int) (2 * z), x -> x.disque(z, z, z - 4, 0x780A1A24).anneau(z, z, z - 4, 2.5, 0x805FB3C4).anneau(z, z, z * .6, 1.5, 0x405FB3C4));
		CarteFormes.poser(g, f, (int) (c[0] - f.l() / 2.0), (int) (c[1] - f.h() / 2.0));
		CarteFormes.points(g);
	}

	/** Faux : il n'y a rien à montrer ici. */
	private static boolean verre(GuiGraphicsExtractor g, double l, double h, Vec3 moi, double angle, long t) {
		double[] rv = rondVerre(l, h);
		double k = CarteFormes.k(), cx = rv[0], cy = rv[1], r = rv[2], pb = r / RAYONS[zoom];
		boolean range = Interface.ailleurs("carte");                        // le joueur l'a déplacée : ses noms tiennent dans l'écran, pas à côté des quêtes
		double droite = range ? Interface.droite("carte") * Polices.echelle() - 8 * k : l - Panneau.largeur() * Polices.echelle() - 8 * k, gauche = range ? Interface.gauche("carte") * Polices.echelle() + 8 * k : 0;
		int a = (int) (255 * fondu), blanc = a << 24 | 0xFFFFFF, e = Polices.echelle();
		String monde = CarteDonnees.monde(), ici = CarteDonnees.ici();
		if (a < 8 || monde.isEmpty()) return false;                               // l'intérieur d'un donjon n'a pas de carte : pas de rond vide au milieu de l'écran
		CarteVerre.suivre(monde, moi.x, moi.z, RAYONS[zoom] / 2);
		CarteVerre.Vue v = CarteVerre.vue();
		if (v == null || v.vide() || !v.monde().equals(monde)) return false;
		Forme ombre = CarteFormes.forme("ombre", 300, 300, z -> z.fond((x, y) -> {
			double d = Math.hypot(x - .5, y - .5) * Math.sqrt(2);
			return (int) (d < .3 ? 166 : d < .52 ? 166 - (d - .3) / .22 * 38 : Math.max(0, 128 * (1 - (d - .52) / .18))) << 24 | 0x0A141C;
		}));
		int o = (int) (r * 600 / 560);
		g.blit(RenderPipelines.GUI_TEXTURED, ombre.id(), (int) cx - o, (int) cy - o, 0, 0, 2 * o, 2 * o, ombre.l(), ombre.h(), ombre.l(), ombre.h(), blanc);
		int n = 2 * v.rayon() + 1;
		g.pose().pushMatrix();
		g.pose().translate((float) (cx + (2.0 * (v.x() - v.rayon()) - moi.x) * pb), (float) (cy + (2.0 * (v.z() - v.rayon()) - moi.z) * pb));
		g.pose().scale((float) (2 * pb));
		g.blit(RenderPipelines.GUI_TEXTURED, CarteVerre.TEXTURE, 0, 0, 0, 0, n, n, n, n, 256, 256, blanc);
		g.pose().popMatrix();
		double bord = r * 236 / 280;
		Point guide = CarteDonnees.guide();
		if (guide != null && guide.monde().equals(ici)) {
			double x = (guide.x() - moi.x) * pb, z = (guide.z() - moi.z) * pb, d = Math.hypot(x, z), u = Math.min(1, bord / Math.max(1, d));
			pointilles(g, cx, cy, cx + x * u, cy + z * u, t, a);
		}
		for (Point s : CarteDonnees.lieux()) if (s.genre() == Genre.VELIKA && s.monde().equals(ici) && loin(s, moi) * pb < bord) losange(g, cx + (s.x() - moi.x) * pb, cy + (s.z() - moi.z) * pb, a);
		List<double[]> mis = new ArrayList<>();
		for (Point s : aMontrer(moi, ici, 4)) {
			double x = (s.x() - moi.x) * pb, z = (s.z() - moi.z) * pb, d = Math.hypot(x, z);
			if (d > bord) { x *= bord / d; z *= bord / d; }
			boolean ami = s.genre() == Genre.GROUPE, vise = CarteDonnees.guide(s);
			String nom = court(s.nom(), Polices.PETITGRAS, 72);
			double lm = large(nom, Polices.PETITGRAS) * e / 2.0, nx = Math.max(gauche - cx + lm, Math.min(x, droite - cx - lm)), ic = (ami ? 9 : 19) * k;
			double[] icone = { x - ic, z - (ami ? 17 : 29) * k, x + ic, z + (ami ? 1 : 9) * k }, mot = { nx - lm, z + (ami ? 1 : 9) * k, nx + lm, z + (ami ? 27 : 35) * k };
			boolean gene = d < 12 * k || !CarteEcran.libre(mis, icone, 0) || !CarteEcran.libre(mis, mot, 0);
			if (gene && !ami && !vise) continue;
			mis.add(icone);
			if (!gene) mis.add(mot);
			double px = cx + x, py = cy + z;
			if (ami) ami(g, px, py - p(8), 6, a);
			else { if (vise) halo(g, px, py - p(10), 26, t); pxIcone(g, s.icone(), px, py - p(10), facteur(1.27), a); }
			if (!gene || vise) pxTexte(g, nom, Polices.PETITGRAS, cx + nx - lm, py + (ami ? p(1) : p(11)), a << 24 | (ami ? VERT : s.genre() == Genre.QUETE ? JAUNE : CIEL) & 0xFFFFFF, true);
		}
		CarteDonnees.Signal signal = CarteDonnees.signal();
		if (signal != null && signal.monde().equals(ici)) {
			double x = (signal.x() + .5 - moi.x) * pb, z = (signal.z() + .5 - moi.z) * pb, d = Math.max(1, Math.hypot(x, z)), u = Math.min(1, bord / d);
			ondes(g, cx + x * u, cy + z * u, t, a);
		}
		CarteFormes.tourner(g, CarteFormes.forme("moi_verre", 72, 72, z -> { cone(z, 36, 34, 0x477FE3FF); z.plein(0xFF04202C, 36, 21, 48.5, 49.5, 36, 44, 23.5, 49.5).plein(0xFF7FE3FF, 36, 25.5, 44.8, 46, 36, 41.5, 27.2, 46); }), cx, cy, angle);
		return true;
	}

	/** Le chemin du guide : des points bleus qui avancent vers la cible. */
	static void pointilles(GuiGraphicsExtractor g, double x1, double y1, double x2, double y2, long t, int alpha) {
		double d = Math.hypot(x2 - x1, y2 - y1), pas = Math.max(5, p(16));
		if (d < pas) return;
		Forme f = CarteFormes.forme("pas", 14, 14, z -> z.disque(7, 7, 5.5, 0xCC2A1605).disque(7, 7, 3.4, 0xFF6FD0FF));
		for (double s = t / 1e9 % 1 * pas; s < d; s += pas) CarteFormes.poser(g, f, (int) Math.round(x1 + (x2 - x1) * s / d - f.l() / 2.0), (int) Math.round(y1 + (y2 - y1) * s / d - f.h() / 2.0), alpha << 24 | 0xFFFFFF);
	}
}
