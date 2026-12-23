package fr.elyndra.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Mesure du démarrage : note, 25 fois par seconde, ce que fait le fil d'affichage de Minecraft jusqu'au menu.
 * Résultat dans logs/elyndra-demarrage.txt, sur le PC du joueur seulement (noms de fonctions du jeu et durées, rien d'autre).
 */
public final class Chrono {
	private static final int PAS = 40;
	private static final long MAXI = 180_000;
	private static @Nullable Chrono enCours;

	private record Releve(long t, List<String> pile) {}

	private final Thread fil;
	private final List<Releve> releves = new ArrayList<>();
	private final long debut = System.nanoTime();
	private volatile boolean fini;
	private boolean charge;

	private Chrono(Thread fil) {
		this.fil = fil;
	}

	/** À appeler depuis le fil d'affichage. */
	public static void demarrer() {
		if (enCours != null) return;
		Chrono c = new Chrono(Thread.currentThread());
		enCours = c;
		Thread t = new Thread(c::boucle, "Elyndra mesure");
		t.setDaemon(true);
		t.setPriority(Thread.MIN_PRIORITY);
		t.start();
	}

	public static boolean actif() {
		return enCours != null;
	}

	/** Appelé à chaque tic : la mesure s'arrête quand l'écran de chargement a disparu. */
	public static void tic(boolean chargement, boolean ecran, Path dossierJeu) {
		Chrono c = enCours;
		if (c == null) return;
		if (chargement) c.charge = true;
		else if (ecran && (c.charge || c.ms() > 5000)) arreter(dossierJeu);
	}

	private static void arreter(@Nullable Path dossierJeu) {
		Chrono c = enCours;
		if (c == null) return;
		enCours = null;
		c.fini = true;
		if (dossierJeu == null) return;
		Thread t = new Thread(() -> c.ecrire(dossierJeu.resolve("logs").resolve("elyndra-demarrage.txt")), "Elyndra mesure (fin)");
		t.setDaemon(true);
		t.start();
	}

	private long ms() {
		return (System.nanoTime() - debut) / 1_000_000;
	}

	private void boucle() {
		while (!fini && ms() < MAXI) {
			StackTraceElement[] p = fil.getStackTrace();
			List<String> l = new ArrayList<>(p.length);
			for (StackTraceElement e : p) l.add(nom(e));
			synchronized (releves) {
				releves.add(new Releve(ms(), l));
			}
			try {
				Thread.sleep(PAS);
			} catch (InterruptedException e) {
				return;
			}
		}
	}

	private static String nom(StackTraceElement e) {
		String c = e.getClassName();
		return c.substring(c.lastIndexOf('.') + 1) + "." + e.getMethodName();
	}

	/** Les fonctions de plomberie (files d'attente, lambdas de Java) n'apprennent rien. */
	private static boolean utile(String n) {
		return !n.matches("(CompletableFuture|BlockableEventLoop|ReentrantBlockableEventLoop|Util|Thread|KnotClient|Knot|Main|Unsafe|LockSupport|NativeMethodAccessorImpl|DirectMethodHandleAccessor|Method|AbstractPipeline|ReferencePipeline|ForEachOps|Iterable|ArrayList|Minecraft)[.$].*")
			&& !n.contains("$$Lambda") && !n.contains("LambdaForm");
	}

	private static String resume(List<String> pile) {
		List<String> l = new ArrayList<>();
		for (String n : pile) if (utile(n) && (l.isEmpty() || !l.get(l.size() - 1).equals(n))) l.add(n);
		if (l.isEmpty()) return pile.isEmpty() ? "?" : pile.get(0);
		// le haut (ce qui tourne) et, plus bas, qui l'a demandé
		List<String> r = new ArrayList<>(l.subList(0, Math.min(3, l.size())));
		if (l.size() > 3) r.addAll(l.subList(Math.max(3, l.size() - 5), l.size()));
		return String.join(" < ", r);
	}

	private void ecrire(Path fichier) {
		List<Releve> l;
		synchronized (releves) {
			l = List.copyOf(releves);
		}
		if (l.isEmpty()) return;
		List<String> o = new ArrayList<>();
		long fin = l.get(l.size() - 1).t;
		o.add("Démarrage de Minecraft, fil d'affichage, du chargement des mods au menu : " + fin + " ms, " + l.size() + " relevés");
		o.add("");
		o.add("== Seconde par seconde (part de la seconde, puis fonction)");
		for (long s = 0; s <= fin / 1000; s++) {
			Map<String, Integer> m = new HashMap<>();
			int n = 0;
			for (Releve r : l) if (r.t / 1000 == s) { m.merge(resume(r.pile), 1, Integer::sum); n++; }
			int total = n;
			long sec = s;
			m.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3)
				.forEach(e -> o.add(String.format(Locale.ROOT, "%3d s  %3d %%  %s", sec, 100 * e.getValue() / total, e.getKey())));
		}
		o.add("");
		o.add("== Durée passée dans chaque fonction, appels compris");
		Map<String, long[]> f = new HashMap<>();
		for (int i = 0; i < l.size(); i++) {
			long d = (i + 1 < l.size() ? l.get(i + 1).t : fin) - l.get(i).t;
			Set<String> vus = new HashSet<>(l.get(i).pile);
			for (String n : vus) f.computeIfAbsent(n, k -> new long[1])[0] += d;
		}
		f.entrySet().stream().filter(e -> e.getValue()[0] >= 200).sorted((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0])).limit(160)
			.forEach(e -> o.add(String.format(Locale.ROOT, "%6d ms  %s", e.getValue()[0], e.getKey())));
		o.add("");
		o.add("== Piles complètes les plus fréquentes");
		Map<List<String>, Integer> piles = new HashMap<>();
		for (Releve r : l) piles.merge(r.pile, 1, Integer::sum);
		piles.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(15)
			.forEach(e -> o.add(e.getValue() * PAS + " ms\n    " + String.join("\n    ", e.getKey().subList(0, Math.min(45, e.getKey().size())))));
		try {
			Files.createDirectories(fichier.getParent());
			Files.write(fichier, o);
			ElyndraClient.LOG.info("[Elyndra] Démarrage mesuré : {} ms jusqu'au menu (logs/elyndra-demarrage.txt)", fin);
		} catch (IOException e) {
			ElyndraClient.LOG.warn("[Elyndra] Mesure du démarrage non écrite", e);
		}
	}
}
