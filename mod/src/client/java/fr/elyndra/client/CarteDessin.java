package fr.elyndra.client;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/** Ce que la carte et la minicarte dessinent pareil : les textes, les icônes, les plaques. « px » : en pixels de l'écran, voir {@link CarteFormes#pixels}. */
final class CarteDessin {
	static final int BANDE1 = 0xFF1F5FA6, BANDE2 = 0xFF0C2846, VIF1 = 0xFF3F8FE0, VIF2 = 0xFF1A57A3, GRP1 = 0xFF3F6283, GRP2 = 0xFF233C55, ROSE = 0xFFFFC9D1, FOND_ROSE = 0xFF3A1220,
		VERT = 0xFF9DF08A, CIEL = 0xFF8FE0FF, JAUNE = 0xFFF7C64A;

	private static final FontDescription[] LIEU = suite("lieu"), CHIFFRE = suite("chiffre");
	private static FontDescription[] suite(String nom) {
		FontDescription[] l = new FontDescription[Polices.MAX + 1];
		for (int i = 1; i <= Polices.MAX; i++) l[i] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, nom + "_" + i));
		return l;
	}
	/** Les noms posés sur la carte, et les nombres à lire d'un coup d'œil. */
	static FontDescription lieu() { return LIEU[Polices.echelle()]; }
	static FontDescription chiffre() { return CHIFFRE[Polices.echelle()]; }

	private CarteDessin() {}

	static Font police() { return Minecraft.getInstance().font; }
	static MutableComponent t(String s, FontDescription f) { return Component.literal(s).withStyle(x -> x.withFont(f)); }
	static String tr(String cle, Object... a) { return Component.translatable("elyndra.carte." + cle, a).getString(); }
	static int large(String s, FontDescription f) { return police().width(t(s, f)); }
	static void ecrire(GuiGraphicsExtractor g, String s, FontDescription f, int x, int y, int c) { g.text(police(), t(s, f), x, y, c, false); }

	static String court(String s, FontDescription f, int w) {
		if (large(s, f) <= w) return s;
		int n = s.length();
		while (n > 1 && large(s.substring(0, n).strip() + "…", f) > w) n--;
		return s.substring(0, n).strip() + "…";
	}

	static int paragraphe(GuiGraphicsExtractor g, String s, FontDescription f, int x, int y, int w, int c) {
		List<FormattedCharSequence> l = police().split(t(s, f), w);
		for (FormattedCharSequence k : l) { g.text(police(), k, x, y, c, false); y += f == Polices.TEXTE || f == Polices.GRAS ? 10 : 8; }
		return y;
	}

	/** Un texte posé au pixel près, avec un liseré sombre s'il doit se lire sur le décor. */
	static void pxTexte(GuiGraphicsExtractor g, String s, FontDescription f, double x, double y, int c, boolean lisere) {
		int e = Polices.echelle();
		Component t = t(s, f);
		g.pose().pushMatrix();
		g.pose().translate(Math.round(x), Math.round(y));
		if (lisere) {
			int noir = (int) ((c >>> 24) * .62) << 24, d = Math.max(1, Math.round(e / 3F));
			for (int i = 0; i < 8; i++) {
				g.pose().pushMatrix();
				g.pose().translate((i % 3 == 0 ? -1 : i % 3 == 1 ? 0 : 1) * d, (i < 3 ? -1 : i < 5 ? 0 : 1) * d);
				g.pose().scale(e);
				g.text(police(), t, 0, 0, noir, false);
				g.pose().popMatrix();
			}
		}
		g.pose().scale(e);
		g.text(police(), t, 0, 0, c, false);
		g.pose().popMatrix();
	}

	/** Combien de fois agrandir une icône (26 sur 27) prévue pour « base » à la taille d'interface 4 : toujours par demi, pour que ses pixels restent réguliers. */
	static double facteur(double base) { return Math.max(1, Math.round(base * Polices.echelle() / 4.0 * 2) / 2.0); }

	/** Une icône, son milieu en cx, cy (pixels). */
	static void pxIcone(GuiGraphicsExtractor g, String nom, double cx, double cy, double k, int alpha) {
		int l = (int) Math.round(26 * k), h = (int) Math.round(27 * k);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, icone(nom), (int) Math.round(cx - l / 2.0), (int) Math.round(cy - h / 2.0), l, h, alpha << 24 | 0xFFFFFF);
	}
	static Identifier icone(String nom) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "carte/" + nom); }

	/** Un dégradé avec un filet de lumière en haut. */
	static void plaque(GuiGraphicsExtractor g, int x, int y, int w, int h, int haut, int bas, boolean d) {
		g.fillGradient(x, y, x + w, y + h, haut, bas);
		g.fill(x, y, x + w, y + 1, 0x50FFFFFF);
		if (d) g.fill(x, y, x + w, y + h, 0x24FFFFFF);
	}

	static boolean dessus(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	/** Un nombre avec le vrai signe moins. */
	static String nombre(int n) { return n < 0 ? "−" + -(long) n : String.valueOf(n); }
}
