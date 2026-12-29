package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * La table d'échange façon TERA : les deux offres face à face, son sac en bas, l'accord à droite. C'est la vraie fenêtre du serveur, habillée : fermer celle-ci ferme l'échange.
 * Clic gauche dans le sac : toute la pile ; clic droit ou molette : un de plus. Sur la table, l'inverse.
 */
final class EcranEchange extends FenetreTera {
	private static final int L = 1060, H = 706, C = 58, K = 60;
	/** La fenêtre d'origine, rendue si le serveur ne dit rien. */
	static @Nullable ContainerScreen rendu;

	private final ContainerScreen origine;
	private final ChestMenu menu;
	private int attente;
	private boolean ecrit;
	private long somme;
	private List<ItemStack> vus = new ArrayList<>();
	private long vusPieces, alerte;
	private int vueTable = -1;
	private String retire = "";
	private final boolean[] neufs = new boolean[12];
	private boolean moinsPieces;

	EcranEchange(ContainerScreen c) { super(Component.translatable("elyndra.echange.titre", "")); origine = c; menu = c.getMenu(); }

	private Echange.@Nullable Etat etat() { return Echange.etat; }
	private ItemStack sur(int[] cases, int i) { return menu.getSlot(cases[i]).getItem(); }

	@Override
	public void tick() {
		if (minecraft.player == null || minecraft.player.containerMenu != menu) { minecraft.gui.setScreen(null); return; }
		Echange.Etat e = etat();
		if (e == null && ++attente > 40) { rendu = origine; minecraft.gui.setScreen(origine); return; }
		if (e != null) comparer(e);
	}
	@Override public void removed() { Echange.oublier(); }
	@Override public void onClose() { if (minecraft.player != null) minecraft.player.closeContainer(); else super.onClose(); }

	/** Ce que l'autre propose a changé : on montre quoi. */
	private void comparer(Echange.Etat e) {
		List<ItemStack> l = new ArrayList<>();
		for (int i = 0; i < 12; i++) { ItemStack s = sur(Echange.LUI, i); if (!s.isEmpty()) l.add(s.copy()); }
		boolean neuve = vueTable != e.table();
		if (!neuve && pareil(l, vus) && e.jeRecois() == vusPieces) return;
		if (!neuve) {
			String moins = "", plus = "";
			for (ItemStack s : vus) { int n = combien(vus, s) - combien(l, s); if (n > 0 && moins.isEmpty()) moins = nom(s, n); }
			java.util.Arrays.fill(neufs, false);
			for (int i = 0; i < l.size(); i++) { int n = combien(l, l.get(i)) - combien(vus, l.get(i)); if (n > 0) { neufs[i] = true; if (plus.isEmpty()) plus = nom(l.get(i), n); } }
			moinsPieces = e.jeRecois() != vusPieces;
			retire = !moins.isEmpty() ? Echange.tr("retire", moins) : e.jeRecois() < vusPieces ? Echange.tr("moins", argent(vusPieces), argent(e.jeRecois())) : !plus.isEmpty() ? Echange.tr("ajoute", plus) : Echange.tr("plus", argent(e.jeRecois()));
			alerte = Echange.maintenant() + 4000;
		}
		vueTable = e.table(); vus = l; vusPieces = e.jeRecois();
	}
	private static boolean pareil(List<ItemStack> a, List<ItemStack> b) {
		if (a.size() != b.size()) return false;
		for (int i = 0; i < a.size(); i++) if (!ItemStack.matches(a.get(i), b.get(i))) return false;
		return true;
	}
	private static int combien(List<ItemStack> l, ItemStack s) { int n = 0; for (ItemStack x : l) if (ItemStack.isSameItemSameComponents(x, s)) n += x.getCount(); return n; }
	private static String nom(ItemStack s, int n) { String t = s.getHoverName().getString(); return n > 1 ? n + " x " + t : t; }

