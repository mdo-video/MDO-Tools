package it.mdovideo.jarvis;
import android.content.*;
/** Only local classifications. Keep legacy event labels without retaining account details. */
final class Creators {
 static void migrate(Context c){
  SharedPreferences s=c.getSharedPreferences("creators",0);
  if(!s.getBoolean("localOnly",false))s.edit().remove("me").remove("other").remove("connected").remove("status").remove("last").putBoolean("localOnly",true).apply();
 }
 static String who(Context c,long at,String title){
  SharedPreferences s=c.getSharedPreferences("creators",0);
  String ref=Plan.ref(at,title);
  return s.getString("api"+ref,s.getString("import"+ref,""));
 }
 static String label(String code){
  switch(code){case "O":return "Altro autore";case "?":return "Da verificare";case "M":return "Marco";case "G":return "Gaia";case "B":return "Entrambi";case "X":return "Ignora";default:return "Automatico";}
 }
}