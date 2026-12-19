package it.mdovideo.jarvis;
import android.app.Activity;
import android.os.Bundle;
import android.content.*;
import android.net.Uri;
public class Depart extends Activity {
 protected void onCreate(Bundle b){
  super.onCreate(b);
  SharedPreferences p=Timer.prefs(this);String key=getIntent().getAction();
  int phase=p.getInt("phase",0);
  if(phase<3&&("next"+phase+"-"+p.getLong("id",0)+"-2").equals(key)&&p.getLong("end",0)>System.currentTimeMillis()){
   String where=p.getString("place","");
   Timer.advance(this,key);
   if(!where.isEmpty()){
    Uri u=Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&dir_action=navigate&destination="+Uri.encode(where));
    try{startActivity(new Intent(Intent.ACTION_VIEW,u).setPackage("com.google.android.apps.maps"));}
    catch(ActivityNotFoundException ex){try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(ActivityNotFoundException ignored){}}
   }
  }
  finish();
 }
}