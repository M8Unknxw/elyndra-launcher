package fr.elyndra.client;

import static fr.elyndra.client.Tera.p;

import fr.elyndra.client.mixin.BulleAccessor;
import fr.elyndra.client.mixin.SacAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Les bulles d'objets façon TERA : partout où le jeu montrerait la sienne (sac, coffres, fenêtres du serveur, nos menus, tchat). Croquis validé par Brandon le 30/12.
 * {@link BullesLecture} comprend l'objet, ici on met en page et on dessine. Tout est préparé une fois, puis gardé tant que l'objet, ce qu'on porte, le niveau ou la fenêtre ne changent pas.
 * Au moindre souci, la bulle du jeu revient toute seule. Réglage : « Mon interface », module « Vie, mana et sorts ». Mesures du croquis : 1920 de large, taille d'interface 4.
 */
public final class Bulles {
	private Bulles() {}
	static final EquipmentSlot[] ARMURE = { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET };
	private static final List<String> SIGNES = List.of("souris", "gauche", "droite", "etoile", "glyphe", "chasse", "lien", "cristal");
	private static final int L = 460, M = 18, OBJET = 64, ROUGE = 0xFFFF7D6B, AME = 0xFFE3C6FF, GLYPHE = 0xFFB9DDF5;
	private static final int[] RARETES = { 0xFFC9D2DC, 0xFF7FDC95, 0xFF7FC0FF, 0xFFCB9CFF, 0xFFFFD27A, 0xFFFF8FA8 };
	private static final String[] RARETE = { "commun", "peu_commun", "rare", "epique", "legendaire", "mythique" };

	// ------------------------------------------------------------------ quand

	/** Tout ce dont la bulle dépend. */
	private record Cle(ItemStack objet, boolean bouton, boolean nue, boolean avance, int touches, int niveau, int echelle, int l, int h, String langue, int fiches, int donnees, List<ItemStack> porte, Object pack, @Nullable Quete quete) {
		boolean pareil(Cle c) {
			if (bouton != c.bouton || nue != c.nue || avance != c.avance || touches != c.touches || niveau != c.niveau || echelle != c.echelle || l != c.l || h != c.h || fiches != c.fiches || donnees != c.donnees || pack != c.pack || !java.util.Objects.equals(quete, c.quete) || !langue.equals(c.langue) || !ItemStack.matches(objet, c.objet)) return false;
			for (int i = 0; i < porte.size(); i++) if (!ItemStack.matches(porte.get(i), c.porte.get(i))) return false;
			return true;
		}
	}
	private static @Nullable Cle cle;
	/** La quête de l'objet qu'on s'apprête à montrer : nos menus la donnent juste avant, et la retirent juste après. */
	static @Nullable Quete quete;
	private static List<Carte> cartes = List.of();
	private static @Nullable ClientTooltipComponent image;                  // le contenu d'un sac, une carte : dessiné par le jeu, dans notre bulle
	private static int hautImage;
	private static @Nullable ItemStack ratee;
	private static int faites, soucis;
	private static int defile, defileMax;
	private static long vue, duree;
	private static final int[] place = new int[4];

	private static boolean allumees() { return Interface.option("bas", 0); }

	/** Montre la bulle de cet objet. Faux : on laisse faire le jeu. ecran et c : la case pointée, s'il y en a une. */
	public static boolean montrer(GuiGraphicsExtractor g, ItemStack s, @Nullable Slot c, @Nullable AbstractContainerScreen<?> ecran, int x, int y, Supplier<List<Component>> lignes) {
		if (s.isEmpty() || !allumees()) return false;
		if (ratee != null && ItemStack.matches(ratee, s)) return false;
		BulleAccessor a = (BulleAccessor) g;
		if (a.elyndra$bulle() != null) return true;                          // une autre bulle est déjà prévue : comme dans le jeu, la première gagne
		try { preparer(s, c != null && ecran != null && bouton(ecran, c), c != null && c.container instanceof Inventory, lignes); }
		catch (RuntimeException e) { rater(s, e); return false; }
		if (cartes.isEmpty()) return true;
		int cx = -1, cy = -1;
		if (c != null && ecran != null) { cx = ((SacAccessor) ecran).elyndra$x() + c.x; cy = ((SacAccessor) ecran).elyndra$y() + c.y; }
		int x0 = cx, y0 = cy;
		a.elyndra$bulle(() -> { try { dessiner(g, x0, y0, x, y); } catch (RuntimeException e) { rater(s, e); } });
		return true;
	}
	private static void rater(ItemStack s, RuntimeException e) {
		ratee = s.copy();
		cle = null;
		if (soucis++ < 5) ElyndraClient.LOG.warn("Bulle : celle du jeu à la place", e);
	}

	/** Un objet d'une fenêtre du serveur : un bouton, une boutique… Le sac du joueur, les vrais coffres et les ateliers du jeu n'en sont pas. */
	private static boolean bouton(AbstractContainerScreen<?> e, Slot c) {
		if (c.container instanceof Inventory || e instanceof InventoryScreen || e instanceof CreativeModeInventoryScreen || Coffre.habille(e)) return false;
		return !(e.getTitle().getContents() instanceof TranslatableContents);
	}

	private static void preparer(ItemStack s, boolean bouton, boolean sac, Supplier<List<Component>> lignes) {
		Minecraft mc = Minecraft.getInstance();
		Suivi.regler();
		List<ItemStack> porte = new ArrayList<>(5);
		if (mc.player != null) { for (EquipmentSlot e : ARMURE) porte.add(mc.player.getItemBySlot(e)); porte.add(mc.player.getMainHandItem()); }
		boolean soi = sac && porte.contains(s);                               // la pièce portée elle-même (la même pile, pas une pareille)
		int t = (mc.hasShiftDown() ? 1 : 0) | (mc.hasControlDown() ? 2 : 0);
		Cle k = new Cle(s, bouton, soi, mc.options.advancedItemTooltips, t, Serveur.niveau(), Polices.echelle(), mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.languageCode, CraftsDonnees.version, BullesDonnees.version * 31 + Serveur.coups(), porte, mc.getResourceManager(), quete);
		Optional<TooltipComponent> im = s.getTooltipImage();
		image = im.map(q -> ClientTooltipComponent.create(q)).orElse(null);
		int hi = image == null ? 0 : image.getHeight(mc.font);
		if (cle != null && k.pareil(cle) && hi == hautImage) return;
		if (cle == null || !ItemStack.matches(cle.objet, s)) defile = 0;
		hautImage = hi;
		faites++;
		long debut = System.nanoTime();
		cartes = composer(s, bouton, soi, porte, lignes.get());
		duree = System.nanoTime() - debut;
		cle = new Cle(s.copy(), k.bouton, k.nue, k.avance, k.touches, k.niveau, k.echelle, k.l, k.h, k.langue, k.fiches, k.donnees, porte.stream().map(ItemStack::copy).toList(), k.pack, k.quete);
	}

