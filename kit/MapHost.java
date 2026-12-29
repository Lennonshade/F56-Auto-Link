package uk.mirrorlab.autolink;

import android.app.ActivityManager;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.*;
import android.view.Display;
import android.view.Surface;
import java.io.*;
import java.util.concurrent.TimeUnit;

/**
 * Bound Shizuku UserService. No listening socket, command interpreter or client-supplied
 * package/display ID. Only the installing app UID may request a session. No root mode.
 */
@SuppressWarnings("deprecation")
public final class MapHost extends Binder {
 private final int client;
 private final Context app;
 private Context shell;
 private VirtualDisplay display;
 private Surface surface;
 private int id=-1,width,height;
 private static final int SHELL=2000;
 // AOSP DisplayManager flags. Android checks ADD_TRUSTED_DISPLAY for the trusted flag.
 private static final int OWN_FOCUS=1<<14, NO_STEAL=1<<16, TRUSTED=1<<10, TOUCH=1<<6, DESTROY_CONTENT=1<<8;
 public MapHost(Context c){
  app=c; client=c.getApplicationInfo().uid;
  attachInterface(null,Rules.TOKEN);
 }
 private void clear(){
  id=-1;
  if(display!=null){try{display.release();}catch(RuntimeException ignored){} display=null;}
  if(surface!=null){surface.release();surface=null;}
 }
 private boolean valid(){
  return id>0&&display!=null&&display.getDisplay().isValid()&&display.getDisplay().getDisplayId()==id;
 }
 private int create(Surface s,int w,int h,boolean independent) throws Exception {
  clear();surface=s;
  if(!Rules.size(w,h)||s==null||!s.isValid())return Rules.FAILED;
  if(shell==null)shell=app.createPackageContext("com.android.shell",0);
  if(shell.getApplicationInfo().uid!=SHELL)return Rules.DENIED;
  DisplayManager dm=shell.getSystemService(DisplayManager.class);
  // Only the separate private surface may have independent lock state.
  int f=DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY|DESTROY_CONTENT|TOUCH;
  if(shell.checkSelfPermission("android.permission.ADD_TRUSTED_DISPLAY")!=0)return Rules.DENIED;
  f|=TRUSTED|OWN_FOCUS|NO_STEAL;
  if(independent){
   if(shell.checkSelfPermission("android.permission.ADD_ALWAYS_UNLOCKED_DISPLAY")!=0)return Rules.DENIED;
   f|=(1<<11)|(1<<12);
  }
  display=dm.createVirtualDisplay("F56 Open Headunit",w,h,Rules.dpi(h),s,f,null,new Handler(Looper.getMainLooper()));
  if(display==null)return Rules.FAILED;
  Display d=display.getDisplay();
  if((d.getFlags()&Display.FLAG_PRIVATE)==0||d.getDisplayId()<=0){clear();return Rules.DENIED;}
  width=w;height=h;id=d.getDisplayId();return id;
 }
 private int state(){
  if(!valid())return Rules.GONE;
  stage=6;
  return select(shell.getSystemService(ActivityManager.class).getRunningTasks(8),id);
 }
 static int select(java.util.List<ActivityManager.RunningTaskInfo> tasks,int id){
  boolean readable=false;
  for(ActivityManager.RunningTaskInfo t:tasks){
   if(!t.isVisible())continue;
   int d=Rules.taskDisplay(t.toString());
   if(d>=0)readable=true;
   if(d!=id)continue;
   return t.topActivity!=null&&Rules.MAPS.equals(t.topActivity.getPackageName())?Rules.MAP:Rules.OTHER;
  }
  return readable||tasks.isEmpty()?Rules.WAIT:Rules.UNVERIFIED;
 }
 // Fixed executables and arguments. No sh -c. Never return command output or log the destination.
 private int stage;
 private int run(String[] args) throws Exception{
  stage=3;
  java.lang.Process p=new ProcessBuilder(args).redirectErrorStream(true).start();
  try{
   stage=4;
   if(!p.waitFor(5,TimeUnit.SECONDS)){p.destroyForcibly();return -6;}

   stage=5;
   try(BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))){
    for(String line;(line=r.readLine())!=null;){
     String low=line.toLowerCase(java.util.Locale.ROOT);
     if(low.contains("unable to resolve")||low.contains("does not exist")||low.contains("not found"))return -7;
     if(low.contains("securityexception")||low.contains("permission denial")||low.contains("not allowed"))return -8;
     if(low.contains("unknown option")||low.contains("illegalargument"))return -9;
     if(line.startsWith("Error")||line.contains("SecurityException")||line.contains("Exception occurred"))return -13;
    }
   }
   return p.exitValue()==0?1:-12;
  }finally{p.destroy();}
 }
 private int open(String dest)throws Exception{
  if(!valid())return Rules.GONE;
  stage=2;
  String[] args=Rules.command(Rules.launch(id,dest));
  try{return run(args);}catch(IOException e){return -10;}
 }
 static String[] dialCommand(int id,int k){
  if(id<=0)return null;
  String d=String.valueOf(id);
  // Open Headunit v4.2.2 AapTransport.send turns SOFT_LEFT and SOFT_RIGHT
  // into negative and positive relative scroll events. Use only this display.
  if(k==android.view.KeyEvent.KEYCODE_SOFT_LEFT||k==android.view.KeyEvent.KEYCODE_SOFT_RIGHT)
    return new String[]{"/system/bin/input","-d",d,"keyevent",String.valueOf(k)};
  if(k==201||k==202)return new String[]{"/system/bin/input","rotaryencoder","-d",d,"scroll","--axis",k==201?"SCROLL,1":"SCROLL,-1"};
  if(k==204)return new String[]{"/system/bin/input","keyboard","-d",d,"keycombination","59","61"};
  if(k==203||k==4||k>=19&&k<=23)return new String[]{"/system/bin/input","-d",d,"keyevent",k==203?"61":String.valueOf(k)};
  return null;
 }
 private int tap(int x,int y)throws Exception{
  if(x<0||x>=width||y<0||y>=height||state()!=Rules.MAP)return Rules.DENIED;
  return run(new String[]{"/system/bin/input","-d",String.valueOf(id),"tap",String.valueOf(x),String.valueOf(y)});
 }
 @Override protected synchronized boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
  int uid=getCallingUid();
  if(code==Rules.DESTROY&&uid==SHELL){clear();System.exit(0);return true;}
  if(code<Rules.CREATE||code>Rules.KEY)return super.onTransact(code,in,out,flags);
  if(uid!=client||client<10000||android.os.Process.myUid()!=SHELL)throw new SecurityException();
  in.enforceInterface(Rules.TOKEN);
  long identity=Binder.clearCallingIdentity();
  stage=1;int result=Rules.FAILED;
  try{
   switch(code){
    case Rules.CREATE:result=create(in.readTypedObject(Surface.CREATOR),in.readInt(),in.readInt(),in.readBoolean());break;
    case Rules.OPEN:result=open(in.readString());break;
    case Rules.STATE:result=state();break;
    case Rules.TAP:result=tap(in.readInt(),in.readInt());break;
    case Rules.KEY:{String[] cmd=dialCommand(id,in.readInt());result=Rules.DENIED;if(cmd!=null&&state()==Rules.MAP)result=run(cmd);break;}
    case Rules.CLOSE:clear();result=1;break;
   }
  }catch(SecurityException e){result=Rules.DENIED;}
   catch(Exception|LinkageError e){result=Rules.fault(stage,e);}
  finally{Binder.restoreCallingIdentity(identity);}
  if(out!=null){out.writeNoException();out.writeInt(result);}
  return true;
 }
}
