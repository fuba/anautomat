package dev.androiduse;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

/** A standalone, offline target for real accessibility/LLM tests, never shipped in anautomat. */
public final class AutomationFixture extends Activity {
 public void onCreate(Bundle state){super.onCreate(state);LinearLayout layout=new LinearLayout(this);layout.setOrientation(1);layout.setPadding(36,64,36,36);layout.setBackgroundColor(0xfff7f7f5);
  if(getIntent().getBooleanExtra("flight",false)){
   getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
   setContentView(new android.view.View(this){
    final android.graphics.Paint paint=new android.graphics.Paint();
    long start=android.os.SystemClock.uptimeMillis(),last=start;
    float y=.50f,v;
    int jumps;
    int pointer=-1,extra;
    public boolean onTouchEvent(android.view.MotionEvent event){
     if(event.getActionMasked()==0){v=-.54f;jumps++;setContentDescription("Jumps "+jumps);}
     if(event.getActionMasked()==android.view.MotionEvent.ACTION_DOWN){
      pointer=event.getX()<getWidth()/2?event.getPointerId(0):-1;extra=0;
     }
     if(event.getActionMasked()==android.view.MotionEvent.ACTION_POINTER_UP&&event.getPointerCount()==2
        &&event.findPointerIndex(pointer)>=0&&event.getX(event.getActionIndex())>getWidth()/2)extra++;
     if(event.getActionMasked()==android.view.MotionEvent.ACTION_UP&&pointer==event.getPointerId(0)&&extra==2)
      setContentDescription("Held through both taps");
     return true;
    }
    protected void onDraw(android.graphics.Canvas c){
     long now=android.os.SystemClock.uptimeMillis();
     float dt=Math.min(.05f,(now-last)/1000f);last=now;
     y+=v*dt;v+=2.4f*dt;if(y>.78f){y=.78f;v=0;}
     int w=getWidth(),h=getHeight();c.drawColor(0xff101020);
     if(getIntent().getBooleanExtra("texture",false)){
      paint.setColor(0xff24243a);
      for(int x=0;x<w;x+=4)c.drawRect(x,0,x+2,h,paint);
     }
     float front=w*(.85f-.5f*((now-start)%1200)/1200f);
     paint.setColor(0xff0080ff);
     c.drawRect(front,0,front+w*.08f,h*.34f,paint);c.drawRect(front,h*.66f,front+w*.08f,h,paint);
     paint.setColor(0xffffb000);c.drawCircle(w*.24f,h*y,w*.03f,paint);
     paint.setColor(0xffffffff);paint.setTextSize(44);c.drawText("Jumps "+jumps,40,160,paint);
     postInvalidateOnAnimation();
    }
   });
   return;
  }
  TextView title=new TextView(this);title.setText("Starlark + macro test");title.setTextColor(0xff161616);title.setTextSize(26);layout.addView(title);
  TextView instruction=new TextView(this);instruction.setText("Compute the sum of squares from 1 through 100 in Starlark. Enter the result, then verify.");instruction.setTextColor(0xff161616);instruction.setTextSize(18);layout.addView(instruction);
  if(getIntent().getBooleanExtra("vision",false)){
   android.view.View canvas=new android.view.View(this){
    protected void onDraw(android.graphics.Canvas c){
     android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
     p.setColor(0xff247446);c.drawCircle(getWidth()/2f,getHeight()/2f,92,p);
     p.setColor(0xffffffff);p.setTextSize(72);p.setTextAlign(android.graphics.Paint.Align.CENTER);
     c.drawText("47",getWidth()/2f,getHeight()/2f+24,p);
    }
   };
   layout.addView(canvas,new LinearLayout.LayoutParams(-1,260));
   instruction.setText("Read the number inside the circle and ask for the addend.");
  }
  EditText input=new EditText(this);input.setHint("Result");input.setSingleLine(true);input.setTextColor(0xff161616);input.setTextSize(24);layout.addView(input,new LinearLayout.LayoutParams(-1,100));
  TextView result=new TextView(this);result.setText("WAITING");result.setTextSize(24);result.setTextColor(0xff161616);result.setGravity(Gravity.CENTER);
  Button verify=new Button(this);verify.setText("Verify");verify.setAllCaps(false);verify.setOnClickListener(v->result.setText(input.getText().toString().trim().equals(getIntent().getBooleanExtra("vision",false)?"52":"338350")?"PASS: "+input.getText():"FAIL"));layout.addView(verify,new LinearLayout.LayoutParams(-1,100));layout.addView(result);setContentView(layout);
 }
}
