package it.mdovideo.jarvis;
import android.content.*;
import android.widget.*;
import android.view.*;
import java.time.*;
import static it.mdovideo.jarvis.Home.*;

final class Lab {
 final Home h;
 long end,now;
 int base,delta,prep,parking;
 TextView departure,status,summary,shift;
 final java.util.List<Runnable> labels=new java.util.ArrayList<>();
 Lab(Home home){
  h=home;
  SharedPreferences p=Timer.prefs(h);
  now=System.currentTimeMillis()/Plan.MIN*Plan.MIN;
  boolean copy=p.getLong("end",0)>now&&p.getInt("travel",0)>0;
  end=copy?p.getLong("end",0):now+100*Plan.MIN;
  base=copy?p.getInt("travel",0):36;
  prep=copy?p.getInt("prep",0):0;
  parking=Plan.PARKING;
  h.label("Simulatore",28);
  h.text(h.box,copy?"Copia di «"+p.getString("title","")+"»":"Esempio · viaggio in auto",15,MINT,true);
  h.text(h.box,"Solo prova · Nessun avviso, modifica al calendario o richiesta a TomTom.",14,GRAY,false);
  build();
 }
 void build(){
  LinearLayout result=h.card();
  result.setBackground(h.surface(0xff142e29,24));h.mark(h.text(result,"Partenza simulata",18,WHITE,true),R.drawable.fl_go);
  LinearLayout top=h.panel(true);result.addView(top);
  departure=h.text(top,"",36,MINT,true);h.wide(departure);
  shift=h.text(top,"",15,WHITE,true);
  h.divider(result);
  status=h.text(result,"",17,WHITE,true);
  summary=h.text(result,"",15,GRAY,false);
  LinearLayout controls=h.card();
  int range=60;
  slider(controls,"Traffico",-range,120,0,v->delta=v,v->(v>0?"+":"")+v+" min");
  LinearLayout quick=h.panel(true);controls.addView(quick);
  SeekBar change=(SeekBar)controls.getChildAt(1);
  for(int n:new int[]{-10,0,10,30})h.chip(quick,n==0?"Base":n>0?"+"+n:"−10",false,()->change.setProgress(range+n));
  LinearLayout times=h.card();h.mark(h.text(times,"Durate",19,WHITE,true),R.drawable.fl_clock);
  slider(times,"Viaggio base",1,Math.max(180,base),base,v->base=v,v->v+" min");
  slider(times,"Parcheggio",0,60,parking,v->parking=v,v->v+" min");
  slider(times,"Preparazione",0,Math.max(120,prep),prep,v->prep=v,v->v==0?"Auto":v+" min");
  controls=h.card();h.mark(h.text(controls,"Orari",19,WHITE,true),R.drawable.fl_calendar);
  long start=now;
  slider(controls,"Orologio di prova",-120,Math.max(180,(int)Math.min(1440,(end-now)/Plan.MIN+15)),0,v->now=start+v*Plan.MIN,v->Timer.time(now));
  h.chip(controls,"Cambia ora appuntamento",false,()->{
   ZonedDateTime z=Instant.ofEpochMilli(end).atZone(ZoneId.systemDefault());
   new android.app.TimePickerDialog(h,(picker,hour,min)->{
    end=z.withHour(hour).withMinute(min).withSecond(0).toInstant().toEpochMilli();draw();
   },z.getHour(),z.getMinute(),true).show();
  });
  h.chip(h.box,"Ripristina simulazione",false,()->h.go(4));draw();
 }
 void slider(LinearLayout card,String name,int min,int max,int value,java.util.function.IntConsumer set,java.util.function.IntFunction<String> format){
  LinearLayout row=h.panel(true);card.addView(row);h.wide(h.text(row,name,15,WHITE,true));
  TextView val=h.text(row,"",15,MINT,true);
  SeekBar bar=new SeekBar(h);bar.setMax(max-min);bar.setProgress(value-min);bar.setContentDescription(name);
  bar.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));bar.setThumbTintList(android.content.res.ColorStateList.valueOf(MINT));
  card.addView(bar,new LinearLayout.LayoutParams(-1,h.dp(48)));
  labels.add(()->val.setText(format.apply(min+bar.getProgress())));
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int v,boolean user){set.accept(min+v);draw();}
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){}
  });
 }
 void draw(){
  for(Runnable r:labels)r.run();
  int minutes=Plan.adjusted(base,Math.max(1,base+delta)),diff=minutes-base;
  Plan plan=new Plan(end,minutes,prep,parking);
  departure.setText(Timer.time(plan.leave));
  shift.setText(diff>0?diff+" min prima":diff<0?-diff+" min dopo":"Invariata");
  shift.setTextColor(diff>0?RED:MINT);
  long left=(plan.leave-now)/Plan.MIN;
  status.setTextColor(left<=15?RED:WHITE);
  status.setText(left<0?"Partenza superata da "+(-left)+" min":left==0?"Parti ora":now<plan.wake?"Preparazione tra "+((plan.wake-now)/Plan.MIN)+" min":"Parti tra "+left+" min");
  summary.setText("Preparazione "+Timer.time(plan.wake)+" · "+(plan.leave-plan.wake)/Plan.MIN+" min\nViaggio "+minutes+" min · Arrivo "+Timer.time(plan.arrival)+"\nAppuntamento "+h.date(end)+
   (Math.abs(delta)==1?"\nSotto 2 min il timer resta invariato.":base+delta<1?"\nViaggio minimo di 1 minuto.":""));
 }
}