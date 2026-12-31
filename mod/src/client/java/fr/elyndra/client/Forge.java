package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

/** Ce que la forge et le Maître des glyphes dessinent pareil : lueurs, rangées, ce qu'il faut payer, « avant, après ». */
final class Forge {
	private Forge() {}
	static final int VIOLET = 0xFFC9B8FF, CIEL = 0xFF9FE8FF, DOUCE = 0xFFFFC98A;

	/** halo, rayons, marteau, cle ou glyphe (outils/forge.py). */
	static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, double taille, int c) {
		int t = p(taille), n = quoi.equals("halo") || quoi.equals("rayons") ? 256 : 192;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + quoi + ".png"), cx - t / 2, cy - t / 2, 0F, 0F, t, t, n, n, n, n, c);
	}
	/** « avant, flèche, après » centré. */
	static void passage(GuiGraphicsExtractor g, String a, String b, int cx, int milieu, int ca, int cb) {
		int la = large(a, SOMME), lb = large(b, SOMME), f = p(34), e = p(18), x = cx - (la + lb + f + 2 * e) / 2;
		texte(g, a, SOMME, x, milieu, ca);
		signe(g, "vers", x + la + e + f / 2, milieu + p(2), 34, SIGNE);
		texte(g, b, SOMME, x + la + 2 * e + f, milieu, cb);
	}
	/** Une ligne d'avant et d'après. */
	static void compare(GuiGraphicsExtractor g, String quoi, String a, @Nullable String b, int x, int milieu, int w) {
		int bord = b == null ? x + w - large(a, Suivi.GRAS) : x + w - p(114) - large(a, Suivi.GRAS);
		coupe(g, quoi, Suivi.BUT, x, milieu, bord - p(8) - x, DOUX);
		if (b == null) { droite(g, a, Suivi.GRAS, x + w, milieu, CLAIR); return; }
		droite(g, b, Suivi.GRAS, x + w, milieu, VERT);
		int d = x + w - p(96);
		signe(g, "vers", d, milieu + p(1), 18, SIGNE);
		droite(g, a, Suivi.GRAS, d - p(18), milieu, CLAIR);
	}
	/** Une chose à payer : ce qu'il faut, ce qu'on a. image nulle : des pièces. */
	static void besoin(GuiGraphicsExtractor g, @Nullable Apparence image, String nom, long faut, long a, int x, int y, int w) {
		boolean ok = a >= faut;
		int h = p(62), my = y + h / 2;
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), ok ? FIN : 0xFF9C5A48);
		if (image == null) Tera.piece(g, x + p(34), my, 40); else image.dessiner(g, x + p(34), my, 48);
		int d = x + w - p(38) - large(argent(faut), Suivi.GRAS);
		String tuas = EcranMenu.tr("forge.tuas", argent(a));
		int haut = x + p(68) + large(tuas, Suivi.FIN) + p(8) > d ? my - p(12) : my;                       // une grosse bourse : le prix monte sur la première ligne
		coupe(g, nom, Suivi.BUT, x + p(68), my - p(12), d - p(8) - x - p(68), CLAIR);
		texte(g, tuas, Suivi.FIN, x + p(68), my + p(12), ok ? DOUX : REFUS);
		signe(g, ok ? "coche" : "croix", x + w - p(20), my, 18, ok ? VERT : REFUS);
		droite(g, argent(faut), Suivi.GRAS, x + w - p(38), haut, ok ? ORCLAIR : REFUS);
	}
	static void bourse(GuiGraphicsExtractor g, int droite, int milieu, long n) {
		String s = EcranMenu.tr("forge.pieces", argent(n));
		int l = large(s, Suivi.GRAS);
		texte(g, s, Suivi.GRAS, droite - l, milieu, ORCLAIR);
		Tera.piece(g, droite - l - p(20), milieu, 28);
	}
	/** Le fond d'une rangée de liste. */
	static void rang(GuiGraphicsExtractor g, boolean ici, boolean sur, int x, int y, int w, int h) {
		if (ici) { g.fillGradient(x, y, x + w, y + h, 0xC06B5423, 0x603A2D10); cadre(g, x, y, w, h, Suivi.trait(2), OR); return; }
		Suivi.rect(g, x, y, w, h, 0x90060B12);
		if (sur) Suivi.rect(g, x, y, w, h, 0x12FFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), sur ? BORD : FIN);
	}
	/** Une pièce de la liste de gauche. */
	static void rangee(GuiGraphicsExtractor g, @Nullable Apparence image, String nom, String sous, int c, @Nullable String fin, int cf, boolean ici, boolean sur, int x, int y, int w, int h) {
		rang(g, ici, sur, x, y, w, h);
		int k = p(60), kx = x + p(10), ky = y + (h - k) / 2, l = fin == null ? 0 : large(fin, GROS), n = w - p(82) - l - p(18);
		cellule(g, kx, ky, k, image == null ? 0xFF2B3947 : 0xFF3F627F, false);
		if (image != null) image.dessiner(g, kx + k / 2, ky + k / 2, 48);
		texte(g, court(nom, Suivi.GRAS, n), Suivi.GRAS, x + p(82), y + h / 2 - p(13), image == null ? GRIS : CLAIR);
		if (!sous.isEmpty()) texte(g, court(sous, Suivi.FIN, n), Suivi.FIN, x + p(82), y + h / 2 + p(13), c);
		if (fin != null) droite(g, fin, GROS, x + w - p(14), y + h / 2, cf);
	}
	/** Trop long : « Grand heaume du Veilleur » devient « Grand heaume », sinon on coupe. */
	static String court(String s, int police, int w) {
		if (police >= SOMME) {                                                    // les grandes lettres : Suivi ne les connaît pas
			if (large(s, police) <= w) return s;
			int n = s.length();
			while (n > 1 && large(s.substring(0, n).stripTrailing() + "…", police) > w) n--;
			return s.substring(0, n).stripTrailing() + "…";
		}
		if (large(s, police) <= w) return s;
		for (String q : new String[] { " du ", " des ", " de " }) { int i = s.indexOf(q); if (i > 3 && large(s.substring(0, i), police) <= w) return s.substring(0, i); }
		List<String> l = Suivi.couper(s, police, w, 1);
		return l.isEmpty() ? s : l.get(0);
	}
	/** Un nom centré qui tient toujours. */
	static void titre(GuiGraphicsExtractor g, String s, int cx, int milieu, int w, int c) {
		int police = large(s, GRAND) <= w ? GRAND : Suivi.GRAS;
		centre(g, court(s, police, w), police, cx, milieu, c);
	}
	/** Plusieurs lignes. Rend le milieu de la ligne d'après. */
	static int lignes(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int pas, int max, int c, boolean centre) {
		for (String q : Suivi.couper(s, police, w, max)) { if (centre) centre(g, q, police, x + w / 2, milieu, c); else texte(g, q, police, x, milieu, c); milieu += pas; }
		return milieu;
	}
	/** Le petit repère de défilement, à droite d'une liste. */
	static void defile(GuiGraphicsExtractor g, int x, int y, int h, int haut, int vus, int tout) {
		if (tout <= vus) return;
		Suivi.rect(g, x, y, p(4), h, 0xFF0A131E);
		int l = Math.max(p(20), h * vus / tout);
		Suivi.rect(g, x, y + (h - l) * haut / (tout - vus), p(4), l, 0xFF6B5423);
	}
	static void bandeau(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
		g.fillGradient(x, y, x + w, y + h, 0x3C000000 | c & 0xFFFFFF, 0x10000000 | c & 0xFFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), Suivi.melange(c, 0xFF000000, .35));
	}
	/** 25 dixièmes : « 2,5 % ». */
	static String part(int dixiemes, String signe) {
		if (dixiemes == 0) return "0 %";
		String v = dixiemes / 10 + (dixiemes % 10 == 0 ? "" : EcranMenu.tr("forge.virgule") + dixiemes % 10);
		return signe + " " + v + " %";
	}
}
