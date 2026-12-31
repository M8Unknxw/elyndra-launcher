package fr.elyndra.client;

import static fr.elyndra.client.Forge.court;
import static fr.elyndra.client.Forge.defile;
import static fr.elyndra.client.Forge.rang;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Le courrier : les lettres à gauche, celle qu'on lit à droite, avec ce qu'elle contient. Un clic sur une chose la prend ; « Prendre » vide la lettre ; « Tout prendre », toutes.
 * On n'envoie que le numéro d'une lettre et d'une chose jointe : le serveur (ElyndraCore, Courrier) sait ce que c'est et vérifie tout.
 */
final class EcranCourrier extends EcranMenu {
	private static final int L = 1240, H = 716, VUES = 7;

	private record Lettre(int i, String de, String titre, long date, boolean lue, boolean reste) {}
	private record Piece(int k, String t, int n, String nom, Apparence v, ItemStack bulle, boolean pris) {}
	private record Ouverte(int i, String texte, List<Piece> pieces, boolean don) {}

	private int jeton, choix, haut, hautTexte, texteMax;
	private List<Lettre> lettres = List.of();
	private @Nullable Ouverte ouverte;
	/** offrir : il peut envoyer un cadeau à un ami. Un cadeau reçu (don) se refuse tant qu'il y reste quelque chose. */
	private boolean abime, sur, offrir;
	private long attente, demandeA;

	private final Decors decor = new Decors();

	EcranCourrier(JsonObject d) { super("courrier", d); lire(d); }

