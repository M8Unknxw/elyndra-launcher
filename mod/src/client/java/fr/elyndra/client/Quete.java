package fr.elyndra.client;

import static fr.elyndra.client.Tera.*;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jspecify.annotations.Nullable;

/** Un objet de quête, comme le serveur le dit pour ce joueur : il sert à une quête en cours, ou il reste d'une quête finie. Ce jeu ne devine rien. nom : la quête. */
record Quete(boolean enCours, String nom) {
	static final int VIF = 0xFFFFE138, PASSE = 0xFF8C7A4E;

	/** Nul : rien à signaler (ou un serveur qui n'en parle pas encore). */
	static @Nullable Quete lire(JsonObject o) { return o.has("qe") ? new Quete(EcranMenu.nombre(o, "qe", 1, 2) == 1, EcranMenu.mot(o, "qn", 200)) : null; }
	int couleur() { return enCours ? VIF : PASSE; }

	/** Le liseré et le petit signe, sur une case déjà dessinée. */
	void marquer(GuiGraphicsExtractor g, int x, int y, int c) {
		cadre(g, x, y, c, c, Suivi.trait(enCours ? 2 : 1), couleur());
		int t = p(20), b = Suivi.trait(enCours ? 2 : 1);
		Suivi.rect(g, x + b, y + b, t, t, enCours ? 0xE0382E0C : 0xC00A131E);
		signe(g, "quete", x + b + t / 2, y + b + t / 2, 18, couleur());
	}
}
