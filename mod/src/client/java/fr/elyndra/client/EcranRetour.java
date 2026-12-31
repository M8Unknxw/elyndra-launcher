package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/**
 * « Retour » : rentrer chez soi, poser son foyer ici, aller à Velika. Ces deux sorts-là ne servent pas en combat : ils ne sont plus sur la touche des sorts.
 * Le serveur (ElyndraCore, RetourMod) compte les recharges et refait tous ses contrôles : on ne lui envoie que le nom du bouton.
 */
final class EcranRetour extends EcranMenu {
	private static final int FEU = 0xFFFFB15C, EAU = 0xFF7FE0C8;
	/** Un chemin : quand il sera prêt (à notre horloge), sa recharge entière, et combien de temps rester immobile. */
	private record Chemin(long pret, long total, int secondes) {
		long reste() { return Math.max(0, pret - Echange.maintenant()); }
	}
	private boolean pose, sur;
	private int fx, fy, fz;
	private Chemin foyer = new Chemin(0, 1, 15), velika = new Chemin(0, 1, 10);

	EcranRetour(JsonObject d) { super("retour", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		boolean p = oui(d, "pose");
		int x = p ? nombre(d, "x", -30_000_000, 30_000_000) : 0, y = p ? nombre(d, "y", -4096, 4096) : 0, z = p ? nombre(d, "z", -30_000_000, 30_000_000) : 0;
		Chemin f = chemin(d, "foyer"), v = chemin(d, "velika");
		pose = p; fx = x; fy = y; fz = z; foyer = f; velika = v; sur = false;
	}
	private static Chemin chemin(JsonObject d, String k) { return new Chemin(Echange.maintenant() + Math.min(somme(d, k), 86_400_000L), Math.max(1, somme(d, k + "Total")), nombre(d, k + "Secondes", 1, 600)); }

	private void aller(String quoi, Chemin c) { if (c.reste() > 0) Echange.clic(.6F); else if (demander(quoi)) Echange.clic(1.2F); }
	private void poser() {
		if (pose && !sur) { sur = true; taire(); Echange.clic(1); return; }
		if (demander("poser", "sur", pose ? "1" : "0")) { Echange.clic(1.2F); sur = false; }
	}
	@Override public boolean keyPressed(KeyEvent k) { if (Raccourcis.touche(5, k)) { onClose(); return true; } return super.keyPressed(k); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = Math.min(p(820), le - p(40)), h = p(452), x = (le - w) / 2, y = Math.max(p(12), (he - h) / 2), m = p(22), t = p(64);
		fenetre(g, x, y, w, h, SIGNE);
		texte(g, tr("retour"), GRAND, x + m, y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(50), y + p(12), p(40), p(40), this::onClose) ? CLAIR : DOUX);
		filet(g, x + m, y + t, w - 2 * m);
		int cw = (w - 2 * m - p(16)) / 2, cy = y + t + p(16), ch = h - t - p(16) - p(50), vx = x + m + cw + p(16);
		carte(g, x + m, cy, cw, ch, FEU, "elyndra:sort_foyer", tr("retour.foyer"), pose ? tr("retour.lieu", fx, fy, fz) : tr("retour.aucun"));
		carte(g, vx, cy, cw, ch, EAU, "elyndra:sort_rappel", tr("retour.velika"), tr("retour.capitale"));
		int bx = x + m + p(16), bw = cw - p(32), bh = p(46), b2 = cy + ch - p(16) - bh, b1 = b2 - p(10) - bh;
		if (sur) {
			centre(g, tr("retour.deplacer"), Suivi.BUT, x + m + cw / 2, b1 - p(22), CLAIR);
			bouton(g, tr("retour.oui"), "coche", bx, b1, bw, bh, 1, zone("oui", bx, b1, bw, bh, this::poser));
			bouton(g, tr("retour.non"), null, bx, b2, bw, bh, 0, zone("non", bx, b2, bw, bh, () -> { sur = false; Echange.clic(.9F); }));
		} else {
			if (pose) chemin(g, "rentrer", tr("retour.rentrer"), foyer, FEU, bx, b1, bw, bh);
			else for (int i = 0; i < 2; i++) centre(g, tr("retour.premier" + i), Suivi.FIN, x + m + cw / 2, b1 + p(8) + i * p(24), PALE);
			bouton(g, tr("retour.poser"), null, bx, b2, bw, bh, pose ? 0 : 1, zone("poser", bx, b2, bw, bh, this::poser));
		}
		chemin(g, "velika", tr("retour.aller"), velika, EAU, vx + p(16), b2, bw, bh);
		String non = mot();
		centre(g, non != null ? non : tr("retour.immobile"), non != null ? Suivi.BUT : Suivi.FIN, x + w / 2, y + h - p(27), non == null ? PALE : motBien() ? VERT : REFUS);
	}
	private static void carte(GuiGraphicsExtractor g, int x, int y, int w, int h, int c, String image, String titre, String sous) {
		panneau(g, x, y, w, h, LISERE);
		g.fillGradient(x + Suivi.trait(1), y + Suivi.trait(1), x + w - Suivi.trait(1), y + p(120), c & 0xFFFFFF | 0x2E000000, c & 0xFFFFFF);
		Dessins.objet(g, image, x + w / 2, y + p(58), 72, false);
		centre(g, titre, Suivi.GRAS, x + w / 2, y + p(118), CLAIR);
		centre(g, sous, Suivi.FIN, x + w / 2, y + p(144), DOUX);
	}
	/** Le bouton d'un chemin : prêt, ou combien de temps encore, avec sa recharge qui se remplit au-dessus. */
	private void chemin(GuiGraphicsExtractor g, String nom, String mot, Chemin c, int teinte, int x, int y, int w, int h) {
		long r = c.reste();
		boolean s = zone(nom, x, y, w, h, () -> aller(nom, c));
		if (r > 0) { barre(g, x, y - p(14), w, p(6), 1 - r / (double) c.total, teinte); centre(g, tr("retour.recharge"), Suivi.LETTRE, x + w / 2, y - p(30), PALE); }
		else centre(g, tr("retour.secondes", c.secondes), Suivi.LETTRE, x + w / 2, y - p(18), PALE);
		bouton(g, r > 0 ? tr("retour.dans", duree(r)) : mot, null, x, y, w, h, r > 0 ? 2 : 1, s && r <= 0);
	}
	private static String duree(long ms) { long s = (ms + 999) / 1000; return s >= 60 ? s / 60 + " min " + (s % 60 < 10 ? "0" : "") + s % 60 : s + " s"; }
}
