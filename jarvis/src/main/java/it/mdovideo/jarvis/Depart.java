package it.mdovideo.jarvis;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
public class Depart extends Activity {
 static volatile java.lang.ref.WeakReference<Home> foreground=new java.lang.ref.WeakReference<>(null);
 static Intent route(String where){
  return new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination="+Uri.encode(where)));
 }
 static void open(Activity a,String where){
  try{a.startActivity(route(where).setPackage("com.google.android.apps.maps"));}
  catch(RuntimeException e){try{a.startActivity(route(where));}catch(RuntimeException ignored){android.widget.Toast.makeText(a,"Maps non disponibile",1).show();}}
 }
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