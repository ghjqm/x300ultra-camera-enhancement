package cn.pd2547.x500;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.opengl.GLES20;
import android.opengl.GLUtils;
import android.util.Log;
import java.io.InputStream;

final class MtkLookPainter {
 private static final String TAG = "X300U";
 private static final String VERTEX = "attribute vec4 aPos;varying vec2 vUv;"
   + "void main(){gl_Position=vec4(aPos.xy,0.0,1.0);vUv=aPos.zw;}";
 private static final String FRAGMENT = "precision highp float;uniform sampler2D uTex;uniform sampler2D uLut;"
   + "uniform float uLevel;varying vec2 vUv;void main(){"
   + "vec4 c=texture2D(uTex,vUv);vec3 v=clamp(c.rgb,0.0,1.0);"
   + "float b=v.b*31.0,lo=floor(b),hi=min(lo+1.0,31.0);"
   + "vec2 p=vec2((v.r*31.0+0.5)/1024.0,(v.g*31.0+0.5)/32.0);"
   + "vec3 a=texture2D(uLut,vec2(p.x+lo/32.0,p.y)).rgb,d=texture2D(uLut,vec2(p.x+hi/32.0,p.y)).rgb;"
   + "gl_FragColor=vec4(mix(v,mix(a,d,b-lo),uLevel),c.a);}";
 private static final float[] QUAD = {-1, -1, 0, 0, 1, -1, 1, 0, -1, 1, 0, 1, 1, 1, 1, 1};

 private int program;
 private int buffer;
 private int table;
 private int output;
 private int target;
 private int width;
 private int height;
 private String loaded;
 private boolean broken;

 int paint(int texture, int width, int height, Context ctx, String asset, float level) {
  if (broken || ctx == null || asset == null || level <= 0f || width <= 0 || height <= 0) return texture;
  MtkGlState state = new MtkGlState();
  try {
   if (program == 0) {
    program = MtkGlState.program(VERTEX, FRAGMENT);
    buffer = MtkGlState.vertices(QUAD);
   }
   if (!asset.equals(loaded)) load(ctx, asset);
   if (target == 0 || this.width != width || this.height != height) resize(width, height);

   GLES20.glDisable(GLES20.GL_SCISSOR_TEST);
   GLES20.glDisable(GLES20.GL_BLEND);
   GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target);
   GLES20.glViewport(0, 0, width, height);
   GLES20.glUseProgram(program);
   GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
   GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, table);
   GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
   GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture);
   GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uTex"), 0);
   GLES20.glUniform1i(GLES20.glGetUniformLocation(program, "uLut"), 1);
   GLES20.glUniform1f(GLES20.glGetUniformLocation(program, "uLevel"), level);
   MtkGlState.quad(program, buffer, 0);
   return output;
  } catch (RuntimeException e) {
   broken = true;
   Log.w(TAG, "MTK_LOOK: recording stays uncoloured: " + e);
   return texture;
  } finally {
   state.restore("MTK_LOOK");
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

 private static Bitmap decodeStrip(Context ctx, String asset) {
  try (InputStream in = ctx.getAssets().open(asset)) {
   BitmapFactory.Options opts = new BitmapFactory.Options();
   opts.inScaled = false;
   opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
   opts.inPreferredColorSpace = null;
   Bitmap strip = BitmapFactory.decodeStream(in, null, opts);
   if (strip == null) return null;
   if (strip.getWidth() == 1024 && strip.getHeight() == 32) return strip;
   strip.recycle();
  } catch (Throwable t) {
   Log.w(TAG, "MTK_LOOK: " + asset + ": " + t);
  }
  return null;
 }

 private void resize(int width, int height) {
  GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
  if (output == 0) output = MtkGlState.texture();
  GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, output);
  GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
  if (target == 0) {
   int[] id = new int[1];
   GLES20.glGenFramebuffers(1, id, 0);
   target = id[0];
  }
  GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target);
  GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
    GLES20.GL_TEXTURE_2D, output, 0);
  int status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER);
  if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
   throw new IllegalStateException("framebuffer 0x" + Integer.toHexString(status) + " at " + width + "x" + height);
  }
  this.width = width;
  this.height = height;
 }
}
