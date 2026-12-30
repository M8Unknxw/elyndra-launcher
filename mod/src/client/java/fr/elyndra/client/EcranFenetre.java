package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Un coffre trouvé en chemin, ou une sacoche : le coffre en haut, son sac dessous. Serveur : ElyndraCore, Fenetre. Comme pour la banque, c'est la vraie fenêtre du serveur
 * qui est ouverte dessous : chaque geste est un vrai clic du jeu, et rien d'autre ne part. Le titre, la couleur et les mots viennent du serveur : ce jeu ne sait pas d'où vient le coffre.
 * Clic : toute la pile ; clic droit : la moitié ; molette : un par un ; glisser : dans la case qu'on veut ; 1 à 9 : dans la barre ; Espace : tout prendre.
 */
final class EcranFenetre extends EcranMenu {
	private static final int L = 604, C = 60, HAUT = 62, BANDE = 62, PIED = 40;

	private record Etat(String titre, int couleur, int rangs, boolean prendre, boolean sac, String mot) {}
	/** Une pile qui va d'une case à l'autre, le temps d'un clin d'œil. */
	private record Vol(ItemStack s, int de, int vers, long quand) {}

	private Etat e;
	private @Nullable ChestMenu coffre;
	private int attente, age, prise = -1, depose = -1, tenu, verifie = -1, verifieA, suite = -1, vuA = -1;
	private ItemStack verifieQuoi = ItemStack.EMPTY;
	private long ouvertA, finA;
	private int[][] places = new int[0][];
	private final List<Vol> vols = new ArrayList<>();
	private @Nullable ItemStack bulle;

	EcranFenetre(JsonObject d) { super("fenetre", d); lire(d); }
	private EcranFenetre(EcranFenetre b, ChestMenu m) { super("fenetre", new JsonObject()); e = b.e; coffre = m; ouvertA = Echange.maintenant(); }

	/** La vraie fenêtre arrive juste après les réglages : elle se glisse sous la nôtre. Toute autre fenêtre reste comme elle est. */
	static @Nullable Screen remplacer(@Nullable Screen s) {
		if (s == null || s.getClass() != ContainerScreen.class || !(Minecraft.getInstance().gui.screen() instanceof EcranFenetre b) || b.coffre != null) return s;
		ChestMenu m = ((ContainerScreen) s).getMenu();
		if (m.getRowCount() != b.e.rangs) return s;
		b.remplacer();
		return new EcranFenetre(b, m);
	}

	@Override void lire(JsonObject d) { e = new Etat(mot(d, "titre", 120), 0xFF000000 | nombre(d, "couleur", 0, 0xFFFFFF), nombre(d, "rangs", 1, 6), oui(d, "prendre"), mot(d, "signe", 20).equals("sac"), mot(d, "mot", 120)); }

	// ------------------------------------------------------------------ gestes

	private int haut() { return e.rangs * 9; }
	private int raw(int sac) { return haut() + (sac < 9 ? 27 + sac : sac - 9); }
	private ItemStack a(int c) { return coffre == null ? ItemStack.EMPTY : coffre.getSlot(c).getItem(); }
	private boolean la(int c) { return c >= 0 && c < haut() + 36; }
	/** Peut-on y poser quelque chose ? Dans un coffre où l'on ne fait que prendre, jamais en haut. */
	private boolean pose(int c) { return la(c) && (c >= haut() || !e.prendre); }
	private void clic(int c, int bouton, ContainerInput quoi) { if (coffre != null && minecraft.gameMode != null && minecraft.player != null) minecraft.gameMode.handleContainerInput(coffre.containerId, c, bouton, quoi, minecraft.player); }
	private boolean libre() { return coffre != null && coffre.getCarried().isEmpty(); }

	/** La première case de l'autre côté où n objets tiennent d'un coup : une pile du même objet d'abord, puis une case vide. */
	private int cible(int c, int n) {
		ItemStack s = a(c);
		int de = c < haut() ? haut() : 0, a = c < haut() ? haut() + 36 : haut();
		for (int i = de; i < a; i++) if (ItemStack.isSameItemSameComponents(a(i), s) && a(i).getCount() + n <= a(i).getMaxStackSize()) return i;
		for (int i = de; i < a; i++) if (a(i).isEmpty()) return i;
		return -1;
	}
	private boolean place(int c) { int de = c < haut() ? haut() : 0, a = c < haut() ? haut() + 36 : haut(); for (int i = de; i < a; i++) if (a(i).isEmpty()) return true; return false; }

