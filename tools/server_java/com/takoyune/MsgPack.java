package com.takoyune;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * Pure-Java MessagePack + LZ4BlockArray/Lz4Block + Timestamp (Ext -1) codec
 * compatible with MessagePack-CSharp ContractlessStandardResolver.
 */
public final class MsgPack {

    /** Represents a UTC DateTimeOffset encoded as [Timestamp(Ext -1), 0]. */
    public static final class DateTimeOffsetUtc {
        public final long epochSeconds;
        public final int nanos;

        public DateTimeOffsetUtc(long epochSeconds, int nanos) {
            this.epochSeconds = epochSeconds;
            this.nanos = nanos;
        }

        public static DateTimeOffsetUtc now() {
            long ms = System.currentTimeMillis();
            return new DateTimeOffsetUtc(ms / 1000L, (int) ((ms % 1000L) * 1_000_000L));
        }

        public static DateTimeOffsetUtc unixEpoch() {
            return new DateTimeOffsetUtc(0L, 0);
        }
    }

    /** Represents a raw MessagePack Timestamp (Ext -1). */
    public static final class Timestamp {
        public final long seconds;
        public final int nanos;

        public Timestamp(long seconds, int nanos) {
            this.seconds = seconds;
            this.nanos = nanos;
        }
    }

    private MsgPack() {}

    public static byte[] encodeEnvelope(Object result) throws IOException {
        Object[] empty = new Object[0];
        return encodeEnvelope(result, empty, empty);
    }

