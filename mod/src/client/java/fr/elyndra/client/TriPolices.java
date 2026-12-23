package fr.elyndra.client;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.glyphs.SpecialGlyphs;
import net.minecraft.util.Mth;

/**
 * Le tri des caractères d'une police, au chargement.
 *
 * Pour chaque caractère connu (plus de cent mille avec Unifont), Minecraft interroge les sources de la police une par
 * une jusqu'à trouver la bonne. Quand un serveur ajoute des centaines d'images à la police du jeu, cela bloque
 * l'écran plusieurs secondes. Ici chaque source n'est interrogée que sur les caractères qu'elle dit connaître et
 * qu'aucune source avant elle n'a donnés : même résultat, sans les recherches inutiles.
 */
public final class TriPolices {
	/** Essais automatiques seulement : faux = comme Minecraft. */
	public static boolean actif = true;
	/** Essais automatiques seulement : fait aussi le tri de Minecraft et compare. */
	public static boolean verifier;
	public static int compares, differents;
	public static long nsJeu, nsTri;

	private TriPolices() {}

	public static List<GlyphProvider> trier(List<GlyphProvider.Conditional> sources, Set<FontOption> options, Int2ObjectMap<IntList> parLargeur, Supplier<List<GlyphProvider>> commeLeJeu) {
		if (!actif) return commeLeJeu.get();
		if (verifier) return comparer(sources, options, parLargeur, commeLeJeu);
		try {
			return rapide(sources, options, parLargeur);
		} catch (RuntimeException e) {
			ElyndraClient.LOG.warn("[Elyndra] Tri des polices : le jeu fait comme d'habitude", e);
			parLargeur.clear();
			return commeLeJeu.get();
		}
	}

	private static List<GlyphProvider> rapide(List<GlyphProvider.Conditional> sources, Set<FontOption> options, Int2ObjectMap<IntList> parLargeur) {
		List<GlyphProvider> choisies = new ArrayList<>();
		for (GlyphProvider.Conditional c : sources) if (c.filter().apply(options)) choisies.add(c.provider());
		Set<GlyphProvider> utiles = new HashSet<>();
		IntSet trouves = new IntOpenHashSet(), restes = new IntOpenHashSet();
		for (GlyphProvider p : choisies) {
			IntIterator it = p.getSupportedGlyphs().iterator();
			while (it.hasNext()) {
				int c = it.nextInt();
				if (trouves.contains(c)) continue;
				UnbakedGlyph g = p.getGlyph(c);
				if (g == null) {
					restes.add(c);
					continue;
				}
				trouves.add(c);
				utiles.add(p);
				ranger(g, c, parLargeur);
			}
		}
		// un caractère annoncé mais que sa source ne donne pas : on cherche partout, comme le jeu
		restes.removeAll(trouves);
		restes.forEach((int c) -> {
			for (GlyphProvider p : choisies) {
				UnbakedGlyph g = p.getGlyph(c);
				if (g == null) continue;
				utiles.add(p);
				ranger(g, c, parLargeur);
				break;
			}
		});
		return choisies.stream().filter(utiles::contains).toList();
	}

	private static void ranger(UnbakedGlyph g, int c, Int2ObjectMap<IntList> parLargeur) {
		if (g.info() == SpecialGlyphs.MISSING) return;
		int l = Mth.ceil(g.info().getAdvance(false));
		IntList s = parLargeur.get(l);
		if (s == null) parLargeur.put(l, s = new IntArrayList());
		s.add(c);
	}

	private static List<GlyphProvider> comparer(List<GlyphProvider.Conditional> sources, Set<FontOption> options, Int2ObjectMap<IntList> parLargeur, Supplier<List<GlyphProvider>> commeLeJeu) {
		long t = System.nanoTime();
		List<GlyphProvider> a = commeLeJeu.get();
		nsJeu += System.nanoTime() - t;
		Map<Integer, IntSet> la = copie(parLargeur);
		parLargeur.clear();
		t = System.nanoTime();
		List<GlyphProvider> b = rapide(sources, options, parLargeur);
		nsTri += System.nanoTime() - t;
		compares++;
		if (!a.equals(b) || !la.equals(copie(parLargeur))) differents++;
		return b;
	}

	private static Map<Integer, IntSet> copie(Int2ObjectMap<IntList> m) {
		Map<Integer, IntSet> r = new HashMap<>();
		m.int2ObjectEntrySet().forEach(e -> r.put(e.getIntKey(), new IntOpenHashSet(e.getValue())));
		return r;
	}
}
