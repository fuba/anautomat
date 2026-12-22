package dev.androiduse;

import android.content.*;
import android.os.*;
import org.json.*;

/** Reuse only the isolated process, with a fresh interpreter and bounded state per frame. */
final class GameBrain implements ServiceConnection {
 final GameSession session;
 final Messenger reply;
 Messenger worker;
 boolean bound,busy;
 String state="{}";
 long frame;
 GameBrain(GameSession session){
  this.session=session;
  reply=new Messenger(new Handler(Looper.getMainLooper(),this::result));
 }
 void start(){
  Context c=session.agent;
  bound=c.bindIsolatedService(new Intent(c,SandboxService.class),Context.BIND_AUTO_CREATE,
     "game"+System.nanoTime(),c.getMainExecutor(),this);
  if(!bound)session.finish("Sandbox binding failed");
 }
 public void onServiceConnected(ComponentName n,IBinder service){worker=new Messenger(service);}
 public void onServiceDisconnected(ComponentName n){session.finish("Sandbox disconnected");}
 public void onBindingDied(ComponentName n){session.finish("Sandbox stopped");}
 public void onNullBinding(ComponentName n){session.finish("Sandbox unavailable");}
 void close(){
  if(worker!=null)try{worker.send(Message.obtain(null,SandboxService.CANCEL));}catch(RemoteException ignored){}
  if(bound)session.agent.unbindService(this);
  worker=null;bound=false;
 }
 void evaluate(JSONObject sensor,long now)throws Exception{
  frame=now;busy=true;
  Message message=Message.obtain(null,SandboxService.FRAME);
  Bundle data=new Bundle();data.putString("code",session.plan.getString("code"));
  data.putString("observation",sensor.toString());data.putString("state",state);
  message.setData(data);message.replyTo=reply;worker.send(message);
 }
 boolean result(Message message){
  if(!busy||!session.active()||message.what!=SandboxService.RESULT)return true;
  busy=false;
  try{
   Bundle data=message.getData();
   if(!data.getBoolean("isolated"))throw new Exception();
   String error=data.getString("error","");
   if(!error.isEmpty()){session.finish(error.substring(0,Math.min(240,error.length())));return true;}
   JSONObject value=AutomationJson.object(data.getString("output",""),SandboxEngine.MAX_OUTPUT);
   if(value.getJSONArray("actions").length()!=0||!(value.get("result") instanceof String))throw new Exception();
   state=value.getJSONObject("state").toString();
   if(state.length()>SandboxEngine.MAX_STATE)throw new Exception();
   session.act(value.getString("result"),frame);
  }catch(Exception invalid){session.finish("Invalid controller output");}
  return true;
 }
}
