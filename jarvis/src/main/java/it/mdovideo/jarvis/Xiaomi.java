package it.mdovideo.jarvis;
import android.app.Notification;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.os.*;
import org.json.JSONObject;

final class Xiaomi {
 private static volatile int access,protocol;
 static boolean allowed(){return access==1&&protocol>=3;}
 private static volatile long checked=-60000;
 static String status(){
  return access==1?"\nXiaomi Focus autorizzato · protocollo "+(protocol>0?String.valueOf(protocol):"non indicato"):access==2?"\nXiaomi Focus non autorizzato · timer standard":access==3?"\nXiaomi Focus non disponibile · timer standard":"";
 }
 static synchronized void check(Context c){
  if(Looper.myLooper()==Looper.getMainLooper())return;
  try{
   try{protocol=android.provider.Settings.System.getInt(c.getContentResolver(),"notification_focus_protocol",0);}catch(Exception unavailable){protocol=0;}
   Bundle args=new Bundle();args.putString("package",c.getPackageName());
   Bundle result=c.getContentResolver().call(Uri.parse("content://miui.statusbar.notification.public"),"canShowFocus",null,args);
   access=result==null||!result.containsKey("canShowFocus")?3:result.getBoolean("canShowFocus")?1:2;
  }catch(Exception e){access=3;}
  checked=SystemClock.elapsedRealtime();
 }
 static void apply(Context c,Notification note,String title,String detail,int phase,long left,boolean urgent){
  if(SystemClock.elapsedRealtime()-checked>=60000)check(c);
  if(access!=1)return;
  try{
   int split=title.lastIndexOf(' ');
   if(split<1)return;
   String label=title.substring(0,split),digits=title.substring(split+1);
   String color=urgent?(Plan.bright(left,android.animation.ValueAnimator.areAnimatorsEnabled())?"#FF515B":"#CD2737"):"#FFFFFF";
   JSONObject a=new JSONObject().put("title",label).put("useHighLight",urgent).put("showHighlightColor",urgent).put("narrowFont",true);
   JSONObject b=new JSONObject().put("title",digits).put("useHighLight",urgent).put("showHighlightColor",urgent).put("narrowFont",true);
   JSONObject big=new JSONObject().put("imageTextInfoLeft",new JSONObject().put("type",1).put("textInfo",a)).put("textInfo",b);
   String key="miui.focus.pic_timer";
   JSONObject small=new JSONObject().put("picInfo",new JSONObject().put("type",1).put("pic",key));
   JSONObject island=new JSONObject().put("islandProperty",1).put("highlightColor",color).put("bigIslandArea",big).put("smallIslandArea",small);
   JSONObject params=new JSONObject().put("protocol",1).put("business","timer").put("updatable",true)
    .put("islandFirstFloat",false).put("enableFloat",false).put("ticker",title).put("tickerPic",key)
    .put("aodTitle",Plan.ambient(phase,left)).put("aodPic",key).put("param_island",island)
    .put("baseInfo",new JSONObject().put("type",2).put("title",title).put("content",detail));
   String data=new JSONObject().put("param_v2",params).toString();
   if(data.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>3072)return;
   Bundle pics=new Bundle();pics.putParcelable(key,Icon.createWithResource(c,R.drawable.jarvis));
   note.extras.putBundle("miui.focus.pics",pics);
   note.extras.putString("miui.focus.param",data);
   if(allowed()&&Sync.cfg(c).getBoolean("focusOnly",false))note.extras.remove("android.requestPromotedOngoing");
  }catch(Exception ignored){/* retain the standard Live Update */}
 }
}