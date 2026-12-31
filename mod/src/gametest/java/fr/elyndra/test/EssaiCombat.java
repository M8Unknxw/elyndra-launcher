package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.vrai;

import fr.elyndra.client.Combat;
import fr.elyndra.client.Serveur;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/** L'interface de combat : barres, sorts, cible ; au calme elle s'affine ; un message abîmé ne change rien. Les messages ont la forme de ceux du serveur (CombatMod). */
final class EssaiCombat {
	private EssaiCombat() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	interface Ecrit { void dans(DataOutputStream o) throws IOException; }
	private static byte[] octets(Ecrit e) { ByteArrayOutputStream b = new ByteArrayOutputStream(); try { e.dans(new DataOutputStream(b)); } catch (IOException x) { throw new UncheckedIOException(x); } return b.toByteArray(); }
	private static void mot(DataOutputStream o, String s) throws IOException { byte[] b = s.getBytes(StandardCharsets.UTF_8); o.write(b.length); o.write(b); }
	private static void dire(byte[] m) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Combattre(m)))); ctx.waitTicks(5); }
	private static byte[] etat(int f, int voie, int mana, int choisi, String nom, Object[][] sorts, boolean jauge) {
		return octets(o -> {
			o.write(1); o.write(1); o.write(f); o.write(voie); o.writeShort(26); o.writeShort(mana); o.writeShort(152);
			if ((f & 4) != 0) {
				o.writeInt(0); o.writeInt(20); o.write(0); o.write(choisi); mot(o, nom); o.write(sorts.length);
				for (Object[] s : sorts) { mot(o, (String) s[0]); o.write((int) s[1]); o.writeInt((int) s[2]); o.writeInt((int) s[3]); o.write((int) s[4]); }
			}
			o.write(jauge ? 1 : 0);
			if (jauge) { mot(o, "Souffle du dragon"); o.write(130); o.write(0); o.writeInt(0xFF7A2A); }
		});
	}
	private static byte[] cible(int id, String nom, int niveau, int part, int feu) { return octets(o -> { o.write(1); o.write(2); o.write(1); o.writeInt(id); mot(o, nom); o.writeShort(niveau); o.writeShort(part); o.writeShort(feu); }); }
	private static String[] la() { return ctx.computeOnClient(mc -> Combat.etat()).split("\\|", -1); }
	private static void vie(float v) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.setHealth(v))); ctx.waitTicks(6); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m;
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> {
			p.setGameMode(GameType.SURVIVAL); p.setHealth(20); p.getInventory().clearContent();
			ItemStack epee = new ItemStack(Items.IRON_SWORD); epee.setDamageValue(120);
			ItemStack[] l = { new ItemStack(Items.BLAZE_ROD), epee, new ItemStack(Items.POTION, 1), new ItemStack(Items.ENDER_PEARL, 5), new ItemStack(Items.COOKED_BEEF, 64), new ItemStack(Items.OAK_PLANKS, 32), ItemStack.EMPTY, new ItemStack(Items.IRON_PICKAXE) };
			for (int i = 0; i < l.length; i++) p.getInventory().setItem(i, l[i]);
			p.addEffect(new MobEffectInstance(MobEffects.SPEED, 1600)); p.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 840, 1)); p.addEffect(new MobEffectInstance(MobEffects.POISON, 120));
		}));
		ctx.waitTicks(10);
		vrai(la()[0].equals("false"), "sans le serveur, c'est la barre du jeu");
		Object[][] feu = { { "boule_de_feu", 2, 0, 0, 0 }, { "mur_de_flammes", 1, 76, 140, 0 }, { "meteore", 1, 214, 260, 0 }, { "foyer", 0, 0, 0, 0 } };
		dire(etat(7, 1, 96, 0, "Boule de feu", feu, false)); dire(cible(5, "Gobelin pillard", 24, 740, 0)); vie(13); dire(cible(5, "Gobelin pillard", 24, 620, 3)); ctx.waitTicks(12);
		vrai(String.join("|", la()).startsWith("true|4|0|Gobelin pillard|") && la()[5].equals("true"), "en combat : " + String.join("|", la()));
		ctx.takeScreenshot("combat-feu");
		for (int[] e : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 3440, 1440, 4 }, { 2560, 1440, 5 }, { 3840, 2160, 8 } }) { ecran(ctx, e[0], e[1], e[2]); ctx.waitTicks(8); ctx.takeScreenshot("combat-t-" + e[0]); }
		ecran(ctx, 1920, 1080, 4); ctx.waitTicks(8);
		// pas assez de mana, vie basse, jauge
		Object[][] cher = { { "drain_ame", 1, 0, 0, 1 }, { "malediction", 0, 0, 0, 1 }, { "seigneur_morts", 2, 24000, 36000, 1 } };
		vie(4); dire(etat(15, 2, 9, 1, "Malédiction", cher, false)); ctx.waitTicks(16); ctx.takeScreenshot("combat-danger");
		Object[][] soin = { { "sanctuaire", 1, 0, 0, 0 }, { "soin_de_zone", 1, 0, 0, 0 } };
		vie(16); dire(etat(7, 3, 120, 0, "Sanctuaire", soin, true)); dire(cible(9, "entity.minecraft.zombie", 0, 1000, 0)); ctx.waitTicks(12); ctx.takeScreenshot("combat-jauge");
		dire(etat(7, 4, 152, 0, "Épine vive", new Object[][] { { "epine_vive", 1, 0, 0, 0 } }, false)); ctx.waitTicks(10); ctx.takeScreenshot("combat-nature");
		// abîmés : rien ne bouge
		byte[] bon = etat(7, 1, 96, 0, "Boule de feu", feu, false);
		dire(bon);
		int avant = Integer.parseInt(la()[4]);
		byte[][] mal = { {}, { 1, 1 }, Arrays.copyOf(bon, bon.length - 3), Arrays.copyOf(bon, bon.length + 1), etat(7, 9, 96, 0, "x", feu, false), etat(7, 1, 96, 0, "x", new Object[][] { { "../secret", 0, 0, 0, 0 } }, false), etat(7, 1, 96, 0, "x", new Object[][] { { "meteore", 0, -4, 0, 0 } }, false), { 1, 7, 1 }, cible(1, "x", 1, 5000, 0) };
		for (byte[] x : mal) dire(x);
		vrai(Integer.parseInt(la()[4]) == avant + mal.length && la()[1].equals("4") && la()[0].equals("true"), "messages abîmés : " + (Integer.parseInt(la()[4]) - avant) + " sur " + mal.length + " " + String.join("|", la()));
		// au calme
		vie(20); dire(new byte[] { 1, 2, 0 }); dire(etat(1, 1, 152, -1, "", feu, false)); ctx.waitTicks(170);
		vrai(la()[5].equals("false") && la()[1].equals("0") && la()[3].isEmpty(), "au calme : " + String.join("|", la())); ctx.takeScreenshot("combat-calme");
		dire(new byte[] { 1, 1, 0 }); vrai(la()[0].equals("false"), "le jeu reprend sa barre"); ctx.takeScreenshot("combat-fini");
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> { p.removeAllEffects(); p.getInventory().clearContent(); p.setGameMode(GameType.CREATIVE); }));
		ctx.waitTicks(5);
	}
}
