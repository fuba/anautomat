package dev.androiduse;

import android.accessibilityservice.GestureDescription;
import android.graphics.*;
import android.view.Display;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;
import java.io.IOException;

final class GameGesture {
 static GestureDescription build(AgentService agent,String pkg,GameButtons buttons,int mask)throws Exception{
  return build(agent,pkg,buttons,mask,-1);
 }
 static GestureDescription build(AgentService agent,String pkg,GameButtons buttons,int mask,int window)throws Exception{
  AccessibilityNodeInfo root=agent.getRootInActiveWindow();
  Point size=new Point();
  agent.getSystemService(android.hardware.display.DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealSize(size);
  if(root==null||!pkg.contentEquals(String.valueOf(root.getPackageName()))
      ||size.x!=agent.screenWidth||size.y!=agent.screenHeight
      ||agent.getSystemService(android.app.KeyguardManager.class).isKeyguardLocked())
   throw new IOException("Game window changed");
  JSONArray nodes=new JSONArray();agent.tree(root,nodes,0);
  JSONObject screen=new JSONObject().put("package",pkg).put("nodes",nodes);
  if(window>=0?(root.getWindowId()!=window||!DecisionPlan.available(screen)):!GameFrame.eligible(screen,true))
   throw new IOException("Controls unavailable");
  Rect bounds=new Rect(),bubble=new Rect();
  root.getBoundsInScreen(bounds);
  if(agent.floating!=null&&agent.floating.bubble.getGlobalVisibleRect(bubble)){
   int[] pos=new int[2];agent.floating.bubble.getLocationOnScreen(pos);
   bubble.offsetTo(pos[0],pos[1]);
  }
  return strokes(buttons,mask,bounds,bubble);
 }

 static GestureDescription strokes(GameButtons buttons,int mask,Rect bounds,Rect bubble)throws IOException{
  GestureDescription.Builder gesture=new GestureDescription.Builder();
  for(int i=0;i<buttons.x.length;i++)if((mask&(1<<i))!=0){
   int x=buttons.x[i],y=buttons.y[i];
   if(!bounds.contains(x,y)||bubble.contains(x,y))throw new IOException("Button outside game or obscured");
   Path path=new Path();path.moveTo(x,y);
   gesture.addStroke(new GestureDescription.StrokeDescription(path,buttons.start[i],buttons.hold[i]));
  }
  return gesture.build();
 }
}
