package uk.mirrorlab.autolink;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.*;
import android.os.*;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Capture extends Service {
 public interface Sink { int getMinFrameTime(); void sendFrame(byte[] image); }
 public interface CheckedSink extends Sink { boolean checkedFrame(byte[] image); }
 static boolean deliver(Sink dest,int port,byte[] data){
   // Preserve USB's original call. A lost callback on Bluetooth must not count as a reply.
   if(port==Cable.BT&&dest instanceof CheckedSink)return ((CheckedSink)dest).checkedFrame(data);
   dest.sendFrame(data);return true;
 }
 static final Handler ui=new Handler(Looper.getMainLooper());
 static Capture live;
 Cable cable;
 static volatile Sink sink;
 static volatile Handler worker;
 static volatile int width,height,quality;
 static volatile String status="Sharing off";
 static final String CHANNEL="f56capture2";
 MediaProjection token;
 VirtualDisplay display;
 ImageReader reader;
 volatile boolean running, visible=true, portrait;
 int frameWidth,frameHeight;
 volatile long lastSent; volatile int revision;
 final Picture picture=new Picture();
 void resetPicture(){revision++;picture.clear();lastSent=0;}
 volatile AtomicBoolean busy=new AtomicBoolean();
 final Runnable expire=()->{if(sink==null)stopSelf();};
 final MediaProjection.Callback ended=new MediaProjection.Callback(){
  public void onStop(){if(live==Capture.this){release();stopSelf();}}
  public void onCapturedContentResize(int w,int h){portrait=h>w;refresh();}
  public void onCapturedContentVisibilityChanged(boolean shown){visible=shown;resetPicture();refresh();if(!shown)sendCard("Shared app hidden");}
 };
 static void sendStopped(){sendCard("Display stopped");}
 static void sendCard(String label){
  Sink s=sink;Handler h=worker;
  if(s==null||h==null)return;
  h.post(()->{
   if(s!=sink||Board.active!=null||live!=null&&live.visible)return;
   try{
    Bitmap b=Board.card(width,height,label);
    ByteArrayOutputStream out=new ByteArrayOutputStream();
    b.compress(Bitmap.CompressFormat.JPEG,quality,out);b.recycle();
    s.sendFrame(out.toByteArray());
   }catch(RuntimeException ignored){}
  });
 }
 static void refresh(){
  status=live==null?"Sharing off":sink==null?"Waiting for dashboard":!live.visible?"Shared window hidden":live.portrait?"Portrait • rotate Maps to landscape":"Sharing enabled";
 }
 public static void attach(Sink s, Handler h,Point p,int q){
  ui.post(()->{if(!Cable.accepts(h))return;worker=h;width=p.x;height=p.y;quality=q;sink=s;Cable.focus(s);Board.attached(true);if(live!=null)live.sync();});
 }
 public static void detach(Sink s){
  ui.post(()->{if(sink==s){Cable.focus(null);sink=null;worker=null;Dial.disconnected();Board.attached(false);if(live!=null)live.sync();}});
 }
 static void leave(){
  sink=null;worker=null;Dial.disconnected();Board.attached(false);
  if(live!=null&&live.running)live.sync();
 }
 public static void disconnected(Context context){
  // The matching provider is detached by stop(). A late service teardown must
  // never stop the new connection or terminate a MediaProjection during handoff.
  ui.post(()->{if(Cable.active==null&&sink!=null)leave();});
 }
 void sync(){
  busy=new AtomicBoolean();resetPicture();refresh();ui.removeCallbacks(expire);
  try{
   if(sink==null){
    if(display!=null)display.setSurface(null);
    ui.postDelayed(expire,5400000);return;
   }
   if(reader==null||width!=frameWidth||height!=frameHeight){
    if(display!=null){display.setSurface(null);display.resize(width,height,200);}
    if(reader!=null)reader.close();
    frameWidth=width;frameHeight=height;
    reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,3);
    reader.setOnImageAvailableListener(this::receive,ui);
   }
   if(display==null){
    display=token.createVirtualDisplay("F56 Auto Link",width,height,200,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,ui);
    if(display==null)throw new IllegalStateException();
   }else display.setSurface(reader.getSurface());
  }catch(RuntimeException e){fail(e);}
 }
 void receive(ImageReader r){
  if(r!=reader||!running)return;
  Image image;
  try{image=r.acquireLatestImage();}catch(IllegalStateException e){return;}
  if(image==null)return;
  final Sink current=sink;
  final int jpeg=quality,id=revision;
  AtomicBoolean gate=busy;
  if(current==null||!visible||!gate.compareAndSet(false,true)){image.close();return;}
  if(!worker.post(()->{
   try{
    if(id!=revision||!running||current!=sink||!visible||SystemClock.elapsedRealtime()-lastSent<current.getMinFrameTime())return;
    Image.Plane plane=image.getPlanes()[0];
    int stride=plane.getRowStride()/plane.getPixelStride();
    Bitmap raw=Bitmap.createBitmap(stride,image.getHeight(),Bitmap.Config.ARGB_8888);
    raw.copyPixelsFromBuffer(plane.getBuffer());
    Bitmap frame=Bitmap.createBitmap(raw,0,0,image.getWidth(),image.getHeight());
    try{publish(current,id,frame,jpeg);}finally{if(raw!=frame)raw.recycle();frame.recycle();}
   }catch(RuntimeException e){if(running&&current==sink)ui.post(()->{if(live==this)fail(e);});}
   finally{image.close();gate.set(false);}
  })){image.close();gate.set(false);}
 }
 void publish(Sink current,int id,Bitmap frame,int jpeg){
  int port=Picture.route(),minimum=current.getMinFrameTime();
  long now=SystemClock.elapsedRealtime();
  if(id!=revision||!running||current!=sink||!visible||now-lastSent<minimum)return;
  int q=picture.plan(current,id,port,frame,jpeg,now,false,lastSent==0||now-lastSent>=Picture.REFRESH,minimum);
  if(q==0)return;
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  if(!frame.compress(Bitmap.CompressFormat.JPEG,q,out))return;
  if(id!=revision||!running||current!=sink||!visible||port!=Picture.route())return;
  byte[] bytes=out.toByteArray();long start=SystemClock.elapsedRealtime();
  if(start-lastSent<current.getMinFrameTime())return;
  LinkWatch watch=Cable.monitor();
  LinkWatch.Delivery d=watch==null?null:new LinkWatch.Delivery(watch,current,now,true);
  if(d!=null&&!d.begin())return;
  try{
    boolean ok=deliver(current,port,bytes);
    if(d!=null)d.finish(ok?null:"View unavailable");
    if(!ok)return;
  }catch(Exception e){
    if(d!=null)d.finish(e.getClass().getSimpleName());
    return;
  }
  if(id!=revision||current!=sink||!running||!visible)return;
  lastSent=start;picture.sent(current,id,q,bytes.length,SystemClock.elapsedRealtime()-start);
 }
 void fail(RuntimeException e){
  android.util.Log.w("F56Capture","Capture unavailable",e);
  release();stopSelf();Toast.makeText(this,"Sharing stopped. Reconnect and grant a new session.",Toast.LENGTH_LONG).show();
 }
 public IBinder onBind(Intent i){return null;}
 public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"stop".equals(i.getAction())){release();stopSelf();return START_NOT_STICKY;}
  if(live!=null)return START_NOT_STICKY;
  if(Board.active!=null){stopSelf();return START_NOT_STICKY;}
  try{
   Intent data=i.getParcelableExtra("consent",Intent.class);
   if(data==null){stopSelf();return START_NOT_STICKY;}
   NotificationManager nm=getSystemService(NotificationManager.class);
   nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Screen sharing",NotificationManager.IMPORTANCE_LOW));
   PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Capture.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
   Notification n=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_view)
    .setContentTitle("F56 Auto Link").setContentText("Screen sharing enabled • tap to stop")
    .setContentIntent(stop).setOngoing(true).addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Stop sharing",stop).build()).build();
   startForeground(53457,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
   token=getSystemService(MediaProjectionManager.class).getMediaProjection(Activity.RESULT_OK,data);
   token.registerCallback(ended,ui);running=true;live=this;sync();
   cable=new Cable(this,i.getIntExtra("port",Cable.USB));cable.start();
  }catch(RuntimeException e){fail(e);}
  return START_NOT_STICKY;
 }
 void release(){
  running=false;resetPicture();ui.removeCallbacks(expire);
  if(live==this){live=null;sendStopped();}
  if(cable!=null){cable.stop();cable=null;}
  if(display!=null){display.release();display=null;}
  if(reader!=null){reader.close();reader=null;}
  if(token!=null){token.unregisterCallback(ended);token.stop();token=null;}
  stopForeground(STOP_FOREGROUND_REMOVE);refresh();
 }
 public void onDestroy(){release();super.onDestroy();}
}
