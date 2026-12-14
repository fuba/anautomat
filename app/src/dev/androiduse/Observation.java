package dev.androiduse;

import org.json.*;

/** Decide before capturing pixels. A model can request one more observation with vision. */
final class Observation {
 static boolean needsImage(JSONArray nodes,boolean requested){
  if(requested||nodes.length()>=350)return true;
  int labels=0;
  for(int i=0;i<nodes.length();i++){
   JSONObject n=nodes.optJSONObject(i);
   if(n==null)continue;
   if(n.optBoolean("visual"))return true;
   if(!n.optString("text").trim().isEmpty()||!n.optString("description").trim().isEmpty()||!n.optString("hint").trim().isEmpty())labels++;
  }
  return labels<3;
 }
 static JSONArray content(JSONObject observation)throws Exception{
  JSONObject data=new JSONObject();
  for(java.util.Iterator<String> it=observation.keys();it.hasNext();){
   String key=it.next();if(!key.equals("image"))data.put(key,observation.get(key));
  }
  JSONArray content=new JSONArray().put(new JSONObject().put("type","input_text").put("text",data.toString()));
  if(observation.has("image"))content.put(new JSONObject().put("type","input_image").put("image_url","data:image/png;base64,"+observation.getString("image")));
  return content;
 }
 private Observation(){}
}
