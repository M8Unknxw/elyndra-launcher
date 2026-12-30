package fr.elyndra.test;

import static fr.elyndra.test.Captures.ordre;
import static fr.elyndra.test.Captures.vrai;
import static fr.elyndra.test.EssaiMenus.attendre;
import static fr.elyndra.test.EssaiMenus.clic;
import static fr.elyndra.test.EssaiMenus.demande;
import static fr.elyndra.test.EssaiMenus.dire;
import static fr.elyndra.test.EssaiMenus.donnees;
import static fr.elyndra.test.EssaiMenus.message;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Menus;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

/** Un cosmétique pas à soi : son ombre lumineuse, jamais ses couleurs ; « Entrevoir », deux secondes, une fois par jour et par objet. */
final class EssaiMenuOmbre {
	private EssaiMenuOmbre() {}
	private static ClientGameTestContext c;
	private static TestSingleplayerContext m;
	private static final List<String> SIENS = List.of("chapeau_paille", "masque_plongee", "bois_renne", "couronne_houx");
	private static final Path FICHIER = FabricLoader.getInstance().getConfigDir().resolve("elyndra-entrevoir.json");

	private static JsonObject garde(String aussi, String... portes) {
		JsonObject d = donnees("profil-garde"), p = d.getAsJsonObject("p");
		String moi = c.computeOnClient(mc -> mc.player.getUUID().toString());
		d.addProperty("u", moi);
		for (int i = 0; i < 4; i++) p.getAsJsonArray("places").get(i).getAsJsonObject().remove("id");
		for (JsonElement x : p.getAsJsonArray("l")) {
			JsonObject o = x.getAsJsonObject();
			String id = o.get("id").getAsString();
			o.remove("la"); o.remove("eu");
			if (id.startsWith("tenue_")) o.addProperty("s", "~" + EssaiMenuApparence.empreinte(id.substring(6) + "__femme_3"));
			if (SIENS.contains(id) || id.equals(aussi)) o.addProperty("eu", true);
			else if (o.get("ou").getAsString().isEmpty()) o.addProperty("ou", "Dans le Coffre à Cosmétiques.");
			if (id.equals("bouee_donut")) o.addProperty("r", 1);
			if (Arrays.asList(portes).contains(id)) { o.addProperty("la", true); p.getAsJsonArray("places").get(o.get("p").getAsInt()).getAsJsonObject().addProperty("id", id); }
		}
		return d;
	}
	private static void ouvrir(JsonObject d) { dire(c, m, message(1, "profil", d)); c.waitTicks(8); demande(); }
	private static void maj(JsonObject d) { dire(c, m, message(2, "profil", d)); c.waitTicks(3); }
	private static void fermer() { dire(c, m, message(0, "profil", new JsonObject())); demande(); }
	private static void pause(long ms) { long t = System.nanoTime() + ms * 1_000_000; while (System.nanoTime() < t) c.waitTick(); }
	private static void souris() { c.getInput().setCursorPos(1100, 330); c.waitTicks(12); }
	private static Path photo(String nom) { return c.takeScreenshot("ombre-" + nom); }
	private static void fige(double vrai, double reflet) { c.runOnClient(mc -> Menus.ombreFigee(vrai, reflet)); c.waitTicks(2); }
	private static boolean la(String zone) { return c.computeOnClient(mc -> Menus.milieu(zone)) != null; }
	private static double[] etat() { return c.computeOnClient(mc -> Menus.ombre()); }
	private static void ombre(boolean voulue, String quoi) { double[] e = etat(); vrai(e != null && (e[0] > 0) == voulue && e[1] == 0, quoi + " : " + Arrays.toString(e)); }
	/** Choisit une case ; un clic de plus ne la repose pas. */
	private static void essayer(String id) { clic(c, "tenue." + id); pause(420); souris(); }
	private static void jusqua(boolean allume, String quoi) {
		long t = System.nanoTime() + 9_000_000_000L;
		while (System.nanoTime() < t) { double v = etat()[1]; if (allume ? v >= .999 : v <= 0) { if (!allume) c.waitTicks(3); return; } c.waitTick(); }
		vrai(false, quoi + " : " + Arrays.toString(etat()));
	}
	private interface Teinte { boolean est(int r, int v, int b); }
	private static final Teinte BLEU = (r, v, b) -> b > 90 && b > r + 35, ROUGE = (r, v, b) -> r > 80 && v < 60 && r > b + 25;
	/** Combien de points de cette teinte autour du personnage (1920 de large), sans les cases de gauche. */
	private static int compter(Path image, Teinte t) { return compter(image, t, 292); }
	private static int compter(Path image, Teinte t, int haut) {
		try (InputStream in = Files.newInputStream(image); NativeImage n = NativeImage.read(in)) {
			int k = 0;
			for (int y = haut; y < 850; y++) for (int x = 426; x < 758; x++) { int p = n.getPixel(x, y); if (t.est(p >> 16 & 255, p >> 8 & 255, p & 255)) k++; }
			return k;
		} catch (IOException e) { throw new UncheckedIOException(e); }
	}
	private static void ecrire(String s) { try { Files.writeString(FICHIER, s); } catch (IOException e) { throw new UncheckedIOException(e); } c.runOnClient(mc -> Menus.ombreRelire()); c.waitTicks(2); }
	private static String lire() { try { return Files.readString(FICHIER); } catch (IOException e) { throw new UncheckedIOException(e); } }

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		c = ctx; m = monde;
		c.runOnClient(EssaiMenuApparence::ranger);
		try { Files.deleteIfExists(FICHIER); } catch (IOException e) { throw new UncheckedIOException(e); }
		c.runOnClient(mc -> { Menus.ombreRelire(); Menus.ombreJour(0); Menus.ombreAiles(700); });                 // les ailes immobiles : deux images se comparent
		ouvrir(garde("")); souris();
		int rien = compter(photo("00-rien-essaye"), BLEU);
		ombre(false, "rien d'essayé, pas d'ombre");

