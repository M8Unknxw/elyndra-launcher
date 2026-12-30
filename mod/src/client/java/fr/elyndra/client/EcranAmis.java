package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ResolvableProfile;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Amis et groupe (touche H) : trois onglets, ses amis, les demandes, son groupe. Serveur : ElyndraSite, AmisMod.
 * Une ligne cliquée montre ce qui sert moins souvent (message, bloquer). Retirer, bloquer, exclure et quitter demandent toujours une confirmation.
 */
final class EcranAmis extends EcranMenu {
	private static final int L = 820, H = 716, PSEUDO = 16, MESSAGE = 200;
	private static final int CHEF = 1, TERRE = 2, ABSENT = 4, AILLEURS = 8;
	private static final String[] ONGLETS = { "amis", "demandes", "groupe" };

	private record Ami(UUID u, String nom, boolean la, boolean avec, boolean invite, int voie, int niveau, int vu) {}
	private record Quelquun(UUID u, String nom) {}
	private record Membre(UUID u, String nom, int voie, int niveau, int etat, int vie, int max, int loin, boolean moi, boolean inconnu) { boolean a(int e) { return (etat & e) != 0; } }

	private @Nullable List<Ami> amis;
	private @Nullable List<Quelquun> recues, parties;
	private @Nullable List<Membre> membres;
	private int places, onglet;
	/** Ses lettres qui attendent ; -1 : le serveur n'a pas de courrier. */
	private int lettres = -1;
	private boolean droit;
	/** Le serveur sait porter un cadeau à un ami. */
	private boolean cadeaux;

	/** La ligne dépliée, et ce qu'elle montre : plus, retirer, bloquer, exclure ; ou « quitter », en bas. */
	private String volet = "";
	private @Nullable UUID sur;
	/** Le champ du haut : un pseudo, ou un message pour quelqu'un. */
	private String saisie = "";
	private boolean champ, ajoute;
	private @Nullable Quelquun lettre;
	private double defil;
	/** defilAvant : le plus loin qu'on pouvait aller à cette taille d'écran ; si elle change, on reste au même endroit. */
	private int defilMax, defilAvant, taille;
	/** Ce qui se voit de la liste qui défile (haut, bas) : on ne clique pas au-delà. */
	private int vueHaut = Integer.MIN_VALUE, vueBas = Integer.MAX_VALUE;
	private String aide = "";

	EcranAmis(JsonObject d) { super("amis", d); lire(d); }

	// ------------------------------------------------------------------ données

	/** Le serveur n'envoie que les parties qui ont changé ; à l'ouverture, toutes. */
	@Override
	void lire(JsonObject d) {
		List<Ami> a = !d.has("amis") ? amis : tous(d, "amis", 1000, o -> new Ami(id(o), mot(o, "n", 40), oui(o, "la"), oui(o, "avec"), oui(o, "invite"), nombre(o, "v", 0, 4, 0), nombre(o, "niv", 0, 9999, 0), nombre(o, "vu", -1, Integer.MAX_VALUE, -1)));
		List<Quelquun> r = recues, q = parties;
		if (d.has("demandes")) { JsonObject o = d.getAsJsonObject("demandes"); r = tous(o, "recues", 200, x -> new Quelquun(id(x), mot(x, "n", 40))); q = tous(o, "parties", 200, x -> new Quelquun(id(x), mot(x, "n", 40))); }
		List<Membre> m = membres;
		int pl = places;
		boolean dr = droit;
		if (d.has("groupe")) {
			JsonObject o = d.getAsJsonObject("groupe");
			m = tous(o, "membres", 40, x -> new Membre(id(x), mot(x, "n", 40), nombre(x, "v", 0, 4), nombre(x, "niv", 0, 99999), nombre(x, "etat", 0, 15), nombre(x, "vie", 0, 99999), nombre(x, "max", 0, 99999), nombre(x, "loin", -1, 99999), oui(x, "moi"), oui(x, "inconnu")));
			pl = nombre(o, "places", 1, 40);
			dr = oui(o, "droit");
		}
		int on = nombre(d, "onglet", 0, 2, onglet), let = nombre(d, "lettres", 0, 9999, lettres);
		if (a == null || r == null || q == null || m == null) throw new IllegalStateException("incomplet");
		amis = a; recues = r; parties = q; membres = m; places = pl; droit = dr; lettres = let; cadeaux |= oui(d, "cadeaux");
		if (d.has("onglet")) aller(on);
		if (sur != null && a.stream().noneMatch(x -> x.u.equals(sur)) && r.stream().noneMatch(x -> x.u.equals(sur)) && m.stream().noneMatch(x -> x.u.equals(sur)) || volet.equals("quitter") && m.isEmpty()) replier();
	}
	private static <T> List<T> tous(JsonObject o, String k, int max, Function<JsonObject, T> f) { List<T> l = new ArrayList<>(); for (JsonElement x : liste(o, k, max)) l.add(f.apply(x.getAsJsonObject())); return List.copyOf(l); }
	private static UUID id(JsonObject o) { return UUID.fromString(mot(o, "u", 36)); }

