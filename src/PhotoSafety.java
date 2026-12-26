package cn.pd2547.x500;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

final class PhotoSafety {
 static final int MAX_BYTES = 40 * 1024 * 1024;
 private static final long TTL = 60000L;
 private final Map<Long, Filter> pending = new HashMap<>();
 private final Map<Long, Long> claimed = new HashMap<>();
 private final java.util.concurrent.locks.ReentrantLock processing =
     new java.util.concurrent.locks.ReentrantLock(true);

 static final class Filter {
  final int type;
  final float intensity;
  final long time;
  final String source;
  Filter(int type, float intensity, long time) { this(type,intensity,time,"REQUEST"); }
  Filter(int type, float intensity, long time, String source) {
   this.source = source;
   this.type = type;
   this.intensity = intensity;
   this.time = time;
  }
 }

 static String summary(String log) {
  Map<String,Integer> counts = new TreeMap<>();
  for (String line : log.split("\\r?\\n")) {
   String[] fields = line.trim().split("\\s+", 5);
   if (fields.length < 4) continue;
   String event = fields[3];
   switch (event) {
    case "FINAL_CMD": case "VID_THROW": case "LUT_SAVE": case "LUT_SKIP": case "LUT_FAIL": case "CRASH":
    case "PAP_ADD": case "PAP_SAVE": case "PAP_FAIL": case "PAP_CB":
    case "CAPTURE": case "REGISTER": case "UNAVAILABLE": case "HIT":
    case "STYLE_FIX": case "HUM_FIX": case "VID_FILM_LUT":
     counts.merge(event,1,Integer::sum);
   }
  }
  StringBuilder result = new StringBuilder();
  counts.forEach((key,n) -> result.append(key).append(" x ").append(n).append('\n'));
  return counts.isEmpty() ? "未找到可识别事件\n" : result.toString();
 }

 static boolean fits(int w, int h, int bytes, long available) {
  long pixels = (long) w * h;
  return w > 0 && h > 0 && w <= 16384 && h <= 16384 && pixels <= 52000000L
      && bytes > 0 && bytes <= MAX_BYTES
      && available >= 6 * pixels + 5L * bytes + 48L * 1024 * 1024;
 }

 private void expire(long now) {
  pending.values().removeIf(v -> now - v.time >= TTL);
  claimed.values().removeIf(t -> now - t >= TTL);
 }
 synchronized void remember(long id, Filter f, long now) {
  expire(now);
  if (id <= 0 || claimed.containsKey(id)) return;
  if (f == null) pending.remove(id);
  else if (pending.containsKey(id) || pending.size() < 128) pending.put(id, f);
 }
 synchronized String pendingSource(long id) {
  Filter f=pending.get(id);
  return f==null?"none":f.source;
 }
 synchronized void rememberRequest(long id, Filter request, long now) {
  expire(now);
  if(id<=0 || request==null || claimed.containsKey(id))return;
  Filter cmd=pending.get(id);
  if(cmd!=null && (cmd.type!=request.type || Float.compare(cmd.intensity,request.intensity)!=0)){
   pending.remove(id);
   claimed.put(id,now);
   return;
  }
  remember(id,request,now);
 }
 // Both storage callbacks must claim the same capture before any decoding.
 Filter acquire(long id, Filter direct, long now) {
  Filter f = claim(id,direct,now);
  if (f != null) processing.lock();
  return f;
 }
 private synchronized Filter claim(long id, Filter direct, long now) {
  expire(now);
  Filter f = pending.remove(id);
  if (id <= 0 || claimed.containsKey(id) || claimed.size() >= 256) return null;
  if (direct != null) {
   if (f != null && (f.type != direct.type || Float.compare(f.intensity,direct.intensity)!=0)) {
    claimed.put(id,now);
    return null;
   }
   f = direct;
  }
  if (f == null || now < f.time || now - f.time >= TTL) return null;
  claimed.put(id, now);
  return f;
 }
 void release() { processing.unlock(); }

 static byte[] read(Path path) throws IOException {
  BasicFileAttributes a = Files.readAttributes(path, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
  if (!a.isRegularFile() || a.size() < 4 || a.size() > MAX_BYTES) return null;
  Runtime rt=Runtime.getRuntime();
  if (rt.maxMemory() - (rt.totalMemory()-rt.freeMemory()) < a.size()+48L*1024*1024) return null;
  byte[] bytes = new byte[(int)a.size()];
  try (DataInputStream in = new DataInputStream(Files.newInputStream(path))) {
   in.readFully(bytes);
   return in.read() == -1 ? bytes : null;
  }
 }
 private static boolean same(Path path, byte[] expected) throws IOException {
  if (Files.isSymbolicLink(path) || Files.size(path) != expected.length) return false;
  try (InputStream in = Files.newInputStream(path)) {
   byte[] buf = new byte[65536];
   for (int pos=0; pos<expected.length;) {
    int n = in.read(buf);
    if (n <= 0 || n > expected.length-pos ||
        !Arrays.equals(buf,0,n,expected,pos,pos+n)) return false;
    pos += n;
   }
   return in.read() == -1;
  }
 }
 interface Move { void run(Path from, Path to) throws IOException; }
 static boolean replace(Path path, byte[] orig, byte[] out) throws IOException {
  return replace(path,orig,out,(from,to)->Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING),
    (from,to)->Files.move(from,to,StandardCopyOption.REPLACE_EXISTING));
 }
 static boolean replace(Path path, byte[] orig, byte[] out, Move atomic, Move rename) throws IOException {
  int a = JpegSplice.findPrimaryEnd(orig), b = JpegSplice.findPrimaryEnd(out);
  if (a < 0 || b < 0 || !Arrays.equals(orig,a,orig.length,out,b,out.length)) return false;
  Path tmp = Files.createTempFile(path.getParent(), ".x300-", ".tmp");
  try {
   try (FileOutputStream stream = new FileOutputStream(tmp.toFile())) {
    stream.write(out);
    stream.getFD().sync();
   }
   if (!same(tmp,out) || !same(path,orig)) return false;
   try {
    atomic.run(tmp,path);
   } catch (AtomicMoveNotSupportedException unsupported) {
    // Use same-directory rename on Android. Never truncate the original via a Uri.
    if (!same(tmp,out) || !same(path,orig)) return false;
    rename.run(tmp,path);
   }
   return true;
  } finally {
   Files.deleteIfExists(tmp);
  }
 }
}
