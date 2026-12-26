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
 // The planner cannot inspect a page after the next navigation tap has replaced it.
 static JSONArray pageLabels(JSONArray nodes)throws JSONException{
  if(nodes.length()==0||nodes.length()>=350)return null;
  JSONArray labels=new JSONArray();
  int size=0;
  for(int i=0;i<nodes.length();i++){
   JSONObject node=nodes.getJSONObject(i);
   if(node.optBoolean("password")||node.optBoolean("visual"))return null;
   if(node.optBoolean("editable"))continue;
   String text=node.optString("text","");
   if(text.isEmpty())text=node.optString("description","");
   if(text.trim().isEmpty())continue;
   size+=text.length();
   if(size>6000||labels.length()>=100)return null;
   labels.put(text);
  }
  return labels.length()<2?null:labels;
 }
 static JSONArray content(JSONObject observation)throws Exception{
  // Keep the common request prefix stable. Only the model sees the sparse form,
  // so Starlark programs can still read every original field by name.
  JSONObject data=new JSONObject();
  for(String key:new String[]{"goal","apps","width","height","workspace_available","workspace","history"}){
   if(observation.has(key))data.put(key,observation.get(key));
  }
  for(java.util.Iterator<String> it=observation.keys();it.hasNext();){
   String key=it.next();
   if(key.equals("image")||key.equals("jpeg")||key.equals("clip")||data.has(key))continue;
   data.put(key,key.equals("nodes")?compactNodes(observation.getJSONArray(key)):observation.get(key));
  }
  if(observation.has("preview_width")){
   int w=observation.getInt("width"),h=observation.getInt("height");
   int pw=observation.getInt("preview_width"),ph=observation.getInt("preview_height");
   data.put("width",pw).put("height",ph);
   // A native crop uses local coordinates. Outside nodes would be misleading.
   if(observation.has("region_x"))data.put("nodes",new JSONArray());
   JSONArray nodes=data.optJSONArray("nodes");
   for(int i=0;nodes!=null&&i<nodes.length();i++){
    JSONObject node=nodes.getJSONObject(i);
    java.util.regex.Matcher m=BOUNDS.matcher(node.optString("bounds"));
    if(!m.matches()){node.remove("bounds");continue;}
    int[] edges=new int[4];
    for(int j=0;j<4;j++)edges[j]=(int)Math.round(Integer.parseInt(m.group(j+1))*(j%2==0?(double)pw/w:(double)ph/h));
    node.put("bounds","["+edges[0]+","+edges[1]+"]["+edges[2]+","+edges[3]+"]");
   }
  }
  packRows(data);
  JSONArray content=new JSONArray().put(new JSONObject().put("type","input_text").put("text",data.toString()));
  JSONArray clip=observation.optJSONArray("clip");
  if(clip!=null){
   for(int i=0;i<clip.length();i++){
    JSONObject frame=clip.getJSONObject(i);
    content.put(new JSONObject().put("type","input_text").put("text","Recorded frame +"+frame.getLong("ms")+" ms"));
    content.put(new JSONObject().put("type","input_image").put("image_url","data:image/jpeg;base64,"+frame.getString("data")));
   }
   content.put(new JSONObject().put("type","input_text").put("text",observation.has("image")?
     "End of recording. Current screen follows.":"End of recording. Use current nodes for actions."));
  }
  if(observation.has("image"))content.put(new JSONObject().put("type","input_image").put("image_url",(observation.optBoolean("jpeg")?"data:image/jpeg;base64,":"data:image/png;base64,")+observation.getString("image")));
  return content;
 }
 // Factor repeated field names out of dense trees. Preserve order and all values,
 // including bounds on unlabeled controls. A row starts with a layout index.
 private static void packRows(JSONObject data)throws JSONException{
  JSONArray nodes=data.optJSONArray("nodes");
  if(nodes==null||nodes.length()<12)return;
  String[] columns={"text","description","hint","id","bounds","editable","clickable","password","visual"};
  java.util.Map<Integer,Integer> index=new java.util.HashMap<>();
  JSONArray layouts=new JSONArray(),rows=new JSONArray();
  for(int i=0;i<nodes.length();i++){
   JSONObject node=nodes.getJSONObject(i);
   int mask=0;
   for(int j=0;j<columns.length;j++)if(node.has(columns[j]))mask|=1<<j;
   if(Integer.bitCount(mask)!=node.length())return;
   Integer layout=index.get(mask);
   if(layout==null){
    layout=layouts.length();
    index.put(mask,layout);
    JSONArray names=new JSONArray();
    for(String key:columns)if(node.has(key))names.put(key);
    layouts.put(names);
   }
   JSONArray row=new JSONArray().put(layout);
   for(String key:columns)if(node.has(key))row.put(node.get(key));
   rows.put(row);
  }
  if(rows.toString().length()+layouts.toString().length()+32>=nodes.toString().length())return;
  data.remove("nodes");
  data.put("node_layouts",layouts).put("node_rows",rows);
 }
 private static JSONArray compactNodes(JSONArray nodes)throws JSONException{
  JSONArray result=new JSONArray();
  for(int i=0;i<nodes.length();i++){
   JSONObject node=nodes.getJSONObject(i),compact=new JSONObject();
   for(java.util.Iterator<String> keys=node.keys();keys.hasNext();){
    String key=keys.next();
    Object value=node.get(key);
    if(!"".equals(value)&&!Boolean.FALSE.equals(value))compact.put(key,value);
   }
   result.put(compact);
  }
  return result;
 }
 private static final java.util.regex.Pattern BOUNDS=java.util.regex.Pattern.compile("\\[(-?\\d+),(-?\\d+)\\]\\[(-?\\d+),(-?\\d+)\\]");
 private Observation(){}
}
