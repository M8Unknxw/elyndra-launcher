package fr.elyndra.client;

import static fr.elyndra.client.CarteDessin.*;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/**
 * La fête des votes, en haut de l'écran : la barre du serveur (50 votes), les cinq losanges jusqu'à la Grande Fête (250), et le dragon dans son nid, au milieu.
 * VERSION D'ESSAI : rien ne vient encore du serveur. La commande /essaivote joue chaque scène sur l'écran du joueur, sans toucher aux vrais votes.
 * Les mesures sont celles du croquis (1920 de large, taille d'interface 4), voir {@link CarteFormes#k}.
 */
public final class Votes {
	private static final int JEU = 0, COMPTE = 1, DEBUT = 2;
	private static final double SERIE = 20, DEBUT_DUREE = 7, TITRE_DUREE = 3.5;   // secondes. La vraie série durera 90 s
	private static final int[][] BARRE = { { 0xDFF6FF, 0x3FA9EE, 0x114A80 }, { 0xFFE0A0, 0xF28A1C, 0x8F3F05 }, { 0xFFC09A, 0xE5401A, 0x741003 }, { 0xECD8FF, 0x8C3CF5, 0x360A86 }, { 0xFFFDF0, 0xFFD873, 0xE08A1E } };
	private static final int[] VIF = { 0xFF74D2FF, 0xFFFFB443, 0xFFFF8A4A, 0xFFC992FF, 0xFFFFE08A };
	private static final String[] PALIER = { "", "reveil", "eclosion", "envol" };
	private static final Identifier CADRE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon_ailes");

	private static final Dragon dragon = new Dragon();
	private static final DragonModele.Vue vueNid = new DragonModele.Vue("le nid"), vueLoin = new DragonModele.Vue("le dragon"), vueFusee = new DragonModele.Vue("la fusée");
	private static final Quads derriere = new Quads(), devant = new Quads(), formes = new Quads();
	private static CarteFormes.@Nullable Douce cadre;

	private static boolean actif;                                         // quelque chose à montrer
	private static int etape, votes = 34, fetes = 2, serie, offerts, derniere;
	private static double tVote = 99, tEtape, tBilan = 99, reste;         // secondes
	private static double montre, taille = 1, plein = .68;                // ce qui glisse doucement à l'écran
	private static String qui = "", lanceur = "";
	private static int[] bonus = {};                                      // ceux de la dernière fête (0 XP, 1 butin, 2 récolte, 3 familier, 4 pêche)
	private static double resteBonus, tBonus;                             // secondes qui restent, et depuis quand ils sont là
	private static long image;
	private static double cout;                                           // millisecondes de calcul par image, en moyenne

	private Votes() {}

	static void oublier() {
		actif = false;
		etape = JEU; votes = 34; fetes = 2; serie = offerts = derniere = 0; tVote = tBilan = 99; reste = montre = 0; bonus = new int[0]; resteBonus = 0;
		Cinematique.couper();
		dragon.oublier();
		Sons.oublier();
		FeuxMonde.oublier();
		vueNid.fermer(); vueLoin.fermer(); vueFusee.fermer();
	}

	// ------------------------------------------------------------------ essai

	/** 0 : un vote de plus. 1 à 10 : la scène de ce vote dans la série. 50 et 250 : la fête. */
	public static void essai(int n) {
		if (n == 0) { actif = true; voter(); return; }
		oublier();
		actif = true;
		if (n >= 50) {
			fetes = n >= 250 ? 4 : 2;
			votes = 50;
			plein = 1;
			serie = 0;
			etape = COMPTE;
			tEtape = 0;
			montre = 1;
			dragon.vote(1); dragon.vote(2); dragon.vote(3); dragon.sauter();
			dragon.fete(n >= 250);
			return;
		}
		int s = Math.min(n, 10);
		for (int v : new int[] { 1, 2, 3, 6 }) if (v < s) { dragon.vote(v); dragon.sauter(); }
		serie = s - 1;
		reste = SERIE;
		votes = 30 + s;
		voter();
	}
	/** Pour les essais automatiques : ce qui se passe, combien d'étincelles, et combien coûte une image (ms). */
	public static String etat() { return "etape " + etape + ", votes " + votes + ", série " + serie + ", occupé " + dragon.occupe() + ", temps " + Math.round(dragon.temps() * 10) / 10.0 + ", étincelles " + dragon.effets.combien() + ", calcul " + Math.round(cout * 100) / 100.0 + " ms"; }
	public static double temps() { return dragon.occupe() ? dragon.temps() : -1; }
	public static void arreter() { oublier(); }
	/** Le serveur demande la même scène chez toute l'équipe (/fetevote). de : le pseudo de celui qui l'a lancée. */
	static void recevoir(int n, String de) { if (n <= 0) oublier(); else if (n <= 10 || n == 50 || n == 250) { lanceur = de; essai(n); lanceur = ""; } }
	public static String bilan() { return "feux " + FeuxMonde.tires() + ", sons " + Sons.joues() + ", bonus " + bonus.length; }

