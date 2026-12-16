package dev.androiduse;

import android.app.*;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.Arrays;
import java.util.concurrent.*;
import org.json.*;

/** Real accessibility selectors and actions, independent of interpreter startup. */
public final class UiTargetTests extends Instrumentation {
 public void onCreate(Bundle state){super.onCreate(state);start();}
 public void onStart(){Bundle result=new Bundle();int status=-1;Activity activity=null;try{
  activity=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));final Activity host=activity;
  EditText[] field={null};TextView[] outcome={null};
  runOnMainSync(()->{LinearLayout layout=new LinearLayout(host);layout.setOrientation(1);layout.setPadding(24,64,24,24);
   field[0]=new EditText(host);field[0].setHint("Result");field[0].setId(android.R.id.edit);layout.addView(field[0]);
   Button button=new Button(host);button.setText("Verify");button.setAllCaps(false);button.setContentDescription("Run verification");button.setOnClickListener(v->outcome[0].setText(field[0].getText().toString().equals("338350")?"PASS":"FAIL"));layout.addView(button);
   outcome[0]=new TextView(host);outcome[0].setText("WAITING");layout.addView(outcome[0]);
   for(int i=0;i<2;i++){Button duplicate=new Button(host);duplicate.setText("Duplicate");layout.addView(duplicate);}
   Button disabled=new Button(host);disabled.setText("Disabled");disabled.setAllCaps(false);disabled.setEnabled(false);layout.addView(disabled);
   TextView hidden=new TextView(host);hidden.setText("Hidden");hidden.setVisibility(android.view.View.GONE);layout.addView(hidden);host.setContentView(layout);
  });
  UiAutomation automation=getUiAutomation();android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;info.notificationTimeout=20;automation.setServiceInfo(info);waitForIdleSync();
  AccessibilityNodeInfo root=awaitFixture(automation,host.getPackageName());
  for(String label:new String[]{"Duplicate","Hidden","Missing"}){boolean rejected=false;try{UiTarget.find(root,label,false);}catch(Exception expected){rejected=true;}if(!rejected)throw new AssertionError("Unsafe target accepted: "+label);}
  UiTarget.find(root,"id:android:id/edit",true);UiTarget.find(root,"Verify",false);
  boolean disabledRejected=false;try{UiTarget.click(UiTarget.find(root,"Disabled",false));}catch(Exception expected){disabledRejected=true;}if(!disabledRejected)throw new AssertionError("Disabled target accepted");
  AccessibilityNodeInfo target=UiTarget.find(root,"Result",true);Bundle replacement=new Bundle();replacement.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"338350");
  if(!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,replacement))throw new AssertionError("Hint-targeted fill failed");
  UiTarget.click(UiTarget.find(automation.getRootInActiveWindow(),"Run verification",false));waitForIdleSync();android.os.SystemClock.sleep(100);
  runOnMainSync(()->{if(!outcome[0].getText().toString().equals("PASS"))throw new AssertionError("Description-targeted click failed");});
  runOnMainSync(()->{field[0].setShowSoftInputOnFocus(false);field[0].requestFocus();});
  result.putString("stream","PASS: exact labels, hints, descriptions, resource IDs, duplicate/hidden/missing rejection, real fill and click\n"+benchmark(host,automation));
 }catch(Throwable error){status=1;result.putString("stream","FAIL: "+error.getClass().getSimpleName()+": "+error.getMessage()+"\n");}finally{if(activity!=null){Activity host=activity;runOnMainSync(host::finish);}}finish(status,result);}

 private AccessibilityNodeInfo awaitFixture(UiAutomation automation,String pkg){
  long deadline=SystemClock.uptimeMillis()+5000;
  do{
   AccessibilityNodeInfo root=automation.getRootInActiveWindow();
   if(root!=null&&pkg.equals(String.valueOf(root.getPackageName()))
       &&!root.findAccessibilityNodeInfosByViewId("android:id/edit").isEmpty())return root;
   SystemClock.sleep(50);
  }while(SystemClock.uptimeMillis()<deadline);
  throw new AssertionError("No native test UI");
 }

 // Clock the actual action -> fresh accessibility tree path, without network or a floating menu.
 String benchmark(Activity host,UiAutomation automation)throws Exception{
  TimingService[] services=new TimingService[1];
  runOnMainSync(()->services[0]=new TimingService(host,automation));
  TimingService service=services[0];
  automation.setOnAccessibilityEventListener(event->{
   AccessibilityEvent copy=AccessibilityEvent.obtain(event);
   service.handler.post(()->{try{service.onAccessibilityEvent(copy);}finally{copy.recycle();}});
  });
  long[] times=new long[7];
  try{
   for(int i=0;i<times.length;i++){
    String value="sample-"+i;
    JSONObject action=new JSONObject().put("type","text").put("reason","Replace").put("text",value);
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{
     service.done=done;service.started=SystemClock.uptimeMillis();service.execute(action,1);
    });
    if(!done.await(4,TimeUnit.SECONDS))throw new AssertionError("Observation timeout");
    if(!service.observed.equals(value))throw new AssertionError("Stale field: "+service.observed);
    times[i]=service.elapsed;
   }
   Arrays.sort(times);
   CountDownLatch cancelled=new CountDownLatch(1);
   JSONObject wait=new JSONObject().put("type","wait").put("reason","Wait");
   runOnMainSync(()->{
    service.done=cancelled;
    service.execute(wait,1);
    service.pauseGoal("Pause during settle");
    service.running=true;service.generation++;
   });
   if(cancelled.await(1200,TimeUnit.MILLISECONDS))throw new AssertionError("Cancelled observation ran");
   return "Text to fresh tree (ms) "+Arrays.toString(times)+", median "+times[times.length/2]+"\n";
  }finally{
   automation.setOnAccessibilityEventListener(null);
   runOnMainSync(()->{service.running=false;service.handler.removeCallbacksAndMessages(null);});
  }
 }
 static final class TimingService extends AgentService {
  final UiAutomation automation;
  CountDownLatch done;
  long started,elapsed;
  String observed;
  TimingService(Activity host,UiAutomation automation){
   attachBaseContext(host);this.automation=automation;running=true;generation=1;
   try{lastObservation.put("package",host.getPackageName());}catch(JSONException e){throw new AssertionError(e);}
  }
  @Override void log(String text){}
  @Override public AccessibilityNodeInfo getRootInActiveWindow(){return automation.getRootInActiveWindow();}
  @Override void captureImage(JSONObject request,int id){throw new AssertionError("Unexpected screenshot");}
  @Override void submitObservation(JSONObject request,int id,String vision){
   elapsed=SystemClock.uptimeMillis()-started;
   observed="";
   JSONArray nodes=request.optJSONArray("nodes");
   for(int i=0;i<nodes.length();i++){
    JSONObject node=nodes.optJSONObject(i);
    if(node.optBoolean("editable"))observed=node.optString("text");
   }
   done.countDown();
  }
 }
}
