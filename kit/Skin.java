package uk.mirrorlab.autolink;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;

/** Small, scalable controls for the phone panel. */
final class Skin {
 static final int USB=1,BT=2,GEAR=3,EXTERNAL=4,ARROW=5,DISPLAY=6,KEY=7,RESTORE=8,DIAL=9,
  PLAY=10,STOP=11,LOCK=12,FULL=13,CAR=14,CHEVRON=15,BACK=16;
 static final class Glyph extends Drawable {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final int kind,sz;
  Glyph(int which,int colour,int size){kind=which;sz=size;p.setColor(colour);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
  @Override public int getIntrinsicWidth(){return sz;}
  @Override public int getIntrinsicHeight(){return sz;}
  void line(Canvas c,float... pts){Path a=new Path();a.moveTo(pts[0],pts[1]);for(int i=2;i<pts.length;i+=2)a.lineTo(pts[i],pts[i+1]);c.drawPath(a,p);}
  public void draw(Canvas c){
   Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);
   switch(kind){
    case USB:
     line(c,12,18,12,3,10,6,14,6,12,3);line(c,12,15,6,12,6,9);line(c,12,13,18,10,18,8);
     p.setStyle(Paint.Style.FILL);c.drawCircle(6,9,1.8f,p);c.drawRect(16,5,20,9,p);c.drawCircle(12,19,2.5f,p);break;
    case BT:line(c,5,6,18,17,12,22,12,2,18,7,5,18);break;
    case GEAR:
     c.drawCircle(12,12,3.3f,p);
     Path a=new Path();
     for(int i=0;i<32;i++){double t=(i+.5)*Math.PI/16;float r=(i%4==0||i%4==3)?10.3f:8f;
       float x=12+r*(float)Math.cos(t),y=12+r*(float)Math.sin(t);if(i==0)a.moveTo(x,y);else a.lineTo(x,y);}
     a.close();c.drawPath(a,p);break;
    case EXTERNAL:line(c,6,18,18,6,7,6);line(c,18,6,18,17);break;
    case ARROW:line(c,4,12,20,12,14,6);line(c,20,12,14,18);break;
    case DISPLAY:c.drawRoundRect(2,4,22,18,3,3,p);line(c,8,21,16,21);break;
    case KEY:c.drawCircle(8,8,5,p);line(c,11.5f,11.5f,20,20,22,18,20,16);line(c,16,16,18,14);break;
    case RESTORE:c.drawArc(4,4,20,20,-145,275,false,p);line(c,5,3,5,9,11,9);break;
    case DIAL:c.drawCircle(12,12,9,p);c.drawCircle(12,12,5.5f,p);line(c,12,12,16,8);break;
    case PLAY:p.setStyle(Paint.Style.FILL);line(c,6,3,21,12,6,21,6,3);break;
    case STOP:p.setStyle(Paint.Style.FILL);c.drawRoundRect(5,5,19,19,3,3,p);break;
    case LOCK:c.drawRoundRect(5,10,19,21,2,2,p);c.drawArc(8,2,16,13,180,180,false,p);line(c,8,7,8,10);line(c,16,7,16,10);line(c,12,14,12,17);break;
    case FULL:for(int i=0;i<4;i++){line(c,4,9,4,4,9,4);c.rotate(90,12,12);}break;
    case CAR:line(c,3,11,6,5,18,5,21,11);c.drawRoundRect(2,11,22,18,2,2,p);
     line(c,5,18,5,20);line(c,19,18,19,20);line(c,5,14,8,14);line(c,16,14,19,14);break;
    case CHEVRON:line(c,9,6,15,12,9,18);break;
    case BACK:line(c,11,5,4,12,11,19);line(c,4,12,21,12);break;
   }
   c.restore();
  }
  public void setAlpha(int a){p.setAlpha(a);}
  public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
  public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
 // Dial-inspired status indicator. The arc colour reflects the selected transport.
 static final class Ring extends View {
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  final Drawable logo;
  int port;
  Ring(Context ctx){
   super(ctx);int id=getResources().getIdentifier("link_symbol","drawable",ctx.getPackageName());
   logo=id==0?null:ctx.getDrawable(id);
  }
  void update(int route){if(port!=route){port=route;invalidate();}}
  protected void onDraw(Canvas c){
   float cx=getWidth()/2f,cy=getHeight()/2f,unit=getHeight()/112f;
   int tint=port==Cable.BT?0xff56bafa:0xff48efc0;
   c.save();c.translate(cx,cy);c.scale(unit,unit);
   p.setShader(new RadialGradient(0,0,94,new int[]{tint&0x00ffffff|0x44000000,0x00000000},null,Shader.TileMode.CLAMP));
   p.setStyle(Paint.Style.FILL);c.drawCircle(0,0,94,p);p.setShader(null);
   p.setStrokeWidth(1.55f);p.setStrokeCap(Paint.Cap.ROUND);
   for(int i=-27;i<=27;i++){
     c.save();c.rotate(5*i);
     p.setColor(i<0?0xff0b99df:tint);p.setAlpha(55+((i+27)%3==0?104:30));c.drawLine(0,-47,0,i%3==0?-54:-51,p);
     c.restore();
   }
   c.save();Path mask=new Path();mask.addCircle(0,0,42,Path.Direction.CW);c.clipPath(mask);
   if(logo!=null){logo.setBounds(-42,-42,42,42);logo.draw(c);}
   else{p.setColor(0xff051723);c.drawCircle(0,0,42,p);Glyph glyph=new Glyph(port==Cable.BT?BT:USB,tint,42);glyph.setBounds(-22,-22,22,22);glyph.draw(c);}
   c.restore();c.restore();
  }
 }
}
