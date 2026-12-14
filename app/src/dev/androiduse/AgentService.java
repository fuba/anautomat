package dev.androiduse;

import android.accessibilityservice.*;
import android.view.accessibility.*;
import android.view.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.net.*;

public class AgentService extends AccessibilityService {
 static final TickerState tickerState=new TickerState();public static AgentService instance; public static volatile String status="",liveText="";public static volatile boolean appVisible;long lastProgress;
 SandboxClient sandbox;MacroExecution macro;String sandboxTrace="",macroTrace="";JSONObject sandboxState=new JSONObject(),lastObservation=new JSONObject();int screenWidth,screenHeight;
 Handler handler=new Handler(); volatile boolean running=false;boolean paused=false,limitReached=false; final StepBudget budget=new StepBudget();final InferenceRetry retries=new InferenceRetry(); volatile int generation=0;int step=0; String goal=""; JSONArray history=new JSONArray(); FloatingMenu floating; UsageMeter meter=new UsageMeter(); DirectPlanner planner;
 protected void onServiceConnected(){tickerState.update(liveText,android.os.SystemClock.uptimeMillis(),false);instance=this;status=I18n.text(AgentService.this,"accessibility_connected");if(floating==null)floating=new FloatingMenu(this);}
 public void onConfigurationChanged(android.content.res.Configuration configuration){super.onConfigurationChanged(configuration);closeWeb();if(instance!=this||floating==null)return;boolean open=floating.panel!=null,concealed=floating.concealed;floating.destroy();floating=new FloatingMenu(this);if(open)floating.open();if(concealed)floating.conceal();}
 WebOverlay web;
 void closeWeb(){if(web!=null)web.close();}
 public void onAccessibilityEvent(AccessibilityEvent e){if(web!=null&&e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED)web.changed();}
 public void onInterrupt(){closeWeb();stopGoal(I18n.text(AgentService.this,"interrupted"));}
 public void onDestroy(){closeWeb();if(instance==this){stopGoal(I18n.text(AgentService.this,"service_stopped"));instance=null;}if(floating!=null){floating.destroy();floating=null;}super.onDestroy();}
 static final class Question {
  final String text;String draft="";
  Question(String text){this.text=text;}
 }
 Question pending;
 boolean wantImage;
 void ask(String text){
  pending=new Question(text);
  pauseGoal(I18n.text(this,"awaiting_answer"));
  if(floating!=null)floating.showQuestion();
 }
 void answer(Question question){
  if(!paused||question==null||pending!=question||question.draft.trim().isEmpty()||Connections.get(this).busy())return;
  try{
   remember(new JSONObject().put("type","user_answer").put("question",question.text).put("text",question.draft.trim()));
   question.draft="";pending=null;
   log(I18n.text(this,"answer_sent"));
   resumeGoal();
  }catch(JSONException ignored){log(I18n.text(this,"action_failed"));}
 }
 LogArchive archive(){return LogArchive.get(this);}
 String usage(){return meter.hasUsage()?meter.summary(I18n.text(AgentService.this,"usage_tokens"),I18n.text(AgentService.this,"remaining_tokens")):"";}
 void progress(String text){liveText=text;tickerState.update(text,android.os.SystemClock.uptimeMillis(),!appVisible&&(floating==null||floating.panel==null));}
 static void markTickerSeen(){tickerState.update(liveText,android.os.SystemClock.uptimeMillis(),false);if(instance!=null&&instance.floating!=null)instance.floating.ticker.setVisibility(android.view.View.INVISIBLE);}
 void log(String s){progress(s);RunLog.get(this).add(s);status=s+"\n"+status; if(status.length()>7000)status=status.substring(0,7000);}
 public void startGoal(String g){
  Connections config=Connections.get(this);
  if(g.trim().isEmpty()||running||pending!=null)return;
  synchronized(config){
   if(config.busy())return;
   if(!config.connected()){log(I18n.text(this,"please_sign_in"));return;}
   if(config.model().isEmpty()){log(I18n.text(this,"load_models"));return;}
   meter=new UsageMeter();planner=new DirectPlanner(this,meter);running=true;
  }
  closeWeb();wantImage=false;GoalSettings.goal(this,g);goal=g;paused=false;limitReached=false;budget.renew();retries.reset();generation++;step=0;
  history=new JSONArray();sandboxState=new JSONObject();lastObservation=new JSONObject();archive().begin(g);log(I18n.text(this,"start_prefix")+g);observe(generation);
 }
 public void stopGoal(String reason){pending=null;running=false;paused=false;limitReached=false;generation++;cancelAutomation(reason);DirectPlanner old=planner;planner=null;if(old!=null)new Thread(old::cancel).start(); log(reason);}
 public void pauseGoal(String reason){if(!running)return;running=false;paused=true;generation++;cancelAutomation(reason);DirectPlanner old=planner;planner=null;if(old!=null)new Thread(old::cancel).start();log(reason);}
 public void resumeGoal(){if(!paused||pending!=null||Connections.get(this).busy())return;retries.reset();paused=false;running=true;generation++;planner=new DirectPlanner(this,meter);log(I18n.text(AgentService.this,"resume_prefix")+goal);int id=generation;handler.postDelayed(()->observe(id),500);}
 public void continueGoal(){if(!limitReached||Connections.get(this).busy())return;limitReached=false;budget.renew();retries.reset();running=true;generation++;planner=new DirectPlanner(this,meter);log(I18n.text(AgentService.this,"continue_prefix")+goal);observe(generation);}
 void tree(AccessibilityNodeInfo n,JSONArray out,int depth)throws Exception{
  if(n==null||depth>18||out.length()>=350)return;
  if(n.isVisibleToUser()){
   Rect r=new Rect();n.getBoundsInScreen(r);JSONObject o=new JSONObject();
   if(n.isPassword())o.put("password",true);
   else{
    o.put("text",n.getText()==null?"":n.getText().toString());
    o.put("description",n.getContentDescription()==null?"":n.getContentDescription().toString());
    o.put("hint",n.getHintText()==null?"":n.getHintText().toString());
   }
   String cls=String.valueOf(n.getClassName());
   if(cls.endsWith("SurfaceView")||cls.endsWith("TextureView"))o.put("visual",true);
   o.put("id",n.getViewIdResourceName()==null?"":n.getViewIdResourceName());
   o.put("bounds",r.toShortString());o.put("editable",n.isEditable());o.put("clickable",n.isClickable());out.put(o);
  }
  for(int i=0;i<n.getChildCount()&&out.length()<350;i++)tree(n.getChild(i),out,depth+1);
 }
 void observe(int id){
  if(!running||id!=generation)return;
  if(floating!=null)floating.conceal();
  handler.postDelayed(()->capture(id),150);
 }
 void capture(int id){
  if(!running||id!=generation)return;
  if(budget.exhausted(GoalSettings.limit(this))){
   if(floating!=null)floating.reveal();
   stopGoal(I18n.text(this,"limit_message",GoalSettings.limit(this)));limitReached=true;return;
  }
  try{
   Point size=new Point();
   getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size);
   JSONObject request=new JSONObject().put("goal",goal).put("step",step).put("width",size.x).put("height",size.y);
   JSONArray nodes=new JSONArray();AccessibilityNodeInfo root=getRootInActiveWindow();
   if(root==null&&instance==this){
    for(AccessibilityWindowInfo w:getWindows())if(w.isFocused()&&w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION){root=w.getRoot();break;}
   }
   tree(root,nodes,0);
   request.put("package",root==null?"":String.valueOf(root.getPackageName())).put("nodes",nodes);
   boolean password=false;
   for(int i=0;i<nodes.length();i++)if(nodes.getJSONObject(i).optBoolean("password"))password=true;
   if(password||!Observation.needsImage(nodes,wantImage)){
    submitObservation(request,id,password?"unavailable":"nodes");return;
   }
   try{captureImage(request,id);}catch(RuntimeException unavailable){submitObservation(request,id,"unavailable");}
  }catch(Exception e){automationFailed(I18n.text(this,"observe_failed")+e.getMessage(),id);}
 }
 void captureImage(JSONObject request,int id){
  if(floating!=null)floating.bubble.setVisibility(View.INVISIBLE);
  takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
   public void onFailure(int code){submitObservation(request,id,"unavailable");}
   public void onSuccess(ScreenshotResult r){
    Bitmap raw=null,bitmap=null;
    try{
     if(!running||id!=generation)return;
     raw=Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(),r.getColorSpace());
     bitmap=raw.copy(Bitmap.Config.ARGB_8888,false);
     ByteArrayOutputStream bytes=new ByteArrayOutputStream();
     if(!bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes))throw new IOException();
     request.put("width",bitmap.getWidth()).put("height",bitmap.getHeight());
     request.put("image",Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP));
    }catch(Exception e){request.remove("image");}
    finally{r.getHardwareBuffer().close();if(raw!=null)raw.recycle();if(bitmap!=null)bitmap.recycle();}
    submitObservation(request,id,request.has("image")?"image":"unavailable");
   }
  });
 }
 void submitObservation(JSONObject request,int id,String vision){
  if(!running||id!=generation)return;
  if(floating!=null)floating.reveal();
  if("unavailable".equals(vision)&&request.optJSONArray("nodes").length()==0){
   automationFailed(I18n.text(this,"no_screen"),id);return;
  }
  try{
   JSONArray apps=new JSONArray();Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
   for(android.content.pm.ResolveInfo a:getPackageManager().queryIntentActivities(launcher,0)){
    apps.put(new JSONObject().put("package",a.activityInfo.packageName).put("label",a.loadLabel(getPackageManager())));
   }
   request.put("apps",apps).put("vision",vision);
   screenWidth=request.getInt("width");screenHeight=request.getInt("height");
   lastObservation=new JSONObject();
   for(java.util.Iterator<String> it=request.keys();it.hasNext();){
    String key=it.next();if(!key.equals("image"))lastObservation.put(key,request.get(key));
   }
   request.put("history",new JSONArray(history.toString())).put("sandbox_state",sandboxState).put("workspace_available",!archive().folder().isEmpty());
   budget.consume();log(I18n.text(this,vision.equals("image")?"observing_image":vision.equals("nodes")?"observing_step":"image_unavailable",++step));
   DirectPlanner current=planner;new Thread(()->send(request,id,current)).start();
  }catch(Exception e){automationFailed(I18n.text(this,"observe_failed")+e.getMessage(),id);}
 }
 void send(JSONObject request,int id,DirectPlanner current){if(current==null)return;try{JSONObject action=current.next(request,(kind,text)->handler.post(()->{if(!running||generation!=id)return;if(kind.equals("summary_done")){if(!text.trim().isEmpty())log(I18n.text(AgentService.this,"thinking_prefix")+text);}else if(kind.equals("phase")){log(I18n.text(AgentService.this,text));}else if(android.os.SystemClock.uptimeMillis()-lastProgress>500){progress(I18n.text(AgentService.this,"thinking_prefix")+text);lastProgress=android.os.SystemClock.uptimeMillis();}}));handler.post(()->{if(running&&generation==id){wantImage=false;retries.reset();execute(action,id);}});}catch(Exception e){handler.post(()->{if(running&&generation==id)inferenceFailed(e,id);});}}
 void inferenceFailed(Exception error,int id){if(!running||generation!=id)return;String reason=I18n.text(this,"inference_failed")+Connections.get(this).message(error,planner!=null&&planner.api);long delay=retries.nextDelay(error);if(delay>=0&&!budget.exhausted(GoalSettings.limit(this))){log(reason+"\n"+I18n.text(this,"retry_inference",retries.attempts(),InferenceRetry.MAX_RETRIES,(int)((delay+999)/1000)));handler.postDelayed(()->{if(running&&generation==id)observe(id);},delay);}else{pauseGoal(reason+"\n"+I18n.text(this,"error_paused"));if(floating!=null)floating.reveal();}}
 void execute(JSONObject a,int id){if(!running||id!=generation)return;if(floating!=null)floating.conceal();handler.postDelayed(()->executeNow(a,id),150);}
 void remember(JSONObject event){history.put(event);while(history.length()>40||(history.length()>1&&history.toString().length()>262144))history.remove(0);}
 void logSource(String code){for(int offset=0;offset<code.length();offset+=7000)RunLog.get(this).add("Starlark "+(offset/7000+1)+"/"+((code.length()+6999)/7000)+"\n"+code.substring(offset,Math.min(code.length(),offset+7000)));}
 void executeNow(JSONObject a,int id){
  if(!running||id!=generation){if(floating!=null)floating.reveal();return;}
  try{String type=a.getString("type");
   if(type.equals("show_overlay")){
    OverlayPlan plan=new OverlayPlan(a,screenWidth,screenHeight);
    if(!plan.pkg.equals(lastObservation.optString("package")))throw new IOException("Overlay target changed");
    JSONArray observed=lastObservation.getJSONArray("nodes");
    for(int i=0;i<observed.length();i++)if(observed.getJSONObject(i).optBoolean("password"))throw new IOException("Cannot overlay a password screen");
    if(floating!=null){floating.reveal();floating.close();}
    closeWeb();
    try{web=new WebOverlay(this,plan);web.show();}
    catch(Exception e){closeWeb();automationFailed(I18n.text(this,"overlay_failed"),id);return;}
    stopGoal(I18n.text(this,"overlay_shown"));return;
   }
   log(type+" • "+a.optString("reason"));remember(a);
   if(type.equals("ask_user")){ask(a.getString("text"));return;}
   if(type.equals("inspect_screen")){wantImage=true;observe(id);return;}
   if(type.equals("done")||type.equals("blocked")){if(floating!=null)floating.reveal();stopGoal(I18n.text(this,type.equals("done")?"completed_prefix":"blocked_prefix")+a.optString("reason"));return;}
   if(type.equals("run_code")){runCode(a,id);return;}
   if(type.equals("list_macros")||type.equals("read_macro")||type.equals("save_macro")){workspace(a,id);return;}
   if(type.equals("macro")){runMacro(new MacroPlan(a.getJSONArray("actions"),screenWidth,screenHeight),id);return;}
   performPrimitive(a,id,()->{if(floating!=null)floating.reveal();if(running&&generation==id)handler.postDelayed(()->observe(id),1000);},error->{if(floating!=null)floating.reveal();if(running&&generation==id)pauseGoal(I18n.text(this,"action_failed")+error);});
  }catch(Exception e){automationFailed(I18n.text(this,"action_failed")+e.getMessage(),id);}
 }
 void performPrimitive(JSONObject a,int id,Runnable success,java.util.function.Consumer<String> failure){
  if(!running||id!=generation)return;
  try{String expected=MacroPlan.guard(a,"expect_package"),expectedText=MacroPlan.guard(a,"expect_text");AccessibilityNodeInfo guardedRoot=null;if(!expected.isEmpty()||!expectedText.isEmpty()){AccessibilityNodeInfo current=getRootInActiveWindow();guardedRoot=current;if(!expected.isEmpty()&&(current==null||!expected.contentEquals(current.getPackageName()==null?"":current.getPackageName())))throw new Exception("App changed before operation");if(!expectedText.isEmpty()&&!visibleText(current,expectedText,0,new int[1]))throw new Exception("Visible text changed before operation");}String type=a.getString("type");switch(type){
   case "tap":case "long_press":case "swipe":Path p=new Path();p.moveTo((float)a.getDouble("x"),(float)a.getDouble("y"));if(type.equals("swipe"))p.lineTo((float)a.getDouble("x2"),(float)a.getDouble("y2"));GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,MacroPlan.gestureDuration(a))).build();
    if(!dispatchGesture(gesture,new GestureResultCallback(){public void onCompleted(GestureDescription d){success.run();}public void onCancelled(GestureDescription d){failure.accept(I18n.text(AgentService.this,"gesture_cancelled"));}},null))throw new Exception("Gesture rejected");return;
   case "text":AccessibilityNodeInfo root=getRootInActiveWindow();AccessibilityNodeInfo focus=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);if(focus==null||!focus.isEditable())throw new Exception(I18n.text(this,"focus_input"));Bundle text=new Bundle();text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,a.getString("text"));if(!focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text))throw new Exception("Text rejected");break;
   case "tap_target":UiTarget.click(UiTarget.find(guardedRoot==null?getRootInActiveWindow():guardedRoot,a.getString("target"),false));break;
   case "fill":AccessibilityNodeInfo target=UiTarget.find(guardedRoot==null?getRootInActiveWindow():guardedRoot,a.getString("target"),true);if(!target.isEnabled())throw new Exception("UI target is disabled");Bundle replacement=new Bundle();replacement.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,a.getString("text"));if(!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,replacement))throw new Exception("Target fill rejected");break;
   case "input_text":inputConnection().commitText(a.getString("text"),1,null);break;
   case "press_enter":android.accessibilityservice.InputMethod.AccessibilityInputConnection connection=inputConnection();long now=SystemClock.uptimeMillis();for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})connection.sendKeyEvent(new KeyEvent(now,now,action,KeyEvent.KEYCODE_ENTER,0,0,KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_SOFT_KEYBOARD));break;
   case "launch":Intent intent=getPackageManager().getLaunchIntentForPackage(a.getString("package"));if(intent==null)throw new Exception(I18n.text(this,"app_not_found"));startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));break;
   case "back":global(GLOBAL_ACTION_BACK);break;case "home":global(GLOBAL_ACTION_HOME);break;case "recents":global(GLOBAL_ACTION_RECENTS);break;case "notifications":global(GLOBAL_ACTION_NOTIFICATIONS);break;case "quick_settings":global(GLOBAL_ACTION_QUICK_SETTINGS);break;case "wait":break;default:throw new Exception("Unknown primitive");
  }success.run();}catch(Exception e){failure.accept(e.getMessage()==null?"Action failed":e.getMessage());}
 }
 void runCode(JSONObject action,int id)throws Exception{
  if(!AutomationSettings.codeEnabled(this))throw new Exception(I18n.text(this,"sandbox_disabled"));
  if(floating!=null)floating.reveal();log(I18n.text(this,"sandbox_running"));logSource(action.getString("code"));String trace=archive().recordCode(step,action);sandboxTrace=trace;SandboxClient current=new SandboxClient(this);sandbox=current;
  current.run(action.getString("code"),action.isNull("input")?"{}":action.getString("input"),lastObservation.toString(),sandboxState.toString(),(result,error)->{
   if(!running||generation!=id||sandbox!=current)return;sandbox=null;sandboxTrace="";
   try{if(result==null){JSONObject failed=new JSONObject().put("type","tool_result").put("tool","run_code").put("status","failed").put("error",error);remember(failed);archive().artifact(trace+".result.json","application/json",failed.toString(2));automationFailed(I18n.text(this,"sandbox_failed")+error,id);return;}
    JSONObject state=result.getJSONObject("state");if(state.toString().length()>SandboxEngine.MAX_STATE)throw new Exception("Sandbox state too large");JSONArray actions=result.getJSONArray("actions");MacroPlan plan=actions.length()==0?null:new MacroPlan(actions,screenWidth,screenHeight);
    sandboxState=new JSONObject(state.toString());JSONObject record=new JSONObject().put("type","tool_result").put("tool","run_code").put("status","completed").put("result",result.get("result")).put("logs",result.getString("logs")).put("macro_actions",actions.length());remember(record);log(I18n.text(this,"sandbox_result")+result.get("result"));if(!result.getString("logs").isEmpty())log(result.getString("logs").trim());
    archive().artifact(trace+".result.json","application/json",result.toString(2));
    if(plan!=null)runMacro(plan,id,trace);else handler.postDelayed(()->observe(id),150);
   }catch(Exception e){try{archive().artifact(trace+".result.json","application/json",new JSONObject().put("status","rejected").put("error",String.valueOf(e.getMessage())).toString());}catch(JSONException ignored){}automationFailed(I18n.text(this,"sandbox_failed")+e.getMessage(),id);}
  });
 }
 void workspace(JSONObject action,int id)throws Exception{
  if(!AutomationSettings.codeEnabled(this))throw new Exception(I18n.text(this,"sandbox_disabled"));
  if(floating!=null)floating.reveal();
  archive().workspace(action,()->running&&generation==id, (result,error)->handler.post(()->{
   if(!running||generation!=id)return;
   try{JSONObject record=new JSONObject().put("type","tool_result").put("tool",action.getString("type")).put("status",result==null?"failed":"completed");
    if(result==null)record.put("error",error);else record.put("result",result);remember(record);archive().artifact("step-"+step+"-"+java.util.UUID.randomUUID().toString().substring(0,8)+".workspace.json","application/json",record.toString());
    if(result==null){automationFailed(I18n.text(this,"workspace_failed")+error,id);return;}
    log(I18n.text(this,"workspace_completed")+action.getString("type")+(action.isNull("name")?"":" • "+action.optString("name")));observe(id);
   }catch(Exception e){automationFailed(I18n.text(this,"workspace_failed")+e.getMessage(),id);}
  }));
 }
 void runMacro(MacroPlan plan,int id){runMacro(plan,id,"step-"+step+"-"+java.util.UUID.randomUUID().toString().substring(0,8));}
 void runMacro(MacroPlan plan,int id,String trace){
  if(!running||id!=generation)return;macroTrace=trace;archive().artifact(trace+".macro.json","application/json",plan.actions.toString());MacroExecution[] current=new MacroExecution[1];
  MacroExecution run=new MacroExecution(plan,new MacroExecution.Driver(){
   public String packageName(){AccessibilityNodeInfo root=getRootInActiveWindow();return root==null?"":String.valueOf(root.getPackageName());}
   public boolean containsText(String text){return visibleText(getRootInActiveWindow(),text,0,new int[1]);}
   public void perform(JSONObject action,Runnable success,java.util.function.Consumer<String> failure){if(!running||generation!=id)return;log(I18n.text(AgentService.this,"macro_progress",current[0].completed+1,plan.count)+" • "+action.optString("type"));if(floating==null){performPrimitive(action,id,success,failure);return;}floating.conceal();handler.postDelayed(()->{if(!running||generation!=id)return;performPrimitive(action,id,()->{if(!running||generation!=id)return;floating.reveal();success.run();},error->{if(!running||generation!=id)return;floating.reveal();failure.accept(error);});},60);}
  },(task,delay)->handler.postDelayed(()->{if(running&&generation==id)task.run();},delay),SystemClock::uptimeMillis,result->{
   if(macro!=current[0]||!running||generation!=id)return;macro=null;macroTrace="";remember(result);archive().artifact(trace+".execution.json","application/json",result.toString());if(floating!=null)floating.reveal();
   if(result.optString("status").equals("completed")){log(I18n.text(this,"macro_completed",plan.count));handler.postDelayed(()->observe(id),300);}else automationFailed(I18n.text(this,"macro_failed")+result.optString("error"),id);
  });current[0]=run;macro=run;run.start();
 }
 static boolean visibleText(AccessibilityNodeInfo node,String expected,int depth,int[] count){if(node==null||depth>18||count[0]++>=350)return false;try{if(node.isVisibleToUser()){CharSequence text=node.getText(),description=node.getContentDescription();if((text!=null&&text.toString().contains(expected))||(description!=null&&description.toString().contains(expected)))return true;}for(int i=0;i<node.getChildCount();i++)if(visibleText(node.getChild(i),expected,depth+1,count))return true;}catch(RuntimeException ignored){}return false;}
 void automationFailed(String reason,int id){if(!running||generation!=id)return;if(floating!=null)floating.reveal();pauseGoal(reason+"\n"+I18n.text(this,"error_paused"));}
 void cancelAutomation(String reason){if(sandbox!=null){SandboxClient old=sandbox;sandbox=null;old.cancel();try{JSONObject result=new JSONObject().put("type","tool_result").put("tool","run_code").put("status","cancelled").put("error",reason);remember(result);if(!sandboxTrace.isEmpty())archive().artifact(sandboxTrace+".result.json","application/json",result.toString());}catch(JSONException ignored){}sandboxTrace="";}if(macro!=null){MacroExecution old=macro;macro=null;JSONObject result=old.cancel(reason);remember(result);if(!macroTrace.isEmpty())archive().artifact(macroTrace+".execution.json","application/json",result.toString());macroTrace="";}if(floating!=null)floating.reveal();}
 android.accessibilityservice.InputMethod.AccessibilityInputConnection inputConnection()throws Exception{if(Build.VERSION.SDK_INT<33)throw new Exception(I18n.text(this,"input_method_requires_13"));android.accessibilityservice.InputMethod method=getInputMethod();android.accessibilityservice.InputMethod.AccessibilityInputConnection connection=method==null?null:method.getCurrentInputConnection();if(connection==null)throw new Exception(I18n.text(this,"input_connection_missing"));return connection;}
 void global(int a)throws Exception{if(!performGlobalAction(a))throw new Exception("global action rejected");}
}
