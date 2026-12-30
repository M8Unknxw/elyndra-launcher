package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Envoyer un cadeau à un ami, par le courrier : son sac à gauche et ce qui voyage encore, l'ami puis le cadeau à droite. Serveur : ElyndraCore, CadeauMod.
 * Comme à l'échange : clic gauche, toute la pile ; clic droit ou molette, un de plus. On n'envoie que des numéros de case : le serveur relit l'objet et vérifie tout.
 */
final class EcranCadeau extends EcranEtal {
	private static final int L = 1060, H = 660, VUES = 8, ROUTES = 3;

	/** dans : jours à attendre avant de pouvoir lui offrir quelque chose. */
	private record Ami(UUID u, String nom, int dans) {}
	private record Pose(int s, int n) {}
	private record Chose(Apparence v, int n) {}
	private record Voyage(int i, String nom, long fin, List<Chose> choses) {}

	private int max = 3, lettres, minutes, reste, haut, hautRoute;
	private String ferme = "", motEcrit = "", sur = "";
	private long surA, recu;
	private boolean ecrit;
	private List<Ami> amis = List.of();
	private @Nullable UUID ami;
	private List<Pose> poses = List.of();
	private Set<Integer> refuses = Set.of();
	private List<Voyage> route = List.of();

	EcranCadeau(JsonObject d) { super("cadeau", d); lire(d); }

	private static String de(String cle, Object... a) { return tr("cadeau." + cle, a); }

	@Override
	void lire(JsonObject d) {
		int j = nombre(d, "jeton", 0, Integer.MAX_VALUE), mx = nombre(d, "max", 1, 6), le = nombre(d, "lettres", 0, 120), mi = nombre(d, "minutes", 0, 99999), re = nombre(d, "reste", 0, 99999);
		String f = mot(d, "ferme", 160), qui = mot(d, "ami", 36);
		List<Ami> a = new ArrayList<>();
		for (JsonElement x : liste(d, "amis", 1000)) { JsonObject o = x.getAsJsonObject(); a.add(new Ami(UUID.fromString(mot(o, "u", 36)), mot(o, "n", 40), nombre(o, "dans", 1, 99999, 0))); }
		List<Pose> q = new ArrayList<>();
		for (JsonElement x : liste(d, "pose", 6)) { JsonObject o = x.getAsJsonObject(); q.add(new Pose(nombre(o, "s", 0, 35), nombre(o, "n", 1, 99))); }
		Set<Integer> non = new HashSet<>();
		for (JsonElement x : liste(d, "non", 36)) non.add(x.getAsInt());
		List<Voyage> r = new ArrayList<>();
		for (JsonElement x : liste(d, "route", 40)) {
			JsonObject o = x.getAsJsonObject();
			List<Chose> c = new ArrayList<>();
			for (JsonElement y : liste(o, "pieces", 12)) { JsonObject p = y.getAsJsonObject(); c.add(new Chose(Apparence.lire(p.get("v")), nombre(p, "n", 1, 99))); }
			r.add(new Voyage(nombre(o, "i", 0, 999), mot(o, "n", 40), somme(o, "fin"), List.copyOf(c)));
		}
		UUID u = qui.isEmpty() ? null : UUID.fromString(qui);
		boolean autre = u == null ? ami != null : !u.equals(ami);
		jeton = j; max = mx; lettres = le; minutes = mi; reste = re; ferme = f; amis = List.copyOf(a); ami = u; poses = List.copyOf(q); refuses = non; route = List.copyOf(r);
		recu = Echange.maintenant(); sur = "";
		libre();
		if (autre) { neuve(); ecrit = false; }                                               // l'autre page vient sous la souris : un clic parti trop tôt ne fait rien
		haut = Math.clamp(haut, 0, Math.max(0, amis.size() - VUES));
		hautRoute = Math.clamp(hautRoute, 0, Math.max(0, route.size() - ROUTES));
		if (oui(d, "parti")) { motEcrit = ""; reussi(de("parti", attente())); }
	}
	@Override int plus() { return 0; }

