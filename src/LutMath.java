package cn.pd2547.x500;

final class LutMath {
 private static final int[] IDX = new int[256];
 private static final int[] FRAC = new int[256];

 static {
  for (int v = 0; v < 256; v++) {
   int s = (v * 31 * 256 + 127) / 255;
   int idx = s >> 8;
   int fr = s & 255;
   if (idx >= 31) {
    idx = 30;
    fr = 256;
   }
   IDX[v] = idx;
   FRAC[v] = fr;
  }
 }

 private LutMath() {}

 static String assetForFilter(int filterType) {
  return assetForFilter(filterType, 51);
 }

 static String assetForFilter(int filterType, int camVer) {
  boolean nativeOta = camVer == 55 || camVer >= 65;
  switch (filterType) {
   case 200: return "newfilter/filter_vibrant.png";
   case 201: return "newfilter/filter_muted.png";
   case 202: return "newfilter/filter_modern.png";
   case 235: return "newfilter/new_filter_sunny_day.png";
   case 5207: return nativeOta ? null : "newfilter/new_filter_warm_light.png";
   case 5219: return nativeOta ? null : "newfilter/new_filter_cold_shadow.png";
   case 2235: return nativeOta ? null : "newfilter/filter_human_gelatin_silver.png";
   default: return null;
  }
 }

 static boolean needsPhotoOverlay(int filterType, int camVer) {
  // 201 is delivered to the native pipeline. Never layer a second LUT over it.
  return filterType != 201 && assetForFilter(filterType,camVer) != null;
 }

 static void applyPixels(int[] pixels, int offset, int count, int[] lut, float intensity) {
  if (pixels == null || lut == null || lut.length != 32768 || count <= 0) return;
  if (Float.isNaN(intensity)) return;
  float clamped = intensity < 0f ? 0f : (intensity > 1f ? 1f : intensity);
  int w = Math.round(clamped * 256f);
  if (w <= 0) return;
  int end = offset + count;
  for (int i = offset; i < end; i++) {
   int p = pixels[i];
   int a = p & 0xFF000000;
   int r = (p >>> 16) & 255;
   int g = (p >>> 8) & 255;
   int b = p & 255;

   int r0 = IDX[r], fr = FRAC[r];
   int g0 = IDX[g], fg = FRAC[g];
   int b0 = IDX[b], fb = FRAC[b];

   int row0 = g0 << 10;
   int row1 = (g0 + 1) << 10;
   int col0 = (b0 << 5) + r0;
   int col1 = ((b0 + 1) << 5) + r0;

   int c000 = lut[row0 + col0];
   int c100 = lut[row0 + col0 + 1];
   int c010 = lut[row1 + col0];
   int c110 = lut[row1 + col0 + 1];
   int c001 = lut[row0 + col1];
   int c101 = lut[row0 + col1 + 1];
   int c011 = lut[row1 + col1];
   int c111 = lut[row1 + col1 + 1];

   int outR = interp(c000, c100, c010, c110, c001, c101, c011, c111, 16, fr, fg, fb, r, w);
   int outG = interp(c000, c100, c010, c110, c001, c101, c011, c111, 8, fr, fg, fb, g, w);
   int outB = interp(c000, c100, c010, c110, c001, c101, c011, c111, 0, fr, fg, fb, b, w);
   pixels[i] = a | (outR << 16) | (outG << 8) | outB;
  }
 }

 private static int interp(
   int c000, int c100, int c010, int c110,
   int c001, int c101, int c011, int c111,
   int shift, int fr, int fg, int fb, int origCh, int w) {
  int v000 = (c000 >>> shift) & 255;
  int v100 = (c100 >>> shift) & 255;
  int v010 = (c010 >>> shift) & 255;
  int v110 = (c110 >>> shift) & 255;
  int v001 = (c001 >>> shift) & 255;
  int v101 = (c101 >>> shift) & 255;
  int v011 = (c011 >>> shift) & 255;
  int v111 = (c111 >>> shift) & 255;

  int x00 = (v000 << 8) + (v100 - v000) * fr;
  int x10 = (v010 << 8) + (v110 - v010) * fr;
  int x01 = (v001 << 8) + (v101 - v001) * fr;
  int x11 = (v011 << 8) + (v111 - v011) * fr;
  int y0 = x00 + (((x10 - x00) * fg) >> 8);
  int y1 = x01 + (((x11 - x01) * fg) >> 8);
  int z = (y0 + (((y1 - y0) * fb) >> 8) + 128) >> 8;
  if (w < 256) {
   z = ((origCh << 8) + (z - origCh) * w + 128) >> 8;
  }
  return z < 0 ? 0 : (z > 255 ? 255 : z);
 }
}
