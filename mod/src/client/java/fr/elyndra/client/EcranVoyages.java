package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Le Maître de Voyage : la carte à gauche, la destination choisie et la liste à droite. Serveur : ElyndraVilles, VoyagesMod.
 * Il envoie les destinations sans dire où elles sont : on place celles que la carte (CarteDonnees) montre déjà à tout le monde. Les autres restent dans la liste, sans point.
 * On ne renvoie que le numéro de la destination et le dernier jeton reçu ; tout est revérifié là-bas.
 */
final class EcranVoyages extends EcranMenu {
	private static final int L = 1280, H = 800, OUVERTE = 0, QUETE = 1, GUERRE = 2, PAUVRE = 3, LIEU = 2, ROUGE = 0xFFFF7A5E, BRIQUE = 0xFF7A3B30;
	/** Pixels par bloc : au plus près, au plus loin. Et le plus de morceaux de terrain à la fois : au-delà, le parchemin reste vierge. */
	private static final double PRES = 4, LOIN = .02;
	private static final int MORCEAUX = 48;
	private static final String[] FILTRES = { "tout", "miennes", "villes", "lieux" };

	/** genre : 0 une ville à moi, 1 une autre ville, 2 un lieu. x, z : seulement pour mes villes. */
	private record Dest(int i, int genre, int etat, String nom, String sous, String quete, int ville, String cle, String icone, int habitants, long distance, int duree, double prix, boolean guerre, int @Nullable [] place) {}
	private record Depart(String nom, int ville, String cle, int x, int z) {}
	private record Tarif(double base, double cent, double max, int vols, int places, boolean poser) {}
	private record Point(double x, double z, String icone) {}

	private Depart depart = new Depart("", 0, "", 0, 0);
	private Tarif tarif = new Tarif(0, 0, 0, 0, 0, false);
	private List<Dest> l = List.of();
	private int jeton, choisi = -1;
	private double bourse;
	private long attente, neuve;

	private int filtre, defil;
	private String cherche = "";
	private boolean champ;

	private double cx, cz, ech = .5, cxCible, czCible, echCible = .5, prisX, prisZ, prisMx, prisMy;
	private boolean tire, cadree;
	private long image;
	private int gx, gy, gw, gh, lx, ly, lw, lh;
	private final Map<Integer, Point> places = new HashMap<>();
	private int placesDe = -1;

	private final Decors decor = new Decors();

	EcranVoyages(JsonObject d) { super("voyages", d); lire(d); }

	// ------------------------------------------------------------------ données

