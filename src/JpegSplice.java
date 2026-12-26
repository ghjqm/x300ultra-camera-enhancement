package cn.pd2547.x500;

import java.util.ArrayList;
import java.util.List;

final class JpegSplice {
 private JpegSplice() {}

 private static final class Seg {
  final int start;
  final int len;
  final int marker;
  Seg(int start, int len, int marker) {
   this.start = start;
   this.len = len;
   this.marker = marker;
  }
 }

 static int findPrimaryEnd(byte[] jpg) {
  if (jpg == null || jpg.length < 4 || jpg[0] != (byte) 0xFF || jpg[1] != (byte) 0xD8) {
   return -1;
  }
  int n = jpg.length;
  int pos = 2;
  while (pos < n) {
   if ((jpg[pos] & 0xFF) != 0xFF) return -1;
   while (pos < n && (jpg[pos] & 0xFF) == 0xFF) pos++;
   if (pos >= n) return -1;
   int m = jpg[pos++] & 0xFF;
   if (m == 0xD9 || m == 0x00) return -1;
   if (m == 0x01 || (m >= 0xD0 && m <= 0xD7)) continue;
   if (pos + 2 > n) return -1;
   int segLen = readU16BE(jpg, pos);
   if (segLen < 2 || pos + segLen > n) return -1;
   pos += segLen;
   if (m == 0xDA) {
    while (pos < n) {
     if ((jpg[pos] & 0xFF) != 0xFF) {
      pos++;
      continue;
     }
     while (pos < n && (jpg[pos] & 0xFF) == 0xFF) pos++;
     if (pos >= n) return -1;
     int next = jpg[pos++] & 0xFF;
     if (next == 0x00 || next == 0x01 || (next >= 0xD0 && next <= 0xD7)) {
      continue;
     }
     if (next == 0xD9) {
      return pos;
     }
     if (pos + 2 > n) return -1;
     int l = readU16BE(jpg, pos);
     if (l < 2 || pos + l > n) return -1;
     pos += l;
    }
    return -1;
   }
  }
  return -1;
 }

 static byte[] splice(byte[] orig, byte[] reencoded) {
  if (orig == null || reencoded == null) return null;
  int origPrimaryEnd = findPrimaryEnd(orig);
  if (origPrimaryEnd <= 2) return null;
  int newEnd = findPrimaryEnd(reencoded);
  if (newEnd <= 2) return null;

  List<Seg> meta = parseMetaSegments(orig, origPrimaryEnd);
  if (meta == null) return null;

  List<Seg> enc = parseEncodingSegments(reencoded, newEnd);
  if (enc == null) return null;

  long metaSum = 0;
  for (Seg s : meta) metaSum += s.len;
  long encSum = 0;
  for (Seg s : enc) encSum += s.len;
  long newPrimaryLenL = 2L + metaSum + encSum;
  int trailingLen = orig.length - origPrimaryEnd;
  long totalLenL = newPrimaryLenL + trailingLen;
  if (newPrimaryLenL <= 2L || totalLenL > Integer.MAX_VALUE) return null;

  int newPrimaryLen = (int) newPrimaryLenL;
  int delta = newPrimaryLen - origPrimaryEnd;
  byte[] out = new byte[(int) totalLenL];
  out[0] = (byte) 0xFF;
  out[1] = (byte) 0xD8;
  int wp = 2;

  for (Seg s : meta) {
   int segOutPos = wp;
   System.arraycopy(orig, s.start, out, segOutPos, s.len);
   if (s.marker == 0xE2 && s.len >= 8
     && out[segOutPos + 4] == 'M'
     && out[segOutPos + 5] == 'P'
     && out[segOutPos + 6] == 'F'
     && out[segOutPos + 7] == 0) {
    if (!patchMpfInPlace(orig, out, segOutPos, s.len, s.start, origPrimaryEnd, newPrimaryLen, delta)) return null;
   }
   wp += s.len;
  }
  for (Seg s : enc) {
   System.arraycopy(reencoded, s.start, out, wp, s.len);
   wp += s.len;
  }
  if (trailingLen > 0) {
   System.arraycopy(orig, origPrimaryEnd, out, wp, trailingLen);
  }
  return out;
 }

 private static List<Seg> parseMetaSegments(byte[] jpg, int limit) {
  List<Seg> list = new ArrayList<>();
  int pos = 2;
  while (pos < limit) {
   if ((jpg[pos] & 0xFF) != 0xFF) return null;
   while (pos < limit && (jpg[pos] & 0xFF) == 0xFF) pos++;
   if (pos >= limit) return null;
   int segStart = pos - 1;
   int m = jpg[pos++] & 0xFF;
   if (m == 0xD9 || m == 0x00) return null;
   if (m == 0x01 || (m >= 0xD0 && m <= 0xD7)) continue;
   if (pos + 2 > limit) return null;
   int segLen = readU16BE(jpg, pos);
   if (segLen < 2 || pos + segLen > limit) return null;
   if (m == 0xDA) return list;
   if ((m >= 0xE0 && m <= 0xEF) || m == 0xFE) {
    list.add(new Seg(segStart, 2 + segLen, m));
   }
   pos += segLen;
  }
  return null;
 }

 private static boolean isEncodingMarker(int m) {
  if (m == 0xDB || m == 0xC4 || m == 0xDD) return true;
  return (m >= 0xC0 && m <= 0xC3)
    || (m >= 0xC5 && m <= 0xC7)
    || (m >= 0xC9 && m <= 0xCB)
    || (m >= 0xCD && m <= 0xCF);
 }

