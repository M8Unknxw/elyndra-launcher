package fr.elyndra.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

/**
 * L'écran « Notes de mise à jour » (thème Royaume) : bannière, titre, version, puis les sections
 * (Ajouts, Changements, Corrections…) en cartes, avec défilement et passage d'une note à l'autre.
 *
 * Fluidité : ouverture animée, défilement amorti, survols et changements de page en fondu, tout calculé
 * sur le temps réel (indépendant des images par seconde). Coût : la mise en page (découpe des lignes)
 * n'est faite qu'au changement de note ou de taille d'écran ; les dégradés sont des textures étirées.
 */
public class PatchnoteScreen extends Screen {
	private static Identifier id(String p) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, p); }

	private static final Identifier BORD = id("patchnote/bord");
	private static final Identifier BOUTON = id("patchnote/bouton");
	private static final Identifier BOUTON_SURVOL = id("patchnote/bouton_survol");
	private static final Identifier COIN = id("patchnote/coin");
	private static final Identifier OMBRE_GAUCHE = id("textures/gui/patchnote/ombre_gauche.png");
	private static final Identifier FILET = id("textures/gui/patchnote/filet.png");
	private static final Identifier FILET_SECTION = id("textures/gui/patchnote/filet_section.png");

	private static final int OR = 0xFFF0D79A, OR_VIF = 0xFFFFF6D8, OMBRE_OR = 0xFF3A250C, LUMIERE = 0xFF9FF5E8, LILAS = 0xFFCFC4E6,
		DOUX = 0xFFB9AED3, PAROLE = 0xFFECE6F7, TRAIT = 0xFF3A2A5E, ETEINT = 0xFF6D6480;
	private static final int INTERLIGNE = 10;
	private static final long OUVERTURE_NS = 190_000_000L, PAGE_NS = 170_000_000L;

	/** genre : 0 = paragraphe, 1 = titre de section, 2 = ligne (carte). */
	private record Element(int genre, int y, int h, List<FormattedCharSequence> lignes, Component titre, int largeurTitre, int couleur) {}

	private int index;
	private boolean vuMarque, compact;
	private int x0, y0, w, h, ix, iy, iw, ih, ban, cx, cy, cw, ch, pied, bw, bh;

	// mise en page mise en cache (refaite seulement au changement de note ou de taille)
	private final List<Element> elements = new ArrayList<>();
	private int hauteurContenu;
	private Patchnotes.Note noteMise;
	private Component cLabel, cVersion, cTitre, cDate;
	private int largeurLabel, largeurVersion;

	// animation (temps réel)
	private long ouvertA = -1, pageA = -1, derniereImage = -1;
	private int sens = 1;
	private double defil, defilCible;
	private float survolFermer, survolPrec, survolSuiv;
	private boolean glisse;
	private double glisseDepuis, glisseDefil;

	public PatchnoteScreen(int index) {
		super(Component.literal("Notes de mise à jour"));
		this.index = index;
	}

	static MutableComponent t(String s, FontDescription f) {
		return Component.literal(s).withStyle(st -> st.withFont(f));
	}

	@Override
	protected void init() {
		if (ouvertA < 0) ouvertA = System.nanoTime();
		Polices.regler(); // polices à la taille d'interface : texte net
		// grand écran : fenêtre centrée et aérée ; petit (échelle automatique en 1080p, 720p) : on prend presque tout
		w = Math.min(620, width - Math.max(16, (int) (width * 0.12)));
		h = Math.min(400, height - Math.max(12, (int) (height * 0.08)));
		compact = h < 270;
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		ix = x0 + 6; iy = y0 + 6; iw = w - 12; ih = h - 12;
		ban = compact ? 54 : Math.max(66, Math.min(104, (int) (h * 0.27)));
		cx = ix + 18; cw = iw - 18 - 28;
		cy = iy + ban + 10;
		bh = 16; bw = 84;
		pied = iy + ih - bh - 7;
		ch = pied - 8 - cy;
		noteMise = null;
		Patchnotes.chargerSiBesoin();
	}

	@Override
	public boolean isPauseScreen() { return false; }

	@Override
	public void tick() {
		List<Patchnotes.Note> notes = Patchnotes.notes();
		if (!vuMarque && notes != null && !notes.isEmpty()) {
			vuMarque = true;
			Patchnotes.marquerVu(notes.get(0).id());
		}
	}

	// ------------------------------------------------------------------ mise en page

	private static int couleurSection(String s) {
		String k = s.toLowerCase(Locale.ROOT);
		if (k.contains("ajout") || k.contains("nouveau")) return 0xFF8BE06A;
		if (k.contains("correct") || k.contains("bug")) return 0xFFB98CFF;
		if (k.contains("retir") || k.contains("suppr")) return 0xFFFF8A7A;
		return OR;
	}

	private void mettreEnPage(Patchnotes.Note n) {
		elements.clear();
		int y = 0, couleur = OR;
		if (!n.intro().isEmpty()) {
			List<FormattedCharSequence> l = font.split(t(n.intro(), Polices.TEXTE), cw);
			elements.add(new Element(0, y, l.size() * INTERLIGNE, l, null, 0, DOUX));
			y += l.size() * INTERLIGNE + 6;
		}
		for (Patchnotes.Bloc b : n.blocs()) {
			switch (b.genre()) {
				case "section" -> {
					couleur = couleurSection(b.texte());
					if (y > 0) y += 6;
					MutableComponent c = t(b.texte(), Polices.SECTION);
					elements.add(new Element(1, y, 18, List.of(), c, font.width(c), couleur));
					y += 20;
				}
				case "ligne" -> {
					List<FormattedCharSequence> l = font.split(t(b.texte(), Polices.TEXTE), cw - 16);
					int eh = l.size() * INTERLIGNE + 9;
					elements.add(new Element(2, y, eh, l, null, 0, couleur));
					y += eh + 4;
				}
				default -> {
					List<FormattedCharSequence> l = font.split(t(b.texte(), Polices.TEXTE), cw);
					elements.add(new Element(0, y, l.size() * INTERLIGNE, l, null, 0, DOUX));
					y += l.size() * INTERLIGNE + 6;
				}
			}
		}
		hauteurContenu = y;
		cLabel = t("Notes de mise à jour", Polices.TEXTE);
		largeurLabel = font.width(cLabel);
		cVersion = n.version().isEmpty() ? null : t("Version " + n.version(), Polices.GRAS);
		largeurVersion = cVersion == null ? 0 : font.width(cVersion);
		MutableComponent titre = t(n.titre(), Polices.TITRE);
		cTitre = compact || font.width(titre) > iw - 70 ? t(n.titre(), Polices.SECTION) : titre;
		cDate = t(n.date() + "  ·  " + relatif(n.ts()), Polices.TEXTE);
		noteMise = n;
	}

	private void aller(int i) {
		List<Patchnotes.Note> notes = Patchnotes.notes();
		if (notes == null || i < 0 || i >= notes.size() || i == index) return;
		sens = i > index ? 1 : -1;
		index = i;
		defil = defilCible = 0;
		noteMise = null;
		pageA = System.nanoTime();
	}

	private int defilMax() { return Math.max(0, hauteurContenu - ch); }

	private static String relatif(long ts) {
		long j = Math.max(0, (System.currentTimeMillis() / 1000 - ts) / 86400);
		if (j == 0) return "aujourd'hui";
		if (j == 1) return "hier";
		if (j < 60) return "il y a " + j + " jours";
		return "il y a " + (j / 30) + " mois";
	}

	// ------------------------------------------------------------------ outils d'animation

	private static float progression(long depuis, long duree, long maintenant) {
		if (depuis < 0) return 1f;
		float p = Math.min(1f, (maintenant - depuis) / (float) duree);
		float q = 1 - p;
		return 1 - q * q * q; // fin douce
	}

	/** Même couleur, opacité multipliée par f (0 à 1). */
	private static int a(int argb, float f) {
		int al = Math.round(((argb >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, f)));
		return (al << 24) | (argb & 0xFFFFFF);
	}

	private static float approcher(float v, boolean vers1, float dt, float duree) {
		return vers1 ? Math.min(1f, v + dt / duree) : Math.max(0f, v - dt / duree);
	}

	// ------------------------------------------------------------------ dessin

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float partiel) {
		super.extractRenderState(g, mx, my, partiel);
		long maintenant = System.nanoTime();
		float dt = derniereImage < 0 ? 0f : Math.min(0.1f, (maintenant - derniereImage) / 1e9f);
		derniereImage = maintenant;

		// défilement amorti vers la cible
		double k = 1 - Math.exp(-dt / 0.055);
		defil += (defilCible - defil) * k;
		if (Math.abs(defilCible - defil) < 0.2) defil = defilCible;

		float ouv = progression(ouvertA, OUVERTURE_NS, maintenant);
		float A = ouv;
		g.pose().pushMatrix();
		float s = 0.965f + 0.035f * ouv;
		g.pose().translate(x0 + w / 2f, y0 + h / 2f + (1 - ouv) * 10f);
		g.pose().scale(s, s);
		g.pose().translate(-(x0 + w / 2f), -(y0 + h / 2f));

		// ombre portée, puis le fond
		for (int i = 1; i <= 5; i++) g.fill(x0 + i + 1, y0 + i + 3, x0 + w + i + 1, y0 + h + i + 3, a(0x1E000000, A));
		g.fillGradient(ix, iy, ix + iw, iy + ih, a(0xFF1C1335, A), a(0xFF0F0A1E, A));

		List<Patchnotes.Note> notes = Patchnotes.notes();
		if (notes == null || notes.isEmpty()) {
			String m = notes != null ? "Aucune note de mise à jour pour l'instant."
				: Patchnotes.erreur() != null ? Patchnotes.erreur() : "Chargement des notes de mise à jour…";
			g.centeredText(font, t(m, Polices.TEXTE), x0 + w / 2, y0 + h / 2 - 4, a(LILAS, A));
			cadre(g, mx, my, A, dt);
			g.pose().popMatrix();
			return;
		}
		index = Math.max(0, Math.min(index, notes.size() - 1));
		Patchnotes.Note n = notes.get(index);
		if (noteMise != n) mettreEnPage(n);
		defilCible = Math.max(0, Math.min(defilCible, defilMax()));

		float page = progression(pageA, PAGE_NS, maintenant);
		banniere(g, n, A, page);
		contenu(g, A * page, (1 - page) * 12f * sens);
		piedDePage(g, notes.size(), mx, my, A, dt);
		cadre(g, mx, my, A, dt);
		g.pose().popMatrix();
	}

	private void cadre(GuiGraphicsExtractor g, int mx, int my, float A, float dt) {
		int blanc = a(0xFFFFFFFF, A);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, BORD, x0, y0, w, h, blanc);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 - 2, y0 - 2, 9, 9, blanc);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 + w - 7, y0 - 2, 9, 9, blanc);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 - 2, y0 + h - 7, 9, 9, blanc);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 + w - 7, y0 + h - 7, 9, 9, blanc);
		// fermer
		int fx = ix + iw - 22, fy = iy + 7;
		survolFermer = approcher(survolFermer, dans(mx, my, fx, fy, 16, 16), dt, 0.12f);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, BOUTON, fx, fy, 16, 16, blanc);
		if (survolFermer > 0) g.blitSprite(RenderPipelines.GUI_TEXTURED, BOUTON_SURVOL, fx, fy, 16, 16, a(0xFFFFFFFF, A * survolFermer));
		MutableComponent x = t("×", Polices.CROIX);
		g.text(font, x, fx + (16 - font.width(x)) / 2, fy + 3, a(survolFermer > 0.5f ? OR_VIF : OR, A), false);
	}

	/** Depuis la note 1.9, l'illustration du launcher (demande de Brandon) ; les plus anciennes gardent leur paysage. */
	private static boolean depuis19(String v) {
		String[] p = v.split("\\.");
		try { return p.length > 1 && (Integer.parseInt(p[0]) > 1 || Integer.parseInt(p[0]) == 1 && Integer.parseInt(p[1]) >= 9); }
		catch (NumberFormatException e) { return false; }
	}

	private void banniere(GuiGraphicsExtractor g, Patchnotes.Note n, float A, float page) {
		Identifier tex = id("textures/gui/patchnote/banniere_" + (depuis19(n.version()) ? "launcher" : Math.floorMod(n.id(), 5)) + ".png");
		float rapport = 1024f / 320f, cible = (float) iw / ban;
		int rw, rh;
		float u, v;
		if (cible > rapport) { rw = 1024; rh = Math.round(1024 / cible); u = 0; v = (320 - rh) * 0.45f; }
		else { rh = 320; rw = Math.round(320 * cible); v = 0; u = (1024 - rw) / 2f; }
		g.blit(RenderPipelines.GUI_TEXTURED, tex, ix, iy, u, v, iw, ban, rw, rh, 1024, 320, a(0xFFFFFFFF, A * (0.35f + 0.65f * page)));

		// assombrir à gauche (sous le texte), en haut et vers le bas : textures étirées, pas de boucle
		int blanc = a(0xFFFFFFFF, A);
		g.blit(RenderPipelines.GUI_TEXTURED, OMBRE_GAUCHE, ix, iy, 0, 0, (int) (iw * 0.8f), ban, 256, 1, 256, 1, blanc);
		g.fillGradient(ix, iy, ix + iw, iy + 18, a(0x80000000, A), 0x00000000);
		g.fillGradient(ix, iy + ban - 30, ix + iw, iy + ban, 0x001C1335, a(0xF01C1335, A));
		g.blit(RenderPipelines.GUI_TEXTURED, FILET, ix, iy + ban, 0, 0, iw, 1, 256, 1, 256, 1, blanc);
		g.fill(ix, iy + ban + 1, ix + iw, iy + ban + 2, a(0x990B0716, A));

		float T = A * page;
		int tx = ix + 18 + Math.round((1 - page) * 8f * sens), ty = compact ? iy + 8 : iy + Math.max(9, (ban - 58) / 2 + 2);
		int yTitre = compact ? 13 : 14, yDate = compact ? 32 : 42;
		g.text(font, cLabel, tx, ty, a(LUMIERE, T), false);
		if (cVersion != null) {
			int vx = tx + largeurLabel + 8, vw = largeurVersion + 10;
			g.fill(vx, ty - 2, vx + vw, ty + 10, a(0xCC0B0716, T));
			g.fill(vx, ty - 2, vx + vw, ty - 1, a(0xFFB08A45, T));
			g.fill(vx, ty + 9, vx + vw, ty + 10, a(0xFF5E3C12, T));
			g.text(font, cVersion, vx + 5, ty, a(OR, T), false);
		}
		g.text(font, cTitre, tx + 1, ty + yTitre + 1, a(OMBRE_OR, T), false);
		g.text(font, cTitre, tx, ty + yTitre, a(OR, T), false);
		g.text(font, cDate, tx, ty + yDate, a(LILAS, T), false);
	}

	private void contenu(GuiGraphicsExtractor g, float A, float decalage) {
		g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
		int base = cy - (int) Math.round(defil);
		int dx = Math.round(decalage);
		for (Element e : elements) {
			int y = base + e.y();
			if (y + e.h() < cy || y > cy + ch) continue;
			int x = cx + dx;
			switch (e.genre()) {
				case 1 -> {
					g.text(font, e.titre(), x + 1, y + 4, a(OMBRE_OR, A), false);
					g.text(font, e.titre(), x, y + 3, a(OR, A), false);
					int debut = x + e.largeurTitre() + 10;
					g.blit(RenderPipelines.GUI_TEXTURED, FILET_SECTION, debut, y + 10, 0, 0, Math.max(0, cx + cw - debut), 1, 128, 1, 128, 1, a(0xFFFFFFFF, A));
				}
				case 2 -> {
					g.fill(x, y, x + cw, y + e.h(), a(0x14FFFFFF, A));
					g.fill(x, y, x + cw, y + 1, a(0x18FFFFFF, A));
					g.fill(x, y + e.h() - 1, x + cw, y + e.h(), a(0x66000000, A));
					g.fill(x, y + 2, x + 2, y + e.h() - 2, a(e.couleur(), A));
					g.fill(x + 2, y + 2, x + 4, y + e.h() - 2, a((e.couleur() & 0xFFFFFF) | 0x33000000, A));
					int ly = y + 5;
					for (FormattedCharSequence l : e.lignes()) { g.text(font, l, x + 10, ly, a(PAROLE, A), false); ly += INTERLIGNE; }
				}
				default -> {
					int ly = y;
					for (FormattedCharSequence l : e.lignes()) { g.text(font, l, x, ly, a(e.couleur(), A), false); ly += INTERLIGNE; }
				}
			}
		}
		g.disableScissor();

		int max = defilMax();
		if (max > 0) {
			int sx = barreX();
			g.fill(sx - 1, cy - 1, sx + 5, cy + ch + 1, a(TRAIT, A));
			g.fill(sx, cy, sx + 4, cy + ch, a(0xFF07040E, A));
			int th = poignee(), ty = cy + (int) ((ch - th) * (defil / max));
			g.fillGradient(sx, ty, sx + 4, ty + th, a(glisse ? OR_VIF : 0xFFF7E2A6, A), a(0xFFB08A45, A));
		}
	}

	private int barreX() { return ix + iw - 16; }
	private int poignee() { return Math.max(16, hauteurContenu <= 0 ? ch : ch * ch / hauteurContenu); }

	private void piedDePage(GuiGraphicsExtractor g, int total, int mx, int my, float A, float dt) {
		g.fillGradient(ix, pied - 12, ix + iw, pied - 6, 0x000F0A1E, a(0x660F0A1E, A));
		boolean prec = index > 0, suiv = index < total - 1;
		survolPrec = approcher(survolPrec, prec && dans(mx, my, cx, pied, bw, bh), dt, 0.12f);
		survolSuiv = approcher(survolSuiv, suiv && dans(mx, my, cx + cw - bw, pied, bw, bh), dt, 0.12f);
		bouton(g, cx, pied, "‹ Plus récente", prec, survolPrec, A);
		bouton(g, cx + cw - bw, pied, "Plus ancienne ›", suiv, survolSuiv, A);
		int n = Math.min(total, 12), yy = pied + bh / 2;
		for (int i = 0; i < n; i++) {
			int dx = pointX(i, n);
			int c = a(i == index ? OR : (dans(mx, my, dx - 4, yy - 4, 9, 9) ? 0xFF6D55A8 : TRAIT), A);
			g.fill(dx, yy - 2, dx + 1, yy - 1, c);
			g.fill(dx - 1, yy - 1, dx + 2, yy, c);
			g.fill(dx - 2, yy, dx + 3, yy + 1, c);
			g.fill(dx - 1, yy + 1, dx + 2, yy + 2, c);
			g.fill(dx, yy + 2, dx + 1, yy + 3, c);
		}
	}

	private int pointX(int i, int n) { return cx + cw / 2 + Math.round((i - (n - 1) / 2f) * 12); }

	private void bouton(GuiGraphicsExtractor g, int x, int y, String texte, boolean actif, float survol, float A) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, BOUTON, x, y, bw, bh, a(0xFFFFFFFF, A * (actif ? 1f : 0.5f)));
		if (survol > 0) g.blitSprite(RenderPipelines.GUI_TEXTURED, BOUTON_SURVOL, x, y, bw, bh, a(0xFFFFFFFF, A * survol));
		MutableComponent c = t(texte, Polices.GRAS);
		g.text(font, c, x + (bw - font.width(c)) / 2, y + 4, a(actif ? (survol > 0.5f ? OR_VIF : OR) : ETEINT, A), false);
	}

	private static boolean dans(double x, double y, int bx, int by, int bwid, int bhaut) {
		return x >= bx && x < bx + bwid && y >= by && y < by + bhaut;
	}

	// ------------------------------------------------------------------ souris et clavier

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean double_) {
		if (e.button() == 0) {
			double x = e.x(), y = e.y();
			if (dans(x, y, ix + iw - 22, iy + 7, 16, 16)) { onClose(); return true; }
			List<Patchnotes.Note> notes = Patchnotes.notes();
			if (notes != null && !notes.isEmpty()) {
				if (dans(x, y, cx, pied, bw, bh)) { aller(index - 1); return true; }
				if (dans(x, y, cx + cw - bw, pied, bw, bh)) { aller(index + 1); return true; }
				int n = Math.min(notes.size(), 12);
				for (int i = 0; i < n; i++) if (dans(x, y, pointX(i, n) - 4, pied + bh / 2 - 4, 9, 9)) { aller(i); return true; }
				int max = defilMax();
				if (max > 0 && dans(x, y, barreX() - 3, cy, 10, ch)) {
					int th = poignee(), ty = cy + (int) ((ch - th) * (defil / max));
					if (y < ty || y >= ty + th) defilCible = defil = Math.max(0, Math.min(max, (y - cy - th / 2.0) / (ch - th) * max));
					glisse = true;
					glisseDepuis = y;
					glisseDefil = defilCible;
					return true;
				}
			}
		}
		return super.mouseClicked(e, double_);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent e, double dx, double dy) {
		if (glisse) {
			int max = defilMax(), th = poignee();
			if (max > 0 && ch > th) defilCible = defil = Math.max(0, Math.min(max, glisseDefil + (e.y() - glisseDepuis) * max / (ch - th)));
			return true;
		}
		return super.mouseDragged(e, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent e) {
		if (glisse) { glisse = false; return true; }
		return super.mouseReleased(e);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		defilCible = Math.max(0, Math.min(defilCible - dy * 24, defilMax()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		switch (e.key()) {
			case GLFW.GLFW_KEY_LEFT -> { aller(index - 1); return true; }
			case GLFW.GLFW_KEY_RIGHT -> { aller(index + 1); return true; }
			case GLFW.GLFW_KEY_DOWN -> { defilCible = Math.min(defilCible + 24, defilMax()); return true; }
			case GLFW.GLFW_KEY_UP -> { defilCible = Math.max(defilCible - 24, 0); return true; }
			case GLFW.GLFW_KEY_PAGE_DOWN -> { defilCible = Math.min(defilCible + ch - 20, defilMax()); return true; }
			case GLFW.GLFW_KEY_PAGE_UP -> { defilCible = Math.max(defilCible - ch + 20, 0); return true; }
			default -> { return super.keyPressed(e); }
		}
	}
}
