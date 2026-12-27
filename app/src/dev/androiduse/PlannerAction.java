package dev.androiduse;

import java.io.IOException;
import org.json.*;

/** Keep the wire envelope small. The rest of the app uses validated, flat actions. */
final class PlannerAction {
 static final class Rejected extends IOException {
  final String tool;
  Rejected(String type,Exception cause){
   super(cause instanceof IOException?cause.getMessage():"Invalid action fields",cause);
   tool=type.matches("[a-z_]{1,32}")?type:"action";
  }
 }
 static JSONObject decode(String result,JSONObject observation)throws Exception{
  JSONObject envelope=AutomationJson.object(result,50000);
  JSONObject action=envelope.getJSONObject("action");
  try{
   if(observation.optBoolean("decision_required")&&!java.util.Arrays.asList("decision_loop","ask_user","blocked").contains(action.getString("type")))
    throw new IOException("Decision mapping required");
   boolean check=observation.optBoolean("check_result");
   boolean review=observation.optBoolean("review_clip");
   if(envelope.length()!=1+(check?1:0)+(review?1:0))throw new IOException("Unexpected response fields");
   boolean failed=false;
   if(check){
    String outcome=envelope.getString("outcome");
    if(!outcome.equals("progress")&&!outcome.equals("failed")&&!outcome.equals("uncertain"))throw new IOException("Invalid action outcome");
    failed=!outcome.equals("progress");
   }
   // A secure-input or safety stop takes precedence over gathering more images.
   if(failed&&!review&&observation.optBoolean("can_record")&&!observation.has("clip")
      &&!"blocked".equals(action.optString("type"))){
    // Discard the proposed action. It was chosen without seeing the failure clip.
    return new JSONObject().put("type","review_failure").put("outcome",envelope.getString("outcome"));
   }
   JSONObject report=null;
   if(review){
    report=envelope.getJSONObject("review");
    if(report.length()!=2)throw new IOException("Missing clip review");
    for(String key:new String[]{"observed","adjustment"}){
     if(!(report.get(key) instanceof String)||report.getString(key).trim().isEmpty()||report.getString(key).length()>500)
      throw new IOException("Expected a brief clip review");
    }
   }
   Object seconds=action.remove("record_seconds");
   if(seconds!=null&&(!observation.optBoolean("can_record")||observation.has("region_x")
       ||!recordsGesture(action.getString("type"))||!(seconds instanceof Integer)||(int)seconds<0||(int)seconds>60))
    throw new IOException("Invalid gesture recording");
   JSONObject decoded=validate(action,observation);
   if(seconds!=null&&(int)seconds>0)decoded.put("record_seconds",seconds);
   if(report!=null){
    decoded.put("_clip_review",report);
    if((!check||failed)&&observation.optBoolean("can_record")&&recordsGesture(decoded.getString("type")))
     decoded.put("record_seconds",Math.max(2,decoded.optInt("record_seconds")));
   }
   return decoded;
  }
  catch(IOException|JSONException e){throw new Rejected(action.optString("type"),e);}
 }

 static boolean recordsGesture(String type){
  return type.equals("multi_touch")||type.equals("tap")||type.equals("long_press")||type.equals("swipe");
 }

