package dev.androiduse;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;

/** Real SAF hierarchy, migration and reusable source; only test-owned documents are removed. */
final class WorkspaceDeviceTests {
 static final class OfflineAgent extends AgentService {
  WorkspaceBook catalog;
  LogArchive logs;
  CountDownLatch observed;
  JSONObject request;
  void attach(Context c){attachBaseContext(c);}
  @Override WorkspaceBook book(){return catalog;}
  @Override LogArchive archive(){return logs;}
  @Override void log(String message){}
  @Override void observe(int id){if(running&&generation==id)observed.countDown();}
  @Override void send(JSONObject request,int id,DirectPlanner planner){this.request=request;observed.countDown();}
 }
 static void journal(android.app.Instrumentation test)throws Exception{
  Context base=test.getTargetContext();
  String key="test-"+java.util.UUID.randomUUID();
  Context context=new android.content.ContextWrapper(base){
   @Override public android.content.SharedPreferences getSharedPreferences(String name,int mode){
    if(name.equals("goal-settings")||name.equals("log-export"))return base.getSharedPreferences(key,mode);
    return super.getSharedPreferences(name,mode);
   }
  };
  String catalog=key+".enc",local=key+"-log.enc";
  WorkspaceBook book=new WorkspaceBook(context,catalog);
  ExecutorService writer=Executors.newSingleThreadExecutor();
  OfflineAgent[] services={null};
  WorkspaceJournal journal=null;
  try{
   book.choose(false,-1,"Research");
   book.editMemory(book.id(),"Prefer CSV",new JSONArray());
   String space=book.id();
   journal=new WorkspaceJournal(context,space);
   LogArchive logs=new LogArchive(context,local,space,writer,journal);
   String source="def main():\n    # Preserve formatting\n\n    return 42\n";
   String firstId=logs.begin("First job",book);logs.append("prior output "+"x".repeat(12500));
   logs.recordCode(5,new JSONObject().put("code",source));drain(logs);
   test.runOnMainSync(()->{
    OfflineAgent a=new OfflineAgent();services[0]=a;a.attach(context);a.catalog=book;a.logs=logs;a.runId=firstId;
    a.running=true;a.ask("Which format?");a.pending.draft="TSV";a.answer(a.pending);
    a.ask("Which format?");a.pending.draft="CSV";a.answer(a.pending);
    a.ask("Temporary?");a.pending.draft="Do not retain";a.pending.save=false;a.answer(a.pending);
    int previous=a.generation;
    a.message("action","Located the report");
    a.instruct("Use UTF-8");
    if(!a.running||a.generation==previous||!"user_instruction".equals(a.history.optJSONObject(a.history.length()-1).optString("type")))throw new AssertionError("Instruction did not replace in-flight work");
    a.pauseGoal("Pause");a.instruct("No headers");
    if(!a.paused||a.running)throw new AssertionError("Instruction resumed a paused job");
    try{
     a.resumeGoal();
     a.instructionDraft="unsent";
     a.reachLimit();
     if(!a.limitReached||a.running||a.paused||!"unsent".equals(a.instructionDraft))throw new AssertionError("Limit lost draft");
     a.continueGoal();
     if(!a.running||a.limitReached)throw new AssertionError("Did not continue same run");
     for(int i=0;i<45;i++)a.remember(new JSONObject().put("type","wait"));
     JSONObject next=new JSONObject().put("goal","First job").put("history",a.history);
     a.addRunContext(next);
     JSONObject wire=new JSONObject(Observation.content(next).getJSONObject(0).getString("text"));
     JSONArray follow=wire.getJSONArray("follow_ups");
     if(follow.length()!=2||!follow.getJSONObject(0).getString("text").equals("Use UTF-8")
        ||!follow.getJSONObject(0).getJSONArray("before").toString().contains("Located the report")
        ||!follow.getJSONObject(1).getString("text").equals("No headers")
        ||wire.toString().contains("Do not retain")||wire.getJSONArray("history").toString().contains("user_instruction"))
      throw new AssertionError("Lost run context after history rollover");
    }catch(Exception e){throw new AssertionError(e);}
    a.stopGoal("Done");a.handler.removeCallbacksAndMessages(null);
   });
   book.choose(true,-1,"Report");
   WorkspaceBook reopened=new WorkspaceBook(context,catalog);
   if(!reopened.name(true).equals("Report")||reopened.answers().length()!=1||!reopened.answers().getJSONObject(0).getString("answer").equals("CSV"))throw new AssertionError("Answer persistence or opt-out failed");
   OfflineAgent a=services[0];
   a.catalog=reopened;a.observed=new CountDownLatch(1);
   JSONObject request=new JSONObject().put("width",100).put("height",100).put("nodes",new JSONArray());
   test.runOnMainSync(()->{a.running=true;a.history=new JSONArray();a.submitObservation(request,a.generation,"nodes");});
   if(!a.observed.await(8,TimeUnit.SECONDS))throw new AssertionError("Offline model request missing");
   String input=new DirectPlanner(context,new UsageMeter()).request(a.request).getJSONArray("input").getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("text");
   if(!input.contains("Which format?")||!input.contains("Prefer CSV")||input.contains("Do not retain")||input.contains("follow_ups")||input.contains("prior output")||a.lastObservation.has("workspace"))throw new AssertionError("Memory missing or private history exposed to sandbox");
   logs.begin("Second job",reopened);logs.append("Other output");drain(logs);
   WorkspaceJournal loaded=new WorkspaceJournal(context,space);
   JSONObject query=new JSONObject().put("type","list_runs").put("reason","Find logs").put("offset",0);
   JSONArray list=loaded.lookup(query).getJSONArray("items");
   if(list.length()!=2||!list.getJSONObject(0).getString("goal").equals("Second job"))throw new AssertionError("Lost or unordered runs");
   String run=list.getJSONObject(1).getString("run");
   String chat=loaded.record(run).getJSONArray("chat").toString();
   if(!chat.contains("Which format?")||!chat.contains("CSV")||!chat.contains("Use UTF-8")||chat.contains("Do not retain")||loaded.record(list.getJSONObject(0).getString("run")).getJSONArray("chat").length()!=0)throw new AssertionError("Conversation archive or private answer isolation failed");
   if(loaded.runsFor("missing",10).length()!=0||loaded.runsFor(list.getJSONObject(1).getString("job_id"),10).length()!=1)throw new AssertionError("Job filtering failed");
   JSONObject read=new JSONObject().put("type","read_run").put("reason","Inspect").put("offset",0).put("run",run);
   JSONObject page=loaded.lookup(read);
   if(!page.getString("log").startsWith("prior output")||page.getInt("next_offset")!=12000||page.getJSONArray("code_steps").getInt(0)!=5)throw new AssertionError("Run log page missing");
   JSONObject code=new JSONObject().put("type","read_code").put("reason","Recover").put("run",run).put("step",5);
   a.observed=new CountDownLatch(1);test.runOnMainSync(()->a.executeNow(code,a.generation));
   if(!a.observed.await(5,TimeUnit.SECONDS)||!a.history.getJSONObject(1).getJSONObject("result").getString("code").equals(source))throw new AssertionError("Agent could not read source");
   JSONObject macro=new JSONObject().put("name","example.star").put("type","save_macro").put("code",source);
   loaded.macros(macro);
   if(!source.equals(loaded.macros(macro.put("type","read_macro")).getString("code")))throw new AssertionError("Local macro missing");
   reopened.choose(false,-1,"Unrelated");
   WorkspaceJournal other=new WorkspaceJournal(context,reopened.id());
   if(!reopened.notes().isEmpty()||reopened.answers().length()!=0||other.lookup(query).getJSONArray("items").length()!=0)throw new AssertionError("Workspace isolation failed");
   for(JSONObject lookup:new JSONObject[]{read,code})try{other.lookup(lookup);throw new AssertionError("Cross-workspace access");}catch(java.io.IOException expected){}
   try{other.macros(macro);throw new AssertionError("Cross-workspace macro access");}catch(java.io.IOException expected){}
   reopened.choose(false,1,null);
   if(!reopened.name(true).equals("Report")||!reopened.notes().equals("Prefer CSV"))throw new AssertionError("Switch lost selected job");
   reopened.editMemory(space,"",new JSONArray());
   if(new WorkspaceBook(context,catalog).answers().length()!=0)throw new AssertionError("Answer removal lost");
  }finally{
   if(services[0]!=null)test.runOnMainSync(()->{services[0].stopGoal("Done");services[0].handler.removeCallbacksAndMessages(null);});
   writer.shutdown();writer.awaitTermination(20,TimeUnit.SECONDS);
   if(journal!=null)for(String name:context.getNoBackupFilesDir().list())if(name.startsWith(journal.prefix))new SecureStore(context,name).clear();
   new SecureStore(context,catalog).clear();new SecureStore(context,local).clear();base.deleteSharedPreferences(key);
  }
 }
 static void run(Context context)throws Exception{
  String selected=LogArchive.get(context).folder();if(selected.isEmpty())throw new AssertionError("Select a test workspace folder before running device tests");
  WorkspaceFiles files=new WorkspaceFiles(context.getContentResolver(),selected);
  String unique="workspace_test_"+java.util.UUID.randomUUID().toString().replace("-","");
  Uri testRoot=files.directory(files.root,unique),legacy=null,run=null;LogArchive archive=null;
  String record="test-workspace.enc";
  try{
   WorkspaceFiles isolated=new WorkspaceFiles(context.getContentResolver(),selected,testRoot);isolated.initialize();
   String source="def main():\n    # Preserve indentation and empty lines.\n\n    return \"日本語 😀\"\n";
   isolated.saveMacro("sum_squares.star",source);
   if(!isolated.listMacros().equals(java.util.List.of("sum_squares.star"))||!source.equals(isolated.readMacro("sum_squares.star")))throw new AssertionError("Reusable UTF-8 source changed");
   try{isolated.saveMacro("sum_squares.star","different");throw new AssertionError("Existing macro overwritten");}catch(java.io.IOException expected){}
   if(!source.equals(isolated.readMacro("sum_squares.star")))throw new AssertionError("Rejected overwrite changed source");
   for(String name:new String[]{"../escape.star","a/b.star","content://secret"}){try{isolated.readMacro(name);throw new AssertionError("Path escaped workspace");}catch(java.io.IOException expected){}}
   isolated.write(isolated.macros(),"invalid.star","text/plain","a".repeat(32769));
   try{isolated.readMacro("invalid.star");throw new AssertionError("Oversize external macro accepted");}catch(java.io.IOException expected){}
   Uri malformed=isolated.child(isolated.macros(),"invalid_unicode.star","text/plain",true);isolated.write(malformed,new byte[]{(byte)0xc0,(byte)0xaf});
   try{isolated.readMacro("invalid_unicode.star");throw new AssertionError("Invalid UTF-8 accepted");}catch(java.io.IOException expected){}
   isolated.directory(isolated.runs(),"collision.txt");try{isolated.child(isolated.runs(),"collision.txt","text/plain",true);throw new AssertionError("Directory used as file");}catch(java.io.IOException expected){}
   String filename=unique+".txt";legacy=files.write(files.root,filename,"text/plain","Old root log\n");
   new SecureStore(context,record).write(new JSONObject().put("name",filename).put("document",legacy.toString()).put("tree",selected).put("content","First line\n"));
   archive=new LogArchive(context,record);archive.append("Continued line");drain(archive);
   JSONObject saved=new SecureStore(context,record).read();if(saved.getInt("layout")!=2)throw new AssertionError("Legacy archive layout not upgraded");
   run=files.child(files.runs(),saved.getString("run"),WorkspaceFiles.DIR,false);if(run==null)throw new AssertionError("Run directory missing");
   Uri log=files.child(run,"log.txt","text/plain",false);if(log==null||!read(context,log).equals("First line\nContinued line\n")||!read(context,legacy).equals("Old root log\n"))throw new AssertionError("Migration changed legacy file or lost log");
   String tag=archive.recordCode(3,new JSONObject().put("code",source).put("input","{\"x\":42}"));archive.artifact(tag+".result.json","application/json","{\"result\":42}");drain(archive);
   Uri steps=files.child(run,"steps",WorkspaceFiles.DIR,false);if(!source.equals(read(context,files.child(steps,tag+".star","text/plain",false))))throw new AssertionError("Archived source indentation changed");
   if(!read(context,files.child(steps,tag+".input.json","application/json",false)).equals("{\"x\":42}")||!read(context,files.child(steps,tag+".result.json","application/json",false)).contains("42"))throw new AssertionError("Input/result sidecars missing");
   archive.writer.shutdown();archive=new LogArchive(context,record);archive.append("After restart");drain(archive);
   if(!new SecureStore(context,record).read().getString("document").equals(log.toString())||!read(context,log).endsWith("After restart\n"))throw new AssertionError("Restart created another run or lost log");
   // A cancelled request must not even start its queued storage operation.
   CountDownLatch cancelled=new CountDownLatch(1);archive.workspace(new JSONObject().put("type","save_macro").put("name",unique+".star").put("code",source),()->false,(value,error)->cancelled.countDown());drain(archive);
   if(cancelled.getCount()!=1||files.child(files.macros(),unique+".star","text/plain",false)!=null)throw new AssertionError("Cancelled workspace operation ran");
   android.content.SharedPreferences settings=context.getSharedPreferences("automation",0);boolean had=settings.contains("code"),enabled=settings.getBoolean("code",true);
   try{
    settings.edit().putBoolean("code",false).commit();CountDownLatch disabled=new CountDownLatch(1);String[] error={null};
    archive.workspace(new JSONObject().put("type","save_macro").put("name",unique+".star").put("code",source),()->true,(value,failure)->{error[0]=failure;disabled.countDown();});
    if(!disabled.await(20,TimeUnit.SECONDS)||error[0]==null||files.child(files.macros(),unique+".star","text/plain",false)!=null)throw new AssertionError("Disabled queued tool wrote a file or failed to report completion");
   }finally{android.content.SharedPreferences.Editor edit=settings.edit();if(had)edit.putBoolean("code",enabled);else edit.remove("code");edit.commit();}
  }finally{
   if(archive!=null){archive.writer.shutdown();archive.writer.awaitTermination(15,TimeUnit.SECONDS);}new SecureStore(context,record).clear();
   if(run!=null)DocumentsContract.deleteDocument(context.getContentResolver(),run);
   if(legacy!=null)DocumentsContract.deleteDocument(context.getContentResolver(),legacy);
   DocumentsContract.deleteDocument(context.getContentResolver(),testRoot);
  }
 }
 static void drain(LogArchive archive)throws Exception{archive.writer.submit(()->{}).get(20,TimeUnit.SECONDS);}
 static String read(Context context,Uri uri)throws Exception{if(uri==null)throw new AssertionError("Missing document");try(java.io.InputStream in=context.getContentResolver().openInputStream(uri)){return new String(in.readAllBytes(),StandardCharsets.UTF_8);}}
 private WorkspaceDeviceTests(){}
}
