package dev.androiduse;

import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import org.json.*;

/** Reading a saved conversation is separate from editing the reusable job. */
final class RunPane extends LinearLayout {
 final MainActivity a;
 final TextView title,subtitle,activity,meta;
 final ImageButton menu,details,add;
 final LinearLayout top,body,empty,footer;
 final ListView chat;
 final Messages messages=new Messages();
 final Button setup,again;
 final ScrollView dock;
 final GoalControls controls;
 String runGoal="",lastRun="";
 JSONArray events=new JSONArray();
 long started;
 int epoch,shown=-1;
 boolean viewing,compact,scrolling;
 RunPane(MainActivity host){
  super(host);a=host;setOrientation(VERTICAL);setBackgroundColor(Ui.SURFACE);
  controls=a.goalControls;
  top=new LinearLayout(a);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(6),0,dp(6),0);
  menu=Ui.nav(a,"panel","show_sidebar",()->a.shell.show(true));top.addView(menu);
  LinearLayout heading=Ui.column(a);heading.setPadding(dp(8),0,dp(4),0);
  title=Ui.single(a,"",17,Ui.TEXT,true);subtitle=Ui.single(a,"",12,Ui.MUTED,false);
  heading.addView(title);heading.addView(subtitle);top.addView(heading,new LayoutParams(0,-2,1));
  details=Ui.nav(a,"log","run_details",this::details);top.addView(details);
  add=Ui.nav(a,"add","new_run",a::newRun);top.addView(add);
  top.addView(Ui.nav(a,"settings","settings",a::settings));
  addView(top,new LayoutParams(-1,dp(60)));addView(Ui.line(a));
  body=Ui.column(a);body.setGravity(Gravity.CENTER_HORIZONTAL);
  addView(body,new LayoutParams(-1,0,1));
  empty=Ui.column(a);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(18),dp(6),dp(18),dp(8));
  body.addView(empty,new LayoutParams(-1,0,1));
  chat=new ListView(a);chat.setDivider(null);chat.setSelector(android.R.color.transparent);
  chat.setPadding(dp(18),dp(12),dp(18),dp(10));chat.setClipToPadding(false);
  chat.setAdapter(messages);
  chat.setOnScrollListener(new AbsListView.OnScrollListener(){
   public void onScrollStateChanged(AbsListView view,int state){scrolling=state!=SCROLL_STATE_IDLE;}
   public void onScroll(AbsListView view,int first,int visible,int count){}
  });
  body.addView(chat,new LayoutParams(-1,0,1));
  footer=Ui.column(a);footer.setPadding(dp(14),dp(4),dp(14),dp(10));
  activity=Ui.text(a,"",13,Ui.MUTED,false);activity.setMaxLines(2);activity.setEllipsize(android.text.TextUtils.TruncateAt.END);
  activity.setPadding(dp(8),0,dp(8),dp(6));footer.addView(activity);
  setup=Ui.button(a,t("open_settings"),false,a::settings);footer.addView(setup);
  again=Ui.button(a,t("run_again"),false,()->{
   if(WorkspaceBook.locked())return;
   String copy=runGoal;a.newRun();controls.goal.setText(copy);controls.goal.setSelection(copy.length());
  });
  footer.addView(again,new LayoutParams(-1,dp(48)));
  meta=Ui.single(a,"GOAL",11,Ui.MUTED,true);meta.setPadding(dp(8),0,dp(8),dp(6));footer.addView(meta);
  dock=new ScrollView(a){
   @Override protected void onMeasure(int w,int h){
    int cap=Math.min(MeasureSpec.getSize(h),dp(136));
    super.onMeasure(w,compact?MeasureSpec.makeMeasureSpec(cap,MeasureSpec.AT_MOST):h);
   }
  };
  dock.addView(controls);
  footer.addView(dock,new LayoutParams(-1,-2));
  body.addView(footer,new LayoutParams(-1,-2));
  reset();
 }
 int dp(int n){return Ui.dp(a,n);}
 String t(String key){return I18n.text(a,key);}
 @Override protected void onMeasure(int w,int h){
  int width=MeasureSpec.getSize(w),height=MeasureSpec.getSize(h);
  boolean small=height<dp(400);
  if(small!=compact){compact=small;controls.goal.setMaxLines(small?1:3);controls.answer.setMaxLines(small?1:3);controls.instruction.setMaxLines(small?1:3);}
  int pad=Math.max(0,(width-dp(800))/2);
  body.setPadding(pad,0,pad,0);
  // A short window can be the space left over a landscape keyboard.
  boolean tiny=height<dp(240)&&controls.hasFocus();
  top.setVisibility(tiny?GONE:VISIBLE);
  if(small){meta.setVisibility(GONE);activity.setVisibility(GONE);}
  if(tiny)setup.setVisibility(GONE);
  super.onMeasure(w,h);
 }
 void recent(JSONArray list){
  empty.removeAllViews();
  if(list.length()==0){
   empty.addView(Ui.darkMark(a,68));
  }else{
   ScrollView scroll=new ScrollView(a);LinearLayout rows=Ui.column(a);
   Ui.label(rows,t("run_history"));
   for(int i=0;i<Math.min(4,list.length());i++){
    JSONObject item=list.optJSONObject(i);
    LinearLayout line=new LinearLayout(a);line.setGravity(Gravity.CENTER_VERTICAL);
    line.addView(Ui.glyph(a,"run",Ui.MUTED,20));LinearLayout labels=Ui.column(a);
    labels.setPadding(dp(12),0,dp(12),0);
    labels.addView(Ui.single(a,item.optString("goal"),15,Ui.TEXT,true));
    labels.addView(Ui.single(a,stamp(item.optLong("started_ms"),true),12,Ui.MUTED,false));
    line.addView(labels,new LayoutParams(0,-2,1));line.addView(Ui.glyph(a,"next",Ui.MUTED,18));
    line.setOnClickListener(v->a.openRun(item));rows.addView(line,new LayoutParams(-1,dp(64)));rows.addView(Ui.line(a));
   }
   scroll.addView(rows);empty.addView(scroll,new LayoutParams(-1,-2));
  }
 }
 String clock(long time){return android.text.format.DateFormat.getTimeFormat(a).format(new java.util.Date(time));}
 String stamp(long time,boolean year){
  java.util.Locale locale=getResources().getConfiguration().getLocales().get(0);
  String pattern=android.text.format.DateFormat.getBestDateTimePattern(locale,year?"yMMMd":"MMMd");
  return new java.text.SimpleDateFormat(pattern,locale).format(new java.util.Date(time))+"  ·  "+clock(time);
 }
 void reset(){
  epoch++;shown=-1;viewing=false;a.viewed="";events=new JSONArray();runGoal="";
  subtitle.setText(a.book.name(false));messages.notifyDataSetChanged();
 }
 void open(JSONObject item){
  String id=item.optString("run");
  if(id.isEmpty()||WorkspaceBook.locked()&&!id.equals(a.liveId()))return;
  if(id.equals(a.liveId())){live(AgentService.instance);refresh();return;}
  reset();viewing=true;a.viewed=id;lastRun=a.liveId();started=item.optLong("started_ms");subtitle.setText(stamp(started,true));
  int token=epoch;LogArchive store=LogArchive.get(a);
  store.writer.execute(()->{
   try{
    JSONObject data=store.journal.record(id);
    a.handler.post(()->{
     if(token!=epoch||a.isDestroyed()||store!=LogArchive.get(a))return;
     shown=-1;runGoal=data.optString("goal");events=data.optJSONArray("chat");
     if(events==null)events=new JSONArray();
     if(events.length()==0&&!data.optString("log").isEmpty())try{
      events.put(new JSONObject().put("kind","legacy").put("text",WorkspaceJournal.shorten(data.optString("log"),12000)));
     }catch(JSONException ignored){}
     refresh();chat.setSelection(0);
    });
   }catch(Exception e){a.handler.post(()->{if(token==epoch&&!a.isDestroyed()){reset();a.error("archive_read_failed");}});}
  });
 }
 void live(AgentService service){
  epoch++;viewing=false;lastRun=a.viewed=service.runId;
  runGoal=service.goal;events=service.conversation;started=service.runStarted;shown=-1;
 }
 void refresh(){
  AgentService service=AgentService.instance;
  boolean active=WorkspaceBook.locked();
  String id=a.liveId();
  if(!id.isEmpty()&&(!lastRun.equals(id)||active&&!a.viewed.equals(id)))live(service);
  boolean has=!a.viewed.isEmpty();
  menu.setVisibility(a.shell.wide?GONE:VISIBLE);
  title.setText(a.book.name(true));
  if(!viewing)subtitle.setText(a.book.name(false)+(active?"  ·  "+t("current_run"):has?"  ·  "+stamp(started,true):""));
  add.setVisibility(!active&&has?VISIBLE:GONE);
  details.setVisibility(has?VISIBLE:GONE);
  chat.setVisibility(has?VISIBLE:GONE);empty.setVisibility(has?GONE:VISIBLE);
  if(has&&shown!=events.length()){
   boolean tail=shown<0||(!scrolling&&!chat.canScrollList(1));
   shown=events.length();messages.notifyDataSetChanged();
   if(!viewing&&tail)chat.setSelection(Math.max(0,messages.getCount()-1));
  }
  Connections config=Connections.get(a);
  boolean needs=service==null||!config.connected()||config.model().isEmpty();
  setup.setVisibility(!has&&needs&&top.getVisibility()==VISIBLE?VISIBLE:GONE);
  boolean reading=has&&!active;
  again.setVisibility(reading?VISIBLE:GONE);again.setEnabled(!runGoal.isEmpty());
  dock.setVisibility(reading?GONE:VISIBLE);
  meta.setVisibility(!has&&!compact?VISIBLE:GONE);
  String progress=active&&service.pending==null?AgentService.liveText:"";
  if(LogArchive.get(a).journalFailed)progress=t("log_save_failed");
  activity.setText(progress);activity.setVisibility(!compact&&!progress.isEmpty()?VISIBLE:GONE);
 }
 void details(){
  String id=a.viewed;if(id.isEmpty())return;
  int token=epoch;LogArchive store=LogArchive.get(a);
  store.writer.execute(()->{
   try{
    JSONObject data=store.journal.record(id);
    a.handler.post(()->{
     if(token!=epoch||a.isDestroyed()||!id.equals(a.viewed))return;
     LinearLayout page=Ui.column(a);page.setPadding(dp(18),dp(10),dp(18),dp(16));
     AgentService service=AgentService.instance;
     if(id.equals(a.liveId())&&!service.usage().isEmpty())page.addView(Ui.text(a,service.usage(),13,Ui.MUTED,false));
     JSONArray steps=data.optJSONArray("code_steps");
     for(int i=0;steps!=null&&i<steps.length();i++){
      int step=steps.optInt(i);
      a.button(page,"Starlark  ·  "+step,()->source(store,id,step));
     }
     page.addView(code(data.optString("log")));
     a.sheet(t("run_log"),page);
    });
   }catch(Exception e){a.handler.post(()->{if(token==epoch&&!a.isDestroyed())a.error("archive_read_failed");});}
  });
 }
 void source(LogArchive store,String id,int step){
  store.writer.execute(()->{
   try{
    JSONObject action=new JSONObject().put("type","read_code").put("reason","View source").put("run",id).put("step",step);
    String source=store.journal.lookup(action).getString("code");
    a.handler.post(()->{if(id.equals(a.viewed)&&!a.isDestroyed())a.sheet("Starlark  ·  "+step,code(source));});
   }catch(Exception e){a.handler.post(()->{if(!a.isDestroyed())a.error("archive_read_failed");});}
  });
 }
 TextView code(String text){
  TextView v=Ui.text(a,text,13,Ui.TEXT,false);v.setPadding(dp(12),dp(12),dp(12),dp(12));
  v.setTypeface(Typeface.MONOSPACE);v.setTextIsSelectable(true);return v;
 }
 final class Messages extends BaseAdapter {
  public int getCount(){return runGoal.isEmpty()||shown<0?0:shown+1;}
  public JSONObject getItem(int i){return i==0?null:events.optJSONObject(i-1);}
  public long getItemId(int i){return i;}
  public View getView(int i,View recycled,ViewGroup parent){
   JSONObject event=getItem(i);
   String kind=i==0?"user":event.optString("kind"),value=i==0?runGoal:event.optString("text");
   boolean user=kind.equals("user")||kind.equals("instruction")||kind.equals("private");
   LinearLayout row=new LinearLayout(a);row.setGravity(user?Gravity.END:Gravity.START);row.setPadding(0,dp(6),0,dp(6));
   boolean action=kind.equals("action")||kind.equals("status");
   if(!user){
    if(action){
     ImageView glyph=Ui.glyph(a,"next",Ui.MUTED,18);row.addView(glyph);
    }else{
     row.addView(Ui.darkMark(a,30));
    }
   }
   LinearLayout group=Ui.column(a);group.setGravity(user?Gravity.END:Gravity.START);
   group.setPadding(user?dp(36):dp(8),0,user?0:dp(14),0);
   TextView text=Ui.text(a,value,action?14:16,user?0xffffffff:action?Ui.MUTED:Ui.TEXT,false);
   text.setTextIsSelectable(true);
   if(user||!action){
    text.setPadding(dp(14),dp(10),dp(14),dp(10));text.setBackground(Ui.shape(a,user?Ui.ACCENT:Ui.FIELD,17,false));
   }
   group.addView(text,new LayoutParams(-2,-2));
   if(!action&&i>0&&event.has("time")){
    TextView time=Ui.single(a,clock(event.optLong("time")),11,Ui.MUTED,false);
    time.setPadding(dp(6),dp(3),dp(6),0);group.addView(time);
   }
   row.addView(group,new LayoutParams(-2,-2));return row;
  }
 }
}