 private static JSONObject validate(JSONObject action,JSONObject observation)throws Exception{
  String kind=action.getString("type");
  if(kind.equals("record_screen")){
   if(!observation.optBoolean("can_record")||observation.has("region_x")||action.length()!=3
      ||!(action.get("reason") instanceof String)||!(action.get("seconds") instanceof Integer)
      ||action.getInt("seconds")<1||action.getInt("seconds")>60)throw new IOException("Recording unavailable or invalid duration");
   return action;
  }
  if(kind.equals("multi_touch")){
   if(action.length()!=3||!(action.get("reason") instanceof String))throw new IOException("Invalid multi-touch action");
   GameButtons.read(action,observation);
   return action;
  }
  if(kind.equals("decision_loop")){
   new DecisionPlan(action,observation);
   return action;
  }
  if(kind.equals("play_game")){
   if(!observation.optBoolean("game_preview")||observation.has("region_x")||action.length()!=(action.has("buttons")?8:7)
      ||!(action.get("reason") instanceof String)||!(action.get("seconds") instanceof Integer)
      ||action.getInt("seconds")<1||action.getInt("seconds")>90
      ||!(action.get("code") instanceof String)||action.getString("code").trim().isEmpty()
      ||action.getString("code").length()>8192||!(action.get("advice") instanceof Boolean)
      ||!java.util.Arrays.asList("flight","orbit").contains(action.getString("mode"))
      ||!(action.get("colors") instanceof JSONArray)||action.getJSONArray("colors").length()!=2)
     throw new IOException("Invalid game controller");
   for(int i=0;i<2;i++)if(!action.getJSONArray("colors").getString(i).matches("#[0-9A-Fa-f]{6}"))throw new IOException("Use #RRGGBB");
   if(!action.isNull("buttons"))GameButtons.read(action,observation);
   return action;
  }
  if(kind.equals("inspect_region")||kind.equals("tap_icon"))return VisionBox.validate(action,observation);
  if(observation.has("region_x")&&!java.util.Arrays.asList("tap","swipe","long_press","wait","inspect_screen","done","blocked","ask_user").contains(kind))
   throw new IOException("Request the full screen before using this tool");
  Object finish=action.remove("finish_when");
  if("screen_loop".equals(action.optString("type"))&&action.optInt("steps")>16){
   String count=String.valueOf(action.optInt("steps"));
   if(!java.util.regex.Pattern.compile("(?<![0-9])"+count+"(?![0-9])").matcher(observation.optString("goal")).find())
    throw new IOException("More than 16 taps require an explicit count in the goal");
  }
  if("form".equals(action.optString("type")))action=form(action,observation);
  if("react".equals(action.optString("type"))){
   String pkg=observation.optString("package","");
   if(action.length()!=3||pkg.isEmpty()||pkg.equals("null"))throw new IOException("Invalid reaction context");
   JSONObject wait=new JSONObject().put("type","wait").put("expect_package",pkg).put("delay_ms",0).put("cases",action.getJSONArray("cases"));
   action=new JSONObject().put("type","macro").put("reason",action.get("reason")).put("actions",new JSONArray().put(wait));
  }
  boolean launching="launch_path".equals(action.optString("type"));
  if("macro".equals(action.optString("type"))){
   JSONArray raw=action.getJSONArray("actions");
   for(int i=0;i<raw.length();i++)if(raw.getJSONObject(i).has("await_app"))throw new IOException("Use launch_path");
  }
  if(launching||"navigate".equals(action.optString("type"))){
   String source=observation.optString("package","");
   String pkg=launching?action.getString("package"):source;
   JSONArray path=action.getJSONArray("path"),steps=new JSONArray();
   java.util.Set<String> seen=new java.util.HashSet<>();
   if(action.length()!=(launching?4:3)||pkg.isEmpty()||pkg.equals("null")||path.length()<(launching?1:2)||path.length()>6)throw new IOException("Invalid navigation path");
   if(launching){
    if(observation.has("follow_ups"))throw new IOException("Launch separately after a goal update");
    JSONArray history=observation.optJSONArray("history");
    for(int j=0;history!=null&&j<history.length();j++)
     if("user_instruction".equals(history.getJSONObject(j).optString("type")))throw new IOException("Launch separately after a goal update");
    JSONArray apps=observation.optJSONArray("apps");
    boolean listed=false;
    for(int j=0;apps!=null&&j<apps.length();j++)if(pkg.equals(apps.getJSONObject(j).optString("package")))listed=true;
    if(!listed||source.isEmpty()||source.equals("null")||source.equals(pkg))throw new IOException("Expected a different listed app");
    steps.put(new JSONObject().put("type","launch").put("package",pkg).put("expect_package",source).put("delay_ms",0));
   }
   for(int i=0;i<path.length();i++){
    if(!(path.get(i) instanceof String)||!seen.add(path.getString(i)))throw new IOException("Expected distinct navigation targets");
    JSONObject tap=new JSONObject().put("type","tap_target").put("target",path.get(i)).put("expect_package",pkg).put("delay_ms",0);
    if(launching){
     String label=path.getString(i);
     if(label.trim().isEmpty()||label.startsWith("id:")||!observation.optString("goal").contains(label))
      throw new IOException("Launch navigation requires exact labels from the goal");
     if(i==0)tap.put("await_app",true);
    }
    if(i>0)tap.put("await_new",true);
    steps.put(tap);
   }
   action=new JSONObject().put("type","macro").put("reason",action.get("reason")).put("actions",steps);
  }
  if(observation.has("preview_width")){
   int pw=observation.getInt("preview_width"),ph=observation.getInt("preview_height");
   int width=observation.getInt("width"),height=observation.getInt("height");
   String tool=action.getString("type");
   if(tool.equals("show_overlay")||tool.equals("run_code")||tool.equals("screen_loop"))
    throw new IOException("Request inspect_screen for native coordinates first");
   Protocol.validateAction(action,pw,ph);
   if(tool.equals("macro")){
    JSONArray ops=action.getJSONArray("actions");
    for(int i=0;i<ops.length();i++)mapGesture(ops.getJSONObject(i),pw,ph,width,height,observation);
   }else{
    mapGesture(action,pw,ph,width,height,observation);
    String pkg=observation.optString("package","");
    if(MacroPlan.gestureDuration(action)>0&&!pkg.isEmpty()&&!pkg.equals("null"))action.put("expect_package",pkg);
   }
  }
  Protocol.validateAction(action,observation.getInt("width"),observation.getInt("height"));
  String type=action.getString("type");
  if(type.equals("inspect_screen")&&!observation.has("preview_width")&&!"nodes".equals(observation.optString("vision")))throw new IOException("Image already requested");
  if(type.equals("fill")||type.equals("tap_target")){
   String pkg=observation.optString("package","");
   if(pkg.isEmpty()||pkg.equals("null"))throw new IOException("Missing target app");
   action.put("expect_package",pkg);
  }
  if(finish instanceof String&&(type.equals("macro")||type.equals("tap_target")||type.equals("tap"))){
   String marker=(String)finish;
   if(eligible(marker,observation,action)){
    action.put("finish_when",marker);
    if(type.equals("tap"))action.put("expect_package",observation.getString("package"));
   }
  }
  return action;
 }

