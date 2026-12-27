package dev.androiduse;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

public final class LiveActivity extends Activity {
 static void open(Context c){
  c.startActivity(new Intent(c,LiveActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP));
 }
 final Handler handler=new Handler(Looper.getMainLooper());
 LinearLayout page;
 String previous="",error="";
 String t(String key){String id="live_"+key;return I18n.text(this,id);}
 final Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,700);}};
 protected void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
  ScrollView scroll=new ScrollView(this);page=Ui.column(this);scroll.addView(page);
  int p=Ui.dp(this,22);page.setPadding(p,p+Ui.dp(this,32),p,p+Ui.dp(this,36));
  page.setBackgroundColor(Ui.BG);setContentView(scroll);
 }
 protected void onResume(){
  super.onResume();
  AgentService agent=AgentService.instance;
  if(agent!=null&&agent.running)agent.pauseGoal(t("paused"));
  handler.post(tick);
 }
 protected void onPause(){handler.removeCallbacks(tick);super.onPause();}
 void toggle(boolean radio){
  error="";
  LiveMonitor m=LiveMonitor.current;
  if(radio&&m!=null&&m.ble!=null){m.ble.close();m.ble=null;m.prune();}
  else if(!radio&&m!=null&&m.wifi!=null){m.wifi.close();m.wifi=null;m.prune();}
  else if(AgentService.instance==null)error=t("service");
  else if(!radio)LiveMonitor.get(this).wifi=new LiveWifi(getApplicationContext());
  else if(Build.VERSION.SDK_INT>=31&&(checkSelfPermission("android.permission.BLUETOOTH_CONNECT")!=PackageManager.PERMISSION_GRANTED||
      checkSelfPermission("android.permission.BLUETOOTH_ADVERTISE")!=PackageManager.PERMISSION_GRANTED)){
   requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_ADVERTISE"},4);return;
  }else LiveMonitor.get(this).ble=new LiveBle(getApplicationContext());
  render();
 }
 public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
  super.onRequestPermissionsResult(code,permissions,grants);
  if(code==4&&grants.length==2&&grants[0]==0&&grants[1]==0)toggle(true);
  else error=t("radio");
 }
 void render(){
  LiveMonitor m=LiveMonitor.current;
  if(m!=null){
   if(m.wifi!=null&&m.wifi.failed){m.wifi=null;error=t("network");}
   if(m.ble!=null&&m.ble.failed){m.ble=null;error=t("radio");}
   m.prune();m=LiveMonitor.current;
  }
  LiveWifi wifi=m==null?null:m.wifi;
  LiveBle ble=m==null?null:m.ble;
  String state=error+" "+(wifi==null?"off":wifi.link+" "+wifi.viewers)+" "+(ble==null?"off":ble.link+" "+ble.viewers);
  if(previous.equals(state))return;
  previous=state;page.removeAllViews();
  LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);
  top.addView(Ui.text(this,t("title"),24,Ui.TEXT,true),new LinearLayout.LayoutParams(0,-2,1));
  Button dismiss=Ui.button(this,"×",false,this::finish);dismiss.setContentDescription(I18n.text(this,"close_menu"));top.addView(dismiss);Ui.block(page,top);
  Ui.block(page,Ui.text(this,t("notice"),14,Ui.MUTED,false));
  if(!error.isEmpty())Ui.block(page,Ui.text(this,error,15,Ui.TEXT,true));
  if(m!=null)Ui.block(page,Ui.button(this,t("all"),true,()->{LiveMonitor.stop();render();}));
  card(false,wifi!=null,wifi==null?null:wifi.link,wifi==null?0:wifi.viewers);
  card(true,ble!=null,ble==null?null:ble.link,ble==null?0:ble.viewers);
 }
 void card(boolean radio,boolean on,String link,int count){
  LinearLayout box=Ui.card(this);Ui.block(page,box);
  if(on){
   box.addView(Ui.text(this,(radio?"Bluetooth LE":"Wi-Fi")+"   /   "+t("viewers")+"  "+count,16,Ui.TEXT,true));
   if(link==null)box.addView(Ui.text(this,t("starting"),14,Ui.MUTED,false));
   else{
    try{
     BitMatrix matrix=new QRCodeWriter().encode(link,BarcodeFormat.QR_CODE,720,720);
     Bitmap bitmap=Bitmap.createBitmap(720,720,Bitmap.Config.RGB_565);
     int[] row=new int[720];
     for(int y=0;y<720;y++){
      for(int x=0;x<720;x++)row[x]=matrix.get(x,y)?Color.BLACK:Color.WHITE;
      bitmap.setPixels(row,0,720,0,y,720,1);
     }
     ImageView qr=new ImageView(this);qr.setImageBitmap(bitmap);
     box.addView(qr,new LinearLayout.LayoutParams(-1,Ui.dp(this,250)));
    }catch(WriterException ignored){}
    box.addView(Ui.button(this,t("copy"),false,()->{
     ClipData clip=ClipData.newPlainText("Live Monitor",link);
     PersistableBundle extras=new PersistableBundle();extras.putBoolean("android.content.extra.IS_SENSITIVE",true);
     clip.getDescription().setExtras(extras);
     getSystemService(ClipboardManager.class).setPrimaryClip(clip);
     Toast.makeText(this,t("copied"),Toast.LENGTH_SHORT).show();
    }));
   }
   Ui.gap(box,8);
  }
  Button toggle=Ui.button(this,t(on?"stop":radio?"ble":"wifi"),!on,()->toggle(radio));
  toggle.setFilterTouchesWhenObscured(true);box.addView(toggle);
 }
}
