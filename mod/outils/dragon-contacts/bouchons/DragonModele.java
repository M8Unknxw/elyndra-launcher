package fr.elyndra.client; import java.util.*;
final class DragonModele { record Forme(String nom){} record Morceau(Forme forme,Forme trait,double[] m,boolean f){} static double[][] GERMES=new double[9][3]; static Forme forme(String n){return new Forme(n);}
 record Regard(double echelle, double distance, double trait, double fis, int fente, int fond, double feu, int teinteFeu, double fx, double fy, double fz, int brume, double partBrume) {} }
