package fr.elyndra.test;

import com.mojang.blaze3d.systems.DeviceType;
import fr.elyndra.client.ElyndraClient;
import fr.elyndra.client.TexturesHd;
import fr.elyndra.client.TexturesHd.Materiel;
import fr.elyndra.client.TexturesHd.Mode;
import fr.elyndra.client.TexturesHd.Type;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.Pack;

/**
 * Textures HD : décision prise avant le premier chargement, pack vraiment chargé (diamant de 32 pixels dans l'atlas),
 * un seul chargement au démarrage, choix du joueur gardé. Situation préparée par PreparationTextures.
 * Sous Xvfb, le rendu est logiciel (llvmpipe) : en automatique, Faithful doit être retiré.
 */
public final class EssaiTextures {
	/** Chargements complets des ressources depuis le démarrage (voir mixin/CompteRechargementsMixin). */
	public static final AtomicInteger RECHARGEMENTS = new AtomicInteger();

	private static final String RECENT = "file/" + PreparationTextures.RECENT, ANCIEN = "file/" + PreparationTextures.ANCIEN;

	private EssaiTextures() {}

	public static void verifier(ClientGameTestContext ctx, String situation) {
		int n = RECHARGEMENTS.get();
		List<String> actifs = actifs(ctx);
		TexturesHd.Resultat r = TexturesHd.dernier;
		ElyndraClient.LOG.info("[Essai textures] situation « {} » : {} chargement(s) des ressources au démarrage ; packs actifs {} ; diamant {} px ; résultat {}",
			situation, n, actifs, diamant(ctx), r);
		ElyndraClient.LOG.info("[Essai textures] détection : {}", lire(TexturesHd.DETECTION));
		ElyndraClient.LOG.info("[Essai textures] réglage : {}", lire(TexturesHd.REGLAGE));
		attendu(n == 1, "un seul chargement des ressources au démarrage (" + n + ")");
		attendu(r != null, "la détection a eu lieu");
		attendu(r.materiel().type() == Type.LOGICIEL, "Xvfb vu comme rendu logiciel (" + r.materiel() + ")");
		Map<String, String> det = lire(TexturesHd.DETECTION), reg = lire(TexturesHd.REGLAGE);
		attendu(!actifs.contains(ANCIEN), "l'ancien Faithful n'est jamais actif");
		switch (situation) {
			case "oui" -> {
				table();
				actif(ctx, actifs, det, true);
				attendu("oui".equals(det.get("mode")) && "launcher".equals(det.get("origine")), "réglage « Toujours » lu");
				attendu(optionsSurDisque().contains(RECENT), "options.txt enregistré avec Faithful");
				// Le joueur retire Faithful dans l'écran des packs : son choix devient le réglage
				// (comme l'écran des packs : nouvelle sélection dans le dépôt, puis Options.updateResourcePacks)
				ctx.runOnClient(mc -> {
					// Les essais de Fabric remettent les options par défaut avant de commencer (resourcePacks vide) : on
					// remet la liste que le vrai jeu aurait (packs choisis au démarrage), comme chez un joueur.
					mc.options.resourcePacks = new ArrayList<>(mc.getResourcePackRepository().getSelectedPacks().stream().filter(p -> !p.isFixedPosition()).map(Pack::getId).toList());
					List<String> sans = mc.getResourcePackRepository().getSelectedIds().stream().filter(id -> !id.equals(RECENT)).toList();
					mc.getResourcePackRepository().setSelected(sans);
					ElyndraClient.LOG.info("[Essai textures] le joueur retire Faithful : options {} ; dépôt {}", mc.options.resourcePacks, mc.getResourcePackRepository().getSelectedIds());
					mc.options.updateResourcePacks(mc.getResourcePackRepository());
				});
				ctx.waitTicks(5);
				ctx.waitFor(mc -> mc.gui.overlay() == null, 6000);
				reg = lire(TexturesHd.REGLAGE);
				det = lire(TexturesHd.DETECTION);
				ElyndraClient.LOG.info("[Essai textures] après le choix du joueur : réglage {} ; détection {}", reg, det);
				attendu("non".equals(reg.get("mode")) && "non".equals(reg.get("choix_jeu")), "choix du joueur noté dans le réglage (mode=non, choix_jeu=non)");
				attendu("jeu".equals(det.get("origine")) && det.get("raison").contains("toi-même"), "détection : choix fait dans le jeu");
				actif(ctx, actifs(ctx), det, false);
			}
			case "auto" -> {
				actif(ctx, actifs, det, false);
				attendu(r.decision().raison().contains("rendu logiciel"), "raison : rendu logiciel (" + r.decision().raison() + ")");
				attendu("auto".equals(reg.get("mode")) && !reg.containsKey("choix_jeu"), "réglage automatique inchangé");
				attendu("inconnu".equals(det.get("integree")) && "logiciel".equals(det.get("type")), "carte notée « logiciel »");
				attendu(!optionsSurDisque().toLowerCase().contains("faithful"), "options.txt enregistré sans Faithful");
			}
			case "manuel" -> {
				attendu("oui".equals(reg.get("mode")) && "oui".equals(reg.get("choix_jeu")), "choix du joueur repris dans le réglage (mode=oui, choix_jeu=oui)");
				actif(ctx, actifs, det, true);
				attendu(r.decision().raison().contains("toi-même"), "raison : choix du joueur (" + r.decision().raison() + ")");
			}
			default -> throw new AssertionError("situation inconnue " + situation);
		}
		ElyndraClient.LOG.info("[Essai textures] situation « {} » : tout est bon", situation);
	}

