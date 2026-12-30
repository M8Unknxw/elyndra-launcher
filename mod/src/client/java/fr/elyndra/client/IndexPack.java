package fr.elyndra.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Un index des fichiers de chaque pack de ressources (.zip), pour accélérer le chargement.
 *
 * Minecraft relit la liste complète du zip pour chaque type de fichier, chaque espace de noms et chaque
 * « overlay » : sur le pack d'Elyndra (24 000 fichiers, 35 espaces de noms), ça fait des milliers de
 * parcours, et les tâches parallèles s'attendent les unes les autres. Ici la liste est lue une fois, triée,
 * puis chaque recherche ne regarde que les fichiers du bon dossier. Mêmes fichiers, dans le même ordre.
 */
public final class IndexPack {
	/** Essais automatiques seulement : false = comportement de Minecraft, pour comparer. */
	public static volatile boolean actif = true;

	private static final Map<ZipFile, IndexPack> INDEX = Collections.synchronizedMap(new WeakHashMap<>());

	private final ZipEntry[] entrees;
	private final String[] noms;
	private final int[] places;

	private IndexPack(ZipFile zip) {
		List<ZipEntry> l = new ArrayList<>(zip.size());
		for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) l.add(e.nextElement());
		entrees = l.toArray(new ZipEntry[0]);
		Integer[] ordre = new Integer[entrees.length];
		for (int i = 0; i < ordre.length; i++) ordre[i] = i;
		Arrays.sort(ordre, (a, b) -> {
			int c = entrees[a].getName().compareTo(entrees[b].getName());
			return c != 0 ? c : Integer.compare(a, b);
		});
		noms = new String[ordre.length];
		places = new int[ordre.length];
		for (int i = 0; i < ordre.length; i++) {
			places[i] = ordre[i];
			noms[i] = entrees[ordre[i]].getName();
		}
	}

	/** Les entrées du zip dont le nom commence par ce préfixe, dans l'ordre du zip. */
	public static Enumeration<? extends ZipEntry> commencantPar(ZipFile zip, String prefixe) {
		IndexPack x;
		synchronized (INDEX) {
			x = INDEX.get(zip);
			if (x == null) {
				x = new IndexPack(zip);
				INDEX.put(zip, x);
			}
		}
		return x.chercher(prefixe);
	}

	private Enumeration<? extends ZipEntry> chercher(String prefixe) {
		int bas = 0, haut = noms.length;
		while (bas < haut) {
			int m = (bas + haut) >>> 1;
			if (noms[m].compareTo(prefixe) < 0) bas = m + 1;
			else haut = m;
		}
		int fin = bas;
		while (fin < noms.length && noms[fin].startsWith(prefixe)) fin++;
		if (fin == bas) return Collections.emptyEnumeration();
		int[] p = Arrays.copyOfRange(places, bas, fin);
		Arrays.sort(p);
		List<ZipEntry> r = new ArrayList<>(p.length);
		for (int i : p) r.add(entrees[i]);
		return Collections.enumeration(r);
	}
}
