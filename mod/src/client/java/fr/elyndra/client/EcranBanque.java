package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La banque d'Honoré : le coffre à gauche, son sac à droite, les deux agrandissements en bas. Serveur : Banque, BanqueMod.
 * Dessous, c'est la vraie fenêtre du serveur : une pile se range ou se reprend par un vrai clic du jeu, et fermer celle-ci ferme l'autre.
 * Clic : toute la pile ; clic droit : la moitié ; molette : un par un ; glisser : dans la case qu'on veut.
 */
final class EcranBanque extends EcranMenu {
	private static final int L = 1150, H = 604, C = 58, PAGE = 45, SAC = 54;
	private static final char MARQUE = '\uE130';

	private record Etat(String nom, int page, int pages, int cases, int casesMax, int pris, boolean comptes, long bourse, int coffre, int coffreMax, long coffrePrix, int sac, int sacMax, long sacPrix, int limite, int limite2, int pile, int pile2, int charge, boolean total) {}
	private record Geste(int c, int n) {}
	private record Case(int c, Quete q) {}
	private record Sorte(ItemStack s, Quete q) {}

	private Etat e;
	private @Nullable ChestMenu coffre;
	private int attente, age, prise = -1, confirme, depose = -1, tenu, verifie = -1, verifieA;
	private ItemStack verifieQuoi = ItemStack.EMPTY;
	private long demandeA;
	private final List<Geste> gestes = new ArrayList<>();
	private final ItemStack[][] vus = new ItemStack[2][];
	/** Les cases que le serveur vient de marquer, puis les objets qui y étaient : la marque suit l'objet qu'on déplace, sans attendre le serveur. */
	private @Nullable List<Case> marquees;
	private List<Sorte> sortes = List.of();
	private int recuA, bougeA = -100, ailleurs;
	private boolean champ, filtre;
	private String cherche = "", cle = "";

	private final Decors decor = new Decors();

	EcranBanque(JsonObject d) { super("banque", d); lire(d); }
	private EcranBanque(EcranBanque b, ChestMenu m) { super("banque", new JsonObject()); e = b.e; coffre = m; marquees = b.marquees; ailleurs = b.ailleurs; }

	/** La vraie fenêtre arrive juste après les réglages : elle se glisse sous la nôtre. Sans réglages, elle reste comme elle est. */
	static @Nullable Screen remplacer(@Nullable Screen s) {
		if (s == null || s.getClass() != ContainerScreen.class || !(Minecraft.getInstance().gui.screen() instanceof EcranBanque b)) return s;
		ChestMenu m = ((ContainerScreen) s).getMenu();
		if (m.getRowCount() != 6 || s.getTitle().getString().indexOf(MARQUE) < 0) return s;
		b.remplacer();
		return new EcranBanque(b, m);
	}

	@Override
	void lire(JsonObject d) {
		int pages = nombre(d, "pages", 1, 2), max = nombre(d, "cases_max", 27, 90), co = nombre(d, "coffre", 0, 99), sa = nombre(d, "sac", 0, 999);
		long pc = d.has("coffre_prix") ? somme(d, "coffre_prix") : -1, ps = d.has("sac_prix") ? somme(d, "sac_prix") : -1;
		Etat n = new Etat(mot(d, "nom", 40), nombre(d, "page", 0, pages - 1), pages, nombre(d, "cases", 27, max), max, nombre(d, "pris", 0, 90), oui(d, "comptes"), somme(d, "bourse"), co, nombre(d, "coffre_max", 0, 7), pc,
			sa, nombre(d, "sac_max", 0, 999), ps, nombre(d, "limite", 1, 99999), nombre(d, "limite2", 1, 99999), nombre(d, "pile", 1, 99), nombre(d, "pile2", 1, 99), nombre(d, "charge", 0, 999999), oui(d, "total"));
		List<Case> l = new ArrayList<>();
		if (d.has("quetes")) for (JsonElement x : liste(d, "quetes", 90)) { JsonObject o = x.getAsJsonObject(); Quete q = Quete.lire(o); if (q == null) throw new IllegalStateException("quete"); l.add(new Case(nombre(o, "c", 0, 89), q)); }
		int au = d.has("quetes_ailleurs") ? nombre(d, "quetes_ailleurs", 0, 90) : 0;
		marquees = l; recuA = age; ailleurs = au;
		if (e != null && (e.coffre != n.coffre || e.sac != n.sac)) confirme = 0;
		if (e != null && e.page != n.page) { gestes.clear(); prise = -1; verifie = -1; }
		e = n;
	}

