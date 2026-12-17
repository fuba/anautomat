package dev.androiduse;

import java.io.IOException;
import java.util.*;
import org.json.*;

/** Fully validate the entire batch before the first device operation. No nested tools. */
final class MacroPlan {
 static final int MAX_ACTIONS=32,DEFAULT_DELAY=100;
 static final long MAX_DELAY=(1L<<53)-1; // Largest safe JSON integer.
 static final Set<String> TYPES=new HashSet<>(Arrays.asList("tap","tap_target","fill","long_press","swipe","text","input_text","press_enter","launch","back","home","recents","notifications","quick_settings","wait"));
 static final Set<String> KEYS=new HashSet<>(Arrays.asList("type","reason","x","y","x2","y2","text","target","package","delay_ms","await_app","await_new","cases","expect_package","expect_text"));
 final JSONArray actions;final int count;
 MacroPlan(JSONArray input,int width,int height)throws Exception{
  if(input.length()<1||input.length()>MAX_ACTIONS||input.toString().length()>32768)throw new IOException("Macro must contain 1 to 32 bounded actions");
  actions=new JSONArray(input.toString());
  for(int i=0;i<actions.length();i++){
   JSONObject action=actions.getJSONObject(i);for(java.util.Iterator<String> keys=action.keys();keys.hasNext();){String key=keys.next();if(!KEYS.contains(key))throw new IOException("Unknown macro field: "+key);}
   if(action.has("cases")){
    if(!"wait".equals(action.getString("type"))||guard(action,"expect_package").isEmpty()||action.has("expect_text")||action.has("target"))
     throw new IOException("Invalid conditional wait");
    JSONArray cases=action.getJSONArray("cases");
    if(cases.length()<1||cases.length()>8)throw new IOException("Expected 1 to 8 branches");
    Set<String> seen=new HashSet<>();
    for(int j=0;j<cases.length();j++){
     JSONObject branch=cases.getJSONObject(j);
     if(branch.length()!=2)throw new IOException("Unexpected branch field");
     for(String key:new String[]{"when","target"}){
      Object value=branch.get(key);
      if(!(value instanceof String)||((String)value).trim().isEmpty()||((String)value).length()>256||value.equals("id:"))
       throw new IOException("Invalid branch label");
     }
     if(!seen.add(branch.getString("when")))throw new IOException("Duplicate condition");
    }
   }
   if(!TYPES.contains(action.getString("type")))throw new IOException("Nested or unknown macro action");
   if(!action.has("reason"))action.put("reason","");Protocol.validatePrimitive(action,width,height);
   delay(action);
   if(action.has("await_app")){
    JSONObject launch=actions.getJSONObject(0);
    if(i!=1||!Boolean.TRUE.equals(action.get("await_app"))||!"tap_target".equals(action.getString("type"))
       ||!"launch".equals(launch.getString("type"))||guard(launch,"expect_package").isEmpty()
       ||guard(launch,"expect_package").equals(launch.getString("package"))
       ||!guard(action,"expect_package").equals(launch.getString("package")))
     throw new IOException("Invalid launch guard");
   }
   if(action.has("await_new")&&(i==0||!Boolean.TRUE.equals(action.get("await_new"))||!"tap_target".equals(action.getString("type"))
       ||!"tap_target".equals(actions.getJSONObject(i-1).getString("type"))
       ||!guard(action,"expect_package").equals(guard(actions.getJSONObject(i-1),"expect_package"))))
    throw new IOException("Invalid navigation guard");
   for(String key:new String[]{"expect_package","expect_text"})if(action.has(key)&&!action.isNull(key)&&(!(action.get(key) instanceof String)||action.getString(key).isEmpty()||action.getString(key).length()>256))throw new IOException("Invalid macro guard");
   if(Arrays.asList("tap","tap_target","fill","long_press","swipe","text","input_text","press_enter").contains(action.getString("type"))&&guard(action,"expect_package").isEmpty())throw new IOException("Touch and text macros require expect_package");
   if(action.has("expect_package")&&!action.isNull("expect_package")&&!action.getString("expect_package").matches("[a-zA-Z0-9_.]+"))throw new IOException("Invalid package guard");
  }
  count=actions.length();
 }
 static long delay(JSONObject action)throws Exception{
  if(action.isNull("delay_ms"))return DEFAULT_DELAY;
  Object value=action.get("delay_ms");
  if(!(value instanceof Number))throw new IOException("delay_ms must be an integer in milliseconds");
  double n=((Number)value).doubleValue();
  if(!Double.isFinite(n)||n!=Math.floor(n)||n<0||n>MAX_DELAY)throw new IOException("delay_ms must be a non-negative safe integer in milliseconds");
  return (long)n;
 }
 static String guard(JSONObject action,String key)throws Exception{return action.isNull(key)?"":action.getString(key);}
 static int gestureDuration(JSONObject a){switch(a.optString("type")){case "tap":return 100;case "long_press":return 900;case "swipe":return 500;default:return 0;}}
}
