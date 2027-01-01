package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;

import com.google.gson.JsonParser;
import fr.elyndra.client.Chat;
import fr.elyndra.client.ChatLignes;
import fr.elyndra.client.Interface;
import fr.elyndra.client.Serveur;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemStack;

import org.lwjgl.glfw.GLFW;

/** Le chat : onglets, canaux, pseudos, objets, signalement, tailles d'écran, module déplacé, anglais. Les lignes ont la forme de celles d'ElyndraCore (Canaux.ligne). */
final class EssaiMenuChat {
	private EssaiMenuChat() {}
	private static final List<String> dit = Collections.synchronizedList(new ArrayList<>()), general = Collections.synchronizedList(new ArrayList<>());
	private static final UUID KAEL = new UUID(1, 1), MIRA = new UUID(1, 2), ORSO = new UUID(1, 3);

	static void preparer() {
		ServerPlayNetworking.registerGlobalReceiver(Serveur.Parole.TYPE, (m, c) -> dit.add(new String(m.octets(), StandardCharsets.UTF_8)));
		net.fabricmc.fabric.api.message.v1.ServerMessageEvents.CHAT_MESSAGE.register((m, p, t) -> general.add(m.signedContent()));
	}

	private static MutableComponent ligne(String canal, int couleur, String titre, UUID u, String nom, Component texte, String fin) {
		return Component.empty().withStyle(s -> s.withColor(couleur).withInsertion("elyndra:c/" + canal + "/" + u + "/" + nom + fin)).append(titre).append(Component.literal(nom).withStyle(s -> s.withInsertion("elyndra:j/" + u + "/" + nom)))
			.append(Component.literal(" » ").withStyle(s -> s.withColor(0x7F8B97))).append(texte);
	}
	private static void parler(ClientGameTestContext ctx, TestSingleplayerContext monde, Component c) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.sendSystemMessage(c))); ctx.waitTicks(3); }
	private static void serveur(ClientGameTestContext ctx, TestSingleplayerContext monde, String json) { monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> ServerPlayNetworking.send(p, new Serveur.Parole(json.getBytes(StandardCharsets.UTF_8))))); ctx.waitTicks(3); }
	private static String etat(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> Chat.etat()); }
	private static void est(ClientGameTestContext ctx, String debut, String souci) { String e = etat(ctx); vrai(e.startsWith(debut), souci + " : " + e); }
	private static void vise(ClientGameTestContext ctx, double[] m) { double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale()); ctx.getInput().setCursorPos(m[0] * k, m[1] * k); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) { double[] m = ctx.computeOnClient(mc -> Chat.milieu(nom)); vrai(m != null, "pas de « " + nom + " » dans le chat"); vise(ctx, m); }
	private static void clic(ClientGameTestContext ctx, String nom) { survol(ctx, nom); ctx.getInput().pressMouse(0); ctx.waitTicks(4); }
	private static void pseudo(ClientGameTestContext ctx, String nom) { double[] m = ctx.computeOnClient(mc -> Chat.pseudo(nom)); vrai(m != null, "le pseudo " + nom + " n'est pas cliquable"); vise(ctx, m); ctx.getInput().pressMouse(0); ctx.waitTicks(4); }
	private static void ouvrir(ClientGameTestContext ctx) { ctx.getInput().pressKey(GLFW.GLFW_KEY_T); ctx.waitTicks(6); vrai(ctx.computeOnClient(mc -> mc.gui.screen() instanceof ChatScreen), "le chat ne s'ouvre pas"); }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(4); }
	private static void ecrire(ClientGameTestContext ctx, String s) { ctx.getInput().typeChars(s); ctx.waitTicks(4); }
	private static void recu(String voulu, String souci) { String d; synchronized (dit) { d = String.join(" ", dit); dit.clear(); } vrai(voulu.isEmpty() ? d.isEmpty() : JsonParser.parseString(d.isEmpty() ? "{}" : d).equals(JsonParser.parseString(voulu)), souci + " : " + d); }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		try {
			byte[] b = EssaiMenuChat.class.getResourceAsStream("/essai-notes.json").readAllBytes();
			var web = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
			web.createContext("/", x -> { x.sendResponseHeaders(200, b.length); try (var o = x.getResponseBody()) { o.write(b); } }); web.start();
			ctx.runOnClient(mc -> fr.elyndra.client.Patchnotes.essaiSite("http://127.0.0.1:" + web.getAddress().getPort())); ctx.waitFor(mc -> fr.elyndra.client.Patchnotes.notes() != null, 200);
			ecran(ctx, 1920, 1080, 3); ctx.setScreen(() -> new fr.elyndra.client.PatchnoteScreen(0)); ctx.waitTicks(15); ctx.takeScreenshot("note-1");
			ctx.getInput().setCursorPos(960, 640); for (int i = 2; i < 7; i++) { ctx.getInput().scroll(-8); ctx.waitTicks(12); ctx.takeScreenshot("note-" + i); }
			ctx.setScreen(() -> null); web.stop(0);
		} catch (java.io.IOException e) { throw new IllegalStateException(e); }
		if (true) return;
		reglages(ctx, .7, .55, .3, .6, .12);                                 // ceux que le launcher pose au départ (« Chat discret »)
		recu("{\"a\":\"salut\"}", "le mod ne se présente pas au chat");
		serveur(ctx, monde, "{\"e\":{\"g\":true,\"v\":\"Valombre\",\"p\":40,\"l\":false}}");
		ordre(monde, "give @a minecraft:diamond_sword[minecraft:custom_name={\"text\":\"Lame d'Azurine +9\",\"color\":\"#8FD8FF\",\"italic\":false},minecraft:lore=[{\"text\":\"Une lame froide comme l'aube.\",\"color\":\"gray\",\"italic\":false}]]");
		ordre(monde, "give @a minecraft:bread 12"); ordre(monde, "give @a minecraft:emerald 3"); ordre(monde, "item replace entity @a armor.chest with minecraft:diamond_chestplate");
		ctx.waitTicks(10);
		parler(ctx, monde, Component.literal("Bienvenue à Velika.").withStyle(s -> s.withColor(0xB9CBDB)));
		parler(ctx, monde, ligne("general", 0xFFFFFF, "", KAEL, "Kael", Component.literal("Quelqu'un pour la Forteresse ce soir ?"), ""));
		parler(ctx, monde, ligne("proche", 0xFFD9A0, "[Proche] ", ORSO, "Orso", Component.literal("Attention, il y a un gobelin derrière toi."), ""));
		parler(ctx, monde, ligne("groupe", 0x7FB8FF, "[Groupe] ", MIRA, "Mira", Component.literal("J'arrive, je répare mon armure."), ""));
		parler(ctx, monde, ligne("ville", 0x8FE08A, "[Ville] ", ORSO, "Orso", Component.literal("Le trésor est rangé, merci à tous."), ""));
		// l'objet montré, tel que le serveur l'écrit
		monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> {
			ItemStack s = p.getInventory().getItem(0);
			p.sendSystemMessage(ligne("commerce", 0xFFC65C, "[Commerce] ", KAEL, "Kael", Component.literal("Je vends ").append(Component.literal("[Lame d'Azurine +9]").withStyle(x -> x.withColor(0x8FD8FF).withHoverEvent(new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(s))))).append(", 12 000 pièces"), ""));
		}));
		ctx.waitTicks(4);
		parler(ctx, monde, ligne("prive", 0xFF9EDB, "[Privé] ", MIRA, "Mira", Component.literal("Tu peux m'attendre à la porte ?"), "/0"));
		est(ctx, "TOUT|GENERAL|Mira|1|1|true|Valombre|", "lignes reçues, chat fermé");
		ctx.takeScreenshot("chat-1-ferme");
		// ce que le jeu garde et ce qu'il montre : le même texte ; les lignes remplissent la place
		String garde = ctx.computeOnClient(mc -> String.join("|", ChatLignes.textes()));
		vrai(garde.contains("Kael » Quelqu'un pour la Forteresse ce soir ?") && garde.contains("[Lame d'Azurine +9]"), "texte des lignes : " + garde);

		ouvrir(ctx); est(ctx, "TOUT|GENERAL|Mira|0|0|", "ouvert : tout est lu"); ctx.takeScreenshot("chat-2-ouvert");
		// Tab fait le tour des canaux, la couleur suit
		for (String c : new String[] { "PROCHE", "GROUPE", "VILLE", "COMMERCE", "PRIVE", "GENERAL" }) { touche(ctx, GLFW.GLFW_KEY_TAB); est(ctx, "TOUT|" + c, "Tab"); ctx.takeScreenshot("chat-3-canal-" + c.toLowerCase()); }
		clic(ctx, "canal"); ctx.takeScreenshot("chat-4-choisir"); clic(ctx, "canal.groupe"); est(ctx, "TOUT|GROUPE", "choisir le groupe");
		recu("", "choisir un canal ne demande rien au serveur");
		ecrire(ctx, "On y va ?"); ctx.takeScreenshot("chat-4-ecrit"); touche(ctx, GLFW.GLFW_KEY_ENTER);
		recu("{\"a\":\"dire\",\"c\":\"groupe\",\"t\":\"On y va ?\"}", "un mot au groupe"); vrai(general.isEmpty(), "le mot du groupe est parti dans le chat du jeu : " + general);
		vrai(ctx.computeOnClient(mc -> mc.gui.screen() == null), "envoyer ferme le chat");
		// l'historique du jeu le retrouve
		ouvrir(ctx); touche(ctx, GLFW.GLFW_KEY_UP); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("On y va ?"), "la flèche ne retrouve pas le dernier message");
		touche(ctx, GLFW.GLFW_KEY_DOWN);
		// raccourcis écrits
		ecrire(ctx, "/vi "); est(ctx, "TOUT|VILLE", "« /vi » puis espace"); vrai(ctx.computeOnClient(mc -> Chat.champ()).isEmpty(), "le raccourci reste écrit");
		ecrire(ctx, "/gen "); est(ctx, "TOUT|GENERAL", "« /gen » puis espace");
		ecrire(ctx, "Bonsoir à tous"); touche(ctx, GLFW.GLFW_KEY_ENTER); ctx.waitTicks(5); recu("", "le Général ne passe pas par nos messages"); vrai(general.equals(List.of("Bonsoir à tous")), "le Général part par le chat du jeu : " + general); general.clear();
		ouvrir(ctx); ecrire(ctx, "/msg Orso "); est(ctx, "TOUT|PRIVE|Orso", "« /msg Orso »"); ecrire(ctx, "Tu dors ?"); touche(ctx, GLFW.GLFW_KEY_ENTER); recu("{\"a\":\"dire\",\"c\":\"prive\",\"q\":\"Orso\",\"t\":\"Tu dors ?\"}", "un mot privé"); vrai(general.isEmpty(), "le mot privé est parti dans le chat du jeu");
		// les commandes du jeu
		ouvrir(ctx); ecrire(ctx, "/hel"); ctx.waitTicks(6); ctx.takeScreenshot("chat-5-commande"); touche(ctx, GLFW.GLFW_KEY_TAB); ctx.waitTicks(3); String cmd = ctx.computeOnClient(mc -> Chat.champ()); vrai(cmd.equals("/help"), "Tab ne complète plus les commandes : " + cmd); est(ctx, "TOUT|PRIVE", "Tab dans une commande ne change pas de canal");
		ctx.takeScreenshot("chat-5-commande-tab"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); if (ctx.computeOnClient(mc -> mc.gui.screen() != null)) touche(ctx, GLFW.GLFW_KEY_ESCAPE);

		// onglets
		ouvrir(ctx); effacer(ctx); clic(ctx, "onglet.groupe"); est(ctx, "GROUPE|GROUPE", "l'onglet Groupe"); ctx.takeScreenshot("chat-6-onglet-groupe");
		vrai(ctx.computeOnClient(mc -> Chat.pseudo("Mira")) != null && ctx.computeOnClient(mc -> Chat.pseudo("Kael")) == null, "l'onglet Groupe montre autre chose que le groupe");
		parler(ctx, monde, ligne("prive", 0xFF9EDB, "[Privé] ", KAEL, "Kael", Component.literal("Encore à vendre ?"), "/0")); est(ctx, "GROUPE|GROUPE|Kael|1", "un mot privé pendant l'onglet Groupe"); ctx.takeScreenshot("chat-6-pastille");
		clic(ctx, "onglet.systeme"); est(ctx, "SYSTEME|GROUPE", "l'onglet Système ne change pas le canal"); ctx.takeScreenshot("chat-6-onglet-systeme"); vrai(ctx.computeOnClient(mc -> Chat.pseudo("Mira")) == null, "un joueur dans Système");
		clic(ctx, "onglet.prive"); est(ctx, "PRIVE|PRIVE|Kael|0", "l'onglet Privé"); ctx.takeScreenshot("chat-6-onglet-prive");
		clic(ctx, "onglet.tout");

		// un pseudo
		dit.clear(); pseudo(ctx, "Mira"); recu("{\"a\":\"qui\",\"u\":\"" + MIRA + "\"}", "cliquer un pseudo");
		serveur(ctx, monde, "{\"q\":{\"u\":\"" + MIRA + "\",\"n\":\"Mira\",\"la\":true,\"ami\":0,\"bloque\":false,\"avec\":false,\"mots\":true}}"); survol(ctx, "joueur.ami"); ctx.takeScreenshot("chat-7-joueur");
		clic(ctx, "joueur.ami"); recu("{\"a\":\"faire\",\"q\":\"ami\",\"u\":\"" + MIRA + "\"}", "ajouter en ami");
		serveur(ctx, monde, "{\"q\":{\"u\":\"" + MIRA + "\",\"n\":\"Mira\",\"la\":true,\"ami\":1,\"bloque\":false,\"avec\":true,\"mots\":true}}"); ctx.takeScreenshot("chat-7-deja-ami"); clic(ctx, "joueur.ami"); clic(ctx, "joueur.groupe"); recu("", "déjà ami, déjà dans le groupe : rien ne part");
		clic(ctx, "joueur.signaler"); recu("{\"a\":\"signaler\",\"u\":\"" + MIRA + "\",\"ok\":false}", "voir ce qui partirait");
		serveur(ctx, monde, "{\"s\":{\"u\":\"" + MIRA + "\",\"n\":\"Mira\",\"la\":true,\"ami\":1,\"bloque\":false,\"avec\":true,\"mots\":true,\"l\":[[false,\"Donne-moi ton mot de passe\"],[true,\"Non.\"],[false,\"Allez, c'est pour t'offrir un familier, promis, je te le rends tout de suite après et personne ne le saura\"]]}}");
		ctx.takeScreenshot("chat-8-signaler"); clic(ctx, "signaler.oui"); recu("{\"a\":\"signaler\",\"u\":\"" + MIRA + "\",\"ok\":true}", "envoyer à l'équipe");
		pseudo(ctx, "Orso"); dit.clear(); serveur(ctx, monde, "{\"q\":{\"u\":\"" + ORSO + "\",\"n\":\"Orso\",\"la\":true,\"ami\":0,\"bloque\":false,\"avec\":false,\"mots\":false}}"); clic(ctx, "joueur.message"); est(ctx, "TOUT|PRIVE|Orso", "message privé depuis le pseudo");

		// montrer un objet
		clic(ctx, "sac"); survol(ctx, "case.0"); ctx.takeScreenshot("chat-9-sac"); clic(ctx, "case.0"); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("[Lame d'Azurine +9] "), "l'objet n'est pas écrit : " + ctx.computeOnClient(mc -> Chat.champ()));
		ctx.getInput().holdKey(GLFW.GLFW_KEY_LEFT_SHIFT); clic(ctx, "case.38"); ctx.getInput().releaseKey(GLFW.GLFW_KEY_LEFT_SHIFT); touche(ctx, GLFW.GLFW_KEY_ESCAPE); ctx.takeScreenshot("chat-9-champ");
		touche(ctx, GLFW.GLFW_KEY_ENTER); String o; synchronized (dit) { o = String.join(" ", dit); dit.clear(); } vrai(o.contains("\"t\":\"[objet:0] [objet:38]\"") && !o.contains("Azurine"), "seuls des numéros de cases partent : " + o);
		ouvrir(ctx); double[] ob = ctx.computeOnClient(mc -> Chat.objet()); vrai(ob != null, "l'objet montré n'a pas de bulle"); vise(ctx, ob);
		ctx.waitTicks(6); ctx.takeScreenshot("chat-9-bulle");

		// badges, emojis, autres alphabets, gras, lien, longue ligne : la police du jeu là où la nôtre ne sait pas
		touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		parler(ctx, monde, Component.literal("Gras ").withStyle(s -> s.withBold(true)).append(Component.literal("★ ❤ ☺ ").withStyle(s -> s.withBold(false).withColor(0xFFD66E))).append(Component.literal("Привет 日本 ").withStyle(s -> s.withBold(false))).append(Component.literal("Œuvre à 12 €, « ça va » ? ").withStyle(s -> s.withBold(false))).append(Component.literal("souligné").withStyle(s -> s.withBold(false).withUnderlined(true).withClickEvent(new net.minecraft.network.chat.ClickEvent.SuggestCommand("/aide")))));
		parler(ctx, monde, ligne("groupe", 0x7FB8FF, "[Groupe] ", MIRA, "Mira", Component.literal("Une phrase assez longue pour passer à la ligne au moins une fois, avec des mots de toutes les tailles, jusqu'au bout du panneau."), ""));
		vrai(ctx.computeOnClient(mc -> ChatLignes.remplie()) > .8, "les lignes n'utilisent pas la largeur : " + ctx.computeOnClient(mc -> ChatLignes.remplie()));
		ouvrir(ctx); ctx.takeScreenshot("chat-9-ecritures"); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		// grades : une étiquette et des signes, comme ChatRangs les écrit ; emojis reçus
		parler(ctx, monde, grades(KAEL, "HedaLexa", "La maj devrait sortir aujourd'hui si tout se passe bien 🙂", 0xE000, "Divinité", 0xF4C443, 0xE002, "Manager", 0x9370DB, 0xE01E, "Archonte", 0xC8763A));
		parler(ctx, monde, grades(ORSO, "Sushishi47", "ok, il y aura juste un reboot ? 👍❤\uFE0F", 0xE013, "Magus", 0x6F9BFF));
		parler(ctx, monde, grades(MIRA, "Mira", "Trop bien 🔥🔥", 0xE001, "Fondateur", 0xFF69B4, 0xE01A, "Flamme vive", 0xFF8A3D));
		parler(ctx, monde, grades(MIRA, "Orso", "Salut 😃", 0xE010, "Novice", 0xA7AFBC)); parler(ctx, monde, grades(MIRA, "Lune", "Bonsoir", 0xE005, "Alpha", 0x6BE39A, 0xE003, "Admin", 0xE0383E, 0xE016, "Oracle", 0xFFD66E));
		ctx.takeScreenshot("chat-18-grades-ferme"); ouvrir(ctx); effacer(ctx); ctx.takeScreenshot("chat-18-grades");
		String ecrits = ctx.computeOnClient(mc -> String.join("|", ChatLignes.textes())); vrai(ecrits.contains("Manager") && !ecrits.contains("Archonte") && ecrits.contains("Flamme\u00a0vive") == false && ecrits.contains("Fondateur"), "une seule étiquette par joueur : " + ecrits);
		clic(ctx, "canal"); clic(ctx, "canal.general"); clic(ctx, "emojis"); survol(ctx, "emoji.coeur"); ctx.takeScreenshot("chat-19-emojis"); clic(ctx, "emoji.coeur"); clic(ctx, "emoji.feu"); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("❤🔥"), "emojis choisis : " + ctx.computeOnClient(mc -> Chat.champ()));
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); ecrire(ctx, " ça marche :) super 10:30 http://a.fr :D"); ctx.takeScreenshot("chat-19-champ"); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("❤🔥 ça marche 🙂 super 10:30 http://a.fr :D"), "raccourcis : " + ctx.computeOnClient(mc -> Chat.champ()));
		general.clear(); touche(ctx, GLFW.GLFW_KEY_ENTER); ctx.waitTicks(5); vrai(general.equals(List.of("❤🔥 ça marche 🙂 super 10:30 http://a.fr 😃")), "ce qui part : " + general); general.clear();
		ouvrir(ctx); ecrire(ctx, "<3"); touche(ctx, GLFW.GLFW_KEY_ENTER); ctx.waitTicks(5); vrai(general.equals(List.of("❤")), "« <3 » : " + general); general.clear();
		// « @Pseudo » : proposé, écrit, montré, et un son pour celui qu'on tague
		ctx.runOnClient(mc -> Chat.essaiJoueurs(java.util.Map.of(KAEL, "HedaLexa", ORSO, "Helios", MIRA, "Mira")));
		ouvrir(ctx); ecrire(ctx, "Salut @he"); ctx.takeScreenshot("chat-20-tag-choix"); touche(ctx, GLFW.GLFW_KEY_DOWN); touche(ctx, GLFW.GLFW_KEY_UP); touche(ctx, GLFW.GLFW_KEY_TAB); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("Salut @HedaLexa "), "Tab : " + ctx.computeOnClient(mc -> Chat.champ()));
		ecrire(ctx, "et @mir"); touche(ctx, GLFW.GLFW_KEY_ENTER); vrai(ctx.computeOnClient(mc -> Chat.champ()).equals("Salut @HedaLexa et @Mira "), "Entrée : " + ctx.computeOnClient(mc -> Chat.champ()));
		ecrire(ctx, "contact@mira.fr @hel"); clic(ctx, "nom.Helios"); touche(ctx, GLFW.GLFW_KEY_ENTER); ctx.waitTicks(5); vrai(general.equals(List.of("Salut @HedaLexa et @Mira contact@mira.fr @Helios")), "tags envoyés : " + general); general.clear();
		ouvrir(ctx); ecrire(ctx, "@Mira"); touche(ctx, GLFW.GLFW_KEY_ENTER); ctx.waitTicks(5); vrai(general.equals(List.of("@Mira")), "pseudo déjà entier, Entrée envoie : " + general); general.clear();
		String moi = ctx.computeOnClient(mc -> mc.player.getGameProfile().name()); int appels = ctx.computeOnClient(mc -> Chat.appelsRecus());
		parler(ctx, monde, grades(KAEL, "HedaLexa", "@" + moi + " tu viens au donjon avec @Helios ? 🔥", 0xE002, "Manager", 0x9370DB)); parler(ctx, monde, grades(ORSO, "Helios", "J'arrive @HedaLexa, @Inconnu aussi", 0xE013, "Magus", 0x6F9BFF));
		vrai(ctx.computeOnClient(mc -> Chat.appelsRecus()) == appels + 1, "un seul appel attendu"); ctx.takeScreenshot("chat-20-tag-ferme");
		ouvrir(ctx); ctx.takeScreenshot("chat-20-tag-ouvert"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); ctx.runOnClient(mc -> Chat.essaiJoueurs(java.util.Map.of()));
		for (int[] t : new int[][] { { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 4 } }) { ecran(ctx, t[0], t[1], t[2]); ouvrir(ctx); clic(ctx, "emojis"); ctx.takeScreenshot("chat-19-emojis-" + t[0]); touche(ctx, GLFW.GLFW_KEY_ESCAPE); touche(ctx, GLFW.GLFW_KEY_ESCAPE); }
		ecran(ctx, 1920, 1080, 4);
		// dehors, ciel clair et neige, chat fermé
		ordre(monde, "time set 6000"); ordre(monde, "fill -20 90 -20 20 90 40 minecraft:snow_block"); ordre(monde, "tp @a 0.5 91 0.5 0 -8"); ctx.waitTicks(40);
		for (int v = 0; v < 2; v++) {
			parler(ctx, monde, Component.literal("Bienvenue à Velika.").withStyle(s -> s.withColor(0xB9CBDB)));
			parler(ctx, monde, ligne("general", 0xFFFFFF, "", KAEL, "Kael", Component.literal("Quelqu'un pour la Forteresse ce soir ?"), ""));
			parler(ctx, monde, ligne("commerce", 0xFFC65C, "[Commerce] ", KAEL, "Kael", Component.literal("Je vends douze émeraudes"), "")); parler(ctx, monde, ligne("ville", 0x8FE08A, "[Ville] ", ORSO, "Orso", Component.literal("Le trésor est rangé, merci à tous."), ""));
			parler(ctx, monde, ligne("prive", 0xFF9EDB, "[Privé] ", MIRA, "Mira", Component.literal("Tu peux m'attendre à la porte ?"), "/0"));
			ctx.waitTicks(4); ctx.takeScreenshot(v == 0 ? "chat-16-ciel" : "chat-16-neige");
			if (v == 0) { ouvrir(ctx); ctx.takeScreenshot("chat-16-ciel-ouvert"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); ordre(monde, "tp @a 0.5 91 0.5 0 60"); ctx.waitTicks(10); }
		}
		ordre(monde, "time set 13000"); ordre(monde, "tp @a 0.5 -60 0.5 0 0"); ctx.waitTicks(20);
		// le temps d'une image, dix lignes à l'écran : avec notre écriture, puis avec le chat du jeu
		for (int i = 0; i < 14; i++) { int n = i; monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.sendSystemMessage(ligne("groupe", 0x7FB8FF, "[Groupe] ", MIRA, "Mira", Component.literal("Dix lignes pour mesurer " + n), "")))); }
		ctx.waitTicks(5); ouvrir(ctx);
		double[][] banc = new double[4][];
		for (int r = 0; r < 2; r++) for (int k = 0; k < 2; k++) { boolean nous = k == 0; ctx.runOnClient(mc -> { Interface.optionEssai("tchat", 0, nous); mc.gui.hud.getChat().rescaleChat(); }); ctx.waitTicks(3); banc[r * 2 + k] = ctx.computeOnClient(mc -> ChatLignes.banc(3000, true)); }
		fr.elyndra.client.ElyndraClient.LOG.info("[Banc chat] nous {} us, {} textes ; jeu {} us, {} textes ; nous {} us ; jeu {} us", banc[0][0], banc[0][1], banc[1][0], banc[1][1], banc[2][0], banc[3][0]);
		ctx.runOnClient(mc -> { Interface.remettre(); mc.gui.hud.getChat().rescaleChat(); }); touche(ctx, GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3); ouvrir(ctx);

		// bloqué : ses lignes disparaissent, les anciennes aussi, et reviennent si on le débloque
		String tout = ctx.computeOnClient(mc -> String.join("|", ChatLignes.textes())); vrai(tout.contains("Kael"), "Kael devrait être là : " + tout);
		serveur(ctx, monde, "{\"b\":[\"" + KAEL + "\"]}"); tout = ctx.computeOnClient(mc -> String.join("|", ChatLignes.textes())); vrai(!tout.contains("Kael") && tout.contains("Mira"), "un bloqué se lit encore : " + tout);
		serveur(ctx, monde, "{\"b\":[]}"); vrai(ctx.computeOnClient(mc -> String.join("|", ChatLignes.textes())).contains("Kael"), "débloqué, ses lignes reviennent");
		// gelé : un seul canal, quoi qu'on fasse ; au dégel, Général
		effacer(ctx); dit.clear(); serveur(ctx, monde, "{\"e\":{\"g\":true,\"v\":\"Valombre\",\"p\":40,\"l\":true,\"z\":true}}"); est(ctx, "TOUT|EQUIPE", "gelé : canal Équipe");
		touche(ctx, GLFW.GLFW_KEY_TAB); est(ctx, "TOUT|EQUIPE", "gelé : Tab"); clic(ctx, "onglet.groupe"); est(ctx, "GROUPE|EQUIPE", "gelé : onglet Groupe"); clic(ctx, "onglet.tout"); ecrire(ctx, "/g "); est(ctx, "TOUT|EQUIPE", "gelé : /g"); effacer(ctx); ecrire(ctx, "/msg Kael "); est(ctx, "TOUT|EQUIPE", "gelé : /msg"); effacer(ctx);
		parler(ctx, monde, ligne("equipe", 0x9FE4FF, "[Équipe] ", KAEL, "Kael", Component.literal("Bonjour, peux-tu nous montrer tes mods ?"), "")); clic(ctx, "canal"); ctx.takeScreenshot("chat-17-gele"); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		ecrire(ctx, "Je n'ai rien fait"); touche(ctx, GLFW.GLFW_KEY_ENTER); recu("{\"a\":\"dire\",\"c\":\"equipe\",\"t\":\"Je n'ai rien fait\"}", "gelé : à l'équipe"); vrai(general.isEmpty(), "gelé : parti dans le Général");
		serveur(ctx, monde, "{\"e\":{\"g\":true,\"v\":\"Valombre\",\"p\":40,\"l\":true,\"z\":false,\"f\":[\"Orso\"]}}"); est(ctx, "TOUT|GENERAL", "dégelé : Général");
		// de l'autre côté : un membre de l'équipe répond depuis le pseudo
		parler(ctx, monde, ligne("equipe", 0x9FE4FF, "[Gelé] ", ORSO, "Orso", Component.literal("Pourquoi je ne bouge plus ?"), "")); ouvrir(ctx); pseudo(ctx, "Orso"); dit.clear(); ctx.takeScreenshot("chat-17-equipe"); clic(ctx, "joueur.repondre"); est(ctx, "TOUT|EQUIPE", "répondre à un gelé"); ecrire(ctx, "On arrive"); ctx.takeScreenshot("chat-17-equipe-reponse"); touche(ctx, GLFW.GLFW_KEY_ENTER); recu("{\"a\":\"dire\",\"c\":\"equipe\",\"q\":\"Orso\",\"t\":\"On arrive\"}", "réponse de l'équipe");
		serveur(ctx, monde, "{\"e\":{\"g\":true,\"v\":\"Valombre\",\"p\":40,\"l\":false}}"); est(ctx, "TOUT|GENERAL", "plus personne de gelé"); ouvrir(ctx);

		// plus de groupe : on ne parle pas dans le vide sans le savoir
		effacer(ctx); clic(ctx, "canal"); clic(ctx, "canal.groupe"); serveur(ctx, monde, "{\"e\":{\"g\":false,\"v\":\"\",\"p\":40,\"l\":true}}"); est(ctx, "TOUT|GENERAL", "groupe quitté"); clic(ctx, "canal"); ctx.takeScreenshot("chat-10-sans-groupe"); clic(ctx, "canal.ville"); est(ctx, "TOUT|GENERAL", "pas de ville"); ctx.takeScreenshot("chat-10-refus");
		serveur(ctx, monde, "{\"e\":{\"g\":true,\"v\":\"Valombre\",\"p\":40,\"l\":true}}"); clic(ctx, "canal"); clic(ctx, "canal.ville"); ctx.takeScreenshot("chat-10-lecture-equipe");
		serveur(ctx, monde, "{\"m\":\"Doucement, attends un peu avant d'écrire ici.\"}"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); ctx.takeScreenshot("chat-10-refus-ferme");

		// défiler
		for (int i = 0; i < 30; i++) { int n = i; monde.getServer().runOnServer(q -> q.getPlayerList().getPlayers().forEach(p -> p.sendSystemMessage(ligne("general", 0xFFFFFF, "", KAEL, "Kael", Component.literal("Ligne numéro " + n), "")))); }
		ctx.waitTicks(5); ouvrir(ctx); ctx.getInput().scroll(1); ctx.waitTicks(3); ctx.takeScreenshot("chat-11-defile"); ctx.getInput().scroll(-5); ctx.waitTicks(3);

		// les autres tailles, chaque panneau compris
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 } }) {
			ecran(ctx, t[0], t[1], t[2]); ctx.waitTicks(6); clic(ctx, "canal"); ctx.takeScreenshot("chat-t-" + t[0] + "-canaux"); clic(ctx, "sac"); if (ctx.computeOnClient(mc -> Chat.milieu("besace")) == null) clic(ctx, "sac"); ctx.takeScreenshot("chat-t-" + t[0] + "-sac");
			for (String z : new String[] { "onglet.tout", "onglet.systeme", "canal", "sac", "besace" }) { double[] m = ctx.computeOnClient(mc -> Chat.milieu(z)); vrai(m != null && m[0] > 0 && m[1] > 0 && m[0] * t[2] < t[0] && m[1] * t[2] < t[1], "« " + z + " » sort de l'écran en " + t[0]); }
			touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		}
		ecran(ctx, 1920, 1080, 4); ctx.waitTicks(6);
		touche(ctx, GLFW.GLFW_KEY_ESCAPE);

		// déplacé et agrandi : tout suit, clics compris
		for (Object[] r : new Object[][] { { 250.0, 0.0, 80 }, { 0.0, 60.0, 130 } }) {
			ctx.runOnClient(mc -> Interface.bouger("tchat", (double) r[0], (double) r[1], (int) r[2])); ouvrir(ctx); clic(ctx, "onglet.groupe"); est(ctx, "GROUPE|", "un onglet, chat déplacé"); clic(ctx, "onglet.tout"); pseudo(ctx, "Kael"); vrai(ctx.computeOnClient(mc -> Chat.milieu("joueur.profil")) != null, "pseudo, chat déplacé"); ctx.takeScreenshot("chat-12-deplace-" + r[2]); touche(ctx, GLFW.GLFW_KEY_ESCAPE); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		}
		ctx.runOnClient(mc -> Interface.remettre());

		// réglages du jeu : petit et étroit ; très opaque
		reglages(ctx, 1, 1, .4375, 1, .5); ouvrir(ctx); ctx.takeScreenshot("chat-13-origine"); clic(ctx, "canal"); clic(ctx, "canal.commerce"); clic(ctx, "sac"); ctx.takeScreenshot("chat-13-origine-sac"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		reglages(ctx, .5, .3, .3, .5, 1); ouvrir(ctx); ctx.takeScreenshot("chat-13-petit"); pseudo(ctx, "Kael"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		reglages(ctx, .7, .55, .3, .6, .12);

		// anglais ; messages abîmés ; chat du jeu si le joueur préfère
		langue(ctx, "en_us"); ouvrir(ctx); clic(ctx, "canal"); ctx.takeScreenshot("chat-14-anglais"); touche(ctx, GLFW.GLFW_KEY_ESCAPE); touche(ctx, GLFW.GLFW_KEY_ESCAPE); langue(ctx, "fr_fr");
		int avant = ctx.computeOnClient(mc -> Chat.ignores()); String sain = etat(ctx);
		for (String s : new String[] { "", "[]", "{", "{\"e\":{}}", "{\"e\":{\"g\":true}}", "{\"q\":{\"n\":\"<b>\"}}", "{\"s\":3}", "[".repeat(20000) }) serveur(ctx, monde, s);
		vrai(ctx.computeOnClient(mc -> Chat.ignores()) == avant + 8 && etat(ctx).equals(sain), "un message abîmé est passé");
		parler(ctx, monde, Component.literal("fausse marque").withStyle(s -> s.withInsertion("elyndra:c/groupe/pas-un-id/Kael")));
		ctx.runOnClient(mc -> Interface.optionEssai("tchat", 0, false)); ouvrir(ctx); vrai(ctx.computeOnClient(mc -> mc.gui.screen().getClass() == ChatScreen.class), "le chat du jeu doit revenir"); ctx.takeScreenshot("chat-15-du-jeu"); touche(ctx, GLFW.GLFW_KEY_ESCAPE);
		ctx.runOnClient(mc -> Interface.remettre());
		dit.clear();
		reglages(ctx, 1, 1, .4375, 1, .5);
	}
	private static void reglages(ClientGameTestContext ctx, double taille, double large, double ferme, double ouvert, double fond) { ctx.runOnClient(mc -> { mc.options.chatScale().set(taille); mc.options.chatWidth().set(large); mc.options.chatHeightUnfocused().set(ferme); mc.options.chatHeightFocused().set(ouvert); mc.options.textBackgroundOpacity().set(fond); mc.gui.hud.getChat().rescaleChat(); }); ctx.waitTicks(3); }
	/** grades : code, nom, couleur… */
	private static MutableComponent grades(UUID u, String nom, String texte, Object... l) {
		MutableComponent r = Component.empty().withStyle(s -> s.withInsertion("elyndra:c/general/" + u + "/" + nom));
		var police = new net.minecraft.network.chat.FontDescription.Resource(net.minecraft.resources.Identifier.fromNamespaceAndPath("elyndra", "rangs"));
		for (int i = 0; i < l.length; i += 3) {
			String n = (String) l[i + 1]; int c = (int) l[i + 2];
			r.append(Component.literal(Character.toString((int) l[i])).withStyle(s -> s.withColor(0xFFFFFF).withFont(police).withHoverEvent(new HoverEvent.ShowText(Component.literal(n).withStyle(x -> x.withColor(c)))))).append(Component.literal(" ").withStyle(s -> s.withFont(police)));
		}
		return r.append(Component.literal(nom).withStyle(s -> s.withInsertion("elyndra:j/" + u + "/" + nom))).append(Component.literal(" » ").withStyle(s -> s.withColor(0x555555))).append(Component.literal(texte));
	}
	private static void effacer(ClientGameTestContext ctx) { for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> Chat.champ()).isEmpty(); i++) ctx.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE); ctx.waitTicks(3); }
	private static void langue(ClientGameTestContext ctx, String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(6); }
}
