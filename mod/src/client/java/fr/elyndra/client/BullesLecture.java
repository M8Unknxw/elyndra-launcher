package fr.elyndra.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.jspecify.annotations.Nullable;

/**
 * Ce qu'on a compris d'un objet, pour sa bulle ({@link Bulles}). On part de TOUTES ses lignes, celles que le jeu montrerait ; on n'en retire que celles qu'on saura redessiner.
 * Une ligne inconnue reste donc telle quelle (notes, ou suite pour celles du jeu), et rien n'est montré que l'objet ne dise pas lui-même ou que {@link BullesDonnees} n'apprenne.
 * bouton : un objet d'une fenêtre du serveur. Ses lignes disent quoi faire : elles restent mot pour mot, aucune n'est lue.
 */
final class BullesLecture {
	record Palier(int n, String texte, List<String> plus) {}
	record Glyphe(Component nom, String cle, int niveau) {}
	/** Un glyphe de sort, posé par Séverin sur la baguette. */
	record Sort(String id, String nom, String effet) {}
	/** Un effet, et combien de temps (vide : tout de suite). */
	record Effet(String nom, String duree) {}
	/** Une ligne pas encore comprise. description : écrite sur l'objet (sinon, ajoutée par le jeu). */
	private record Ligne(Component c, String s, boolean description) {}

	final ItemStack objet;
	Component nom = Component.empty();
	final boolean bouton;
	String id = "", sorte = "", genre = "", poids = "";
	BullesDonnees.@Nullable Objet fiche;
	CraftsDonnees.@Nullable Fiche craft;
	int rarete = -1, requis = -1, niveau = -1, jauge = -1, renfort, voie = -1, revente, coeurs, nourrit;
	boolean maximum, liee, parfait, remplace, brise, chasse, arme;
	String cristal = "", cristalNom = "", cristalTexte = "", panoplie = "", reparation = "";
	int portees, pieces, libres;                                              // libres : emplacements de glyphe ouverts et vides (baguette)
	final List<Sort> sorts = new ArrayList<>();
	BullesDonnees.@Nullable Plat plat;
	final List<Palier> paliers = new ArrayList<>();
	final List<Glyphe> glyphes = new ArrayList<>();
	final List<Effet> effets = new ArrayList<>();
	final List<Component> notes = new ArrayList<>(), traits = new ArrayList<>(), suite = new ArrayList<>();
	/** Les touches de la baguette, dans l'ordre de ses lignes : 0 lancer, 1 tenir, 2 attaquer, 3 changer, 4 grimoire. */
	final List<Integer> touches = new ArrayList<>();
	/** Les nombres, dans l'ordre où ils s'affichent. */
	final Map<String, Double> stats = new LinkedHashMap<>();

