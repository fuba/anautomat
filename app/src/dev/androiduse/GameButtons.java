package dev.androiduse;

import java.io.IOException;
import org.json.*;

/** A fixed set of preview buttons. Controller output can select a subset, never new coordinates. */
final class GameButtons {
 static final int MAX=5,MAX_MS=1500;
 final int[] x,y,hold,start;
 private GameButtons(int n){x=new int[n];y=new int[n];hold=new int[n];start=new int[n];}

 static GameButtons read(JSONObject action,JSONObject screen)throws Exception{
  return read(action,screen,false);
 }
 static GameButtons read(JSONObject action,JSONObject screen,boolean decision)throws Exception{
  String pkg=screen.optString("package","");
  if((!decision&&!screen.optBoolean("game_preview"))||screen.has("region_x")||!"image".equals(screen.optString("vision"))
      ||pkg.isEmpty()||pkg.equals("null"))throw new IOException("Full screen required");
  int w=screen.getInt("width"),h=screen.getInt("height");
  int pw=screen.has("preview_width")?screen.getInt("preview_width"):w;
  int ph=screen.has("preview_height")?screen.getInt("preview_height"):h;
  if(screen.has("preview_width")!=screen.has("preview_height")||(!decision&&!screen.has("preview_width")))
   throw new IOException("Incomplete preview size");
  JSONArray buttons=action.getJSONArray("buttons");
  int n=buttons.length();
  if(n<(decision?1:2)||n>MAX||pw<=0||ph<=0||w<pw||h<ph)throw new IOException("Invalid button count or image dimensions");
  GameButtons result=new GameButtons(n);
  for(int i=0;i<n;i++){
   JSONObject b=buttons.getJSONObject(i);
   if(b.length()!=4||!(b.get("x") instanceof Integer)||!(b.get("y") instanceof Integer)
       ||!(b.get("hold_ms") instanceof Integer)||!(b.get("start_ms") instanceof Integer))
    throw new IOException("Expected integer x, y, start_ms and hold_ms");
   int x=b.getInt("x"),y=b.getInt("y"),ms=b.getInt("hold_ms"),at=b.getInt("start_ms");
   if(x<0||x>=pw||y<0||y>=ph||ms<32||ms>MAX_MS||at<0||at>MAX_MS-ms
      ||(i==0?at!=0:at>=result.hold[0]))throw new IOException("Buttons must overlap the first press within 1500 ms");
   result.x[i]=(int)((x+.5)*w/pw);result.y[i]=(int)((y+.5)*h/ph);result.hold[i]=ms;result.start[i]=at;
   for(int j=0;j<i;j++)if(result.x[i]==result.x[j]&&result.y[i]==result.y[j]
      &&at<=result.start[j]+result.hold[j]&&result.start[j]<=at+ms)throw new IOException("Overlapping duplicate button");
  }
  return result;
 }

 int mask(String command){
  if(command.isEmpty()||command.length()>x.length*2-1||command.length()%2==0)return 0;
  int result=0;
  for(int i=0;i<command.length();i+=2){
   int index=command.charAt(i)-'A';
   if(index<0||index>=x.length||(i>0&&command.charAt(i-1)!='+')||(result&(1<<index))!=0)return 0;
   result|=1<<index;
  }
  return (result&1)==0?0:result;
 }
}
