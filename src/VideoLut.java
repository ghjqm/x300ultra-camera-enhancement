package cn.pd2547.x500;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

final class VideoLut {
 static final int LUT33_BYTES = 33 * 33 * 33 * 3 * 4;
 static final List<String> FILM_STYLES = Collections.unmodifiableList(Arrays.asList(
   "film_style_modern",
   "film_style_classic",
   "film_style_sunny_day",
   "film_style_afterglow",
   "film_style_muted",
   "film_style_vibrant"));
 private static final ConcurrentHashMap<String, byte[]> BUNDLED_CACHE = new ConcurrentHashMap<>();

 private VideoLut() {}

 static String filmAsset(String id, boolean dolby) {
  if (id == null) return null;
  switch (id) {
   case "film_style_modern": return dolby ? "assets/videolut/modern_hlg.bin" : "assets/videolut/modern_sdr.bin";
   case "film_style_classic": return dolby ? "assets/videolut/classic_hlg.bin" : "assets/videolut/classic_sdr.bin";
   case "film_style_muted": return dolby ? "assets/videolut/muted_hlg.bin" : "assets/videolut/muted_sdr.bin";
   case "film_style_afterglow": return dolby ? "assets/videolut/afterglow_hlg.bin" : "assets/videolut/afterglow_sdr.bin";
   case "film_style_sunny_day": return dolby ? "assets/videolut/sunny_hlg.bin" : "assets/videolut/sunny_sdr.bin";
   case "film_style_vibrant": return dolby ? "assets/videolut/vibrant_hlg.bin" : "assets/videolut/vibrant_sdr.bin";
   default: return null;
  }
 }

 static String basePngAsset(String id) {
  if ("5207".equals(id)) return "movielut/new_movie_lut_5207.png";
  if ("5219".equals(id)) return "movielut/new_movie_lut_5219.png";
  return null;
 }

 static byte[] readBundledLut(String apkPath, String entryName) {
  if (apkPath == null || entryName == null) return null;
  String cacheKey = apkPath + "!" + entryName;
  byte[] cached = BUNDLED_CACHE.get(cacheKey);
  if (cached != null) return cached;
  try (ZipFile z = new ZipFile(apkPath)) {
   ZipEntry e = z.getEntry(entryName);
   if (e == null) return null;
   try (InputStream in = z.getInputStream(e)) {
    ByteArrayOutputStream out = new ByteArrayOutputStream(LUT33_BYTES);
    byte[] buf = new byte[16384];
    int n;
    while ((n = in.read(buf)) >= 0) {
     if (n > 0) out.write(buf, 0, n);
    }
    byte[] bytes = out.toByteArray();
    if (bytes.length != LUT33_BYTES) return null;
    BUNDLED_CACHE.putIfAbsent(cacheKey, bytes);
    return BUNDLED_CACHE.get(cacheKey);
   }
  } catch (Exception e) {
   return null;
  }
 }

