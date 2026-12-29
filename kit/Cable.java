package uk.mirrorlab.autolink;

import android.app.Service;
import android.content.*;
import android.os.*;
import java.net.*;
import java.util.concurrent.atomic.AtomicLong;

/** The main looper owns the binding. Probing and remote calls never run on it.
 * The receiver, its display and the phone's media/call pairing outlive a rebind. */
public final class Cable implements Runnable {
 static final String BRIDGE="uk.mirrorlab.autolink.UsbService";
 static final String MINI="de.mini.connected.mobile20.row",AA="com.google.android.projection.gearhead";
 static final String KIT="io.bimmergestalt.idriveconnectkit.", LOCAL="127.0.0.1";
 static final int USB=4004,BT=4007;
 static final AtomicLong ids=new AtomicLong();
 static volatile Cable active;
 final Service owner;
 final HandlerThread thread=new HandlerThread("MINI route check");
 final RoutePlan routes=new RoutePlan();
 final MiniLink mini=new MiniLink(this);
 Handler worker;
 volatile Service current;
 volatile int wanted,connecting,registered;
 volatile boolean closed;
 volatile String status,problem="",hardware="";
 volatile LinkWatch watch;
 volatile long bindingId;
 private ServiceConnection boundTo;
 int checks,tries,recoveries,returnPort,offerRetry;
 long nextCheck,nextScan,nextStart,waitUntil;
 boolean pending,alternate;
 String lastReason="",handoff="";
 Check ping;
 interface Listener { boolean available(int port); }
 Listener listener=Cable::available;
 Cable(Service owner,int requested){
   this.owner=owner;wanted=route(requested);status="Waiting for "+name(wanted);
 }
 static int route(int p){return p==BT?BT:USB;}
 static String name(int p){return p==BT?"Bluetooth":"USB";}
 static int other(int route){return route==USB?BT:USB;}
 static Intent link(Context c,int requested){
   return new Intent("io.bimmergestalt.carconnection.service").setClassName(c,BRIDGE)
    .putExtra("EXTRA_HOST",LOCAL).putExtra("EXTRA_PORT",route(requested))
    .putExtra("EXTRA_BRAND","mini").putExtra("EXTRA_INSTANCE_ID",1);
 }
 static boolean available(int requested){
   try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(LOCAL,route(requested)),450);return true;}
   catch(Exception ignored){return false;}
 }
 boolean live(){return !closed&&active==this;}
 boolean looking(){return connecting==0||registered!=0&&wanted!=registered;}
 static long now(){return SystemClock.elapsedRealtime();}
 public static boolean direct(){return true;}
 public static int port(int p){
   Cable c=active;
   if(c==null||c.closed||c.connecting!=p||(p!=USB&&p!=BT))throw new IllegalStateException("Connection changed");
   return p;
 }
 public static String host(String ignored){return LOCAL;}
 public static boolean blocked(Service service){return !BRIDGE.equals(service.getClass().getName());}
 public static boolean accepting(Intent i){
   Cable c=active;
   return c!=null&&c.live()&&c.watch!=null&&i!=null&&i.getLongExtra("attempt",-1)==c.bindingId
         &&c.connecting!=0&&i.getIntExtra("EXTRA_PORT",0)==c.connecting;
 }
 public static void bound(Service s){
   Cable c=active;
   if(c!=null&&c.live()&&c.connecting!=0){c.current=s;c.wake(80);}
 }
 public static void guard(Thread t){
   Cable c=active;LinkWatch w=c==null?null:c.watch;
   if(w!=null)w.carThread=t;
   t.setUncaughtExceptionHandler((thread,err)->{if(c!=null&&c.watch==w&&c.live())c.problem="MINI · "+err.getClass().getSimpleName();});
 }
 // Retain the transport even if the initial car registration blocks before getApp() is set.
 public static void opened(Object server){
   Cable c=active;LinkWatch w=c==null?null:c.watch;
   if(w!=null)synchronized(w){
     if(!w.closed&&c.live()&&c.watch==w&&w.carThread==Thread.currentThread()){w.server=server;return;}
   }
   releaseAsync(null,server,false);throw new IllegalStateException("Expired MINI session");
 }
 public static boolean owns(Object carApp){
   Cable c=active;Service s=c==null?null:c.current;
   try{return carApp!=null&&s!=null&&c.connecting!=0&&call(s,"getApp")==carApp&&!c.closed;}
   catch(Exception ignored){return false;}
 }
 static boolean accepts(Handler handler){
   Cable c=active;
   if(c==null||handler==null)return false;
   Service s=c.current;
   try{return c.live()&&c.connecting!=0&&s!=null&&call(s,"getThread")==handler.getLooper().getThread();}
   catch(Exception e){return false;}
 }
 static LinkWatch monitor(){
   Cable c=active;return c==null||c.closed?null:c.watch;
 }
 static void focus(Capture.Sink s){
   LinkWatch w=monitor();if(w!=null)w.focus(s);
 }
 static boolean safeInput(){
   LinkWatch w=monitor();return w==null||(w.port==BT?w.allowInput(now()):!w.slow(now()));
 }
 void start(){
   if(active!=null)active.stop();
   Panel.active=Panel.read();
   active=this;thread.start();worker=new Handler(thread.getLooper());mini.listen();wake(0);
 }
 void wake(long ms){
   if(!live()||worker==null)return;
   Board.main.removeCallbacks(this);Board.main.postDelayed(this,ms);
 }
 int retryTarget(){
   if(!live())return 0;
   if(looking())return wanted;
   return registered!=0&&offerRetry!=registered?offerRetry:0;
 }
 void select(int port){
   if(!live())return;
   int choice=route(port);long n=now();offerRetry=0;
   if(choice!=wanted||registered==choice)returnPort=0;
   if(registered==choice&&connecting==choice){
     wanted=choice;routes.manualUntil=-1;handoff="";routes.resetCandidate();wake(0);return;
   }
   if(connecting!=0&&registered==0&&connecting!=choice)drop();
   wanted=choice;routes.choose(choice,n);handoff="";nextScan=0;
   status="Looking for MINI "+name(choice);
   mini.request(n,true);wake(0);
 }
 // Explicit parked recovery only. Releases just this app's data channel.
 void retry(){
   if(!live())return;
   long n=now();
   returnPort=offerRetry=0;
   if(connecting!=0){routes.loss(connecting,n);drop();}
   routes.choose(wanted,n);status="Reconnecting to MINI";lastReason="Manual reconnect";
   mini.request(n,true);nextScan=0;wake(0);
 }
 private final class Binding implements ServiceConnection {
   public void onServiceConnected(ComponentName n,IBinder i){}
   private void lost(){if(live()&&boundTo==this)fail("MINI service disconnected");}
   public void onServiceDisconnected(ComponentName n){lost();}
   public void onBindingDied(ComponentName n){lost();}
   public void onNullBinding(ComponentName n){lost();}
 }
 private void drop(){
   LinkWatch w=watch;if(w!=null)w.close();watch=null;bindingId=0;
   if(ping!=null){ping.interrupt();ping=null;}
   Service old=current;current=null;hardware="";
   ServiceConnection token=boundTo;boundTo=null;
   int previous=connecting;connecting=registered=0;
   alternate=false;nextScan=nextCheck=nextStart=0;
   if(previous!=0){
     waitUntil=now()+800;
     Capture.leave();
     if(token!=null)try{owner.unbindService(token);}catch(RuntimeException ignored){}
   }
   if(old!=null||w!=null&&w.server!=null)releaseAsync(old,w==null?null:w.server,true);
 }
 void fail(String reason){
   if(!live()||connecting==0)return;
   lastReason=name(connecting)+" · "+reason;recoveries++;
   routes.loss(connecting,now());status=lastReason+" · retrying";
   drop();rollback(now());mini.request(now(),false);wake(900);
 }
 // The target port can be open while the MINI rejects registration. Remember
 // the last working route until a reply, including during the unbind interval.
 void rollback(long n){
   if(returnPort==0)return;
   lastReason=name(wanted)+" could not connect · retrying "+name(returnPort);
   offerRetry=wanted;wanted=returnPort;returnPort=0;routes.choose(wanted,n);nextScan=0;status=lastReason;
 }
 void stop(){
   if(closed)return;
   closed=true;
   Board.main.removeCallbacks(this);mini.close();
   if(worker!=null)worker.removeCallbacksAndMessages(null);
   drop();
   if(active==this)active=null;
   thread.quitSafely();
 }
 static Object call(Object ob,String name)throws Exception{return ob.getClass().getMethod(name).invoke(ob);}
 static Object connection(Object app)throws Exception{
   return app.getClass().getMethod("access$getCarConnection$p",app.getClass()).invoke(null,app);
 }
 static void releaseAsync(Service s,Object server,boolean interrupt){
   Thread cleanup=new Thread(()->{
    if(s!=null)try{
      Thread t=(Thread)call(s,"getThread");
      if(t!=null&&t!=Looper.getMainLooper().getThread()){
        try{call(t,"quitSafely");}finally{if(interrupt)t.interrupt();}
      }
    }catch(Exception ignored){}
    try{
      Object remote=server;
      if(remote==null&&s!=null){Object a=call(s,"getApp");if(a!=null)remote=connection(a);}
      if(remote!=null){
       Class<?> k=Class.forName(KIT+"IDriveConnection");
       k.getMethod("disconnectEtchConnection",Class.forName("de.bmw.idrive.BMWRemotingServer")).invoke(k.getField("INSTANCE").get(null),remote);
      }
    }catch(Exception|LinkageError ignored){}
   },"MINI release");
   cleanup.setDaemon(true);cleanup.start();
 }
 void connect(int target){
   if(!live()||connecting!=0||now()<waitUntil)return;
   alternate=target!=wanted;connecting=target;tries++;problem="";
   watch=new LinkWatch(target,now());bindingId=ids.incrementAndGet();
   status=(alternate?"Trying backup · ":"Connecting via ")+name(target);
   boundTo=new Binding();
   try{if(owner.bindService(link(owner,target).putExtra("attempt",bindingId),boundTo,Context.BIND_AUTO_CREATE))return;}
   catch(RuntimeException ignored){}
   fail("Data service unavailable");
 }
 void swap(int target,int from){
   if(!live()||wanted!=target||connecting!=from)return;
   returnPort=from;status="Switching to "+name(target);
   routes.loss(from,now());drop();wake(850);
 }
 static String waiting(int requested,int live){
   return "Waiting for MINI "+name(requested)+(live==0?"":" · still on "+name(live));
 }
 // A disabled or absent listener cannot dislodge a healthy route.
 void scan(long n){
   if(pending||n<nextScan||n<waitUntil||worker==null||!looking())return;
   int requested=wanted,from=connecting;
   boolean both=from==0&&returnPort==0&&routes.mayTryOther(n);
   long id=bindingId;pending=true;
   if(!worker.post(()->{
     boolean present=listener.available(requested);
     boolean spare=both&&listener.available(other(requested));
     Board.main.post(()->{
       pending=false;
       if(!live()||id!=bindingId||requested!=wanted||from!=connecting||!looking())return;
       long at=now();
       if(from!=0){
         if(!routes.requested(at))return;
         if(routes.twice(requested,present,at)){swap(requested,from);return;}
       }else{
         if(returnPort!=0&&!present&&at>=waitUntil+1200){
           rollback(at);wake(0);return;
         }
         int chosen=routes.pick(requested,present,spare,at);
         if(chosen!=0){connect(chosen);wake(300);return;}
       }
       status=waiting(requested,registered);
       mini.request(at,false);
       nextScan=at+((present||spare)?550:routes.lost>=0&&at-routes.lost<12000?900:1800);
       wake(Math.min(500,nextScan-at));
     });
   }))pending=false;
 }
 // A timed-out version request must never block the owner, recovery or switching.
 static final class Check extends Thread {
   final Object app; final LinkWatch link; final long start;
   volatile boolean done,ok;
   Check(LinkWatch w,Object app,long now){
     super("MINI reply");setDaemon(true);link=w;this.app=app;start=now;
   }
   public void run(){
     try{
       if(!link.closed)ok=Class.forName("de.bmw.idrive.BMWRemotingServer").getMethod("ver_getVersion").invoke(connection(app))!=null;
     }catch(Exception|LinkageError ignored){}finally{done=true;}
   }
 }
 void registered(LinkWatch w,Object app,long n){
   if(w!=watch||w.closed||registered!=0)return;
   hardware=HeadUnit.forApp(app);registered=w.port;returnPort=0;
   routes.reply(w.port,n,alternate);
   if(alternate){offerRetry=0;handoff="Auto · "+name(w.port);wanted=w.port;}
   else handoff="";
   alternate=false;
 }
 void supervise(LinkWatch w,Object app,long n){
   if(w!=watch||w.closed||!live())return;
   if(w.hasReply()&&registered==0)registered(w,app,n);
   if(ping!=null){
     Check p=ping;
     if(p.done||n-p.start>=3500){
       if(!p.done)p.interrupt();
       ping=null;
       boolean answered=p.done&&p.ok;
       if(answered)registered(w,app,n);
       boolean healthy=w.ping(answered,p.start,n);
       nextCheck=healthy?n+5500:n+500;
     }
   }
   w.retryWrite(n);
   if(w.blocked(n)){fail(w.reason(n));return;}
   if(ping==null&&n>=nextCheck){
     ping=new Check(w,app,n);ping.start();checks++;
   }
   if(registered==0)status="Checking MINI "+name(w.port);
   else if(wanted!=registered)status=waiting(wanted,registered);
   else status=Capture.sink==null?"Select F56 Auto Link in your MINI":"MINI connected via "+name(w.port);
 }
 public void run(){
   if(!live())return;
   long n=now();
   try{
     if(connecting==0){scan(n);return;}
     LinkWatch w=watch;Service s=current;
     if(w==null)return;
     if(s==null){if(n-w.birth>=7000)fail("Service did not bind");return;}
     Thread t=(Thread)call(s,"getThread");Object app=call(s,"getApp");
     if(t!=null&&!t.isAlive()){fail(problem.isEmpty()?"Car thread stopped":problem);return;}
     if(app==null){
       if(n-w.birth>=(routes.good==0?24000:12500)){fail("Registration timed out");return;}
       status="Waiting for MINI authorisation · "+name(connecting);
       if(t==null&&n>=nextStart){nextStart=n+2000;call(s,"startThread");}
       return;
     }
     supervise(w,app,n);
     if(w!=watch||!live())return;
     if(registered!=0&&wanted!=registered){
       if(routes.requested(n))scan(n);
       else{offerRetry=wanted;wanted=registered;routes.resetCandidate();handoff="Kept "+name(registered);
         lastReason=name(other(registered))+" unavailable · kept "+name(registered);}
     }
   }catch(Exception|LinkageError e){fail("Data service error");}
   finally{if(live())wake(500);}
 }
 String diagnostics(){
   LinkWatch w=watch;
   return (w==null?"Waiting for "+name(wanted):name(w.port)+" · "+(registered==0?"checking":Capture.sink==null?"menu ready":"view open")+"\n"+w.detail(now()))+
     "\n"+recoveries+" reconnects  ·  "+routes.switches+" automatic switches"+
     (lastReason.isEmpty()?"":"\nLast event  ·  "+lastReason)+
     (mini.requests==0?"":"\nMINI app  ·  "+mini.state+" ("+mini.requests+")");
 }
}
