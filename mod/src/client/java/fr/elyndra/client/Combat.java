package fr.elyndra.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * L'interface de combat : vie, mana, barre d'objets, sorts, et la créature visée.
 * Le serveur (ElyndraCore, CombatMod) envoie la Voie, la mana, les sorts et la cible sur elyndra:combat ; la vie, la faim et le sac sont ceux du jeu. On ne lui répond jamais rien.
 * Trois familles qu'on ne confond pas : les objets dans un seul bloc bordé d'or, les sorts à coins coupés à la couleur de la Voie, les menus ronds (Raccourcis).
 * La gemme au bout des barres parle : couleur de la Voie, éteinte quand la mana manque pour le sort choisi, rouge qui bat sous un quart de vie.
 * Les mesures sont celles du croquis (1920 × 1080, taille d'interface 4), comptées depuis le milieu du bas de l'écran.
 */
public final class Combat {
	static final int OCTETS_MAX = 2048;
	private static final int BARRES = 1, TIENT = 2, SORTS = 4, CHER = 8;
	private static final int[] VOIES = { 0xFFB9CBDB, 0xFFFF8A3D, 0xFFB478FF, 0xFF5FE6DC, 0xFF8BE065 }, CLAIRES = { 0xFFE4ECF4, 0xFFFFD9A8, 0xFFE3CCFF, 0xFFC4F7F2, 0xFFD3F5C0 };
	private static final double[] ARRETS = { 0, .26, .58, 1 };
	private static final int[] ROUGE = { 0xFFFF9C86, 0xFFF0281B, 0xFFC40F0A, 0xFF7A0504 }, BLEU = { 0xFF9CC8FF, 0xFF2F7BEA, 0xFF1A55BE, 0xFF0C2F78 }, POISON = { 0xFFCDEB7A, 0xFF7FB52A, 0xFF557F18, 0xFF30500A },
		FANE = { 0xFF8C8290, 0xFF4B424F, 0xFF332B37, 0xFF1C171F }, GEL = { 0xFFD8FAFF, 0xFF6CCBE6, 0xFF3C94B8, 0xFF1C5674 }, OR = { 0xFFFFF0B0, 0xFFFFCB4A, 0xFFD9962A, 0xFF8A5A12 }, SAUT = { 0xFFC8F0FF, 0xFF58B8F0, 0xFF2C80C0, 0xFF164A78 };
	private static final int CALME_APRES = 6000;

	private record Sort(String id, int palier, long fin, int total, boolean cher) {}
	private record Jauge(String nom, double charge, double tenu, int couleur) {}
	private record Etat(int drapeaux, int voie, int niveau, int mana, int max, long attaque, int attaqueTotal, boolean attaqueChere, int choisi, String nom, List<Sort> sorts, @Nullable Jauge jauge) {
		boolean a(int f) { return (drapeaux & f) != 0; }
	}
	private record Cible(int id, String nom, int niveau, double part, long feu) {}
	/** Ce qui glisse : la barre, et la trace claire de ce qui vient d'être perdu. */
	private static final class Vue {
		double part = -1, trace;
		void vers(double p, double dt) { if (part < 0) part = trace = p; part += (p - part) * (1 - Math.exp(-dt * 14)); trace = trace < part ? part : Math.max(part, trace - dt * .45); }
	}
	private static final Etat RIEN = new Etat(0, 0, 0, 0, 1, 0, 1, false, -1, "", List.of(), null);

	private static Etat etat = RIEN;
	private static @Nullable Cible cible, montree;
	private static Vue vie = new Vue(), mana = new Vue(), sienne = new Vue();
	private static double combat = 1, vise;
	private static float derniereVie = -1;
	private static long image, agite;
	private static int ignores;
	private Combat() {}

	static void oublier() { etat = RIEN; cible = montree = null; vie = new Vue(); mana = new Vue(); sienne = new Vue(); vise = 0; derniereVie = -1; }
	/** C'est nous qui dessinons le bas de l'écran. */
	public static boolean la() { return etat.a(BARRES) && Minecraft.getInstance().player != null; }
	/** Une créature est montrée en haut : la barre des votes lui laisse la place. */
	static boolean vise() { return cible != null || vise > .02; }
	/** Pour les essais : barres, sorts, sort choisi, cible, messages ignorés, combat ou calme. */
	public static String etat() { return la() + "|" + etat.sorts.size() + "|" + etat.choisi + "|" + (cible == null ? "" : cible.nom) + "|" + ignores + "|" + (combat > .5); }

	// ------------------------------------------------------------------ messages

	public static void recevoir(byte[] m) {
		try { lire(m); } catch (IOException | RuntimeException e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Combat : message ignoré ({})", e.toString()); }
	}
	private static String mot(DataInputStream d, int max) throws IOException {
		byte[] b = new byte[d.readUnsignedByte()];
		d.readFully(b);
		String s = new String(b, StandardCharsets.UTF_8).replace("§", "");
		if (s.length() > max) throw new IOException("mot");
		return s;
	}
	private static int entier(DataInputStream d, int max) throws IOException { int n = d.readInt(); if (n < 0 || n > max) throw new IOException("nombre " + n); return n; }
	private static void lire(byte[] m) throws IOException {
		if (m.length < 3 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != 1) throw new IOException("version");
		int genre = d.readUnsignedByte(), f = d.readUnsignedByte();
		long t = Echange.maintenant();
		if (genre == 2) {
			Cible c = null;
			if (f == 1) {
				c = new Cible(d.readInt(), mot(d, 60), d.readUnsignedShort(), d.readUnsignedShort() / 1000.0, t + d.readUnsignedShort() * 1000L);
				if (c.part > 1) throw new IOException("part");
			} else if (f != 0) throw new IOException("cible");
			if (d.available() > 0) throw new IOException("trop long");
			if (c != null && (montree == null || montree.id != c.id)) sienne = new Vue();
			cible = c;
			if (c != null) montree = c;
			return;
		}
		if (genre != 1) throw new IOException("genre");
		if (f == 0) { if (d.available() > 0) throw new IOException("trop long"); etat = RIEN; return; }
		int voie = d.readUnsignedByte(), niveau = d.readUnsignedShort(), ma = d.readUnsignedShort(), max = d.readUnsignedShort();
		if (voie >= VOIES.length || max == 0) throw new IOException("voie");
		long fin = 0; int total = 1, choisi = -1; boolean chere = false; String nom = "";
		List<Sort> l = new ArrayList<>();
		if ((f & SORTS) != 0) {
			int r = entier(d, 1 << 20); total = Math.max(1, entier(d, 1 << 20)); fin = r == 0 ? 0 : t + r * 50L; chere = d.readUnsignedByte() == 1;
			choisi = d.readUnsignedByte(); nom = mot(d, 60);
			int n = d.readUnsignedByte();
			if (n > 12) throw new IOException("sorts " + n);
			for (int i = 0; i < n; i++) {
				String id = mot(d, 48);
				if (!id.matches("[a-z0-9_]+")) throw new IOException("sort");
				int palier = d.readUnsignedByte(), reste = entier(d, 1 << 24), tout = entier(d, 1 << 24);
				l.add(new Sort(id, Math.min(palier, 5), reste == 0 ? 0 : t + reste * 50L, Math.max(1, tout), d.readUnsignedByte() == 1));
			}
			if (choisi >= n) choisi = -1;
		}
		Jauge j = null;
		if (d.readUnsignedByte() == 1) j = new Jauge(mot(d, 60), Math.min(1, d.readUnsignedByte() / 200.0), Math.min(1, d.readUnsignedByte() / 200.0), 0xFF000000 | d.readInt());
		if (d.available() > 0) throw new IOException("trop long");
		etat = new Etat(f, voie, niveau, Math.min(ma, max), max, fin, total, chere, choisi, nom, List.copyOf(l), j);
	}

	// ------------------------------------------------------------------ dessin

	private static int p(double x) { return Suivi.p(x); }
	private static int voile(int c, double a) { return (int) Math.round((c >>> 24) * a) << 24 | c & 0xFFFFFF; }
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/" + n + ".png"); }
	/** ou : 0 commence à x, .5 au milieu, 1 finit à x. */
	private static double ecrire(GuiGraphicsExtractor g, String s, int police, double x, double milieu, int c, double ou) {
		double l = Suivi.large(s, police), h = police == Suivi.NOM ? 27 : police == Suivi.LETTRE ? 19 : police == Suivi.FIN ? 21 : 23;
		if (c >>> 24 >= 8) Suivi.ecrire(g, Suivi.suite(s, police), (int) Math.round(x - l * ou), (int) Math.round(milieu) + Suivi.base(0, 0, h), c);
		return l;
	}

	/** À la place de la barre d'objets du jeu. */
	static void bas(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer j = mc.player;
		if (j == null) return;
		long n = System.nanoTime(), t = Echange.maintenant();
		double dt = image == 0 ? 0 : Math.min(.1, (n - image) / 1e9);
		image = n;
		double max = Math.max(1, j.getMaxHealth()), pv = Math.clamp(j.getHealth(), 0, max), or = Math.max(0, j.getAbsorptionAmount()), tout = Math.max(max, pv + or);
		if (derniereVie >= 0 && j.getHealth() < derniereVie - .01 || cible != null || etat.a(TIENT) || etat.jauge != null || pv < max * .5) agite = t;
		derniereVie = j.getHealth();
		combat += ((t - agite < CALME_APRES ? 1 : 0) - combat) * (1 - Math.exp(-dt * 5));
		vie.vers(pv / tout, dt);
		mana.vers((double) etat.mana / etat.max, dt);

		Suivi.regler();
		int e = Polices.echelle(), le = g.guiWidth() * e, he = g.guiHeight() * e;
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		g.pose().translate(le / 2, he);                                           // tout se compte depuis le milieu du bas
		objets(g, mc, j, delta);
		double k = combat;
		int vh = p(20 + 10 * k), vy = -p(148 + 20 * k), mh = p(15 + 5 * k), my = -p(119 + 7 * k), x = -p(358), w = p(716);
		boolean basse = pv < max * .25, manque = etat.a(CHER) && etat.a(TIENT);
		int voie = VOIES[etat.voie];
		int[] sang = j.hasEffect(MobEffects.WITHER) ? FANE : j.hasEffect(MobEffects.POISON) ? POISON : j.isFullyFrozen() ? GEL : ROUGE;
		double bat = basse ? .5 - .5 * Math.cos(n / 1e9 * 2 * Math.PI) : 0;
		barre(g, x, vy, w, vh, vie, sang, 0xFF160506, or > 0 ? Math.min(1 - vie.part, or / tout) : 0, bat, basse ? 0xFFFF3B2E : voie, basse ? .35 + .65 * bat : .55);
		barre(g, x, my, w, mh, mana, BLEU, 0xFF050B1A, 0, 0, manque ? 0 : voie, .4);
		int gros = k > .5 ? Suivi.GRAS : Suivi.LETTRE;
		ecrire(g, tr("vie"), gros, x + p(20), vy + vh / 2.0, 0xFFFFE6DC, 0);
		ecrire(g, (int) Math.ceil(pv) + (or > 0 ? " + " + (int) Math.ceil(or) : "") + " / " + (int) Math.ceil(max), gros, 0, vy + vh / 2.0, 0xFFFFFFFF, .5);
		ecrire(g, tr("mana"), Suivi.LETTRE, x + p(20), my + mh / 2.0, 0xFFDCEBFF, 0);
		ecrire(g, etat.mana + " / " + etat.max, Suivi.LETTRE, 0, my + mh / 2.0, 0xFFFFFFFF, .5);
		experience(g, j, x, w);
		medaillon(g, -p(404), -p(146), p(80 + 12 * k));
		etats(g, j, k);
		if (etat.a(SORTS)) sorts(g, mc, t, le);
		if (etat.jauge != null) jauge(g, etat.jauge);
		g.pose().popMatrix();
	}
	/** Une image de 16 points, au plus près de t : un nombre entier de pixels par point, sauf si elle deviendrait trop petite. */
	static int net(int t) { int q = t / 16 * 16; return q < t * .8 ? t : q; }
	private static String tr(String k, Object... a) { return Component.translatable("elyndra.combat." + k, a).getString(); }

	/** Une barre d'une seule pièce : fond, cadre doré, pointe, et la gemme au milieu de la pointe. gemme 0 : éteinte. */
	private static void barre(GuiGraphicsExtractor g, int x, int y, int w, int h, Vue v, int[] degrade, int fond, double or, double bat, int gemme, double eclat) {
		int b = Suivi.trait(3), o = Suivi.trait(1);
		CarteFormes.Forme f = pointe(h, fond);
		Suivi.rect(g, x - b - o, y - b - o, w + b + o, h + 2 * (b + o), 0xFF180E04);
		g.fillGradient(x - b, y - b, x + w, y, 0xFFFFE296, 0xFFE9BA68);
		g.fillGradient(x - b, y + h, x + w, y + h + b, 0xFFB07832, 0xFF7E521C);
		g.fillGradient(x - b, y, x, y + h, 0xFFE9BA68, 0xFFB07832);
		Suivi.rect(g, x, y, w, h, fond);
		CarteFormes.poser(g, f, x + w, y + h / 2 - f.h() / 2);
		int part = (int) Math.round(w * Math.clamp(v.part, 0, 1)), trace = (int) Math.round(w * Math.clamp(v.trace, 0, 1));
		if (part == 0 && v.part > 0) part = 1;
		if (trace > part) Suivi.rect(g, x + part, y, trace - part, h, 0xD8E9BE98);
		bande(g, x, y, part, h, degrade, bat);
		if (or > 0) bande(g, x + part, y, Math.min(w - part, Math.max(1, (int) Math.round(w * or))), h, OR, 0);
		int r = Math.max(4, (int) Math.round(h * .46)), cx = x + w + (int) Math.round(h * .1), cy = y + h / 2;
		if (gemme != 0) { CarteFormes.Forme l = lueur(); int d = (int) (r * 3.4); g.blit(RenderPipelines.GUI_TEXTURED, l.id(), cx - d / 2, cy - d / 2, 0F, 0F, d, d, l.l(), l.h(), l.l(), l.h(), voile(gemme, eclat)); }
		CarteFormes.Forme q = gemme(r, gemme);
		CarteFormes.poser(g, q, cx - q.l() / 2, cy - q.h() / 2);
	}
	private static void bande(GuiGraphicsExtractor g, int x, int y, int l, int h, int[] c, double bat) {
		if (l <= 0) return;
		for (int i = 0; i < 3; i++) g.fillGradient(x, y + (int) Math.round(h * ARRETS[i]), x + l, y + (int) Math.round(h * ARRETS[i + 1]), Suivi.melange(c[i], 0xFFFFD0A0, bat * .5), Suivi.melange(c[i + 1], 0xFFFF6A40, bat * .5));
	}
	/** La pointe, pour cette hauteur en pixels. Elle commence au bout de la barre. */
	private static CarteFormes.Forme pointe(int px, int fond) {
		double k = CarteFormes.k(), h = px / k, g = h * .62, m = 6, b = Suivi.trait(3) / k, o = b + Suivi.trait(1) / k;
		return CarteFormes.forme("combat_pointe_" + px + "_" + Integer.toHexString(fond & 0xFFFFFF), g + 12, h + 2 * m, z -> z
			.plein(0xFF180E04, 0, m - o, .4 * o, m - o, g + 1.3 * o, m + h / 2, .4 * o, m + h + o, 0, m + h + o)
			.plein(0xFFF2C878, 0, m - b, .4 * b, m - b, g + 1.3 * b, m + h / 2, 0, m + h / 2)
			.plein(0xFF9A6828, 0, m + h / 2, g + 1.3 * b, m + h / 2, .4 * b, m + h + b, 0, m + h + b)
			.plein(0xFF000000 | fond, 0, m, 0, m, g, m + h / 2, 0, m + h));
	}
	private static CarteFormes.Forme lueur() { return CarteFormes.forme("combat_lueur", 64, 64, z -> z.disque(32, 32, 31, d -> (int) (255 * Math.pow(1 - d, 2)) << 24 | 0xFFFFFF)); }
	private static CarteFormes.Forme gemme(int px, int couleur) {
		double r = px / CarteFormes.k(), c = r + 1, l = .78;
		int b = couleur == 0 ? 0xFF3A3C46 : couleur;
		return CarteFormes.forme("combat_gemme_" + px + "_" + Integer.toHexString(couleur), 2 * c, 2 * c, z -> {
			for (double[] q : new double[][] { { 1, 0 }, { .9, 1 }, { .7, 2 } }) { double s = r * q[0]; z.plein(q[1] == 1 ? 0xFFF0BE68 : 0xFF1E1206, c, c - s, c + s * l, c, c, c + s, c - s * l, c); }
			double s = r * .63;
			z.plein(Suivi.melange(b, 0xFFFFFFFF, couleur == 0 ? .1 : .5), c, c - s, c, c, c - s * l, c).plein(b, c, c - s, c + s * l, c, c, c).plein(Suivi.melange(b, 0xFF000000, .28), c - s * l, c, c, c, c, c + s).plein(Suivi.melange(b, 0xFF000000, .48), c, c, c + s * l, c, c, c + s);
		});
	}

	private static void experience(GuiGraphicsExtractor g, LocalPlayer j, int x, int w) {
		boolean saut = j.jumpableVehicle() != null;
		double part = Math.clamp(saut ? j.getJumpRidingScale() : j.experienceProgress, 0, 1);
		int y = -p(97), h = Suivi.trait(6), b = Suivi.trait(1);
		Suivi.rect(g, x - b, y, w + 2 * b, h, 0xE105080E);
		int[] c = saut ? SAUT : OR;
		g.fillGradient(x, y + b, x + (int) Math.round(w * part), y + h - b, c[1], c[2]);
	}
	private static void medaillon(GuiGraphicsExtractor g, int cx, int cy, int d) {
		boolean fin = d > 104;
		double k = d / 178.0;
		int tl = fin ? 192 : 96, th = fin ? 200 : 100, l = (int) Math.round(192 * k), h = (int) Math.round(200 * k), t = (int) Math.round(120 * k), tc = t > 30 ? 2 : 1;
		g.blit(RenderPipelines.GUI_TEXTURED, image("combat/medaillon" + (fin ? "" : "_petit")), cx - (int) Math.round(96 * k), cy - (int) Math.round(91 * k), 0F, 0F, l, h, tl, th, tl, th, 0xFFFFFFFF);
		if (etat.voie > 0) g.blit(RenderPipelines.GUI_TEXTURED, image("groupe/voies" + (tc == 2 ? "" : "_petit")), cx - t / 2, cy - t / 2, etat.voie * 60F * tc, 0F, t, t, 60 * tc, 60 * tc, 300 * tc, 60 * tc, 0xFFFFFFFF);
		if (etat.niveau > 0) ecrire(g, String.valueOf(etat.niveau), Suivi.LETTRE, cx, cy + 83 * k, 0xFFFFE7B0, .5);
	}
	/** Armure, monture, faim, air, à gauche des barres. Au calme, seulement ce qui mérite un regard. */
	private static void etats(GuiGraphicsExtractor g, LocalPlayer j, double k) {
		int x = -p(500), y = -p(158), z = -p(123), arm = j.getArmorValue(), faim = j.getFoodData().getFoodLevel();
		double haut = j.getVehicle() instanceof LivingEntity m ? m.getHealth() : -1;
		if (arm > 0 && k > .02) x -= petit(g, 0, String.valueOf(arm), x, y, voile(0xFFFFFFFF, k)) + p(14);
		if (haut >= 0) petit(g, 2, String.valueOf((int) Math.ceil(haut)), x, y, 0xFFFFC4CE);
		x = -p(500);
		double a = faim < 20 ? 1 : k;
		if (a > .02) x -= petit(g, 1, String.valueOf(faim), x, z, voile(faim <= 6 ? 0xFFFF8A7A : 0xFFFFFFFF, a)) + p(14);
		if (j.getAirSupply() < j.getMaxAirSupply()) petit(g, 3, String.valueOf(Math.max(0, (int) Math.ceil(j.getAirSupply() / 20.0))), x, z, j.getAirSupply() < 80 ? 0xFFFF8A7A : 0xFF9AD4FF);
	}
	/** Une icône et son chiffre, qui finissent à droite. Rend la largeur. */
	private static int petit(GuiGraphicsExtractor g, int quoi, String s, int droite, int milieu, int c) {
		int l = (int) Math.ceil(ecrire(g, s, Suivi.GRAS, droite, milieu, c, 1)), a = c >>> 24 << 24 | 0xFFFFFF, t = p(30), x = droite - l - p(9) - t;
		if (quoi == 0) { int u = Math.max(1, t / 8), w = 7 * u, h = 8 * u; g.blit(RenderPipelines.GUI_TEXTURED, image("combat/armure"), x + (t - w) / 2, milieu - h / 2, 0F, 0F, w, h, 7, 8, 7, 8, a); }
		else if (quoi == 1) g.blit(RenderPipelines.GUI_TEXTURED, image("sprites/bulle/cuisse"), x, milieu - t / 2, 0F, 0F, t, t, 9, 9, 9, 9, a);
		else Tera.signe(g, quoi == 2 ? "coeur" : "goutte", x + t / 2, milieu, 24, c);
		return l + p(9) + t;
	}

	// ---- les objets

	private static void objets(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer j, DeltaTracker delta) {
		int t = p(72), pas = p(82), x0 = -p(362), y = -p(80), m = p(4), w = 8 * pas + t + 2 * m, b = Suivi.trait(3), o = Suivi.trait(2);
		Suivi.rect(g, x0 - m - b - o, y - m - b - o, w + 2 * (b + o), t + 2 * (m + b + o), 0xD01A1006);
		g.fillGradient(x0 - m, y - m, x0 - m + w, y + t + m, 0xFA221A10, 0xFA0E0B08);
		Suivi.encadre(g, x0 - m - b, y - m - b, w + 2 * b, t + 2 * (m + b), b, 0xFFE3B25E);
		int tenu = j.getInventory().getSelectedSlot();
		for (int i = 0; i < 9; i++) case_(g, mc, j, j.getInventory().getItem(i), x0 + i * pas, y, t, i == tenu, touche(mc.options.keyHotbarSlots[i]), delta);
		ItemStack autre = j.getOffhandItem();
		if (!autre.isEmpty()) {
			int x = j.getMainArm() == HumanoidArm.RIGHT ? x0 - m - p(26) - t : x0 + 8 * pas + t + m + p(26);
			case_(g, mc, j, autre, x, y, t, false, "", delta);
		}
	}
	private static void case_(GuiGraphicsExtractor g, Minecraft mc, LocalPlayer j, ItemStack s, int x, int y, int t, boolean tenu, String touche, DeltaTracker delta) {
		int b = Suivi.trait(tenu ? 3 : 2);
		if (tenu) { int d = p(5); Suivi.rect(g, x - d, y - d, t + 2 * d, t + 2 * d, 0x50FFC94A); }
		g.fillGradient(x, y, x + t, y + t, tenu ? 0xF8345474 : 0xF0183248, tenu ? 0xF814263E : 0xF0081220);
		Suivi.encadre(g, x, y, t, t, b, tenu ? 0xFFFFD772 : 0xFF3E6C93);
		if (!s.isEmpty()) {
			int c = net(p(62));                // un nombre entier de pixels par point : l'objet reste net
			g.pose().pushMatrix();
			g.pose().translate(x + (t - c) / 2F, y + (t - c) / 2F);
			g.pose().scale(c / 16F);
			g.item(j, s, 0, 0, 1);
			g.pose().popMatrix();
			g.nextStratum();
			float r = j.getCooldowns().getCooldownPercent(s, delta.getGameTimeDeltaPartialTick(false));
			if (r > 0) { int h = (int) Math.ceil((t - 2 * b) * r); Suivi.rect(g, x + b, y + t - b - h, t - 2 * b, h, 0x90FFFFFF); }
			if (s.isBarVisible()) { int l = t - p(20), px = (int) Math.round(l * s.getBarWidth() / 13.0), h = Suivi.trait(4); Suivi.rect(g, x + p(10), y + t - p(11), l, h, 0xFF000000); Suivi.rect(g, x + p(10), y + t - p(11), px, Math.max(1, h - Suivi.trait(1)), 0xFF000000 | s.getBarColor()); }
			if (s.getCount() > 1) ecrire(g, String.valueOf(s.getCount()), Suivi.GRAS, x + t - p(7), y + t - p(14), 0xFFFFFFFF, 1);
		}
		if (!touche.isEmpty() && touche.length() <= 3) ecrire(g, touche, Suivi.LETTRE, x + p(8), y + p(13), tenu ? 0xFFFFE7B0 : 0xFFC6D3E0, 0);
	}
	private static String touche(KeyMapping k) { return k == null || k.isUnbound() ? "" : k.getTranslatedKeyMessage().getString(); }

	// ---- les sorts

	private static void sorts(GuiGraphicsExtractor g, Minecraft mc, long t, int le) {
		int n = etat.sorts.size(), gauche = p(432);
		boolean main = !mc.player.getOffhandItem().isEmpty() && mc.player.getMainArm() == HumanoidArm.LEFT;
		if (main) gauche += p(98);
		double besoin = p(72 + 14 + 82 * n + 12), s = Math.clamp((le / 2.0 - gauche - p(6)) / besoin, .45, 1);        // petit écran : ils se serrent, le reste ne bouge pas
		g.pose().pushMatrix();
		g.pose().translate(gauche, 0);
		if (s < 1) g.pose().scale((float) s);
		int y = -p(80), c = p(72), pas = p(82);
		cadreSort(g, 0, y, c, false);
		int q = net(p(52)), v = new int[] { 0, 0, 2, 1, 3 }[etat.voie];
		g.blit(RenderPipelines.GUI_TEXTURED, image("combat/attaque"), (c - q) / 2, y + (c - q) / 2, v * 16F, 0F, q, q, 16, 16, 64, 16, etat.attaqueChere ? 0xFF4A5766 : 0xFFFFFFFF);
		recharge(g, 0, y, c, etat.attaque - t, etat.attaqueTotal * 50.0, false);
		bouton(g, mc.options.keyAttack, 1, -p(9), y - p(12));
		for (int i = 0; i < n; i++) {
			Sort o = etat.sorts.get(i);
			int x = p(14) + (i + 1) * pas;
			boolean choisi = i == etat.choisi;
			cadreSort(g, x, y, c, choisi);
			long reste = o.fin - t;
			Dessins.objet(g, "elyndra:sort_" + o.id, x + c / 2, y + c / 2, 50, o.cher && reste <= 0);
			recharge(g, x, y, c, reste, o.total * 50.0, true);
			if (o.fin > 0 && reste <= 0 && reste > -350) { int d = p(6); Suivi.rect(g, x + d, y + d, c - 2 * d, c - 2 * d, voile(0xFFFFF2C0, .55 * (1 + reste / 350.0))); }       // de nouveau prêt
			for (int k = 0; k < o.palier; k++) { CarteFormes.Forme f = CarteFormes.forme("combat_palier", 14, 14, z -> z.plein(0xFF3C2408, 7, 0, 14, 7, 7, 14, 0, 7).plein(0xFFFFD772, 7, 2.4, 11.6, 7, 7, 11.6, 2.4, 7)); CarteFormes.poser(g, f, x + c / 2 + (int) Math.round((k - (o.palier - 1) / 2.0) * p(14)) - f.l() / 2, y + c - p(2) - f.h() / 2); }
			if (choisi) bouton(g, mc.options.keyUse, 2, x - p(9), y - p(12));
			else if (n > 1) { int fois = Math.floorMod(i - Math.max(0, etat.choisi), n); String k = touche(mc.options.keySwapOffhand); if (!k.isEmpty()) Raccourcis.carre(g, fois > 1 ? k + " × " + fois : k, x - p(9), y - p(12), 0xFFF7FAFC, 0xFFCFDAE4, false); }
		}
		if (etat.choisi >= 0) {
			double l = Suivi.large(etat.nom, Suivi.GRAS), m = p(14) + (etat.choisi + 1) * pas + c / 2.0, bord = (le / 2.0 - gauche) / s - p(8);
			ecrire(g, etat.nom, Suivi.GRAS, Math.max(0, Math.min(m - l / 2, bord - l)), y - p(29), CLAIRES[etat.voie], 0);
		}
		g.pose().popMatrix();
	}
	private static void cadreSort(GuiGraphicsExtractor g, int x, int y, int c, boolean choisi) {
		int voie = VOIES[etat.voie];
		if (choisi) { CarteFormes.Forme l = lueur(); int d = c + p(44); g.blit(RenderPipelines.GUI_TEXTURED, l.id(), x + c / 2 - d / 2, y + c / 2 - d / 2, 0F, 0F, d, d, l.l(), l.h(), l.l(), l.h(), voile(voie, .8)); }
		double t = c / CarteFormes.k();
		CarteFormes.Forme f = CarteFormes.forme("combat_sort_" + c + "_" + etat.voie + choisi, t + 8, t + 8, z -> {
			coupe(z, t, 3, 0xEB080504); coupe(z, t, 0, choisi ? 0xFFFFD772 : voie); coupe(z, t, choisi ? -4 : -3, Suivi.melange(0xFF120C10, voie, .13));
		});
		CarteFormes.poser(g, f, x + c / 2 - f.l() / 2, y + c / 2 - f.h() / 2);
	}
	private static void coupe(CarteFormes.Toile z, double t, double q, int c) {
		double a = 4 - q, b = 4 + t + q, u = 12 + .4 * q;
		z.plein(c, a + u, a, b - u, a, b, a + u, b, b - u, b - u, b, a + u, b, a, b - u, a, a + u);
	}
	private static void recharge(GuiGraphicsExtractor g, int x, int y, int c, long reste, double total, boolean dire) {
		if (reste <= 0) return;
		int b = p(4), h = (int) Math.ceil((c - 2 * b) * Math.clamp(reste / total, 0, 1));
		g.nextStratum();
		if (dire) Suivi.rect(g, x + b, y + b, c - 2 * b, c - 2 * b, 0x60040810);
		Suivi.rect(g, x + b, y + c - b - h, c - 2 * b, h, 0x90040810);
		if (!dire) return;
		double s = reste / 1000.0;
		String m = s >= 3600 ? (int) Math.ceil(s / 3600) + " h" : s >= 100 ? (int) Math.ceil(s / 60) + " m" : s >= 10 ? String.valueOf((int) Math.ceil(s)) : tr("secondes", (int) (Math.ceil(s * 10) / 10), (int) Math.ceil(s * 10) % 10);
		ecrire(g, m, Suivi.NOM, x + c / 2.0, y + c / 2.0, 0xFFFFFFFF, .5);
	}
	/** La touche d'un clic : une petite souris si c'est bien ce bouton, sinon le nom de la touche. */
	private static void bouton(GuiGraphicsExtractor g, KeyMapping k, int clic, int x, int y) {
		if (!k.isDefault()) { String s = touche(k); if (!s.isEmpty()) Raccourcis.carre(g, s, x, y, 0xFFF7FAFC, 0xFFCFDAE4, false); return; }
		CarteFormes.Forme f = CarteFormes.forme("combat_souris_" + clic, 28, 30, z -> {
			z.plein(0xFF04080D, 0, 0, 28, 0, 28, 30, 0, 30).plein(0xFFE6EDF3, 2, 2, 26, 2, 26, 28, 2, 28);
			double[] o = new double[48], i = new double[48];
			for (int n = 0; n < 24; n++) { double a = n * Math.PI / 12, cx = 14, cy = Math.sin(a) < 0 ? 12 : 18; o[2 * n] = cx + 8 * Math.cos(a); o[2 * n + 1] = cy + 8 * Math.sin(a); i[2 * n] = cx + 6 * Math.cos(a); i[2 * n + 1] = cy + 6 * Math.sin(a); }
			z.plein(0xFF151C26, o).plein(0xFFFFFFFF, i);
			double d = clic == 1 ? -1 : 1;
			z.plein(0xFFE25C0A, 14 + d, 6.2, 14 + 3 * d, 6.8, 14 + 5 * d, 9, 14 + 6 * d, 12, 14 + 6 * d, 14, 14 + d, 14).trait(1.6, 0xFF151C26, 14, 5, 14, 15).trait(1.6, 0xFF151C26, 7, 15, 21, 15);
		});
		CarteFormes.poser(g, f, x - Suivi.trait(2), y - Suivi.trait(2));
	}

	/** Le sort qu'on garde appuyé : à sa couleur jusqu'au bout, puis ce qu'on gagne à tenir, en or. */
	private static void jauge(GuiGraphicsExtractor g, Jauge j) {
		int w = p(420), h = p(16), x = -w / 2, y = -p(212), b = Suivi.trait(2);
		boolean plein = j.tenu >= 1;
		Suivi.rect(g, x - 2 * b, y - 2 * b, w + 4 * b, h + 4 * b, 0xC0080504);
		Suivi.encadre(g, x - b, y - b, w + 2 * b, h + 2 * b, b, plein ? 0xFFFFE9A0 : 0xFFB98A3E);
		int c = j.couleur, a = (int) Math.round(w * (j.tenu > 0 ? 1 : j.charge));
		g.fillGradient(x, y, x + a, y + h, Suivi.melange(c, 0xFFFFFFFF, .35), Suivi.melange(c, 0xFF000000, .25));
		if (j.tenu > 0) g.fillGradient(x, y, x + (int) Math.round(w * j.tenu), y + h, OR[0], OR[2]);
		ecrire(g, j.nom, Suivi.GRAS, 0, y - p(20), plein ? 0xFFFFE08A : 0xFFFFFFFF, .5);
	}

	// ---- la créature visée

	static void cible(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		double dt = Math.min(.1, delta.getRealtimeDeltaTicks() / 20);
		vise = Math.clamp(vise + (cible != null && la() ? dt / .15 : -dt / .35), 0, 1);
		Cible c = montree;
		if (c == null || vise <= .02 || mc.player == null || Cinematique.bandes() >= .3 || EcranDialogue.la() || mc.getDebugOverlay().showDebugScreen()) return;
		if (cible != null) sienne.vers(c.part, dt);
		Suivi.regler();
		Interface.poser(g, "boss", () -> cible(g, mc, c));
	}
	private static void cible(GuiGraphicsExtractor g, Minecraft mc, Cible c) {
		int e = Polices.echelle(), le = g.guiWidth() * e, boss = ((fr.elyndra.client.mixin.BossAccessor) mc.gui.hud.getBossOverlay()).elyndra$barres().size();
		double v = Voile.mettre(Voile.part() * vise);
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		g.pose().translate(le / 2, boss > 0 ? (3 + 19 * Math.min(boss, 4)) * e : 0);
		int w = p(480), x = -w / 2, y = p(52), h = p(22);
		for (int i = 0; i < 24; i++) { double q = Math.min(1, Math.min(i, 23 - i) / 6.0); Suivi.rect(g, -p(340) + p(680) * i / 24, p(8), p(680) * (i + 1) / 24 - p(680) * i / 24, p(82), (int) (175 * q) << 24 | 0x060A12); }
		String nom = c.nom.startsWith("entity.") ? Component.translatable(c.nom).getString() : c.nom, niv = c.niveau > 0 ? tr("niveau", c.niveau) : "";
		double ln = niv.isEmpty() ? 0 : ecrire(g, niv, Suivi.GRAS, x + w, p(31), 0xFFDCE6F0, 1) + p(16);
		ecrire(g, Suivi.couper(nom, Suivi.NOM, w - ln, 1).get(0), Suivi.NOM, x, p(31), 0xFFFFE3A0, 0);
		barre(g, x, y, w, h, sienne, ROUGE, 0xFF160506, 0, 0, VOIES[etat.voie], .4);
		ecrire(g, tr("part", c.part <= 0 ? 0 : Math.max(1, (int) Math.floor(100 * c.part))), Suivi.LETTRE, 0, y + h / 2.0, 0xFFFFFFFF, .5);
		long feu = c.feu - Echange.maintenant();
		if (feu > 0) {
			int f = p(32), fy = p(86);
			g.fillGradient(x, fy, x + f, fy + f, 0xF0183248, 0xF0081220); Suivi.encadre(g, x, fy, f, f, Suivi.trait(2), 0xFFE07B3A);
			Dessins.objet(g, "elyndra:sort_boule_de_feu", x + f / 2, fy + f / 2, 24, false);
			ecrire(g, tr("sec", (feu + 999) / 1000), Suivi.LETTRE, x + f + p(8), fy + f / 2.0, 0xFFFFC79A, 0);
		}
		g.pose().popMatrix();
		Voile.mettre(v);
	}
}