	private static final String N = "([\\d.,]+)", PC = "[ \u00A0\u202F]?%";
	private static Pattern m(String s) { return Pattern.compile(s); }
	private static final Pattern
		REQUIS = m("⚔ (?:Niveau requis|Required level) ?: (\\d{1,4})"), NIVEAU = m("✦ (?:Niveau|Level) (\\d{1,4})( \\(max\\))?\\s*([▰▱]*)"), RENFORT = m("✧ (?:Renfort|Reinforced) \\+(\\d{1,3})(.*)"),
		CRISTAL = m("◆ (.+?) ?: (.+)"), SORT = m("✵ (.+?) ?: (.+)"), PANOPLIE = m("❖ (?:Panoplie|Set) ?: (.+) \\((\\d+)/(\\d+)\\)"), PALIER = m("⬥ (\\d+) (?:pièces|pieces) ?: (.+)"), TOUTES = m("✦ (?:Les|All) (\\d+) (?:pièces|pieces) ?: (.+)"),
		REVENTE = m("(?:Revente|Sells for) ?: ([\\d \u00A0\u202F]+) ◎ \\((?:marchand d'Elyndra|marchand des composants|Elyndra merchant|components merchant)\\)"), RARETE = m("(?:Rareté : |Rarity: )?(Commun|Common|Peu commun|Uncommon|Rare|Épique|Epic|Légendaire|Legendary|Mythique|Mythic)(?:\\s+✦ (?:animé|animated))?"),
		REPARER = m("(?:(.+?) · )?((?:[Ss]e répare avec|[Rr]epaired with) .+)"), MAGIE = m("(?:✦ )?(?:Résistance magique|Magic resistance) \\+" + N + PC + "( par pièce| per piece)?"),
		CRITIQUE = m("(?:Critique|Critical) " + N + PC), VOL = m("(?:Vol de vie|Life steal) " + N + PC), DISTANCE = m("(?:Dégâts à distance|Ranged damage) \\+" + N + PC), DEGATS = m("(?:Dégâts|Damage) \\+" + N + PC),
		ARMURE = m("(?:Armure|Armou?r) \\+" + N + PC + ", (?:robustesse|toughness) \\+" + N), VIE = m("(?:PV max|Max HP) \\+" + N + ", (?:résistance magique|magic resistance) \\+" + N + PC),
		MINAGE = m("(?:Vitesse de minage|Mining speed) \\+" + N + PC), RECOLTE = m("(?:Double récolte|Double harvest) " + N + PC), USURE = m("(?:Usure|Wear) -" + N + PC),
		EFFET = m("(.+?) \\((\\d+ min(?: \\d+ s)?|\\d+ s)\\)"), COEURS = m("\\+(\\d{1,2}) (?:cœurs bonus|bonus hearts)"), POIDS = m("✦ (.+?) \\((léger|moyen|lourd|light|medium|heavy)\\)");
	private static final String[][] TOUCHES = { { ": lancer le sort actif", ": cast the active spell" }, { ": le sort grossit, puis relâche", ": the spell grows, then let go" }, { ": attaque de base (sans mana)", ": basic attack (no mana)" }, { ": changer de sort", ": change spell" }, { ": ouvrir le grimoire", ": open the spellbook" } };
	private static final List<String> CLASSES = List.of("", "fire", "necro", "healing", "nature");
	private static final String[] VOIES = { "", "Voie du Feu|Path of Fire", "Voie des Ombres|Path of Shadows", "Voie de la Lumière|Path of Light", "Voie de la Sève|Path of the Sap" };

	/** Les genres d'objets dont la bulle dit à quoi ils servent et où les trouver. */
	static final List<String> USAGES = List.of("butins", "mine", "nature");
	private final List<Ligne> reste = new ArrayList<>();

	/** lignes : ce que le jeu montrerait, le nom en premier. */
	BullesLecture(ItemStack s, List<Component> lignes, boolean bouton) {
		objet = s;
		this.bouton = bouton;
		if (lignes.isEmpty()) return;
		nom = lignes.get(0);
		List<String> d = new ArrayList<>();
		ItemLore lore = s.get(DataComponents.LORE);
		if (lore != null) for (Component c : lore.styledLines()) d.add(c.getString());
		for (Component c : lignes.subList(1, lignes.size())) { String t = c.getString(); reste.add(new Ligne(c, t, d.remove(t))); }
		if (bouton) { garder(); return; }
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		CompoundTag tout = cd == null ? new CompoundTag() : cd.copyTag(), p = tout.getCompoundOrEmpty("PublicBukkitValues");
		identifier(s, tout, p);
		sorte(s);
		boolean a = attributs(s);
		enchantements(s.get(DataComponents.ENCHANTMENTS));
		enchantements(s.get(DataComponents.STORED_ENCHANTMENTS));
		description(p, a);
		FoodProperties mange = s.get(DataComponents.FOOD);                      // un plat, un pain, une pomme : tout ce qui se mange
		if (mange != null) nourrit = Math.max(0, mange.nutrition());
		String type = p.getStringOr("elyndra:eq_type", "");
		chasse = cristalNom.isEmpty() && BullesDonnees.chasse() && (type.equals("arme") || type.equals("trident") || type.equals("arc") || type.equals("armure"));
		if (fiche != null && rarete < 0) rarete = fiche.rarete();
		if (fiche != null && revente == 0) revente = fiche.revente();
		if (genre.isEmpty() && fiche != null) genre = fiche.genre();
		garder();
	}
	private void garder() {
		for (Ligne l : reste) (l.description ? notes : suite).add(l.c);
		reste.clear();
		for (List<Component> l : List.of(notes, suite)) { while (!l.isEmpty() && l.getFirst().getString().isBlank()) l.removeFirst(); while (!l.isEmpty() && l.getLast().getString().isBlank()) l.removeLast(); }
	}
	/** Rien d'autre à dire que son nom. */
	boolean simple() {
		return notes.isEmpty() && suite.isEmpty() && traits.isEmpty() && stats.isEmpty() && glyphes.isEmpty() && effets.isEmpty() && touches.isEmpty() && paliers.isEmpty() && (craft == null || !USAGES.contains(craft.genre()) || craft.sert().isEmpty() && craft.ou().isEmpty()) && requis < 0 && niveau < 0 && renfort == 0 && !brise && !liee && !parfait && rarete < 0 && revente == 0 && nourrit == 0;
	}

