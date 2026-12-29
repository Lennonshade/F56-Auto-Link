from pathlib import Path
import hashlib,re
assert hashlib.sha256(Path('base.apk').read_bytes()).hexdigest()=='38017043f148829026ac514dd67f492d613d6254654b7ccde6b017a197acbf31'
d=Path('unpack')
old='io.bimmergestalt.idriveconnectaddons.screenmirror'
new='uk.mirrorlab.autolink'
m=d/'AndroidManifest.xml'
s=m.read_text().replace('package="'+old+'"','package="'+new+'"').replace(old+'.androidx-startup',new+'.androidx-startup').replace('<application ','<application android:name="uk.mirrorlab.autolink.Panel$App" ').replace('</application>','''<activity android:name="uk.mirrorlab.autolink.Panel" android:exported="true" android:theme="@android:style/Theme.Material.NoActionBar">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity>
<activity android:name="uk.mirrorlab.autolink.Controller" android:exported="false" android:screenOrientation="sensorLandscape" android:theme="@android:style/Theme.Material.NoActionBar.Fullscreen"/>
<activity android:name="uk.mirrorlab.autolink.Panel$Grid" android:screenOrientation="landscape" android:exported="false" android:theme="@android:style/Theme.Material.NoActionBar.Fullscreen"/>
</application>''')
m.write_text(s)
for f in d.glob('res/values*/strings.xml'):
 s=f.read_text()
 s=re.sub(r'(<string name="(?:app_name|MIRRORING_TITLE)">).*?</string>',r'\1F56 Auto Link</string>',s)
 f.write_text(s)
root=d/'smali'/old.replace('.','/')/'carapp'
for path,count in [('CarApp.smali',2),('views/ImageState.smali',4)]:
 f=root/path
 s=f.read_text().replace('"'+old+'"','"'+new+'"')
 def hook(m):
  method={'VisibleWidth':'width','VisibleHeight':'height','PaddingLeft':'x','PaddingTop':'y'}[m[1]]
  reg=m[2]
  return m[0]+f'\n    invoke-static/range {{{reg} .. {reg}}}, Luk/mirrorlab/autolink/Panel;->{method}(I)I\n    move-result {reg}'
 s,n=re.subn(r'->get(VisibleWidth|VisibleHeight|PaddingLeft|PaddingTop)\(\)I\s+move-result ([vp]\d+)(?:\s+neg-int v2, v2)?',hook,s)
 assert n==count
 f.write_text(s)
s=m.read_text()
s=re.sub(r'<activity android:exported="true" android:name="io.*?MainActivity">.*?RequestActivity"/>','',s,flags=re.S)
s=s.replace('android:allowBackup="true"','android:allowBackup="false"').replace(old+'.NotificationService','uk.mirrorlab.autolink.Capture').replace('<queries>','<uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION"/>\n    <queries>')
s=s.replace('android:compileSdkVersion="33"','android:compileSdkVersion="37"').replace('platformBuildVersionCode="33"','platformBuildVersionCode="37"').replace('VersionName="13"','VersionName="17"').replace('Codename="13"','Codename="17"')
m.write_text(s)
y=d/'apktool.yml'
y.write_text(y.read_text().replace('minSdkVersion: 23','minSdkVersion: 34').replace('targetSdkVersion: 33','targetSdkVersion: 37').replace('versionCode: 1','versionCode: 16').replace('versionName: 1.0','versionName: 16.0'))
def replacebody(f,sig,body):
 s,n=re.subn(r'(^\.method [^\n]*? '+re.escape(sig)+r'\n).*?\.end method',lambda match:match[1]+body+'\n.end method',f.read_text(),flags=re.M|re.S)
 assert n==1,(f,sig)
 f.write_text(s)
