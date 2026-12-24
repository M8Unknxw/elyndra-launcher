package fr.elyndra.essai;

import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/** Pour les essais sur GitHub seulement : pose la même question que le serveur d'Elyndra, accepte la 1re connexion et refuse la suivante. */
public final class EssaiEntree extends JavaPlugin implements Listener {
	private int entrees;

	@Override
	public void onEnable() {
		Bukkit.getPluginManager().registerEvents(this, this);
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