	// ------------------------------------------------------------------ gestes

	/** Combien de cette case du sac est sur la table. */
	private int pose(int slot) { Echange.Etat e = etat(); return e == null ? 0 : e.cases().getOrDefault(slot, 0); }
	private void poser(int slot, int n) {
		ItemStack s = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(slot);
		n = Math.clamp(n, 0, s.getCount());
		if (s.isEmpty() || n == pose(slot)) return;
		Echange.taire();
		Echange.table(Echange.POSER, slot, n);
	}
	private int caseDuSac(int i) { Echange.Etat e = etat(); int k = 0; if (e != null) for (int s : e.cases().keySet()) if (k++ == i) return s; return -1; }
	private void enlever(int i, int n) { int s = caseDuSac(i); if (s >= 0) poser(s, n == 0 ? 0 : pose(s) - n); }
	private boolean vide(Echange.Etat e) { return e.cases().isEmpty() && vus.isEmpty() && e.jeDonne() == 0 && e.jeRecois() == 0; }
	private boolean peut(Echange.Etat e) { return !e.moi() && !vide(e) && Echange.maintenant() >= e.pret() && !ecrit; }
	private void accepter() { Echange.Etat e = etat(); if (e != null && peut(e)) { Echange.clic(1.2F); Echange.table(Echange.ACCORD, 0, 0); } }
	private void changerAvis() { Echange.clic(.9F); Echange.table(Echange.AVIS, 0, 0); }
	private void ouvrirSomme() { Echange.Etat e = etat(); if (e == null || e.moi() || !e.pieces()) return; Echange.clic(1); ecrit = true; somme = e.jeDonne(); }
	private void validerSomme() {
		Echange.Etat e = etat();
		if (!ecrit || e == null) return;
		if (somme > e.bourse()) { Echange.clic(.6F); return; }
		ecrit = false;
		Echange.clic(1.2F);
		if (somme != e.jeDonne()) Echange.table(Echange.SOMME, 0, somme);
	}

