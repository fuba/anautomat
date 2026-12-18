package dev.androiduse;

import android.content.Context;
import java.io.IOException;
import java.util.*;
import org.json.*;

/** Accessed on the archive writer. Every lookup starts at the selected workspace index. */
final class WorkspaceJournal {
 final Context context;
 final String prefix;
 private final SecureStore index;
 private JSONArray runs;
 private JSONObject current;
 WorkspaceJournal(Context context,String space){
  if(!space.matches("default|[0-9a-f]{32}"))throw new IllegalArgumentException("Invalid workspace ID");
  this.context=context;prefix="journal-"+space+"-";index=file("index");
 }
 private SecureStore file(String id){return new SecureStore(context,prefix+id+".enc");}
 private JSONArray entries()throws Exception{
  if(runs==null){
   JSONObject data=index.read();
   runs=data==null?new JSONArray():data.getJSONArray("runs");
  }
  return runs;
 }
 void begin(String id,String jobId,String job,String goal)throws Exception{
  current=null;
  JSONObject header=new JSONObject().put("run",id).put("job_id",jobId).put("job",job)
      .put("goal",shorten(goal,160)).put("started_ms",System.currentTimeMillis());
  JSONObject record=new JSONObject().put("run",id).put("goal",goal).put("log","").put("code_steps",new JSONArray()).put("chat",new JSONArray());
  file(id).write(record);
  JSONArray list=entries();list.put(header);
  try{index.write(new JSONObject().put("runs",list));}catch(Exception e){list.remove(list.length()-1);throw e;}
  current=record;
 }
 void chat(String run,JSONObject event)throws Exception{
  if(current==null||!run.equals(current.getString("run")))throw new IOException("Run changed");
  current.getJSONArray("chat").put(event);
  file(run).write(current);
 }
 JSONArray runsFor(String jobId,int limit)throws Exception{
  JSONArray list=entries(),result=new JSONArray();
  for(int i=list.length()-1;i>=0&&result.length()<limit;i--){
   JSONObject row=list.getJSONObject(i);
   if(jobId.equals(row.getString("job_id")))result.put(row);
  }
  return result;
 }
 void log(StringBuilder content)throws Exception{
  if(current!=null)file(current.getString("run")).write(current.put("log",content.toString()));
 }
 void code(int step,String source)throws Exception{
  if(current==null)return;
  String run=current.getString("run");
  file(run+"-step-"+step).write(new JSONObject().put("code",source));
  current.getJSONArray("code_steps").put(step);
  file(run).write(current);
 }
 static String shorten(String value,int limit){
  if(value.length()<=limit)return value;
  return value.substring(0,Character.isHighSurrogate(value.charAt(limit-1))?limit-1:limit);
 }
 static JSONObject page(JSONArray list,int offset,int size)throws Exception{
  if(offset<0||offset>list.length())throw new IOException("Invalid offset");
  JSONArray items=new JSONArray();
  while(offset<list.length()&&items.length()<size)items.put(list.getJSONObject(list.length()-1-offset++));
  return new JSONObject().put("items",items).put("next_offset",offset<list.length()?offset:JSONObject.NULL);
 }
 String logText(String id)throws Exception{
  if(current!=null&&id.equals(current.optString("run")))return current.optString("log");
  return record(id).optString("log");
 }
 JSONObject record(String id)throws Exception{
  JSONArray list=entries();
  for(int i=list.length()-1;i>=0;i--)if(id.equals(list.getJSONObject(i).getString("run"))){
   JSONObject data=file(id).read();
   if(data!=null)return data;
   break;
  }
  throw new IOException("Unknown run in this workspace");
 }
 JSONObject lookup(JSONObject action)throws Exception{
  WorkspacePolicy.validateLookup(action);
  String type=action.getString("type");
  if(type.equals("list_runs"))return page(entries(),action.getInt("offset"),20);
  String id=action.getString("run");
  JSONObject data=record(id);
  JSONArray steps=data.getJSONArray("code_steps");
  if(type.equals("read_code")){
   int step=action.getInt("step");
   for(int i=0;i<steps.length();i++)if(step==steps.getInt(i)){
    JSONObject result=file(id+"-step-"+step).read();
    if(result!=null)return result;
   }
   throw new IOException("No source for that step");
  }
  if(!type.equals("read_run"))throw new IOException("Unknown workspace lookup");
  int offset=action.getInt("offset");String log=data.getString("log");
  if(offset>log.length())throw new IOException("Invalid log offset");
  String part=shorten(log.substring(offset),12000);int end=offset+part.length();
  return new JSONObject().put("log",part).put("goal",shorten(data.getString("goal"),2000))
      .put("code_steps",steps).put("next_offset",end<log.length()?end:JSONObject.NULL);
 }
 JSONObject macros(JSONObject action)throws Exception{
  SecureStore library=file("library");JSONObject names=library.read();
  if(names==null)names=new JSONObject();
  String type=action.getString("type");
  if(type.equals("list_macros"))return new JSONObject().put("names",names.length()==0?new JSONArray():names.names());
  String name=WorkspacePolicy.macroName(action.getString("name"));
  SecureStore source=file("macro-"+name);
  JSONObject result=new JSONObject().put("name",name);
  if(type.equals("read_macro")){
   if(!names.has(name))throw new IOException("Macro does not exist");
   return result.put("code",source.read().getString("code"));
  }
  if(!type.equals("save_macro"))throw new IOException("Unknown library action");
  if(names.has(name)||names.length()>=WorkspaceFiles.MAX_MACROS)throw new IOException("Use a new name or check library size");
  String code=action.getString("code");WorkspacePolicy.sourceBytes(code);
  source.write(new JSONObject().put("code",code));library.write(names.put(name,true));
  return result.put("saved",true);
 }
}
