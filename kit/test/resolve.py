import xml.etree.ElementTree as E,subprocess,os,concurrent.futures as C,threading,re
os.makedirs('deps',exist_ok=True)
os.makedirs('poms',exist_ok=True)
seen=set()
def load(p):
 g,a,v,t=p
 if a in ("snakeyaml","guava"):return []
 if (g,a) in seen or not v or '$' in v:return []
 seen.add((g,a))
 root='https://'+('dl.google.com/dl/android/maven2/' if g.startswith('androidx.') else 'repo.maven.apache.org/maven2/')
 name=f'{a}-{v}'
 root+=g.replace('.','/')+'/'+a+'/'+v+'/'+name
 def get(url,path):
  if os.path.exists(path):return True
  return subprocess.call(['curl','--max-time','90','-fsSL','--retry','1',url,'-o',path])==0
 if not get(root+'.pom','poms/'+name):print('missing pom',p);return []
 dom=E.fromstring(re.sub(' xmlns="[^"]+"','',open('poms/'+name).read()))
 t=dom.findtext('packaging',t) if t!='aar' else t
 if t!='pom':
  path='deps/'+name+'.'+t
  if not get(root+'.'+t,path):print('missing artifact',p)
  elif t=='aar':subprocess.run(['unzip','-p',path,'classes.jar'],stdout=open('deps/'+name+'.jar','wb'))
 nxt=[]
 for d in dom.findall('./dependencies/dependency'):
  if d.findtext('scope') in ('test','provided') or d.findtext('optional')=='true':continue
  group=d.findtext('groupId');artifact=d.findtext('artifactId');ver=d.findtext('version','').strip('[]')
  if not ver or '$' in ver:print('manual',group,artifact,ver)
  nxt.append((group,artifact,ver,d.findtext('type','jar')))
 return nxt
p=[('org.robolectric','robolectric','4.18.1','jar'),('junit','junit','4.13.2','jar'),('org.hamcrest','hamcrest-core','1.3','jar'),('com.google.guava','failureaccess','1.0.3','jar'),('javax.inject','javax.inject','1','jar')]
with C.ThreadPoolExecutor(10) as pool:
 while p:p=sum(pool.map(load,p),[])
# Use explicit versions for the runtime dependencies. Two optional transitive versions
# may be unavailable from Maven Central. Only JARs listed in runtime.sha256 are used.
for spec in ('org/bouncycastle/bcprov-jdk18on/1.82/bcprov-jdk18on-1.82',
             'org/yaml/snakeyaml/2.4/snakeyaml-2.4',
             'com/google/guava/guava/33.4.8-jre/guava-33.4.8-jre',
             'org/robolectric/android-all/17-robolectric-16653203/android-all-17-robolectric-16653203',
             'org/robolectric/android-all-instrumented/17-robolectric-16653203-i7/android-all-instrumented-17-robolectric-16653203-i7'):
 base=spec.split('/')[-1]+'.jar'
 output='framework.jar' if base.startswith('android-all-17') else (base if base.startswith('android-all-instrumented') else 'deps/'+base)
 if not os.path.exists(output):subprocess.run(['curl','-fsSL','https://repo.maven.apache.org/maven2/'+spec+'.jar','-o',output],check=True)