 static byte[] resampleStripTo33Float32(int[] px) {
  if (px == null || px.length != 1024 * 32) return null;
  int srcSize = 32;
  int dstSize = 33;
  float[] dst = new float[dstSize * dstSize * dstSize * 3];
  int di = 0;
  float scale = (srcSize - 1) / (float) (dstSize - 1);
  for (int b = 0; b < dstSize; b++) {
   float fb = Math.max(0f, Math.min(31f, b * scale));
   int b0 = Math.min(srcSize - 1, (int) fb);
   int b1 = Math.min(srcSize - 1, b0 + 1);
   float tb = fb - b0;
   for (int g = 0; g < dstSize; g++) {
    float fg = Math.max(0f, Math.min(31f, g * scale));
    int g0 = Math.min(srcSize - 1, (int) fg);
    int g1 = Math.min(srcSize - 1, g0 + 1);
    float tg = fg - g0;
    for (int r = 0; r < dstSize; r++) {
     float fr = Math.max(0f, Math.min(31f, r * scale));
     int r0 = Math.min(srcSize - 1, (int) fr);
     int r1 = Math.min(srcSize - 1, r0 + 1);
     float tr = fr - r0;

     int p000 = px[g0 * 1024 + b0 * 32 + r0];
     int p001 = px[g0 * 1024 + b0 * 32 + r1];
     int p010 = px[g1 * 1024 + b0 * 32 + r0];
     int p011 = px[g1 * 1024 + b0 * 32 + r1];
     int p100 = px[g0 * 1024 + b1 * 32 + r0];
     int p101 = px[g0 * 1024 + b1 * 32 + r1];
     int p110 = px[g1 * 1024 + b1 * 32 + r0];
     int p111 = px[g1 * 1024 + b1 * 32 + r1];

     for (int ch = 0; ch < 3; ch++) {
      int shift = ch == 0 ? 16 : (ch == 1 ? 8 : 0);
      float c000 = ((p000 >>> shift) & 255) / 255f;
      float c001 = ((p001 >>> shift) & 255) / 255f;
      float c010 = ((p010 >>> shift) & 255) / 255f;
      float c011 = ((p011 >>> shift) & 255) / 255f;
      float c100 = ((p100 >>> shift) & 255) / 255f;
      float c101 = ((p101 >>> shift) & 255) / 255f;
      float c110 = ((p110 >>> shift) & 255) / 255f;
      float c111 = ((p111 >>> shift) & 255) / 255f;
      float c00 = c000 + (c001 - c000) * tr;
      float c01 = c010 + (c011 - c010) * tr;
      float c10 = c100 + (c101 - c100) * tr;
      float c11 = c110 + (c111 - c110) * tr;
      float c0 = c00 + (c01 - c00) * tg;
      float c1 = c10 + (c11 - c10) * tg;
      dst[di++] = c0 + (c1 - c0) * tb;
     }
    }
   }
  }
  ByteBuffer bb = ByteBuffer.allocate(LUT33_BYTES);
  bb.order(ByteOrder.LITTLE_ENDIAN);
  bb.asFloatBuffer().put(dst);
  return bb.array();
 }

 static int withSharedMem33Flag(int rawParam) {
  return 0x21000000 | (rawParam & 0x00FFFFFF);
 }

 static boolean isDiyLutId(String id) {
  return id != null && id.startsWith("diy_");
 }

 static boolean isImportLutId(String id) {
  return id != null && id.startsWith("import_");
 }

 static boolean isFilmLutId(String id) {
  return id != null && (FILM_STYLES.contains(id) || id.startsWith("film_style_"));
 }

 static int appendIndexBeforeAdd(List<String> existingIds) {
  if (existingIds == null) return 0;
  for (int i = 0; i < existingIds.size(); i++) {
   if ("add".equals(existingIds.get(i))) return i;
  }
  return existingIds.size();
 }

 static <T> boolean normalizeMovieLutOrder(List<T> items, Function<T, String> idOf) {
  if (items == null || items.size() < 2) return false;
  boolean seenDiy = false;
  boolean outOfOrder = false;
  for (int i = 0; i < items.size(); i++) {
   String id = idOf.apply(items.get(i));
   if (isDiyLutId(id)) {
    seenDiy = true;
   } else if (seenDiy && id != null && !"add".equals(id) && !"divider".equals(id)) {
    outOfOrder = true;
    break;
   }
  }
  if (!outOfOrder) return false;
  List<T> imports = new ArrayList<>();
  List<T> nonDiy = new ArrayList<>();
  List<T> diys = new ArrayList<>();
  List<T> adds = new ArrayList<>();
  String lastNonDiyId = null;
  for (int i = 0; i < items.size(); i++) {
   T item = items.get(i);
   String id = idOf.apply(item);
   if (isImportLutId(id)) {
    imports.add(item);
   } else if (isDiyLutId(id)) {
    diys.add(item);
   } else if ("add".equals(id)) {
    adds.add(item);
   } else if ("divider".equals(id)) {
    if (isFilmLutId(lastNonDiyId)) {
     nonDiy.add(item);
     lastNonDiyId = "divider";
    }
   } else {
    nonDiy.add(item);
    lastNonDiyId = id;
   }
  }
  while (!nonDiy.isEmpty() && "divider".equals(idOf.apply(nonDiy.get(nonDiy.size() - 1)))) {
   nonDiy.remove(nonDiy.size() - 1);
  }
  items.clear();
  items.addAll(imports);
  items.addAll(nonDiy);
  items.addAll(diys);
  items.addAll(adds);
  return true;
 }
}
