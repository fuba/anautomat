package dev.androiduse;

import android.app.Instrumentation;
import android.os.Bundle;
import java.io.*;
import org.json.JSONObject;

/** Uses a separate test record, never the user's ChatGPT credentials. */
public final class DeviceTests extends Instrumentation {
 boolean preview;
 public void onCreate(Bundle b){super.onCreate(b);preview=b!=null&&"true".equals(b.getString("preview"));start();}
 public void onStart(){Bundle result=new Bundle();SecureStore store=new SecureStore(getTargetContext(),"test-credentials.enc");try{
  if(preview){
   MainActivity main=(MainActivity)startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
   waitForIdleSync();android.os.SystemClock.sleep(800);verifyChat(main);
   result.putString("stream","PASS: run chat preview\n");finish(-1,result);return;
  }
  for(boolean enabled:new boolean[]{true,false}){
   JSONObject schema=PlannerAction.schema(enabled,true);
   schemaContract(schema);
   for(String tool:new String[]{"run_code","list_macros","read_macro","save_macro"}){
    if((actionFields(schema,tool)!=null)!=enabled)throw new AssertionError("Code setting/schema mismatch");
   }
  }
  JSONObject original=new JSONObject().put("access_token","TEST_SECRET_DO_NOT_USE").put("refresh_token","TEST_REFRESH").put("expires_at",1234);
  store.write(original);JSONObject restored=new SecureStore(getTargetContext(),"test-credentials.enc").read();if(!original.toString().equals(restored.toString()))throw new AssertionError("Secure record round trip failed");
  File file=new File(getTargetContext().getNoBackupFilesDir(),"test-credentials.enc");byte[] bytes;try(FileInputStream in=new FileInputStream(file)){bytes=in.readAllBytes();}if(new String(bytes,"ISO-8859-1").contains("TEST_SECRET"))throw new AssertionError("Credentials stored in plaintext");
  bytes[bytes.length-1]^=1;try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}boolean rejected=false;try{store.read();}catch(Exception expected){rejected=true;}if(!rejected)throw new AssertionError("Tampered encrypted record accepted");
  store.clear();if(store.read()!=null)throw new AssertionError("Credentials were not deleted");
  for(String language:new String[]{"en","ja"}){android.content.res.Configuration config=new android.content.res.Configuration(getTargetContext().getResources().getConfiguration());config.setLocales(new android.os.LocaleList(java.util.Locale.forLanguageTag(language)));android.content.Context localized=getTargetContext().createConfigurationContext(config);String expected=language.equals("en")?"Run goal":"Goal \u3092\u5b9f\u884c";if(!I18n.text(localized,"run_goal").equals(expected))throw new AssertionError("Locale selection failed: "+language);AgentBubble bubble=new AgentBubble(localized);bubble.state(true,false);if(!bubble.getContentDescription().toString().equals(I18n.text(localized,"menu")+" • "+I18n.text(localized,"running")))throw new AssertionError("Floating accessibility label locale failed");if(!I18n.text(localized,"limit_message",100).contains("100"))throw new AssertionError("Localized limit placeholder failed");}
  android.content.Intent authReturn=android.content.Intent.parseUri(AuthReturnPage.INTENT,android.content.Intent.URI_INTENT_SCHEME).addCategory(android.content.Intent.CATEGORY_BROWSABLE);
  android.content.pm.ResolveInfo destination=getTargetContext().getPackageManager().resolveActivity(authReturn,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
  if(destination==null||!destination.activityInfo.name.equals("dev.androiduse.MainActivity")||!"dev.androiduse".equals(authReturn.getPackage()))throw new AssertionError("Browser return does not resolve to the app");
  android.content.Intent wrongReturn=new android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("anautomat://auth/other")).setPackage("dev.androiduse").addCategory(android.content.Intent.CATEGORY_BROWSABLE);
  if(getTargetContext().getPackageManager().resolveActivity(wrongReturn,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY)!=null)throw new AssertionError("Unexpected browser return path accepted");
  Updates updates=Updates.get(getTargetContext());
  android.app.job.JobInfo updateJob=getTargetContext().getSystemService(android.app.job.JobScheduler.class).getPendingJob(Updates.JOB);
  if(updates.automatic()&&(updateJob==null||!updateJob.isPeriodic()||!updateJob.isPersisted()||updateJob.getNetworkType()!=android.app.job.JobInfo.NETWORK_TYPE_ANY))throw new AssertionError("Periodic update check constraints missing");
  android.content.pm.ProviderInfo provider=getTargetContext().getPackageManager().getProviderInfo(new android.content.ComponentName(getTargetContext(),UpdateProvider.class),0);
  if(provider.exported||!provider.grantUriPermissions)throw new AssertionError("Update provider is not private");
  android.content.Intent installer=updates.installerIntent();android.content.pm.ActivityInfo installerInfo=getTargetContext().getPackageManager().getActivityInfo(installer.getComponent(),0);
  if((installerInfo.applicationInfo.flags&android.content.pm.ApplicationInfo.FLAG_SYSTEM)==0||(installer.getFlags()&android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)throw new AssertionError("Update did not target a system installer with a read grant");
  byte[] releaseBytes=Updates.fetch(UpdatePolicy.API,1024*1024);UpdatePolicy latest=new UpdatePolicy(new JSONObject(new String(releaseBytes,java.nio.charset.StandardCharsets.UTF_8)));
  String checksum=UpdatePolicy.checksum(Updates.fetch(latest.checksumUrl,65536));if(!latest.digest.isEmpty()&&!latest.digest.equals("sha256:"+checksum))throw new AssertionError("Live release digest mismatch");
  try{Updates.fetch("https://example.com/untrusted",100);throw new AssertionError("Unexpected update host accepted");}catch(SecurityException expected){}
  // Optional same-key higher-version fixture exercises Android's real APK parser.
  if(java.util.Arrays.asList(getContext().getAssets().list("")).contains("same-signer.apk")){
   File fixture=new File(getTargetContext().getCacheDir(),"test-update.apk");
   try{try(InputStream in=getContext().getAssets().open("same-signer.apk");OutputStream out=new FileOutputStream(fixture)){in.transferTo(out);}
    JSONObject metadata=new JSONObject(new String(releaseBytes,java.nio.charset.StandardCharsets.UTF_8));metadata.put("tag_name","v1.7.0-beta.12").put("prerelease",true);
    for(int i=0;i<metadata.getJSONArray("assets").length();i++){JSONObject asset=metadata.getJSONArray("assets").getJSONObject(i);asset.put("browser_download_url","https://github.com/fuba/anautomat/releases/download/v1.7.0-beta.12/"+asset.getString("name"));}
    try{new UpdatePolicy(metadata);throw new AssertionError("Stable accepted a beta");}catch(IllegalArgumentException expected){}
    updates.verifyPackage(fixture,new UpdatePolicy(metadata,true));
    boolean rejectedVersion=false;try{updates.verifyPackage(fixture,latest);}catch(SecurityException expected){rejectedVersion=true;}if(!rejectedVersion)throw new AssertionError("Wrong APK version accepted");
    android.content.pm.PackageInfo apk=getTargetContext().getPackageManager().getPackageArchiveInfo(fixture.getAbsolutePath(),android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
    if(!Updates.signers(apk).equals(Updates.signers(updates.installed())))throw new AssertionError("Real signer comparison failed");
    if(java.util.Arrays.asList(getContext().getAssets().list("")).contains("wrong-signer.apk")){
     try(InputStream in=getContext().getAssets().open("wrong-signer.apk");OutputStream out=new FileOutputStream(fixture)){in.transferTo(out);}
     boolean rejectedSigner=false;try{updates.verifyPackage(fixture,new UpdatePolicy(metadata,true));}catch(SecurityException expected){rejectedSigner=true;}if(!rejectedSigner)throw new AssertionError("Different signing certificate accepted");
    }
   }finally{fixture.delete();}
  }
  try{getTargetContext().getContentResolver().openFileDescriptor(android.net.Uri.parse("content://dev.androiduse.updates/other.apk"),"r");throw new AssertionError("Unexpected provider path accepted");}catch(FileNotFoundException expected){}
  try{getTargetContext().getContentResolver().openFileDescriptor(android.net.Uri.parse("content://dev.androiduse.updates/anautomat.apk"),"w");throw new AssertionError("Writable update provider accepted");}catch(FileNotFoundException expected){}
  verifyApiMode();
  verifyOverlay();
  android.app.Activity activity=startActivitySync(new android.content.Intent(getTargetContext(),MainActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
  verifyLogScroll(activity);
  runOnMainSync(()->{
   String saved=GoalSettings.goal(getTargetContext());android.widget.LinearLayout holder=new android.widget.LinearLayout(activity);
   try{
    android.widget.EditText first=new android.widget.EditText(activity),second=new android.widget.EditText(activity);GoalSettings.bind(first);GoalSettings.bind(second);holder.addView(first);holder.addView(second);activity.addContentView(holder,new android.view.ViewGroup.LayoutParams(1,1));
    first.setText("SYNC_FIRST");if(!second.getText().toString().equals("SYNC_FIRST"))throw new AssertionError("First composer did not sync");
    second.setText("SYNC_SECOND");if(!first.getText().toString().equals("SYNC_SECOND")||!((MainActivity)activity).goal.getText().toString().equals("SYNC_SECOND"))throw new AssertionError("Reverse or app composer sync failed");
    android.content.SharedPreferences prefs=GoalSettings.prefs(activity);
    int limit=prefs.getInt("step-limit",-1);
    try{
     prefs.edit().remove("step-limit").apply();
     android.widget.EditText field=GoalSettings.limitInput(activity);
     if(GoalSettings.limit(activity)!=0||field.length()!=0||!field.getHint().equals(I18n.text(activity,"unlimited")))throw new AssertionError("Unlimited default missing");
     field.setText("100");
     if(GoalSettings.limit(activity)!=100||!GoalSettings.limitInput(activity).getText().toString().equals("100"))throw new AssertionError("Explicit limit lost");
     field.setText("");
     if(GoalSettings.limit(activity)!=0||field.getError()!=null)throw new AssertionError("Clearing the limit failed");
     field.setText("2");field.setText("0");
     if(GoalSettings.limit(activity)!=0||field.getError()!=null)throw new AssertionError("Zero limit failed");
    }finally{if(limit<0)prefs.edit().remove("step-limit").apply();else prefs.edit().putInt("step-limit",limit).apply();}
   }finally{GoalSettings.goal(getTargetContext(),saved);if(holder.getParent()!=null)((android.view.ViewGroup)holder.getParent()).removeView(holder);}
  });
  runOnMainSync(()->{
   AgentService previous=AgentService.instance;String draft=GoalSettings.goal(getTargetContext());ControlService service=new ControlService();service.attach(getTargetContext());AgentService.instance=service;
   try{service.onConfigurationChanged(new android.content.res.Configuration(getTargetContext().getResources().getConfiguration()));if(service.floating!=null)throw new AssertionError("Unconnected service created an overlay");
    GoalControls appControls=((MainActivity)activity).goalControls;GoalControls overlayControls=new GoalControls(activity,true,()->{});
    appControls.refresh();overlayControls.refresh();if(!appControls.primary.getContentDescription().equals(overlayControls.primary.getContentDescription()))throw new AssertionError("Idle controls differ");
    appControls.activate();if(service.starts!=1)throw new AssertionError("Play did not start idle goal");appControls.refresh();overlayControls.refresh();if(appControls.goal.isEnabled()||overlayControls.goal.isEnabled()||appControls.voice.isEnabled())throw new AssertionError("Active goal is editable");
    overlayControls.activate();if(service.pauses!=1)throw new AssertionError("Same primary button did not pause");appControls.refresh();overlayControls.refresh();if(!appControls.primary.getContentDescription().equals(I18n.text(activity,"resume"))||!appControls.primary.getContentDescription().equals(overlayControls.primary.getContentDescription()))throw new AssertionError("Paused controls differ");
    appControls.activate();if(service.resumes!=1||service.starts!=1)throw new AssertionError("Play restarted instead of resuming");service.running=false;service.limitReached=true;appControls.refresh();overlayControls.refresh();if(!appControls.primary.getContentDescription().equals(I18n.text(activity,"continue_goal")))throw new AssertionError("Play does not describe continuation");overlayControls.activate();if(service.continues!=1)throw new AssertionError("Play did not continue budget");
    if(overlayControls.inputRow.getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("No floating follow-up composer");
    overlayControls.instruction.setText("Also check that one");appControls.refresh();
    if(!"Also check that one".contentEquals(appControls.instruction.getText()))throw new AssertionError("Missing shared draft");
    appControls.instruction.setText("Also check both");overlayControls.refresh();
    String originalGoal=service.goal;
    overlayControls.send.performClick();appControls.refresh();
    if(!service.running||service.starts!=1||!originalGoal.equals(service.goal)||service.history.length()!=1
       ||!"Also check both".equals(service.history.optJSONObject(0).optString("text"))
       ||appControls.instruction.length()!=0||overlayControls.instruction.length()!=0)throw new AssertionError("Floating instruction lost context");
    appControls.send.performClick();
    if(service.history.length()!=1)throw new AssertionError("Duplicate instruction");
    updates.ready=true;updates.release=latest;updates.install(activity);if(!updates.status.equals(I18n.text(getTargetContext(),"update_end_goal")))throw new AssertionError("Installer did not block active Goal");updates.ready=false;updates.release=null;
    appControls.stop.performClick();appControls.refresh();overlayControls.refresh();if(service.stops!=1||!appControls.goal.isEnabled()||!overlayControls.goal.isEnabled())throw new AssertionError("Stop did not unlock both goals");
   }finally{AgentService.instance=previous;GoalSettings.goal(getTargetContext(),draft);((MainActivity)activity).goalControls.refresh();}
  });
  runOnMainSync(()->{final int[] dismissals={0};ProgressTicker ticker=new ProgressTicker(activity,message->dismissals[0]++);float distance=100*activity.getResources().getDisplayMetrics().density;long now=android.os.SystemClock.uptimeMillis();
   for(float end:new float[]{distance,-distance}){android.view.MotionEvent down=android.view.MotionEvent.obtain(now,now,0,0,0,0),up=android.view.MotionEvent.obtain(now,now+100,1,end,0,0);ticker.onTouchEvent(down);ticker.onTouchEvent(up);down.recycle();up.recycle();}
   if(dismissals[0]!=2)throw new AssertionError("Ticker swipe did not dismiss in both directions");
   android.view.MotionEvent down=android.view.MotionEvent.obtain(now,now,0,0,0,0),up=android.view.MotionEvent.obtain(now,now+100,1,0,distance,0);ticker.onTouchEvent(down);ticker.onTouchEvent(up);down.recycle();up.recycle();if(dismissals[0]!=2)throw new AssertionError("Vertical ticker gesture dismissed");
   ticker.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_DISMISS,null);if(dismissals[0]!=3)throw new AssertionError("Accessible dismiss failed");
  });
  runOnMainSync(()->{boolean visible=AgentService.appVisible;String message=AgentService.liveText;try{ControlService service=new ControlService();service.attach(getTargetContext());AgentService.appVisible=true;service.progress("Seen-before-switch-test");AgentService.appVisible=false;AgentService.tickerState.update(AgentService.liveText,android.os.SystemClock.uptimeMillis(),true);if(AgentService.tickerState.visible(android.os.SystemClock.uptimeMillis()))throw new AssertionError("Message from app replayed before refresh");service.progress("Fresh-outside-app-test");if(!AgentService.tickerState.visible(android.os.SystemClock.uptimeMillis()))throw new AssertionError("Fresh external message hidden");AgentService.markTickerSeen();if(AgentService.tickerState.visible(android.os.SystemClock.uptimeMillis()))throw new AssertionError("Immediate seen marker failed");}finally{AgentService.appVisible=visible;AgentService.liveText=message;AgentService.tickerState.update(message,android.os.SystemClock.uptimeMillis(),false);}});
  final RetryService[] retryService=new RetryService[2];final JSONObject retryUsage=new JSONObject().put("total_tokens",57);
  runOnMainSync(()->{RetryService service=new RetryService();service.attach(getTargetContext());retryService[0]=service;service.running=true;service.generation=20;service.goal="Retry test";service.step=7;service.budget.consume();service.history.put("retained action");service.meter.usage(retryUsage);Exception failure=new Protocol.ResponseFailure("ChatGPT response failed",true);
   service.inferenceFailed(failure,20);service.inferenceFailed(failure,20);service.inferenceFailed(failure,20);
   if(service.running||!service.paused||service.retries.attempts()!=2)throw new AssertionError("Inference failure did not pause after bounded retries");
   if(!service.goal.equals("Retry test")||service.step!=7||service.history.length()!=1||!service.meter.summary().contains("57")||!service.budget.exhausted(1))throw new AssertionError("Paused inference lost session state");
   RetryService manuallyPaused=new RetryService();manuallyPaused.attach(getTargetContext());retryService[1]=manuallyPaused;manuallyPaused.running=true;manuallyPaused.generation=50;manuallyPaused.inferenceFailed(failure,50);manuallyPaused.pauseGoal("Manual pause");
   service.resumeGoal();int resumed=service.generation;service.inferenceFailed(failure,20);if(!service.running||service.paused||service.generation!=resumed||service.retries.attempts()!=0)throw new AssertionError("Resume or stale failure guard failed");
  });
  runOnMainSync(()->verifyLayout((MainActivity)activity));
  verifyChat((MainActivity)activity);
  runOnMainSync(()->verifyReply((MainActivity)activity));
  runOnMainSync(()->{
   MainActivity main=(MainActivity)activity;
   main.connection.keyDialog();main.goalControls.refresh();
   android.app.AlertDialog dialog=main.connection.keyPrompt;
   if(dialog==null||(dialog.getWindow().getAttributes().flags&android.view.WindowManager.LayoutParams.FLAG_SECURE)==0||main.goalControls.primary.isEnabled())throw new AssertionError("Key entry not protected");
   dialog.dismiss();
  });
  waitForIdleSync();
  if(Connections.get(activity).editing)throw new AssertionError("Key entry blocked the app after cancel");
  android.os.SystemClock.sleep(5000);
  runOnMainSync(()->{RetryService service=retryService[0];try{if(service.observations!=1||retryService[1].observations!=0)throw new AssertionError("Cancelled retry replayed after pause or resume");}finally{service.running=false;service.handler.removeCallbacksAndMessages(null);if(service.planner!=null)service.planner.cancel();retryService[1].handler.removeCallbacksAndMessages(null);}});
  WorkspaceDeviceTests.journal(this);
  WorkspaceDeviceTests.run(getTargetContext());
  result.putString("stream","PASS: Android Keystore encryption, log scroll anchoring and follow, API model isolation and request modes, compact sidebar swipes, wide split, settings, question drafts/resume/cancel, restart read, tamper rejection, deletion; live bidirectional GOAL sync and unlimited steps with optional limits; English and Japanese resources; browser return routing; bounded retries and manual resume without stale callbacks; unified play/pause/continue/stop controls; bidirectional ticker swipe dismissal; private update provider, persisted network job, real GitHub release/checksum fetch and APK validation; encrypted workspace memory, serialized chat, clarification and private reply isolation, restart, isolated run log and source retrieval, SAF workspace hierarchy, legacy log migration/restart, exact source/input/result archives, reusable macro persistence and storage rejection/cancellation\n");finish(-1,result);
 }catch(Throwable e){result.putString("stream","FAIL: "+e.getClass().getSimpleName()+": "+e.getMessage()+"\n");finish(1,result);}finally{store.clear();}}
 void verifyLogScroll(android.app.Activity activity)throws Exception{
  RunLog log=RunLog.get(activity);
  synchronized(log){
   RunLog.Snapshot snapshot=log.snapshotIfChanged(-1);
   if(snapshot==null||!snapshot.text.equals(log.text())||log.snapshotIfChanged(snapshot.revision)!=null)
    throw new AssertionError("Log revision and snapshot disagree");
  }
  RunLogView[] view=new RunLogView[1];android.widget.ImageButton[] jump=new android.widget.ImageButton[1];
  String text="Line with some wrapping text for scrolling checks\n".repeat(120);
  try{
   runOnMainSync(()->{
    jump[0]=new android.widget.ImageButton(activity);
    view[0]=new RunLogView(activity,jump[0]);
    activity.addContentView(view[0],new android.view.ViewGroup.LayoutParams(Ui.dp(activity,270),Ui.dp(activity,240)));
    view[0].show(text,true);
   });
   waitForIdleSync();
   runOnMainSync(()->{
    if(view[0].canScrollList(1)||!view[0].canScrollList(-1))throw new AssertionError("Log did not start at latest");
    view[0].show(text+"new\n",false);
   });
   waitForIdleSync();
   runOnMainSync(()->{
    if(view[0].canScrollList(1))throw new AssertionError("Log did not follow");
    view[0].setSelectionFromTop(45,-12);
   });
   waitForIdleSync();
   runOnMainSync(()->view[0].show(text+"new\n"+"large final entry ".repeat(250),false));
   waitForIdleSync();
   runOnMainSync(()->{
    if(view[0].getFirstVisiblePosition()!=45||view[0].getChildAt(0).getTop()!=view[0].getListPaddingTop()-12
       ||jump[0].getVisibility()!=android.view.View.VISIBLE)throw new AssertionError("New log moved the reader");
    jump[0].performClick();
   });
   waitForIdleSync();
   runOnMainSync(()->{
    if(view[0].canScrollList(1))throw new AssertionError("Cannot reach end of long log");
    view[0].show("Only this job",true);
   });
   waitForIdleSync();
   runOnMainSync(()->{
    if(!"Only this job".equals(view[0].getItemAtPosition(0))||view[0].canScrollList(-1))throw new AssertionError("Stale log");
   });
  }finally{
   runOnMainSync(()->{if(view[0]!=null&&view[0].getParent()!=null)((android.view.ViewGroup)view[0].getParent()).removeView(view[0]);});
  }
 }
 void verifyOverlay()throws Exception{
  JSONObject page=new JSONObject().put("type","show_overlay").put("reason","Test").put("mode","interactive").put("package","dev.androiduse.tests")
    .put("html","<a href=\"anautomat:1\">Go</a>").put("actions",new org.json.JSONArray().put(new JSONObject().put("type","tap").put("x",10).put("y",20).put("reason","Go")));
  for(boolean enabled:new boolean[]{true,false}){
   JSONObject fields=actionFields(PlannerAction.schema(enabled,true),"show_overlay");
   if(fields==null||!fields.has("html")||!fields.has("mode"))throw new AssertionError("Missing overlay schema");
  }
  OverlayPlan plan=new OverlayPlan(Protocol.validateAction(page,100,100),100,100);
  if(!plan.interactive||plan.media||plan.binding("anautomat:1")==null||plan.binding("anautomat:2")!=null||!plan.document(false).contains("default-src 'none'"))throw new AssertionError("Invalid overlay policy");
  android.content.pm.ActivityInfo picker=getTargetContext().getPackageManager().getActivityInfo(new android.content.ComponentName(getTargetContext(),OverlayMedia.class),0);
  if(picker.exported)throw new AssertionError("Exposed media picker");
 }
 void verifyApiMode()throws Exception{
  String file="test-openai.enc",key="local-test-only-"+java.util.UUID.randomUUID();
  Connections api=new Connections(getTargetContext(),file);
  String previous=api.chat.model();
  try{
   api.configure(key,"gpt-4.1-mini");
   org.json.JSONArray stale=api.models();
   api.selectApiModel("gpt-4.1");
   api.choose(stale,0);
   if(!api.model().equals("gpt-4.1"))throw new AssertionError("Stale picker selection applied");
   Connections reopened=new Connections(getTargetContext(),file);
   if(!reopened.apiSelected()||!reopened.apiToken().equals(key)||!reopened.model().equals("gpt-4.1")||reopened.models().length()!=2)throw new AssertionError("API config was lost");
   try(InputStream in=new FileInputStream(new File(getTargetContext().getNoBackupFilesDir(),file))){
    if(new String(in.readAllBytes(),"ISO-8859-1").contains(key))throw new AssertionError("API credential stored in clear");
   }
   DirectPlanner planner=new DirectPlanner(getTargetContext(),new UsageMeter(),reopened);
   JSONObject source=new JSONObject().put("vision","nodes");
   JSONObject text=planner.request(source);
   if(text.toString().contains(key)||text.has("reasoning")||!text.getString("model").equals("gpt-4.1")||text.getJSONArray("input").getJSONObject(0).getJSONArray("content").length()!=1)throw new AssertionError("Unexpected API request");
   if(!text.getJSONObject("text").getJSONObject("format").getJSONObject("schema").toString().contains("inspect_screen"))throw new AssertionError("Missing vision request");
   JSONObject vision=planner.request(source.put("vision","image").put("image","cGl4ZWxz"));
   if(vision.getJSONArray("input").getJSONObject(0).getJSONArray("content").length()!=2||vision.getJSONObject("text").getJSONObject("format").getJSONObject("schema").toString().contains("inspect_screen"))throw new AssertionError("Vision request loop");
   long revision=reopened.revision();
   if(!key.equals(reopened.token(revision,true,"gpt-4.1")))throw new AssertionError("Wrong API token");
   reopened.select(false);
   try{reopened.selectApiModel("gpt-4.1");throw new AssertionError("API edit applied to ChatGPT");}catch(IOException expected){}
   if(!reopened.model().equals(previous))throw new AssertionError("API selection changed ChatGPT");
   reopened.select(true);
   try{reopened.token(revision,true,"gpt-4.1");throw new AssertionError("Stale connection accepted");}catch(IOException expected){}
   reopened.choose(reopened.models(),0);
   if(!reopened.model().equals("gpt-4.1-mini"))throw new AssertionError("Picker failed");
   if(text.has("service_tier"))throw new AssertionError("Unexpected paid processing");
   try{reopened.tier(reopened.revision(),"ultrafast");throw new AssertionError("Invalid ultrafast model");}catch(IOException expected){}
   reopened.tier(reopened.revision(),"fast");
   if(!"fast".equals(new DirectPlanner(getTargetContext(),new UsageMeter(),new Connections(getTargetContext(),file)).request(source).getString("service_tier")))throw new AssertionError("Lost fast tier");
   reopened.selectApiModel("gpt-6.2-sol");
   if(!reopened.tier().isEmpty())throw new AssertionError("Paid tier inherited");
   reopened.tier(reopened.revision(),"ultrafast");
   if(!"ultrafast".equals(new DirectPlanner(getTargetContext(),new UsageMeter(),reopened).request(source).getString("service_tier")))throw new AssertionError("Lost ultra tier");
   reopened.select(false);
   if(!reopened.tier().isEmpty())throw new AssertionError("Tier leaked to ChatGPT");
   reopened.select(true);
   reopened.configure(key,"gpt-6.2-sol");
   if(!reopened.tier().isEmpty())throw new AssertionError("Paid tier inherited on key change");
   reopened.forget();
   if(new Connections(getTargetContext(),file).hasKey())throw new AssertionError("Forgotten key recovered");
  }finally{api.store.clear();}
 }
 // Exercise the real list and composer without starting a planner or recording a user run.
 void verifyChat(MainActivity a)throws Exception{
  AgentService previous=AgentService.instance;
  org.json.JSONArray runs=a.sidebar.runs;
  String goal="Check the SHA-256 digest of the latest APK.";
  long now=System.currentTimeMillis();
  org.json.JSONArray events=new org.json.JSONArray()
      .put(new JSONObject().put("kind","action").put("text","Found two builds on the release page."))
      .put(new JSONObject().put("kind","question").put("time",now-120000).put("text","Which build should I verify?"))
      .put(new JSONObject().put("kind","user").put("time",now-60000).put("text","The arm64 build."));
  org.json.JSONArray items=new org.json.JSONArray().put(new JSONObject().put("run","preview").put("started_ms",now).put("goal",goal))
      .put(new JSONObject().put("run","earlier").put("started_ms",now-86400000).put("goal","Compare the release notes."));
  JSONObject next=new JSONObject().put("kind","question").put("time",now).put("text","I found a local copy in Downloads. Should I check that file?");
  try{
   runOnMainSync(()->{
    RetryService s=new RetryService();s.attach(a);s.goal=GoalSettings.goal(a);s.runId="preview";s.runJob=a.book.jobId();
    s.conversation=events;s.runStarted=now;s.paused=true;s.step=5;AgentService.instance=s;
    a.goalControls.refresh();a.sync();a.runPane.runGoal=goal;a.runPane.messages.notifyDataSetChanged();
    a.sidebar.runs=items;a.sidebar.draw();
    if(a.runPane.messages.getCount()!=4||!a.goalControls.instruction.isShown())throw new AssertionError("Incorrect active conversation");
   });
   waitForIdleSync();
   runOnMainSync(()->{
    AgentService s=AgentService.instance;
    s.pending=new AgentService.Question(next.optString("text"));events.put(next);a.goalControls.refresh();a.sync();
    if(a.runPane.messages.getCount()!=5||!a.goalControls.answer.isShown()||a.goalControls.instruction.isShown())throw new AssertionError("Question did not switch composer");
    a.goalControls.answer.setText("Yes, use the copy in Downloads.");
   });
   waitForIdleSync();
   if(preview)android.os.SystemClock.sleep(8000);
   runOnMainSync(()->{
    a.goalControls.answer.setText("0123456789".repeat(200));
    a.settings();a.onBackPressed();
    if(a.goalControls.answer.length()!=2000||a.runPane.messages.getCount()!=5)throw new AssertionError("Settings lost reply or history");
   });
   waitForIdleSync();
   runOnMainSync(()->{
    if(a.goalControls.primary.getHeight()<a.dp(44)||a.runPane.chat.getHeight()<=0)throw new AssertionError("Long answer hid controls or chat");
    a.goalControls.answer.requestFocus();
    int exact=android.view.View.MeasureSpec.EXACTLY;
    for(int height:new int[]{190,360,720}){
     int w=a.dp(360),h=a.dp(height);
     a.runPane.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,exact),android.view.View.MeasureSpec.makeMeasureSpec(h,exact));
     a.runPane.layout(0,0,w,h);
     if(a.runPane.chat.getHeight()<a.dp(36)||a.goalControls.getHeight()>a.runPane.dock.getHeight()+a.dp(2))throw new AssertionError("Composer clipped at "+height+" dp. Controls "+a.goalControls.getHeight()+", dock "+a.runPane.dock.getHeight()+", chat "+a.runPane.chat.getHeight());
    }
    a.runPane.requestLayout();
   });
  }finally{
   runOnMainSync(()->{AgentService.instance=previous;a.sidebar.runs=runs;a.goalControls.refresh();a.newRun();a.sidebar.draw();});
  }
 }
 void verifyLayout(MainActivity a){
  WorkspaceLayout layout=new WorkspaceLayout(a);
  int exact=android.view.View.MeasureSpec.EXACTLY;
  int height=android.view.View.MeasureSpec.makeMeasureSpec(a.dp(600),exact);
  layout.measure(android.view.View.MeasureSpec.makeMeasureSpec(a.dp(360),exact),height);
  layout.layout(0,0,a.dp(360),a.dp(600));
  if(layout.wide||layout.sidebar.isShown()||layout.content.getWidth()!=a.dp(360))throw new AssertionError("Compact content size");
  for(int direction:new int[]{1,-1}){
   long time=android.os.SystemClock.uptimeMillis();
   for(int i=0;i<5;i++){
    int x=direction==1?36+i*55:256-i*55;
    android.view.MotionEvent event=android.view.MotionEvent.obtain(time,time+60*i,i==0?0:i==4?1:2,a.dp(x),a.dp(320),0);
    layout.dispatchTouchEvent(event);event.recycle();
   }
   if(layout.open()!=(direction==1))throw new AssertionError("Drawer gesture ignored");
  }
  layout.measure(android.view.View.MeasureSpec.makeMeasureSpec(a.dp(840),exact),height);
  layout.layout(0,0,a.dp(840),a.dp(600));
  if(!layout.wide||layout.sidebar.getRight()!=layout.content.getLeft()||layout.content.getWidth()<a.dp(400))throw new AssertionError("Split view overlap");
  a.settings();
  if(!a.inSettings||!a.settingsPage.isShown()||a.runPane.isShown())throw new AssertionError("Settings mixed with conversation");
  a.onBackPressed();
  if(a.inSettings||!a.runPane.isShown())throw new AssertionError("Settings back navigation");
  a.onNewIntent(new android.content.Intent(Updates.OPEN));
  if(!a.inSettings||!a.updateControls.isShown())throw new AssertionError("Update notice did not open settings");
  a.onBackPressed();
 }
 void verifyReply(MainActivity activity){
  AgentService previous=AgentService.instance;
  RetryService service=new RetryService();service.attach(getTargetContext());service.running=true;service.goal=GoalSettings.goal(getTargetContext());service.step=9;
  AgentService.instance=service;
  try{
   GoalControls main=activity.goalControls,overlay=new GoalControls(activity,true,()->{});
   service.executeNow(new JSONObject().put("type","ask_user").put("text","What should I add?").put("reason","Need addend"),service.generation);
   main.refresh();overlay.refresh();
   if(!service.paused||service.pending==null||main.primary.isEnabled()||service.running||!main.question.getText().equals(overlay.question.getText()))throw new AssertionError("Missing pending question");
   activity.sidebar.refresh();
   if(!activity.sidebar.locked||overlay.workspace.jobs.isEnabled())throw new AssertionError("Pending question allowed a workspace switch");
   try{WorkspaceBook.get(activity).choose(false,0,null);throw new AssertionError("Service allowed a workspace switch while paused");}
   catch(java.io.IOException expected){}
   AgentService.Question first=service.pending;
   service.resumeGoal();if(service.running)throw new AssertionError("Resumed without an answer");
   main.saveAnswer.setChecked(false);main.answer.setText("5");overlay.refresh();
   if(overlay.saveAnswer.isChecked())throw new AssertionError("Answer memory setting did not sync");
   if(!overlay.answer.getText().toString().equals("5"))throw new AssertionError("Reply drafts differ");
   overlay.activate();service.answer(first);
   if(service.pending!=null||!service.running||service.step!=9||service.history.length()!=2||!service.history.getJSONObject(1).getString("text").equals("5"))throw new AssertionError("Answer lost or repeated");
   service.ask("Next?");service.answer(first);if(service.running)throw new AssertionError("Stale answer accepted");
   AgentService.Question second=service.pending;second.draft="cancel";
   service.stopGoal("Test");service.answer(second);
   if(service.running||service.pending!=null||service.history.length()!=2)throw new AssertionError("Stopped answer delivered");
   CaptureService capture=new CaptureService();capture.attach(getTargetContext());capture.running=true;capture.generation=7;
   capture.capture(7);
   if(capture.requests!=1||!capture.mode.equals("unavailable")||capture.history.length()!=0)throw new AssertionError("Screenshot failure did not fall back to nodes");
   capture.mode="";capture.secret=true;capture.wantImage=true;capture.capture(7);
   if(capture.requests!=1||!capture.mode.equals("unavailable")||capture.data.contains("private text"))throw new AssertionError("Exposed password field");
   capture.secret=false;capture.empty=true;capture.capture(7);
   if(!capture.paused||capture.running||capture.requests!=2)throw new AssertionError("Empty screen did not pause");
  }catch(Exception e){throw new AssertionError(e);}
  finally{service.handler.removeCallbacksAndMessages(null);AgentService.instance=previous;activity.goalControls.refresh();}
 }
 static final class CaptureService extends RetryService {
  int requests;boolean secret,empty;String mode="",data="";
  @Override public android.view.accessibility.AccessibilityNodeInfo getRootInActiveWindow(){
   if(empty)return null;
   android.view.accessibility.AccessibilityNodeInfo node=android.view.accessibility.AccessibilityNodeInfo.obtain();
   node.setVisibleToUser(true);node.setPassword(secret);node.setText("private text");return node;
  }
  @Override public void takeScreenshot(int display,java.util.concurrent.Executor executor,TakeScreenshotCallback callback){
   requests++;callback.onFailure(ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR);
  }
  @Override void submitObservation(JSONObject request,int id,String vision){
   if(empty){super.submitObservation(request,id,vision);return;}
   mode=vision;data=request.toString();
  }
 }
 static class RetryService extends AgentService {
  int observations;
  void attach(android.content.Context context){attachBaseContext(context);}
  @Override void observe(int id){if(running&&generation==id)observations++;}
  @Override void log(String message){}
 }

 static JSONObject actionFields(JSONObject schema,String type)throws Exception{
  org.json.JSONArray choices=schema.getJSONObject("properties").getJSONObject("action").getJSONArray("anyOf");
  for(int i=0;i<choices.length();i++){
   JSONObject fields=choices.getJSONObject(i).getJSONObject("properties");
   org.json.JSONArray types=fields.getJSONObject("type").getJSONArray("enum");
   for(int j=0;j<types.length();j++)if(types.getString(j).equals(type))return fields;
  }
  return null;
 }
 static void schemaContract(JSONObject schema)throws Exception{
  org.json.JSONArray choices=schema.optJSONArray("anyOf");
  if(choices!=null)for(int i=0;i<choices.length();i++)schemaContract(choices.getJSONObject(i));
  JSONObject properties=schema.optJSONObject("properties");if(properties!=null){java.util.Set<String> keys=new java.util.HashSet<>();java.util.Iterator<String> names=properties.keys();while(names.hasNext())keys.add(names.next());org.json.JSONArray required=schema.getJSONArray("required");java.util.Set<String> fields=new java.util.HashSet<>();for(int i=0;i<required.length();i++)fields.add(required.getString(i));if(!keys.equals(fields)||schema.getBoolean("additionalProperties"))throw new AssertionError("Invalid strict object schema");for(String name:keys)schemaContract(properties.getJSONObject(name));}
  JSONObject items=schema.optJSONObject("items");if(items!=null)schemaContract(items);
 }
 static final class ControlService extends AgentService {
  int starts,pauses,resumes,continues,stops;
  void attach(android.content.Context context){attachBaseContext(context);}
  @Override public void startGoal(String value){starts++;goal=value;running=true;paused=false;limitReached=false;}
  @Override public void pauseGoal(String reason){pauses++;running=false;paused=true;}
  @Override public void resumeGoal(){resumes++;running=true;paused=false;}
  @Override public void continueGoal(){continues++;running=true;paused=false;limitReached=false;}
  @Override public void stopGoal(String reason){stops++;running=false;paused=false;limitReached=false;}
 }

}