	/** Toute la pile de l'autre côté, comme Maj + clic. */
	private void tout(int c, boolean verifier) {
		ItemStack s = a(c).copy();
		if (s.isEmpty() || !libre() || c >= haut() && e.prendre) { if (!s.isEmpty()) Echange.clic(.6F); return; }
		taire();
		int[] avant = new int[haut() + 36];
		for (int i = 0; i < avant.length; i++) avant[i] = a(i).getCount();
		clic(c, 0, ContainerInput.QUICK_MOVE);
		for (int i = 0; i < avant.length; i++) if (i != c && a(i).getCount() > avant[i]) { voler(s, c, i); break; }
		if (verifier) { verifie = c; verifieQuoi = s; verifieA = age; Echange.clic(1.2F); }
	}
	private void voler(ItemStack s, int de, int vers) { vols.add(new Vol(s.copyWithCount(1), de, vers, Echange.maintenant())); if (vols.size() > 40) vols.remove(0); }
	private void glisser(int de, int vers) {
		if (a(de).isEmpty() || !la(vers) || !libre()) return;
		if (!pose(vers)) { Echange.clic(.6F); return; }
		taire();
		if (!pose(de) && !a(vers).isEmpty()) { tout(de, true); return; }          // rien ne peut revenir dans ce coffre : on ne prend que ce qui tient
		boolean plein = !a(vers).isEmpty();
		clic(de, 0, ContainerInput.PICKUP);
		clic(vers, 0, ContainerInput.PICKUP);
		if (plein || !libre()) clic(de, 0, ContainerInput.PICKUP);
		depose = de;
		Echange.clic(1.1F);
	}
	private void moitie(int c) {
		int n = (a(c).getCount() + 1) / 2;
		if (n < 1 || !libre()) return;
		if (c >= haut() && e.prendre) { Echange.clic(.6F); return; }
		int v = cible(c, n);
		if (v < 0) { refuser(c); return; }
		taire();
		ItemStack s = a(c).copy();
		clic(c, 1, ContainerInput.PICKUP);
		clic(v, 0, ContainerInput.PICKUP);
		depose = c;
		voler(s, c, v);
		Echange.clic(1.1F);
	}
	private void un(int c) {
		if (a(c).isEmpty() || !libre()) return;
		if (!pose(c) && a(c).getCount() > 1 || c >= haut() && e.prendre) { Echange.clic(.6F); return; }     // le reste ne pourrait pas y revenir
		int v = cible(c, 1);
		if (v < 0) { refuser(c); return; }
		taire();
		ItemStack s = a(c).copy();
		clic(c, 0, ContainerInput.PICKUP);
		clic(v, 1, ContainerInput.PICKUP);
		if (!libre()) clic(c, 0, ContainerInput.PICKUP);
		depose = c;
		voler(s, c, v);
	}
	/** 1 à 9 : la case visée et celle de la barre s'échangent. D'un coffre où l'on ne fait que prendre, seulement vers une case vide. */
	private void barre(int c, int n) {
		int v = raw(n);
		if (c == v || a(c).isEmpty() && a(v).isEmpty() || !libre()) return;
		if (!pose(c)) { if (a(c).isEmpty()) return; if (a(v).isEmpty()) glisser(c, v); else Echange.clic(.6F); return; }
		taire();
		clic(c, n, ContainerInput.SWAP);
		Echange.clic(1.1F);
	}
	private void refuser(int c) { dire(de(place(c) ? "nonici" : c < haut() ? "sacplein" : "plein"), false); }
	private void toutPrendre() { if (suite >= 0 || !libre() || contenu() == 0) { if (contenu() == 0) Echange.clic(.6F); return; } taire(); suite = 0; Echange.clic(1.2F); }
	private int contenu() { int n = 0; for (int i = 0; i < haut(); i++) if (!a(i).isEmpty()) n++; return n; }

