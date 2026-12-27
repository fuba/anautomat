package dev.androiduse;

import android.content.Context;
import android.os.*;
import java.security.SecureRandom;
import java.util.*;

final class LiveMonitor {
 static final Handler main=new Handler(Looper.getMainLooper());
 static volatile LiveMonitor current;
 final Context context;
 LiveWifi wifi;
 LiveBle ble;
 final Runnable expire=()->{if(current==this)stop();};
 LiveMonitor(Context c){
  context=c.getApplicationContext();
  main.postDelayed(expire,3600000);
 }
 static LiveMonitor get(Context c){
  if(current==null)current=new LiveMonitor(c);
  return current;
 }
 static void stop(){
  LiveMonitor m=current;
  if(m==null)return;
  current=null;main.removeCallbacks(m.expire);
  if(m.wifi!=null)m.wifi.close();
  if(m.ble!=null)m.ble.close();
 }
 void prune(){if(wifi==null&&ble==null&&current==this)stop();}
 int count(){return (wifi==null?0:wifi.viewers)+(ble==null?0:ble.viewers);}
 static byte[] secret(){byte[] b=new byte[16];new SecureRandom().nextBytes(b);return b;}
 static String hex(byte[] bytes){
  StringBuilder s=new StringBuilder();
  for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));
  return s.toString();
 }
 static void action(String type){
  switch(type){
   case "tap":case "long_press":case "swipe":case "multi_touch":case "tap_target":case "tap_icon":
   case "home":case "back":case "wait":case "launch":case "macro":case "fill":case "input_text":
    event("PLAN",type.toUpperCase(Locale.ROOT));break;
   case "run_code":event("CODE","STARLARK");break;
   case "decision_loop":case "play_game":case "screen_loop":event("LOOP",type.toUpperCase(Locale.ROOT));break;
   case "ask_user":event("RUN","QUESTION");break;
   case "done":case "blocked":event("RESULT",type.toUpperCase(Locale.ROOT));break;
   default:event("PLAN","ACTION");
  }
 }
 // Only host-defined labels and numbers. Never forward log strings or model text.
 static void event(String kind,String detail){
  LiveMonitor m=current;
  if(m==null)return;
  String line=System.currentTimeMillis()+" "+kind+" "+detail+"\n";
  if(m.wifi!=null)m.wifi.send(line);
  if(m.ble!=null)m.ble.send(line);
 }
}
