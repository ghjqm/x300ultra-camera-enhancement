package cn.pd2547.x500;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLES30;
import android.opengl.GLUtils;
import android.util.Log;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

final class MtkLookPainter {
 private static final String TAG = "X300U";
 private static final String HLG_CACHE_DIR = "x500_hlg_lut_v1";
 private static final String CUBE_CACHE_DIR = "x500_cube_lut_v1";
 private static final ConcurrentHashMap<String, String> HLG_PREVIEW_CACHE = new ConcurrentHashMap<>();
 private static final ConcurrentHashMap<String, String> CUBE_STRIP_CACHE = new ConcurrentHashMap<>();
 private static final Object HLG_BAKE_LOCK = new Object();
 private static final Object CUBE_BAKE_LOCK = new Object();

 private static final String VERTEX = "attribute vec4 aPos;varying vec2 vUv;"
   + "void main(){gl_Position=vec4(aPos.xy,0.0,1.0);vUv=aPos.zw;}";
 private static final String FRAGMENT_SDR = "precision highp float;uniform sampler2D uTex;uniform sampler2D uLut;"
   + "uniform float uLevel;varying vec2 vUv;void main(){"
   + "vec4 c=texture2D(uTex,vUv);vec3 v=clamp(c.rgb,0.0,1.0);"
   + "float b=v.b*31.0,lo=floor(b),hi=min(lo+1.0,31.0);"
   + "vec2 p=vec2((v.r*31.0+0.5)/1024.0,(v.g*31.0+0.5)/32.0);"
   + "vec3 a=texture2D(uLut,vec2(p.x+lo/32.0,p.y)).rgb,d=texture2D(uLut,vec2(p.x+hi/32.0,p.y)).rgb;"
   + "gl_FragColor=vec4(mix(v,mix(a,d,b-lo),uLevel),c.a);}";
 private static final String FRAGMENT_HDR = "precision highp float;uniform sampler2D uTex;uniform sampler2D uLut;"
   + "uniform float uLevel;varying vec2 vUv;"
   + "float h2l(float v){if(v<=0.0)return 0.0;if(v<=0.5)return v*v/3.0;"
   + "return(exp((v-0.55991073)/0.17883277)+0.28466892)/12.0;}"
   + "float l2h(float e){if(e<=0.0)return 0.0;if(e<=0.083333333)return sqrt(3.0*e);"
   + "return clamp(0.17883277*log(max(12.0*e-0.28466892,1e-6))+0.55991073,0.0,1.0);}"
   + "float l2s(float l){if(l<=0.0)return 0.0;if(l<=0.0031308)return l*12.92;"
   + "return clamp(1.055*pow(l,0.41666667)-0.055,0.0,1.0);}"
   + "float s2l(float s){if(s<=0.0)return 0.0;if(s>=1.0)return 1.0;"
   + "return s<=0.04045?s/12.92:pow((s+0.055)/1.055,2.4);}"
   + "vec3 lut3(vec3 v){float b=v.b*31.0,lo=floor(b),hi=min(lo+1.0,31.0);"
   + "vec2 p=vec2((v.r*31.0+0.5)/1024.0,(v.g*31.0+0.5)/32.0);"
   + "vec3 a=texture2D(uLut,vec2(p.x+lo/32.0,p.y)).rgb,d=texture2D(uLut,vec2(p.x+hi/32.0,p.y)).rgb;"
   + "return mix(a,d,b-lo);}"
   + "void main(){"
   + "vec4 c=texture2D(uTex,vUv);vec3 orig=clamp(c.rgb,0.0,1.0);"
   + "vec3 l=vec3(h2l(orig.r),h2l(orig.g),h2l(orig.b))/0.26496256;"
   + "float peak=max(1.0,max(l.r,max(l.g,l.b)));vec3 base=l/peak;"
   + "vec3 l7=vec3(1.660491*base.r-0.587641*base.g-0.072850*base.b,"
   + "-0.124550*base.r+1.132900*base.g-0.008349*base.b,"
   + "-0.018151*base.r-0.100579*base.g+1.118730*base.b);"
   + "vec3 cl=clamp(l7,0.0,1.0);vec3 res=l7-cl;"
   + "vec3 gS=lut3(vec3(l2s(cl.r),l2s(cl.g),l2s(cl.b)));"
   + "vec3 g7=vec3(s2l(gS.r),s2l(gS.g),s2l(gS.b))+res;"
   + "vec3 o2=vec3(0.627404*g7.r+0.329283*g7.g+0.043313*g7.b,"
   + "0.069097*g7.r+0.919540*g7.g+0.011362*g7.b,"
   + "0.016391*g7.r+0.088013*g7.g+0.895595*g7.b)*(peak*0.26496256);"
   + "vec3 outH=vec3(l2h(o2.r),l2h(o2.g),l2h(o2.b));"
   + "gl_FragColor=vec4(mix(orig,outH,uLevel),c.a);}";
 private static final float[] QUAD = {-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1};

