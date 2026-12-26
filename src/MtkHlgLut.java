package cn.pd2547.x500;

final class MtkHlgLut {
 private static final double HLG_A = 0.17883277;
 private static final double HLG_B = 0.28466892;
 private static final double HLG_C = 0.55991073;
 private static final double HLG_WHITE = 0.26496256;
 private static final double ONE_TWELFTH = 1.0 / 12.0;

 private MtkHlgLut() {}

 static double hlgToLinear(double v) {
  if (v <= 0.0) return 0.0;
  if (v <= 0.5) return (v * v) / 3.0;
  return (Math.exp((v - HLG_C) / HLG_A) + HLG_B) / 12.0;
 }

 static double linearToHlg(double e) {
  if (e <= 0.0) return 0.0;
  if (e <= ONE_TWELFTH) return Math.sqrt(3.0 * e);
  double v = HLG_A * Math.log(12.0 * e - HLG_B) + HLG_C;
  return v > 1.0 ? 1.0 : (v < 0.0 ? 0.0 : v);
 }

 static double linearToSrgb(double l) {
  if (l <= 0.0) return 0.0;
  if (l <= 0.0031308) return l * 12.92;
  double s = 1.055 * Math.pow(l, 1.0 / 2.4) - 0.055;
  return s > 1.0 ? 1.0 : s;
 }

 static double srgbToLinear(double s) {
  if (s <= 0.0) return 0.0;
  if (s >= 1.0) return 1.0;
  return s <= 0.04045 ? (s / 12.92) : Math.pow((s + 0.055) / 1.055, 2.4);
 }

 static void sampleStrip(int[] px, double r, double g, double b, double[] out) {
  double cr = clamp01(r) * 31.0;
  double cg = clamp01(g) * 31.0;
  double cb = clamp01(b) * 31.0;
  int r0 = Math.min(31, (int) Math.floor(cr));
  int g0 = Math.min(31, (int) Math.floor(cg));
  int b0 = Math.min(31, (int) Math.floor(cb));
  int r1 = Math.min(31, r0 + 1);
  int g1 = Math.min(31, g0 + 1);
  int b1 = Math.min(31, b0 + 1);
  double fr = cr - r0;
  double fg = cg - g0;
  double fb = cb - b0;

  int p000 = px[(g0 << 10) + (b0 << 5) + r0];
  int p100 = px[(g0 << 10) + (b0 << 5) + r1];
  int p010 = px[(g1 << 10) + (b0 << 5) + r0];
  int p110 = px[(g1 << 10) + (b0 << 5) + r1];
  int p001 = px[(g0 << 10) + (b1 << 5) + r0];
  int p101 = px[(g0 << 10) + (b1 << 5) + r1];
  int p011 = px[(g1 << 10) + (b1 << 5) + r0];
  int p111 = px[(g1 << 10) + (b1 << 5) + r1];

  out[0] = trilinear(p000, p100, p010, p110, p001, p101, p011, p111, 16, fr, fg, fb);
  out[1] = trilinear(p000, p100, p010, p110, p001, p101, p011, p111, 8, fr, fg, fb);
  out[2] = trilinear(p000, p100, p010, p110, p001, p101, p011, p111, 0, fr, fg, fb);
 }

 private static double trilinear(
   int p000, int p100, int p010, int p110,
   int p001, int p101, int p011, int p111,
   int shift, double fr, double fg, double fb) {
  double v000 = ((p000 >>> shift) & 255) / 255.0;
  double v100 = ((p100 >>> shift) & 255) / 255.0;
  double v010 = ((p010 >>> shift) & 255) / 255.0;
  double v110 = ((p110 >>> shift) & 255) / 255.0;
  double v001 = ((p001 >>> shift) & 255) / 255.0;
  double v101 = ((p101 >>> shift) & 255) / 255.0;
  double v011 = ((p011 >>> shift) & 255) / 255.0;
  double v111 = ((p111 >>> shift) & 255) / 255.0;
  double x00 = v000 + (v100 - v000) * fr;
  double x10 = v010 + (v110 - v010) * fr;
  double x01 = v001 + (v101 - v001) * fr;
  double x11 = v011 + (v111 - v011) * fr;
  double y0 = x00 + (x10 - x00) * fg;
  double y1 = x01 + (x11 - x01) * fg;
  return y0 + (y1 - y0) * fb;
 }

 static void transformHlgRgb(int[] sdrPx, double hr, double hg, double hb, double[] out) {
  double lr = hlgToLinear(hr) / HLG_WHITE;
  double lg = hlgToLinear(hg) / HLG_WHITE;
  double lb = hlgToLinear(hb) / HLG_WHITE;

  double maxC = Math.max(lr, Math.max(lg, lb));
  double peak = maxC > 1.0 ? maxC : 1.0;
  double br = lr / peak;
  double bg = lg / peak;
  double bb = lb / peak;

  double r709 = 1.660491 * br - 0.587641 * bg - 0.072850 * bb;
  double g709 = -0.124550 * br + 1.132900 * bg - 0.008349 * bb;
  double b709 = -0.018151 * br - 0.100579 * bg + 1.118730 * bb;

  double cr = clamp01(r709);
  double cg = clamp01(g709);
  double cb = clamp01(b709);
  double resR = r709 - cr;
  double resG = g709 - cg;
  double resB = b709 - cb;

  double sr = linearToSrgb(cr);
  double sg = linearToSrgb(cg);
  double sb = linearToSrgb(cb);

  sampleStrip(sdrPx, sr, sg, sb, out);

  double gr = srgbToLinear(out[0]) + resR;
  double gg = srgbToLinear(out[1]) + resG;
  double gb = srgbToLinear(out[2]) + resB;

  double o2020R = (0.627404 * gr + 0.329283 * gg + 0.043313 * gb) * peak * HLG_WHITE;
  double o2020G = (0.069097 * gr + 0.919540 * gg + 0.011362 * gb) * peak * HLG_WHITE;
  double o2020B = (0.016391 * gr + 0.088013 * gg + 0.895595 * gb) * peak * HLG_WHITE;

  out[0] = linearToHlg(o2020R);
  out[1] = linearToHlg(o2020G);
  out[2] = linearToHlg(o2020B);
 }

 static int[] bakeHlgStrip(int[] sdrPx) {
  if (sdrPx == null || sdrPx.length != 1024 * 32) return null;
  int[] outPx = new int[1024 * 32];
  double[] rgb = new double[3];
  for (int g = 0; g < 32; g++) {
   double hg = g / 31.0;
   int row = g << 10;
   for (int b = 0; b < 32; b++) {
    double hb = b / 31.0;
    int col = b << 5;
    for (int r = 0; r < 32; r++) {
     double hr = r / 31.0;
     transformHlgRgb(sdrPx, hr, hg, hb, rgb);
     int or = toByte(rgb[0]);
     int og = toByte(rgb[1]);
     int ob = toByte(rgb[2]);
     outPx[row + col + r] = 0xFF000000 | (or << 16) | (og << 8) | ob;
    }
   }
  }
  return outPx;
 }

 private static double clamp01(double v) {
  return v <= 0.0 ? 0.0 : (v >= 1.0 ? 1.0 : v);
 }

 private static int toByte(double v) {
  int i = (int) Math.round(clamp01(v) * 255.0);
  return i < 0 ? 0 : (i > 255 ? 255 : i);
 }
}
