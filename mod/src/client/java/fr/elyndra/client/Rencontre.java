package fr.elyndra.client;

import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/** CROQUIS (29/12), jamais livré tel quel : la plaque à côté d'un joueur qu'on regarde, et la liste de ce qu'on peut faire avec lui. */
public final class Rencontre {
	private static final int NUIT = 0xE6070D15, CLAIR = 0xFFEEF3F8, DOUX = 0xFFB9CBDB, OR = 0xFFE0B85C, ORCLAIR = 0xFFFFE7B0, BORD = 0xFF4D86B4, VERT = 0xFF7BE39A, GRIS = 0xFF7F8B97;
	private static final int[] TEINTES = { 0xFFB9CBDB, 0xFFFFB27A, 0xFFCDA6FF, 0xFF8FF0E6, 0xFFA5E88A };
	private static final String[] VOIES = { "Elin éveillé", "Pyromancien", "Nécromancien", "Guérisseur", "Druide" };
	private static final String[] MOTS = { "Échanger", "Argent", "Duel", "Inviter en groupe", "Ajouter en ami", "Voir son profil" };
	private static final int L = 372, H = 74, R = 45;

	public static @Nullable Entity cible;
	public static String nom = "", demande = "", detail = "";
	public static int voie, niveau, choix;
	public static boolean duelIci = true;
	/** 0 à 1 : la plaque arrive ; la liste s'ouvre ; la touche s'enfonce. */
	public static double plaque, liste, appui, choixDoux;
	/** L'inclinaison, en degrés, et le petit balancement quand on tourne la tête. */
	public static double angle = 17, balance;
	private static double gx, gy;

	private Rencontre() {}

