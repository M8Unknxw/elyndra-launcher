package fr.elyndra.client;

import static fr.elyndra.client.CarteDessin.*;

import fr.elyndra.client.CarteDonnees.Genre;
import fr.elyndra.client.CarteDonnees.Monde;
import fr.elyndra.client.CarteDonnees.Point;
import fr.elyndra.client.CarteFormes.Forme;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La grande carte (touche M) : la liste à gauche, le terrain au milieu, le lieu choisi à droite. Parchemin au départ, un bouton pour les vraies couleurs.
 * On tire la carte à la souris, la molette zoome là où l'on pointe, un clic droit pose un repère que personne d'autre ne voit.
 * Sur un écran étroit, le lieu choisi prend la place de la liste.
 */
public final class CarteEcran extends Screen {
	/** Le papier là où personne n'est encore passé. */
	static final int VIERGE = 0xFFB59563;
	private static final int NUIT_VIDE = 0xFF120D20, VIEUX = 0xFFB08A45;
	private static final double PRES = 6, LARGE = .3, ECHOPPES = 1.5;       // pixels du croquis par bloc : au plus près, au plus loin, et à partir d'où les échoppes se montrent
	private static final Genre[] ORDRE = { Genre.QUETE, Genre.LIEU, Genre.DONJON, Genre.VILLE, Genre.VELIKA, Genre.GROUPE, Genre.REPERE };

	private record Zone(int x, int y, int l, int h, String nom, Runnable action) {
		boolean dans(double a, double b) { return a >= x && a < x + l && b >= y && b < y + h; }
	}

	// gardé quand on referme la carte
	private static final Set<Genre> caches = EnumSet.noneOf(Genre.class), plies = EnumSet.of(Genre.VELIKA);
	private static boolean lu, parchemin = true;
	private static String choisi = "";
	private static double echCible = 1;

	private final List<Zone> zones = new ArrayList<>();
	private String monde = "", cherche = "";
	private int champ;                                                     // ce qui s'écrit : 1 la recherche, 2 le nom du repère
	private String nomEcrit = "";
	private double cx, cz, cxCible, czCible, ech = 1;                       // le bloc au milieu de la vue, et l'échelle (pixels du croquis par bloc)
	private double ancreX, ancreY;                                         // la molette zoome autour de ce point de la vue (pixels depuis son milieu)
	private boolean tire, tireBarre, enFiche;
	private double prisMx, prisMy, prisX, prisZ;
	private long image;
	private double defil, defilMax, defilF, defilFMax;
	private int vx, vy, vl, vh, lx, ly, ll, lh;                              // la vue et la liste, en points d'interface
	private int mx, my;
	private int railHaut, railBas, railPoignee, railX;

	/** Ouverte sur cet endroit (une quête, dans le profil). */
	static void montrer(String cle) {
		Minecraft mc = Minecraft.getInstance();
		Point p = CarteDonnees.trouver(cle);
		if (p == null || !p.place()) return;
		CarteEcran e = new CarteEcran();
		mc.gui.setScreen(e);
		e.choisir(p, true);
	}

	public CarteEcran() { super(Component.translatable("elyndra.carte.titre")); }

	// ---- pour les essais
	public static String choisi() { return choisi; }
	public static boolean parchemin() { return parchemin; }
	public double echelle() { return ech; }
	public double[] centre() { return new double[] { cx, cz }; }
	public int @Nullable [] zone(String nom) { for (Zone z : zones) if (z.nom.equals(nom)) return new int[] { z.x + z.l / 2, z.y + z.h / 2 }; return null; }
	public int[] vue() { return new int[] { vx + vl / 2, vy + vh / 2 }; }

	@Override protected void init() {
		Polices.regler();
		if (!lu) { lu = true; parchemin = Reglages.oui("carte_parchemin", true); echCible = Math.clamp(Reglages.nombre("carte_echelle", 100) / 100.0, LARGE, PRES); }
		if (monde.isEmpty()) {
			monde = CarteDonnees.monde();
			if (monde.isEmpty() && !CarteDonnees.mondes().isEmpty()) monde = CarteDonnees.mondes().getFirst().cle();
			ech = echCible;
			moi();
			cx = cxCible;
			cz = czCible;
		}
	}

