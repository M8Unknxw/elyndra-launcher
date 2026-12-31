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
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * « Qui étais-tu ? » : le visage qu'on choisit en arrivant ; ses tenues ; la vitrine d'un marchand. Serveur : ApparenceMod.
 * Le personnage porte la vraie peau regardée ; tant qu'elle n'est pas là, une ombre. Le choix de l'arrivée ne se ferme pas et se confirme : il est définitif.
 */
final class EcranApparence extends EcranMenu {
	private static final int L = 1160, H = 756, COLONNES = 7, RANGEES = 4;
	private static final int[] RARETES = { 0xFFC9D2DC, 0xFF7FDC95, 0xFF7FC0FF, 0xFFCB9CFF, 0xFFFFD27A, 0xFFFF8FA8 };
	private static final String[] SEXES = { "femme", "homme" };

	private record Visage(String id, String nom, String peau, List<String> lignes) {}
	/** id vide : sans tenue. couleur : -1 si l'icône n'est pas teinte. */
	private record Tenue(String id, String nom, String peau, int rarete, String texte, String ou, String prix, boolean eu, boolean la, boolean cher, String modele, int couleur, ItemStack objet) {}

	private String genre = "", titre = "", recit = "", question = "", note = "", fin = "", sur = "", sur2 = "", rester = "", bourse = "";
	private boolean retour, confirme;
	private List<List<Visage>> visages = List.of(List.of(), List.of());
	private List<Tenue> tenues = List.of();
	private int sexe, visage, tenue, haut;
	private long depuis, parti;
	private boolean dit;
	private final Mannequin corps = new Mannequin();

	EcranApparence(JsonObject d) {
		super("apparence", d);
		lire(d);
		for (int i = 0; i < tenues.size(); i++) if (tenues.get(i).la) tenue = i;
		if (visages.get(0).isEmpty()) sexe = 1;
	}

	// ------------------------------------------------------------------ données

