package fr.elyndra.client;

import java.net.UnknownHostException;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.network.EventLoopGroupHolder;
import org.jspecify.annotations.Nullable;

/**
 * « Rejoindre Elyndra » : la porte, à la place de la liste des serveurs de Minecraft (choix de Brandon, 24/12/2026).
 * Le même portail, le même logo au même endroit et les mêmes boutons que le menu ; en dessous, l'état du serveur.
 *
 * L'état se met à jour tout seul. « Actualiser » ne remplace « Entrer dans Elyndra » que si le serveur ne répond pas.
 * Images : outils/rejoindre.py.
 */
public final class EcranRejoindre extends Screen {
	/** Essais automatiques seulement : une autre adresse. */
	public static @Nullable String adresseEssai;

	private static final String ADRESSE = "elyndra.mine.fun";
	private static final int LARGEUR = 280, PAUSE_MS = 10_000, REPONSE_MS = 8_000;
	private static final int OR = 0xFFF0D79A, BLANC = 0xFFFFFFFF, GRIS = 0xFFB4A8CC, VERT = 0xFF7CF08C, ROUGE = 0xFFFF8A7A, NUIT = 0xFF110B20;
	private static final String[] LISSES = { "fond", "tourbillon_1", "tourbillon_2", "tourbillon_3", "tourbillon_4", "lueur", "poulet" };
	/** Durée d'un tour de chaque tourbillon, comme dans le menu. */
	private static final double[] TOURS = { 70, 46, 30, 18 };

	public enum Etat { CHERCHE, OUVERT, FERME }

	private final ServerStatusPinger sonde = new ServerStatusPinger();
	private final Component titre = degrade("ELYNDRA", 0xC9A8FF, 0xF6C95C);
	private @Nullable ServerData enCours;
	private long demandeA, prochaine;
	private boolean unRate;
	private Etat etat = Etat.CHERCHE;
	private String devise = "";
	private int joueurs = -1, places;
	private long ping;
	private Bouton principal;

	public EcranRejoindre() {
		super(Component.literal("Rejoindre Elyndra"));
	}

	/** Appelé pour chaque écran ouvert (voir mixin/GuiMixin) : la liste des serveurs devient la porte d'Elyndra. */
	public static @Nullable Screen remplacer(@Nullable Screen ecran) {
		return ecran != null && ecran.getClass() == JoinMultiplayerScreen.class ? new EcranRejoindre() : ecran;
	}

	private static Identifier image(String nom) {
		return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/rejoindre/" + nom + ".png");
	}

	/** Les images étirées sont lissées (les autres restent en gros pixels nets). */
	static void enregistrer(TextureManager textures) {
		for (String n : LISSES) textures.registerAndLoad(image(n), new EcranChargement.ImageDuMod(image(n), "/assets/elyndra/textures/gui/rejoindre/" + n + ".png"));
	}

