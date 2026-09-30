package com.example.engine.audio;

import java.util.Arrays;

public final class Stream extends Sound {
    public final int rate;
    public int minLead;
    public int targetLead;
    public int maxLead;

    private final int size;
    private volatile long read;
    private long written;
    private int gaps;
    private int dropped;

    public Stream(int rate, float seconds) {
        super(new float[Math.max(1024, (int) (rate * seconds))]);
        this.rate = rate;
        this.size = samples.length;
        minLead = rate / 100;
        targetLead = rate / 25;
        maxLead = Math.min(size / 2, rate / 4);
    }

    public float pitch() {
        return (float) rate / Audio.RATE;
    }

    public long buffered() {
        return Math.max(0L, written - read);
    }

    public int gaps() {
        return gaps;
    }

    public int dropped() {
        return dropped;
    }

    public void write(float[] pcm, int offset, int count) {
        long now = read;

        if (written < now + minLead) {
            if (written > 0) {
                gaps++;
            }
            written = now + targetLead;
        }
        if (written + count > now + maxLead) {
            dropped += count;
            return;
        }

        int at = (int) (written % size);
        int first = Math.min(count, size - at);
        System.arraycopy(pcm, offset, samples, at, first);

        if (first < count) {
            System.arraycopy(pcm, offset + first, samples, 0, count - first);
        }
        written += count;
    }

    public void clear() {
        Arrays.fill(samples, 0.0f);
        written = read;
    }

    void consumed(double from, double to) {
        int a = (int) from;
        int b = (int) to;

        if (b < a) {
            b += size;
        }
        if (b == a) {
            return;
        }

        for (int i = a; i < b; i++) {
            samples[i % size] = 0.0f;
        }
        read += b - a;
    }
}
