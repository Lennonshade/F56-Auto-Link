package uk.mirrorlab.autolink;

/** Main-thread route policy. A local socket is a candidate only. A route becomes
 * sticky after the car connection has registered and answered a request. */
final class RoutePlan {
 static final long GRACE=3000, STABLE=12000, HOLD=15000, CHOICE=18000;
 int good, failures, failedPort, candidate, switches;
 long lost=-1, up=-1, lastChange=-1, seen=-1, manualUntil=-1;
 private long usbAfter,btAfter;
 boolean recovered;
 void resetCandidate(){candidate=0;seen=-1;}
 void choose(int port,long now){
   resetCandidate();manualUntil=now+CHOICE;
   if(port==Cable.USB)usbAfter=0;else btAfter=0;
 }
 boolean requested(long now){return manualUntil>=0&&now<manualUntil;}
 void reply(int port,long now,boolean automatic){
   if(up>=0&&good==port)return;
   if(good!=0&&good!=port){
     lastChange=now;
     if(automatic)switches++;
     failures=0;failedPort=0;
   }
   recovered=automatic;
   good=port;up=now;lost=-1;manualUntil=-1;resetCandidate();
   if(port==Cable.USB)usbAfter=0;else btAfter=0;
 }
 void loss(int port,long now){
   if(up>=0&&now-up>=STABLE)failures=0;
   if(failedPort!=port)failures=0;
   failedPort=port;failures=Math.min(failures+1,6);
   if(lost<0)lost=now;
   up=-1;resetCandidate();
   long pause=failures<=1?850:failures==2?3500:Math.min(18000,2000L*failures);
   if(port==Cable.USB)usbAfter=now+pause;else btAfter=now+pause;
 }
 boolean mayTryOther(long now){
   return good!=0&&lost>=0&&now-lost>=GRACE&&
     (lastChange<0||now-lastChange>=HOLD);
 }
 boolean ready(int port,long now){return now>=(port==Cable.USB?usbAfter:btAfter);}
 // Require two successful sightings at least 450 ms apart, including on a manual handoff.
 boolean twice(int port,boolean available,long now){
   if(!available){resetCandidate();return false;}
   if(candidate!=port||now-seen>4000){candidate=port;seen=now;return false;}
   return now-seen>=450;
 }
 int pick(int wanted,boolean primary,boolean backup,long now){
   int other=wanted==Cable.USB?Cable.BT:Cable.USB;
   boolean alt=mayTryOther(now)&&backup&&ready(other,now);
   // Always try to repair the previous link first when it is still available.
   if(primary&&ready(wanted,now)&&!(alt&&failedPort==wanted&&failures>=2)){
     resetCandidate();return wanted;
   }
   if(alt&&twice(other,true,now))return other;
   if(!alt)resetCandidate();
   return 0;
 }
}