 private static void mapGesture(JSONObject op,int pw,int ph,int width,int height,JSONObject screen)throws Exception{
  String type=op.getString("type");
  if(!type.equals("tap")&&!type.equals("long_press")&&!type.equals("swipe"))return;
  for(String suffix:type.equals("swipe")?new String[]{"","2"}:new String[]{""}){
   if(screen.has("region_x")){
    op.put("x"+suffix,screen.getInt("region_x")+op.getDouble("x"+suffix));
    op.put("y"+suffix,screen.getInt("region_y")+op.getDouble("y"+suffix));
    continue;
   }
   op.put("x"+suffix,Math.min(width-1,(int)Math.floor((op.getDouble("x"+suffix)+0.5)*width/pw)));
   op.put("y"+suffix,Math.min(height-1,(int)Math.floor((op.getDouble("y"+suffix)+0.5)*height/ph)));
  }
 }

 // Only a new, exact, user-named result can replace a final model turn.
 // Require a user-specified completion clause, not merely a word in the goal.
 private static boolean explicitResult(String goal,String marker){
  if(marker.indexOf('\n')>=0||marker.indexOf('\r')>=0)return false;
  String quoted=java.util.regex.Pattern.quote(marker);
  String condition="(?i:finish|stop|complete) (?i:when) "+quoted+" (?i:is visible|appears|is displayed)"
      +"|"+quoted+"(?:が表示されたら|が出たら|が見えたら)(?:完了|終了)";
  return java.util.regex.Pattern.compile("(?:^|[.!?。！？\\n])\\s*(?:"+condition+")(?:[.!。！]|$)").matcher(goal).find();
 }
 private static boolean eligible(String marker,JSONObject before,JSONObject action){
  String pkg=before.optString("package","");
  if(before.has("follow_ups"))return false;
  if(marker.length()<2||marker.length()>160||!marker.equals(marker.trim())||pkg.isEmpty()||pkg.equals("null")
     ||!explicitResult(before.optString("goal"),marker)||!before.optString("vision").equals("nodes")
     ||matches(before.optJSONArray("nodes"),marker)!=0)return false;
  JSONArray history=before.optJSONArray("history");
  for(int i=0;history!=null&&i<history.length();i++){
   JSONObject event=history.optJSONObject(i);
   if(event!=null&&"user_instruction".equals(event.optString("type")))return false;
  }
  JSONArray steps=action.optJSONArray("actions");
  if(steps==null)return true;
  for(int i=0;i<steps.length();i++){
   JSONObject op=steps.optJSONObject(i);
   if(!pkg.equals(op.optString("expect_package")))return false;
   String type=op.optString("type");
   if(i==steps.length()-1)return type.equals("tap_target")||type.equals("tap");
   if(!type.equals("fill")||op.optString("text").contains(marker))return false;
  }
  return false;
 }
 private static int matches(JSONArray nodes,String marker){
  if(nodes==null||nodes.length()==0||nodes.length()>=350)return -1;
  int count=0;
  for(int i=0;i<nodes.length();i++){
   JSONObject n=nodes.optJSONObject(i);
   if(n==null||n.optBoolean("password")||n.optBoolean("visual"))return -1;
   if(marker.equals(n.optString("text"))){
    if(n.optBoolean("editable")||n.optBoolean("clickable"))return -1;
    count++;
   }
  }
  return count;
 }
 static boolean verified(String pkg,String marker,JSONObject after){
  return marker!=null&&pkg!=null&&!pkg.isEmpty()&&pkg.equals(after.optString("package"))
      &&matches(after.optJSONArray("nodes"),marker)==1;
 }

