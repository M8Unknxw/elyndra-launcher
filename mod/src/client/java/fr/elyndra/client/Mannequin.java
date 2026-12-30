package fr.elyndra.client;

import static fr.elyndra.client.Tera.p;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Un personnage debout dans un cadre, avec la peau qu'on lui donne, sans armure. Il regarde la souris ; on le tourne en le tirant, un simple clic le retourne. */
final class Mannequin {
	private Peaux.@Nullable Double corps;
	private double tour, vu, prise, course;
	private boolean tire;
	private long avant;

	void saisir(double x) { tire = true; prise = x; course = 0; }
	void lacher() { if (tire && course < 4) tour += 180; tire = false; }
	void deFace() { tour = Math.round(vu / 360) * 360; }
	double tour() { return tour; }

	/** peau nulle : une ombre, en attendant. taille : la hauteur d'un bloc, en mesures du croquis. sx, sy : la souris. */
	void dessiner(GuiGraphicsExtractor g, @Nullable PlayerSkin peau, boolean fins, int x0, int y0, int w, int h, double taille, double sx, double sy) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null) return;
		if (corps == null || corps.level() != mc.level) corps = new Peaux.Double(mc.level, new java.util.UUID(0x4000L, 0x8000000000000001L), "Elin", "");
		if (!(mc.getEntityRenderDispatcher().getRenderer(corps).createRenderState(corps, 1) instanceof AvatarRenderState s)) return;
		if (tire) { double n = sx - prise; prise = sx; course += Math.abs(n); tour -= n * 540 / Math.max(1, p(420)); vu = tour; }
		long ici = Echange.maintenant();
		vu += (tour - vu) * (avant == 0 || ici - avant > 1000 ? 1 : 1 - Math.exp(-(ici - avant) / 90.0));
		avant = ici;
		s.shadowPieces.clear();
		s.outlineColor = 0;
		s.nameTag = null;
		s.skin = peau != null ? peau : Peaux.ombre(fins);
		s.ageInTicks = ici % 1_000_000 / 50F;                                       // il respire
		double t = Math.min(p(taille), (h - p(20)) / 2.05);
		float e = Polices.echelle();
		double cx = x0 + w / 2.0, cy = y0 + h / 2.0;
		float yaw = sx < -1e5 ? -.54F : (float) Math.atan(Math.clamp((cx - sx) / e, -40, 40) / 40), pitch = sx < -1e5 ? .15F : (float) Math.atan(Math.clamp((cy - sy) / e, -14, 16) / 40);
		Quaternionf tourne = new Quaternionf().rotateZ((float) Math.PI), penche = new Quaternionf().rotateX(pitch * 20 * (float) (Math.PI / 180));
		tourne.mul(penche);
		s.bodyRot = 180 + yaw * 20 + (float) vu;
		s.yRot = yaw * 20;
		s.xRot = -pitch * 20;
		g.pose().pushMatrix();
		g.pose().scale(e);
		g.entity(s, (float) (t / e), new Vector3f(0, .97F, 0), tourne, penche, Math.round(x0 / e), Math.round(y0 / e), Math.round((x0 + w) / e), Math.round((y0 + h) / e));
		g.pose().popMatrix();
		g.nextStratum();
	}
}