	// ------------------------------------------------------------------ gestes

	private static int raw(int slot) { return SAC + (slot < 9 ? 27 + slot : slot - 9); }
	private int ouvertes() { return Math.min(PAGE, e.cases - e.page * PAGE); }
	private ItemStack a(int c) { return coffre == null ? ItemStack.EMPTY : coffre.getSlot(c).getItem(); }
	private boolean permis(int c) { return c >= SAC && c < SAC + 36 || c >= 0 && c < ouvertes(); }

	private void clic(int c, int bouton, ContainerInput quoi) { bougeA = age; if (coffre != null && minecraft.gameMode != null && minecraft.player != null) minecraft.gameMode.handleContainerInput(coffre.containerId, c, bouton, quoi, minecraft.player); }
	/** Une fois les vraies cases arrivées et les gestes finis : quels objets sont marqués. */
	private void lier() {
		if (marquees == null || age - recuA < 2 || age - bougeA < 10) return;
		List<Sorte> l = new ArrayList<>();
		for (Case k : marquees) { ItemStack s = a(k.c); if (!s.isEmpty() && l.stream().noneMatch(x -> ItemStack.isSameItemSameComponents(x.s, s))) l.add(new Sorte(s.copyWithCount(1), k.q)); }
		sortes = l;
		marquees = null;
	}
	private @Nullable Quete quete(ItemStack s) { if (!s.isEmpty()) for (Sorte x : sortes) if (ItemStack.isSameItemSameComponents(x.s, s)) return x.q; return null; }
	private boolean aQuete() { if (ailleurs > 0) return true; for (int i = 0; i < SAC + 36; i++) if (permis(i) && quete(a(i)) != null) return true; return false; }
	private void tout(int c) {
		ItemStack s = a(c);
		if (s.isEmpty() || !permis(c)) return;
		taire();
		verifie = c; verifieQuoi = s.copy(); verifieA = age;
		clic(c, 0, ContainerInput.QUICK_MOVE);
		if (c >= SAC) decor.tinter();
		Echange.clic(1.2F);
	}
	/** Prendre, poser, et rendre à la case de départ ce qui n'a pas tenu ou ce qui était là : trois clics du jeu. */
	private void glisser(int de, int vers) {
		if (a(de).isEmpty() || !permis(de) || !permis(vers) || coffre == null || !coffre.getCarried().isEmpty()) return;
		taire();
		boolean plein = !a(vers).isEmpty();
		clic(de, 0, ContainerInput.PICKUP);
		clic(vers, 0, ContainerInput.PICKUP);
		if (plein || !coffre.getCarried().isEmpty()) clic(de, 0, ContainerInput.PICKUP);
		depose = de;
		if (de >= SAC && vers < SAC) decor.tinter();
		Echange.clic(1.1F);
	}
	private void moitie(int c) { int n = a(c).getCount(); if (n > 0) { if (c >= SAC) decor.tinter(); envoyer(c, (n + 1) / 2, false); Echange.clic(1.1F); } }
	private void envoyer(int c, int n, boolean ajoute) {
		taire();
		int k = gestes.size() - 1;
		if (ajoute && k >= 0 && gestes.get(k).c == c) gestes.set(k, new Geste(c, gestes.get(k).n + n));
		else if (k < 7) gestes.add(new Geste(c, n));
	}
	private void partir() {
		if (gestes.isEmpty() || age % 2 != 0) return;
		Geste q = gestes.remove(0);
		int n = Math.min(q.n, a(q.c).getCount());
		if (n < 1) return;
		JsonObject o = new JsonObject();
		o.addProperty("c", q.c);
		o.addProperty("n", n);
		o.addProperty("g", e.page);
		Menus.demander(menu, "bouger", o);
	}
	private void page(int n) { if (n != e.page && demander("page", "n", String.valueOf(n))) Echange.clic(1.1F); }
	/** Deux clics, jamais un double : le premier demande, le second paie. */
	private void acheter(int quoi) {
		long prix = quoi == 1 ? e.coffrePrix : e.sacPrix, t = Echange.maintenant();
		if (prix < 0) return;
		if (!e.comptes || e.bourse < prix) { Echange.clic(.6F); return; }
		if (confirme != quoi) { confirme = quoi; demandeA = t; Echange.clic(1.1F); return; }
		if (t - demandeA < 400) return;
		if (demander("acheter", "q", quoi == 1 ? "coffre" : "sac", "k", String.valueOf(quoi == 1 ? e.coffre : e.sac))) { confirme = 0; Echange.clic(1.2F); }
	}

