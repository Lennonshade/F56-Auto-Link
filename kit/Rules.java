package uk.mirrorlab.autolink;



/** Pure rules shared by the phone and its per-session helper. */
public final class Rules {
 static final String MAPS="com.andrerinas.headunitrevived";
 static final int CREATE=1, OPEN=2, STATE=3, TAP=4, CLOSE=5, KEY=6, DESTROY=16777115;
 static final String TOKEN="uk.mirrorlab.autolink.ReceiverDisplay.v1";
 static final int WAIT=0, MAP=1, GONE=-1, OTHER=-2, UNVERIFIED=-3, DENIED=-4, FAILED=-5;
 static final long STALE=15000;
 static boolean size(int w,int h){return w>=640&&w<=1440&&h>=320&&h<=540&&w>h;}
 static int dpi(int h){return Math.max(140,Math.min(240,Math.round(h*160f/368)));}
 static String destination(String text){
  String s=text==null?"":text.trim();
  if(s.length()>260||s.matches("(?is).*(?:\\p{Cntrl}|://).*"))throw new IllegalArgumentException();
  return s;
 }
 static int fault(int stage,Throwable e){
  return -(100+stage*10+(e instanceof NullPointerException?1:e instanceof LinkageError?2:e instanceof IllegalStateException?3:e instanceof IllegalArgumentException?4:e instanceof InterruptedException?5:6));
 }
 static String[] command(String[] a){
  return new String[]{"/system/bin/cmd","activity","start","--user","current","--display",a[5],"-a",a[11],a[12],a[13],"-p",MAPS};
 }
 static String[] launch(int id,String dest){
  if(id<=0)throw new IllegalArgumentException();
  if(!destination(dest).isEmpty())throw new IllegalArgumentException();
  return new String[]{"/system/bin/am","start","--user","current","--display",Integer.toString(id),
   "--windowingMode","1","-p",MAPS,"-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER"};
 }
 // TaskInfo does not expose its display ID in the SDK. Check the header only.
 // If the platform changes its diagnostic layout, do not forward an unverified image.
 static int taskDisplay(String info){
  int pos=info.indexOf(" displayId="), end=info.indexOf(" baseIntent=");
  if(pos<0||pos>125||end>=0&&pos>=end)return -1;
  int from=pos+11, to=info.indexOf(" ",from);
  if(to<=from)return -1;
  try{return Integer.parseInt(info.substring(from,to));}catch(NumberFormatException e){return -1;}
 }
 static boolean canSend(int state,boolean unlocked,long age){return state==MAP&&unlocked&&age>=0&&age<STALE;}
 static int[] locate(float x,float y,int vw,int vh,int w,int h){
  if(vw<=0||vh<=0||!size(w,h)||!Float.isFinite(x)||!Float.isFinite(y))return null;
  float scale=Math.min(vw/(float)w,vh/(float)h);
  float px=(x-(vw-w*scale)/2)/scale,py=(y-(vh-h*scale)/2)/scale;
  if(px<0||py<0||px>=w||py>=h)return null;
  return new int[]{(int)px,(int)py};
 }
}
