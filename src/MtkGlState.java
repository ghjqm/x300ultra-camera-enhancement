package cn.pd2547.x500;

import android.opengl.GLES20;
import android.opengl.GLES30;
import android.util.Log;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

final class MtkGlState {
 private static final String TAG = "X300U";
 private final int[] program = new int[1];
 private final int[] active = new int[1];
 private final int[] buffer = new int[1];
 private final int[] vao = new int[1];
 private final int[] target = new int[1];
 private final int[] texture0 = new int[1];
 private final int[] texture1 = new int[1];
 private final int[] viewport = new int[4];
 private final float[] clear = new float[4];
 private final boolean scissor;
 private final boolean blend;

 MtkGlState() {
  scissor = GLES20.glIsEnabled(GLES20.GL_SCISSOR_TEST);
  blend = GLES20.glIsEnabled(GLES20.GL_BLEND);
  GLES20.glGetIntegerv(GLES20.GL_CURRENT_PROGRAM, program, 0);
  GLES20.glGetIntegerv(GLES20.GL_ACTIVE_TEXTURE, active, 0);
  GLES20.glGetIntegerv(GLES20.GL_ARRAY_BUFFER_BINDING, buffer, 0);
  GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, target, 0);
  GLES20.glGetIntegerv(GLES20.GL_VIEWPORT, viewport, 0);
  GLES20.glGetFloatv(GLES20.GL_COLOR_CLEAR_VALUE, clear, 0);
  GLES20.glGetIntegerv(GLES30.GL_VERTEX_ARRAY_BINDING, vao, 0);
  GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
  GLES20.glGetIntegerv(GLES20.GL_TEXTURE_BINDING_2D, texture1, 0);
  GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
  GLES20.glGetIntegerv(GLES20.GL_TEXTURE_BINDING_2D, texture0, 0);
  if (vao[0] != 0) GLES30.glBindVertexArray(0);
  drain(null);
 }

 void restore(String who) {
  GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, target[0]);
  GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer[0]);
  GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
  GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture1[0]);
  GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
  GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texture0[0]);
  GLES20.glActiveTexture(active[0]);
  GLES20.glUseProgram(program[0]);
  GLES20.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
  GLES20.glClearColor(clear[0], clear[1], clear[2], clear[3]);
  if (vao[0] != 0) GLES30.glBindVertexArray(vao[0]);
  toggle(GLES20.GL_SCISSOR_TEST, scissor);
  toggle(GLES20.GL_BLEND, blend);
  drain(who);
 }

 private static void toggle(int cap, boolean on) {
  if (on) GLES20.glEnable(cap);
  else GLES20.glDisable(cap);
 }

 private static void drain(String who) {
  for (int i = 0; i < 8; i++) {
   int error = GLES20.glGetError();
   if (error == GLES20.GL_NO_ERROR) return;
   if (who != null) Log.w(TAG, who + ": GL error 0x" + Integer.toHexString(error));
  }
 }

 static int program(String vertex, String fragment) {
  int p = GLES20.glCreateProgram();
  GLES20.glAttachShader(p, shader(GLES20.GL_VERTEX_SHADER, vertex));
  GLES20.glAttachShader(p, shader(GLES20.GL_FRAGMENT_SHADER, fragment));
  GLES20.glLinkProgram(p);
  int[] ok = new int[1];
  GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
  if (ok[0] == 0) throw new IllegalStateException("link: " + GLES20.glGetProgramInfoLog(p));
  return p;
 }

 private static int shader(int type, String source) {
  int id = GLES20.glCreateShader(type);
  GLES20.glShaderSource(id, source);
  GLES20.glCompileShader(id);
  int[] ok = new int[1];
  GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0);
  if (ok[0] == 0) throw new IllegalStateException("shader: " + GLES20.glGetShaderInfoLog(id));
  return id;
 }

 static int vertices(float[] points) {
  FloatBuffer data = ByteBuffer.allocateDirect(points.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
  data.put(points).position(0);
  int[] id = new int[1];
  GLES20.glGenBuffers(1, id, 0);
  GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]);
  GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, points.length * 4, data, GLES20.GL_STATIC_DRAW);
  return id[0];
 }

 static void quad(int program, int buffer, int first) {
  int position = GLES20.glGetAttribLocation(program, "aPos");
  GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, buffer);
  GLES20.glEnableVertexAttribArray(position);
  GLES20.glVertexAttribPointer(position, 4, GLES20.GL_FLOAT, false, 0, 0);
  GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, first, 4);
  GLES20.glDisableVertexAttribArray(position);
 }

 static int texture() {
  int[] id = new int[1];
  GLES20.glGenTextures(1, id, 0);
  GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
  GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
  GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
  GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
  GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
  return id[0];
 }
}
