package fr.elyndra.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod Elyndra (côté joueur seulement) : écrans de chargement et de connexion, pack du serveur gardé, notes de mise à jour.
 * - touche N (modifiable dans Options > Commandes > Elyndra) ou commande /patchnote ;
 * - à l'arrivée sur Elyndra, la note la plus récente s'ouvre une fois si elle n'a pas encore été lue.
 * - touche J : le suivi des quêtes sort de l'écran et revient (Panneau) ; Alt gauche tenu : la souris, pour cliquer sur l'interface (SourisLibre).
 * - inventaire et établi : aux couleurs d'Elyndra (Habillage), avec tous les crafts à côté (Crafts, fiches lues sur le site par CraftsDonnees).
 * - coffres et sac : bouton « Trier » (touche B), rangés par le serveur (Coffre).
 * - bulles des objets façon TERA (Bulles, BullesDonnees).
 * - touche M : la carte du monde (CarteEcran) ; en haut à droite, la minicarte, et la carte transparente avec la touche V (Minicarte).
 * - fête des votes : la barre du serveur et le dragon du logo (Votes, Dragon), ses bruits (Sons), les feux d'artifice dans le monde (FeuxMonde).
 * - demandes et nouvelles à droite de l'écran (Notifs) : Y accepter, U refuser, K la cloche (EcranCloche).
 * - les bannières quand un joueur obtient un légendaire, ou réussit une première sur Elyndra (Annonces).
 * - touche I : les activités (EcranActivites), et leur bouton à côté de la cloche.
 * - le groupe en haut à gauche (Groupe).
 * La fenêtre s'ouvre sur l'écran choisi dans le launcher (EcranJeu).
 * Le serveur de jeu reçoit la version du mod à l'entrée (ReponseServeurMixin), et les cases du sac à ranger dans l'établi quand on clique sur le bouton (Serveur). Les notes viennent du site (launcher.php?quoi=patchnotes).
 */
public class ElyndraClient implements ClientModInitializer {
	public static final String MOD = "elyndra";
	public static final Logger LOG = LoggerFactory.getLogger("Elyndra");

	private static KeyMapping touche, quetes;
	private static int compte;
	private static boolean ouvrir;
	private static long rejointA = -1;
	private static boolean proposee;
	private static final long GUET = 120_000;                             // une note sortie pendant qu'on joue s'ouvre dans les deux minutes environ
	private static long guetA;
	private static int calme;                                             // depuis combien de ticks rien ne l'empêche de lire

