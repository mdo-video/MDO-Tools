package it.mdovideo.jarvis;
import android.app.*;
import android.content.*;
import android.os.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public class Timer extends BroadcastReceiver {

 static SharedPreferences prefs(Context c){return c.getSharedPreferences("plan",0);}
 static String time(long t){return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));}
 static PendingIntent action(Context c,String key){
  return PendingIntent.getBroadcast(c,0,new Intent(c,Timer.class).setAction(key),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
 public void onReceive(Context c,Intent i){
  String key=i.getAction();
  if("endPreview".equals(key)){previewId++;c.getSystemService(NotificationManager.class).cancel(11);return;}
  PendingResult pending=goAsync();
  new Thread(()->{
   try{
    if("traffic".equals(key)){Traffic.update(c.getApplicationContext());return;}
    if("island".equals(key)){synchronized(Sync.class){prefs(c).edit().remove("islandNext").apply();refreshIsland(c);}}
    else if(key!=null&&key.startsWith("next"))advance(c,key);
    else{
     Sync.jobs(c);
     boolean rescan=Intent.ACTION_MY_PACKAGE_REPLACED.equals(key)||Intent.ACTION_BOOT_COMPLETED.equals(key);
     if(rescan&&Sync.enabled(c)){
      Context app=c.getApplicationContext();
      Sync.sync(app,true);Sync.pool.execute(()->Sync.refresh(app,true,true));
      return;
     }
     if("tick".equals(key)&&prefs(c).getLong("end",0)>System.currentTimeMillis()){synchronized(Sync.class){show(c);}}
     else Sync.sync(c);
     if(Sync.unresolved(prefs(c)))Sync.pool.execute(()->Sync.refresh(c.getApplicationContext(),true));
    }
   }finally{pending.finish();}
  }).start();
 }
 static void advance(Context c,String key){
  synchronized(Sync.class){
   SharedPreferences p=prefs(c);int phase=p.getInt("phase",0);
   String prefix="next"+phase+"-"+p.getLong("id",0)+"-";
   if(!p.contains("end")||!key.startsWith(prefix))return;
   if(key.equals(prefix+"3")){
    String event=p.getString("event","");
    if(!event.isEmpty())Sync.cfg(c).edit().putBoolean("done"+event,true).apply();
    stop(c);Sync.sync(c);
   }
  }
 }
 static final java.util.concurrent.ExecutorService worker=java.util.concurrent.Executors.newSingleThreadExecutor();
 static final Handler ui=new Handler(Looper.getMainLooper());
 static final Object tag=new Object();
 static BroadcastReceiver screen;
 static synchronized void screenWatch(Context app,boolean active){
  if(active&&screen==null){
   screen=new BroadcastReceiver(){public void onReceive(Context ctx,Intent i){
    ui.removeCallbacksAndMessages(tag);
    worker.execute(()->{synchronized(Sync.class){refreshIsland(app);}});
   }};
   IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_SCREEN_OFF);filter.addAction(Intent.ACTION_USER_PRESENT);
   if(Build.VERSION.SDK_INT>=33)app.registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED);else app.registerReceiver(screen,filter);
  }else if(!active&&screen!=null){app.unregisterReceiver(screen);screen=null;}
 }
 static void cancelIsland(Context c){
  c.getSystemService(NotificationManager.class).cancel(12);
  screenWatch(c.getApplicationContext(),false);
  ui.removeCallbacksAndMessages(tag);
  c.getSystemService(AlarmManager.class).cancel(action(c,"island"));
 }
 static void refreshIsland(Context c){
  SharedPreferences p=prefs(c);
  if(!p.contains("end")||Sync.cfg(c).getBoolean("large",false))return;
  long now=System.currentTimeMillis();
  Plan plan=new Plan(p.getLong("end",0),p.getInt("travel",0),p.getInt("prep",0));
  if(plan.departing(p.getInt("phase",0),now)){show(c);return;}
  if(plan.waiting(p.getInt("phase",0),now)||!p.getBoolean("started",false)){
   if(plan.lead(now))display(c,p,plan,-1,now,true,true);
   else if(now>=plan.wake)show(c);
   return;
  }
  display(c,p,plan,p.getInt("phase",0),now,true,true);
 }
 static void islandUpdates(Context c,long now,long target,boolean refresh,boolean interactive,boolean blink){
  Context app=c.getApplicationContext();
  screenWatch(app,true);
  ui.removeCallbacksAndMessages(tag);
  // Uptime callbacks pause in suspend. RTC below is a non-waking fallback.
  long delay=interactive?Plan.frameDelay(target-now,blink):Plan.nextUpdate(target-now,false);
  ui.postAtTime(()->worker.execute(()->{synchronized(Sync.class){refreshIsland(app);}}),tag,SystemClock.uptimeMillis()+delay);
  AlarmManager am=app.getSystemService(AlarmManager.class);
  PendingIntent old=PendingIntent.getBroadcast(app,0,new Intent(app,Timer.class).setAction("island"),PendingIntent.FLAG_NO_CREATE|PendingIntent.FLAG_IMMUTABLE);
  long next=now+Plan.nextUpdate(target-now,false);
  long scheduled=prefs(app).getLong("islandNext",0);
  if(!refresh||old==null||scheduled!=next){
   prefs(app).edit().putLong("islandNext",next).apply();
   PendingIntent pi=action(app,"island");
   try{if(exact(app))am.setExact(AlarmManager.RTC,next,pi);else am.set(AlarmManager.RTC,next,pi);}
   catch(SecurityException e){am.set(AlarmManager.RTC,next,pi);}
  }
 }
 static void stop(Context c){
  Traffic.cancel(c);
  cancelIsland(c);
  prefs(c).edit().clear().apply();
  c.getSystemService(AlarmManager.class).cancel(action(c,"tick"));
  c.getSystemService(NotificationManager.class).cancel(10);
 }
 static void mode(Context c,boolean large){
  Sync.cfg(c).edit().putBoolean("large",large).apply();
  Context app=c.getApplicationContext();
  worker.execute(()->{synchronized(Sync.class){
   cancelIsland(app);
   NotificationManager n=app.getSystemService(NotificationManager.class);
   previewId++;n.cancel(11);n.cancel(10);show(app);
  }});
 }
 static String status(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(!n.areNotificationsEnabled())return "Notifiche di InTempo disattivate";
  NotificationChannel channel=n.getNotificationChannel("trip");
  if(channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return "Canale Preparazione e viaggio disattivato";
  if(Build.VERSION.SDK_INT<36)return "Live Updates richiede Android 16 o successivo";
  try{
   if(Boolean.FALSE.equals(NotificationManager.class.getMethod("canPostPromotedNotifications").invoke(n)))return "Live Updates non autorizzate da Android";
   int promoted=Notification.class.getField("FLAG_PROMOTED_ONGOING").getInt(null);
   for(android.service.notification.StatusBarNotification item:n.getActiveNotifications()){
    if(item.getId()==10||item.getId()==11||item.getId()==12)return (item.getNotification().flags&promoted)!=0?"Android ha promosso la notifica":"Notifica attiva · Android non segnala la promozione";
   }
  }catch(ReflectiveOperationException ignored){}
  return prefs(c).getBoolean("started",false)?"Timer in corso":"In attesa dell’inizio della preparazione";
 }
 static volatile long previewId;
 static void preview(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(!n.areNotificationsEnabled()){android.widget.Toast.makeText(c,status(c),1).show();return;}
  for(android.service.notification.StatusBarNotification item:n.getActiveNotifications())if(item.getId()==12){android.widget.Toast.makeText(c,status(c),1).show();return;}
  if(prefs(c).getBoolean("started",false)){mode(c,false);return;}
  n.createNotificationChannel(new NotificationChannel("trip","Preparazione e viaggio",NotificationManager.IMPORTANCE_HIGH));
  long id=++previewId,end=System.currentTimeMillis()+60000;
  Context app=c.getApplicationContext();
  worker.execute(()->{Xiaomi.check(app);previewFrame(app,id,end);});
 }
 static void previewFrame(Context c,long id,long end){
  synchronized(Sync.class){
  long left=end-System.currentTimeMillis();
  if(id!=previewId||left<=0||prefs(c).getBoolean("started",false))return;
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(!n.areNotificationsEnabled())return;
  String title=Plan.island(2,left);
  Notification.Builder b=new Notification.Builder(c,"trip").setSmallIcon(R.drawable.ic_intempo_status)
   .setOnlyAlertOnce(true).setContentTitle(title).setContentText("Timer di 60 secondi").setOngoing(true)
   .setWhen(end).setUsesChronometer(true).setChronometerCountDown(true).setShowWhen(true)
   .setTimeoutAfter(left).setContentIntent(PendingIntent.getActivity(c,1,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE))
   .addAction(0,"Termina prova",action(c,"endPreview"));
  Bundle extras=new Bundle();extras.putBoolean("android.requestPromotedOngoing",true);b.addExtras(extras);
  Notification note=b.build();
  Xiaomi.apply(c,note,title,time(end),null,2,left,true);
  n.notify(11,note);
  ui.postDelayed(()->worker.execute(()->previewFrame(c,id,end)),Plan.frameDelay(left,Xiaomi.allowed()&&android.animation.ValueAnimator.areAnimatorsEnabled()));
  }
 }
 static void show(Context c){
  SharedPreferences p=prefs(c);
  if(!p.contains("end"))return;
  Plan plan=new Plan(p.getLong("end",0),p.getInt("travel",0),p.getInt("prep",0));
  long now=System.currentTimeMillis();
  int phase=p.getInt("phase",0);
  boolean departing=plan.departing(phase,now);
  if(departing){
   phase=3;p.edit().putInt("phase",3).apply();
   if(now<plan.appointment)Depart.auto(p.getLong("id",0));
  }
  AlarmManager am=c.getSystemService(AlarmManager.class);
  Traffic.schedule(c);
  PendingIntent tick=action(c,"tick");
  am.cancel(tick);
  boolean waiting=plan.waiting(phase,now);
  if(waiting&&p.getBoolean("started",false)){
   p.edit().putBoolean("started",false).putInt("phase",0).apply();
   c.getSystemService(NotificationManager.class).cancel(10);
  }
  long next=waiting?plan.wake:phase<3&&now<plan.leave?plan.leave:plan.arrival;
  boolean nativeMode=!Sync.cfg(c).getBoolean("large",false);
  if(waiting&&nativeMode&&now<plan.leadStart())next=plan.leadStart();
  if(phase==3&&now>=plan.arrival)next=plan.appointment;
  if(!waiting&&plan.target(phase)-now>15*Plan.MIN)next=Math.min(next,plan.target(phase)-15*Plan.MIN);
  if(next>now)try{
   if(exact(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);
   else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);
  }catch(SecurityException ex){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);}
  if(waiting){
   if(nativeMode&&plan.lead(now))display(c,p,plan,-1,now,false,false);
   else cancelIsland(c);
   return;
  }
  c.getSystemService(NotificationManager.class).cancel(12);
  boolean started=p.getBoolean("started",false);
  p.edit().putBoolean("started",true).apply();
  display(c,p,plan,phase,now,started&&!departing,false);
 }
 static void display(Context c,SharedPreferences p,Plan plan,int phase,long now,boolean started,boolean refresh){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  if(!nm.areNotificationsEnabled()){cancelIsland(c);return;}
  int actionPhase=p.getInt("phase",0);
  phase=plan.displayPhase(phase,now);
  boolean lead=phase<0;
  if(lead&&!refresh){
   NotificationChannel ch=new NotificationChannel("lead","Attesa preparazione",NotificationManager.IMPORTANCE_DEFAULT);
   ch.setSound(null,null);ch.enableVibration(false);nm.createNotificationChannel(ch);
  }else if(!lead&&!refresh)
  nm.createNotificationChannel(new NotificationChannel("trip","Preparazione e viaggio",NotificationManager.IMPORTANCE_HIGH));
  long target=plan.target(phase);
  boolean late=now>=target;
  boolean red=!lead&&Plan.red(target-now);
  boolean large=!lead&&Sync.cfg(c).getBoolean("large",false);
  boolean interactive=c.getSystemService(PowerManager.class).isInteractive();
  boolean locked=interactive&&c.getSystemService(KeyguardManager.class).isKeyguardLocked();
  boolean custom=large||locked;
  String title=large?Plan.caption(phase,target-now):interactive?Plan.island(phase,target-now):Plan.ambient(phase,target-now);
  String detail=(p.getBoolean("fallback",false)&&phase<3?"Stima provvisoria · ":"")+p.getString("title","")+" · "+(phase>=3?"Appuntamento "+time(plan.appointment):"Partenza "+time(plan.leave)+" · Arrivo "+time(plan.arrival));
  Notification.Builder b=new Notification.Builder(c,lead?"lead":"trip").setSmallIcon(R.drawable.ic_intempo_status)
   .setColor(red?0xffff515b:0xff83e8c1).setContentTitle(title).setContentText(detail).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
   .setContentIntent(PendingIntent.getActivity(c,1,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE))
   .setWhen(target).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(!late)
   .setOnlyAlertOnce(refresh||started);
  PendingIntent stop=action(c,"next"+actionPhase+"-"+p.getLong("id",0)+"-3");
  if(lead)b.setTimeoutAfter(target-now).setOnlyAlertOnce(true);
  {
   long id=p.getLong("id",0);
   if(!custom)b.addAction(0,"Stop",stop);
   if(phase==3&&!p.getString("place","").isEmpty()){
    b.setContentIntent(PendingIntent.getActivity(c,2,new Intent(c,Depart.class).setAction("maps-"+id),PendingIntent.FLAG_IMMUTABLE));
    b.setContentText("Tocca per aprire Maps · "+detail);
   }
  }
  if(custom){
   if(large)cancelIsland(c);
   b.setUsesChronometer(false).setShowWhen(false).setStyle(new Notification.DecoratedCustomViewStyle())
    .setCustomContentView(layout(c,R.layout.compact,p,plan,phase,target,now,stop,large))
    .setCustomHeadsUpContentView(layout(c,R.layout.popup,p,plan,phase,target,now,stop,large))
    .setCustomBigContentView(layout(c,R.layout.countdown,p,plan,phase,target,now,stop,large));
  }else if(Build.VERSION.SDK_INT>=36){Bundle extras=new Bundle();extras.putBoolean("android.requestPromotedOngoing",true);b.addExtras(extras);}
  if(!refresh){previewId++;nm.cancel(11);}
  Notification note=b.build();
  if(!custom&&interactive){
   String schedule=time(plan.leave);
   Xiaomi.apply(c,note,title,schedule,time(plan.arrival),phase,target-now,red);
  }
  nm.notify(lead?12:10,note);
  if(!large)islandUpdates(c,now,target,refresh,interactive,red&&(locked||Xiaomi.allowed())&&android.animation.ValueAnimator.areAnimatorsEnabled());
 }
 static android.widget.RemoteViews layout(Context c,int resource,SharedPreferences p,Plan plan,int phase,long target,long now,PendingIntent stop,boolean large){
  android.widget.RemoteViews rv=new android.widget.RemoteViews(c.getPackageName(),resource);
  boolean red=phase>=0&&Plan.red(target-now);
  boolean animate=android.animation.ValueAnimator.areAnimatorsEnabled();
  boolean blink=large&&red&&animate;
  rv.setOnClickPendingIntent(R.id.timer_stop,stop);
  rv.setTextViewText(R.id.info,Plan.expandedStage(phase,target-now));
  if(resource==R.layout.countdown){
   rv.setTextViewText(R.id.event_name,(p.getBoolean("fallback",false)?"Stima provvisoria · ":"")+p.getString("title",""));
   rv.setTextViewText(R.id.departure,time(plan.leave));
   rv.setTextViewText(R.id.arrival,time(plan.arrival));
  }else rv.setTextViewText(R.id.times,time(plan.leave)+" → "+time(plan.arrival));
  rv.setViewVisibility(R.id.remaining,blink?8:0);
  rv.setViewVisibility(R.id.flash,blink?0:8);
  int tint=android.graphics.Color.parseColor(Plan.expandedColor(red,target-now,!large&&animate));
  long base=SystemClock.elapsedRealtime()+target-now;
  for(int id:new int[]{R.id.remaining,R.id.bright,R.id.dim}){
   rv.setTextColor(id,id==R.id.dim?0:tint);
   rv.setChronometerCountDown(id,now<target);
   rv.setChronometer(id,base,null,true);
  }
  return rv;
 }
}