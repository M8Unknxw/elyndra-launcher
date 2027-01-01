package fr.elyndra.client;

import static fr.elyndra.client.Chat.tr;
import static fr.elyndra.client.Suivi.p;

import fr.elyndra.client.Chat.Canal;
import fr.elyndra.client.Chat.Fiche;
import fr.elyndra.client.Chat.Onglet;
import fr.elyndra.client.Chat.Qui;
import fr.elyndra.client.mixin.ChatScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * L'écran où l'on écrit : les onglets en haut, les lignes du jeu, le canal et le champ juste dessous. C'est toujours le ChatScreen du jeu : historique (flèches), suggestions
 * de commandes, brouillon, lit, narrateur et envoi signé viennent de lui. Nous changeons où c'est, à quoi ça ressemble, et où part ce qu'on écrit.
 *
 * Tout l'écran suit la place et la taille du module « tchat » : on dessine et on clique « là où il croit être » ({@link Interface#passage}).
 */
final class EcranChat extends ChatScreen {
	private record Zone(String nom, int x, int y, int w, int h, Runnable geste) {}
	private record Objet(int slot, String mot) {}
	/** Les aides du jeu se posent douze points au-dessus du bas de cet écran-là : ici, juste au-dessus de notre champ. */
	private static final class Bas extends Screen { Bas(int l, int h) { super(Component.empty()); width = l; height = h; } }
	private static final int CHAMP = 39, HAUT = 14, ONGLETS = 13, ENCRE = 0xFA070D15;      // en points : le bas des lignes est à 40 du bas de l'écran

	private final List<Zone> zones = new ArrayList<>();
	private final List<Objet> objets = new ArrayList<>();
	private boolean canaux, sac, emojis, glisse;
	private @Nullable Qui qui;
	private int quiX, quiY;
	private List<Qui> noms = List.of();                                   // ceux qu'on propose après un « @ »
	private int nom;
	private double ox, oy, os = 1, mx, my;                                // le passage, et la souris vue d'ici (points)
	private int e = 4, large = 330;

	EcranChat(String debut, boolean brouillon, boolean ferme) { super(debut, brouillon, ferme); }

	@Override
	protected void init() {
		super.init();
		input.setY(height - CHAMP + 3);
		var peut = minecraft.player.chatAbilities();
		CommandSuggestions c = new CommandSuggestions(minecraft, new Bas(width, height - CHAMP + HAUT + 1), input, font, false, false, 1, 10, true, 0xD0070D15);
		c.setAllowHiding(false);
		c.setAllowSuggestions(false);
		c.setRestrictions(peut.canSendMessages(), peut.canSendCommands());
		aides(c);
		c.updateCommandInfo();
		input.setResponder(this::change);
		input.addFormatter((t, i) -> Emojis.champ(t));
		Chat.lu();
		ChatLignes.verifier();
		placer();
	}
	private CommandSuggestions aides() { return ((ChatScreenAccessor) (Object) this).elyndra$aides(); }
	private void aides(CommandSuggestions c) { ((ChatScreenAccessor) (Object) this).elyndra$aides(c); }
	private ChatComponent.DisplayMode mode() { return minecraft.player.chatAbilities().hasAnyRestrictions() ? ChatComponent.DisplayMode.FOREGROUND_RESTRICTED : ChatComponent.DisplayMode.FOREGROUND; }
	private ChatComponent chat() { return minecraft.gui.hud.getChat(); }

	// ------------------------------------------------------------------ écrire

