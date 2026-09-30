package com.example.engine.voice;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

public final class Microphone {
    private static final int[] RATES = { 16000, 48000, 32000, 44100 };

    private final float[] ring = new float[SpeechCodec.RATE * 2];
    private volatile long written;
    private long taken;
    private volatile boolean running;
    private volatile String problem = "";
    private TargetDataLine line;
    private Thread thread;
    private int rate;

    public boolean start() {
        if (running) {
            return true;
        }

        for (int wanted : RATES) {
            AudioFormat format = new AudioFormat(wanted, 16, 1, true, false);

            try {
                TargetDataLine found = (TargetDataLine) AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, format));
                found.open(format, wanted / 10 * 2);
                found.start();
                line = found;
                rate = wanted;
                break;
            } catch (LineUnavailableException | IllegalArgumentException | SecurityException unsupported) {
                problem = "kein Mikrofon gefunden";
            }
        }

        if (line == null) {
            if (problem.isEmpty()) {
                problem = "kein Mikrofon gefunden";
            }
            return false;
        }

        problem = "";
        running = true;
        taken = written;
        thread = new Thread(this::capture, "Mikrofon");
        thread.setDaemon(true);
        thread.start();
        return true;
    }

    public void stop() {
        running = false;

        if (thread != null) {
            try {
                thread.join(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    public boolean running() {
        return running;
    }

    public String problem() {
        return problem;
    }

    public int deviceRate() {
        return rate;
    }

    public int available() {
        return (int) Math.min(written - taken, ring.length);
    }

    public boolean take(float[] target, int offset, int count) {
        long now = written;

        if (now - taken > ring.length - count) {
            taken = now - count * 2L;
        }
        if (now - taken < count) {
            return false;
        }

        for (int i = 0; i < count; i++) {
            target[offset + i] = ring[(int) ((taken + i) % ring.length)];
        }
        taken += count;
        return true;
    }

    public void feed(float[] samples, int offset, int count) {
        long at = written;

        for (int i = 0; i < count; i++) {
            ring[(int) ((at + i) % ring.length)] = samples[offset + i];
        }
        written = at + count;
    }

    private void capture() {
        byte[] bytes = new byte[rate / 50 * 2];
        float[] input = new float[rate / 50];
        float[] output = new float[SpeechCodec.RATE / 50 + 4];
        Resampler resampler = new Resampler(rate, SpeechCodec.RATE);

        while (running) {
            int read = line.read(bytes, 0, bytes.length);

            if (read <= 0) {
                continue;
            }

            int count = read / 2;

            for (int i = 0; i < count; i++) {
                input[i] = (short) ((bytes[i * 2] & 0xFF) | (bytes[i * 2 + 1] << 8)) / 32768.0f;
            }

            if (rate == SpeechCodec.RATE) {
                feed(input, 0, count);
            } else {
                int made = resampler.process(input, count, output);
                feed(output, 0, made);
            }
        }
    }

    static final class Resampler {
        private final double ratio;
        private final float[] taps;
        private final float[] history;
        private int at;
        private double position;
        private float before;

        Resampler(int from, int to) {
            ratio = (double) from / to;
            int length = 31;
            taps = new float[length];
            double cutoff = 0.45 / ratio;
            double sum = 0.0;

            for (int i = 0; i < length; i++) {
                double n = i - (length - 1) / 2.0;
                double sinc = n == 0 ? 2 * cutoff : Math.sin(2 * Math.PI * cutoff * n) / (Math.PI * n);
                double window = 0.54 - 0.46 * Math.cos(2 * Math.PI * i / (length - 1));
                taps[i] = (float) (sinc * window);
                sum += taps[i];
            }
            for (int i = 0; i < length; i++) {
                taps[i] /= (float) sum;
            }
            history = new float[length];
        }

        int process(float[] input, int count, float[] output) {
            int made = 0;

            for (int i = 0; i < count; i++) {
                history[at] = input[i];
                at = (at + 1) % history.length;

                float now = 0.0f;

                for (int k = 0; k < taps.length; k++) {
                    now += taps[k] * history[(at + k) % history.length];
                }

                while (position < 1.0 && made < output.length) {
                    output[made++] = before + (now - before) * (float) position;
                    position += ratio;
                }
                position -= 1.0;
                before = now;
            }
            return made;
        }
    }
}