base=root.parent
C='Luk/mirrorlab/autolink/Capture'
P='L'+old.replace('.','/')+'/ScreenMirrorProvider;'
f=base/'ScreenMirrorProvider.smali'
s=f.read_text().replace('.super Ljava/lang/Object;', '.super Ljava/lang/Object;\n.implements '+C+'$Sink;\n.implements '+C+'$CheckedSink;').replace('.field private callback:', '.field private volatile callback:')
f.write_text(s+f'''
.method public checkedFrame([B)Z
    .locals 2
    iget-object v0, p0, {P}->callback:Lkotlin/jvm/functions/Function1;
    if-eqz v0, :inactive
    invoke-interface {{v0,p1}}, Lkotlin/jvm/functions/Function1;->invoke(Ljava/lang/Object;)Ljava/lang/Object;
    iget-object v1, p0, {P}->callback:Lkotlin/jvm/functions/Function1;
    if-ne v0, v1, :inactive
    const/4 v0, 0x1
    return v0
    :inactive
    const/4 v0, 0x0
    return v0
.end method
.method public sendFrame([B)V
    .locals 1
    iget-object v0, p0, {P}->callback:Lkotlin/jvm/functions/Function1;
    if-eqz v0, :done
    invoke-interface {{v0,p1}}, Lkotlin/jvm/functions/Function1;->invoke(Ljava/lang/Object;)Ljava/lang/Object;
    :done
    return-void
.end method
''')
replacebody(f,'start()V',f'''    .locals 3
    iget-object v0, p0, {P}->handler:Landroid/os/Handler;
    iget-object v1, p0, {P}->outputSize:Landroid/graphics/Point;
    iget v2, p0, {P}->jpgQuality:I
    invoke-static {{p0,v0,v1,v2}}, {C};->attach({C}$Sink;Landroid/os/Handler;Landroid/graphics/Point;I)V
    return-void''')
for name in ['pause','stop']:
 replacebody(f,name+'()V',f'''    .locals 0
    invoke-static {{p0}}, {C};->detach({C}$Sink;)V
    return-void''')
replacebody(f,'createImageReader()V','    .locals 0\n    return-void')
f=base/'NotificationService$Companion.smali'
replacebody(f,'startNotification(Landroid/content/Context;Z)V','    .locals 0\n    return-void')
replacebody(f,'stopNotification(Landroid/content/Context;)V',f'''    .locals 0
    invoke-static {{p1}}, {C};->disconnected(Landroid/content/Context;)V
    return-void''')
s=m.read_text().replace('<queries>','''<uses-permission android:name="moe.shizuku.manager.permission.API_V23"/>
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE"/>
    <queries>
        <package android:name="com.andrerinas.headunitrevived"/>
        <package android:name="moe.shizuku.privileged.api"/>''')
s=s.replace('</application>','''
<meta-data android:name="moe.shizuku.client.V3_SUPPORT" android:value="true"/>
<provider android:name="rikka.shizuku.ShizukuProvider" android:authorities="uk.mirrorlab.autolink.shizuku" android:multiprocess="false" android:enabled="true" android:exported="true" android:permission="android.permission.INTERACT_ACROSS_USERS_FULL"/>
<service android:name="uk.mirrorlab.autolink.Board" android:exported="false" android:foregroundServiceType="specialUse">
<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE" android:value="User-started secondary display for Open Headunit on a MINI via the MINI USB or Bluetooth service. Maintains the display when the phone UI changes."/>
</service>
</application>''')
m.write_text(s)
listener=root/'CarApp$CarAppListener.smali'
s=listener.read_text()
for method,args,call,sig in [('Action','p3, p4','action','Ljava/lang/Integer;')]:
 start=s.index('.method public rhmi_on'+method+'Event')
 at=s.index('    .end annotation',start)+len('    .end annotation')
 s=s[:at]+'\n    invoke-static {'+args+'}, Luk/mirrorlab/autolink/Probe;->'+call+'('+sig+'Ljava/util/Map;)V\n'+s[at:]
listener.write_text(s)
f=root/'views/ImageState.smali'
s=f.read_text()
i=s.index('    iget-object v0, p0,',s.index('.method private final showImage()V'))
j=s.index('    iget-object v0, p0,',i+1)
assert '->infoList:' in s[i:j] and '->image:' in s[j:j+180]
f.write_text(s[:i]+'    invoke-static {p0}, Luk/mirrorlab/autolink/Dial;->apply(Ljava/lang/Object;)V\n'+s[j:])
# Private connection service using the existing CarApp and MINI
# security service. The external add-on entry point is removed below.
s=m.read_text().replace('<queries>', '''<uses-permission android:name="android.permission.WAKE_LOCK"/>
    <queries>
        <package android:name="de.mini.connected.mobile20.row"/>
        <package android:name="com.google.android.projection.gearhead"/>''')