 private int sdrProgram;
 private int hdrProgram;
 private int buffer;
 private int table;
 private int output;
 private int target;
 private int width;
 private int height;
 private boolean fboHdr;
 private String loaded;
 private boolean broken;

 int paint(int texture, int width, int height, Context ctx, String asset, float level, boolean hdr) {
  if (broken || ctx == null || asset == null || level <= 0f || width <= 0 || height <= 0) return texture;
  MtkGlState state = new MtkGlState();
  try {
   if (buffer == 0) buffer = MtkGlState.vertices(QUAD);
   int prog;
   if (hdr) {
    if (hdrProgram == 0) hdrProgram = MtkGlState.program(VERTEX, FRAGMENT_HDR);
    prog = hdrProgram;
   } else {
    if (sdrProgram == 0) sdrProgram = MtkGlState.program(VERTEX, FRAGMENT_SDR);
    prog = sdrProgram;
   }
   if (!asset.equals(loaded)) load(ctx, asset);
   if (target == 0 || this.width != width || this.height != height || this.fboHdr != hdr) {
    resize(width, height, hdr);
   }

   GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
   GLES20.glDisable(GLES20.GL_BLEND);
   GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target);
   GLES20.glViewport(0, 0, width, height);
   GLES20.glUseProgram(prog);
   GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
   GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table);
   GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
   GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
   GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uTex"), 0);
   GLES20.glUniform1i(GLES20.glGetUniformLocation(prog, "uLut"), 1);
   GLES20.glUniform1f(GLES20.glGetUniformLocation(prog, "uLevel"), level);
   MtkGlState.quad(prog, buffer, 0);
   return output;
  } catch (RuntimeException e) {
   broken = true;
   Log.w(TAG, "MTK_LOOK: recording stays uncoloured (hdr=" + hdr + "): " + e);
   return texture;
  } finally {
   state.restore("MTK_LOOK");
  }
 }

 static String bakedHlgPreviewPath(Context ctx, String asset) {
  if (ctx == null || asset == null) return null;
  String cached = HLG_PREVIEW_CACHE.get(asset);
  if (cached != null && new File(cached).isFile()) return cached;
  String fileName = asset.startsWith("/") ? ("abs_" + MtkCubeLut.shortHash(asset) + ".png") : asset.replace('/', '_');
  File dir = new File(ctx.getCacheDir(), HLG_CACHE_DIR);
  File dst = new File(dir, fileName);
  synchronized (HLG_BAKE_LOCK) {
   cached = HLG_PREVIEW_CACHE.get(asset);
   if (cached != null && new File(cached).isFile()) return cached;
   if (dst.isFile() && dst.length() > 0) {
    String path = dst.getAbsolutePath();
    HLG_PREVIEW_CACHE.put(asset, path);
    return path;
   }
   if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory()) return null;
   Bitmap strip = decodeStrip(ctx, asset);
   if (strip == null) return null;
   Bitmap baked = null;
   File tmp = new File(dir, fileName + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
   try {
    int[] px = new int[1024 * 32];
    strip.getPixels(px, 0, 1024, 0, 0, 1024, 32);
    int[] outPx = MtkHlgLut.bakeHlgStrip(px);
    if (outPx == null) return null;
    baked = Bitmap.createBitmap(1024, 32, Bitmap.Config.ARGB_8888);
    baked.setPixels(outPx, 0, 1024, 0, 0, 1024, 32);
    try (FileOutputStream os = new FileOutputStream(tmp)) {
     if (!baked.compress(Bitmap.CompressFormat.PNG, 100, os)) return null;
     os.flush();
    }
    if (dst.isFile() && dst.length() > 0) {
     tmp.delete();
     String path = dst.getAbsolutePath();
     HLG_PREVIEW_CACHE.put(asset, path);
     return path;
    }
    if (dst.exists()) dst.delete();
    if (!tmp.renameTo(dst)) {
     tmp.delete();
     if (dst.isFile() && dst.length() > 0) {
      String path = dst.getAbsolutePath();
      HLG_PREVIEW_CACHE.put(asset, path);
      return path;
     }
     return null;
    }
    String path = dst.getAbsolutePath();
    HLG_PREVIEW_CACHE.put(asset, path);
    return path;
   } catch (Throwable t) {
    Log.w(TAG, "MTK_LOOK: bake HLG preview failed " + asset + ": " + t);
    tmp.delete();
    return null;
   } finally {
    strip.recycle();
    if (baked != null) baked.recycle();
   }
  }
 }

 private void load(Context ctx, String asset) {
  Bitmap strip = decodeStrip(ctx, asset);
  if (strip == null) throw new IllegalStateException("no colour table " + asset);
  try {
   GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
   if (table == 0) table = MtkGlState.texture();
   GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table);
   GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, strip, 0);
   loaded = asset;
  } finally {
   strip.recycle();
  }
 }

 static String cachedCubeStripPath(Context ctx, File cubeFile) {
  if (ctx == null || cubeFile == null || !cubeFile.isFile() || cubeFile.length() <= 0 || cubeFile.length() > 8L * 1024 * 1024) {
   return null;
  }
  String abs = cubeFile.getAbsolutePath();
  if (cubeFile.getName().toLowerCase(Locale.US).endsWith(".png")) {
   Bitmap check = decodeStrip(ctx, abs);
   if (check != null) {
    check.recycle();
    return abs;
   }
   return null;
  }
  String key = abs + "|" + cubeFile.lastModified() + "|" + cubeFile.length();
  String cached = CUBE_STRIP_CACHE.get(key);
  if (cached != null && new File(cached).isFile()) return cached;
  File dir = new File(ctx.getCacheDir(), CUBE_CACHE_DIR);
  String fileName = "cube_" + MtkCubeLut.shortHash(key) + ".png";
  File dst = new File(dir, fileName);
  synchronized (CUBE_BAKE_LOCK) {
   cached = CUBE_STRIP_CACHE.get(key);
   if (cached != null && new File(cached).isFile()) return cached;
   if (dst.isFile() && dst.length() > 0) {
    String path = dst.getAbsolutePath();
    CUBE_STRIP_CACHE.put(key, path);
    return path;
   }
   if (!dir.exists() && !dir.mkdirs() && !dir.isDirectory()) return null;
   int[] px;
   try (InputStream in = new FileInputStream(cubeFile)) {
    px = MtkCubeLut.parseCubeToStrip(in);
   } catch (Throwable t) {
    Log.w(TAG, "MTK_LOOK: read cube failed " + abs + ": " + t);
    return null;
   }
   if (px == null) return null;
   Bitmap bmp = null;
   File tmp = new File(dir, fileName + "." + Thread.currentThread().getId() + "." + System.nanoTime() + ".tmp");
   try {
    bmp = Bitmap.createBitmap(1024, 32, Bitmap.Config.ARGB_8888);
    bmp.setPixels(px, 0, 1024, 0, 0, 1024, 32);
    try (FileOutputStream os = new FileOutputStream(tmp)) {
     if (!bmp.compress(Bitmap.CompressFormat.PNG, 100, os)) return null;
     os.flush();
    }
    if (dst.isFile() && dst.length() > 0) {
     tmp.delete();
     String path = dst.getAbsolutePath();
     CUBE_STRIP_CACHE.put(key, path);
     return path;
    }
    if (dst.exists()) dst.delete();
    if (!tmp.renameTo(dst)) {
     tmp.delete();
     if (dst.isFile() && dst.length() > 0) {
      String path = dst.getAbsolutePath();
      CUBE_STRIP_CACHE.put(key, path);
      return path;
     }
     return null;
    }
    String path = dst.getAbsolutePath();
    CUBE_STRIP_CACHE.put(key, path);
    return path;
   } catch (Throwable t) {
    Log.w(TAG, "MTK_LOOK: bake cube strip failed " + abs + ": " + t);
    tmp.delete();
    return null;
   } finally {
    if (bmp != null) bmp.recycle();
   }
  }
 }

 private static Bitmap decodeStrip(Context ctx, String asset) {
  try {
   BitmapFactory.Options opts = new BitmapFactory.Options();
   opts.inScaled = false;
   opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
   opts.inPreferredColorSpace = null;
   Bitmap strip;
   if (asset.startsWith("/")) {
    strip = BitmapFactory.decodeFile(asset, opts);
   } else {
    try (InputStream in = ctx.getAssets().open(asset)) {
     strip = BitmapFactory.decodeStream(in, null, opts);
    }
   }
   if (strip == null) return null;
   if (strip.getWidth() == 1024 && strip.getHeight() == 32) {
    if (strip.getConfig() != Bitmap.Config.ARGB_8888) {
     Bitmap copy = strip.copy(Bitmap.Config.ARGB_8888, false);
     strip.recycle();
     return copy;
    }
    return strip;
   }
   strip.recycle();
  } catch (Throwable t) {
   Log.w(TAG, "MTK_LOOK: " + asset + ": " + t);
  }
  return null;
 }

 private void resize(int width, int height, boolean hdr) {
  GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
  if (output == 0) output = MtkGlState.texture();
  GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, output);
  if (target == 0) {
   int[] id = new int[1];
   GLES20.glGenFramebuffers(1, id, 0);
   target = id[0];
  }
  GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target);
  int status = GLES20.GL_FRAMEBUFFER_UNSUPPORTED;
  if (hdr) {
   status = allocAndCheck(width, height, GLES30.GL_RGB10_A2, GLES20.GL_RGBA, GLES30.GL_UNSIGNED_INT_2_10_10_10_REV);
   if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
    drainGlErrors();
    status = allocAndCheck(width, height, GLES30.GL_RGBA16F, GLES20.GL_RGBA, GLES30.GL_HALF_FLOAT);
   }
  }
  if (!hdr || status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
   if (hdr) drainGlErrors();
   status = allocAndCheck(width, height, GLES20.GL_RGBA, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE);
  }
  if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
   throw new IllegalStateException("framebuffer 0x" + Integer.toHexString(status) + " at " + width + "x" + height + " hdr=" + hdr);
  }
  this.width = width;
  this.height = height;
  this.fboHdr = hdr;
 }

 private int allocAndCheck(int width, int height, int internalFormat, int format, int type) {
  GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, internalFormat, width, height, 0, format, type, null);
  GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
    GLES20.GL_TEXTURE_2D, output, 0);
  return GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
 }

 private static void drainGlErrors() {
  for (int i = 0; i < 8; i++) {
   if (GLES20.glGetError() == GLES20.GL_NO_ERROR) return;
  }
 }
}
