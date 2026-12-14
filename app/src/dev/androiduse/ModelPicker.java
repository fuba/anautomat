package dev.androiduse;

import android.content.Context;
import android.view.*;
import android.widget.*;
import org.json.*;

/** An inline list also works inside an accessibility overlay without an activity token. */
final class ModelPicker extends LinearLayout {
 final Connections config;
 final Button toggle;
 final ListView choices;
 JSONArray catalog;
 String selected="";
 ModelPicker(Context c){
  super(c);config=Connections.get(c);setOrientation(VERTICAL);
  choices=new ListView(c);
  toggle=Ui.button(c,"",false,()->{if(catalog.length()<2)return;choices.setVisibility(choices.getVisibility()==VISIBLE?GONE:VISIBLE);updateLabel();});
  toggle.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);toggle.setSingleLine();toggle.setEllipsize(android.text.TextUtils.TruncateAt.END);
  addView(toggle,new LayoutParams(-1,Ui.dp(c,48)));
  choices.setVisibility(GONE);
  choices.setOnTouchListener((v,e)->{v.getParent().requestDisallowInterceptTouchEvent(e.getAction()!=MotionEvent.ACTION_UP&&e.getAction()!=MotionEvent.ACTION_CANCEL);return false;});
  choices.setOnItemClickListener((parent,view,index,id)->{
   AgentService agent=AgentService.instance;
   if(config.busy()||agent!=null&&agent.running||config.models()!=catalog)return;
   try{config.selectModel(catalog.getJSONObject(index).getString("slug"));}
   catch(Exception e){Toast.makeText(c,I18n.text(c,"model_save_failed"),Toast.LENGTH_LONG).show();}
   choices.setVisibility(GONE);refresh(false);
  });
  addView(choices,new LayoutParams(-1,Ui.dp(c,180)));
 }
 void refresh(boolean running){
  JSONArray list=config.models();
  setVisibility(config.connected()&&list!=null&&list.length()>0?VISIBLE:GONE);
  if(getVisibility()!=VISIBLE)return;
  if(list!=catalog){
   catalog=list;String[] labels=new String[list.length()];
   for(int i=0;i<labels.length;i++)labels[i]=label(i);
   choices.setAdapter(new ArrayAdapter<String>(getContext(),android.R.layout.simple_list_item_1,labels){
    public View getView(int i,View recycled,ViewGroup parent){
     TextView v=(TextView)super.getView(i,recycled,parent);
     v.setTextColor(Ui.TEXT);v.setTextSize(14);v.setBackgroundColor(selected.equals(catalog.optJSONObject(i).optString("slug"))?Ui.FIELD:Ui.SURFACE);
     return v;
    }
   });
   choices.getLayoutParams().height=Ui.dp(getContext(),Math.min(192,list.length()*52));
  }
  if(!selected.equals(config.model())){selected=config.model();choices.invalidateViews();}
  toggle.setEnabled(!config.busy()&&!running&&list.length()>1);
  toggle.setTextColor(Ui.ACCENT);
  if(!toggle.isEnabled())choices.setVisibility(GONE);
  updateLabel();
 }
 private String label(int i){return catalog.optJSONObject(i).optString("display_name");}
 private void updateLabel(){
  for(int i=0;i<catalog.length();i++)if(selected.equals(catalog.optJSONObject(i).optString("slug"))){
   String prefix=config.apiSelected()?"API":"ChatGPT";
   toggle.setText(prefix+"  ·  "+label(i)+(catalog.length()>1?(choices.getVisibility()==VISIBLE?"   ▴":"   ▾"):""));
   toggle.setContentDescription(I18n.text(getContext(),"choose_model")+"  "+prefix+"  "+label(i));return;
  }
 }
}
