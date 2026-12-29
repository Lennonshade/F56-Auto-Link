package uk.mirrorlab.autolink;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.Surface;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import rikka.shizuku.Shizuku;

/** Maintains the independent Receiver display even when the car takes focus for a call. */
public final class Board extends Service {
 static volatile Board active;
 static volatile String status="Ready to connect",lastError="";
 static volatile boolean previewWanted;
 static volatile Bitmap preview;
 static volatile long previewTime;
 static final String CHANNEL="f56autolink1";
 static final Handler main=new Handler(Looper.getMainLooper());
 final HandlerThread thread=new HandlerThread("F56 Receiver output");
 Handler io;
 volatile boolean running,carOnly,lockedDial,ready,dialPending=true;
 boolean failed;
 volatile boolean authorised;
 volatile Cable cable;
 PowerManager.WakeLock wake;
 volatile int controlEpoch;
 long lastRetry,missingSince,lastFocusTry;
 int retries;
 static boolean recoverable(int state,boolean unlocked,boolean opt,boolean ready){
   return (unlocked||opt&&ready)&&(state==Rules.WAIT||state==Rules.MAP||state==Rules.GONE);
 }
 void recover(int state,long now){
   if(!running||!recoverable(state,allowed(),carOnly,ready))return;
   if(missingSince==0){missingSince=now;return;}
   if(now-missingSince<3500||lastRetry!=0&&now-lastRetry<Math.min(60000L,10000L<<Math.min(3,retries-1)))return;
   lastRetry=now;retries++;
   generation++;armed=null;clearPreview();lastCarSent=seenAt=lastSample=lastCheck=0;
   status="Restoring receiver · attempt "+retries;
   if(state==Rules.GONE){
     if(remote==null||!remote.isBinderAlive()){
       main.post(this::rebind);return;
     }
     if(images==null)return;
     int d=request(Rules.CREATE,images.getSurface(),null,0,0);
     if(d<=0)return;
     displayId=d;
   }
   if(!running)return;
   int code=request(Rules.OPEN,null,"",0,0);
   if(code<=0)status=error(code);
   verified=0;created=now;
 }

