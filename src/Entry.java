package cn.pd2547.x500;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.CaptureResult;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.app.Application;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import io.github.libxposed.api.*;

import static cn.pd2547.x500.Profile.*;

public final class Entry extends XposedModule {
 private final Set<String> seen=Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
 private final Queue<String> lines=new ConcurrentLinkedQueue<>();
 private final ExecutorService writer=Executors.newSingleThreadExecutor();
 private volatile File file;
 private volatile Context appCtx;
 private volatile String moduleApk;
 private volatile ShotFilter lastFilter;
 private final Set<Object> processedBytes=Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
 private final ConcurrentHashMap<Long,ShotFilter> captureFilters=new ConcurrentHashMap<>();
 private final Set<String> processedPap=Collections.synchronizedSet(new HashSet<>());
 private boolean diag;
 private ClassLoader cl;
 private static final String WM=CAM+".featureconfig.configuration.watermark.", GEO="GEOGRAPHIC_PHOTO";
 private static final class ShotFilter{
  final int type;final float intensity;final long atMs;
  ShotFilter(int type,float intensity,long atMs){this.type=type;this.intensity=intensity;this.atMs=atMs;}
 }
 private void writeLine(String msg){
  lines.add(System.currentTimeMillis()+" "+android.os.Process.myPid()+" "+msg);
  if(file!=null)writer.execute(()->{
   try{
    if(file.length()>262144)return;
    try(PrintWriter out=new PrintWriter(new FileWriter(file,true))){
     String l;while((l=lines.poll())!=null)out.println(l);
    }
   }catch(Exception ignored){}
  });
 }
 private void event(String msg){
  if(!seen.add(msg))return;
  log(4,"X300U","X300U | "+msg);
  if(diag)writeLine(msg);
 }
 private void record(String msg){
  log(4,"X300U","X300U | "+msg);
  if(diag)writeLine(msg);
 }
 private Class<?> type(String n)throws Exception{return Class.forName(n,false,cl);}
 private static Field findField(Class<?> cls,String name)throws NoSuchFieldException{
  for(Class<?> c=cls;c!=null;c=c.getSuperclass()){
   try{Field f=c.getDeclaredField(name);f.setAccessible(true);return f;}
   catch(NoSuchFieldException ignored){}
  }
  throw new NoSuchFieldException(name);
 }
 private static class Result {
  final Object thisObject;final Object[] args; Object result;
  Result(XposedInterface.Chain c,Object value){thisObject=c.getThisObject();args=c.getArgs().toArray();result=value;}
  Object getResult(){return result;}
  void setResult(Object v){result=v;}
 }
 private interface Action{void run(Result p)throws Throwable;}
 private void after(Method m,Action a){
  after(m,m.getDeclaringClass().getSimpleName()+"."+m.getName(),a);
 }
 private void after(Method m,String key,Action a){
  hook(m).intercept(chain->{
   Object original=chain.proceed();
   try{Result r=new Result(chain,original);a.run(r);return r.result;}
   catch(Throwable t){event("SKIP "+key+" "+t.getClass().getSimpleName());return original;}
  });event("REGISTER "+key);
 }
 private interface Task{void run()throws Throwable;}
 private void attempt(String name,Task t){try{t.run();}catch(Throwable e){event("UNAVAILABLE "+name+" "+e.getClass().getSimpleName());}}
 private volatile Map<String,String> dexClasses=Collections.emptyMap();
 private String clsName(String sourceFile,String fallback){
  String v=dexClasses.get(sourceFile);
  return v!=null?v:fallback;
 }
 private static Method findMethodBySig(Class<?> cls,String preferred,Class<?> ret,Class<?>... params)throws NoSuchMethodException{
  try{
   Method m=cls.getDeclaredMethod(preferred,params);
   if(ret==null||m.getReturnType()==ret)return m;
  }catch(NoSuchMethodException ignored){}
  for(Method m:cls.getDeclaredMethods()){
   if((ret==null||m.getReturnType()==ret)&&Arrays.equals(m.getParameterTypes(),params))return m;
  }
  throw new NoSuchMethodException(cls.getName()+"."+preferred);
 }
 private static Field[] findFilterParamFields(Class<?> wmh)throws NoSuchFieldException{
  try{
   Field fa=wmh.getDeclaredField("a"),fb=wmh.getDeclaredField("b"),fc=wmh.getDeclaredField("c"),fd=wmh.getDeclaredField("d");
   fa.setAccessible(true);fb.setAccessible(true);fc.setAccessible(true);fd.setAccessible(true);
   return new Field[]{fa,fb,fc,fd};
  }catch(NoSuchFieldException ignored){}
  List<Field> ints=new ArrayList<>();
  Field flt=null;
  for(Field f:wmh.getDeclaredFields()){
   if(Modifier.isStatic(f.getModifiers()))continue;
   f.setAccessible(true);
   if(f.getType()==int.class)ints.add(f);
   else if(f.getType()==float.class&&flt==null)flt=f;
  }
  if(ints.size()>=3&&flt!=null)return new Field[]{ints.get(0),flt,ints.get(1),ints.get(2)};
  throw new NoSuchFieldException(wmh.getName()+" filter param fields");
 }
 private volatile int camVer;
 private volatile String activeDevice;
 private String process;
 @Override public void onModuleLoaded(ModuleLoadedParam p){process=p.getProcessName();}
 @Override public void onPackageReady(PackageReadyParam p){
  String pkg=p.getPackageName();
  if(!(CAM.equals(pkg)||GAL.equals(pkg))||!pkg.equals(process)||p.getApplicationInfo()==null)return;
  try{
   android.content.SharedPreferences prefs=getRemotePreferences(FILE);
   String devPref=normalizeDevicePref(prefs.getString(KEY_DEV,DEV_AUTO));
   String effDev=effectiveDevice(Build.DEVICE,devPref);
   int ml=matchLevel(effDev,pkg,p.getApplicationInfo().sourceDir);
   if(ml==MATCH_NONE){
    event("UNSUPPORTED "+pkg+" dev="+Build.DEVICE+" active="+effDev+" pref="+devPref);
    return;
   }
   activeDevice=effDev;
   if(CAM.equals(pkg)){
    camVer=cameraVersion(effDev,p.getApplicationInfo().sourceDir);
    if(ml==MATCH_COMPAT){
     dexClasses=DexLocator.locate(p.getApplicationInfo().sourceDir,DexLocator.CAMERA_SOURCES);
     event("COMPAT_DEX found="+dexClasses.size()+"/"+DexLocator.CAMERA_SOURCES.length);
    }
   }
   cl=p.getClassLoader();
   moduleApk=getModuleApplicationInfo()!=null?getModuleApplicationInfo().sourceDir:null;
   int b=configV2(prefs.getString(KEY_V2,null),prefs.getString("photo_v1",null),prefs.getString(KEY,""));
   diag=(b&16)!=0;
   if(diag||(CAM.equals(pkg)&&(b&36)!=0))after(Application.class.getDeclaredMethod("attach",Context.class),q->{
    Context ctx=(Context)q.args[0];
    if(!pkg.equals(ctx.getPackageName()))return;
    if(CAM.equals(pkg))appCtx=ctx;
    if(diag){
     File d=ctx.getExternalFilesDir(null);
     if(d!=null){file=new File(d,"x300u-log.txt");event("ATTACH "+pkg);}
    }
   });
   if(b==0){log(4,"X300U","X300U | STOCK "+pkg);return;}
   event("CONFIG "+pkg+" bits="+b+" dev="+activeDevice+" pref="+devPref+(CAM.equals(pkg)?" ver="+camVer:"")+" match="+(ml==MATCH_EXACT?"exact":"compat"));
   if(GAL.equals(pkg)){
    attempt("gallery switch",()->{
     Method read=findMethodBySig(type("com.vivo.commonlibrary.configs.CommonSwitchDataManager"),"i",boolean.class,Context.class,String.class);
     after(read,r->{
      if(((b&1)!=0&&"500017".equals(r.args[1]))||((b&2)!=0&&"500022".equals(r.args[1]))){
       event("HIT switch "+r.args[1]+" original="+r.result);r.setResult(true);
      }
     });
    });
    if((b&1)!=0)attempt("500017",()->gallery("j0","500017"));
    if((b&2)!=0)attempt("500022",()->gallery("k0","500022"));
   }else{
    if((b&4)!=0){attempt("basic",this::basic);attempt("style modes",this::styleModes);attempt("photo lut",this::photoLut);}
    if((b&8)!=0){attempt("watermark list",this::watermarkList);attempt("watermark pool",this::pool);}
    if((b&32)!=0)attempt("video style",this::videoStyle);
    if(diag&&(b&4)!=0)attempt("capture",this::captureLog);
   }
  }catch(Throwable t){event("FAIL "+pkg+" "+t.getClass().getSimpleName());}
 }
 private void gallery(String method,String id)throws Exception{
  Method m=type("com.vivo.photoeditormodule.filters.FilterConfig").getDeclaredMethod(method);
  if(m.getReturnType()!=boolean.class)throw new NoSuchMethodException();
  after(m,p->{event("HIT "+id+" original="+p.getResult());p.setResult(true);});
 }
 private void basic()throws Exception{
  Class<?> module=type(CAM+".setting.CameraModuleIdInfo"),lens=type(CAM+".setting.CameraIdInfo");
  Method mode=module.getMethod("getModuleId"),front=lens.getMethod("isFront");
  Method reset=type(CAM+".setting.SettingSupportManager").getDeclaredMethod("resetFilters",Map.class,module,lens);
  Class<?> pref=type(CAM+".setting.preference.UIListPreference");
  Method init=pref.getDeclaredMethod("initPreferenceData",List.class),key=pref.getMethod("getKey");
  ThreadLocal<String> scope=new ThreadLocal<>();
  hook(init).intercept(c->{
   String name=scope.get();
   if(name==null||!(c.getArg(0) instanceof List))return c.proceed();
   Object[] args=null;
   try{
    if("pref_camera_filter_key".equals(key.invoke(c.getThisObject()))){
     List<?> orig=(List<?>)c.getArg(0);
     List<?> next=inject(name,orig);
     if(diag)event("BASIC "+name+" input="+orig.size()+" split="+orig.indexOf("divider")+" silverInOrig="+orig.indexOf(SILVER)+" output="+next.size());
     if(next!=orig){args=c.getArgs().toArray();args[0]=next;}
    }
   }catch(Throwable t){event("BASIC skip "+t.getClass().getSimpleName());}
   Object result=args==null?c.proceed():c.proceed(args);
   if(diag&&args!=null&&result instanceof List)try{
    List<String> found=new ArrayList<>();
    int divider=-1,i=0;
    for(Object row:(List<?>)result){
     if(row!=null){
      Object id=row.getClass().getField("id").get(row);
      if(isTrackedStyle(id))found.add(id+"@"+i);
      if("divider".equals(id))divider=i;
     }i++;
    }
    event("ROWS "+name+" split="+divider+" "+found);
   }catch(Throwable t){event("ROWS skip "+t.getClass().getSimpleName());}
   return result;
  });
  hook(reset).intercept(c->{
   String old=scope.get();scope.remove();
   try{
    try{
     String id=(String)mode.invoke(c.getArg(1));
     if(photoMode(id)&&Boolean.FALSE.equals(front.invoke(c.getArg(2))))scope.set(id);
     if(diag)event("FILTER reset "+id+" active="+(scope.get()!=null));
    }catch(Throwable t){event("FILTER scope unavailable");}
    return c.proceed();
   }finally{if(old==null)scope.remove();else scope.set(old);}
  });
  event("REGISTER photo basic deopt="+deoptimize(reset));
  attempt("basic category",()->{
   Class<?> fdb=type(CAM+".featureconfig.configuration.database.FilterDataBase");
   Method m=fdb.getDeclaredMethod("getStyleBasicVersionList");
   after(m,p->{if(p.getResult() instanceof List)p.setResult(withBasicCategory((List<?>)p.getResult()));});
   deoptimize(m);
   try{
    Method mp=fdb.getDeclaredMethod("isPersonalizedFilter",String.class);
    after(mp,p->{if(isTrackedStyle(p.args[0]))p.setResult(Boolean.FALSE);});
    deoptimize(mp);
   }catch(Throwable t){event("UNAVAILABLE isPersonalizedFilter "+t.getClass().getSimpleName());}
   for(String name:new String[]{"FILTER_COLOR_SET","FILTER_COLOR_SET_X300","FILTER_COLOR_SET_V5","FILTER_COLOR_SET_V6"}){
    try{
     Field f=fdb.getDeclaredField(name);
     f.setAccessible(true);
     Object cur=f.get(null);
     if(cur instanceof List)f.set(null,withBasicCategory((List<?>)cur));
    }catch(Throwable ignored){}
   }
  });
  attempt("highres filter preserve",()->{
   Class<?> frsCls=type(CAM+".setting.rule.states.FilterRuleState");
   Method mHighRes=frsCls.getDeclaredMethod("isPhotoHighResolutionColorFilter");
   mHighRes.setAccessible(true);
   Method mChange=frsCls.getDeclaredMethod("changeState",String.class,int.class,boolean.class,boolean.class);
   Field fPref=findField(frsCls,"mPreference");
   Method mGetVal=type(CAM+".setting.preference.ListPreference").getMethod("getValue");
   after(mHighRes,p->{
    if(Boolean.TRUE.equals(p.getResult()))return;
    Object prefObj=fPref.get(p.thisObject);
    if(prefObj==null)return;
    Object val=mGetVal.invoke(prefObj);
    if(BASIC.contains(val)){
     p.setResult(Boolean.TRUE);
     if(diag)event("HIT highres preserve "+val);
    }
   });
   boolean d1=deoptimize(mHighRes),d2=deoptimize(mChange);
   event("REGISTER highres filter preserve deopt="+d1+"/"+d2);
  });
  if(diag){
   attempt("filter ui diag",()->{
    Method m=type(CAM+".additionnew.filter.FilterUI").getDeclaredMethod("setDataToRecyclerViewManager");
    after(m,p->{
     Object sm=findField(p.thisObject.getClass(),"mSettingManager").get(p.thisObject);
     Object pf=sm.getClass().getMethod("findCameraPreferenceFromKey",String.class).invoke(sm,"pref_camera_filter_key");
     if(pf==null){record("UI_FILTER pref=null");return;}
     List<?> data=(List<?>)pf.getClass().getMethod("getPreferenceData").invoke(pf);
     if(data==null){record("UI_FILTER data=null");return;}
     List<String> ids=new ArrayList<>();
     for(Object row:data)if(row!=null)ids.add(String.valueOf(row.getClass().getField("id").get(row)));
     record("UI_FILTER size="+ids.size()+" ids="+ids);
    });
   });
   attempt("humanity color diag",()->{
    Method m=type(CAM+".setting.SettingSupportManager").getDeclaredMethod("resetHumanityFilters");
    after(m,p->{
     Object sm=findField(p.thisObject.getClass(),"mSetting").get(p.thisObject);
     Object pf=sm.getClass().getMethod("findListPreferenceFromKey",String.class).invoke(sm,"pref_humanities_colorful_filter");
     if(pf==null){record("HUM_COLOR_FILTER null");return;}
     List<?> data=(List<?>)pf.getClass().getMethod("getPreferenceData").invoke(pf);
     List<String> ids=new ArrayList<>();
     if(data!=null)for(Object row:data)if(row!=null)ids.add(String.valueOf(row.getClass().getField("id").get(row)));
     record("HUM_COLOR_FILTER size="+ids.size()+" ids="+ids);
    });
   });
  }
 }
 private void styleModes()throws Exception{
  attempt("style list",()->{
   Class<?> ssmCls=type(CAM+".setting.SettingSupportManager");
   Method mGetStyleList=ssmCls.getDeclaredMethod("getSupportStyleConfigList",String.class,boolean.class,String.class,boolean.class,boolean.class);
   after(mGetStyleList,p->{
    if(!(p.args[0] instanceof String)||!styleMode((String)p.args[0])||!Boolean.FALSE.equals(p.args[1])||!(p.getResult() instanceof List))return;
    List<?> orig=(List<?>)p.getResult();
    List<?> next=injectStyle((String)p.args[0],orig);
    if(next!=orig)p.setResult(next instanceof ArrayList?next:new ArrayList<>(next));
    if(diag)event("STYLE_LIST "+p.args[0]+" in="+orig.size()+" split="+orig.indexOf("divider")+" out="+next.size());
   });
   deoptimize(mGetStyleList);
   try{
    Class<?> module=type(CAM+".setting.CameraModuleIdInfo"),lens=type(CAM+".setting.CameraIdInfo");
    Method mReset=ssmCls.getDeclaredMethod("resetStyleData",lens,module,boolean.class,boolean.class,boolean.class,Map.class);
    deoptimize(mReset);
   }catch(Throwable ignored){}
  });
  attempt("style res fallback",()->{
   Method mMulti=type(CAM+".setting.api.AppResourceUtil").getDeclaredMethod("getMultiTypedArray",Context.class,List.class,String.class,Class.class);
   hook(mMulti).intercept(chain->{
    if(!"cfg_style_".equals(chain.getArg(2))||!(chain.getArg(1) instanceof List)||!(chain.getArg(0) instanceof Context)||!(chain.getArg(3) instanceof Class))return chain.proceed();
    List<?> ids=(List<?>)chain.getArg(1);
    boolean need=false;
    for(Object o:ids)if(isStyleSynth(o)){need=true;break;}
    if(!need)return chain.proceed();
    try{
     android.content.res.Resources res=((Context)chain.getArg(0)).getResources();
     Class<?> rArr=(Class<?>)chain.getArg(3);
     ArrayList<Object> out=new ArrayList<>(ids.size());
     for(Object o:ids){
      String id=String.valueOf(o);
      Field f;
      try{f=rArr.getField("cfg_style_"+id);}
      catch(NoSuchFieldException e){
       if(isStyleSynth(id))f=rArr.getField("cfg_filter_"+id);
       else break;
      }
      out.add(res.obtainTypedArray(f.getInt(null)));
     }
     return out;
    }catch(Throwable t){
     event("SKIP AppResourceUtil.getMultiTypedArray "+t.getClass().getSimpleName());
     return chain.proceed();
    }
   });
   deoptimize(mMulti);
   event("REGISTER AppResourceUtil.getMultiTypedArray");
  });
  attempt("style dao extra",()->{
   Class<?> sdeCls=type(CAM+".entity.StyleDataEntity");
   Class<?> seCls=type(CAM+".entity.StyleDataEntity$StyleExtra");
   Class<?> bdCls=type(CAM+".entity.BaseData");
   Class<?> beCls=type(CAM+".entity.BaseData$BaseExtra");
   Field fId=findField(sdeCls,"id"),fExtra=findField(sdeCls,"extra");
   Field fGl=findField(beCls,"GLRender");
   Field fStyleVal=findField(seCls,"styleValue"),fNoPkg=findField(seCls,"supportMakeupNoPackage");
   Field fDefLvl=findField(seCls,"defaultStyleLevel"),fCurLvl=findField(seCls,"currentStyleLevel");
   Constructor<?> seCtor=seCls.getDeclaredConstructor(sdeCls);seCtor.setAccessible(true);
   Method mSetExtra=bdCls.getDeclaredMethod("setExtra",beCls);mSetExtra.setAccessible(true);
   Method mGetAll=type(CAM+".additionnew.style.StyleDao").getDeclaredMethod("getDefaultStyleAll",List.class,String.class);
   mGetAll.setAccessible(true);
   after(mGetAll,p->{
    if(!(p.getResult() instanceof List))return;
    for(Object item:(List<?>)p.getResult()){
     if(!sdeCls.isInstance(item))continue;
     Object idObj=fId.get(item);
     if(!isStyleSynth(idObj))continue;
     String id=(String)idObj;
     Object extra=fExtra.get(item);
     if(!seCls.isInstance(extra)){
      extra=seCtor.newInstance(item);
      mSetExtra.invoke(item,extra);
     }
     fGl.setInt(extra,1);
     fStyleVal.setInt(extra,0);
     fNoPkg.setInt(extra,1);
     int defLvl=styleSynthDefaultLevel(id);
     fDefLvl.setInt(extra,defLvl);
     if(fCurLvl.getInt(extra)<=0)fCurLvl.setInt(extra,defLvl);
    }
   });
   deoptimize(mGetAll);
  });
  attempt("style category",()->{
   Class<?> sdb=type(CAM+".featureconfig.configuration.database.StyleDataBase");
   Method m=sdb.getDeclaredMethod("getStyleBasicVersionList");
   after(m,p->{if(p.getResult() instanceof List)p.setResult(withStyleBasicCategory((List<?>)p.getResult()));});
   deoptimize(m);
   try{
    Method mp=sdb.getDeclaredMethod("isPersonalizedStyle",String.class);
    after(mp,p->{if(BASIC.contains(p.args[0]))p.setResult(Boolean.FALSE);});
    deoptimize(mp);
   }catch(Throwable t){event("UNAVAILABLE isPersonalizedStyle "+t.getClass().getSimpleName());}
   for(String name:new String[]{"COLOR_STYLE_SET","COLOR_STYLE_SET_X300","COLOR_STYLE_SET_V5","COLOR_STYLE_SET_V6","COLOR_STYLE_IN_STYLE","COLOR_STYLE_SCENERY_IN_STYLE","STYLE_SCENERY_REMOSAIC_FOR_RULE_STATE"}){
    try{
     Field f=sdb.getDeclaredField(name);
     f.setAccessible(true);
     Object cur=f.get(null);
     if(cur instanceof List)f.set(null,withStyleBasicCategory((List<?>)cur));
    }catch(Throwable ignored){}
   }
  });
  attempt("style gl night",()->{
   String targetCls=clsName("NightStyleFilterTypeInfoBuilder.java",camVer==62?"b8.b":"j8.b");
   Class<?> nightCls=type(targetCls);
   Constructor<?> cNight=nightCls.getDeclaredConstructor(String.class);cNight.setAccessible(true);
   Field fI=nightCls.getDeclaredField("i"),fJ=nightCls.getDeclaredField("j"),fK=nightCls.getDeclaredField("k");
   fI.setAccessible(true);fJ.setAccessible(true);fK.setAccessible(true);
   hook(cNight).intercept(chain->{
    Object res=chain.proceed();
    try{
     if(chain.getArg(0) instanceof String){
      String id=(String)chain.getArg(0);
      String asset=styleSynthAsset(id);
      Object self=chain.getThisObject();
      if(asset!=null&&self!=null&&fJ.get(self)==null){
       fI.set(self,id);
       fJ.set(self,asset);
       fK.set(self,"1");
       if(diag)record("STYLE_GL_NIGHT id="+id+" asset="+asset);
      }
     }
    }catch(Throwable t){event("SKIP "+targetCls+".<init> "+t.getClass().getSimpleName());}
    return res;
   });
   event("REGISTER "+targetCls+".<init>");
  });
  attempt("style gl portrait",()->{
   String targetCls=clsName("PortraitStyleFilterTypeInfoBuilder.java",camVer==62?"d8.b":"l8.b");
   Class<?> portCls=type(targetCls);
   Constructor<?> cPort=null;
   for(Constructor<?> c:portCls.getDeclaredConstructors()){
    Class<?>[] pt=c.getParameterTypes();
    if(pt.length==11&&pt[2]==String.class){cPort=c;break;}
   }
   if(cPort==null)throw new NoSuchMethodException(targetCls+".<init>(11)");
   cPort.setAccessible(true);
   Field fA=findField(portCls,"a"),fB=findField(portCls,"b"),fC=findField(portCls,"c"),fD=findField(portCls,"d");
   Field fI=portCls.getDeclaredField("i"),fJ=portCls.getDeclaredField("j"),fK=portCls.getDeclaredField("k");
   Field fL=portCls.getDeclaredField("l"),fM=portCls.getDeclaredField("m"),fN=portCls.getDeclaredField("n");
   fI.setAccessible(true);fJ.setAccessible(true);fK.setAccessible(true);
   fL.setAccessible(true);fM.setAccessible(true);fN.setAccessible(true);
   hook(cPort).intercept(chain->{
    Object res=chain.proceed();
    try{
     if(chain.getArg(2) instanceof String){
      String id=(String)chain.getArg(2);
      String asset=styleSynthAsset(id);
      Object self=chain.getThisObject();
      if(asset!=null&&self!=null&&fB.get(self)==null){
       fA.set(self,id);fB.set(self,asset);fC.set(self,"");fD.set(self,"");
       fI.set(self,"0");fJ.set(self,"");fK.set(self,"");fL.set(self,"");fM.set(self,"");fN.set(self,null);
       if(diag)record("STYLE_GL_PORTRAIT id="+id+" asset="+asset);
      }
     }
    }catch(Throwable t){event("SKIP "+targetCls+".<init> "+t.getClass().getSimpleName());}
    return res;
   });
   event("REGISTER "+targetCls+".<init>");
  });
  attempt("style bit resolve",()->{
   Class<?> ismCls=type(CAM+".setting.api.ISettingManager");
   Class<?> sdeCls=type(CAM+".entity.StyleDataEntity");
   Field fId=findField(sdeCls,"id");
   Method mRes=type(CAM+".additionnew.api.blueImageTone.BlueImageToneAdjusterUtils").getDeclaredMethod("resolveFilterTypeForStyle",ismCls,sdeCls,String.class);
   after(mRes,p->{
    if(p.args[1]==null||!(p.getResult() instanceof Integer)||((Integer)p.getResult())>0)return;
    Object idObj=fId.get(p.args[1]);
    if(idObj instanceof String){
     int fv=styleSynthFilterValue((String)idObj);
     if(fv>0)p.setResult(fv);
    }
   });
  });
 }
 private void captureLog()throws Exception{
  Class<?> addition=type(CAM+".additionnew.filter.FilterAddition");
  Class<?> captureParam=type(CAM+".cameradevice.api.param.CaptureParam");
  Method cap=addition.getDeclaredMethod("configCaptureParam",captureParam);
  Method val=addition.getDeclaredMethod("getRealFilterValue",type(CAM+".additionnew.api.filter.FilterDataEntity"));
  AtomicInteger shotSeq=new AtomicInteger();
  ThreadLocal<Integer> shot=new ThreadLocal<>();
  ThreadLocal<String> shotSrc=new ThreadLocal<>();
  hook(cap).intercept(c->{
   Integer oldSeq=shot.get();String oldSrc=shotSrc.get();
   int seq=shotSeq.incrementAndGet();
   shot.set(seq);shotSrc.set("FILTER");
   try{return c.proceed();}finally{
    if(oldSeq==null)shot.remove();else shot.set(oldSeq);
    if(oldSrc==null)shotSrc.remove();else shotSrc.set(oldSrc);
   }
  });
  after(val,p->{
   Integer seq=shot.get();
   if(seq==null||p.args[0]==null)return;
   Object id=p.args[0].getClass().getField("id").get(p.args[0]);
   String v=String.valueOf(p.result);
   record("CAPTURE "+shotSrc.get()+" shot="+seq+" style="+(isTrackedStyle(id)?id:"other")+" real="+(v.matches("[0-9]{1,6}")?v:"other"));
  });
  deoptimize(cap);
  attempt("colorful capture",()->{
   Method ccap=type(CAM+".additionnew.zeisscolor.ColorfulAddition").getDeclaredMethod("configCaptureParam",captureParam);
   hook(ccap).intercept(c->{
    Integer oldSeq=shot.get();String oldSrc=shotSrc.get();
    int seq=shotSeq.incrementAndGet();
    shot.set(seq);shotSrc.set("COLOR");
    try{return c.proceed();}finally{
     if(oldSeq==null)shot.remove();else shot.set(oldSeq);
     if(oldSrc==null)shotSrc.remove();else shotSrc.set(oldSrc);
    }
   });
   deoptimize(ccap);
   event("REGISTER ColorfulAddition.configCaptureParam");
  });
  Method put=captureParam.getMethod("set",android.hardware.camera2.CaptureRequest.Key.class,Object.class);
  after(put,p->{
   Integer seq=shot.get();
   if(seq==null||p.args[0]==null)return;
   String k=((android.hardware.camera2.CaptureRequest.Key<?>)p.args[0]).getName();
   if(!"vivo.control.filter".equals(k)&&!"vivo.control.filterIntensity".equals(k)&&!"vivo.control.bitZeissBase".equals(k))return;
   Object v=p.args[1];
   if(v instanceof int[]&&((int[])v).length>0)v=((int[])v)[0];
   if(v instanceof float[]&&((float[])v).length>0)v=((float[])v)[0];
   if(v instanceof Number)record("PARAM "+shotSrc.get()+" shot="+seq+" "+k+"="+v);
  });
  attempt("capture p1",()->{
   Class<?> b2=type("com.android.vcamera.mode.manager.b2");
   Class<?> b2a=type("com.android.vcamera.mode.manager.b2$a");
   Object p1Key=b2.getField("p1").get(null);
   Class<?> wmh=type(clsName("FilterParameter.java",camVer==62?"cm.h":"wm.h"));
   Field[] wf=findFilterParamFields(wmh);
   Field fa=wf[0],fb=wf[1],fc=wf[2],fd=wf[3];
   Method putB2=captureParam.getDeclaredMethod("set",b2a,Object.class);
   after(putB2,"CaptureParam.set(b2$a)",p->{
    Integer seq=shot.get();
    if(seq==null)return;
    if(p.args[0]!=p1Key&&(p1Key==null||!p1Key.equals(p.args[0])))return;
    Object v=p.args[1];
    if(v==null){record("PARAM "+shotSrc.get()+" shot="+seq+" p1=null");return;}
    if(wmh.isInstance(v)){
     record("PARAM "+shotSrc.get()+" shot="+seq+" p1 type="+fa.getInt(v)+" intensity="+fb.getFloat(v)+" mask="+fc.getInt(v)+" angle="+fd.getInt(v));
    }else{
     record("PARAM "+shotSrc.get()+" shot="+seq+" p1 class="+v.getClass().getSimpleName());
    }
   });
  });
 }
 @SuppressWarnings("unchecked")
 private void photoLut()throws Exception{
  Class<?> cmd=type("com.android.vcamera.command.function.capture.FilterCaptureCommand");
  Method execMethod=null;
  for(Method m:cmd.getDeclaredMethods()){
   if("execute".equals(m.getName())&&m.getParameterCount()==8){execMethod=m;break;}
  }
  Class<?> wmh=execMethod!=null?execMethod.getParameterTypes()[7]:type(clsName("FilterParameter.java",camVer==62?"cm.h":"wm.h"));
  Field[] wf=findFilterParamFields(wmh);
  Field fa=wf[0],fb=wf[1],fc=wf[2],fd=wf[3];
  Constructor<?> wmhCtor=wmh.getDeclaredConstructor(int.class,float.class,int.class);
  wmhCtor.setAccessible(true);
  attempt("clear stale filter",()->{
   Class<?> faCls=type(CAM+".additionnew.filter.FilterAddition");
   Class<?> cpCls=type(CAM+".cameradevice.api.param.CaptureParam");
   Method mCap=faCls.getDeclaredMethod("configCaptureParam",cpCls);
   Field fSm=null;
   Class<?> sdeCls=null;
   Field fSdeId=null;
   Method mGetCurStyleLvl=null;
   Object p1Key=null;
   Method mSetB2=null;
   try{
    fSm=findField(faCls,"mSettingManager");
    sdeCls=type(CAM+".entity.StyleDataEntity");
    fSdeId=findField(sdeCls,"id");
    mGetCurStyleLvl=sdeCls.getMethod("getCurrentStyleLevel");
    Class<?> b2=type("com.android.vcamera.mode.manager.b2");
    Class<?> b2a=type("com.android.vcamera.mode.manager.b2$a");
    p1Key=b2.getField("p1").get(null);
    mSetB2=cpCls.getDeclaredMethod("set",b2a,Object.class);
   }catch(Throwable t){event("UNAVAILABLE style capture "+t.getClass().getSimpleName());}
   final Field ffSm=fSm,ffSdeId=fSdeId;
   final Class<?> fSdeCls=sdeCls;
   final Method fmGetCurStyleLvl=mGetCurStyleLvl,fmSetB2=mSetB2;
   final Object fp1Key=p1Key;
   hook(mCap).intercept(chain->{
    lastFilter=null;
    Object res=chain.proceed();
    if(ffSm!=null&&fSdeCls!=null&&ffSdeId!=null&&fmGetCurStyleLvl!=null&&fmSetB2!=null&&fp1Key!=null)try{
     Object self=chain.getThisObject();
     Object sm=ffSm.get(self);
     if(sm==null)return res;
     Object camId=sm.getClass().getMethod("getCurrentCameraId").invoke(sm);
     if(camId==null||Boolean.TRUE.equals(camId.getClass().getMethod("isFront").invoke(camId)))return res;
     Object modIdObj=sm.getClass().getMethod("getCurrentModuleId").invoke(sm);
     Object modId=modIdObj!=null?modIdObj.getClass().getMethod("getModuleId").invoke(modIdObj):null;
     if(!(modId instanceof String)||!styleMode((String)modId))return res;
     Object pref=sm.getClass().getMethod("findCameraPreferenceFromKey",String.class).invoke(sm,"pref_custom_style_key");
     Object entity=pref!=null?pref.getClass().getMethod("getCurrentData").invoke(pref):null;
     if(entity==null||!fSdeCls.isInstance(entity))return res;
     Object idObj=ffSdeId.get(entity);
     if(!(idObj instanceof String))return res;
     int fv=styleSynthFilterValue((String)idObj);
     if(fv<=0)return res;
     int cur=(Integer)fmGetCurStyleLvl.invoke(entity);
     if(cur<=0)cur=styleSynthDefaultLevel((String)idObj);
     float lvl=cur/100.0f;
     fmSetB2.invoke(chain.getArg(0),fp1Key,wmhCtor.newInstance(fv,lvl,0));
     if(diag)record("STYLE_FIX mode="+modId+" id="+idObj+" type="+fv+" int="+lvl);
    }catch(Throwable t){event("STYLE_FIX_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());}
    return res;
   });
   deoptimize(mCap);
   event("REGISTER FilterAddition.configCaptureParam");
  });
  if(execMethod!=null){
   hook(execMethod).intercept(chain->{
    Object v=chain.getArg(7);
    if(v==null){
     lastFilter=null;
     if(diag)record("FINAL_CMD p1=null");
    }else if(wmh.isInstance(v)){
     int t=fa.getInt(v);float f=fb.getFloat(v);
     lastFilter=new ShotFilter(t,f,SystemClock.elapsedRealtime());
     if(LutMath.shouldSuppressHalFilter(t)){
      Object[] args=chain.getArgs().toArray();
      args[7]=wmhCtor.newInstance(-1,0f,0);
      if(diag)record("FINAL_CMD suppress HAL type="+t+" int="+f);
      return chain.proceed(args);
     }
     if(diag)record("FINAL_CMD type="+t+" intensity="+f+" mask="+fc.getInt(v)+" angle="+fd.getInt(v));
    }else if(diag){
     record("FINAL_CMD class="+v.getClass().getSimpleName());
    }
    return chain.proceed();
   });
   event("REGISTER FilterCaptureCommand.execute");
  }else event("UNAVAILABLE final filter cmd NoSuchMethod");
  CaptureRequest.Key<?> kf=null,ki=null;
  try{
   Class<?> xmb=type(clsName("VivoCaptureRequestKey.java",camVer==62?"dm.b":"xm.b"));
   for(Field f:xmb.getDeclaredFields()){
    if(!Modifier.isStatic(f.getModifiers())||!CaptureRequest.Key.class.isAssignableFrom(f.getType()))continue;
    f.setAccessible(true);
    Object val=f.get(null);
    if(!(val instanceof CaptureRequest.Key))continue;
    String kn=((CaptureRequest.Key<?>)val).getName();
    if("vivo.control.filter".equals(kn))kf=(CaptureRequest.Key<?>)val;
    else if("vivo.control.filterIntensity".equals(kn))ki=(CaptureRequest.Key<?>)val;
   }
  }catch(Throwable t){event("UNAVAILABLE VivoCaptureRequestKey "+t.getClass().getSimpleName());}
  final CaptureRequest.Key<?> keyFilter=kf,keyIntensity=ki;
  Class<?> psb=type(CAM+".storage_ext.photo.bundle.PhotoStorageBundle");
  Method mGetBytes=findMethodBySig(psb,"O",byte[].class);
  Method mSetBytes=findMethodBySig(psb,"c1",void.class,byte[].class);
  Method mGetResult=findMethodBySig(psb,"W",CaptureResult.class);
  Method mGetType=findMethodBySig(psb,"P",type(CAM+".utils.storageutils.storeentity.ImageType"));
  mGetBytes.setAccessible(true);mSetBytes.setAccessible(true);mGetResult.setAccessible(true);mGetType.setAccessible(true);
  Class<?> reqD=type(clsName("PhotoSavingRequest.java",CAM+".storage_ext.photo.request.d"));
  final String skipThumb1=clsName("ThumbnailSavingRequest.java",CAM+".storage_ext.photo.request.g");
  final String skipThumb2=clsName("UFSThumbnailSavingRequest.java",CAM+".storage_ext.photo.request.h");
  Method write=reqD.getDeclaredMethod("writeImageFile",psb,ContentResolver.class,Uri.class);
  hook(write).intercept(chain->{
   Object reqObj=chain.getThisObject();
   if(reqObj!=null){
    String reqName=reqObj.getClass().getName();
    if(skipThumb1.equals(reqName)||skipThumb2.equals(reqName))return chain.proceed();
   }
   try{
    Object bundle=chain.getArg(0);
    if(bundle!=null&&appCtx!=null){
     int filterType=-1;float intensity=0f;String src=null;
     CaptureResult res=(CaptureResult)mGetResult.invoke(bundle);
     if(res!=null&&res.getRequest()!=null&&keyFilter!=null){
      Object ft=res.getRequest().get((CaptureRequest.Key<Object>)keyFilter);
      if(ft instanceof Integer&&((Integer)ft)>0){
       filterType=(Integer)ft;
       Object fi=keyIntensity!=null?res.getRequest().get((CaptureRequest.Key<Object>)keyIntensity):null;
       intensity=fi instanceof Float?(Float)fi:1.0f;
       src="REQ";
      }
     }
     if(src==null){
      ShotFilter sf=lastFilter;
      if(sf!=null&&(SystemClock.elapsedRealtime()-sf.atMs)<=30000L){
       filterType=sf.type;intensity=sf.intensity;src="CMD";
      }
     }
     if(src!=null&&LutMath.assetForFilter(filterType,camVer)!=null&&intensity>0.001f){
      Object imgType=mGetType.invoke(bundle);
      String tn=imgType instanceof Enum?((Enum<?>)imgType).name():String.valueOf(imgType);
      if(!"RAW".equals(tn)&&!"HEIF".equals(tn)){
       byte[] raw=(byte[])mGetBytes.invoke(bundle);
       if(raw!=null&&raw.length>=4&&raw[0]==(byte)0xFF&&raw[1]==(byte)0xD8&&!processedBytes.contains(raw)){
        long t0=SystemClock.elapsedRealtime();
        byte[] out=PhotoLut.processJpeg(appCtx,raw,filterType,intensity);
        if(out!=null){
         processedBytes.add(out);
         mSetBytes.invoke(bundle,(Object)out);
         if(diag)record("LUT_SAVE req="+chain.getThisObject().getClass().getSimpleName()+" src="+src+" type="+filterType+" int="+intensity+" in="+raw.length+" out="+out.length+" trail="+(raw.length-JpegSplice.findPrimaryEnd(raw))+" ms="+(SystemClock.elapsedRealtime()-t0));
        }
       }
      }
     }
    }
   }catch(Throwable t){
    event("LUT_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());
   }
   return chain.proceed();
  });
  event("REGISTER d.writeImageFile");
  attempt("humanities filter fix",()->{
   Class<?> caCls=type(CAM+".additionnew.zeisscolor.ColorfulAddition");
   Class<?> cpCls=type(CAM+".cameradevice.api.param.CaptureParam");
   Class<?> fdeCls=type(CAM+".additionnew.api.filter.FilterDataEntity");
   Class<?> fdeExtraCls=type(CAM+".additionnew.api.filter.FilterDataEntity$FilterExtra");
   Method ccap=caCls.getDeclaredMethod("configCaptureParam",cpCls);
   Method mRealVal=caCls.getDeclaredMethod("getRealFilterValue",fdeCls);
   mRealVal.setAccessible(true);
   Method tmpColorTag=null;
   try{tmpColorTag=caCls.getDeclaredMethod("setColorStyleCaptureTag",String.class,cpCls);tmpColorTag.setAccessible(true);}catch(Throwable ignored){}
   final Method mColorTag=tmpColorTag;
   Field fSm=findField(caCls,"mSettingManager");
   Field fId=findField(fdeCls,"id");
   Field fExtra=findField(fdeCls,"extra");
   Field fCurLvl=findField(fdeExtraCls,"currentLevel");
   Class<?> b2=type("com.android.vcamera.mode.manager.b2");
   Class<?> b2a=type("com.android.vcamera.mode.manager.b2$a");
   Object p1Key=b2.getField("p1").get(null);
   Method mSetB2=cpCls.getDeclaredMethod("set",b2a,Object.class);
   hook(ccap).intercept(chain->{
    Object res=chain.proceed();
    try{
     Object self=chain.getThisObject();
     Object sm=fSm.get(self);
     if(sm==null)return res;
     Object camId=sm.getClass().getMethod("getCurrentCameraId").invoke(sm);
     if(camId==null||Boolean.TRUE.equals(camId.getClass().getMethod("isFront").invoke(camId)))return res;
     Object modIdObj=sm.getClass().getMethod("getCurrentModuleId").invoke(sm);
     Object modId=modIdObj!=null?modIdObj.getClass().getMethod("getModuleId").invoke(modIdObj):null;
     if(!"humanities".equals(modId))return res;
     Object pref=sm.getClass().getMethod("findCameraPreferenceFromKey",String.class).invoke(sm,"pref_camera_filter_key");
     Object entity=pref!=null?pref.getClass().getMethod("getCurrentData").invoke(pref):null;
     if(entity==null||!fdeCls.isInstance(entity))return res;
     Object idObj=fId.get(entity);
     if(!(camVer==55?isOta55Injected(idObj):isTrackedStyle(idObj)))return res;
     String fvStr=String.valueOf(mRealVal.invoke(self,entity));
     if(!fvStr.matches("[0-9]{1,6}"))return res;
     int fv=Integer.parseInt(fvStr);
     if(fv<=0)return res;
     Object extra=fExtra.get(entity);
     int cur=extra!=null?fCurLvl.getInt(extra):100;
     float lvl=cur>0?(cur/100.0f):1.0f;
     mSetB2.invoke(chain.getArg(0),p1Key,wmhCtor.newInstance(fv,lvl,0));
     if(mColorTag!=null){
      try{mColorTag.invoke(self,String.valueOf(idObj),chain.getArg(0));}catch(Throwable ignored){}
     }
     if(diag)record("HUM_FIX id="+idObj+" type="+fv+" int="+lvl);
    }catch(Throwable t){event("HUM_FIX_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());}
    return res;
   });
   deoptimize(ccap);
   event("REGISTER humanities filter fix");
  });
  attempt("pap add",()->{
   Method mGetCid=psb.getDeclaredMethod("K");
   if(mGetCid.getReturnType()!=long.class)throw new NoSuchMethodException("PhotoStorageBundle.K");
   mGetCid.setAccessible(true);
   Class<?> x0=type(clsName("PhotoBaseContext.java",CAM+".module.photobase.x0"));
   Method addPap=findMethodBySig(x0,"X0",void.class,List.class,boolean.class,boolean.class);
   hook(addPap).intercept(chain->{
    try{
     Object listObj=chain.getArg(0);
     ShotFilter sf=lastFilter;
     long now=SystemClock.elapsedRealtime();
     if(listObj instanceof List&&sf!=null&&(now-sf.atMs)<=30000L&&LutMath.assetForFilter(sf.type,camVer)!=null){
      if(captureFilters.size()>64){
       captureFilters.entrySet().removeIf(e->(now-e.getValue().atMs)>60000L);
       if(captureFilters.size()>64)captureFilters.clear();
      }
      for(Object item:(List<?>)listObj){
       if(item==null)continue;
       long cid=(Long)mGetCid.invoke(item);
       captureFilters.put(cid,sf);
       if(diag)record("PAP_ADD cid="+cid+" type="+sf.type+" int="+sf.intensity);
      }
     }
    }catch(Throwable t){event("PAP_FAIL add "+t.getClass().getSimpleName()+" "+t.getMessage());}
    return chain.proceed();
   });
   event("REGISTER x0.X0");
  });
  attempt("pap complete",()->{
   Class<?> vResultCls=type("com.vivo.vivo3rdalgoservice.datastruct.VResult");
   Method mGetExtra=vResultCls.getMethod("getExtraInfo");
   Class<?> compCls=type("com.vivo.vivo3rdalgoservice.CaptureResultComposition");
   Method mGetMeta=compCls.getMethod("getMetadata",String.class);
   String baiName=clsName("BaseProcessRequestCallback.java",camVer==62?"t9.i":"ba.i");
   Class<?> baiCls=type(baiName);
   Method onDone=baiCls.getDeclaredMethod("onProcessCompleted",int.class,vResultCls);
   Method tmpQefGet=null,tmpQefNotify=null;Constructor<?> tmpMiCtor=null;
   try{
    Class<?> qefCls=type(clsName("GalleryConnectWrapper.java",camVer==62?"ie.f":"qe.f"));
    Class<?> miCls=type(CAM+".storage_ext.model.MediaInfo");
    tmpQefGet=findMethodBySig(qefCls,"o",qefCls);
    tmpQefNotify=findMethodBySig(qefCls,camVer==62?"w":"x",null,miCls);
    tmpMiCtor=miCls.getDeclaredConstructor(Uri.class,Bundle.class);
   }catch(Throwable ignored){}
   final Method mQefGet=tmpQefGet,mQefNotify=tmpQefNotify;
   final Constructor<?> cMediaInfo=tmpMiCtor;
   hook(onDone).intercept(chain->{
    try{
     Object vres=chain.getArg(1);
     Object extra=vres!=null?mGetExtra.invoke(vres):null;
     if(extra!=null){
      Object stageObj=mGetMeta.invoke(extra,"storageStage");
      String stage=stageObj instanceof String?(String)stageObj:null;
      Object cidObj=mGetMeta.invoke(extra,"captureId");
      if(diag&&("onStoreCompleted".equals(stage)||"onLivePhotoPackCompleted".equals(stage))){
       record("PAP_CB stage="+stage+" cid="+cidObj);
      }
      if("onStoreCompleted".equals(stage)){
       Object mbObj=mGetMeta.invoke(extra,"storageCompleteModel");
       if(mbObj instanceof Bundle&&appCtx!=null){
        Bundle mb=(Bundle)mbObj;
        long cid=cidObj instanceof Number?((Number)cidObj).longValue():mb.getLong("captureId",-1L);
        ShotFilter sf=cid>=0?captureFilters.get(cid):null;
        String src=sf!=null?"CID":null;
        if(sf==null){
         ShotFilter lf=lastFilter;
         if(lf!=null&&(SystemClock.elapsedRealtime()-lf.atMs)<=30000L){sf=lf;src="CMD";}
        }
        if(sf!=null&&LutMath.assetForFilter(sf.type,camVer)!=null&&sf.intensity>0.001f){
         Uri uri=mb.getParcelable("uri");
         String path=mb.getString("path");
         boolean isTemp=mb.getBoolean("isTempFile",false);
         String lp=path!=null?path.toLowerCase(Locale.US):null;
         boolean skipFmt=lp!=null&&(lp.endsWith(".dng")||lp.endsWith(".heic")||lp.endsWith(".heif"));
         if(!skipFmt){
          String dkey=cid+":"+isTemp+":"+(path!=null?path:String.valueOf(uri));
          if(processedPap.size()>64)processedPap.clear();
          if(processedPap.add(dkey)){
           byte[] raw=null;
           if(uri!=null){
            try(InputStream in=appCtx.getContentResolver().openInputStream(uri)){
             if(in!=null)raw=PhotoLut.readAll(in);
            }catch(Throwable ignored){}
           }
           if(raw==null&&path!=null){
            try(InputStream in=new FileInputStream(path)){raw=PhotoLut.readAll(in);}catch(Throwable ignored){}
           }
           if(raw!=null&&raw.length>=4&&raw[0]==(byte)0xFF&&raw[1]==(byte)0xD8){
            long t0=SystemClock.elapsedRealtime();
            byte[] out=PhotoLut.processJpeg(appCtx,raw,sf.type,sf.intensity);
            if(out!=null){
             String via=null;
             if(uri!=null){
              try(OutputStream os=appCtx.getContentResolver().openOutputStream(uri,"wt")){
               if(os!=null){os.write(out);os.flush();via="URI";}
              }catch(Throwable ignored){}
             }
             if(via==null&&path!=null){
              try(OutputStream os=new FileOutputStream(path)){os.write(out);os.flush();via="FILE";}catch(Throwable ignored){}
             }
             if(via!=null){
              if(uri!=null){
               try{
                ContentValues cv=new ContentValues();
                cv.put(MediaStore.Images.Media.SIZE,out.length);
                cv.put(MediaStore.Images.Media.DATE_MODIFIED,System.currentTimeMillis()/1000L);
                appCtx.getContentResolver().update(uri,cv,null,null);
                appCtx.getContentResolver().notifyChange(uri,null);
               }catch(Throwable ignored){}
              }
              if(path!=null){
               try{MediaScannerConnection.scanFile(appCtx,new String[]{path},new String[]{"image/jpeg"},null);}catch(Throwable ignored){}
              }
              boolean notified=false;
              if(!isTemp&&uri!=null&&mQefGet!=null&&mQefNotify!=null&&cMediaInfo!=null){
               try{
                Object gf=mQefGet.invoke(null);
                if(gf!=null){mQefNotify.invoke(gf,cMediaInfo.newInstance(uri,new Bundle()));notified=true;}
               }catch(Throwable ignored){}
              }
              mb.putLong("mFileLength",out.length);
              for(String k:new String[]{"thumbnail","vifImageBitmap"}){
               try{
                Object bo=mb.getParcelable(k);
                if(bo instanceof Bitmap){
                 Bitmap nb=PhotoLut.applyBitmap(appCtx,(Bitmap)bo,sf.type,sf.intensity);
                 if(nb!=bo)mb.putParcelable(k,nb);
                }
               }catch(Throwable ignored){}
              }
              if(diag)record("PAP_SAVE cid="+cid+" temp="+isTemp+" via="+via+" src="+src+" type="+sf.type+" int="+sf.intensity+" in="+raw.length+" out="+out.length+" trail="+(raw.length-JpegSplice.findPrimaryEnd(raw))+" notify="+(notified?1:0)+" ms="+(SystemClock.elapsedRealtime()-t0));
             }else{
              event("PAP_FAIL write cid="+cid+" uri="+(uri!=null)+" path="+(path!=null));
             }
            }
           }else if(diag){
            record("PAP_FAIL read cid="+cid+" len="+(raw==null?-1:raw.length)+" uri="+(uri!=null)+" path="+(path!=null));
           }
          }
         }
        }
       }
      }
     }
    }catch(Throwable t){event("PAP_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());}
    return chain.proceed();
   });
   event("REGISTER "+baiName+".onProcessCompleted");
  });
 }
 private void watermarkList()throws Exception{
  for(String suffix:new String[]{"","$$MEAT"}){
   attempt("support"+suffix,()->{
    Method m=type(CAM+".featureconfig.FeatureConfig_meat_"+activeDevice+suffix).getDeclaredMethod("supportWatermarkTmpl");
    if(m.getReturnType()!=String[].class)throw new NoSuchMethodException();
    after(m,p->{
     String[] a=(String[])p.getResult();if(a==null)return;
     if(Arrays.asList(a).contains(GEO)){event("HIT geo stock"+suffix);return;}
     String[] b=Arrays.copyOf(a,a.length+1);b[a.length]=GEO;p.setResult(b);event("HIT geo added"+suffix);
    });
   });
  }
 }
 @SuppressWarnings("unchecked")
 private void pool()throws Exception{
  Class<?> t=type(WM+"WMOnlineTempl");
  Field f=type(WM+"WatermarkOnlinePool").getField("onLinePool");
  Constructor<?> copy=t.getConstructor(t);
  Method photo=t.getMethod("isPhoto"),select=t.getMethod("setSelected",boolean.class),resource=t.getMethod("setResourceFile",String.class);
  after(type(WM+"WatermarkOnlineJSON").getDeclaredMethod("strToTmpl",String.class),p->{
   if(!(p.getResult() instanceof LinkedHashMap))return;
   Map<String,Object> map=(Map<String,Object>)p.getResult();
   if(!map.containsKey("DEFAULT_PHOTO"))return;
   if(map.containsKey(GEO)){event("HIT geo present");return;}
   Object base=((Map<?,?>)f.get(null)).get(GEO);
   if(!t.isInstance(base)||!Boolean.TRUE.equals(photo.invoke(base))){event("NO_LOCAL_TEMPLATE");return;}
   Object x=copy.newInstance(base);select.invoke(x,false);resource.invoke(x,"");
   Map<String,Object> fresh=new LinkedHashMap<>(map);fresh.put(GEO,x);p.setResult(fresh);event("HIT geo restored");
  });
 }
 private final ConcurrentHashMap<String,byte[]> baseLutCache=new ConcurrentHashMap<>();
 private byte[] loadBaseLutBytes(String id){
  byte[] cached=baseLutCache.get(id);
  if(cached!=null)return cached;
  String asset=VideoLut.basePngAsset(id);
  Context ctx=appCtx;
  if(asset==null||ctx==null)return null;
  Bitmap bmp=null;
  try(InputStream in=ctx.getAssets().open(asset)){
   BitmapFactory.Options opts=new BitmapFactory.Options();
   opts.inScaled=false;
   opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
   opts.inPreferredColorSpace=null;
   bmp=BitmapFactory.decodeStream(in,null,opts);
   if(bmp==null||bmp.getWidth()!=1024||bmp.getHeight()!=32)return null;
   int[] px=new int[1024*32];
   bmp.getPixels(px,0,1024,0,0,1024,32);
   byte[] out=VideoLut.resampleStripTo33Float32(px);
   if(out==null)return null;
   baseLutCache.putIfAbsent(id,out);
   return baseLutCache.get(id);
  }catch(Throwable t){
   event("VID_BASE_FAIL load "+id+" "+t.getClass().getSimpleName());
   return null;
  }finally{
   if(bmp!=null)bmp.recycle();
  }
 }
 private void videoStyle()throws Exception{
  ThreadLocal<Integer> hideMergeFilm=new ThreadLocal<>();
  Class<?> fcCommon=type(CAM+".featureconfig.FeatureConfig_common");
  Method mMerge=fcCommon.getDeclaredMethod("isSupportMultiStyleMergeFilm");
  hook(mMerge).intercept(chain->{
   Object orig=chain.proceed();
   Integer depth=hideMergeFilm.get();
   if(depth!=null&&depth>0)return orig;
   Object self=chain.getThisObject();
   if(self!=null&&activeDevice!=null&&self.getClass().getName().contains(activeDevice)){
    event("HIT mergeFilm original="+orig);
    return Boolean.TRUE;
   }
   return orig;
  });
  deoptimize(mMerge);
  event("REGISTER mergeFilm");

  java.util.function.BiConsumer<Method,String> wrapStock=(m,name)->{
   m.setAccessible(true);
   boolean isSurf="GLRenderController.getPreviewStreamSurface".equals(name);
   hook(m).intercept(chain->{
    Integer prev=hideMergeFilm.get();
    hideMergeFilm.set(prev==null?1:prev+1);
    if(isSurf&&diag)event("HIT vid surface stock");
    try{return chain.proceed();}
    finally{if(prev==null)hideMergeFilm.remove();else hideMergeFilm.set(prev);}
   });
   deoptimize(m);
   event("REGISTER stock "+name);
  };
  attempt("stock GLRenderController.getPreviewStreamSurface",()->wrapStock.accept(
   type(CAM+".glrender.GLRenderController").getDeclaredMethod("getPreviewStreamSurface",int.class),
   "GLRenderController.getPreviewStreamSurface"));
  String clsW=clsName("VideoBaseContext.java",camVer==62?"x9.w":"fa.w");
  String clsL=clsName("NormalVideoContext.java",camVer==62?"xa.l":"fb.l");
  String clsD=clsName("AdvancedModuleUtil.java",camVer==62?"i9.d":"q9.d");
  attempt("stock "+clsW+".v2",()->wrapStock.accept(
   type(clsW).getDeclaredMethod("v2"),
   clsW+".v2"));
  attempt("stock "+clsL+".b3",()->wrapStock.accept(
   findMethodBySig(type(clsL),"b3",void.class,type(CAM+".mediacodec.api.VMediaEncoderParam$Builder")),
   clsL+".b3"));
  attempt("stock "+clsD+".c",()->wrapStock.accept(
   findMethodBySig(type(clsD),"c",android.util.Range.class,String.class,String.class,String.class,int.class,int.class,android.util.Range.class,String.class,boolean.class,boolean.class),
   clsD+".c"));

  Class<?> multiCls=type(CAM+".additionnew.movielut.MultiStyleLutAddition");
  Class<?> previewCls=type(CAM+".cameradevice.api.param.PreviewParam");
  Class<?> entityCls=type(CAM+".entity.MovieLutDataEntity");
  Class<?> extraCls=type(CAM+".entity.MovieLutDataEntity$MovieLutExtra");

  Class<?> dbCls=type(CAM+".featureconfig.configuration.database.MovieLutDateBase");
  Field fFilmList=dbCls.getField("video_movie_lut_film_names_string");
  java.util.concurrent.atomic.AtomicBoolean patchedList=new java.util.concurrent.atomic.AtomicBoolean();
  Runnable patchFilmList=()->{
   if(patchedList.compareAndSet(false,true)){
    try{fFilmList.set(null,VideoLut.FILM_STYLES);event("HIT film list 6");}
    catch(Throwable t){event("VID_LIST_FAIL "+t.getClass().getSimpleName());}
   }
  };
  Method mGetFilmNames=dbCls.getDeclaredMethod("getMultiStyleFilmNames",boolean.class);
  hook(mGetFilmNames).intercept(chain->{
   patchFilmList.run();
   return VideoLut.FILM_STYLES;
  });
  Method mGetMergeNames=dbCls.getDeclaredMethod("getMultiStyleNamesStringMerge",boolean.class);
  hook(mGetMergeNames).intercept(chain->{
   patchFilmList.run();
   return chain.proceed();
  });
  event("REGISTER film list 6");

  Class<?> mgrCls=type(CAM+".additionnew.videoLogLut.MovieLutParamsManager");
  Method mCreateShm=type(CAM+".utils.module.video.LutFileUtil").getDeclaredMethod("createSharedMemory",byte[].class,int.class);
  mCreateShm.setAccessible(true);
  Method mGetFilm=mgrCls.getDeclaredMethod("getFilmLutFdParams",String.class,boolean.class);
  mGetFilm.setAccessible(true);
  hook(mGetFilm).intercept(chain->{
   Object res=chain.proceed();
   if(res!=null)return res;
   try{
    String id=(String)chain.getArg(0);
    boolean dolby=Boolean.TRUE.equals(chain.getArg(1));
    String entry=VideoLut.filmAsset(id,dolby);
    if(entry==null)return null;
    byte[] bytes=VideoLut.readBundledLut(moduleApk,entry);
    Object lutData=bytes!=null?mCreateShm.invoke(null,bytes,bytes.length):null;
    if(diag)record("VID_FILM_LUT id="+id+" dolby="+dolby+" bytes="+(bytes==null?-1:bytes.length)+" ok="+(lutData!=null));
    return lutData;
   }catch(Throwable t){
    event("VID_FILM_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());
    return null;
   }
  });
  deoptimize(mGetFilm);
  event("REGISTER getFilmLutFdParams");

  if(diag){
   attempt("setFilmLutData diag",()->{
    Class<?> camCtl=type(CAM+".cameradevice.api.ICameraController");
    Method mSetFilm=mgrCls.getDeclaredMethod("setFilmLutData",camCtl,String.class,boolean.class);
    after(mSetFilm,"MovieLutParamsManager.setFilmLutData",p->record("VID_SET_FILM id="+p.args[1]+" dolby="+p.args[2]+" ok="+p.result));
   });
  }

  attempt("video base lut 5207/5219",()->{
   Class<?> camCtl=type(CAM+".cameradevice.api.ICameraController");
   Field fId=findField(entityCls,"id");
   Field fCamera=findField(multiCls,"mCamera");
   Method mGetEntity=multiCls.getDeclaredMethod("getMovieLutDataEntity");
   mGetEntity.setAccessible(true);
   Method mSetLutData=mgrCls.getDeclaredMethod("setLutData",camCtl,Object.class);
   Method mGetMovie=mgrCls.getDeclaredMethod("getMovieLutFdParams",entityCls);
   mGetMovie.setAccessible(true);
   hook(mGetMovie).intercept(chain->{
    Object res=chain.proceed();
    if(res!=null)return res;
    try{
     Object entity=chain.getArg(0);
     String id=entity!=null?(String)fId.get(entity):null;
     if(VideoLut.basePngAsset(id)==null)return null;
     byte[] bytes=loadBaseLutBytes(id);
     Object lutData=bytes!=null?mCreateShm.invoke(null,bytes,bytes.length):null;
     if(diag)record("VID_BASE_SHM id="+id+" ok="+(lutData!=null));
     return lutData;
    }catch(Throwable t){
     event("VID_BASE_FAIL shm "+t.getClass().getSimpleName()+" "+t.getMessage());
     return null;
    }
   });
   deoptimize(mGetMovie);

   Method mUpdateBase=multiCls.getDeclaredMethod("updateMovieLutRequest",previewCls);
   mUpdateBase.setAccessible(true);
   hook(mUpdateBase).intercept(chain->{
    try{
     Object self=chain.getThisObject();
     Object entity=self!=null?mGetEntity.invoke(self):null;
     String id=entity!=null?(String)fId.get(entity):null;
     if(id!=null&&VideoLut.basePngAsset(id)!=null){
      Object cam=fCamera.get(self);
      Object ok=cam!=null?mSetLutData.invoke(null,cam,entity):Boolean.FALSE;
      if(diag)record("VID_BASE_LUT id="+id+" ok="+ok);
     }
    }catch(Throwable t){
     event("VID_BASE_FAIL req "+t.getClass().getSimpleName()+" "+t.getMessage());
    }
    return chain.proceed();
   });
   deoptimize(mUpdateBase);

   Field fExtra=findField(entityCls,"extra");
   Field fCurLvl=findField(extraCls,"currentLevel");
   Method mGetParam=multiCls.getDeclaredMethod("getVideoMovieLutPreviewParam",entityCls);
   mGetParam.setAccessible(true);
   hook(mGetParam).intercept(chain->{
    Object res=chain.proceed();
    try{
     Object entity=chain.getArg(0);
     String id=entity!=null?(String)fId.get(entity):null;
     if(res instanceof int[]){
      int[] arr=(int[])res;
      if(arr.length>=1&&id!=null&&VideoLut.basePngAsset(id)!=null){
       arr[0]=VideoLut.withSharedMem33Flag(arr[0]);
       if(diag)record("VID_BASE_PARAM id="+id+" p0=0x"+Integer.toHexString(arr[0]));
      }else if(arr.length>=3&&(arr[0]&0x30000000)==0&&arr[0]>0&&arr[1]==0&&arr[2]==0){
       Object extra=entity!=null?fExtra.get(entity):null;
       int cur=extra!=null?fCurLvl.getInt(extra):100;
       int lvl=cur>0?cur:100;
       arr[1]=lvl;
       arr[2]=lvl;
       if(diag)record("VID_STYLE_LVL id="+id+" p="+Arrays.toString(arr));
      }
     }
    }catch(Throwable t){
     event("VID_BASE_FAIL param "+t.getClass().getSimpleName()+" "+t.getMessage());
    }
    return res;
   });
   deoptimize(mGetParam);
   event("REGISTER video base lut 5207/5219");
  });
 }
}
