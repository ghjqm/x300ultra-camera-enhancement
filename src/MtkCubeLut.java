package cn.pd2547.x500;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;

final class MtkCubeLut {
 private static final int MAX_BYTES = 8 * 1024 * 1024;
 private static final int MAX_LINES = 350000;
 private static final int MIN_SIZE = 2;
 private static final int MAX_SIZE = 65;

 private MtkCubeLut() {}

 static int[] parseCubeToStrip(InputStream in) {
  if (in == null) return null;
  try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
   int size = -1;
   float[] domMin = {0f, 0f, 0f};
   float[] domMax = {1f, 1f, 1f};
   float[] data = new float[256 * 3];
   int count = 0;
   long approxBytes = 0;
   int lineCount = 0;
   String line;
   while ((line = reader.readLine()) != null) {
    lineCount++;
    approxBytes += line.length() + 1L;
    if (lineCount > MAX_LINES || approxBytes > MAX_BYTES) return null;
    int hash = line.indexOf('#');
    if (hash >= 0) line = line.substring(0, hash);
    String trimmed = line.trim();
    if (trimmed.isEmpty()) continue;
    String[] parts = trimmed.split("\\s+");
    String head = parts[0];
    if ("TITLE".equalsIgnoreCase(head)
      || "LUT_1D_SIZE".equalsIgnoreCase(head)
      || "LUT_1D_INPUT_RANGE".equalsIgnoreCase(head)
      || "LUT_3D_INPUT_RANGE".equalsIgnoreCase(head)) {
     continue;
    }
    if ("LUT_3D_SIZE".equalsIgnoreCase(head)) {
     if (parts.length < 2) return null;
     size = Integer.parseInt(parts[1]);
     if (size < MIN_SIZE || size > MAX_SIZE) return null;
     int need = size * size * size * 3;
     if (data.length < need) data = Arrays.copyOf(data, need);
     continue;
    }
    if ("DOMAIN_MIN".equalsIgnoreCase(head)) {
     if (parts.length < 4) return null;
     domMin[0] = Float.parseFloat(parts[1]);
     domMin[1] = Float.parseFloat(parts[2]);
     domMin[2] = Float.parseFloat(parts[3]);
     continue;
    }
    if ("DOMAIN_MAX".equalsIgnoreCase(head)) {
     if (parts.length < 4) return null;
     domMax[0] = Float.parseFloat(parts[1]);
     domMax[1] = Float.parseFloat(parts[2]);
     domMax[2] = Float.parseFloat(parts[3]);
     continue;
    }
    if (parts.length < 3) return null;
    float r = Float.parseFloat(parts[0]);
    float g = Float.parseFloat(parts[1]);
    float b = Float.parseFloat(parts[2]);
    if (Float.isNaN(r) || Float.isNaN(g) || Float.isNaN(b)
      || Float.isInfinite(r) || Float.isInfinite(g) || Float.isInfinite(b)) {
     return null;
    }
    if (size > 0 && count >= size * size * size) return null;
    int pos = count * 3;
    if (pos + 3 > data.length) {
     int next = Math.min(data.length * 2, MAX_SIZE * MAX_SIZE * MAX_SIZE * 3);
     if (next < pos + 3) return null;
     data = Arrays.copyOf(data, next);
    }
    data[pos] = r;
    data[pos + 1] = g;
    data[pos + 2] = b;
    count++;
   }
   if (size < 0) {
    int inferred = (int) Math.round(Math.cbrt(count));
    if (inferred >= MIN_SIZE && inferred <= MAX_SIZE && inferred * inferred * inferred == count) {
     size = inferred;
    } else {
     return null;
    }
   }
   if (count != size * size * size) return null;
   for (int i = 0; i < 3; i++) {
    if (!(domMax[i] > domMin[i])) return null;
   }
   return resampleToStrip(data, size, domMin, domMax);
  } catch (Throwable ignored) {
   return null;
  }
 }

 private static int[] resampleToStrip(float[] data, int n, float[] domMin, float[] domMax) {
  int[] strip = new int[1024 * 32];
  float invSpanR = 1f / (domMax[0] - domMin[0]);
  float invSpanG = 1f / (domMax[1] - domMin[1]);
  float invSpanB = 1f / (domMax[2] - domMin[2]);
  int maxIdx = n - 1;
  for (int bi = 0; bi < 32; bi++) {
   float nb = bi / 31f;
   float fb = clamp01((nb - domMin[2]) * invSpanB) * maxIdx;
   int b0 = (int) fb;
   int b1 = Math.min(b0 + 1, maxIdx);
   float tb = fb - b0;
   for (int gi = 0; gi < 32; gi++) {
    float ng = gi / 31f;
    float fg = clamp01((ng - domMin[1]) * invSpanG) * maxIdx;
    int g0 = (int) fg;
    int g1 = Math.min(g0 + 1, maxIdx);
    float tg = fg - g0;
    int rowBase = gi * 1024 + bi * 32;
    for (int ri = 0; ri < 32; ri++) {
     float nr = ri / 31f;
     float fr = clamp01((nr - domMin[0]) * invSpanR) * maxIdx;
     int r0 = (int) fr;
     int r1 = Math.min(r0 + 1, maxIdx);
     float tr = fr - r0;

     int i000 = ((b0 * n + g0) * n + r0) * 3;
     int i100 = ((b0 * n + g0) * n + r1) * 3;
     int i010 = ((b0 * n + g1) * n + r0) * 3;
     int i110 = ((b0 * n + g1) * n + r1) * 3;
     int i001 = ((b1 * n + g0) * n + r0) * 3;
     int i101 = ((b1 * n + g0) * n + r1) * 3;
     int i011 = ((b1 * n + g1) * n + r0) * 3;
     int i111 = ((b1 * n + g1) * n + r1) * 3;

     int ro = quantize(trilerp(data, i000, i100, i010, i110, i001, i101, i011, i111, 0, tr, tg, tb));
     int go = quantize(trilerp(data, i000, i100, i010, i110, i001, i101, i011, i111, 1, tr, tg, tb));
     int bo = quantize(trilerp(data, i000, i100, i010, i110, i001, i101, i011, i111, 2, tr, tg, tb));
     strip[rowBase + ri] = 0xFF000000 | (ro << 16) | (go << 8) | bo;
    }
   }
  }
  return strip;
 }

 private static float trilerp(float[] d, int i000, int i100, int i010, int i110,
   int i001, int i101, int i011, int i111, int ch, float tr, float tg, float tb) {
  float c00 = d[i000 + ch] + (d[i100 + ch] - d[i000 + ch]) * tr;
  float c10 = d[i010 + ch] + (d[i110 + ch] - d[i010 + ch]) * tr;
  float c01 = d[i001 + ch] + (d[i101 + ch] - d[i001 + ch]) * tr;
  float c11 = d[i011 + ch] + (d[i111 + ch] - d[i011 + ch]) * tr;
  float c0 = c00 + (c10 - c00) * tg;
  float c1 = c01 + (c11 - c01) * tg;
  return c0 + (c1 - c0) * tb;
 }

 private static float clamp01(float v) {
  return v < 0f ? 0f : (v > 1f ? 1f : v);
 }

 private static int quantize(float v) {
  return Math.round(clamp01(v) * 255f);
 }

 static String shortHash(String key) {
  String safe = key == null ? "" : key;
  try {
   MessageDigest md = MessageDigest.getInstance("SHA-256");
   byte[] digest = md.digest(safe.getBytes(StandardCharsets.UTF_8));
   StringBuilder sb = new StringBuilder(16);
   for (int i = 0; i < 8; i++) {
    int v = digest[i] & 0xFF;
    sb.append(Character.forDigit(v >>> 4, 16));
    sb.append(Character.forDigit(v & 0xF, 16));
   }
   return sb.toString();
  } catch (Throwable ignored) {
   long h = 0xcbf29ce484222325L;
   byte[] bytes = safe.getBytes(StandardCharsets.UTF_8);
   for (byte b : bytes) {
    h ^= (b & 0xFFL);
    h *= 0x100000001b3L;
   }
   return Long.toHexString(h);
  }
 }
}
