package dev.androiduse;

/** One action's accessibility events, including events delivered before gesture completion.
 * All timestamps use Android uptime. The deadline also bounds continuously changing screens. */
final class ScreenSettle {
 private final long started;
 private final String target;
 private final boolean launch,wait;
 private final int minimum,quiet,timeout;
 private long changed=-1,finished=-1,deadline;

 ScreenSettle(String type,String target,long started){
  this.started=started;
  this.target=target;
  launch=type.equals("launch")||type.equals("system_page");
  wait=type.equals("wait");
  switch(type){
   case "text":case "fill":case "input_text":
    minimum=50;quiet=45;timeout=350;break;
   case "system_page":
    minimum=145;quiet=75;timeout=1000;break;
   case "launch":case "home":case "back":case "recents":case "notifications":case "quick_settings":
    minimum=220;quiet=120;timeout=1000;break;
   case "swipe":
    minimum=100;quiet=100;timeout=600;break;
   default:
    minimum=100;quiet=80;timeout=1000;
  }
 }

 boolean change(long eventTime,long now,String source,boolean window){
  if(wait||eventTime<started||source.isEmpty())return false;
  if(!source.equals(target)&&(launch||!window))return false;
  changed=now;
  return true;
 }

 void finish(long now){finished=now;deadline=now+timeout;}
 void limit(long latest){deadline=Math.min(deadline,latest);}

 boolean waitingForApp(String foreground,long now){
  return launch&&finished>=0&&now<finished+1600&&!target.equals(foreground);
 }

 long due(){
  if(finished<0)return -1;
  if(changed<0)return deadline;
  return Math.min(deadline,Math.max(finished+minimum,changed+quiet));
 }
}