 private static List<Seg> parseEncodingSegments(byte[] jpg, int newEnd) {
  List<Seg> list = new ArrayList<>();
  int pos = 2;
  while (pos < newEnd) {
   if ((jpg[pos] & 0xFF) != 0xFF) return null;
   while (pos < newEnd && (jpg[pos] & 0xFF) == 0xFF) pos++;
   if (pos >= newEnd) return null;
   int segStart = pos - 1;
   int m = jpg[pos++] & 0xFF;
   if (m == 0xD9 || m == 0x00) return null;
   if (m == 0x01 || (m >= 0xD0 && m <= 0xD7)) continue;
   if (pos + 2 > newEnd) return null;
   int segLen = readU16BE(jpg, pos);
   if (segLen < 2 || pos + segLen > newEnd) return null;
   if (m == 0xDA) {
    list.add(new Seg(segStart, newEnd - segStart, m));
    return list;
   }
   if (isEncodingMarker(m)) {
    list.add(new Seg(segStart, 2 + segLen, m));
   }
   pos += segLen;
  }
  return null;
 }

 private static boolean patchMpfInPlace(byte[] orig,
   byte[] out, int segOutPos, int segTotalLen, int origSegStart,
   int origPrimaryEnd, int newPrimaryLen, int delta) {
  int tiffBase = segOutPos + 8;
  int segEnd = segOutPos + segTotalLen;
  if (tiffBase + 8 > segEnd) return false;
  boolean le;
  if (out[tiffBase] == 'I' && out[tiffBase + 1] == 'I'
    && (out[tiffBase + 2] & 0xFF) == 0x2A && out[tiffBase + 3] == 0) {
   le = true;
  } else if (out[tiffBase] == 'M' && out[tiffBase + 1] == 'M'
    && out[tiffBase + 2] == 0 && (out[tiffBase + 3] & 0xFF) == 0x2A) {
   le = false;
  } else {
   return false;
  }
  long ifd0Rel = readU32(out, tiffBase + 4, le);
  long ifd0L = tiffBase + ifd0Rel;
  if (ifd0L < tiffBase || ifd0L + 2L > segEnd) return false;
  int ifd0 = (int) ifd0L;
  int entryCount = readU16(out, ifd0, le);
  if (ifd0 + 2L + entryCount * 12L > segEnd) return false;
  for (int i = 0; i < entryCount; i++) {
   int entry = ifd0 + 2 + i * 12;
   int tag = readU16(out, entry, le);
   if (tag != 0xB002) continue;
   long count = readU32(out, entry + 4, le);
   long valRel = readU32(out, entry + 8, le);
   if (count < 16L || (count % 16L) != 0L) return false;
   long mpEntriesL = tiffBase + valRel;
   if (mpEntriesL < tiffBase || mpEntriesL + count > segEnd) return false;
   int mpEntries = (int) mpEntriesL;
   int nImg = (int) (count / 16L);
   for (int idx = 0; idx < nImg; idx++) {
    int eOff = mpEntries + idx * 16;
    long dataOff = readU32(out, eOff + 8, le);
    if (idx == 0) {
     if (dataOff != 0L) return false;
     writeU32(out, eOff + 4, newPrimaryLen, le);
     continue;
    }
    // MP offsets are relative to the TIFF header, which may move during splice.
    long oldStart = origSegStart + 8L + dataOff;
    long size = readU32(out, eOff + 4, le);
    long newStart = oldStart + delta;
    if (size < 4 || oldStart < origPrimaryEnd || oldStart + size > orig.length
        || newStart < newPrimaryLen || newStart + size > out.length) return false;
    int at = (int) oldStart;
    if (orig[at] != (byte)0xff || orig[at+1] != (byte)0xd8) return false;
    writeU32(out, eOff + 8, (int)(newStart - tiffBase), le);
   }
   return true;
  }
  return false;
 }

 private static int readU16BE(byte[] b, int off) {
  return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
 }

 private static int readU16(byte[] b, int off, boolean le) {
  if (le) return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
  return ((b[off] & 0xFF) << 8) | (b[off + 1] & 0xFF);
 }

 private static long readU32(byte[] b, int off, boolean le) {
  if (le) {
   return (b[off] & 0xFFL)
     | ((b[off + 1] & 0xFFL) << 8)
     | ((b[off + 2] & 0xFFL) << 16)
     | ((b[off + 3] & 0xFFL) << 24);
  }
  return ((b[off] & 0xFFL) << 24)
    | ((b[off + 1] & 0xFFL) << 16)
    | ((b[off + 2] & 0xFFL) << 8)
    | (b[off + 3] & 0xFFL);
 }

 private static void writeU32(byte[] b, int off, int val, boolean le) {
  if (le) {
   b[off] = (byte) (val & 0xFF);
   b[off + 1] = (byte) ((val >>> 8) & 0xFF);
   b[off + 2] = (byte) ((val >>> 16) & 0xFF);
   b[off + 3] = (byte) ((val >>> 24) & 0xFF);
  } else {
   b[off] = (byte) ((val >>> 24) & 0xFF);
   b[off + 1] = (byte) ((val >>> 16) & 0xFF);
   b[off + 2] = (byte) ((val >>> 8) & 0xFF);
   b[off + 3] = (byte) (val & 0xFF);
  }
 }
}
