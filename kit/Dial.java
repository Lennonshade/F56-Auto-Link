package uk.mirrorlab.autolink;
import android.os.Handler;
import android.os.SystemClock;
import java.util.*;
import java.lang.reflect.*;
/** Uses the existing list in state 19. Rotary settings are remembered across receiver sessions. */
public final class Dial {
 static final String[] menu={"Left","Right","Select","Up","Down","Back"};
 static final int[] keys={21,22,23,19,20,4};
 static volatile int mode,revision;
 static volatile long expires;
 static volatile Object view,focus;
 static volatile boolean ready;
 static volatile String log="";
 static long lastClick;
 static int applied=-1;
 static volatile Object installed;
 static synchronized void note(String s){
   String[] a=log.split("\n");StringBuilder b=new StringBuilder(s);
   for(int i=0;i<Math.min(a.length,6);i++)if(!a[i].isEmpty())b.append("\n").append(a[i]);
   log=b.toString();
 }
 static int preferred(){int m=Panel.prefs.getInt("dial12",11);return m==0||m==2||m==3||m==5||m==6||m==7||m==9||m==10?m:11;}
 static void choose(int m){
   Panel.prefs.edit().putInt("dial12",m).apply();
   Board b=Board.active;
   if(b!=null)b.dialPending=m!=0;
   if(m==0||b!=null&&b.show&&Capture.sink!=null)start(m);
   else note("Saved for the next live connection");
 }
 static String status(){
   return (mode==0?"Controls off":(mode==1?"Listening":mode==2?"Dial · horizontal":mode==3?"Dial · vertical":mode==11?smartLabel():mode==10?"Flick · "+window()+" ms":mode==9?badge():mode==6?"Native rotary":mode==7?"Tab navigation":mode==5?(vertical?"Cursor · Y":"Cursor · X"):"Dial")+(expires==Long.MAX_VALUE?" · session":"   "+Math.max(0,(expires-SystemClock.elapsedRealtime()+999)/1000)+" s"))+"\n"+log;
 }
 static void start(int target){
   if(target!=0&&(Board.active==null||Capture.sink==null||!Board.active.show)){
     note("Start Self Mode and open Auto Link on the MINI first.");return;
   }
   resetCombo();mode=0;cursor=null;vertical=false;ready=false;int ticket=++revision;
   if(Board.active!=null)Board.active.dialPending=false;
   expires=target==2||target==3||target>=5&&target<=7||target==9||target==10||target==11?Long.MAX_VALUE:SystemClock.elapsedRealtime()+120000;mode=target;
   if(target!=0){
     log="Requesting list focus…";
     if(target==1)Capture.ui.postDelayed(()->{if(ticket==revision)start(0);},120000);
   }
   refresh();
 }
 static void disconnected(){
   resetCombo();revision++;cursor=null;vertical=false;ready=false;focus=null;installed=null;view=null;
   if(mode!=0){mode=0;note("Dashboard closed · controls paused");}
 }
 static void refresh(){
   Handler h=Capture.worker; Object v=view;
   if(h!=null&&v!=null)h.post(()->{if(view==v)apply(v);});
 }
 static Object get(Object obj,String method)throws Exception{return obj.getClass().getMethod(method).invoke(obj);}
 static void prop(Object list,int id,Object value)throws Exception{
   list.getClass().getMethod("setProperty",int.class,Object.class).invoke(list,id,value);
 }
 static void centre(Object f,int row)throws Exception{
   Map<Byte,Integer> a=new HashMap<>();a.put((byte)0,133);a.put((byte)41,row);
   f.getClass().getMethod("triggerEvent",Map.class).invoke(f,a);
 }
 static void visible(Object l,boolean b)throws Exception{l.getClass().getMethod("setVisible",boolean.class).invoke(l,b);}
 // Called on the car worker in ImageState.showImage. Reconfigure only on mode change.
 public static void apply(Object v){
   view=v;int r=revision,m=mode;
   if(installed==v&&r==applied)return;
   installed=v;applied=r;ready=false;focus=null;
   Object list=null;
   try{
     list=get(v,"getInfoList");visible(list,false);
     if(m==0)return;
     if(!Integer.valueOf(133).equals(get(list,"getId")))throw new IllegalStateException();
     Object model=null; for(Method method:list.getClass().getMethods())if(method.getName().equals("getModel")&&method.getReturnType().getName().endsWith("$RaListModel")&&method.getParameterTypes().length==0)model=method.invoke(list); if(model==null)throw new NoSuchMethodException();
     String prefix="io.bimmergestalt.idriveconnectkit.rhmi.RHMIModel$RaListModel$RHMIList";
     Class<?> c=Class.forName(prefix+"Concrete");
     prop(list,6,"*");
     Object rows=c.getConstructor(int.class,int.class,int.class).newInstance(1,0,0);
     Method add=c.getMethod("addRow",Object[].class);
     String[] titles=new String[]{"−","−","−","Auto Link","+","+","+"};
     for(String s:titles)add.invoke(rows,(Object)new Object[]{s});
     model.getClass().getMethod("setValue",Class.forName(prefix)).invoke(model,rows);
     prop(list,20,-50000);prop(list,21,0);
     Object app=get(list,"getApp");
     Object f=((Map<?,?>)get(app,"getEvents")).get(6);
     if(f==null)throw new IllegalStateException();
     visible(list,true);centre(f,3);
     if(revision==r){focus=f;ready=true;note("Focus requested · list 133");}
   }catch(Exception|LinkageError e){
     try{if(list!=null)visible(list,false);}catch(Exception ignored){}
     Throwable why=e.getCause()==null?e:e.getCause();
     note("List setup · "+why.getClass().getSimpleName());
   }
 }
 static int number(Map<?,?> args,int field){
   if(args!=null)for(Map.Entry<?,?> a:args.entrySet())
     if(a.getKey() instanceof Number&&((Number)a.getKey()).intValue()==field&&a.getValue() instanceof Number)
       return ((Number)a.getValue()).intValue();
   return -1;
 }
 static int translate(int m,int key){
   if(key!=21&&key!=22)return key;
   return m==6?(key==22?201:202):m==7?(key==22?203:204):key;
 }
 static int decode(int m,int id,int row){
   if(m<1||m>3)return 0;
   if(id==362)return 23;
   if(id!=363||row<0||row>6||row==3)return 0;
   return (m==3?19:21)+(row>3?1:0);
 }
 static boolean live(int ticket){
   return revision==ticket&&ready&&mode>=2&&SystemClock.elapsedRealtime()<expires&&Capture.sink!=null;
 }
 static void action(Integer id,Map<?,?> args){
   int r=revision,m=mode;long now=SystemClock.elapsedRealtime();
   if(id==null||m==0||now>=expires||(id!=362&&id!=363))return;
   int row=number(args,1);
   if(number(args,43)==2||!ready)return;
   if(id==363&&row==3)return;
   int key=decode(m>=5?2:m,id,row);
   if(id==363&&key!=0&&Panel.prefs.getBoolean("flip",true))key=(key==21?22:key==22?21:key==19?20:19);
   if(key==0){note("Action "+id+" · row "+row);return;}
   if(id==362&&m!=9&&m!=11){if(now-lastClick<350)return;lastClick=now;}
   String s="";for(int i=0;i<keys.length;i++)if(keys[i]==key)s=menu[i];
   note((id==362?"Press":"Turn")+" · "+s+"  ["+id+"]");
   Handler h=Capture.worker;Object f=focus;
   if(id==363&&h!=null&&f!=null)h.post(()->{
     if(r==revision&&ready&&focus==f)try{centre(f,3);}catch(Exception e){ready=false;note("Could not restore focus");}
   });
   if(m==11){Board board=Board.active;if(board!=null)board.feedback(now);smart(board,key,r,now);return;}
   if(m==10){speed(Board.active,key,r,now);return;}
   if(m==9){combo(Board.active,key,r,now);return;}
   key=translate(m,key);
   Board b=Board.active;if(b!=null&&live(r)){if(m==5)move(b,key,r,now);else b.dial(key,r,now);}
 }

