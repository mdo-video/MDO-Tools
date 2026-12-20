package it.mdovideo.jarvis;
import android.app.AlarmManager;
import android.content.*;
import java.net.*;
import java.io.*;
import java.time.*;
import org.json.JSONObject;

final class Traffic {
 static SharedPreferences settings(Context c){return c.getSharedPreferences("tomtom",0);}
 static String key(Context c){return settings(c).getString("key","");}
 static boolean nearby(String a,String b){
  if(a.equals(b))return true;
  if(Plan.point(a).isEmpty()||Plan.point(b).isEmpty())return false;
  String[] x=a.split(","),y=b.split(",");
  float[] d=new float[1];
  android.location.Location.distanceBetween(Double.parseDouble(x[0]),Double.parseDouble(x[1]),Double.parseDouble(y[0]),Double.parseDouble(y[1]),d);
  return d[0]<250;
 }
 static boolean eligible(Context c,SharedPreferences p){
  String event=p.getString("event","");
  return !event.isEmpty()&&p.getInt("phase",0)!=3&&!key(c).isEmpty()
   &&Sync.enabled(c)&&Sync.cfg(c).getBoolean("online",false)&&!Sync.cfg(c).contains("manual"+event)
   &&!p.getBoolean("fallback",false)&&p.getInt("travel",0)>0
   &&!Plan.point(p.getString("destination","")).isEmpty()
   &&(p.getString("source","").equals("GPS")?Origin.active(c):!Sync.cfg(c).getString("from","").isEmpty());
 }
 static void cancel(Context c){c.getSystemService(AlarmManager.class).cancel(Timer.action(c,"traffic"));}
 static void schedule(Context c){
  SharedPreferences p=Timer.prefs(c);
  if(!eligible(c,p)){cancel(c);return;}
  Plan plan=plan(p);
  long now=System.currentTimeMillis();
  long when=Math.max(plan.leadStart(),p.getLong("checked",0)+3*Plan.MIN);
  if(when>=plan.leave||now>=plan.leave){cancel(c);return;}
  AlarmManager am=c.getSystemService(AlarmManager.class);
  android.app.PendingIntent alarm=Timer.action(c,"traffic");
  when=Math.max(now,when);
  try{
   if(Timer.exact(c))am.setExact(AlarmManager.RTC_WAKEUP,when,alarm);
   else am.set(AlarmManager.RTC_WAKEUP,when,alarm);
  }catch(SecurityException ex){am.set(AlarmManager.RTC_WAKEUP,when,alarm);}
 }
 static Plan plan(SharedPreferences p){return new Plan(p.getLong("end",0),p.getInt("travel",0),p.getInt("prep",0));}
 static synchronized void reserve(Context c)throws IOException{
  SharedPreferences s=settings(c);
  String month="used-"+YearMonth.now(ZoneOffset.UTC);
  int used=s.getInt(month,0);
  if(used>=15000||!s.edit().putInt(month,used+1).commit())throw new IOException("quota");
 }
 static int[] request(Context c,String token,String from,String to,long leave)throws Exception{
  reserve(c);
  String time=Instant.ofEpochMilli(Math.max(System.currentTimeMillis()+60000,leave)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString();
  String url="https://api.tomtom.com/routing/1/calculateRoute/"+from+":"+to+
   "/json?routeRepresentation=summaryOnly&traffic=true&travelMode=car&routeType=fastest&departAt="+URLEncoder.encode(time,"UTF-8")+"&key="+URLEncoder.encode(token,"UTF-8");
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();
  h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setConnectTimeout(3000);h.setReadTimeout(3500);
  try{
   int status=h.getResponseCode();
   if(status==401||status==403)throw new IOException("key");
   if(status==429)throw new IOException("quota");
   if(status!=200)throw new IOException();
   try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){
    StringBuilder body=new StringBuilder();String line;
    while((line=r.readLine())!=null)body.append(line);
    JSONObject summary=new JSONObject(body.toString()).getJSONArray("routes").getJSONObject(0).getJSONObject("summary");
    int seconds=summary.getInt("travelTimeInSeconds"),meters=summary.getInt("lengthInMeters");
    if(seconds<=0||seconds>86400||meters<=0)throw new IOException();
    return new int[]{(seconds+59)/60,meters};
   }
  }finally{h.disconnect();}
 }
 static String error(Exception e){
  return "key".equals(e.getMessage())?"Verifica la chiave Routing API":"quota".equals(e.getMessage())?"Limite richieste raggiunto":"Traffico non disponibile";
 }
 static SharedPreferences.Editor reset(SharedPreferences.Editor edit){
  return edit.remove("checked").remove("trafficAt").remove("trafficError").remove("baseTravel").remove("baseMeters");
 }
 static void disable(Context c){
  synchronized(Sync.class){
   settings(c).edit().remove("key").apply();cancel(c);
   SharedPreferences p=Timer.prefs(c);
   if(p.getInt("phase",0)!=3&&p.contains("baseTravel")){
    reset(p.edit()).putInt("travel",p.getInt("baseTravel",0)).putInt("meters",p.getInt("baseMeters",0)).apply();
    Timer.show(c);
   }else reset(p.edit()).apply();
  }
 }
 static void update(Context c){
  SharedPreferences p=Timer.prefs(c);
  String from,to,token,event;
  long now=System.currentTimeMillis(),leave,id;
  synchronized(Sync.class){
   if(!eligible(c,p))return;
   Plan plan=plan(p);leave=plan.leave;
   if(now>=leave)return;
   if(now<plan.leadStart()||now-p.getLong("checked",0)<3*Plan.MIN){schedule(c);return;}
   token=key(c);event=p.getString("event","");id=p.getLong("id",0);
   from=p.getString("routeOrigin","");to=Plan.point(p.getString("destination",""));
   p.edit().putLong("checked",now).apply();schedule(c);
  }
  int[] result=null;String problem="";
  try{
   String a=Plan.point(from);
   if(a.isEmpty()&&!"GPS".equals(p.getString("source",""))){
    java.util.List<android.location.Address> list=Route.resolve(c,Sync.cfg(c).getString("from",""));
    if(Sync.samePlace(list))a=Plan.point(Route.pin(list.get(0)));
   }
   if(a.isEmpty())throw new IOException();
   result=request(c,token,a,to,leave);
  }catch(Exception e){problem=error(e);}
  synchronized(Sync.class){
   if(!eligible(c,p)||!token.equals(key(c))||id!=p.getLong("id",0)||!event.equals(p.getString("event",""))
      ||now!=p.getLong("checked",0)||!from.equals(p.getString("routeOrigin",""))||!to.equals(Plan.point(p.getString("destination","")))||leave!=plan(p).leave||System.currentTimeMillis()>=leave)return;
   SharedPreferences.Editor edit=p.edit().putString("trafficError",problem);
   if(result!=null){
    int old=p.getInt("travel",0);
    if(!p.contains("baseTravel"))edit.putInt("baseTravel",old).putInt("baseMeters",p.getInt("meters",0));
    edit.putInt("travel",Plan.adjusted(old,result[0])).putInt("meters",result[1]).putLong("trafficAt",System.currentTimeMillis());
   }
   edit.apply();Sync.agendaVersion.incrementAndGet();Timer.show(c);
  }
 }
}