package dev.androiduse;

import android.accessibilityservice.*;
import android.view.accessibility.*;
import android.view.*;
import android.os.*;
import android.provider.Settings;
import android.provider.AlarmClock;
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
 public void onConfigurationChanged(android.content.res.Configuration configuration){super.onConfigurationChanged(configuration);if(clip!=null)clip.interrupt();if(gameSession!=null)gameSession.interrupt();closeWeb();if(instance!=this||floating==null)return;boolean open=floating.panel!=null,reading=floating.reading(),concealed=floating.concealed;floating.destroy();floating=new FloatingMenu(this);if(open)floating.open();if(reading)floating.showLog(true);if(concealed)floating.conceal();}
 WebOverlay web;
 void closeWeb(){if(web!=null)web.close();}
 PendingObservation pendingObservation;
 private String finishMarker,finishPackage;
 long lastScreenshot;
 boolean allowClips;
 String clipDraftJob="",decisionDraftJob="";
 boolean decisionRequired;
 private boolean recordedThisGoal;
 private String attemptedIn="",failureIn="";
 private int lastObservationWindow=-1;
 private boolean awaitingReview;
 private String recordNextIn="";
 private String clipStatus="";
 int observedWindow=-1;
 ScreenClip clip;
 private JSONObject loop;
 private JSONArray pages;
 private String expectedApp,previousLabels;
 private int pageIndex;
 private void finishReading(){
  pages=null;expectedApp=null;previousLabels=null;pageIndex=0;
 }
 private void openPage(String screen,int id)throws Exception{
  Intent intent=systemScreen(screen);
  if(pages!=null)expectedApp=intent.getPackage();
  pendingObservation=new PendingObservation(new JSONObject().put("type","system_page").put("package",intent.getPackage()),id);
  startActivity(intent);
  pendingObservation.completed();
 }
 private boolean readPage(JSONObject request,int id,boolean password)throws Exception{
  JSONArray nodes=request.getJSONArray("nodes");
  boolean safe=!password&&expectedApp.equals(request.optString("package"))&&!Observation.needsImage(nodes,false);
  JSONArray labels=safe?Observation.pageLabels(nodes):null;
  if(labels==null||labels.toString().equals(previousLabels)){
   noteFailure();
   remember(failure("read_screens","interrupted","Cannot reliably read "+pages.getString(pageIndex)));
   finishReading();return false;
  }
  previousLabels=labels.toString();
  remember(new JSONObject().put("type","tool_result").put("tool","read_screens").put("status","observed")
     .put("requested",pages.getString(pageIndex)).put("package",expectedApp).put("labels",labels));
  if(++pageIndex>=pages.length()){finishReading();return false;}
  try{openPage(pages.getString(pageIndex),id);}
  catch(Exception e){replan(id,"action_failed",failure("read_screens","failed","Screen unavailable"));}
  return true;
 }
 private int remaining,loopCompleted;
 private final java.util.Set<String> tapped=new java.util.HashSet<>();
 private String loopApp,loopNodes;
 private void endLoop(){
  if(loop!=null){
   try{
    int total=loop.getInt("steps");
    int confirmed=loopCompleted+(macro==null?0:macro.completed);
    if(confirmed<total)noteFailure();
    remember(new JSONObject().put("type","tool_result").put("tool","screen_loop")
        .put("status",confirmed==total?"completed":"interrupted").put("completed",confirmed)
        .put("total",total).put("in_flight",macro!=null&&macro.inFlight));
   }catch(JSONException ignored){}
  }
  loop=null;remaining=0;loopCompleted=0;tapped.clear();loopApp=null;loopNodes=null;
 }
 private boolean canLoop(JSONObject frame)throws Exception{
  JSONArray nodes=frame.getJSONArray("nodes");
  if(!"nodes".equals(frame.optString("vision"))||!loopApp.equals(frame.optString("package"))||loopApp.isEmpty()
      ||nodes.toString().equals(loopNodes)||Observation.needsImage(nodes,false))return false;
  for(int i=0;i<nodes.length();i++)if(nodes.getJSONObject(i).optBoolean("password"))return false;
  return true;
 }
 private boolean advanceLoop(JSONObject frame,int id)throws Exception{
  if(loop==null)return false;
  if(remaining==0||!AutomationSettings.codeEnabled(this)||!canLoop(frame)){
   endLoop();return false;
  }
  lastObservationWindow=observedWindow;
  if(allowClips&&observedWindow>=0&&ScreenClip.eligible(frame))frame.put("can_record",true);
  lastObservation=frame;step++;budget.consume();
  runCode(loop,id);
  return true;
 }
 public void onAccessibilityEvent(AccessibilityEvent e){
  boolean window=e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
  if(clip!=null&&window&&!clip.safe())clip.interrupt();
  if(gameSession!=null&&gameSession.ready&&window&&e.getPackageName()!=null
      &&!gameSession.pkg.contentEquals(e.getPackageName())&&!gameSession.safe())gameSession.interrupt();
  if(web!=null&&window)web.changed();
  if(macro!=null&&(window||e.getEventType()==AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED||e.getEventType()==AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED))macro.changed();
  PendingObservation pending=pendingObservation;
  if(pending==null||e.getPackageName()==null)return;
  String source=e.getPackageName().toString();
  if(source.equals(getPackageName())&&!source.equals(lastObservation.optString("package")))return;
  if(!window&&e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
      &&e.getEventType()!=AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED&&e.getEventType()!=AccessibilityEvent.TYPE_VIEW_SCROLLED)return;
  if(pending.settle.change(e.getEventTime(),SystemClock.uptimeMillis(),source,window))pending.schedule();
 }
 final class PendingObservation implements Runnable {
  final int id;
  final ScreenSettle settle;
  final boolean gesture;
  long scheduled=-1;
  PendingObservation(JSONObject action,int id){
   this.id=id;
   String type=action.optString("type");
   String target=(type.equals("launch")||type.equals("system_page"))?action.optString("package"):action.optString("expect_package",lastObservation.optString("package"));
   gesture=type.equals("multi_touch")||MacroPlan.gestureDuration(action)>0;
   settle=new ScreenSettle(type,target,SystemClock.uptimeMillis());
  }
  void schedule(){
   // A macro owns the clock until its final explicit delay has elapsed.
   if(macro!=null)return;
   long due=settle.due();
   if(due<0||due==scheduled)return;
   handler.removeCallbacks(this);
   scheduled=due;
   handler.postAtTime(this,due);
  }
  void completed(){
   if(this!=pendingObservation||!running||generation!=id)return;
   if(floating!=null)floating.reveal();
   // A recorded gesture and its clip share one follow-up observation.
   if(clip!=null&&gesture){
    pendingObservation=null;
    if(clip.complete)observe(id);
    return;
   }
   long now=SystemClock.uptimeMillis();
   settle.finish(now);
   if(lastObservation.optBoolean("game_preview")&&gesture)settle.limit(now+300);
   schedule();
  }
  public void run(){
   if(this!=pendingObservation||!running||generation!=id)return;
   long now=SystemClock.uptimeMillis();
   if(settle.waitingForApp("",now)){
    AccessibilityNodeInfo root=getRootInActiveWindow();
    if(settle.waitingForApp(root==null?"":String.valueOf(root.getPackageName()),now)){
     scheduled=now+60;
     handler.postAtTime(this,scheduled);
     return;
    }
   }
   pendingObservation=null;
   observe(id);
  }
 }
 public void onInterrupt(){closeWeb();stopGoal(I18n.text(AgentService.this,"interrupted"));}
 public void onDestroy(){closeWeb();if(instance==this){LiveMonitor.stop();stopGoal(I18n.text(AgentService.this,"service_stopped"));instance=null;}if(floating!=null){floating.destroy();floating=null;}super.onDestroy();}
 static final class Question {
  final String text;String draft="";boolean save=true;
  Question(String text){this.text=text;}
 }
 Question pending;
 long runStarted;
 String runId="",runJob="",instructionDraft="";
 JSONArray conversation=new JSONArray();
 void message(String kind,String text){
  if(runId.isEmpty()||text==null||text.trim().isEmpty())return;
  try{
   JSONObject event=new JSONObject().put("kind",kind).put("text",text).put("time",System.currentTimeMillis()).put("step",step);
   conversation.put(event);
   archive().chat(runId,event);
  }catch(JSONException ignored){}
 }
 // Keep follow-ups independent of the rolling tool history. Capture the context
 // once at send time so "that one" still refers to the same preceding exchange.
 private JSONArray updates=new JSONArray();
 void addRunContext(JSONObject request)throws JSONException{
  if(updates.length()>0)request.put("follow_ups",new JSONArray(updates.toString()));
 }
 private void retainInstruction(String text)throws JSONException{
  JSONArray before=new JSONArray();
  int first=conversation.length(),size=0;
  for(int i=first-1;i>=0&&first-i<=5;i--){
   JSONObject event=conversation.getJSONObject(i);
   String kind=event.optString("kind");
   if(kind.equals("instruction"))break;
   if(kind.equals("private"))continue;
   String value=WorkspaceJournal.shorten(event.optString("text"),600);
   if(size+value.length()>1800)break;
   size+=value.length();
   before.put(new JSONObject().put("kind",kind).put("text",value));
  }
  JSONArray ordered=new JSONArray();
  for(int i=before.length()-1;i>=0;i--)ordered.put(before.get(i));
  updates.put(new JSONObject().put("step",step).put("before",ordered).put("text",text));
  while(updates.length()>12||(updates.length()>1&&updates.toString().length()>24000))updates.remove(0);
 }
 void instruct(String input){
  String text=input.trim();
  if(text.isEmpty()||text.length()>2000||pending!=null||!(running||paused||limitReached))return;
  boolean resume=running;
  if(resume)pauseGoal(I18n.text(this,"new_instruction"));
  try{
   remember(new JSONObject().put("type","user_instruction").put("text",text));
   retainInstruction(text);message("instruction",text);instructionDraft="";
   armRecording(text);
   if(resume)resumeGoal();else message("status",I18n.text(this,"instruction_saved"));
  }catch(JSONException ignored){}
 }
 volatile boolean wantImage;
 private volatile GameFrame gameFrame;
 GameFrame.Icon icon;
 GameSession gameSession;
 private VisionBox region;

 private void endIcon(String status){
  if(icon==null)return;
  if(!status.equals("completed")&&!status.equals("cancelled"))noteFailure();
  try{
   remember(new JSONObject().put("type","tool_result").put("tool","tap_icon").put("status",status)
       .put("completed",icon.completed).put("total",icon.count).put("in_flight",icon.inFlight));
  }catch(JSONException ignored){}
  icon=null;
 }

 private void dispatchIcon(GameFrame.Icon plan,GameFrame frame,VisionBox hit,int id,long captured)throws Exception{
  if(icon!=plan||!running||id!=generation)return;
  if(budget.exhausted(GoalSettings.limit(this))){reachLimit();return;}
  AccessibilityNodeInfo root=getRootInActiveWindow();
  JSONArray nodes=new JSONArray();
  tree(root,nodes,0);
  if(root==null||!frame.pkg.equals(String.valueOf(root.getPackageName()))
     ||!GameFrame.eligible(new JSONObject().put("package",frame.pkg).put("nodes",nodes),true)
     ||SystemClock.uptimeMillis()-captured>500){
   endIcon("screen changed");observe(id);return;
  }
  VisionBox target=hit.nativeBox(frame.w,frame.h,frame.width,frame.height);
  JSONObject tap=new JSONObject().put("type","tap").put("reason","Matched icon").put("expect_package",frame.pkg)
      .put("x",target.x+target.w/2).put("y",target.y+target.h/2);
  Protocol.validateAction(tap,frame.width,frame.height);
  budget.consume();step++;plan.inFlight=true;
  performPrimitive(tap,id,()->{
   if(!running||generation!=id||icon!=plan)return;
   plan.inFlight=false;plan.completed++;
   if(floating!=null)floating.reveal();
   log(I18n.text(this,"macro_progress",plan.completed,plan.count)+" \u2022 tap_icon");
   if(plan.completed==plan.count)endIcon("completed");
   handler.postDelayed(()->observe(id),120);
  },error->{
   if(!running||generation!=id||icon!=plan)return;
   endIcon("dispatch failed");replan(id,"action_failed",failure("tap_icon","failed",error));
  });
 }
 void ask(String text){
  pending=new Question(text);message("question",text);
  pauseGoal(I18n.text(this,"awaiting_answer"));
  if(floating!=null)floating.showQuestion();
 }
 void answer(Question question){
  if(!paused||question==null||pending!=question||question.draft.trim().isEmpty()||Connections.get(this).busy())return;
  try{
   remember(new JSONObject().put("type","user_answer").put("question",question.text).put("text",question.draft.trim()));
   if(question.save)try{book().rememberAnswer(question.text,question.draft.trim());}
   catch(Exception e){log(I18n.text(this,"memory_failed"));}
   if(question.save)message("user",question.draft.trim());
   else message("private",I18n.text(this,"private_reply"));
   question.draft="";pending=null;
   log(I18n.text(this,"answer_sent"));
   resumeGoal();
  }catch(JSONException ignored){log(I18n.text(this,"action_failed"));}
 }
 WorkspaceBook book(){return WorkspaceBook.get(this);}
 LogArchive archive(){return LogArchive.get(this);}
 String usage(){return meter.hasUsage()?meter.summary(I18n.text(AgentService.this,"usage_tokens"),I18n.text(AgentService.this,"remaining_tokens")):"";}
 void progress(String text){liveText=text;tickerState.update(text,android.os.SystemClock.uptimeMillis(),!appVisible&&(floating==null||floating.panel==null));}
 static void markTickerSeen(){tickerState.update(liveText,android.os.SystemClock.uptimeMillis(),false);if(instance!=null&&instance.floating!=null)instance.floating.ticker.setVisibility(android.view.View.INVISIBLE);}
 void log(String s){progress(s);RunLog.get(this).add(s);status=s+"\n"+status; if(status.length()>7000)status=status.substring(0,7000);}
 void startClipPolicy(){
  allowClips=!clipDraftJob.isEmpty()&&clipDraftJob.equals(book().jobId());
  clipDraftJob="";
  recordedThisGoal=false;
  attemptedIn=failureIn="";awaitingReview=false;
  recordNextIn="";
  clipStatus="";
 }
 // Review only the window where the attempt was made. Never carry a failed
 // action's recording request over to a newly opened app or a later Goal.
 void noteFailure(){
  if(!running||!allowClips||!lastObservation.optBoolean("can_record")||awaitingReview)return;
  failureIn=lastObservation.optString("package","");
 }
 private void reviewFailure(int id)throws JSONException{
  failureIn="";attemptedIn="";
  awaitingReview=true;
  executeNow(new JSONObject().put("type","record_screen").put("seconds",15)
    .put("reason",I18n.text(this,"clip_failure")),id);
 }
 void armRecording(String instruction){
  recordNextIn="";
  if(ScreenClip.declined(instruction)){
   allowClips=false;
   log(I18n.text(this,"clip_off"));return;
  }
  if(!ScreenClip.requested(instruction))return;
  if(allowClips&&lastObservation.optBoolean("can_record"))
   recordNextIn=lastObservation.optString("package","");
  String status=I18n.text(this,!allowClips?"clip_disabled":recordNextIn.isEmpty()?"clip_waiting":"clip_armed");
  log(status);message("status",status);
 }
 String recordingState(){
  if(!allowClips)return "clip_off";
  return recordNextIn.isEmpty()?"clip_on":"clip_next";
 }
 public void startGoal(String g){
  Connections config=Connections.get(this);
  if(g.trim().isEmpty()||running||paused||limitReached||pending!=null)return;
  if(book().unavailable){log(I18n.text(this,"memory_failed"));return;}
  synchronized(config){
   if(config.busy())return;
   if(!config.connected()){log(I18n.text(this,"please_sign_in"));return;}
   if(config.model().isEmpty()){log(I18n.text(this,"load_models"));return;}
   meter=new UsageMeter();planner=new DirectPlanner(this,meter);running=true;
  }
  decisionRequired=planner.api&&!decisionDraftJob.isEmpty()&&decisionDraftJob.equals(book().jobId());
  decisionDraftJob="";
  LiveMonitor.event("RUN","START");
  startClipPolicy();
  planner.prepare();
  closeWeb();launchers=null;wantImage=false;GoalSettings.goal(this,g);goal=g;paused=false;limitReached=false;budget.renew();retries.reset();generation++;step=0;
  updates=new JSONArray();history=new JSONArray();sandboxState=new JSONObject();lastObservation=new JSONObject();runStarted=System.currentTimeMillis();runId=archive().begin(g,book());runJob=book().jobId();conversation=new JSONArray();instructionDraft="";log(I18n.text(this,"start_prefix")+g);observeAfterComposer();
 }
 void reachLimit(){
  pauseGoal(I18n.text(this,"limit_message",GoalSettings.limit(this)));
  paused=false;limitReached=true;
 }
 public void stopGoal(String reason){
  decisionRequired=false;
  if(running||paused||limitReached)LiveMonitor.event("RUN","END");
  allowClips=false;
  if(running||paused||limitReached)message("end",reason);
  updates=new JSONArray();instructionDraft="";pending=null;running=false;paused=false;limitReached=false;generation++;cancelAutomation(reason);DirectPlanner old=planner;planner=null;if(old!=null)new Thread(old::cancel).start(); log(reason);}
 public void pauseGoal(String reason){if(!running)return;LiveMonitor.event("RUN","PAUSE");
  if(pending==null&&!reason.equals(I18n.text(this,"new_instruction")))message("status",reason);
  running=false;paused=true;generation++;cancelAutomation(reason);DirectPlanner old=planner;planner=null;if(old!=null)new Thread(old::cancel).start();log(reason);}
 public void resumeGoal(){if(!paused||pending!=null||Connections.get(this).busy())return;LiveMonitor.event("RUN","RESUME");retries.reset();paused=false;running=true;generation++;planner=new DirectPlanner(this,meter);planner.prepare();log(I18n.text(AgentService.this,"resume_prefix")+goal);int id=generation;handler.postDelayed(()->observe(id),500);}
 public void continueGoal(){if(!limitReached||Connections.get(this).busy())return;limitReached=false;budget.renew();retries.reset();running=true;generation++;planner=new DirectPlanner(this,meter);planner.prepare();log(I18n.text(AgentService.this,"continue_prefix")+goal);observeAfterComposer();}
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
 void observeAfterComposer(){
  // Let the composer and keyboard release focus before reading the target app.
  int id=generation;
  handler.postDelayed(()->observe(id),150);
 }
 void observe(int id){
  if(!running||id!=generation)return;
  boolean panel=floating!=null&&floating.panel!=null&&!floating.concealed;
  if(floating!=null)floating.conceal();
  handler.postDelayed(()->capture(id),panel?150:0);
 }
 void capture(int id){
  if(!running||id!=generation)return;
  if(finishMarker==null&&budget.exhausted(GoalSettings.limit(this))){
   if(floating!=null)floating.reveal();
   reachLimit();return;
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
   observedWindow=root==null?-1:root.getWindowId();
   if(clip!=null&&(!clip.safe()||!ScreenClip.eligible(request))){clip.interrupt();return;}
   if(finishMarker!=null){
    String marker=finishMarker;finishMarker=null;
    if(PlannerAction.verified(finishPackage,marker,request)){
     if(floating!=null)floating.reveal();
     stopGoal(I18n.text(this,"completed_prefix")+marker);return;
    }
    noteFailure();
    if(budget.exhausted(GoalSettings.limit(this))){
     if(floating!=null)floating.reveal();
     reachLimit();return;
    }
   }
   boolean password=false;
   for(int i=0;i<nodes.length();i++)if(nodes.getJSONObject(i).optBoolean("password"))password=true;
   if(pages!=null&&readPage(request,id,password))return;
   if(loop!=null){
    request.put("vision",password?"unavailable":"nodes");
    if(advanceLoop(request,id))return;
   }
   if(decisionRequired){
    if(planner==null||!planner.api){automationFailed(I18n.text(this,"decision_key"),id);return;}
    if(observedWindow<0||!DecisionPlan.available(request)){
     automationFailed(I18n.text(this,"decision_unavailable"),id);return;
    }
    request.put("decision_required",true);
   }
   if(password||!Observation.needsImage(nodes,decisionRequired||wantImage||icon!=null||region!=null||clip!=null)){
    submitObservation(request,id,password?"unavailable":"nodes");return;
   }
   // Re-read the tree (including the password check) after hiding the overlay
   // or waiting for Android's screenshot rate limit.
   long delay=lastScreenshot+350-SystemClock.uptimeMillis();
   if(floating!=null&&floating.bubble.getVisibility()==View.VISIBLE){
    floating.bubble.setVisibility(View.INVISIBLE);
    delay=Math.max(delay,50);
   }
   if(delay>0){handler.postDelayed(()->capture(id),delay);return;}
   try{captureImage(request,id);}catch(RuntimeException unavailable){submitObservation(request,id,"unavailable");}
  }catch(Exception e){automationFailed(I18n.text(this,"observe_failed")+e.getMessage(),id);}
 }
 void captureImage(JSONObject request,int id){
  long requested=SystemClock.uptimeMillis();
  takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
   public void onFailure(int code){
    if(code==ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT)lastScreenshot=requested;
    submitObservation(request,id,"unavailable");
   }
   public void onSuccess(ScreenshotResult r){
    lastScreenshot=requested;
    GameFrame.Icon plan=icon;
    VisionBox detail=region;
    GameFrame prior=gameFrame;
    boolean nativeSize=wantImage;
    new Thread(()->encodeImage(r,request,id,prior,detail,plan,nativeSize,requested),"Screen capture").start();
   }
  });
 }
 void encodeImage(ScreenshotResult r,JSONObject request,int id,GameFrame prior,VisionBox detail,
                  GameFrame.Icon plan,boolean nativeSize,long captured){
  Bitmap raw=null,bitmap=null;
  GameFrame frame=null;
  VisionBox match=null;
  try{
   if(!running||id!=generation)return;
   raw=Bitmap.wrapHardwareBuffer(r.getHardwareBuffer(),r.getColorSpace());
   bitmap=raw.copy(Bitmap.Config.ARGB_8888,false);
   if(detail!=null&&prior!=null&&prior.pkg.equals(request.optString("package"))
      &&GameFrame.eligible(request,true)
      &&prior.width==bitmap.getWidth()&&prior.height==bitmap.getHeight()){
    encodeRegion(bitmap,request,detail);
   }else{
    if(plan!=null&&GameFrame.eligible(request,true)&&plan.base.pkg.equals(request.optString("package"))
       &&bitmap.getWidth()==plan.base.width&&bitmap.getHeight()==plan.base.height){
     Bitmap preview=Bitmap.createScaledBitmap(bitmap,plan.base.w,plan.base.h,true);
     try{
      frame=new GameFrame(preview,request);
      match=plan.locate(frame);
     }finally{if(preview!=bitmap)preview.recycle();}
    }
    if(request.optBoolean("decision_required"))encodeMapping(bitmap,request);
    else if(match==null)frame=encodeFrame(bitmap,request,true,!nativeSize);
   }
  }catch(Exception e){
   for(String key:new String[]{"image","preview_width","preview_height","jpeg","game_preview","region_x","region_y"})request.remove(key);
   frame=null;
  }finally{r.getHardwareBuffer().close();if(raw!=null)raw.recycle();if(bitmap!=null)bitmap.recycle();}
  GameFrame current=frame;
  VisionBox hit=match;
  handler.post(()->acceptFrame(request,id,plan,current,hit,captured));
 }
 void acceptFrame(JSONObject request,int id,GameFrame.Icon plan,GameFrame current,VisionBox hit,long captured){
   if(!running||id!=generation||plan!=icon)return;
   region=null;gameFrame=current;
   if(plan!=null&&hit!=null){
    try{dispatchIcon(plan,current,hit,id,captured);}
    catch(Exception e){endIcon("failed");automationFailed(I18n.text(this,"action_failed")+e.getMessage(),id);}
    return;
   }
   submitObservation(request,id,request.has("image")?"image":"unavailable");
 }
 static void encodeRegion(Bitmap bitmap,JSONObject request,VisionBox box)throws Exception{
  Bitmap detail=Bitmap.createBitmap(bitmap,box.x,box.y,box.w,box.h);
  try{
   request.put("width",bitmap.getWidth()).put("height",bitmap.getHeight())
       .put("region_x",box.x).put("region_y",box.y).put("preview_width",box.w).put("preview_height",box.h);
   compressFrame(detail,request,textured(detail));
  }finally{if(detail!=bitmap)detail.recycle();}
 }
 // Sparse text screens benefit from lossless compression. Sample horizontal
 // neighbours on busy screens to avoid encoding photographs as large PNGs.
 static boolean textured(Bitmap bitmap){
  int w=bitmap.getWidth(),h=bitmap.getHeight();
  if((long)w*h<512000||w<2)return false;
  int[] row=new int[w];int changes=0,samples=0;
  for(int y=h/64;y<h;y+=Math.max(1,h/32)){
   bitmap.getPixels(row,0,w,0,y,w,1);
   for(int x=1;x<w;x+=7){
    int a=row[x-1],b=row[x];
    int delta=Math.abs(Color.red(a)-Color.red(b))+Math.abs(Color.green(a)-Color.green(b))+Math.abs(Color.blue(a)-Color.blue(b));
    if(delta>4)changes++;
    samples++;
   }
  }
  return changes*4>samples;
 }
 static void encodeMapping(Bitmap bitmap,JSONObject request)throws Exception{
  int w=bitmap.getWidth(),h=bitmap.getHeight();
  double scale=Math.min(1,1024.0/Math.max(w,h));
  int pw=Math.max(1,(int)Math.round(w*scale)),ph=Math.max(1,(int)Math.round(h*scale));
  Bitmap source=Bitmap.createScaledBitmap(bitmap,pw,ph,true);
  try{
   compressFrame(source,request,true);
   request.put("width",w).put("height",h).put("preview_width",pw).put("preview_height",ph);
  }finally{if(source!=bitmap)source.recycle();}
 }
 static GameFrame encodeFrame(Bitmap bitmap,JSONObject request,boolean adaptive,boolean preview)throws Exception{
  request.remove("game_preview");request.remove("region_x");request.remove("region_y");
  request.remove("preview_width");request.remove("preview_height");
  boolean jpeg=adaptive&&textured(bitmap);
  boolean game=adaptive&&preview&&GameFrame.eligible(request,jpeg);
  int edge=game?GameFrame.EDGE:1024;
  int w=bitmap.getWidth(),h=bitmap.getHeight();
  Bitmap source=bitmap;
  try{
   if((game||jpeg)&&preview&&Math.max(w,h)>edge){
    double scale=(double)edge/Math.max(w,h);
    int pw=Math.max(1,(int)Math.round(w*scale)),ph=Math.max(1,(int)Math.round(h*scale));
    source=Bitmap.createScaledBitmap(bitmap,pw,ph,true);
    request.put("preview_width",pw).put("preview_height",ph);
   }
   compressFrame(source,request,jpeg);
   request.put("width",w).put("height",h);
   if(game&&request.has("preview_width")){
    request.put("game_preview",true);
    return new GameFrame(source,request);
   }
   return null;
  }finally{if(source!=bitmap)source.recycle();}
 }
 static void compressFrame(Bitmap bitmap,JSONObject request,boolean jpeg)throws Exception{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream(128*1024);
  if(!bitmap.compress(jpeg?Bitmap.CompressFormat.JPEG:Bitmap.CompressFormat.PNG,jpeg?90:100,bytes))throw new IOException();
  if(jpeg)request.put("jpeg",true);else request.remove("jpeg");
  request.put("image",Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP));
 }
 private JSONArray launchers;
 private long launcherExpiry;
 private JSONArray launcherApps()throws JSONException{
  long now=SystemClock.elapsedRealtime();
  if(launchers!=null&&now<launcherExpiry)return launchers;
  JSONArray apps=new JSONArray();
  Intent launcher=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
  for(android.content.pm.ResolveInfo a:getPackageManager().queryIntentActivities(launcher,0)){
   apps.put(new JSONObject().put("package",a.activityInfo.packageName).put("label",a.loadLabel(getPackageManager())));
  }
  launchers=apps;launcherExpiry=now+30000;return apps;
 }
 void submitObservation(JSONObject request,int id,String vision){
  if(!running||id!=generation)return;
  endIcon("no unique match");
  region=null;
  if(!request.optBoolean("game_preview"))gameFrame=null;
  if(floating!=null)floating.reveal();
  if(decisionRequired&&(!"image".equals(vision)||!request.has("image"))){
   automationFailed(I18n.text(this,"decision_image"),id);return;
  }
  if("unavailable".equals(vision)&&request.optJSONArray("nodes").length()==0){
   automationFailed(I18n.text(this,"no_screen"),id);return;
  }
  try{
   request.put("apps",launcherApps()).put("vision",vision);
   if(clip!=null&&(!clip.complete||!clip.safe()||!clip.pkg.equals(request.optString("package"))
      ||!ScreenClip.eligible(request)||!request.has("image"))){clip.interrupt();return;}
   if(allowClips){
    String blocked=observedWindow<0?"clip_no_window":ScreenClip.blocked(request);
    if(blocked.isEmpty())request.put("can_record",true);
    String state=blocked.isEmpty()?"clip_ready":blocked;
    if(!state.equals(clipStatus)){log(I18n.text(this,state));clipStatus=state;}
   }
   screenWidth=request.getInt("width");screenHeight=request.getInt("height");
   boolean allowed=request.optBoolean("can_record");
   boolean same=allowed&&lastObservationWindow==observedWindow;
   boolean attempted=same&&!attemptedIn.isEmpty()&&attemptedIn.equals(request.optString("package"));
   boolean failed=same&&!failureIn.isEmpty()&&failureIn.equals(request.optString("package"));
   failureIn="";
   if(attempted&&!failed)request.put("check_result",true);
   if(clip!=null&&(awaitingReview||attempted||failed||clip.fromDecision)){
    awaitingReview=true;
    request.put("review_clip",true);
   }
   lastObservationWindow=observedWindow;
   lastObservation=new JSONObject();
   for(java.util.Iterator<String> it=request.keys();it.hasNext();){
    String key=it.next();if(!key.equals("image"))lastObservation.put(key,request.get(key));
   }
   addRunContext(request);
   if(failed&&clip==null){reviewFailure(id);return;}
   // Observe movement before the planner can choose a single-frame action or enter play_game.
   // Reuse this observation's step. Only the fresh screen after capture is submitted.
   if(clip==null&&!recordedThisGoal&&allowed&&request.optBoolean("game_preview")){
    executeNow(new JSONObject().put("type","record_screen").put("seconds",15)
      .put("reason",I18n.text(this,"clip_first")),id);
    if(attempted&&running&&generation==id)attemptedIn=request.optString("package");
    return;
   }
   if(clip!=null){
    request.put("recorded_frames",clip.frames.length()).put("clip",clip.frames);
    remember(new JSONObject().put("type","tool_result").put("tool","record_screen").put("frames",clip.frames.length()));
    String attached=I18n.text(this,"clip_attached",clip.frames.length());
    log(attached);message("status",attached);
    clip.cancel();
   }
   if(!recordNextIn.isEmpty()){
    if(recordNextIn.equals(request.optString("package"))&&request.optBoolean("can_record"))
     request.put("record_next_gesture",true);
    else recordNextIn="";
   }
   request.put("history",new JSONArray(history.toString())).put("sandbox_state",sandboxState).put("workspace_available",true)
       .put("workspace",book().context());
   if(decisionRequired)log(I18n.text(this,"decision_mapping"));
   LiveMonitor.event("OBSERVE",vision.equals("image")?"IMAGE":"UI");
   budget.consume();log(I18n.text(this,vision.equals("image")?"observing_image":vision.equals("nodes")?"observing_step":"image_unavailable",++step));
   DirectPlanner current=planner;new Thread(()->send(request,id,current)).start();
  }catch(Exception e){automationFailed(I18n.text(this,"observe_failed")+e.getMessage(),id);}
 }
 void send(JSONObject request,int id,DirectPlanner current){if(current==null)return;try{JSONObject action=current.next(request,gameFrame,(kind,text)->handler.post(()->{if(!running||generation!=id)return;if(kind.equals("summary_done")){if(!text.trim().isEmpty())log(I18n.text(AgentService.this,"thinking_prefix")+text);}else if(kind.equals("phase")){log(I18n.text(AgentService.this,text));}else if(android.os.SystemClock.uptimeMillis()-lastProgress>500){progress(I18n.text(AgentService.this,"thinking_prefix")+text);lastProgress=android.os.SystemClock.uptimeMillis();}}));handler.post(()->{if(running&&generation==id){wantImage=false;retries.reset();execute(action,id);}});}catch(Exception e){handler.post(()->{if(running&&generation==id)inferenceFailed(e,id);});}}
 void inferenceFailed(Exception error,int id){
  if(!running||generation!=id)return;
  if(decisionRequired&&error instanceof PlannerAction.Rejected){
   automationFailed(I18n.text(this,"decision_invalid")+" "+error.getMessage(),id);return;
  }
  if(awaitingReview){
   // An invalid or interrupted review must not execute a stale proposed action.
   automationFailed(I18n.text(this,"clip_review_failed"),id);return;
  }
  if(error instanceof PlannerAction.Rejected){
   retries.reset();wantImage=false;
   replan(id,"action_failed",failure(((PlannerAction.Rejected)error).tool,"rejected",error.getMessage()));
   return;
  }
  String reason=I18n.text(this,"inference_failed")+Connections.get(this).message(error,planner!=null&&planner.api);long delay=retries.nextDelay(error);if(delay>=0&&!budget.exhausted(GoalSettings.limit(this))){log(reason+"\n"+I18n.text(this,"retry_inference",retries.attempts(),InferenceRetry.MAX_RETRIES,(int)((delay+999)/1000)));handler.postDelayed(()->{if(running&&generation==id)observe(id);},delay);}else{pauseGoal(reason+"\n"+I18n.text(this,"error_paused"));if(floating!=null)floating.reveal();}}
 void execute(JSONObject a,int id){
  if(!running||id!=generation)return;
  String type=a.optString("type");
  if(type.equals("review_failure")){
   remember(a);
   try{reviewFailure(id);}catch(JSONException invalid){automationFailed(I18n.text(this,"clip_review_failed"),id);}
   return;
  }
  if(awaitingReview){
   JSONObject review=a.optJSONObject("_clip_review");
   if(review==null){automationFailed(I18n.text(this,"clip_review_failed"),id);return;}
   a.remove("_clip_review");
   String summary=I18n.text(this,"clip_review",review.optString("observed"),review.optString("adjustment"));
   LiveMonitor.event("REVIEW","ADJUST");
   log(summary);message("status",summary);
   remember(review);
   awaitingReview=false;
  }
  if((!MacroPlan.TYPES.contains(type)&&!type.equals("multi_touch")&&!type.equals("macro")&&!type.equals("open_screen")&&!type.equals("read_screens"))||type.equals("wait")){executeNow(a,id);return;}
  beforeInput(a,id,()->executeNow(a,id));
 }
 void beforeInput(JSONObject action,int id,Runnable task){
  if(floating==null){task.run();return;}
  boolean panel=floating.panel!=null&&!floating.concealed;
  boolean gesture="multi_touch".equals(action.optString("type"))||MacroPlan.gestureDuration(action)>0;
  if("tap_target".equals(action.optString("type"))&&loop==null&&!action.has("cases")){
   try{gesture=UiTarget.webButton(UiTarget.find(getRootInActiveWindow(),action.getString("target"),false))!=null;}
   catch(Exception ignored){/* Normal dispatch will recheck the target. */}
  }
  floating.conceal();
  if(gesture)floating.bubble.setVisibility(View.INVISIBLE);
  long delay=panel?150:gesture?50:0;
  handler.postDelayed(()->{if(running&&generation==id)task.run();},delay);
 }
 void remember(JSONObject event){history.put(event);while(history.length()>40||(history.length()>1&&history.toString().length()>262144))history.remove(0);}
 void logSource(String code){for(int offset=0;offset<code.length();offset+=7000)RunLog.get(this).add("Starlark "+(offset/7000+1)+"/"+((code.length()+6999)/7000)+"\n"+code.substring(offset,Math.min(code.length(),offset+7000)));}
 void executeNow(JSONObject a,int id){
  if(!running||id!=generation)return;
  try{String type=a.getString("type");
   boolean attempt=MacroPlan.TYPES.contains(type)||type.equals("macro")||type.equals("multi_touch")
      ||type.equals("tap_icon")||(type.equals("play_game")||type.equals("decision_loop"))||type.equals("run_code")||type.equals("screen_loop");
   attemptedIn=attempt&&allowClips?lastObservation.optString("package",""):"";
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
   boolean canRecordGesture=PlannerAction.recordsGesture(type);
   if(canRecordGesture&&allowClips&&lastObservation.optBoolean("can_record")&&!recordNextIn.isEmpty()
      &&recordNextIn.equals(lastObservation.optString("package"))&&!a.has("record_seconds"))a.put("record_seconds",15);
   if(!type.equals("ask_user")&&!type.equals("done")&&!type.equals("blocked"))message("action",a.optString("reason"));
   LiveMonitor.action(type);
   log(type+" • "+a.optString("reason"));remember(a);
   if(type.equals("ask_user")){ask(a.getString("text"));return;}
   if(type.equals("record_screen")){
    if(budget.exhausted(GoalSettings.limit(this))){reachLimit();return;}
    recordedThisGoal=true;
    clip=new ScreenClip(this,id,a.getInt("seconds"));clip.begin();return;
   }
   if(canRecordGesture&&a.has("record_seconds")){
    if(budget.exhausted(GoalSettings.limit(this))){reachLimit();return;}
    recordedThisGoal=true;recordNextIn="";
    clip=new ScreenClip(this,id,a.getInt("record_seconds"));
    clip.begin();
    if(!running||generation!=id)return;
   }
   if(type.equals("multi_touch")){
    if(gameFrame==null||!gameFrame.pkg.equals(lastObservation.optString("package")))throw new IOException("Game changed");
    GameButtons buttons=GameButtons.read(a,lastObservation);
    GestureDescription gesture=GameGesture.build(this,gameFrame.pkg,buttons,(1<<buttons.x.length)-1);
    PendingObservation pending=pendingObservation=new PendingObservation(a,id);
    if(!dispatchGesture(gesture,new GestureResultCallback(){
     public void onCompleted(GestureDescription d){pending.completed();}
     public void onCancelled(GestureDescription d){
      if(pending==pendingObservation&&running&&generation==id)automationFailed(I18n.text(AgentService.this,"gesture_cancelled"),id);
     }
    },null)){
     replan(id,"action_failed",failure(type,"failed","Gesture rejected"));return;
    }
    return;
   }
   if(type.equals("play_game")||type.equals("decision_loop")){
    String pkg=lastObservation.optString("package");
    boolean decision=type.equals("decision_loop");
    if(decision){
     if(!Connections.get(this).apiSelected()){automationFailed(I18n.text(this,"decision_key"),id);return;}
     if(gameSession!=null||observedWindow<0||!DecisionPlan.canMap(lastObservation)){
      automationFailed(I18n.text(this,"decision_unavailable"),id);return;
     }
     log(I18n.text(this,"decision_confirm"));
    }else if(gameFrame==null||!gameFrame.pkg.equals(pkg)||gameSession!=null||!AutomationSettings.codeEnabled(this)){
     replan(id,"action_failed",failure(type,"failed","Game capture unavailable"));return;
    }
    GameSession session=new GameSession(this,a,id,pkg);
    gameSession=session;
    session.request();
    return;
   }
   if(type.equals("inspect_screen")){wantImage=true;observe(id);return;}
   if(type.equals("inspect_region")||type.equals("tap_icon")){
    if(gameFrame==null){observe(id);return;}
    VisionBox.validate(a,lastObservation);
    if(type.equals("inspect_region")){
     region=VisionBox.read(a,gameFrame.w,gameFrame.h).nativeBox(gameFrame.w,gameFrame.h,gameFrame.width,gameFrame.height);
    }else icon=new GameFrame.Icon(gameFrame,a);
    observe(id);return;
   }
   if(type.equals("done")||type.equals("blocked")){if(floating!=null)floating.reveal();stopGoal(I18n.text(this,type.equals("done")?"completed_prefix":"blocked_prefix")+a.optString("reason"));return;}
   if(type.equals("screen_loop")){
    loopApp=lastObservation.optString("package");
    if(!AutomationSettings.codeEnabled(this)||!canLoop(lastObservation)){
     endLoop();replan(id,"sandbox_failed",failure(type,"rejected","Requires accessible text and code enabled"));return;
    }
    loop=a;remaining=a.getInt("steps");runCode(a,id);return;
   }
   if(type.equals("run_code")){runCode(a,id);return;}
   if(WorkspacePolicy.lookup(type)){lookup(a,id);return;}
   if(type.equals("list_macros")||type.equals("read_macro")||type.equals("save_macro")){workspace(a,id);return;}
   finishMarker=clip!=null?null:a.optString("finish_when",null);
   finishPackage=lastObservation.optString("package");
   if(type.equals("macro")){runMacro(new MacroPlan(a.getJSONArray("actions"),screenWidth,screenHeight),id);return;}
   if(type.equals("open_screen")||type.equals("read_screens")){
    try{
     if(type.equals("read_screens")){
      Protocol.validateAction(a,screenWidth,screenHeight);
      pages=a.getJSONArray("screens");pageIndex=0;
      openPage(pages.getString(0),id);
     }else openPage(a.getString("screen"),id);
    }catch(Exception unavailable){replan(id,"action_failed",failure(type,"failed","System screen unavailable. Use normal navigation."));}
    return;
   }
   pendingObservation=new PendingObservation(a,id);
   performPrimitive(a,id,pendingObservation::completed,error->replan(id,"action_failed",failure(type,"failed",error)));
  }catch(Exception e){
   if("macro".equals(a.optString("type")))replan(id,"macro_failed",failure("macro","rejected",e.getMessage()));
   else automationFailed(I18n.text(this,"action_failed")+e.getMessage(),id);
  }
 }
 // No model-supplied intent strings, extras, data, components or flags.
 Intent systemScreen(String screen)throws IOException{
  String action;
  switch(screen){
   case "display":action=Settings.ACTION_DISPLAY_SETTINGS;break;
   case "sound":action=Settings.ACTION_SOUND_SETTINGS;break;
   case "wifi":action=Settings.ACTION_WIFI_SETTINGS;break;
   case "bluetooth":action=Settings.ACTION_BLUETOOTH_SETTINGS;break;
   case "storage":action=Settings.ACTION_INTERNAL_STORAGE_SETTINGS;break;
   case "date_time":action=Settings.ACTION_DATE_SETTINGS;break;
   case "language":action=Settings.ACTION_LOCALE_SETTINGS;break;
   case "battery_saver":action=Settings.ACTION_BATTERY_SAVER_SETTINGS;break;
   case "apps":action=Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS;break;
   case "notifications":action=Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS;break;
   case "device_info":action=Settings.ACTION_DEVICE_INFO_SETTINGS;break;
   case "location":action=Settings.ACTION_LOCATION_SOURCE_SETTINGS;break;
   case "alarms":action=AlarmClock.ACTION_SHOW_ALARMS;break;
   case "timers":action=AlarmClock.ACTION_SHOW_TIMERS;break;
   default:throw new IOException("Unknown screen");
  }
  Intent intent=new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_NO_ANIMATION);
  // A reused Settings task can otherwise reopen whichever subpage was last on top.
  if(!screen.equals("alarms")&&!screen.equals("timers"))intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
  android.content.pm.ResolveInfo handler=getPackageManager().resolveActivity(intent,
      android.content.pm.PackageManager.MATCH_DEFAULT_ONLY|android.content.pm.PackageManager.MATCH_SYSTEM_ONLY);
  if(handler==null||handler.activityInfo==null||!handler.activityInfo.exported||"android".equals(handler.activityInfo.packageName)
     ||(handler.activityInfo.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0)throw new IOException("No system handler");
  return intent.setPackage(handler.activityInfo.packageName).setClassName(handler.activityInfo.packageName,handler.activityInfo.name);
 }
 void webTap(Rect bounds,Runnable success,java.util.function.Consumer<String> failure){
  Path path=new Path();path.moveTo(bounds.exactCenterX(),bounds.exactCenterY());
  GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,80)).build();
  if(!dispatchGesture(gesture,new GestureResultCallback(){
   public void onCompleted(GestureDescription g){success.run();}
   public void onCancelled(GestureDescription g){failure.accept("Web touch cancelled");}
  },null))failure.accept("Web touch rejected");
 }
 void performPrimitive(JSONObject a,int id,Runnable success,java.util.function.Consumer<String> failure){
  if(!running||id!=generation)return;
  try{String expected=MacroPlan.guard(a,"expect_package"),expectedText=MacroPlan.guard(a,"expect_text");AccessibilityNodeInfo guardedRoot=null;if(!expected.isEmpty()||!expectedText.isEmpty()){AccessibilityNodeInfo current=getRootInActiveWindow();guardedRoot=current;if(!expected.isEmpty()&&(current==null||!expected.contentEquals(current.getPackageName()==null?"":current.getPackageName())))throw new Exception("App changed before operation");if(a.has("cases")?!expectedText.equals(UiTarget.condition(current,a.getJSONArray("cases"))):!expectedText.isEmpty()&&!visibleText(current,expectedText,0,new int[1]))throw new Exception("Visible text changed before operation");}String type=a.getString("type");switch(type){
   case "tap":case "long_press":case "swipe":Path p=new Path();p.moveTo((float)a.getDouble("x"),(float)a.getDouble("y"));if(type.equals("swipe"))p.lineTo((float)a.getDouble("x2"),(float)a.getDouble("y2"));GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,MacroPlan.gestureDuration(a))).build();
    if(!dispatchGesture(gesture,new GestureResultCallback(){public void onCompleted(GestureDescription d){success.run();}public void onCancelled(GestureDescription d){failure.accept(I18n.text(AgentService.this,"gesture_cancelled"));}},null))throw new Exception("Gesture rejected");return;
   case "text":AccessibilityNodeInfo root=getRootInActiveWindow();AccessibilityNodeInfo focus=root==null?null:root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);if(focus==null||!focus.isEditable())throw new Exception(I18n.text(this,"focus_input"));Bundle text=new Bundle();text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,a.getString("text"));if(!focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text))throw new Exception("Text rejected");break;
   case "tap_target":
    AccessibilityNodeInfo button=UiTarget.find(guardedRoot==null?getRootInActiveWindow():guardedRoot,a.getString("target"),false);
    Rect webBounds=UiTarget.webButton(button);
    if(webBounds!=null&&loop==null&&!a.has("cases")&&(floating==null||floating.bubble.getVisibility()!=View.VISIBLE)){
     webTap(webBounds,success,failure);return;
    }
    UiTarget.click(button);break;
   case "fill":AccessibilityNodeInfo target=UiTarget.find(guardedRoot==null?getRootInActiveWindow():guardedRoot,a.getString("target"),true);if(!target.isEnabled())throw new Exception("UI target is disabled");Bundle replacement=new Bundle();replacement.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,a.getString("text"));if(!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,replacement))throw new Exception("Target fill rejected");break;
   case "input_text":inputConnection().commitText(a.getString("text"),1,null);break;
   case "press_enter":android.accessibilityservice.InputMethod.AccessibilityInputConnection connection=inputConnection();long now=SystemClock.uptimeMillis();for(int action:new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP})connection.sendKeyEvent(new KeyEvent(now,now,action,KeyEvent.KEYCODE_ENTER,0,0,KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_SOFT_KEYBOARD));break;
   case "launch":Intent intent=getPackageManager().getLaunchIntentForPackage(a.getString("package"));if(intent==null)throw new Exception(I18n.text(this,"app_not_found"));startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));break;
   case "back":global(GLOBAL_ACTION_BACK);break;case "home":global(GLOBAL_ACTION_HOME);break;case "recents":global(GLOBAL_ACTION_RECENTS);break;case "notifications":global(GLOBAL_ACTION_NOTIFICATIONS);break;case "quick_settings":global(GLOBAL_ACTION_QUICK_SETTINGS);break;case "wait":break;default:throw new Exception("Unknown primitive");
  }success.run();}catch(Exception e){failure.accept(e.getMessage()==null?"Action failed":e.getMessage());}
 }
 void runCode(JSONObject action,int id)throws Exception{
  if(!AutomationSettings.codeEnabled(this))throw new Exception(I18n.text(this,"sandbox_disabled"));
  if(floating!=null)floating.reveal();
  log(I18n.text(this,"sandbox_running"));
  if(loop==null||loopNodes==null)logSource(action.getString("code"));
  if(loop!=null){remaining--;loopNodes=lastObservation.getJSONArray("nodes").toString();}
  String trace=archive().recordCode(step,action);sandboxTrace=trace;SandboxClient current=new SandboxClient(this);sandbox=current;
  current.run(action.getString("code"),action.isNull("input")?"{}":action.getString("input"),lastObservation.toString(),sandboxState.toString(),(result,error)->{
   if(!running||generation!=id||sandbox!=current)return;sandbox=null;sandboxTrace="";
   if(result==null){codeFailure(id,trace,"failed",error);return;}
   MacroPlan plan;
   try{
    JSONObject state=result.getJSONObject("state");
    if(state.toString().length()>SandboxEngine.MAX_STATE)throw new IOException("Sandbox state too large");
    JSONArray actions=result.getJSONArray("actions");
    for(int i=0;i<actions.length();i++)if(actions.getJSONObject(i).has("await_app"))throw new IOException("Use launch_path");
    plan=actions.length()==0?null:new MacroPlan(actions,screenWidth,screenHeight);
    if(loop!=null){
     if(plan==null)endLoop();
     else{
      JSONObject op=plan.actions.getJSONObject(0);
      String target=op.optString("target");
      if(plan.count!=1||!"tap_target".equals(op.optString("type"))||!loopApp.equals(op.optString("expect_package"))
         ||target.startsWith("id:")||!tapped.add(target))throw new IOException("Expected one new exact same-app target");
      AccessibilityNodeInfo root=getRootInActiveWindow();
      JSONArray fresh=new JSONArray();tree(root,fresh,0);
      if(root==null||!loopApp.contentEquals(root.getPackageName())||!fresh.toString().equals(loopNodes))
       throw new IOException("Screen changed during computation");
      AccessibilityNodeInfo match=UiTarget.find(root,target,false);
      if(match.isEditable()||match.getText()==null||!target.contentEquals(match.getText()))throw new IOException("Expected visible label");
     }
    }
    JSONObject record=new JSONObject().put("type","tool_result").put("tool","run_code").put("status","completed")
        .put("result",result.get("result")).put("logs",result.getString("logs")).put("macro_actions",actions.length());
    sandboxState=new JSONObject(state.toString());
    if(loop==null||remaining==0)remember(record);
    log(I18n.text(this,"sandbox_result")+result.get("result"));
    if(!result.getString("logs").isEmpty())log(result.getString("logs").trim());
    archive().artifact(trace+".result.json","application/json",result.toString(2));
   }catch(Exception e){codeFailure(id,trace,"rejected",e.getMessage());return;}
   if(plan!=null)runMacro(plan,id,trace);else observe(id);
  });
 }
 void codeFailure(int id,String trace,String status,String error){
  JSONObject record=failure("run_code",status,error);
  archive().artifact(trace+".result.json","application/json",record.toString());
  replan(id,"sandbox_failed",record);
 }
 void lookup(JSONObject action,int id)throws Exception{
  String tool=action.getString("type");
  LogArchive selected=archive();
  if(floating!=null)floating.reveal();
  JSONArray answers=tool.equals("list_answers")?book().answers():null;
  selected.writer.execute(()->{
   if(!running||generation!=id)return;
   try{
    if(tool.equals("read_code")&&!AutomationSettings.codeEnabled(this))throw new IOException("Code execution disabled");
    JSONObject result=answers==null?selected.journal.lookup(action):WorkspaceJournal.page(answers,action.getInt("offset"),5);
    JSONObject event=new JSONObject().put("type","tool_result").put("tool",tool).put("status","completed").put("result",result);
    handler.post(()->{
     if(!running||generation!=id||selected!=archive())return;
     remember(event);observe(id);
    });
   }catch(Exception e){handler.post(()->replan(id,"workspace_failed",failure(tool,"failed",e.getMessage())));}
  });
 }
 void workspace(JSONObject action,int id)throws Exception{
  if(!AutomationSettings.codeEnabled(this))throw new Exception(I18n.text(this,"sandbox_disabled"));
  if(floating!=null)floating.reveal();
  archive().workspace(action,()->running&&generation==id, (result,error)->handler.post(()->{
   if(!running||generation!=id)return;
   try{
    String tool=action.getString("type");
    JSONObject record=result==null?failure(tool,"failed",error):new JSONObject().put("type","tool_result").put("tool",tool).put("status","completed").put("result",result);
    archive().artifact("step-"+step+"-"+java.util.UUID.randomUUID().toString().substring(0,8)+".workspace.json","application/json",record.toString());
    if(result==null){replan(id,"workspace_failed",record);return;}
    remember(record);
    log(I18n.text(this,"workspace_completed")+action.getString("type")+(action.isNull("name")?"":" • "+action.optString("name")));observe(id);
   }catch(Exception e){automationFailed(I18n.text(this,"workspace_failed")+e.getMessage(),id);}
  }));
 }
 void runMacro(MacroPlan plan,int id){runMacro(plan,id,"step-"+step+"-"+java.util.UUID.randomUUID().toString().substring(0,8));}
 void runMacro(MacroPlan plan,int id,String trace){
  if(!running||id!=generation)return;macroTrace=trace;archive().artifact(trace+".macro.json","application/json",plan.actions.toString());MacroExecution[] current=new MacroExecution[1];
  MacroExecution run=new MacroExecution(plan,new MacroExecution.Driver(){
   public String condition(JSONArray cases)throws Exception{return UiTarget.condition(getRootInActiveWindow(),cases);}
   public boolean visible(String target)throws Exception{
    if(current[0]!=null&&!current[0].inFlight&&current[0].completed>0&&Build.VERSION.SDK_INT>=33)clearCache();
    return UiTarget.lookup(getRootInActiveWindow(),target,false)!=null;
   }
   public String packageName(){AccessibilityNodeInfo root=getRootInActiveWindow();return root==null?"":String.valueOf(root.getPackageName());}
   public boolean containsText(String text){return visibleText(getRootInActiveWindow(),text,0,new int[1]);}
   public void perform(JSONObject action,Runnable success,java.util.function.Consumer<String> failure){
    if(!running||generation!=id)return;
    log(I18n.text(AgentService.this,"macro_progress",current[0].completed+1,plan.count)+" • "+action.optString("type"));
    beforeInput(action,id,()->{
     if(macro!=current[0])return;
     if(loop!=null){
      try{
       JSONArray nodes=new JSONArray();tree(getRootInActiveWindow(),nodes,0);
       if(!AutomationSettings.codeEnabled(AgentService.this)||!nodes.toString().equals(loopNodes)){
        failure.accept("Screen changed before loop tap");return;
       }
      }catch(Exception e){failure.accept("Cannot verify loop screen");return;}
     }
     JSONObject following=plan.actions.optJSONObject(current[0].completed+1);
     if(following!=null&&following.optBoolean("await_new")){
      try{
       if(visible(following.getString("target"))){failure.accept("Next navigation target already visible");return;}
      }catch(Exception e){failure.accept("Cannot verify navigation path");return;}
     }
     if(action.optBoolean("await_new")||action.optBoolean("await_app")){
      try{
       AccessibilityNodeInfo page=getRootInActiveWindow();
       if(page==null||!action.getString("expect_package").contentEquals(page.getPackageName()))
        throw new IOException("Navigation app changed");
       if(plan.actions.getJSONObject(1).optBoolean("await_app")){
        AccessibilityNodeInfo target=UiTarget.find(page,action.getString("target"),false);
        if(target.isEditable()||target.isPassword()||target.getText()==null||!action.getString("target").contentEquals(target.getText()))
         throw new IOException("Expected visible menu label");
       }
       JSONArray nodes=new JSONArray();tree(page,nodes,0);
       JSONArray labels=Observation.pageLabels(nodes);
       if(labels==null){failure.accept("Intermediate page requires inspection");return;}
       remember(new JSONObject().put("type","tool_result").put("tool","navigate")
          .put("status","observed").put("before",action.getString("target")).put("labels",labels));
      }catch(Exception e){failure.accept("Cannot read intermediate page");return;}
     }
     if(current[0].completed+1==plan.count)pendingObservation=new PendingObservation(action,id);
     performPrimitive(action,id,()->{
      if(!running||generation!=id||macro!=current[0])return;
      if(floating!=null)floating.reveal();
      if(pendingObservation!=null)pendingObservation.settle.finish(SystemClock.uptimeMillis());
      success.run();
     },failure);
    });
   }
  },new MacroExecution.Scheduler(){
   public void post(Runnable task,long delay){handler.postDelayed(task,delay);}
   public void remove(Runnable task){handler.removeCallbacks(task);}
  },SystemClock::uptimeMillis,result->{
   if(macro!=current[0]||!running||generation!=id)return;macro=null;macroTrace="";archive().artifact(trace+".execution.json","application/json",result.toString());if(floating!=null)floating.reveal();
   if(result.optString("status").equals("completed")){
    if(loop!=null)loopCompleted+=result.optInt("completed");
    else remember(result);
    log(I18n.text(this,"macro_completed",plan.count));
    pendingObservation.settle.limit(SystemClock.uptimeMillis()+300);
    pendingObservation.schedule();
   }else replan(id,"macro_failed",result);
  });current[0]=run;macro=run;run.start();
 }
 static boolean visibleText(AccessibilityNodeInfo node,String expected,int depth,int[] count){if(node==null||depth>18||count[0]++>=350)return false;try{if(node.isVisibleToUser()){CharSequence text=node.getText(),description=node.getContentDescription();if((text!=null&&text.toString().contains(expected))||(description!=null&&description.toString().contains(expected)))return true;}for(int i=0;i<node.getChildCount();i++)if(visibleText(node.getChild(i),expected,depth+1,count))return true;}catch(RuntimeException ignored){}return false;}
 static JSONObject failure(String tool,String status,String error){
  String message=error==null||error.isEmpty()?"Operation failed":error;
  try{
   return new JSONObject().put("type","tool_result").put("tool",tool).put("status",status)
       .put("error",message.substring(0,Math.min(512,message.length())));
  }catch(JSONException impossible){throw new IllegalStateException(impossible);}
 }
 void replan(int id,String label,JSONObject result){
  if(!running||generation!=id)return;
  if(clip!=null)clip.cancel();
  if(!"workspace_failed".equals(label)&&!"record_screen".equals(result.optString("tool")))noteFailure();
  endLoop();clearPendingObservation();
  remember(result);
  if(floating!=null)floating.reveal();
  message("status",I18n.text(this,label)+result.optString("error"));
  log(I18n.text(this,label)+result.optString("error"));
  observe(id);
 }
 void automationFailed(String reason,int id){if(!running||generation!=id)return;if(floating!=null)floating.reveal();pauseGoal(reason+"\n"+I18n.text(this,"error_paused"));}
 void clearPendingObservation(){
  finishReading();
  finishMarker=null;finishPackage=null;
  if(pendingObservation!=null){handler.removeCallbacks(pendingObservation);pendingObservation=null;}
 }
 void cancelAutomation(String reason){
  attemptedIn=failureIn="";awaitingReview=false;
  if(clip!=null)clip.cancel();
  if(gameSession!=null)gameSession.cancel();
  endIcon("cancelled");region=null;gameFrame=null;wantImage=false;
  endLoop();clearPendingObservation();
  if(sandbox!=null){SandboxClient old=sandbox;sandbox=null;old.cancel();try{JSONObject result=new JSONObject().put("type","tool_result").put("tool","run_code").put("status","cancelled").put("error",reason);remember(result);if(!sandboxTrace.isEmpty())archive().artifact(sandboxTrace+".result.json","application/json",result.toString());}catch(JSONException ignored){}sandboxTrace="";}if(macro!=null){MacroExecution old=macro;macro=null;JSONObject result=old.cancel(reason);remember(result);if(!macroTrace.isEmpty())archive().artifact(macroTrace+".execution.json","application/json",result.toString());macroTrace="";}if(floating!=null)floating.reveal();}
 android.accessibilityservice.InputMethod.AccessibilityInputConnection inputConnection()throws Exception{if(Build.VERSION.SDK_INT<33)throw new Exception(I18n.text(this,"input_method_requires_13"));android.accessibilityservice.InputMethod method=getInputMethod();android.accessibilityservice.InputMethod.AccessibilityInputConnection connection=method==null?null:method.getCurrentInputConnection();if(connection==null)throw new Exception(I18n.text(this,"input_connection_missing"));return connection;}
 void global(int a)throws Exception{if(!performGlobalAction(a))throw new Exception("global action rejected");}
}
