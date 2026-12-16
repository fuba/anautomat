package dev.androiduse;

import android.content.Context;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;

/** Inline controls work in the activity and in a tokenless accessibility window. */
final class WorkspacePicker extends LinearLayout {
 final WorkspaceBook book;
 final Button spaces,jobs;
 final LinearLayout panel;
 long revision=-1;
 int open=-1;
 Runnable onClose=()->{};
 WorkspacePicker(Context c){
  super(c);setOrientation(VERTICAL);book=WorkspaceBook.get(c);
  LinearLayout row=new LinearLayout(c);
  spaces=selector(row,false);jobs=selector(row,true);addView(row);
  panel=Ui.column(c);addView(panel);Ui.gap(this,14);
  refresh(WorkspaceBook.locked());
 }
 private String text(String key){return I18n.text(getContext(),key);}
 private Button selector(LinearLayout row,boolean job){
  Context c=getContext();
  LinearLayout group=Ui.column(c);
  group.addView(Ui.text(c,text(job?"job_label":"workspace_label"),11,Ui.MUTED,true));
  Ui.gap(group,5);
  Button button=Ui.button(c,"",false,()->toggle(job));
  button.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);button.setSingleLine(true);
  button.setEllipsize(TextUtils.TruncateAt.END);
  group.addView(button,new LayoutParams(-1,Ui.dp(c,48)));
  LayoutParams layout=new LayoutParams(0,-2,1);
  if(job)layout.leftMargin=Ui.dp(c,8);
  row.addView(group,layout);return button;
 }
 void refresh(boolean active){
  if(revision!=book.revision||active&&open>=0){close();revision=book.revision;}
  spaces.setEnabled(!active&&!book.unavailable);jobs.setEnabled(spaces.isEnabled());
  if(book.unavailable)spaces.setText(text("memory_failed"));
 }
 void close(){
  requestId++;panel.removeAllViews();open=-1;labels();onClose.run();
 }
 private void labels(){
  spaces.setText(book.name(false)+(open==0?"  ▴":"  ▾"));
  jobs.setText(book.name(true)+(open==1?"  ▴":"  ▾"));
  spaces.setContentDescription(text("workspace_label")+"  "+book.name(false));
  jobs.setContentDescription(text("job_label")+"  "+book.name(true));
 }
 private Button button(String title,Runnable action){return Ui.button(getContext(),title,false,action);}
 private void add(Button button){Ui.gap(panel,8);panel.addView(button,new LayoutParams(-1,Ui.dp(getContext(),48)));}
 private void error(String key){Toast.makeText(getContext(),text(key),Toast.LENGTH_LONG).show();}
 private EditText input(String value,String hint,int limit){
  EditText field=Ui.input(getContext(),value);field.setTextSize(15);field.setHint(text(hint));
  field.setSaveEnabled(false);field.setImportantForAutofill(IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
  return field;
 }
 void toggle(boolean job){
  if(WorkspaceBook.locked())return;
  int target=job?1:0;
  if(open==target){close();return;}
  close();open=target;revision=book.revision;labels();
  long version=book.revision;
  String[] names=book.names(job);
  Context c=getContext();
  if(names.length>1){
   LinearLayout list=Ui.column(c);
   for(int i=0;i<names.length;i++){
    int index=i;
    if(index==(job?book.jobIndex():book.index()))continue;
    Button choice=button(names[i],()->select(version,job,index,null));
    choice.setSingleLine(true);choice.setEllipsize(TextUtils.TruncateAt.END);
    choice.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
    list.addView(choice,new LayoutParams(-1,Ui.dp(c,48)));
   }
   ScrollView scroll=new ScrollView(c);scroll.addView(list);
   scroll.setOnTouchListener((v,e)->{v.getParent().requestDisallowInterceptTouchEvent(e.getAction()!=MotionEvent.ACTION_UP&&e.getAction()!=MotionEvent.ACTION_CANCEL);return false;});
   panel.addView(scroll,new LayoutParams(-1,Ui.dp(c,Math.min(3,names.length-1)*48)));
  }
  Ui.gap(panel,8);
  LinearLayout create=new LinearLayout(c);
  EditText title=input("",job?"new_job":"new_workspace",64);title.setSingleLine(true);
  title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  create.addView(title,new LayoutParams(0,Ui.dp(c,50),1));
  Button plus=button("+",()->select(version,job,-1,title.getText().toString()));
  plus.setTextSize(20);plus.setContentDescription(text(job?"new_job":"new_workspace"));
  LayoutParams size=new LayoutParams(Ui.dp(c,50),Ui.dp(c,50));size.leftMargin=Ui.dp(c,6);
  create.addView(plus,size);panel.addView(create);
  if(!job){
   Ui.gap(panel,8);
   Ui.row(panel,button(text("workspace_memory"),this::memory),button(text("run_history"),()->history(0)));
  }
 }
 private void select(long version,boolean job,int i,String name){
  if(version!=book.revision||WorkspaceBook.locked()){close();return;}
  try{book.choose(job,i,name);close();refresh(false);}
  catch(Exception e){error("workspace_name_error");}
 }
 private void history(int offset){
  try{load(new JSONObject().put("type","list_runs").put("offset",offset).put("reason","Browse history"),offset);}
  catch(JSONException ignored){}
 }
 private void read(String id,int offset,int step){
  try{
   JSONObject request=new JSONObject().put("run",id).put("reason","View record");
   if(step<0)request.put("type","read_run").put("offset",offset);
   else request.put("type","read_code").put("step",step);
   load(request,offset);
  }catch(JSONException ignored){}
 }
 private int requestId;
 private void load(JSONObject request,int offset){
  if(WorkspaceBook.locked())return;
  close();open=0;labels();
  int token=++requestId;long version=book.revision;
  LogArchive archive=LogArchive.get(getContext());
  add(button(text("back_history"),()->{if(request.optString("type").equals("list_runs"))close();else history(0);}));
  archive.writer.execute(()->{
   try{
    JSONObject result=archive.journal.lookup(request);
    post(()->{
     if(token!=requestId||version!=book.revision||WorkspaceBook.locked())return;
     showHistory(request,result,offset);
    });
   }catch(Exception e){post(()->{if(token==requestId)error("archive_read_failed");});}
  });
 }
 private void showHistory(JSONObject request,JSONObject data,int offset){
  Context c=getContext();
  String type=request.optString("type"),id=request.optString("run");
  int next=data.optInt("next_offset",-1);
  if(type.equals("list_runs")){
   JSONArray items=data.optJSONArray("items");
   if(items.length()==0){Ui.gap(panel,10);panel.addView(Ui.text(c,text("no_runs"),13,Ui.MUTED,false));}
   if(offset>0)add(button(text("newer_runs"),()->history(Math.max(0,offset-20))));
   for(int i=0;i<items.length();i++){
    JSONObject run=items.optJSONObject(i);
    String date=android.text.format.DateFormat.format("yyyy-MM-dd HH:mm",run.optLong("started_ms")).toString();
    Button item=button(date+"   "+run.optString("job")+"\n"+run.optString("goal"),()->read(run.optString("run"),0,-1));
    item.setTextSize(13);item.setMaxLines(2);item.setEllipsize(TextUtils.TruncateAt.END);
    item.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);add(item);
   }
   if(next>=0)add(button(text("older_runs"),()->history(next)));
   return;
  }
  boolean source=type.equals("read_code");
  if(source)add(button(text("run_log"),()->read(id,0,-1)));
  else{
   JSONArray steps=data.optJSONArray("code_steps");
   for(int i=0;i<steps.length();i++){
    int step=steps.optInt(i);
    add(button("Starlark  ·  "+step,()->read(id,0,step)));
   }
   if(offset>0)add(button(text("run_log"),()->read(id,0,-1)));
  }
  Ui.gap(panel,8);
  TextView body=Ui.text(c,data.optString(source?"code":"log"),12,Ui.TEXT,false);
  body.setTypeface(android.graphics.Typeface.MONOSPACE);body.setTextIsSelectable(true);
  panel.addView(body);
  if(next>=0)add(button(text("next_page"),()->read(id,next,-1)));
 }
 void memory(){
  if(WorkspaceBook.locked())return;
  close();open=0;revision=book.revision;labels();Context c=getContext();long version=book.revision;
  String id=book.id();
  try{
   JSONArray answers=book.answers();
   Ui.gap(panel,12);Ui.label(panel,text("workspace_memory"));
   EditText notes=input(book.notes(),"notes_hint",WorkspaceBook.NOTES);panel.addView(notes);
   Ui.gap(panel,6);panel.addView(Ui.text(c,text("notes_disclosure"),12,Ui.MUTED,false));
   Ui.gap(panel,8);
   Ui.row(panel,button(text("cancel_edit"),this::close),Ui.button(c,text("save_memory"),true,()->{
    if(version!=book.revision||WorkspaceBook.locked()){close();return;}
    try{
     JSONArray kept=new JSONArray();
     for(int i=0;i<answers.length();i++)if(!answers.isNull(i))kept.put(answers.get(i));
     book.editMemory(id,notes.getText().toString(),kept);
     close();
    }catch(Exception e){error("memory_failed");}
   }));
   for(int i=answers.length()-1;i>=0;i--){
    int index=i;JSONObject entry=answers.getJSONObject(i);
    LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout body=Ui.column(c);
    body.addView(Ui.text(c,entry.optString("question"),13,Ui.MUTED,false));
    body.addView(Ui.text(c,entry.optString("answer"),15,Ui.TEXT,false));
    row.addView(body,new LayoutParams(0,-2,1));
    Button remove=button("×",()->{
     try{answers.put(index,JSONObject.NULL);row.setVisibility(GONE);}catch(JSONException ignored){}
    });
    remove.setTextSize(20);remove.setContentDescription(text("forget_answer")+"  "+entry.optString("question"));
    row.addView(remove,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
    Ui.gap(panel,10);panel.addView(row);
   }
  }catch(Exception e){error("memory_failed");close();}
 }
}