	@Override
	void lire(JsonObject d) {
		String ge = mot(d, "genre", 10), ti = mot(d, "titre", 60), re = mot(d, "recit", 300), qu = mot(d, "question", 120), no = mot(d, "note", 160), fi = mot(d, "final", 80), su = mot(d, "sur", 60), su2 = mot(d, "sur2", 120), rs = mot(d, "rester", 120), bo = mot(d, "bourse", 40);
		List<List<Visage>> v = List.of(visages(d, "femme"), visages(d, "homme"));
		List<Tenue> l = new ArrayList<>();
		switch (ge) {
			case "eveil" -> { if (v.get(0).isEmpty() && v.get(1).isEmpty()) throw new IllegalStateException("aucun visage"); }
			case "tenues", "vitrine" -> {
				if (ge.equals("tenues")) l.add(new Tenue("", tr("apparence.sans"), peau(d), 0, tr("apparence.linge"), "", "", true, true, false, "", -1, ItemStack.EMPTY));
				for (JsonElement x : liste(d, "l", 400)) {
					JsonObject o = x.getAsJsonObject();
					String m = mot(o, "m", 100), id = id(o);
					if (!m.matches("([a-z0-9_.-]+:)?[a-z0-9_./-]*")) throw new IllegalStateException("m");
					int c = nombre(o, "c", 0, 0xFFFFFF, -1);
					l.add(new Tenue(id, mot(o, "n", 80), peau(o), nombre(o, "r", 0, 5), mot(o, "texte", 400), mot(o, "ou", 300), mot(o, "prix", 40), oui(o, "eu"), oui(o, "la"), oui(o, "cher"), m, c, objet(m, c)));
				}
				if (l.isEmpty()) throw new IllegalStateException("aucune tenue");
				if (ge.equals("tenues") && l.stream().skip(1).anyMatch(Tenue::la)) { Tenue z = l.get(0); l.set(0, new Tenue("", z.nom, z.peau, 0, z.texte, "", "", true, false, false, "", -1, ItemStack.EMPTY)); }
			}
			default -> throw new IllegalStateException("genre");
		}
		genre = ge; titre = ti; recit = re; question = qu; note = no; fin = fi; sur = su; sur2 = su2; rester = rs; bourse = bo; retour = oui(d, "retour"); visages = v; tenues = l;
		tenue = Math.clamp(tenue, 0, Math.max(0, l.size() - 1));
		visage = Math.clamp(visage, 0, Math.max(0, v.get(sexe).size() - 1));
		parti = 0;
	}
	private static String id(JsonObject o) { String s = mot(o, "id", 40); if (!s.matches("[a-z0-9_]+")) throw new IllegalStateException("id"); return s; }
	/** L'empreinte d'une peau, et rien d'autre : une adresse est refusée. */
	private static String peau(JsonObject o) { String s = mot(o, "s", 90); if (!s.isEmpty() && !Peaux.bonne(s)) throw new IllegalStateException("peau"); return s; }
	private static List<Visage> visages(JsonObject d, String k) {
		List<Visage> l = new ArrayList<>();
		for (JsonElement x : liste(d, k, 9)) {
			JsonObject o = x.getAsJsonObject();
			List<String> q = new ArrayList<>();
			JsonArray a = liste(o, "d", 4);
			for (JsonElement y : a) { String s = y.getAsString(); if (s.length() > 100) throw new IllegalStateException("d"); q.add(s.replace("§", "")); }
			l.add(new Visage(id(o), mot(o, "n", 60), peau(o), q));
		}
		return l;
	}
	private static ItemStack objet(String m, int c) {
		if (m.isEmpty()) return ItemStack.EMPTY;
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, Identifier.parse(m));
		if (c >= 0) s.set(DataComponents.DYED_COLOR, new DyedItemColor(c));
		return s;
	}

	// ------------------------------------------------------------------ gestes

	private boolean eveil() { return genre.equals("eveil"); }
	/** Le serveur sait ainsi que la fenêtre est vraiment là ; sinon il rouvre l'ancienne. */
	@Override protected void init() { super.init(); if (!dit && eveil()) { dit = true; Menus.demander(menu, "la", new JsonObject()); } }
	/** On ne quitte pas l'arrivée sans visage : Échap revient de la confirmation, ou rappelle pourquoi on est là. */
	@Override
	public void onClose() {
		if (!eveil()) { super.onClose(); return; }
		if (confirme) revenir(); else dire(rester, false);
	}
	@Override public boolean mouseReleased(MouseButtonEvent ev) { corps.lacher(); return super.mouseReleased(ev); }

	private void sexe(int s) { if (s == sexe || visages.get(s).isEmpty()) return; sexe = s; visage = Math.min(visage, visages.get(s).size() - 1); montrer(); }
	private void visage(int i) { if (i == visage || i < 0 || i >= visages.get(sexe).size()) return; visage = i; montrer(); }
	private void montrer() { corps.deFace(); taire(); Echange.clic(1.1F); }
	private void preparer() { confirme = true; depuis = Echange.maintenant(); corps.deFace(); taire(); Echange.clic(1.2F); }
	private void revenir() { confirme = false; Echange.clic(1F); }
	/** Définitif : ni par un double clic, ni par deux coups sur Entrée. */
	private void choisir() {
		long t = Echange.maintenant();
		if (t - depuis < 450 || parti != 0 && t - parti < 3000) return;
		if (demander("choisir", "x", visages.get(sexe).get(visage).id)) { parti = t; Echange.clic(1.3F); }
	}
	private void tenue(int i) { if (i == tenue || i < 0 || i >= tenues.size()) return; tenue = i; montrer(); }
	private void principal() {
		if (eveil()) { if (confirme) choisir(); else preparer(); return; }
		Tenue t = tenues.get(tenue), la = tenues.stream().filter(z -> z.la && !z.id.isEmpty()).findFirst().orElse(null);
		boolean bon = genre.equals("vitrine") ? t.eu ? !t.la : !t.cher : t.eu && (!t.id.isEmpty() || la != null);
		if (!bon) { Echange.clic(.6F); return; }
		if (repos("t" + t.id)) return;
		if (t.id.isEmpty() || t.la ? demander("enlever") : demander(t.eu ? "porter" : "acheter", "x", t.id)) { agi("t" + t.id); Echange.clic(1.2F); }
	}

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), n = eveil() ? colonnes() : COLONNES, pas = c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : c == GLFW.GLFW_KEY_DOWN ? n : c == GLFW.GLFW_KEY_UP ? -n : 0;
		if (pas != 0) {
			if (eveil()) { if (!confirme) visage(visage + pas); }
			else { tenue(tenue + pas); int r = tenue / COLONNES; haut = Math.clamp(haut, Math.max(0, r - RANGEES + 1), r); }
			return true;
		}
		if (c == GLFW.GLFW_KEY_TAB && eveil()) { if (!confirme) sexe(1 - sexe); return true; }
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) { principal(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { rompre(); if (v != 0 && !eveil()) haut = Math.max(0, haut - (int) Math.signum(v)); return true; }

	// ------------------------------------------------------------------ dessin

	@Override protected boolean toutEcran() { return eveil(); }
	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		if (eveil()) g.fillGradient(0, 0, le, he, 0x8003060B, 0xD003060B);                       // le monde s'efface : il n'est pas encore là
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - (eveil() ? 0 : p(34))), m = p(20), a = p(470), by = y + p(66), bh = h - p(66) - m, xb = x + m + a + p(16), bw = w - 2 * m - a - p(16);
		fenetre(g, x, y, w, h, OR);
		signe(g, eveil() ? "perso" : "garde", x + p(38), y + p(34), 24, ORCLAIR);
		int t = texte(g, titre, GRAND, x + p(62), y + p(34), Tera.TITRE), d = x + w - m;
		if (!eveil()) {
			signe(g, "croix", x + w - p(30), y + p(34), 18, zone("croix", x + w - p(48), y + p(16), p(36), p(36), this::onClose) ? CLAIR : DOUX);
			d = x + w - p(62);
			if (retour) { String s = tr("apparence.etal"); int l = large(s, Suivi.BUT) + p(63); d -= l; bouton(g, s, "retour", d, y + p(16), l, p(36), 0, zone("retour", d, y + p(16), l, p(36), () -> { if (demander("retour")) Echange.clic(1.1F); })); d -= p(16); }
		}
		String mot = mot();
		if (mot != null) { int reste = d - x - p(62) - t - p(24); for (String s : Suivi.couper(mot, Suivi.BUT, reste, 1)) droite(g, s, Suivi.BUT, d, y + p(34), motBien() ? VERT : REFUS); }

		panneau(g, x + m, by, a, bh, Tera.FIN);
		g.fillGradient(x + m, by + bh / 3, x + m + a, by + bh, 0x006B5423, 0x386B5423);
		String e = eveil() ? visages.get(sexe).get(visage).peau : tenues.get(tenue).peau;
		PlayerSkin peau = Peaux.image(e);
		zone("corps", x + m + p(60), by + p(10), a - p(120), bh - p(50), () -> corps.saisir(mx));
		corps.dessiner(g, peau, e.startsWith("~"), x + m + 1, by + 1, a - 2, bh - p(34), 285, mx, my);
		String s = peau != null ? tr("apparence.tourner") : e.isEmpty() ? tr("apparence.attente") : tr("apparence.arrive");
		centre(g, s, Suivi.FIN, x + m + a / 2, by + bh - p(20), peau != null ? PALE : ORCLAIR);

		panneau(g, xb, by, bw, bh, Tera.FIN);
		if (!eveil()) tenues(g, xb, by, bw, bh); else if (confirme) confirmer(g, xb, by, bw, bh); else visages(g, xb, by, bw, bh);
	}

	private int colonnes() { int n = visages.get(sexe).size(); return n <= 6 ? 3 : n <= 8 ? 4 : 5; }

	private void visages(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int m = p(24), iw = w - 2 * m, ix = x + m, yy = y + p(28);
		for (String s : Suivi.couper(recit, Suivi.FIN, iw, 3)) { texte(g, s, Suivi.FIN, ix, yy, DOUX); yy += p(24); }
		// femme, homme
		int oy = y + p(98), oh = p(50), n = 0, ow = (iw - p(12)) / 2;
		for (int i = 0; i < 2; i++) {
			int q = i, ox = ix + i * (ow + p(12));
			boolean la = sexe == i, su = zone("sexe." + SEXES[i], ox, oy, ow, oh, () -> sexe(q));
			if (la) g.fillGradient(ox, oy, ox + ow, oy + oh, 0xFF6B5423, 0xFF33280D); else Suivi.rect(g, ox, oy, ow, oh, su ? 0x20FFFFFF : 0x40060B12);
			cadre(g, ox, oy, ow, oh, Suivi.trait(la ? 2 : 1), la ? OR : su ? BORD : LISERE);
			centre(g, tr("apparence." + SEXES[i]), la ? Suivi.GRAS : Suivi.BUT, ox + ow / 2, oy + oh / 2, la ? 0xFFFFF3D0 : su ? CLAIR : DOUX);
		}
		// les visages
		List<Visage> l = visages.get(sexe);
		int c = colonnes(), k = c == 3 ? p(132) : c == 4 ? p(118) : p(100), pas = k + p(c == 3 ? 20 : 12), gy = oy + oh + p(22), gx = x + (w - (c * pas - (pas - k))) / 2;
		for (Visage v : l) {
			int i = n++, cx = gx + i % c * pas, cy = gy + i / c * pas;
			boolean su = zone("visage." + v.id, cx, cy, k, k, () -> visage(i));
			cellule(g, cx, cy, k, su ? CLAIR : BORD, i == visage);
			Peaux.visage(g, Peaux.image(v.peau), cx + k / 2, cy + k / 2, su || i == visage ? k * 3 / 4 : k * 2 / 3);
			if (i == visage) { cadre(g, cx, cy, k, k, Suivi.trait(3), OR); coche(g, cx + k, cy); }
		}
		Visage v = l.get(visage);
		int ny = gy + p(2 * 152 + 18);
		centre(g, nom(v), GRAND, x + w / 2, ny, CLAIR);
		String s = String.join(", ", v.lignes.stream().map(q -> q == v.lignes.get(0) ? q : Character.toLowerCase(q.charAt(0)) + q.substring(1)).toList());
		ny += p(30);
		for (String q : Suivi.couper(s, Suivi.FIN, iw, 2)) { centre(g, q, Suivi.FIN, x + w / 2, ny, DOUX); ny += p(23); }
		int bb = p(58), b = y + h - bb - p(18);
		centre(g, note, Suivi.LETTRE, x + w / 2, b - p(24), PALE);
		bouton(g, tr("apparence.choisir"), "coche", ix, b, iw, bb, 1, zone("principal", ix, b, iw, bb, this::principal));
	}
	private String nom(Visage v) { return v.nom.isEmpty() ? tr("apparence.reflet", visage + 1) : v.nom; }
	private static void coche(GuiGraphicsExtractor g, int droite, int y) { int r = p(24); g.nextStratum(); Suivi.rect(g, droite - r, y, r, r, 0xFF33280D); signe(g, "coche", droite - r / 2, y + r / 2, 18, OR); }

	private void confirmer(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		Visage v = visages.get(sexe).get(visage);
		int m = p(24), iw = w - 2 * m, ix = x + m, mi = x + w / 2, k = p(196), yy = y + p(44);
		cellule(g, mi - k / 2, yy, k, OR, true);
		Peaux.visage(g, Peaux.image(v.peau), mi, yy + k / 2, k * 3 / 4);
		yy += k + p(56);
		centre(g, sur, GROS, mi, yy, Tera.TITRE);
		yy += p(48);
		for (String s : Suivi.couper(sur2, Suivi.BUT, iw, 2)) { centre(g, s, Suivi.BUT, mi, yy, CLAIR); yy += p(28); }
		yy += p(10);
		String s = fin;
		int l = large(s, Suivi.GRAS), a = mi - (l + p(28)) / 2;
		signe(g, "alerte", a + p(9), yy, 18, ORANGE);
		texte(g, s, Suivi.GRAS, a + p(28), yy, ORANGE);
		int bb = p(58), b = y + h - bb - p(18), rw = p(170);
		boolean attend = parti != 0 && Echange.maintenant() - parti < 3000;
		bouton(g, tr("apparence.retour"), "retour", ix, b, rw, bb, 0, zone("revenir", ix, b, rw, bb, this::revenir));
		bouton(g, tr("apparence.oui"), attend ? "sablier" : "coche", ix + rw + p(14), b, iw - rw - p(14), bb, attend ? 2 : 1, zone("principal", ix + rw + p(14), b, iw - rw - p(14), bb, this::principal) && !attend);
	}

	// ------------------------------------------------------------------ tenues et vitrine

	private void icone(GuiGraphicsExtractor g, Tenue t, int cx, int cy, int taille) {
		boolean ombre = !t.eu && genre.equals("tenues");
		if (t.id.isEmpty()) signe(g, "perso", cx, cy, taille > 60 ? 34 : 24, SIGNE);
		else if (t.modele.startsWith("elyndra:") && t.couleur < 0) { if (ombre) Dessins.ombre(g, t.modele, cx, cy, taille, 0xFF22374D); else Dessins.objet(g, t.modele, cx, cy, taille, false); }
		else { Dessins.objet(g, t.objet, cx, cy, taille); if (ombre) { g.nextStratum(); int q = p(taille); Suivi.rect(g, cx - q / 2, cy - q / 2, q, q, 0xB00A131E); } }
	}
	/** Une somme et sa pièce ; un prix qui n'est pas en pièces garde ses mots. Rend sa largeur. */
	private static int somme(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) {
		if (!s.matches("\\d{1,12}")) return texte(g, s, police, x, milieu, c);
		piece(g, x + p(10), milieu, 20);
		return p(28) + texte(g, argent(Long.parseLong(s)), police, x + p(28), milieu, c);
	}

	private void tenues(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		boolean vitrine = genre.equals("vitrine");
		int m = p(24), iw = w - 2 * m, ix = x + m, yy = y + p(28), reste = iw;
		String compte = vitrine ? bourse : tr("profil.sur", tenues.stream().filter(z -> z.eu && !z.id.isEmpty()).count(), tenues.size() - 1);
		int cl = large(vitrine && compte.matches("\\d{1,12}") ? argent(Long.parseLong(compte)) : compte, Suivi.GRAS) + (vitrine ? p(28) : 0);
		if (vitrine) somme(g, compte, Suivi.GRAS, x + w - m - cl, yy, ORCLAIR); else droite(g, compte, Suivi.FIN, x + w - m, yy, DOUX);
		reste -= cl + p(20);
		for (String s : Suivi.couper(recit, Suivi.FIN, reste, 2)) { texte(g, s, Suivi.FIN, ix, yy, DOUX); yy += p(24); }
		int k = p(74), pas = (iw - k) / (COLONNES - 1), saut = k + p(11), gy = y + p(88), rangees = (tenues.size() + COLONNES - 1) / COLONNES;
		haut = Math.clamp(haut, 0, Math.max(0, rangees - RANGEES));
		for (int i = haut * COLONNES; i < Math.min(tenues.size(), (haut + RANGEES) * COLONNES); i++) {
			Tenue t = tenues.get(i);
			int n = i, cx = ix + i % COLONNES * pas, cy = gy + (i / COLONNES - haut) * saut;
			boolean su = zone("tenue." + (t.id.isEmpty() ? "sans" : t.id), cx, cy, k, k, () -> cliquer("t" + t.id, t.eu && !(vitrine && t.la), () -> tenue(n), () -> { tenue(n); principal(); }));       // jamais un achat
			cellule(g, cx, cy, k, t.la ? OR : su ? CLAIR : t.eu ? 0xFF3F627F : 0xFF1C2C3D, i == tenue);
			icone(g, t, cx + k / 2, cy + k / 2, 48);
			if (t.la) coche(g, cx + k, cy);
		}
		if (rangees > RANGEES) {
			int th = RANGEES * saut - p(11), bt = Math.max(p(30), th * RANGEES / rangees);
			Suivi.rect(g, x + w - p(12), gy, p(4), th, 0x40000000);
			Suivi.rect(g, x + w - p(12), gy + (th - bt) * haut / (rangees - RANGEES), p(4), bt, LISERE);
		}
		// la tenue regardée
		Tenue t = tenues.get(tenue);
		int fy = gy + RANGEES * saut + p(4), fh = y + h - p(18) - fy, bb = p(50), b = fy + fh - bb - p(12), tx = ix + p(118);
		Suivi.rect(g, ix, fy, iw, fh, 0xB0060B12);
		cadre(g, ix, fy, iw, fh, Suivi.trait(1), LISERE);
		icone(g, t, ix + p(60), fy + (fh - bb) / 2 - p(4), 80);
		int tw = iw - p(134);
		int tc = t.eu || vitrine ? RARETES[t.rarete] : DOUX;
		if (large(t.nom, GRAND) <= tw) texte(g, t.nom, GRAND, tx, fy + p(28), tc); else coupe(g, t.nom, Suivi.GRAS, tx, fy + p(28), tw, tc);
		yy = fy + p(56);
		if (!t.id.isEmpty()) { texte(g, tr("profil.rarete" + t.rarete), Suivi.LETTRE, tx, yy, PALE); yy += p(26); }
		String s = t.eu || t.ou.isEmpty() ? t.texte : t.ou;
		for (String q : Suivi.couper(s, Suivi.FIN, tw, 2)) { texte(g, q, Suivi.FIN, tx, yy, t.eu || t.ou.isEmpty() ? DOUX : REFUS); yy += p(24); }
		boolean nue = t.id.isEmpty(), bon = vitrine ? t.eu ? !t.la : !t.cher : t.eu && !(nue && t.la);
		String q = vitrine ? t.la ? "apparence.portee" : t.eu ? "profil.porter" : t.cher ? "apparence.cher" : "apparence.acheter" : !t.eu ? "profil.pasatoi" : nue && t.la ? "apparence.rien" : nue || t.la ? "profil.enlever" : "profil.porter";
		int bw = p(230), bx = ix + iw - bw - p(12);
		if (t.eu && !t.la && !nue && novice()) droite(g, tr("double.porter"), Suivi.LETTRE, bx - p(18), b + bb / 2, PALE);
		if (!t.prix.isEmpty()) somme(g, t.prix, GROS, tx, b + bb / 2, t.cher ? REFUS : ORCLAIR);
		bouton(g, tr(q), !bon ? t.la ? "coche" : t.cher ? null : "cadenas" : nue || t.la ? null : t.eu ? "coche" : "sac", bx, b, bw, bb, !bon ? 2 : nue || !vitrine && t.la ? 0 : 1, zone("principal", bx, b, bw, bb, this::principal) && bon);
	}
}
