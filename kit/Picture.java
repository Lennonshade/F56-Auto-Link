package uk.mirrorlab.autolink;

import android.graphics.Bitmap;
import android.graphics.Canvas;

/**
 * One encoder policy per session. The display thread calls plan and copies the
 * candidate before it queues the send. The car thread records a successful
 * submission only after the synchronous image model update returns. No frame
 * used for comparison is ever displayed, persisted or used to authorise input.
 */
final class Picture {
 static final int REFINE=750, REFRESH=1800;
 private Bitmap previous;
 private Capture.Sink sink;
 private int generation,port,fast=22;
 private boolean valid;
 private long changedAt;
 private int sends,skipped,bytes,lastQ;
 private long wait;
 private int minMs;
 static int route(){
   Cable c=Cable.active;
   return c!=null&&!c.closed?c.connecting:0;
 }
 static int choose(int q,int bytes,long ms){
   // Drop quickly when the link is slow and recover in small steps.
   if(ms>=330||bytes>=55000)return 11;
   if(ms>=190||bytes>=38500)return Math.min(q,Math.max(12,q-4));
   if(ms>=110||bytes>=28000)return Math.min(q,Math.max(14,q-2));
   if(ms<83&&bytes<=24200)return Math.min(26,q+2);
   return q;
 }
 synchronized int plan(Capture.Sink target,int g,int route,Bitmap b,int requested,long now,
                       boolean input,boolean force,int minimum){
   if(target!=sink||generation!=g||port!=route){
     clear();sink=target;generation=g;port=route;
   }
   minMs=minimum;
   if(route!=Cable.BT)return requested;
   boolean same=valid&&previous!=null&&previous.sameAs(b);
   if(!same)changedAt=now;
   boolean settled=same&&!input&&now-changedAt>=REFINE;
   if(same&&!force&&!(settled&&lastQ<30)){
     skipped++;return 0;
   }
   if(!same){
     if(previous==null||previous.getWidth()!=b.getWidth()||previous.getHeight()!=b.getHeight()){
       if(previous!=null)previous.recycle();
       previous=b.copy(Bitmap.Config.ARGB_8888,true);
     }else{
       Canvas canvas=new Canvas(previous);
       if(b.hasAlpha())canvas.drawColor(0,android.graphics.PorterDuff.Mode.CLEAR);
       canvas.drawBitmap(b,null,new android.graphics.Rect(0,0,b.getWidth(),b.getHeight()),null);
     }
   }
   // Stay invalid until this candidate has actually been sent. A dropped,
   // refused or overwritten candidate is retried instead of being deduplicated.
   valid=false;
   return settled?30:input?Math.min(fast,15):fast;
 }
 synchronized void sent(Capture.Sink target,int g,int q,int n,long ms){
   if(sink!=target||generation!=g)return;
   sends++;bytes=n;lastQ=q;wait=Math.max(0,ms);
   if(port==Cable.BT){valid=true;if(q<30)fast=choose(q,n,wait);}
 }
 synchronized boolean refine(long now){
   return port==Cable.BT&&valid&&lastQ<30&&now-changedAt>=REFINE;
 }
 synchronized String status(){
   if(sends==0)return "Waiting for a display update";
   return Cable.name(port)+"  ·  "+(bytes+500)/1000+" kB  ·  "+wait+" ms\n"+
      sends+" images sent  ·  "+skipped+" repeats skipped"+
      (minMs>0?"\nMINI minimum interval  ·  "+minMs+" ms":"");
 }
 synchronized void clear(){
   if(previous!=null)previous.recycle();
   previous=null;sink=null;port=0;valid=false;
   bytes=lastQ=sends=skipped=minMs=0;fast=22;changedAt=wait=0;
 }
}
