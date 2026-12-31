package fr.elyndra.client;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Le suivi des quêtes façon TERA : un bandeau, puis une rangée par quête (médaillon, nom, étape, objectifs, compte et jauge, flèche vers le but).
 * Les données viennent du serveur (canal elyndra:quetes, {@link Serveur}) : du texte simple et des nombres, bornés ici. Un message abîmé est ignoré, l'affichage d'avant reste.
 * {@link Panneau} s'occupe de le ranger au bord de l'écran et de la touche.
 *
 * Les mesures sont celles du croquis (1920 de large, taille d'interface 4) ; {@link #p} les change en pixels de l'écran. La mise en page est gardée : elle n'est refaite que si
 * les quêtes, la fenêtre ou la place changent. Seules la flèche, la distance et les jauges vivent à chaque image.
 */
public final class Suivi {
	// ---- ce que le serveur envoie
	record Lieu(int genre, int a, int b) {}                                 // 0 rien, 1 un but (x, z), 2 un autre monde, 3 une distance seule
	record But(String texte, int valeur, int total) {}
	record Quete(int id, int genre, boolean suivie, boolean rendre, String nom, String etape, String qui, List<But> buts, Lieu lieu) {}
	record Entete(String icone, String police, int largeur, int couleurIcone, String texte, int couleur) {}
	record Donnees(List<Entete> entetes, List<Quete> quetes, int autres) {}

	static final int OCTETS_MAX = 32 << 10;                             // le plus long message possible du serveur fait 28 Ko
	private static final int VERSION = 1;
	private static final Donnees RIEN = new Donnees(List.of(), List.of(), 0);

	// ---- couleurs du croquis
	private static final int[] GENRES = { 0xFFFF8A3D, 0xFFFFD84A, 0xFF7BE39A };                 // l'histoire, les secondaires, les tâches qui reviennent
	private static final int NUIT = 0xC4070D15, NUIT_BANDE = 0xD9070D15, SUIVIE = 0xDF0C2541, FILET = 0xFF2F5F86, ENTRE = 0xA05B8FB8, ETAPE = 0xFFC6D5E2, PAROLE = 0xFFEEF3F8,
		FAIT = 0xFFA5E08E, COMPTE = 0xFFC4D2DE, LOIN = 0xFFC3D0FF, FLECHE = 0xFFAABEFF, TOUCHE = 0xFFDFF3FF, BORD = 0xFF4D86B4, OR = 0xFFF0D79A;

	// ---- polices et dessins, une version par taille d'interface (outils/suivi.py)
	static final int TITRE = 0, NOM = 1, FIN = 2, BUT = 3, GRAS = 4, DISTANCE = 5, LETTRE = 6;
	private static final String[] POLICES = { "suivi_titre", "suivi_nom", "suivi_etape", "suivi_but", "suivi_compte", "suivi_loin", "suivi_touche" };
	private static final FontDescription[][] TOUTES = new FontDescription[POLICES.length][2 * Polices.MAX + 1];
	private static final Identifier[] SIGNES = new Identifier[2 * Polices.MAX + 1], MARQUES = new Identifier[2 * Polices.MAX + 1];
	private static final Identifier FONDU = image("fondu");
	static {
		for (int e = 1; e <= 2 * Polices.MAX; e++) {
			SIGNES[e] = image("signes_" + nom(e));
			MARQUES[e] = image("marques_" + nom(e));
			for (int i = 0; i < POLICES.length; i++) TOUTES[i][e] = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, POLICES[i] + "_" + nom(e)));
		}
	}
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/suivi/" + n + ".png"); }
	private static final int ROND = 0, CRI = 1, TOUR = 2, COCHE = 3, POINTE = 4, CHEVRON = 5, CELLULES = 6;

	private record Texte(FormattedCharSequence t, int x, int base, int couleur) {}
	private record Jauge(int x, int y, int l, int cle, double part) {}
	private static final class Rangee {
		Quete q;
		int y, h, rond, medaille, loin = -1, dit = Integer.MIN_VALUE;                          // dit : la distance déjà écrite
		boolean point;
		final List<Texte> textes = new ArrayList<>();
		final List<Jauge> jauges = new ArrayList<>();
		@Nullable FormattedCharSequence ecrit;
	}
	private static final class Mise {
		int x, y, l, h;
		final List<Texte> textes = new ArrayList<>();
		final List<Rangee> rangees = new ArrayList<>();
		final List<int[]> bandes = new ArrayList<>();                                          // en-têtes et « + n autres » : y, hauteur
		final List<Object[]> icones = new ArrayList<>();                                       // texte, x, y, taille, couleur
		int lettreX, lettreL, boutonX, clocheX;
	}
	/** Tout ce qui oblige à refaire la mise en page. */
	private record Cle(Donnees d, int e, int l, int h, String langue, int haut, int effets, int chatL, int chatH, String touche, boolean etapes, boolean distances) {}

	private static Donnees donnees = RIEN;
	private static @Nullable Donnees exemple;                               // des quêtes pour voir, pendant qu'on range l'interface
	private static @Nullable Mise mise;
	private static @Nullable Cle cle;
	private static final Map<Integer, Double> parts = new HashMap<>(), angles = new HashMap<>();
	private static int haut = -1, e = 4;
	private static double f = 1;
	/** La version des lettres et des signes : la taille d'interface, plus MAX pour les grandes fenêtres. */
	private static int v = 4;
	private static long image, demande;
	private static boolean dehors = true;
	public static int refaites, ignores;                                    // pour les essais

	private Suivi() {}

	/** Le serveur a donné des quêtes (ou une ligne d'événement) à montrer. */
	public static boolean present() { return vraies() || exemple != null; }
	private static boolean vraies() { return !donnees.quetes.isEmpty() || !donnees.entetes.isEmpty(); }
	private static Donnees vues() { return vraies() || exemple == null ? donnees : exemple; }
	static void exemple(boolean oui) {
		exemple = !oui ? null : new Donnees(List.of(), List.of(
			new Quete(-1, 0, true, false, tr("exemple.nom1"), tr("exemple.etape1"), "", List.of(new But(tr("exemple.but1"), 4, 8)), new Lieu(3, 190, 0)),
			new Quete(-2, 1, false, false, tr("exemple.nom2"), tr("exemple.etape2"), "", List.of(new But(tr("exemple.but2"), 0, 0)), new Lieu(3, 216, 0))), 0);
	}

	/** Où commence le panneau, en points d'interface : il ne monte jamais plus haut (la minicarte est au-dessus). -1 : à sa place habituelle. */
	public static void haut(int points) { haut = points; }

	static void oublier() { donnees = RIEN; mise = null; cle = null; parts.clear(); angles.clear(); }

	// ------------------------------------------------------------------ lecture

	/** Un message du serveur. Abîmé : ignoré en entier. */
	public static void recevoir(byte[] m) {
		try {
			Donnees n = lire(m);
			donnees = new Donnees(n.entetes, ranger(donnees.quetes, n.quetes), n.autres);
		} catch (IOException | RuntimeException x) {
			if (ignores++ < 3) ElyndraClient.LOG.warn("Suivi des quêtes : message ignoré ({})", x.toString());
		}
	}

	/** Changer de quête suivie ne fait pas sauter les rangées : tant que ce sont les mêmes quêtes, elles restent où elles sont. */
	private static List<Quete> ranger(List<Quete> avant, List<Quete> neuf) {
		if (avant.size() != neuf.size()) return neuf;
		Map<Integer, Quete> par = new HashMap<>();
		for (Quete q : neuf) par.put(q.id, q);
		List<Quete> l = new ArrayList<>();
		for (Quete q : avant) { Quete n = par.remove(q.id); if (n == null) return neuf; l.add(n); }
		return List.copyOf(l);
	}

	private static Donnees lire(byte[] m) throws IOException {
		if (m.length < 4 || m.length > OCTETS_MAX) throw new IOException("taille " + m.length);
		DataInputStream d = new DataInputStream(new ByteArrayInputStream(m));
		if (d.readUnsignedByte() != VERSION) throw new IOException("version");
		List<Entete> entetes = new ArrayList<>();
		for (int i = borne(d.readUnsignedByte(), 3); i > 0; i--)
			entetes.add(new Entete(texte(d, 4), texte(d, 64), borne(d.readUnsignedByte(), 32), d.readInt() & 0xFFFFFF, texte(d, 80), d.readInt() & 0xFFFFFF));
		List<Quete> quetes = new ArrayList<>();
		Set<Integer> vus = new HashSet<>();
		for (int i = borne(d.readUnsignedByte(), 5); i > 0; i--) {
			int id = d.readInt(), genre = borne(d.readUnsignedByte(), 2), etat = borne(d.readUnsignedByte(), 3);
			if (id < 0 || !vus.add(id)) throw new IOException("numéro");
			String nom = texte(d, 80), etape = texte(d, 120), qui = texte(d, 60);
			List<But> buts = new ArrayList<>();
			for (int k = borne(d.readUnsignedByte(), 8); k > 0; k--) {
				String t = texte(d, 200);
				int v = d.readInt(), total = d.readInt();
				buts.add(new But(t, Math.clamp(v, 0, 9_999_999), Math.clamp(total, 0, 9_999_999)));
			}
			int g = borne(d.readUnsignedByte(), 3), a = g == 1 || g == 3 ? d.readInt() : 0, b = g == 1 ? d.readInt() : 0;
			if (Math.abs((long) a) > 40_000_000L || Math.abs((long) b) > 40_000_000L || g == 3 && a < 0) throw new IOException("lieu");
			quetes.add(new Quete(id, genre, (etat & 1) != 0, (etat & 2) != 0, nom, etape, qui, List.copyOf(buts), new Lieu(g, a, b)));
		}
		int autres = borne(d.readUnsignedByte(), 99);
		if (d.available() > 0) throw new IOException("trop long");
		return new Donnees(List.copyOf(entetes), List.copyOf(quetes), autres);
	}

	/** Les mesures, pour la taille d'interface du moment. Aussi pour les notifications, dessinées de la même façon (Notifs). */
	static void regler() { if (!dedans) poser(false); }
	/**
	 * Les grandes fenêtres (EcranMenu) sont dessinées un huitième plus grandes que le reste, quand l'écran a la place : les petites lettres se lisent d'un coup d'œil. Lettres et signes ont
	 * leur propre version (« _4g »), nette au pixel près. Le suivi des quêtes, les cartes et les bulles ne changent pas.
	 */
	static final double PLUS = 1.125;
	private static boolean dedans;
	private static String nom(int v) { return v > Polices.MAX ? v - Polices.MAX + "g" : String.valueOf(v); }
	static String variante() { return nom(v); }
	private static void poser(boolean grand) { Polices.regler(); e = Polices.echelle(); f = (e >= 3 ? e / 4.0 : e == 2 ? 0.6 : 0.5) * (grand ? PLUS : 1); v = e + (grand ? Polices.MAX : 0); }
	/** L'écran a-t-il la place pour la plus large (1400) et la plus haute (800) de nos fenêtres ? En pixels. */
	private static boolean place(int le, int he) { poser(true); return le >= p(1420) && he >= p(816); }
	/** Avant de dessiner ou d'écouter une grande fenêtre. Rend vrai si elle est agrandie. */
	static boolean grande(int le, int he) { boolean g = place(le, he); poser(g); return g; }
	/** Tout ce qui se dessine jusqu'à {@link #sortir} garde la taille de la fenêtre. */
	static boolean entrer(int le, int he) { boolean g = grande(le, he); dedans = true; return g; }
	static void sortir() { dedans = false; }
	/** La place de la cloche dans le bandeau, et le bas du panneau : x, y, bas, bord gauche (pixels). Nul s'il n'est pas à l'écran. */
	static int @Nullable [] cloche() { return !present() || mise == null || dehors ? null : new int[] { mise.x + mise.clocheX, mise.y + p(5), mise.y + mise.h, mise.x }; }

	/** La place libre à gauche de la cloche, dans le bandeau (pixels) : pour le bouton « Activités ». */
	static int avantCloche() { return mise == null ? 0 : mise.clocheX - p(26); }

	private static int borne(int n, int max) throws IOException { if (n > max) throw new IOException("nombre " + n); return n; }

	/** Du texte et rien d'autre : ni code de couleur, ni retour à la ligne, ni changement de sens d'écriture. */
	private static String texte(DataInputStream d, int max) throws IOException {
		byte[] b = new byte[borne(d.readUnsignedShort(), max * 4)];
		d.readFully(b);
		String s;
		try { s = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(b)).toString(); }
		catch (CharacterCodingException x) { throw new IOException("texte"); }
		if (s.length() > max) throw new IOException("texte trop long");
		StringBuilder o = new StringBuilder(s.length());
		for (char c : s.toCharArray()) if (c >= ' ' && (c < 0x7F || c >= 0xA0) && c != '§' && (c < 0x200B || c > 0x200F) && (c < 0x2028 || c > 0x202E) && (c < 0x2060 || c > 0x206F)) o.append(c);
		return o.toString().strip();
	}

	/** Tout ce qui est écrit, sauf la distance : une ligne jamais vue est un progrès (Panneau). */
	static List<String> lignes() {
		List<String> l = new ArrayList<>();
		for (Entete x : donnees.entetes) l.add(x.texte);
		for (Quete q : donnees.quetes) {
			l.add(q.id + "|" + q.nom + "|" + q.etape + "|" + q.rendre);
			for (But b : q.buts) l.add(q.id + "|" + b.texte + "|" + b.valeur + "/" + b.total);
		}
		return l;
	}

	// ------------------------------------------------------------------ mise en page

	static int p(double croquis) { return (int) Math.floor(croquis * f + 0.5); }
	static int trait(double croquis) { return Math.max(1, p(croquis)); }
	private static String tr(String cle, Object... a) { return Component.translatable("elyndra.quetes." + cle, a).getString(); }
	static FontDescription police(int n) { return TOUTES[n][v]; }
	static FormattedCharSequence suite(String s, int police) { return Component.literal(s).withStyle(x -> x.withFont(TOUTES[police][v])).getVisualOrderText(); }
	static double large(String s, int police) { return Minecraft.getInstance().font.getSplitter().stringWidth(suite(s, police)) * e; }

	/** Le bas des lettres, pour une ligne de hauteur l et une police de t points (comme un navigateur la place). */
	static int base(double haut, double l, double t) { return (int) Math.round(haut + ((l - 1.2 * t) / 2 + 0.9 * t) * f); }

	private static String court(String s, int police, double w) {
		if (large(s, police) <= w) return s;
		int n = s.length();
		while (n > 1 && large(s.substring(0, n).stripTrailing() + "…", police) > w) n--;
		return s.substring(0, n).stripTrailing() + "…";
	}

	/** Coupé entre les mots ; au-delà de max lignes, la dernière finit par « … ». */
	static List<String> couper(String s, int police, double w, int max) {
		List<String> l = new ArrayList<>();
		String reste = s;
		while (!reste.isEmpty()) {
			if (l.size() == max - 1 || large(reste, police) <= w) { l.add(court(reste, police, w)); break; }
			int n = 0;
			for (int i = reste.indexOf(' '); i > 0; i = reste.indexOf(' ', i + 1)) { if (large(reste.substring(0, i), police) > w) break; n = i; }
			if (n == 0) { n = reste.length(); while (n > 1 && large(reste.substring(0, n), police) > w) n--; }         // un mot plus long que la ligne
			l.add(reste.substring(0, n).strip());
			reste = reste.substring(n).strip();
		}
		return l;
	}

	private static Mise preparer(Cle k) {
		refaites++;
		int ecran = k.l, hauteur = k.h;
		// En bas : au-dessus de la barre d'objets s'il est au-dessus d'elle, sinon au-dessus de la ligne où l'on écrit dans le tchat.
		// La largeur du croquis ; dans une petite fenêtre, un peu moins pour laisser le tchat tranquille
		int l = p(440);
		int place = ecran - k.chatL * e + p(20);
		boolean surTchat = k.chatL > 0 && place < l;
		if (surTchat && place >= l * 0.72) { l = place; surTchat = false; }
		boolean surBarre = ecran - l + p(20) < ecran / 2 + 96 * e;
		int bord = p(8), barre = hauteur - (surBarre ? 52 : 16) * e, tchat = surTchat ? Math.min(barre, hauteur - (44 + k.chatH) * e) : barre;
		// sa place : sous les icônes d'effets du jeu, ou sous la minicarte. S'il manque de la hauteur, il remonte.
		int voulu = (k.haut >= 0 ? k.haut : 54) * e, plus = k.haut >= 0 ? voulu : Math.max(bord, k.effets * 26 * e);
		int n = k.d.quetes.size();
		Mise m = null;
		for (int bas : surTchat ? new int[] { tchat, barre } : new int[] { barre }) {
			for (int garde = n; garde >= Math.min(1, n); garde--) for (int niveau = garde < n ? 3 : 0; niveau <= 3; niveau++) {
				m = composer(k, l, niveau, garde);
				if (plus + m.h <= bas) { m.y = Math.min(voulu, bas - m.h); m.x = ecran - l; return m; }
			}
		}
		if (m == null) m = composer(k, l, 0, n);
		m.x = ecran - l;
		m.y = Math.max(0, Math.min(voulu, hauteur - m.h));                    // vraiment pas la place : au moins dans l'écran
		return m;
	}

	/** niveau 0 : tout ; plus il monte, plus les quêtes non suivies se serrent. garde : combien de quêtes montrer (jamais sans celle qui est suivie). */
	private static Mise composer(Cle k, int l, int niveau, int garde) {
		Mise m = new Mise();
		m.l = l;
		// le bandeau : « Quêtes », la touche, le bouton
		m.boutonX = l - p(12) - p(34);
		m.lettreL = k.touche.isEmpty() ? 0 : Math.max(p(28), (int) Math.ceil(large(k.touche, LETTRE)) + p(14));
		m.lettreX = m.boutonX - p(14) - m.lettreL;
		if (m.lettreL > 0) m.textes.add(new Texte(suite(k.touche, LETTRE), m.lettreX + (int) Math.round((m.lettreL - large(k.touche, LETTRE)) / 2), base(p(12.5), 19, 19), TOUCHE));
		String titre = tr("titre");
		int tx = (m.lettreL > 0 ? m.lettreX : m.boutonX) - p(14) - (int) Math.ceil(large(titre, TITRE));
		m.clocheX = tx - p(20) - p(34);
		m.textes.add(new Texte(suite(titre, TITRE), tx, (int) Math.round(30.7 * f), PAROLE));
		int y = p(46), mots = p(76), fin = l - p(18);
		for (Entete x : k.d.entetes) {
			int h = p(niveau > 1 ? 34 : 40);
			m.bandes.add(new int[] { y, h });
			m.icones.add(new Object[] { x, y + h / 2 });
			m.textes.add(new Texte(suite(court(x.texte, GRAS, fin - mots), GRAS), mots, base(y + (h - p(23)) / 2.0, 23, 23), 0xFF000000 | x.couleur));
			y += h;
		}
		List<Quete> montrees = new ArrayList<>(k.d.quetes);
		for (int i = montrees.size() - 1; i >= 0 && montrees.size() > garde; i--) if (!montrees.get(i).suivie || garde == 0) montrees.remove(i);
		while (montrees.size() > garde) montrees.remove(montrees.size() - 1);
		for (Quete q : montrees) { Rangee r = rangee(q, l, y, niveau, k.etapes, k.distances); m.rangees.add(r); y += r.h; }
		int autres = k.d.autres + k.d.quetes.size() - montrees.size();
		if (autres > 0) {
			m.bandes.add(new int[] { y, p(34) });
			m.textes.add(new Texte(suite(tr(autres > 1 ? "autres" : "autre", autres), FIN), mots, base(y + p(5), 24, 21), ETAPE));
			y += p(34);
		}
		m.h = y;
		return m;
	}

	private static Rangee rangee(Quete q, int l, int y0, int niveau, boolean etapes, boolean distances) {
		Rangee r = new Rangee();
		r.q = q;
		r.y = y0;
		boolean serre = niveau > 0 && !q.suivie || niveau > 2;
		int c = GENRES[q.genre], mots = p(76), fin = l - p(18), w = fin - mots;
		double y = y0 + p(!serre ? 13 : niveau > 1 ? 6 : 8);
		r.medaille = p(niveau > 2 && !q.suivie ? 32 : 42);
		r.rond = (int) y + p(1);
		boolean ligne = niveau > 2 && !q.suivie;                              // le nom et le compte, rien d'autre
		String compte = ligne && !q.buts.isEmpty() && q.buts.get(0).total > 1 ? q.buts.get(0).valeur + "/" + q.buts.get(0).total : "";
		double wn = w - (compte.isEmpty() ? 0 : large(compte, GRAS) + p(12));
		for (String s : couper(q.nom, NOM, wn, niveau == 0 ? 2 : 1)) { r.textes.add(new Texte(suite(s, NOM), mots, base(y, 31, 27), c)); y += 31 * f; }
		if (ligne) {
			if (!compte.isEmpty()) r.textes.add(new Texte(suite(compte, GRAS), fin - (int) Math.ceil(large(compte, GRAS)), r.textes.get(0).base, q.buts.get(0).valeur > 0 ? FAIT : COMPTE));
			r.h = Math.max((int) Math.round(y) + p(6), r.rond + r.medaille + p(6)) - y0;
			return r;
		}
		if (!q.etape.isEmpty() && !serre && etapes) for (String s : couper(q.etape, FIN, w, niveau == 0 ? 2 : 1)) { r.textes.add(new Texte(suite(s, FIN), mots, base(y, 25.2, 21), ETAPE)); y += 25.2 * f; }
		int lignes = niveau == 0 ? 3 : niveau == 1 ? 2 : niveau == 2 && q.suivie ? 2 : 1, nb = niveau == 0 ? 8 : niveau == 1 ? q.suivie ? 8 : 2 : q.suivie ? 5 - niveau : 1;
		if (q.rendre) {
			for (String s : couper(q.qui.isEmpty() || q.qui.equals("?") ? tr("termine_seul") : tr("termine", q.qui), BUT, w, lignes)) {
				if (r.textes.getLast().couleur != FAIT) y += 5 * f;
				r.textes.add(new Texte(suite(s, BUT), mots, base(y, 27.6, 23), FAIT));
				y += 27.6 * f;
			}
		} else {
			long comptes = q.buts.stream().filter(b -> b.total > 1).count();
			for (int i = 0; i < Math.min(nb, q.buts.size()); i++) {
				But b = q.buts.get(i);
				String n = b.total > 1 ? b.valeur + "/" + b.total : "";
				double wt = w - (n.isEmpty() ? 0 : large(n, GRAS) + p(12));
				y += (serre ? 2 : 5) * f;
				if (!n.isEmpty()) r.textes.add(new Texte(suite(n, GRAS), fin - (int) Math.ceil(large(n, GRAS)), base(y, 27.6, 23), b.valeur > 0 ? FAIT : COMPTE));
				for (String s : couper(b.texte, BUT, wt, lignes)) { r.textes.add(new Texte(suite(s, BUT), mots, base(y, 27.6, 23), PAROLE)); y += 27.6 * f; }
				if (!n.isEmpty() && !serre && comptes <= 3) {
					y += 7 * f;
					r.jauges.add(new Jauge(mots, (int) Math.round(y), w, q.id * 8 + i, Math.clamp((double) b.valeur / b.total, 0, 1)));
					y += 7 * f;
				}
			}
		}
		if (distances && q.lieu.genre != 0 && (niveau < 2 || q.suivie)) {
			y += 5 * f;
			r.loin = (int) Math.round(y);
			y += 22 * f;
		}
		r.h = Math.max((int) Math.round(y) + p(!serre ? 14 : niveau > 1 ? 7 : 9), r.rond + r.medaille + p(8)) - y0;
		return r;
	}

	// ------------------------------------------------------------------ dessin

	static void rect(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) { g.fill(x, y, x + w, y + h, c); }

	/** Un fond qui apparaît de gauche à droite sur w1, puis reste plein jusqu'à x + w. */
	static void fond(GuiGraphicsExtractor g, int x, int y, int w, int h, int w1, int c) {
		g.blit(RenderPipelines.GUI_TEXTURED, FONDU, x, y, 0F, 0F, w1, h, 64, 4, 64, 4, c);
		rect(g, x + w1, y, w - w1, h, c);
	}

	private static void signe(GuiGraphicsExtractor g, int n, int x, int y, int taille, int c) {
		int s = cellule();
		g.blit(RenderPipelines.GUI_TEXTURED, SIGNES[v], x, y, (float) (n * s), 0F, taille, taille, s, s, s * CELLULES, s, c);
	}
	private static int cellule() { return p(42) + 2; }

	static void ecrire(GuiGraphicsExtractor g, FormattedCharSequence t, int x, int base, int c) {
		var police = Minecraft.getInstance().font;
		int o = trait(1);
		// l'ombre du croquis : un liseré sombre et doux, plus marqué dessous
		g.pose().pushMatrix();
		g.pose().translate(x, base - 7 * e);
		g.pose().pushMatrix(); g.pose().translate(-o, o); g.pose().scale(e); g.text(police, t, 0, 0, 0x58000000, false); g.pose().popMatrix();
		g.pose().pushMatrix(); g.pose().translate(o, o); g.pose().scale(e); g.text(police, t, 0, 0, 0x70000000, false); g.pose().popMatrix();
		g.pose().pushMatrix(); g.pose().translate(0, 2 * o); g.pose().scale(e); g.text(police, t, 0, 0, 0x90000000, false); g.pose().popMatrix();
		g.pose().scale(e);
		g.text(police, t, 0, 0, c, false);
		g.text(police, t, 0, 0, c & 0xFFFFFF | 0x90000000, false);     // deux fois : le jeu dessine les petites lettres plus maigres qu'un navigateur
		g.pose().popMatrix();
	}

	static void encadre(GuiGraphicsExtractor g, int x, int y, int w, int h, int t, int bord) {
		rect(g, x, y, w, t, bord); rect(g, x, y + h - t, w, t, bord);
		rect(g, x, y + t, t, h - 2 * t, bord); rect(g, x + w - t, y + t, t, h - 2 * t, bord);
	}

	/**
	 * sorti : 0 en place, 1 hors de l'écran. aide : 0 à 1, la touche brille pour se faire remarquer.
	 * Rend le bouton du bandeau, en points d'interface : x, y, largeur, hauteur.
	 */
	static int[] dessiner(GuiGraphicsExtractor g, DeltaTracker delta, String touche, double sorti, double aide, boolean souris) {
		Minecraft mc = Minecraft.getInstance();
		regler();                                                            // sous la taille 3, un peu plus grand que le croquis : le texte doit rester lisible
		int effets = 0;
		if (mc.player != null) for (var x : mc.player.getActiveEffects()) if (x.showIcon()) effets = Math.max(effets, x.getEffect().value().isBeneficial() ? 1 : 2);
		boolean tchat = !mc.options.chatVisibility().get().name().equals("HIDDEN");
		Cle k = new Cle(vues(), e, Math.min(g.guiWidth() * e, mc.getWindow().getWidth()), Math.min(g.guiHeight() * e, mc.getWindow().getHeight()), mc.getLanguageManager().getSelected(), haut, effets,
			tchat ? (int) (mc.options.chatWidth().get() * 280 + 40) + 12 : 0, tchat ? (int) (mc.options.chatHeightUnfocused().get() * 160 + 20) : 0, touche, Interface.option("quetes", 0), Interface.option("quetes", 1));
		if (mise == null || !k.equals(cle)) { mise = preparer(k); cle = k; }
		Mise m = mise;
		long t = System.nanoTime();
		double dt = image == 0 ? 0 : Math.min(0.1, (t - image) / 1e9);
		image = t;
		dehors = sorti > 0.02;
		int[] bouton = { (m.x + m.boutonX) / e, (m.y + p(5)) / e, Math.max(1, p(34) / e), Math.max(1, p(34) / e) };
		if (sorti >= 1) return bouton;

		double mx = souris ? Interface.sourisX("quetes") * e - m.x : -1, my = souris ? Interface.sourisY("quetes") * e - m.y : -1;
		g.pose().pushMatrix();
		g.pose().scale(1F / e);
		g.pose().translate((float) Math.round(m.x + sorti * (m.l + p(24))), m.y);

		// le bandeau
		int hb = p(46), filet = trait(2), fondu = (int) (m.l * 0.4);
		fond(g, 0, 0, m.l, hb - filet, fondu, NUIT_BANDE);
		fond(g, 0, hb - filet, m.l, filet, fondu, FILET);
		int bt = trait(2);
		if (m.lettreL > 0) {
			int ty = p(8.5), th = p(27);
			rect(g, m.lettreX, ty, m.lettreL, th, 0xE60A1826);
			encadre(g, m.lettreX, ty, m.lettreL, th, bt, aide > 0 ? melange(BORD, OR, aide * (0.6 + 0.4 * Math.cos(t / 1e9 * Math.PI * 2))) : BORD);
		}
		int bx = m.boutonX, by = p(5), bc = p(34);
		boolean surBouton = !dehors && dans(mx, my, bx - bt, by - bt, bc + 2 * bt, bc + 2 * bt);
		rect(g, bx - bt, by - bt, bc + 2 * bt, bc + 2 * bt, 0xFF04080D);
		g.fillGradient(bx, by, bx + bc, by + bc, surBouton ? 0xFF24507A : 0xFF16324D, surBouton ? 0xFF12293F : 0xFF0A1826);
		encadre(g, bx, by, bc, bc, bt, surBouton ? 0xFF8CC4EE : BORD);
		signe(g, CHEVRON, bx + (bc - cellule()) / 2, by + (bc - cellule()) / 2, cellule(), 0xFFA9DCF5);

		int f16 = (int) (m.l * 0.16), filetX = p(76), un = trait(1);
		for (int[] b : m.bandes) { fond(g, 0, b[0], m.l, b[1], f16, NUIT); if (b[0] > hb) fond(g, filetX, b[0], m.l - filetX, un, (int) ((m.l - filetX) * 0.4), ENTRE); }
		for (Rangee r : m.rangees) {
			int c = GENRES[r.q.genre];
			fond(g, 0, r.y, m.l, r.h, f16, r.q.suivie ? SUIVIE : NUIT);
			if (r.y > hb) fond(g, filetX, r.y, m.l - filetX, un, (int) ((m.l - filetX) * 0.4), ENTRE);
			if (!dehors && r.q.id > 0 && !r.q.suivie && dans(mx, my, 0, r.y, m.l, r.h)) fond(g, 0, r.y, m.l, r.h, f16, 0x2A6FB0E8);
			if (r.q.suivie) {
				int lt = trait(4), halo = p(12);
				g.blit(RenderPipelines.GUI_TEXTURED, FONDU, m.l - lt - halo, r.y, 0F, 0F, halo, r.h, 64, 4, 64, 4, c & 0xFFFFFF | 0x60000000);
				rect(g, m.l - lt, r.y, lt, r.h, c);
			}
			int s = r.medaille == p(42) ? cellule() : r.medaille, dx = p(22) - (s - r.medaille) / 2, dy = r.rond - (s - r.medaille) / 2;
			// le même signe qu'au-dessus des têtes (demande de Brandon) : « ! » ou étoile, et « ? » quand la quête est à rendre
			int cote = cellule();
			g.blit(RenderPipelines.GUI_TEXTURED, MARQUES[v], dx, dy, (float) ((r.q.genre + (r.q.rendre ? 3 : 0)) * cote), 0F, s, s, cote, cote, cote * 6, cote, 0xFFFFFFFF);
			for (Texte x : r.textes) ecrire(g, x.t, x.x, x.base, x.couleur);
			for (Jauge j : r.jauges) jauge(g, j, c, dt);
			if (r.loin >= 0 && mc.player != null) loin(g, mc.player.getPosition(delta.getGameTimeDeltaPartialTick(false)), mc.player.getViewYRot(delta.getGameTimeDeltaPartialTick(false)), r, dt);
		}
		for (Texte x : m.textes) ecrire(g, x.t, x.x, x.base, x.couleur);
		for (Object[] i : m.icones) icone(g, (Entete) i[0], (int) i[1]);
		g.pose().popMatrix();
		return bouton;
	}

	private static void jauge(GuiGraphicsExtractor g, Jauge j, int c, double dt) {
		double v = parts.getOrDefault(j.cle, j.part);
		v = Math.abs(v - j.part) < 0.002 ? j.part : v + (j.part - v) * (1 - Math.exp(-7 * dt));
		parts.put(j.cle, v);
		int h = Math.max(3, p(7)), un = trait(1);
		rect(g, j.x - un, j.y - un, j.l + 2 * un, h + 2 * un, 0xFF35506A);
		rect(g, j.x, j.y, j.l, h, 0xFF050B12);
		int w = (int) Math.round(j.l * v);
		if (w > 0) rect(g, j.x, j.y, w, h, c);
	}

	/** La flèche tourne avec le regard, à chaque image ; la distance n'est réécrite que quand elle change. */
	private static void loin(GuiGraphicsExtractor g, Vec3 moi, float regard, Rangee r, double dt) {
		Lieu b = r.q.lieu;
		double dx = b.a + 0.5 - moi.x, dz = b.b + 0.5 - moi.z, d = b.genre == 1 ? Math.hypot(dx, dz) : b.a;
		boolean ici = b.genre != 2 && d < 4;
		int n = b.genre == 2 ? -2 : ici ? -1 : d < 1000 ? (int) Math.round(d) : 1000 + (int) Math.round(d / 100);
		if (n != r.dit || r.ecrit == null) {
			r.dit = n;
			r.ecrit = suite(n == -2 ? tr("ailleurs") : n == -1 ? tr("ici") : d < 1000 ? tr("metres", n) : tr("km", String.format(Locale.ROOT, "%.1f", d / 1000).replace('.', tr("virgule").charAt(0))), DISTANCE);
			r.point = b.genre == 1 && !ici;
		}
		int x = p(76);
		if (r.point) {
			double vrai = Math.toDegrees(Math.atan2(-dx, dz)) - regard, a = angles.getOrDefault(r.q.id, vrai), ecart = tour(vrai - a);
			a = Math.abs(ecart) < 0.2 ? vrai : a + ecart * (1 - Math.exp(-16 * dt));
			angles.put(r.q.id, a);
			int c = cellule();
			g.pose().pushMatrix();
			g.pose().translate(x + p(20) / 2F, r.loin + p(22) / 2F);
			g.pose().rotate((float) Math.toRadians(tour(a)));
			g.pose().translate(-c / 2F, -c / 2F);
			signe(g, POINTE, 0, 0, c, FLECHE);
			g.pose().popMatrix();
			x += p(28);
		} else angles.remove(r.q.id);
		ecrire(g, r.ecrit, x, base(r.loin, 22, 22), LOIN);
	}
	private static double tour(double a) { a %= 360; return a >= 180 ? a - 360 : a < -180 ? a + 360 : a; }

	/** Le petit dessin d'une ligne d'événement : un caractère d'une police du pack d'Elyndra ou du jeu, rien d'autre. */
	private static void icone(GuiGraphicsExtractor g, Entete x, int milieu) {
		if (x.icone.isEmpty()) return;
		Identifier id = x.police.isEmpty() ? null : Identifier.tryParse(x.police);
		boolean permis = id != null && (id.getNamespace().equals(ElyndraClient.MOD) || id.getNamespace().equals("minecraft"));
		Component c = Component.literal(x.icone).withStyle(s -> permis ? s.withFont(new FontDescription.Resource(id)) : s);
		float k = Math.max(1, Math.round(3 * f));
		g.pose().pushMatrix();
		g.pose().translate(p(43) - x.largeur * k / 2, milieu - 4 * k);
		g.pose().scale(k);
		g.text(Minecraft.getInstance().font, c, 0, 0, 0xFF000000 | x.couleurIcone, false);
		g.pose().popMatrix();
	}

	static int melange(int a, int b, double k) {
		int r = 0;
		for (int s = 0; s < 32; s += 8) r |= (int) Math.round((a >>> s & 255) + ((b >>> s & 255) - (a >>> s & 255)) * Math.clamp(k, 0, 1)) << s;
		return r;
	}

	// ------------------------------------------------------------------ souris

	private static boolean dans(double mx, double my, int x, int y, int w, int h) { return mx >= x && mx < x + w && my >= y && my < y + h; }

	/** Un clic gauche, souris visible (points d'interface). Vrai : une demande est partie. Le serveur décide ; l'affichage change quand il répond. */
	static boolean clic(double x, double y) {
		if (!present() || mise == null || dehors) return false;
		for (Rangee r : mise.rangees) if (dans(x * e - mise.x, y * e - mise.y, 0, r.y, mise.l, r.h)) {
			long t = System.currentTimeMillis();
			if (r.q.id <= 0 || r.q.suivie || t - demande < 320 || !Serveur.suivre(r.q.id)) return false;
			demande = t;
			return true;
		}
		return false;
	}

	/** Pour les essais : le panneau (n = -1) ou la rangée n, en pixels de l'écran (x, y, largeur, hauteur, numéro de la quête, suivie). */
	public static int @Nullable [] zone(int n) {
		if (mise == null || n >= mise.rangees.size()) return null;
		if (n < 0) return new int[] { mise.x, mise.y, mise.l, mise.h, 0, 0 };
		Rangee r = mise.rangees.get(n);
		return new int[] { mise.x, mise.y + r.y, mise.l, r.h, r.q.id, r.q.suivie ? 1 : 0 };
	}
}
