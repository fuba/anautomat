package dev.androiduse;

import android.os.SystemClock;
import java.net.HttpURLConnection;
import java.io.*;
import org.json.*;

/** Optional, single-flight numeric advice. No pixels, user text or tools cross this boundary. */
final class GameAdvice {
 final GameSession session;
 final Connections config;
 final long revision;
 final String model;
 volatile HttpURLConnection active;
 volatile boolean closed;
 boolean busy,failed;
 int calls,accepted;
 long sent=-1000,stamp;
 String choice="";
 GameAdvice(GameSession session){
  this.session=session;config=Connections.get(session.agent);revision=config.revision();model=config.model();
 }
 static JSONObject body(JSONObject sensor,boolean orbit)throws JSONException{
  JSONArray choices=new JSONArray();
  for(String v:orbit?new String[]{"WAIT","LEFT","RIGHT"}:new String[]{"WAIT","JUMP","JUMP_200","JUMP_350"})
   choices.put(new JSONObject().put("value",v));
  String task=orbit?"Avoid incoming obstacles. rays are distances from the player in 5 degree clockwise increments relative to its angle. LEFT rotates counterclockwise, RIGHT clockwise. Predict 250 ms ahead.":
      "Fly through the gap between top and bottom. Coordinates are thousandths of screen, y grows downward. Velocities per second. JUMP accelerates up, WAIT falls. Predict at 200 ms. Suffix denotes jump time in ms after sampling.";
  JSONObject q=new JSONObject().put("name","move").put("type","choice").put("instructions",task).put("choices",choices);
  return new JSONObject().put("model","gpt-6-luna").put("input",sensor.toString()).put("questions",new JSONArray().put(q));
 }
 static String parse(JSONObject data,boolean orbit)throws Exception{
  JSONArray answers=data.getJSONArray("answers");
  JSONObject a=answers.getJSONObject(0);
  if(answers.length()!=1||!"choice".equals(a.getString("type")))throw new IOException();
  String v=a.getString("choice");
  if(!"WAIT".equals(v)&&!(orbit?("LEFT".equals(v)||"RIGHT".equals(v)):("JUMP".equals(v)||"JUMP_200".equals(v)||"JUMP_350".equals(v))))throw new IOException();
  return v;
 }
 void advise(JSONObject sensor,long now)throws Exception{
  if(!busy&&!failed&&!closed&&now-sent>=500){
   String request=body(sensor,session.orbit).toString();
   busy=true;sent=now;calls++;
   new Thread(()->fetch(request,now),"Game-advice").start();
  }
  long age=now-stamp;
  if(!choice.isEmpty()&&age>=0&&age<=400){
   sensor.put("advice",choice).put("age",age);choice="";
  }
 }
 void fetch(String request,long time){
  try{
   String key=config.token(revision,true,model);
   if(closed)return;
   HttpURLConnection c=OpenAiHttp.open(Protocol.RESOURCE+"/decisions","POST",key);
   active=c;if(closed)return;
   c.setConnectTimeout(1800);c.setReadTimeout(1800);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
   try(OutputStream out=c.getOutputStream()){out.write(request.getBytes("UTF-8"));}
   if(c.getResponseCode()!=200)throw new IOException();
   String answer;
   try(InputStream in=c.getInputStream()){
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    byte[] buf=new byte[1024];int n;
    while((n=in.read(buf))!=-1){
     if(bytes.size()+n>16384)throw new IOException();
     bytes.write(buf,0,n);
    }
    answer=parse(new JSONObject(bytes.toString("UTF-8")),session.orbit);
   }
   session.agent.handler.post(()->{
    busy=false;
    if(!closed&&SystemClock.uptimeMillis()-time<=400){accepted++;choice=answer;stamp=time;}
   });
  }catch(Exception error){session.agent.handler.post(()->{failed=true;busy=false;});}
  finally{HttpURLConnection c=active;if(c!=null)c.disconnect();active=null;}
 }
 void close(){
  closed=true;HttpURLConnection c=active;
  if(c!=null)new Thread(c::disconnect,"Advice-close").start();
 }
}
