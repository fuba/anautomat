package dev.androiduse;

import android.app.Activity;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import android.view.*;
import org.json.*;

public class MainActivity extends Activity {
 WorkspaceLayout shell;
 WorkspaceBook book;
 RunPane runPane;
 JobSidebar sidebar;
 String viewed="",selectedJob="";
 LinearLayout settingsPage;
 ScrollView settingsScroll;
 android.app.AlertDialog memorySheet;
 boolean inSettings;
 private Runnable releaseBack;
 private void syncBack(){
  if(Build.VERSION.SDK_INT<33)return;
  boolean intercept=shell.open()||inSettings||!viewed.isEmpty()&&!WorkspaceBook.locked();
  if(intercept&&releaseBack==null){
   android.window.OnBackInvokedCallback callback=this::onBackPressed;
   getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
   releaseBack=()->getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(callback);
  }else if(!intercept&&releaseBack!=null){releaseBack.run();releaseBack=null;}
 }
 UpdateControls updateControls;TextView status,archiveStatus;EditText goal;ConnectionCard connection;GoalControls goalControls;ChatGptAuth auth;Handler handler=new Handler();RunLog displayedLog;long logRevision=-1;ScrollView logScroll;
 Runnable refresh=new Runnable(){public void run(){connection.refresh();sync();if(inSettings)refreshSettings();handler.postDelayed(this,450);}};
 void refreshSettings(){LogArchive archive=LogArchive.get(MainActivity.this);archiveStatus.setText(archive.journalFailed?I18n.text(MainActivity.this,"log_save_failed"):archive.folder().isEmpty()?I18n.text(MainActivity.this,"export_off"):archive.folderLabel().replaceFirst("^primary:","")+(archive.status.isEmpty()?"":"\n"+archive.status));RunLog current=RunLog.get(MainActivity.this);if(displayedLog!=current){displayedLog=current;logRevision=-1;}
  RunLog.Snapshot history=current.snapshotIfChanged(logRevision);
  if(history!=null){
   boolean bottom=logRevision<0||!logScroll.canScrollVertically(1);
   int position=logScroll.getScrollY();
   status.setText(history.text);logRevision=history.revision;
   if(bottom)logScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
    public boolean onPreDraw(){
     logScroll.getViewTreeObserver().removeOnPreDrawListener(this);
     if(position==logScroll.getScrollY())logScroll.scrollTo(0,status.getHeight());
     return true;
    }
   });
  }updateControls.refresh();}
 public void onCreate(Bundle state){super.onCreate(state);auth=ChatGptAuth.get(this);
  getWindow().setDecorFitsSystemWindows(false);
  getWindow().setStatusBarColor(Ui.SURFACE);getWindow().setNavigationBarColor(Ui.SURFACE);
  int bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
  getWindow().getDecorView();
  getWindow().getInsetsController().setSystemBarsAppearance(bars,bars);
  book=WorkspaceBook.get(this);selectedJob=book.jobId();
  shell=new WorkspaceLayout(this);
  goalControls=new GoalControls(this,false,()->{});goal=goalControls.goal;
  runPane=new RunPane(this);shell.content.addView(runPane);
  sidebar=new JobSidebar(this);shell.changed=this::sync;
  buildSettings();setContentView(shell);
  if(!LogArchive.get(this).folder().isEmpty())LogArchive.get(this).saveCurrent();
  if(state!=null&&selectedJob.equals(state.getString("job"))){
   String saved=state.getString("run","");
   if(saved.isEmpty()&&!WorkspaceBook.locked())runPane.lastRun=liveId();
   if(!saved.isEmpty()&&!WorkspaceBook.locked()&&!saved.equals(liveId())){
    try{openRun(new JSONObject().put("run",saved).put("started_ms",state.getLong("time")));}catch(JSONException ignored){}
   }
   if(state.getBoolean("settings"))settings();
  }
  sync();
  if(state==null)openUpdateNotice(getIntent());
 }
 @Override protected void onNewIntent(Intent intent){
  super.onNewIntent(intent);openUpdateNotice(intent);
 }
 private void openUpdateNotice(Intent intent){
  if(!Updates.OPEN.equals(intent.getAction()))return;
  settings();
  // Scroll after the settings page has been measured, on cold and warm launches.
  settingsScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
   public boolean onPreDraw(){
    settingsScroll.getViewTreeObserver().removeOnPreDrawListener(this);
    if(inSettings)settingsScroll.scrollTo(0,Math.max(0,((View)updateControls.getParent()).getTop()-dp(14)));
    return true;
   }
  });
 }
 String t(String key){return I18n.text(this,key);}
 int dp(int n){return Ui.dp(this,n);}
 void error(String key){Toast.makeText(this,t(key),Toast.LENGTH_LONG).show();}
 String liveId(){
  AgentService service=AgentService.instance;
  return service!=null&&book.jobId().equals(service.runJob)?service.runId:"";
 }
 void sync(){
  if(!selectedJob.equals(book.jobId()))resetSelection();
  if(WorkspaceBook.locked()&&memorySheet!=null)memorySheet.dismiss();
  runPane.refresh();sidebar.refresh();syncBack();
 }
 void resetSelection(){
  if(memorySheet!=null)memorySheet.dismiss();
  if(!selectedJob.equals(book.jobId()))runPane.recent(new JSONArray());
  selectedJob=book.jobId();runPane.reset();runPane.lastRun="";
  showRun();runPane.refresh();
 }
 void showRun(){
  inSettings=false;settingsPage.setVisibility(View.GONE);runPane.setVisibility(View.VISIBLE);
  shell.hideKeyboard();syncBack();
 }
 void openRun(JSONObject item){
  showRun();shell.show(false);runPane.open(item);sync();
 }
 void newRun(){
  if(WorkspaceBook.locked())return;
  showRun();shell.show(false);runPane.reset();runPane.lastRun=liveId();sync();
 }
 void settings(){
  shell.hideKeyboard();shell.show(false);inSettings=true;
  runPane.setVisibility(View.GONE);settingsPage.setVisibility(View.VISIBLE);refreshSettings();syncBack();
 }
 void memory(){
  if(WorkspaceBook.locked())return;
  shell.show(false);WorkspacePicker picker=new WorkspacePicker(this);
  picker.memory();
  LinearLayout content=picker.panel;picker.removeView(content);
  content.setPadding(dp(20),dp(4),dp(20),dp(24));
  memorySheet=sheet(book.name(false),content);picker.onClose=memorySheet::dismiss;
  memorySheet.setOnDismissListener(d->memorySheet=null);
 }
 android.app.AlertDialog sheet(String title,View view){
  ScrollView scroll=new ScrollView(this);scroll.addView(view);
  return new android.app.AlertDialog.Builder(this).setTitle(title).setView(scroll).show();
 }
 @Override protected void onSaveInstanceState(Bundle state){
  super.onSaveInstanceState(state);state.putBoolean("settings",inSettings);state.putString("job",selectedJob);state.putString("run",viewed);
  state.putLong("time",runPane.started);
 }
 @Override public void onBackPressed(){
  if(shell.open())shell.show(false);
  else if(inSettings)showRun();
  else if(!viewed.isEmpty()&&!WorkspaceBook.locked())newRun();
  else super.onBackPressed();
 }
 void buildSettings(){
  settingsPage=Ui.column(this);settingsPage.setBackgroundColor(Ui.BG);shell.content.addView(settingsPage);settingsPage.setVisibility(View.GONE);
  LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setBackgroundColor(Ui.SURFACE);
  bar.addView(Ui.nav(this,"back","back_history",this::showRun));bar.addView(Ui.single(this,t("settings"),19,Ui.TEXT,true));
  settingsPage.addView(bar,new LinearLayout.LayoutParams(-1,dp(60)));settingsPage.addView(Ui.line(this));
  ScrollView scroll=settingsScroll=new ScrollView(this);settingsPage.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout layout=Ui.column(this);scroll.addView(layout);
  scroll.addOnLayoutChangeListener((v,l,top,r,b,ol,ot,or,ob)->{
   int gutter=Math.max(dp(14),(r-l-dp(660))/2);layout.setPadding(gutter,dp(14),gutter,dp(16));
  });
  connection=new ConnectionCard(this);
  Ui.gap(connection.card,12);connection.card.addView(goalControls.picker);
  Ui.gap(connection.card,12);connection.card.addView(Ui.text(this,t("screen_disclosure"),12,Ui.MUTED,false));
  Ui.block(layout,connection.card);
  LinearLayout settings=Ui.card(this);Ui.label(settings,t("execution_label"));settings.addView(Ui.text(this,t("step_limit"),14,Ui.TEXT,true));Ui.gap(settings,8);settings.addView(GoalSettings.limitInput(this));if(Build.VERSION.SDK_INT>=33){Ui.gap(settings,12);button(settings,I18n.text(this,"app_language"),()->startActivity(new Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS,Uri.parse("package:"+getPackageName()))));}AutomationSettings.add(settings);Ui.gap(settings,12);button(settings,I18n.text(this,"open_source_notices"),()->showNotices());Ui.block(layout,settings);
  LinearLayout live=Ui.card(this);button(live,t("live_title"),()->LiveActivity.open(this));Ui.block(layout,live);
  LinearLayout updateCard=Ui.card(this);updateControls=new UpdateControls(this);updateCard.addView(updateControls);Ui.block(layout,updateCard);
  LinearLayout activity=Ui.card(this);Ui.label(activity,t("storage_label"));status=Ui.text(this,"",12,Ui.TEXT,false);status.setTypeface(android.graphics.Typeface.MONOSPACE);status.setTextIsSelectable(true);status.setIncludeFontPadding(false);status.setLineSpacing(0,1);status.setPadding(Ui.dp(this,12),Ui.dp(this,12),Ui.dp(this,12),Ui.dp(this,12));logScroll=new ScrollView(this);Ui.nestedScroll(logScroll);logScroll.setBackground(Ui.shape(this,Ui.FIELD,12,true));logScroll.addView(status);activity.addView(logScroll,new LinearLayout.LayoutParams(-1,Ui.dp(this,160)));Ui.gap(activity,12);archiveStatus=Ui.text(this,"",12,Ui.MUTED,false);activity.addView(archiveStatus);Ui.gap(activity,10);Ui.row(activity,Ui.button(this,I18n.text(MainActivity.this,"choose_folder"),false,()->chooseLogFolder()),Ui.button(this,I18n.text(MainActivity.this,"workspace_disconnect"),false,()->LogArchive.get(this).disable()));Ui.gap(activity,10);activity.addView(Ui.text(this,I18n.text(this,"workspace_layout"),11,Ui.MUTED,false));Ui.gap(activity,12);button(activity,t("clear_log"),()->RunLog.get(this).clear());Ui.block(layout,activity);
 }
 protected void onDestroy(){if(releaseBack!=null)releaseBack.run();if(memorySheet!=null)memorySheet.dismiss();if(connection!=null&&connection.keyPrompt!=null)connection.keyPrompt.dismiss();super.onDestroy();}
 void showNotices(){try(java.io.InputStream input=getAssets().open("THIRD_PARTY_NOTICES.txt")){java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();byte[] buffer=new byte[4096];int count;while((count=input.read(buffer))!=-1)bytes.write(buffer,0,count);TextView text=Ui.text(this,new String(bytes.toByteArray(),java.nio.charset.StandardCharsets.UTF_8),12,Ui.TEXT,false);text.setTextIsSelectable(true);int padding=Ui.dp(this,20);text.setPadding(padding,padding,padding,padding);ScrollView scroll=new ScrollView(this);scroll.addView(text);new android.app.AlertDialog.Builder(this).setTitle(I18n.text(this,"open_source_notices")).setView(scroll).setPositiveButton(android.R.string.ok,null).show();}catch(java.io.IOException e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}}
 void chooseLogFolder(){Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION|Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);String folder=LogArchive.get(this).folder();if(!folder.isEmpty())intent.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI,Uri.parse(folder));startActivityForResult(intent,42);}
 protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request!=42||result!=RESULT_OK||data==null||data.getData()==null)return;Uri tree=data.getData();try{int flags=data.getFlags()&(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);getContentResolver().takePersistableUriPermission(tree,flags);String label=android.provider.DocumentsContract.getTreeDocumentId(tree);LogArchive.get(this).select(tree,label);}catch(Exception e){Toast.makeText(this,I18n.text(MainActivity.this,"folder_access_failed"),Toast.LENGTH_LONG).show();}}
 void signIn(){Connections.get(this).error="";if(AgentService.instance!=null&&AgentService.instance.running){AgentService.status=I18n.text(MainActivity.this,"stop_before_sign_in");return;}try{if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},9);startForegroundService(new Intent(this,SignInService.class));String url=auth.begin();startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}catch(Exception e){auth.cancel();stopService(new Intent(this,SignInService.class));auth.status=I18n.text(MainActivity.this,"sign_in_start_failed")+ChatGptAuth.safeError(e);}}
 Button button(LinearLayout l,String t,Runnable r){Button b=Ui.button(this,t,false,r);l.addView(b,new LinearLayout.LayoutParams(-1,Ui.dp(this,48)));return b;}
 protected void onResume(){super.onResume();AgentService.appVisible=true;AgentService.markTickerSeen();Updates.get(this).opened();handler.post(refresh);}protected void onPause(){super.onPause();AgentService.appVisible=false;handler.removeCallbacks(refresh);}
}
