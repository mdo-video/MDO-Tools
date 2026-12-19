package it.mdovideo.jarvis;
import android.content.*;
import android.location.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.Locale;
final class Origin {
 static final String fine="android.permission.ACCESS_FINE_LOCATION", coarse="android.permission.ACCESS_COARSE_LOCATION", bg="android.permission.ACCESS_BACKGROUND_LOCATION";
 static boolean allowed(Context c){return c.checkSelfPermission(fine)==0||c.checkSelfPermission(coarse)==0;}
 static boolean active(Context c){return allowed(c)&&Sync.cfg(c).getBoolean("gps",false);}
 static boolean background(Context c){return Build.VERSION.SDK_INT<29||c.checkSelfPermission(bg)==0;}
 static boolean good(Location l){return l!=null&&l.hasAccuracy()&&Plan.usableFix((SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos())/1000000,l.getAccuracy());}
 static volatile Location last;
 static synchronized String get(Context c,boolean job){
  if(!active(c)||job&&!background(c))return "";
  LocationManager lm=c.getSystemService(LocationManager.class);
  if(lm==null||Build.VERSION.SDK_INT>=28&&!lm.isLocationEnabled())return "";
  Location best=good(last)?last:null;
  CountDownLatch latch=new CountDownLatch(1);
  java.util.concurrent.atomic.AtomicReference<Location> fresh=new java.util.concurrent.atomic.AtomicReference<>();
  LocationListener listener=new LocationListener(){
   public void onLocationChanged(Location l){if(good(l)){fresh.set(l);latch.countDown();}}
   public void onStatusChanged(String p,int s,Bundle b){}
   public void onProviderEnabled(String p){}
   public void onProviderDisabled(String p){}
  };
  boolean waiting=false;
  try{
   for(String provider:new String[]{"gps","network","fused"}){
    try{
     if(!lm.isProviderEnabled(provider))continue;
     Location l=lm.getLastKnownLocation(provider);
     if(good(l)&&(best==null||l.getElapsedRealtimeNanos()>best.getElapsedRealtimeNanos()))best=l;
     if(best==null||SystemClock.elapsedRealtimeNanos()-best.getElapsedRealtimeNanos()>60000000000L){
      lm.requestSingleUpdate(provider,listener,Looper.getMainLooper());waiting=true;
     }
    }catch(RuntimeException ignored){}
   }
   if(waiting&&(best==null||SystemClock.elapsedRealtimeNanos()-best.getElapsedRealtimeNanos()>60000000000L))latch.await(10,TimeUnit.SECONDS);
  }catch(InterruptedException ex){Thread.currentThread().interrupt();}
  finally{try{lm.removeUpdates(listener);}catch(RuntimeException ignored){}}
  if(good(fresh.get()))best=fresh.get();
  if(!good(best)||!active(c))return "";
  last=best;
  return String.format(Locale.US,"%.4f,%.4f",best.getLatitude(),best.getLongitude());
 }
}