	private static void actif(ClientGameTestContext ctx, List<String> actifs, Map<String, String> det, boolean oui) {
		int px = diamant(ctx);
		String source = ctx.computeOnClient(mc -> mc.getResourceManager().getResource(Identifier.fromNamespaceAndPath("minecraft", "textures/item/diamond.png")).map(x -> x.sourcePackId()).orElse("?"));
		ElyndraClient.LOG.info("[Essai textures] attendu {} : diamant {} px venant de « {} »", oui ? "activées" : "désactivées", px, source);
		if (oui) {
			attendu(actifs.contains(RECENT), "Faithful le plus récent actif");
			attendu(RECENT.equals(source) && px == 32, "diamant de Faithful (32 px) chargé dans l'atlas");
			attendu("active".equals(det.get("decision")), "détection : decision=active");
		} else {
			attendu(actifs.stream().noneMatch(TexturesHd::estFaithful), "aucun Faithful actif");
			attendu(px == 16 && !source.startsWith("file/"), "diamant d'origine (16 px)");
			attendu("desactive".equals(det.get("decision")), "détection : decision=desactive");
		}
	}

	private static List<String> actifs(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> List.copyOf(mc.getResourcePackRepository().getSelectedIds()));
	}

	private static int diamant(ClientGameTestContext ctx) {
		return ctx.computeOnClient(EssaiTextures::largeurDiamant);
	}

	private static int largeurDiamant(Minecraft mc) {
		return mc.getAtlasManager().getAtlasOrThrow(AtlasIds.ITEMS).getSprite(Identifier.fromNamespaceAndPath("minecraft", "item/diamond")).contents().width();
	}

	private static Map<String, String> lire(String nom) {
		return TexturesHd.lire(FabricLoader.getInstance().getConfigDir().resolve(nom));
	}

	private static String optionsSurDisque() {
		try {
			Path f = FabricLoader.getInstance().getGameDir().resolve("options.txt");
			return Files.readAllLines(f, StandardCharsets.UTF_8).stream().filter(l -> l.startsWith("resourcePacks:")).findFirst().orElse("");
		} catch (IOException e) {
			return "";
		}
	}

	private static void attendu(boolean vrai, String quoi) {
		if (!vrai) throw new AssertionError("Essai textures HD : " + quoi);
	}

	/** La règle, sur des cartes réelles (noms donnés par les pilotes Windows et Linux). */
	private static void table() {
		Object[][] cas = {
			// carte, fabricant, type vu par le jeu, vidéo Mo, libre, Java Mo, type attendu, activées en auto
			{ "NVIDIA GeForce RTX 4070 Laptop GPU/PCIe/SSE2", "NVIDIA Corporation", DeviceType.OTHER, 8188L, false, 6144L, Type.DEDIEE, true },
			{ "NVIDIA GeForce RTX 3050 Laptop GPU/PCIe/SSE2", "NVIDIA Corporation", DeviceType.OTHER, 4096L, false, 6144L, Type.DEDIEE, true },
			{ "NVIDIA GeForce GTX 1050/PCIe/SSE2", "NVIDIA Corporation", DeviceType.OTHER, 2048L, false, 6144L, Type.DEDIEE, false },
			{ "NVIDIA GeForce MX450/PCIe/SSE2", "NVIDIA Corporation", DeviceType.OTHER, 2048L, false, 6144L, Type.DEDIEE, false },
			{ "NVIDIA GeForce RTX 4070 Laptop GPU/PCIe/SSE2", "NVIDIA Corporation", DeviceType.OTHER, 8188L, false, 3072L, Type.DEDIEE, false },
			{ "Intel(R) UHD Graphics 620", "Intel", DeviceType.INTEGRATED, -1L, false, 6144L, Type.INTEGREE, false },
			{ "Intel(R) Iris(R) Xe Graphics", "Intel", DeviceType.INTEGRATED, -1L, false, 6144L, Type.INTEGREE, false },
			{ "Intel(R) Arc(TM) Graphics", "Intel", DeviceType.DISCRETE, -1L, false, 6144L, Type.INTEGREE, false },
			{ "Intel(R) Arc(TM) A770 Graphics", "Intel", DeviceType.DISCRETE, -1L, false, 6144L, Type.DEDIEE, true },
			{ "Intel(R) Arc(TM) A770 Graphics", "Intel", DeviceType.DISCRETE, -1L, false, 4096L, Type.DEDIEE, false },
			{ "Mesa Intel(R) UHD Graphics 620 (KBL GT2)", "Intel", DeviceType.INTEGRATED, -1L, false, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon(TM) Graphics", "ATI Technologies Inc.", DeviceType.OTHER, 450L, true, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon(TM) Vega 8 Graphics", "ATI Technologies Inc.", DeviceType.OTHER, 1800L, true, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon RX Vega 11 Graphics", "ATI Technologies Inc.", DeviceType.OTHER, 1800L, true, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon 780M Graphics", "ATI Technologies Inc.", DeviceType.OTHER, 4000L, true, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon Graphics (radeonsi, renoir, LLVM 15.0.7, DRM 3.49, 6.1.0)", "AMD", DeviceType.OTHER, -1L, false, 6144L, Type.INTEGREE, false },
			{ "AMD Radeon RX 6600", "ATI Technologies Inc.", DeviceType.OTHER, 7600L, true, 6144L, Type.DEDIEE, true },
			{ "AMD Radeon RX 6500 XT", "ATI Technologies Inc.", DeviceType.OTHER, 3300L, true, 6144L, Type.DEDIEE, true },
			{ "Radeon RX 550 Series", "ATI Technologies Inc.", DeviceType.OTHER, 1700L, true, 6144L, Type.DEDIEE, false },
			{ "AMD Radeon RX 6700 XT (radeonsi, navi22, LLVM 17.0.6, DRM 3.54, 6.5.0)", "AMD", DeviceType.OTHER, -1L, false, 8192L, Type.DEDIEE, true },
			{ "AMD Radeon RX Vega (radeonsi, vega10, LLVM 15.0.7)", "AMD", DeviceType.OTHER, -1L, false, 4096L, Type.DEDIEE, false },
			{ "llvmpipe (LLVM 20.1.2, 256 bits)", "Mesa", DeviceType.CPU, -1L, false, 6144L, Type.LOGICIEL, false },
			{ "D3D12 (Microsoft Basic Render Driver)", "Microsoft Corporation", DeviceType.OTHER, -1L, false, 6144L, Type.LOGICIEL, false },
			{ "SVGA3D; build: RELEASE; LLVM;", "VMware, Inc.", DeviceType.OTHER, -1L, false, 6144L, Type.VIRTUELLE, false },
			{ "D3D12 (Qualcomm(R) Adreno(TM) X1-85 GPU)", "Microsoft Corporation", DeviceType.OTHER, -1L, false, 8192L, Type.INTEGREE, false },
			{ "Carte mystère 3000", "Inconnu SA", DeviceType.OTHER, -1L, false, 8192L, Type.INCONNUE, false },
		};
		for (Object[] c : cas) {
			Type type = TexturesHd.classer((String) c[0], (String) c[1], (DeviceType) c[2], false);
			Materiel m = new Materiel((String) c[0], (String) c[1], "OpenGL", type, (Long) c[3], (Boolean) c[4], (Long) c[5]);
			TexturesHd.Decision d = TexturesHd.decider(m, Mode.AUTO, false);
			ElyndraClient.LOG.info("[Essai textures] {} ({} Mo vidéo, {} Mo Java) : {} → {} ({})", c[0], c[3], c[5], type.nom, d.active() ? "activées" : "désactivées", d.raison());
			attendu(type == c[6], c[0] + " : type " + type + " au lieu de " + c[6]);
			attendu(d.active() == (Boolean) c[7], c[0] + " : décision inattendue");
		}
		// Vulkan : le pilote donne lui-même le type
		attendu(TexturesHd.classer("AMD Radeon 890M", "AMD", DeviceType.INTEGRATED, true) == Type.INTEGREE, "Vulkan intégrée");
		attendu(TexturesHd.classer("Mystère X", "Inconnu", DeviceType.DISCRETE, true) == Type.DEDIEE, "Vulkan dédiée");
		// Réglages forcés
		Materiel faible = new Materiel("llvmpipe", "Mesa", "OpenGL", Type.LOGICIEL, -1, false, 2048);
		Materiel fort = new Materiel("NVIDIA GeForce RTX 4090", "NVIDIA Corporation", "OpenGL", Type.DEDIEE, 24564, false, 16384);
		attendu(TexturesHd.decider(faible, Mode.OUI, false).active(), "« Toujours » force l'activation");
		attendu(!TexturesHd.decider(fort, Mode.NON, false).active(), "« Jamais » force la désactivation");
		ElyndraClient.LOG.info("[Essai textures] table des cartes : {} cas, tout est bon", cas.length);
	}
}
