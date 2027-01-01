package fr.elyndra.client;

import fr.elyndra.client.mixin.ChatComponentAccessor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

/**
 * Les lignes du chat dans l'écriture d'Elyndra, chat ouvert et fermé.
 *
 * Le message du jeu n'est jamais modifié : copie, narrateur, journal et signalement gardent le texte d'origine. Seules les lignes montrées sont refaites, au moment où le jeu
 * les coupe : largeur, coupure, défilement et clics viennent des mêmes mesures ({@link #mise}).
 * Les grands badges du serveur deviennent une petite étiquette et des signes de la hauteur du texte ({@link #grades}) ; le nom du grade se lit au survol. Les emojis ont leurs images ({@link Emojis}).
 * Ce qui a déjà sa police (icônes) et ce que la nôtre ne sait pas écrire (autres alphabets) reste dans celle du jeu, à la taille d'avant.
 *
 * Mesures : en « pixels du module », comme le reste de nos dessins (un point d'interface = e pixels). Taille, largeur, hauteur, interligne et opacités sont ceux des options du jeu.
 */
public final class ChatLignes {
	private ChatLignes() {}
	private static final int[] TAILLES = { 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24, 26, 28, 30, 32, 35, 38, 42, 46, 52 };      // outils/chat.py
	private static final FontDescription[] MOYEN = new FontDescription[53], GRAS = new FontDescription[53];
	private static final java.util.Set<FontDescription> NOTRES = new java.util.HashSet<>();
	static {
		for (int t : TAILLES) {
			MOYEN[t] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "chat_moyen_" + t));
			GRAS[t] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "chat_gras_" + t));
			NOTRES.add(MOYEN[t]); NOTRES.add(GRAS[t]);
		}
	}
	static final String RANG = "elyndra:r/";                                // l'étiquette d'un grade, et sa couleur
	private static final FontDescription BADGES = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "rangs"));
	private static boolean notre(FontDescription f) { return NOTRES.contains(f) || Emojis.aNous(f); }
	private static final Identifier FONDU = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/suivi/fondu.png");
	private static final int OMBRE = 0xD004080D;

	/** lettre, petit : la police du texte et celle du canal ; z : pixels du module pour un pixel de lettre ; jeu : pour un point de la police du jeu ; h : hauteur d'une ligne. */
	private record Mise(int lettre, int petit, float z, float jeu, int h, int marge, int large, int e) {}

	/** Des lettres de suite qui se posent à la même échelle. */
	private record Suite(FormattedCharSequence texte, float echelle, int x, boolean notre) {}

	/** Une ligne prête. Pour le jeu, c'est une ligne comme une autre, dans sa police. */
	private static final class Ligne implements FormattedCharSequence {
		final List<Suite> suites = new ArrayList<>();
		final List<int[]> etiquettes = new ArrayList<>();                    // début, fin, couleur
		boolean appel;                                                       // on me tague
		int large, couleur;                                                // couleur : celle du canal, 0 sans canal
		@Override public boolean accept(FormattedCharSink k) {
			for (Suite s : suites) if (!s.texte.accept(s.notre ? (i, t, c) -> k.accept(i, t.withFont(FontDescription.DEFAULT), c) : k)) return false;
			return true;
		}
	}
	/** Quelques lettres, chacune son style. */
	private record Lettres(int[] codes, Style[] styles) implements FormattedCharSequence {
		@Override public boolean accept(FormattedCharSink k) { for (int i = 0; i < codes.length; i++) if (!k.accept(i, styles[i], codes[i])) return false; return true; }
	}

	// ------------------------------------------------------------------ mesures

	private static int taille(double voulu) { int m = TAILLES[0]; for (int t : TAILLES) if (Math.abs(t - voulu) < Math.abs(m - voulu)) m = t; return m; }
	private static double grandeur() { Interface.Reglage r = Interface.reglage("tchat"); return r == null ? 1 : r.taille() / 100.0; }

	/** La largeur du chat, en points d'interface : celle des options, assez pour nos onglets. */
	static int largeurPoints() {
		Minecraft mc = Minecraft.getInstance();
		return Math.min(mc.getWindow().getGuiScaledWidth(), Math.max(225, (int) Math.ceil(ChatComponent.getWidth(mc.options.chatWidth().get()) + 12 * mc.options.chatScale().get())));
	}

	private static Mise mise() {
		Suivi.regler();
		Minecraft mc = Minecraft.getInstance();
		int e = Polices.echelle();
		double s = mc.options.chatScale().get(), g = grandeur(), voulu = Math.max(11 / g, 7.8 * s * e);
		int t = taille(voulu * g);
		double corps = t / g;
		return new Mise(t, taille(Math.max(11, voulu * g * .84)), (float) (1 / g), (float) Math.max(1, s * e), (int) Math.round(corps * 1.45 * (1 + mc.options.chatLineSpacing().get())), Suivi.p(17), largeurPoints() * e, e);
	}
	private static int page(Mise m, boolean ouvert) {
		var o = Minecraft.getInstance().options;
		return Math.max(1, (int) (ChatComponent.getHeight((ouvert ? o.chatHeightFocused() : o.chatHeightUnfocused()).get()) * o.chatScale().get() * m.e / m.h));
	}
	public static int page() { return page(mise(), Minecraft.getInstance().gui.screen() instanceof ChatScreen); }
	/** La hauteur des lignes, marges comprises quand il est ouvert, en points. */
	static int hauteurPoints(boolean ouvert) { Mise m = mise(); return (int) Math.ceil((page(m, ouvert) * m.h + (ouvert ? 2 * Suivi.p(8) : 0)) / (double) m.e); }

	private static @Nullable Mise faite;
	private static boolean avant;
	/** Une option, la fenêtre ou le module a changé de taille : le jeu recoupe tout. */
	static void verifier() {
		boolean a = Chat.actif();
		Mise m = a ? mise() : null;
		if (a == avant && java.util.Objects.equals(m, faite)) return;
		avant = a; faite = m;
		largeurs.clear();
		Minecraft.getInstance().gui.hud.getChat().rescaleChat();
	}

	// ------------------------------------------------------------------ couper

	/** Ce que notre police sait écrire (outils/suivi.py garde ces lettres-là). */
	static boolean connue(int c) {
		return c >= 0x20 && c <= 0x7E || c >= 0xA0 && c <= 0xFF || c == 0x152 || c == 0x153 || c == 0x2013 || c == 0x2014 || c >= 0x2018 && c <= 0x201A || c >= 0x201C && c <= 0x201E || c == 0x2022 || c == 0x2026
			|| c == 0x2032 || c == 0x2033 || c == 0x2039 || c == 0x203A || c == 0x20AC || c == 0x2122 || c == 0x2212;
	}

	private record Cle(int code, FontDescription police, boolean gras) {}
	private static final Map<Cle, Float> largeurs = new HashMap<>();
	private static float avance(int c, Style s) {
		return largeurs.computeIfAbsent(new Cle(c, s.getFont(), s.isBold()), k -> Minecraft.getInstance().font.getSplitter().stringWidth(FormattedCharSequence.codepoint(c, s)));
	}

	private static final Pattern CANAL = Pattern.compile("\\[([^\\[\\]]{1,20})] ");

	/** Un grade, tel que le serveur le montre : son signe, son nom et sa couleur (la bulle du badge). */
	private record Grade(int code, String nom, int couleur, Style s) {
		int signe() { return code == 0xE000 ? Emojis.ETOILE : code == 0xE001 ? Emojis.COURONNE : code == 0xE005 ? Emojis.ALPHA : code < 0xE010 ? Emojis.BOUCLIER : code >= 0xE017 && code <= 0xE01C ? Emojis.FLAMME : Emojis.LOSANGE; }
		/** Lequel s'écrit en toutes lettres : l'équipe d'abord, puis le titre de niveau. */
		int rang() { return code >= 0xE001 && code <= 0xE004 ? 3 : code >= 0xE010 ? 2 : code == 0xE000 ? 1 : 0; }
	}
	private static @Nullable Grade grade(int c, Style s) {
		if (c < 0xE000 || c > 0xE03F || !(s.getHoverEvent() instanceof net.minecraft.network.chat.HoverEvent.ShowText b)) return null;
		String n = b.value().getString().strip();
		return n.isEmpty() || n.length() > 30 || n.indexOf('\n') >= 0 || !n.codePoints().allMatch(ChatLignes::connue) ? null : new Grade(c, n, b.value().getStyle().getColor() == null ? 0xC9D6E2 : b.value().getStyle().getColor().getValue(), s);
	}
	/** Une seule étiquette écrite, contre le pseudo ; les autres grades, leur signe seul devant. */
	private static void grades(MutableComponent r, List<Grade> l, Mise m) {
		if (l.isEmpty()) return;
		Grade grand = l.getFirst();
		for (Grade x : l) if (x.rang() > grand.rang()) grand = x;
		for (Grade x : l) if (x != grand) r.append(Component.literal(Character.toString(x.signe())).withStyle(x.s.withFont(Emojis.police(1.2 * m.lettre)).withColor(claire(x.couleur)).withShadowColor(OMBRE))).append(Component.literal("  ").withStyle(s -> s.withFont(MOYEN[m.lettre])));
		Style s = grand.s.withColor(claire(grand.couleur)).withShadowColor(0).withInsertion(RANG + Integer.toHexString(grand.couleur));
		r.append(Component.literal("\u00a0\u00a0").withStyle(s.withFont(MOYEN[m.petit]))).append(Component.literal(Character.toString(grand.signe())).withStyle(s.withFont(Emojis.police(1.1 * m.petit))))
			.append(Component.literal("\u00a0" + grand.nom.replace(' ', '\u00a0') + "\u00a0\u00a0").withStyle(s.withFont(MOYEN[m.petit]))).append(Component.literal("  ").withStyle(x -> x.withFont(MOYEN[m.lettre])));
		l.clear();
	}
	private static int claire(int c) { return Suivi.melange(0xFF000000 | c, 0xFFFFFFFF, .35) & 0xFFFFFF; }

	/** Le message, dans notre écriture. « [Groupe] » devient un petit mot doux, sans crochets. */
	private static MutableComponent habiller(Component c, Mise m, Chat.@Nullable Marque q) {
		MutableComponent r = Component.empty();
		boolean[] premier = { q != null && q.canal() != Chat.Canal.GENERAL };
		List<Grade> rangs = new ArrayList<>();
		c.visit((s, t) -> {
			if (s.getFont().equals(BADGES)) {
				List<Grade> ceux = t.codePoints().filter(x -> x != ' ').mapToObj(x -> grade(x, s)).toList();
				if (!ceux.contains(null)) { rangs.addAll(ceux); return java.util.Optional.empty(); }
			}
			if (t.isEmpty()) return java.util.Optional.empty();
			grades(r, rangs, m);
			if (premier[0] && !t.isEmpty()) {
				premier[0] = false;
				Matcher x = CANAL.matcher(t);
				if (x.lookingAt()) {
					r.append(Component.literal(x.group(1)).withStyle(s.withFont(MOYEN[m.petit]).withColor(Suivi.melange(q.canal().couleur, 0xFF8FA5B8, .3) & 0xFFFFFF).withShadowColor(OMBRE)));
					r.append(Component.literal("  ").withStyle(s.withFont(MOYEN[m.lettre])));
					t = t.substring(x.end());
				}
			}
			if (q != null && s.getFont().equals(FontDescription.DEFAULT)) {          // les joueurs tagués : en couleur, et cliquables comme un pseudo
				int d = 0;
				for (Chat.Appel a : Chat.appels(t)) {
					morceaux(r, t.substring(d, a.debut()), s, m, true);
					r.append(Component.literal(t.substring(a.debut(), a.fin())).withStyle(notre(s.withBold(true).withColor(Chat.moi(a.qui()) ? 0xFFD66E : 0x8FC7FF).withInsertion(Chat.marqueDe(a.qui())), m)));
					d = a.fin();
				}
				t = t.substring(d);
			}
			morceaux(r, t, s, m, q != null);
			return java.util.Optional.empty();
		}, Style.EMPTY);
		grades(r, rangs, m);
		return r;
	}
	/** Par morceaux : notre police, un emoji, ou celle du jeu. */
	private static void morceaux(MutableComponent r, String t, Style s, Mise m, boolean joueur) {
			for (int i = 0, d = 0; i <= t.length(); ) {                      // par morceaux : notre police, ou celle du jeu
				if (i == t.length() || i > d && genre(t, i, s, joueur) != genre(t, d, s, joueur)) {
					int n = i > d ? genre(t, d, s, joueur) : 3;
					if (n < 3) r.append(Component.literal(t.substring(d, i)).withStyle(n == 1 ? notre(s, m) : n == 2 ? Emojis.style(s, Emojis.police(1.2 * m.lettre)) : s));
					if (i == t.length()) break;
					d = i;
				}
				i += Character.charCount(t.codePointAt(i));
			}
	}
	/** 1 : notre police ; 2 : un emoji (les vieux signes comme ❤ seulement si c'est un joueur qui écrit : le serveur s'en sert dans ses propres dessins) ; 3 : rien à montrer ; 0 : la police du jeu. */
	private static int genre(String t, int i, Style s, boolean joueur) {
		if (!s.getFont().equals(FontDescription.DEFAULT) || s.isObfuscated()) return 0;
		int c = t.codePointAt(i);
		return connue(c) || c == '\n' ? 1 : Emojis.connu(c) && (joueur || c >= 0x1F000) ? 2 : c == 0xFE0F ? 3 : 0;
	}
	private static Style notre(Style s, Mise m) {
		Style r = s.withFont(s.isBold() ? GRAS[m.lettre] : MOYEN[m.lettre]).withBold(false);
		return s.getShadowColor() == null ? r.withShadowColor(OMBRE) : r;
	}

	/** Coupe un message, à la place du jeu. */
	public static List<FormattedCharSequence> couper(GuiMessage g) { return couper(g.content(), Chat.marque(g.content())); }
	private static List<FormattedCharSequence> couper(Component c, Chat.@Nullable Marque q) {
		Mise m = mise();
		int retrait = Suivi.p(12), place = m.large - 2 * m.marge;
		List<FormattedCharSequence> l = new ArrayList<>();
		boolean appel = q != null && !Chat.moi(new Chat.Qui(q.qui(), q.nom())) && Chat.appels(c.getString()).stream().anyMatch(a -> Chat.moi(a.qui()));
		StringSplitter ciseaux = new StringSplitter((k, s) -> avance(k, s) * echelle(s, m));
		ciseaux.splitLines(habiller(c, m, q), place - retrait, Style.EMPTY, (t, suite) -> {
			Ligne r = new Ligne();
			r.appel = appel;
			r.couleur = q == null || q.canal() == Chat.Canal.GENERAL ? 0 : q.canal().couleur;
			List<Integer> codes = new ArrayList<>();
			List<Style> styles = new ArrayList<>();
			float[] x = { suite ? retrait : 0, suite ? retrait : 0 };          // où on en est, où la suite en cours a commencé
			String[] en = { null };
			Language.getInstance().getVisualOrder(t).accept((i, s, k) -> {
				String a = s.getInsertion() != null && s.getInsertion().startsWith(RANG) ? s.getInsertion() : null;
				float w = avance(k, s) * echelle(s, m);
				if (a != null) { if (!a.equals(en[0])) r.etiquettes.add(new int[] { Math.round(x[0]), 0, Integer.parseInt(a.substring(RANG.length()), 16) }); r.etiquettes.getLast()[1] = Math.round(x[0] + w); }
				en[0] = a;
				if (!styles.isEmpty() && notre(s.getFont()) != notre(styles.getLast().getFont())) { finir(r, codes, styles, m, x[1]); x[1] = x[0]; }
				codes.add(k);
				styles.add(s);
				x[0] += w;
				return true;
			});
			finir(r, codes, styles, m, x[1]);
			r.large = (int) Math.ceil(x[0]);
			l.add(r);
		});
		if (l.isEmpty()) l.add(new Ligne());
		return l;
	}
	private static float echelle(Style s, Mise m) { return notre(s.getFont()) ? m.z : m.jeu; }
	private static void finir(Ligne r, List<Integer> codes, List<Style> styles, Mise m, float x) {
		if (codes.isEmpty()) return;
		boolean n = notre(styles.getFirst().getFont());
		r.suites.add(new Suite(new Lettres(codes.stream().mapToInt(Integer::intValue).toArray(), styles.toArray(Style[]::new)), n ? m.z : m.jeu, (int) (Math.round(x / m.z) * m.z), n));
		codes.clear();
		styles.clear();
	}

	// ------------------------------------------------------------------ montrer

	/** Le jeu a une question à poser (messages retenus, chat restreint) : on le laisse faire. */
	private static boolean laisser(ChatComponent.DisplayMode d) { return d.showRestrictedPrompt || d.foreground && Minecraft.getInstance().gui.chatListener().queueSize() > 0; }

	/** Combien de lignes on montre : jamais la fin d'un message dont le début ne tient pas (sauf s'il est seul, ou si on remonte dans l'historique). */
	private static int visibles(List<GuiMessage.Line> l, int haut, int page) {
		int n = Math.min(page, l.size() - haut);
		if (haut > 0) return Math.max(0, n);
		for (int k = n; k > 1; k--) {
			GuiMessage p = l.get(k - 1).parent();
			if (k == l.size() || l.get(k).parent() != p) return k;
			if (p == l.getFirst().parent()) return n;
		}
		return Math.max(0, n);
	}

	private static double present(GuiMessage.Line l, int t, boolean ouvert) { double a = ouvert ? 1 : Math.clamp((1 - (t - l.addedTime()) / 200.0) * 10, 0, 1); return a * a; }

	/** Vrai si c'est fait ; faux : le jeu dessine. */
	public static boolean dessiner(ChatComponent chat, GuiGraphicsExtractor g, int t, ChatComponent.DisplayMode d) {
		if (!Chat.actif() || laisser(d)) return false;
		ChatComponentAccessor a = (ChatComponentAccessor) chat;
		lignes(g, a.elyndra$lignes(), a.elyndra$haut(), t, d.foreground);
		return true;
	}

	private static void lignes(GuiGraphicsExtractor g, List<GuiMessage.Line> l, int haut, int t, boolean ouvert) {
		Mise m = mise();
		var o = Minecraft.getInstance().options;
		boolean panneau = Minecraft.getInstance().gui.screen() instanceof EcranChat;
		int page = page(m, ouvert), n = visibles(l, haut, page), bas = (g.guiHeight() - 40) * m.e - (panneau ? Suivi.p(8) : 0);
		double op = o.chatOpacity().get() * .9 + .1, fond = o.textBackgroundOpacity().get();
		int large = 0;
		for (int i = 0; i < n; i++) if (present(l.get(haut + i), t, ouvert) > 0 && l.get(haut + i).content() instanceof Ligne x) large = Math.max(large, x.large);
		large = Math.min(m.large, large + m.marge + Suivi.p(130));
		var plume = g.textRenderer(ouvert ? GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR : GuiGraphicsExtractor.HoveredTextEffects.NONE);
		g.pose().pushMatrix();
		g.pose().scale(1F / m.e);
		int w1 = Suivi.p(170), barre = Math.max(1, Suivi.p(2));
		for (int i = 0; i < n; i++) {
			if (!(l.get(haut + i).content() instanceof Ligne x)) continue;
			double k = present(l.get(haut + i), t, ouvert);
			int y = bas - (i + 1) * m.h;
			if (!panneau && k > 0 && fond > 0) {                                // fermé : un voile de nuit qui s'efface vers la droite, pas un rectangle
				int c = (int) Math.round(255 * k * Math.min(1, .58 + .4 * fond)) << 24 | 0x070D15;
				Suivi.rect(g, 0, y, large - w1, m.h, c);
				g.blit(RenderPipelines.GUI_TEXTURED, FONDU, large - w1, y, 64F, 0F, w1, m.h, -64, 4, 64, 4, c);
			}
			if (x.appel && k > 0) {                                              // on me tague : la ligne se voit
				int c = (int) Math.round(46 * k) << 24 | 0xFFD66E, fin = panneau ? m.large : large;
				Suivi.rect(g, 0, y, fin - w1, m.h, c);
				g.blit(RenderPipelines.GUI_TEXTURED, FONDU, fin - w1, y, 64F, 0F, w1, m.h, -64, 4, 64, 4, c);
				Suivi.rect(g, 0, y, barre + Suivi.trait(1), m.h, (int) Math.round(230 * k * op) << 24 | 0xFFD66E);
			}
			if (x.couleur != 0 && k > 0) Suivi.rect(g, Suivi.p(5), y, barre, m.h, (int) Math.round(190 * k * op) << 24 | x.couleur & 0xFFFFFF);
		}
		for (int i = 0; i < n; i++) {
			double k = present(l.get(haut + i), t, ouvert) * op;
			if (k > .02 && l.get(haut + i).content() instanceof Ligne x) for (int[] r : x.etiquettes) {
				int mh = (int) Math.round(m.petit * m.z * 1.36), y = bas - (i + 1) * m.h, yy = (int) Math.round(y + m.h / 2.0 + .32 * (m.lettre - m.petit) * m.z - mh / 2.0), un = Suivi.trait(1), x0 = m.marge + r[0], w = r[1] - r[0], bord = (int) (150 * k) << 24 | r[2];
				Suivi.rect(g, x0 + un, yy + un, w - 2 * un, mh - 2 * un, (int) (58 * k) << 24 | r[2]);
				Suivi.rect(g, x0 + un, yy, w - 2 * un, un, bord); Suivi.rect(g, x0 + un, yy + mh - un, w - 2 * un, un, bord);      // les quatre coins restent vides : il paraît arrondi
				Suivi.rect(g, x0, yy + un, un, mh - 2 * un, bord); Suivi.rect(g, x0 + w - un, yy + un, un, mh - 2 * un, bord);
			}
			if (k > .02 && l.get(haut + i).content() instanceof Ligne x) poser(plume, x, bas - (i + 1) * m.h, m, new Matrix3x2f(g.pose()), (float) k);
		}
		if (ouvert && l.size() > page) {                                       // où on en est dans l'historique
			int hb = page * m.h, hc = Math.max(Suivi.p(24), hb * page / l.size()), bx = m.large - Suivi.p(8);
			Suivi.rect(g, bx, bas - hb, Suivi.trait(3), hb, 0x50142436);
			Suivi.rect(g, bx, bas - hc - (int) ((long) (hb - hc) * haut / Math.max(1, l.size() - page)), Suivi.trait(3), hc, haut > 0 ? 0xFFE0B85C : 0xA0B98A44);
		}
		g.pose().popMatrix();
	}

	/** Pose une ligne : à l'écran, ou dans ce qui cherche la lettre sous la souris. Les deux passent par ici, un clic tombe toujours sur ce qu'on voit. */
	private static void poser(ActiveTextCollector ou, Ligne x, int y, Mise m, Matrix3x2f pose, float opacite) {
		double corps = m.lettre * m.z, base = y + m.h / 2.0 + corps * .32;
		for (Suite s : x.suites) {
			double haut = s.notre ? Math.round((base - 7 * m.z) / m.z) * m.z : base - 7 * m.jeu + (7 * m.jeu - .64 * corps) / 2;      // la police du jeu, plus haute, se centre sur la nôtre
			ou.accept(TextAlignment.LEFT, 0, 0, ou.defaultParameters().withPose(new Matrix3x2f(pose).translate(m.marge + s.x, (float) haut).scale(s.echelle)).withOpacity(opacite), s.texte);
		}
	}

	/** Les lettres cliquables, là où elles sont dessinées. */
	public static boolean chercher(ChatComponent chat, ActiveTextCollector ou, int hauteur, int t, ChatComponent.DisplayMode d) {
		if (!Chat.actif() || laisser(d)) return false;
		ChatComponentAccessor a = (ChatComponentAccessor) chat;
		Mise m = mise();
		List<GuiMessage.Line> l = a.elyndra$lignes();
		int haut = a.elyndra$haut(), n = visibles(l, haut, page(m, d.foreground)), bas = (hauteur - 40) * m.e - (Minecraft.getInstance().gui.screen() instanceof EcranChat ? Suivi.p(8) : 0);
		Matrix3x2f pose = new Matrix3x2f(ou.defaultParameters().pose()).scale(1F / m.e);
		for (int i = 0; i < n; i++) if (present(l.get(haut + i), t, d.foreground) > 0 && l.get(haut + i).content() instanceof Ligne x) poser(ou, x, bas - (i + 1) * m.h, m, pose, 1);
		return true;
	}

	/** Quelques phrases pour voir, pendant qu'on range l'interface. */
	static void exemple(GuiGraphicsExtractor g, List<Component> phrases) {
		List<GuiMessage.Line> l = new ArrayList<>();
		for (Component c : phrases) {
			GuiMessage p = new GuiMessage(0, c, null, net.minecraft.client.multiplayer.chat.GuiMessageSource.SYSTEM_CLIENT, null);
			for (FormattedCharSequence s : couper(c, Chat.marque(c))) l.addFirst(new GuiMessage.Line(p, s, true));
		}
		lignes(g, l, 0, 0, false);
	}

	/** Pour les essais : le temps moyen d'une image du chat, lettres préparées comprises, en microsecondes ; et combien de textes. */
	public static double[] banc(int fois, boolean ouvert) {
		Minecraft mc = Minecraft.getInstance();
		ChatComponent c = mc.gui.hud.getChat();
		int[] n = { 0 };
		long d = 0;
		for (int i = -fois / 4; i < fois; i++) {
			if (i == 0) { d = System.nanoTime(); n[0] = 0; }
			GuiRenderState r = new GuiRenderState();
			c.extractRenderState(new GuiGraphicsExtractor(mc, r, 0, 0), mc.font, mc.gui.hud.getGuiTicks(), 0, 0, ouvert ? ChatComponent.DisplayMode.FOREGROUND : ChatComponent.DisplayMode.BACKGROUND, false);
			r.forEachText(t -> { t.ensurePrepared(); n[0]++; });
		}
		return new double[] { (System.nanoTime() - d) / 1000.0 / fois, n[0] / (double) fois };
	}
	/** Pour les essais : les lignes telles que le jeu les connaît, la plus récente d'abord, et leur largeur sur la place. */
	public static List<String> textes() {
		List<String> r = new ArrayList<>();
		for (GuiMessage.Line l : ((ChatComponentAccessor) Minecraft.getInstance().gui.hud.getChat()).elyndra$lignes()) { StringBuilder b = new StringBuilder(); l.content().accept((i, s, c) -> { b.appendCodePoint(c); return true; }); r.add(b.toString()); }
		return r;
	}
	public static double remplie() {
		Mise m = mise();
		int w = 0;
		for (GuiMessage.Line l : ((ChatComponentAccessor) Minecraft.getInstance().gui.hud.getChat()).elyndra$lignes()) if (l.content() instanceof Ligne x) w = Math.max(w, x.large);
		return w / (double) (m.large - 2 * m.marge);
	}
}
