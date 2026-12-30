package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import fr.elyndra.client.Menus;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/** Changer de tenue sans que le menu se ferme : les vrais paquets que Paper envoie pour une nouvelle peau. Puis l'aperçu d'une tenue à soi, et le double-clic. */
final class EssaiMenuGarde {
	private EssaiMenuGarde() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	private static JsonObject garde(String tenue, String... portes) {
		JsonObject d = donnees("profil-garde"), p = d.getAsJsonObject("p");
		for (int i = 0; i < 4; i++) p.getAsJsonArray("places").get(i).getAsJsonObject().remove("id");
		for (JsonElement x : p.getAsJsonArray("l")) {
			JsonObject o = x.getAsJsonObject();
			String id = o.get("id").getAsString();
			o.remove("la");
			if (id.startsWith("tenue_")) o.addProperty("s", "~" + EssaiMenuApparence.empreinte(id.substring(6) + "__femme_3"));
			if (id.equals("tenue_noble") || id.equals("tenue_lavelune")) o.addProperty("eu", true);
			if (id.equals(tenue) || Arrays.asList(portes).contains(id)) { o.addProperty("la", true); p.getAsJsonArray("places").get(o.get("p").getAsInt()).getAsJsonObject().addProperty("id", id); }
		}
		for (int i = 0; i < 30; i++) {                                                           // de quoi faire défiler
			JsonObject o = p.getAsJsonArray("l").get(10).getAsJsonObject().deepCopy();
			o.addProperty("id", "autre_" + i);
			p.getAsJsonArray("l").add(o);
		}
		return d;
	}
	private static void ouvrir(String menu, JsonObject d) { dire(c, m, message(1, menu, d)); c.waitTicks(6); demande(); }
	private static void maj(JsonObject d) { dire(c, m, message(2, "profil", d)); c.waitTicks(3); }
	private static void fermer(String menu) { dire(c, m, message(0, menu, new JsonObject())); demande(); }
	private static void langue(String l) { c.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4); }
	private static void photo(String nom) { c.waitTicks(3); c.takeScreenshot("garde-" + nom); }
	private static void pause(long ms) { long t = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < t) c.waitTick(); }
	private static void viser(String zone, double dx) {
		double[] q = c.computeOnClient(mc -> Menus.milieu(zone));
		vrai(q != null, "pas de « " + zone + " »");
		c.getInput().setCursorPos(q[0] * 4 + dx, q[1] * 4);
		c.waitTicks(2);
	}
	private static void clics(int n) { for (int i = 0; i < n; i++) c.getInput().pressMouse(0); c.waitTicks(3); }
	private static void deux(String zone) { viser(zone, 0); clics(2); }

	/** Ce que fait CraftPlayer.setPlayerProfile sur le serveur : l'entrée de la liste, puis le personnage renvoyé au même endroit. */
	private static void peau(String id) {
		m.getServer().runOnServer(q -> {
			ServerPlayer p = q.getPlayerList().getPlayers().get(0);
			String v = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + EssaiMenuApparence.empreinte(id) + "\",\"metadata\":{\"model\":\"slim\"}}}}";
			try {
				Field f = null;
				for (Field x : Player.class.getDeclaredFields()) if (x.getType() == GameProfile.class) f = x;
				f.setAccessible(true);
				f.set(p, new GameProfile(p.getUUID(), p.getGameProfile().name(), new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8)))))));
			} catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
			p.connection.send(new ClientboundPlayerInfoRemovePacket(List.of(p.getUUID())));
			p.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(List.of(p)));
			p.connection.send(new ClientboundRespawnPacket(p.createCommonSpawnInfo(p.level()), (byte) 3));
			p.onUpdateAbilities();
			p.connection.teleport(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
			q.getPlayerList().sendLevelInfo(p, p.level());
			q.getPlayerList().sendAllPlayerInfo(p);
		});
	}
	private static String etat(String... zones) {
		return c.computeOnClient(mc -> {
			StringBuilder s = new StringBuilder(Menus.ouvert() + " " + mc.mouseHandler.xpos() + "," + mc.mouseHandler.ypos() + " " + mc.mouseHandler.isMouseGrabbed());
			for (String z : zones) s.append(' ').append(Arrays.toString(Menus.milieu(z)));
			return s.toString();
		});
	}
	/** Il change de peau, menu ouvert : pas un tick sans lui, rien n'y bouge, rien n'est dit au serveur. */
	private static void change(String menu, String id, String photo, String... zones) {
		c.waitTicks(4); demande();
		int avant = c.computeOnClient(mc -> System.identityHashCode(mc.player));
		String e = etat(zones);
		peau(id);
		for (int i = 0; i < 30; i++) {
			c.waitTick();
			String f = etat(zones);
			vrai(f.equals(e), "la peau change, « " + menu + " » bouge au tick " + i + " : " + e + " puis " + f + " ; écran " + c.computeOnClient(mc -> String.valueOf(mc.gui.screen())) + " ; demandes " + demande());
			if (i < 4) c.takeScreenshot("garde-" + photo + "-tick" + i);
		}
		vrai(c.computeOnClient(mc -> System.identityHashCode(mc.player)) != avant, "le personnage n'a pas été renvoyé : l'essai ne prouve rien");
		vrai(c.computeOnClient(mc -> mc.player.connection.hasClientLoaded()), "le jeu attend toujours le monde");
		attendre("", "changer de peau ne dit rien au serveur");
		photo(photo + "-apres");
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.runOnClient(EssaiMenuApparence::ranger);
		peau("femme_3"); c.waitTicks(40);
		// 1. la peau change, le menu reste
		ordre(monde, "item replace entity @a armor.chest with diamond_chestplate");
		ouvrir("profil", garde("tenue_noble"));
		viser("tenue.tenue_lavelune", 0); c.getInput().scroll(-1); c.waitTicks(3);
		vrai(c.computeOnClient(mc -> Menus.milieu("tenue.chapeau_paille")) == null && c.computeOnClient(mc -> Menus.milieu("tenue.autre_12")) != null, "la liste ne défile pas");
		clic(c, "tenue.tenue_lavelune"); attendre("", "essayer ne demande rien"); c.waitTicks(10); photo("1-apercu-tenue-a-soi");
		clic(c, "porter"); attendre("{\"x\":\"tenue_lavelune\",\"v\":\"1\",\"a\":\"porter\",\"m\":\"profil\"}", "porter");
		change("profil", "lavelune__femme_3", "2-porter", "tenue.tenue_lavelune", "porter", "filtre.4", "tenue.autre_12");
		maj(garde("tenue_lavelune")); photo("3-portee");
		pause(600); clic(c, "porter"); attendre("{\"x\":\"tenue_lavelune\",\"v\":\"0\",\"a\":\"porter\",\"m\":\"profil\"}", "enlever");
		change("profil", "femme_3", "4-enlever", "tenue.tenue_lavelune", "porter");
		maj(garde("")); fermer("profil");
		ouvrir("apparence", donnees("apparence-tenues")); clic(c, "tenue.lavelune");
		change("apparence", "lavelune__femme_3", "5-tes-tenues", "tenue.lavelune", "principal"); fermer("apparence");
		ouvrir("apparence", donnees("apparence-vitrine2")); clic(c, "tenue.seve");
		change("apparence", "seve__femme_3", "6-vitrine", "tenue.seve", "principal"); fermer("apparence");
		ouvrir("compagnons", donnees("compagnons")); change("compagnons", "femme_3", "7-compagnons", "principal"); fermer("compagnons");

		// 2. mais un vrai départ, une vraie mort : le menu s'en va, et le dit
		ouvrir("profil", garde("")); ordre(monde, "execute in minecraft:the_nether run tp @a 0 90 0"); c.waitTicks(60);
		vrai(ouvert(c).isEmpty(), "un voyage laisse le menu ouvert"); attendre("{\"m\":\"profil\",\"a\":\"fermer\"}", "un voyage ferme le menu");
		ordre(monde, "execute in minecraft:overworld run tp @a 0.5 -60 0.5 0 0"); c.waitTicks(60);
		ouvrir("profil", garde("")); ordre(monde, "kill @a"); c.waitTicks(10);
		vrai(ouvert(c).isEmpty(), "une mort laisse le menu ouvert"); attendre("{\"m\":\"profil\",\"a\":\"fermer\"}", "une mort ferme le menu");
		c.runOnClient(mc -> mc.player.respawn()); c.waitTicks(40); vrai(c.computeOnClient(mc -> mc.gui.screen() == null && !mc.player.isDeadOrDying()), "il ne revient pas");
		ordre(monde, "gamerule minecraft:immediate_respawn true"); c.waitTicks(10);
		ouvrir("profil", garde("")); ordre(monde, "kill @a"); c.waitTicks(40);
		vrai(ouvert(c).isEmpty(), "une mort sans écran de mort laisse le menu ouvert"); attendre("{\"m\":\"profil\",\"a\":\"fermer\"}", "et le dit");
		ordre(monde, "gamerule minecraft:immediate_respawn false"); ordre(monde, "tp @a 0.5 -60 0.5 0 0"); c.waitTicks(20);

		// 3. l'aperçu d'une tenue à soi, dans « Tout » et « Tenues », et un clic à côté
		peau("noble__femme_3"); c.waitTicks(30);
		ouvrir("profil", garde("tenue_noble")); viser("tenue.masque_plongee", 0); photo("8-tout-sans-apercu");
		c.getInput().scroll(-1); c.waitTicks(2);
		clic(c, "tenue.tenue_lavelune"); c.waitTicks(8); photo("9-tout-apercu");
		c.getInput().setCursorPos(60, 540); c.waitTicks(2); c.getInput().pressMouse(0); c.waitTicks(4); photo("10-clic-a-cote"); vrai(ouvert(c).equals("profil"), "un clic à côté ferme");
		clic(c, "filtre.4"); clic(c, "tenue.tenue_lavelune"); c.waitTicks(8); photo("11-tenues-apercu");
		pause(400); clic(c, "tenue.tenue_lavelune"); pause(500); photo("12-repose"); attendre("", "regarder ne demande rien");

		// 4. le double-clic
		String porter = "{\"x\":\"tenue_lavelune\",\"v\":\"1\",\"a\":\"porter\",\"m\":\"profil\"}", enlever = porter.replace("\"1\"", "\"0\"");
		clic(c, "filtre.0"); viser("tenue.masque_plongee", 0); photo("13-indication"); EssaiMenus.tailles(c, "garde", "porter"); langue("en_us"); photo("13-anglais"); langue("fr_fr");
		viser("tenue.masque_plongee", 0); clics(1); attendre("", "un clic ne fait que choisir");
		pause(400); clics(1); attendre("", "deux clics lents ne portent rien"); pause(400);
		viser("tenue.masque_plongee", 0); c.getInput().pressMouse(0); viser("tenue.masque_plongee", 20); clics(1); attendre("", "deux clics loin l'un de l'autre"); pause(400);
		viser("tenue.masque_plongee", 0); c.getInput().pressMouse(0); c.getInput().scroll(-1); c.getInput().scroll(1); clics(1); attendre("", "un défilement entre les deux"); pause(400);
		viser("tenue.masque_plongee", 0); c.getInput().pressMouse(0); c.getInput().pressMouse(2); clics(1); attendre("", "un autre bouton entre les deux"); pause(400);
		photo("14-toujours-indiquee");
		viser("tenue.masque_plongee", 0); clics(3); attendre("{\"x\":\"masque_plongee\",\"v\":\"1\",\"a\":\"porter\",\"m\":\"profil\"}", "trois clics : porté une fois"); photo("15-double-porte");
		maj(garde("tenue_noble", "masque_plongee")); pause(600); deux("tenue.masque_plongee"); attendre("{\"x\":\"masque_plongee\",\"v\":\"0\",\"a\":\"porter\",\"m\":\"profil\"}", "double-clic : enlevé"); photo("16-double-enleve");
		pause(600); maj(garde("tenue_noble")); viser("tenue.baleine", 0); clics(4); attendre("", "pas à soi : rien"); photo("17-pas-a-soi");
		pause(600); viser("tenue.masque_plongee", 0); clics(2); demande(); clic(c, "porter"); attendre("", "le bouton se repose aussi"); pause(1700); photo("18-refus-du-serveur");      // sans réponse : l'affichage revient à ce qui est vrai
		clic(c, "filtre.4"); deux("tenue.tenue_lavelune"); attendre(porter, "double-clic sur une tenue");
		change("profil", "lavelune__femme_3", "19-double-tenue", "tenue.tenue_lavelune", "porter"); maj(garde("tenue_lavelune")); pause(600);
		deux("tenue.tenue_lavelune"); attendre(enlever, "double-clic : tenue enlevée"); fermer("profil");
		// tes tenues, la vitrine : jamais un achat
		ouvrir("apparence", donnees("apparence-tenues")); deux("tenue.lavelune"); attendre("{\"x\":\"lavelune\",\"m\":\"apparence\",\"a\":\"porter\"}", "tes tenues : double-clic"); pause(600);
		deux("tenue.nordique"); attendre("", "pas à soi"); pause(600); deux("tenue.noble"); attendre("{\"m\":\"apparence\",\"a\":\"enlever\"}", "celle qu'on porte : enlevée"); photo("20-tes-tenues"); fermer("apparence");
		ouvrir("apparence", donnees("apparence-vitrine")); deux("tenue.officier"); attendre("", "la vitrine : un double-clic n'achète jamais"); fermer("apparence");
		// les compagnons
		JsonObject co = donnees("compagnons");
		for (JsonElement x : co.getAsJsonArray("familiers")) x.getAsJsonObject().remove("dehors");
		ouvrir("compagnons", co); viser("case.grand_ara", 0); clics(1); attendre("", "choisir une monture"); photo("21-compagnons-indication"); EssaiMenus.tailles(c, "garde-compagnons", "principal"); langue("en_us"); photo("21-anglais"); langue("fr_fr"); viser("case.grand_ara", 0); pause(400);
		clics(3); attendre("{\"x\":\"grand_ara\",\"m\":\"compagnons\",\"a\":\"apparaitre\"}", "double-clic : la monture vient, une fois"); photo("22-compagnons-double"); pause(600);
		deux("case.renne_noel"); attendre("{\"m\":\"compagnons\",\"a\":\"ranger\"}", "double-clic : la monture rentre"); pause(600);
		deux("case.chameau"); attendre("", "une monture pas à soi"); pause(600);
		clic(c, "onglet.familiers"); deux("case.chat_sorcier"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"sortir\"}", "double-clic : le familier sort"); pause(600);
		dire(c, m, message(2, "compagnons", donnees("compagnons"))); deux("case.chat_sorcier"); attendre("{\"x\":\"chat_sorcier\",\"m\":\"compagnons\",\"a\":\"rentrer\"}", "double-clic : le familier rentre"); pause(600);
		viser("case.courge", 0); clics(2); attendre("", "un familier pas à soi"); fermer("compagnons");
	}
}
