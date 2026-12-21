package it.mdovideo.jarvis;
import android.app.Dialog;
import android.content.DialogInterface;
import android.view.*;
import android.widget.*;
import static it.mdovideo.jarvis.Home.*;

final class FluidSheet {
 final Home h;
 String title="",message="",cancel="Annulla",confirm;
 CharSequence[] items;
 DialogInterface.OnClickListener choice,positive,negative;
 DialogInterface.OnCancelListener canceled;
 FluidSheet(Home h){this.h=h;}
 FluidSheet setTitle(String s){title=s;return this;}
 FluidSheet setMessage(String s){message=s;return this;}
 FluidSheet setItems(CharSequence[] s,DialogInterface.OnClickListener c){items=s;choice=c;return this;}
 FluidSheet setOnCancelListener(DialogInterface.OnCancelListener c){canceled=c;return this;}
 FluidSheet setNegativeButton(String s,DialogInterface.OnClickListener c){cancel=s;negative=c;return this;}
 FluidSheet setPositiveButton(String s,DialogInterface.OnClickListener c){confirm=s;positive=c;return this;}
 static void present(Home h,Dialog d,ScrollView content){
  d.setContentView(content);
  Window w=d.getWindow();w.setBackgroundDrawable(h.surface(CARD,26));w.setGravity(Gravity.BOTTOM);
  w.setDimAmount(.58f);d.show();
  w.setLayout(Math.min(h.getResources().getDisplayMetrics().widthPixels-h.dp(20),h.dp(520)),-2);
 }
 void show(){
  Dialog d=new Dialog(h);d.requestWindowFeature(Window.FEATURE_NO_TITLE);
  ScrollView content=new ScrollView(h);LinearLayout body=h.panel(false);content.addView(body);
  body.setPadding(h.dp(18),h.dp(14),h.dp(18),h.dp(20));
  h.text(body,title,22,WHITE,true);
  if(!message.isEmpty())h.text(body,message,15,GRAY,false);
  if(items!=null)for(int i=0;i<items.length;i++){
   int index=i;
   h.chip(body,items[i].toString(),false,()->{d.dismiss();choice.onClick(d,index);});
  }
  d.setOnCancelListener(canceled);
  if(positive!=null)h.chip(body,confirm,true,()->{d.dismiss();positive.onClick(d,DialogInterface.BUTTON_POSITIVE);});
  h.chip(body,cancel,false,()->{if(negative==null)d.cancel();else{d.dismiss();negative.onClick(d,DialogInterface.BUTTON_NEGATIVE);}});
  present(h,d,content);
 }
}