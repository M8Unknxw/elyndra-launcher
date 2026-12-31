package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Les compagnons (touche G) : montures et familiers, ce qu'ils apportent, et ce qui est dehors. Serveur : MenuCompagnons (ElyndraMontures) et FamiliersMod. */
final class EcranCompagnons extends EcranMenu {
	private static final int L = 1160, H = 756, NORMALE = 0xFFE6E1D6, COLONNES = 8;
	private static final int[] RARETES = { 0xFFC9D2DC, 0xFF7FDC95, 0xFF7FC0FF, 0xFFCB9CFF, 0xFFFFD27A, 0xFFFF8FA8 };

	/** genre : 0 ordinaire, 1 un bonus, 2 la touche F (son nom vient des réglages du joueur). */
	private record Ligne(String nom, String valeur, int genre) {}
	/** dehors : 1 dans le monde, 2 son œuf est dans le sac. lien 0 : elle n'en tisse pas. */
	private record Robe(String id, String nom, int dehors, boolean derniere, int lien, int part, int reste, List<Ligne> lignes) {}
	private record Bonus(String texte, int quand) {}
	private record Vie(int niveau, int xp, int requis, int repas, int repasmax, String prefere, boolean mange, long repos, boolean dehors, List<Bonus> bonus) {}
	/** Une case. id vide : un secret, on ne sait que sa rareté. une : la robe à montrer en relief quand on n'en a aucune. */
	private record Case(String cle, String id, String une, String nom, String image, int rarete, boolean normale, boolean eu, List<Robe> siennes, List<Ligne> lignes, String ou, String loin, @Nullable Vie vie) {
		boolean secret() { return id.isEmpty(); }
		int couleur() { return normale ? NORMALE : RARETES[rarete]; }
	}

	private List<Case> montures = List.of(), familiers = List.of();
	private boolean surFamiliers, miens;
	private int raretes;                                                   // un bit par rareté voulue ; 0 : toutes
	private String choixM = "", choixF = "", robe = "";
	private int haut, rangees = 1, visibles = 6;

	EcranCompagnons(JsonObject d) {
		super("compagnons", d);
		vitrine = new Modele3D(this);
		lire(d);
		for (Case c : montures) for (Robe r : c.siennes) if (r.dehors > 0) { choixM = c.cle; robe = r.id; }
		for (Case c : familiers) if (c.vie != null && c.vie.dehors) choixF = c.cle;
	}

	// ------------------------------------------------------------------ données

	@Override
	void lire(JsonObject d) {
		List<Case> m = cases(liste(d, "montures", 300), false), f = cases(liste(d, "familiers", 300), true);
		montures = m; familiers = f;
		if (d.has("onglet") && mot(d, "onglet", 20).equals("familiers")) surFamiliers = true;
		choixM = garder(m, choixM); choixF = garder(f, choixF);
	}
	private static String garder(List<Case> l, String cle) {
		for (Case c : l) if (c.cle.equals(cle)) return cle;
		for (Case c : l) if (c.eu) return c.cle;
		return l.isEmpty() ? "" : l.get(0).cle;
	}
	private static String id(JsonObject o, String k) { String s = mot(o, k, 60); if (!s.matches("[a-z0-9_.:/-]*")) throw new IllegalStateException(k); return s; }
	private static List<Case> cases(JsonArray a, boolean familier) {
		List<Case> l = new ArrayList<>();
		for (JsonElement x : a) {
			JsonObject o = x.getAsJsonObject();
			String id = id(o, "id");
			List<Robe> siennes = new ArrayList<>();
			for (JsonElement y : liste(o, "siennes", 80)) {
				JsonObject r = y.getAsJsonObject();
				siennes.add(new Robe(id(r, "id"), mot(r, "nom", 60), nombre(r, "dehors", 0, 2, 0), oui(r, "derniere"), nombre(r, "lien", 0, 99, 0), nombre(r, "part", 0, 1000, 0), nombre(r, "reste", 0, Integer.MAX_VALUE, 0), lignes(r)));
			}
			Vie v = null;
			if (familier && !id.isEmpty()) {
				List<Bonus> b = new ArrayList<>();
				for (JsonElement y : liste(o, "bonus", 8)) b.add(new Bonus(borne(y.getAsJsonArray().get(0).getAsString(), 120), y.getAsJsonArray().get(1).getAsInt()));
				int repos = nombre(o, "repos", 0, 1_000_000, 0);
				v = new Vie(nombre(o, "niveau", 0, 999, 0), nombre(o, "xp", 0, 1 << 30, 0), nombre(o, "requis", 0, 1 << 30, 0), nombre(o, "repas", 0, 99, 0), nombre(o, "repasmax", 0, 99, 0), id(o, "prefere"), oui(o, "mange"),
					repos == 0 ? 0 : Echange.maintenant() + repos * 1000L, oui(o, "dehors"), b);
			}
			l.add(new Case(id.isEmpty() ? "?" + l.size() : id, id, id(o, "une"), mot(o, "nom", 60), id(o, "image"), nombre(o, "r", 0, 5), oui(o, "normale"), familier ? oui(o, "eu") : !siennes.isEmpty(), siennes, lignes(o), mot(o, "ou", 80), mot(o, "long", 200), v));
		}
		return l;
	}
	private static List<Ligne> lignes(JsonObject o) {
		List<Ligne> l = new ArrayList<>();
		for (JsonElement y : liste(o, "lignes", 10)) { JsonArray q = y.getAsJsonArray(); l.add(new Ligne(borne(q.get(0).getAsString(), 60), borne(q.get(1).getAsString(), 80), q.get(2).getAsInt())); }
		return l;
	}
	private static String borne(String s, int max) { if (s.length() > max) throw new IllegalStateException("trop long"); return s.replace("§", ""); }