s=s.replace('</application>','<service android:exported="false" android:name="uk.mirrorlab.autolink.UsbService"/></application>')
m.write_text(s)
svc='Lio/bimmergestalt/idriveconnectaddons/screenmirror/CarAppService;'
usb='Luk/mirrorlab/autolink/UsbService;'
cable='Luk/mirrorlab/autolink/Cable;'
f=base/'CarAppService.smali'
s=f.read_text().replace('.class public final ','.class public ',1).replace('.field private app:', '.field private volatile app:').replace('.field private thread:', '.field private volatile thread:')
for method,ret,val in [('onBind','return-object',0),('onUnbind','return',0),('onStartCommand','return',2)]:
 i=s.index('.method public '+method+'(')
 j=s.index('\n',s.index('    .locals ',i))
 s=s[:i]+s[i:j].replace('.locals 0','.locals 1')+f'''
    invoke-static {{p0}}, {cable}->blocked(Landroid/app/Service;)Z
    move-result v0
    if-eqz v0, :route_allowed
    const/4 v0, 0x{val}
    {ret} v0
    :route_allowed
'''+s[j:]
s=s.replace('    .line 88\n    invoke-virtual {v2}', '    invoke-static {v2}, '+cable+'->guard(Ljava/lang/Thread;)V\n    .line 88\n    invoke-virtual {v2}')
f.write_text(s)
out=d/'smali/uk/mirrorlab/autolink/UsbService.smali'
out.parent.mkdir(parents=True,exist_ok=True)
out.write_text(f'''.class public final {usb}
.super {svc}
.method public constructor <init>()V
    .locals 0
    invoke-direct {{p0}}, {svc}-><init>()V
    return-void
.end method
.method public onBind(Landroid/content/Intent;)Landroid/os/IBinder;
    .locals 1
    invoke-static {{p1}}, {cable}->accepting(Landroid/content/Intent;)Z
    move-result v0
    if-nez v0, :current
    const/4 v0, 0x0
    return-object v0
    :current
    invoke-super {{p0,p1}}, {svc}->onBind(Landroid/content/Intent;)Landroid/os/IBinder;
    invoke-static {{p0}}, {cable}->bound(Landroid/app/Service;)V
    new-instance v0, Landroid/os/Binder;
    invoke-direct {{v0}}, Landroid/os/Binder;-><init>()V
    return-object v0
.end method
''')
# Do not read the optional car-data provider or inherit mutable transport in direct mode.
f=root/'CarApp.smali'
s=f.read_text()
# Read only the existing screen negotiation. No new request, service or permission.
ready='    :goto_3\n    sget-object p2, Lio/bimmergestalt/idriveconnectkit/RHMIDimensions;'
assert s.count(ready)==1
s=s.replace(ready,ready.replace('    sget-object','    invoke-static {p0, p1}, Luk/mirrorlab/autolink/HeadUnit;->read(Ljava/lang/Object;Ljava/util/Map;)V\n    sget-object'))
tag='    invoke-virtual {p7, p8, v0, p4}, Lio/bimmergestalt/idriveconnectkit/IDriveConnection;->getEtchConnection'
assert s.count(tag)==1
# Preserve all constructor parameter registers, in particular the remoting client p4.
s=s.replace(tag,f'''    invoke-static {{p8}}, {cable}->host(Ljava/lang/String;)Ljava/lang/String;
    move-result-object p8
    invoke-static {{v0}}, {cable}->port(I)I
    move-result v0
'''+tag)
connection='    iput-object p4, p0, Lio/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp;->carConnection:Lde/bmw/idrive/BMWRemotingServer;'
assert s.count(connection)==1
s=s.replace(connection,connection+'\n    invoke-static/range {p4 .. p4}, '+cable+'->opened(Ljava/lang/Object;)V')
i=s.index('    invoke-virtual {p5}, Lio/bimmergestalt/idriveconnectaddons/lib/CarCapabilities;->getCapabilities()')
j=s.index('    const-string p2, "hmi.display-width"',i)
s=s[:i]+f'''    invoke-static {{}}, {cable}->direct()Z
    move-result p1
    if-eqz p1, :read_provider
    invoke-static {{}}, Ljava/util/Collections;->emptyMap()Ljava/util/Map;
    move-result-object p1
    goto :cap_ready
    :read_provider
'''+s[i:j]+'    :cap_ready\n'+s[j:]
f.write_text(s)
# A refused add-on binding must not detach a currently active USB view.
f=base/'CarAppService.smali'
s=f.read_text()
i=s.index('    :cond_0',s.index('.method public onDestroy()V'))
i=s.index('\n',i)
s=s[:i]+f'''
    invoke-static {{p0}}, {cable}->blocked(Landroid/app/Service;)Z
    move-result v0
    if-eqz v0, :notify_disconnect
    return-void
    :notify_disconnect
'''+s[i:]
f.write_text(s)
# Both transports have a private owner. Do not register the old external service.
s,n=re.subn(r'<service android:exported="true" android:name="'+re.escape(old)+r'\.CarAppService">.*?</service>','',m.read_text(),flags=re.S)
assert n==1
s=s.replace('<uses-permission android:name="io.bimmergestalt.permission.CDS_normal"/>','')
s=s.replace('<provider android:authorities="io.bimmergestalt.cardata.provider"/>','')
m.write_text(s)
# Discard late controller actions from a previous car without interfering with its acknowledgement.
f=listener
s=f.read_text()
tag='    invoke-static {p3, p4}, Luk/mirrorlab/autolink/Probe;->action(Ljava/lang/Integer;Ljava/util/Map;)V'
assert s.count(tag)==1
pre='Lio/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp'
s=s.replace(tag,f'''    iget-object v0, p0, {pre}$CarAppListener;->this$0:{pre};
    invoke-static {{v0}}, {cable}->owns(Ljava/lang/Object;)Z
    move-result v0
    if-eqz v0, :skip_old_input
'''+tag+'\n    :skip_old_input')
f.write_text(s)
# Density-specific launcher and small AM icon, adaptive foreground and themed mask.
from shutil import copyfile
art=Path('kit/art')
for density,size in [('mdpi',48),('hdpi',72),('xhdpi',96),('xxhdpi',144),('xxxhdpi',192)]:
 for name in ['ic_launcher','ic_launcher_round']:
  copyfile(art/f'link{size}.png',d/f'res/mipmap-{density}/{name}.png')
