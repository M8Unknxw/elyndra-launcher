package fr.elyndra.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Le socle des fenêtres façon TERA : un dessin en pixels de l'écran, des zones à cliquer posées pendant qu'on dessine, une entrée en douceur, un plan penché si besoin. */
abstract class FenetreTera extends Screen {
	private record Zone(String nom, int x, int y, int w, int h, Runnable gauche, @Nullable Runnable droit) {}
	private final List<Zone> zones = new ArrayList<>();
	/** La souris, en pixels du panneau (à plat, même s'il est penché). */
	protected double mx = -1e6, my = -1e6;
	private double sx, sy;
	private long debut;
	protected Relief.@Nullable Plan plan;

	FenetreTera(Component titre) { super(titre); }
	@Override public boolean isPauseScreen() { return false; }
	@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) {}

	/** De 0 à 1 pendant l'ouverture. */
	protected double entree() { return debut == 0 ? 0 : 1 - Math.pow(1 - Math.clamp((Echange.maintenant() - debut) / 180.0, 0, 1), 3); }

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float d) {
		if (debut == 0) debut = Echange.maintenant();
		Suivi.regler();
		Relief.image();
		sx = minecraft.mouseHandler.getScaledXPos(minecraft.getWindow());
		sy = minecraft.mouseHandler.getScaledYPos(minecraft.getWindow());
		viser(sx, sy);
		zones.clear();
		int e = Polices.echelle();
		double avant = Voile.mettre(Voile.part() * Math.max(.02, entree()));
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		try { peindre(g, g.guiWidth() * e, g.guiHeight() * e); } finally { g.pose().popMatrix(); Voile.mettre(avant); }
	}
	void peindre(GuiGraphicsExtractor g, int le, int he) { dessin(g, le, he); }
	abstract void dessin(GuiGraphicsExtractor g, int le, int he);

	private void viser(double x, double y) {
		double a = x, b = y;
		if (plan != null) { double[] q = plan.inverse(x, y); a = q[0]; b = q[1]; }
		mx = a * Polices.echelle(); my = b * Polices.echelle();
	}
	protected boolean dessus(int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }
	protected boolean zone(String nom, int x, int y, int w, int h, Runnable gauche) { return zone(nom, x, y, w, h, gauche, null); }
	/** Rend vrai si la souris est dessus. */
	protected boolean zone(String nom, int x, int y, int w, int h, Runnable gauche, @Nullable Runnable droit) { zones.add(new Zone(nom, x, y, w, h, gauche, droit)); return dessus(x, y, w, h); }

	/** Pour les essais : le milieu d'une zone, là où elle est vraiment à l'écran (points d'interface). Nul : elle n'y est pas. */
	double @Nullable [] milieu(String nom) {
		double e = Polices.echelle();
		for (Zone z : zones) if (z.nom.equals(nom)) { double x = (z.x + z.w / 2.0) / e, y = (z.y + z.h / 2.0) / e; return plan == null ? new double[] { x, y } : new double[] { plan.px(x), plan.py(x, y) }; }
		return null;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent ev, boolean deux) {
		viser(ev.x(), ev.y());
		for (int i = zones.size() - 1; i >= 0; i--) {
			Zone z = zones.get(i);
			if (!dessus(z.x, z.y, z.w, z.h)) continue;
			if (ev.button() == 0) z.gauche.run(); else if (ev.button() == 1 && z.droit != null) z.droit.run();
			return true;
		}
		return ailleurs();
	}
	/** Un clic sur rien. */
	boolean ailleurs() { return true; }
	/** Un clic de molette sur cette zone, si elle existe. */
	protected @Nullable String sous() { for (int i = zones.size() - 1; i >= 0; i--) { Zone z = zones.get(i); if (dessus(z.x, z.y, z.w, z.h)) return z.nom; } return null; }
	protected int souris(boolean vertical) { return (int) Math.round(vertical ? sy : sx); }
}
