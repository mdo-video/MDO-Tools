package it.mdovideo.jarvis;
import android.app.*;
import android.content.*;
import android.os.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

public class Timer extends BroadcastReceiver {
 static final String[] buttons={"Sveglio","Pronto","Partito","Arrivato"};
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("plan",0);}
 static String time(long t){return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));}
 static PendingIntent action(Context c,String key){
  return PendingIntent.getBroadcast(c,0,new Intent(c,Timer.class).setAction(key),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 static boolean exact(Context c){return Build.VERSION.SDK_INT<31||c.getSystemService(AlarmManager.class).canScheduleExactAlarms();}
 public void onReceive(Context c,Intent i){
  String key=i.getAction();
  SharedPreferences p=prefs(c);
  if(key!=null&&key.startsWith("next")){
   int phase=p.getInt("phase",0);
   if(!key.startsWith("next"+phase+"-"+p.getLong("id",0)+"-"))return;
   if(phase==3){stop(c);return;}
   p.edit().putInt("phase",1+Integer.parseInt(key.substring(key.lastIndexOf("-")+1))).apply();
  }
  show(c);
 }
 static void stop(Context c){
  prefs(c).edit().clear().apply();
  c.getSystemService(AlarmManager.class).cancel(action(c,"tick"));
  c.getSystemService(NotificationManager.class).cancel(10);
 }
 static void show(Context c){
  SharedPreferences p=prefs(c);
  if(!p.contains("end"))return;
  Plan plan=new Plan(p.getLong("end",0),p.getInt("travel",0),p.getInt("prep",0));
  long now=System.currentTimeMillis();
  int phase=p.getInt("phase",0);
  if(now>=plan.arrival){stop(c);return;}
  AlarmManager am=c.getSystemService(AlarmManager.class);
  PendingIntent tick=action(c,"tick");
  am.cancel(tick);
  long next=phase==0&&now<plan.wake?plan.wake:phase<3&&now<plan.leave?plan.leave:plan.arrival;
  try{
   if(exact(c))am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);
   else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);
  }catch(SecurityException ex){am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,tick);}
  if(now<plan.wake&&phase==0)return;
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("trip","Preparazione e viaggio",NotificationManager.IMPORTANCE_HIGH));
  long target=plan.target(phase);
  boolean late=now>=target;
  String title=phase==3?"In viaggio · arrivo "+time(plan.arrival):late?"È ora di partire":phase==0?"È ora di prepararti":phase==1?"Preparazione":"Pronto · partenza "+time(plan.leave);
  String detail=p.getString("title","")+" · "+(phase==3?"Appuntamento "+time(plan.arrival):"Partenza "+time(plan.leave)+" · Arrivo "+time(plan.arrival));
  Notification.Builder b=new Notification.Builder(c,"trip").setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
   .setContentTitle(title).setContentText(detail).setOngoing(true).setVisibility(Notification.VISIBILITY_PRIVATE)
   .setContentIntent(PendingIntent.getActivity(c,1,new Intent(c,Home.class),PendingIntent.FLAG_IMMUTABLE))
   .setWhen(target).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(!late)
   .setOnlyAlertOnce(!late&&phase>0);
  for(int j=phase;j<4;j++){
   if(j==3&&phase!=3)break;

   b.addAction(0,buttons[j],action(c,"next"+phase+"-"+p.getLong("id",0)+"-"+j));
  }
  if(Build.VERSION.SDK_INT>=36){Bundle extras=new Bundle();extras.putBoolean(Notification.EXTRA_REQUEST_PROMOTED_ONGOING,true);b.addExtras(extras);}
  nm.notify(10,b.build());
 }
}