	private static double doux(double x) { x = Math.clamp(x, 0, 1); return 1 - Math.pow(1 - x, 3); }

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		Relief.image();
		Minecraft mc = Minecraft.getInstance();
		if (cible == null || mc.player == null || plaque <= .02) return;
		Suivi.regler();
		int e = Polices.echelle(), le = mc.getWindow().getWidth(), he = mc.getWindow().getHeight();
		var cam = mc.gameRenderer.mainCamera();
		var c = cam.position();
		float pt = delta.getGameTimeDeltaPartialTick(true);
		var p = cible.getPosition(pt);
		org.joml.Vector3f v = new org.joml.Vector3f((float) (p.x - c.x), (float) (p.y + cible.getBbHeight() * .78 - c.y), (float) (p.z - c.z));
		v.mulDirection(cam.getViewRotationMatrix(new org.joml.Matrix4f()));
		double z = -v.z;
		if (z < .3) return;
		double f = he / 2.0 / Math.tan(Math.toRadians(cam.getFov()) / 2);
		double x = le / 2.0 + (v.x + .52) / z * f + Suivi.p(26), y = he / 2.0 - v.y / z * f - Suivi.p(H) / 2.0;
		int l = Suivi.p(L), haut = Suivi.p(H) + (int) Math.round((Suivi.p(R) * MOTS.length + Suivi.p(14)) * doux(liste));
		gx = Math.min(x, le - l - Suivi.p(24));
		gy = Math.clamp(y, Suivi.p(24), Math.max(Suivi.p(24), he - Suivi.p(190) - Suivi.p(H) - Suivi.p(R) * MOTS.length));
		double u = doux(plaque), avant = Voile.mettre(Voile.part() * u);
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		g.pose().translate((float) Math.round(gx - (1 - u) * Suivi.p(22)), (float) Math.round(gy));
		// le bord près de lui ne bouge pas, l'autre vient vers nous ; en s'ouvrant il pivote comme une porte
		double ouvre = 1 - doux(liste), a = angle == 0 ? 0 : angle + balance + 42 * (1 - u) + 16 * Math.sin(Math.PI * Math.clamp(liste, 0, 1)) * ouvre;
		Relief.Plan p0 = a == 0 ? null : Relief.Plan.de(gx / e, (gy + haut * .45) / e, Suivi.p(1000) / (double) e, a, 0), av = Relief.mettre(p0 == null ? null : p0.vers(-Suivi.p(26) / (double) e));
		if (p0 != null) for (int i = 0; i < 4; i++) { int q = Suivi.p(4) * i; Suivi.rect(g, Suivi.p(10) - q, Suivi.p(16) - q, l + 2 * q - Suivi.p(4), haut + 2 * q - Suivi.p(8), 0x22000000); }
		Relief.mettre(p0);
		tout(g, l, haut);
		Relief.mettre(av);
		g.pose().popMatrix();
		Voile.mettre(avant);
	}

	private static void tout(GuiGraphicsExtractor g, int l, int haut) {
		boolean attend = !demande.isEmpty();
		int t = attend ? VERT : TEINTES[voie], h = Suivi.p(H), b = Suivi.trait(3), un = Suivi.trait(1);
		// la pointe, vers lui
		int pt = Suivi.p(13);
		for (int i = 0; i < pt; i++) Suivi.rect(g, -pt + i, h / 2 - i, 1, 2 * i + 1, NUIT);
		Suivi.rect(g, 0, 0, l, haut, NUIT);
		g.fillGradient(0, 0, l, h, 0x3A000000 | t & 0xFFFFFF, 0x08000000 | t & 0xFFFFFF);
		// bords adoucis : une ligne penchée ne fait pas d'escalier
		int f = Suivi.trait(2);
		g.fillGradient(0, -f, l, 0, t & 0xFFFFFF, 0xB0000000 | t & 0xFFFFFF); g.fillGradient(0, 0, l, f, 0xB0000000 | t & 0xFFFFFF, t & 0xFFFFFF);
		g.fillGradient(0, haut - f, l, haut, 0x0035506A, 0xFF35506A); g.fillGradient(0, haut, l, haut + f, 0xFF35506A, 0x0035506A);
		Suivi.rect(g, l - un, 0, un, haut, 0x6035506A);
		Suivi.rect(g, 0, 0, b, h / 2 - pt, t); Suivi.rect(g, 0, h / 2 + pt, b, h - h / 2 - pt, t);
		for (int i = 0; i < pt; i++) { Suivi.rect(g, -pt + i, h / 2 - i - b / 2, b, b, t); Suivi.rect(g, -pt + i, h / 2 + i - b / 2, b, b, t); }

		int c = Suivi.p(52), fin = c > 30 ? 1 : 0, tc = fin + 1;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/groupe/voies" + (fin == 1 ? "" : "_petit") + ".png"), Suivi.p(12), (h - c) / 2, voie * 60F * tc, 0F, c, c, 60 * tc, 60 * tc, 300 * tc, 60 * tc, 0xFFFFFFFF);
		int tx = Suivi.p(76);
		Suivi.ecrire(g, Suivi.suite(nom, Suivi.GRAS), tx, Suivi.base(Suivi.p(25), 0, 23), CLAIR);
		Suivi.ecrire(g, Suivi.suite(attend ? demande : VOIES[voie] + ", niveau " + niveau, attend ? Suivi.GRAS : Suivi.FIN), tx, Suivi.base(Suivi.p(51), 0, 21), t);

		// la touche : s'enfonce quand on appuie
		int k = Suivi.p(40), kx = l - k - Suivi.p(16), ky = (h - k) / 2 + (int) Math.round(Suivi.p(4) * appui), or = attend ? VERT : OR;
		if (liste < .98) {
			double av = Voile.mettre(Voile.part() * (1 - doux(liste)));
			Suivi.rect(g, kx, ky + Suivi.p(3), k, k + (int) Math.round(Suivi.p(4) * (1 - appui)) - Suivi.p(3), Suivi.melange(or, 0xFF000000, .55));
			g.fillGradient(kx, ky, kx + k, ky + k, 0xFFF7FAFC, 0xFFCFDAE4);
			Suivi.encadre(g, kx, ky, k, k, Suivi.trait(2), or);
			lettre(g, "F", kx + (int) Math.round((k - Suivi.large("F", Suivi.GRAS)) / 2), Suivi.base(ky + k / 2.0, 0, 23));
			Voile.mettre(av);
		}
		if (liste <= .02) return;
		double o = doux(liste);
		int y = h + Suivi.p(7), hr = Suivi.p(R);
		for (int i = 0; i < MOTS.length; i++) {
			double q = doux((liste * 1.6 - i * .1));
			if (y + hr > haut + 1 || q <= .02) break;
			boolean non = i == 2 && !duelIci, dessus = i == choix;
			double av = Voile.mettre(Voile.part() * q);
			Relief.Plan base = Relief.plan();
			if (dessus && base != null) {                     // la ligne choisie avance vers nous, son ombre reste sur le panneau
				Suivi.rect(g, Suivi.p(2), y + Suivi.p(5), l - Suivi.p(2), hr - Suivi.p(2), 0x70000000);
				Relief.mettre(base.vers(Suivi.p(26) * choixDoux / Polices.echelle()));
				Suivi.rect(g, Suivi.p(6), y, l - Suivi.p(12), hr - Suivi.p(3), 0xFF141B22);
			}
			if (dessus) {
				Suivi.fond(g, Suivi.p(6), y, l - Suivi.p(12), hr - Suivi.p(3), Suivi.p(40), non ? 0x50405060 : 0xB06B5423);
				Suivi.rect(g, Suivi.p(6), y, Suivi.trait(3), hr - Suivi.p(3), non ? GRIS : OR);
			} else if (i > 0) Suivi.rect(g, Suivi.p(18), y - Suivi.p(2), l - Suivi.p(36), un, 0x305B8FB8);
			int milieu = y + (hr - Suivi.p(3)) / 2, dx = (int) Math.round((1 - q) * -Suivi.p(14)), s = Math.max(8, Suivi.p(32)), si = Suivi.p(26);
			g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/rencontre/signes_" + Polices.echelle() + ".png"), Suivi.p(24) + dx, milieu - si / 2, (float) (i * s), 0F, si, si, s, s, s * MOTS.length, s, non ? GRIS : dessus ? ORCLAIR : 0xFF9CC6E6);
			Suivi.ecrire(g, Suivi.suite(MOTS[i], Suivi.BUT), Suivi.p(66) + dx, Suivi.base(milieu, 0, 23), non ? GRIS : CLAIR);
			if (non) Suivi.ecrire(g, Suivi.suite("à Velika seulement", Suivi.FIN), Suivi.p(66) + (int) Math.round(Suivi.large(MOTS[i], Suivi.BUT)) + Suivi.p(12), Suivi.base(milieu, 0, 21), 0xFFFFA98A);
			else {
				int w = Suivi.p(24), nx = l - w - Suivi.p(20), ny = milieu - w / 2;
				Suivi.encadre(g, nx, ny, w, w, un, dessus ? OR : 0xFF35506A);
				String n = String.valueOf(i + 1);
				Suivi.ecrire(g, Suivi.suite(n, Suivi.LETTRE), nx + (int) Math.round((w - Suivi.large(n, Suivi.LETTRE)) / 2), Suivi.base(milieu, 0, 19), dessus ? ORCLAIR : DOUX);
			}
			Relief.mettre(base);
			Voile.mettre(av);
			y += hr;
		}
	}
	private static void lettre(GuiGraphicsExtractor g, String s, int x, int base) {
		int e = Polices.echelle();
		g.pose().pushMatrix();
		g.pose().translate(x, base - 7 * e);
		g.pose().scale(e);
		g.text(Minecraft.getInstance().font, Suivi.suite(s, Suivi.GRAS), 0, 0, 0xFF0A1420, false);
		g.pose().popMatrix();
	}
}
