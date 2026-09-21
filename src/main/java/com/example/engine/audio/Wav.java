package com.example.engine.audio;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class Wav {
    public static Sound decode(byte[] bytes, int wantedRate) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);

        if (bytes.length < 12 || buffer.getInt(0) != 0x46464952 || buffer.getInt(8) != 0x45564157) {
            throw new RuntimeException("keine RIFF/WAVE-Datei");
        }

        int channels = 0;
        int rate = 0;
        int bits = 0;
        int at = 12;

        while (at + 8 <= bytes.length) {
            int id = buffer.getInt(at);
            int size = buffer.getInt(at + 4);
            int body = at + 8;

            if (size < 0 || size > bytes.length - body) {
                size = bytes.length - body;
            }

            if (id == 0x20746D66) {
                if (size < 16) {
                    throw new RuntimeException("fmt-Block ist zu kurz");
                }

                channels = buffer.getShort(body + 2);
                rate = buffer.getInt(body + 4);
                bits = buffer.getShort(body + 14);
            } else if (id == 0x61746164) {
                if (bits != 16 || channels < 1) {
                    throw new RuntimeException("nur PCM 16 bit wird unterstuetzt");
                }
                if (rate < 1) {
                    throw new RuntimeException("Abtastrate fehlt");
                }
                if (size < 2 * channels) {
                    throw new RuntimeException("data-Block ist leer");
                }
                return resample(buffer, body, size, channels, rate, wantedRate);
            }

            at = body + size + (size & 1);
        }

        throw new RuntimeException("kein data-Block gefunden");
    }

    private static Sound resample(ByteBuffer buffer, int at, int size,
                                  int channels, int rate, int wantedRate) {
        int frames = size / (2 * channels);
        float[] mono = new float[frames];

        for (int i = 0; i < frames; i++) {
            int sum = 0;

            for (int c = 0; c < channels; c++) {
                sum += buffer.getShort(at + (i * channels + c) * 2);
            }
            mono[i] = sum / (float) channels / 32768.0f;
        }

        if (rate == wantedRate) {
            return new Sound(mono);
        }

        int wanted = (int) ((long) frames * wantedRate / rate);
        float[] samples = new float[Math.max(wanted, 1)];

        for (int i = 0; i < samples.length; i++) {
            float source = (float) i * rate / wantedRate;
            int index = (int) source;
            float blend = source - index;

            float a = mono[Math.min(index, frames - 1)];
            float b = mono[Math.min(index + 1, frames - 1)];

            samples[i] = a + (b - a) * blend;
        }

        return new Sound(samples);
    }
}
