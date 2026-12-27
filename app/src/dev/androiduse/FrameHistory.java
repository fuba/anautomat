package dev.androiduse;

import java.util.*;
import org.json.*;

/** Bounded, volatile JPEG samples. Keep dense recent evidence for post-failure review. */
final class FrameHistory {
 private final ArrayDeque<JSONObject> ring=new ArrayDeque<>();
 private int chars;
 void add(long time,String data)throws JSONException{
  ring.add(new JSONObject().put("ms",time).put("data",data));
  chars+=data.length();
  while(!ring.isEmpty()&&(time-ring.peek().getLong("ms")>30000||chars>12000000))
   chars-=ring.remove().getString("data").length();
 }
 JSONArray recent(long now)throws JSONException{
  JSONArray content=new JSONArray();
  JSONObject previous=null;
  for(Iterator<JSONObject> it=ring.descendingIterator();it.hasNext();){
   JSONObject f=it.next();
   if(now-f.getLong("ms")>=100){previous=f;break;}
  }
  if(previous!=null)image(content,previous);
  image(content,ring.getLast());
  return content;
 }
 private void image(JSONArray out,JSONObject f)throws JSONException{
  out.put(new JSONObject().put("type","input_text").put("text",f.getLong("ms")+" ms"));
  out.put(new JSONObject().put("type","input_image").put("image_url","data:image/jpeg;base64,"+f.getString("data")));
 }
 JSONArray review()throws JSONException{
  List<JSONObject> all=new ArrayList<>(ring);
  JSONArray out=new JSONArray();
  int n=all.size(),last=-1,total=0;
  for(int i=0;i<16&&n>0;i++){
   int index=n<=16?i:(int)Math.round((n-1)*(1-Math.pow(1-i/15.0,2)));
   if(index>=n||index==last)continue;
   JSONObject f=all.get(index);
   if(total+f.getString("data").length()>700000)continue;
   total+=f.getString("data").length();out.put(f);last=index;
  }
  return out;
 }
}
