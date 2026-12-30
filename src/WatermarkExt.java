package cn.pd2547.x500;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class WatermarkExt {
 private static final String WM = Profile.CAM + ".featureconfig.configuration.watermark.";

 private WatermarkExt() {}

 static void installTemplates(Entry mod, List<String> wanted) {
  if (wanted == null || wanted.isEmpty()) return;
  for (String suffix : new String[]{"", "$$MEAT"}) {
   try {
    Method m = mod.type(Profile.CAM + ".featureconfig.FeatureConfig_meat_" + mod.activeDevice + suffix)
      .getDeclaredMethod("supportWatermarkTmpl");
    if (m.getReturnType() != String[].class) throw new NoSuchMethodException("supportWatermarkTmpl return type");
    mod.hookMethod(m, chain -> {
     Object res = chain.proceed();
     if (!(res instanceof String[])) return res;
     String[] stock = (String[]) res;
     String[] merged = WatermarkConfig.mergeTemplateArray(stock, wanted);
     if (merged != stock) {
      mod.event("HIT wm list added=" + (merged.length - stock.length) + suffix);
     }
     return merged;
    });
    mod.deoptMethod(m);
    mod.event("REGISTER wm list" + suffix);
   } catch (Throwable t) {
    mod.event("UNAVAILABLE wm list" + suffix + " " + t.getClass().getSimpleName());
   }
  }
  try {
   Class<?> tmplCls = mod.type(WM + "WMOnlineTempl");
   Field poolField = mod.type(WM + "WatermarkOnlinePool").getField("onLinePool");
   Constructor<?> copyCtor = tmplCls.getConstructor(tmplCls);
   Method isPhoto = tmplCls.getMethod("isPhoto");
   Method setSelected = tmplCls.getMethod("setSelected", boolean.class);
   Method setResourceFile = tmplCls.getMethod("setResourceFile", String.class);
   Method strToTmpl = mod.type(WM + "WatermarkOnlineJSON").getDeclaredMethod("strToTmpl", String.class);
   mod.hookMethod(strToTmpl, chain -> {
    Object res = chain.proceed();
    if (!(res instanceof LinkedHashMap)) return res;
    @SuppressWarnings("unchecked")
    Map<String, Object> map = (Map<String, Object>) res;
    if (!map.containsKey("DEFAULT_PHOTO")) return res;
    Object rawPool = poolField.get(null);
    if (!(rawPool instanceof Map)) return res;
    Map<?, ?> online = (Map<?, ?>) rawPool;
    Map<String, Object> fresh = null;
    int added = 0;
    int missing = 0;
    for (String id : wanted) {
     if (map.containsKey(id)) continue;
     Object base = online.get(id);
     if (tmplCls.isInstance(base) && Boolean.TRUE.equals(isPhoto.invoke(base))) {
      Object item = copyCtor.newInstance(base);
      setSelected.invoke(item, false);
      setResourceFile.invoke(item, "");
      if (fresh == null) fresh = new LinkedHashMap<>(map);
      fresh.put(id, item);
      added++;
     } else {
      missing++;
     }
    }
    if (added > 0 || missing > 0) {
     mod.event("HIT wm pool added=" + added + " missing=" + missing);
    }
    return fresh != null ? fresh : res;
   });
   mod.event("REGISTER wm pool");
  } catch (Throwable t) {
   mod.event("UNAVAILABLE wm pool " + t.getClass().getSimpleName());
  }
 }

 static void installModelText(Entry mod, String rawText) {
  String custom = WatermarkConfig.sanitizeModelText(rawText);
  if (custom.isEmpty()) return;
  try {
   Class<?> utilsCls = mod.type(Profile.CAM + ".utils.watermark.WatermarkUtils");
   Class<?> logoCls = mod.type(Profile.CAM + ".utils.watermark.WMLogo");
   Constructor<?> logoCtor = logoCls.getConstructor(String.class);
   Method gen = utilsCls.getDeclaredMethod("generateLogoText", boolean.class);
   int cpLen = custom.codePointCount(0, custom.length());
   mod.hookMethod(gen, chain -> {
    try {
     Object logo = logoCtor.newInstance(custom);
     mod.event("HIT wm logo text len=" + cpLen);
     return logo;
    } catch (Throwable ignored) {
     return chain.proceed();
    }
   });
   mod.deoptMethod(gen);
   mod.event("REGISTER wm logo text");
  } catch (Throwable t) {
   mod.event("UNAVAILABLE wm logo text " + t.getClass().getSimpleName());
  }
 }
}
