"""Generate a test-only JVM adapter from the pinned release's open-source display models."""
from enjarify.main import parsedex,decode,writeclass,options,writeToJar
import zipfile,hashlib,pathlib
apk=pathlib.Path('base.apk')
assert hashlib.sha256(apk.read_bytes()).hexdigest()=='38017043f148829026ac514dd67f492d613d6254654b7ccde6b017a197acbf31'
classes={}
for c in parsedex.DexFile(zipfile.ZipFile(apk).read('classes.dex')).classes:
    n=decode(c.name)
    if n.startswith(('io/bimmergestalt/idriveconnectkit/rhmi/','io/bimmergestalt/idriveconnectkit/xmlutils/','io/bimmergestalt/idriveconnectkit/Utils','io/bimmergestalt/idriveconnectkit/MutableMapWithRealDefault','de/bmw/idrive/BMWRemoting$RHMI','io/bimmergestalt/idriveconnectkit/android/CarAPIAppInfo','com/bmwgroup/connected/car/app/BrandType')):
        classes[n+'.class']=writeclass.toClassFile(c,options.NONE)
assert len(classes)>80
writeToJar("models.jar",classes)
print('Test models',len(classes))
