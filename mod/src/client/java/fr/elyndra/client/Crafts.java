package fr.elyndra.client;

import fr.elyndra.client.CraftsDonnees.Fiche;
import fr.elyndra.client.CraftsDonnees.Lieu;
import fr.elyndra.client.CraftsDonnees.Recette;
import fr.elyndra.client.mixin.SacAccessor;
import java.text.Normalizer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Tous les crafts à côté de l'inventaire et de l'établi : la liste à droite, la fiche de l'objet choisi à gauche.
 * C'est un livre, rien de plus : il lit le sac du joueur, ne bouge aucun objet et n'envoie rien au serveur.
 * Une touche sur un objet pointé (R : sa recette, U : à quoi il sert) ouvre sa fiche, comme dans NEI.
 */
public final class Crafts {
	/** Une zone qui se clique, posée au moment où elle est dessinée. */
	private record Zone(int x, int y, int w, int h, String nom, @Nullable Runnable action, @Nullable String objet) {
		boolean dans(double a, double b) { return a >= x && a < x + w && b >= y && b < y + h; }
	}
	private record Besoin(List<String> choix, String nom, int faut, int ai) {}

	private static final int PLACE_MIN = 108, LARGE_MAX = 176, MARGE = 5, BORD = 7;
	private static final int VERT = 0xFF8BE06A, VERT_CLAIR = 0xFFA6F08A, FOND_VERT = 0xFF17301C, ROSE = 0xFFFFB3BF, ROUGE = 0xFFE0637A, FOND_ROUGE = 0xFF3A1626, CHOISI = 0xFF3A2768, ACTIF = 0xFF33215F;
	private static final String[][] RAYONS = { { "", "mc-crafting_table" }, { "combat", "epee_bleue" }, { "cuisine", "plat_soupe_carotte" }, { "outils", "marteau_fer" }, { "blocs", "briques_givrees" }, { "autres", "soie_lavelune" } };
	private static final Map<String, String> RAYON = Map.of("equipement", "combat", "cuisine", "cuisine", "outils", "outils", "deco", "outils", "blocs", "blocs", "taille", "blocs");
	private static final List<String> ORDRE = List.of("equipement", "outils", "cuisine", "nature", "mine", "butins", "deco", "blocs", "jeu", "taille");

	private static @Nullable KeyMapping kRecette, kUsage;
	private static @Nullable Screen ecran;
	private static boolean lu, ouvert = true;

	// ce que le joueur regarde (gardé quand il referme son inventaire)
	private static String rayon = "", cherche = "", choisi = "", vue = "faire";
	private static boolean seul, ecrit;
	private static int page, pages = 1, recette;
	private static double defil, defilMax;
	private static final Deque<String> pile = new ArrayDeque<>();

	private static final List<Zone> zones = new ArrayList<>();
	private static int[] liste, fiche;                                  // les deux panneaux : x, y, largeur, hauteur (nul : absent)
	private static boolean appui;                                       // le clic en cours a commencé sur nous

	// le sac, relu quelques fois par seconde
	private static Map<String, Integer> sac = Map.of();
	private static final Set<String> faisables = new HashSet<>();
	private static long sacA;
	private static int versionSac, versionVue = -1;
	private static List<Fiche> trouves = List.of();
	private static String cleVue = "";

	private Crafts() {}

	static void touches(KeyMapping recette, KeyMapping usage) { kRecette = recette; kUsage = usage; }

	static void preparer() { ScreenEvents.AFTER_INIT.register((mc, e, l, h) -> ouvrir(mc, e)); }

	/** Y a-t-il assez de place de chaque côté, et des fiches à montrer ? Sinon tout reste comme dans Minecraft. */
	public static boolean possible(int largeurEcran) { return CraftsDonnees.fiches() != null && (largeurEcran - 176) / 2 >= PLACE_MIN; }
	public static boolean affiche() { return ecran != null && Minecraft.getInstance().gui.screen() == ecran; }
	public static boolean ouverts() { return ouvert; }
	public static String choisi() { return choisi; }
	public static boolean ecrit() { return ecrit; }
	public static String cherche() { return cherche; }
	public static int trouves() { return trouves.size(); }
	public static boolean faisable(String id) { return faisables.contains(id); }
	public static int dansLeSac(String id) { return sac.getOrDefault(id, 0); }
	/** Milieu d'une zone, pour les essais (nul si elle n'est pas à l'écran). */
	public static int @Nullable [] zone(String nom) {
		for (Zone z : zones) if (z.nom.equals(nom)) return new int[] { z.x + z.w / 2, z.y + z.h / 2 };
		return null;
	}

	/** Ce point est-il sur l'un de nos panneaux ? */
	public static boolean sur(double x, double y) {
		if (!affiche()) return false;
		for (int[] p : new int[][] { liste, fiche }) if (p != null && x >= p[0] - 2 && x < p[0] + p[2] + 2 && y >= p[1] - 2 && y < p[1] + p[3] + 2) return true;
		for (Zone z : zones) if (z.dans(x, y)) return true;
		return false;
	}

