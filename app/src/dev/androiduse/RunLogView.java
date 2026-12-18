package dev.androiduse;

import android.content.Context;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;

/** One scroll owner for the selected job's latest run. Archive I/O stays on its writer. */
final class RunLogView extends ListView {
 private final ImageButton latest;
 private final Lines lines=new Lines();
 private LogArchive archive;
 private String job="",run="",content="";
 private long revision=-1;
 private boolean loading,moving,touching;
 RunLogView(Context c,ImageButton latest){
  super(c);this.latest=latest;
  setDivider(null);setSelector(android.R.color.transparent);
  setPadding(0,Ui.dp(c,8),0,Ui.dp(c,8));
  setBackground(Ui.shape(c,Ui.FIELD,16,true));
  // The last log entry can be taller than the viewport. Align its end via a footer.
  View anchor=new View(c);anchor.setLayoutParams(new AbsListView.LayoutParams(-1,1));
  addFooterView(anchor,null,false);
  setAdapter(lines);
  latest.setOnClickListener(v->end());
  setOnScrollListener(new OnScrollListener(){
   public void onScrollStateChanged(AbsListView view,int state){moving=state!=SCROLL_STATE_IDLE;}
   public void onScroll(AbsListView view,int first,int count,int total){
    if(getVisibility()==VISIBLE)latest.setVisibility(canScrollList(1)?VISIBLE:INVISIBLE);
   }
  });
 }
 @Override public boolean dispatchTouchEvent(MotionEvent event){
  int action=event.getActionMasked();
  if(action==MotionEvent.ACTION_DOWN)touching=true;
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)touching=false;
  return super.dispatchTouchEvent(event);
 }
 void end(){
  if(lines.getCount()>0)setSelection(getCount()-1);
 }
 void show(String value,boolean reset){
  if(!reset&&content.equals(value))return;
  boolean tail=reset||!canScrollList(1);
  int first=getFirstVisiblePosition();
  int top=getChildCount()==0?0:getChildAt(0).getTop()-getListPaddingTop();
  content=value;
  lines.rows=value.isEmpty()?new String[0]:value.split("\\n");
  lines.notifyDataSetChanged();
  if(tail)end();else setSelectionFromTop(first,top);
 }
 void refresh(){
  Context c=getContext();
  LogArchive selected=LogArchive.get(c);
  String id=WorkspaceBook.get(c).jobId();
  if(archive!=selected||!job.equals(id)){
   archive=selected;job=id;revision=-1;run="";show("",true);
  }
  long version=selected.logRevision;
  if(loading||version==revision||moving||touching)return;
  loading=true;
  selected.writer.execute(()->{
   String key="",value;
   try{
    JSONArray runs=selected.journal.runsFor(id,1);
    if(runs.length()>0)key=runs.getJSONObject(0).getString("run");
    value=key.isEmpty()?I18n.text(c,"no_runs"):selected.journal.logText(key);
   }catch(Exception e){value=I18n.text(c,"archive_read_failed");}
   String result=value,identity=key;
   c.getMainExecutor().execute(()->{
    loading=false;
    if(!isAttachedToWindow()||moving||touching||selected!=LogArchive.get(c)||!id.equals(WorkspaceBook.get(c).jobId()))return;
    show(result,!identity.equals(run));run=identity;revision=version;
   });
  });
 }
 private final class Lines extends BaseAdapter {
  String[] rows={};
  public int getCount(){return rows.length;}
  public String getItem(int i){return rows[i];}
  public long getItemId(int i){return i;}
  public View getView(int i,View recycled,ViewGroup parent){
   TextView v=(TextView)recycled;
   if(v==null){
    Context c=getContext();v=Ui.text(c,"",13,Ui.TEXT,false);
    v.setTypeface(Typeface.MONOSPACE);v.setLineSpacing(0,1.08f);
    v.setPadding(Ui.dp(c,12),Ui.dp(c,4),Ui.dp(c,12),Ui.dp(c,4));
   }
   v.setText(rows[i]);return v;
  }
 }
}
