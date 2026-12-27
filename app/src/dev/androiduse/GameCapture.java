package dev.androiduse;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import java.nio.ByteBuffer;

public final class GameCapture extends Service {
 MediaProjection projection;
 VirtualDisplay display;
 ImageReader reader;
 HandlerThread thread;
 GameSession session;
 public IBinder onBind(Intent intent){return null;}
 public int onStartCommand(Intent i,int flags,int startId){
  AgentService agent=AgentService.instance;
  if(i==null||agent==null||agent.gameSession==null||!agent.gameSession.matches(i)){
   if(session==null)stopSelf();
   return START_NOT_STICKY;
  }
  if("stop".equals(i.getAction())){agent.gameSession.interrupt();return START_NOT_STICKY;}
  if(session!=null)return START_NOT_STICKY;
  session=agent.gameSession;
  try{
   String name=I18n.text(this,session.loop==null?"game_title":"decision_title");
   getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("capture",name,NotificationManager.IMPORTANCE_LOW));
   Intent stop=new Intent(this,GameCapture.class).setAction("stop").putExtra("session",session.token);
   PendingIntent action=PendingIntent.getService(this,77,stop,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   Notification n=new Notification.Builder(this,"capture").setSmallIcon(android.R.drawable.ic_media_play)
    .setContentTitle(name).setContentText(session.pkg).setOngoing(true)
    .addAction(new Notification.Action.Builder(null,I18n.text(this,"game_stop"),action).build()).build();
   startForeground(77,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
   Intent grant=i.getParcelableExtra("grant");
   projection=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,grant);
   projection.registerCallback(new MediaProjection.Callback(){
    public void onStop(){if(session.active())session.interrupt();}
   },agent.handler);
   int w=session.width,h=session.height;
   reader=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
   thread=new HandlerThread("Game-frames");thread.start();
   reader.setOnImageAvailableListener(this::frame,new Handler(thread.getLooper()));
   display=projection.createVirtualDisplay("Game",w,h,getResources().getDisplayMetrics().densityDpi,
       DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,null);
   if(display==null)throw new IllegalStateException();
   session.start(this,i.getBooleanExtra("advice",false));
  }catch(Exception e){session.interrupt();stopSelf();}
  return START_NOT_STICKY;
 }
 private long last;
 private int[] pixels;
 private void frame(ImageReader source){
  try(Image image=source.acquireLatestImage()){
   long now=SystemClock.uptimeMillis();
   if(image==null||now-last<28||!session.ready||!session.pending.compareAndSet(false,true))return;
   last=now;
   int w=image.getWidth(),h=image.getHeight();
   if(pixels==null)pixels=new int[w*h];
   Image.Plane plane=image.getPlanes()[0];
   ByteBuffer b=plane.getBuffer();
   int rowStride=plane.getRowStride(),pixelStride=plane.getPixelStride();
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int pos=y*rowStride+x*pixelStride;
    pixels[y*w+x]=Color.rgb(b.get(pos)&255,b.get(pos+1)&255,b.get(pos+2)&255);
   }
   if(session.loop!=null){
    Bitmap bitmap=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
    try{if(!bitmap.compress(Bitmap.CompressFormat.JPEG,65,out))throw new IllegalStateException();}
    finally{bitmap.recycle();}
    String jpeg=android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
    session.agent.handler.post(()->session.loop.frame(jpeg,now));
    return;
   }
   org.json.JSONObject data=session.sensors.read(pixels,w,h,now-session.started);
   session.agent.handler.post(()->session.frame(data,now));
  }catch(Exception e){session.agent.handler.post(()->{if(session.active())session.interrupt();});}
 }
 public void onDestroy(){
  if(session!=null&&session.active())session.interrupt();
  if(reader!=null)reader.setOnImageAvailableListener(null,null);
  if(display!=null)display.release();
  if(projection!=null)projection.stop();
  if(reader!=null)reader.close();
  if(thread!=null)thread.quitSafely();
  super.onDestroy();
 }
}