	private static void ouvrir(Minecraft mc, Screen e) {
		if (!(e instanceof InventoryScreen) && !(e instanceof CraftingScreen)) { if (ecran != null) { ecran = null; zones.clear(); liste = fiche = null; } return; }
		if (!possible(e.width)) { ecran = null; return; }
		if (!lu) { lu = true; ouvert = Reglages.oui("crafts", true); }
		ecran = e;
		ecrit = appui = false;
		sacA = 0;
		zones.clear();
		liste = fiche = null;
		Screens.getWidgets(e).removeIf(w -> w instanceof ImageButton);     // le livre de recettes de Minecraft : le nôtre prend sa place
		AbstractContainerScreen<?> s = (AbstractContainerScreen<?>) e;
		ScreenEvents.afterBackground(e).register((x, g, mx, my, dt) -> dessiner(g, s, mx, my));
		ScreenMouseEvents.allowMouseClick(e).register((x, c) -> !clic(c.x(), c.y(), c.button()));
		ScreenMouseEvents.allowMouseRelease(e).register((x, c) -> { boolean a = appui; appui = false; return !a; });
		ScreenMouseEvents.allowMouseDrag(e).register((x, c, dx, dy) -> !appui);
		ScreenMouseEvents.allowMouseScroll(e).register((x, a, b, h, v) -> !molette(a, b, v));
		ScreenKeyboardEvents.allowKeyPress(e).register((x, k) -> !touche(s, k));
		ScreenKeyboardEvents.allowCharType(e).register((x, k) -> !lettre(k));
		ScreenEvents.remove(e).register(x -> { ecrit = appui = false; });
	}

	// ------------------------------------------------------------------ souris et clavier

	private static boolean clic(double x, double y, int bouton) {
		if (!sur(x, y)) { ecrit = false; return false; }
		appui = true;
		ecrit = false;
		if (bouton != 0 && bouton != 1) return true;
		for (int i = zones.size() - 1; i >= 0; i--) {
			Zone z = zones.get(i);
			if (z.action == null || !z.dans(x, y)) continue;
			if (bouton == 1 && z.objet != null) voir(z.objet, "sert");     // clic droit : à quoi ça sert
			else z.action.run();
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
			break;
		}
		return true;
	}

	private static boolean molette(double x, double y, double v) {
		if (!sur(x, y)) return false;
		if (fiche != null && x < fiche[0] + fiche[2]) defil = Math.clamp(defil - v * 14, 0, defilMax);
		else page = Math.clamp(page - (int) Math.signum(v), 0, pages - 1);
		return true;
	}

	private static boolean touche(AbstractContainerScreen<?> s, KeyEvent k) {
		if (ecrit) {
			switch (k.key()) {
				case GLFW.GLFW_KEY_ESCAPE, GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> ecrit = false;
				case GLFW.GLFW_KEY_BACKSPACE -> { if (!cherche.isEmpty()) chercher((k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0 ? "" : cherche.substring(0, cherche.offsetByCodePoints(cherche.length(), -1))); }
				case GLFW.GLFW_KEY_DELETE -> chercher("");
				default -> { }
			}
			return true;                                                   // tout le reste s'écrit : « e » ne ferme pas l'inventaire
		}
		boolean r = kRecette != null && kRecette.matches(k), u = kUsage != null && kUsage.matches(k);
		if (r || u) {
			String id = pointe(s);
			if (id != null) voir(id, u ? "sert" : "faire");
			return id != null;
		}
		if (k.key() == GLFW.GLFW_KEY_BACKSPACE && !pile.isEmpty() && fiche != null) { revenir(); return true; }
		return false;
	}

	private static boolean lettre(CharacterEvent c) {
		if (!ecrit) return false;
		if (c.isAllowedChatCharacter() && cherche.length() < 32) chercher(cherche + c.codepointAsString());
		return true;
	}

	private static double sourisX, sourisY;

	/** L'objet sous la souris : dans nos panneaux, ou dans l'inventaire. */
	private static @Nullable String pointe(AbstractContainerScreen<?> s) {
		for (int i = zones.size() - 1; i >= 0; i--) if (zones.get(i).objet != null && zones.get(i).dans(sourisX, sourisY)) return zones.get(i).objet;
		Slot c = ((SacAccessor) s).elyndra$case();
		return c != null && c.hasItem() ? CraftsDonnees.reconnaitre(c.getItem()) : null;
	}

	// ------------------------------------------------------------------ gestes

	private static void basculer() { ouvert = !ouvert; if (!ouvert) fermerFiche(); Reglages.ecrire("crafts", ouvert); }
	private static void fermerFiche() { choisi = ""; pile.clear(); fiche = null; }
	private static void chercher(String q) { cherche = q; page = 0; }

	private static void voir(String id, String quoi) {
		Map<String, Fiche> tout = CraftsDonnees.fiches();
		Fiche f = tout == null ? null : tout.get(id);
		if (f == null) return;
		if (!ouvert) { ouvert = true; Reglages.ecrire("crafts", true); }
		if (!choisi.isEmpty() && !choisi.equals(id)) { pile.push(choisi); while (pile.size() > 40) pile.removeLast(); }
		poserFiche(f, quoi);
	}

	private static void poserFiche(Fiche f, String quoi) {
		choisi = f.id();
		recette = 0;
		defil = 0;
		vue = quoi.equals("sert") && !f.sert().isEmpty() ? "sert" : !f.rec().isEmpty() ? "faire" : !f.ou().isEmpty() || f.sert().isEmpty() ? "trouver" : "sert";
	}

	private static void revenir() {
		if (pile.isEmpty()) return;
		Fiche f = CraftsDonnees.fiches().get(pile.pop());
		if (f != null) poserFiche(f, "faire");
	}

	// ------------------------------------------------------------------ le sac

	private static void relireSac() {
		long t = System.nanoTime();
		if (sacA != 0 && t - sacA < 200_000_000L) return;
		sacA = t;
		Minecraft mc = Minecraft.getInstance();
		Map<String, Fiche> tout = CraftsDonnees.fiches();
		if (mc.player == null || tout == null) return;
		Map<String, Integer> m = new HashMap<>();
		List<ItemStack> l = new ArrayList<>(mc.player.getInventory().getNonEquipmentItems());
		if (ecran instanceof AbstractContainerScreen<?> e) l.add(e.getMenu().getCarried());     // l'objet tenu à la souris est encore à lui
		for (ItemStack s : l) { String id = CraftsDonnees.reconnaitre(s); if (id != null) m.merge(id, s.getCount(), Integer::sum); }
		if (m.equals(sac) && !faisables.isEmpty() && versionVue == CraftsDonnees.version) return;
		sac = m;
		faisables.clear();
		for (Fiche f : tout.values()) for (Recette r : f.rec()) if (peut(r)) { faisables.add(f.id()); break; }
		versionVue = CraftsDonnees.version;
		versionSac++;
	}

	/** Pour chaque case de la recette, l'objet du sac qui convient (nul : il manque). Un même objet ne sert pas deux fois. */
	private static String[] remplir(Recette r) {
		Map<String, Integer> reste = new HashMap<>(sac);
		String[] p = new String[r.g().size()];
		for (int i = 0; i < p.length; i++) for (String x : r.g().get(i)) if (reste.getOrDefault(x, 0) >= r.q()) { p[i] = x; reste.merge(x, -r.q(), Integer::sum); break; }
		return p;
	}

	private static boolean peut(Recette r) {
		String[] p = remplir(r);
		boolean un = false;
		for (int i = 0; i < p.length; i++) { if (r.g().get(i).isEmpty()) continue; if (p[i] == null) return false; un = true; }
		return un;
	}

	private static List<Besoin> besoins(Recette r) {
		Map<List<String>, Integer> n = new LinkedHashMap<>();
		Map<List<String>, String> noms = new HashMap<>();
		for (int i = 0; i < r.g().size(); i++) {
			List<String> c = r.g().get(i);
			if (c.isEmpty()) continue;
			n.merge(c, r.q(), Integer::sum);
			if (i < r.noms().size() && !r.noms().get(i).isEmpty()) noms.put(c, r.noms().get(i));
		}
		List<Besoin> l = new ArrayList<>();
		n.forEach((c, q) -> l.add(new Besoin(c, noms.getOrDefault(c, ""), q, c.stream().mapToInt(Crafts::dansLeSac).sum())));
		return l;
	}

	private static String simple(String s) { return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("œ", "oe"), Normalizer.Form.NFD).replaceAll("\\p{M}", "").strip(); }

