package fr.elyndra.test;

import static fr.elyndra.test.Captures.ecran;
import static fr.elyndra.test.Captures.ordre;

import com.google.gson.JsonObject;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import fr.elyndra.client.Bulles;
import fr.elyndra.client.BullesDonnees;
import fr.elyndra.client.CraftsDonnees;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.Interface;
import fr.elyndra.client.Serveur;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.lwjgl.glfw.GLFW;

/** Les bulles d'objets : de vrais objets, avec les étiquettes et les lignes écrites par les plugins sur un vrai Paper (essais/bulles-objets.json), puis tout ce qui pourrait les faire dérailler. */
final class EssaiBulles {
	private EssaiBulles() {}
	private static JsonObject objets;
	/** Les écarts, tous dits à la fin : un seul passage les montre tous. */
	private static final List<String> soucis = new ArrayList<>();
	private static void vrai(boolean b, String s) { if (!b) { soucis.add(s); ElyndraClient.LOG.error("[ECART] {}", s); } }
	/** Les cases du sac (0 à 8 la barre, 9 à 35 le sac) vues dans l'écran d'inventaire. */
	private static int menu(int n) { return n < 9 ? 36 + n : n; }

	private static String fichier(String n) { try (InputStream in = EssaiBulles.class.getResourceAsStream("/essais/" + n)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); } catch (IOException e) { throw new UncheckedIOException(e); } }
	private static ItemStack objet(ServerPlayer p, String cle) { return lire(p, objets.get(cle).getAsString().replace("@moi", p.getUUID().toString())); }
	private static ItemStack lire(ServerPlayer p, String s) {
		try { return ItemStack.CODEC.parse(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), TagParser.parseCompoundFully(s)).getOrThrow(); }
		catch (CommandSyntaxException e) { throw new AssertionError(s, e); }
	}
	private interface Geste { void faire(ServerPlayer p); }
	private static void serveur(ClientGameTestContext ctx, TestSingleplayerContext monde, Geste g) {
		monde.getServer().runOnServer(q -> g.faire(q.getPlayerList().getPlayers().get(0)));
		ctx.waitTicks(5);
	}
	private static void viser(ClientGameTestContext ctx, int caseMenu) {
		double k = ctx.computeOnClient(mc -> (double) mc.getWindow().getGuiScale());
		int[] m = ctx.computeOnClient(mc -> Bulles.milieu(caseMenu));
		ctx.getInput().setCursorPos(m[0] * k, m[1] * k);
		ctx.waitTicks(3);
	}
	private static String dit(ClientGameTestContext ctx) { return ctx.computeOnClient(mc -> Bulles.dit()); }
	/** Vise, capture, et vérifie que la bulle dit bien tout ça (« !… » : ne dit pas). */
	private static void voir(ClientGameTestContext ctx, int caseMenu, String nom, String... mots) {
		viser(ctx, caseMenu);
		String d = dit(ctx);
		ElyndraClient.LOG.info("[Bulle {}]\n{}", nom, d);
		ctx.takeScreenshot("bulle-" + nom);
		for (String m : mots) vrai(m.startsWith("!") && !m.startsWith("! ") ? !d.contains(m.substring(1)) : d.contains(m), nom + " : « " + m + " » dans\n" + d);
		int[] z = ctx.computeOnClient(mc -> Bulles.place()), t = ctx.computeOnClient(mc -> new int[] { mc.getWindow().getWidth(), mc.getWindow().getHeight(), Bulles.soucis() });
		vrai(z[0] >= 0 && z[1] >= 0 && z[2] <= t[0] && z[3] <= t[1], nom + " sort de l'écran : " + java.util.Arrays.toString(z));
		vrai(t[2] == 0, nom + " : une bulle a raté");
	}

	/** Les glyphes de sort posés sur la baguette. */
	static void glyphes(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		objets = EssaiMenus.donnees("bulles-glyphes");
		ordre(monde, "gamemode survival @a");
		serveur(ctx, monde, p -> { p.getInventory().clearContent(); p.getInventory().setItem(2, objet(p, "baguette")); ServerPlayNetworking.send(p, new Serveur.Niveau(26)); ServerPlayNetworking.send(p, new Serveur.Coup(2.5f, 15, 3.6f)); });
		ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		ctx.waitTicks(130);
		voir(ctx, menu(2), "glyphes", "Bâton du pyromancien", "- Glyphe de Hâte | recharge des sorts −10 %", "- Glyphe de Braise | durée des brûlures +40 %", "- Emplacement de glyphe libre | chez Séverin", "!✵");
		ctx.setScreen(() -> null);
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Coup(-3, 15, 3.6f)));   // l'essai des bulles commence sans ces chiffres
		if (!soucis.isEmpty()) throw new AssertionError(String.join("\n", soucis));
	}

	/** Un sac qui contient un tas de plus de 64 (le serveur en permet 99) : le pointer puis le quitter faisait planter Minecraft (MC-306072). */
	private static void sacs(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		String sac = "{id:\"minecraft:bundle\",count:1,components:{\"minecraft:bundle_contents\":[{id:\"minecraft:cobblestone\",count:80},{id:\"minecraft:bread\",count:7}]}}";
		ordre(monde, "gamemode survival @a");
		serveur(ctx, monde, p -> { p.getInventory().clearContent(); p.getInventory().setItem(10, lire(p, sac)); });
		ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		ctx.waitTicks(6);
		for (int i = 0; i < 2; i++) {
			viser(ctx, menu(10)); ctx.waitTicks(4);
			if (i == 0) ctx.takeScreenshot("bulle-sac-80");
			ctx.getInput().scroll(-1); ctx.waitTicks(3); ctx.getInput().scroll(-1); ctx.waitTicks(3);
			viser(ctx, menu(20)); ctx.waitTicks(4);
		}
		var c = ctx.computeOnClient(mc -> mc.player.getInventory().getItem(10).get(DataComponents.BUNDLE_CONTENTS).itemCopyStream().mapToInt(ItemStack::getCount).sum());
		vrai(c == 87, "le sac a perdu des objets : " + c);
		ctx.setScreen(() -> null);
		serveur(ctx, monde, p -> p.getInventory().clearContent());
	}

	static void tout(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		sacs(ctx, monde);
		objets = EssaiMenus.donnees("bulles-objets");
		ctx.runOnClient(mc -> CraftsDonnees.charger());
		for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> CraftsDonnees.fiches() != null); i++) ctx.waitTicks(20);
		boolean fiches = ctx.computeOnClient(mc -> CraftsDonnees.fiches() != null);
		ElyndraClient.LOG.info("[Essai bulles] fiches des crafts : {}", fiches);
		ctx.waitTicks(40);                                                  // le site n'a pas encore bulles.json : on le donne à la main
		ctx.runOnClient(mc -> { try { BullesDonnees.essai(fichier("bulles.json")); } catch (IOException e) { throw new UncheckedIOException(e); } });
		ordre(monde, "gamemode survival @a");
		serveur(ctx, monde, p -> {
			p.getInventory().clearContent();
			String[] l = { "epee_bleue", "epee_diable", "baguette", "elite", "oak", "bow", "iron_sword", "", "canne", "plastron_diable", "heaume_veilleur", "pioche_rose", "coeur_braise", "pierre_affinage", "croc_dore", "eclat_bleu", "potion_mana", "meuble_ec_lit_violet", "douteux", "prise", "insecte" };
			for (int i = 0; i < l.length; i++) if (objets.has(l[i])) p.getInventory().setItem(i, objet(p, l[i]));
			p.getInventory().getItem(12).setCount(3);
			p.getInventory().setSelectedSlot(0);
			p.setItemSlot(EquipmentSlot.HEAD, objet(p, "bassinet_croissant")); p.setItemSlot(EquipmentSlot.CHEST, objet(p, "plastron_bleu")); p.setItemSlot(EquipmentSlot.LEGS, objet(p, "jambieres_diable")); p.setItemSlot(EquipmentSlot.FEET, objet(p, "bottes_diable"));
			ServerPlayNetworking.send(p, new Serveur.Niveau(26));
		});
		ordre(monde, "item replace entity @a container.4 with oak_log 64");
		ordre(monde, "item replace entity @a container.7 with barrier[custom_name={text:\"Case scellée\",color:\"#FFD66E\",italic:0b},lore=[{text:\"La prochaine à s'ouvrir : niveau \",color:\"gray\",italic:0b,extra:[{text:\"27\",color:\"white\"}]},{text:\"Les chaînes tremblent déjà.\",color:\"dark_gray\",italic:0b}],custom_data={PublicBukkitValues:{\"elyndracore:locked_slot\":1b,\"elyndracore:locked_level\":27}}]");
		ordre(monde, "item replace entity @a container.21 with shulker_box[container=[{slot:0,item:{id:\"minecraft:diamond\",count:12}},{slot:3,item:{id:\"minecraft:bread\",count:7}}]]");
		ordre(monde, "item replace entity @a container.22 with bundle[bundle_contents=[{id:\"minecraft:diamond\",count:12},{id:\"minecraft:bread\",count:7},{id:\"minecraft:torch\",count:20}]]");
		ordre(monde, "item replace entity @a container.23 with written_book[written_book_content={title:\"Le vieux carnet\",author:\"Meow\",generation:1,pages:[\"a\"]}]");
		ordre(monde, "item replace entity @a container.24 with potion[potion_contents={potion:\"minecraft:strong_swiftness\"}]");
		ordre(monde, "item replace entity @a container.25 with enchanted_book[stored_enchantments={\"minecraft:looting\":2,\"minecraft:binding_curse\":1}]");
		ordre(monde, "item replace entity @a container.26 with diamond_sword");
		ordre(monde, "item replace entity @a container.27 with filled_map");
		serveur(ctx, monde, p -> {
			// un nom d'enclume piégé : codes de couleur, retournement du texte, signes de tous les pays, très long
			ItemStack a = new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
			a.set(DataComponents.CUSTOM_NAME, Component.literal("§k§4Épée\u202E de 龍の剣 \u200B\n§lMeow le très grand et très long nom qui n'en finit jamais"));
			p.getInventory().setItem(28, a);
			// une très longue description, avec des lignes inconnues et une ligne plus large que la bulle
			ItemStack b = objet(p, "plastron_diable");
			List<Component> l = new ArrayList<>(b.get(DataComponents.LORE).lines());
			for (int i = 1; i <= 40; i++) l.add(Component.literal("Ligne inconnue numéro " + i + (i % 7 == 0 ? ", bien trop longue pour tenir d'un seul tenant dans une bulle de cette largeur, même en serrant" : "")).withColor(0x5555FF));
			b.set(DataComponents.LORE, new ItemLore(l));
			p.getInventory().setItem(29, b);
			ItemStack c = objet(p, "epee_diable");                             // brisée, ligne de renfort plus bavarde, ligne d'un autre plugin
			l = new ArrayList<>(c.get(DataComponents.LORE).lines());
			l.replaceAll(x -> x.getString().startsWith("✧") ? Component.literal("✧ Renfort +5 : dégâts +10 %") : x);
			l.add(Component.literal("✖ Brisé, à réparer")); l.add(Component.literal("Forgée par Meow").withStyle(net.minecraft.ChatFormatting.BLACK));
			c.set(DataComponents.LORE, new ItemLore(l)); c.setDamageValue(c.getMaxDamage() - 1);
			p.getInventory().setItem(30, c);
			ItemStack f = new ItemStack(net.minecraft.world.item.Items.STICK); f.set(DataComponents.CUSTOM_NAME, Component.literal(" ")); p.getInventory().setItem(31, f);
		});
		ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		ctx.waitTicks(6);

		ctx.waitTicks(130);                                                 // les progrès du jeu s'en vont
		// ---- les huit bulles validées
		voir(ctx, menu(2), "1-baguette", "Bâton du pyromancien", "(Voie du Feu)", "Liée à ton âme", "<droite> tenu : Il grossit", "<gauche> : Attaque de base", "[F] : Changer de sort", "[Maj] + [F] : Ouvrir le grimoire", "!Dégâts");
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Coup(2.5f, 15, 3.6f)));
		voir(ctx, menu(2), "1-baguette-chiffres", "Dégâts de base = 1,25 cœur", "Contre les créatures = 4,5 cœurs", "Coups par seconde = 1,3", "<gauche> : Attaque de base");
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Coup(-3, 15, 3.6f)));
		voir(ctx, menu(2), "1-baguette-abime", "Bâton du pyromancien", "!Dégâts");
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Coup(2.5f, 15, 3.6f)));
		voir(ctx, menu(9), "2-armure", "Plastron de braise +5", "(Épique)", "(Plastron)", "ok Niveau 22 requis", "Pièce niveau 12 4/10", "Armure = 9,3", "Robustesse = 4,1", "Résistance magique = 7\u00A0%", "Vie = +1", "Usure = −22\u00A0%", "* Feu et lave : dégâts −15 %", "# Dépouille du Diable | 2 sur 4", "[x] 2 : Dégâts +4 %", "[ ] 4 : Dégâts +4 %, vie +4 + Temple -20 % + Le feu ne te touche plus", "- Cristal de rempart | −4 % reçus des créatures", "- Protection II | dégâts reçus −8", "- Solidité II", "Solidité 510 sur 680", "Revente 150 pièces", "Se répare avec une écaille du Diable", "Le cœur du feu, dompté, ou presque", "sur toi : Tunique d'Azurine");
		voir(ctx, menu(1), "3-epee", "Lame du Diable +5", "Dégâts = 11,3 (+", "Coups par seconde = 1,6 (=)", "Critique = 6\u00A0% (−3\u00A0%)", "Vol de vie = 1\u00A0% (−1\u00A0%)", "* Enflamme ce qu'elle touche", "* +25 % contre les créatures du Temple", "- Châsse vide", "- Tranchant I | dégâts +1", "Solidité 1 980 sur 2 200", "----\nLame d'Azurine +7", "- Cristal de rage | +4 % contre les créatures", "Lame · Parure d'Azurine");
		vrai(ctx.computeOnClient(mc -> Bulles.nombre()) == 2, "l'épée n'est pas comparée à celle en main");
		voir(ctx, menu(3), "4-plat", "Tourte Dorée d'Elina", "(Plat)", "(Cuisson parfaite)", "Te nourrit = 6", "Cœurs en plus = 6", "Pendant = 4 min", "Régénération II = 10 s", "Remplace ton autre plat parfait en cours");
		voir(ctx, menu(12), "5-materiau", "Cœur de braise", "(Légendaire)", "(Butin)", "Il bat encore, chaud comme une forge", "* Ingrédient de cuisine (Chaudron)", "Revente 80 pièces (240 pour les 3)");
		if (fiches) for (String s : new String[] { "-> Plastron du Veilleur", "# Où le trouver | dès le niveau 8", "@ Blaze | rarement" }) vrai(dit(ctx).contains(s), "matériau : " + s + " dans " + dit(ctx));
		voir(ctx, menu(4), "6-bloc", "Bûche de chêne", "!(");
		voir(ctx, menu(10), "7-trop-haut", "! Niveau 30 requis | tu es niveau 26", "(Casque (lourd))", "Résistance magique = 3\u00A0%", "Recul = −10\u00A0%", "Usure = normale", "# Harnois du Veilleur | 0 sur 4", "!* Harnois");
		voir(ctx, menu(13), "8-pas-reconnu", "Pierre d'affinage", "Pour renforcer une pièce d'équipement.", "Forge des renforts : /renfort, ou l'Armurier", "!(");

		// ---- le reste du sac
		voir(ctx, menu(0), "en-main", "Lame d'Azurine +7", "!(=)", "Solidité ~46");
		vrai(ctx.computeOnClient(mc -> Bulles.nombre()) == 1, "la lame en main est comparée à elle-même");
		voir(ctx, 6, "sur-toi", "Tunique d'Azurine", "Résistance magique = 9\u00A0%", "!(=)");
		voir(ctx, menu(11), "pioche", "Efficacité de minage +2", "Pioche · Parure de Rosélune");
		voir(ctx, menu(6), "brisee", "! Brisé, à réparer", "Solidité 1 sur 250");
		voir(ctx, menu(7), "case", "Case scellée", "niveau 27", "Les chaînes tremblent déjà.");
		voir(ctx, menu(8), "canne", "Elle ricane quand ça mord.");
		voir(ctx, menu(14), "croc", "(Peu commun)"); voir(ctx, menu(15), "eclat", "Sert à forger l'ensemble Bleu"); voir(ctx, menu(16), "mana", "Rend 50 mana", "Attendre 10 s"); voir(ctx, menu(17), "lit", "Clic droit pour poser, clic gauche pour casser");
		voir(ctx, menu(18), "douteux", "Pas assez cuit... ça sent bizarre", "Nausée I = 12 s", "Faim II = 30 s", "Te nourrit = 1,5"); voir(ctx, menu(19), "prise", "Non expertisée", "Le Chat Noir Pêcheur saura te dire"); voir(ctx, menu(20), "insecte", "Morpho menelaus", "Valeur : 45 ◎");
		voir(ctx, menu(21), "shulker", "Diamant × 12", "Pain × 7"); voir(ctx, menu(22), "sac-a-objets", "(dessin du jeu)"); voir(ctx, menu(23), "livre", "Meow"); voir(ctx, menu(24), "potion", "Rapidité II (01:30)", "+40"); voir(ctx, menu(25), "livre-enchante", "- Butin II | plus de butin", "- Malédiction"); voir(ctx, menu(26), "epee-du-jeu", "Dégâts = 7", "Coups par seconde = 1,6", "!Quand", "Solidité 1 561 sur 1 561"); voir(ctx, menu(27), "carte");
		voir(ctx, menu(28), "nom-piege", "Meow le très grand", "龍の剣", "!§", "!\u202E", "Dégâts = 6");
		voir(ctx, menu(30), "bavarde", "+5", "* Renfort +5 : dégâts +10 %", "Forgée par Meow", "! Brisé, à réparer");
		viser(ctx, menu(31)); vrai(dit(ctx).isEmpty(), "un nom vide fait une bulle : " + dit(ctx));
		ordre(monde, "item replace entity @a container.31 with stick[tooltip_display={hide_tooltip:1b}]"); ctx.waitTicks(4);
		viser(ctx, menu(31)); vrai(dit(ctx).isEmpty(), "un objet sans bulle en a une");
		ordre(monde, "item replace entity @a container.31 with diamond_sword[tooltip_display={hidden_components:[\"minecraft:attribute_modifiers\"]}]"); ctx.waitTicks(4);
		voir(ctx, menu(31), "attributs-caches", "!Dégâts");
		ordre(monde, "item replace entity @a container.31 with bread 12"); ctx.waitTicks(4);
		voir(ctx, menu(31), "pain", "Pain", "Te nourrit = 2,5", "!(Plat)");

		// ---- trop haute : la molette
		voir(ctx, menu(29), "longue-1", "Ligne inconnue numéro 40");
		vrai(ctx.computeOnClient(mc -> Bulles.defilement()[1]) > 0, "la longue bulle ne défile pas");
		for (int i = 0; i < 20 && ctx.computeOnClient(mc -> Bulles.defilement()[0]) <= 0; i++) { ctx.getInput().scroll(-4); ctx.waitTicks(2); }      // la bulle refuse la molette si sa dernière image a plus d'un quart de seconde : sur une machine d'essai lente, on recommence
		vrai(ctx.computeOnClient(mc -> Bulles.defilement()[0]) > 0, "la molette ne fait rien");
		ctx.takeScreenshot("bulle-longue-2");
		ctx.getInput().scroll(-200); ctx.waitTicks(2); ctx.takeScreenshot("bulle-longue-3");

		// ---- gardée d'une image à l'autre
		viser(ctx, menu(9));
		int avant = ctx.computeOnClient(mc -> Bulles.faites());
		ctx.waitTicks(20);
		vrai(ctx.computeOnClient(mc -> Bulles.faites()) == avant, "la bulle est refaite à chaque image");
		// on enlève ses bottes : « 1 sur 4 », et le bonus n'est plus actif
		serveur(ctx, monde, p -> p.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY)); ctx.waitTicks(3);
		vrai(dit(ctx).contains("| 1 sur 4") && dit(ctx).contains("[ ] 2 :"), "la panoplie ne suit pas ce qu'on porte :\n" + dit(ctx));
		serveur(ctx, monde, p -> p.setItemSlot(EquipmentSlot.FEET, objet(p, "bottes_diable")));

		// ---- F3+H, sans le petit fichier, sans niveau connu
		ctx.runOnClient(mc -> mc.options.advancedItemTooltips = true); ctx.waitTicks(3);
		voir(ctx, menu(9), "avancee", "minecraft:netherite_chestplate", "Armure = 9,3");
		ctx.runOnClient(mc -> { mc.options.advancedItemTooltips = false; try { BullesDonnees.essai(null); } catch (IOException e) { throw new UncheckedIOException(e); } }); ctx.waitTicks(3);
		voir(ctx, menu(9), "sans-fichier", "| 2 sur 4", "Solidité ~75", "!Châsse", "!Revente", "Résistance magique = 4\u00A0%");
		ctx.runOnClient(mc -> { try { BullesDonnees.essai(fichier("bulles.json")); } catch (IOException e) { throw new UncheckedIOException(e); } });
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Niveau(-1)));
		voir(ctx, menu(10), "sans-niveau", "? Niveau 30 requis", "!tu es");
		serveur(ctx, monde, p -> ServerPlayNetworking.send(p, new Serveur.Niveau(26)));

		// ---- les autres tailles d'écran
		for (int[] t : new int[][] { { 1366, 768, 3 }, { 1280, 720, 2 }, { 854, 480, 2 }, { 854, 480, 1 }, { 2560, 1440, 5 } }) {
			ecran(ctx, t[0], t[1], t[2]);
			ctx.waitTicks(6);
			String s = "t-" + t[0] + "-" + t[2] + "-";
			voir(ctx, menu(9), s + "armure"); voir(ctx, menu(1), s + "epee"); voir(ctx, menu(2), s + "baguette"); voir(ctx, menu(12), s + "materiau"); voir(ctx, menu(3), s + "plat"); voir(ctx, menu(29), s + "longue"); voir(ctx, menu(4), s + "bloc"); voir(ctx, menu(17), s + "bord");
		}
		ecran(ctx, 1920, 1080, 4);
		ctx.waitTicks(6);

		// ---- le réglage : éteint, la bulle du jeu
		ctx.runOnClient(mc -> Interface.optionEssai("bas", 0, false)); ctx.waitTicks(2);
		int n = ctx.computeOnClient(mc -> Bulles.faites());
		viser(ctx, menu(1)); ctx.takeScreenshot("bulle-eteinte");
		vrai(ctx.computeOnClient(mc -> Bulles.faites()) == n, "éteintes, elles se dessinent encore");
		ctx.runOnClient(mc -> Interface.optionEssai("bas", 0, true));

		// ---- autres langues, autres touches
		langue(ctx, "en_us");
		voir(ctx, menu(1), "anglais", "(Epic)", "(Sword)", "Damage = 11.3");
		langue(ctx, "zh_cn"); voir(ctx, menu(26), "chinois", "钻石剑");
		langue(ctx, "fr_fr");
		ctx.runOnClient(mc -> { mc.options.keyUse.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_R)); mc.options.keySwapOffhand.setKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN); });
		viser(ctx, menu(4));
		voir(ctx, menu(2), "autres-touches", "[R] : Lancer le sort actif");
		ctx.runOnClient(mc -> { mc.options.keyUse.setKey(mc.options.keyUse.getDefaultKey()); mc.options.keySwapOffhand.setKey(mc.options.keySwapOffhand.getDefaultKey()); });

		// ---- créatif
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		ordre(monde, "gamemode creative @a"); ctx.waitTicks(4);
		ctx.getInput().pressKey(GLFW.GLFW_KEY_E); ctx.waitTicks(8);
		voir(ctx, 2, "creatif");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		ordre(monde, "gamemode survival @a");

		// ---- une fenêtre du serveur : ses boutons gardent leurs lignes ; un vrai coffre : les vraies bulles
		coffre(ctx, monde, Component.literal("Boutique"));
		voir(ctx, 0, "bouton", "Lame du Diable", "⚔ Niveau requis : 22", "✦ Niveau 12", "◇ Dégâts +33 %", "Clic gauche : l'acheter", "!Revente", "!#", "!ok");
		voir(ctx, 1, "bouton-invisible", "Fermer", "Clic : partir");
		voir(ctx, 27 + 9 + 18, "bouton-mon-sac");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
		coffre(ctx, monde, Component.translatable("container.chest"));
		voir(ctx, 0, "coffre", "ok Niveau 22 requis", "Clic gauche : l'acheter");
		// la molette dans un vrai coffre, bulle trop haute ; un objet tenu à la souris : le jeu fait comme d'habitude
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(4);

		// ---- pas dans une case : tchat, nos menus (même porte d'entrée que l'échange)
		ctx.setScreen(() -> new Vitrine());
		ctx.getInput().setCursorPos(1900, 1060); ctx.waitTicks(4);
		ctx.takeScreenshot("bulle-hors-case");
		vrai(dit(ctx).startsWith("Plastron de braise"), "pas de bulle hors d'une case : " + dit(ctx));
		int[] z = ctx.computeOnClient(mc -> Bulles.place());
		vrai(z[2] <= 1920 && z[3] <= 1080, "hors case, elle sort de l'écran");
		// ---- le réglage, là où le joueur le trouve
		ctx.setScreen(() -> new fr.elyndra.client.EcranInterface()); ctx.waitTicks(4);
		for (String n1 : new String[] { "tous", "module.bas", "option.0" }) {
			double[] m = ctx.computeOnClient(mc -> ((fr.elyndra.client.EcranInterface) mc.gui.screen()).zone(n1));
			vrai(m != null, "pas de « " + n1 + " » dans Mon interface");
			if (m == null) break;
			ctx.getInput().setCursorPos(m[0], m[1]); ctx.waitTicks(2);
			if (n1.equals("option.0")) ctx.takeScreenshot("bulle-reglage");
			ctx.getInput().pressMouse(0); ctx.waitTicks(3);
		}
		vrai(ctx.computeOnClient(mc -> Interface.etat("bas")).endsWith("[false]"), "le réglage ne s'éteint pas : " + ctx.computeOnClient(mc -> Interface.etat("bas")));
		ctx.runOnClient(mc -> Interface.remettre());
		ctx.setScreen(() -> null);
		mesure(ctx, monde);
		if (!soucis.isEmpty()) throw new AssertionError(soucis.size() + " écarts :\n" + String.join("\n\n", soucis));
	}

	private static void langue(ClientGameTestContext ctx, String l) {
		ctx.runOnClient(mc -> { mc.options.languageCode = l; mc.getLanguageManager().setSelected(l); mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager()); });
		ctx.waitTicks(4);
	}
	private static void coffre(ClientGameTestContext ctx, TestSingleplayerContext monde, Component titre) {
		serveur(ctx, monde, p -> {
			SimpleContainer c = new SimpleContainer(27);
			ItemStack a = objet(p, "epee_diable"), b = new ItemStack(net.minecraft.world.item.Items.PAPER);
			List<Component> l = new ArrayList<>(a.get(DataComponents.LORE).lines()); l.add(Component.literal("")); l.add(Component.literal("Clic gauche : l'acheter").withColor(0xFFFF55)); a.set(DataComponents.LORE, new ItemLore(l));
			b.set(DataComponents.CUSTOM_NAME, Component.literal("Fermer")); b.set(DataComponents.LORE, new ItemLore(List.of(Component.literal("Clic : partir")))); b.set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse("elyndra:invisible"));
			c.setItem(0, a); c.setItem(1, b);
			p.openMenu(new SimpleMenuProvider((id, inv, q) -> ChestMenu.threeRows(id, inv, c), titre));
		});
		ctx.waitTicks(6);
	}
	/** Combien coûte une bulle : la préparer, puis la redessiner. */
	private static void mesure(ClientGameTestContext ctx, TestSingleplayerContext monde) {
		ctx.setScreen(() -> new InventoryScreen(net.minecraft.client.Minecraft.getInstance().player)); ctx.waitTicks(4);
		long t = 0;
		for (int i = 0; i < 10; i++) { viser(ctx, menu(i % 2 == 0 ? 9 : 1)); t = ctx.computeOnClient(mc -> Bulles.duree()); ElyndraClient.LOG.info("[Essai bulles] préparée en {} µs", t / 1000); }
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE); ctx.waitTicks(3);
	}

	/** Un écran quelconque qui montre la bulle d'un objet, comme nos menus. */
	private static final class Vitrine extends net.minecraft.client.gui.screens.Screen {
		Vitrine() { super(Component.literal("Vitrine")); }
		@Override public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int x, int y, float d) { super.extractRenderState(g, x, y, d); g.setTooltipForNextFrame(font, minecraft.player.getInventory().getItem(9), x, y); }
	}
}