	// ------------------------------------------------------------------ gestes

	private void aller(int i) { onglet = i; defil = 0; champ = false; saisie = ""; lettre = null; replier(); }
	private void onglet(int i) { if (i == onglet) return; Echange.clic(1.1F); taire(); aller(i); }
	private void replier() { volet = ""; sur = null; }
	private void deplier(String v, @Nullable UUID u) { Echange.clic(1); taire(); volet = v; sur = u; }
	private boolean deplie(String v, UUID u) { return volet.equals(v) && u.equals(sur); }
	private void geste(String action, UUID u) { if (demander(action, "u", u.toString())) { Echange.clic(1.2F); replier(); } }
	private void non(String k) { Echange.clic(.6F); dire(tr("amis." + k), false); }
	private boolean complet() { return membres.size() >= places; }

	private void inviter(Ami a) {
		if (a.invite) non("dejainvite");
		else if (!droit) non("chefseul");
		else if (complet()) non("complet");
		else geste("groupe", a.u);
	}
	private void ecrireA(UUID u, String nom) { Echange.clic(1.1F); taire(); replier(); lettre = new Quelquun(u, nom); saisie = ""; champ = true; }
	private void poser(boolean oui) { champ = oui; if (oui) replier(); }
	private void valider() {
		String s = saisie.strip();
		if (s.isEmpty()) { Echange.clic(.6F); champ = true; return; }
		if (lettre == null) { if (demander("ajouter", "n", s)) { ajoute = true; Echange.clic(1.2F); } }
		else if (demander("message", "u", lettre.u.toString(), "t", s)) { Echange.clic(1.2F); lettre = null; saisie = ""; champ = false; }
	}
	/** La demande est partie : le champ se vide. Refusée, le pseudo reste, à corriger. */
	@Override void dire(String s, boolean bien) { if (bien && ajoute) { saisie = ""; champ = false; } ajoute = false; super.dire(s, bien); }

