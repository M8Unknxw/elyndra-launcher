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
 * Tout est dessiné ici : cadre doré en relief (sprite en neuf parties), dégradés, textes en Marcellus et Alegreya Sans.
 */
public class PatchnoteScreen extends Screen {
	private static Identifier id(String p) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, p); }

	private static final Identifier BORD = id("patchnote/bord");
	private static final Identifier BOUTON = id("patchnote/bouton");
	private static final Identifier BOUTON_SURVOL = id("patchnote/bouton_survol");
	private static final Identifier COIN = id("patchnote/coin");
	static final FontDescription TITRE = new FontDescription.Resource(id("titre"));
	static final FontDescription SECTION = new FontDescription.Resource(id("section"));
	static final FontDescription TEXTE = new FontDescription.Resource(id("texte"));
	static final FontDescription GRAS = new FontDescription.Resource(id("gras"));
	static final FontDescription PETIT = new FontDescription.Resource(id("petit"));

	private static final int OR = 0xFFF0D79A, OMBRE_OR = 0xFF3A250C, LUMIERE = 0xFF9FF5E8, LILAS = 0xFFCFC4E6, DOUX = 0xFFB9AED3,
		PAROLE = 0xFFECE6F7, ENCRE = 0xFF0B0716, TRAIT = 0xFF3A2A5E, ETEINT = 0xFF6D6480;
	private static final int INTERLIGNE = 10;

	/** genre : 0 = paragraphe, 1 = titre de section, 2 = ligne (carte). */
	private record Element(int genre, int y, int h, List<FormattedCharSequence> lignes, Component titre, int couleur) {}

	private int index;
	private double defil;
	private boolean vuMarque;
	private int x0, y0, w, h, ix, iy, iw, ih, ban, cx, cy, cw, ch, pied, bw, bh;
	private final List<Element> elements = new ArrayList<>();
	private int hauteurContenu;
	private Patchnotes.Note noteMise;

	public PatchnoteScreen(int index) {
		super(Component.literal("Notes de mise à jour"));
		this.index = index;
	}

	static MutableComponent t(String s, FontDescription f) {
		return Component.literal(s).withStyle(st -> st.withFont(f));
	}

	@Override
	protected void init() {
		w = Math.min(Math.max(300, (int) (width * 0.76)), Math.min(620, width - 16));
		h = Math.min(Math.max(200, (int) (height * 0.86)), Math.min(400, height - 16));
		x0 = (width - w) / 2;
		y0 = (height - h) / 2;
		ix = x0 + 6; iy = y0 + 6; iw = w - 12; ih = h - 12;
		ban = Math.max(66, Math.min(104, (int) (h * 0.28)));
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
			List<FormattedCharSequence> l = font.split(t(n.intro(), TEXTE), cw);
			elements.add(new Element(0, y, l.size() * INTERLIGNE, l, null, DOUX));
			y += l.size() * INTERLIGNE + 6;
		}
		for (Patchnotes.Bloc b : n.blocs()) {
			switch (b.genre()) {
				case "section" -> {
					couleur = couleurSection(b.texte());
					if (y > 0) y += 6;
					elements.add(new Element(1, y, 18, List.of(), t(b.texte(), SECTION), couleur));
					y += 20;
				}
				case "ligne" -> {
					List<FormattedCharSequence> l = font.split(t(b.texte(), TEXTE), cw - 16);
					int eh = l.size() * INTERLIGNE + 9;
					elements.add(new Element(2, y, eh, l, null, couleur));
					y += eh + 4;
				}
				default -> {
					List<FormattedCharSequence> l = font.split(t(b.texte(), TEXTE), cw);
					elements.add(new Element(0, y, l.size() * INTERLIGNE, l, null, DOUX));
					y += l.size() * INTERLIGNE + 6;
				}
			}
		}
		hauteurContenu = y;
		noteMise = n;
	}

	private void aller(int i) {
		List<Patchnotes.Note> notes = Patchnotes.notes();
		if (notes == null || i < 0 || i >= notes.size() || i == index) return;
		index = i;
		defil = 0;
		noteMise = null;
	}

	private int defilMax() { return Math.max(0, hauteurContenu - ch); }

	// ------------------------------------------------------------------ dessin

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
		super.extractRenderState(g, mx, my, dt);
		// ombre portée, puis le fond
		for (int i = 1; i <= 5; i++) g.fill(x0 + i + 1, y0 + i + 3, x0 + w + i + 1, y0 + h + i + 3, 0x1E000000);
		g.fillGradient(ix, iy, ix + iw, iy + ih, 0xFF1C1335, 0xFF0F0A1E);

		List<Patchnotes.Note> notes = Patchnotes.notes();
		if (notes == null || notes.isEmpty()) {
			String m = notes != null ? "Aucune note de mise à jour pour l'instant."
				: Patchnotes.erreur() != null ? Patchnotes.erreur() : "Chargement des notes de mise à jour…";
			g.centeredText(font, t(m, TEXTE), x0 + w / 2, y0 + h / 2 - 4, LILAS);
			cadre(g, mx, my);
			return;
		}
		index = Math.max(0, Math.min(index, notes.size() - 1));
		Patchnotes.Note n = notes.get(index);
		if (noteMise != n) mettreEnPage(n);

		banniere(g, n);
		contenu(g);
		piedDePage(g, notes.size(), mx, my);
		cadre(g, mx, my);
	}

	private void cadre(GuiGraphicsExtractor g, int mx, int my) {
		g.blitSprite(RenderPipelines.GUI_TEXTURED, BORD, x0, y0, w, h);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 - 2, y0 - 2, 9, 9);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 + w - 7, y0 - 2, 9, 9);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 - 2, y0 + h - 7, 9, 9);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, COIN, x0 + w - 7, y0 + h - 7, 9, 9);
		// fermer
		int fx = ix + iw - 22, fy = iy + 7;
		boolean survol = dans(mx, my, fx, fy, 16, 16);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, survol ? BOUTON_SURVOL : BOUTON, fx, fy, 16, 16);
		MutableComponent x = t("×", GRAS);
		g.text(font, x, fx + (16 - font.width(x)) / 2, fy + 4, survol ? 0xFFFFF6D8 : OR, false);
	}

	private void banniere(GuiGraphicsExtractor g, Patchnotes.Note n) {
		Identifier tex = id("textures/gui/patchnote/banniere_" + Math.floorMod(n.id(), 5) + ".png");
		float rapport = 512f / 160f, cible = (float) iw / ban;
		int rw, rh;
		float u, v;
		if (cible > rapport) { rw = 512; rh = Math.round(512 / cible); u = 0; v = (160 - rh) * 0.45f; }
		else { rh = 160; rw = Math.round(160 * cible); v = 0; u = (512 - rw) / 2f; }
		g.blit(RenderPipelines.GUI_TEXTURED, tex, ix, iy, u, v, iw, ban, rw, rh, 512, 160);

		// assombrir à gauche (sous le texte), en haut et vers le bas
		int lim = (int) (iw * 0.8f);
		for (int c = 0; c < lim; c += 2) {
			int a = (int) (238 * (1 - c / (float) lim));
			g.fill(ix + c, iy, ix + c + 2, iy + ban, (a << 24) | 0x0F0A1E);
		}
		g.fillGradient(ix, iy, ix + iw, iy + 18, 0x80000000, 0x00000000);
		g.fillGradient(ix, iy + ban - 30, ix + iw, iy + ban, 0x001C1335, 0xF01C1335);
		// filet doré, plus vif au milieu
		for (int c = 0; c < iw; c += 2) {
			float k = 1 - Math.abs(c - iw / 2f) / (iw / 2f);
			int a = (int) (40 + 215 * Math.min(1f, k * 1.6f));
			g.fill(ix + c, iy + ban, ix + c + 2, iy + ban + 1, (a << 24) | 0xE4B45A);
		}
		g.fill(ix, iy + ban + 1, ix + iw, iy + ban + 2, 0x990B0716);

		int tx = ix + 18, ty = iy + Math.max(9, (ban - 58) / 2 + 2);
		g.text(font, t("Notes de mise à jour", PETIT), tx, ty, LUMIERE, false);
		if (!n.version().isEmpty()) {
			MutableComponent ver = t("Version " + n.version(), GRAS);
			int vx = tx + font.width(t("Notes de mise à jour", PETIT)) + 10, vw = font.width(ver) + 10;
			g.fill(vx, ty - 2, vx + vw, ty + 10, 0xCC0B0716);
			g.fill(vx, ty - 2, vx + vw, ty - 1, 0xFFB08A45);
			g.fill(vx, ty + 9, vx + vw, ty + 10, 0xFF5E3C12);
			g.text(font, ver, vx + 5, ty, OR, false);
		}
		MutableComponent titre = t(n.titre(), TITRE);
		if (font.width(titre) > iw - 70) titre = t(n.titre(), SECTION);
		g.text(font, titre, tx + 1, ty + 14, OMBRE_OR, false);
		g.text(font, titre, tx, ty + 13, OR, false);
		g.text(font, t(n.date() + "  ·  " + relatif(n.ts()), TEXTE), tx, ty + 41, LILAS, false);
	}

	private static String relatif(long ts) {
		long j = Math.max(0, (System.currentTimeMillis() / 1000 - ts) / 86400);
		if (j == 0) return "aujourd'hui";
		if (j == 1) return "hier";
		if (j < 60) return "il y a " + j + " jours";
		return "il y a " + (j / 30) + " mois";
	}

	private void contenu(GuiGraphicsExtractor g) {
		defil = Math.max(0, Math.min(defil, defilMax()));
		g.enableScissor(cx - 2, cy, cx + cw + 2, cy + ch);
		int base = cy - (int) defil;
		for (Element e : elements) {
			int y = base + e.y();
			if (y + e.h() < cy || y > cy + ch) continue;
			switch (e.genre()) {
				case 1 -> {
					g.text(font, e.titre(), cx + 1, y + 4, OMBRE_OR, false);
					g.text(font, e.titre(), cx, y + 3, OR, false);
					int dx = cx + font.width(e.titre()) + 10, fin = cx + cw;
					for (int c = dx; c < fin; c += 2) {
						int a = (int) (150 * (1 - (c - dx) / (float) Math.max(1, fin - dx)));
						g.fill(c, y + 10, c + 2, y + 11, (a << 24) | 0xB08A45);
					}
				}
				case 2 -> {
					g.fill(cx, y, cx + cw, y + e.h(), 0x14FFFFFF);
					g.fill(cx, y, cx + cw, y + 1, 0x18FFFFFF);
					g.fill(cx, y + e.h() - 1, cx + cw, y + e.h(), 0x66000000);
					g.fill(cx, y + 2, cx + 2, y + e.h() - 2, e.couleur());
					g.fill(cx + 2, y + 2, cx + 4, y + e.h() - 2, (e.couleur() & 0xFFFFFF) | 0x33000000);
					int ly = y + 5;
					for (FormattedCharSequence l : e.lignes()) { g.text(font, l, cx + 10, ly, PAROLE, false); ly += INTERLIGNE; }
				}
				default -> {
					int ly = y;
					for (FormattedCharSequence l : e.lignes()) { g.text(font, l, cx, ly, e.couleur(), false); ly += INTERLIGNE; }
				}
			}
		}
		g.disableScissor();

		int max = defilMax();
		if (max > 0) {
			int sx = ix + iw - 16;
			g.fill(sx - 1, cy - 1, sx + 5, cy + ch + 1, TRAIT);
			g.fill(sx, cy, sx + 4, cy + ch, 0xFF07040E);
			int th = Math.max(16, ch * ch / hauteurContenu);
			int ty = cy + (int) ((ch - th) * (defil / max));
			g.fillGradient(sx, ty, sx + 4, ty + th, 0xFFF7E2A6, 0xFFB08A45);
		}
	}

	private void piedDePage(GuiGraphicsExtractor g, int total, int mx, int my) {
		g.fillGradient(ix, pied - 12, ix + iw, pied - 6, 0x000F0A1E, 0x660F0A1E);
		bouton(g, cx, pied, "‹ Plus récente", index > 0, mx, my);
		bouton(g, cx + cw - bw, pied, "Plus ancienne ›", index < total - 1, mx, my);
		int n = Math.min(total, 12), milieu = cx + cw / 2, yy = pied + bh / 2;
		for (int i = 0; i < n; i++) {
			int dx = milieu + Math.round((i - (n - 1) / 2f) * 12);
			int c = i == index ? OR : TRAIT;
			g.fill(dx, yy - 2, dx + 1, yy - 1, c);
			g.fill(dx - 1, yy - 1, dx + 2, yy, c);
			g.fill(dx - 2, yy, dx + 3, yy + 1, c);
			g.fill(dx - 1, yy + 1, dx + 2, yy + 2, c);
			g.fill(dx, yy + 2, dx + 1, yy + 3, c);
		}
	}

	private void bouton(GuiGraphicsExtractor g, int x, int y, String texte, boolean actif, int mx, int my) {
		boolean survol = actif && dans(mx, my, x, y, bw, bh);
		g.blitSprite(RenderPipelines.GUI_TEXTURED, survol ? BOUTON_SURVOL : BOUTON, x, y, bw, bh, actif ? 0xFFFFFFFF : 0x80FFFFFF);
		MutableComponent c = t(texte, GRAS);
		g.text(font, c, x + (bw - font.width(c)) / 2, y + 4, actif ? (survol ? 0xFFFFF6D8 : OR) : ETEINT, false);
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
			}
		}
		return super.mouseClicked(e, double_);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double dx, double dy) {
		defil = Math.max(0, Math.min(defil - dy * 18, defilMax()));
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent e) {
		switch (e.key()) {
			case GLFW.GLFW_KEY_LEFT -> { aller(index - 1); return true; }
			case GLFW.GLFW_KEY_RIGHT -> { aller(index + 1); return true; }
			case GLFW.GLFW_KEY_DOWN -> { defil = Math.min(defil + 18, defilMax()); return true; }
			case GLFW.GLFW_KEY_UP -> { defil = Math.max(defil - 18, 0); return true; }
			default -> { return super.keyPressed(e); }
		}
	}
}
