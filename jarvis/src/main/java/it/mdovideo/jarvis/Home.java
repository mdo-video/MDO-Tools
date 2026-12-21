package it.mdovideo.jarvis;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import android.view.*;
import android.graphics.*;
import android.provider.CalendarContract.Instances;
import android.net.Uri;
import android.database.Cursor;
import java.time.*;
import java.util.ArrayList;
public class Home extends Activity {
 static final int MINT=0xff87f1c0,RED=0xffff535c,WHITE=0xfff6f9fa,GRAY=0xffb3bec2,CARD=0xff182123;
 LinearLayout root,box; ScrollView scroll;
 TextView clock,stage,details,chosen;
 ProgressBar progress;
 int tab,request,revision;
 long end;String title="",place="",stamp="";
 EditText origin,travel,prep;
 SharedPreferences routing;
 Sync.Event selected;
 android.animation.ObjectAnimator pulse;
 boolean requested=false;
 final Handler h=new Handler(Looper.getMainLooper());
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 android.graphics.drawable.GradientDrawable bg(int color,int radius){
  android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
 }
 int primary,toolsParent=2;
 android.graphics.drawable.GradientDrawable surface(int fill,int radius){
  android.graphics.drawable.GradientDrawable d=bg(fill,radius);d.setStroke(dp(1),0x1cffffff);return d;
 }
 android.graphics.drawable.Drawable touch(int color,int radius){
  return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33ffffff),surface(color,radius),null);
 }
 android.graphics.drawable.Drawable glyph(int res,int color,int size){
  android.graphics.drawable.Drawable d=getDrawable(res).mutate();d.setTint(color);d.setBounds(0,0,dp(size),dp(size));return d;
 }
 void mark(TextView t,int res){
  t.setCompoundDrawablesRelative(glyph(res,MINT,20),null,null,null);t.setCompoundDrawablePadding(dp(10));
 }
 ImageButton icon(LinearLayout row,int res,String name,Runnable action){
  ImageButton b=new ImageButton(this);b.setImageDrawable(glyph(res,MINT,22));b.setContentDescription(name);
  b.setBackground(touch(0xff172426,24));b.setOnClickListener(v->action.run());row.addView(b,dp(46),dp(46));return b;
 }
 EditText input(){
  EditText e=new EditText(this);e.setTextColor(WHITE);e.setHintTextColor(GRAY);e.setTextSize(16);
  e.setBackground(surface(0xff10191b,16));e.setPadding(dp(14),dp(12),dp(14),dp(12));e.setMinHeight(dp(52));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(5),0,dp(5));e.setLayoutParams(lp);
  e.setOnFocusChangeListener((v,focus)->{android.graphics.drawable.GradientDrawable d=surface(0xff10191b,16);if(focus)d.setStroke(dp(1),MINT);v.setBackground(d);});
  return e;
 }
 void toggle(LinearLayout group,String title,boolean on,Runnable action){
  LinearLayout row=panel(true);group.addView(row);wide(text(row,title,15,WHITE,true));
  agendaSwitch(row,title,on,b->action.run());
 }
 void back(){go(tab==4||tab==5?toolsParent:primary);}
 void navigation(){
  LinearLayout nav=panel(true);nav.setBackground(surface(0xff131d1f,32));nav.setPadding(dp(4),dp(4),dp(4),dp(4));
  root.addView(nav,new LinearLayout.LayoutParams(-1,-2));
  String[] names={"Home","Agenda","Viaggio"};int[] icons={R.drawable.fl_home,R.drawable.fl_calendar,R.drawable.fl_car};
  for(int n=0;n<3;n++){
   int k=n;boolean current=tab==n;
   TextView t=text(nav,names[n],12,current?MINT:GRAY,true);wide(t);
   t.setGravity(Gravity.CENTER);t.setPadding(0,dp(5),0,dp(5));t.setMinHeight(dp(48));t.setSelected(current);
   t.setCompoundDrawables(null,glyph(icons[n],current?MINT:GRAY,20),null,null);t.setCompoundDrawablePadding(dp(2));
   t.setBackground(current?touch(0xff203f36,26):new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x20ffffff),null,bg(WHITE,26)));
   t.setOnClickListener(v->{if(tab==k)scroll.smoothScrollTo(0,0);else go(k);});
  }
 }
 class Pages extends ScrollView {
  float startX,startY;boolean swipe;
  Pages(){super(Home.this);setVerticalScrollBarEnabled(false);}
  public boolean dispatchTouchEvent(MotionEvent e){
   int a=e.getActionMasked();
   if(a==MotionEvent.ACTION_DOWN){startX=e.getX();startY=e.getY();swipe=tab<3&&startX>dp(28)&&startX<getWidth()-dp(28);}
   if(e.getPointerCount()>1||Math.abs(e.getY()-startY)>dp(32))swipe=false;
   if(swipe&&a==MotionEvent.ACTION_UP&&Math.abs(e.getX()-startX)>dp(88)){
    int to=tab+(e.getX()<startX?1:-1);
    if(to>=0&&to<3){
     MotionEvent stop=MotionEvent.obtain(e);stop.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(stop);stop.recycle();
     post(()->{if(scroll==this)go(to);});return true;
    }
   }
   return super.dispatchTouchEvent(e);
  }
 }
 LinearLayout panel(boolean row){
  LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);l.setGravity(Gravity.CENTER_VERTICAL);return l;
 }
 TextView text(LinearLayout parent,String value,int size,int color,boolean bold){
  TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(6),0,dp(6));
  t.setTypeface(Typeface.create(bold&&size<20?"sans-serif-medium":"sans-serif",bold&&size>=20?1:0));t.setFontFeatureSettings("tnum");t.setLineSpacing(0,1.06f);parent.addView(t);return t;
 }
 TextView label(String t,int size){return text(box,t,size,WHITE,size>=20);}
 TextView chip(LinearLayout l,String value,boolean on,Runnable click){
  TextView b=text(l,value,14,on?0xff082019:WHITE,true);
  boolean danger=value.startsWith("Disattiva e rimuovi")||value.startsWith("Dimentica")||value.equals("Rimuovi");
  if(danger)b.setTextColor(0xffffa3a8);
  b.setBackground(touch(danger?0xff40232b:on?MINT:0xff243033,24));b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setPadding(dp(6),dp(4),dp(6),dp(4));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(l.getOrientation()==0?0:-1,-2,l.getOrientation()==0?1:0);lp.setMargins(dp(3),dp(5),dp(3),dp(5));b.setLayoutParams(lp);
  b.setOnClickListener(v->click.run());return b;
 }
 void button(String t,Runnable r){chip(box,t,false,r);}
 LinearLayout card(){
  LinearLayout l=panel(false);l.setBackground(surface(CARD,24));l.setPadding(dp(18),dp(12),dp(18),dp(14));
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,dp(12),0,dp(8));box.addView(l,lp);return l;
 }
 void line(LinearLayout l,String name,String value){
  LinearLayout r=panel(true);l.addView(r);TextView key=text(r,name,14,GRAY,false);wide(key);
  int res=name.startsWith("Partenza")?R.drawable.fl_go:name.startsWith("Viaggio")||name.startsWith("Distanza")?R.drawable.fl_car:name.equals("Origine")?R.drawable.fl_pin:name.equals("Arrivo")?R.drawable.fl_flag:name.equals("Parcheggio")?R.drawable.fl_park:name.equals("Appuntamento")?R.drawable.fl_calendar:R.drawable.fl_clock;
  mark(key,res);TextView val=text(r,value,16,WHITE,true);val.setMaxWidth(dp(156));val.setGravity(Gravity.END);
 }
 EditText field(String hint){
  EditText e=input();e.setInputType(2);e.setHint(hint);e.setTextColor(WHITE);e.setTextSize(16);box.addView(e);return e;
 }
 public void onCreate(Bundle bundle){
  super.onCreate(bundle);
  Creators.migrate(this);routing=Sync.cfg(this);root=panel(false);root.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff102323,0xff090f11,0xff080e10}));
  root.setOnApplyWindowInsetsListener((v,i)->{int pad=Math.max(dp(14),(v.getWidth()-dp(640))/2);v.setPadding(i.getSystemWindowInsetLeft()+pad,i.getSystemWindowInsetTop()+dp(6),i.getSystemWindowInsetRight()+pad,i.getSystemWindowInsetBottom()+dp(6));return i;});
  root.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,j)->{if(c-a!=g-e)v.requestApplyInsets();});
  if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,()->{if(tab>=3)back();else moveTaskToBack(true);});
  setContentView(root);if(bundle!=null){tab=bundle.getInt("page",0);primary=bundle.getInt("primary",0);toolsParent=bundle.getInt("parent",2);}render();
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
 }
 void go(int n){
  int from=tab;if(n!=1)agendaOffset=0;
  if(n<3)primary=n;
  if((n==4||n==5)&&from<4)toolsParent=from;
  tab=n;render();
  if(from!=n&&android.animation.ValueAnimator.areAnimatorsEnabled()){
   box.setTranslationX(dp(16)*(n>from?1:-1));box.setAlpha(.65f);box.animate().translationX(0).alpha(1).setDuration(175).start();
  }
 }
 void render(){
  int savedY=scroll!=null&&scroll.getTag()!=null&&(int)scroll.getTag()==tab&&tab!=1?scroll.getScrollY():0;
  revision++;request++;if(pulse!=null){pulse.cancel();pulse=null;}clock=null;
  root.removeAllViews();LinearLayout bar=panel(true);root.addView(bar,new LinearLayout.LayoutParams(-1,-2));
  bar.setPadding(0,0,0,dp(6));
  if(tab>=3)icon(bar,R.drawable.fl_back,"Indietro",this::back);
  else{ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.jarvis);bar.addView(logo,dp(40),dp(40));}
  TextView heading=text(bar,"InTempo",23,WHITE,true);wide(heading);heading.setPadding(dp(10),0,0,0);
  if(tab!=3)icon(bar,R.drawable.fl_settings,"Impostazioni",()->go(3));
  scroll=new Pages();scroll.setTag(tab);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));box=panel(false);box.setGravity(Gravity.TOP);scroll.addView(box);
  if(tab==0)home();else if(tab==1)agenda();else if(tab==2)trip();else if(tab==4)new Lab(this);else if(tab==5)trafficPage();else options();
  navigation();
  ScrollView page=scroll;if(savedY>0)page.post(()->page.scrollTo(0,savedY));
 }
 String date(long t){return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM · HH:mm",java.util.Locale.ITALIAN));}
 String state(){java.util.Map<String,?> snapshot=new java.util.TreeMap<>(Timer.prefs(this).getAll());snapshot.remove("islandNext");return snapshot.toString()+AuthorMail.prefs(this).getLong("updated",0)+Sync.enabled(this)+routing.getBoolean("ambiguous:"+Timer.prefs(this).getString("event",""),false);}
 long emptyVersion,emptyUntil;
 void explainAgenda(LinearLayout card,TextView message){
  int seq=revision;
  new Thread(()->{
   try{
    java.util.List<Sync.Event> events=Sync.read(this);
    runOnUiThread(()->{
     if(seq!=revision||isDestroyed()||Timer.prefs(this).contains("end"))return;
     if(events.isEmpty()){message.setText("Nessun appuntamento con orario nei prossimi 90 giorni.");return;}
     emptyUntil=events.get(0).at;
     for(Sync.Event e:events)if(e.ok()){
      message.setText(e.title+" · "+date(e.at)+"\nAggiornamento del timer in corso…");return;
     }
     for(Sync.Event e:events)if(e.choice<0&&!e.done&&!e.excluded&&!e.place.isEmpty()){
      message.setText(e.title+" · "+date(e.at)+"\nTimer disattivato per questa data.");
      TextView action=chip(card,"Riattiva in automatico",true,()->{
       if(e.at<=System.currentTimeMillis()||routing.getInt("agenda:"+e.key,0)>=0||
          routing.getBoolean("done"+e.key,false)){render();return;}
       routing.edit().remove("agenda:"+e.key).remove("include"+e.key).apply();
       runSync();render();
      });
      card.removeView(action);card.addView(action,2);return;
     }
     message.setText("Calendario letto · nessun timer programmato. In Agenda trovi il motivo per ogni evento.");
    });
   }catch(Exception ex){runOnUiThread(()->{if(seq==revision)message.setText("Lettura del calendario non riuscita.");});}
  }).start();
 }
 void home(){
  stamp=state();emptyVersion=Sync.agendaVersion.get();emptyUntil=Long.MAX_VALUE;SharedPreferences p=Timer.prefs(this);
  if(!p.contains("end")){
   LinearLayout l=card();text(l,Sync.enabled(this)?"Agenda attiva":"Pianifica la giornata",25,WHITE,true);
   TextView message=text(l,Sync.enabled(this)?"Lettura del calendario…":"Scegli il calendario e imposta la partenza abituale per attivare i prossimi appuntamenti.",16,GRAY,false);
   chip(l,Sync.enabled(this)?"Apri agenda":"Configura InTempo",!Sync.enabled(this),()->go(Sync.enabled(this)?1:3));
   if(Sync.enabled(this))explainAgenda(l,message);
   button("Prova il timer · ultimi 15 minuti",this::demo);return;
  }
  long at=p.getLong("end",0);int minutes=p.getInt("travel",0),phase=p.getInt("phase",0);
  Plan plan=new Plan(at,minutes,p.getInt("prep",0));
  String location=p.getString("place","").split(",",2)[0].trim();
  if(!location.isEmpty()){
   TextView destination=label(location+" · "+Timer.time(at),16);destination.setTextColor(MINT);destination.setGravity(Gravity.CENTER);destination.setSingleLine(true);destination.setEllipsize(android.text.TextUtils.TruncateAt.END);
  }
  stage=label("",15);stage.setLetterSpacing(.15f);stage.setGravity(Gravity.CENTER);stage.setPadding(0,dp(location.isEmpty()?26:5),0,0);
  clock=label("",105);clock.setGravity(Gravity.CENTER);clock.setSingleLine(true);clock.setHorizontallyScrolling(false);clock.setAutoSizeTextTypeUniformWithConfiguration(22,146,1,2);
  clock.setFontFeatureSettings("tnum");clock.setIncludeFontPadding(false);clock.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(134)));
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);box.addView(progress,-1,dp(14));
  if(phase==3||System.currentTimeMillis()>=plan.leadStart()){
   String key="next"+phase+"-"+p.getLong("id",0)+"-3";
   TextView stop=chip(box,"Stop",false,()->send(key));
   stop.setBackground(touch(0xffc51b38,24));stop.setTextColor(Color.WHITE);stop.setTypeface(Typeface.DEFAULT_BOLD);
  }
  LinearLayout l=card();mark(text(l,p.getString("title",""),22,WHITE,true),R.drawable.fl_calendar);text(l,date(at),15,GRAY,false);
  String dest=p.getString("place","");if(!dest.isEmpty())text(l,dest,15,GRAY,false);
  if(!Plan.zip(dest).isEmpty()&&!Plan.town(dest).isEmpty()&&Plan.point(dest).isEmpty())
   text(l,"Posizione indicativa · tempo stimato fino alla località",14,GRAY,false);
  divider(l);
  if(p.contains("source"))line(l,"Origine",p.getString("source",""));
  if(p.getInt("meters",0)>0)line(l,"Distanza stimata",String.format(java.util.Locale.ITALY,"%.1f km",p.getInt("meters",0)/1000.0));
  divider(l);
  line(l,"Preparazione",Timer.time(plan.wake)+" · "+((plan.leave-plan.wake)/Plan.MIN)+" min");line(l,"Partenza",Timer.time(plan.leave));line(l,"Viaggio stimato",minutes+" min");line(l,"Arrivo",Timer.time(plan.arrival));
  if(minutes>0){line(l,"Parcheggio",Plan.PARKING+" min");line(l,"Appuntamento",Timer.time(at));}
  if(phase<3&&p.getBoolean("fallback",false))text(l,dest.isEmpty()?"Luogo assente · viaggio impostato a 0 min":"Stima non confermata · margine provvisorio "+minutes+" min",15,0xffffbf72,true);
  if(p.getString("source","").equals("Manuale")&&!dest.isEmpty()&&!p.getString("event","").isEmpty()&&phase!=3){
   String key=p.getString("event","");
   chip(l,"Ricalcola dal GPS",false,()->{
    if(!Origin.active(this)){enableGps();return;}
    quickRoute(key,dest);
   });
  }
  if(Sync.unresolved(p)){
   String event=p.getString("event","");
   if(!Origin.active(this)&&routing.getString("from","").isEmpty())chip(l,"Calcola dal GPS",true,this::enableGps);
   else{
    boolean ambiguous=routing.getBoolean("ambiguous:"+event,false);
    text(l,ambiguous?"Più indirizzi possibili. Scegli quello corretto.":"Il tempo di viaggio non è ancora confermato.",14,GRAY,false);
    chip(l,ambiguous?"Scegli indirizzo":"Calcola percorso ora",true,()->quickRoute(event,dest));
   }
  }
  if(!dest.isEmpty()){
   if(p.getInt("meters",0)>0){
    String error=p.getString("trafficError","");
    String info=p.contains("trafficAt")?"TomTom · "+Timer.time(p.getLong("trafficAt",0))+" · soglia 2 min":"Stima OSRM senza traffico";
    text(l,info+(error.isEmpty()?"":"\n"+error+" · stima mantenuta"),14,error.isEmpty()?GRAY:0xffffc179,false);
   }
   String target=p.getString("destination",dest);
   chip(l,phase==3?"Naviga con Google Maps":"Percorso in Google Maps",false,()->Depart.launch(this,target,phase==3));
  }
  if(!getSystemService(NotificationManager.class).areNotificationsEnabled())button("Notifiche disattivate · Impostazioni",()->go(3));
  if(!Timer.exact(this))button("Orari approssimativi · Impostazioni",()->go(3));
  if(!Sync.enabled(this))button("Attiva agenda automatica",()->go(3));
  tick();
 }
 void send(String key){sendBroadcast(new Intent(this,Timer.class).setAction(key));}

 void tick(){
  if(clock==null)return;
  SharedPreferences p=Timer.prefs(this);long now=System.currentTimeMillis();int ph=p.getInt("phase",0);
  Plan plan=new Plan(p.getLong("end",0),p.getInt("travel",0),p.getInt("prep",0));
  if(plan.departing(ph,now)&&p.contains("end"))Timer.worker.execute(()->{synchronized(Sync.class){Timer.show(getApplicationContext());}});
  boolean waiting=plan.waiting(ph,now);
  ph=plan.displayPhase(ph,now);
  long target=waiting?plan.wake:plan.target(ph),left=target-now;
  stage.setText(Plan.caption(waiting?-1:ph,left).toUpperCase(java.util.Locale.ITALIAN));
  long sec=(Math.abs(left)+999)/1000;
  clock.setText((left<0?"+":"")+(sec>=3600?sec/3600+":":"")+String.format(java.util.Locale.ITALY,"%02d:%02d",sec/60%60,sec%60));
  boolean urgent=!waiting&&Plan.red(left);int color=urgent?RED:MINT;
  clock.setTextColor(color);clock.setShadowLayer(dp(9),0,0,(color&0xffffff)|0x33000000);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(color));
  long span=ph==4?plan.appointment-plan.arrival:ph==3?plan.arrival-plan.leave:plan.leave-plan.wake;
  progress.setProgress(waiting?0:(int)Math.max(0,Math.min(1000,left*1000/Math.max(1,span))));
  if(urgent&&pulse==null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
   pulse=android.animation.ObjectAnimator.ofFloat(clock,"alpha",1f,0f);pulse.setInterpolator(x->x<.7f?0f:1f);pulse.setDuration(1000);pulse.setRepeatCount(-1);pulse.start();
  }else if(!urgent&&pulse!=null){pulse.cancel();pulse=null;clock.setAlpha(1);}
 }
 void runSync(){
  Context app=getApplicationContext();
  Sync.jobs(app);
  Timer.worker.execute(()->Sync.sync(app,true));
  Sync.pool.execute(()->Sync.refresh(app,false,true));
 }
 void demo(){
  if(Timer.prefs(this).contains("end")){msg("C'è già un appuntamento attivo");return;}
  long now=System.currentTimeMillis();Timer.prefs(this).edit().putLong("id",now).putLong("end",Plan.demoAppointment(now)).putInt("travel",Plan.DEMO_TRAVEL).putInt("prep",Plan.DEMO_PREP).putString("title","Prova InTempo").apply();Timer.show(this);go(0);
 }
 int agendaOffset;
 String agendaStamp="";
 long agendaVersion;
 long agendaNext;
 void wide(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
 TextView link(LinearLayout row,String name,Runnable action){
  TextView v=text(row,name,14,MINT,true);
  v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setMinWidth(dp(48));
  v.setOnClickListener(x->action.run());return v;
 }
 void divider(LinearLayout card){
  View hair=new View(this);hair.setBackgroundColor(0x24ffffff);card.addView(hair,new LinearLayout.LayoutParams(-1,dp(1)));
 }
 Switch agendaSwitch(LinearLayout row,String name,boolean checked,java.util.function.Consumer<Boolean> action){
  Switch sw=new Switch(this);sw.setContentDescription(name);sw.setMinWidth(dp(52));sw.setMinHeight(dp(48));
  sw.setChecked(checked);
  int[][] states={{android.R.attr.state_checked},{}};
  sw.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{0xff39775f,0xff495356}));
  sw.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{MINT,0xffc9cecf}));
  row.addView(sw);sw.setOnCheckedChangeListener((v,on)->action.accept(on));return sw;
 }
 void refreshAgenda(){
  agendaOffset=scroll.getScrollY();go(1);
 }
 void agenda(){
  LinearLayout header=panel(true);box.addView(header);
  wide(text(header,"Agenda",28,WHITE,true));
  icon(header,R.drawable.fl_sync,"Sincronizza agenda",()->{runSync();refreshAgenda();});
  header.getChildAt(1).setContentDescription("Sincronizza agenda");
  if(checkSelfPermission("android.permission.READ_CALENDAR")!=0){button("Consenti accesso al calendario",()->{requested=true;requestPermissions(new String[]{"android.permission.READ_CALENDAR"},2);});return;}
  boolean auto=Sync.enabled(this);
  LinearLayout autoCard=card(),system=panel(true);autoCard.addView(system);
  wide(text(system,auto?"Automatica · "+(routing.getBoolean("gm",true)?"GM Calendar":"Tutti i calendari"):"Automazione disattivata",15,auto?MINT:GRAY,true));
  agendaSwitch(system,"Agenda automatica",auto,on->{routing.edit().putBoolean("auto",on).apply();agendaChanged();});
  if(auto)text(autoCard,AuthorMail.active(this)?"GM Calendar · "+AuthorMail.status(this):"Attivazione automatica per eventi con posizione",13,GRAY,false);
  if(!auto)text(autoCard,"Attiva l’automazione per avviare i timer degli eventi selezionati.",14,GRAY,false);
  agendaVersion=Sync.agendaVersion.get();agendaStamp=state();agendaNext=Long.MAX_VALUE;
  int seq=revision;
  new Thread(()->{
   try{
    java.util.List<Sync.Event> events=Sync.read(this);
    runOnUiThread(()->{
     if(seq!=revision||isDestroyed())return;
     if(events.isEmpty())label("Nessun appuntamento nei prossimi 90 giorni.",16);
     int restore=agendaOffset;agendaOffset=0;
     SharedPreferences active=Timer.prefs(this);
     long until=0,now=System.currentTimeMillis();
     for(Sync.Event e:events){
      boolean current=e.key.equals(active.getString("event",active.getString("manualEvent","")))&&active.getLong("end",0)==e.at;
      boolean included=e.ok();
      boolean running=current&&active.getBoolean("started",false);
      int t=current?active.getInt("travel",0):e.duration(this);
      boolean provisional=current?active.getBoolean("fallback",false):t<0&&!e.place.isEmpty();
      if(t<0)t=e.place.isEmpty()?0:routing.getInt("fallback",60);
      Plan plan=new Plan(e.at,t,current?active.getInt("prep",0):routing.getInt("prep"+e.key,0));
      int phase=current?plan.displayPhase(active.getInt("phase",0),now):0;
      agendaNext=Math.min(agendaNext,e.at);
      if(current&&plan.leadStart()>now)agendaNext=Math.min(agendaNext,plan.leadStart());
      if(current&&plan.wake>now)agendaNext=Math.min(agendaNext,plan.wake);
      if(current&&plan.arrival>now)agendaNext=Math.min(agendaNext,plan.arrival);
      LinearLayout l=card(),top=panel(true);l.addView(top);
      if(current)l.setBackground(surface(0xff162e2a,24));TextView when=text(top,date(e.at),15,included?MINT:GRAY,true);wide(when);mark(when,R.drawable.fl_calendar);
      agendaSwitch(top,"Timer per "+e.title,included,on->toggleEvent(e,on));
      TextView name=text(l,e.title,20,WHITE,true);name.setPadding(0,0,0,dp(2));
      if(!e.place.isEmpty()){
       TextView address=text(l,e.place,14,GRAY,false);address.setMaxLines(2);address.setEllipsize(android.text.TextUtils.TruncateAt.END);
      }
      String status=Plan.agendaStatus(included,e.done,auto,current,running,phase);
      if(e.done&&!e.movedStops.isEmpty())status="Fermato · orario modificato";
      if(!included&&!e.done)status+=" · "+(e.choice<0?"Disattivato per questa data":e.reason);
      if(included&&(auto||current)&&!running){
       status+="\n"+(provisional?"Preparazione stimata":"Preparazione")+" · "+date(plan.wake);
      }
      int tone=!included||!auto&&!current?GRAY:provisional?0xffffc179:MINT;
      TextView stateLabel=text(l,status,14,tone,true);
      stateLabel.setBackground(bg(tone==MINT?0xff183c32:tone==GRAY?0xff273033:0xff403323,14));
      stateLabel.setPadding(dp(10),dp(9),dp(10),dp(9));
      LinearLayout.LayoutParams badge=new LinearLayout.LayoutParams(-1,-2);badge.setMargins(0,dp(6),0,dp(6));stateLabel.setLayoutParams(badge);
      if(e.choice<0&&!e.done&&!e.excluded&&!e.place.isEmpty())
       link(l,"Riattiva in automatico",()->toggleEvent(e,true));
      if(included&&(auto||current)){
       if(current&&!running&&!routing.getBoolean("large",false))
        text(l,plan.lead(now)?"Preavviso in corso":"Preavviso · "+date(plan.leadStart()),13,GRAY,false);
       LinearLayout times=panel(true);l.addView(times);
       timeCell(times,"Partenza",Timer.time(plan.leave));
       timeCell(times,"Viaggio",t+" min");
       timeCell(times,"Arrivo",Timer.time(plan.arrival));
       if(provisional)text(l,"Orari provvisori · percorso da verificare",13,0xffffc179,false);
       if(plan.wake<until)text(l,"Preparazione sovrapposta all’impegno precedente",13,0xffffc179,false);
       until=Math.max(until,e.until);
      }
      divider(l);
      LinearLayout row=panel(true);l.addView(row);
      TextView owner=link(row,Creators.label(e.author)+"  ▾",()->classify(e));wide(owner);owner.setGravity(Gravity.CENTER_VERTICAL);
      owner.setContentDescription("Assegna evento · "+Creators.label(e.author));
      link(row,"Dettagli  ›",()->{selected=e;go(2);});
     }
     if(restore>0)scroll.post(()->{if(seq==revision)scroll.scrollTo(0,restore);});
    });
   }catch(Exception ex){runOnUiThread(()->{if(seq==revision)msg("Calendario non disponibile");});}
  }).start();
 }
 void timeCell(LinearLayout row,String caption,String value){
  LinearLayout col=panel(false);row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
  text(col,caption,13,GRAY,false).setPadding(0,dp(6),0,0);
  text(col,value,17,WHITE,true).setPadding(0,dp(2),0,dp(12));
 }
 void agendaChanged(){
  agendaOffset=scroll.getScrollY();
  runSync();go(1);
 }
 void toggleEvent(Sync.Event e,boolean include){
  if(e.at<=System.currentTimeMillis()){msg("Evento già iniziato");go(1);return;}
  int choice=Plan.timerChoice(include,e.place,e.excluded);
  SharedPreferences.Editor change=e.clearStop(routing.edit()).remove("include"+e.key);
  if(choice==0)change.remove("agenda:"+e.key);else change.putInt("agenda:"+e.key,choice);
  change.apply();
  if(!Sync.enabled(this))msg("Scelta salvata · automazione disattivata");
  agendaChanged();
 }
 void classify(Sync.Event e){
  Dialog sheet=new Dialog(this);
  sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
  ScrollView content=new ScrollView(this);
  LinearLayout body=panel(false);body.setPadding(dp(20),dp(14),dp(20),dp(24));content.addView(body);
  LinearLayout heading=panel(true);body.addView(heading);
  wide(text(heading,"Assegna evento",22,WHITE,true));
  link(heading,"×",sheet::dismiss).setTextSize(26);
  text(body,e.title,18,WHITE,true);
  text(body,e.cal+" · "+date(e.at),14,GRAY,false);
  CheckBox remember=new CheckBox(this);
  remember.setText("Ricorda per questo titolo");remember.setTextColor(WHITE);
  remember.setButtonTintList(android.content.res.ColorStateList.valueOf(MINT));
  remember.setMinHeight(dp(48));if(!e.rule.isEmpty()&&!(AuthorMail.active(this)&&"GM Calendar".equalsIgnoreCase(e.cal)))body.addView(remember);
  String[] codes={"M","G","B","X",""};
  String[] names={"Marco","Gaia","Entrambi","Ignora","Filtro automatico"};
  for(int i=0;i<codes.length;i++){
   String code=codes[i];
   chip(body,names[i],code.equals(e.author),()->{
    sheet.dismiss();applyRule(e,code,remember.isChecked());
   });
  }
  remember.setOnCheckedChangeListener((btn,on)->((TextView)body.getChildAt(body.getChildCount()-1)).setText(on?"Rimuovi regola del titolo":"Filtro automatico"));
  FluidSheet.present(this,sheet,content);
 }
 void applyRule(Sync.Event e,String code,boolean remember){
  SharedPreferences.Editor ed=e.clearStop(routing.edit()).remove("include"+e.key).remove("agenda:"+e.key).remove("single:"+e.key);
  String k=remember?e.rule:"single:"+e.key;
  if(code.isEmpty())ed.remove(k);
  else{
   ed.putString(k,code);
   if(remember)ed.putString("display:"+k,e.cal+" · "+Plan.normalized(e.title));
  }
  if(remember&&code.isEmpty())ed.remove("display:"+k);
  ed.apply();agendaChanged();
 }
 java.util.ArrayList<String> rules(){
  java.util.ArrayList<String> keys=new java.util.ArrayList<>();
  for(String k:routing.getAll().keySet())if(k.startsWith("rule:"))keys.add(k);
  java.util.Collections.sort(keys);return keys;
 }
 void manage(){
  java.util.ArrayList<String> keys=rules();
  if(keys.isEmpty()){msg("In Agenda tocca il nome della persona per ricordare una scelta.");return;}
  String[] items=new String[keys.size()];
  for(int j=0;j<items.length;j++){
   String k=keys.get(j);items[j]=routing.getString("display:"+k,"")+" · "+Creators.label(routing.getString(k,""));
  }
  new FluidSheet(this).setTitle("Regole salvate").setItems(items,(d,i)->{
   String k=keys.get(i);
   new FluidSheet(this).setTitle("Rimuovere questa regola?").setMessage(items[i]).setNegativeButton("Annulla",null)
    .setPositiveButton("Rimuovi",(b,j)->{routing.edit().remove(k).remove("display:"+k).apply();runSync();render();}).show();
  }).show();
 }
 TextView liveStatus;
 void liveSettings(){
  try{startActivity(new Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName()));}
  catch(Exception unavailable){startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName()));}
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(requestCode!=AuthorMail.REQUEST)return;
  if(resultCode!=RESULT_OK||data==null){msg("Collegamento annullato");return;}
  try{AuthorMail.accept(this,com.google.android.gms.auth.api.identity.Identity.getAuthorizationClient(this).getAuthorizationResultFromIntent(data));}
  catch(Exception e){AuthorMail.error(this,e);}
 }
 @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("page",tab);out.putInt("primary",primary);out.putInt("parent",toolsParent);}
 void trafficLinks(){
  LinearLayout row=panel(true);box.addView(row);
  chip(row,"Traffico TomTom",!Traffic.key(this).isEmpty(),()->go(5));chip(row,"Simulatore",false,()->go(4));
 }
 @Override public void onBackPressed(){if(tab>=3)back();else super.onBackPressed();}
 TomTomSetup setup;
 @Override protected void onDestroy(){
  if(setup!=null&&setup.isShowing())setup.dismiss();
  super.onDestroy();
 }
 void trafficPage(){
  label("Traffico TomTom",28);
  LinearLayout l=card();
  boolean active=!Traffic.key(this).isEmpty();
  text(l,active?"Attivo · TomTom Routing":"Da configurare",19,active?MINT:WHITE,true);
  if(!active){
   text(l,"Con l’attivazione TomTom riceve origine, destinazione e ora di partenza.",14,GRAY,false);
   text(l,"Accedi a MyTomTom con l’email e copia la chiave già disponibile. Usa il piano gratuito senza aggiungere una carta.",15,WHITE,false);
   chip(l,"Configura qui",true,()->{
    try{setup=new TomTomSetup(this);setup.show();}
    catch(RuntimeException e){msg("WebView non disponibile. Usa la configurazione manuale.");}
   });
  }
  divider(l);
  line(l,"Controllo traffico","Ogni 3 min");
  line(l,"Soglia di variazione","2 min");
  text(l,"Controlli da 30 minuti prima della preparazione fino alla partenza, quando Android lo consente. Solo per eventi automatici con percorso calcolato.",14,GRAY,false);
  if(!routing.getBoolean("online",false))text(l,"Attiva il GPS o salva la partenza in Viaggio.",15,0xffffc179,true);
  if(active){
   SharedPreferences p=Timer.prefs(this);
   text(l,p.contains("trafficAt")?"Ultima stima · "+date(p.getLong("trafficAt",0)):"In attesa di un percorso idoneo",15,WHITE,true);
   if(!p.getString("trafficError","").isEmpty())text(l,p.getString("trafficError",""),15,RED,true);
   chip(l,"Disattiva e rimuovi chiave",false,()->{Traffic.disable(this);runSync();go(5);});
  }else{
   LinearLayout manual=panel(false);
   chip(l,"Altri metodi di accesso",false,()->manual.setVisibility(manual.getVisibility()==View.GONE?View.VISIBLE:View.GONE));
   l.addView(manual);manual.setVisibility(View.GONE);
   chip(manual,"Apri MyTomTom nel browser",false,()->{
    Intent page=new Intent(Intent.ACTION_VIEW,Uri.parse(TomTomSetup.KEYS));
    Bundle extras=new Bundle();extras.putBinder("android.support.customtabs.extra.SESSION",null);
    page.putExtras(extras);page.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR",CARD);
    try{startActivity(page);}catch(ActivityNotFoundException ex){msg("Scheda web non disponibile");}
   });
   EditText key=input();key.setSingleLine(true);key.setHint("Incolla la chiave TomTom");
   key.setInputType(129);key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);key.setSaveEnabled(false);manual.addView(key);
   TextView result=text(manual,"La chiave resta sul telefono. La verifica usa un percorso di esempio.",14,GRAY,false);
   TextView verify=chip(manual,"Verifica e attiva",true,()->{});
   verify.setOnClickListener(v->{
    String token=key.getText().toString().trim();
    if(token.isEmpty()){key.setError("Inserisci la chiave");return;}
    int seq=revision;verify.setEnabled(false);key.setEnabled(false);result.setText("Verifica in corso…");
    new Thread(()->{
     try{
      Traffic.request(getApplicationContext(),token,"42.46,14.21","42.47,14.20",System.currentTimeMillis());
      runOnUiThread(()->{
       if(seq!=revision||isDestroyed()||isFinishing())return;
       Traffic.settings(this).edit().putString("key",token).apply();key.setText("");runSync();go(5);
      });
     }catch(Exception ex){runOnUiThread(()->{result.setText(Traffic.error(ex));verify.setEnabled(true);key.setEnabled(true);});}
    }).start();
   });
  }
  int used=Traffic.settings(this).getInt("used-"+YearMonth.now(ZoneOffset.UTC),0);
  LinearLayout quota=card();
  text(quota,"Richieste del mese",19,WHITE,true);
  text(quota,used+" / 15.000 su questo dispositivo",15,MINT,true);
  ProgressBar meter=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  meter.setMax(15000);meter.setProgress(used);quota.addView(meter,-1,dp(14));
  text(quota,"InTempo invia a TomTom le coordinate di partenza e arrivo e l’ora di partenza. Se il traffico manca resta l’ultima stima. Maps sceglie il percorso alla partenza.",14,GRAY,false);
  button("Apri simulatore",()->go(4));
 }
 void options(){
  label("Impostazioni",28);trafficLinks();
  LinearLayout people=card();
  mark(text(people,"Riconoscimento eventi",20,WHITE,true),R.drawable.fl_calendar);
  boolean mail=AuthorMail.active(this);
  text(people,AuthorMail.status(this),15,mail?MINT:GRAY,true);
  text(people,"GM Calendar · solo gli eventi creati dal tuo account Google con una posizione. Puoi cambiare la singola data in Agenda. Accesso in sola lettura agli eventi.",14,GRAY,false);
  chip(people,mail?"Aggiorna autori":"Collega Google Calendar",true,()->AuthorMail.connect(this));
  if(mail)chip(people,"Disattiva filtro email",false,()->AuthorMail.disconnect(this));
  if(!mail)text(people,"In Agenda tocca il nome per assegnare un evento. Marco ed Entrambi seguono il filtro posizione. Gaia e Ignora escludono il timer. L’interruttore vale per la singola data. Le scelte restano su questo dispositivo.",15,GRAY,false);
  boolean filter=routing.getBoolean("timeFilter",true);
  if(mail)text(people,"Il filtro orario vale anche per gli eventi creati da te. Puoi includere una singola data in Agenda.",14,GRAY,false);
  toggle(people,"Escludi orari nel titolo",filter,()->{routing.edit().putBoolean("timeFilter",!filter).apply();runSync();render();});
  if(!mail)chip(people,"Regole salvate · "+rules().size(),false,this::manage);
  LinearLayout l=card();
  mark(text(l,"Agenda automatica",20,WHITE,true),R.drawable.fl_clock);
  text(l,"Preparazione in base alla partenza",16,WHITE,true);
  line(l,"04:00 – 07:59","90 min");
  line(l,"08:00 – 14:59","50 min");
  line(l,"15:00 – 03:59","30 min");
  text(l,"Nei prossimi 90 giorni considero gli eventi con orario e posizione. In Agenda puoi fare eccezioni.",15,GRAY,false);
  boolean active=Sync.enabled(this);
  toggle(l,"Automazione",active,()->{
   if(checkSelfPermission("android.permission.READ_CALENDAR")!=0){render();requested=true;requestPermissions(new String[]{"android.permission.READ_CALENDAR"},2);return;}
   routing.edit().putBoolean("auto",!active).apply();runSync();go(3);
  });
  boolean gm=routing.getBoolean("gm",true);
  chip(l,gm?"Solo GM Calendar · cambia":"Tutti i calendari visibili · cambia",false,()->{routing.edit().putBoolean("gm",!gm).apply();runSync();go(3);});
  text(l,"Se la stima manca uso 60 minuti provvisori, oppure 0 per eventi inclusi a mano senza luogo. Avviso sonoro secondo le impostazioni del telefono.",14,GRAY,false);
  chip(l,"Configura partenza e percorsi",false,()->go(2));
  if(Build.VERSION.SDK_INT>=31&&!Timer.exact(this))button("Autorizza orari precisi",()->{
   try{startActivity(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",Uri.parse("package:"+getPackageName())));}catch(Exception e){msg("Verifica Sveglie e promemoria nelle impostazioni.");}
  });
  boolean large=routing.getBoolean("large",false);
  l=card();mark(text(l,"Notifiche",20,WHITE,true),R.drawable.fl_bell);
  LinearLayout modes=panel(true);l.addView(modes);
  chip(modes,"HyperIsland",!large,()->{Timer.mode(this,false);go(3);});
  chip(modes,"Timer grande",large,()->{Timer.mode(this,true);go(3);});
  if(large)text(l,"Timer grande disattiva HyperIsland. Il timer nella Home resta grande in entrambe le modalità.",14,GRAY,false);
  else{
   Timer.worker.execute(()->Xiaomi.check(getApplicationContext()));
   liveStatus=text(l,Timer.status(this)+Xiaomi.status(),14,MINT,false);
   chip(l,Timer.prefs(this).getBoolean("started",false)?"Ripristina HyperIsland":"Prova HyperIsland · 60 s",false,()->{Timer.preview(this);msg("Controlla la barra di stato nella Home del telefono");});
   boolean only=routing.getBoolean("focusOnly",false);
   toggle(l,"Solo Xiaomi Focus",only,()->{
    if(!only&&!Xiaomi.allowed()){render();msg("Serve Xiaomi Focus autorizzato con protocollo 3 o superiore.");return;}
    Sync.cfg(this).edit().putBoolean("focusOnly",!only).apply();
    Timer.mode(this,false);go(3);
   });
   text(l,"Se il timer sparisce, disattiva Solo Xiaomi Focus per ripristinare Live Updates. Usa il pulsante di prova da 60 secondi.",14,GRAY,false);
   chip(l,"Autorizzazioni Live Updates",false,this::liveSettings);
  }
  chip(l,"Notifiche di InTempo",false,()->startActivity(new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE",getPackageName())));
  button("Prova il timer · ultimi 15 minuti",this::demo);
 }
 void trip(){
  label("Viaggio",28);trafficLinks();
  if(selected!=null&&selected.at<=System.currentTimeMillis())selected=null;
  if(selected==null){end=0;place="";button("Scegli evento in Agenda",()->go(1));}
  else{end=selected.at;place=selected.place;title=selected.title;LinearLayout chosenEvent=card();mark(text(chosenEvent,title,20,WHITE,true),R.drawable.fl_calendar);text(chosenEvent,date(end),15,MINT,true);text(chosenEvent,place,15,GRAY,false);}
  travel=input();travel.setInputType(2);travel.setHint("Minuti in auto");configure();
  if(selected==null)return;
  LinearLayout manualTimes=card();mark(text(manualTimes,"Tempi manuali",20,WHITE,true),R.drawable.fl_clock);text(manualTimes,"Viaggio in minuti",14,GRAY,false);manualTimes.addView(travel);text(manualTimes,"Preparazione · da 30 a 90 minuti",14,GRAY,false);prep=input();prep.setInputType(2);prep.setHint("Automatica");manualTimes.addView(prep);
  int minutes=selected.duration(this),pr=routing.getInt("prep"+selected.key,0);
  if(minutes>=0)travel.setText(""+minutes);else if(routing.getBoolean("online",false))route();
  if(pr>0)prep.setText(""+pr);
  if(routing.contains("manual"+selected.key))button("Ripristina viaggio automatico",()->{routing.edit().remove("manual"+selected.key).apply();runSync();go(2);});
  button("Ricalcola percorso",()->{if(routing.getBoolean("online",false))route();else msg("Salva prima la partenza");});
  if(!place.isEmpty())button("Percorso in Google Maps",()->{
   SharedPreferences active=Timer.prefs(this);
   boolean same=selected.key.equals(active.getString("event",active.getString("manualEvent","")))&&place.equals(active.getString("place",""));
   String target=same?active.getString("destination",place):routing.getString("pin:"+selected.cache(this),place);
   Depart.launch(this,target,false);
  });
  chip(box,"Salva e includi",true,()->{
   try{
    int t=Integer.parseInt(travel.getText().toString()),m=prep.length()==0?0:Integer.parseInt(prep.getText().toString());
    if(t<0||t>1440||m!=0&&(m<30||m>90)||end<=System.currentTimeMillis())throw new IllegalArgumentException();
    String key=selected.key;
    selected.clearStop(routing.edit()).remove("include"+key).putInt("manual"+key,t).putInt("prep"+key,m).putInt("agenda:"+key,1).putBoolean("done"+key,false).apply();
    if(Sync.enabled(this)){Context app=getApplicationContext();Timer.worker.execute(()->Sync.sync(app));runSync();}
    else{
     Timer.stop(this);Timer.prefs(this).edit().putString("manualEvent",key).putLong("id",System.currentTimeMillis()).putLong("end",end).putInt("travel",t).putInt("prep",m).putString("title",title).putString("place",place).apply();
     Timer.show(this);
    }
    go(0);
   }catch(Exception e){msg("Verifica evento e minuti");}
  });
 }
 final Runnable update=new Runnable(){public void run(){
  if(tab==3&&liveStatus!=null&&liveStatus.isAttachedToWindow())liveStatus.setText(Timer.status(Home.this)+Xiaomi.status());
  if(tab==1&&checkSelfPermission("android.permission.READ_CALENDAR")==0&&
     (agendaVersion!=Sync.agendaVersion.get()||!agendaStamp.equals(state())||System.currentTimeMillis()>=agendaNext))refreshAgenda();
  if(tab==0){if(!state().equals(stamp)||clock==null&&(emptyVersion!=Sync.agendaVersion.get()||System.currentTimeMillis()>=emptyUntil))render();else tick();}
  h.postDelayed(this,1000);
 }};
 public void onResume(){super.onResume();Sync.visible=true;Sync.agendaVersion.incrementAndGet();Depart.foreground=new java.lang.ref.WeakReference<>(this);runSync();update.run();}
 public void onPause(){Sync.visible=false;if(Depart.foreground.get()==this)Depart.foreground.clear();h.removeCallbacks(update);super.onPause();}
 public void onRequestPermissionsResult(int code,String[] perms,int[] result){
  super.onRequestPermissionsResult(code,perms,result);
  if(code==71||code==72){if(code==71&&Origin.allowed(this))routing.edit().putBoolean("gps",true).putBoolean("online",true).apply();runSync();render();return;}
  if(code==2&&result.length>0&&result[0]==0){if(requested)routing.edit().putBoolean("auto",true).apply();runSync();render();}
  requested=false;
 }
 void msg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void enableGps(){
  new FluidSheet(this).setTitle("Partenza dalla posizione attuale")
   .setMessage("InTempo usa una posizione puntuale per stimare il viaggio e invia le coordinate a OSRM di FOSSGIS, che registra le richieste. Se il GPS manca, usa la partenza salvata. Puoi consentire separatamente la posizione in background.")
   .setNegativeButton("Annulla",null).setPositiveButton("Attiva",(d,i)->{
    if(!Origin.allowed(this))requestPermissions(new String[]{Origin.fine,Origin.coarse},71);
    else{routing.edit().putBoolean("gps",true).putBoolean("online",true).apply();runSync();render();}
   }).show();
 }
 void configure(){
  LinearLayout gpsCard=card();
  mark(text(gpsCard,"Punto di partenza",20,WHITE,true),R.drawable.fl_pin);
  text(gpsCard,Origin.active(this)?Origin.background(this)?"GPS anche in background":"GPS con app aperta":"Usa la posizione del telefono per calcolare il viaggio.",14,GRAY,false);
  toggle(gpsCard,"Usa il GPS",Origin.active(this),()->{
   if(!Origin.active(this)){render();enableGps();return;}
   routing.edit().putBoolean("gps",false).putBoolean("online",!routing.getString("from","").isEmpty()).apply();Origin.last=null;runSync();render();
  });
  if(Origin.active(this)&&!Origin.background(this))chip(gpsCard,"Posizione → Consenti sempre",false,()->{
   if(Build.VERSION.SDK_INT==29)requestPermissions(new String[]{Origin.bg},72);
   else startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS",Uri.parse("package:"+getPackageName())));
  });
  routing=getSharedPreferences("routing",0);
  LinearLayout saved=card();mark(text(saved,"Partenza abituale",20,WHITE,true),R.drawable.fl_home);
  origin=input();origin.setHint("Via, civico e città");origin.setSingleLine();
  origin.setText(routing.getString("from",""));saved.addView(origin);
  origin.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void onTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(android.text.Editable s){request++;travel.setText("");details.setText("Salva la nuova partenza per ricalcolare.");}
  });
  chip(saved,"Salva e attiva la stima",true,()->{
   String from=origin.getText().toString().trim();
   if(from.isEmpty()){msg("Inserisci la partenza");return;}
   new FluidSheet(this).setTitle("Calcolo automatico in auto")
    .setMessage("La partenza resta sul dispositivo. Anche in background per gli eventi inclusi, Android cerca gli indirizzi e invia le due coordinate al servizio OSRM di FOSSGIS, che registra le richieste. Puoi disattivare il calcolo cancellando la partenza salvata.")
    .setNegativeButton("Annulla",null).setPositiveButton("Attiva",(d,i)->{routing.edit().putString("from",from).putBoolean("online",true).apply();route();runSync();}).show();
  });
  chip(saved,"Dimentica partenza",false,()->{SharedPreferences.Editor editor=routing.edit().remove("from").putBoolean("online",Origin.active(this));for(String k:routing.getAll().keySet())if(k.startsWith("start:route:")||k.startsWith("pin:route:")||k.startsWith("retry2:route:")||k.startsWith("route:")||k.startsWith("retryroute:")||k.startsWith("metersroute:"))editor.remove(k);editor.apply();runSync();origin.setText("");details.setText("Indirizzo rimosso");});
  details=label("",15);details.setTextColor(0xff84e4cf);
  label("OSRM · © OpenStreetMap contributors · https://www.openstreetmap.org/copyright",12).setAutoLinkMask(1);
 }
 boolean current(int id){return !isDestroyed()&&!isFinishing()&&request==id;}
 void resolve(int id,String kind,String query,java.util.function.Consumer<android.location.Address> done){
  new Thread(()->{
   try{
    java.util.List<android.location.Address> list=Route.resolve(getApplicationContext(),query);
    runOnUiThread(()->{
     if(!current(id))return;
     if(Sync.samePlace(list)){done.accept(list.get(0));return;}
     String[] lines=new String[list.size()];
     for(int j=0;j<lines.length;j++)lines[j]=list.get(j).getAddressLine(0)+"\n"+Route.pin(list.get(j));
     new FluidSheet(this).setTitle(kind+" · scegli indirizzo").setItems(lines,(d,k)->{if(current(id))done.accept(list.get(k));}).setOnCancelListener(d->fail(id)).show();
    });
   }catch(Exception e){runOnUiThread(()->fail(id));}
  }).start();
 }
 void fail(int id){if(current(id)&&tab==0){msg("Percorso non disponibile. Controlla GPS, rete e indirizzo.");return;}if(current(id))details.setText("Percorso non disponibile. Controlla gli indirizzi o inserisci i minuti.");}
 void quickRoute(String event,String dest){
  int id=++request;
  Context app=getApplicationContext();
  boolean wasManual=routing.contains("manual"+event);
  msg("Calcolo percorso…");
  Sync.pool.execute(()->{
   String gps=Origin.get(app,false),home=routing.getString("from","");
   String from=gps.isEmpty()?home:gps;
   runOnUiThread(()->{
    if(!current(id))return;
    if(wasManual&&gps.isEmpty()){msg("GPS non disponibile. Mantengo i minuti manuali.");return;}
    if(from.isEmpty()){msg("Posizione non disponibile. Controlla il GPS.");return;}
    resolve(id,"Partenza",from,a->resolve(id,"Destinazione",dest,b->Sync.pool.execute(()->{
     try{
      if(!routing.getBoolean("online",false)||(!gps.isEmpty()&&!Origin.active(app)))return;
      double[] result=Route.estimate(a,b);
      synchronized(Sync.class){
       SharedPreferences plan=Timer.prefs(app);
       if(!event.equals(plan.getString("event",""))||!dest.equals(plan.getString("place",""))||
        plan.getInt("phase",0)==3&&!Sync.unresolved(plan)||wasManual!=routing.contains("manual"+event)||!routing.getBoolean("online",false)||
        (gps.isEmpty()?!home.equals(routing.getString("from","")):!Origin.active(app)))return;
       if(!gps.isEmpty()&&!gps.equals(Sync.fix)){Sync.fix=gps;Sync.generation=System.currentTimeMillis();}
       String cache=gps.isEmpty()?"route:"+home+"\n"+dest:"live:"+event+"@"+Sync.generation+"@"+dest;
       routing.edit().remove("manual"+event).remove("ambiguous:"+event).putString("start:"+cache,Route.pin(a)).putString("pin:"+cache,Route.pin(b)).putInt(cache,(int)result[0])
        .putInt("meters"+cache,(int)Math.round(result[1]*1000)).apply();
       Traffic.reset(plan.edit()).putString("routeOrigin",Route.pin(a)).putString("destination",Route.pin(b)).putInt("travel",(int)result[0]).putInt("meters",(int)Math.round(result[1]*1000))
         .putString("source",gps.isEmpty()?"Indirizzo salvato":"GPS").putBoolean("fallback",false).putInt("phase",0).apply();
       Timer.show(app);
      }
     }catch(Exception ex){runOnUiThread(()->fail(id));}
    })));
   });
  });
 }
 void route(){
  int id=++request;travel.setText("");
  String from=routing.getString("from","");
  if(end==0){details.setText("Partenza salvata. Scegli un evento.");return;}
  if(place.trim().isEmpty()){details.setText("Evento senza luogo. Indica i minuti, anche 0.");return;}
  if(Origin.active(this)){
   details.setText("Cerco posizione…");
   new Thread(()->{String gps=Origin.get(getApplicationContext(),false);runOnUiThread(()->{
    if(!current(id))return;
    if(!gps.isEmpty()&&Origin.active(this))calculate(id,gps,true);
    else if(!from.isEmpty())calculate(id,from,false);else fail(id);
   });}).start();return;
  }
  calculate(id,from,false);
 }
 void calculate(int id,String from,boolean gps){
  if(from.isEmpty()||!gps&&!from.equals(origin.getText().toString().trim())){details.setText("Salva la partenza per calcolare il viaggio.");return;}
  details.setText("Calcolo del percorso in auto…");
  resolve(id,"Partenza",from,a->resolve(id,"Destinazione",place.trim(),b->new Thread(()->{
   try{
    double[] result=Route.estimate(a,b);
    runOnUiThread(()->{
     if(!current(id))return;
     if(tab==2&&travel.length()==0)travel.setText(String.valueOf((int)result[0]));
     details.setText((gps?"GPS":a.getAddressLine(0))+" → "+b.getAddressLine(0)+String.format(java.util.Locale.ITALY,"\n%.1f km · %.0f min in auto · senza traffico live",result[1],result[0]));
    });
   }catch(Exception e){runOnUiThread(()->fail(id));}
  }).start()));
 }
}