 // Expand a compact same-screen form into the normal guarded execution path.
 private static JSONObject form(JSONObject request,JSONObject observation)throws Exception{
  String pkg=observation.optString("package","");
  JSONArray fields=request.getJSONArray("fields"),steps=new JSONArray();
  if(fields.length()==0||fields.length()>MacroPlan.MAX_ACTIONS||!request.has("tap"))throw new IOException("Invalid form");
  for(int i=0;i<fields.length();i++){
   JSONObject field=fields.getJSONObject(i);
   if(field.length()!=2)throw new IOException("Unexpected field");
   steps.put(new JSONObject().put("type","fill").put("target",field.get("target"))
       .put("text",field.get("text")).put("expect_package",pkg).put("delay_ms",0));
  }
  if(!request.isNull("tap"))steps.put(new JSONObject().put("type","tap_target")
      .put("target",request.get("tap")).put("expect_package",pkg).put("delay_ms",0));
  if(pkg.isEmpty()||pkg.equals("null")||request.length()!=4)throw new IOException("Invalid form context");
  return new JSONObject().put("type","macro").put("reason",request.get("reason")).put("actions",steps);
 }

 static JSONObject schema(boolean code,boolean inspect)throws JSONException{
  return schema(code,inspect,false,false);
 }
 static JSONObject schema(boolean code,boolean inspect,boolean game,boolean crop)throws JSONException{
  return schema(code,inspect,game,crop,false);
 }
 static JSONObject schema(boolean code,boolean inspect,boolean game,boolean crop,boolean realtime)throws JSONException{
  return schema(code,inspect,game,crop,realtime,false);
 }
 static JSONObject schema(boolean code,boolean inspect,boolean game,boolean crop,boolean realtime,boolean record)throws JSONException{
  return schema(code,inspect,game,crop,realtime,record,false,false);
 }
 static JSONObject schema(boolean code,boolean inspect,boolean game,boolean crop,boolean realtime,boolean record,
                          boolean check,boolean review)throws JSONException{
  return schema(code,inspect,game,crop,realtime,record,check,review,false);
 }
 static JSONObject schema(boolean code,boolean inspect,boolean game,boolean crop,boolean realtime,boolean record,
                          boolean check,boolean review,boolean decisions)throws JSONException{
  JSONArray variants=primitives(false);
  if(crop){
   variants=new JSONArray().put(coordinates(action("tap","long_press"),false))
       .put(coordinates(action("swipe"),true)).put(action("wait","inspect_screen","done","blocked"))
       .put(action("ask_user").put("text",field("string")));
   return strict(new JSONObject().put("action",choice(variants)));
  }
  if(record)variants.put(action("record_screen").put("seconds",field("integer").put("minimum",1).put("maximum",60)));
  if(decisions)variants.put(decisionFields());
  if(game){
   variants.put(action("multi_touch").put("buttons",buttons(false)));
   if(realtime)variants.put(action("play_game").put("seconds",field("integer").put("minimum",1).put("maximum",90))
      .put("colors",field("array").put("minItems",2).put("maxItems",2).put("items",field("string")))
      .put("mode",field("string").put("enum",new JSONArray().put("flight").put("orbit")))
      .put("code",field("string")).put("advice",field("boolean")).put("buttons",buttons(true)));
   for(String tool:new String[]{"inspect_region","tap_icon"}){
    JSONObject fields=action(tool);
    for(String key:new String[]{"x","y","w","h"})fields.put(key,field("integer"));
    if(tool.equals("tap_icon"))fields.put("count",field("integer").put("minimum",1).put("maximum",6));
    variants.put(fields);
   }
  }
  java.util.List<String> other=new java.util.ArrayList<>();
  other.add("done");other.add("blocked");
  if(inspect)other.add("inspect_screen");
  variants.put(action("list_runs","list_answers").put("offset",field("integer")));
  variants.put(action("read_run").put("run",field("string")).put("offset",field("integer")));
  if(code){
   variants.put(action("read_code").put("run",field("string")).put("step",field("integer")));
   other.add("list_macros");
   variants.put(action("screen_loop").put("code",field("string")).put("input",nullable("string")).put("steps",field("integer").put("minimum",2).put("maximum",Protocol.MAX_LOOP)));
   variants.put(action("run_code").put("code",field("string")).put("input",nullable("string")));
   variants.put(action("read_macro").put("name",field("string")));
   variants.put(action("save_macro").put("name",field("string")).put("code",field("string")));
  }
  variants.put(action(other.toArray(new String[0])));
  variants.put(action("ask_user").put("text",field("string")));
  variants.put(action("read_screens").put("screens",field("array").put("minItems",2).put("maxItems",6)
      .put("items",field("string").put("enum",new JSONArray(Protocol.SCREENS)))));
  variants.put(action("open_screen").put("screen",field("string").put("enum",new JSONArray(Protocol.SCREENS))));
  variants.put(action("react").put("cases",field("array").put("minItems",1).put("maxItems",8)
      .put("items",strict(new JSONObject().put("when",field("string")).put("target",field("string"))))));
  variants.put(action("launch_path").put("package",field("string")).put("path",field("array").put("items",field("string")).put("minItems",1).put("maxItems",6)));
  variants.put(action("navigate").put("path",field("array").put("items",field("string")).put("minItems",2).put("maxItems",6)));
  variants.put(action("form").put("fields",field("array").put("minItems",1).put("maxItems",MacroPlan.MAX_ACTIONS)
      .put("items",strict(new JSONObject().put("target",field("string")).put("text",field("string")))))
      .put("tap",nullable("string")));
  variants.put(action("macro").put("actions",field("array").put("items",choice(primitives(true)))
      .put("minItems",1).put("maxItems",MacroPlan.MAX_ACTIONS)));
  JSONArray gestures=new JSONArray().put(coordinates(action("tap"),false)).put(coordinates(action("swipe"),true));
  for(int i=0;i<gestures.length();i++)gestures.getJSONObject(i).put("expect_text",nullable("string"));
  variants.put(action("show_overlay").put("package",field("string")).put("html",field("string"))
      .put("mode",field("string").put("enum",new JSONArray(new String[]{"interactive","pass_through"})))
      .put("actions",nullable("array").put("items",choice(gestures)).put("minItems",1).put("maxItems",12)));
  for(int i=0;i<variants.length();i++){
   JSONObject fields=variants.getJSONObject(i);
   String type=fields.getJSONObject("type").getJSONArray("enum").getString(0);
   if(record&&recordsGesture(type))
    fields.put("record_seconds",field("integer").put("minimum",0).put("maximum",60));
   if(type.equals("tap")||type.equals("tap_target")||type.equals("macro")||type.equals("form"))
    fields.put("finish_when",nullable("string"));
  }
  JSONObject response=new JSONObject();
  if(check)response.put("outcome",field("string").put("enum",new JSONArray().put("progress").put("failed").put("uncertain")));
  if(review)response.put("review",strict(new JSONObject().put("observed",field("string")).put("adjustment",field("string"))));
  return strict(response.put("action",choice(variants)));
 }

