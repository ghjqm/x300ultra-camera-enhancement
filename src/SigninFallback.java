package cn.pd2547.x500;

import android.app.AlertDialog;
import android.content.Context;
import android.location.LocationManager;
import android.os.Looper;
import android.text.InputFilter;
import android.view.View;
import android.widget.EditText;
import java.util.WeakHashMap;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

// Prefer a resolved local address while waiting. Let stock code stop the spinner,
// clear mSigninSearching and sync the address to both template formats.
final class SigninFallback {
 private final Entry mod;
 private final Field context, searching, container;
 private final WeakHashMap<Object,Object> dialogs=new WeakHashMap<>();
 private final Method mapShown, status, update;
 private final ThreadLocal<Attempt> current = new ThreadLocal<>();
 private static final class Attempt {
  final Object view;
  boolean applied, failed;
  Attempt(Object v){view=v;}
 }
 private static Field field(Class<?> c,String name) throws Exception {
  Field f=c.getDeclaredField(name);
  f.setAccessible(true);
  return f;
 }
 private static Method method(Class<?> c,String name,Class<?> ret,Class<?>... args) throws Exception {
  Method m=c.getDeclaredMethod(name,args);
  if(m.getReturnType()!=ret)throw new NoSuchMethodException(name);
  m.setAccessible(true);
  return m;
 }
 SigninFallback(Entry entry,boolean addressOptIn) throws Exception {
  mod=entry;
  Class<?> c=mod.type(Profile.CAM+".ui.settingsui.settingsuiitem.special.WMSigninSelectView");
  context=field(c,"mContext");
  searching=field(c,"mSigninSearching");
  container=field(c,"mViewContainer");
  mapShown=method(c,"isWmSignInMapShow",boolean.class);
  status=method(c,"isSigninLocationStatusText",boolean.class,String.class);
  update=method(c,"updateSigninAddressUI",void.class,String.class,String.class);
  Method error=method(c,"showSigninNetworkException",void.class);
  Method timeout=method(c,"onSigninTimeout",void.class);
  mod.hookMethod(update,chain->{
   synchronized(dialogs){dialogs.remove(chain.getThisObject());}
   Attempt a=current.get();
   if(a==null){
    String resolved=null;
    try{
     Object view=chain.getThisObject();
     Context ctx=(Context)context.get(view);
     if(isWaiting(ctx,chain.getArg(0))&&allowed(ctx)&&!Boolean.TRUE.equals(mapShown.invoke(view)))
      resolved=stockAddress(view);
    }catch(Throwable t){mod.event("WM_SIGNIN initial "+t.getClass().getSimpleName());}
    if(resolved==null)return chain.proceed();
    mod.event("WM_SIGNIN initial local");
    return chain.proceed(new Object[]{resolved,""});
   }
   if(a.view!=chain.getThisObject()||a.applied||a.failed)return chain.proceed();
   String address=null;
   try{
    if(Boolean.TRUE.equals(status.invoke(a.view,chain.getArg(0)))){
     a.failed=true;
     address=stockAddress(a.view);
    }
   }catch(Throwable t){mod.event("WM_SIGNIN lookup "+t.getClass().getSimpleName());}
   if(address==null)return chain.proceed();
   Object result=chain.proceed(new Object[]{address,""});
   a.applied=true;
   mod.event("WM_SIGNIN timeout stock_address");
   return result;
  });
  mod.hookMethod(error,chain->{
   Attempt a=current.get();
   if(a!=null&&a.view==chain.getThisObject()){
    if(a.applied)return null;
    try{if(a.failed&&manual(a.view))return null;}
    catch(Throwable t){mod.event("WM_SIGNIN dialog "+t.getClass().getSimpleName());}
   }
   return chain.proceed();
  });
  mod.hookMethod(timeout,chain->{
   Object v=chain.getThisObject();
   boolean eligible=false;
   try{
    eligible=current.get()==null&&Looper.myLooper()==Looper.getMainLooper()
      &&searching.getBoolean(v)&&!Boolean.TRUE.equals(mapShown.invoke(v))
      &&allowed((Context)context.get(v));
   }catch(Throwable t){mod.event("WM_SIGNIN check "+t.getClass().getSimpleName());}
   if(!eligible)return chain.proceed();
   current.set(new Attempt(v));
   mod.event("WM_SIGNIN timeout");
   try{return chain.proceed();}finally{current.remove();}
  });
  for(Method m:new Method[]{timeout,update,error})mod.deoptMethod(m);
  try{
   Method layout=method(mod.type(Profile.CAM+".utils.watermark.req.strategy.layout.impl.SigninPhotoLayoutStrategy"),
     "handleLayout",void.class,android.os.Bundle.class,Object.class,boolean.class);
   Class<?> utils=mod.type(Profile.CAM+".utils.watermark.WatermarkUtils");
   Method item=method(utils,"getTemplateItem",Object.class,Object.class,String.class);
   Method read=method(utils,"getTemplateItemValue",String.class,Object.class);
   mod.hookMethod(layout,ch->{
    try{
     android.os.Bundle b=(android.os.Bundle)ch.getArg(0);
     Context ctx=mod.appCtx;
     String key="loc_content_address";
     String old=b.getString(key);
     Object location=item.invoke(null,ch.getArg(1),"key_watermark_location_map");
     String setting=location==null?null:(String)read.invoke(null,location);
     Object manager=SigninModes.activeSettings.get();
     String selected=null;
     if(manager!=null&&!addressOptIn){
      Method get=mod.type(Profile.CAM+".setting.api.ISettingManager").getMethod("getSettingValueFromKey",String.class,Class[].class);
      selected=(String)get.invoke(manager,"key_watermark_location_map",new Class<?>[]{String.class});
     }
     boolean waiting=ctx!=null&&isWaiting(ctx,selected);
     boolean enabled=setting!=null&&!setting.trim().isEmpty()&&!"0".equals(setting);
     if(mod.diag)mod.record("WM_SIGNIN address output="+(manager!=null)+" templateEnabled="+enabled+" waiting="+waiting);
     if(ctx!=null&&WatermarkConfig.fillSigninAddress(addressOptIn,waiting,enabled,selected)&&allowed(ctx)
        &&(old==null||old.trim().isEmpty()||isWaiting(ctx,old))){
      String value=providerAddress();
      if(value!=null&&!isWaiting(ctx,value))b.putString(key,value);
      if(mod.diag)mod.record("WM_SIGNIN local optIn="+addressOptIn+" resolved="+(value!=null)+" item="+(location!=null));
     }
     if(mod.diag)mod.record("WM_SIGNIN layout hasAddress="+(b.getString(key)!=null));
    }catch(Throwable t){mod.event("WM_SIGNIN layout "+t.getClass().getSimpleName());}
    return ch.proceed();
   });
   mod.deoptMethod(layout);
  }catch(Throwable t){mod.event("WM_SIGNIN layout unavailable");}
  try{
   Method title=method(mod.type(Profile.CAM+".ui.settingsui.settingsuiitem.showDialog.WaterMarkSigninMapSettingItem"),
     "getTitleSummaryText",String.class);
   mod.hookMethod(title,ch->{
    Object original=ch.proceed();
    try{
     Context ctx=mod.appCtx;
     if(ctx!=null&&(isWaiting(ctx,original)||(addressOptIn&&(original==null||"0".equals(original)||"".equals(original))))&&allowed(ctx)){
      String address=providerAddress();
      if(address!=null&&!isWaiting(ctx,address))return address;
     }
    }catch(Throwable t){mod.event("WM_SIGNIN summary "+t.getClass().getSimpleName());}
    return original;
   });
   mod.deoptMethod(title);
  }catch(Throwable t){mod.event("WM_SIGNIN summary unavailable");}
  mod.event("REGISTER wm signin fallback addressOptIn="+addressOptIn);
 }
 private boolean allowed(Context c){
  LocationManager lm=c.getSystemService(LocationManager.class);
  return lm!=null&&lm.isLocationEnabled()
    &&c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==0
    &&c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==0;
 }
 private boolean isWaiting(Context ctx,Object text){
  if("正在获取".equals(text))return true;
  int id=ctx.getResources().getIdentifier("watermark_signin_preview_address_getting","string",Profile.CAM);
  return id!=0&&ctx.getString(id).equals(text);
 }
 private String stockAddress(Object v) throws Exception {
  String name=providerAddress();
  return name==null||Boolean.TRUE.equals(status.invoke(v,name))?null:name;
 }
 private String providerAddress() throws Exception {
  Class<?> p=mod.type(Profile.CAM+".utils.watermark.WMLocationProvider");
  Object provider=p.getMethod("getInstance").invoke(null);
  Object loc=p.getMethod("getWMLocation").invoke(provider);
  if(loc==null)return null;
  String s=(String)loc.getClass().getMethod("getLocationStr").invoke(loc);
  if(s==null||s.trim().isEmpty()||"0".equals(s.trim()))return null;
  return s.trim();
 }
 private boolean manual(Object v) throws Exception {
  View tv=(View)container.get(v);
  if(tv==null||!tv.isShown()||!tv.isAttachedToWindow()||!tv.hasWindowFocus())return false;
  Context c=tv.getContext();
  Object token=new Object();
  EditText input=new EditText(c);
  input.setSingleLine(true);
  input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(40)});
  input.setHint("输入地点名称");
  AlertDialog dialog=new AlertDialog.Builder(c).setTitle("附近地点查询超时")
    .setMessage("未获取到水印地址。可手动填写本次签到地点，或取消后重试。")
    .setView(input).setNegativeButton("取消",null).setPositiveButton("使用",null).create();
  dialog.setOnDismissListener(d->{synchronized(dialogs){if(dialogs.get(v)==token)dialogs.remove(v);}});
  dialog.show();
  synchronized(dialogs){dialogs.put(v,token);}
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(btn->{
   try{
    String text=input.getText().toString().trim();
    if(text.isEmpty()||"0".equals(text)||Boolean.TRUE.equals(status.invoke(v,text))){
     input.setError("请填写有效地点");return;
    }
    boolean valid;
    synchronized(dialogs){valid=dialogs.get(v)==token;}
    if(valid&&tv.isShown()&&tv.isAttachedToWindow()&&container.get(v)==tv&&!searching.getBoolean(v)
       &&!Boolean.TRUE.equals(mapShown.invoke(v))
       &&allowed((Context)context.get(v))){
     update.invoke(v,text,"");
     mod.event("WM_SIGNIN manual applied");
    }
   }catch(Throwable t){mod.event("WM_SIGNIN manual "+t.getClass().getSimpleName());}
   dialog.dismiss();
  });
  mod.event("WM_SIGNIN manual offered");
  return true;
 }
}
