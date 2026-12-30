package fr.elyndra.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import org.jspecify.annotations.Nullable;

/**
 * Un joueur en face : une plaque à côté de lui (pseudo, Voie, niveau, la touche), puis la liste de ce qu'on peut faire ensemble. Elle est tournée dans l'espace ({@link Relief}).
 * S'il attend une réponse, la plaque est verte et la touche accepte.
 *
 * Le serveur (ElyndraPNJ, RencontreMod) dit qui est en face ; on ne lui renvoie qu'un numéro d'action, et il revérifie tout. Un message abîmé est ignoré.
 * Mesures : celles du croquis (1920 de large, taille d'interface 4). Images : outils/rencontre.py.
 */
public final class Rencontre {
	static final int OCTETS_MAX = 256;
	private static final int NUIT = 0xE6070D15, CLAIR = 0xFFEEF3F8, DOUX = 0xFFB9CBDB, OR = 0xFFE0B85C, ORCLAIR = 0xFFFFE7B0, VERT = 0xFF7BE39A, GRIS = 0xFF7F8B97;
	private static final int[] TEINTES = { 0xFFB9CBDB, 0xFFFFB27A, 0xFFCDA6FF, 0xFF8FF0E6, 0xFFA5E88A };
	private static final String[] VOIES = { "aucune", "feu", "necro", "soin", "nature" }, MOTS = { "echanger", "argent", "duel", "groupe", "ami", "profil" };
	private static final int L = 372, H = 74, R = 45, LIGNES = 6, DUEL = 2, GROUPE = 3, AMI = 4, PROFIL = 5, ACCEPTER = 7, OUVERT = 8, VOIR = 9;
	private static final double ANGLE = 17, LOIN = 5.5;

	/** duel : 0 possible, 1 à Velika seulement, 2 trop près d'un donjon. ami : 1 déjà ami, 2 demande déjà envoyée. demande : ce qu'il attend, 0 rien, 1 argent, 2 objets, 3 duel. */
	record Face(UUID id, int voie, int niveau, int duel, boolean groupe, int ami, int demande, String somme, String nom) {}

	private static @Nullable Face face, vue;
	private static double plaque, liste, appui, balance, vert, regard;
	private static final double[] avance = new double[LIGNES];
	private static int choix;
	private static long image;
	private static double gx, gy, largeur = 100, hauteur = 20;
	private static Relief.@Nullable Plan plan;
	private static int ignores;
	/** Pour les essais : un autre personnage que les vrais joueurs. */
	public static @Nullable Entity essai;
	/** Pour filmer : la durée d'une image, au lieu du temps qui passe. */
	public static double pas;

	private Rencontre() {}

	static void oublier() { face = vue = null; plaque = liste = 0; }
	static boolean ouverte() { return Minecraft.getInstance().gui.screen() instanceof EcranRencontre; }
	/** Pour les essais : plaque et liste de 0 à 100, ligne choisie, messages ignorés. */
	public static int[] etat() { return new int[] { (int) Math.round(plaque * 100), (int) Math.round(liste * 100), choix, ignores }; }
	/** Pour les essais : ce qui l'empêche de se montrer. */
	public static String pourquoi() {
		Minecraft mc = Minecraft.getInstance();
		Entity x = qui(mc);
		return "face " + (face != null) + ", vue " + (vue != null) + ", qui " + (x != null) + (x == null || mc.player == null ? "" : ", vivant " + x.isAlive() + ", invisible " + x.isInvisibleTo(mc.player) + ", loin " + x.distanceTo(mc.player)) + ", écran " + mc.gui.screen() + ", bandes " + Cinematique.bandes() + ", images " + images;
	}
	private static int images;
	/** Pour les essais : le milieu d'une ligne, là où elle est vraiment à l'écran (points d'interface). */
	public static double[] ligne(int i) {
		int e = Polices.echelle();
		Interface.Passage q = Interface.passage("joueur");
		double x = q.x() + (gx + Suivi.p(L) / 2.0 / e) * q.s(), y = q.y() + (gy + (Suivi.p(H) + Suivi.p(7) + Suivi.p(R) * (i + .45)) / e) * q.s();
		return plan == null ? new double[] { x, y } : new double[] { plan.px(x), plan.py(x, y) };
	}

	// ------------------------------------------------------------------ messages

