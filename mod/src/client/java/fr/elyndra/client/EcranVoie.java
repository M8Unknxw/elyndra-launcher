package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Le Choix de la Voie : une grande carte par Voie, avec son propre personnage qui en tient la baguette ; à droite, ce qu'elle est, ses forces, ses sorts.
 * Choisir se fait en deux temps, le second en gardant le bouton appuyé : jamais par accident. Serveur : ElyndraPNJ, VoieMod. Il part seulement l'id de la Voie.
 * Tout vient du serveur : une Voie de plus n'a besoin de rien ici.
 */
final class EcranVoie extends EcranMenu {
	private static final int L = 1400, H = 780, CARTES = 836, HAUT = 668, OUVERTE = 296, ECART = 12, TENIR = 1300;
	private static final double UN_TOUR = Math.PI * 2;

	private record Sort(String id, String nom, String texte, int niveau) {}
	private record Role(String nom, int n) {}
	private record Voie(String id, String nom, String voie, int couleur, int embleme, String effet, String phrase, List<String> pour, int difficulte, List<Role> roles, Apparence baguette, List<Sort> sorts) {}

	private List<Voie> voies = List.of();
	private String choix = "", sort = "";
	private boolean confirme;
	/** Ce qui garde le bouton appuyé : 0 rien, 1 la souris, 2 une touche. lachee : la touche qui a ouvert la confirmation a été relâchée. */
	private int tient;
	private boolean lachee = true;
	private long tientDepuis, parti, image, ouvert, geste;
	private double tenu;
	private int cran;
	private double @Nullable [] larges;
	private Peaux.@Nullable Double corps;

	private final Decors decor = new Decors();

