package com.example.audio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class Wav {
    public static byte[] encode(Sound sound, int rate) {
        int frames = sound.samples.length;
        int dataSize = frames * 2;

        ByteBuffer out = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);

        out.putInt(0x46464952).putInt(36 + dataSize).putInt(0x45564157);
        out.putInt(0x20746D66).putInt(16).putShort((short) 1).putShort((short) 1);
        out.putInt(rate).putInt(rate * 2).putShort((short) 2).putShort((short) 16);
        out.putInt(0x61746164).putInt(dataSize);

        for (float sample : sound.samples) {
            float clamped = Math.min(1.0f, Math.max(-1.0f, sample));
            out.putShort((short) (clamped * 32767.0f));
        }

        return out.array();
    }

    public static Sound read(InputStream in, int wantedRate) {
        try {
            byte[] bytes = in.readAllBytes();
            return decode(bytes, wantedRate);
        } catch (IOException failure) {
            throw new RuntimeException("WAV nicht lesbar", failure);
        }
    }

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

            if (size < 0 || body + size > bytes.length) {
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
