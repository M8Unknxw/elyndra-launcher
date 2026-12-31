package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;

import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Serveur;
import fr.elyndra.client.Sorts;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.phys.AABB;

/** Les sorts dessinés dans le monde : charge, boule de feu, météore, rayon. Les messages ont la forme de ceux du serveur (SortsMod). menu-sorts seul : il filme. */
final class EssaiSorts {
	private EssaiSorts() {}
	private static ClientGameTestContext ctx; private static TestSingleplayerContext monde; static double t; static int image; static boolean film;
	interface Ecrit { void dans(DataOutputStream o) throws IOException; }
	static byte[] octets(int genre, Ecrit e) { ByteArrayOutputStream b = new ByteArrayOutputStream(); try { DataOutputStream o = new DataOutputStream(b); o.write(1); o.write(genre); e.dans(o); } catch (IOException x) { throw new UncheckedIOException(x); } return b.toByteArray(); }
	static void dire(byte[] m) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Sortileges(m)))); ctx.waitTicks(3); }
	static void point(DataOutputStream o, double x, double y, double z) throws IOException { o.writeDouble(x); o.writeDouble(y); o.writeDouble(z); }
	static byte[] charge(int id, int el, int lourd, int palier, int duree, int tenir) { return octets(1, o -> { o.writeInt(id); o.write(el); o.write(lourd); o.write(palier); o.writeShort(duree); o.writeShort(tenir); }); }
	static byte[] fin(int id, int part) { return octets(2, o -> { o.writeInt(id); o.write(part); }); }
	static byte[] boule(int n, int palier, double x, double y, double z, double dx, double dy, double dz, double v, double portee, double taille) { return octets(3, o -> { o.writeInt(n); o.write(0); o.write(palier); point(o, x, y, z); o.writeFloat((float) dx); o.writeFloat((float) dy); o.writeFloat((float) dz); o.writeFloat((float) v); o.writeFloat((float) portee); o.writeFloat((float) taille); }); }
	static byte[] choc(int n, double x, double y, double z, double f) { return octets(4, o -> { o.writeInt(n); o.write(1); point(o, x, y, z); o.writeFloat((float) f); }); }
	static byte[] meteore(int palier, double x, double y, double z, double r, double roc, int delai) { return octets(5, o -> { o.write(palier); point(o, x, y, z); o.writeFloat((float) r); o.writeFloat((float) roc); o.writeShort(delai); }); }
	static byte[] rayon(int palier, double x, double y, double z, double a, double b, double c, double large) { return octets(6, o -> { o.write(1); o.write(palier); point(o, x, y, z); point(o, a, b, c); o.writeFloat((float) large); }); }
	static String[] la() { return ctx.computeOnClient(mc -> Sorts.etat()).split("\\|", -1); }

	/** Avance de s secondes, à trente images par seconde ; filme, ou garde une image sur « pas ». */
	static void avancer(String nom, double s, int pas) {
		for (int i = 0; i < Math.round(s * 30); i++) {
			t += 1 / 30.0; double ici = t; ctx.runOnClient(mc -> Sorts.essai = ici); image++;
			if (film) ctx.takeScreenshot(String.format("film-%s-%04d", nom, image)); else ctx.waitTicks(1);
			if (i % pas == pas - 1) ctx.takeScreenshot(String.format("sorts-%s-%03d", nom, image));
		}
	}
	static int lanceur() { return ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, AABB.ofSize(new net.minecraft.world.phys.Vec3(.5, -59, 60.5), 3, 4, 3), e -> true).getFirst().getId()); }
	static void camera(double x, double y, double z, double lacet, double tangage) { ordre(monde, "tp @a " + x + " " + y + " " + z + " " + lacet + " " + tangage); ctx.waitTicks(12); }

	static void scene() {
		for (String o : new String[] { "time set 13400", "gamerule minecraft:advance_time false", "gamemode spectator @a", "fill -6 -61 52 24 -61 76 minecraft:grass_block", "fill 9 -60 63 19 -60 68 minecraft:stone_bricks", "fill 11 -59 65 19 -59 68 minecraft:mossy_stone_bricks", "fill 18 -60 57 18 -57 57 minecraft:stone_brick_wall", "fill 17 -60 70 17 -56 70 minecraft:chiseled_stone_bricks",
			"fill 8 -60 71 8 -57 71 minecraft:chiseled_stone_bricks", "setblock 4 -60 66 minecraft:short_grass", "setblock 6 -60 58 minecraft:short_grass", "setblock 2 -60 64 minecraft:fern", "summon minecraft:evoker 0.5 -60 60.5 {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[-90f,0f]}", "summon minecraft:husk 10.5 -60 60.5 {NoAI:1b,Silent:1b,Invulnerable:1b,Rotation:[90f,0f]}" }) ordre(monde, o);
	}

	/** Pour l'essai d'une Voie : la même scène, le même temps figé. En jeu : le lanceur est un évocateur en (0,5 ; -60 ; 60,5), tourné vers l'est ; sa cible, un zombie des sables en (10,5 ; -60 ; 60,5). */
	static void commencer(ClientGameTestContext c, TestSingleplayerContext m, int large, int haut) {
		ctx = c; monde = m; film = false; t = 1; image = 0; scene(); if (large > 0) ecran(ctx, large, haut, 3);   // 0 : la fenêtre reste comme elle est (la changer juste après un autre essai a figé le jeu, 31/12)
		ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1); ctx.runOnClient(mc -> Sorts.essai = t); ctx.waitTicks(10);
	}
	static TestSingleplayerContext monde() { return monde; }
	static void vider() { ctx.runOnClient(mc -> Sorts.vider()); }
	static void heure(int h) { ordre(monde, "time set " + h); ctx.waitTicks(4); }
	static int cible() { return ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, AABB.ofSize(new net.minecraft.world.phys.Vec3(10.5, -59, 60.5), 3, 4, 3), e -> true).getFirst().getId()); }
	static int moi() { return ctx.computeOnClient(mc -> mc.player.getId()); }
	static String couts() { return ctx.<String, RuntimeException>computeOnClient(mc -> Sorts.couts()) + ", morceaux " + la()[3] + ", grains " + la()[1]; }
	/** Message 7. suit : -1, ou une créature ; (sx, sz) : vers où ; plus : une mesure propre à l'effet ; ticks : sa durée. Rend son numéro. */
	static int pose(int quoi, int el, int palier, double x, double y, double z, int suit, double sx, double sz, double taille, double plus, int ticks) { int n = 1000 + image + numeros++; dire(octets(7, o -> { o.writeInt(n); o.write(quoi); o.write(el); o.write(palier); point(o, x, y, z); o.writeInt(suit); o.writeFloat((float) sx); o.writeFloat((float) sz); o.writeFloat((float) taille); o.writeFloat((float) plus); o.writeShort(ticks); })); return n; }
	private static int numeros;
	static void finPose(int n) { dire(octets(8, o -> o.writeInt(n))); }
	/** Message 9. */
	static void lien(int quoi, int el, int palier, double x, double y, double z, double a, double b, double c, int vers) { dire(octets(9, o -> { o.write(quoi); o.write(el); o.write(palier); point(o, x, y, z); point(o, a, b, c); o.writeInt(vers); })); }
	/** Message 10 : un projectile des Voies de l'Ombre et de la Nature. Il finit par choc() ou eteint(). */
	static void projectile(int n, int el, int style, int palier, double x, double y, double z, double dx, double dy, double dz, double v, double portee, double taille) { dire(octets(10, o -> { o.writeInt(n); o.write(el); o.write(style); o.write(palier); point(o, x, y, z); o.writeFloat((float) dx); o.writeFloat((float) dy); o.writeFloat((float) dz); o.writeFloat((float) v); o.writeFloat((float) portee); o.writeFloat((float) taille); })); }
	static void eteint(int n, double x, double y, double z) { dire(octets(4, o -> { o.writeInt(n); o.write(0); point(o, x, y, z); o.writeFloat(0); })); }

	private static void filmer() {
		double ox = 1.4, oy = -58.68, oz = 60.85; int id = lanceur();
		for (int h : new int[] { 13400, 6000 }) {
			String n = h > 9000 ? "nuit" : "jour"; ordre(monde, "time set " + h); ctx.runOnClient(mc -> Sorts.vider());
			camera(5.6, -59, 52.6, 0, 1); dire(charge(id, 0, 0, 2, 12, 12)); avancer(n, .7, 999); dire(fin(id, 1)); dire(boule(7, 2, ox, oy, oz, 1, 0, -.03, 1.2, 26, 1.5)); avancer(n, .36, 999); dire(choc(7, 9.9, -58.7, 60.5, 1.6)); avancer(n, 1.3, 999);
			ctx.runOnClient(mc -> Sorts.vider()); camera(6.5, -58.4, 47.5, -6, -14); dire(charge(id, 0, 1, 2, 14, 0)); avancer(n, .5, 999); dire(fin(id, 1)); dire(meteore(2, 10, -60, 62, 4, 2.4, 28)); avancer(n, 1.4, 999); avancer(n, 1.9, 999);
			ctx.runOnClient(mc -> Sorts.vider()); camera(5.6, -59, 52.6, 0, 1); dire(charge(id, 1, 1, 2, 12, 0)); avancer(n, .55, 999); dire(fin(id, 1)); dire(rayon(2, ox, oy, oz, 10.1, -58.6, 60.5, 1.1)); avancer(n, 1.3, 999); ctx.runOnClient(mc -> Sorts.vider());
		}
	}

	/** Avec Iris et un pack de shaders (posés par l'essai) : les mêmes sorts, quelques images. */
	static void shaders(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m; film = false; t = 1; image = 0; scene(); ecran(ctx, 1280, 720, 3);
		ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1); ctx.runOnClient(mc -> Sorts.essai = t); ctx.waitTicks(40);
		film = true; filmer();
		ctx.runOnClient(mc -> Sorts.essai = -1);
	}

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m; film = "menu-sorts".equals(System.getenv("ELYNDRA_ESSAI_VOTES")); t = 1; image = 0;
		String mode = monde.getServer().computeOnServer(q -> q.getPlayerList().getPlayers().get(0).gameMode().getName());
		scene();
		ecran(ctx, film ? 1280 : 1920, film ? 720 : 1080, 3); 
		ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1); ctx.runOnClient(mc -> Sorts.essai = t);
		camera(5.6, -58.9, 53.6, 0, 4); int id = lanceur(); double ox = .5 + .9, oy = -60 + 1.62 - .3, oz = 60.5 + .35;
		if (film) { filmer(); film = false; camera(5.6, -58.9, 53.6, 0, 4); ordre(monde, "time set 13400"); }
		// boule de feu, tenue
		dire(charge(id, 0, 0, 2, 12, 12)); vrai(la()[0].equals("1") && la()[2].equals("0"), "la charge : " + String.join("|", la()));
		avancer("feu", .8, 12); vrai(Integer.parseInt(la()[3]) > 40, "la charge ne se voit pas : " + String.join("|", la()));
		dire(fin(id, 1)); dire(boule(7, 2, ox, oy, oz, 1, 0, -.03, 1.2, 26, 1.5)); avancer("feu", .36, 4);
		vrai(Integer.parseInt(la()[1]) > 30, "la boule ne sème rien : " + String.join("|", la()));
		dire(choc(7, 9.9, -58.7, 60.5, 1.6)); avancer("feu", 1.9, 6);
		// météore
		camera(6.5, -58.6, 48.5, -6, -15);
		dire(charge(id, 0, 1, 2, 14, 0)); avancer("meteore", .55, 14); dire(fin(id, 1)); dire(meteore(2, 10, -60, 62, 4, 2.4, 28)); avancer("meteore", 1.4, 7); avancer("meteore", 2.4, 8);
		// rayon
		camera(5.6, -58.9, 53.6, 0, 4);
		dire(charge(id, 1, 1, 2, 12, 0)); avancer("rayon", .5, 13); dire(fin(id, 1)); dire(rayon(2, ox, oy, oz, 10.1, -58.6, 60.5, 1.1)); avancer("rayon", 1.5, 5);
		// par les yeux de celui qui lance
		ordre(monde, "gamemode creative @a"); ordre(monde, "kill @e[type=minecraft:evoker]"); ordre(monde, "kill @e[type=minecraft:item]"); camera(.5, -60, 60.5, -90, 0); int moi = ctx.computeOnClient(mc -> mc.player.getId());
		dire(charge(moi, 0, 0, 2, 12, 12)); avancer("yeux-feu", .7, 10); dire(fin(moi, 1)); dire(boule(8, 2, ox, oy, oz, 1, 0, -.02, 1.2, 26, 1.3)); avancer("yeux-feu", .36, 4); dire(choc(8, 9.9, -58.7, 60.5, 1.6)); avancer("yeux-feu", .8, 6);
		dire(charge(moi, 1, 1, 2, 12, 0)); avancer("yeux-rayon", .5, 13); dire(fin(moi, 1)); dire(rayon(2, ox, oy, oz, 10, -58.5, 60.5, 1)); avancer("yeux-rayon", .8, 5);
		dire(meteore(2, 10, -60, 62, 4, 2.4, 28)); avancer("yeux-meteore", 1.9, 8);
		// en plein jour : le feu doit rester lisible
		ordre(monde, "time set 6000"); avancer("vide", film ? .1 : 3, 999); boolean g = film; film = false; camera(6, -59, 51.5, -4, -6);
		dire(boule(9, 2, 1.4, oy, oz, 1, 0, -.02, 1.2, 26, 1.5)); avancer("jour", .3, 8); dire(choc(9, 9.9, -58.7, 60.5, 1.6)); avancer("jour", .5, 5); dire(meteore(2, 10, -60, 62, 4, 2.4, 28)); avancer("jour", 1.3, 13); avancer("jour", .6, 5); dire(rayon(2, ox, oy, oz, 10.1, -58.6, 60.5, 1.1)); avancer("jour", .5, 5); film = g;
		ElyndraClient.LOG.info("[Sorts] " + ctx.<String, RuntimeException>computeOnClient(mc -> Sorts.couts()));
		// dix lanceurs à la fois
		ordre(monde, "time set 13400"); for (int i = 0; i < 10; i++) { dire(meteore(1, 3 + i % 5 * 3, -60, 58 + i / 5 * 6, 3, 2, 20)); dire(boule(20 + i, 1, .5, -58.6, 56 + i, 1, 0, 0, 1, 18, 1)); } avancer("dix", 1.3, 13); avancer("dix", .7, 7);
		vrai(Integer.parseInt(la()[1]) <= 1400, "trop de grains : " + String.join("|", la())); ElyndraClient.LOG.info("[Sorts à dix] " + ctx.<String, RuntimeException>computeOnClient(mc -> Sorts.couts()) + " " + String.join("|", la()));
		// abîmés : rien ne bouge
		avancer("fin", film ? .1 : 6, 999); byte[] bon = meteore(1, 3, -60, 60, 3, 2, 20); int avant = Integer.parseInt(la()[2]); boolean f = film; film = false;
		byte[][] mal = { {}, { 1, 9, 0 }, Arrays.copyOf(bon, bon.length - 2), Arrays.copyOf(bon, bon.length + 1), new byte[200], charge(1, 7, 0, 0, 5, 5), meteore(1, Double.NaN, 0, 0, 3, 2, 20), meteore(1, 0, 0, 0, 1e6, 2, 20), rayon(1, 0, 0, 0, 5000, 0, 0, 1), boule(1, 0, 0, 0, 0, 0, 0, 0, 1, 10, 1) };
		for (byte[] x : mal) dire(x);
		vrai(Integer.parseInt(la()[2]) == avant + mal.length, "messages abîmés : " + (Integer.parseInt(la()[2]) - avant) + " sur " + mal.length);
		film = f; ctx.runOnClient(mc -> Sorts.essai = -1); ctx.getInput().pressKey(org.lwjgl.glfw.GLFW.GLFW_KEY_F1); ecran(ctx, 1920, 1080, 4);
		ordre(monde, "kill @e[type=minecraft:husk]"); ordre(monde, "time set 13000"); ordre(monde, "kill @e[type=minecraft:item]"); ordre(monde, "clear @a"); ordre(monde, "gamemode " + mode + " @a"); ordre(monde, "tp @a 0.5 -60 0.5 0 0"); ctx.waitTicks(10);
	}
}