	private static final Pattern A_QUI = Pattern.compile("/(?:msg|w|tell|m|t|whisper) (\\w{1,16}) ");
	/** Ce que fait le jeu quand le champ change, et nos raccourcis : « /g » puis espace choisit le groupe, sans rien écrire. */
	private void change(String s) {
		for (Canal c : Canal.values()) if (s.equals(c.court) && Chat.ouvert(c) && (c != Canal.PRIVE || Chat.cible() != null)) { Chat.choisir(c); input.setValue(""); return; }
		Matcher m = A_QUI.matcher(s);
		if (m.matches() && !Chat.gele()) { Chat.ecrireA(new Qui(new java.util.UUID(0, 0), m.group(1))); input.setValue(""); return; }
		int c = input.getCursorPosition();
		if (!commande() && c > 0 && c <= s.length() && s.charAt(c - 1) == ' ') {       // un raccourci, puis espace : l'emoji
			String avant = Emojis.remplacer(s.substring(0, c));
			if (!avant.equals(s.substring(0, c))) { input.setValue(avant + s.substring(c)); input.moveCursorTo(avant.length(), false); return; }
		}
		proposer();
		aides().setAllowSuggestions(true);
		aides().updateCommandInfo();
		isDraft = false;
	}
	/** Où commence le « @ » en train de s'écrire, -1 sinon. */
	private int arobase() {
		int c = Math.min(input.getCursorPosition(), input.getValue().length()), d = input.getValue().lastIndexOf('@', c - 1);
		return c == 0 || d < 0 || commande() || d > 0 && input.getValue().charAt(d - 1) != ' ' || !input.getValue().substring(d + 1, c).matches("[\\w.*]{0,20}") ? -1 : d;
	}
	private String debutNom() { return input.getValue().substring(arobase() + 1, Math.min(input.getCursorPosition(), input.getValue().length())).toLowerCase(java.util.Locale.ROOT); }
	private void proposer() {
		List<Qui> avant = noms;
		if (arobase() < 0) noms = List.of();
		else { String d = debutNom(); noms = Chat.presents().stream().filter(q -> !Chat.moi(q) && q.nom().toLowerCase(java.util.Locale.ROOT).startsWith(d)).limit(7).toList(); }
		if (!noms.equals(avant)) nom = 0;
	}
	private void taguer(Qui q) {
		int d = arobase(), c = Math.min(input.getCursorPosition(), input.getValue().length());
		if (d < 0) return;
		String v = input.getValue(), debut = v.substring(0, d) + "@" + q.nom() + " ", suite = v.substring(c).stripLeading();
		if (debut.length() + suite.length() > 256) return;
		noms = List.of();
		input.setValue(debut + suite);
		input.moveCursorTo(debut.length(), false);
		setFocused(input);
		son();
	}
	private boolean commande() { return input.getValue().stripLeading().startsWith("/"); }

	@Override
	public void handleChatInput(String s, boolean garder) {
		String t = normalizeChatMessage(s);
		if (t.isEmpty() || t.startsWith("/")) { super.handleChatInput(s, garder); return; }
		t = Emojis.remplacer(t);
		String part = t;
		for (Objet o : objets) part = part.replaceFirst(Pattern.quote(o.mot), "[objet:" + o.slot + "]");
		objets.clear();
		if (Chat.canal() == Canal.GENERAL) super.handleChatInput(part, false); else Chat.parler(part);
		if (garder) chat().addRecentChat(t);
	}

