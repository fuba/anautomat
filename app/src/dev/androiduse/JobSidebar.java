package dev.androiduse;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.view.*;
import android.widget.*;
import org.json.*;

/** Job selection changes the draft. Reading a run never starts it. */
final class JobSidebar {
 final MainActivity a;
 final WorkspaceBook book;
 final LinearLayout tree;
 final ScrollView scroll;
 final ImageButton dismiss;
 final TextView settings;
 JSONArray runs=new JSONArray();
 String loadedJob="",selected="";
 int limit=12,epoch;
 long revision=-1,runVersion=-1;
 boolean locked,expanded;
 JobSidebar(MainActivity a){
  this.a=a;book=a.book;
  LinearLayout panel=a.shell.sidebar;
  LinearLayout top=row();
  ImageView mark=Ui.darkMark(a,38);
  top.addView(mark);TextView title=Ui.single(a,"anautomat",19,Ui.TEXT,true);title.setPadding(dp(11),0,0,0);
  top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  dismiss=Ui.nav(a,"panel","hide_sidebar",()->a.shell.show(false));top.addView(dismiss);
  top.setPadding(dp(18),0,dp(6),0);panel.addView(top,new LinearLayout.LayoutParams(-1,dp(66)));
  scroll=new ScrollView(a);scroll.setVerticalScrollBarEnabled(false);
  tree=Ui.column(a);tree.setPadding(dp(12),0,dp(12),dp(18));scroll.addView(tree);
  panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  panel.addView(Ui.line(a));
  settings=option("settings",t("settings"),false,a::settings);
  settings.setPadding(dp(22),0,dp(16),0);
  panel.addView(settings,new LinearLayout.LayoutParams(-1,dp(56)));
 }
 int dp(int n){return Ui.dp(a,n);}
 String t(String key){return I18n.text(a,key);}
 LinearLayout row(){LinearLayout v=new LinearLayout(a);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
 TextView option(String icon,String text,boolean selected,Runnable task){
  TextView v=Ui.single(a,text,15,selected?Ui.TEXT:Ui.ACCENT,selected);
  v.setGravity(Gravity.CENTER_VERTICAL);v.setPadding(dp(12),0,dp(10),0);
  android.graphics.drawable.Drawable drawable=a.getDrawable(a.getResources().getIdentifier("ic_nav_"+icon,"drawable",a.getPackageName())).mutate();
  drawable.setBounds(0,0,dp(19),dp(19));drawable.setTint(selected?Ui.TEXT:Ui.MUTED);
  v.setCompoundDrawables(drawable,null,null,null);v.setCompoundDrawablePadding(dp(10));
  v.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x13000000),
      Ui.shape(a,selected?0xffe6e6e3:0x00000000,12,false),null));
  v.setSelected(selected);v.setOnClickListener(x->task.run());return v;
 }
 void refresh(){
  dismiss.setVisibility(a.shell.wide?View.GONE:View.VISIBLE);
  String job=book.jobId();LogArchive store=LogArchive.get(a);
  boolean busy=WorkspaceBook.locked();
  boolean switching=!job.equals(loadedJob);
  boolean redraw=switching||revision!=book.revision||locked!=busy||!selected.equals(a.viewed);
  revision=book.revision;locked=busy;selected=a.viewed;
  if(switching){
   loadedJob=job;limit=12;runs=new JSONArray();scroll.scrollTo(0,0);expanded=false;
  }
  if(switching||runVersion!=store.runsRevision){
   runVersion=store.runsRevision;
   int id=++epoch,count=limit;
   store.writer.execute(()->{
    try{
     JSONArray list=store.journal.runsFor(job,count+1);
     a.handler.post(()->{
      if(a.isDestroyed()||epoch!=id||!job.equals(book.jobId()))return;
      runs=list;draw();a.runPane.recent(list);
     });
    }catch(Exception e){a.handler.post(()->{if(!a.isDestroyed()&&epoch==id)a.error("archive_read_failed");});}
   });
  }
  if(redraw)draw();
 }
 void action(LinearLayout parent,View item,boolean enabled){
  item.setEnabled(enabled);item.setAlpha(enabled?1f:.45f);parent.addView(item,new LinearLayout.LayoutParams(-1,dp(48)));
 }
 void section(String label,boolean job){
  LinearLayout title=row();TextView name=Ui.single(a,t(label),13,Ui.MUTED,true);
  name.setPadding(dp(12),0,0,0);title.addView(name,new LinearLayout.LayoutParams(0,-2,1));
  ImageButton add=Ui.nav(a,"add",job?"new_job":"new_workspace",()->create(job));add.setEnabled(!locked);add.setAlpha(locked?.3f:1);
  title.addView(add);tree.addView(title);
 }
 void draw(){
  tree.removeAllViews();section("workspace_label",false);
  TextView workspace=option("folder",book.name(false),true,()->{expanded=!expanded;draw();});
  android.graphics.drawable.Drawable arrow=Ui.glyph(a,expanded?"down":"next",Ui.MUTED,18).getDrawable();
  arrow.setBounds(0,0,dp(18),dp(18));
  if(book.names(false).length>1)workspace.setCompoundDrawables(workspace.getCompoundDrawables()[0],null,arrow,null);
  if(book.names(false).length==1)workspace.setOnClickListener(v->create(false));
  action(tree,workspace,!locked);
  if(expanded&&!locked){
   String[] names=book.names(false);
   for(int i=0;i<names.length;i++)if(i!=book.index()){
    int index=i;action(tree,option("folder",names[i],false,()->choose(false,index,null)),true);
   }
  }
  action(tree,option("memory",t("workspace_memory"),false,a::memory),!locked);
  Ui.gap(tree,6);tree.addView(Ui.line(a));section("jobs_label",true);
  String[] names=book.names(true);
  for(int i=0;i<names.length;i++){
   boolean active=i==book.jobIndex();int index=i;
   action(tree,option(active?"down":"next",names[i],false,()->choose(true,index,null)),!locked||active);
   if(!active)continue;
   LinearLayout nested=Ui.column(a);nested.setPadding(dp(16),0,0,0);tree.addView(nested);
   if(!locked)action(nested,option("add",t("new_run"),selected.isEmpty(),a::newRun),true);
   for(int j=0;j<Math.min(runs.length(),limit);j++){
    JSONObject item=runs.optJSONObject(j);String run=item.optString("run");
    boolean live=locked&&run.equals(a.liveId());
    String stamp=a.runPane.stamp(item.optLong("started_ms"),false);
    TextView child=option(live?"chat":"run",live?t("current_run"):stamp,run.equals(selected),()->a.openRun(item));
    child.setSingleLine(false);child.setMaxLines(2);child.setTextSize(13);
    String desc=item.optString("goal").replaceAll("\\s+"," ");
    android.text.SpannableString caption=new android.text.SpannableString(child.getText()+"\n"+desc);
    int split=child.length()+1;
    caption.setSpan(new android.text.style.ForegroundColorSpan(Ui.MUTED),split,caption.length(),0);
    child.setText(caption);child.setEnabled(!locked||live);child.setAlpha(child.isEnabled()?1:.5f);
    nested.addView(child,new LinearLayout.LayoutParams(-1,dp(58)));
   }
   if(runs.length()>limit)action(nested,option("down",t("more_runs"),false,()->{limit+=20;runVersion=-1;refresh();}),true);
  }
 }
 void choose(boolean job,int index,String name){
  if(WorkspaceBook.locked()){
   if(job&&index==book.jobIndex()&&name==null){a.showRun();a.shell.show(false);}
   return;
  }
  if(revision!=book.revision)return;
  try{
   if(job&&index==book.jobIndex()&&name==null){
    a.showRun();a.shell.show(false);return;
   }
   book.choose(job,index,name);expanded=false;
   a.resetSelection();refresh();
   if(job)a.shell.show(false);
  }catch(Exception e){a.error("workspace_name_error");}
 }
 void create(boolean job){
  if(WorkspaceBook.locked())return;
  String id=book.id();EditText field=Ui.input(a,"");field.setHint(t(job?"new_job":"new_workspace"));
  field.setSingleLine(true);field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
  FrameLayout frame=new FrameLayout(a);frame.setPadding(dp(20),dp(12),dp(20),0);frame.addView(field);
  new AlertDialog.Builder(a).setTitle(field.getHint()).setView(frame).setNegativeButton(android.R.string.cancel,null)
      .setPositiveButton(android.R.string.ok,(d,k)->{if(id.equals(book.id()))choose(job,-1,field.getText().toString());}).show();
 }
}
