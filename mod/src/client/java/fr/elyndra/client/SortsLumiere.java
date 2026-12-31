package fr.elyndra.client;

import net.minecraft.client.multiplayer.ClientLevel;

/** En cours. */
final class SortsLumiere {
	private SortsLumiere() {}
	static SortsPoses.Pose creer(int quoi, double plus) { return new SortsPoses.Rien(); }
	static SortsPoses.Projectile projectile(int style) { return new SortsPoses.Projectile() { @Override void toucher(double x, double y, double z, double force) {} @Override void eteindre(double x, double y, double z) {} @Override void dessiner(ClientLevel m, double t, double dt, double x, double y, double z, double s) {} }; }
	static SortsPoses.Lien lien(int quoi) { return new SortsPoses.Lien() { @Override double duree() { return .5; } @Override void dessiner(ClientLevel m, double t, double dt, double k) {} }; }
}