	private static Component degrade(String s, int a, int b) {
		MutableComponent c = Component.empty();
		for (int i = 0; i < s.length(); i++) {
			float t = i / (float) (s.length() - 1);
			int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t), v = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t),
				u = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
			c.append(Component.literal(s.substring(i, i + 1)).withColor(r << 16 | v << 8 | u));
		}
		return c;
	}

	public Etat etat() { return etat; }

	@Override
	protected void init() {
		int x = (width - LARGEUR) / 2, y = height / 2 + 82;
		principal = addRenderableWidget(new Bouton(x, y, 182, Component.empty(), b -> agir()));
		addRenderableWidget(new Bouton(x + 188, y, 92, Component.literal("Retour"), b -> onClose()));
		libeller();
		setInitialFocus(principal);
	}

	private void libeller() {
		principal.setMessage(Component.literal(etat == Etat.FERME ? "Actualiser" : "Entrer dans Elyndra"));
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(new TitleScreen());
	}

	@Override
	public void removed() {
		enCours = null;
		prochaine = 0;
		sonde.removeAll();
	}

	/** Le bouton principal : entrer, ou redemander tout de suite si le serveur ne répondait pas. */
	public void agir() {
		if (etat == Etat.FERME) {
			if (enCours == null) demander();
			return;
		}
		ServerData s = serveur();
		ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(s.ip), s, false, null);
	}

	/** Elyndra tel qu'il est dans la liste du joueur (son choix pour le pack de textures y est gardé), sinon tout neuf. */
	private ServerData serveur() {
		if (adresseEssai == null) {
			ServerList l = new ServerList(minecraft);
			l.load();
			for (int i = 0; i < l.size(); i++) if (PackServeur.estElyndra(l.get(i).ip)) return l.get(i);
		}
		ServerData s = new ServerData("Elyndra", adresseEssai != null ? adresseEssai : ADRESSE, ServerData.Type.OTHER);
		if (adresseEssai != null) s.setResourcePackStatus(ServerData.ServerPackStatus.ENABLED);
		return s;
	}

	// ------------------------------------------------------------------ l'état du serveur

	private void demander() {
		ServerData d = new ServerData("Elyndra", adresseEssai != null ? adresseEssai : ADRESSE, ServerData.Type.OTHER);
		enCours = d;
		demandeA = System.currentTimeMillis();
		sonde.removeAll();
		Minecraft mc = minecraft;
		// Trouver l'adresse peut prendre du temps : jamais sur le fil du jeu.
		Thread.ofVirtual().name("elyndra-etat").start(() -> {
			try {
				sonde.pingServer(d, () -> {}, () -> mc.execute(() -> reponse(d)), EventLoopGroupHolder.remote(mc.options.useNativeTransport()));
			} catch (UnknownHostException e) {
				mc.execute(() -> echec(d));
			} catch (Exception e) {
				ElyndraClient.LOG.warn("[Elyndra] État du serveur : {}", e.toString());
				mc.execute(() -> echec(d));
			}
		});
	}

	private void reponse(ServerData d) {
		if (d != enCours) return;
		enCours = null;
		unRate = false;
		prochaine = System.currentTimeMillis() + PAUSE_MS;
		joueurs = d.players == null ? -1 : Math.max(0, d.players.online());
		places = d.players == null ? 0 : d.players.max();
		ping = d.ping;
		devise = "";
		String m = d.motd == null ? "" : ChatFormatting.stripFormatting(d.motd.getString());
		if (m != null) for (String l : m.split("\n")) if (!l.isBlank()) devise = l.strip();
		changer(Etat.OUVERT);
	}

	private void echec(ServerData d) {
		if (d != enCours) return;
		enCours = null;
		// Une seule réponse perdue alors que tout allait bien : on revérifie avant de dire que c'est fermé.
		if (etat == Etat.OUVERT && !unRate) {
			unRate = true;
			prochaine = System.currentTimeMillis() + 1500;
			return;
		}
		prochaine = System.currentTimeMillis() + PAUSE_MS;
		changer(Etat.FERME);
	}

	private void changer(Etat e) {
		if (etat == e) return;
		etat = e;
		if (principal != null) libeller();
	}

	@Override
	public void tick() {
		sonde.tick();
		long t = System.currentTimeMillis();
		ServerData d = enCours;
		if (d == null) {
			if (t >= prochaine) demander();
		} else if (t - demandeA > REPONSE_MS || d.motd != null && d.motd.getContents() instanceof TranslatableContents c && c.getKey().equals("multiplayer.status.cannot_connect")) {
			echec(d);
		}
	}

	// ------------------------------------------------------------------ dessin

	/** Le portail du menu (mêmes couleurs, tailles et vitesses que title_screen.txt de FancyMenu). */
	@Override
	public void extractBackground(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt) {
		g.fill(0, 0, width, height, NUIT);
		int r = (int) Math.ceil(Math.hypot(width * 0.5, height * 0.58) * 0.68);
		carre(g, "fond", width / 2, Math.round(height * 0.42F), r, 512);
		float cx = width / 2.0F, cy = height * 0.44F, demi = height * 0.59F;
		double t = System.nanoTime() / 1.0e9;
		for (int i = 0; i < TOURS.length; i++) {
			g.pose().pushMatrix();
			g.pose().translate(cx, cy);
			g.pose().rotate((float) (-(t % TOURS[i]) / TOURS[i] * Math.PI * 2.0));
			g.pose().scale(demi / 128.0F, demi / 128.0F);
			carre(g, "tourbillon_" + (i + 1), 0, 0, 128, 256);
			g.pose().popMatrix();
		}
		carre(g, "lueur", Math.round(cx), Math.round(cy), Math.round(demi * 0.6F), 256);
	}

	private static void carre(GuiGraphicsExtractor g, String nom, int x, int y, int demi, int taille) {
		g.blit(RenderPipelines.GUI_TEXTURED, image(nom), x - demi, y - demi, 0.0F, 0.0F, demi * 2, demi * 2, taille, taille, taille, taille, BLANC);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt) {
		super.extractRenderState(g, sourisX, sourisY, dt);
		// Le logo, exactement là où il est dans le menu
		g.blit(RenderPipelines.GUI_TEXTURED, EcranChargement.LOGO, (width - 178) / 2, height / 2 - 109, 0.0F, 0.0F, 179, 120, 900, 603, 900, 603, BLANC);
		int x = (width - LARGEUR) / 2, y = height / 2 + 20, tx = x + 60, droite = x + LARGEUR - 10;
		g.blit(RenderPipelines.GUI_TEXTURED, image("cadre"), x, y, 0.0F, 0.0F, LARGEUR, 56, LARGEUR, 56, LARGEUR, 56, BLANC);
		carre(g, "poulet", x + 28, y + 28, 20, 256);
		g.text(font, titre, tx, y + 10, BLANC, true);

		String mot = etat == Etat.OUVERT ? "Ouvert" : etat == Etat.FERME ? "Fermé" : "Recherche";
		int couleur = etat == Etat.OUVERT ? VERT : etat == Etat.FERME ? ROUGE : GRIS, bx = droite - 14, mx = bx - 6 - font.width(mot);
		g.text(font, Component.literal(mot), mx, y + 10, couleur, true);
		g.fill(mx - 7, y + 12, mx - 3, y + 16, couleur);
		int force = etat != Etat.OUVERT ? 0 : ping < 150 ? 5 : ping < 300 ? 4 : ping < 600 ? 3 : ping < 1000 ? 2 : 1;
		for (int i = 0; i < 5; i++) g.fill(bx + i * 3, y + 15 - i, bx + i * 3 + 2, y + 17, i < force ? 0xFF46E65A : 0xFF54466E);

		String haut, bas;
		if (etat == Etat.OUVERT) {
			haut = devise.isEmpty() ? "Le royaume t'attend." : devise;
			bas = joueurs < 0 ? "" : joueurs == 0 ? "Personne en jeu pour l'instant" : places > 0 && joueurs >= places ? "Complet : " + joueurs + " joueurs en jeu" : joueurs == 1 ? "1 joueur en jeu" : joueurs + " joueurs en jeu";
		} else if (etat == Etat.FERME) {
			haut = "Le serveur ne répond pas.";
			long s = Math.max(1, (prochaine - System.currentTimeMillis() + 999) / 1000);
			bas = enCours != null ? "Nouvel essai en cours…" : "Nouvel essai tout seul dans " + s + " s";
		} else {
			haut = "Le portail s'ouvre…";
			bas = "On demande au serveur s'il est là.";
		}
		int place = droite - tx;
		g.text(font, Component.literal(font.plainSubstrByWidth(haut, place)), tx, y + 28, etat == Etat.OUVERT ? OR : BLANC, true);
		g.text(font, Component.literal(font.plainSubstrByWidth(bas, place)), tx, y + 40, GRIS, true);
	}

	/** Un bouton du menu, de la largeur voulue : les deux bouts de l'image gardent leurs coins. */
	private static final class Bouton extends Button {
		Bouton(int x, int y, int largeur, Component texte, OnPress action) {
			super(x, y, largeur, 20, texte, action, DEFAULT_NARRATION);
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int sourisX, int sourisY, float dt) {
			boolean vif = isHoveredOrFocused() && active;
			Identifier i = image(!active ? "bouton_inactif" : isHovered() ? "bouton_survol" : "bouton_normal");
			int l = getWidth(), a = l / 2, b = l - a;
			g.blit(RenderPipelines.GUI_TEXTURED, i, getX(), getY(), 0.0F, 0.0F, a, 20, a, 20, 200, 20, BLANC);
			g.blit(RenderPipelines.GUI_TEXTURED, i, getX() + a, getY(), 200.0F - b, 0.0F, b, 20, b, 20, 200, 20, BLANC);
			g.centeredText(Minecraft.getInstance().font, getMessage(), getX() + l / 2, getY() + 6, vif ? 0xFFF7E6B8 : 0xFFECE6F7);
		}
	}
}
