package it.mdovideo.jarvis;
import java.time.*;
class Plan {
 static String folded(String text){
  return java.text.Normalizer.normalize(text==null?"":text,java.text.Normalizer.Form.NFD)
   .replaceAll("\\p{M}+","").toLowerCase(java.util.Locale.ITALY)
   .replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
 }
 static String zip(String query){
  java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\b\\d{5}\\b").matcher(query);
  return m.find()?m.group():"";
 }
 static String town(String query){
  String t=folded(query).replaceFirst(" (italia|italy)$","");
  String cap=zip(t);
  if(!cap.isEmpty()){
   int i=t.indexOf(cap);
   String prefix=t.substring(0,i).trim();
   t=t.substring(i+5).trim().replaceFirst(" [a-z]{2}$","");
   if(!prefix.isEmpty()&&!prefix.equals(t))return "";
  }
  if(t.matches(".*\\d.*")||t.matches("^(via|viale|piazza|strada|corso|vicolo|contrada|largo)\\b.*"))return "";
  return t;
 }
 static String point(String input){
  String q=input.trim();
  if(q.startsWith("geo:")&&!q.contains("?q="))q=q.substring(4).split("[?;]",2)[0];
  else if(q.startsWith("https://")||q.startsWith("geo:")){
   java.util.regex.Matcher param=java.util.regex.Pattern.compile("[?&](?:destination|query|q)=([^&#]+)").matcher(q);
   if(!param.find())return "";
   q=param.group(1).replaceAll("(?i)%2c",",").replace("%20"," ");
  }
  if(!q.matches("[+-]?\\d{1,3}(?:\\.\\d+)?\\s*,\\s*[+-]?\\d{1,3}(?:\\.\\d+)?"))return "";
  String[] pair=q.split(",");
  double lat=Double.parseDouble(pair[0]),lon=Double.parseDouble(pair[1]);
  return Math.abs(lat)<=90&&Math.abs(lon)<=180?lat+","+lon:"";
 }
 // Only the destination and travel mode go to Maps. Maps chooses the route.
 static String mapsLink(String destination,boolean navigate,boolean nativeApp){
  String point=point(destination);
  String value=point.isEmpty()?destination.trim():point;
  if(value.isEmpty())return "";
  String encoded;
  try{encoded=java.net.URLEncoder.encode(value,"UTF-8").replace("+","%20");}
  catch(java.io.UnsupportedEncodingException impossible){throw new AssertionError(impossible);}
  if(navigate&&nativeApp)return "google.navigation:q="+encoded+"&mode=d";
  return "https://www.google.com/maps/dir/?api=1&travelmode=driving&destination="+encoded+
    (navigate?"&dir_action=navigate":"");
 }
 static final long MIN=60000L;
 static final int PARKING=15;
 static final int DEMO_PREP=15,DEMO_TRAVEL=15;
 static long demoAppointment(long start){return start+(DEMO_PREP+DEMO_TRAVEL+PARKING)*MIN;}
 final long appointment,arrival,leave,wake;
 int displayPhase(int phase,long now){return phase==3&&arrival<appointment&&now>=arrival?4:phase;}
 Plan(long end,int travel,int prep){
  this(end,travel,prep,PARKING);
 }
 static int adjusted(int previous,int suggested){return Math.abs(previous-suggested)>=2?suggested:previous;}
 Plan(long end,int travel,int prep,int parking){
  appointment=end; arrival=end-(travel>0?parking*MIN:0); leave=arrival-travel*MIN;
  int hour=Instant.ofEpochMilli(leave).atZone(ZoneId.systemDefault()).getHour();
  // Select by local departure time, including the night interval across midnight.
  int automatic=hour<4||hour>=15?30:hour<8?90:50;
  wake=leave-(prep==0?automatic:prep)*MIN;
 }
 long leadStart(){return wake-30*MIN;}
 boolean waiting(int phase,long now){return phase!=3&&now<wake;}
 boolean lead(long now){return now>=leadStart()&&now<wake;}
 static boolean usableFix(long age,float accuracy){return age>=0&&age<=10*MIN&&accuracy>0&&accuracy<=500;}
 static String ref(long at,String title){return Long.toString(at/60000,36)+"."+Integer.toUnsignedString(title.trim().hashCode(),36);}
 static String mailRole(String account,String email){
  if(email==null||email.indexOf('@')<1||email.endsWith("@group.calendar.google.com"))return "?";
  return email.trim().equalsIgnoreCase(account.trim())?"M":"O";
 }
 static boolean timeGuard(String title,boolean enabled,String single){return enabled&&single.isEmpty()&&gaia(title);}
 static boolean excluded(String title,String author){return "O".equals(author)||"?".equals(author)||"G".equals(author)||"X".equals(author)||author.isEmpty()&&gaia(title);}
 static String normalized(String title){
  return title.toLowerCase(java.util.Locale.ITALY).replaceAll("\\b(?:[01]?\\d|2[0-3])[:.][0-5]\\d\\b"," ").replaceAll("[\\s\\p{Z}]+"," ").replaceAll("^[ :·–—-]+|[ :·–—-]+$","");
 }
 static String rule(long calendar,String title){
  String t=normalized(title);
  return t.isEmpty()?"":"rule:"+calendar+":"+t;
 }
 static String decide(String single,String saved,String previous,boolean filter,String title){
  if(!single.isEmpty())return single;
  if(!saved.isEmpty())return saved;
  if(!previous.isEmpty())return previous;
  return filter&&gaia(title)?"G":"M";
 }
 static boolean gaia(String s){return s.matches("(?s).*\\b(?:[01]?\\d|2[0-3])[:.][0-5]\\d\\b.*");}
 static String islandColor(boolean urgent,long left,boolean animate){
  if(!urgent)return "#FFFFFF";
  return bright(left,animate)?"#FF515B":"#000000";
 }
 static String expandedColor(boolean urgent,long left,boolean animate){
  return !urgent?"#87F1C0":bright(left,animate)?"#FF515B":"#00000000";
 }
 static boolean bright(long left,boolean animate){
  return !animate||Math.floorMod(left-1,1000L)>=300;
 }
 static long frameDelay(long left,boolean blink){
  long delay=nextUpdate(left,true);
  return blink&&bright(left,true)?delay-300:delay;
 }
 static boolean red(long left){return left<=15*MIN;}
 static String expandedStage(int phase,long left){
  return left<0?"In ritardo":caption(phase,left);
 }
 static String caption(int phase,long left){
  if(left<0)return "In ritardo di";
  return phase<0?"Preparazione tra":phase==4?"Appuntamento tra":phase==3?"Arrivo tra":"Parti tra";
 }
 static long nextUpdate(long left,boolean interactive){
  long period=interactive?1000L:MIN;
  long remainder=Math.floorMod(left,period);
  return (remainder==0?period:remainder)+20;
 }
 static String ambient(int phase,long left){
  if(left==0)return phase<0?"Preparazione ora":phase==4?"Appuntamento ora":phase==3?"Arrivo ora":"Parti ora";
  if(left<0&&left>-MIN)return "Ritardo <1 minuto";
  long minutes=left<0?-left/MIN:(left+MIN-1)/MIN;
  String label=left<0?"Ritardo di":caption(phase,left);
  return label+" "+minutes+(minutes==1?" minuto":" minuti");
 }
 static String island(int phase,long left){
  long secs=left>0?(left+999)/1000:Math.abs(left)/1000;
  String duration=(secs>=3600?secs/3600+":":"")+String.format(java.util.Locale.ITALY,"%02d:%02d",secs/60%60,secs%60);
  return (left<0?"Ritardo +":caption(phase,left)+" ")+duration;
 }
 // A per-occurrence decision overrides location and ownership, never Stop or expiry.
 static String agendaStatus(boolean included,boolean done,boolean auto,boolean current,boolean running,int phase){
  if(done)return "Fermato";
  if(!included)return "Timer spento";
  if(current&&running)return phase==4?"Parcheggio in corso":phase==3?"In viaggio":"Preparazione in corso";
  if(current)return "Programmato";
  return auto?"In coda":"In pausa";
 }
 static int timerChoice(boolean on,String place,boolean filtered){
  // Clear a stale exception whenever the requested state already follows the normal rules.
  boolean automatic=!filtered&&!place.trim().isEmpty();
  return on==automatic?0:on?1:-1;
 }
 static boolean scheduled(long at,long now,boolean done,String place,boolean filtered,int choice){
  return eligible(at,now,done,choice<0||filtered||place.trim().isEmpty(),choice>0);
 }
 static boolean eligible(long at,long now,boolean done,boolean excluded,boolean include){return at>now&&!done&&(!excluded||include);}
 boolean departing(int phase,long now){return phase!=3&&now>=leave;}
 static boolean sameStoppedEvent(String previous,String current,boolean standalone){
  if(previous.equals(current))return true;
  int sep=current.indexOf('@');
  return standalone&&sep>0&&previous.startsWith(current.substring(0,sep+1));
 }
 static boolean retainCurrent(long earliest,long current,int phase,boolean started,boolean provisional){
  // Keep a confirmed drive. During preparation only break ties for the current event.
  return phase==3&&!provisional||earliest==current&&(started||phase>0);
 }
 static boolean keepEstimate(boolean started,int previous,int current,boolean missing){
  return missing||started&&current<=previous+5;
 }
 long target(int phase){return phase<0?wake:phase==4?appointment:phase==3?arrival:leave;}
}