 private static JSONArray primitives(boolean macro)throws JSONException{
  JSONArray variants=new JSONArray()
      .put(coordinates(action("tap","long_press"),false))
      .put(coordinates(action("swipe"),true))
      .put(action("tap_target").put("target",field("string")))
      .put(action("fill").put("target",field("string")).put("text",field("string")))
      .put(action("text","input_text").put("text",field("string")))
      .put(action("launch").put("package",field("string")))
      .put(action("press_enter","back","home","recents","notifications","quick_settings","wait"));
  if(macro){
   for(int i=0;i<variants.length();i++){
    JSONObject fields=variants.getJSONObject(i);
    fields.remove("reason"); // MacroPlan supplies the default for nested primitives.
    fields.put("expect_package",nullable("string")).put("expect_text",nullable("string")).put("delay_ms",nullable("number"));
   }
  }
  return variants;
 }

 private static JSONObject decisionFields()throws JSONException{
  JSONObject move=strict(new JSONObject().put("name",field("string")).put("buttons",buttons(false).put("minItems",1)));
  return action("decision_loop").put("mission",field("string"))
    .put("moves",field("array").put("minItems",1).put("maxItems",12).put("items",move));
 }
 static JSONObject mappingSchema()throws JSONException{
  JSONArray variants=new JSONArray().put(decisionFields()).put(action("ask_user").put("text",field("string"))).put(action("blocked"));
  return strict(new JSONObject().put("action",choice(variants)));
 }
 private static JSONObject buttons(boolean optional)throws JSONException{
  JSONObject item=new JSONObject().put("x",field("integer")).put("y",field("integer"))
   .put("start_ms",field("integer").put("minimum",0).put("maximum",GameButtons.MAX_MS-32))
   .put("hold_ms",field("integer").put("minimum",32).put("maximum",GameButtons.MAX_MS));
  JSONObject array=optional?nullable("array"):field("array");
  return array.put("minItems",2).put("maxItems",GameButtons.MAX).put("items",strict(item));
 }
 private static JSONObject coordinates(JSONObject fields,boolean swipe)throws JSONException{
  fields.put("x",field("number")).put("y",field("number"));
  if(swipe)fields.put("x2",field("number")).put("y2",field("number"));
  return fields;
 }
 private static JSONObject action(String... types)throws JSONException{
  return new JSONObject().put("type",field("string").put("enum",new JSONArray(types))).put("reason",field("string"));
 }
 private static JSONObject field(String type)throws JSONException{return new JSONObject().put("type",type);}
 private static JSONObject nullable(String type)throws JSONException{return new JSONObject().put("type",new JSONArray(new String[]{type,"null"}));}
 private static JSONObject strict(JSONObject fields)throws JSONException{
  return field("object").put("properties",fields).put("required",fields.names()).put("additionalProperties",false);
 }
 private static JSONObject choice(JSONArray shapes)throws JSONException{
  JSONArray variants=new JSONArray();
  for(int i=0;i<shapes.length();i++)variants.put(strict(shapes.getJSONObject(i)));
  return new JSONObject().put("anyOf",variants);
 }
 private PlannerAction(){}
}