		// 1. l'ombre : les ailes, légendaires
		essayer("ailes_givre"); attendre("", "essayer ne demande rien"); ombre(true, "les ailes sont une ombre");
		fige(0, 0); int o = compter(photo("01-ailes"), BLEU);
		fige(0, .45); int r = compter(photo("02-ailes-reflet"), BLEU);
		fige(1, 0); int v = compter(photo("03-ailes-couleurs"), BLEU);
		ElyndraClient.LOG.info("[Ombre] points bleus : sans {}, ombre {}, reflet {}, couleurs {}", rien, o, r, v);
		vrai(v > rien + 2500, "les vraies couleurs ne se voient pas : " + v);
		vrai(o < rien + 40 && r < rien + 40, "les couleurs des ailes transparaissent : " + o + ", " + r + " contre " + rien);
		for (int i = 1; i < 10; i++) { fige(i / 10.0, 0); photo("04-allume-" + i); }
		for (int i = 1; i < 8; i++) { fige(0, i / 8.0); photo("05-reflet-" + i); }
		fige(-1, -1);

		c.runOnClient(mc -> Menus.ombreAiles(-1));
		for (int i = 0; i < 6; i++) { fige(0, 0); pause(230); int k = compter(photo("05-bat-" + i), BLEU); vrai(k < rien + 40, "une aile qui bat laisse voir ses couleurs : " + k); }
		fige(-1, -1);

		// 2. Entrevoir, pour de vrai
		vrai(la("entrevoir") && !la("porter"), "un seul bouton : Entrevoir"); photo("06-bouton");
		clic(c, "entrevoir"); jusqua(true, "les couleurs ne viennent pas"); vrai(compter(photo("07-entrevu"), BLEU) > rien + 2500, "entrevoir ne montre pas les couleurs");
		attendre("", "entrevoir ne dit rien au serveur");
		jusqua(false, "les couleurs ne repartent pas"); c.waitTicks(3);
		ombre(true, "l'ombre revient"); fige(0, 0); vrai(compter(photo("08-demain"), BLEU) < rien + 40, "les couleurs restent"); fige(-1, -1);
		vrai(!la("entrevoir") && la("porter"), "déjà entrevu aujourd'hui : plus de bouton");
		vrai(lire().contains("ailes_givre"), "pas retenu : " + lire());
		c.runOnClient(mc -> Menus.ombreRelire()); c.waitTicks(2); vrai(!la("entrevoir"), "oublié au redémarrage");
		c.runOnClient(mc -> Menus.ombreJour(1)); c.waitTicks(2); vrai(la("entrevoir"), "le lendemain, le bouton ne revient pas");
		c.runOnClient(mc -> Menus.ombreJour(0)); c.waitTicks(2);