 static volatile android.graphics.Point cursor;
 static volatile boolean vertical;
 static int step(int x,int limit,int dir,int stride){return Math.max(0,Math.min(limit-1,x+dir*stride));}
 static synchronized void move(Board b,int k,int r,long now){
   if(!b.dialAllowed()||!b.show||!live(r)||b.w<=0||b.h<=0)return;
   android.graphics.Point old=cursor;
   int x=old==null?b.w/2:old.x,y=old==null?b.h/2:old.y;
   if(k==23){
     if(old==null){cursor=new android.graphics.Point(x,y);return;}
     if(b.sentPointer!=old){note("Wait for cursor");return;}
     if(vertical){b.dial(100,r,now);return;}
     vertical=true;
   }else{
     int d=k==22?1:-1;
     if(vertical)y=step(y,b.h,d,Math.max(10,b.h/26));else x=step(x,b.w,d,Math.max(12,b.w/48));
   }
   cursor=new android.graphics.Point(x,y);
 }

 static volatile boolean buttons;
 static long first=-1;
 static int serial;
 static String badge(){return buttons?"BUTTONS":"PANELS";}
 static synchronized void resetCombo(){smartReset();flick.clear();first=-1;serial++;buttons=false;}
 static synchronized int gesture(int key,long now){
   if(key!=23){first=-1;serial++;return buttons?translate(7,key):key;}
   if(first>=0&&now-first<=500){
     if(now-first<60)return 0;
     first=-1;serial++;buttons=!buttons;return -1;
   }
   first=now;serial++;return -2;
 }
 static synchronized void combo(Board b,int key,int r,long now){
   if(b==null||!live(r)||!b.show||!b.dialAllowed()){resetCombo();return;}
   int result=gesture(key,now);
   if(result==-1){note(badge());return;}
   if(result>0){b.dial(result,r,now);return;}
   if(result!=-2)return;
   int stamp=serial,g=b.generation;
   Capture.ui.postDelayed(()->{
     synchronized(Dial.class){
       if(stamp!=serial)return;
       first=-1;
       long t=SystemClock.elapsedRealtime();
       if(live(r)&&mode==9&&Board.active==b&&b.show&&b.dialAllowed()&&g==b.generation&&t-now<=700)b.dial(23,r,t);
     }
   },510);
 }

