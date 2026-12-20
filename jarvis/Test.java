package it.mdovideo.jarvis;
import java.time.*;
class Test {
 public static void main(String[] args){
  long t=LocalDate.now().atTime(8,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  if(Plan.adjusted(36,37)!=36||Plan.adjusted(36,35)!=36||Plan.adjusted(36,38)!=38||Plan.adjusted(36,26)!=26)throw new AssertionError();
  for(int delay=-35;delay<=120;delay++)for(int park:new int[]{0,15,60}){
   int minutes=Plan.adjusted(36,36+delay);
   Plan test=new Plan(t,minutes,50,park);
   if(test.arrival!=t-park*Plan.MIN||test.leave!=t-(park+minutes)*Plan.MIN||test.wake!=test.leave-50*Plan.MIN)throw new AssertionError();
  }
  if(!Plan.gaia("10:30 visita")||Plan.gaia("Matrimonio Marco")||!Plan.gaia("Riunione 9.00"))throw new AssertionError();
  if(!Plan.red(900000)||Plan.red(900001)||!Plan.caption(2,1).equals("Parti tra")||!Plan.caption(3,10).equals("Arrivo tra"))throw new AssertionError();
  for(long left:new long[]{900000,819000,54000,1000}){
   if(!Plan.expandedColor(true,left,true).equals("#FF515B")||
      !Plan.expandedColor(true,left-700,true).equals("#00000000")||
      !Plan.expandedColor(true,left-700,false).equals("#FF515B")||
      !Plan.expandedColor(false,left-700,true).equals("#87F1C0"))throw new AssertionError();
  }
  // A location-free reminder must not displace a later journey.
  if(Plan.scheduled(t+1,t,false,"",false,0)||
     Plan.scheduled(t+1,t,false,"  ",false,0)||
     !Plan.scheduled(t+2,t,false,"Bucchianico",false,0)||
     Plan.scheduled(t+2,t,false,"Bucchianico",false,-1)||
     !Plan.scheduled(t+2,t,false,"Bucchianico",true,1)||
     !Plan.scheduled(t+1,t,false,"",false,1)||
     Plan.scheduled(t+2,t,false,"Bucchianico",true,0)||
     Plan.scheduled(t+2,t,true,"Bucchianico",false,1)||
     Plan.scheduled(t,t,false,"Bucchianico",false,1))throw new AssertionError("Agenda");
  String town="Bucchianico, 66011 Bucchianico CH, Italia";
  if(!Plan.town(town).equals("bucchianico")||!Plan.town("66011 Bucchianico CH, Italia").equals(Plan.town(town))
     ||!Plan.zip(town).equals("66011")||!Plan.town("Via Roma 10, 66011 Bucchianico CH, Italia").isEmpty()
     ||!Plan.town("Hotel Centro, 66011 Bucchianico CH, Italia").isEmpty()
     ||!Plan.point("geo:42.123,14.456").equals("42.123,14.456")
     ||!Plan.point("https://www.google.com/maps/search/?api=1&query=42.123%2C14.456").equals("42.123,14.456")
     ||!Plan.point("95.5, 14.456").isEmpty())throw new AssertionError("Destination");
  if(!"Programmato".equals(Plan.agendaStatus(true,false,true,true,false,0))||
     !"Preparazione in corso".equals(Plan.agendaStatus(true,false,true,true,true,0))||
     !"In viaggio".equals(Plan.agendaStatus(true,false,true,true,true,3))||
     !"Parcheggio in corso".equals(Plan.agendaStatus(true,false,true,true,true,4))||
     !"In pausa".equals(Plan.agendaStatus(true,false,false,false,false,0))||
     !"In coda".equals(Plan.agendaStatus(true,false,true,false,false,0))||
     !"Timer spento".equals(Plan.agendaStatus(false,false,true,true,true,0))||
     !"Fermato".equals(Plan.agendaStatus(false,true,true,false,false,0)))throw new AssertionError("Agenda status");
  if(!Plan.mailRole("me@example.org","ME@example.org").equals("M")||
     !Plan.excluded("Cena",Plan.mailRole("me@example.org","other@example.org"))||
     Plan.excluded("10:30 visita",Plan.mailRole("me@example.org","me@example.org"))||
     !Plan.excluded("Cena",Plan.mailRole("me@example.org",""))||
     !Plan.scheduled(t+1,t,false,"",true,1))throw new AssertionError("Email autore");
  boolean guard=Plan.timeGuard("10:30 visita",true,"");
  if(!guard||!Plan.timeGuard("Dentista Gaia 17.45",true,"")||
     Plan.timeGuard("10:30 visita",false,"")||Plan.timeGuard("10:30 visita",true,"M")||
     Plan.timeGuard("Visita",true,"")||
     Plan.scheduled(t+1,t,false,"Roma",guard||Plan.excluded("10:30 visita","M"),0)||
     !Plan.scheduled(t+1,t,false,"Roma",guard,1))throw new AssertionError("Email + orario");
  Plan demo=new Plan(Plan.demoAppointment(t),Plan.DEMO_TRAVEL,Plan.DEMO_PREP);
  if(demo.wake!=t||demo.leave-t!=900000||demo.waiting(0,t)||
     !Plan.island(0,demo.leave-t).equals("Parti tra 15:00")||
     !Plan.island(0,demo.leave-t-999).equals("Parti tra 15:00")||
     !Plan.island(0,demo.leave-t-1000).equals("Parti tra 14:59"))throw new AssertionError("Demo 15 minuti");
  String[] phases={"Preparazione tra","Parti tra","Parti tra","Parti tra","Arrivo tra","Appuntamento tra"};
  for(int phase=-1;phase<=4;phase++){
   String label=phases[phase+1];
   if(!Plan.caption(phase,1).equals(label)||!Plan.expandedStage(phase,1).equals(label)||
      !Plan.island(phase,1617000).equals(label+" 26:57")||
      !Plan.ambient(phase,1617000).equals(label+" 27 minuti"))throw new AssertionError(label);
  }
  long earlier=t+60*Plan.MIN,later=t+90*Plan.MIN;
  if(Plan.retainCurrent(earlier,later,0,true,false)||
     Plan.retainCurrent(earlier,later,3,true,true)||
     !Plan.retainCurrent(earlier,later,3,true,false)||
     !Plan.retainCurrent(earlier,earlier,0,true,false)||
     !Plan.scheduled(earlier,t,false,"Francavilla al Mare",false,0))
    throw new AssertionError("Earlier calendar insertion");
  String location="Francavilla al Mare";
  int off=Plan.timerChoice(false,location,false),back=Plan.timerChoice(true,location,false);
  if(off!=-1||back!=0||Plan.scheduled(t+1,t,false,location,false,off)||
     !Plan.scheduled(t+1,t,false,location,false,back)||Plan.scheduled(t+1,t,true,location,false,back)||
     Plan.scheduled(t+1,t,false,location,true,back)||Plan.timerChoice(true,"",false)!=1||
     Plan.timerChoice(true,location,true)!=1)throw new AssertionError("Restore automatic selection");
  String townLink=Plan.mapsLink("Roseto degli Abruzzi",true,true);
  if(!townLink.equals("google.navigation:q=Roseto%20degli%20Abruzzi&mode=d")||
     !Plan.mapsLink("42.1,14.2",false,true).equals("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=42.1%2C14.2")||
     !Plan.mapsLink("Via A & B",true,false).endsWith("Via%20A%20%26%20B&dir_action=navigate")||
     !Plan.mapsLink("",false,false).isEmpty())throw new AssertionError("Google Maps route");
  long next=t+3600000;
  if(Plan.eligible(t,t-1,true,false,false)||Plan.eligible(t,t,false,false,false)||!Plan.eligible(next,t,false,false,false)||Plan.eligible(next,t,false,true,false)||!Plan.eligible(next,t,false,true,true))throw new AssertionError();
  if(!Plan.excluded("Appuntamento","G")||Plan.excluded("10:30 visita","M")||!Plan.excluded("10:30 visita","")||Plan.excluded("Appuntamento",""))throw new AssertionError();
  if(!Plan.rule(1,"18.10 Psico").equals(Plan.rule(1," PSICO - 9:15 "))||Plan.rule(1,"Dentista").equals(Plan.rule(2,"Dentista"))||!Plan.rule(2,"10:30").isEmpty())throw new AssertionError();
  if(!Plan.decide("M","G","",true,"10:00").equals("M")||!Plan.decide("","G","M",false,"Cena").equals("G")||!Plan.decide("","","",false,"10:00").equals("M"))throw new AssertionError();
  if(Plan.excluded("10:00","B")||!Plan.excluded("Evento","X")||!Plan.decide("","","",true,"18.10 psico").equals("G"))throw new AssertionError();
  if(!Plan.island(3,2735000).equals("Arrivo tra 45:35")||!Plan.island(1,3844000).equals("Parti tra 1:04:04")||!Plan.island(2,899999).equals("Parti tra 15:00")||!Plan.island(1,-5000).equals("Ritardo +00:05"))throw new AssertionError();
  if(!Plan.usableFix(600000,500)||Plan.usableFix(600001,1)||Plan.usableFix(0,501)||Plan.usableFix(-1,20)||Plan.usableFix(10,Float.NaN))throw new AssertionError();
  if(Plan.nextUpdate(1453000,false)!=13020||Plan.nextUpdate(1453000,true)!=1020||Plan.nextUpdate(900000,false)!=60020||Plan.nextUpdate(-1000,false)!=59020)throw new AssertionError();
  for(int m=30;m>=1;m--){
   String expected="Parti tra "+m+(m==1?" minuto":" minuti");
   if(!Plan.ambient(0,m*Plan.MIN).equals(expected)||!Plan.ambient(1,(m-1)*Plan.MIN+1).equals(expected))throw new AssertionError();
  }
  if(!Plan.ambient(-1,1453000).equals("Preparazione tra 25 minuti")||!Plan.ambient(3,900000).equals("Arrivo tra 15 minuti")||!Plan.ambient(2,60000).equals("Parti tra 1 minuto")||!Plan.ambient(2,-61000).equals("Ritardo di 1 minuto")||!Plan.ambient(1,0).equals("Parti ora"))throw new AssertionError();
  if(!Plan.island(2,650000).equals("Parti tra 10:50")||Plan.bright(650000,true)==Plan.bright(649250,true)||!Plan.bright(650000,false)||Plan.bright(650000,true)!=Plan.bright(649350,true))throw new AssertionError();
  for(int second=900;second>0;second--){
   long ms=second*1000L;
   if(!Plan.islandColor(true,ms,true).equals("#FF515B")||!Plan.islandColor(true,ms-720,true).equals("#000000")||Plan.frameDelay(ms,true)!=720||Plan.frameDelay(ms-720,true)!=300||
      !Plan.islandColor(true,ms,false).equals("#FF515B")||
      !Plan.islandColor(false,ms,true).equals("#FFFFFF"))throw new AssertionError();
  }
  long event=LocalDate.of(2026,12,20).atTime(4,30).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  // The 03:43 departure falls in the 30-minute night window.
  long now=event-91*Plan.MIN-10000;
  Plan before=new Plan(event,60,0),after=new Plan(event,32,0);
  if(before.waiting(0,now)||!after.waiting(0,now)||after.wake-now!=850000L||after.leave-after.wake!=30*Plan.MIN||
    after.waiting(0,after.wake)||!after.waiting(0,after.wake-1)||!Plan.island(-1,after.wake-now).equals("Preparazione tra 14:10"))throw new AssertionError();
  if(new Plan(event,30,0).wake-now!=970000L)throw new AssertionError();
  long midnight=LocalDate.of(2026,12,21).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
  Plan buc=new Plan(midnight+60*Plan.MIN,32,0),franc=new Plan(midnight+80*Plan.MIN,19,0);
  if(buc.wake!=midnight-17*Plan.MIN||buc.leave!=midnight+13*Plan.MIN||buc.arrival!=midnight+45*Plan.MIN||
     franc.wake!=midnight+16*Plan.MIN||franc.leave!=midnight+46*Plan.MIN||franc.arrival!=midnight+65*Plan.MIN||
     !Plan.sameStoppedEvent("7@90","7@60",true)||Plan.sameStoppedEvent("7@90","7@60",false)||
     Plan.sameStoppedEvent("71@90","7@60",true)||Plan.sameStoppedEvent("8@60","7@60",true))
    throw new AssertionError("Moved appointments");
  Plan night=new Plan(midnight+90*Plan.MIN,32,0);
  if(night.wake!=midnight+13*Plan.MIN||night.leave!=midnight+43*Plan.MIN||
     night.arrival!=midnight+75*Plan.MIN||!night.waiting(0,midnight-41*Plan.MIN)||
     new Plan(night.appointment,32,90).wake!=midnight-47*Plan.MIN)throw new AssertionError("Night departure");
  long six=LocalDate.of(2026,12,20).atTime(18,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
  Plan trip=new Plan(six,30,0);
  if(trip.appointment!=six||trip.arrival!=six-15*Plan.MIN||trip.leave!=six-45*Plan.MIN||trip.wake!=six-75*Plan.MIN||
    trip.displayPhase(3,trip.arrival-1)!=3||trip.displayPhase(3,trip.arrival)!=4||trip.target(4)!=six||
    new Plan(six,0,0).arrival!=six||new Plan(six,60,0).wake!=six-105*Plan.MIN)throw new AssertionError();
  Plan p=new Plan(t,60,40);
  if(p.lead(p.wake-1800001)||!p.lead(p.wake-1800000)||!p.lead(p.wake-1)||p.lead(p.wake)||p.target(-1)!=p.wake||!Plan.island(-1,1453000).equals("Preparazione tra 24:13"))throw new AssertionError();
  if(p.departing(0,p.leave-1)||!p.departing(0,p.leave)||p.departing(3,p.arrival+1))throw new AssertionError();
  if(!Plan.keepEstimate(false,37,60,true)||!Plan.keepEstimate(true,37,42,false)||!Plan.keepEstimate(true,37,15,false)||Plan.keepEstimate(true,37,43,false)||Plan.keepEstimate(false,37,35,false))throw new AssertionError();
  long preview=p.wake-321000;
  if(!p.lead(preview)||!p.waiting(0,preview)||p.waiting(0,p.wake)||
     !Plan.expandedStage(-1,p.target(-1)-preview).equals("Preparazione tra")||
     !Plan.island(-1,p.target(-1)-preview).equals("Preparazione tra 05:21")||
     !Plan.expandedStage(0,p.leave-p.wake).equals("Parti tra"))throw new AssertionError();
  if(p.wake!=t-115*60000L||p.target(1)!=t-75*Plan.MIN||p.target(2)!=p.leave||p.target(3)!=t-15*Plan.MIN)throw new AssertionError();
  for(int m=0;m<1440;m++){
   long leave=LocalDate.of(2026,12,20).atStartOfDay(ZoneId.systemDefault()).plusMinutes(m).toInstant().toEpochMilli();
   Plan slot=new Plan(leave+52*Plan.MIN,37,0);
   if(slot.wake!=leave-(m<240?30:m<480?90:m<900?50:30)*Plan.MIN)throw new AssertionError();
  }
  if(new Plan(t,120,0).wake!=t-225*60000L)throw new AssertionError();
 }
}