    public static byte[] encodeEnvelope(Object result, Object present, Object deleted) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(4096);
        Object[] empty = new Object[0];
        encodeValue(out, empty);                              // Errors
        encodeValue(out, result);                             // Result
        encodeValue(out, present != null ? present : empty);  // Present
        encodeValue(out, deleted != null ? deleted : empty);  // Deleted
        encodeValue(out, empty);                              // Notifications
        return out.toByteArray();
    }

    public static byte[] encode(Object value) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(256);
        encodeValue(out, value);
        return out.toByteArray();
    }

    /**
     * Encodes a MessagePack value as an Lz4BlockArray (Ext 98) compatible with
     * MessagePack-CSharp MessagePackCompression.Lz4BlockArray.
     */
    public static byte[] encodeLz4BlockArray(Object value) throws IOException {
        byte[] raw = encode(value);
        int chunkSize = 65536;
        int numChunks = (raw.length + chunkSize - 1) / chunkSize;
        if (numChunks == 0) numChunks = 1;

        ByteArrayOutputStream sizesOut = new ByteArrayOutputStream(numChunks * 5);
        List<byte[]> blocks = new ArrayList<>(numChunks);
        for (int i = 0; i < numChunks; i++) {
            int start = i * chunkSize;
            int len = Math.min(chunkSize, raw.length - start);
            encodeLong(sizesOut, len);
            blocks.add(lz4CompressLiteralOnly(raw, start, len));
        }

        byte[] sizesBytes = sizesOut.toByteArray();
        ByteArrayOutputStream out = new ByteArrayOutputStream(raw.length + numChunks * 300);
        writeArrayHeader(out, 1 + numChunks);
        writeExtHeader(out, (byte) 98, sizesBytes.length);
        out.write(sizesBytes);
        for (byte[] blk : blocks) {
            encodeValue(out, blk);
        }
        return out.toByteArray();
    }

    private static void writeExtHeader(OutputStream out, byte extType, int len) throws IOException {
        if (len == 1) { out.write(0xD4); }
        else if (len == 2) { out.write(0xD5); }
        else if (len == 4) { out.write(0xD6); }
        else if (len == 8) { out.write(0xD7); }
        else if (len == 16) { out.write(0xD8); }
        else if (len <= 0xFF) { out.write(0xC7); out.write(len); }
        else if (len <= 0xFFFF) { out.write(0xC8); out.write((len >>> 8) & 0xFF); out.write(len & 0xFF); }
        else { out.write(0xC9); writeIntBE(out, len); }
        out.write(extType & 0xFF);
    }

    private static byte[] lz4CompressLiteralOnly(byte[] src, int offset, int len) {
        int extra = len >= 15 ? ((len - 15) / 255) + 1 : 0;
        byte[] dst = new byte[1 + extra + len];
        int p = 0;
        if (len < 15) {
            dst[p++] = (byte) (len << 4);
        } else {
            dst[p++] = (byte) 0xF0;
            int rem = len - 15;
            while (rem >= 255) {
                dst[p++] = (byte) 0xFF;
                rem -= 255;
            }
            dst[p++] = (byte) rem;
        }
        System.arraycopy(src, offset, dst, p, len);
        return dst;
    }

    public static void encodeValue(OutputStream out, Object v) throws IOException {
        if (v == null) {
            out.write(0xC0);
            return;
        }
        if (v instanceof Boolean) {
            out.write(((Boolean) v) ? 0xC3 : 0xC2);
            return;
        }
        if (v instanceof Integer || v instanceof Short || v instanceof Byte) {
            encodeLong(out, ((Number) v).longValue());
            return;
        }
        if (v instanceof Long) {
            encodeLong(out, (Long) v);
            return;
        }
        if (v instanceof Float) {
            out.write(0xCA);
            int bits = Float.floatToRawIntBits((Float) v);
            writeIntBE(out, bits);
            return;
        }
        if (v instanceof Double) {
            out.write(0xCB);
            long bits = Double.doubleToRawLongBits((Double) v);
            writeLongBE(out, bits);
            return;
        }
        if (v instanceof String) {
            byte[] b = ((String) v).getBytes(StandardCharsets.UTF_8);
            int len = b.length;
            if (len <= 31) {
                out.write(0xA0 | len);
            } else if (len <= 0xFF) {
                out.write(0xD9);
                out.write(len);
            } else if (len <= 0xFFFF) {
                out.write(0xDA);
                out.write((len >>> 8) & 0xFF);
                out.write(len & 0xFF);
            } else {
                out.write(0xDB);
                writeIntBE(out, len);
            }
            out.write(b);
            return;
        }
        if (v instanceof byte[]) {
            byte[] b = (byte[]) v;
            int len = b.length;
            if (len <= 0xFF) {
                out.write(0xC4);
                out.write(len);
            } else if (len <= 0xFFFF) {
                out.write(0xC5);
                out.write((len >>> 8) & 0xFF);
                out.write(len & 0xFF);
            } else {
                out.write(0xC6);
                writeIntBE(out, len);
            }
            out.write(b);
            return;
        }
        if (v instanceof Timestamp) {
            Timestamp ts = (Timestamp) v;
            encodeTimestamp(out, ts.seconds, ts.nanos);
            return;
        }
        if (v instanceof DateTimeOffsetUtc) {
            DateTimeOffsetUtc dto = (DateTimeOffsetUtc) v;
            // MessagePack-CSharp ContractlessStandardResolver encodes DateTimeOffset as [DateTime(Ext -1), Int16 offsetMinutes]
            out.write(0x92);
            encodeTimestamp(out, dto.epochSeconds, dto.nanos);
            out.write(0x00);
            return;
        }
        if (v instanceof Object[]) {
            Object[] arr = (Object[]) v;
            writeArrayHeader(out, arr.length);
            for (Object item : arr) {
                encodeValue(out, item);
            }
            return;
        }
        if (v instanceof int[]) {
            int[] arr = (int[]) v;
            writeArrayHeader(out, arr.length);
            for (int item : arr) {
                encodeLong(out, item);
            }
            return;
        }
        if (v instanceof long[]) {
            long[] arr = (long[]) v;
            writeArrayHeader(out, arr.length);
            for (long item : arr) {
                encodeLong(out, item);
            }
            return;
        }
        if (v instanceof List<?>) {
            List<?> list = (List<?>) v;
            writeArrayHeader(out, list.size());
            for (Object item : list) {
                encodeValue(out, item);
            }
            return;
        }
        if (v instanceof Map<?, ?>) {
            Map<?, ?> map = (Map<?, ?>) v;
            int size = map.size();
            if (size <= 15) {
                out.write(0x80 | size);
            } else if (size <= 0xFFFF) {
                out.write(0xDE);
                out.write((size >>> 8) & 0xFF);
                out.write(size & 0xFF);
            } else {
                out.write(0xDF);
                writeIntBE(out, size);
            }
            for (Map.Entry<?, ?> e : map.entrySet()) {
                encodeValue(out, e.getKey());
                encodeValue(out, e.getValue());
            }
            return;
        }
        throw new IllegalArgumentException("Unsupported MsgPack type: " + v.getClass().getName());
    }

    private static void encodeTimestamp(OutputStream out, long seconds, int nanos) throws IOException {
        if ((seconds >> 34) == 0 && seconds >= 0) {
            long data64 = ((long) nanos << 34) | seconds;
            if ((data64 & 0xFFFFFFFF00000000L) == 0L) {
                // fixext4
                out.write(0xD6);
                out.write(0xFF);
                writeIntBE(out, (int) data64);
            } else {
                // fixext8
                out.write(0xD7);
                out.write(0xFF);
                writeLongBE(out, data64);
            }
        } else {
            // ext8 (12 bytes)
            out.write(0xC7);
            out.write(12);
            out.write(0xFF);
            writeIntBE(out, nanos);
            writeLongBE(out, seconds);
        }
    }

    private static void writeArrayHeader(OutputStream out, int size) throws IOException {
        if (size <= 15) {
            out.write(0x90 | size);
        } else if (size <= 0xFFFF) {
            out.write(0xDC);
            out.write((size >>> 8) & 0xFF);
            out.write(size & 0xFF);
        } else {
            out.write(0xDD);
            writeIntBE(out, size);
        }
    }

    private static void encodeLong(OutputStream out, long val) throws IOException {
        if (val >= 0) {
            if (val <= 127) {
                out.write((int) val);
            } else if (val <= 0xFFL) {
                out.write(0xCC);
                out.write((int) val);
            } else if (val <= 0xFFFFL) {
                out.write(0xCD);
                out.write((int) ((val >>> 8) & 0xFF));
                out.write((int) (val & 0xFF));
            } else if (val <= 0xFFFFFFFFL) {
                out.write(0xCE);
                writeIntBE(out, (int) val);
            } else {
                out.write(0xCF);
                writeLongBE(out, val);
            }
        } else {
            if (val >= -32) {
                out.write((int) (val & 0xFF));
            } else if (val >= Byte.MIN_VALUE) {
                out.write(0xD0);
                out.write((int) (val & 0xFF));
            } else if (val >= Short.MIN_VALUE) {
                out.write(0xD1);
                out.write((int) ((val >>> 8) & 0xFF));
                out.write((int) (val & 0xFF));
            } else if (val >= Integer.MIN_VALUE) {
                out.write(0xD2);
                writeIntBE(out, (int) val);
            } else {
                out.write(0xD3);
                writeLongBE(out, val);
            }
        }
    }

    private static void writeIntBE(OutputStream out, int v) throws IOException {
        out.write((v >>> 24) & 0xFF);
        out.write((v >>> 16) & 0xFF);
        out.write((v >>> 8) & 0xFF);
        out.write(v & 0xFF);
    }

    private static void writeLongBE(OutputStream out, long v) throws IOException {
        out.write((int) ((v >>> 56) & 0xFF));
        out.write((int) ((v >>> 48) & 0xFF));
        out.write((int) ((v >>> 40) & 0xFF));
        out.write((int) ((v >>> 32) & 0xFF));
        out.write((int) ((v >>> 24) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) (v & 0xFF));
    }

    // ---- Decoding (including GZip, Lz4BlockArray Ext 98, Lz4Block Ext 99) ----

    public static byte[] gunzipIfNeeded(byte[] raw) throws IOException {
        if (raw.length >= 2 && (raw[0] & 0xFF) == 0x1F && (raw[1] & 0xFF) == 0x8B) {
            try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(raw));
                 ByteArrayOutputStream bos = new ByteArrayOutputStream(raw.length * 2)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = gis.read(buf)) != -1) {
                    bos.write(buf, 0, n);
                }
                return bos.toByteArray();
            }
        }
        return raw;
    }

    public static Object decode(byte[] data) throws IOException {
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
        return readValue(buf);
    }

    private static Object readValue(ByteBuffer buf) throws IOException {
        int b = buf.get() & 0xFF;
        if (b <= 0x7F) return (long) b;
        if (b >= 0xE0) return (long) (byte) b;
        if ((b & 0xE0) == 0xA0) return readString(buf, b & 0x1F);
        if ((b & 0xF0) == 0x90) return readArray(buf, b & 0x0F);
        if ((b & 0xF0) == 0x80) return readMap(buf, b & 0x0F);

        switch (b) {
            case 0xC0: return null;
            case 0xC2: return Boolean.FALSE;
            case 0xC3: return Boolean.TRUE;
            case 0xC4: return readBytes(buf, buf.get() & 0xFF);
            case 0xC5: return readBytes(buf, buf.getShort() & 0xFFFF);
            case 0xC6: return readBytes(buf, buf.getInt());
            case 0xC7: {
                int len = buf.get() & 0xFF;
                byte extType = buf.get();
                return readExt(buf, extType, len);
            }
            case 0xC8: {
                int len = buf.getShort() & 0xFFFF;
                byte extType = buf.get();
                return readExt(buf, extType, len);
            }
            case 0xC9: {
                int len = buf.getInt();
                byte extType = buf.get();
                return readExt(buf, extType, len);
            }
            case 0xCA: return buf.getFloat();
            case 0xCB: return buf.getDouble();
            case 0xCC: return (long) (buf.get() & 0xFF);
            case 0xCD: return (long) (buf.getShort() & 0xFFFF);
            case 0xCE: return buf.getInt() & 0xFFFFFFFFL;
            case 0xCF: return buf.getLong();
            case 0xD0: return (long) buf.get();
            case 0xD1: return (long) buf.getShort();
            case 0xD2: return (long) buf.getInt();
            case 0xD3: return buf.getLong();
            case 0xD4: return readExt(buf, buf.get(), 1);
            case 0xD5: return readExt(buf, buf.get(), 2);
            case 0xD6: return readExt(buf, buf.get(), 4);
            case 0xD7: return readExt(buf, buf.get(), 8);
            case 0xD8: return readExt(buf, buf.get(), 16);
            case 0xD9: return readString(buf, buf.get() & 0xFF);
            case 0xDA: return readString(buf, buf.getShort() & 0xFFFF);
            case 0xDB: return readString(buf, buf.getInt());
            case 0xDC: return readArray(buf, buf.getShort() & 0xFFFF);
            case 0xDD: return readArray(buf, buf.getInt());
            case 0xDE: return readMap(buf, buf.getShort() & 0xFFFF);
            case 0xDF: return readMap(buf, buf.getInt());
            default:
                throw new IOException("Unknown MsgPack prefix: 0x" + Integer.toHexString(b));
        }
    }

    private static final class Lz4BlockArrayHeader {
        final List<Integer> sizes;
        Lz4BlockArrayHeader(List<Integer> sizes) { this.sizes = sizes; }
    }

    private static Object readExt(ByteBuffer buf, byte extType, int len) throws IOException {
        byte[] payload = readBytes(buf, len);
        if (extType == -1) {
            ByteBuffer p = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN);
            if (len == 4) {
                return new Timestamp(p.getInt() & 0xFFFFFFFFL, 0);
            } else if (len == 8) {
                long d = p.getLong();
                return new Timestamp(d & 0x3FFFFFFFFL, (int) (d >>> 34));
            } else if (len == 12) {
                int nanos = p.getInt();
                long secs = p.getLong();
                return new Timestamp(secs, nanos);
            }
            return payload;
        }
        if (extType == 98) {
            // Lz4BlockArray header: sequential stream of N MessagePack integers
            ByteBuffer p = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN);
            List<Integer> sizes = new ArrayList<>();
            while (p.hasRemaining()) {
                sizes.add(((Number) readValue(p)).intValue());
            }
            return new Lz4BlockArrayHeader(sizes);
        }
        if (extType == 99) {
            ByteBuffer p = ByteBuffer.wrap(payload).order(ByteOrder.BIG_ENDIAN);
            int expectedLen = ((Number) readValue(p)).intValue();
            byte[] compressed = new byte[p.remaining()];
            p.get(compressed);
            return decode(lz4Decompress(compressed, expectedLen));
        }
        return payload;
    }

    public static byte[] lz4Decompress(byte[] src, int expectedLen) throws IOException {
        if (expectedLen < 0 || expectedLen > 64 * 1024 * 1024) {
            throw new IOException("Invalid LZ4 expected length: " + expectedLen);
        }
        byte[] dst = new byte[expectedLen];
        int s = 0;
        int d = 0;
        int sEnd = src.length;
        while (s < sEnd) {
            int token = src[s++] & 0xFF;
            int litLen = token >>> 4;
            if (litLen == 15) {
                int add;
                do {
                    if (s >= sEnd) throw new IOException("Truncated LZ4 literal length");
                    add = src[s++] & 0xFF;
                    litLen += add;
                } while (add == 255);
            }
            if (litLen > 0) {
                if (s + litLen > sEnd || d + litLen > expectedLen) {
                    throw new IOException("LZ4 literal overflow");
                }
                System.arraycopy(src, s, dst, d, litLen);
                s += litLen;
                d += litLen;
            }
            if (s >= sEnd) break;

            if (s + 2 > sEnd) throw new IOException("Truncated LZ4 match offset");
            int offset = (src[s++] & 0xFF) | ((src[s++] & 0xFF) << 8);
            if (offset == 0 || offset > d) throw new IOException("Invalid LZ4 offset: " + offset);
            int matchLen = (token & 0x0F) + 4;
            if ((token & 0x0F) == 15) {
                int add;
                do {
                    if (s >= sEnd) throw new IOException("Truncated LZ4 match length");
                    add = src[s++] & 0xFF;
                    matchLen += add;
                } while (add == 255);
            }
            if (d + matchLen > expectedLen) throw new IOException("LZ4 match overflow");
            int matchPos = d - offset;
            for (int i = 0; i < matchLen; i++) {
                dst[d++] = dst[matchPos + i];
            }
        }
        if (d != expectedLen) {
            throw new IOException("LZ4 decompressed length mismatch: " + d + " != " + expectedLen);
        }
        return dst;
    }

    private static String readString(ByteBuffer buf, int len) {
        byte[] b = new byte[len];
        buf.get(b);
        return new String(b, StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(ByteBuffer buf, int len) {
        byte[] b = new byte[len];
        buf.get(b);
        return b;
    }

    private static Object readArray(ByteBuffer buf, int len) throws IOException {
        List<Object> list = new ArrayList<>(len);
        for (int i = 0; i < len; i++) {
            list.add(readValue(buf));
        }
        if (!list.isEmpty() && list.get(0) instanceof Lz4BlockArrayHeader) {
            List<Integer> sizes = ((Lz4BlockArrayHeader) list.get(0)).sizes;
            if (list.size() - 1 != sizes.size()) {
                throw new IOException("Lz4BlockArray block count mismatch: " + (list.size() - 1) + " != " + sizes.size());
            }
            ByteArrayOutputStream decompressed = new ByteArrayOutputStream();
            for (int i = 0; i < sizes.size(); i++) {
                byte[] compressed = (byte[]) list.get(i + 1);
                decompressed.write(lz4Decompress(compressed, sizes.get(i)));
            }
            return decode(decompressed.toByteArray());
        }
        return list;
    }

    private static Map<Object, Object> readMap(ByteBuffer buf, int len) throws IOException {
        Map<Object, Object> map = new LinkedHashMap<>(len);
        for (int i = 0; i < len; i++) {
            Object k = readValue(buf);
            Object v = readValue(buf);
            map.put(k, v);
        }
        return map;
    }

    public static byte[] readAllBytes(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[16384];
        int n;
        while ((n = is.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }
}
