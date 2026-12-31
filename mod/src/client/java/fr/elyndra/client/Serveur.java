package fr.elyndra.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Les petits messages échangés avec le serveur d'Elyndra pendant le jeu, pour l'artisanat et les coffres.
 * - reçu : le niveau du joueur (un entier), pour annoncer ce qu'il ne peut pas encore fabriquer. Le vrai refus est fait par le serveur ;
 * - envoyé : « range ces cases de mon sac dans la grille » [combien, 4 ou 9, une case par case de la grille]. Des numéros de cases, jamais d'objet :
 *   le serveur relit le vrai sac et décide seul ;
 * - reçu : « ce coffre se trie » ; envoyé : « trie » (0 le coffre ouvert, 1 le sac). Le serveur range lui-même.
 *   Sur un serveur qui ne connaît pas ce message, rien n'est envoyé et le bouton n'existe pas ;
 * - reçu : les quêtes à montrer à droite (Suivi) ; envoyé : « suis cette quête », le numéro que le serveur lui a donné. Le serveur vérifie qu'elle est bien à l'écran.
 */
public final class Serveur {
	/** Une case du sac va de 0 à 35, une case de la grille de GRILLE à GRILLE + 8, RIEN : laisser vide. */
	public static final int GRILLE = 40, RIEN = -1;

