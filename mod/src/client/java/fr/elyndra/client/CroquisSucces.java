package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * CROQUIS, à faire valider : les succès façon MMORPG. Rien n'est branché, tout est inventé ici. 0 la page, 1 une catégorie, 2 l'obtention, 3 la bannière légendaire, 4 « Premier sur Elyndra ».
 * Seulement dans la branche d'essai.
 */
public final class CroquisSucces extends FenetreTera {
	private static final int L = 1280, H = 800;
	private static final String[] ONGLETS = { "Personnage", "Quêtes", "Exploits", "Collection", "Ville", "Garde-robe" }, SIGNES = { "perso", "quete", "exploit", "collection", "ville", "garde" };
	private static final String[] METAUX = { "", "Bronze", "Argent", "Or", "Améthyste" };
	private static final int[] TEINTES = { 0xFF4A6178, 0xFFE7A271, 0xFFD6E0EE, 0xFFFFD56C, 0xFFC99BFF }, POINTS = { 0, 5, 10, 20, 40 };
	private static final int VIOLET = 0xFFC99BFF;

	private record Famille(int cat, String cle, String nom, String phrase, int[] paliers, int valeur) {
		int rang() { int r = 0; while (r < paliers.length && valeur >= paliers[r]) r++; return paliers.length == 1 && r == 1 ? 4 : r; }
		int medailles() { int r = 0; while (r < paliers.length && valeur >= paliers[r]) r++; return r; }
		int points() { if (paliers.length == 1) return rang() == 4 ? 40 : 0; int n = 0; for (int i = 1; i <= rang(); i++) n += POINTS[i]; return n; }
		int suivant() { return paliers[Math.min(medailles(), paliers.length - 1)]; }
	}
	private static Famille f(int cat, String cle, String nom, String phrase, int valeur, int... paliers) { return new Famille(cat, cle, nom, phrase, paliers, valeur); }
	private static final String[] CATS = { "Vue d'ensemble", "Aventure", "Combat", "Donjons", "Exploration", "Collection", "Savoir-faire", "Communauté", "Secrets" };
	private static final String[] CATS_SIGNES = { "exploit", "livre", "epees", "coffre", "carte", "collection", "marteau", "groupe", "attente" };
	private static final List<Famille> TOUT = List.of(
		f(1, "niveau", "La flamme grandit", "Atteindre le niveau %s", 31, 5, 15, 25, 35), f(1, "temps", "Loin de chez soi", "Passer %s heures sur Elyndra", 212, 5, 50, 200, 500),
		f(1, "quetes", "Parole tenue", "Terminer %s quêtes", 27, 1, 10, 25, 50), f(1, "histoire", "Page après page", "Lire %s chapitres de l'histoire", 6, 1, 5, 10, 15),
		f(2, "monstres", "Nuits agitées", "Vaincre %s monstres", 5214, 100, 1000, 5000, 20000), f(2, "creatures", "Naturaliste armé", "Vaincre %s espèces du bestiaire", 11, 3, 7, 12, 16),
		f(2, "duels", "En face à face", "Gagner %s duels", 7, 1, 10, 25, 50), f(2, "demesures", "Plus gros que prévu", "Vaincre %s créatures démesurées", 14, 1, 10, 40, 100),
		f(3, "portes", "Derrière la porte", "Vaincre %s gardiens différents", 5, 1, 3, 5, 7), f(3, "tenir", "Sans tomber", "Vaincre %s gardiens sans mourir", 12, 1, 5, 15, 40),
		f(3, "ensemble", "Coude à coude", "Finir %s donjons à trois ou plus", 8, 1, 10, 25, 50), f(3, "fond", "Habitué des profondeurs", "Vaincre %s gardiens de donjon", 163, 5, 25, 75, 150),
		f(3, "seigneurs", "Fléau des Seigneurs", "Vaincre 25 fois chaque gardien de donjon", 4, 8),
		f(4, "monde", "Le monde est grand", "Parcourir %s kilomètres", 330, 10, 50, 200, 500), f(4, "lieux", "Carte en main", "Découvrir %s lieux", 17, 3, 8, 15, 25), f(4, "anneaux", "Un anneau de plus", "Gagner %s médailles de balai", 2, 1, 3, 6, 10),
		f(5, "poissons", "Patience et hameçons", "Faire %s prises à la pêche", 412, 25, 250, 1000, 5000), f(5, "insectes", "Filet à la main", "Capturer %s insectes", 96, 10, 100, 500, 2000), f(5, "especes", "Tout noter", "Découvrir %s espèces de poissons et d'insectes", 38, 10, 25, 40, 55),
		f(5, "montures", "Une écurie bien remplie", "Posséder %s montures", 12, 1, 10, 25, 50), f(5, "pieces", "Ça sonne dans la poche", "Avoir %s pièces en bourse", 12480, 1000, 50000, 1000000, 10000000), f(5, "familiers", "Petite compagnie", "Accueillir %s familiers", 18, 1, 8, 20, 40), f(5, "allure", "Belle allure", "Posséder %s cosmétiques", 12, 3, 10, 20, 35),
		f(6, "cuisine", "Cuillère en bois", "Réussir %s plats différents", 20, 1, 8, 20, 28), f(6, "forge", "Encore un coup de marteau", "Réussir %s améliorations à la forge", 22, 1, 15, 50, 120), f(6, "etabli", "De mes mains", "Fabriquer %s objets différents", 21, 5, 20, 50, 100),
		f(7, "ville", "Un toit à partager", "Vivre dans une ville de %s habitants", 5, 1, 3, 8, 15), f(7, "mecene", "Pierre après pierre", "Donner %s pièces au chantier de Velika", 6200, 100, 5000, 50000, 250000), f(7, "votes", "Crieur public", "Voter %s fois pour Elyndra", 31, 1, 25, 100, 365), f(7, "forum", "Habitué de la Taverne", "Écrire %s messages sur le forum", 3, 1, 10, 50, 200),
		f(7, "relever", "Main tendue", "Aider %s fois quelqu'un à vaincre un gardien pour la première fois", 11, 1, 10, 40, 100), f(7, "groupe", "Bonne compagnie", "Vaincre un gardien avec %s joueurs différents", 3, 1, 5, 15, 30), f(7, "courrier", "Pour toi", "Offrir un cadeau à %s amis différents", 4, 1, 3, 8, 15));
	private static Famille de(String cle) { for (Famille q : TOUT) if (q.cle.equals(cle)) return q; throw new IllegalStateException(cle); }
	private static final int[] SEUILS = { 100, 300, 600, 1000, 1500, 2000 };
	private static final String[] PRIX = { "Lueur naissante", "Ceinture aux médailles", "Mémoire de Velika", "Couronne d'améthyste", "Étoile d'Elina", "Ailes de l'Aube" }, SORTE = { "Titre", "Cosmétique, à la taille", "Titre", "Cosmétique, sur la tête", "Titre", "Cosmétique, dans le dos" };

