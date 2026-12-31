package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;
import static fr.elyndra.test.EssaiMenus.tailles;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** La Boutique des aventuriers : le tableau, acheter, mettre en vente, retirer, récupérer. Données d'un vrai Paper, pseudos inventés. */
final class EssaiMenuAventuriers {
	private EssaiMenuAventuriers() {}
	private static final String M = "aventuriers";
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;
	private static int v;
	private static JsonObject voulue;   // la dernière vue demandée, sans son numéro

	private static void photo(String n) { ctx.waitTicks(3); ctx.takeScreenshot("aventuriers-" + n); }
	private static void ailleurs() { ctx.getInput().setCursorPos(5, 5); ctx.waitTicks(10); }
	private static void souris(String zone) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(zone));
		vrai(m != null, "pas de zone « " + zone + " »");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(10);
	}
	private static void figer(long t) { ctx.runOnClient(mc -> Menus.annoncesFigees(t)); }
	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); ctx.waitTicks(4); }
	private static JsonObject d(String nom) { JsonObject o = donnees("aventuriers-" + nom); o.addProperty("v", v); return o; }
	/** Répond. Machine lente : si le mod a redemandé la même vue entre-temps, il attend cette réponse-là ; comme le vrai serveur, on la lui donne. Toute autre demande reste à vérifier. */
	private static void recu(JsonObject o) {
		dire(ctx, monde, message(2, M, o));
		for (int i = 0; i < 5 && voulue != null && o.has("v") && o.get("v").getAsInt() == v; i++) {
			int plus = redemandee(); if (plus <= v) return;
			fr.elyndra.client.ElyndraClient.LOG.info("[Essai aventuriers] vue redemandée : {} puis {}", v, plus);
			v = plus; o.addProperty("v", v); dire(ctx, monde, message(2, M, o));
		}
	}
	private static int redemandee() {
		int n = -1;
		synchronized (EssaiMenus.demandes) {
			for (var i = EssaiMenus.demandes.iterator(); i.hasNext();) { JsonObject q = JsonParser.parseString(i.next()).getAsJsonObject(); if (!q.has("v")) continue; int k = q.remove("v").getAsInt(); if (k > v && q.equals(voulue)) { n = Math.max(n, k); i.remove(); } }
		}
		return n;
	}
	/** Attend la vue que le mod demande (il attend que les lettres s'arrêtent) et vérifie ce qu'il veut. */
	private static void vue(String... x) {
		String s = "";
		for (int i = 0; i < 60 && s.isEmpty(); i++) { ctx.waitTicks(2); s = demande(); }
		// machine lente : sans réponse, il redemande ; la dernière compte. Autre chose entre deux : dit dans le journal
		if (s.contains("} {")) { fr.elyndra.client.ElyndraClient.LOG.info("[Essai annonces] plusieurs demandes : {}", s); for (String q : s.split("(?<=\\}) (?=\\{)")) if (q.contains("\"voir\"")) s = q; }
		JsonObject o = JsonParser.parseString(s.isEmpty() ? "{}" : s).getAsJsonObject();
		vrai(o.has("a") && o.get("a").getAsString().equals("voir"), "pas de vue demandée : " + s);
		v = o.get("v").getAsInt(); voulue = o.deepCopy(); voulue.remove("v");
		for (int i = 0; i < x.length; i += 2) vrai(o.get(x[i]).getAsString().equals(x[i + 1]), "vue : " + s);
	}
	private static void taper(String s) { ctx.getInput().typeChars(s); ctx.waitTicks(2); }
	private static void repos() { long f = System.nanoTime() + 520_000_000L; while (System.nanoTime() < f) ctx.waitTicks(2); }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c; monde = m; v = 0; voulue = null;
		demande();
		for (String x : new String[] { "clear @a", "item replace entity @a hotbar.0 with iron_pickaxe[damage=40]", "item replace entity @a hotbar.1 with bread 24", "item replace entity @a hotbar.2 with iron_ingot 48", "item replace entity @a hotbar.3 with oak_sapling 9", "item replace entity @a hotbar.4 with tnt 2",
			"item replace entity @a hotbar.5 with stick", "item replace entity @a hotbar.8 with emerald 7", "item replace entity @a inventory.0 with cobblestone 64", "item replace entity @a inventory.1 with cobblestone 21", "item replace entity @a inventory.2 with string 12", "item replace entity @a inventory.3 with honey_bottle 2",
			"item replace entity @a inventory.5 with oak_log 64", "item replace entity @a inventory.6 with spruce_planks 40" }) ordre(monde, x);
		ctx.waitTicks(6);

		// le tableau
		dire(ctx, monde, message(1, M, d("rien2"))); ctx.waitTicks(8); vrai(ouvert(ctx).equals(M), "le tableau ne s'ouvre pas"); photo("0-vide");
		recu(d("page1")); ailleurs(); photo("1-tableau");
		attendre("", "ouvrir ne demande rien");
		JsonObject mien = d("page1"), f0 = mien.getAsJsonArray("fiches").get(0).getAsJsonObject(); f0.addProperty("mienne", true); f0.addProperty("net", 34); recu(mien); photo("1b-la-mienne");
		clic(ctx, "principal"); vue("onglet", "miennes"); clic(ctx, "onglet.annonces"); recu(d("miennes")); vrai(ctx.computeOnClient(mc -> Menus.milieu("cat.armes")) != null, "revenu en arrière, une réponse en retard change d'onglet"); vue("onglet", "annonces"); recu(d("page1"));
		souris("fiche.4"); photo("2-dessus"); clic(ctx, "fiche.8"); ailleurs(); photo("3-choisie"); attendre("", "choisir ne demande rien");
		clic(ctx, "page.plus"); vue("page", "1", "onglet", "annonces", "cat", "toutes"); recu(d("page2")); ailleurs(); photo("4-page2");
		clic(ctx, "page.moins"); vue("page", "0"); recu(d("page1")); ctx.waitTicks(4);
		clic(ctx, "tri"); vue("tri", "1"); JsonObject t = d("page1"); t.addProperty("tri", 1); recu(t);
		clic(ctx, "chercher"); taper("lame"); vue("q", "lame", "tri", "1"); t = d("cherche"); t.addProperty("tri", 1); recu(t); ailleurs(); photo("5-cherche");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3); vrai(ouvert(ctx).equals(M), "Échap quitte d'abord la recherche"); attendre("", "Échap ne demande rien");
		clic(ctx, "effacer"); vue("q", "", "tri", "1"); recu(t = d("page1")); t.addProperty("tri", 1); recu(t);
		clic(ctx, "cat.meubles"); vue("cat", "meubles", "page", "0"); t = d("rien"); t.addProperty("q", ""); t.addProperty("cat", "meubles"); t.addProperty("tri", 1); recu(t); ailleurs(); photo("6-rien");
		clic(ctx, "cat.toutes"); vue("cat", "toutes"); t = d("page1"); t.addProperty("tri", 1); recu(t);
		// une réponse dépassée ne change pas ce qu'on regarde
		t = d("page2"); t.addProperty("v", v - 1); recu(t); vrai(ctx.computeOnClient(mc -> Menus.milieu("fiche.1")) != null, "une vieille réponse est passée");

		// acheter
		clic(ctx, "fiche.10"); repos(); demande(); figer(0); JsonObject avant = donnees("aventuriers-page1"), a = d("achete");
		int i = a.getAsJsonObject("fait").get("i").getAsInt();
		clic(ctx, "fiche." + i); clic(ctx, "principal"); attendre("{\"i\":\"" + i + "\",\"j\":\"" + avant.get("jeton").getAsInt() + "\",\"m\":\"aventuriers\",\"a\":\"acheter\"}", "acheter");
		clic(ctx, "principal"); attendre("", "un second clic ne part pas");
		a.addProperty("tri", 1); recu(a);
		for (long k : new long[] { 60, 180, 500, 980, 1100 }) { figer(k); photo("7-vendu-" + k); }
		figer(-1); ctx.waitTicks(40); ailleurs(); photo("8-apres");
		tailles(ctx, "aventuriers-tableau", "principal");
		double cout = ctx.computeOnClient(mc -> Menus.annoncesCout());
		ElyndraClient.LOG.info("[Essai aventuriers] un dessin du tableau : {} microsecondes", (int) cout);

		// mettre en vente
		clic(ctx, "onglet.miennes"); vue("onglet", "miennes"); recu(d("miennes")); ailleurs(); photo("9-miennes");
		clic(ctx, "sac.4"); photo("10-interdit"); attendre("", "la TNT ne se vend pas");
		clic(ctx, "sac.1"); ailleurs(); photo("11-pain"); clic(ctx, "moins"); clic(ctx, "prix"); taper("35"); ctx.waitTicks(3); photo("12-prix");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(3); clic(ctx, "principal"); attendre("{\"s\":\"1\",\"n\":\"23\",\"prix\":\"35\",\"j\":\"" + donnees("aventuriers-miennes").get("jeton").getAsInt() + "\",\"m\":\"aventuriers\",\"a\":\"vendre\"}", "mettre en vente");
		figer(0); JsonObject e = d("vente"); e.addProperty("jeton", 9001); recu(e); for (long k : new long[] { 120, 250, 360, 480 }) { figer(k); photo("13-epingle-" + k); } figer(-1); ctx.waitTicks(20);
		tailles(ctx, "aventuriers-miennes", "sac.0");
		clic(ctx, "sac.1"); tailles(ctx, "aventuriers-vente", "principal");
		// retirer : deux clics
		clic(ctx, "fiche.15"); ailleurs(); photo("14-la-mienne"); clic(ctx, "principal"); attendre("", "le premier clic demande « certain ? »"); photo("15-certain"); repos(); clic(ctx, "principal"); attendre("{\"i\":\"15\",\"j\":\"9001\",\"m\":\"aventuriers\",\"a\":\"retirer\"}", "retirer");
		figer(0); JsonObject r = d("retire"); r.addProperty("jeton", 9002); recu(r); figer(300); photo("16-retiree"); figer(-1); ctx.waitTicks(20);

		// à récupérer
		clic(ctx, "onglet.recuperer"); vue("onglet", "recuperer"); JsonObject q = d("recup"); q.addProperty("jeton", 9003); recu(q); ailleurs(); photo("17-recuperer"); repos();
		clic(ctx, "principal"); attendre("{\"i\":\"" + q.getAsJsonArray("fiches").get(0).getAsJsonObject().get("i").getAsInt() + "\",\"j\":\"9003\",\"m\":\"aventuriers\",\"a\":\"prendre\"}", "prendre");
		JsonObject p = d("pris"); p.addProperty("jeton", 9004); recu(p); ctx.waitTicks(30); ailleurs(); photo("18-pris");
		tailles(ctx, "aventuriers-recuperer", "principal");
		clic(ctx, "toutprendre"); attendre("{\"j\":\"9004\",\"m\":\"aventuriers\",\"a\":\"toutprendre\"}", "tout prendre");
		JsonObject non = new JsonObject(); non.addProperty("t", "Ton sac est plein : le reste t'attend ici."); non.addProperty("bien", false); dire(ctx, monde, message(3, M, non)); photo("19-refus");

		// en anglais
		langue("en_us"); clic(ctx, "onglet.annonces"); vue("onglet", "annonces"); JsonObject n = d("page1"); n.addProperty("tri", 1); n.addProperty("jeton", 9005); recu(n); ailleurs(); photo("20-anglais");
		clic(ctx, "onglet.miennes"); vue("onglet", "miennes"); n = d("miennes"); n.addProperty("jeton", 9006); recu(n); clic(ctx, "sac.1"); ailleurs(); photo("21-anglais-vente"); langue("fr_fr");

		// un message abîmé ne change rien
		int z = ctx.computeOnClient(mc -> Menus.ignores());
		JsonObject f1 = d("page1"), f2 = d("page1"), f3 = d("page1"); f1.addProperty("onglet", "ailleurs"); f2.remove("jeton"); f3.getAsJsonArray("fiches").get(3).getAsJsonObject().addProperty("prix", -5);
		for (JsonObject x : new JsonObject[] { f1, f2, f3 }) recu(x);
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == z + 3 && ctx.computeOnClient(mc -> Menus.milieu("sac.0")) != null, "un message abîmé est passé");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); attendre("{\"m\":\"aventuriers\",\"a\":\"fermer\"}", "fermer le dit au serveur");
		ordre(monde, "clear @a");
	}
}