copyfile(art/'link48.png',d/'res/raw/ic_carapp.png')
(d/'res/drawable-nodpi').mkdir(exist_ok=True)
copyfile(art/'link432.png',d/'res/drawable-nodpi/link_symbol.png')
(d/'res/drawable/link_front.xml').write_text('''<inset xmlns:android="http://schemas.android.com/apk/res/android" android:drawable="@drawable/link_symbol" android:inset="15%"/>''')
(d/'res/drawable/link_mask.xml').write_text('''<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
  <path android:fillColor="#FFFFFFFF" android:pathData="M54,43 L69,77 L54,66 L39,77 Z"/>
  <path android:fillColor="#00000000" android:strokeColor="#FFFFFFFF" android:strokeWidth="8" android:strokeLineCap="round" android:pathData="M34,70 A23,23 0,0 1,31.3 54 M35,44 A23,23 0,0 1,43 36 M51,34 A23,23 0,0 1,57 34 M65,36 A23,23 0,0 1,73 44 M76.7,54 A23,23 0,0 1,74 70"/>
</vector>''')
for f in (d/'res/mipmap-anydpi-v26').glob('ic_launcher*.xml'):
 f.write_text('''<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/link_bg"/>
    <foreground android:drawable="@drawable/link_front"/>
    <monochrome android:drawable="@drawable/link_mask"/>
</adaptive-icon>''')
(d/'res/values/link_bg.xml').write_text('<resources><color name="link_bg">#061824</color></resources>')
