package dev.androiduse;

import java.util.function.*;
import org.json.*;

/** Sequential callback execution, never parallel taps. Cancellation discards the remaining batch. */
final class MacroExecution {
 static final long TIMEOUT=20000;
 interface Driver {boolean visible(String target)throws Exception;String packageName();boolean containsText(String text);void perform(JSONObject action,Runnable success,Consumer<String> failure);}
 interface Scheduler {void post(Runnable task,long delay);void remove(Runnable task);}
 final MacroPlan plan;final Driver driver;final Scheduler scheduler;final LongSupplier clock;final Consumer<JSONObject> result;
 int completed;boolean active,inFlight;long deadline;
 private long waitingUntil;
 void changed(){
  if(active&&waitingUntil!=0){scheduler.remove(advance);scheduler.post(advance,0);}
 }
 private final Runnable advance=this::next;
 private final Runnable watchdog=()->finish("failed","Macro operation timed out");
 MacroExecution(MacroPlan plan,Driver driver,Scheduler scheduler,LongSupplier clock,Consumer<JSONObject> result){this.plan=plan;this.driver=driver;this.scheduler=scheduler;this.clock=clock;this.result=result;}
 void start(){
  if(active||completed!=0)throw new IllegalStateException();
  active=true;
  next();
 }
 private void next(){
  if(!active)return;
  if(completed==plan.count){finish("completed","");return;}
  try{
   JSONObject action=plan.actions.getJSONObject(completed);
   String expected=MacroPlan.guard(action,"expect_package");
   if(!expected.isEmpty()&&!expected.equals(driver.packageName())){finish("failed","Macro package guard failed");return;}
   if(action.optBoolean("await_new")){
    long now=clock.getAsLong();
    if(waitingUntil!=0&&now>=waitingUntil){finish("failed","Navigation target timed out");return;}
    if(!driver.visible(action.getString("target"))){
     if(waitingUntil==0)waitingUntil=now+1800;
     scheduler.post(advance,80);
     return;
    }
    waitingUntil=0;
   }
   String text=MacroPlan.guard(action,"expect_text");
   if(!text.isEmpty()&&!driver.containsText(text)){finish("failed","Macro text guard failed");return;}
   int index=completed;
   long delay=MacroPlan.delay(action);
   // Only an outstanding Android operation can time out. A requested wait is cancellable idle time.
   inFlight=true;
   deadline=clock.getAsLong()+TIMEOUT;
   scheduler.post(watchdog,TIMEOUT);
   driver.perform(action,()->{
    if(!active||!inFlight||completed!=index)return;
    if(clock.getAsLong()>=deadline){watchdog.run();return;}
    scheduler.remove(watchdog);
    inFlight=false;
    completed++;
    scheduler.post(advance,delay);
   },error->{if(active&&inFlight&&completed==index)finish("failed",error);});
  }catch(Exception e){finish("failed","Macro action failed");}
 }
 private void clear(){
  active=false;
  scheduler.remove(advance);
  scheduler.remove(watchdog);
 }
 void finish(String status,String error){if(!active)return;clear();result.accept(snapshot(status,error));}
 JSONObject cancel(String reason){clear();return snapshot("cancelled",reason);}
 JSONObject snapshot(String status,String error){try{return new JSONObject().put("type","tool_result").put("tool","macro").put("status",status).put("completed",completed).put("total",plan.count).put("in_flight",inFlight).put("error",error==null?"":error.substring(0,Math.min(512,error.length())));}catch(JSONException e){throw new IllegalStateException(e);}}
}