	@Override
	public void tick() {
		age++;
		if (coffre == null) { if (++attente > 60) onClose(); return; }
		if (minecraft.player == null || minecraft.player.containerMenu != coffre) { minecraft.gui.setScreen(null); return; }
		partir();
		lier();
		ItemStack[] l = new ItemStack[PAGE];
		for (int i = 0; i < PAGE; i++) l[i] = i < ouvertes() ? a(i) : ItemStack.EMPTY;
		vus[e.page] = l;
		if (verifie >= 0 && age - verifieA > 8) {
			if (ItemStack.matches(a(verifie), verifieQuoi) && mot() == null) dire(tr(verifie < SAC ? "banque.sacplein" : "banque.pageplein"), false);
			verifie = -1;
		}
		tenu = coffre.getCarried().isEmpty() ? 0 : tenu + 1;
		if (tenu > 12) reposer();
	}
	/** Le serveur a refusé un geste au milieu : ce qui reste à la souris retrouve une case vide. */
	private void reposer() {
		tenu = 0;
		if (depose >= 0 && permis(depose) && a(depose).isEmpty()) { clic(depose, 0, ContainerInput.PICKUP); return; }
		for (int i = 0; i < 36; i++) if (a(SAC + i).isEmpty()) { clic(SAC + i, 0, ContainerInput.PICKUP); return; }
		for (int i = 0; i < ouvertes(); i++) if (a(i).isEmpty()) { clic(i, 0, ContainerInput.PICKUP); return; }
	}
	@Override public void onClose() { if (coffre != null && minecraft.player != null && minecraft.player.containerMenu == coffre) minecraft.player.closeContainer(); else super.onClose(); }

