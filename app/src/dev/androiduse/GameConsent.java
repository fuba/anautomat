package dev.androiduse;

import android.app.*;
import android.content.*;
import android.media.projection.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public final class GameConsent extends Activity {
 GameSession session;
 boolean handedOff,advice;
 protected void onCreate(Bundle state){
  super.onCreate(state);
  AgentService agent=AgentService.instance;
  session=agent==null?null:agent.gameSession;
  if(session==null||!session.matches(getIntent())||state!=null){finish();return;}
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  LinearLayout page=Ui.column(this);int p=Ui.dp(this,24);page.setPadding(p,p,p,p);
  page.addView(Ui.text(this,I18n.text(this,session.loop==null?"game_title":"decision_title"),22,Ui.TEXT,true));Ui.gap(page,16);
  DecisionLoop loop=session.loop;
  Spinner frequency=new Spinner(this),budget=new Spinner(this);
  int[] rates={2,5,10},limits={30,100,300,1000,10000,DecisionLoop.MAX_REQUESTS};
  if(loop!=null){
   page.addView(Ui.text(this,I18n.text(this,"decision_notice",session.pkg),16,Ui.TEXT,false));
   page.addView(Ui.text(this,loop.plan.mission,15,Ui.TEXT,true));
   for(String name:loop.plan.moves.keySet()){
    GameButtons m=loop.plan.moves.get(name);
    for(int i=0;i<m.x.length;i++)page.addView(Ui.text(this,I18n.text(this,"game_button",name,m.x[i],m.y[i],m.start[i],m.hold[i]),14,Ui.TEXT,false));
   }
   page.addView(Ui.text(this,I18n.text(this,"decision_rate"),14,Ui.TEXT,true));
   frequency.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"2","5","10"}));
   frequency.setSelection(1);page.addView(frequency);
   page.addView(Ui.text(this,I18n.text(this,"decision_limit"),14,Ui.TEXT,true));
   String[] labels=new String[limits.length];
   for(int i=0;i<limits.length;i++)labels[i]=java.text.NumberFormat.getIntegerInstance().format(limits[i]);
   budget.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
   budget.setSelection(limits.length-1);
   page.addView(budget);
  }else page.addView(Ui.text(this,I18n.text(this,"game_notice",session.pkg,session.seconds),16,Ui.TEXT,false));
  GameButtons buttons=session.buttons;
  if(buttons!=null){
   Ui.gap(page,12);
   page.addView(Ui.text(this,I18n.text(this,"game_buttons"),15,Ui.TEXT,true));
   for(int i=0;i<buttons.x.length;i++)
    page.addView(Ui.text(this,I18n.text(this,"game_button",String.valueOf((char)('A'+i)),buttons.x[i],buttons.y[i],
       buttons.start[i],buttons.hold[i]),14,Ui.TEXT,false));
  }
  CheckBox api=new CheckBox(this);
  if(loop!=null){
   api.setText(I18n.text(this,"decision_approve"));api.setTextColor(Ui.TEXT);page.addView(api);
  }else if(session.plan.optBoolean("advice")&&Connections.get(this).apiSelected()){
   api.setText(I18n.text(this,"game_advice"));api.setTextColor(Ui.TEXT);page.addView(api);
  }
  Ui.gap(page,20);
  Button start=Ui.button(this,I18n.text(this,"game_start"),true,()->{
   if(!session.active()){finish();return;}
   advice=api.isChecked();
   if(loop!=null){
    if(!advice||!loop.authorized())return;
    loop.rate=rates[frequency.getSelectedItemPosition()];loop.limit=limits[budget.getSelectedItemPosition()];
   }
   try{
   MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
   Intent prompt=Build.VERSION.SDK_INT>=34?manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
   startActivityForResult(prompt,1);
   }catch(RuntimeException unavailable){session.interrupt();finish();}
  });
  if(loop!=null){start.setEnabled(false);api.setOnCheckedChangeListener((v,checked)->start.setEnabled(checked));}
  start.setFilterTouchesWhenObscured(true);
  page.addView(start);Ui.gap(page,8);
  page.addView(Ui.button(this,getString(android.R.string.cancel),false,this::finish));
  ScrollView scroll=new ScrollView(this);scroll.addView(page);setContentView(scroll);
 }
 protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(result==RESULT_OK&&data!=null&&session!=null&&session.active()){
   try{
    startForegroundService(new Intent(this,GameCapture.class).putExtra("session",session.token)
       .putExtra("grant",data).putExtra("advice",advice));
    handedOff=true;
   }catch(RuntimeException denied){session.interrupt();}
  }
  finish();
 }
 protected void onDestroy(){
  if(!handedOff&&session!=null&&session.matches(getIntent())&&session.active())session.interrupt();
  super.onDestroy();
 }
}
