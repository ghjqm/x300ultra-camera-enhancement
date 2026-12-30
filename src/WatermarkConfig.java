package cn.pd2547.x500;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class WatermarkConfig {
 static final String KEY_EXT_MASK = "ext_v1";
 static final String KEY_MODEL_TEXT = "wm_model_text";
 static final int EXT_WM_COMMON = 1;
 static final int EXT_WM_COLLAB = 2;
 static final int EXT_WM_CAMPUS = 4;
 static final int EXT_ALL = EXT_WM_COMMON | EXT_WM_COLLAB | EXT_WM_CAMPUS;
 static final int MAX_MODEL_LEN = 15;
 static final String GEO = "GEOGRAPHIC_PHOTO";

 static final List<String> WM_COMMON = Collections.unmodifiableList(Arrays.asList(
   "BORDER_ZEISS_UP_DOWN_PHOTO",
   "BORDER_BLUE_IMG",
   "BLUE_ZEISS_INSIDE_PHOTO",
   "BORDER_TONE",
   "CUSTOM_DUALFRAME_PHOTO",
   "RETRO_TIMESTAMP_PHOTO",
   "LOCATION_BLUR_PHOTO",
   "SIGNIN_PHOTO"
 ));

 static final List<String> WM_COLLAB = Collections.unmodifiableList(Arrays.asList(
   "DISNEY_MICKEY_PHOTO_2026",
   "DISNEY_JUDY_PHOTO_2026",
   "DISNEY_PLUTO_PHOTO_2026",
   "DISNEY_CHIP_DALE_PHOTO_2026",
   "DISNEY_DONALD_DUCK_PHOTO_2026"
 ));

 static final List<String> WM_CAMPUS = Collections.unmodifiableList(Arrays.asList(
   "BORDER_CAMPUS_SUBJECT_PHOTO",
   "CAMPUS_MESSAGE_PHOTO",
   "BORDER_CAMPUS_MESSAGE_UP_DOWN_PHOTO",
   "CAMPUS_BADGE_PHOTO",
   "CAMPUS_BADGE_HUAKE_PHOTO",
   "CAMPUS_BADGE_ZHEJIANG_PHOTO",
   "BORDER_CAMPUS_BADGE_UP_DOWN_PHOTO",
   "BORDER_CAMPUS_BADGE_HUAKE_UP_DOWN_PHOTO",
   "BORDER_CAMPUS_BADGE_ZHEJIANG_UP_DOWN_PHOTO",
   "BORDER_HUAKE_CAMPUS_PHOTO",
   "BORDER_HUAKE_CAMPUS_UP_DOWN_PHOTO",
   "BORDER_ZHEJIANG_CAMPUS_PHOTO",
   "BORDER_ZHEJIANG_CAMPUS_UP_DOWN_PHOTO"
 ));

 static final String[] MODEL_PRESETS = {
   "",
   "vivo X300 Ultra",
   "vivo X300 Pro",
   "vivo X300",
   "vivo X500 Pro",
   "ZEISS Optics"
 };

 private WatermarkConfig() {}

 static int parseExtMask(String raw) {
  if (raw == null) return 0;
  String trimmed = raw.trim();
  if (trimmed.isEmpty()) return 0;
  try {
   int v = Integer.parseInt(trimmed);
   return v < 0 ? 0 : (v & EXT_ALL);
  } catch (NumberFormatException ignored) {
   return 0;
  }
 }

 static String formatExtMask(int mask) {
  return String.valueOf(mask & EXT_ALL);
 }

 static String sanitizeModelText(String raw) {
  if (raw == null || raw.isEmpty()) return "";
  StringBuilder sb = new StringBuilder();
  boolean lastSpace = true;
  int count = 0;
  int len = raw.length();
  for (int i = 0; i < len && count < MAX_MODEL_LEN; ) {
   int cp = raw.codePointAt(i);
   i += Character.charCount(cp);
   if (Character.isISOControl(cp) || Character.isWhitespace(cp)) {
    if (!lastSpace) {
     sb.append(' ');
     lastSpace = true;
     count++;
    }
   } else {
    sb.appendCodePoint(cp);
    lastSpace = false;
    count++;
   }
  }
  int end = sb.length();
  while (end > 0 && sb.charAt(end - 1) == ' ') end--;
  return sb.substring(0, end);
 }

 static List<String> activeTemplates(boolean geoOn, int extMask) {
  LinkedHashSet<String> set = new LinkedHashSet<>();
  if (geoOn) set.add(GEO);
  if ((extMask & EXT_WM_COMMON) != 0) set.addAll(WM_COMMON);
  if ((extMask & EXT_WM_COLLAB) != 0) set.addAll(WM_COLLAB);
  if ((extMask & EXT_WM_CAMPUS) != 0) set.addAll(WM_CAMPUS);
  return new ArrayList<>(set);
 }

 static String[] mergeTemplateArray(String[] stock, List<String> wanted) {
  if (stock == null || wanted == null || wanted.isEmpty()) return stock;
  Set<String> present = new HashSet<>(Arrays.asList(stock));
  List<String> missing = new ArrayList<>();
  for (String id : wanted) {
   if (id != null && !id.isEmpty() && !present.contains(id)) {
    missing.add(id);
    present.add(id);
   }
  }
  if (missing.isEmpty()) return stock;
  String[] merged = Arrays.copyOf(stock, stock.length + missing.size());
  for (int i = 0; i < missing.size(); i++) {
   merged[stock.length + i] = missing.get(i);
  }
  return merged;
 }

 static String capabilityTag(String dev, int extBit) {
  if (Profile.DEV_U.equals(dev)) {
   if (extBit == EXT_WM_COMMON) return "原厂已有 5 项 · 可新增 3 项";
   if (extBit == EXT_WM_COLLAB) return "原厂已有 5 项";
   if (extBit == EXT_WM_CAMPUS) return "原厂已有 13 项";
  } else if (Profile.DEV_P.equals(dev) || Profile.DEV_S.equals(dev)) {
   if (extBit == EXT_WM_COMMON) return "可试用 · 新增 8 项";
   if (extBit == EXT_WM_COLLAB) return "可试用 · 5 项";
   if (extBit == EXT_WM_CAMPUS) return "可试用 · 13 项";
  }
  return "未适配";
 }
}
