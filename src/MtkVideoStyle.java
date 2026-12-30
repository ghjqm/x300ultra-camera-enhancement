package cn.pd2547.x500;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.hardware.camera2.CaptureResult;
import android.opengl.Matrix;
import android.os.Handler;
import android.util.Size;
import android.view.Surface;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import static cn.pd2547.x500.Profile.*;

final class MtkVideoStyle {
 private static final String CAM_P = CAM + ".";
 private static final String ADD = CAM_P + "additionnew.";
 private static final String ENGINE = "com.vivo.mediaeffectsdk.motioneffect.camera.pagborderwatermark.";
 private static final String MISSING_BORDER = ADD + "videoborderwatermark.VideoBorderWatermarkAddition";
 private static final String KEY = "pref_camera_movie_lut_key";
 private static final String PREFIX = "x300:";
 private static final int FASTEST = 60;
 private static final List<String> LIMITED_KEYS = Arrays.asList(
   "pref_video_quality_back_key_value",
   "pref_video_quality_front_key_value",
   "pref_video_frame_rate_key_value");
 private static final Map<String, String> FILM_PNG;
 private static final Map<String, String> MTK_EXTRA_PNG;
 private static final Set<String> LOGGED_HLG_BAKE = Collections.newSetFromMap(new ConcurrentHashMap<String, Boolean>());

 static {
  Map<String, String> m = new HashMap<>();
  m.put("film_style_classic", "movielut/new_filter_classicmovie.png");
  m.put("film_style_modern", "movielut/new_movie_lut_modern_film.png");
  m.put("film_style_sunny_day", "movielut/new_movie_lut_sunny_day.png");
  m.put("film_style_afterglow", "movielut/new_movie_lut_5207.png");
  m.put("film_style_muted", "newfilter/filter_muted.png");
  m.put("film_style_vibrant", "newfilter/filter_vibrant.png");
  FILM_PNG = Collections.unmodifiableMap(m);

  Map<String, String> extra = new HashMap<>();
  extra.put("stylecolor_black_and_white", "movielut/new_filter_black_and_white.png");
  extra.put("stylecolor_film", "movielut/new_filter_stylecolor_film.png");
  extra.put("stylecolor_zeiss_nature", "movielut/new_filter_zeiss_nature.png");
  extra.put("stylecolor_new_zeiss_nature", "movielut/new_movie_lut_new_zeiss_nature.png");
  extra.put("fushi_cc", "movielut/new_filter_fushi_cc.png");
  extra.put("ricoh_gr", "movielut/new_filter_ricoh_gr.png");
  extra.put("cold_white", "newfilter/new_filter_cold_white.png");
  extra.put("negative", "movielut/new_filter_negative.png");
  extra.put("positive", "movielut/new_filter_positive_lut.png");
  extra.put("clear_blue", "movielut/new_filter_clear_blue_lut.png");
  extra.put("natural_portrait", "movielut/new_filter_natural_portrait.png");
  extra.put("warm_time", "movielut/new_filter_warm_time.png");
  extra.put("summer_sea_breeze", "movielut/new_filter_summer_sea.png");
  extra.put("retro_color", "movielut/new_filter_black_mist.png");
  extra.put("harbor_wind_night", "movielut/new_filter_hk_night.png");
  extra.put("blackgold_city", "movielut/new_filter_blackgold_city.png");
  extra.put("cyberpunk", "movielut/new_filter_cyberpunk.png");
  extra.put("provence", "movielut/new_filter_provence.png");
  extra.put("withequanimity", "movielut/new_filter_withequanimity.png");
  extra.put("cold_silver_salt", "movielut/new_movie_lut_cold_silver_salt.png");
  extra.put("daylight_film", "movielut/new_movie_lut_daylight_film.png");
  extra.put("classicmovie", "movielut/new_filter_classicmovie.png");
  extra.put("modern_film", "movielut/new_movie_lut_modern_film.png");
  extra.put("sunny_day", "movielut/new_movie_lut_sunny_day.png");
  extra.put("grapefruit", "movielut/new_filter_grapefruit.png");
  extra.put("marca", "movielut/new_filter_marca.png");
  extra.put("nightwind", "movielut/new_filter_nightwind.png");
  extra.put("yogurt", "movielut/new_filter_yogurt.png");
  MTK_EXTRA_PNG = Collections.unmodifiableMap(extra);
 }

 private static boolean installed;
 private static volatile Look now;
 private static volatile boolean onScreen;
 private static volatile Border active;
 private static volatile boolean engineFailed;
 private static volatile boolean direct;
 private static volatile boolean recording;
 private static volatile boolean borderInstalled;
 private static final ThreadLocal<Boolean> SNAPSHOT = new ThreadLocal<>();

 private static final class Look {
  final String id;
  final String asset;
  final float level;
  final boolean hdr;

  Look(String id, String asset, float level, boolean hdr) {
   this.id = id;
   this.asset = asset;
   this.level = level;
   this.hdr = hdr;
  }

  @Override
  public String toString() {
   return id + "@" + Math.round(level * 100f) + " " + asset + (hdr ? " [HLG]" : "");
  }
 }

 private interface Task {
  void run() throws Throwable;
 }

 private MtkVideoStyle() {}

 static String assetOf(String id) {
  if (id == null) return null;
  String film = FILM_PNG.get(id);
  if (film != null) return film;
  String base = VideoLut.basePngAsset(id);
  return base != null ? base : MTK_EXTRA_PNG.get(id);
 }

 static boolean driverLook(String id) {
  return id != null && !"none".equals(id) && !"stylecolor_vivid".equals(id)
    && !id.startsWith("import_") && !id.startsWith("diy_") && assetOf(id) == null;
 }

 private static void attempt(Entry mod, String name, Task t) {
  try {
   t.run();
  } catch (Throwable e) {
   mod.event("UNAVAILABLE mtk " + name + " " + e.getClass().getSimpleName());
  }
 }

 static synchronized void install(Entry mod) {
  if (installed) return;
  installed = true;
  attempt(mod, "flags", () -> installFlags(mod));
  attempt(mod, "film list", () -> installFilmList(mod));
  if (mod.diag) attempt(mod, "diag", () -> installDiag(mod));
  attempt(mod, "stock route", () -> keepStockColourRoute(mod));
  attempt(mod, "app look", () -> installAppLook(mod));
  attempt(mod, "film border", () -> installFilmBorder(mod));
  mod.event("REGISTER mtk video style ready");
 }

 private static void installFlags(Entry mod) throws Exception {
  Class<?> fcCommon = mod.type(CAM_P + "featureconfig.FeatureConfig_common");
  forceTrue(mod, fcCommon, "isSupportMultiStyleMergeFilm", MtkVideoRoute.MERGE_FILM);
  forceTrue(mod, fcCommon, "isSupportVideoMultiStyle", MtkVideoRoute.VIDEO_STYLE);
  forceTrue(mod, fcCommon, "isSupportFilmWatermark", 0);
  forceTrue(mod, fcCommon, "isSupportVideo24Fps", 0);
 }

 private static void forceTrue(Entry mod, Class<?> fcCommon, String methodName, int routeFlag) {
  try {
   Method m = fcCommon.getDeclaredMethod(methodName);
   AtomicBoolean first = new AtomicBoolean();
   mod.hookMethod(m, chain -> {
    Object orig = chain.proceed();
    if (MtkVideoRoute.hides(MtkVideoRoute.STOCK_8K) || (routeFlag != 0 && MtkVideoRoute.hides(routeFlag))) return orig;
    Object self = chain.getThisObject();
    if (self != null && mod.activeDevice != null && self.getClass().getName().contains(mod.activeDevice)) {
     if (first.compareAndSet(false, true)) {
      mod.event("HIT mtk " + methodName + " original=" + orig);
     }
     return Boolean.TRUE;
    }
    return orig;
   });
   mod.deoptMethod(m);
   mod.event("REGISTER mtk " + methodName);
  } catch (Throwable t) {
   mod.event("UNAVAILABLE mtk " + methodName + " " + t.getClass().getSimpleName());
  }
 }

