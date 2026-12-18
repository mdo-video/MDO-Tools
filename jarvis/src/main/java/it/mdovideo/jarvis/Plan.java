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
 long target(int phase){return phase==3?arrival:leave;}
}