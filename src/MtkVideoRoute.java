package cn.pd2547.x500;

import java.util.ArrayDeque;

final class MtkVideoRoute {
 static final int VIDEO_STYLE = 1;
 static final int MERGE_FILM = 2;
 static final int RULE = 4;
 static final int WHOLE_RUN = 8;
 static final int STOCK_8K = 16;

 private static final class State {
  int hidden;
  final ArrayDeque<Integer> saved = new ArrayDeque<>();
 }

 private static final ThreadLocal<State> STATE = new ThreadLocal<>();

 private MtkVideoRoute() {}

 static boolean supportedSize(int w,int h) {
  return w>0 && h>0 && Math.max(w,h)<=4096 && Math.min(w,h)<=2160;
 }

 static boolean specKey(Object key) {
  return "pref_video_quality_back_key_value".equals(key)
      || "pref_video_quality_front_key_value".equals(key)
      || "pref_video_frame_rate_key_value".equals(key)
      || "pref_video_dolby_hdr".equals(key);
 }

 static int resolveActiveLevel(int level, int defaultLevel) {
  if (level > 0) return Math.min(100, level);
  return defaultLevel > 0 ? Math.min(100, defaultLevel) : 100;
 }

 static boolean fixZeroDriverLut(int[] lut, int defaultLevel) {
  if (lut == null || lut.length < 2 || lut[0] <= 0) return false;
  int fallback = defaultLevel > 0 ? Math.min(100, defaultLevel) : 100;
  boolean changed = false;
  if (lut[1] <= 0) {
   lut[1] = fallback;
   changed = true;
  }
  if (lut.length >= 3 && lut[2] <= 0) {
   lut[2] = lut[1];
   changed = true;
  }
  return changed;
 }

 static boolean hides(int flag) {
  State s = STATE.get();
  return s != null && (s.hidden & flag) != 0;
 }

 private static State state() {
  State s = STATE.get();
  if (s == null) {
   s = new State();
   STATE.set(s);
  }
  return s;
 }

 static void enter(int flags) {
  State s = state();
  s.saved.push(s.hidden);
  s.hidden |= flags;
 }

 static void suspend() {
  State s = state();
  s.saved.push(s.hidden);
  s.hidden &= WHOLE_RUN | STOCK_8K;
 }

 static void outside() {
  State s = state();
  s.saved.push(s.hidden);
  s.hidden = 0;
 }

 static void leave() {
  State s = STATE.get();
  if (s == null || s.saved.isEmpty()) return;
  s.hidden = s.saved.pop();
  if (s.saved.isEmpty() && s.hidden == 0) STATE.remove();
 }
}
