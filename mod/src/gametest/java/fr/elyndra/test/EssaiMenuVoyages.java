package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;
import static fr.elyndra.test.EssaiMenus.ouvert;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sun.net.httpserver.HttpServer;
import fr.elyndra.client.CarteDonnees;
import fr.elyndra.client.Menus;
import fr.elyndra.client.Patchnotes;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

/** Le Maître de Voyage : la carte, la fiche, la liste et le départ. Même forme que sur un vrai Paper ; villes, lieux et terrain inventés. */
final class EssaiMenuVoyages {
	private EssaiMenuVoyages() {}

	private static boolean la(ClientGameTestContext ctx, String nom) { return ctx.computeOnClient(mc -> Menus.milieu(nom)) != null; }
	private static void touche(ClientGameTestContext ctx, int t) { ctx.getInput().pressKey(t); ctx.waitTicks(3); }
	private static void ailleurs(ClientGameTestContext ctx) { ctx.getInput().setCursorPos(4, 4); ctx.waitTicks(3); }
	private static void survol(ClientGameTestContext ctx, String nom) {
		double[] m = ctx.computeOnClient(mc -> Menus.milieu(nom));
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
	}
	private static void prendre(ClientGameTestContext ctx, String nom) { ctx.waitTicks(12); ailleurs(ctx); ctx.takeScreenshot("voyages-" + nom); }
	private static void carte(ClientGameTestContext ctx, String s) { ctx.runOnClient(mc -> CarteDonnees.recevoir(s.getBytes(StandardCharsets.UTF_8))); ctx.waitTicks(3); }
	private static JsonObject avec(JsonObject d, Consumer<JsonObject> f) { JsonObject o = d.deepCopy(); f.accept(o); return o; }
	private static JsonObject de(JsonObject d, String nom) { for (var x : d.getAsJsonArray("l")) if (x.getAsJsonObject().has("n") && x.getAsJsonObject().get("n").getAsString().equals(nom)) return x.getAsJsonObject(); throw new AssertionError(nom); }
	private static String voulu(int i, int j) { return "{\"i\":\"" + i + "\",\"j\":\"" + j + "\",\"m\":\"voyages\",\"a\":\"partir\"}"; }

