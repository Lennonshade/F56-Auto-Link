package uk.mirrorlab.autolink;
import android.app.Activity;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public class Controller extends Activity {
 static volatile Point pointer;
 boolean pad;
 SurfaceViewPanel surface;
 Button mode;
 final Runnable refresh=new Runnable(){public void run(){
  if(Board.active==null){finish();return;}
  surface.invalidate();surface.postDelayed(this,90);
 }};
 static int clamp(float p,int max){return Math.max(0,Math.min(max-1,Math.round(p)));}
 static void cursor(Canvas c,Point at){
  Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setStyle(Paint.Style.STROKE);
  paint.setColor(Color.BLACK);paint.setStrokeWidth(8);c.drawCircle(at.x,at.y,15,paint);
  paint.setColor(0xff6effda);paint.setStrokeWidth(4);c.drawCircle(at.x,at.y,15,paint);
  paint.setStyle(Paint.Style.FILL);c.drawCircle(at.x,at.y,4,paint);
 }
 void centre(){Board b=Board.active;pointer=pad&&b!=null&&b.w>0?new Point(b.w/2,b.h/2):null;}
 protected void onCreate(Bundle state){
  super.onCreate(state);
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff101a2a);
  surface=new SurfaceViewPanel();root.addView(surface,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bar=new LinearLayout(this);root.addView(bar);
  Button back=new Button(this);back.setText("Done");back.setOnClickListener(v->finish());bar.addView(back);
  TextView hint=new TextView(this);hint.setTextColor(Color.WHITE);hint.setText("Parked only   •   Tap the preview");hint.setGravity(17);
  bar.addView(hint,new LinearLayout.LayoutParams(0,-1,1));
  mode=new Button(this);mode.setText("Trackpad");bar.addView(mode);
  mode.setOnClickListener(v->{pad=!pad;centre();mode.setText(pad?"Direct touch":"Trackpad");hint.setText(pad?"Slide to move   •   Tap to select":"Parked only   •   Tap the preview");});
  setContentView(root);
  root.setOnApplyWindowInsetsListener((v,i)->{Insets e=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(e.left,e.top,e.right,e.bottom);return i;});
 }
 protected void onResume(){super.onResume();Board.previewWanted=true;centre();surface.post(refresh);}
 protected void onPause(){surface.removeCallbacks(refresh);pointer=null;Board.previewWanted=false;super.onPause();}
 class SurfaceViewPanel extends View{
  final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG);
  float startX,startY,scale,left,top;
  Point base;boolean drag,armed;
  SurfaceViewPanel(){super(Controller.this);setBackgroundColor(Color.BLACK);}
  protected void onDraw(Canvas c){
   Bitmap bm=Board.preview;Board b=Board.active;
   if(b==null||bm==null||!b.show||b.w<=0){paint.setTextSize(36);paint.setColor(Color.WHITE);c.drawText(Board.status,24,getHeight()/2,paint);return;}
   scale=Math.min(getWidth()/(float)b.w,getHeight()/(float)b.h);
   left=(getWidth()-b.w*scale)/2;top=(getHeight()-b.h*scale)/2;
   c.save();c.translate(left,top);c.scale(scale,scale);
   c.drawBitmap(bm,null,new Rect(0,0,b.w,b.h),paint);
   if(pad&&pointer!=null)cursor(c,pointer);c.restore();
  }
  public boolean onTouchEvent(MotionEvent e){
   Board b=Board.active;
   if(b==null||Board.preview==null||!b.show||scale<=0||e.getPointerCount()!=1||e.getAction()==MotionEvent.ACTION_CANCEL){armed=false;return true;}
   float x=e.getX(),y=e.getY();
   if(e.getAction()==MotionEvent.ACTION_DOWN){
    if(pad&&pointer==null)centre();base=pointer;startX=x;startY=y;drag=false;armed=true;return true;
   }
   if(!armed)return true;
   float dx=x-startX,dy=y-startY;
   if(Math.hypot(dx,dy)>ViewConfiguration.get(getContext()).getScaledTouchSlop())drag=true;
   if(pad&&drag&&base!=null){pointer=new Point(clamp(base.x+dx/scale,b.w),clamp(base.y+dy/scale,b.h));invalidate();}
   if(e.getAction()==MotionEvent.ACTION_UP){
    armed=false;
    if(!drag&&e.getEventTime()-e.getDownTime()<600){
     if(pad&&pointer!=null)b.tap(pointer.x,pointer.y);
     else if(!pad){int[] p=Rules.locate(x,y,getWidth(),getHeight(),b.w,b.h);if(p!=null)b.tap(p[0],p[1]);}
    }
   }
   return true;
  }
 }
}
