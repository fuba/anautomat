package dev.androiduse;
import java.io.*;
import java.security.*;
import java.security.interfaces.RSAPublicKey;
import java.nio.charset.StandardCharsets;
import org.json.*;

public final class ProtocolTest {
 static int passed;
 interface Work{void run()throws Exception;}
 static void reject(Work work)throws Exception{try{work.run();}catch(Exception e){passed++;return;}throw new AssertionError("Invalid input was accepted");}
 static void check(boolean value){if(!value)throw new AssertionError();passed++;}
 static String jwt(JSONObject claims,KeyPair pair)throws Exception{String body=Protocol.b64("{\"alg\":\"RS256\",\"kid\":\"test\"}".getBytes(StandardCharsets.UTF_8))+"."+Protocol.b64(claims.toString().getBytes(StandardCharsets.UTF_8));Signature s=Signature.getInstance("SHA256withRSA");s.initSign(pair.getPrivate());s.update(body.getBytes(StandardCharsets.US_ASCII));return body+"."+Protocol.b64(s.sign());}
 static JSONObject releaseFixture()throws Exception{
  JSONArray assets=new JSONArray();for(String name:new String[]{"anautomat.apk","SHA256SUMS"})assets.put(new JSONObject().put("name",name).put("state","uploaded").put("size",123).put("browser_download_url","https://github.com/fuba/anautomat/releases/download/v0.1.10/"+name));
  return new JSONObject().put("tag_name","v0.1.10").put("draft",false).put("prerelease",false).put("assets",assets);
 }
 static JSONObject releaseFixture(String tag,boolean beta)throws Exception{
  return new JSONObject(releaseFixture().toString().replace("v0.1.10",tag)).put("prerelease",beta);
 }
 static void updatePolicyTests()throws Exception{
  JSONObject stable=releaseFixture("v1.6.1",false);
  JSONObject first=releaseFixture("v1.7.0-beta.1",true);
  JSONObject later=releaseFixture("v1.7.0-beta.10",true);
  JSONObject promoted=releaseFixture("v1.7.0",false);
  check(UpdatePolicy.versionCode("v1.6.1")==1006001);
  check(UpdatePolicy.versionCode("v1.7.0-beta.1")==1006901);
  check(UpdatePolicy.versionCode("v1.7.0-beta.99")==1006999);
  check(UpdatePolicy.versionCode("v1.7.0")==1007000);
  check(UpdatePolicy.versionCode("v2.0.0-beta.1")==1999901);
  for(String tag:new String[]{"v0.0.0","v0.0.0-beta.1","v1.6.901","v1.6.1-beta.1","v1.7.0-beta.0","v1.7.0-beta.01","v1.7.0-beta.100","v1.7.0-rc.1","v1.7.0-BETA.1","v1.7.0-beta.1/../x"})reject(()->UpdatePolicy.versionCode(tag));
  reject(()->new UpdatePolicy(first));
  reject(()->new UpdatePolicy(releaseFixture("v1.7.0-beta.1",false),true));
  reject(()->new UpdatePolicy(releaseFixture("v1.7.0",true),true));
  check(new UpdatePolicy(first,true).beta);
  check(!new UpdatePolicy(stable,true).beta);
  check(UpdatePolicy.select(stable,null)==stable);
  JSONArray recent=new JSONArray().put(first).put(releaseFixture("v1.7.0-beta.11",true).put("draft",true))
    .put(releaseFixture("v1.7.0-rc.1",true)).put(releaseFixture("v1.7.0-beta.12",true).put("assets",new JSONArray()))
    .put(releaseFixture("v1.8.0",false)).put(JSONObject.NULL);
  check(UpdatePolicy.select(stable,recent)==first);
  recent.put(later).put(releaseFixture("v1.7.0-beta.2",true));
  check(UpdatePolicy.select(stable,recent)==later);
  check(UpdatePolicy.select(promoted,recent)==promoted);
  check(UpdatePolicy.select(stable,new JSONArray())==stable);
  reject(()->UpdatePolicy.select(first,recent));
  check(UpdatePolicy.versionCode("v0.1.10")==1010);check(UpdatePolicy.versionCode("v1.2.3")==1002003);
  for(String tag:new String[]{"v01.1.1","v1.1000.0","1.0.0","v1.0.0-beta","v1.0.0/../x","v-1.0.0"})reject(()->UpdatePolicy.versionCode(tag));
  UpdatePolicy valid=new UpdatePolicy(releaseFixture());check(valid.code==1010&&valid.version.equals("0.1.10"));
  reject(()->new UpdatePolicy(releaseFixture().put("draft",true)));reject(()->new UpdatePolicy(releaseFixture().put("prerelease",true)));
  JSONObject wrong=releaseFixture();wrong.getJSONArray("assets").getJSONObject(0).put("browser_download_url","https://evil.example/anautomat.apk");reject(()->new UpdatePolicy(wrong));
  JSONObject huge=releaseFixture();huge.getJSONArray("assets").getJSONObject(0).put("size",UpdatePolicy.MAX_APK+1);reject(()->new UpdatePolicy(huge));
  JSONObject duplicate=releaseFixture();duplicate.getJSONArray("assets").put(duplicate.getJSONArray("assets").getJSONObject(0));reject(()->new UpdatePolicy(duplicate));
  JSONObject missing=releaseFixture();missing.getJSONArray("assets").remove(0);reject(()->new UpdatePolicy(missing));
  JSONObject digest=releaseFixture();digest.getJSONArray("assets").getJSONObject(0).put("digest","sha256:no");reject(()->new UpdatePolicy(digest));
  String hash="a".repeat(64);check(UpdatePolicy.checksum((hash+"  anautomat.apk\n").getBytes(StandardCharsets.US_ASCII)).equals(hash));
  reject(()->UpdatePolicy.checksum((hash+"  another.apk").getBytes(StandardCharsets.US_ASCII)));
  reject(()->UpdatePolicy.checksum((hash+"  anautomat.apk\n"+hash+"  anautomat.apk").getBytes(StandardCharsets.US_ASCII)));
  for(String host:new String[]{"http://github.com/a","https://github.com.evil.example/a","https://user@github.com/a","https://github.com:444/a","https://evil.example/a","file:///a"})check(!UpdatePolicy.trusted(host));
  check(UpdatePolicy.trusted(UpdatePolicy.API));check(UpdatePolicy.trusted("https://release-assets.githubusercontent.com/a?token=example"));
 }
 static void settleTests(){
  ScreenSettle tap=new ScreenSettle("tap","app",100);
  check(!tap.change(99,120,"app",false)&&!tap.change(110,120,"keyboard",false));
  check(tap.change(110,120,"app",false)&&tap.due()==-1);
  tap.finish(200);
  check(tap.due()==300);
  check(tap.change(260,270,"other",true)&&tap.due()==350);
  check(tap.change(1180,1190,"other",true)&&tap.due()==1200);
  ScreenSettle launch=new ScreenSettle("launch","new",0);
  launch.finish(10);
  check(!launch.change(50,50,"old",true)&&launch.due()==1010);
  check(launch.change(50,50,"new",true)&&launch.due()==230);
  ScreenSettle page=new ScreenSettle("system_page","settings",100);
  page.finish(150);
  check(!page.change(160,175,"clock",true)&&page.due()==1150);
  check(page.change(170,180,"settings",true)&&page.due()==295);
  check(page.change(300,310,"settings",false)&&page.due()==385);
  check(page.waitingForApp("clock",700)&&!page.waitingForApp("settings",700));
  check(!page.waitingForApp("",1750));
  ScreenSettle wait=new ScreenSettle("wait","app",0);
  wait.finish(10);
  check(!wait.change(20,30,"app",true)&&wait.due()==1010);
  ScreenSettle text=new ScreenSettle("text","app",0);
  text.finish(10);
  check(text.due()==360&&text.change(20,30,"app",false)&&text.due()==75);
  ScreenSettle opening=new ScreenSettle("launch","settings",100);
  opening.finish(150);
  check(opening.waitingForApp("clock",650)&&opening.waitingForApp("",1000));
  check(!opening.waitingForApp("settings",500)&&!opening.waitingForApp("clock",1750));
  ScreenSettle last=new ScreenSettle("tap_target","app",100);
  last.finish(110);
  last.limit(510);
  check(last.due()==510&&last.change(250,260,"app",false)&&last.due()==340);
  check(last.change(480,490,"app",false)&&last.due()==510);
 }
 static void gameTests()throws Exception{
  JSONObject screen=new JSONObject("{package:example.game,nodes:[],width:900,height:1600,preview_width:360,preview_height:640,game_preview:true,vision:'image',goal:'Tap star 3 times'}");
  String schema=PlannerAction.schema(false,true,true,false).toString();
  check(!schema.contains("play_game")&&PlannerAction.schema(false,true,true,false,true).toString().contains("play_game"));
  check(!schema.contains("decision_loop")&&PlannerAction.schema(false,true,true,false,false,false,false,false,true).toString().contains("decision_loop"));
  String loop=new JSONObject("{action:{type:decision_loop,mission:'Reach exit',reason:'Fast',moves:[{name:LEFT,buttons:[{x:60,y:450,start_ms:0,hold_ms:80}]},{name:RIGHT_FLIP,buttons:[{x:300,y:450,start_ms:0,hold_ms:120},{x:80,y:400,start_ms:40,hold_ms:70}]}]}}").toString();
  JSONObject ordinary=new JSONObject("{package:example.dashboard,width:360,height:640,vision:image,nodes:[{text:Increase},{text:Decrease},{text:Reset},{text:Counter}],decision_required:true}");
  String mapping=PlannerAction.mappingSchema().toString();
  check(mapping.contains("decision_loop")&&mapping.contains("ask_user")&&mapping.contains("blocked")&&!mapping.contains("\"tap\"")&&!mapping.contains("play_game")&&!mapping.contains("macro"));
  check(PlannerAction.schema(false,false,false,false,false,false,false,false,true).toString().contains("decision_loop"));
  check(DecisionPlan.canMap(ordinary));
  DecisionPlan nativePlan=new DecisionPlan(PlannerAction.decode(loop,ordinary),ordinary);
  check(nativePlan.moves.get("LEFT").x[0]==60);
  reject(()->PlannerAction.decode(new JSONObject("{action:{type:tap,x:1,y:2,reason:Skip}}").toString(),ordinary));
  check(PlannerAction.decode(new JSONObject("{action:{type:blocked,reason:Unsafe}}").toString(),ordinary).getString("type").equals("blocked"));
  for(String pkg:new String[]{"com.android.settings","android","dev.androiduse","com.google.android.permissioncontroller"})
   reject(()->PlannerAction.decode(loop,new JSONObject(ordinary.toString()).put("package",pkg)));
  for(String field:new String[]{"password","editable"})
   reject(()->PlannerAction.decode(loop,new JSONObject(ordinary.toString()).put("nodes",new JSONArray().put(new JSONObject().put(field,true)))));
  reject(()->PlannerAction.decode(loop,new JSONObject(ordinary.toString()).put("vision","nodes")));
  DecisionPlan plan=new DecisionPlan(PlannerAction.decode(loop,screen),screen);
  check(plan.moves.get("LEFT").x[0]==151&&plan.moves.get("RIGHT_FLIP").start[1]==40);
  for(String invalid:new String[]{"WAIT","FAILED","RIGHT_FLIP","A+B","left"})reject(()->PlannerAction.decode(loop.replace("LEFT",invalid),screen));
  reject(()->PlannerAction.decode(loop.replace("450","900"),screen));
  reject(()->PlannerAction.decode(loop,new JSONObject(screen.toString()).put("region_x",0)));
  FrameHistory history=new FrameHistory();
  for(int i=0;i<=40000;i+=40)history.add(i,"F"+i);
  JSONArray review=history.review();
  check(review.length()<=16&&review.getJSONObject(0).getInt("ms")==10000&&review.getJSONObject(review.length()-1).getInt("ms")==40000);
  JSONObject body=plan.request(history.recent(40000));
  check(body.getJSONArray("input").getJSONObject(0).getJSONArray("content").length()==4);
  check(body.getJSONArray("questions").getJSONObject(0).getJSONArray("choices").length()==8);
  for(String move:new String[]{"WAIT","RIGHT_FLIP","SUCCESS","FAILED","REPLAN","UNCERTAIN","STUCK"})
   check(plan.parse(new JSONObject("{answers:[{type:choice,choice:"+move+"}]}")).equals(move));
  reject(()->plan.parse(new JSONObject("{answers:[{type:choice,choice:TAP}]}")));
  reject(()->plan.parse(new JSONObject("{answers:[{type:choice,choice:LEFT},{type:choice,choice:FAILED}]}")));
  JSONObject play=new JSONObject("{type:play_game,reason:'Course',seconds:60,colors:['#ffb000','#0080ff'],mode:flight,code:'def main(): return 1',advice:false}");
  JSONObject session=new JSONObject().put("action",play);
  check(PlannerAction.decode(session.toString(),screen).getInt("seconds")==60);
  JSONObject combo=new JSONObject("{action:{type:multi_touch,reason:'Jump while moving',buttons:[{x:60,y:450,start_ms:0,hold_ms:800},{x:300,y:450,start_ms:200,hold_ms:80}]}}");
  JSONObject press=PlannerAction.decode(combo.toString(),screen);
  GameButtons buttons=GameButtons.read(press,screen);
  check(buttons.x[0]==151&&buttons.y[1]==1126&&buttons.start[1]==200&&buttons.hold[0]==800);
  check(buttons.mask("A+B")==3&&buttons.mask("A")==1&&buttons.mask("B")==0&&buttons.mask("A+A")==0&&buttons.mask("A+C")==0);
  check(schema.contains("multi_touch")&&!schema.contains("record_screen"));
  check(!PlannerAction.schema(false,true).toString().contains("multi_touch"));
  check(PlannerAction.schema(false,true,true,false,true,true).toString().contains("record_screen"));
  play.put("buttons",press.getJSONArray("buttons"));
  check(PlannerAction.decode(session.toString(),screen).getJSONArray("buttons").length()==2);
  play.remove("buttons");
  JSONObject second=combo.getJSONObject("action").getJSONArray("buttons").getJSONObject(1);
  for(Object invalid:new Object[]{-1,800,1.5,"200",Integer.MAX_VALUE}){
   second.put("start_ms",invalid);reject(()->PlannerAction.decode(combo.toString(),screen));
  }
  second.put("start_ms",0).put("x",60);reject(()->PlannerAction.decode(combo.toString(),screen));
  second.put("x",360);reject(()->PlannerAction.decode(combo.toString(),screen));
  second.put("x",300);check(PlannerAction.decode(combo.toString(),screen).has("buttons"));
  reject(()->PlannerAction.decode(combo.toString(),new JSONObject(screen.toString()).put("game_preview",false)));
  String record=new JSONObject("{action:{type:record_screen,reason:'See movement',seconds:3}}").toString();
  reject(()->PlannerAction.decode(record,screen));
  JSONObject allowed=new JSONObject(screen.toString()).put("can_record",true);
  check(PlannerAction.decode(record.replace(":3",":60"),allowed).getInt("seconds")==60);
  JSONObject checked=new JSONObject(allowed.toString()).put("check_result",true);
  JSONObject required=PlannerAction.schema(false,true,true,false,true,true,true,true).getJSONObject("properties");
  check(required.has("outcome")&&required.has("review")&&!PlannerAction.schema(false,true,true,false,true,true).getJSONObject("properties").has("outcome"));
  JSONObject finish=new JSONObject("{action:{type:done,reason:'At target'}}");
  reject(()->PlannerAction.decode(finish.toString(),checked));
  for(String outcome:new String[]{"failed","uncertain"})
   check(PlannerAction.decode(finish.put("outcome",outcome).toString(),checked).getString("type").equals("review_failure"));
  check(PlannerAction.decode(finish.put("outcome","progress").toString(),checked).getString("type").equals("done"));
  reject(()->PlannerAction.decode(finish.put("outcome","ok").toString(),checked));
  String blocked=new JSONObject("{action:{type:blocked,reason:'Stuck'}}").toString();
  check(PlannerAction.decode(new JSONObject(blocked).put("outcome","failed").toString(),checked).getString("type").equals("blocked"));
  check(PlannerAction.decode(blocked,screen).getString("type").equals("blocked"));
  JSONObject reviewed=new JSONObject(checked.toString()).put("review_clip",true).put("clip",new JSONArray());
  JSONObject retry=new JSONObject("{outcome:failed,action:{type:tap,x:80,y:140,reason:'Retry later',record_seconds:0,finish_when:null}}");
  reject(()->PlannerAction.decode(retry.toString(),reviewed));
  JSONObject summary=new JSONObject("{observed:'Player fell',adjustment:'Jump later'}");
  retry.put("review",summary);
  JSONObject adjusted=PlannerAction.decode(retry.toString(),reviewed);
  check(adjusted.has("_clip_review")&&adjusted.getInt("record_seconds")==2);
  check(!PlannerAction.decode(retry.put("outcome","progress").toString(),reviewed).has("record_seconds"));
  summary.put("adjustment"," ");
  reject(()->PlannerAction.decode(retry.toString(),reviewed));
  reject(()->PlannerAction.decode(retry.toString(),screen));
  check(!schema.contains("record_seconds")&&PlannerAction.schema(false,true,true,false,true,true).toString().contains("record_seconds"));
  JSONObject recordedTap=new JSONObject("{action:{type:tap,x:80,y:140,reason:'Retry',record_seconds:2,finish_when:null}}");
  reject(()->PlannerAction.decode(recordedTap.toString(),screen));
  JSONObject decodedTap=PlannerAction.decode(recordedTap.toString(),allowed);
  check(decodedTap.getInt("record_seconds")==2&&decodedTap.getInt("x")==201);
  recordedTap.getJSONObject("action").put("record_seconds",0);
  check(!PlannerAction.decode(recordedTap.toString(),allowed).has("record_seconds"));
  for(Object bad:new Object[]{-1,61,1.5,"2",true,JSONObject.NULL}){
   recordedTap.getJSONObject("action").put("record_seconds",bad);
   reject(()->PlannerAction.decode(recordedTap.toString(),allowed));
  }
  reject(()->PlannerAction.decode(new JSONObject("{action:{type:home,reason:'Leave',record_seconds:2}}").toString(),allowed));
  combo.getJSONObject("action").put("record_seconds",3);
  check(PlannerAction.decode(combo.toString(),allowed).getInt("record_seconds")==3);
  check(PlannerAction.decode(record,allowed).getInt("seconds")==3);
  for(String invalid:new String[]{"-1","0","61","2.5"})reject(()->PlannerAction.decode(record.replace(":3",":"+invalid),allowed));
  allowed.put("clip",new JSONArray("[{ms:0,data:'FRAME_A'},{ms:387,data:'FRAME_B'}]")).put("image","CURRENT");
  JSONArray content=Observation.content(allowed);
  check(content.length()==7&&!content.getJSONObject(0).getString("text").contains("FRAME_"));
  check(content.getJSONObject(2).getString("image_url").endsWith("FRAME_A")&&content.getJSONObject(3).getString("text").contains("387"));
  check(content.getJSONObject(4).getString("image_url").endsWith("FRAME_B")&&content.getJSONObject(6).getString("image_url").endsWith("CURRENT"));
  reject(()->PlannerAction.decode(session.toString(),new JSONObject(screen.toString()).put("region_x",0)));
  reject(()->PlannerAction.decode(session.toString(),new JSONObject(screen.toString()).put("game_preview",false)));
  for(Object invalid:new Object[]{0,91,2.5,"60",JSONObject.NULL}){
   play.put("seconds",invalid);reject(()->PlannerAction.decode(session.toString(),screen));
  }
  play.put("seconds",10).put("mode","arbitrary");
  reject(()->PlannerAction.decode(session.toString(),screen));
  check(schema.contains("tap_icon")&&schema.contains("inspect_region"));
  check(!PlannerAction.schema(false,true).toString().contains("tap_icon"));
  JSONObject tool=new JSONObject("{type:tap_icon,reason:'Star',x:110,y:200,w:60,h:50,count:3}");
  JSONObject envelope=new JSONObject().put("action",tool);
  check(PlannerAction.decode(envelope.toString(),screen).getInt("count")==3);
  for(Object invalid:new Object[]{0,2,7,3.1,"3",JSONObject.NULL})reject(()->PlannerAction.decode(new JSONObject().put("action",tool.put("count",invalid)).toString(),screen));
  tool.put("count",3);
  reject(()->PlannerAction.decode(envelope.toString(),screen.put("follow_ups",new JSONArray())));
  screen.remove("follow_ups");
  reject(()->PlannerAction.decode(envelope.toString(),screen.put("game_preview",false)));
  screen.put("game_preview",true);
  tool.remove("count");tool.put("type","inspect_region");
  JSONObject request=PlannerAction.decode(envelope.toString(),screen);
  VisionBox box=VisionBox.read(request,360,640).nativeBox(360,640,900,1600);
  check(box.x==275&&box.y==500&&box.w==150&&box.h==125);
  for(Object invalid:new Object[]{-1,301,310.5,Integer.MAX_VALUE,"0"})reject(()->PlannerAction.decode(new JSONObject().put("action",tool.put("x",invalid)).toString(),screen));
  JSONObject crop=new JSONObject("{package:example.game,width:900,height:1600,region_x:275,region_y:500,preview_width:150,preview_height:125,vision:'image',nodes:[{text:'Outside'}]}");
  JSONObject wire=new JSONObject(Observation.content(crop).getJSONObject(0).getString("text"));
  check(wire.getJSONArray("nodes").length()==0&&wire.getInt("width")==150);
  JSONObject swipe=new JSONObject("{action:{type:swipe,reason:'Drag',x:0,y:1,x2:149,y2:124}}");
  JSONObject mapped=PlannerAction.decode(swipe.toString(),crop);
  check(mapped.getInt("x")==275&&mapped.getInt("y")==501&&mapped.getInt("x2")==424&&mapped.getInt("y2")==624);
  check(mapped.getString("expect_package").equals("example.game"));
  swipe.getJSONObject("action").put("y",125);
  reject(()->PlannerAction.decode(swipe.toString(),crop));
  reject(()->PlannerAction.decode(new JSONObject("{action:{type:home,reason:'Leave'}}").toString(),crop));
 }
 static void plannerTests()throws Exception{
  gameTests();
  JSONObject node=new JSONObject().put("text","Sample").put("description","").put("hint","").put("id","")
    .put("bounds","[0,0][50,90]").put("editable",true).put("clickable",false);
  JSONObject observation=new JSONObject().put("width",100).put("height",120).put("package","app.test")
    .put("vision","nodes").put("nodes",new JSONArray().put(node).put(new JSONObject().put("password",true)));
  JSONObject wire=new JSONObject(Observation.content(observation).getJSONObject(0).getString("text"));
  JSONObject first=wire.getJSONArray("nodes").getJSONObject(0);
  check(first.getBoolean("editable")&&first.getString("text").equals("Sample")&&first.has("bounds"));
  check(!first.has("hint")&&!first.has("clickable")&&node.has("hint")&&node.has("clickable"));
  check(wire.getJSONArray("nodes").getJSONObject(1).getBoolean("password"));
  JSONArray dense=new JSONArray();
  for(int i=0;i<120;i++){
   JSONObject item=new JSONObject().put("bounds","[0,"+i+"][720,"+(i+1)+"]");
   if(i%4==0)item.put("password",true);
   else item.put("text","Item "+i).put("id","app.test:id/row").put(i%2==0?"editable":"clickable",true);
   dense.put(item);
  }
  JSONObject source=new JSONObject().put("nodes",dense);
  String packed=Observation.content(source).getJSONObject(0).getString("text");
  JSONObject table=new JSONObject(packed);
  check(!table.has("nodes")&&dense.length()==table.getJSONArray("node_rows").length());
  check(packed.length()<source.toString().length()*0.8);
  System.out.println("Tree characters "+source.toString().length()+" -> "+packed.length());
  for(int i=0;i<dense.length();i++){
   JSONArray row=table.getJSONArray("node_rows").getJSONArray(i);
   JSONArray keys=table.getJSONArray("node_layouts").getJSONArray(row.getInt(0));
   JSONObject original=dense.getJSONObject(i);
   check(keys.length()==original.length()&&row.length()==keys.length()+1);
   for(int j=0;j<keys.length();j++)check(original.get(keys.getString(j)).equals(row.get(j+1)));
  }
  dense.getJSONObject(0).put("future_field","preserve");
  check(new JSONObject(Observation.content(source).getJSONObject(0).getString("text")).has("nodes"));
  for(boolean code:new boolean[]{false,true})for(boolean vision:new boolean[]{false,true}){
   JSONObject schema=PlannerAction.schema(code,vision);
   JSONArray variants=schema.getJSONObject("properties").getJSONObject("action").getJSONArray("anyOf");
   java.util.Set<String> types=new java.util.HashSet<>();
   for(int i=0;i<variants.length();i++){
    JSONObject properties=variants.getJSONObject(i).getJSONObject("properties");
    JSONArray choices=properties.getJSONObject("type").getJSONArray("enum");
    for(int j=0;j<choices.length();j++){
     String type=choices.getString(j);
     check(types.add(type));
     if(type.equals("tap"))check(properties.length()==5&&properties.has("finish_when")&&properties.has("x")&&properties.has("y"));
     if(type.equals("done"))check(properties.length()==2&&properties.has("reason"));
    }
   }
   check(types.containsAll(MacroPlan.TYPES)&&types.contains("macro")&&types.contains("show_overlay"));
   check(types.contains("inspect_screen")==vision&&types.contains("run_code")==code);
   check(types.contains("read_code")==code&&types.containsAll(java.util.List.of("read_run","list_runs","list_answers")));
  }
  JSONObject lookup=new JSONObject().put("type","read_run").put("reason","Check previous result").put("offset",0).put("run","a".repeat(32));
  check(Protocol.validateAction(lookup,100,100)==lookup);
  for(Object offset:new Object[]{-1,0.5,"0",JSONObject.NULL,4294967296L})reject(()->Protocol.validateAction(lookup.put("offset",offset),100,100));
  for(String id:new String[]{"../other","content://private","", "0".repeat(33)})reject(()->Protocol.validateAction(lookup.put("offset",0).put("run",id),100,100));
  reject(()->Protocol.validateAction(lookup.put("type","read_code").put("run","a".repeat(32)).put("step",-1),100,100));
  reject(()->new MacroPlan(new JSONArray().put(lookup.put("step",2)),100,100));
  String fill="{\"action\":{\"type\":\"fill\",\"target\":\"Sample\",\"text\":\"A\",\"reason\":\"Enter\"}}";
  JSONObject delayed=new JSONObject().put("type","macro").put("reason","Wait").put("actions",new JSONArray().put(new JSONObject().put("type","wait").put("delay_ms",60000)));
  JSONObject envelope=new JSONObject().put("action",delayed);
  check(PlannerAction.decode(envelope.toString(),observation).getJSONArray("actions").getJSONObject(0).getLong("delay_ms")==60000);
  delayed.getJSONArray("actions").getJSONObject(0).put("delay_ms",-1);
  try{PlannerAction.decode(envelope.toString(),observation);throw new AssertionError("Invalid delay accepted");}
  catch(PlannerAction.Rejected e){check(e.tool.equals("macro")&&e.getMessage().contains("delay_ms"));}
  check(PlannerAction.decode(fill,observation).getString("expect_package").equals("app.test"));
  for(String screen:Protocol.SCREENS){
   JSONObject open=new JSONObject().put("type","open_screen").put("reason","View").put("screen",screen);
   check(Protocol.validateAction(open,900,1600)==open);
   reject(()->new MacroPlan(new JSONArray().put(open),900,1600));
   reject(()->Protocol.validateAction(open.put("package","evil"),900,1600));
  }
  reject(()->Protocol.validateAction(new JSONObject("{type:'open_screen',reason:'View',screen:'android.intent.action.VIEW'}"),900,1600));
  JSONArray intermediate=new JSONArray("[{text:'Ready'},{description:'Next'},{editable:true,text:'private'}]");
  check(Observation.pageLabels(intermediate).toString().equals("[\"Ready\",\"Next\"]"));
  check(Observation.pageLabels(new JSONArray("[{text:'Only'}]"))==null);
  check(Observation.pageLabels(intermediate.put(new JSONObject().put("password",true)))==null);
  check(Observation.pageLabels(new JSONArray("[{text:'One'},{text:'Two'},{visual:true}]"))==null);
  JSONObject pages=new JSONObject("{type:'read_screens',reason:'Read',screens:['display','sound','date_time']}");
  check(Protocol.validateAction(pages,900,1600)==pages);
  for(String list:new String[]{"[]","['display']","['sound','sound']","['sound','unknown']","['display',null]","['display','sound','wifi','bluetooth','storage','date_time','apps']"})
   reject(()->Protocol.validateAction(pages.put("screens",new JSONArray(list)),900,1600));
  JSONObject loop=new JSONObject("{type:'screen_loop',reason:'Read',code:'pass',input:null,steps:5}");
  check(Protocol.validateAction(loop,900,1600)==loop);
  check(Protocol.validateAction(loop.put("steps",Protocol.MAX_LOOP),900,1600)==loop);
  String longLoop=new JSONObject().put("action",loop).toString();
  reject(()->PlannerAction.decode(longLoop,new JSONObject("{width:100,height:100,goal:'Open 1800 reports'}")));
  check(PlannerAction.decode(longLoop,new JSONObject("{width:100,height:100,goal:'Open 180 reports'}")).getInt("steps")==180);
  for(Object bad:new Object[]{0,1,Protocol.MAX_LOOP+1,2.5,"4"})reject(()->Protocol.validateAction(loop.put("steps",bad),900,1600));
  JSONObject form=new JSONObject("{type:'form',reason:'Fill',fields:[{target:'Name',text:'Ada'},{target:'City',text:'Tokyo'}],tap:'Verify'}");
  JSONObject envelopeForm=new JSONObject().put("action",form);
  JSONObject expanded=PlannerAction.decode(envelopeForm.toString(),observation);
  check(expanded.getString("type").equals("macro"));
  JSONArray steps=expanded.getJSONArray("actions");
  check(steps.length()==3&&steps.getJSONObject(2).getString("type").equals("tap_target"));
  for(int i=0;i<3;i++)check(steps.getJSONObject(i).getString("expect_package").equals("app.test")&&MacroPlan.delay(steps.getJSONObject(i))==0);
  form.put("finish_when","PASS");
  observation.put("goal","Finish when PASS is visible");
  check(PlannerAction.decode(envelopeForm.toString(),observation).has("finish_when")==false); // password node
  JSONArray original=observation.getJSONArray("nodes");
  observation.put("nodes",new JSONArray().put(node));
  check("PASS".equals(PlannerAction.decode(envelopeForm.toString(),observation).getString("finish_when")));
  observation.put("goal","Do not finish when PASS is visible.");
  check(!PlannerAction.decode(envelopeForm.toString(),observation).has("finish_when"));
  observation.put("goal","入力する。PASSが表示されたら完了。");
  check(PlannerAction.decode(envelopeForm.toString(),observation).has("finish_when"));
  JSONObject label=new JSONObject().put("text","PASS");
  JSONObject after=new JSONObject().put("package","app.test").put("nodes",new JSONArray().put(label));
  check(PlannerAction.verified("app.test","PASS",after));
  check(!PlannerAction.verified("other","PASS",after));
  label.put("editable",true);check(!PlannerAction.verified("app.test","PASS",after));
  label.put("editable",false);after.getJSONArray("nodes").put(label);
  check(!PlannerAction.verified("app.test","PASS",after));
  observation.getJSONArray("nodes").put(label);
  check(!PlannerAction.decode(envelopeForm.toString(),observation).has("finish_when"));
  observation.put("nodes",original);
  form.put("tap",JSONObject.NULL);
  check(PlannerAction.decode(envelopeForm.toString(),observation).getJSONArray("actions").length()==2);
  form.getJSONArray("fields").getJSONObject(1).put("target","");
  reject(()->PlannerAction.decode(envelopeForm.toString(),observation));
  JSONObject batch=new JSONObject().put("type","macro").put("reason","Submit").put("actions",
    new JSONArray().put(new JSONObject().put("type","tap_target").put("target","Verify").put("expect_package","app.test")));
  check(PlannerAction.decode(new JSONObject().put("action",batch).toString(),observation)
    .getJSONArray("actions").getJSONObject(0).getString("reason").isEmpty());
  reject(()->PlannerAction.decode("{action:{type:\"tap\",x:100,y:5,reason:\"Test\"}}",observation));
  reject(()->PlannerAction.decode("{action:{type:\"done\",reason:\"ok\"},extra:1}",observation));
  reject(()->PlannerAction.decode("{action:{type:\"inspect_screen\",reason:\"Test\"}}",observation.put("vision","image")));
  reject(()->PlannerAction.decode(fill,observation.put("package","")));
 }
 public static void main(String[] args)throws Exception{
  plannerTests();
  settleTests();
  JSONObject overlay=new JSONObject().put("type","show_overlay").put("package","dev.androiduse.tests").put("reason","Caption").put("mode","pass_through").put("html","<div>Translate</div>");
  check(Protocol.validateAction(overlay,900,1600)==overlay);
  for(String html:new String[]{"","<script>1</script>","<input>","<MeTa http-equiv=refresh>","<iframe>","<audio autoplay>","<img src='https://example.org'>","x".repeat(24001)})
   reject(()->Protocol.validateAction(new JSONObject(overlay.toString()).put("html",html),900,1600));
  for(String target:new String[]{"dev.androiduse","com.android.systemui","com.android.permissioncontroller","com.android.settings","bad target"})
   reject(()->Protocol.validateAction(new JSONObject(overlay.toString()).put("package",target),900,1600));
  JSONObject press=new JSONObject().put("type","tap").put("x",100).put("y",230).put("reason","Press");
  overlay.put("actions",new JSONArray().put(press));
  reject(()->Protocol.validateAction(overlay,900,1600));
  overlay.put("mode","interactive").put("html","<a style='display:flex;justify-content:center' href='anautomat:1'>Test</a><video controls src='/media'></video>");
  OverlayPlan page=new OverlayPlan(overlay,900,1600);
  check(page.media&&page.interactive&&page.binding("anautomat:1").getInt("x")==100);
  for(String ref:new String[]{"anautomat:0","anautomat:2","anautomat:1?x=4","anautomat:1#x","https://overlay.invalid/","anautomat:9999999999"})check(page.binding(ref)==null);
  press.put("x",900);
  reject(()->Protocol.validateAction(overlay,900,1600));
  press.put("x",30).put("type","home");
  reject(()->Protocol.validateAction(overlay,900,1600));
  updatePolicyTests();
  JSONArray catalog=ModelCatalog.parse(new JSONObject().put("data",new JSONArray()
    .put(new JSONObject().put("id","gpt-4.1-mini")).put(new JSONObject().put("id","gpt-4o-audio-preview"))
    .put(new JSONObject().put("id","gpt-4.1-mini")).put(new JSONObject().put("id","o3"))
    .put(new JSONObject().put("id","text-embedding-3-large"))),true);
  check(catalog.length()==2&&ModelCatalog.contains(catalog,"gpt-4.1-mini")&&ModelCatalog.contains(catalog,"o3"));
  check(!ModelCatalog.candidate("gpt-4-"+"audio".repeat(25000))&&!ModelCatalog.candidate("gpt-5-pro-2026-01-01"));
  check(ModelCatalog.entry("gpt-4.1","sk-private").getString("display_name").equals("gpt-4.1"));
  JSONArray plan=ModelCatalog.parse(new JSONObject().put("models",new JSONArray()
    .put(new JSONObject().put("slug","a").put("visibility","list").put("display_name","Model A"))
    .put(new JSONObject().put("slug","b").put("visibility","hidden"))),false);
  check(plan.length()==1&&plan.getJSONObject(0).getString("display_name").equals("Model A"));
  check(!ModelCatalog.validKey("token_header\nsecond")&&!ModelCatalog.validKey("token with spaces"));
  reject(()->ModelCatalog.checkId("a/b"));
  reject(()->ModelCatalog.checkId("sk-private"));
  check(Observation.needsImage(new JSONArray(),false));
  JSONArray nodes=new JSONArray().put(new JSONObject().put("text","A")).put(new JSONObject().put("description","B")).put(new JSONObject().put("hint","C"));
  check(!Observation.needsImage(nodes,false)&&Observation.needsImage(nodes,true));
  check(Observation.needsImage(nodes.put(new JSONObject().put("visual",true)),false));
  JSONObject observation=new JSONObject().put("nodes",nodes);
  check(Observation.content(observation).length()==1);
  JSONArray content=Observation.content(observation.put("image","pixels"));
  check(content.length()==2&&!content.getJSONObject(0).getString("text").contains("pixels")&&content.getJSONObject(1).getString("image_url").endsWith(",pixels"));
  check(content.getJSONObject(1).getString("image_url").startsWith("data:image/png;"));
  JSONArray jpeg=Observation.content(observation.put("jpeg",true));
  check(!jpeg.getJSONObject(0).getString("text").contains("jpeg")&&jpeg.getJSONObject(1).getString("image_url").equals("data:image/jpeg;base64,pixels"));
  observation.remove("jpeg");
  JSONObject small=new JSONObject("{package:app.test,width:900,height:1600,preview_width:576,preview_height:1024,vision:'image',image:'pixels',nodes:[{bounds:'[0,0][900,1600]'}]}");
  JSONObject projected=new JSONObject(Observation.content(small).getJSONObject(0).getString("text"));
  check(projected.getInt("width")==576&&projected.getJSONArray("nodes").getJSONObject(0).getString("bounds").equals("[0,0][576,1024]"));
  check(small.getJSONArray("nodes").getJSONObject(0).getString("bounds").equals("[0,0][900,1600]"));
  JSONObject point=PlannerAction.decode(new JSONObject("{action:{type:'tap',reason:'Tap',x:288,y:512}}").toString(),small);
  check(point.getString("expect_package").equals("app.test"));
  check(point.getInt("x")==450&&point.getInt("y")==800);
  JSONObject swipe=PlannerAction.decode(new JSONObject("{action:{type:'macro',reason:'Scroll',actions:[{type:'swipe',x:0,y:0,x2:575,y2:1023,expect_package:'app.test'}]}}").toString(),small).getJSONArray("actions").getJSONObject(0);
  check(swipe.getInt("x2")==899&&swipe.getInt("y2")==1599);
  reject(()->PlannerAction.decode(new JSONObject("{action:{type:'tap',reason:'Tap',x:576,y:512}}").toString(),small));
  check("inspect_screen".equals(PlannerAction.decode(new JSONObject("{action:{type:'inspect_screen',reason:'Details'}}").toString(),small).getString("type")));
  reject(()->PlannerAction.decode(new JSONObject("{action:{type:'run_code',reason:'Tap',code:'pass'}}").toString(),small));
  JSONObject ask=new JSONObject().put("type","ask_user").put("reason","Preference").put("text","Which day?");
  check(Protocol.validateAction(ask,100,100).getString("text").equals("Which day?"));
  for(Object invalid:new Object[]{JSONObject.NULL," ","x".repeat(501),23})reject(()->Protocol.validateAction(ask.put("text",invalid),100,100));
  reject(()->new MacroPlan(new JSONArray().put(ask),100,100));
  check(Protocol.validateAction(new JSONObject().put("type","inspect_screen").put("reason","Canvas"),100,100).getString("type").equals("inspect_screen"));
  check(Protocol.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk").equals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"));
  check(Protocol.callback("/auth/callback?state=valid&code=code&client_id=oaiapp_test","valid",null).get("client_id").equals("oaiapp_test"));
  check(Protocol.callback("/auth/callback?state=valid&code=code","valid","oaiapp_test").get("client_id").equals("oaiapp_test"));
  reject(()->Protocol.callback("/auth/callback?state=wrong&code=code&client_id=oaiapp_test","valid",null));
  reject(()->Protocol.callback("/auth/callback?state=valid&state=valid&code=c&client_id=oaiapp_test","valid",null));
  reject(()->Protocol.callback("/auth/callback?state=valid&code=c","valid",null));
  reject(()->Protocol.callback("/auth/callback?state=valid&code=c&client_id=other","valid","oaiapp_test"));
  reject(()->Protocol.callback("/callback?state=valid&code=c&client_id=oaiapp_test","valid",null));
  reject(()->Protocol.callback("/auth/callback?state=valid&error=access_denied","valid",null));
  check(!Protocol.hasPlanScope(new JSONObject().put("scope","openid email")));
  check(Protocol.hasPlanScope(new JSONObject().put("scope",Protocol.SCOPES)));
  KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);KeyPair pair=gen.generateKeyPair();RSAPublicKey key=(RSAPublicKey)pair.getPublic();
  JSONObject jwks=new JSONObject().put("keys",new JSONArray().put(new JSONObject().put("kty","RSA").put("kid","test").put("n",Protocol.b64(key.getModulus().toByteArray())).put("e",Protocol.b64(key.getPublicExponent().toByteArray()))));
  JSONObject claims=new JSONObject().put("iss",Protocol.ISSUER).put("sub","user").put("aud","oaiapp_test").put("nonce","nonce").put("exp",2000);
  check(Protocol.verifyIdToken(jwt(claims,pair),jwks,"oaiapp_test","nonce",1000).getString("sub").equals("user"));
  reject(()->Protocol.verifyIdToken(jwt(claims,pair),jwks,"other","nonce",1000));
  reject(()->Protocol.verifyIdToken(jwt(claims,pair),jwks,"oaiapp_test","bad-nonce",1000));
  reject(()->Protocol.verifyIdToken(jwt(claims,pair),jwks,"oaiapp_test","nonce",2000));
  JSONObject wrongIssuer=new JSONObject(claims.toString()).put("iss","https://attacker.test");reject(()->Protocol.verifyIdToken(jwt(wrongIssuer,pair),jwks,"oaiapp_test","nonce",1000));
  KeyPair attacker=gen.generateKeyPair();reject(()->Protocol.verifyIdToken(jwt(claims,attacker),jwks,"oaiapp_test","nonce",1000));
  reject(()->Protocol.verifyIdToken(Protocol.b64("{\"alg\":\"none\"}".getBytes())+"."+Protocol.b64(claims.toString().getBytes())+".",jwks,"oaiapp_test","nonce",1000));
  String delta="data: {\"type\":\"response.output_text.delta\",\"delta\":\"hello\"}\n\n";
  check(Protocol.readResponse(new StringReader(delta+"data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n")).equals("hello"));
  reject(()->Protocol.readResponse(new StringReader(delta)));reject(()->Protocol.readResponse(new StringReader(delta+"data: {\"type\":\"response.failed\"}\n\n")));
  reject(()->Protocol.readResponse(new StringReader(delta+"data: {\"type\":\"response.completed\",\"response\":{\"status\":\"incomplete\"}}\n\n")));
  check(Protocol.validateAction(new JSONObject("{\"type\":\"tap\",\"reason\":\"ok\",\"x\":1,\"y\":1}"),100,100).getString("type").equals("tap"));
  reject(()->Protocol.validateAction(new JSONObject("{\"type\":\"tap\",\"reason\":\"\",\"x\":100,\"y\":1}"),100,100));
  reject(()->Protocol.validateAction(new JSONObject("{\"type\":\"tap\",\"reason\":\"\",\"x\":\"1\",\"y\":1}"),100,100));
  reject(()->Protocol.validateAction(new JSONObject("{\"type\":\"shell\",\"reason\":\"\"}"),100,100));
  check(Protocol.validateAction(new JSONObject().put("type","input_text").put("reason","terminal").put("text","echo test\n"),100,100).getString("text").endsWith("\n"));
  check(Protocol.validateAction(new JSONObject().put("type","press_enter").put("reason","submit"),100,100).getString("type").equals("press_enter"));
  reject(()->Protocol.validateAction(new JSONObject().put("type","input_text").put("reason","bad").put("text",JSONObject.NULL),100,100));
  reject(()->Protocol.validateAction(new JSONObject().put("type","input_text").put("reason","too long").put("text","x".repeat(10001)),100,100));
  String returnPage=AuthReturnPage.html(true,"<script>alert('x')</script>","Open & return");
  check(returnPage.contains(AuthReturnPage.INTENT)&&returnPage.contains("http-equiv=refresh"));
  check(!returnPage.contains("<script>")&&returnPage.contains("&lt;script&gt;")&&returnPage.contains("Open &amp; return"));
  check(!AuthReturnPage.html(false,"Failed","Return").contains("intent://"));
  check(!AuthReturnPage.INTENT.contains("token")&&!AuthReturnPage.INTENT.contains("code="));
  check(GoalControlState.mode(false,false,false)==GoalControlState.Mode.IDLE);check(GoalControlState.mode(true,false,false)==GoalControlState.Mode.RUNNING);check(GoalControlState.mode(false,true,false)==GoalControlState.Mode.PAUSED);check(GoalControlState.mode(false,false,true)==GoalControlState.Mode.LIMIT);check(GoalControlState.mode(true,true,true)==GoalControlState.Mode.RUNNING);
  TickerState ticker=new TickerState();ticker.update("First",0,true);check(ticker.visible(0));ticker.dismiss();check(!ticker.visible(1));ticker.update("First appended",2,true);check(!ticker.visible(2));ticker.update("Second",3,true);check(ticker.visible(3));ticker.update("First",4,true);check(!ticker.visible(4));ticker.update("Hidden in app",5,false);ticker.update("Hidden in app",6,true);check(!ticker.visible(6));ticker.update("Fresh",7,true);check(!ticker.visible(8007));ticker.update("Fresh appended",9000,true);check(!ticker.visible(9000));
  TickerState gestureTicker=new TickerState();gestureTicker.update("Old message",0,true);gestureTicker.update("New message",1,true);gestureTicker.dismiss("Old message");check(gestureTicker.visible(1));gestureTicker.update("New message appended",2,true);gestureTicker.dismiss("New message");check(!gestureTicker.visible(2));
  check(Protocol.responseFailure(new JSONObject("{type:'error',code:'usage_limit_reached'}")).getMessage().contains("usage_limit_reached"));
  check(!Protocol.responseFailure(new JSONObject("{type:'error',code:'private_content'}")).getMessage().contains("private_content"));
  check(!Protocol.responseFailure(new JSONObject("{type:'error',error:{type:'invalid_request_error'}}")).retryable);
  check(!Protocol.responseFailure(new JSONObject("{type:'response.failed',response:{error:{message:'You hit the usage limit'}}}")).retryable);
  check(Protocol.responseFailure(new JSONObject("{type:'error',message:'Rate limit reached'}")).retryable);
  Protocol.ResponseFailure cap=Protocol.responseFailure(new JSONObject("{type:'response.failed',response:{error:{type:'invalid_request_error',message:'Subscription limit reached. Private text. Wait for reset.'}}}"));
  check(!cap.retryable&&cap.getMessage().endsWith("(usage_limit_reached)")&&!cap.getMessage().contains("Private"));
  InferenceRetry retry=new InferenceRetry();Exception transientFailure=new Protocol.ResponseFailure("ChatGPT response failed",true);
  long firstDelay=retry.nextDelay(transientFailure),secondDelay=retry.nextDelay(transientFailure);check(firstDelay>=2000&&firstDelay<=2500);check(secondDelay>=4000&&secondDelay<=4500);check(retry.nextDelay(transientFailure)==-1);retry.reset();check(retry.attempts()==0&&retry.nextDelay(transientFailure)>=2000);
  check(!InferenceRetry.retryable(new OpenAiHttp.Failure(401)));check(!InferenceRetry.retryable(new OpenAiHttp.Failure(403)));check(!InferenceRetry.retryable(new OpenAiHttp.Failure(400)));check(!InferenceRetry.retryable(new OpenAiHttp.Failure(429,"insufficient_quota",0)));check(InferenceRetry.retryable(new OpenAiHttp.Failure(503)));check(InferenceRetry.retryable(new java.net.SocketTimeoutException()));check(!InferenceRetry.retryable(new javax.net.ssl.SSLException("certificate")));check(!InferenceRetry.retryable(new IOException("Invalid response")));
  check(new InferenceRetry().nextDelay(new OpenAiHttp.Failure(429,"rate_limit_exceeded",12000))==12000);check(new InferenceRetry().nextDelay(new OpenAiHttp.Failure(429,"rate_limit_exceeded",86400001))==-1);
  check(InferenceRetry.retryAfter("12",0)==12000);check(InferenceRetry.retryAfter("Wed, 01 Jan 2025 00:00:10 GMT",1735689600000L)==10000);check(InferenceRetry.retryAfter("bad",0)==0);
  try{Protocol.readResponse(new StringReader("data: {\"type\":\"response.failed\",\"response\":{\"error\":{\"code\":\"server_error\"}}}\n\n"));throw new AssertionError("Failed response accepted");}catch(Protocol.ResponseFailure e){check(e.retryable);}
  try{Protocol.readResponse(new StringReader("data: {\"type\":\"error\",\"code\":\"insufficient_quota\"}\n\n"));throw new AssertionError("Quota error accepted");}catch(Protocol.ResponseFailure e){check(!e.retryable);}
  try{Protocol.readResponse(new StringReader("data: {\"type\":\"response.incomplete\"}\n\n"));throw new AssertionError("Incomplete response accepted");}catch(Protocol.ResponseFailure e){check(!e.retryable);}
  try{Protocol.readResponse(new StringReader(delta));throw new AssertionError("Partial action accepted");}catch(Protocol.ResponseFailure e){check(e.retryable);}
  UsageMeter meter=new UsageMeter();String completed="data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\",\"usage\":{\"input_tokens\":100,\"output_tokens\":20,\"total_tokens\":120}}}\n\n";
  Protocol.readResponse(new StringReader(delta+completed),meter::usage);Protocol.readResponse(new StringReader(delta+completed),meter::usage);check(meter.summary().contains("240 tokens"));
  UsageMeter failedMeter=new UsageMeter();try{Protocol.readResponse(new StringReader("data: {\"type\":\"response.failed\",\"response\":{\"usage\":{\"total_tokens\":13}}}\n\n"),failedMeter::usage);}catch(Protocol.ResponseFailure expected){}check(failedMeter.summary().contains("13 tokens"));
  meter.headers("1234");check(meter.summary().contains("Rate-limit tokens remaining: 1234"));meter.headers(null);check(meter.summary().equals("Goal usage: 240 tokens"));
  meter.headers("not-a-number");check(meter.summary().equals("Goal usage: 240 tokens"));
  reject(()->Protocol.readResponse(new StringReader(delta),meter::usage));check(meter.summary().contains("240 tokens"));
  java.util.List<String> progress=new java.util.ArrayList<>();String publicSummary="data: {\"type\":\"response.reasoning_summary_text.delta\",\"delta\":\"Checking screen\"}\n\ndata: {\"type\":\"response.reasoning_summary_text.done\",\"text\":\"Screen checked\"}\n\n";
  String hidden="data: {\"type\":\"response.reasoning_text.delta\",\"delta\":\"PRIVATE_REASONING\"}\n\n";
  check(Protocol.readResponse(new StringReader(publicSummary+hidden+delta+completed),u->{},(kind,value)->progress.add(kind+":"+value)).equals("hello"));
  check(progress.contains("summary:Checking screen"));check(progress.contains("summary_done:Screen checked"));check(progress.stream().noneMatch(v->v.contains("PRIVATE_REASONING")));check(progress.stream().noneMatch(v->v.contains("hello")));
  StepBudget budget=new StepBudget();for(int i=0;i<10000;i++)budget.consume();check(!budget.exhausted(0)&&budget.exhausted(100));budget.renew();for(int i=0;i<99;i++)budget.consume();check(!budget.exhausted(100));budget.consume();check(budget.exhausted(100));check(!budget.exhausted(101));budget.renew();check(!budget.exhausted(1));budget.consume();check(budget.exhausted(1));
  check(LogFormat.compact("  one\n\n\n two  ").equals("one\n two"));check(LogFormat.filename("Open Settings! Detailed steps",new java.util.Date(0)).equals("1970-01-01_09-00-00-000_Open Settings.txt"));check(!LogFormat.filename("a/b:c*?",new java.util.Date()).contains("/"));check(LogFormat.filename("",new java.util.Date()).endsWith("_Goal.txt"));
  check(LogFormat.compact("A"+"\t".repeat(100000)+"\n\nB").equals("A\nB"));
  System.out.println("PASS: "+passed+" OAuth / JWT / SSE / action / usage / progress checks");
 }
}
