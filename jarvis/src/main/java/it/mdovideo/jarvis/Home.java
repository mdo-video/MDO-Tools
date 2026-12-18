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
 TextView details; EditText origin; int request;
 SharedPreferences routing;
 void configure(){
  routing=getSharedPreferences("routing",0);
  origin=new EditText(this);origin.setHint("Partenza abituale · via, civico e città");origin.setSingleLine();
  origin.setText(routing.getString("from",""));box.addView(origin);
  origin.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int b,int c){}
   public void onTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(android.text.Editable s){request++;travel.setText("");details.setText("Salva la nuova partenza per ricalcolare.");}
  });
  button("Salva partenza e attiva stima auto",()->{
   String from=origin.getText().toString().trim();
   if(from.isEmpty()){msg("Inserisci la partenza");return;}
   new AlertDialog.Builder(this).setTitle("Calcolo automatico in auto")
    .setMessage("La partenza resta sul dispositivo. Per ogni evento scelto Android cerca gli indirizzi e invia le due coordinate al servizio OSRM di FOSSGIS, che registra le richieste. Puoi disattivare il calcolo cancellando la partenza salvata.")
    .setNegativeButton("Annulla",null).setPositiveButton("Attiva",(d,i)->{routing.edit().putString("from",from).apply();route();}).show();
  });
  button("Dimentica partenza",()->{routing.edit().clear().apply();origin.setText("");details.setText("Stima automatica disattivata");});
  details=label("",15);details.setTextColor(0xff84e4cf);
  label("OSRM · © OpenStreetMap contributors · www.openstreetmap.org/copyright",12);
 }
 boolean current(int id){return !isDestroyed()&&!isFinishing()&&request==id;}
 void resolve(int id,String kind,String query,java.util.function.Consumer<android.location.Address> done){
  new Thread(()->{
   try{
    java.util.List<android.location.Address> list=Route.resolve(getApplicationContext(),query);
    runOnUiThread(()->{
     if(!current(id))return;
     if(list.size()==1){done.accept(list.get(0));return;}
     String[] lines=new String[list.size()];
     for(int j=0;j<lines.length;j++)lines[j]=list.get(j).getAddressLine(0);
     new AlertDialog.Builder(this).setTitle(kind+" · scegli indirizzo").setItems(lines,(d,k)->{if(current(id))done.accept(list.get(k));}).setOnCancelListener(d->fail(id)).show();
    });
   }catch(Exception e){runOnUiThread(()->fail(id));}
  }).start();
 }
 void fail(int id){if(current(id))details.setText("Percorso non disponibile. Controlla gli indirizzi o inserisci i minuti.");}
 void route(){
  int id=++request;travel.setText("");
  String from=routing.getString("from","");
  if(end==0){details.setText("Partenza salvata. Scegli un evento.");return;}
  if(place.trim().isEmpty()){details.setText("Evento senza luogo. Indica i minuti, anche 0.");return;}
  if(from.isEmpty()||!from.equals(origin.getText().toString().trim())){details.setText("Salva la partenza per calcolare il viaggio.");return;}
  details.setText("Calcolo del percorso in auto…");
  resolve(id,"Partenza",from,a->resolve(id,"Destinazione",place.trim(),b->new Thread(()->{
   try{
    double[] result=Route.estimate(a,b);
    runOnUiThread(()->{
     if(!current(id))return;
     if(travel.length()==0)travel.setText(String.valueOf((int)result[0]));
     details.setText(a.getAddressLine(0)+" → "+b.getAddressLine(0)+String.format(java.util.Locale.ITALY,"\n%.1f km · %.0f min in auto · senza traffico live",result[1],result[0]));
    });
   }catch(Exception e){runOnUiThread(()->fail(id));}
  }).start()));
 }
 LinearLayout box; TextView status,chosen; Chronometer clock; EditText travel,prep;
 long end;String title="",place="";
 int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
 TextView label(String t,int size){
  TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setPadding(0,dp(9),0,dp(9));box.addView(v);return v;
 }
 void button(String t,Runnable r){
  Button b=new Button(this);b.setText(t);b.setAllCaps(false);b.setOnClickListener(v->r.run());box.addView(b);
 }
 EditText field(String hint){
  EditText e=new EditText(this);e.setInputType(2);e.setHint(hint);box.addView(e);return e;
 }
 public void onCreate(Bundle b){
  super.onCreate(b);
  ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xff101419);
  box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(22),dp(48),dp(22),dp(52));scroll.addView(box);setContentView(scroll);
  label("MDO    /    JARVIS",14).setTextColor(0xff84e4cf);
  status=label("",22);
  clock=new Chronometer(this);clock.setTextSize(34);clock.setTextColor(0xff84e4cf);box.addView(clock);
  button("Prova ora · 40 min + 1 ora",()->confirm(System.currentTimeMillis()+100*60000L,60,40,"Prova Jarvis",""));
  label("Pianifica un appuntamento",20);
  button("Scegli dal calendario",this::events);
  chosen=label("Seleziona un evento nei prossimi 30 giorni.",16);
  button("Controlla il percorso in Maps",()->maps(place));
  travel=field("Minuti di viaggio · automatici o manuali");configure();prep=field("Preparazione 40–90 min · vuoto per auto");
  button("Calcola gli orari",()->{
   try{
    int t=Integer.parseInt(travel.getText().toString()),m=prep.length()==0?0:Integer.parseInt(prep.getText().toString());
    if(t>1440||t<0||m!=0&&(m<40||m>90)||end<=System.currentTimeMillis())throw new IllegalArgumentException();
    confirm(end,t,m,title,place);
   }catch(IllegalArgumentException ex){msg("Scegli un evento futuro e verifica i minuti.");}
  });
  button("Percorso attivo",()->maps(Timer.prefs(this).getString("place","")));
  button("Annulla promemoria",()->{Timer.stop(this);refresh();});
  if(Build.VERSION.SDK_INT>=31)button("Autorizza orari precisi",()->{
   try{startActivity(new Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",Uri.parse("package:"+getPackageName())));}catch(Exception e){msg("Verifica Sveglie e promemoria nelle impostazioni.");}
  });
  label("Avviso sonoro secondo le impostazioni delle notifiche. Non sostituisce la sveglia. Un evento alla volta, senza sincronizzazione delle modifiche successive.",14);
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
 }
 void msg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void maps(String where){
  if(where.isEmpty()){msg("Indirizzo assente");return;}
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination="+Uri.encode(where))));}catch(Exception e){msg("Maps non disponibile");}
 }
 final Handler handler=new Handler(Looper.getMainLooper());
 final Runnable update=new Runnable(){public void run(){refresh();handler.postDelayed(this,5000);}};
 public void onResume(){super.onResume();update.run();}
 public void onPause(){handler.removeCallbacks(update);super.onPause();}
 void refresh(){
  SharedPreferences p=Timer.prefs(this);
  clock.stop();clock.setVisibility(View.GONE);
  long now=System.currentTimeMillis(),at=p.getLong("end",0);
  if(at>now){
   Plan plan=new Plan(at,p.getInt("travel",0),p.getInt("prep",0));
   int phase=p.getInt("phase",0);
   long target=now<plan.wake&&phase==0?plan.wake:plan.target(phase);
   clock.setBase(SystemClock.elapsedRealtime()+target-now);
   clock.setCountDown(target>now);clock.setVisibility(View.VISIBLE);clock.start();
   String stage=phase==3?"Arrivo":target==plan.wake?"Inizio preparazione":target<=now?"Ritardo sulla partenza":"Partenza";
   status.setText(p.getString("title","")+"\n"+stage+" · "+Timer.time(target)+(Timer.exact(this)?"":"\nOrari approssimativi"));
   return;
  }
  if(p.contains("end"))Timer.stop(this);
  status.setText((p.contains("end")?p.getString("title","")+" · "+Timer.time(p.getLong("end",0)):"Nessun avviso attivo")+(Timer.exact(this)?"":"\nOrari approssimativi"));
 }
 void confirm(long at,int t,int m,String name,String where){
  if(!getSystemService(NotificationManager.class).areNotificationsEnabled()){msg("Abilita le notifiche di Jarvis");return;}
  Plan a=new Plan(at,t,m);
  String info="Viaggio "+t+" min\nInizio "+Timer.time(a.wake)+"\nPartenza "+Timer.time(a.leave)+"\nArrivo "+Timer.time(at)+"\n\nSostituisce l’eventuale avviso attivo.";
  new AlertDialog.Builder(this).setTitle(name).setMessage(info).setNegativeButton("Annulla",null).setPositiveButton("Attiva",(d,w)->{
   Timer.stop(this);
   Timer.prefs(this).edit().putLong("id",System.currentTimeMillis()).putLong("end",at).putInt("travel",t).putInt("prep",m).putString("title",name).putString("place",where).apply();
   Timer.show(this);refresh();
  }).show();
 }
 public void onRequestPermissionsResult(int code,String[] perms,int[] result){
  super.onRequestPermissionsResult(code,perms,result);
  if(code==2&&result.length>0&&result[0]==0)events();
 }
 void events(){
  if(checkSelfPermission("android.permission.READ_CALENDAR")!=0){requestPermissions(new String[]{"android.permission.READ_CALENDAR"},2);return;}
  long now=System.currentTimeMillis();
  ArrayList<String> names=new ArrayList<>(),locations=new ArrayList<>();ArrayList<Long> times=new ArrayList<>();
  try(Cursor c=Instances.query(getContentResolver(),new String[]{Instances.TITLE,Instances.EVENT_LOCATION,Instances.BEGIN,Instances.ALL_DAY,Instances.CALENDAR_DISPLAY_NAME},now,now+30L*86400000)){
   while(c!=null&&c.moveToNext()){
    long at=c.getLong(2);if(at<=now||c.getInt(3)!=0)continue;
    String n=c.isNull(0)?"Evento":c.getString(0);
    String date=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM HH:mm"));
    names.add(date+" · "+n+"\n"+c.getString(4)+(n.matches(".*[0-9]{1,2}[:.][0-9]{2}.*")?" · forse Gaia":""));
    times.add(at);locations.add(c.isNull(1)?"":c.getString(1));
   }
  }catch(Exception e){msg("Calendario non disponibile");return;}
  if(names.isEmpty()){msg("Nessun evento con orario");return;}
  new AlertDialog.Builder(this).setTitle("Prossimi appuntamenti").setItems(names.toArray(new String[0]),(d,i)->{
   end=times.get(i);title=names.get(i).split("\n")[0];place=locations.get(i);chosen.setText(names.get(i)+"\n"+place);route();
  }).show();
 }
}