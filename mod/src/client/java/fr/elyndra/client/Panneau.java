package fr.elyndra.client;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import org.jspecify.annotations.Nullable;

/**
 * Le suivi des quêtes, à droite de l'écran, qu'une touche fait glisser hors de l'écran et revenir.
 * Le serveur envoie ses données et {@link Suivi} les dessine. Un serveur plus ancien (ou une fiche de dialogue) l'envoie comme une barre latérale
 * nommée « elyndra_suivi » (ElyndraPNJ, Sidebar) : le jeu la dessine, et seule celle-là est touchée.
 *
 * La languette ne dérange pas : rien du tout quand le panneau est ouvert, un trait fin quand il est fermé.
 * Elle devient un vrai bouton seulement quand la souris est visible (tchat ouvert, ou touche de la souris tenue).
 * Fermé, elle brille quelques secondes quand une quête avance. Les premières fois, la lettre de la touche s'affiche un instant.
 */
public final class Panneau {
	private static final String NOM = "elyndra_suivi";
	private static final int DISTANCE = 0xAABEFF;                       // couleur de « à 120 m » dans le panneau : change sans arrêt, ce n'est pas un progrès
	private static final long GLISSE_NS = 280_000_000L, LUEUR_NS = 6_000_000_000L, AIDE_NS = 7_000_000_000L, CALME_NS = 8_000_000_000L;
	private static final int H = 22, AIDES = 3;
	private static final int OR = 0xF0D79A, ANCIEN = 0xB08A45, NUIT = 0x1A1230;
	private static final int BLEU = 0x6FB4CF, BORD = 0x4D86B4, CLAIR = 0x8CC4EE, NUIT_BLEUE = 0x0A1826, SURVOL = 0x1B3D5E;     // la même languette, aux couleurs du nouveau suivi

	private static @Nullable KeyMapping touche;
	private static boolean ouvert = true, barre, lu;
	private static int aides;
	private static double cache;                                        // 0 = ouvert, 1 = sorti de l'écran (temps, avant adoucissement)
	private static double bouton;                                       // 0 = discret, 1 = bouton entier
	private static long image, lueurA = -1, aideA = -1, vuA = -1;
	private static final Set<String> connues = new HashSet<>();
	private static int zx, zy, zw, zh = H;                              // la languette, en points d'interface (zw = 0 : pas de languette)

	private Panneau() {}

	static void touche(KeyMapping k) { touche = k; }

	/** Le panneau des quêtes est-il affiché par le serveur en ce moment ? */
	public static boolean present() { return barre || Suivi.present(); }
	public static boolean ouvert() { return ouvert; }
	public static boolean brille() { return lueurA > 0 && System.nanoTime() - lueurA < LUEUR_NS; }
	/** La place que le suivi prend au bord droit, en points d'interface (0 : fermé ou absent). */
	static int largeur() {
		if (!ouvert || Interface.ailleurs("quetes")) return 0;
		int[] z = Suivi.present() ? Suivi.zone(-1) : null;
		return z != null ? (int) Math.ceil(z[2] / (double) Polices.echelle()) : barre ? place : 0;
	}
	private static int place;
	private static double barreHaut = 87, barreH = 73;
	/** Tout le suivi, à sa place habituelle, même rangé. */
	static Interface.Rect zone(double l, double h) {
		int[] z = Suivi.present() ? Suivi.zone(-1) : null;
		double e = Polices.echelle();
		if (z != null) return new Interface.Rect(z[0] / e, z[1] / e, z[2] / e, z[3] / e);
		return barre ? new Interface.Rect(l - place, barreHaut, place, barreH) : new Interface.Rect(l - 110, Minicarte.bas() == 0 ? 54 : Minicarte.bas() + 4, 110, 73);
	}
	/** Milieu de la languette, pour les essais. */
	public static int[] languette() { return new int[] { zx + zw / 2, zy + zh / 2 }; }

	public static void basculer() {
		if (!present()) return;
		ouvert = !ouvert;
		lueurA = aideA = -1;
		ecrire();
	}

