package dev.androiduse;

import java.util.function.*;
import org.json.*;

/** Sequential callback execution, never parallel taps. Cancellation discards the remaining batch. */
final class MacroExecution {
 static final long TIMEOUT=20000;
 interface Driver {String condition(JSONArray cases)throws Exception;boolean visible(String target)throws Exception;String packageName();boolean containsText(String text);void perform(JSONObject action,Runnable success,Consumer<String> failure);}
 interface Scheduler {void post(Runnable task,long delay);void remove(Runnable task);}
 final MacroPlan plan;final Driver driver;final Scheduler scheduler;final LongSupplier clock;final Consumer<JSONObject> result;
 int completed;boolean active,inFlight;long deadline;
 private long waitingUntil,visibleSince=-1;
 private boolean arrived;
 private final JSONArray decisions=new JSONArray();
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
   if(action.optBoolean("await_app")){
    long now=clock.getAsLong();
    if(waitingUntil==0)waitingUntil=now+4000;
    if(now>=waitingUntil){finish("failed","App navigation timed out");return;}
    String foreground=driver.packageName();
    if(!expected.equals(foreground)){
     if(arrived||(!foreground.isEmpty()&&!foreground.equals(plan.actions.getJSONObject(0).getString("expect_package")))){
      finish("failed","Unexpected app during launch");return;
     }
     scheduler.post(advance,80);return;
    }
    arrived=true;
    if(!driver.visible(action.getString("target"))){visibleSince=-1;scheduler.post(advance,80);return;}
    if(visibleSince<0)visibleSince=now;
    if(now-visibleSince<120){scheduler.post(advance,120-(now-visibleSince));return;}
    waitingUntil=0;
   }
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
   long delay=MacroPlan.delay(action);
   if(action.has("cases")){
    long now=clock.getAsLong();
    if(waitingUntil==0)waitingUntil=now+5000;
    if(now>=waitingUntil){finish("failed","Condition timed out");return;}
    JSONArray cases=action.getJSONArray("cases");
    String condition=driver.condition(cases);
    if(condition==null){scheduler.post(advance,100);return;}
    waitingUntil=0;
    String target=null;
    for(int i=0;i<cases.length();i++){
     JSONObject branch=cases.getJSONObject(i);
     if(condition.equals(branch.getString("when")))target=branch.getString("target");
    }
    if(target==null)throw new IllegalArgumentException();
    decisions.put(new JSONObject().put("index",completed).put("when",condition).put("target",target));
    action=new JSONObject().put("type","tap_target").put("expect_package",expected)
        .put("target",target).put("expect_text",condition).put("cases",cases);
   }
   String text=MacroPlan.guard(action,"expect_text");
   if(!action.has("cases")&&!text.isEmpty()&&!driver.containsText(text)){finish("failed","Macro text guard failed");return;}
   int index=completed;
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
 JSONObject snapshot(String status,String error){try{return new JSONObject().put("type","tool_result").put("tool","macro").put("status",status).put("completed",completed).put("total",plan.count).put("decisions",decisions).put("in_flight",inFlight).put("error",error==null?"":error.substring(0,Math.min(512,error.length())));}catch(JSONException e){throw new IllegalStateException(e);}}
}
