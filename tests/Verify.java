package cn.pd2547.x500;
import static cn.pd2547.x500.Profile.*;
import java.util.zip.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
public class Verify {
 static int n;
 static void test(boolean v,String name){
  if(!v)throw new AssertionError(name);
  n++;
 }
 public static void main(String[] args)throws Exception{
  String dev="PD2547";
  boolean cam55Mode=args.length>=4&&"--cam55".equals(args[0]);
  String refCam=cam55Mode?args[1]:args[0];
  String refGal=cam55Mode?args[2]:args[1];
  String modApk=cam55Mode?args[3]:(args.length>=3?args[2]:null);
  if(cam55Mode){
   test(matches(dev,CAM,refCam),"stock "+CAM);
   test(matchLevel(dev,CAM,refCam)==MATCH_EXACT,"stock exact "+CAM);
   test(cameraVersion(refCam)==55,"cam55 version");
   test("com.android.camera.module.photobase.l1".equals(DexLocator.locate(refCam,new String[]{"WMMetaBundleUtil.java"}).get("WMMetaBundleUtil.java")),"cam55 final watermark gate");
   test("li.d1".equals(DexLocator.locate(refCam,new String[]{"WMMetaBundleUIUtil.java"}).get("WMMetaBundleUIUtil.java")),"cam55 signin metadata class");
   test(!matches("PD9999",CAM,refCam),"wrong device cam55");
   test(!matches(dev,CAM,refGal),"wrong package cam55");
   test(!matches(dev,GAL,refCam),"wrong package gal55");
   for(int d=0;d<C55.length;d++){
    C55[d]^=1;
    try{
     test(!matchesExact(dev,CAM,refCam),"cam55 wrong crc exact "+d);
     test(matchLevel(dev,CAM,refCam)==MATCH_COMPAT,"cam55 wrong crc compat "+d);
    }finally{C55[d]^=1;}
   }
   test(matches(dev,GAL,refGal),"stock "+GAL);
   test(matchLevel(dev,GAL,refGal)==MATCH_EXACT,"stock exact "+GAL);
   test(!matches("PD9999",GAL,refGal),"wrong device "+GAL);
   for(int d=0;d<G.length;d++){
    G[d]^=1;
    try{
     test(matches(dev,GAL,refGal),"gallery compatible "+d);
     test(!matchesExact(dev,GAL,refGal),"wrong gal crc exact "+d);
     test(matchLevel(dev,GAL,refGal)==MATCH_COMPAT,"wrong gal crc compat "+d);
    }finally{G[d]^=1;}
   }
   try(ZipFile z55=new ZipFile(refCam)){
    for(int id:new int[]{200,201,202,235}){
     ZipEntry e=z55.getEntry("assets/"+LutMath.assetForFilter(id,55));
     test(e!=null,"cam55 apk lut exists "+id);
     try(InputStream in=z55.getInputStream(e)){
      BufferedImage img=ImageIO.read(in);
      test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"cam55 apk lut dims "+id);
     }
    }
   }
   verifyDexMap("u55",refCam,false);
  }else{
   for(int i=0;i<2;i++){
    String pkg=i==0?CAM:GAL;
    test(matches(dev,pkg,args[i]),"stock "+pkg);
    test(matchLevel(dev,pkg,args[i])==MATCH_EXACT,"stock exact "+pkg);
    test(!matches("PD9999",pkg,args[i]),"wrong device");
    test(!matches(dev,pkg,args[1-i]),"wrong package");
    long[] a=i==0?C:G;
    for(int d=0;d<a.length;d++){
     a[d]^=1;
     try{
      test(matches(dev,pkg,args[i]),"app compatible "+d);
      test(!matchesExact(dev,pkg,args[i]),"wrong crc exact "+d);
      test(matchLevel(dev,pkg,args[i])==MATCH_COMPAT,"wrong crc compat "+d);
     }finally{a[d]^=1;}
    }
   }
  }
  test(!matches(dev,CAM,"no-apk"),"missing");
  test(!matches(dev,"other",refCam),"unrelated");
  for(String s:new String[]{null,"","100","22222","1111111"," 1000","00000","000000"})test(bits(s)==0,"invalid");
  for(int i=0;i<32;i++)test(bits(Integer.toBinaryString(32+i).substring(1))==i,"bits5");
  for(int i=0;i<64;i++)test(bits(Integer.toBinaryString(64+i).substring(1))==i,"bits6");
  test(config(null,"10111")==19,"old video bit ignored");
  test(config("10111","00000")==23,"explicit photo");
  test(configV2(null,"10111","00000")==55,"v2 migrates video on");
  test(configV2("010111","10111","00000")==23,"v2 explicit video off");
  test(configV2("000000","10111","00000")==0,"v2 explicit all off");
  test(configV2(null,"00000","10111")==0,"v2 keeps photo off when only old video set");
  test(!photoMode("video")&&!photoMode("portrait")&&photoMode("photo")&&photoMode("humanities"),"scope");
  java.util.List<String> stock=java.util.Arrays.asList("none","stylecolor_film","divider","modern","other");
  java.util.List<?> items=inject("photo",stock);
  test(items.indexOf("divider")==8&&items.size()==11,"photo positions");
  test(items.indexOf("modern")==9,"photo preserves native modern");
  test(!items.contains(SILVER),"photo excludes silver");
  for(String id:BASIC)test(items.indexOf(id)==items.lastIndexOf(id)&&items.contains(id),id);
  test(inject("photo",items)==items&&stock.size()==5,"photo stable no mutation");
  java.util.List<?> photoSingle=inject("photo",stock.subList(0,2));
  test(photoSingle.size()==9&&!photoSingle.contains(SILVER),"photo single section");

  java.util.List<?> hItems=inject("humanities",stock);
  test(hItems.indexOf("divider")==9&&hItems.size()==12,"humanities positions");
  test(hItems.indexOf("modern")==10,"humanities preserves native modern");
  for(String id:HUMANITIES_BASIC)test(hItems.indexOf(id)>=0&&hItems.indexOf(id)==hItems.lastIndexOf(id),"h "+id);
  test(inject("humanities",hItems)==hItems&&stock.size()==5,"humanities stable no mutation");

  java.util.List<?> hSingle=inject("humanities",stock.subList(0,2));
  test(hSingle.size()==10&&hSingle.indexOf(SILVER)==9,"humanities single section");

  java.util.List<String> silverAfter=java.util.Arrays.asList("none","divider",SILVER,"other");
  java.util.List<?> hMoved=inject("humanities",silverAfter);
  test(hMoved.indexOf("divider")==8&&hMoved.indexOf(SILVER)==9&&hMoved.indexOf(SILVER)==hMoved.lastIndexOf(SILVER)&&hMoved.size()==11,"humanities preserves silver after divider");

  java.util.List<String> silverBefore=java.util.Arrays.asList("none",SILVER,"divider","other");
  java.util.List<?> hKept=inject("humanities",silverBefore);
  test(hKept.indexOf("divider")==9&&hKept.indexOf(SILVER)==1&&hKept.indexOf(SILVER)==hKept.lastIndexOf(SILVER)&&hKept.size()==11,"humanities preserves silver before divider");

  java.util.List<String> pd2547Hum=java.util.Arrays.asList("humanity_life","humanity_portrait","humanity_street","divider","stylecolor_vivid","stylecolor_film");
  java.util.List<?> humAfter=inject("humanities",pd2547Hum);
  test(humAfter.indexOf("divider")==3&&humAfter.size()==14,"pd2547 humanities after divider");
  for(String id:HUMANITIES_BASIC)test(humAfter.indexOf(id)>3&&humAfter.indexOf(id)==humAfter.lastIndexOf(id),"humAfter "+id);
  test(inject("humanities",humAfter)==humAfter&&pd2547Hum.size()==6,"pd2547 humanities stable no mutation");

  java.util.List<String> pd2547HumAdd=java.util.Arrays.asList("humanity_life","humanity_portrait","divider","stylecolor_vivid","add");
  java.util.List<?> humAdd=inject("humanities",pd2547HumAdd);
  test(humAdd.indexOf("divider")==2&&humAdd.indexOf("add")==humAdd.size()-1,"pd2547 humanities before add");
  for(String id:HUMANITIES_BASIC)test(humAdd.indexOf(id)>2&&humAdd.indexOf(id)<humAdd.indexOf("add")&&humAdd.indexOf(id)==humAdd.lastIndexOf(id),"humAdd "+id);

  java.util.List<String> humSilverBeforeDiv=java.util.Arrays.asList("humanity_life",SILVER,"divider","stylecolor_vivid");
  java.util.List<?> humKeptBefore=inject("humanities",humSilverBeforeDiv);
  test(humKeptBefore.indexOf("divider")==2&&humKeptBefore.indexOf(SILVER)==1&&humKeptBefore.indexOf(SILVER)==humKeptBefore.lastIndexOf(SILVER)&&humKeptBefore.size()==11,"hum preserves silver before divider");

  java.util.List<String> ota55Photo=java.util.Arrays.asList("stylecolor_vivid","warm_light","cold_shadow","ricoh_gr","ricoh_positive","cold_white","humanities_fuji_nc","positive","stylecolor_new_zeiss_nature","stylecolor_film","stylecolor_humanities_black_and_white");
  java.util.List<?> ota55PhotoOut=inject("photo",ota55Photo);
  test(ota55PhotoOut.size()==16&&ota55PhotoOut.indexOf("warm_light")==1&&ota55PhotoOut.indexOf("cold_shadow")==2,"ota55 photo keeps native warm/cold");
  for(String id:OTA55_MISSING)test(ota55PhotoOut.indexOf(id)>=11&&ota55PhotoOut.indexOf(id)==ota55PhotoOut.lastIndexOf(id),"ota55 photo "+id);
  test(inject("photo",ota55PhotoOut)==ota55PhotoOut,"ota55 photo idempotent");
  java.util.List<String> ota55PhotoAdd=new ArrayList<>(ota55Photo);ota55PhotoAdd.add("add");
  java.util.List<?> ota55PhotoAddOut=inject("photo",ota55PhotoAdd);
  test(ota55PhotoAddOut.size()==17&&ota55PhotoAddOut.indexOf("add")==16,"ota55 photo inserts before add");

  java.util.List<String> ota55Hum=java.util.Arrays.asList(SILVER,"humanity_life","humanity_portrait","humanity_street","divider","stylecolor_vivid","warm_light","cold_shadow","ricoh_gr","ricoh_positive","cold_white","humanities_fuji_nc","positive","stylecolor_new_zeiss_nature","stylecolor_film","stylecolor_humanities_black_and_white");
  java.util.List<?> ota55HumOut=inject("humanities",ota55Hum);
  test(ota55HumOut.size()==21&&ota55HumOut.indexOf(SILVER)==0&&ota55HumOut.indexOf("warm_light")==6&&ota55HumOut.indexOf("cold_shadow")==7&&ota55HumOut.indexOf("divider")==4,"ota55 hum keeps native positions");
  for(String id:OTA55_MISSING)test(ota55HumOut.indexOf(id)>=16&&ota55HumOut.indexOf(id)==ota55HumOut.lastIndexOf(id),"ota55 hum "+id);
  test(inject("humanities",ota55HumOut)==ota55HumOut,"ota55 hum idempotent");

