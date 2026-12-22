package dev.androiduse;

import org.json.*;

/** All positions in thousandths of the capture extent. Angles grow clockwise from right. */
final class GameSensors {
 final int player,wall;
 final boolean orbit;
 long previous=-1;
 int lastY,lastAngle,lastFront;
 boolean tracked;
 GameSensors(int player,int wall,boolean orbit){this.player=player;this.wall=wall;this.orbit=orbit;}
 static boolean matches(int rgb,int target){
  int r=(rgb>>16&255)-(target>>16&255),g=(rgb>>8&255)-(target>>8&255),b=(rgb&255)-(target&255);
  return r*r+g*g+b*b<=48*48;
 }
 JSONObject read(int[] pixels,int w,int h,long time)throws JSONException{
  int sx=0,sy=0,count=0;
  for(int i=0;i<w*h;i++)if(matches(pixels[i],player)){sx+=i%w;sy+=i/w;count++;}
  int dt=previous<0?0:(int)(time-previous);
  previous=time;
  JSONObject f=new JSONObject().put("ms",time).put("dt",dt).put("mode",orbit?"orbit":"flight");
  if(count<3||count>w*h/10){tracked=false;return f.put("valid",false);}
  int px=sx/count,py=sy/count,x=px*1000/w,y=py*1000/h;
  boolean velocity=tracked&&dt>0&&dt<=200;
  int angle=(360+(int)Math.round(Math.toDegrees(Math.atan2(py-h/2,px-w/2))))%360;
  f.put("x",x).put("y",y).put("vy",velocity?(y-lastY)*1000/dt:0)
   .put("angle",angle).put("omega",velocity?((angle-lastAngle+540)%360-180)*1000/dt:0);
  boolean valid=false;
  if(!orbit){
   for(int col=px;col<w;col++){
    int top=0,bottom=h,largest=0,begin=0,blocks=0;
    for(int row=0;row<h;row++)if(matches(pixels[row*w+col],wall)){
     if(blocks>0&&row-begin>largest){largest=row-begin;top=begin;bottom=row;}
     blocks++;begin=row+1;
    }
    if(blocks<h/12||largest<h/14)continue;
    int front=col*1000/w;
    f.put("front",front).put("top",top*1000/h).put("bottom",bottom*1000/h)
     .put("vx",velocity&&Math.abs(front-lastFront)<120?(front-lastFront)*1000/dt:0);
    lastFront=front;valid=true;break;
   }
  }else{
   int radius=(int)Math.hypot(px-w/2,py-h/2),edge=Math.min(w,h)/2;
   JSONArray rays=new JSONArray();
   for(int i=0;i<72;i++){
    double a=Math.toRadians(angle+i*5),dx=Math.cos(a),dy=Math.sin(a);
    int hit=1000;
    for(int r=radius;r<edge;r++){
     int col=w/2+(int)(r*dx),row=h/2+(int)(r*dy);
     if(matches(pixels[row*w+col],wall)){hit=(r-radius)*1000/edge;valid=true;break;}
    }
    rays.put(hit);
   }
   f.put("rays",rays);valid&=radius>=edge/20&&radius<edge;
  }
  tracked=valid;lastY=y;lastAngle=angle;
  return f.put("valid",valid);
 }
}
