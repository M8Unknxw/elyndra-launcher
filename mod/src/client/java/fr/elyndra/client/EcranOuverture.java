package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Un coffre à clé s'ouvre : la clé tourne, le coffre frémit, le couvercle se lève, une roulette défile et s'arrête sur le lot. Neuf secondes au plus ; un clic mène au lot, un autre ferme.
 * Rien ne se joue ici : le lot est tiré et écrit par le serveur avant que cette fenêtre s'ouvre (ElyndraCore, CoffresMod). La roulette suit les vraies
 * chances du coffre et ne dit rien d'avance : jusqu'à l'arrêt, les lueurs ont la couleur du coffre, pas celle du lot. Sans roulette, le lot sort tout droit.
 */
final class EcranOuverture extends EcranMenu {
	private static final int RESTE = 2700, FERME = 260;

	private String nom = "", ligne = "", corps = "", couvercle = "", cle = "";
	/** Pour les essais : un instant figé, en ms (négatif : le vrai temps). */
	static double essai = -1;
	private int couleur, ouvre = 1200, revele = 2300;
	private Lot lot;
	private List<Lot> cases = List.of();
	private int bonne, glisse, arrete, passee = -1;
	private long bruit;
	private static final int DEPART = 5;
	private @Nullable CoffreRelief modele;
	private boolean cherche;
	private long depart, finA;

	EcranOuverture(JsonObject d) { super("ouverture", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		Lot l = Lot.lire(d.getAsJsonObject("lot"));
		String n = mot(d, "nom", 80), q = mot(d, "ligne", 120), a = Lot.modele(d, "corps"), b = Lot.modele(d, "couvercle"), k = Lot.modele(d, "cle");
		int c = nombre(d, "couleur", 0, 0xFFFFFF), o = nombre(d, "ouvre", 200, 5000), r = nombre(d, "revele", o + 100, 9000);
		List<Lot> cs = new ArrayList<>();
		int bon = 0, gl = 0, ar = 0;
		if (d.has("roulette")) {
			JsonObject z = d.getAsJsonObject("roulette");
			List<Lot> dit = new ArrayList<>();
			for (JsonElement x : liste(z, "l", 64)) dit.add(Lot.lire(x.getAsJsonObject()));
			for (JsonElement x : liste(z, "s", 64)) cs.add(dit.get(x.getAsInt()));
			bon = nombre(z, "bonne", DEPART + 1, cs.size() - 1); gl = nombre(z, "glisse", o, r); ar = nombre(z, "arrete", gl + 100, r);
			cs.set(bon, l);
		}
		cases = List.copyOf(cs); bonne = bon; glisse = gl; arrete = ar; passee = -1;
		lot = l; nom = n; ligne = q; corps = a; couvercle = b; cle = k; couleur = 0xFF000000 | c; ouvre = o; revele = r;
		modele = null; cherche = false; depart = 0; finA = 0;
	}

	/** Un clic, Espace ou Entrée : tout droit au lot, puis dehors. */
	private void avancer() {
		long t = Echange.maintenant();
		if (depart == 0 || finA > 0) return;
		if (t - depart < revele) { if (t - depart < 150) return; demander("passer"); depart = t - revele; Echange.clic(1.2F); }
		else if (t - depart > revele + 300) finA = t;
	}
	@Override public boolean mouseClicked(MouseButtonEvent ev, boolean deux) { avancer(); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		if (k.key() == GLFW.GLFW_KEY_SPACE || k.key() == GLFW.GLFW_KEY_ENTER || k.key() == GLFW.GLFW_KEY_KP_ENTER) { avancer(); return true; }
		return super.keyPressed(k);
	}
	@Override
	public void tick() {
		long t = Echange.maintenant();
		if (essai >= 0) return;
		if (depart > 0 && finA == 0 && t - depart > revele + RESTE) finA = t;
		if (finA > 0 && t - finA > FERME) onClose();
	}
	@Override public void removed() { super.removed(); Vitrine3D.liberer(); }

	// ------------------------------------------------------------------ dessin

	private static double k(double t, double de, double duree) { return Math.clamp((t - de) / duree, 0, 1); }
	private static double sort(double k) { return 1 - Math.pow(1 - k, 3); }
	/** Dépasse un peu, puis se pose. */
	private static double rebond(double k) { double c = 1.9, q = k - 1; return 1 + (c + 1) * q * q * q + c * q * q; }
	private static double hasard(int i, int n) { double a = Math.sin(i * 12.9898 + n * 78.233) * 43758.5453; return a - Math.floor(a); }
	private static int alpha(int c, double a) { return EcranFenetre.alpha(c, a); }
	private static void lueur(GuiGraphicsExtractor g, String q, double x, double y, double w, double h, int c) { if (c >>> 24 > 1 && w >= 1 && h >= 1) EcranFenetre.lueur(g, q, (int) x, (int) y, (int) w, (int) h, c); }
	private static void tourne(GuiGraphicsExtractor g, String q, double x, double y, double t, double angle, int c) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().rotate((float) angle);
		lueur(g, q, 0, 0, t, t, c);
		g.pose().popMatrix();
	}

