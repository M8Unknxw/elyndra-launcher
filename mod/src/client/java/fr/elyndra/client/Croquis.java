package fr.elyndra.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Les outils communs des croquis (échange, argent, profil). Rien n'est branché : des valeurs d'exemple, pour voir. Mesures : 1920 de large, taille d'interface 4. */
public final class Croquis {
	private Croquis() {}
	static final int NUIT = 0xF4070D15, BORD = 0xFF4D86B4, LISERE = 0xFF35506A, FIN = 0xFF22384E, FILET = 0x305B8FB8, CLAIR = 0xFFEEF3F8, DOUX = 0xFFB9CBDB, PALE = 0xFF8FA5B8, OR = 0xFFE0B85C, ORCLAIR = 0xFFFFE7B0, TITRE = 0xFFF3D796,
		VERT = 0xFF7BE39A, GRIS = 0xFF7F8B97, REFUS = 0xFFFFA98A, ORANGE = 0xFFFFB25E, SIGNE = 0xFF9CC6E6;
	static final int[] VOIES = { 0xFFB9CBDB, 0xFFFFB27A, 0xFFCDA6FF, 0xFF8FF0E6, 0xFFA5E88A }, RARETES = { 0xFFC9D2DC, 0xFF7FDC95, 0xFF7FC0FF, 0xFFCB9CFF, 0xFFFFD27A, 0xFFFF8FA8 };
	static final String[] RARETE = { "Commune", "Peu commune", "Rare", "Épique", "Légendaire", "Mythique" };
	/** Trois tailles de plus que celles du suivi : un pseudo, une somme, le nom d'une fenêtre. */
	static final int GROS = 100, SOMME = 101, GRAND = 102;
	private static final String[] PLUS = { "croquis_gros", "croquis_somme", "croquis_titre" };
	private static final double[] HAUT = { 25, 27, 21, 23, 23, 22, 19 }, HAUTPLUS = { 36, 54, 31 };
	private static final Map<String, Integer> OBJETS = new HashMap<>(), SIGNES = new HashMap<>();
	private static final int COLONNES = 16, LIGNES;
	static {
		int n = 0;
		for (String s : "heaume_veilleur plastron_veilleur cuissots_veilleur sabatons_veilleur chapeau_lavelune robe_lavelune pantalon_lavelune bottes_lavelune epee_rose epee_bleue hache_bleue pioche_rose eclat_rose eclat_bleu fil_lavelune soie_lavelune plaque_croissant coeur_braise gemme_ombre noyau_golem plume_animee nacre croc_dore flocon_eternel tissu_sorciere petale_braise clochette_givre petale_ombrelys feuille_coeur plat_tourte_doree plat_soupe_carotte plat_veloute_guerison grand_elixir elixir_ombrelys tisane_givre girolle myrtilles sel beurre epices bloc_eclats_rose verre_violet cuirasse_croissant bassinet_croissant marteau_fer dent_loup serre_rapace fourrure_givre mt_renne mt_grand_ara mt_crabe_geant mt_coursier profil_mt_cheval profil_mt_ane profil_mt_chameau profil_mt_lama profil_mt_cochon profil_mt_mulet f6_grand_ecureuil f6_grand_chat_lune f6_grand_chat_sorcier f6_grand_chat_grenouille f6_grand_chat_chevalier f6_grand_chataigne f6_grand_girolle f6_grand_courge f6_grand_navet f6_grand_pomme_de_pin f6_grand_faon_etoile f6_grand_herisson f6_grand_lapin_fougere f6_grand_lapin_flocon f6_grand_loutre_roseaux f6_grand_chouette f6_grand_renardeau f6_grand_mouton_nuage f6_grand_vachette f6_grand_poulette f6_grand_caneton f6_grand_abeille f6_grand_coccinelle f6_grand_raton f6_grand_chauve_souris f6_grand_rex_os f6_grand_phalene_lunaire f6_grand_scarabee_azurine f6_grand_chevrette f6_grand_poney_colline f6_grand_cochon_truffier f6_grand_loutre_or f6_grand_chat_grelot ic_machaon ic_flambe ic_morpho_bleu ic_monarque ic_citron ic_paon_du_jour ic_grand_paon ic_coccinelle ic_cicadelle ic_grillon ic_luciole ic_libellule ic_mante ic_lucane ic_rhinoceros ic_lucane_or anchois_opale vairon_dore gardon_brume sardine_lune perche_tigree crevette_corail epinoche_givre tetra_neon clown_corail crabe_braise hippocampe_nacre poisson_lanterne carpe_lavande brochet_mousse truitile_amethyste cos_ic_ailes_givre cos_ic_ailes_sapin cos_ic_ailes_polaire cos_ic_ailes_etoile_nord cos_ic_bonnet_lutin cos_ic_bois_renne cos_ic_couronne_houx cos_ic_hotte_cadeaux cos_ic_boule_neige cos_ic_chapeau_paille cos_ic_masque_plongee cos_ic_bouee_donut cos_ic_bouee_canard cos_ic_planche_couchant cos_ic_carapace_tortue cos_ic_bernard_ermite cos_ic_baleine cos_ic_meduse cos_ic_couronne_corail cos_ic_tenue_brisegivre cos_ic_tenue_lavelune cos_ic_tenue_noble cos_ic_tenue_fete cos_ic_queue_renard cos_ic_chapeau_elfe cos_ic_echarpe_braise sort_boule_de_feu sort_mur_de_flammes sort_pluie_etincelles sort_dash_enflamme sort_meteore sort_souffle_dragon sort_phenix sort_toucher_funeste sort_squelette_serviteur sort_malediction sort_explosion_os sort_drain_ame trophee_golem_0 trophee_golem_3 trophee_golem_2 trophee_monstre_2 trophee_monstre_1 trophee_duels_2 trophee_duels_1 trophee_services_2 trophee_services_1 parchemin_histoire_encours parchemin_histoire_finie parchemin_histoire_attente parchemin_service_encours parchemin_service_fini parchemin_service_attente missions_liste jq_titre jq_baguette gl_piece bq_bourse eclat_arcanique ui_grimoire vl_couronne f6_grand_slime_plante f6_grand_slime_glace f6_grand_slime_feu f6_grand_slime_boue f6_grand_slime_amethyste f6_grand_slime_rose f6_grand_slime_dore mt_destrier s_balai_apprenti s_mystere s_cheval_squelette s_cheval_zombie s_chameau_momifie profil_mt_arpenteur profil_mt_nautile profil_mt_ghast_joyeux profil_mt_lama_marchand balai_voyageur balai_sorcier balai_braise balai_givre balai_sylvestre mt_tete_panda".split(" ")) OBJETS.put(s, n++);
		LIGNES = (n + COLONNES - 1) / COLONNES;
		n = 0;
		for (String s : "perso quete exploit collection ville garde loupe croix coche oeil cache attente crayon cadenas alerte echange epee pied sac bulle couronne plus groupe sortie coeur".split(" ")) SIGNES.put(s, n++);
	}
	/** Pour les essais : les personnages à dessiner, et l'état à montrer. */
	public static @Nullable LivingEntity moi, autre;
	public static int etat;

