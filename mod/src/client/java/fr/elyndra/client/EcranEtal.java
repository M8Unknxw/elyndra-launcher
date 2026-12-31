package fr.elyndra.client;

import static fr.elyndra.client.Forge.*;
import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Ce que les marchands et les échoppes ont en commun : un objet et sa bulle, une quantité, un total, une demande à la fois avec le dernier jeton. */
abstract class EcranEtal extends EcranMenu {
	/** bulle : l'objet entier, pour sa bulle. Vide si le serveur ne l'a pas donné ou si ce jeu ne sait pas le lire. */
	record Objet(String nom, Apparence v, ItemStack bulle, @Nullable Quete quete) {
		static final Objet RIEN = new Objet("", Apparence.RIEN, ItemStack.EMPTY, null);
		boolean vide() { return v.vide() && nom.isEmpty(); }
		/** Les premières lignes de sa description, sans celles qui expliquent les touches. */
		List<String> description(int max) {
			List<String> l = new ArrayList<>();
			ItemLore d = bulle.get(DataComponents.LORE);
			if (d != null) for (Component c : d.lines()) {
				// nos lettres ne savent pas écrire les petits dessins ; « 2 min » ne se coupe pas en deux
				String s = c.getString().replaceAll("§.", "").replace("❤", tr("marchand.coeurs")).replaceAll("[\\u2190-\\u2BFF\\uE000-\\uF8FF]+ ?", "").replaceAll("(\\d) (min|s|h|%)(?![\\p{L}])", "$1\u00A0$2").strip();
				if (s.isEmpty()) { if (!l.isEmpty()) break; continue; }
				if (l.size() < max && !s.matches("(?i)^(clic|maj|right|left|click|shift)\\b.*")) l.add(s);
			}
			return l;
		}
	}
	static Objet objet(JsonObject o) {
		Apparence v = Apparence.lire(o.get("v"));
		String nom = mot(o, "nom", 200);
		ItemStack s = ItemStack.EMPTY;
		var monde = Minecraft.getInstance().level;
		if (monde != null && o.get("o") instanceof JsonObject j) s = ItemStack.CODEC.parse(monde.registryAccess().createSerializationContext(JsonOps.INSTANCE), j).result().orElse(ItemStack.EMPTY);
		return new Objet(nom.isEmpty() ? v.nom() : nom, v, s, Quete.lire(o));
	}
	static double montant(JsonObject o, String k) { double n = o.get(k).getAsDouble(); if (!(n >= 0 && n <= 1e15)) throw new IllegalStateException(k + " " + n); return n; }
	/** « 1 240 », « 2,5 » */
	static String prix(double n) {
		long c = Math.round(n * 100);
		String s = argent(c / 100);
		if (c % 100 == 0) return s;
		return s + tr("forge.virgule") + (c % 10 == 0 ? String.valueOf(c % 100 / 10) : String.format(java.util.Locale.ROOT, "%02d", c % 100));
	}
	/** La monnaie de cette boutique, si ce n'est pas la pièce : son dessin, son nom, au pluriel. Mise pendant qu'on dessine et qu'on lit, jamais gardée. */
	record Monnaie(String quoi, String un, String plusieurs) {}
	static @Nullable Monnaie monnaie;
	static String pieces(double n) { return monnaie != null ? prix(n) + " " + (n > 0 && n < 2 ? monnaie.un : monnaie.plusieurs) : tr(n > 0 && n < 2 ? "marchand.piece" : "marchand.pieces", prix(n)); }

	protected int jeton;
	protected double bourse;
	private long attente, neuve;
	/** La quantité voulue. */
	protected int n = 1;
	private boolean tape;
	private @Nullable ItemStack bulle;
	private @Nullable Quete quete;
	private @Nullable String fait;
	private long faitFin;

	EcranEtal(String menu, JsonObject d) { super(menu, d); }