	private static double somme(double n) { if (!(n >= 0 && n <= 1e12)) throw new IllegalStateException("somme " + n); return n; }
	private static double reel(JsonObject o, String k) { return somme(o.get(k).getAsDouble()); }
	private static String modele(String s) { if (!s.isEmpty() && !s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new IllegalStateException("modèle"); return s; }
	private static final int BORD_MONDE = 30_000_000;

	@Override
	void lire(JsonObject d) {
		int j = nombre(d, "j", 1, Integer.MAX_VALUE);
		Depart p = new Depart(mot(d, "n", 100), nombre(d, "v", 0, Integer.MAX_VALUE), mot(d, "k", 60), nombre(d, "x", -BORD_MONDE, BORD_MONDE), nombre(d, "z", -BORD_MONDE, BORD_MONDE));
		Tarif r = new Tarif(reel(d, "base"), reel(d, "cent"), reel(d, "max"), nombre(d, "vols", 0, 99_999), nombre(d, "places", 0, 99_999), oui(d, "poser"));
		double b = reel(d, "bourse");
		List<Dest> n = new ArrayList<>();
		for (JsonElement e : liste(d, "l", 400)) n.add(dest(e.getAsJsonObject()));
		n.sort(java.util.Comparator.comparingInt(x -> x.etat == QUETE ? 3 : x.genre == 0 ? 0 : x.genre == LIEU ? 1 : 2));       // ses villes, les lieux, les autres villes ; le serveur les a déjà mises de la plus proche à la plus lointaine
		String non = mot(d, "non", 20);
		if (!List.of("", "fini", "prix", "change", "argent", "refus").contains(non)) throw new IllegalStateException("non");
		Dest avant = choisie();
		jeton = j; depart = p; tarif = r; bourse = b; l = List.copyOf(n);
		attente = 0;
		placesDe = -1;
		if (choisie() == null) { choisi = premiere(); cadree = false; if (avant != null) neuve = Echange.maintenant(); }       // celle qu'il regardait n'est plus là : un clic déjà parti ne vise pas la suivante
		else if (avant != null && (avant.prix != choisie().prix || !avant.nom.equals(choisie().nom))) neuve = Echange.maintenant();
		if (filtre > 0 && l.stream().noneMatch(x -> garde(x, filtre))) filtre = 0;
		if (!non.isEmpty() && !non.equals("refus")) dire(v("non." + non), false);
	}
	private static Dest dest(JsonObject o) {
		int etat = nombre(o, "etat", 0, 3), g = nombre(o, "g", 0, 2), i = nombre(o, "i", 1, Integer.MAX_VALUE);
		if (etat == QUETE) return new Dest(i, g, etat, "???", "", mot(o, "q", 120), 0, "", "", 0, 0, 0, 0, false, null);
		return new Dest(i, g, etat, mot(o, "n", 100), mot(o, "s", 200), "", nombre(o, "v", 0, Integer.MAX_VALUE, 0), mot(o, "k", 60), modele(mot(o, "c", 100)), nombre(o, "h", 0, 99_999, 0), somme(o, "d"), nombre(o, "t", 0, 99_999), reel(o, "p"), oui(o, "guerre"),
			o.has("x") ? new int[] { nombre(o, "x", -BORD_MONDE, BORD_MONDE), nombre(o, "z", -BORD_MONDE, BORD_MONDE) } : null);
	}
	private @Nullable Dest choisie() { for (Dest d : l) if (d.i == choisi) return d; return null; }
	/** À l'ouverture : sa ville, sinon la première où l'on peut aller. */
	private int premiere() {
		for (Dest d : l) if (d.genre == 0) return d.i;
		for (Dest d : l) if (d.etat == OUVERTE) return d.i;
		return l.isEmpty() ? -1 : l.get(0).i;
	}

	private static String v(String k, Object... a) { return tr("voyages." + k, a); }
	private static String plat(String s) { return Normalizer.normalize(s.toLowerCase(Locale.ROOT).replace("œ", "oe"), Normalizer.Form.NFD).replaceAll("\\p{M}", "").strip(); }

	/** Où elle est, d'après la carte de tout le monde (et ce qu'on sait de ses propres villes). Nul : pas sur la carte. */
	private @Nullable Point ou(Dest d) {
		if (placesDe != CarteDonnees.version) {
			placesDe = CarteDonnees.version;
			places.clear();
			Map<String, CarteDonnees.Point> cles = new HashMap<>(), noms = new HashMap<>();
			if (!CarteDonnees.monde().isEmpty()) for (CarteDonnees.Point p : CarteDonnees.lieux()) if (p.monde().equals(CarteDonnees.monde())) {
				cles.put(p.cle(), p);
				if (p.genre() == CarteDonnees.Genre.LIEU) noms.putIfAbsent(plat(p.nom()), p);
			}
			for (Dest x : l) {
				if (x.etat == QUETE) continue;
				CarteDonnees.Point p = x.genre != LIEU ? cles.get("l:ville:" + x.ville) : cles.getOrDefault("l:" + x.cle, noms.get(plat(x.nom)));      // un lieu ajouté par l'équipe : reconnu à son nom
				if (x.place != null) places.put(x.i, new Point(x.place[0] + .5, x.place[1] + .5, ""));
				else if (p != null) places.put(x.i, new Point(p.x(), p.z(), p.icone()));
			}
		}
		return places.get(d.i);
	}

	// ------------------------------------------------------------------ gestes

	private void choisir(Dest d) {
		champ = false;
		if (d.i != choisi) { Echange.clic(1.1F); taire(); neuve = 0; }
		choisi = d.i;
		Point p = ou(d);
		if (p == null || gw == 0) return;
		double x = (p.x - cxCible) * niveau(echCible), z = (p.z - czCible) * niveau(echCible);
		if (Math.abs(x) > gw * .42 || Math.abs(z) > gh * .4) cadrer(List.of(p));
	}
	private void partir() {
		Dest d = choisie();
		if (d == null || Echange.maintenant() < attente || Echange.maintenant() - neuve < 700) return;
		if (d.etat != OUVERTE) { Echange.clic(.6F); return; }
		if (!demander("partir", "i", String.valueOf(d.i), "j", String.valueOf(jeton))) return;
		attente = Echange.maintenant() + 2500;
		decor.moment();
		Echange.clic(1.2F);
	}
	private boolean garde(Dest d, int f) { return f == 0 || f == 1 && d.genre == 0 || f == 2 && d.genre != LIEU || f == 3 && d.genre == LIEU; }
	private List<Dest> visibles() {
		String q = plat(cherche);
		return l.stream().filter(d -> garde(d, filtre) && (q.isEmpty() || plat(d.nom).contains(q))).toList();
	}
	private void avancer(int sens) {
		List<Dest> r = visibles();
		if (r.isEmpty()) return;
		int n = 0;
		while (n < r.size() && r.get(n).i != choisi) n++;
		n = n == r.size() ? 0 : Math.clamp(n + sens, 0, r.size() - 1);
		choisir(r.get(n));
		int vues = Math.max(1, (lh + p(7)) / rang());
		if (n < defil) defil = n; else if (n >= defil + vues) defil = n - vues + 1;
	}

	@Override protected boolean ecrit() { return champ; }
	@Override
	public boolean charTyped(CharacterEvent c) {
		if (champ && c.isAllowedChatCharacter() && c.codepoint() != '§' && cherche.length() < 24) { cherche += c.codepointAsString(); defil = 0; }
		return true;
	}
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (champ) {
			if (c == GLFW.GLFW_KEY_ESCAPE) { champ = false; cherche = ""; }
			else if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) champ = false;
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !cherche.isEmpty()) { cherche = cherche.substring(0, cherche.offsetByCodePoints(cherche.length(), -1)); defil = 0; }
			return true;
		}
		if (c == GLFW.GLFW_KEY_DOWN || c == GLFW.GLFW_KEY_UP) { avancer(c == GLFW.GLFW_KEY_DOWN ? 1 : -1); return true; }
		return super.keyPressed(k);
	}
	@Override boolean ailleurs() {
		champ = false;
		if (dessus(gx, gy, gw, gh)) prendre();
		return true;
	}
	private void prendre() { tire = true; prisX = cx; prisZ = cz; prisMx = mx; prisMy = my; }
	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (!tire) return true;
		double x = e.x() * Polices.echelle(), y = e.y() * Polices.echelle();
		cx = cxCible = Math.clamp(prisX - (x - prisMx) / niveau(ech), -BORD_MONDE, BORD_MONDE);
		cz = czCible = Math.clamp(prisZ - (y - prisMy) / niveau(ech), -BORD_MONDE, BORD_MONDE);
		return true;
	}
	@Override public boolean mouseReleased(MouseButtonEvent e) { tire = false; return super.mouseReleased(e); }
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v == 0) return true;
		if (dessus(gx, gy, gw, gh)) {
			double a = mx - gx - gw / 2.0, b = my - gy - gh / 2.0, px = cxCible + a / niveau(echCible), pz = czCible + b / niveau(echCible);
			echCible = Math.clamp(echCible * Math.pow(1.22, Math.clamp(v, -6, 6)), LOIN, PRES);
			cxCible = px - a / niveau(echCible);                              // l'endroit sous la souris y reste
			czCible = pz - b / niveau(echCible);
			if (tire) { cx = cxCible; cz = czCible; ech = echCible; prendre(); }
		} else defil += v > 0 ? -1 : 1;
		return true;
	}

	// ------------------------------------------------------------------ la vue de la carte

	private static double niveau(double ech) { return ech * CarteFormes.k(); }
	private double px(double x) { return gx + gw / 2.0 + (x - cx) * niveau(ech); }
	private double py(double z) { return gy + gh / 2.0 + (z - cz) * niveau(ech); }
	/** Le départ et ces points tiennent dans la vue. */
	private void cadrer(Iterable<Point> avec) {
		double x0 = depart.x, x1 = x0, z0 = depart.z, z1 = z0;
		for (Point p : avec) { x0 = Math.min(x0, p.x); x1 = Math.max(x1, p.x); z0 = Math.min(z0, p.z); z1 = Math.max(z1, p.z); }
		cxCible = (x0 + x1) / 2;
		czCible = (z0 + z1) / 2;
		echCible = Math.clamp(Math.min((gw - p(190)) / Math.max(1, x1 - x0), (gh - p(150)) / Math.max(1, z1 - z0)) / CarteFormes.k(), LOIN, 1.2);
	}
	private void toutVoir() {
		for (Dest d : l) ou(d);
		// de la plus proche à la plus lointaine : tant que le terrain se dessine encore. Le reste est à portée de souris.
		List<Point> r = new ArrayList<>(places.values()), n = new ArrayList<>();
		r.sort(java.util.Comparator.comparingDouble(q -> Math.hypot(q.x - depart.x, q.z - depart.z)));
		cadrer(n);
		for (Point q : r) {
			double a = cxCible, b = czCible, c = echCible;
			n.add(q);
			cadrer(n);
			if (n.size() > 1 && morceaux(echCible) > MORCEAUX) { cxCible = a; czCible = b; echCible = c; break; }
		}
	}
	private int morceaux(double ech) { double t = 512 * niveau(ech); return (int) Math.min(99_999, (gw / t + 1) * (gh / t + 1)); }
	private void glisser() {
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(.1, (t - image) / 1e9), u = 1 - Math.exp(-dt * 11);
		image = t;
		if (!cadree) { cadree = true; toutVoir(); Dest d = choisie(); Point q = d == null ? null : ou(d); if (q != null && (Math.abs(q.x - cxCible) * niveau(echCible) > gw / 2.0 - p(30) || Math.abs(q.z - czCible) * niveau(echCible) > gh / 2.0 - p(30))) cadrer(List.of(q)); cx = cxCible; cz = czCible; ech = echCible; }
		if (tire) return;
		ech *= Math.pow(echCible / ech, u);
		cx += (cxCible - cx) * u;
		cz += (czCible - cz) * u;
	}

	// ------------------------------------------------------------------ dessin

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(20)), m = p(20), e = p(16), my2 = y + p(32);
		CarteTerrain.tour();
		fenetre(g, x, y, w, h, Decors.VENT);
		decor.voyages(g, x, y + p(60), w, y + h);
		signe(g, "carte", x + p(38), my2, 24, ORCLAIR);
		int t = texte(g, tr("voyages"), GRAND, x + p(62), my2, Tera.TITRE);
		signe(g, "croix", x + w - p(30), my2, 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		int bl = EcranEtal.sommeDroite(g, EcranEtal.pieces(bourse), Suivi.GRAS, x + w - p(66), my2, ORCLAIR);
		coupe(g, v("depuis", depart.nom), Suivi.BUT, x + p(62) + t + p(20), my2 + p(1), w - p(62) - t - p(110) - bl, DOUX);

		int cy = y + p(64), ch = h - p(64) - p(46), b = p(452), a = w - 2 * m - e - b, xb = x + m + a + e;
		gx = x + m + p(10); gy = cy + p(10); gw = a - p(20); gh = ch - p(20);
		panneau(g, x + m, cy, a, ch, FIN);
		carte(g);
		int hf = p(310);
		fiche(g, xb, cy, b, hf);
		liste(g, xb, cy + hf + e, b, ch - hf - e);

		String s = mot();
		int pied = y + h - p(23);
		String vols = tarif.places > 0 && tarif.vols > 0 ? v("envol", tarif.vols, tarif.places) : "";
		int vl = vols.isEmpty() ? 0 : large(vols, Suivi.FIN) + p(20);
		if (s != null) coupe(g, s, Suivi.GRAS, x + m, pied, w - 2 * m - vl, motBien() ? VERT : REFUS);
		else coupe(g, v("tarif", EcranEtal.prix(tarif.base), EcranEtal.prix(tarif.cent), EcranEtal.prix(tarif.max)), Suivi.FIN, x + m, pied, w - 2 * m - vl, PALE);
		if (vl > 0) droite(g, vols, Suivi.FIN, x + w - m, pied, tarif.vols >= tarif.places ? REFUS : PALE);
	}

	// ---- la carte

	private void carte(GuiGraphicsExtractor g) {
		glisser();
		boolean papier = Reglages.oui("carte_parchemin", true);                // comme sur la grande carte
		String monde = CarteDonnees.monde();
		Suivi.rect(g, gx, gy, gw, gh, papier ? CarteEcran.VIERGE : 0xFF101B26);
		g.enableScissor(gx, gy, gx + gw, gy + gh);
		double n = niveau(ech), dl = gw / 2.0 / n, dh = gh / 2.0 / n;
		if (!monde.isEmpty() && morceaux(ech) <= MORCEAUX + 14) {
			int mip = 0;
			while (mip < 3 && n * 2 * (1 << mip) < .75) mip++;
			for (int j = tuile(cz - dh); j <= tuile(cz + dh); j++) for (int i = tuile(cx - dl); i <= tuile(cx + dl); i++) {
				Identifier id = CarteTerrain.texture(monde, i, j, papier ? CarteTerrain.PARCHEMIN : CarteTerrain.VRAI, mip);
				if (id == null) continue;
				int a = (int) Math.round(px(i * 512.0)), b = (int) Math.round(py(j * 512.0)), c = (int) Math.round(px(i * 512.0 + 512)) - a, h = (int) Math.round(py(j * 512.0 + 512)) - b, o = CarteTerrain.COTE >> mip;
				g.blit(RenderPipelines.GUI_TEXTURED, id, a, b, 0, 0, c, h, o, o, o, o, 0xFFFFFFFF);
			}
		}
		// l'ombre des bords
		int o = p(70), c = papier ? 0x603B2410 : 0x70060B12, z = c & 0xFFFFFF;
		g.fillGradient(gx, gy, gx + gw, gy + o, c, z);
		g.fillGradient(gx, gy + gh - o, gx + gw, gy + gh, z, c);
		decor.nuages(g, gx, gy, gw, gh, papier);
		points(g);
		g.disableScissor();
		int t = Suivi.trait(papier ? 5 : 1);
		cadre(g, gx, gy, gw, gh, t, papier ? 0xFF3B2410 : LISERE);
		if (papier) cadre(g, gx + t, gy + t, gw - 2 * t, gh - 2 * t, Suivi.trait(2), 0xFFA77C3E);

		int k = p(36), bx = gx + gw - p(16) - k, by = gy + p(16);
		String[] s = { "plus", "moins", "tout" };
		Runnable[] r = { () -> zoomer(1.5), () -> zoomer(1 / 1.5), () -> { Echange.clic(1); toutVoir(); } };
		for (int i = 0; i < 3; i++) {
			int yy = by + i * (k + p(6));
			boolean la = zone("carte." + s[i], bx, yy, k, k, r[i]);
			Suivi.rect(g, bx, yy, k, k, 0xD8060B12);
			cadre(g, bx, yy, k, k, Suivi.trait(1), la ? CLAIR : LISERE);
			if (i == 2) signe(g, "carte", bx + k / 2, yy + k / 2, 18, la ? CLAIR : SIGNE);
			else { int q = p(14), f = Suivi.trait(2), coul = la ? CLAIR : SIGNE; Suivi.rect(g, bx + (k - q) / 2, yy + (k - f) / 2, q, f, coul); if (i == 0) Suivi.rect(g, bx + (k - f) / 2, yy + (k - q) / 2, f, q, coul); }
		}
		String souci = CarteDonnees.mondes().isEmpty() || monde.isEmpty() ? v("sanscarte") : "";
		if (!souci.isEmpty()) {
			int q = large(souci, Suivi.BUT), yy = gy + gh - p(56), xx = gx + (gw - q) / 2 - p(16);
			Suivi.rect(g, xx, yy, q + p(32), p(36), 0xD8060B12);
			cadre(g, xx, yy, q + p(32), p(36), Suivi.trait(1), LISERE);
			centre(g, souci, Suivi.BUT, gx + gw / 2, yy + p(18), DOUX);
		}
	}
	private void zoomer(double k) { Echange.clic(1); echCible = Math.clamp(echCible * k, LOIN, PRES); }
	private static int tuile(double b) { return (int) Math.floor(b / 512); }

	private void points(GuiGraphicsExtractor g) {
		double ox = px(depart.x + .5), oy = py(depart.z + .5);
		Dest choix = choisie();
		Point la = choix == null ? null : ou(choix);
		if (la != null) route(g, ox, oy, px(la.x), py(la.z), choix.etat == OUVERTE);
		List<double[]> pris = new ArrayList<>();
		List<Dest> ordre = new ArrayList<>();
		if (la != null) ordre.add(choix);
		for (Dest d : l) if (d != choix && ou(d) != null) ordre.add(d);
		int r = p(17);
		pris.add(new double[] { ox - r, oy - r, ox + r, oy + r });
		List<Dest> mis = new ArrayList<>();
		boolean nomme = false;
		for (Dest d : ordre) {
			Point q = ou(d);
			double x = px(q.x), y = py(q.z);
			int a = p(d.genre == LIEU ? 26 : 16), b = p(d.genre == LIEU ? 27 : 21);
			if (x < gx - a || y < gy - b || x > gx + gw + a || y > gy + gh + b) continue;
			double[] c = { x - a, y - b, x + a, y + b };
			if (d != choix && !CarteEcran.libre(pris, c, .3)) continue;
			pris.add(c);
			mis.add(d);
		}
		for (int i = mis.size() - 1; i >= 0; i--) point(g, mis.get(i), mis.get(i) == choix);
		// le départ
		double t = Echange.maintenant() % 1800 / 1800.0;
		for (int i = 0; i < 2; i++) { int q = i == 0 ? (int) (p(10) + p(22) * t) : p(9); losange(g, (int) ox, (int) oy, q, i == 0 ? (int) (0x90 * (1 - t)) << 24 | 0xFFE7B0 : 0xFF0A1622); }
		losange(g, (int) ox, (int) oy, p(6), ORCLAIR);
		pris.add(new double[] { gx + gw - p(58), gy, gx + gw, gy + p(146) });                       // les noms ne passent pas sous les boutons
		for (Dest d : mis) {                                                    // celle qu'on regarde est la première, puis le départ
			if (d != choix && !nomme) { nomme = true; nom(g, depart.nom, (int) ox, (int) oy, p(18), pris, 1, false); }
			Point q = ou(d);
			nom(g, d.nom, (int) px(q.x), (int) py(q.z), p(d.genre == LIEU ? 29 : 24), pris, d == choix ? 2 : 0, d.etat == GUERRE);
		}
		if (!nomme) nom(g, depart.nom, (int) ox, (int) oy, p(18), pris, 1, false);
	}
	private static void losange(GuiGraphicsExtractor g, int x, int y, int r, int c) { for (int i = -r; i <= r; i++) { int q = r - Math.abs(i); g.fill(x - q, y + i, x + q + 1, y + i + 1, c); } }
	/** La route du destrier : un arc de pointillés qui avancent. */
	private static void route(GuiGraphicsExtractor g, double x0, double y0, double x1, double y1, boolean oui) {
		double d = Math.hypot(x1 - x0, y1 - y0);
		if (d < p(30)) return;
		double h = Math.min(d * .22, p(90)), mx = (x0 + x1) / 2, my = (y0 + y1) / 2 - h, pas = p(15), dec = oui ? Echange.maintenant() % 900 / 900.0 : 0;
		int n = (int) Math.min(400, d * 1.08 / pas), k = p(3);
		for (int i = 0; i < n; i++) {
			double t = (i + dec) / n, u = 1 - t, x = u * u * x0 + 2 * u * t * mx + t * t * x1, y = u * u * y0 + 2 * u * t * my + t * t * y1;
			losange(g, (int) x, (int) y, k + Suivi.trait(2), 0xC00A1622);
			losange(g, (int) x, (int) y, k, oui ? ORCLAIR : 0xFFFFB4A0);
		}
	}
	private void point(GuiGraphicsExtractor g, Dest d, boolean choix) {
		Point q = ou(d);
		int x = (int) Math.round(px(q.x)), y = (int) Math.round(py(q.z)), a = p(d.genre == LIEU ? 26 : 16), b = p(d.genre == LIEU ? 27 : 21);
		int zx = Math.max(gx, x - a), zy = Math.max(gy, y - b), zw = Math.min(gx + gw, x + a) - zx, zh = Math.min(gy + gh, y + b) - zy;
		boolean la = zw > 0 && zh > 0 && zone("point." + d.i, zx, zy, zw, zh, () -> choisir(d));
		if (choix || la) for (int i = 3; i >= 1; i--) losange(g, x, y, b + p(5) * i, choix ? 0x30FFE7B0 : 0x20FFFFFF);
		dessinDe(g, d, q, x, y, false);
		if (d.guerre || d.etat == GUERRE) { int k = p(24); Suivi.rect(g, x + a - k / 2, y - b - p(4), k, k, 0xF0501812); cadre(g, x + a - k / 2, y - b - p(4), k, k, Suivi.trait(1), ROUGE); signe(g, "epees", x + a, y - b - p(4) + k / 2, 18, 0xFFFFC9B8); }
	}
	/** Sa bannière, l'icône que la carte lui donne, ou l'objet choisi par l'équipe. */
	private void dessinDe(GuiGraphicsExtractor g, Dest d, @Nullable Point q, int cx, int cy, boolean grand) {
		if (d.etat == QUETE) { signe(g, "cadenas", cx, cy, grand ? 34 : 18, GRIS); return; }
		if (d.genre != LIEU) { Blason.dessiner(g, d.ville, cx - p(grand ? 28 : 14), cy - p(grand ? 40 : 20), grand); return; }
		String i = q == null ? "" : q.icone;
		if (!i.isEmpty()) CarteDessin.pxIcone(g, i, cx, cy, grand ? CarteDessin.facteur(2.5) : p(48) / 26.0, 255);
		else Dessins.objet(g, d.icone.isEmpty() ? "elyndra:vl_voyage_staff" : d.icone, cx, cy, grand ? 64 : 40, false);
	}
	/** Son nom sur une plaque, dessous, ou dessus s'il y a mieux la place. fort : 1 le départ, 2 celle qu'on regarde, toujours nommée ; les autres seulement s'il y a la place. */
	private void nom(GuiGraphicsExtractor g, String s, int x, int y, int ecart, List<double[]> pris, int fort, boolean rouge) {
		if (x < gx || y < gy || x > gx + gw || y > gy + gh) return;
		List<String> q = Suivi.couper(s, Suivi.FIN, p(200), 1);
		if (q.isEmpty()) return;
		int w = large(q.get(0), Suivi.FIN) + p(18), h = p(26), a = Math.clamp(x - w / 2, gx + p(10), Math.max(gx + p(10), gx + gw - p(10) - w));
		double[] bas = { a, y + ecart, a + w, y + ecart + h }, haut = { a, y - ecart - h, a + w, y - ecart }, r = CarteEcran.libre(pris, bas, 0) && bas[3] < gy + gh - p(8) ? bas : CarteEcran.libre(pris, haut, 0) && haut[1] > gy + p(8) ? haut : fort == 2 ? bas : null;
		if (r == null) return;
		pris.add(r);
		Suivi.rect(g, a, (int) r[1], w, h, fort == 2 ? 0xF2382A10 : 0xE0070D15);
		cadre(g, a, (int) r[1], w, h, Suivi.trait(fort == 2 ? 2 : 1), fort == 2 ? OR : rouge ? BRIQUE : fort == 1 ? 0xFF8A6D30 : LISERE);
		texte(g, q.get(0), Suivi.FIN, a + p(9), (int) r[1] + h / 2, fort > 0 ? ORCLAIR : rouge ? REFUS : CLAIR);
	}

	// ---- la destination choisie

	private static String distance(long d) { return v(d == 1 ? "bloc" : "blocs", argent(d)); }
	private static String duree(int s) { return s < 90 ? v("secondes", s) : v("minutes", (s + 30) / 60); }
	private static String prixDe(Dest d) { return d.prix <= 0 ? v("gratuit") : EcranEtal.pieces(d.prix); }
	private static void ligne(GuiGraphicsExtractor g, String a, String b, int x, int milieu, int w, int c) { int q = texte(g, a, Suivi.BUT, x, milieu, DOUX); for (String s : Suivi.couper(b, Suivi.GRAS, w - q - p(12), 1)) droite(g, s, Suivi.GRAS, x + w, milieu, c); }

	private void fiche(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Dest d = choisie();
		int n = p(20), i = w - 2 * n;
		if (d == null) {
			panneau(g, x, y, w, h, FIN);
			signe(g, "carte", x + w / 2, y + h / 2 - p(50), 34, SIGNE);
			centre(g, v("aucune"), GRAND, x + w / 2, y + h / 2 + p(2), CLAIR);
			int yy = y + h / 2 + p(40);
			for (String s : Suivi.couper(v("aucune2"), Suivi.FIN, i, 2)) { centre(g, s, Suivi.FIN, x + w / 2, yy, DOUX); yy += p(25); }
			return;
		}
		boolean ok = d.etat == OUVERTE, guerre = d.etat == GUERRE;
		int teinte = guerre ? 0xD8503C : ok || d.etat == PAUVRE ? 0xE0B85C : 0x4D86B4;
		panneau(g, x, y, w, h, guerre ? BRIQUE : ok ? 0xFF8A6D30 : FIN);
		g.fillGradient(x, y, x + w, y + p(110), 0x30000000 | teinte, teinte);
		dessinDe(g, d, ou(d), x + n + p(32), y + p(58), true);
		int tx = x + n + p(82), tw = w - n - p(82) - n;
		String s = d.nom;
		int police = large(s, GRAND) <= tw ? GRAND : Suivi.GRAS;
		for (String q : police == GRAND ? List.of(s) : Suivi.couper(s, Suivi.GRAS, tw, 1)) texte(g, q, police, tx, y + p(40), Tera.TITRE);
		String sous = d.etat == QUETE ? v("inconnue") : d.genre == LIEU ? d.sous : d.genre == 0 ? v("taville") + ", " + habitants(d) : v("ville") + ", " + habitants(d);
		int yy = y + p(70);
		for (String q : Suivi.couper(sous, Suivi.FIN, tw, 2)) { texte(g, q, Suivi.FIN, tx, yy, d.genre == 0 ? VERT : DOUX); yy += p(22); }

		int by = y + h - p(18) - p(50), ly = y + p(132), pas = p(30);
		filet(g, x + n, y + p(113), i);
		if (d.etat == QUETE) {
			yy = ly + p(6);
			for (String q : Suivi.couper(d.quete.isEmpty() ? v("secrete") : v("quete", d.quete), Suivi.BUT, i, 3)) { texte(g, q, Suivi.BUT, x + n, yy, ORANGE); yy += p(28); }
		} else {
			ligne(g, v("distance"), distance(d.distance), x + n, ly, i, CLAIR);
			ligne(g, v("duree"), duree(d.duree), x + n, ly + pas, i, CLAIR);
			ligne(g, v("prix"), prixDe(d), x + n, ly + 2 * pas, i, d.prix <= 0 ? VERT : d.etat == PAUVRE ? REFUS : ORCLAIR);
			String c = guerre ? v("enguerre") : d.etat == PAUVRE ? v("manque", EcranEtal.pieces(Math.max(1, Math.ceil(d.prix - bourse)))) : tarif.places > 0 && tarif.vols >= tarif.places ? v("plein") : d.guerre ? v("guerre") : tarif.poser ? v("poser") : ou(d) == null && !CarteDonnees.monde().isEmpty() ? v("horscarte") : "";
			for (String q : Suivi.couper(c, Suivi.FIN, i, 1)) texte(g, q, Suivi.FIN, x + n, ly + 3 * pas, guerre || d.etat == PAUVRE ? REFUS : d.guerre || c.equals(v("plein")) ? ORANGE : PALE);
		}
		boolean attend = Echange.maintenant() < attente;
		String b = attend ? v("attend") : d.etat == QUETE ? v("ferme") : guerre ? v("pasdevol") : d.etat == PAUVRE ? v("pasassez") : v("partir");
		boolean la = zone("partir", x + n, by, i, p(50), this::partir);
		bouton(g, b, ok && !attend ? "vers" : d.etat == QUETE ? "cadenas" : guerre ? "epees" : null, x + n, by, i, p(50), ok && !attend ? 1 : 2, la && ok && !attend);
	}
	private static String habitants(Dest d) { return v(d.habitants > 1 ? "habitants" : "habitant", d.habitants); }

	// ---- la liste

	private static int rang() { return p(43); }
	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int n = p(14), i = w - 2 * n, fy = y + p(12), fh = p(34);
		panneau(g, x, y, w, h, FIN);
		List<Integer> f = new ArrayList<>(List.of(0));
		for (int k = 1; k < 4; k++) { int q = k; long c = l.stream().filter(d -> garde(d, q)).count(); if (c > 0 && c < l.size()) f.add(k); }
		if (f.size() > 1) {
			int fx = x + n, e = p(6), large = 0;
			for (int k : f) large += large(v("f." + FILTRES[k]), Suivi.FIN);
			int plus = Math.max(0, (i - (f.size() - 1) * e - large) / (2 * f.size()));
			for (int k : f) {
				String s = v("f." + FILTRES[k]);
				int fw = k == f.get(f.size() - 1) ? x + n + i - fx : large(s, Suivi.FIN) + 2 * plus;
				boolean ici = filtre == k, la = zone("filtre." + k, fx, fy, fw, fh, () -> { Echange.clic(1.1F); champ = false; filtre = k; defil = 0; });
				g.fillGradient(fx, fy, fx + fw, fy + fh, ici ? 0xFF3A2F18 : la ? 0xFF1A2C3F : 0xFF0E1927, ici ? 0xFF1B170E : 0xFF0A131E);
				cadre(g, fx, fy, fw, fh, Suivi.trait(ici ? 2 : 1), ici ? OR : la ? BORD : LISERE);
				centre(g, s, Suivi.FIN, fx + fw / 2, fy + fh / 2, ici ? ORCLAIR : la ? CLAIR : DOUX);
				fx += fw + e;
			}
			fy += fh + p(8);
		}
		if (l.size() > 7 || !cherche.isEmpty()) { recherche(g, x + n, fy, i, fh); fy += fh + p(8); } else champ = false;

		List<Dest> r = visibles();
		int rh = rang();
		lx = x; ly = fy; lw = w; lh = y + h - p(8) - fy;
		int vues = Math.max(1, (lh + p(7)) / rh), max = Math.max(0, r.size() - vues);
		defil = Math.clamp(defil, 0, max);
		if (r.isEmpty() && !l.isEmpty()) centre(g, v("introuvable"), Suivi.BUT, x + w / 2, ly + lh / 2, PALE);
		int rw = i - (max > 0 ? p(12) : 0);
		for (int k = 0; k < vues && defil + k < r.size(); k++) rangee(g, r.get(defil + k), x + n, ly + k * rh, rw, rh - p(4));
		if (max > 0) {
			int b = p(5), t = vues * rh - p(4), c = Math.max(p(30), t * vues / r.size());
			Suivi.rect(g, x + w - n - b, ly, b, t, 0x60060B12);
			Suivi.rect(g, x + w - n - b, ly + (t - c) * defil / max, b, c, BORD);
		}
	}
	private void rangee(GuiGraphicsExtractor g, Dest d, int x, int y, int w, int h) {
		boolean ici = d.i == choisi, la = zone("ligne." + d.i, x, y, w, h, () -> choisir(d));
		int mi = y + h / 2;
		if (ici) { Suivi.fond(g, x, y, w, h, p(60), 0xA06B5423); Suivi.rect(g, x, y, p(3), h, OR); } else if (la) Suivi.rect(g, x, y, w, h, 0x12FFFFFF);
		if (d.etat != QUETE && d.genre == LIEU) { Point q = ou(d); if (q != null && !q.icone.isEmpty()) CarteDessin.pxIcone(g, q.icone, x + p(26), mi, p(36) / 26.0, 255); else dessinDe(g, d, null, x + p(26), mi, false); }
		else dessinDe(g, d, null, x + p(26), mi, false);
		int droite = x + w - p(10);
		if (d.etat == QUETE) { coupe(g, d.nom, Suivi.GRAS, x + p(54), mi, p(60), GRIS); droite(g, v("averrou"), Suivi.FIN, droite, mi, PALE); return; }
		String s = d.etat == GUERRE ? v("pasdevol") : d.prix <= 0 ? v("gratuit") : EcranEtal.prix(d.prix);
		int c = d.etat == GUERRE || d.etat == PAUVRE ? REFUS : d.prix <= 0 ? VERT : ORCLAIR, b = droite;
		if (d.etat != GUERRE && d.prix > 0) b -= EcranEtal.sommeDroite(g, s, Suivi.GRAS, droite, mi, c); else { droite(g, s, d.etat == GUERRE ? Suivi.FIN : Suivi.GRAS, droite, mi, c); b -= large(s, d.etat == GUERRE ? Suivi.FIN : Suivi.GRAS); }
		b = Math.min(b, droite - p(76));
		String q = distance(d.distance);
		droite(g, q, Suivi.FIN, b - p(12), mi, PALE);
		b -= p(24) + large(q, Suivi.FIN);
		int nx = x + p(54);
		if (d.guerre && d.etat != GUERRE) { signe(g, "epees", b - p(8), mi, 18, ROUGE); b -= p(26); }
		coupe(g, d.nom, ici ? Suivi.GRAS : Suivi.BUT, nx, mi, b - nx, ici || la ? CLAIR : DOUX);
	}
	private void recherche(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean la = zone("cherche", x, y, w, h, () -> { if (!champ) Echange.clic(1.1F); champ = true; }), plein = !cherche.isEmpty();
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(champ ? 2 : 1), champ ? OR : la ? BORD : FIN);
		signe(g, "loupe", x + p(20), y + h / 2, 18, SIGNE);
		int tx = x + p(38), t = 0, n = w - p(38) - p(plein ? 34 : 10);
		if (plein) {
			String s = cherche;
			while (large(s, Suivi.BUT) > n) s = s.substring(s.offsetByCodePoints(0, 1));
			t = texte(g, s, Suivi.BUT, tx, y + h / 2, CLAIR);
			signe(g, "croix", x + w - p(18), y + h / 2, 18, zone("effacer", x + w - p(34), y, p(34), h, () -> { cherche = ""; champ = false; defil = 0; Echange.clic(.9F); }) ? CLAIR : DOUX);
		} else if (!champ) coupe(g, v("cherche"), Suivi.BUT, tx, y + h / 2, n, PALE);
		if (champ && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, tx + t + p(2), y + p(8), Suivi.trait(2), h - p(16), SIGNE);
	}
}
