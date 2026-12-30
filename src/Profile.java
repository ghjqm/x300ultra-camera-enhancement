package cn.pd2547.x500;
import java.util.zip.*;
import java.util.*;
final class Profile {
 static final String MOD="cn.pd2547.x500", CAM="com.android.camera", GAL="com.vivo.gallery", FILE="controls", KEY="v1", KEY_V2="v2";
 static final String KEY_DEV="dev", DEV_AUTO="auto", DEV_U="PD2547", DEV_P="PD2502", DEV_S="PD2509";
 static final long[] C={4161218854L,2375855865L,2318157693L,3112353714L,2320983048L,2856117326L,2332495833L,4019188907L};
 static final long[] C55={51090630L,4276343913L,1017728974L,3453992163L,2461651546L,59850654L,74246937L,2301112495L};
 static final long[] C62={0x324f5542L,0x36e86ac1L,0x3ea3f5b5L,0x352bf7c9L,0x5ad85abaL,0xdc254e7eL,0xd387308aL,0x7ace2f48L};
 static final long[] C65={0xa4806575L,0xef3833d1L,0x2c53303dL,0x055bfd46L,0x10a2fc21L,0x7e350fceL,0x273581efL,0xe91cd062L};
 static final long[] G={2182124895L,1419370822L,2073761775L,3700808814L,4228217956L,3476032701L,1487641759L,3750819625L,3081874910L,2901573102L,3105212523L,3149872333L};
 static final long[] G13={0xce46064cL,0x6ed3e67eL,0x0fe3b586L,0x328b694cL,0xdf7cf5a5L,0x3901fa85L,0xeaacbe81L,0x204a5b03L,0x148684f5L,0x7e203023L,0xa3440427L,0xf7af43b4L};
 static final long MIN_CAM_U=160302051L, MIN_CAM_U55=160302055L, MIN_CAM_P=160302062L, MIN_CAM_S=160302065L, MIN_GAL=110007013L;
 static final int MATCH_NONE=0, MATCH_COMPAT=1, MATCH_EXACT=2;
 static final class ApkMeta{
  final String pkg;final long versionCode;
  ApkMeta(String p,long v){pkg=p;versionCode=v;}
 }
 private static int u16(byte[] d,int off){return (d[off]&0xff)|((d[off+1]&0xff)<<8);}
 private static int u32(byte[] d,int off){return (d[off]&0xff)|((d[off+1]&0xff)<<8)|((d[off+2]&0xff)<<16)|((d[off+3]&0xff)<<24);}
 static ApkMeta readApkMeta(String path){
  if(path==null)return null;
  try(ZipFile z=new ZipFile(path)){
   ZipEntry e=z.getEntry("AndroidManifest.xml");
   if(e==null)return null;
   byte[] d;
   try(java.io.InputStream in=z.getInputStream(e)){
    java.io.ByteArrayOutputStream baos=new java.io.ByteArrayOutputStream();
    byte[] buf=new byte[4096];int r;
    while((r=in.read(buf))>0)baos.write(buf,0,r);
    d=baos.toByteArray();
   }
   int pos=8;
   String[] strings=null;
   int vcIdx=-1,vcmIdx=-1,pkgNameIdx=-1;
   int vc=-1,vcm=0;String pkg=null;
   while(pos+8<=d.length){
    int ctype=u16(d,pos),hsz=u16(d,pos+2),csz=u32(d,pos+4);
    if(csz<8||pos+csz>d.length)break;
    if(ctype==0x0001&&hsz>=28&&pos+28<=d.length){
     int scnt=u32(d,pos+8),flags=u32(d,pos+16),strStart=u32(d,pos+20);
     boolean utf8=(flags&0x100)!=0;
     strings=new String[scnt];
     for(int i=0;i<scnt;i++){
      int offPos=pos+hsz+i*4;
      if(offPos+4>pos+csz)break;
      int soff=pos+strStart+u32(d,offPos);
      if(soff<0||soff>=pos+csz)continue;
      if(utf8){
       soff+=(d[soff]&0x80)!=0?2:1;
       if(soff>=pos+csz)continue;
       int blen;
       if((d[soff]&0x80)!=0){
        if(soff+1>=pos+csz)continue;
        blen=((d[soff]&0x7f)<<8)|(d[soff+1]&0xff);soff+=2;
       }else{blen=d[soff]&0xff;soff+=1;}
       if(soff+blen<=pos+csz)strings[i]=new String(d,soff,blen,java.nio.charset.StandardCharsets.UTF_8);
      }else{
       if(soff+2>pos+csz)continue;
       int clen=u16(d,soff);soff+=2;
       if((clen&0x8000)!=0){
        if(soff+2>pos+csz)continue;
        clen=((clen&0x7fff)<<16)|u16(d,soff);soff+=2;
       }
       int blen=clen*2;
       if(soff+blen<=pos+csz)strings[i]=new String(d,soff,blen,java.nio.charset.StandardCharsets.UTF_16LE);
      }
      if("package".equals(strings[i]))pkgNameIdx=i;
     }
    }else if(ctype==0x0180){
     int cnt=(csz-hsz)/4;
     for(int i=0;i<cnt;i++){
      int rid=u32(d,pos+hsz+i*4);
      if(rid==0x0101021b)vcIdx=i;
      else if(rid==0x01010576)vcmIdx=i;
     }
    }else if(ctype==0x0102&&pos+hsz+14<=pos+csz){
     int attrStart=u16(d,pos+hsz+8),attrSize=u16(d,pos+hsz+10),attrCnt=u16(d,pos+hsz+12);
     int base=pos+hsz+attrStart;
     for(int i=0;i<attrCnt;i++){
      int off=base+i*attrSize;
      if(off+20>pos+csz)break;
      int ns=u32(d,off),name=u32(d,off+4),raw=u32(d,off+8),data=u32(d,off+16);
      if(name==vcIdx)vc=data;
      else if(name==vcmIdx)vcm=data;
      else if(ns==-1&&name==pkgNameIdx&&strings!=null&&raw>=0&&raw<strings.length)pkg=strings[raw];
     }
     break;
    }
    pos+=csz;
   }
   if(vc<0||pkg==null)return null;
   return new ApkMeta(pkg,(((long)vcm)<<32)|(vc&0xffffffffL));
  }catch(Exception e){return null;}
 }
 static long minVersionCode(String device,String pkg){
  if(DEV_U.equals(device)&&CAM.equals(pkg))return MIN_CAM_U;
  if(DEV_P.equals(device)&&CAM.equals(pkg))return MIN_CAM_P;
  if(DEV_S.equals(device)&&CAM.equals(pkg))return MIN_CAM_S;
  if(isSupportedDevice(device)&&GAL.equals(pkg))return MIN_GAL;
  return -1L;
 }
 private static boolean matchesCrcs(String path,long[] wanted){
  try(ZipFile z=new ZipFile(path)){
   int count=0;
   for(Enumeration<? extends ZipEntry> i=z.entries();i.hasMoreElements();)
    if(i.nextElement().getName().matches("classes[0-9]*\\.dex"))count++;
   if(count!=wanted.length)return false;
   for(int k=0;k<wanted.length;k++){
    ZipEntry e=z.getEntry("classes"+(k==0?"":String.valueOf(k+1))+".dex");
    if(e==null||e.getCrc()!=wanted[k])return false;
   }
   return true;
  }catch(Exception e){return false;}
 }
 static String normalizeDevicePref(String v){
  if(DEV_U.equals(v))return DEV_U;
  if(DEV_P.equals(v))return DEV_P;
  if(DEV_S.equals(v))return DEV_S;
  return DEV_AUTO;
 }
 static String effectiveDevice(String actual,String pref){
  String p=normalizeDevicePref(pref);
  return DEV_AUTO.equals(p)?actual:p;
 }
 static boolean isSupportedDevice(String device){
  return DEV_U.equals(device)||DEV_P.equals(device)||DEV_S.equals(device);
 }
 static String deviceLabel(String device){
  if(DEV_U.equals(device))return "vivo X300 Ultra (PD2547)";
  if(DEV_P.equals(device))return "vivo X300 Pro (PD2502)";
  if(DEV_S.equals(device))return "vivo X300 (PD2509)";
  return device==null?"未知设备":device;
 }
 static int cameraVersion(String path){
  if(matchesCrcs(path,C))return 51;
  if(matchesCrcs(path,C55))return 55;
  if(matchesCrcs(path,C62))return 62;
  if(matchesCrcs(path,C65))return 65;
  return 0;
 }
 static int cameraVersion(String device,String path){
  if(DEV_U.equals(device)){
   if(matchesCrcs(path,C))return 51;
   if(matchesCrcs(path,C55))return 55;
   ApkMeta meta=readApkMeta(path);
   if(meta==null||!CAM.equals(meta.pkg))return 0;
   return meta.versionCode>=MIN_CAM_U55?55:(meta.versionCode>=MIN_CAM_U?51:0);
  }
  if(DEV_P.equals(device)){
   if(matchesCrcs(path,C62))return 62;
   if(matchesCrcs(path,C65))return 65;
   ApkMeta meta=readApkMeta(path);
   if(meta==null||!CAM.equals(meta.pkg))return 0;
   return meta.versionCode>=MIN_CAM_S?65:(meta.versionCode>=MIN_CAM_P?62:0);
  }
  if(DEV_S.equals(device)){
   if(matchesCrcs(path,C65))return 65;
   ApkMeta meta=readApkMeta(path);
   if(meta==null||!CAM.equals(meta.pkg))return 0;
   return meta.versionCode>=MIN_CAM_S?65:0;
  }
  return 0;
 }
 static boolean matchesGalleryExact(String path){
  return matchesCrcs(path,G)||matchesCrcs(path,G13);
 }
 static boolean matchesExact(String device,String pkg,String path){
  if(DEV_U.equals(device)){
   if(CAM.equals(pkg)){int v=cameraVersion(path);return v==51||v==55;}
   if(GAL.equals(pkg))return matchesGalleryExact(path);
   return false;
  }
  if(DEV_P.equals(device)){
   if(CAM.equals(pkg)){int v=cameraVersion(path);return v==62||v==65;}
   if(GAL.equals(pkg))return matchesGalleryExact(path);
   return false;
  }
  if(DEV_S.equals(device)){
   if(CAM.equals(pkg))return cameraVersion(path)==65;
   if(GAL.equals(pkg))return matchesGalleryExact(path);
   return false;
  }
  return false;
 }
 static int matchLevel(String device,String pkg,String path){
  if(!isSupportedDevice(device)||path==null)return MATCH_NONE;

  long minVc=minVersionCode(device,pkg);
  if(minVc<0)return MATCH_NONE;
  ApkMeta meta=readApkMeta(path);
  if(meta==null||!pkg.equals(meta.pkg)||meta.versionCode<minVc)return MATCH_NONE;
  return matchesExact(device,pkg,path)?MATCH_EXACT:MATCH_COMPAT;
 }
 static boolean matches(String device,String pkg,String path){
  return eligible(matchLevel(device,pkg,path));
 }
 static boolean eligible(int level){return level==MATCH_EXACT||level==MATCH_COMPAT;}
 static int allowedFor(int g,boolean gs,int c,boolean cs){
  return (eligible(g)&&gs?3:0)|(eligible(c)&&cs?44:0)|16;
 }
 static int bits(String s){return s!=null&&s.matches("[01]{5,6}")?Integer.parseInt(s,2):0;}
 static final String SILVER="humanity_gelatin_silver";
 static final List<String> BASIC=Collections.unmodifiableList(Arrays.asList("warm_light","cold_shadow","sunny","classicmovie","modern","muted","vibrant"));
 static final List<String> STYLE_SYNTH=Collections.unmodifiableList(Arrays.asList("classicmovie","modern","muted","vibrant"));
 static final List<String> HUMANITIES_BASIC=Collections.unmodifiableList(Arrays.asList("warm_light","cold_shadow","sunny","classicmovie","modern","muted","vibrant",SILVER));
 static final List<String> OTA55_MISSING=Collections.unmodifiableList(Arrays.asList("sunny","classicmovie","modern","muted","vibrant"));
 static boolean isTrackedStyle(Object id){return BASIC.contains(id)||SILVER.equals(id);}
 static boolean isOta55Injected(Object id){return OTA55_MISSING.contains(id);}
 static boolean photoMode(String mode){return "photo".equals(mode)||"humanities".equals(mode);}
 static boolean styleMode(String mode){return "portrait".equals(mode)||"scenery".equals(mode);}
 static boolean isStyleSynth(Object id){return STYLE_SYNTH.contains(id);}
 static String styleSynthAsset(String id){
  if("classicmovie".equals(id))return "newfilter/new_filter_classicmovie.png";
  if("modern".equals(id))return "newfilter/filter_modern.png";
  if("muted".equals(id))return "newfilter/filter_muted.png";
  if("vibrant".equals(id))return "newfilter/filter_vibrant.png";
  return null;
 }
 static boolean signinExtraMode(Object mode){
  return "scenery".equals(mode)||"humanities".equals(mode);
 }
 static int captureStyleValue(String mode,String id){
  return "scenery".equals(mode)&&"sunny".equals(id)?235:styleSynthFilterValue(id);
 }
 static int styleSynthFilterValue(String id){
  if("classicmovie".equals(id))return 159;
  if("vibrant".equals(id))return 200;
  if("muted".equals(id))return 201;
  if("modern".equals(id))return 202;
  return -1;
 }
 static int levelOrDefault(int value,int fallback){
  return Math.min(100,value<0?fallback:value);
 }
 static int styleSynthDefaultLevel(String id){
  return "classicmovie".equals(id)?80:(isStyleSynth(id)?100:-1);
 }
 static int styleSynthInitialLevel(int current,String id){
  int def=styleSynthDefaultLevel(id);
  if(def<0)return current;
  return current<=0?def:Math.min(100,current);
 }
 static boolean basicAfterDivider(List<?> list,int divider){
  return divider>=0&&(list.indexOf("stylecolor_vivid")>divider||list.indexOf("stylecolor_film")>divider);
 }
 static List<?> inject(String mode,List<?> orig){
  if(!photoMode(mode)||orig==null||orig.isEmpty()||orig.indexOf("divider")==0)return orig;
  for(Object o:orig)if(!(o instanceof String))return orig;
  List<String> target="humanities".equals(mode)?HUMANITIES_BASIC:BASIC;
  List<String> missing=new ArrayList<>();
  for(String id:target)if(!orig.contains(id))missing.add(id);
  if(missing.isEmpty())return orig;
  List<Object> out=new ArrayList<>(orig);
  int pos=out.indexOf("divider");
  if("humanities".equals(mode)&&basicAfterDivider(out,pos)){
   int add=out.indexOf("add");
   int insertAt=add>pos?add:out.size();
   out.addAll(insertAt,missing);
  }else if(pos>=0){
   out.addAll(pos,missing);
  }else{
   int add=out.indexOf("add");
   out.addAll(add>=0?add:out.size(),missing);
  }
  return out;
 }
 static List<?> injectStyle(String mode,List<?> orig){
  if(!styleMode(mode)||orig==null||orig.isEmpty()||orig.indexOf("divider")==0)return orig;
  for(Object o:orig)if(!(o instanceof String))return orig;
  List<String> missing=new ArrayList<>();
  for(String id:BASIC)if(!orig.contains(id))missing.add(id);
  if(missing.isEmpty())return orig;
  ArrayList<Object> out=new ArrayList<>(orig);
  int pos=out.indexOf("divider");
  if(basicAfterDivider(out,pos)){
   int add=out.indexOf("add");
   int insertAt=add>pos?add:out.size();
   out.addAll(insertAt,missing);
  }else if(pos>=0){
   out.addAll(pos,missing);
  }else{
   int add=out.indexOf("add");
   out.addAll(add>=0?add:out.size(),missing);
  }
  return out;
 }
 static List<?> withStyleBasicCategory(List<?> orig){
  if(orig==null)return null;
  boolean all=true;
  for(String id:BASIC)if(!orig.contains(id)){all=false;break;}
  if(all)return orig;
  ArrayList<Object> out=new ArrayList<>(orig);
  for(String id:BASIC)if(!out.contains(id))out.add(id);
  return out;
 }
 static List<?> withBasicCategory(List<?> orig){
  if(orig==null)return null;
  boolean all=true;
  for(String id:HUMANITIES_BASIC)if(!orig.contains(id)){all=false;break;}
  if(all)return orig;
  List<Object> out=new ArrayList<>(orig);
  for(String id:HUMANITIES_BASIC)if(!out.contains(id))out.add(id);
  return out;
 }
 static int config(String current,String old){return current==null?(bits(old)&~4):bits(current);}
 static int configV2(String v2,String photoV1,String oldV1){
  if(v2!=null)return bits(v2);
  int b=config(photoV1,oldV1);
  return (b&4)!=0?(b|32):b;
 }
}
