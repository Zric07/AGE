package com.example.engine.render;

import java.util.Arrays;

public final class BlockCompress {
    public static final int BC1 = 1;
    public static final int BC3 = 3;
    public static final int BC4 = 4;
    public static final int BC5 = 5;

    private BlockCompress() {
    }

    public static int blockBytes(int format) {
        return format == BC1 || format == BC4 ? 8 : 16;
    }

    public static int size(int format, int width, int height) {
        return ((width + 3) / 4) * ((height + 3) / 4) * blockBytes(format);
    }

    public static byte[] encode(int format, byte[] rgba, int width, int height) {
        int bw = (width + 3) / 4;
        int bh = (height + 3) / 4;
        int step = blockBytes(format);
        byte[] out = new byte[bw * bh * step];
        float[] block = new float[64];

        for (int by = 0; by < bh; by++) {
            for (int bx = 0; bx < bw; bx++) {
                gather(rgba, width, height, bx, by, block);
                int at = (by * bw + bx) * step;

                switch (format) {
                    case BC1:
                        color(block, out, at);
                        break;
                    case BC3:
                        single(block, 3, out, at);
                        color(block, out, at + 8);
                        break;
                    case BC4:
                        single(block, 0, out, at);
                        break;
                    default:
                        single(block, 0, out, at);
                        single(block, 1, out, at + 8);
                }
            }
        }
        return out;
    }

    public static byte[] decode(int format, byte[] data, int width, int height) {
        int bw = (width + 3) / 4;
        int bh = (height + 3) / 4;
        int step = blockBytes(format);
        byte[] rgba = new byte[width * height * 4];
        int[] pixels = new int[64];

        for (int by = 0; by < bh; by++) {
            for (int bx = 0; bx < bw; bx++) {
                int at = (by * bw + bx) * step;
                Arrays.fill(pixels, 0);

                for (int i = 0; i < 16; i++) {
                    pixels[i * 4 + 3] = 255;
                }

                switch (format) {
                    case BC1:
                        unpackColor(data, at, pixels);
                        break;
                    case BC3:
                        unpackSingle(data, at, pixels, 3);
                        unpackColor(data, at + 8, pixels);
                        break;
                    case BC4:
                        unpackSingle(data, at, pixels, 0);
                        break;
                    default:
                        unpackSingle(data, at, pixels, 0);
                        unpackSingle(data, at + 8, pixels, 1);
                }

                for (int i = 0; i < 16; i++) {
                    int x = bx * 4 + (i & 3);
                    int y = by * 4 + (i >> 2);

                    if (x < width && y < height) {
                        for (int c = 0; c < 4; c++) {
                            rgba[(y * width + x) * 4 + c] = (byte) pixels[i * 4 + c];
                        }
                    }
                }
            }
        }
        return rgba;
    }

    private static void gather(byte[] rgba, int width, int height, int bx, int by, float[] block) {
        for (int i = 0; i < 16; i++) {
            int x = Math.min(bx * 4 + (i & 3), width - 1);
            int y = Math.min(by * 4 + (i >> 2), height - 1);
            int p = (y * width + x) * 4;

            for (int c = 0; c < 4; c++) {
                block[i * 4 + c] = rgba[p + c] & 0xFF;
            }
        }
    }

    private static void color(float[] block, byte[] out, int at) {
        float mr = 0;
        float mg = 0;
        float mb = 0;

        for (int i = 0; i < 16; i++) {
            mr += block[i * 4];
            mg += block[i * 4 + 1];
            mb += block[i * 4 + 2];
        }
        mr /= 16;
        mg /= 16;
        mb /= 16;

        float crr = 0, crg = 0, crb = 0, cgg = 0, cgb = 0, cbb = 0;

        for (int i = 0; i < 16; i++) {
            float r = block[i * 4] - mr;
            float g = block[i * 4 + 1] - mg;
            float b = block[i * 4 + 2] - mb;
            crr += r * r;
            crg += r * g;
            crb += r * b;
            cgg += g * g;
            cgb += g * b;
            cbb += b * b;
        }

        float ar = 1.0f;
        float ag = 1.0f;
        float ab = 1.0f;

        for (int k = 0; k < 6; k++) {
            float nr = crr * ar + crg * ag + crb * ab;
            float ng = crg * ar + cgg * ag + cgb * ab;
            float nb = crb * ar + cgb * ag + cbb * ab;
            float length = (float) Math.sqrt(nr * nr + ng * ng + nb * nb);

            if (length < 1e-6f) {
                break;
            }
            ar = nr / length;
            ag = ng / length;
            ab = nb / length;
        }

        float low = Float.MAX_VALUE;
        float high = -Float.MAX_VALUE;

        for (int i = 0; i < 16; i++) {
            float t = (block[i * 4] - mr) * ar + (block[i * 4 + 1] - mg) * ag + (block[i * 4 + 2] - mb) * ab;
            low = Math.min(low, t);
            high = Math.max(high, t);
        }

        float inset = (high - low) / 32.0f;
        low += inset;
        high -= inset;

        int c0 = pack(mr + ar * high, mg + ag * high, mb + ab * high);
        int c1 = pack(mr + ar * low, mg + ag * low, mb + ab * low);

        if (c0 < c1) {
            int swap = c0;
            c0 = c1;
            c1 = swap;
        }

        int[] palette = new int[12];
        expand(c0, palette, 0);
        expand(c1, palette, 3);

        for (int c = 0; c < 3; c++) {
            palette[6 + c] = (2 * palette[c] + palette[3 + c] + 1) / 3;
            palette[9 + c] = (palette[c] + 2 * palette[3 + c] + 1) / 3;
        }

        long indices = 0;

        if (c0 != c1) {
            for (int i = 0; i < 16; i++) {
                int best = 0;
                float bestError = Float.MAX_VALUE;

                for (int p = 0; p < 4; p++) {
                    float dr = block[i * 4] - palette[p * 3];
                    float dg = block[i * 4 + 1] - palette[p * 3 + 1];
                    float db = block[i * 4 + 2] - palette[p * 3 + 2];
                    float error = dr * dr * 0.3f + dg * dg * 0.59f + db * db * 0.11f;

                    if (error < bestError) {
                        bestError = error;
                        best = p;
                    }
                }
                indices |= (long) best << (i * 2);
            }
        }

        out[at] = (byte) c0;
        out[at + 1] = (byte) (c0 >> 8);
        out[at + 2] = (byte) c1;
        out[at + 3] = (byte) (c1 >> 8);

        for (int k = 0; k < 4; k++) {
            out[at + 4 + k] = (byte) (indices >> (k * 8));
        }
    }

