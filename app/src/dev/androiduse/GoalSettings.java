package dev.androiduse;

import android.content.*;
import android.text.*;
import android.view.View;
import android.widget.EditText;

/** One persistent draft shared by every composer. Running goals keep their snapshot. */
final class GoalSettings {
 static SharedPreferences prefs(Context c){
  SharedPreferences p=c.getSharedPreferences("goal-settings",0);
  if(!p.contains("goal"))p.edit().putString("goal",c.getSharedPreferences("MainActivity",0).getString("goal",c.getSharedPreferences("floating",0).getString("draft",I18n.text(c,"default_goal")))).apply();
  return p;
 }
 static String key(Context c){
  String job=WorkspaceBook.get(c).jobId();
  return WorkspaceBook.DEFAULT.equals(job)?"goal":"goal-"+job;
 }
 static String goal(Context c){return prefs(c).getString(key(c),"");}
 static void goal(Context c,String text){prefs(c).edit().putString(key(c),text).apply();}
 static int limit(Context c){return prefs(c).getInt("step-limit",0);}
 static EditText limitInput(Context context){
  int saved=limit(context);
  EditText input=Ui.input(context,saved==0?"":String.valueOf(saved));
  input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  input.setSingleLine(true);
  input.setHint(I18n.text(context,"unlimited"));
  input.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){
    try{
     int value=s.length()==0?0:Integer.parseInt(s.toString());
     if(value<0)throw new NumberFormatException();
     SharedPreferences.Editor editor=prefs(context).edit();
     if(value==0)editor.remove("step-limit");else editor.putInt("step-limit",value);
     editor.apply();
     input.setError(null);
    }catch(NumberFormatException e){input.setError(I18n.text(context,"invalid_step_limit"));}
   }
   public void afterTextChanged(Editable e){}
  });
  input.setOnFocusChangeListener((view,focused)->{
   if(!focused&&limit(context)==0&&input.getError()==null)input.setText("");
  });
  return input;
 }
 static void bind(EditText input){
  Context c=input.getContext();
  SharedPreferences p=prefs(c);
  SharedPreferences.OnSharedPreferenceChangeListener listener=(settings,changed)->{
   if("selected-job".equals(changed)||key(c).equals(changed)){
    String text=goal(c);
    if(!text.contentEquals(input.getText())){
     int cursor=input.getSelectionStart();input.setText(text);
     input.setSelection(Math.max(0,Math.min(cursor,text.length())));
    }
   }
  };
  input.addTextChangedListener(new TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){if(!s.toString().equals(goal(c)))goal(c,s.toString());}
   public void afterTextChanged(Editable e){}
  });
  input.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){p.registerOnSharedPreferenceChangeListener(listener);listener.onSharedPreferenceChanged(p,"selected-job");}public void onViewDetachedFromWindow(View v){p.unregisterOnSharedPreferenceChangeListener(listener);}});
 }
}