 boolean bound,started;
 volatile int w,h;
 volatile long seenAt;
 long created,lastSample,lastPreview,lastCheck,lastAlert;
 volatile long lastCar;
 volatile boolean seenCar;
 volatile boolean show;
 volatile int generation;
 volatile int verified;
 volatile int displayId;
 volatile int count;
 volatile long lastCarSent;
 final Picture picture=new Picture();
 volatile long boostUntil;
 volatile int considered=-1;
 void feedback(long now){boostUntil=now+620;}
 int interval(long now){return show&&now<boostUntil?28:65;}
 volatile AtomicBoolean queued=new AtomicBoolean();
 final AtomicInteger waiting=new AtomicInteger();
 void dial(int key,int ticket,long time){
   Point selected=Dial.cursor;int token=generation, epoch=controlEpoch;
   if(!running||io==null)return;
   // Single ordered handler. A previous shell key may still be completing.
   if(waiting.incrementAndGet()>5){waiting.decrementAndGet();Dial.note("Input queue full · wait for focus");return;}
   if(!io.post(()->{
    try{
     long now=SystemClock.elapsedRealtime();
     if(!Dial.live(ticket)||token!=generation||controlEpoch!=epoch||now-time>550||!running||!show||!dialAllowed()||
        verified!=Rules.MAP||lastCarSent==0||now-lastCarSent>=Rules.STALE||seenAt==0||now-seenAt>=Rules.STALE){Dial.note("Skipped · check connection and locked controls");return;}
     if(key==100){
       synchronized(Dial.class){
         if(!Dial.live(ticket)||!Dial.pointing()||selected==null||selected!=sentPointer||selected!=Dial.cursor||!Dial.vertical||!dialAllowed())return;
         Dial.vertical=false;
         Dial.cursor=new Point(selected.x,selected.y);
       }
       Dial.note(request(Rules.TAP,null,null,selected.x,selected.y)==1?"Tap sent":"Tap refused");return;
     }
     int result=request(Rules.KEY,null,null,key,0);
     if(result==1)feedback(SystemClock.elapsedRealtime());

     String label=key==1?"Wheel · previous":key==2?"Wheel · next":"Key sent · "+key;
     Dial.note(result==1?label:"Key rejected · "+result);
    }finally{waiting.decrementAndGet();}
   }))waiting.decrementAndGet();
 }
 ImageReader images;
 interface FrameSource { boolean next(); }
 FrameSource source=this::readLatest;
 Bitmap raw,frame;
 ByteBuffer padding;
 ByteArrayOutputStream jpeg=new ByteArrayOutputStream(180000);
 String destination;
 Shizuku.UserServiceArgs args;
 volatile IBinder remote;
 void rebind(){
   if(!running||args==null||remote!=null&&remote.isBinderAlive())return;
   try{
     if(!Shizuku.pingBinder()||Shizuku.getUid()!=2000||Shizuku.checkSelfPermission()!=0){
       status="Waiting for authorised Shizuku";return;
     }
     Shizuku.bindUserService(args,link);
   }catch(RuntimeException|LinkageError e){status="Display helper unavailable";}
 }
 final ServiceConnection link=new ServiceConnection(){
  public void onServiceConnected(ComponentName c,IBinder binder){
   if(running)io.post(()->{if(!running)return;
     if(!started){started=true;remote=binder;connect();}
     else if(remote==null||!remote.isBinderAlive()){
       remote=binder;lastRetry=0;retries=0;missingSince=SystemClock.elapsedRealtime()-4000;lastCheck=0;
     }});
  }
  public void onServiceDisconnected(ComponentName c){if(running)io.post(()->{
     if(!running||remote!=null&&remote.isBinderAlive())return;
     remote=null;verified=Rules.GONE;generation++;armed=null;clearPreview();lastCheck=0;
     status="Display helper disconnected · waiting";
   });}
 };
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent intent,int f,int id){
  if(intent==null||"stop".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
  if(running)return START_NOT_STICKY;
  if(Capture.live!=null){stopSelf();return START_NOT_STICKY;}
  try{
   lastError="";
   if(!allowed()){abort("Unlock the Pixel to start a session.");return START_NOT_STICKY;}
   carOnly=lockedDial=true;
   destination=Rules.destination(intent.getStringExtra("destination"));
   NotificationManager manager=getSystemService(NotificationManager.class);
   manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Receiver display",NotificationManager.IMPORTANCE_LOW));
   PendingIntent stop=PendingIntent.getService(this,5,new Intent(this,Board.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
   PendingIntent panel=PendingIntent.getActivity(this,6,new Intent(this,Panel.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
   Notification n=new Notification.Builder(this,CHANNEL).setOngoing(true).setSmallIcon(android.R.drawable.ic_dialog_map)
    .setContentTitle("F56 Auto Link  •  Open Headunit").setContentText("MINI display and controls stay on while locked.")
    .setContentIntent(panel).addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"End session",stop).build()).build();
   startForeground(53458,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
   active=this;running=true;thread.start();io=new Handler(thread.getLooper());
   status="Connecting to Shizuku…";lastCar=SystemClock.elapsedRealtime();
   if(!Shizuku.pingBinder()||Shizuku.getUid()!=2000||Shizuku.checkSelfPermission()!=0){
    abort("Start Shizuku in ADB mode and authorise F56.");return START_NOT_STICKY;
   }
   wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"F56:Receiver");
   wake.setReferenceCounted(false);wake.acquire();
   cable=new Cable(this,intent.getIntExtra("port",Cable.USB));cable.start();
   args=new Shizuku.UserServiceArgs(new ComponentName(this,MapHost.class))
     .daemon(false).debuggable(false).processNameSuffix("autolink1").version(16);
   Shizuku.bindUserService(args,link);bound=true;
   main.postDelayed(()->{if(running&&displayId==0)abort("Display start timed out. Check Shizuku access and retry.");},18000);
  }catch(RuntimeException|LinkageError e){abort("Android could not start the display. Check Shizuku and retry.");}
  return START_NOT_STICKY;
 }
 private int request(int code,Surface s,String text,int x,int y){
  Parcel a=Parcel.obtain(),b=Parcel.obtain();
  try{
   a.writeInterfaceToken(Rules.TOKEN);
   if(code==Rules.CREATE){a.writeTypedObject(s,0);a.writeInt(w);a.writeInt(h);a.writeBoolean(carOnly);}
   if(code==Rules.OPEN)a.writeString(text);
   if(code==Rules.KEY)a.writeInt(x);
   if(code==Rules.TAP){a.writeInt(x);a.writeInt(y);}
   if(remote==null||!remote.transact(code,a,b,0))return Rules.GONE;
   b.readException();return b.readInt();
  }catch(RemoteException|RuntimeException e){return Rules.GONE;}
  finally{a.recycle();b.recycle();}
 }
 private void connect(){
  try{
   int[] saved=Panel.active==null?Panel.read():Panel.active;
   w=Capture.sink==null?saved[0]:Capture.width;
   h=Capture.sink==null?saved[1]:Capture.height;
   if(!Rules.size(w,h)){w=1400;h=540;}
   images=ImageReader.newInstance(w,h,PixelFormat.RGBA_8888,3);
   int result=request(Rules.CREATE,images.getSurface(),null,0,0);
   if(!running)return;
   if(result<=0){abort(carOnly?"Private display unavailable. Check Shizuku and retry.":result==Rules.DENIED?"Android refused the private display.":"Shizuku could not create the private display.");return;}
   displayId=result;status="Opening Open Headunit on display "+displayId+"…";
   open(destination);destination=null;
   // The user started this private display unlocked. Grant this session only.
   // Dial delivery still requires a verified frame on the current car view.
   if(running&&lockedDial)ready=authorised=true;
   if(running)io.post(pump);
  }catch(RuntimeException e){abort("Cannot prepare the display surface. Stop and retry.");}
 }
 private void open(String dest){
  generation++;verified=0;clearPreview();seenAt=lastSample=lastCheck=0;created=SystemClock.elapsedRealtime();
  if(!allowed()){status=error(-11);return;}
  int code=request(Rules.OPEN,null,dest,0,0);
  if(code<=0){if(ready)status=error(code);else abort(error(code));}
 }
 static String error(int code){
  if(code<=-110&&code>=-166){
   String[] stages={"","Display validation","Launch arguments","Starting activity process","Waiting for process","Reading launch result","Receiver visibility check"};
   String[] errors={"","null value","missing API","invalid state","invalid argument","interrupted","runtime failure"};
   int kind=(-code)%10;
   return "F56 "+(-code)+" • "+stages[(-code-100)/10]+" • "+errors[Math.min(6,kind)];
  }
  String reason;
  switch(code){
   case -1:reason="Display or helper disconnected";break;
   case -4:reason="Android denied access";break;
   case -6:reason="Launch timed out";break;
   case -7:reason="Receiver activity could not be resolved";break;
   case -8:reason="Android blocked the display launch";break;
   case -9:reason="Android rejected a launch argument";break;
   case -10:reason="Activity command unavailable";break;
   case -11:reason="Unlock the Pixel first";break;
   case -12:reason="Activity command failed";break;
   case -13:reason="Receiver reported a launch error";break;
   default:reason="Display helper error";
  }
  return "F56 "+(-code)+" • "+reason;
 }
 void reopen(String query){
  if(running&&displayId>0)io.post(()->{if(running)open(query);});
 }
 void tap(int x,int y){
  if(running&&show&&previewWanted&&SystemClock.elapsedRealtime()-previewTime<Rules.STALE)
   io.post(()->{if(running&&show&&previewWanted&&allowed()&&request(Rules.TAP,null,null,x,y)<=0)
     main.post(()->Toast.makeText(this,"Receiver did not accept the tap.",Toast.LENGTH_SHORT).show());});
 }
 static void attached(boolean attached){
  Board b=active;
  if(b!=null){b.armed=null;b.dialPending=attached;b.generation++;b.queued=new AtomicBoolean();b.considered=-1;b.picture.clear();b.lastCar=SystemClock.elapsedRealtime();b.seenCar|=attached;b.lastCarSent=0;}
 }
 private void clearPreview(){picture.clear();considered=-1;show=false;sentPointer=null;preview=null;previewTime=0;}
 static boolean eligible(boolean unlocked,boolean optIn,boolean established,boolean connected){
  return unlocked||(optIn&&established&&connected);
 }
 static boolean canDial(boolean unlocked,boolean visible,boolean opted,boolean established,boolean attached,boolean receiver){
  return attached&&receiver&&(unlocked||(visible&&opted&&established));
 }
 volatile Capture.Sink armed;
 boolean dialAllowed(){Capture.Sink s=Capture.sink;return Cable.safeInput()&&canDial(allowed(),carOnly,lockedDial,ready&&s==armed,s!=null,running&&show&&verified==Rules.MAP&&displayId>0);}
 boolean allowed(){return !getSystemService(KeyguardManager.class).isDeviceLocked()&&getSystemService(PowerManager.class).isInteractive();}
 private final Runnable pump=new Runnable(){public void run(){
  if(!running)return;
  try{step();if(running)io.postDelayed(this,interval(SystemClock.elapsedRealtime()));}
  catch(RuntimeException e){
   generation++;armed=null;clearPreview();lastCheck=lastSample=seenAt=0;verified=Rules.GONE;
   status="Display interrupted · retrying";
   if(running)io.postDelayed(this,1500);
  }
 }};
 void step(){
  long now=SystemClock.elapsedRealtime();
  if(Capture.sink!=null){lastCar=now;seenCar=true;}
  boolean unlocked=allowed();
  boolean output=eligible(unlocked,carOnly,ready,Capture.sink!=null);
  if(!output){
   if(show)generation++;
   clearPreview();verified=0;lastCheck=0;lastSample=seenAt=0;
   if(images!=null)try(Image drop=images.acquireLatestImage()){}
   status=carOnly&&ready?"Waiting for the MINI display":"Unlock the Pixel to resume";notice(status,now);return;
  }
  // Drain the compositor even if another window covers Receiver. Only publish after a fresh task check.
  boolean hasFrame=source.next();
  if(hasFrame||now-lastCheck>=350||lastCheck==0){
   int state=request(Rules.STATE,null,null,0,0);lastCheck=now;
   if(state<0&&state!=Rules.OTHER){
    if(show)generation++;
    verified=state;clearPreview();lastSample=seenAt=0;
    status=state==Rules.GONE?"Reconnecting display":"Checking receiver identity";
    notice(status,now);recover(state,now);return;
   }
   if(verified!=state){generation++;clearPreview();seenAt=lastSample=0;}
   verified=state;
  }
  if(verified!=Rules.MAP){
   if(verified<0){if(verified==Rules.OTHER){missingSince=0;status="Receiver covered · inputs paused";}notice("Receiver unavailable",now);return;}
   recover(verified,now);
   if(now-created>17000){
    status=verified==Rules.OTHER?"Another window is on the display. Check Receiver setup.":"Waiting for receiver · retrying automatically";
    notice("Receiver unavailable",now);
   }else{status="Waiting for Receiver on display "+displayId+"…";notice("Opening Open Headunit",now);}
   return;
  }
  if(hasFrame){lastSample=SystemClock.elapsedRealtime();seenAt=lastSample;count++;}
  now=SystemClock.elapsedRealtime();
  if(lastSample==0||!Rules.canSend(verified,output,now-lastSample)){
   if(show)generation++;
   clearPreview();status=lastSample==0?"Receiver opened • waiting for image":"No new image for 15 s • check Receiver";
   if(lastSample!=0||now-created>8000)recover(verified,now);
   notice(lastSample==0?"Waiting for Receiver image":"Receiver image has stopped",now);return;
  }
  missingSince=lastRetry=0;retries=0;
  if(unlocked&&Capture.sink!=null)ready=true;
  if(Dial.mode!=0&&!Dial.ready&&now-lastFocusTry>4000&&Capture.sink!=null){
    lastFocusTry=now;Dial.installed=null;Dial.refresh();
  }
  show=true;status="Open Headunit   ·   "+w+" × "+h+(Capture.sink==null?"   ·   Phone preview":"   ·   MINI connected");
  if(dialPending&&(unlocked||lockedDial&&authorised)&&Capture.sink!=null&&active==this){
    int ticket=Dial.revision;
    main.post(()->{
     if(active==this&&running&&show&&Capture.sink!=null&&ticket==Dial.revision&&dialPending){
      dialPending=false;
      if(Dial.mode==0&&Dial.preferred()!=0)Dial.start(Dial.preferred());
      else if(Dial.mode!=0){Dial.installed=null;Dial.refresh();}
     }
    });
  }
  if(unlocked&&previewWanted&&(preview==null||now-lastPreview>=160&&lastSample>lastPreview)){
   preview=w>1000?Bitmap.createScaledBitmap(frame,960,h*960/w,true):frame.copy(Bitmap.Config.ARGB_8888,false);previewTime=lastSample;lastPreview=now;
  }
  if(!unlocked||!previewWanted)preview=null;
  if(count!=considered||now-lastCarSent>=Picture.REFRESH||lastCarSent==0||sentPointer!=marker()||
     !sentBadge.equals(badge())||now>=boostUntil&&picture.refine(now))send(frame,now,false);
 }
 private boolean readLatest(){
  try(Image image=images.acquireLatestImage()){
   if(image==null)return false;
   Image.Plane p=image.getPlanes()[0];
   if(p.getPixelStride()!=4||image.getWidth()!=w||image.getHeight()!=h)throw new IllegalStateException();
   read(p.getBuffer(),p.getRowStride());return true;
  }
 }
 void read(ByteBuffer buffer,int pitch){
  if(pitch<w*4||pitch%4!=0)throw new IllegalStateException();
  if(raw==null||raw.getWidth()!=pitch/4)raw=Bitmap.createBitmap(pitch/4,h,Bitmap.Config.ARGB_8888);
  buffer.rewind();
  if(buffer.remaining()>=raw.getByteCount())raw.copyPixelsFromBuffer(buffer);
  else{
   if(padding==null||padding.capacity()!=raw.getByteCount())padding=ByteBuffer.allocateDirect(raw.getByteCount());
   padding.clear();padding.put(buffer);padding.rewind();raw.copyPixelsFromBuffer(padding);
  }
  if(raw.getWidth()==w)frame=raw;
  else{
   if(frame==null||frame.getWidth()!=w)frame=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
   new Canvas(frame).drawBitmap(raw,0,0,null);
  }
 }
 volatile String sentBadge="";
 String badge(){
   if(!dialAllowed())return "";
   if(Dial.mode==11){
     if(Dial.pointing())return "CURSOR";
     if(Dial.three()&&(Dial.tabs||SystemClock.elapsedRealtime()<Dial.buttonHint))return Dial.smartLabel();
     return "";
   }
   return Dial.mode==9?Dial.badge():"";
 }
 volatile Point sentPointer;
 Point marker(){return !dialAllowed()?null:Dial.pointing()?Dial.cursor:allowed()&&previewWanted?Controller.pointer:null;}
 private void send(Bitmap bmp,long now,boolean notice){
  Capture.Sink target=Capture.sink;Handler hnd=Capture.worker;
  if(target==null||hnd==null)return;
  int g=generation,serial=count,minimum=target.getMinFrameTime(),port=Picture.route();
  AtomicBoolean gate=queued;
  if(now-lastCarSent<minimum||!gate.compareAndSet(false,true))return;
  boolean posted=false;
  try{
  Point position=notice?null:marker();
  Bitmap decorated=null;
  if(position!=null){decorated=bmp.copy(Bitmap.Config.ARGB_8888,true);Canvas dc=new Canvas(decorated);Controller.cursor(dc,position);
    if(position==Dial.cursor){
      Paint pen=new Paint(1);pen.setColor(Color.BLACK);dc.drawRect(12,60,220,102,pen);
      pen.setTextSize(24);pen.setColor(Color.WHITE);dc.drawText(Dial.vertical?"Y · press to tap":"X · press for Y",22,90,pen);
    }bmp=decorated;}
  String label=notice?"":badge();
  if(!label.isEmpty()){
    if(decorated==null)decorated=bmp.copy(Bitmap.Config.ARGB_8888,true);
    Canvas c=new Canvas(decorated);Paint pen=new Paint(1);float x=bmp.getWidth()/2f;
    pen.setColor(0xe5122230);c.drawRoundRect(x-74,6,x+74,43,10,10,pen);
    pen.setTextAlign(Paint.Align.CENTER);pen.setTextSize(23);pen.setColor(0xff76ebd5);c.drawText(label,x,33,pen);bmp=decorated;
  }
  boolean force=lastCarSent==0||now-lastCarSent>=Picture.REFRESH||sentPointer!=position||!sentBadge.equals(label);
  int q=notice?Capture.quality:picture.plan(target,g,port,bmp,Capture.quality,now,now<boostUntil,force,minimum);
  if(q==0){if(decorated!=null)decorated.recycle();considered=serial;return;}
  jpeg.reset();
  boolean ok=bmp.compress(Bitmap.CompressFormat.JPEG,q,jpeg);
  if(decorated!=null)decorated.recycle();
  if(!ok)return;
  byte[] bytes=jpeg.toByteArray();
  LinkWatch watch=Cable.monitor();
  LinkWatch.Delivery delivery=watch==null?null:new LinkWatch.Delivery(watch,target,seenAt,!notice);
  posted=hnd.post(()->{
   String error="";
   try{
    if(!running||target!=Capture.sink||generation!=g||show==notice||port!=Picture.route())return;
    long start=SystemClock.elapsedRealtime();
    if(!notice&&(!eligible(allowed(),carOnly,ready,Capture.sink!=null)||start-now>=2000))return;
    // Drop a superseded picture if it waited behind other car work. Do not
    // let the link starve on an unusually busy dashboard.
    if(!notice&&port==Cable.BT&&serial!=count&&
       (start-now>=900||start-lastCarSent<900&&(start-now>=350||!force&&start-now>=115)))return;
    if(start-lastCarSent<target.getMinFrameTime())return;
    if(delivery!=null&&!delivery.begin())return;
    if(!Capture.deliver(target,port,bytes)){error="View unavailable";return;}
    if(generation!=g||target!=Capture.sink||!running||port!=Picture.route())return;
    error=null;
    if(!notice){
      picture.sent(target,g,q,bytes.length,SystemClock.elapsedRealtime()-start);
      considered=serial;
      if(lockedDial&&(allowed()||authorised)&&target==Capture.sink&&generation==g){armed=target;authorised=true;}
    }
    sentBadge=label;sentPointer=position;lastCarSent=start;
   }catch(Exception e){
     error=e.getClass().getSimpleName();
     if(g==generation&&target==Capture.sink)lastCarSent=0;
   }finally{
     if(delivery!=null)delivery.finish(error);
     gate.set(false);
   }
  });
  if(!posted&&delivery!=null)delivery.finish("Worker stopped");
  }finally{if(!posted)gate.set(false);}
 }
 private void notice(String message,long now){
  if(Capture.sink==null||now-lastAlert<1200)return;
  lastAlert=now;Bitmap b=card(w,h,message);send(b,now,true);b.recycle();
 }
 static Bitmap card(int w,int h,String message){
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);
  c.drawColor(0xff0e1b2c);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTextAlign(Paint.Align.CENTER);
  p.setColor(0xffffcd86);p.setTextSize(h*.07f);c.drawText("F56   /   AUTO LINK",w*.5f,h*.36f,p);
  p.setColor(Color.WHITE);p.setTextSize(Math.min(h*.105f,w*.88f/Math.max(1,p.measureText(message))*p.getTextSize()));
  c.drawText(message,w*.5f,h*.56f,p);p.setColor(0xffcad8e5);p.setTextSize(h*.061f);
  c.drawText("Check only when safely parked",w*.5f,h*.72f,p);return b;
 }
 private void abort(String reason){
  running=false;
  main.post(()->{if(active!=null&&active!=this)return;failed=true;lastError=status=reason;stopSelf();Toast.makeText(this,reason,Toast.LENGTH_LONG).show();});
 }
 @Override public void onDestroy(){
  Dial.start(0);
  running=false;generation++;authorised=false;armed=null;
  if(cable!=null)cable.stop();
  if(wake!=null&&wake.isHeld())wake.release();
  picture.clear();show=false;preview=null;previewTime=0;
  if(active==this){active=null;if(!failed)status="Display stopped";}
  Capture.sendStopped();
  if(io!=null)io.post(()->{
   if(remote!=null)request(Rules.CLOSE,null,null,0,0);
   if(images!=null)images.close();
   if(bound)main.post(()->{try{Shizuku.unbindUserService(args,link,true);}catch(RuntimeException ignored){}});
   thread.quitSafely();
  });
  stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
 }
}
