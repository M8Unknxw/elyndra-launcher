package fr.elyndra.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.jspecify.annotations.Nullable;

/**
 * L'échange et l'argent avec un autre joueur (ElyndraPNJ, EchangeMod). Le serveur tient la table, les objets et les bourses : ici on lit, on dessine, on demande.
 * Les objets sont ceux de la vraie fenêtre ouverte par le serveur. Ce qui part : un numéro de case, une quantité, une somme, ou un accord,
 * avec le numéro de l'offre qu'on avait sous les yeux : si elle vient de changer, l'accord ne compte pas.
 */
public final class Echange {
	static final int OCTETS_MAX = 512, ACCORD = 1, AVIS = 2, SOMME = 3, POSER = 5, DONNER = 7, DEMANDER = 8, RENONCER = 9, DEFIER = 10, OUI = 11, NON = 12;
	/** Les cases de la vraie fenêtre : ce que je donne, ce que je reçois. */
	static final int[] MOI = { 9, 10, 11, 12, 18, 19, 20, 21, 27, 28, 29, 30 }, LUI = { 14, 15, 16, 17, 23, 24, 25, 26, 32, 33, 34, 35 };
	private static final char MARQUE = '\uE131';

	record Fiche(int voie, int niveau, String nom) {}
	record Etat(int table, int offre, int compte, boolean moi, boolean lui, boolean pieces, long pret, long bourse, long jeDonne, long jeRecois, Map<Integer, Integer> cases, Fiche mien, Fiche sien, long recu) {}
	record Argent(UUID qui, long bourse, long plafond, Fiche fiche) {}

	static @Nullable Etat etat;
	private static @Nullable String mot;
	private static long motFin;
	private static int ignores;

	private Echange() {}

