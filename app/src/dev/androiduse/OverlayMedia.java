package dev.androiduse;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebResourceResponse;
import java.io.*;
import java.util.*;

/** A temporary read grant for one user-picked media file. No URI enters the page or planner. */
public final class OverlayMedia extends Activity {
 private String session;
 protected void onCreate(Bundle state){
  super.onCreate(state);
  session=getIntent().getStringExtra("session");
  if(owner()==null){finish();return;}
  if(state==null){
   Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","video/*"});
   try{startActivityForResult(intent,1);}catch(ActivityNotFoundException e){deliver(null);}
  }
 }
 private WebOverlay owner(){
  AgentService service=AgentService.instance;
  WebOverlay active=service==null?null:service.web;
  return active!=null&&active.session.equals(session)&&active.picking?active:null;
 }
 protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  deliver(request==1&&result==RESULT_OK&&data!=null?data.getData():null);
 }
 private void deliver(Uri uri){
  WebOverlay current=owner();
  if(current==null||uri==null){if(current!=null)current.picked(null,false);finish();return;}
  // The provider's temporary URI grant expires when this activity finishes.
  new Thread(()->{
   Source selected=null;
   try{selected=new Source(getApplicationContext(),uri);}catch(Exception ignored){}
   Source result=selected;
   runOnUiThread(()->{
    if(owner()==current)current.picked(result,result==null);
    else if(result!=null)result.close();
    finish();
   });
  },"Overlay-media").start();
 }
 static final class Source {
  final FileInputStream file;
  final long size,offset;
  final String type;
  Source(Context context,Uri uri)throws IOException{
   ContentResolver resolver=context.getContentResolver();
   if(!"content".equals(uri.getScheme())||context.getPackageName().equals(uri.getAuthority())||uri.getAuthority()==null||uri.getAuthority().startsWith(context.getPackageName()+"."))throw new IOException();
   type=resolver.getType(uri);
   if(type==null||!type.matches("(audio|video)/[a-zA-Z0-9.+_-]{1,70}"))throw new IOException();
   android.content.res.AssetFileDescriptor fd=resolver.openAssetFileDescriptor(uri,"r");
   if(fd==null)throw new IOException();
   try{
    size=fd.getLength();offset=fd.getStartOffset();
    if(size<=0)throw new IOException();
    file=fd.createInputStream();
   }catch(IOException|RuntimeException e){fd.close();throw e;}
  }
  void close(){try{file.close();}catch(IOException ignored){}}
  WebResourceResponse open(String range)throws Exception{
    long start=0,end=size-1;
    Map<String,String> headers=new HashMap<>();
    headers.put("Cache-Control","no-store");
    headers.put("X-Content-Type-Options","nosniff");
    boolean partial=range!=null&&range.matches("bytes=[0-9]{1,18}-[0-9]{0,18}");
    if(partial){
     int dash=range.indexOf('-');
     start=Long.parseLong(range.substring(6,dash));
     if(dash<range.length()-1)end=Math.min(end,Long.parseLong(range.substring(dash+1)));
     if(start>end)throw new IOException();
     headers.put("Content-Range","bytes "+start+"-"+end+"/"+size);
    }
    headers.put("Content-Length",Long.toString(end-start+1));
    headers.put("Accept-Ranges","bytes");
    // Android WebView seeks the supplied stream to the requested range itself.
    // Each connection needs an independent cursor over the original file.
    final long limit=end+1;
    InputStream body=new InputStream(){
     long position;
     public long skip(long n){long delta=Math.min(Math.max(0,n),limit-position);position+=delta;return delta;}
     public int available(){return (int)Math.min(Integer.MAX_VALUE,limit-position);}
     public int read()throws IOException{byte[] one=new byte[1];return read(one,0,1)==1?one[0]&255:-1;}
     public int read(byte[] bytes,int off,int len)throws IOException{
      if(len==0)return 0;
      if(position>=limit)return -1;
      int n=file.getChannel().read(java.nio.ByteBuffer.wrap(bytes,off,(int)Math.min(limit-position,len)),offset+position);
      if(n>0)position+=n;
      return n;
     }
    };
    return new WebResourceResponse(type,null,partial?206:200,partial?"Partial Content":"OK",headers,body);
  }
 }
}
