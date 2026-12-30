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
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Tous les crafts à gauche de l'inventaire et de l'établi, dans une seule fenêtre : les recettes rangées par groupe, et le détail de celle qu'on choisit.
 * Sur un petit écran, la liste ou le détail, chacun son tour. Fermée, il reste un onglet accroché à l'inventaire, qui revient au milieu.
 * Il lit le sac du joueur et ne bouge aucun objet lui-même. Un seul bouton demande quelque chose au serveur : ranger les ingrédients dans la grille ouverte
 * (Serveur.placer). L'objet n'est jamais fabriqué à la place du joueur, il le prend comme d'habitude.
 * Une touche sur un objet pointé (R : sa recette, U : à quoi il sert) ouvre sa fiche, comme dans NEI.
 */
public final class Crafts {
	/** Une zone qui se clique, posée au moment où elle est dessinée. */
	private record Zone(int x, int y, int w, int h, String nom, @Nullable Runnable action, @Nullable String objet) {
		boolean dans(double a, double b) { return a >= x && a < x + w && b >= y && b < y + h; }
	}
	private record Besoin(List<String> choix, String nom, int faut, int ai) {}

	private static final int PLACE_MIN = 112, DEUX = 224, LARGE_MAX = 320, SEUL_MAX = 156, HAUT_MAX = 250, ECART = 8, BORD = 4;
	private static final int VERT = 0xFF8EE07A, FOND_VERT = 0xFF4F8F48, ROSE = 0xFFFFB3BF, ROUGE = 0xFFC9455C;
	/** Les bleus de la fenêtre : bandeau, bouton ou ligne choisie, groupe. Du haut vers le bas. */
	private static final int BANDE1 = 0xFF1F5FA6, BANDE2 = 0xFF0C2846, VIF1 = 0xFF3F8FE0, VIF2 = 0xFF1A57A3, GRP1 = 0xFF3F6283, GRP2 = 0xFF233C55;
	/** Les gris des recettes de base, pour ne pas les prendre pour celles d'Elyndra. */
	private static final int GRIS1 = 0xFF777D85, GRIS2 = 0xFF45494F, PIERRE1 = 0xFFA3A9B1, PIERRE2 = 0xFF5F656D, LIEN = 0xFF8FC4FF;
	private static final Identifier EMBLEME = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "crafts/embleme");
	private static final String[][] RAYONS = { { "combat", "epee_bleue" }, { "cuisine", "plat_soupe_carotte" }, { "blocs", "briques_givrees" }, { "autres", "marteau_fer" }, { "essentiels", "mc-crafting_table" } };
	private static final Map<String, String> RAYON = Map.of("equipement", "combat", "cuisine", "cuisine", "blocs", "blocs", "taille", "blocs");
	private static final List<String> ORDRE = List.of("equipement", "outils", "cuisine", "nature", "mine", "butins", "deco", "blocs", "jeu", "taille");

	private static @Nullable KeyMapping kRecette, kUsage;
	private static @Nullable Screen ecran;
	private static boolean lu, ouvert = true;

	// ce que le joueur regarde (gardé quand il referme son inventaire)
	private static String rayon = "combat", cherche = "", choisi = "";
	private static boolean seul, ecrit, enFiche;                         // enFiche : sur un petit écran, on lit le détail
	private static int recette;
	private static final Set<String> plies = new HashSet<>();
	private static String viser = "";                                    // la ligne à faire venir à l'écran
	private static boolean versSert;                                     // aller à « Sert à fabriquer »
	private static double defil, defilMax, defilListe, defilListeMax;
	private static final Deque<String> pile = new ArrayDeque<>();

	private static final List<Zone> zones = new ArrayList<>();
	private static int @Nullable [] fenetre;                              // x, y, largeur, hauteur (nul : fermée)
	private static int separation;                                      // où finit la liste et commence le détail
	private static int combien = 1;                                     // combien de fois faire la recette, pour le bouton
	/** Une barre de défilement : où elle est, jusqu'où elle va, la taille de sa poignée. */
	private record Rail(int x, int haut, int bas, int poignee, double max) {}
	private static @Nullable Rail railListe, railFiche;
	private static int tire;                                            // la barre tenue : 1 la liste, 2 le détail
	private static double prise;                                        // où la poignée est tenue
	private static boolean appui;                                       // le clic en cours a commencé sur nous

	// le sac, relu quelques fois par seconde
	private static Map<String, Integer> sac = Map.of();
	private static final Map<String, Integer> faisables = new HashMap<>();   // combien on peut en faire
	private static long sacA;
	private static int versionSac, versionVue = -1;
	private static List<Fiche> trouves = List.of();
	/** Un groupe de la liste. part : 0 Elyndra, 1 recettes de base. */
	private record Groupe(int part, String nom, List<Fiche> fiches) { String cle() { return part + nom; } }
	private static List<Groupe> groupes = List.of();
	private static Map<String, String> simples = Map.of();              // les noms sans accents, pour chercher vite
	private static int simplesVersion = -1;
	private static String depli = "";                                   // le matériau dont on a ouvert la liste
	private static String cleVue = "";

	private Crafts() {}

	static void touches(KeyMapping recette, KeyMapping usage) { kRecette = recette; kUsage = usage; }

	static void preparer() { ScreenEvents.AFTER_INIT.register((mc, e, l, h) -> ouvrir(mc, e)); }

	/** Y a-t-il assez de place à côté de l'inventaire, et des fiches à montrer ? Sinon tout reste comme dans Minecraft. */
	public static boolean possible(int largeurEcran) { return CraftsDonnees.fiches() != null && place(largeurEcran) >= PLACE_MIN; }
	private static int place(int largeurEcran) { return largeurEcran - 176 - ECART - 16; }      // 10 à gauche (l'emblème dépasse), 6 à droite
	private static int largeur(int largeurEcran) { int p = place(largeurEcran); return Math.min(p, p >= DEUX ? LARGE_MAX : SEUL_MAX); }
	/** L'inventaire laisse la place à la fenêtre ouverte, et revient au milieu quand elle est fermée. */
	private static void placer() {
		if (!(ecran instanceof AbstractContainerScreen<?> s)) return;
		int w = largeur(ecran.width);
		((SacAccessor) s).elyndra$poserX(ouvert ? Math.max(10, (ecran.width - w - ECART - 176) / 2) + w + ECART : (ecran.width - 176) / 2);
	}
	public static boolean affiche() { return ecran != null && Minecraft.getInstance().gui.screen() == ecran; }
	public static boolean ouverts() { return ouvert; }
	public static String choisi() { return choisi; }
	public static boolean ecrit() { return ecrit; }
	public static String cherche() { return cherche; }
	public static double[] defilement() { return new double[] { defilListe, defilListeMax, defil, defilMax }; }
	public static int combien() { return combien; }
	/** Le sac, le niveau ou le serveur a changé : tout est relu à la prochaine image. */
	static void relire() { sacA = 0; versionVue = -1; }
	/** Poignée d'une barre (1 la liste, 2 le détail), pour les essais. */
	public static int @Nullable [] poignee(int k) {
		Rail b = k == 1 ? railListe : railFiche;
		return b == null ? null : new int[] { b.x + 1, (int) (b.haut + (b.bas - b.haut - b.poignee) * ((k == 1 ? defilListe : defil) / b.max)) + b.poignee / 2 };
	}
	public static int trouves() { return trouves.size(); }
	public static boolean faisable(String id) { return faisables.containsKey(id); }
	public static int dansLeSac(String id) { return sac.getOrDefault(id, 0); }
	/** Milieu d'une zone, pour les essais (nul si elle n'est pas à l'écran). */
	public static int @Nullable [] zone(String nom) {
		for (Zone z : zones) if (z.nom.equals(nom)) return new int[] { z.x + z.w / 2, z.y + z.h / 2 };
		return null;
	}

	/** Ce point est-il sur l'un de nos panneaux ? */
	public static boolean sur(double x, double y) {
		if (!affiche()) return false;
		int[] p = fenetre;
		if (p != null && x >= p[0] - 2 && x < p[0] + p[2] + 2 && y >= p[1] - 2 && y < p[1] + p[3] + 2) return true;
		for (Zone z : zones) if (z.dans(x, y)) return true;
		return false;
	}

	private static void ouvrir(Minecraft mc, Screen e) {
		if (!(e instanceof InventoryScreen) && !(e instanceof CraftingScreen)) { if (ecran != null) { ecran = null; zones.clear(); fenetre = null; } return; }
		if (!possible(e.width)) { ecran = null; return; }
		if (!lu) { lu = true; ouvert = Reglages.oui("crafts", true); }
		ecran = e;
		ecrit = appui = false;
		tire = 0;
		relire();
		zones.clear();
		fenetre = null;
		placer();
		Screens.getWidgets(e).removeIf(w -> w instanceof ImageButton);     // le livre de recettes de Minecraft : le nôtre prend sa place
		AbstractContainerScreen<?> s = (AbstractContainerScreen<?>) e;
		ScreenEvents.afterBackground(e).register((x, g, mx, my, dt) -> dessiner(g, s, mx, my));
		ScreenMouseEvents.allowMouseClick(e).register((x, c) -> !clic(c.x(), c.y(), c.button()));
		ScreenMouseEvents.allowMouseRelease(e).register((x, c) -> { boolean a = appui; appui = false; tire = 0; return !a; });
		ScreenMouseEvents.allowMouseDrag(e).register((x, c, dx, dy) -> !appui);
		ScreenMouseEvents.allowMouseScroll(e).register((x, a, b, h, v) -> !molette(a, b, v));
		ScreenKeyboardEvents.allowKeyPress(e).register((x, k) -> !touche(s, k));
		ScreenKeyboardEvents.allowCharType(e).register((x, k) -> !lettre(k));
		ScreenEvents.remove(e).register(x -> { ecrit = appui = false; tire = 0; });
	}

	// ------------------------------------------------------------------ souris et clavier

	private static boolean clic(double x, double y, int bouton) {
		if (!sur(x, y)) { ecrit = false; return false; }
		appui = true;
		ecrit = false;
		if (bouton != 0 && bouton != 1) return true;
		if (bouton == 0 && (attraper(1, railListe, x, y) || attraper(2, railFiche, x, y))) return true;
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

	/** Un clic sur une barre : la poignée se prend où on la touche ; à côté, elle vient sous la souris. */
	private static boolean attraper(int k, @Nullable Rail b, double x, double y) {
		if (b == null || x < b.x - 2 || x >= b.x + 6 || y < b.haut || y >= b.bas) return false;
		double p = b.haut + (b.bas - b.haut - b.poignee) * ((k == 1 ? defilListe : defil) / b.max);
		prise = y >= p && y < p + b.poignee ? y - p : b.poignee / 2.0;
		tire = k;
		tirer(y);
		return true;
	}

	private static void tirer(double y) {
		Rail b = tire == 1 ? railListe : tire == 2 ? railFiche : null;
		if (b == null) return;
		double d = Math.clamp((y - prise - b.haut) / Math.max(1, b.bas - b.haut - b.poignee), 0, 1) * b.max;
		if (tire == 1) defilListe = d; else defil = d;
	}

	private static boolean molette(double x, double y, double v) {
		if (!sur(x, y)) return false;
		for (Zone z : zones) if (z.nom.equals("combien") && z.dans(x, y)) { combien += v > 0 ? 1 : -1; return true; }
		if (x >= separation) defil = Math.clamp(defil - v * 14, 0, defilMax);
		else defilListe = Math.clamp(defilListe - v * 28, 0, defilListeMax);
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
		if (k.key() == GLFW.GLFW_KEY_BACKSPACE && !pile.isEmpty() && fenetre != null) { revenir(); return true; }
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

	private static void basculer() { ouvert = !ouvert; Reglages.ecrire("crafts", ouvert); placer(); }
	private static void chercher(String q) { cherche = q; defilListe = 0; }

	private static void voir(String id, String quoi) {
		Map<String, Fiche> tout = CraftsDonnees.fiches();
		Fiche f = tout == null ? null : tout.get(id);
		if (f == null) return;
		if (!ouvert) basculer();
		if (!choisi.isEmpty() && !choisi.equals(id)) { pile.push(choisi); while (pile.size() > 40) pile.removeLast(); }
		poserFiche(f, quoi);
	}

	private static void poserFiche(Fiche f, String quoi) {
		choisi = f.id();
		combien = 1;
		depli = "";
		recette = 0;
		defil = 0;
		enFiche = true;
		versSert = quoi.equals("sert") && !f.sert().isEmpty();
		if (f.rec().isEmpty()) return;
		int part = f.perso() && !(rayon.equals("essentiels") && f.essentiel()) ? 0 : 1;
		if (part == 1) recette = f.rec().size() - f.base().recettes();      // depuis les Essentiels : la recette ordinaire, pas la nôtre
		if (cherche.isEmpty()) rayon = part == 0 ? rayon(f) : "essentiels";   // la liste suit : l'objet y est allumé
		plies.remove(part + (part == 0 ? groupe(f) : f.base().groupe()));
		viser = cle(f);
	}

	private static String rayon(Fiche f) { return RAYON.getOrDefault(f.genre(), "autres"); }
	private static String groupe(Fiche f) { return f.groupe().isEmpty() ? tr("genre." + f.genre()) : f.groupe(); }

	/** Ce qui fait une ligne : l'objet, ou toute sa famille. */
	private static String cle(Fiche f) { return f.famille().isEmpty() ? f.id() : f.famille(); }
	/** Combien on peut en faire : pour une famille, le mieux de ses membres. */
	private static int faisable(Fiche f) {
		CraftsDonnees.Famille a = CraftsDonnees.famille(f);
		return a == null ? faisables.getOrDefault(f.id(), 0) : a.membres().stream().mapToInt(x -> faisables.getOrDefault(x.id(), 0)).max().orElse(0);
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
		for (int i = 0; i < cote(); i++) l.add(((AbstractContainerScreen<?>) ecran).getMenu().getSlot(1 + i).getItem());       // et ce qu'il a posé dans la grille aussi
		for (ItemStack s : l) { String id = CraftsDonnees.reconnaitre(s); if (id != null) m.merge(id, s.getCount(), Integer::sum); }
		if (m.equals(sac) && !faisables.isEmpty() && versionVue == CraftsDonnees.version) return;
		sac = m;
		faisables.clear();
		for (Fiche f : tout.values()) if (!tropHaut(f)) for (Recette r : f.rec()) { int k = fois(r) * r.n(); if (k > 0) faisables.merge(f.id(), k, Math::max); }
		versionVue = CraftsDonnees.version;
		versionSac++;
	}

	/** Le serveur refuse de fabriquer ce qui est au-dessus du niveau du joueur : la fenêtre l'annonce. */
	private static boolean tropHaut(Fiche f) { return Serveur.niveau() >= 0 && f.niveau() > Serveur.niveau(); }

	// ------------------------------------------------------------------ poser les ingrédients dans la grille

	/** Combien de cases a la grille ouverte : 9 à l'établi, 4 dans l'inventaire. */
	private static int cote() { return ecran instanceof CraftingScreen ? 9 : ecran instanceof InventoryScreen ? 4 : 0; }

	/** Des objets exactement pareils, où qu'ils soient dans le sac ou la grille. */
	private static final class Tas {
		final ItemStack modele; final String id; final int ou; int n;
		Tas(ItemStack modele, String id, int ou) { this.modele = modele; this.id = id; this.ou = ou; }
	}

	private static List<Tas> tas() {
		List<Tas> l = new ArrayList<>();
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || !(ecran instanceof AbstractContainerScreen<?> e)) return l;
		Inventory inv = mc.player.getInventory();
		AbstractContainerMenu menu = e.getMenu();
		for (int i = 0; i < 36 + cote(); i++) {
			ItemStack s = i < 36 ? inv.getItem(i) : menu.getSlot(1 + i - 36).getItem();
			if (s.isEmpty()) continue;
			Tas t = null;
			for (Tas x : l) if (ItemStack.isSameItemSameComponents(x.modele, s)) { t = x; break; }
			if (t == null) {
				String id = CraftsDonnees.reconnaitre(s);
				if (id == null) continue;
				l.add(t = new Tas(s, id, i < 36 ? i : Serveur.GRILLE + i - 36));
			}
			t.n += s.getCount();
		}
		return l;
	}

	/** Où prendre chaque ingrédient pour faire n fois la recette dans la grille ouverte, ou nul si ce n'est pas possible. */
	private static byte @Nullable [] cases(Recette r, int n, List<Tas> tas) {
		int cote = cote();
		boolean vrac = r.t().equals("vrac");
		if (cote == 0 || r.q() != 1 || !vrac && !r.t().equals("etabli") || cote == 4 && !petite(r)) return null;
		int gauche = 3, haut = 3;                                          // dans l'inventaire, la recette vient dans le coin
		for (int i = 0; i < r.g().size(); i++) if (!r.g().get(i).isEmpty()) { gauche = Math.min(gauche, i % 3); haut = Math.min(haut, i / 3); }
		byte[] m = new byte[cote];
		java.util.Arrays.fill(m, (byte) Serveur.RIEN);
		Map<Tas, Integer> pris = new HashMap<>();
		for (int i = 0; i < r.g().size(); i++) {
			List<String> choix = r.g().get(i);
			if (choix.isEmpty()) continue;
			Tas bon = null;
			for (String x : choix) { for (Tas t : tas) if (t.id.equals(x) && t.n - pris.getOrDefault(t, 0) >= n && t.modele.getMaxStackSize() >= n) { bon = t; break; } if (bon != null) break; }
			if (bon == null) return null;
			pris.merge(bon, n, Integer::sum);
			m[cote == 9 || vrac ? i : (i / 3 - haut) * 2 + i % 3 - gauche] = (byte) bon.ou;
		}
		return pris.isEmpty() ? null : m;
	}

	private static String maxCle = "";
	private static int maxVu;

	/** Combien de fois la recette tient dans la grille avec ce qu'il a (0 : pas ici, ou pas de quoi). */
	private static int maxGrille(Fiche f, Recette r) {
		String cle = f.id() + "|" + recette + "|" + versionSac + "|" + cote() + "|" + sacA;
		if (cle.equals(maxCle)) return maxVu;
		maxCle = cle;
		maxVu = 0;
		List<Tas> tas = tas();
		for (int n = 64; n > 0 && maxVu == 0; n--) if (cases(r, n, tas) != null) maxVu = n;
		return maxVu;
	}

	private static void poser(Recette r, int n) {
		byte[] m = cases(r, n, tas());
		if (m != null) Serveur.placer(n, m);
	}

	/** Pour chaque case de la recette, l'objet du sac qui convient (nul : il manque). Un même objet ne sert pas deux fois. */
	private static String[] remplir(Recette r) {
		Map<String, Integer> reste = new HashMap<>(sac);
		String[] p = new String[r.g().size()];
		for (int i = 0; i < p.length; i++) for (String x : r.g().get(i)) if (reste.getOrDefault(x, 0) >= r.q()) { p[i] = x; reste.merge(x, -r.q(), Integer::sum); break; }
		return p;
	}

	/** Combien de fois de suite on peut faire cette recette avec ce qu'on a sur soi. */
	private static int fois(Recette r) {
		Map<String, Integer> reste = new HashMap<>(sac);
		for (int n = 0; n < 999; n++) {
			boolean un = false;
			for (List<String> c : r.g()) {
				if (c.isEmpty()) continue;
				String mien = null;
				for (String x : c) if (reste.getOrDefault(x, 0) >= r.q()) { mien = x; break; }
				if (mien == null) return n;
				reste.merge(mien, -r.q(), Integer::sum);
				un = true;
			}
			if (!un) return 0;
		}
		return 999;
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
		if (simplesVersion != CraftsDonnees.version) {
			Map<String, String> n = new HashMap<>();
			for (Fiche f : tout.values()) n.put(f.id(), simple(f.nom()));
			simples = n;
			simplesVersion = CraftsDonnees.version;
		}
		String q = simple(cherche);
		boolean base = rayon.equals("essentiels");
		List<Groupe> g = new ArrayList<>();
		if (!q.isEmpty() || !base) g.addAll(trierNous(tout, q));
		if (!q.isEmpty() || base) g.addAll(trierBase(tout, q));
		groupes = g;
		trouves = g.stream().flatMap(x -> x.fiches.stream()).toList();     // dans l'ordre où on les voit
	}

	private static boolean contient(Fiche f, String q) { return simples.getOrDefault(f.id(), "").contains(q); }
	private static boolean ingredient(Fiche f, String q) {
		for (Recette r : f.rec()) for (List<String> c : r.g()) for (String x : c) if (simples.getOrDefault(x, "").contains(q)) return true;
		return false;
	}

	private static List<Groupe> trierNous(Map<String, Fiche> tout, String q) {
		Map<String, Integer> rang = new HashMap<>();
		List<Fiche> l = new ArrayList<>();
		for (Fiche f : tout.values()) {
			if (!f.perso() || q.isEmpty() && !rayon.equals(rayon(f)) || seul && !faisables.containsKey(f.id())) continue;
			boolean nom = q.isEmpty() || contient(f, q);
			if (!nom && !ingredient(f, q)) continue;
			int o = ORDRE.indexOf(f.genre());
			rang.put(f.id(), (nom ? 0 : 100_000) + (o < 0 ? 50 : o) * 3000 + f.rang());   // le nom d'abord, puis ceux qui en ont besoin
			l.add(f);
		}
		l.sort(Comparator.comparingInt(f -> rang.get(f.id())));
		Map<String, List<Fiche>> m = new LinkedHashMap<>();
		for (Fiche f : l) m.computeIfAbsent(groupe(f), k -> new ArrayList<>()).add(f);
		List<Groupe> g = new ArrayList<>();
		m.forEach((n, x) -> g.add(new Groupe(0, n, x)));
		if (q.isEmpty() && rayon.equals("combat")) g.sort(Comparator.comparingInt(x -> x.fiches.stream().mapToInt(Fiche::niveau).max().orElse(0)));   // l'équipement par niveau
		return g;
	}

	/** Les recettes de base : une seule ligne par famille, représentée par le premier de ses membres qui convient. On n'y cherche que par le nom. */
	private static List<Groupe> trierBase(Map<String, Fiche> tout, String q) {
		List<Fiche> l = new ArrayList<>();
		for (Fiche f : tout.values()) {
			if (!f.essentiel() || seul && !faisables.containsKey(f.id())) continue;
			CraftsDonnees.Famille a = CraftsDonnees.famille(f);
			if (q.isEmpty() || contient(f, q) || a != null && simple(a.nom()).contains(q)) l.add(f);
		}
		l.sort(Comparator.comparingInt(f -> f.base().rang()));
		Map<String, List<Fiche>> m = new LinkedHashMap<>();
		Set<String> vues = new HashSet<>();
		for (Fiche f : l) if (vues.add(cle(f))) m.computeIfAbsent(f.base().groupe(), k -> new ArrayList<>()).add(f);
		List<Groupe> g = new ArrayList<>();
		m.forEach((n, x) -> g.add(new Groupe(1, n, x)));
		return g;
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
		if (f.niveau() > 0) l.add(l.isEmpty() ? tr("niveau", f.niveau()) : tr("niveau", f.niveau()).toLowerCase(Locale.ROOT));
		if (l.isEmpty()) l.add(tr(f.essentiel() && !f.perso() ? "rayon.essentiels" : "genre." + f.genre()));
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

	private static boolean dessus(int mx, int my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	private static void bulle(GuiGraphicsExtractor g, Fiche f, int mx, int my) {
		List<Component> l = new ArrayList<>();
		l.add(Component.literal(f.nom()).withColor(teinte(f)));
		l.add(Component.literal(sousTitre(f)).withColor(Habillage.DOUX));
		g.setTooltipForNextFrame(police(), l, Optional.empty(), mx, my);
	}

	/** Un dégradé avec un filet de lumière en haut : les boutons, les onglets, la ligne choisie. */
	private static void plaque(GuiGraphicsExtractor g, int x, int y, int w, int h, int haut, int bas, boolean d) {
		g.fillGradient(x, y, x + w, y + h, haut, bas);
		g.fill(x, y, x + w, y + 1, 0x50FFFFFF);
		if (d) g.fill(x, y, x + w, y + h, 0x24FFFFFF);
	}

	private static void bouton(GuiGraphicsExtractor g, String nom, int x, int y, int w, int h, int mx, int my, Runnable r) {
		plaque(g, x, y, w, h, VIF1, VIF2, dessus(mx, my, x, y, w, h));
		zones.add(new Zone(x, y, w, h, nom, r, null));
	}

	/** Une petite flèche « ‹ » (sens -1) ou « › » (sens 1), centrée en x, y. */
	private static void pointe(GuiGraphicsExtractor g, int x, int y, int sens, int c) { for (int i = -2; i <= 2; i++) { int d = 2 - Math.abs(i); g.fill(x + sens * d, y + i, x + sens * d + 1, y + i + 1, c); } }

	private static @Nullable Rail barre(GuiGraphicsExtractor g, int k, int x, int haut, int bas, double ou, double max, int mx, int my) {
		if (max <= 0) { if (tire == k) tire = 0; return null; }
		int t = bas - haut, p = Math.clamp((int) (t * t / (t + max)), 12, Math.max(12, t)), b = haut + (int) Math.round((t - p) * (ou / max));
		boolean d = tire == k || tire == 0 && dessus(mx, my, x - 2, haut, 8, t);
		g.fill(x, haut, x + 4, bas, Habillage.NUIT);
		g.fill(x, b, x + 4, b + p, d ? 0xFF8CC4FF : VIF1);
		g.fill(x, b, x + 4, b + 1, 0x50FFFFFF);
		return new Rail(x, haut, bas, p, max);
	}

	/** Rien de cliquable hors du cadre qui défile. */
	private static void rogner(int avant, int haut, int bas) { for (int i = zones.size() - 1; i >= avant; i--) { Zone z = zones.get(i); if (z.y + z.h / 2 < haut || z.y + z.h / 2 > bas) zones.remove(i); } }

	private static void dessiner(GuiGraphicsExtractor g, AbstractContainerScreen<?> s, int mx, int my) {
		Map<String, Fiche> tout = CraftsDonnees.fiches();
		if (tout == null || !affiche()) return;
		Polices.regler();
		sourisX = mx; sourisY = my;
		zones.clear();
		if (tire != 0) tirer(my);
		railListe = railFiche = null;
		relireSac();
		SacAccessor a = (SacAccessor) s;
		int ix = a.elyndra$x(), iy = a.elyndra$y(), il = a.elyndra$l(), ih = a.elyndra$h();
		effets(g, s, ix, iy, il, mx, my);
		if (!ouvert) { fenetre = null; languette(g, ix, iy + 18, mx, my); return; }
		int w = largeur(s.width), h = Math.min(s.height - 18, HAUT_MAX), x = ix - ECART - w, y = Math.clamp(iy + ih / 2 - h / 2, 11, Math.max(11, s.height - h - 6));
		fenetre = new int[] { x, y, w, h };
		trier(tout);
		boolean deux = w >= DEUX;
		if (!tout.containsKey(choisi) && !trouves.isEmpty()) {              // il y a toujours une recette à lire
			Fiche p = trouves.get(0);
			choisi = p.id();
			recette = rayon.equals("essentiels") && p.essentiel() ? p.rec().size() - p.base().recettes() : 0;
		}
		Fiche f = tout.get(choisi);
		if (f == null) enFiche = false;

		Habillage.cadre(g, x, y, w, h);
		plaque(g, x + 3, y + 3, w - 6, 17, BANDE1, BANDE2, false);                              // le bandeau
		String titre = tr("titre");
		ecrire(g, titre, Polices.SECTION, x + (w - large(titre, Polices.SECTION)) / 2, y + 6, 0xFFFFFFFF);
		bouton(g, "fermer", x + w - 18, y + 5, 13, 13, mx, my, Crafts::basculer);
		for (int i = 0; i < 7; i++) { g.fill(x + w - 15 + i, y + 8 + i, x + w - 14 + i, y + 9 + i, 0xFFFFFFFF); g.fill(x + w - 9 - i, y + 8 + i, x + w - 8 - i, y + 9 + i, 0xFFFFFFFF); }

		int ox = x + 28, oy = y + 21, ol = x + w - 5 - ox, n = CraftsDonnees.aEssentiels() ? RAYONS.length : RAYONS.length - 1;                   // les onglets : des mots, ou des images s'il manque de la place
		g.fill(x + 3, y + 20, x + w - 3, y + 36, Habillage.NUIT);
		boolean mots = true;
		for (int i = 0; i < n; i++) mots &= large(tr("rayon." + RAYONS[i][0]), Polices.PETITGRAS) + 4 <= Math.min(58, ol / n) - 1;
		for (int i = 0; i < n; i++) {
			String nom = RAYONS[i][0], mot = tr("rayon." + nom);
			int c = Math.min(58, ol / n), a0 = ox + i * c;
			boolean la = cherche.isEmpty() && rayon.equals(nom), d = dessus(mx, my, a0, oy, c - 1, 14);
			plaque(g, a0, oy, c - 1, 14, la ? VIF1 : GRP2, la ? VIF2 : Habillage.CASE, d);
			Fiche image = tout.get(RAYONS[i][1]);
			if (mots || image == null) { String m = court(mot, Polices.PETITGRAS, c - 3); ecrire(g, m, Polices.PETITGRAS, a0 + (c - 1 - large(m, Polices.PETITGRAS)) / 2, oy + 3, la ? 0xFFFFFFFF : Habillage.DOUX); }
			else { image(g, image, a0 + (c - 13) / 2, oy + 1, 12); if (d) g.setTooltipForNextFrame(police(), Component.literal(mot), mx, my); }
			zones.add(new Zone(a0, oy, c - 1, 14, "rayon:" + nom, () -> { rayon = nom; cherche = ""; defilListe = 0; enFiche = false; pile.clear(); choisi = ""; combien = 1; defil = 0; }, null));
		}
		g.fill(x + 3, y + 35, x + w - 3, y + 36, VIF2);

		int haut = y + 36, bas = y + h - 3, lw = deux ? w * 44 / 100 : w - 6;
		separation = deux ? x + 3 + lw : enFiche ? x : x + w + 99;
		if (deux || !enFiche) liste(g, tout, x + 3, haut, lw, bas, mx, my);
		if (deux) g.fill(separation, haut, separation + 1, bas, Habillage.TRAIT);
		if (f != null && (deux || enFiche)) fiche(g, tout, f, deux ? separation + 1 : x + 3, haut, deux ? x + w - 3 - separation - 1 : w - 6, bas, !deux, mx, my);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEME, x - 8, y - 9, 34, 34);
		if (dessus(mx, my, x - 2, y - 3, 22, 22) && kRecette != null && !kRecette.isUnbound()) g.setTooltipForNextFrame(police(), Component.literal(tr("aide", kRecette.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT))), mx, my);
	}

	/** Fermée : un onglet accroché à gauche de l'inventaire, avec l'emblème. */
	private static void languette(GuiGraphicsExtractor g, int ix, int y, int mx, int my) {
		String mot = tr("titre");
		int w = large(mot, Polices.RUBRIQUE) + 25, x = ix - w, h = 17;
		boolean d = dessus(mx, my, x - 17, y - 8, w + 17, 34);
		g.fill(x + 1, y + 2, x + w, y + h + 2, 0x40000000);
		g.fill(x, y, x + w, y + h, Habillage.BRUN);
		g.fill(x + 1, y + 1, x + w, y + h - 1, Habillage.ANCIEN);
		plaque(g, x + 2, y + 2, w - 2, h - 4, BANDE1, BANDE2, d);
		ecrire(g, mot, Polices.RUBRIQUE, x + 20, y + 4, 0xFFFFFFFF);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, EMBLEME, x - 17, y - 9, 34, 34);
		zones.add(new Zone(x - 17, y - 8, w + 17, 34, "ouvrir", Crafts::basculer, null));
	}

	private static void liste(GuiGraphicsExtractor g, Map<String, Fiche> tout, int x, int y, int l, int bas, int mx, int my) {
		int rx = x + 3, rl = l - 6, ry = y + 3;                            // la recherche
		g.fill(rx, ry, rx + rl, ry + 13, ecrit ? VIF1 : dessus(mx, my, rx, ry, rl, 13) ? Habillage.FLECHE : Habillage.TRAIT);
		g.fill(rx + 1, ry + 1, rx + rl - 1, ry + 12, Habillage.NUIT);
		int fin = rx + rl - (cherche.isEmpty() ? 4 : 13);
		String q = cherche;
		while (large(q, Polices.TEXTE) > fin - rx - 6 && q.length() > 1) q = q.substring(1);
		if (cherche.isEmpty() && !ecrit) ecrire(g, court(tr("chercher"), Polices.PETIT, rl - 8), Polices.PETIT, rx + 4, ry + 3, Habillage.DOUX);
		else ecrire(g, q, Polices.TEXTE, rx + 4, ry + 2, Habillage.PAROLE);
		if (ecrit && System.nanoTime() / 500_000_000L % 2 == 0) { int c = rx + 5 + large(q, Polices.TEXTE); g.fill(c, ry + 3, c + 1, ry + 10, 0xFFFFFFFF); }
		zones.add(new Zone(rx, ry, rl, 13, "chercher", () -> ecrit = true, null));
		if (!cherche.isEmpty()) {
			int c = dessus(mx, my, rx + rl - 12, ry, 12, 13) ? 0xFFFFFFFF : Habillage.DOUX;
			for (int i = 0; i < 5; i++) { g.fill(rx + rl - 9 + i, ry + 4 + i, rx + rl - 8 + i, ry + 5 + i, c); g.fill(rx + rl - 5 - i, ry + 4 + i, rx + rl - 4 - i, ry + 5 + i, c); }
			zones.add(new Zone(rx + rl - 12, ry, 12, 13, "effacer", () -> chercher(""), null));
		}

		int pied = bas - 14;                                               // « seulement ce que je peux faire »
		g.fill(x, pied, x + l, pied + 1, Habillage.TRAIT);
		boolean ds = dessus(mx, my, x, pied + 1, l, 13);
		g.fill(x + 4, pied + 4, x + 11, pied + 11, seul ? VERT : VIF1);
		g.fill(x + 5, pied + 5, x + 10, pied + 10, Habillage.NUIT);
		if (seul) g.fill(x + 6, pied + 6, x + 9, pied + 9, VERT);
		boolean entier = large(tr("seulement"), Polices.PETIT) <= l - 17;
		ecrire(g, entier ? tr("seulement") : court(tr("seulement_court"), Polices.PETIT, l - 17), Polices.PETIT, x + 14, pied + 4, ds ? 0xFFFFFFFF : Habillage.PAROLE);
		zones.add(new Zone(x, pied + 1, l, 13, "seulement", () -> { seul = !seul; defilListe = 0; }, null));

		int haut = y + 19, avant = zones.size(), total = 0, cible = -1;     // les recettes, par groupe
		g.fill(x, haut, x + l, pied, 0xB0050B12);
		boolean titres = !cherche.isBlank();                               // en cherchant : Elyndra d'abord, les recettes de base ensuite
		int part = -1;
		for (Groupe e : groupes) {
			if (titres && e.part != part) { part = e.part; total += 15; }
			total += 12;
			if (plies.contains(e.cle())) continue;
			for (Fiche f : e.fiches) { if (cle(f).equals(viser)) cible = total; total += 14; }
		}
		defilListeMax = Math.max(0, total - (pied - haut));
		if (cible >= 0 && (cible - 12 < defilListe || cible + 14 > defilListe + pied - haut)) defilListe = cible - (pied - haut) / 2.0;
		viser = "";
		defilListe = Math.clamp(defilListe, 0, defilListeMax);
		int my2 = my >= haut && my < pied ? my : -999, cy = haut - (int) Math.round(defilListe), ll = l - (defilListeMax > 0 ? 5 : 0);
		g.enableScissor(x, haut, x + l, pied);
		part = -1;
		for (Groupe e : groupes) {
			String nom = e.nom, cle = e.cle();
			boolean plie = plies.contains(cle), base = e.part == 1;
			if (titres && e.part != part) {
				part = e.part;
				if (cy > haut - 15 && cy < pied) {
					plaque(g, x, cy, ll, 14, base ? PIERRE2 : BANDE1, base ? 0xFF2B2E33 : BANDE2, false);
					ecrire(g, court(tr(base ? "rayon.essentiels" : "elyndra"), Polices.RUBRIQUE, ll - 8), Polices.RUBRIQUE, x + 5, cy + 2, 0xFFFFFFFF);
				}
				cy += 15;
			}
			if (cy > haut - 12 && cy < pied) {
				plaque(g, x, cy, ll, 11, base ? GRIS1 : GRP1, base ? GRIS2 : GRP2, dessus(mx, my2, x, cy, ll, 11));
				for (int i = 0; i < 3; i++) if (plie) g.fill(x + 4 + i, cy + 3 + i, x + 5 + i, cy + 8 - i, 0xFFFFFFFF); else g.fill(x + 3 + i, cy + 4 + i, x + 8 - i, cy + 5 + i, 0xFFFFFFFF);
				ecrire(g, court(nom, Polices.PETITGRAS, ll - 15), Polices.PETITGRAS, x + 12, cy + 2, 0xFFFFFFFF);
				zones.add(new Zone(x, cy, ll, 11, "groupe:" + nom, () -> { if (!plies.remove(cle)) plies.add(cle); }, null));
			}
			cy += 12;
			if (plie) continue;
			for (Fiche f : e.fiches) {
				if (cy > haut - 14 && cy < pied) ligne(g, f, base, x, cy, ll, mx, my2);
				cy += 14;
			}
		}
		g.disableScissor();
		rogner(avant, haut, pied);
		railListe = barre(g, 1, x + l - 4, haut, pied, defilListe, defilListeMax, mx, my);
		if (trouves.isEmpty()) paragraphe(g, seul && cherche.isEmpty() ? tr("rien_a_faire") : tr("rien"), Polices.PETIT, x + 5, haut + 12, l - 10, Habillage.CLAIR, true);
	}

	/** Une recette : son image, son nom, combien on peut en faire, son niveau s'il reste de la place. */
	private static void ligne(GuiGraphicsExtractor g, Fiche f0, boolean base, int x, int y, int l, int mx, int my) {
		CraftsDonnees.Famille a = base ? CraftsDonnees.famille(f0) : null;
		Fiche mienne = a == null ? null : CraftsDonnees.fiches().get(choisi);
		boolean la = a == null ? f0.id().equals(choisi) : mienne != null && mienne.famille().equals(f0.famille()), d = dessus(mx, my, x, y, l, 14);
		Fiche f = la && a != null ? mienne : f0;                           // la ligne montre celui qu'on a choisi dans la famille
		String entier = a == null ? f.nom() : a.nom();
		if (la) plaque(g, x, y, l, 13, base ? PIERRE1 : VIF1, base ? PIERRE2 : VIF2, d); else if (d) g.fill(x, y, x + l, y + 13, 0x1CFFFFFF);
		g.fill(x, y + 13, x + l, y + 14, 0x12FFFFFF);
		image(g, f, x + 3, y + 1, 12);
		int k = a == null ? faisables.getOrDefault(f.id(), 0) : faisable(f), tx = x + 18, reste = l - 20;
		String n = k > 0 ? "(" + k + ")" : "", niv = a != null ? tr("sorte." + a.sorte(), a.membres().size()) : f.niveau() > 0 ? tr("niv", f.niveau()) : "";
		int ln = n.isEmpty() ? 0 : large(n, Polices.PETITGRAS) + 3, lv = large(niv, Polices.PETIT);
		boolean haut = tropHaut(f);                                        // pas encore son niveau : on le voit toujours
		if (haut) ln = lv + 3;
		if (haut || lv > 0 && large(entier, Polices.PETIT) + ln + lv + 3 <= reste) ecrire(g, niv, Polices.PETIT, x + l - 2 - lv, y + 3, la ? 0xFFFFFFFF : haut ? ROSE : Habillage.DOUX);
		String nom = court(entier, Polices.PETIT, reste - ln);
		ecrire(g, nom, Polices.PETIT, tx, y + 3, la ? 0xFFFFFFFF : teinte(f));
		if (!n.isEmpty()) ecrire(g, n, Polices.PETITGRAS, tx + large(nom, Polices.PETIT) + 3, y + 3, la ? 0xFFFFFFFF : VERT);
		if (d && !nom.equals(entier)) { if (a == null) bulle(g, f, mx, my); else g.setTooltipForNextFrame(police(), Component.literal(entier), mx, my); }
		zones.add(new Zone(x, y, l, 14, "objet:" + f.id(), () -> choisir(f), f.id()));
	}

	/** Un clic dans la liste : on repart de là, sans la faire bouger. */
	private static void choisir(Fiche f) { pile.clear(); poserFiche(f, "faire"); viser = ""; }

	private static void fiche(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, int px, int py, int w, int bas, boolean retour, int mx, int my) {
		int x = px + BORD, l = w - BORD * 2 - 2, y = py + 4;
		boolean table = !f.rec().isEmpty();
		if (table) recette = Math.clamp(recette, 0, f.rec().size() - 1);
		Recette r = table ? f.rec().get(recette) : null;

		if (retour || !pile.isEmpty()) {                                    // revenir à l'objet d'avant, ou à la liste
			boolean objet = !pile.isEmpty();
			String mot = objet ? tr("retour") : tr("liste");
			int bw = large(mot, Polices.PETITGRAS) + 13;
			bouton(g, objet ? "retour" : "liste", x + l + 2 - bw, y - 1, bw, 11, mx, my, objet ? Crafts::revenir : () -> enFiche = false);
			pointe(g, x + l + 7 - bw, y + 4, -1, 0xFFFFFFFF);
			ecrire(g, mot, Polices.PETITGRAS, x + l + 12 - bw, y + 1, 0xFFFFFFFF);
			String t = tr(table ? "details" : "objet");
			if (large(t, Polices.PETITGRAS) + bw + 4 <= l) ecrire(g, t, Polices.PETITGRAS, x, y + 1, Habillage.DOUX);
		} else ecrire(g, tr(table ? "details" : "objet"), Polices.PETITGRAS, x, y + 1, Habillage.DOUX);
		y += 12;

		int pied = bas;
		if (table) {                                                       // le bilan, toujours visible
			boolean bon = besoins(r).stream().allMatch(b -> b.ai >= b.faut) && fois(r) > 0;
			boolean haut = tropHaut(f), serveur = Serveur.saitPlacer(), grille = r.t().equals("etabli") || r.t().equals("vrac");
			int max = bon && !haut && serveur && grille ? maxGrille(f, r) : 0;
			String bilan = haut ? tr("trop_haut", f.niveau(), Serveur.niveau()) : !bon ? tr("bilan_manque") : serveur && grille && cote() == 4 && !petite(r) ? tr("va_etabli") : tr("bilan_bon");
			if (haut) bon = false;
			int lignes = police().split(t(bilan, Polices.PETITGRAS), l).size();
			pied = bas - lignes * 8 - 6 - (max > 0 ? 17 : 0);
			g.fill(px, pied, px + w, bas, 0xB0050B12);
			g.fill(px, pied, px + w, pied + 1, Habillage.TRAIT);
			int by = paragraphe(g, bilan, Polices.PETITGRAS, x, pied + 4, l, bon ? VERT : ROSE, false) + 1;
			if (max > 0) placement(g, r, x, by, l, max, mx, my);
		}

		int haut = y, avant = zones.size(), my2 = my >= haut && my < pied ? my : -999;   // la souris hors du cadre ne survole rien
		defil = Math.clamp(defil, 0, defilMax);
		int debut = haut - (int) Math.round(defil);
		g.enableScissor(px, haut, px + w, pied);
		y = carte(g, f, x, debut, l);
		y = famille(g, f, x, y, l, mx, my2);
		if (r != null) y = materiaux(g, tout, f, r, x, y, l, mx, my2);
		if (!f.ou().isEmpty() || !table) {
			y = section(g, tr("ou_trouver"), x, y, l);
			List<Lieu> lieux = !f.ou().isEmpty() ? f.ou() : List.of(f.minecraft() ? new Lieu(tr("minecraft"), tr("minecraft_mot"), "lieu") : new Lieu(tr("inconnu"), "", "lieu"));
			for (Lieu k : lieux) y = lieu(g, k, x, y, l) + 2;
		}
		int sert = y;
		if (!f.sert().isEmpty()) y = sert(g, tout, f, x, section(g, tr("sert"), x, y, l), l, mx, my2);
		g.disableScissor();
		defilMax = Math.max(0, y + 2 - debut - (pied - haut));
		if (versSert) { versSert = false; defil = Math.clamp(sert - debut, 0, defilMax); }
		rogner(avant, haut, pied);
		railFiche = barre(g, 2, px + w - 4, haut, pied, defil, defilMax, mx, my);
	}

	/** Combien, puis le bouton qui range les ingrédients dans la grille. Le nombre est celui des objets obtenus. */
	private static void placement(GuiGraphicsExtractor g, Recette r, int x, int y, int l, int max, int mx, int my) {
		combien = Math.clamp(combien, 1, max);
		int h = 13, wn = Math.max(17, large(String.valueOf(max * r.n()), Polices.PETITGRAS) + 6), wm = large(tr("max"), Polices.PETITGRAS) + 7;
		bouton(g, "moins", x, y, 11, h, mx, my, () -> combien--);
		g.fill(x + 3, y + 6, x + 8, y + 7, 0xFFFFFFFF);
		g.fill(x + 12, y, x + 12 + wn, y + h, Habillage.NUIT);
		String n = String.valueOf(combien * r.n());
		ecrire(g, n, Polices.PETITGRAS, x + 12 + (wn - large(n, Polices.PETITGRAS)) / 2, y + 3, 0xFFFFFFFF);
		zones.add(new Zone(x + 12, y, wn, h, "combien", null, null));
		int a = x + 13 + wn;
		bouton(g, "plus", a, y, 11, h, mx, my, () -> combien++);
		g.fill(a + 3, y + 6, a + 8, y + 7, 0xFFFFFFFF);
		g.fill(a + 5, y + 4, a + 6, y + 9, 0xFFFFFFFF);
		a += 12;
		bouton(g, "max", a, y, wm, h, mx, my, () -> combien = max);
		ecrire(g, tr("max"), Polices.PETITGRAS, a + 4, y + 3, 0xFFFFFFFF);
		a += wm + 4;
		int w = x + l - a;
		String mot = tr(cote() == 9 ? "placer_etabli" : "placer_grille");
		if (large(mot, Polices.PETITGRAS) + 6 > w) mot = court(tr("placer"), Polices.PETITGRAS, w - 2);
		boolean d = dessus(mx, my, a, y, w, h);
		plaque(g, a, y, w, h, 0xFF4FA85F, 0xFF23683A, d);
		ecrire(g, mot, Polices.PETITGRAS, a + (w - large(mot, Polices.PETITGRAS)) / 2, y + 3, 0xFFFFFFFF);
		zones.add(new Zone(a, y, w, h, "placer", () -> poser(r, combien), null));
		if (d) g.setTooltipForNextFrame(police(), Component.literal(tr("placer_aide")), mx, my);
	}

	private static int section(GuiGraphicsExtractor g, String mot, int x, int y, int l) {
		g.fill(x, y + 2, x + l, y + 3, Habillage.TRAIT);
		ecrire(g, mot, Polices.PETITGRAS, x, y + 5, Habillage.DOUX);
		return y + 14;
	}

	/** L'objet en grand, son nom à la couleur de sa rareté, puis ce qu'il fait. */
	private static int carte(GuiGraphicsExtractor g, Fiche f, int x, int y, int l) {
		int tx = x + 34, tl = l - 37;
		List<FormattedCharSequence> nom = police().split(t(f.nom(), Polices.RUBRIQUE), tl);
		boolean gras = nom.size() > 2;
		if (gras) nom = police().split(t(f.nom(), Polices.GRAS), tl);
		int nl = Math.min(3, nom.size()), h = Math.max(33, nl * 10 + 15);
		g.fill(x, y, x + l, y + h, Habillage.TRAIT);
		g.fillGradient(x + 1, y + 1, x + l - 1, y + h - 1, f.essentiel() && !f.perso() ? 0xFF4B5057 : BANDE2, Habillage.CASE);
		int iy = y + (h - 28) / 2;
		Habillage.casier(g, x + 3, iy, 28, teinte(f), Habillage.NUIT);
		image(g, f, x + 5, iy + 2, 24);
		int ty = y + (h - nl * 10 - 8) / 2;
		for (int i = 0; i < nl; i++, ty += 10) g.text(police(), nom.get(i), tx, ty, teinte(f), false);
		ecrire(g, court(sousTitre(f), Polices.PETIT, tl), Polices.PETIT, tx, ty + 1, Habillage.DOUX);
		y += h + 3;
		for (String s : f.plus()) y = paragraphe(g, s, Polices.PETIT, x, y, l, Habillage.PAROLE, false);
		if (!f.texte().isEmpty()) y = paragraphe(g, f.texte(), Polices.PETIT, x, y, l, Habillage.DOUX, false);
		return y;
	}

	/** L'objet montré pour un choix : celui du sac s'il y en a un, sinon le premier. Il ne change pas tout seul. */
	private static String montre(List<String> choix, @Nullable String mien) { return mien != null ? mien : choix.get(0); }

	/** Plusieurs objets conviennent : tous leurs noms, dans une bulle. */
	private static void bulleChoix(GuiGraphicsExtractor g, Map<String, Fiche> tout, List<String> choix, String titre, int mx, int my) {
		List<Component> l = new ArrayList<>();
		l.add(Component.literal(titre.isEmpty() ? tr("au_choix") : titre));
		int max = 14, n = 0;
		for (String x : choix) { if (n++ == max) { l.add(Component.literal(tr("et_autres", choix.size() - max)).withColor(Habillage.DOUX)); break; } l.add(Component.literal(nom(tout, x)).withColor(dansLeSac(x) > 0 ? VERT : Habillage.DOUX)); }
		g.setTooltipForNextFrame(police(), l, Optional.empty(), mx, my);
	}

	private static String nom(Map<String, Fiche> tout, String id) { Fiche f = tout.get(id); return id.equals("?") ? tr("secret") : f == null ? id : f.nom(); }

	/** Toute la famille : un clic, et la recette devient celle de ce bois ou de cette couleur. */
	private static int famille(GuiGraphicsExtractor g, Fiche f, int x, int y, int l, int mx, int my) {
		CraftsDonnees.Famille a = CraftsDonnees.famille(f);
		if (a == null || a.membres().size() < 2) return y;
		y = section(g, tr("choisir." + a.sorte(), a.membres().size()), x, y, l);
		int col = Math.max(1, (l + 1) / 17), i = 0;
		for (Fiche k : a.membres()) {
			int cx = x + i % col * 17, cy = y + i / col * 17;
			boolean la = k.id().equals(f.id()), d = dessus(mx, my, cx, cy, 16, 16);
			Habillage.casier(g, cx, cy, 16, la ? 0xFFFFFFFF : d ? VIF1 : faisables.containsKey(k.id()) ? FOND_VERT : Habillage.TRAIT, Habillage.CASE);
			image(g, k, cx + 2, cy + 2, 12);
			if (d) bulle(g, k, mx, my);
			zones.add(new Zone(cx, cy, 16, 16, "sorte:" + k.id(), () -> choisir(k), k.id()));
			i++;
		}
		return y + (i + col - 1) / col * 17 + 1;
	}

	/** Les petits dessins des lieux, 7 sur 7. */
	private static final Map<String, String[]> DESSINS = Map.of(
		"patte", new String[] { ".#...#.", ".#.#.#.", "...#...", "#.###.#", ".#####.", ".#####.", "..#.#.." },
		"feuille", new String[] { ".....##", "..####.", ".####.#", ".###.##", ".##.##.", ".#.##..", "#......" },
		"peche", new String[] { ".......", "#..###.", "##.##.#", ".######", "##.####", "#..###.", "......." },
		"coffre", new String[] { ".#####.", "#######", "#######", "...#...", "###.###", "#######", "#######" },
		"mine", new String[] { ".####..", "....##.", "...###.", "..#.##.", ".#...#.", "#....#.", "......." },
		"piece", new String[] { "..###..", ".#...#.", "#..#..#", "#..#..#", "#..#..#", ".#...#.", "..###.." },
		"four", new String[] { "...#...", "..##...", "..###..", ".####.#", "######.", "##.###.", ".####.." },
		"outil", new String[] { "####...", "#####..", "####...", "..##...", "...##..", "....##.", ".....##" },
		"fab", new String[] { ".####..", "######.", ".####..", "..##...", "..##...", "..##...", "..##..." },
		"lieu", new String[] { "..###..", ".#####.", ".##.##.", ".#####.", "..###..", "..###..", "...#..." });
	private static void dessin(GuiGraphicsExtractor g, String nom, int x, int y) {
		String[] d = DESSINS.getOrDefault(nom, DESSINS.get("lieu"));
		for (int j = 0; j < 7; j++) for (int i = 0; i < 7; i++) {
			int k = i;
			while (k < 7 && d[j].charAt(k) == '#') k++;
			if (k > i) { g.fill(x + i, y + j, x + k, y + j + 1, LIEN); i = k; }
		}
	}

	private static String minuscule(String s) { return s.isEmpty() ? s : s.substring(0, 1).toLowerCase(Locale.ROOT) + s.substring(1); }

	/** « Souvent. Forêts, Marais » devient « forêts, marais, souvent » : l'endroit d'abord. */
	private static String precision(String mot) {
		if (mot.endsWith(".")) mot = mot.substring(0, mot.length() - 1);
		int p = mot.indexOf(". ");
		String m = p > 0 && p < 26 && mot.indexOf(':') < 0 && !mot.startsWith("En ") ? mot.substring(p + 2) + ", " + minuscule(mot.substring(0, p)) : minuscule(mot);      // « En la cueillant. Elle repousse » n'est pas une fréquence
		String[] l = m.split(", ");
		for (int i = 0; i < l.length; i++) if (l[i].length() > 1 && l[i].substring(1).chars().noneMatch(Character::isUpperCase)) l[i] = minuscule(l[i]);     // un nom propre garde ses majuscules
		return String.join(", ", l);
	}

	private static List<FormattedCharSequence> lignesLieu(Lieu k, int l) {
		MutableComponent c = t(k.nom(), Polices.PETIT).withColor(Habillage.PAROLE);
		if (!k.mot().isEmpty()) c.append(t(", " + precision(k.mot()), Polices.PETIT).withColor(Habillage.DOUX));
		return police().split(c, l - 10);
	}
	/** Un endroit : son dessin, son nom, puis le détail plus doux. */
	private static int lieu(GuiGraphicsExtractor g, Lieu k, int x, int y, int l) {
		dessin(g, k.dessin(), x, y);
		for (FormattedCharSequence s : lignesLieu(k, l)) { g.text(police(), s, x + 10, y, 0xFFFFFFFF, false); y += 8; }
		return y;
	}

	/** La recette tient-elle dans les quatre cases de l'inventaire ? */
	private static boolean petite(Recette r) {
		if (r.t().equals("vrac")) return r.g().size() <= 4;
		int a = 3, b = -1, c = 3, d = -1;
		for (int i = 0; i < r.g().size(); i++) if (!r.g().get(i).isEmpty()) { a = Math.min(a, i % 3); b = Math.max(b, i % 3); c = Math.min(c, i / 3); d = Math.max(d, i / 3); }
		return b - a < 2 && d - c < 2;
	}

	private static int materiaux(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, Recette r, int x, int y, int l, int mx, int my) {
		List<Besoin> besoins = besoins(r);
		int titre = y;
		y = section(g, tr("materiaux", besoins.stream().filter(b -> b.ai >= b.faut).count(), besoins.size()), x, y, l);
		if (f.rec().size() > 1) {                                           // plusieurs recettes pour le même objet
			int n = f.rec().size(), bx = x + l - 13, by = titre + 4;
			String s = (recette + 1) + "/" + n;
			int ls = large(s, Polices.PETIT);
			bouton(g, "recette-apres", bx, by, 13, 9, mx, my, () -> { recette = (recette + 1) % n; combien = 1; });
			pointe(g, bx + 6, by + 4, 1, 0xFFFFFFFF);
			ecrire(g, s, Polices.PETIT, bx - 3 - ls, by + 1, Habillage.PAROLE);
			bouton(g, "recette-avant", bx - 19 - ls, by, 13, 9, mx, my, () -> { recette = (recette + n - 1) % n; combien = 1; });
			pointe(g, bx - 12 - ls, by + 4, -1, 0xFFFFFFFF);
		}

		// une ligne par matériau : son image, son nom, le compte ; dessous, où le trouver s'il en manque
		for (Besoin b : besoins) {
			boolean ok = b.ai >= b.faut, plusieurs = b.choix.size() > 1;
			String id = montre(b.choix, b.choix.stream().filter(sac::containsKey).findFirst().orElse(null)), cle = b.choix.get(0) + b.choix.size();
			Fiche k = tout.get(id);
			boolean ouverte = depli.equals(cle);
			List<Lieu> lieux = new ArrayList<>();
			if (k != null && !plusieurs) {
				lieux.addAll(k.ou());                                      // ce qui se récolte d'abord, la fabrication avant les coffres et les marchands
				if (!k.rec().isEmpty()) lieux.add(!lieux.isEmpty() && List.of("mine", "feuille", "patte", "peche").contains(lieux.get(0).dessin()) ? lieux.size() : 0, new Lieu(tr("se_fabrique"), "", "fab"));
			}
			int autres = lieux.size() - 1;
			String lien = plusieurs ? tr(ouverte ? "refermer" : "voir_choix", b.choix.size()) : ouverte ? tr("refermer") : ok || autres < 1 ? "" : autres == 1 ? tr("autre_endroit") : tr("autres_endroits", autres);
			if (!ouverte) lieux = ok || lieux.isEmpty() ? List.of() : lieux.subList(0, 1);
			String mot = b.nom.isEmpty() ? plusieurs ? tr("ou_equivalent", nom(tout, id)) : nom(tout, id) : b.nom, compte = b.ai + "/" + b.faut;
			int tx = x + 23, tl = l - 26, lc = large(compte, Polices.PETITGRAS);
			List<FormattedCharSequence> n = police().split(t(mot, Polices.PETIT), tl - lc - 4);
			int h = n.size() * 8 + (lien.isEmpty() ? 0 : 9);
			for (Lieu o : lieux) h += lignesLieu(o, tl).size() * 8 + 1;
			if (plusieurs && ouverte) h += b.choix.size() * 14;
			int hb = Math.max(20, h + 5), ty = y + 3 + Math.max(0, (hb - 6 - h) / 2);
			boolean d = dessus(mx, my, x, y, l, hb), surLien = false;
			g.fill(x, y, x + l, y + hb, Habillage.TRAIT);
			g.fill(x + 1, y + 1, x + l - 1, y + hb - 1, Habillage.NUIT);
			Habillage.casier(g, x + 1, y + 1, 18, ok ? FOND_VERT : ROUGE, Habillage.CASE);
			if (k != null) image(g, k, x + 2, y + 2, 16); else ecrire(g, "?", Polices.SECTION, x + 7, y + 3, Habillage.OR);
			if (k != null) zones.add(new Zone(x, y, l, hb, "besoin:" + id, () -> voir(id, "faire"), id));
			if (k != null || ok) ecrire(g, compte, Polices.PETITGRAS, x + l - 3 - lc, ty, ok ? VERT : ROSE);
			for (FormattedCharSequence s : n) { g.text(police(), s, tx, ty, Habillage.PAROLE, false); ty += 8; }
			for (Lieu o : lieux) ty = lieu(g, o, tx, ty + 1, tl);
			if (!lien.isEmpty()) {
				int w = Math.min(tl, large(lien, Polices.PETIT));
				surLien = dessus(mx, my, tx, ty, w, 9);
				String m = court(lien, Polices.PETIT, tl);
				ecrire(g, m, Polices.PETIT, tx, ty + 1, surLien ? 0xFFFFFFFF : LIEN);
				g.fill(tx, ty + 8, tx + large(m, Polices.PETIT), ty + 9, surLien ? 0xFFFFFFFF : 0x808FC4FF);
				zones.add(new Zone(tx, ty, w, 9, "lien:" + id, () -> depli = ouverte ? "" : cle, null));
				ty += 9;
			}
			if (plusieurs && ouverte) for (String c : b.choix) {
				Fiche o = tout.get(c);
				boolean dc = dessus(mx, my, tx, ty + 1, tl, 13);
				surLien |= dc;
				if (dc) g.fill(tx - 1, ty + 1, tx + tl, ty + 14, 0x1CFFFFFF);
				if (o != null) { image(g, o, tx, ty + 1, 12); zones.add(new Zone(tx, ty + 1, tl, 13, "choix:" + c, () -> voir(c, "faire"), c)); }
				String nc = court(nom(tout, c), Polices.PETIT, tl - 16);
				ecrire(g, nc, Polices.PETIT, tx + 15, ty + 4, dansLeSac(c) > 0 ? VERT : Habillage.PAROLE);
				if (o != null && !o.ou().isEmpty()) {                          // et où, s'il reste de la place
					String m = court(o.ou().get(0).nom(), Polices.PETIT, tl - 22 - large(nc, Polices.PETIT));
					if (m.length() > 4) ecrire(g, m, Polices.PETIT, tx + tl - large(m, Polices.PETIT), ty + 4, Habillage.DOUX);
				}
				ty += 14;
			}
			if (d && !surLien) { if (plusieurs) { if (!ouverte) bulleChoix(g, tout, b.choix, b.nom, mx, my); } else if (k != null) bulle(g, k, mx, my); else g.setTooltipForNextFrame(police(), Component.literal(mot), mx, my); }
			y += hb + 1;
		}
		y += 2;

		// où, et comment poser les objets
		String[] p = remplir(r);
		String outil = nom(tout, r.m()), ou = switch (r.t()) {
			case "etabli" -> petite(r) ? tr("ou.sac") : tr("ou.etabli");
			case "vrac" -> tr(petite(r) ? "ou.vrac_sac" : "ou.vrac");
			case "four" -> tr("ou.four");
			case "forgeron" -> tr("ou.forgeron");
			case "machine" -> tr("ou.machine", outil, r.s());
			case "ciseau" -> tr("ou.ciseau", outil);
			default -> tr("ou.fourneau", outil, r.s(), r.s() + r.f());
		};
		if (r.n() > 1) ou += tr("a_la_fois", r.n());
		boolean etabli = r.t().equals("etabli") || r.t().equals("vrac");
		int nb = etabli ? 9 : r.g().size(), gc = etabli ? 3 : nb <= 3 ? nb : nb == 4 ? 2 : 3, c = 14, gh = (nb + gc - 1) / gc * c, gw = gc * c, tl = l - gw - 5;
		y += 2;
		for (int i = 0; i < nb; i++) {
			List<String> choix = i < r.g().size() ? r.g().get(i) : List.of();
			String mien = i < p.length ? p[i] : null;
			int cx = x + i % gc * c, cy = y + i / gc * c;
			boolean d = !choix.isEmpty() && dessus(mx, my, cx, cy, c, c);
			Habillage.casier(g, cx, cy, c, d ? VIF1 : Habillage.TRAIT, Habillage.CASE);
			if (choix.isEmpty()) continue;
			String id = montre(choix, mien);
			Fiche k = tout.get(id);
			if (k == null) { ecrire(g, "?", Polices.GRAS, cx + 5, cy + 3, Habillage.OR); if (d) g.setTooltipForNextFrame(police(), Component.literal(tr("secret")), mx, my); continue; }
			image(g, k, cx + 1, cy + 1, 12);
			if (mien == null) g.fill(cx + 1, cy + 1, cx + c - 1, cy + c - 1, 0x90050B12);
			if (d) { if (choix.size() > 1) bulleChoix(g, tout, choix, i < r.noms().size() ? r.noms().get(i) : "", mx, my); else bulle(g, k, mx, my); }
			zones.add(new Zone(cx, cy, c, c, "ingredient:" + id, () -> voir(id, "faire"), id));
		}
		int th = police().split(t(ou, Polices.PETIT), tl).size() * 8, ty = y + Math.max(0, (gh - th) / 2);
		paragraphe(g, ou, Polices.PETIT, x + gw + 5, ty, tl, Habillage.CLAIR, false);
		Fiche m = tout.get(r.m());
		if (m != null) { if (dessus(mx, my, x + gw + 5, ty, tl, th)) bulle(g, m, mx, my); zones.add(new Zone(x + gw + 5, ty, tl, th, "outil", () -> voir(m.id(), "faire"), m.id())); }
		y += Math.max(gh, th) + 2;
		return f.minecraft() && !f.essentiel() ? paragraphe(g, tr("aussi"), Polices.PETIT, x, y, l, Habillage.DOUX, false) : y;
	}

	private static int sert(GuiGraphicsExtractor g, Map<String, Fiche> tout, Fiche f, int x, int y, int l, int mx, int my) {
		int col = l / 19, i = 0;
		for (String id : f.sert()) {
			Fiche k = tout.get(id);
			if (k == null) continue;
			int cx = x + i % col * 19, cy = y + i / col * 19;
			boolean d = dessus(mx, my, cx, cy, 18, 18);
			Habillage.casier(g, cx, cy, 18, d ? VIF1 : faisables.containsKey(id) ? FOND_VERT : Habillage.TRAIT, Habillage.CASE);
			image(g, k, cx + 1, cy + 1, 16);
			if (d) bulle(g, k, mx, my);
			zones.add(new Zone(cx, cy, 18, 18, "sert:" + id, () -> voir(id, "faire"), id));
			i++;
		}
		return y + (i + col - 1) / col * 19 + 2;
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
			Habillage.casier(g, x, y, 22, Habillage.ANCIEN, 0xFF0D1F33);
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