	@Override public boolean isPauseScreen() { return false; }
	@Override public void removed() { Reglages.ecrire("carte_echelle", (int) Math.round(echCible * 100)); }
	@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) { g.fill(0, 0, width, height, 0xA0060C14); }

	private boolean ici() { return !CarteDonnees.monde().isEmpty() && CarteDonnees.monde().equals(monde); }
	/** Va là où est le joueur, ou au milieu de ce qu'on connaît de l'autre monde. */
	private void moi() {
		if (minecraft.player != null && ici()) { cxCible = minecraft.player.getX(); czCible = minecraft.player.getZ(); return; }
		double x = 0, z = 0;
		int n = 0;
		for (Point p : CarteDonnees.lieux()) if (p.monde().equals(monde)) { x += p.x(); z += p.z(); n++; }
		cxCible = n == 0 ? 0 : x / n;
		czCible = n == 0 ? 0 : z / n;
	}

	private double niveau() { return ech * CarteFormes.k(); }                  // pixels de l'écran par bloc
	private double px(double x) { return (x - cx) * niveau() + (vx + vl / 2.0) * Polices.echelle(); }
	private double py(double z) { return (z - cz) * niveau() + (vy + vh / 2.0) * Polices.echelle(); }

	// ------------------------------------------------------------------ gestes

	private static boolean vu(Genre g) { return !caches.contains(g); }

	private void choisir(Point p, boolean aller) {
		choisi = p.cle();
		champ = 0;
		enFiche = true;
		defilF = 0;
		caches.remove(p.genre());
		if (!aller || !p.place()) return;
		if (!p.monde().equals(".") && !p.monde().equals(monde)) { monde = p.monde(); cx = p.x(); cz = p.z(); }
		cxCible = p.x();
		czCible = p.z();
	}

	private void zoomer(double k, double ax, double ay) {
		echCible = Math.clamp(echCible * k, LARGE, PRES);
		ancreX = ax;
		ancreY = ay;
	}

	private void bruit() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1F)); }

	@Override public boolean mouseClicked(MouseButtonEvent e, boolean deux) {
		double x = e.x(), y = e.y();
		if (champ == 2) valider();
		champ = 0;
		if (e.button() == 0 && defilMax > 0 && x >= railX - 2 && x < railX + 6 && y >= railHaut && y < railBas) { tireBarre = true; tirerBarre(y); return true; }
		for (int i = zones.size() - 1; i >= 0; i--) {
			Zone z = zones.get(i);
			if (!z.dans(x, y)) continue;
			if (e.button() == 0) { bruit(); z.action.run(); }
			return true;
		}
		if (!dessus(x, y, vx, vy, vl, vh)) return true;
		if (e.button() == 0) { prendre(x, y); tire = true; }
		else if (e.button() == 1) {
			int s = Polices.echelle();
			Point p = CarteDonnees.poserRepere(monde, cx + (x - vx - vl / 2.0) * s / niveau(), cz + (y - vy - vh / 2.0) * s / niveau(), tr("repere", CarteDonnees.reperes().size() + 1));
			if (p != null) { bruit(); choisir(p, false); nomEcrit = ""; champ = 2; }
		}
		return true;
	}

	@Override public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (tireBarre) { tirerBarre(e.y()); return true; }
		if (!tire) return false;
		int s = Polices.echelle();
		cx = cxCible = Math.clamp(prisX - (e.x() - prisMx) * s / niveau(), -30_000_000, 30_000_000);
		cz = czCible = Math.clamp(prisZ - (e.y() - prisMy) * s / niveau(), -30_000_000, 30_000_000);
		return true;
	}

	/** L'endroit tenu reste sous la souris, quels que soient les mouvements perdus en route. */
	private void prendre(double x, double y) { prisMx = x; prisMy = y; prisX = cx; prisZ = cz; }

	@Override public boolean mouseReleased(MouseButtonEvent e) { tire = tireBarre = false; return true; }

	private void tirerBarre(double y) { defil = Math.clamp((y - railHaut - railPoignee / 2.0) / Math.max(1, railBas - railHaut - railPoignee), 0, 1) * defilMax; }

	@Override public boolean mouseScrolled(double x, double y, double h, double v) {
		if (dessus(x, y, vx, vy, vl, vh)) { int s = Polices.echelle(); zoomer(Math.pow(1.22, Math.clamp(v, -6, 6)), (x - vx - vl / 2.0) * s, (y - vy - vh / 2.0) * s); }
		else if (dessus(x, y, lx, ly, ll, lh)) defil = Math.clamp(defil - v * 28, 0, defilMax);
		else defilF = Math.clamp(defilF - v * 14, 0, defilFMax);
		return true;
	}

	@Override public boolean keyPressed(KeyEvent k) {
		if (champ != 0) {
			String s = champ == 1 ? cherche : nomEcrit;
			switch (k.key()) {
				case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> { if (champ == 2) valider(); champ = 0; }
				case GLFW.GLFW_KEY_BACKSPACE -> { if (!s.isEmpty()) ecrit((k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : s.substring(0, s.offsetByCodePoints(s.length(), -1))); }
				default -> { }
			}
			return true;
		}
		if (Minicarte.toucheCarte(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}

	@Override public boolean charTyped(CharacterEvent c) {
		if (champ == 0 || !c.isAllowedChatCharacter()) return false;
		String s = champ == 1 ? cherche : nomEcrit;
		if (s.length() < CarteDonnees.NOM_MAX) ecrit(s + c.codepointAsString());
		return true;
	}

	private void ecrit(String s) { if (champ == 1) { cherche = s; defil = 0; } else nomEcrit = s; }
	private void valider() {
		Point p = CarteDonnees.trouver(choisi);
		if (p != null && p.genre() == Genre.REPERE && !nomEcrit.isBlank()) CarteDonnees.renommer(p, nomEcrit.strip());
	}

	// ------------------------------------------------------------------ dessin

	@Override public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		super.extractRenderState(g, sx, sy, d);
		Polices.regler();
		CarteTerrain.tour();
		mx = sx;
		my = sy;
		zones.clear();
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.1, (t - image) / 1e9);
		image = t;
		avancer(dt);

		int l = Math.min(width - 28, 620), h = Math.min(height - 24, 390), x = (width - l) / 2, y = (height - h) / 2 + 2;
		Habillage.cadre(g, x, y, l, h);
		plaque(g, x + 3, y + 3, l - 6, 17, BANDE1, BANDE2, false);
		String titre = tr("titre");
		ecrire(g, titre, Polices.RUBRIQUE, x + (l - large(titre, Polices.RUBRIQUE)) / 2, y + 7, 0xFFFFFFFF);
		bouton(g, "fermer", x + l - 18, y + 5, 13, 13, this::onClose);
		for (int i = 0; i < 7; i++) { g.fill(x + l - 15 + i, y + 8 + i, x + l - 14 + i, y + 9 + i, 0xFFFFFFFF); g.fill(x + l - 9 - i, y + 8 + i, x + l - 8 - i, y + 9 + i, 0xFFFFFFFF); }
		onglets(g, x, y + 20, l);

		int haut = y + 37, bas = y + h - 3, cl = Math.clamp(l * 21 / 100, 92, 118), cr = Math.clamp(l * 21 / 100, 92, 124);
		boolean etroit = l < 390;
		Point p = CarteDonnees.trouver(choisi);
		if (p == null) enFiche = false;
		boolean fiche = etroit ? enFiche : true, liste = !etroit || !enFiche;
		if (etroit) cl = cr = Math.max(cl, cr);
		lx = x + 3; ly = haut; ll = liste ? cl : 0; lh = bas - haut;
		vx = x + 3 + (etroit ? cl : cl + 1); vy = haut; vl = x + l - 3 - vx - (etroit ? 0 : cr + 1); vh = bas - haut;
		vue(g, t);
		if (liste) { liste(g, x + 3, haut, cl, bas); g.fill(x + 3 + cl, haut, x + 4 + cl, bas, Habillage.TRAIT); }
		if (fiche) {
			int fx = etroit ? x + 3 : x + l - 3 - cr;
			g.fill(etroit ? fx + cr : fx - 1, haut, etroit ? fx + cr + 1 : fx, bas, Habillage.TRAIT);
			fiche(g, p, fx, haut, cr, bas, etroit);
		}
		embleme(g, x - 9, y - 10);
	}

	/** Les mouvements s'amortissent ; en zoomant, le point visé ne bouge pas. */
	private void avancer(double dt) {
		double u = 1 - Math.exp(-dt * 13);
		if (Math.abs(ech / echCible - 1) > .002) {
			double avant = niveau();
			ech *= Math.pow(echCible / ech, u);
			if (Math.abs(ech / echCible - 1) <= .002) ech = echCible;
			double dx = ancreX / avant - ancreX / niveau(), dz = ancreY / avant - ancreY / niveau();
			cx += dx; cz += dz; cxCible += dx; czCible += dz;
			if (tire) prendre(mx, my);
		}
		if (tire) return;
		cx += (cxCible - cx) * u;
		cz += (czCible - cz) * u;
		if (Math.hypot(cxCible - cx, czCible - cz) * niveau() < .3) { cx = cxCible; cz = czCible; }
	}

	private void bouton(GuiGraphicsExtractor g, String nom, int x, int y, int l, int h, Runnable r) {
		plaque(g, x, y, l, h, VIF1, VIF2, dessus(mx, my, x, y, l, h));
		zones.add(new Zone(x, y, l, h, nom, r));
	}

	private void bouton(GuiGraphicsExtractor g, String nom, String mot, int x, int y, int l, int h, int haut, int bas, int c, @Nullable Runnable r) {
		plaque(g, x, y, l, h, haut, bas, r != null && dessus(mx, my, x, y, l, h));
		mot = court(mot, Polices.PETITGRAS, l - 4);
		ecrire(g, mot, Polices.PETITGRAS, x + (l - large(mot, Polices.PETITGRAS)) / 2, y + (h - 9) / 2, c);
		if (r != null) zones.add(new Zone(x, y, l, h, nom, r));
	}

	/** L'emblème du croquis : une rose des vents dans un losange doré. */
	private static void embleme(GuiGraphicsExtractor g, int x, int y) {
		Forme f = CarteFormes.forme("embleme", 136, 136, z -> {
			double[][] b = { { 0, 0xFF5E3C12 }, { 8, 0xFFF0D79A }, { 16, 0xFFB08A45 }, { 24, 0xFF0A1622 } };
			for (double[] c : b) z.plein((int) (long) c[1], 68, c[0], 136 - c[0], 68, 68, 136 - c[0], c[0], 68);
			etoile(z, 68, 68, 34, 7.2);
		});
		CarteFormes.pixels(g);
		int e = Polices.echelle();
		CarteFormes.poser(g, f, x * e, y * e);
		CarteFormes.points(g);
	}

	/** La rose à quatre branches : le nord en or, chaque branche éclairée d'un côté. */
	private static void etoile(CarteFormes.Toile z, double x, double y, double r, double c) {
		int clair = 0xFFE6EDF4, sombre = 0xFF8FA3B8;
		z.plein(clair, x, y - r, x + c, y - c, x + r, y, x + c, y + c, x, y + r, x - c, y + c, x - r, y, x - c, y - c);
		z.plein(sombre, x, y, x + c, y - c, x + r, y).plein(sombre, x, y, x + c, y + c, x, y + r).plein(sombre, x, y, x - c, y + c, x - r, y);
		z.plein(0xFFF7C64A, x, y - r, x + c, y - c, x, y, x - c, y - c).plein(0xFFD59A2A, x, y - r, x + c, y - c, x, y);
	}

	private void onglets(GuiGraphicsExtractor g, int x, int y, int l) {
		g.fill(x + 3, y, x + l - 3, y + 17, Habillage.NUIT);
		g.fill(x + 3, y + 16, x + l - 3, y + 17, VIF2);
		String mot = tr("parchemin");
		int lp = Math.max(46, large(mot, Polices.PETITGRAS) + 12), px = x + l - 6 - lp, a = x + 29, max = px - 6;
		for (Monde m : CarteDonnees.mondes()) {
			boolean la = m.cle().equals(monde);
			int w = Math.max(42, large(m.nom(), Polices.PETITGRAS) + 10);
			if (a + w > max) break;
			bouton(g, "monde:" + m.cle(), m.nom(), a, y + 2, w, 14, la ? VIF1 : GRP2, la ? VIF2 : Habillage.CASE, la ? 0xFFFFFFFF : Habillage.DOUX, () -> { if (!m.cle().equals(monde)) { monde = m.cle(); moi(); cx = cxCible; cz = czCible; } });
			a += w + 1;
		}
		bouton(g, "parchemin", mot, px, y + 2, lp, 14, parchemin ? VIF1 : GRP2, parchemin ? VIF2 : Habillage.CASE, parchemin ? 0xFFFFFFFF : Habillage.DOUX, () -> { parchemin = !parchemin; Reglages.ecrire("carte_parchemin", parchemin); });
		if (dessus(mx, my, px, y + 2, lp, 14)) g.setTooltipForNextFrame(police(), Component.literal(tr(parchemin ? "vers_couleurs" : "vers_parchemin")), mx, my);
	}

	// ---- la liste

	private static String simple(String s) { return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("œ", "oe"), Normalizer.Form.NFD).replaceAll("\\p{M}", "").strip(); }

	private static List<Point> de(Genre g) {
		return switch (g) {
			case QUETE -> CarteDonnees.quetes();
			case GROUPE -> CarteDonnees.amis();
			case REPERE -> CarteDonnees.reperes();
			default -> CarteDonnees.lieux().stream().filter(p -> p.genre() == g).toList();
		};
	}

	private void saisie(GuiGraphicsExtractor g, int numero, String nom, String texte, String vide, int x, int y, int l) {
		boolean la = champ == numero;
		g.fill(x, y, x + l, y + 13, la ? VIF1 : dessus(mx, my, x, y, l, 13) ? Habillage.DOUX : Habillage.TRAIT);
		g.fill(x + 1, y + 1, x + l - 1, y + 12, Habillage.NUIT);
		String q = texte;
		while (large(q, Polices.TEXTE) > l - 10 && q.length() > 1) q = q.substring(1);
		if (texte.isEmpty() && !la) ecrire(g, court(vide, Polices.PETIT, l - 8), Polices.PETIT, x + 4, y + 2, Habillage.DOUX);
		else ecrire(g, q, Polices.TEXTE, x + 4, y + 2, Habillage.PAROLE);
		if (la && System.nanoTime() / 500_000_000L % 2 == 0) { int c = x + 5 + large(q, Polices.TEXTE); g.fill(c, y + 3, c + 1, y + 10, 0xFFFFFFFF); }
		zones.add(new Zone(x, y, l, 13, nom, () -> champ = numero));
	}

	private void liste(GuiGraphicsExtractor g, int x, int y, int l, int bas) {
		saisie(g, 1, "chercher", cherche, tr("chercher"), x + 2, y + 2, l - 4);
		int haut = y + 17, avant = zones.size(), dy = haut - (int) Math.round(defil), total = 0;
		g.fill(x, haut, x + l, bas, 0xB0050B12);
		String q = simple(cherche);
		int large = l - (defilMax > 0 ? 4 : 0), my2 = my >= haut && my < bas ? my : -999;
		g.enableScissor(x, haut, x + l, bas);
		for (Genre k : ORDRE) {
			List<Point> pts = de(k).stream().filter(p -> q.isEmpty() || simple(p.nom()).contains(q)).toList();
			if (pts.isEmpty()) continue;
			boolean plie = q.isEmpty() && plies.contains(k);
			int gy = dy + total;
			if (gy > haut - 12 && gy < bas) {
				plaque(g, x, gy, large - 14, 11, GRP1, GRP2, dessus(mx, my2, x, gy, large - 14, 11));
				for (int i = 0; i < 3; i++) if (plie) g.fill(x + 4 + i, gy + 3 + i, x + 5 + i, gy + 8 - i, 0xFFFFFFFF); else g.fill(x + 3 + i, gy + 4 + i, x + 8 - i, gy + 5 + i, 0xFFFFFFFF);
				ecrire(g, court(tr("genre." + k.name().toLowerCase(Locale.ROOT)), Polices.PETITGRAS, large - 28), Polices.PETITGRAS, x + 12, gy + 1, 0xFFFFFFFF);
				zones.add(new Zone(x, gy, large - 14, 11, "groupe:" + k, () -> { if (!plies.remove(k)) plies.add(k); }));
				plaque(g, x + large - 13, gy, 13, 11, GRP1, GRP2, dessus(mx, my2, x + large - 13, gy, 13, 11));
				oeil(g, x + large - 13, gy, vu(k));
				zones.add(new Zone(x + large - 13, gy, 13, 11, "oeil:" + k, () -> { if (!caches.remove(k)) caches.add(k); }));
				if (dessus(mx, my2, x + large - 13, gy, 13, 11)) g.setTooltipForNextFrame(police(), Component.literal(tr(vu(k) ? "cacher_groupe" : "montrer_groupe")), mx, my);
			}
			total += 12;
			if (plie) continue;
			for (Point p : pts) {
				int ry = dy + total;
				if (ry > haut - 15 && ry < bas) {
					boolean la = p.cle().equals(choisi), d = dessus(mx, my2, x, ry, large, 14);
					if (la) plaque(g, x, ry, large, 13, VIF1, VIF2, d); else if (d) g.fill(x, ry, x + large, ry + 13, 0x1CFFFFFF);
					g.fill(x, ry + 13, x + large, ry + 14, 0x12FFFFFF);
					CarteFormes.pixels(g);
					int e = Polices.echelle();
					pxIcone(g, p.icone(), (x + 9) * e, (ry + 6.5) * e, Math.min(facteur(1.5), 12.5 * e / 27), 255);
					CarteFormes.points(g);
					String nom = court(p.nom(), Polices.PETIT, large - 20);
					ecrire(g, nom, Polices.PETIT, x + 18, ry + 2, la ? 0xFFFFFFFF : CarteDonnees.guide(p) ? JAUNE : Habillage.PAROLE);
					if (d && !nom.equals(p.nom())) g.setTooltipForNextFrame(police(), Component.literal(p.nom()), mx, my);
					zones.add(new Zone(x, ry, large, 14, "ligne:" + p.cle(), () -> choisir(p, true)));
				}
				total += 14;
			}
		}
		g.disableScissor();
		rogner(avant, haut, bas);
		defilMax = Math.max(0, total - (bas - haut));
		defil = Math.clamp(defil, 0, defilMax);
		if (total == 0) paragraphe(g, tr(q.isEmpty() ? "rien" : "introuvable"), Polices.PETIT, x + 4, haut + 6, l - 8, Habillage.DOUX);
		railX = x + l - 3; railHaut = haut; railBas = bas;
		if (defilMax > 0) {
			int t = bas - haut;
			railPoignee = Math.clamp((int) (t * t / (t + defilMax)), 12, t);
			int b = haut + (int) Math.round((t - railPoignee) * (defil / defilMax));
			g.fill(railX, haut, railX + 3, bas, Habillage.NUIT);
			g.fill(railX, b, railX + 3, b + railPoignee, tireBarre || dessus(mx, my, railX - 2, haut, 7, t) ? 0xFF8CC4FF : VIF1);
		}
	}

	private void rogner(int avant, int haut, int bas) { for (int i = zones.size() - 1; i >= avant; i--) { Zone z = zones.get(i); if (z.y + z.h / 2 < haut || z.y + z.h / 2 >= bas) zones.remove(i); } }

	private static void oeil(GuiGraphicsExtractor g, int x, int y, boolean ouvert) {
		Forme f = CarteFormes.forme(ouvert ? "oeil" : "oeil_ferme", 34, 26, z -> {
			int c = ouvert ? 0xFFFFFFFF : 0xFFA9BFD6;
			z.trait(2.6, c, 4, 13, 8, 8.5, 13, 5.6, 17, 5, 21, 5.6, 26, 8.5, 30, 13, 26, 17.5, 21, 20.4, 17, 21, 13, 20.4, 8, 17.5, 4, 13).disque(17, 13, 4.4, c);
			if (!ouvert) z.trait(5.5, 0xFF33526F, 6, 24, 28, 2).trait(2.6, c, 6, 24, 28, 2);
		});
		int e = Polices.echelle();
		CarteFormes.pixels(g);
		CarteFormes.poser(g, f, x * e + (13 * e - f.l()) / 2, y * e + (11 * e - f.h()) / 2);
		CarteFormes.points(g);
	}

	// ---- le terrain

	private void vue(GuiGraphicsExtractor g, long t) {
		int e = Polices.echelle();
		g.fill(vx, vy, vx + vl, vy + vh, parchemin ? VIERGE : NUIT_VIDE);
		g.enableScissor(vx, vy, vx + vl, vy + vh);
		CarteFormes.pixels(g);
		int[] e4 = new int[4];
		double n = niveau(), dl = vl * e / 2.0 / n, dh = vh * e / 2.0 / n;
		if (!monde.isEmpty()) {
			int mip = 0;
			while (mip < 3 && n * 2 * (1 << mip) < .75) mip++;
			for (int j = tuile(cz - dh); j <= tuile(cz + dh); j++) for (int i = tuile(cx - dl); i <= tuile(cx + dl); i++) {
				e4[CarteTerrain.etat(monde, i, j)]++;
				Identifier id = CarteTerrain.texture(monde, i, j, parchemin ? CarteTerrain.PARCHEMIN : CarteTerrain.VRAI, mip);
				if (id == null) continue;
				int a = (int) Math.round(px(i * 512.0)), b = (int) Math.round(py(j * 512.0)), c = (int) Math.round(px(i * 512.0 + 512)) - a, h = (int) Math.round(py(j * 512.0 + 512)) - b, o = CarteTerrain.COTE >> mip;
				g.blit(RenderPipelines.GUI_TEXTURED, id, a, b, 0, 0, c, h, o, o, o, o, 0xFFFFFFFF);
			}
		}
		voile(g, e);
		String souci = CarteDonnees.mondes().isEmpty() ? "fermee" : e4[1] > 0 ? "" : e4[0] > 0 ? "charge" : e4[3] > 0 ? "injoignable" : "vierge";
		if (!souci.isEmpty()) {
			String m = court(tr(souci), Polices.TEXTE, vl - 20);
			pxTexte(g, m, Polices.TEXTE, (vx + vl / 2.0) * e - large(m, Polices.TEXTE) * e / 2.0, (vy + 22) * e, 0xFFFFF3D6, true);
		}
		if (!monde.isEmpty()) reperes(g, t, e);
		CarteFormes.points(g);
		g.disableScissor();
		outils(g, e);
	}

	private static int tuile(double b) { return (int) Math.floor(b / 512); }

	/** L'ombre des bords ; sur le parchemin, le cadre de bois et son filet doré. */
	private void voile(GuiGraphicsExtractor g, int e) {
		boolean p = parchemin;
		double pl = vl * 4, ph = vh * 4;
		Forme f = CarteFormes.forme("voile" + p + vl + "x" + vh, 160, 128, z -> z.fond((x, y) -> {
			double d = Math.hypot(x - .5, y - .5) * Math.sqrt(2), bord = Math.min(Math.min(x, 1 - x) * pl, Math.min(y, 1 - y) * ph);
			if (!p) return (int) (235 * Math.pow(Math.clamp(1 - bord / 62, 0, 1), 1.6)) << 24 | 0x060C14;
			int fond = d < .4 ? 0x26D9B06A : CarteFormes.entre(0x26D9B06A, 0xA65A3710, (d - .4) / .6);
			double o = .8 * Math.pow(Math.clamp(1 - (bord - 14) / 78, 0, 1), 1.5), a = (fond >>> 24) / 255.0, r = o + a * (1 - o);
			int c = CarteFormes.entre(fond | 0xFF000000, 0xFF3B2410, r <= 0 ? 0 : o / r);
			return (int) (255 * r) << 24 | c & 0xFFFFFF;
		}));
		int x = vx * e, y = vy * e, l = vl * e, h = vh * e;
		g.blit(RenderPipelines.GUI_TEXTURED, f.id(), x, y, 0, 0, l, h, f.l(), f.h(), f.l(), f.h(), 0xFFFFFFFF);
		if (!p) return;
		int a = (int) Math.round(10 * CarteFormes.k()), b = Math.max(1, (int) Math.round(4 * CarteFormes.k()));
		contour(g, x, y, l, h, a, 0xFF3B2410);
		contour(g, x + a, y + a, l - 2 * a, h - 2 * a, b, 0xFFA77C3E);
	}

	private static void contour(GuiGraphicsExtractor g, int x, int y, int l, int h, int ep, int c) {
		g.fill(x, y, x + l, y + ep, c);
		g.fill(x, y + h - ep, x + l, y + h, c);
		g.fill(x, y + ep, x + ep, y + h - ep, c);
		g.fill(x + l - ep, y + ep, x + l, y + h - ep, c);
	}

	/** Un repère est-il dans le monde affiché ? « . » : le joueur est dans un monde sans carte. */
	private boolean montre(Point p) { return p.monde().equals(monde) && (p.genre() != Genre.VELIKA || ech >= ECHOPPES || p.cle().equals(choisi)); }

	private void reperes(GuiGraphicsExtractor g, long t, int e) {
		double k = CarteFormes.k(), gx = vx * e, gy = vy * e, gl = vl * e, gh = vh * e;
		Point choix = CarteDonnees.trouver(choisi), guide = CarteDonnees.guide();
		List<Point> l = new ArrayList<>();
		if (choix != null && montre(choix)) l.add(choix);
		if (guide != null && guide != choix && montre(guide) && !guide.cle().equals(choisi)) l.add(guide);
		for (Genre r : new Genre[] { Genre.QUETE, Genre.LIEU, Genre.DONJON, Genre.VILLE, Genre.REPERE, Genre.VELIKA }) if (vu(r)) for (Point p : de(r)) if (montre(p) && !p.cle().equals(choisi) && !CarteDonnees.guide(p)) l.add(p);
		double mox = 0, moy = 0;
		boolean la = ici() && minecraft.player != null;
		if (la) { mox = px(minecraft.player.getX()); moy = py(minecraft.player.getZ()); }
		if (la && guide != null && guide.monde().equals(monde)) chemin(g, mox, moy, px(guide.x()), py(guide.z()), t, gx, gy, gl, gh);

		double f = facteur(2), dl = 13 * f, dh = 13.5 * f;
		List<double[]> mis = new ArrayList<>();                               // x1, y1, x2, y2 : ce qui est déjà pris
		List<double[]> poses = new ArrayList<>();
		for (int i = 0; i < l.size(); i++) {                                   // d'abord les icônes, puis les noms : un nom ne couvre jamais une icône
			Point p = l.get(i);
			double x = px(p.x()), y = py(p.z());
			boolean fort = p.cle().equals(choisi) || CarteDonnees.guide(p);
			if (p.genre() == Genre.GROUPE || x < gx - 80 * k || y < gy - 80 * k || x > gx + gl + 80 * k || y > gy + gh + 80 * k) { poses.add(null); continue; }
			double[] c = { x - dl, y - dh, x + dl, y + dh };
			if (!fort && !libre(mis, c, .15)) { poses.add(null); continue; }
			mis.add(c);
			poses.add(c);
		}
		for (int i = l.size() - 1; i >= 0; i--) {
			double[] c = poses.get(i);
			if (c == null) continue;
			Point p = l.get(i);
			double x = (c[0] + c[2]) / 2, y = (c[1] + c[3]) / 2;
			if (p.cle().equals(choisi)) {
				Forme h = CarteFormes.forme("lueur", 120, 120, z -> z.disque(60, 60, 58, d -> (int) (215 * Math.pow(1 - d, 1.3)) << 24 | 0x4A9FF0));
				CarteFormes.poser(g, h, (int) Math.round(x - h.l() / 2.0), (int) Math.round(y - h.h() / 2.0));
				int b = Math.max(1, (int) Math.round(4 * k)), ix = (int) Math.round(x - Math.round(26 * f) / 2.0), iy = (int) Math.round(y - Math.round(27 * f) / 2.0);
				g.fill(ix - b, iy - b, ix + (int) Math.round(26 * f) + b, iy + (int) Math.round(27 * f) + b, 0xFFFFFFFF);
			}
			pxIcone(g, p.icone(), x, y, f, 255);
			int a = (int) Math.ceil(c[0] / e), b = (int) Math.ceil(c[1] / e);
			if (x > gx && y > gy && x < gx + gl && y < gy + gh) zones.add(new Zone(a, b, (int) ((c[2] - c[0]) / e), (int) ((c[3] - c[1]) / e), "point:" + p.cle(), () -> choisir(p, false)));
		}
		if (vu(Genre.GROUPE)) for (Point p : CarteDonnees.amis()) if (p.monde().equals(monde)) mis.add(new double[] { px(p.x()) - 17 * k, py(p.z()) - 17 * k, px(p.x()) + 22 * k + large(p.nom(), Polices.PETITGRAS) * e, py(p.z()) + 17 * k });
		for (int i = 0; i < l.size(); i++) if (poses.get(i) != null) nom(g, l.get(i), poses.get(i), mis, e, k);
		if (vu(Genre.GROUPE)) for (Point p : CarteDonnees.amis()) if (p.monde().equals(monde)) tete(g, p, px(p.x()), py(p.z()), e, k);

		CarteDonnees.Signal s = CarteDonnees.signal();
		if (s != null && s.monde().equals(monde)) {
			Minicarte.ondes(g, px(s.x() + .5), py(s.z() + .5), t, 255);
			String m = tr("signal", s.qui());
			pxTexte(g, m, Polices.PETITGRAS, px(s.x()) - large(m, Polices.PETITGRAS) * e / 2.0, py(s.z()) + 26 * k, 0xFFD5F8C6, true);
		}
		if (!la) return;
		double a = t / 1.8e9 % 1;
		Forme o = CarteFormes.forme("onde_moi", 80, 80, z -> z.anneau(40, 40, 36, 4, 0xFF6FD0FF));
		g.pose().pushMatrix();
		g.pose().translate((float) mox, (float) moy);
		g.pose().scale((float) (.38 + .62 * a));
		g.pose().translate(-o.l() / 2F, -o.h() / 2F);
		CarteFormes.poser(g, o, 0, 0, (int) (240 * (1 - a)) << 24 | 0xFFFFFF);
		g.pose().popMatrix();
		CarteFormes.tourner(g, CarteFormes.forme("moi", 60, 60, z -> z.plein(0xFF0A1622, 30, 8, 48.5, 47.5, 30, 39, 11.5, 47.5).plein(0xFFFFFFFF, 30, 15, 43.5, 43, 30, 36, 16.5, 43)), mox, moy, Math.toRadians(minecraft.player.getYRot() + 180));
	}

	/** Faux si ce cadre en touche un autre ; marge : la part de sa taille qu'il peut partager. */
	static boolean libre(List<double[]> mis, double[] c, double marge) {
		double u = (c[2] - c[0]) * marge / 2, v = (c[3] - c[1]) * marge / 2;
		for (double[] m : mis) if (c[0] + u < m[2] && c[2] - u > m[0] && c[1] + v < m[3] && c[3] - v > m[1]) return false;
		return true;
	}

	/** Le nom, sur une petite plaque bordée d'or, sous l'icône, ou au-dessus s'il y a mieux la place. */
	private void nom(GuiGraphicsExtractor g, Point p, double[] c, List<double[]> mis, int e, double k) {
		FontDescription police = lieu();
		boolean fort = p.cle().equals(choisi) || CarteDonnees.guide(p);
		String n = court(p.nom(), police, 110);
		double l = large(n, police) * e + 18 * k, h = 31 * k, x = (c[0] + c[2]) / 2, g1 = vx * e + 18 * k, g2 = (vx + vl) * e - 18 * k;
		if (x < vx * e || x > (vx + vl) * e || (c[1] + c[3]) / 2 < vy * e || (c[1] + c[3]) / 2 > (vy + vh) * e) return;
		if (x > g1 && x < g2) x = Math.max(g1 + l / 2, Math.min(g2 - l / 2, x));      // un nom ne sort pas de la carte tant que son icône y est
		double[] bas = { x - l / 2, c[3] + 5 * k, x + l / 2, c[3] + 5 * k + h }, haut = { x - l / 2, c[1] - 5 * k - h, x + l / 2, c[1] - 5 * k }, ou = libre(mis, bas, 0) ? bas : libre(mis, haut, 0) ? haut : fort ? bas : null;
		if (ou == null) return;
		mis.add(ou);
		int a = (int) Math.round(ou[0]), b = (int) Math.round(ou[1]), a2 = (int) Math.round(ou[2]), b2 = (int) Math.round(ou[3]), f = Math.max(1, (int) Math.round(2 * k));
		g.fill(a - f, b - f, a2 + f, b2 + f, VIEUX);
		g.fill(a, b, a2, b2, 0xF50A1622);
		pxTexte(g, n, police, x - large(n, police) * e / 2.0, (b + b2) / 2.0 - 3.9 * e, dessus(mx, my, (int) c[0] / e, (int) c[1] / e, (int) ((c[2] - c[0]) / e), (int) ((c[3] - c[1]) / e)) ? 0xFFFFFFFF : p.genre() == Genre.QUETE ? JAUNE : Habillage.OR, false);
	}

	/** Un membre du groupe : sa tête dans un cadre vert, et son nom. L'image vient de la liste des joueurs du jeu. */
	private void tete(GuiGraphicsExtractor g, Point p, double x, double y, int e, double k) {
		if (x < vx * e || y < vy * e || x > (vx + vl) * e || y > (vy + vh) * e) return;
		int c = Math.max(8, (int) Math.round(28 * k / 8) * 8), b = Math.max(1, (int) Math.round(3 * k)), a = (int) Math.round(x - c / 2.0), d = (int) Math.round(y - c / 2.0);
		g.fill(a - b, d - b, a + c + b, d + c + b, p.cle().equals(choisi) ? 0xFFFFFFFF : 0xFF8EE07A);
		PlayerInfo i = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(p.nom());
		if (i == null) g.fill(a, d, a + c, d + c, 0xFF2F5A2A);
		else {
			Identifier s = i.getSkin().body().texturePath();
			g.blit(RenderPipelines.GUI_TEXTURED, s, a, d, 8, 8, c, c, 8, 8, 64, 64, 0xFFFFFFFF);
			g.blit(RenderPipelines.GUI_TEXTURED, s, a, d, 40, 8, c, c, 8, 8, 64, 64, 0xFFFFFFFF);
		}
		pxTexte(g, p.nom(), Polices.PETITGRAS, a + c + b + 5 * k, y - 4.9 * e, 0xFFD5F8C6, true);
		zones.add(new Zone((a - b) / e, (d - b) / e, (c + 2 * b) / e + 1, (c + 2 * b) / e + 1, "point:" + p.cle(), () -> choisir(p, false)));
	}

	/** Les pointillés du guide, sans calculer ceux qui sont loin hors de la vue. */
	private static void chemin(GuiGraphicsExtractor g, double x1, double y1, double x2, double y2, long t, double gx, double gy, double gl, double gh) {
		double a = 0, b = 1, dx = x2 - x1, dy = y2 - y1;
		double[][] m = { { -dx, x1 - gx + 20 }, { dx, gx + gl + 20 - x1 }, { -dy, y1 - gy + 20 }, { dy, gy + gh + 20 - y1 } };
		for (double[] i : m) {
			if (i[0] == 0) { if (i[1] < 0) return; continue; }
			double r = i[1] / i[0];
			if (i[0] < 0) a = Math.max(a, r); else b = Math.min(b, r);
		}
		if (a < b) Minicarte.pointilles(g, x1 + dx * a, y1 + dy * a, x1 + dx * b, y1 + dy * b, t, 255);
	}

	/** Posés sur la carte : la boussole, les deux boutons de zoom, « Où je suis ». */
	private void outils(GuiGraphicsExtractor g, int e) {
		int bas = vy + vh - 7, c = 42;
		boolean place = vh > 130 && vl > 150;
		int bx = vx + 7 + (place ? c + 5 : 0);
		if (place) {
			Forme f = CarteFormes.forme("boussole", 168, 168, z -> {
				z.disque(84, 84, 82, 0xFF5E3C12).disque(84, 84, 78, 0xFFF0D79A).disque(84, 84, 73, 0xFFB08A45).disque(84, 84, 66, 0xFF0A1622).anneau(84, 84, 46, 3, 0xFF2A4C6E);
				etoile(z, 84, 84, 47, 9.5);
			});
			CarteFormes.pixels(g);
			CarteFormes.poser(g, f, (vx + 7) * e, bas * e - f.h());
			double mx = (vx + 7) * e + f.l() / 2.0, my = bas * e - f.h() / 2.0, r = f.l() * 57.5 / 168;
			FontDescription p = lieu();
			String[] s = tr("cardinaux").split(" ");
			for (int i = 0; i < 4 && s.length == 4; i++) pxTexte(g, s[i], p, mx + r * new int[] { 0, 1, 0, -1 }[i] - large(s[i], p) * e / 2.0, my + r * new int[] { -1, 0, 1, 0 }[i] - 3.9 * e, Habillage.OR, false);
			CarteFormes.points(g);
		}
		for (int i = 0; i < 2; i++) {
			int y = bas - 14 - (1 - i) * 17, s = i == 0 ? 1 : -1;
			g.fill(bx - 1, y - 1, bx + 14, y + 14, VIEUX);
			g.fill(bx, y, bx + 13, y + 13, Habillage.NUIT);
			bouton(g, i == 0 ? "plus" : "moins", bx, y, 13, 13, () -> zoomer(s > 0 ? 1.4 : 1 / 1.4, 0, 0));
			g.fill(bx + 3, y + 6, bx + 10, y + 7, 0xFFFFFFFF);
			if (i == 0) g.fill(bx + 6, y + 3, bx + 7, y + 10, 0xFFFFFFFF);
		}
		String mot = tr("ou_je_suis");
		int l = large(mot, Polices.PETITGRAS) + 14;
		boolean la = !CarteDonnees.monde().isEmpty();
		if (la && l < vl - (bx - vx) - 24) bouton(g, "moi", mot, vx + vl - 7 - l, bas - 14, l, 14, VIF1, VIF2, 0xFFFFFFFF, () -> { monde = CarteDonnees.monde(); moi(); });
	}

	// ---- le lieu choisi

	private void fiche(GuiGraphicsExtractor g, @Nullable Point p, int x0, int haut, int l0, int bas, boolean retour) {
		int x = x0 + 4, l = l0 - 8, y = haut + 4;
		if (retour) {
			String m = tr("liste");
			int w = large(m, Polices.PETITGRAS) + 10;
			bouton(g, "liste", m, x + l - w, y - 1, w, 11, VIF1, VIF2, 0xFFFFFFFF, () -> enFiche = false);
		}
		ecrire(g, court(tr("details"), Polices.PETITGRAS, retour ? l - 40 : l), Polices.PETITGRAS, x, y + 1, Habillage.DOUX);
		y += 13;
		if (p == null) { paragraphe(g, tr("choisis"), Polices.PETIT, x, y, l, Habillage.DOUX); return; }

		boolean loin = !p.place(), autre = p.place() && !p.monde().equals(CarteDonnees.ici()), suivi = CarteDonnees.guide(p);
		int pied = bas - (p.genre() == Genre.REPERE || CarteDonnees.groupe() && !loin ? 37 : 22), avant = zones.size(), dy = y - (int) Math.round(defilF), y1 = dy;
		g.enableScissor(x0, y, x0 + l0, pied);
		boolean repere = p.genre() == Genre.REPERE;
		String sous = !p.sous().isEmpty() ? p.sous() : tr("sous." + p.genre().name().toLowerCase(Locale.ROOT)), texte = repere ? tr("texte.repere") : p.genre() == Genre.GROUPE ? tr(loin ? "texte.ailleurs" : "texte.groupe") : p.texte();
		List<FormattedCharSequence> nom = police().split(t(p.nom(), Polices.RUBRIQUE), l - 34), s = police().split(t(sous, chiffre()), l - 34);
		int nl = Math.min(3, nom.size()), sl = Math.min(3, s.size()), h = Math.max(30, nl * 10 + sl * 8 + 7);
		g.fill(x, y1, x + l, y1 + h, Habillage.TRAIT);
		g.fillGradient(x + 1, y1 + 1, x + l - 1, y1 + h - 1, BANDE2, Habillage.CASE);
		int iy = y1 + (h - 24) / 2;
		Habillage.casier(g, x + 3, iy, 24, Habillage.OR, Habillage.NUIT);
		int e = Polices.echelle();
		CarteFormes.pixels(g);
		pxIcone(g, p.icone(), (x + 15) * e, (iy + 12) * e, Math.min(facteur(2.5), 21.0 * e / 27), 255);
		CarteFormes.points(g);
		int ty = y1 + (h - nl * 10 - sl * 8) / 2;
		for (int i = 0; i < nl; i++, ty += 10) g.text(police(), nom.get(i), x + 31, ty, Habillage.OR, false);
		for (int i = 0; i < sl; i++, ty += 8) g.text(police(), s.get(i), x + 31, ty + 1, Habillage.DOUX, false);
		y1 += h + 4;
		if (repere) { saisie(g, 2, "nommer", champ == 2 ? nomEcrit : "", tr("nommer"), x, y1, l); y1 += 17; }
		if (!texte.isEmpty()) y1 = paragraphe(g, texte, chiffre(), x, y1, l, Habillage.PAROLE) + 3;
		int moi = Serveur.niveau();
		if (p.niveau() > 0 && moi >= 0 && moi < p.niveau()) {
			String a = tr("trop_bas", moi, p.niveau());
			int ah = police().split(t(a, chiffre()), l - 8).size() * 8 + 6;
			g.fill(x, y1, x + l, y1 + ah, FOND_ROSE);
			paragraphe(g, a, chiffre(), x + 4, y1 + 3, l - 8, ROSE);
			y1 += ah + 4;
		}
		g.fill(x, y1, x + l, y1 + 1, Habillage.TRAIT);
		y1 += 4;
		if (loin) { if (p.genre() == Genre.QUETE) y1 = paragraphe(g, tr("sans_lieu"), Polices.PETIT, x, y1, l, Habillage.DOUX); }
		else {
			if (minecraft.player != null && !autre) y1 = paragraphe(g, tr("distance", Math.round(Math.hypot(p.x() - minecraft.player.getX(), p.z() - minecraft.player.getZ()))), chiffre(), x, y1, l, Habillage.DOUX);
			else y1 = paragraphe(g, tr("autre_monde"), Polices.PETIT, x, y1, l, Habillage.DOUX);
			y1 = paragraphe(g, "x " + nombre((int) Math.floor(p.x())) + ", z " + nombre((int) Math.floor(p.z())), chiffre(), x, y1, l, Habillage.DOUX);
		}
		g.disableScissor();
		rogner(avant, y, pied);
		defilFMax = Math.max(0, y1 + 2 - dy - (pied - y));
		defilF = Math.clamp(defilF, 0, defilFMax);

		g.fill(x0, pied, x0 + l0, bas, 0xFF050B12);
		g.fill(x0, pied, x0 + l0, pied + 1, Habillage.TRAIT);
		boolean peut = !loin && !autre;
		bouton(g, "guider", tr(suivi ? "arreter" : "guider"), x, pied + 4, l, 15, peut || suivi ? VIF1 : GRP2, peut || suivi ? VIF2 : GRP2, peut || suivi ? 0xFFFFFFFF : Habillage.DOUX, peut || suivi ? () -> CarteDonnees.guider(suivi ? null : p) : null);
		if (repere) bouton(g, "retirer", tr("retirer"), x, pied + 21, l, 13, GRP1, GRP2, 0xFFFFFFFF, () -> { CarteDonnees.retirer(p); choisi = ""; });
		else if (CarteDonnees.groupe() && !loin) {
			boolean dit = System.nanoTime() - montreA < 3_000_000_000L && montreA != 0;
			bouton(g, "montrer", tr(dit ? "montre" : "montrer"), x, pied + 21, l, 13, dit ? 0xFF4FA85F : GRP1, dit ? 0xFF23683A : GRP2, 0xFFFFFFFF, dit || !peut ? null : () -> { if (Serveur.montrer((int) Math.floor(p.x()), (int) Math.floor(p.z()))) montreA = System.nanoTime(); });
		}
	}
	private long montreA;
}