	// ------------------------------------------------------------------ choisir, demander

	private List<Case> toutes() { return surFamiliers ? familiers : montures; }
	private boolean montre(Case c) { return (!miens || c.eu) && (raretes == 0 || (raretes >> c.rarete & 1) == 1); }
	private List<Case> filtrees() { return toutes().stream().filter(this::montre).toList(); }
	private @Nullable Case choisie() { String k = surFamiliers ? choixF : choixM; for (Case c : toutes()) if (c.cle.equals(k)) return c; return null; }
	private @Nullable Robe robe(@Nullable Case c) {
		if (c == null || c.siennes.isEmpty()) return null;
		for (Robe r : c.siennes) if (r.id.equals(robe)) return r;
		for (Robe r : c.siennes) if (r.dehors > 0) return r;
		for (Robe r : c.siennes) if (r.derniere) return r;
		return c.siennes.get(0);
	}
	private void choisir(Case c) {
		if (c.cle.equals(surFamiliers ? choixF : choixM)) return;
		if (surFamiliers) choixF = c.cle; else { choixM = c.cle; robe = ""; }
		taire();
		Echange.clic(1.1F);
	}
	private void onglet(boolean f) { if (f != surFamiliers) { surFamiliers = f; raretes = 0; haut = 0; taire(); Echange.clic(1F); } }
	private void filtrer(Runnable r) { r.run(); haut = 0; Echange.clic(1F); }
	private void autreRobe(Case c, int pas) { Robe r = robe(c); int n = c.siennes.size(); if (r != null && n > 1) { robe = c.siennes.get(Math.floorMod(c.siennes.indexOf(r) + pas, n)).id; taire(); Echange.clic(1.1F); } }
	private boolean envoyer(String action, String... x) { if (!demander(action, x)) return false; Echange.clic(1.2F); return true; }
	private static boolean repose(Vie v) { return v.repos > Echange.maintenant(); }