	/** Écrit [son nom] dans le champ ; à l'envoi, seul le numéro de la case part. */
	private void montrer(int slot, ItemStack s) {
		StringBuilder b = new StringBuilder();
		s.getHoverName().getString().codePoints().filter(c -> Character.getType(c) != Character.PRIVATE_USE && c != '§').forEach(b::appendCodePoint);
		String mot = "[" + b.toString().strip() + "]";
		if (objets.size() >= 3 || input.getValue().length() + mot.length() > 240) { Chat.dire(tr("trop_objets")); return; }
		String v = input.getValue();
		if (!v.isEmpty() && !v.endsWith(" ") && input.getCursorPosition() == v.length()) input.insertText(" ");
		input.insertText(mot + " ");
		objets.add(new Objet(slot, mot));
		son();
	}
	private void son() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)); }
	private void fermer() { canaux = sac = emojis = false; qui = null; Chat.oublierFiche(); }

	@Override
	public boolean keyPressed(KeyEvent k) {
		if (k.key() == GLFW.GLFW_KEY_ESCAPE && (canaux || sac || emojis || qui != null)) { fermer(); return true; }
		if (!noms.isEmpty() && arobase() >= 0) {                              // flèches pour choisir ; Tab ou Entrée pour prendre, sauf si le pseudo est déjà écrit en entier
			boolean entree = k.key() == GLFW.GLFW_KEY_ENTER || k.key() == GLFW.GLFW_KEY_KP_ENTER;
			String d = debutNom();
			if (k.key() == GLFW.GLFW_KEY_ESCAPE) { noms = List.of(); return true; }
			if (k.key() == GLFW.GLFW_KEY_UP || k.key() == GLFW.GLFW_KEY_DOWN) { nom = Math.floorMod(nom + (k.key() == GLFW.GLFW_KEY_UP ? -1 : 1), noms.size()); return true; }
			if (k.key() == GLFW.GLFW_KEY_TAB && !k.hasShiftDown() || entree && !d.isEmpty() && noms.stream().noneMatch(q -> q.nom().equalsIgnoreCase(d))) { taguer(noms.get(Math.min(nom, noms.size() - 1))); return true; }
		}
		// Tab : champ vide, le canal d'après ; dans une commande ou au milieu d'un mot, il complète comme dans le jeu. Maj + Tab change de canal même en écrivant.
		if (k.key() == GLFW.GLFW_KEY_TAB && !commande() && (input.getValue().isEmpty() || k.hasShiftDown())) { Chat.suivant(input.getValue().isEmpty() && k.hasShiftDown() ? -1 : 1); return true; }
		return super.keyPressed(k);
	}
	@Override public void removed() { super.removed(); Chat.oublierFiche(); }

	// ------------------------------------------------------------------ où

	private int hautLignes() { return ChatLignes.hauteurPoints(true); }
	private void placer() {
		Interface.Passage q = Interface.passage("tchat");
		os = q.s(); ox = q.x(); oy = q.y();
		large = ChatLignes.largeurPoints();
		double haut = oy + (height - 40 - hautLignes() - ONGLETS) * os, bas = oy + (height - CHAMP + HAUT + 1) * os, droite = ox + large * os;
		if (bas > height) oy -= bas - height;                             // ouvert, il est plus haut que fermé : il reste dans l'écran
		if (haut < 1) oy += 1 - haut;
		if (droite > width) ox = Math.max(0, ox - (droite - width));
	}
	private double dedansX(double x) { return (x - ox) / os; }
	private double dedansY(double y) { return (y - oy) / os; }
	/** Ce point de l'écran est sur le chat : les boutons d'interface qui seraient dessous ne réagissent pas. */
	boolean dessus(double x, double y) {
		double a = dedansX(x), b = dedansY(y);
		return a >= 0 && a < large && b >= height - 40 - hautLignes() - ONGLETS && b < height - CHAMP + HAUT || zone(a * e, b * e) != null;
	}

	// ------------------------------------------------------------------ dessin

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
		Suivi.regler();
		e = Polices.echelle();
		placer();
		mx = dedansX(minecraft.mouseHandler.getScaledXPos(minecraft.getWindow()));
		my = dedansY(minecraft.mouseHandler.getScaledYPos(minecraft.getWindow()));
		zones.clear();
		g.pose().pushMatrix();
		g.pose().translate((float) ox, (float) oy);
		g.pose().scale((float) os);
		pixels(g, () -> fond(g));
		chat().extractRenderState(g, font, minecraft.gui.hud.getGuiTicks(), sx, sy, mode(), false);
		if (Chat.pseudo(style(mx, my)) != null && zone(mx * e, my * e) == null) g.requestCursor(com.mojang.blaze3d.platform.cursor.CursorTypes.POINTING_HAND);
		int[] c = new int[2];
		pixels(g, () -> champ(g, c));
		input.setX(c[0]);
		input.setWidth(Math.max(20, c[1] - c[0]));
		input.setTextColor(commande() ? Tera.ORCLAIR : Chat.canal().couleur);
		for (var x : children()) if (x instanceof Renderable r) r.extractRenderState(g, (int) mx, (int) my, d);
		if (canaux || sac || emojis || qui != null || !noms.isEmpty() || !Chat.mot().isEmpty()) {
			g.nextStratum();
			pixels(g, () -> { mot(g); if (canaux) canaux(g); if (emojis) emojis(g); if (!noms.isEmpty() && libre()) noms(g); if (qui != null) { if (Chat.mots() != null) signaler(g); else joueur(g); } });
			if (sac) sac(g, sx, sy);
		}
		g.nextStratum();
		aides().extractRenderState(g, (int) mx, (int) my);
		g.pose().popMatrix();
	}
	private void pixels(GuiGraphicsExtractor g, Runnable r) { g.pose().pushMatrix(); g.pose().scale(1F / e); try { r.run(); } finally { g.pose().popMatrix(); } }
	private boolean souris(int x, int y, int w, int h) { double a = mx * e, b = my * e; return a >= x && a < x + w && b >= y && b < y + h; }
	private @Nullable Zone zone(double a, double b) { for (int i = zones.size() - 1; i >= 0; i--) { Zone z = zones.get(i); if (a >= z.x && a < z.x + z.w && b >= z.y && b < z.y + z.h) return z; } return null; }
	private boolean poser(String nom, int x, int y, int w, int h, Runnable geste) { zones.add(new Zone(nom, x, y, w, h, geste)); return souris(x, y, w, h); }
	private boolean libre() { return !canaux && !sac && !emojis && qui == null; }

	/** Le fond, doux, et les onglets. L'opacité suit « Opacité de l'arrière-plan du texte » du jeu. */
	private void fond(GuiGraphicsExtractor g) {
		int l = large * e, haut = (height - 40 - hautLignes()) * e, bas = (height - 40) * e, o = haut - ONGLETS * e, un = Suivi.trait(1), b = Suivi.trait(2);
		int a = (int) Math.round(255 * Math.clamp(.80 + .3 * minecraft.options.textBackgroundOpacity().get(), 0, .97));
		Suivi.rect(g, 0, haut, l, bas - haut, a << 24 | 0x070D15);
		Suivi.rect(g, 0, o, l, haut - o, ENCRE);
		Suivi.rect(g, 0, haut - un, l, un, Tera.LISERE);
		Suivi.rect(g, l - un, o, un, bas - o, 0x8035506A);
		Suivi.rect(g, 0, o, l, un, 0x8035506A);
		int x = p(4), my2 = (o + haut) / 2;
		for (Onglet t : Onglet.values()) {
			boolean ici = t == Chat.onglet();
			int n = t == Onglet.TOUT || t == Onglet.SYSTEME ? 0 : Chat.nonLus(t), lm = Tera.large(t.nom(), Suivi.FIN), w = lm + p(26) + (n > 0 ? p(26) : 0);
			boolean s = poser("onglet." + t.name().toLowerCase(java.util.Locale.ROOT), x, o, w, haut - o, () -> { Chat.choisir(t); son(); });
			if (ici) { g.fillGradient(x, o + un, x + w, haut - un, 0x10000000 | t.couleur & 0xFFFFFF, 0x4C000000 | t.couleur & 0xFFFFFF); Suivi.rect(g, x, haut - b, w, b, t.couleur); }
			else if (s) Suivi.rect(g, x, o + un, w, haut - o - 2 * un, 0x14FFFFFF);
			Tera.texte(g, t.nom(), Suivi.FIN, x + p(13), my2, ici ? Tera.CLAIR : s ? Tera.DOUX : Tera.PALE);
			if (n > 0) {
				int k = p(24), px = x + p(13) + lm + p(8), py = my2 - k / 2;
				Suivi.rect(g, px, py, Math.max(k, Tera.large(n > 9 ? "9+" : "" + n, Suivi.LETTRE) + p(8)), k, t.couleur);
				Rencontre.lettre(g, n > 9 ? "9+" : "" + n, Suivi.LETTRE, px + (k - Tera.large(n > 9 ? "9+" : "" + n, Suivi.LETTRE)) / 2, Suivi.base(my2, 0, 19));
			}
			x += w + p(4);
		}
	}

	/** Le canal à gauche, le champ à sa couleur, les emojis et le sac à droite. Rend où commence et finit le texte, en points. */
	private void champ(GuiGraphicsExtractor g, int[] ou) {
		boolean cmd = commande();
		int l = (cmd ? Math.max(large, (int) ((width - ox) / os)) : large) * e, y = (height - CHAMP) * e, h = HAUT * e, b = Suivi.trait(2), m = y + h / 2;      // une commande prend toute la largeur, comme dans le jeu
		Canal k = Chat.canal();
		int c = cmd ? Tera.OR : k.couleur, rvb = c & 0xFFFFFF;
		String nom = cmd ? tr("commande") : k == Canal.PRIVE && Chat.cible() != null ? tr("prive_a", Chat.cible().nom()) : k == Canal.EQUIPE && !Chat.gele() ? tr("equipe_a", Chat.cibleGele()) : k.nom();
		int w = Tera.large(nom, Suivi.GRAS) + p(24) + p(20);
		Suivi.rect(g, 0, y, l, h, ENCRE);
		Suivi.rect(g, 0, y, l, h, 0x12000000 | rvb);
		boolean s = poser("canal", 0, y, w, h, () -> { boolean o = !canaux; fermer(); canaux = o; son(); });
		g.fillGradient(0, y, w, y + h, (s || canaux ? 0x70000000 : 0x50000000) | rvb, (s || canaux ? 0x48000000 : 0x28000000) | rvb);
		Tera.texte(g, nom, Suivi.GRAS, p(12), m, c);
		int fx = w - p(18), t = Suivi.trait(2);
		for (int i = 0; i < 4; i++) Suivi.rect(g, fx - (3 - i) * t, m - 2 * t + i * t, (7 - 2 * i) * t - (3 - i) * 0, t, i == 0 ? 0 : 0xC0000000 | rvb);      // une petite pointe
		Suivi.encadre(g, 0, y, l, h, b, 0xE0000000 | rvb);
		Suivi.rect(g, w, y, b, h, 0xE0000000 | rvb);
		int q = h, sx = l - q;
		boolean d = poser("sac", sx, y, q, h, () -> { boolean o = !sac; fermer(); sac = o; son(); });
		if (d || sac) Suivi.rect(g, sx, y + b, q - b, h - 2 * b, 0x30FFFFFF);
		Tera.signe(g, "sac", sx + q / 2, m, 24, d || sac ? Tera.ORCLAIR : Tera.SIGNE);
		if (d && libre()) bulle(g, tr("montrer"), sx + q, y);
		int ex = sx - q;
		boolean v = poser("emojis", ex, y, q, h, () -> { boolean o = !emojis; fermer(); emojis = o; son(); });
		if (v || emojis) Suivi.rect(g, ex, y + b, q, h - 2 * b, 0x30FFFFFF);
		Emojis.dessiner(g, Emojis.BOUTON, ex + q / 2, m, p(24) / .62, v || emojis ? Tera.ORCLAIR : Tera.SIGNE);
		if (v && libre()) bulle(g, tr("emojis"), sx + q, y);
		ou[0] = (w + b) / e + 4;
		ou[1] = ex / e - 2;
		if (!input.getValue().isEmpty()) return;
		String aide = k == Canal.EQUIPE ? tr(Chat.gele() ? "aide.gele" : "aide.equipe") : k == Canal.PRIVE && Chat.cible() == null ? tr("a_qui") : tr("aide." + k.id(), k == Canal.VILLE ? Chat.ville() : "");
		if (Chat.lecture() && (k == Canal.GROUPE || k == Canal.VILLE)) aide += " " + tr("lu_equipe");
		int ax = ou[0] * e + p(34), place = ex - ax - p(8), tab = Tera.large(tr("tab"), Suivi.FIN);
		Tera.coupe(g, aide, Suivi.FIN, ax, m, place, 0x90000000 | rvb);
		if (!Chat.gele() && Tera.large(aide, Suivi.FIN) + tab + p(40) < place) Tera.droite(g, tr("tab"), Suivi.FIN, ex - p(12), m, 0xFF5F7488);
	}
	private void bulle(GuiGraphicsExtractor g, String s, int droite, int bas) {
		int w = Tera.large(s, Suivi.FIN) + p(24), h = p(34), y = bas - h - p(8);
		g.nextStratum();
		Suivi.rect(g, droite - w, y, w, h, 0xF4070D15);
		Suivi.encadre(g, droite - w, y, w, h, Suivi.trait(1), Tera.LISERE);
		Tera.texte(g, s, Suivi.FIN, droite - w + p(12), y + h / 2, Tera.CLAIR);
	}
	private void mot(GuiGraphicsExtractor g) { if (!Chat.mot().isEmpty()) Chat.etiquette(g, Chat.mot(), null, 0, (height - CHAMP + HAUT + 1) * e, p(36), Tera.REFUS); }

	private void cadre(GuiGraphicsExtractor g, String nom, int x, int y, int w, int h, int teinte) { zones.add(new Zone(nom, x, y, w, h, () -> {})); Suivi.rect(g, x, y, w, h, 0xFF070D15); Tera.fenetre(g, x, y, w, h, teinte); }

	/** Les six canaux, chacun sa couleur, et ce qu'on tape pour y aller. */
	private void canaux(GuiGraphicsExtractor g) {
		List<Canal> liste = java.util.Arrays.stream(Canal.values()).filter(c -> Chat.gele() ? c == Canal.EQUIPE : c != Canal.EQUIPE || Chat.ouvert(c)).toList();
		int rang = p(42), w = p(400), h = liste.size() * rang + p(20), y = (height - CHAMP) * e - h - p(10), x = p(6);
		cadre(g, "canaux", x, y, w, h, Tera.BORD);
		int ry = y + p(10);
		for (Canal c : liste) {
			boolean oui = Chat.ouvert(c) && (c != Canal.PRIVE || Chat.cible() != null), ici = c == Chat.canal();
			boolean s = poser("canal." + c.id(), x + p(6), ry, w - p(12), rang, () -> {
				if (c == Canal.PRIVE && Chat.cible() == null) Chat.dire(tr("a_qui")); else Chat.choisir(c);
				canaux = false;
				son();
			});
			if (ici || s) Suivi.rect(g, x + p(6), ry, w - p(12), rang, ici ? 0x38000000 | c.couleur & 0xFFFFFF : 0x14FFFFFF);
			Suivi.rect(g, x + p(18), ry + rang / 2 - p(8), p(5), p(16), oui ? c.couleur : Tera.GRIS);
			Tera.texte(g, c == Canal.PRIVE && Chat.cible() != null ? tr("prive_a", Chat.cible().nom()) : c == Canal.EQUIPE && !Chat.gele() ? tr("equipe_a", Chat.cibleGele()) : c.nom(), Suivi.BUT, x + p(36), ry + rang / 2, oui ? c.couleur : Tera.GRIS);
			String note = c == Canal.GROUPE && !oui ? tr("pas_groupe_court") : c == Canal.VILLE && !oui ? tr("pas_ville_court") : c == Canal.PRIVE && !oui ? "/msg" : c.court.strip();
			Tera.droite(g, note, Suivi.FIN, x + w - p(20), ry + rang / 2, Tera.PALE);
			ry += rang;
		}
	}

	/** Tous les emojis. Un clic en ajoute un et la fenêtre reste ouverte ; en haut à droite, ce qu'on tape pour l'avoir au clavier. */
	private void emojis(GuiGraphicsExtractor g) {
		int n = 12, c = Math.min(p(50), (large * e - p(32)) / n), rangs = (Emojis.LISTE.length + n - 1) / n, w = n * c + p(20), tete = p(44), h = tete + rangs * c + p(10), x = Math.max(p(4), large * e - w - p(6)), y = (height - CHAMP) * e - h - p(10), dessus = -1;
		cadre(g, "visages", x, y, w, h, Tera.BORD);
		for (int i = 0; i < Emojis.LISTE.length; i++) {
			String s = Emojis.LISTE[i][0];
			int cx = x + p(10) + i % n * c, cy = y + tete + i / n * c;
			if (poser("emoji." + Emojis.LISTE[i][1], cx, cy, c, c, () -> { setFocused(input); input.insertText(s); son(); })) { dessus = i; Suivi.rect(g, cx, cy, c, c, 0x30FFFFFF); }
			Emojis.dessiner(g, s.codePointAt(0), cx + c / 2, cy + c / 2, c * .66, 0xFFFFFFFF);
		}
		Tera.texte(g, tr("emojis_titre"), Suivi.GRAS, x + p(18), y + tete / 2, Tera.TITRE);
		if (dessus >= 0) Tera.droite(g, tr("emojis_clavier", Emojis.clavier(Emojis.LISTE[dessus])), Suivi.FIN, x + w - p(18), y + tete / 2, Tera.DOUX);
		Tera.filet(g, x + p(12), y + tete - p(3), w - p(24));
	}

	/** Après un « @ » : les joueurs présents dont le pseudo commence ainsi. */
	private void noms(GuiGraphicsExtractor g) {
		if (arobase() < 0) { noms = List.of(); return; }
		int rang = p(38), w = p(300), h = noms.size() * rang + p(12), x = Math.clamp(input.getX() * e + (int) (font.width(input.getValue().substring(0, arobase())) * (double) e) - p(14), p(4), Math.max(p(4), large * e - w - p(4))), y = (height - CHAMP) * e - h - p(8), ry = y + p(6);
		cadre(g, "noms", x, y, w, h, Tera.BORD);
		for (int i = 0; i < noms.size(); i++, ry += rang) {
			Qui q = noms.get(i);
			boolean s = poser("nom." + q.nom(), x + p(6), ry, w - p(12), rang, () -> taguer(q));
			if (s || i == nom) Suivi.rect(g, x + p(6), ry, w - p(12), rang, i == nom ? 0x388FC7FF : 0x14FFFFFF);
			Tera.coupe(g, "@" + q.nom(), Suivi.BUT, x + p(18), ry + rang / 2, w - p(90), i == nom ? 0xFF8FC7FF : Tera.CLAIR);
			if (i == nom) Tera.droite(g, "Tab", Suivi.FIN, x + w - p(18), ry + rang / 2, Tera.PALE);
		}
	}

	/** Un pseudo cliqué : ce qu'on peut faire avec lui. Le serveur dit où on en est (ami, bloqué, en jeu) et revérifie chaque geste. */
	private void joueur(GuiGraphicsExtractor g) {
		Fiche f = Chat.fiche() != null && Chat.fiche().nom().equals(qui.nom()) ? Chat.fiche() : null;
		record Choix(String nom, String signe, String mot, boolean actif, Runnable r) {}
		List<Choix> l = new ArrayList<>();
		java.util.UUID u = qui.id();
		boolean la = f != null && f.la(), bloque = f != null && f.bloque();
		if (Chat.estGele(qui.nom())) l.add(new Choix("repondre", "bulle", tr("repondre"), true, () -> { Chat.repondreA(qui.nom()); fermer(); }));
		l.add(new Choix("profil", "perso", tr("profil"), f != null, () -> { Chat.faire("profil", u); fermer(); }));
		l.add(new Choix("message", "bulle", tr("message"), f != null && !bloque, () -> { Chat.ecrireA(qui); fermer(); }));
		l.add(new Choix("groupe", "groupe", tr(f != null && f.avec() ? "deja_groupe" : "inviter"), la && !f.avec() && !bloque, () -> { Chat.faire("groupe", u); fermer(); }));
		l.add(new Choix("ami", f != null && f.ami() == 1 ? "coche" : "plus", tr(f != null && f.ami() == 1 ? "deja_ami" : f != null && f.ami() == 2 ? "demande_partie" : "ajouter"), f != null && f.ami() == 0 && !bloque, () -> Chat.faire("ami", u)));
		l.add(new Choix("bloquer", bloque ? "cadenas" : "croix", tr(bloque ? "debloquer" : "bloquer"), f != null, () -> Chat.faire(bloque ? "debloquer" : "bloquer", u)));
		if (f != null && f.mots()) l.add(new Choix("signaler", "alerte", tr("signaler"), true, () -> Chat.signaler(u, false)));
		int rang = p(42), w = p(330), h = p(54) + l.size() * rang + p(10), x = Math.clamp(quiX, p(6), Math.max(p(6), (int) ((width - ox) / os * e) - w - p(8))), y = Math.max((int) (-oy / os * e) + p(8), Math.min(quiY - h - p(8), (height - CHAMP) * e - h - p(10)));
		cadre(g, "joueur", x, y, w, h, Tera.BORD);
		Tera.coupe(g, qui.nom(), Suivi.NOM, x + p(18), y + p(28), w - p(36), Tera.TITRE);
		Tera.filet(g, x + p(12), y + p(50), w - p(24));
		int ry = y + p(54);
		for (Choix c : l) {
			boolean s = poser("joueur." + c.nom, x + p(6), ry, w - p(12), rang, () -> { if (c.actif) { son(); c.r.run(); } }) && c.actif;
			if (s) Suivi.rect(g, x + p(6), ry, w - p(12), rang, 0x20FFFFFF);
			int t = !c.actif ? c.nom.equals("ami") && f != null && f.ami() == 1 ? Tera.VERT : Tera.GRIS : c.nom.equals("bloquer") || c.nom.equals("signaler") ? Tera.REFUS : Tera.CLAIR;
			Tera.signe(g, c.signe, x + p(30), ry + rang / 2, 18, c.actif && t == Tera.CLAIR ? Tera.SIGNE : t);
			Tera.coupe(g, c.mot, Suivi.BUT, x + p(52), ry + rang / 2, w - p(66), t);
			ry += rang;
		}
	}

	/** Ce qui partira à l'équipe, en entier, avant de décider. */
	private void signaler(GuiGraphicsExtractor g) {
		Chat.Mots m = Chat.mots();
		int w = Math.min(p(820), large * e - p(20)), x = p(10);
		List<String> l = new ArrayList<>();
		for (String s : m.lignes()) l.addAll(Suivi.couper(s, Suivi.FIN, w - p(60), 3));
		int max = Math.max(3, ((height - 40) * e - p(220)) / p(30));
		if (l.size() > max) l = l.subList(l.size() - max, l.size());
		List<String> dit = Suivi.couper(tr("signaler_dit", m.de().nom()), Suivi.BUT, w - p(40), 3);
		int h = p(64) + dit.size() * p(30) + p(12) + l.size() * p(30) + p(20) + p(66), y = Math.max(p(8), (height - CHAMP) * e - h - p(10));
		cadre(g, "signalement", x, y, w, h, Tera.REFUS);
		Tera.texte(g, tr("signaler_titre"), Suivi.NOM, x + p(20), y + p(30), Tera.TITRE);
		int ry = y + p(60);
		for (String s : dit) { Tera.texte(g, s, Suivi.BUT, x + p(20), ry + p(15), Tera.DOUX); ry += p(30); }
		ry += p(8);
		Tera.panneau(g, x + p(14), ry, w - p(28), l.size() * p(30) + p(12), Tera.LISERE);
		ry += p(6);
		for (String s : l) { Tera.texte(g, s, Suivi.FIN, x + p(28), ry + p(15), Tera.CLAIR); ry += p(30); }
		int by = y + h - p(58), bw = (w - p(52)) / 2;
		java.util.UUID u = m.de().id();
		boolean a = poser("signaler.non", x + p(20), by, bw, p(44), () -> { fermer(); son(); }), b = poser("signaler.oui", x + p(32) + bw, by, bw, p(44), () -> { Chat.signaler(u, true); fermer(); son(); });
		Tera.bouton(g, tr("annuler"), null, x + p(20), by, bw, p(44), 3, a);
		Tera.bouton(g, tr("envoyer_equipe"), null, x + p(32) + bw, by, bw, p(44), 1, b);
	}

	/** Le vrai sac : un clic (ou Maj + clic) sur un objet l'écrit dans le champ. Les numéros de cases sont ceux du serveur. */
	private void sac(GuiGraphicsExtractor g, int sx, int sy) {
		var inv = minecraft.player.getInventory();
		int c = 20, w = 9 * c + 12, h = 5 * c + 27, x = Math.max(2, large - w - 2), y = height - CHAMP - h - 3;
		int[] survol = { -1 };
		pixels(g, () -> {
			cadre(g, "besace", x * e, y * e, w * e, h * e, Tera.BORD);
			Tera.texte(g, tr("sac"), Suivi.GRAS, (x + 6) * e, (y + 7) * e, Tera.TITRE);
			for (int i = 0; i < 41; i++) {
				int[] o = lieu(i);
				int cx = (x + 6 + o[0] * c) * e, cy = (y + 14 + o[1] * c + (o[1] == 3 ? 3 : o[1] == 4 ? 6 : 0)) * e, k = (c - 1) * e, n = i;
				ItemStack s = inv.getItem(i);
				boolean d = poser("case." + i, cx, cy, k, k, () -> { if (!inv.getItem(n).isEmpty()) montrer(n, inv.getItem(n)); }) && !s.isEmpty();
				Tera.cellule(g, cx, cy, k, d ? Tera.OR : Tera.FIN, false);
				if (d) survol[0] = i;
			}
		});
		for (int i = 0; i < 41; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			int[] o = lieu(i);
			int ix = x + 6 + o[0] * c + 1, iy = y + 14 + o[1] * c + (o[1] == 3 ? 3 : o[1] == 4 ? 6 : 0) + 1;
			g.item(s, ix, iy);
			g.itemDecorations(font, s, ix, iy);
		}
		if (survol[0] >= 0) g.setTooltipForNextFrame(font, inv.getItem(survol[0]), sx, sy);
	}
	/** Trois rangées de sac, la barre, puis l'armure et la main gauche. */
	private static int[] lieu(int i) { return i < 9 ? new int[] { i, 3 } : i < 36 ? new int[] { i % 9, i / 9 - 1 } : i < 40 ? new int[] { 39 - i, 4 } : new int[] { 5, 4 }; }

	// ------------------------------------------------------------------ souris

	private @Nullable Style style(double x, double y) {
		var f = new ActiveTextCollector.ClickableStyleFinder(font, (int) Math.floor(x), (int) Math.floor(y)).includeInsertions(true);
		chat().captureClickableText(f, minecraft.getWindow().getGuiScaledHeight(), minecraft.gui.hud.getGuiTicks(), mode());
		return f.result();
	}
	private MouseButtonEvent dedans(MouseButtonEvent v) { return new MouseButtonEvent(dedansX(v.x()), dedansY(v.y()), v.buttonInfo()); }

	@Override
	public boolean mouseClicked(MouseButtonEvent v, boolean deux) {
		MouseButtonEvent i = dedans(v);
		if (aides().mouseClicked(i)) return true;
		if (v.button() != 0) return true;
		Zone z = zone(i.x() * e, i.y() * e);
		if (z != null) { z.geste.run(); return true; }
		if (!libre()) { fermer(); return true; }
		if (input.isMouseOver(i.x(), i.y())) { glisse = true; setFocused(input); return input.mouseClicked(i, deux); }
		Style s = style(i.x(), i.y());
		if (s == null) return true;
		Qui q = Chat.pseudo(s);
		if (q != null) {
			if (q.id().equals(minecraft.player.getUUID())) return true;
			qui = q; quiX = (int) (i.x() * e); quiY = (int) (i.y() * e);
			Chat.demanderQui(q.id());
			son();
			return true;
		}
		boolean maj = minecraft.hasShiftDown();
		if (maj && Chat.aNous(s.getInsertion())) maj = false;
		if (((ChatScreenAccessor) (Object) this).elyndra$clic(s, maj)) initial = input.getValue();
		return true;
	}
	@Override public boolean mouseDragged(MouseButtonEvent v, double dx, double dy) { return glisse && input.mouseDragged(dedans(v), dx / os, dy / os); }
	@Override public boolean mouseReleased(MouseButtonEvent v) { boolean g = glisse; glisse = false; return g && input.mouseReleased(dedans(v)); }

	// ------------------------------------------------------------------ essais

	String texte() { return input.getValue(); }
	double @Nullable [] milieu(String nom) {
		for (Zone z : zones) if (z.nom.equals(nom)) return new double[] { ox + (z.x + z.w / 2.0) / e * os, oy + (z.y + z.h / 2.0) / e * os };
		return null;
	}
	double @Nullable [] chercher(String nom) {
		for (int y = height - 44; y > height - 40 - hautLignes(); y -= 3) for (int x = 2; x < large; x += 3) { Qui q = Chat.pseudo(style(x, y)); if (q != null && q.nom().equals(nom)) return new double[] { ox + x * os, oy + y * os }; }
		return null;
	}
	/** Où est un objet montré dans les lignes, à l'écran. */
	double @Nullable [] objet() {
		for (int y = height - 44; y > height - 40 - hautLignes(); y -= 3) for (int x = 2; x < large; x += 3) { Style s = style(x, y); if (s != null && s.getHoverEvent() instanceof net.minecraft.network.chat.HoverEvent.ShowItem) return new double[] { ox + (x + 12) * os, oy + y * os }; }
		return null;
	}
}
