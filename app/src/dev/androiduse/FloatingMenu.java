package dev.androiduse;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.os.Handler;

/** Accessibility overlay: never changes the underlying app to open the menu. */
final class FloatingMenu {
 final AgentService service;final WindowManager wm;final Handler handler=new Handler();AgentBubble bubble;ProgressTicker ticker;boolean concealed;GoalControls goalControls;LinearLayout panel,surface;ScrollView menu;RunLogView logs;ImageButton toggle,latest;TextView heading;ImageView mark;EditText input;WindowManager.LayoutParams bubbleParams;boolean destroyed,relocated;
 int homeX,homeY;
 void avoidComposer(){
  if(destroyed||relocated==AgentService.appVisible)return;
  relocated=AgentService.appVisible;
  if(relocated){
   homeX=bubbleParams.x;homeY=bubbleParams.y;
   android.graphics.Rect screen=wm.getCurrentWindowMetrics().getBounds();
   bubbleParams.x=Math.max(0,Math.min(homeX,screen.width()-dp(48)));
   bubbleParams.y=Math.min(homeY,Math.max(dp(84),screen.height()-dp(260)));
  }else{bubbleParams.x=homeX;bubbleParams.y=homeY;}
  wm.updateViewLayout(bubble,bubbleParams);
 }
 final Runnable refresh=new Runnable(){public void run(){if(destroyed)return;avoidComposer();bubble.state(service.running,service.paused,service.pending!=null);if(goalControls!=null)goalControls.refresh();if(reading())logs.refresh();long now=android.os.SystemClock.uptimeMillis();AgentService.tickerState.update(AgentService.liveText,now,!AgentService.appVisible&&panel==null);ticker.text(AgentService.tickerState.text());ticker.setVisibility(!concealed&&!AgentService.appVisible&&panel==null&&AgentService.tickerState.visible(now)?View.VISIBLE:View.INVISIBLE);handler.postDelayed(this,600);}};
 FloatingMenu(AgentService s){service=s;wm=(WindowManager)s.getSystemService(Context.WINDOW_SERVICE);bubble=new AgentBubble(s);bubbleParams=new WindowManager.LayoutParams(dp(48),dp(48),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);bubbleParams.gravity=Gravity.TOP|Gravity.LEFT;bubbleParams.x=s.getSharedPreferences("floating",0).getInt("x",dp(320));bubbleParams.y=s.getSharedPreferences("floating",0).getInt("y",dp(100));bubble.setOnTouchListener(new View.OnTouchListener(){float sx,sy;int ox,oy;boolean drag;public boolean onTouch(View v,android.view.MotionEvent e){switch(e.getAction()){case MotionEvent.ACTION_DOWN:sx=e.getRawX();sy=e.getRawY();ox=bubbleParams.x;oy=bubbleParams.y;drag=false;return true;case MotionEvent.ACTION_MOVE:float dx=e.getRawX()-sx,dy=e.getRawY()-sy;if(Math.hypot(dx,dy)>dp(8))drag=true;if(drag){android.graphics.Rect bounds=wm.getCurrentWindowMetrics().getBounds();bubbleParams.x=Math.max(0,Math.min(bounds.width()-bubble.getWidth(),ox+(int)dx));bubbleParams.y=Math.max(0,Math.min(bounds.height()-bubble.getHeight(),oy+(int)dy));wm.updateViewLayout(bubble,bubbleParams);}return true;case MotionEvent.ACTION_UP:if(!drag){v.performClick();open();}else {homeX=bubbleParams.x;homeY=bubbleParams.y;service.getSharedPreferences("floating",0).edit().putInt("x",homeX).putInt("y",homeY).apply();}return true;}return false;}});wm.addView(bubble,bubbleParams);ticker=new ProgressTicker(s,message->{AgentService.tickerState.dismiss(message);if(!AgentService.tickerState.visible(android.os.SystemClock.uptimeMillis()))ticker.setVisibility(View.INVISIBLE);});WindowManager.LayoutParams tp=new WindowManager.LayoutParams(wm.getCurrentWindowMetrics().getBounds().width()-dp(24),dp(38),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);tp.gravity=Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL;tp.y=dp(12)+wm.getCurrentWindowMetrics().getWindowInsets().getInsets(WindowInsets.Type.navigationBars()).bottom;wm.addView(ticker,tp);handler.post(refresh);}
 int dp(int n){return (int)(n*service.getResources().getDisplayMetrics().density);}
 boolean reading(){return logs!=null&&logs.getVisibility()==View.VISIBLE;}
 void showLog(boolean show){
  if(surface==null)return;
  if(show){
   surface.clearFocus();
   service.getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(surface.getWindowToken(),0);
  }
  LinearLayout head=(LinearLayout)toggle.getParent();
  head.removeView(toggle);head.addView(toggle,show?0:head.indexOfChild(latest)+1);
  menu.setVisibility(show?View.GONE:View.VISIBLE);
  logs.setVisibility(show?View.VISIBLE:View.GONE);
  mark.setVisibility(show?View.GONE:View.VISIBLE);
  latest.setVisibility(!show?View.GONE:logs.canScrollList(1)?View.VISIBLE:View.INVISIBLE);
  String label=I18n.text(service,show?"back_history":"run_log");
  toggle.setImageResource(service.getResources().getIdentifier(show?"ic_nav_back":"ic_nav_log","drawable",service.getPackageName()));
  toggle.setContentDescription(label);toggle.setTooltipText(label);
  heading.setText(I18n.text(service,show?"run_log":"app_name"));
  if(show)logs.refresh();
 }
 void open(){
  if(service.clip!=null)service.clip.interrupt();
  GameSession session=service.gameSession;
  String summary=session!=null&&session.loop!=null&&session.ready?session.loop.metrics():null;
  if(session!=null)session.interrupt();
  if(panel!=null){close();return;}
  AgentService.markTickerSeen();
  surface=new LinearLayout(service){
   @Override public boolean dispatchKeyEvent(KeyEvent event){
    if(event.getKeyCode()!=KeyEvent.KEYCODE_BACK)return super.dispatchKeyEvent(event);
    if(event.getAction()==KeyEvent.ACTION_UP&&!event.isCanceled()){
     if(reading())showLog(false);else close();
    }
    return true;
   }
  };
  surface.setOrientation(LinearLayout.VERTICAL);
  surface.setBackground(Ui.shape(service,0xfaffffff,28,true));surface.setClipToOutline(true);surface.setElevation(dp(12));
  surface.setPadding(dp(14),dp(12),dp(14),dp(14));
  LinearLayout head=new LinearLayout(service);head.setGravity(Gravity.CENTER_VERTICAL);
  mark=Ui.mark(service,36);head.addView(mark);
  toggle=Ui.nav(service,"log","run_log",()->showLog(!reading()));
  heading=Ui.single(service,I18n.text(service,"app_name"),17,Ui.TEXT,true);heading.setPadding(dp(8),0,0,0);
  head.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
  latest=Ui.nav(service,"down","latest_log",()->logs.end());
  head.addView(latest);head.addView(toggle);
  Button dismiss=Ui.button(service,"×",false,this::close);dismiss.setTextSize(22);dismiss.setContentDescription(I18n.text(service,"close_menu"));
  head.addView(dismiss,new LinearLayout.LayoutParams(dp(48),dp(48)));
  surface.addView(head);Ui.gap(surface,10);
  menu=new ScrollView(service);panel=Ui.column(service);panel.setPadding(dp(6),0,dp(6),dp(6));
  if(summary!=null)panel.addView(Ui.text(service,summary,14,Ui.TEXT,true));
  goalControls=new GoalControls(service,true,this::close);input=goalControls.goal;panel.addView(goalControls);Ui.gap(panel,14);
  add(I18n.text(service,"live_title")+(LiveMonitor.current!=null?"  ● "+LiveMonitor.current.count():""),()->{close();LiveActivity.open(service);});
  add(I18n.text(service,"control_center"),()->{close();service.startActivity(new Intent(service,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));});
  menu.addView(panel);surface.addView(menu,new LinearLayout.LayoutParams(-1,0,1));
  logs=new RunLogView(service,latest);logs.setVisibility(View.GONE);latest.setVisibility(View.GONE);surface.addView(logs,new LinearLayout.LayoutParams(-1,0,1));
  WindowMetrics metrics=wm.getCurrentWindowMetrics();
  android.graphics.Insets bars=metrics.getWindowInsets().getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
  int width=Math.min(dp(360),metrics.getBounds().width()-bars.left-bars.right-dp(24));
  int height=metrics.getBounds().height()-bars.top-bars.bottom-dp(32);
  surface.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));
  WindowManager.LayoutParams p=new WindowManager.LayoutParams(width,Math.min(height,Math.max(dp(360),surface.getMeasuredHeight())),WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
  p.gravity=Gravity.CENTER;p.softInputMode=WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;wm.addView(surface,p);
 }
 void raiseBubble(){
  wm.removeViewImmediate(bubble);wm.addView(bubble,bubbleParams);
 }
 void showQuestion(){
  reveal();
  if(panel==null){if(!AgentService.appVisible)open();}
  else{showLog(false);goalControls.refresh();menu.post(()->{if(menu!=null)menu.scrollTo(0,0);});}
 }
 void add(String text,Runnable action){panel.addView(Ui.button(service,text,false,action),new LinearLayout.LayoutParams(-1,dp(48)));}
 void conceal(){concealed=true;ticker.setVisibility(View.INVISIBLE);if(surface!=null){surface.setVisibility(View.INVISIBLE);WindowManager.LayoutParams p=(WindowManager.LayoutParams)surface.getLayoutParams();p.flags|=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;wm.updateViewLayout(surface,p);((android.view.inputmethod.InputMethodManager)service.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(surface.getWindowToken(),0);}}
 void reveal(){if(destroyed)return;concealed=false;bubble.setVisibility(View.VISIBLE);if(surface!=null){WindowManager.LayoutParams p=(WindowManager.LayoutParams)surface.getLayoutParams();p.flags&=~(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);wm.updateViewLayout(surface,p);surface.setVisibility(View.VISIBLE);}}
 void hidePanel(){if(surface!=null){wm.removeView(surface);surface=null;}panel=null;menu=null;logs=null;latest=null;toggle=null;heading=null;mark=null;goalControls=null;input=null;}
 void close(){hidePanel();}
 void voiceResult(String text,String error){if(destroyed)return;if(text!=null){GoalSettings.goal(service,text);}else service.log(error);open();}
 void destroy(){destroyed=true;handler.removeCallbacks(refresh);close();wm.removeView(bubble);wm.removeView(ticker);}
}
