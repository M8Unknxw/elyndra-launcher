package fr.elyndra.client;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jspecify.annotations.Nullable;

/**
 * Les emojis du chat : ce qui part est le vrai caractère, lisible aussi sans le mod ; ici, leur dessin en couleur (outils/emojis.py) et les raccourcis du clavier.
 * Les petits signes d'une seule couleur (grades, bouton) sont dans les mêmes images.
 */
final class Emojis {
	private Emojis() {}
	private static final int[] TAILLES = { 14, 16, 18, 20, 22, 24, 26, 28, 32, 36, 40, 44, 48, 56, 64 };      // outils/emojis.py
	static final int ETOILE = 0xE001, BOUCLIER = 0xE002, COURONNE = 0xE003, LOSANGE = 0xE004, FLAMME = 0xE005, ALPHA = 0xE006, BOUTON = 0xE007;
	static final String[][] LISTE = EmojisDonnees.LISTE;
	private static final Map<Integer, String[]> CONNUS = new HashMap<>();
	private static final Map<String, String> RACCOURCIS = new HashMap<>();
	private static final Map<Integer, FontDescription> POLICES = new HashMap<>();
	static {
		for (String[] l : LISTE) {
			CONNUS.put(l[0].codePointAt(0), l);
			RACCOURCIS.put(":" + l[1] + ":", l[0]);
			for (int i = 2; i < l.length; i++) RACCOURCIS.put(l[i], l[0]);
		}
	}
	private static FontDescription nommee(String n) { return new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, n)); }

	static boolean connu(int c) { return c > 0x2000 && CONNUS.containsKey(c); }
	private static int proche(double voulu) { int m = TAILLES[0]; for (int t : TAILLES) if (Math.abs(t - voulu) < Math.abs(m - voulu)) m = t; return m; }
	/** La police où un emoji fait à peu près cette hauteur, en pixels. */
	static FontDescription police(double pixels) { return POLICES.computeIfAbsent(proche(pixels), t -> nommee("emoji_" + t)); }
	/** C'est une de ces polices-là : comme la nôtre, elle se pose à un pixel pour un pixel. */
	static boolean aNous(FontDescription f) { return POLICES.containsValue(f); }
	/** Le même style, pour un emoji : ses propres couleurs, sans ombre. */
	static Style style(Style s, FontDescription f) { return s.withFont(f).withColor(0xFFFFFF).withShadowColor(0).withBold(false).withItalic(false).withUnderlined(false); }

	/** Un emoji ou un signe, son milieu en (cx, cy), en pixels. */
	static void dessiner(GuiGraphicsExtractor g, int code, int cx, int cy, double pixels, int c) {
		int t = proche(pixels);
		FormattedCharSequence s = FormattedCharSequence.codepoint(code, Style.EMPTY.withFont(police(t)).withShadowColor(0));
		var font = Minecraft.getInstance().font;
		g.text(font, s, cx - (font.width(s) - 1) / 2, cy - t / 2 - 7 + (int) Math.round(t * .77), c, false);
	}

	// ------------------------------------------------------------------ écrire

	/** Le champ où l'on écrit : la police du jeu, et nos emojis au milieu. Nul s'il n'y en a pas : le jeu fait comme d'habitude. */
	static @Nullable FormattedCharSequence champ(String t) {
		if (t.codePoints().noneMatch(Emojis::connu)) return null;
		FontDescription f = POLICES.computeIfAbsent(-Math.clamp(Polices.echelle(), 1, 6), e -> nommee("emoji_champ_" + -e));
		return k -> {
			for (int i = 0; i < t.length(); ) {
				int c = t.codePointAt(i);
				if (!k.accept(i, connu(c) ? style(Style.EMPTY, f) : Style.EMPTY, c)) return false;
				i += Character.charCount(c);
			}
			return true;
		};
	}

	/** Les raccourcis deviennent des emojis, seulement s'ils sont seuls entre deux espaces : « http://… » ou « 10:30 » ne bougent pas. */
	static String remplacer(String t) {
		StringBuilder r = new StringBuilder();
		for (int i = 0; i < t.length(); ) {
			int f = i;
			while (f < t.length() && t.charAt(f) != ' ') f++;
			String mot = t.substring(i, f);
			r.append(RACCOURCIS.getOrDefault(mot, mot));
			if (f < t.length()) r.append(' ');
			i = f + 1;
		}
		return r.toString();
	}
	/** Ce qui s'écrit pour l'obtenir au clavier. */
	static String clavier(String[] l) { return l.length > 2 ? l[2] : ":" + l[1] + ":"; }
}