	EcranVoie(JsonObject d) { super("voie", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		List<Voie> l = new ArrayList<>();
		for (JsonElement x : liste(d, "voies", 8)) {
			JsonObject o = x.getAsJsonObject();
			List<String> pour = new ArrayList<>();
			for (JsonElement q : liste(o, "pour", 6)) { String s = q.getAsString(); if (s.length() > 80) throw new IllegalStateException("pour"); if (pour.size() < 2) pour.add(s.replace("§", "")); }
			List<Role> roles = new ArrayList<>();
			for (JsonElement q : liste(o, "roles", 6)) { JsonArray a = q.getAsJsonArray(); String s = a.get(0).getAsString(); int n = a.get(1).getAsInt(); if (s.length() > 40 || n < 0 || n > 5) throw new IllegalStateException("rôle"); if (roles.size() < 3) roles.add(new Role(s.replace("§", ""), n)); }
			List<Sort> sorts = new ArrayList<>();
			for (JsonElement q : liste(o, "sorts", 7)) { JsonObject s = q.getAsJsonObject(); sorts.add(new Sort(cle(s), mot(s, "nom", 60), mot(s, "texte", 240), nombre(s, "niveau", 0, 999))); }
			l.add(new Voie(cle(o), mot(o, "nom", 40), mot(o, "voie", 60), 0xFF000000 | nombre(o, "couleur", 0, 0xFFFFFF), nombre(o, "embleme", 0, 99), mot(o, "effet", 30), mot(o, "phrase", 200), List.copyOf(pour), nombre(o, "difficulte", 1, 3), List.copyOf(roles), Apparence.lire(o.get("baguette")), List.copyOf(sorts)));
		}
		if (l.isEmpty()) throw new IllegalStateException("aucune Voie");
		if (l.size() != voies.size()) larges = null;
		voies = l;
		if (rang() < 0) { choix = voies.get(0).id; sort = ""; confirme = false; }
		tient = 0;
		parti = 0;
	}
	private static String cle(JsonObject o) { String s = mot(o, "id", 40); if (!s.matches("[a-z0-9_]+")) throw new IllegalStateException("id"); return s; }
	@Override void dire(String s, boolean bien) { super.dire(s, bien); parti = 0; }

	private int rang() { for (int i = 0; i < voies.size(); i++) if (voies.get(i).id.equals(choix)) return i; return -1; }
	private Voie choisie() { return voies.get(Math.max(0, rang())); }

	// ------------------------------------------------------------------ gestes

	private void regarder(int i) {
		if (confirme || i < 0 || i >= voies.size() || i == rang()) return;
		choix = voies.get(i).id; sort = "";
		geste = Echange.maintenant();
		taire();
		Echange.clic(1.1F);
	}
	private void demanderSur() { if (confirme) return; confirme = true; tient = 0; tenu = 0; geste = Echange.maintenant(); taire(); Echange.clic(1.2F); }
	private void revenir() { if (parti != 0) return; confirme = false; tient = 0; tenu = 0; Echange.clic(.9F); }
	private void tenir(int par) { if (!confirme || parti != 0 || tient != 0) return; tient = par; tientDepuis = Echange.maintenant(); cran = 0; Echange.clic(.8F); }
	/** La jauge monte tant qu'on tient ; lâchée, elle retombe. Pleine : la demande part, une fois. */
	private void avancer(boolean sur, long ici, double dt) {
		if (parti != 0 && ici - parti > 4000) parti = 0;                                      // le serveur n'a rien répondu : on peut redemander
		if (tient == 1 && !sur) tient = 0;
		if (tient == 0) { if (parti == 0) tenu = Math.max(0, tenu - dt / 250); return; }
		tenu = Math.min(1, (ici - tientDepuis) / (double) TENIR);
		if ((int) (tenu * 4) > cran && tenu < 1) { cran = (int) (tenu * 4); Echange.clic(.8F + .2F * cran); }
		if (tenu < 1) return;
		if (demander("choisir", "x", choisie().id)) { tient = 0; parti = ici; geste = ici; decor.moment(); }
	}

	@Override public void onClose() { if (confirme && parti == 0) revenir(); else super.onClose(); }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_LEFT || c == GLFW.GLFW_KEY_RIGHT) { regarder(Math.floorMod(rang() + (c == GLFW.GLFW_KEY_LEFT ? -1 : 1), voies.size())); return true; }
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER || c == GLFW.GLFW_KEY_SPACE) {
			if (!confirme) { if (lachee) { lachee = false; demanderSur(); } }                  // gardée appuyée, la même touche ne confirme pas
			else if (lachee) { lachee = false; tenir(2); }
			return true;
		}
		return super.keyPressed(k);
	}
	@Override
	public boolean keyReleased(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER || c == GLFW.GLFW_KEY_SPACE) { lachee = true; if (tient == 2) tient = 0; return true; }
		return super.keyReleased(k);
	}
	@Override public boolean mouseReleased(MouseButtonEvent ev) { if (tient == 1) tient = 0; return super.mouseReleased(ev); }
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { if (v != 0) regarder(Math.clamp(rang() + (v > 0 ? -1 : 1), 0, voies.size() - 1)); return true; }

	// ------------------------------------------------------------------ dessin

	@Override protected boolean toutEcran() { return true; }
	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		long ici = Echange.maintenant();
		if (ouvert == 0) { ouvert = ici; geste = ici + 400; }
		double dt = image == 0 ? 16 : Math.min(200, ici - image);
		image = ici;
		Voie v = choisie();
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(6), (he - h) / 2 - p(20)), m = p(20);
		fenetre(g, x, y, w, h, v.couleur);
		decor.voie(g, v.effet, v.couleur, x, y + p(84), w, y + h);
		texte(g, tr("voie.titre"), GRAND, x + m + p(4), y + p(32), Tera.TITRE);
		texte(g, tr("voie.sous"), Suivi.BUT, x + m + p(4), y + p(65), DOUX);
		signe(g, "croix", x + w - p(30), y + p(30), 18, zone("croix", x + w - p(48), y + p(12), p(36), p(36), super::onClose) ? CLAIR : DOUX);
		int cy = cale(y + p(92)), ch = cale(p(HAUT)), px = x + m + p(CARTES) + p(16), pw = x + w - m - px;
		cartes(g, x + m, cy, p(CARTES), ch, ici, dt);
		decor.choisie(g, v.effet, v.couleur, x + m + p(CARTES) / 2, cy + ch / 2);
		panneau(g, px, cy, pw, ch, FIN);
		g.fillGradient(px + Suivi.trait(1), cy + Suivi.trait(1), px + pw - Suivi.trait(1), cy + p(120), 0x20000000 | v.couleur & 0xFFFFFF, v.couleur & 0xFFFFFF);
		if (confirme) confirmation(g, v, px, cy, pw, ch, ici, dt); else fiche(g, v, px, cy, pw, ch);
	}

	/** Les cartes côte à côte ; celle qu'on regarde s'ouvre, et prend toute la place au moment de confirmer. */
	private void cartes(GuiGraphicsExtractor g, int x, int y, int w, int h, long ici, double dt) {
		int n = voies.size(), r = rang(), ec = p(ECART);
		double ouverte = confirme ? w : n == 1 ? w : p(OUVERTE), autre = confirme ? -ec : n == 1 ? 0 : (w - ouverte - ec * (n - 1)) / (n - 1.0), k = 1 - Math.exp(-dt / 75);
		boolean neuf = larges == null;
		if (larges == null) larges = new double[n];
		double[] l = larges;
		double reste = w - ec * (n - 1), somme = 0;
		for (int i = 0; i < n; i++) { double but = i == r ? ouverte : autre; l[i] = neuf || Math.abs(but - l[i]) < .6 ? but : l[i] + (but - l[i]) * k; somme += l[i]; }
		if (l[r] < w) l[r] += reste - somme;                                                     // les arrondis vont à la grande : les bords restent en place
		double xx = x;
		for (int i = 0; i < n; i++) {
			int a = cale(xx), b = cale(xx + l[i]);
			xx += l[i] + ec;
			if (b - a < p(24)) continue;
			double monte = 1 - Math.pow(1 - Math.clamp((ici - ouvert - 60 * i) / 380.0, 0, 1), 3);
			carte(g, voies.get(i), i, a, cale(y + (1 - monte) * p(36)), b - a, cale(y + h) - cale(y + (1 - monte) * p(36)), n == 1 ? 1 : Math.clamp((l[i] - autre) / Math.max(1, p(OUVERTE) - Math.max(0, autre)), 0, 1), i == r, ici);
		}
	}

	/** Sur un point entier de l'interface : le jeu ne sait couper un dessin que là, rien ne dépasse de la carte. */
	private static int cale(double v) { int e = Polices.echelle(); return (int) Math.round(v / e) * e; }

	private void carte(GuiGraphicsExtractor g, Voie v, int i, int x, int y, int w, int h, double k, boolean la, long ici) {
		boolean sur = !confirme && zone("voie." + v.id, x, y, w, h, () -> regarder(i));
		int c = v.couleur, rvb = c & 0xFFFFFF, mi = x + w / 2, sol = y + h - p(178);
		double jour = la ? 1 : sur ? .8 : .5, elan = la ? tenu : 0;
		g.fillGradient(x, y, x + w, y + h, Suivi.melange(0xFF0A131E, c, .05 + .07 * jour), Suivi.melange(0xFF070D15, c, .16 + .2 * jour));
		g.enableScissor(x, y, x + w, y + h);
		// derrière lui : sa lumière, et des rayons qui tournent très doucement
		double souffle = la ? .5 + .5 * Math.sin(ici / 900.0) : 0;
		if (k > .02) {
			g.pose().pushMatrix();
			g.pose().translate(mi, sol - p(190));
			g.pose().rotate((float) (ici % 90000 / 90000.0 * UN_TOUR));
			lueur(g, "rayons", 0, 0, p(620), p(620), alpha(rvb, k * (.2 + .06 * souffle + .4 * elan)));
			g.pose().popMatrix();
		}
		lueur(g, "halo", mi, sol - p(180), p(430 + 60 * k), p(470 + 60 * k), alpha(rvb, .22 + .2 * jour + .06 * souffle + .3 * elan));
		lueur(g, "halo", mi, sol + p(4), p(250 + 90 * k), p(74), alpha(Suivi.melange(c, 0xFFFFFFFF, .35), .35 + .3 * jour));
		if (la) effet(g, v, x, y, w, h, sol, ici, false);
		personnage(g, v, x, y, w, h, mi, sol, k, la, ici);
		if (la) effet(g, v, x, y, w, h, sol, ici, true);
		else Suivi.rect(g, x, y, w, h, sur ? 0x30060B12 : 0x66060B12);
		// en bas : son emblème et son nom
		g.fillGradient(x, y + h - p(230), x + w, y + h - p(120), 0x00060B12, 0xD0060B12);
		Suivi.rect(g, x, y + h - p(120), w, p(120), 0xD0060B12);
		int t = p(56 + 12 * k), ey = y + h - p(112);
		if (v.embleme >= 1 && v.embleme <= 4) embleme(g, v.embleme, mi - t / 2, ey - t / 2, t);
		else { lueur(g, "halo", mi, ey, p(90), p(90), alpha(rvb, .8)); signe(g, "eclair", mi, ey, 34, c); }
		boolean grand = la && w > p(230);
		int pn = grand ? GRAND : large(v.nom, Suivi.GRAS) <= w - p(8) ? Suivi.GRAS : Suivi.LETTRE, pv = grand ? Suivi.BUT : Suivi.LETTRE;
		centre(g, court(v.nom, pn, w - p(6)), pn, mi, y + h - p(54), la || sur ? CLAIR : DOUX);
		if (large(v.voie, pv) <= w - p(6)) centre(g, v.voie, pv, mi, y + h - p(24), c);
		g.disableScissor();
		cadre(g, x, y, w, h, Suivi.trait(la ? 2 : 1), la ? OR : sur ? c : LISERE);
		if (!la) return;
		int b = Suivi.trait(3), q = p(18);                                                        // les coins de la carte choisie
		for (int z = 0; z < 4; z++) { boolean g0 = z % 2 == 0, h0 = z < 2; Suivi.rect(g, g0 ? x - b : x + w + b - q, h0 ? y - b : y + h, q, b, ORCLAIR); Suivi.rect(g, g0 ? x - b : x + w, h0 ? y - b : y + h + b - q, b, q, ORCLAIR); }
	}

	/** Lui-même, avec ce qu'il porte, et la baguette de cette Voie en main. Celui qu'on regarde respire, se tourne un peu, et lève sa baguette de temps en temps. */
	private void personnage(GuiGraphicsExtractor g, Voie v, int x, int y, int w, int h, int mi, int sol, double k, boolean la, long ici) {
		var moi = minecraft.player;
		if (moi == null || minecraft.level == null) return;
		if (corps == null || corps.level() != minecraft.level) corps = new Peaux.Double(minecraft.level, moi.getUUID(), moi.getGameProfile().name(), "");
		for (EquipmentSlot s : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) corps.setItemSlot(s, moi.getItemBySlot(s));
		corps.setItemSlot(EquipmentSlot.MAINHAND, v.baguette.objet());
		if (!(minecraft.getEntityRenderDispatcher().getRenderer(corps).createRenderState(corps, 1) instanceof AvatarRenderState s)) return;
		s.shadowPieces.clear();
		s.outlineColor = 0;
		s.nameTag = null;
		s.boundingBoxWidth /= s.scale; s.boundingBoxHeight /= s.scale; s.scale = 1;
		s.ageInTicks = la ? ici % 1_000_000 / 50F : 20 * v.id.length();
		double age = ici - geste, tour = la ? 9 * Math.sin(ici / 1700.0) : 0;
		if (la && age > 7000 && !confirme) { geste = ici; age = 0; }
		if (la && age >= 0 && age < 620) s.attackTime = (float) (age / 620);
		s.bodyRot = (float) (180 - 24 + tour);
		s.yRot = (float) (la ? 14 - tour * .5 : 10);
		s.xRot = la ? (float) (2 * Math.sin(ici / 1300.0)) : 4;
		float e = Polices.echelle();
		double t = p(164 + 66 * k);                                                           // les pieds posés sur « sol »
		int a = Math.floorDiv(x, (int) e), b = Math.floorDiv(y, (int) e), c = Math.ceilDiv(x + w, (int) e), d = Math.ceilDiv(y + h, (int) e);
		Quaternionf penche = new Quaternionf().rotateX((float) Math.toRadians(4)), tourne = new Quaternionf().rotateZ((float) Math.PI).mul(penche);
		double milieu = (b + d) / 2.0 * e;
		g.pose().pushMatrix();
		g.pose().scale(e);
		g.entity(s, (float) (t / e), new Vector3f((float) ((mi - (a + c) / 2.0 * e) / t), (float) ((sol - milieu) / t), 0), tourne, penche, a, b, c, d);
		g.pose().popMatrix();
		g.nextStratum();
	}

	/** Quelques grains de lumière, sobres : braises qui montent, ombres qui traînent, lueurs qui clignent, feuilles qui tombent. Rien n'est gardé en mémoire, tout vient de l'heure. */
	private void effet(GuiGraphicsExtractor g, Voie v, int x, int y, int w, int h, int sol, long ici, boolean devant) {
		int c = v.couleur, n = (int) (w / (double) p(OUVERTE) * 16) + (int) (tenu * 12);
		for (int i = devant ? 0 : 1; i < Math.min(n, 60); i += 2) {
			double r = hasard(i, 1), q = hasard(i, 2), z = hasard(i, 3), vie = 1 / (v.effet.equals("braises") ? 3200 + 2600 * z : 5200 + 4200 * z), t = (ici * vie + r) % 1, fondu = Math.sin(Math.PI * t), px, py;
			long tourne = (long) (ici * vie + r);
			q = (q + tourne * .618) % 1;                                                           // un autre chemin à chaque passage
			switch (v.effet) {
				case "braises" -> {
					px = x + w * (.08 + .84 * q) + Math.sin(t * 7 + i) * p(12); py = sol + p(50) - t * p(430);
					int s = Math.max(2, p(3 + 3 * z * (1 - t)));
					lueur(g, "halo", (int) px, (int) py, s * 7, s * 7, alpha(c, .5 * fondu));
					point(g, px, py, s, 0, alpha(Suivi.melange(0xFFFFE9A0, c, t), fondu));
				}
				case "ombres" -> {
					px = x + w * (.05 + .9 * q) + Math.sin(t * 5 + i * 2) * p(26); py = sol + p(30) - t * p(300);
					if (i % 4 < 2) { int s = p(90 + 70 * z); lueur(g, "halo", (int) px, (int) py, s, (int) (s * .7), alpha(Suivi.melange(c, 0xFF1A0E33, .3), .42 * fondu)); }
					else { int s = Math.max(2, p(4)); lueur(g, "halo", (int) px, (int) py, s * 6, s * 6, alpha(c, .5 * fondu)); point(g, px, py, s, Math.PI / 4, alpha(Suivi.melange(c, 0xFFFFFFFF, .5), .9 * fondu)); }
				}
				case "feuilles" -> {
					px = x + w * (.04 + .92 * q) + Math.sin(t * 6 + i) * p(30); py = y + p(30) + t * (sol + p(30) - y);
					int s = p(7 + 4 * z);
					g.pose().pushMatrix();
					g.pose().translate((float) px, (float) py);
					g.pose().rotate((float) (Math.sin(t * 9 + i) * 1.1 + i));
					Suivi.rect(g, -s / 2, -s / 4, s, Math.max(2, s / 2), alpha(Suivi.melange(c, z > .5 ? 0xFFDDF58A : 0xFF3E8F3A, .45), .95 * Math.min(1, fondu * 2)));
					Suivi.rect(g, -s / 2, 0, s, Math.max(1, s / 8), alpha(0xFFEFFFC8, .5 * Math.min(1, fondu * 2)));
					g.pose().popMatrix();
				}
				default -> {
					px = x + w * (.06 + .88 * q); py = sol + p(20) - p(400) * z - t * p(50);
					double brille = fondu * (.6 + .4 * Math.sin(ici / 260.0 + i * 3));
					int s = p(5 + 5 * r), f = Math.max(1, p(1.6));
					lueur(g, "halo", (int) px, (int) py, s * 5, s * 5, alpha(c, .5 * brille));
					Suivi.rect(g, (int) px - s, (int) py, 2 * s + f, f, alpha(Suivi.melange(c, 0xFFFFFFFF, .7), brille));
					Suivi.rect(g, (int) px, (int) py - s, f, 2 * s + f, alpha(Suivi.melange(c, 0xFFFFFFFF, .7), brille));
				}
			}
		}
	}
	/** Sur une ligne, avec « … » s'il le faut ; marche aussi avec les grandes lettres. */
	private static String court(String s, int police, int w) {
		if (large(s, police) <= w) return s;
		while (s.length() > 1 && large(s + "…", police) > w) s = s.substring(0, s.length() - 1);
		return s.strip() + "…";
	}
	private static double hasard(int i, int k) { double a = Math.sin(i * 12.9898 + k * 78.233) * 43758.5453; return a - Math.floor(a); }
	private static int alpha(int c, double a) { return (int) Math.round(255 * Math.clamp(a, 0, 1)) << 24 | c & 0xFFFFFF; }
	private static void lueur(GuiGraphicsExtractor g, String quoi, int cx, int cy, int w, int h, int c) {
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/tera/" + quoi + ".png"), cx - w / 2, cy - h / 2, 0F, 0F, w, h, 256, 256, 256, 256, c);
	}
	private static void point(GuiGraphicsExtractor g, double x, double y, int s, double tour, int c) {
		g.pose().pushMatrix();
		g.pose().translate((float) x, (float) y);
		g.pose().rotate((float) tour);
		Suivi.rect(g, -s / 2, -s / 2, s, s, c);
		g.pose().popMatrix();
	}

	/** À droite : ce qu'elle est, pour qui, ses forces, ses sorts, et le bouton. */
	private void fiche(GuiGraphicsExtractor g, Voie v, int x, int y, int w, int h) {
		int ix = x + p(20), iw = w - p(40), yy = y + p(32), c = v.couleur;
		texte(g, court(v.nom, GRAND, iw / 2 + p(10)), GRAND, ix, yy, CLAIR);
		// difficulté : un mot, et des losanges
		String mot = tr("voie.difficulte" + v.difficulte);
		int dc = v.difficulte == 1 ? VERT : v.difficulte == 2 ? 0xFFFFD98A : REFUS, dx = ix + iw;
		droite(g, mot, Suivi.GRAS, dx, yy + p(2), dc);
		dx -= large(mot, Suivi.GRAS) + p(14);
		for (int i = 2; i >= 0; i--) { point(g, dx, yy + p(2), p(9), Math.PI / 4, i < v.difficulte ? dc : 0xFF2B3947); dx -= p(17); }
		droite(g, tr("voie.difficulte"), Suivi.FIN, dx + p(2), yy + p(2), PALE);
		filet(g, ix, y + p(56), iw);
		yy = y + p(80);
		for (String s : Suivi.couper(v.phrase, Suivi.BUT, iw, 2)) { texte(g, s, Suivi.BUT, ix, yy, CLAIR); yy += p(26); }

		partie(g, tr("voie.pour"), ix, y + p(146), iw);
		yy = y + p(176);
		for (String s : v.pour) { signe(g, "coche", ix + p(9), yy, 18, c); coupe(g, s, Suivi.BUT, ix + p(28), yy, iw - p(28), DOUX); yy += p(27); }

		partie(g, tr("voie.forces"), ix, y + p(240), iw);
		yy = y + p(268);
		for (Role r : v.roles) {
			coupe(g, r.nom, Suivi.BUT, ix, yy, p(130), DOUX);
			int bx = ix + p(138), bw = (iw - p(138) - 4 * p(6)) / 5;
			for (int i = 0; i < 5; i++) { int a = bx + i * (bw + p(6)); if (i < r.n) g.fillGradient(a, yy - p(6), a + bw, yy + p(6), c, Suivi.melange(c, 0xFF000000, .4)); else Suivi.rect(g, a, yy - p(6), bw, p(12), 0xFF16222F); }
			yy += p(28);
		}

		int n = v.sorts.size();
		if (n > 0) {
			partie(g, tr("voie.sorts"), ix, y + p(360), iw);
			int k = p(58), ecart = n > 1 ? Math.min(p(11), (iw - n * k) / (n - 1)) : 0, sy = y + p(380);
			Sort vu = v.sorts.get(0);
			for (Sort s : v.sorts) if (s.id.equals(sort)) vu = s;
			for (int i = 0; i < n; i++) {
				Sort s = v.sorts.get(i);
				int sx = ix + i * (k + ecart);
				if (zone("sort." + s.id, sx, sy, k, k, () -> sort = s.id)) { vu = s; sort = s.id; }
			}
			for (int i = 0; i < n; i++) {
				Sort s = v.sorts.get(i);
				int sx = ix + i * (k + ecart);
				cellule(g, sx, sy, k, s == vu ? OR : BORD, s == vu);
				Dessins.objet(g, "elyndra:sort_" + s.id, sx + k / 2, sy + k / 2, 48, false);
				centre(g, tr("voie.niv", s.niveau), Suivi.LETTRE, sx + k / 2, sy + k + p(13), s == vu ? ORCLAIR : PALE);
			}
			int by = sy + k + p(30), bh = p(86);
			Suivi.rect(g, ix, by, iw, bh, 0x90060B12);
			cadre(g, ix, by, iw, bh, Suivi.trait(1), LISERE);
			String quand = vu.niveau <= 1 ? tr("voie.debut") : tr("voie.niveau", vu.niveau);
			droite(g, quand, Suivi.FIN, ix + iw - p(14), by + p(20), vu.niveau <= 1 ? VERT : PALE);
			coupe(g, vu.nom, Suivi.GRAS, ix + p(14), by + p(20), iw - p(40) - large(quand, Suivi.FIN), CLAIR);
			yy = by + p(45);
			for (String s : Suivi.couper(vu.texte, Suivi.FIN, iw - p(28), 2)) { texte(g, s, Suivi.FIN, ix + p(14), yy, DOUX); yy += p(23); }
		}
		int bh = p(54), by = y + h - p(38) - bh;
		bouton(g, tr("voie.choisir"), null, ix, by, iw, bh, 1, zone("choisir", ix, by, iw, bh, this::demanderSur));
		String non = mot();
		centre(g, court(non != null ? non : tr("voie.touches"), Suivi.LETTRE, iw), Suivi.LETTRE, x + w / 2, y + h - p(19), non == null ? PALE : motBien() ? VERT : REFUS);
	}

	/** Le dernier mot : c'est pour toujours, et il faut garder le bouton appuyé. */
	private void confirmation(GuiGraphicsExtractor g, Voie v, int x, int y, int w, int h, long ici, double dt) {
		int ix = x + p(28), iw = w - p(56), mi = x + w / 2, c = v.couleur, ey = y + p(104);
		lueur(g, "halo", mi, ey, p(260 + 120 * tenu), p(260 + 120 * tenu), alpha(c, .45 + .4 * tenu));
		int t = p(96);
		if (v.embleme >= 1 && v.embleme <= 4) embleme(g, v.embleme, mi - t / 2, ey - t / 2, t); else signe(g, "eclair", mi, ey, 34, c);
		centre(g, court(tr("voie.devenir", v.nom), GRAND, iw), GRAND, mi, y + p(196), Tera.TITRE);

		int by = y + p(240), bh;
		List<String> dit = new ArrayList<>(Suivi.couper(tr("voie.definitif"), Suivi.BUT, iw - p(24), 2));
		dit.addAll(Suivi.couper(tr("voie.baguette"), Suivi.BUT, iw - p(24), 2));
		bh = p(72 + 27 * dit.size());
		g.fillGradient(ix, by, ix + iw, by + bh, 0x38FFA94D, 0x14FFA94D);
		cadre(g, ix, by, iw, bh, Suivi.trait(2), ORANGE);
		String titre = tr("voie.toujours");
		int l = large(titre, Suivi.TITRE);
		signe(g, "alerte", mi - l / 2 - p(8), by + p(32), 24, ORANGE);
		texte(g, titre, Suivi.TITRE, mi - l / 2 + p(14), by + p(32), 0xFFFFD98A);
		int yy = by + p(70);
		for (String s : dit) { centre(g, s, Suivi.BUT, mi, yy, CLAIR); yy += p(27); }
		yy = by + bh + p(34);
		for (String s : Suivi.couper(tr("voie.hesite"), Suivi.FIN, iw, 2)) { centre(g, s, Suivi.FIN, mi, yy, DOUX); yy += p(25); }

		int hh = p(68), hy = y + h - p(172), b = Suivi.trait(2);
		boolean sur = zone("confirmer", ix, hy, iw, hh, () -> tenir(1));
		avancer(sur, ici, dt);
		boolean va = parti != 0;
		g.fillGradient(ix, hy, ix + iw, hy + hh, va ? 0xFF161E28 : sur ? 0xFF4A3A18 : 0xFF3A2D10, va ? 0xFF0E141C : 0xFF1E1606);
		int plein = (int) Math.round((iw - 2 * b) * (va ? 1 : tenu));
		if (plein > 0) { g.fillGradient(ix + b, hy + b, ix + b + plein, hy + hh - b, Suivi.melange(c, 0xFF000000, .3), Suivi.melange(c, 0xFF000000, .6)); if (!va) Suivi.rect(g, ix + b + plein - Suivi.trait(3), hy + b, Suivi.trait(3), hh - 2 * b, 0xFFFFFFFF); }
		cadre(g, ix, hy, iw, hh, b, OR);
		centre(g, tr(va ? "voie.part" : tenu > 0 && tient != 0 ? "voie.encore" : "voie.maintenir"), Suivi.TITRE, mi, hy + hh / 2, 0xFFFFF3D0);
		String non = mot();
		centre(g, court(non != null ? non : va ? "" : tr("voie.jusquau"), Suivi.FIN, iw), Suivi.FIN, mi, hy + hh + p(20), non == null ? PALE : motBien() ? VERT : REFUS);
		int rw = p(230), rh = p(42), ry = y + h - p(20) - rh;
		if (!va) bouton(g, tr("voie.retour"), null, mi - rw / 2, ry, rw, rh, 0, zone("retour", mi - rw / 2, ry, rw, rh, this::revenir));
	}
}