	/** Nouveau monde ou départ : on oublie ce qui était affiché, pas le choix du joueur. */
	static void oublier() {
		connues.clear();
		barre = false;
		Suivi.oublier();
		lueurA = aideA = vuA = -1;
		zw = 0;
	}

	/** Un clic gauche, souris visible. Vrai = il était pour nous. */
	static boolean clic(double x, double y) {
		double[] p = present() ? Interface.vers("quetes", x, y) : null;
		if (p == null) return false;
		x = p[0]; y = p[1];
		if (zw == 0 || x < zx - 3 || x >= zx + zw + 3 || y < zy - 3 || y >= zy + zh + 3) return Suivi.clic(x, y);
		basculer();
		return true;
	}

	private static @Nullable Objective objectif(Minecraft mc) {
		if (mc.level == null) return null;
		Objective o = mc.level.getScoreboard().getDisplayObjective(DisplaySlot.SIDEBAR);
		return o != null && NOM.equals(o.getName()) ? o : null;
	}

	/** Une fois par demi-seconde : une ligne jamais vue (nouvelle étape, compteur qui monte, nouvelle quête) est un progrès. */
	static void surveiller(Minecraft mc) {
		Objective o = objectif(mc);
		barre = o != null;
		if (!present()) return;
		long t = System.nanoTime();
		if (vuA < 0) {
			vuA = t;
			if (ouvert && aides < AIDES) { aideA = t; aides++; ecrire(); }
		}
		boolean neuf = false;
		for (String l : Suivi.lignes()) neuf |= connues.add(l);
		if (o != null) neuf |= connues.add(texte(o.getDisplayName()));
		if (o != null) for (PlayerScoreEntry e : mc.level.getScoreboard().listPlayerScores(o)) if (!e.isHidden()) neuf |= connues.add(texte(e.display() != null ? e.display() : e.ownerName()));
		if (connues.size() > 4000) connues.clear();
		if (neuf && !ouvert && t - vuA > CALME_NS && !brille()) lueurA = t;
	}

	private static String texte(Component c) {
		StringBuilder b = new StringBuilder();
		c.visit((style, s) -> {
			TextColor k = style.getColor();
			if (k == null || k.getValue() != DISTANCE) b.append(s);
			return Optional.empty();
		}, Style.EMPTY);
		return b.toString().strip();
	}

	static HudElement autour(HudElement jeu) { return (g, delta) -> { if (objectif(Minecraft.getInstance()) == null && !Suivi.present()) dessiner(g, delta, jeu); else Interface.poser(g, "quetes", () -> dessiner(g, delta, jeu)); }; }