	@Override protected boolean toutEcran() { return true; }
	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		long ici = Echange.maintenant();
		if (depart == 0) depart = ici;
		double t = essai >= 0 ? essai : ici - depart, sortie = finA == 0 ? 1 : 1 - k(ici, finA, FERME), v = Voile.mettre(Voile.part() * sortie);
		try { scene(g, le, he, t); } finally { Voile.mettre(v); }
	}

	private void scene(GuiGraphicsExtractor g, int le, int he, double t) {
		boolean roule = !cases.isEmpty(), secret = roule && t < arrete;
		int c = secret ? couleur : lot.couleur(), vif = Suivi.melange(c, 0xFFFFFFFF, .55), cx = le / 2, rang = secret ? 1 : Math.min(4, lot.rang());
		double nuit = sort(k(t, 0, 260)), leve = sort(k(t, ouvre, 420)), vu = k(t, revele, 520), pose = rebond(vu), jour = k(t, ouvre - 450, 450), force = .8 + rang * .13, eclat = .48 + rang * .16;
		// la nuit autour, plus dense en haut et en bas
		Suivi.rect(g, 0, 0, le, he, alpha(0xFF04080E, .74 * nuit));
		g.fillGradient(0, 0, le, he / 3, alpha(0xFF02050A, .7 * nuit), 0);
		g.fillGradient(0, he * 2 / 3, le, he, 0, alpha(0xFF02050A, .8 * nuit));

		double desc = sort(k(t, revele - 380, 640)), echelle = p(270) * (1 - .10 * desc), chute = 1 - sort(k(t, 0, 380));
		int haut0 = he / 2 + p(96), by = (int) (haut0 + (he - p(26) + Math.max(0, p(1080) - he) * .4 - haut0) * desc - p(90) * chute), bouche = (int) (by - echelle * .20), oy = he / 2 - p(196);
		double yy = bouche + (oy - bouche) * sort(k(t, ouvre + (roule ? 100 : 260), roule ? 600 : revele - ouvre - 120));

		// derrière : la couleur du coffre d'abord, celle du lot dès qu'elle filtre
		lueur(g, "halo", cx, by, p(900), p(620), alpha(couleur, .24 * nuit * (1 - .6 * leve)));
		lueur(g, "halo", cx, by + echelle * .52, echelle * 2.1, p(110), alpha(0xFF000000, .7 * nuit));
		if (leve > 0) {
			double pulse = 1 + .05 * Math.sin(t / 240), a = leve * (.6 + .3 * vu) * eclat;
			tourne(g, "rayons", cx, yy, p(1150) * force * pulse * (.5 + .5 * leve), t / 5200, alpha(c, a * .62));
			if (rang >= 2) tourne(g, "rayons", cx, yy, p(860) * force, -t / 3800, alpha(vif, a * .34));
			lueur(g, "halo", cx, yy, p(760) * force, p(700) * force, alpha(c, .5 * leve + .16 * vu));
			double montre = leve * (1 - .5 * vu) * Math.min(1, eclat + .25);
			lueur(g, "faisceau", cx, bouche - p(330), p(520), p(700), alpha(vif, .75 * montre));
			lueur(g, "faisceau", cx, bouche - p(250), p(250), p(540), alpha(0xFFFFFFFF, .55 * montre));
		}

		// le coffre
		if (!cherche) { cherche = true; modele = CoffreRelief.creer(corps, couvercle, cle); }
		double fremit = k(t, ouvre - 420, 420), secousse = t < ouvre ? fremit * fremit : 0, tour = 20 - 8 * Math.sin(t / 1500);
		double dx = secousse * p(5) * Math.sin(t / 17), dit = nuit * (1 - .3 * vu);
		if (modele == null) Dessins.objet(g, cle, cx, by, 160, false);
		else {
			modele.ouvert = leve <= 0 ? secousse * .05 * (1 + Math.sin(t / 23)) : Math.max(.02, rebond(k(t, ouvre, 520)));
			double avance = sort(k(t, 120, 380)), tourneCle = sort(k(t, 500, 250));
			modele.loin = t < ouvre + 60 ? 1.7 - 1.08 * avance : -1;
			modele.tour = tourneCle;
			modele.tremble = secousse * 1.6 * Math.sin(t / 19);
			int bw = (int) (echelle * 3.2), bh = (int) (echelle * 3);
			Vitrine3D.poser(g, modele, cx - bw / 2 + (int) dx, by - bh / 2, bw, bh, tour, 16, echelle, 0, dit * Voile.part());
		}
		g.nextStratum();
		// la lueur qui filtre sous le couvercle, puis qui déborde
		if (jour > 0) {
			double f = jour * jour * (1 - .55 * vu);
			lueur(g, "halo", cx + dx, bouche, echelle * (1.15 + .5 * leve), echelle * (.16 + .5 * leve), alpha(vif, .85 * f));
			lueur(g, "halo", cx + dx, bouche, echelle * .8, echelle * (.08 + .24 * leve), alpha(0xFFFFFFFF, .8 * f));
		}
		if (leve > 0) grains(g, t, cx, bouche, yy, c, vif, rang, vu);
		// l'éclair du couvercle
		double eclair = 1 - k(t, ouvre, 300);
		if (t >= ouvre && eclair > 0) lueur(g, "halo", cx, bouche, p(2300), p(1500), alpha(vif, (.3 + .06 * rang) * eclair * eclair));
		if (t >= ouvre && t < ouvre + 700) { double q = sort(k(t, ouvre, 700)); lueur(g, "anneau", cx, bouche, p(180) + p(900) * q, p(60) + p(330) * q, alpha(vif, .7 * (1 - q))); }

		// le lot : une boule de lumière qui monte, puis lui
		double monte = k(t, ouvre + 200, 300);
		if (roule && t >= glisse - 200 && vu <= 0) roulette(g, t, cx, oy, le);
		if (!roule && monte > 0 && vu <= 0) {
			double s = p(120) + p(90) * k(t, ouvre + 200, revele - ouvre - 200) + p(8) * Math.sin(t / 60);
			lueur(g, "halo", cx, yy, s * 2.1, s * 2.1, alpha(c, .95 * monte));
			lueur(g, "halo", cx, yy, s, s, alpha(0xFFFFFFFF, monte));
			tourne(g, "eclat", cx, yy, s * 2.6, t / 900, alpha(vif, .8 * monte));
		}
		if (vu > 0) g.fillGradient(0, he - p(400), le, he, 0, alpha(0xFF04080E, .92 * vu));      // le coffre, resté en bas, s'efface devant les mots
		if (vu > 0) lot(g, t, cx, oy, le, he, c, vif, rang, vu, pose);
		// en haut le coffre, en bas quoi faire
		double haut = nuit * (1 - k(t, ouvre - 100, 300));
		if (haut > 0) { double q = Voile.mettre(Voile.part() * haut); centre(g, nom, GRAND, cx, Math.max(p(60), he / 2 - p(330)), Suivi.melange(couleur, 0xFFFFFFFF, .4)); Voile.mettre(q); }
		double q = Voile.mettre(Voile.part() * k(t, t < revele ? 500 : revele + 700, 400) * .85);
		centre(g, tr(t < revele ? "ouverture.passer" : "ouverture.continuer"), Suivi.LETTRE, cx, he - p(34), DOUX);
		Voile.mettre(q);
	}

	/** La bande qui défile : vite, puis de plus en plus lentement, jusqu'à la bonne case. */
	private void roulette(GuiGraphicsExtractor g, double t, int cx, int cy, int le) {
		int c = p(150), pas = c + p(14), w = Math.min(le - p(60), p(1330)), x0 = cx - w / 2, x1 = x0 + w, fin = Suivi.trait(2);
		double ouvert = sort(k(t, glisse - 200, 260)), va = k(t, glisse, arrete - glisse), place = DEPART + (bonne - DEPART) * sort(va), pose = sort(k(t, arrete, 220));
		int h = (int) ((c + p(44)) * ouvert), y0 = cy - h / 2, y1 = y0 + h, ici = (int) Math.round(place);
		if (h < 4) return;
		if (essai < 0 && ici != passee && va < 1) { long q = Echange.maintenant(); passee = ici; if (q - bruit > 45) { bruit = q; son(SoundEvents.NOTE_BLOCK_HAT.value(), (float) (.9 + .7 * va), .25F); } }
		else if (essai < 0 && va >= 1 && passee != Integer.MAX_VALUE) { passee = Integer.MAX_VALUE; son(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2F, .8F); }
		g.nextStratum();
		g.fill(x0, y0, x1, y1, 0xF0070D15);
		g.enableScissor(x0, y0, x1, y1);
		for (int i = Math.max(0, (int) place - w / pas); i < cases.size() && i <= place + w / pas; i++) {
			double ecart = (i - place) * pas;
			if (Math.abs(ecart) > w / 2.0 + c) continue;
			Lot q = cases.get(i);
			boolean la = i == ici;
			int px = (int) Math.floor(cx + ecart), qx = px - c / 2, qy = cy - c / 2;
			g.pose().pushMatrix();
			g.pose().translate((float) (cx + ecart - px), 0);
			cellule(g, qx, qy, c, la ? Suivi.melange(q.couleur(), 0xFFFFFFFF, .3) : LISERE, false);
			g.fillGradient(qx + fin, cy, qx + c - fin, qy + c - fin, 0, alpha(q.couleur(), la ? .5 : .32));
			g.fill(qx + fin, qy + c - p(6), qx + c - fin, qy + c - fin, q.couleur());
			q.dessiner(g, px, cy - p(3), 100);
			g.pose().popMatrix();
		}
		g.nextStratum();
		// les bords s'effacent, et tout sauf la bonne case quand elle s'arrête
		int f = w / 4, n = 24, nuit = 0xFF070D15;
		for (int i = 0; i < n; i++) { int a = f * i / n, b = f * (i + 1) / n, q = alpha(nuit, .95 * (1 - i / (double) n)); g.fill(x0 + a, y0, x0 + b, y1, q); g.fill(x1 - b, y0, x1 - a, y1, q); }
		if (pose > 0) { int q = alpha(nuit, .72 * pose), z = c / 2 + p(6); g.fill(x0, y0, cx - z, y1, q); g.fill(cx + z, y0, x1, y1, q); }
		g.disableScissor();
		for (int y : new int[] { y0, y1 - fin }) for (int s = -1; s <= 1; s += 2) for (int i = 0; i < n; i++) { int a = cx + s * w / 2 * i / n, b = cx + s * w / 2 * (i + 1) / n; g.fill(Math.min(a, b), y, Math.max(a, b), y + fin, alpha(OR, 1 - i / (double) n)); }
		// le repère : deux pointes et un cadre d'or
		int z = c / 2 + p(4);
		cadre(g, cx - z, cy - z, 2 * z, 2 * z, Suivi.trait(3), pose > 0 ? Suivi.melange(OR, lot.couleur(), pose) : OR);
		for (int i = 0; i < p(14); i++) { int q = p(14) - i; g.fill(cx - q, y0 + i, cx + q, y0 + i + 1, ORCLAIR); g.fill(cx - q, y1 - i - 1, cx + q, y1 - i, ORCLAIR); }
		if (pose > 0) lueur(g, "halo", cx, cy, p(420), p(420), alpha(lot.couleur(), .28 * Math.sin(Math.PI * Math.min(1, pose * .75))));
		// son nom, dès qu'on a le temps de le lire
		double lit = k(va, .42, .2);
		if (lit > 0) {
			Lot q = cases.get(ici);
			double v = Voile.mettre(Voile.part() * lit);
			lueur(g, "halo", cx, y1 + p(34), p(620), p(120), alpha(0xFF03060B, .8));
			for (String s : Suivi.couper(q.nom(), Suivi.TITRE, Math.min(w, p(760)), 1)) centre(g, s, Suivi.TITRE, cx, y1 + p(34), Suivi.melange(q.couleur(), 0xFFFFFFFF, .45));
			Voile.mettre(v);
		}
	}
	private static void son(SoundEvent s, float ton, float force) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, ton, force)); }

	/** Le lot, sa rareté, et ce qu'il contient. */
	private void lot(GuiGraphicsExtractor g, double t, int cx, int oy, int le, int he, int c, int vif, int rang, double vu, double pose) {
		double a = sort(k(t, revele, 260)), flotte = p(6) * Math.sin((t - revele) / 620);
		double onde = sort(k(t, revele, 800));
		if (onde < 1) { lueur(g, "anneau", cx, oy, p(200) + p(820) * onde, p(200) + p(820) * onde, alpha(vif, .85 * (1 - onde))); if (rang >= 3) { double z = sort(k(t, revele + 140, 900)); lueur(g, "anneau", cx, oy, p(140) + p(1100) * z, p(140) + p(1100) * z, alpha(c, .7 * (1 - z))); } }
		double blanc = 1 - k(t, revele, 260);
		if (blanc > 0) lueur(g, "halo", cx, oy, p(620), p(620), alpha(0xFFFFFFFF, blanc));
		lueur(g, "halo", cx, oy, p(330), p(330), alpha(c, (.5 + .08 * rang) * a));
		lueur(g, "halo", cx, oy, p(210), p(210), alpha(vif, .3 * a));
		// quelques étoiles autour, plus nombreuses quand c'est rare
		for (int i = 0; i < 3 + rang * 3; i++) {
			double an = Math.PI * 2 * hasard(i, 5) + t / (4200 + 900 * hasard(i, 6)), r = p(120 + 90 * hasard(i, 7)), z = Math.max(0, Math.sin(t / (260 + 160 * hasard(i, 8)) + i * 2)), s = p(26 + 34 * hasard(i, 9)) * z;
			lueur(g, "eclat", cx + Math.cos(an) * r, oy + flotte + Math.sin(an) * r * .8, s, s, alpha(i % 3 == 0 ? 0xFFFFFFFF : vif, .95 * z * a));
		}
		int cy = (int) (oy + flotte);
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().scale((float) Math.max(.05, pose));
		g.pose().translate(-cx, -cy);
		lot.dessiner(g, cx, cy, 204);
		g.pose().popMatrix();
		g.nextStratum();

		double m = sort(k(t, revele + 160, 340)), v = Voile.mettre(Voile.part() * m);
		int y = oy + p(152) + (int) (p(18) * (1 - m)), w = Math.min(le - p(60), p(980)), clair = Suivi.melange(c, 0xFFFFFFFF, .3);
		int nw = Math.min(w, (int) (large(lot.nom(), GRAND) * 1.5));
		lueur(g, "halo", cx, y + p(46), Math.max(p(620), nw + p(420)), p(330), alpha(0xFF03060B, .86));      // les mots se lisent, même au milieu des rayons
		lueur(g, "halo", cx, y + p(40), Math.max(p(460), nw + p(220)), p(210), alpha(0xFF03060B, .7));
		if (!ligne.isEmpty()) centre(g, ligne, Suivi.GRAS, cx, y - p(10), ORCLAIR);
		y += p(36);
		grand(g, lot.nom(), cx, y, w, 0xFFFFFFFF);
		y += p(48);
		int l = large(lot.rarete(), Suivi.TITRE), f = p(170), un = Suivi.trait(2), z = l / 2 + p(28);
		for (int s = -1; s <= 1; s += 2) {
			int a0 = cx + s * z, n = 12;
			for (int i = 0; i < n; i++) { int x0 = a0 + s * f * i / n, x1 = a0 + s * f * (i + 1) / n; g.fill(Math.min(x0, x1), y, Math.max(x0, x1), y + un, alpha(clair, .9 * (1 - i / (double) n))); }
			g.pose().pushMatrix(); g.pose().translate(a0 - s * p(6), y + un / 2F); g.pose().rotate((float) (Math.PI / 4)); int q = p(9); Suivi.rect(g, -q / 2, -q / 2, q, q, clair); g.pose().popMatrix();
		}
		centre(g, lot.rarete(), Suivi.TITRE, cx, y, clair);
		Voile.mettre(v);

		double d = sort(k(t, revele + 380, 340));
		v = Voile.mettre(Voile.part() * d);
		y += p(34) + (int) (p(12) * (1 - d));
		contenu(g, lot, cx, y, w);
		Voile.mettre(v);
	}

	/** Le nom du lot, une fois et demie plus grand que le titre d'une fenêtre, et net : la police faite pour une plus grande taille d'interface. Trop long, il reprend la taille d'un titre. */
	private static void grand(GuiGraphicsExtractor g, String s, int cx, int milieu, int w, int c) {
		int e = Polices.echelle(), k = Math.min(Polices.MAX, (int) Math.round(e * 1.5));
		var police = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "tera_titre_" + k));
		var suite = Component.literal(s).withStyle(x -> x.withFont(police)).getVisualOrderText();
		int l = (int) Math.ceil(Minecraft.getInstance().font.getSplitter().stringWidth(suite) * k);
		if (l > w) { centre(g, s, large(s, GRAND) <= w ? GRAND : Suivi.TITRE, cx, milieu, c); return; }
		int o = Suivi.trait(2), base = milieu + (int) Math.round(p(31) * .3 * k / e) - 7 * k;
		for (int i = 0; i < 2; i++) {
			g.pose().pushMatrix();
			g.pose().translate(cx - l / 2, base + (i == 0 ? o : 0));
			g.pose().scale(k);
			g.text(Minecraft.getInstance().font, suite, 0, 0, i == 0 ? 0xA0000000 : c, false);
			g.pose().popMatrix();
		}
	}

	/** Ce qui arrive vraiment dans le sac : chaque objet et combien, puis les marques. */
	private static void contenu(GuiGraphicsExtractor g, Lot l, int cx, int y, int w) {
		List<Lot.Objet> o = l.objets().size() == 1 && l.objets().get(0).n().equals("1") ? List.of() : l.objets();
		int k = p(40), ec = p(26), somme = -ec, n = 0;
		for (Lot.Objet x : o) { int q = k + p(10) + large(x.dit(), Suivi.BUT) + ec; if (somme + q > w && n > 0) break; somme += q; n++; }
		if (n > 0) {
			int x = cx - somme / 2;
			for (Lot.Objet q : o.subList(0, n)) { cellule(g, x, y, k, LISERE, false); Lot.dessiner(g, q.image(), x + k / 2, y + k / 2, 32); x += k + p(10); x += texte(g, q.dit(), Suivi.BUT, x, y + k / 2, CLAIR) + ec; }
			y += k + p(6);
		}
		y += p(16);
		for (String s : l.lignes()) for (String q : Suivi.couper(s, Suivi.BUT, w, 2)) { centre(g, q, Suivi.BUT, cx, y, s.startsWith("+") ? ORCLAIR : DOUX); y += p(26); }
	}

	/** Des étincelles jaillissent du coffre, puis montent en flottant ; à la révélation, elles éclatent autour du lot. Rien n'est gardé : tout vient de l'heure. */
	private void grains(GuiGraphicsExtractor g, double t, int cx, int bouche, double yy, int c, int vif, int rang, double vu) {
		int n = 34 + rang * 14;
		for (int i = 0; i < n; i++) {
			double r = hasard(i, 1), q = hasard(i, 2), z = hasard(i, 3), vie = 900 + 900 * z, u = (t - ouvre - 500 * r) / vie;
			if (u < 0) continue;
			int tour = (int) u;
			if (t > revele + 200 && tour > (revele - ouvre) / vie + 1) continue;
			u -= tour;
			double an = (q - .5) * 1.5, force = p(260 + 330 * z), px = cx + Math.sin(an) * force * sort(u) * .8, py = bouche - Math.cos(an) * force * sort(u) * 1.25 + p(150) * u * u, a = Math.sin(Math.PI * Math.pow(u, .6)), s = Math.max(2, p(3 + 4 * hasard(i, 4)) * (1 - .5 * u));
			lueur(g, "halo", px, py, s * 7, s * 7, alpha(c, .55 * a));
			Suivi.rect(g, (int) (px - s / 2), (int) (py - s / 2), (int) s, (int) s, alpha(i % 4 == 0 ? 0xFFFFFFFF : vif, a));
		}
		double b = k(t, revele, 1100);
		if (vu > 0 && b < 1) for (int i = 0; i < 26 + rang * 16; i++) {
			double an = Math.PI * 2 * hasard(i, 11), d = p(120) + p(180 + 360 * hasard(i, 12)) * sort(b), a = (1 - b) * (.6 + .4 * hasard(i, 13)), s = Math.max(2, p(4 + 4 * hasard(i, 14)) * (1 - .4 * b)), px = cx + Math.cos(an) * d, py = yy + Math.sin(an) * d * .85 + p(80) * b * b;
			lueur(g, "halo", px, py, s * 7, s * 7, alpha(c, .6 * a));
			Suivi.rect(g, (int) (px - s / 2), (int) (py - s / 2), (int) s, (int) s, alpha(i % 3 == 0 ? 0xFFFFFFFF : vif, a));
		}
	}
}
