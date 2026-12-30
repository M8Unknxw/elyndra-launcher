package fr.elyndra.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/**
 * Tant que la touche est tenue (Alt gauche au départ), la souris apparaît et clique sur l'interface d'Elyndra, sans ouvrir d'écran : on peut continuer à marcher.
 * Rien ne part vers le serveur : ces clics ne frappent pas et ne posent rien.
 * Un nouveau bouton d'interface (demandes d'ami, groupe…) : une ligne dans {@link #cliquer} et dans {@link #utile}.
 */
public final class SourisLibre {
	private static @Nullable KeyMapping touche;
	private static boolean active;

	private SourisLibre() {}

	static void touche(KeyMapping k) { touche = k; }
	public static boolean active() { return active; }
	/** Le nom de la touche, pour le dire au joueur ; null s'il l'a enlevée. */
	static @Nullable String nom() { return touche == null || touche.isUnbound() ? null : touche.getTranslatedKeyMessage().getString(); }

	/** Y a-t-il quelque chose à cliquer ? Sinon la touche ne fait rien. */
	private static boolean utile() { return Panneau.present() || Minicarte.presente() || Notifs.present() || Notifs.activites() || Votes.aDetails() || Raccourcis.presents() || Chat.present(); }

	static void tic(Minecraft mc) {
		boolean veut = touche != null && touche.isDown() && mc.gui.screen() == null && mc.player != null && mc.isWindowActive() && utile();
		if (veut == active) return;
		active = veut;
		if (veut) mc.mouseHandler.releaseMouse();
		else if (mc.gui.screen() == null && mc.player != null && mc.isWindowActive()) mc.mouseHandler.grabMouse();
	}

	/** Un clic gauche, souris visible. Vrai = il était pour un bouton d'Elyndra. */
	public static boolean cliquer(Minecraft mc, double x, double y) {
		if (!Notifs.clic(x, y) && !Minicarte.clic(x, y) && !Raccourcis.clic(x, y) && !Panneau.clic(x, y) && !Chat.clic(x, y)) return false;
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
		return true;
	}
}
