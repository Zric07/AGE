package com.example.engine.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;

import com.example.engine.assets.Resources;

public final class Music {
    static final int RING = 1 << 16;
    private static final int CHUNK = 4096;

    static final class Stream {
        final float[] ring = new float[RING * 2];
        volatile long written;
        volatile long consumed;
        volatile boolean ended;
        volatile boolean done;
        InputStream in;
        Wav.Header header;
        byte[] frame;
        double position;
        float fade;
        float step;
    }

    public final String resource;
    private final Audio audio;

    volatile float volume = 0.6f;
    volatile boolean loop = true;
    volatile float fadeTarget;
    volatile float fadeSeconds = 1.0f;
    volatile Stream stream;

    Music(Audio audio, String resource) {
        this.audio = audio;
        this.resource = resource;
    }

    public Music volume(float value) {
        volume = Math.min(Math.max(value, 0.0f), 1.0f);
        return this;
    }

    public Music loop(boolean value) {
        loop = value;
        return this;
    }

    public boolean start() {
        return start(1.0f);
    }

    public boolean start(float fade) {
        Stream current = stream;

        if (current != null && !current.done) {
            fadeSeconds = Math.max(fade, 0.01f);
            fadeTarget = 1.0f;
            return true;
        }

        Stream next = new Stream();

        try {
            open(next);
        } catch (RuntimeException | IOException failure) {
            System.err.println("Musik nicht abspielbar: " + resource + " (" + failure.getMessage() + ")");
            return false;
        }

        next.step = (float) next.header.rate / Audio.RATE;
        fill(next, RING / 4);
        fadeSeconds = Math.max(fade, 0.01f);
        fadeTarget = 1.0f;
        next.fade = fade <= 0.01f ? 1.0f : 0.0f;
        stream = next;
        audio.attach(this);
        return true;
    }

    public void stop() {
        stop(1.0f);
    }

    public void stop(float fade) {
        fadeSeconds = Math.max(fade, 0.01f);
        fadeTarget = 0.0f;
    }

    public boolean playing() {
        Stream current = stream;
        return current != null && !current.done;
    }

    public float position() {
        Stream current = stream;
        return current == null ? 0.0f : (float) (current.position / Math.max(current.header.rate, 1));
    }

    void feed() {
        Stream current = stream;

        if (current == null) {
            return;
        }

        if (current.done) {
            close(current);
            return;
        }

        fill(current, RING);
    }

    private void fill(Stream s, int wanted) {
        if (s.ended || s.in == null) {
            return;
        }

        float[] ring = s.ring;
        Wav.Header h = s.header;
        int budget = Math.min(wanted, CHUNK * 8);
        long written = s.written;
        int reopened = 0;

        try {
            while (budget > 0 && written - s.consumed < RING - 2) {
                if (!Wav.fill(s.in, s.frame)) {
                    if (loop && reopened++ == 0) {
                        close(s);
                        open(s);
                        continue;
                    }
                    s.written = written;
                    s.ended = true;
                    close(s);
                    return;
                }

                float left = Wav.sample(s.frame, 0, h);
                float right = h.channels > 1 ? Wav.sample(s.frame, h.bits / 8, h) : left;
                int at = (int) (written & (RING - 1)) * 2;
                ring[at] = left;
                ring[at + 1] = right;
                written++;
                budget--;
                reopened = 0;

                if ((budget & 1023) == 0) {
                    s.written = written;
                }
            }
            s.written = written;
        } catch (IOException | RuntimeException failure) {
            System.err.println("Musik bricht ab: " + resource + " (" + failure.getMessage() + ")");
            s.written = written;
            s.ended = true;
            close(s);
        }
    }

    private void open(Stream s) throws IOException {
        InputStream raw = Resources.open(resource);

        if (raw == null) {
            throw new IOException("nicht gefunden");
        }

        InputStream in = new BufferedInputStream(raw, 65536);
        Wav.Header header = Wav.header(in);

        if (s.header != null && header.rate != s.header.rate) {
            in.close();
            throw new IOException("Abtastrate wechselt");
        }

        s.in = in;
        s.header = header;
        s.frame = new byte[header.frameBytes()];
    }

    private static void close(Stream s) {
        if (s.in != null) {
            try {
                s.in.close();
            } catch (IOException ignored) {
            }
            s.in = null;
        }
    }

    int mix(float[] target, int frames, float gain) {
        Stream s = stream;

        if (s == null || s.done) {
            return 0;
        }

        float[] ring = s.ring;
        float fadeStep = 1.0f / (fadeSeconds * Audio.RATE);
        float target1 = fadeTarget;
        float level = volume * gain;
        double position = s.position;
        long written = s.written;
        int mixed = 0;

        for (int i = 0; i < frames; i++) {
            long index = (long) position;

            if (index + 1 >= written) {
                if (s.ended) {
                    s.done = true;
                }
                break;
            }

            float blend = (float) (position - index);
            int a = (int) (index & (RING - 1)) * 2;
            int b = (int) ((index + 1) & (RING - 1)) * 2;
            float left = ring[a] + (ring[b] - ring[a]) * blend;
            float right = ring[a + 1] + (ring[b + 1] - ring[a + 1]) * blend;

            if (s.fade < target1) {
                s.fade = Math.min(s.fade + fadeStep, target1);
            } else if (s.fade > target1) {
                s.fade = Math.max(s.fade - fadeStep, target1);
            }

            float g = level * s.fade * s.fade;
            target[i * 2] += left * g;
            target[i * 2 + 1] += right * g;
            position += s.step;
            mixed++;
        }

        s.position = position;
        s.consumed = (long) position;

        if (target1 == 0.0f && s.fade == 0.0f) {
            s.done = true;
        }
        return mixed;
    }
}
