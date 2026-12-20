package it.mdovideo.jarvis;
import android.app.job.*;
import android.content.*;
import android.provider.CalendarContract;
import android.provider.CalendarContract.Instances;
import android.database.Cursor;
import java.util.*;
import android.location.Address;
import java.util.concurrent.*;

public class Sync extends JobService {
 static final ExecutorService pool=Executors.newSingleThreadExecutor();
 static SharedPreferences cfg(Context c){return c.getSharedPreferences("routing",0);}
 static boolean enabled(Context c){return cfg(c).getBoolean("auto",false)&&c.checkSelfPermission("android.permission.READ_CALENDAR")==0;}
 static final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
 static final java.util.concurrent.atomic.AtomicLong agendaVersion=new java.util.concurrent.atomic.AtomicLong();
 static android.database.ContentObserver observer;
 static volatile boolean visible;
 static final java.util.concurrent.atomic.AtomicBoolean queued=new java.util.concurrent.atomic.AtomicBoolean();
 static synchronized void observe(Context c){
  Context app=c.getApplicationContext();
  if(!enabled(app)){
   if(observer!=null)app.getContentResolver().unregisterContentObserver(observer);
   observer=null;return;
  }
  if(observer!=null)return;
  android.database.ContentObserver listener=new android.database.ContentObserver(main){
   final Runnable changed=()->{
    if(!enabled(app))return;
    agendaVersion.incrementAndGet();
    // Display local changes independently of any GPS/network work already in progress.
    Timer.worker.execute(()->sync(app,true));
    if(queued.compareAndSet(false,true))pool.execute(()->{
     queued.set(false);
     if(enabled(app))refresh(app,!visible,true);
    });
   };
   @Override public void onChange(boolean self){
    main.removeCallbacks(changed);main.postDelayed(changed,300);
   }
  };
  try{app.getContentResolver().registerContentObserver(CalendarContract.CONTENT_URI,true,listener);observer=listener;}
  catch(SecurityException ignored){}
 }
 static void jobs(Context c){
  observe(c);
  JobScheduler js=c.getSystemService(JobScheduler.class);
  if(!enabled(c)){js.cancel(41);js.cancel(42);return;}
  ComponentName n=new ComponentName(c,Sync.class);
  if(js.getPendingJob(41)==null)js.schedule(new JobInfo.Builder(41,n).setPeriodic(900000).setPersisted(true).build());
  if(js.getPendingJob(42)==null)watch(c);
 }
 static void watch(Context c){
  if(enabled(c))c.getSystemService(JobScheduler.class).schedule(new JobInfo.Builder(42,new ComponentName(c,Sync.class))
   .addTriggerContentUri(new JobInfo.TriggerContentUri(CalendarContract.CONTENT_URI,1)).setTriggerContentUpdateDelay(600).setTriggerContentMaxDelay(2000).build());
 }
 public boolean onStartJob(JobParameters params){
  observe(this);
  boolean changed=params.getJobId()==42;
  if(changed){agendaVersion.incrementAndGet();Timer.worker.execute(()->sync(getApplicationContext(),true));}
  pool.execute(()->{try{refresh(getApplicationContext(),!visible,changed);}finally{jobFinished(params,false);if(changed)watch(this);}});return true;
 }
 public boolean onStopJob(JobParameters params){return true;}
 static volatile long generation;
 static volatile String fix="";
 static boolean goodOrigin(){return !fix.isEmpty()&&Origin.good(Origin.last);}
 static class Event{
  String author="",rule="",reason="",key,title,place,cal;long at,until;boolean excluded,done;int choice;
  final List<String> movedStops=new ArrayList<>();
  SharedPreferences.Editor clearStop(SharedPreferences.Editor editor){
   for(String prior:movedStops)editor.remove("done"+prior);
   return editor.remove("done"+key);
  }
  int duration(Context c){SharedPreferences s=cfg(c);return s.getInt("manual"+key,s.getInt(cache(c),-1));}
  boolean gps(Context c){return Origin.active(c)&&goodOrigin()&&!cfg(c).contains("manual"+key);}
  String source(Context c){return cfg(c).contains("manual"+key)?"Manuale":gps(c)?"GPS":"Indirizzo salvato";}
  String cache(Context c){if(gps(c))return "live:"+key+"@"+generation+"@"+place;return "route:"+cfg(c).getString("from","")+"\n"+place;}
  boolean ok(){return Plan.scheduled(at,System.currentTimeMillis(),done,place,excluded,choice);}
 }
 // Only transfer Stop for a standalone event. A series shares its event ID.
 static boolean standalone(Context c,long id){
  try(Cursor data=c.getContentResolver().query(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,id),
      new String[]{CalendarContract.Events.RRULE,CalendarContract.Events.RDATE,CalendarContract.Events.ORIGINAL_ID,CalendarContract.Events.ORIGINAL_INSTANCE_TIME},null,null,null)){
   if(data==null||!data.moveToFirst())return false;
   for(int i=0;i<4;i++)if(!data.isNull(i)&&!data.getString(i).isEmpty())return false;
   return true;
  }catch(RuntimeException ignored){return false;}
 }
 static List<Event> read(Context c){
  List<Event> list=new ArrayList<>();SharedPreferences s=cfg(c);long now=System.currentTimeMillis();
  Map<String,List<String>> stops=new HashMap<>();
  for(Map.Entry<String,?> entry:s.getAll().entrySet()){
   String k=entry.getKey();int sep=k.indexOf('@');
   if(k.startsWith("done")&&sep>4&&Boolean.TRUE.equals(entry.getValue()))
    stops.computeIfAbsent(k.substring(4,sep),id->new ArrayList<>()).add(k.substring(4));
  }
  Map<Long,Boolean> singleEvents=new HashMap<>();
  Map<Long,String[]> ids=AuthorMail.ids(c);
  try(Cursor r=Instances.query(c.getContentResolver(),new String[]{Instances.TITLE,Instances.EVENT_LOCATION,Instances.BEGIN,Instances.END,Instances.ALL_DAY,Instances.CALENDAR_DISPLAY_NAME,Instances.EVENT_ID,Instances.STATUS,Instances.SELF_ATTENDEE_STATUS,Instances.VISIBLE,Instances.CALENDAR_ID},now,now+90L*86400000)){
   if(r==null)throw new IllegalStateException();
   while(r.moveToNext()){
    if(r.getLong(2)<=now||r.getInt(4)!=0||r.getInt(7)==2||r.getInt(8)==2||r.getInt(9)==0)continue;
    Event e=new Event();e.title=r.isNull(0)?"Evento":r.getString(0);e.place=r.isNull(1)?"":r.getString(1).trim();
    e.at=r.getLong(2);e.until=r.getLong(3);e.cal=r.getString(5);e.key=r.getLong(6)+"@"+e.at;
    boolean gm="GM Calendar".equalsIgnoreCase(e.cal);
    String prior=gm?Creators.who(c,e.at,e.title):"";
    e.rule=r.isNull(0)?"":Plan.rule(r.getLong(10),e.title);
    String saved=e.rule.isEmpty()?"":s.getString(e.rule,"");
    String single=s.getString("single:"+e.key,"");
    e.done=s.getBoolean("done"+e.key,false);
    boolean explicit=s.getBoolean("include"+e.key,false);
    e.choice=s.getInt("agenda:"+e.key,explicit?1:0);
    List<String> priorStops=stops.get(Long.toString(r.getLong(6)));
    if(priorStops!=null)for(String stopped:priorStops){
     if(stopped.equals(e.key))continue;
     if(Plan.sameStoppedEvent(stopped,e.key,singleEvents.computeIfAbsent(r.getLong(6),id->standalone(c,id)))){
      e.movedStops.add(stopped);
      if(e.choice!=1)e.done=true;
     }
    }
    boolean filter=s.getBoolean("timeFilter",true);
    boolean byMail=gm&&AuthorMail.active(c)&&single.isEmpty();
    e.author=byMail?AuthorMail.role(c,ids.get(r.getLong(6)),e.at):Plan.decide(single,saved,prior,filter,e.title);
    e.reason=!single.isEmpty()?"Scelta singola":!saved.isEmpty()?"Regola salvata":!prior.isEmpty()?"Dati precedenti":filter&&Plan.gaia(e.title)?"Orario nel titolo":"Predefinito";
    if(byMail)e.reason=e.author.equals("?")?"Autore da verificare":e.author.equals("M")?"Email personale":"Email di un altro autore";
    boolean outside=s.getBoolean("gm",true)&&!gm;
    boolean other=outside&&single.isEmpty();
    boolean guarded=Plan.timeGuard(e.title,filter,single);
    if(guarded)e.reason="Orario nel titolo";
    e.excluded=guarded||Plan.excluded(e.title,e.author)||other;
    if(e.choice!=0)e.reason="Scelta manuale";
    else if(e.place.isEmpty())e.reason="Senza posizione";
    else if(other)e.reason="Altro calendario";
    list.add(e);
   }
  }
  list.sort(Comparator.comparingLong(e->e.at));return list;
 }
 static void sync(Context c){sync(c,false);}
 static synchronized void sync(Context c,boolean localOnly){
  SharedPreferences p=Timer.prefs(c),s=cfg(c);long now=System.currentTimeMillis();
  String current=p.getString("event",p.getString("manualEvent",""));
  if(!current.isEmpty()&&s.getInt("agenda:"+current,0)<0)Timer.stop(c);
  if(p.contains("end")&&p.getBoolean("started",false)&&p.getLong("end",0)<=now){Timer.show(c);return;}
  if(p.contains("end")&&p.getLong("end",0)<=now)Timer.stop(c);
  String old=p.getString("event","");
  if(p.contains("end")&&old.isEmpty()){Timer.show(c);return;}
  if(!enabled(c)){if(!old.isEmpty())Timer.stop(c);return;}
  List<Event> events;
  try{events=read(c);}catch(Exception ex){if(p.contains("end"))Timer.show(c);return;}
  Event first=null;
  for(Event e:events)if(e.ok()){
   if(first==null)first=e;
   if(e.key.equals(old)&&Plan.retainCurrent(first.at,e.at,p.getInt("phase",0),p.getBoolean("started",false),unresolved(p))){first=e;break;}
  }
  if(first==null){Timer.stop(c);return;}
  Event e=first;boolean same=old.equals(e.key);
  if(same&&p.getInt("phase",0)==3&&!unresolved(p)){Timer.show(c);return;}
  int t=e.duration(c); boolean fallback=t<0;
  if(fallback&&e.place.isEmpty()){t=0;fallback=false;}
  if(fallback)t=s.getInt("fallback",60);
  // Don't start navigation from a guessed 60-minute trip while a route is being fetched.
  if(localOnly&&fallback&&s.getBoolean("online",false)&&now>=new Plan(e.at,t,0).leave){
   if(!same&&!old.isEmpty())Timer.stop(c);
   return;
  }
  if(!same)Timer.stop(c);
  String start=s.getString("start:"+e.cache(c),e.gps(c)?fix:"");
  boolean unchanged=same&&!s.contains("manual"+e.key)&&e.place.equals(p.getString("place",""));
  if(unchanged&&!start.isEmpty()&&(!p.contains("routeOrigin")||!p.contains("trafficAt")))
   p.edit().putString("routeOrigin",start).apply();
  if(unchanged&&p.contains("trafficAt")&&Traffic.eligible(c,p)&&
     (fallback||start.isEmpty()||Traffic.nearby(start,p.getString("routeOrigin",""))&&s.getString("pin:"+e.cache(c),"").equals(p.getString("destination","")))){
   p.edit().putString("title",e.title).putInt("prep",s.getInt("prep"+e.key,0)).apply();
   Timer.show(c);return;
  }
  if(!p.contains("trafficAt")&&same&&!s.contains("manual"+e.key)&&!p.getBoolean("fallback",false)&&e.place.equals(p.getString("place",""))&&
     Plan.keepEstimate(p.getBoolean("started",false),p.getInt("travel",0),t,fallback)){
   p.edit().putString("title",e.title).putInt("prep",s.getInt("prep"+e.key,0)).apply();
   Timer.show(c);return;
  }
  String pin=Plan.point(e.place);
  if(pin.isEmpty()&&!fallback&&!s.contains("manual"+e.key))pin=s.getString("pin:"+e.cache(c),"");
  SharedPreferences.Editor edit=p.edit().putString("destination",pin.isEmpty()?e.place:pin).putString("source",fallback?"Da verificare":e.place.isEmpty()?"Manuale":e.source(c)).putInt("meters",fallback||s.contains("manual"+e.key)?0:s.getInt("meters"+e.cache(c),0)).putString("event",e.key).putLong("end",e.at).putString("title",e.title).putString("place",e.place)
    .putInt("prep",s.getInt("prep"+e.key,0)).putInt("travel",t).putBoolean("fallback",fallback);
  if(!unchanged||p.contains("trafficAt"))Traffic.reset(edit);
  edit.putString("routeOrigin",start);
  if(!same)edit.putLong("id",now);
  if(same&&unresolved(p)&&!fallback&&now<new Plan(e.at,t,0).leave)edit.putInt("phase",0);
  edit.apply();Timer.show(c);
 }
 static boolean unresolved(SharedPreferences p){
  return p.getBoolean("fallback",false)&&!p.getString("place","").isEmpty();
 }
 static boolean samePlace(List<Address> items){
  if(items.isEmpty())return false;
  Address first=items.get(0);
  for(Address a:items){
   float[] meters=new float[1];
   android.location.Location.distanceBetween(first.getLatitude(),first.getLongitude(),a.getLatitude(),a.getLongitude(),meters);
   if(meters[0]>80)return false;
  }
  return true;
 }
 static void refresh(Context c,boolean job){
  refresh(c,job,false);
 }
 static void refresh(Context c,boolean job,boolean changed){
  try{
   AuthorMail.refresh(c,changed);
   if(changed)sync(c,true);
   routes(c,job);
  }finally{sync(c);agendaVersion.incrementAndGet();}
 }
 static void routes(Context c){routes(c,false);}
 static void routes(Context c,boolean job){
  SharedPreferences s=cfg(c);
  if(!enabled(c)||!s.getBoolean("online",false))return;
  try{
   List<Event> all=read(c);
   boolean need=false;
   for(Event e:all)if(e.ok()&&!e.place.isEmpty()&&!s.contains("manual"+e.key)){need=true;break;}
   if(!need||Timer.prefs(c).getInt("phase",0)==3&&!unresolved(Timer.prefs(c)))return;
   String gps=Origin.get(c,job);
   if(gps.isEmpty()&&Origin.active(c)&&goodOrigin()&&!job)gps=fix;
   if(!gps.equals(fix)){
    fix=gps;generation=System.currentTimeMillis();
    SharedPreferences.Editor clear=s.edit();
    for(String k:s.getAll().keySet())if(k.startsWith("start:live:")||k.startsWith("pin:live:")||k.startsWith("live:")||k.startsWith("meterslive:")||k.startsWith("retry2:live:")||k.startsWith("retrylive:"))clear.remove(k);
    clear.apply();
   }
   String home=s.getString("from","");
   String from=gps.isEmpty()?home:gps;
   if(from.isEmpty())return;
   int count=0;
   for(Event e:all){
    if(!e.ok()||e.place.isEmpty()||e.duration(c)>=0)continue;
    if(++count>2||!enabled(c)||!s.getBoolean("online",false))break;
    String k=e.cache(c);long now=System.currentTimeMillis();
    if(now-s.getLong("retry2:"+k,0)<(job?300000:30000))continue;
    s.edit().putLong("retry2:"+k,now).apply();
    try{
     List<Address> a=Route.resolve(c,from),b=Route.resolve(c,e.place);
     if(!samePlace(a)||!samePlace(b)){
      s.edit().putBoolean("ambiguous:"+e.key,true).apply();continue;
     }
     if(!enabled(c)||!s.getBoolean("online",false)||!home.equals(s.getString("from",""))||!gps.isEmpty()&&!Origin.active(c)||!k.equals(e.cache(c)))break;
     double[] value=Route.estimate(a.get(0),b.get(0));
     if(s.getBoolean("online",false)&&k.equals(e.cache(c))){
      s.edit().remove("ambiguous:"+e.key).putString("start:"+k,Route.pin(a.get(0))).putString("pin:"+k,Route.pin(b.get(0))).putInt(k,(int)value[0]).putInt("meters"+k,(int)Math.round(value[1]*1000)).apply();sync(c);
     }
    }catch(Exception ignored){}
   }
  }catch(Exception ignored){}
 }
}