	private void principal() {
		Case c = choisie();
		if (c == null || !c.eu) { Echange.clic(.6F); return; }
		if (repos(c.cle)) return;
		if (c.vie != null) { if (!c.vie.dehors && repose(c.vie)) Echange.clic(.6F); else if (envoyer(c.vie.dehors ? "rentrer" : "sortir", "x", c.id)) agi(c.cle); return; }
		Robe r = robe(c);
		if (r == null) return;
		if (r.dehors == 1 ? envoyer("ranger") : envoyer("apparaitre", "x", r.id)) agi(c.cle);
	}
	@Override protected String geste() { return "compagnon"; }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : c == GLFW.GLFW_KEY_DOWN ? COLONNES : c == GLFW.GLFW_KEY_UP ? -COLONNES : 0;
		if (pas != 0) {
			List<Case> l = filtrees();
			if (l.isEmpty()) return true;
			int i = l.indexOf(choisie()), n = i < 0 ? 0 : i + pas;
			if (n >= 0 && n < l.size()) { choisir(l.get(n)); int r = n / COLONNES; haut = Math.clamp(haut, Math.max(0, r - visibles + 1), r); }
			return true;
		}
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) { principal(); return true; }
		if (c == GLFW.GLFW_KEY_TAB) { onglet(!surFamiliers); return true; }
		return super.keyPressed(k);
	}
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		rompre();
		String s = sous();
		Case c = choisie();
		if (v != 0 && s != null && s.startsWith("robe.") && c != null) autreRobe(c, v > 0 ? -1 : 1);
		else if (vitrine.molette(v)) return true;
		else if (v != 0) haut = Math.clamp(haut - (int) Math.signum(v), 0, Math.max(0, rangees - visibles));
		return true;
	}

	// ------------------------------------------------------------------ dessin

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		Portraits.image();
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		fenetre(g, x, y, w, h, OR);
		signe(g, "collection", x + p(38), y + p(32), 24, ORCLAIR);
		int t = texte(g, tr("compagnons"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		String mot = mot();
		if (mot != null) { int reste = w - t - p(62) - p(90); droite(g, ajuste(mot, Suivi.BUT, Suivi.FIN, reste), police(mot, Suivi.BUT, Suivi.FIN, reste), x + w - p(64), y + p(32), motBien() ? VERT : REFUS); }

		// les deux onglets
		int a = p(658), oy = y + p(60), oh = p(48), ow = a / 2, by = oy + oh + p(16), bh = h - (by - y) - m;
		Suivi.rect(g, x + m, oy + oh, w - 2 * m, Suivi.trait(1), LISERE);
		for (int i = 0; i < 2; i++) {
			boolean f = i == 1, la = surFamiliers == f, sur = zone(f ? "onglet.familiers" : "onglet.montures", x + m + i * ow, oy, ow, oh, () -> onglet(f));
			List<Case> l = f ? familiers : montures;
			String n = tr(f ? "compagnons.familiers" : "compagnons.montures"), co = tr("compagnons.sur", l.stream().filter(Case::eu).count(), l.size());
			int ox = x + m + i * ow, police = la ? Suivi.GRAS : Suivi.BUT, tl = large(n, police), cl = large(co, Suivi.FIN), d = ox + (ow - tl - cl - p(12)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			texte(g, n, police, d, oy + oh / 2, la || sur ? CLAIR : DOUX);
			texte(g, co, Suivi.FIN, d + tl + p(12), oy + oh / 2, la ? ORCLAIR : PALE);
		}
		// le filtre : à moi, et les raretés qui existent ici
		int k = p(28), fx = x + w - m, fy = oy + (oh - k) / 2, q = p(22);
		for (int i = 5; i >= 0; i--) {
			int r = i, c = p(12);
			if (toutes().stream().noneMatch(z -> z.rarete == r)) continue;
			fx -= k;
			boolean la = (raretes >> i & 1) == 1, sur = zone("rarete." + i, fx, fy, k, k, () -> filtrer(() -> raretes ^= 1 << r));
			Suivi.rect(g, fx, fy, k, k, la ? Suivi.melange(RARETES[i], 0xFF0A131E, .7) : 0xFF0A131E);
			cadre(g, fx, fy, k, k, Suivi.trait(la ? 2 : 1), la ? RARETES[i] : sur ? BORD : LISERE);
			Suivi.rect(g, fx + (k - c) / 2, fy + (k - c) / 2, c, c, raretes == 0 || la ? RARETES[i] : Suivi.melange(RARETES[i], 0xFF0A131E, .55));
			fx -= p(6);
		}
		fx -= p(12);
		String mi = tr("compagnons.miens");
		int tl = large(mi, Suivi.FIN), cx = fx - tl - p(32), cy = oy + oh / 2 - q / 2;
		boolean sur = zone("miens", cx - p(6), oy + p(6), tl + p(44), oh - p(12), () -> filtrer(() -> miens = !miens));
		texte(g, mi, Suivi.FIN, fx - tl, oy + oh / 2, miens || sur ? CLAIR : DOUX);
		if (miens) Suivi.rect(g, cx, cy, q, q, 0xFF103322);
		cadre(g, cx, cy, q, q, Suivi.trait(1), miens ? VERT : BORD);
		if (miens) signe(g, "coche", cx + q / 2, oy + oh / 2, 18, VERT);

		grille(g, x + m, by, a, bh);
		fiche(g, choisie(), x + m + a + p(16), by, w - 2 * m - a - p(16), bh);
	}

	private void grille(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		panneau(g, x, y, w, h, Tera.FIN);
		List<Case> l = filtrees();
		int m = p(18), k = p(69), pas = (w - 2 * m - k) / (COLONNES - 1), saut = k + p(8), by = y + h - p(86);
		Case la = choisie();
		visibles = Math.max(1, (by - p(8) - y - m) / saut);
		rangees = (l.size() + COLONNES - 1) / COLONNES;
		haut = Math.clamp(haut, 0, Math.max(0, rangees - visibles));
		for (int i = haut * COLONNES; i < l.size() && i < (haut + visibles) * COLONNES; i++) {
			Case c = l.get(i);
			int cx = x + m + i % COLONNES * pas, cy = y + m + (i / COLONNES - haut) * saut, q = c.couleur();
			boolean sur = zone("case." + c.cle, cx, cy, k, k, () -> cliquer((surFamiliers ? "f" : "m") + c.cle, c.eu, () -> choisir(c), () -> { choisir(c); principal(); }));
			cellule(g, cx, cy, k, sur ? q : Suivi.melange(q, 0xFF0A131E, c.eu ? .3 : .78), c == la);
			if (c.secret()) centre(g, "?", GRAND, cx + k / 2, cy + k / 2, Suivi.melange(q, 0xFF0A131E, .6));
			else Portraits.dessiner(g, c.image, cx + k / 2, cy + k / 2 - p(1), 48, !c.eu);
			Suivi.rect(g, cx + p(4), cy + k - p(6), k - p(8), Suivi.trait(3), c.eu ? q : Suivi.melange(q, 0xFF0A131E, .65));
			if (dehors(c)) { cadre(g, cx, cy, k, k, Suivi.trait(2), VERT); int r = p(22); Suivi.rect(g, cx + k - r, cy, r, r, 0xFF103322); signe(g, "coche", cx + k - r / 2, cy + r / 2, 18, VERT); }
		}
		if (l.isEmpty()) centre(g, tr("compagnons.vide"), Suivi.BUT, x + w / 2, y + (by - y) / 2, PALE);
		if (rangees > visibles) {
			int th = visibles * saut - p(8), bt = Math.max(p(30), th * visibles / rangees), yy = y + m + (th - bt) * haut / (rangees - visibles);
			Suivi.rect(g, x + w - p(10), y + m, p(4), th, 0x40000000);
			Suivi.rect(g, x + w - p(10), yy, p(4), bt, LISERE);
		}
		if (la != null && la.eu && !dehors(la) && !(la.vie != null && repose(la.vie)) && novice()) centre(g, tr("double.compagnon"), Suivi.LETTRE, x + w / 2, by - p(26), PALE);
		// ce qui est dehors, toujours visible
		int bw = (w - 2 * m - p(12)) / 2;
		filet(g, x + m, by - p(8), w - 2 * m);
		Case cm = null, cf = null;
		Robe r = null;
		for (Case c : montures) for (Robe z : c.siennes) if (z.dehors > 0) { cm = c; r = z; }
		for (Case c : familiers) if (c.vie != null && c.vie.dehors) cf = c;
		boolean vueM = !surFamiliers && cm != null && cm == la && robe(cm) == r && r.dehors == 1, vueF = surFamiliers && cf != null && cf == la;
		dehors(g, x + m, by, bw, cm, r == null ? tr("compagnons.aucunemonture") : r.nom, tr(r == null ? "compagnons.repose" : r.dehors == 1 ? "compagnons.monturedehors" : "compagnons.oeufdehors"), vueM, false);
		dehors(g, x + m + bw + p(12), by, bw, cf, cf == null ? tr("compagnons.aucunfamilier") : cf.nom, tr(cf == null ? "compagnons.repose" : "compagnons.familierdehors"), vueF, true);
	}
	private static boolean dehors(Case c) { return c.vie != null ? c.vie.dehors : c.siennes.stream().anyMatch(r -> r.dehors > 0); }

	/** Le bandeau du bas : un clic y mène, son bouton le range (sauf si sa fiche, à côté, a déjà ce bouton). */
	private void dehors(GuiGraphicsExtractor g, int x, int y, int w, @Nullable Case c, String nom, String sous, boolean vue, boolean familier) {
		int h = p(68), bw = p(82), reste = w - p(76) - (c != null && !vue ? bw + p(22) : p(12));
		boolean sur = c != null && zone(familier ? "dehors.familier" : "dehors.monture", x, y, w, h, () -> { onglet(familier); miens = false; raretes = 0; robe = ""; choisir(c); });
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), c != null ? sur ? VERT : 0xFF3F8F5C : Tera.FIN);
		if (c != null) Portraits.dessiner(g, c.image, x + p(38), y + h / 2, 48, false); else signe(g, "collection", x + p(38), y + h / 2, 34, 0xFF2F4760);
		coupe(g, abrege(nom, reste), Suivi.GRAS, x + p(76), y + p(23), reste, c != null ? CLAIR : GRIS);
		coupe(g, sous, Suivi.LETTRE, x + p(76), y + p(47), reste, c != null ? VERT : PALE);
		if (c == null || vue) return;
		int bx = x + w - p(12) - bw, by = y + (h - p(34)) / 2;
		bouton(g, tr("compagnons.ranger"), null, bx, by, bw, p(34), 0, zone(familier ? "ranger.familier" : "ranger.monture", bx, by, bw, p(34), () -> { if (familier) envoyer("rentrer", "x", c.id); else envoyer("ranger"); }));
	}

	/** « Renne blanc au nez rouge » devient « Renne blanc » quand la place manque : des mots entiers, sans complément coupé en deux. */
	private static String abrege(String s, int w) {
		String q = s;
		while (large(q, Suivi.GRAS) > w && q.contains(" ")) q = q.substring(0, q.lastIndexOf(' ')).replaceFirst(" (au|aux|à|de|du|des|of|with)( .*)?$", "");
		return q;
	}

	private void fiche(GuiGraphicsExtractor g, @Nullable Case c, int x, int y, int w, int h) {
		int m = p(20), iw = w - 2 * m, ix = x + m, mi = x + w / 2;
		if (c == null) { panneau(g, x, y, w, h, Tera.FIN); return; }
		int q = c.couleur(), bh = p(50), by = y + h - bh - p(16), yy = y + p(326);
		Robe r = robe(c);
		boolean dehors = c.vie != null ? c.vie.dehors : r != null && r.dehors == 1;
		panneau(g, x, y, w, h, dehors ? 0xFF3F8F5C : Tera.FIN);
		g.fillGradient(x, y, x + w, y + p(250), 0x40000000 | q & 0xFFFFFF, q & 0xFFFFFF);
		if (c.secret()) centre(g, "?", SOMME, mi, y + p(127), Suivi.melange(q, 0xFF0A131E, .45));
		else {
			int vh = p(246);
			zone("modele", x + 1, y + 1, w - 2, vh, vitrine::saisir);
			vitrine.dessiner(g, (surFamiliers ? "f" : "m") + c.cle, surFamiliers ? 1 : 0, surFamiliers ? c.id : r != null ? r.id : c.une, x + 1, y + 1, w - 2, vh, c.eu ? 0 : Portraits.OMBRE, () -> Portraits.dessiner(g, c.image, mi, y + p(130), 220, !c.eu));
		}
		if (dehors) etiquette(g, tr("compagnons.dehors"), "coche", x + w - p(14), y + p(28), VERT, true);
		else if (r != null && r.derniere) droite(g, tr("compagnons.derniere"), Suivi.LETTRE, x + w - p(16), y + p(22), PALE);
		String nom = c.secret() ? tr("compagnons.inconnu") : r != null ? r.nom : c.nom;
		centre(g, ajuste(nom, GRAND, Suivi.GRAS, iw), police(nom, GRAND, Suivi.GRAS, iw), mi, y + p(264), c.eu ? CLAIR : DOUX);
		centre(g, tr("compagnons." + (c.normale ? "normale" : (surFamiliers ? "m" : "f") + c.rarete)), Suivi.FIN, mi, y + p(292), q);
		if (!c.eu) { inconnu(g, c, ix, yy, iw, by); bouton(g, tr("compagnons.pasatoi"), "cadenas", ix, by, iw, bh, 2, false); zone("principal", ix, by, iw, bh, this::principal); return; }
		if (c.vie != null) familier(g, c, c.vie, ix, yy, iw, q); else if (r != null) monture(g, c, r, ix, yy, iw, by, q);
		boolean non = c.vie != null && !dehors && repose(c.vie), sur = zone("principal", ix, by, iw, bh, this::principal);
		String s = dehors ? tr("compagnons.ranger") : non ? tr("compagnons.encore", duree((c.vie.repos - Echange.maintenant() + 999) / 1000)) : tr("compagnons.apparaitre");
		bouton(g, s, non ? "sablier" : null, ix, by, iw, bh, dehors ? 0 : non ? 2 : 1, sur && !non);
	}

	private void familier(GuiGraphicsExtractor g, Case c, Vie v, int x, int yy, int w, int q) {
		if (v.niveau > 0) {
			texte(g, tr("compagnons.niveau", v.niveau), Suivi.GRAS, x, yy, CLAIR);
			droite(g, v.requis == 0 ? tr("compagnons.maximum") : tr("compagnons.sur", argent(v.xp), argent(v.requis)), Suivi.FIN, x + w, yy, DOUX);
			barre(g, x, yy + p(17), w, p(10), v.requis == 0 ? 1 : v.xp / (double) v.requis, q);
		}
		for (int i = 0; i < v.bonus.size() && i < 3; i++) { Bonus b = v.bonus.get(i); bonus(g, b.texte, b.quand > 0 ? tr("compagnons.auniveau", b.quand) : "", b.quand == 0, x, yy + p(48) + i * p(27), w); }
		filet(g, x, yy + p(121), w);
		if (v.repasmax > 0) {
			int bw = p(104), reste = w - bw - p(12);
			coupe(g, tr("compagnons.repas", v.repas, v.repasmax), Suivi.FIN, x, yy + p(140), reste, CLAIR);
			String s = objet(v.prefere);
			if (!s.isEmpty()) coupe(g, tr("compagnons.prefere", s), Suivi.FIN, x, yy + p(162), reste, DOUX);
			boolean sur = zone("nourrir", x + w - bw, yy + p(133), bw, p(36), () -> envoyer("nourrir", "x", c.id));
			bouton(g, tr("compagnons.nourrir"), null, x + w - bw, yy + p(133), bw, p(36), v.mange ? 0 : 2, sur && v.mange);
		}
		filet(g, x, yy + p(180), w);
		ligne(g, tr("compagnons.ou"), c.ou, x, yy + p(198), w, CLAIR);
	}

	private void monture(GuiGraphicsExtractor g, Case c, Robe r, int x, int yy, int w, int bas, int q) {
		int z = yy + p(54);
		if (r.lien > 0) {
			texte(g, tr("compagnons.lien", r.lien), Suivi.GRAS, x, yy, CLAIR);
			droite(g, r.reste == 0 ? tr("compagnons.fort") : r.reste >= 3600 ? tr("compagnons.heures", (r.reste + 3599L) / 3600) : tr("compagnons.minutes", (r.reste + 59) / 60), Suivi.FIN, x + w, yy, DOUX);
			barre(g, x, yy + p(17), w, p(10), r.part / 1000.0, q);
		} else z = yy + p(8);
		List<Ligne> l = new ArrayList<>(r.lignes);
		l.add(new Ligne(tr("compagnons.ou"), c.ou, 0));
		int n = l.size() + (c.siennes.size() > 1 ? 1 : 0), pas = Math.min(p(38), (bas - z - p(2)) / n), i = 0;
		if (c.siennes.size() > 1) {                                              // plusieurs robes du même animal : une seule case, on les feuillette ici
			texte(g, tr("compagnons.robe"), Suivi.FIN, x, z, DOUX);
			int f = p(28), a = x + w - f, tl = large(tr("compagnons.sur", 88, 88), Suivi.BUT), b = a - p(8) - tl - f;
			fleche(g, a + f / 2, z, true, zone("robe.suivante", a, z - f / 2, f, f, () -> autreRobe(c, 1)));
			centre(g, tr("compagnons.sur", c.siennes.indexOf(r) + 1, c.siennes.size()), Suivi.BUT, a - p(4) - tl / 2, z, CLAIR);
			fleche(g, b + f / 2, z, false, zone("robe.avant", b, z - f / 2, f, f, () -> autreRobe(c, -1)));
			i++;
		}
		for (Ligne o : l) {
			int u = z + i * pas;
			if (i++ > 0) filet(g, x, u - pas / 2, w);
			ligne(g, nom(o), o.valeur, x, u, w, o.genre == 1 ? VERT : CLAIR);
		}
	}
	private static void fleche(GuiGraphicsExtractor g, int cx, int cy, boolean droite, boolean sur) {
		int n = Math.max(3, p(7));
		for (int i = 0; i < n; i++) Suivi.rect(g, droite ? cx - n / 2 + i : cx + n / 2 - i, cy - (n - i), 1, 2 * (n - i), sur ? CLAIR : SIGNE);
	}
	private String nom(Ligne o) { return o.genre == 2 ? tr("compagnons.touche", minecraft.options.keySwapOffhand.getTranslatedKeyMessage().getString().toUpperCase(java.util.Locale.ROOT)) : o.nom; }

	/** Pas encore à soi : ce qu'il apporte, et où le chercher. */
	private void inconnu(GuiGraphicsExtractor g, Case c, int x, int yy, int w, int bas) {
		int z = yy + p(6);
		if (c.secret()) { for (String s : Suivi.couper(tr(surFamiliers ? "compagnons.secretf" : "compagnons.secretm"), Suivi.FIN, w, 3)) { centre(g, s, Suivi.FIN, x + w / 2, z + p(12), DOUX); z += p(26); } return; }
		boolean bonus = c.vie != null && !c.vie.bonus.isEmpty();
		if (bonus || !c.lignes.isEmpty()) {
			partie(g, tr(bonus ? "compagnons.sesbonus" : "compagnons.allure"), x, z, w);
			z += p(32);
			if (bonus) for (Bonus b : c.vie.bonus) { bonus(g, b.texte, "", false, x, z, w); z += p(28); }
			else for (Ligne o : c.lignes) { ligne(g, nom(o), o.valeur, x, z, w, DOUX); z += p(28); }
			z += p(14);
		}
		partie(g, tr("compagnons.ou"), x, z, w);
		z += p(32);
		for (String s : Suivi.couper(c.loin.isEmpty() ? c.ou : c.loin, Suivi.FIN, w, Math.clamp((bas - z) / p(26), 1, 3))) { texte(g, s, Suivi.FIN, x, z, DOUX); z += p(26); }
	}

	private static void bonus(GuiGraphicsExtractor g, String s, String quand, boolean oui, int x, int y, int w) {
		signe(g, oui ? "coche" : "cadenas", x + p(10), y, 18, oui ? VERT : GRIS);
		int reste = w - p(30) - (quand.isEmpty() ? 0 : large(quand, Suivi.FIN) + p(10)), un = oui ? Suivi.GRAS : Suivi.BUT;
		texte(g, ajuste(s, un, Suivi.FIN, reste), police(s, un, Suivi.FIN, reste), x + p(30), y, oui ? CLAIR : GRIS);
		if (!quand.isEmpty()) droite(g, quand, Suivi.FIN, x + w, y, GRIS);
	}
	private static void ligne(GuiGraphicsExtractor g, String nom, String valeur, int x, int y, int w, int c) {
		int reste = w - texte(g, nom, Suivi.FIN, x, y, DOUX) - p(8);
		droite(g, ajuste(valeur, Suivi.BUT, Suivi.LETTRE, reste), police(valeur, Suivi.BUT, Suivi.LETTRE, reste), x + w, y, c);
	}
	/** La police voulue si le texte tient, sinon la petite ; et le texte, coupé s'il ne tient toujours pas. */
	private static int police(String s, int voulue, int petite, int w) { return large(s, voulue) <= w ? voulue : petite; }
	private static String ajuste(String s, int voulue, int petite, int w) { if (large(s, voulue) <= w) return s; List<String> l = Suivi.couper(s, petite, w, 1); return l.isEmpty() ? s : l.get(0); }

	private static String objet(String id) {
		Identifier i = id.isEmpty() ? null : Identifier.tryParse(id);
		if (i == null || !BuiltInRegistries.ITEM.containsKey(i)) return "";
		String s = new ItemStack(BuiltInRegistries.ITEM.getValue(i)).getHoverName().getString();
		return s.isEmpty() ? s : Character.toLowerCase(s.charAt(0)) + s.substring(1);
	}
	private static String duree(long s) { return s >= 60 ? s / 60 + " min " + String.format("%02d", s % 60) + " s" : s + " s"; }
}