	public record Niveau(int niveau) implements CustomPacketPayload {
		public static final Type<Niveau> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "niveau"));
		static final StreamCodec<RegistryFriendlyByteBuf, Niveau> CODEC = StreamCodec.of((b, m) -> b.writeInt(m.niveau), b -> {
			int n = b.readableBytes() == 4 ? b.readInt() : -1;
			b.skipBytes(b.readableBytes());
			return new Niveau(n);
		});
		@Override public Type<Niveau> type() { return TYPE; }
	}

	/** Les vrais chiffres du clic gauche de sa baguette : points de vie, ticks entre deux coups, et ce qui les multiplie contre une créature. Zéro : on ne sait pas. */
	public record Coup(float pv, int ticks, float fois) implements CustomPacketPayload {
		public static final Type<Coup> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "baguette"));
		static final Coup RIEN = new Coup(0, 0, 0);
		static final StreamCodec<RegistryFriendlyByteBuf, Coup> CODEC = StreamCodec.of((b, m) -> { b.writeFloat(m.pv); b.writeInt(m.ticks); b.writeFloat(m.fois); }, b -> {
			Coup c = b.readableBytes() == 12 ? new Coup(b.readFloat(), b.readInt(), b.readFloat()) : RIEN;
			b.skipBytes(b.readableBytes());
			return c.pv > 0 && c.pv < 1000 && c.ticks > 0 && c.ticks < 1000 && c.fois >= 1 && c.fois < 1000 ? c : RIEN;
		});
		@Override public Type<Coup> type() { return TYPE; }
	}

	public record Etabli(byte[] cases) implements CustomPacketPayload {
		public static final Type<Etabli> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "etabli"));
		static final StreamCodec<RegistryFriendlyByteBuf, Etabli> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.cases), b -> {
			byte[] x = new byte[Math.min(b.readableBytes(), 11)];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Etabli(x);
		});
		@Override public Type<Etabli> type() { return TYPE; }
	}

	/** Le coffre qui vient de s'ouvrir se trie (1) ou non (0). */
	public record Ouvert(int oui) implements CustomPacketPayload {
		public static final Type<Ouvert> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "coffre"));
		static final StreamCodec<RegistryFriendlyByteBuf, Ouvert> CODEC = StreamCodec.of((b, m) -> b.writeByte(m.oui), b -> {
			int n = b.readableBytes() == 1 ? b.readByte() : 0;
			b.skipBytes(b.readableBytes());
			return new Ouvert(n);
		});
		@Override public Type<Ouvert> type() { return TYPE; }
	}

	public record Trier(int quoi) implements CustomPacketPayload {
		public static final Type<Trier> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "trier"));
		static final StreamCodec<RegistryFriendlyByteBuf, Trier> CODEC = StreamCodec.of((b, m) -> b.writeByte(m.quoi), b -> {
			int n = b.readableBytes() == 1 ? b.readByte() : -1;
			b.skipBytes(b.readableBytes());
			return new Trier(n);
		});
		@Override public Type<Trier> type() { return TYPE; }
	}

	/**
	 * La carte. Reçu : du JSON (lieux, quêtes, groupe, voir CarteDonnees), laissé de côté au-delà de CARTE_MAX.
	 * Envoyé : « montre cet endroit à mon groupe », deux entiers, x et z.
	 */
	public record Carte(byte[] octets) implements CustomPacketPayload {
		static final int CARTE_MAX = 512 << 10;
		public static final Type<Carte> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "carte"));
		static final StreamCodec<RegistryFriendlyByteBuf, Carte> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > CARTE_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Carte(x);
		});
		@Override public Type<Carte> type() { return TYPE; }
	}

	/** Les quêtes à droite de l'écran. Un message trop gros arrive vide : Suivi l'ignore. */
	public record Quetes(byte[] octets) implements CustomPacketPayload {
		public static final Type<Quetes> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "quetes"));
		static final StreamCodec<RegistryFriendlyByteBuf, Quetes> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Suivi.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Quetes(x);
		});
		@Override public Type<Quetes> type() { return TYPE; }
	}

	public record Suivre(int quete) implements CustomPacketPayload {
		public static final Type<Suivre> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "suivre"));
		static final StreamCodec<RegistryFriendlyByteBuf, Suivre> CODEC = StreamCodec.of((b, m) -> b.writeInt(m.quete), b -> {
			int n = b.readableBytes() == 4 ? b.readInt() : 0;
			b.skipBytes(b.readableBytes());
			return new Suivre(n);
		});
		@Override public Type<Suivre> type() { return TYPE; }
	}

	/** L'interface de combat (Combat). Le mod ne répond rien. */
	public record Combattre(byte[] octets) implements CustomPacketPayload {
		public static final Type<Combattre> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "combat"));
		static final StreamCodec<RegistryFriendlyByteBuf, Combattre> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Combat.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Combattre(x);
		});
		@Override public Type<Combattre> type() { return TYPE; }
	}
	/** Les sorts dessinés dans le monde (Sorts). Le mod ne répond rien. */
	/** Un seul mot, jamais envoyé : « je sais dessiner tous les sorts des quatre Voies » (ElyndraCore, SortsMod.VOIES). Un serveur qui ne le voit pas garde ses anciens effets. */
	public record SortsVoies() implements CustomPacketPayload {
		public static final Type<SortsVoies> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "sorts_voies"));
		static final StreamCodec<RegistryFriendlyByteBuf, SortsVoies> CODEC = StreamCodec.of((b, m) -> { }, b -> { b.skipBytes(b.readableBytes()); return new SortsVoies(); });
		@Override public Type<SortsVoies> type() { return TYPE; }
	}
	/** Le même genre de mot : « je sais aussi dessiner le clic gauche et la prise en main » (ElyndraCore, SortsMod.COUPS). */
	public record SortsCoups() implements CustomPacketPayload {
		public static final Type<SortsCoups> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "sorts_coups"));
		static final StreamCodec<RegistryFriendlyByteBuf, SortsCoups> CODEC = StreamCodec.of((b, m) -> { }, b -> { b.skipBytes(b.readableBytes()); return new SortsCoups(); });
		@Override public Type<SortsCoups> type() { return TYPE; }
	}
	public record Sortileges(byte[] octets) implements CustomPacketPayload {
		public static final Type<Sortileges> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "sorts"));
		static final StreamCodec<RegistryFriendlyByteBuf, Sortileges> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Sorts.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Sortileges(x);
		});
		@Override public Type<Sortileges> type() { return TYPE; }
	}

	/** « Joue cette scène de la fête des votes » : version 1, scène (0 : arrêter), pseudo. Un message d'une autre forme est ignoré. */
	public record Fete(int scene, String de, byte @org.jspecify.annotations.Nullable [] vrai) implements CustomPacketPayload {
		public Fete(int scene, String de) { this(scene, de, null); }
		/** Version 2 : un vrai vote ou une vraie fête (Votes.message la lit). */
		public Fete(byte[] vrai) { this(-1, "", vrai); }
		public static final Type<Fete> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "votes"));
		static final StreamCodec<RegistryFriendlyByteBuf, Fete> CODEC = StreamCodec.of((b, m) -> { if (m.vrai != null) { b.writeBytes(m.vrai); return; } byte[] x = m.de.getBytes(java.nio.charset.StandardCharsets.UTF_8); b.writeByte(1); b.writeShort(m.scene); b.writeByte(x.length); b.writeBytes(x); }, b -> {
			int n = b.readableBytes(), scene = -1;
			String de = "";
			if (n >= 2 && n <= 40 && b.getByte(b.readerIndex()) == 2) { byte[] x = new byte[n]; b.readBytes(x); return new Fete(x); }
			if (n >= 4 && n <= 68 && b.readByte() == 1) {
				int s = b.readShort(), l = b.readUnsignedByte();
				if (l == b.readableBytes()) { byte[] x = new byte[l]; b.readBytes(x); String q = new String(x, java.nio.charset.StandardCharsets.UTF_8); if (q.matches("\\w{0,16}")) { de = q; scene = s; } }
			}
			b.skipBytes(b.readableBytes());
			return new Fete(scene, de);
		});
		@Override public Type<Fete> type() { return TYPE; }
	}

	/** Les notifications. Reçu : un petit JSON (Notifs le vérifie). Envoyé : version, numéro de la demande, oui ou non : le serveur sait seul ce que ça veut dire. */
	public record Notif(byte[] octets) implements CustomPacketPayload {
		public static final Type<Notif> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "notifs"));
		static final StreamCodec<RegistryFriendlyByteBuf, Notif> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Notifs.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Notif(x);
		});
		@Override public Type<Notif> type() { return TYPE; }
	}

	/** Les bannières des trouvailles rares et des premières (Annonces). Le mod ne répond rien. */
	public record Annonce(byte[] octets) implements CustomPacketPayload {
		public static final Type<Annonce> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "annonce"));
		static final StreamCodec<RegistryFriendlyByteBuf, Annonce> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Annonces.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Annonce(x);
		});
		@Override public Type<Annonce> type() { return TYPE; }
	}

	/** Les compagnons de groupe (Groupe). Le mod ne répond rien. */
	public record Allies(byte[] octets) implements CustomPacketPayload {
		public static final Type<Allies> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "groupe"));
		static final StreamCodec<RegistryFriendlyByteBuf, Allies> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Groupe.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Allies(x);
		});
		@Override public Type<Allies> type() { return TYPE; }
	}
	/** Qui est en face (Rencontre). Envoyé : version, action, qui : 18 octets. Le serveur revérifie tout. */
	public record Face(byte[] octets) implements CustomPacketPayload {
		public static final Type<Face> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "rencontre"));
		static final StreamCodec<RegistryFriendlyByteBuf, Face> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Rencontre.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Face(x);
		});
		@Override public Type<Face> type() { return TYPE; }
	}
	static boolean saitTroc() { return ClientPlayNetworking.canSend(Troc.TYPE); }
	static void rencontrer(int action, java.util.UUID qui) {
		if (ClientPlayNetworking.canSend(Face.TYPE)) ClientPlayNetworking.send(new Face(java.nio.ByteBuffer.allocate(18).put((byte) 1).put((byte) action).putLong(qui.getMostSignificantBits()).putLong(qui.getLeastSignificantBits()).array()));
	}

	/** L'échange et l'argent (Echange). Envoyé : 22 octets pour la table, 26 pour l'argent. Le serveur revérifie tout. */
	public record Troc(byte[] octets) implements CustomPacketPayload {
		public static final Type<Troc> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "echange"));
		static final StreamCodec<RegistryFriendlyByteBuf, Troc> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Echange.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Troc(x);
		});
		@Override public Type<Troc> type() { return TYPE; }
	}

	/** Les menus façon TERA (Menus). Reçu : version, genre, JSON compressé. Envoyé : un petit JSON. */
	public record Menu(byte[] octets) implements CustomPacketPayload {
		public static final Type<Menu> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "menu"));
		static final StreamCodec<RegistryFriendlyByteBuf, Menu> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > Menus.OCTETS_MAX ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Menu(x);
		});
		@Override public Type<Menu> type() { return TYPE; }
	}

	/** Le chat (Chat). Du JSON dans les deux sens ; un message trop gros arrive vide et s'ignore. */
	public record Parole(byte[] octets) implements CustomPacketPayload {
		public static final Type<Parole> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "chat"));
		static final StreamCodec<RegistryFriendlyByteBuf, Parole> CODEC = StreamCodec.of((b, m) -> b.writeBytes(m.octets), b -> {
			byte[] x = new byte[b.readableBytes() > 32 << 10 ? 0 : b.readableBytes()];
			b.readBytes(x);
			b.skipBytes(b.readableBytes());
			return new Parole(x);
		});
		@Override public Type<Parole> type() { return TYPE; }
	}

	/** Montures, profil, amis (Raccourcis). Reçu : les montrer ou non ; envoyé : le numéro du bouton. */
	public record Bouton(int n) implements CustomPacketPayload {
		public static final Type<Bouton> TYPE = new Type<>(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "boutons"));
		static final StreamCodec<RegistryFriendlyByteBuf, Bouton> CODEC = StreamCodec.of((b, m) -> { b.writeByte(1); b.writeByte(m.n); }, b -> {
			int n = b.readableBytes() == 2 && b.readByte() == 1 ? b.readByte() : -1;
			b.skipBytes(b.readableBytes());
			return new Bouton(n);
		});
		@Override public Type<Bouton> type() { return TYPE; }
	}
	private static long bouton;
	/** Vrai si la demande est partie (pas plus de trois par seconde). */
	static boolean bouton(int n) {
		long t = System.currentTimeMillis();
		if (t - bouton < 320 || !ClientPlayNetworking.canSend(Bouton.TYPE)) return false;
		bouton = t;
		ClientPlayNetworking.send(new Bouton(n));
		return true;
	}

	static void repondre(int id, boolean oui) {
		if (ClientPlayNetworking.canSend(Notif.TYPE)) ClientPlayNetworking.send(new Notif(new byte[] { 1, (byte) (id >>> 24), (byte) (id >>> 16), (byte) (id >>> 8), (byte) id, (byte) (oui ? 1 : 0) }));
	}

	private static int niveau = -1;
	private static long dernier, tri, montre;

	private Serveur() {}

	static void preparer() {
		PayloadTypeRegistry.clientboundPlay().register(Niveau.TYPE, Niveau.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Etabli.TYPE, Etabli.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Ouvert.TYPE, Ouvert.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Trier.TYPE, Trier.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Carte.TYPE, Carte.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Carte.TYPE, Carte.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Carte.TYPE, (m, c) -> CarteDonnees.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Fete.TYPE, Fete.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Notif.TYPE, Notif.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Notif.TYPE, Notif.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Notif.TYPE, (m, c) -> Notifs.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Annonce.TYPE, Annonce.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Annonce.TYPE, (m, c) -> Annonces.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Face.TYPE, Face.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Face.TYPE, Face.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Face.TYPE, (m, c) -> Rencontre.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Menu.TYPE, Menu.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Menu.TYPE, Menu.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Menu.TYPE, (m, c) -> Menus.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Parole.TYPE, Parole.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Parole.TYPE, Parole.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Parole.TYPE, (m, c) -> Chat.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Troc.TYPE, Troc.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Troc.TYPE, Troc.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Troc.TYPE, (m, c) -> Echange.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Bouton.TYPE, Bouton.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Bouton.TYPE, Bouton.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Bouton.TYPE, (m, c) -> Raccourcis.recevoir(m.n));
		PayloadTypeRegistry.clientboundPlay().register(Allies.TYPE, Allies.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Allies.TYPE, (m, c) -> Groupe.recevoir(m.octets));
		PayloadTypeRegistry.clientboundPlay().register(Combattre.TYPE, Combattre.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(Sortileges.TYPE, Sortileges.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SortsVoies.TYPE, SortsVoies.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(SortsCoups.TYPE, SortsCoups.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Combattre.TYPE, (m, c) -> Combat.recevoir(m.octets));
		ClientPlayNetworking.registerGlobalReceiver(Sortileges.TYPE, (m, c) -> Sorts.recevoir(m.octets));
		ClientPlayNetworking.registerGlobalReceiver(SortsVoies.TYPE, (m, c) -> { });
		ClientPlayNetworking.registerGlobalReceiver(SortsCoups.TYPE, (m, c) -> { });
		ClientPlayNetworking.registerGlobalReceiver(Fete.TYPE, (m, c) -> { if (m.vrai != null) Votes.message(m.vrai); else if (m.scene >= 0) Votes.recevoir(m.scene, m.de); });
		PayloadTypeRegistry.clientboundPlay().register(Quetes.TYPE, Quetes.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(Suivre.TYPE, Suivre.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Quetes.TYPE, (m, c) -> Suivi.recevoir(m.octets));
		ClientPlayNetworking.registerGlobalReceiver(Ouvert.TYPE, (m, c) -> Coffre.signaler(m.oui == 1));
		PayloadTypeRegistry.clientboundPlay().register(Coup.TYPE, Coup.CODEC);
		ClientPlayNetworking.registerGlobalReceiver(Coup.TYPE, (m, c) -> { coup = m; coups++; });
		ClientPlayNetworking.registerGlobalReceiver(Niveau.TYPE, (m, c) -> { niveau = m.niveau; Crafts.relire(); });
	}

	private static Coup coup = Coup.RIEN;
	private static int coups;
	static Coup coup() { return coup; }
	/** Change à chaque nouveau chiffre : la bulle gardée se refait. */
	static int coups() { return coups; }

	static void oublier() { niveau = -1; coup = Coup.RIEN; coups++; Crafts.relire(); }

	/** Le niveau du joueur sur Elyndra, ou -1 si le serveur ne l'a pas dit. */
	public static int niveau() { return niveau; }

	static boolean saitTrier() { return ClientPlayNetworking.canSend(Trier.TYPE); }

	/** Vrai si la demande est partie (pas plus de quatre par seconde). */
	static boolean trier(int quoi) {
		long t = System.currentTimeMillis();
		if (t - tri < 250 || !saitTrier()) return false;
		tri = t;
		ClientPlayNetworking.send(new Trier(quoi));
		return true;
	}

	/** Montre un endroit au groupe (pas plus d'une fois toutes les trois secondes). Le serveur vérifie tout. */
	static boolean montrer(int x, int z) {
		long t = System.currentTimeMillis();
		if (t - montre < 3000 || !ClientPlayNetworking.canSend(Carte.TYPE)) return false;
		montre = t;
		ClientPlayNetworking.send(new Carte(java.nio.ByteBuffer.allocate(8).putInt(x).putInt(z).array()));
		return true;
	}

	/** Vrai si la demande est partie. */
	static boolean suivre(int quete) {
		if (!ClientPlayNetworking.canSend(Suivre.TYPE)) return false;
		ClientPlayNetworking.send(new Suivre(quete));
		return true;
	}

	static boolean saitPlacer() { return ClientPlayNetworking.canSend(Etabli.TYPE); }

	static void placer(int combien, byte[] cases) {
		long t = System.currentTimeMillis();
		if (t - dernier < 250 || !saitPlacer()) return;
		dernier = t;
		byte[] m = new byte[cases.length + 2];
		m[0] = (byte) combien;
		m[1] = (byte) cases.length;
		System.arraycopy(cases, 0, m, 2, cases.length);
		ClientPlayNetworking.send(new Etabli(m));
	}
}
