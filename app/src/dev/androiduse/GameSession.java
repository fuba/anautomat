package dev.androiduse;

import android.accessibilityservice.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** A short, consented session. Only the Android host chooses where to touch. */
class GameSession {
 static final String HELP=" For explicit user requests to play an authorized offline obstacle game use play_game. Never for online competition, menus, purchases or rewards. Choose seconds 1-90, colors [player, obstacles] as distinct solid #RRGGBB, mode flight (tap to rise) or orbit (hold left/right). Write Starlark code def main(): called on each valid frame. No imports, ui or macro. Return only a string WAIT, STOP, JUMP (flight center tap), LEFT or RIGHT (orbit short press). Use state dict across frames. screen is a dict with ms elapsed, dt in ms, x,y in thousandths from top left, vy per second positive down. Flight has front x of nearest obstacle, vx, top and bottom of gap. Predict y with velocity, use a jump cooldown. Orbit has clockwise angle in degrees from right, omega degrees/sec and rays[0..71] distance to obstacles relative to player every 5 degrees clockwise (1000 clear). Prefer open corridors. Optional advice=true requests numeric-only Decisions API help. screen.get('advice','') and age in ms are optional, continue locally if absent. JUMP_200 or JUMP_350 means schedule relative to sample time, subtract age and discard expired suggestions. No automatic retry after consent denial. Inspect result and adapt code after failure.";
 static final String BUTTON_HELP=" For play_game set buttons=null unless the user needs custom button combinations. For a combination, supply the same fixed buttons as multi_touch (A through E in array order). The script may return 'A' to hold the first button alone or e.g. 'A+B' or 'A+B+C' to include other presses at their configured offsets. Always include A. No new gestures until the current hold finishes.";
 final AgentService agent;
 final GameButtons buttons;
 final DecisionLoop loop;
 int window;
 final JSONObject plan;
 final int id,width,height,seconds;
 final String pkg,token=java.util.UUID.randomUUID().toString();
 final boolean orbit;
 final GameSensors sensors;
 final GameBrain brain;
 final AtomicBoolean pending=new AtomicBoolean();
 volatile boolean ready;
 GameCapture capture;
 GameAdvice advice;
 long lost=-1,started,first,lastTap=-1000,lastValid;
 int frames,decisions,taps,stale;
 boolean touching;
 final java.util.ArrayList<Long> latency=new java.util.ArrayList<>();
 final Runnable timeout=()->finish("duration");
 final Runnable consentTimeout=this::interrupt;
 GameSession(AgentService agent,JSONObject plan,int id,String pkg)throws Exception{
  this.agent=agent;this.id=id;this.plan=plan;this.pkg=pkg;
  buttons=plan.isNull("buttons")?null:GameButtons.read(plan,agent.lastObservation);
  window=agent.observedWindow;
  loop="decision_loop".equals(plan.optString("type"))?new DecisionLoop(this,new DecisionPlan(plan,agent.lastObservation)):null;
  if(loop!=null){
   seconds=0;orbit=false;sensors=null;brain=null;
   double ratio=480.0/Math.max(agent.screenWidth,agent.screenHeight);
   width=Math.max(1,(int)Math.round(agent.screenWidth*ratio));height=Math.max(1,(int)Math.round(agent.screenHeight*ratio));
   return;
  }
  seconds=plan.getInt("seconds");orbit="orbit".equals(plan.getString("mode"));
  double scale=320.0/Math.max(agent.screenWidth,agent.screenHeight);
  width=Math.max(1,(int)Math.round(agent.screenWidth*scale));height=Math.max(1,(int)Math.round(agent.screenHeight*scale));
  JSONArray colors=plan.getJSONArray("colors");
  sensors=new GameSensors(Color.parseColor(colors.getString(0)),Color.parseColor(colors.getString(1)),orbit);
  brain=new GameBrain(this);
 }
 boolean active(){return agent.gameSession==this&&agent.running&&agent.generation==id;}
 boolean matches(Intent i){return token.equals(i.getStringExtra("session"));}
 void request(){
  try{
   if(!safe()){
    if(loop!=null)agent.pauseGoal(I18n.text(agent,"decision_window"));
    else interrupt();
    return;
   }
   if(loop==null)agent.archive().recordCode(agent.step,plan);
   agent.closeWeb();
   if(agent.floating!=null)agent.floating.close();
   agent.handler.postDelayed(consentTimeout,90000);
   agent.startActivity(new Intent(agent,GameConsent.class).putExtra("session",token).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  }catch(Exception e){interrupt();}
 }
 boolean safe(){
  try{
   AccessibilityNodeInfo root=agent.getRootInActiveWindow();
   if(root==null||root.getPackageName()==null||!pkg.contentEquals(root.getPackageName()))return false;
   if(loop==null){if(!AutomationSettings.codeEnabled(agent))return false;}
   else if(!loop.authorized()||window<0||root.getWindowId()!=window
       ||agent.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked()
       ||!agent.getSystemService(PowerManager.class).isInteractive())return false;
   Rect bounds=new Rect();root.getBoundsInScreen(bounds);
   if(!bounds.contains(agent.screenWidth/4,agent.screenHeight/2)||!bounds.contains(agent.screenWidth*3/4,agent.screenHeight/2))return false;
   if(loop!=null){
    if(bounds.width()<agent.screenWidth*0.85||bounds.height()<agent.screenHeight*0.85)return false;
    for(GameButtons move:loop.plan.moves.values())for(int i=0;i<move.x.length;i++)
     if(!bounds.contains(move.x[i],move.y[i]))return false;
   }
   JSONArray nodes=new JSONArray();agent.tree(root,nodes,0);
   JSONObject screen=new JSONObject().put("package",pkg).put("nodes",nodes);
   return loop==null?GameFrame.eligible(screen,true):DecisionPlan.available(screen);
  }catch(Exception e){return false;}
 }
 void start(GameCapture service,boolean allow){
  capture=service;agent.handler.removeCallbacks(consentTimeout);
  if(loop!=null&&(!allow||loop.limit<=0)){interrupt();return;}
  if(allow&&plan.optBoolean("advice")&&Connections.get(agent).apiSelected())advice=new GameAdvice(this);
  first=SystemClock.uptimeMillis();awaitReturn();
 }
 void awaitReturn(){
  if(!active())return;
  long now=SystemClock.uptimeMillis();
  if(!safe()){
   if(now-first>4500){
    if(loop!=null)agent.pauseGoal(I18n.text(agent,"decision_window"));else interrupt();
    return;
   }
   agent.handler.postDelayed(this::awaitReturn,100);return;
  }
  try{
   if(loop==null)brain.start();if(!active())return;
   started=lastValid=now;ready=true;
   if(loop!=null){agent.decisionRequired=false;agent.log(I18n.text(agent,"decision_started"));}
   if(loop==null)agent.handler.postDelayed(timeout,seconds*1000L);check();
  }catch(Exception e){finish("Controller unavailable");}
 }
 void check(){
  if(!active())return;
  if(!safe()){interrupt();return;}
  if(loop!=null){loop.tick();if(!active())return;}
  if(SystemClock.uptimeMillis()-lastValid>2200){finish("Tracking lost");return;}
  agent.handler.postDelayed(this::check,200);
 }
 void frame(JSONObject sensor,long now){
  pending.set(false);
  if(!active()||!ready)return;
  frames++;
  if(!sensor.optBoolean("valid")){lost=now;return;}
  if(brain.busy||brain.worker==null||SystemClock.uptimeMillis()-now>90)return;
  if(!safe()){interrupt();return;}
  try{
   lastValid=now;
   if(advice!=null)advice.advise(sensor,now);
   decisions++;brain.evaluate(sensor,now);
  }catch(Exception e){finish("Frame rejected");}
 }
 void act(String action,long time){
  if(!active())return;
  if(loop==null&&action.equals("STOP")){finish("controller stopped");return;}
  if(action.equals("WAIT"))return;
  GameButtons buttons=loop==null?this.buttons:loop.plan.moves.get(action);
  if(loop!=null&&buttons==null){finish("Unexpected move");return;}
  int mask=buttons==null?0:loop==null?buttons.mask(action):(1<<buttons.x.length)-1;
  if(mask==0&&(orbit?!action.equals("LEFT")&&!action.equals("RIGHT"):!action.equals("JUMP"))){finish("Unexpected controller choice");return;}
  long now=SystemClock.uptimeMillis();
  if(touching||now-lastTap<(loop!=null?32:orbit?75:110))return;
  if(agent.budget.exhausted(GoalSettings.limit(agent))){agent.reachLimit();return;}
  if(!safe()){interrupt();return;}
  GestureDescription g;
  if(mask!=0){
   try{g=GameGesture.build(agent,pkg,buttons,mask,loop==null?-1:window);}
   catch(Exception e){interrupt();return;}
  }else{
   int x=agent.screenWidth*(orbit?(action.equals("LEFT")?1:3):2)/4,y=agent.screenHeight/2;
   if(agent.floating!=null){
    Rect b=new Rect();agent.floating.bubble.getGlobalVisibleRect(b);
    int[] pos=new int[2];agent.floating.bubble.getLocationOnScreen(pos);
    b.offsetTo(pos[0],pos[1]);
    if(b.contains(x,y)){finish("Move floating button");return;}
   }
   Path path=new Path();path.moveTo(x,y);
   g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,orbit?68:32)).build();
  }
  long age=SystemClock.uptimeMillis()-time;
  if(time<=lost||age>(loop==null?100:DecisionLoop.MAX_AGE)){stale++;return;}
  touching=true;lastTap=now;latency.add(age);
  if(!agent.dispatchGesture(g,new AccessibilityService.GestureResultCallback(){
   public void onCompleted(GestureDescription g){touching=false;taps++;}
   public void onCancelled(GestureDescription g){if(active())finish("Gesture cancelled");}
  },null)){finish("Gesture rejected");return;}
  if(loop==null)LiveMonitor.event("INPUT","GESTURE");
  if(loop!=null)loop.dispatched(action,now-started);
  agent.step++;agent.budget.consume();
 }
 void interrupt(){if(active())agent.pauseGoal(I18n.text(agent,"game_ended"));}
 void cancel(){end("interrupted");}
 void finish(String reason){
  if(!active())return;
  if(!safe()){interrupt();return;}
  if(loop!=null)loop.attachReview();
  if(loop==null&&!reason.equals("duration")&&!reason.equals("controller stopped"))agent.noteFailure();
  end(reason);agent.observe(id);
 }
 void end(String reason){
  if(agent.gameSession!=this)return;
  LiveMonitor.event("LOOP","END "+taps+" gestures");
  agent.gameSession=null;ready=false;
  agent.handler.removeCallbacks(timeout);agent.handler.removeCallbacks(consentTimeout);
  if(advice!=null)advice.close();
  if(loop!=null)loop.close();else brain.close();
  if(capture!=null)capture.stopSelf();
  try{
   java.util.Collections.sort(latency);
   JSONObject result=new JSONObject().put("type","tool_result").put("tool",loop==null?"play_game":"decision_loop").put("status",reason)
    .put("frames",frames).put("evaluations",decisions).put("completed",taps).put("in_flight",touching)
    .put("elapsed_ms",started==0?0:SystemClock.uptimeMillis()-started).put("stale",stale);
   if(!latency.isEmpty())result.put("dispatch_p50_ms",latency.get((latency.size()-1)/2))
     .put("dispatch_p95_ms",latency.get((latency.size()*95-1)/100));
   if(advice!=null)result.put("api_calls",advice.calls).put("timely",advice.accepted).put("api_failed",advice.failed);
   if(loop!=null)loop.report(result);
   agent.remember(result);agent.log(result.toString());
  }catch(JSONException ignored){}
 }
}