  java.util.List<String> catOrig=java.util.Arrays.asList("stylecolor_vivid","stylecolor_film");
  java.util.List<?> catNext=withBasicCategory(catOrig);
  test(catNext!=catOrig&&catOrig.size()==2&&catNext.size()==10,"withBasicCategory no mutation");
  for(String id:HUMANITIES_BASIC)test(catNext.contains(id),"cat "+id);
  test(withBasicCategory(catNext)==catNext,"withBasicCategory idempotent");
  test(withBasicCategory(null)==null,"withBasicCategory null");

  java.util.List<String> dividerFirst=java.util.Arrays.asList("divider","other");
  test(inject("humanities",dividerFirst)==dividerFirst,"divider first");
  test(inject("video",stock)==stock&&inject("portrait",stock)==stock&&inject(null,stock)==stock,"non-photo mode");
  test(styleMode("portrait")&&styleMode("scenery")&&!styleMode("photo")&&!styleMode("humanities")&&!styleMode("video")&&!styleMode(null),"styleMode");
  for(String id:STYLE_SYNTH)test(isStyleSynth(id),"isStyleSynth "+id);
  test(captureStyleValue("scenery","sunny")==235,"scenery sunny capture");
  for(String mode:new String[]{"photo","portrait","humanities","video"})
   test(captureStyleValue(mode,"sunny")==-1,"leave native sunny "+mode);
  test(signinExtraMode("scenery")&&signinExtraMode("humanities")&&!signinExtraMode("video")&&!signinExtraMode(null),"signin mode scope");
  test(!isStyleSynth("warm_light")&&!isStyleSynth("cold_shadow")&&!isStyleSynth("sunny")&&!isStyleSynth(SILVER)&&!isStyleSynth(null),"not styleSynth");
  test("newfilter/new_filter_classicmovie.png".equals(styleSynthAsset("classicmovie")),"synth asset classic");
  test("newfilter/filter_modern.png".equals(styleSynthAsset("modern")),"synth asset modern");
  test("newfilter/filter_muted.png".equals(styleSynthAsset("muted")),"synth asset muted");
  test("newfilter/filter_vibrant.png".equals(styleSynthAsset("vibrant")),"synth asset vibrant");
  test(styleSynthAsset("warm_light")==null&&styleSynthAsset(null)==null,"synth asset null");
  test(styleSynthFilterValue("classicmovie")==159&&styleSynthFilterValue("vibrant")==200&&styleSynthFilterValue("muted")==201&&styleSynthFilterValue("modern")==202&&styleSynthFilterValue("sunny")==-1,"synth filter val");
  test(styleSynthDefaultLevel("classicmovie")==80&&styleSynthDefaultLevel("modern")==100&&styleSynthDefaultLevel("muted")==100&&styleSynthDefaultLevel("vibrant")==100&&styleSynthDefaultLevel("sunny")==-1,"synth default level");
  test(styleSynthInitialLevel(0,"classicmovie")==80,"synth init 0 classic");
  test(styleSynthInitialLevel(-1,"classicmovie")==80,"synth init -1 classic");
  test(styleSynthInitialLevel(0,"modern")==100,"synth init 0 modern");
  test(styleSynthInitialLevel(0,"muted")==100,"synth init 0 muted");
  test(styleSynthInitialLevel(0,"vibrant")==100,"synth init 0 vibrant");
  test(styleSynthInitialLevel(65,"vibrant")==65,"synth init keeps 65");
  test(styleSynthInitialLevel(120,"modern")==100,"synth init clamps 120");
  test(styleSynthInitialLevel(0,"sunny")==0,"synth init ignores sunny");
  test(styleSynthInitialLevel(0,null)==0,"synth init ignores null");

  java.util.List<String> sceneryAfter=java.util.Arrays.asList("scenery_soft","scenery_atmosphere","divider","stylecolor_vivid","warm_light","cold_shadow","add");
  java.util.List<?> sceneryOut=injectStyle("scenery",sceneryAfter);
  test(sceneryOut instanceof ArrayList&&sceneryOut.size()==12&&sceneryOut.indexOf("divider")==2&&sceneryOut.indexOf("add")==11,"scenery after divider before add");
  test(!sceneryOut.contains(SILVER)&&sceneryOut.indexOf("warm_light")==4&&sceneryOut.indexOf("cold_shadow")==5,"scenery keeps native and excludes silver");
  for(String id:BASIC)test(sceneryOut.indexOf(id)>2&&sceneryOut.indexOf(id)<11&&sceneryOut.indexOf(id)==sceneryOut.lastIndexOf(id),"scenery "+id);
  test(injectStyle("scenery",sceneryOut)==sceneryOut&&sceneryAfter.size()==7,"scenery idempotent no mutation");

  java.util.List<String> portraitBefore=java.util.Arrays.asList("none","stylecolor_vivid","divider","portrait_shadow");
  java.util.List<?> portraitOut=injectStyle("portrait",portraitBefore);
  test(portraitOut instanceof ArrayList&&portraitOut.size()==11&&portraitOut.indexOf("divider")==9&&!portraitOut.contains(SILVER),"portrait before divider");
  for(String id:BASIC)test(portraitOut.indexOf(id)>=2&&portraitOut.indexOf(id)<9&&portraitOut.indexOf(id)==portraitOut.lastIndexOf(id),"portrait "+id);
  test(injectStyle("portrait",portraitOut)==portraitOut&&portraitBefore.size()==4,"portrait idempotent no mutation");

  java.util.List<String> styleNoDivAdd=java.util.Arrays.asList("scenery_soft","add");
  java.util.List<?> styleNoDivAddOut=injectStyle("scenery",styleNoDivAdd);
  test(styleNoDivAddOut.size()==9&&styleNoDivAddOut.indexOf("add")==8&&!styleNoDivAddOut.contains(SILVER),"style no div with add");
  java.util.List<String> styleNoDiv=java.util.Arrays.asList("scenery_soft");
  java.util.List<?> styleNoDivOut=injectStyle("portrait",styleNoDiv);
  test(styleNoDivOut.size()==8&&!styleNoDivOut.contains(SILVER),"style no div");
  test(injectStyle("photo",sceneryAfter)==sceneryAfter&&injectStyle("video",sceneryAfter)==sceneryAfter&&injectStyle(null,sceneryAfter)==sceneryAfter,"style guard mode");
  java.util.List<?> styleTyped=java.util.Arrays.asList("none",17);
  test(injectStyle("scenery",null)==null&&injectStyle("portrait",Collections.emptyList()).isEmpty()&&injectStyle("scenery",dividerFirst)==dividerFirst&&injectStyle("portrait",styleTyped)==styleTyped,"style guard list");

  java.util.List<String> styleCatOrig=java.util.Arrays.asList("stylecolor_vivid","stylecolor_film");
  java.util.List<?> styleCatNext=withStyleBasicCategory(styleCatOrig);
  test(styleCatNext!=styleCatOrig&&styleCatOrig.size()==2&&styleCatNext.size()==9&&!styleCatNext.contains(SILVER),"withStyleBasicCategory no mutation");
  for(String id:BASIC)test(styleCatNext.contains(id),"styleCat "+id);
  test(withStyleBasicCategory(styleCatNext)==styleCatNext&&withStyleBasicCategory(null)==null,"withStyleBasicCategory idempotent/null");
  verifyStyleAssets(cam55Mode?"cam55":"cam51",refCam);
  test(inject("humanities",null)==null,"null list");
  test(inject("photo",java.util.Collections.emptyList()).isEmpty(),"photo empty");
  test(inject("humanities",java.util.Collections.emptyList()).isEmpty(),"humanities empty");
  java.util.List<?> typed=java.util.Arrays.asList("none",17);
  test(inject("photo",typed)==typed&&inject("humanities",typed)==typed,"typed");
  for(String id:BASIC)test(isTrackedStyle(id),"tracked "+id);
  test(isTrackedStyle(SILVER)&&!isTrackedStyle("other")&&!isTrackedStyle(null),"tracked silver");
  if(!cam55Mode)test(cameraVersion(refCam)==51,"cam51 version");
  test(DEV_AUTO.equals(normalizeDevicePref(null))&&DEV_AUTO.equals(normalizeDevicePref(""))&&DEV_AUTO.equals(normalizeDevicePref("PD9999")),"norm dev invalid");
  test(DEV_U.equals(normalizeDevicePref("PD2547"))&&DEV_P.equals(normalizeDevicePref("PD2502"))&&DEV_S.equals(normalizeDevicePref("PD2509")),"norm dev valid");
  test("PD2547".equals(effectiveDevice("PD2547","auto"))&&"PD2502".equals(effectiveDevice("PD2547","PD2502"))&&"PD2547".equals(effectiveDevice("PD9999","PD2547"))&&"PD2509".equals(effectiveDevice("PD9999","PD2509")),"effective device");
  test(isSupportedDevice("PD2547")&&isSupportedDevice("PD2502")&&isSupportedDevice("PD2509")&&!isSupportedDevice("PD9999")&&!isSupportedDevice(null),"supported device");
  test(deviceLabel("PD2547").contains("Ultra")&&deviceLabel("PD2502").contains("Pro")&&deviceLabel("PD2509").contains("X300")&&"PD9999".equals(deviceLabel("PD9999")),"device label");

  java.util.List<String> proPhoto=java.util.Arrays.asList("marca","yogurt","stylecolor_humanities_black_and_white","stylecolor_film","stylecolor_vivid","humanities_fuji_nc","positive","clear_blue","ricoh_gr","ricoh_positive","cold_white","divider","grapefruit","nightwind");
  java.util.List<?> proPhotoOut=inject("photo",proPhoto);
  test(proPhotoOut.size()==21&&proPhotoOut.indexOf("divider")==18,"pro photo size/divider");
  for(String id:BASIC)test(proPhotoOut.indexOf(id)>=11&&proPhotoOut.indexOf(id)<18&&proPhotoOut.indexOf(id)==proPhotoOut.lastIndexOf(id),"pro photo "+id);
  test(inject("photo",proPhotoOut)==proPhotoOut,"pro photo idempotent");

  java.util.List<String> proHum=java.util.Arrays.asList("humanity_portrait","humanity_life","stylecolor_humanities_black_and_white","stylecolor_film","stylecolor_vivid","stylecolor_nature","humanities_fuji_nc","positive","clear_blue","ricoh_gr","ricoh_positive","cold_white","divider","humanity_street");
  java.util.List<?> proHumOut=inject("humanities",proHum);
  test(proHumOut.size()==22&&proHumOut.indexOf("divider")==20,"pro hum size/divider");
  for(String id:HUMANITIES_BASIC)test(proHumOut.indexOf(id)>=12&&proHumOut.indexOf(id)<20&&proHumOut.indexOf(id)==proHumOut.lastIndexOf(id),"pro hum "+id);
  test(inject("humanities",proHumOut)==proHumOut,"pro hum idempotent");

