package dev.androiduse;

import android.app.AlertDialog;
import android.content.Intent;
import android.text.InputType;
import android.view.*;
import android.widget.*;

final class ConnectionCard {
 AlertDialog keyPrompt;
 final MainActivity activity;
 final Connections config;
 final LinearLayout card,chatSection,apiSection;
 final TextView status;
 final Button speed,chat,api,login,cancel,reload,logout;
 ConnectionCard(MainActivity a){
  activity=a;config=Connections.get(a);card=Ui.card(a);
  Ui.label(card,I18n.text(a,"connection_label"));
  chat=Ui.button(a,"ChatGPT",false,()->select(false));
  api=Ui.button(a,"OpenAI API",false,()->{if(config.hasKey())select(true);else keyDialog();});
  Ui.row(card,chat,api);Ui.gap(card,12);
  status=Ui.text(a,"",13,Ui.MUTED,false);card.addView(status);
  chatSection=Ui.column(a);card.addView(chatSection);
  Ui.gap(chatSection,12);
  login=a.button(chatSection,"Continue with ChatGPT",a::signIn);
  cancel=a.button(chatSection,text("cancel_sign_in"),()->{
   config.chat.cancel();config.chat.status=text("sign_in_cancelled");
   a.stopService(new Intent(a,SignInService.class));
  });
  Ui.gap(chatSection,8);
  logout=a.button(chatSection,text("sign_out"),()->{
   if(locked())return;
   a.stopService(new Intent(a,SignInService.class));
   work(config.chat::logout,false);
  });
  apiSection=Ui.column(a);card.addView(apiSection);Ui.gap(apiSection,12);
  Ui.row(apiSection,Ui.button(a,text("change_key"),false,this::keyDialog),
    Ui.button(a,text("delete_key"),false,()->{if(!locked()){config.forget();refresh();}}));
  Ui.gap(apiSection,10);a.button(apiSection,text("model_id"),this::modelDialog);
  Ui.gap(apiSection,10);speed=a.button(apiSection,"",this::speedDialog);
  Ui.gap(card,12);reload=a.button(card,text("reload_models"),()->work(config::reload,config.apiSelected()));
  Ui.gap(card,12);a.button(card,text("accessibility_settings"),()->a.startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)));
  refresh();
 }
 private String text(String key){return I18n.text(activity,key);}
 private boolean locked(){
  AgentService agent=AgentService.instance;
  return config.busy()||agent!=null&&(agent.running||agent.paused||agent.limitReached);
 }
 private String speedName(String tier){return tier.isEmpty()?text("speed_default"):tier.equals("fast")?"Fast":"Ultrafast";}
 private void speedDialog(){
  if(locked()||!config.apiSelected())return;
  long revision=config.revision();
  String[] values=ModelCatalog.ultra(config.model())?new String[]{"","fast","ultrafast"}:new String[]{"","fast"};
  String[] names=new String[values.length];
  for(int i=0;i<names.length;i++)names[i]=speedName(values[i]);
  new AlertDialog.Builder(activity).setTitle(text("api_speed")).setItems(names,(dialog,index)->{
   if(locked()||revision!=config.revision()||values[index].equals(config.tier()))return;
   Runnable apply=()->{
    if(locked())return;
    try{config.tier(revision,values[index]);}catch(Exception e){config.error=text("model_save_failed");}
    refresh();
   };
   if(index==0)apply.run();
   else new AlertDialog.Builder(activity).setTitle(names[index]).setMessage(text("api_speed_cost"))
       .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->apply.run()).show();
  }).show();
 }
 private void select(boolean apiMode){
  if(locked())return;
  try{config.select(apiMode);}catch(Exception e){config.error=text("model_save_failed");}
  refresh();
 }
 interface Task {void run()throws Exception;}
 private void work(Task task,boolean apiMode){
  if(locked())return;
  config.loading=true;config.error="";
  refresh();
  new Thread(()->{
   try{task.run();}
   catch(Exception e){config.error=apiMode&&!(e instanceof OpenAiHttp.Failure)?text("catalog_failed"):config.message(e,apiMode);}
   finally{config.loading=false;}
  },"Model-catalog").start();
 }
 private void style(Button button,boolean selected,boolean locked){
  if(button.getBackground() instanceof android.graphics.drawable.GradientDrawable&&button.isSelected()==selected&&button.isEnabled()!=locked)return;
  button.setEnabled(!locked);
  button.setSelected(selected);
  button.setBackground(Ui.shape(activity,selected?Ui.ACCENT:Ui.SURFACE,14,!selected));
  button.setTextColor(selected?Ui.SURFACE:Ui.ACCENT);
  button.setAlpha(locked?.65f:1f);
 }
 void refresh(){
  boolean useApi=config.apiSelected(),busy=locked(),signing=config.chat.signingIn;
  style(chat,!useApi,busy);style(api,useApi,busy);
  status.setText(config.status());
  if(useApi)speed.setText(text("api_speed")+" · "+speedName(config.tier()));
  chatSection.setVisibility(useApi?View.GONE:View.VISIBLE);apiSection.setVisibility(useApi?View.VISIBLE:View.GONE);
  login.setText(config.chat.connected()?text("reconnect"):"Continue with ChatGPT");login.setVisibility(!signing?View.VISIBLE:View.GONE);login.setEnabled(!busy);
  cancel.setVisibility(signing?View.VISIBLE:View.GONE);
  logout.setVisibility(!signing&&config.chat.connected()?View.VISIBLE:View.GONE);logout.setEnabled(!busy);
  reload.setVisibility(config.connected()?View.VISIBLE:View.GONE);reload.setEnabled(!busy);
  for(int i=0;i<apiSection.getChildCount();i++){
   View v=apiSection.getChildAt(i);v.setEnabled(!busy);
   if(v instanceof LinearLayout)for(int j=0;j<((LinearLayout)v).getChildCount();j++)((LinearLayout)v).getChildAt(j).setEnabled(!busy);
  }
  activity.goalControls.refresh();
 }
 private EditText field(String hint){
  EditText input=Ui.input(activity,"");input.setSingleLine(true);input.setTextSize(15);input.setHint(hint);
  input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  input.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
  return input;
 }
 void keyDialog(){
  if(locked())return;
  LinearLayout form=Ui.column(activity);int pad=Ui.dp(activity,22);form.setPadding(pad,pad,pad,0);
  EditText key=field(text("api_key")),model=field(text("optional_model"));
  key.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
  key.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(513)});
  form.addView(key);Ui.gap(form,10);form.addView(model);Ui.gap(form,10);
  form.addView(Ui.text(activity,text("key_info"),12,Ui.MUTED,false));
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(text("api_key")).setView(form)
    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(text("save"),null).create();
  dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  keyPrompt=dialog;config.editing=true;
  dialog.setOnDismissListener(d->{key.setText("");keyPrompt=null;config.editing=false;});
  dialog.show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String value=key.getText().toString().trim(),id=model.getText().toString().trim();
   if(!ModelCatalog.validKey(value)){key.setError(text("invalid_key"));return;}
   if(!id.isEmpty()&&!validModel(model,id))return;
   key.setText("");dialog.dismiss();config.editing=false;
   work(()->config.configure(value,id),true);
  });
 }
 private boolean validModel(EditText field,String id){
  try{ModelCatalog.checkId(id);return true;}catch(Exception e){field.setError(text("invalid_model"));return false;}
 }
 private void modelDialog(){
  if(locked()||!config.apiSelected())return;
  EditText model=field(text("model_id"));
  LinearLayout form=Ui.column(activity);int pad=Ui.dp(activity,22);form.setPadding(pad,pad,pad,0);form.addView(model);
  AlertDialog dialog=new AlertDialog.Builder(activity).setTitle(text("model_id")).setView(form)
    .setNegativeButton(android.R.string.cancel,null).setPositiveButton(text("save"),null).show();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String id=model.getText().toString().trim();
   if(!validModel(model,id))return;
   if(!locked())try{config.selectApiModel(id);}catch(Exception e){config.error=text("model_save_failed");}
   dialog.dismiss();refresh();
  });
 }
}
