package fr.elyndra.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Montures, dernière monture, retour (foyer et Velika), profil, amis et ville, à gauche de la barre d'objets : chacun sa touche (G, Z, L, C, H et X au départ ; Z est le W d'un clavier français), ou un clic quand la souris est libre.
 * Le serveur (ElyndraCore, BoutonsMod) dit quand les montrer, et ouvre lui-même le menu : on ne lui envoie que le numéro du bouton.
 */
public final class Raccourcis {
	private static final String[] NOMS = { "montures", "profil", "amis", "ville", "derniere", "retour" };
	/** De gauche à droite : la dernière monture est à côté des montures. */
	private static final int[] TOUS = { 0, 4, 5, 1, 2, 3 }, SANS_VILLE = { 0, 4, 5, 1, 2 };
	private static final int OR = 0xFFE0B85C, BORD = 0xFF4D86B4, COTE = 58, PAS = 72;
	private static final KeyMapping[] touches = new KeyMapping[NOMS.length];
	private static final double[] appui = new double[NOMS.length];
	private static boolean montre;
	/** Le serveur dit quand la ville entre en jeu : avant, ni bouton ni touche. */
	private static boolean ville = true;
	private static long image;
	private static int pas;
	private Raccourcis() {}

	static void touches(KeyMapping... k) { System.arraycopy(k, 0, touches, 0, touches.length); }
	/** La touche qui a ouvert une fenêtre la referme (0 montures, 1 profil, 2 amis, 3 ville). */
	static boolean touche(int n, net.minecraft.client.input.KeyEvent k) { return touches[n] != null && touches[n].matches(k); }
	static boolean toucheAmis(net.minecraft.client.input.KeyEvent k) { return touche(2, k); }
	static void recevoir(int oui) { montre = oui == 1 || oui == 2; ville = oui != 2; }
	private static int[] ordre() { return ville || Interface.edite() ? TOUS : SANS_VILLE; }
	static void oublier() { montre = false; ville = true; }
	public static boolean presents() { return montre && Interface.visible("boutons"); }

	static void tic(Minecraft mc) {
		for (int i = 0; i < NOMS.length; i++) {
			boolean oui = false;
			while (touches[i] != null && touches[i].consumeClick()) oui = true;
			if (oui && montre && (i != 3 || ville) && mc.gui.screen() == null && mc.player != null) presser(i);
		}
	}
	/** L ouvrait les succès (ils sont dans le profil) : sur Elyndra, la même touche ouvre « Retour ». Vrai : l'appui est pour nous. */
	public static boolean prendre(KeyMapping autre) {
		if (!montre || touches[5] == null || !touches[5].same(autre)) return false;
		if (Minecraft.getInstance().gui.screen() == null) presser(5);
		while (touches[5].consumeClick()) { }
		return true;
	}
	private static void presser(int i) { if ((i != 3 || ville) && Serveur.bouton(i)) appui[i] = 1; }

	static Interface.Rect zone(double l, double h) {
		Suivi.regler();
		double e = Polices.echelle();
		Minecraft mc = Minecraft.getInstance();
		boolean main = mc.player != null && !mc.player.getOffhandItem().isEmpty() && mc.player.getMainArm() == HumanoidArm.RIGHT;     // la case de la main gauche est là
		double droite = l / 2 - 91 - (main ? 29 : 0) - Suivi.p(20) / e;
		pas = (int) Math.min(Suivi.p(PAS), ((droite - 5) * e - Suivi.p(COTE)) / (ordre().length - 1));                                    // petit écran : ils se serrent
		pas = Math.max(pas, Suivi.p(COTE) / 2);
		double w = (pas * (ordre().length - 1) + Suivi.p(COTE)) / e;
		return new Interface.Rect(Math.max(2, droite - w), h - (Suivi.p(COTE) + Suivi.p(10)) / e, w, Suivi.p(COTE) / e);
	}
	/** Le bouton sous ce point du module, ou -1. */
	private static int dessous(double x, double y) {
		Interface.Rect r = zone(Minecraft.getInstance().getWindow().getGuiScaledWidth(), Minecraft.getInstance().getWindow().getGuiScaledHeight());
		double e = Polices.echelle();
		int[] o = ordre();
		for (int i = 0; i < o.length; i++) if (x >= r.x() + pas * i / e && x < r.x() + (pas * i + Suivi.p(COTE)) / e && y >= r.y() && y < r.y() + r.h()) return o[i];
		return -1;
	}
	static boolean clic(double x, double y) {
		double[] p = montre ? Interface.vers("boutons", x, y) : null;
		int i = p == null ? -1 : dessous(p[0], p[1]);
		if (i < 0) return false;
		presser(i);
		return true;
	}
	/** Pour les essais : le milieu d'un bouton, à l'écran. */
	public static double[] milieu(int n) { Interface.Rect r = Interface.ecran("boutons"); int i = 0; while (ordre()[i] != n) i++; return new double[] { r.x() + r.l() * (pas * i + Suivi.p(COTE) / 2.0) / (pas * (ordre().length - 1) + Suivi.p(COTE)), r.y() + r.h() / 2 }; }