	// ------------------------------------------------------------------ qui est-ce

	/** Son identifiant d'Elyndra, vide si c'est un objet du jeu de base ou un inconnu. */
	static String identifiant(ItemStack s) {
		CustomData cd = s.get(DataComponents.CUSTOM_DATA);
		CompoundTag t = cd == null ? new CompoundTag() : cd.copyTag();
		return identifiant(s, t, t.getCompoundOrEmpty("PublicBukkitValues"));
	}
	private static String identifiant(ItemStack s, CompoundTag t, CompoundTag p) {
		String i = p.getStringOr("itemsadder:id", "");
		if (i.isEmpty()) i = t.getCompoundOrEmpty("itemsadder").getStringOr("id", "");
		if (!i.isEmpty()) return i.substring(i.indexOf(':') + 1);
		i = p.getStringOr("elyndrapeche:espece", "");
		if (!i.isEmpty()) return "p-" + i;
		i = p.getStringOr("elyndrainsectes:insecte", "");
		if (!i.isEmpty()) return "i-" + i;
		Identifier m = s.get(DataComponents.ITEM_MODEL);
		if (m == null || m.getNamespace().equals("minecraft") || m.equals(BuiltInRegistries.ITEM.getKey(s.getItem()))) return "";
		return m.getPath().substring(m.getPath().lastIndexOf('/') + 1);
	}
	private void identifier(ItemStack s, CompoundTag t, CompoundTag p) {
		id = identifiant(s, t, p);
		fiche = id.isEmpty() ? null : BullesDonnees.objet(id);
		String c = CraftsDonnees.reconnaitre(s);
		Map<String, CraftsDonnees.Fiche> f = CraftsDonnees.fiches();
		if (c != null && f != null && !c.startsWith("mc-")) {
			craft = f.get(c);
			if (fiche == null) { fiche = BullesDonnees.objet(c); if (fiche != null) id = c; }
			if (craft != null) { genre = craft.genre(); rarete = List.of("Commun", "Peu commun", "Rare", "Épique", "Légendaire", "Mythique").indexOf(craft.rarete()); }
		}
	}

	private void sorte(ItemStack s) {
		sorte = s.is(ItemTags.SWORDS) ? "epee" : s.is(ItemTags.AXES) ? "hache" : s.is(ItemTags.PICKAXES) ? "pioche" : s.is(ItemTags.SHOVELS) ? "pelle" : s.is(ItemTags.HOES) ? "houe" : s.is(ItemTags.SPEARS) ? "lance"
			: s.is(ItemTags.HEAD_ARMOR) ? "casque" : s.is(ItemTags.CHEST_ARMOR) ? "plastron" : s.is(ItemTags.LEG_ARMOR) ? "jambieres" : s.is(ItemTags.FOOT_ARMOR) ? "bottes"
			: s.is(Items.BOW) ? "arc" : s.is(Items.CROSSBOW) ? "arbalete" : s.is(Items.TRIDENT) ? "trident" : s.is(Items.MACE) ? "masse" : s.is(Items.SHIELD) ? "bouclier" : "";
		arme = List.of("epee", "hache", "lance", "trident", "masse").contains(sorte);
	}

