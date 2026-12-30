package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Un duel de magie, à côté de la personne : choisir la mise, attendre sa réponse, ou lire le défi reçu avant d'accepter. Le serveur (EchangeMod) vérifie et prend les mises.
 * On ne sait jamais combien l'autre possède : la limite est sa propre bourse.
 */
final class EcranDuel extends FenetreTera {
	private static final int L = 420;
	private enum Vue { CHOISIR, ATTENDRE, DEFI }

	private final UUID qui;
	private final Echange.Fiche fiche;
	private final long limite;
	private Vue vue;
	private boolean mise;
	private long somme, clic, fin, duree;

	/** Choisir la mise. */
	EcranDuel(UUID qui, Echange.Fiche f, long limite) { super(Component.translatable("elyndra.echange.duel")); this.qui = qui; fiche = f; this.limite = limite; vue = Vue.CHOISIR; }
	/** Le défi reçu. */
	EcranDuel(UUID qui, Echange.Fiche f, long mise, int reste) { this(qui, f, mise); vue = Vue.DEFI; somme = mise; compter(reste); }

	private void compter(int reste) { duree = Math.max(1, reste); fin = Echange.maintenant() + duree; }
	void partie(long n, int reste) { vue = Vue.ATTENDRE; somme = n; compter(reste); }
	void refus() { clic = 0; }
	@Override public void tick() { if (Rencontre.parti(qui) || vue == Vue.DEFI && Echange.maintenant() > fin) minecraft.gui.setScreen(null); }
	/** Fermer un défi n'est pas refuser : il attend encore, sur la plaque et dans les notifications. */
	@Override public void onClose() { if (vue == Vue.ATTENDRE) Echange.argent(Echange.RENONCER, qui, 0); minecraft.gui.setScreen(null); }

	private long enjeu() { return mise ? somme : 0; }
	private boolean trop() { return mise && somme > limite; }
	private void plus(long n) { Echange.clic(1.1F); Echange.taire(); somme = Math.min(limite, somme + n); }
	private void sens(boolean m) { if (mise == m) return; Echange.clic(1); Echange.taire(); mise = m; }
	private void defier() {
		if (trop() || mise && somme == 0 || Echange.maintenant() - clic < 1200) { Echange.clic(.6F); return; }
		clic = Echange.maintenant();
		Echange.clic(1.2F);
		Echange.argent(Echange.DEFIER, qui, enjeu());
	}
	private void repondre(boolean oui) {
		if (Echange.maintenant() - clic < 1200 || oui && fin - Echange.maintenant() > duree - 700) return;                // pas d'accord donné par le clic qui vient d'ouvrir
		clic = Echange.maintenant();
		Echange.clic(oui ? 1.2F : .9F);
		Echange.argent(oui ? Echange.OUI : Echange.NON, qui, somme);
	}