	private static void trier(Map<String, Fiche> tout) {
		String cle = rayon + "|" + cherche + "|" + CraftsDonnees.version + "|" + seul + (seul ? versionSac : 0);
		if (cle.equals(cleVue)) return;
		cleVue = cle;
		String q = simple(cherche);
		Map<String, Integer> rang = new HashMap<>();
		List<Fiche> l = new ArrayList<>();
		for (Fiche f : tout.values()) {
			if (f.rec().isEmpty() || !rayon.isEmpty() && !rayon.equals(RAYON.getOrDefault(f.genre(), "autres")) || seul && !faisables.contains(f.id())) continue;
			boolean nom = q.isEmpty() || simple(f.nom()).contains(q);
			if (!nom && f.rec().stream().flatMap(r -> r.g().stream()).flatMap(List::stream).noneMatch(x -> tout.containsKey(x) && simple(tout.get(x).nom()).contains(q))) continue;
			int o = ORDRE.indexOf(f.genre());
			rang.put(f.id(), (nom ? 0 : 100_000) + (o < 0 ? 50 : o) * 3000 + f.rang());   // le nom d'abord, puis ceux qui en ont besoin
			l.add(f);
		}
		l.sort(Comparator.comparingInt(f -> rang.get(f.id())));
		trouves = l;
	}

	// ------------------------------------------------------------------ écriture

	private static Font police() { return Minecraft.getInstance().font; }
	private static MutableComponent t(String s, FontDescription f) { return Component.literal(s).withStyle(x -> x.withFont(f)); }
	private static String tr(String cle, Object... a) { return Component.translatable("elyndra.crafts." + cle, a).getString(); }
	private static void ecrire(GuiGraphicsExtractor g, String s, FontDescription f, int x, int y, int c) { g.text(police(), t(s, f), x, y, c, false); }
	private static int large(String s, FontDescription f) { return police().width(t(s, f)); }

	/** Un texte coupé à la largeur, avec « … ». */
	private static String court(String s, FontDescription f, int w) {
		if (large(s, f) <= w) return s;
		int n = s.length();
		while (n > 1 && large(s.substring(0, n).strip() + "…", f) > w) n--;
		return s.substring(0, n).strip() + "…";
	}

	/** La phrase entière si elle tient, sinon sa version courte. */
	private static String tient(String cle, int w) { return large(tr(cle), Polices.PETIT) <= w ? tr(cle) : court(tr(cle + "_court"), Polices.PETIT, w); }

	private static int paragraphe(GuiGraphicsExtractor g, String s, FontDescription f, int x, int y, int w, int c, boolean centre) {
		for (FormattedCharSequence l : police().split(t(s, f), w)) { g.text(police(), l, centre ? x + (w - police().width(l)) / 2 : x, y, c, false); y += f == Polices.PETIT || f == Polices.PETITGRAS ? 8 : 10; }
		return y;
	}

	private static int teinte(Fiche f) {
		return switch (f.rarete()) { case "Peu commun" -> 0xFF8BE06A; case "Rare" -> 0xFF7FC4FF; case "Épique" -> 0xFFC89BFF; case "Légendaire" -> 0xFFFFB84D; case "Mythique" -> 0xFFFF8A9C; default -> Habillage.PAROLE; };
	}