  if(!cam55Mode&&args.length>=4){
   test(matches(dev,CAM,args[3]),"cam55 matches");
   test(matchLevel(dev,CAM,args[3])==MATCH_EXACT,"cam55 exact");
   test(cameraVersion(args[3])==55,"cam55 version");
   test(!matches("PD9999",CAM,args[3]),"cam55 wrong device");
   test(!matches(dev,GAL,args[3]),"cam55 wrong package");
   for(int d=0;d<C55.length;d++){
    C55[d]^=1;
    try{
     test(!matchesExact(dev,CAM,args[3]),"cam55 wrong crc exact "+d);
     test(matchLevel(dev,CAM,args[3])==MATCH_COMPAT,"cam55 wrong crc compat "+d);
    }finally{C55[d]^=1;}
   }
   try(ZipFile z55=new ZipFile(args[3])){
    for(int id:new int[]{200,201,202,235}){
     ZipEntry e=z55.getEntry("assets/"+LutMath.assetForFilter(id,55));
     test(e!=null,"cam55 apk lut exists "+id);
     try(InputStream in=z55.getInputStream(e)){
      BufferedImage img=ImageIO.read(in);
      test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"cam55 apk lut dims "+id);
     }
    }
   }
   verifyStyleAssets("cam55",args[3]);
  }
  if(!cam55Mode&&args.length>=6){
   test(matches("PD2502",CAM,args[4]),"cam62 matches");
   test(matchLevel("PD2502",CAM,args[4])==MATCH_EXACT,"cam62 exact");
   test(cameraVersion(args[4])==62,"cam62 version");
   test(!matchesExact("PD2547",CAM,args[4]),"cam62 not exact for PD2547");
   test(matchLevel("PD2547",CAM,args[4])==MATCH_COMPAT,"cam62 compat for PD2547");
   test(cameraVersion("PD2547",args[4])==55,"cam62 PD2547 version fallback");
   test(!matches("PD2502",CAM,args[0])&&matchLevel("PD2502",CAM,args[0])==MATCH_NONE,"PD2502 rejects cam51 below baseline");
   test(!matches("PD2502",CAM,args[3])&&matchLevel("PD2502",CAM,args[3])==MATCH_NONE,"PD2502 rejects cam55 below baseline");
   test(!matches("PD9999",CAM,args[4]),"cam62 rejects PD9999");
   test(!matches("PD2502",GAL,args[4]),"cam62 wrong package");
   test(matches("PD2502",GAL,args[5])&&matchLevel("PD2502",GAL,args[5])==MATCH_EXACT,"pro gal matches");
   for(int d=0;d<C62.length;d++){
    C62[d]^=1;
    try{
     test(!matchesExact("PD2502",CAM,args[4]),"cam62 wrong crc exact "+d);
     test(matchLevel("PD2502",CAM,args[4])==MATCH_COMPAT,"cam62 wrong crc compat "+d);
    }finally{C62[d]^=1;}
   }
   verifyCompatAndDex(args[0],args[1],args[3],args[4],args[5]);
   for(int id:new int[]{200,201,202,235,5207,5219,2235})test(LutMath.assetForFilter(id,62)!=null,"cam62 lut "+id);
   for(int skip:new int[]{159,0,-1})test(LutMath.assetForFilter(skip,62)==null,"cam62 native/null "+skip);
   try(ZipFile pz=new ZipFile(args[4])){
    for(int id:new int[]{200,201,202,235,5207,5219,2235}){
     ZipEntry e=pz.getEntry("assets/"+LutMath.assetForFilter(id,62));
     test(e!=null,"pro apk lut exists "+id);
     try(InputStream in=pz.getInputStream(e)){
      BufferedImage img=ImageIO.read(in);
      test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"pro apk lut dims "+id);
     }
    }
    for(String vid:new String[]{"5207","5219"}){
     ZipEntry e=pz.getEntry("assets/"+VideoLut.basePngAsset(vid));
     test(e!=null,"pro cam base png "+vid);
     try(InputStream in=pz.getInputStream(e)){
      BufferedImage img=ImageIO.read(in);
      test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"pro cam base dims "+vid);
     }
    }
   }
   verifyStyleAssets("cam62",args[4]);
  }
  if(!cam55Mode&&args.length>=8){
   verifyStd65(args[0],args[1],args[3],args[4],args[6],args[7]);
  }
  verifyLutMath(refCam);
  verifyJpegSplice();
  verifyPhotoSafety();
  verifyMtkVideoRoute();
  verifyMtkHlgLut(!cam55Mode&&args.length>=7?args[6]:(!cam55Mode&&args.length>=5?args[4]:refCam));
  verifyMtkCubeLut();
  verifyWatermarkConfig(refCam);
  if(modApk!=null)verifyVideoLut(refCam,modApk);
  System.out.println("PASS "+n+" checks");
 }

 static void verifyMtkCubeLut()throws Exception{
  test(MtkCubeLut.parseCubeToStrip(null)==null,"cube null");
  String idCube="# identity 2x2x2\nTITLE \"id\"\nLUT_3D_SIZE 2\n\n"
    +"0 0 0\n1 0 0\n0 1 0\n1 1 0\n"
    +"0 0 1\n1 0 1\n0 1 1\n1 1 1\n";
  int[] idStrip=MtkCubeLut.parseCubeToStrip(new ByteArrayInputStream(idCube.getBytes("UTF-8")));
  test(idStrip!=null&&idStrip.length==1024*32,"cube id len");
  for(int bi=0;bi<32;bi+=15){
   for(int gi=0;gi<32;gi+=15){
    for(int ri=0;ri<32;ri+=15){
     int px=idStrip[gi*1024+bi*32+ri];
     int r=(px>>>16)&255,g=(px>>>8)&255,b=px&255;
     int er=Math.round(ri*255f/31f),eg=Math.round(gi*255f/31f),eb=Math.round(bi*255f/31f);
     test(Math.abs(r-er)<=1&&Math.abs(g-eg)<=1&&Math.abs(b-eb)<=1,"cube id rgb");
    }
   }
  }
  StringBuilder swap=new StringBuilder("LUT_3D_SIZE 3\nDOMAIN_MIN 0 0 0\nDOMAIN_MAX 1 1 1\n");
  for(int b=0;b<3;b++)for(int g=0;g<3;g++)for(int r=0;r<3;r++)
   swap.append(b/2f).append(' ').append(g/2f).append(' ').append(r/2f).append('\n');
  int[] swapStrip=MtkCubeLut.parseCubeToStrip(new ByteArrayInputStream(swap.toString().getBytes("UTF-8")));
  test(swapStrip!=null&&swapStrip.length==1024*32,"cube swap len");
  int rMax=swapStrip[0*1024+0*32+31];
  test(((rMax>>>16)&255)==0&&((rMax>>>8)&255)==0&&(rMax&255)==255,"cube swap r->b");
  int mid=swapStrip[15*1024+15*32+15];
  test(Math.abs(((mid>>>16)&255)-123)<=2&&Math.abs(((mid>>>8)&255)-123)<=2&&Math.abs((mid&255)-123)<=2,"cube swap mid");
  test(MtkCubeLut.parseCubeToStrip(new ByteArrayInputStream("LUT_3D_SIZE 1\n0 0 0\n".getBytes("UTF-8")))==null,"cube bad size 1");
  test(MtkCubeLut.parseCubeToStrip(new ByteArrayInputStream("LUT_3D_SIZE 66\n0 0 0\n".getBytes("UTF-8")))==null,"cube bad size 66");
  test(MtkCubeLut.parseCubeToStrip(new ByteArrayInputStream("LUT_3D_SIZE 2\n0 0 0\n".getBytes("UTF-8")))==null,"cube wrong count");
  String h1=MtkCubeLut.shortHash("/sdcard/a.cube|1|2");
  test(h1!=null&&h1.length()>=8&&h1.equals(MtkCubeLut.shortHash("/sdcard/a.cube|1|2")),"cube hash deterministic");
 }

 static void verifyWatermarkConfig(String camApk)throws Exception{
  test(WatermarkConfig.activeTemplates(false,4).isEmpty(),"retired bit adds nothing");
  for(int mask=0;mask<8;mask++){
   test((WatermarkConfig.parseExtMask(""+mask)&WatermarkConfig.EXT_SIGNIN_ADDRESS)==0,"legacy address off "+mask);
   test(WatermarkConfig.parseExtMask(WatermarkConfig.formatExtMask(mask|8))==((mask&3)|8),"address opt in "+mask);
  }
  test(!WatermarkConfig.fillSigninAddress(false,false,false,null),"no location by default");
  test(!WatermarkConfig.fillSigninAddress(false,false,true,"0"),"respect location off");
  test(WatermarkConfig.fillSigninAddress(true,false,false,"0"),"explicit location fallback");
  test(WatermarkConfig.fillSigninAddress(true,false,false,null),"explicit empty location");
  test(WatermarkConfig.parseExtMask(null)==0,"wm ext null");
  test(WatermarkConfig.parseExtMask("")==0,"wm ext empty");
  test(WatermarkConfig.parseExtMask("abc")==0,"wm ext bad");
  test(WatermarkConfig.parseExtMask("-1")==0,"wm ext neg");
  test(WatermarkConfig.parseExtMask("999")==3,"wm ext mask clamp");
  test(WatermarkConfig.parseExtMask(" 5 ")==1,"wm ext trim");
  test("11".equals(WatermarkConfig.formatExtMask(255)),"wm ext format clamp");
  test("".equals(WatermarkConfig.sanitizeModelText(null)),"wm model null");
  test("".equals(WatermarkConfig.sanitizeModelText("   \t\n ")),"wm model blank");
  test("vivo X300".equals(WatermarkConfig.sanitizeModelText("  vivo\t\nX300  ")),"wm model collapse");
  test("123456789012345".equals(WatermarkConfig.sanitizeModelText("123456789012345")),"wm model 15 ascii");
  test("123456789012345".equals(WatermarkConfig.sanitizeModelText("12345678901234567890")),"wm model 16+ ascii");
  String zh15="一二三四五六七八九十一二三四五";
  test(zh15.equals(WatermarkConfig.sanitizeModelText(zh15)),"wm model 15 zh");
  test(zh15.equals(WatermarkConfig.sanitizeModelText(zh15+"六七")),"wm model 16+ zh");
  String emoji14="12345678901234";
  String emojiStr=emoji14+"\uD83D\uDCF7X";
  String sanitizedEmoji=WatermarkConfig.sanitizeModelText(emojiStr);
  test(sanitizedEmoji.codePointCount(0,sanitizedEmoji.length())==15&&sanitizedEmoji.equals(emoji14+"\uD83D\uDCF7"),"wm model emoji intact");
  test(WatermarkConfig.activeTemplates(false,0).isEmpty(),"wm active none");
  test(WatermarkConfig.activeTemplates(true,0).equals(Collections.singletonList(WatermarkConfig.GEO)),"wm active geo");
  test(WatermarkConfig.activeTemplates(true,WatermarkConfig.EXT_WM_COMMON).size()==9,"wm active geo+common");
  List<String> all=WatermarkConfig.activeTemplates(true,WatermarkConfig.EXT_ALL);
  test(all.size()==14,"wm active all 14");
  test(!all.contains("BORDER_PHOTO_LUOXIAOHEI")&&!all.contains("BORDER_PHOTO_SKY"),"wm no s60 exclusive");
  for(String id:all)test(!id.contains("AURALIGHT"),"wm no auralight "+id);
  String[] stock={"DEFAULT_PHOTO","BORDER_PHOTO"};
  test(WatermarkConfig.mergeTemplateArray(stock,Collections.singletonList("BORDER_PHOTO"))==stock,"wm merge same ref");
  String[] merged=WatermarkConfig.mergeTemplateArray(stock,Arrays.asList("BORDER_PHOTO","BORDER_TONE","SIGNIN_PHOTO","BORDER_TONE"));
  test(Arrays.equals(merged,new String[]{"DEFAULT_PHOTO","BORDER_PHOTO","BORDER_TONE","SIGNIN_PHOTO"}),"wm merge dedup order");
  test(WatermarkConfig.capabilityTag(DEV_U,WatermarkConfig.EXT_WM_COMMON).contains("3 项"),"wm cap u common");
  test(WatermarkConfig.capabilityTag(DEV_U,WatermarkConfig.EXT_WM_COLLAB).equals("原厂已有 5 项"),"wm cap u collab");
  test(WatermarkConfig.capabilityTag(DEV_P,WatermarkConfig.EXT_WM_COLLAB).contains("5 项"),"wm cap p collab");
  test(WatermarkConfig.capabilityTag(DEV_P,WatermarkConfig.EXT_WM_COMMON).contains("8 项"),"wm cap p common");
  test("未适配".equals(WatermarkConfig.capabilityTag("PD9999",WatermarkConfig.EXT_WM_COMMON)),"wm cap unknown");
  try(ZipFile z=new ZipFile(camApk)){
   ZipEntry e=z.getEntry("assets/watermark_assets_map.json");
   test(e!=null,"wm assets map exists");
   ByteArrayOutputStream baos=new ByteArrayOutputStream();
   try(InputStream in=z.getInputStream(e)){
    byte[] buf=new byte[4096];int r;while((r=in.read(buf))>0)baos.write(buf,0,r);
   }
   String json=new String(baos.toByteArray(),"UTF-8");
   for(String id:all)test(json.contains("\""+id+"\""),"wm map has "+id);
  }
 }

 static void verifyMtkHlgLut(String camApk)throws Exception{
  test(MtkHlgLut.bakeHlgStrip(null)==null&&MtkHlgLut.bakeHlgStrip(new int[10])==null,"hlg null/bad len");
  for(int i=0;i<=100;i++){
   double v=i/100.0;
   double eh=Math.abs(MtkHlgLut.linearToHlg(MtkHlgLut.hlgToLinear(v))-v);
   double es=Math.abs(MtkHlgLut.linearToSrgb(MtkHlgLut.srgbToLinear(v))-v);
   test(eh<1e-5&&es<1e-5,"oetf round-trip v="+v+" eh="+eh+" es="+es);
  }
  int[] id=new int[1024*32];
  for(int g=0;g<32;g++){
   int gv=Math.round(g*255f/31f);
   for(int b=0;b<32;b++){
    int bv=Math.round(b*255f/31f);
    for(int r=0;r<32;r++){
     int rv=Math.round(r*255f/31f);
     id[(g<<10)+(b<<5)+r]=0xFF000000|(rv<<16)|(gv<<8)|bv;
    }
   }
  }
  int[] idBaked=MtkHlgLut.bakeHlgStrip(id);
  test(idBaked!=null&&idBaked.length==1024*32,"hlg identity size");
  int maxErr=0,withinOne=0;
  long sumErr=0;
  for(int i=0;i<id.length;i++){
   int pxErr=0;
   for(int s=16;s>=0;s-=8){
    int err=Math.abs(((idBaked[i]>>>s)&255)-((id[i]>>>s)&255));
    sumErr+=err;
    if(err>pxErr)pxErr=err;
    if(err>maxErr)maxErr=err;
   }
   if(pxErr<=1)withinOne++;
  }
  double avgErr=sumErr/(double)(id.length*3);
  test(maxErr<=12,"hlg identity maxErr="+maxErr);
  test(withinOne>=31500,"hlg identity withinOne="+withinOne);
  test(avgErr<0.25,"hlg identity avgErr="+avgErr);
  double[] rgb=new double[3];
  double[][] probes={{0.0,0.0,0.0},{0.25,0.25,0.25},{0.5,0.5,0.5},{0.75,0.75,0.75},{0.85,0.85,0.85},{0.95,0.95,0.95},{0.8,0.1,0.05}};
  for(int i=0;i<probes.length;i++){
   double[] p=probes[i];
   MtkHlgLut.transformHlgRgb(id,p[0],p[1],p[2],rgb);
   double e=Math.max(Math.abs(rgb[0]-p[0]),Math.max(Math.abs(rgb[1]-p[1]),Math.abs(rgb[2]-p[2])));
   double tol=i==probes.length-1?0.005:0.002;
   test(e<tol,"hlg continuous err="+e+" for "+Arrays.toString(p));
  }
  try(ZipFile z=new ZipFile(camApk)){
   ZipEntry e=z.getEntry("assets/movielut/new_movie_lut_sunny_day.png");
   test(e!=null,"hlg sunny asset exists");
   BufferedImage img;
   try(InputStream in=z.getInputStream(e)){img=ImageIO.read(in);}
   test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"hlg sunny dims");
   int[] px=new int[1024*32];
   img.getRGB(0,0,1024,32,px,0,1024);
   int[] baked=MtkHlgLut.bakeHlgStrip(px);
   test(baked!=null&&baked.length==1024*32,"hlg sunny baked size");
   int blk=baked[0];
   test(((blk>>>16)&255)<10&&((blk>>>8)&255)<10&&(blk&255)<10,"hlg sunny black");
   MtkHlgLut.transformHlgRgb(px,0.75,0.75,0.75,rgb);
   test(rgb[0]>0.68&&rgb[0]<0.82&&rgb[1]>0.68&&rgb[1]<0.82,"hlg sunny diffuse white "+Arrays.toString(rgb));
   MtkHlgLut.transformHlgRgb(px,0.95,0.95,0.95,rgb);
   test(rgb[0]>0.90&&rgb[1]>0.90&&rgb[2]>0.90,"hlg sunny highlight headroom "+Arrays.toString(rgb));
   MtkHlgLut.transformHlgRgb(px,0.50,0.50,0.50,rgb);
   test(rgb[1]>rgb[0],"hlg sunny green shift "+Arrays.toString(rgb));
   if(z.getEntry("assets/movielut/new_filter_negative.png")!=null){
    String[] extraAssets={
     "assets/newfilter/new_filter_cold_white.png",
     "assets/movielut/new_filter_negative.png",
     "assets/movielut/new_filter_positive_lut.png",
     "assets/movielut/new_filter_clear_blue_lut.png",
     "assets/movielut/new_filter_natural_portrait.png",
     "assets/movielut/new_filter_warm_time.png",
     "assets/movielut/new_filter_summer_sea.png",
     "assets/movielut/new_filter_black_mist.png",
     "assets/movielut/new_filter_hk_night.png",
     "assets/movielut/new_filter_blackgold_city.png",
     "assets/movielut/new_filter_cyberpunk.png",
     "assets/movielut/new_filter_provence.png",
     "assets/movielut/new_filter_withequanimity.png"
    };
    for(String asset:extraAssets){
     ZipEntry ae=z.getEntry(asset);
     test(ae!=null,"hlg extra exists "+asset);
     BufferedImage aimg;
     try(InputStream in=z.getInputStream(ae)){aimg=ImageIO.read(in);}
     test(aimg!=null&&aimg.getWidth()==1024&&aimg.getHeight()==32,"hlg extra dims "+asset);
     int[] apx=new int[1024*32];
     aimg.getRGB(0,0,1024,32,apx,0,1024);
     int[] abaked=MtkHlgLut.bakeHlgStrip(apx);
     test(abaked!=null&&abaked.length==1024*32,"hlg extra baked "+asset);
    }
   }
  }
 }

 static void verifyMtkVideoRoute(){
  MtkVideoRoute.enter(MtkVideoRoute.STOCK_8K);
  MtkVideoRoute.suspend();
  test(MtkVideoRoute.hides(MtkVideoRoute.STOCK_8K),"8K retains native flags during nested updates");
  MtkVideoRoute.leave();
  MtkVideoRoute.leave();
  test(!MtkVideoRoute.hides(MtkVideoRoute.STOCK_8K),"8K flags restored");
  for(int[] size:new int[][]{{7680,3200},{7680,4320},{3200,7680},{4096,2161},{0,1080}})
   test(!MtkVideoRoute.supportedSize(size[0],size[1]),"stock only "+size[0]);
  for(int[] size:new int[][]{{3840,1600},{3840,2160},{1080,1920},{1920,800}})
   test(MtkVideoRoute.supportedSize(size[0],size[1]),"supported "+size[0]);
  for(String k:new String[]{"pref_video_quality_back_key_value","pref_video_frame_rate_key_value","pref_video_dolby_hdr"})
   test(MtkVideoRoute.specKey(k),"spec "+k);
  test(!MtkVideoRoute.specKey("pref_zoom_value"),"zoom no rebuild");
  test(!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&!MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM),"route init");
  MtkVideoRoute.enter(MtkVideoRoute.VIDEO_STYLE|MtkVideoRoute.RULE);
  try{
   test(MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&MtkVideoRoute.hides(MtkVideoRoute.RULE)&&!MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM),"route enter");
   MtkVideoRoute.enter(MtkVideoRoute.WHOLE_RUN|MtkVideoRoute.MERGE_FILM);
   try{
    test(MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN)&&MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM),"route nested");
    MtkVideoRoute.suspend();
    try{
     test(MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN)&&!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&!MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM)&&!MtkVideoRoute.hides(MtkVideoRoute.RULE),"route suspend keeps whole_run");
     MtkVideoRoute.outside();
     try{
      test(!MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN)&&!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE),"route outside clears all");
     }finally{
      MtkVideoRoute.leave();
     }
     test(MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN)&&!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE),"route after outside");
    }finally{
     MtkVideoRoute.leave();
    }
    test(MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM)&&MtkVideoRoute.hides(MtkVideoRoute.RULE),"route after suspend");
   }finally{
    MtkVideoRoute.leave();
   }
   test(MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&!MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM)&&!MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN),"route after nested");
  }finally{
   MtkVideoRoute.leave();
  }
  test(!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE)&&!MtkVideoRoute.hides(MtkVideoRoute.MERGE_FILM)&&!MtkVideoRoute.hides(MtkVideoRoute.RULE)&&!MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN),"route clean");
  MtkVideoRoute.leave();
  test(!MtkVideoRoute.hides(MtkVideoRoute.VIDEO_STYLE),"route extra leave safe");
  test(MtkVideoRoute.resolveActiveLevel(0,80)==80,"resolve active zero uses default");
  test(MtkVideoRoute.resolveActiveLevel(0,0)==100,"resolve active zero fallback 100");
  test(MtkVideoRoute.resolveActiveLevel(-1,100)==100,"resolve active negative uses default");
  test(MtkVideoRoute.resolveActiveLevel(60,100)==60,"resolve active keeps positive");
  test(MtkVideoRoute.resolveActiveLevel(120,80)==100,"resolve active clamps 100");
  int[] l1=new int[]{187,0,0};
  test(MtkVideoRoute.fixZeroDriverLut(l1,100)&&Arrays.equals(l1,new int[]{187,100,100}),"fix zero driver lut 100");
  int[] l2=new int[]{187,0,0};
  test(MtkVideoRoute.fixZeroDriverLut(l2,80)&&Arrays.equals(l2,new int[]{187,80,80}),"fix zero driver lut 80");
  int[] l3=new int[]{187,80,0};
  test(MtkVideoRoute.fixZeroDriverLut(l3,100)&&Arrays.equals(l3,new int[]{187,80,80}),"fix zero driver lut slot2");
  int[] l4=new int[]{190,80,80};
  test(!MtkVideoRoute.fixZeroDriverLut(l4,100)&&Arrays.equals(l4,new int[]{190,80,80}),"fix zero driver lut nonzero");
  int[] l5=new int[]{0,0,0};
  test(!MtkVideoRoute.fixZeroDriverLut(l5,100)&&Arrays.equals(l5,new int[]{0,0,0}),"fix zero driver lut id0");
  test(!MtkVideoRoute.fixZeroDriverLut(null,100)&&!MtkVideoRoute.fixZeroDriverLut(new int[]{187},100),"fix zero driver lut short");
 }

 static void verifyCompatAndDex(String cam51,String gal,String cam55,String cam62,String proGal)throws Exception{
  ApkMeta m51=readApkMeta(cam51),m55=readApkMeta(cam55),m62=readApkMeta(cam62),mg=readApkMeta(gal),mpg=readApkMeta(proGal);
  test(m51!=null&&CAM.equals(m51.pkg)&&m51.versionCode==160302051L,"meta u51");
  test(m55!=null&&CAM.equals(m55.pkg)&&m55.versionCode==160302055L,"meta u55");
  test(m62!=null&&CAM.equals(m62.pkg)&&m62.versionCode==160302062L,"meta p62");
  test(mg!=null&&GAL.equals(mg.pkg)&&mg.versionCode==110008006L,"meta gal");
  test(mpg!=null&&GAL.equals(mpg.pkg)&&mpg.versionCode==110008006L,"meta pro gal");

  Path tmpDir=Files.createTempDirectory("x500-compat-");
  try{
   Path p65=writePatchedManifestApk(tmpDir.resolve("p65.apk"),cam62,160302062,160302065);
   test(matchLevel("PD2502",CAM,p65.toString())==MATCH_COMPAT,"p65 compat");
   test(matches("PD2502",CAM,p65.toString()),"p65 compatible");
   test(!matchesExact("PD2502",CAM,p65.toString()),"p65 not exact");
   test(cameraVersion("PD2502",p65.toString())==65,"p65 camVer 65");
   test(matchLevel("PD2502",GAL,p65.toString())==MATCH_NONE,"p65 wrong pkg");
   test(matchLevel("PD9999",CAM,p65.toString())==MATCH_NONE,"p65 wrong dev");

   Path p61=writePatchedManifestApk(tmpDir.resolve("p61.apk"),cam62,160302062,160302061);
   test(matchLevel("PD2502",CAM,p61.toString())==MATCH_NONE,"p61 locked");
   test(!matches("PD2502",CAM,p61.toString()),"p61 matches false");

   Path u50=writePatchedManifestApk(tmpDir.resolve("u50.apk"),cam51,160302051,160302050);
   test(matchLevel("PD2547",CAM,u50.toString())==MATCH_NONE,"u50 locked");

   Path u56=writePatchedManifestApk(tmpDir.resolve("u56.apk"),cam55,160302055,160302056);
   test(matchLevel("PD2547",CAM,u56.toString())==MATCH_COMPAT,"u56 compat");
   test(cameraVersion("PD2547",u56.toString())==55,"u56 camVer 55");

   Path gNew=writePatchedManifestApk(tmpDir.resolve("gnew.apk"),gal,110008006,110008009);
   test(matchLevel("PD2547",GAL,gNew.toString())==MATCH_COMPAT,"gnew compat U");
   test(matchLevel("PD2502",GAL,gNew.toString())==MATCH_COMPAT,"gnew compat P");
   test(matchLevel("PD2509",GAL,gNew.toString())==MATCH_COMPAT,"gnew compat S");
   Path gMid=writePatchedManifestApk(tmpDir.resolve("gmid.apk"),gal,110008006,110008005);
   test(matchLevel("PD2547",GAL,gMid.toString())==MATCH_COMPAT,"gmid compat U");
   test(matchLevel("PD2502",GAL,gMid.toString())==MATCH_COMPAT,"gmid compat P");
   test(matchLevel("PD2509",GAL,gMid.toString())==MATCH_COMPAT,"gmid compat S");
   Path gOld=writePatchedManifestApk(tmpDir.resolve("gold.apk"),gal,110008006,110007012);
   test(matchLevel("PD2547",GAL,gOld.toString())==MATCH_NONE,"gold locked U");
   test(matchLevel("PD2502",GAL,gOld.toString())==MATCH_NONE,"gold locked P");
   test(matchLevel("PD2509",GAL,gOld.toString())==MATCH_NONE,"gold locked S");
  }finally{
   try(java.util.stream.Stream<Path> s=Files.walk(tmpDir)){
    s.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});
   }
  }

  verifyDexMap("u51",cam51,false);
  verifyDexMap("u55",cam55,false);
  verifyDexMap("p62",cam62,true);
  verifyMtkExtraAssets("cam62",cam62);
 }
 static Path writePatchedManifestApk(Path out,String srcApk,int oldVc,int newVc)throws Exception{
  byte[] manifest;
  try(ZipFile z=new ZipFile(srcApk);InputStream in=z.getInputStream(z.getEntry("AndroidManifest.xml"))){
   ByteArrayOutputStream baos=new ByteArrayOutputStream();
   byte[] buf=new byte[4096];int r;
   while((r=in.read(buf))>0)baos.write(buf,0,r);
   manifest=baos.toByteArray();
  }
  byte[] ob=new byte[4],nb=new byte[4];
  putU32(ob,0,oldVc,true);putU32(nb,0,newVc,true);
  int hits=0;
  for(int i=0;i<=manifest.length-4;i++){
   if(manifest[i]==ob[0]&&manifest[i+1]==ob[1]&&manifest[i+2]==ob[2]&&manifest[i+3]==ob[3]){
    System.arraycopy(nb,0,manifest,i,4);hits++;
   }
  }
  test(hits>=1,"patched vc "+oldVc+"->"+newVc);
  try(ZipOutputStream zos=new ZipOutputStream(Files.newOutputStream(out))){
   zos.putNextEntry(new ZipEntry("AndroidManifest.xml"));
   zos.write(manifest);
   zos.closeEntry();
  }
  return out;
 }
 static void verifyDexMap(String label,String apk,boolean isPro)throws Exception{
  Map<String,String> m=DexLocator.locate(apk,DexLocator.CAMERA_SOURCES);
  test(m.size()==DexLocator.CAMERA_SOURCES.length,label+" dex locate count="+m.size());
  test((isPro?"cm.h":"wm.h").equals(m.get("FilterParameter.java")),label+" FilterParameter");
  test((isPro?"dm.b":"xm.b").equals(m.get("VivoCaptureRequestKey.java")),label+" VivoCaptureRequestKey");
  test((isPro?"t9.i":"ba.i").equals(m.get("BaseProcessRequestCallback.java")),label+" BaseProcessRequestCallback");
  test((isPro?"ie.f":"qe.f").equals(m.get("GalleryConnectWrapper.java")),label+" GalleryConnectWrapper");
  test((isPro?"x9.w":"fa.w").equals(m.get("VideoBaseContext.java")),label+" VideoBaseContext");
  test((isPro?"xa.l":"fb.l").equals(m.get("NormalVideoContext.java")),label+" NormalVideoContext");
  test((isPro?"i9.d":"q9.d").equals(m.get("AdvancedModuleUtil.java")),label+" AdvancedModuleUtil");
  test((isPro?"b8.b":"j8.b").equals(m.get("NightStyleFilterTypeInfoBuilder.java")),label+" NightStyleFilterTypeInfoBuilder");
  test((isPro?"d8.b":"l8.b").equals(m.get("PortraitStyleFilterTypeInfoBuilder.java")),label+" PortraitStyleFilterTypeInfoBuilder");
  test((CAM+".storage_ext.photo.request.d").equals(m.get("PhotoSavingRequest.java")),label+" PhotoSavingRequest");
  test((CAM+".storage_ext.photo.request.g").equals(m.get("ThumbnailSavingRequest.java")),label+" ThumbnailSavingRequest");
  test((CAM+".storage_ext.photo.request.h").equals(m.get("UFSThumbnailSavingRequest.java")),label+" UFSThumbnailSavingRequest");
  test((CAM+".module.photobase.x0").equals(m.get("PhotoBaseContext.java")),label+" PhotoBaseContext");
  for(String sf:new String[]{"ColorFilterTypeInfo.java","ColorFilterTypeInfoFactory.java","NormalRenderRequestBuilder.java","PreviewRenderRequestBuilder.java","RenderEngineCore.java","StateRecordingCapturing_VideoBase.java","StateRecording_VideoBase.java","VMediaRecorderEncoder.java"}){
   test(m.get(sf)!=null&&!m.get(sf).isEmpty(),label+" "+sf);
  }
  if(isPro){
   test("w7.a".equals(m.get("ColorFilterTypeInfo.java")),label+" ColorFilterTypeInfo");
   test("w7.c".equals(m.get("ColorFilterTypeInfoFactory.java")),label+" ColorFilterTypeInfoFactory");
   test("o7.t".equals(m.get("NormalRenderRequestBuilder.java")),label+" NormalRenderRequestBuilder");
   test("o7.v".equals(m.get("PreviewRenderRequestBuilder.java")),label+" PreviewRenderRequestBuilder");
   test("l7.l".equals(m.get("RenderEngineCore.java")),label+" RenderEngineCore");
   test("y9.b0".equals(m.get("StateRecordingCapturing_VideoBase.java")),label+" StateRecordingCapturing_VideoBase");
   test("y9.r0".equals(m.get("StateRecording_VideoBase.java")),label+" StateRecording_VideoBase");
   test("z8.f0".equals(m.get("VMediaRecorderEncoder.java")),label+" VMediaRecorderEncoder");
  }
 }
 static void verifyStd65(String cam51,String gal,String cam55,String cam62,String cam65,String gal13)throws Exception{
  ApkMeta mc=readApkMeta(cam65),mg=readApkMeta(gal13);
  test(mc!=null&&CAM.equals(mc.pkg)&&mc.versionCode==160302065L,"meta cam65");
  test(mg!=null&&GAL.equals(mg.pkg)&&mg.versionCode==110007013L,"meta gal13");
  test(matchLevel("PD2509",CAM,cam65)==MATCH_EXACT&&cameraVersion("PD2509",cam65)==65,"PD2509 exact cam65");
  test(matchLevel("PD2502",CAM,cam65)==MATCH_EXACT&&cameraVersion("PD2502",cam65)==65,"PD2502 exact cam65");
  test(matchLevel("PD2547",CAM,cam65)==MATCH_COMPAT&&cameraVersion("PD2547",cam65)==55,"PD2547 compat cam65");
  test(matchLevel("PD2509",GAL,gal13)==MATCH_EXACT&&matchLevel("PD2509",GAL,gal)==MATCH_EXACT,"PD2509 exact gal13/gal");
  test(matchLevel("PD2547",GAL,gal13)==MATCH_EXACT&&matchLevel("PD2502",GAL,gal13)==MATCH_EXACT,"U/P exact gal13");
  test(matchLevel("PD2509",CAM,cam51)==MATCH_NONE&&matchLevel("PD2509",CAM,cam55)==MATCH_NONE&&matchLevel("PD2509",CAM,cam62)==MATCH_NONE,"PD2509 rejects older cams");
  test(matchLevel("PD2509",CAM,gal13)==MATCH_NONE&&matchLevel("PD2509",GAL,cam65)==MATCH_NONE,"PD2509 rejects swapped pkgs");
  test(matchLevel("PD9999",CAM,cam65)==MATCH_NONE&&matchLevel("PD9999",GAL,gal13)==MATCH_NONE,"PD9999 rejects std apks");
  for(int d=0;d<C65.length;d++){
   C65[d]^=1;
   try{
    test(!matchesExact("PD2509",CAM,cam65)&&!matchesExact("PD2502",CAM,cam65),"cam65 wrong crc exact "+d);
    test(matchLevel("PD2509",CAM,cam65)==MATCH_COMPAT&&matchLevel("PD2502",CAM,cam65)==MATCH_COMPAT,"cam65 wrong crc compat "+d);
   }finally{C65[d]^=1;}
  }
  for(int d=0;d<G13.length;d++){
   G13[d]^=1;
   try{
    test(!matchesExact("PD2509",GAL,gal13),"gal13 wrong crc exact "+d);
    test(matchLevel("PD2509",GAL,gal13)==MATCH_COMPAT,"gal13 wrong crc compat "+d);
   }finally{G13[d]^=1;}
  }
  Path tmpDir=Files.createTempDirectory("x500-std65-");
  try{
   Path s68=writePatchedManifestApk(tmpDir.resolve("s68.apk"),cam65,160302065,160302068);
   test(matchLevel("PD2509",CAM,s68.toString())==MATCH_COMPAT&&cameraVersion("PD2509",s68.toString())==65,"s68 compat");
   Path s64=writePatchedManifestApk(tmpDir.resolve("s64.apk"),cam65,160302065,160302064);
   test(matchLevel("PD2509",CAM,s64.toString())==MATCH_NONE,"s64 locked");
  }finally{
   try(java.util.stream.Stream<Path> s=Files.walk(tmpDir)){
    s.sorted(Comparator.reverseOrder()).forEach(p->{try{Files.deleteIfExists(p);}catch(IOException ignored){}});
   }
  }
  for(int id:new int[]{200,201,202,235})test(LutMath.assetForFilter(id,65)!=null,"cam65 lut "+id);
  for(int skip:new int[]{5207,5219,2235,159,0,-1})test(LutMath.assetForFilter(skip,65)==null,"cam65 native/null "+skip);
  verifyDexMap("s65",cam65,true);
  try(ZipFile sz=new ZipFile(cam65)){
   for(int id:new int[]{200,201,202,235}){
    ZipEntry e=sz.getEntry("assets/"+LutMath.assetForFilter(id,65));
    test(e!=null,"std apk lut exists "+id);
    try(InputStream in=sz.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"std apk lut dims "+id);
    }
   }
   for(String vid:new String[]{"5207","5219"}){
    ZipEntry e=sz.getEntry("assets/"+VideoLut.basePngAsset(vid));
    test(e!=null,"std cam base png "+vid);
    try(InputStream in=sz.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"std cam base dims "+vid);
    }
   }
  }
  verifyStyleAssets("cam65",cam65);
  verifyMtkExtraAssets("cam65",cam65);
 }
 static void verifyMtkExtraAssets(String label,String camApk)throws Exception{
  String[] paths={
   "movielut/new_filter_black_and_white.png",
   "movielut/new_filter_stylecolor_film.png",
   "movielut/new_filter_zeiss_nature.png",
   "movielut/new_movie_lut_new_zeiss_nature.png",
   "movielut/new_filter_fushi_cc.png",
   "movielut/new_filter_ricoh_gr.png"
  };
  try(ZipFile z=new ZipFile(camApk)){
   for(String p:paths){
    ZipEntry e=z.getEntry("assets/"+p);
    test(e!=null,label+" mtk extra asset exists "+p);
    try(InputStream in=z.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,label+" mtk extra asset dims "+p);
    }
   }
  }
 }
 static void verifyStyleAssets(String label,String camApk)throws Exception{
  String[] paths={
   "newfilter/new_filter_classicmovie.png",
   "nightstylefilter/filter_night_style_warm_light.png",
   "nightstylefilter/filter_night_style_cold_shadow.png",
   "nightstylefilter/filter_night_style_sunny_day.png",
   "portraitstylefilter/filter_portrait_warm_light.png",
   "portraitstylefilter/filter_portrait_cold_shadow.png",
   "portraitstylefilter/filter_portrait_sunny_day.png"
  };
  try(ZipFile z=new ZipFile(camApk)){
   for(String p:paths){
    ZipEntry e=z.getEntry("assets/"+p);
    test(e!=null,label+" style asset exists "+p);
    try(InputStream in=z.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,label+" style asset dims "+p);
    }
   }
  }
 }
 static void verifyVideoLut(String camApk,String modApk)throws Exception{
  String[] missing={"film_style_modern","film_style_classic","film_style_muted","film_style_afterglow","film_style_sunny_day","film_style_vibrant"};
  for(String id:missing){
   String sdr=VideoLut.filmAsset(id,false);
   String hlg=VideoLut.filmAsset(id,true);
   test(sdr!=null&&sdr.endsWith("_sdr.bin"),"film sdr "+id);
   test(hlg!=null&&hlg.endsWith("_hlg.bin"),"film hlg "+id);
   byte[] bs=VideoLut.readBundledLut(modApk,sdr);
   byte[] bh=VideoLut.readBundledLut(modApk,hlg);
   test(bs!=null&&bs.length==VideoLut.LUT33_BYTES,"bundled sdr "+id);
   test(bh!=null&&bh.length==VideoLut.LUT33_BYTES,"bundled hlg "+id);
   for(byte[] buf:new byte[][]{bs,bh}){
    java.nio.FloatBuffer fb=java.nio.ByteBuffer.wrap(buf).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    test(fb.remaining()==33*33*33*3,"float count "+id);
    boolean okRange=true;
    for(int i=0;i<fb.limit();i++){
     float v=fb.get(i);
     if(!Float.isFinite(v)||v<-0.1f||v>1.1f){okRange=false;break;}
    }
    test(okRange,"float range "+id);
   }
  }
  test(VideoLut.filmAsset("unknown",false)==null&&VideoLut.filmAsset(null,false)==null,"film null");
  test(VideoLut.FILM_STYLES.size()==6,"6 film styles");

  test("movielut/new_movie_lut_5207.png".equals(VideoLut.basePngAsset("5207")),"base 5207");
  test("movielut/new_movie_lut_5219.png".equals(VideoLut.basePngAsset("5219")),"base 5219");
  test(VideoLut.basePngAsset("195")==null&&VideoLut.basePngAsset(null)==null,"base null");
  try(ZipFile z=new ZipFile(camApk)){
   for(String id:new String[]{"5207","5219"}){
    ZipEntry e=z.getEntry("assets/"+VideoLut.basePngAsset(id));
    test(e!=null,"cam base png "+id);
    try(InputStream in=z.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"cam base dims "+id);
    }
   }
  }

  test(VideoLut.withSharedMem33Flag(401)==0x21000191,"flag 401");
  test(VideoLut.withSharedMem33Flag(402)==0x21000192,"flag 402");
  test(VideoLut.withSharedMem33Flag(0x20000192)==0x21000192,"flag idempotent");

  int[] idStrip=new int[1024*32];
  for(int g=0;g<32;g++){
   for(int b=0;b<32;b++){
    for(int r=0;r<32;r++){
     int rv=Math.round(r*255f/31f),gv=Math.round(g*255f/31f),bv=Math.round(b*255f/31f);
     idStrip[g*1024+b*32+r]=0xFF000000|(rv<<16)|(gv<<8)|bv;
    }
   }
  }
  byte[] lut33=VideoLut.resampleStripTo33Float32(idStrip);
  test(lut33!=null&&lut33.length==VideoLut.LUT33_BYTES,"resample len");
  java.nio.FloatBuffer fb=java.nio.ByteBuffer.wrap(lut33).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
  test(near(fb,0,0f,0f,0f),"corner 0,0,0");
  test(near(fb,32,1f,0f,0f),"corner 32,0,0");
  test(near(fb,32*33,0f,1f,0f),"corner 0,32,0");
  test(near(fb,32*1089,0f,0f,1f),"corner 0,0,32");
  test(near(fb,35936,1f,1f,1f),"corner 32,32,32");
  test(near(fb,16*1089+16*33+16,0.5f,0.5f,0.5f),"mid 16,16,16");
  test(VideoLut.resampleStripTo33Float32(new int[10])==null,"resample bad len");

  test(VideoLut.isDiyLutId("diy_1")&&VideoLut.isDiyLutId("diy_10")&&!VideoLut.isDiyLutId("cold_white")&&!VideoLut.isDiyLutId(null),"isDiyLutId");
  test(VideoLut.isImportLutId("import_1")&&!VideoLut.isImportLutId("diy_1")&&!VideoLut.isImportLutId(null),"isImportLutId");
  test(VideoLut.isFilmLutId("film_style_modern")&&VideoLut.isFilmLutId("film_style_custom")&&!VideoLut.isFilmLutId("stylecolor_vivid")&&!VideoLut.isFilmLutId(null),"isFilmLutId");
  test(VideoLut.appendIndexBeforeAdd(Arrays.asList("a","b","add"))==2,"appendBeforeAdd with add");
  test(VideoLut.appendIndexBeforeAdd(Arrays.asList("a","b","c"))==3,"appendBeforeAdd without add");
  test(VideoLut.appendIndexBeforeAdd(null)==0,"appendBeforeAdd null");

  List<String> noDiy=new ArrayList<>(Arrays.asList("film_style_modern","divider","stylecolor_vivid","cold_white","negative"));
  test(!VideoLut.normalizeMovieLutOrder(noDiy,s->s)&&noDiy.equals(Arrays.asList("film_style_modern","divider","stylecolor_vivid","cold_white","negative")),"order no diy");

  List<String> alreadyOk=new ArrayList<>(Arrays.asList("film_style_modern","divider","stylecolor_vivid","cold_white","negative","divider","diy_1","diy_2"));
  test(!VideoLut.normalizeMovieLutOrder(alreadyOk,s->s)&&alreadyOk.equals(Arrays.asList("film_style_modern","divider","stylecolor_vivid","cold_white","negative","divider","diy_1","diy_2")),"order already ok");

  List<String> repro=new ArrayList<>(Arrays.asList("film_style_modern","film_style_classic","divider","stylecolor_vivid","cold_white","diy_1","diy_2","diy_3","negative","positive","stylecolor_black_and_white","natural_portrait"));
  test(VideoLut.normalizeMovieLutOrder(repro,s->s),"order repro changed");
  test(repro.equals(Arrays.asList("film_style_modern","film_style_classic","divider","stylecolor_vivid","cold_white","negative","positive","stylecolor_black_and_white","natural_portrait","diy_1","diy_2","diy_3")),"order repro result");

  List<String> mixed=new ArrayList<>(Arrays.asList("import_1","film_style_modern","divider","stylecolor_vivid","divider","diy_2","diy_1","negative"));
  test(VideoLut.normalizeMovieLutOrder(mixed,s->s),"order mixed changed");
  test(mixed.equals(Arrays.asList("import_1","film_style_modern","divider","stylecolor_vivid","negative","diy_2","diy_1")),"order mixed result");

  List<String> withAdd=new ArrayList<>(Arrays.asList("film_style_modern","divider","stylecolor_vivid","diy_1","negative","add"));
  test(VideoLut.normalizeMovieLutOrder(withAdd,s->s),"order withAdd changed");
  test(withAdd.equals(Arrays.asList("film_style_modern","divider","stylecolor_vivid","negative","diy_1","add")),"order withAdd result");
 }

 static boolean near(java.nio.FloatBuffer fb,int idx,float r,float g,float b){
  int o=idx*3;
  return Math.abs(fb.get(o)-r)<=0.015f&&Math.abs(fb.get(o+1)-g)<=0.015f&&Math.abs(fb.get(o+2)-b)<=0.015f;
 }

 static void verifyLutMath(String camApk)throws Exception{
  test("newfilter/filter_vibrant.png".equals(LutMath.assetForFilter(200)),"asset 200");
  test("newfilter/filter_muted.png".equals(LutMath.assetForFilter(201)),"asset 201");
  test("newfilter/filter_modern.png".equals(LutMath.assetForFilter(202)),"asset 202");
  test("newfilter/new_filter_sunny_day.png".equals(LutMath.assetForFilter(235)),"asset 235");
  test("newfilter/new_filter_warm_light.png".equals(LutMath.assetForFilter(5207)),"asset 5207");
  test("newfilter/new_filter_cold_shadow.png".equals(LutMath.assetForFilter(5219)),"asset 5219");
  test("newfilter/filter_human_gelatin_silver.png".equals(LutMath.assetForFilter(2235)),"asset 2235");
  for(int id:new int[]{200,201,202,235})test(LutMath.assetForFilter(id,55)!=null,"ota55 asset "+id);
  for(int skip:new int[]{5207,5219,2235,159,0,-1})test(LutMath.assetForFilter(skip,55)==null,"ota55 native/null "+skip);
  for(int id:new int[]{200,201,202,235,5207,5219,2235})test(LutMath.assetForFilter(id,51)!=null,"cam51 asset "+id);
  for(int skip:new int[]{159,0,-1})test(LutMath.assetForFilter(skip)==null,"asset null "+skip);
  for(int ver:new int[]{51,55,62,65}){
   for(int id:new int[]{200,201,202,235})test(LutMath.needsPhotoOverlay(id,ver),"overlay "+ver+" "+id);
   for(int id:new int[]{5207,5219,2235})test(LutMath.needsPhotoOverlay(id,ver)==(ver==51||ver==62),"OTA "+ver+" "+id);
  }
  for(int id:new int[]{200,202,235,159,5207,5219,2235,0,-1})test(LutMath.needsPhotoOverlay(id,51)==(LutMath.assetForFilter(id,51)!=null),"overlay available "+id);

  int[] idLut=new int[32768];
  int[] tintLut=new int[32768];
  for(int g=0;g<32;g++){
   for(int b=0;b<32;b++){
    for(int r=0;r<32;r++){
     int rv=Math.round(r*255f/31f),gv=Math.round(g*255f/31f),bv=Math.round(b*255f/31f);
     int idx=g*1024+b*32+r;
     idLut[idx]=0xFF000000|(rv<<16)|(gv<<8)|bv;
     tintLut[idx]=0xFF000000|((255-rv)<<16)|(gv<<8)|(255-(bv/2));
    }
   }
  }
  int[] corners={0xFF000000,0xFFFF0000,0xFF00FF00,0xFF0000FF,0xFFFFFFFF,0x808040C0};
  int[] pxId=corners.clone();
  LutMath.applyPixels(pxId,0,pxId.length,idLut,1.0f);
  for(int i=0;i<5;i++)test(pxId[i]==corners[i],"identity corner "+i);
  test((pxId[5]&0xFF000000)==0x80000000,"identity alpha");
  test(Math.abs(((pxId[5]>>>16)&255)-0x80)<=2,"identity mid R");
  test(Math.abs(((pxId[5]>>>8)&255)-0x40)<=2,"identity mid G");
  test(Math.abs((pxId[5]&255)-0xC0)<=2,"identity mid B");

  int[] src={0xAA123456,0xFF2080C0,0xFF99AABB};
  int[] p0=src.clone();
  LutMath.applyPixels(p0,0,p0.length,tintLut,0.0f);
  test(Arrays.equals(p0,src),"tint 0");
  int[] p1=src.clone();
  LutMath.applyPixels(p1,1,1,tintLut,1.0f);
  test(p1[0]==src[0]&&p1[2]==src[2],"offset bounds untouched");
  test(Math.abs(((p1[1]>>>16)&255)-(255-0x20))<=2,"tint1 R");
  test(Math.abs(((p1[1]>>>8)&255)-0x80)<=2,"tint1 G");
  test(Math.abs((p1[1]&255)-(255-0xC0/2))<=2,"tint1 B");
  int[] pHalf=src.clone();
  LutMath.applyPixels(pHalf,1,1,tintLut,0.5f);
  int expR=(0x20+(255-0x20))/2,expG=0x80,expB=(0xC0+(255-0xC0/2))/2;
  test(Math.abs(((pHalf[1]>>>16)&255)-expR)<=2,"tint0.5 R");
  test(Math.abs(((pHalf[1]>>>8)&255)-expG)<=2,"tint0.5 G");
  test(Math.abs((pHalf[1]&255)-expB)<=2,"tint0.5 B");
  test((pHalf[1]&0xFF000000)==0xFF000000,"tint alpha");

  int[] ids={200,201,202,235,5207,5219,2235};
  int[] outs=new int[ids.length];
  try(ZipFile z=new ZipFile(camApk)){
   for(int i=0;i<ids.length;i++){
    ZipEntry e=z.getEntry("assets/"+LutMath.assetForFilter(ids[i]));
    test(e!=null,"apk lut exists "+ids[i]);
    try(InputStream in=z.getInputStream(e)){
     BufferedImage img=ImageIO.read(in);
     test(img!=null&&img.getWidth()==1024&&img.getHeight()==32,"apk lut dims "+ids[i]);
     int[] table=new int[32768];
     img.getRGB(0,0,1024,32,table,0,1024);
     int[] g={0xFF808080};
     LutMath.applyPixels(g,0,1,table,1.0f);
     outs[i]=g[0];
     test(outs[i]!=0xFF808080,"apk lut changes gray "+ids[i]);
    }
   }
  }
  for(int i=0;i<outs.length;i++)for(int j=i+1;j<outs.length;j++)test(outs[i]!=outs[j],"apk lut distinct "+ids[i]+"/"+ids[j]);
  int sr=(outs[6]>>>16)&255,sg=(outs[6]>>>8)&255,sb=outs[6]&255;
  test(Math.abs(sr-sg)<=4&&Math.abs(sg-sb)<=4,"2235 monochrome");
 }

 static void verifyPhotoSafety()throws Exception{
  PhotoSafety state=new PhotoSafety();
  PhotoSafety.Filter a=new PhotoSafety.Filter(201,.5f,1),b=new PhotoSafety.Filter(200,.7f,2);
  PhotoSafety.Filter cmd=new PhotoSafety.Filter(235,.7f,1,"CMD");
  state.remember(88,cmd,1);
  state.rememberRequest(88,null,2);
  test("CMD".equals(state.pendingSource(88)),"cmd pending source");
  test(state.acquire(89,null,2)==null,"no cross-shot fallback");
  test(state.acquire(88,null,2)==cmd,"CMD fallback without request");
  state.release();
  state.remember(90,cmd,1);
  state.rememberRequest(90,a,2);
  test(state.acquire(90,a,2)==null,"PAP conflict cannot override CMD");
  state.remember(91,cmd,1);
  state.remember(91,null,2);
  test(state.acquire(91,null,2)==null,"disabled clears CMD");
  state.remember(11,a,1);
  state.remember(12,b,2);
  test(state.acquire(13,null,3)==null,"unknown capture");
  test(state.acquire(12,null,4)==b,"out of order B");
  java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.FutureTask<Boolean> burst=new java.util.concurrent.FutureTask<>(()->{
   started.countDown();
   PhotoSafety.Filter f=state.acquire(14,a,5);
   try{return f==a;}finally{if(f!=null)state.release();}
  });
  Thread worker=new Thread(burst);
  worker.setDaemon(true);
  worker.start();
  try{
   started.await();
   try{burst.get(100,java.util.concurrent.TimeUnit.MILLISECONDS);test(false,"burst skipped or overlapped");}
   catch(java.util.concurrent.TimeoutException expected){test(true,"burst queued");}
  }finally{state.release();}
  test(burst.get(3,java.util.concurrent.TimeUnit.SECONDS),"burst processed");
  test(state.acquire(14,a,6)==null,"burst duplicate");
  test(state.acquire(11,null,6)==a,"out of order A");
  state.release();
  test(state.acquire(11,b,7)==null,"PAP then write");
  test(state.acquire(15,a,8)==a,"direct write");
  state.release();
  state.remember(15,a,9);
  test(state.acquire(15,null,10)==null,"write then PAP");
  state.remember(16,b,10);
  test(state.acquire(16,null,60011)==null,"expired filter");
  state.remember(17,new PhotoSafety.Filter(200,.8f,60011),60011);
  test(state.acquire(17,new PhotoSafety.Filter(235,.8f,60012),60012)==null,"conflicting ID");
  test(state.acquire(0,a,60013)==null,"invalid ID");
  test(state.acquire(18,b,60013)==null,"stale direct request");
  test(levelOrDefault(0,80)==0&&levelOrDefault(-1,80)==80,"zero intensity");
  test(!PhotoSafety.fits(16384,12288,4000000,Long.MAX_VALUE),"200MP");
  test(!PhotoSafety.fits(8000,6250,9000000,200000000),"low memory");
  test(PhotoSafety.fits(4096,3072,5000000,300000000),"normal memory");
  test(PhotoSafety.summary("01-01 12:30:00.000 23 CRASH /sdcard/test.jpg").equals("CRASH x 1\n"),"private log");
  java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("x300-io");
  java.nio.file.Path file=dir.resolve("probe.jpg");
  byte[] first={(byte)255,(byte)216,(byte)255,(byte)218,0,2,1,(byte)255,(byte)217,7};
  byte[] next=first.clone();next[6]=2;
  try{
   java.nio.file.Files.write(file,first);
   test(!PhotoSafety.replace(file,first,new byte[]{1,2}),"invalid write");
   byte[] bad=next.clone();bad[9]=9;
   test(!PhotoSafety.replace(file,first,bad),"tail changed");
   test(Arrays.equals(first,PhotoSafety.read(file)),"kept original");
   test(PhotoSafety.replace(file,first,next),"atomic replacement");
   test(!PhotoSafety.replace(file,first,first),"stale callback");
   test(Arrays.equals(next,PhotoSafety.read(file)),"kept newer bytes");
   PhotoSafety.Move unsupported=(from,to)->{throw new java.nio.file.AtomicMoveNotSupportedException("a","b","test");};
   try{
    PhotoSafety.replace(file,next,first,unsupported,(from,to)->{throw new java.io.IOException("denied");});
    test(false,"rename failure expected");
   }catch(java.io.IOException expected){test(Arrays.equals(next,PhotoSafety.read(file)),"failed fallback kept original");}
   test(PhotoSafety.replace(file,next,first,unsupported,(from,to)->java.nio.file.Files.move(from,to,java.nio.file.StandardCopyOption.REPLACE_EXISTING)),"rename fallback");
   test(Arrays.equals(first,PhotoSafety.read(file)),"fallback bytes");
   test(!PhotoSafety.replace(file,first,next,(from,to)->{
    java.nio.file.Files.write(to,next);
    unsupported.run(from,to);
   },(from,to)->{throw new AssertionError("stale target");}),"fallback rechecks original");
  }finally{java.nio.file.Files.deleteIfExists(file);java.nio.file.Files.deleteIfExists(dir);}
 }
 static void verifyJpegSplice()throws Exception{
  test(JpegSplice.findPrimaryEnd(null)==-1,"end null");
  test(JpegSplice.findPrimaryEnd(new byte[]{})==-1,"end empty");
  test(JpegSplice.findPrimaryEnd(new byte[]{1,2,3,4})==-1,"end non-jpeg");
  test(JpegSplice.findPrimaryEnd(new byte[]{(byte)0xFF,(byte)0xD8,(byte)0xFF,(byte)0xE0,0,2})==-1,"end truncated");
  test(JpegSplice.splice(null,new byte[]{})==null,"splice null");

  byte[] app1=seg(0xE1,new byte[]{'E','x','i','f',0,0,1,2,3,4});
  byte[] icc=seg(0xE2,new byte[]{'I','C','C','_','P','R','O','F','I','L','E',0,1,1,9,8,7});
  byte[] dqt=seg(0xDB,new byte[]{0,1,2,3,4});
  byte[] sof=seg(0xC0,new byte[]{8,0,1,0,1,1,1,0x11,0});
  byte[] dht=seg(0xC4,new byte[]{0,1,2});
  byte[] sosHdr=seg(0xDA,new byte[]{1,1,0,0,0x3F,0});
  byte[] scanOrig={0x12,(byte)0xFF,0x00,0x34,(byte)0xFF,(byte)0xD0,0x56,(byte)0xFF,(byte)0xD9};
  byte[] gainmap={(byte)0xFF,(byte)0xD8,(byte)0xFF,(byte)0xE0,0,2,(byte)0xFF,(byte)0xDA,0,4,1,2,0x77,(byte)0xFF,(byte)0xD9};
  byte[] live={'L','I','V','E',10,20,30,40};
  byte[] trailing=concat(gainmap,live);

  for(boolean le:new boolean[]{true,false}){
   byte[] mpfPayload=new byte[4+8+2+12+4+32];
   mpfPayload[0]='M';mpfPayload[1]='P';mpfPayload[2]='F';mpfPayload[3]=0;
   int t=4;
   if(le){mpfPayload[t]='I';mpfPayload[t+1]='I';mpfPayload[t+2]=0x2A;mpfPayload[t+3]=0;}
   else{mpfPayload[t]='M';mpfPayload[t+1]='M';mpfPayload[t+2]=0;mpfPayload[t+3]=0x2A;}
   putU32(mpfPayload,t+4,8,le);
   putU16(mpfPayload,t+8,1,le);
   putU16(mpfPayload,t+10,0xB002,le);
   putU16(mpfPayload,t+12,7,le);
   putU32(mpfPayload,t+14,32,le);
   putU32(mpfPayload,t+18,8+2+12+4,le);
   byte[] mpfSeg=seg(0xE2,mpfPayload);
   byte[] soi={(byte)0xFF,(byte)0xD8};
   byte[] origPrimary=concat(soi,app1,icc,mpfSeg,dqt,sof,dht,sosHdr,scanOrig);
   int origMpfTiffStart=2+app1.length+icc.length+8;
   putU32(origPrimary,origMpfTiffStart+8+2+12+4+4,origPrimary.length,le);
   putU32(origPrimary,origMpfTiffStart+8+2+12+4+16+4,gainmap.length,le);
   putU32(origPrimary,origMpfTiffStart+8+2+12+4+16+8,origPrimary.length-origMpfTiffStart,le);
   byte[] orig=concat(origPrimary,trailing);
   byte[] reordered=concat(soi,app1,icc,dqt,mpfSeg,sof,dht,sosHdr,scanOrig,trailing);
   int moved=origMpfTiffStart+dqt.length;
   putU32(reordered,moved+26+4,origPrimary.length,le);
   putU32(reordered,moved+26+16+4,gainmap.length,le);
   putU32(reordered,moved+26+16+8,origPrimary.length-moved,le);
   test(JpegSplice.findPrimaryEnd(orig)==origPrimary.length,"primary end "+(le?"LE":"BE"));

   byte[] scanShort={0x22,(byte)0xFF,(byte)0xD9};
   byte[] scanLong={0x33,0x44,0x55,0x66,0x77,(byte)0xFF,0x00,(byte)0x88,0x11,0x22,0x33,0x44,(byte)0xFF,(byte)0xD9};
   byte[] dummyApp0=seg(0xE0,new byte[]{'J','F','I','F',0,1,2,3,4,5,6,7,8,9});
   for(int k=0;k<2;k++){
    byte[] sc=k==0?scanShort:scanLong;
    byte[] reenc=concat(soi,dummyApp0,dqt,sof,dht,sosHdr,sc);
    byte[] out=JpegSplice.splice(orig,reenc);
    String tag=(le?"LE":"BE")+(k==0?"_short":"_long");
    test(out!=null,"splice non-null "+tag);
    byte[] relocated=JpegSplice.splice(reordered,reenc);
    test(Arrays.equals(out,relocated),"MPF relocated "+tag);
    byte[] invalid=reordered.clone();
    putU32(invalid,moved+26+16+8,origPrimary.length-moved+1,le);
    test(JpegSplice.splice(invalid,reenc)==null,"invalid gainmap "+tag);
    int newEnd=JpegSplice.findPrimaryEnd(out);
    int expectedEnd=2+app1.length+icc.length+mpfSeg.length+dqt.length+sof.length+dht.length+sosHdr.length+sc.length;
    test(newEnd==expectedEnd,"splice primary end "+tag);
    byte[] outApp1=Arrays.copyOfRange(out,2,2+app1.length);
    test(Arrays.equals(outApp1,app1),"app1 preserved "+tag);
    byte[] outIcc=Arrays.copyOfRange(out,2+app1.length,2+app1.length+icc.length);
    test(Arrays.equals(outIcc,icc),"icc preserved "+tag);
    byte[] outTrail=Arrays.copyOfRange(out,newEnd,out.length);
    test(Arrays.equals(outTrail,trailing),"trailing preserved "+tag);
    int mpOff=origMpfTiffStart+8+2+12+4;
    int e0Size=(int)getU32(out,mpOff+4,le);
    int e1Off=(int)getU32(out,mpOff+16+8,le);
    test(e0Size==newEnd,"mpf entry0 size "+tag);
    test(origMpfTiffStart+e1Off==newEnd,"mpf entry1 offset "+tag);
    test(out[newEnd]==(byte)0xFF&&out[newEnd+1]==(byte)0xD8,"mpf entry1 points to SOI "+tag);
   }
  }
  byte[] simpleOrig=concat(new byte[]{(byte)0xFF,(byte)0xD8},app1,dqt,sof,dht,sosHdr,scanOrig);
  byte[] simpleRe=concat(new byte[]{(byte)0xFF,(byte)0xD8},dqt,sof,dht,sosHdr,new byte[]{0x11,(byte)0xFF,(byte)0xD9});
  byte[] simpleOut=JpegSplice.splice(simpleOrig,simpleRe);
  test(simpleOut!=null&&JpegSplice.findPrimaryEnd(simpleOut)==simpleOut.length,"no trailing splice");
 }

 static byte[] seg(int marker,byte[] payload){
  int len=payload.length+2;
  byte[] out=new byte[4+payload.length];
  out[0]=(byte)0xFF;out[1]=(byte)marker;
  out[2]=(byte)((len>>>8)&255);out[3]=(byte)(len&255);
  System.arraycopy(payload,0,out,4,payload.length);
  return out;
 }
 static byte[] concat(byte[]... parts){
  int n=0;for(byte[] p:parts)n+=p.length;
  byte[] out=new byte[n];int o=0;
  for(byte[] p:parts){System.arraycopy(p,0,out,o,p.length);o+=p.length;}
  return out;
 }
 static void putU16(byte[] b,int off,int v,boolean le){
  if(le){b[off]=(byte)(v&255);b[off+1]=(byte)((v>>>8)&255);}
  else{b[off]=(byte)((v>>>8)&255);b[off+1]=(byte)(v&255);}
 }
 static void putU32(byte[] b,int off,int v,boolean le){
  if(le){b[off]=(byte)(v&255);b[off+1]=(byte)((v>>>8)&255);b[off+2]=(byte)((v>>>16)&255);b[off+3]=(byte)((v>>>24)&255);}
  else{b[off]=(byte)((v>>>24)&255);b[off+1]=(byte)((v>>>16)&255);b[off+2]=(byte)((v>>>8)&255);b[off+3]=(byte)(v&255);}
 }
 static long getU32(byte[] b,int off,boolean le){
  if(le)return (b[off]&255L)|((b[off+1]&255L)<<8)|((b[off+2]&255L)<<16)|((b[off+3]&255L)<<24);
  return ((b[off]&255L)<<24)|((b[off+1]&255L)<<16)|((b[off+2]&255L)<<8)|(b[off+3]&255L);
 }
}