	// ------------------------------------------------------------------ ce que le jeu écrit lui-même

	/** Ses attributs, si on sait tous les dire et si l'objet ne les cache pas. Leurs lignes ne sont alors plus à montrer. */
	private boolean attributs(ItemStack s) {
		ItemAttributeModifiers a = s.get(DataComponents.ATTRIBUTE_MODIFIERS);
		Minecraft mc = Minecraft.getInstance();
		if (a == null || a.modifiers().isEmpty() || mc.player == null) return false;
		ItemStack sans = s.copy();
		sans.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		Item.TooltipContext ctx = Item.TooltipContext.of(mc.level);
		List<String> l = new ArrayList<>();
		for (Component c : s.getTooltipLines(ctx, mc.player, TooltipFlag.NORMAL)) l.add(c.getString());
		for (Component c : sans.getTooltipLines(ctx, mc.player, TooltipFlag.NORMAL)) l.remove(c.getString());
		if (l.stream().allMatch(String::isBlank)) return false;                // cachés : on n'en parle pas non plus
		double degats = 0, cadence = 0, armure = 0, robustesse = 0, recul = 0, vie = 0, efficacite = 0, minage = 0, vitesse = 0;
		boolean aDegats = false, aCadence = false;
		Object place = null;
		for (ItemAttributeModifiers.Entry e : a.modifiers()) {
			if (e.display().type() == ItemAttributeModifiers.Display.Type.HIDDEN) continue;
			if (e.display().type() == ItemAttributeModifiers.Display.Type.OVERRIDE || place != null && place != e.slot()) return false;
			place = e.slot();
			var x = e.attribute();
			double v = e.modifier().amount();
			AttributeModifier.Operation o = e.modifier().operation();
			if (o == AttributeModifier.Operation.ADD_VALUE) {
				if (x.is(Attributes.ATTACK_DAMAGE)) { degats += v; aDegats = true; }
				else if (x.is(Attributes.ATTACK_SPEED)) { cadence += v; aCadence = true; }
				else if (x.is(Attributes.ARMOR)) armure += v;
				else if (x.is(Attributes.ARMOR_TOUGHNESS)) robustesse += v;
				else if (x.is(Attributes.KNOCKBACK_RESISTANCE)) recul += v;
				else if (x.is(Attributes.MAX_HEALTH)) vie += v;
				else if (x.is(Attributes.MINING_EFFICIENCY)) efficacite += v;
				else if (v != 0) return false;
			} else if (o == AttributeModifier.Operation.ADD_MULTIPLIED_BASE && x.is(Attributes.BLOCK_BREAK_SPEED)) minage += v;
			else if (o == AttributeModifier.Operation.ADD_MULTIPLIED_BASE && x.is(Attributes.MOVEMENT_SPEED)) vitesse += v;
			else return false;
		}
		if (aDegats) stats.put("degats", mc.player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE) + degats);
		if (aCadence) stats.put("cadence", mc.player.getAttributeBaseValue(Attributes.ATTACK_SPEED) + cadence);
		mettre("armure", armure); mettre("robustesse", robustesse); mettre("vie", vie); mettre("recul", recul * 100); mettre("efficacite", efficacite); mettre("minage", minage * 100); mettre("vitesse", vitesse * 100);
		for (int i = l.size() - 1; i >= 0; i--) for (int j = reste.size() - 1; j >= 0; j--) if (!reste.get(j).description && reste.get(j).s.equals(l.get(i))) { reste.remove(j); break; }
		return true;
	}
	private void mettre(String k, double v) { if (v != 0) stats.put(k, v); }

	private void enchantements(@Nullable ItemEnchantments l) {
		if (l == null) return;
		// dans l'ordre où le jeu les écrit
		for (int i = 0; i < reste.size(); i++) {
			Ligne x = reste.get(i);
			if (x.description) continue;
			for (Holder<Enchantment> h : l.keySet()) if (Enchantment.getFullname(h, l.getLevel(h)).getString().equals(x.s)) {
				String cle = h.is(Enchantments.SHARPNESS) ? "tranchant" : h.is(Enchantments.PROTECTION) ? "protection" : h.is(Enchantments.UNBREAKING) ? "solidite" : h.is(Enchantments.EFFICIENCY) ? "efficacite" : h.is(Enchantments.FORTUNE) ? "fortune" : h.is(Enchantments.LOOTING) ? "butin" : "";
				glyphes.add(new Glyphe(x.c, cle, l.getLevel(h)));
				reste.remove(i--);
				break;
			}
		}
	}

	// ------------------------------------------------------------------ ce que le serveur écrit

	private static double n(String s) { return Double.parseDouble(s.replace(',', '.')); }

	private void description(CompoundTag p, boolean attributs) {
		String proprio = p.getStringOr("elyndracore:wand_owner", ""), classe = p.getStringOr("elyndracore:wand_class", ""), recette = p.getStringOr("elyndra:plat", "");
		cristal = p.getStringOr("elyndra:cristal", "");
		if (!cristal.matches("[a-z_]{1,30}")) cristal = "";
		List<String> poses = new ArrayList<>();
		String gl = proprio.isEmpty() ? "" : p.getStringOr("elyndra:glyphes", "");
		if (gl.matches("[a-z_,-]{1,80}")) for (String q : gl.split(",")) if (q.equals("-")) libres++; else if (!q.isEmpty()) poses.add(q);
		boolean baguette = !proprio.isEmpty(), plats = !recette.isEmpty();
		if (plats) { plat = recette.startsWith("elite:") ? BullesDonnees.plat(recette.substring(6)) : null; genre = "plat"; }
		if (baguette) { voie = Math.max(0, CLASSES.indexOf(classe)); sorte = "baguette"; }
		double magie = -1;
		int poidsA = -1, toutesA = -1, toutesN = 0;
		String reparer = "";
		List<Component> avant = new ArrayList<>();
		List<String> toutes = new ArrayList<>();
		BullesDonnees.Panoplie pan = BullesDonnees.panoplie(id);
		for (int i = 0; i < reste.size(); i++) {
			Ligne l = reste.get(i);
			if (!l.description) continue;
			String s = l.s.strip();
			Matcher x;
			boolean pris = true;
			if ((x = REQUIS.matcher(s)).matches()) requis = Integer.parseInt(x.group(1));
			else if ((x = NIVEAU.matcher(s)).matches()) { niveau = Integer.parseInt(x.group(1)); maximum = x.group(2) != null; jauge = x.group(3).length() == 10 ? (int) x.group(3).chars().filter(c -> c == '▰').count() : -1; }
			else if ((x = RENFORT.matcher(s)).matches()) { renfort = Integer.parseInt(x.group(1)); String plus = x.group(2).strip(); if (!plus.isEmpty()) avant.add(l.c); }      // si un jour la ligne en dit plus, elle reste entière
			else if (!cristal.isEmpty() && cristalNom.isEmpty() && (x = CRISTAL.matcher(s)).matches()) { cristalNom = x.group(1); cristalTexte = x.group(2).replace(" de dégâts contre", " contre").replace(" de dégâts reçus", " reçus").replaceFirst("^-", "−"); }
			else if (sorts.size() < poses.size() && (x = SORT.matcher(s)).matches()) sorts.add(new Sort(poses.get(sorts.size()), x.group(1), x.group(2).replace(" -", " −")));
			else if ((x = PANOPLIE.matcher(s)).matches()) { panoplie = x.group(1); portees = Integer.parseInt(x.group(2)); pieces = Integer.parseInt(x.group(3)); }
			else if ((x = PALIER.matcher(s)).matches()) paliers.add(new Palier(Integer.parseInt(x.group(1)), virgules(x.group(2)), new ArrayList<>()));
			else if ((x = TOUTES.matcher(s)).matches() && toutesA < 0) {
				toutesA = i; toutesN = Integer.parseInt(x.group(1)); toutes.add(x.group(2));
				// ce qui suit, décalé, parle encore de la panoplie complète
				while (i + 1 < reste.size() && reste.get(i + 1).description && reste.get(i + 1).s.startsWith("  ") && !reste.get(i + 1).s.strip().matches("[◇⬥✦◆✧❖⚔✖].*")) { toutes.add(reste.get(i + 1).s.strip()); reste.remove(i + 1); }
				pris = false;
			}
			else if ((x = REVENTE.matcher(s)).matches()) revente = Integer.parseInt(x.group(1).replaceAll("\\D", ""));
			else if ((x = RARETE.matcher(s)).matches()) rarete = switch (x.group(1)) { case "Commun", "Common" -> 0; case "Peu commun", "Uncommon" -> 1; case "Rare" -> 2; case "Épique", "Epic" -> 3; case "Légendaire", "Legendary" -> 4; default -> 5; };
			else if (reparer.isEmpty() && (x = REPARER.matcher(s)).matches()) { reparer = x.group(2); reparation = s; }
			else if ((x = POIDS.matcher(s)).matches() && poidsA < 0) { poidsA = i; poids = x.group(2); pris = false; }
			else if (s.equals("✖ Brisé, à réparer") || s.equals("✖ Broken, needs repair")) brise = true;
			else if (baguette && (s.equals("Une baguette liée à ton âme.") || s.equals("A wand bound to your soul."))) { liee = Minecraft.getInstance().player != null && proprio.equals(Minecraft.getInstance().player.getUUID().toString()); pris = liee; }
			else if (baguette && voie > 0 && List.of(VOIES[voie].split("\\|")).contains(s)) {}
			else if (baguette && touche(s) >= 0) touches.add(touche(s));
			else if (plats && (s.equals("★ Cuisson parfaite") || s.equals("★ Perfectly cooked") || s.equals("★ Cooked to perfection"))) parfait = true;
			else if (plats && (s.equals("Remplace le plat d'élite déjà actif") || s.equals("Replaces the elite dish already active"))) remplace = true;
			else if (plats && (x = COEURS.matcher(s)).matches()) coeurs = plat != null ? plat.coeurs() : Integer.parseInt(x.group(1));
			else if (plats && (x = EFFET.matcher(s)).matches()) effets.add(new Effet(x.group(1), x.group(2)));
			else if ((x = MAGIE.matcher(s)).matches()) {
				double v = n(x.group(1));
				if (pan != null && Math.abs(pan.resistance() - v) > .05) pris = false;      // la ligne et les données ne sont pas d'accord : la ligne reste, et on n'additionne rien
				else magie = Math.max(magie, 0) + v;
			}
			else if (s.startsWith("◇ ")) pris = bonus(s.substring(2).strip(), attributs);
			else if (s.startsWith("✦ ") && !s.equals("✦ ELYNDRA ✦")) { traits.add(l.c); }
			else pris = false;
			if (pris) reste.remove(i--);
		}
		traits.addAll(0, avant);
		// le nom de la panoplie est déjà dans son titre : on ne l'écrit pas deux ou trois fois
		if (poidsA >= 0 && poidsA < reste.size() && !panoplie.isEmpty()) {
			Matcher x = POIDS.matcher(reste.get(poidsA).s.strip());
			if (x.matches() && x.group(1).equals(panoplie)) { reste.remove(poidsA); if (toutesA > poidsA) toutesA--; } else poids = "";
		} else poids = "";
		for (int i = 0; i < reste.size(); i++) if (poids.isEmpty() && reste.get(i).description && POIDS.matcher(reste.get(i).s.strip()).matches()) { traits.add(reste.remove(i--).c); if (toutesA > i) toutesA--; }
		if (toutesA >= 0) {
			int k = toutesN;
			Palier haut = paliers.stream().filter(q -> q.n == k).findFirst().orElse(null);
			for (int i = 0; i < reste.size(); i++) if (reste.get(i).description && TOUTES.matcher(reste.get(i).s.strip()).matches()) {
				if (haut != null) haut.plus.addAll(toutes); else { traits.add(reste.get(i).c); for (String t : toutes.subList(1, toutes.size())) traits.add(Component.literal(t)); }
				reste.remove(i);
				break;
			}
		}
		if (!reparer.isEmpty() && !panoplie.isEmpty()) reparation = reparer.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + reparer.substring(1);
		if (pan != null && magie < 0 && pan.resistance() > 0) magie = pan.resistance();
		Serveur.Coup coup = Serveur.coup();
		if (liee && coup.pv() > 0) { stats.put("coup", (double) coup.pv()); stats.put("creature", (double) coup.pv() * coup.fois()); stats.put("cadence", 20.0 / coup.ticks()); }
		if (magie > 0) stats.merge("magique", magie, Double::sum);
		if (pan != null && !panoplie.isEmpty()) portees = portees(pan);
		ordonner();
	}
	/** Combien de pièces de cette panoplie on porte, là, maintenant. */
	private static int portees(BullesDonnees.Panoplie p) {
		var j = Minecraft.getInstance().player;
		int n = 0;
		if (j != null) for (var e : Bulles.ARMURE) if (p.pieces().contains(identifiant(j.getItemBySlot(e)))) n++;
		return n;
	}

	/** Une ligne de bonus d'objet (« ◇ … »). Faux : on ne la connaît pas, elle reste. */
	private boolean bonus(String s, boolean attributs) {
		Matcher x;
		if ((x = CRITIQUE.matcher(s)).matches()) stats.put("critique", n(x.group(1)));
		else if ((x = VOL.matcher(s)).matches()) stats.put("vol", n(x.group(1)));
		else if ((x = DISTANCE.matcher(s)).matches()) stats.put("distance", n(x.group(1)));
		else if ((x = DEGATS.matcher(s)).matches()) return attributs && stats.containsKey("degats");              // déjà compté dans les dégâts
		else if ((x = ARMURE.matcher(s)).matches()) return attributs && (stats.containsKey("armure") || stats.containsKey("robustesse"));
		else if ((x = VIE.matcher(s)).matches()) { if (!attributs || !stats.containsKey("vie")) return false; stats.merge("magique", n(x.group(2)), Double::sum); }
		else if ((x = MINAGE.matcher(s)).matches()) { if (!stats.containsKey("minage")) stats.put("minage", n(x.group(1))); }
		else if ((x = RECOLTE.matcher(s)).matches()) stats.put("recolte", n(x.group(1)));
		else if ((x = USURE.matcher(s)).matches()) stats.put("usure", n(x.group(1)));
		else return false;
		return true;
	}
	static final List<String> ORDRE = List.of("coup", "creature", "degats", "cadence", "distance", "critique", "vol", "armure", "robustesse", "magique", "vie", "recul", "vitesse", "minage", "efficacite", "recolte", "usure");
	private void ordonner() {
		Map<String, Double> t = new LinkedHashMap<>();
		for (String k : ORDRE) if (stats.containsKey(k)) t.put(k, stats.get(k));
		stats.clear();
		stats.putAll(t);
	}

	private static int touche(String s) { for (int i = 0; i < TOUCHES.length; i++) for (String t : TOUCHES[i]) if (s.endsWith(t)) return i; return -1; }
	/** « Dégâts +4 % · PV max +4 » -> « Dégâts +4 %, vie +4 » */
	private static String virgules(String s) {
		StringBuilder b = new StringBuilder();
		for (String q : s.split(" · ")) {
			q = q.replace("PV max", "Vie");
			if (b.isEmpty()) b.append(q); else b.append(", ").append(q.substring(0, 1).toLowerCase(java.util.Locale.ROOT)).append(q.substring(1));
		}
		return b.toString();
	}
}
