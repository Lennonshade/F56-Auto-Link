from pathlib import Path
from xml.etree import ElementTree as ET
p=Path('check')
m=ET.parse(p/'AndroidManifest.xml')
assert m.getroot().get('package')=='uk.mirrorlab.autolink'
def permissions(doc):
 return {x.get('{http://schemas.android.com/apk/res/android}name') for x in doc.findall('uses-permission')}
assert permissions(m)=={'android.permission.WAKE_LOCK','android.permission.FOREGROUND_SERVICE_MEDIA_PROJECTION','android.permission.POST_NOTIFICATIONS','android.permission.FOREGROUND_SERVICE','android.permission.INTERNET','moe.shizuku.manager.permission.API_V23','android.permission.FOREGROUND_SERVICE_SPECIAL_USE'}
assert (p/'smali_classes4/uk/mirrorlab/autolink/Panel$App.smali').exists()
for f in ['CarApp','views/ImageState']:
 s=(p/('smali/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/'+f+'.smali')).read_text()
 for hook in (['width','height'] if f=='CarApp' else ['width','height','x','y']):
  assert s.count('Luk/mirrorlab/autolink/Panel;->'+hook+'(I)I')==1
 if f=='CarApp':assert s.count('"uk.mirrorlab.autolink"')==2
assert 'F56 Auto Link' in (p/'res/values/strings.xml').read_text()
print('Manifest, permissions, app registration, dimension and offset hooks verified.')
assert 'targetSdkVersion: 37' in (p/'apktool.yml').read_text()
svc=(p/'smali_classes4/uk/mirrorlab/autolink/Capture.smali').read_text()
assert svc.index('->startForeground(')<svc.index('->getMediaProjection(')<svc.index('->registerCallback(')
assert svc.count('->createVirtualDisplay(')==1
assert '->unregisterCallback(' in svc and '->setSurface(' in svc
provider=(p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/ScreenMirrorProvider.smali').read_text()
for method in ['sendFrame([B)V','getMinFrameTime()I','->attach(','->detach(']: assert method in provider
assert '->createVirtualDisplay(' not in provider
assert 'uk.mirrorlab.autolink.Capture' in (p/'AndroidManifest.xml').read_text()
print('API 37, foreground permission, capture service and frame interface verified.')
a='{http://schemas.android.com/apk/res/android}'
app=m.find('application')
services={n.get(a+'name'):n for n in app.findall('service')}
assert all(x not in services for x in ['uk.mirrorlab.autolink.Drive','uk.mirrorlab.autolink.MapsFeed','uk.mirrorlab.autolink.MapHost'])
assert services['uk.mirrorlab.autolink.Board'].get(a+'exported')=='false'
assert services['uk.mirrorlab.autolink.Board'].get(a+'foregroundServiceType')=='specialUse'
assert services['uk.mirrorlab.autolink.Capture'].get(a+'foregroundServiceType')=='mediaProjection'
provider=next(n for n in app.findall('provider') if n.get(a+'name')=='rikka.shizuku.ShizukuProvider')
assert provider.get(a+'permission')=='android.permission.INTERACT_ACROSS_USERS_FULL'
assert 'versionCode: 16' in (p/'apktool.yml').read_text()
q=p/'smali_classes4'
for target in ['rikka/shizuku/ShizukuProvider','rikka/shizuku/Shizuku','moe/shizuku/server/IShizukuService','uk/mirrorlab/autolink/Rules','uk/mirrorlab/autolink/MapHost','uk/mirrorlab/autolink/Board']:
 assert (q/(target+'.smali')).is_file(),target
new=q/'uk/mirrorlab/autolink'
board=(new/'Board.smali').read_text()
host=(new/'MapHost.smali').read_text()
rules=(new/'Rules.smali').read_text()
assert 'MediaProjection' not in board+host
for key in ['->bindUserService(', '->unbindUserService(', '->acquireLatestImage(', '->getMinFrameTime(', '->deliver(', '->isDeviceLocked(']:assert key in board,key
for key in ['->getCallingUid(', '->createVirtualDisplay(', '->getRunningTasks(', '->isVisible(', '->release(', '->enforceInterface(']:assert key in host,key
assert 'google.navigation:q=' not in rules and 'com.andrerinas.headunitrevived' in rules
assert 'Landroid/location/' not in board+host and 'NotificationListenerService' not in board+host
print('v16 dedicated mode, provider guard, receiver launch, permission boundaries and both frame paths verified.')
assert '->apply(Ljava/lang/Object;)V' in (p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/views/ImageState.smali').read_text()
assert 'Dial;->action' in (new/'Probe.smali').read_text()
assert '"keyevent"' in host
xml=ET.parse(p/'assets/carapplications/smartthings/rhmi/ui_description.xml')
l=xml.find(".//hmiState[@id='19']/components/list")
assert (l.get('id'),l.get('action'),l.get('selectAction'))==('133','362','363')
assert xml.find(".//focusEvent[@id='6']") is not None
print('Dial list, enter and selection bindings, focus ID and key path verified.')
assert services['uk.mirrorlab.autolink.UsbService'].get(a+'exported')=='false'
assert (p/'smali/uk/mirrorlab/autolink/UsbService.smali').exists()
assert '->bound(' in (p/'smali/uk/mirrorlab/autolink/UsbService.smali').read_text()
assert (p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/CarAppService.smali').read_text().count('->blocked(')==4
print("Private direct service and alternate route guards verified.")
car=(p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp.smali').read_text()
for name in ('host','port','direct'):assert 'Cable;->'+name+'(' in car
for key in ('->newWakeLock(', '->acquire()V','->release()V','->recover('):assert key in board,key
for k in ['getThread','getApp','startThread','guard']:assert k+'(' in (p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/CarAppService.smali').read_text()
assert 'access$getCarConnection$p(' in car
assert 'ver_getVersion()' in (p/'smali/de/bmw/idrive/BMWRemotingServer.smali').read_text()
print('Direct routes, connection methods, wake lock and recovery verified.')
assert not any('CarAppService' in service for service in services)
assert all(s.get(a+'exported')!='true' for s in services.values())
cm=(new/'Cable.smali').read_text()
assert '0xfa4' in cm and '0xfa7' in cm and '127.0.0.1' in cm
assert not (new/'Trail.smali').exists()
assert 'Cable;->owns' in (p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp$CarAppListener.smali').read_text()
assert 'Landroid/widget/CheckBox;' not in (new/'Panel.smali').read_text()
assert any('link_front' in f.read_text() and 'link_mask' in f.read_text() for f in p.glob('res/mipmap-anydpi*/ic_launcher.xml'))
assert (p/'res/raw/ic_carapp.png').read_bytes()[16:24]==bytes.fromhex('0000003000000030')
print('USB and Bluetooth ports, private services, action ownership, new UI, adaptive icon and 48 px car icon verified.')

assert 'versionName: 16.0' in (p/'apktool.yml').read_text()
for part in ['TouchRoute','Tiles','RadioVideo','NativePage','Glass','TouchLayout']:
 assert not (new/(part+'.smali')).exists()
assert not (p/'smali_classes5').is_dir()
assert not (p/'lib').exists() or not any(f.is_file() and 'bridge' in f.name for f in (p/'lib').rglob('*'))
assert not any('BLUETOOTH' in n.get(a+'name','') or 'RECORD_AUDIO' in n.get(a+'name','') or 'WIFI' in n.get(a+'name','') for n in m.findall('uses-permission'))
assert car.count('HeadUnit;->read(Ljava/lang/Object;Ljava/util/Map;)V')==1 and car.count('->rhmi_getCapabilities(')==1
assert 'Picture;->' in svc and '->sameAs(' in (new/'Picture.smali').read_text()
assert 'threeModes' in (new/'Dial.smali').read_text()
assert 'Picture;->' in board and '->sameAs(' in (new/'Picture.smali').read_text()
print('v16 adaptive picture, rotary profiles, no wireless touch module or Bluetooth, Wi-Fi or recording permissions verified.')

prov=(p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/ScreenMirrorProvider.smali').read_text()
assert 'checkedFrame([B)Z' in prov and 'Capture$CheckedSink;' in prov
assert '->sendFrame([B)V' in svc and '->checkedFrame([B)Z' in svc
assert '->opened(Ljava/lang/Object;)V' in car and '->accepting(Landroid/content/Intent;)Z' in (p/'smali/uk/mirrorlab/autolink/UsbService.smali').read_text()
assert '->retryWrite(' in cm and '->blocked(J)Z' in cm
assert '->pick(IZZJ)I' in cm and '->twice(IZJ)Z' in cm
assert '->sendBroadcast(' in (new/'MiniLink.smali').read_text()
assert '->setPackage(' in (new/'MiniLink.smali').read_text()
assert '->getMinFrameTime(' in svc
assert (p/'smali/io/bimmergestalt/idriveconnectkit/android/CarAPIAppInfo.smali').exists()
assert '0x3e8' in (p/'smali/io/bimmergestalt/idriveconnectaddons/screenmirror/carapp/CarApp$CarAppListener.smali').read_text()
print('v16 image callback, attempt token, transport recovery, scoped MINI announcement and timing guards verified.')
