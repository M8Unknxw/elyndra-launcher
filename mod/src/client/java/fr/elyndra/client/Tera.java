package fr.elyndra.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/** Les fenêtres façon TERA : cadres, boutons, cases, signes et textes, d'après les croquis validés par Brandon (30/12). Mesures : 1920 de large, taille d'interface 4. */
final class Tera {
	private Tera() {}
	static final int NUIT = 0xF4070D15, BORD = 0xFF4D86B4, LISERE = 0xFF35506A, FIN = 0xFF22384E, FILET = 0x305B8FB8, CLAIR = 0xFFEEF3F8, DOUX = 0xFFC6D6E4, PALE = 0xFFA9BCCC, OR = 0xFFE0B85C, ORCLAIR = 0xFFFFE7B0, TITRE = 0xFFF3D796,
		VERT = 0xFF7BE39A, GRIS = 0xFF95A2AF, REFUS = 0xFFFFA98A, ORANGE = 0xFFFFB25E, SIGNE = 0xFF9CC6E6;
	static final int[] VOIES = { 0xFFB9CBDB, 0xFFFFB27A, 0xFFCDA6FF, 0xFF8FF0E6, 0xFFA5E88A };
	private static final String[] NOMS = { "aucune", "feu", "necro", "soin", "nature" };
	/** Des tailles de plus que celles du suivi : une somme, le nom d'une fenêtre, une valeur, une réplique (et en gras), le nom de celui qui parle. Faites par outils/polices.py. */
	static final int SOMME = 100, GRAND = 101, GROS = 102, DIT = 103, DITGRAS = 104, NOM = 105;
	private static final String[] PLUS = { "tera_somme", "tera_titre", "tera_gros", "tera_dit", "tera_ditgras", "tera_nom" };
	private static final double[] HAUT = { 25, 27, 21, 23, 23, 22, 19 }, HAUTPLUS = { 54, 31, 36, 31, 31, 46 };
	private static final List<String> SIGNES = List.of("perso quete exploit collection ville garde loupe croix coche oeil cache attente crayon cadenas alerte echange epee pied sac bulle couronne plus groupe sortie coeur goutte sablier fleche soin eclair maison carte epees coffre roue aide livre retour marteau cle glyphe vers lettre lettreouverte".split(" "));