	public static void recevoir(byte[] m) {
		try { face = lire(m); if (face != null && (!ouverte() || vue != null && vue.id.equals(face.id))) voir(face); }
		catch (IOException | RuntimeException e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Rencontre : message ignoré ({})", e.toString()); }
	}
	private static void voir(Face f) {
		if (vue == null || !vue.id.equals(f.id)) { plaque = liste = 0; vert = 0; }
		else if (vue.demande != f.demande) vert = 0;
		vue = f;
	}

	private static @Nullable Face lire(byte[] m) throws IOException {
		if (m.length < 2 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != 1) throw new IOException("version");
		int genre = d.readUnsignedByte();
		if (genre == 0 && m.length == 2) return null;
		if (genre != 1) throw new IOException("genre");
		UUID id = new UUID(d.readLong(), d.readLong());
		int voie = d.readUnsignedByte(), niveau = d.readUnsignedShort(), duel = d.readUnsignedByte(), groupe = d.readUnsignedByte(), demande = d.readUnsignedByte();
		String somme = texte(d), nom = texte(d);
		if (d.available() > 0 || demande > 3 || !nom.matches("[\\w.*]{1,20}")) throw new IOException("contenu");
		return new Face(id, voie < VOIES.length ? voie : 0, Math.min(niveau, 999), Math.min(duel, 2), (groupe & 1) == 1, (groupe & 2) != 0 ? 1 : (groupe & 4) != 0 ? 2 : 0, demande, somme.replaceAll("[^\\p{L}\\p{N} .,'◎\u00A0\u202F]", "").replace("◎", mot("pieces")).strip(), nom);
	}
	private static String texte(DataInputStream d) throws IOException {
		byte[] b = new byte[d.readUnsignedByte()];
		d.readFully(b);
		return new String(b, StandardCharsets.UTF_8);
	}

	private static String mot(String k, Object... a) { return Component.translatable("elyndra.rencontre." + k, a).getString(); }

	// ------------------------------------------------------------------ gestes

	private static @Nullable Entity qui(Minecraft mc) { return vue == null || mc.level == null ? null : essai != null ? essai : mc.level.getPlayerByUUID(vue.id); }
	private static boolean pres(Minecraft mc) {
		Entity x = qui(mc);
		return x != null && x.isAlive() && mc.player != null && !x.isInvisibleTo(mc.player) && x.distanceTo(mc.player) < LOIN;
	}

	/** La touche d'échange des mains, avant le jeu. Vrai : elle était pour nous. Accroupi, elle reste le grimoire. */
	public static boolean touche() {
		Minecraft mc = Minecraft.getInstance();
		if (face == null || vue == null || mc.player == null || mc.gui.screen() != null || mc.options.keyShift.isDown() || !Interface.visible("joueur") || !pres(mc)) return false;
		appui = 1;
		if (vue.demande > 0) {
			if (vert > .8) { clic(1.2F); Serveur.rencontrer(vue.demande == 3 && Serveur.saitTroc() ? VOIR : ACCEPTER, vue.id); vert = vue.demande == 3 ? .3 : -5; }   // pas d'accord donné par accident, la demande vient d'arriver
			return true;
		}
		clic(1);
		choix = 0;
		Serveur.rencontrer(OUVERT, vue.id);
		mc.gui.setScreen(new EcranRencontre());
		return true;
	}

	/** Cette personne n'est plus tout près (panneau de l'argent). */
	static boolean parti(UUID id) {
		Minecraft mc = Minecraft.getInstance();
		Entity x = essai != null ? essai : mc.level == null ? null : mc.level.getPlayerByUUID(id);
		return x == null || !x.isAlive() || mc.player == null || x.isInvisibleTo(mc.player) || x.distanceTo(mc.player) > LOIN;
	}
	static void choisir(int i) { if (i >= 0 && i < LIGNES) choix = i; }
	static void bouger(int de) { choix = Math.floorMod(choix + de, LIGNES); }
	private static String refus(int i) { return vue == null ? "" : i == DUEL && vue.duel > 0 ? mot(vue.duel == 1 ? "velika" : "donjon") : i == GROUPE && vue.groupe ? mot("ensemble") : i == AMI && vue.ami == 2 ? mot("envoyee") : i == AMI && vue.ami == 1 ? mot("deja") : ""; }

	/** Fait ce que dit la ligne. Faux : elle est grisée. */
	static boolean faire(int i) {
		choisir(i);
		if (vue == null || !refus(i).isEmpty()) { clic(.6F); return false; }
		clic(1.2F);
		if (i == PROFIL) { var c = Minecraft.getInstance().getConnection(); if (c != null) c.sendCommand("profil " + vue.nom); }   // le menu du jeu ; le serveur décide de ce qu'il montre, le pseudo n'a que des lettres sûres
		else Serveur.rencontrer(i + 1, vue.id);
		return true;
	}
	static int choix() { return choix; }
	/** Il est parti, ou trop loin : la liste se ferme. */
	static boolean fini() { return !pres(Minecraft.getInstance()); }
	private static void clic(float ton) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, ton)); }

	/** La ligne sous ce point de l'écran (points d'interface), -1 : le panneau, -2 : à côté. */
	static int dessous(double x, double y) {
		double a = x, b = y;
		if (plan != null) { double[] q = plan.inverse(x, y); a = q[0]; b = q[1]; }
		Interface.Passage p = Interface.passage("joueur");
		int e = Polices.echelle();
		double px = ((a - p.x()) / p.s() - gx) * e, py = ((b - p.y()) / p.s() - gy) * e, haut = Suivi.p(H) + Suivi.p(7);
		if (px < 0 || px > Suivi.p(L) || py < 0 || py > haut + Suivi.p(R) * LIGNES + Suivi.p(7)) return -2;
		int i = (int) Math.floor((py - haut) / Suivi.p(R));
		return py < haut || i >= LIGNES ? -1 : i;
	}

	// ------------------------------------------------------------------ dessin

	private static double doux(double x) { x = Math.clamp(x, 0, 1); return 1 - Math.pow(1 - x, 3); }
	private static double vers(double v, double but, double pas) { return v < but ? Math.min(but, v + pas) : Math.max(but, v - pas); }
	/** Sa place habituelle : à côté du joueur. Personne en face : au milieu de l'écran, à droite. */
	static Interface.Rect zone(double l, double h) {
		Suivi.regler();
		double e = Polices.echelle();
		if (Interface.edite() || plaque <= 0) return new Interface.Rect(l * .54, h * .2, Suivi.p(L) / e, (Suivi.p(H) + Suivi.p(R) * LIGNES + Suivi.p(14)) / e);
		return new Interface.Rect(gx, gy, largeur, hauteur);
	}
	private static final Face EXEMPLE = new Face(new UUID(0, 0), 2, 26, 0, false, 0, 0, "", "Lunaria");

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		Relief.image();
		images++;
		Minecraft mc = Minecraft.getInstance();
		long t = System.nanoTime();
		double dt = pas > 0 ? pas : image == 0 ? 0 : Math.min(.1, (t - image) / 1e9);
		image = t;
		if (mc.player == null) return;
		boolean ouverte = ouverte(), edite = Interface.edite();
		boolean la = vue != null && (ouverte || face != null && mc.gui.screen() == null) && pres(mc) && Cinematique.bandes() < .3 && !mc.getDebugOverlay().showDebugScreen();
		plaque = vers(plaque, la ? 1 : 0, dt / (la ? .34 : .18));
		liste = vers(liste, ouverte ? 1 : 0, dt / (ouverte ? .42 : .2));
		appui = vers(appui, 0, dt / .18);
		vert = vue != null && vue.demande > 0 && la ? vert + dt : 0;
		for (int i = 0; i < LIGNES; i++) avance[i] = vers(avance[i], ouverte && i == choix ? 1 : 0, dt / .12);
		double tourne = dt <= 0 ? 0 : (mc.player.getYRot() - regard) / dt;
		regard = mc.player.getYRot();
		double but = ouverte ? (.5 - mc.mouseHandler.getScaledXPos(mc.getWindow()) / Math.max(1, mc.getWindow().getGuiScaledWidth())) * 5 : Math.clamp(-tourne * .03, -6, 6);
		balance += (but - balance) * (1 - Math.exp(-dt * 7));
		if (edite) { montrer(g, EXEMPLE, 1, 1, null, 0); return; }
		if (plaque <= .02 || vue == null) { if (plaque <= 0 && !la && face == null) vue = null; return; }
		Entity x = qui(mc);
		if (x != null) montrer(g, vue, plaque, liste, x, delta.getGameTimeDeltaPartialTick(true));
	}

	/** x : la personne à côté de qui se mettre ; nul, à la place de l'exemple. */
	private static void montrer(GuiGraphicsExtractor g, Face f, double plaque, double liste, @Nullable Entity x, float pt) {
		Minecraft mc = Minecraft.getInstance();
		Suivi.regler();
		int e = Polices.echelle(), le = g.guiWidth() * e, he = g.guiHeight() * e, l = Suivi.p(L), haut = Suivi.p(H) + (int) Math.round((Suivi.p(R) * LIGNES + Suivi.p(14)) * doux(liste));
		if (x == null) { Interface.Rect r = zone(g.guiWidth(), g.guiHeight()); gx = r.x(); gy = r.y(); }
		else {
			var cam = mc.gameRenderer.mainCamera();
			var c = cam.position();
			var p = x.getPosition(pt);
			org.joml.Vector3f v = new org.joml.Vector3f((float) (p.x - c.x), (float) (p.y + x.getBbHeight() * .78 - c.y), (float) (p.z - c.z));
			v.mulDirection(cam.getViewRotationMatrix(new org.joml.Matrix4f()));
			double z = -v.z;
			if (z < .3) return;
			double k = he / 2.0 / Math.tan(Math.toRadians(cam.getFov()) / 2), fin = le - l * 1.09 - Suivi.p(16);
			double a = le / 2.0 + (v.x + .52) / z * k + Suivi.p(26), b = he / 2.0 - v.y / z * k - Suivi.p(H) / 2.0, bas = he - Suivi.p(170) - Suivi.p(H) - Suivi.p(R) * LIGNES;
			gx = Math.round(Math.clamp(a, Suivi.p(24), Math.max(Suivi.p(24), fin))) / (double) e;
			gy = Math.round(Math.clamp(b, Suivi.p(24), Math.max(Suivi.p(24), bas))) / (double) e;
		}
		largeur = l / (double) e; hauteur = haut / (double) e;
		boolean relief = Interface.option("joueur", 0);
		double u = doux(plaque);
		Interface.poser(g, "joueur", () -> {
			Interface.Passage q = Interface.passage("joueur");
			double avant = Voile.mettre(Voile.part() * u), glisse = Math.round((1 - u) * -Suivi.p(22)) / (double) e;
			// le bord près de lui ne bouge pas, l'autre vient vers nous ; en s'ouvrant il pivote comme une porte
			double a = ANGLE + (x == null ? 0 : balance) + 42 * (1 - u) + 16 * Math.sin(Math.PI * Math.clamp(liste, 0, 1)) * (1 - doux(liste));
			plan = !relief ? null : Relief.Plan.de(q.x() + (gx + glisse) * q.s(), q.y() + (gy + hauteur * .45) * q.s(), Suivi.p(1000) * q.s() / e, a, 0);
			double point = q.s() / e;
			g.pose().pushMatrix();
			g.pose().translate((float) (gx + glisse), (float) gy);
			g.pose().scale(1F / e);
			Relief.Plan av = Relief.mettre(plan == null ? null : plan.vers(-Suivi.p(26) * point));
			try {
				if (plan != null) for (int i = 0; i < 4; i++) { int o = Suivi.p(4) * i; Suivi.rect(g, Suivi.p(10) - o, Suivi.p(16) - o, l + 2 * o - Suivi.p(4), haut + 2 * o - Suivi.p(8), 0x22000000); }
				Relief.mettre(plan);
				tout(g, f, l, haut, liste, point, x == null);
			} finally { Relief.mettre(av); g.pose().popMatrix(); Voile.mettre(avant); }
		});
	}

	private static void tout(GuiGraphicsExtractor g, Face face, int l, int haut, double liste, double point, boolean exemple) {
		boolean attend = face.demande > 0;
		int t = attend ? VERT : TEINTES[face.voie], h = Suivi.p(H), b = Suivi.trait(3), un = Suivi.trait(1), pt = Suivi.p(13), f = Suivi.trait(2), rvb = t & 0xFFFFFF;
		for (int i = 0; i < pt; i++) Suivi.rect(g, -pt + i, h / 2 - i, 1, 2 * i + 1, NUIT);          // la pointe, vers lui
		Suivi.rect(g, 0, 0, l, haut, NUIT);
		g.fillGradient(0, 0, l, h, 0x3A000000 | rvb, 0x08000000 | rvb);
		// bords adoucis : une ligne penchée ne fait pas d'escalier
		g.fillGradient(0, -f, l, 0, rvb, 0xB0000000 | rvb); g.fillGradient(0, 0, l, f, 0xB0000000 | rvb, rvb);
		g.fillGradient(0, haut - f, l, haut, 0x0035506A, 0xFF35506A); g.fillGradient(0, haut, l, haut + f, 0xFF35506A, 0x0035506A);
		Suivi.rect(g, l - un, 0, un, haut, 0x6035506A);
		Suivi.rect(g, 0, 0, b, h / 2 - pt, t); Suivi.rect(g, 0, h / 2 + pt, b, h - h / 2 - pt, t);
		for (int i = 0; i < pt; i++) { Suivi.rect(g, -pt + i, h / 2 - i - b / 2, b, b, t); Suivi.rect(g, -pt + i, h / 2 + i - b / 2, b, b, t); }

		int c = Suivi.p(52), fin = c > 30 ? 1 : 0, tc = fin + 1;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/groupe/voies" + (fin == 1 ? "" : "_petit") + ".png"), Suivi.p(12), (h - c) / 2, face.voie * 60F * tc, 0F, c, c, 60 * tc, 60 * tc, 300 * tc, 60 * tc, 0xFFFFFFFF);

		// la touche : la vraie, elle s'enfonce quand on appuie
		var touche = Minecraft.getInstance().options.keySwapOffhand;
		String s = touche.isUnbound() ? "" : touche.getTranslatedKeyMessage().getString();
		int k = Suivi.p(40), kl = s.isEmpty() ? 0 : Math.max(k, (int) Math.ceil(Suivi.large(s, Suivi.GRAS)) + Suivi.p(18)), kx = l - kl - Suivi.p(16), tx = Suivi.p(76);
		double place = (liste > .5 || kl == 0 ? l - Suivi.p(12) : kx - Suivi.p(10)) - tx;
		String sous = attend ? face.demande == 3 && !face.somme.isEmpty() ? mot("mise", face.somme) : mot("accepter" + face.demande, face.somme) : face.niveau > 0 ? mot("niveau", mot(VOIES[face.voie]), face.niveau) : mot(VOIES[face.voie]);
		int style = attend ? Suivi.GRAS : Suivi.FIN;
		for (String q : Suivi.couper(face.nom, Suivi.GRAS, place, 1)) Suivi.ecrire(g, Suivi.suite(q, Suivi.GRAS), tx, Suivi.base(Suivi.p(25), 0, 23), CLAIR);
		for (String q : Suivi.couper(sous, style, place, 1)) Suivi.ecrire(g, Suivi.suite(q, style), tx, Suivi.base(Suivi.p(51), 0, 21), t);
		if (liste < .98 && kl > 0) {
			double av = Voile.mettre(Voile.part() * (1 - doux(liste)));
			int ky = (h - k) / 2 + (int) Math.round(Suivi.p(4) * Math.sin(appui * Math.PI)), or = attend ? VERT : OR;
			Suivi.rect(g, kx, ky + Suivi.p(3), kl, k + (int) Math.round(Suivi.p(4) * (1 - appui)) - Suivi.p(3), Suivi.melange(or, 0xFF000000, .55));
			g.fillGradient(kx, ky, kx + kl, ky + k, 0xFFF7FAFC, 0xFFCFDAE4);
			Suivi.encadre(g, kx, ky, kl, k, Suivi.trait(2), or);
			lettre(g, s, Suivi.GRAS, kx + (int) Math.round((kl - Suivi.large(s, Suivi.GRAS)) / 2), Suivi.base(ky + k / 2.0, 0, 23));
			Voile.mettre(av);
		}
		if (liste <= .02) return;
		int y = h + Suivi.p(7), hr = Suivi.p(R), dernier = -1;
		// la ligne choisie se dessine en dernier : elle passe devant ses voisines
		for (int i = 0; i < LIGNES; i++) if (avance[i] > 0 && (dernier < 0 || avance[i] > avance[dernier])) dernier = i;
		if (exemple) dernier = 0;
		for (int i = 0; i < LIGNES; i++) if (i != dernier) ligne(g, i, y + i * hr, hr, l, haut, liste, point, avance[i]);
		if (dernier >= 0) ligne(g, dernier, y + dernier * hr, hr, l, haut, liste, point, exemple ? 1 : avance[dernier]);
	}

	private static void ligne(GuiGraphicsExtractor g, int i, int y, int hr, int l, int haut, double liste, double point, double devant) {
		double q = doux(liste * 1.6 - i * .1);
		if (y + hr > haut + 1 || q <= .02) return;
		String refus = refus(i);
		boolean non = !refus.isEmpty(), dessus = devant > .5, ami = i == AMI && non && vue != null && vue.ami == 1;
		double av = Voile.mettre(Voile.part() * q);
		Relief.Plan base = Relief.plan();
		int un = Suivi.trait(1), hl = hr - Suivi.p(3);
		if (i > 0) Suivi.rect(g, Suivi.p(18), y - Suivi.p(2), l - Suivi.p(36), un, 0x305B8FB8);
		if (devant > 0) {
			double plein = Voile.mettre(Voile.part() * devant);
			if (base != null) {                     // elle avance vers nous, son ombre reste sur le panneau
				Suivi.rect(g, Suivi.p(2), y + Suivi.p(5), l - Suivi.p(2), hr - Suivi.p(2), 0x70000000);
				Relief.mettre(base.vers(Suivi.p(26) * devant * point));
			}
			Suivi.rect(g, Suivi.p(6), y, l - Suivi.p(12), hl, 0xFF141B22);
			Suivi.fond(g, Suivi.p(6), y, l - Suivi.p(12), hl, Suivi.p(40), non ? 0x50405060 : 0xB06B5423);
			Suivi.rect(g, Suivi.p(6), y, Suivi.trait(3), hl, non ? GRIS : OR);
			Voile.mettre(plein);
		}
		int milieu = y + hl / 2, dx = (int) Math.round((1 - q) * -Suivi.p(14)), s = Math.max(8, Suivi.p(32)), si = Suivi.p(26), tx = Suivi.p(66) + dx;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/rencontre/signes_" + Polices.echelle() + ".png"), Suivi.p(24) + dx, milieu - si / 2, (float) (i * s), 0F, si, si, s, s, s * LIGNES, s, ami ? VERT : non ? GRIS : dessus ? ORCLAIR : 0xFF9CC6E6);
		String mot = ami ? refus : mot(MOTS[i]);
		Suivi.ecrire(g, Suivi.suite(mot, Suivi.BUT), tx, Suivi.base(milieu, 0, 23), ami ? VERT : non ? GRIS : CLAIR);
		if (ami) {}
		else if (non) {
			int rx = tx + (int) Math.round(Suivi.large(mot, Suivi.BUT)) + Suivi.p(12);
			for (String z : Suivi.couper(refus, Suivi.FIN, l - Suivi.p(14) - rx, 1)) Suivi.ecrire(g, Suivi.suite(z, Suivi.FIN), rx, Suivi.base(milieu, 0, 21), 0xFFFFA98A);
		} else {
			int w = Suivi.p(24), nx = l - w - Suivi.p(20), ny = milieu - w / 2;
			Suivi.encadre(g, nx, ny, w, w, un, dessus ? OR : 0xFF35506A);
			String n = String.valueOf(i + 1);
			Suivi.ecrire(g, Suivi.suite(n, Suivi.LETTRE), nx + (int) Math.round((w - Suivi.large(n, Suivi.LETTRE)) / 2), Suivi.base(milieu, 0, 19), dessus ? ORCLAIR : DOUX);
		}
		Relief.mettre(base);
		Voile.mettre(av);
	}

	/** En sombre sur une touche claire, sans ombre. */
	static void lettre(GuiGraphicsExtractor g, String s, int police, int x, int base) {
		int e = Polices.echelle();
		g.pose().pushMatrix();
		g.pose().translate(x, base - 7 * e);
		g.pose().scale(e);
		g.text(Minecraft.getInstance().font, Suivi.suite(s, police), 0, 0, 0xFF0A1420, false);
		g.pose().popMatrix();
	}
}