	private static String sousTitre(Fiche f) {
		List<String> l = new ArrayList<>();
		if (!f.rarete().isEmpty()) l.add(tr("rarete." + simple(f.rarete()).replace(' ', '_')));
		if (f.niveau() > 0) l.add(tr("niveau", f.niveau()));
		if (l.isEmpty()) l.add(tr("genre." + f.genre()));
		return String.join(", ", l);
	}

	// ------------------------------------------------------------------ dessin

	private static void image(GuiGraphicsExtractor g, Fiche f, int x, int y, int c) {
		if (f.minecraft()) {
			if (c == 16) { g.fakeItem(f.objet(), x, y); return; }
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().scale(c / 16F, c / 16F);
			g.fakeItem(f.objet(), 0, 0);
			g.pose().popMatrix();
		} else if (f.it() > 0) g.blit(RenderPipelines.GUI_TEXTURED, CraftsDonnees.PLANCHE, x, y, f.ix(), f.iy(), c, c, f.it(), f.it(), CraftsDonnees.largeur, CraftsDonnees.hauteur, 0xFFFFFFFF);
	}

	/** Le nombre d'objets, écrit comme dans l'inventaire. */
	private static void combien(GuiGraphicsExtractor g, int n, int x, int y) { if (n > 1) { String s = String.valueOf(n); g.text(police(), s, x + 17 - police().width(s), y + 9, 0xFFFFFFFF, true); } }

	private static boolean dessus(int mx, int my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	private static void bulle(GuiGraphicsExtractor g, Fiche f, int mx, int my) {
		List<Component> l = new ArrayList<>();
		l.add(Component.literal(f.nom()).withColor(teinte(f)));
		l.add(Component.literal(sousTitre(f)).withColor(Habillage.DOUX));
		g.setTooltipForNextFrame(police(), l, Optional.empty(), mx, my);
	}

	private static void bouton(GuiGraphicsExtractor g, String nom, int x, int y, int w, int h, int mx, int my, Runnable r) {
		boolean d = dessus(mx, my, x, y, w, h);
		g.fill(x, y, x + w, y + h, d ? Habillage.OR : Habillage.ANCIEN);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, nom.startsWith("fermer") ? d ? 0xFF6B2136 : FOND_ROUGE : d ? 0xFF4A3286 : ACTIF);
		zones.add(new Zone(x, y, w, h, nom, r, null));
	}

	private static void croix(GuiGraphicsExtractor g, String nom, int x, int y, int mx, int my, Runnable r) {
		bouton(g, nom, x, y, 12, 12, mx, my, r);
		for (int i = 0; i < 6; i++) { g.fill(x + 3 + i, y + 3 + i, x + 4 + i, y + 4 + i, 0xFFFFC9D1); g.fill(x + 8 - i, y + 3 + i, x + 9 - i, y + 4 + i, 0xFFFFC9D1); }
	}

	/** Une petite flèche « ‹ » (sens -1) ou « › » (sens 1), centrée en x, y. */
	private static void pointe(GuiGraphicsExtractor g, int x, int y, int sens, int c) { for (int i = -3; i <= 3; i++) { int d = 3 - Math.abs(i); g.fill(x + sens * (d - 1), y + i, x + sens * (d - 1) + 2, y + i + 1, c); } }

	private static void dessiner(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, int mx, int my) {
		Map<String, Fiche> tout = CraftsDonnees.fiches();
		if (tout == null || !affiche()) return;
		Polices.regler();
		sourisX = mx; sourisY = my;
		zones.clear();
		relireSac();
		SacAccessor a = (SacAccessor) s;
		int ix = a.elyndra$x(), iy = a.elyndra$y(), il = a.elyndra$l(), ih = a.elyndra$h();
		effets(g, s, ix, iy, il, mx, my);
		int w = Math.min(LARGE_MAX, ix - MARGE * 2), h = Math.min(g.guiHeight() - 12, 262), y = Math.clamp(iy + ih / 2 - h / 2, 6, Math.max(6, g.guiHeight() - h - 6));
		w = (w - BORD * 2) / 18 * 18 + BORD * 2;                            // un nombre entier de cases
		if (!ouvert) { liste = fiche = null; languette(g, tout, ix + il + 3, iy + 8, mx, my); return; }
		liste = new int[] { ix + il + MARGE, y, w, h };
		liste(g, tout, liste[0], y, w, h, mx, my);
		Fiche f = tout.get(choisi);
		if (f == null) { fiche = null; return; }
		fiche = new int[] { ix - MARGE - w, y, w, h };
		fiche(g, tout, f, fiche[0], y, w, h, mx, my);
	}

	private static void languette(GuiGraphicsExtractor g, Map<String, Fiche> tout, int x, int y, int mx, int my) {
		String mot = tr("languette");
		int w = Math.max(24, large(mot, Polices.PETITGRAS) + 7), h = 32;
		boolean d = dessus(mx, my, x, y, w, h);
		g.fill(x + 1, y + 2, x + w + 1, y + h + 2, 0x50000000);
		g.fill(x, y, x + w, y + h, Habillage.BRUN);
		g.fill(x + 1, y + 1, x + w - 1, y + h - 1, Habillage.ANCIEN);
		g.fillGradient(x + 2, y + 2, x + w - 2, y + h - 2, d ? 0xFFFFF6D8 : 0xFFF7E6B8, d ? 0xFFE3BC72 : 0xFFC99F52);
		Fiche f = tout.get("mc-crafting_table");
		if (f != null) image(g, f, x + (w - 16) / 2, y + 4, 16);
		ecrire(g, mot, Polices.PETITGRAS, x + (w - large(mot, Polices.PETITGRAS)) / 2, y + 21, 0xFF241404);
		zones.add(new Zone(x, y, w, h, "ouvrir", Crafts::basculer, null));
	}