	// ------------------------------------------------------------------ gestes

	private static ItemStack sac(int s) { var j = net.minecraft.client.Minecraft.getInstance().player; return j == null ? ItemStack.EMPTY : j.getInventory().getItem(s); }
	private int pose(int s) { for (Pose q : poses) if (q.s == s) return q.n; return 0; }
	private void poser(int s, int n) {
		if (!ferme.isEmpty()) { non(); return; }
		if (refuses.contains(s)) { non(); dire(de("reste"), false); return; }
		n = Math.clamp(n, 0, sac(s).getCount());
		if (n == pose(s)) non(); else if (pose(s) == 0 && poses.size() >= max) { non(); dire(de("trop"), false); } else envoyer("poser", "s", s, "n", n);
	}
	private boolean certain(String quoi) {
		long t = Echange.maintenant();
		if (!sur.equals(quoi)) { sur = quoi; surA = t; taire(); Echange.clic(1.1F); return false; }
		return t - surA >= 500;                                                              // un double clic n'envoie rien
	}
	private void choisir(Ami a) { if (a.dans > 0) { non(); dire(de("jeune", jours(a.dans)), false); } else envoyer("ami", "u", a.u); }
	private void partir() { ecrit = false; if (poses.isEmpty()) { non(); dire(de("rien"), false); } else if (certain("envoyer")) envoyer("envoyer", "t", motEcrit.strip()); }
	private void reprendre(int i) { if (certain("reprendre." + i)) envoyer("reprendre", "i", i); }

	@Override protected boolean ecrit() { return ecrit; }
	@Override boolean ailleurs() { ecrit = false; sur = ""; return true; }
	private void taper(String s) { for (int c : s.codePoints().toArray()) if (c >= 32 && c != 127 && c != '§' && motEcrit.length() + Character.charCount(c) <= lettres) motEcrit += Character.toString(c); }
	@Override public boolean charTyped(CharacterEvent c) { if (ecrit) taper(c.codepointAsString()); return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (ecrit) {
			if (c == GLFW.GLFW_KEY_ESCAPE || c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) ecrit = false;
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !motEcrit.isEmpty()) motEcrit = motEcrit.substring(0, motEcrit.offsetByCodePoints(motEcrit.length(), -1));
			else if (c == GLFW.GLFW_KEY_V && (k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) taper(minecraft.keyboardHandler.getClipboard());
			return true;
		}
		if (c == GLFW.GLFW_KEY_ESCAPE && !sur.isEmpty()) { sur = ""; return true; }
		return super.keyPressed(k);
	}
	private int routeY, droiteX;
	@Override
	public boolean mouseScrolled(double x, double y, double h, double v) {
		if (v == 0) return true;
		int d = v > 0 ? 1 : -1;
		String s = sous();
		if (s != null && (s.startsWith("sac.") || s.startsWith("pose."))) { int n = Integer.parseInt(s.substring(s.indexOf('.') + 1)); if (!sac(n).isEmpty()) poser(n, pose(n) + d); }
		else if (mx >= droiteX) haut = Math.clamp(haut - d, 0, Math.max(0, amis.size() - VUES));
		else if (my >= routeY) hautRoute = Math.clamp(hautRoute - d, 0, Math.max(0, route.size() - ROUTES));
		return true;
	}

	// ------------------------------------------------------------------ dessin

	private static String jours(int n) { return de(n > 1 ? "jours" : "jour", n); }
	private String attente() { return minutes % 60 == 0 && minutes > 0 && minutes < 1440 ? de("heures", minutes / 60) : duree(minutes * 60_000L); }

