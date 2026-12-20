package it.mdovideo.jarvis;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
public class Depart extends Activity {
 static volatile java.lang.ref.WeakReference<Home> foreground=new java.lang.ref.WeakReference<>(null);
 static void launch(Activity a,String where,boolean navigate){
  String link=Plan.mapsLink(where,navigate,true);
  if(link.isEmpty())return;
  try{
   a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(link)).setPackage("com.google.android.apps.maps"));
  }catch(ActivityNotFoundException|SecurityException ex){
   try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(Plan.mapsLink(where,navigate,false))));}
   catch(ActivityNotFoundException|SecurityException unavailable){
    android.widget.Toast.makeText(a,"Google Maps non disponibile",1).show();
   }
  }
 }
 static void open(Activity a,String where){launch(a,where,true);}
 static void auto(long id){
  Timer.ui.post(()->{
   Home a=foreground.get();
   if(a==null||a.isFinishing()||a.getSystemService(KeyguardManager.class).isKeyguardLocked())return;
   SharedPreferences p=Timer.prefs(a);
   String where=p.getString("destination",p.getString("place",""));
   if(p.getLong("id",0)==id&&p.getInt("phase",0)==3&&!where.isEmpty())open(a,where);
  });
 }
 protected void onCreate(Bundle b){
  super.onCreate(b);
  SharedPreferences p=Timer.prefs(this);
  String where=p.getString("destination",p.getString("place",""));
  if(("maps-"+p.getLong("id",0)).equals(getIntent().getAction())&&p.getInt("phase",0)==3&&!where.isEmpty())open(this,where);
  finish();
 }
}