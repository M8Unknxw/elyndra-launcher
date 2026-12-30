package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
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

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.elyndra.client.Bulles;
import fr.elyndra.client.Menus;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Les marchands (acheter, vendre) et les échoppes des joueurs, avec de vraies données d'un vrai Paper. */
final class EssaiMenuMarchands {
	private EssaiMenuMarchands() {}
	private static ClientGameTestContext ctx;
	private static TestSingleplayerContext monde;

	private static void ouvrir(String menu, JsonObject d) { dire(ctx, monde, message(1, menu, d)); ctx.waitTicks(12); demande(); vrai(ouvert(ctx).equals(menu), menu + " ne s'ouvre pas"); }
	private static void maj(String menu, JsonObject d) { dire(ctx, monde, message(2, menu, d)); ctx.waitTicks(10); }
	private static void photo(String n) { ctx.waitTicks(3); ctx.takeScreenshot(n); }
	private static boolean la(String zone) { return ctx.computeOnClient(mc -> Menus.milieu(zone)) != null; }
	private static void part(String menu, String action, JsonObject d, String suite) { attendre("{\"m\":\"" + menu + "\",\"a\":\"" + action + "\",\"j\":\"" + d.get("jeton").getAsInt() + "\"" + suite + "}", action); }
	private static void refus(String menu, String s) { JsonObject m = new JsonObject(); m.addProperty("t", s); m.addProperty("bien", false); dire(ctx, monde, message(3, menu, m)); }
	private static void viser(String zone, int button) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(zone));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
		if (button >= 0) { ctx.getInput().pressMouse(button); ctx.waitTicks(5); }
	}
	/** Le même message, sans ce qu'il ne redonne pas après l'ouverture. */
	private static JsonObject suite(JsonObject d, int jeton) { JsonObject s = d.deepCopy(); s.remove("achats"); s.remove("rayons"); s.remove("tenues"); s.remove("onglet"); s.addProperty("jeton", jeton); return s; }

	static void tout(ClientGameTestContext c, TestSingleplayerContext m) {
		ctx = c;
		monde = m;
		ordre(monde, "clear @a");
		acheter();
		meubles();
		vendre();
		chatNoir();
		chezQuelquun();
		laSienne();
		anglais();
		ordre(monde, "clear @a");
	}

	private static void acheter() {
		JsonObject d = donnees("marchand-potions");
		ouvrir("marchand", d);
		photo("marchand-1-acheter");
		vrai(!la("onglet.vendre"), "il ne rachète rien, pas d'onglet Vendre");
		clic(ctx, "achat.1"); attendre("", "choisir ne demande rien"); clic(ctx, "plus"); clic(ctx, "plus"); photo("marchand-2-quantite");
		tailles(ctx, "marchand", "principal");
		clic(ctx, "principal"); part("marchand", "acheter", d, ",\"i\":\"1\",\"n\":\"3\"");
		clic(ctx, "principal"); attendre("", "en attendant la réponse, un autre clic ne part pas");
		JsonObject s = suite(d, 40), f = new JsonObject(); f.addProperty("quoi", "achete"); f.addProperty("n", 3); f.addProperty("total", 3000); f.addProperty("nom", "Potion de Vitalité supérieure"); s.addProperty("bourse", 9480); s.add("fait", f);
		maj("marchand", s); photo("marchand-3-achete");
		clic(ctx, "achat.0"); clic(ctx, "x16"); clic(ctx, "x16"); clic(ctx, "moins"); clic(ctx, "principal"); part("marchand", "acheter", s, ",\"i\":\"0\",\"n\":\"31\"");
		maj("marchand", suite(d, 41)); clic(ctx, "max"); photo("marchand-4-max"); ctx.waitTicks(5);
		clic(ctx, "achat.5"); ctx.getInput().typeChars("12"); ctx.waitTicks(3); clic(ctx, "principal"); attendre("{\"m\":\"marchand\",\"a\":\"acheter\",\"j\":\"41\",\"i\":\"5\",\"n\":\"12\"}", "12 au clavier");
		JsonObject peu = suite(d, 42); peu.addProperty("bourse", 120.5); maj("marchand", peu); clic(ctx, "achat.2"); photo("marchand-5-pas-assez"); clic(ctx, "principal"); attendre("", "pas assez de pièces, rien ne part");
		refus("marchand", "Il te manque de quoi payer : 2 500 ◎ (tu as 120 ◎)."); photo("marchand-5-refus");
		viser("achat.6", -1); photo("marchand-6-bulle"); vrai(Bulles.dit().contains("Parchemin"), "la bulle d'un objet du marchand : " + Bulles.dit());
		ctx.waitTicks(10); clic(ctx, "parler"); part("marchand", "parler", peu, "");
		JsonObject abime = suite(d, 43); abime.addProperty("bourse", -4); int avant = ctx.computeOnClient(mc -> Menus.ignores()); maj("marchand", abime); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1, "une bourse négative est passée");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4); attendre("{\"m\":\"marchand\",\"a\":\"fermer\"}", "fermer le dit au serveur");
	}

	private static void meubles() {
		JsonObject d = donnees("marchand-meubles");
		ouvrir("marchand", d); clic(ctx, "achat.3"); photo("marchand-7-meubles"); tailles(ctx, "meubles", "principal");
		clic(ctx, "rayon.2"); attendre("", "un rayon ne demande rien"); vrai(!la("achat.3"), "l'ancien rayon est encore là"); clic(ctx, "rayon.0"); ctx.getInput().scroll(-3); ctx.waitTicks(3); demande();
		JsonObject a = donnees("marchand-armurier"); JsonArray deja = new JsonArray(); deja.add(3); a.add("deja", deja);
		a.getAsJsonArray("achats").get(2).getAsJsonObject().addProperty("unique", true); a.getAsJsonArray("achats").get(3).getAsJsonObject().addProperty("unique", true);
		ouvrir("marchand", a); photo("marchand-8-armurier"); clic(ctx, "achat.2"); photo("marchand-8-unique"); vrai(!la("plus"), "une chose unique n'a pas de quantité"); clic(ctx, "principal"); part("marchand", "acheter", a, ",\"i\":\"2\",\"n\":\"1\"");
		maj("marchand", suite(a, 50)); clic(ctx, "achat.3"); photo("marchand-8-deja"); clic(ctx, "principal"); attendre("", "déjà à lui, rien ne part");
		ctx.waitTicks(10); clic(ctx, "tenues"); attendre("{\"m\":\"marchand\",\"a\":\"tenues\",\"j\":\"50\"}", "les tenues");
	}

	private static void vendre() {
		JsonObject d = donnees("marchand-sac");
		ouvrir("marchand", d); photo("marchand-9-vendre");
		vrai(!la("onglet.acheter"), "il ne vend rien, pas d'onglet Acheter");
		int i = d.getAsJsonArray("ventes").get(0).getAsJsonObject().get("i").getAsInt();
		clic(ctx, "max"); clic(ctx, "principal"); part("marchand", "vendre", d, ",\"i\":\"" + i + "\",\"n\":\"70\"");
		maj("marchand", donnees("marchand-vendu")); photo("marchand-9-vendu");
		JsonObject s = donnees("marchand-vendu"); s.remove("fait"); s.addProperty("jeton", 60); maj("marchand", s);
		clic(ctx, "tout"); attendre("", "tout vendre demande d'abord"); photo("marchand-9-tout");
		// un double clic (moins d'une demi-seconde) ne vend pas tout ; sur une machine trop lente pour cliquer si vite, on repart de zéro
		for (int essai = 0; essai < 4; essai++) { maj("marchand", s); clic(ctx, "tout"); demande(); long debut = System.nanoTime(); ctx.getInput().pressMouse(0); ctx.waitTicks(1); if (System.nanoTime() - debut < 250_000_000L) { attendre("", "un double clic ne vend pas tout"); break; } demande(); }
		maj("marchand", s); clic(ctx, "tout"); attendre("", "redemande"); ctx.waitTicks(12); clic(ctx, "tout"); attendre("{\"m\":\"marchand\",\"a\":\"toutvendre\",\"j\":\"60\"}", "tout vendre");
		JsonObject vide = s.deepCopy(); vide.add("ventes", new JsonArray()); maj("marchand", vide); photo("marchand-9-rien");
		JsonObject e = donnees("marchand-elfe");
		ouvrir("marchand", e); clic(ctx, "vente.4"); photo("marchand-10-deux-onglets"); tailles(ctx, "vendre", "principal");
		JsonObject fin = suite(e, 70); fin.addProperty("reste", 0); maj("marchand", fin); photo("marchand-10-plafond"); clic(ctx, "principal"); attendre("", "plafond atteint, rien ne part");
		clic(ctx, "onglet.acheter"); photo("marchand-10-acheter"); demande();
	}

	/** Le comptoir du Chat Noir : expertiser, puis vendre, puis ses cannes. */
	private static void chatNoir() {
		JsonObject d = donnees("chat-expertise");
		ouvrir("marchand", d); photo("chat-1-expertise"); vrai(la("onglet.expertise") && la("onglet.vendre") && la("onglet.acheter") && la("brut.0"), "les trois volets"); tailles(ctx, "chat", "principal");
		clic(ctx, "brut.2"); attendre("", "choisir ne demande rien"); clic(ctx, "principal"); part("marchand", "expertiser", d, ",\"i\":\"2\"");
		maj("marchand", donnees("chat-examen")); photo("chat-2-examen"); clic(ctx, "principal"); clic(ctx, "onglet.vendre"); attendre("", "pendant l'expertise, rien ne part"); vrai(la("brut.0"), "l'onglet a changé pendant l'expertise");
		ctx.waitTicks(20); photo("chat-2-examen-suite");
		JsonObject r = donnees("chat-resultats"); maj("marchand", r); ctx.waitTicks(10); photo("chat-3-trouve"); tailles(ctx, "chat-trouve", "continuer");
		clic(ctx, "continuer"); vrai(!la("onglet.rien") && la("vente.0"), "plus rien à expertiser : il propose de vendre"); photo("chat-4-vendre");
		clic(ctx, "onglet.expertise"); photo("chat-5-rien"); attendre("", "changer d'onglet ne demande rien");
		clic(ctx, "onglet.acheter"); photo("chat-6-cannes");
		ouvrir("marchand", d); clic(ctx, "toutexpertiser2"); part("marchand", "toutexpertiser", d, "");
		JsonObject abime = donnees("chat-examen"); abime.getAsJsonObject("examen").addProperty("ms", -5); int avant = ctx.computeOnClient(mc -> Menus.ignores()); maj("marchand", abime); vrai(ctx.computeOnClient(mc -> Menus.ignores()) == avant + 1, "une durée négative est passée");
		JsonObject b = donnees("marchand-elfe"); ouvrir("marchand", b); vrai(!la("onglet.expertise") && la("onglet.vendre"), "un autre marchand n'expertise pas"); demande();
	}

	private static void chezQuelquun() {
		JsonObject d = donnees("echoppe-achat");
		ouvrir("echoppe", d); photo("echoppe-1-acheter"); clic(ctx, "plus"); clic(ctx, "plus"); photo("echoppe-1-quantite"); tailles(ctx, "echoppe", "principal");
		ctx.waitTicks(10); clic(ctx, "principal"); part("echoppe", "acheter", d, ",\"n\":\"3\"");
		maj("echoppe", donnees("echoppe-achete")); photo("echoppe-2-achete");
		JsonObject z = donnees("echoppe-achat"); z.addProperty("stock", 2); maj("echoppe", z); photo("echoppe-3-epuise"); clic(ctx, "principal"); attendre("", "épuisé, rien ne part");
		maj("echoppe", donnees("echoppe-prepare")); photo("echoppe-4-prepare"); vrai(!la("principal"), "rien en vente, rien à payer");
		JsonObject l = donnees("echoppe-louer");
		ouvrir("echoppe", l); ctx.waitTicks(12); photo("echoppe-5-louer"); clic(ctx, "principal"); attendre("", "louer demande d'abord"); ctx.waitTicks(12); clic(ctx, "principal"); part("echoppe", "louer", l, "");
	}

	private static void laSienne() {
		String[] sac = { "bread 12", "bone 41", "diamond_sword", "stick", "torch 48" };
		for (int i = 0; i < sac.length; i++) ordre(monde, "item replace entity @a hotbar." + i + " with minecraft:" + sac[i]);
		ordre(monde, "item replace entity @a inventory.3 with minecraft:amethyst_shard 33"); ordre(monde, "item replace entity @a inventory.4 with minecraft:golden_apple 2");
		JsonObject v = donnees("echoppe-vide");
		ouvrir("echoppe", v); ctx.waitTicks(12); photo("echoppe-6-vide");
		viser("sac.1", 1); part("echoppe", "deposer", v, ",\"s\":\"1\",\"tout\":\"1\"");
		JsonObject p = donnees("echoppe-depose"); maj("echoppe", p); photo("echoppe-7-depose"); ctx.waitTicks(10);
		clic(ctx, "sac.1"); attendre("", "un seul objet par échoppe"); photo("echoppe-7-un-seul");
		clic(ctx, "prix"); ctx.getInput().pressKey(GLFW.GLFW_KEY_DELETE); ctx.getInput().typeChars("240"); ctx.waitTicks(3); photo("echoppe-7-prix"); ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER); ctx.waitTicks(2);
		for (int i = 0; i < 3; i++) clic(ctx, "lot.plus");
		attendre("", "régler ne demande rien"); photo("echoppe-8-regle"); clic(ctx, "vente"); part("echoppe", "vente", p, ",\"prix\":\"240\",\"lot\":\"4\"");
		JsonObject e = donnees("echoppe-envente"); maj("echoppe", e); photo("echoppe-9-en-vente"); tailles(ctx, "sienne", "pause");
		JsonObject f = e.deepCopy(); f.remove("fait"); f.addProperty("stock", 40); f.addProperty("jeton", 80); clic(ctx, "prix.plus"); maj("echoppe", f); photo("echoppe-9-changer"); vrai(la("vente"), "une vente pendant qu'il règle efface son prix"); demande();
		clic(ctx, "prix.moins"); vrai(la("pause"), "revenu au même prix, il peut mettre en pause"); clic(ctx, "pile"); attendre("{\"m\":\"echoppe\",\"a\":\"retirer\",\"j\":\"80\",\"tout\":\"0\"}", "reprendre une pile");
		maj("echoppe", f); clic(ctx, "rendre"); attendre("", "rendre demande d'abord"); photo("echoppe-9-rendre");
		JsonObject moi = f.deepCopy(); moi.remove("fin"); moi.addProperty("jeton", 81); maj("echoppe", moi); clic(ctx, "rendre"); attendre("", "pas remballée tant qu'elle est pleine"); photo("echoppe-10-voyageur");
		clic(ctx, "liste"); attendre("{\"m\":\"echoppe\",\"a\":\"liste\",\"j\":\"81\"}", "sa liste");
		JsonObject l = donnees("echoppe-liste"), autre = donnees("echoppe-liste0"); l.addProperty("retour", true); l.addProperty("jeton", 82);
		for (var x : autre.getAsJsonArray("echoppes")) if (x.getAsJsonObject().has("fin")) { x.getAsJsonObject().addProperty("i", 5); l.getAsJsonArray("echoppes").add(x); }
		maj("echoppe", l); ctx.waitTicks(12); photo("echoppe-11-liste"); tailles(ctx, "liste", "reprendre.0");
		clic(ctx, "reprendre.0"); attendre("{\"m\":\"echoppe\",\"a\":\"reprendre\",\"j\":\"82\",\"i\":\"0\"}", "reprendre dans la réserve");
		JsonObject rien = l.deepCopy(); rien.add("reserve", new JsonArray()); rien.add("echoppes", new JsonArray()); maj("echoppe", rien); photo("echoppe-11-aucune");
		dire(ctx, monde, message(0, "echoppe", new JsonObject())); vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas l'échoppe"); demande();
	}

	private static void langue(String l) { ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); }
	private static void anglais() {
		langue("en_us");
		ecran(ctx, 1920, 1080, 4);
		ouvrir("marchand", donnees("marchand-elfe")); photo("en-vendre"); ouvrir("marchand", donnees("chat-expertise")); photo("en-chat");
		ouvrir("echoppe", donnees("echoppe-envente")); photo("en-sienne"); ouvrir("echoppe", donnees("echoppe-achat")); photo("en-achat"); ouvrir("echoppe", donnees("echoppe-louer")); photo("en-louer");
		dire(ctx, monde, message(0, "echoppe", new JsonObject()));
		langue("fr_fr");
		demande();
	}
}
