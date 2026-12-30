package fr.elyndra.client;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import org.jspecify.annotations.Nullable;

/**
 * L'allure d'un joueur dans les menus. Là : sa vraie peau, celle de la liste des joueurs. Absent : le serveur donne l'empreinte de sa dernière peau
 * (« ~ » devant : bras fins), et l'image vient de chez Mojang, jamais d'une autre adresse. Inconnue : la peau de base du jeu.
 */
final class Peaux {
	private Peaux() {}
	private static final Map<String, Supplier<PlayerSkin>> CONNUES = new HashMap<>();

	static @Nullable PlayerSkin de(UUID qui, String nom, String empreinte) {
		Minecraft mc = Minecraft.getInstance();
		PlayerInfo i = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(qui);
		if (i != null) return i.getSkin();
		if (CONNUES.size() > 400) CONNUES.clear();
		return CONNUES.computeIfAbsent(qui + empreinte, k -> mc.getSkinManager().createLookup(profil(qui, nom, empreinte), false)).get();
	}
	private static GameProfile profil(UUID qui, String nom, String empreinte) {
		if (!empreinte.matches("~?[0-9a-f]{20,80}")) return new GameProfile(qui, nom);
		boolean fins = empreinte.startsWith("~");
		String v = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + empreinte.substring(fins ? 1 : 0) + "\"" + (fins ? ",\"metadata\":{\"model\":\"slim\"}" : "") + "}}}";
		return new GameProfile(qui, nom, new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8))))));
	}

	/** Sa tête et son bord. c : en pixels de l'écran, ramené à un multiple de 8. */
	static void tete(GuiGraphicsExtractor g, UUID qui, String nom, String empreinte, int x, int y, int c, int bord) {
		int t = Math.max(8, Math.round(c / 8F) * 8), b = Suivi.trait(2);
		Suivi.rect(g, x - b, y - b, t + 2 * b, t + 2 * b, bord);
		PlayerSkin p = de(qui, nom, empreinte);
		if (p == null) { Suivi.rect(g, x, y, t, t, 0xFF16283C); return; }
		Identifier s = p.body().texturePath();
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 8F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 40F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
	}

	/** Un double pour dessiner quelqu'un qui n'est pas là : sa peau, et ce qu'on lui met. Il n'entre jamais dans le monde. */
	static final class Double extends RemotePlayer {
		private final String empreinte;
		Double(ClientLevel m, UUID qui, String nom, String empreinte) { super(m, new GameProfile(qui, nom)); this.empreinte = empreinte; setId(-7_700_001); }
		@Override public PlayerSkin getSkin() { PlayerSkin s = de(getGameProfile().id(), getGameProfile().name(), empreinte); return s != null ? s : super.getSkin(); }
		@Override public boolean isModelPartShown(PlayerModelPart p) { return true; }
		@Override public boolean shouldShowName() { return false; }
	}
}