	private static int etat;
	private static double instant = .55;
	public static int taille = 4;
	private CroquisSucces() { super(Component.literal("Croquis")); }
	/** instant : où en est l'animation (0 à 1), ou l'heure de la scène du dragon (secondes). */
	public static void ouvrir(int e, double quand) { etat = e; instant = quand; if (e == 4 && DragonModele.pret()) dragon(quand); Minecraft.getInstance().gui.setScreen(new CroquisSucces()); }
	public static void feu(int n) { boolean m = Sons.muet; Sons.muet = false; FeuxMonde.tir(n, true); Sons.muet = m; }

	private static String nb(long n) { return n >= 1000000 ? n / 1000000 + " M" : argent(n); }
	private static int total() { int n = 0; for (Famille q : TOUT) n += q.points(); return n; }
	private static int alpha(int c, double a) { return (int) Math.round(255 * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }

	/** k : 1, 2, 3 ou 4 pixels d'écran par pixel d'image (à la taille 4). */
	private static void medaille(GuiGraphicsExtractor g, String cle, int rang, int cx, int cy, int k, int c) {
		int w = p(34 * k), h = p(42 * k);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/succes/" + cle + "-" + Math.max(1, rang) + ".png"), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 34, 42, 34, 42, c);
	}
	private static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int w, int h, int c) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + quoi + ".png"), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 256, 256, 256, 256, c);
	}
	private static void rayons(GuiGraphicsExtractor g, int cx, int cy, int t, double tour, int c) {
		g.pose().pushMatrix(); g.pose().translate(cx, cy); g.pose().rotate((float) tour); lueur(g, "rayons", 0, 0, t, t, c); g.pose().popMatrix();
	}
	/** Les lettres des grands noms (Marcellus), plus grandes : k de 4 (31 points de haut) à 10. */
	private static int grand(GuiGraphicsExtractor g, String s, int k, int cx, int milieu, int c) {
		FormattedCharSequence t = Component.literal(s).withStyle(x -> x.withFont(new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "tera_titre_" + k)))).getVisualOrderText();
		var police = Minecraft.getInstance().font;
		int w = (int) Math.ceil(police.getSplitter().stringWidth(t) * k), x = cx - w / 2, base = (int) Math.round(milieu + .3 * 31 * k / 4.0) - 7 * k;
		for (int[] o : new int[][] { { -2, 1, 0x60 }, { 2, 1, 0x70 }, { 0, 3, 0xA0 }, { 0, 0, 0 } }) {
			g.pose().pushMatrix(); g.pose().translate(x + o[0], base + o[1]); g.pose().scale(k);
			if (o[2] == 0) { g.text(police, t, 0, 0, c, false); g.text(police, t, 0, 0, c & 0xFFFFFF | 0x70000000, false); } else g.text(police, t, 0, 0, o[2] << 24, false);
			g.pose().popMatrix();
		}
		return w;
	}
	private static void losange(GuiGraphicsExtractor g, double x, double y, int s, int c) {
		g.pose().pushMatrix(); g.pose().translate((float) x, (float) y); g.pose().rotate((float) (Math.PI / 4)); Suivi.rect(g, -s / 2, -s / 2, s, s, c); g.pose().popMatrix();
	}
	/** Un trait qui s'éteint vers les deux bouts. */
	private static void trait(GuiGraphicsExtractor g, int cx, int y, int demi, int t, int c) {
		int n = 48;
		for (int i = 0; i < n; i++) { int a = demi * i / n, b = demi * (i + 1) / n; double k = Math.pow(1 - i / (double) n, 1.3); int q = alpha(c, (c >>> 24) / 255.0 * k); g.fill(cx + a, y, cx + b, y + t, q); g.fill(cx - b, y, cx - a, y + t, q); }
	}
	/** Une bande de nuit, pleine au milieu, qui se fond de chaque côté. */
	private static void bande(GuiGraphicsExtractor g, int cx, int y, int plein, int fond, int h, int c, double force) {
		g.fill(cx - plein, y, cx + plein, y + h, alpha(c, force));
		int n = 40;
		for (int i = 0; i < n; i++) { double u = (i + .5) / n, k = 1 - u * u * (3 - 2 * u); int a = plein + fond * i / n, b = plein + fond * (i + 1) / n, q = alpha(c, force * k); g.fill(cx + a, y, cx + b, y + h, q); g.fill(cx - b, y, cx - a, y + h, q); }
	}
	private static double hasard(int i, int k) { double a = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453; return a - Math.floor(a); }

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		switch (etat) {
			case 0, 1 -> profil(g, le, he);
			case 2 -> obtention(g, le / 2);
			case 3 -> legendaire(g, le / 2);
			default -> premier(g, le / 2);
		}
	}

	// ------------------------------------------------------------------ la page, dans le profil

	private void profil(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = (he - h) / 2 - p(24), m = p(20), v = VOIES[1];
		fenetre(g, x, y, w, h, v);
		embleme(g, 1, x + m, y + p(14), p(76));
		int l = texte(g, "Kael", GROS, x + p(112), y + p(35), CLAIR);
		texte(g, "Mémoire de Velika", Suivi.GRAS, x + p(112) + l + p(16), y + p(38), Tera.TITRE);
		l = texte(g, "Pyromancien, niveau 31", Suivi.BUT, x + p(112), y + p(74), v);
		barre(g, x + p(112) + l + p(20), y + p(70), p(220), p(10), .62, v);
		texte(g, "encore 2 480 pour le niveau 32", Suivi.LETTRE, x + p(112) + l + p(254), y + p(75), PALE);
		signe(g, "croix", x + w - p(30), y + p(30), 18, DOUX);
		int bw = p(200);
		bouton(g, "Autres joueurs", "loupe", x + w - p(62) - bw, y + p(16), bw, p(36), 0, false);
		int n = large("12 480 pièces", Suivi.GRAS);
		texte(g, "12 480 pièces", Suivi.GRAS, x + w - m - n, y + p(76), ORCLAIR);
		piece(g, x + w - m - n - p(20), y + p(76), 24);
		int oy = y + p(104), oh = p(50), ow = (w - 2 * m) / 6;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 6; i++) {
			boolean la = i == 2;
			int ox = x + m + i * ow, tl = large(ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT), a = ox + (ow - tl - p(34)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			signe(g, SIGNES[i], a + p(12), oy + oh / 2, 24, la ? ORCLAIR : SIGNE);
			texte(g, ONGLETS[i], la ? Suivi.GRAS : Suivi.BUT, a + p(34), oy + oh / 2, la ? CLAIR : DOUX);
		}
		int cx = x + m, cy = oy + oh + p(18), ch = p(566), by = y + h - p(26), nav = p(284);
		rayon(g, cx, cy, nav, ch);
		if (etat == 0) ensemble(g, cx + nav + p(16), cy, w - 2 * m - nav - p(16), ch); else categorie(g, cx + nav + p(16), cy, w - 2 * m - nav - p(16), ch);
		signe(g, "oeil", x + m + p(12), by, 24, VERT);
		int la = texte(g, "Tout le monde voit cette page", Suivi.FIN, x + m + p(34), by, CLAIR);
		texte(g, "La cacher", Suivi.FIN, x + m + p(34) + la + p(16), by, SIGNE);
	}

	/** À gauche : les catégories, où on en est dans chacune, puis ce que l'onglet montrait déjà. */
	private void rayon(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, FIN);
		int pas = p(48), yy = y + p(8), choix = etat == 0 ? 0 : 3;
		for (int i = 0; i < CATS.length; i++, yy += pas) {
			boolean la = i == choix;
			if (la) { Suivi.fond(g, x + p(8), yy, w - p(16), pas - p(4), p(60), 0xA06B5423); Suivi.rect(g, x + p(8), yy, p(3), pas - p(4), OR); }
			signe(g, CATS_SIGNES[i], x + p(34), yy + p(22), 24, la ? ORCLAIR : i == 8 ? VIOLET : SIGNE);
			texte(g, CATS[i], la ? Suivi.GRAS : Suivi.BUT, x + p(58), yy + p(i == 0 || i == 8 ? 22 : 17), la ? CLAIR : DOUX);
			if (i == 0) { droite(g, nb(total()), Suivi.LETTRE, x + w - p(20), yy + p(23), ORCLAIR); continue; }
			if (i == 8) { droite(g, "2 trouvés", Suivi.LETTRE, x + w - p(20), yy + p(23), VIOLET); continue; }
			int a = 0, t = 0;
			for (Famille q : TOUT) if (q.cat == i) { a += q.medailles(); t += q.paliers.length; }
			droite(g, a + " sur " + t, Suivi.LETTRE, x + w - p(20), yy + p(18), la ? ORCLAIR : PALE);
			barre(g, x + p(58), yy + p(33), w - p(78), p(6), a / (double) t, la ? OR : SIGNE);
		}
		filet(g, x + p(18), yy + p(8), w - p(36));
		yy += p(18);
		texte(g, "Titres", Suivi.BUT, x + p(58), yy + p(18), DOUX); signe(g, "couronne", x + p(34), yy + p(18), 24, SIGNE); droite(g, "4", Suivi.LETTRE, x + w - p(20), yy + p(19), PALE);
		texte(g, "Statistiques", Suivi.BUT, x + p(58), yy + p(60), DOUX); signe(g, "pied", x + p(34), yy + p(60), 24, SIGNE);
	}

	private void ensemble(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int haut = p(206), pts = total(), suiv = 0;
		while (suiv < SEUILS.length - 1 && pts >= SEUILS[suiv]) suiv++;
		// le total, et le chemin des récompenses
		panneau(g, x, y, w, haut, 0xFF6B5423);
		g.fillGradient(x, y, x + w, y + haut, 0x386B5423, 0x046B5423);
		int cx = x + p(120), cy = y + p(88);
		g.enableScissor(x + 1, y + 1, x + p(250), y + haut - 1);
		rayons(g, cx, cy, p(330), .3, 0x30FFD98A);
		lueur(g, "halo", cx, cy, p(260), p(210), 0x48FFC860);
		g.disableScissor();
		centre(g, nb(pts), SOMME, cx, cy - p(6), 0xFFFFF0C8);
		int med = 0; for (Famille q : TOUT) med += q.medailles();
		centre(g, "points de succès", Suivi.FIN, cx, y + p(130), DOUX);
		centre(g, med + " médailles", Suivi.LETTRE, cx, y + p(158), PALE);
		int tx = x + p(256), tw = w - p(256) - p(26);
		texte(g, "Prochaine récompense", Suivi.FIN, tx, y + p(26), DOUX);
		int nl = texte(g, PRIX[suiv], GRAND, tx, y + p(56), Tera.TITRE);
		texte(g, SORTE[suiv], Suivi.FIN, tx + nl + p(16), y + p(59), PALE);
		droite(g, "Encore " + nb(SEUILS[suiv] - pts) + " points", Suivi.GRAS, x + w - p(26), y + p(28), ORCLAIR);
		int ly = y + p(128), c0 = tx + p(30), pas = (tw - p(60)) / (SEUILS.length - 1), avant = suiv == 0 ? 0 : SEUILS[suiv - 1];
		double part = (pts - avant) / (double) (SEUILS[suiv] - avant);
		Suivi.rect(g, c0, ly - p(4), pas * (SEUILS.length - 1), p(8), 0xFF050A11);
		int lu = suiv == 0 ? 0 : (int) (pas * (suiv - 1 + part));
		g.fillGradient(c0, ly - p(3), c0 + lu, ly + p(3), 0xFFFFE08A, 0xFFB8862E);
		cadre(g, c0, ly - p(4), pas * (SEUILS.length - 1), p(8), Suivi.trait(1), LISERE);
		lueur(g, "halo", c0 + lu, ly, p(40), p(40), 0xB0FFE9A8);
		for (int i = 0; i < SEUILS.length; i++) {
			boolean eu = i < suiv, la = i == suiv;
			int px = c0 + i * pas, t = p(la ? 68 : 52);
			if (la) lueur(g, "halo", px, ly, p(170), p(170), 0x70FFC860);
			Suivi.rect(g, px - t / 2, ly - t / 2, t, t, 0xFF0A131E);
			Tera.cellule(g, px - t / 2, ly - t / 2, t, eu ? 0xFFB8903F : 0xFF35506A, la);
			switch (i) {
				case 1 -> medaille(g, "niveau", 3, px, ly - p(1), 1, 0xFFFFFFFF);
				case 3 -> Dessins.ombre(g, "elyndra:vl_couronne", px, ly, 48, 0xFF27405A, 0xFFFFD27A);
				case 5 -> Dessins.ombre(g, "elyndra:cos_ic_ailes_etoile_nord", px, ly, 44, 0xFF27405A, 0xFF7FA8D0);
				default -> signe(g, "couronne", px, ly, 24, eu ? ORCLAIR : 0xFF4A6178);
			}
			if (eu) { Suivi.rect(g, px + t / 2 - p(17), ly - t / 2, p(17), p(17), 0xD0101E14); signe(g, "coche", px + t / 2 - p(8), ly - t / 2 + p(9), 18, VERT); }
			centre(g, nb(SEUILS[i]), la ? Suivi.GRAS : Suivi.LETTRE, px, ly + p(la ? 54 : 48), la ? ORCLAIR : eu ? DOUX : PALE);
		}
		// les derniers obtenus
		int y2 = y + haut + p(28);
		partie(g, "Derniers obtenus", x, y2, w);
		String[] ds = { "cuisine", "monstres", "relever", "familiers" }, quand = { "aujourd'hui", "hier", "mardi", "le 24 décembre" };
		int gap = p(14), cw = (w - 3 * gap) / 4, hc = p(172), yc = y2 + p(20);
		for (int i = 0; i < 4; i++) {
			Famille q = de(ds[i]);
			int px = x + i * (cw + gap), mi = px + cw / 2, r = q.rang(), c = TEINTES[r];
			panneau(g, px, yc, cw, hc, i == 0 ? c : FIN);
			g.fillGradient(px + 1, yc + 1, px + cw - 1, yc + p(112), alpha(c, i == 0 ? .26 : .15), alpha(c, 0));
			if (i == 0) lueur(g, "halo", mi, yc + p(54), p(170), p(150), alpha(c, .4));
			medaille(g, q.cle, r, mi, yc + p(54), 2, 0xFFFFFFFF);
			centre(g, court(q.nom, Suivi.GRAS, cw - p(14)), Suivi.GRAS, mi, yc + p(118), CLAIR);
			String a = METAUX[r] + ", " + quand[i];
			centre(g, a, Suivi.FIN, mi, yc + p(146), i == 0 ? c : DOUX);
		}
		// ceux qui sont tout près
		int y3 = yc + hc + p(26);
		partie(g, "Tu y es presque", x, y3, w);
		String[] ps = { "especes", "insectes", "tenir" };
		int pw = (w - 2 * gap) / 3, yp = y3 + p(20), hp = y + h - yp;
		for (int i = 0; i < 3; i++) {
			Famille q = de(ps[i]);
			int px = x + i * (pw + gap), c = TEINTES[Math.min(4, q.rang() + 1)], tx3 = px + p(88), l3 = pw - p(88) - p(16);
			panneau(g, px, yp, pw, hp, FIN);
			medaille(g, q.cle, q.rang() + 1, px + p(46), yp + hp / 2, 2, 0xFF6F7C8C);
			texte(g, court(q.nom, Suivi.GRAS, l3), Suivi.GRAS, tx3, yp + p(24), CLAIR);
			barre(g, tx3, yp + p(43), l3, p(9), q.valeur / (double) q.suivant(), c);
			texte(g, METAUX[q.rang() + 1], Suivi.LETTRE, tx3, yp + p(70), c);
			droite(g, nb(q.valeur) + " sur " + nb(q.suivant()), Suivi.LETTRE, tx3 + l3, yp + p(70), DOUX);
		}
	}
	private static String court(String s, int police, int w) { return Suivi.couper(s, police, w, 1).get(0); }

	private void categorie(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int a = p(566), xb = x + a + p(14), b = w - a - p(14), pas = (h + p(8)) / 6, hl = pas - p(8), k = 0;
		List<Famille> l = new ArrayList<>();
		for (Famille q : TOUT) if (q.cat == 3) l.add(q);
		for (int i = 0; i < 6; i++) {
			int yy = y + i * pas, tx = x + p(92), lt = a - p(92) - p(18);
			Famille q = i < l.size() ? l.get(i) : null;
			boolean la = i == 1, secret = q == null, fini = q != null && q.medailles() == q.paliers.length;
			int r = secret ? 0 : q.rang(), c = secret ? VIOLET : TEINTES[Math.max(r, 0)];
			panneau(g, x, yy, a, hl, la ? OR : fini ? 0xFF6E4E9A : FIN);
			if (la) g.fillGradient(x + 1, yy + 1, x + a - 1, yy + hl - 1, 0x706B5423, 0x306B5423);
			else if (fini || secret) Suivi.rect(g, x + 1, yy + 1, a - 2, hl - 2, alpha(VIOLET, fini ? .10 : .04));
			medaille(g, secret ? "secret" : q.cle, secret ? 4 : r == 0 ? 4 : r, x + p(48), yy + hl / 2, 2, secret ? 0xFF8C86A0 : r == 0 ? 0xFF5B6674 : 0xFFFFFFFF);
			texte(g, secret ? "???" : q.nom, Suivi.GRAS, tx, yy + p(25), secret ? VIOLET : CLAIR);
			if (secret) { droite(g, "Secret", Suivi.LETTRE, x + a - p(18), yy + p(26), VIOLET); Suivi.couper("Quelqu'un, tout en bas, rêve qu'on l'applaudisse.", Suivi.FIN, lt, 1).forEach(s -> texte(g, s, Suivi.FIN, tx, yy + p(57), DOUX)); continue; }
			if (fini) {
				signe(g, "coche", x + a - p(27), yy + p(25), 24, VIOLET); droite(g, "Terminé", Suivi.FIN, x + a - p(46), yy + p(25), VIOLET);
				texte(g, phrase(q, q.paliers[q.paliers.length - 1]), Suivi.FIN, tx, yy + p(57), DOUX);
				continue;
			}
			int s = Math.min(4, r + 1), cs = q.paliers.length == 1 ? VIOLET : TEINTES[s];
			texte(g, phrase(q, q.suivant()), Suivi.FIN, tx, yy + p(50), DOUX);
			droite(g, nb(q.valeur) + " sur " + (q.paliers.length == 1 ? "?" : nb(q.suivant())), Suivi.GRAS, x + a - p(18), yy + p(25), la ? ORCLAIR : DOUX);
			barre(g, tx, yy + p(68), lt, p(8), q.valeur / (double) q.suivant(), cs);
		}
		// la fiche de celui qu'on a choisi
		Famille q = l.get(1);
		int mi = xb + b / 2, r = q.rang(), c = TEINTES[r], m = p(18);
		panneau(g, xb, y, b, h, FIN);
		g.fillGradient(xb + 1, y + 1, xb + b - 1, y + p(200), alpha(c, .20), alpha(c, 0));
		g.enableScissor(xb + 1, y + 1, xb + b - 1, y + h - 1);
		rayons(g, mi, y + p(88), p(400), .2, alpha(c, .14));
		lueur(g, "halo", mi, y + p(88), p(240), p(230), alpha(c, .34));
		g.disableScissor();
		medaille(g, q.cle, r, mi, y + p(84), 3, 0xFFFFFFFF);
		centre(g, q.nom, GRAND, mi, y + p(174), Tera.TITRE);
		centre(g, "Va au bout sans mourir une seule fois.", Suivi.FIN, mi, y + p(206), DOUX);
		centre(g, "Relevé par un allié ? C'est une chute aussi.", Suivi.FIN, mi, y + p(231), PALE);
		String[] dates = { "le 12 décembre", "le 27 décembre", "", "" };
		for (int i = 1; i <= 4; i++) {
			int yy = y + p(256) + (i - 1) * p(60), n = q.paliers[i - 1];
			boolean eu = i <= r, ici = i == r + 1;
			filet(g, xb + m, yy, b - 2 * m);
			medaille(g, q.cle, i, xb + m + p(20), yy + p(30), 1, eu ? 0xFFFFFFFF : 0xFF5B6674);
			texte(g, METAUX[i], Suivi.GRAS, xb + m + p(50), yy + p(20), eu || ici ? TEINTES[i] : PALE);
			texte(g, nb(n) + (n > 1 ? " gardiens" : " gardien"), Suivi.FIN, xb + m + p(50), yy + p(43), eu || ici ? DOUX : GRIS);
			droite(g, "+ " + POINTS[i] + " points", Suivi.FIN, xb + b - m, yy + p(20), eu ? VERT : ici ? CLAIR : GRIS);
			if (eu) droite(g, dates[i - 1], Suivi.LETTRE, xb + b - m, yy + p(43), PALE);
			else if (ici) { barre(g, xb + b - m - p(120), yy + p(39), p(120), p(8), q.valeur / (double) n, TEINTES[i]); }
		}
		filet(g, xb + m, y + p(496), b - 2 * m);
		signe(g, "groupe", xb + m + p(12), y + p(530), 24, SIGNE);
		texte(g, "Un joueur sur huit a cette médaille", Suivi.FIN, xb + m + p(36), y + p(530), DOUX);
	}
	private static String phrase(Famille q, int n) { String s = String.format(q.phrase, nb(n)); return s; }

	// ------------------------------------------------------------------ en jeu

	private static final Quads quads = new Quads();
	/** Des éclats qui partent en rond, et des étoiles qui scintillent. u : où en est l'éclat (0 à 1). */
	private static void eclats(GuiGraphicsExtractor g, int cx, int cy, double r, double u, int teinte, int n) {
		for (int i = 0; i < n; i++) {
			double a = Math.PI * 2 * (i + hasard(i, 1) * .8) / n, v = .55 + .75 * hasard(i, 2), d = r * (.42 + v * Math.pow(u, .55)), x = cx + Math.cos(a) * d, y = cy + Math.sin(a) * d * .86 + 26 * u * u;
			double al = Math.pow(1 - u, .7) * (.5 + .5 * hasard(i, 3));
			if (i % 3 == 0) quads.image(Quads.TRAIT, x, y, p(9 + 14 * v), p(7), a, Quads.teinte(teinte & 0xFFFFFF, al, .6));
			else if (i % 3 == 1) { double s = p(6 + 9 * hasard(i, 4)); quads.image(Quads.CASES[50], x, y, s * 1.6, s * 1.6, 0, Quads.teinte(0xFFFFFF, al, true)); }
			else { double s = p(2.4); quads.image(Quads.CASES[40], x, y, s * 3, s * 3, 0, Quads.teinte(teinte & 0xFFFFFF, al * .7, true)); quads.image(Quads.PLEIN, x, y, s * .6, s * .6, Math.PI / 4, Quads.teinte(0xFFF6D8, al, true)); }
		}
	}

	/** Le joueur vient de gagner la médaille d'or de « Sans tomber ». */
	private static void obtention(GuiGraphicsExtractor g, int cx) {
		Famille q = de("tenir");
		int r = 3, c = TEINTES[r], cy = p(taille == 4 ? 176 : 146), y = p(taille == 4 ? 262 : 212), h = p(136);
		double z = taille / 4.0;
		double u = instant;
		bande(g, cx, y, p(250), p(260), h, 0x060B12, .74);
		trait(g, cx, y, p(460), Suivi.trait(2), alpha(OR, .95)); trait(g, cx, y + h - Suivi.trait(2), p(460), Suivi.trait(2), alpha(OR, .75));
		lueur(g, "halo", cx, cy, p(420 * z), p(400 * z), alpha(c, .42));
		rayons(g, cx, cy, p(470 * z), .35 + u, alpha(0xFFE3A0, .34));
		quads.image(Quads.ONDE, cx, cy, p((96 + 120 * u) * z), p((96 + 120 * u) * z), 0, Quads.teinte(0xFFE3A0, .55 * (1 - u), true));
		eclats(g, cx, cy, p(150 * z), u, 0xFFD070, 54);
		quads.poser(g);
		medaille(g, q.cle, r, cx, cy, taille, 0xFFFFFFFF);
		quads.image(Quads.CASES[50], cx + p(40 * z), cy - p(38 * z), p(34), p(34), 0, Quads.teinte(0xFFFFFF, .95, true));
		quads.image(Quads.CASES[50], cx - p(48 * z), cy + p(46 * z), p(18), p(18), 0, Quads.teinte(0xFFFFFF, .7, true));
		quads.poser(g);
		losange(g, cx, y + h - 1, p(9), OR);
		grand(g, q.nom, 6, cx, y + p(46), 0xFFFFF0C8);
		centre(g, "Vaincre 15 gardiens de donjon sans mourir", Suivi.BUT, cx, y + p(82), CLAIR);
		String a = "Médaille d'or", b = "+ 20 points";
		int la = large(a, Suivi.GRAS), lb = large(b, Suivi.GRAS), e = p(30), x = cx - (la + lb + e) / 2;
		texte(g, a, Suivi.GRAS, x, y + p(112), c); losange(g, x + la + e / 2.0, y + p(113), p(6), 0xFF8FA5B8); texte(g, b, Suivi.GRAS, x + la + e, y + p(112), VERT);
	}

	private static Modele3D.Sujet ailes;
	/** Chez tous les autres : une bannière dorée, en haut, quelques secondes. */
	private static void legendaire(GuiGraphicsExtractor g, int cx) {
		if (ailes == null) ailes = Modele3D.croquis(JsonParser.parseString("{\"g\":\"objets\",\"l\":[{\"m\":\"elyndra:porte/ailes_givre_g\"},{\"m\":\"elyndra:porte/ailes_givre_d\"}]}").getAsJsonObject());
		int y = p(46), h = p(104), ox = cx - p(290), oy = y + h / 2, t = p(108);
		bande(g, cx, y, p(330), p(230), h, 0x0A0D12, .80);
		bande(g, cx, y, p(200), p(360), h, 0x6B4E16, .26);
		trait(g, cx, y, p(540), Suivi.trait(2), OR); trait(g, cx, y + h - Suivi.trait(2), p(540), Suivi.trait(2), OR);
		// l'objet, dans son losange d'or
		lueur(g, "halo", ox, oy, p(330), p(310), 0x70FFC24A);
		rayons(g, ox, oy, p(330), .5 + instant, 0x55FFDf9A);
		for (int[] z : new int[][] { { 112, 0xFF1A1206 }, { 106, 0xFFFFE08A }, { 101, 0xFF9A6A1C }, { 97, 0xFF0B1320 } }) losange(g, ox, oy, p(z[0]), z[1]);
		lueur(g, "halo", ox, oy, p(150), p(150), 0x707FB8FF);
		g.nextStratum();
		int vw = p(196), vh = p(158);
		Vitrine3D.poser(g, ailes, ox - vw / 2, oy - vh / 2 - p(4), vw, vh, 18 + 20 * instant, 8, ailes.echelle(vw, vh, 8), 0, 1);
		g.nextStratum();
		eclats(g, ox, oy, p(84), .42, 0xFFD070, 26);
		quads.poser(g);
		int x = cx - p(182);
		int l = texte(g, "Légendaire", Suivi.GRAS, x, y + p(24), 0xFFFFC94A);
		for (int i = 0; i < 3; i++) losange(g, x + l + p(18 + 13 * i), y + p(25), p(6), 0xFFE0A93C);
		int n = texte(g, "Lunaria", GROS, x, y + p(55), 0xFFFFE9B0);
		losange(g, x + n + p(20), y + p(57), p(9), 0xFFE0A93C);
		texte(g, "Ailes de Givre", GROS, x + n + p(40), y + p(55), 0xFFFFFFFF);
		texte(g, "Trouvaille d'un Coffre à Cosmétiques", Suivi.FIN, x, y + p(84), DOUX);
	}

	private static final Dragon mascotte = new Dragon();
	private static final DragonModele.Vue vue = new DragonModele.Vue("croquis");
	private static final List<DragonModele.Morceau> corps = new ArrayList<>();
	private static void dragon(double quand) {
		boolean m = Sons.muet;
		Sons.muet = true;
		mascotte.oublier(); mascotte.ecran(1920, 1080);
		for (int v = 1; v <= 3; v++) { mascotte.vote(v); mascotte.sauter(); }
		mascotte.coucou(true);
		for (int i = 0; i < 4000 && mascotte.temps() < quand; i++) { mascotte.avancer(.02); corps.clear(); mascotte.poser(new ArrayList<>(), corps); }
		Sons.muet = m;
	}
	/** La première fois que ça arrive sur Elyndra : une grande bannière, et la mascotte qui fait la fête. */
	private static void premier(GuiGraphicsExtractor g, int cx) {
		int y = p(138), h = p(200), cy = p(104);
		bande(g, cx, y, p(400), p(330), h, 0x0A0716, .82);
		bande(g, cx, y, p(220), p(460), h, 0x4A1F86, .34);
		for (int s = 0; s < 2; s++) { int yy = s == 0 ? y : y + h - p(3); trait(g, cx, yy, p(700), p(3), 0xFFFFD98A); trait(g, cx, yy + (s == 0 ? p(7) : -p(5)), p(560), Suivi.trait(1), 0xA0C99BFF); }
		lueur(g, "halo", cx, cy, p(480), p(360), 0x78A05CFF);
		rayons(g, cx, cy, p(460), .4, 0x60E8C8FF); rayons(g, cx, cy, p(350), 1.1, 0x50FFE3A0);
		quads.image(Quads.ONDE, cx, cy, p(134), p(134), 0, Quads.teinte(0xE2C4FF, .30, true));
		eclats(g, cx, cy, p(160), .45, 0xE0B8FF, 64);
		quads.poser(g);
		medaille(g, "especes", 4, cx, cy - p(2), 3, 0xFFFFFFFF);
		quads.image(Quads.CASES[50], cx + p(33), cy - p(34), p(36), p(36), 0, Quads.teinte(0xFFFFFF, 1, true));
		quads.poser(g);
		losange(g, cx, y + h - p(2), p(11), 0xFFFFD98A);
		centre(g, "Une première sur Elyndra", Suivi.GRAS, cx, y + p(54), 0xFFFFD98A);
		int l = grand(g, "Kael", 8, cx, y + p(98), 0xFFFFFFFF);
		for (int s = -1; s <= 1; s += 2) { losange(g, cx + s * (l / 2.0 + p(34)), y + p(100), p(9), VIOLET); losange(g, cx + s * (l / 2.0 + p(52)), y + p(100), p(6), 0xFFFFD98A); }
		centre(g, "a trouvé tous les poissons et tous les insectes", Suivi.NOM, cx, y + p(142), CLAIR);
		centre(g, "Son nom reste gravé pour toujours", Suivi.FIN, cx, y + p(172), 0xFFD9C2F5);
		// la mascotte, au bout de la bannière
		double k = Polices.echelle() / 4.0, e = 7.0, s = 2, tl = 118 * e, th = 96 * e;
		int pl = (int) Math.ceil(tl * k * s), ph = (int) Math.ceil(th * k * s), dx = cx - p(470), dy = y + p(92);
		lueur(g, "halo", dx, dy - p(10), p(400), p(380), 0x60A05CFF);
		vue.dessiner(pl, ph, pl / 2.0, ph * .56, Dragon.PENTE, mascotte.regard(e * k * s, 170, 1.8 * k * s, false), corps);
		g.nextStratum();
		vue.poser(g, dx - tl * k / 2, dy - th * k * .56, tl * k, th * k, pl, ph, 1);
		g.nextStratum();
		eclats(g, dx, dy - p(10), p(150), .5, 0xFFD98A, 26);
		quads.poser(g);
	}
}
