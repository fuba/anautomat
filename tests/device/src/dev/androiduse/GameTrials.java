package dev.androiduse;

import android.app.*;
import android.graphics.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.*;
import org.json.*;

/** Original deterministic obstacle courses. No screen sharing, API keys or system gestures. */
final class GameTrials extends GameSession {
 static final String FLIGHT="def main():\n    y = screen['y'] + screen['vy'] * 0.10\n    if y > (screen['top']+screen['bottom'])//2 + 32 and screen['vy'] > -80:\n        return 'JUMP'\n    return 'WAIT'";
 static final String ORBIT="def main():\n    rays = screen['rays']\n    if rays[0] == 1000 and rays[4] == 1000 and rays[-4] == 1000:\n        return 'WAIT'\n    for i in range(1,37):\n        if rays[i] == 1000 and rays[i+4] == 1000:\n            return 'RIGHT'\n        if rays[-i] == 1000 and rays[-i-4] == 1000:\n            return 'LEFT'\n    return 'WAIT'";
 static final int W=180,H=320;
 static final class Host extends AgentService {
  Host(Activity a){attachBaseContext(a);running=true;screenWidth=W;screenHeight=H;}
  public void log(String s){}
  void observe(int id){}
 }
 final int[] pix=new int[W*H];
 final CountDownLatch done=new CountDownLatch(1);
 final List<Long> times=new ArrayList<>();
 String error="";
 int tick,score,inputs;
 double y=0.5,vy,angle;
 long begin;
 GameTrials(Activity host,boolean orbit)throws Exception{
  super(new Host(host),new JSONObject().put("code",orbit?ORBIT:FLIGHT).put("seconds",90)
    .put("mode",orbit?"orbit":"flight").put("colors",new JSONArray().put("#ffb000").put("#0080ff")),0,"test.course");
  agent.gameSession=this;
 }
 @Override boolean safe(){return true;}
 @Override void finish(String why){error=why;done.countDown();}
 void next(){
  if(!active())return;
  if(brain.worker==null){agent.handler.postDelayed(this::next,10);return;}
  if(tick==0)begin=SystemClock.uptimeMillis();
  if(orbit?tick>=1800:score>=100){done.countDown();return;}
  long start=SystemClock.uptimeMillis();
  Arrays.fill(pix,0xff101020);
  int cx=90,cy=160;
  if(orbit){
   double gap=35+tick*1.45+32*Math.sin(tick*.033);
   int radius=82-tick%60;
   for(int i=0;i<360;i++){
    if(Math.abs(Math.IEEEremainder(i-gap,360))<36)continue;
    double a=Math.toRadians(i);
    for(int r=radius;r<=radius+5;r++)pix[(cy+(int)Math.round(Math.sin(a)*r))*W+cx+(int)Math.round(Math.cos(a)*r)]=0xff0080ff;
   }
   if(radius==24){
    if(Math.abs(Math.IEEEremainder(angle-gap,360))>=31){finish("Orbit collision at "+tick);return;}
    score++;
   }
   cx+=(int)Math.round(24*Math.cos(Math.toRadians(angle)));
   cy+=(int)Math.round(24*Math.sin(Math.toRadians(angle)));
  }else{
   double gap=.5+.105*Math.sin(score*1.1);
   cx=42;cy=(int)(y*H);
   if(cy<5||cy>=H-5){finish("Flight boundary at "+tick);return;}
   int front=cx+4*(29-tick%30);
   for(int row=0;row<H;row++)if(Math.abs((double)row/H-gap)>.165)
    Arrays.fill(pix,row*W+front,row*W+front+10,0xff0080ff);
   if(front==cx){
    if(Math.abs(y-gap)>.15){finish("Flight collision at "+tick);return;}
    score++;
   }
  }
  for(int row=cy-3;row<=cy+3;row++)Arrays.fill(pix,row*W+cx-3,row*W+cx+4,0xffffb000);
  try{
   JSONObject sensor=sensors.read(pix,W,H,tick*1000L/30);
   if(!sensor.getBoolean("valid")){finish("Missing track at "+tick);return;}
   brain.evaluate(sensor,start);
  }catch(Exception e){finish(e.toString());}
 }
 @Override void act(String value,long time){
  times.add(SystemClock.uptimeMillis()-time);
  if(!value.equals("WAIT"))inputs++;
  if(orbit){
   if(value.equals("LEFT"))angle-=6;
   else if(value.equals("RIGHT"))angle+=6;
   else if(!value.equals("WAIT")){finish("Invalid turn");return;}
  }else{
   if(value.equals("JUMP"))vy=-.55;
   else if(!value.equals("WAIT")){finish("Invalid jump");return;}
   vy+=2.4/30;y+=vy/30;
  }
  tick++;agent.handler.post(this::next);
 }
 static int awaitRecording(Instrumentation test,AgentService a,int step)throws Exception{
  long deadline=SystemClock.uptimeMillis()+26000;
  int[] frames={0};
  while(SystemClock.uptimeMillis()<deadline){
   test.runOnMainSync(()->{
    if(!a.running)throw new AssertionError("Paused during recording: "+AgentService.status.split("\n")[0]);
    if(a.step>step){
     JSONObject result=a.history.optJSONObject(a.history.length()-1);
     if(a.step!=step+1||a.clip!=null||a.pendingObservation!=null||result==null||result.optInt("frames")<2)
      throw new AssertionError("Expected one clip before model call, preview="+a.lastObservation.optBoolean("game_preview"));
     frames[0]=result.optInt("frames");
    }
   });
   if(frames[0]>0)return frames[0];
   SystemClock.sleep(70);
  }
  throw new AssertionError("No recording received");
 }
 static String motion(Instrumentation test,Activity host,AgentService a)throws Exception{
  if(a.planner!=null)throw new AssertionError("Offline service required");
  CountDownLatch sent=new CountDownLatch(1);
  ScreenClip[] box={null};
  try{
   test.runOnMainSync(()->{
    try{
     Point size=new Point();host.getDisplay().getRealSize(size);a.screenWidth=size.x;a.screenHeight=size.y;
     JSONObject screen=new JSONObject("{package:dev.androiduse.tests,vision:image,preview_width:180,preview_height:320,game_preview:true}")
       .put("width",size.x).put("height",size.y);
     GameButtons buttons=GameButtons.read(new JSONObject("{buttons:[{x:42,y:172,start_ms:0,hold_ms:900},{x:130,y:172,start_ms:170,hold_ms:100},{x:130,y:172,start_ms:500,hold_ms:100}]}"),screen);
     android.accessibilityservice.GestureDescription gesture=GameGesture.build(a,"dev.androiduse.tests",buttons,buttons.mask("A+B+C"));
     if(!a.dispatchGesture(gesture,new android.accessibilityservice.AccessibilityService.GestureResultCallback(){
      public void onCompleted(android.accessibilityservice.GestureDescription g){sent.countDown();}
     },null))throw new AssertionError("Gesture rejected");
    }catch(Exception e){throw new AssertionError(e);}
   });
   if(!sent.await(8,TimeUnit.SECONDS))throw new AssertionError("No gesture callback");
   SystemClock.sleep(500);
   if(a.getRootInActiveWindow().findAccessibilityNodeInfosByText("Held through both taps").isEmpty())throw new AssertionError("Missing simultaneous touches");
   test.runOnMainSync(()->{
    a.floating.open();
    GoalControls controls=a.floating.goalControls;
    if(controls.clips.isChecked())throw new AssertionError("Unexpected opt-in");
    controls.clips.performClick();controls.refresh();
    if(!controls.clips.isChecked())throw new AssertionError("Consent lost");
    a.floating.close();
    a.startClipPolicy();a.running=true;a.observeAfterComposer();
   });
   int initial=awaitRecording(test,a,0);
   test.runOnMainSync(()->{
    if(!a.lastObservation.optBoolean("can_record"))throw new AssertionError("No gesture recording offered after first clip");
    // Deliver the follow-up while paused so the offline test never starts a planner.
    a.pauseGoal("Test");
    a.floating.open();
    GoalControls controls=a.floating.goalControls;
    controls.instruction.setText("一度失敗したところは録画してタイミングを見直してください");
    if(!"clip_on".equals(a.recordingState()))throw new AssertionError("Unsent draft armed recording");
    controls.send.performClick();
    if(!"clip_next".equals(a.recordingState())||controls.instruction.length()!=0)throw new AssertionError("Follow-up did not arm recording");
    a.floating.close();
    a.running=true;a.paused=false;
   });
   SystemClock.sleep(400);
   test.runOnMainSync(()->{
    try{
     JSONObject action=new JSONObject("{action:{type:tap,reason:'Retry',x:80,y:140,finish_when:null,record_seconds:0}}");
     a.execute(PlannerAction.decode(action.toString(),a.lastObservation),a.generation);
    }catch(Exception e){throw new AssertionError(e);}
   });
   int retry=awaitRecording(test,a,1);
   JSONObject format=new DirectPlanner(host,new UsageMeter()).request(new JSONObject(a.lastObservation.toString()))
      .getJSONObject("text").getJSONObject("format").getJSONObject("schema").getJSONObject("properties");
   if(!format.has("review")||!format.has("outcome"))throw new AssertionError("Missing model review schema");
   test.runOnMainSync(()->{
    if(!"clip_on".equals(a.recordingState()))throw new AssertionError("Gesture recorded twice");
    try{
     if(!a.lastObservation.optBoolean("review_clip"))throw new AssertionError("Recorded gesture needs review");
     JSONObject action=new JSONObject("{outcome:progress,review:{observed:'Moved',adjustment:'Wait for platform'},action:{type:record_screen,reason:'Track movement',seconds:3}}");
     a.execute(PlannerAction.decode(action.toString(),a.lastObservation),a.generation);
     box[0]=a.clip;
    }catch(Exception e){throw new AssertionError(e);}
   });
   long until=SystemClock.uptimeMillis()+14000;
   boolean[] pending={true};
   while(pending[0]&&SystemClock.uptimeMillis()<until){
    SystemClock.sleep(100);test.runOnMainSync(()->pending[0]=a.clip!=null);
   }
   ScreenClip clip=box[0];
   if(clip==null)throw new AssertionError("Recording did not start");
   if(!clip.complete||a.clip!=null||!a.running||a.lastObservation.has("clip")||clip.frames.length()<2
      ||!a.history.getJSONObject(a.history.length()-1).has("frames")||a.history.toString().contains("data:image"))
    throw new AssertionError("Clip failed: "+clip.frames.length()+" frames, running="+a.running);
   long last=-1;
   for(int i=0;i<clip.frames.length();i++){
    JSONObject frame=clip.frames.getJSONObject(i);
    byte[] bytes=android.util.Base64.decode(frame.getString("data"),0);
    Bitmap image=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
    if(image==null||Math.max(image.getWidth(),image.getHeight())>480||frame.getLong("ms")<=last)throw new AssertionError("Frame "+i);
    image.recycle();last=frame.getLong("ms");
   }
   JSONObject observation=new JSONObject(a.lastObservation.toString()).put("clip",clip.frames)
    .put("recorded_frames",clip.frames.length()).put("image","CURRENT");
   JSONObject request=new DirectPlanner(host,new UsageMeter()).request(observation);
   JSONArray content=request.getJSONArray("input").getJSONObject(0).getJSONArray("content");
   if(content.length()!=clip.frames.length()*2+3||!content.getJSONObject(content.length()-1).getString("image_url").endsWith("CURRENT"))
    throw new AssertionError("Missing clip or fresh screen");
   test.runOnMainSync(()->a.replan(a.generation,"action_failed",AgentService.failure("tap","failed","Offline rejection")));
   int rejected=awaitRecording(test,a,3);
   test.runOnMainSync(()->{
    try{
     if(!a.lastObservation.optBoolean("review_clip"))throw new AssertionError("No review after rejection");
     JSONObject action=new JSONObject("{review:{observed:'Missed',adjustment:'Tap higher'},action:{type:tap,reason:'Try higher',x:80,y:120,finish_when:null,record_seconds:0}}");
     a.execute(PlannerAction.decode(action.toString(),a.lastObservation),a.generation);
    }catch(Exception e){throw new AssertionError(e);}
   });
   int adjusted=awaitRecording(test,a,4);
   test.runOnMainSync(()->{
    try{
     JSONObject action=new JSONObject("{outcome:progress,review:{observed:'Moved',adjustment:'Aim lower'},action:{type:tap,reason:'Advance',x:80,y:160,finish_when:null,record_seconds:0}}");
     a.execute(PlannerAction.decode(action.toString(),a.lastObservation),a.generation);
    }catch(Exception e){throw new AssertionError(e);}
   });
   until=SystemClock.uptimeMillis()+8000;
   do{
    SystemClock.sleep(70);
    test.runOnMainSync(()->pending[0]=a.running&&a.step<6);
   }while(pending[0]&&SystemClock.uptimeMillis()<until);
   test.runOnMainSync(()->{
    try{
     if(!a.running||a.step!=6||!a.lastObservation.optBoolean("check_result")||a.lastObservation.has("review_clip"))
      throw new AssertionError("Unrecorded tap needs an outcome");
     JSONObject action=new JSONObject("{outcome:failed,action:{type:done,reason:'Must be discarded'}}");
     a.execute(PlannerAction.decode(action.toString(),a.lastObservation),a.generation);
    }catch(Exception e){throw new AssertionError(e);}
   });
   int missed=awaitRecording(test,a,6);
   if(!a.lastObservation.optBoolean("review_clip")||a.history.toString().contains("Must be discarded"))
    throw new AssertionError("Missing review after a missed target");
   test.runOnMainSync(()->{
    try{
     // Simulate an app opening a different window before a rejected input can be reviewed.
     a.pauseGoal("Reset test");a.paused=false;a.running=true;
     a.noteFailure();
     int original=a.observedWindow;
     a.observedWindow++;
     JSONObject changed=new JSONObject(a.lastObservation.toString());
     changed.remove("review_clip");
     a.submitObservation(changed,a.generation,"nodes");
     if(!a.running||a.clip!=null||a.step!=8||a.lastObservation.has("review_clip"))
      throw new AssertionError("Failure recording crossed window boundary");
     a.observedWindow=original;
    }catch(Exception e){throw new AssertionError(e);}
   });
   int history=a.history.length();
   test.runOnMainSync(()->{
    a.clip=new ScreenClip(a,a.generation,3);a.clip.begin();
   });
   SystemClock.sleep(950);
   test.runOnMainSync(()->{
    if(a.clip==null||a.clip.frames.length()==0)throw new AssertionError("No partial recording");
    a.floating.open();a.floating.close();
    if(a.clip!=null||!a.paused||a.history.length()!=history||a.lastObservation.has("clip"))
     throw new AssertionError("Partial recording retained");
    a.instruct("もう録画しないでください");
    a.instruct("録画して");
    if(!"clip_off".equals(a.recordingState()))throw new AssertionError("Text granted recording permission");
    a.startClipPolicy();
    if(a.allowClips)throw new AssertionError("Recording opt-in carried over");
   });
   return "Motion verified: held through two taps, initial="+initial+" retry="+retry+" passive="+clip.frames.length()+" rejected="+rejected+" adjusted="+adjusted+" missed="+missed+" frames, last="+last+" ms, "+clip.chars+" chars, request and interruption OK\n";
  }finally{test.runOnMainSync(()->a.stopGoal("Motion trial ended"));}
 }
 static String project(Instrumentation test,Activity host,boolean offline)throws Exception{
  test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  long until=SystemClock.uptimeMillis()+12000;
  while(AgentService.instance==null&&SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
  AgentService a=AgentService.instance;
  if(a==null||WorkspaceBook.locked())throw new AssertionError("Idle test service required");
  host.startActivity(new android.content.Intent().setClassName("dev.androiduse.tests","dev.androiduse.AutomationFixture")
   .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("flight",true).putExtra("texture",offline));
  until=SystemClock.uptimeMillis()+20000;
  while(true){
   android.view.accessibility.AccessibilityNodeInfo node=a.getRootInActiveWindow();
   if(node!=null&&"dev.androiduse.tests".equals(String.valueOf(node.getPackageName())))break;
   if(SystemClock.uptimeMillis()>until)throw new AssertionError("Fixture did not open");
   SystemClock.sleep(150);
  }
  SystemClock.sleep(600);
  if(offline)return motion(test,host,a);
  JSONObject action=new JSONObject().put("code",FLIGHT).put("seconds",12)
     .put("mode","flight").put("colors",new JSONArray().put("#ffb000").put("#0080ff"));
  CountDownLatch finished=new CountDownLatch(1);
  test.runOnMainSync(()->{
   try{
    Point size=new Point();host.getDisplay().getRealSize(size);a.screenWidth=size.x;a.screenHeight=size.y;
    a.running=true;
    GameSession s=new GameSession(a,action,a.generation,"dev.androiduse.tests"){
     @Override void end(String reason){super.end(reason);agent.running=false;finished.countDown();}
    };
    a.gameSession=s;
    if(!s.safe()){s.cancel();return;}
    a.startActivity(new android.content.Intent(a,GameConsent.class).putExtra("session",s.token).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   }catch(Exception e){throw new AssertionError(e);}
  });
  try{
   if(!finished.await(110,TimeUnit.SECONDS))throw new AssertionError("Consent timeout");
   JSONObject result=a.history.getJSONObject(a.history.length()-1);
   SystemClock.sleep(300);
   android.view.accessibility.AccessibilityNodeInfo root=a.getRootInActiveWindow();
   if(root==null||root.findAccessibilityNodeInfosByText("Jumps").isEmpty()||result.optInt("completed")<2||!"duration".equals(result.optString("status")))
    throw new AssertionError("Capture trial "+result);
   return "Projection verified "+result+"\n";
  }finally{test.runOnMainSync(()->{if(a.gameSession!=null)a.gameSession.cancel();});}
 }
 static String run(Instrumentation test,Activity host)throws Exception{
  test.runOnMainSync(()->{
   try{
    if(!DecisionLoop.hasBudget(99999,100000)||DecisionLoop.hasBudget(100000,100000)
        ||DecisionLoop.hasBudget(0,100001)||DecisionLoop.hasBudget(30,30)||DecisionLoop.hasBudget(0,0))
     throw new AssertionError("Decision request cap");
    Host a=new Host(host);
    a.lastObservation=new JSONObject("{package:course,width:180,height:320,vision:image,nodes:[{text:Start},{text:Stop},{text:Count},{text:Reset}],decision_required:true}");
    Bitmap plain=Bitmap.createBitmap(180,320,Bitmap.Config.ARGB_8888);
    try{AgentService.encodeMapping(plain,a.lastObservation);}finally{plain.recycle();}
    if(a.lastObservation.has("game_preview")||!DecisionPlan.canMap(a.lastObservation)
       ||a.lastObservation.getInt("preview_width")!=180)throw new AssertionError("Ordinary mapping");
    JSONObject plan=new JSONObject("{type:decision_loop,reason:Test,mission:Exit,moves:[{name:LEFT,buttons:[{x:30,y:80,start_ms:0,hold_ms:36}]}]}");
    List<String> events=new ArrayList<>();
    GameSession session=new GameSession(a,plan,0,"course"){
     boolean safe(){return true;}
     void act(String name,long stamp){events.add(name);}
     void finish(String reason){events.add(reason);end(reason);}
    };
    a.gameSession=session;session.ready=true;
    DecisionLoop loop=session.loop;
    long now=SystemClock.uptimeMillis();
    loop.receive("LEFT",200,now-600,0);
    loop.receive("WAIT",200,now,0);
    loop.receive(null,429,now,2000);
    if(session.stale!=1||!events.isEmpty()||loop.next<now+2000)throw new AssertionError("Late input or backoff");
    loop.receive("LEFT",200,now,0);
    loop.receive("SUCCESS",200,now,0);
    loop.receive("LEFT",200,now,0);
    if(!events.equals(Arrays.asList("LEFT","SUCCESS"))||!loop.closed)throw new AssertionError("Decision outcomes "+events);
   }catch(Exception e){throw new AssertionError(e);}
  });
  StringBuilder report=new StringBuilder();
  for(boolean orbit:new boolean[]{false,true}){
   GameTrials[] box={null};
   test.runOnMainSync(()->{
    try{GameTrials g=box[0]=new GameTrials(host,orbit);g.brain.start();g.next();}
    catch(Exception e){throw new AssertionError(e);}
   });
   GameTrials g=box[0];
   try{
    if(!g.done.await(150,TimeUnit.SECONDS))throw new AssertionError("Timeout at "+g.tick);
    if(!g.error.isEmpty()||g.inputs==0)throw new AssertionError(report.toString()+g.error+" tick="+g.tick);
    Collections.sort(g.times);
    report.append(orbit?"Orbit":"Flight").append(" score=").append(g.score).append(" ticks=").append(g.tick)
     .append(" inputs=").append(g.inputs).append(" p50=").append(g.times.get(g.tick/2))
     .append(" p95=").append(g.times.get(g.tick*95/100)).append(" ms wall=").append(SystemClock.uptimeMillis()-g.begin).append(" ms\n");
   }finally{test.runOnMainSync(g::cancel);}
  }
  JSONObject request=GameAdvice.body(new JSONObject().put("x",15),false);
  if(!"gpt-6-luna".equals(request.getString("model"))||request.getJSONArray("questions").getJSONObject(0).getJSONArray("choices").length()!=4)throw new AssertionError();
  if(!"LEFT".equals(GameAdvice.parse(new JSONObject("{answers:[{type:'choice',choice:'LEFT'}]}"),true)))throw new AssertionError();
  try{GameAdvice.parse(new JSONObject("{answers:[{type:'choice',choice:'LEFT'}]}"),false);throw new AssertionError();}catch(java.io.IOException ok){}
  return "PASS: game trials\n"+report;
 }
}