	static void oublier() { etat = null; mot = null; }
	static long maintenant() { return System.nanoTime() / 1_000_000; }
	/** Ce que le serveur vient de dire (« Tu n'as pas cette somme »), quelques secondes. */
	static @Nullable String mot() { return mot != null && maintenant() < motFin ? mot : null; }
	static void taire() { mot = null; }
	/** Pour les essais : messages ignorés. */
	public static int ignores() { return ignores; }
	/** Pour les essais : quelle fenêtre est ouverte, et où est un bouton. */
	public static String ecran() { var s = Minecraft.getInstance().gui.screen(); return s instanceof EcranEchange ? "echange" : s instanceof EcranArgent ? "argent" : s instanceof EcranDuel ? "duel" : s == null ? "rien" : s.getClass().getSimpleName(); }
	public static double @Nullable [] milieu(String nom) { return Minecraft.getInstance().gui.screen() instanceof FenetreTera f ? f.milieu(nom) : null; }
	static String tr(String k, Object... a) { return Component.translatable("elyndra.echange." + k, a).getString(); }
	static void clic(float ton) { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, ton)); }

	/** La fenêtre d'échange du serveur devient la nôtre. Sur un serveur qui ne connaît pas nos messages, elle reste comme elle est. */
	public static @Nullable Screen remplacer(@Nullable Screen e) {
		if (e == null || e.getClass() != ContainerScreen.class || !ClientPlayNetworking.canSend(Serveur.Troc.TYPE) || e.getTitle().getString().indexOf(MARQUE) < 0) return e;
		ContainerScreen c = (ContainerScreen) e;
		return EcranEchange.rendu == c ? e : new EcranEchange(c);
	}

	// ------------------------------------------------------------------ messages

	public static void recevoir(byte[] m) {
		try { lire(m); } catch (IOException | RuntimeException e) { if (ignores++ < 3) ElyndraClient.LOG.warn("Échange : message ignoré ({})", e.toString()); }
	}

	private static void lire(byte[] m) throws IOException {
		if (m.length < 2 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != 1) throw new IOException("version");
		int genre = d.readUnsignedByte();
		Minecraft mc = Minecraft.getInstance();
		switch (genre) {
			case 0 -> { fin(d); if (mc.gui.screen() instanceof EcranArgent || mc.gui.screen() instanceof EcranDuel) mc.gui.setScreen(null); }
			case 1 -> {
				int table = d.readInt(), offre = d.readInt(), compte = d.readUnsignedByte(), f = d.readUnsignedByte(), reste = d.readUnsignedShort();
				long bourse = somme(d), a = somme(d), b = somme(d);
				int n = d.readUnsignedByte();
				if (compte > 9 || n > MOI.length) throw new IOException("contenu");
				Map<Integer, Integer> cases = new LinkedHashMap<>();
				for (int i = 0; i < n; i++) { int s = d.readUnsignedByte(), q = d.readUnsignedByte(); if (s > 35) throw new IOException("case " + s); cases.put(s, q); }
				Fiche x = fiche(d), y = fiche(d);
				fin(d);
				etat = new Etat(table, offre, compte, (f & 1) != 0, (f & 2) != 0, (f & 4) != 0, maintenant() + Math.min(reste, 5000), bourse, a, b, cases, x, y, maintenant());
			}
			case 2 -> { String s = texte(d, 160); fin(d); mot = s.replaceAll("[<>§]", ""); motFin = maintenant() + 3500; clic(.6F); if (mc.gui.screen() instanceof EcranArgent e) e.refus(); else if (mc.gui.screen() instanceof EcranDuel e) e.refus(); }
			case 3 -> {
				UUID q = new UUID(d.readLong(), d.readLong());
				long b = somme(d), p = somme(d);
				Fiche f = fiche(d);
				fin(d);
				if (libre(mc)) { mot = null; mc.gui.setScreen(new EcranArgent(new Argent(q, b, p, f))); }
			}
			case 4 -> { long s = somme(d); fin(d); if (mc.gui.screen() instanceof EcranArgent e) e.partie(s); }
			case 5 -> {
				UUID q = new UUID(d.readLong(), d.readLong());
				long limite = somme(d);
				Fiche f = fiche(d);
				fin(d);
				if (libre(mc)) { mot = null; mc.gui.setScreen(new EcranDuel(q, f, limite)); }
			}
			case 6 -> { long s = somme(d); int reste = d.readInt(); fin(d); if (reste < 0 || reste > 600_000) throw new IOException("temps"); if (mc.gui.screen() instanceof EcranDuel e) e.partie(s, reste); }
			case 7 -> {
				UUID q = new UUID(d.readLong(), d.readLong());
				long mise = somme(d);
				int reste = d.readInt();
				Fiche f = fiche(d);
				fin(d);
				if (reste < 0 || reste > 600_000) throw new IOException("temps");
				if (libre(mc)) { mot = null; mc.gui.setScreen(new EcranDuel(q, f, mise, reste)); }
			}
			default -> throw new IOException("genre " + genre);
		}
	}
	/** Rien d'autre d'ouvert que nos petits panneaux. */
	private static boolean libre(Minecraft mc) { var s = mc.gui.screen(); return s == null || s instanceof EcranRencontre || s instanceof EcranArgent || s instanceof EcranDuel; }
	private static void fin(DataInputStream d) throws IOException { if (d.available() > 0) throw new IOException("trop long"); }
	private static long somme(DataInputStream d) throws IOException { long n = d.readLong(); if (n < 0) throw new IOException("somme"); return n; }
	private static String texte(DataInputStream d, int max) throws IOException {
		int n = d.readUnsignedShort();
		if (n > max) throw new IOException("texte " + n);
		byte[] b = new byte[n];
		d.readFully(b);
		return new String(b, StandardCharsets.UTF_8);
	}
	private static Fiche fiche(DataInputStream d) throws IOException {
		int v = d.readUnsignedByte(), n = d.readUnsignedShort();
		String s = texte(d, 40);
		if (!s.matches("[\\w.*]{1,20}")) throw new IOException("pseudo");
		return new Fiche(v < Tera.VOIES.length ? v : 0, Math.min(n, 999), s);
	}

	/** Une demande pour la table. Les numéros de table et d'offre sont ceux qu'on a sous les yeux. */
	static void table(int action, int slot, long valeur) {
		Etat e = etat;
		if (e != null) envoyer(ByteBuffer.allocate(22).put((byte) 1).put((byte) action).putInt(e.table).putInt(e.offre).putInt(slot).putLong(valeur).array());
	}
	static void argent(int action, UUID qui, long somme) {
		envoyer(ByteBuffer.allocate(26).put((byte) 1).put((byte) action).putLong(qui.getMostSignificantBits()).putLong(qui.getLeastSignificantBits()).putLong(somme).array());
	}
	private static void envoyer(byte[] m) { if (ClientPlayNetworking.canSend(Serveur.Troc.TYPE)) ClientPlayNetworking.send(new Serveur.Troc(m)); }

	/** Une somme en train de s'écrire au clavier. Rend la nouvelle, ou l'ancienne si la touche n'y change rien. */
	static long ecrire(long n, int touche) {
		int c = touche >= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0 && touche <= org.lwjgl.glfw.GLFW.GLFW_KEY_KP_9 ? touche - org.lwjgl.glfw.GLFW.GLFW_KEY_KP_0 : -1;
		if (touche == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) return n / 10;
		if (touche == org.lwjgl.glfw.GLFW.GLFW_KEY_DELETE) return 0;
		return c < 0 ? n : chiffre(n, c);
	}
	static long chiffre(long n, int c) { return n > 99_999_999L ? n : n * 10 + c; }
}
