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
 static String project(Instrumentation test,Activity host)throws Exception{
  test.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
  long until=SystemClock.uptimeMillis()+12000;
  while(AgentService.instance==null&&SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
  AgentService a=AgentService.instance;
  if(a==null||WorkspaceBook.locked())throw new AssertionError("Idle test service required");
  host.startActivity(new android.content.Intent().setClassName("dev.androiduse.tests","dev.androiduse.AutomationFixture")
   .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("flight",true));
  until=SystemClock.uptimeMillis()+20000;
  while(true){
   android.view.accessibility.AccessibilityNodeInfo node=a.getRootInActiveWindow();
   if(node!=null&&"dev.androiduse.tests".equals(String.valueOf(node.getPackageName())))break;
   if(SystemClock.uptimeMillis()>until)throw new AssertionError("Fixture did not open");
   SystemClock.sleep(150);
  }
  SystemClock.sleep(600);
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
