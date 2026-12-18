package it.mdovideo.jarvis;
import java.time.*;
class Plan {
 static final long MIN=60000L;
 final long arrival,leave,wake;
 Plan(long end,int travel,int prep){
  arrival=end; leave=end-travel*MIN;
  int hour=Instant.ofEpochMilli(leave).atZone(ZoneId.systemDefault()).getHour();
  int automatic=hour<7?90:hour<9?75:hour<11?60:hour<13?50:40;
  wake=leave-(prep==0?automatic:prep)*MIN;
 }
 static boolean gaia(String s){return s.matches("(?s).*\\b(?:[01]?\\d|2[0-3])[:.][0-5]\\d\\b.*");}
 static boolean red(long left){return left<=15*MIN;}
 static String caption(int phase,long left){return left<=0?"In ritardo di":phase==3?"Arrivo tra":phase==2?"Parti tra":"Preparati in";}
 static boolean eligible(long at,long now,boolean done,boolean excluded,boolean include){return at>now&&!done&&(!excluded||include);}
 long target(int phase){return phase==3?arrival:leave;}
}