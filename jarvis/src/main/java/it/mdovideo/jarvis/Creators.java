package it.mdovideo.jarvis;
import android.content.*;
import android.net.Uri;
import com.google.android.gms.auth.api.identity.*;
import com.google.android.gms.common.api.Scope;
import com.google.android.gms.tasks.Tasks;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.io.*;
import java.net.*;
import java.time.*;
import org.json.*;

final class Creators {
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("creators",0);}
 static AuthorizationRequest request(){
  return AuthorizationRequest.builder().setRequestedScopes(Arrays.asList(
    new Scope("https://www.googleapis.com/auth/calendar.events.readonly"),
    new Scope("https://www.googleapis.com/auth/calendar.calendarlist.readonly"))).build();
 }
 static String who(Context c,long at,String title){
  String key=Plan.ref(at,title);
  SharedPreferences s=prefs(c);
  return s.getString("api"+key,s.getString("import"+key,""));
 }
 static void load(Context c,String token,int rev)throws Exception{
  SharedPreferences s=prefs(c);
  String id=null;
  for(JSONObject a:rows(token,"users/me/calendarList","nextPageToken,items(id,summary,summaryOverride)",null)){
   if("GM Calendar".equalsIgnoreCase(a.optString("summaryOverride",a.optString("summary")))){
    if(id!=null)throw new IOException("Calendari omonimi");
    id=a.getString("id");
   }
  }
  if(id==null)throw new IOException("GM Calendar assente");
  long now=System.currentTimeMillis();
  HashMap<String,String> owners=new HashMap<>();
  for(JSONObject a:rows(token,"calendars/"+Uri.encode(id)+"/events","nextPageToken,items(summary,start(dateTime),creator(email))",now)){
   JSONObject start=a.optJSONObject("start"),author=a.optJSONObject("creator");
   if(start==null||!start.has("dateTime"))continue;
   long at=OffsetDateTime.parse(start.getString("dateTime")).toInstant().toEpochMilli();
   String k=Plan.ref(at,a.optString("summary","Evento"));
   String who=Plan.author(author==null?"":author.optString("email"),s.getString("me",""),s.getString("other",""));
   if(owners.containsKey(k)&&!owners.get(k).equals(who))who="";
   owners.put(k,who);
  }
  synchronized(Creators.class){
   if(s.getInt("rev",0)!=rev)return;
   SharedPreferences.Editor edit=s.edit();
   for(String k:s.getAll().keySet())if(k.startsWith("api"))edit.remove(k);
   int n=0;
   for(Map.Entry<String,String> e:owners.entrySet()){edit.putString("api"+e.getKey(),e.getValue());if(!e.getValue().isEmpty())n++;}
   edit.putBoolean("connected",true).putLong("last",now).putString("status","Google · "+n+" eventi riconosciuti").apply();
  }
 }
 static List<JSONObject> rows(String token,String path,String fields,Long now)throws Exception{
  if(token==null||token.isEmpty())throw new IOException();
  String page="";ArrayList<JSONObject> out=new ArrayList<>();
  do{
   Uri.Builder b=Uri.parse("https://www.googleapis.com/calendar/v3/"+path).buildUpon().appendQueryParameter("fields",fields).appendQueryParameter("maxResults","250");
   if(now!=null)b.appendQueryParameter("singleEvents","true").appendQueryParameter("timeMin",Instant.ofEpochMilli(now).toString()).appendQueryParameter("timeMax",Instant.ofEpochMilli(now+90L*86400000).toString());
   if(!page.isEmpty())b.appendQueryParameter("pageToken",page);
   HttpURLConnection conn=(HttpURLConnection)new URL(b.build().toString()).openConnection();
   conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(8000);conn.setReadTimeout(10000);conn.setRequestProperty("Authorization","Bearer "+token);
   try(BufferedReader r=new BufferedReader(new InputStreamReader(conn.getInputStream(),"UTF-8"))){
    StringBuilder data=new StringBuilder();String line;while((line=r.readLine())!=null)data.append(line);
    JSONObject result=new JSONObject(data.toString());page=result.optString("nextPageToken");
    JSONArray items=result.optJSONArray("items");if(items!=null)for(int j=0;j<items.length();j++)out.add(items.getJSONObject(j));
   }finally{conn.disconnect();}
  }while(!page.isEmpty());
  return out;
 }
 static void refresh(Context c,boolean changed){
  SharedPreferences s=prefs(c);
  if(!Sync.enabled(c)||!s.getBoolean("connected",false)||(!changed&&System.currentTimeMillis()-s.getLong("last",0)<600000))return;
  int rev=s.getInt("rev",0);
  try{
   AuthorizationResult result=Tasks.await(Identity.getAuthorizationClient(c).authorize(request()),12,TimeUnit.SECONDS);
   if(result.hasResolution())throw new IOException();
   load(c,result.getAccessToken(),rev);
  }catch(Exception e){if(s.getInt("rev",0)==rev)s.edit().putString("status","Dati salvati · verifica connessione e accesso Google").apply();}
 }
}