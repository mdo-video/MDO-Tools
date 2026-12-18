package it.mdovideo.jarvis;
import java.time.*;
class Test {
 public static void main(String[] args){
  long t=LocalDate.now().atTime(8,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  Plan p=new Plan(t,60,40);
  if(p.wake!=t-100*60000L||p.target(1)!=t-3600000||p.target(2)!=p.leave||p.target(3)!=t)throw new AssertionError();
  if(new Plan(t,120,0).wake!=t-210*60000L)throw new AssertionError();
 }
}