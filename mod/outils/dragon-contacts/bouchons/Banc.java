package fr.elyndra.client; import java.util.*;
public class Banc { static double T; static boolean fete;
 public static void main(String[] a){ String sc=a[0]; double pas=Double.parseDouble(a[1]), dec=Double.parseDouble(a[2]); Dragon d=new Dragon(); d.ecran(1920,1080);
  for(int v:new int[]{1,2,3}){d.vote(v);d.sauter();}
  if(sc.equals("envol")){d.vote(6);d.sauter();d.vote(10);} else if(sc.equals("brise")) d.vote(6); else {fete=true;d.fete(sc.equals("fete250"));}
  // déphasage : le battement ne tombe pas toujours pareil
  try{var f=Dragon.class.getDeclaredField("aile");f.setAccessible(true);f.setDouble(d,dec);}catch(Exception e){throw new RuntimeException(e);}
  StringBuilder o=new StringBuilder();
  for(int i=0;i<30/pas&&d.occupe();i++){ d.avancer(pas); T=d.temps(); List<DragonModele.Morceau> n=new ArrayList<>(),l=new ArrayList<>(); d.poser(n,l); if(d.cache||d.p[Dragon.DV]<.5)continue; if(!l.isEmpty())n=l;
   o.append(String.format(Locale.ROOT,"T %.3f %.2f %.2f %.4f %d%n",T,d.x(),d.y(),d.echelle(),l.isEmpty()?0:1));
   for(var m:n){String q=m.forme().nom();if(!q.matches("corps|tete|crane2|corne|oreille|aile1|aile2|couronne|bras|jambe|queue.|dard|patte|blanc|iris|machoire"))continue;o.append(q);for(double x:m.m())o.append(' ').append(String.format(Locale.ROOT,"%.4f",x));o.append('\n');}
  } System.out.print(o); } }
