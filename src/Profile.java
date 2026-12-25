package cn.pd2547.x500;
import java.util.zip.*;
import java.util.*;
final class Profile {
 static final String MOD="cn.pd2547.x500", CAM="com.android.camera", GAL="com.vivo.gallery", FILE="controls", KEY="v1", KEY_V2="v2";
 static final long[] C={4161218854L,2375855865L,2318157693L,3112353714L,2320983048L,2856117326L,2332495833L,4019188907L};
 static final long[] C55={51090630L,4276343913L,1017728974L,3453992163L,2461651546L,59850654L,74246937L,2301112495L};
 static final long[] G={2182124895L,1419370822L,2073761775L,3700808814L,4228217956L,3476032701L,1487641759L,3750819625L,3081874910L,2901573102L,3105212523L,3149872333L};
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
 static int cameraVersion(String path){
  if(matchesCrcs(path,C))return 51;
  if(matchesCrcs(path,C55))return 55;
  return 0;
 }
 static boolean matches(String device,String pkg,String path) {
  if(!"PD2547".equals(device))return false;
  if(CAM.equals(pkg))return cameraVersion(path)!=0;
  if(GAL.equals(pkg))return matchesCrcs(path,G);
  return false;
 }
 static int bits(String s){return s!=null&&s.matches("[01]{5,6}")?Integer.parseInt(s,2):0;}
 static final String SILVER="humanity_gelatin_silver";
 static final List<String> BASIC=Collections.unmodifiableList(Arrays.asList("warm_light","cold_shadow","sunny","classicmovie","modern","muted","vibrant"));
 static final List<String> HUMANITIES_BASIC=Collections.unmodifiableList(Arrays.asList("warm_light","cold_shadow","sunny","classicmovie","modern","muted","vibrant",SILVER));
 static final List<String> OTA55_MISSING=Collections.unmodifiableList(Arrays.asList("sunny","classicmovie","modern","muted","vibrant"));
 static boolean isTrackedStyle(Object id){return BASIC.contains(id)||SILVER.equals(id);}
 static boolean isOta55Injected(Object id){return OTA55_MISSING.contains(id);}
 static boolean photoMode(String mode){return "photo".equals(mode)||"humanities".equals(mode);}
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