 private static void installFilmList(Entry mod) throws Exception {
  Class<?> dbCls = mod.type(CAM_P + "featureconfig.configuration.database.MovieLutDateBase");
  Field fFilmList = dbCls.getField("video_movie_lut_film_names_string");
  AtomicBoolean patchedList = new AtomicBoolean();
  Runnable patchFilmList = () -> {
   if (patchedList.compareAndSet(false, true)) {
    try {
     fFilmList.set(null, new ArrayList<>(VideoLut.FILM_STYLES));
     mod.event("HIT mtk film list 6");
    } catch (Throwable t) {
     mod.event("MTK_LIST_FAIL " + t.getClass().getSimpleName());
    }
   }
  };
  patchFilmList.run();
  Method mGetFilmNames = dbCls.getDeclaredMethod("getMultiStyleFilmNames", boolean.class);
  mod.hookMethod(mGetFilmNames, chain -> {
   patchFilmList.run();
   return new ArrayList<>(VideoLut.FILM_STYLES);
  });
  Method mGetMergeNames = dbCls.getDeclaredMethod("getMultiStyleNamesStringMerge", boolean.class);
  mod.hookMethod(mGetMergeNames, chain -> {
   patchFilmList.run();
   return chain.proceed();
  });
  mod.event("REGISTER mtk film list 6");

  attempt(mod, "inject 5207/5219", () -> {
   Class<?> module = mod.type(CAM_P + "setting.CameraModuleIdInfo");
   Class<?> lens = mod.type(CAM_P + "setting.CameraIdInfo");
   Method getId = module.getMethod("getModuleId");
   Method front = lens.getMethod("isFront");
   Class<?> pref = mod.type(CAM_P + "setting.preference.UIListPreference");
   Method init = pref.getDeclaredMethod("initPreferenceData", List.class);
   Method key = pref.getMethod("getKey");
   Class<?> ssm = mod.type(CAM_P + "setting.SettingSupportManager");
   ThreadLocal<String> scope = new ThreadLocal<>();

   mod.hookMethod(init, chain -> {
    String mode = scope.get();
    if (mode == null || !(chain.getArg(0) instanceof List)) return chain.proceed();
    try {
     if (!KEY.equals(key.invoke(chain.getThisObject()))) return chain.proceed();
     List<?> base = (List<?>) chain.getArg(0);
     if (!base.contains("cold_white") || !base.contains("negative") || !base.contains("positive")) {
      return chain.proceed();
     }
     List<Object> changed = new ArrayList<>(base);
     int pos = changed.indexOf("add");
     if (pos < 0) pos = changed.size();
     for (String id : new String[]{"5207", "5219"}) {
      if (!changed.contains(id)) changed.add(pos++, id);
     }
     if (changed.size() == base.size()) return chain.proceed();
     if (mod.diag) mod.event("MTK_LUT_LIST mode=" + mode + " " + base.size() + "->" + changed.size());
     Object[] a = chain.getArgs().toArray();
     a[0] = changed;
     return chain.proceed(a);
    } catch (Throwable t) {
     mod.event("MTK_LUT_LIST_FAIL " + t.getClass().getSimpleName());
     return chain.proceed();
    }
   });

   int hits = 0;
   for (Method m : ssm.getDeclaredMethods()) {
    if (!"resetMovieLut".equals(m.getName()) || m.isBridge()) continue;
    m.setAccessible(true);
    Class<?>[] pt = m.getParameterTypes();
    boolean twoArg = pt.length == 2 && module.isAssignableFrom(pt[0]) && lens.isAssignableFrom(pt[1]);
    mod.hookMethod(m, chain -> {
     String old = scope.get();
     scope.remove();
     if (twoArg) {
      try {
       String id = (String) getId.invoke(chain.getArg(0));
       if ("video".equals(id) && Boolean.FALSE.equals(front.invoke(chain.getArg(1)))) {
        scope.set(id);
       }
      } catch (Throwable t) {
       if (mod.diag) mod.record("MTK_LUT_SCOPE_FAIL " + t.getClass().getSimpleName());
      }
     }
     try {
      Object r = chain.proceed();
      if (mod.diag) mod.event("VID_RESET_LUT ok");
      return r;
     } catch (Throwable t) {
      mod.recordVidThrow("resetMovieLut", t);
      throw t;
     } finally {
      if (old == null) scope.remove();
      else scope.set(old);
     }
    });
    mod.deoptMethod(m);
    hits++;
   }
   mod.event("REGISTER mtk resetMovieLut hits=" + hits);
  });
 }

 private static void installDiag(Entry mod) {
  attempt(mod, "mtkV4MultiStyle", () -> {
   Method mMtk = mod.type(CAM_P + "featureconfig.FeatureManager").getDeclaredMethod("isMTKV4SupportVideoMultiStyle");
   mod.hookMethod(mMtk, chain -> {
    Object r = chain.proceed();
    mod.event("HIT mtkV4MultiStyle=" + r);
    return r;
   });
  });
  attempt(mod, "NormalVideoFunctionApiImpl", () -> {
   Class<?> nv = mod.type(CAM_P + "normalvideo.api.NormalVideoFunctionApiImpl");
   for (Method m : nv.getDeclaredMethods()) {
    String mn = m.getName();
    if (!"getAdditionNameDTOs".equals(mn) && !"getAdditionUINameDTOs".equals(mn)) continue;
    m.setAccessible(true);
    mod.hookMethod(m, chain -> {
     try {
      Object r = chain.proceed();
      mod.event("VID_ADD " + mn + " size=" + (r instanceof Collection ? ((Collection<?>) r).size() : String.valueOf(r)));
      return r;
     } catch (Throwable t) {
      mod.recordVidThrow(mn, t);
      throw t;
     }
    });
    mod.event("REGISTER diag " + mn);
   }
  });
 }

 private static int wrapRoute(Entry mod, String cls, int flags, String... names) {
  int hits = 0;
  try {
   List<String> wanted = Arrays.asList(names);
   for (Method m : mod.type(cls).getDeclaredMethods()) {
    if (!wanted.contains(m.getName()) || m.isBridge()) continue;
    m.setAccessible(true);
    mod.hookMethod(m, chain -> {
     MtkVideoRoute.enter(flags);
     try {
      return chain.proceed();
     } finally {
      MtkVideoRoute.leave();
     }
    });
    mod.deoptMethod(m);
    hits++;
   }
  } catch (Throwable t) {
   mod.event("MTK_ROUTE skip " + cls + " " + t.getClass().getSimpleName());
  }
  if (mod.diag || hits < names.length) {
   mod.event("MTK_ROUTE " + cls + " " + hits + "/" + names.length);
  }
  return hits;
 }

