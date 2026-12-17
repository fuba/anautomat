package dev.androiduse;

import java.util.*;
import java.util.function.*;
import org.json.*;

/** Host-side validation and deterministic macro callback/cancellation races. */
public final class AutomationTest {
 static int passed;
 interface Work{void run()throws Exception;}
 static void check(boolean value){if(!value)throw new AssertionError();passed++;}
 static void reject(Work work)throws Exception{try{work.run();}catch(Exception e){passed++;return;}throw new AssertionError("Unsafe input accepted");}
 public static void main(String[] args)throws Exception{
  check(WorkspacePolicy.macroName("check_display.star").equals("check_display.star"));
  check(WorkspacePolicy.sourceBytes("def main():\n    return \"日本語 😀\"\n").length>30);
  check(WorkspacePolicy.sourceBytes("a".repeat(32768)).length==32768);
  for(String name:new String[]{"../secret.star","/tmp/a.star","a/b.star","a\\b.star","a%2fb.star","content://x",".star","x.STAR","x.star\n","a".repeat(65)+".star"})reject(()->WorkspacePolicy.macroName(name));
  reject(()->WorkspacePolicy.sourceBytes(""));reject(()->WorkspacePolicy.sourceBytes("a".repeat(32769)));reject(()->WorkspacePolicy.sourceBytes("日".repeat(10923)));reject(()->WorkspacePolicy.sourceBytes("\ud800"));
  check(Protocol.validateAction(new JSONObject().put("type","save_macro").put("reason","test").put("name","test.star").put("code","def main():\n    return 1\n"),100,100).getString("type").equals("save_macro"));
  reject(()->Protocol.validateAction(new JSONObject().put("type","read_macro").put("reason","test").put("name","../escape.star"),100,100));
  reject(()->AutomationJson.object("{\"x\":"+"[".repeat(33)+"0"+"]".repeat(33)+"}",65536));
  reject(()->AutomationJson.check("{\"x\":1",65536));
  reject(()->AutomationJson.check("{'x':'\"','deep':"+"[".repeat(100)+"0"+"]".repeat(100)+",'close':'\"'}",65536));
  check(AutomationJson.object("{\"x\":\"[{}]\"}",100).getString("x").equals("[{}]"));
  JSONArray targets=new JSONArray("[{type:'fill',target:'Result',text:'338350',expect_package:'com.example.app'},{type:'tap_target',target:'Verify',expect_package:'com.example.app'}]");
  check(new MacroPlan(targets,100,100).count==2);
  for(String json:new String[]{"[{type:'fill',target:'Result',text:'x'}]","[{type:'tap_target',target:'',expect_package:'com.example.app'}]","[{type:'tap_target',target:'id:',expect_package:'com.example.app'}]","[{type:'tap_target',target:null,expect_package:'com.example.app'}]","[{type:'fill',target:'Result',text:4,expect_package:'com.example.app'}]"})reject(()->new MacroPlan(new JSONArray(json),100,100));
  macroTests();System.out.println("PASS: "+passed+" JSON / guarded targets / macro ordering / cancellation checks");
 }
 static final class Clock implements MacroExecution.Scheduler,LongSupplier{
  static final class Task{final long due;final Runnable work;Task(long due,Runnable work){this.due=due;this.work=work;}}
  long now;List<Task> tasks=new ArrayList<>();public long getAsLong(){return now;}public void post(Runnable task,long delay){tasks.add(new Task(now+delay,task));}
  public void remove(Runnable task){tasks.removeIf(t->t.work==task);}
  void advance(long ms){long end=now+ms;while(true){Task next=null;for(Task t:tasks)if(t.due<=end&&(next==null||t.due<next.due))next=t;if(next==null)break;tasks.remove(next);now=next.due;next.work.run();}now=end;}
 }
 static final class Driver implements MacroExecution.Driver{
  int calls;Runnable completion;Consumer<String> failure;String pkg="com.example.app";boolean text=true;
  String signal;
  JSONObject performed;
  public String condition(JSONArray cases){return signal;}
  boolean shown;
  public boolean visible(String target){return shown;}
  public String packageName(){return pkg;}public boolean containsText(String value){return text;}
  public void perform(JSONObject action,Runnable success,Consumer<String> error){calls++;performed=action;completion=success;failure=error;}
 }
 static MacroExecution execution(MacroPlan plan,Driver driver,Clock clock,List<JSONObject> results){return new MacroExecution(plan,driver,clock,clock,results::add);}
 static void macroTests()throws Exception{
  JSONArray actions=new JSONArray("[{type:'tap',x:2,y:3,expect_package:'com.example.app',expect_text:'Ready'},{type:'text',text:'done',delay_ms:0,expect_package:'com.example.app'}]");
  MacroPlan plan=new MacroPlan(actions,100,100);Driver driver=new Driver();Clock clock=new Clock();List<JSONObject> result=new ArrayList<>();MacroExecution run=execution(plan,driver,clock,result);run.start();check(driver.calls==1&&run.completed==0);Runnable first=driver.completion;first.run();first.run();check(run.completed==1);clock.advance(99);check(driver.calls==1);clock.advance(1);check(driver.calls==2);first.run();check(run.completed==1);driver.completion.run();clock.advance(0);check(result.size()==1&&result.get(0).getInt("completed")==2&&result.get(0).getString("status").equals("completed"));clock.advance(30000);check(result.size()==1);
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();JSONObject cancelled=run.cancel("pause");driver.completion.run();clock.advance(30000);check(driver.calls==1&&result.isEmpty()&&cancelled.getBoolean("in_flight")&&cancelled.getInt("completed")==0);
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();driver.completion.run();run.cancel("pause between actions");clock.advance(30000);check(driver.calls==1&&result.isEmpty());
  driver=new Driver();driver.pkg="other.app";clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();check(driver.calls==0&&result.get(0).getString("status").equals("failed"));
  driver=new Driver();driver.text=false;clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();check(driver.calls==0&&result.size()==1);
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();driver.failure.accept("rejected");driver.completion.run();clock.advance(30000);check(driver.calls==1&&result.size()==1&&result.get(0).getInt("completed")==0);
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(plan,driver,clock,result);run.start();clock.advance(MacroExecution.TIMEOUT);driver.completion.run();check(result.size()==1&&result.get(0).getBoolean("in_flight")&&driver.calls==1);
  JSONObject screen=new JSONObject("{package:'com.example.app',width:100,height:100}");
  JSONObject route=new JSONObject("{action:{type:'navigate',reason:'Browse',path:['System','Languages']}}");
  MacroPlan nav=new MacroPlan(PlannerAction.decode(route.toString(),screen).getJSONArray("actions"),100,100);
  check(nav.actions.getJSONObject(1).getBoolean("await_new"));
  route.getJSONObject("action").getJSONArray("path").put(1,"System");
  reject(()->PlannerAction.decode(route.toString(),screen));
  for(int mode=0;mode<4;mode++){
   driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(nav,driver,clock,result);
   run.start();driver.completion.run();clock.advance(120);check(driver.calls==1);
   if(mode==1)run.cancel("paused");
   if(mode==2)driver.pkg="other";
   driver.shown=mode!=3;run.changed();clock.advance(0);
   if(mode==0){check(driver.calls==2);driver.completion.run();}
   clock.advance(2500);
   if(mode!=0)check(driver.calls==1);
   if(mode==1)check(result.isEmpty());
   else check(result.size()==1&&result.get(0).getString("status").equals(mode==0?"completed":"failed"));
  }
  JSONObject start=new JSONObject("{package:'home.app',apps:[{package:'com.example.app'}],width:100,height:100,goal:'Open Settings then Display'}");
  JSONObject jump=new JSONObject("{action:{type:'launch_path',reason:'Browse',package:'com.example.app',path:['Display']}}");
  MacroPlan launch=new MacroPlan(PlannerAction.decode(jump.toString(),start).getJSONArray("actions"),100,100);
  check(launch.count==2&&launch.actions.getJSONObject(1).getBoolean("await_app"));
  reject(()->PlannerAction.decode(jump.toString(),new JSONObject(start.toString()).put("goal","Other")));
  reject(()->PlannerAction.decode(jump.toString(),new JSONObject(start.toString()).put("apps",new JSONArray())));
  reject(()->PlannerAction.decode(jump.toString(),new JSONObject(start.toString()).put("package","com.example.app")));
  reject(()->new MacroPlan(new JSONArray().put(launch.actions.getJSONObject(1)),100,100));
  reject(()->PlannerAction.decode(jump.toString(),new JSONObject(start.toString()).put("history",new JSONArray("[{type:'user_instruction'}]"))));
  JSONObject raw=new JSONObject().put("type","macro").put("reason","Browse").put("actions",launch.actions);
  reject(()->PlannerAction.decode(new JSONObject().put("action",raw).toString(),start));
  JSONObject longer=new JSONObject(jump.toString());
  longer.getJSONObject("action").getJSONArray("path").put("Details");
  JSONObject extended=new JSONObject(start.toString()).put("goal","Display then Details");
  MacroPlan multi=new MacroPlan(PlannerAction.decode(longer.toString(),extended).getJSONArray("actions"),100,100);
  check(multi.count==3&&multi.actions.getJSONObject(2).getBoolean("await_new"));
  for(int mode=0;mode<6;mode++){
   driver=new Driver();driver.pkg="home.app";clock=new Clock();result=new ArrayList<>();
   run=execution(launch,driver,clock,result);run.start();driver.completion.run();clock.advance(300);
   check(driver.calls==1);
   driver.pkg=mode==1?"other.app":"com.example.app";driver.shown=mode!=2;
   run.changed();clock.advance(90);check(driver.calls==1);
   if(mode==3)run.cancel("pause");
   if(mode==4)driver.pkg="home.app";
   if(mode==5)driver.shown=false;
   clock.advance(100);
   if(mode==0){check(driver.calls==2);driver.completion.run();}
   clock.advance(5000);
   if(mode!=0)check(driver.calls==1);
   if(mode==3)check(result.isEmpty());
   else check(result.size()==1&&result.get(0).getString("status").equals(mode==0?"completed":"failed"));
  }
  JSONObject reaction=new JSONObject("{action:{type:'react',reason:'Read',cases:[{when:'Red',target:'Report'},{when:'Blue',target:'Chart'}]}}");
  MacroPlan reactive=new MacroPlan(PlannerAction.decode(reaction.toString(),screen).getJSONArray("actions"),100,100);
  for(int mode=0;mode<4;mode++){
   driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(reactive,driver,clock,result);
   run.start();clock.advance(250);check(driver.calls==0);
   if(mode==1)run.cancel("pause");
   if(mode==2)driver.pkg="wrong.app";
   if(mode!=3)driver.signal="Blue";
   run.changed();clock.advance(0);
   if(mode==0){
    check(driver.calls==1&&driver.performed.getString("target").equals("Chart")&&driver.performed.getString("expect_text").equals("Blue"));
    driver.completion.run();
   }
   clock.advance(6000);
   if(mode!=0)check(driver.calls==0);
   if(mode==1)check(result.isEmpty());
   else check(result.size()==1&&result.get(0).getString("status").equals(mode==0?"completed":"failed"));
  }
  JSONArray choices=reaction.getJSONObject("action").getJSONArray("cases");
  choices.getJSONObject(0).put("when","Blue");
  reject(()->PlannerAction.decode(reaction.toString(),screen));
  choices.getJSONObject(0).put("when","Red").put("target",123);
  reject(()->PlannerAction.decode(reaction.toString(),screen));
  reject(()->new MacroPlan(new JSONArray(),100,100));
  for(String json:new String[]{"[{type:'macro',actions:[]}]","[{type:'run_code',code:'return 1;'}]","[{type:'tap',x:100,y:1}]","[{type:'wait',delay_ms:-1}]","[{type:'wait',delay_ms:0.5}]","[{type:'wait',delay_ms:'0'}]","[{type:'wait',delay_ms:9007199254740992}]","[{type:'home',expect_package:''}]","[{type:'home',expect_text:4}]","[{type:'home',unknown:true}]","[{type:'home'},{type:'shell'}]"})reject(()->new MacroPlan(new JSONArray(json),100,100));
  check(MacroPlan.guard(new JSONObject().put("expect_text",JSONObject.NULL),"expect_text").isEmpty());
  reject(()->new MacroPlan(new JSONArray("[{type:'tap',x:1,y:1,expect_package:null}]"),100,100));
  JSONArray longBatch=new JSONArray();for(int i=0;i<33;i++)longBatch.put(new JSONObject().put("type","home"));reject(()->new MacroPlan(longBatch,100,100));
  MacroPlan slow=new MacroPlan(new JSONArray("[{type:'wait',delay_ms:3000000000},{type:'home',delay_ms:60000}]"),100,100);
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(slow,driver,clock,result);
  run.start();driver.completion.run();clock.advance(2999999999L);
  check(driver.calls==1&&result.isEmpty());clock.advance(1);check(driver.calls==2);
  driver.completion.run();clock.advance(59999);check(result.isEmpty());clock.advance(1);
  check(result.size()==1&&result.get(0).getString("status").equals("completed")&&clock.tasks.isEmpty());
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(slow,driver,clock,result);
  run.start();driver.completion.run();clock.advance(21000);cancelled=run.cancel("stop");
  check(clock.tasks.isEmpty()&&!cancelled.getBoolean("in_flight")&&cancelled.getInt("completed")==1);
  clock.advance(3000000000L);check(driver.calls==1&&result.isEmpty());
  driver=new Driver();clock=new Clock();result=new ArrayList<>();run=execution(slow,driver,clock,result);
  run.start();driver.completion.run();clock.advance(3000000000L+MacroExecution.TIMEOUT);
  check(result.size()==1&&result.get(0).getInt("completed")==1&&result.get(0).getBoolean("in_flight"));
  check(Protocol.validateAction(new JSONObject().put("type","macro").put("reason","").put("actions",actions),100,100).getJSONArray("actions").length()==2);
  check(Protocol.validateAction(new JSONObject().put("type","run_code").put("reason","").put("code","def main():\n    return 1\n"),100,100).getString("type").equals("run_code"));
  reject(()->Protocol.validateAction(new JSONObject().put("type","run_code").put("reason","").put("code","x".repeat(32769)),100,100));
 }
}
