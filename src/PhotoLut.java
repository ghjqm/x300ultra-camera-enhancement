package cn.pd2547.x500;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

final class PhotoLut {
 private static final ConcurrentHashMap<Integer, int[]> CACHE = new ConcurrentHashMap<>();
 private static final int WORKERS = Math.min(6, Math.max(2, Runtime.getRuntime().availableProcessors() - 2));
 private static final ExecutorService POOL = Executors.newFixedThreadPool(WORKERS, r -> {
  Thread t = new Thread(r, "x300u-lut");
  t.setDaemon(true);
  return t;
 });

 private PhotoLut() {}

 static int[] loadLut(Context ctx, int filterType) {
  int[] cached = CACHE.get(filterType);
  if (cached != null) return cached;
  String path = LutMath.assetForFilter(filterType);
  if (ctx == null || path == null) return null;
  Bitmap bmp = null;
  try (InputStream in = ctx.getAssets().open(path)) {
   BitmapFactory.Options opts = new BitmapFactory.Options();
   opts.inScaled = false;
   opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
   opts.inPreferredColorSpace = null;
   bmp = BitmapFactory.decodeStream(in, null, opts);
   if (bmp == null || bmp.getWidth() != 1024 || bmp.getHeight() != 32) {
    return null;
   }
   int[] table = new int[32768];
   bmp.getPixels(table, 0, 1024, 0, 0, 1024, 32);
   CACHE.putIfAbsent(filterType, table);
   return CACHE.get(filterType);
  } catch (Throwable t) {
   return null;
  } finally {
   if (bmp != null) bmp.recycle();
  }
 }

 static byte[] readAll(InputStream in) throws IOException {
  ByteArrayOutputStream out = new ByteArrayOutputStream(262144);
  byte[] buf = new byte[65536];
  int n;
  while ((n = in.read(buf)) >= 0) {
   if (n > 0) out.write(buf, 0, n);
  }
  return out.toByteArray();
 }

 static Bitmap applyBitmap(Context ctx, Bitmap src, int filterType, float intensity) {
  if (ctx == null || src == null || src.isRecycled() || intensity <= 0.001f) return src;
  int[] lut = loadLut(ctx, filterType);
  if (lut == null) return src;
  if ((long)src.getWidth()*src.getHeight()>2000000L) return src;
  Bitmap copy = src.copy(Bitmap.Config.ARGB_8888, true);
  if (copy == null) return src;
  if (applyInPlace(copy, lut, intensity)) return copy;
  copy.recycle();
  return src;
 }

 private static boolean applyInPlace(Bitmap bmp, int[] lut, float intensity) {
  int w = bmp.getWidth();
  int h = bmp.getHeight();
  if (w <= 0 || h <= 0) return false;
  int bandRows = 256;
  int[] buf = new int[w * Math.min(bandRows, h)];
  for (int y0 = 0; y0 < h; y0 += bandRows) {
   int rows = Math.min(bandRows, h - y0);
   int total = w * rows;
   bmp.getPixels(buf, 0, w, 0, y0, w, rows);
   if (total < 131072) {
    LutMath.applyPixels(buf, 0, total, lut, intensity);
   } else {
    int tasks = Math.min(WORKERS, rows);
    int chunk = (total + tasks - 1) / tasks;
    CountDownLatch latch = new CountDownLatch(tasks);
    AtomicReference<Throwable> err = new AtomicReference<>();
    for (int t = 0; t < tasks; t++) {
     final int start = t * chunk;
     final int count = Math.min(chunk, total - start);
     if (count <= 0) {
      latch.countDown();
      continue;
     }
     POOL.execute(() -> {
      try {
       LutMath.applyPixels(buf, start, count, lut, intensity);
      } catch (Throwable ex) {
       err.compareAndSet(null, ex);
      } finally {
       latch.countDown();
      }
     });
    }
    try {
     latch.await();
    } catch (InterruptedException ie) {
     Thread.currentThread().interrupt();
     return false;
    }
    if (err.get() != null) return false;
   }
   bmp.setPixels(buf, 0, w, 0, y0, w, rows);
  }
  return true;
 }

 static byte[] processJpeg(Context ctx, byte[] orig, int filterType, float intensity) {
  if (ctx == null || orig == null || intensity <= 0.001f) return null;
  int primaryEnd = JpegSplice.findPrimaryEnd(orig);
  if (primaryEnd <= 2) return null;
  int[] lut = loadLut(ctx, filterType);
  if (lut == null) return null;

  BitmapFactory.Options opts = new BitmapFactory.Options();
  opts.inJustDecodeBounds = true;
  BitmapFactory.decodeByteArray(orig, 0, primaryEnd, opts);
  Runtime rt = Runtime.getRuntime();
  long free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory());
  if (!PhotoSafety.fits(opts.outWidth, opts.outHeight, orig.length, free)) return null;
  opts.inJustDecodeBounds = false;
  opts.inMutable = true;
  opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
  opts.inPreferredColorSpace = null;
  Bitmap bmp = BitmapFactory.decodeByteArray(orig, 0, primaryEnd, opts);
  if (bmp == null) return null;
  try {
   if (!bmp.isMutable()) return null;
   if (!applyInPlace(bmp, lut, intensity)) return null;
   ByteArrayOutputStream baos = new ByteArrayOutputStream(Math.max(65536, primaryEnd));
   if (!bmp.compress(Bitmap.CompressFormat.JPEG, 96, baos)) return null;
   return JpegSplice.splice(orig, baos.toByteArray());
  } finally {
   bmp.recycle();
  }
 }
}
