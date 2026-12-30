package cn.pd2547.x500;

import android.os.Bundle;
import java.lang.reflect.Method;

// Scope the photo-only checks to the stock sign-in UI and the single template
// switch read in WMCondition. Never change the camera session or device profile.
final class SigninModes {
 private static final String ROOT=Profile.CAM+".";
 private static final class Scope {
  final boolean ui;
  boolean armed,signin,output; int skip; Method meta;
  Scope(boolean ui){this.ui=ui;armed=ui;}
 }
 private final ThreadLocal<Scope> scope=new ThreadLocal<>();
 static final ThreadLocal<Object> activeSettings=new ThreadLocal<>();
 private final Entry mod;
 SigninModes(Entry mod,String apk)throws Exception{
  this.mod=mod;
  Method id=mod.type(ROOT+"setting.api.CameraModuleId").getDeclaredMethod("getModuleId");
  Method key=mod.type(ROOT+"additionnew.watermark.WMCondition").getDeclaredMethod("getWatermarkKey");
  Class<?> utils=mod.type(ROOT+"utils.watermark.WatermarkUtils");
  Method item=utils.getDeclaredMethod("getTemplateItem",Object.class,String.class);
  Method tmpl=utils.getDeclaredMethod("getTemplateId",Object.class);
  tmpl.setAccessible(true);
  if(id.getReturnType()!=String.class||key.getReturnType()!=int.class)throw new NoSuchMethodException();
  mod.hookMethod(item,ch->{
   Object result=ch.proceed();
   Scope s=scope.get();
   if(s!=null&&s.meta==null&&!s.ui&&"pref_camera_water_mark_single_template_switch".equals(ch.getArg(1))){
    try{s.armed="SIGNIN_PHOTO".equals(tmpl.invoke(null,ch.getArg(0)));}
    catch(Throwable ignored){s.armed=false;}
   }
   return result;
  });
  mod.hookMethod(id,ch->{
   Object result=ch.proceed();
   Scope s=scope.get();
   if(s==null||!s.armed||!Profile.signinExtraMode(result))return result;
   if(s.meta!=null){
    for(StackTraceElement f:Thread.currentThread().getStackTrace()){
     if(f.getClassName().equals(s.meta.getDeclaringClass().getName())&&f.getMethodName().equals(s.meta.getName())){
      if(s.skip>0){s.skip--;return result;}
      s.armed=false;
      mod.event("WM_SIGNIN "+(s.output?"output":"metadata")+" mode="+result);
      return "photo";
     }
     if(f.getClassName().startsWith(ROOT)&&!f.getClassName().equals(id.getDeclaringClass().getName()))break;
    }
    return result;
   }
   String method=s.ui?"isNeedShowSignin":"getWatermarkKey";
   String owner=ROOT+(s.ui?"additionnew.signin.SigninUI":"additionnew.watermark.WMCondition");
   for(StackTraceElement frame:Thread.currentThread().getStackTrace()){
    if(frame.getClassName().startsWith(ROOT)&&!frame.getClassName().equals(id.getDeclaringClass().getName())){
     if(owner.equals(frame.getClassName())&&method.equals(frame.getMethodName())){
      s.armed=false;
      s.signin=true;
      mod.event("WM_SIGNIN "+method+" mode="+result);
      return "photo";
     }
     break;
    }
   }
   return result;
  });
  wrap(key,false);
  try{installMetadata(apk,utils);}catch(Throwable t){mod.event("WM_SIGNIN metadata unavailable "+t.getClass().getSimpleName());}
  try{wrap(mod.type(ROOT+"additionnew.signin.SigninUI").getDeclaredMethod("isNeedShowSignin"),true);}
  catch(Throwable t){mod.event("WM_SIGNIN ui unavailable");}
  mod.event("REGISTER wm signin modes");
 }
 private void installMetadata(String apk,Class<?> utils)throws Exception{
  String source="WMMetaBundleUIUtil.java";
  String finalSource="WMMetaBundleUtil.java";
  java.util.Map<String,String> names=DexLocator.locate(apk,new String[]{source,finalSource});
  String name=names.get(source);
  if(name==null)throw new ClassNotFoundException(source);
  Class<?> owner=mod.type(name);
  Method gate=Entry.findMethodBySig(owner,"u",boolean.class,mod.type(ROOT+"setting.api.ISettingManager"),
    Object.class,boolean.class,boolean.class,boolean.class,boolean.class,String.class,String.class,Boolean.class);
  Method enabled=utils.getDeclaredMethod("isEnableWaterMark",Object.class,String.class,boolean.class);
  // The spatial photo check runs before this call. Only the following sign-in
  // mode comparison may see photo; leave live and AI exclusions in stock code.
  mod.hookMethod(enabled,ch->{
   Object answer=ch.proceed();
   Scope s=scope.get();
   if(s!=null&&s.meta!=null){
    if(s.output){
     try{
      Method template=utils.getDeclaredMethod("getTemplateId",Object.class);
      template.setAccessible(true);
      s.armed="SIGNIN_PHOTO".equals(template.invoke(null,ch.getArg(0)));
      s.skip=1; // Keep the preceding spatial_photo comparison unchanged.
     }catch(Throwable ignored){s.armed=false;}
    }else s.armed=true;
   }
   return answer;
  });
  mod.hookMethod(gate,ch->{
   if(!"SIGNIN_PHOTO".equals(ch.getArg(6)))return ch.proceed();
   Scope prev=scope.get(), state=new Scope(false);
   state.meta=gate;
   scope.set(state);
   try{
    Object answer=ch.proceed();
    if(mod.diag)mod.record("WM_SIGNIN metadata enabled="+answer);
    return answer;
   }finally{if(prev==null)scope.remove();else scope.set(prev);}
  });
  mod.deoptMethod(gate);
  for(Method m:owner.getDeclaredMethods())if(m.getReturnType()==Bundle.class&&m.getParameterCount()==13)mod.deoptMethod(m);
  mod.event("REGISTER wm signin metadata "+name+"."+gate.getName());
  try{
   Class<?> finalOwner=mod.type(names.get(finalSource));
   Method output=Entry.findMethodBySig(finalOwner,"f",Bundle.class,mod.type(ROOT+"setting.api.ISettingManager"),
    Boolean.class,String.class,Boolean.class,Boolean.class,Long.class,Integer[].class,Integer.class,boolean.class);
   mod.hookMethod(output,ch->{
    Scope prev=scope.get(), state=new Scope(false);
    state.output=true;state.meta=output;
    Object before=activeSettings.get();activeSettings.set(ch.getArg(0));
    scope.set(state);
    try{
     Object result=ch.proceed();
     if(mod.diag)mod.record("WM_SIGNIN output bundle="+(result instanceof Bundle&&!((Bundle)result).isEmpty()));
     return result;
    }finally{if(before==null)activeSettings.remove();else activeSettings.set(before);if(prev==null)scope.remove();else scope.set(prev);}
   });
   mod.deoptMethod(output);
   mod.event("REGISTER wm signin output "+finalOwner.getName()+"."+output.getName());
  }catch(Throwable t){mod.event("WM_SIGNIN output unavailable "+t.getClass().getSimpleName());}
 }
 private void wrap(Method m,boolean ui){
  mod.hookMethod(m,ch->{
   Scope prev=scope.get();
   scope.set(new Scope(ui));
   try{
    Object result=ch.proceed();
    if(!ui&&scope.get().signin&&result instanceof Integer){
     try{
      Object sm=Entry.findField(m.getDeclaringClass(),"mSettingManager").get(ch.getThisObject());
      Method read=mod.type(ROOT+"setting.api.ISettingManager").getMethod("getSettingValueFromKey",String.class,Class[].class);
      Object on=read.invoke(sm,"pref_camera_photo_water_mark_control",new Class<?>[]{Integer.class});
      int key=(Integer)result;
      boolean enabled="1".equals(String.valueOf(on));
      if(mod.diag)mod.record("WM_SIGNIN key="+key+" enabled="+enabled);

     }catch(Throwable t){mod.event("WM_SIGNIN key check "+t.getClass().getSimpleName());}
    }
    return result;
   }
   finally{if(prev==null)scope.remove();else scope.set(prev);}
  });
  mod.deoptMethod(m);
 }
}