	private static void voter() {
		if (etape != JEU || votes >= 50) return;
		serie = reste > 0 && serie < 10 ? serie + 1 : 1;
		int plus = serie == 3 ? 1 : serie == 6 ? 2 : serie == 10 ? 3 : 0;
		offerts = Math.min(plus, Math.max(0, 49 - votes));
		votes = Math.min(50, votes + 1 + offerts);
		reste = SERIE;
		tVote = 0;
		tBilan = 99;
		Minecraft mc = Minecraft.getInstance();
		qui = !lanceur.isEmpty() ? lanceur : mc.player == null ? "" : mc.player.getName().getString();
		Sons.jouer(Sons.VOTE, .5, 1.1);
		dragon.vote(serie);
	}

	private static void avancer(double dt) {
		tVote += dt; tBilan += dt; tEtape += dt;
		Sons.avancer(dt);
		if (bonus.length > 0) {
			for (int i = 0; i < bonus.length; i++) if (tBonus <= .3 + i * .35 && tBonus + dt > .3 + i * .35) { Sons.jouer(Sons.ARRIVE, .7, 1.1 + i * .12, -.6); Sons.jouer(Sons.TINTE, .8, 1 + i * .25, -.6); }
			tBonus += dt;
			resteBonus -= dt;
			if (resteBonus <= 0) bonus = new int[0];
		}
		if (etape == JEU && reste > 0) {
			reste -= dt;
			if (reste <= 0) {
				if (serie >= 3 && serie < 10) { derniere = serie; tBilan = 0; dragon.rendormir(); }
				else if (serie < 3) dragon.oublier();
				serie = 0;
			}
		}
		if (etape == JEU && votes >= 50 && tVote > 5) { etape = COMPTE; tEtape = 0; serie = 0; reste = 0; dragon.fete(fetes == 4); }
		else if (etape == COMPTE && tEtape > compte()) { etape = DEBUT; tEtape = 0; fetes++; }
		else if (etape == DEBUT && tEtape > DEBUT_DUREE) {
			boolean grande = fetes == 5;
			etape = JEU; tEtape = 0; votes = 0; plein = 0; fetes %= 5;
			bonus = grande ? new int[] { 0, 1, 2 } : new int[] { 0 };
			resteBonus = grande ? 3600 : 1800;
			tBonus = 0;
		}
		boolean chaud = tVote < 6, cadre = etape == COMPTE && Cinematique.bandes() < .05 || etape == JEU && (chaud || reste > 0 || tBilan < 5);
		montre += ((cadre ? 1 : 0) - montre) * (1 - Math.exp(-dt * 7));
		taille += ((etape == JEU && !chaud && tBilan > 5 && !dragon.occupe() ? .72 : 1) - taille) * (1 - Math.exp(-dt * 6));
		plein += (votes / 50.0 - plein) * (1 - Math.exp(-dt * 5));
		dragon.plein = plein;
		dragon.avancer(dt);
		if (!cadre && montre < .01 && etape == JEU && !dragon.occupe() && dragon.effets.combien() == 0 && bonus.length == 0) { oublierSaufCompte(); }
	}
	private static void oublierSaufCompte() { int v = votes, f = fetes; oublier(); votes = v; fetes = f; plein = v / 50.0; }

	// ------------------------------------------------------------------ dessin

