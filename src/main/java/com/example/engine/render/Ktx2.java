package com.example.engine.render;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.example.engine.assets.Resources;

public final class Ktx2 {
    private static final byte[] IDENTIFIER = { (byte) 0xAB, 'K', 'T', 'X', ' ', '2', '0', (byte) 0xBB, '\r', '\n',
            0x1A, '\n' };

    private Ktx2() {
    }

    public static TextureData read(String resource) {
        try (InputStream in = Resources.open(resource)) {
            if (in == null) {
                throw new IllegalArgumentException("KTX2 nicht gefunden: " + resource);
            }
            return read(in.readAllBytes());
        } catch (IOException failure) {
            throw new IllegalArgumentException("KTX2 nicht lesbar: " + resource, failure);
        }
    }

    public static TextureData read(byte[] bytes) {
        ByteBuffer b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        for (int i = 0; i < IDENTIFIER.length; i++) {
            if (bytes.length < 80 || bytes[i] != IDENTIFIER[i]) {
                throw new IllegalArgumentException("keine KTX2-Datei");
            }
        }

        int vkFormat = b.getInt(12);
        int width = b.getInt(20);
        int height = Math.max(b.getInt(24), 1);
        int depth = b.getInt(28);
        int layers = b.getInt(32);
        int faces = b.getInt(36);
        int levelCount = Math.max(b.getInt(40), 1);
        int scheme = b.getInt(44);

        if (scheme != 0) {
            throw new IllegalArgumentException("KTX2 mit Zusatzkompression (Basis, Zstd) wird nicht unterstuetzt");
        }
        if (depth > 1 || layers > 1 || faces != 1) {
            throw new IllegalArgumentException("nur einfache 2D-Texturen werden unterstuetzt");
        }

        int format;
        boolean srgb;

        switch (vkFormat) {
            case 131: case 133: format = BlockCompress.BC1; srgb = false; break;
            case 132: case 134: format = BlockCompress.BC1; srgb = true; break;
            case 137: format = BlockCompress.BC3; srgb = false; break;
            case 138: format = BlockCompress.BC3; srgb = true; break;
            case 139: format = BlockCompress.BC4; srgb = false; break;
            case 141: format = BlockCompress.BC5; srgb = false; break;
            case 145: format = TextureData.BC7; srgb = false; break;
            case 146: format = TextureData.BC7; srgb = true; break;
            case 37: format = TextureData.RAW; srgb = false; break;
            case 43: format = TextureData.RAW; srgb = true; break;
            default: throw new IllegalArgumentException("KTX2-Format " + vkFormat + " wird nicht unterstuetzt");
        }

        byte[][] levels = new byte[levelCount][];

        for (int level = 0; level < levelCount; level++) {
            int entry = 80 + level * 24;
            long offset = b.getLong(entry);
            long length = b.getLong(entry + 8);

            if (offset < 0 || length < 0 || offset + length > bytes.length) {
                throw new IllegalArgumentException("KTX2-Datei ist abgeschnitten");
            }

            byte[] data = new byte[(int) length];
            System.arraycopy(bytes, (int) offset, data, 0, (int) length);
            levels[level] = flip(format, data, TextureData.levelWidth(width, level), TextureData.levelWidth(height, level));
        }
        return new TextureData(format, srgb, width, height, levels);
    }

    static byte[] flip(int format, byte[] data, int width, int height) {
        byte[] out = new byte[data.length];

        if (format == TextureData.RAW) {
            int row = width * 4;

            for (int y = 0; y < height; y++) {
                System.arraycopy(data, y * row, out, (height - 1 - y) * row, row);
            }
            return out;
        }

        if (format == TextureData.BC7) {
            return data;
        }

        int step = BlockCompress.blockBytes(format);
        int bw = (width + 3) / 4;
        int bh = (height + 3) / 4;
        int rows = Math.min(height, 4);

        for (int by = 0; by < bh; by++) {
            for (int bx = 0; bx < bw; bx++) {
                int from = (by * bw + bx) * step;
                int to = ((bh - 1 - by) * bw + bx) * step;

                switch (format) {
                    case BlockCompress.BC1:
                        flipColor(data, from, out, to, rows);
                        break;
                    case BlockCompress.BC3:
                        flipSingle(data, from, out, to, rows);
                        flipColor(data, from + 8, out, to + 8, rows);
                        break;
                    case BlockCompress.BC4:
                        flipSingle(data, from, out, to, rows);
                        break;
                    default:
                        flipSingle(data, from, out, to, rows);
                        flipSingle(data, from + 8, out, to + 8, rows);
                }
            }
        }
        return out;
    }

    private static void flipColor(byte[] in, int from, byte[] out, int to, int rows) {
        System.arraycopy(in, from, out, to, 4);

        for (int r = 0; r < 4; r++) {
            int source = r < rows ? rows - 1 - r : r;
            out[to + 4 + r] = in[from + 4 + source];
        }
    }

    private static void flipSingle(byte[] in, int from, byte[] out, int to, int rows) {
        out[to] = in[from];
        out[to + 1] = in[from + 1];
        long bits = 0;

        for (int k = 0; k < 6; k++) {
            bits |= (long) (in[from + 2 + k] & 0xFF) << (k * 8);
        }

        long flipped = 0;

        for (int r = 0; r < 4; r++) {
            int source = r < rows ? rows - 1 - r : r;
            flipped |= ((bits >> (source * 12)) & 0xFFFL) << (r * 12);
        }

        for (int k = 0; k < 6; k++) {
            out[to + 2 + k] = (byte) (flipped >> (k * 8));
        }
    }
}
