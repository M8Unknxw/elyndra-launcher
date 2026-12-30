package fr.elyndra.client;

import com.google.common.collect.ImmutableMultimap;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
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
		if (!bonne(empreinte)) return new GameProfile(qui, nom);
		boolean fins = empreinte.startsWith("~");
		String v = "{\"textures\":{\"SKIN\":{\"url\":\"http://textures.minecraft.net/texture/" + empreinte.substring(fins ? 1 : 0) + "\"" + (fins ? ",\"metadata\":{\"model\":\"slim\"}" : "") + "}}}";
		return new GameProfile(qui, nom, new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", Base64.getEncoder().encodeToString(v.getBytes(StandardCharsets.UTF_8))))));
	}

	// ---- une peau seule, par son empreinte (celles que le serveur propose)
	private record Venue(CompletableFuture<Optional<PlayerSkin>> peau, long quand) {}
	private static final Map<String, Venue> VENUES = new HashMap<>();
	private static final long ENCORE = 20_000;                                               // le jeu garde un échec 15 s : on redemande après

	/** La forme d'une empreinte : rien d'autre ne peut devenir une adresse, et l'hôte est toujours celui de Mojang. */
	static boolean bonne(String empreinte) { return empreinte.matches("~?[0-9a-f]{20,80}"); }

	/** La peau de cette empreinte, ou null tant qu'elle n'est pas là (ou si elle ne vient pas : on la redemande de temps en temps). */
	static @Nullable PlayerSkin image(String empreinte) {
		if (!bonne(empreinte)) return null;
		long t = Echange.maintenant();
		Venue v = VENUES.get(empreinte);
		if (v != null && v.peau.isDone()) {
			PlayerSkin p = v.peau.isCompletedExceptionally() || v.peau.isCancelled() ? null : v.peau.getNow(Optional.empty()).orElse(null);
			if (p != null) return p;
			if (t - v.quand > ENCORE) v = null;
		}
		if (v == null) {
			if (VENUES.size() > 400) VENUES.clear();
			VENUES.put(empreinte, new Venue(Minecraft.getInstance().getSkinManager().get(profil(UUID.nameUUIDFromBytes(empreinte.getBytes(StandardCharsets.UTF_8)), "Elin", empreinte)), t));
		}
		return null;
	}

	private static final Identifier OMBRE = Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "ombre/personnage");
	private static boolean ombre;
	/** Une ombre bleu nuit, le temps que la vraie peau arrive. */
	static PlayerSkin ombre(boolean fins) {
		if (!ombre) {
			ombre = true;
			NativeImage n = new NativeImage(64, 64, true);
			int[][] corps = { { 0, 0, 32, 16 }, { 0, 16, 56, 32 }, { 16, 48, 48, 64 } };          // sans les épaisseurs : un corps net
			for (int[] r : corps) for (int y = r[1]; y < r[3]; y++) for (int x = r[0]; x < r[2]; x++) n.setPixel(x, y, 0xFF2A425B);
			Minecraft.getInstance().getTextureManager().register(OMBRE, new DynamicTexture(() -> "Elyndra : ombre", n));
		}
		return PlayerSkin.insecure(new ClientAsset.ResourceTexture(OMBRE, OMBRE), null, null, fins ? PlayerModelType.SLIM : PlayerModelType.WIDE);
	}

	/** Un visage de face, centré ; nul : une petite ombre. c : en pixels de l'écran, ramené à un multiple de 8. */
	static void visage(GuiGraphicsExtractor g, @Nullable PlayerSkin p, int cx, int cy, int c) {
		int t = Math.max(8, Math.round(c / 8F) * 8), x = cx - t / 2, y = cy - t / 2;
		if (p == null) { Suivi.rect(g, x, y, t, t, 0xFF16283C); Tera.signe(g, "perso", cx, cy, 34, 0xFF2F4760); return; }
		Identifier s = p.body().texturePath();
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 8F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 40F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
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
