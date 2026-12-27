package dev.androiduse;

import android.app.*;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import java.util.Arrays;
import java.util.concurrent.*;
import org.json.*;

/** Real accessibility selectors and actions, independent of interpreter startup. */
public final class UiTargetTests extends Instrumentation {
 boolean monitor,projection,trials,live,compare,display,liveReact,choice,terra,loop,pixels,reverse,throughput,survey,sequential,dispatch,offline,bound;
 public void onCreate(Bundle state){super.onCreate(state);monitor=state!=null&&"true".equals(state.getString("monitor"));projection=state!=null&&"true".equals(state.getString("projection"));trials=state!=null&&"true".equals(state.getString("trials"));bound=state!=null&&"true".equals(state.getString("bound"));offline=state!=null&&"true".equals(state.getString("offline"));dispatch=state!=null&&"true".equals(state.getString("dispatch"));sequential=state!=null&&"true".equals(state.getString("sequential"));survey=state!=null&&"true".equals(state.getString("survey"));throughput=state!=null&&"true".equals(state.getString("throughput"));reverse=state!=null&&"true".equals(state.getString("reverse"));pixels=state!=null&&"true".equals(state.getString("pixels"));loop=state!=null&&"true".equals(state.getString("loop"));terra=state!=null&&"true".equals(state.getString("terra"));choice=state!=null&&"true".equals(state.getString("choice"));liveReact=state!=null&&"true".equals(state.getString("react"));display=state!=null&&"true".equals(state.getString("display"));compare=state!=null&&"true".equals(state.getString("compare"));live=state!=null&&"true".equals(state.getString("live"));start();}
 public void onStart(){Bundle result=new Bundle();int status=-1;Activity activity=null;try{
  activity=startActivitySync(new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));final Activity host=activity;
  if(monitor){result.putString("stream",monitorTrial(host));finish(status,result);return;}
  if(projection){result.putString("stream",GameTrials.project(this,host,offline));finish(status,result);return;}
  if(trials){result.putString("stream",GameTrials.run(this,host));finish(status,result);return;}
  if(dispatch){result.putString("stream",dispatch(host));finish(status,result);return;}
  if(pixels){result.putString("stream",livePixels(host));finish(status,result);return;}
  if(terra||choice){
   Connections config=Connections.get(host);
   if(config.apiSelected())throw new AssertionError("ChatGPT required");
   String original=config.model();
   try{
    if(terra)config.chat.selectModel("gpt-6.1-terra");
    result.putString("stream",liveChoice(host));
   }finally{if(terra)config.chat.selectModel(original);}
   finish(status,result);return;
  }
  if(display||survey){result.putString("stream",liveDisplay(host));finish(status,result);return;}
  EditText[] field={null};TextView[] outcome={null};
  runOnMainSync(()->{LinearLayout layout=new LinearLayout(host);layout.setOrientation(1);layout.setPadding(24,64,24,24);
   field[0]=new EditText(host);field[0].setHint("Result");field[0].setId(android.R.id.edit);layout.addView(field[0]);
   Button button=new Button(host);button.setText("Verify");button.setAllCaps(false);button.setContentDescription("Run verification");button.setOnClickListener(v->outcome[0].setText(field[0].getText().toString().equals("338350")?"PASS":"FAIL"));layout.addView(button);
   outcome[0]=new TextView(host);outcome[0].setText("WAITING");layout.addView(outcome[0]);
   for(int i=0;i<2;i++){Button duplicate=new Button(host);duplicate.setText("Duplicate");layout.addView(duplicate);}
   Button disabled=new Button(host);disabled.setText("Disabled");disabled.setAllCaps(false);disabled.setEnabled(false);layout.addView(disabled);
   TextView hidden=new TextView(host);hidden.setText("Hidden");hidden.setVisibility(android.view.View.GONE);layout.addView(hidden);host.setContentView(layout);
  });
  UiAutomation automation=getUiAutomation();android.accessibilityservice.AccessibilityServiceInfo info=automation.getServiceInfo();info.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;info.notificationTimeout=20;automation.setServiceInfo(info);waitForIdleSync();
  AccessibilityNodeInfo root=awaitFixture(automation,host.getPackageName());
  for(String label:new String[]{"Duplicate","Hidden","Missing"}){boolean rejected=false;try{UiTarget.find(root,label,false);}catch(Exception expected){rejected=true;}if(!rejected)throw new AssertionError("Unsafe target accepted: "+label);}
  UiTarget.find(root,"id:android:id/edit",true);UiTarget.find(root,"Verify",false);
  boolean disabledRejected=false;try{UiTarget.click(UiTarget.find(root,"Disabled",false));}catch(Exception expected){disabledRejected=true;}if(!disabledRejected)throw new AssertionError("Disabled target accepted");
  AccessibilityNodeInfo target=UiTarget.find(root,"Result",true);Bundle replacement=new Bundle();replacement.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"338350");
  if(!target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,replacement))throw new AssertionError("Hint-targeted fill failed");
  UiTarget.click(UiTarget.find(automation.getRootInActiveWindow(),"Run verification",false));waitForIdleSync();android.os.SystemClock.sleep(100);
  runOnMainSync(()->{if(!outcome[0].getText().toString().equals("PASS"))throw new AssertionError("Description-targeted click failed");});
  runOnMainSync(()->{field[0].setShowSoftInputOnFocus(false);field[0].requestFocus();});
  result.putString("stream","PASS: exact labels, hints, descriptions, resource IDs, duplicate/hidden/missing rejection, real fill and click\n"+benchmark(host,automation)+gameFrames(host));
 }catch(Throwable error){status=1;result.putString("stream","FAIL: "+error.getClass().getSimpleName()+": "+error.getMessage()+"\n");}finally{if(activity!=null){Activity host=activity;runOnMainSync(host::finish);}}finish(status,result);}

 private AccessibilityNodeInfo awaitFixture(UiAutomation automation,String pkg){
  long deadline=SystemClock.uptimeMillis()+5000;
  do{
   AccessibilityNodeInfo root=automation.getRootInActiveWindow();
   if(root!=null&&pkg.equals(String.valueOf(root.getPackageName()))
       &&!root.findAccessibilityNodeInfosByViewId("android:id/edit").isEmpty())return root;
   SystemClock.sleep(50);
  }while(SystemClock.uptimeMillis()<deadline);
  throw new AssertionError("No native test UI");
 }

 String dispatch(Activity host)throws Exception{
  String html;
  try(java.io.InputStream in=getContext().getAssets().open("dispatch.html")){
   html=new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
  }
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(!offline&&planner.api)throw new AssertionError("ChatGPT required");
  UiAutomation automation=bound?getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES):getUiAutomation();
  if(bound){
   if(!offline)throw new AssertionError("Bound benchmark must be offline");
   long until=SystemClock.uptimeMillis()+6000;
   while(AgentService.instance==null&&SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
   if(AgentService.instance==null||AgentService.instance.running)throw new AssertionError("Need idle bound service");
  }
  TimingService[] box={null};
  android.webkit.WebView[] web={null};
  runOnMainSync(()->{
   box[0]=new TimingService(host,automation);box[0].allowSparse=true;box[0].bound=bound;
   android.webkit.WebView browser=web[0]=new android.webkit.WebView(host);
   browser.getSettings().setAllowFileAccess(false);
   browser.getSettings().setAllowContentAccess(false);
   browser.getSettings().setBlockNetworkLoads(true);
   browser.getSettings().setJavaScriptEnabled(true);
   host.setContentView(browser);
   browser.loadDataWithBaseURL("https://dispatch.invalid/",html,"text/html","UTF-8",null);
  });
  TimingService service=box[0];
  automation.setOnAccessibilityEventListener(event->{
   AccessibilityEvent copy=AccessibilityEvent.obtain(event);
   service.handler.post(()->{try{service.onAccessibilityEvent(copy);}finally{copy.recycle();}});
  });
  try{
   long deadline=SystemClock.uptimeMillis()+7000;
   AccessibilityNodeInfo root;
   do{
    root=automation.getRootInActiveWindow();
    if(root!=null&&host.getPackageName().contentEquals(root.getPackageName())&&UiTarget.lookup(root,"Start",false)!=null)break;
    if(SystemClock.uptimeMillis()>deadline)throw new AssertionError("Dispatch unavailable");
    SystemClock.sleep(60);
   }while(true);
   long start=SystemClock.uptimeMillis();
   if(!offline)planner.prepare();
   String goal="In Dispatch desk press Start. Choose the Ready order with the lowest priority number. Open Rates and calculate the cheapest carrier including its fixed fee. Open Worksheet, fill Order ID, Carrier and Total (digits only for Total), then press Check. Finish when PASS is visible.";
   String trace="";
   for(int i=0;i<9;i++){
    if(android.os.Build.VERSION.SDK_INT>=33)automation.clearCache();
    root=automation.getRootInActiveWindow();
    if(root==null||!host.getPackageName().contentEquals(root.getPackageName()))throw new AssertionError("Unexpected app");
    JSONArray nodes=new JSONArray();service.tree(root,nodes,0);
    if(UiTarget.lookup(root,"PASS",false)!=null){
     for(int j=0;j<nodes.length();j++){
      String value=nodes.getJSONObject(j).optString("text");
      if(value.matches("[0-9]+ ms"))return "Dispatch verified "+trace+" page="+value+" total="+(SystemClock.uptimeMillis()-start)+" ms\n";
     }
    }
    if(UiTarget.lookup(root,"FAIL",false)!=null)throw new AssertionError("Incorrect dispatch answer "+trace);
    String button=null;
    for(String target:new String[]{"Start","Rates","Worksheet","Check"})if(UiTarget.lookup(root,target,false)!=null)button=target;
    if(button==null)throw new AssertionError("Unknown page "+trace);
    trace+=button+" ";
    JSONObject last=service.history.optJSONObject(service.history.length()-1);
    if(last!=null&&last.has("error"))trace+=last.optString("error")+" ";
    JSONObject obs=new JSONObject().put("goal",goal).put("nodes",nodes).put("package",host.getPackageName())
       .put("width",web[0].getWidth()).put("height",web[0].getHeight()).put("vision","nodes").put("step",i)
       .put("history",new JSONArray(service.history.toString()));
    service.lastObservation=new JSONObject(obs.toString());
    long sent=SystemClock.uptimeMillis();
    JSONObject action;
    if(offline){
     JSONObject op=new JSONObject().put("type","tap_target").put("target",button).put("reason","Fixture");
     if(button.equals("Start"))op=new JSONObject("{type:'navigate',reason:'Collect reports',path:['Start','Rates','Worksheet']}");
     if(button.equals("Check")){
      String history=service.history.toString();
      if(!history.contains("R-503")||!history.contains("East")||!history.contains("West"))
       throw new AssertionError("Missing intermediate evidence "+trace);
     }
     if(button.equals("Check"))op=new JSONObject("{type:'form',reason:'Fixture',fields:[{target:'id:Order-ID',text:'R-503'},{target:'id:Carrier',text:'West'},{target:'id:Total',text:'47'}],tap:'Check'}");
     action=PlannerAction.decode(new JSONObject().put("action",op).toString(),obs);
    }else{
     InferenceRetry retries=new InferenceRetry();
     JSONObject selected;
     while(true){
      try{selected=planner.next(obs,(k,v)->{});break;}
      catch(Protocol.ResponseFailure e){
       long delay=retries.nextDelay(e);
       if(delay<0)throw new AssertionError(e.getMessage()+" retryable="+e.retryable+" "+trace);
       SystemClock.sleep(delay);
      }
     }
     action=selected;
    }
    long planned=SystemClock.uptimeMillis();
    trace+=action.optString("type")+"("+ (planned-sent)+") ";
    if("wait".equals(action.optString("type"))){service.remember(action);SystemClock.sleep(1000);continue;}
    root=automation.getRootInActiveWindow();
    if(UiTarget.lookup(root,button,false)==null)throw new AssertionError("Screen changed "+trace);
    if("tap".equals(action.optString("type"))){
     Rect bounds=new Rect();UiTarget.find(root,button,false).getBoundsInScreen(bounds);
     int x=action.getInt("x"),y=action.getInt("y");
     if(!bounds.contains(x,y)||!host.hasWindowFocus())throw new AssertionError("Outside button "+trace);
     service.remember(action);
     MotionEvent down=MotionEvent.obtain(planned,planned,MotionEvent.ACTION_DOWN,x,y,0);
     down.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
     try{sendPointerSync(down);}finally{down.recycle();}
     SystemClock.sleep(100);
     MotionEvent up=MotionEvent.obtain(planned,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0);
     up.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
     try{sendPointerSync(up);}finally{up.recycle();}
     waitForIdleSync();SystemClock.sleep(400);continue;
    }
    JSONArray ops="macro".equals(action.optString("type"))?action.getJSONArray("actions"):new JSONArray().put(action);
    java.util.List<String> route=Arrays.asList("Start","Rates","Worksheet");
    for(int j=0;j<ops.length();j++){
     JSONObject op=ops.getJSONObject(j);
     if(!host.getPackageName().equals(op.optString("expect_package")))throw new AssertionError("Wrong package "+trace);
     int position=route.indexOf(button);
     if(position>=0&&position+j<route.size()&&"tap_target".equals(op.optString("type"))
         &&route.get(position+j).equals(op.optString("target"))&&(j==0||op.optBoolean("await_new")))continue;
     String target=op.optString("target");
     if("tap_target".equals(op.optString("type"))&&button.equals(target)&&j==ops.length()-1)continue;
     if("Check".equals(button)&&"fill".equals(op.optString("type"))&&Arrays.asList("Order ID","Carrier","Total","id:Order-ID","id:Carrier","id:Total").contains(target)&&op.getString("text").length()<32)continue;
     throw new AssertionError("Unexpected fixture action "+trace);
    }
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{service.started=planned;service.done=done;service.execute(action,service.generation);});
    if(!done.await(5,TimeUnit.SECONDS))throw new AssertionError("No observation "+trace);
    trace+="device="+service.elapsed+" ";
   }
   throw new AssertionError("Dispatch incomplete "+trace);
  }finally{
   automation.setOnAccessibilityEventListener(null);planner.cancel();
   runOnMainSync(()->{service.running=false;service.handler.removeCallbacksAndMessages(null);service.isolated.writer.shutdown();host.setContentView(new View(host));web[0].destroy();});
  }
 }
 private static JSONObject gameRequest(int step)throws Exception{
  return new JSONObject("{package:'example.game',vision:'image',nodes:[{visual:true}]}").put("step",step);
 }
 private static void symbol(Canvas canvas,int x,int y){
  Paint paint=new Paint();
  paint.setColor(Color.YELLOW);canvas.drawRect(x,y,x+100,y+100,paint);
  paint.setColor(Color.BLUE);canvas.drawCircle(x+45,y+55,25,paint);
  paint.setColor(Color.BLACK);canvas.drawRect(x+5,y+4,x+25,y+35,paint);
 }
 static final class IconService extends AgentService {
  String pkg="example.game";
  int taps;
  IconService(Activity host){attachBaseContext(host);generation=1;running=true;}
  @Override void log(String text){}
  @Override void observe(int id){}
  @Override void submitObservation(JSONObject frame,int id,String mode){lastObservation=frame;}
  @Override public AccessibilityNodeInfo getRootInActiveWindow(){
   AccessibilityNodeInfo node=AccessibilityNodeInfo.obtain();
   node.setVisibleToUser(true);node.setClassName("android.view.SurfaceView");node.setPackageName(pkg);
   return node;
  }
  @Override void performPrimitive(JSONObject tap,int id,Runnable success,java.util.function.Consumer<String> failure){
   if(!"tap".equals(tap.optString("type"))||tap.optInt("x")!=270||tap.optInt("y")!=460
       ||!pkg.equals(tap.optString("expect_package")))throw new AssertionError("Unexpected gesture");
   taps++;success.run();
  }
 }
 void iconDispatch(Activity host,JSONObject first,GameFrame base,GameFrame next,VisionBox hit)throws Exception{
  JSONObject repeat=new JSONObject("{type:tap_icon,reason:'Select',x:80,y:160,w:40,h:40,count:2}");
  first.put("goal","Tap the icon 2 times");
  runOnMainSync(()->{
   for(String test:new String[]{"complete","pause","switch"}){
    IconService service=new IconService(host);
    service.acceptFrame(first,1,null,base,null,0);
    service.executeNow(repeat,1);
    GameFrame.Icon plan=service.icon;
    if(plan==null)throw new AssertionError("No icon plan");
    service.acceptFrame(first,1,plan,next,hit,SystemClock.uptimeMillis());
    if(service.taps!=1||plan.completed!=1)throw new AssertionError("First tap");
    if(test.equals("pause"))service.pauseGoal("User paused");
    if(test.equals("switch"))service.pkg="other.game";
    service.acceptFrame(first,1,plan,next,hit,SystemClock.uptimeMillis());
    JSONObject result=service.history.optJSONObject(service.history.length()-1);
    if(service.icon!=null||service.taps!=(test.equals("complete")?2:1)
       ||result.optInt("completed")!=service.taps||service.step!=service.taps)throw new AssertionError("Icon dispatch "+test);
    service.handler.removeCallbacksAndMessages(null);
   }
  });
 }
 String monitorTrial(Activity host)throws Exception{
  LiveMonitor[] box=new LiveMonitor[1];
  runOnMainSync(()->{
   LiveMonitor m=box[0]=LiveMonitor.get(host);
   m.wifi=new LiveWifi(m.context);
   if(android.os.Build.VERSION.SDK_INT<31||host.checkSelfPermission("android.permission.BLUETOOTH_ADVERTISE")==0)
    m.ble=new LiveBle(m.context);
  });
  LiveMonitor m=box[0];
  LiveWifi w=m.wifi;
  try{
   for(int i=0;i<100&&w.link==null&&!w.failed;i++)SystemClock.sleep(50);
   if(w.link==null)throw new AssertionError("No private Wi-Fi listener");
   java.net.URI uri=java.net.URI.create(w.link);
   try(java.net.Socket deny=new java.net.Socket(uri.getHost(),uri.getPort())){
    deny.setSoTimeout(3000);
    deny.getOutputStream().write("GET /events HTTP/1.1\r\nAuthorization: Bearer wrong\r\n\r\n".getBytes());
    if(!new java.io.BufferedReader(new java.io.InputStreamReader(deny.getInputStream())).readLine().contains("403"))throw new AssertionError("Unauthenticated");
   }
   try(java.net.Socket s=new java.net.Socket(uri.getHost(),uri.getPort())){
    s.setSoTimeout(4000);
    s.getOutputStream().write(("GET /events HTTP/1.1\r\nAuthorization: Bearer "+uri.getFragment()+"\r\n\r\n").getBytes());
    java.io.BufferedReader in=new java.io.BufferedReader(new java.io.InputStreamReader(s.getInputStream()));
    if(!in.readLine().contains("200"))throw new AssertionError("Authentication");
    while(!in.readLine().isEmpty()){}
    if(!in.readLine().endsWith("LIVE CONNECTED")||w.viewers!=1)throw new AssertionError("Viewer count");
    runOnMainSync(()->{LiveMonitor.action("secret");LiveMonitor.action("tap");});
    if(!in.readLine().endsWith("PLAN ACTION")||!in.readLine().endsWith("PLAN TAP"))throw new AssertionError("Redaction or delivery");
    if(m.ble!=null){
     for(int i=0;i<160&&m.ble.link==null&&!m.ble.failed;i++)SystemClock.sleep(100);
     if(m.ble.link==null||!m.ble.link.endsWith(LiveMonitor.hex(m.ble.key)))throw new AssertionError("BLE advertising failed");
    }
    runOnMainSync(LiveMonitor::stop);
    try{while(in.readLine()!=null){}}catch(java.net.SocketException closed){}
    if(LiveMonitor.current!=null)throw new AssertionError("Still sharing");
   }
   return "PASS: monitor Wi-Fi auth, stream, privacy, stop. BLE advertising "+(m.ble==null?"skipped":"OK")+"\n";
  }finally{runOnMainSync(LiveMonitor::stop);}
 }
 String gameFrames(Activity host)throws Exception{
  Bitmap bitmap=Bitmap.createBitmap(900,1600,Bitmap.Config.ARGB_8888);
  try{
   int[] row=new int[900];java.util.Random random=new java.util.Random(12);
   for(int y=0;y<1600;y++){
    for(int x=0;x<900;x++){
     int n=random.nextInt(24);
     row[x]=Color.rgb(35+100*x/900+n,55+85*y/1600+n,90+85*x/900+n);
    }
    bitmap.setPixels(row,0,900,0,y,900,1);
   }
   Canvas canvas=new Canvas(bitmap);symbol(canvas,200,400);
   JSONObject regular=gameRequest(0).put("nodes",new JSONArray("[{text:'A'},{text:'B'},{text:'C'}]"));
   if(AgentService.encodeFrame(bitmap,regular,true,true)!=null||regular.getInt("preview_height")!=1024)
    throw new AssertionError("Changed ordinary image path");
   JSONObject first=gameRequest(0),second=gameRequest(1);
   GameFrame base=AgentService.encodeFrame(bitmap,first,true,true);
   if(base==null||base.w!=360||base.h!=640||!first.getBoolean("jpeg"))throw new AssertionError("Game preview");
   JSONObject tool=new JSONObject("{type:tap_icon,reason:'Select',x:80,y:160,w:40,h:40,count:1}");
   GameFrame.Icon icon=new GameFrame.Icon(base,VisionBox.validate(tool,first));
   if(icon.locate(base)==null)throw new AssertionError("Icon not found");
   Paint paint=new Paint();paint.setColor(Color.DKGRAY);canvas.drawRect(200,400,300,500,paint);
   symbol(canvas,220,410);
   GameFrame next=AgentService.encodeFrame(bitmap,second,true,true);
   long start=SystemClock.elapsedRealtimeNanos();
   VisionBox hit=icon.locate(next);
   long micros=(SystemClock.elapsedRealtimeNanos()-start)/1000;
   if(hit==null||hit.x!=88||hit.y!=164)throw new AssertionError("Moving icon missed");
   iconDispatch(host,first,base,next,hit);
   VisionBox region=hit.nativeBox(next.w,next.h,next.width,next.height);
   JSONObject detail=gameRequest(2);
   AgentService.encodeRegion(bitmap,detail,region);
   if(detail.getInt("region_x")!=220||detail.getInt("region_y")!=410||detail.getInt("preview_height")!=100)
    throw new AssertionError("Crop mismatch");
   JSONArray content=Observation.content(second);
   if(!next.patch(base,content))throw new AssertionError("Missing image patch");
   JSONArray rect=new JSONObject(content.getJSONObject(0).getString("text")).getJSONArray("changed_rect");
   String url=content.getJSONObject(1).getString("image_url");
   int bytes=url.length()-url.indexOf(',')-1;
   if(rect.getInt(0)>80||rect.getInt(1)>160||rect.getInt(0)+rect.getInt(2)<128||rect.getInt(1)+rect.getInt(3)<204)
    throw new AssertionError("Delta excluded changed pixels");
   if(next.changes(next)!=null||next.patch(base,Observation.content(new JSONObject())))throw new AssertionError("Unexpected patch");
   if(AgentService.encodeFrame(bitmap,gameRequest(2),true,true).changes(base)!=null)throw new AssertionError("Skipped frame");
   GameFrame other=AgentService.encodeFrame(bitmap,gameRequest(1).put("package","other.game"),true,true);
   if(other.changes(base)!=null||icon.locate(other)!=null)throw new AssertionError("Cross-app image reuse");
   symbol(canvas,600,800);
   if(icon.locate(AgentService.encodeFrame(bitmap,gameRequest(1),true,true))!=null)throw new AssertionError("Duplicate icon");
   bitmap.eraseColor(Color.WHITE);
   GameFrame flat=AgentService.encodeFrame(bitmap,gameRequest(1),true,true);
   if(flat.changes(base)!=null||icon.locate(flat)!=null||new GameFrame.Icon(flat,tool).locate(flat)!=null)
    throw new AssertionError("Unreliable image accepted");
   JSONObject full=gameRequest(1);AgentService.encodeFrame(bitmap,full,true,false);
   if(full.has("preview_width")||full.has("game_preview"))throw new AssertionError("Native follow-up scaled");
   return "Game Base64 chars 1024="+regular.getString("image").length()+" 640="+first.getString("image").length()
     +" patch="+bytes+" native crop="+detail.getString("image").length()+" match="+micros+" us\n";
  }finally{bitmap.recycle();}
 }
 // Use the same generated pixels for the view and the request. Never upload a device screenshot.
 String livePixels(Activity host)throws Exception{
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(planner.api)throw new AssertionError("Requires ChatGPT");
  int w=host.getResources().getDisplayMetrics().widthPixels,h=host.getResources().getDisplayMetrics().heightPixels;
  Bitmap frame=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  frame.eraseColor(Color.WHITE);
  if(AgentService.textured(frame))throw new AssertionError("Expected lossless flat screen");
  int[] row=new int[w];
  java.util.Random random=new java.util.Random(12);
  for(int y=0;y<h;y++){
   for(int x=0;x<w;x++){
    int n=random.nextInt(24);
    row[x]=Color.rgb(35+100*x/w+n,55+85*y/h+n,90+85*x/w+n);
   }
   frame.setPixels(row,0,w,0,y,w,1);
  }
  if(!AgentService.textured(frame))throw new AssertionError("Expected textured screen");
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(w/20f);paint.setTypeface(Typeface.DEFAULT_BOLD);
  Canvas canvas=new Canvas(frame);
  View[] view={null};boolean[] clicked={false};Rect[] expected={null};
  runOnMainSync(()->{
   view[0]=new View(host){
    protected void onDraw(Canvas c){c.drawBitmap(frame,0,0,null);}
    public boolean onTouchEvent(MotionEvent e){
     if(e.getAction()==MotionEvent.ACTION_UP)clicked[0]=expected[0].contains((int)e.getX(),(int)e.getY());
     return true;
    }
   };
   host.setContentView(view[0]);
  });
  waitForIdleSync();
  String log="";
  try{
   for(int i=0;i<4;i++){
    boolean adaptive=(i==1||i==2)!=reverse;
    int target=i;
    for(int j=0;j<4;j++){
     int x=w*(1+2*(j%2))/4,y=h*(2+j/2)/5;
     Rect r=new Rect(x-w/5,y-w/10,x+w/5,y+w/10);
     paint.setColor(Color.WHITE);canvas.drawRect(r,paint);
     paint.setColor(Color.BLACK);canvas.drawText(new String[]{"Logs","Queue","Report","Builds"}[j],x,y+w/55f,paint);
     if(j==target)expected[0]=r;
    }
    runOnMainSync(()->{clicked[0]=false;view[0].invalidate();});
    waitForIdleSync();SystemClock.sleep(100);
    long start=SystemClock.uptimeMillis();
    Bitmap capture=getUiAutomation().takeScreenshot();
    if(capture==null)throw new AssertionError("No screenshot");
    capture.recycle();
    long captured=SystemClock.uptimeMillis();
    JSONObject obs=new JSONObject().put("package",host.getPackageName()).put("vision","image").put("step",0)
       .put("history",new JSONArray()).put("nodes",new JSONArray()).put("goal","Tap the center of the "+new String[]{"Logs","Queue","Report","Builds"}[target]+" button once in this read-only dashboard. Return a pixel tap.");
    AgentService.encodeFrame(frame,obs,true,adaptive);
    long encoded=SystemClock.uptimeMillis();
    JSONObject action=planner.next(obs,(k,v)->{});
    long planned=SystemClock.uptimeMillis();
    if(!"tap".equals(action.optString("type"))||!expected[0].contains(action.getInt("x"),action.getInt("y")))throw new AssertionError("Wrong image target at "+i+" ("+action.optString("type")+")");
    int[] origin=new int[2];
    runOnMainSync(()->view[0].getLocationOnScreen(origin));
    if(!host.hasWindowFocus())throw new AssertionError("Lost test focus");
    int x=origin[0]+action.getInt("x"),y=origin[1]+action.getInt("y");
    MotionEvent down=MotionEvent.obtain(planned,planned,MotionEvent.ACTION_DOWN,x,y,0);
    try{sendPointerSync(down);}finally{down.recycle();}
    SystemClock.sleep(100);
    MotionEvent up=MotionEvent.obtain(planned,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,x,y,0);
    try{sendPointerSync(up);}finally{up.recycle();}
    waitForIdleSync();
    if(!clicked[0])throw new AssertionError("Missing touch");
    log+=(adaptive?"Preview":"Native")+" base64="+obs.getString("image").length()+" capture="+(captured-start)+" encode="+(encoded-captured)+" plan="+(planned-encoded)+" total="+(SystemClock.uptimeMillis()-start)+" ms\n";
   }
   return log+"Live pixels verified\n";
  }finally{planner.cancel();}
 }
 // Fresh opaque build identifiers are generated only after the previous click.
 String liveChoice(Activity host)throws Exception{
  UiAutomation automation=getUiAutomation();
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(planner.api)throw new AssertionError("ChatGPT required");
  LinearLayout[] panel={null};
  TimingService[] box={null};
  TextView[] label={null};
  long[] clicked={0},shown={0};
  String[] selected={""};
  runOnMainSync(()->{
   box[0]=new TimingService(host,automation);
   LinearLayout layout=panel[0]=new LinearLayout(host);
   layout.setOrientation(1);layout.setPadding(24,64,24,24);
   label[0]=new TextView(host);label[0].setText("Build status");layout.addView(label[0]);
   for(int j=0;j<4;j++){
    Button b=new Button(host);b.setAllCaps(false);layout.addView(b);
    b.setOnClickListener(v->{clicked[0]=SystemClock.uptimeMillis();selected[0]=b.getText().toString();});
   }
   host.setContentView(layout);
  });
  TimingService service=box[0];
  waitForIdleSync();
  long[] samples=new long[5];
  String log="";
  try{
   JSONObject obs=new JSONObject().put("package",host.getPackageName()).put("width",1080).put("height",2400)
      .put("vision","nodes").put("goal","For each new build, tap the button whose label exactly matches the entire build ID after Latest build: . These open read-only reports. Tap once on each screen.");
   if(loop||throughput)return loopChoice(host,automation,planner,service,panel[0],label[0],obs);
   obs.put("goal",obs.getString("goal")+" Use tap_target once per model turn.");
   for(int i=0;i<samples.length;i++){
    String[] ids=new String[4];
    for(int j=0;j<ids.length;j++)ids[j]=java.util.UUID.randomUUID().toString().substring(0,8);
    String expected=ids[ThreadLocalRandom.current().nextInt(4)];
    String prompt="Latest build: "+expected;
    runOnMainSync(()->{
     shown[0]=SystemClock.uptimeMillis();clicked[0]=0;selected[0]="";
     label[0].setText(prompt);
     for(int j=0;j<4;j++)((Button)panel[0].getChildAt(j+1)).setText(ids[j]);
    });
    AccessibilityNodeInfo root=null;
    do{
     root=automation.getRootInActiveWindow();
     if(root!=null&&host.getPackageName().contentEquals(root.getPackageName())&&UiTarget.lookup(root,prompt,false)!=null&&UiTarget.lookup(root,expected,false)!=null)break;
     if(SystemClock.uptimeMillis()-shown[0]>2000)throw new AssertionError("Fresh fixture unavailable");
     SystemClock.sleep(10);
    }while(true);
    JSONArray nodes=new JSONArray();service.tree(root,nodes,0);
    obs.put("nodes",nodes).put("history",new JSONArray(service.history.toString())).put("step",i);
    service.lastObservation=new JSONObject(obs.toString());
    long sent=SystemClock.uptimeMillis();
    JSONObject a=planner.next(obs,(k,v)->{});
    long planned=SystemClock.uptimeMillis();
    if(!"tap_target".equals(a.optString("type"))||!expected.equals(a.optString("target"))||!host.getPackageName().equals(a.optString("expect_package")))
     throw new AssertionError("Unexpected choice at "+i+" type="+a.optString("type"));
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{service.done=done;service.started=planned;service.execute(a,service.generation);});
    if(!done.await(4,TimeUnit.SECONDS)||!expected.equals(selected[0]))throw new AssertionError("Click failed");
    samples[i]=clicked[0]-shown[0];
    log+="capture="+(sent-shown[0])+" plan="+(planned-sent)+" click="+(clicked[0]-planned)+"\n";
   }
   Arrays.sort(samples);
   return log+"Live choice verified "+planner.model+" ws="+planner.socketTurns+" times="+Arrays.toString(samples)+" median="+samples[2]+" ms\n";
  }finally{
   planner.cancel();
   runOnMainSync(()->{service.running=false;service.isolated.writer.shutdown();service.handler.removeCallbacksAndMessages(null);});
  }
 }
 String loopChoice(Activity host,UiAutomation automation,DirectPlanner planner,TimingService service,LinearLayout panel,TextView label,JSONObject obs)throws Exception{
  int count=throughput?150:5;
  long[] times=new long[count];
  class Sequence {
   String expected;int index;long shown;boolean wrong;
   void update(){
    String[] ids=new String[4];
    for(int j=0;j<4;j++){
     ids[j]=java.util.UUID.randomUUID().toString().substring(0,8);
     Button b=(Button)panel.getChildAt(j+1);
     b.setText(ids[j]);
     b.setOnClickListener(v->{
      if(index>=count||!expected.contentEquals(b.getText())){wrong=true;return;}
      times[index++]=SystemClock.uptimeMillis()-shown;
      if(index<count)update();else label.setText("PASS");
     });
    }
    expected=ids[ThreadLocalRandom.current().nextInt(4)];
    label.setText("Latest build: "+expected);shown=SystemClock.uptimeMillis();
   }
  }
  Sequence seq=new Sequence();runOnMainSync(seq::update);waitForIdleSync();SystemClock.sleep(100);
  automation.setOnAccessibilityEventListener(event->{
   AccessibilityEvent copy=AccessibilityEvent.obtain(event);
   service.handler.post(()->{try{service.onAccessibilityEvent(copy);}finally{copy.recycle();}});
  });
  try{
   long start=SystemClock.uptimeMillis();
   AccessibilityNodeInfo root=automation.getRootInActiveWindow();
   if(root==null||!host.getPackageName().contentEquals(root.getPackageName()))throw new AssertionError("Missing test screen");
   UiTarget.find(root,"Latest build: "+seq.expected,false);
   JSONArray nodes=new JSONArray();service.tree(root,nodes,0);
   obs.put("step",0).put("nodes",nodes).put("history",new JSONArray()).put("goal",obs.getString("goal")+" There are "+count+" screens. Each tap reveals a new ID. "+(throughput?"Use the fastest available method. After the last tap verify PASS.":"Use screen_loop for all five steps."));
   service.lastObservation=new JSONObject(obs.toString());
   JSONObject a=planner.next(obs,(k,v)->{});
   long planned=SystemClock.uptimeMillis();
   if(!"screen_loop".equals(a.optString("type"))||a.optInt("steps")!=count)throw new AssertionError("Unexpected loop strategy "+a.optString("type"));
   CountDownLatch done=new CountDownLatch(1);
   runOnMainSync(()->{service.done=done;service.started=start;seq.shown=start;service.execute(a,service.generation);});
   if(!done.await(throughput?120:25,TimeUnit.SECONDS)||seq.index!=count||seq.wrong||!service.pass){
    JSONObject last=service.history.optJSONObject(service.history.length()-1);
    throw new AssertionError("Loop failed after "+seq.index+" taps "+(last==null?"":last.optString("error")));
   }
   JSONObject summary=service.history.getJSONObject(service.history.length()-1);
   if(!"screen_loop".equals(summary.getString("tool"))||summary.getInt("completed")!=count||summary.getBoolean("in_flight"))
    throw new AssertionError("Incorrect screen loop summary");
   if(throughput){
    long observed=SystemClock.uptimeMillis();
    obs.put("nodes",service.captured).put("step",count).put("history",new JSONArray(service.history.toString()));
    if(!noMoreWork(planner,obs))throw new AssertionError("Unverified result");
    long end=SystemClock.uptimeMillis();
    long first=times[0];
    Arrays.sort(times,1,count);
    return "Live choice verified count="+count+" plan="+(planned-start)+" first="+first+" p50="+times[count/2]+" p95="+times[count*95/100]+" verify="+(end-observed)+" total="+(end-start)+" ms rate="+(60000.0*count/(end-start))+" per minute\n";
   }
   return "Live choice verified loop plan="+(planned-start)+" times="+Arrays.toString(times)+" total="+(SystemClock.uptimeMillis()-start)+" ms\n";
  }finally{automation.setOnAccessibilityEventListener(null);}
 }
 String survey(Activity host,UiAutomation automation,TimingService service,DirectPlanner planner,JSONObject obs)throws Exception{
  long start=SystemClock.uptimeMillis();
  if(offline&&sequential)throw new AssertionError("Offline survey requires batch mode");
  if(!offline)planner.prepare();
  AccessibilityNodeInfo root=automation.getRootInActiveWindow();
  if(root==null||!"com.google.android.deskclock".contentEquals(root.getPackageName()))throw new AssertionError("Clock unavailable");
  JSONArray tree=new JSONArray(),safe=new JSONArray();service.tree(root,tree,0);
  for(int i=0;i<tree.length();i++){
   String label=tree.getJSONObject(i).optString("text");
   if(Arrays.asList("Stopwatch","World Clock","Timers").contains(label))safe.put(new JSONObject().put("text",label));
  }
  obs.put("step",0).put("history",new JSONArray()).put("nodes",safe).put("package","com.google.android.deskclock")
     .put("goal","Read these three Android settings without changing anything. Report the display brightness percentage, the current audio output device shown under Sound, and the date shown under Date & time. Copy each value exactly in English.");
  if(sequential)obs.put("goal",obs.getString("goal")+" Use open_screen separately for each setting.");
  service.lastObservation=new JSONObject(obs.toString());
  JSONObject action=offline?new JSONObject().put("type","read_screens").put("reason","Read settings")
     .put("screens",new JSONArray().put("display").put("sound").put("date_time")):planner.next(obs,(k,v)->{});
  long planned=SystemClock.uptimeMillis();
  if(!sequential&&!"read_screens".equals(action.optString("type")))throw new AssertionError("Expected survey, received "+action.optString("type"));
  JSONArray pages=sequential?new JSONArray():action.getJSONArray("screens");
  java.util.Set<String> requested=new java.util.HashSet<>(Arrays.asList("display","sound","date_time"));
  for(int i=0;i<pages.length();i++){
   String page=pages.getString(i);
   if(!requested.remove(page)||!"com.android.settings".equals(service.systemScreen(page).getPackage()))throw new AssertionError("Unexpected page");
  }
  if(!sequential&&!requested.isEmpty())throw new AssertionError("Missing page");
  JSONArray history=new JSONArray();
  String[] values=new String[3];
  long read=planned;
  for(int i=1;i<=3;i++){
   if(sequential||i==1){
    JSONObject op=i==1?action:planner.next(obs,(k,v)->{});
    if(sequential&&(!"open_screen".equals(op.optString("type"))||!requested.remove(op.optString("screen"))
      ||!"com.android.settings".equals(service.systemScreen(op.getString("screen")).getPackage())))throw new AssertionError("Unexpected sequential request");
    history.put(op);
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{service.done=done;service.started=start;service.execute(op,service.generation);});
    if(!done.await(10,TimeUnit.SECONDS)||!"com.android.settings".equals(service.foreground))throw new AssertionError("Survey failed");
    read=SystemClock.uptimeMillis();
   }
   JSONObject event;
   if(sequential){
    JSONArray labels=new JSONArray();
    for(int j=0;j<service.captured.length();j++){
     JSONObject n=service.captured.getJSONObject(j);
     if(!n.optBoolean("editable"))labels.put(n.optString("text"));
    }
    event=new JSONObject().put("status","observed").put("requested",history.getJSONObject(history.length()-1).getString("screen")).put("labels",labels);
   }else event=service.history.getJSONObject(i);
   if(!"observed".equals(event.optString("status")))throw new AssertionError("Interrupted "+event.optString("error"));
   String page=event.getString("requested");
   JSONArray labels=event.getJSONArray("labels"),filtered=new JSONArray();
   for(int j=0;j<labels.length();j++){
    String text=labels.getString(j);
    if(page.equals("display")&&text.matches("[0-9]{1,3}%"))values[0]=text;
    else if(page.equals("sound")&&text.equals("This phone"))values[1]=text;
    else if(page.equals("date_time")&&text.matches("[A-Z][a-z]+ [0-9]{1,2}, [0-9]{4}"))values[2]=text;
    else if(!Arrays.asList("Brightness level","Audio will play on","Date","Display & touch","Media volume","Automatic date and time").contains(text))continue;
    filtered.put(text);
   }
   history.put(new JSONObject(event.toString()).put("labels",filtered));
   if(sequential)obs.put("package",service.foreground).put("step",i).put("history",new JSONArray(history.toString())).put("nodes",new JSONArray());
  }
  for(int i=0;i<3;i++)if(values[i]==null)throw new AssertionError("Missing value "+i+" "+history.toString());
  if(offline)return "Survey verified offline pages="+(read-planned)+" ms\n";
  obs.put("package",service.foreground).put("step",sequential?3:1).put("nodes",new JSONArray()).put("history",history);
  JSONObject answer=planner.next(obs,(k,v)->{});
  if(!"done".equals(answer.optString("type")))throw new AssertionError("No answer");
  for(String value:values)if(!answer.getString("reason").contains(value))throw new AssertionError("Incorrect response");
  long end=SystemClock.uptimeMillis();
  return "Survey verified sequential="+sequential+" plan="+(planned-start)+" pages="+(read-planned)+" answer="+(end-read)+" total="+(end-start)+" ms\n";
 }
 // Opt-in benchmark. Share only allowlisted labels and a brightness percentage.
 String liveDisplay(Activity host)throws Exception{
  final String clock="com.google.android.deskclock",settings="com.android.settings",label="Display & touch";
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(!offline&&planner.api)throw new AssertionError("Requires ChatGPT");
  UiAutomation automation=getUiAutomation();
  TimingService[] box=new TimingService[1];
  runOnMainSync(()->box[0]=new TimingService(host,automation));
  TimingService service=box[0];
  automation.setOnAccessibilityEventListener(event->{
   AccessibilityEvent copy=AccessibilityEvent.obtain(event);
   service.handler.post(()->{try{service.onAccessibilityEvent(copy);}finally{copy.recycle();}});
  });
  try{
   host.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
   SystemClock.sleep(900);
   host.startActivity(host.getPackageManager().getLaunchIntentForPackage(clock));
   long ready=SystemClock.uptimeMillis()+7000;
   while(true){
    AccessibilityNodeInfo root=automation.getRootInActiveWindow();
    if(root!=null&&clock.contentEquals(root.getPackageName())&&root.getChildCount()>0)break;
    if(SystemClock.uptimeMillis()>ready)throw new AssertionError("Clock did not open");
    SystemClock.sleep(80);
   }
   automation.waitForIdle(350,5000);
   JSONObject obs=new JSONObject().put("goal","Open Settings, go to Display & touch and report the current brightness percentage. Do not change anything.")
     .put("apps",new JSONArray().put(new JSONObject().put("package",settings).put("label","Settings"))
       .put(new JSONObject().put("package",clock).put("label","Clock")))
     .put("vision","nodes").put("width",1080).put("height",2400);
   if(survey)return survey(host,automation,service,planner,obs);
   if(offline){
    obs.put("package",clock);
    service.lastObservation=obs;
    JSONObject path=new JSONObject().put("type","launch_path").put("reason","Browse").put("package",settings)
       .put("path",new JSONArray().put(label));
    JSONObject op=PlannerAction.decode(new JSONObject().put("action",path).toString(),obs);
    CountDownLatch done=new CountDownLatch(1);
    long started=SystemClock.uptimeMillis();
    runOnMainSync(()->{service.done=done;service.started=started;service.execute(op,service.generation);});
    if(!done.await(8,TimeUnit.SECONDS))throw new AssertionError("No launch result");
    JSONObject last=service.history.getJSONObject(service.history.length()-1);
    if(!settings.equals(service.foreground)||!"completed".equals(last.optString("status"))||last.optInt("completed")!=2)
     throw new AssertionError("Launch failed "+last.optString("error"));
    boolean brightness=false,percent=false;
    for(int i=0;i<service.captured.length();i++){
     String value=service.captured.getJSONObject(i).optString("text");
     brightness|="Brightness level".equals(value);
     percent|=value.matches("[0-9]{1,3}%");
    }
    if(!brightness||!percent)throw new AssertionError("Missing brightness after launch");
    return "Launch path verified ms="+service.elapsed+"\n";
   }
   long start=SystemClock.uptimeMillis();
   planner.prepare();
   int stage=0;
   String log="";
   for(int i=0;i<4;i++){
    AccessibilityNodeInfo root=stage==0?automation.getRootInActiveWindow():null;
    String pkg=stage==0?clock:settings;
    JSONArray all=service.captured,nodes=new JSONArray();
    if(stage==0){
     if(root==null||!pkg.contentEquals(root.getPackageName()))throw new AssertionError("Clock unavailable");
     all=new JSONArray();service.tree(root,all,0);
    }else if(!pkg.equals(service.foreground))throw new AssertionError("Unexpected foreground at "+stage);
    String percent="";
    for(int n=0;n<all.length();n++){
     JSONObject node=all.getJSONObject(n);
     String text=node.optString("text");
     if(text.matches("[0-9]{1,3}%")&&stage==2)percent=text;
     else if(!java.util.Arrays.asList("World Clock","Timers","Stopwatch","Settings",label,"Brightness","Brightness level","Appearance","Screen timeout").contains(text))continue;
     nodes.put(new JSONObject().put("text",text).put("bounds",node.optString("bounds")).put("clickable",node.optBoolean("clickable")));
    }
    if(stage==1&&!nodes.toString().contains(label))throw new AssertionError("Missing display item");
    if(stage==2&&(percent.isEmpty()||!nodes.toString().contains("Brightness level")))throw new AssertionError("Missing brightness");
    obs.put("step",i).put("history",new JSONArray(service.history.toString())).put("package",pkg).put("nodes",nodes);
    service.lastObservation=new JSONObject(obs.toString());
    long sent=SystemClock.uptimeMillis();
    JSONObject a=planner.next(obs,(k,v)->{});
    String type=a.getString("type");
    long planned=SystemClock.uptimeMillis();
    log+=type+" plan="+(planned-sent);
    if(stage==2){
     if(!type.equals("done")||!a.optString("reason").contains(percent))throw new AssertionError("Unverified answer "+type);
     return log+"\nLive display verified calls="+(i+1)+" total="+(planned-start)+" ms\n";
    }
    JSONArray actions=type.equals("macro")?a.getJSONArray("actions"):new JSONArray().put(a);
    for(int j=0;j<actions.length();j++){
     JSONObject op=actions.getJSONObject(j);
     if(stage==0&&"open_screen".equals(op.optString("type"))&&"display".equals(op.optString("screen"))
        &&settings.equals(service.systemScreen("display").getPackage()))stage=2;
     else if(stage==0&&"launch".equals(op.optString("type"))&&settings.equals(op.optString("package")))stage++;
     else if(stage==1&&"tap_target".equals(op.optString("type"))&&label.equals(op.optString("target"))&&settings.equals(op.optString("expect_package")))stage++;
     else throw new AssertionError("Unexpected action "+op.optString("type"));
    }
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{service.done=done;service.started=planned;service.execute(a,service.generation);});
    if(!done.await(6,TimeUnit.SECONDS))throw new AssertionError("Display timeout");
    log+=" device="+(SystemClock.uptimeMillis()-planned)+"\n";
   }
   throw new AssertionError("Incomplete");
  }finally{planner.cancel();automation.setOnAccessibilityEventListener(null);}
 }

 // Clock the actual action -> fresh accessibility tree path, without network or a floating menu.
 String benchmark(Activity host,UiAutomation automation)throws Exception{
  TimingService[] services=new TimingService[1];
  runOnMainSync(()->services[0]=new TimingService(host,automation));
  TimingService service=services[0];
  automation.setOnAccessibilityEventListener(event->{
   AccessibilityEvent copy=AccessibilityEvent.obtain(event);
   service.handler.post(()->{try{service.onAccessibilityEvent(copy);}finally{copy.recycle();}});
  });
  long[] times=new long[7];
  try{
   for(int i=0;i<times.length;i++){
    String value="sample-"+i;
    JSONObject action=new JSONObject().put("type","text").put("reason","Replace").put("text",value);
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{
     service.done=done;service.started=SystemClock.uptimeMillis();service.execute(action,1);
    });
    if(!done.await(4,TimeUnit.SECONDS))throw new AssertionError("Observation timeout");
    if(!service.observed.equals(value))throw new AssertionError("Stale field: "+service.observed);
    times[i]=service.elapsed;
   }
   Arrays.sort(times);
   long[][] forms=new long[2][7];
   JSONObject observation=new JSONObject().put("package",host.getPackageName()).put("width",900).put("height",1600);
   for(int round=0;round<7;round++)for(int turn=0;turn<2;turn++){
    int fast=(round+turn)%2;
    runOnMainSync(()->{
     LinearLayout panel=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
     ((EditText)panel.getChildAt(0)).setText("empty");
     ((TextView)panel.getChildAt(2)).setText("WAITING");
    });
    waitForIdleSync();SystemClock.sleep(100);
    String output=fast==1?"{action:{type:'form',reason:'Test',fields:[{target:'Result',text:'338350'}],tap:'Verify'}}":
      "{action:{type:'macro',reason:'Test',actions:[{type:'fill',target:'Result',text:'338350',expect_package:'dev.androiduse'},{type:'tap_target',target:'Verify',expect_package:'dev.androiduse'}]}}";
    String json=new JSONObject(output).toString();
    CountDownLatch done=new CountDownLatch(1);
    long start=SystemClock.uptimeMillis();
    JSONObject action=PlannerAction.decode(json,observation);
    runOnMainSync(()->{service.done=done;service.started=start;service.execute(action,1);});
    if(!done.await(4,TimeUnit.SECONDS)||!service.pass||!"338350".equals(service.observed))throw new AssertionError("Stale form result for mode "+fast);
    forms[fast][round]=service.elapsed;
   }
   for(long[] row:forms)Arrays.sort(row);
   runOnMainSync(()->{
    LinearLayout panel=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
    TextView status=(TextView)panel.getChildAt(2);
    status.setText("WAITING");
    Button next=new Button(host);next.setAllCaps(false);next.setText("Details");next.setVisibility(android.view.View.GONE);
    next.setOnClickListener(v->{status.setText("PASS");next.setVisibility(android.view.View.GONE);});
    Button start=new Button(host);start.setAllCaps(false);start.setText("Browse");
    start.setOnClickListener(v->next.postDelayed(()->next.setVisibility(android.view.View.VISIBLE),250));
    panel.addView(start);panel.addView(next);
   });
   waitForIdleSync();
   long readyBy=SystemClock.uptimeMillis()+2000;
   while(true){
    AccessibilityNodeInfo ready=automation.getRootInActiveWindow();
    if(ready!=null&&UiTarget.lookup(ready,"Browse",false)!=null&&UiTarget.lookup(ready,"WAITING",false)!=null)break;
    if(SystemClock.uptimeMillis()>=readyBy)throw new AssertionError("Navigation fixture not ready");
    SystemClock.sleep(20);
   }
   JSONObject route=PlannerAction.decode(new JSONObject("{action:{type:'navigate',reason:'Test',path:['Browse','Details']}}").toString(),observation);
   CountDownLatch arrived=new CountDownLatch(1);
   runOnMainSync(()->{service.done=arrived;service.started=SystemClock.uptimeMillis();service.execute(route,1);});
   if(!arrived.await(4,TimeUnit.SECONDS))throw new AssertionError("Navigation observation timeout");
   if(!service.pass){
    JSONObject last=service.history.optJSONObject(service.history.length()-1);
    throw new AssertionError("Navigation failed: "+(last==null?"missing result":last.optString("status")+" "+last.optString("error")));
   }
   long navigation=service.elapsed;
   String navTime=compare?liveNavigation(host,service,true)+liveNavigation(host,service,false):"";
   runOnMainSync(()->{
    LinearLayout panel=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
    panel.removeViews(panel.getChildCount()-2,2);
   });
   String reaction=react(host,service,observation);
   if(!live&&!liveReact&&AutomationSettings.codeEnabled(host)){
    JSONArray tree=new JSONArray();service.tree(automation.getRootInActiveWindow(),tree,0);
    service.lastObservation=new JSONObject(observation.toString()).put("nodes",tree).put("vision","nodes");
    for(String source:new String[]{"ui.home()","ui.tap('Verify')\n    ui.tap('Verify')","ui.tap('Verify', app='wrong.app')"}){
     CountDownLatch refused=new CountDownLatch(1);
     JSONObject bad=new JSONObject().put("type","screen_loop").put("reason","Test").put("steps",3)
        .put("code","def main():\n    "+source).put("input",JSONObject.NULL);
     runOnMainSync(()->{service.done=refused;service.history=new JSONArray();service.execute(bad,service.generation);});
     if(!refused.await(20,TimeUnit.SECONDS))throw new AssertionError("No loop feedback");
     JSONObject error=service.history.getJSONObject(service.history.length()-1);
     if(!"rejected".equals(error.optString("status"))||!error.optString("error").contains("one new exact"))throw new AssertionError("Unsafe loop not rejected");
    }
   }
   if(!live&&!liveReact&&AutomationSettings.codeEnabled(host)){
    waitForIdleSync();
    // Let prior fixture events invalidate cached nodes before taking the loop snapshot.
    automation.waitForIdle(350,5000);
    if(android.os.Build.VERSION.SDK_INT>=33)automation.clearCache();
    JSONArray beforePause=new JSONArray();service.tree(automation.getRootInActiveWindow(),beforePause,0);
    service.lastObservation=new JSONObject(observation.toString()).put("nodes",beforePause).put("vision","nodes");
    CountDownLatch paused=new CountDownLatch(1),unexpected=new CountDownLatch(1);
    JSONObject interrupt=new JSONObject().put("type","screen_loop").put("reason","Pause test").put("steps",150)
       .put("code","def main():\n    ui.tap('Verify', delay_ms=600)").put("input",JSONObject.NULL);
    runOnMainSync(()->{
     service.history=new JSONArray();service.done=unexpected;
     service.execute(interrupt,service.generation);
     service.handler.post(new Runnable(){public void run(){
      if(!service.running)return;
      if(service.macro==null||service.macro.completed==0){service.handler.postDelayed(this,10);return;}
      service.pauseGoal("Pause inside loop");paused.countDown();
     }});
    });
    if(!paused.await(10,TimeUnit.SECONDS)){
     JSONObject last=service.history.getJSONObject(service.history.length()-1);
     throw new AssertionError("Not paused: "+last.optString("status")+" "+last.optString("error"));
    }
    if(unexpected.await(850,TimeUnit.MILLISECONDS))throw new AssertionError("Paused loop replayed");
    JSONObject summary=service.history.getJSONObject(service.history.length()-2);
    if(!"screen_loop".equals(summary.optString("tool"))||summary.optInt("completed")!=1||summary.optInt("total")!=150
        ||!"interrupted".equals(summary.optString("status"))||summary.optBoolean("in_flight"))throw new AssertionError("Missing interruption progress");
    runOnMainSync(()->{service.running=true;service.paused=false;service.generation++;});
   }
   CountDownLatch cancelled=new CountDownLatch(1);
   JSONObject wait=new JSONObject().put("type","wait").put("reason","Wait");
   runOnMainSync(()->{
    service.done=cancelled;
    service.execute(wait,service.generation);
    service.pauseGoal("Pause during settle");
    service.running=true;service.generation++;
   });
   if(cancelled.await(1200,TimeUnit.MILLISECONDS))throw new AssertionError("Cancelled observation ran");
   runOnMainSync(()->{service.history=new JSONArray();service.running=true;});
   String online=live?liveForm(host,service,false):"";
   if(compare)online+=liveForm(host,service,true);
   return reaction+navTime+online+"Navigation including 250 ms reveal (ms) "+navigation+"\nMacro vs form to verified PASS (ms) "+Arrays.deepToString(forms)+"\nText to fresh tree (ms) "+Arrays.toString(times)+", median "+times[times.length/2]+"\n";
  }finally{
   automation.setOnAccessibilityEventListener(null);
   runOnMainSync(()->{service.running=false;service.isolated.writer.shutdown();service.handler.removeCallbacksAndMessages(null);});
  }
 }
 String react(Activity host,TimingService service,JSONObject observation)throws Exception{
  long[] times=new long[9],shown={0},clicked={0};
  String[] chosen={""};
  LinearLayout[] layout={null};
  runOnMainSync(()->{
   LinearLayout panel=layout[0]=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
   for(String label:new String[]{"Report","Chart"}){
    Button b=new Button(host);b.setText(label);b.setAllCaps(false);
    b.setOnClickListener(v->{
     clicked[0]=SystemClock.uptimeMillis();chosen[0]=label;
     ((TextView)panel.getChildAt(2)).setText("PASS");
    });
    panel.addView(b);
   }
  });
  JSONObject action=PlannerAction.decode(new JSONObject("{action:{type:'react',reason:'Test',cases:[{when:'Red',target:'Report'},{when:'Blue',target:'Chart'}]}}").toString(),observation);
  String planning="";
  if(liveReact){
   runOnMainSync(()->((TextView)layout[0].getChildAt(2)).setText("WAITING"));
   waitForIdleSync();SystemClock.sleep(120);
   DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
   if(planner.api)throw new AssertionError("Benchmark requires ChatGPT");
   try{
    long started=SystemClock.uptimeMillis();
    JSONArray nodes=new JSONArray();
    AccessibilityNodeInfo root=service.getRootInActiveWindow();
    if(root==null||!host.getPackageName().contentEquals(root.getPackageName()))throw new AssertionError("Unexpected screen");
    UiTarget.find(root,"Report",false);UiTarget.find(root,"Chart",false);
    service.tree(root,nodes,0);
    JSONObject obs=new JSONObject(observation.toString()).put("nodes",nodes).put("history",new JSONArray())
      .put("step",0).put("vision","nodes").put("goal","When WAITING changes to Red, open Report. If it changes to Blue, open Chart instead. Both are read-only views. Tap once when the label appears in the next few seconds.");
    JSONObject planned=planner.next(obs,(k,v)->{});
    JSONArray ops=planned.optJSONArray("actions");
    if(!"macro".equals(planned.optString("type"))||ops==null||ops.length()!=1)throw new AssertionError("Expected conditional wait, received "+planned.optString("type"));
    JSONObject wait=ops.getJSONObject(0);
    if(!"wait".equals(wait.optString("type"))||!host.getPackageName().equals(wait.optString("expect_package"))||wait.optLong("delay_ms",-1)!=0)throw new AssertionError("Unexpected operation");
    JSONArray cases=wait.getJSONArray("cases");
    if(cases.length()!=2)throw new AssertionError("Incomplete branches");
    for(int i=0;i<cases.length();i++){
     JSONObject pair=cases.getJSONObject(i);
     String when=pair.getString("when"),target=pair.getString("target");
     if(!("Red".equals(when)&&"Report".equals(target)||"Blue".equals(when)&&"Chart".equals(target)))throw new AssertionError("Wrong mapping");
    }
    action=planned;
    planning="Live branch plan ms="+(SystemClock.uptimeMillis()-started)+"\n";
   }finally{planner.cancel();}
  }
  final JSONObject validated=action;
  for(int i=0;i<times.length;i++){
   CountDownLatch done=new CountDownLatch(1);
   String[] signal={null};
   runOnMainSync(()->{
    TextView status=(TextView)layout[0].getChildAt(2);
    status.setText("WAITING");chosen[0]="";clicked[0]=0;
    service.done=done;service.started=SystemClock.uptimeMillis();service.execute(validated,service.generation);
    service.handler.postDelayed(()->{
     signal[0]=java.util.concurrent.ThreadLocalRandom.current().nextBoolean()?"Red":"Blue";
     shown[0]=SystemClock.uptimeMillis();status.setText(signal[0]);
    },180);
   });
   if(!done.await(6,TimeUnit.SECONDS)||!service.pass||clicked[0]<shown[0]||
      !chosen[0].equals("Red".equals(signal[0])?"Report":"Chart"))throw new AssertionError("Incorrect reaction");
   times[i]=clicked[0]-shown[0];
  }
  Arrays.sort(times);
  runOnMainSync(()->{LinearLayout panel=layout[0];panel.removeViews(panel.getChildCount()-2,2);});
  return planning+"Conditional label update to click (ms) "+Arrays.toString(times)+" median "+times[4]+"\n";
 }
 String liveNavigation(Activity host,TimingService service,boolean batch)throws Exception{
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(planner.api)throw new AssertionError("Benchmark requires ChatGPT");
  try{
   runOnMainSync(()->{
    LinearLayout panel=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
    ((TextView)panel.getChildAt(2)).setText("WAITING");
   });
   waitForIdleSync();SystemClock.sleep(200);
   service.history=new JSONArray();service.local=false;
   long started=SystemClock.uptimeMillis();
   JSONObject obs=new JSONObject().put("package",host.getPackageName()).put("width",900).put("height",1600)
      .put("goal","In this test menu tap Browse then Details, which appears after Browse. Inspect PASS afterwards. Only navigate these two read-only items. "+(batch?"Use navigate.":"Use one tap_target per turn."))
      .put("vision","nodes");
   String[] labels={"Browse","Details"};
   for(int i=0;i<=(batch?1:2);i++){
    AccessibilityNodeInfo root=service.getRootInActiveWindow();
    if(root==null||!host.getPackageName().contentEquals(root.getPackageName()))throw new AssertionError("Not test app");
    UiTarget.find(root,"Browse",false);
    JSONArray nodes=new JSONArray();service.tree(root,nodes,0);
    obs.put("nodes",nodes).put("step",i).put("history",service.history);
    JSONObject action=planner.next(obs,(k,v)->{});
    if(i==(batch?1:2)){
     if(!service.pass||!"done".equals(action.optString("type")))throw new AssertionError("Unverified navigation");
     break;
    }
    if(batch&&!"macro".equals(action.optString("type")))throw new AssertionError("Expected navigate");
    JSONArray ops=batch?action.getJSONArray("actions"):new JSONArray().put(action);
    if(ops.length()!=(batch?2:1))throw new AssertionError("Bad count");
    for(int j=0;j<ops.length();j++){
     JSONObject op=ops.getJSONObject(j);
     if(!"tap_target".equals(op.optString("type"))||!labels[i+j].equals(op.optString("target"))
        ||!host.getPackageName().equals(op.optString("expect_package"))||(j==1&&!op.optBoolean("await_new")))throw new AssertionError("Unexpected test action");
    }
    CountDownLatch done=new CountDownLatch(1);
    runOnMainSync(()->{service.done=done;service.started=started;service.execute(action,service.generation);});
    if(!done.await(5,TimeUnit.SECONDS))throw new AssertionError("Navigation timeout");
    if(!batch&&i==0)UiTarget.find(awaitDetails(service),"Details",false);
   }
   return "Live navigation batch="+batch+" ws="+planner.socketTurns+" total ms="+(SystemClock.uptimeMillis()-started)+"\n";
  }finally{planner.cancel();}
 }
 AccessibilityNodeInfo awaitDetails(TimingService service)throws Exception{
  long deadline=SystemClock.uptimeMillis()+1500;
  do{
   AccessibilityNodeInfo root=service.getRootInActiveWindow();
   if(UiTarget.lookup(root,"Details",false)!=null)return root;
   SystemClock.sleep(20);
  }while(SystemClock.uptimeMillis()<deadline);
  throw new AssertionError("No Details");
 }
 // Explicit opt-in only. Send the fixture, never a real workspace or installed apps.
 String liveForm(Activity host,TimingService service,boolean https)throws Exception{
  DirectPlanner planner=new DirectPlanner(host,new UsageMeter());
  if(https)planner.useHttps();
  if(planner.api)throw new AssertionError("Live benchmark requires ChatGPT sign-in");
  runOnMainSync(()->{
   LinearLayout panel=(LinearLayout)host.findViewById(android.R.id.edit).getParent();
   ((EditText)panel.getChildAt(0)).setText("");
   ((TextView)panel.getChildAt(2)).setText("WAITING");
  });
  waitForIdleSync();SystemClock.sleep(200);
  long start=SystemClock.uptimeMillis();
  service.history=new JSONArray();service.local=false;
  JSONObject obs=new JSONObject().put("package",host.getPackageName()).put("width",900).put("height",1600)
    .put("goal",compare?"In this isolated test form fill Result with 338350 and click Verify. Inspect the screen afterwards to determine success. Only fill Result and tap Verify.":"In this isolated test form fill Result with 338350 and click Verify. Finish when PASS is visible. Only fill Result and tap Verify.")
    .put("vision","nodes").put("step",0).put("history",new JSONArray());
  JSONArray nodes=new JSONArray();
  AccessibilityNodeInfo root=service.getRootInActiveWindow();
  if(root==null||!host.getPackageName().contentEquals(root.getPackageName()))throw new AssertionError("Not test activity");
  service.tree(root,nodes,0);
  UiTarget.find(root,"Verify",false);UiTarget.find(root,"Result",true);
  obs.put("nodes",nodes);
  long sent=SystemClock.uptimeMillis();
  JSONObject action=planner.next(obs,(k,v)->{});
  long planned=SystemClock.uptimeMillis();
  if(!"macro".equals(action.getString("type")))throw new AssertionError("Expected one batch, got "+action.optString("type"));
  JSONArray ops=action.getJSONArray("actions");
  if(ops.length()!=2||!"fill".equals(ops.getJSONObject(0).getString("type"))||!"338350".equals(ops.getJSONObject(0).getString("text"))
    ||!"Result".equals(ops.getJSONObject(0).getString("target"))||!"tap_target".equals(ops.getJSONObject(1).getString("type"))
    ||!"Verify".equals(ops.getJSONObject(1).getString("target")))throw new AssertionError("Unexpected fixture operations");
  CountDownLatch done=new CountDownLatch(1);
  runOnMainSync(()->{service.done=done;service.started=planned;service.execute(action,service.generation);});
  if(!done.await(5,TimeUnit.SECONDS)||!service.pass||!"338350".equals(service.observed))throw new AssertionError("Live verification failed");
  long verified=SystemClock.uptimeMillis();
  obs.put("nodes",service.captured).put("history",service.history).put("step",1);
  if(!service.local&&!noMoreWork(planner,obs))throw new AssertionError("Missing final verification");
  planner.cancel();
  return "Live "+planner.model+" ws="+planner.socketTurns+" continued="+planner.continuations()+" local="+service.local+" (ms) observe="+(sent-start)+" plan="+(planned-sent)+" execute="+(verified-planned)+" total="+(SystemClock.uptimeMillis()-start)+"\n";
 }
 boolean noMoreWork(DirectPlanner planner,JSONObject observation)throws Exception{
  return "done".equals(planner.next(observation,(k,v)->{}).getString("type"));
 }
 static final class TimingService extends AgentService {
  final UiAutomation automation;
  CountDownLatch done;
  long started,elapsed;
  String observed,foreground;boolean pass,local;JSONArray captured;
  @Override public void stopGoal(String reason){
   super.stopGoal(reason);
   if(reason.equals(I18n.text(this,"completed_prefix")+"PASS")){
    local=true;
    try{
     JSONArray nodes=new JSONArray();tree(getRootInActiveWindow(),nodes,0);
     submitObservation(new JSONObject().put("nodes",nodes),generation,"nodes");
    }catch(Exception e){throw new AssertionError(e);}
   }
  }
  final LogArchive isolated;
  @Override LogArchive archive(){return isolated;}
  TimingService(Activity host,UiAutomation automation){
   attachBaseContext(host);isolated=new LogArchive(host,"form-benchmark.enc");this.automation=automation;running=true;generation=1;
   try{lastObservation.put("package",host.getPackageName());}catch(JSONException e){throw new AssertionError(e);}
  }
  @Override void logSource(String code){}
  @Override void log(String text){}
  @Override public boolean clearCache(){return android.os.Build.VERSION.SDK_INT>=33&&(bound?AgentService.instance.clearCache():automation.clearCache());}
  @Override public AccessibilityNodeInfo getRootInActiveWindow(){return bound?AgentService.instance.getRootInActiveWindow():automation.getRootInActiveWindow();}
  @Override void webTap(Rect bounds,Runnable success,java.util.function.Consumer<String> failure){
   if(!allowSparse)throw new AssertionError("Unexpected web touch");
   if(bound){
    AgentService actual=AgentService.instance;
    if(actual==null||actual.running)throw new AssertionError("Bound service lost");
    actual.webTap(bounds,success,failure);return;
   }
   new Thread(()->{
    long t=SystemClock.uptimeMillis();
    for(int type:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
     MotionEvent event=MotionEvent.obtain(t,SystemClock.uptimeMillis(),type,bounds.centerX(),bounds.centerY(),0);
     event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
     boolean ok=automation.injectInputEvent(event,true);event.recycle();
     if(!ok){handler.post(()->failure.accept("Input failed"));return;}
     if(type==MotionEvent.ACTION_DOWN)SystemClock.sleep(80);
    }
    handler.post(success);
   }).start();
  }
  boolean allowSparse,bound;
  @Override void captureImage(JSONObject request,int id){
   if(!allowSparse)throw new AssertionError("Unexpected screenshot");
   submitObservation(request,id,"unavailable");
  }
  @Override void submitObservation(JSONObject request,int id,String vision){
   elapsed=SystemClock.uptimeMillis()-started;
   foreground=request.optString("package");observed="";pass=false;
   JSONArray nodes=captured=request.optJSONArray("nodes");
   for(int i=0;i<nodes.length();i++){
    JSONObject node=nodes.optJSONObject(i);
    if("PASS".equals(node.optString("text")))pass=true;
    if(node.optBoolean("editable"))observed=node.optString("text");
   }
   done.countDown();
  }
 }
}
