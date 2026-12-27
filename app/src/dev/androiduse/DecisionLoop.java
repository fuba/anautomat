package dev.androiduse;

import android.os.SystemClock;
import java.io.*;
import java.net.HttpURLConnection;
import java.util.Locale;
import org.json.*;

/** One outstanding decision. All session state except connection cancellation lives on the main thread. */
final class DecisionLoop {
 static final int MAX_REQUESTS=100_000;
 static boolean hasBudget(int calls,int limit){
  return calls>=0&&calls<limit&&limit<=MAX_REQUESTS;
 }
 static final int MAX_AGE=500;
 final GameSession session;
 final DecisionPlan plan;
 final Connections config;
 final long revision;
 final String model;
 final FrameHistory history=new FrameHistory();
 final JSONArray actions=new JSONArray();
 volatile HttpURLConnection active;
 volatile boolean closed;
 int limit,rate,calls,errors,late;
 long next,sent,rtt,updated;
 boolean busy;
 String last="WAIT";
 DecisionLoop(GameSession s,DecisionPlan plan){
  this.session=s;this.plan=plan;
  config=Connections.get(s.agent);revision=config.revision();model=config.model();
 }
 boolean authorized(){return !closed&&config.apiSelected()&&config.revision()==revision;}
 void frame(String data,long stamp){
  session.pending.set(false);
  if(!session.active()||!session.ready)return;
  if(!session.safe()){session.interrupt();return;}
  long now=SystemClock.uptimeMillis();
  if(now-stamp>100)return;
  session.frames++;session.lastValid=stamp;
  long elapsed=stamp-session.started;
  try{
   history.add(elapsed,data);
   if(busy||now<next||session.touching)return;
   if(!hasBudget(calls,limit)){session.finish("request_limit");return;}
   JSONArray content=history.recent(elapsed);
   JSONArray tail=new JSONArray();
   for(int i=Math.max(0,actions.length()-6);i<actions.length();i++)tail.put(actions.get(i));
   content.put(new JSONObject().put("type","input_text").put("text","Previous delay ms "+rtt+". Recent inputs at session ms: "+tail));
   String body=plan.request(content).toString();
   if(calls==0)session.agent.log(I18n.text(session.agent,"decision_request"));
   busy=true;sent=stamp;calls++;next=now+(1000+rate-1)/rate;
   new Thread(()->fetch(body,stamp),"Decision-loop").start();
  }catch(Exception invalid){session.finish("invalid_frame");}
 }
 void fetch(String request,long time){
  int status=0;long delay=0;String answer=null;
  try{
   String key=config.token(revision,true,model);
   if(closed)return;
   HttpURLConnection c=OpenAiHttp.open(Protocol.RESOURCE+"/decisions","POST",key);
   active=c;if(closed)return;
   c.setConnectTimeout(1800);c.setReadTimeout(1800);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
   try(OutputStream out=c.getOutputStream()){if(closed)return;out.write(request.getBytes("UTF-8"));}
   status=c.getResponseCode();
   if(status!=200){delay=OpenAiHttp.responseFailure(c).retryAfterMillis;throw new IOException();}
   try(InputStream in=c.getInputStream()){
    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
    byte[] buf=new byte[1024];int n;
    while((n=in.read(buf))!=-1){
     if(bytes.size()+n>16384)throw new IOException();
     bytes.write(buf,0,n);
    }
    answer=plan.parse(new JSONObject(bytes.toString("UTF-8")));
   }
  }catch(Exception ignored){
   // Keep response bodies and credentials out of logs.
  }finally{
   HttpURLConnection c=active;if(c!=null)c.disconnect();active=null;
   String move=answer;int code=status;long backoff=delay;
   session.agent.handler.post(()->receive(move,code,time,backoff));
  }
 }
 void receive(String move,int status,long stamp,long delay){
  if(closed||!session.active())return;
  busy=false;
  if(!session.safe()){session.interrupt();return;}
  long now=SystemClock.uptimeMillis();
  rtt=now-stamp;
  if(move==null){
   if(++errors>=3||delay>10000||(status!=0&&status!=429&&status!=408&&status<500)){
    session.finish("api_error_"+status);return;
   }
   next=now+Math.max(delay,500L<<errors);
   session.agent.log("Decisions API · "+status+" · "+errors+"/3");return;
  }
  errors=0;
  if(rtt>MAX_AGE){
   session.stale++;
   if(++late>=6)session.finish("latency_limit");
   return;
  }
  late=0;session.decisions++;last=move;
  LiveMonitor.event("DECISION",DecisionPlan.OUTCOMES.contains(move)?move:"MOVE "+(new java.util.ArrayList<>(plan.moves.keySet()).indexOf(move)+1));
  if(DecisionPlan.OUTCOMES.contains(move)){
   if(!move.equals("WAIT"))session.finish(move);
  }else session.act(move,stamp);
 }
 void dispatched(String move,long time){
  LiveMonitor.event("INPUT","MOVE "+(new java.util.ArrayList<>(plan.moves.keySet()).indexOf(move)+1));
  actions.put(time+" "+move);
  while(actions.length()>128)actions.remove(0);
 }
 String metrics(){
  return String.format(Locale.ROOT,"Decisions API · %.1f/s · %d ms · %s · %d/%d · %s %d",
    session.decisions*1000.0/Math.max(1,SystemClock.uptimeMillis()-session.started),rtt,last,calls,limit,
    I18n.text(session.agent,"decision_late"),session.stale);
 }
 void tick(){
  long now=SystemClock.uptimeMillis();
  if(busy&&now-sent>5000){session.finish("api_timeout");return;}
  if(now-updated>=1000){updated=now;LiveMonitor.event("METRICS",calls+" calls / "+rtt+" ms / "+session.stale+" late");session.agent.progress(metrics());}
 }
 void attachReview(){
  AgentService a=session.agent;
  if(!a.allowClips||!a.lastObservation.optBoolean("can_record"))return;
  try{
   JSONArray frames=history.review();
   if(frames.length()<2)return;
   ScreenClip clip=new ScreenClip(a,session.id,30);
   if(clip.window!=session.window)return;
   for(int i=0;i<frames.length();i++)clip.frames.put(frames.get(i));
   clip.fromDecision=true;clip.complete=true;a.clip=clip;
  }catch(JSONException ignored){}
 }
 void report(JSONObject result)throws JSONException{
  result.put("api_calls",calls).put("last_ms",rtt).put("last_choice",last).put("inputs_ms",actions);
 }
 void close(){
  closed=true;
  HttpURLConnection c=active;
  if(c!=null)new Thread(c::disconnect,"Decision-close").start();
 }
}
