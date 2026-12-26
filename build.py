import os, subprocess as sp, pathlib, zipfile, secrets, shutil, tempfile
P=pathlib.Path
base=P(__file__).resolve().parent
os.chdir(base)
java=P(os.getenv('X500_JDK','D:/AndroidDev/jdk-17.0.21.1+2'))/'bin'
sdk=P(os.getenv('X500_SDK','D:/AndroidDev/sdk'))
tools=sdk/'build-tools/35.0.0'
jar=sdk/'platforms/android-35/android.jar'
def run(*args):
 sp.run([str(a) for a in args],check=True)
keys=P(os.environ['LOCALAPPDATA'])/'X300UltraX500Pro'
keys.mkdir(exist_ok=True)
key=keys/'test.p12'
pw=keys/'test.pass'
if not key.exists() and not pw.exists():
 pw.write_text(secrets.token_hex(20),encoding='ascii')
 run(java/'keytool.exe','-genkeypair','-keystore',key,'-storepass:file',pw,'-alias','local','-keyalg','RSA','-keysize','3072','-validity','3650','-dname','CN=PD2547 local test')
release=P('release');release.mkdir(exist_ok=True)
with tempfile.TemporaryDirectory() as tmp:
 t=P(tmp)
 stub=t/'stub';src=t/'src';dex=t/'dex'
 for d in [stub,src,dex]:d.mkdir()
 def compile(folder,target,cp):
  run(java/'javac.exe','-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-classpath',cp,'-d',target,*P(folder).rglob('*.java'))
 libs=list(P('lib102').glob('*.jar'))
 compile('src',src,os.pathsep.join(map(str,[jar,*libs])))
 run(java/'jar.exe','cf',t/'classes.jar','-C',src,'.')
 run(java/'java.exe','-cp',tools/'lib/d8.jar','com.android.tools.r8.D8','--min-api','29','--lib',jar,'--classpath','lib102/api.jar','lib102/interface.jar','lib102/service.jar','--output',dex,t/'classes.jar')
 a=tools/'aapt2.exe'
 run(a,'compile','--dir','res','-o',t/'resources.zip')
 run(a,'link','-I',jar,'--manifest','AndroidManifest.xml','-o',t/'base.apk',t/'resources.zip')
 with zipfile.ZipFile(t/'base.apk','a') as z:
  z.write(dex/'classes.dex','classes.dex')
  for f in P('modern').iterdir():z.write(f,'META-INF/xposed/'+f.name)
  vl=P('assets/videolut')
  if vl.exists():
   for f in sorted(vl.glob('*.bin')):
    z.write(f,'assets/videolut/'+f.name,compress_type=zipfile.ZIP_DEFLATED,compresslevel=9)
 run(tools/'zipalign.exe','-f','-p','4',t/'base.apk',t/'aligned.apk')
 signer=[java/'java.exe','-jar',tools/'lib/apksigner.jar']
 run(*signer,'sign','--ks',key,'--ks-pass','file:'+str(pw),'--out',t/'signed.apk',t/'aligned.apk')
 run(*signer,'verify','--verbose',t/'signed.apk')
 shutil.copy2(t/'signed.apk',release/'X300UltraX500Pro-0.5.11.apk')
