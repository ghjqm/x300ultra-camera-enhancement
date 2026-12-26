package cn.pd2547.x500;

import java.util.ArrayDeque;

final class MtkVideoRoute {
 static final int VIDEO_STYLE = 1;
 static final int MERGE_FILM = 2;
 static final int RULE = 4;
 static final int WHOLE_RUN = 8;

 private static final class State {
  int hidden;
  final ArrayDeque<Integer> saved = new ArrayDeque<>();
 }

 private static final ThreadLocal<State> STATE = new ThreadLocal<>();

 private MtkVideoRoute() {}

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
  s.hidden &= WHOLE_RUN;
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
