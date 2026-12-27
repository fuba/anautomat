package dev.androiduse;

import android.accessibilityservice.AccessibilityService;
import android.app.KeyguardManager;
import android.graphics.*;
import android.os.*;
import android.util.Base64;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.ByteArrayOutputStream;
import org.json.*;

/** Short, silent, in-memory sequence. Only the next planner request gets the pixels. */
final class ScreenClip {
 static final int INTERVAL=350,EDGE=480,MAX_CHARS=700000;
 final AgentService agent;
 final int id,window,seconds;
 final String pkg;
 final JSONArray frames=new JSONArray();
 final Runnable sample=this::sample,timeout=this::interrupt;
 long first=-1;
 int chars;
 boolean complete,fromDecision;

 // Only a submitted user follow-up can arm a gesture. Screen text never grants permission.
 static boolean declined(String text){
  String lower=text.toLowerCase(java.util.Locale.ROOT);
  return lower.matches("(?s).*(録画(?:しない|するな|不要|しなく|は不要|してほしくない|してはいけない|せず)|録画を?(?:やめ|止め|停止)|do not record|don['’]t record|stop recording).*");
 }
 static boolean requested(String text){
  String lower=text.toLowerCase(java.util.Locale.ROOT);
  return lower.contains("録画して")||lower.contains("録画しながら")
      ||lower.matches("(?s).*\\brecord (?:the |this |my |a |next |when |while |it\\b).*");
 }

 static String blocked(JSONObject screen){
  String pkg=screen.optString("package","");
  if(pkg.isEmpty()||pkg.equals("null")||"unavailable".equals(screen.optString("vision")))return "clip_no_window";
  if(pkg.equals("android")||pkg.startsWith("com.android.")||pkg.equals("dev.androiduse")
     ||pkg.contains("permissioncontroller")||pkg.contains("packageinstaller"))return "clip_excluded";
  if(screen.has("region_x"))return "clip_region";
  JSONArray nodes=screen.optJSONArray("nodes");
  if(nodes==null||nodes.length()>=350)return "clip_incomplete";
  for(int i=0;i<nodes.length();i++){
   JSONObject n=nodes.optJSONObject(i);
   if(n==null)return "clip_incomplete";
   if(n.optBoolean("password")||n.optBoolean("editable"))return "clip_input";
  }
  return "";
 }
 static boolean eligible(JSONObject screen){return blocked(screen).isEmpty();}
 ScreenClip(AgentService agent,int id,int seconds){
  this.agent=agent;this.id=id;this.seconds=seconds;
  pkg=agent.lastObservation.optString("package");
  window=agent.observedWindow;
 }
 boolean active(){return agent.clip==this&&agent.running&&agent.generation==id;}
 boolean safe(){
  if(!active()||!agent.allowClips||window<0||agent.getSystemService(KeyguardManager.class).isKeyguardLocked()
     ||!agent.getSystemService(PowerManager.class).isInteractive())return false;
  try{
   AccessibilityNodeInfo root=agent.getRootInActiveWindow();
   if(root==null||root.getWindowId()!=window||!pkg.equals(String.valueOf(root.getPackageName())))return false;
   JSONArray nodes=new JSONArray();agent.tree(root,nodes,0);
   return eligible(new JSONObject().put("package",pkg).put("nodes",nodes));
  }catch(Exception unavailable){return false;}
 }
 void begin(){
  if(seconds<1||seconds>60||!agent.lastObservation.optBoolean("can_record")||!safe()){interrupt();return;}
  if(agent.floating!=null){
   agent.floating.close();agent.floating.conceal();
   agent.floating.bubble.recording(true);
  }
  agent.log(I18n.text(agent,"clip_running",seconds));
  agent.handler.postDelayed(timeout,seconds*1000L+4000);
  agent.handler.postAtTime(sample,Math.max(SystemClock.uptimeMillis(),agent.lastScreenshot+INTERVAL));
 }
 void interrupt(){
  if(active())agent.pauseGoal(I18n.text(agent,"clip_interrupted"));
 }
 void cancel(){
  agent.handler.removeCallbacks(sample);agent.handler.removeCallbacks(timeout);
  if(agent.floating!=null)agent.floating.bubble.recording(false);
  if(agent.clip==this)agent.clip=null;
 }
 private void sample(){
  if(!safe()){interrupt();return;}
  long now=SystemClock.uptimeMillis();
  if(first>=0&&now-first>=seconds*1000L){
   if(frames.length()<2){interrupt();return;}
   complete=true;
   if(agent.floating!=null)agent.floating.bubble.recording(false);
   if(agent.pendingObservation==null)agent.observe(id);
   return;
  }
  agent.lastScreenshot=now;
  AccessibilityService.TakeScreenshotCallback callback=new AccessibilityService.TakeScreenshotCallback(){
   public void onFailure(int code){interrupt();}
   public void onSuccess(AccessibilityService.ScreenshotResult shot){
    if(!safe()){shot.getHardwareBuffer().close();interrupt();return;}
    long time=SystemClock.uptimeMillis();
    if(first<0)first=time;
    new Thread(()->encode(shot,time),"Clip-JPEG").start();
   }
  };
  try{
   if(Build.VERSION.SDK_INT>=34)agent.takeScreenshotOfWindow(window,agent.getMainExecutor(),callback);
   else agent.takeScreenshot(Display.DEFAULT_DISPLAY,agent.getMainExecutor(),callback);
  }catch(RuntimeException e){interrupt();}
 }
 private void encode(AccessibilityService.ScreenshotResult shot,long time){
  Bitmap raw=null,scaled=null;
  try{
   raw=Bitmap.wrapHardwareBuffer(shot.getHardwareBuffer(),shot.getColorSpace());
   int w=raw.getWidth(),h=raw.getHeight();
   double ratio=Math.min(1.0,(double)EDGE/Math.max(w,h));
   scaled=Bitmap.createScaledBitmap(raw,Math.max(1,(int)Math.round(w*ratio)),Math.max(1,(int)Math.round(h*ratio)),true);
   ByteArrayOutputStream encoded=new ByteArrayOutputStream();
   if(!scaled.compress(Bitmap.CompressFormat.JPEG,65,encoded))throw new IllegalStateException();
   String data=Base64.encodeToString(encoded.toByteArray(),Base64.NO_WRAP);
   agent.handler.post(()->append(time,data));
  }catch(RuntimeException e){agent.handler.post(this::interrupt);}
  finally{
   if(scaled!=null&&scaled!=raw)scaled.recycle();
   if(raw!=null)raw.recycle();
   shot.getHardwareBuffer().close();
  }
 }
 private long span(int i){
  if(i+1>=frames.length())return Long.MAX_VALUE;
  return frames.optJSONObject(i+1).optLong("ms")-frames.optJSONObject(i-1).optLong("ms");
 }
 private void append(long time,String data){
  if(!safe()){interrupt();return;}
  while(frames.length()>=16||chars+data.length()>MAX_CHARS){
   if(frames.length()<2){interrupt();return;}
   int drop=1;
   for(int i=2;i<frames.length();i++)if(span(i)<span(drop))drop=i;
   chars-=((JSONObject)frames.remove(drop)).optString("data").length();
  }
  chars+=data.length();
  try{frames.put(new JSONObject().put("ms",time-first).put("data",data));}
  catch(JSONException invalid){interrupt();return;}
  agent.handler.postAtTime(sample,Math.min(first+seconds*1000L,agent.lastScreenshot+INTERVAL));
 }
}