	private static List<Carte> composer(ItemStack s, boolean bouton, boolean soi, List<ItemStack> porte, List<Component> lignes) {
		if (lignes.isEmpty()) return List.of();                              // l'objet demande à n'avoir aucune bulle
		BullesLecture a = new BullesLecture(s, lignes, bouton);
		String nom = nu(a.nom.getString());
		if (nom.isBlank() && a.notes.isEmpty() && a.suite.isEmpty() && image == null) return List.of();
		if (image == null && quete == null && a.simple()) return List.of(Carte.petite(a));
		BullesLecture face = null;
		int place = bouton || soi || porte.isEmpty() ? -1 : List.of("casque", "plastron", "jambieres", "bottes").indexOf(a.sorte);
		if (a.arme && !bouton && !soi) place = 4;
		if (place >= 0 && !a.stats.isEmpty() && !porte.get(place).isEmpty() && porte.get(place) != s) {
			ItemStack o = porte.get(place);
			BullesLecture f = new BullesLecture(o, Screen.getTooltipFromItem(Minecraft.getInstance(), o), false);
			if (!f.stats.isEmpty() && (place < 4 || f.arme)) face = f;
		}
		List<Carte> l = new ArrayList<>();
		l.add(Carte.de(a, face, soi ? tr(porte.indexOf(s) == 4 ? "en_main" : "porte") : ""));
		if (face != null && place == 4) l.add(Carte.de(face, null, tr("en_main")));
		int e = Polices.echelle(), le = Minecraft.getInstance().getWindow().getGuiScaledWidth() * e;
		if (l.size() > 1 && l.get(0).w + l.get(1).w + p(8) + 2 * p(6) > le) l.removeLast();
		return l;
	}

	// ------------------------------------------------------------------ où

	private static void dessiner(GuiGraphicsExtractor g, int cx, int cy, int mx, int my) {
		Suivi.regler();
		int e = Polices.echelle(), le = g.guiWidth() * e, he = g.guiHeight() * e, bord = p(14), ecart = p(8), w = -ecart, h = 0;
		defileMax = 0;
		for (Carte k : cartes) { w += k.w + ecart; k.vue = Math.min(k.h, he - 2 * p(6)); h = Math.max(h, k.vue); if (k.vue < k.h) defileMax = Math.max(defileMax, k.h - k.vue + p(26)); }
		defile = Math.clamp(defile, 0, defileMax);
		vue = System.nanoTime();
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		try {
			int c = 16 * e, x, y, gauche;
			if (cx >= 0) {
				cx *= e; cy *= e;
				boolean refus = cartes.getFirst().refus;
				Suivi.rect(g, cx, cy, c, c, refus ? 0x40FF7D6B : 0x18FFFFFF);
				Suivi.encadre(g, cx - e, cy - e, c + 2 * e, c + 2 * e, Suivi.trait(3), refus ? ROUGE : Tera.OR);
				x = cx + c + p(11); y = cy - p(20); gauche = cx - p(14) - w;
			} else { x = mx * e + p(22); y = my * e - p(24); gauche = mx * e - p(18) - w; }
			if (x + w > le - p(6)) x = gauche >= p(6) ? gauche : Math.max(p(6), le - p(6) - w);
			y = Math.clamp(y, Math.min(bord, Math.max(p(6), he - p(6) - h)), Math.max(p(6), he - bord - h));
			if (h > he - 2 * bord) y = p(6);
			place[0] = x; place[1] = y; place[2] = x + w; place[3] = y + h;
			for (Carte k : cartes) { k.dessiner(g, x, y); x += k.w + ecart; }
		} finally { g.pose().popMatrix(); }
	}

	static void preparer() {
		ScreenEvents.AFTER_INIT.register((mc, e, l, h) -> ScreenMouseEvents.allowMouseScroll(e).register((x, a, b, dx, dy) -> !molette(x, dy)));
	}
	/** Vrai : la molette a fait défiler la bulle. Là où elle sert déjà à autre chose (créatif, nos menus, sac à objets), il faut tenir Maj. */
	private static boolean molette(Screen e, double d) {
		if (defileMax <= 0 || d == 0 || System.nanoTime() - vue > 250_000_000L || !(seule(e) || Minecraft.getInstance().hasShiftDown())) return false;
		defile = Math.clamp(defile - (int) Math.round(d * p(60)), 0, defileMax);
		return true;
	}
	private static boolean seule(@Nullable Screen e) { return e instanceof AbstractContainerScreen<?> && !(e instanceof CreativeModeInventoryScreen) && image == null; }

	/** Pour les essais : bulles préparées, bulles ratées, défilement possible, ce que dit celle à l'écran. */
	public static int faites() { return faites; }
	public static int soucis() { return soucis; }
	public static int[] defilement() { return new int[] { defile, defileMax }; }
	public static String dit() { StringBuilder b = new StringBuilder(); for (Carte k : cartes) { if (!b.isEmpty()) b.append("\n----\n"); b.append(String.join("\n", k.dit)); } return b.toString(); }
	public static long duree() { return duree; }
	public static int nombre() { return cartes.size(); }
	/** Le milieu de la n-ième case de la fenêtre ouverte, en points d'interface. */
	public static int[] milieu(int n) { AbstractContainerScreen<?> e = (AbstractContainerScreen<?>) Minecraft.getInstance().gui.screen(); Slot c = e.getMenu().getSlot(n); return new int[] { ((SacAccessor) e).elyndra$x() + c.x + 8, ((SacAccessor) e).elyndra$y() + c.y + 8 }; }
	/** Où est la bulle, en pixels : gauche, haut, droite, bas. */
	public static int[] place() { return place.clone(); }

	// ------------------------------------------------------------------ textes prêts à dessiner

	private static String tr(String k, Object... a) { return Component.translatable("elyndra.bulle." + k, a).getString(); }
	private static String autres(int n) { return n == 1 ? tr("et_autre") : tr("et_autres", n); }
	private static boolean francais() { return Minecraft.getInstance().options.languageCode.startsWith("fr"); }
	/** 9,25 -> « 9,3 » ; 3,0 -> « 3 » */
	private static String nb(double v) {
		double r = Math.round(v * 10) / 10.0;
		String s = r == Math.rint(r) ? Tera.argent((long) r) : String.format(Locale.ROOT, "%.1f", r);
		return (francais() ? s.replace('.', ',') : s).replace('-', '−');
	}
	private static String pc(double v) { return nb(v) + (francais() ? "\u00A0%" : "%"); }

