package fr.elyndra.client;

import static fr.elyndra.client.SortsDessin.sq;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Ce que partagent les sorts des quatre Voies : un effet posé quelque part (ou sur quelqu'un), un projectile, un lien de lumière. Chaque Voie a son fichier : SortsFeu, SortsLumiere,
 * SortsOmbre, SortsNature ; le clic gauche et la prise en main sont dans SortsCoups. Le serveur dit quoi, où, de quelle taille et combien de temps (ElyndraCore, SortsMod) ; ici, on dessine.
 */
final class SortsPoses {
	private SortsPoses() {}
	static final int MUR = 0, PLUIE = 1, ELAN = 2, SOUFFLE = 3, PHENIX = 4, SOIN = 5, BOUCLIER = 6, NOVA = 7, APPEL = 8, RESURRECTION = 9, SANCTUAIRE = 10, MARQUE = 11, OS = 12, SEVE = 13, ETREINTE = 14, EVEIL = 15, RACINES = 16, PRISE = 17, NOMBRE = 18;
	static final int LIEN_SOIN = 0, LIEN_FRAPPE = 1, LIEN_VIE = 2, TOUCHER = 0, MALEDICTION = 1, AME = 2, EPINE = 3, COUP = 4, STYLES = 7;   // COUP, COUP + 1, COUP + 2 : le clic gauche

	/** Un effet posé. n : son numéro ; (x, y, z) : où il est, au ras du sol, à jour s'il suit quelqu'un ; r : sa taille en blocs ; plus : une mesure propre à l'effet ; sx, sz : vers où ; duree : en secondes. */
	abstract static class Pose extends Sorts.Effet {
		int n, el, palier, id; double x, y, z, sx, sz, r, plus, duree, finA = -1; @Nullable Entity qui; boolean perdu;
		final void regler(int n, int el, int palier, double[] p, int id, double[] sens, double r, double plus, double duree) { this.n = n; this.el = el; this.palier = palier; this.id = id; x = p[0]; y = p[1]; z = p[2]; sx = sens[0]; sz = sens[2]; this.r = r; this.plus = plus; this.duree = duree; }
		/** Le serveur l'arrête avant l'heure. */
		void finir() { if (finA < 0) finA = Sorts.temps() - t0; }
		/** Combien de temps il met à disparaître une fois sa durée passée. */
		double retrait() { return .6; }
		@Override
		final void image(ClientLevel m, double t, double dt, float part) {
			if (id >= 0) { Entity e = m.getEntity(id); if (e != null) { qui = e; perdu = false; Vec3 p = e.getPosition(part); x = p.x; y = p.y; z = p.z; } else perdu = true; }
			double fin = finA >= 0 ? Math.min(finA, duree) : duree, q = t - fin;
			if (q > retrait() || t > duree + retrait() + 2) { fini = true; return; }
			dessiner(m, t, dt, part, q <= 0 ? 1 : 1 - q / retrait());
		}
		/** vie : 1 tant qu'il dure, puis elle descend à 0 pendant le retrait. */
		abstract void dessiner(ClientLevel m, double t, double dt, float part, double vie);
		/** Celui qu'il suit, c'est moi, à la première personne : ne rien mettre devant les yeux. */
		final boolean moi() { return qui != null && qui == Minecraft.getInstance().getCameraEntity() && Minecraft.getInstance().options.getCameraType().isFirstPerson(); }
	}

	/** Un projectile en ligne droite. s : le chemin parcouru, en blocs. */
	abstract static class Projectile extends Sorts.Effet {
		int n, el, palier; double[] o, d, ax; double vitesse, portee, taille;
		final Projectile regler(int n, int el, int palier, double[] o, double[] d, double vitesse, double portee, double taille) { this.n = n; this.el = el; this.palier = palier; this.o = o; this.d = d; this.vitesse = vitesse; this.portee = portee; this.taille = taille; ax = SortsDessin.axes(d[0], d[1], d[2]); return this; }
		/** Il touche (choc, force autour de 1) ou s'éteint au bout de sa portée. */
		final void finir(boolean choc, double[] a, double force) { fini = true; if (choc) toucher(a[0], a[1], a[2], force); else eteindre(a[0], a[1], a[2]); }
		abstract void toucher(double x, double y, double z, double force);
		abstract void eteindre(double x, double y, double z);
		abstract void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s);
		@Override
		final void image(ClientLevel m, double t, double dt, float part) {
			if (t > portee / vitesse + .6) { fini = true; return; }
			double s = Math.min(portee, vitesse * t); dessiner(m, t, dt, o[0] + d[0] * s, o[1] + d[1] * s, o[2] + d[2] * s, s);
		}
	}

	/** Un lien d'un point à un autre : il suit celui vers qui il va. */
	abstract static class Lien extends Sorts.Effet {
		int el, palier, id; double[] a, b; private double[] ecart;
		final Lien regler(int el, int palier, double[] a, double[] b, int id) { this.el = el; this.palier = palier; this.a = a; this.b = b; this.id = id; return this; }
		abstract double duree();
		abstract void dessiner(ClientLevel m, double t, double dt, double k);
		@Override
		final void image(ClientLevel m, double t, double dt, float part) {
			if (t > duree()) { fini = true; return; }
			Entity e = id < 0 ? null : m.getEntity(id);
			if (e != null) { Vec3 p = e.getPosition(part); if (ecart == null) ecart = sq(b[0] - p.x) + sq(b[2] - p.z) < 9 ? new double[] { b[0] - p.x, b[1] - p.y, b[2] - p.z } : new double[] { 0, 1.1, 0 }; b = new double[] { p.x + ecart[0], p.y + ecart[1], p.z + ecart[2] }; }
			dessiner(m, t, dt, t / duree());
		}
	}

	static Pose creer(int quoi, int el, int palier, double plus) {
		if (quoi == PRISE) return new SortsCoups.Prise();
		return switch (el) { case 0 -> SortsFeu.creer(quoi, plus); case 1 -> SortsLumiere.creer(quoi, plus); case 2 -> SortsOmbre.creer(quoi, plus); default -> SortsNature.creer(quoi, plus); };
	}
	static Projectile projectile(int n, int el, int style, int palier, double[] o, double[] d, double v, double l, double t) { return (style >= COUP ? SortsCoups.projectile(el, style - COUP) : el == 3 ? SortsNature.projectile(style) : SortsOmbre.projectile(style)).regler(n, el, palier, o, d, v, l, t); }
	static Lien lien(int quoi, int el, int palier, double[] a, double[] b, int id) { return (el == 3 ? SortsNature.lien(quoi) : el == 2 ? SortsOmbre.lien(quoi) : SortsLumiere.lien(quoi)).regler(el, palier, a, b, id); }

	/** Un effet que sa Voie ne connaît pas : rien, plutôt qu'une erreur. */
	static final class Rien extends Pose { @Override double retrait() { return 0; } @Override void dessiner(ClientLevel m, double t, double dt, float part, double vie) { fini = true; } }
	/** Un point sur une courbe à trois points. */
	static double[] courbe(double[] a, double[] c, double[] b, double k) { double q = 1 - k; return new double[] { q * q * a[0] + 2 * q * k * c[0] + k * k * b[0], q * q * a[1] + 2 * q * k * c[1] + k * k * b[1], q * q * a[2] + 2 * q * k * c[2] + k * k * b[2] }; }
}
