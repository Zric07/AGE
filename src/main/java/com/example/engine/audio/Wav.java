package com.example.engine.audio;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

public final class Wav {
    static final class Header {
        int channels;
        int rate;
        int bits;
        boolean floating;
        long frames;

        int frameBytes() {
            return channels * bits / 8;
        }
    }

    private Wav() {
    }

    public static Sound decode(byte[] bytes, int wantedRate) {
        try {
            InputStream in = new ByteArrayInputStream(bytes);
            Header header = header(in);
            int frames = (int) Math.min(header.frames, (bytes.length) / Math.max(header.frameBytes(), 1));
            float[] mono = new float[frames];
            byte[] frame = new byte[header.frameBytes()];

            for (int i = 0; i < frames; i++) {
                if (!fill(in, frame)) {
                    frames = i;
                    break;
                }

                float sum = 0.0f;

                for (int c = 0; c < header.channels; c++) {
                    sum += sample(frame, c * header.bits / 8, header);
                }
                mono[i] = sum / header.channels;
            }

            if (frames < 1) {
                throw new RuntimeException("data-Block ist leer");
            }
            return new Sound(resample(mono, frames, header.rate, wantedRate));
        } catch (IOException failure) {
            throw new RuntimeException("WAV nicht lesbar: " + failure.getMessage());
        }
    }

    static Header header(InputStream in) throws IOException {
        byte[] head = new byte[12];

        if (!fill(in, head) || int32(head, 0) != 0x46464952 || int32(head, 8) != 0x45564157) {
            throw new RuntimeException("keine RIFF/WAVE-Datei");
        }

        Header header = null;
        byte[] chunk = new byte[8];

        while (fill(in, chunk)) {
            int id = int32(chunk, 0);
            long size = int32(chunk, 4) & 0xffffffffL;

            if (id == 0x20746D66) {
                if (size < 16) {
                    throw new RuntimeException("fmt-Block ist zu kurz");
                }

                byte[] body = new byte[(int) size];
                if (!fill(in, body)) {
                    throw new RuntimeException("fmt-Block ist abgeschnitten");
                }
                header = format(body);

                if ((size & 1) == 1) {
                    skip(in, 1);
                }
            } else if (id == 0x61746164) {
                if (header == null) {
                    throw new RuntimeException("data-Block vor fmt-Block");
                }
                if (size < header.frameBytes()) {
                    throw new RuntimeException("data-Block ist leer");
                }
                header.frames = size / header.frameBytes();
                return header;
            } else {
                skip(in, size + (size & 1));
            }
        }

        throw new RuntimeException("kein data-Block gefunden");
    }

    private static Header format(byte[] body) {
        int tag = int16(body, 0);
        Header header = new Header();
        header.channels = int16(body, 2);
        header.rate = int32(body, 4);
        header.bits = int16(body, 14);

        if (tag == 0xFFFE && body.length >= 26) {
            tag = int16(body, 24);
        }

        header.floating = tag == 3;

        if (tag != 1 && tag != 3) {
            throw new RuntimeException("nur unkomprimiertes WAV (PCM oder Gleitkomma) wird unterstuetzt");
        }
        if (header.channels < 1) {
            throw new RuntimeException("keine Kanaele");
        }
        if (header.rate < 1) {
            throw new RuntimeException("Abtastrate fehlt");
        }
        if (header.floating ? header.bits != 32 : header.bits != 8 && header.bits != 16 && header.bits != 24 && header.bits != 32) {
            throw new RuntimeException(header.bits + " bit wird nicht unterstuetzt (8, 16, 24, 32)");
        }
        return header;
    }

    static float sample(byte[] data, int at, Header header) {
        switch (header.bits) {
            case 8:
                return ((data[at] & 0xFF) - 128) / 128.0f;
            case 16:
                return (short) ((data[at] & 0xFF) | (data[at + 1] << 8)) / 32768.0f;
            case 24:
                return ((data[at] & 0xFF) | ((data[at + 1] & 0xFF) << 8) | (data[at + 2] << 16)) / 8388608.0f;
            default:
                int bits = int32(data, at);
                return header.floating ? Float.intBitsToFloat(bits) : bits / 2147483648.0f;
        }
    }

    static float[] resample(float[] mono, int frames, int rate, int wantedRate) {
        if (rate == wantedRate) {
            return frames == mono.length ? mono : Arrays.copyOf(mono, frames);
        }

        int wanted = (int) ((long) frames * wantedRate / rate);
        float[] samples = new float[Math.max(wanted, 1)];

        for (int i = 0; i < samples.length; i++) {
            double source = (double) i * rate / wantedRate;
            int index = (int) source;
            float blend = (float) (source - index);
            float a = mono[Math.min(index, frames - 1)];
            float b = mono[Math.min(index + 1, frames - 1)];
            samples[i] = a + (b - a) * blend;
        }
        return samples;
    }

    static boolean fill(InputStream in, byte[] target) throws IOException {
        int done = 0;

        while (done < target.length) {
            int read = in.read(target, done, target.length - done);

            if (read < 0) {
                return false;
            }
            done += read;
        }
        return true;
    }

    private static void skip(InputStream in, long count) throws IOException {
        while (count > 0) {
            long skipped = in.skip(count);

            if (skipped <= 0) {
                if (in.read() < 0) {
                    return;
                }
                skipped = 1;
            }
            count -= skipped;
        }
    }

    private static int int16(byte[] b, int at) {
        return (b[at] & 0xFF) | ((b[at + 1] & 0xFF) << 8);
    }

    private static int int32(byte[] b, int at) {
        return (b[at] & 0xFF) | ((b[at + 1] & 0xFF) << 8) | ((b[at + 2] & 0xFF) << 16) | (b[at + 3] << 24);
    }
}