		// 3. un autre objet ; l'interrompre compte ; les clics de trop ne font rien
		c.runOnClient(mc -> Menus.ombreRelire());
		clic(c, "tenue.baleine"); vrai(la("entrevoir"), "un autre objet : le bouton est là"); pause(420);
		clic(c, "entrevoir"); clic(c, "entrevoir"); jusqua(true, "la baleine"); clic(c, "tenue.ailes_givre"); vrai(etat()[1] == 0, "changer d'objet n'arrête pas"); ombre(true, "l'ombre des ailes"); pause(420);
		clic(c, "tenue.baleine"); vrai(!la("entrevoir"), "interrompu : compté"); pause(420); souris(); fige(0, .4); photo("09-baleine"); fige(.5, 0); photo("10-baleine-allume"); fige(-1, -1);
		// un clic aussitôt après l'avoir choisi ne le gâche pas
		double[] q = c.computeOnClient(mc -> Menus.milieu("tenue.bouee_donut")), e = c.computeOnClient(mc -> Menus.milieu("porter"));
		c.getInput().setCursorPos(q[0] * 4, q[1] * 4); c.waitTicks(1); c.getInput().pressMouse(0); c.waitTicks(1); c.getInput().setCursorPos(e[0] * 4, e[1] * 4); c.getInput().pressMouse(0); c.waitTicks(1);
		double trop = etat()[1]; ElyndraClient.LOG.info("[Ombre] clic aussitôt : {}", trop);
		pause(420); souris(); fige(0, .5); photo("11-bouee"); fige(-1, -1);
		clic(c, "tenue.hotte_cadeaux"); pause(420); clic(c, "entrevoir"); jusqua(true, "la hotte"); clic(c, "filtre.2"); vrai(etat()[1] == 0, "changer de filtre n'arrête pas"); vrai(!la("entrevoir"), "changer de filtre : compté"); photo("12-hotte-filtre"); clic(c, "filtre.0");

		// 4. le double-clic, l'objet à soi
		q = c.computeOnClient(mc -> Menus.milieu("tenue.meduse"));
		c.getInput().setCursorPos(q[0] * 4, q[1] * 4); c.waitTicks(2); c.getInput().pressMouse(0); c.getInput().pressMouse(0); c.waitTicks(4);
		attendre("", "double-clic sur un objet pas à soi"); vrai(etat()[1] == 0, "un double-clic entrevoit");
		clic(c, "tenue.masque_plongee"); ombre(false, "un objet à soi garde ses couleurs"); vrai(!la("entrevoir") && la("porter"), "un objet à soi : pas d'Entrevoir");
		maj(garde("ailes_givre")); essayer("ailes_givre"); ombre(false, "gagné : plus d'ombre"); vrai(!la("entrevoir"), "gagné : plus d'Entrevoir");
		c.runOnClient(mc -> Menus.ombreAiles(700)); c.waitTicks(3);
		int sien = compter(photo("13-ailes-a-soi"), BLEU); vrai(Math.abs(sien - v) < 700, "l'aperçu d'un objet à soi a changé : " + sien + " contre " + v);

		c.runOnClient(mc -> Menus.ombreAiles(-1));
		ElyndraClient.LOG.info("[Ombre] à soi {}, entrevu {}", sien, v);

		// 5. ce qu'il porte déjà ne change pas
		maj(garde("ailes_givre", "ailes_givre", "bois_renne")); essayer("bouee_donut"); ombre(true, "la bouée seule"); fige(0, .3); vrai(compter(photo("14-ailes-portees-bouee-ombre"), BLEU) > 1500, "ce qu'il porte s'éteint aussi"); fige(-1, -1);
		clic(c, "tenue.baleine"); pause(420); souris(); fige(0, 0); photo("15-baleine-a-la-place-des-bois"); fige(-1, -1);

		// 6. une tenue : le visage reste, l'habit est une ombre
		maj(garde("")); clic(c, "filtre.4"); clic(c, "tenue.tenue_noble"); c.waitTicks(30); pause(420); souris(); ombre(true, "la tenue est une ombre");
		fige(1, 0); v = compter(photo("16-tenue-couleurs"), ROUGE, 500); fige(0, 0); o = compter(photo("17-tenue"), ROUGE, 500); fige(0, .5); photo("18-tenue-reflet"); fige(.5, 0); photo("19-tenue-allume"); fige(-1, -1);
		ElyndraClient.LOG.info("[Ombre] points rouges : ombre {}, couleurs {}", o, v);
		vrai(v > 3000 && o < 150, "les couleurs de la tenue transparaissent : " + o + " contre " + v);
		clic(c, "entrevoir"); jusqua(true, "la tenue"); photo("20-tenue-entrevue"); jusqua(false, "la tenue s'éteint"); vrai(!la("entrevoir"), "la tenue : une fois");
		for (String t : new String[] { "lavelune", "officier", "seve" }) if (la("tenue.tenue_" + t)) { clic(c, "tenue.tenue_" + t); c.waitTicks(30); pause(420); souris(); fige(0, .35); photo("21-tenue-" + t); fige(-1, -1); }
		clic(c, "filtre.0");