	private static void liste(GuiGraphicsExtractor g, Map<String, Fiche> tout, int px, int py, int w, int h, int mx, int my) {
		Habillage.cadre(g, px, py, w, h);
		int x = px + BORD, l = w - BORD * 2, y = py + 8;
		String titre = rayon.isEmpty() ? tr("titre") : tr("rayon." + rayon);
		ecrire(g, titre, Polices.SECTION, x, y - 1, Habillage.OR);
		croix(g, "fermer", x + l - 12, y, mx, my, Crafts::basculer);

		y += 17;                                                           // la recherche
		boolean ds = dessus(mx, my, x, y, l, 13);
		g.fill(x, y, x + l, y + 13, ecrit ? Habillage.OR : ds ? Habillage.FLECHE : 0xFF6D55A8);
		g.fill(x + 1, y + 1, x + l - 1, y + 12, Habillage.NUIT);
		int fin = x + l - (cherche.isEmpty() ? 4 : 13);
		String q = cherche;
		while (large(q, Polices.TEXTE) > fin - x - 6 && q.length() > 1) q = q.substring(1);
		if (cherche.isEmpty() && !ecrit) ecrire(g, tient("chercher", l - 8), Polices.PETIT, x + 4, y + 3, Habillage.DOUX);
		else ecrire(g, q, Polices.TEXTE, x + 4, y + 2, Habillage.PAROLE);
		if (ecrit && System.nanoTime() / 500_000_000L % 2 == 0) { int c = x + 5 + large(q, Polices.TEXTE); g.fill(c, y + 3, c + 1, y + 10, Habillage.OR_VIF); }
		zones.add(new Zone(x, y, l, 13, "chercher", () -> ecrit = true, null));
		if (!cherche.isEmpty()) {
			int c = dessus(mx, my, x + l - 12, y, 12, 13) ? Habillage.OR_VIF : Habillage.DOUX;
			for (int i = 0; i < 5; i++) { g.fill(x + l - 9 + i, y + 4 + i, x + l - 8 + i, y + 5 + i, c); g.fill(x + l - 5 - i, y + 4 + i, x + l - 4 - i, y + 5 + i, c); }
			zones.add(new Zone(x + l - 12, y, 12, 13, "effacer", () -> chercher(""), null));
		}

		y += 17;                                                           // les rayons
		for (int i = 0; i < RAYONS.length; i++) {
			String nom = RAYONS[i][0];
			int a = x + i * l / RAYONS.length, b = x + (i + 1) * l / RAYONS.length - 1;
			boolean la = rayon.equals(nom), d = dessus(mx, my, a, y, b - a, 19);
			g.fill(a, y, b, y + 19, la || d ? Habillage.OR : Habillage.TRAIT);
			g.fill(a + 1, y + 1, b - 1, y + 18, la ? CHOISI : Habillage.NUIT);
			Fiche f = tout.get(RAYONS[i][1]);
			if (f != null) image(g, f, a + (b - a - 16) / 2, y + 2, Math.min(16, b - a));
			if (d) g.setTooltipForNextFrame(police(), Component.literal(nom.isEmpty() ? tr("tout") : tr("rayon." + nom)), mx, my);
			zones.add(new Zone(a, y, b - a, 19, "rayon:" + nom, () -> { rayon = nom; page = 0; }, null));
		}

		y += 23;                                                           // « seulement ce que je peux faire »
		boolean dc = dessus(mx, my, x, y - 1, l, 10);
		g.fill(x, y, x + 8, y + 8, VERT);
		g.fill(x + 1, y + 1, x + 7, y + 7, Habillage.NUIT);
		if (seul) g.fill(x + 2, y + 2, x + 6, y + 6, VERT);
		ecrire(g, tient("seulement", l - 12), Polices.PETIT, x + 12, y, dc ? Habillage.OR_VIF : Habillage.PAROLE);
		zones.add(new Zone(x, y - 1, l, 10, "seulement", () -> { seul = !seul; page = 0; }, null));

		y += 13;                                                           // les objets
		trier(tout);
		int bas = py + h - BORD - 23, col = l / 18, lig = Math.max(1, (bas - y) / 18), par = col * lig;
		pages = Math.max(1, (trouves.size() + par - 1) / par);
		page = Math.clamp(page, 0, pages - 1);
		for (int i = 0; i < par && page * par + i < trouves.size(); i++) {
			Fiche f = trouves.get(page * par + i);
			int cx = x + i % col * 18, cy = y + i / col * 18;
			boolean d = dessus(mx, my, cx, cy, 18, 18), la = f.id().equals(choisi);
			Habillage.casier(g, cx, cy, 18, d || la ? Habillage.OR : Habillage.TRAIT, la || d ? CHOISI : Habillage.CASE);
			image(g, f, cx + 1, cy + 1, 16);
			if (faisables.contains(f.id())) { g.fill(cx + 12, cy + 1, cx + 17, cy + 6, Habillage.NUIT); g.fill(cx + 13, cy + 2, cx + 16, cy + 5, VERT); }
			if (d) bulle(g, f, mx, my);
			zones.add(new Zone(cx, cy, 18, 18, "objet:" + f.id(), () -> voir(f.id(), "faire"), f.id()));
		}
		if (trouves.isEmpty()) paragraphe(g, seul && cherche.isEmpty() ? tr("rien_a_faire") : tr("rien"), Polices.PETIT, x + 2, y + 14, l - 4, Habillage.LILAS, true);

		y = bas + 2;                                                       // les pages
		bouton(g, "avant", x, y, 16, 12, mx, my, () -> page = page == 0 ? pages - 1 : page - 1);
		pointe(g, x + 8, y + 6, -1, Habillage.OR);
		bouton(g, "apres", x + l - 16, y, 16, 12, mx, my, () -> page = page + 1 >= pages ? 0 : page + 1);
		pointe(g, x + l - 8, y + 6, 1, Habillage.OR);
		String n = tr("page", page + 1, pages);
		ecrire(g, n, Polices.PETIT, x + (l - large(n, Polices.PETIT)) / 2, y + 2, Habillage.PAROLE);
		if (kRecette != null && !kRecette.isUnbound()) {
			String aide = court(tr("aide", kRecette.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT)), Polices.PETIT, l);
			ecrire(g, aide, Polices.PETIT, x + (l - large(aide, Polices.PETIT)) / 2, y + 14, Habillage.DOUX);
		}
	}

	private static void fiche(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, int px, int py, int w, int h, int mx, int my) {
		Habillage.cadre(g, px, py, w, h);
		int x = px + BORD, l = w - BORD * 2, y = py + 8;
		Habillage.casier(g, x, y, 22, Habillage.ANCIEN, Habillage.NUIT);
		image(g, f, x + 3, y + 3, 16);
		croix(g, "fermer-fiche", x + l - 12, y, mx, my, Crafts::fermerFiche);
		int droite = 14;
		if (!pile.isEmpty()) {
			bouton(g, "retour", x + l - 26, y, 12, 12, mx, my, Crafts::revenir);
			pointe(g, x + l - 20, y + 6, -1, Habillage.OR);
			if (dessus(mx, my, x + l - 26, y, 12, 12)) g.setTooltipForNextFrame(police(), Component.literal(tr("retour")), mx, my);
			droite = 28;
		}
		// le nom sur deux lignes au plus : la première s'arrête aux boutons
		List<FormattedCharSequence> nom = police().split(t(f.nom(), Polices.RUBRIQUE), l - 27 - droite);
		if (nom.size() > 2) nom = police().split(t(f.nom(), Polices.GRAS), l - 27 - droite);
		int ty = y;
		for (int i = 0; i < Math.min(3, nom.size()); i++) { g.text(police(), nom.get(i), x + 26, ty, Habillage.OR, false); ty += 10; }
		ecrire(g, court(sousTitre(f), Polices.PETIT, l - 26), Polices.PETIT, x + 26, ty + 1, f.rarete().isEmpty() ? Habillage.LILAS : teinte(f));
		y = Math.max(y + 26, ty + 12);

		// les onglets qui ont quelque chose à dire
		List<String> o = new ArrayList<>();
		if (!f.rec().isEmpty()) o.add("faire");
		if (!f.ou().isEmpty() || f.rec().isEmpty()) o.add("trouver");
		if (!f.sert().isEmpty()) o.add("sert");
		if (!o.contains(vue)) vue = o.get(0);
		int ox = x;
		for (String k : o) {
			String mot = tr("onglet." + k);
			int ow = large(mot, Polices.PETITGRAS);
			boolean la = vue.equals(k), d = dessus(mx, my, ox - 2, y - 2, ow + 5, 13);
			ecrire(g, mot, Polices.PETITGRAS, ox, y, la ? Habillage.OR : d ? Habillage.OR_VIF : Habillage.LILAS);
			if (la) g.fill(ox, y + 10, ox + ow, y + 11, Habillage.OR);
			zones.add(new Zone(ox - 2, y - 2, ow + 5, 13, "onglet:" + k, () -> { vue = k; defil = 0; }, null));
			ox += ow + 8;
		}
		g.fill(x, y + 11, x + l, y + 12, Habillage.ANCIEN);
		y += 14;

		int haut = y, bas = py + h - BORD, avant = zones.size();
		g.enableScissor(x - 1, haut, x + l + 1, bas);
		defil = Math.clamp(defil, 0, defilMax);
		int debut = y + 3 - (int) Math.round(defil), my2 = my >= haut && my < bas ? my : -999;   // la souris hors du cadre ne survole rien
		int fin = switch (vue) { case "faire" -> faire(g, tout, f, x, debut, l, mx, my2); case "sert" -> sert(g, tout, f, x, debut, l, mx, my2); default -> trouver(g, f, x, debut, l); };
		g.disableScissor();
		defilMax = Math.max(0, fin + 2 - debut - (bas - haut - 3));
		for (int i = zones.size() - 1; i >= avant; i--) { Zone z = zones.get(i); if (z.y < haut - 2 || z.y + z.h > bas + 2) zones.remove(i); }   // rien de cliquable hors du cadre
		if (defilMax > 0) {
			int t = bas - haut, p = Math.max(10, (int) (t * t / (t + defilMax))), b = haut + (int) ((t - p) * (defil / defilMax));
			g.fill(px + w - 6, haut, px + w - 4, bas, Habillage.NUIT);
			g.fill(px + w - 6, b, px + w - 4, b + p, Habillage.ANCIEN);
		}
	}

	/** L'objet montré pour un choix : celui du sac s'il y en a un, sinon chacun son tour. */
	private static String montre(List<String> choix, @Nullable String mien) {
		return mien != null ? mien : choix.get((int) (System.nanoTime() / 1_100_000_000L % choix.size()));
	}

	private static String nom(Map<String, Fiche> tout, String id) { Fiche f = tout.get(id); return id.equals("?") ? tr("secret") : f == null ? id : f.nom(); }

	private static void ingredient(GuiGraphicsExtractor g, Map<String, Fiche> tout, List<String> choix, @Nullable String mien, int q, int x, int y, int mx, int my) {
		boolean d = dessus(mx, my, x, y, 18, 18);
		Habillage.casier(g, x, y, 18, choix.isEmpty() ? 0xFF33264F : d ? Habillage.OR : mien != null ? VERT : ROUGE, d && !choix.isEmpty() ? CHOISI : Habillage.CASE);
		if (choix.isEmpty()) return;
		String id = montre(choix, mien);
		Fiche f = tout.get(id);
		if (f == null) { ecrire(g, "?", Polices.SECTION, x + 6, y + 2, Habillage.OR); if (d) g.setTooltipForNextFrame(police(), Component.literal(tr("secret")), mx, my); return; }
		image(g, f, x + 1, y + 1, 16);
		if (mien == null) g.fill(x + 1, y + 1, x + 17, y + 17, 0x800B0716);
		combien(g, q, x, y);
		if (d) bulle(g, f, mx, my);
		zones.add(new Zone(x, y, 18, 18, "ingredient:" + id, () -> voir(id, "faire"), id));
	}

	/** La recette tient-elle dans les quatre cases de l'inventaire ? */
	private static boolean petite(Recette r) {
		if (r.t().equals("vrac")) return r.g().size() <= 4;
		int a = 3, b = -1, c = 3, d = -1;
		for (int i = 0; i < r.g().size(); i++) if (!r.g().get(i).isEmpty()) { a = Math.min(a, i % 3); b = Math.max(b, i % 3); c = Math.min(c, i / 3); d = Math.max(d, i / 3); }
		return b - a < 2 && d - c < 2;
	}

	private static int faire(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, int x, int y, int l, int mx, int my) {
		recette = Math.clamp(recette, 0, f.rec().size() - 1);
		Recette r = f.rec().get(recette);
		if (f.rec().size() > 1) {
			int n = f.rec().size();
			bouton(g, "recette-avant", x, y, 14, 11, mx, my, () -> recette = (recette + n - 1) % n);
			pointe(g, x + 7, y + 5, -1, Habillage.OR);
			bouton(g, "recette-apres", x + l - 14, y, 14, 11, mx, my, () -> recette = (recette + 1) % n);
			pointe(g, x + l - 7, y + 5, 1, Habillage.OR);
			String s = tr("recette", recette + 1, n);
			ecrire(g, s, Polices.PETIT, x + (l - large(s, Polices.PETIT)) / 2, y + 2, Habillage.PAROLE);
			y += 15;
		}
		String[] p = remplir(r);
		boolean table = r.t().equals("etabli") || r.t().equals("vrac");
		int nb = table ? 9 : r.g().size(), col = table ? 3 : nb <= 3 ? nb : nb == 4 ? 2 : 3, lig = (nb + col - 1) / col, gw = col * 18, gh = lig * 18, cr = l < 97 ? 18 : 26, serre = Math.clamp((l - gw - 13 - cr) / 2, 2, 8);
		int hh = Math.max(gh, cr), gx = x + (l - gw - 13 - cr - serre * 2) / 2;
		for (int i = 0; i < nb; i++) ingredient(g, tout, i < r.g().size() ? r.g().get(i) : List.of(), i < p.length ? p[i] : null, r.q(), gx + i % col * 18, y + (hh - gh) / 2 + i / col * 18, mx, my);
		Habillage.fleche(g, gx + gw + serre, y + hh / 2 - 5, Habillage.OR);
		int rx = gx + gw + serre * 2 + 13, ry = y + (hh - cr) / 2, ri = (cr - 16) / 2;
		Habillage.casier(g, rx, ry, cr, Habillage.OR, Habillage.NUIT);
		image(g, f, rx + ri, ry + ri, 16);
		if (r.n() > 1) combien(g, r.n(), rx + cr - 20 + (cr == 18 ? 2 : 0), ry + cr - 19 + (cr == 18 ? 1 : 0));
		y += hh + 4;

		String outil = nom(tout, r.m()), ou = switch (r.t()) {
			case "etabli" -> petite(r) ? tr("ou.sac") : tr("ou.etabli");
			case "vrac" -> tr(petite(r) ? "ou.vrac_sac" : "ou.vrac");
			case "four" -> tr("ou.four");
			case "machine" -> tr("ou.machine", outil, r.s());
			case "ciseau" -> tr("ou.ciseau", outil);
			default -> tr("ou.fourneau", outil, r.s(), r.s() + r.f());
		};
		int avant = y;
		y = paragraphe(g, r.n() > 1 ? ou + tr("a_la_fois", r.n()) : ou, Polices.PETIT, x, y, l, Habillage.LILAS, true) + 2;
		if (tout.containsKey(r.m())) { if (dessus(mx, my, x, avant, l, y - avant - 2)) bulle(g, tout.get(r.m()), mx, my); zones.add(new Zone(x, avant, l, y - avant - 2, "outil", () -> voir(r.m(), "faire"), r.m())); }
		g.fill(x, y, x + l, y + 1, Habillage.TRAIT);
		y += 3;

		boolean manque = false;
		for (Besoin b : besoins(r)) {
			String id = montre(b.choix, b.choix.stream().filter(sac::containsKey).findFirst().orElse(null));
			boolean ok = b.ai >= b.faut;
			manque |= !ok;
			Fiche i = tout.get(id);
			boolean d = i != null && dessus(mx, my, x, y, l, 18);
			if (d) g.fill(x, y, x + l, y + 18, 0x30F0D79A);
			if (i != null) image(g, i, x + 1, y + 1, 16); else ecrire(g, "?", Polices.SECTION, x + 6, y + 2, Habillage.OR);
			String mot = b.faut + " × " + (b.nom.isEmpty() ? nom(tout, id) : b.nom);
			if (i == null && !ok) paragraphe(g, mot, Polices.PETIT, x + 21, y + 1, l - 21, Habillage.PAROLE, false);     // l'ingrédient secret : sa phrase en entier
			else ecrire(g, court(mot, Polices.PETIT, l - 21), Polices.PETIT, x + 21, y + 1, Habillage.PAROLE);
			if (i != null || ok) ecrire(g, ok ? tr("as", b.ai) : tr("manque", b.faut - b.ai), Polices.PETITGRAS, x + 21, y + 9, ok ? VERT_CLAIR : ROSE);
			if (d) bulle(g, i, mx, my);
			if (i != null) zones.add(new Zone(x, y, l, 18, "besoin:" + id, () -> voir(id, "faire"), id));
			y += 19;
		}
		String bilan = manque ? tr("bilan_manque") : tr("bilan_bon");
		int lignes = police().split(t(bilan, Polices.PETIT), l - 8).size();
		g.fill(x, y + 1, x + l, y + lignes * 8 + 6, manque ? FOND_ROUGE : FOND_VERT);
		y = paragraphe(g, bilan, Polices.PETIT, x + 4, y + 3, l - 8, manque ? 0xFFFFC9D1 : 0xFFC9F5B6, false) + 6;
		return description(g, f, x, y, l);
	}

	private static int description(GuiGraphicsExtractor g, Fiche f, int x, int y, int l) {
		for (String s : f.plus()) y = paragraphe(g, s, Polices.PETIT, x, y, l, Habillage.PAROLE, false);
		if (f.minecraft() && vue.equals("faire")) y = paragraphe(g, tr("aussi"), Polices.PETIT, x, y, l, Habillage.DOUX, false);
		return f.texte().isEmpty() ? y : paragraphe(g, f.texte(), Polices.PETIT, x, y, l, Habillage.DOUX, false);
	}

	private static int trouver(GuiGraphicsExtractor g, Fiche f, int x, int y, int l) {
		List<Lieu> lieux = !f.ou().isEmpty() ? f.ou() : List.of(f.minecraft() ? new Lieu(tr("minecraft"), tr("minecraft_mot")) : new Lieu(tr("inconnu"), ""));
		for (Lieu k : lieux) {
			y = paragraphe(g, k.nom(), Polices.GRAS, x, y, l, Habillage.PAROLE, false);
			if (!k.mot().isEmpty()) y = paragraphe(g, k.mot(), Polices.PETIT, x, y, l, Habillage.LILAS, false);
			g.fill(x, y + 2, x + l, y + 3, Habillage.TRAIT);
			y += 6;
		}
		return description(g, f, x, y, l);
	}

	private static int sert(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, int x, int y, int l, int mx, int my) {
		y = paragraphe(g, tr("sert"), Polices.PETIT, x, y, l, Habillage.LILAS, false) + 2;
		int col = l / 18, i = 0;
		for (String id : f.sert()) {
			Fiche k = tout.get(id);
			if (k == null) continue;
			int cx = x + i % col * 18, cy = y + i / col * 18;
			boolean d = dessus(mx, my, cx, cy, 18, 18);
			Habillage.casier(g, cx, cy, 18, d ? Habillage.OR : Habillage.TRAIT, d ? CHOISI : Habillage.CASE);
			image(g, k, cx + 1, cy + 1, 16);
			if (faisables.contains(id)) { g.fill(cx + 12, cy + 1, cx + 17, cy + 6, Habillage.NUIT); g.fill(cx + 13, cy + 2, cx + 16, cy + 5, VERT); }
			if (d) bulle(g, k, mx, my);
			zones.add(new Zone(cx, cy, 18, 18, "sert:" + id, () -> voir(id, "faire"), id));
			i++;
		}
		return y + (i + col - 1) / col * 18 + 4;
	}

	/** Les effets de potion : une rangée au-dessus de l'inventaire (leur place à droite est prise). */
	private static void effets(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, int ix, int iy, int il, int mx, int my) {
		Minecraft mc = Minecraft.getInstance();
		if (!(s instanceof InventoryScreen) || mc.player == null || mc.level == null || mc.player.getActiveEffects().isEmpty()) return;
		List<MobEffectInstance> l = mc.player.getActiveEffects().stream().sorted(Comparator.reverseOrder()).toList();
		boolean temps = iy >= 36;
		int max = il / 24, n = Math.min(max, l.size()), x = ix + (il - n * 24 + 2) / 2, y = iy - (temps ? 33 : 24);
		if (y < 0) return;
		for (int i = 0; i < n; i++, x += 24) {
			MobEffectInstance e = l.get(i);
			Habillage.casier(g, x, y, 22, Habillage.ANCIEN, 0xFF1C1335);
			g.blitSprite(RenderPipelines.GUI_TEXTURED, Hud.getMobEffectSprite(e.getEffect()), x + 2, y + 2, 18, 18);
			String duree = MobEffectUtil.formatDuration(e, 1F, mc.level.tickRateManager().tickrate()).getString();
			if (temps) ecrire(g, duree, Polices.PETITGRAS, x + (22 - large(duree, Polices.PETITGRAS)) / 2, y + 23, Habillage.PAROLE);
			if (!dessus(mx, my, x, y, 22, 22)) continue;
			MutableComponent nom = e.getEffect().value().getDisplayName().copy();
			if (e.getAmplifier() > 0 && e.getAmplifier() < 10) nom.append(" ").append(Component.translatable("enchantment.level." + (e.getAmplifier() + 1)));
			g.setTooltipForNextFrame(police(), List.of(nom, Component.literal(duree).withColor(Habillage.DOUX)), Optional.empty(), mx, my);
		}
	}
}
