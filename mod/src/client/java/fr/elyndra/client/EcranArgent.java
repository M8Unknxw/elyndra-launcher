package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Donner ou demander de l'argent, à côté de la personne, un peu tourné comme le menu ({@link Rencontre}). Le serveur vérifie tout, puis ferme le panneau. */
final class EcranArgent extends FenetreTera {
	private static final int L = 420, H = 432;
	private final Echange.Argent a;
	private long somme, clic, attend = -1;
	private boolean demande;

	EcranArgent(Echange.Argent a) { super(Component.translatable("elyndra.echange.argent")); this.a = a; }

	/** La demande est partie : on attend sa réponse. */
	void partie(long n) { attend = n; }
	void refus() { clic = 0; }
	@Override public void tick() { if (Rencontre.parti(a.qui())) onClose(); }
	@Override public void onClose() { if (attend >= 0) Echange.argent(Echange.RENONCER, a.qui(), 0); minecraft.gui.setScreen(null); }

	private long max() { return demande ? a.plafond() : Long.MAX_VALUE; }
	private boolean trop() { return somme > (demande ? a.plafond() : a.bourse()); }
	private void plus(long n) { Echange.clic(1.1F); Echange.taire(); somme = Math.min(max(), somme + n); }
	private void sens(boolean d) { if (demande == d) return; Echange.clic(1); Echange.taire(); demande = d; }
	private void valider() {
		if (attend >= 0 || somme <= 0 || trop() || Echange.maintenant() - clic < 1200) { Echange.clic(.6F); return; }
		clic = Echange.maintenant();
		Echange.clic(1.2F);
		Echange.argent(demande ? Echange.DEMANDER : Echange.DONNER, a.qui(), somme);
	}

