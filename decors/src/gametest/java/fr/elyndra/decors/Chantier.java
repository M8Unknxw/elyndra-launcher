package fr.elyndra.decors;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Les outils du chantier. Repère vu de l'appareil photo : X vers la droite, Y au-dessus du sol (0 = le bloc de sol),
 * Z en s'éloignant. L'appareil regarde le nord : la droite est l'est, le devant (vers nous) est le sud.
 */
final class Chantier {
	final ServerLevel monde;
	final int cx, sol, cz;
	final Random hasard = new Random(2026);
	private final Map<String, BlockState> etats = new HashMap<>();
	private final List<BlockPos> poses = new ArrayList<>();
	final List<String> commandes = new ArrayList<>();
	int tombes;

	Chantier(ServerLevel monde, BlockPos origine) {
		this.monde = monde;
		this.cx = origine.getX();
		this.sol = origine.getY();
		this.cz = origine.getZ();
	}

	BlockState etat(String s) {
		return etats.computeIfAbsent(s, k -> {
			try {
				return BlockStateParser.parseForBlock(monde.holderLookup(Registries.BLOCK), "minecraft:" + k, false).blockState();
			} catch (CommandSyntaxException e) {
				throw new IllegalArgumentException("bloc inconnu : " + k, e);
			}
		});
	}

	BlockPos pos(int x, int y, int z) {
		return new BlockPos(cx + x, sol + y, cz - z);
	}

	void met(BlockPos p, BlockState s) {
		monde.setBlock(p, s, 2 | 16);
		if (!s.isAir()) poses.add(p);
	}

	void met(int x, int y, int z, String s) {
		met(pos(x, y, z), etat(s));
	}

	void pave(int x0, int y0, int z0, int x1, int y1, int z1, String s) {
		for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) met(x, y, z, s);
	}

	/** Un bâtiment dans son propre repère : u le long de la façade, v en profondeur, façade en v = 0 vers nous avant rotation. */
	Repere repere(int x, int y, int z, Rotation r) {
		return new Repere(x, y, z, r);
	}

	final class Repere {
		final int x, y, z;
		final Rotation r;

		Repere(int x, int y, int z, Rotation r) {
			this.x = x;
			this.y = y;
			this.z = z;
			this.r = r;
		}

		private BlockPos ou(int u, int h, int v) {
			int dx = u, dz = -v;
			int ex = switch (r) { case CLOCKWISE_90 -> -dz; case CLOCKWISE_180 -> -dx; case COUNTERCLOCKWISE_90 -> dz; default -> dx; };
			int ez = switch (r) { case CLOCKWISE_90 -> dx; case CLOCKWISE_180 -> -dz; case COUNTERCLOCKWISE_90 -> -dx; default -> dz; };
			return pos(x, y + h, z).offset(ex, 0, ez);
		}

		void met(int u, int h, int v, String s) {
			Chantier.this.met(ou(u, h, v), etat(s).rotate(r));
		}

		/** Le bloc de sol à cet endroit, au niveau 0 du chantier. */
		BlockPos sol(int u, int v) {
			return ou(u, 0, v).atY(sol);
		}

		void bloc(int u0, int h0, int v0, int u1, int h1, int v1, String s) {
			for (int u = u0; u <= u1; u++) for (int h = h0; h <= h1; h++) for (int v = v0; v <= v1; v++) met(u, h, v, s);
		}
	}

	/** Comme le jeu : clôtures qui se rejoignent, angles d'escaliers… et ce qui ne tient à rien disparaît (compté dans « tombes »). */
	void raccorder() {
		for (int tour = 0; tour < 2; tour++)
			for (BlockPos p : poses) {
				BlockState s = monde.getBlockState(p);
				if (s.isAir()) continue;
				BlockState n = Block.updateFromNeighbourShapes(s, monde, p);
				if (n != s) {
					if (n.isAir()) {
						tombes++;
						Photos.LOG.info("[Décors] ne tient pas : {} en {} {} {}", s, p.getX() - cx, p.getY() - sol, cz - p.getZ());
					}
					monde.setBlock(p, n, 2 | 16);
				}
			}
		poses.clear();
	}

	/** Hauteur du premier vide au-dessus de tout, dans notre repère. */
	int dessus(int x, int z) {
		return monde.getHeight(Heightmap.Types.MOTION_BLOCKING, cx + x, cz - z) - sol;
	}

	boolean vide(int x, int y, int z) {
		return monde.getBlockState(pos(x, y, z)).isAir();
	}

	void neige(int x, int y, int z, int couches) {
		BlockPos p = pos(x, y, z);
		if (!monde.getBlockState(p).isAir()) return;
		BlockState s = couches >= 8 ? Blocks.SNOW_BLOCK.defaultBlockState() : etat("snow[layers=" + Math.max(1, couches) + "]");
		if (s.canSurvive(monde, p)) monde.setBlock(p, s, 2 | 16);
	}

	void commande(String c) {
		commandes.add(c);
	}

	/** Coordonnées du monde, pour les commandes. */
	String ou(double x, double y, double z) {
		return (cx + .5 + x) + " " + (sol + y) + " " + (cz + .5 - z);
	}
}