	/** Une page vient de changer sous la souris : un clic parti trop tôt ne fait rien. */
	protected void neuve() { neuve = Echange.maintenant(); fait = null; }
	protected void oublier() { fait = null; }
	protected void libre() { attente = 0; }
	protected boolean occupe() { return Echange.maintenant() < attente; }
	protected boolean envoyer(String action, Object... x) {
		if (occupe() || Echange.maintenant() - neuve < 450) return false;
		String[] y = new String[x.length + 2];
		for (int i = 0; i < x.length; i++) y[i] = String.valueOf(x[i]);
		y[x.length] = "j"; y[x.length + 1] = String.valueOf(jeton);
		if (!demander(action, y)) return false;
		attente = Echange.maintenant() + 1500;
		fait = null;
		Echange.clic(1.2F);
		return true;
	}
	static void non() { Echange.clic(.6F); }
	@Override void dire(String s, boolean bien) { fait = null; super.dire(s.replace(" ◎", " " + tr("marchand.mot")).replace("◎", tr("marchand.mot")), bien); }
	protected void reussi(String s) { fait = s; faitFin = Echange.maintenant() + 4000; Echange.clic(1.6F); }
	/** Un refus, ou ce qui vient de se faire ; sinon rien. Rend faux s'il n'y a rien à dire. */
	protected boolean nouvelle(GuiGraphicsExtractor g, int x, int milieu, int w, int max) {
		String s = mot();
		if (s != null) { lignes(g, s, Suivi.FIN, x, milieu, w, p(25), max, motBien() ? VERT : REFUS, true); return true; }
		if (fait == null || Echange.maintenant() > faitFin) return false;
		lignes(g, fait, Suivi.BUT, x, milieu, w, p(26), max, VERT, true);
		return true;
	}

	// ------------------------------------------------------------------ bulle

	/** Un objet tout simple n'a rien à dire de plus que son nom, déjà écrit. */
	protected void viser(Objet o, boolean dessus) { if (dessus && !o.bulle.isEmpty() && (o.quete != null || !(o.bulle.getComponentsPatch().isEmpty() && !o.bulle.isDamageableItem()))) { bulle = o.bulle; quete = o.quete; } }
	protected void viser(ItemStack s) { bulle = s; quete = null; }
	abstract void page(GuiGraphicsExtractor g, int le, int he);
	@Override
	final void dessin(GuiGraphicsExtractor g, int le, int he) {
		bulle = null;
		try { page(g, le, he); } finally { monnaie = null; }
		if (bulle == null) return;
		Bulles.quete = quete;
		g.setTooltipForNextFrame(minecraft.font, bulle, souris(false), souris(true));
		Bulles.quete = null;
	}

	// ------------------------------------------------------------------ quantité

	/** La plus grande possible maintenant ; 0 : aucune. */
	abstract int plus();
	protected void quantite(int q) { n = Math.clamp(q, 1, Math.max(1, plus())); tape = false; }
	private void bouger(int q) { int a = n; quantite(q); if (a == n) non(); else Echange.clic(1.1F); }
	/** Chiffres au clavier, partout dans la fenêtre. Faux : pas de quantité ici. */
	protected boolean compte() { return plus() > 0; }
	@Override
	public boolean charTyped(CharacterEvent c) {
		int q = c.codepoint();
		if (!compte()) return true;
		if (q == '+' || q == '-') bouger(n + (q == '+' ? 1 : -1));
		else if (q >= '0' && q <= '9') {
			int v = tape ? Math.min(99_999, n * 10 + q - '0') : q - '0';
			n = Math.clamp(v, 1, Math.max(1, plus()));
			tape = v > 0;
		}
		return true;
	}
	@Override
	public boolean keyPressed(KeyEvent k) {
		if (compte() && k.key() == GLFW.GLFW_KEY_BACKSPACE) { n = Math.max(1, n / 10); tape = n > 1; return true; }
		return super.keyPressed(k);
	}
	private int qx, qy, qw, qh;
	/** La molette sur la quantité. */
	protected boolean moletteQuantite(double v) { if (qw == 0 || !dessus(qx, qy, qw, qh)) return false; quantite(n + (v > 0 ? 1 : -1)); return true; }

	/** [-] combien [+]  [x16] [Max], sur 300 de large. pas : ce qu'ajoute « x16 ». */
	protected void quantite(GuiGraphicsExtractor g, int x, int y, int w) {
		int h = p(44), e = p(6), c = p(42), m = p(56), u = plus(), v = w - 2 * c - 2 * m - 4 * e;
		n = Math.clamp(n, 1, Math.max(1, u));
		qx = x; qy = y; qw = w; qh = h;
		petit(g, "moins", "−", x, y, c, h, n > 1, () -> bouger(n - 1));
		int a = x + c + e;
		Suivi.rect(g, a, y, v, h, 0xB0060B12);
		cadre(g, a, y, v, h, Suivi.trait(1), LISERE);
		String s = argent(n);
		centre(g, s, large(s, GROS) <= v - p(8) ? GROS : Suivi.GRAS, a + v / 2, y + h / 2, u > 0 ? CLAIR : GRIS);
		petit(g, "plus", "+", a += v + e, y, c, h, n < u, () -> bouger(n + 1));
		petit(g, "x16", "x16", a += c + e, y, m, h, n < u, () -> bouger(n == 1 ? 16 : n + 16));
		petit(g, "max", tr("marchand.max"), a + m + e, y, m, h, n < u, () -> bouger(u));
	}
	protected void sansQuantite() { qw = 0; }
	protected void petit(GuiGraphicsExtractor g, String nom, String mot, int x, int y, int w, int h, boolean oui, Runnable r) {
		boolean la = zone(nom, x, y, w, h, oui ? r : EcranEtal::non);
		bouton(g, mot, null, x, y, w, h, oui ? 0 : 2, la && oui);
	}