	static int p(double x) { return Suivi.p(x); }
	private static int e() { return Polices.echelle(); }
	private static Identifier image(String n) { return Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/croquis/" + n + ".png"); }

	// ---- textes
	static FormattedCharSequence suite(String s, int police) {
		if (police < GROS) return Suivi.suite(s, police);
		FontDescription f = new FontDescription.Resource(Identifier.fromNamespaceAndPath(ElyndraClient.MOD, PLUS[police - GROS] + "_" + e()));
		return Component.literal(s).withStyle(x -> x.withFont(f)).getVisualOrderText();
	}
	static int large(String s, int police) { return (int) Math.ceil(Minecraft.getInstance().font.getSplitter().stringWidth(suite(s, police)) * e()); }
	private static int base(int milieu, int police) { return Suivi.base(milieu, 0, police < GROS ? HAUT[police] : HAUTPLUS[police - GROS]); }
	/** Un texte dont on donne le milieu en hauteur. Rend sa largeur. */
	static int texte(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { Suivi.ecrire(g, suite(s, police), x, base(milieu, police), c); return large(s, police); }
	static void droite(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { texte(g, s, police, x - large(s, police), milieu, c); }
	static void centre(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int c) { texte(g, s, police, x - large(s, police) / 2, milieu, c); }
	static void coupe(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int c) { for (String q : Suivi.couper(s, police, w, 1)) texte(g, q, police, x, milieu, c); }
	/** Plusieurs lignes. Rend le milieu de la ligne d'après. */
	static int lignes(GuiGraphicsExtractor g, String s, int police, int x, int milieu, int w, int pas, int max, int c) { for (String q : Suivi.couper(s, police, w, max)) { texte(g, q, police, x, milieu, c); milieu += pas; } return milieu; }

	// ---- images
	static void signe(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, int c) {
		int t = p(taille), i = SIGNES.get(nom), n = SIGNES.size() * (t + 2);
		g.blit(RenderPipelines.GUI_TEXTURED, image("signes_" + taille + "_" + e()), cx - t / 2, cy - t / 2, (float) (i * (t + 2)), 0F, t, t, t, t, n, t, c);
	}
	/** Un objet : du jeu (« mc: »), ou une image du pack. ombre : pas encore trouvé. */
	static void objet(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille, boolean ombre) {
		int t = p(taille), x = cx - t / 2, y = cy - t / 2;
		if (nom.startsWith("mc:")) {
			ItemStack s = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(nom.substring(3))));
			g.pose().pushMatrix();
			g.pose().translate(x, y);
			g.pose().scale(t / 16F);
			g.fakeItem(s, 0, 0);
			g.pose().popMatrix();
			return;
		}
		Integer i = OBJETS.get(nom);
		if (i == null) throw new IllegalArgumentException("image inconnue : " + nom);
		g.blit(RenderPipelines.GUI_TEXTURED, image((ombre ? "ombres_" : "objets_") + taille + "_" + e()), x, y, (float) (i % COLONNES * t), (float) (i / COLONNES * t), t, t, t, t, COLONNES * t, LIGNES * t, 0xFFFFFFFF);
	}
	static void objet(GuiGraphicsExtractor g, String nom, int cx, int cy, int taille) { objet(g, nom, cx, cy, taille, false); }
	static boolean connu(String nom) { return OBJETS.containsKey(nom); }
	/** Un compagnon en grand, dessiné d'après son modèle. */
	static void compagnon(GuiGraphicsExtractor g, String nom, int cx, int cy) { int t = p(230); g.blit(RenderPipelines.GUI_TEXTURED, image("compagnon_" + nom + "_" + e()), cx - t / 2, cy - t / 2, 0F, 0F, t, t, t, t, t, t, 0xFFFFFFFF); }
	static void embleme(GuiGraphicsExtractor g, int voie, int x, int y, int c) {
		int k = c > 30 ? 2 : 1;
		g.blit(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath(ElyndraClient.MOD, "textures/gui/groupe/voies" + (k == 2 ? "" : "_petit") + ".png"), x, y, voie * 60F * k, 0F, c, c, 60 * k, 60 * k, 300 * k, 60 * k, 0xFFFFFFFF);
	}
	/** La tête d'un joueur, d'après sa peau (slim/makena, wide/noor...). */
	static void tete(GuiGraphicsExtractor g, String peau, int x, int y, int c, int bord) {
		int t = Math.max(8, Math.round(c / 8F) * 8), b = Suivi.trait(2);
		Identifier s = Identifier.withDefaultNamespace("textures/entity/player/" + peau + ".png");
		Suivi.rect(g, x - b, y - b, t + 2 * b, t + 2 * b, bord);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 8F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
		g.blit(RenderPipelines.GUI_TEXTURED, s, x, y, 40F, 8F, t, t, 8, 8, 64, 64, 0xFFFFFFFF);
	}
	/** Le personnage en pied, dans ce cadre (pixels de l'écran). Il se dessine en points d'interface. */
	static void personnage(GuiGraphicsExtractor g, @Nullable LivingEntity x, int x0, int y0, int w, int h, double taille, float regard) {
		if (x == null) return;
		float k = e();
		g.pose().pushMatrix();
		g.pose().scale(k);
		int a = Math.round(x0 / k), b = Math.round(y0 / k), c = Math.round((x0 + w) / k), d = Math.round((y0 + h) / k);
		net.minecraft.client.gui.screens.inventory.InventoryScreen.extractEntityInInventoryFollowsMouse(g, a, b, c, d, (int) Math.round(p(taille) / k), 0.0625F, (a + c) / 2F + regard, (b + d) / 2F - 6F, x);
		g.pose().popMatrix();
	}

	// ---- cadres
	/** Un cadre. Tourné dans l'espace, ses lignes du haut et du bas sont adoucies : pas d'escalier. */
	static void cadre(GuiGraphicsExtractor g, int x, int y, int w, int h, int t, int c) {
		if (Relief.plan() == null) { Suivi.encadre(g, x, y, w, h, t, c); return; }
		Suivi.rect(g, x, y, t, h, c); Suivi.rect(g, x + w - t, y, t, h, c);
		trait(g, x, y, w, t, c); trait(g, x, y + h - t, w, t, c);
	}
	static void trait(GuiGraphicsExtractor g, int x, int y, int w, int t, int c) {
		if (Relief.plan() == null) { Suivi.rect(g, x, y, w, t, c); return; }
		int f = Math.max(2, Suivi.trait(2)), rien = c & 0xFFFFFF, m = y + t / 2;
		g.fillGradient(x, m - f, x + w, m, rien, c); g.fillGradient(x, m, x + w, m + f, c, rien);
	}
	/** Une fenêtre : ombre douce, nuit, bord haut à la couleur donnée, coins dorés. */
	static void fenetre(GuiGraphicsExtractor g, int x, int y, int w, int h, int teinte) {
		int un = Suivi.trait(1), b = Suivi.trait(2), rvb = teinte & 0xFFFFFF, c = p(16);
		for (int i = 1; i <= 5; i++) { int o = p(4) * i; Suivi.rect(g, x - o, y - o + p(4), w + 2 * o, h + 2 * o, 0x16000000); }
		Suivi.rect(g, x, y, w, h, NUIT);
		g.fillGradient(x, y, x + w, y + Math.min(h, p(150)), 0x26000000 | rvb, rvb);
		cadre(g, x, y, w, h, un, LISERE);
		trait(g, x, y, w, b, 0xD0000000 | rvb);
		for (int i = 0; i < 4; i++) { int cx = i % 2 == 0 ? x - un : x + w + un - c, cy = i < 2 ? y - un : y + h + un - b; trait(g, cx, cy, c, b, OR); Suivi.rect(g, i % 2 == 0 ? x - un : x + w + un - b, i < 2 ? y - un : y + h + un - c, b, c, OR); }
	}
	static void panneau(GuiGraphicsExtractor g, int x, int y, int w, int h, int bord) { Suivi.rect(g, x, y, w, h, 0x8C0E1927); cadre(g, x, y, w, h, Suivi.trait(1), bord); }
	static void filet(GuiGraphicsExtractor g, int x, int y, int w) { Suivi.rect(g, x, y, w, Suivi.trait(1), FILET); }
	/** Le petit titre d'une partie, et son filet. */
	static void partie(GuiGraphicsExtractor g, String s, int x, int milieu, int w) {
		int l = texte(g, s, Suivi.GRAS, x, milieu, TITRE), a = x + l + p(12);
		if (a < x + w) g.fill(a, milieu + p(1), x + w, milieu + p(1) + Suivi.trait(1), 0x505B8FB8);
	}
	static void cellule(GuiGraphicsExtractor g, int x, int y, int c, int bord, boolean choisie) {
		g.fillGradient(x, y, x + c, y + c, choisie ? 0xFF3A2F18 : 0xFF0A131E, choisie ? 0xFF1B170E : 0xFF142030);
		cadre(g, x, y, c, c, choisie ? Suivi.trait(2) : Suivi.trait(1), choisie ? OR : bord);
	}
	static void nombre(GuiGraphicsExtractor g, int n, int x, int y, int c) {
		if (n < 2) return;
		int l = large(String.valueOf(n), Suivi.LETTRE), h = p(17), b = Suivi.trait(1);
		Suivi.rect(g, x + c - b - l - p(6), y + c - b - h, l + p(6), h, 0xC8060B12);
		droite(g, String.valueOf(n), Suivi.LETTRE, x + c - b - p(2), y + c - b - h / 2, CLAIR);
	}
	static void barre(GuiGraphicsExtractor g, int x, int y, int w, int h, double part, int c) {
		Suivi.rect(g, x, y, w, h, 0xFF050A11);
		int l = (int) Math.round((w - 2 * Suivi.trait(1)) * Math.clamp(part, 0, 1)), b = Suivi.trait(1);
		if (l > 0) g.fillGradient(x + b, y + b, x + b + l, y + h - b, c, Suivi.melange(c, 0xFF000000, .35));
		cadre(g, x, y, w, h, b, LISERE);
	}
	/** style : 0 bleu, 1 or, 2 éteint, 3 discret. */
	static void bouton(GuiGraphicsExtractor g, String mot, @Nullable String signe, int x, int y, int w, int h, int style, boolean dessus) {
		int[][] c = { { 0xFF1A3850, 0xFF0B1A28, BORD, CLAIR }, { 0xFF7D6229, 0xFF372A0C, OR, 0xFFFFF3D0 }, { 0xFF161E28, 0xFF0E141C, 0xFF2B3947, GRIS }, { 0x00000000, 0x00000000, LISERE, DOUX } };
		int[] k = c[style];
		g.fillGradient(x, y, x + w, y + h, dessus ? Suivi.melange(k[0], 0xFFFFFFFF, .14) : k[0], dessus ? Suivi.melange(k[1], 0xFFFFFFFF, .1) : k[1]);
		cadre(g, x, y, w, h, Suivi.trait(style == 3 ? 1 : 2), k[2]);
		int police = style == 1 ? Suivi.GRAS : Suivi.BUT, l = large(mot, police), s = signe == null ? 0 : p(18) + p(9), a = x + (w - l - s) / 2;
		if (signe != null) signe(g, signe, a + p(9), y + h / 2, 18, k[3]);
		texte(g, mot, police, a + s, y + h / 2, k[3]);
	}
	/** Une étiquette : signe et mot sur un fond de couleur. Donne le bord droit ; rend la largeur. */
	static int etiquette(GuiGraphicsExtractor g, String mot, String signe, int droite, int milieu, int c, boolean pleine) {
		int h = p(30), w = p(12) + p(18) + p(8) + large(mot, Suivi.FIN) + p(12), x = droite - w, y = milieu - h / 2;
		Suivi.rect(g, x, y, w, h, (pleine ? 0x48000000 : 0x20000000) | c & 0xFFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), pleine ? c : 0x80000000 | c & 0xFFFFFF);
		signe(g, signe, x + p(12) + p(9), milieu, 18, c);
		texte(g, mot, Suivi.FIN, x + p(38), milieu, pleine ? CLAIR : c);
		return w;
	}
	/** La bulle d'un objet : son nom, sa rareté, ce qu'il est. */
	static void bulle(GuiGraphicsExtractor g, int x, int y, String nom, int rarete, String texte) {
		int w = Math.max(p(346), large(nom, Suivi.GRAS) + p(32)), c = RARETES[rarete];
		List<String> l = Suivi.couper(texte, Suivi.FIN, w - p(32), 3);
		int h = p(66) + p(24) * l.size();
		Suivi.rect(g, x + p(4), y + p(5), w, h, 0x70000000);
		Suivi.rect(g, x, y, w, h, 0xFA060B12);
		g.fillGradient(x, y, x + w, y + p(56), 0x30000000 | c & 0xFFFFFF, c & 0xFFFFFF);
		cadre(g, x, y, w, h, Suivi.trait(1), c);
		texte(g, nom, Suivi.GRAS, x + p(16), y + p(21), c);
		texte(g, RARETE[rarete].equals("Commune") ? "Commun" : RARETE[rarete], Suivi.LETTRE, x + p(16), y + p(44), PALE);
		for (int i = 0; i < l.size(); i++) texte(g, l.get(i), Suivi.FIN, x + p(16), y + p(72) + p(24) * i, DOUX);
	}
	static String argent(long n) { return String.format(java.util.Locale.ROOT, "%,d", n).replace(',', ' '); }