	@Override public boolean charTyped(CharacterEvent c) { if (attend < 0 && c.codepoint() >= '0' && c.codepoint() <= '9') { Echange.taire(); somme = Echange.chiffre(somme, c.codepoint() - '0'); } return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (attend >= 0) return super.keyPressed(k);
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) valider();
		else if (c == GLFW.GLFW_KEY_TAB) sens(!demande);
		else if (c == GLFW.GLFW_KEY_BACKSPACE || c == GLFW.GLFW_KEY_DELETE) { Echange.taire(); somme = Echange.ecrire(somme, c); }
		else return super.keyPressed(k);
		return true;
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = attend >= 0 ? p(236) : p(H), x = Math.min(le / 2 + p(196), le - p(L * 1.09) - p(12)), y = Math.max(p(12), Math.min((int) (he * .24), he - p(H) - p(60))), k = Polices.echelle();
		plan = Interface.option("joueur", 0) ? Relief.Plan.de(x / (double) k, (y + h * .45) / k, p(1100) / (double) k, 13 + 30 * (1 - entree()), 0) : null;
		Relief.Plan avant = Relief.mettre(plan);
		try { tout(g, x, y, w, h); } finally { Relief.mettre(avant); }
	}

	private void tout(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Echange.Fiche f = a.fiche();
		int mx = x + p(20), mw = w - p(40), v = VOIES[f.voie()];
		fenetre(g, x, y, w, h, v);
		embleme(g, f.voie(), x + p(14), y + p(12), p(48));
		texte(g, f.nom(), Suivi.GRAS, x + p(74), y + p(25), CLAIR);
		texte(g, voie(f.voie(), f.niveau()), Suivi.FIN, x + p(74), y + p(49), v);
		signe(g, "croix", x + w - p(28), y + p(28), 18, zone("croix", x + w - p(46), y + p(10), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		if (attend >= 0) {
			signe(g, "attente", x + w / 2, y + p(98), 34, ORCLAIR);
			centre(g, Echange.tr("demandes", argent(attend)), Suivi.GRAS, x + w / 2, y + p(132), CLAIR);
			centre(g, Echange.tr("pasrepondu", f.nom()), Suivi.FIN, x + w / 2, y + p(158), DOUX);
			bouton(g, Echange.tr("tomber"), null, mx, y + h - p(58), mw, p(40), 0, zone("tomber", mx, y + h - p(58), mw, p(40), this::onClose));
			return;
		}
		int oy = y + p(76), oh = p(42), ow = mw / 2;
		for (int i = 0; i < 2; i++) {
			boolean d = i == 1, la = demande == d;
			int ox = mx + i * ow;
			boolean s = zone(d ? "demander" : "donner", ox, oy, ow, oh, () -> sens(d));
			if (la) g.fillGradient(ox, oy, ox + ow, oy + oh, 0xFF6B5423, 0xFF33280D); else Suivi.rect(g, ox, oy, ow, oh, s ? 0xB0122030 : 0xB0060B12);
			centre(g, Echange.tr(d ? "demander" : "donner"), la ? Suivi.GRAS : Suivi.BUT, ox + ow / 2, oy + oh / 2, la ? 0xFFFFF3D0 : s ? CLAIR : PALE);
		}
		cadre(g, mx, oy, mw, oh, Suivi.trait(1), LISERE);
		cadre(g, mx + (demande ? ow : 0), oy, ow, oh, Suivi.trait(2), OR);
		String non = Echange.mot();
		boolean trop = trop();
		int sy = oy + oh + p(14), sh = p(76), c = trop ? REFUS : somme == 0 ? PALE : ORCLAIR;
		Suivi.rect(g, mx, sy, mw, sh, 0xD0050A11);
		cadre(g, mx, sy, mw, sh, Suivi.trait(trop ? 2 : 1), trop ? REFUS : BORD);
		piece(g, mx + p(38), sy + sh / 2, 40);
		int l = texte(g, argent(somme), SOMME, mx + p(72), sy + sh / 2, c);
		if (Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, mx + p(72) + l + p(6), sy + p(20), Suivi.trait(2), sh - p(40), SIGNE);
		String u = Echange.tr("unite");
		if (p(72) + l + p(16) + large(u, Suivi.BUT) < mw - p(16)) droite(g, u, Suivi.BUT, mx + mw - p(16), sy + sh / 2, DOUX);
		long[] j = { 10, 100, 1000 };
		int jy = sy + sh + p(10), jw = (mw - 3 * p(8)) / 4;
		for (int i = 0; i < 3; i++) { long n = j[i]; int qx = mx + i * (jw + p(8)); bouton(g, "+ " + argent(n), null, qx, jy, jw, p(38), 0, zone("plus." + n, qx, jy, jw, p(38), () -> plus(n))); }
		int ex = mx + 3 * (jw + p(8));
		bouton(g, Echange.tr("effacer"), null, ex, jy, jw, p(38), 3, zone("effacer", ex, jy, jw, p(38), () -> { Echange.clic(.9F); Echange.taire(); somme = 0; }));
		long reste = demande ? a.bourse() + somme : a.bourse() - somme;
		int ay = jy + p(38) + p(26);
		texte(g, Echange.tr("bourse"), Suivi.FIN, mx, ay, DOUX);
		droite(g, argent(a.bourse()), Suivi.GRAS, mx + mw, ay, CLAIR);
		texte(g, Echange.tr(reste < 0 ? "manque" : demande ? "auras" : "restera"), Suivi.FIN, mx, ay + p(28), reste < 0 ? REFUS : DOUX);
		droite(g, argent(Math.abs(reste)), Suivi.GRAS, mx + mw, ay + p(28), reste < 0 ? REFUS : ORCLAIR);
		int by = ay + p(50), bh = p(48);
		boolean oui = somme > 0 && !trop;
		String t = trop ? Echange.tr(demande ? "plafond" : "pasassez", argent(a.plafond())) : somme == 0 ? Echange.tr("choisis") : Echange.tr(demande ? "demandern" : "donnern", argent(somme));
		bouton(g, t, null, mx, by, mw, bh, oui ? 1 : 2, zone("valider", mx, by, mw, bh, this::valider) && oui);
		centre(g, non != null ? non : Echange.tr(demande ? "devra" : "tout", f.nom()), Suivi.LETTRE, x + w / 2, by + bh + p(18), non != null ? REFUS : PALE);
	}
}
