package fr.elyndra.decors;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Construit les scènes dans un vrai Minecraft et les photographie. */
public class Photos implements FabricClientGameTest {
	static final Logger LOG = LoggerFactory.getLogger("Décors");
	private ClientGameTestContext ctx;
	private TestSingleplayerContext monde;
	private TestServerContext serveur;

	@Override
	public void runTest(ClientGameTestContext ctx) {
		this.ctx = ctx;
		ctx.getInput().resizeWindow(1760, 1088);
		LOG.info("[Décors] shaders : {}", IrisApi.getInstance().isShaderPackInUse());
		String graine = System.getenv().getOrDefault("DECORS_GRAINE", "elyndra");
		try (TestSingleplayerContext m = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(u -> u.setSeed(graine)).create()) {
			monde = m;
			serveur = m.getServer();
			LOG.info("[Décors] monde créé, shaders : {}", IrisApi.getInstance().isShaderPackInUse());
			serveur.runCommand("gamemode spectator @a");
			serveur.runCommand("time set 13400");
			serveur.runCommand("weather clear");
			serveur.runCommand("tick freeze");
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1);
			reperage();
		}
	}

	private void reperage() {
		BlockPos p = serveur.computeOnServer(s -> {
			ServerLevel l = s.overworld();
			var r = l.findClosestBiome3d(h -> h.is(Biomes.SNOWY_TAIGA), new BlockPos(0, 64, 0), 6400, 32, 64);
			return r == null ? BlockPos.ZERO : r.getFirst();
		});
		LOG.info("[Décors] taïga enneigée : {}", p);
		aller(p.getX(), 120, p.getZ(), 0, 30);
		BlockPos c = sol(p.getX(), p.getZ());
		serveur.runCommand("place structure minecraft:village_taiga " + c.getX() + " " + c.getY() + " " + c.getZ());
		ctx.waitTicks(5);
		int i = 0;
		for (int yaw : new int[] { 0, 90, 180, 270 }) {
			double a = Math.toRadians(yaw);
			double x = c.getX() + Math.sin(a) * 38, z = c.getZ() - Math.cos(a) * 38;
			int y = Math.max(sol((int) x, (int) z).getY(), c.getY()) + 7;
			photo("village-" + i++, x, y, z, yaw, 8);
		}
		IrisApi.getInstance().getConfig();
		ctx.runOnClient(mc -> IrisApi.getInstance().getConfig().setShadersEnabledAndApply(false));
		photo("village-sans-shaders", c.getX(), c.getY() + 8, c.getZ() - 38, 0, 8);
	}

	private BlockPos sol(int x, int z) {
		return serveur.computeOnServer(s -> {
			s.overworld().getChunk(x >> 4, z >> 4);
			return new BlockPos(x, s.overworld().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		});
	}

	private void aller(double x, double y, double z, float yaw, float pitch) {
		serveur.runCommand("tp @a " + x + " " + y + " " + z + " " + yaw + " " + pitch);
		ctx.waitTicks(3);
		monde.getConnection().waitForChunksRender();
	}

	private void photo(String nom, double x, double y, double z, float yaw, float pitch) {
		long t = System.nanoTime();
		aller(x, y, z, yaw, pitch);
		ctx.waitTicks(8);
		ctx.takeScreenshot(nom);
		LOG.info("[Décors] {} en {} s ({} {} {} / {} {})", nom, (System.nanoTime() - t) / 1000000000L, x, y, z, yaw, pitch);
	}
}
