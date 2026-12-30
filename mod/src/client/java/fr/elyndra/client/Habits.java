package fr.elyndra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.Equippable;
import org.jspecify.annotations.Nullable;

/**
 * Les cosmétiques sur le personnage dessiné dans un menu, comme dans le monde. Là-bas, le serveur accroche au joueur un porte-armure invisible qui porte le modèle
 * « porte/... » sur la tête (dos et taille), et met le modèle de tête à la place du casque : on refait ici les mêmes gestes, dans le même dessin que le joueur.
 * La couche ne dessine que ce que vetir() a posé sur CE dessin : un joueur du monde n'en a jamais, rien n'y est donc en double.
 */
final class Habits {
	private Habits() {}
	/** cote : -1 et 1 pour les deux ailes, 0 pour le reste. */
	private record Piece(String modele, ItemStackRenderState image, int cote) {}
	/** quand : l'instant du battement, le même pour deux dessins à superposer. */
	private record Portes(List<Piece> pieces, float haut, long quand) {}
	private static final RenderStateDataKey<Portes> PORTES = RenderStateDataKey.create(() -> "elyndra:cosmetiques");
	/** La place qu'il prend, en blocs : demi-largeur, et haut au-dessus des pieds. */
	record Place(float demi, float haut) {}
	private static final Place SEUL = new Place(.5F, 1.95F);
	private static final float TAILLE = .9375F, OBJET = .625F;                              // un joueur est dessiné un peu plus petit ; un objet sur une tête aussi

	private static final Map<String, Boolean> CONNUS = new HashMap<>();
	private static final Map<String, float[]> BORDS = new HashMap<>();
	private static @Nullable Object pack;