	@Override
	public void onInitializeClient() {
		KeyMapping.Category categorie = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD, MOD));
		touche = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.patchnote", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, categorie));
		quetes = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.quetes", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, categorie));
		Panneau.touche(quetes);
		SourisLibre.touche(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.souris", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, categorie)));
		// U sert deux fois, jamais en même temps : refuser une demande en jeu, ou « à quoi ça sert » dans un sac ouvert
		KeyMapping non = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.usage", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_U, categorie));
		Crafts.touches(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.recette", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, categorie)), non);
		Notifs.touches(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.accepter", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Y, categorie)), non,
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.cloche", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, categorie)));
		Raccourcis.touches(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.montures", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.profil", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.amis", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.ville", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.derniere", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.retour", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, categorie)));
		Coffre.touche(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.trier", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, categorie)));
		Minicarte.touches(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.carte", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, categorie)),
			KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.carte_transparente", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, categorie)));
		EcranActivites.touche(KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.activites", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, categorie)));      // O est prise : le jeu y ouvre sa liste d'amis
		Coffre.preparer();
		Bulles.preparer();
		Crafts.preparer();
		EcranMenu.ecouter();
		Serveur.preparer();
		Sorts.preparer();
		Habits.preparer();
		Vitrine3D.preparer();
		Ombre.preparer();
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, Panneau::autour);
		HudElementRegistry.attachElementBefore(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "minicarte"), Minicarte::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "votes"), Votes::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "notifs"), Notifs::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, Identifier.fromNamespaceAndPath(MOD, "annonces"), Annonces::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "succes"), Obtention::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "groupe"), Groupe::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "rencontre"), Rencontre::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.SCOREBOARD, Identifier.fromNamespaceAndPath(MOD, "raccourcis"), Raccourcis::dessiner);
		HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(MOD, "chat"), Chat::dessiner);
		HudElementRegistry.replaceElement(VanillaHudElements.MOB_EFFECTS, Minicarte::effets);
		HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, Identifier.fromNamespaceAndPath(MOD, "cible"), Combat::cible);
		HudElementRegistry.replaceElement(VanillaHudElements.HOTBAR, jeu -> (g, d) -> { if (Combat.la()) Combat.bas(g, d); else jeu.extractRenderState(g, d); });
		for (Identifier e : new Identifier[] { VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP })
			HudElementRegistry.replaceElement(e, jeu -> (g, d) -> { if (!Combat.la()) jeu.extractRenderState(g, d); });
		// Pendant la cinématique de la fête des votes, l'interface du jeu s'efface (le tchat reste)
		for (Identifier e : new Identifier[] { VanillaHudElements.CROSSHAIR, VanillaHudElements.HOTBAR, VanillaHudElements.ARMOR_BAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.MOUNT_HEALTH,
			VanillaHudElements.INFO_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.HELD_ITEM_TOOLTIP, VanillaHudElements.MOB_EFFECTS, VanillaHudElements.BOSS_BAR, VanillaHudElements.SCOREBOARD, VanillaHudElements.OVERLAY_MESSAGE })
			HudElementRegistry.replaceElement(e, jeu -> (g, d) -> { if (Cinematique.bandes() < .3 && !EcranDialogue.la()) jeu.extractRenderState(g, d); });
		// Pendant une conversation, on ne voit que celui qui parle
		for (Identifier e : new Identifier[] { VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(MOD, "chat"), Identifier.fromNamespaceAndPath(MOD, "minicarte"), Identifier.fromNamespaceAndPath(MOD, "groupe"), Identifier.fromNamespaceAndPath(MOD, "rencontre"), Identifier.fromNamespaceAndPath(MOD, "raccourcis"), Identifier.fromNamespaceAndPath(MOD, "notifs") })
			HudElementRegistry.replaceElement(e, a -> (g, d) -> { if (!EcranDialogue.la()) a.extractRenderState(g, d); });
		// Le médaillon et la faim sont plus hauts que l'ancienne barre : le tchat leur laisse la place (ouvert, il est à la sienne : on y clique)
		for (Identifier e : new Identifier[] { VanillaHudElements.CHAT, Identifier.fromNamespaceAndPath(MOD, "chat") }) HudElementRegistry.replaceElement(e, a -> (g, d) -> {
			boolean haut = Combat.la() && !Interface.ailleurs("tchat") && !(Minecraft.getInstance().gui.screen() instanceof ChatScreen);
			if (haut) { g.pose().pushMatrix(); g.pose().translate(0, -12); }
			a.extractRenderState(g, d);
			if (haut) g.pose().popMatrix();
		});
		Interface.preparer();                                               // en dernier : c'est lui qui déplace tout ce qui précède
		// Tchat ouvert : la souris est déjà là, la languette se clique aussi
		ScreenEvents.AFTER_INIT.register((mc, ecran, l, h) -> {
			if (ecran instanceof ChatScreen) ScreenMouseEvents.allowMouseClick(ecran).register((e, clic) -> clic.button() != 0 || e instanceof EcranChat c && c.dessus(clic.x(), clic.y()) || !SourisLibre.cliquer(mc, clic.x(), clic.y()));
		});

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, contexte) ->
			dispatcher.register(ClientCommands.literal("patchnote").executes(c -> { ouvrir = true; return 1; })));

		ClientPlayConnectionEvents.JOIN.register((connexion, envoi, mc) -> {
			proposee = false;
			Panneau.oublier();
			CarteDonnees.arriver(surElyndra(mc));
			rejointA = surElyndra(mc) ? System.currentTimeMillis() : -1;
			guetA = System.currentTimeMillis() + GUET / 2 + (long) (Math.random() * GUET);      // pas tous les joueurs à la même seconde
			if (rejointA > 0) { Patchnotes.charger(); CraftsDonnees.charger(); }
		});
		ClientPlayConnectionEvents.DISCONNECT.register((connexion, mc) -> { rejointA = -1; Panneau.oublier(); Votes.partir(); Notifs.oublier(); Annonces.oublier(); Obtention.oublier(); Groupe.oublier(); Rencontre.oublier(); Raccourcis.oublier(); EcranDialogue.oublier(); Combat.oublier(); Sorts.oublier(); Menus.oublier(); Chat.oublier(); Echange.oublier(); Cinematique.oublier(); Serveur.oublier(); CarteDonnees.partir(); });
		ClientTickEvents.END_CLIENT_TICK.register(ElyndraClient::tic);
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> { EcranJeu.agrandir(mc.getWindow().handle(), mc.getWindow().isFullscreen()); libererTouches(mc); });
	}

	/**
	 * Iris prend I (ses packs de shaders) et K (shaders allumés ou non), comme nos Activités et notre cloche : un appui faisait les deux.
	 * On lui retire la touche seulement si elle est restée celle d'origine et qu'une des nôtres s'en sert ; un choix du joueur n'est jamais touché.
	 * Les shaders restent dans Options, Graphismes.
	 */
	public static int libererTouches(Minecraft mc) {
		int n = 0;
		for (String nom : new String[] { "iris.keybind.shaderPackSelection", "iris.keybind.toggleShaders" }) {
			KeyMapping k = KeyMapping.get(nom);
			if (k == null || k.isUnbound() || !k.isDefault()) continue;
			for (KeyMapping a : mc.options.keyMappings) if (a.getName().startsWith("key.elyndra.") && !a.isUnbound() && a.same(k)) { k.setKey(InputConstants.UNKNOWN); n++; break; }
		}
		if (n > 0) { KeyMapping.resetMapping(); mc.options.save(); LOG.info("[Touches] {} touche(s) d'Iris libérée(s)", n); }
		return n;
	}

	private static void tic(Minecraft mc) {
		while (touche.consumeClick()) ouvrir = true;
		while (quetes.consumeClick()) Panneau.basculer();
		if (mc.player != null) { Menus.tic(); Chat.tic(); }
		if (++compte % 10 == 0) Panneau.surveiller(mc);
		Minicarte.tic(mc);
		FeuxMonde.tic(mc);
		Cinematique.tic(mc);
		SourisLibre.tic(mc);
		Notifs.tic(mc);
		Raccourcis.tic(mc);
		EcranActivites.tic(mc);
		if (mc.gui.screen() != null) return;
		if (ouvrir) {
			ouvrir = false;
			mc.gui.setScreen(new PatchnoteScreen(0));
			return;
		}
		// À l'arrivée sur Elyndra : la dernière note, une seule fois, si elle est nouvelle pour ce joueur
		if (rejointA > 0 && !proposee && mc.player != null && System.currentTimeMillis() - rejointA > 4000) {
			List<Patchnotes.Note> notes = Patchnotes.notes();
			if (notes != null) {
				proposee = true;
				if (!notes.isEmpty() && notes.get(0).id() > Patchnotes.dernierVu()) mc.gui.setScreen(new PatchnoteScreen(0));
			} else if (!Patchnotes.enCours() && System.currentTimeMillis() - rejointA > 30000) {
				proposee = true;
			}
		}
		// Une note qui sort pendant qu'il joue : elle s'ouvre toute seule, mais jamais en combat, en donjon, en chute, en vol ou pendant la fête des votes
		if (rejointA > 0 && proposee && mc.player != null) {
			long t = System.currentTimeMillis();
			if (t > guetA) { guetA = t + GUET; Patchnotes.guetter(); }
			List<Patchnotes.Note> notes = Patchnotes.notes();
			if (compte % 40 == 0) neuve = notes != null && !notes.isEmpty() && notes.get(0).id() > Patchnotes.dernierVu();
			if (!neuve) { calme = 0; return; }
			calme = compte % 10 == 0 && !Cinematique.tranquille(mc) || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown() ? 0 : calme + 1;
			if (calme > 40) { calme = 0; neuve = false; Patchnotes.marquerVu(notes.get(0).id()); mc.gui.setScreen(new PatchnoteScreen(0)); }      // lue dès maintenant : fermée d'un coup, elle ne revient pas
		}
	}
	private static boolean neuve;

	/** Pour les essais : comme un joueur arrivé depuis un moment sur Elyndra, et le site interrogé tout de suite. */
	public static void essaiNote() { rejointA = System.currentTimeMillis() - 10_000; proposee = true; guetA = 0; }
	public static void finEssaiNote() { rejointA = -1; }

	private static boolean surElyndra(Minecraft mc) {
		ServerData s = mc.getCurrentServer();
		return s != null && PackServeur.estElyndra(s.ip);
	}
}