	static int p(double x) { return Suivi.p(x); }
	private static int e() { return Polices.echelle(); }
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + n + ".png"); }
	/** « Nécromancien, niveau 26 » */
	static String voie(int v, int niveau) { return Component.translatable("elyndra.echange.voie", Component.translatable("elyndra.rencontre." + NOMS[v]), niveau).getString(); }
	static String argent(long n) { return String.format(java.util.Locale.ROOT, "%,d", n).replace(',', ' '); }

	// ---- textes
	static FormattedCharSequence suite(String s, int police) {
		if (police < SOMME) return Suivi.suite(s, police);
		FontDescription f = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, PLUS[police - SOMME] + "_" + Suivi.variante()));
		return Component.literal(s).withStyle(x -> x.withFont(f)).getVisualOrderText();
	}
	static int large(String s, int police) { return (int) Math.ceil(Minecraft.getInstance().font.getSplitter().stringWidth(suite(s, police)) * e()); }
	private static int base(int milieu, int police) { return Suivi.base(milieu, 0, police < SOMME ? HAUT[police] : HAUTPLUS[police - SOMME]); }
	/** Un texte dont on donne le milieu en hauteur. Rend sa largeur. */
	static int texte(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { Suivi.ecrire(g, suite(s, police), x, base(milieu, police), c); return large(s, police); }
	static void droite(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { texte(g, s, police, x - large(s, police), milieu, c); }
	static void centre(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { texte(g, s, police, x - large(s, police) / 2, milieu, c); }
	static void coupe(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int c) { for (String q : Suivi.couper(s, police, w, 1)) texte(g, q, police, x, milieu, c); }

	// ---- images
	static boolean connu(String signe) { return SIGNES.contains(signe); }
	static void signe(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int t = p(taille), n = SIGNES.size() * (t + 2);
		g.blit(RenderPipelines.GUI_TEXTURED, image("signes_" + taille + "_" + Suivi.variante()), cx - t / 2, cy - t / 2, (float) (SIGNES.indexOf(nom) * (t + 2)), 0F, t, t, t, t, n, t, c);
	}
	static void piece(GuiGraphicsExtractor g, int cx, int cy, int taille) { int t = p(taille); g.blit(RenderPipelines.GUI_TEXTURED, image("piece"), cx - t / 2, cy - t / 2, 0F, 0F, t, t, t, t, t, t, 0xFFFFFFFF); }
	static void embleme(GuiGraphicsExtractor g, int voie, int x, int y, int c) {
		int k = c > 30 ? 2 : 1;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/groupe/voies" + (k == 2 ? "" : "_petit") + ".png"), x, y, voie * 60F * k, 0F, c, c, 60 * k, 60 * k, 300 * k, 60 * k, 0xFFFFFFFF);
	}

	// ---- cadres
	/** Un cadre. Tourné dans l'espace, ses lignes du haut et du bas sont adoucies : pas d'escalier. */
	static void cadre(GuiGraphicsExtractor g, int x, int y, int w, int h, int t, int c) {
		if (Relief.plan() == null) { Suivi.encadre(g, x, y, w, h, t, c); return; }
		Suivi.rect(g, x, y, t, h, c); Suivi.rect(g, x + w - t, y, t, h, c);
		trait(g, x, y, w, t, c); trait(g, x, y + h - t, w, t, c);
	}
	static void trait(GuiGraphicsExtractor g, int x, int y, int w, int t, int c) {
		if (Relief.plan() == null) { Suivi.rect(g, x, y, w, t, c); return; }
		int f = Math.max(2, Suivi.trait(2)), rien = c & 0xFFFFFF, m = y + t / 2;
		g.fillGradient(x, m - f, x + w, m, rien, c); g.fillGradient(x, m, x + w, m + f, c, rien);
	}
	/** Une fenêtre : ombre douce, nuit, bord haut à la couleur donnée, coins dorés. */
	static void fenetre(GuiGraphicsExtractor g, int x, int y, int w, int h, int teinte) { fenetre(g, x, y, w, h, teinte, true); }
	/** coins : faux quand un cadre l'entoure (Cadre). */
	static void fenetre(GuiGraphicsExtractor g, int x, int y, int w, int h, int teinte, boolean coins) {
		int un = Suivi.trait(1), b = Suivi.trait(2), rvb = teinte & 0xFFFFFF, c = p(16);
		for (int i = 1; i <= 5; i++) { int o = p(4) * i; Suivi.rect(g, x - o, y - o + p(4), w + 2 * o, h + 2 * o, 0x16000000); }
		Suivi.rect(g, x, y, w, h, NUIT);
		g.fillGradient(x, y, x + w, y + Math.min(h, p(150)), 0x26000000 | rvb, rvb);
		cadre(g, x, y, w, h, un, LISERE);
		if (!coins) return;
		trait(g, x, y, w, b, 0xD0000000 | rvb);
		for (int i = 0; i < 4; i++) { int cx = i % 2 == 0 ? x - un : x + w + un - c, cy = i < 2 ? y - un : y + h + un - b; trait(g, cx, cy, c, b, OR); Suivi.rect(g, i % 2 == 0 ? x - un : x + w + un - b, i < 2 ? y - un : y + h + un - c, b, c, OR); }
	}
	static void panneau(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord) { Suivi.rect(g, x, y, w, h, 0x8C0E1927); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	static void filet(GuiGraphicsExtractor g, int x, int y, int w) { Suivi.rect(g, x, y, w, Suivi.trait(1), FILET); }
	/** Le petit titre d'une partie, et son filet. */
	static void partie(GuiGraphicsExtractor g, String s, int x, int milieu, int w) {
		int l = texte(g, s, Suivi.GRAS, x, milieu, TITRE), a = x + l + p(12);
		if (a < x + w) g.fill(a, milieu + p(1), x + w, milieu + p(1) + Suivi.trait(1), 0x505B8FB8);
	}
	static void cellule(GuiGraphicsExtractor g, int x, int y, int c, int bord, boolean choisie) {
		g.fillGradient(x, y, x + c, y + c, choisie ? 0xFF3A2F18 : 0xFF0A131E, choisie ? 0xFF1B170E : 0xFF142030);
		cadre(g, x, y, c, c, choisie ? Suivi.trait(2) : Suivi.trait(1), choisie ? OR : bord);
	}
	static void nombre(GuiGraphicsExtractor g, int n, int x, int y, int c) {
		if (n < 2) return;
		int l = large(String.valueOf(n), Suivi.LETTRE), h = p(17), b = Suivi.trait(1);
		Suivi.rect(g, x + c - b - l - p(6), y + c - b - h, l + p(6), h, 0xC8060B12);
		droite(g, String.valueOf(n), Suivi.LETTRE, x + c - b - p(2), y + c - b - h / 2, CLAIR);
	}
	static void barre(GuiGraphicsExtractor g, int x, int y, int w, int h, double part, int c) {
		Suivi.rect(g, x, y, w, h, 0xFF050A11);
		int l = (int) Math.round((w - 2 * Suivi.trait(1)) * Math.clamp(part, 0, 1)), b = Suivi.trait(1);
		if (l > 0) g.fillGradient(x + b, y + b, x + b + l, y + h - b, c, Suivi.melange(c, 0xFF000000, .35));
		cadre(g, x, y, w, h, b, LISERE);
	}
	/** style : 0 bleu, 1 or, 2 éteint, 3 discret. */
	static void bouton(GuiGraphicsExtractor g, String mot, @Nullable String signe, int x, int y, int w, int h, int style, boolean dessus) {
		int[][] c = { { 0xFF1A3850, 0xFF0B1A28, BORD, CLAIR }, { 0xFF7D6229, 0xFF372A0C, OR, 0xFFFFF3D0 }, { 0xFF161E28, 0xFF0E141C, 0xFF2B3947, GRIS }, { 0x00000000, 0x00000000, LISERE, DOUX } };
		int[] k = c[style];
		g.fillGradient(x, y, x + w, y + h, dessus ? Suivi.melange(k[0], 0xFFFFFFFF, .14) : k[0], dessus ? Suivi.melange(k[1], 0xFFFFFFFF, .1) : k[1]);
		cadre(g, x, y, w, h, Suivi.trait(style == 3 ? 1 : 2), k[2]);
		int police = style == 1 ? Suivi.GRAS : Suivi.BUT, l = large(mot, police), s = signe == null ? 0 : p(18) + p(9), a = x + (w - l - s) / 2;
		if (signe != null) signe(g, signe, a + p(9), y + h / 2, 18, k[3]);
		texte(g, mot, police, a + s, y + h / 2, k[3]);
	}
	/** Une étiquette : signe et mot sur un fond de couleur. Donne le bord droit ; rend la largeur. */
	static int etiquette(GuiGraphicsExtractor g, String mot, String signe, int droite, int milieu, int c, boolean pleine) {
		int h = p(30), w = p(12) + p(18) + p(8) + large(mot, Suivi.FIN) + p(12), x = droite - w, y = milieu - h / 2;
		Suivi.rect(g, x, y, w, h, (pleine ? 0x48000000 : 0x20000000) | c & 0xFFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), pleine ? c : 0x80000000 | c & 0xFFFFFF);
		signe(g, signe, x + p(12) + p(9), milieu, 18, c);
		texte(g, mot, Suivi.FIN, x + p(38), milieu, pleine ? CLAIR : c);
		return w;
	}
}
