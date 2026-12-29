package uk.mirrorlab.autolink;

import android.os.SystemClock;

/** One object per binding. No image or route data retained. Times are monotonic.
 * A completed call means the MINI service replied, not that a pixel was rendered. */
final class LinkWatch {
 final int port;
 final long birth;
 volatile Object server;
 volatile Thread carThread;
 volatile boolean closed;
 private Capture.Sink view;
 private long firstWait=-1,pending=-1,started=-1,last=-1,anyReply=-1,elapsed,sourceAge;
 private int ticket,errors,misses,discarded,replies;
 private boolean wasInterrupted;
 private String issue="";
 LinkWatch(int port,long now){this.port=port;birth=now;}
 synchronized void focus(Capture.Sink s){
   view=s;ticket++;firstWait=pending=started=last=-1;
   errors=0;wasInterrupted=false;issue="";
 }
 synchronized int offer(Capture.Sink s,long now){
   if(closed||s==null||s!=view)return 0;
   if(firstWait<0)firstWait=now;
   pending=now;started=-1;wasInterrupted=false;
   return ++ticket;
 }
 synchronized boolean begin(int id,long now){
   if(closed||id==0||id!=ticket)return false;
   started=now;return true;
 }
 synchronized void done(int id,long now,long sample,boolean isPicture,String error){
   if(closed||id==0||id!=ticket)return;
   if(wasInterrupted&&Thread.currentThread()==carThread){
     Thread.interrupted();
     if(error==null)error="Write interrupted";
   }
   if(error==null){
     anyReply=now;replies++;misses=errors=0;issue="";
     if(isPicture){
       last=now;elapsed=now-started;sourceAge=sample>0?Math.max(0,now-sample):0;
     }
     firstWait=-1;
   }else if(error.isEmpty()){
     discarded++;
     if(errors==0)firstWait=-1;
   }else{
     errors++;issue=error;
   }
   pending=started=-1;wasInterrupted=false;
 }
 synchronized void close(){closed=true;focus(null);}
 synchronized boolean hasReply(){return anyReply>=0;}
 synchronized long lastPicture(){return last;}
 synchronized boolean freshSince(long when){return anyReply>=0&&anyReply>=when;}
 synchronized boolean ping(boolean result,long since,long now){
   if(result||freshSince(since)||anyReply>=0&&now-anyReply<2500){misses=0;return true;}
   misses++;return false;
 }
 synchronized int misses(){return misses;}
 synchronized boolean slow(long now){
   return firstWait>=0&&now-firstWait>=3000 || misses>0&&(anyReply<0||now-anyReply>=3000);
 }
 synchronized boolean blocked(long now){
   // Only an actual overdue write, repeated errors, or failed liveness requests count.
   // An idle source, lower update frequency or a lost focus event alone cannot fail a route.
   if(firstWait>=0&&((pending>=0&&now-pending>=6500)||(errors>=3&&now-firstWait>=3600)))return true;
   return misses>=2&&(anyReply<0||now-anyReply>=5000);
 }
 synchronized String reason(long now){
   if(firstWait>=0&&now-firstWait>=3000)return issue.isEmpty()?"Image transfer stalled":"Image error · "+issue;
   return "No MINI reply";
 }
 // A Bluetooth call can wait forever on an Etch mailbox. Try one in-place
 // interruption of that specific call before dismantling the data session.
 synchronized void retryWrite(long now){
   if(!closed&&port==Cable.BT&&started>=0&&now-started>=3200&&!wasInterrupted
      &&carThread!=null&&carThread.isAlive()&&carThread!=Thread.currentThread()){
     Thread.State state=carThread.getState();
     if(state==Thread.State.WAITING||state==Thread.State.TIMED_WAITING){
       wasInterrupted=true;carThread.interrupt();
     }
   }
 }
 synchronized boolean allowInput(long now){
   return !closed&&last>=0&&now-last<3600&&!slow(now)&&errors==0;
 }
 static String age(long now,long then){
   if(then<0)return "waiting";
   long value=Math.max(0,now-then);
   return value<1000?"<1 s":(value/1000)+" s";
 }
 synchronized String detail(long now){
   return "Image reply  ·  "+age(now,last)+(last<0?"":" ago")+"\n"+
     (pending>=0?(started<0?"Queued":"Sending")+"  ·  "+(now-pending)+" ms\n":"")+
     (last<0?"":"Last transfer  ·  "+elapsed+" ms  ·  Source age at reply  "+sourceAge+" ms\n")+
     replies+" replies  ·  "+discarded+" skipped  ·  "+errors+" errors  ·  "+misses+" missed checks"+
     (issue.isEmpty()?"":"\n"+issue);
 }
 static final class Delivery {
   final LinkWatch owner;
   final int token;
   final long sample;
   final boolean content;
   Delivery(LinkWatch w,Capture.Sink sink,long sample,boolean content){
     owner=w;token=w.offer(sink,SystemClock.elapsedRealtime());this.sample=sample;this.content=content;
   }
   boolean begin(){return owner.begin(token,SystemClock.elapsedRealtime());}
   void finish(String error){owner.done(token,SystemClock.elapsedRealtime(),sample,content,error);}
 }
}