		// 7. un casque et une armure dessous ; accroupi ; des élytres
		ordre(monde, "item replace entity @a armor.head with netherite_helmet"); ordre(monde, "item replace entity @a armor.chest with diamond_chestplate"); ordre(monde, "item replace entity @a weapon.mainhand with diamond_sword"); c.waitTicks(6);
		essayer("baleine"); fige(0, 0); photo("22-casque-epee-baleine"); essayer("ailes_givre"); photo("23-armure-ailes"); fige(-1, -1);
		ordre(monde, "item replace entity @a armor.chest with elytra"); c.waitTicks(6); ombre(false, "sous des élytres, le dos ne se voit pas"); vrai(!la("entrevoir"), "rien à entrevoir sous des élytres"); photo("24-elytres");
		for (String s : new String[] { "armor.head", "armor.chest", "weapon.mainhand" }) ordre(monde, "item replace entity @a " + s + " with air");
		c.waitTicks(6);

		// 8. le fichier : abîmé, trop gros, d'hier, bizarre
		String jour = java.time.LocalDate.now().toString(), qui = c.computeOnClient(mc -> mc.player.getUUID().toString());
		vrai(!la("entrevoir"), "les ailes ont déjà été entrevues");
		String bon = "{\"jour\":\"" + jour + "\",\"vus\":{\"" + qui + "\":[\"ailes_givre\"]}}";
		for (String s : new String[] { "", "{", "n'importe quoi", "[]", "{\"jour\":\"" + jour + "\",\"vus\":[]}", "{\"jour\":\"" + jour + "\",\"vus\":{\"x\":[1]}}", "[".repeat(90000), bon.replace(jour, "2020-01-01"), bon + " ".repeat(300000) }) {
			ecrire(s); vrai(la("entrevoir"), "fichier abîmé, on ne repart pas de zéro : " + s.substring(0, Math.min(60, s.length())));
		}
		ecrire(bon); vrai(!la("entrevoir"), "un bon fichier n'est pas lu");
		ecrire(bon.replace(qui, "00000000-0000-0000-0000-000000000001")); vrai(la("entrevoir"), "le coup d'œil d'un autre compte compte pour nous");
		ecrire("{"); clic(c, "entrevoir"); jusqua(true, "après un fichier abîmé"); vrai(lire().contains(qui), "le fichier n'est pas réparé : " + lire());

		// 9. fermé au milieu : tout s'arrête, tout est rendu ; compté
		vrai(c.computeOnClient(mc -> Menus.ombreGardee()), "les images devraient être là");
		fermer(); vrai(!c.computeOnClient(mc -> Menus.ombreGardee()), "des images restent en mémoire, menu fermé");
		ouvrir(garde("")); clic(c, "tenue.ailes_givre"); vrai(!la("entrevoir"), "fermer au milieu : compté");
		// le coût, et les reflets coupés dans l'accessibilité du jeu
		c.runOnClient(mc -> Menus.ombreCout()); c.waitTicks(60); double cout = c.computeOnClient(mc -> Menus.ombreCout()); ElyndraClient.LOG.info("[Ombre] {} us par dessin", cout);
		c.runOnClient(mc -> mc.options.glintSpeed().set(0.0)); essayer("ailes_givre"); clic(c, "tenue.ailes_givre"); pause(900); souris(); photo("25-sans-reflets"); c.runOnClient(mc -> mc.options.glintSpeed().set(0.5));
		// les tailles, l'anglais, le bouton d'après
		c.runOnClient(mc -> { Menus.ombreJour(1); }); if (etat()[0] == 0) clic(c, "tenue.ailes_givre"); pause(420); souris(); fige(0, .45); EssaiMenus.tailles(c, "ombre", "entrevoir");
		c.runOnClient(mc -> Menus.ombreJour(0)); ecrire(bon); EssaiMenus.tailles(c, "ombre-demain", "porter");
		c.runOnClient(mc -> { mc.options.languageCode = "en_us"; mc.getLanguageManager().setSelected("en_us"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); }); c.waitTicks(4); photo("26-anglais-demain");
		c.runOnClient(mc -> Menus.ombreJour(1)); c.waitTicks(3); photo("27-anglais");
		c.runOnClient(mc -> { Menus.ombreJour(0); mc.options.languageCode = "fr_fr"; mc.getLanguageManager().setSelected("fr_fr"); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		fige(-1, -1); fermer();
	}
}
