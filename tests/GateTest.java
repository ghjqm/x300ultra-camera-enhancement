package cn.pd2547.x500;
import static cn.pd2547.x500.Profile.*;
import java.nio.file.*;
import java.util.zip.*;
import java.nio.*;
public class GateTest {
 static int count;
 static void check(boolean v,String label){if(!v)throw new AssertionError(label);count++;}
 static void simulate(String device,String pkg,String file,int ver,int expected)throws Exception{
  Path tmp=Files.createTempFile("manifest-test",".apk");
  try(ZipFile z=new ZipFile(file);ZipOutputStream out=new ZipOutputStream(Files.newOutputStream(tmp))){
   byte[] manifest=z.getInputStream(z.getEntry("AndroidManifest.xml")).readAllBytes();
   int old=(int)readApkMeta(file).versionCode;
   ByteBuffer b=ByteBuffer.wrap(manifest).order(ByteOrder.LITTLE_ENDIAN);
   for(int i=0;i<=manifest.length-4;i++)if(b.getInt(i)==old)b.putInt(i,ver);
   out.putNextEntry(new ZipEntry("AndroidManifest.xml"));out.write(manifest);
  }
  try{check(readApkMeta(tmp.toString()).versionCode==ver,"version");
   check(matchLevel(device,pkg,tmp.toString())==expected,device+" "+ver);
   check(matches(device,pkg,tmp.toString())==(expected!=MATCH_NONE),"allowed");
  }finally{Files.delete(tmp);}
 }
 public static void main(String[] args)throws Exception{
  String c=args[0],g=args[1];
  check(matchLevel(DEV_U,CAM,c)==MATCH_EXACT,"camera exact");
  for(String d:new String[]{DEV_U,DEV_P,DEV_S}){
   check(matchLevel(d,GAL,g)==MATCH_EXACT,"gallery exact");
   for(String pkg:new String[]{CAM,GAL}){
    String f=pkg.equals(CAM)?c:g;
    int min=(int)minVersionCode(d,pkg);
    simulate(d,pkg,f,min-1,MATCH_NONE);
    simulate(d,pkg,f,min,MATCH_COMPAT);
    simulate(d,pkg,f,min+100,MATCH_COMPAT);
    check(!matches(d,pkg,pkg.equals(CAM)?g:c),"wrong package");
   }
  }
  check(!matches("PD9999",CAM,c),"unknown");
  check(!matches(DEV_P,CAM,c)&&!matches(DEV_S,CAM,c),"real below");
  C55[0]^=1;G[0]^=1;
  try{
   check(matchLevel(DEV_U,CAM,c)==MATCH_COMPAT,"real camera fingerprint miss");
   check(matchLevel(DEV_U,GAL,g)==MATCH_COMPAT,"real gallery fingerprint miss");
  }finally{C55[0]^=1;G[0]^=1;}
  check(allowedFor(1,true,1,true)==63,"both");
  check(allowedFor(1,false,1,true)==60,"camera only");
  check(allowedFor(1,true,0,true)==19,"gallery only");
  check(allowedFor(0,true,0,true)==16,"diag");
  long start=System.nanoTime();
  var m=DexLocator.locate(c,DexLocator.CAMERA_SOURCES);
  check(m.size()==DexLocator.CAMERA_SOURCES.length,"DEX mapping");
  System.out.println("mapped "+m.size()+"/"+DexLocator.CAMERA_SOURCES.length+" timeMs="+(System.nanoTime()-start)/1000000);
  for(String name:DexLocator.CAMERA_SOURCES)if(!m.containsKey(name))System.out.println("missing "+name);
  System.out.println("PASS "+count);
 }
}