    private static void single(float[] block, int channel, byte[] out, int at) {
        float low = 255;
        float high = 0;

        for (int i = 0; i < 16; i++) {
            low = Math.min(low, block[i * 4 + channel]);
            high = Math.max(high, block[i * 4 + channel]);
        }

        int a0 = Math.round(high);
        int a1 = Math.round(low);
        long indices = 0;

        if (a0 > a1) {
            int[] values = new int[8];
            values[0] = a0;
            values[1] = a1;

            for (int k = 1; k < 7; k++) {
                values[k + 1] = ((7 - k) * a0 + k * a1 + 3) / 7;
            }

            for (int i = 0; i < 16; i++) {
                float v = block[i * 4 + channel];
                int best = 0;
                float bestError = Float.MAX_VALUE;

                for (int k = 0; k < 8; k++) {
                    float error = Math.abs(v - values[k]);

                    if (error < bestError) {
                        bestError = error;
                        best = k;
                    }
                }
                indices |= (long) best << (i * 3);
            }
        }

        out[at] = (byte) a0;
        out[at + 1] = (byte) a1;

        for (int k = 0; k < 6; k++) {
            out[at + 2 + k] = (byte) (indices >> (k * 8));
        }
    }

    private static void unpackColor(byte[] data, int at, int[] pixels) {
        int c0 = (data[at] & 0xFF) | (data[at + 1] & 0xFF) << 8;
        int c1 = (data[at + 2] & 0xFF) | (data[at + 3] & 0xFF) << 8;
        int[] palette = new int[12];
        expand(c0, palette, 0);
        expand(c1, palette, 3);
        boolean four = c0 > c1;

        for (int c = 0; c < 3; c++) {
            if (four) {
                palette[6 + c] = (2 * palette[c] + palette[3 + c] + 1) / 3;
                palette[9 + c] = (palette[c] + 2 * palette[3 + c] + 1) / 3;
            } else {
                palette[6 + c] = (palette[c] + palette[3 + c]) / 2;
                palette[9 + c] = 0;
            }
        }

        long indices = 0;

        for (int k = 0; k < 4; k++) {
            indices |= (long) (data[at + 4 + k] & 0xFF) << (k * 8);
        }

        for (int i = 0; i < 16; i++) {
            int p = (int) (indices >> (i * 2)) & 3;

            for (int c = 0; c < 3; c++) {
                pixels[i * 4 + c] = palette[p * 3 + c];
            }
            if (!four && p == 3) {
                pixels[i * 4 + 3] = 0;
            }
        }
    }

    private static void unpackSingle(byte[] data, int at, int[] pixels, int channel) {
        int a0 = data[at] & 0xFF;
        int a1 = data[at + 1] & 0xFF;
        int[] values = new int[8];
        values[0] = a0;
        values[1] = a1;

        if (a0 > a1) {
            for (int k = 1; k < 7; k++) {
                values[k + 1] = ((7 - k) * a0 + k * a1 + 3) / 7;
            }
        } else {
            for (int k = 1; k < 5; k++) {
                values[k + 1] = ((5 - k) * a0 + k * a1 + 2) / 5;
            }
            values[6] = 0;
            values[7] = 255;
        }

        long indices = 0;

        for (int k = 0; k < 6; k++) {
            indices |= (long) (data[at + 2 + k] & 0xFF) << (k * 8);
        }

        for (int i = 0; i < 16; i++) {
            pixels[i * 4 + channel] = values[(int) (indices >> (i * 3)) & 7];
        }
    }

    private static int pack(float r, float g, float b) {
        int ri = Math.min(Math.max(Math.round(r * 31.0f / 255.0f), 0), 31);
        int gi = Math.min(Math.max(Math.round(g * 63.0f / 255.0f), 0), 63);
        int bi = Math.min(Math.max(Math.round(b * 31.0f / 255.0f), 0), 31);
        return ri << 11 | gi << 5 | bi;
    }

    private static void expand(int c, int[] out, int at) {
        int r = (c >> 11) & 31;
        int g = (c >> 5) & 63;
        int b = c & 31;
        out[at] = (r << 3) | (r >> 2);
        out[at + 1] = (g << 2) | (g >> 4);
        out[at + 2] = (b << 3) | (b >> 2);
    }
}
