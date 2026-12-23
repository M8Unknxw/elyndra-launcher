package fr.elyndra.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Locale;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod Elyndra (côté joueur seulement) : écrans de chargement et de connexion, pack du serveur gardé, notes de mise à jour,
 * textures HD (Faithful) selon le PC (TexturesHd).
 * - touche N (modifiable dans Options > Commandes > Elyndra) ou commande /patchnote ;
 * - à l'arrivée sur Elyndra, la note la plus récente s'ouvre une fois si elle n'a pas encore été lue.
 * La fenêtre s'ouvre sur l'écran choisi dans le launcher (EcranJeu).
 * Rien n'est envoyé au serveur de jeu : les notes viennent du site (launcher.php?quoi=patchnotes).
 */
public class ElyndraClient implements ClientModInitializer {
	public static final String MOD = "elyndra";
	public static final Logger LOG = LoggerFactory.getLogger("Elyndra");

	private static KeyMapping touche;
	private static boolean ouvrir;
	private static long rejointA = -1;
	private static boolean proposee;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category categorie = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD, MOD));
		touche = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.elyndra.patchnote", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, categorie));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, contexte) ->
			dispatcher.register(ClientCommands.literal("patchnote").executes(c -> { ouvrir = true; return 1; })));

		ClientPlayConnectionEvents.JOIN.register((connexion, envoi, mc) -> {
			proposee = false;
			rejointA = surElyndra(mc) ? System.currentTimeMillis() : -1;
			if (rejointA > 0) Patchnotes.charger();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((connexion, mc) -> rejointA = -1);
		ClientTickEvents.END_CLIENT_TICK.register(ElyndraClient::tic);
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> EcranJeu.agrandir(mc.getWindow().handle(), mc.getWindow().isFullscreen()));
	}

	private static void tic(Minecraft mc) {
		while (touche.consumeClick()) ouvrir = true;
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
	}

	private static boolean surElyndra(Minecraft mc) {
		ServerData s = mc.getCurrentServer();
		return s != null && s.ip != null && s.ip.toLowerCase(Locale.ROOT).contains("elyndra");
	}
}