 static int window(){return Math.max(70,Math.min(300,Panel.prefs.getInt("flickMs",150)));}
 static final Flick flick=new Flick();
 static final class Flick {
   int pending,stamp;
   long last=-1;
   boolean burst;int burstKey;
   void clear(){pending=0;stamp++;last=-1;burst=false;}
   int accept(int key,long now,int ms){
     if(key==23){clear();return 23;}
     long dt=now-last;last=now;
     if(burst&&burstKey==key&&dt<Math.max(230,ms)){return 0;}
     burst=false;
     if(pending!=0&&dt>=0&&dt<=ms){
       int old=pending;pending=0;stamp++;
       if(old!=key)return 0;
       burst=true;burstKey=key;return key;
     }
     pending=key;stamp++;return -1;
   }
   int finish(int ticket){
     if(ticket!=stamp||pending==0)return 0;
     int out=translate(7,pending);pending=0;stamp++;return out;
   }
 }
 static synchronized void speed(Board b,int key,int r,long now){
   if(b==null||!live(r)||(mode!=10&&mode!=11)||!b.show||!b.dialAllowed()){flick.clear();return;}
   int ms=window(),g=b.generation;
   long gap=flick.last<0?-1:now-flick.last;
   // The UI thread may be drawing a preview when the timer expires. Preserve
   // an older pending notch even when the next event reaches us first.
   if(mode==11&&flick.pending!=0&&(gap>ms||key!=flick.pending)){
     if(gap<=ms+150)flushStep(b,r,now);else flick.clear();
   }
   int result=flick.accept(key,now,ms);
   if(result>0){
     note(result==23?"Select":"Panel · "+gap+" ms");
     b.dial(result,r,now);
   }else if(result<0){
     int ticket=flick.stamp;
     Capture.ui.postDelayed(()->{
       synchronized(Dial.class){
         int out=flick.finish(ticket);long t=SystemClock.elapsedRealtime();
         if(out!=0&&live(r)&&(mode==10||mode==11&&!pointing())&&Board.active==b&&b.show&&b.dialAllowed()&&g==b.generation&&t-now<=ms+150){
           note("Button"+(gap<0||gap>1000?"":" · gap "+gap+" ms"));b.dial(stepKey(out),r,t);
         }
       }
     },ms+1);
   }
 }

