package it.mdovideo.jarvis;
import android.location.*;
import android.content.Context;
import android.os.SystemClock;
import java.util.*;
import java.net.*;
import java.io.*;
import org.json.*;

final class Route {
 static long last=-2000;
 static List<Address> resolve(Context c,String query)throws Exception{
  String point=Plan.point(query);
  if(!point.isEmpty()){
   String[] parts=point.split(",");
   Address a=new Address(Locale.ITALY);
   a.setLatitude(Double.parseDouble(parts[0]));a.setLongitude(Double.parseDouble(parts[1]));
   a.setAddressLine(0,point);return Collections.singletonList(a);
  }
  if(query.startsWith("https://")||query.startsWith("geo:")||query.matches("[-+0-9.]+, *[-+0-9.]+"))throw new IOException();
  Geocoder coder=new Geocoder(c,Locale.ITALY);
  String cap=Plan.zip(query),town=Plan.town(query);
  String search=query;
  if(!town.isEmpty()&&!cap.isEmpty()&&query.indexOf(cap)>0)search=query.substring(query.indexOf(cap));
  List<Address> list=coder.getFromLocationName(search,8);
  List<Address> candidates=new ArrayList<>(),exact=new ArrayList<>(),local=new ArrayList<>();
  if(list!=null)for(Address a:list){
   if(!a.hasLatitude()||!a.hasLongitude())continue;
   String line=Plan.folded(a.getAddressLine(0));
   String postal=a.getPostalCode();
   if(postal==null||postal.isEmpty())postal=Plan.zip(line);
   if(!cap.isEmpty()&&!postal.isEmpty()&&!cap.equals(postal))continue;
   if(Plan.folded(query).endsWith(" italia")&&a.getCountryCode()!=null&&!"IT".equalsIgnoreCase(a.getCountryCode()))continue;
   candidates.add(a);
   if(line.equals(Plan.folded(query)))exact.add(a);
   if(!town.isEmpty()&&cap.equals(postal)&&(town.equals(Plan.town(line))||
      Plan.folded(a.getThoroughfare()).isEmpty()&&town.equals(Plan.folded(a.getLocality()))))local.add(a);
  }
  // Multiple pins for the same municipality are equivalent only for a town-level request.
  if(!local.isEmpty()&&!cap.isEmpty()){
   Address first=local.get(0);
   for(Address a:local)if(town.equals(Plan.folded(a.getFeatureName()))){first=a;break;}
   return Collections.singletonList(first);
  }
  if(!exact.isEmpty())return exact;
  if(!local.isEmpty())return local;
  if(candidates.isEmpty())throw new IOException();
  return candidates;
 }
 static String pin(Address a){return a.getLatitude()+","+a.getLongitude();}
 static String coords(Address a){return String.format(Locale.US,"%.5f,%.5f",a.getLongitude(),a.getLatitude());}
 static synchronized double[] estimate(Address a,Address b)throws Exception{
  if(SystemClock.elapsedRealtime()-last<1100)Thread.sleep(1100);
  last=SystemClock.elapsedRealtime();
  HttpURLConnection h=(HttpURLConnection)new URL("https://routing.openstreetmap.de/routed-car/route/v1/driving/"+coords(a)+";"+coords(b)+"?overview=false&steps=false").openConnection();
  h.setRequestProperty("User-Agent","MDO-Jarvis/0.2.0 (github.com/mdo-video/MDO-Tools)");
  h.setConnectTimeout(8000);h.setReadTimeout(10000);h.setInstanceFollowRedirects(false);
  try(BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"))){
   StringBuilder s=new StringBuilder();String line;
   while((line=r.readLine())!=null)s.append(line);
   JSONObject json=new JSONObject(s.toString());
   JSONArray w=json.getJSONArray("waypoints");
   if(w.getJSONObject(0).getDouble("distance")>1000||w.getJSONObject(1).getDouble("distance")>1000)throw new IOException();
   JSONObject route=json.getJSONArray("routes").getJSONObject(0);
   double secs=route.getDouble("duration"),meters=route.getDouble("distance");
   if(!(secs>0&&secs<=86400&&meters>0))throw new IOException();
   return new double[]{Math.ceil(secs/60),meters/1000};
  }finally{h.disconnect();}
 }
}