	private static double bruit(double x, double z, int s) {
		int a = (int) Math.floor(x), b = (int) Math.floor(z);
		double u = x - a, v = z - b;
		u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v);
		return (h(a, b, s) * (1 - u) + h(a + 1, b, s) * u) * (1 - v) + (h(a, b + 1, s) * (1 - u) + h(a + 1, b + 1, s) * u) * v;
	}
	private static double h(int x, int z, int s) { int n = x * 374761393 + z * 668265263 + s * 1274126177; n = (n ^ n >>> 13) * 1103515245; return ((n ^ n >>> 16) & 0xFFFF) / 65535.0; }
	/** Une côte, des bois, des monts : rien de vrai. */
	private static byte[] terrain(int mx, int mz) throws IOException {
		if (mx < -1 || mx > 5 || mz < -2 || mz > 1) return new byte[0];
		BufferedImage im = new BufferedImage(256, 256, BufferedImage.TYPE_INT_ARGB);
		for (int j = 0; j < 256; j++) for (int i = 0; i < 256; i++) {
			double x = mx * 512 + i * 2, z = mz * 512 + j * 2, e = Math.hypot((x - 1000) / 950, (z + 90) / 620);
			double a = .55 * bruit(x / 340, z / 340, 1) + .28 * bruit(x / 120, z / 120, 2) + .17 * bruit(x / 34, z / 34, 3) + .42 - .5 * e * e, bois = bruit(x / 150, z / 150, 7) + .35 * bruit(x / 14, z / 14, 8), mont = bruit(x / 230, z / 230, 11);
			boolean fleuve = Math.abs(x - 900 - 160 * Math.sin(z / 210) - 40 * Math.sin(z / 60)) < 13;
			int c = a < .38 ? 0x1C3A7E : a < .45 ? 0x29529C : fleuve ? 0x2F5FB0 : a < .465 ? 0xB8AA74 : mont > .86 ? 0xB9BEC4 : mont > .76 ? 0x7C8084 : bois > .82 ? 0x35602A : 0x5E8C40;
			if (e > 1.35) continue;
			int k = (int) ((h((int) x, (int) z, 5) - .5) * 16);
			c = Math.clamp((c >> 16 & 255) + k, 0, 255) << 16 | Math.clamp((c >> 8 & 255) + k, 0, 255) << 8 | Math.clamp((c & 255) + k, 0, 255);
			im.setRGB(i, j, 0xFF000000 | c);
		}
		ByteArrayOutputStream o = new ByteArrayOutputStream();
		javax.imageio.ImageIO.write(im, "png", o);
		return o.toByteArray();
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		HttpServer web;
		try {
			web = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		} catch (IOException e) { throw new UncheckedIOException(e); }
		web.createContext("/", x -> {
			String q = x.getRequestURI().getQuery();
			byte[] b = new byte[0];
			if (x.getRequestURI().getPath().equals("/carte.php") && q.startsWith("monde=essai&")) b = terrain(Integer.parseInt(q.replaceAll(".*[?&]x=(-?\\d+).*", "$1")), Integer.parseInt(q.replaceAll(".*[?&]z=(-?\\d+).*", "$1")));
			x.sendResponseHeaders(b.length == 0 ? 404 : 200, b.length == 0 ? -1 : b.length);
			try (OutputStream o = x.getResponseBody()) { o.write(b); }
		});
		web.start();
		try {
			ctx.runOnClient(mc -> { Patchnotes.essaiSite("http://127.0.0.1:" + web.getAddress().getPort()); CarteDonnees.arriver(true); });
			essai(ctx, monde);
		} finally {
			ctx.runOnClient(mc -> CarteDonnees.arriver(false));
			web.stop(0);
		}
	}

	private static void essai(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		demande();
		JsonObject d = donnees("voyages");
		String lieux = donnees("voyages-carte").toString();
		carte(ctx, lieux);
		carte(ctx, "{\"e\":[\"essai\",\"\",0,0]}");
		dire(ctx, monde, message(1, "voyages", d));
		vrai(ouvert(ctx).equals("voyages"), "le menu des voyages ne s'ouvre pas");
		ctx.waitTicks(60);
		prendre(ctx, "1-ouvert");
		vrai(la(ctx, "point.4") && la(ctx, "point.1") && la(ctx, "point.2"), "sa ville, Velika ou le phare ne sont pas sur la carte");
		vrai(!la(ctx, "point.3") && !la(ctx, "point.11"), "un lieu verrouillé, ou absent de la carte publique, a un point");
		attendre("", "ouvrir ne demande rien");

		// choisir sur la carte, dans la liste, au clavier
		clic(ctx, "point.1"); attendre("", "choisir ne demande rien"); prendre(ctx, "2-velika");
		clic(ctx, "partir"); attendre(voulu(1, 12), "partir à Velika");
		clic(ctx, "partir"); attendre("", "deuxième clic : une seule demande");
		dire(ctx, monde, message(2, "voyages", avec(d, o -> { o.addProperty("j", 13); o.addProperty("non", "prix"); de(o, "Velika").addProperty("p", 25.5); })));
		ctx.getInput().pressMouse(0); ctx.waitTicks(3); attendre("", "le prix vient de changer sous la souris"); prendre(ctx, "2-prix-change");
		ctx.waitTicks(20); clic(ctx, "partir"); attendre(voulu(1, 13), "partir au nouveau prix"); dire(ctx, monde, message(2, "voyages", d));
		clic(ctx, "point.7"); prendre(ctx, "3-ville-en-guerre-ailleurs"); clic(ctx, "point.9"); prendre(ctx, "3-guerre"); clic(ctx, "partir"); attendre("", "pas de vol vers l'ennemi");
		survol(ctx, "ligne.4"); for (int i = 0; i < 12; i++) ctx.getInput().scroll(-1); ctx.waitTicks(3); clic(ctx, "ligne.3"); prendre(ctx, "4-verrouillee"); clic(ctx, "partir"); attendre("", "verrouillée : rien ne part");
		touche(ctx, GLFW.GLFW_KEY_UP); for (int i = 0; i < 12; i++) touche(ctx, GLFW.GLFW_KEY_UP); vrai(la(ctx, "ligne.4"), "les flèches ne remontent pas la liste"); attendre("", "les flèches ne demandent rien");
		dire(ctx, monde, message(2, "voyages", avec(d, o -> { o.addProperty("bourse", 12); o.addProperty("vols", 16); for (var x : o.getAsJsonArray("l")) if (x.getAsJsonObject().has("p") && x.getAsJsonObject().get("p").getAsDouble() > 12 && x.getAsJsonObject().get("etat").getAsInt() == 0) x.getAsJsonObject().addProperty("etat", 3); })));
		clic(ctx, "point.5"); prendre(ctx, "5-pauvre"); clic(ctx, "partir"); attendre("", "pas assez : rien ne part");
		dire(ctx, monde, message(2, "voyages", d));

		// filtres et recherche
		clic(ctx, "filtre.1"); vrai(la(ctx, "ligne.4") && !la(ctx, "ligne.1"), "« Mes villes » ne filtre pas"); clic(ctx, "filtre.3"); vrai(la(ctx, "ligne.1") && !la(ctx, "ligne.4"), "« Lieux » ne filtre pas"); prendre(ctx, "6-lieux"); clic(ctx, "filtre.0");
		clic(ctx, "cherche"); ctx.getInput().typeChars("valdore"); ctx.waitTicks(3); vrai(la(ctx, "ligne.8") && !la(ctx, "ligne.4") && ouvert(ctx).equals("voyages"), "la recherche ne trouve pas Valdoré"); clic(ctx, "ligne.8"); prendre(ctx, "6-cherche"); clic(ctx, "effacer");
		attendre("", "chercher ne demande rien");
		// la carte bouge
		double[] avant = ctx.computeOnClient(mc -> Menus.milieu("point.4"));
		survol(ctx, "point.4"); ctx.getInput().scroll(3); prendre(ctx, "7-zoom");
		clic(ctx, "carte.tout"); ctx.waitTicks(25);
		double[] m = ctx.computeOnClient(mc -> Menus.milieu("point.4"));
		vrai(Math.hypot(m[0] - avant[0], m[1] - avant[1]) < 4, "« tout voir » ne revient pas");
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		ctx.getInput().setCursorPos(m[0] * k - 200, m[1] * k + 190); ctx.waitTicks(2); ctx.getInput().holdMouse(0); ctx.waitTicks(2); ctx.getInput().setCursorPos(m[0] * k - 320, m[1] * k + 140); ctx.waitTicks(2); ctx.getInput().releaseMouse(0); ctx.waitTicks(4);
		double[] q = ctx.computeOnClient(mc -> Menus.milieu("point.4"));
		vrai(Math.abs(q[0] - m[0] + 120 / k) < 2 && Math.abs(q[1] - m[1] + 50 / k) < 2, "la carte ne se tire pas : " + (q[0] - m[0]) * k + " " + (q[1] - m[1]) * k);
		clic(ctx, "carte.tout"); ctx.waitTicks(20);
		clic(ctx, "ligne.4");
		EssaiMenus.tailles(ctx, "voyages", "partir");
		survol(ctx, "ligne.4"); vrai(la(ctx, "ligne.4") && !la(ctx, "ligne.12"), "ses villes ne sont pas en haut");
		for (int i = 0; i < 12; i++) ctx.getInput().scroll(-1);
		ctx.waitTicks(3); vrai(!la(ctx, "ligne.4") && la(ctx, "ligne.12") && la(ctx, "ligne.3"), "la liste ne défile pas");

		// en anglais
		ctx.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		clic(ctx, "point.7"); prendre(ctx, "8-anglais");
		ctx.runOnClient(mc -> { mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });

		// la ville regardée disparaît ; le clic parti dans le même instant ne vise pas une autre
		clic(ctx, "point.7"); survol(ctx, "partir"); demande();
		dire(ctx, monde, message(2, "voyages", avec(d, o -> { o.addProperty("j", 20); o.addProperty("non", "fini"); JsonArray l = o.getAsJsonArray("l"); for (int i = l.size() - 1; i >= 0; i--) if (List.of(5, 7).contains(l.get(i).getAsJsonObject().get("i").getAsInt())) l.remove(i); })));
		ctx.getInput().pressMouse(0); ctx.waitTicks(3); attendre("", "la suivante part à sa place"); prendre(ctx, "9-disparue");

		// beaucoup de villes
		dire(ctx, monde, message(2, "voyages", avec(d, o -> { for (int i = 0; i < 90; i++) { JsonObject x = de(o, "Rochenoire").deepCopy(); x.addProperty("i", 100 + i); x.addProperty("v", 1000 + i); x.addProperty("n", "Ville au nom vraiment long " + i); x.addProperty("d", 12_345 + i); x.addProperty("p", 400); o.getAsJsonArray("l").add(x); } })));
		clic(ctx, "filtre.2"); survol(ctx, "ligne.4"); for (int i = 0; i < 40; i++) ctx.getInput().scroll(-1); ctx.waitTicks(3); vrai(la(ctx, "ligne.134"), "la longue liste ne défile pas"); clic(ctx, "ligne.134"); prendre(ctx, "9-beaucoup"); clic(ctx, "filtre.0");

		// un message abîmé ne change rien
		int ignores = ctx.computeOnClient(mc -> Menus.ignores());
		List<JsonObject> abimes = new ArrayList<>(List.of(avec(d, o -> o.remove("j")), avec(d, o -> de(o, "Velika").addProperty("etat", 9)), avec(d, o -> de(o, "Velika").addProperty("p", -5)), avec(d, o -> de(o, "Velika").addProperty("c", "pas un modèle")), avec(d, o -> o.addProperty("non", "zut")), avec(d, o -> o.addProperty("x", 99_999_999))));
		for (JsonObject x : abimes) dire(ctx, monde, message(2, "voyages", x));
		vrai(ctx.computeOnClient(mc -> Menus.ignores()) == ignores + abimes.size() && la(ctx, "partir"), "un message abîmé est passé");
		demande();
		touche(ctx, GLFW.GLFW_KEY_ESCAPE); attendre("{\"m\":\"voyages\",\"a\":\"fermer\"}", "fermer le dit au serveur");

		// sans carte pour ce monde : un parchemin vierge, sa ville placée quand même ; puis aucune destination
		carte(ctx, "{\"e\":[\"\",\"\",0,0]}");
		dire(ctx, monde, message(1, "voyages", d)); prendre(ctx, "10-sans-carte");
		vrai(la(ctx, "point.4") && !la(ctx, "point.1"), "sans carte : seule sa ville est placée");
		carte(ctx, "{\"e\":[\"essai\",\"\",0,0]}");
		dire(ctx, monde, message(1, "voyages", avec(d, o -> o.add("l", new JsonArray())))); prendre(ctx, "10-aucune");
		// un seul autre lieu, loin
		dire(ctx, monde, message(1, "voyages", avec(d, o -> { JsonArray l = new JsonArray(); l.add(de(d, "Lunargent")); o.add("l", l); }))); prendre(ctx, "11-loin");
		dire(ctx, monde, message(0, "voyages", new JsonObject()));
		vrai(ouvert(ctx).isEmpty(), "le serveur ne ferme pas le menu");
		demande();
		ecran(ctx, 1920, 1080, 4);
	}
}