	private static String nom(KeyMapping k) { return k == null || k.isUnbound() ? "" : k.getTranslatedKeyMessage().getString(); }

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.1, (t - image) / 1e9);
		image = t;
		for (int i = 0; i < NOMS.length; i++) appui[i] = Math.max(0, appui[i] - dt / .2);
		Minecraft mc = Minecraft.getInstance();
		if (!montre && !Interface.edite() || mc.player == null || Cinematique.bandes() >= .3) return;
		Suivi.regler();
		boolean souris = SourisLibre.active() || mc.gui.screen() instanceof ChatScreen;
		Interface.poser(g, "boutons", () -> boutons(g, souris ? dessous(Interface.sourisX("boutons"), Interface.sourisY("boutons")) : -1));
	}

	private static void boutons(GuiGraphicsExtractor g, int survol) {
		int e = Polices.echelle(), c = Suivi.p(COTE), b = Suivi.trait(2), demandes = Notifs.demandesAmi();
		Interface.Rect r = zone(g.guiWidth(), g.guiHeight());
		int x0 = (int) Math.round(r.x() * e), y = (int) Math.round(r.y() * e);
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		for (int j = 0; j < ordre().length; j++) {
			int i = ordre()[j];
			boolean vif = i == survol || appui[i] > 0;
			int x = x0 + j * pas, yy = y + (int) Math.round(Suivi.p(4) * Math.sin(appui[i] * Math.PI));
			// ronds : on ne les confond ni avec les objets, ni avec les sorts
			double ra = c / 2.0 / CarteFormes.k();
			CarteFormes.Forme f = CarteFormes.forme("bouton_rond_" + c + vif, 2 * ra + 6, 2 * ra + 6, z -> z.disque(ra + 3, ra + 3, ra + 2.5, 0xD804080D).disque(ra + 3, ra + 3, ra, vif ? OR : BORD).disque(ra + 3, ra + 3, ra - 2.2, q -> CarteFormes.entre(vif ? 0xFF335C82 : 0xFF1B3850, vif ? 0xFF142C44 : 0xFF0A1622, q)));
			CarteFormes.poser(g, f, x + c / 2 - f.l() / 2, yy + c / 2 - f.h() / 2);
			int s = Combat.net(Suivi.p(40)), d = (c - s) / 2;   // pile au centre ; la lettre déborde du coin pour ne pas le couvrir
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/raccourcis/boutons.png"), x + d, yy + d, 0F, i * 16F, s, s, 16, 16, 16, 16 * NOMS.length, 0xFFFFFFFF);
			String k = nom(touches[i]);
			if (!k.isEmpty()) carre(g, k, x + c / 2 - Suivi.p(12), yy - Suivi.p(14), 0xFFF7FAFC, 0xFFCFDAE4, false);
			if (i == 2 && demandes > 0) carre(g, demandes > 9 ? "9+" : String.valueOf(demandes), x + c + Suivi.p(2), yy - Suivi.p(12), 0xFFF3D796, 0xFFE0B85C, true);
			if (i == survol) {
				String m = Component.translatable("elyndra.boutons." + NOMS[i]).getString();
				int w = (int) Math.ceil(Suivi.large(m, Suivi.BUT)) + Suivi.p(28), h = Suivi.p(36), bx = Math.max((int) Math.ceil(Interface.gauche("boutons") * e) + Suivi.p(4), x + c / 2 - w / 2), by = y - Suivi.p(24) - h;
				Suivi.rect(g, bx, by, w, h, 0xE6070D15); Suivi.encadre(g, bx, by, w, h, Suivi.trait(1), 0xFF35506A);
				Suivi.ecrire(g, Suivi.suite(m, Suivi.BUT), bx + Suivi.p(14), Suivi.base(by + h / 2.0, 0, 23), 0xFFEEF3F8);
			}
		}
		g.pose().popMatrix();
	}
	/** Un petit carré clair avec un signe sombre. droite : x est son bord droit. */
	static void carre(GuiGraphicsExtractor g, String s, int x, int y, int haut, int bas, boolean droite) {
		int b = Suivi.trait(2), h = Suivi.p(24), w = Math.max(h, (int) Math.ceil(Suivi.large(s, Suivi.LETTRE)) + Suivi.p(10));
		if (droite) x -= w;
		Suivi.rect(g, x - b, y - b, w + 2 * b, h + 2 * b, 0xFF04080D);
		g.fillGradient(x, y, x + w, y + h, haut, bas);
		Rencontre.lettre(g, s, Suivi.LETTRE, x + (int) Math.round((w - Suivi.large(s, Suivi.LETTRE)) / 2), Suivi.base(y + h / 2.0, 0, 19));
	}
}
