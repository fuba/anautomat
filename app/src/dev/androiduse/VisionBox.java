package dev.androiduse;

import java.io.IOException;
import org.json.*;

/** Half-open pixel bounds. Model requests use the advertised preview grid only. */
final class VisionBox {
 final int x,y,w,h;
 VisionBox(int x,int y,int w,int h){this.x=x;this.y=y;this.w=w;this.h=h;}

 private static int number(JSONObject a,String key)throws Exception{
  Object value=a.get(key);
  if(!(value instanceof Number)||((Number)value).doubleValue()!=((Number)value).intValue())
   throw new IOException("Expected whole pixels");
  return ((Number)value).intValue();
 }

 static VisionBox read(JSONObject a,int width,int height)throws Exception{
  VisionBox box=new VisionBox(number(a,"x"),number(a,"y"),number(a,"w"),number(a,"h"));
  if(box.x<0||box.y<0||box.w<4||box.h<4||box.x>width-box.w||box.y>height-box.h)
   throw new IOException("Rectangle outside preview");
  return box;
 }

 static JSONObject validate(JSONObject a,JSONObject screen)throws Exception{
  boolean icon=a.getString("type").equals("tap_icon");
  String pkg=screen.optString("package","");
  if(!screen.optBoolean("game_preview")||!"image".equals(screen.optString("vision"))||screen.has("region_x")
     ||pkg.isEmpty()||pkg.equals("null")||!(a.get("reason") instanceof String)||a.length()!=(icon?7:6))
   throw new IOException("Requires a current game preview");
  int pw=screen.getInt("preview_width"),ph=screen.getInt("preview_height");
  VisionBox box=read(a,pw,ph);
  if(icon){
   int count=number(a,"count");
   if(box.w<12||box.h<12||box.w>128||box.h>128||count<1||count>6)
    throw new IOException("Use a distinctive 12-128 pixel icon and 1-6 taps");
   if(count>1){
    String goal=screen.optString("goal");
    String pattern="(?i)(?<![0-9])"+count+"\\s*(?:times\\b|回)";
    if(screen.has("follow_ups")||!java.util.regex.Pattern.compile(pattern).matcher(goal).find())
     throw new IOException("Repeat count must be explicit in the goal");
   }
  }else if((long)box.w*box.h*2>(long)pw*ph)throw new IOException("Use inspect_screen for large areas");
  return a;
 }

 VisionBox nativeBox(int pw,int ph,int width,int height){
  int left=(int)((long)x*width/pw),top=(int)((long)y*height/ph);
  int right=(int)(((long)(x+w)*width+pw-1)/pw),bottom=(int)(((long)(y+h)*height+ph-1)/ph);
  return new VisionBox(left,top,right-left,bottom-top);
 }
}