	private static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta, HudElement jeu) {
		Minecraft mc = Minecraft.getInstance();
		Objective o = objectif(mc);
		boolean neuf = Suivi.present();
		if (o == null && !neuf) { zw = 0; jeu.extractRenderState(g, delta); return; }
		if (!lu) lire();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(0.1, (t - image) / 1e9);
		image = t;
		cache = vers(cache, ouvert || Interface.edite() ? 0 : 1, dt * 1e9 / GLISSE_NS);
		boolean souris = SourisLibre.active() || mc.gui.screen() instanceof ChatScreen;
		bouton = vers(bouton, souris ? 1 : 0, dt / 0.14);

		double sorti = doux(cache);
		if (neuf) {
			if (sorti >= 1 && o == null) jeu.extractRenderState(g, delta);          // rangé : un autre tableau peut se montrer, comme avant
			Suivi.haut(Minicarte.bas() == 0 ? -1 : Minicarte.bas() + 4);
			// Ailleurs qu'au bord droit, il s'efface en glissant : il ne traverse pas l'écran
			double avant = Voile.mettre(Voile.part() * (Interface.ailleurs("quetes") ? 1 - sorti : 1));
			int[] z = Suivi.dessiner(g, delta, lettre(6), sorti, aide(t), souris);
			Voile.mettre(avant);
			languette(g, mc, t, 0, sorti, z);
			return;
		}
		int largeur = largeur(mc, o) + 5;
		double[] place = place(g, mc, o);
		barreHaut = place[0] + place[1];
		barreH = (9 * Math.min(15, mc.level.getScoreboard().listPlayerScores(o).size()) + 10) * place[2];
		if (sorti < 1) {
			g.pose().pushMatrix();
			g.pose().translate((float) (sorti * (largeur + 6)), 0F);
			if (place[1] != 0 || place[2] != 1) {                              // la minicarte est là : le suivi vient dessous
				g.pose().translate(g.guiWidth(), (float) (place[0] + place[1]));
				g.pose().scale((float) place[2]);
				g.pose().translate(-g.guiWidth(), (float) -place[0]);
			}
			jeu.extractRenderState(g, delta);
			g.pose().popMatrix();
		}
		Panneau.place = (int) Math.ceil(largeur * place[2]);
		languette(g, mc, t, Panneau.place, sorti, null);
	}

	/** Le haut du tableau du jeu, de combien le descendre pour laisser la minicarte au-dessus, et de combien le réduire s'il dépassait de l'écran. */
	private static double[] place(GuiGraphicsExtractor g, Minecraft mc, Objective o) {
		int n = (int) Math.min(15, mc.level.getScoreboard().listPlayerScores(o).stream().filter(e -> !e.isHidden()).count());
		double haut = g.guiHeight() / 2 - 6 * n - 10, h = 9 * n + 10, voulu = Minicarte.bas() + 4;
		if (Minicarte.bas() == 0 || haut >= voulu) return new double[] { haut, 0, 1 };
		return new double[] { haut, voulu - haut, Math.clamp((g.guiHeight() - 2 - voulu) / h, .6, 1) };
	}

	/** Le nom de la touche, ou rien s'il dépasse max lettres. */
	private static String lettre(int max) {
		String l = touche == null || touche.isUnbound() ? "" : touche.getTranslatedKeyMessage().getString();
		return l.length() > max ? "" : l;
	}

	/** Les premières fois, la touche se montre un instant : 0 à 1. */
	private static double aide(long t) {
		if (aideA <= 0 || !ouvert) return 0;
		double s = (t - aideA) / 1e9;
		if (s > AIDE_NS / 1e9) aideA = -1;
		return Math.clamp(Math.min(s / 0.4, (AIDE_NS / 1e9 - s) / 0.8), 0, 1);
	}

	/** La même largeur que le jeu : le titre ou la plus longue ligne. */
	private static int largeur(Minecraft mc, Objective o) {
		Font f = mc.font;
		int w = f.width(o.getDisplayName());
		List<PlayerScoreEntry> l = mc.level.getScoreboard().listPlayerScores(o).stream().filter(e -> !e.isHidden())
			.sorted(Comparator.comparingInt(PlayerScoreEntry::value).reversed()).limit(15).toList();
		for (PlayerScoreEntry e : l) w = Math.max(w, f.width(e.display() != null ? e.display() : e.ownerName()));
		return w;
	}

	/** bandeau : le bouton du nouveau suivi (x, y, largeur, hauteur) ; ouvert, c'est lui qu'on clique, et la languette n'existe que rangée. */
	private static void languette(GuiGraphicsExtractor g, Minecraft mc, long t, int largeur, double sorti, int @Nullable [] bandeau) {
		double b = doux(bouton);
		String lettre = lettre(2);
		boolean neuf = bandeau != null;
		Component mot = neuf ? Component.literal(lettre).withStyle(s -> s.withFont(Polices.GRAS)) : Component.literal(lettre);
		int nuit = neuf ? NUIT_BLEUE : NUIT, vif = neuf ? CLAIR : OR;
		double lueur = 0;
		if (brille()) {
			double s = (t - lueurA) / 1e9, fin = Math.min(1, (LUEUR_NS / 1e9 - s) / 0.6);
			lueur = Math.min(1, s / 0.25) * fin * (0.62 + 0.38 * Math.cos(s * Math.PI * 1.6));
		}
		double aide = aide(t);
		int bord = g.guiWidth(), plein = 11 + (lettre.isEmpty() ? 0 : mc.font.width(mot) + 3);
		zy = bandeau != null ? Math.min(bandeau[1], g.guiHeight() - H - 2) : Math.max(g.guiHeight() / 2 - H, Minicarte.bas() + 4);
		zw = plein;
		zh = H;
		if (bandeau != null && sorti < 0.98) {
			zx = bandeau[0];
			zy = bandeau[1];
			zw = ouvert ? bandeau[2] : 0;
			zh = bandeau[3];
			return;
		}
		zx = (int) Math.round(bord - plein - (1 - sorti) * (largeur + 1));

		if (sorti > 0.98 && b < 1) {                                    // fermé : un trait fin, et sa lueur quand une quête avance
			// un liseré sombre derrière : l'or doit se voir aussi bien sur un ciel clair que la nuit
			double reste = 1 - b;
			if (lueur > 0) {
				for (int i = 0; i < 18; i++) g.fill(bord - 3 - i, zy - 2 + i / 4, bord - 2 - i, zy + H + 2 - i / 4, teinte(nuit, (int) (200 * lueur * reste * (1 - i / 18.0))));
				for (int i = 0; i < 8; i++) g.fill(bord - 3 - i, zy - 2 + i / 2, bord - 2 - i, zy + H + 2 - i / 2, teinte(OR, (int) (190 * lueur * reste * Math.pow(1 - i / 8.0, 2))));
			}
			g.fill(bord - 3, zy - 1, bord, zy + H + 1, teinte(nuit, (int) (150 * reste)));
			g.fill(bord - 2, zy, bord, zy + H, teinte(neuf && lueur == 0 ? BLEU : OR, (int) (255 * reste * Math.max(0.7, lueur))));
		}
		double la = Math.max(b, Math.max(aide, lueur));
		if (la <= 0.02 || sorti > 0.02 && sorti < 0.98 && b <= 0.02) return;

		if (b > 0.02) {
			boolean dessus = b > 0.5 && survol(mc);
			int fond = teinte(neuf ? dessus ? SURVOL : NUIT_BLEUE : dessus ? 0x33215F : NUIT, (int) (225 * b)), cadre = teinte(neuf ? dessus ? CLAIR : BORD : dessus ? OR : ANCIEN, (int) (255 * b));
			g.fill(zx + 1, zy + 1, zx + zw, zy + H - 1, fond);
			g.fill(zx + 1, zy, zx + zw, zy + 1, cadre);
			g.fill(zx + 1, zy + H - 1, zx + zw, zy + H, cadre);
			g.fill(zx, zy + 1, zx + 1, zy + H - 1, cadre);
			// la flèche dit où le panneau va partir : vers le bord pour fermer, vers l'écran pour ouvrir
			int c = teinte(vif, (int) (255 * b)), fx = zx + 4, fy = zy + H / 2;
			for (int i = -3; i < 3; i++) { int d = i < 0 ? 3 + i : 2 - i; int x = ouvert ? fx + d : fx + 2 - d; g.fill(x, fy + i, x + 1, fy + i + 1, c); }
		}
		if (!lettre.isEmpty()) {
			int x = b > 0.02 ? zx + 10 : sorti > 0.98 ? bord - 11 - mc.font.width(mot) : zx + 8;
			g.text(mc.font, mot, x, zy + (H - 8) / 2, teinte(b > 0.02 ? 0xFFFFFF : OR, (int) (255 * la)), !neuf);
		}
	}

	private static boolean survol(Minecraft mc) {
		double x = Interface.sourisX("quetes"), y = Interface.sourisY("quetes");
		return x >= zx - 3 && x < zx + zw + 3 && y >= zy - 3 && y < zy + zh + 3;
	}

	private static double vers(double v, double but, double pas) { return v < but ? Math.min(but, v + pas) : Math.max(but, v - pas); }
	private static double doux(double x) { return x < 0.5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2; }
	/** Transparence 4 à 255 : en dessous, Minecraft dessine le texte opaque. */
	private static int teinte(int rvb, int a) { return Math.clamp(a, 4, 255) << 24 | rvb; }

	// ---- Le choix du joueur, gardé d'une fois sur l'autre (Reglages)
	static void lire() {
		lu = true;
		ouvert = Reglages.oui("quetes", true);
		aides = Reglages.nombre("aides", 0);
		cache = ouvert ? 0 : 1;
	}

	private static void ecrire() { Reglages.ecrire("quetes", ouvert, "aides", aides); }
}