	@Override
	public void tick() {
		age++;
		if (coffre == null) { if (++attente > 60) onClose(); return; }
		if (minecraft.player == null || minecraft.player.containerMenu != coffre) { minecraft.gui.setScreen(null); return; }
		if (suite >= 0) {                                                      // une pile à la fois : la file entière en une seconde
			while (suite < haut() && a(suite).isEmpty()) suite++;
			if (suite < haut()) { Echange.clic(.9F + suite * .02F); tout(suite++, false); vuA = age; }
			else if (age - vuA > 6) {
				suite = -1;
				if (contenu() > 0) dire(de("sacplein"), false); else if (e.prendre) finA = Echange.maintenant();
			}
		}
		if (finA > 0 && Echange.maintenant() - finA > 350) { finA = 0; if (contenu() == 0 && libre()) { onClose(); return; } }
		if (verifie >= 0 && age - verifieA > 8) { if (ItemStack.matches(a(verifie), verifieQuoi) && mot() == null) refuser(verifie); verifie = -1; }
		tenu = libre() ? 0 : tenu + 1;
		if (tenu > 12) reposer();
	}
	/** Le serveur a refusé un geste au milieu : ce qui reste à la souris retrouve une case. */
	private void reposer() {
		tenu = 0;
		if (depose >= 0 && pose(depose) && a(depose).isEmpty()) { int d = depose; depose = -1; clic(d, 0, ContainerInput.PICKUP); return; }
		for (int i = 0; i < 36; i++) if (a(haut() + i).isEmpty()) { clic(haut() + i, 0, ContainerInput.PICKUP); return; }
		for (int i = 0; i < haut(); i++) if (pose(i) && a(i).isEmpty()) { clic(i, 0, ContainerInput.PICKUP); return; }
	}
	@Override public void onClose() { if (coffre != null && minecraft.player != null && minecraft.player.containerMenu == coffre) minecraft.player.closeContainer(); else super.onClose(); }

