package dev.androiduse;

import java.io.*;
import java.net.URI;
import java.util.Collections;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.handshake.ServerHandshake;
import org.json.*;

/** Single-flight connection scoped to a planner. Never replay a sent request here. */
final class ResponsesSocket extends WebSocketClient {
 private static final String CLOSED="";
 private final ArrayBlockingQueue<String> events=new ArrayBlockingQueue<>(256);
 private volatile boolean stopped;
 private final java.util.concurrent.atomic.AtomicInteger buffered=new java.util.concurrent.atomic.AtomicInteger();
 private String previous;
 private String imageId;
 private GameFrame imageBase;
 private JSONObject prior;
 private int chainLength;
 int continued;
 private JSONObject incremental(JSONObject current)throws JSONException{
  JSONObject delta=new JSONObject();
  for(java.util.Iterator<String> keys=current.keys();keys.hasNext();){
   String key=keys.next();
   Object value=current.get(key);
   if(key.equals("history")){
    JSONArray old=prior.optJSONArray(key),now=current.getJSONArray(key);
    int start=old==null?0:old.length();
    if(start>now.length())return null;
    for(int i=0;i<start;i++)if(!old.get(i).toString().equals(now.get(i).toString()))return null;
    JSONArray added=new JSONArray();
    for(int i=start;i<now.length();i++)added.put(now.get(i));
    delta.put("history",added);
   }else if(!key.equals("apps")&&!key.equals("workspace")&&!key.equals("follow_ups")||!value.toString().equals(prior.optString(key))){
    delta.put(key,value);
   }
  }
  return delta;
 }
 ResponsesSocket(String token){
  super(URI.create("wss://api.openai.com/v1/responses"),
      new Draft_6455(Collections.emptyList(),2*1024*1024),
      Collections.singletonMap("Authorization","Bearer "+token),6000);
  setTcpNoDelay(true);
 }
 public void onOpen(ServerHandshake handshake){}
 public void onMessage(String message){
  if(message.isEmpty()||buffered.addAndGet(message.length())>4*1024*1024||!events.offer(message))abort();
 }
 public void onClose(int code,String reason,boolean remote){events.offer(CLOSED);}
 public void onError(Exception error){events.offer(CLOSED);}
 void abort(){
  imageBase=null;imageId=null;
  stopped=true;events.clear();events.offer(CLOSED);
  try{close();if(getSocket()!=null)getSocket().close();}catch(IOException ignored){}
 }
 String request(JSONObject body,UsageMeter meter,BiConsumer<String,String> progress,GameFrame frame)throws Exception{
  body.remove("stream");body.put("type","response.create");
  JSONObject input=body.getJSONArray("input").getJSONObject(0).getJSONArray("content").getJSONObject(0);
  JSONObject current=new JSONObject(input.getString("text"));
  boolean plain="nodes".equals(current.optString("vision"))&&!current.has("recorded_frames");
  JSONObject delta=plain&&previous!=null&&chainLength<6?incremental(current):null;
  // An image patch is valid only on this socket, immediately after a full frame.
  boolean patched=frame!=null&&imageId!=null&&frame.patch(imageBase,
      body.getJSONArray("input").getJSONObject(0).getJSONArray("content"));
  if(patched){body.put("previous_response_id",imageId);continued++;}
  imageId=null;imageBase=null;
  if(delta!=null){
   body.put("previous_response_id",previous);
   input.put("text",delta.toString());
   continued++;
  }else chainLength=0;
  prior=null;previous=null;
  long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(150);
  if(stopped||!isOpen())throw interrupted();
  try{send(body.toString());}catch(RuntimeException failure){throw interrupted();}
  Protocol.ResponseEvents response=new Protocol.ResponseEvents(meter::usage,progress);
  String turn=null;
  while(!stopped){
   String message=events.poll(Math.max(0,end-System.nanoTime()),TimeUnit.NANOSECONDS);
   if(message==null||message.isEmpty())throw interrupted();
   buffered.addAndGet(-message.length());
   JSONObject event=new JSONObject(message);
   String type=event.optString("type");
   if(type.equals("response.created")){
    if(turn!=null)throw interrupted();
    turn=event.getJSONObject("response").getString("id");
    if(turn.isEmpty())throw interrupted();
   }
   if(type.startsWith("response.")&&!type.equals("response.failed")){
    if(turn==null)throw interrupted();
    if(event.has("response")&&!turn.equals(event.getJSONObject("response").getString("id")))throw interrupted();
   }
   if(response.accept(event)){
    String result=response.result();
    String id=event.getJSONObject("response").optString("id","");
    if(frame!=null&&!patched&&id.startsWith("resp_")&&id.length()<256){
     imageId=id;imageBase=frame;
    }
    if(plain&&id.startsWith("resp_")&&id.length()<256){
     previous=id;prior=current;chainLength++;
    }
    return result;
   }
  }
  throw interrupted();
 }
 private static IOException interrupted(){return new Protocol.ResponseFailure("Response stream interrupted",true);}
}
