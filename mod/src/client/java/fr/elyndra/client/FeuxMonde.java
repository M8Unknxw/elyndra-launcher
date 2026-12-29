package fr.elyndra.client;

import it.unimi.dsi.fastutil.ints.IntList;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SimpleAnimatedParticle;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.component.FireworkExplosion;

/**
 * Les feux d'artifice de la fête, dans le monde, autour des joueurs. Ce sont ceux de Minecraft (mêmes particules, mêmes bruits), mais le serveur n'en sait rien : aucune fusée n'existe, donc aucun calcul pour lui.
 * L'endroit de chaque tir dépend seulement du joueur et du numéro du tir : deux joueurs côte à côte voient les mêmes feux au même endroit.
 */
final class FeuxMonde {
	private record Montee(double x, double y, double z, double haut, int n, boolean grande, int[] age) {}
	private static final int MONTE = 15, PROCHES = 4;                     // ticks de montée ; joueurs servis au plus
	private static final int[][] COULEURS = { { 0xFFC454, 0xFFF0B8 }, { 0xA64DFF, 0xE6CCFF }, { 0x4FC3FF, 0xDDF4FF }, { 0xFF5A46, 0xFFC454 }, { 0x5CF09A, 0xE0FFE9 }, { 0xFF74C6, 0xC474FF } };
	private static final int[][] SOBRES = { { 0xFFC454, 0xFFF0B8 }, { 0xFF4A3C, 0xFFB37A }, { 0xFFFFFF, 0xFFE9A6 } };   // 50 votes : or, rouge et blanc, comme sa fusée
	private static final FireworkExplosion.Shape[] FORMES = { FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.STAR, FireworkExplosion.Shape.LARGE_BALL, FireworkExplosion.Shape.BURST };

	private static final List<Montee> montees = new ArrayList<>();
	private static int tires;

	private FeuxMonde() {}

	static void oublier() { montees.clear(); }
	/** Combien ont éclaté (essais). */
	static int tires() { return tires; }

	/** Le tir numéro n : une fusée près de chaque joueur proche. */
	static void tir(int n, boolean grande) {
		Minecraft mc = Minecraft.getInstance();
		if (Sons.muet || mc.player == null || mc.level == null) return;
		List<AbstractClientPlayer> l = new ArrayList<>();
		for (AbstractClientPlayer p : mc.level.players()) if (p == mc.player || !p.isInvisible() && !p.isSpectator() && p.distanceToSqr(mc.player) < 64 * 64) l.add(p);
		l.sort(Comparator.comparingDouble(p -> p.distanceToSqr(mc.player)));
		int max = Reglages.oui("effets_reduits", false) ? 1 : PROCHES;
		for (int i = 0; i < Math.min(max, l.size()); i++) {
			AbstractClientPlayer p = l.get(i);
			int h = p.getUUID().hashCode() & 1023;
			boolean ciel = mc.level.canSeeSky(BlockPos.containing(p.getX(), p.getEyeY() + 1, p.getZ()));
			// chaque tir tombe dans un autre quart du tour : il y en a toujours un devant, où qu'on regarde
			double a = (n % 4 + DragonEffets.r3(n * 7.3 + h) * .9) * Math.PI / 2, d = ciel ? 9 + DragonEffets.r3(n * 3.1 + h) * 9 : 3 + DragonEffets.r3(n * 3.1 + h) * 2, haut = ciel ? 5 + DragonEffets.r3(n * 5.7 + h) * 6 : 2.4;
			montees.add(new Montee(p.getX() + Math.cos(a) * d, p.getY() + .4, p.getZ() + Math.sin(a) * d, haut, n, grande, new int[1]));
			mc.level.playLocalSound(p.getX() + Math.cos(a) * d, p.getY(), p.getZ() + Math.sin(a) * d, SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.AMBIENT, 2F, 1F, false);
		}
	}

	/** Vingt fois par seconde. */
	static void tic(Minecraft mc) {
		if (montees.isEmpty()) return;
		ClientLevel m = mc.level;
		if (m == null) { montees.clear(); return; }
		montees.removeIf(q -> {
			int t = ++q.age[0];
			double u = Math.min(1, t / (double) MONTE), y = q.y + q.haut * (1 - (1 - u) * (1 - u));
			if (t < MONTE) {
				for (int i = 0; i < 2; i++) m.addParticle(ParticleTypes.FIREWORK, q.x + (m.getRandom().nextDouble() - .5) * .1, y - i * .35, q.z + (m.getRandom().nextDouble() - .5) * .1, m.getRandom().nextGaussian() * .03, -.12, m.getRandom().nextGaussian() * .03);
				return false;
			}
			int[][] k = q.grande ? COULEURS : SOBRES;
			int[] c = k[q.n % k.length], d = k[(q.n + 1) % k.length];
			List<FireworkExplosion> l = new ArrayList<>();
			l.add(new FireworkExplosion(FORMES[q.n % FORMES.length], IntList.of(c[0], c[1]), IntList.of(d[0]), true, q.n % 3 == 0));
			if (q.grande) l.add(new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL, IntList.of(d[0], d[1]), IntList.of(c[0]), false, true));
			m.createFireworks(q.x, y, q.z, 0, .05, 0, l);
			tires++;
			return true;
		});
	}

	/** 250 votes : la tête du dragon éclate dans le ciel, devant le joueur, en étincelles (points préparés d'avance, dragon/tete.bin). */
	static void tete() {
		Minecraft mc = Minecraft.getInstance();
		if (Sons.muet || mc.player == null || mc.level == null) return;
		double lacet = Math.toRadians(mc.player.getYRot()), fx = -Math.sin(lacet), fz = Math.cos(lacet), dx = -fz, dz = fx;   // devant, et vers sa droite
		double x = mc.player.getX() + fx * 22, y = mc.player.getEyeY() + 9.5, z = mc.player.getZ() + fz * 22;
		mc.level.createFireworks(x, y, z, 0, 0, 0, List.of(new FireworkExplosion(FireworkExplosion.Shape.SMALL_BALL, IntList.of(0xFFFFFF, 0xC474FF), IntList.of(0x7C23BE), false, true)));
		int pas = Reglages.oui("effets_reduits", false) ? 2 : 1;
		try (DataInputStream f = new DataInputStream(new BufferedInputStream(mc.getResourceManager().open(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "dragon/tete.bin"))))) {
			double k = 12.5 / 520 / 2.6 / 8 * .09;                       // des points du dessin aux blocs ; une étincelle parcourt onze fois sa vitesse avant de s'arrêter
			for (int i = f.readShort(); i > 0; i--) {
				double a = f.readShort() * k, b = -f.readShort() * k;
				int c = f.readUnsignedByte() << 16 | f.readUnsignedByte() << 8 | f.readUnsignedByte();
				f.readUnsignedByte();
				if (i % pas != 0) continue;
				Particle p = mc.particleEngine.createParticle(ParticleTypes.FIREWORK, x, y, z, 0, 0, 0);
				if (p == null) continue;
				p.setParticleSpeed(dx * a, b + .006, dz * a);
				p.setLifetime(74 + i % 12);
				p.scale(1.7F);
				if (p instanceof SimpleAnimatedParticle s) s.setColor(c);
			}
		} catch (Exception e) { ElyndraClient.LOG.warn("La tête dans le ciel : {}", e.toString()); }
	}
}
