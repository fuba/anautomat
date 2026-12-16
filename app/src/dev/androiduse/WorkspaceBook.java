package dev.androiduse;

import android.content.*;
import org.json.*;
import java.io.IOException;
import java.util.UUID;

/** One device-local catalog. Only a human can change the selection or edit notes. */
final class WorkspaceBook {
 static final String DEFAULT="default";
 static final int NOTES=4000;
 private static WorkspaceBook instance;
 static synchronized WorkspaceBook get(Context context){
  if(instance==null)instance=new WorkspaceBook(context.getApplicationContext(),"workspaces.enc");
  return instance;
 }
 final Context context;
 final SecureStore store;
 private JSONObject book;
 boolean unavailable;
 long revision;

 WorkspaceBook(Context context,String file){
  this.context=context;store=new SecureStore(context,file);
  try{
   book=store.read();
   if(book==null)book=initial();
   selected().getJSONArray("jobs").getJSONObject(jobIndex());
  }catch(Exception e){
   unavailable=true;
   try{book=initial();}catch(JSONException impossible){throw new IllegalStateException(impossible);}
  }
 }
 private JSONObject initial()throws JSONException{
  return new JSONObject().put("current",0).put("spaces",new JSONArray().put(
      space(DEFAULT,I18n.text(context,"workspace_default"),DEFAULT)));
 }
 private JSONObject space(String id,String name,String job)throws JSONException{
  return new JSONObject().put("id",id).put("name",name).put("notes","").put("answers",new JSONArray())
      .put("current",0).put("jobs",new JSONArray().put(item(job,I18n.text(context,"job_default"))));
 }
 private static JSONObject item(String id,String name)throws JSONException{return new JSONObject().put("id",id).put("name",name);}
 private static String newId(){return UUID.randomUUID().toString().replace("-","");}
 private JSONObject selected(){return book.optJSONArray("spaces").optJSONObject(index());}
 int index(){return book.optInt("current");}
 int jobIndex(){return selected().optInt("current");}
 String id(){return selected().optString("id");}
 String jobId(){return jobId(jobIndex());}
 String jobId(int i){return selected().optJSONArray("jobs").optJSONObject(i).optString("id");}
 String notes(){return selected().optString("notes");}
 JSONArray answers()throws JSONException{return new JSONArray(selected().getJSONArray("answers").toString());}
 String name(boolean jobs){return items(jobs).optJSONObject(jobs?jobIndex():index()).optString("name");}
 private JSONArray items(boolean jobs){return jobs?selected().optJSONArray("jobs"):book.optJSONArray("spaces");}
 String[] names(boolean jobs){
  JSONArray items=items(jobs);String[] result=new String[items.length()];
  for(int i=0;i<items.length();i++)result[i]=items.optJSONObject(i).optString("name");
  return result;
 }
 static boolean locked(){
  AgentService a=AgentService.instance;
  return a!=null&&(a.running||a.paused||a.limitReached||a.pending!=null);
 }
 private void commit(JSONObject next)throws Exception{
  if(unavailable)throw new IOException("Cannot load workspace catalog");
  store.write(next);book=next;revision++;
 }
 void choose(boolean jobs,int index,String create)throws Exception{
  if(locked())throw new IOException("End the active job before switching");
  JSONObject next=new JSONObject(book.toString());
  JSONObject parent=jobs?next.getJSONArray("spaces").getJSONObject(index()):next;
  JSONArray options=parent.getJSONArray(jobs?"jobs":"spaces");
  if(create!=null){
   String name=create.trim();
   if(name.isEmpty()||name.length()>64||name.chars().anyMatch(Character::isISOControl))throw new IOException("Invalid name");
   for(String existing:names(jobs))if(existing.equalsIgnoreCase(name))throw new IOException("Duplicate name");
   index=options.length();
   options.put(jobs?item(newId(),name):space(newId(),name,newId()));
  }
  if(index<0||index>=options.length())throw new IOException("Missing workspace or job");
  if(index==parent.getInt("current"))return;
  parent.put("current",index);
  commit(next);
  // Refresh both attached editors in the same main-thread turn.
  GoalSettings.prefs(context).edit().putString("selected-job",jobId()).apply();
  AgentService service=AgentService.instance;
  if(service!=null){service.closeWeb();service.runId="";service.runJob="";service.conversation=new JSONArray();service.instructionDraft="";service.step=0;service.meter=new UsageMeter();service.history=new JSONArray();}
  AgentService.status="";AgentService.liveText="";AgentService.markTickerSeen();
 }
 void editMemory(String space,String notes,JSONArray answers)throws Exception{
  if(!id().equals(space)||notes.length()>NOTES)throw new IOException("Workspace changed or notes too long");
  JSONObject next=new JSONObject(book.toString());
  next.getJSONArray("spaces").getJSONObject(index()).put("notes",notes).put("answers",new JSONArray(answers.toString()));
  commit(next);
 }
 void rememberAnswer(String question,String text)throws Exception{
  JSONArray values=answers();
  for(int i=values.length()-1;i>=0;i--)if(values.getJSONObject(i).getString("question").trim().equalsIgnoreCase(question.trim()))values.remove(i);
  values.put(new JSONObject().put("question",question).put("answer",text).put("job",name(true)));
  editMemory(id(),notes(),values);
 }
 JSONObject context()throws JSONException{
  JSONArray saved=selected().getJSONArray("answers"),recent=new JSONArray();int size=0;
  for(int i=saved.length()-1;i>=0;i--){
   JSONObject entry=saved.getJSONObject(i);
   if(recent.length()>0&&size+entry.toString().length()>6000)break;
   recent.put(entry);size+=entry.toString().length();
  }
  return new JSONObject().put("name",name(false)).put("job",name(true)).put("notes",notes())
      .put("answers",recent).put("answer_count",saved.length());
 }
}
