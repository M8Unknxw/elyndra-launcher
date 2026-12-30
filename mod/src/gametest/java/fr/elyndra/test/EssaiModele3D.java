package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Serveur;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;
import org.lwjgl.glfw.GLFW;

/** Les modèles en relief des fiches : ce qui est demandé, ce qui s'affiche, la souris, la molette, ce qui manque, ce qui est abîmé, ce que ça coûte, et rien en mémoire après. */
final class EssaiModele3D {
	private EssaiModele3D() {}
	/** Ce que le mod a demandé (« 0:grand_ara »), et ce qu'on répond : les réponses d'un vrai Paper, sauf pour ceux de faux. */
	private static final List<String> demandes = Collections.synchronizedList(new ArrayList<>());
	private static final Map<String, JsonObject> faux = Collections.synchronizedMap(new HashMap<>());
	private static JsonObject vrais;
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;

	static boolean recu(String s, ServerPlayer p) {
		JsonObject o;
		try { o = JsonParser.parseString(s).getAsJsonObject(); } catch (RuntimeException e) { return false; }
		if (!o.has("a") || !o.get("a").getAsString().equals("modele")) return false;
		String x = o.get("x").getAsString(), k = o.get("r").getAsInt() + ":" + x;
		demandes.add(k);
		if (vrais == null) vrais = donnees("modeles");
		JsonObject r = faux.containsKey(k) ? faux.get(k) : vrais.has(k) ? vrais.getAsJsonObject(k) : null;
		if (r != null) {
			r = r.deepCopy();
			r.addProperty("x", x);
			r.add("r", o.get("r"));
			JsonObject d = new JsonObject();
			d.add("modele", r);
			ServerPlayNetworking.send(p, new Serveur.Menu(message(2, o.get("m").getAsString(), d)));
		}
		return true;
	}

	private static double[] la() { return c.computeOnClient(mc -> Menus.modele3d()); }
	private static void tourner(double tour, double pente) { c.runOnClient(mc -> Menus.modele3dTourner(tour, pente)); c.waitTicks(2); }
	private static void photo(String nom) {
		c.takeScreenshot("3d-" + nom);
		double[] d = la();
		ElyndraClient.LOG.info("[Modele 3D] {} {}", nom, d == null ? "aucun" : String.format(java.util.Locale.ROOT, "tour %.2f pente %.2f zoom %.3f echelle %.3f fondu %.2f cadre %.0f %.0f %.0f %.0f", d[0], d[1], d[2], d[3], d[4], d[5], d[6], d[7], d[8]));
	}
	private static void cout(String nom) { double us = c.computeOnClient(mc -> Menus.modele3dCout()); ElyndraClient.LOG.info("[Modele 3D] cout {} : {} us par dessin", nom, us); }
	/** Choisit une case, attend son modèle et le prend en photo sous un angle connu. */
	private static void voir(String zone, String nom, double tour, double pente) {
		clic(c, zone); c.waitTicks(8);
		vrai(la() != null, "pas de modèle pour " + nom);
		tourner(tour, pente);
		photo(nom);
	}
	private static void souris(double x, double y) { c.getInput().setCursorPos(x, y); c.waitTicks(1); }

