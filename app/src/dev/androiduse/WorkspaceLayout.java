package dev.androiduse;

import android.content.Context;
import android.graphics.Insets;
import android.view.*;
import android.widget.*;

/** One tree, measured against the usable window, including multi-window and the IME. */
final class WorkspaceLayout extends FrameLayout {
 final FrameLayout content;
 final View shade;
 final LinearLayout sidebar;
 private final int slop;
 private float startX,startY,origin,fraction;
 private boolean candidate,dragging,settledOpen;
 boolean wide;
 private int rail;
 private android.animation.ValueAnimator animation;
 Runnable changed=()->{};
 WorkspaceLayout(Context c){
  super(c);setBackgroundColor(Ui.SURFACE);
  slop=ViewConfiguration.get(c).getScaledTouchSlop();
  content=new FrameLayout(c);content.setClickable(true);addView(content);
  shade=new View(c);shade.setBackgroundColor(0x66000000);shade.setOnClickListener(v->show(false));
  shade.setContentDescription(I18n.text(c,"hide_sidebar"));addView(shade);
  sidebar=Ui.column(c);sidebar.setBackgroundColor(Ui.BG);sidebar.setClickable(true);addView(sidebar);
  setOnApplyWindowInsetsListener((v,insets)->{
   Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
   setPadding(bars.left,bars.top,bars.right,bars.bottom);
   return WindowInsets.CONSUMED;
  });
 }
 private int dp(int n){return Ui.dp(getContext(),n);}
 @Override protected void onMeasure(int w,int h){
  int width=MeasureSpec.getSize(w),height=MeasureSpec.getSize(h);
  int usable=Math.max(0,width-getPaddingLeft()-getPaddingRight());
  int available=Math.max(0,height-getPaddingTop()-getPaddingBottom());
  boolean split=usable>=dp(680);
  if(split!=wide){
   if(animation!=null)animation.cancel();
   wide=split;dragging=candidate=settledOpen=false;fraction=0;post(changed);
  }
  rail=wide?Math.min(dp(324),Math.max(dp(250),usable/3)):Math.min(dp(340),Math.max(0,usable-dp(42)));
  int exact=MeasureSpec.EXACTLY,full=MeasureSpec.makeMeasureSpec(available,exact);
  content.measure(MeasureSpec.makeMeasureSpec(usable-(wide?rail:0),exact),full);
  shade.measure(MeasureSpec.makeMeasureSpec(usable,exact),full);
  sidebar.measure(MeasureSpec.makeMeasureSpec(rail,exact),full);
  setMeasuredDimension(width,height);
 }
 @Override protected void onLayout(boolean moved,int left,int top,int right,int bottom){
  int x=getPaddingLeft(),y=getPaddingTop(),end=getWidth()-getPaddingRight(),base=getHeight()-getPaddingBottom();
  content.layout(x+(wide?rail:0),y,end,base);shade.layout(x,y,end,base);sidebar.layout(x,y,x+rail,base);
  display(fraction);
 }
 private void display(float value){
  fraction=Math.max(0,Math.min(1,value));
  sidebar.setTranslationX(wide?0:(fraction-1)*rail);
  shade.setAlpha(fraction);
  boolean modal=!wide&&fraction>0;
  shade.setVisibility(modal?VISIBLE:INVISIBLE);
  sidebar.setVisibility(wide||modal?VISIBLE:INVISIBLE);
  content.setImportantForAccessibility(modal?IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS:IMPORTANT_FOR_ACCESSIBILITY_AUTO);
 }
 boolean open(){return !wide&&settledOpen;}
 void show(boolean open){
  if(wide)return;
  if(settledOpen==open&&fraction==(open?1f:0f)&&(animation==null||!animation.isRunning()))return;
  if(animation!=null)animation.cancel();
  if(open)hideKeyboard();
  settledOpen=open;
  animation=android.animation.ValueAnimator.ofFloat(fraction,open?1:0);
  animation.setDuration(180);
  animation.addUpdateListener(a->display((float)a.getAnimatedValue()));
  animation.start();changed.run();
 }
 void hideKeyboard(){
  View focus=findFocus();if(focus!=null)focus.clearFocus();
  getContext().getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(getWindowToken(),0);
 }
 @Override public boolean onInterceptTouchEvent(MotionEvent event){
  if(wide)return false;
  float x=event.getX(),y=event.getY();
  switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    startX=x;startY=y;dragging=false;
    candidate=settledOpen||x-getPaddingLeft()<dp(60);
    break;
   case MotionEvent.ACTION_MOVE:
    float dx=x-startX,dy=Math.abs(y-startY);
    if(dy>slop&&dy>Math.abs(dx))candidate=false;
    if(candidate&&Math.abs(dx)>Math.max(slop,dy*1.5f)&&(settledOpen?dx<0:dx>0)){
     if(animation!=null)animation.cancel();
     origin=fraction;dragging=true;hideKeyboard();return true;
    }
  }
  return dragging;
 }
 @Override public boolean onTouchEvent(MotionEvent e){
  if(!dragging)return super.onTouchEvent(e);
  float dx=e.getX()-startX;
  if(e.getActionMasked()==MotionEvent.ACTION_MOVE)display(origin+dx/Math.max(1,rail));
  if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
   dragging=false;
   show(e.getActionMasked()==MotionEvent.ACTION_CANCEL?settledOpen:Math.abs(dx)>dp(48)?dx>0:fraction>.5f);
  }
  return true;
 }
}
