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
	private boolean attendre = true;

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
			serveur.runCommand("time set 14500");
			serveur.runCommand("weather clear");
			serveur.runCommand("gamerule advance_time false");
			serveur.runCommand("gamerule advance_weather false");
			serveur.runCommand("gamerule spawn_mobs false");
			ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1);
			village();
		}
	}

	private void village() {
		BlockPos o = serveur.computeOnServer(s -> {
			ServerLevel l = s.overworld();
			var r = l.findClosestBiome3d(h -> h.is(Biomes.SNOWY_TAIGA), new BlockPos(0, 64, 0), 6400, 32, 64);
			return r == null ? BlockPos.ZERO : r.getFirst();
		});
		BlockPos origine = new BlockPos(o.getX(), 74, o.getZ());
		petit();
		aller(origine.getX(), 110, origine.getZ() - 60, 180, 30);
		Chantier[] c = new Chantier[1];
		Village[] v = new Village[1];
		etape("construction", () -> serveur.runOnServer(s -> {
			c[0] = new Chantier(s.overworld(), origine);
			v[0] = new Village(c[0]);
			v[0].construire();
		}));
		LOG.info("[Décors] {} blocs ne tenaient pas, {} arbres", c[0].tombes, c[0].commandes.size());
		etape("forêt", () -> c[0].commandes.forEach(serveur::runCommand));
		etape("neige", () -> serveur.runOnServer(s -> v[0].neiger()));
		serveur.runCommand("kill @e[type=item]");
		Chantier k = c[0];
		serveur.runCommand("summon snow_golem " + k.ou(13, 1.3, 25) + " {NoAI:1b,Rotation:[25f,0f]}");
		String[][] gens = { { "farmer", "-7", "40", "-90" }, { "librarian", "0", "50", "0" }, { "butcher", "27", "31", "90" }, { "cleric", "-3", "27", "-90" }, { "shepherd", "-1", "29", "0" } };
		for (String[] g : gens) serveur.runCommand("summon villager " + k.ou(Double.parseDouble(g[1]), 1, Double.parseDouble(g[2])) + " {NoAI:1b,Rotation:[" + g[3] + "f,0f],VillagerData:{type:\"minecraft:snow\",profession:\"minecraft:" + g[0] + "\",level:2}}");
		// laisser monter la fumée des cheminées, en petit pour aller vite
		// (l'outil d'essai limite la distance d'affichage : on veut voir jusqu'au château)
		ctx.runOnClient(mc -> mc.options.renderDistance().set(10));
		serveur.runCommand("tp @a " + (k.cx + .5) + " " + (k.sol + 5.38) + " " + (k.cz + .5) + " 180 -2");
		etape("fumée et terrain au loin", () -> ctx.waitTicks(200));
		attendre = false;
		grand();
		for (int h : new int[] { 12650 }) {
			serveur.runCommand("time set " + h);
			vue(k, "scene-" + h, 0, 7, 0, 180, -2);
		}
		serveur.runCommand("time set 12780");
		for (int g = 0; g < 4; g++) {
			ampoules(g, false);
			vue(k, "phase-" + g, 0, 7, 0, 180, -2);
			ampoules(g, true);
		}
		vue(k, "eteint", 0, 7, 0, 180, -2);
	}

	private void ampoules(int groupe, boolean allume) {
		serveur.runCommand("execute as @e[type=block_display,tag=ampoule" + groupe + "] run data merge entity @s {block_state:{Name:\"minecraft:" + (allume ? "ochre_froglight" : "yellow_terracotta") + "\"},brightness:{sky:" + (allume ? 15 : 4) + ",block:" + (allume ? 15 : 6) + "}}");
	}

	private void etape(String nom, Runnable r) {
		long t = System.nanoTime();
		r.run();
		LOG.info("[Décors] {} : {} s", nom, (System.nanoTime() - t) / 1000000000L);
	}

	private void petit() {
		ctx.getInput().resizeWindow(320, 200);
	}

	private void grand() {
		ctx.getInput().resizeWindow(1760, 1088);
		ctx.waitTicks(1);
	}

	private void aller(Chantier k, double x, double y, double z, float yaw, float pitch) {
		aller(k.cx + .5 + x, k.sol + y - 1.62, k.cz + .5 - z, yaw, pitch);
	}

	private void vue(Chantier k, String nom, double x, double y, double z, float yaw, float pitch) {
		photo(nom, k.cx + .5 + x, k.sol + y - 1.62, k.cz + .5 - z, yaw, pitch);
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
		if (attendre) monde.getConnection().waitForChunksRender();
	}

	private void photo(String nom, double x, double y, double z, float yaw, float pitch) {
		long t = System.nanoTime();
		aller(x, y, z, yaw, pitch);
		ctx.waitTicks(6);
		ctx.takeScreenshot(nom);
		LOG.info("[Décors] {} en {} s ({} {} {} / {} {})", nom, (System.nanoTime() - t) / 1000000000L, x, y, z, yaw, pitch);
	}
}
