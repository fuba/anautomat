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
  if(envelope.length()!=1)throw new IOException("Expected one action");
  JSONObject action=envelope.getJSONObject("action");
  try{return validate(action,observation);}
  catch(IOException|JSONException e){throw new Rejected(action.optString("type"),e);}
 }

 private static JSONObject validate(JSONObject action,JSONObject observation)throws Exception{
  Protocol.validateAction(action,observation.getInt("width"),observation.getInt("height"));
  String type=action.getString("type");
  if(type.equals("inspect_screen")&&!"nodes".equals(observation.optString("vision")))throw new IOException("Image already requested");
  if(type.equals("fill")||type.equals("tap_target")){
   String pkg=observation.optString("package","");
   if(pkg.isEmpty()||pkg.equals("null"))throw new IOException("Missing target app");
   action.put("expect_package",pkg);
  }
  return action;
 }

 static JSONObject schema(boolean code,boolean inspect)throws JSONException{
  JSONArray variants=primitives(false);
  java.util.List<String> other=new java.util.ArrayList<>();
  other.add("done");other.add("blocked");
  if(inspect)other.add("inspect_screen");
  variants.put(action("list_runs","list_answers").put("offset",field("integer")));
  variants.put(action("read_run").put("run",field("string")).put("offset",field("integer")));
  if(code){
   variants.put(action("read_code").put("run",field("string")).put("step",field("integer")));
   other.add("list_macros");
   variants.put(action("run_code").put("code",field("string")).put("input",nullable("string")));
   variants.put(action("read_macro").put("name",field("string")));
   variants.put(action("save_macro").put("name",field("string")).put("code",field("string")));
  }
  variants.put(action(other.toArray(new String[0])));
  variants.put(action("ask_user").put("text",field("string")));
  variants.put(action("macro").put("actions",field("array").put("items",choice(primitives(true)))
      .put("minItems",1).put("maxItems",MacroPlan.MAX_ACTIONS)));
  JSONArray gestures=new JSONArray().put(coordinates(action("tap"),false)).put(coordinates(action("swipe"),true));
  for(int i=0;i<gestures.length();i++)gestures.getJSONObject(i).put("expect_text",nullable("string"));
  variants.put(action("show_overlay").put("package",field("string")).put("html",field("string"))
      .put("mode",field("string").put("enum",new JSONArray(new String[]{"interactive","pass_through"})))
      .put("actions",nullable("array").put("items",choice(gestures)).put("minItems",1).put("maxItems",12)));
  return strict(new JSONObject().put("action",choice(variants)));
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
