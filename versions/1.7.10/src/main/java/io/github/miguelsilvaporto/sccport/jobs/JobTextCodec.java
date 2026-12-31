/*
 * Part of Super Cool Calculator (Unofficial Port).
 * Bounded GZIP text codec for job overview and detail packets.
 * See licenses/SuperCoolCalculator-1.7.3-LICENSE.txt.
 */
package io.github.miguelsilvaporto.sccport.jobs;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Compresses and decompresses job report text with hard input and output limits. */
public final class JobTextCodec {

    public static final int MAX_OVERVIEW_BYTES = 256 * 1024;
    public static final int MAX_DETAIL_BYTES = 128 * 1024;
    public static final int MAX_COMPRESSED_BYTES = 28000;

    private JobTextCodec() {}

    public static byte[] compress(String text, int maxRawBytes) {
        if (text == null || text.isEmpty()) {
            return new byte[0];
        }
        byte[] raw = text.getBytes(StandardCharsets.UTF_8);
        if (raw.length > maxRawBytes) {
            throw new IllegalArgumentException("job report text too large: " + raw.length);
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(64, raw.length / 4));
            GZIPOutputStream out = new GZIPOutputStream(bytes);
            out.write(raw);
            out.close();
            byte[] packed = bytes.toByteArray();
            if (packed.length > MAX_COMPRESSED_BYTES) {
                throw new IllegalArgumentException("compressed job report too large: " + packed.length);
            }
            return packed;
        } catch (IOException e) {
            throw new IllegalArgumentException("could not compress job report", e);
        }
    }

    public static String decompress(byte[] packed, int maxRawBytes) {
        if (packed == null || packed.length == 0) {
            return "";
        }
        if (packed.length > MAX_COMPRESSED_BYTES) {
            throw new IllegalArgumentException("compressed job report too large: " + packed.length);
        }
        try {
            GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(packed));
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.min(maxRawBytes, 512));
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > maxRawBytes) {
                    throw new IllegalArgumentException("decompressed job report too large");
                }
                out.write(buffer, 0, read);
            }
            in.close();
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalArgumentException("corrupt compressed job report", e);
        }
    }
}
