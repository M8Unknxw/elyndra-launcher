package fr.elyndra.client;

import static fr.elyndra.client.Croquis.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

/** Croquis des bulles d'objets, posées sur le vrai inventaire. Croquis.etat : 0 baguette, 1 armure, 2 épée comparée, 3 plat, 4 matériau, 5 bloc simple, 6 niveau trop haut, 7 objet pas reconnu. */
final class CroquisBulles extends InventoryScreen {
	/** Les cases pointées, dans l'ordre des états. */
	private static final int[] CASES = { 36, 23, 30, 22, 14, 17, 33, 12 };
	private static final List<String> SIGNES = List.of("souris", "gauche", "droite", "etoile", "glyphe", "chasse", "lien");
	private static final int L = 460, M = 18, OBJET = 64, ROUGE = 0xFFFF7D6B, AME = 0xFFE3C6FF;

	CroquisBulles() { super(Minecraft.getInstance().player); }
	@Override protected void init() { super.init(); clearWidgets(); }
	@Override public boolean isPauseScreen() { return false; }

	@Override public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		super.extractRenderState(g, width / 2 - 40, topPos - 12, d);
		Suivi.regler();
		Relief.image();
		int e = Polices.echelle();
		g.nextStratum();
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		try { dessin(g, width * e, height * e, e); } finally { g.pose().popMatrix(); }
	}

	private void dessin(GuiGraphicsExtractor g, int le, int he, int e) {
		int quoi = Croquis.etat;
		Slot s = menu.slots.get(CASES[quoi]);
		int cx = (leftPos + s.x) * e, cy = (topPos + s.y) * e, c = 16 * e;
		g.fill(cx, cy, cx + c, cy + c, quoi == 6 ? 0x40FF7D6B : 0x38FFFFFF);
		cadre(g, cx - e, cy - e, c + 2 * e, c + 2 * e, Suivi.trait(3), quoi == 6 ? ROUGE : OR);
		List<Carte> l = switch (quoi) {
			case 0 -> List.of(baguette());
			case 1 -> List.of(armure());
			case 2 -> List.of(epee(true), epee(false));
			case 3 -> List.of(plat());
			case 4 -> List.of(materiau());
			case 5 -> List.of(simple(s.getItem().getHoverName().getString()));
			case 6 -> List.of(tropHaut());
			default -> List.of(inconnu());
		};
		int ecart = p(8), w = -ecart, h = 0, bord = p(14);
		for (Carte k : l) { w += k.w() + ecart; h = Math.max(h, k.h()); }
		int x = cx + c + p(11), y = Math.clamp(cy - p(20), bord, Math.max(bord, he - bord - h));
		if (x + w > le - p(6)) x = Math.max(p(6), cx - p(14) - w);
		for (Carte k : l) { k.dessiner(g, x, y); x += k.w() + ecart; }
	}

	// ------------------------------------------------------------------ les bulles

	private static Carte baguette() {
		Carte c = new Carte("jq_baguette", "Bâton du pyromancien", VOIES[1]).sous("Baguette", null, 0, "Voie du Feu", VOIES[1]);
		c.voie = 1;
		c.ligne(28, (g, x, y, w) -> { marque(g, "lien", x + p(9), y, 18, AME); texte(g, "Liée à ton âme", Suivi.FIN, x + p(28), y, AME); });
		c.filet();
		c.ligne(30, (g, x, y, w) -> { texte(g, "Dégâts", Suivi.BUT, x, y, DOUX); signe(g, "coeur", x + w - p(10), y, 18, 0xFFFF6B6B); droite(g, "1", Suivi.GRAS, x + w - p(26), y, CLAIR); });
		c.stat("Vitesse", "1 coup par seconde", null, 0);
		c.titre("Tes touches", null);
		c.touches(new String[] { "droite" }, "Lancer le sort actif");
		c.touches(new String[] { "droite", "tenu" }, "Il grossit, relâche-le");
		c.touches(new String[] { "gauche" }, "Attaque de base, sans mana");
		c.touches(new String[] { "F" }, "Changer de sort");
		c.touches(new String[] { "Maj", "+", "F" }, "Ouvrir le grimoire");
		return c;
	}

	private static Carte armure() {
		Carte c = new Carte("plastron_diable", "Plastron de braise", RARETES[3]).sous("Plastron", "Épique", RARETES[3], null, 0);
		c.plus = 5;
		c.niveaux(22, 12, 20, 4);
		c.titre("Ce qu'il donne", "face à ta Tunique d'Azurine");
		c.stat("Armure", "9,3", "+0,2", 1);
		c.stat("Robustesse", "4,1", "+0,7", 1);
		c.stat("Résistance magique", "7 %", "−2 %", -1);
		c.stat("Vie", "+1", "=", 0);
		c.trait("Feu et lave : dégâts −15 %");
		c.titre("Dépouille du Diable", "2 sur 4");
		c.palier(2, true, "Dégâts +4 %", null);
		c.palier(4, false, "Dégâts +4 %, vie +4", "Le feu ne te touche plus");
		c.filet();
		c.serti("cristal_rempart", "Cristal de rempart", "−4 % reçus des créatures");
		c.glyphe("Protection II", "dégâts reçus −8 %");
		c.glyphe("Solidité II", "s'use moins vite");
		c.filet();
		c.solidite(510, 680);
		c.prix("150", null);
		return c;
	}

	private static Carte epee(boolean pointee) {
		Carte c;
		if (pointee) {
			c = new Carte("epee_diable", "Lame du Diable", RARETES[3]).sous("Épée", "Épique", RARETES[3], null, 0);
			c.plus = 5;
			c.niveaux(22, 12, 20, 6);
			c.titre("Ce qu'elle donne", "face à la tienne");
			c.stat("Dégâts", "11,3", "+0,6", 1);
			c.stat("Coups par seconde", "1,6", "=", 0);
			c.stat("Critique", "6 %", "−3 %", -1);
			c.stat("Vol de vie", "1 %", "−1 %", -1);
			c.filet();
			c.trait("Enflamme ce qu'elle touche");
			c.trait("+25 % contre les créatures du Temple");
			c.filet();
			c.serti(null, "Châsse vide", "un cristal peut y aller");
			c.glyphe("Tranchant I", "dégâts +1");
			c.filet();
			c.solidite(1980, 2200);
			c.prix("150", null);
		} else {
			c = new Carte("epee_bleue", "Lame d'Azurine", 0xFF8BE4FF).sous("Épée", null, 0, null, 0);
			c.ruban = "En main";
			c.plus = 7;
			c.niveaux(18, 15, 18, 3);
			c.titre("Ce qu'elle donne", null);
			c.stat("Dégâts", "10,7", null, 0);
			c.stat("Coups par seconde", "1,6", null, 0);
			c.stat("Critique", "9 %", null, 0);
			c.stat("Vol de vie", "2 %", null, 0);
			c.filet();
			c.serti("cristal_rage", "Cristal de rage", "+4 % contre les créatures");
			c.glyphe("Tranchant III", "dégâts +2");
			c.filet();
			c.solidite(828, 1800);
		}
		return c;
	}

	private static Carte plat() {
		Carte c = new Carte("plat_tourte_doree", "Tourte Dorée d'Elina", TITRE).sous("Plat", null, 0, "Cuisson parfaite", OR);
		c.etoile = true;
		c.ligne(8, (g, x, y, w) -> {});
		c.icones("Te nourrit", "hud/food_full", null, 6);
		c.icones("Cœurs en plus", "hud/heart/absorbing_full", "hud/heart/container", 6);
		c.stat("Pendant", "4 min", null, 0);
		c.filet();
		c.stat("Régénération II", "10 s", null, 0);
		c.filet();
		c.note("Remplace ton autre plat parfait en cours");
		return c;
	}

	private static Carte materiau() {
		Carte c = new Carte("coeur_braise", "Cœur de braise", RARETES[4]).sous("Butin", "Légendaire", RARETES[4], null, 0);
		c.note("Il bat encore, chaud comme une forge");
		c.titre("Pour fabriquer", null);
		c.ligne(40, (g, x, y, w) -> { vrai(g, "plastron_veilleur", x + p(16), y, 32); texte(g, "Plastron du Veilleur", Suivi.BUT, x + p(44), y, CLAIR); });
		c.titre("Où le trouver", "dès le niveau 8");
		c.lieu("Blaze", "rarement");
		c.lieu("Cube de magma", "très rarement");
		c.filet();
		c.prix("80", "240 pour les 3");
		return c;
	}

	private static Carte simple(String nom) { Carte c = new Carte(null, nom, CLAIR); c.petite = true; return c; }

	private static Carte tropHaut() {
		Carte c = new Carte("heaume_veilleur", "Grand heaume du Veilleur", RARETES[3]).sous("Casque lourd", null, 0, null, 0);
		c.refus = true;
		c.ligne(62, (g, x, y, w) -> {
			int h = p(46), y0 = y - h / 2;
			g.fillGradient(x, y0, x + w, y0 + h, 0x70A02A20, 0x40601812); cadre(g, x, y0, w, h, Suivi.trait(1), ROUGE);
			signe(g, "cadenas", x + p(22), y, 24, ROUGE);
			texte(g, "Niveau 30 requis", Suivi.GRAS, x + p(44), y, 0xFFFFB3A6);
			droite(g, "tu es niveau 26", Suivi.FIN, x + w - p(14), y, CLAIR);
		});
		c.titre("Ce qu'il donne", null);
		c.stat("Armure", "3", null, 0);
		c.stat("Robustesse", "3", null, 0);
		c.stat("Résistance magique", "3 %", null, 0);
		c.stat("Recul", "−10 %", null, 0);
		c.titre("Harnois du Veilleur", "0 sur 4");
		c.palier(2, false, "Armure +5 %", null);
		c.palier(4, false, "Armure +5 %, vie +4", "Résistance magique +8 %");
		c.filet();
		c.solidite(440, 440);
		return c;
	}

	/** Un objet que le mod ne connaît pas : ses lignes à lui, dans l'ordre et mot pour mot, juste mieux habillées. */
	private static Carte inconnu() {
		Carte c = new Carte("pierre_affinage", "Pierre d'affinage", 0xFFFFC46B);
		c.brute("Pour renforcer une pièce d'équipement.", DOUX);
		c.brute("Forge des renforts : /renfort, ou l'Armurier", PALE);
		return c;
	}

	// ------------------------------------------------------------------ outils

	private interface Trace { void faire(GuiGraphicsExtractor g, int x, int milieu, int w); }
	private record Rang(int h, Trace t) {}

	static void marque(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int i = SIGNES.indexOf(nom), t = p(taille);
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/bulle_signes_" + taille + "_" + Polices.echelle() + ".png"), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, SIGNES.size() * (t + 2), t, c);
	}
	/** Un vrai objet du jeu, avec son image d'Elyndra. */
	static void vrai(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille) {
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "cr_" + nom));
		int t = p(taille);
		g.pose().pushMatrix();
		g.pose().translate(cx - t / 2, cy - t / 2);
		g.pose().scale(t / 16F);
		g.fakeItem(s, 0, 0);
		g.pose().popMatrix();
	}

	private static final class Carte {
		final @Nullable String image;
		final String nom;
		final int couleur;
		final List<Rang> rangs = new ArrayList<>();
		String sorte = "", rare = "", autre = "", ruban = "";
		int cRare, cAutre, plus, voie = -1;
		boolean etoile, petite, refus;

		Carte(@Nullable String image, String nom, int couleur) { this.image = image; this.nom = nom; this.couleur = couleur; }
		Carte sous(String sorte, @Nullable String rare, int cRare, @Nullable String autre, int cAutre) { this.sorte = sorte; this.rare = rare == null ? "" : rare; this.cRare = cRare; this.autre = autre == null ? "" : autre; this.cAutre = cAutre; return this; }

		void ligne(int h, Trace t) { rangs.add(new Rang(h, t)); }
		void filet() { ligne(15, (g, x, y, w) -> Croquis.filet(g, x, y, w)); }
		void titre(String s, @Nullable String fin) {
			ligne(38, (g, x, y, w) -> {
				int f = fin == null ? 0 : large(fin, Suivi.LETTRE) + p(12);
				partie(g, s, x, y + p(3), w - f);
				if (fin != null) droite(g, fin, Suivi.LETTRE, x + w, y + p(3), PALE);
			});
		}
		/** sens : 1 mieux, -1 moins bien, 0 pareil. */
		void stat(String quoi, String n, @Nullable String ecart, int sens) {
			ligne(27, (g, x, y, w) -> {
				texte(g, quoi, Suivi.BUT, x, y, DOUX);
				int d = x + w;
				if (ecart != null) { droite(g, ecart, Suivi.GRAS, d, y, sens > 0 ? VERT : sens < 0 ? ROUGE : GRIS); d -= p(78); }
				droite(g, n, Suivi.GRAS, d, y, CLAIR);
			});
		}
		void niveaux(int requis, int piece, int max, int xp) {
			ligne(30, (g, x, y, w) -> {
				signe(g, "coche", x + p(9), y, 18, VERT);
				texte(g, "Niveau " + requis + " requis", Suivi.FIN, x + p(26), y, VERT);
				String s = "Pièce niveau " + piece;
				int bw = p(80), sw = p(6), d = x + w - bw;
				for (int i = 0; i < 10; i++) Suivi.rect(g, d + i * bw / 10, y - p(3), sw, p(8), i < xp ? OR : 0xFF22344A);
				droite(g, s, Suivi.FIN, d - p(12), y, DOUX);
			});
		}
		void palier(int n, boolean actif, String a, @Nullable String b) {
			ligne(b == null ? 29 : 52, (g, x, y, w) -> {
				int y1 = b == null ? y : y - p(12), k = p(22), ky = y1 - k / 2;
				Suivi.rect(g, x, ky, k, k, actif ? 0xFF1D5A36 : 0xFF111B27); cadre(g, x, ky, k, k, Suivi.trait(1), actif ? VERT : 0xFF3A4B5C);
				centre(g, String.valueOf(n), Suivi.FIN, x + k / 2, y1, actif ? CLAIR : PALE);
				int c = actif ? VERT : PALE;
				texte(g, a, Suivi.FIN, x + p(34), y1, c);
				if (b != null) texte(g, b, Suivi.FIN, x + p(34), y1 + p(24), c);
				droite(g, actif ? "actif" : "à venir", Suivi.LETTRE, x + w, y1, actif ? VERT : GRIS);
			});
		}
		void serti(@Nullable String cristal, String quoi, String effet) {
			ligne(34, (g, x, y, w) -> {
				if (cristal == null) marque(g, "chasse", x + p(16), y, 24, GRIS); else vrai(g, cristal, x + p(16), y, 32);
				texte(g, quoi, Suivi.FIN, x + p(42), y, cristal == null ? PALE : AME);
				droite(g, effet, Suivi.FIN, x + w, y, cristal == null ? GRIS : CLAIR);
			});
		}
		void glyphe(String quoi, String effet) {
			ligne(28, (g, x, y, w) -> { marque(g, "glyphe", x + p(16), y, 18, SIGNE); texte(g, quoi, Suivi.FIN, x + p(42), y, 0xFFB9DDF5); droite(g, effet, Suivi.FIN, x + w, y, CLAIR); });
		}
		void trait(String s) { ligne(28, (g, x, y, w) -> { marque(g, "etoile", x + p(16), y, 18, ORANGE); texte(g, s, Suivi.FIN, x + p(42), y, CLAIR); }); }
		void lieu(String qui, String quand) { ligne(27, (g, x, y, w) -> { texte(g, qui, Suivi.BUT, x, y, CLAIR); droite(g, quand, Suivi.FIN, x + w, y, DOUX); }); }
		void note(String s) { ligne(30, (g, x, y, w) -> texte(g, s, Suivi.FIN, x, y, PALE)); }
		void brute(String s, int c) { ligne(26, (g, x, y, w) -> texte(g, s, Suivi.FIN, x, y, c)); }
		void solidite(int reste, int max) {
			ligne(30, (g, x, y, w) -> {
				double k = reste / (double) max;
				String s = argent(reste) + " sur " + argent(max);
				texte(g, "Solidité", Suivi.FIN, x, y, DOUX);
				droite(g, s, Suivi.FIN, x + w, y, CLAIR);
				int a = x + p(78), b = x + w - Math.max(p(118), large(s, Suivi.FIN) + p(16));
				barre(g, a, y - p(4), b - a, p(10), k, k < .25 ? ROUGE : k < .5 ? OR : VERT);
			});
		}
		void prix(String n, @Nullable String suite) {
			ligne(30, (g, x, y, w) -> {
				int l = texte(g, "Revente", Suivi.FIN, x, y, DOUX), d = x + w;
				if (suite != null) texte(g, suite, Suivi.LETTRE, x + l + p(14), y + p(1), PALE);
				droite(g, n + " pièces", Suivi.GRAS, d, y, ORCLAIR);
				objet(g, "gl_piece", d - large(n + " pièces", Suivi.GRAS) - p(20), y, 28);
			});
		}
		void icones(String quoi, String image, @Nullable String fond, int n) {
			ligne(34, (g, x, y, w) -> {
				texte(g, quoi, Suivi.BUT, x, y, DOUX);
				int t = 9 * (Polices.echelle() - 1), pas = t - (Polices.echelle() - 1);
				for (int i = 0; i < n; i++) {
					int a = x + w - t - i * pas;
					if (fond != null) g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace(fond), a, y - t / 2, t, t);
					g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace(image), a, y - t / 2, t, t);
				}
			});
		}
		void touches(String[] t, String quoi) {
			ligne(41, (g, x, y, w) -> {
				int a = x;
				for (String s : t) {
					if (s.equals("droite") || s.equals("gauche")) { marque(g, "souris", a + p(18), y, 36, DOUX); marque(g, s, a + p(18), y, 36, OR); a += p(40); }
					else if (s.equals("+") || s.equals("tenu")) { a += texte(g, s, Suivi.FIN, a, y, PALE) + p(7); }
					else {
						int h = p(30), l = Math.max(h, large(s, Suivi.FIN) + p(18)), b = p(4);
						Suivi.rect(g, a, y - h / 2, l, h + b, 0xFF0A141F);
						g.fillGradient(a, y - h / 2, a + l, y + h / 2, 0xFF3A5269, 0xFF1D2F42);
						cadre(g, a, y - h / 2, l, h + b, Suivi.trait(1), 0xFF6C8CA8);
						Suivi.rect(g, a, y + h / 2, l, Suivi.trait(1), 0xFF6C8CA8);
						centre(g, s, Suivi.FIN, a + l / 2, y, CLAIR);
						a += l + p(7);
					}
				}
				texte(g, quoi, Suivi.BUT, x + p(114), y, CLAIR);
			});
		}

		int w() { return petite ? large(nom, Suivi.GRAS) + p(32) : p(L); }
		int h() {
			if (petite) return p(42);
			int h = p(94) + p(10);
			for (Rang r : rangs) h += p(r.h);
			return h;
		}
		void dessiner(GuiGraphicsExtractor g, int x, int y) {
			int w = w(), h = h(), c = refus ? ROUGE : couleur, rvb = c & 0xFFFFFF, un = Suivi.trait(1), b = Suivi.trait(2);
			for (int i = 1; i <= 4; i++) { int o = p(3) * i; Suivi.rect(g, x - o, y - o + p(3), w + 2 * o, h + 2 * o, 0x1C000000); }
			Suivi.rect(g, x, y, w, h, 0xFB070D15);
			if (petite) { cadre(g, x, y, w, h, un, LISERE); centre(g, nom, Suivi.GRAS, x + w / 2, y + h / 2, CLAIR); return; }
			g.fillGradient(x, y, x + w, y + p(110), 0x3C000000 | rvb, rvb);
			cadre(g, x, y, w, h, un, Suivi.melange(c, 0xFF1A2836, .55));
			Suivi.rect(g, x, y, w, b, c);
			int k = p(14);
			for (int i = 0; i < 4; i++) { int cx = i % 2 == 0 ? x - un : x + w + un - k, cy = i < 2 ? y - un : y + h + un - b; Suivi.rect(g, cx, cy, k, b, OR); Suivi.rect(g, i % 2 == 0 ? x - un : x + w + un - b, i < 2 ? y - un : y + h + un - k, b, k, OR); }
			int m = p(M), kc = p(OBJET + 6), ky = y + p(13), tx = x + m + kc + p(12), my = ky + kc / 2;
			cellule(g, x + m, ky, kc, c, false);
			vrai(g, image, x + m + kc / 2, my, OBJET);
			int fin = plus > 0 ? large("+" + plus, GROS) + p(12) : 0, place = x + w - m - fin - tx;
			boolean seul = sorte.isEmpty();
			texte(g, nom, large(nom, GRAND) <= place + p(10) ? GRAND : Suivi.GRAS, tx, seul ? my : my - p(14), couleur);
			if (plus > 0) droite(g, "+" + plus, GROS, x + w - m, my - p(12), ORCLAIR);
			if (!seul) {
				int sy = my + p(17), a = tx;
				if (!rare.isEmpty()) a += texte(g, rare, Suivi.FIN, a, sy, cRare) + p(14);
				a += texte(g, sorte, Suivi.FIN, a, sy, DOUX) + p(14);
				if (voie >= 0) { embleme(g, voie, a, sy - p(11), p(22)); a += p(28); }
				if (etoile) { marque(g, "etoile", a + p(9), sy, 18, OR); a += p(24); }
				if (!autre.isEmpty()) texte(g, autre, Suivi.FIN, a, sy, cAutre);
			}
			if (!ruban.isEmpty()) {
				int l = large(ruban, Suivi.FIN) + p(24), rh = p(26), ry = y + p(94) - p(38);
				Suivi.rect(g, x + w - m - l, ry, l, rh, 0xFF17324A); cadre(g, x + w - m - l, ry, l, rh, un, BORD);
				centre(g, ruban, Suivi.FIN, x + w - m - l / 2, ry + rh / 2, CLAIR);
			}
			int z = y + p(94);
			for (Rang r : rangs) { int rh = p(r.h); r.t.faire(g, x + m, z + rh / 2, w - 2 * m); z += rh; }
		}
	}
}
