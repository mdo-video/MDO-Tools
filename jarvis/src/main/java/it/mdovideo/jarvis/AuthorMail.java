package it.mdovideo.jarvis;

import android.accounts.Account;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract.Calendars;
import android.provider.CalendarContract.Events;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import java.time.*;
import org.json.*;

final class AuthorMail {
 static final int REQUEST=913;
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("calendarAuthors",0);}
 static boolean active(Context c){return prefs(c).getBoolean("enabled",false);}
 static String status(Context c){return prefs(c).getString("status","Email autore non collegata");}
 static class CalendarInfo{
  long id; String account,remote;
  CalendarInfo(Context c)throws Exception{
   try(Cursor x=c.getContentResolver().query(Calendars.CONTENT_URI,new String[]{Calendars._ID,Calendars.ACCOUNT_NAME,Calendars.NAME,Calendars.OWNER_ACCOUNT},
     Calendars.VISIBLE+"=1 AND "+Calendars.ACCOUNT_TYPE+"=? AND "+Calendars.CALENDAR_DISPLAY_NAME+"=? COLLATE NOCASE",new String[]{"com.google","GM Calendar"},null)){
    if(x==null||!x.moveToFirst())throw new IOException();
    id=x.getLong(0);account=x.getString(1);remote=x.getString(2);
    if(remote==null||!remote.endsWith("@group.calendar.google.com"))remote=x.getString(3);
    if(account==null||remote==null||!remote.endsWith("@group.calendar.google.com")||x.moveToNext())throw new IOException();
   }
  }
  AuthorizationRequest request(){
   return AuthorizationRequest.builder().setAccount(new Account(account,"com.google"))
    .setRequestedScopes(Collections.singletonList(new Scope("https://www.googleapis.com/auth/calendar.events.readonly"))).build();
  }
 }
 static int epoch;
 static void disconnect(Home h){
  synchronized(AuthorMail.class){epoch++;prefs(h).edit().clear().apply();}
  h.runSync();h.render();
 }
 static void connect(Home h){
  if(h.checkSelfPermission("android.permission.READ_CALENDAR")!=0){
   h.requestPermissions(new String[]{"android.permission.READ_CALENDAR"},2);return;
  }
  try{
   CalendarInfo info=new CalendarInfo(h);
   Identity.getAuthorizationClient(h).authorize(info.request())
    .addOnSuccessListener(h,result->{
     try{
      if(result.hasResolution())h.startIntentSenderForResult(result.getPendingIntent().getIntentSender(),REQUEST,null,0,0,0);
      else accept(h,result);
     }catch(Exception ex){error(h,ex);}
    }).addOnFailureListener(h,e->error(h,e));
  }catch(Exception ex){h.msg("Verifica che GM Calendar sia visibile su un solo account Google.");}
 }
 static void error(Home h,Exception e){
  String code=e instanceof com.google.android.gms.common.api.ApiException?" · codice "+((com.google.android.gms.common.api.ApiException)e).getStatusCode():"";
  h.msg("Accesso a Calendar non riuscito"+code+" · controlla autorizzazione e client OAuth Android");
 }
 static void accept(Home h,AuthorizationResult result){
  String token=result.getAccessToken();
  if(token==null){h.msg("Autorizzazione Calendar mancante");return;}
  Context c=h.getApplicationContext();
  int seq; synchronized(AuthorMail.class){seq=++epoch;}
  h.msg("Verifico le email degli autori…");
  Sync.pool.execute(()->{
   fetch(c,token,seq);
   Sync.sync(c);
   h.runOnUiThread(()->{if(!h.isDestroyed()){h.msg(status(c));h.render();}});
  });
 }
 static void refresh(Context c,boolean changed){
  int seq;
  synchronized(AuthorMail.class){
   if(!active(c)||!Sync.enabled(c)||android.os.SystemClock.elapsedRealtime()-last<(changed?0:30000))return;
   seq=epoch;
  }
  fetch(c,null,seq);
 }
 static volatile long last=-30000;
 static void fetch(Context c,String token,int seq){
  String failure="GM Calendar non disponibile";
  try{
   CalendarInfo info=new CalendarInfo(c);
   if(token==null){
    failure="Ricollega Google Calendar";
    AuthorizationResult result=Tasks.await(Identity.getAuthorizationClient(c).authorize(info.request()),12,TimeUnit.SECONDS);
    token=result.getAccessToken();
    if(token==null)throw new IOException();
   }
   failure="Sincronizzazione autori non riuscita";
   Instant now=Instant.now();
   Uri.Builder url=Uri.parse("https://www.googleapis.com/calendar/v3/calendars").buildUpon()
    .appendPath(info.remote).appendPath("events").appendQueryParameter("singleEvents","true")
    .appendQueryParameter("timeMin",now.toString()).appendQueryParameter("timeMax",now.plusSeconds(90L*86400).toString())
    .appendQueryParameter("fields","nextPageToken,items(id,iCalUID,start(dateTime),recurringEventId,creator(email))")
    .appendQueryParameter("maxResults","1000");
   String base=url.build().toString(),page="";
   Map<String,String> roles=new HashMap<>();
   int count=0;
   do{
    String endpoint=page.isEmpty()?base:base+"&pageToken="+Uri.encode(page);
    HttpURLConnection conn=(HttpURLConnection)new URL(endpoint).openConnection();
    conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(8000);conn.setReadTimeout(10000);conn.setUseCaches(false);
    conn.setRequestProperty("Authorization","Bearer "+token);
    JSONObject data;
    try{
     int http=conn.getResponseCode();
     if(http!=200){failure="Google Calendar · errore "+http;throw new IOException();}
     try(BufferedReader in=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
      StringBuilder body=new StringBuilder();String line;
      while((line=in.readLine())!=null)body.append(line);
      data=new JSONObject(body.toString());
     }
    }finally{conn.disconnect();}
    JSONArray items=data.optJSONArray("items");
    for(int i=0;items!=null&&i<items.length();i++){
     JSONObject item=items.getJSONObject(i),creator=item.optJSONObject("creator");
     String date=item.getJSONObject("start").optString("dateTime","");
     if(date.isEmpty()||creator==null)continue;
     String role=Plan.mailRole(info.account,creator.optString("email",""));
     if(role.equals("?"))continue;
     long at=OffsetDateTime.parse(date).toInstant().toEpochMilli();
     for(String field:new String[]{"id","recurringEventId","iCalUID"}){
      String id=item.optString(field,"");
      if(!id.isEmpty())roles.merge(id+"@"+at,role,(a,b)->a.equals(b)?a:"?");
     }
     count++;
    }
    page=data.optString("nextPageToken","");
   }while(!page.isEmpty());
   synchronized(AuthorMail.class){
    if(seq!=epoch)return;
    SharedPreferences.Editor ed=prefs(c).edit().clear().putBoolean("enabled",true).putLong("calendar",info.id);
    for(Map.Entry<String,String> e:roles.entrySet())ed.putString("event:"+e.getKey(),e.getValue());
    ed.putString("status","Email autore · "+count+" eventi letti").putLong("updated",System.currentTimeMillis()).apply();
   }
  }catch(Exception ex){
   synchronized(AuthorMail.class){if(seq==epoch)prefs(c).edit().putString("status",failure).apply();}
  }finally{last=android.os.SystemClock.elapsedRealtime();}
 }
 static Map<Long,String[]> ids(Context c){
  Map<Long,String[]> ids=new HashMap<>();
  if(!active(c))return ids;
  try(Cursor x=c.getContentResolver().query(Events.CONTENT_URI,new String[]{Events._ID,Events._SYNC_ID,Events.UID_2445},
     Events.CALENDAR_ID+"=?",new String[]{Long.toString(prefs(c).getLong("calendar",-1))},null)){
   while(x!=null&&x.moveToNext())ids.put(x.getLong(0),new String[]{x.getString(1),x.getString(2)});
  }catch(Exception ignored){}
  return ids;
 }
 static String role(Context c,String[] ids,long at){
  if(ids!=null)for(String id:ids)if(id!=null){
   String value=prefs(c).getString("event:"+id+"@"+at,null);
   if(value!=null)return value;
  }
  return "?";
 }
}