 private static void wrapSingleRoute(Entry mod, Method m, int flags, String label) {
  m.setAccessible(true);
  mod.hookMethod(m, chain -> {
   MtkVideoRoute.enter(flags);
   try {
    return chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
  });
  mod.deoptMethod(m);
  mod.event("REGISTER mtk stock " + label);
 }

 private static void keepStockColourRoute(Entry mod) throws Exception {
  Class<?> entity = mod.type(CAM_P + "entity.MovieLutDataEntity");
  Field idField = Entry.findField(entity, "id");
  Class<?> lutDb = mod.type(CAM_P + "featureconfig.configuration.database.MovieLutDateBase");
  Field tmpImported = null;
  try {
   tmpImported = lutDb.getDeclaredField("import_movie_lut_names_string_import");
   tmpImported.setAccessible(true);
  } catch (NoSuchFieldException ignored) {}
  final Field importedField = tmpImported;
  Class<?> filter = mod.type(ADD + "filter.FilterAddition");
  Class<?> multi = mod.type(ADD + "movielut.MultiStyleLutAddition");
  Class<?> preview = mod.type(CAM_P + "cameradevice.api.param.PreviewParam");
  String clsL = mod.clsName("NormalVideoContext.java", "xa.l");
  String clsW = mod.clsName("VideoBaseContext.java", "x9.w");
  String clsD = mod.clsName("AdvancedModuleUtil.java", "i9.d");

  wrapRoute(mod, filter.getName(), MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM,
    "configSessionParam", "configPreviewParam", "setMovieLutRenderRequest",
    "isPassMultiStyleRoute", "isSupportVideoMovieLutRequest");
  wrapRoute(mod, ADD + "beauty.BeautyAddition", MtkVideoRoute.VIDEO_STYLE,
    "configSessionParam", "configPreviewParam");
  wrapRoute(mod, ADD + "twopass.TwoPassAddition", MtkVideoRoute.VIDEO_STYLE, "isNeedOpenTwoPass");
  wrapRoute(mod, clsL, MtkVideoRoute.VIDEO_STYLE, "t");
  wrapRoute(mod, clsL, MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM, "J4", "B4");
  wrapRoute(mod, clsW, MtkVideoRoute.VIDEO_STYLE, "K0");

  attempt(mod, "stock GLRenderController.getPreviewStreamSurface", () -> {
   Method m = mod.type(CAM_P + "glrender.GLRenderController").getDeclaredMethod("getPreviewStreamSurface", int.class);
   wrapSingleRoute(mod, m, MtkVideoRoute.MERGE_FILM, "GLRenderController.getPreviewStreamSurface");
  });
  attempt(mod, "stock " + clsW + ".v2", () -> {
   Method m = mod.type(clsW).getDeclaredMethod("v2");
   wrapSingleRoute(mod, m, MtkVideoRoute.MERGE_FILM, clsW + ".v2");
  });
  attempt(mod, "stock " + clsL + ".b3", () -> {
   Method m = Entry.findMethodBySig(mod.type(clsL), "b3", void.class, mod.type(CAM_P + "mediacodec.api.VMediaEncoderParam$Builder"));
   wrapSingleRoute(mod, m, MtkVideoRoute.MERGE_FILM, clsL + ".b3");
  });
  attempt(mod, "stock " + clsD + ".c", () -> {
   Method m = Entry.findMethodBySig(mod.type(clsD), "c", android.util.Range.class,
     String.class, String.class, String.class, int.class, int.class, android.util.Range.class,
     String.class, boolean.class, boolean.class);
   wrapSingleRoute(mod, m, MtkVideoRoute.MERGE_FILM, clsD + ".c");
  });
  attempt(mod, "stock MovieLutAdapter.onBindViewHolder", () -> {
   Class<?> holderCls = mod.type(ADD + "filter.FilterHolder");
   Class<?> adapterCls = mod.type(ADD + "movielut.MovieLutAdapter");
   for (Method m : adapterCls.getDeclaredMethods()) {
    Class<?>[] pt = m.getParameterTypes();
    if (!"onBindViewHolder".equals(m.getName()) || m.isBridge() || pt.length != 2 || pt[1] != int.class) continue;
    m.setAccessible(true);
    mod.hookMethod(m, chain -> {
     Object holder = chain.getArg(0);
     if (holder != null && !holderCls.isInstance(holder)) {
      MtkVideoRoute.enter(MtkVideoRoute.MERGE_FILM);
      try {
       return chain.proceed();
      } finally {
       MtkVideoRoute.leave();
      }
     }
     return chain.proceed();
    });
    mod.deoptMethod(m);
    mod.event("REGISTER mtk MovieLutAdapter.onBindViewHolder");
   }
  });

  attempt(mod, "resolution rules", () -> keepStockResolutionRule(mod));

  Method mNeed = findMethod(filter, "needUpdateMovieLutRequest", entity);
  mod.hookMethod(mNeed, chain -> {
   MtkVideoRoute.enter(MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM);
   try {
    Object e = chain.getArg(0);
    if (e != null && isImported(importedField, (String) idField.get(e))) return Boolean.FALSE;
    return chain.proceed();
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_ROUTE needUpdate fail " + t.getClass().getSimpleName());
    return chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
  });
  mod.deoptMethod(mNeed);

  Method current = findMethod(multi, "getMovieLutDataEntity");
  Method mUpdateMulti = findMethod(multi, "updateMovieLutRequest", preview);
  mod.hookMethod(mUpdateMulti, chain -> {
   try {
    Object style = current.invoke(chain.getThisObject());
    if (style == null || !isImported(importedField, (String) idField.get(style))) return null;
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_ROUTE updateMulti fail " + t.getClass().getSimpleName());
    return null;
   }
   return chain.proceed();
  });
  mod.deoptMethod(mUpdateMulti);

  Method mUpdateFilm = findMethod(multi, "updateFilmModePreviewParam", preview);
  mod.hookMethod(mUpdateFilm, chain -> null);
  mod.deoptMethod(mUpdateFilm);

  Method mGetParam = findMethod(multi, "getVideoMovieLutPreviewParam", entity);
  mod.hookMethod(mGetParam, chain -> {
   Object res = chain.proceed();
   if (res instanceof int[]) {
    int[] lut = (int[]) res;
    if (lut.length >= 3 && lut[0] != 0) {
     if (lut[1] == 0) lut[1] = 100;
     if (lut[2] == 0) lut[2] = 100;
    }
   }
   return res;
  });
  mod.deoptMethod(mGetParam);
  mod.event("REGISTER mtk stock colour route");
 }

 private static boolean isImported(Field importedField, String id) {
  if (importedField == null || id == null) return false;
  try {
   Object names = importedField.get(null);
   return names instanceof List && ((List<?>) names).contains(id);
  } catch (Throwable ignored) {
   return false;
  }
 }

 private static void keepStockResolutionRule(Entry mod) throws Exception {
  String rules = CAM_P + "setting.rule.states.";
  Class<?> pref = mod.type(CAM_P + "setting.preference.ListPreference");
  Method mGetKey = pref.getMethod("getKey");
  for (String name : new String[]{"setValue", "setOverrideValue"}) {
   Method m = findMethod(pref, name, String.class, boolean.class);
   mod.hookMethod(m, chain -> {
    if (MtkVideoRoute.hides(MtkVideoRoute.RULE)) MtkVideoRoute.suspend();
    else MtkVideoRoute.enter(0);
    Object res;
    try {
     res = chain.proceed();
    } finally {
     MtkVideoRoute.leave();
    }
    if (mod.diag && Boolean.TRUE.equals(res)) {
     try {
      String k = String.valueOf(mGetKey.invoke(chain.getThisObject()));
      if (KEY.equals(k) || LIMITED_KEYS.contains(k)) {
       mod.record("MTK_ROUTE rule " + name + " " + k + "=" + chain.getArg(0));
      }
     } catch (Throwable ignored) {}
    }
    return res;
   });
   mod.deoptMethod(m);
  }

  Class<?>[] args = {String.class, int.class, boolean.class, boolean.class};
  for (String name : new String[]{"VideoBackQualityRuleState", "VideoFrontQualityRuleState", "MovieLutRuleState"}) {
   boolean onlyResolution = name.startsWith("MovieLut");
   Method m = findMethod(mod.type(rules + name), "changeState", args);
   mod.hookMethod(m, chain -> {
    boolean stock = !onlyResolution
      || "pref_video_quality_back_key_value".equals(chain.getArg(0))
      || "pref_video_quality_front_key_value".equals(chain.getArg(0));
    if (stock && assetOf(chosen(chain.getThisObject())) != null) stock = false;
    boolean high = rule8K(chain.getThisObject());
    MtkVideoRoute.enter(high ? MtkVideoRoute.STOCK_8K | MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM | MtkVideoRoute.RULE :
      stock ? (MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.RULE) : 0);
    try {
     return chain.proceed();
    } finally {
     MtkVideoRoute.leave();
    }
   });
   mod.deoptMethod(m);
  }

  Class<?> manager = mod.type(CAM_P + "setting.rule.SettingRuleManager");
  Class<?> state = mod.type(CAM_P + "setting.rule.RuleStateBase");
  Method ruleKey = state.getMethod("getKey");
  Method mTrigger = manager.getDeclaredMethod("triggerStateChange", state);
  mod.hookMethod(mTrigger, chain -> {
   boolean high = rule8K(chain.getArg(0));
   boolean stock = high || MtkVideoRoute.hides(MtkVideoRoute.WHOLE_RUN);
   try {
    if (!stock) stock = LIMITED_KEYS.contains((String) ruleKey.invoke(chain.getArg(0))) && driverLook(chosen(chain.getArg(0)));
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_ROUTE rule key fail " + t.getClass().getSimpleName());
   }
   MtkVideoRoute.enter(stock ? ((high ? MtkVideoRoute.STOCK_8K | MtkVideoRoute.MERGE_FILM : 0) | MtkVideoRoute.WHOLE_RUN | MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.RULE) : 0);
   try {
    return chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
  });
  mod.deoptMethod(mTrigger);

  Method mOnChange = mod.type(CAM_P + "setting.SettingManager").getDeclaredMethod("onSettingsChange", String.class, List.class);
  mod.hookMethod(mOnChange, chain -> {
   MtkVideoRoute.outside();
   try {
    return chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
  });
  mod.deoptMethod(mOnChange);
 }

 private static boolean eightK(Object settings) {
  if (settings == null) return false;
  try {
   return Boolean.TRUE.equals(call(call(settings,"getDependManager"),"isVideo8KOn"));
  } catch (Throwable ignored) {
   try { return "13".equals(String.valueOf(call(settings,"getSettingValueFromKey",
     "pref_video_quality_back_key_value",new Class<?>[0]))); }
   catch (Throwable unavailable) { return true; }
  }
 }

 private static boolean rule8K(Object rule) {
  try {
   Object listener = Entry.findField(rule.getClass(),"mTriggerListener").get(rule);
   return listener != null && eightK(call(listener,"getSetting"));
  } catch (Throwable ignored) { return false; }
 }

 private static boolean safeSize(Size size) {
  return size != null && MtkVideoRoute.supportedSize(size.getWidth(),size.getHeight());
 }

 private static String chosen(Object rule) {
  try {
   Object listener = Entry.findField(rule.getClass(), "mTriggerListener").get(rule);
   return listener == null ? null : selected(call(listener, "getSetting"));
  } catch (Throwable t) {
   return null;
  }
 }

 private static String selected(Object settings) {
  if (settings == null) return null;
  try {
   Object id = call(settings, "getSettingValueFromKey", KEY, new Class<?>[0]);
   return id instanceof String ? (String) id : null;
  } catch (Throwable t) {
   return null;
  }
 }

 private static int framesPerSecond(Object settings) {
  try {
   return Integer.parseInt(String.valueOf(call(settings, "getSettingValueFromKey", "pref_video_frame_rate_key_value", new Class<?>[0])).trim());
  } catch (Throwable t) {
   return 30;
  }
 }

 private static Context resolveContext(Entry mod) {
  Context ctx = mod.appCtx;
  if (ctx != null) return ctx;
  try {
   Class<?> holder = mod.type(CAM_P + "globalclass.AndroidContext");
   return (Context) holder.getMethod("get").invoke(holder.getMethod("instance").invoke(null));
  } catch (Throwable ignored) {
   return null;
  }
 }

 private static String previewPath(Entry mod, Look look) {
  if (!look.hdr) return look.asset;
  String baked = MtkLookPainter.bakedHlgPreviewPath(resolveContext(mod), look.asset);
  if (mod.diag) {
   if (baked != null) {
    if (LOGGED_HLG_BAKE.add(look.asset)) {
     mod.event("MTK_LOOK hlg preview " + look.asset + " baked=true");
    }
   } else {
    mod.record("MTK_LOOK hlg preview " + look.asset + " baked=false");
   }
  }
  return baked != null ? baked : look.asset;
 }

 private static int defaultLevelOf(Object entity) {
  if (entity == null) return 100;
  try {
   int def = Entry.findField(entity.getClass(), "defaultLevel").getInt(entity);
   if (def > 0) return def;
  } catch (Throwable ignored) {}
  try {
   Object extra = Entry.findField(entity.getClass(), "extra").get(entity);
   if (extra != null) {
    int def = Entry.findField(extra.getClass(), "defaultLevel").getInt(extra);
    if (def > 0) return def;
   }
  } catch (Throwable ignored) {}
  return 100;
 }

 private static File resolveCubeFile(Object entity) {
  if (entity == null) return null;
  try {
   Object extra = Entry.findField(entity.getClass(), "extra").get(entity);
   if (extra == null) return null;
   String cacheDir = null;
   try {
    Object rawDir = Entry.findField(entity.getClass(), "CUBE_CACHE_PATH").get(null);
    if (rawDir instanceof String && !((String) rawDir).isEmpty()) cacheDir = (String) rawDir;
   } catch (Throwable ignored) {}
   String[] fields = {"environmentImportCachePath", "environmentImportPath", "lutPath"};
   for (String name : fields) {
    try {
     Object val = Entry.findField(extra.getClass(), name).get(extra);
     if (!(val instanceof String) || ((String) val).isEmpty()) continue;
     String p = (String) val;
     File f = p.startsWith("/") ? new File(p)
       : ("environmentImportCachePath".equals(name) && cacheDir != null ? new File(cacheDir, p) : null);
     if (f != null && f.isFile() && f.length() > 0) return f;
    } catch (Throwable ignored) {}
   }
  } catch (Throwable ignored) {}
  return null;
 }

 private static Look current(Entry mod, Object settings) {
  if (settings == null) return null;
  MtkVideoRoute.suspend();
  try {
   Object modInfo = call(settings, "getCurrentModuleId");
   if (modInfo == null || !"video".equals(call(modInfo, "getModuleId"))) return null;
   if (eightK(settings)) return null;
   String id = selected(settings);
   if (id == null || "none".equals(id) || "stylecolor_vivid".equals(id)) return null;
   String asset = assetOf(id);
   Object pref = call(settings, "findCameraPreferenceFromKey", KEY);
   Object entity = pref != null ? call(pref, "getPreferenceDataByID", id) : null;
   if (asset == null) {
    File cubeFile = resolveCubeFile(entity);
    if (cubeFile != null) {
     asset = MtkLookPainter.cachedCubeStripPath(resolveContext(mod), cubeFile);
    }
   }
   if (asset == null) return null;
   Object depend = call(settings, "getDependManager");
   boolean dolby = false;
   if (depend != null) {
    for (String flag : new String[]{"isHdrTenPlusOpen", "isVideoLogModeOn", "isVideoDoubleVisionOn"}) {
     if (Boolean.TRUE.equals(call(depend, flag))) return null;
    }
    dolby = Boolean.TRUE.equals(call(depend, "isDolbyHdrOpen"));
   }
   if (framesPerSecond(settings) > FASTEST) return null;
   int level = 100;
   if (entity != null) {
    Object extra = Entry.findField(entity.getClass(), "extra").get(entity);
    if (extra != null) level = Entry.findField(extra.getClass(), "currentLevel").getInt(extra);
   }
   level = MtkVideoRoute.resolveActiveLevel(level, defaultLevelOf(entity));
   return new Look(id, asset, Math.max(0, Math.min(100, level)) / 100f, dolby);
  } catch (Throwable t) {
   if (mod.diag) mod.record("MTK_LOOK read fail " + t.getClass().getSimpleName());
   return null;
  } finally {
   MtkVideoRoute.leave();
  }
 }

 private static synchronized void show(Entry mod, Object settings, Object render, Method ask, Object request) throws Exception {
  if (settings == null || render == null) return;
  Object modInfo = call(settings, "getCurrentModuleId");
  boolean video = modInfo != null && "video".equals(call(modInfo, "getModuleId"));
  Look look = video ? current(mod, settings) : null;
  Look before = now;
  now = look;
  if (look != null) {
   ask.invoke(render, request, new Object[]{PREFIX + previewPath(mod, look), look.level});
  } else if (onScreen && video) {
   ask.invoke(render, request, new Object[]{"0", 0f});
  }
  onScreen = look != null;
  if (mod.diag && (look == null ? before != null : before == null || !look.toString().equals(before.toString()))) {
   mod.record("MTK_LOOK " + (look == null ? "off" : look));
  }
 }

 private static void installAppLook(Entry mod) throws Exception {
  Class<?> filter = mod.type(ADD + "filter.FilterAddition");
  Class<?> entity = mod.type(CAM_P + "entity.MovieLutDataEntity");
  Class<?> table = mod.type(mod.clsName("ColorFilterTypeInfo.java", "w7.a"));
  Constructor<?> newTable = table.getDeclaredConstructor(String.class, String.class, String.class, String.class, boolean.class);
  newTable.setAccessible(true);
  Class<?> requests = mod.type(CAM_P + "constant.glrender.RenderRequestType");
  Object request = requests.getField("PREVIEW_FILTER_RENDER_REQUEST").get(null);
  Method ask = mod.type(CAM_P + "glrender.api.IRenderController").getMethod("setPreviewRenderRequest", requests, Object[].class);
  Field settings = Entry.findField(filter, "mSettingManager");
  Field render = Entry.findField(filter, "mRenderController");
  Field idField = Entry.findField(entity, "id");
  Method lookup = mod.type(mod.clsName("ColorFilterTypeInfoFactory.java", "w7.c")).getDeclaredMethod("a", Context.class, String.class, boolean.class);
  Method update = filter.getDeclaredMethod("updateMovieLutRequest", entity);
  Method redraw = filter.getDeclaredMethod("updateFilterRender");
  Method param = filter.getDeclaredMethod("getMovieLutParam", entity);

  mod.hookMethod(lookup, chain -> {
   Object arg1 = chain.getArg(1);
   if (!(arg1 instanceof String)) return chain.proceed();
   String id = (String) arg1;
   if (!id.startsWith(PREFIX)) return chain.proceed();
   String asset = id.substring(PREFIX.length());
   return newTable.newInstance("x300_look", asset, null, null, false);
  });

  for (Method m : new Method[]{update, redraw}) {
   mod.hookMethod(m, chain -> {
    MtkVideoRoute.enter(MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM);
    Object res;
    try {
     res = chain.proceed();
    } finally {
     MtkVideoRoute.leave();
    }
    try {
     show(mod, settings.get(chain.getThisObject()), render.get(chain.getThisObject()), ask, request);
    } catch (Throwable t) {
     if (mod.diag) mod.record("MTK_LOOK refresh fail " + t.getClass().getSimpleName());
    }
    return res;
   });
   mod.deoptMethod(m);
  }

  mod.hookMethod(param, chain -> {
   MtkVideoRoute.enter(MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM);
   Object res;
   try {
    res = chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
   try {
    Object e = chain.getArg(0);
    if (e != null && res instanceof int[]) {
     int[] lut = (int[]) res;
     String id = (String) idField.get(e);
     if (lut.length >= 1 && (assetOf(id) != null || resolveCubeFile(e) != null)) {
      lut[0] = 0;
     } else if (driverLook(id)) {
      if (MtkVideoRoute.fixZeroDriverLut(lut, defaultLevelOf(e)) && mod.diag) {
       mod.record("MTK_LOOK driver zero-fix " + id + " " + Arrays.toString(lut));
      }
     }
     if (mod.diag) mod.record("MTK_LOOK driver " + id + " " + Arrays.toString(lut));
    }
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_LOOK param fail " + t.getClass().getSimpleName());
   }
   return res;
  });
  mod.deoptMethod(param);

  keepOnPreview(mod, requests);
  attempt(mod, "dolby preview lut", () -> enableDolbyPreviewLut(mod));
  attempt(mod, "video tone adjuster", () -> enableVideoToneAdjusterPreview(mod));

  Class<?> listCls = mod.type(CAM_P + "setting.api.PreferenceList");
  Method has = listCls.getMethod("isSupport", String.class);
  Method onChanged = filter.getDeclaredMethod("onSettingChanged", listCls);
  mod.hookMethod(onChanged, chain -> {
   MtkVideoRoute.enter(MtkVideoRoute.VIDEO_STYLE | MtkVideoRoute.MERGE_FILM);
   Object res;
   try {
    res = chain.proceed();
   } finally {
    MtkVideoRoute.leave();
   }
   try {
    Object prefList = chain.getArg(0);
    boolean ours = false;
    for (String k : new String[]{"pref_video_quality_back_key_value","pref_video_quality_front_key_value","pref_video_frame_rate_key_value",KEY, "pref_camera_movie_lut_intensities_key", "pref_movie_lut_film_mode", "pref_video_dolby_hdr", "pref_lut_dolby_state_key"}) {
     if (Boolean.TRUE.equals(has.invoke(prefList, k))) {
      ours = true;
      break;
     }
    }
    if (!ours) return res;
    Object sm = settings.get(chain.getThisObject());
    Look look = current(mod, sm);
    if (!(look == null && onScreen) && String.valueOf(look).equals(String.valueOf(now))) return res;
    show(mod, sm, render.get(chain.getThisObject()), ask, request);
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_LOOK change fail " + t.getClass().getSimpleName());
   }
   return res;
  });
  mod.deoptMethod(onChanged);

  restartWhenNeeded(mod);
  mod.event("REGISTER mtk app look");
 }

 private static void keepOnPreview(Entry mod, Class<?> requests) throws Exception {
  Map<Object, Object> coloured = new HashMap<>();
  coloured.put(requests.getField("PREVIEW_NORMAL_RENDER_REQUEST").get(null),
    requests.getField("PREVIEW_FILTER_RENDER_REQUEST").get(null));
  coloured.put(requests.getField("PREVIEW_EFFECT_ADJUSTER_RENDER_REQUEST").get(null),
    requests.getField("PREVIEW_EFFECT_ALL_RENDER_REQUEST").get(null));
  final Object reqAll = requests.getField("PREVIEW_EFFECT_ALL_RENDER_REQUEST").get(null);
  Class<?> builder = mod.type(mod.clsName("PreviewRenderRequestBuilder.java", "o7.v"));
  Class<?> core = mod.type(mod.clsName("RenderEngineCore.java", "l7.l"));
  Class<?> rb = mod.type("com.vivo.viengine.session.RenderRequestBuilder");
  Field coreField = Entry.findField(builder, "b");
  Method mSettings = core.getMethod("m0");
  Method mValues = core.getMethod("i0");
  Class<?> state = mValues.getReturnType();
  Field table = Entry.findField(state, "n");
  Method setTable = state.getMethod("j4", String.class);
  Method setLevel = state.getMethod("h4", float.class);
  Method tmpHasBit = null;
  try {
   tmpHasBit = Entry.findMethodBySig(builder, "x", boolean.class, state);
   tmpHasBit.setAccessible(true);
  } catch (Throwable t) {
   mod.event("UNAVAILABLE mtk hasBitEffect " + t.getClass().getSimpleName());
  }
  final Method hasBitEffect = tmpHasBit;
  ThreadLocal<Object[]> frame = new ThreadLocal<>();

  for (String name : new String[]{"h", "g", "i"}) {
   Method m = builder.getDeclaredMethod(name, rb, requests);
   mod.hookMethod(m, chain -> {
    Object builderObj = chain.getArg(0);
    Object req = chain.getArg(1);
    Object nextReq = req;
    if (builderObj != null) {
     Object[] cached = frame.get();
     if (cached != null && cached[0] == builderObj) {
      if (cached[1] != null) nextReq = cached[1];
      if ("i".equals(name)) frame.remove();
      if (nextReq != req) {
       Object[] a = chain.getArgs().toArray();
       a[1] = nextReq;
       return chain.proceed(a);
      }
      return chain.proceed();
     }
    }
    Object wanted = coloured.get(req);
    if (wanted == null && !coloured.containsValue(req)) {
     if (builderObj != null) {
      if ("i".equals(name)) frame.remove();
      else frame.set(new Object[]{builderObj, null});
     }
     return chain.proceed();
    }
    try {
     Object engine = coreField.get(chain.getThisObject());
     Object manager = engine != null ? mSettings.invoke(engine) : null;
     if (manager == null) return chain.proceed();
     Object cur = mValues.invoke(engine);
     Object modInfo = call(manager, "getCurrentModuleId");
     boolean isVideo = modInfo != null && "video".equals(call(modInfo, "getModuleId"));
     Look look = isVideo ? current(mod, manager) : null;
     boolean bitOn = isVideo && hasBitEffect != null && cur != null
       && Boolean.TRUE.equals(hasBitEffect.invoke(chain.getThisObject(), cur));
     if (look != null) {
      if (cur != null) {
       setTable.invoke(cur, PREFIX + previewPath(mod, look));
       setLevel.invoke(cur, look.level);
      }
      if (bitOn) nextReq = reqAll;
      else if (wanted != null) nextReq = wanted;
     } else {
      if (cur != null && String.valueOf(table.get(cur)).startsWith(PREFIX)) {
       setTable.invoke(cur, "0");
      }
      if (bitOn) nextReq = reqAll;
     }
     if (builderObj != null) {
      if ("i".equals(name)) frame.remove();
      else frame.set(new Object[]{builderObj, nextReq});
     }
     if (mod.diag && "h".equals(name)) {
      mod.event("MTK_LOOK preview=" + nextReq + (nextReq != req ? " (was " + req + ") " : " ") + look + (bitOn ? " [BIT]" : ""));
     }
    } catch (Throwable t) {
     if (builderObj != null) frame.remove();
     if (mod.diag) mod.record("MTK_LOOK preview fail " + t.getClass().getSimpleName());
    }
    if (nextReq != req) {
     Object[] a = chain.getArgs().toArray();
     a[1] = nextReq;
     return chain.proceed(a);
    }
    return chain.proceed();
   });
   mod.deoptMethod(m);
  }
 }

 private static void enableVideoToneAdjusterPreview(Entry mod) throws Exception {
  String bitClsName = ADD + "blueimagetone.BlueImageToneAdjusterAddition";
  wrapRoute(mod, bitClsName, MtkVideoRoute.VIDEO_STYLE,
    "unnecessaryPreviewRenderRequest", "resetEffectParam");
  Class<?> bitCls = mod.type(bitClsName);
  List<String> toDeopt = Arrays.asList(
    "applyBitEffectAdjusterToGL", "setBitEffectAdjusterParamsInfo",
    "applyDefaultValue", "applyBitEffectAdjusterForDemoBox",
    "isSupportVideoMultiStyle");
  for (Method m : bitCls.getDeclaredMethods()) {
   if (!toDeopt.contains(m.getName()) || m.isBridge()) continue;
   m.setAccessible(true);
   mod.deoptMethod(m);
  }
  wrapRoute(mod, ADD + "effectadjuster.EffectAdjusterAddition", MtkVideoRoute.VIDEO_STYLE,
    "applyEffectAdjuster", "resetEffectParam");
  mod.event("REGISTER mtk video tone adjuster preview");
 }

 private static boolean isDolbySessionType(Object sessionType) {
  if (!(sessionType instanceof Enum)) return false;
  String name = ((Enum<?>) sessionType).name();
  return "VIDEO_DOLBY_HDR".equals(name) || "VIDEO_SUPPER_AI_HD_DOLBY_HDR".equals(name);
 }

 private static void enableDolbyPreviewLut(Entry mod) throws Exception {
  Class<?> builderCls = mod.type(CAM_P + "glrender.RenderSessionParameter$Builder");
  Field fSessionType = Entry.findField(builderCls, "renderSessionType");
  Method mGetNodes = builderCls.getDeclaredMethod("getSessionRenderNodes");
  mGetNodes.setAccessible(true);
  Method mBuild = builderCls.getDeclaredMethod("build");
  mBuild.setAccessible(true);
  mod.hookMethod(mGetNodes, chain -> {
   Object res = chain.proceed();
   try {
    Object type = fSessionType.get(chain.getThisObject());
    if (isDolbySessionType(type) && res instanceof List) {
     @SuppressWarnings("unchecked")
     List<Object> list = (List<Object>) res;
     if (!list.contains("VICameraLUTNode")) {
      List<Object> out;
      try {
       list.add("VICameraLUTNode");
       out = list;
      } catch (UnsupportedOperationException e) {
       out = new ArrayList<>(list);
       out.add("VICameraLUTNode");
      }
      if (mod.diag) mod.event("MTK_LOOK dolby session +VICameraLUTNode (" + ((Enum<?>) type).name() + ")");
      return out;
     }
    }
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_LOOK dolby session nodes fail " + t.getClass().getSimpleName());
   }
   return res;
  });
  mod.deoptMethod(mGetNodes);
  mod.deoptMethod(mBuild);
  mod.event("REGISTER mtk dolby session VICameraLUTNode");

  Class<?> normalCls = mod.type(mod.clsName("NormalRenderRequestBuilder.java", "o7.t"));
  Class<?> coreCls = mod.type(mod.clsName("RenderEngineCore.java", "l7.l"));
  Class<?> sessionTypeCls = mod.type(CAM_P + "constant.glrender.RenderSessionType");
  Class<?> rbCls = mod.type("com.vivo.viengine.session.RenderRequestBuilder");
  Method mAllow = normalCls.getDeclaredMethod("c", String.class);
  mAllow.setAccessible(true);

  Field tmpCoreField = null;
  for (Class<?> cur = normalCls; cur != null && tmpCoreField == null; cur = cur.getSuperclass()) {
   for (Field f : cur.getDeclaredFields()) {
    if (coreCls.isAssignableFrom(f.getType())) {
     f.setAccessible(true);
     tmpCoreField = f;
     break;
    }
   }
  }
  final Field normalCoreField = tmpCoreField != null ? tmpCoreField : Entry.findField(normalCls, "b");

  Method tmpSessParam = null;
  Method tmpSessType = null;
  for (Method m : coreCls.getDeclaredMethods()) {
   if (m.getParameterTypes().length != 0 || m.isBridge() || Modifier.isStatic(m.getModifiers())) continue;
   Class<?> rt = m.getReturnType();
   if (rt.isPrimitive() || rt == String.class || rt == Object.class) continue;
   for (Method inner : rt.getDeclaredMethods()) {
    if (inner.getParameterTypes().length == 0 && inner.getReturnType() == sessionTypeCls && !inner.isBridge() && !Modifier.isStatic(inner.getModifiers())) {
     m.setAccessible(true);
     inner.setAccessible(true);
     tmpSessParam = m;
     tmpSessType = inner;
     break;
    }
   }
   if (tmpSessParam != null) break;
  }
  if (tmpSessParam == null) {
   tmpSessParam = coreCls.getMethod("l0");
   tmpSessType = tmpSessParam.getReturnType().getMethod("e");
  }
  final Method mSessionParam = tmpSessParam;
  final Method mSessionType = tmpSessType;
  AtomicBoolean firstDolbyNode = new AtomicBoolean();

  mod.hookMethod(mAllow, chain -> {
   Object res = chain.proceed();
   if (!Boolean.FALSE.equals(res) || !"VICameraLUTNode".equals(chain.getArg(0))) return res;
   try {
    Object engine = normalCoreField.get(chain.getThisObject());
    if (engine == null) return res;
    Object sessParam = mSessionParam.invoke(engine);
    if (sessParam == null) return res;
    Object sessType = mSessionType.invoke(sessParam);
    if (isDolbySessionType(sessType)) {
     if (firstDolbyNode.compareAndSet(false, true) || mod.diag) {
      mod.event("MTK_LOOK dolby allow VICameraLUTNode (" + ((Enum<?>) sessType).name() + ")");
     }
     return Boolean.TRUE;
    }
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_LOOK dolby node check fail " + t.getClass().getSimpleName());
   }
   return res;
  });
  mod.deoptMethod(mAllow);
  for (Method m : normalCls.getDeclaredMethods()) {
   if (m.isBridge()) continue;
   Class<?>[] pt = m.getParameterTypes();
   if (pt.length == 1 && pt[0] == rbCls) {
    mod.deoptMethod(m);
   }
  }
  mod.event("REGISTER mtk dolby NormalRenderRequestBuilder.c");
 }

 private static boolean canConnect() {
  return borderInstalled && direct && active == null && !recording;
 }

 private static boolean connected() {
  return borderInstalled && active != null && !recording;
 }

 private static void restartWhenNeeded(Entry mod) throws Exception {
  Class<?> type = mod.type(CAM_P + "setting.SettingBusinessProcessor");
  Class<?> item = mod.type(CAM_P + "setting.SettingBusinessProcessor$CameraAndModuleItem");
  Method m = type.getDeclaredMethod("checkChangeSession", List.class, item);
  mod.hookMethod(m, chain -> {
   Object res = chain.proceed();
   if (mod.diag) mod.record("MTK_LOOK settings=" + chain.getArg(0) + " rebuild=" + res);
   if (!Boolean.FALSE.equals(res)) return res;
   if (!(chain.getArg(0) instanceof List)) return res;
   List<?> changes = (List<?>)chain.getArg(0);
   boolean spec = false;
   for (Object k : changes) if (MtkVideoRoute.specKey(k)) spec = true;
   if (!spec && !changes.contains(KEY)) return res;
   try {
    Object settings = call(chain.getThisObject(), "setting");
    if (spec && connected() && !recording) {
     Object module = call(settings,"getCurrentModuleId");
     if (module!=null && "video".equals(call(module,"getModuleId"))) return Boolean.TRUE;
    }
    boolean toApp = canConnect() && current(mod, settings) != null;
    boolean toDriver = !toApp && connected() && driverLook(selected(settings));
    if (!toApp && !toDriver) return res;
    if (mod.diag) mod.record("MTK_LOOK rebuild session target=" + (toApp ? "app" : "driver"));
    return Boolean.TRUE;
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_LOOK rebuild check fail " + t.getClass().getSimpleName());
    return res;
   }
  });
 }

 private static void installFilmBorder(Entry mod) {
  try {
   mod.type(MISSING_BORDER);
   mod.event("MTK_BORDER stock exists");
   return;
  } catch (ClassNotFoundException expected) {
  } catch (Throwable t) {
   mod.event("MTK_BORDER check fail " + t.getClass().getSimpleName());
   return;
  }
  try {
   Api api = new Api(mod);
   Class<?> mgrCls = mod.type(ADD + "AdditionManager");
   Field fCtrl = Entry.findField(mgrCls, "mModuleController");
   Method create = mgrCls.getDeclaredMethod("createAddition", String.class);
   mod.hookMethod(create, chain -> {
    if (!MISSING_BORDER.equals(chain.getArg(0))) return chain.proceed();
    try {
     Object controller = fCtrl.get(chain.getThisObject());
     if (mod.diag) mod.event("MTK_BORDER addition supplied");
     return new Border(mod, api, chain.getThisObject(), controller).asAddition();
    } catch (Throwable t) {
     mod.event("MTK_BORDER addition fail " + t.getClass().getSimpleName());
     return chain.proceed();
    }
   });

   Field effect = Entry.findField(api.renderClass, "mEffectEngine");
   mod.hookMethod(api.renderClass.getDeclaredMethod("create"), chain -> {
    Object res = chain.proceed();
    Border owner = active;
    if (owner == null || owner.render != chain.getThisObject()) return res;
    try {
     Object unused = effect.get(chain.getThisObject());
     effect.set(chain.getThisObject(), null);
     if (unused != null) call(unused, "release");
    } catch (Throwable t) {
     if (mod.diag) mod.record("MTK_BORDER effect release fail " + t.getClass().getSimpleName());
    }
    return res;
   });

   mod.hookMethod(api.renderClass.getDeclaredMethod("process", long.class, int.class), chain -> {
    Object res = chain.proceed();
    Border border = active;
    if (border != null && border.render == chain.getThisObject() && Boolean.TRUE.equals(res)) {
     border.painter.draw();
    }
    return res;
   });

   mod.hookMethod(api.renderClass.getDeclaredMethod("drawToSurface", int.class), chain -> {
    Border border = active;
    if (border == null || border.render != chain.getThisObject()) {
     return chain.proceed();
    }
    Look look = now;
    Context ctx = border.appContext();
    if (look == null || ctx == null) return chain.proceed();
    int tex = ((Integer) chain.getArg(0)).intValue();
    int painted = border.colours.paint(tex, border.width, border.height, ctx, look.asset, look.level, border.hdr);
    if (mod.diag && !border.firstFrameLogged) {
     border.firstFrameLogged = true;
     mod.record("MTK_LOOK rec first-frame hdr=" + border.hdr + " look=" + look + " tex=" + tex + "->" + painted);
    }
    if (painted != tex) {
     Object[] a = chain.getArgs().toArray();
     a[0] = painted;
     return chain.proceed(a);
    }
    return chain.proceed();
   });

   makeRoomForBars(mod, api);
   snapshotsFromEngine(mod);
   borderInstalled = true;
   mod.event("REGISTER mtk film border");
  } catch (Throwable t) {
   mod.event("UNAVAILABLE mtk film border " + t.getClass().getSimpleName() + " " + t.getMessage());
  }
 }

 private static void makeRoomForBars(Entry mod, Api api) throws Exception {
  Class<?> param = mod.type(CAM_P + "mediacodec.api.VMediaEncoderParam");
  Class<?> bundle = mod.type(CAM_P + "mediacodec.api.MultiMediaEncoderParam");
  Method bars = param.getDeclaredMethod("isArriFilmWatermarkOn");
  Method children = bundle.getDeclaredMethod("getMediaEncoderParamList");
  Field size = Entry.findField(param, "videoEncoderSize");
  Method configure = mod.type(mod.clsName("VMediaRecorderEncoder.java", "z8.f0")).getDeclaredMethod("e", param, boolean.class);
  mod.hookMethod(configure, chain -> {
   Object targetVideo = null;
   Size oldSize = null;
   try {
    Object video = chain.getArg(0);
    if (bundle.isInstance(video)) {
     List<?> list = (List<?>) children.invoke(video);
     if (list != null && !list.isEmpty()) video = list.get(0);
    }
    if (video != null && !engineFailed && Boolean.TRUE.equals(bars.invoke(video))) {
     Size old = (Size) size.get(video);
     if (safeSize(old)) {
      int bar = ((Integer) api.borderWidth.invoke(null, Math.max(old.getWidth(), old.getHeight()))).intValue();
      targetVideo = video;
      oldSize = old;
      Size grown = new Size(old.getWidth(), old.getHeight() + 2 * bar);
      size.set(video, grown);
      if (mod.diag) mod.record("MTK_BORDER encoder " + old + "->" + grown);
     }
    }
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_BORDER encoder size fail " + t.getClass().getSimpleName());
   }
   try {
    return chain.proceed();
   } finally {
    if (targetVideo != null) {
     try {
      size.set(targetVideo, oldSize);
     } catch (Throwable ignored) {}
    }
   }
  });
 }

 private static void snapshotsFromEngine(Entry mod) throws Exception {
  int hits = 0;
  String[][] places = {
    {mod.clsName("StateRecordingCapturing_VideoBase.java", "y9.b0"), "w"},
    {mod.clsName("StateRecording_VideoBase.java", "y9.r0"), "u"}
  };
  for (String[] place : places) {
   for (Method m : mod.type(place[0]).getDeclaredMethods()) {
    if (!place[1].equals(m.getName()) || m.isBridge()) continue;
    m.setAccessible(true);
    mod.hookMethod(m, chain -> {
     Boolean prev = SNAPSHOT.get();
     SNAPSHOT.set(active != null);
     try {
      return chain.proceed();
     } finally {
      if (prev == null) SNAPSHOT.remove();
      else SNAPSHOT.set(prev);
     }
    });
    hits++;
   }
  }
  Method isOn = mod.type(CAM_P + "setting.SettingDependManager").getDeclaredMethod("isFilmWatermarkOn");
  mod.hookMethod(isOn, chain -> {
   Object res = chain.proceed();
   if (Boolean.TRUE.equals(res) || Boolean.TRUE.equals(SNAPSHOT.get())) {
    try { if (Boolean.TRUE.equals(call(chain.getThisObject(),"isVideo8KOn"))) return Boolean.FALSE; }
    catch (Throwable ignored) {}
   }
   if (Boolean.TRUE.equals(SNAPSHOT.get())) return Boolean.TRUE;
   return res;
  });
  mod.deoptMethod(isOn);
  if (hits != 2 || mod.diag) mod.event("MTK_BORDER snapshot hooks=" + hits + "/2");
 }

 private static final class Api {
  final Class<?> addition, managerApi, names, watermarkGet, recordType, imageType;
  final Class<?> orientationManager, threads, rotationGet, metadataListener;
  final Class<?> renderClass, captureListener, configBuilder, colorMode, effectType, utils;
  final Constructor<?> engine;
  final Method prepare, start, reset, release, takePicture, borderWidth;
  final Method additionGet, buildConfig, setEffect;
  final Field engineRender, recordSize, recordSurface;

  Api(Entry mod) throws Exception {
   addition = mod.type(ADD + "api.IAddition");
   managerApi = mod.type(ADD + "api.IAdditionInnerManager");
   names = mod.type(ADD + "api.AdditionName");
   watermarkGet = mod.type(ADD + "api.watermark.WatermarkAdditionGet");
   rotationGet = mod.type(ADD + "api.imagerotation.ImageRotationAdditionGet");
   metadataListener = mod.type(ADD + "api.postdata.MetadataListener");
   recordType = mod.type(CAM_P + "constant.video.RecordType");
   imageType = mod.type(CAM_P + "utils.storageutils.storeentity.ImageType");
   orientationManager = mod.type(CAM_P + "globalclass.orientation.OrientationManager");
   threads = mod.type(CAM_P + "globalclass.ThreadManager");
   utils = mod.type(CAM_P + "utils.watermark.WatermarkUtils");
   borderWidth = utils.getDeclaredMethod("getBoderderWidth", int.class);
   borderWidth.setAccessible(true);
   additionGet = addition.getMethod("get", Object.class, Object.class, Object[].class);

   Class<?> session = mod.type(CAM_P + "cameradevice.api.param.SessionParam");
   recordSize = Entry.findField(session, "recordSize");
   recordSurface = Entry.findField(session, "recordSurface");

   renderClass = mod.type(ENGINE + "render.PAGBorderWatermarkRender");
   captureListener = mod.type(ENGINE + "CaptureResultListener");
   configBuilder = mod.type(ENGINE + "PAGBorderWatermarkConfig$Builder");
   colorMode = mod.type(ENGINE + "ColorMode");
   effectType = mod.type("com.vivo.mediaeffectsdk.motioneffect.api.entity.effect.VMEffectType");
   Class<?> type = mod.type(ENGINE + "PAGBorderWatermarkEffectEngine");
   engine = type.getConstructor(Context.class);
   prepare = type.getMethod("prepare", int.class, int.class, colorMode);
   start = type.getMethod("start", mod.type(ENGINE + "PAGBorderWatermarkConfig"));
   reset = type.getMethod("reset");
   release = type.getMethod("release");
   takePicture = type.getMethod("takePicture", long.class, Handler.class, captureListener);
   engineRender = Entry.findField(type, "mRender");
   setEffect = configBuilder.getMethod("setEffect", AssetManager.class, String.class, effectType);
   buildConfig = configBuilder.getMethod("build");
  }
 }

 @SuppressWarnings({"unchecked", "rawtypes"})
 private static Object constant(Class<?> type, String name) {
  return Enum.valueOf((Class<Enum>) type.asSubclass(Enum.class), name);
 }

 private static final class Border implements InvocationHandler {
  private final Entry mod;
  private final Api api;
  private final Object manager;
  private final Object controller;
  private final Object metadataTap;
  volatile MtkBorderPainter painter = new MtkBorderPainter();
  volatile MtkLookPainter colours = new MtkLookPainter();
  volatile Object render;
  volatile int width;
  volatile int height;
  volatile boolean hdr;
  volatile boolean firstFrameLogged;
  private Size sessionSize;
  private boolean sessionBars;
  private volatile CaptureResult latest;
  private Object engine;
  private boolean tapping;

  Border(Entry mod, Api api, Object manager, Object controller) {
   this.mod = mod;
   this.api = api;
   this.manager = manager;
   this.controller = controller;
   this.metadataTap = Proxy.newProxyInstance(api.addition.getClassLoader(), new Class<?>[]{api.metadataListener},
     (proxy, m, args) -> {
      if (m.getDeclaringClass() == Object.class) return identity(proxy, m, args);
      if ("onMetadataCallback".equals(m.getName()) && args != null && args.length >= 2) {
       latest = (CaptureResult) args[1];
      }
      return empty(m.getReturnType());
     });
  }

  Object asAddition() {
   return Proxy.newProxyInstance(api.addition.getClassLoader(), new Class<?>[]{api.addition}, this);
  }

  Context appContext() {
   Context ctx = mod.appCtx;
   if (ctx != null) return ctx;
   try {
    Class<?> holder = mod.type(CAM_P + "globalclass.AndroidContext");
    return (Context) holder.getMethod("get").invoke(holder.getMethod("instance").invoke(null));
   } catch (Throwable ignored) {
    return null;
   }
  }

  private static Object identity(Object proxy, Method m, Object[] args) {
   switch (m.getName()) {
    case "equals": return args != null && args.length > 0 && proxy == args[0];
    case "hashCode": return System.identityHashCode(proxy);
    default: return "X300MtkBorder@" + Integer.toHexString(System.identityHashCode(proxy));
   }
  }

  private static Object empty(Class<?> type) {
   if (type == boolean.class) return Boolean.FALSE;
   if (type == int.class) return 0;
   if (type == long.class) return 0L;
   if (type == float.class) return 0f;
   return null;
  }

  @Override
  public Object invoke(Object proxy, Method m, Object[] args) {
   if (m.getDeclaringClass() == Object.class) return identity(proxy, m, args);
   switch (m.getName()) {
    case "get": return args != null && args.length >= 2 ? args[1] : null;
    case "getAdditionInnerManager": return api.managerApi.isInstance(manager) ? manager : null;
    case "handleAdditionCommand":
    case "handleModuleEvent":
    case "onStatePrepareRecording":
    case "onStateRecordingStopping":
    case "exit": break;
    default: return empty(m.getReturnType());
   }
   MtkVideoRoute.suspend();
   try {
    switch (m.getName()) {
     case "handleAdditionCommand":
      command(args != null && args.length > 0 ? (Object[]) args[0] : null);
      break;
     case "handleModuleEvent":
      if (args != null && args.length > 0) moduleEvent(args[0]);
      break;
     case "onStatePrepareRecording":
      recording = true;
      rewind();
      tapMetadata(true);
      break;
     case "onStateRecordingStopping":
      recording = false;
      rewind();
      tapMetadata(false);
      break;
     default:
      recording = false;
      direct = false;
      try { tapMetadata(false); } finally { releaseEngine(); }
    }
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_BORDER " + m.getName() + " fail " + t.getClass().getSimpleName() + " " + t.getMessage());
   } finally {
    MtkVideoRoute.leave();
   }
   return empty(m.getReturnType());
  }

  private Object settings() throws Exception {
   return call(controller, "getSettingManager");
  }

  private boolean depends(String question) throws Exception {
   return Boolean.TRUE.equals(call(call(settings(), "getDependManager"), question));
  }

  private Object addition(String name) throws Exception {
   return call(manager, "getAddition", constant(api.names, name));
  }

  private void command(Object[] args) throws Exception {
   if (args == null || args.length < 2 || !(args[0] instanceof Enum)) return;
   String name = ((Enum<?>) args[0]).name();
   if ("createSession".equals(name)) createSession(args[1]);
   else if ("capture".equals(name)) capture(args[1]);
  }

  private synchronized void createSession(Object session) throws Exception {
   direct = false;
   try { tapMetadata(false); } catch (Throwable t) { mod.event("MTK_BORDER detach metadata failed"); }
   releaseEngine();
   engineFailed = false;
   recording = false;
   Size size = (Size) api.recordSize.get(session);
   Object sm = settings();
   if (!safeSize(size) || eightK(sm) || framesPerSecond(sm)>FASTEST) {
    now = null;
    if (mod.diag) mod.record("MTK_BORDER stock session "+size+" fps="+framesPerSecond(sm));
    return;
   }
   boolean bars = depends("isFilmWatermarkOn");
   direct = !bars && api.recordSurface.get(session) != null;
   Look look = current(mod, settings());
   if (!bars && (look == null || !direct)) {
    if (mod.diag) {
     mod.record("MTK_BORDER driver session " + api.recordSize.get(session)
       + " look=" + selected(settings()) + " direct=" + direct);
    }
    return;
   }
   engineFailed = true;
   hdr = depends("isDolbyHdrOpen");
   firstFrameLogged = false;
   painter = new MtkBorderPainter();
   colours = new MtkLookPainter();
   sessionSize = size;
   sessionBars = bars;
   Object next = api.engine.newInstance(call(controller, "getContext"));
   render = api.engineRender.get(next);
   active = this;
   try {
    Surface input = (Surface) api.prepare.invoke(next, size.getWidth(), size.getHeight(),
      constant(api.colorMode, hdr ? "HDR_10BIT_BT2020_HLG" : "SDR_8BIT"));
    if (input == null) throw new IllegalStateException("engine gave no input surface");
    api.recordSurface.set(session, input);
    engine = next;
   } finally {
    if (engine == null) {
     active = null;
     render = null;
     api.release.invoke(next);
    }
   }
   engineFailed = false;
   if (mod.diag) mod.record("MTK_BORDER session " + size + " bars=" + bars + " hdr=" + hdr + " look=" + look);
  }

  private synchronized void rewind() throws Exception {
   if (engine != null) api.reset.invoke(engine);
  }

  private synchronized void releaseEngine() throws Exception {
   Object old = engine;
   engine = null;
   render = null;
   if (active == this) active = null;
   sessionSize = null;
   hdr = false;
   if (old != null) api.release.invoke(old);
  }

  private void moduleEvent(Object event) throws Exception {
   Object type = call(event, "g");
   if (!(type instanceof Enum)
     || !"EVENT_MODULE_MEDIA_ENCODER_PREPARED_COMPLETE".equals(((Enum<?>) type).name())) return;
   if (engine != null) startRecording((Surface) call(event, "a", 0), sessionBars);
   else if (mod.diag) mod.record("MTK_BORDER record direct look=" + selected(settings()));
  }

  private synchronized void startRecording(Surface encoder, boolean bars) throws Exception {
   if (engine == null || encoder == null) {
    if (mod.diag) mod.record("MTK_BORDER encoder ready engine=" + engine + " surface=" + encoder);
    return;
   }
   Object sm = settings();
   // Never read dimensions from a newer camera configuration for this surface.
   Size size = sessionSize;
   boolean stale = eightK(sm) || framesPerSecond(sm)>FASTEST || hdr!=depends("isDolbyHdrOpen");
   if (stale) mod.event("MTK_BORDER setting change during encoder setup");
   int w = size.getWidth();
   int bar = bars ? ((Integer) api.borderWidth.invoke(null, w)).intValue() : 0;
   int h = size.getHeight() + 2 * bar;
   int held = heldAngle();
   this.width = w;
   this.height = h;
   this.firstFrameLogged = false;
   now = stale ? null : current(mod, sm);
   Bitmap bottom = !bars ? null
     : MtkBorderPainter.bottomBar(text("Left"), text("Center"), text("Right"), modelText(sm), w, bar);
   painter.configure(bottom, w, h, bar, held == 90 || held == 180, hdr ? 0.75f : 1f);

   float[] picture = new float[16];
   float[] output = new float[16];
   Matrix.setIdentityM(output, 0);
   Matrix.setIdentityM(picture, 0);
   Matrix.translateM(picture, 0, 0.5f, 0.5f, 0);
   Matrix.scaleM(picture, 0, 1, -h / (float) size.getHeight(), 1);
   Matrix.translateM(picture, 0, -0.5f, -0.5f, 0);

   Object config = api.configBuilder.getConstructor().newInstance();
   call(config, "setOutputSurface", encoder);
   config.getClass().getMethod("setOutputSize", int.class, int.class).invoke(config, w, h);
   api.setEffect.invoke(config, null, "x300-film-border", constant(api.effectType, "THEME"));
   call(config, "setVideoViewportRect", new RectF(0, bar, w, h - bar));
   config.getClass().getMethod("setTransformMatrix", float[].class).invoke(config, (Object) picture);
   config.getClass().getMethod("setOutputMatrix", float[].class).invoke(config, (Object) output);
   config.getClass().getMethod("setUseHdrColorSpace", boolean.class).invoke(config, hdr);
   api.start.invoke(engine, api.buildConfig.invoke(config));
   if (mod.diag) mod.record("MTK_BORDER recording " + w + "x" + h + " bar=" + bar + " held=" + held + " look=" + now);
  }

  private int heldAngle() {
   try {
    Object angle = api.additionGet.invoke(addition("ImageRotationAddition"),
      constant(api.rotationGet, "getDeviceOrientation"), 0, new Object[0]);
    if (angle instanceof Integer) return ((Integer) angle).intValue();
   } catch (Throwable ignored) {}
   return deviceAngle();
  }

  private int deviceAngle() {
   try {
    Object inst = api.orientationManager.getMethod("instance").invoke(null);
    return ((Integer) call(inst, "getDeviceOrientation")).intValue();
   } catch (Throwable ignored) {
    return 0;
   }
  }

  private Bitmap text(String side) {
   try {
    return (Bitmap) api.additionGet.invoke(addition("WatermarkAddition"),
      constant(api.watermarkGet, "getVideoBorderBottom" + side + "Bitmap"), null,
      new Object[]{constant(api.recordType, "NORMAL_RECORDER")});
   } catch (Throwable t) {
    if (mod.diag) mod.record("MTK_BORDER no " + side + " text " + t.getClass().getSimpleName());
    return null;
   }
  }

  private String modelText(Object sm) {
   try {
    Object front = call(call(sm, "getCurrentCameraId"), "isFront");
    Object logo = api.utils.getMethod("generateLogoText", boolean.class).invoke(null, Boolean.TRUE.equals(front));
    return (String) call(logo, "getFullName");
   } catch (Throwable ignored) {
    return null;
   }
  }

  private void tapMetadata(boolean on) throws Exception {
   if (on == tapping || (on && engine == null)) return;
   call(addition("PostDataAddition"), on ? "addListener" : "removeListener", metadataTap);
   tapping = on;
   if (!on) latest = null;
  }

  private synchronized void capture(Object request) throws Exception {
   if (engine == null) return;
   Object bundle = call(request, "getStorageBundle");
   if (bundle == null) return;

   if (latest != null) call(bundle, "j1", latest);
   call(bundle, "d1", constant(api.imageType, "BITMAP"));
   call(bundle, "r", deviceAngle());
   Object listener = Proxy.newProxyInstance(api.addition.getClassLoader(), new Class<?>[]{api.captureListener},
     (proxy, m, args) -> {
      if (m.getDeclaringClass() == Object.class) return identity(proxy, m, args);
      try {
       if ("onCaptureResult".equals(m.getName()) && args != null && args.length > 0) {
        save(request, bundle, args[0]);
       } else {
        giveUp(bundle, args != null && args.length > 1 ? String.valueOf(args[1]) : "error");
       }
      } catch (Throwable t) {
       if (mod.diag) mod.record("MTK_BORDER snapshot fail " + t.getClass().getSimpleName());
       giveUp(bundle, t.toString());
      }
      return null;
     });
   Handler saver = (Handler) api.threads.getMethod("imageSaveHandler").invoke(null);
   api.takePicture.invoke(engine, ((Long) call(bundle, "K")).longValue(), saver, listener);
  }

  private void save(Object request, Object bundle, Object frame) throws Exception {
   boolean tenBit = "RGBA_1010102".equals(String.valueOf(Entry.findField(frame.getClass(), "format").get(frame)));
   Bitmap picture = MtkBorderPainter.snapshot(
     (byte[]) Entry.findField(frame.getClass(), "data").get(frame),
     Entry.findField(frame.getClass(), "width").getInt(frame),
     Entry.findField(frame.getClass(), "height").getInt(frame),
     tenBit);
   call(bundle, "O0", picture);
   call(call(controller, "getISaveManager"), "enqueueNonVifSavingRequest", request);
  }

  private void giveUp(Object bundle, String why) {
   if (mod.diag) mod.record("MTK_BORDER snapshot dropped " + why);
   try {
    call(call(controller, "getISaveManager"), "removePhotoSavingRequest", ((Long) call(bundle, "b")).longValue());
   } catch (Throwable ignored) {}
  }
 }

 private static Method findMethod(Class<?> cls, String name, Class<?>... params) throws NoSuchMethodException {
  for (Class<?> cur = cls; cur != null; cur = cur.getSuperclass()) {
   try {
    Method m = cur.getDeclaredMethod(name, params);
    m.setAccessible(true);
    return m;
   } catch (NoSuchMethodException ignored) {}
  }
  throw new NoSuchMethodException(cls.getName() + "." + name);
 }

 private static Object call(Object target, String name, Object... args) throws Exception {
  if (target == null) return null;
  Method m = resolveMethod(target.getClass(), name, args);
  m.setAccessible(true);
  return m.invoke(target, args);
 }

 private static Method resolveMethod(Class<?> cls, String name, Object[] args) throws NoSuchMethodException {
  int argc = args == null ? 0 : args.length;
  for (Class<?> cur = cls; cur != null; cur = cur.getSuperclass()) {
   for (Method m : cur.getDeclaredMethods()) {
    if (!m.getName().equals(name) || m.isBridge() || Modifier.isStatic(m.getModifiers())) continue;
    if (matchesArgs(m.getParameterTypes(), args, argc)) return m;
   }
  }
  for (Class<?> iface : cls.getInterfaces()) {
   try {
    return resolveMethod(iface, name, args);
   } catch (NoSuchMethodException ignored) {}
  }
  throw new NoSuchMethodException(cls.getName() + "." + name + "/" + argc);
 }

 private static boolean matchesArgs(Class<?>[] pt, Object[] args, int argc) {
  if (pt.length != argc) return false;
  for (int i = 0; i < argc; i++) {
   Object arg = args[i];
   if (arg == null) {
    if (pt[i].isPrimitive()) return false;
    continue;
   }
   Class<?> p = pt[i];
   Class<?> a = arg.getClass();
   if (p.isPrimitive()) {
    if (p == int.class && a == Integer.class) continue;
    if (p == long.class && a == Long.class) continue;
    if (p == boolean.class && a == Boolean.class) continue;
    if (p == float.class && a == Float.class) continue;
    if (p == double.class && a == Double.class) continue;
    if (p == byte.class && a == Byte.class) continue;
    if (p == short.class && a == Short.class) continue;
    if (p == char.class && a == Character.class) continue;
    return false;
   }
   if (!p.isAssignableFrom(a)) return false;
  }
  return true;
 }
}
