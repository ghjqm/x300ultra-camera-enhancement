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
 private final Object ioLock=new Object();
 private volatile Thread.UncaughtExceptionHandler prevCrashHandler;
 private final Thread.UncaughtExceptionHandler crashHandler=(t,e)->{
  try{
   StringWriter sw=new StringWriter();
   e.printStackTrace(new PrintWriter(sw));
   String ts=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.US).format(new Date());
   lines.add(ts+" "+android.os.Process.myPid()+" CRASH thread="+t.getName()+"\n"+sw.toString());
   flushLinesSync();

  }catch(Throwable ignored){}
  Thread.UncaughtExceptionHandler prev=prevCrashHandler;
  if(prev!=null&&prev!=this.crashHandler)prev.uncaughtException(t,e);
 };
 private final java.util.concurrent.atomic.AtomicBoolean ctxInited=new java.util.concurrent.atomic.AtomicBoolean();
 private volatile File privFile;
 volatile Context appCtx;
 private volatile String moduleApk;
 private final Map<Object,Boolean> sceneryParams=Collections.synchronizedMap(new WeakHashMap<>());
 private final PhotoSafety photos=new PhotoSafety();
 boolean diag;
 private ClassLoader cl;
 private void appendToFile(File f,List<String> batch){
  if(f==null||batch.isEmpty())return;
  File parent=f.getParentFile();
  if(parent!=null&&!parent.exists())parent.mkdirs();
  if(f.exists()&&f.length()>524288L){
   File bak=new File(parent,f.getName()+".prev");
   if(bak.exists())bak.delete();
   f.renameTo(bak);
  }
  try(PrintWriter out=new PrintWriter(new FileWriter(f,true))){
   for(String l:batch)out.println(l);
   out.flush();
  }catch(Exception e){
   throw new RuntimeException(e);
  }
 }
 private Uri publicLog;
 private long publicBytes;
 private void publishLog(List<String> batch)throws Exception{
  Context ctx=appCtx;
  if(!diag||ctx==null)return;
  ContentResolver resolver=ctx.getContentResolver();
  String name=CAM.equals(ctx.getPackageName())?"camera-log.txt":"gallery-log.txt";
  String folder="Download/X300CameraPro/";
  if(publicLog==null){
   Uri downloads=MediaStore.Downloads.EXTERNAL_CONTENT_URI;
   try(android.database.Cursor c=resolver.query(downloads,new String[]{"_id","_size"},
      "relative_path=? AND _display_name=? AND owner_package_name=?",new String[]{folder,name,ctx.getPackageName()},null)){
    if(c!=null&&c.moveToFirst()){
     publicLog=android.content.ContentUris.withAppendedId(downloads,c.getLong(0));
     publicBytes=c.getLong(1);
    }
   }
   if(publicLog==null){
    ContentValues v=new ContentValues();
    v.put(MediaStore.Downloads.DISPLAY_NAME,name);
    v.put(MediaStore.Downloads.RELATIVE_PATH,folder);
    v.put(MediaStore.Downloads.MIME_TYPE,"text/plain");
    publicLog=resolver.insert(downloads,v);
    publicBytes=0;
   }
  }
  if(publicLog==null)throw new IOException("Downloads unavailable");
  StringBuilder text=new StringBuilder();
  for(String msg:batch)text.append(msg).append('\n');
  byte[] data=text.toString().getBytes("UTF-8");
  boolean rotate=publicBytes+data.length>524288;
  try(OutputStream os=resolver.openOutputStream(publicLog,rotate?"wt":"wa")){
   if(os==null)throw new IOException("Downloads unavailable");
   os.write(data);
   publicBytes=(rotate?0:publicBytes)+data.length;
  }
 }
 private void flushLinesSync(){
  synchronized(ioLock){
   List<String> batch=new ArrayList<>();
   String l;
   while((l=lines.poll())!=null)batch.add(l);
   if(batch.isEmpty())return;
   if(privFile!=null)try{appendToFile(privFile,batch);}catch(Throwable ignored){}
   if(diag){
    for(String line:batch)try{log(line.contains(" CRASH ")||line.contains(" VID_THROW ")?6:4,"X300U",line);}catch(Throwable ignored){}
    try{publishLog(batch);}catch(Throwable t){
     publicLog=null;
     try{log(6,"X300U","Downloads "+t.getClass().getSimpleName());}catch(Throwable ignored){}
    }
   }
  }
 }
 private void writeLine(String msg){
  String ts=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.US).format(new Date());
  if(lines.size()>=512)lines.poll();
  lines.add(ts+" "+android.os.Process.myPid()+" "+msg);
  if(privFile!=null)writer.execute(this::flushLinesSync);
 }
 private void installCrashHandler(){
  if(!diag)return;
  Thread.UncaughtExceptionHandler cur=Thread.getDefaultUncaughtExceptionHandler();
  if(cur!=crashHandler){
   prevCrashHandler=cur;
   Thread.setDefaultUncaughtExceptionHandler(crashHandler);
  }
 }
 private void initLogContext(Context ctx,String pkg){
  if(ctx==null)return;
  appCtx=ctx;
  if(!diag)return;
  try{
   File d=ctx.getExternalFilesDir(null);
   if(d!=null){d.mkdirs();privFile=new File(d,"x300u-log.txt");}
  }catch(Throwable ignored){}
  installCrashHandler();
  if(ctxInited.compareAndSet(false,true)){
   record("ATTACH "+pkg+" mod=0.5.22.14 dev="+Build.DEVICE+" model="+Build.MODEL+" rom="+Build.DISPLAY);
   writer.execute(this::flushLinesSync);
  }
 }
 void event(String msg){
  if(!diag||seen.size()>=512||!seen.add(msg))return;
  if(diag)writeLine(msg);
 }
 void record(String msg){
  if(diag)writeLine(msg);
 }
 Class<?> type(String n)throws Exception{return Class.forName(n,false,cl);}
 static Field findField(Class<?> cls,String name)throws NoSuchFieldException{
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
 void hookMethod(Method m,XposedInterface.Hooker h){hook(m).intercept(h);}
 void deoptMethod(Method m){deoptimize(m);}
 private boolean compat;
 private volatile Map<String,String> dexClasses=Collections.emptyMap();
 String clsName(String sourceFile,String fallback){
  String v=dexClasses.get(sourceFile);
  if(compat&&v==null)throw new IllegalStateException("Unmapped "+sourceFile);
  return v!=null?v:fallback;
 }
 static Method findMethodBySig(Class<?> cls,String preferred,Class<?> ret,Class<?>... params)throws NoSuchMethodException{
  try{
   Method m=cls.getDeclaredMethod(preferred,params);
   if(ret==null||m.getReturnType()==ret)return m;
  }catch(NoSuchMethodException ignored){}
  Method found=null;
  for(Method m:cls.getDeclaredMethods()){
   if((ret==null||m.getReturnType()==ret)&&Arrays.equals(m.getParameterTypes(),params)){
    if(found!=null)throw new NoSuchMethodException("Ambiguous "+cls.getName()+"."+preferred);
    found=m;
   }
  }
  if(found==null)throw new NoSuchMethodException(cls.getName()+"."+preferred);
  return found;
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
 volatile int camVer;
 volatile String activeDevice;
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
   if(!eligible(ml)){
    event("UNSUPPORTED "+pkg+" dev="+Build.DEVICE+" active="+effDev+" pref="+devPref);
    return;
   }
   activeDevice=effDev;
   compat=ml==MATCH_COMPAT;
   if(CAM.equals(pkg)){
    camVer=cameraVersion(effDev,p.getApplicationInfo().sourceDir);
   }
   cl=p.getClassLoader();
   moduleApk=getModuleApplicationInfo()!=null?getModuleApplicationInfo().sourceDir:null;
   int b=configV2(prefs.getString(KEY_V2,null),prefs.getString("photo_v1",null),prefs.getString(KEY,""));
   int extMask=CAM.equals(pkg)?WatermarkConfig.parseExtMask(prefs.getString(WatermarkConfig.KEY_EXT_MASK,null)):0;
   String modelText=CAM.equals(pkg)?WatermarkConfig.sanitizeModelText(prefs.getString(WatermarkConfig.KEY_MODEL_TEXT,null)):"";
   diag=(b&16)!=0;
   if(diag||(CAM.equals(pkg)&&(b&36)!=0)){
    after(Application.class.getDeclaredMethod("attach",Context.class),q->{
     Context ctx=(Context)q.args[0];
     if(ctx!=null&&pkg.equals(ctx.getPackageName()))initLogContext(ctx,pkg);
    });
    after(Application.class.getDeclaredMethod("onCreate"),q->{
     if(q.thisObject instanceof Context){
      Context ctx=(Context)q.thisObject;
      if(pkg.equals(ctx.getPackageName()))initLogContext(ctx,pkg);
     }
    });
   }
   if(b==0&&extMask==0&&modelText.isEmpty())return;
   event("CONFIG "+pkg+" bits="+b+" dev="+activeDevice+" pref="+devPref+(CAM.equals(pkg)?" ver="+camVer+" ext="+extMask+" logo="+modelText.codePointCount(0,modelText.length()):"")+" match="+(ml==MATCH_EXACT?"exact":"compat"));
   if(compat&&CAM.equals(pkg)&&(b&36)!=0){
    dexClasses=DexLocator.locate(p.getApplicationInfo().sourceDir,DexLocator.CAMERA_SOURCES);
    event("COMPAT mapped="+dexClasses.size());
   }
   if(GAL.equals(pkg)){
    attempt("gallery switch",()->{
     Method read=findMethodBySig(type("com.vivo.commonlibrary.configs.CommonSwitchDataManager"),"i",boolean.class,Context.class,String.class);
     after(read,r->{
      if(((b&1)!=0&&"500017".equals(r.args[1]))||((b&2)!=0&&"500022".equals(r.args[1]))){
       event("HIT switch "+r.args[1]+" original="+r.result);r.setResult(true);
      }
     });
    });
    if(!compat&&(b&1)!=0)attempt("500017",()->gallery("j0","500017"));
    if(!compat&&(b&2)!=0)attempt("500022",()->gallery("k0","500022"));
   }else{
    if((b&4)!=0){attempt("basic",this::basic);attempt("style modes",this::styleModes);attempt("photo lut",this::photoLut);}
    List<String> wmWanted=WatermarkConfig.activeTemplates((b&8)!=0,extMask);
    if(!wmWanted.isEmpty())attempt("watermark ext",()->WatermarkExt.installTemplates(this,wmWanted));
    boolean addressOptIn=(extMask&WatermarkConfig.EXT_SIGNIN_ADDRESS)!=0;
    if(wmWanted.contains("SIGNIN_PHOTO")||addressOptIn){
     attempt("wm signin",()->new SigninFallback(this,addressOptIn));
     attempt("wm signin modes",()->new SigninModes(this,p.getApplicationInfo().sourceDir));
    }
    if(!modelText.isEmpty())attempt("watermark logo text",()->WatermarkExt.installModelText(this,modelText));
    if((b&32)!=0){
     attempt("video lut order",this::installVideoLutOrderFix);
     if(DEV_U.equals(activeDevice))attempt("video style",this::videoStyleUltra);
     else attempt("video style mtk",()->MtkVideoStyle.install(this));
    }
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
     boolean created=!seCls.isInstance(extra);
     if(created){
      extra=seCtor.newInstance(item);
      mSetExtra.invoke(item,extra);
     }
     fGl.setInt(extra,1);
     fStyleVal.setInt(extra,0);
     fNoPkg.setInt(extra,1);
     int defLvl=styleSynthDefaultLevel(id);
     fDefLvl.setInt(extra,defLvl);
     int curLvl=created?defLvl:styleSynthInitialLevel(fCurLvl.getInt(extra),id);
     fCurLvl.setInt(extra,curLvl);
     event("STYLE_DAO_INIT id="+id+" def="+defLvl+" cur="+curLvl);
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
   for(String name:new String[]{"COLOR_STYLE_SET","COLOR_STYLE_SET_X300","COLOR_STYLE_SET_V5","COLOR_STYLE_SET_V6","STYLE_SCENERY_REMOSAIC_FOR_RULE_STATE"}){
    try{
     Field f=sdb.getDeclaredField(name);
     f.setAccessible(true);
     Object cur=f.get(null);
     if(cur instanceof List)f.set(null,withStyleBasicCategory((List<?>)cur));
    }catch(Throwable ignored){}
   }
  });
  attempt("style gl night",()->{
   String targetCls=clsName("NightStyleFilterTypeInfoBuilder.java",camVer>=62?"b8.b":"j8.b");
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
       event("STYLE_GL_NIGHT id="+id+" asset="+asset);
      }
     }
    }catch(Throwable t){event("SKIP "+targetCls+".<init> "+t.getClass().getSimpleName());}
    return res;
   });
   event("REGISTER "+targetCls+".<init>");
  });
  attempt("style gl portrait",()->{
   String targetCls=clsName("PortraitStyleFilterTypeInfoBuilder.java",camVer>=62?"d8.b":"l8.b");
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
       event("STYLE_GL_PORTRAIT id="+id+" asset="+asset);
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
  attempt("style gl render",()->{
   Class<?> faCls=type(CAM+".additionnew.filter.FilterAddition");
   Class<?> modeCls=type(CAM+".additionnew.filter.FilterAddition$StyleFilterRenderMode");
   Object tmpSession=null,tmpSetting=null;
   for(Object c:modeCls.getEnumConstants()){
    String name=((Enum<?>)c).name();
    if("SESSION_CREATE".equals(name))tmpSession=c;
    else if("SETTING_CHANGE".equals(name))tmpSetting=c;
   }
   if(tmpSession==null||tmpSetting==null)throw new NoSuchFieldException("StyleFilterRenderMode");
   final Object sessionCreate=tmpSession,settingChange=tmpSetting;
   Method mSetStyleRender=faCls.getDeclaredMethod("setStyleFilterRenderRequest",boolean.class,modeCls);
   mSetStyleRender.setAccessible(true);
   Field fSm=findField(faCls,"mSettingManager");
   Class<?> sdeCls=type(CAM+".entity.StyleDataEntity");
   Class<?> bdCls=type(CAM+".entity.BaseData");
   Field fSdeId=findField(sdeCls,"id");
   Method mGetRealId=faCls.getDeclaredMethod("getRealId",bdCls);
   mGetRealId.setAccessible(true);
   hook(mSetStyleRender).intercept(chain->{
    if(chain.getArg(1)==settingChange)try{
     Object self=chain.getThisObject();
     Object sm=self!=null?fSm.get(self):null;
     if(sm!=null){
      Object modIdObj=sm.getClass().getMethod("getCurrentModuleId").invoke(sm);
      Object modId=modIdObj!=null?modIdObj.getClass().getMethod("getModuleId").invoke(modIdObj):null;
      if(modId instanceof String&&styleMode((String)modId)){
       Object pref=sm.getClass().getMethod("findCameraPreferenceFromKey",String.class).invoke(sm,"pref_custom_style_key");
       Object entity=null;
       if(pref!=null){
        Object val=pref.getClass().getMethod("getValue").invoke(pref);
        if(val!=null)entity=pref.getClass().getMethod("getPreferenceDataByID",String.class).invoke(pref,val);
        if(entity==null)entity=pref.getClass().getMethod("getCurrentData").invoke(pref);
       }
       if(entity!=null&&sdeCls.isInstance(entity)){
        Object realId=mGetRealId.invoke(self,entity);
        if(realId==null)realId=fSdeId.get(entity);
        if(isStyleSynth(realId)){
         event("STYLE_RENDER_PROMOTE mode="+modId+" id="+realId);
         return chain.proceed(new Object[]{chain.getArg(0),sessionCreate});
        }
       }
      }
     }
    }catch(Throwable t){event("SKIP FilterAddition.setStyleFilterRenderRequest "+t.getClass().getSimpleName());}
    return chain.proceed();
   });
   deoptimize(mSetStyleRender);
   event("REGISTER FilterAddition.setStyleFilterRenderRequest");
  });
  attempt("style gl renderType",()->{
   Class<?> glConst=type(CAM+".constant.glrender.a");
   final String keyA=(String)glConst.getField("a").get(null);
   final String keyD=(String)glConst.getField("d").get(null);
   Class<?> glCtrl=type(CAM+".glrender.GLRenderController");
   Class<?> paramTypeCls=type(CAM+".constant.glrender.RenderParameterType");
   Class<?> reqTypeCls=type(CAM+".constant.glrender.RenderRequestType");
   Object tmpReqPortrait=null,tmpReqNight=null;
   Object[] reqConsts=reqTypeCls.getEnumConstants();
   if(reqConsts!=null)for(Object c:reqConsts){
    String name=((Enum<?>)c).name();
    if("PREVIEW_PORTRAIT_STYLE_FILTER_RENDER_REQUEST".equals(name))tmpReqPortrait=c;
    else if("PREVIEW_NIGHT_STYLE_FILTER_RENDER_REQUEST".equals(name))tmpReqNight=c;
   }
   final Object reqPortrait=tmpReqPortrait,reqNight=tmpReqNight;
   final java.util.concurrent.atomic.AtomicReference<String> lastPreviewReq=new java.util.concurrent.atomic.AtomicReference<>("");
   final ThreadLocal<Boolean> promoting=new ThreadLocal<>();
   Method mSetParam=glCtrl.getDeclaredMethod("setRenderParameter",paramTypeCls,Object[].class);
   Method mSetReq=glCtrl.getDeclaredMethod("setPreviewRenderRequest",reqTypeCls,Object[].class);
   hook(mSetReq).intercept(chain->{
    try{
     String typeName=String.valueOf(chain.getArg(0));
     lastPreviewReq.set(typeName);
     if(typeName.contains("PORTRAIT_STYLE_FILTER")&&chain.getArg(1) instanceof Object[]){
      Object[] arr=(Object[])chain.getArg(1);
      if(arr.length>=1&&arr[0] instanceof Map){
       @SuppressWarnings("unchecked") Map<Object,Object> map=(Map<Object,Object>)arr[0];
       Object id=map.get(keyA);
       if(isStyleSynth(id)&&map.get(keyD)==null){
        map.put(keyD,"0");
        event("STYLE_PORTRAIT_RT id="+id);
       }
      }
     }
    }catch(Throwable t){event("SKIP GLRenderController.portraitRT "+t.getClass().getSimpleName());}
    return chain.proceed();
   });
   hook(mSetParam).intercept(chain->{
    boolean isPortraitParam=false,isNightParam=false,synth=false;
    Object id=null;
    Object[] arr=null;
    try{
     String typeName=String.valueOf(chain.getArg(0));
     isPortraitParam="PREVIEW_PORTRAIT_STYLE_FILTER_RENDER_PARAMS".equals(typeName);
     isNightParam="PREVIEW_NIGHT_STYLE_FILTER_RENDER_PARAMS".equals(typeName);
     if((isPortraitParam||isNightParam)&&chain.getArg(1) instanceof Object[]){
      arr=(Object[])chain.getArg(1);
      if(arr.length>=1&&arr[0] instanceof Map){
       @SuppressWarnings("unchecked") Map<Object,Object> map=(Map<Object,Object>)arr[0];
       id=map.get(keyA);
       if(isStyleSynth(id)){
        synth=true;
        if(isPortraitParam&&map.get(keyD)==null){
         map.put(keyD,"0");
         event("STYLE_PORTRAIT_RT id="+id);
        }
       }
      }
     }
    }catch(Throwable t){event("SKIP GLRenderController.portraitRT "+t.getClass().getSimpleName());}
    Object res=chain.proceed();
    if(synth){
     Object targetReq=isPortraitParam?reqPortrait:reqNight;
     String curReq=lastPreviewReq.get();
     if(targetReq!=null&&!Boolean.TRUE.equals(promoting.get())&&!"PREVIEW_EFFECT_ALL_RENDER_REQUEST".equals(curReq)&&(!isPortraitParam||arr.length>=2)){
      try{
       promoting.set(Boolean.TRUE);
       mSetReq.invoke(chain.getThisObject(),targetReq,(Object)arr);
       event((isPortraitParam?"STYLE_PORTRAIT_REQ":"STYLE_NIGHT_REQ")+" id="+id+" prev="+curReq);
      }catch(Throwable t){event("SKIP GLRenderController.promote "+t.getClass().getSimpleName());}
      finally{promoting.remove();}
     }
    }
    return res;
   });
   event("REGISTER GLRenderController portrait renderType");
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
   Class<?> wmh=type(clsName("FilterParameter.java",camVer>=62?"cm.h":"wm.h"));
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
 private PhotoSafety.Filter readFilter(CaptureResult result,CaptureRequest.Key<?> filter,CaptureRequest.Key<?> strength,long cid){
  try{
  if(result==null||result.getRequest()==null||filter==null||strength==null)return null;
  CaptureRequest request=result.getRequest();
  Object ft=request.get((CaptureRequest.Key<Object>)filter);
  Object fi=request.get((CaptureRequest.Key<Object>)strength);
  if(ft instanceof int[]&&((int[])ft).length==1)ft=((int[])ft)[0];
  if(fi instanceof float[]&&((float[])fi).length==1)fi=((float[])fi)[0];
  if(!(ft instanceof Integer)||!(fi instanceof Float))return null;
  int type=(Integer)ft;
  float level=(Float)fi;
  if(!(level>0.001f&&level<=1f)||!LutMath.needsPhotoOverlay(type,camVer)){
   if(!"CMD".equals(photos.pendingSource(cid)))photos.remember(cid,null,SystemClock.elapsedRealtime());
   return null;
  }
  return new PhotoSafety.Filter(type,level,SystemClock.elapsedRealtime());
  }catch(RuntimeException ex){event("REQUEST_FILTER "+ex.getClass().getSimpleName());return null;}
 }
 private void commandFilter(Class<?> param)throws Exception{
  Class<?> cmd=type("com.android.vcamera.command.function.capture.FilterCaptureCommand");
  Method exec=null;
  for(Method m:cmd.getDeclaredMethods()){
   if(!"execute".equals(m.getName())||m.getParameterCount()!=8||!m.getParameterTypes()[7].isAssignableFrom(param))continue;
   if(exec!=null)throw new NoSuchMethodException("ambiguous execute");
   exec=m;
  }
  if(exec==null)throw new NoSuchMethodException("execute");
  // VivoAlgorithmCaptureRequest.Builder(long) stores this before the command runs.
  // The hardware request's globalCaptureId is populated later on .65.
  Class<?> builder=exec.getParameterTypes()[3];
  Class<?> owner=builder.getDeclaredMethod("a").getReturnType();
  Field keyField=owner.getField("k");
  Object idKey=keyField.get(null);
  if(!"vivo.capture.capture.id".equals(keyField.getType().getMethod("a").invoke(idKey)))
   throw new NoSuchFieldException("vivo.capture.capture.id");
  Method get=builder.getDeclaredMethod("b",keyField.getType());
  get.setAccessible(true);
  Field[] fields=findFilterParamFields(param);
  // Use only an exact capture ID. Never use a global last filter or nearest timestamp.
  hook(exec).intercept(chain->{
   Object result=chain.proceed();
   try{
    Object value=chain.getArg(7);
    Object rawId=get.invoke(chain.getArg(3),idKey);
    long cid=rawId instanceof Long?(Long)rawId:-1L;
    int ft=param.isInstance(value)?fields[0].getInt(value):-1;
    float level=param.isInstance(value)?fields[1].getFloat(value):0f;
    long now=SystemClock.elapsedRealtime();
    PhotoSafety.Filter candidate=level>0.001f&&level<=1f&&LutMath.needsPhotoOverlay(ft,camVer)?
      new PhotoSafety.Filter(ft,level,now,ft==235&&sceneryParams.remove(value)!=null?"SCENERY":"CMD"):null;
    if(cid>0)photos.remember(cid,candidate,now);
    if(diag)record("FINAL_CMD cid="+cid+" type="+ft+" intensity="+level+" eligible="+(candidate!=null));
   }catch(Throwable t){event("FINAL_CMD_FAIL "+t.getClass().getSimpleName());}
   return result;
  });
  deoptimize(exec);
  event("REGISTER FilterCaptureCommand.execute");
 }
 private void photoLut()throws Exception{
  Class<?> wmh=type(clsName("FilterParameter.java",camVer>=62?"cm.h":"wm.h"));
  Constructor<?> wmhCtor=wmh.getDeclaredConstructor(int.class,float.class,int.class);
  wmhCtor.setAccessible(true);
  attempt("style capture",()->{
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
   final ThreadLocal<Object> currentParam=new ThreadLocal<>();
   if(fmSetB2!=null&&fp1Key!=null)after(fmSetB2,"scenery p1",r->{
    if(r.args[0]==fp1Key&&wmh.isInstance(r.args[1]))currentParam.set(r.args[1]);
   });
   hook(mCap).intercept(chain->{
    currentParam.remove();
    Object res=chain.proceed();
    Object stockParam=currentParam.get();
    currentParam.remove();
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
     Object entity=null;
     if(pref!=null){
      Object val=pref.getClass().getMethod("getValue").invoke(pref);
      if(val!=null)entity=pref.getClass().getMethod("getPreferenceDataByID",String.class).invoke(pref,val);
      if(entity==null)entity=pref.getClass().getMethod("getCurrentData").invoke(pref);
     }
     if(entity==null||!fSdeCls.isInstance(entity))return res;
     Object idObj=ffSdeId.get(entity);
     if(!(idObj instanceof String))return res;
     int fv=captureStyleValue((String)modId,(String)idObj);
     if(diag)record("STYLE_CAPTURE mode="+modId+" sunny="+"sunny".equals(idObj)+" mapped="+fv);
     if(fv<=0)return res;
     if(fv==235&&stockParam!=null&&findFilterParamFields(wmh)[0].getInt(stockParam)==235){
      sceneryParams.put(stockParam,true);
      return res;
     }
     int cur=(Integer)fmGetCurStyleLvl.invoke(entity);
     cur=levelOrDefault(cur,fv==235?100:styleSynthDefaultLevel((String)idObj));
     float lvl=cur/100.0f;
     fmSetB2.invoke(chain.getArg(0),fp1Key,wmhCtor.newInstance(fv,lvl,0));
     if(diag)record("STYLE_FIX mode="+modId+" id="+idObj+" type="+fv+" int="+lvl);
    }catch(Throwable t){event("STYLE_FIX_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());}
    return res;
   });
   deoptimize(mCap);
   event("REGISTER FilterAddition.configCaptureParam");
  });
  CaptureRequest.Key<?> kf=null,ki=null;
  try{
   Class<?> xmb=type(clsName("VivoCaptureRequestKey.java",camVer>=62?"dm.b":"xm.b"));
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
  attempt("command filter",()->commandFilter(wmh));
  Class<?> psb=type(CAM+".storage_ext.photo.bundle.PhotoStorageBundle");
   Method mGetCid=psb.getDeclaredMethod("K");
   if(mGetCid.getReturnType()!=long.class)throw new NoSuchMethodException("PhotoStorageBundle.K");
   mGetCid.setAccessible(true);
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
     Object kind=mGetType.invoke(bundle);
     String format=kind instanceof Enum?((Enum<?>)kind).name():String.valueOf(kind);
     if(!"RAW".equals(format)&&!"HEIF".equals(format)&&!"HEIC".equals(format)){
      long cid=(Long)mGetCid.invoke(bundle);
      PhotoSafety.Filter direct=readFilter((CaptureResult)mGetResult.invoke(bundle),keyFilter,keyIntensity,cid);
      byte[] raw=(byte[])mGetBytes.invoke(bundle);
      if(raw!=null&&raw.length>=4&&raw.length<=PhotoSafety.MAX_BYTES
          &&raw[0]==(byte)0xff&&raw[1]==(byte)0xd8){
       PhotoSafety.Filter f=photos.acquire(cid,direct,SystemClock.elapsedRealtime());
       if(f!=null)try{
        byte[] out=PhotoLut.processJpeg(appCtx,raw,f.type,f.intensity);
        if(out!=null)mSetBytes.invoke(bundle,(Object)out);
        if(diag)record("LUT_SAVE cid="+cid+" src="+f.source+" type="+f.type+" applied="+(out!=null));
       }finally{photos.release();}
      }
     }
    }
   }catch(Throwable t){
    event("LUT_FAIL "+t.getClass().getSimpleName());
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
     if(!((camVer==55||camVer>=65)?isOta55Injected(idObj):isTrackedStyle(idObj)))return res;
     String fvStr=String.valueOf(mRealVal.invoke(self,entity));
     if(!fvStr.matches("[0-9]{1,6}"))return res;
     int fv=Integer.parseInt(fvStr);
     if(fv<=0)return res;
     Object extra=fExtra.get(entity);
     int cur=extra!=null?fCurLvl.getInt(extra):100;
     float lvl=levelOrDefault(cur,100)/100.0f;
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
   Class<?> x0=type(clsName("PhotoBaseContext.java",CAM+".module.photobase.x0"));
   Method addPap=findMethodBySig(x0,"X0",void.class,List.class,boolean.class,boolean.class);
   hook(addPap).intercept(chain->{
    try{
     Object listObj=chain.getArg(0);
     if(listObj instanceof List)for(Object item:(List<?>)listObj){
      if(!psb.isInstance(item))continue;
      long cid=(Long)mGetCid.invoke(item);
      PhotoSafety.Filter f=readFilter((CaptureResult)mGetResult.invoke(item),keyFilter,keyIntensity,cid);
      if(f!=null)photos.rememberRequest(cid,f,SystemClock.elapsedRealtime());
      if(diag)record("PAP_ADD cid="+cid+" request="+(f!=null)+" pending="+photos.pendingSource(cid));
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
   String baiName=clsName("BaseProcessRequestCallback.java",camVer>=62?"t9.i":"ba.i");
   Class<?> baiCls=type(baiName);
   Method onDone=baiCls.getDeclaredMethod("onProcessCompleted",int.class,vResultCls);
   Method tmpQefGet=null,tmpQefNotify=null;Constructor<?> tmpMiCtor=null;
   try{
    Class<?> qefCls=type(clsName("GalleryConnectWrapper.java",camVer>=62?"ie.f":"qe.f"));
    Class<?> miCls=type(CAM+".storage_ext.model.MediaInfo");
    tmpQefGet=findMethodBySig(qefCls,"o",qefCls);
    tmpQefNotify=findMethodBySig(qefCls,camVer>=62?"w":"x",null,miCls);
    tmpMiCtor=miCls.getDeclaredConstructor(Uri.class,Bundle.class);
   }catch(Throwable ignored){}
   final Method mQefGet=tmpQefGet,mQefNotify=tmpQefNotify;
   final Constructor<?> cMediaInfo=tmpMiCtor;
   hook(onDone).intercept(chain->{
    boolean passed=false;
    Object returned=null;
    Throwable stockError=null;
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
        Uri uri=mb.getParcelable("uri");
        String path=mb.getString("path");
        boolean isTemp=mb.getBoolean("isTempFile",false);
        long bundleId=mb.getLong("captureId",cid);
        if(cid>0&&cid==bundleId&&!isTemp&&path!=null&&path.toLowerCase(Locale.ROOT).matches(".*[.]jpe?g")){
         boolean scenery="SCENERY".equals(photos.pendingSource(cid));
         if(scenery){
          passed=true;
          try{returned=chain.proceed();}catch(Throwable t){stockError=t;throw t;}
         }
         PhotoSafety.Filter sf=photos.acquire(cid,null,SystemClock.elapsedRealtime());
         if(sf!=null)try{
          java.nio.file.Path target=new File(path).toPath();
          byte[] raw=PhotoSafety.read(target);
          if(raw!=null){
           byte[] out=PhotoLut.processJpeg(appCtx,raw,sf.type,sf.intensity);
           if(out!=null&&PhotoSafety.replace(target,raw,out,
             (from,to)->java.nio.file.Files.move(from,to,java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING),
             (from,to)->{
              try{android.system.Os.rename(from.toString(),to.toString());}
              catch(android.system.ErrnoException e){throw new IOException(e);}
             })){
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
            if(scenery&&uri!=null){
             final int size=out.length;
             new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
              try{
               boolean same=new File(path).length()==size;
               if(diag)record("SCENERY_FINAL cid="+cid+" sizeMatches="+same);
               if(same)android.media.MediaScannerConnection.scanFile(appCtx,new String[]{path},new String[]{"image/jpeg"},
                (ignored,scanned)->{try{appCtx.getContentResolver().notifyChange(scanned!=null?scanned:uri,null);}catch(Throwable ignored2){}});
              }catch(Throwable ignored){}
             },1800);
            }
            if(diag)record("PAP_SAVE cid="+cid+" src="+sf.source+" type="+sf.type+" notify="+notified);
           }
          }
         }finally{photos.release();}
        }
       }
      }
     }
    }catch(Throwable t){event("PAP_FAIL "+t.getClass().getSimpleName()+" "+t.getMessage());}
    if(stockError!=null)throw stockError;
    return passed?returned:chain.proceed();
   });
   event("REGISTER "+baiName+".onProcessCompleted");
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
 void recordVidThrow(String tag,Throwable t){
  if(!diag)return;
  try{
   StringBuilder sb=new StringBuilder();
   StringWriter trace=new StringWriter();
   t.printStackTrace(new PrintWriter(trace));
   sb.append("VID_THROW ").append(tag).append(' ').append(trace);
   String ts=new java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS",Locale.US).format(new Date());
   lines.add(ts+" "+android.os.Process.myPid()+" "+sb.toString());
   flushLinesSync();
 
  }catch(Throwable ignored){}
 }
 @SuppressWarnings("unchecked")
 private void installVideoLutOrderFix()throws Exception{
  final Class<?> baseData=type(CAM+".entity.BaseData");
  final Field fId=findField(baseData,"id");
  attempt("video lut order add",()->{
   Class<?> module=type(CAM+".setting.CameraModuleIdInfo"),lens=type(CAM+".setting.CameraIdInfo");
   Method getId=module.getMethod("getModuleId");
   Class<?> ssm=type(CAM+".setting.SettingSupportManager");
   Method mReset=null;
   for(Method m:ssm.getDeclaredMethods()){
    if(!"resetMovieLut".equals(m.getName())||m.isBridge())continue;
    Class<?>[] pt=m.getParameterTypes();
    if(pt.length==2&&module.isAssignableFrom(pt[0])&&lens.isAssignableFrom(pt[1])){
     m.setAccessible(true);
     mReset=m;
     break;
    }
   }
   if(mReset==null)throw new NoSuchMethodException("resetMovieLut(2)");
   Class<?> pref=type(CAM+".setting.preference.UIListPreference");
   Method mAdd=pref.getDeclaredMethod("addPreferenceData",baseData,int.class);
   mAdd.setAccessible(true);
   Method mKey=pref.getMethod("getKey");
   Method mGetData=pref.getMethod("getPreferenceData");
   Class<?> tmpLutCls=null;
   Field tmpDiyIdx=null;
   try{
    tmpLutCls=type(CAM+".entity.LutDataEntity");
    tmpDiyIdx=findField(tmpLutCls,"diyIndex");
   }catch(Throwable ignored){}
   final Class<?> lutCls=tmpLutCls;
   final Field fDiyIdx=tmpDiyIdx;
   final ThreadLocal<Boolean> inVideoReset=new ThreadLocal<>();
   hook(mReset).intercept(chain->{
    Boolean old=inVideoReset.get();
    inVideoReset.remove();
    try{
     Object modInfo=chain.getArg(0);
     if(modInfo!=null&&"video".equals(getId.invoke(modInfo)))inVideoReset.set(Boolean.TRUE);
    }catch(Throwable ignored){}
    try{return chain.proceed();}
    finally{if(old==null)inVideoReset.remove();else inVideoReset.set(old);}
   });
   deoptimize(mReset);
   hook(mAdd).intercept(chain->{
    if(Boolean.TRUE.equals(inVideoReset.get())){
     try{
      Object self=chain.getThisObject();
      Object item=chain.getArg(0);
      if(self!=null&&item!=null&&"pref_camera_movie_lut_key".equals(mKey.invoke(self))){
       String id=(String)fId.get(item);
       if(VideoLut.isDiyLutId(id)){
        Object rawList=mGetData.invoke(self);
        List<String> ids=new ArrayList<>();
        if(rawList instanceof List){
         for(Object o:(List<?>)rawList){
          if(o==null){ids.add(null);continue;}
          try{ids.add((String)fId.get(o));}catch(Throwable ignored){ids.add(null);}
         }
        }
        int pos=(Integer)chain.getArg(1);
        int target=VideoLut.appendIndexBeforeAdd(ids);
        if(pos!=target){
         Object[] a=chain.getArgs().toArray();
         a[1]=target;
         if(lutCls!=null&&fDiyIdx!=null&&lutCls.isInstance(item)){
          try{fDiyIdx.setInt(item,target);}catch(Throwable ignored){}
         }
         if(diag)record("VID_LUT_ORDER add id="+id+" "+pos+"->"+target);
         return chain.proceed(a);
        }
       }
      }
     }catch(Throwable t){event("VID_LUT_ORDER add skip "+t.getClass().getSimpleName());}
    }
    return chain.proceed();
   });
   deoptimize(mAdd);
   event("REGISTER video lut order add");
  });
  attempt("video lut order ui",()->{
   Class<?> uiCls=type(CAM+".additionnew.movielut.MovieLutUI");
   Method mProc=uiCls.getDeclaredMethod("processDividerInDataList",List.class);
   mProc.setAccessible(true);
   Field fSm=findField(uiCls,"mSettingManager");
   hook(mProc).intercept(chain->{
    try{
     Object self=chain.getThisObject();
     Object listArg=chain.getArg(0);
     if(self!=null&&listArg instanceof List){
      Object sm=fSm.get(self);
      Object modObj=sm!=null?sm.getClass().getMethod("getCurrentModuleId").invoke(sm):null;
      Object modId=modObj!=null?modObj.getClass().getMethod("getModuleId").invoke(modObj):null;
      if("video".equals(modId)){
       List<Object> list=(List<Object>)listArg;
       boolean fixed=VideoLut.normalizeMovieLutOrder(list,obj->{
        if(obj==null)return null;
        try{return (String)fId.get(obj);}catch(Throwable ignored){return null;}
       });
       if(fixed&&diag)record("VID_LUT_ORDER ui fixed size="+list.size());
      }
     }
    }catch(Throwable t){event("VID_LUT_ORDER ui skip "+t.getClass().getSimpleName());}
    return chain.proceed();
   });
   deoptimize(mProc);
   event("REGISTER video lut order ui");
  });
 }
 private void videoStyleUltra()throws Exception{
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
  if(diag){
   attempt("diag mtkV4MultiStyle",()->{
    Method mMtk=type(CAM+".featureconfig.FeatureManager").getDeclaredMethod("isMTKV4SupportVideoMultiStyle");
    after(mMtk,"FeatureManager.isMTKV4SupportVideoMultiStyle",p->event("HIT mtkV4MultiStyle="+p.result));
   });
   attempt("diag NormalVideoFunctionApiImpl",()->{
    Class<?> nv=type(CAM+".normalvideo.api.NormalVideoFunctionApiImpl");
    for(Method m:nv.getDeclaredMethods()){
     String mn=m.getName();
     if(!"getAdditionNameDTOs".equals(mn)&&!"getAdditionUINameDTOs".equals(mn))continue;
     m.setAccessible(true);
     hook(m).intercept(chain->{
      try{
       Object r=chain.proceed();
       event("VID_ADD "+mn+" size="+(r instanceof Collection?((Collection<?>)r).size():String.valueOf(r)));
       return r;
      }catch(Throwable t){
       recordVidThrow(mn,t);
       throw t;
      }
     });
     event("REGISTER diag "+mn);
    }
   });
   attempt("diag resetMovieLut",()->{
    Class<?> ssm=type(CAM+".setting.SettingSupportManager");
    for(Method m:ssm.getDeclaredMethods()){
     if(!"resetMovieLut".equals(m.getName()))continue;
     m.setAccessible(true);
     hook(m).intercept(chain->{
      try{
       Object r=chain.proceed();
       event("VID_RESET_LUT ok");
       return r;
      }catch(Throwable t){
       recordVidThrow("resetMovieLut",t);
       throw t;
      }
     });
     event("REGISTER diag resetMovieLut");
    }
   });
  }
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
  String clsW=clsName("VideoBaseContext.java",camVer>=62?"x9.w":"fa.w");
  String clsL=clsName("NormalVideoContext.java",camVer>=62?"xa.l":"fb.l");
  String clsD=clsName("AdvancedModuleUtil.java",camVer>=62?"i9.d":"q9.d");
  attempt("stock "+clsW+".v2",()->wrapStock.accept(
   type(clsW).getDeclaredMethod("v2"),
   clsW+".v2"));
  attempt("stock "+clsL+".b3",()->wrapStock.accept(
   findMethodBySig(type(clsL),"b3",void.class,type(CAM+".mediacodec.api.VMediaEncoderParam$Builder")),
   clsL+".b3"));
  attempt("stock "+clsD+".c",()->wrapStock.accept(
   findMethodBySig(type(clsD),"c",android.util.Range.class,String.class,String.class,String.class,int.class,int.class,android.util.Range.class,String.class,boolean.class,boolean.class),
   clsD+".c"));
  attempt("stock MovieLutAdapter.onBindViewHolder",()->{
   Class<?> holderCls=type(CAM+".additionnew.filter.FilterHolder");
   Class<?> adapterCls=type(CAM+".additionnew.movielut.MovieLutAdapter");
   for(Method m:adapterCls.getDeclaredMethods()){
    Class<?>[] pt=m.getParameterTypes();
    if(!"onBindViewHolder".equals(m.getName())||m.isBridge()||pt.length!=2||pt[1]!=int.class)continue;
    m.setAccessible(true);
    hook(m).intercept(chain->{
     Object holder=chain.getArg(0);
     if(holder!=null&&!holderCls.isInstance(holder)){
      Integer prev=hideMergeFilm.get();
      hideMergeFilm.set(prev==null?1:prev+1);
      try{return chain.proceed();}
      finally{if(prev==null)hideMergeFilm.remove();else hideMergeFilm.set(prev);}
     }
     return chain.proceed();
    });
    deoptimize(m);
    event("REGISTER stock MovieLutAdapter.onBindViewHolder");
   }
  });
  Class<?> multiCls=type(CAM+".additionnew.movielut.MultiStyleLutAddition");
  Class<?> previewCls=type(CAM+".cameradevice.api.param.PreviewParam");
  Class<?> entityCls=type(CAM+".entity.MovieLutDataEntity");
  Class<?> extraCls=type(CAM+".entity.MovieLutDataEntity$MovieLutExtra");
  Class<?> dbCls=type(CAM+".featureconfig.configuration.database.MovieLutDateBase");
  Field fFilmList=dbCls.getField("video_movie_lut_film_names_string");
  java.util.concurrent.atomic.AtomicBoolean patchedList=new java.util.concurrent.atomic.AtomicBoolean();
  Runnable patchFilmList=()->{
   if(patchedList.compareAndSet(false,true)){
    try{fFilmList.set(null,new ArrayList<>(VideoLut.FILM_STYLES));event("HIT film list 6");}
    catch(Throwable t){event("VID_LIST_FAIL "+t.getClass().getSimpleName());}
   }
  };
  patchFilmList.run();
  Method mGetFilmNames=dbCls.getDeclaredMethod("getMultiStyleFilmNames",boolean.class);
  hook(mGetFilmNames).intercept(chain->{
   patchFilmList.run();
   return new ArrayList<>(VideoLut.FILM_STYLES);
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
       int lvl=levelOrDefault(cur,100);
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
