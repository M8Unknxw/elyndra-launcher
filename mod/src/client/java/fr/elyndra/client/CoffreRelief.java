package fr.elyndra.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/** Un coffre à clé en relief, tel qu'il est posé dans le monde : le corps, le couvercle sur sa charnière, la clé devant la serrure. Les modèles sont ceux du pack du serveur. */
final class CoffreRelief extends Modele3D.Sujet {
	/** La charnière, en blocs (CoffreGeles, sur le serveur). */
	private static final float HAUT = 11.4F / 16, FOND = 8.6F / 16;
	private record Piece(ItemStack objet, ItemStackRenderState etat) {}
	private final Piece corps, couvercle;
	private final @Nullable Piece cle;
	/** ouvert : de 0 à 1 ; loin : la clé devant la serrure, en blocs (moins de 0 : pas de clé) ; tour : elle tourne, de 0 à 1 ; tremble : en degrés. */
	double ouvert, loin = -1, tour, tremble;

	private CoffreRelief(Piece corps, Piece couvercle, @Nullable Piece cle) {
		this.corps = corps; this.couvercle = couvercle; this.cle = cle;
		cadrer(List.of(new Vector3f(-.6F, 0, -.6F), new Vector3f(.6F, 1, .6F)));
	}
	/** Nul si le pack n'a pas ces modèles (pas encore chargé) : on dessinera une image à la place. */
	static @Nullable CoffreRelief creer(String corps, String couvercle, String cle) {
		Piece a = piece(corps), b = piece(couvercle);
		return a == null || b == null ? null : new CoffreRelief(a, b, cle.isEmpty() ? null : piece(cle));
	}
	private static @Nullable Piece piece(String m) {
		Identifier i = Identifier.tryParse(m);
		if (i == null || m.isEmpty() || Minecraft.getInstance().getResourceManager().getResource(i.withPath(p -> "items/" + p + ".json")).isEmpty()) return null;
		ItemStack s = new ItemStack(Items.PAPER);
		s.set(DataComponents.ITEM_MODEL, i);
		return new Piece(s, new ItemStackRenderState());
	}

	@Override
	void poser(PoseStack p, SubmitNodeCollector c) {
		p.mulPose(new Quaternionf().rotateZ((float) Math.toRadians(tremble)));
		piece(p, c, corps, 0, .5F, 0, new Quaternionf(), 1);
		piece(p, c, couvercle, 0, HAUT, FOND, new Quaternionf().rotateX((float) Math.toRadians(104 * ouvert)), 1);
		if (cle != null && loin >= 0) piece(p, c, cle, 0, .42F, (float) -(loin + .25), new Quaternionf().rotateZ((float) Math.toRadians(-90 * tour)).rotateX((float) Math.toRadians(-90)), .5F);
	}
	private static void piece(PoseStack p, SubmitNodeCollector c, Piece q, float x, float y, float z, Quaternionf r, float e) {
		Minecraft mc = Minecraft.getInstance();
		mc.getItemModelResolver().updateForTopItem(q.etat, q.objet, ItemDisplayContext.NONE, mc.level, null, 0);
		p.pushPose();
		p.translate(x, y, z);
		p.mulPose(r);
		p.scale(e, e, e);
		q.etat.submit(p, c, 15728880, OverlayTexture.NO_OVERLAY, 0);
		p.popPose();
	}
}