	private int visee() {
		String s = sous();
		return s == null ? -1 : s.startsWith("coffre.") ? Integer.parseInt(s.substring(7)) : s.startsWith("sac.") ? raw(Integer.parseInt(s.substring(4))) : -1;
	}
	@Override boolean ailleurs() { champ = false; confirme = 0; return true; }
	@Override
	public boolean mouseReleased(MouseButtonEvent ev) {
		if (ev.button() == 0 && prise >= 0) { int c = prise, v = visee(); prise = -1; if (v == c) tout(c); else if (v >= 0) glisser(c, v); }
		return true;
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { int c = visee(); if (v != 0 && c >= 0 && permis(c) && !a(c).isEmpty() && prise < 0) envoyer(c, 1, true); return true; }

	@Override protected boolean ecrit() { return champ; }
	private static String plat(String s) { return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).strip(); }
	private void chercher(String s) { cherche = s; cle = plat(s); }
	private boolean trouve(ItemStack s) { return !s.isEmpty() && plat(s.getHoverName().getString()).contains(cle); }
	@Override
	public boolean charTyped(CharacterEvent c) { if (champ && c.codepoint() >= 32 && c.codepoint() != 127 && c.codepoint() != '§' && cherche.length() < 24) chercher(cherche + c.codepointAsString()); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (champ) {
			if (c == GLFW.GLFW_KEY_ESCAPE) { champ = false; chercher(""); }
			else if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) champ = false;
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !cherche.isEmpty()) chercher(cherche.substring(0, cherche.offsetByCodePoints(cherche.length(), -1)));
			return true;
		}
		if (e.pages > 1 && (c == GLFW.GLFW_KEY_LEFT || c == GLFW.GLFW_KEY_RIGHT)) { page(c == GLFW.GLFW_KEY_LEFT ? 0 : 1); return true; }
		return super.keyPressed(k);
	}

	// ------------------------------------------------------------------ dessin

	private @Nullable ItemStack bulle;
	private static String de(String k, Object... a) { return tr("banque." + k, a); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(20)), m = p(18), my = y + p(31);
		bulle = null;
		fenetre(g, x, y, w, h, Decors.OR);
		decor.banque(g, x, y + p(58), w, y + h);
		signe(g, "coffre", x + p(36), my, 24, ORCLAIR);
		texte(g, de("titre", e.nom), GRAND, x + p(60), my, Tera.TITRE);
		signe(g, "croix", x + w - p(30), my, 18, zone("croix", x + w - p(48), my - p(18), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int d = x + w - p(62);
		if (e.comptes) { Forge.bourse(g, d, my, e.bourse); d -= large(tr("forge.pieces", argent(e.bourse)), Suivi.GRAS) + p(60); }
		recherche(g, d - p(230), my - p(18), p(230), p(36));
		filtre(g, d - p(240), my - p(18), p(36));

		int gap = p(14), pw = (w - 2 * m - gap) / 2, py = y + p(62), ph = p(384), sx = x + m + pw + gap;
		coffre(g, x + m, py, pw, ph);
		sac(g, sx, py, pw, ph);
		decor.depot(g, x + m, py, pw, ph);
		int cy = py + ph + gap, ch = p(98);
		achat(g, 1, "coffre", x + m, cy, pw, ch);
		achat(g, 2, "sac", sx, cy, pw, ch);
		String mot = mot();
		centre(g, mot != null ? mot : de("aide"), mot != null ? Suivi.GRAS : Suivi.LETTRE, x + w / 2, y + h - p(23), mot == null ? PALE : motBien() ? VERT : REFUS);

		if (prise >= 0 && !a(prise).isEmpty()) { int k = p(C) - p(4); if (visee() != prise) { g.nextStratum(); objet(g, a(prise), a(prise).getCount(), (int) mx - k / 2, (int) my() - k / 2, k, false); } }
		else if (bulle != null) { Bulles.quete = quete(bulle); g.setTooltipForNextFrame(minecraft.font, bulle, souris(false), souris(true)); Bulles.quete = null; }
	}
	private double my() { return super.my; }

	private void recherche(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean la = zone("cherche", x, y, w, h, () -> { if (!champ) Echange.clic(1.1F); champ = true; }), plein = !cherche.isEmpty();
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(champ ? 2 : 1), champ ? OR : la ? BORD : FIN);
		signe(g, "loupe", x + p(20), y + h / 2, 18, SIGNE);
		int tx = x + p(38), l = 0, n = w - p(38) - p(plein ? 34 : 10);
		if (plein) {
			String s = cherche;
			while (large(s, Suivi.BUT) > n) s = s.substring(s.offsetByCodePoints(0, 1));
			l = texte(g, s, Suivi.BUT, tx, y + h / 2, CLAIR);
			signe(g, "croix", x + w - p(18), y + h / 2, 18, zone("effacer", x + w - p(34), y, p(34), h, () -> { chercher(""); champ = false; Echange.clic(.9F); }) ? CLAIR : DOUX);
		} else if (!champ) coupe(g, de("cherche"), Suivi.BUT, tx, y + h / 2, n, PALE);
		if (champ && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, tx + l + p(2), y + p(9), Suivi.trait(2), h - p(18), SIGNE);
	}

	/** « Quêtes » : n'éclaire plus que les objets de quête. droite : son bord droit. */
	private void filtre(GuiGraphicsExtractor g, int droite, int y, int h) {
		String s = de("quetes");
		int w = large(s, Suivi.BUT) + p(52), x = droite - w;
		boolean oui = filtre || aQuete(), la = zone("quetes", x, y, w, h, () -> { champ = false; if (!filtre && !aQuete()) { Echange.clic(.6F); dire(de("sansquete"), false); return; } filtre = !filtre; Echange.clic(filtre ? 1.2F : .9F); });
		Suivi.rect(g, x, y, w, h, filtre ? 0xC0382E0C : 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(filtre ? 2 : 1), filtre ? Quete.VIF : la && oui ? BORD : FIN);
		signe(g, "quete", x + p(21), y + h / 2, 18, !oui ? GRIS : filtre || la ? Quete.VIF : SIGNE);
		texte(g, s, Suivi.BUT, x + p(38), y + h / 2, !oui ? GRIS : filtre || la ? CLAIR : DOUX);
	}

	private void coffre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		texte(g, de("coffre"), Suivi.GRAS, x + p(16), y + p(21), Tera.TITRE);
		droite(g, de("pris", e.pris, e.cases), Suivi.FIN, x + w - p(16), y + p(21), e.pris >= e.cases ? ORANGE : DOUX);
		int gx = x + p(14), gy = y + p(40), n = ouvertes(), ici = e.page * PAGE;
		for (int i = 0; i < Math.min(PAGE, n); i++) emplacement(g, "coffre." + i, i, gx + i % 9 * p(C), gy + i / 9 * p(C));
		for (int r = Math.max(0, n) / 9; r < 5; r++) {
			int k = ici + r * 9, ry = gy + r * p(C), rw = 9 * p(C) - p(4), rh = p(C) - p(4), mi = ry + rh / 2;
			if (k >= e.casesMax) { for (int i = 0; i < 9; i++) Suivi.rect(g, gx + i * p(C), ry, rh, rh, 0x40060B12); continue; }
			boolean suite = k == e.cases;
			Suivi.rect(g, gx, ry, rw, rh, suite ? 0x90060B12 : 0x60060B12);
			for (int i = 1; i < 9; i++) Suivi.rect(g, gx + i * p(C) - p(2), ry, Suivi.trait(1), rh, 0x30263A50);
			cadre(g, gx, ry, rw, rh, Suivi.trait(1), suite ? LISERE : 0xFF1C2C3D);
			String s = de(suite ? "suivante" : "fermee");
			int l = large(s, Suivi.FIN) + p(28), a = gx + (rw - l) / 2;
			signe(g, "cadenas", a + p(9), mi, 18, suite ? SIGNE : 0xFF4A5A6A);
			texte(g, s, Suivi.FIN, a + p(28), mi, suite ? DOUX : 0xFF5F6F7E);
		}
		if (e.pages < 2) return;
		int bw = p(168), bh = p(32), by = y + h - p(12) - bh;
		for (int q = 0; q < 2; q++) {
			int bx = x + w / 2 + (q == 0 ? -bw - p(5) : p(5)), n0 = q;
			boolean la = zone("page." + q, bx, by, bw, bh, () -> page(n0)), choisie = q == e.page;
			Suivi.rect(g, bx, by, bw, bh, choisie ? 0xFF3A2F18 : la ? 0xFF1A2C3E : 0xFF0E1927);
			cadre(g, bx, by, bw, bh, Suivi.trait(choisie ? 2 : 1), choisie ? OR : la ? BORD : LISERE);
			centre(g, de("rangees", q * 5 + 1, q * 5 + 5), Suivi.BUT, bx + bw / 2, by + bh / 2, choisie ? ORCLAIR : DOUX);
			if (!choisie && filtre && ailleurs > 0) { int t = p(10); Suivi.rect(g, bx + bw - t - p(8), by + (bh - t) / 2, t, t, Quete.VIF); }
			else if (!choisie && !filtre && !cle.isEmpty() && vus[q] != null) for (ItemStack s : vus[q]) if (trouve(s)) { int t = p(10); Suivi.rect(g, bx + bw - t - p(8), by + (bh - t) / 2, t, t, OR); break; }
		}
	}

	private void sac(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		texte(g, de("sac"), Suivi.GRAS, x + p(16), y + p(21), Tera.TITRE);
		if (e.pile > 64) droite(g, de("parcase", e.pile), Suivi.FIN, x + w - p(16), y + p(21), DOUX);
		for (int i = 0; i < 36; i++) { int s = i < 27 ? i + 9 : i - 27; emplacement(g, "sac." + s, raw(s), x + p(14) + i % 9 * p(C), y + p(40) + i / 9 * p(C) + (i >= 27 ? p(8) : 0)); }
		int ly = y + p(40) + 4 * p(C) + p(34), bw = w - p(32);
		boolean trop = e.charge > e.limite;
		texte(g, de(e.total ? "charge.total" : "charge"), Suivi.FIN, x + p(16), ly, DOUX);
		droite(g, de("sur", argent(e.charge), argent(e.limite)), Suivi.GRAS, x + w - p(16), ly, trop ? ORANGE : VERT);
		barre(g, x + p(16), ly + p(18), bw, p(10), e.charge / (double) e.limite, trop ? ORANGE : VERT);
		texte(g, de(trop ? "charge.trop" : "charge.bien"), Suivi.LETTRE, x + p(16), ly + p(46), PALE);
	}

	private void emplacement(GuiGraphicsExtractor g, String nom, int c, int x, int y) {
		int q = p(C) - p(4);
		ItemStack s = a(c);
		boolean la = zone(nom, x, y, q, q, () -> { champ = false; confirme = 0; if (!a(c).isEmpty()) prise = c; }, () -> { champ = false; moitie(c); }), oui = (cle.isEmpty() || trouve(s)) && (!filtre || quete(s) != null);
		Quete quete = quete(s);
		cellule(g, x, y, q, !cle.isEmpty() && oui ? OR : la && (prise >= 0 || !s.isEmpty()) ? BORD : 0xFF263A50, false);
		objet(g, s, s.getCount(), x, y, q, !oui || prise == c && !la);
		if (quete != null && oui && prise != c) quete.marquer(g, x, y, q);
		if (la && !s.isEmpty()) bulle = s;
	}
	/** Un objet dans sa case, son usure et combien. */
	private void objet(GuiGraphicsExtractor g, ItemStack s, int n, int x, int y, int c, boolean eteint) {
		if (s.isEmpty()) return;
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

	private void achat(GuiGraphicsExtractor g, int quoi, String signe, int x, int y, int w, int h) {
		boolean co = quoi == 1;
		long prix = co ? e.coffrePrix : e.sacPrix;
		int mi = y + h / 2, tx = x + p(80);
		panneau(g, x, y, w, h, confirme == quoi ? OR : FIN);
		signe(g, signe, x + p(42), mi, 34, prix < 0 ? GRIS : ORCLAIR);
		int bw = p(164), bh = p(46), bx = x + w - p(16) - bw, by = mi - bh / 2, libre = (prix < 0 ? x + w - p(16) : bx - p(12)) - tx;
		coupe(g, de(co ? "agrandir" : "porter"), Suivi.GRAS, tx, y + p(24), libre, CLAIR);
		if (prix < 0) {
			signe(g, "coche", tx + p(9), y + p(50), 18, VERT);
			coupe(g, de(co ? "fini.coffre" : "fini.sac"), Suivi.FIN, tx + p(26), y + p(50), libre - p(26), VERT);
			return;
		}
		int f = tx + texte(g, co ? de("cases", e.cases) : argent(e.limite), Suivi.FIN, tx, y + p(49), DOUX) + p(16);
		signe(g, "vers", f, y + p(50), 18, SIGNE);
		coupe(g, co ? de("cases", e.cases + 9) : de("memeobjet", argent(e.limite2)), Suivi.FIN, f + p(16), y + p(49), tx + libre - f - p(16), CLAIR);
		boolean ok = e.comptes && e.bourse >= prix;
		piece(g, tx + p(11), y + p(74), 24);
		texte(g, argent(prix), Suivi.GRAS, tx + p(28), y + p(74), ok ? ORCLAIR : REFUS);
		if (!co && e.pile2 > e.pile) droite(g, de("piles", e.pile2), Suivi.FIN, tx + libre, y + p(74), DOUX);
		boolean la = zone("achat." + signe, bx, by, bw, bh, () -> { champ = false; acheter(quoi); });
		bouton(g, !e.comptes ? de("comptes") : !ok ? de("manque", argent(prix - e.bourse)) : confirme == quoi ? de("payer") : de(co ? "ouvrir" : "acheter"), null, bx, by, bw, bh, !ok ? 2 : confirme == quoi ? 1 : 0, la && ok);
	}
}