	@Override boolean ailleurs() { if (ecrit) validerSomme(); return true; }
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		String s = sous();
		if (s == null || v == 0) return true;
		if (s.startsWith("sac.")) { int n = Integer.parseInt(s.substring(4)); poser(n, pose(n) + (v > 0 ? 1 : -1)); }
		else if (s.startsWith("moi.")) { int n = caseDuSac(Integer.parseInt(s.substring(4))); if (n >= 0) poser(n, pose(n) + (v > 0 ? 1 : -1)); }
		return true;
	}
	@Override public boolean charTyped(CharacterEvent c) { if (ecrit && c.codepoint() >= '0' && c.codepoint() <= '9') somme = Echange.chiffre(somme, c.codepoint() - '0'); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (ecrit) {
			if (c == GLFW.GLFW_KEY_ESCAPE) ecrit = false;
			else if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) validerSomme();
			else if (c == GLFW.GLFW_KEY_BACKSPACE || c == GLFW.GLFW_KEY_DELETE) somme = Echange.ecrire(somme, c);
			return true;
		}
		if (minecraft.options.keyInventory.matches(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}

	// ------------------------------------------------------------------ dessin

	private @Nullable ItemStack bulle;

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		Echange.Etat e = etat();
		if (e == null) return;
		if (e.moi() || !e.pieces()) ecrit = false;
		bulle = null;
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(14)), m = p(18);
		boolean deux = e.moi() && e.lui(), change = !deux && alerte != 0 && Echange.maintenant() < alerte && !e.moi() && !e.lui();
		fenetre(g, x, y, w, h, deux ? VERT : change ? ORANGE : BORD);
		signe(g, "echange", x + p(36), y + p(31), 24, ORCLAIR);
		texte(g, Echange.tr("titre", e.sien().nom()), GRAND, x + p(60), y + p(31), Tera.TITRE);
		int cx = x + w - p(30), cy = y + p(31);
		signe(g, "croix", cx, cy, 18, zone("croix", cx - p(18), cy - p(18), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int pw = (w - 2 * m - p(56)) / 2, ph = p(318), py = y + p(62), dx = x + w - m - pw;
		cote(g, x + m, py, pw, ph, true, e, change);
		cote(g, dx, py, pw, ph, false, e, change);
		signe(g, "echange", x + w / 2, py + p(178), 34, deux ? VERT : change ? ORANGE : SIGNE);

		int by = py + ph + p(14), bh = h - (by - y) - m, bw = p(9 * C + 28);
		panneau(g, x + m, by, bw, bh, FIN);
		texte(g, Echange.tr("sac"), Suivi.GRAS, x + m + p(16), by + p(20), Tera.TITRE);
		if (!e.moi()) droite(g, Echange.tr("aide"), Suivi.LETTRE, x + m + bw - p(16), by + p(20), PALE);
		for (int i = 0; i < 36; i++) {
			int slot = i < 27 ? i + 9 : i - 27, qx = x + m + p(14) + i % 9 * p(C), qy = by + p(38) + i / 9 * p(C) + (i >= 27 ? p(8) : 0), q = p(C) - p(4);
			ItemStack s = minecraft.player == null ? ItemStack.EMPTY : minecraft.player.getInventory().getItem(slot);
			int mis = pose(slot), reste = s.getCount() - mis;
			boolean la = zone("sac." + slot, qx, qy, q, q, () -> poser(slot, s.getCount()), () -> poser(slot, pose(slot) + 1));
			cellule(g, qx, qy, q, mis > 0 ? 0xFF6B5423 : la && !s.isEmpty() ? BORD : 0xFF263A50, false);
			lot(g, s, reste, qx, qy, q, reste <= 0);
			if (la && !s.isEmpty()) bulle = s;
		}
		action(g, x + m + bw + p(14), by, w - 2 * m - bw - p(14), bh, e, change);
		if (bulle != null && !ecrit) g.setTooltipForNextFrame(minecraft.font, bulle, souris(false), souris(true));
	}

	/** Un objet dans sa case, et combien. */
	private void lot(GuiGraphicsExtractor g, ItemStack s, int n, int x, int y, int c, boolean parti) {
		if (s.isEmpty()) return;
		int t = p(48);
		g.pose().pushMatrix();
		g.pose().translate(x + (c - t) / 2F, y + (c - t) / 2F);
		g.pose().scale(t / 16F);
		g.fakeItem(s, 0, 0);
		g.pose().popMatrix();
		g.nextStratum();
		if (parti) Suivi.rect(g, x + Suivi.trait(1), y + Suivi.trait(1), c - 2 * Suivi.trait(1), c - 2 * Suivi.trait(1), 0xB80A131E);
		else nombre(g, n, x, y, c);
	}

	private void cote(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean moi, Echange.Etat e, boolean alerte) {
		Echange.Fiche f = moi ? e.mien() : e.sien();
		boolean accord = moi ? e.moi() : e.lui(), change = !moi && alerte;
		int c = accord ? VERT : change ? ORANGE : VOIES[f.voie()], tete = p(66), n = 0;
		panneau(g, x, y, w, h, accord || change ? c : LISERE);
		if (accord) Suivi.encadre(g, x, y, w, h, Suivi.trait(2), c);
		g.fillGradient(x, y, x + w, y + tete, 0x42000000 | c & 0xFFFFFF, 0x06000000 | c & 0xFFFFFF);
		embleme(g, f.voie(), x + p(12), y + p(9), p(48));
		texte(g, f.nom(), Suivi.GRAS, x + p(72), y + p(22), CLAIR);
		texte(g, voie(f.voie(), f.niveau()), Suivi.FIN, x + p(72), y + p(46), VOIES[f.voie()]);
		etiquette(g, Echange.tr(accord ? "accord" : moi ? "toi" : "reflechit"), accord ? "coche" : "attente", x + w - p(14), y + p(33), accord ? VERT : DOUX, accord);
		int[] cases = moi ? Echange.MOI : Echange.LUI;
		int k = p(K), pas = (w - 2 * p(24) - k) / 5;
		for (int i = 0; i < 12; i++) {
			int qx = x + p(24) + i % 6 * pas, qy = y + p(106) + i / 6 * (k + p(10)), j = i;
			ItemStack s = sur(cases, i);
			boolean plein = !s.isEmpty(), neuf = change && neufs[i] && plein, la = moi && !e.moi() && plein ? zone("moi." + i, qx, qy, k, k, () -> enlever(j, 0), () -> enlever(j, 1)) : dessus(qx, qy, k, k);
			if (plein) n++;
			cellule(g, qx, qy, k, la && plein ? BORD : plein ? 0xFF3F627F : 0xFF1C2C3D, false);
			if (neuf) { Suivi.rect(g, qx, qy, k, k, 0x38FFB25E); Suivi.encadre(g, qx, qy, k, k, Suivi.trait(3), ORANGE); }
			lot(g, s, s.getCount(), qx, qy, k, false);
			if (neuf) { int r = p(24), rx = qx + k - r + p(6), ry = qy - p(8); Suivi.rect(g, rx, ry, r, r, 0xFF2A1A08); Suivi.encadre(g, rx, ry, r, r, Suivi.trait(1), ORANGE); signe(g, "alerte", rx + r / 2, ry + r / 2, 18, ORANGE); }
			if (la && plein) bulle = s;
		}
		texte(g, Echange.tr(moi ? "donnes" : "recois"), Suivi.FIN, x + p(24), y + p(86), DOUX);
		droite(g, Echange.tr("sur", n), Suivi.LETTRE, x + w - p(24), y + p(86), PALE);
		if (!e.pieces()) return;
		int ly = y + h - p(62), lh = p(46), lx = x + p(24), lw = w - p(48), bw = p(112), bh = p(30), bx = lx + lw - bw - p(8), by = ly + (lh - bh) / 2;
		boolean ici = moi && ecrit, trop = ici && somme > e.bourse();
		Suivi.rect(g, lx, ly, lw, lh, 0xB0060B12);
		Suivi.encadre(g, lx, ly, lw, lh, Suivi.trait(ici ? 2 : 1), trop ? REFUS : ici ? OR : change && moinsPieces ? ORANGE : FIN);
		if (moi && !e.moi()) zone("pieces", lx, ly, lw, lh, ici ? () -> {} : this::ouvrirSomme);
		piece(g, lx + p(26), ly + lh / 2, 28);
		if (ici) {
			int l = texte(g, argent(somme), Suivi.GRAS, lx + p(50), ly + lh / 2, trop ? REFUS : ORCLAIR);
			if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, lx + p(50) + l + p(4), ly + p(11), Suivi.trait(2), lh - p(22), SIGNE);
			boolean la = zone("ok", bx, by, bw, bh, this::validerSomme);
			bouton(g, Echange.tr(trop ? "trop" : "valider"), null, bx, by, bw, bh, trop ? 2 : 0, la && !trop);
		} else {
			texte(g, Echange.tr("pieces", argent(moi ? e.jeDonne() : e.jeRecois())), Suivi.GRAS, lx + p(50), ly + lh / 2, ORCLAIR);
			if (moi && !e.moi()) bouton(g, Echange.tr("changer"), null, bx, by, bw, bh, 0, zone("changer", bx, by, bw, bh, this::ouvrirSomme));
		}
	}

	/** Où on en est, et les deux boutons. */
	private void action(GuiGraphicsExtractor g, int x, int y, int w, int h, Echange.Etat e, boolean change) {
		boolean deux = e.moi() && e.lui();
		int m = x + w / 2, bx = x + p(20), bw = w - p(40), hb = p(50), by = y + h - p(54) - hb;
		panneau(g, x, y, w, h, deux ? VERT : change ? ORANGE : FIN);
		if (e.pieces()) {
			texte(g, Echange.tr("bourse"), Suivi.FIN, bx, y + p(24), DOUX);
			String b = argent(e.bourse());
			droite(g, b, Suivi.GRAS, x + w - p(20), y + p(24), ORCLAIR);
			piece(g, x + w - p(20) - large(b, Suivi.GRAS) - p(18), y + p(24), 28);
			filet(g, bx, y + p(46), bw);
		}
		if (deux) {
			String t = Echange.tr("dans");
			int n = Math.max(1, e.compte()), l = large(t, Suivi.BUT);
			centre(g, t, Suivi.BUT, m - p(24), y + p(97), CLAIR);
			texte(g, String.valueOf(n), SOMME, m - p(24) + l / 2 + p(14), y + p(95), VERT);
			barre(g, bx, y + p(136), bw, p(10), Math.clamp((n - Math.min(1, (Echange.maintenant() - e.recu()) / 1000.0)) / 3, 0, 1), VERT);
			bouton(g, Echange.tr("avis"), null, bx, by, bw, hb, 0, zone("avis", bx, by, bw, hb, this::changerAvis));
		} else {
			String non = Echange.mot(), a, b, signe = null;
			int c = CLAIR;
			if (non != null) { a = non; b = ""; c = REFUS; signe = "alerte"; }
			else if (change) { a = Echange.tr("change", e.sien().nom()); b = retire; c = ORANGE; signe = "alerte"; }
			else if (e.moi()) { a = Echange.tr("moiaccord"); b = Echange.tr("attend", e.sien().nom()); c = VERT; signe = "coche"; }
			else if (e.lui()) { a = Echange.tr("luiaccord", e.sien().nom()); b = Echange.tr("regarde"); c = VERT; signe = "coche"; }
			else { a = Echange.tr("posez"); b = Echange.tr("rien"); }
			int s = signe == null ? 0 : p(34);
			List<String> l = Suivi.couper(a, Suivi.GRAS, bw - s, 2);
			int tl = 0, ty = y + p(l.size() > 1 ? 74 : 84);
			for (String q : l) tl = Math.max(tl, large(q, Suivi.GRAS));
			if (signe != null) signe(g, signe, m - (tl + s) / 2 + p(12), y + p(84), 24, c);
			for (int i = 0; i < l.size(); i++) texte(g, l.get(i), Suivi.GRAS, m - (tl + s) / 2 + s, ty + i * p(24), c);
			for (String q : Suivi.couper(b, Suivi.FIN, bw, 1)) centre(g, q, Suivi.FIN, m, y + p(118), change ? CLAIR : DOUX);
			if (e.moi()) bouton(g, Echange.tr("avis"), null, bx, by, bw, hb, 0, zone("avis", bx, by, bw, hb, this::changerAvis));
			else {
				boolean oui = peut(e), regarde = !oui && !vide(e) && !ecrit;
				boolean la = zone("accepter", bx, by, bw, hb, this::accepter);
				bouton(g, Echange.tr(regarde ? "bien" : "accepter"), regarde ? null : "coche", bx, by, bw, hb, oui ? 1 : 2, la && oui);
				if (regarde) { int t = Suivi.trait(2); Suivi.rect(g, bx + t, by + hb - t - p(5), (int) ((bw - 2 * t) * Math.clamp(1 - (e.pret() - Echange.maintenant()) / 1500.0, 0, 1)), p(5), ORANGE); }
			}
		}
		String t = Echange.tr("annuler");
		int l = large(t, Suivi.FIN) + p(24);
		centre(g, t, Suivi.FIN, m, y + h - p(27), zone("annuler", m - l / 2, y + h - p(42), l, p(30), this::onClose) ? CLAIR : DOUX);
	}
}
