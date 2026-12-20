package dev.androiduse;

import android.graphics.Bitmap;
import org.json.*;

/** One in-memory preview. Never put pixel arrays in history, archives or Starlark. */
final class GameFrame {
 static final int EDGE=640;
 final String pkg;
 final int width,height,w,h,step;
 final int[] pixels;

 static boolean eligible(JSONObject request,boolean textured){
  String pkg=request.optString("package","");
  if(pkg.isEmpty()||pkg.equals("null")||pkg.equals("android")||pkg.startsWith("com.android.")
      ||pkg.equals("dev.androiduse")||pkg.contains("permissioncontroller")||pkg.contains("packageinstaller"))return false;
  JSONArray nodes=request.optJSONArray("nodes");
  if(nodes==null||nodes.length()>=350)return false;
  boolean visual=false;
  int labels=0;
  for(int i=0;i<nodes.length();i++){
   JSONObject n=nodes.optJSONObject(i);
   if(n==null||n.optBoolean("password")||n.optBoolean("editable"))return false;
   visual|=n.optBoolean("visual");
   if(!n.optString("text").isEmpty()||!n.optString("description").isEmpty()||!n.optString("hint").isEmpty())labels++;
  }
  return labels<3&&(visual||textured);
 }

 GameFrame(Bitmap preview,JSONObject request)throws JSONException{
  width=request.getInt("width");height=request.getInt("height");
  pkg=request.getString("package");step=request.getInt("step");
  w=preview.getWidth();h=preview.getHeight();
  pixels=new int[w*h];
  preview.getPixels(pixels,0,w,0,0,w,h);
 }

 boolean sameScreen(GameFrame other){
  return other!=null&&pkg.equals(other.pkg)&&width==other.width&&height==other.height&&w==other.w&&h==other.h;
 }

 // Compare uncompressed samples. A single distant change can force a full refresh.
 VisionBox changes(GameFrame old){
  if(!sameScreen(old)||step!=old.step+1)return null;
  int left=w,top=h,right=-1,bottom=-1;
  for(int i=0;i<pixels.length;i++){
   if(pixels[i]==old.pixels[i])continue;
   int u=i%w,v=i/w;
   left=Math.min(left,u);right=Math.max(right,u);
   top=Math.min(top,v);bottom=v;
  }
  if(right<0)return null;
  left=Math.max(0,left-16);top=Math.max(0,top-16);
  right=Math.min(w,right+17);bottom=Math.min(h,bottom+17);
  if((right-left)*(bottom-top)>w*h/4)return null;
  return new VisionBox(left,top,right-left,bottom-top);
 }

 // Called only when the same socket can reference the previous full image.
 boolean patch(GameFrame old,JSONArray content)throws Exception{
  VisionBox box=changes(old);
  if(box==null||content.length()!=2)return false;
  JSONObject image=content.getJSONObject(1),text=content.getJSONObject(0);
  Bitmap crop=Bitmap.createBitmap(pixels,box.y*w+box.x,w,box.w,box.h,Bitmap.Config.ARGB_8888);
  try{
   JSONObject encoded=new JSONObject();
   AgentService.compressFrame(crop,encoded,true);
   String url="data:image/jpeg;base64,"+encoded.getString("image");
   if(url.length()+256>=image.getString("image_url").length())return false;
   JSONObject data=new JSONObject(text.getString("text"));
   data.put("changed_rect",new JSONArray(new int[]{box.x,box.y,box.w,box.h}));
   text.put("text",data.toString());
   image.put("image_url",url);
   return true;
  }finally{crop.recycle();}
 }

 static final class Icon {
  final GameFrame base;
  final VisionBox box;
  final int count;
  int completed;
  private boolean checked;
  boolean inFlight;
  Icon(GameFrame base,JSONObject action)throws Exception{
   this.base=base;
   box=VisionBox.read(action,base.w,base.h);
   count=action.getInt("count");
  }

  private static int distance(int a,int b){
   return Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))+Math.abs((a&255)-(b&255));
  }

  // Look for one high-contrast template. Scan the entire preview to reject duplicates.
  // A changed icon, a weak match, or a large displacement hands control back.
  VisionBox locate(GameFrame frame){
   if(!base.sameScreen(frame))return null;
   if(!checked){
    if(search(base)==null)return null;
    checked=true;
   }
   return search(frame);
  }

  private VisionBox search(GameFrame frame){
   int stride=base.w,origin=box.y*stride+box.x;
   int a=origin,b=origin;
   for(int pass=0;pass<2;pass++){
    int far=0;
    for(int y=0;y<box.h;y+=2)for(int x=0;x<box.w;x+=2){
     int p=origin+y*stride+x,d=distance(base.pixels[a],base.pixels[p]);
     if(d>far){far=d;b=p;}
    }
    if(far<150)return null;
    if(pass==0)a=b;
   }
   int best=Integer.MAX_VALUE,bx=-1,by=-1,work=0;
   for(int y=0;y<=frame.h-box.h;y++)for(int x=0;x<=frame.w-box.w;x++){
    int offset=y*stride+x-origin;
    if(distance(frame.pixels[a+offset],base.pixels[a])>40||distance(frame.pixels[b+offset],base.pixels[b])>40)continue;
    int sum=0,limit=box.w*box.h*9;
    for(int v=0;v<box.h&&sum<=limit;v++){
     // Bound repeated-pattern inputs, including deliberately unhelpful textures.
     work+=box.w;
     if(work>4000000)return null;
     int start=origin+v*stride;
     for(int k=start;k<start+box.w;k++)sum+=distance(base.pixels[k],frame.pixels[k+offset]);
    }
    if(sum>limit)continue;
    if(bx>=0&&(Math.abs(bx-x)>box.w/4||Math.abs(by-y)>box.h/4))return null;
    if(sum<best){best=sum;bx=x;by=y;}
   }
   if(bx<0||Math.abs(bx-box.x)>32||Math.abs(by-box.y)>32)return null;
   return new VisionBox(bx,by,box.w,box.h);
  }
 }
}
