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
  if(query.matches("[-+0-9.]+, *[-+0-9.]+")){
   String[] parts=query.split(",");
   double lat=Double.parseDouble(parts[0]),lon=Double.parseDouble(parts[1]);
   if(Math.abs(lat)>90||Math.abs(lon)>180)throw new IOException();
   Address a=new Address(Locale.ITALY);a.setLatitude(lat);a.setLongitude(lon);a.setAddressLine(0,query);
   return Collections.singletonList(a);
  }
  List<Address> list=new Geocoder(c,Locale.ITALY).getFromLocationName(query,4);
  if(list==null||list.isEmpty())throw new IOException();
  return list;
 }
 static String coords(Address a){return String.format(Locale.US,"%.5f,%.5f",a.getLongitude(),a.getLatitude());}
 static synchronized double[] estimate(Address a,Address b)throws Exception{
  if(SystemClock.elapsedRealtime()-last<1100)Thread.sleep(1100);
  last=SystemClock.elapsedRealtime();
  HttpURLConnection h=(HttpURLConnection)new URL("https://routing.openstreetmap.de/routed-car/route/v1/driving/"+coords(a)+";"+coords(b)+"?overview=false&steps=false").openConnection();
  h.setRequestProperty("User-Agent","MDO-Jarvis/0.1.2 (github.com/mdo-video/MDO-Tools)");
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