package com.example.engine.audio;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;

public class Music {
    private static final int BLOCK = 8192;

    private final String resource;

    private Thread thread;
    private volatile boolean running;
    private volatile float volume = 0.6f;
    private volatile boolean loop = true;

    public Music(String resource) {
        this.resource = resource;
    }

    public Music volume(float volume) {
        this.volume = Math.min(Math.max(volume, 0.0f), 1.0f);
        return this;
    }

    public Music loop(boolean loop) {
        this.loop = loop;
        return this;
    }

    public boolean start() {
        if (running) {
            return true;
        }

        if (Music.class.getResource(resource) == null) {
            System.err.println("Musik nicht gefunden: " + resource);
            return false;
        }

        running = true;
        thread = new Thread(this::stream, "Musik");
        thread.setDaemon(true);
        thread.start();

        return true;
    }

    public void stop() {
        running = false;

        if (thread != null) {
            try {
                thread.join(1000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            thread = null;
        }
    }

    private void stream() {
        do {
            playOnce();
        } while (running && loop);

        running = false;
    }

    private void playOnce() {
        SourceDataLine line = null;

        try (InputStream raw = new BufferedInputStream(Music.class.getResourceAsStream(resource));
             AudioInputStream in = AudioSystem.getAudioInputStream(raw)) {

            AudioFormat format = in.getFormat();

            line = AudioSystem.getSourceDataLine(format);
            line.open(format, BLOCK * 4);
            line.start();

            byte[] block = new byte[BLOCK];
            int read;

            while (running && (read = in.read(block)) > 0) {
                scale(block, read, format);
                line.write(block, 0, read);
            }

            if (running) {
                line.drain();
            }
        } catch (IOException | UnsupportedAudioFileException | LineUnavailableException
                 | IllegalArgumentException | NullPointerException failure) {
            System.err.println("Musik nicht abspielbar: " + resource + " (" + failure.getMessage() + ")");
            running = false;
        } finally {
            if (line != null) {
                line.stop();
                line.flush();
                line.close();
            }
        }
    }

    private void scale(byte[] block, int length, AudioFormat format) {
        if (format.getSampleSizeInBits() != 16 || volume >= 0.999f) {
            return;
        }

        boolean big = format.isBigEndian();

        for (int i = 0; i + 1 < length; i += 2) {
            int low = big ? block[i + 1] & 0xFF : block[i] & 0xFF;
            int high = big ? block[i] : block[i + 1];
            int sample = (short) ((high << 8) | low);

            sample = (int) (sample * volume);

            if (big) {
                block[i] = (byte) (sample >> 8);
                block[i + 1] = (byte) sample;
            } else {
                block[i] = (byte) sample;
                block[i + 1] = (byte) (sample >> 8);
            }
        }
    }
}
