package dev.androiduse;

import android.app.Activity;
import android.os.Build;
import android.widget.*;

final class UpdateControls extends LinearLayout {
 final Switch beta;
 final Updates updates;final TextView status;final Button check,action;
 UpdateControls(Activity activity){super(activity);setOrientation(VERTICAL);updates=Updates.get(activity);
  Ui.label(this,I18n.text(activity,"updates"));
  String version="";try{version=updates.installed().versionName;}catch(Exception ignored){}
  addView(Ui.text(activity,I18n.text(activity,"update_installed",version),12,Ui.MUTED,false));Ui.gap(this,8);
  if(version.contains("-beta.")){
   TextView note=Ui.text(activity,I18n.text(activity,"update_preview_installed"),13,Ui.TEXT,true);
   note.setBackground(Ui.shape(activity,Ui.FIELD,12,false));int p=Ui.dp(activity,12);note.setPadding(p,p,p,p);addView(note);
  }
  Switch automatic=toggle(activity,"update_automatic",updates.automatic());
  automatic.setOnCheckedChangeListener((button,value)->{updates.automatic(value);if(value)permission(activity);});
  beta=toggle(activity,"update_beta",updates.beta());
  beta.setOnCheckedChangeListener((button,value)->{
   if(value!=updates.beta()&&!updates.beta(value))button.setChecked(updates.beta());
   refresh();
  });
  addView(Ui.text(activity,I18n.text(activity,"update_beta_hint"),12,Ui.MUTED,false));Ui.gap(this,12);
  status=Ui.text(activity,"",13,Ui.TEXT,false);addView(status);Ui.gap(this,12);
  check=Ui.button(activity,I18n.text(activity,"update_check"),false,()->{permission(activity);updates.check(true,null);});
  action=Ui.button(activity,"",true,()->{if(updates.ready)updates.install(activity);else updates.download();});
  Ui.row(this,check,action);refresh();
 }
 private Switch toggle(Activity activity,String key,boolean checked){
  Switch item=new Switch(activity);
  item.setMinHeight(Ui.dp(activity,48));item.setSwitchPadding(Ui.dp(activity,12));
  item.setText(I18n.text(activity,key));item.setTextColor(Ui.TEXT);
  item.setThumbTintList(android.content.res.ColorStateList.valueOf(Ui.SURFACE));
  item.setTrackTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{Ui.TEXT,Ui.LINE}));
  item.setChecked(checked);addView(item);return item;
 }
 static void permission(Activity activity){if(Build.VERSION.SDK_INT>=33&&activity.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},10);}
 void refresh(){
  boolean idle=!updates.busy.get();
  UpdatePolicy candidate=updates.release;
  String message=updates.status;
  if(message.isEmpty()&&candidate!=null)message=I18n.text(getContext(),"update_available",candidate.version);
  status.setText(message);status.setVisibility(message.isEmpty()?GONE:VISIBLE);
  beta.setEnabled(idle);beta.setChecked(updates.beta());
  check.setEnabled(idle);action.setVisibility(candidate==null?GONE:VISIBLE);action.setEnabled(idle);
  action.setText(I18n.text(getContext(),updates.ready?"update_install":"update_download"));
 }
}
