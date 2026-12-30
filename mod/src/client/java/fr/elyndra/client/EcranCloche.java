package fr.elyndra.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** « Ce que tu as manqué » : la liste s'ouvre à côté de la cloche. On répond directement ici, et on choisit de ne pas être dérangé. Le jeu continue derrière. */
final class EcranCloche extends Screen {
	private record Bouton(int x, int y, int l, int h, Runnable geste) {}
	private static final int LIGNES = 5, NUIT = 0xF2070D15, BORD = 0xFF4D86B4, PAROLE = 0xFFEEF3F8, DOUX = 0xFFB9CBDB;
	private final List<Bouton> boutons = new ArrayList<>();

	EcranCloche() { super(Component.translatable("elyndra.notifs.titre")); }

	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) {}
	@Override protected void init() { Notifs.vue(); }
	private List<Notifs.Carte> montrees = List.of();
	/** Les nouvelles qu'il vient de lire n'ont plus à attendre ici ; les demandes, si. */
	@Override public void removed() { Notifs.lues(montrees); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		Notifs.vue();
		boutons.clear();
		Suivi.regler();
		int e = Polices.echelle(), l = Math.min(Suivi.p(560), width * e - 2 * Suivi.p(16)), m = Suivi.p(20), b = Suivi.trait(2);
		List<Notifs.Carte> liste = List.copyOf(Notifs.rangees());
		int n = Math.min(LIGNES, liste.size()), ligne = Suivi.p(96), h = Suivi.p(58) + (n == 0 ? Suivi.p(44) : n * ligne) + (liste.size() > n ? Suivi.p(32) : 0) + Suivi.p(62);
		montrees = liste.subList(0, n);
		int[] c = Notifs.place();
		int x = c[2] - Suivi.p(4) - l, y = Math.max(Suivi.p(8), Math.min(c[1] - Suivi.p(5), height * e - h - Suivi.p(8)));
		if (x < Suivi.p(16)) x = Math.max(Suivi.p(16), Math.min(width * e - l - Suivi.p(16), c[3] + Suivi.p(8)));     // pas de place à gauche : à droite
		double mx = sx * e, my = sy * e;
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		Suivi.rect(g, x, y, l, h, NUIT);
		Suivi.encadre(g, x, y, l, h, b, BORD);
		Suivi.ecrire(g, Suivi.suite(Notifs.mot("titre"), Suivi.TITRE), x + m, Suivi.base(y + Suivi.p(30), 0, 25), 0xFFF3D796);
		int yy = y + Suivi.p(58);
		if (n == 0) { Suivi.ecrire(g, Suivi.suite(Notifs.mot("rien"), Suivi.BUT), x + m, Suivi.base(yy + Suivi.p(14), 0, 23), DOUX); yy += Suivi.p(44); }
		for (int i = 0; i < n; i++) {
			Notifs.Carte q = liste.get(i);
			Suivi.rect(g, x + m, yy, l - 2 * m, Suivi.trait(1), 0xFF24394D);
			Notifs.medaille(g, q, x + m + Suivi.p(4), yy + Suivi.p(16), Suivi.p(48));
			int tx = x + m + Suivi.p(48) + Suivi.p(24), bas = Notifs.phrase(g, q, tx, yy + Suivi.p(8), q.info() ? x + l - m - tx : Integer.MAX_VALUE / 4);
			int bx = tx, by = bas + Suivi.p(8);
			if (q.info()) {
				if (!q.detail().isEmpty()) for (String s : Suivi.couper(q.detail(), Suivi.FIN, x + l - m - tx, 1)) Suivi.ecrire(g, Suivi.suite(s, Suivi.FIN), tx, Suivi.base(bas + Suivi.p(13), 0, 21), DOUX);
				yy += ligne;
				continue;
			}
			for (boolean oui : new boolean[] { true, false }) {
				if (!oui && !q.sorte.demande()) continue;                      // « Plus tard » : c'est déjà rangé ici
				String mot = Notifs.mot(oui ? q.sorte.oui() : q.sorte.non());
				int lb = Notifs.largeBouton("", mot), hb = Suivi.p(34);
				Notifs.bouton(g, "", mot, bx, by, oui, mx >= bx && mx < bx + lb && my >= by && my < by + hb);
				boutons.add(new Bouton(bx, by, lb, hb, () -> Notifs.repondre(q, oui)));
				bx += lb + Suivi.p(12);
			}
			String dt = q.detail();
			if (!dt.isEmpty() && bx + Suivi.large(dt, Suivi.FIN) < x + l - m) Suivi.ecrire(g, Suivi.suite(dt, Suivi.FIN), bx, Suivi.base(by + Suivi.p(17), 0, 21), DOUX);
			yy += ligne;
		}
		if (liste.size() > n) { int r = liste.size() - n; Suivi.ecrire(g, Suivi.suite(Notifs.mot(r > 1 ? "attendent" : "attend", r), Suivi.FIN), x + m, Suivi.base(yy + Suivi.p(14), 0, 21), DOUX); yy += Suivi.p(32); }
		// ne pas me déranger
		Suivi.rect(g, x + m, yy, l - 2 * m, Suivi.trait(1), 0xFF24394D);
		boolean oui = Notifs.tranquille();
		int ix = x + m, iy = yy + Suivi.p(19), il = Suivi.p(44), ih = Suivi.p(24), r = Suivi.p(18), bord = (ih - r) / 2;
		Suivi.rect(g, ix, iy, il, ih, oui ? 0xFFC9973A : 0xFF35506A);
		Suivi.rect(g, oui ? ix + il - r - bord : ix + bord, iy + bord, r, r, 0xFFFFFFFF);
		String s = Notifs.mot("tranquille");
		Suivi.ecrire(g, Suivi.suite(s, Suivi.BUT), ix + il + Suivi.p(12), Suivi.base(iy + ih / 2.0, 0, 23), PAROLE);
		boutons.add(new Bouton(ix, iy - Suivi.p(6), il + Suivi.p(16) + (int) Suivi.large(s, Suivi.BUT), ih + Suivi.p(12), () -> Notifs.tranquille(!oui)));
		g.pose().popMatrix();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean deux) {
		if (ev.button() != 0) return true;
		int e = Polices.echelle();
		double x = ev.x() * e, y = ev.y() * e;
		for (Bouton q : boutons) if (x >= q.x && x < q.x + q.l && y >= q.y && y < q.y + q.h) {
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			q.geste.run();
			return true;
		}
		int[] c = Notifs.place();
		if (x >= c[0] && x < c[0] + c[4] && y >= c[1] && y < c[1] + c[4]) onClose();
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent k) {
		if (Notifs.toucheCloche(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}
}