	@Override protected boolean ecrit() { return champ; }
	private void taper(String s) {
		for (int c : s.codePoints().toArray()) {
			boolean va = lettre != null ? c >= 32 && c != 127 && c != '§' : c < 128 && (Character.isLetterOrDigit(c) || c == '_');
			if (va && saisie.length() + Character.charCount(c) <= (lettre != null ? MESSAGE : PSEUDO)) saisie += Character.toString(c);
		}
	}
	@Override public boolean charTyped(CharacterEvent c) { if (champ) { taire(); taper(c.codepointAsString()); defil = 0; } return true; }
	@Override
	public boolean keyPressed(KeyEvent k) {
		int c = k.key();
		if (c == GLFW.GLFW_KEY_ESCAPE && (champ || lettre != null || !volet.isEmpty())) { champ = false; lettre = null; saisie = ""; replier(); return true; }
		if (champ) {
			if (c == GLFW.GLFW_KEY_ENTER || c == GLFW.GLFW_KEY_KP_ENTER) valider();
			else if (c == GLFW.GLFW_KEY_BACKSPACE && !saisie.isEmpty()) saisie = saisie.substring(0, saisie.offsetByCodePoints(saisie.length(), -1));
			else if (c == GLFW.GLFW_KEY_V && (k.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) taper(minecraft.keyboardHandler.getClipboard());
			return true;
		}
		int pas = c == GLFW.GLFW_KEY_RIGHT ? 1 : c == GLFW.GLFW_KEY_LEFT ? -1 : 0;
		if (pas != 0) { onglet(Math.floorMod(onglet + pas, 3)); return true; }
		if (Raccourcis.toucheAmis(k)) { onClose(); return true; }
		return super.keyPressed(k);
	}
	@Override public boolean mouseScrolled(double x, double y, double h, double v) { defil = Math.max(0, defil - v * p(62)); return true; }
	/** Un clic à côté : on n'écrit plus, la ligne se replie. */
	@Override boolean ailleurs() { champ = false; replier(); return true; }

	// ------------------------------------------------------------------ dessin

	@Override
	void dessin(GuiGraphicsExtractor g, int le, int he) {
		int w = p(L), h = p(H), x = (le - w) / 2, y = Math.max(p(8), (he - h) / 2 - p(34)), m = p(20);
		aide = "";
		defilMax = 0;
		fenetre(g, x, y, w, h, BORD);
		signe(g, "groupe", x + p(38), y + p(32), 24, ORCLAIR);
		texte(g, tr("amis"), GRAND, x + p(62), y + p(32), Tera.TITRE);
		signe(g, "croix", x + w - p(30), y + p(32), 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		if (lettres >= 0) courrier(g, x + w - p(72), y + p(32));
		int oy = y + p(60), oh = p(48), ow = (w - 2 * m) / 3, cw = w - 2 * m;
		Suivi.rect(g, x + m, oy + oh, cw, Suivi.trait(1), LISERE);
		for (int i = 0; i < 3; i++) {
			int n = i, ox = x + m + i * ow, combien = i == 1 ? recues.size() : 0;
			boolean la = onglet == i, survol = zone("onglet." + i, ox, oy, ow, oh, () -> onglet(n));
			String nom = tr("amis." + ONGLETS[i]), chiffre = String.valueOf(combien);
			int police = la ? Suivi.GRAS : Suivi.BUT, tl = large(nom, police), r = Math.max(p(24), large(chiffre, Suivi.LETTRE) + p(12)), d = ox + (ow - tl - (combien > 0 ? r + p(10) : 0)) / 2;
			if (la) { g.fillGradient(ox, oy, ox + ow, oy + oh, 0x006B5423, 0xB06B5423); Suivi.rect(g, ox, oy + oh - p(2), ow, p(3), OR); }
			texte(g, nom, police, d, oy + oh / 2, la || survol ? CLAIR : DOUX);
			if (combien > 0) { int px = d + tl + p(10), k = p(24); Suivi.rect(g, px, oy + (oh - k) / 2, r, k, 0xFFB3402E); centre(g, chiffre, Suivi.LETTRE, px + r / 2, oy + oh / 2, 0xFFFFFFFF); }
		}
		int by = oy + oh + p(16), bh = h - (by - y) - m, bx = x + m;
		if (onglet == 0) amis(g, bx, by, cw, bh); else if (onglet == 1) demandes(g, bx, by, cw, bh); else groupe(g, bx, by, cw, bh);
	}

	/** L'enveloppe, à côté de la croix : son courrier, et combien de lettres attendent. */
	private void courrier(GuiGraphicsExtractor g, int cx, int cy) {
		boolean la = zone("courrier", cx - p(18), cy - p(18), p(36), p(36), () -> { if (demander("courrier")) Echange.clic(1.2F); });
		aide(la, "aidecourrier");
		signe(g, "lettre", cx, cy, 24, la ? CLAIR : lettres > 0 ? ORCLAIR : DOUX);
		if (lettres == 0) return;
		String n = lettres > 99 ? "99" : String.valueOf(lettres);
		int h = p(20), l = Math.max(h, large(n, Suivi.LETTRE) + p(8)), x = cx + p(4), y = cy - p(20);
		Suivi.rect(g, x, y, l, h, 0xFFB3402E);
		centre(g, n, Suivi.LETTRE, x + l / 2, y + h / 2, 0xFFFFFFFF);
	}

	/** Le mot du serveur, sinon ce que fait le bouton sous la souris, sinon cette phrase. */
	private void pied(GuiGraphicsExtractor g, String sinon, int x, int milieu, int w, boolean centre) {
		String mot = mot(), s = mot != null ? mot : !aide.isEmpty() ? aide : sinon;
		int c = mot == null ? PALE : motBien() ? VERT : REFUS;
		for (String q : Suivi.couper(s, Suivi.FIN, w, 1)) if (centre) centre(g, q, Suivi.FIN, x + w / 2, milieu, c); else texte(g, q, Suivi.FIN, x, milieu, c);
	}
	private void aide(boolean dessus, String k, Object... a) { if (dessus) aide = tr("amis." + k, a); }

	/** Une zone, sans ce qui dépasse de la liste qui défile. */
	private boolean bouge(String nom, int x, int y, int w, int h, Runnable r) {
		int a = Math.max(y, vueHaut), b = Math.min(y + h, vueBas);
		return b > a && zone(nom, x, a, w, b - a, r);
	}
	private boolean cache(int y, int h) { return y + h <= vueHaut || y >= vueBas; }
	/** Commence une liste qui défile : rend son décalage. total : la hauteur de tout ce qu'elle contient. */
	private int defiler(GuiGraphicsExtractor g, int x, int y, int w, int h, int total) {
		defilMax = total > h ? total - h + p(6) : 0;                                   // un peu de marge : le bord de la dernière ligne se voit
		if (taille != p(1000) && defilAvant > 0) defil = defil * defilMax / defilAvant;
		taille = p(1000);
		defilAvant = defilMax;
		defil = Math.min(defil, defilMax);
		vueHaut = y; vueBas = y + h;
		g.enableScissor(x - p(4), y, x + w + p(4), y + h);
		return -(int) Math.round(defil);
	}
	private void finir(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		g.disableScissor();
		vueHaut = Integer.MIN_VALUE; vueBas = Integer.MAX_VALUE;
		if (defilMax <= 0) return;
		int b = p(5), t = Math.max(p(40), (int) ((long) h * h / (h + defilMax)));
		Suivi.rect(g, x + w - b, y, b, h, 0x60060B12);
		Suivi.rect(g, x + w - b, y + (int) Math.round((h - t) * defil / defilMax), b, t, BORD);
	}

	private void champ(GuiGraphicsExtractor g, int x, int y, int w) {
		boolean lui = lettre != null;
		int h = p(46), b = p(130), cw = w - b - p(10), tx = x + p(48), tw = cw - p(lui ? 100 : 64);
		boolean survol = zone("champ", x, y, cw, h, () -> poser(true));
		int t = Suivi.trait(champ ? 2 : 1);
		Suivi.rect(g, x + t, y + t, cw - 2 * t, h - 2 * t, 0xD0050A11);                        // sans toucher le bord : à certaines tailles, le fond passerait par-dessus
		cadre(g, x, y, cw, h, t, champ ? OR : survol ? SIGNE : BORD);
		signe(g, lui ? "bulle" : "loupe", x + p(26), y + h / 2, 18, SIGNE);
		String s = saisie;
		while (!s.isEmpty() && large(s, Suivi.BUT) > tw) s = s.substring(s.offsetByCodePoints(0, 1));       // on voit toujours la fin
		int l = s.isEmpty() ? 0 : texte(g, s, Suivi.BUT, tx, y + h / 2, CLAIR);
		if (s.isEmpty()) coupe(g, lui ? tr("amis.tonmessage", lettre.nom) : tr("amis.pseudo"), Suivi.BUT, tx + (champ ? p(5) : 0), y + h / 2, tw, PALE);
		if (champ && Echange.maintenant() / 500 % 2 == 0) Suivi.rect(g, tx + l + p(1), y + p(12), Suivi.trait(2), h - p(24), CLAIR);
		if (lui) signe(g, "croix", x + cw - p(24), y + h / 2, 18, zone("champ.croix", x + cw - p(44), y, p(44), h, () -> { lettre = null; saisie = ""; champ = false; }) ? CLAIR : DOUX);
		bouton(g, tr(lui ? "amis.envoyer" : "amis.ajouter"), lui ? "fleche" : "plus", x + w - b, y, b, h, 0, zone("ajouter", x + w - b, y, b, h, this::valider));
	}
	private void vide(GuiGraphicsExtractor g, int x, int y, int w, int h, String signe, String k, boolean bouton) {
		panneau(g, x, y, w, h, FIN);
		int mi = x + w / 2, c = y + h / 2 - (bouton ? p(40) : p(6));
		signe(g, signe, mi, c - p(50), 34, SIGNE);
		centre(g, tr("amis." + k), GRAND, mi, c, CLAIR);
		centre(g, tr("amis." + k + "2"), Suivi.FIN, mi, c + p(36), DOUX);
		if (bouton) bouton(g, tr("amis.inviterami"), "plus", mi - p(130), c + p(74), p(260), p(50), 1, zone("inviterami", mi - p(130), c + p(74), p(260), p(50), () -> onglet(0)));
		pied(g, "", x + p(20), y + h - p(24), w - p(40), true);
	}
	private static void rang(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord, boolean dessus) { Suivi.rect(g, x, y, w, h, 0x8C0E1927); if (dessus) Suivi.rect(g, x, y, w, h, 0x0CFFFFFF); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	/** Un petit bouton carré, un signe dans un cadre fin. */
	private boolean icone(GuiGraphicsExtractor g, String nom, String s, int x, int y, int h, Runnable r) {
		int k = p(36), yy = y + (h - k) / 2;
		boolean la = bouge(nom, x, yy, k, k, r);
		if (la) Suivi.rect(g, x, yy, k, k, 0x20FFFFFF);
		cadre(g, x, yy, k, k, Suivi.trait(1), la ? BORD : 0xFF2B4258);
		signe(g, s, x + k / 2, y + h / 2, 18, la ? CLAIR : SIGNE);
		return la;
	}
	/** Un bouton dans une ligne ; on donne son bord droit. Rend le bord droit du suivant. */
	private int petit(GuiGraphicsExtractor g, String nom, String mot, @Nullable String signe, int droite, int y, int rh, int w, int h, int style, Runnable r) {
		w = Math.max(w, large(mot, style == 1 ? Suivi.GRAS : Suivi.BUT) + p(signe == null ? 24 : 51));       // une autre langue peut être plus longue
		int x = droite - w, yy = y + (rh - h) / 2;
		boolean la = bouge(nom, x, yy, w, h, r);
		bouton(g, mot, signe, x, yy, w, h, style, la && style != 2);
		return x - p(10);
	}
	/** « Oui » et « Non » à droite d'une ligne. */
	private void confirmer(GuiGraphicsExtractor g, String mot, int droite, int y, int rh, Runnable oui) {
		int d = petit(g, "non", tr("amis.non"), null, droite, y, rh, p(80), p(36), 3, () -> { Echange.clic(1); replier(); });
		petit(g, "oui", mot, null, d, y, rh, p(110), p(36), 0, oui);
	}
	/** La tête d'un joueur : sa peau du moment s'il est là, sinon celle que le jeu va chercher tout seul (en attendant, une peau du jeu). */
	static void tete(GuiGraphicsExtractor g, UUID u, int x, int y, int rh, int taille, int bord) {
		int t = Math.max(8, Math.round(p(taille) / 8F) * 8), b = Suivi.trait(2), yy = y + (rh - t) / 2;
		var minecraft = net.minecraft.client.Minecraft.getInstance();
		PlayerInfo i = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(u);
		Identifier s = (i != null ? i.getSkin() : minecraft.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(u)).playerSkin()).body().texturePath();
		Suivi.rect(g, x - b, yy - b, t + 2 * b, t + 2 * b, bord);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, yy, 8F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, yy, 40F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
	}

	private static String vu(int min) { return min < 0 ? tr("amis.pasenjeu") : min < 2 ? tr("amis.vuinstant") : min < 60 ? tr("amis.vumin", min) : min < 1440 ? tr("amis.vuheures", min / 60) : min < 2880 ? tr("amis.vuhier") : tr("amis.vujours", min / 1440); }

	private void amis(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		champ(g, x, y, w);
		if (amis.isEmpty()) { vide(g, x, y + p(62), w, h - p(62), "perso", "vide", false); return; }
		String q = lettre == null ? saisie.toLowerCase(Locale.ROOT) : "";
		List<Ami> l = amis.stream().filter(a -> a.nom.toLowerCase(Locale.ROOT).contains(q)).toList();
		if (l.isEmpty()) { vide(g, x, y + p(62), w, h - p(62), "loupe", "pastrouve", false); return; }
		int la = (int) l.stream().filter(Ami::la).count(), non = l.size() - la, rh = p(56), haut = y + p(54), vh = h - p(76), total = l.size() * (rh + p(6)) - p(6) + (la > 0 ? p(32) : 0) + (non > 0 ? la > 0 ? p(34) : p(32) : 0);
		int yy = haut + defiler(g, x, haut, w, vh, total), lw = defilMax > 0 ? w - p(14) : w;
		if (la > 0) { partie(g, tr("amis.enjeu", la), x, yy + p(14), lw); yy += p(32); }
		for (int i = 0; i < l.size(); i++) {
			if (i == la) { partie(g, tr(non > 1 ? "amis.absents" : "amis.absent", non), x, yy + (la > 0 ? p(16) : p(14)), lw); yy += la > 0 ? p(34) : p(32); }
			if (!cache(yy, rh)) ami(g, l.get(i), x, yy, lw, rh);
			yy += rh + p(6);
		}
		finir(g, x, haut, w, vh);
		pied(g, lettre != null ? tr("amis.tonmessage", lettre.nom) : "", x, y + h - p(1), w, true);
	}
	private void ami(GuiGraphicsExtractor g, Ami a, int x, int yy, int w, int rh) {
		boolean ouvert = a.u.equals(sur), survol = bouge("ami." + a.nom, x, yy, w, rh, () -> { if (ouvert) { Echange.clic(1); replier(); } else deplier("plus", a.u); });
		aide(survol && !ouvert, cadeaux ? a.la ? "aideplusc" : "aideoffrir" : a.la ? "aideplus" : "aidebloquer");
		rang(g, x, yy, w, rh, ouvert ? 0xFF8A6D30 : a.la ? 0xFF2A4A66 : 0xFF1A2938, survol);
		tete(g, a.u, x + p(10), yy, rh, 36, a.la ? VERT : 0xFF2B3947);
		boolean retirer = deplie("retirer", a.u), bloquer = deplie("bloquer", a.u);
		int bord = x + w - p(8), tw = w - p(62) - p(ouvert && cadeaux ? a.la ? 460 : 320 : 330);
		coupe(g, a.nom, Suivi.GRAS, x + p(62), yy + p(18), tw, a.la ? CLAIR : GRIS);
		coupe(g, retirer ? tr("amis.retirersur") : bloquer ? tr("amis.bloquersur") : a.la ? voie(a.voie, a.niveau) : vu(a.vu), Suivi.FIN, x + p(62), yy + p(40), tw, retirer || bloquer ? ORANGE : a.la ? VOIES[a.voie] : PALE);
		if (retirer) { confirmer(g, tr("amis.retirer"), bord, yy, rh, () -> geste("retirer", a.u)); return; }
		if (bloquer) { confirmer(g, tr("amis.bloquer"), bord, yy, rh, () -> geste("bloquer", a.u)); return; }
		if (ouvert) {
			icone(g, "replier", "retour", bord - p(36), yy, rh, () -> { Echange.clic(1); replier(); });
			int d = petit(g, "bloquer." + a.nom, tr("amis.bloquer"), null, bord - p(46), yy, rh, p(110), p(36), 3, () -> deplier("bloquer", a.u));
			if (cadeaux) d = petit(g, "cadeau." + a.nom, tr("amis.offrir"), "coffre", d, yy, rh, p(110), p(36), 0, () -> { if (demander("cadeau", "u", a.u.toString())) Echange.clic(1.2F); });
			if (a.la) petit(g, "message." + a.nom, tr("amis.message"), "bulle", d, yy, rh, p(130), p(36), 0, () -> ecrireA(a.u, a.nom));
			return;
		}
		int d = bord - p(36);
		boolean c = bouge("retirer." + a.nom, d, yy + (rh - p(36)) / 2, p(36), p(36), () -> deplier("retirer", a.u));
		aide(c, "aideretirer", a.nom);
		signe(g, "croix", d + p(18), yy + rh / 2, 18, c ? REFUS : 0xFF4A6178);
		d -= p(40);
		aide(icone(g, "profil." + a.nom, "perso", d, yy, rh, () -> { if (demander("profil", "u", a.u.toString(), "o", String.valueOf(onglet))) Echange.clic(1.2F); }), "aideprofil", a.nom);
		if (a.la && a.avec) etiquette(g, tr("amis.engroupe"), "coche", d - p(12), yy + rh / 2, VERT, false);
		else if (a.la) petit(g, "inviter." + a.nom, tr(a.invite ? "amis.invite" : "amis.inviter"), null, d - p(12), yy, rh, p(110), p(36), a.invite || !droit || complet() ? 2 : 0, () -> inviter(a));
	}

	private void demandes(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		int r = recues.size(), n = parties.size();
		if (r + n == 0) { vide(g, x, y, w, h, "bulle", "aucune", false); return; }
		int rh = p(68), vh = h - p(34), total = (r > 0 ? p(26) + r * (rh + p(8)) : 0) + (n > 0 ? (r > 0 ? p(48) : p(34)) + n * (rh + p(8)) : 0);
		int yy = y + defiler(g, x, y, w, vh, total), lw = defilMax > 0 ? w - p(14) : w;
		if (r > 0) { partie(g, tr(r > 1 ? "amis.recues" : "amis.recue", r), x, yy + p(12), lw); yy += p(34); }
		for (Quelquun q : recues) { if (!cache(yy, rh)) demande(g, q, false, x, yy, lw, rh); yy += rh + p(8); }
		if (n > 0) { partie(g, tr(n > 1 ? "amis.envoyees" : "amis.envoyee", n), x, yy + (r > 0 ? p(26) : p(12)), lw); yy += r > 0 ? p(48) : p(34); }
		for (Quelquun q : parties) { if (!cache(yy, rh)) demande(g, q, true, x, yy, lw, rh); yy += rh + p(8); }
		finir(g, x, y, w, vh);
		pied(g, tr("amis.discret"), x, y + h - p(14), w, true);
	}
	private void demande(GuiGraphicsExtractor g, Quelquun q, boolean env, int x, int yy, int w, int rh) {
		boolean ouvert = !env && q.u.equals(sur), bloquer = !env && deplie("bloquer", q.u), survol = !env && bouge("demande." + q.nom, x, yy, w, rh, () -> { if (ouvert) { Echange.clic(1); replier(); } else deplier("plus", q.u); });
		rang(g, x, yy, w, rh, ouvert ? 0xFF8A6D30 : env ? 0xFF1A2938 : 0xFF2A4A66, survol);
		tete(g, q.u, x + p(14), yy, rh, 40, env ? 0xFF2B3947 : OR);
		int tw = w - p(72) - p(290), bord = x + w - p(14), bh = p(40);
		coupe(g, q.nom, Suivi.GRAS, x + p(72), yy + p(23), tw, CLAIR);
		coupe(g, tr(bloquer ? "amis.bloquersur" : env ? "amis.attend" : "amis.veut"), Suivi.FIN, x + p(72), yy + p(47), tw, bloquer ? ORANGE : env ? PALE : ORCLAIR);
		if (env) petit(g, "annuler." + q.nom, tr("amis.annuler"), null, bord, yy, rh, p(112), bh, 3, () -> geste("annuler", q.u));
		else if (bloquer) confirmer(g, tr("amis.bloquer"), bord, yy, rh, () -> geste("bloquer", q.u));
		else if (ouvert) {
			icone(g, "replier", "retour", bord - p(36), yy, rh, () -> { Echange.clic(1); replier(); });
			petit(g, "bloquer." + q.nom, tr("amis.bloquer"), null, bord - p(46), yy, rh, p(112), bh, 3, () -> deplier("bloquer", q.u));
		} else {
			int d = petit(g, "refuser." + q.nom, tr("amis.refuser"), null, bord, yy, rh, p(112), bh, 3, () -> geste("refuser", q.u));
			petit(g, "accepter." + q.nom, tr("amis.accepter"), "coche", d, yy, rh, p(140), bh, 1, () -> geste("accepter", q.u));
		}
	}

	private void groupe(GuiGraphicsExtractor g, int x, int y, int w, int h) {
		if (membres.isEmpty()) { vide(g, x, y, w, h, "groupe", "solo", true); trouver(g, x + w / 2, y + h / 2 + p(116), 0); return; }
		boolean libre = droit && !complet();
		partie(g, tr("amis.tongroupe", membres.size(), places), x, y + p(12), w - (libre ? trouver(g, x + w, y + p(12), 1) : 0));
		int yy = y + p(34), rh = Math.min(p(78), (h - p(34) - p(50) - (libre ? p(58) : 0)) / membres.size() - p(8));
		for (Membre a : membres) { membre(g, a, x, yy, w, rh); yy += rh + p(8); }
		if (libre) {                                                                       // la place libre
			int bh = p(50);
			boolean la = zone("inviterami", x, yy, w, bh, () -> onglet(0));
			Suivi.rect(g, x, yy, w, bh, la ? 0x601A3850 : 0x60060B12);
			cadre(g, x, yy, w, bh, Suivi.trait(1), la ? BORD : 0xFF1F3347);
			String s = tr("amis.inviterami");
			int l = large(s, Suivi.BUT), c = la ? CLAIR : SIGNE;
			signe(g, "plus", x + (w - l) / 2 - p(18), yy + bh / 2, 18, c);
			texte(g, s, Suivi.BUT, x + (w - l) / 2, yy + bh / 2, c);
		}
		int by = y + h - p(42), bh = p(42), q = Math.max(p(180), large(tr("amis.quitter"), Suivi.BUT) + p(28));
		if (volet.equals("quitter")) {
			texte(g, tr("amis.quittersur"), Suivi.FIN, x, by + bh / 2, ORANGE);
			int d = petit(g, "non", tr("amis.non"), null, x + w, by, bh, p(80), bh, 3, () -> { Echange.clic(1); replier(); });
			petit(g, "oui", tr("amis.quitteroui"), null, d, by, bh, p(110), bh, 0, () -> { if (demander("quitter")) { Echange.clic(1.2F); replier(); } });
			return;
		}
		pied(g, tr("amis.entrevous"), x, by + bh / 2, w - q - p(14), false);
		bouton(g, tr("amis.quitter"), null, x + w - q, by, q, bh, 0, zone("quitter", x + w - q, by, q, bh, () -> deplier("quitter", null)));
	}
	/** « Trouver un groupe », en petit : mène au menu Activités. cote : 0 centré, 1 calé à droite. Rend la place prise. */
	private int trouver(GuiGraphicsExtractor g, int x, int milieu, int cote) {
		if (!EcranActivites.possible(minecraft)) return 0;
		String s = tr(cote == 0 ? "amis.trouver" : "amis.completer");
		int l = large(s, Suivi.FIN), t = p(26), gx = cote == 0 ? x - (l + t) / 2 : x - l - t;
		boolean la = zone("trouver", gx - p(8), milieu - p(16), l + t + p(16), p(32), () -> { Echange.clic(1.2F); EcranActivites.demanderOuverture(minecraft, true); });
		signe(g, "loupe", gx + p(9), milieu, 18, la ? CLAIR : SIGNE);
		texte(g, s, Suivi.FIN, gx + t, milieu, la ? CLAIR : SIGNE);
		return l + t + p(16);
	}
	private void membre(GuiGraphicsExtractor g, Membre a, int x, int yy, int w, int rh) {
		boolean la = !a.a(ABSENT), exclure = deplie("exclure", a.u);
		int k = Math.min(p(54), rh - p(8)), un = yy + rh / 2 - p(13), deux = un + p(26), bx = x + p(330), bw = p(270), bord = x + w - p(14), tw = bx - x - p(80) - p(38);
		rang(g, x, yy, w, rh, a.moi || exclure ? 0xFF8A6D30 : la ? 0xFF2A4A66 : 0xFF1A2938, false);
		embleme(g, a.voie, x + p(12), yy + (rh - k) / 2, k);
		boolean connu = a.niveau > 0;                                                      // absent depuis un redémarrage : on ne sait plus
		coupe(g, a.nom, Suivi.GRAS, x + p(80), connu ? un : yy + rh / 2, tw, la ? CLAIR : GRIS);
		if (a.a(CHEF)) signe(g, "couronne", x + p(80) + Math.min(tw, large(a.nom, Suivi.GRAS)) + p(20), (connu ? un : yy + rh / 2) - p(1), 18, OR);
		if (connu) coupe(g, voie(a.voie, a.niveau), Suivi.FIN, x + p(80), deux, bx - x - p(90), la ? VOIES[a.voie] : GRIS);
		if (exclure) { coupe(g, tr("amis.excluresur"), Suivi.FIN, bx, yy + rh / 2, p(200), ORANGE); confirmer(g, tr("amis.exclure"), bord, yy, rh, () -> geste("exclure", a.u)); return; }
		if (la) {
			double part = a.max <= 0 ? 0 : (double) a.vie / a.max;
			texte(g, a.moi ? tr("amis.toi") : a.a(TERRE) ? tr("amis.terre") : a.a(AILLEURS) ? tr("amis.ailleurs") : a.loin < 0 ? tr("amis.la") : a.loin == 0 ? tr("amis.pres") : tr("amis.blocs", a.loin), Suivi.FIN, bx, un, a.moi ? ORCLAIR : a.a(TERRE) ? REFUS : DOUX);
			droite(g, tr("amis.vie", a.vie, a.max), Suivi.FIN, bx + bw, un, CLAIR);
			barre(g, bx, un + p(17), bw, p(14), part, part < .4 ? 0xFFFF7A5E : VERT);
		} else coupe(g, tr("amis.placegardee"), Suivi.FIN, bx, yy + rh / 2, bw, GRIS);
		if (a.moi) return;
		if (droit) petit(g, "exclure." + a.nom, tr("amis.exclure"), null, bord, yy, rh, p(100), p(36), 3, () -> deplier("exclure", a.u));
		if (a.inconnu) aide(icone(g, "ajouter." + a.nom, "plus", x + w - p(162), yy, rh, () -> geste("ajouter", a.u)), "aideajouter", a.nom);
	}
}