	/** Les écrans des croquis : ouverts seulement par les essais. */
	public static void ouvrir(int quoi, int etat) { Croquis.etat = etat; Minecraft.getInstance().gui.setScreen(quoi == 0 ? new CroquisEchange() : quoi == 1 ? new CroquisArgent() : quoi == 2 ? new CroquisProfil() : quoi == 3 ? new CroquisCompagnons() : quoi == 5 ? new CroquisForge() : quoi == 6 ? new CroquisEnchanteur() : new CroquisAmis()); }

	abstract static class Ecran extends net.minecraft.client.gui.screens.Screen {
		Ecran() { super(Component.literal("Croquis")); }
		@Override public boolean isPauseScreen() { return false; }
		@Override public void extractBackground(GuiGraphicsExtractor g, int a, int b, float d) {}
		@Override public void extractRenderState(GuiGraphicsExtractor g, int sx, int sy, float d) {
			Suivi.regler();
			Relief.image();
			g.pose().pushMatrix();
			g.pose().scale(1F / Polices.echelle());
			try { dessin(g, g.guiWidth() * Polices.echelle(), g.guiHeight() * Polices.echelle()); } finally { g.pose().popMatrix(); }
		}
		abstract void dessin(GuiGraphicsExtractor g, int le, int he);
	}
}