	static void dessiner(GuiGraphicsExtractor g, DeltaTracker delta) {
		long d = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.25, (d - image) / 1e9);
		image = d;
		Cinematique.image(actif && dragon.joue("fete") ? dragon.temps() : -1, dt);
		if (!actif || Minecraft.getInstance().player == null || !DragonModele.pret()) return;
		Polices.regler();
		double k = CarteFormes.k(), l = g.guiWidth() * Polices.echelle() / k, h = g.guiHeight() * Polices.echelle() / k;
		dragon.ecran(l, h);
		dragon.effets.max = Reglages.oui("effets_reduits", false) ? 500 : 2000;
		avancer(dt);
		if (!actif) return;
		CarteFormes.pixels(g);
		g.pose().pushMatrix();
		g.pose().scale((float) k);
		if (taille < .999) { g.pose().translate((float) (l / 2), 0); g.pose().scale((float) taille); g.pose().translate((float) (-l / 2), 0); }
		if (montre > .01) cadre(g, l / 2);
		List<DragonModele.Morceau> loin = nid(g, k);
		g.pose().popMatrix();                                             // les mots passent derrière lui quand il vole
		textes(g, l / 2, k);
		g.pose().pushMatrix();
		g.pose().scale((float) k);
		if (taille < .999) { g.pose().translate((float) (l / 2), 0); g.pose().scale((float) taille); g.pose().translate((float) (-l / 2), 0); }
		ciel(g, k, loin);
		dragon.effets.dessiner(devant);
		devant.poser(g);
		g.pose().popMatrix();
		bandes(g, l, h, k);
		if (etape == DEBUT && tEtape < TITRE_DUREE) annonce(g, l / 2, k);
		if (bonus.length > 0) bonus(g, k);
		CarteFormes.points(g);
		cout = cout * .98 + (System.nanoTime() - d) / 1e6 * .02;
	}

	/** L'œuf et le nid. Rend le dragon s'il s'en est envolé. */
	private static List<DragonModele.Morceau> nid(GuiGraphicsExtractor g, double k) {
		List<DragonModele.Morceau> nid = new ArrayList<>(110), loin = new ArrayList<>(80);
		dragon.poser(nid, loin);
		double x = g.guiWidth() * Polices.echelle() / k / 2, y = 150, op = etape == JEU || etape == COMPTE ? montre : montre * montre;
		double[] p = dragon.p;
		if (op > .01) dragon.effets.lueurs(derriere, x, y, Dragon.NID_ECHELLE, loin.isEmpty() ? p[Dragon.LUM] : 0, p[Dragon.RAI], p[Dragon.LY], Math.max(1, dragon.coul));
		derriere.poser(g);
		if (op > .01) {
			double tl = 640, th = 460, s = 2;
			int pl = (int) Math.round(tl * k * s), ph = (int) Math.round(th * k * s);
			vueNid.dessiner(pl, ph, pl / 2.0, ph / 2.0, Dragon.PENTE, dragon.regard(Dragon.NID_ECHELLE * k * s, 170, 1.5 * k * s, false), nid);
			vueNid.poser(g, x - tl / 2, y - th / 2, tl, th, pl, ph, op);
		}
		return loin;
	}

	/** Le dragon en vol, et sa fusée. */
	private static void ciel(GuiGraphicsExtractor g, double k, List<DragonModele.Morceau> loin) {
		if (!loin.isEmpty() && !dragon.cache) {
			// L'image a toujours la même taille ; on n'en remplit que ce qu'il faut, pour rester net de tout près et sans grain au loin
			double e = Math.min(110, dragon.echelle()), tl = 118 * e, th = (dragon.geant() ? 118 : 96) * e, hautDe = dragon.geant() ? .5 : .56;
			int ml = (int) Math.min(4096, Math.round(2300 * k)), mh = ml;
			double s = Math.min(2, Math.min(ml / (tl * k), mh / (th * k)));
			int pl = Math.min(ml, (int) Math.ceil(tl * k * s)), ph = Math.min(mh, (int) Math.ceil(th * k * s));
			vueLoin.dessiner(ml, mh, pl / 2.0, ph * hautDe, dragon.geant() ? 0 : Dragon.PENTE, dragon.regard(e * k * s, dragon.oeil(), Math.clamp(2.4 * e / 10, .35, 3) * k * s, true), loin);
			vueLoin.poser(g, dragon.x() - pl / (k * s) / 2, dragon.y() - ph / (k * s) * hautDe, pl / (k * s), ph / (k * s), pl, ph, 1);
		} else if (!dragon.occupe()) vueLoin.fermer();
		if (dragon.fuseeT >= 0) {
			List<DragonModele.Morceau> f = new ArrayList<>(1);
			dragon.poserFusee(f);
			double tl = 340, s = 2;
			int pl = (int) Math.round(tl * k * s);
			vueFusee.dessiner(pl, pl, pl / 2.0, pl / 2.0, 0, dragon.regard((dragon.grande ? 11.5 : 9.5) * k * s, 170, 2.2 * k * s, false), f);
			vueFusee.poser(g, dragon.fuseeX - tl / 2, dragon.fuseeY - tl / 2, tl, tl, pl, pl, 1);
		}
	}

	private static double compte() { return Dragon.compte(fetes == 4); }
	/** 0 bleu, 1 à 3 les paliers, 4 l'or de la fête. La Grande Fête a sa couleur : le violet. */
	private static int braise() { return etape == COMPTE ? fetes == 4 ? 3 : 4 : dragon.feuGauche() > .3 || dragon.feuDroite() > .3 ? dragon.coul : 0; }

	private static void cadre(GuiGraphicsExtractor g, double cx) {
		double a = montre;
		if (a <= .01) return;
		boolean mots = taille > .9;
		formes.image(Quads.CASES[40], cx, 236, 620, mots ? 170 : 60, 0, Quads.teinte(0x050B14, .95 * a * Math.clamp((taille - .72) / .2, 0, 1), false));
		int[] c = BARRE[braise()];
		double n = 340 * plein, eclat = Math.max(0, 1 - tVote / .9);
		int noir = Quads.teinte(0x05080D, a, false), h1 = Quads.teinte(CarteFormes.entre(c[0], 0xFFFFFF, eclat), a, false), m1 = Quads.teinte(CarteFormes.entre(c[1], 0xFFF2C8, eclat), a, false), b1 = Quads.teinte(CarteFormes.entre(c[2], 0xE0A93C, eclat * .7), a, false);
		for (int s = -1; s <= 1; s += 2) {
			double e = cx + s * 4, f = cx + s * 402;
			formes.quatre(Quads.PLEIN, e, 142, e, 176, f, 162, f, 156, noir, noir, noir, noir);
			if (n < 1) continue;
			double x0 = cx + s * 54, x1 = cx + s * (54 + n), g0 = demi(54), g1 = demi(54 + n);
			formes.quatre(Quads.PLEIN, x0, 159 - g0, x0, 157, x1, 157, x1, 159 - g1, h1, m1, m1, h1);
			formes.quatre(Quads.PLEIN, x0, 157, x0, 159 + g0, x1, 159 + g1, x1, 157, m1, b1, b1, m1);
			formes.image(Quads.CASES[40], x1, 159, 20 + 16 * eclat, g1 + 9 + 8 * eclat, 0, Quads.teinte(0xFFFFFF, .85 * a, true));
		}
		formes.poser(g);
		if (cadre == null) {
			NativeImage im;
			try (InputStream f = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon/ailes.png"))) { im = NativeImage.read(f); }
			catch (Exception x) { ElyndraClient.LOG.warn("Cadre des votes illisible : {}", x.toString()); im = new NativeImage(1920, 480, true); }
			cadre = new CarteFormes.Douce("cadre des votes", im);
			Minecraft.getInstance().getTextureManager().register(CADRE, cadre);
			cadre.upload();
		}
		g.blit(RenderPipelines.GUI_TEXTURED, CADRE, (int) Math.round(cx - 480), 63, 0, 0, 960, 240, 1920, 480, 1920, 480, (int) Math.round(255 * a) << 24 | 0xFFFFFF);
		// Le temps qui reste, sous la plaque
		double r = etape == COMPTE ? 1 - tEtape / compte() : reste / SERIE;
		if (r > 0) { int v = Quads.teinte(VIF[braise()] & 0xFFFFFF, a, false); double w = 60 * Math.min(1, r); formes.quatre(Quads.PLEIN, cx - 60, 276, cx - 60, 280, cx - 60 + 2 * w, 280, cx - 60 + 2 * w, 276, v, v, v, v); }
		if (mots) losanges(cx, 312, a * Math.clamp((taille - .9) * 10, 0, 1));
		formes.poser(g);
	}
	private static double demi(double d) { return 16 - (d - 6) / 376 * 9.6; }

	private static int total() { return Math.min(250, fetes * 50 + (etape == DEBUT ? 0 : votes)); }

	/** Cinq losanges, un par fête ; le dernier, violet, est la Grande Fête. Ils commencent à gauche du texte. */
	private static void losanges(double cx, double y, double a) {
		double x = cx - 186, t = total() / 50.0;
		for (int i = 0; i < 5; i++) {
			boolean gros = i == 4;
			double r = gros ? 18 : 13, p = Math.clamp(t - i, 0, 1);
			x += r;
			losange(x, y, r, 1, Quads.teinte(gros ? 0xD9B3FF : p > 0 ? 0xFFE3A0 : 0x8C7A52, a, false));
			losange(x, y, r - 3.6, 1, Quads.teinte(0x0A1420, a, false));
			if (p > 0) losange(x, y, r - 3.6, p, Quads.teinte(gros ? 0xA65CFF : 0xEAB84C, a, false));
			x += r + 9;
		}
	}
	/** Un losange rempli par le bas jusqu'à p. */
	private static void losange(double x, double y, double r, double p, int c) {
		double h = r * (1 - 2 * p), w = r - Math.abs(h);                  // la ligne où s'arrête le remplissage
		if (p <= .5) formes.quatre(Quads.PLEIN, x - w, y + h, x, y + r, x, y + r, x + w, y + h, c, c, c, c);
		else {
			formes.quatre(Quads.PLEIN, x - r, y, x, y + r, x, y + r, x + r, y, c, c, c, c);
			formes.quatre(Quads.PLEIN, x - w, y + h, x - r, y, x + r, y, x + w, y + h, c, c, c, c);
		}
	}

	private static String mot(String cle, Object... a) { return net.minecraft.network.chat.Component.translatable("elyndra.votes." + cle, a).getString(); }
	private static int encre(int c, double a) { return (int) Math.round((c >>> 24) * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }

	/** Un texte, x en points du croquis ; ou : 0 à gauche de x, .5 au milieu, 1 il commence à x. y : son milieu. */
	private static double ecrit(GuiGraphicsExtractor g, String s, FontDescription f, double x, double y, double ou, int c, double k) {
		int e = Polices.echelle();
		if (c >>> 24 < 8) return 0;
		double w = large(s, f) * e;
		pxTexte(g, s, f, x * k - w * (1 - ou), y * k - 4.8 * e, c, true);
		return w / k;
	}

	private static void textes(GuiGraphicsExtractor g, double cx, double k) {
		double a = montre;
		if (a <= .02) return;
		String plaque = etape == COMPTE ? mot("dans", Math.max(1, (int) Math.ceil(compte() - tEtape))) : votes + " / 50";
		if (taille > .99) ecrit(g, plaque, Polices.PETITGRAS, cx, 260, .5, encre(0xFFFFFFFF, a), k);
		else {
			g.pose().pushMatrix();
			g.pose().translate((float) (cx * k), 0); g.pose().scale((float) taille); g.pose().translate((float) (-cx * k), 0);
			ecrit(g, plaque, Polices.PETITGRAS, cx, 260, .5, encre(0xFFFFFFFF, a), k);
			g.pose().popMatrix();
		}
		double b = a * Math.clamp((taille - .9) * 10, 0, 1);
		if (b <= .02) return;
		ecrit(g, mot("grande", total()), Polices.PETITGRAS, cx - 4, 312, 1, encre(fetes == 4 ? 0xFFFFE08A : 0xFFCFDBE6, b), k);
		if (etape == COMPTE) {
			ecrit(g, mot("pleine"), Polices.PETITGRAS, cx - 140, 206, 0, encre(0xFFFFFFFF, b), k);
			ecrit(g, mot(fetes == 4 ? "bientot_grande" : "bientot"), Polices.PETITGRAS, cx + 140, 206, 1, encre(0xFFE6EDF5, b), k);
		} else if (tBilan < 5) {
			int o = derniere >= 6 ? 3 : 1;
			ecrit(g, mot("rendort"), Polices.PETITGRAS, cx - 140, 206, 0, encre(0xFFFFFFFF, b), k);
			ecrit(g, mot(o > 1 ? "bilan_s" : "bilan", derniere, o), Polices.PETITGRAS, cx + 140, 206, 1, encre(0xFFE6EDF5, b), k);
		} else if (tVote < 6.5 && serie > 0) {
			double x = cx - 140;
			String cadeau = offerts == 0 ? "" : " " + mot(offerts > 1 ? "offerts" : "offert", offerts);
			if (offerts > 0) x -= ecrit(g, cadeau, Polices.PETITGRAS, x, 206, 0, encre(0xFF8FDCFF, b), k);
			x -= ecrit(g, " +1", Polices.PETITGRAS, x, 206, 0, encre(0xFFFFE08A, b), k);
			x -= ecrit(g, " " + mot("vote"), Polices.PETITGRAS, x, 206, 0, encre(0xFFE6EDF5, b), k);
			ecrit(g, qui, Polices.PETITGRAS, x, 206, 0, encre(0xFFFFFFFF, b), k);
			int suivant = serie < 3 ? 3 : serie < 6 ? 6 : 10, palier = suivant == 3 ? 1 : suivant == 6 ? 2 : 3, vif = VIF[braise()];
			x = cx + 140;
			x += ecrit(g, "×" + serie, Polices.GRAS, x, 203, 1, encre(vif, b), k) + 14;
			int m = suivant - serie;
			ecrit(g, serie >= 10 ? mot("complete") : mot(m > 1 ? "encore_s" : "encore", m, mot(PALIER[palier])), Polices.PETITGRAS, x, 206, 1, encre(0xFFE6EDF5, b), k);
			if (serie == 6 || serie == 10) {
				String t = mot(PALIER[serie == 6 ? 2 : 3]) + " !  ", u = mot(serie == 6 ? "don6" : "don10");
				double w = (large(t, Polices.PETITGRAS) + large(u, Polices.PETITGRAS)) * Polices.echelle() / k;
				double z = ecrit(g, t, Polices.PETITGRAS, cx - w / 2, 356, 1, encre(vif, b), k);
				ecrit(g, u, Polices.PETITGRAS, cx - w / 2 + z, 356, 1, encre(0xFFEEF3F8, b), k);
			}
		}
	}

	/** Les bandes noires de la cinématique, avec son titre et comment la passer. */
	private static void bandes(GuiGraphicsExtractor g, double l, double h, double k) {
		double b = Cinematique.bandes(), t = Cinematique.temps(), y = h * .115 * b * b * (3 - 2 * b);
		if (b <= .01) return;
		int n = 0xFF000000;
		g.pose().pushMatrix();
		g.pose().scale((float) k);
		formes.quatre(Quads.PLEIN, 0, 0, 0, y, l, y, l, 0, n, n, n, n);
		formes.quatre(Quads.PLEIN, 0, h - y, 0, h, l, h, l, h - y, n, n, n, n);
		double a = Math.clamp(Math.min((t - 2.6) / .7, (6.4 - t) / .7), 0, 1);
		int teinte = dragon.grande ? 0xB46BFF : 0xE9C77C;
		if (a > .02) { int o = Quads.teinte(teinte, a, false), z = 0x01000000; for (int s = -1; s <= 1; s += 2) formes.quatre(Quads.PLEIN, l / 2, h * .80, l / 2, h * .80 + 2.5, l / 2 + s * 330, h * .80 + 2.5, l / 2 + s * 330, h * .80, o, o, z, z); losange(l / 2, h * .80 + 1, 8, 1, o); }
		formes.poser(g);
		g.pose().popMatrix();
		if (a > .02) {
			int e = Polices.echelle();
			String s = mot(dragon.grande ? "cine_grande" : "cine");
			pxTexte(g, s, Polices.TITRE, l / 2 * k - large(s, Polices.TITRE) * e / 2.0, h * .80 * k - 27 * e, encre(dragon.grande ? 0xFFE3C4FF : 0xFFF3D796, a), true);
			ecrit(g, mot(dragon.grande ? "cine_sous_grande" : "cine_sous"), Polices.TEXTE, l / 2, h * .80 + 34, .5, encre(0xFFEEF3F8, a), k);
		}
		ecrit(g, mot("passer"), Polices.PETITGRAS, l - 36, h - y / 2, 0, encre(0xFF9FB0C2, b), k);
	}

	private static final String[] BONUS = { "xp", "butin", "recolte", "familier", "peche" };
	private static final int[] BONUS_TEINTE = { 0xFFC3A2FF, 0xFFFFD166, 0xFF8FE39A, 0xFFFF9FC4, 0xFF8FDCFF };

	/** Les bonus en cours, en haut à gauche : l'icône, ce qu'elle donne, et le temps qui reste. */
	private static void bonus(GuiGraphicsExtractor g, double k) {
		int s = (int) Math.ceil(resteBonus);
		String t = s >= 3600 ? s / 3600 + ":" + deux(s / 60 % 60) + ":" + deux(s % 60) : s / 60 + ":" + deux(s % 60);
		double x = 28;
		double[] ou = new double[bonus.length], a = new double[bonus.length];
		g.pose().pushMatrix();
		g.pose().scale((float) k);
		for (int i = 0; i < bonus.length; i++) {
			double u = Math.clamp((tBonus - .3 - i * .35) / .45, 0, 1), r = 32 * (1 + 2.7 * Math.pow(u - 1, 3) + 1.7 * Math.pow(u - 1, 2)), w = large(mot("bonus_" + BONUS[bonus[i]]), Polices.PETITGRAS) * Polices.echelle() / k;
			a[i] = u;
			ou[i] = x + 76;
			if (u <= 0) continue;
			int n = Quads.teinte(0x05090F, .62 * u, false), z = 0x01000000;
			formes.quatre(Quads.PLEIN, x + 30, 24, x + 30, 80, x + 96 + w, 80, x + 96 + w, 24, n, n, z, z);
			formes.image(Quads.CASES[39], x + 32, 52, 74, 74, 0, Quads.teinte(0xFFFFFF, .55 * Math.max(0, 1 - (tBonus - .3 - i * .35) / 1.2), true));
			formes.image(Quads.BONUS[bonus[i]], x + 32, 52, r, r, 0, Quads.teinte(0xFFFFFF, u, false));
			x += 76 + w + 34;
		}
		formes.poser(g);
		g.pose().popMatrix();
		for (int i = 0; i < bonus.length; i++) {
			ecrit(g, mot("bonus_" + BONUS[bonus[i]]), Polices.PETITGRAS, ou[i], 40, 1, encre(BONUS_TEINTE[bonus[i]], a[i]), k);
			ecrit(g, t, Polices.PETITGRAS, ou[i], 68, 1, encre(0xFFFFFFFF, a[i]), k);
		}
	}
	private static String deux(int n) { return n < 10 ? "0" + n : "" + n; }

	private static void annonce(GuiGraphicsExtractor g, double cx, double k) {
		boolean grande = fetes == 5;
		double a = Math.clamp(Math.min(tEtape / .35, (TITRE_DUREE - tEtape) / .5), 0, 1), w = 640;
		if (a <= .02) return;
		g.pose().pushMatrix();
		g.pose().scale((float) k);
		int n = Quads.teinte(0x040A12, .88 * a, false), z = 0x01000000, o = Quads.teinte(grande ? 0xB46BFF : 0xE9C77C, a, false);
		for (int s = -1; s <= 1; s += 2) {
			double x = cx + s * w, m = cx + s * w * .3;
			formes.quatre(Quads.PLEIN, m, 118, m, 330, x, 330, x, 118, n, n, z, z);
			for (double y : new double[] { 118, 328 }) formes.quatre(Quads.PLEIN, cx, y, cx, y + 2.5, cx + s * 430, y + 2.5, cx + s * 430, y, o, o, z, z);
		}
		formes.quatre(Quads.PLEIN, cx - w * .3, 118, cx - w * .3, 330, cx + w * .3, 330, cx + w * .3, 118, n, n, n, n);
		losange(cx, 119, 9, 1, o); losange(cx, 329, 9, 1, o);
		formes.poser(g);
		g.pose().popMatrix();
		int e = Polices.echelle();
		String t = mot(grande ? "titre_grande" : "titre");
		pxTexte(g, t, Polices.TITRE, cx * k - large(t, Polices.TITRE) * e / 2.0, 128 * k, encre(grande ? 0xFFE3C4FF : 0xFFF3D796, a), true);
		ecrit(g, mot(grande ? "pour_tous_grande" : "pour_tous"), Polices.TEXTE, cx, 252, .5, encre(0xFFEEF3F8, a), k);
		ecrit(g, mot(grande ? "atteints" : "reste", 5 - fetes), Polices.PETITGRAS, cx, 294, .5, encre(grande ? 0xFFE3C4FF : 0xFFB9CBDB, a), k);
	}
}
