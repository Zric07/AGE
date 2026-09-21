package com.example.engine.audio;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

import com.example.engine.math.Vertex;

public class Audio {
    public static final int RATE = 44100;

    private static final int BLOCK = 1024;
    private static final int MAX_VOICES = 32;
    private static final float FALLOFF = 6.0f;
    private static final Vertex UP = new Vertex(0, 1, 0);

    private static final class Voice {
        Sound sound;
        float volume;
        boolean loop;
        Vertex position;
        int at;
        boolean done;
    }

    private final List<Voice> voices = new ArrayList<>();

    private SourceDataLine line;
    private Thread thread;
    private volatile boolean running;

    private volatile Vertex listener = new Vertex(0, 0, 0);
    private volatile Vertex forward = new Vertex(0, 0, -1);

    public boolean start() {
        if (running) {
            return true;
        }

        try {
            AudioFormat format = new AudioFormat(RATE, 16, 2, true, false);

            line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK * 8);
            line.start();
        } catch (LineUnavailableException | IllegalArgumentException failure) {
            System.err.println("Kein Tonausgang: " + failure.getMessage());
            line = null;
            return false;
        }

        SourceDataLine output = line;

        running = true;
        thread = new Thread(() -> pump(output), "Ton");
        thread.setDaemon(true);
        thread.start();

        return true;
    }

    public Sound load(String resource) {
        try (InputStream in = Audio.class.getResourceAsStream(resource)) {
            if (in == null) {
                System.err.println("Klang nicht gefunden: " + resource);
                return null;
            }
            return Wav.decode(in.readAllBytes(), RATE);
        } catch (Exception failure) {
            System.err.println("Klang nicht lesbar: " + resource + " (" + failure.getMessage() + ")");
            return null;
        }
    }

    public void play(Sound sound, float volume) {
        add(sound, volume, false, null);
    }

    public void playAt(Sound sound, Vertex position, float volume) {
        add(sound, volume, false, position);
    }

    public void loop(Sound sound, float volume) {
        add(sound, volume, true, null);
    }

    public void stopAll() {
        synchronized (voices) {
            voices.clear();
        }
    }

    public int playing() {
        synchronized (voices) {
            return voices.size();
        }
    }

    public void listener(Vertex position, Vertex direction) {
        listener = new Vertex(position.x, position.y, position.z);
        forward = new Vertex(direction.x, direction.y, direction.z);
    }

    public void stop() {
        running = false;

        if (thread != null) {
            try {
                thread.join(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }

        if (line != null) {
            line.stop();
            line.close();
            line = null;
        }
    }

    public void fill(float[] target) {
        Arrays.fill(target, 0.0f);

        synchronized (voices) {
            for (Voice voice : voices) {
                render(voice, target);
            }
            voices.removeIf(voice -> voice.done);
        }
    }

    private void render(Voice voice, float[] target) {
        float left = voice.volume;
        float right = voice.volume;

        if (voice.position != null) {
            Vertex toSource = voice.position.subtract(listener);
            float distance = toSource.length();
            float gain = 1.0f / (1.0f + distance * distance / FALLOFF);

            Vertex side = forward.cross(UP).normalize();
            float pan = distance > 0.001f ? side.dot(toSource.mul(1.0f / distance)) : 0.0f;

            left = voice.volume * gain * (1.0f - pan);
            right = voice.volume * gain * (1.0f + pan);
        }

        for (int i = 0; i < target.length / 2; i++) {
            if (voice.at >= voice.sound.samples.length) {
                if (!voice.loop) {
                    voice.done = true;
                    return;
                }
                voice.at = 0;
            }

            float sample = voice.sound.samples[voice.at++];

            target[i * 2] += sample * left;
            target[i * 2 + 1] += sample * right;
        }
    }

    private void add(Sound sound, float volume, boolean loop, Vertex position) {
        if (sound == null || sound.samples.length == 0) {
            return;
        }

        Voice voice = new Voice();

        voice.sound = sound;
        voice.volume = volume;
        voice.loop = loop;
        voice.position = position;

        synchronized (voices) {
            if (voices.size() >= MAX_VOICES) {
                voices.remove(0);
            }
            voices.add(voice);
        }
    }

    private void pump(SourceDataLine output) {
        float[] mix = new float[BLOCK * 2];
        byte[] bytes = new byte[BLOCK * 4];

        while (running) {
            fill(mix);

            for (int i = 0; i < mix.length; i++) {
                float value = Math.max(-1.0f, Math.min(1.0f, mix[i]));
                int sample = (int) (value * 32767.0f);

                bytes[i * 2] = (byte) sample;
                bytes[i * 2 + 1] = (byte) (sample >> 8);
            }

            output.write(bytes, 0, bytes.length);
        }
    }
}
