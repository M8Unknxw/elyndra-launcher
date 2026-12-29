package fr.elyndra.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Le groupe, en haut à gauche : pour chaque compagnon, l'emblème et le nom de sa Voie, son pseudo, son niveau et sa vie. Le chef porte une couronne.
 * Loin, sa distance s'affiche ; sous un quart de sa vie, la barre clignote ; à terre ou déconnecté, tout devient gris.
 * Le serveur (ElyndraCore, GroupeMod) envoie tout sur elyndra:groupe, seulement aux membres. Un message abîmé est ignoré.
 * Les mesures sont celles du croquis (1920 de large, taille d'interface 4). Images : outils/groupe.py.
 */
public final class Groupe {
	static final int OCTETS_MAX = 1024;
	private static final int MAX = 7, X = 14, Y = 156, L = 400, H = 104;
	private static final int CHEF = 1, TERRE = 2, ABSENT = 4, AILLEURS = 8;
	private static final String[] VOIES = { "", "feu", "necro", "soin", "nature" };
	private static final int[] TEINTES = { 0xFFB9CBDB, 0xFFFFB27A, 0xFFCDA6FF, 0xFF8FF0E6, 0xFFA5E88A };
	private static final int CLAIR = 0xFFEEF3F8, OR = 0xFFFFE7B0, GRIS = 0xFFB4B9BF;
	/** Le dégradé d'une barre, de haut en bas : où, et la couleur. */
	private static final double[] ARRETS = { 0, .26, .58, 1 };
	private static final int[] ROUGE = { 0xFFFF9C86, 0xFFF0281B, 0xFFC40F0A, 0xFF7A0504 };

	record Membre(String nom, int voie, int niveau, int etat, int vie, int max, int loin) {
		boolean a(int e) { return (etat & e) != 0; }
		boolean gris() { return (etat & (TERRE | ABSENT)) != 0; }
		double part() { return max <= 0 ? 0 : Math.clamp((double) vie / max, 0, 1); }
	}
	/** Ce qui glisse à l'écran : la barre, la trace claire de ce qu'il vient de perdre, et son arrivée. */
	private static final class Vue { double part = -1, trace, entre; }

	private static List<Membre> membres = List.of();
	private static final Map<String, Vue> vues = new HashMap<>();
	private static boolean exemple, voie = true, chiffres = true, distance = true;
	private static long image;
	private static int ignores;

	private Groupe() {}

	static void oublier() { membres = List.of(); vues.clear(); }
	public static boolean present() { return !membres.isEmpty(); }
	/** Dans l'éditeur, un groupe d'exemple quand il n'y en a pas. */
	static void exemple(boolean oui) { exemple = oui; }
	/** Pour les essais : combien de membres, messages ignorés. */
	public static int[] etat() { return new int[] { membres.size(), ignores }; }
	/** Ce que le cadre occupe, en points d'interface : x, y, largeur, hauteur. */
	static double[] zone() { Suivi.regler(); double e = Polices.echelle(), s = serre(liste().size()); return new double[] { Suivi.p(X) / e, Suivi.p(Y) / e, Suivi.p(L) * s / e, Suivi.p(H) * s * Math.max(1, liste().size()) / e }; }

	private static List<Membre> liste() {
		if (!membres.isEmpty() || !exemple) return membres;
		return List.of(new Membre("Kael", 2, 26, CHEF, 44, 51, 0), new Membre("Mira", 3, 23, 0, 39, 42, 0), new Membre("Orso", 4, 25, 0, 9, 48, 62));
	}

	public static void recevoir(byte[] m) {
		try { membres = lire(m); }
		catch (IOException | RuntimeException e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Groupe : message ignoré ({})", e.toString()); }
	}

	private static List<Membre> lire(byte[] m) throws IOException {
		if (m.length < 2 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != 1) throw new IOException("version");
		int n = d.readUnsignedByte();
		if (n > MAX) throw new IOException("nombre " + n);
		List<Membre> l = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			byte[] b = new byte[d.readUnsignedByte()];
			d.readFully(b);
			String nom = new String(b, StandardCharsets.UTF_8);
			if (!nom.matches("[\\w.*]{1,20}")) throw new IOException("pseudo");
			int v = d.readUnsignedByte(), niveau = d.readUnsignedShort(), etat = d.readUnsignedByte(), vie = d.readUnsignedShort(), max = d.readUnsignedShort(), loin = d.readUnsignedShort();
			l.add(new Membre(nom, v < VOIES.length ? v : 0, Math.min(niveau, 999), etat, Math.min(vie, max), max, loin));
		}
		if (d.available() > 0) throw new IOException("trop long");
		return List.copyOf(l);
	}

	// ------------------------------------------------------------------ dessin

	private static Identifier dessin(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/groupe/" + n + ".png"); }
	private static final Identifier[] CADRES = { dessin("cadre_petit"), dessin("cadre"), dessin("cadre_gris_petit"), dessin("cadre_gris") }, EMBLEMES = { dessin("voies_petit"), dessin("voies"), dessin("voies_gris_petit"), dessin("voies_gris") };
	private static String mot(String k, Object... a) { return Component.translatable("elyndra.groupe." + k, a).getString(); }
	/** Un grand groupe se serre pour ne pas couvrir le tchat. */
	private static double serre(int n) {
		double h = Minecraft.getInstance().getWindow().getGuiScaledHeight() * Polices.echelle() / CarteFormes.k();
		return n == 0 ? 1 : Math.clamp((h - Y - 240) / (n * H), .5, 1);
	}

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.1, (t - image) / 1e9);
		image = t;
		Minecraft mc = Minecraft.getInstance();
		List<Membre> l = liste();
		if (l.isEmpty()) { vues.clear(); return; }
		if (mc.player == null || Cinematique.bandes() >= .3 || CarteDonnees.scene() || mc.getDebugOverlay().showDebugScreen()) return;
		voie = Interface.option("groupe", 0); chiffres = Interface.option("groupe", 1); distance = Interface.option("groupe", 2);
		vues.keySet().removeIf(n -> l.stream().noneMatch(m -> m.nom.equals(n)));
		Suivi.regler();
		Interface.poser(g, "groupe", () -> cadres(g, l, dt, t));
	}
	private static void cadres(GuiGraphicsExtractor g, List<Membre> l, double dt, long t) {
		CarteFormes.pixels(g);
		g.pose().translate(Suivi.p(X), Suivi.p(Y));
		double s = serre(l.size());
		if (s < 1) g.pose().scale((float) s);
		for (int i = 0; i < l.size(); i++) {
			g.pose().pushMatrix();
			g.pose().translate(0, Suivi.p(i * H));
			membre(g, l.get(i), vues.computeIfAbsent(l.get(i).nom, n -> new Vue()), dt, t);
			g.pose().popMatrix();
		}
		CarteFormes.points(g);
	}

	private static int voile(int c, double a) { return (int) Math.round((c >>> 24) * a) << 24 | c & 0xFFFFFF; }

	private static void membre(GuiGraphicsExtractor g, Membre m, Vue v, double dt, long t) {
		if (v.part < 0) v.part = v.trace = m.part();
		v.part += (m.part() - v.part) * (1 - Math.exp(-dt * 14));
		v.trace = v.trace < v.part ? v.part : Math.max(v.part, v.trace - dt * .45);
		v.entre = Math.min(1, v.entre + dt / .3);
		boolean gris = m.gris(), alarme = !gris && m.part() < .25;
		double a = (m.a(ABSENT) ? .6 : 1) * (1 - Math.pow(1 - v.entre, 3));
		if (v.entre < 1) g.pose().translate((float) ((v.entre - 1) * Suivi.p(40)), 0);
		if (a < .03) return;
		// la barre, sous le cadre : son intérieur est percé
		int bx = Suivi.p(80), by = Suivi.p(54), bl = Suivi.p(306), bh = Suivi.p(16);
		barre(g, bx, by, bl, bh, 1, null, voile(gris ? 0xFF101113 : 0xFF160506, a), 0, a);
		if (!gris) {
			if (v.trace > v.part + .002) barre(g, bx, by, bl, bh, v.trace, null, voile(0xFFFFD9B0, a * .75), 0, a);
			barre(g, bx, by, bl, bh, v.part, ROUGE, 0, alarme ? .5 - .5 * Math.cos(t / 1e9 * 2 * Math.PI) : 0, a);
		}
		int fin = Suivi.p(100) > 60 ? 1 : 0, style = (gris ? 2 : 0) + fin, blanc = voile(0xFFFFFFFF, a), tc = fin == 1 ? 2 : 1;
		g.blit(RenderPipelines.GUI_TEXTURED, CADRES[style], 0, 0, 0F, 0F, Suivi.p(400), Suivi.p(100), 400 * tc, 100 * tc, 400 * tc, 100 * tc, blanc);
		int c = Suivi.p(60);
		g.blit(RenderPipelines.GUI_TEXTURED, EMBLEMES[style], Suivi.p(48) - c / 2, Suivi.p(46) - c / 2, m.voie * 60F * tc, 0F, c, c, 60 * tc, 60 * tc, 300 * tc, 60 * tc, blanc);

		int encre = voile(gris ? GRIS : CLAIR, a), x = Suivi.p(98), droite = Suivi.p(388);
		if (m.niveau > 0) ecrire(g, String.valueOf(m.niveau), Suivi.LETTRE, Suivi.p(48), Suivi.base(Suivi.p(87), 0, 19), voile(gris ? GRIS : OR, a), .5);
		if (m.a(CHEF)) { couronne(g, x, Suivi.p(20), voile(gris ? 0xFFC9C9C9 : 0xFFFFD76A, a), voile(gris ? 0xFF222222 : 0xFF3A2205, a)); x += Suivi.p(30); }
		String nom = m.nom, quoi = voie && m.voie > 0 ? mot(VOIES[m.voie]) : "";
		double ln = Suivi.large(nom, Suivi.GRAS), lv = quoi.isEmpty() ? 0 : Suivi.large(quoi, Suivi.FIN) + Suivi.p(9);
		if (x + ln + lv > droite) { quoi = ""; nom = Suivi.couper(nom, Suivi.GRAS, droite - x, 1).get(0); }          // un long pseudo : son emblème dit déjà sa Voie
		int ligne = Suivi.base(Suivi.p(29), 0, 23);
		ecrire(g, nom, Suivi.GRAS, x, ligne, encre, 0);
		if (!quoi.isEmpty()) ecrire(g, quoi, Suivi.FIN, (int) Math.round(x + ln + Suivi.p(9)), ligne, voile(gris ? GRIS : TEINTES[m.voie], a), 0);
		int milieu = Suivi.base(Suivi.p(62), 0, 19);
		if (chiffres && !gris && m.max > 0) ecrire(g, m.vie + " / " + m.max, Suivi.LETTRE, Suivi.p(98), milieu, encre, 0);
		String note = m.a(ABSENT) ? mot("absent") : m.a(TERRE) ? mot("a_terre") : !distance ? "" : m.a(AILLEURS) ? mot("ailleurs") : m.loin > 0 ? mot("metres", m.loin) : "";
		if (!note.isEmpty()) ecrire(g, note, Suivi.LETTRE, Suivi.p(360), milieu, voile(gris ? CLAIR : OR, a), 1);
	}

	/** ou : 0 commence à x, .5 au milieu, 1 finit à x. */
	private static void ecrire(GuiGraphicsExtractor g, String s, int police, int x, int base, int c, double ou) {
		if (c >>> 24 < 8) return;
		Suivi.ecrire(g, Suivi.suite(s, police), ou == 0 ? x : (int) Math.round(x - Suivi.large(s, police) * ou), base, c);
	}

	/** Une barre qui finit en pointe, remplie jusqu'à part. Sans dégradé, elle est unie. */
	private static void barre(GuiGraphicsExtractor g, int x, int y, int l, int h, double part, int[] degrade, int unie, double eclat, double a) {
		int w = (int) Math.round(l * Math.clamp(part, 0, 1)), corps = (int) Math.round(l * .96);
		if (part > 0 && w == 0) w = 1;
		bande(g, x, y, Math.min(w, corps), h, 0, degrade, unie, eclat, a);
		for (int i = corps; i < w; i++) bande(g, x + i, y, 1, h, (int) Math.round(h / 2.0 * (i - corps + 1) / (l - corps + 1)), degrade, unie, eclat, a);
	}
	private static void bande(GuiGraphicsExtractor g, int x, int y, int l, int h, int retrait, int[] c, int unie, double eclat, double a) {
		if (l <= 0 || h - 2 * retrait <= 0) return;
		if (c == null) { g.fill(x, y + retrait, x + l, y + h - retrait, unie); return; }
		for (int i = 0; i < 3; i++) {
			int y0 = (int) Math.round(h * ARRETS[i]), y1 = (int) Math.round(h * ARRETS[i + 1]), p0 = Math.max(y0, retrait), p1 = Math.min(y1, h - retrait);
			if (p1 <= p0) continue;
			int c0 = Suivi.melange(c[i], c[i + 1], (double) (p0 - y0) / (y1 - y0)), c1 = Suivi.melange(c[i], c[i + 1], (double) (p1 - y0) / (y1 - y0));
			g.fillGradient(x, y + p0, x + l, y + p1, voile(Suivi.melange(c0, 0xFFFFD0A0, eclat * .55), a), voile(Suivi.melange(c1, 0xFFFF6A40, eclat * .55), a));
		}
	}

	private static void couronne(GuiGraphicsExtractor g, int x, int y, int c, int bord) {
		CarteFormes.Forme f = CarteFormes.forme("couronne_groupe_" + Integer.toHexString(c & 0xFFFFFF), 26, 22, z -> z.plein(0xFF000000 | bord & 0xFFFFFF, 2.6, 18.6, .8, 2.6, 7.4, 6.6, 13, -.6, 18.6, 6.6, 25.2, 2.6, 23.4, 18.6).plein(0xFF000000 | c & 0xFFFFFF, 4.2, 16.8, 3, 5.8, 8.2, 10.2, 13, 2.6, 17.8, 10.2, 23, 5.8, 21.8, 16.8));
		CarteFormes.poser(g, f, x, y, c >>> 24 << 24 | 0xFFFFFF);
	}
}