	@Override
	void page(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(24)), m = p(20), pas = p(58);
		fenetre(g, x, y, w, h, OR);
		entete(g, "coffre", tr("cadeau"), x, y, w, false);
		boolean lc = zone("courrier", x + w - p(90), y + p(14), p(36), p(36), () -> { if (demander("courrier", "j", String.valueOf(jeton))) Echange.clic(1.2F); });
		signe(g, "lettre", x + w - p(72), y + p(32), 24, lc ? CLAIR : DOUX);
		int cy = y + p(66), ch = h - p(66) - m, a = 9 * pas + p(28), ah = p(38) + 4 * pas + p(20), ax = x + m, rx = ax + a + p(14), c = x + w - m - rx;
		droiteX = rx;
		panneau(g, ax, cy, a, ah, FIN);
		texte(g, de("tonsac"), Suivi.GRAS, ax + p(16), cy + p(20), Tera.TITRE);
		droite(g, de("aidesac"), Suivi.LETTRE, ax + a - p(16), cy + p(20), PALE);
		for (int i = 0; i < 36; i++) {
			int s = i < 27 ? i + 9 : i - 27, qx = ax + p(14) + i % 9 * pas, qy = cy + p(38) + i / 9 * pas + (i >= 27 ? p(8) : 0), q = pas - p(4), mis = pose(s);
			ItemStack it = sac(s);
			boolean plein = !it.isEmpty(), non = refuses.contains(s) || !ferme.isEmpty(), la = plein && zone("sac." + s, qx, qy, q, q, () -> poser(s, sac(s).getCount()), () -> poser(s, pose(s) + 1));
			cellule(g, qx, qy, q, la && !non ? BORD : 0xFF263A50, mis > 0);
			if (!plein) continue;
			objet(g, it, qx + q / 2, qy + q / 2, 48);
			int b = Suivi.trait(1);
			if (non) Suivi.rect(g, qx + b, qy + b, q - 2 * b, q - 2 * b, 0xB80A131E);
			else Tera.nombre(g, it.getCount() - mis, qx, qy, q);
			if (la) viser(it);
		}
		enRoute(g, ax, cy + ah + p(14), a, ch - ah - p(14));
		panneau(g, rx, cy, c, ch, FIN);
		int bx = rx + p(20), k = c - p(40);
		if (!ferme.isEmpty()) {
			signe(g, "sablier", rx + c / 2, cy + ch / 2 - p(60), 34, SIGNE);
			if (!nouvelle(g, bx, cy + ch / 2, k, 3)) lignes(g, ferme, Suivi.BUT, bx, cy + ch / 2, k, p(28), 3, CLAIR, true);
		} else if (ami == null) liste(g, bx, cy, k, ch);
		else cadeau(g, bx, cy, k, ch);
	}
	private void objet(GuiGraphicsExtractor g, ItemStack it, int cx, int cy, int taille) {
		int t = p(taille);
		g.pose().pushMatrix();
		g.pose().translate(cx - t / 2F, cy - t / 2F);
		g.pose().scale(t / 16F);
		g.fakeItem(it, 0, 0);
		g.pose().popMatrix();
		g.nextStratum();
	}

	private void liste(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		texte(g, de("pourqui"), GRAND, x, y + p(28), CLAIR);
		if (amis.isEmpty()) {
			signe(g, "groupe", x + w / 2, y + h / 2 - p(50), 34, SIGNE);
			lignes(g, de("personne"), Suivi.BUT, x, y + h / 2, w, p(28), 3, DOUX, true);
			return;
		}
		int rh = p(52), pas = p(58), haute = y + p(54), rw = w - (amis.size() > VUES ? p(12) : 0);
		for (int i = 0; i < VUES && haut + i < amis.size(); i++) {
			Ami q = amis.get(haut + i);
			int ry = haute + i * pas;
			rang(g, false, zone("ami." + q.nom, x, ry, rw, rh, () -> choisir(q)) && q.dans == 0, x, ry, rw, rh);
			EcranAmis.tete(g, q.u, x + p(10), ry, rh, 32, q.dans > 0 ? 0xFF2B3947 : BORD);
			String s = q.dans > 0 ? de("dans", jours(q.dans)) : "";
			int l = s.isEmpty() ? 0 : large(s, Suivi.FIN) + p(14);
			coupe(g, q.nom, Suivi.GRAS, x + p(58), ry + rh / 2, rw - p(70) - l, q.dans > 0 ? GRIS : CLAIR);
			if (l > 0) droite(g, s, Suivi.FIN, x + rw - p(12), ry + rh / 2, PALE);
		}
		defile(g, x + w - p(4), haute, VUES * pas - p(6), haut, VUES, amis.size());
		if (!nouvelle(g, x, y + h - p(26), w, 1)) centre(g, encore(), Suivi.FIN, x + w / 2, y + h - p(26), PALE);
	}
	private String encore() { return de(reste > 1 ? "encores" : "encore", reste); }

	private void cadeau(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		String nom = amis.stream().filter(q -> q.u.equals(ami)).map(Ami::nom).findFirst().orElse("");
		int by = y + h - p(68), rh = p(56), py = y + p(16);
		EcranAmis.tete(g, ami, x + p(2), py, rh, 40, OR);
		int l = lien(g, "changer", de("changer"), x + w, py + rh / 2, SIGNE, () -> envoyer("ami", "u", ""));
		texte(g, de("pour"), Suivi.FIN, x + p(58), py + p(16), DOUX);
		coupe(g, nom, Suivi.GRAS, x + p(58), py + p(40), w - p(70) - l, CLAIR);
		partie(g, de("ton"), x, y + p(98), w);
		int hautes = y + p(116), pas = Math.min(p(62), (by - p(150) - hautes) / max), k = pas - p(6);
		for (int i = 0; i < max; i++) {
			int ry = hautes + i * pas;
			if (i >= poses.size()) {
				Suivi.rect(g, x, ry, w, k, 0x40060B12);
				cadre(g, x, ry, w, k, Suivi.trait(1), 0xFF1F3347);
				if (i == poses.size()) centre(g, de(i == 0 ? "choisis" : "encoreun"), Suivi.FIN, x + w / 2, ry + k / 2, i == 0 ? SIGNE : PALE);
				continue;
			}
			Pose q = poses.get(i);
			ItemStack it = sac(q.s);
			boolean la = zone("pose." + q.s, x, ry, w, k, () -> poser(q.s, 0), () -> poser(q.s, pose(q.s) - 1));
			Suivi.rect(g, x, ry, w, k, 0x90060B12);
			cadre(g, x, ry, w, k, Suivi.trait(1), la ? OR : 0xFF6B5423);
			objet(g, it, x + k / 2 + p(4), ry + k / 2, Math.min(38, 38 * k / p(46)));
			String s = q.n > 1 ? de("fois", q.n) : "";
			int sl = s.isEmpty() ? 0 : large(s, Suivi.GRAS) + p(12);
			coupe(g, it.getHoverName().getString(), Suivi.GRAS, x + k + p(12), ry + k / 2, w - k - p(56) - sl, CLAIR);
			if (sl > 0) droite(g, s, Suivi.GRAS, x + w - p(40), ry + k / 2, ORCLAIR);
			signe(g, "croix", x + w - p(20), ry + k / 2, 18, la ? CLAIR : 0xFF4A6178);
			if (la) viser(it);
		}
		int fy = by - p(66), fh = p(46);
		if (!nouvelle(g, x, fy - p(48), w, 2)) lignes(g, de("arrive", attente()), Suivi.FIN, x, fy - p(48), w, p(25), 2, PALE, true);
		if (lettres > 0) {
			boolean s = zone("mot", x, fy, w, fh, () -> { if (!ecrit) { ecrit = true; Echange.clic(1); } });
			int t = Suivi.trait(ecrit ? 2 : 1), tx = x + p(46), tw = w - p(60);
			Suivi.rect(g, x + t, fy + t, w - 2 * t, fh - 2 * t, 0xD0050A11);
			cadre(g, x, fy, w, fh, t, ecrit ? OR : s ? SIGNE : BORD);
			signe(g, "crayon", x + p(24), fy + fh / 2, 18, SIGNE);
			String q = motEcrit;
			while (!q.isEmpty() && large(q, Suivi.BUT) > tw) q = q.substring(q.offsetByCodePoints(0, 1));       // on voit toujours la fin
			int ql = q.isEmpty() ? 0 : texte(g, q, Suivi.BUT, tx, fy + fh / 2, CLAIR);
			if (q.isEmpty()) coupe(g, de("mot"), Suivi.BUT, tx + (ecrit ? p(5) : 0), fy + fh / 2, tw, PALE);
			if (ecrit && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, tx + ql + p(1), fy + p(12), Suivi.trait(2), fh - p(24), CLAIR);
		}
		boolean pret = !poses.isEmpty(), la = zone("envoyer", x, by, w, p(50), this::partir);
		bouton(g, court(sur.equals("envoyer") ? de("certain", nom) : de("envoyer"), Suivi.GRAS, w - p(20)), null, x, by, w, p(50), pret && !occupe() ? 1 : 2, la && pret);
	}

	private void enRoute(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		routeY = y;
		panneau(g, x, y, w, h, FIN);
		int bx = x + p(16), k = w - p(32);
		texte(g, de("route"), Suivi.GRAS, bx, y + p(22), Tera.TITRE);
		if (route.isEmpty()) { lignes(g, de("aucun"), Suivi.FIN, bx, y + p(58), k, p(25), 4, DOUX, false); return; }
		int rh = p(66), pas = p(72), rw = k - (route.size() > ROUTES ? p(10) : 0);
		for (int i = 0; i < ROUTES && hautRoute + i < route.size(); i++) {
			Voyage v = route.get(hautRoute + i);
			int ry = y + p(42) + i * pas, cote = p(46), vues = Math.min(3, v.choses.size());
			Suivi.rect(g, bx, ry, rw, rh, 0x90060B12);
			cadre(g, bx, ry, rw, rh, Suivi.trait(1), FIN);
			for (int n = 0; n < vues; n++) {
				int kx = bx + p(10) + n * (cote + p(4)), ky = ry + (rh - cote) / 2;
				cellule(g, kx, ky, cote, 0xFF3F627F, false);
				Chose q = v.choses.get(n);
				if (q.v.vide()) signe(g, "sac", kx + cote / 2, ky + cote / 2, 24, SIGNE); else q.v.dessiner(g, kx + cote / 2, ky + cote / 2, 36);
				Tera.nombre(g, q.n, kx, ky, cote);
			}
			boolean certain = sur.equals("reprendre." + v.i);
			String mot = de(certain ? "certainreprendre" : "reprendre");
			int bw = Math.max(p(116), large(mot, Suivi.BUT) + p(24)), tx = bx + p(10) + vues * (cote + p(4)) + p(8), tw = bx + rw - p(20) - bw - tx;
			long reste = Math.max(0, v.fin - (Echange.maintenant() - recu));
			coupe(g, v.nom, Suivi.GRAS, tx, ry + rh / 2 - p(12), tw, CLAIR);
			coupe(g, reste == 0 ? de("bientot") : de("arrivedans", duree(reste + 59_999)), Suivi.FIN, tx, ry + rh / 2 + p(12), tw, PALE);
			boolean la = zone("reprendre." + v.i, bx + rw - p(10) - bw, ry + p(14), bw, rh - p(28), () -> reprendre(v.i));
			bouton(g, mot, null, bx + rw - p(10) - bw, ry + p(14), bw, rh - p(28), occupe() ? 2 : certain ? 0 : 3, la);
		}
		defile(g, x + w - p(12), y + p(42), ROUTES * pas - p(6), hautRoute, ROUTES, route.size());
	}
}
