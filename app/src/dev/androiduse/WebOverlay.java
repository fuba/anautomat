package dev.androiduse;

import android.accessibilityservice.*;
import android.app.KeyguardManager;
import android.content.*;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.view.accessibility.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.JSONObject;

/** A transparent, non-focusable document and separate host-owned controls above it. */
final class WebOverlay {
 private static final int BASE=WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED;
 final AgentService service;
 final WindowManager wm;
 final OverlayPlan plan;
 final String session=UUID.randomUUID().toString();
 WebView page;
 LinearLayout bar;
 ImageButton toggle;
 WindowManager.LayoutParams layout;
 boolean interactive,picking,dispatching,closed;
 private long released;
 private volatile OverlayMedia.Source source;
 private final Runnable pickTimeout=()->{if(picking)close();};
 private final Runnable watchdog=this::check;
 private final Rect appBounds=new Rect();
 private final Rect keyboard=new Rect();
 private int windowId=-1;
 WebOverlay(AgentService agent,OverlayPlan plan){
  this.plan=plan;service=agent;wm=agent.getSystemService(WindowManager.class);
  interactive=plan.interactive;
 }
 private int dp(int n){return Ui.dp(service,n);}
 private String text(String key){return I18n.text(service,key);}
 private WindowManager.LayoutParams params(int w,int h){
  return new WindowManager.LayoutParams(w,h,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,BASE,PixelFormat.TRANSLUCENT);
 }
 private boolean target(){
  if(service.getSystemService(KeyguardManager.class).isKeyguardLocked()||!service.getSystemService(android.os.PowerManager.class).isInteractive())return false;
  Point size=new Point();
  service.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size);
  if(size.x!=plan.width||size.y!=plan.height)return false;
  List<AccessibilityWindowInfo> windows=service.getWindows();
  keyboard.setEmpty();
  for(AccessibilityWindowInfo w:windows)if(w.getType()==AccessibilityWindowInfo.TYPE_INPUT_METHOD)w.getBoundsInScreen(keyboard);
  for(AccessibilityWindowInfo w:windows){
   if(!w.isFocused())continue;
   if(w.getType()!=AccessibilityWindowInfo.TYPE_APPLICATION||windowId!=-1&&w.getId()!=windowId)return false;
   AccessibilityNodeInfo root=w.getRoot();
   if(root==null||root.getPackageName()==null||!plan.pkg.contentEquals(root.getPackageName()))return false;
   AccessibilityNodeInfo focus=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
   windowId=w.getId();
   w.getBoundsInScreen(appBounds);
   return !root.isPassword()&&(focus==null||!focus.isPassword());
  }
  return false;
 }
 void show()throws Exception{
  if(!target())throw new IOException();
  layout=params(-1,-1);layout.gravity=Gravity.TOP|Gravity.LEFT;
  layout.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
  page=new WebView(service);
  page.setBackgroundColor(Color.TRANSPARENT);
  page.setVerticalScrollBarEnabled(false);page.setHorizontalScrollBarEnabled(false);
  page.setOverScrollMode(View.OVER_SCROLL_NEVER);
  page.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
  page.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
  page.setSaveEnabled(false);page.setFocusable(false);
  page.setOnLongClickListener(v->true);
  page.setFilterTouchesWhenObscured(true);
  page.setDownloadListener((url,user,disposition,mime,length)->{});
  page.setOnTouchListener((v,event)->{
   if(event.getActionMasked()==MotionEvent.ACTION_DOWN)released=0;
   if(event.getActionMasked()==MotionEvent.ACTION_UP)released=SystemClock.uptimeMillis();
   return false;
  });
  WebSettings settings=page.getSettings();
  settings.setJavaScriptEnabled(false);settings.setDomStorageEnabled(false);
  settings.setAllowContentAccess(false);settings.setAllowFileAccess(false);
  settings.setBlockNetworkLoads(true);
  settings.setMediaPlaybackRequiresUserGesture(true);
  settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
  settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  settings.setSupportMultipleWindows(true);
  settings.setSupportZoom(false);
  CookieManager.getInstance().setAcceptThirdPartyCookies(page,false);
  page.setWebViewClient(new WebViewClient(){
   public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest r){
    if(r.isForMainFrame()&&r.hasGesture()&&!r.isRedirect()&&"GET".equals(r.getMethod()))press(r.getUrl().toString());
    return true;
   }
   public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest r){
    if(r.isForMainFrame()&&OverlayPlan.ORIGIN.equals(r.getUrl().toString())&&"GET".equals(r.getMethod())){
     return new WebResourceResponse("text/html","UTF-8",200,"OK",Collections.singletonMap("Cache-Control","no-store"),
      new ByteArrayInputStream(plan.document(source!=null).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
    if(!r.isForMainFrame()&&"data".equals(r.getUrl().getScheme()))return null;
    OverlayMedia.Source chosen=source;
    if(chosen!=null&&!r.isForMainFrame()&&"GET".equals(r.getMethod())&&OverlayPlan.MEDIA.equals(r.getUrl().toString())){
     try{
      String range=null;
      for(Map.Entry<String,String> entry:r.getRequestHeaders().entrySet())if("Range".equalsIgnoreCase(entry.getKey()))range=entry.getValue();
      return chosen.open(range);
     }catch(Exception ignored){}
    }
    return new WebResourceResponse("text/plain","UTF-8",403,"Forbidden",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));
   }
   public void onReceivedError(WebView view,WebResourceRequest r,WebResourceError error){
    if(r.isForMainFrame())service.handler.post(()->{if(!closed){close();service.log(text("overlay_failed"));}});
   }
   public boolean onRenderProcessGone(WebView view,RenderProcessGoneDetail detail){close();return true;}
  });
  bar=new LinearLayout(service);
  bar.setBackground(Ui.shape(service,0xfaFFFFFF,26,true));
  bar.setElevation(dp(5));
  if(plan.media)button("ic_overlay_media","overlay_media",this::pick);
  toggle=button("ic_overlay_touch","overlay_touch",()->{
   if(!dispatching){interactive=!interactive;mode();released=0;}
  });
  button("ic_overlay_close","overlay_close",this::close);
  WindowManager.LayoutParams controls=params(-2,-2);
  controls.gravity=Gravity.TOP|Gravity.RIGHT;controls.x=dp(8);controls.y=dp(8);
  wm.addView(page,layout);
  if(service.floating!=null)service.floating.raiseBubble();
  wm.addView(bar,controls);
  mode();render();
  service.handler.postDelayed(watchdog,400);
 }
 private void render(){
  page.loadUrl(OverlayPlan.ORIGIN);
 }
 private ImageButton button(String icon,String label,Runnable action){
  ImageButton button=Ui.icon(service,icon,text(label),action);
  button.setBackground(Ui.shape(service,Color.TRANSPARENT,24,false));
  button.setFilterTouchesWhenObscured(true);
  bar.addView(button,new LinearLayout.LayoutParams(dp(48),dp(48)));return button;
 }
 private void mode(){
  if(closed)return;
  layout.flags=BASE|(interactive&&!dispatching?0:WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
  wm.updateViewLayout(page,layout);
  toggle.setContentDescription(text(interactive?"overlay_pass":"overlay_touch"));
  toggle.setTooltipText(toggle.getContentDescription());
  toggle.setImageTintList(android.content.res.ColorStateList.valueOf(interactive?Color.WHITE:Ui.TEXT));
  toggle.setBackground(Ui.shape(service,interactive?Ui.ACCENT:Color.TRANSPARENT,24,false));
 }
 void changed(){
  if(!closed&&!picking&&page!=null&&page.isAttachedToWindow()){
   service.handler.removeCallbacks(watchdog);service.handler.post(watchdog);
  }
 }
 private void check(){
  if(closed||picking)return;
  if(!target()){close();return;}
  service.handler.postDelayed(watchdog,400);
 }
 private void press(String url){
  if(closed||!interactive||dispatching||picking||released==0||SystemClock.uptimeMillis()-released>700)return;
  released=0;
  JSONObject a=plan.binding(url);
  if(a==null||!target())return;
  dispatching=true;mode();
  service.handler.postDelayed(()->{
   if(closed)return;
   if(!target()){close();return;}
   if(!allowed(a.optInt("x"),a.optInt("y"))||a.has("x2")&&!allowed(a.optInt("x2"),a.optInt("y2"))){finishPress();return;}
   String guard=a.optString("expect_text");
   if(!guard.isEmpty()&&!AgentService.visibleText(service.getRootInActiveWindow(),guard,0,new int[1])){finishPress();return;}
   Path path=new Path();path.moveTo(a.optInt("x"),a.optInt("y"));
   boolean swipe="swipe".equals(a.optString("type"));
   if(swipe)path.lineTo(a.optInt("x2"),a.optInt("y2"));
   GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,swipe?260:55)).build();
   try{
    if(!service.dispatchGesture(gesture,new AccessibilityService.GestureResultCallback(){
     public void onCompleted(GestureDescription g){finishPress();}
     public void onCancelled(GestureDescription g){finishPress();}
    },null))finishPress();
   }catch(RuntimeException e){finishPress();}
  },55);
 }
 private boolean allowed(int x,int y){
  Insets insets=wm.getCurrentWindowMetrics().getWindowInsets().getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
  if(!appBounds.contains(x,y)||keyboard.contains(x,y)||x<insets.left||x>=plan.width-insets.right||y<insets.top||y>=plan.height-insets.bottom)return false;
  if(hit(bar,x,y))return false;
  return service.floating==null||service.floating.panel==null&&!hit(service.floating.bubble,x,y)&&!hit(service.floating.ticker,x,y);
 }
 private boolean hit(View v,int x,int y){
  if(!v.isShown())return false;
  int[] pos=new int[2];v.getLocationOnScreen(pos);
  return x>=pos[0]&&y>=pos[1]&&x<pos[0]+v.getWidth()&&y<pos[1]+v.getHeight();
 }
 private void finishPress(){if(!closed){dispatching=false;mode();}}
 private void pick(){
  if(closed||picking||dispatching||!target())return;
  picking=true;
  service.handler.removeCallbacks(watchdog);
  bar.setVisibility(View.GONE);page.setVisibility(View.GONE);page.onPause();
  try{
   service.startActivity(new Intent(service,OverlayMedia.class).putExtra("session",session).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
  }catch(RuntimeException e){close();}
  service.handler.postDelayed(pickTimeout,120000);
 }
 void picked(OverlayMedia.Source next,boolean error){
  service.handler.removeCallbacks(pickTimeout);
  if(closed||!picking){if(next!=null)next.close();return;}
  if(error)Toast.makeText(service,text("overlay_media_error"),Toast.LENGTH_SHORT).show();
  if(next!=null){
   if(source!=null)source.close();
   source=next;
  }
  service.handler.postDelayed(()->{
   if(closed)return;
   picking=false;
   if(!target()){close();return;}
   interactive=true;mode();page.onResume();if(source!=null)render();
   page.setVisibility(View.VISIBLE);bar.setVisibility(View.VISIBLE);check();
  },650);
 }
 void close(){
  if(closed)return;
  closed=true;picking=false;
  service.handler.removeCallbacks(pickTimeout);
  if(source!=null){source.close();source=null;}
  if(service.web==this)service.web=null;
  service.handler.removeCallbacks(watchdog);
  if(page!=null){
   if(page.getParent()!=null)wm.removeViewImmediate(page);
   page.destroy();page=null;
  }
  if(bar!=null&&bar.getParent()!=null)wm.removeViewImmediate(bar);
 }
}