	private int visee() { String s = sous(); return s == null ? -1 : s.startsWith("coffre.") ? Integer.parseInt(s.substring(7)) : s.startsWith("sac.") ? raw(Integer.parseInt(s.substring(4))) : -1; }
	@Override
	public boolean mouseReleased(MouseButtonEvent ev) {
		if (ev.button() == 0 && prise >= 0) { int c = prise, v = visee(); prise = -1; if (v == c) tout(c, true); else if (v >= 0) glisser(c, v); }
		return true;
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { int c = visee(); if (v != 0 && c >= 0 && prise < 0) un(c); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		if (k.key() == GLFW.GLFW_KEY_SPACE) { toutPrendre(); return true; }
		int c = visee();
		if (c >= 0 && prise < 0) for (int i = 0; i < 9; i++) if (minecraft.options.keyHotbarSlots[i].matches(k)) { barre(c, i); return true; }
		return super.keyPressed(k);
	}

	// ------------------------------------------------------------------ dessin

	private static String de(String k, Object... a) { return tr("fenetre." + k, a); }
	private static double doux(double k) { k = Math.clamp(k, 0, 1); return 1 - Math.pow(1 - k, 3); }
	static int alpha(int c, double a) { return (int) Math.round(255 * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }
	static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int w, int h, int c) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + quoi + ".png"), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 256, 256, 256, 256, c);
	}
	/** La couleur de son nom, si elle dit quelque chose ; 0 pour un objet ordinaire. */
	private static int teinte(ItemStack s) {
		int c = couleur(s.getHoverName());
		if (c == 0) c = switch (s.getRarity()) { case UNCOMMON -> 0xFFFFE07A; case RARE -> 0xFF7FD8F0; case EPIC -> 0xFFE09BF0; default -> 0; };
		int rouge = c >> 16 & 255, vert = c >> 8 & 255, bleu = c & 255;
		return Math.max(rouge, Math.max(vert, bleu)) - Math.min(rouge, Math.min(vert, bleu)) < 40 ? 0 : c;
	}
	private static int couleur(Component c) {
		TextColor t = c.getStyle().getColor();
		if (t != null) return 0xFF000000 | t.getValue();
		for (Component x : c.getSiblings()) { int n = couleur(x); if (n != 0) return n; }
		return 0;
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int hc = p(28) + e.rangs * p(C) - p(4), hs = p(46) + 4 * p(C) + p(10);
		int w = p(L), h = p(HAUT) + hc + p(BANDE) + hs + p(PIED), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(24)), m = p(18), my = y + p(31), pw = w - 2 * m;
		if (places.length != haut() + 36) places = new int[haut() + 36][];
		bulle = null;
		fenetre(g, x, y, w, h, e.couleur);
		// le titre, éclairé par la couleur du lieu
		g.enableScissor(x, y, x + w, y + p(HAUT));
		lueur(g, "halo", x + p(38), my, p(220), p(130), alpha(e.couleur, .34));
		g.disableScissor();
		signe(g, e.sac ? "sac" : "coffre", x + p(38), my, 24, Suivi.melange(e.couleur, 0xFFFFFFFF, .45));
		if (large(e.titre, GRAND) <= w - p(130)) texte(g, e.titre, GRAND, x + p(64), my, Tera.TITRE); else coupe(g, e.titre, Suivi.GRAS, x + p(64), my, w - p(130), Tera.TITRE);
		signe(g, "croix", x + w - p(30), my, 18, zone("croix", x + w - p(48), my - p(18), p(36), p(36), this::onClose) ? CLAIR : DOUX);

		int gx = x + m + p(14), cy = y + p(HAUT);
		panneau(g, x + m, cy, pw, hc, Suivi.melange(e.couleur, 0xFF0E1927, .55));
		g.fillGradient(x + m + 1, cy + 1, x + m + pw - 1, cy + hc - 1, alpha(e.couleur, .10), alpha(e.couleur, .02));
		long t = Echange.maintenant() - ouvertA;
		for (int i = 0; i < haut(); i++) emplacement(g, "coffre." + i, i, gx + i % 9 * p(C), cy + p(14) + i / 9 * p(C), coffre == null ? 0 : doux((t - 60 - (i % 9 + i / 9) * 26) / 240.0));

		// entre les deux : ce qu'on vient de gagner, et le bouton
		int by = cy + hc, mi = by + p(BANDE) / 2, bw = p(208), bh = p(40), bx = x + w - m - bw, n = contenu();
		String mot = mot();
		if (mot != null) coupe(g, mot, Suivi.GRAS, x + m + p(4), mi, pw - bw - p(20), motBien() ? VERT : REFUS);
		else if (!e.mot.isEmpty()) annonce(g, e.mot, x + m + p(4), mi, pw - bw - p(20));
		else if (coffre != null) coupe(g, n == 0 ? de("vide") : n == 1 ? de("objet") : de("objets", n), Suivi.BUT, x + m + p(4), mi, pw - bw - p(20), PALE);
		boolean sur = zone("tout", bx, mi - bh / 2, bw, bh, this::toutPrendre), va = n > 0;
		if (va && sur) lueur(g, "halo", bx + bw / 2, mi, bw + p(70), bh + p(54), alpha(OR, .3));
		bouton(g, de("tout"), null, bx, mi - bh / 2, bw, bh, va ? 1 : 2, sur && va);

		int sy = by + p(BANDE);
		panneau(g, x + m, sy, pw, hs, FIN);
		texte(g, tr("banque.sac"), Suivi.GRAS, x + m + p(16), sy + p(21), Tera.TITRE);
		int pris = 0;
		for (int i = 0; i < 36; i++) if (!a(haut() + i).isEmpty()) pris++;
		droite(g, de("cases", pris, 36), Suivi.FIN, x + m + pw - p(16), sy + p(21), pris == 36 ? ORANGE : PALE);
		for (int i = 0; i < 36; i++) { int s = i < 27 ? i + 9 : i - 27; emplacement(g, "sac." + s, raw(s), gx + i % 9 * p(C), sy + p(40) + i / 9 * p(C) + (i >= 27 ? p(8) : 0), 1); }
		for (String s : Suivi.couper(de(e.prendre ? "aide.prendre" : "aide"), Suivi.LETTRE, w - p(24), 1)) centre(g, s, Suivi.LETTRE, x + w / 2, y + h - p(20), PALE);

		voler(g);
		if (prise >= 0 && !a(prise).isEmpty()) { int k = p(C) - p(4); if (visee() != prise) { g.nextStratum(); objet(g, a(prise), a(prise).getCount(), (int) mx - k / 2, (int) my() - k / 2, k, false); } }
		else if (bulle != null) g.setTooltipForNextFrame(minecraft.font, bulle, souris(false), souris(true));
	}
	private double my() { return super.my; }

	/** « + 21 ◎ » : la pièce est dessinée. */
	private static void annonce(GuiGraphicsExtractor g, String s, int x, int mi, int w) {
		int i = s.indexOf('◎');
		if (i < 0) { boolean gain = s.startsWith("+"); int l = 0; List<String> q = Suivi.couper(s, gain ? Suivi.GRAS : Suivi.FIN, w, 2); for (String z : q) texte(g, z, gain ? Suivi.GRAS : Suivi.FIN, x, mi + (q.size() == 1 ? 0 : p(l++ == 0 ? -11 : 11)), gain ? ORCLAIR : DOUX); return; }
		int f = x + texte(g, s.substring(0, i).strip(), Suivi.TITRE, x, mi, ORCLAIR) + p(8);
		piece(g, f + p(12), mi, 24);
		f += p(32);
		String r = s.substring(i + 1).replace("·", "").strip();
		if (!r.isEmpty()) coupe(g, r, Suivi.FIN, f, mi, x + w - f, DOUX);
	}

	private void voler(GuiGraphicsExtractor g) {
		long t = Echange.maintenant();
		vols.removeIf(v -> t - v.quand > 190);
		if (vols.isEmpty()) return;
		g.nextStratum();
		int k = p(C) - p(4);
		for (Vol v : vols) {
			int[] a = places[v.de], b = places[v.vers];
			if (a == null || b == null) continue;
			double q = doux((t - v.quand) / 190.0);
			objet(g, v.s, 1, (int) (a[0] + (b[0] - a[0]) * q), (int) (a[1] + (b[1] - a[1]) * q), k, false);
		}
	}

	/** monte : de 0 à 1, l'objet apparaît dans sa case à l'ouverture. */
	private void emplacement(GuiGraphicsExtractor g, String nom, int c, int x, int y, double monte) {
		int q = p(C) - p(4), un = Suivi.trait(1);
		places[c] = new int[] { x, y };
		ItemStack s = a(c);
		boolean sur = zone(nom, x, y, q, q, () -> { if (!a(c).isEmpty()) prise = c; }, () -> moitie(c)), oui = !s.isEmpty();
		int k = oui ? teinte(s) : 0;
		cellule(g, x, y, q, sur && (prise >= 0 && pose(c) || oui) ? BORD : k != 0 ? Suivi.melange(k, 0xFF101C2A, .45) : 0xFF263A50, false);
		if (!oui) return;
		if (k != 0) g.fillGradient(x + un, y + q / 3, x + q - un, y + q - un, k & 0xFFFFFF, alpha(k, .34 * monte));
		if (sur) Suivi.rect(g, x + un, y + un, q - 2 * un, q - 2 * un, 0x14FFFFFF);
		if (monte <= .02) return;
		if (monte < 1) {
			if (k != 0) lueur(g, "halo", x + q / 2, y + q / 2, (int) (q * 2.1), (int) (q * 2.1), alpha(k, .8 * Math.sin(Math.PI * monte)));
			float f = (float) (.55 + .45 * monte);
			g.pose().pushMatrix();
			g.pose().translate(x + q / 2F, y + q / 2F);
			g.pose().scale(f);
			g.pose().translate(-x - q / 2F, -y - q / 2F);
			objet(g, s, 1, x, y, q, false);
			g.pose().popMatrix();
			return;
		}
		objet(g, s, s.getCount(), x, y, q, prise == c && !sur);
		if (sur) bulle = s;
	}
	private static void objet(GuiGraphicsExtractor g, ItemStack s, int n, int x, int y, int c, boolean eteint) {
		int t = p(48), un = Suivi.trait(1);
		g.pose().pushMatrix();
		g.pose().translate(x + (c - t) / 2F, y + (c - t) / 2F);
		g.pose().scale(t / 16F);
		g.fakeItem(s, 0, 0);
		g.pose().popMatrix();
		g.nextStratum();
		if (eteint) { Suivi.rect(g, x + un, y + un, c - 2 * un, c - 2 * un, 0xC40A131E); return; }
		if (s.isBarVisible()) { int bw = c - p(12), bh = Math.max(2, p(4)), by = y + c - p(5) - bh; Suivi.rect(g, x + p(6), by, bw, bh, 0xFF050A11); Suivi.rect(g, x + p(6), by, bw * s.getBarWidth() / 13, bh, 0xFF000000 | s.getBarColor()); }
		Tera.nombre(g, n, x, y, c);
	}
}
