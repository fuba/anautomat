package dev.androiduse;

import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Context;
import android.os.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import static android.bluetooth.BluetoothGatt.*;

final class LiveBle extends BluetoothGattServerCallback {
 static final UUID STREAM=UUID.fromString("9580e4b6-aea1-40b3-a4a6-7eb769107121");
 static final UUID CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
 final UUID id=UUID.randomUUID();
 final byte[] key=LiveMonitor.secret();
 final BluetoothGattCharacteristic stream=new BluetoothGattCharacteristic(STREAM,
    BluetoothGattCharacteristic.PROPERTY_WRITE|BluetoothGattCharacteristic.PROPERTY_NOTIFY,BluetoothGattCharacteristic.PERMISSION_WRITE);
 final BluetoothGattDescriptor ccc=new BluetoothGattDescriptor(CCC,BluetoothGattDescriptor.PERMISSION_WRITE);
 final Map<BluetoothDevice,Peer> peers=new HashMap<>();
 final HandlerThread thread=new HandlerThread("Live-BLE");
 final Handler worker;
 BluetoothGattServer server;
 BluetoothLeAdvertiser advertiser;
 volatile boolean failed,closed;
 volatile String link;
 volatile int viewers;
 static final class Peer {
  boolean valid,enabled,sending;
  int size=20;
  final ArrayDeque<byte[]> queue=new ArrayDeque<>();
 }
 final AdvertiseCallback callback=new AdvertiseCallback(){
  public void onStartSuccess(AdvertiseSettings settings){
   if(!closed)link="https://fuba.github.io/anautomat/live/#"+id+"."+LiveMonitor.hex(key);
   else try{advertiser.stopAdvertising(this);}catch(Exception ignored){}
  }
  public void onStartFailure(int code){fail();}
 };
 LiveBle(Context ctx){
  thread.start();worker=new Handler(thread.getLooper());
  worker.post(()->{
   try{
    BluetoothManager manager=ctx.getSystemService(BluetoothManager.class);
    advertiser=manager.getAdapter().getBluetoothLeAdvertiser();
    if(advertiser==null){fail();return;}
    server=manager.openGattServer(ctx,this);
    BluetoothGattService service=new BluetoothGattService(id,BluetoothGattService.SERVICE_TYPE_PRIMARY);
    stream.addDescriptor(ccc);service.addCharacteristic(stream);
    if(server==null||!server.addService(service))fail();
   }catch(Exception unavailable){fail();}
  });
  worker.postDelayed(()->{if(link==null)fail();},15000);
 }
 public void onServiceAdded(int status,BluetoothGattService service){
  worker.post(()->{
   if(closed)return;
   if(status!=GATT_SUCCESS){fail();return;}
   try{
    AdvertiseData data=new AdvertiseData.Builder().addServiceUuid(new ParcelUuid(id)).build();
    advertiser.startAdvertising(new AdvertiseSettings.Builder().setConnectable(true)
      .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY).build(),data,callback);
   }catch(Exception denied){fail();}
  });
 }
 public void onConnectionStateChange(BluetoothDevice d,int status,int state){
  worker.post(()->{
   if(closed)return;
   peers.remove(d);count();
   if(state!=BluetoothProfile.STATE_CONNECTED||status!=GATT_SUCCESS)return;
   if(peers.size()>=5){drop(d);return;}
   Peer p=new Peer();peers.put(d,p);
   worker.postDelayed(()->{if(!closed&&peers.get(d)==p&&!p.enabled)drop(d);},20000);
  });
 }
 public void onMtuChanged(BluetoothDevice d,int mtu){
  worker.post(()->{Peer p=peers.get(d);if(p!=null)p.size=Math.max(20,Math.min(512,mtu-3));});
 }
 void count(){int n=0;for(Peer p:peers.values())if(p.enabled)n++;viewers=n;}
 void drop(BluetoothDevice d){
  peers.remove(d);count();
  try{server.cancelConnection(d);}catch(Exception ignored){}
 }
 void reply(BluetoothDevice d,int request,boolean ok){
  try{server.sendResponse(d,request,ok?GATT_SUCCESS:GATT_FAILURE,0,null);}catch(Exception ignored){drop(d);}
 }
 public void onCharacteristicWriteRequest(BluetoothDevice d,int req,BluetoothGattCharacteristic c,
     boolean prepared,boolean respond,int offset,byte[] value){
  worker.post(()->{
   if(closed)return;
   Peer p=peers.get(d);
   boolean ok=p!=null&&STREAM.equals(c.getUuid())&&!prepared&&respond&&offset==0&&value!=null&&MessageDigest.isEqual(key,value);
   if(respond)reply(d,req,ok);
   if(ok)p.valid=true;else drop(d);
  });
 }
 public void onDescriptorWriteRequest(BluetoothDevice d,int req,BluetoothGattDescriptor desc,
     boolean prepared,boolean respond,int offset,byte[] value){
  worker.post(()->{
   if(closed)return;
   Peer p=peers.get(d);
   boolean enable=Arrays.equals(value,BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
   boolean ok=p!=null&&p.valid&&CCC.equals(desc.getUuid())&&!prepared&&respond&&offset==0
      &&(enable||Arrays.equals(value,BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE));
   if(respond)reply(d,req,ok);
   if(!ok){drop(d);return;}
   p.enabled=enable;count();
   if(enable)enqueue(d,p,System.currentTimeMillis()+" LIVE CONNECTED\n");
   else p.queue.clear();
  });
 }
 public void onNotificationSent(BluetoothDevice d,int status){
  worker.post(()->{
   Peer p=peers.get(d);if(p==null||closed)return;
   if(status!=GATT_SUCCESS){drop(d);return;}
   p.sending=false;pump(d,p);
  });
 }
 void send(String line){
  if(!closed)worker.post(()->{
   for(BluetoothDevice d:new ArrayList<>(peers.keySet())){
    Peer p=peers.get(d);if(p!=null&&p.enabled)enqueue(d,p,line);
   }
  });
 }
 void enqueue(BluetoothDevice d,Peer p,String line){
  byte[] bytes=line.getBytes(StandardCharsets.UTF_8);
  if(p.queue.size()>96){drop(d);return;}
  for(int i=0;i<bytes.length;i+=p.size)p.queue.add(Arrays.copyOfRange(bytes,i,Math.min(bytes.length,i+p.size)));
  pump(d,p);
 }
 void pump(BluetoothDevice d,Peer p){
  if(closed||p.sending||p.queue.isEmpty())return;
  byte[] part=p.queue.remove();
  try{
   if(Build.VERSION.SDK_INT>=33)p.sending=server.notifyCharacteristicChanged(d,stream,false,part)==BluetoothStatusCodes.SUCCESS;
   else{stream.setValue(part);p.sending=server.notifyCharacteristicChanged(d,stream,false);}
   if(!p.sending)drop(d);
  }catch(Exception denied){drop(d);}
 }
 void fail(){failed=true;close();}
 void close(){
  if(closed)return;
  closed=true;
  worker.post(()->{
   try{if(advertiser!=null)advertiser.stopAdvertising(callback);}catch(Exception ignored){}
   try{if(server!=null)server.close();}catch(Exception ignored){}
   peers.clear();viewers=0;thread.quit();
  });
 }
}