	@Override public boolean charTyped(CharacterEvent c) { if (vue == Vue.CHOISIR && c.codepoint() >= '0' && c.codepoint() <= '9') { Echange.taire(); if (!mise) { mise = true; somme = 0; } somme = Echange.chiffre(somme, c.codepoint() - '0'); } return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (vue != Vue.CHOISIR) return super.keyPressed(k);
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) defier();
		else if (c == GLFW.GLFW_KEY_TAB) sens(!mise);
		else if (mise && (c == GLFW.GLFW_KEY_BACKSPACE || c == GLFW.GLFW_KEY_DELETE)) { Echange.taire(); somme = Echange.ecrire(somme, c); }
		else return super.keyPressed(k);
		return true;
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(vue == Vue.ATTENDRE ? 286 : vue == Vue.DEFI ? somme > 0 ? 446 : 362 : mise ? 444 : 424), x = Math.min(le / 2 + p(196), le - p(L * 1.09) - p(12)), y = Math.max(p(12), Math.min((int) (he * .24), he - p(446) - p(60))), k = Polices.echelle();
		plan = Interface.option("joueur", 0) ? Relief.Plan.de(x / (double) k, (y + h * .45) / k, p(1100) / (double) k, 13 + 30 * (1 - entree()), 0) : null;
		Relief.Plan avant = Relief.mettre(plan);
		try {
			int v = VOIES[fiche.voie()];
			fenetre(g, x, y, w, h, v);
			embleme(g, fiche.voie(), x + p(14), y + p(12), p(48));
			texte(g, fiche.nom(), Suivi.GRAS, x + p(74), y + p(25), CLAIR);
			texte(g, voie(fiche.voie(), fiche.niveau()), Suivi.FIN, x + p(74), y + p(49), v);
			signe(g, "croix", x + w - p(28), y + p(28), 18, zone("croix", x + w - p(46), y + p(10), p(36), p(36), this::onClose) ? CLAIR : DOUX);
			switch (vue) { case CHOISIR -> choisir(g, x, y, w, h); case ATTENDRE -> attendre(g, x, y, w, h); case DEFI -> defi(g, x, y, w, h); }
		} finally { Relief.mettre(avant); }
	}

	/** Les règles, en trois lignes. */
	private static void regles(GuiGraphicsExtractor g, int x, int y, String... s) { for (int i = 0; i < s.length; i++) { signe(g, "coche", x + p(9), y + i * p(30), 18, VERT); texte(g, Echange.tr(s[i]), Suivi.FIN, x + p(30), y + i * p(30), CLAIR); } }

	private void choisir(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean trop = trop();
		int mx = x + p(20), mw = w - p(40), oy = y + p(76), oh = p(42), ow = mw / 2, m = x + w / 2;
		for (int i = 0; i < 2; i++) {
			boolean d = i == 1, la = mise == d;
			int ox = mx + i * ow;
			boolean s = zone(d ? "avec" : "sans", ox, oy, ow, oh, () -> sens(d));
			if (la) g.fillGradient(ox, oy, ox + ow, oy + oh, 0xFF6B5423, 0xFF33280D); else Suivi.rect(g, ox, oy, ow, oh, s ? 0xB0122030 : 0xB0060B12);
			centre(g, Echange.tr(d ? "avecmise" : "sansmise"), la ? Suivi.GRAS : Suivi.BUT, ox + ow / 2, oy + oh / 2, la ? 0xFFFFF3D0 : s ? CLAIR : PALE);
		}
		cadre(g, mx, oy, mw, oh, Suivi.trait(1), LISERE);
		cadre(g, mx + (mise ? ow : 0), oy, ow, oh, Suivi.trait(2), OR);
		int sy = oy + oh + p(14), by = y + h - p(90), bh = p(48);
		String non = Echange.mot(), sous;
		if (!mise) {
			Dessins.objet(g, "elyndra:rc_duel", mx + p(28), sy + p(30), 48, false);
			texte(g, Echange.tr("duel"), GRAND, mx + p(66), sy + p(19), Tera.TITRE);
			texte(g, Echange.tr("honneur"), Suivi.FIN, mx + p(66), sy + p(48), DOUX);
			filet(g, mx, sy + p(74), mw);
			regles(g, mx + p(6), sy + p(98), "regle1", "regle2", "regle3");
			bouton(g, Echange.tr("defier", fiche.nom()), null, mx, by, mw, bh, 1, zone("defier", mx, by, mw, bh, this::defier));
			sous = Echange.tr("devra", fiche.nom());
		} else {
			int sh = p(76), c = trop ? REFUS : somme == 0 ? PALE : ORCLAIR;
			Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
			cadre(g, mx, sy, mw, sh, Suivi.trait(trop ? 2 : 1), trop ? REFUS : BORD);
			piece(g, mx + p(38), sy + sh / 2, 40);
			int l = texte(g, argent(somme), SOMME, mx + p(72), sy + sh / 2, c);
			if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, mx + p(72) + l + p(6), sy + p(20), Suivi.trait(2), sh - p(40), SIGNE);
			String u = Echange.tr("chacun");
			if (p(72) + l + p(16) + large(u, Suivi.BUT) < mw - p(16)) droite(g, u, Suivi.BUT, mx + mw - p(16), sy + sh / 2, DOUX);
			int jy = sy + sh + p(10), jw = (mw - 3 * p(8)) / 4, ay = jy + p(38) + p(28), ex = mx + 3 * (jw + p(8));
			long[] j = { 10, 100, 1000 };
			for (int i = 0; i < 3; i++) { long n = j[i]; int qx = mx + i * (jw + p(8)); bouton(g, "+ " + argent(n), null, qx, jy, jw, p(38), 0, zone("plus." + n, qx, jy, jw, p(38), () -> plus(n))); }
			bouton(g, Echange.tr("effacer"), null, ex, jy, jw, p(38), 3, zone("effacer", ex, jy, jw, p(38), () -> { Echange.clic(.9F); Echange.taire(); somme = 0; }));
			texte(g, Echange.tr("gagnant"), Suivi.FIN, mx, ay, trop ? PALE : CLAIR);
			droite(g, trop ? "-" : argent(2 * somme), Suivi.GRAS, mx + mw, ay, trop ? PALE : ORCLAIR);
			texte(g, Echange.tr("jusqua"), Suivi.FIN, mx, ay + p(30), trop ? REFUS : DOUX);
			droite(g, argent(limite), Suivi.GRAS, mx + mw, ay + p(30), trop ? REFUS : CLAIR);
			boolean oui = !trop && somme > 0;
			bouton(g, trop ? Echange.tr("trophaut") : somme == 0 ? Echange.tr("choisis") : Echange.tr("defierpour", argent(somme)), null, mx, by, mw, bh, oui ? 1 : 2, zone("defier", mx, by, mw, bh, this::defier) && oui);
			sous = trop ? Echange.tr("pluspetite") : Echange.tr("rienpris", fiche.nom());
		}
		centre(g, non != null ? non : sous, Suivi.LETTRE, m, by + bh + p(18), non != null ? REFUS : PALE);
	}

	private void temps(GuiGraphicsExtractor g, int x, int y, int w) {
		long r = Math.max(0, fin - Echange.maintenant());
		barre(g, x, y, w, p(8), r / (double) duree, SIGNE);
		int s = (int) Math.ceil(r / 1000.0);
		centre(g, Echange.tr(s > 1 ? "secondes" : "seconde", s), Suivi.LETTRE, x + w / 2, y + p(24), PALE);
	}

	private void attendre(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = x + w / 2, mx = x + p(20), mw = w - p(40);
		signe(g, "attente", m, y + p(88), 34, ORCLAIR);
		String t = somme > 0 ? Echange.tr("tudefies", fiche.nom(), argent(somme)) : Echange.tr("tudefieshonneur", fiche.nom());
		centre(g, t, large(t, Suivi.GRAS) > mw ? Suivi.BUT : Suivi.GRAS, m, y + p(118), CLAIR);
		centre(g, Echange.tr("pasrepondu", fiche.nom()), Suivi.FIN, m, y + p(145), DOUX);
		temps(g, mx, y + p(168), mw);
		bouton(g, Echange.tr("tomber"), null, mx, y + h - p(60), mw, p(40), 0, zone("tomber", mx, y + h - p(60), mw, p(40), this::onClose));
	}

	private void defi(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int mx = x + p(20), mw = w - p(40), sy = y + p(78), sh = p(84);
		Dessins.objet(g, "elyndra:rc_duel", mx + p(26), sy + p(22), 48, false);
		texte(g, Echange.tr("tedefie"), Suivi.GRAS, mx + p(62), sy + p(22), Tera.TITRE);
		sy += p(54);
		if (somme > 0) {
			Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
			cadre(g, mx, sy, mw, sh, Suivi.trait(1), LISERE);
			texte(g, Echange.tr("chacunmet"), Suivi.FIN, mx + p(16), sy + p(25), DOUX);
			droite(g, Echange.tr("pieces", argent(somme)), Suivi.GRAS, mx + mw - p(16), sy + p(25), CLAIR);
			texte(g, Echange.tr("gagnant"), Suivi.FIN, mx + p(16), sy + p(58), DOUX);
			String t = Echange.tr("pieces", argent(2 * somme));
			droite(g, t, Suivi.GRAS, mx + mw - p(16), sy + p(58), ORCLAIR);
			piece(g, mx + mw - p(16) - large(t, Suivi.GRAS) - p(18), sy + p(58), 28);
			sy += sh;
		}
		regles(g, mx + p(6), sy + p(26), "regle1", "regle2", somme > 0 ? "egalite" : "regle3");
		int by = y + h - p(112), bw = (mw - p(12)) / 2, nx = mx + bw + p(12), nw = mw - bw - p(12);
		bouton(g, Echange.tr("accepterduel"), "coche", mx, by, bw, p(48), 1, zone("oui", mx, by, bw, p(48), () -> repondre(true)));
		bouton(g, Echange.tr("refuser"), null, nx, by, nw, p(48), 0, zone("non", nx, by, nw, p(48), () -> repondre(false)));
		temps(g, mx, by + p(64), mw);
	}
}