	static void essai(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.runOnClient(mc -> Menus.modele3dNouveau());
		demande(); demandes.clear();
		JsonObject comp = donnees("compagnons");
		comp.getAsJsonArray("montures").forEach(x -> { JsonObject o = x.getAsJsonObject(); if (o.has("id") && o.get("id").getAsString().equals("panda")) { o.addProperty("id", "grande"); o.addProperty("une", "grande"); o.addProperty("nom", "Grande créature"); o.getAsJsonArray("siennes").forEach(y -> y.getAsJsonObject().addProperty("id", "grande")); } });
		dire(c, m, message(1, "compagnons", comp)); c.waitTicks(20);
		vrai(la() != null, "le modèle de la fiche n'arrive pas : " + demandes); photo("00-ouverture");
		demandes.clear();
		clic(c, "case.grand_ara"); c.waitTicks(1); photo("01-ara-arrive"); c.waitTicks(14); photo("02-ara-indice");
		vrai(demandes.equals(List.of("0:grand_ara")), "une seule demande : " + demandes);
		for (double[] a : new double[][] { { 0, 0 }, { 32, 13 }, { 90, 0 }, { 180, 13 }, { 300, 40 }, { 32, -15 } }) { tourner(a[0], a[1]); photo("03-ara-" + (int) a[0] + "-" + (int) a[1]); }
		// il tourne tout seul
		clic(c, "case.crabe_geant"); c.waitTicks(10); double a0 = la()[0]; c.waitTicks(10); vrai(la()[0] - a0 > 4, "il ne tourne pas seul"); photo("04-crabe");
		clic(c, "case.grand_ara"); c.waitTicks(4); vrai(la() != null && demandes.size() == 2, "déjà connu : " + demandes); photo("05-ara-retour");
		// la souris : prendre, glisser, lâcher
		double[] d = la(); double e = 1, cx = d[5] + d[7] / 2, cy = d[6] + d[8] / 2;
		souris(cx, cy); c.getInput().holdMouse(0); c.waitTicks(2); double t0 = la()[0], p0 = la()[1];
		for (int i = 1; i <= 10; i++) souris(cx + 14 * i, cy + 6 * i);
		double[] d1 = la(); vrai(d1[0] - t0 > 40 && d1[1] - p0 > 10, "glisser ne le tourne pas : " + t0 + " " + d1[0] + ", " + p0 + " " + d1[1]); photo("06-ara-glisse");
		for (int i = 0; i < 6; i++) souris(cx + 140, cy + 60 + 200 * i); vrai(la()[1] <= 55.01, "trop penché"); c.getInput().releaseMouse(0); c.waitTicks(20); t0 = la()[0]; c.waitTicks(10); vrai(Math.abs(la()[0] - t0) < 1.5, "il repart trop tôt : " + (la()[0] - t0));
		c.waitTicks(60); t0 = la()[0]; c.waitTicks(10); vrai(la()[0] != t0 && Math.abs(la()[0] - t0) > 3, "il ne repart pas"); attendre("", "tourner ne demande rien au serveur");
		souris(cx, cy); for (int i = 0; i < 12; i++) { c.getInput().scroll(1); c.waitTicks(1); } c.waitTicks(16); vrai(Math.abs(la()[2] - 2.6) < .05, "zoom " + la()[2]); photo("07-ara-pres");
		for (int i = 0; i < 16; i++) { c.getInput().scroll(-1); c.waitTicks(1); } c.waitTicks(16); vrai(Math.abs(la()[2] - 1) < .05, "zoom " + la()[2]); photo("08-ara-loin");
		// coût : en continu, une trentaine d'images
		c.runOnClient(mc -> Menus.modele3dCout()); c.waitTicks(60); cout("ara");
		// les créatures du jeu ; une autre robe garde l'angle
		voir("case.cheval", "10-cheval", 32, 13); tourner(90, 5); clic(c, "robe.suivante"); c.waitTicks(6); vrai(Math.abs(la()[0] - 90) < 3, "une autre robe remet l'angle à zéro"); photo("11-cheval-autre-robe");
		c.runOnClient(mc -> Menus.modele3dCout()); c.waitTicks(40); cout("cheval");
		voir("case.coursier", "12-coursier", 32, 13); voir("case.balai_givre", "13-balai", 32, 13); tourner(90, 30); photo("14-balai-cote"); voir("case.renne_noel", "15-renne", 32, 13);
		for (String s : new String[] { "panda", "chameau", "ane", "mulet", "lama", "lama_marchand", "cochon", "arpenteur", "nautile", "ghast_joyeux", "cheval_squelette", "cheval_zombie", "chameau_momifie", "grande" }) if (c.computeOnClient(mc -> Menus.milieu("case." + s)) != null) { voir("case." + s, "20-" + s, 32, 13); tourner(90, 0); photo("21-" + s + "-cote"); }
		// un secret : rien n'est demandé, rien n'est dessiné
		demandes.clear();
		String secret = null;
		var l = comp.getAsJsonArray("montures");
		for (int i = 0; i < l.size(); i++) if (!l.get(i).getAsJsonObject().has("id")) secret = "case.?" + i;
		clic(c, secret); c.waitTicks(10); vrai(demandes.isEmpty(), "un secret est demandé : " + demandes); c.takeScreenshot("3d-30-secret");
		// les familiers
		clic(c, "onglet.familiers");
		for (String s : new String[] { "vachette", "chat_grenouille", "slime_plante", "abeille", "girolle", "courge" }) { voir("case." + s, "40-" + s, 32, 13); tourner(205, 25); photo("41-" + s + "-dos"); }
		// un morceau absent du pack, un modèle inconnu du serveur : l'icône reste ; un message abîmé : refusé
		int avant = c.computeOnClient(mc -> Menus.ignores());
		JsonObject manque = donnees("modeles").getAsJsonObject("1:abeille"); manque.addProperty("m", "fam_absent"); faux.put("1:raton", manque);
		clic(c, "case.raton"); c.waitTicks(20); vrai(la() == null, "un modèle incomplet s'affiche"); photo("50-absent");
		clic(c, "case.chat_sorcier"); c.waitTicks(20); vrai(la() == null, "un modèle jamais reçu s'affiche"); photo("51-jamais-recu");
		vrai(c.computeOnClient(mc -> Menus.ignores()) == avant, "un morceau absent n'est pas un message abîmé");
		String[] abimes = { "{\"g\":\"zz\"}", "{\"g\":\"os\",\"m\":\"../x\",\"os\":[]}", "{\"g\":\"os\",\"m\":\"fam_abeille\",\"os\":[[\"corps\",0,0,0,0,0,0,0,1]]}", "{\"g\":\"os\",\"m\":\"fam_abeille\",\"os\":[[\"corps\",-1,1e99,0,0,0,0,0,1]]}", "{\"g\":\"os\",\"m\":\"fam_abeille\",\"os\":[[\"corps\",-1,0,0,0,0,0,0,0]]}", "{\"g\":\"os\",\"m\":\"fam_abeille\",\"os\":[]}", "{\"g\":\"objets\"}", "{\"g\":\"vivant\",\"e\":\"minecraft:pig\"}" };
		String[] cibles = { "herisson", "pomme_de_pin", "navet", "faon_etoile", "coccinelle", "chevrette", "cochon_truffier", "mouton_nuage" };
		int n = 0;
		for (int i = 0; i < abimes.length; i++) {
			String s = "case." + cibles[i];
			if (c.computeOnClient(mc -> Menus.milieu(s)) == null) continue;
			faux.put("1:" + cibles[i], JsonParser.parseString(abimes[i]).getAsJsonObject());
			clic(c, s); c.waitTicks(8); n++;
			vrai(la() == null && c.computeOnClient(mc -> Menus.ignores()) == avant + n, "abîmé accepté : " + abimes[i] + " " + (c.computeOnClient(mc -> Menus.ignores()) - avant) + "/" + n);
			clic(c, "case.vachette"); c.waitTicks(4);
		}
		ElyndraClient.LOG.info("[Modele 3D] {} messages abîmés refusés", n);
		faux.clear();
		// toutes les tailles d'écran
		clic(c, "case.chat_grenouille"); c.waitTicks(8);
		tailles("60-familier");
		clic(c, "onglet.montures"); clic(c, "case.grand_ara"); c.waitTicks(8); tailles("61-ara");
		c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(4); vrai(!c.computeOnClient(mc -> Menus.modele3dGarde()) && la() == null, "il en reste en mémoire");
		attendre("{\"m\":\"compagnons\",\"a\":\"fermer\"}", "fermer");
		collection();
	}
	private static void tailles(String nom) {
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 2560, 1440, 5 }, { 1920, 1080, 4 } }) { ecran(c, t[0], t[1], t[2]); c.waitTicks(8); tourner(32, 13); photo(nom + "-t-" + t[0]); }
	}

	/** La même vitrine dans Profil > Collection. */
	private static void collection() {
		demandes.clear();
		dire(c, m, message(1, "profil", donnees("profil-insectes"))); c.waitTicks(10);
		JsonObject p = donnees("profil-insectes");
		carte(p, "morpho_bleu", "70-morpho"); tourner(32, 50); photo("71-morpho-dessus"); tourner(215, 20); photo("71-morpho-dos"); carte(p, "coccinelle", "72-coccinelle"); carte(p, "grillon", "73-grillon"); carte(p, "libellule", "74-libellule-ombre"); carte(p, "machaon", "75-sans-modele");
		p = page("poissons"); carte(p, "poisson_lanterne", "80-lanterne"); tourner(75, 5); photo("81-lanterne-tranche"); carte(p, "gardon_brume", "82-gardon"); carte(p, "hippocampe_nacre", "83-hippocampe");
		p = page("familiers"); carte(p, "slime_plante", "84-slime"); carte(p, "vachette", "85-vachette-ombre"); tourner(120, 20); photo("86-vachette-ombre-cote"); carte(p, "girolle", "87-girolle");
		p = page("montures"); carte(p, "grand_ara", "88-ara"); carte(p, "cheval_white_none", "89-cheval-ombre"); carte(p, "balai_givre", "89-balai-ombre"); carte(p, "crabe_geant", "89-crabe");
		tailles("90-profil");
		p = page("insectes"); carte(p, "morpho_bleu", "91-morpho"); tailles("92-profil-insecte");
		demandes.clear(); page("cuisine"); clic(c, "carte.4"); c.waitTicks(10); vrai(demandes.isEmpty(), "la cuisine demande un modèle"); photo("93-cuisine");
		c.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); c.waitTicks(4); vrai(!c.computeOnClient(mc -> Menus.modele3dGarde()), "il en reste en mémoire");
		demande();
	}
	private static JsonObject page(String nom) { JsonObject p = donnees("profil-" + nom); dire(c, m, message(2, "profil", p)); c.waitTicks(8); return p; }
	private static void carte(JsonObject p, String id, String nom) {
		var l = p.getAsJsonObject("p").getAsJsonArray("cartes");
		for (int i = 0; i < l.size(); i++) if (l.get(i).getAsJsonObject().has("id") && l.get(i).getAsJsonObject().get("id").getAsString().equals(id)) { clic(c, "carte." + i); c.waitTicks(8); c.runOnClient(mc -> Menus.modele3dTourner(32, Menus.modele3d() == null ? 0 : Menus.modele3d()[1])); c.waitTicks(2); photo(nom); return; }
		throw new AssertionError(id);
	}
}
