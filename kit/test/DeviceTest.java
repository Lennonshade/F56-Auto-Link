package uk.mirrorlab.autolink;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.*;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;

@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner.class)
@Config(sdk=37,manifest=Config.NONE,application=Panel.App.class,qualifiers="w412dp-h898dp-420dpi")
public class DeviceTest {
 @Test public void offlineAndRotation(){
  assertEquals(37,Build.VERSION.SDK_INT);
  try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
   Panel p=ac.get();assertNotNull(p.start);
   p.help();assertTrue(ShadowDialog.getLatestDialog().isShowing());ShadowDialog.getLatestDialog().dismiss();
   assertEquals(1400,Panel.width(975));assertEquals(540,Panel.height(540));
   assertEquals(0,Panel.x(0));assertEquals(0,Panel.y(0));
   ac.pause().stop().restart().start().resume();
   assertTrue(p.foreground);
   ac.recreate();assertNotNull(ac.get().start);
  }
 }
 @Test public void foregroundDisconnect(){
  try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
   Panel p=ac.get();
   Board b=Robolectric.buildService(Board.class).create().get();
   b.onStartCommand(new Intent(p,Board.class),0,1);
   assertTrue(Board.status.contains("Shizuku")||Board.status.contains("Android"));
   b.onDestroy();assertNull(Board.active);assertNull(Board.preview);
  }
 }
 @Test public void parseRealAndroidTask() throws Exception {
  ActivityManager.RunningTaskInfo task=new ActivityManager.RunningTaskInfo();
  task.getClass().getField("displayId").setInt(task,1234);
  assertEquals(1234,Rules.taskDisplay(task.toString()));
 }
 @Test public void ownContent(){
  Bitmap card=Board.card(1440,540,"Maps unavailable");assertEquals(1440,card.getWidth());assertEquals(540,card.getHeight());
  assertEquals(0xff0e1b2c,card.getPixel(0,0));card.recycle();
 }
 @Test public void mapsIntent(){
  String[] a=Rules.launch(16,"");
  assertEquals("android.intent.category.LAUNCHER",a[13]);
  assertEquals("com.andrerinas.headunitrevived",a[9]);assertEquals("16",a[5]);
  assertEquals("android.intent.category.LAUNCHER",Rules.launch(4,"")[13]);
 }
 static final class TestSink implements Capture.Sink {
  int received; Bitmap last;
  public void sendFrame(byte[] data){
   received++;last=BitmapFactory.decodeByteArray(data,0,data.length);
  }
  public int getMinFrameTime(){return 0;}
 }
 static final class TestHost extends Binder {
  int opens,taps,x,y,state=Rules.MAP; final java.util.List<Integer> keys=new java.util.ArrayList<>();
  protected boolean onTransact(int code,Parcel in,Parcel out,int flags){
   in.enforceInterface(Rules.TOKEN);if(code==Rules.OPEN)opens++;
   if(code==Rules.KEY)keys.add(in.readInt());if(code==Rules.TAP){taps++;x=in.readInt();y=in.readInt();}
   out.writeNoException();out.writeInt(state);return true;
  }
 }
 void flush(){org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idle();}
 void frame(Board b,int colour){
  // The framework shadow has no compositor. Supply one RGBA buffer with row padding.
  b.source=()->{
   int pitch=(b.w+16)*4;
   java.nio.ByteBuffer pixels=java.nio.ByteBuffer.allocateDirect(pitch*(b.h-1)+b.w*4);
   Bitmap source=Bitmap.createBitmap(b.w+16,b.h,Bitmap.Config.ARGB_8888);
   source.eraseColor(colour);
   java.nio.ByteBuffer nativeBytes=java.nio.ByteBuffer.allocateDirect(pitch*b.h);
   source.copyPixelsToBuffer(nativeBytes);nativeBytes.flip();nativeBytes.limit(pixels.capacity());
   pixels.put(nativeBytes);source.recycle();
   b.read(pixels,pitch);return true;
  };
  flush();b.lastCheck=0;b.step();flush();b.source=()->false;
 }
 public static class SimService extends Service {
   public IBinder onBind(Intent i){return null;}
   public Thread getThread(){return Looper.getMainLooper().getThread();}
   public Object getApp(){return this;}
 }
 static void newCable(Board b){
   Cable c=new Cable(b,Cable.USB);
   c.connecting=Cable.USB;c.current=new SimService();Cable.active=c;
 }
 @Test public void staleOwner(){
   Board b=Robolectric.buildService(Board.class).create().get();newCable(b);
   Handler h=new Handler(Looper.getMainLooper());
   try{
     Service owner=Cable.active.current;
     assertTrue(Cable.accepts(h));assertTrue(Cable.owns(owner));
     Cable.active.current=new SimService();assertFalse(Cable.owns(owner));
     Cable.active.closed=true;assertFalse(Cable.accepts(h));assertFalse(Cable.owns(Cable.active.current));
     Cable.active=null;assertFalse(Cable.accepts(h));assertFalse(Cable.owns(owner));
     Capture.attach(new TestSink(),h,new Point(1400,540),30);flush();assertNull(Capture.sink);
   }finally{Cable.active=null;}
 }
 @Test public void simulatedHandoff(){
  Board b=Robolectric.buildService(Board.class).create().get();
  b.w=1440;b.h=540;b.displayId=37;b.running=true;Board.active=b;b.lastCar=SystemClock.elapsedRealtime();
  TestHost host=new TestHost();b.remote=host;
  b.images=android.media.ImageReader.newInstance(b.w,b.h,PixelFormat.RGBA_8888,3);
  Board.previewWanted=true;
  TestSink s=new TestSink();Handler h=new Handler(Looper.getMainLooper());Point size=new Point(1440,540);
  newCable(b);Capture.attach(s,h,size,85);flush();
  try{
   frame(b,Color.RED);assertEquals(Board.status,1,s.received);assertEquals(1440,s.last.getWidth());
   assertTrue(Color.red(s.last.getPixel(720,270))>210);assertEquals(540,s.last.getHeight());
   assertNotNull(Board.preview);assertTrue(b.show);
   Capture.detach(s);flush();Board.previewWanted=false;
   frame(b,Color.GREEN);assertEquals(1,s.received);assertEquals(2,b.count);
   assertNull(Board.preview);assertTrue(b.running);
   Capture.attach(s,h,size,85);flush();b.step();flush();
   assertTrue(Color.green(s.last.getPixel(720,270))>210);assertEquals(2,s.received);
   host.state=Rules.OTHER;frame(b,Color.BLUE);assertFalse(b.show);assertNull(Board.preview);
   assertFalse(Color.blue(s.last.getPixel(720,270))>220);
   host.state=Rules.MAP;frame(b,Color.YELLOW);assertTrue(b.show);
   b.lastSample=SystemClock.elapsedRealtime()-Rules.STALE-10;b.step();flush();assertFalse(b.show);
   assertNull(Board.preview);assertTrue(Board.status.contains("15 s"));
   frame(b,Color.CYAN);assertTrue(b.show);assertEquals(37,b.displayId);
   assertEquals(1440,s.last.getWidth());assertEquals(540,s.last.getHeight());
  }finally{b.running=false;Board.active=null;b.images.close();Capture.detach(s);flush();Cable.active=null;}
 }
 @Test public void coordinateMapping(){
  assertArrayEquals(new int[]{720,270},Rules.locate(360,200,720,400,1440,540));
  assertNull(Rules.locate(34,10,720,400,1440,540));assertNull(Rules.locate(-1,140,720,400,1440,540));
  assertNull(Rules.locate(720,150,720,400,1440,540));assertNull(Rules.locate(Float.NaN,150,720,400,1440,540));
 }
 @Test public void rejectsWrongTarget(){
  assertThrows(IllegalArgumentException.class,()->Rules.launch(0,"test"));
  assertThrows(IllegalArgumentException.class,()->Rules.launch(-1,"test"));
  assertThrows(IllegalArgumentException.class,()->Rules.launch(11,"https://invalid"));
  assertThrows(IllegalArgumentException.class,()->Rules.launch(11,"unsafe\naddress"));
  assertFalse(Rules.canSend(Rules.MAP,false,1));assertFalse(Rules.canSend(Rules.OTHER,true,1));
  assertFalse(Rules.canSend(Rules.MAP,true,15000));assertFalse(Rules.size(540,1440));
 }
 private ActivityManager.RunningTaskInfo task(int display,String pkg,boolean visible)throws Exception{
  ActivityManager.RunningTaskInfo t=new ActivityManager.RunningTaskInfo();
  t.getClass().getField("displayId").setInt(t,display);
  t.getClass().getField("isVisible").setBoolean(t,visible);
  t.topActivity=new ComponentName(pkg,"Test");return t;
 }
 @Test public void callOnMainDisplay()throws Exception{
  ActivityManager.RunningTaskInfo call=task(0,"com.google.android.dialer",true);
  ActivityManager.RunningTaskInfo maps=task(9,Rules.MAPS,true);
  assertEquals(Rules.MAP,MapHost.select(java.util.Arrays.asList(call,maps),9));
  assertEquals(Rules.MAP,MapHost.select(java.util.Arrays.asList(task(0,"com.spotify.music",true),maps),9));
  assertEquals(Rules.WAIT,MapHost.select(java.util.Arrays.asList(call,task(9,Rules.MAPS,false)),9));
  assertEquals(Rules.OTHER,MapHost.select(java.util.Arrays.asList(task(9,"com.google.android.dialer",true),maps),9));
  assertEquals(Rules.WAIT,MapHost.select(java.util.Arrays.asList(task(0,Rules.MAPS,true)),9));
 }
 @Test public void savedFit(){
  Panel.prefs.edit().putInt("w",1152).putInt("h",540).putInt("x",7).putInt("y",-2).commit();
  Panel.active=null;assertEquals(540,Panel.height(540));assertEquals(1152,Panel.width(975));
  assertEquals(7,Panel.x(0));assertEquals(-2,Panel.y(0));Panel.prefs.edit().clear().commit();Panel.active=null;
 }
 @Test public void launch51(){
  String[] a=Rules.command(Rules.launch(33,""));
  assertEquals("33",a[6]);assertEquals(Rules.MAPS,a[12]);assertEquals("-c",a[9]);
  assertThrows(IllegalArgumentException.class,()->Rules.launch(33,"London"));
  assertTrue(Board.error(-8).contains("blocked"));assertTrue(Board.error(-7).contains("resolved"));
 }
 @Test public void helperFaults(){
  assertTrue(Board.error(Rules.fault(3,new NullPointerException())).contains("Starting activity process"));
  assertTrue(Board.error(Rules.fault(6,new NoSuchMethodError())).contains("missing API"));
  assertFalse(Board.error(Rules.fault(2,new IllegalArgumentException("private"))).contains("private"));
 }
 @Test public void lockModes(){
  for(int i=0;i<8;i++)assertEquals(i==7,Board.eligible(false,(i&1)!=0,(i&2)!=0,(i&4)!=0));
  assertTrue(Board.eligible(true,false,false,false));
 }
 @Test public void trackpadBounds(){
  assertEquals(0,Controller.clamp(-1,540));assertEquals(539,Controller.clamp(999,540));
  assertEquals(720,Controller.clamp(720,1440));
 }
 @Test public void cursorRender(){
  Bitmap b=Bitmap.createBitmap(1440,540,Bitmap.Config.ARGB_8888);
  Controller.cursor(new Canvas(b),new Point(100,200));assertEquals(0xff6effda,b.getPixel(100,200));assertEquals(0,b.getPixel(300,200));
 }
 @Test public void dialMapping(){
  assertEquals(21,Dial.decode(2,363,2)); assertEquals(22,Dial.decode(2,363,4));
  assertEquals(0,Dial.decode(2,363,3)); assertEquals(0,Dial.decode(2,382,0));
  assertEquals(19,Dial.decode(3,363,0)); assertEquals(20,Dial.decode(3,363,6));
  assertEquals(23,Dial.decode(3,362,-1));
  assertEquals(0,Dial.decode(4,363,1));
  assertEquals(0,Dial.decode(4,362,1));
  assertEquals(0,Dial.decode(4,362,-1));assertEquals(0,Dial.decode(2,363,7));
  java.util.Map<Byte,Short> m=new java.util.HashMap<>();m.put((byte)1,(short)5);
  assertEquals(5,Dial.number(m,1));assertEquals(-1,Dial.number(m,43));
  Dial.mode=1;Dial.ready=true;Dial.expires=SystemClock.elapsedRealtime()+2000;
  Dial.action(363,m);assertTrue(Dial.log.contains("Left"));assertFalse(Dial.live(Dial.revision));
  Dial.disconnected();assertEquals(0,Dial.mode);assertFalse(Dial.ready);
 }

 @Test public void rememberedController(){
  Dial.choose(3);assertEquals(3,Dial.preferred());
  Dial.choose(0);assertEquals(0,Dial.preferred());assertEquals(0,Dial.mode);
  Dial.choose(2);assertEquals(2,Dial.preferred());
  Dial.mode=2;Dial.expires=Long.MAX_VALUE;assertTrue(Dial.status().contains("session"));Dial.disconnected();
 }

 @Test public void pointerBounds(){
 assertEquals(0,Dial.step(2,1440,-1,30));assertEquals(539,Dial.step(537,540,1,20));assertEquals(750,Dial.step(720,1440,1,30));
 }

 @Test public void rotaryAndTab(){
  assertArrayEquals(new String[]{"/system/bin/input","rotaryencoder","-d","37","scroll","--axis","SCROLL,1"},MapHost.dialCommand(37,Dial.translate(6,22)));
  assertEquals("SCROLL,-1",MapHost.dialCommand(37,Dial.translate(6,21))[6]);
  assertEquals("61",MapHost.dialCommand(37,Dial.translate(7,22))[4]);
  assertArrayEquals(new String[]{"/system/bin/input","keyboard","-d","37","keycombination","59","61"},MapHost.dialCommand(37,Dial.translate(7,21)));
  assertEquals(23,Dial.translate(6,23));assertEquals(23,Dial.translate(7,23));
  assertNull(MapHost.dialCommand(0,201));assertNull(MapHost.dialCommand(1,3));
 }

 @Test public void combined(){
 Dial.resetCombo();assertEquals(21,Dial.gesture(21,100));
 assertEquals(-2,Dial.gesture(23,200));assertEquals(0,Dial.gesture(23,220));
 assertEquals(-1,Dial.gesture(23,450));assertEquals("BUTTONS",Dial.badge());
 assertEquals(203,Dial.gesture(22,600));assertEquals(204,Dial.gesture(21,800));
 Dial.gesture(23,1000);Dial.gesture(23,1400);assertEquals("PANELS",Dial.badge());
 assertEquals(22,Dial.gesture(22,1700));Dial.resetCombo();
 }
 @Test public void cancelClick(){Dial.resetCombo();Dial.gesture(23,100);int token=Dial.serial;
 Dial.gesture(22,200);assertTrue(Dial.serial!=token);assertEquals(-2,Dial.gesture(23,300));Dial.resetCombo();}

 @Test public void singleNotches(){
  Dial.Flick f=new Dial.Flick();
  assertEquals(-1,f.accept(22,100,150));assertEquals(203,f.finish(f.stamp));
  assertEquals(-1,f.accept(21,400,150));assertEquals(204,f.finish(f.stamp));
 }
 @Test public void onePanelPerBurst(){
  Dial.Flick f=new Dial.Flick();
  f.accept(22,100,150);int t=f.stamp;
  assertEquals(22,f.accept(22,230,150));assertEquals(0,f.finish(t));
  for(int i=1;i<=6;i++)assertEquals(0,f.accept(22,230+60*i,150));
  assertEquals(-1,f.accept(21,900,150));assertEquals(21,f.accept(21,1000,150));
 }
 @Test public void instantSelect(){
  Dial.Flick f=new Dial.Flick();f.accept(21,50,150);int t=f.stamp;
  assertEquals(23,f.accept(23,110,150));assertEquals(0,f.finish(t));
 }
 @Test public void reverseAndReset(){
  Dial.Flick f=new Dial.Flick();f.accept(21,10,150);
  assertEquals(0,f.accept(22,90,150));assertEquals(0,f.finish(f.stamp));
  f.accept(21,300,150);int t=f.stamp;f.clear();assertEquals(0,f.finish(t));
 }
 @Test public void adjustable(){
  Dial.Flick f=new Dial.Flick();f.accept(22,10,70);assertEquals(-1,f.accept(22,160,70));
  f.clear();f.accept(22,10,210);assertEquals(22,f.accept(22,160,210));
 }

 @Test public void smartPointer(){
  Dial.mode=11;Dial.smartReset();assertEquals(4,Dial.smartGesture(23,100));int ticket=Dial.epoch;
  assertEquals(2,Dial.smartGesture(23,350));assertTrue(Dial.pointing());assertTrue(ticket!=Dial.epoch);
  Dial.smartGesture(23,700);Dial.smartGesture(23,1030);assertFalse(Dial.pointing());Dial.disconnected();
 }

 @Test public void smartBothWays(){
  Dial.mode=11;Dial.smartReset();Dial.smartGesture(23,100);assertEquals(1,Dial.smartGesture(22,300));
  assertEquals(2,Dial.stepKey(203));assertEquals(1,Dial.stepKey(204));
  Panel.prefs.edit().putBoolean("tabForward",true).apply();
  assertEquals(203,Dial.stepKey(203));assertEquals(1,Dial.stepKey(204));Dial.disconnected();
 }
 @Test public void lockControls(){
  for(int i=0;i<32;i++)assertEquals(i==31,Board.canDial(false,(i&1)!=0,(i&2)!=0,(i&4)!=0,(i&8)!=0,(i&16)!=0));
  assertTrue(Board.canDial(true,false,false,false,true,true));assertFalse(Board.canDial(true,false,false,false,false,true));
 }
 @Test public void retryGate(){
   assertFalse(Board.recoverable(Rules.WAIT,false,true,false));
   assertFalse(Board.recoverable(Rules.MAP,false,false,true));
   assertTrue(Board.recoverable(Rules.WAIT,false,true,true));
   assertTrue(Board.recoverable(Rules.GONE,false,true,true));
   assertFalse(Board.recoverable(Rules.OTHER,true,true,true));
   assertFalse(Board.recoverable(Rules.UNVERIFIED,true,true,true));
 }
 @Test public void retryOnMissingReceiverOnly(){
   Board b=Robolectric.buildService(Board.class).create().get();b.running=true;b.displayId=37;b.carOnly=b.ready=true;
   TestHost host=new TestHost();b.remote=host;
   b.recover(Rules.WAIT,1000);b.recover(Rules.WAIT,3000);assertEquals(0,host.opens);
   b.recover(Rules.WAIT,5000);assertEquals(1,host.opens);b.recover(Rules.WAIT,6000);assertEquals(1,host.opens);
   b.recover(Rules.WAIT,16000);assertEquals(2,host.opens);b.running=false;b.recover(Rules.WAIT,60000);assertEquals(2,host.opens);
 }
 @Test public void lockedReattach(){
   Board b=Robolectric.buildService(Board.class).create().get();
   b.w=1400;b.h=540;b.displayId=37;b.carOnly=b.lockedDial=b.running=true;Board.active=b;
   TestHost host=new TestHost();b.remote=host;
   // This simulation injects frames directly, without a platform ImageReader.
   TestSink s=new TestSink(),next=new TestSink();Handler h=new Handler(Looper.getMainLooper());Point size=new Point(b.w,b.h);
   org.robolectric.shadows.ShadowKeyguardManager lock=org.robolectric.Shadows.shadowOf(b.getSystemService(KeyguardManager.class));
   try{
    newCable(b);Capture.attach(s,h,size,85);flush();frame(b,Color.RED);assertTrue(b.authorised);
    lock.setIsDeviceLocked(true);assertFalse(b.allowed());Capture.detach(s);flush();assertFalse(b.dialAllowed());
    b.lastCar=SystemClock.elapsedRealtime()-6000000;b.step();assertTrue(b.running);
    Capture.attach(next,h,size,85);flush();assertNull(b.armed);assertFalse(b.dialAllowed());
    frame(b,Color.GREEN);assertSame(next,b.armed);assertTrue(b.dialAllowed());assertEquals(1,next.received);
    host.state=Rules.OTHER;frame(b,Color.RED);assertFalse(b.dialAllowed());
   }finally{lock.setIsDeviceLocked(false);b.running=false;Board.active=null;Capture.detach(next);flush();Cable.active=null;}
 }
 @Test public void defaultAndRotation(){
  Panel.prefs.edit().putBoolean("usbOnly",false).putInt("dialMode",0).putBoolean("oldReverse",true).apply();
  try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
    Panel p=ac.get();flush();assertTrue(p.usb.isSelected());assertEquals(11,Dial.preferred());
    assertEquals(4004,p.selected);p.bluetooth.performClick();assertEquals(4007,p.selected);assertTrue(p.bluetooth.isSelected());
    ac.recreate();flush();assertTrue(ac.get().bluetooth.isSelected());
    ac.get().usb.performClick();assertTrue(ac.get().usb.isSelected());
  }
 }
 @Test public void bothRoutesPrivate(){
  for(int port:new int[]{4004,4007,111,0}){
    Intent i=Cable.link(org.robolectric.RuntimeEnvironment.getApplication(),port);
    assertEquals(Cable.BRIDGE,i.getComponent().getClassName());assertEquals(port==4007?4007:4004,i.getIntExtra("EXTRA_PORT",-1));
    assertEquals("127.0.0.1",i.getStringExtra("EXTRA_HOST"));assertEquals("mini",i.getStringExtra("EXTRA_BRAND"));
  }
  assertFalse(Cable.owns(new Object()));assertEquals("127.0.0.1",Cable.host("test.invalid"));
  assertThrows(IllegalStateException.class,()->Cable.port(4007));
 }
 @Test public void routePinning(){
   Board b=Robolectric.buildService(Board.class).create().get();Cable c=new Cable(b,Cable.USB);
   Cable.active=c;
   try{
    c.connecting=4004;assertEquals(4004,Cable.port(4004));assertThrows(IllegalStateException.class,()->Cable.port(4007));
    c.connecting=4007;assertEquals(4007,Cable.port(4007));assertThrows(IllegalStateException.class,()->Cable.port(4004));
    assertThrows(IllegalStateException.class,()->Cable.port(4008));
   }finally{Cable.active=null;}
 }
 @Test public void switchDoesNotEndDisplay(){
   Board b=Robolectric.buildService(Board.class).create().get();Cable c=new Cable(b,Cable.USB);
   b.displayId=17;b.running=true;b.cable=c;Board.active=b;Cable.active=c;
   try{
    c.registered=c.connecting=4004;c.wanted=4007;
    Capture.sink=new TestSink();b.armed=Capture.sink;
    assertEquals("Waiting for MINI Bluetooth · still on USB", Cable.waiting(c.wanted,c.registered));
    c.swap(Cable.USB,4004);assertEquals(4004,c.registered);
    c.swap(Cable.BT,4004);assertEquals(0,c.registered);assertNull(Capture.sink);assertNull(b.armed);assertTrue(b.running);assertEquals(17,b.displayId);
    c.connecting=4007;c.registered=4007;c.wanted=4004;c.swap(Cable.USB,4007);
    assertEquals(0,c.connecting);assertTrue(b.running);assertEquals(17,b.displayId);
   }finally{b.running=false;Board.active=null;Cable.active=null;Capture.sink=null;}
 }
 @Test public void checkedWheelCommands(){
   assertArrayEquals(new String[]{"/system/bin/input","-d","37","keyevent","1"},MapHost.dialCommand(37,android.view.KeyEvent.KEYCODE_SOFT_LEFT));
   assertArrayEquals(new String[]{"/system/bin/input","-d","37","keyevent","2"},MapHost.dialCommand(37,android.view.KeyEvent.KEYCODE_SOFT_RIGHT));
   assertNull(MapHost.dialCommand(0,1));assertNull(MapHost.dialCommand(0,2));assertNull(MapHost.dialCommand(55,205));
 }
 void waitMs(long ms){org.robolectric.Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,java.util.concurrent.TimeUnit.MILLISECONDS);}
 Board connected(TestHost h){
   Board b=Robolectric.buildService(Board.class).create().get();
   b.remote=h;b.displayId=34;b.w=1400;b.h=540;b.running=b.show=b.carOnly=b.lockedDial=b.ready=b.authorised=true;
   b.io=new Handler(Looper.getMainLooper());b.verified=Rules.MAP;
   Board.active=b;Capture.sink=new TestSink();b.armed=Capture.sink;
   Dial.disconnected();Dial.mode=11;Dial.ready=true;Dial.expires=Long.MAX_VALUE;
   b.seenAt=b.lastCarSent=SystemClock.elapsedRealtime();
   return b;
 }
 void disconnect(){Dial.disconnected();Capture.sink=null;Board.active=null;flush();}
 void knob(boolean next){
   java.util.Map<Integer,Object> args=new java.util.HashMap<>();args.put(1,next?2:4);Dial.action(363,args);
 }
 @Test public void fortyStepsEachWayWhileLocked(){
   TestHost h=new TestHost();Board b=connected(h);
   org.robolectric.shadows.ShadowKeyguardManager lock=org.robolectric.Shadows.shadowOf(b.getSystemService(KeyguardManager.class));
   try{
    lock.setIsDeviceLocked(true);
    for(int i=0;i<80;i++){
      b.seenAt=b.lastCarSent=SystemClock.elapsedRealtime();
      knob(i<40);waitMs(240);
      assertEquals(i+1,h.keys.size());assertEquals(i<40?2:1,h.keys.get(i).intValue());
    }
    assertEquals(0,h.taps);
   }finally{lock.setIsDeviceLocked(false);disconnect();}
 }
 @Test public void flickAndBackAndSelect(){
   TestHost h=new TestHost();connected(h);
   try{
    knob(true);waitMs(65);knob(true);waitMs(50);knob(true);waitMs(400);
    knob(false);waitMs(60);knob(false);waitMs(400);
    knob(false);waitMs(240);knob(false);waitMs(260);
    Dial.action(362,null);waitMs(480);
    assertEquals(java.util.Arrays.asList(22,21,1,1,23),h.keys);assertEquals(0,h.taps);
   }finally{disconnect();}
 }
 @Test public void reverseImmediately(){
   TestHost h=new TestHost();connected(h);
   try{
     knob(true);waitMs(80);knob(false);waitMs(280);
     knob(true);waitMs(75);knob(true);waitMs(130);knob(false);waitMs(200);
     assertEquals(java.util.Arrays.asList(2,1,22,1),h.keys);assertEquals(0,h.taps);
   }finally{disconnect();}
 }
 @Test public void pressAfterTurnOrdered(){
   TestHost h=new TestHost();connected(h);
   try{
     knob(false);waitMs(90);Dial.action(362,null);waitMs(520);
     assertEquals(java.util.Arrays.asList(1,23),h.keys);assertEquals(0,h.taps);
   }finally{disconnect();}
 }
 @Test public void staleQueueAndReconnect(){
   TestHost h=new TestHost();Board b=connected(h);
   try{
    for(int key:new int[]{2,1,1,2})b.dial(key,Dial.revision,SystemClock.elapsedRealtime());
    flush();assertEquals(java.util.Arrays.asList(2,1,1,2),h.keys);
    b.dial(23,Dial.revision,SystemClock.elapsedRealtime());b.generation++;flush();assertEquals(4,h.keys.size());
    b.dial(1,Dial.revision,SystemClock.elapsedRealtime()-600);flush();assertEquals(4,h.keys.size());
    knob(false);waitMs(60);Capture.leave();waitMs(420);assertEquals(4,h.keys.size());
   }finally{disconnect();}
 }
 @Test public void cursorNoDoubleSend(){
   TestHost h=new TestHost();connected(h);
   try{
    Dial.action(362,null);waitMs(120);Dial.action(362,null);waitMs(520);
    assertTrue(Dial.pointing());knob(false);waitMs(300);assertTrue(Dial.cursor.x<700);
    Dial.action(362,null);waitMs(120);Dial.action(362,null);waitMs(520);assertFalse(Dial.pointing());
    assertEquals(0,h.taps);assertTrue(h.keys.isEmpty());
   }finally{disconnect();}
 }
 @Test public void sheets(){
   try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
    Panel p=ac.get();flush();
    for(Runnable r:new Runnable[]{p::settings,p::rotary,p::guide,p::geometry,p::advanced}){
       r.run();assertTrue(ShadowDialog.getLatestDialog().isShowing());ShadowDialog.getLatestDialog().dismiss();flush();
    }
   }
 }
 @Test public void renderHome() throws Exception{
   Board.lastError="";Board.status="Receiver covered · inputs paused";
   try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
    Panel p=ac.get();flush();assertTrue(p.start.isShown());assertFalse(p.details.getText().toString().contains("paused"));
    java.lang.reflect.Field f=Skin.Ring.class.getDeclaredField("logo");f.setAccessible(true);
    byte[] png=java.nio.file.Files.readAllBytes(java.nio.file.Paths.get("kit/art/link432.png"));
    f.set(p.ring,new android.graphics.drawable.BitmapDrawable(p.getResources(),BitmapFactory.decodeByteArray(png,0,png.length)));
    android.view.View v=p.page;int width=p.dp(412);
    v.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(0,0));
    v.layout(0,0,width,v.getMeasuredHeight());
    Bitmap b=Bitmap.createBitmap(width,v.getHeight(),Bitmap.Config.ARGB_8888);b.eraseColor(Panel.BG);v.draw(new Canvas(b));
    assertTrue(p.start.getBottom()<p.dp(735));assertTrue(p.bluetooth.getWidth()>=p.dp(150));
    try(java.io.FileOutputStream stream=new java.io.FileOutputStream("home.png")){b.compress(Bitmap.CompressFormat.PNG,100,stream);}
    b.recycle();
   }
 }
 void profile(boolean enabled){
   Panel.prefs.edit().putBoolean("threeModes",enabled).putBoolean("flip",true).putBoolean("tabForward",false).apply();
   Dial.resetCombo();
 }
 void twice(){Probe.action(362,null);waitMs(105);Probe.action(362,null);waitMs(480);}
 @Test public void rapidThreeModes(){
   TestHost host=new TestHost();connected(host);profile(true);
   try{
     for(int i=0;i<32;i++){knob(i<16);waitMs(65);}
     assertEquals(32,host.keys.size());
     for(int i=0;i<32;i++)assertEquals(i<16?2:1,host.keys.get(i).intValue());
     twice();assertEquals("TABS",Dial.smartLabel());knob(true);waitMs(65);knob(false);waitMs(65);
     assertEquals(java.util.Arrays.asList(22,21),host.keys.subList(32,34));
     twice();assertTrue(Dial.pointing());assertNotNull(Dial.cursor);knob(false);waitMs(65);
     assertTrue(Dial.cursor.x<700);twice();assertNull(Dial.cursor);assertFalse(Dial.tabs);
     assertEquals("BUTTONS",Dial.smartLabel());knob(false);waitMs(60);
     assertEquals(35,host.keys.size());assertEquals(1,host.keys.get(34).intValue());assertEquals(0,host.taps);
   }finally{profile(false);disconnect();}
 }
 @Test public void selectionInBothLayers(){
   TestHost h=new TestHost();connected(h);profile(true);
   try{
     Probe.action(362,null);waitMs(510);twice();Probe.action(362,null);waitMs(510);
     assertEquals(java.util.Arrays.asList(23,23),h.keys);assertEquals(0,h.taps);
     Dial.disconnected();assertEquals("BUTTONS",Dial.smartLabel());assertTrue(Dial.three());
   }finally{profile(false);disconnect();}
 }
 @Test public void savedProfileAndSheets() throws Exception{
   profile(false);
   try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
     Panel p=ac.get();flush();p.rotary();flush();
     assertTrue(p.profiles[0].isSelected());p.profiles[1].performClick();assertTrue(Dial.three());assertTrue(p.profiles[1].isSelected());
     render((android.view.View)p.profiles[1].getTag(),p.dp(356),"dial.png");
     ShadowDialog.getLatestDialog().dismiss();ac.recreate();p=ac.get();p.rotary();flush();
     assertTrue(p.profiles[1].isSelected());p.profiles[0].performClick();assertFalse(Dial.three());
     ShadowDialog.getLatestDialog().dismiss();
   }finally{profile(false);}
 }
 void render(android.view.View v,int width,String name)throws Exception{
   v.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,1073741824),android.view.View.MeasureSpec.makeMeasureSpec(0,0));
   v.layout(0,0,width,v.getMeasuredHeight());
   Bitmap b=Bitmap.createBitmap(width,v.getHeight(),Bitmap.Config.ARGB_8888);b.eraseColor(Panel.BG);v.draw(new Canvas(b));
   saveBitmap(b,name);b.recycle();
 }
 void saveBitmap(Bitmap b,String path)throws Exception{
   try(java.io.FileOutputStream stream=new java.io.FileOutputStream(path)){b.compress(Bitmap.CompressFormat.PNG,100,stream);}
 }
 static java.util.Map<Byte,Integer> row(int row){return java.util.Collections.singletonMap((byte)1,row);}
 @Test public void removedTrialsNeverStart(){
   for(int m:new int[]{4,8,12,13,99,-1}){
    Panel.prefs.edit().putInt("dial12",m).apply();assertEquals(11,Dial.preferred());
   }
   Panel.prefs.edit().remove("dial12").apply();
 }
 @Test public void pressureAndRecovery(){
   assertEquals(11,Picture.choose(22,45000,400));
   assertEquals(18,Picture.choose(22,25000,235));
   assertEquals(11,Picture.choose(11,40000,155));
   assertEquals(20,Picture.choose(22,28000,30));
   assertEquals(24,Picture.choose(22,18000,39));
   assertEquals(26,Picture.choose(26,15000,41));
 }
 @Test public void confirmedChangesOnly(){
   Bitmap b=Bitmap.createBitmap(1400,540,Bitmap.Config.ARGB_8888);b.eraseColor(Color.RED);
   Picture p=new Picture();TestSink s=new TestSink();
   assertEquals(22,p.plan(s,1,Cable.BT,b,30,0,false,true,0));
   // Simulate an image discarded before any delivery.
   assertEquals(22,p.plan(s,1,Cable.BT,b,30,70,false,false,0));
   p.sent(s,1,22,42000,440);
   assertEquals(0,p.plan(s,1,Cable.BT,b,30,130,false,false,0));
   assertFalse(p.refine(810));assertTrue(p.refine(820));
   assertEquals(30,p.plan(s,1,Cable.BT,b,30,820,false,false,0));
   p.sent(s,1,30,60000,580);
   assertFalse(p.refine(850));assertEquals(0,p.plan(s,1,Cable.BT,b,30,910,false,false,0));
   b.setPixel(13,35,Color.BLUE);assertEquals(11,p.plan(s,1,Cable.BT,b,30,970,false,false,0));
   p.sent(s,1,11,33000,350);
   assertEquals(11,p.plan(s,1,Cable.BT,b,30,1200,true,true,0));
   assertEquals(22,p.plan(s,2,Cable.BT,b,30,1220,false,false,0));
   p.sent(s,1,11,33000,350);assertEquals(22,p.plan(s,2,Cable.BT,b,30,1270,false,false,0));
   p.sent(s,2,22,34000,124);assertEquals(60,p.plan(s,2,Cable.USB,b,60,1300,true,false,0));
   assertEquals(60,p.plan(s,2,Cable.USB,b,60,1360,false,false,0));p.clear();b.recycle();
 }
 @Test public void repeatRefineAndHeartbeat(){
   TestHost host=new TestHost();Board b=connected(host);newCable(b);
   Cable.active.connecting=Cable.BT;Cable.active.registered=Cable.BT;
   Handler handler=new Handler(Looper.getMainLooper());TestSink s=new TestSink();
   Capture.attach(s,handler,new Point(1400,540),30);flush();
   try{
    frame(b,Color.RED);assertEquals(1,s.received);
    for(int i=0;i<7;i++){waitMs(70);frame(b,Color.RED);}
    assertEquals(1,s.received);assertTrue(b.picture.status().contains("7 repeats"));
    waitMs(320);b.step();flush();assertEquals(2,s.received);
    waitMs(250);b.step();flush();assertEquals(2,s.received);
    waitMs(1580);b.step();flush();assertEquals(3,s.received);
    waitMs(80);frame(b,Color.BLUE);assertEquals(4,s.received);
    assertEquals(1400,s.last.getWidth());assertEquals(540,s.last.getHeight());
    assertTrue(Color.blue(s.last.getPixel(21,30))>215);
    b.feedback(SystemClock.elapsedRealtime());assertEquals(28,b.interval(SystemClock.elapsedRealtime()));
    waitMs(630);assertEquals(65,b.interval(SystemClock.elapsedRealtime()));
    Capture.detach(s);flush();assertFalse(b.picture.status().contains("repeats"));
    Capture.attach(s,handler,new Point(1400,540),30);flush();b.step();flush();assertEquals(5,s.received);
   }finally{Capture.detach(s);flush();Cable.active=null;disconnect();}
 }
 @Test public void newestFrameAndOldQueueSeparation(){
   TestHost host=new TestHost();Board b=connected(host);newCable(b);
   Cable.active.connecting=Cable.BT;TestSink first=new TestSink(),second=new TestSink();
   Handler handler=new Handler(Looper.getMainLooper());
   try{
     Capture.attach(first,handler,new Point(1400,540),30);flush();
     b.frame=Bitmap.createBitmap(1400,540,Bitmap.Config.ARGB_8888);
     b.source=()->true;b.frame.eraseColor(Color.RED);b.step();
     assertTrue(b.queued.get());b.frame.eraseColor(Color.GREEN);b.step();b.frame.eraseColor(Color.BLUE);b.step();
     assertEquals(0,first.received);flush();assertEquals(1,first.received);
     b.source=()->false;b.step();flush();assertEquals(2,first.received);
     assertTrue(Color.blue(first.last.getPixel(20,20))>220);
     b.source=()->true;b.frame.eraseColor(Color.RED);b.step();
     Capture.sink=second;Board.attached(true);b.step();assertTrue(b.queued.get());flush();
     assertFalse(b.queued.get());assertEquals(2,first.received);assertEquals(1,second.received);
     assertTrue(Color.red(second.last.getPixel(10,10))>220);
   }finally{Capture.detach(second);flush();Cable.active=null;disconnect();}
 }
 @Test public void providerFloor(){
   TestHost host=new TestHost();Board b=connected(host);newCable(b);Cable.active.connecting=Cable.BT;
   final int[] calls={0};Capture.Sink s=new Capture.Sink(){
    public void sendFrame(byte[] jpg){calls[0]++;}
    public int getMinFrameTime(){return 1000;}
   };
   Capture.attach(s,new Handler(Looper.getMainLooper()),new Point(1400,540),30);flush();
   try{
     waitMs(1050);frame(b,Color.RED);assertEquals(1,calls[0]);
     waitMs(200);b.feedback(SystemClock.elapsedRealtime());frame(b,Color.BLUE);assertEquals(1,calls[0]);
     waitMs(810);b.step();flush();assertEquals(2,calls[0]);
     assertTrue(b.picture.status().contains("1000 ms"));
   }finally{Capture.detach(s);flush();Cable.active=null;disconnect();}
 }
 static int sizeAt(Bitmap b,int q){
   java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
   assertTrue(b.compress(Bitmap.CompressFormat.JPEG,q,out));
   byte[] d=out.toByteArray();Bitmap decoded=BitmapFactory.decodeByteArray(d,0,d.length);
   assertEquals(1400,decoded.getWidth());assertEquals(540,decoded.getHeight());decoded.recycle();return d.length;
 }
 static Bitmap scene(boolean night){
    Bitmap b=Bitmap.createBitmap(1400,540,Bitmap.Config.ARGB_8888);
    Canvas c=new Canvas(b);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    c.drawColor(night?0xff162d46:0xffecefe7);
    java.util.Random rand=new java.util.Random(104);
    for(int i=0;i<360;i++){
      int x=rand.nextInt(1130)+270,y=rand.nextInt(540);
      p.setColor(night?0xff203951:0xffdfdfdc);c.drawRect(x,y,x+24,y+15,p);
    }
    for(int i=0;i<46;i++){
      p.setStrokeWidth(2+i%5);p.setColor(night?0xff49647e:0xffffffff);
      int x=rand.nextInt(1070)+270,y=rand.nextInt(540);
      c.drawLine(x-120,y+70,x+180,y-70,p);c.drawLine(x-20,y-44,x+60,y+100,p);
      if(i%3==0){p.setColor(night?0xffdeedf5:0xff474a4e);p.setTextSize(16);c.drawText("Road "+(i+11),x,y,p);}
    }
    p.setColor(0xff2766fd);p.setStrokeWidth(11);c.drawLine(820,540,977,257,p);c.drawLine(977,257,1400,156,p);
    p.setColor(0xff0d5b4f);c.drawRoundRect(430,15,920,110,18,18,p);
    p.setTextSize(32);p.setColor(Color.WHITE);c.drawText("Turn left in 300 yards",480,76,p);
    p.setShader(new LinearGradient(0,0,390,540,0xff8c386d,0xff1c1239,Shader.TileMode.CLAMP));
    c.drawRoundRect(4,4,403,536,28,28,p);p.setShader(null);p.setColor(Color.WHITE);
    p.setTextSize(28);c.drawText("Now playing",42,367,p);c.drawRoundRect(42,430,146,488,28,28,p);
    p.setColor(0xff141b20);c.drawRect(1320,0,1400,540,p);
    for(int i=0;i<5;i++){p.setColor(0xff76ecd9);c.drawCircle(1360,94*i+87,26,p);}
    return b;
 }
 @Test public void syntheticPayload(){
   for(boolean night:new boolean[]{false,true}){
     Bitmap b=scene(night);Picture p=new Picture();TestSink sink=new TestSink();
     int q=p.plan(sink,1,Cable.BT,b,30,10,true,true,0);int old=sizeAt(b,30),active=sizeAt(b,q);
     assertEquals(15,q);assertTrue(active<old);p.sent(sink,1,q,active,345);
     b.setPixel(517,377,Color.BLACK);int low=p.plan(sink,1,Cable.BT,b,30,390,false,false,0);
     int pressure=sizeAt(b,low);assertTrue(pressure<active);
     System.out.println("Synthetic "+(night?"night":"day")+" 1400x540 JPEG bytes. Old Q30 "+old+", dial Q"+q+" "+active+", slow link Q"+low+" "+pressure);
     p.clear();b.recycle();
   }
 }
 // The concrete model implementation and the resource are taken from the same
 // release that supplies the car interface. Only the head unit itself is absent.
 static class TestView {
   Object app;
   TestView() throws Exception {
     String rhmi="io.bimmergestalt.idriveconnectkit.rhmi.";
     app=Class.forName(rhmi+"RHMIApplicationConcrete").getConstructor().newInstance();
     Class<?> spec=Class.forName(rhmi+"RHMIApplication");
     byte[] layout;
     try(java.util.zip.ZipFile z=new java.util.zip.ZipFile("base.apk")){
       layout=z.getInputStream(z.getEntry("assets/carapplications/smartthings/rhmi/ui_description.xml")).readAllBytes();
     }
     Class.forName(rhmi+"deserialization.RHMIApplicationKt").getMethod("loadFromXML",spec,byte[].class).invoke(null,app,layout);
   }
   public Object getState()throws Exception{return ((java.util.Map<?,?>)Dial.get(app,"getStates")).get(19);}
   public Object getInfoList()throws Exception{return ((java.util.Map<?,?>)Dial.get(app,"getComponents")).get(133);}
   Object[][] rows(int id)throws Exception{
     Object table=app.getClass().getMethod("getModel",int.class).invoke(app,id);
     return (Object[][])table.getClass().getField("data").get(table);
   }
   Object focused()throws Exception{
     return ((java.util.Map<?,?>)((java.util.Map<?,?>)Dial.get(app,"getTriggeredEvents")).get(6)).get((byte)0);
   }
 }
 @Test public void realControllerListAfterReconnect()throws Exception{
   TestHost h=new TestHost();Board b=connected(h);profile(true);
   try{
     Capture.worker=new Handler(Looper.getMainLooper());
     TestView v=new TestView();Dial.start(11);Dial.apply(v);assertTrue(Dial.log,Dial.ready);
     Object[][] list=v.rows(532);assertEquals(7,list.length);assertEquals(133,v.focused());
     assertEquals("Auto Link",list[3][0]);
     Probe.action(363,row(2));waitMs(70);Probe.action(363,row(4));waitMs(70);
     assertEquals(java.util.Arrays.asList(2,1),h.keys);assertEquals(133,v.focused());
     Probe.action(363,row(3));flush();assertEquals(2,h.keys.size());
     twice();assertEquals("TABS",b.badge());knob(false);waitMs(100);
     Dial.disconnected();assertEquals("BUTTONS",Dial.smartLabel());
     TestView again=new TestView();Dial.start(11);Dial.apply(again);
     assertTrue(Dial.ready);assertEquals(133,again.focused());
     knob(false);waitMs(80);assertEquals(java.util.Arrays.asList(2,1,21,1),h.keys);assertEquals(0,h.taps);
   }finally{profile(false);Capture.worker=null;disconnect();}
 }
 @Test public void readOnlyHardwareInfo(){
    java.util.Map<String,String> a=new java.util.HashMap<>();
    a.put("hmi.type","MINI ID5");a.put("hmi.version","EntryEvo_ID5_2021_1");
    a.put("hmi.display-width","1440");a.put("hmi.display-height","540");a.put("vehicle.vin","private");
    Object car=new Object(),other=new Object();HeadUnit.read(car,a);
    assertEquals("EntryEvo (EntryNav2)\nMINI ID5  ·  1440 × 540",HeadUnit.forApp(car));
    a.put("hmi.version","NBT_EVO_ID6_2100");HeadUnit.read(other,a);
    assertTrue(HeadUnit.forApp(other).startsWith("NBT Evo"));assertTrue(HeadUnit.forApp(car).startsWith("EntryEvo"));
    a.put("hmi.version","ID5");a.put("hmi.type","Other private information");a.put("hmi.display-width","40x");
    assertEquals("Family unconfirmed",HeadUnit.summary(a));
    assertEquals("Family unconfirmed",HeadUnit.forApp(new Object()));
 }
 @Test public void sharingUsesActualTransportAndStops(){
   Capture c=Robolectric.buildService(Capture.class).create().get();
   Cable link=new Cable(c,Cable.USB);Cable.active=link;link.connecting=Cable.BT;
   c.running=c.visible=true;TestSink s=new TestSink();Capture.sink=s;Bitmap frame=scene(true);
   try{
     c.publish(s,0,frame,30);waitMs(80);c.publish(s,0,frame,30);
     assertEquals(1,s.received);assertTrue(c.picture.status().startsWith("Bluetooth"));
     c.ended.onCapturedContentVisibilityChanged(false);c.publish(s,c.revision,frame,30);assertEquals(1,s.received);
     c.ended.onCapturedContentVisibilityChanged(true);c.publish(s,0,frame,30);assertEquals(1,s.received);
     c.publish(s,c.revision,frame,30);assertEquals(2,s.received);
     link.connecting=Cable.USB;waitMs(90);c.publish(s,c.revision,frame,60);assertEquals(3,s.received);
     c.running=false;waitMs(90);c.publish(s,c.revision,frame,60);assertEquals(3,s.received);
   }finally{c.resetPicture();Capture.sink=null;Cable.active=null;frame.recycle();}
 }
 @Test public void toolsDoNotLeakPreviousCar(){
   Board b=connected(new TestHost());newCable(b);Cable c=Cable.active;
   try{
     c.hardware="EntryEvo (EntryNav2)";assertFalse(Panel.diagnosticText().contains("EntryEvo"));
     c.registered=Cable.USB;assertTrue(Panel.diagnosticText().contains("EntryEvo"));
     c.closed=true;assertFalse(Panel.diagnosticText().contains("EntryEvo"));
   }finally{Cable.active=null;disconnect();}
 }

 // v16. All remote endpoints below are stand-ins. No connection to a vehicle.
 @Test public void healthyUsbHasNoAutomaticSwitch(){
   RoutePlan p=new RoutePlan();p.reply(Cable.USB,0,false);
   for(int i=0;i<7200;i++){
     long now=i*1000L;
     assertFalse(p.mayTryOther(now));
     assertEquals(Cable.USB,p.pick(Cable.USB,true,true,now));
     assertEquals(0,p.pick(Cable.USB,false,true,now));
   }
   assertEquals(Cable.USB,p.good);assertEquals(0,p.switches);
 }
 @Test public void backupInBothDirectionsAndNoFlapping(){
   for(int first:new int[]{Cable.USB,Cable.BT}){
     RoutePlan p=new RoutePlan();int next=Cable.other(first);
     assertEquals(0,p.pick(first,false,true,70000));
     p.reply(first,0,false);p.loss(first,15000);
     assertFalse(p.mayTryOther(17999));
     assertEquals(0,p.pick(first,false,true,17999));
     assertEquals(0,p.pick(first,false,true,18000)); // first observation
     assertEquals(0,p.pick(first,false,true,18100)); // too soon
     assertEquals(next,p.pick(first,false,true,18750));
     assertEquals(first,p.good);assertEquals(0,p.switches);
     p.reply(next,19000,true);assertEquals(next,p.good);assertEquals(1,p.switches);
     assertFalse(p.mayTryOther(50000));
     p.loss(next,21000);assertFalse(p.mayTryOther(33999));
     assertEquals(0,p.pick(next,false,true,34000));
     assertEquals(first,p.pick(next,false,true,34500));
     p.reply(first,35000,true);assertEquals(2,p.switches);
   }
 }
 @Test public void carOffAndBack(){
   RoutePlan p=new RoutePlan();p.reply(Cable.USB,100,false);
   p.loss(Cable.USB,32100);
   for(int t=33100;t<21600000;t+=3000)assertEquals(0,p.pick(Cable.USB,false,false,t));
   assertEquals(Cable.USB,p.pick(Cable.USB,true,true,21600000));
   p.reply(Cable.USB,21601000,false);assertEquals(0,p.switches);
 }
 @Test public void momentaryUnplugAndFalseBackup(){
   RoutePlan p=new RoutePlan();p.reply(Cable.USB,0,false);p.loss(Cable.USB,1000);
   assertEquals(0,p.pick(Cable.USB,false,true,4010));
   assertEquals(0,p.pick(Cable.USB,false,false,4590));
   assertEquals(0,p.pick(Cable.USB,false,true,5300));
   assertEquals(Cable.USB,p.pick(Cable.USB,true,true,5900));
   assertEquals(0,p.switches);
 }
 @Test public void badPrimaryWithPortStillOpen(){
   RoutePlan p=new RoutePlan();p.reply(Cable.BT,0,false);p.loss(Cable.BT,22000);
   assertEquals(Cable.BT,p.pick(Cable.BT,true,true,26500));
   p.loss(Cable.BT,38200);
   assertEquals(0,p.pick(Cable.BT,true,true,39100));
   assertEquals(Cable.USB,p.pick(Cable.BT,true,true,39800));
   assertEquals(Cable.BT,p.good);
   p.loss(Cable.USB,42000);assertEquals(Cable.BT,p.pick(Cable.BT,true,false,43800));
   assertEquals(0,p.switches);
 }
 @Test public void independentAgeAndHungWrites(){
   LinkWatch w=new LinkWatch(Cable.BT,1);TestSink s=new TestSink();w.focus(s);
   int token=w.offer(s,10);assertTrue(w.begin(token,30));w.done(token,110,10,true,null);
   assertTrue(w.allowInput(180));assertEquals(110,w.lastPicture());
   int stuck=w.offer(s,1000);assertTrue(w.begin(stuck,1020));
   assertFalse(w.slow(3999));assertTrue(w.slow(4120));assertFalse(w.allowInput(4140));
   assertTrue(w.ping(true,2120,4520));assertFalse(w.blocked(7400));
   assertTrue(w.blocked(7500));assertTrue(w.blocked(181000));
   assertEquals(110,w.lastPicture());assertEquals("180 s",LinkWatch.age(181000,w.lastPicture()));
   w.close();w.done(stuck,181020,181000,true,null);assertEquals(-1,w.lastPicture());
 }
 @Test public void onlyActualTimeoutOrFailureCounts(){
   LinkWatch w=new LinkWatch(Cable.USB,0);TestSink s=new TestSink();w.focus(s);
   for(int i=0;i<240;i++){
     long n=i*6000;
     assertTrue(w.ping(true,n,n+100));assertFalse(w.blocked(n+5900));
   }
   for(int i=0;i<70;i++){
     long n=1450000+1000*i;
     int k=w.offer(s,n);assertTrue(w.begin(k,n+30));w.done(k,n+210,n,true,null);
     assertTrue(w.ping(false,n,n+400));assertFalse(w.slow(n+990));assertTrue(w.allowInput(n+990));
   }
   w.focus(null);assertFalse(w.blocked(9000000));assertFalse(w.allowInput(9000000));
   assertFalse(w.ping(false,9000000,9003500));assertFalse(w.blocked(9003600));
   assertTrue(w.ping(true,9003900,9004050));assertFalse(w.blocked(9004400));
   assertFalse(w.ping(false,9005500,9009000));assertFalse(w.ping(false,9009500,9013000));
   assertTrue(w.blocked(9013000));
 }
 @Test public void writeHiccupDoesNotDislodgeUsb(){
   LinkWatch w=new LinkWatch(Cable.USB,0);TestSink s=new TestSink();w.focus(s);
   int a=w.offer(s,1000);assertTrue(w.begin(a,1020));w.done(a,1070,1000,true,"Timeout");
   assertFalse(w.hasReply());assertFalse(w.blocked(6000));
   int b=w.offer(s,6250);w.begin(b,6270);w.done(b,6320,6210,true,null);
   assertFalse(w.slow(6400));assertTrue(w.allowInput(6500));assertFalse(w.blocked(6600));
   int queued=w.offer(s,8000);w.focus(null);w.done(queued,8010,7999,true,null);
   assertEquals(-1,w.lastPicture());assertFalse(w.blocked(1000000));
 }
 @Test public void oldResultCannotReviveReconnectedView(){
   LinkWatch w=new LinkWatch(Cable.BT,0);TestSink s=new TestSink();w.focus(s);
   int id=w.offer(s,0);w.begin(id,10);w.focus(null);w.focus(s);int next=w.offer(s,100);
   w.done(id,122,0,true,null);assertFalse(w.hasReply());assertFalse(w.allowInput(122));
   assertTrue(w.begin(next,151));w.done(next,299,100,true,null);
   assertTrue(w.allowInput(303));w.done(id,320,10,true,"Failed");assertTrue(w.allowInput(321));
   assertEquals(299,w.lastPicture());assertEquals(0,w.offer(new TestSink(),450));
 }
 @Test public void interruptionOnlyOnBluetooth()throws Exception{
   for(int p:new int[]{Cable.USB,Cable.BT}){
    TestSink s=new TestSink();LinkWatch w=new LinkWatch(p,1);w.focus(s);
    java.util.concurrent.CountDownLatch begun=new java.util.concurrent.CountDownLatch(1);
    Thread t=new Thread(()->{
      int k=w.offer(s,200);w.begin(k,200);begun.countDown();
      try{new java.util.concurrent.CountDownLatch(1).await();}
      catch(InterruptedException e){w.done(k,3410,180,true,"Interrupted");}
    });
    t.setDaemon(true);w.carThread=t;t.start();
    try{
      assertTrue(begun.await(2,java.util.concurrent.TimeUnit.SECONDS));w.retryWrite(3300);assertTrue(t.isAlive());
      t.join(30);w.retryWrite(3401);
      if(p==Cable.BT){t.join(800);assertFalse(t.isAlive());assertTrue(w.slow(3550));}
      else{assertTrue(t.isAlive());assertFalse(t.isInterrupted());}
    }finally{t.interrupt();t.join(1200);}
   }
 }
 @Test public void miniRegistrationIsTargeted() throws Exception{
   android.content.Context c=org.robolectric.RuntimeEnvironment.getApplication();
   Intent i=MiniLink.announcement(c);
   assertEquals("com.bmwgroup.connected.app.action.ACTION_CAR_APPLICATION_REGISTERING",i.getAction());
   assertEquals(Cable.MINI,i.getPackage());assertEquals(c.getPackageName(),i.getStringExtra("EXTRA_APPLICATION_ID"));
   assertEquals("MINI",i.getSerializableExtra("EXTRA_APPLICATION_BRAND",java.io.Serializable.class).toString());
   assertEquals(MiniLink.START,i.getStringExtra("EXTRA_APPLICATION_CONNECT_RECEIVER_ACTION"));
   assertEquals(MiniLink.STOP,i.getStringExtra("EXTRA_APPLICATION_DISCONNECT_RECEIVER_ACTION"));
   assertFalse(i.hasExtra("EXTRA_HOST"));assertFalse(i.hasExtra("EXTRA_PORT"));
 }
 @Test public void miniMessagesCannotChangeTransport(){
   Board b=connected(new TestHost());newCable(b);Cable c=Cable.active;
   try{
     c.registered=c.wanted=c.connecting=Cable.USB;c.mini.listen();
     c.mini.request(Cable.now(),false);assertEquals(0,c.mini.requests);
     Intent forged=new Intent(MiniLink.PREFIX+"TRANSPORT_SWITCH").putExtra("EXTRA_PORT",4007).putExtra("EXTRA_HOST","invalid");
     c.mini.onReceive(b,forged);assertEquals(4004,c.connecting);assertEquals(-1,c.mini.lastHint);
     c.select(Cable.BT);assertEquals(1,c.mini.requests);
     c.mini.onReceive(b,forged);assertEquals(4004,c.connecting);
     c.mini.request(Cable.now()+1000,true);assertEquals(1,c.mini.requests);
     assertFalse(c.mini.due(c.mini.lastRequest+11999,false));
     assertTrue(c.mini.due(c.mini.lastRequest+12000,false));
     c.select(Cable.USB);assertEquals(4004,c.registered);assertEquals(0,c.recoveries);
   }finally{c.mini.close();Cable.active=null;disconnect();}
 }
 static class Echo implements Capture.CheckedSink {
   int ok,legacy;boolean accept=true;Bitmap last;
   public int getMinFrameTime(){return 0;}
   public boolean checkedFrame(byte[] b){
     if(!accept)return false;
     ok++;last=BitmapFactory.decodeByteArray(b,0,b.length);return true;
   }
   public void sendFrame(byte[] b){legacy++;last=BitmapFactory.decodeByteArray(b,0,b.length);}
 }
 Cable monitor(Board b,int port){
   newCable(b);Cable c=Cable.active;
   c.registered=c.connecting=c.wanted=port;c.watch=new LinkWatch(port,Cable.now());c.routes.reply(port,Cable.now(),false);
   c.nextCheck=Long.MAX_VALUE;b.cable=c;
   return c;
 }
 @Test public void noCallbackNoFalseSuccess(){
   Board b=connected(new TestHost());Cable c=monitor(b,Cable.BT);
   Echo e=new Echo();e.accept=false;
   try{
     Capture.attach(e,new Handler(Looper.getMainLooper()),new Point(b.w,b.h),30);flush();
     frame(b,Color.RED);assertFalse(c.watch.hasReply());assertEquals(0,b.lastCarSent);assertNull(b.armed);
     e.accept=true;waitMs(100);frame(b,Color.BLUE);
     assertTrue(c.watch.hasReply());assertTrue(Color.blue(e.last.getPixel(27,18))>210);
     assertEquals(1,e.ok);assertEquals(0,e.legacy);assertTrue(b.dialAllowed());assertSame(e,b.armed);
   }finally{Capture.detach(e);flush();Cable.active=null;disconnect();}
 }
 @Test public void usbStaysOnOriginalCallAndQuality(){
   Board b=connected(new TestHost());Cable c=monitor(b,Cable.USB);
   Echo e=new Echo();
   try{
     Capture.attach(e,new Handler(Looper.getMainLooper()),new Point(b.w,b.h),85);flush();
     b.frame=scene(false);b.source=()->true;int original=sizeAt(b.frame,85);
     for(int i=0;i<12;i++){b.step();flush();waitMs(68);}
     assertEquals(12,e.legacy);assertEquals(0,e.ok);assertTrue(b.picture.status().contains((original+500)/1000+" kB"));
     assertEquals(0,c.recoveries);assertEquals(0,c.mini.requests);assertTrue(b.dialAllowed());
   }finally{Capture.detach(e);flush();Cable.active=null;disconnect();}
 }
 @Test public void stuckCheckAndStaleOwnerIgnored(){
   Board b=connected(new TestHost());Cable c=monitor(b,Cable.BT);LinkWatch w=c.watch;
   try{
     waitMs(3700);long n=Cable.now();c.ping=new Cable.Check(w,c.current,n-3600);
     c.supervise(w,c.current,n);assertEquals(1,w.misses());assertEquals(Cable.BT,c.registered);
     c.ping=new Cable.Check(w,c.current,n);c.supervise(w,c.current,n+3601);
     assertEquals(0,c.connecting);assertNull(c.watch);assertEquals(1,c.recoveries);
     assertTrue(w.closed);assertTrue(b.running);assertEquals(34,b.displayId);
     assertNull(Capture.sink);assertNull(b.armed);
     c.watch=new LinkWatch(Cable.USB,n+3700);c.connecting=Cable.USB;
     c.supervise(w,new Object(),n+7200);assertEquals(0,c.registered);assertEquals(Cable.USB,c.connecting);
   }finally{Cable.active=null;disconnect();}
 }
 @Test public void manualSwitchExpiresWithoutDroppingWorkingRoute(){
   Board b=connected(new TestHost());Cable c=monitor(b,Cable.USB);
   try{
     c.select(Cable.BT);assertEquals(Cable.BT,c.wanted);assertEquals(Cable.USB,c.registered);
     c.routes.manualUntil=Cable.now()-1;c.run();
     assertEquals(Cable.USB,c.wanted);assertEquals(Cable.USB,c.registered);
     assertEquals(0,c.recoveries);assertTrue(b.running);
   }finally{Cable.active=null;disconnect();}
 }
 @Test public void freshnessShownIndependently()throws Exception{
   try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
     Panel p=ac.get();flush();Board b=connected(new TestHost());Cable c=monitor(b,Cable.BT);
     Echo e=new Echo();
     try{
       Capture.attach(e,new Handler(Looper.getMainLooper()),new Point(b.w,b.h),30);flush();
       b.frame=scene(true);b.source=()->true;b.step();flush();waitMs(680);
       assertTrue(p.details.getText().toString().contains("MINI reply"));assertFalse(p.details.getText().toString().contains("Last frame"));
       render(p.page,p.dp(412),"bt-connected.png");
       long n=Cable.now();int id=c.watch.offer(e,n);c.watch.begin(id,n);waitMs(4200);b.seenAt=Cable.now();waitMs(210);
       assertEquals("Check MINI display",p.info.getText().toString());assertFalse(b.dialAllowed());
       assertTrue(p.details.getText().toString().contains("Phone <1 s"));
       assertTrue(p.transport.getText().toString().contains("stale"));
       render(p.page,p.dp(412),"bt-stalled.png");
       c.watch.done(id,Cable.now(),n,true,"Timeout");waitMs(130);b.step();flush();waitMs(270);
       assertTrue(b.dialAllowed());assertEquals("MINI connected",p.info.getText().toString());
     }finally{Capture.detach(e);flush();Cable.active=null;disconnect();Board.preview=null;}
   }
 }
 // Exercise the actual scanner, switch and supervision callbacks on a virtual clock.
 // The owner substitutes only Android binding and MINI endpoint availability.
 public static class RouteOwner extends SimService {
   int binds,released,scans,available;
   Intent attempt;
   ServiceConnection listener;
   @Override public boolean bindService(Intent i,ServiceConnection token,int flags){
     assertNull(listener);assertTrue(Cable.accepting(i));attempt=i;listener=token;binds++;return true;
   }
   @Override public void unbindService(ServiceConnection token){
     assertSame(listener,token);released++;listener=null;
   }
 }
 Cable fixture(Board b,int first){
   RouteOwner svc=Robolectric.buildService(RouteOwner.class).create().get();
   Cable c=new Cable(svc,first);Cable.active=c;b.cable=c;c.worker=new Handler(Looper.getMainLooper());
   svc.available=first;
   c.listener=port->{svc.scans++;return svc.available==0||port==svc.available;};
   c.run();flush();assertEquals(1,svc.binds);assertEquals(first,c.connecting);
   verifyRoute(c,first);
   return c;
 }
 void verifyRoute(Cable c,int route){
   assertEquals(route,c.connecting);assertEquals(0,c.registered);
   Cable.bound(c.owner);c.nextCheck=Long.MAX_VALUE;
   c.run();assertEquals(0,c.registered);
   LinkWatch w=c.watch;TestSink s=new TestSink();w.focus(s);
   int k=w.offer(s,Cable.now());assertTrue(w.begin(k,Cable.now()));
   w.done(k,Cable.now(),Cable.now(),true,null);c.run();
   assertEquals(route,c.registered);assertEquals(route,c.wanted);
 }
 void endFixture(Cable c){
   c.closed=true;Board.main.removeCallbacks(c);Cable.active=null;disconnect();
 }
 @Test public void automaticSwitchAndOldBinderRace(){
   for(int first:new int[]{Cable.USB,Cable.BT}){
     int spare=Cable.other(first);
     Board b=connected(new TestHost());Cable c=fixture(b,first);RouteOwner owner=(RouteOwner)c.owner;
     try{
       owner.available=0;
       waitMs(15000);assertEquals(1,owner.scans);assertEquals(0,owner.released);
       long n=Cable.now();c.ping=new Cable.Check(c.watch,c.current,n-3800);
       c.run();assertEquals(1,c.watch.misses());assertEquals(first,c.registered);
       c.ping=new Cable.Check(c.watch,c.current,n);c.ping.ok=c.ping.done=true;c.run();
       c.nextCheck=Long.MAX_VALUE;assertEquals(0,c.watch.misses());
       Intent old=owner.attempt;ServiceConnection retired=owner.listener;
       assertTrue(Cable.accepting(old));owner.available=spare;
       retired.onServiceDisconnected(null);
       assertFalse(Cable.accepting(old));assertNull(Capture.sink);assertEquals(1,owner.released);
       waitMs(2980);assertEquals(1,owner.binds);assertEquals(0,c.connecting);
       waitMs(3000);assertEquals(2,owner.binds);assertEquals(spare,c.connecting);assertEquals(0,c.registered);
       assertEquals(0,c.routes.switches);assertFalse(Cable.accepting(old));assertTrue(Cable.accepting(owner.attempt));
       verifyRoute(c,spare);assertEquals(1,c.routes.switches);
       int scans=owner.scans;owner.available=0;retired.onBindingDied(null);waitMs(30000);
       assertEquals(scans,owner.scans);assertEquals(2,owner.binds);assertEquals(1,owner.released);
       assertEquals(spare,c.registered);assertEquals(34,b.displayId);assertTrue(b.running);
     }finally{endFixture(c);}
   }
 }
 @Test public void failedManualHandoffRollsBackAndCanSwitchAgain(){
   Board b=connected(new TestHost());Cable c=fixture(b,Cable.USB);RouteOwner owner=(RouteOwner)c.owner;
   try{
     c.select(Cable.BT);waitMs(4900);assertEquals(1,owner.binds);assertEquals(0,owner.released);
     assertEquals(1,c.mini.requests);assertEquals(Cable.USB,c.registered);
     owner.available=0;waitMs(4600);assertEquals(Cable.BT,c.connecting);assertEquals(Cable.USB,c.returnPort);
     owner.listener.onNullBinding(null);waitMs(1400);assertEquals(Cable.USB,c.connecting);verifyRoute(c,Cable.USB);
     assertEquals(0,c.routes.switches);assertEquals(0,c.returnPort);
     c.select(Cable.BT);waitMs(2400);verifyRoute(c,Cable.BT);
     assertEquals(0,c.returnPort);assertEquals(0,c.routes.switches);assertTrue(b.running);
     assertEquals(34,b.displayId);assertEquals(4,owner.binds);
   }finally{endFixture(c);}
 }
 @Test public void parkedReconnectAndCancelPendingSelection(){
   Board b=connected(new TestHost());Cable c=fixture(b,Cable.BT);RouteOwner owner=(RouteOwner)c.owner;
   try{
     owner.available=0;c.select(Cable.USB);flush();c.select(Cable.BT);waitMs(1800);
     assertEquals(1,owner.binds);assertEquals(0,owner.released);assertEquals(Cable.BT,c.registered);
     waitMs(400);c.retry();waitMs(1600);assertEquals(2,owner.binds);assertEquals(1,owner.released);
     verifyRoute(c,Cable.BT);assertEquals(2,c.mini.requests);assertTrue(b.running);
     assertEquals(34,b.displayId);assertEquals(0,c.routes.switches);
   }finally{endFixture(c);}
 }
 @Test public void miniForegroundRetryMustMatchTheSameRequest(){
   try(ActivityController<Panel> ac=Robolectric.buildActivity(Panel.class).setup()){
     Panel p=ac.get();Board b=connected(new TestHost());Cable c=fixture(b,Cable.USB);
     try{
       assertEquals(0,c.retryTarget());c.select(Cable.BT);waitMs(19000);
       assertEquals(Cable.USB,c.registered);assertEquals(Cable.USB,c.wanted);
       assertEquals("Open MINI & retry Bluetooth",p.miniRow.getText().toString());
       p.openedFor=c;p.retryAfterMini=c.retryTarget();p.afterMini();
       assertEquals(Cable.BT,c.wanted);assertEquals(Cable.USB,c.registered);
       assertTrue(c.routes.requested(Cable.now()));assertNull(p.openedFor);
       p.openedFor=c;p.retryAfterMini=c.retryTarget();c.select(Cable.USB);p.afterMini();
       assertEquals(0,c.retryTarget());assertEquals(Cable.USB,c.wanted);
       assertEquals(0,((RouteOwner)c.owner).released);
     }finally{endFixture(c);}
   }
 }
 @Test public void halfOpenedCandidateVanishes(){
   Board b=connected(new TestHost());Cable c=fixture(b,Cable.BT);RouteOwner owner=(RouteOwner)c.owner;
   try{
     owner.available=0;c.select(Cable.USB);waitMs(1080);
     assertEquals(Cable.BT,c.returnPort);assertEquals(0,c.connecting);
     owner.available=Cable.BT;waitMs(3400);verifyRoute(c,Cable.BT);
     assertEquals(Cable.USB,c.retryTarget());assertEquals(0,c.routes.switches);
     assertEquals(2,owner.binds);assertTrue(b.running);
   }finally{endFixture(c);}
 }
 @Test public void lateDeliveryAfterOneErrorGetsItsOwnBudget(){
   TestSink s=new TestSink();LinkWatch w=new LinkWatch(Cable.USB,0);w.focus(s);
   int previous=w.offer(s,50);w.begin(previous,60);w.done(previous,90,45,true,"Failed");
   int next=w.offer(s,60000);w.begin(next,60003);
   assertFalse(w.blocked(60150));w.done(next,60200,59800,true,null);
   assertTrue(w.allowInput(60500));assertFalse(w.slow(60500));
 }
}