	// ------------------------------------------------------------------ morceaux

	/** Une somme et sa pièce, collées à droite. Rend la place prise. */
	private static void pion(GuiGraphicsExtractor g, int cx, int cy) { if (monnaie == null) Tera.piece(g, cx, cy, 28); else Ambiance.jeton(g, monnaie.quoi, cx, cy, 28); }
	static int sommeDroite(GuiGraphicsExtractor g, String s, int police, int droite, int milieu, int c) {
		droite(g, s, police, droite, milieu, c);
		int l = large(s, police);
		pion(g, droite - l - p(17), milieu);
		return l + p(32);
	}
	static void sommeGauche(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { pion(g, x + p(13), milieu); texte(g, s, police, x + p(32), milieu, c); }
	/** Le total, dans son cadre. sous : une ligne plus petite. */
	static void total(GuiGraphicsExtractor g, String quoi, String sous, double total, boolean ok, int x, int y, int w) {
		int h = p(62), my = y + h / 2;
		Suivi.rect(g, x, y, w, h, 0xB0060B12);
		cadre(g, x, y, w, h, Suivi.trait(1), ok ? FIN : 0xFF9C5A48);
		String s = prix(total);
		int l = sommeDroite(g, s, large(s, GROS) <= p(130) ? GROS : Suivi.GRAS, x + w - p(16), my, ok ? ORCLAIR : REFUS);
		texte(g, quoi, Suivi.GRAS, x + p(14), sous.isEmpty() ? my : my - p(12), CLAIR);
		if (!sous.isEmpty()) texte(g, court(sous, Suivi.FIN, w - l - p(36)), Suivi.FIN, x + p(14), my + p(12), ok ? DOUX : REFUS);
	}
	/** Le titre, la bourse et la croix. Rend le bord droit encore libre. */
	protected int entete(GuiGraphicsExtractor g, String signe, String titre, int x, int y, int w, boolean avecBourse) {
		int my = y + p(32), d = x + w - p(62);
		signe(g, signe, x + p(38), my, 24, ORCLAIR);
		signe(g, "croix", x + w - p(30), my, 18, zone("croix", x + w - p(48), y + p(14), p(36), p(36), this::onClose) ? CLAIR : DOUX);
		if (avecBourse) { bourse(g, d, my); d -= largeBourse() + p(28); }
		texte(g, court(titre, GRAND, d - x - p(70)), GRAND, x + p(62), my, Tera.TITRE);
		return d;
	}
	/** Ce qu'il a pour payer ici. */
	protected double fonds() { return bourse; }
	private int largeBourse() { return large(pieces(fonds()), Suivi.GRAS) + p(34); }
	protected void bourse(GuiGraphicsExtractor g, int droite, int milieu) { sommeDroite(g, pieces(fonds()), Suivi.GRAS, droite, milieu, ORCLAIR); }
	/** Un mot qui se clique. Rend sa largeur. */
	protected int lien(GuiGraphicsExtractor g, String nom, String mot, int droite, int milieu, int c, Runnable r) {
		int l = large(mot, Suivi.FIN), b = p(8);
		texte(g, mot, Suivi.FIN, droite - l, milieu, zone(nom, droite - l - b, milieu - p(16), l + 2 * b, p(32), r) ? CLAIR : c);
		return l;
	}
	/** « 1 j 23 h », « 2 h 05 », « 12 min » */
	static String duree(long ms) {
		long m = Math.max(1, ms / 60_000), j = m / 1440, h = m / 60 % 24;
		return j > 0 ? h > 0 ? tr("echoppe.jh", j, h) : tr(j > 1 ? "echoppe.jours" : "echoppe.jour", j) : h > 0 ? tr("echoppe.hm", h, String.format(java.util.Locale.ROOT, "%02d", m % 60)) : tr("echoppe.min", m);
	}
	/** Ce qui tient encore dans son sac, d'après ce que ce jeu en voit. Le serveur recompte. */
	protected int place(Objet o) {
		var joueur = Minecraft.getInstance().player;
		if (joueur == null || o.bulle.isEmpty()) return 36 * 64;
		int max = o.bulle.getMaxStackSize(), t = 0;
		for (int i = 0; i < 36; i++) { ItemStack s = joueur.getInventory().getItem(i); if (s.isEmpty()) t += max; else if (ItemStack.isSameItemSameComponents(s, o.bulle)) t += Math.max(0, max - s.getCount()); }
		return t;
	}
}