	static void preparer() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, dessinateur, aide, c) -> { if (dessinateur instanceof AvatarRenderer<?> a) aide.register(new Couche(a)); });
	}

	/** Met ces cosmétiques (tête, dos, taille ; vide : rien) sur ce dessin du joueur. Ce que le pack n'a pas n'est pas montré. */
	static Place vetir(AvatarRenderState s, LivingEntity x, String tete, String dos, String taille) {
		Object la = Minecraft.getInstance().getResourceManager();
		if (la != pack) { pack = la; CONNUS.clear(); BORDS.clear(); }
		if (s.isInvisible || s.isSpectator) return SEUL;
		float demi = SEUL.demi, haut = SEUL.haut;
		if (bon(tete) && connu("cos_" + tete)) {
			ItemStack o = coiffe(tete, x);
			s.headItem.clear();
			resoudre(s.headItem, o, x);
			s.headEquipment = ItemStack.EMPTY;
			s.wornHeadType = null;
			float[] b = bords("tete:" + tete + (o.has(DataComponents.CUSTOM_MODEL_DATA) ? "+" : ""), s.headItem);
			demi = Math.max(demi, b[0] * OBJET * TAILLE);
			haut = Math.max(haut, (1.5F + .25F + b[1] * OBJET) * TAILLE);
		}
		// comme le serveur : rien d'accroché à un joueur couché, qui nage ou qui plane, ni sous des élytres
		if (s.hasPose(Pose.SLEEPING) || s.hasPose(Pose.SWIMMING) || s.hasPose(Pose.FALL_FLYING) || s.isAutoSpinAttack) return new Place(demi, haut);
		List<Piece> l = new ArrayList<>();
		float h = s.boundingBoxHeight;
		if (!s.chestEquipment.is(Items.ELYTRA)) accrocher(l, dos, s, x);
		accrocher(l, taille, s, x);
		for (Piece p : l) {
			float[] b = bords(p.modele, p.image);
			demi = Math.max(demi, b[0] * OBJET);
			haut = Math.max(haut, h + 1.6885F + b[1] * OBJET);
		}
		if (!l.isEmpty()) s.setData(PORTES, new Portes(l, h, battement()));
		return new Place(demi, haut);
	}
	/** Le pack sait-il montrer ce cosmétique ? place : 0 tête, 1 dos, 2 taille. */
	static boolean montrable(String id, int place) {
		Object la = Minecraft.getInstance().getResourceManager();
		if (la != pack) { pack = la; CONNUS.clear(); BORDS.clear(); }
		return bon(id) && connu(place == 0 ? "cos_" + id : id.startsWith("ailes_") ? "porte/" + id + "_g" : "porte/" + id);
	}
	/**
	 * De ce dessin du joueur, ne laisse que ce cosmétique, à la même place exactement que dans vetir() : c'est l'image dont Ombre fait une silhouette. Faux : il ne se voit pas
	 * (couché, sous des élytres, absent du pack...). s : un dessin neuf, dans la même pose.
	 */
	static boolean seul(AvatarRenderState s, LivingEntity x, int place, String id) {
		if (s.isInvisible || s.isSpectator || !montrable(id, place)) return false;
		boolean elytres = s.chestEquipment.is(Items.ELYTRA);
		denuder(s);
		s.isInvisible = s.isInvisibleToPlayer = true;                                          // le corps ne se dessine pas ; ce qu'il porte, si
		if (place == 0) {
			ItemStack o = coiffe(id, x);
			resoudre(s.headItem, o.has(DataComponents.CUSTOM_MODEL_DATA) ? ensemble(id, "rien", List.of()) : o, x);      // le casque dessous n'en fait pas partie
			return !s.headItem.isEmpty();
		}
		if (s.hasPose(Pose.SLEEPING) || s.hasPose(Pose.SWIMMING) || s.hasPose(Pose.FALL_FLYING) || s.isAutoSpinAttack || place == 1 && elytres) return false;
		List<Piece> l = new ArrayList<>();
		accrocher(l, id, s, x);
		if (!l.isEmpty()) s.setData(PORTES, new Portes(l, s.boundingBoxHeight, battement()));
		return !l.isEmpty();
	}
	/** Les ailes battent ensemble sur les deux dessins, au même instant : sinon l'un dépasserait de l'autre. */
	static void accorder(AvatarRenderState tout, AvatarRenderState seul) {
		Portes a = tout.getData(PORTES), b = seul.getData(PORTES);
		if (a != null && b != null) seul.setData(PORTES, new Portes(b.pieces, b.haut, a.quand));
	}
	/** Plus rien sur lui ni dans ses mains : il ne reste que sa peau. */
	static void denuder(AvatarRenderState s) {
		s.headItem.clear();
		s.wornHeadType = null;
		s.headEquipment = s.chestEquipment = s.legsEquipment = s.feetEquipment = ItemStack.EMPTY;
		s.rightHandItemState.clear();
		s.leftHandItemState.clear();
		s.parrotOnLeftShoulder = s.parrotOnRightShoulder = null;
		s.arrowCount = s.stingerCount = 0;
		s.showCape = false;
		s.displayFireAnimation = false;
		s.shadowPieces.clear();
		s.outlineColor = 0;
		s.nameTag = null;
	}
	private static void accrocher(List<Piece> l, String id, AvatarRenderState s, LivingEntity x) {
		if (!bon(id)) return;
		boolean ailes = id.startsWith("ailes_");
		for (int c : ailes ? new int[] { -1, 1 } : new int[] { 0 }) {
			String m = "porte/" + id + (c < 0 ? "_g" : c > 0 ? "_d" : "") + (s.isCrouching ? "_bas" : "");
			if (!connu(m)) continue;
			ItemStackRenderState i = new ItemStackRenderState();
			resoudre(i, objet(m), x);
			if (!i.isEmpty()) l.add(new Piece(m, i, c));
		}
	}

	/** Le cosmétique de tête, avec le casque porté dessous quand le pack sait dessiner les deux ensemble. */
	private static ItemStack coiffe(String id, LivingEntity x) {
		ItemStack h = x.getItemBySlot(EquipmentSlot.HEAD);
		CustomModelData d = h.get(DataComponents.CUSTOM_MODEL_DATA);
		Identifier m = h.get(DataComponents.ITEM_MODEL);
		Equippable e = h.get(DataComponents.EQUIPPABLE);
		String casque = null;
		if (m != null && m.getNamespace().equals("elyndra") && m.getPath().startsWith("tete_")) casque = d != null && d.strings().size() > 1 ? d.strings().get(1) : null;      // l'image du serveur : elle dit ce qu'il y a dessous
		else if (e != null && e.assetId().isPresent()) casque = e.assetId().get().identifier().toString();
		if (casque != null && !casque.equals("rien") && connu("tete_double")) {
			ItemStackRenderState essai = new ItemStackRenderState();
			resoudre(essai, ensemble(id, "rien", List.of()), x);
			DyedItemColor c = h.get(DataComponents.DYED_COLOR);
			if (!essai.isEmpty()) return ensemble(id, casque, c != null ? List.of(c.rgb()) : d != null ? d.colors() : List.of());
		}
		return objet("cos_" + id);
	}
	private static ItemStack ensemble(String id, String casque, List<Integer> teinte) {
		ItemStack s = objet("tete_double");
		s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(id, casque), teinte));
		return s;
	}
	private static ItemStack objet(String modele) {
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("elyndra", modele));
		return s;
	}
	private static void resoudre(ItemStackRenderState i, ItemStack s, LivingEntity x) { Minecraft.getInstance().getItemModelResolver().updateForLiving(i, s, ItemDisplayContext.HEAD, x); }
	private static boolean bon(String id) { return id.matches("[a-z0-9_]{1,60}"); }
	private static boolean connu(String modele) { return CONNUS.computeIfAbsent(modele, m -> Minecraft.getInstance().getResourceManager().getResource(Identifier.fromNamespaceAndPath("elyndra", "items/" + m + ".json")).isPresent()); }
	private static float[] bords(String cle, ItemStackRenderState i) {
		return BORDS.computeIfAbsent(cle, k -> { float[] b = { 0, -99 }; i.visitExtents(v -> { b[0] = Math.max(b[0], Math.abs(v.x())); b[1] = Math.max(b[1], v.y()); }); return b; });
	}

	/** Pour les essais : les ailes arrêtées à cet instant ; négatif : elles battent. */
	static long essaiBattement = -1;
	private static long battement() { return essaiBattement >= 0 ? essaiBattement : Echange.maintenant(); }

	private static final class Couche extends RenderLayer<AvatarRenderState, PlayerModel> {
		Couche(RenderLayerParent<AvatarRenderState, PlayerModel> r) { super(r); }
		@Override
		public void submit(PoseStack p, SubmitNodeCollector n, int lumiere, AvatarRenderState s, float yaw, float pitch) {
			Portes o = s.getData(PORTES);
			if (o == null) return;
			// un petit battement, le même que celui du serveur quand on ne bouge pas (un tour en 56 ticks)
			float a = (float) Math.toRadians(5 * (.35 + Math.sin(o.quand % 2800 / 2800.0 * Math.PI * 2)));
			for (Piece q : o.pieces) {
				p.pushPose();
				p.translate(0, 1.501F, 0);                                                       // on défait la taille du joueur : un porte-armure n'est pas réduit
				p.scale(1 / TAILLE, 1 / TAILLE, 1 / TAILLE);
				p.translate(0, -(o.haut + (s.isCrouching ? .125F : 0)) - 1.501F + .0625F, 0);    // posé sur sa tête, comme un passager ; puis la tête du porte-armure
				if (q.cote != 0) p.mulPose(Axis.YP.rotation(q.cote * a));
				p.translate(0, -.25F, 0);
				p.mulPose(Axis.YP.rotationDegrees(180));
				p.scale(OBJET, -OBJET, -OBJET);
				q.image.submit(p, n, lumiere, OverlayTexture.NO_OVERLAY, s.outlineColor);
				p.popPose();
			}
		}
	}
}