 static volatile long buttonHint;
 static volatile boolean pointerMode,tabs;
 static boolean three(){return Panel.prefs.getBoolean("threeModes",false);}
 // Three independent layers. With the preference off, preserve the v12 flick recogniser.
 static void cycle(){
   if(!three()){tabs=false;pointerMode=!pointerMode;}
   else if(pointerMode){pointerMode=tabs=false;}
   else if(tabs){tabs=false;pointerMode=true;}
   else tabs=true;
 }
 static long down=-1;
 static int epoch;
 static void smartReset(){tabs=pointerMode=false;down=-1;epoch++;}
 static boolean pointing(){return mode==5||mode==11&&pointerMode;}
 static String smartLabel(){return pointerMode?"CURSOR":tabs?"TABS":"BUTTONS";}
 static int stepKey(int out){
   if(mode!=11)return out;
   if(out==204)return android.view.KeyEvent.KEYCODE_SOFT_LEFT;
   if(out==203&&!Panel.prefs.getBoolean("tabForward",false))return android.view.KeyEvent.KEYCODE_SOFT_RIGHT;
   return out;
 }
 static void flushStep(Board b,int r,long now){
   if(flick.pending!=0){
     int out=flick.finish(flick.stamp);
     if(out!=0)b.dial(stepKey(out),r,now);
   }
 }
 static int smartGesture(int key,long now){
   if(down>=0&&now-down<=450){
     if(key==23&&now-down<60)return 0;
     down=-1;epoch++;
     if(key==23){cycle();return 2;}

     return 1;
   }
   if(key==23){down=now;epoch++;return 4;}
   down=-1;epoch++;return 1;
 }
 static synchronized void smart(Board b,int key,int r,long now){
   if(b==null||!live(r)||mode!=11||!b.show||!b.dialAllowed()){down=-1;epoch++;flick.clear();return;}
   int a=smartGesture(key,now);
   if(a==1){
     if(pointerMode)move(b,key,r,now);
     else if(three()){
       // No timing classifier in this profile. Keep SOFT_LEFT for reverse.
       b.dial(tabs?key:stepKey(translate(7,key)),r,now);
     }else speed(b,key,r,now);
     return;
   }
   if(a==4&&!pointerMode)flushStep(b,r,now);
   flick.clear();
   if(a==2){b.controlEpoch++;vertical=false;cursor=pointerMode?new android.graphics.Point(b.w/2,b.h/2):null;}
   if(a==2){buttonHint=now+1800;note(smartLabel());}
   if(a!=4)return;
   int token=epoch,g=b.generation;
   Capture.ui.postDelayed(()->{
     synchronized(Dial.class){
       if(epoch!=token)return;
       down=-1;long t=SystemClock.elapsedRealtime();
       if(!live(r)||mode!=11||Board.active!=b||!b.show||!b.dialAllowed()||g!=b.generation||t-now>650)return;
       if(pointerMode)move(b,23,r,t);else b.dial(23,r,t);
     }
   },455);
 }
}
