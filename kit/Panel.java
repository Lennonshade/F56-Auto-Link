package uk.mirrorlab.autolink;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public class Panel extends Activity {
 public static class App extends Application {
  protected void attachBaseContext(Context base){super.attachBaseContext(base);rikka.shizuku.ShizukuProvider.disableAutomaticSuiInitialization();}
  public void onCreate(){super.onCreate();prefs=getSharedPreferences("geometry",0);}
 }
 static SharedPreferences prefs;
 static volatile int[] active;
 static int[] read(){return new int[]{prefs.getInt("w",1400),prefs.getInt("h",540),prefs.getInt("x",0),prefs.getInt("y",0)};}
 public static int width(int n){
  if(active==null)active=read();
  prefs.edit().putInt("baseW",n).apply();
  return active[0]==0?n:active[0];
 }
 public static int height(int n){
  if(active==null)active=read();
  prefs.edit().putInt("baseH",n).apply();
  return active[1]==0?n:active[1];
 }
 public static int x(int n){if(active==null)active=read();return n+active[2];}
 public static int y(int n){if(active==null)active=read();return n+active[3];}
 static final int BG=0xff071521, CARD=0xff102434, BUTTON=0xff1c3448, TINT=0xff5fead1, WHITE=0xfff2f7fa, LIGHT=0xffacc0cf, DIM=0xff8aabbe, WARM=0xffffba89;
 static final int MATCH=-1,WRAP=-2;
 final EditText[] fields=new EditText[4];
 TextView info,details,helper,transport,privacy,diagnostics,miniRow;
 Cable openedFor;
 int retryAfterMini;
 Button controller,again,stop,start,usb,bluetooth;
 Button[] profiles;
 ImageView preview;
 Skin.Ring ring;
 LinearLayout page,tools,runningButtons;
 ScrollView scroll;
 boolean foreground,wasRunning;
 String launchQuery;
 int selected=Cable.USB,rendered;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void set(int... v){for(int i=0;i<4;i++)fields[i].setText(""+v[i]);}
 void msg(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 void save(){
  try{
   int[] a=new int[4];for(int i=0;i<4;i++)a[i]=Integer.parseInt(fields[i].getText().toString().trim());
   if(!((a[0]==0&&a[1]==0)||(a[0]>=640&&a[0]<=1440&&a[1]>=320&&a[1]<=540))||a[2]<-200||a[2]>200||a[3]<-100||a[3]>100)throw new NumberFormatException();
   if(prefs.edit().putInt("w",a[0]).putInt("h",a[1]).putInt("x",a[2]).putInt("y",a[3]).commit())
    {if(Cable.active==null)active=null;msg("Saved for the next session.");}
   else msg("Could not save.");
  } catch(NumberFormatException e){msg("Use the ranges shown or use the automatic preset.");}
 }
 void afterMini(){
  Cable c=openedFor;int target=retryAfterMini;openedFor=null;retryAfterMini=0;
  if(target!=0&&c!=null&&c.live()&&c.retryTarget()==target)c.select(target);
 }
 protected void onResume(){super.onResume();afterMini();foreground=true;Board.previewWanted=true;info.removeCallbacks(tick);info.post(tick);}
 protected void onPause(){foreground=false;Board.previewWanted=false;info.removeCallbacks(tick);super.onPause();}
 private final rikka.shizuku.Shizuku.OnRequestPermissionResultListener result=(code,granted)->{
  if(code==56)runOnUiThread(()->msg(granted==0?"Authorised. Tap Start display.":"Shizuku access not granted. Phone sharing is still available."));
 };
 @Override protected void onDestroy(){
  rikka.shizuku.Shizuku.removeRequestPermissionResultListener(result);
  super.onDestroy();
 }
 void startReceiver(){
  if(Capture.live!=null||Board.active!=null)return;
  launchQuery="";
  if(getPackageManager().getLaunchIntentForPackage(Rules.MAPS)==null){msg("Install Open Headunit and open it once first.");return;}
  try{
   if(!rikka.shizuku.Shizuku.pingBinder()){help();return;}
   if(rikka.shizuku.Shizuku.getUid()!=2000||rikka.shizuku.Shizuku.getVersion()<13){msg("Use Shizuku 13 or newer in ADB mode. Root sessions are unsupported.");return;}
   if(rikka.shizuku.Shizuku.checkSelfPermission()!=0){
    new AlertDialog.Builder(this).setTitle("Authorise the display helper?")
     .setMessage("Shizuku grants broad Android debugging privileges. Only continue if you trust this build. F56 uses a temporary helper to open Open Headunit on a separate screen, check the visible app and relay your preview taps and MINI dial input. The car display and dial stay active when the Pixel locks. Revoke access in Shizuku when finished.")
     .setNegativeButton("Cancel",null).setPositiveButton("Ask Shizuku",(d,v)->{
      try{rikka.shizuku.Shizuku.requestPermission(56);}catch(RuntimeException e){msg("Open Shizuku and check its authorised apps.");}
     }).show();return;
   }
   if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){
    requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},56);return;
   }
   confirm();
  }catch(RuntimeException e){msg("Open Shizuku and check access before retrying.");}
 }
 void confirm(){
  if(launchQuery==null||!foreground||Board.active!=null||Capture.live!=null)return;
  try{
   startForegroundService(new Intent(this,Board.class).putExtra("destination","").putExtra("port",selected));
   launchQuery=null;
  }catch(RuntimeException e){msg("Could not start. Check Shizuku and try again.");}
 }
 void help(){
  new AlertDialog.Builder(this).setTitle("Set up a separate display")
   .setMessage("1   Launch Open Headunit on the Pixel. Complete its setup and location prompts. End any previous Self Mode session.\n\n2   Use the official Shizuku app. Pair and start it through Wireless debugging on a trusted network. Check it says Running. Restart it after a reboot if needed.\n\n3   Return here and tap Start display. Approve only if you accept the broad ADB access. Tap Start display again after authorising.\n\n4   Tap Start Self Mode inside the preview. Use the preview only while parked. The MINI can still show its own call screen.")
   .setNegativeButton("Close",null).setNeutralButton("Guide",(d,w)->{
     try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://shizuku.rikka.app/guide/setup/")));}catch(Exception e){msg("See shizuku.rikka.app/guide/setup/");}
   }).setPositiveButton("Open Shizuku",(d,w)->{
    try{Intent i=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");if(i==null)throw new IllegalStateException();startActivity(i);}catch(Exception e){msg("Install the official Shizuku app first.");}
   }).show();
 }
 void requestShare(){
  if(Capture.live!=null||Board.active!=null){msg("Stop the current session before sharing again.");return;}
  if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0){
   requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},31);return;
  }
  consent();
 }
 public void onRequestPermissionsResult(int code,String[] names,int[] results){
  super.onRequestPermissionsResult(code,names,results);if(code==31)consent();
  if(code==56){
   if(results.length>0&&results[0]==0&&foreground)confirm();
   else msg(results.length>0&&results[0]==0?"Tap Start display again.":"Enable notifications for the running display and Stop button.");
  }
 }
 void consent(){startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(),42);}
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code==42&&result==RESULT_OK&&data!=null){
   try{startForegroundService(new Intent(this,Capture.class).putExtra("consent",data).putExtra("port",selected));}
   catch(RuntimeException e){msg("Could not start sharing. Keep the app open and retry.");}
  }
 }
 android.graphics.drawable.GradientDrawable shape(int color,int corner){
  android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
  d.setColor(color);d.setCornerRadius(dp(corner));return d;
 }
 android.graphics.drawable.Drawable surface(int color,int corner){
  return new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x306eeed4),shape(color,corner),shape(-1,corner));
 }
 LinearLayout group(boolean vertical){
  LinearLayout v=new LinearLayout(this);v.setOrientation(vertical?1:0);v.setGravity(vertical?Gravity.START:Gravity.CENTER_VERTICAL);return v;
 }
 LinearLayout.LayoutParams size(int w,int h){return new LinearLayout.LayoutParams(w>0?dp(w):w,h>0?dp(h):h);}
 LinearLayout.LayoutParams grow(){return new LinearLayout.LayoutParams(0,WRAP,1);}
 void add(LinearLayout parent,View child,int top){
  LinearLayout.LayoutParams p=size(MATCH,WRAP);p.topMargin=dp(top);parent.addView(child,p);
 }
 void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
 void space(LinearLayout g,int w){g.addView(new Space(this),size(w,1));}
 TextView label(String s,int sp,int colour,boolean bold){
  TextView v=new TextView(this);v.setText(s);v.setTextColor(colour);v.setTextSize(sp);
  v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));v.setIncludeFontPadding(false);v.setLineSpacing(dp(2),1f);return v;
 }
 TextView caption(LinearLayout g,String s,int top){
  TextView v=label(s,14,LIGHT,false);add(g,v,top);return v;
 }
 Skin.Glyph icon(int type,int colour,int size){return new Skin.Glyph(type,colour,dp(size));}
 Button action(String title,int glyph,int fill,int text,Runnable run){
  Button b=new Button(this);b.setAllCaps(false);b.setText(title);b.setTextColor(text);
  b.setTextSize(16);b.setTypeface(Typeface.create("sans-serif-medium",0));
  b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(52));b.setGravity(Gravity.CENTER);
  b.setBackground(surface(fill,16));b.setElevation(0);b.setStateListAnimator(null);pad(b,12,10);
  if(glyph!=0){b.setCompoundDrawablePadding(dp(6));b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(glyph,text,21),null,null,null);}
  b.setOnClickListener(v->run.run());return b;
 }
 Button cmd(LinearLayout group,String s,Runnable r){
  Button b=action(s,0,BUTTON,WHITE,r);add(group,b,9);return b;
 }
 TextView row(LinearLayout group,int glyph,String title,boolean external,Runnable run){
  LinearLayout bar=group(false);bar.setBackground(surface(CARD,16));bar.setMinimumHeight(dp(54));pad(bar,15,8);
  ImageView im=new ImageView(this);im.setImageDrawable(icon(glyph,TINT,21));bar.addView(im,size(23,23));space(bar,13);
  TextView t=label(title,16,WHITE,true);bar.addView(t,grow());
  ImageView link=new ImageView(this);link.setImageDrawable(icon(external?Skin.EXTERNAL:Skin.CHEVRON,DIM,18));bar.addView(link,size(20,20));
  bar.setOnClickListener(v->run.run());add(group,bar,2);return t;
 }
 void separator(LinearLayout g){
  View v=new View(this);v.setBackgroundColor(0xff213748);LinearLayout.LayoutParams p=size(MATCH,1);p.leftMargin=dp(51);p.rightMargin=dp(16);g.addView(v,p);
 }
 void setRoute(int port){
  selected=Cable.route(port);
  Cable c=Cable.active;if(c!=null)c.select(selected);
  renderChoice(selected);
 }
 void renderChoice(int port){
  if(rendered==port)return;
  rendered=port;ring.update(port);
  for(Button b:new Button[]{usb,bluetooth}){
    boolean picked=b==usb?port==Cable.USB:port==Cable.BT;
    int fg=picked?WHITE:LIGHT;
    b.setSelected(picked);b.setBackground(surface(picked?0xff254557:CARD,13));b.setTextColor(fg);
    b.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(b==usb?Skin.USB:Skin.BT,picked?TINT:DIM,21),null,null,null);
  }
 }
 void mini(){
   try{
     Intent i=getPackageManager().getLaunchIntentForPackage(Cable.MINI);
     if(i==null){msg("Open the official MINI app.");return;}
     openedFor=Cable.active;retryAfterMini=openedFor==null?0:openedFor.retryTarget();
     startActivity(i);
   }catch(RuntimeException e){openedFor=null;retryAfterMini=0;msg("Open MINI manually.");}
 }
 void androidAuto(){
  try{startActivity(new Intent(Intent.ACTION_APPLICATION_PREFERENCES).setPackage(Cable.AA));}
  catch(RuntimeException e){try{startActivity(new Intent("android.settings.ANDROID_AUTO_SETTINGS"));}catch(RuntimeException ex){msg("Search Settings for Android Auto.");}}
 }
 void end(){
   stopService(new Intent(this,Board.class));stopService(new Intent(this,Capture.class));
   selected=Cable.USB;
 }
 protected void onCreate(Bundle saved){
  super.onCreate(saved);
  rikka.shizuku.Shizuku.addRequestPermissionResultListener(result);
  if(saved!=null&&!saved.getBoolean("session",false))selected=Cable.route(saved.getInt("route",Cable.USB));
  if(Cable.active!=null)selected=Cable.active.wanted;
  scroll=new ScrollView(this);scroll.setBackgroundColor(BG);scroll.setVerticalScrollBarEnabled(false);
  page=group(true);page.setPadding(dp(20),dp(12),dp(20),dp(30));scroll.addView(page);setContentView(scroll);
  scroll.setOnApplyWindowInsetsListener((view,in)->{
    android.graphics.Insets i=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
    int gutter=Math.max(0,(getResources().getDisplayMetrics().widthPixels-i.left-i.right-dp(600))/2);
    view.setPadding(i.left+gutter,i.top,i.right+gutter,i.bottom);return in;
  });
  LinearLayout header=group(false);add(page,header,0);
  TextView tag=label("F56",14,TINT,true);tag.setLetterSpacing(.06f);pad(tag,10,6);tag.setBackground(shape(0xff103634,10));
  header.addView(tag);space(header,10);TextView name=label("Auto Link",25,WHITE,true);header.addView(name,grow());
  ImageButton settings=new ImageButton(this);settings.setBackground(surface(CARD,24));settings.setContentDescription("Settings");
  settings.setImageDrawable(icon(Skin.GEAR,WHITE,23));settings.setOnClickListener(v->settings());header.addView(settings,size(48,48));

  LinearLayout hero=group(true);
  android.graphics.drawable.GradientDrawable sky=new android.graphics.drawable.GradientDrawable(
    android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,new int[]{0xff113244,0xff102434,0xff102230});
  sky.setCornerRadius(dp(24));sky.setStroke(dp(1),0xff223f50);hero.setBackground(sky);hero.setClipToOutline(true);add(page,hero,17);
  ring=new Skin.Ring(this);LinearLayout.LayoutParams ringParams=size(MATCH,104);ringParams.topMargin=dp(19);hero.addView(ring,ringParams);
  preview=new ImageView(this);preview.setContentDescription("Open Headunit preview. Tap only while parked.");
  preview.setScaleType(ImageView.ScaleType.FIT_CENTER);preview.setBackgroundColor(Color.BLACK);
  int displayWidth=Math.min(dp(600),getResources().getDisplayMetrics().widthPixels)-dp(40);
  hero.addView(preview,new LinearLayout.LayoutParams(-1,Math.max(dp(126),Math.round(displayWidth*.39f))));
  preview.setVisibility(View.GONE);
  preview.setOnTouchListener((view,e)->{
   if(e.getAction()==MotionEvent.ACTION_DOWN){view.setTag(new PointF(e.getX(),e.getY()));return true;}
   if(e.getAction()==MotionEvent.ACTION_UP&&view.getTag() instanceof PointF){
    PointF pt=(PointF)view.getTag();Board board=Board.active;
    if(board!=null&&Board.preview!=null&&Math.hypot(pt.x-e.getX(),pt.y-e.getY())<dp(8)&&e.getEventTime()-e.getDownTime()<650){
     int[] p=Rules.locate(e.getX(),e.getY(),view.getWidth(),view.getHeight(),board.w,board.h);
     if(p!=null)board.tap(p[0],p[1]);
    }
    view.setTag(null);
   }
   return true;
  });
  info=label("",23,WHITE,true);pad(info,12,0);info.setGravity(Gravity.CENTER);add(hero,info,10);
  details=label("",14,LIGHT,false);details.setGravity(Gravity.CENTER);details.setPadding(dp(12),0,dp(12),dp(19));add(hero,details,5);
  runningButtons=group(false);add(page,runningButtons,10);
  controller=action("Full screen",Skin.FULL,BUTTON,WHITE,()->startActivity(new Intent(this,Controller.class)));
  again=action("Restore",Skin.RESTORE,BUTTON,WHITE,()->{Board b=Board.active;if(b!=null)b.reopen("");});
  runningButtons.addView(controller,grow());space(runningButtons,10);runningButtons.addView(again,grow());
  runningButtons.setVisibility(View.GONE);
  LinearLayout routes=group(false);routes.setBackground(shape(CARD,17));pad(routes,4,4);add(page,routes,15);
  usb=action("USB",Skin.USB,CARD,LIGHT,()->setRoute(Cable.USB));
  bluetooth=action("Bluetooth",Skin.BT,CARD,LIGHT,()->setRoute(Cable.BT));
  for(Button b:new Button[]{usb,bluetooth}){b.setMinHeight(dp(48));pad(b,12,8);routes.addView(b,grow());}
  renderChoice(selected);
  transport=caption(page,"",9);transport.setGravity(Gravity.CENTER);
  start=action("Start display",Skin.PLAY,TINT,BG,this::startReceiver);
  stop=action("End session",Skin.STOP,0xff432833,0xffffbbb6,this::end);
  add(page,start,14);add(page,stop,14);stop.setVisibility(View.GONE);
  privacy=caption(page,"",13);privacy.setCompoundDrawablePadding(dp(9));privacy.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(Skin.LOCK,DIM,18),null,null,null);pad(privacy,3,0);
  tools=group(true);tools.setBackground(shape(CARD,18));add(page,tools,20);
  miniRow=row(tools,Skin.CAR,"Open MINI",true,this::mini);separator(tools);
  row(tools,Skin.ARROW,"Android Auto settings",true,this::androidAuto);separator(tools);
  helper=row(tools,Skin.KEY,"Shizuku",false,this::help);
  page.setFocusableInTouchMode(true);page.requestFocus();
 }
 protected void onSaveInstanceState(Bundle out){
  super.onSaveInstanceState(out);out.putInt("route",selected);out.putBoolean("session",Board.active!=null||Capture.live!=null);
 }
 static String fit(){
  int[] a=read();return a[0]==0?"Automatic fit":a[0]+" × "+a[1];
 }
 static void put(TextView v,String text){if(!text.contentEquals(v.getText()))v.setText(text);}
 final Runnable tick=new Runnable(){public void run(){
  if(!foreground)return;
  Board b=Board.active;boolean mapped=b!=null,casting=Capture.live!=null,live=mapped||casting;
  Cable c=Cable.active;
  int retry=c==null?0:c.retryTarget();
  put(miniRow,retry==0?"Open MINI":"Open MINI & retry "+Cable.name(retry));
  if(c!=null)selected=c.wanted;
  else if(!live&&wasRunning)selected=Cable.USB;
  wasRunning=live;renderChoice(selected);
  boolean online=false;
  try{online=rikka.shizuku.Shizuku.pingBinder()&&rikka.shizuku.Shizuku.getUid()==2000&&rikka.shizuku.Shizuku.checkSelfPermission()==0;}
  catch(RuntimeException ignored){}
  put(helper,online?"Shizuku connected":"Set up Shizuku");helper.setTextColor(online?WHITE:WARM);
  if(live)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  runningButtons.setVisibility(mapped?View.VISIBLE:View.GONE);
  start.setVisibility(live?View.GONE:View.VISIBLE);stop.setVisibility(live?View.VISIBLE:View.GONE);
  if(diagnostics!=null)put(diagnostics,diagnosticText());
  preview.setVisibility(mapped?View.VISIBLE:View.GONE);ring.setVisibility(mapped?View.GONE:View.VISIBLE);
  Bitmap image=Board.preview;preview.setImageBitmap(mapped?image:null);
  long n=Cable.now();
  LinkWatch link=c==null?null:c.watch;
  long reply=link==null?-1:link.lastPicture();
  boolean bound=c!=null&&c.registered!=0&&Capture.sink!=null;
  boolean sourceOld=mapped&&b.show&&b.seenAt>0&&n-b.seenAt>=3600;
  boolean delayed=bound&&link!=null&&(sourceOld||link.slow(n)||mapped&&b.show&&reply>=0&&n-reply>=3600);
  info.setTextColor(delayed?WARM:WHITE);
  transport.setTextColor(delayed?WARM:LIGHT);
  if(mapped){
   String title=!b.show?"Connecting…":!bound?"Phone preview":delayed?"Check MINI display":reply<0?"Sending to MINI":"MINI connected";
   put(info,title);
   String phone="Phone "+LinkWatch.age(n,b.seenAt);
   put(details,!b.show?Board.status:bound?phone+"   ·   MINI reply "+LinkWatch.age(n,reply):b.w+" × "+b.h+"   ·   "+phone);
   again.setEnabled(b.displayId>0);controller.setEnabled(b.show);
  }else if(casting){put(info,"Phone sharing");put(details,Capture.status);}
  else{
    put(info,online?"Ready to start":"Shizuku required");
    put(details,Board.lastError.isEmpty()?"MINI Electric   ·   "+fit():Board.lastError);
  }
  if(c!=null){
    String line=c.status;
    if(delayed)line=sourceOld?"No new phone image. Check while parked.":"Display may be stale. Ignore it until updated.";
    else if(c.registered!=0&&c.registered==c.wanted&&c.current!=null){
      if(Capture.sink==null)line="Select F56 Auto Link in your MINI";
      else{
        String via=c.handoff.isEmpty()?Cable.name(c.registered):c.handoff;
        line=via+(mapped?"   ·   "+b.w+" × "+b.h:"")+(c.registered==Cable.BT?"   ·   Adaptive":"");
      }
    }else if(c.registered!=0&&c.registered!=c.wanted)line=Cable.waiting(c.wanted,c.registered);
    else if(c.connecting==0&&c.mini.requests>0)line="Waiting for MINI "+Cable.name(c.wanted)+" · Open MINI if needed";
    put(transport,line);
  }else put(transport,selected==Cable.USB?"Use USB for the display and Bluetooth for audio.":"Pair normally for calls and audio, then open MINI.");
  put(privacy,casting?"Phone sharing may show calls and messages. End sharing before leaving the car.":
    "The display and dial stay active while locked. Anyone in the car can access calls and messages. End the session before leaving.");
  info.postDelayed(this,mapped?200:650);
 }};
 // Secondary tools stay out of the session view.
 LinearLayout sheet(String title){
   LinearLayout l=group(true);l.setBackgroundColor(BG);pad(l,18,18);
   TextView h=label(title,23,WHITE,true);h.setPadding(0,0,0,dp(14));add(l,h,0);return l;
 }
 AlertDialog showSheet(LinearLayout content){
   ScrollView body=new ScrollView(this);body.addView(content);
   AlertDialog d=new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
     .setView(body).setPositiveButton("Done",null).create();
   d.show();d.getWindow().setBackgroundDrawable(shape(BG,22));
   d.getWindow().setLayout(Math.min(dp(490),getResources().getDisplayMetrics().widthPixels-dp(28)),WRAP);
   return d;
 }
 void settings(){
  LinearLayout l=sheet("Settings");
  row(l,Skin.DIAL,"Rotary controller",false,this::rotary);
  row(l,Skin.DISPLAY,"Dashboard fit",false,this::geometry);
  row(l,Skin.KEY,"Connection guide",false,this::guide);
  row(l,Skin.GEAR,"Tools and diagnostics",false,this::advanced);
  caption(l,"F56 Auto Link   ·   Version 16\nBased on Bimmer Gestalt Screen Mirroring. MIT licence in the source kit.",17);
  showSheet(l);
 }
 void guide(){
  LinearLayout l=sheet("Connection guide");
  caption(l,"While parked, open MINI and start the Android Auto head unit server if it is off. Choose USB or Bluetooth, tap Start display, then Start Self Mode in the preview. Select F56 Auto Link in the car.",0);
  caption(l,"USB is the default for every new session. Use a data cable and select File transfer if prompted.",12);
  caption(l,"Leave Bluetooth on for calls and music. After a confirmed display link failure, Auto Link retries and can use the other connection if MINI offers it. It stays on the recovered route until you choose another one or it fails.",12);
  caption(l,"Tap a route to request it. A missing route leaves the working one in place. If needed, tap Open MINI & retry while parked, then return here. Use Reconnect MINI data in Tools and diagnostics to rebind just Auto Link. Reselect Auto Link on the dashboard if needed.",12);
  caption(l,"Start the session while unlocked. Only the Open Headunit display remains available on the MINI when locked, including after reconnecting. Stop the session before leaving. The app uses power until stopped.",12);
  caption(l,"If the picture stops updating, ignore it and park safely before troubleshooting.",12);
  showSheet(l);
 }
 void option(LinearLayout l,String title,String pref,boolean standard){
  Switch toggle=new Switch(this);toggle.setText(title);toggle.setTextSize(15);toggle.setTextColor(WHITE);toggle.setMinHeight(dp(50));toggle.setSwitchPadding(dp(8));
  toggle.setChecked(prefs.getBoolean(pref,standard));
  toggle.setOnCheckedChangeListener((v,on)->{prefs.edit().putBoolean(pref,on).apply();Dial.resetCombo();if(Dial.mode!=0)Dial.choose(11);});
  add(l,toggle,8);
 }
 void profile(boolean three){
   if(Dial.three()!=three){
     prefs.edit().putBoolean("threeModes",three).apply();
     Dial.resetCombo();
     if(Dial.mode==11)Dial.start(11);
   }
   paintProfiles();
 }
 void paintProfiles(){
   boolean three=Dial.three();LinearLayout root=(LinearLayout)profiles[0].getTag();
   for(int i=0;i<2;i++){
     boolean active=(i==1)==three;Button b=profiles[i];b.setSelected(active);
     b.setBackground(surface(active?TINT:BUTTON,14));b.setTextColor(active?BG:WHITE);
     b.setTextSize(15);pad(b,6,8);
   }
   root.findViewWithTag("fastTurn").setVisibility(three?View.GONE:View.VISIBLE);
   root.findViewWithTag("threeModes").setVisibility(three?View.VISIBLE:View.GONE);
 }
 void rotary(){
  LinearLayout l=sheet("Rotary controller");
  caption(l,"Choose how to switch tabs. Both layouts use the same anticlockwise command for the previous button.",0);
  profiles=new Button[2];
  LinearLayout choices=group(false);add(l,choices,16);
  profiles[0]=action("Fast turn",0,CARD,WHITE,()->profile(false));
  profiles[1]=action("Three modes",0,CARD,WHITE,()->profile(true));
  choices.addView(profiles[0],grow());space(choices,7);choices.addView(profiles[1],grow());
  LinearLayout fast=group(true);add(l,fast,14);fast.setTag("fastTurn");
  LinearLayout three=group(true);add(l,three,14);three.setTag("threeModes");
  for(Button button:profiles)button.setTag(l);
  caption(fast,"Turn to move through buttons. Turn two quick notches in one direction to change tabs. Double-press to switch between buttons and cursor.",0);
  TextView steps=label("Buttons  →  Tabs  →  Cursor",17,TINT,true);add(three,steps,2);
  caption(three,"Double-press the dial to cycle modes. In Buttons, turn quickly through lists without switching tabs. In Tabs, turn either way to switch panels. Press once to select.",10);
  paintProfiles();
  TextView sensitivity=label("Flick interval · "+Dial.window()+" ms",16,WHITE,true);add(fast,sensitivity,18);
  SeekBar bar=new SeekBar(this);bar.setMax(23);bar.setProgress((Dial.window()-70)/10);bar.setMinimumHeight(dp(46));add(fast,bar,4);
  bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onStartTrackingTouch(SeekBar b){}
   public void onStopTrackingTouch(SeekBar b){}
   public void onProgressChanged(SeekBar b,int progress,boolean user){
    int ms=70+progress*10;prefs.edit().putInt("flickMs",ms).apply();put(sensitivity,"Flick interval · "+ms+" ms");
   }
  });
  caption(fast,"Lower this if normal turns change panels. The default is 150 ms.",0);
  caption(l,"In Cursor, turn to move across, press to switch to vertical, then press again to tap.",14);
  option(l,"Reverse dial direction","flip",true);
  option(l,"Legacy forward key","tabForward",false);
  caption(l,"Leave this off unless the receiver ignores forward wheel steps.",0);
  cmd(l,"Reset dial settings",()->{prefs.edit().remove("flip").remove("flickMs").remove("tabForward").remove("threeModes").apply();Dial.choose(11);((android.app.Dialog)l.getTag()).dismiss();});
  l.setTag(showSheet(l));
 }
 void geometry(){
  LinearLayout l=sheet("Dashboard fit");
  caption(l,"Keep the current fit if all edges are visible. Changes take effect on the next connection.",0);
  cmd(l,"MINI   ·   1400 × 540",()->set(1400,540));cmd(l,"Automatic",()->set(0,0,0,0));
  String[] names={"Width   640–1440","Height   320–540","Move right   ±200","Move down   ±100"};
  for(int i=0;i<4;i++){
   LinearLayout r=group(false);add(l,r,6);r.addView(label(names[i],15,WHITE,false),grow());
   EditText e=fields[i]=new EditText(this);e.setSingleLine(true);e.setTextColor(WHITE);e.setInputType(i<2?2:4098);e.setContentDescription(names[i]);r.addView(e,size(96,WRAP));
  }
  set(read());cmd(l,"Save fit",this::save);showSheet(l);
 }
 static String diagnosticText(){
  Cable c=Cable.active;Board b=Board.active;Capture capture=Capture.live;
  String report=c==null||c.closed||c.registered==0||c.hardware.isEmpty()?"Connect to see head unit details":c.hardware;
  String stats=b!=null?b.picture.status():capture!=null?capture.picture.status():"No active display";
  return "Head unit  ·  "+report+"\n\n"+stats+(c==null||c.closed?"":"\n"+c.diagnostics())+"\n\n"+Dial.status();
 }
 void advanced(){
  LinearLayout l=sheet("Tools and diagnostics");
  diagnostics=label(diagnosticText(),15,TINT,false);add(l,diagnostics,0);
  caption(l,"Phone measures the latest local frame. MINI reply measures the last completed image call. The dashboard can still lag after that reply. The MINI reports its own screen size.",12);
  Cable current=Cable.active;
  if(current!=null){
    cmd(l,"Reconnect MINI data",()->{
      if(!current.live())return;
      new AlertDialog.Builder(this).setTitle("Restart Auto Link’s data connection?")
        .setMessage("Only while parked. This briefly disconnects the picture and dial. Self Mode stays open. You may need to select Auto Link in the MINI again.")
        .setNegativeButton("Cancel",null).setPositiveButton("Reconnect",(d,w)->current.retry()).show();
    });
  }
  Button share=cmd(l,"Share phone screen",()->{((Dialog)l.getTag()).dismiss();requestShare();});
  share.setEnabled(Board.active==null&&Capture.live==null);
  caption(l,"Standard Android sharing uses separate system consent and can expose your entire screen. Locked display and dial support apply only to Open Headunit.",8);
  cmd(l,"Landscape test card",()->startActivity(new Intent(this,Grid.class)));
  cmd(l,"Show cursor",()->{Board b=Board.active;if(b==null||!b.dialAllowed()){msg("Open the display in the MINI first.");return;}Dial.start(11);Dial.pointerMode=true;Dial.cursor=new Point(b.w/2,b.h/2);});
  cmd(l,"Resume smart dial",()->Dial.choose(11));
  AlertDialog d=showSheet(l);l.setTag(d);d.setOnDismissListener(x->diagnostics=null);
 }
 public static class Grid extends Activity {
  protected void onCreate(Bundle b){
   super.onCreate(b);
   getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
   setContentView(new View(this){
    protected void onDraw(Canvas c){
     int w=getWidth(),h=getHeight();Paint p=new Paint(1);c.drawColor(0xff101a2a);
     for(int i=0;i<=10;i++){p.setColor(0xff385675);c.drawLine(i*w/10,0,i*w/10,h,p);c.drawLine(0,i*h/10,w,i*h/10,p);}
     p.setColor(0xff74efce);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(8);c.drawRect(6,6,w-6,h-6,p);c.drawCircle(w/2,h/2,h*.3f,p);
     p.setStyle(Paint.Style.FILL);p.setTextSize(h*.065f);p.setTextAlign(Paint.Align.CENTER);
     c.drawText("LEFT",w*.1f,h*.53f,p);c.drawText("RIGHT",w*.9f,h*.53f,p);c.drawText("F56",w*.5f,h*.53f,p);
    }
   });
  }
 }
}