	/** Un texte, sa largeur en pixels, et la taille de ses lettres. */
	private record T(FormattedCharSequence s, @Nullable FormattedCharSequence ombre, int w, double haut) {
		void a(GuiGraphicsExtractor g, int x, int milieu, int c) {
			if (ombre == null) { Suivi.ecrire(g, s, x, Suivi.base(milieu, 0, haut), c); return; }
			// des mots de plusieurs couleurs : la même ombre que Suivi.ecrire, faite avec le texte sans ses couleurs (sinon elle le ferait paraître gras)
			var police = Minecraft.getInstance().font;
			int e = Polices.echelle(), o = Suivi.trait(1), y = Suivi.base(milieu, 0, haut) - 7 * e;
			int[][] l = { { -o, o, 0x58000000 }, { o, o, 0x70000000 }, { 0, 2 * o, 0x90000000 } };
			for (int i = 0; i < 4; i++) {
				g.pose().pushMatrix();
				g.pose().translate(x + (i < 3 ? l[i][0] : 0), y + (i < 3 ? l[i][1] : 0));
				g.pose().scale(e);
				g.text(police, i < 3 ? ombre : s, 0, 0, i < 3 ? l[i][2] : c, false);
				g.pose().popMatrix();
			}
		}
		void fin(GuiGraphicsExtractor g, int droite, int milieu, int c) { a(g, droite - w, milieu, c); }
		void centre(GuiGraphicsExtractor g, int x, int milieu, int c) { a(g, x - w / 2, milieu, c); }
	}
	private static final double[] HAUT = { 25, 27, 21, 23, 23, 22, 19 };
	private static double haut(int police) { return police < Tera.SOMME ? HAUT[police] : police == Tera.GRAND ? 31 : 36; }
	private static FontDescription police(int n) {
		if (n < Tera.SOMME) return Suivi.police(n);
		return new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, (n == Tera.GRAND ? "tera_titre_" : "tera_gros_") + Math.clamp(Polices.echelle(), 1, Polices.MAX)));
	}
	private static T t(FormattedCharSequence s, int police) {
		boolean[] couleurs = new boolean[1];
		s.accept((i, st, c) -> { couleurs[0] |= st.getColor() != null; return !couleurs[0]; });
		FormattedCharSequence o = couleurs[0] ? k -> s.accept((i, st, c) -> k.accept(i, st.withColor((TextColor) null), c)) : null;
		return new T(s, o, (int) Math.ceil(Minecraft.getInstance().font.getSplitter().stringWidth(s) * Polices.echelle()), haut(police));
	}
	private static T t(String s, int police) { return t(Component.literal(s), police); }
	private static T t(Component c, int police) { return t(habiller(c, police, new int[1]).getVisualOrderText(), police); }

	/** Nos lettres savent écrire ce caractère ; sinon, celles du jeu s'en chargent (chinois, signes, dessins du serveur…). */
	private static boolean connu(int c) { return c < 0x590 || c >= 0x1E00 && c < 0x2000 || c >= 0x2010 && c < 0x2070 || c == 0x20AC || c == 0x2122 || c == 0x2212; }
	/** Ni commande, ni signe qui retourne ou cache le texte. */
	private static boolean lisible(int c) { return c >= ' ' && (c < 0x7F || c >= 0xA0) && c != 0xAD && (c < 0x200B || c > 0x200F) && (c < 0x2028 || c > 0x202E) && (c < 0x2060 || c > 0x206F) && c != 0xFEFF && (c < 0xD800 || c > 0xDFFF) && c != 0xFFFD; }

	/** Le même texte avec nos lettres, ses couleurs éclaircies s'il le faut, sans code « § » ni signe caché. */
	private static MutableComponent habiller(Component c, int police, int[] jeu) {
		MutableComponent r = Component.empty();
		FontDescription f = police(police);
		c.visit((st, s) -> {
			Style q = st;
			StringBuilder b = new StringBuilder();
			boolean nous = true;
			for (int i = 0; i < s.length(); ) {
				int x = s.codePointAt(i);
				i += Character.charCount(x);
				if (x == '§' && i < s.length()) {
					ChatFormatting y = ChatFormatting.getByCode(s.charAt(i++));
					poser(r, b, q, nous, f, jeu);
					if (y != null) q = q.applyLegacyFormat(y);
					continue;
				}
				if (x == '\n' || x == '\t') x = ' ';
				if (x == ' ' && i < s.length() && s.charAt(i) == '%') x = '\u00A0';      // « 8 % » ne se coupe pas en deux
				if (!lisible(x)) continue;
				boolean n = connu(x);
				if (n != nous) { poser(r, b, q, nous, f, jeu); nous = n; }
				b.appendCodePoint(x);
			}
			poser(r, b, q, nous, f, jeu);
			return Optional.empty();
		}, Style.EMPTY);
		return r;
	}
	private static void poser(MutableComponent r, StringBuilder b, Style q, boolean nous, FontDescription f, int[] jeu) {
		if (b.isEmpty()) return;
		boolean base = q.getFont().equals(FontDescription.DEFAULT);
		if (base && nous) q = q.withFont(f); else jeu[0] = Math.max(jeu[0], base && b.codePoints().allMatch(x -> x >= 0x2190 && x < 0x2C00) ? 1 : 2);
		if (q.getColor() != null) q = q.withColor(clair(q.getColor().getValue()) & 0xFFFFFF);
		r.append(Component.literal(b.toString()).withStyle(q));
		b.setLength(0);
	}
	/** Les couleurs du jeu sont faites pour son fond violet : les gris deviennent ceux du croquis, le bleu sombre et le noir s'éclaircissent. */
	private static int clair(int c) {
		c &= 0xFFFFFF;
		if (c == 0x555555) return Tera.PALE;
		if (c == 0xAAAAAA) return Tera.DOUX;
		if (c == 0xFFFFFF) return Tera.CLAIR;
		for (int i = 0; i < 6; i++) {
			double l = (.299 * (c >> 16 & 255) + .587 * (c >> 8 & 255) + .114 * (c & 255)) / 255;
			if (l >= .42) break;
			c = Suivi.melange(0xFF000000 | c, 0xFFFFFFFF, .22) & 0xFFFFFF;
		}
		return 0xFF000000 | c;
	}
	private static String nu(String s) { StringBuilder b = new StringBuilder(); s.replaceAll("§.", "").codePoints().filter(Bulles::lisible).forEach(b::appendCodePoint); return b.toString().strip(); }
	private static T court(String s, int police, int w) {
		T a = t(s, police);
		int n = s.length();
		while (n > 1 && a.w > w) { n = s.offsetByCodePoints(n, -1); a = t(s.substring(0, n).stripTrailing() + "…", police); }
		return a;
	}
	/** La première couleur écrite dans ce texte, ou celle-là. */
	private static int couleur(Component c, int sinon) {
		int[] r = { sinon };
		c.visit((st, s) -> { if (s.isBlank() || st.getColor() == null) return Optional.empty(); r[0] = 0xFF000000 | clair(st.getColor().getValue()); return Optional.of(true); }, Style.EMPTY);
		return r[0];
	}

	// ------------------------------------------------------------------ une bulle

	private interface Trace { void faire(GuiGraphicsExtractor g, int x, int milieu, int w); }
	private record Rang(int h, Trace t) {}
	private record Mot(T t, int c) {}

	private static final class Carte {
		int w = p(L), h, vue, tete = p(94), couleur;
		boolean petite, refus, etoile;
		@Nullable ItemStack objet;
		T nom, plus, ruban;
		int voie = -1;
		final List<Mot> sous = new ArrayList<>();
		final List<Rang> rangs = new ArrayList<>();
		final List<String> dit = new ArrayList<>();

		int interieur() { return w - 2 * p(M); }

		static Carte petite(BullesLecture a) {
			Carte c = new Carte();
			c.petite = true;
			int le = Minecraft.getInstance().getWindow().getGuiScaledWidth() * Polices.echelle();
			String n = nu(a.nom.getString());
			c.nom = court(n, Suivi.GRAS, le - 2 * p(20));
			c.couleur = couleur(a.nom, Tera.CLAIR);
			c.w = c.nom.w + p(32);
			c.h = p(42);
			c.dit.add(n);
			return c;
		}

		/** face : la pièce portée à laquelle on compare. */
		static Carte de(BullesLecture a, @Nullable BullesLecture face, String ruban) {
			Carte c = new Carte();
			String n = nu(a.nom.getString());
			c.couleur = a.voie > 0 ? Tera.VOIES[a.voie] : a.rarete >= 0 && !a.bouton ? RARETES[a.rarete] : couleur(a.nom, a.sorte.isEmpty() ? Tera.CLAIR : Tera.TITRE);
			c.voie = a.voie;
			Identifier modele = a.objet.get(DataComponents.ITEM_MODEL);
			c.objet = modele != null && modele.getPath().contains("invisible") ? null : a.objet;
			if (a.renfort > 0) c.plus = t("+" + a.renfort, Tera.GROS);
			if (!ruban.isEmpty()) c.ruban = t(ruban, Suivi.FIN);
			c.dit.add(n + (a.renfort > 0 ? " +" + a.renfort : ""));
			c.sousTitre(a);
			if (c.objet == null && c.sous.isEmpty()) c.tete = p(56);
			int place = c.interieur() - (c.objet == null ? 0 : p(OBJET + 6) + p(12)) - (c.plus == null ? 0 : c.plus.w + p(12));
			c.nom = t(n, Tera.GRAND);
			if (c.nom.w > place) c.nom = t(n, Suivi.GRAS);
			if (c.nom.w > place) { c.nom = court(n, Suivi.GRAS, place); c.brute(Component.literal(n), Tera.CLAIR); }
			c.corps(a, face);
			c.h = c.tete + p(10);
			for (Rang r : c.rangs) c.h += r.h;
			// un peu trop haute pour l'écran : on serre les lignes avant de demander la molette
			int place2 = Minecraft.getInstance().getWindow().getGuiScaledHeight() * Polices.echelle() - 2 * p(6), fixe = c.tete + p(10);
			if (c.h > place2 && c.h - fixe > 0 && (place2 - fixe) / (double) (c.h - fixe) >= .86) {
				double k = (place2 - fixe) / (double) (c.h - fixe);
				c.rangs.replaceAll(r -> new Rang((int) Math.floor(r.h * k), r.t));
				c.h = fixe;
				for (Rang r : c.rangs) c.h += r.h;
			}
			return c;
		}

		private void sousTitre(BullesLecture a) {
			if (a.bouton) return;
			if (a.rarete >= 0 && a.voie < 0) sous.add(new Mot(t(tr("rarete." + RARETE[a.rarete]), Suivi.FIN), RARETES[a.rarete]));
			String s = !a.sorte.isEmpty() ? tr("sorte." + a.sorte) + (a.poids.isEmpty() ? "" : " (" + a.poids + ")") : a.genre.isEmpty() ? "" : tr("genre." + a.genre);
			if (!s.isEmpty() && !s.startsWith("elyndra.")) sous.add(new Mot(t(s, Suivi.FIN), Tera.DOUX));
			if (a.voie > 0) sous.add(new Mot(t(tr("voie" + a.voie), Suivi.FIN), Tera.VOIES[a.voie]));
			if (a.parfait) { etoile = true; sous.add(new Mot(t(tr("parfait"), Suivi.FIN), Tera.OR)); }
			for (Mot m : sous) dit.add("(" + texte(m.t) + ")");
		}

		private void corps(BullesLecture a, @Nullable BullesLecture face) {
			if (image != null) dessinDuJeu();
			boolean bas = Serveur.niveau() >= 0 && a.requis > Serveur.niveau();
			refus = bas || a.brise;
			if (a.brise) bandeau("alerte", tr("brise"), null);
			if (bas) bandeau("cadenas", tr("niveau_requis", a.requis), tr("tu_es", Serveur.niveau()));
			if (a.requis >= 0 && !bas || a.niveau >= 0) niveaux(bas ? -1 : a.requis, a);
			if (a.liee) { ligne(28, (g, x, y, w) -> marque(g, "lien", x + p(9), y, 18, AME)); T l = t(tr("liee"), Suivi.FIN); sur((g, x, y, w) -> l.a(g, x + p(28), y, AME)); dit.add(tr("liee")); }
			if (quete != null) {
				Quete q = quete;
				a.traits.removeIf(c -> c.getString().strip().matches("✦ (Objet de quête|Quest item)"));       // la ligne écrite sur l'objet : la nôtre en dit plus
				deux((g, x, y) -> Tera.signe(g, "quete", x + p(16), y, 18, q.couleur()), tr(q.enCours() ? "quete" : "quete_finie"), q.couleur(), q.nom(), q.enCours() ? Tera.CLAIR : Tera.PALE, 32);
			}
			if (a.brise || bas || a.requis >= 0 || a.niveau >= 0 || a.liee || quete != null) { if (!a.notes.isEmpty()) vide(6); }
			for (Component c : a.notes) brute(c, Tera.DOUX);
			if (!a.touches.isEmpty()) touches(a);
			plat(a);
			String genre = a.sorte.isEmpty() ? "m" : tr("sorte." + a.sorte + ".g");
			if (!a.stats.isEmpty()) {
				titre(tr("donne_" + genre), face == null ? null : a.arme ? tr("face_" + genre) : tr("face_a", nu(face.nom.getString())));
				for (String k : BullesLecture.ORDRE) if (a.stats.containsKey(k) || face != null && face.stats.containsKey(k)) stat(k, a.stats.getOrDefault(k, 0.0), face == null ? null : face.stats.getOrDefault(k, 0.0));
			}
			if (!a.traits.isEmpty() && a.arme && !a.stats.isEmpty()) filet();
			for (Component c : a.traits) trait(c);
			if (!a.panoplie.isEmpty()) {
				titre(a.panoplie, tr("sur", a.portees, a.pieces));
				for (BullesLecture.Palier q : a.paliers) palier(q, a.portees >= q.n());
			} else for (BullesLecture.Palier q : a.paliers) palier(q, false);
			if (!a.cristalNom.isEmpty() || a.chasse || !a.glyphes.isEmpty() || !a.sorts.isEmpty() || a.libres > 0) {
				if (!rangs.isEmpty()) filet();
				for (BullesLecture.Sort q : a.sorts) deux((g, x, y) -> pierre(g, q.id(), x, y), q.nom(), GLYPHE, q.effet(), Tera.CLAIR, 34);
				if (a.libres > 0) deux((g, x, y) -> marque(g, "glyphe", x + p(16), y, 18, Tera.GRIS), a.libres > 1 ? tr("glyphes_libres", a.libres) : tr("glyphes_libre"), Tera.PALE, tr("glyphes_ou"), Tera.GRIS, 30);
				if (!a.cristalNom.isEmpty()) serti(a); else if (a.chasse) deux((g, x, y) -> marque(g, "chasse", x + p(16), y, 24, Tera.GRIS), tr("chasse"), Tera.PALE, tr("chasse_aide"), Tera.GRIS, 34);
				for (BullesLecture.Glyphe q : a.glyphes) {
					String d = switch (q.cle()) { case "tranchant" -> tr("glyphe.tranchant", nb(q.niveau() * .5 + .5)); case "protection" -> tr("glyphe.protection", pc(Math.min(80, q.niveau() * 4))); case "" -> ""; default -> tr("glyphe." + q.cle()); };
					int k = couleur(q.nom(), GLYPHE);
					deux((g, x, y) -> marque(g, "glyphe", x + p(16), y, 18, Tera.SIGNE), nu(q.nom().getString()), k == Tera.DOUX ? GLYPHE : k, d, Tera.CLAIR, 28);
				}
			}
			usages(a);
			boolean dur = !a.bouton && !a.sorte.isEmpty() && a.voie < 0 && a.objet.isDamageableItem();
			if (dur || a.revente > 0 || !a.reparation.isEmpty()) {
				if (!rangs.isEmpty()) filet();
				if (dur) solidite(a);
				if (a.revente > 0) prix(a.revente, a.objet.getCount());
				if (!a.reparation.isEmpty()) brute(Component.literal(a.reparation), Tera.PALE);
			}
			if (!a.suite.isEmpty()) { if (rangs.size() > a.notes.size() || !a.notes.isEmpty()) vide(8); for (Component c : a.suite) brute(c, Tera.DOUX); }
		}

		// ---- briques

		private void ligne(int h, Trace t) { rangs.add(new Rang(p(h), t)); }
		/** Dessine aussi ça sur la dernière ligne. */
		private void sur(Trace t) { Rang r = rangs.removeLast(); rangs.add(new Rang(r.h, (g, x, y, w) -> { r.t.faire(g, x, y, w); t.faire(g, x, y, w); })); }
		private void vide(int h) { ligne(h, (g, x, y, w) -> {}); }
		private void filet() { ligne(15, (g, x, y, w) -> Suivi.rect(g, x, y, w, Suivi.trait(1), Tera.FILET)); }

		private void titre(String s, @Nullable String fin) {
			T a = court(s, Suivi.GRAS, interieur() * 2 / 3), b = fin == null ? null : court(fin, Suivi.LETTRE, interieur() - a.w - p(30));
			dit.add("# " + s + (fin == null ? "" : " | " + fin));
			ligne(38, (g, x, y, w) -> {
				int m = y + p(3), d = x + a.w + p(12), f = b == null ? x + w : x + w - b.w - p(12);
				a.a(g, x, m, Tera.TITRE);
				if (d < f) Suivi.rect(g, d, m + p(1), f - d, Suivi.trait(1), 0x505B8FB8);
				if (b != null) b.fin(g, x + w, m, Tera.PALE);
			});
		}

		/** Une ligne telle que l'objet l'écrit, avec ses couleurs, sur autant de lignes qu'il faut. */
		private void brute(Component c, int sinon) { retrait(c, sinon, 0, null, 26); dit.add(nu(c.getString())); }
		private void retrait(Component c, int sinon, int marge, @Nullable Trace signe, int h) {
			int[] jeu = new int[1];                                              // 0 : nos lettres, 1 : avec des signes du jeu, 2 : avec ses lettres, plus hautes
			MutableComponent m = habiller(c, Suivi.FIN, jeu);
			if (m.getString().isBlank()) { vide(12); return; }
			int e = Polices.echelle(), rh = Math.max(p(h), jeu[0] == 2 ? 11 * e : jeu[0] == 1 ? 8 * e - p(2) : 0);
			boolean un = true;
			for (FormattedCharSequence s : Minecraft.getInstance().font.split(m, Math.max(20, (interieur() - marge) / e))) {
				T t = t(s, Suivi.FIN);
				Trace q = un ? signe : null;
				rangs.add(new Rang(rh, (g, x, y, w) -> { if (q != null) q.faire(g, x, y, w); t.a(g, x + marge, y, sinon); }));
				un = false;
			}
		}
		/** « ✦ Enflamme ce qu'elle touche » : l'étoile devient un signe, les mots ne changent pas. */
		private void trait(Component c) {
			String s = nu(c.getString()).replaceFirst("^[✦✧◇]\\s*", "").replaceFirst("^(.+) : -(\\d+ ?%) de dégâts$", "$1 : dégâts −$2");
			retrait(Component.literal(s), Tera.CLAIR, p(42), (g, x, y, w) -> marque(g, "etoile", x + p(16), y, 18, Tera.ORANGE), 28);
			dit.add("* " + s);
		}

		private void bandeau(String signe, String mot, @Nullable String fin) {
			T a = t(mot, Suivi.GRAS), b = fin == null ? null : t(fin, Suivi.FIN);
			dit.add("! " + mot + (fin == null ? "" : " | " + fin));
			boolean tient = b == null || p(44) + a.w + p(20) + b.w + p(14) <= interieur();
			ligne(62, (g, x, y, w) -> {
				int h = p(46), y0 = y - h / 2;
				g.fillGradient(x, y0, x + w, y0 + h, 0x70A02A20, 0x40601812);
				Suivi.encadre(g, x, y0, w, h, Suivi.trait(1), ROUGE);
				Tera.signe(g, signe, x + p(22), y, 24, ROUGE);
				a.a(g, x + p(44), y, 0xFFFFB3A6);
				if (b != null && tient) b.fin(g, x + w - p(14), y, Tera.CLAIR);
			});
			if (!tient) ligne(26, (g, x, y, w) -> b.a(g, x, y, Tera.CLAIR));
		}

		private void niveaux(int requis, BullesLecture a) {
			boolean su = Serveur.niveau() >= 0;
			T r = requis < 0 ? null : t(tr("niveau_requis", requis), Suivi.FIN), n = a.niveau < 0 ? null : t(tr(a.maximum ? "piece_max" : "piece", a.niveau), Suivi.FIN);
			if (r != null) dit.add((su ? "ok " : "? ") + texte(r));
			if (n != null) dit.add(texte(n) + " " + a.jauge + "/10");
			int c = su ? Tera.VERT : Tera.DOUX, m = su ? p(26) : 0;
			ligne(30, (g, x, y, w) -> {
				if (r != null) { if (su) Tera.signe(g, "coche", x + p(9), y, 18, Tera.VERT); r.a(g, x + m, y, c); }
				if (n == null) return;
				int bw = a.jauge < 0 ? 0 : p(80), sw = p(6), d = x + w - bw;
				for (int i = 0; i < 10 && bw > 0; i++) Suivi.rect(g, d + i * bw / 10, y - p(3), sw, p(8), i < a.jauge ? Tera.OR : 0xFF22344A);
				n.fin(g, bw > 0 ? d - p(12) : d, y, Tera.DOUX);
			});
		}

		private static final List<String> POURCENT = List.of("critique", "vol", "distance", "magique", "recul", "minage", "recolte", "vitesse", "usure"), PLUS = List.of("vie", "distance", "minage", "efficacite", "vitesse"), MOINS = List.of("recul", "usure");
		/** « 1 cœur », « 1,25 cœur », « 4,5 cœurs ». */
		private String coeurs(double v) {
			String s = java.math.BigDecimal.valueOf(Math.round(v * 100) / 100.0).stripTrailingZeros().toPlainString();
			return tr(v < 2 ? "nb_coeur" : "nb_coeurs", Minecraft.getInstance().options.languageCode.startsWith("fr") ? s.replace('.', ',') : s);
		}
		private void stat(String k, double v, @Nullable Double autre) {
			boolean pour = POURCENT.contains(k);
			T a = t(tr("stat." + k), Suivi.BUT), n = t(k.equals("coup") || k.equals("creature") ? coeurs(v / 2) : v == 0 && MOINS.contains(k) ? tr("normal." + k) : (v == 0 ? "" : PLUS.contains(k) ? "+" : MOINS.contains(k) ? "−" : "") + (pour ? pc(v) : nb(v)), Suivi.GRAS);
			double d = autre == null ? 0 : (Math.round(v * 10) - Math.round(autre * 10)) / 10.0;
			T e = autre == null ? null : t(d == 0 ? "=" : (d > 0 != MOINS.contains(k) ? "+" : "−") + (pour ? pc(Math.abs(d)) : nb(Math.abs(d))), Suivi.GRAS);
			dit.add(texte(a) + " = " + texte(n) + (e == null ? "" : " (" + texte(e) + ")"));
			int c = d > 0 ? Tera.VERT : d < 0 ? ROUGE : Tera.GRIS;
			ligne(27, (g, x, y, w) -> { a.a(g, x, y, Tera.DOUX); int q = x + w; if (e != null) { e.fin(g, q, y, c); q -= p(78); } n.fin(g, q, y, Tera.CLAIR); });
		}

		private void palier(BullesLecture.Palier q, boolean actif) {
			T n = t(String.valueOf(q.n()), Suivi.FIN), f = t(tr(actif ? "actif" : "a_venir"), Suivi.LETTRE);
			int c = actif ? Tera.VERT : Tera.PALE, avant = rangs.size();
			dit.add((actif ? "[x] " : "[ ] ") + q.n() + " : " + q.texte() + (q.plus().isEmpty() ? "" : " + " + String.join(" + ", q.plus())));
			Trace tete = (g, x, y, w) -> {
				int k = p(22), ky = y - k / 2;
				Suivi.rect(g, x, ky, k, k, actif ? 0xFF1D5A36 : 0xFF111B27);
				Suivi.encadre(g, x, ky, k, k, Suivi.trait(1), actif ? Tera.VERT : 0xFF3A4B5C);
				n.centre(g, x + k / 2, y, actif ? Tera.CLAIR : Tera.PALE);
				f.fin(g, x + w, y, actif ? Tera.VERT : Tera.GRIS);
			};
			int le = w;
			w -= f.w + p(14);                                                    // le texte s'arrête avant « à venir »
			retrait(Component.literal(q.texte()), c, p(34), null, 26);
			for (String s : q.plus()) retrait(Component.literal(s), c, p(34), null, 24);
			w = le;
			Rang r = rangs.get(avant);
			rangs.set(avant, new Rang(r.h, (g, x, y, w) -> { tete.faire(g, x, y, w); r.t.faire(g, x, y, w); }));
			vide(3);
		}

		private interface Signe { void faire(GuiGraphicsExtractor g, int x, int y); }
		/** Un signe, un nom, et ce qu'il fait à droite ; en dessous si ça ne tient pas. */
		private void deux(Signe s, String nom, int c, String effet, int ce, int h) {
			T a = court(nom, Suivi.FIN, interieur() - p(42)), b = t(effet, Suivi.FIN);
			dit.add("- " + nom + (effet.isEmpty() ? "" : " | " + effet));
			boolean tient = p(42) + a.w + p(16) + b.w <= interieur();
			ligne(h, (g, x, y, w) -> { s.faire(g, x, y); a.a(g, x + p(42), y, c); if (tient) b.fin(g, x + w, y, ce); });
			if (!tient) retrait(Component.literal(effet), ce, p(42), null, 24);
		}
		private void serti(BullesLecture a) {
			Identifier f = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/item/renfort/cristal_" + a.cristal + ".png");
			boolean la = Minecraft.getInstance().getResourceManager().getResource(f).isPresent();
			deux((g, x, y) -> { int t = p(32); if (la) g.blit(RenderPipelines.GUI_TEXTURED, f, x + p(16) - t / 2, y - t / 2, 0F, 0F, t, t, 16, 16, 16, 16, 0xFFFFFFFF); else marque(g, "cristal", x + p(16), y, 24, AME); }, a.cristalNom, AME, a.cristalTexte, Tera.CLAIR, 34);
		}

		/** Le dessin d'un glyphe de sort, lu dans le pack du serveur ; notre signe s'il n'y est pas. */
		private static void pierre(GuiGraphicsExtractor g, String id, int x, int y) {
			Identifier f = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/item/glyphes/glyphe_" + id + ".png");
			int t = p(32);
			if (Minecraft.getInstance().getResourceManager().getResource(f).isPresent()) g.blit(RenderPipelines.GUI_TEXTURED, f, x + p(16) - t / 2, y - t / 2, 0F, 0F, t, t, 16, 16, 16, 16, 0xFFFFFFFF);
			else marque(g, "glyphe", x + p(16), y, 24, GLYPHE);
		}
		private void solidite(BullesLecture a) {
			int max = a.objet.getMaxDamage(), reste = max - a.objet.getDamageValue();
			// ItemsAdder compte l'usure de ses objets lui-même : le jeu n'en montre que la proportion. Les nombres ne sont écrits que si ce sont les siens.
			boolean vrais = a.id.isEmpty() || a.fiche != null && a.fiche.usure() == max;
			double k = max <= 0 ? 0 : reste / (double) max;
			T s = t(tr("solidite"), Suivi.FIN), n = vrais ? t(tr("sur", Tera.argent(reste), Tera.argent(max)), Suivi.FIN) : null;
			dit.add(texte(s) + " " + (n == null ? "~" + Math.round(k * 100) : texte(n)));
			ligne(30, (g, x, y, w) -> {
				s.a(g, x, y, Tera.DOUX);
				int u = x + s.w + p(16), b = x + w;
				if (n != null) { n.fin(g, b, y, Tera.CLAIR); b -= Math.max(p(118), n.w + p(16)); }
				Tera.barre(g, u, y - p(4), b - u, p(10), k, k < .25 ? ROUGE : k < .5 ? Tera.OR : Tera.VERT);
			});
		}
		private void prix(int v, int combien) {
			T a = t(tr("revente"), Suivi.FIN), n = t(tr(v > 1 ? "pieces" : "une_piece", Tera.argent(v)), Suivi.GRAS), s = combien < 2 ? null : t(tr("pour_les", Tera.argent((long) v * combien), combien), Suivi.LETTRE);
			dit.add(texte(a) + " " + texte(n) + (s == null ? "" : " (" + texte(s) + ")"));
			ligne(30, (g, x, y, w) -> {
				a.a(g, x, y, Tera.DOUX);
				if (s != null) s.a(g, x + a.w + p(14), y + p(1), Tera.PALE);
				n.fin(g, x + w, y, Tera.ORCLAIR);
				Tera.piece(g, x + w - n.w - p(20), y, 28);
			});
		}

		private void plat(BullesLecture a) {
			if (!a.genre.equals("plat")) return;
			vide(6);
			if (a.nourrit > 0) icones(tr("nourrit"), "hud/food_full", "hud/food_half", null, a.nourrit);
			if (a.coeurs > 0) {
				icones(tr("coeurs"), "hud/heart/absorbing_full", "hud/heart/absorbing_half", "hud/heart/container", a.coeurs * 2);
				if (a.plat != null && a.plat.secondes() > 0) duree(tr("pendant"), temps(a.plat.secondes()));
			}
			if (!a.effets.isEmpty() && rangs.size() > 1) filet();
			for (BullesLecture.Effet e : a.effets) duree(e.nom(), e.duree());
			if (a.remplace) { filet(); brute(Component.literal(tr("remplace")), Tera.PALE); }
		}
		private static String temps(int s) { return (s >= 60 ? s / 60 + " min" : "") + (s % 60 == 0 ? "" : (s >= 60 ? " " : "") + s % 60 + " s"); }
		private void duree(String quoi, String n) { T a = t(quoi, Suivi.BUT), b = t(n, Suivi.GRAS); dit.add(quoi + " = " + n); ligne(27, (g, x, y, w) -> { a.a(g, x, y, Tera.DOUX); b.fin(g, x + w, y, Tera.CLAIR); }); }
		/** demis : combien de moitiés. */
		private void icones(String quoi, String plein, String demi, @Nullable String fond, int demis) {
			T a = t(quoi, Suivi.BUT);
			dit.add(quoi + " = " + nb(demis / 2.0));
			int n = (demis + 1) / 2, e = Polices.echelle(), k = Math.max(1, e - 1), t = 9 * k, pas = t - k;
			if (n > 10 || a.w + p(16) + n * pas + k > interieur()) { duree(quoi, nb(demis / 2.0)); dit.removeLast(); return; }
			Identifier ip = Identifier.withDefaultNamespace(plein), id = Identifier.withDefaultNamespace(demi), f = fond == null ? null : Identifier.withDefaultNamespace(fond);
			ligne(34, (g, x, y, w) -> {
				a.a(g, x, y, Tera.DOUX);
				for (int i = 0; i < n; i++) {
					int u = x + w - t - (n - 1 - i) * pas;
					if (f != null) g.blitSprite(RenderPipelines.GUI_TEXTURED, f, u, y - t / 2, t, t);
					g.blitSprite(RenderPipelines.GUI_TEXTURED, i == n - 1 && demis % 2 == 1 ? id : ip, u, y - t / 2, t, t);
				}
			});
		}

		/** À quoi il sert et où le trouver, d'après sa fiche des crafts. */
		private void usages(BullesLecture a) {
			CraftsDonnees.Fiche f = a.craft;
			var tout = CraftsDonnees.fiches();
			if (f == null || tout == null || !BullesLecture.USAGES.contains(f.genre())) return;
			List<CraftsDonnees.Fiche> l = new ArrayList<>();
			for (String s : f.sert()) if (tout.get(s) != null) l.add(tout.get(s));
			if (!l.isEmpty()) {
				titre(tr("fabriquer"), l.size() > 3 ? autres(l.size() - 3) : null);
				for (CraftsDonnees.Fiche q : l.subList(0, Math.min(3, l.size()))) {
					T n = court(q.nom(), Suivi.BUT, interieur() - p(44));
					dit.add("-> " + q.nom());
					ligne(40, (g, x, y, w) -> { fiche(g, q, x + p(16), y, 32); n.a(g, x + p(44), y, Tera.CLAIR); });
				}
			}
			if (f.ou().isEmpty()) return;
			List<CraftsDonnees.Lieu> ou = f.ou().subList(0, Math.min(3, f.ou().size()));
			String commun = null;                                               // « à partir du niveau 8 » pour tous : dit une seule fois, dans le titre
			for (CraftsDonnees.Lieu q : ou) { var m = NIVEAU.matcher(q.mot()); String n = m.find() ? m.group(1) : ""; commun = commun == null || commun.equals(n) ? n : ""; }
			boolean tous = commun != null && !commun.isEmpty();
			titre(tr("trouver"), tous ? tr("des_niveau", commun) : f.ou().size() > 3 ? autres(f.ou().size() - 3) : null);
			for (CraftsDonnees.Lieu q : ou) {
				String mot = q.mot(), quand = "", detail = mot;
				var m = SOUVENT.matcher(mot);
				if (m.matches()) { quand = m.group(1).toLowerCase(Locale.ROOT); detail = m.group(2) == null ? "" : m.group(2); }
				if (tous) detail = "";
				T b = t(quand, Suivi.FIN), n = court(q.nom(), Suivi.BUT, interieur() - b.w - p(16));
				dit.add("@ " + q.nom() + " | " + quand + (detail.isEmpty() ? "" : " | " + detail));
				ligne(27, (g, x, y, w) -> { n.a(g, x, y, Tera.CLAIR); b.fin(g, x + w, y, Tera.DOUX); });
				if (!detail.isEmpty()) for (String s : Suivi.couper(detail, Suivi.LETTRE, interieur(), 2)) { T d = t(s, Suivi.LETTRE); ligne(21, (g, x, y, w) -> d.a(g, x, y - p(2), Tera.PALE)); }
			}
		}
		private static final java.util.regex.Pattern NIVEAU = java.util.regex.Pattern.compile("(?:À partir du niveau|From level) (\\d+)$"), SOUVENT = java.util.regex.Pattern.compile("(Presque toujours|Souvent|Parfois|Rarement|Très rarement|Almost always|Often|Sometimes|Rarely|Very rarely|[\\d,.]+ ?%)(?:\\. (.+))?");

		private void touches(BullesLecture a) {
			titre(tr("touches"), null);
			var o = Minecraft.getInstance().options;
			List<List<Object>> dessins = new ArrayList<>();
			List<Integer> cols = new ArrayList<>();
			for (int n : a.touches) {
				List<Object> l = switch (n) { case 1 -> List.of(touche(o.keyUse), t(tr("tenu"), Suivi.FIN)); case 2 -> List.of(touche(o.keyAttack)); case 3 -> List.of(touche(o.keySwapOffhand)); case 4 -> List.of(touche(o.keyShift), t("+", Suivi.FIN), touche(o.keySwapOffhand)); default -> List.of(touche(o.keyUse)); };
				int w = 0;
				for (Object q : l) w += large(q) + p(7);
				cols.add(Math.min(Math.max(p(114), w + p(5)), interieur() * 3 / 5));
				dessins.add(l);
			}
			for (int i = 0; i < dessins.size(); i++) {
				List<Object> l = dessins.get(i);
				int c = cols.get(i);
				String mot = tr("touche" + a.touches.get(i));
				T t = court(mot, Suivi.BUT, interieur() - c);
				dit.add(String.join(" ", l.stream().map(q -> q instanceof String s ? "<" + s + ">" : q instanceof Cap k ? "[" + texte(k.t) + "]" : texte((T) q)).toList()) + " : " + mot);
				ligne(41, (g, x, y, w) -> { int u = x; for (Object q : l) { touche(g, q, u, y); u += large(q) + p(7); } t.a(g, x + c, y, Tera.CLAIR); });
			}
		}
		/** Une touche du clavier dessinée, prête. */
		private record Cap(T t, int w) {}
		private static Object touche(KeyMapping k) {
			String s = k.saveString();
			if (s.equals("key.mouse.left")) return "gauche";
			if (s.equals("key.mouse.right")) return "droite";
			String n = nu(k.getTranslatedKeyMessage().getString());
			if (n.length() == 1) n = n.toUpperCase(Locale.ROOT);
			T t = court(n.replaceFirst("^(Maj|Shift|Ctrl|Contrôle)\\.? [Gg]auche$", "$1").replaceFirst("^Left (Shift|Control)$", "$1"), Suivi.FIN, p(120));
			return new Cap(t, Math.max(p(30), t.w + p(18)));
		}
		private static int large(Object q) { return q instanceof T t ? t.w : q instanceof Cap c ? c.w : p(33); }
		private static void touche(GuiGraphicsExtractor g, Object q, int x, int y) {
			if (q instanceof T t) { t.a(g, x, y, Tera.PALE); return; }
			if (q instanceof String s) { marque(g, "souris", x + p(18), y, 36, Tera.DOUX); marque(g, s, x + p(18), y, 36, Tera.OR); return; }
			Cap c = (Cap) q;
			int h = p(30), b = p(4);
			Suivi.rect(g, x, y - h / 2, c.w, h + b, 0xFF0A141F);
			g.fillGradient(x, y - h / 2, x + c.w, y + h / 2, 0xFF3A5269, 0xFF1D2F42);
			Suivi.encadre(g, x, y - h / 2, c.w, h + b, Suivi.trait(1), 0xFF6C8CA8);
			Suivi.rect(g, x, y + h / 2, c.w, Suivi.trait(1), 0xFF6C8CA8);
			c.t.centre(g, x + c.w / 2, y, Tera.CLAIR);
		}

		private void dessinDuJeu() {
			var police = Minecraft.getInstance().font;
			int e = Polices.echelle(), iw = image.getWidth(police), ih = hautImage;
			w = Math.max(w, iw * e + 2 * p(M));
			dit.add("(dessin du jeu)");
			rangs.add(new Rang(ih * e + p(8), (g, x, y, w) -> {
				if (image == null) return;
				g.pose().pushMatrix();
				g.pose().translate(x, y - ih * e / 2F);
				g.pose().scale(e);
				try { image.extractText(g, police, 0, 0); image.extractImage(police, 0, 0, iw, ih, g); } finally { g.pose().popMatrix(); }
			}));
		}

		// ---- dessin

		void dessiner(GuiGraphicsExtractor g, int x, int y) {
			int c = refus ? ROUGE : couleur, rvb = c & 0xFFFFFF, un = Suivi.trait(1), b = Suivi.trait(2), h = vue;
			for (int i = 1; i <= 4; i++) { int o = p(3) * i; Suivi.rect(g, x - o, y - o + p(3), w + 2 * o, h + 2 * o, 0x1C000000); }
			Suivi.rect(g, x, y, w, h, 0xFB070D15);
			if (petite) { Suivi.encadre(g, x, y, w, h, un, Tera.LISERE); nom.centre(g, x + w / 2, y + h / 2, couleur); return; }
			g.fillGradient(x, y, x + w, y + Math.min(h, p(110)), 0x3C000000 | rvb, rvb);
			Suivi.encadre(g, x, y, w, h, un, Suivi.melange(c, 0xFF1A2836, .55));
			Suivi.rect(g, x, y, w, b, c);
			int k = p(14);
			for (int i = 0; i < 4; i++) { int cx = i % 2 == 0 ? x - un : x + w + un - k, cy = i < 2 ? y - un : y + h + un - b; Suivi.rect(g, cx, cy, k, b, Tera.OR); Suivi.rect(g, i % 2 == 0 ? x - un : x + w + un - b, i < 2 ? y - un : y + h + un - k, b, k, Tera.OR); }
			int m = p(M), kc = p(OBJET + 6), ky = y + p(13), tx = x + m, my = ky + kc / 2;
			if (objet != null) { Tera.cellule(g, tx, ky, kc, c, false); Dessins.objet(g, objet, tx + kc / 2, my, OBJET); tx += kc + p(12); } else if (tete < p(94)) my = y + p(30);
			boolean seul = sous.isEmpty();
			nom.a(g, tx, seul ? my : my - p(14), couleur);
			if (plus != null) plus.fin(g, x + w - m, my - p(12), Tera.ORCLAIR);
			int sy = my + p(17), a = tx;
			for (int i = 0; i < sous.size(); i++) {
				Mot q = sous.get(i);
				boolean fin = i == sous.size() - 1;
				if (fin && voie > 0) { Tera.embleme(g, voie, a, sy - p(11), p(22)); a += p(28); }
				if (fin && etoile) { marque(g, "etoile", a + p(9), sy, 18, Tera.OR); a += p(24); }
				q.t.a(g, a, sy, q.c);
				a += q.t.w + p(14);
			}
			if (ruban != null) {
				int l = ruban.w + p(24), rh = p(26), ry = y + p(94) - p(38);
				Suivi.rect(g, x + w - m - l, ry, l, rh, 0xFF17324A);
				Suivi.encadre(g, x + w - m - l, ry, l, rh, un, Tera.BORD);
				ruban.centre(g, x + w - m - l / 2, ry + rh / 2, Tera.CLAIR);
			}
			boolean coupe = vue < this.h;
			int z = y + tete, bas = y + h - (coupe ? p(30) : 0), d = coupe ? Math.min(defile, this.h - vue + p(26)) : 0;
			if (coupe) g.enableScissor(x, z, x + w, bas);
			z -= d;
			for (Rang r : rangs) { if (!coupe || z + r.h > y + tete && z < bas) r.t.faire(g, x + m, z + r.h / 2, w - 2 * m); z += r.h; }
			if (!coupe) return;
			g.disableScissor();
			int max = this.h - vue + p(26), hb = bas - y - tete, hc = Math.max(p(20), hb * hb / (hb + max));
			Suivi.rect(g, x + w - p(9), y + tete, p(4), hb, 0xFF0A1420);
			Suivi.rect(g, x + w - p(9), y + tete + (int) ((hb - hc) * (d / (double) max)), p(4), hc, 0xFFB98A44);
			Suivi.rect(g, x + un, bas, w - 2 * un, un, Tera.FILET);
			Tera.centre(g, tr(seule(Minecraft.getInstance().gui.screen()) ? "molette" : "molette_maj"), Suivi.LETTRE, x + w / 2, bas + p(14), Tera.PALE);
		}
	}

	private static String texte(T t) { StringBuilder b = new StringBuilder(); t.s.accept((i, s, c) -> { b.appendCodePoint(c); return true; }); return b.toString(); }

	private static void marque(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int i = SIGNES.indexOf(nom), t = p(taille);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/bulles/signes_" + taille + "_" + Math.clamp(Polices.echelle(), 1, Polices.MAX) + ".png"), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, SIGNES.size() * (t + 2), t, c);
	}
	/** L'image d'une fiche des crafts. */
	private static void fiche(GuiGraphicsExtractor g, CraftsDonnees.Fiche f, int cx, int cy, int taille) {
		if (f.minecraft()) { Dessins.objet(g, f.objet(), cx, cy, taille); return; }
		int t = p(taille);
		if (f.it() > 0) g.blit(RenderPipelines.GUI_TEXTURED, CraftsDonnees.PLANCHE, cx - t / 2, cy - t / 2, f.ix(), f.iy(), t, t, f.it(), f.it(), CraftsDonnees.largeur, CraftsDonnees.hauteur, 0xFFFFFFFF);
	}
}
