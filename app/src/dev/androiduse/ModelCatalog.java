package dev.androiduse;

import org.json.*;
import java.io.IOException;
import java.util.*;

/** Normalize plan and API catalogs. The models endpoint does not advertise input modalities. */
final class ModelCatalog {
 static JSONArray parse(JSONObject response,boolean api)throws Exception{
  JSONArray data=response.getJSONArray(api?"data":"models");
  Set<String> seen=new HashSet<>();
  List<String> ids=new ArrayList<>();
  JSONArray result=new JSONArray();
  for(int i=0;i<data.length();i++){
   JSONObject item=data.optJSONObject(i);
   if(item==null)continue;
   String id=item.optString(api?"id":"slug","");
   if(id.isEmpty()||id.startsWith("sk-")||!seen.add(id))continue;
   if(!api){
    if("list".equals(item.optString("visibility")))result.put(entry(id,item.optString("display_name",id)));
   }else if(candidate(id))ids.add(id);
  }
  ids.sort(Comparator.comparingInt(ModelCatalog::rank).thenComparing(Comparator.reverseOrder()));
  for(String id:ids)result.put(entry(id,id));
  return result;
 }
 static boolean candidate(String id){
  return id.matches("(gpt-[4-9][a-z0-9.-]*|o[1-9][a-z0-9.-]*)")
    &&!id.matches(".*(audio|realtime|transcribe|tts|search|deep-research|instruct|codex|chat-latest|image|preview|computer-use|pro($|-)).*");
 }
 static int rank(String id){
  if(id.matches(".*-\\d{4}-\\d\\d-\\d\\d$"))return 3;
  if(id.endsWith("-mini"))return 0;
  return id.endsWith("-nano")?2:1;
 }
 static JSONObject entry(String id,String label)throws JSONException{return new JSONObject().put("slug",id).put("display_name",label);}
 static boolean contains(JSONArray list,String id)throws JSONException{
  for(int i=0;i<list.length();i++)if(id.equals(list.getJSONObject(i).getString("slug")))return true;
  return false;
 }
 static String checkId(String id)throws IOException{
  if(id.startsWith("sk-")||!id.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,199}"))throw new IOException("Invalid model ID");
  return id;
 }
 static boolean validKey(String value){return value.matches("[!-~]{12,512}");}
 private ModelCatalog(){}
}
