package uk.mirrorlab.autolink;

import android.content.*;
import android.os.SystemClock;

/** Only active during an explicitly started session. Ask MINI to recognise this
 * app via its companion API. MINI chooses which data connections it exposes. */
final class MiniLink extends BroadcastReceiver {
 static final String PREFIX="com.bmwgroup.connected.accessory.ACTION_CAR_ACCESSORY_";
 static final String START="uk.mirrorlab.autolink.MINI_CONNECTED",STOP="uk.mirrorlab.autolink.MINI_DISCONNECTED";
 final Cable cable;
 boolean listening;
 long lastRequest=-1,lastHint=-1;
 int requests;
 String state="";
 Object access;
 MiniLink(Cable c){cable=c;}
 void listen(){
   IntentFilter filter=new IntentFilter();
   for(String name:new String[]{PREFIX+"ATTACHED",PREFIX+"DETACHED",PREFIX+"TRANSPORT_SWITCH",START,STOP})filter.addAction(name);
   try{cable.owner.registerReceiver(this,filter,Context.RECEIVER_EXPORTED);listening=true;}
   catch(RuntimeException ignored){}
 }
 void close(){
   if(listening)try{cable.owner.unregisterReceiver(this);}catch(RuntimeException ignored){}
   access=null;listening=false;
 }
 @Override public void onReceive(Context c,Intent i){
   // Do not trust incoming broadcasts to supply a host, port, route, identity
   // or disconnection. A hint can only bring forward an already due local check.
   if(i==null||!listening||!cable.live()||!cable.looking())return;
   String a=i.getAction();
   if(!(START.equals(a)||STOP.equals(a)||(PREFIX+"ATTACHED").equals(a)||
       (PREFIX+"DETACHED").equals(a)||(PREFIX+"TRANSPORT_SWITCH").equals(a)))return;
   long now=SystemClock.elapsedRealtime();
   if(lastHint>=0&&now-lastHint<1000)return;
   lastHint=now;cable.nextScan=0;cable.wake(60);
 }
 static Intent announcement(Context c)throws Exception{
   Class<?> b=Class.forName("com.bmwgroup.connected.car.app.BrandType"),s=String.class;
   Class<?> info=Class.forName(Cable.KIT+"android.CarAPIAppInfo");
   Object app=info.getConstructor(s,s,s,s,s,b,s,s,byte[].class).newInstance(
     c.getPackageName(),"F56 Auto Link","Multimedia","v2","v2",
     b.getField("MINI").get(null),START,STOP,null);
   return ((Intent)Cable.call(app,"toIntent")).setPackage(Cable.MINI);
 }
 boolean ensureAccess(Context c)throws Exception{
   if(access==null){
     Object companion=Class.forName(Cable.KIT+"android.security.SecurityAccess").getField("Companion").get(null);
     access=companion.getClass().getMethod("getInstance",Context.class).invoke(companion,c);
   }
   Class<?> type=access.getClass();
   if(Boolean.TRUE.equals(type.getMethod("isConnected",String.class).invoke(access,"mini")))return true;
   if(!Boolean.TRUE.equals(type.getMethod("isConnecting",String.class).invoke(access,"mini")))Cable.call(access,"connect");
   return false;
 }
 boolean due(long now,boolean user){
   return lastRequest<0||now-lastRequest>=(user?2000:requests<3?12000:60000);
 }
 void request(long now,boolean user){
   if(!cable.live()||!cable.looking()||!due(now,user))return;
   lastRequest=now;requests++;
   Context c=cable.owner.getApplicationContext();
   // Some MINI versions ignore the older Car API. Never infer success from sending a broadcast.
   try{c.sendBroadcast(announcement(c));}catch(Exception|LinkageError ignored){}
   state="Checking for a data connection";
   // During a manual handoff, never disconnect or rebind a working service.
   if(cable.current==null&&cable.connecting==0){
     try{state=ensureAccess(c)?"Authorisation service available":"Requested authorisation service";}
     catch(Exception|LinkageError ignored){state="Open MINI to check access";}
   }
 }
}