	@Override
	void lire(JsonObject d) {
		int j = nombre(d, "jeton", 0, Integer.MAX_VALUE);
		List<Lettre> l = new ArrayList<>();
		for (JsonElement x : liste(d, "lettres", 200)) { JsonObject o = x.getAsJsonObject(); l.add(new Lettre(nombre(o, "i", 1, Integer.MAX_VALUE), mot(o, "de", 80), mot(o, "titre", 120), somme(o, "date"), oui(o, "lue"), oui(o, "reste"))); }
		Ouverte q = null;
		if (d.has("ouverte")) {
			JsonObject o = d.getAsJsonObject("ouverte");
			List<Piece> p = new ArrayList<>();
			for (JsonElement x : liste(o, "pieces", 40)) {
				JsonObject y = x.getAsJsonObject();
				Apparence v = Apparence.lire(y.get("v"));
				p.add(new Piece(nombre(y, "k", 1, Integer.MAX_VALUE), mot(y, "t", 20), nombre(y, "n", 1, 99999999), mot(y, "nom", 120), v, objet(mot(y, "b", 40000)), oui(y, "pris")));
			}
			q = new Ouverte(nombre(o, "i", 1, Integer.MAX_VALUE), mot(o, "texte", 1600), List.copyOf(p), oui(o, "don"));
		}
		int avant = choix;
		if (q != null && (ouverte == null || ouverte.i != q.i)) for (Lettre x : lettres) if (x.i == q.i && !x.lue) decor.moment();
		boolean voulu = ouverte != null && choix != ouverte.i && l.stream().anyMatch(x -> x.i == avant);         // il a déjà cliqué ailleurs : cette réponse est pour la lettre d'avant
		jeton = j; lettres = List.copyOf(l); ouverte = q; abime = oui(d, "abime"); offrir = oui(d, "offrir"); attente = 0;
		if (!voulu) choix = q == null ? 0 : q.i;
		if (choix != avant) { sur = false; hautTexte = 0; montrer(); }
		haut = Math.clamp(haut, 0, Math.max(0, lettres.size() - VUES));
	}
	/** L'objet entier, seulement pour sa bulle. Illisible : pas de bulle, rien de plus. */
	private ItemStack objet(String s) {
		if (s.isEmpty() || net.minecraft.client.Minecraft.getInstance().level == null) return ItemStack.EMPTY;
		try {
			CompoundTag t = NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(s)), NbtAccounter.create(1 << 20));
			return ItemStack.CODEC.parse(net.minecraft.client.Minecraft.getInstance().level.registryAccess().createSerializationContext(NbtOps.INSTANCE), t).result().orElse(ItemStack.EMPTY);
		} catch (IOException | RuntimeException e) { return ItemStack.EMPTY; }
	}

	// ------------------------------------------------------------------ gestes

	private int rangDe(int i) { for (int k = 0; k < lettres.size(); k++) if (lettres.get(k).i == i) return k; return -1; }
	private @Nullable Lettre lue() { int k = rangDe(choix); return k < 0 ? null : lettres.get(k); }
	private boolean la() { return ouverte != null && ouverte.i == choix; }
	/** La lettre choisie reste visible dans la liste. */
	private void montrer() { int k = rangDe(choix); if (k >= 0) haut = Math.clamp(haut, Math.max(0, k - VUES + 1), k); }
	private boolean occupe() { return Echange.maintenant() < attente; }
	private boolean envoyer(String action, String... x) {
		if (occupe()) return false;
		String[] y = java.util.Arrays.copyOf(x, x.length + 2);
		y[x.length] = "j"; y[x.length + 1] = String.valueOf(jeton);
		if (!demander(action, y)) return false;
		attente = Echange.maintenant() + 1500;
		return true;
	}
	private void choisir(int i) { if (i == choix) return; choix = i; sur = false; hautTexte = 0; taire(); Echange.clic(1.1F); montrer(); }
	private void prendre(int k) {
		Lettre l = lue();
		if (l == null || !la() || !l.reste) { Echange.clic(.6F); return; }
		sur = false;
		if (k == 0 ? envoyer("prendre", "i", String.valueOf(l.i)) : envoyer("prendre", "i", String.valueOf(l.i), "k", String.valueOf(k))) Echange.clic(1.2F);
	}
	private void tout() { if (lettres.stream().noneMatch(Lettre::reste)) Echange.clic(.6F); else if (envoyer("tout")) Echange.clic(1.2F); }
	private void effacer() {
		Lettre l = lue();
		if (l == null || !la()) return;
		boolean refus = l.reste && ouverte.don;
		if (l.reste && !refus) { dire(tr("courrier.dabord"), false); return; }
		long t = Echange.maintenant();
		if (!sur) { sur = true; demandeA = t; Echange.clic(1.1F); return; }
		if (t - demandeA < 400) return;                                                                  // un double clic n'efface rien
		if (envoyer(refus ? "refuser" : "effacer", "i", String.valueOf(l.i))) { sur = false; Echange.clic(1); }
	}
	@Override boolean ailleurs() { sur = false; return true; }

	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key(), pas = c == GLFW.GLFW_KEY_DOWN ? 1 : c == GLFW.GLFW_KEY_UP ? -1 : 0;
		if (pas != 0 && !lettres.isEmpty()) { choisir(lettres.get(Math.clamp(rangDe(choix) + pas, 0, lettres.size() - 1)).i); return true; }
		if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) { prendre(0); return true; }
		if (c == GLFW.GLFW_KEY_DELETE) { effacer(); return true; }
		if (c == GLFW.GLFW_KEY_ESCAPE && sur) { sur = false; return true; }
		return super.keyPressed(k);
	}
	private int listeX, listeW;
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		int d = v > 0 ? -1 : v < 0 ? 1 : 0;
		if (mx >= listeX && mx < listeX + listeW) haut = Math.clamp(haut + d, 0, Math.max(0, lettres.size() - VUES));
		else hautTexte = Math.clamp(hautTexte + d, 0, texteMax);
		return true;
	}

	// ------------------------------------------------------------------ dessin

	private static String quand(long date) {
		long m = Math.max(0, (System.currentTimeMillis() - date) / 60000);
		return m < 2 ? tr("courrier.instant") : m < 60 ? tr("courrier.min", m) : m < 1440 ? tr("courrier.heures", m / 60) : m < 2880 ? tr("courrier.hier") : tr("courrier.jours", m / 1440);
	}

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		if (ouverte != null && !la() && lue() != null && !occupe()) envoyer("lire", "i", String.valueOf(choix));
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		fenetre(g, x, y, w, h, Decors.PAPIER);
		decor.courrier(g, x, y + p(60), w, y + h);
		signe(g, "lettre", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, tr("courrier"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		if (offrir) {
			String s = tr("courrier.offrir");
			int ow = large(s, Suivi.BUT) + p(56), ox = x + w - p(62) - ow;
			bouton(g, s, "coffre", ox, y + p(14), ow, p(36), 3, zone("offrir", ox, y + p(14), ow, p(36), () -> { if (envoyer("offrir")) Echange.clic(1.2F); }));
		}
		int cy = y + p(66), ch = h - p(66) - m, a = p(410), bx = x + m + a + p(14), b = w - 2 * m - a - p(14);
		listeX = x + m; listeW = a;
		if (lettres.isEmpty()) {
			int mi = x + w / 2, my = cy + ch / 2;
			panneau(g, x + m, cy, w - 2 * m, ch, FIN);
			signe(g, abime ? "alerte" : "lettreouverte", mi, my - p(56), 34, abime ? ORANGE : SIGNE);
			centre(g, tr(abime ? "courrier.abime" : "courrier.vide"), GRAND, mi, my - p(6), CLAIR);
			centre(g, tr(abime ? "courrier.abime2" : "courrier.vide2"), Suivi.FIN, mi, my + p(30), DOUX);
			return;
		}
		panneau(g, x + m, cy, a, ch, FIN);
		panneau(g, bx, cy, b, ch, FIN);
		int rh = p(70), pas = p(76), rx = x + m + p(12), rw = a - p(24) - (lettres.size() > VUES ? p(8) : 0);
		for (int i = 0; i < VUES && haut + i < lettres.size(); i++) ligne(g, lettres.get(haut + i), rx, cy + p(12) + i * pas, rw, rh);
		defile(g, x + m + a - p(11), cy + p(12), pas * VUES - p(6), haut, VUES, lettres.size());
		boolean reste = lettres.stream().anyMatch(Lettre::reste);
		int by = cy + ch - p(62), bw = a - p(24);
		boolean dessus = zone("tout", rx, by, bw, p(50), this::tout);
		bouton(g, tr("courrier.tout"), null, rx, by, bw, p(50), reste ? 0 : 2, dessus && reste);
		Lettre l = lue();
		if (l != null) lettre(g, l, bx, cy, b, ch);
		if (la()) decor.sceau(g, bx + b - p(72), cy + p(48));
	}

	private void ligne(GuiGraphicsExtractor g, Lettre l, int x, int y, int w, int h) {
		rang(g, l.i == choix, zone("lettre." + l.i, x, y, w, h, () -> choisir(l.i)), x, y, w, h);
		signe(g, l.lue ? "lettreouverte" : "lettre", x + p(30), y + h / 2, 24, l.lue ? 0xFF6F8BA3 : ORCLAIR);
		int tw = w - p(60) - p(l.reste ? 48 : 14);
		texte(g, court(l.titre, l.lue ? Suivi.BUT : Suivi.GRAS, tw), l.lue ? Suivi.BUT : Suivi.GRAS, x + p(60), y + p(23), l.lue ? DOUX : CLAIR);
		texte(g, court(l.de + ", " + quand(l.date), Suivi.FIN, tw), Suivi.FIN, x + p(60), y + p(48), PALE);
		if (l.reste) signe(g, "coffre", x + w - p(26), y + h / 2, 24, OR);
	}

	private void lettre(GuiGraphicsExtractor g, Lettre l, int x, int y, int w, int h) {
		int m = p(22), bx = x + m, n = w - 2 * m, by = y + h - p(62);
		texte(g, court(l.titre, GRAND, n), GRAND, bx, y + p(32), CLAIR);
		texte(g, court(tr("courrier.de", l.de) + ", " + quand(l.date), Suivi.FIN, n), Suivi.FIN, bx, y + p(62), ORCLAIR);
		filet(g, bx, y + p(82), n);
		Ouverte o = la() ? ouverte : null;
		if (o != null) {
			int combien = o.pieces.size(), colonnes = combien > 6 ? 3 : 2, rangs = (combien + colonnes - 1) / colonnes, rh = p(58), pas = p(64), py = by - p(36) - rangs * pas;
			int lignes = Math.max(1, ((combien > 0 ? py - p(34) : by - p(36)) - y - p(94)) / p(29));
			List<String> t = new ArrayList<>();
			for (String q : o.texte.split("\n")) t.addAll(Suivi.couper(q, Suivi.BUT, n - p(12), 60));
			texteMax = Math.max(0, t.size() - lignes);
			hautTexte = Math.min(hautTexte, texteMax);
			for (int i = 0; i < lignes && hautTexte + i < t.size(); i++) texte(g, t.get(hautTexte + i), Suivi.BUT, bx, y + p(108) + i * p(29), DOUX);
			defile(g, bx + n - p(4), y + p(96), lignes * p(29), hautTexte, lignes, t.size());
			if (combien > 0) {
				partie(g, tr("courrier.dedans"), bx, py - p(18), n);
				int e = p(10), pw = (n - (colonnes - 1) * e) / colonnes;
				ItemStack bulle = null;
				for (int i = 0; i < combien; i++) if (piece(g, o.pieces.get(i), bx + i % colonnes * (pw + e), py + i / colonnes * pas, pw, rh)) bulle = o.pieces.get(i).bulle;
				if (bulle != null && !bulle.isEmpty()) g.setTooltipForNextFrame(minecraft.font, bulle, souris(false), souris(true));
			}
		}
		String mot = mot();
		if (mot != null) for (String q : Suivi.couper(mot, Suivi.FIN, n, 1)) texte(g, q, Suivi.FIN, bx, by - p(20), motBien() ? VERT : REFUS);
		boolean refus = l.reste && o != null && o.don;
		String oui = tr(refus ? "courrier.surrefus" : "courrier.sur");
		int ew = Math.max(p(150), large(oui, Suivi.BUT) + p(28)), pw = p(260);
		boolean da = zone("effacer", bx, by, ew, p(50), this::effacer);
		bouton(g, sur ? oui : tr(refus ? "courrier.refuser" : "courrier.effacer"), null, bx, by, ew, p(50), l.reste && !refus ? 2 : sur ? 0 : 3, da && (refus || !l.reste));
		if (o == null || o.pieces.isEmpty()) return;
		boolean db = zone("prendre", bx + n - pw, by, pw, p(50), () -> prendre(0));
		bouton(g, tr(l.reste ? "courrier.prendre" : "courrier.pris"), l.reste ? null : "coche", bx + n - pw, by, pw, p(50), l.reste && !occupe() ? 1 : 2, db && l.reste);
	}

	/** Vrai : la souris est dessus. */
	private boolean piece(GuiGraphicsExtractor g, Piece q, int x, int y, int w, int h) {
		boolean dessus = q.pris ? dessus(x, y, w, h) : zone("piece." + q.k, x, y, w, h, () -> prendre(q.k));
		Suivi.rect(g, x, y, w, h, q.pris ? 0x40060B12 : 0x90060B12);
		if (dessus && !q.pris) Suivi.rect(g, x, y, w, h, 0x14FFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), dessus && !q.pris ? OR : FIN);
		int k = p(46), kx = x + p(6), ky = y + (h - k) / 2, cx = kx + k / 2, my = ky + k / 2;
		cellule(g, kx, ky, k, q.pris ? 0xFF2B3947 : 0xFF3F627F, false);
		boolean somme = q.t.equals("pieces");
		if (somme) Tera.piece(g, cx, my, 32);
		else if (!q.v.vide()) q.v.dessiner(g, cx, my, 38);
		else signe(g, q.t.equals("cle") ? "cle" : q.t.equals("marques") ? "glyphe" : q.t.equals("objet") ? "sac" : "collection", cx, my, 24, q.t.equals("marques") ? Forge.VIOLET : ORCLAIR);
		boolean objet = q.t.equals("objet") || q.t.equals("cle");
		if (objet && !q.pris) Tera.nombre(g, q.n, kx, ky, k);
		if (q.pris) { g.nextStratum(); Suivi.rect(g, kx, ky, k, k, 0xA00A131E); signe(g, "coche", cx, my, 24, VERT); }
		String nom = somme ? tr("courrier.pieces", argent(q.n)) : q.t.equals("marques") ? tr("courrier.marques", argent(q.n)) : q.nom.isEmpty() ? q.v.nom() : q.nom, sous = q.pris ? tr("courrier.pris") : objet || somme || q.t.equals("marques") ? "" : tr("courrier.cadeau");
		int tx = x + p(62), tw = w - p(70);
		if ((somme || q.t.equals("marques")) && large(nom, Suivi.GRAS) > tw) nom = argent(q.n);              // une grosse somme, à l'étroit : le nombre entier, sans le mot
		texte(g, court(nom, Suivi.GRAS, tw), Suivi.GRAS, tx, y + (sous.isEmpty() ? h / 2 : p(19)), q.pris ? GRIS : CLAIR);
		if (!sous.isEmpty()) texte(g, court(sous, Suivi.FIN, tw), Suivi.FIN, tx, y + p(41), q.pris ? VERT : PALE);
		return dessus;
	}
}
