package fr.elyndra.essai;

import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.zip.InflaterInputStream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

/** Pour les essais sur GitHub seulement : pose la même question que le serveur d'Elyndra, accepte la 1re connexion et refuse la suivante. */
public final class EssaiEntree extends JavaPlugin implements Listener {
	private int entrees;

	@Override
	public void onEnable() {
		Bukkit.getPluginManager().registerEvents(this, this);
	}

	/** L'analyse que demande l'équipe : même question que le vrai plugin, page par page. La réponse s'écrit dans le journal, contrôlée par mod.yml. */
	@EventHandler
	public void arrivee(PlayerJoinEvent e) {
		Bukkit.getScheduler().runTaskLater(this, () -> demander(e.getPlayer(), "0123456789abcdef", 0, new ByteArrayOutputStream()), 60L);
	}

	private void demander(Player p, String n, int page, ByteArrayOutputStream tout) {
		p.retrieveCookie(new NamespacedKey("elyndra", "analyse/" + n + "/" + page)).whenComplete((b, x) -> {
			if (b == null || b.length < 3 || b[0] != 1) { getLogger().info("ANALYSE rien (page " + page + ") " + x); return; }
			tout.write(b, 2, b.length - 2);
			if (page + 1 < b[1]) { demander(p, n, page + 1, tout); return; }
			try (InflaterInputStream i = new InflaterInputStream(new ByteArrayInputStream(tout.toByteArray()))) {
				getLogger().info("ANALYSE " + b[1] + " page(s) " + new String(i.readAllBytes(), StandardCharsets.UTF_8));
			} catch (java.io.IOException y) { getLogger().warning("ANALYSE illisible " + y); }
		});
		if (page == 0) p.retrieveCookie(new NamespacedKey("elyndra", "analyse/pas-un-numero/0")).whenComplete((b, x) -> getLogger().info("ANALYSE fausse question=" + (b == null ? "rien" : "reponse")));
	}

	@EventHandler
	public void entree(AsyncPlayerConnectionConfigureEvent e) throws Exception {
		long t = System.nanoTime();
		byte[] b = e.getConnection().retrieveCookie(new NamespacedKey("elyndra", "mod")).get(8, TimeUnit.SECONDS);
		byte[] autre = e.getConnection().retrieveCookie(new NamespacedKey("autre", "mod")).get(8, TimeUnit.SECONDS);
		getLogger().info("REPONSE elyndra:mod=" + (b == null ? "rien" : new String(b, StandardCharsets.US_ASCII))
			+ " autre:mod=" + (autre == null ? "rien" : "quelque chose") + " en " + (System.nanoTime() - t) / 1_000_000 + " ms");
		if (entrees++ == 0) return;
		Component c = MiniMessage.miniMessage().deserialize(String.join("<newline>", getConfig().getStringList("refus")));
		e.getConnection().disconnect(c);
	}
}
