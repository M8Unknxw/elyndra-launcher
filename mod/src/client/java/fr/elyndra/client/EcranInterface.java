package fr.elyndra.client;

import static fr.elyndra.client.Interface.mot;

import com.mojang.blaze3d.platform.NativeImage;
import fr.elyndra.client.CarteFormes.Forme;
import fr.elyndra.client.Interface.Disposition;
import fr.elyndra.client.Interface.Module;
import fr.elyndra.client.Interface.Rect;
import fr.elyndra.client.Interface.Reglage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * « Mon interface » : on glisse un module, la molette change sa taille, l'œil le cache. Tout se voit tout de suite, sur le vrai écran du jeu, qui continue derrière.
 * « Tous les modules » ouvre la liste et la fiche de chacun ; « Disposition » change d'un coup, et garde celles du joueur ({@link Interface}).
 * Les mesures sont celles du croquis (1920 de large, taille d'interface 4), comme le suivi des quêtes ({@link Suivi#p}).
 */
public final class EcranInterface extends Screen {
	private record Zone(String nom, double x, double y, double l, double h, Runnable geste) { boolean dans(double a, double b) { return a >= x && a < x + l && b >= y && b < y + h; } }
	private record Etat(Map<String, Reglage> modules, String nom) {}
	private static final int OR = 0xFFFFE2A0, VIF = 0xFFFFD76A, PAROLE = 0xFFEEF3F8, DOUX = 0xFFCFDEEA, PALE = 0xFFA9BCCD, LIGNE = 0xFF24405A, VERT = 0xFFA5E08E, ETEINT = 0xFFA3B4C4, PAS = 30;
	private static final Identifier FENETRE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "interface_fenetre"), ICONES = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/interface/icones.png");
	private static CarteFormes.@Nullable Douce fenetre;

	private final List<Zone> zones = new ArrayList<>();                  // ce qui se clique, le dernier est au-dessus (pixels)
	private final List<Rect> fenetres = new ArrayList<>();
	private final List<Etat> avant = new ArrayList<>();
	private String choisi = "", fiche = "quetes", ouvert = "", saisie = "", dit = "", molette = "";
	private long quandMolette;
	private @Nullable String tire, curseur;                              // le module qu'on glisse ; le réglage dont on tire le curseur (« taille », « visible »)
	private double prisX, prisY, clicX, clicY, curseurX, curseurL;
	private boolean bouge;
	private double guideX = -1, guideY = -1, defile, defileMax;
	private double mx, my;
	private int e = 4;

	public EcranInterface() { super(Component.translatable("elyndra.interface.titre")); }

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) {}
	@Override protected void init() { Interface.actuels(); Interface.edite(true); Suivi.exemple(true); Groupe.exemple(true); }
	@Override public void removed() { Interface.edite(false); Suivi.exemple(false); Groupe.exemple(false); Interface.ecrire(); }

	// ------------------------------------------------------------------ le menu Échap

	private static final int[] menu = new int[4];
	static void preparer() {
		ScreenEvents.AFTER_INIT.register((mc, s, l, h) -> {
			if (!(s instanceof PauseScreen p) || !p.showsPauseMenu() || mc.player == null) return;
			ScreenEvents.afterBackground(s).register((x, g, a, b, dt) -> menu(g, x, a, b));
			ScreenMouseEvents.allowMouseClick(s).register((x, c) -> {
				if (c.button() != 0 || !dansMenu(c.x(), c.y())) return true;
				son();
				mc.execute(() -> mc.gui.setScreen(new EcranInterface()));
				return false;
			});
		});
	}
	private static boolean dansMenu(double x, double y) { return x >= menu[0] && x < menu[0] + menu[2] && y >= menu[1] && y < menu[1] + menu[3]; }
	/** Pour les essais : le milieu du bouton du menu Échap. */
	public static int[] boutonMenu() { return new int[] { menu[0] + menu[2] / 2, menu[1] + menu[3] / 2 }; }

	/** Un bouton doré sous ceux du menu (au-dessus s'il n'y a plus de place). */
	private static void menu(GuiGraphicsExtractor g, Screen s, int mx, int my) {
		int haut = s.height, bas = 0;
		for (var c : s.children()) if (c instanceof AbstractWidget w && w.visible && Math.abs(w.getX() + w.getWidth() / 2 - s.width / 2) < 110) { haut = Math.min(haut, w.getY()); bas = Math.max(bas, w.getY() + w.getHeight()); }
		menu[2] = 204; menu[3] = 20;
		menu[0] = s.width / 2 - 102;
		menu[1] = bas + 8 + 20 <= s.height - 2 ? bas + 8 : Math.max(2, haut - 28);
		Suivi.regler();
		int e = Polices.echelle();
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		plaque(g, menu[0] * e, menu[1] * e, 204 * e, 20 * e, true, dansMenu(mx, my), true);
		String t = mot("bouton");
		net(g, t, Suivi.NOM, menu[0] * e + (int) (204 * e - Suivi.large(t, Suivi.NOM)) / 2, Suivi.base((menu[1] + 10) * e, 0, 27), 0xFF2A1905);
		g.pose().popMatrix();
	}
	private static void son() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)); }

	// ------------------------------------------------------------------ outils de dessin (pixels)

	private static int p(double v) { return Suivi.p(v); }
	private static int large(String s, int f) { return (int) Math.ceil(Suivi.large(s, f)); }
	private static void ecrire(GuiGraphicsExtractor g, String s, int f, double x, double milieu, double t, int c) { Suivi.ecrire(g, Suivi.suite(s, f), (int) Math.round(x), Suivi.base(milieu, 0, t), c); }
	/** Sans ombre : pour l'encre sombre sur l'or. */
	private static void net(GuiGraphicsExtractor g, String s, int f, int x, int base, int c) {
		int e = Polices.echelle();
		g.pose().pushMatrix();
		g.pose().translate(x, base - 7 * e);
		g.pose().scale(e);
		g.text(Minecraft.getInstance().font, Suivi.suite(s, f), 0, 0, c, false);
		g.pose().popMatrix();
	}
	private static void plaque(GuiGraphicsExtractor g, int x, int y, int l, int h, boolean or, boolean dessus, boolean actif) {
		int b = Suivi.trait(2);
		Suivi.rect(g, x - b, y - b, l + 2 * b, h + 2 * b, or ? 0xFF1C0F03 : 0xFF04080D);
		if (or) {
			g.fillGradient(x, y, x + l, y + h / 2, dessus ? 0xFFFFF3CC : 0xFFFFE7A6, dessus ? 0xFFEDB958 : 0xFFD9A445);
			g.fillGradient(x, y + h / 2, x + l, y + h, dessus ? 0xFFEDB958 : 0xFFD9A445, dessus ? 0xFFC58A34 : 0xFFA86F22);
			Suivi.encadre(g, x, y, l, h, Suivi.trait(1.5), 0xFFFFF0C4);
		} else {
			g.fillGradient(x, y, x + l, y + h, !actif ? 0xFF14212D : dessus ? 0xFF2B5B84 : 0xFF1F4260, !actif ? 0xFF0B141C : dessus ? 0xFF13304A : 0xFF0C1D2C);
			Suivi.encadre(g, x, y, l, h, Suivi.trait(1.5), actif ? dessus ? 0xFF8CC4EE : 0xFF5B95C4 : 0xFF33485A);
		}
	}
	private boolean dessus(double x, double y, double l, double h) { return mx >= x && mx < x + l && my >= y && my < y + h; }

	/** Un bouton ; doux : un mot plus pâle devant. Rend sa largeur. */
	private int bouton(GuiGraphicsExtractor g, String nom, String doux, String s, int x, int y, boolean or, boolean actif, boolean fleche, Runnable r) {
		int m = p(18), h = p(46), ld = doux.isEmpty() ? 0 : large(doux, Suivi.BUT) + p(10), l = largeBouton(doux, s, or, fleche), f = or || !doux.isEmpty() ? Suivi.GRAS : Suivi.BUT;
		plaque(g, x, y, l, h, or, actif && dessus(x, y, l, h), actif);
		if (ld > 0) ecrire(g, doux, Suivi.BUT, x + m, y + h / 2.0, 23, 0xFFA9C4DB);
		if (or) net(g, s, f, x + m, Suivi.base(y + h / 2.0, 0, 23), 0xFF2A1905); else ecrire(g, s, f, x + m + ld, y + h / 2.0, 23, actif ? PAROLE : 0xFF7F909F);
		if (fleche) forme(g, "interface_fleche", 16, 12, z -> z.trait(2.5, 0xFFA9DCF5, 2, 3, 8, 9, 14, 3), x + l - m - p(7), y + h / 2.0);
		if (actif) zones.add(new Zone(nom, x, y, l, h, r));
		return l;
	}
	private static int largeBouton(String doux, String s, boolean or, boolean fleche) { return 2 * p(18) + (doux.isEmpty() ? 0 : large(doux, Suivi.BUT) + p(10)) + large(s, or || !doux.isEmpty() ? Suivi.GRAS : Suivi.BUT) + (fleche ? p(24) : 0); }

	private static void forme(GuiGraphicsExtractor g, String nom, double l, double h, java.util.function.Consumer<CarteFormes.Toile> d, double cx, double cy) {
		Forme f = CarteFormes.forme(nom, l, h, d);
		CarteFormes.poser(g, f, (int) Math.round(cx - f.l() / 2.0), (int) Math.round(cy - f.h() / 2.0));
	}
	/** Un œil, barré si le module est caché. */
	private static void oeil(GuiGraphicsExtractor g, boolean ouvert, boolean vif, double cx, double cy) {
		int c = ouvert ? vif ? 0xFFFFFFFF : OR : vif ? 0xFFDFE9F2 : 0xFF8FA3B5;
		forme(g, "interface_oeil" + (ouvert ? 1 : 0) + (vif ? 1 : 0), 30, 24, z -> {
			double[] h = new double[22], b = new double[22];
			for (int i = 0; i < 11; i++) { double t = i / 10.0, y = 15 * 2 * t * (1 - t); h[2 * i] = b[2 * i] = 4 + 22 * t; h[2 * i + 1] = 12 - y; b[2 * i + 1] = 12 + y; }
			z.trait(2.2, c, h).trait(2.2, c, b).disque(15, 12, 3.8, c);
			if (!ouvert) z.trait(4.5, 0xFF0A121B, 5, 21, 25, 3).trait(2.2, c, 5, 21, 25, 3);
		}, cx, cy);
	}
	private void boutonOeil(GuiGraphicsExtractor g, String cle, int x, int y, int l, int h) {
		boolean v = Interface.visible(cle), d = dessus(x, y, l, h);
		if (d) Suivi.rect(g, x, y, l, h, 0x1FFFFFFF);
		oeil(g, v, d, x + l / 2.0, y + h / 2.0);
		zones.add(new Zone("oeil." + cle, x, y, l, h, () -> { memoire(); Interface.changer(cle, Interface.reglage(cle).cache(v)); }));
	}

	private static void icone(GuiGraphicsExtractor g, int n, double cx, double cy, double k) {
		k = CarteDessin.facteur(k);
		int l = (int) Math.round(26 * k), h = (int) Math.round(27 * k);
		g.blit(RenderPipelines.GUI_TEXTURED, ICONES, (int) Math.round(cx - l / 2.0), (int) Math.round(cy - h / 2.0), 26F * n, 0F, l, h, 26, 27, 572, 27, 0xFFFFFFFF);
	}

	/** Le cadre sculpté, en neuf morceaux. */
	private void fenetre(GuiGraphicsExtractor g, int x, int y, int l, int h) {
		if (fenetre == null) {
			NativeImage im;
			try (InputStream f = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/interface/fenetre.png"))) { im = NativeImage.read(f); }
			catch (Exception x2) { ElyndraClient.LOG.warn("Cadre de fenêtre illisible : {}", x2.toString()); im = new NativeImage(240, 240, true); }
			fenetre = new CarteFormes.Douce("cadre de fenêtre", im);
			Minecraft.getInstance().getTextureManager().register(FENETRE, fenetre);
			fenetre.upload();
		}
		int c = p(30);
		Suivi.rect(g, x + p(7), y + p(7), l - p(14), h - p(14), 0xFF070C14);   // rien ne se lit au travers
		int[] xs = { x, x + c, x + l - c, x + l }, ys = { y, y + c, y + h - c, y + h }, t = { 0, 60, 180, 240 };
		for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++)
			g.blit(RenderPipelines.GUI_TEXTURED, FENETRE, xs[i], ys[j], (float) t[i], (float) t[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], t[i + 1] - t[i], t[j + 1] - t[j], 240, 240, 0xFFFFFFFF);
		fenetres.add(new Rect(x, y, l, h));
		zones.add(new Zone("", x, y, l, h, () -> {}));                     // on ne clique pas au travers
	}

	// ------------------------------------------------------------------ l'écran

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		Suivi.regler();
		e = Polices.echelle();
		mx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()) * e;
		my = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()) * e;
		zones.clear();
		fenetres.clear();
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		int l = width * e, h = height * e;
		Suivi.rect(g, 0, 0, l, h, 0x4004080D);
		Rect vise = null;
		String sous = tire != null ? tire : zoneFenetre() ? "" : module(mx / e, my / e);
		for (Module m : MODULES()) if (!m.plus() || Interface.visible(m.cle())) {
			Rect r = Interface.ecran(m.cle());
			boolean c = m.cle().equals(choisi);
			if (c) vise = r; else pointilles(g, r, m.cle().equals(sous) ? 0xFF9FD8FF : 0x739FD8FF, m.cle().equals(sous));
		}
		if (vise != null) {
			int b = Suivi.trait(2.5), q = p(3), x = px(vise.x()) - q, y = px(vise.y()) - q, w = px(vise.l()) + 2 * q, k = px(vise.h()) + 2 * q;
			Suivi.rect(g, x, y, w, k, 0x12FFD76A);
			for (int i = 1; i < 4; i++) Suivi.encadre(g, x - i * b, y - i * b, w + 2 * i * b, k + 2 * i * b, b, (56 >> i) << 24 | 0xFFD76A);
			Suivi.encadre(g, x, y, w, k, b, VIF);
		}
		if (guideX >= 0) Suivi.rect(g, Math.min(l - Suivi.trait(2), px(guideX)), 0, Suivi.trait(2), h, VIF);
		if (guideY >= 0) Suivi.rect(g, 0, Math.min(h - Suivi.trait(2), px(guideY)), l, Suivi.trait(2), VIF);
		if (tire == null || !bouge) {
			Rect b = barre(l, h);
			etiquettes(g, l, h, b);
			if (ouvert.equals("liste")) liste(g, l, h);
			else { dessinerBarre(g, b); if (ouvert.equals("dispos")) dispositions(g, l, h, b); else if (ouvert.equals("effets")) effets(g, l, h, b); }
		}
		g.pose().popMatrix();
	}
	private static List<Module> MODULES() { return List.copyOf(Interface.MODULES.values()); }
	private int px(double points) { return (int) Math.round(points * e); }
	private boolean zoneFenetre() { for (Rect r : dernieres) if (r.dans(mx, my)) return true; return false; }
	private List<Rect> dernieres = List.of();                            // les fenêtres de l'image d'avant : ce qui est dessous ne réagit pas

	private void pointilles(GuiGraphicsExtractor g, Rect r, int c, boolean vif) {
		int q = p(3), x = px(r.x()) - q, y = px(r.y()) - q, w = px(r.l()) + 2 * q, h = px(r.h()) + 2 * q, t = Suivi.trait(1.5), a = p(10), pas = p(17);
		if (vif) Suivi.rect(g, x, y, w, h, 0x127FD6FF);
		for (int i = 0; i < w; i += pas) { int k = Math.min(a, w - i); Suivi.rect(g, x + i, y, k, t, c); Suivi.rect(g, x + i, y + h - t, k, t, c); }
		for (int i = 0; i < h; i += pas) { int k = Math.min(a, h - i); Suivi.rect(g, x, y + i, t, k, c); Suivi.rect(g, x + w - t, y + i, t, k, c); }
	}

	/** Le nom de chaque module et son œil, là où ça gêne le moins. */
	private void etiquettes(GuiGraphicsExtractor g, int l, int h, Rect barre) {
		List<Rect> mis = new ArrayList<>(), tous = new ArrayList<>();
		List<Module> vus = MODULES().stream().filter(m -> !m.plus() || Interface.visible(m.cle())).toList();
		for (Module m : vus) { Rect r = Interface.ecran(m.cle()); tous.add(new Rect(r.x() * e, r.y() * e, r.l() * e, r.h() * e)); }
		mis.add(barre);
		for (int i = 0; i < vus.size(); i++) {
			Module m = vus.get(i);
			Rect r = tous.get(i);
			String nom = m.nom();
			int lo = p(44), w = large(nom, Suivi.FIN) + p(14) + lo, k = p(34), q = p(8);
			double[][] ou = { { r.x() + r.l() / 2 - w / 2.0, r.y() - k - q }, { r.x() + q, r.y() - k - q }, { r.x() + r.l() - w - q, r.y() - k - q }, { r.x() - w - q, r.y() + r.h() / 2 - k / 2.0 }, { r.x() - w - q, r.y() + q }, { r.x() + r.l() + q, r.y() + r.h() / 2 - k / 2.0 },
				{ r.x() + r.l() + q, r.y() + q }, { r.x() + r.l() / 2 - w / 2.0, r.y() + r.h() + q }, { r.x() + r.l() - w - q, r.y() + r.h() + q }, { r.x() + q, r.y() + r.h() + q }, { r.x() + r.l() / 2 - w / 2.0, r.y() + q }, { r.x() + q, r.y() + q }, { r.x() - w - q, r.y() + r.h() - k } };
			Rect mieux = null;
			double cout = Double.MAX_VALUE;
			for (int j = 0; j < ou.length; j++) {
				Rect t = new Rect(Math.clamp(ou[j][0], p(4), l - w - p(4)), Math.clamp(ou[j][1], p(4), h - k - p(4)), w, k);
				double c = j * .012 * w * k;
				for (Rect o : mis) c += 12 * o.commun(t);
				for (int n = 0; n < tous.size(); n++) c += (n == i ? 1.2 : 2) * tous.get(n).commun(t);
				if (c < cout) { cout = c; mieux = t; }
			}
			mis.add(new Rect(mieux.x() - p(4), mieux.y() - p(4), w + p(8), k + p(8)));
			int x = (int) mieux.x(), y = (int) mieux.y();
			boolean c = m.cle().equals(choisi), v = Interface.visible(m.cle());
			Suivi.rect(g, x, y, w, k, 0xE6070D15);
			Suivi.encadre(g, x, y, w, k, Suivi.trait(1.5), c ? VIF : 0xAA4D86B4);
			ecrire(g, nom, Suivi.FIN, x + p(12), y + k / 2.0, 21, v ? PAROLE : ETEINT);
			zones.add(new Zone("nom." + m.cle(), x, y, w - lo, k, () -> prendre(m.cle())));
			boutonOeil(g, m.cle(), x + w - lo, y, lo, k);
		}
	}

	private Rect barre(int l, int h) {
		int w = Math.min(p(1140), l - p(20)), k = p(132);
		return new Rect((l - w) / 2, (int) (h * .315), w, k);
	}

	private void dessinerBarre(GuiGraphicsExtractor g, Rect b) {
		int x = (int) b.x(), y = (int) b.y(), l = (int) b.l(), h = (int) b.h(), m = p(24), by = y + p(20), d = x + l - m;
		fenetre(g, x, y, l, h);
		String fin = mot("terminer"), an = mot("annuler"), tous = mot("tous"), dn = nomDispo(Interface.nom());
		d -= largeBouton("", fin, true, false);
		bouton(g, "terminer", "", fin, d, by, true, true, false, this::onClose);
		d -= p(12) + largeBouton("", an, false, false);
		bouton(g, "annuler", "", an, d, by, false, !avant.isEmpty(), false, this::annuler);
		d -= p(12) + largeBouton("", tous, false, false);
		bouton(g, "tous", "", tous, d, by, false, true, false, () -> { ouvert = "liste"; choisi = fiche; defile = 0; });
		d -= p(12) + largeBouton(mot("disposition"), dn, false, true);
		bouton(g, "dispos", mot("disposition"), dn, d, by, false, true, true, () -> { ouvert = ouvert.equals("dispos") ? "" : "dispos"; dit = ""; });
		d -= p(12) + largeBouton("", mot("effets"), false, true);
		bouton(g, "effets", "", mot("effets"), d, by, false, true, true, () -> { ouvert = ouvert.equals("effets") ? "" : "effets"; dit = ""; });
		String titre = mot("titre");
		if (x + m + large(titre, Suivi.TITRE) < d - p(8)) ecrire(g, titre, Suivi.TITRE, x + m, by + p(23), 25, OR);
		int ly = by + p(46) + p(14);
		Suivi.rect(g, x + m, ly, l - 2 * m, Suivi.trait(1), LIGNE);
		String[] aide = { mot("aide.glisse"), mot("aide.molette"), mot("aide.oeil") };
		int total = 2 * p(34);
		for (String s : aide) total += large(s, Suivi.FIN) + p(38);
		double ax = x + (l - total) / 2.0, cy = ly + (y + h - p(14) - ly) / 2.0;
		for (int i = 0; i < 3; i++) {
			int k = i;
			if (i == 2) oeil(g, true, false, ax + p(14), cy);
			else forme(g, "interface_aide" + i, 30, 30, z -> {
				if (k == 0) z.trait(2.2, VIF, 15, 3, 15, 27).trait(2.2, VIF, 3, 15, 27, 15).trait(2.2, VIF, 11.5, 6.5, 15, 3, 18.5, 6.5).trait(2.2, VIF, 11.5, 23.5, 15, 27, 18.5, 23.5).trait(2.2, VIF, 6.5, 11.5, 3, 15, 6.5, 18.5).trait(2.2, VIF, 23.5, 11.5, 27, 15, 23.5, 18.5);
				else z.trait(2.2, VIF, 8, 10, 9.5, 5.5, 15, 3, 20.5, 5.5, 22, 10, 22, 20, 20.5, 24.5, 15, 27, 9.5, 24.5, 8, 20, 8, 10).trait(3.4, VIF, 15, 8.5, 15, 13);
			}, ax + p(14), cy);
			ecrire(g, aide[i], Suivi.FIN, ax + p(38), cy, 21, DOUX);
			ax += large(aide[i], Suivi.FIN) + p(38) + p(34);
		}
		dernieres = List.copyOf(fenetres);
	}

	/** Un interrupteur, son bord droit en x. Éteint : on ne peut pas s'en servir pour l'instant. */
	private static void interrupteur(GuiGraphicsExtractor g, boolean oui, boolean actif, int x, int milieu) {
		int il = p(50), ih = p(26), ix = x - il, iy = milieu - ih / 2, q = p(20), bord = (ih - q) / 2;
		Suivi.rect(g, ix, iy, il, ih, !actif ? 0xFF1B2935 : oui ? 0xFFC9973A : 0xFF35506A);
		Suivi.encadre(g, ix, iy, il, ih, Suivi.trait(1.5), 0xFF04080D);
		Suivi.rect(g, oui ? ix + il - q - bord : ix + bord, iy + bord, q, q, actif ? 0xFFFFFFFF : 0xFF5D6F7F);
	}

	// les effets : lus une fois à l'ouverture de l'écran
	private boolean reduits = Reglages.oui("effets_reduits", false), secousses = Reglages.oui("secousses", true);
	/** Les sorts moins chargés, et la caméra qui tremble ou non. Le même choix vaut pour tous les sorts, à l'instant. */
	private void effets(GuiGraphicsExtractor g, int l, int h, Rect b) {
		String[] cles = { "reduits", "secousses" }, aides = { mot("effets.reduits.aide"), mot(reduits ? "effets.secousses.coupee" : "effets.secousses.aide") };
		int w = Math.min(p(680), l - p(20)), m = p(26), rang = p(96), k = p(62) + 2 * rang + p(20), x = (l - w) / 2, y = (int) Math.max(p(6), Math.min(b.y() + b.h() + p(4), h - k - p(6))), yy = y + p(62);
		fenetre(g, x, y, w, k);
		ecrire(g, mot("effets.titre"), Suivi.TITRE, x + m, y + p(38), 25, OR);
		for (int i = 0; i < 2; i++) {
			boolean actif = i == 0 || !reduits, oui = i == 0 ? reduits : secousses && !reduits;
			Suivi.rect(g, x + m, yy, w - 2 * m, Suivi.trait(1), LIGNE);
			if (actif && dessus(x + m, yy, w - 2 * m, rang)) Suivi.rect(g, x + m, yy, w - 2 * m, rang, 0x0FFFFFFF);
			ecrire(g, mot("effets." + cles[i]), Suivi.GRAS, x + m + p(8), yy + p(24), 23, actif ? PAROLE : ETEINT);
			int ty = yy + p(50);
			for (String s : Suivi.couper(aides[i], Suivi.FIN, w - 2 * m - p(90), 2)) { ecrire(g, s, Suivi.FIN, x + m + p(8), ty, 21, PALE); ty += p(24); }
			interrupteur(g, oui, actif, x + w - m - p(8), yy + rang / 2);
			if (actif) { boolean un = i == 0; zones.add(new Zone("effets." + cles[i], x + m, yy, w - 2 * m, rang, () -> { if (un) reduits = !reduits; else secousses = !secousses; Reglages.ecrire("effets_reduits", reduits, "secousses", secousses); })); }
			yy += rang;
		}
		dernieres = List.copyOf(fenetres);
	}

	static String nomDispo(String n) { return n.isEmpty() ? mot("pas_enregistree") : n.equals(Interface.ELYNDRA) ? "Elyndra" : n.equals(Interface.DISCRETE) ? mot("discrete") : n; }

	private void dispositions(GuiGraphicsExtractor g, int l, int h, Rect b) {
		List<Disposition> mien = Interface.miennes();
		int w = Math.min(p(600), l - p(20)), rang = p(54), k = p(62) + rang * (2 + mien.size()) + p(170), x = (l - w) / 2, y = (int) Math.max(p(6), Math.min(b.y() + b.h() + p(4), h - k - p(6))), m = p(26), yy = y + p(20);
		fenetre(g, x, y, w, k);
		ecrire(g, mot("dispos"), Suivi.TITRE, x + m, yy + p(18), 25, OR);
		yy += p(42);
		for (int i = 0; i < 2 + mien.size(); i++) {
			String n = i == 0 ? Interface.ELYNDRA : i == 1 ? Interface.DISCRETE : mien.get(i - 2).nom(), affiche = nomDispo(n);
			boolean moi = i > 1, sur = n.equals(Interface.nom()), d = dessus(x + m, yy, w - 2 * m, rang);
			if (sur) { Suivi.rect(g, x + m, yy, w - 2 * m, rang, 0x9924557E); Suivi.rect(g, x + m, yy, Suivi.trait(3), rang, VIF); }
			if (d) Suivi.rect(g, x + m, yy, w - 2 * m, rang, 0x0FFFFFFF);
			Suivi.rect(g, x + m, yy + rang - Suivi.trait(1), w - 2 * m, Suivi.trait(1), 0xFF1C3044);
			ecrire(g, affiche, Suivi.GRAS, x + m + p(14), yy + rang / 2.0, 23, PAROLE);
			ecrire(g, mot(i == 0 ? "dispo.elyndra" : i == 1 ? "dispo.discrete" : "dispo.moi"), Suivi.FIN, x + m + p(26) + large(affiche, Suivi.GRAS), yy + rang / 2.0, 21, PALE);
			Map<String, Reglage> r = i == 0 ? Interface.depart() : i == 1 ? Interface.discrete() : mien.get(i - 2).modules();
			zones.add(new Zone("dispo." + i, x + m, yy, w - 2 * m, rang, () -> { memoire(); Interface.mettre(n, r); choisi = ""; dit = ""; }));
			if (moi) {
				int bx = x + w - m - p(48);
				boolean s = dessus(bx, yy, p(44), rang);
				int c = s ? 0xFFFF9C86 : 0xFF8FA3B5;
				forme(g, "interface_corbeille" + (s ? 1 : 0), 24, 26, z -> z.trait(2, c, 4, 7, 20, 7).trait(2, c, 9, 7, 9, 4, 15, 4, 15, 7).trait(2, c, 6, 7, 7, 22, 17, 22, 18, 7).trait(2, c, 10, 11, 10, 18).trait(2, c, 14, 11, 14, 18), bx + p(22), yy + rang / 2.0);
				int j = i - 2;
				zones.add(new Zone("oter." + i, bx, yy, p(44), rang, () -> { Interface.miennes().remove(j); if (sur) Interface.mettre("", Interface.actuels()); dit = mot("supprimee", n); Interface.ecrire(); }));
			}
			yy += rang;
		}
		yy += p(16);
		Suivi.rect(g, x + m, yy, w - 2 * m, Suivi.trait(1), LIGNE);
		ecrire(g, mot("garder"), Suivi.BUT, x + m, yy + p(24), 23, PAROLE);
		yy += p(44);
		String ok = mot("enregistrer");
		int lb = largeBouton("", ok, true, false), lc = w - 2 * m - lb - p(12);
		Suivi.rect(g, x + m, yy, lc, p(46), 0xFF04090F);
		Suivi.encadre(g, x + m, yy, lc, p(46), Suivi.trait(1.5), 0xFF5B95C4);
		if (saisie.isEmpty()) ecrire(g, mot("nom"), Suivi.BUT, x + m + p(18), yy + p(23), 23, 0xFF7F909F); else ecrire(g, saisie, Suivi.BUT, x + m + p(14), yy + p(23), 23, PAROLE);
		if (System.currentTimeMillis() / 500 % 2 == 0) Suivi.rect(g, x + m + p(14) + large(saisie, Suivi.BUT) + p(2), yy + p(11), Suivi.trait(2), p(24), VIF);
		bouton(g, "enregistrer", "", ok, x + w - m - lb, yy, true, true, false, this::garder);
		if (!dit.isEmpty()) ecrire(g, dit, Suivi.FIN, x + m, yy + p(66), 21, VERT);
		dernieres = List.copyOf(fenetres);
	}

	private void garder() {
		String n = Interface.nomPropre(saisie);
		List<Disposition> l = Interface.miennes();
		for (int i = l.size() + 1; n.isEmpty(); i++) { String q = mot("mienne", i); if (l.stream().noneMatch(d -> d.nom().equalsIgnoreCase(q))) n = q; }
		String q = n;
		if (q.equalsIgnoreCase("Elyndra") || q.equalsIgnoreCase(mot("discrete"))) { dit = mot("pris"); return; }
		boolean la = l.stream().anyMatch(d -> d.nom().equalsIgnoreCase(q));
		if (!la && l.size() >= Interface.MIENNES) { dit = mot("plein"); return; }
		Disposition d = new Disposition(q, new LinkedHashMap<>(Interface.actuels()));
		if (la) l.replaceAll(o -> o.nom().equalsIgnoreCase(q) ? d : o); else l.add(d);
		Interface.mettre(q, Interface.actuels());
		saisie = "";
		dit = mot("gardee", q);
		Interface.ecrire();
	}

	private void liste(GuiGraphicsExtractor g, int l, int h) {
		int w = Math.min(p(1120), l - p(20)), k = Math.min(p(640), h - p(20)), x = (l - w) / 2, y = (int) Math.clamp(h * .5 - k / 2.0 + h * .03, p(10), h - k - p(10)), m = p(26), lg = Math.min(p(440), (w - 2 * m) * 2 / 5), haut = y + p(62), bas = y + k - p(22);
		fenetre(g, x, y, w, k);
		ecrire(g, mot("tous"), Suivi.TITRE, x + m, y + p(38), 25, OR);
		// la liste, à gauche
		int rang = p(54), titre = p(38);
		g.pose().pushMatrix();
		g.enableScissor(0, haut, l, bas);
		double yy = haut - defile;
		int rayon = -1;
		for (Module o : MODULES()) {
			if (o.rayon() != rayon) { rayon = o.rayon(); ecrire(g, mot("rayon" + rayon), Suivi.FIN, x + m + p(4), yy + titre / 2.0 + p(2), 21, 0xFF8FC7EF); yy += titre; }
			int ry = (int) Math.round(yy), lr = lg - p(14);
			if (yy + rang > haut && yy < bas) {
				boolean sur = o.cle().equals(fiche), v = Interface.visible(o.cle()), d = my >= haut && my < bas && dessus(x + m, ry, lr, rang);
				if (sur) { Suivi.fond(g, x + m, ry, lr, rang, 1, 0x7724557E); Suivi.rect(g, x + m, ry, Suivi.trait(3), rang, VIF); }
				if (d) Suivi.rect(g, x + m, ry, lr, rang, 0x0FFFFFFF);
				Suivi.rect(g, x + m, ry + rang - Suivi.trait(1), lr, Suivi.trait(1), 0xFF1C3044);
				icone(g, o.embleme(), x + m + p(32), ry + rang / 2.0, 1.5);
				ecrire(g, o.nom(), Suivi.BUT, x + m + p(66), ry + rang / 2.0, 23, v ? PAROLE : ETEINT);
				if (ry >= haut - rang / 2 && ry + rang / 2 <= bas) {
					zones.add(new Zone("module." + o.cle(), x + m, Math.max(haut, ry), lr, Math.min(bas, ry + rang) - Math.max(haut, ry), () -> fiche = choisi = o.cle()));
					boutonOeil(g, o.cle(), x + m + lr - p(48), ry + p(9), p(44), p(36));
				}
			}
			yy += rang;
		}
		g.disableScissor();
		g.pose().popMatrix();
		defileMax = Math.max(0, yy + defile - bas);
		defile = Math.clamp(defile, 0, defileMax);
		if (defileMax > 0) {
			int bx = x + m + lg - p(8), hb = bas - haut, hc = (int) (hb * hb / (hb + defileMax));
			Suivi.rect(g, bx, haut, p(6), hb, 0xFF0A1420);
			Suivi.rect(g, bx, haut + (int) ((hb - hc) * defile / defileMax), p(6), hc, 0xFFB98A44);
		}
		// la fiche, à droite
		Module o = Interface.MODULES.get(fiche);
		Reglage r = Interface.reglage(fiche);
		int fx = x + m + lg + p(20), d = x + w - m, fl = d - fx - p(20);
		Suivi.rect(g, fx, y + p(24), Suivi.trait(1), k - p(48), LIGNE);
		fx += p(20);
		icone(g, o.embleme(), fx + p(39), y + p(66), 3);
		boolean v = !r.cache();
		ecrire(g, o.nom(), Suivi.NOM, fx + p(98), y + p(52), 27, PAROLE);
		ecrire(g, mot(v ? "visible" : "cache"), Suivi.FIN, fx + p(98), y + p(84), 21, v ? VERT : PALE);
		int fy = y + p(122);
		for (String s : Suivi.couper(o.texte(), Suivi.BUT, fl, 3)) { ecrire(g, s, Suivi.BUT, fx, fy + p(14), 23, DOUX); fy += p(28); }
		fy = Math.max(fy, y + p(122) + p(56)) + p(10);
		Suivi.rect(g, fx, fy, fl, Suivi.trait(1), LIGNE);
		fy += p(8);
		fy = reglette(g, "taille", mot("taille"), r.taille(), 50, 160, fx, fy, fl);
		fy = reglette(g, "visible", mot("visibilite"), r.visible(), 30, 100, fx, fy, fl) + p(8);
		Suivi.rect(g, fx, fy, fl, Suivi.trait(1), LIGNE);
		for (int i = 0; i < o.options().length; i++) {
			int hr = p(46), n = i;
			boolean oui = r.options().get(i), s = dessus(fx, fy, fl, hr);
			if (s) Suivi.rect(g, fx, fy, fl, hr, 0x0FFFFFFF);
			ecrire(g, mot("option." + o.cle() + "." + o.options()[i]), Suivi.BUT, fx + p(4), fy + hr / 2.0, 23, PAROLE);
			interrupteur(g, oui, true, fx + fl - p(4), fy + hr / 2);
			Suivi.rect(g, fx, fy + hr - Suivi.trait(1), fl, Suivi.trait(1), 0xFF1C3044);
			zones.add(new Zone("option." + i, fx, fy, fl, hr, () -> { memoire(); Interface.changer(fiche, Interface.reglage(fiche).option(n, !oui)); }));
			fy += hr;
		}
		int by = y + k - p(26) - p(46);
		bouton(g, "origine", "", mot("origine"), fx, by, false, !r.equals(Interface.neuf(o)), false, () -> { memoire(); Interface.changer(fiche, Interface.neuf(Interface.MODULES.get(fiche))); });
		String f = mot("fermer");
		bouton(g, "fermer", "", f, fx + fl - largeBouton("", f, true, false), by, true, true, false, () -> { ouvert = ""; choisi = ""; });
		dernieres = List.copyOf(fenetres);
	}

	/** Un réglage qui se tire : losange doré sur une rainure. Rend le bas. */
	private int reglette(GuiGraphicsExtractor g, String quoi, String nom, int v, int a, int b, int x, int y, int l) {
		int h = p(40), gx = x + p(124), gl = l - p(124) - p(84), cy = y + h / 2, th = p(8), o = Suivi.trait(1.5);
		ecrire(g, nom, Suivi.BUT, x, cy, 23, PAROLE);
		Suivi.rect(g, gx - o, cy - th / 2 - o, gl + 2 * o, th + 2 * o, 0xFFA0783C);
		Suivi.rect(g, gx, cy - th / 2, gl, th, 0xFF04090F);
		double q = (v - a) / (double) (b - a);
		g.fillGradient(gx, cy - th / 2, gx + (int) (gl * q), cy - th / 2 + th, 0xFFD9A445, 0xFF8A5A1C);
		forme(g, "interface_curseur", 32, 32, z -> z.plein(0xFF1C0F03, 16, 1, 31, 16, 16, 31, 1, 16).plein(0xFFB67C2C, 16, 4, 28, 16, 16, 28, 4, 16).plein(0xFFFFE9AD, 16, 4, 28, 16, 16, 18, 4, 16), gx + gl * q, cy);
		String s = mot("pourcent", v);
		ecrire(g, s, Suivi.GRAS, x + l - large(s, Suivi.GRAS), cy, 23, PAROLE);
		zones.add(new Zone(quoi, gx - p(16), y, gl + p(32), h, () -> { memoire(); curseur = quoi; curseurX = gx; curseurL = gl; tirer(); }));
		return y + h;
	}
	private void tirer() {
		double q = Math.clamp((mx - curseurX) / curseurL, 0, 1);
		Reglage r = Interface.reglage(fiche);
		if ("taille".equals(curseur)) Interface.changer(fiche, Interface.agrandi(fiche, r, (int) Math.round((50 + 110 * q) / 5) * 5));
		else Interface.changer(fiche, r.visible((int) Math.round((30 + 70 * q) / 5) * 5));
	}

	// ------------------------------------------------------------------ gestes

	/** Garde l'état d'avant, pour « Annuler ». */
	private void memoire() {
		avant.add(new Etat(new LinkedHashMap<>(Interface.actuels()), Interface.nom()));
		if (avant.size() > PAS) avant.remove(0);
		molette = "";
		dit = "";
	}
	private void annuler() {
		if (avant.isEmpty()) return;
		Etat a = avant.remove(avant.size() - 1);
		Interface.mettre(a.nom(), a.modules());
		molette = "";
	}

	/** Le module sous la souris ; le plus petit, s'ils se chevauchent. */
	private static String module(double x, double y) {
		String mieux = "";
		double t = Double.MAX_VALUE;
		for (Module m : MODULES()) if (!m.plus() || Interface.visible(m.cle())) { Rect r = Interface.ecran(m.cle()); if (r.dans(x, y) && r.l() * r.h() < t) { t = r.l() * r.h(); mieux = m.cle(); } }
		return mieux;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean deux) {
		if (ev.button() != 0) return true;
		mx = ev.x() * e; my = ev.y() * e;
		for (int i = zones.size() - 1; i >= 0; i--) if (zones.get(i).dans(mx, my)) {
			if (!zones.get(i).nom().isEmpty()) son();
			zones.get(i).geste().run();
			return true;
		}
		if (ouvert.equals("dispos") || ouvert.equals("effets")) ouvert = "";
		choisi = module(ev.x(), ev.y());
		if (!choisi.isEmpty()) prendre(choisi);
		return true;
	}
	/** Le module suit la souris jusqu'à ce qu'on lâche. */
	private void prendre(String cle) {
		choisi = fiche = tire = cle;
		bouge = false;
		Rect r = Interface.ecran(cle);
		clicX = mx / e; clicY = my / e;
		prisX = clicX - r.x(); prisY = clicY - r.y();
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent ev, double dx, double dy) {
		mx = ev.x() * e; my = ev.y() * e;
		if (curseur != null) { tirer(); return true; }
		if (tire == null) return true;
		if (!bouge && Math.hypot(ev.x() - clicX, ev.y() - clicY) < 1) return true;
		if (!bouge) { memoire(); bouge = true; }
		Rect r = Interface.ecran(tire);
		double x = ev.x() - prisX, y = ev.y() - prisY;
		guideX = guideY = -1;
		if ((ev.modifiers() & GLFW.GLFW_MOD_SHIFT) == 0) {
			List<Double> lx = new ArrayList<>(List.of(0.0, width / 2.0, (double) width)), ly = new ArrayList<>(List.of(0.0, height / 2.0, (double) height));
			for (Module m : MODULES()) if (!m.cle().equals(tire) && Interface.visible(m.cle())) {
				Rect o = Interface.ecran(m.cle());
				lx.add(o.x()); lx.add(o.x() + o.l()); lx.add(o.cx());
				ly.add(o.y()); ly.add(o.y() + o.h()); ly.add(o.cy());
			}
			double[] ax = aimant(x, r.l(), lx), ay = aimant(y, r.h(), ly);
			x = ax[0]; guideX = ax[1]; y = ay[0]; guideY = ay[1];
		}
		Interface.changer(tire, Interface.deplace(tire, Interface.reglage(tire), x, y));
		return true;
	}
	/** Colle le bord ou le milieu à la ligne la plus proche. Rend la place, et la ligne (ou -1). */
	private double[] aimant(double v, double t, List<Double> lignes) {
		double b = p(11) / (double) e, r = v, c = -1;
		for (double a : lignes) for (double d : new double[] { 0, t / 2, t }) if (Math.abs(v + d - a) < b - 1e-6) { b = Math.abs(v + d - a); r = a - d; c = a; }
		return new double[] { r, c };
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent ev) {
		if (tire != null && bouge || curseur != null) Interface.ecrire();
		tire = curseur = null;
		bouge = false;
		guideX = guideY = -1;
		return true;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		mx = x * e; my = y * e;
		if (ouvert.equals("liste") && zoneFenetre()) { defile = Math.clamp(defile - dy * p(54), 0, defileMax); return true; }
		if (tire != null || dy == 0 || zoneFenetre()) return true;
		String m = module(x, y);
		if (m.isEmpty()) return true;
		Reglage r = Interface.reglage(m), n = Interface.agrandi(m, r, r.taille() + (dy > 0 ? 5 : -5));
		choisi = fiche = m;
		if (n.equals(r)) return true;
		long t = System.currentTimeMillis();
		if (!molette.equals(m) || t - quandMolette > 900) memoire();       // plusieurs crans d'affilée : un seul pas pour « Annuler »
		molette = m;
		quandMolette = t;
		Interface.changer(m, n);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent c) {
		if (!ouvert.equals("dispos") || !c.isAllowedChatCharacter() || saisie.length() + c.codepointAsString().length() > Interface.NOM_MAX) return true;
		saisie += c.codepointAsString();
		dit = "";
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent k) {
		if (k.key() == GLFW.GLFW_KEY_ESCAPE) { if (ouvert.isEmpty()) onClose(); else { ouvert = ""; choisi = ""; } return true; }
		if ((k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && k.key() == GLFW.GLFW_KEY_Z || (k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 && k.key() == GLFW.GLFW_KEY_W) { annuler(); return true; }   // selon le clavier, la touche Z est au même endroit que W
		if (ouvert.equals("dispos")) {
			if (k.key() == GLFW.GLFW_KEY_BACKSPACE && !saisie.isEmpty()) saisie = saisie.substring(0, saisie.offsetByCodePoints(saisie.length(), -1));
			if (k.key() == GLFW.GLFW_KEY_ENTER || k.key() == GLFW.GLFW_KEY_KP_ENTER) garder();
			return true;
		}
		double x = k.key() == GLFW.GLFW_KEY_LEFT ? -1 : k.key() == GLFW.GLFW_KEY_RIGHT ? 1 : 0, y = k.key() == GLFW.GLFW_KEY_UP ? -1 : k.key() == GLFW.GLFW_KEY_DOWN ? 1 : 0;
		if (choisi.isEmpty() || x == 0 && y == 0) return true;
		Rect r = Interface.ecran(choisi);
		String cle = choisi, m = "fleche " + cle;
		long t = System.currentTimeMillis();
		if (!molette.equals(m) || t - quandMolette > 900) memoire();
		molette = m;
		quandMolette = t;
		double pas = (k.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0 ? 1.0 / e : 2;
		Interface.changer(cle, Interface.deplace(cle, Interface.reglage(cle), r.x() + x * pas, r.y() + y * pas));
		return true;
	}

	@Override public void onClose() { minecraft.gui.setScreen(null); }

	/** Pour les essais : le milieu d'une zone, en pixels. */
	public double @Nullable [] zone(String nom) { for (int i = zones.size() - 1; i >= 0; i--) if (zones.get(i).nom().equals(nom)) { Zone z = zones.get(i); return new double[] { z.x() + z.l() / 2, z.y() + z.h() / 2 }; } return null; }
	public String etat() { return ouvert + "|" + choisi + "|" + saisie + "|" + dit + "|" + avant.size() + "|" + Interface.nom(); }
}
