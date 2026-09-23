package com.example.engine.audio;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.example.engine.math.Vertex;

public final class SoundEvent {
    private final Sound[] variants;
    private final List<Voice> alive = new ArrayList<>();
    private final Random random = new Random();

    private Bus bus = Bus.EFFECTS;
    private float lowVolume = 1.0f;
    private float highVolume = 1.0f;
    private float lowPitch = 1.0f;
    private float highPitch = 1.0f;
    private float near = 1.0f;
    private float far = 40.0f;
    private int limit = 8;
    private int priority;
    private float cooldown;
    private long lastPlayed;
    private int last = -1;

    public SoundEvent(Sound... variants) {
        List<Sound> usable = new ArrayList<>();

        for (Sound sound : variants) {
            if (sound != null && sound.samples.length > 0) {
                usable.add(sound);
            }
        }
        this.variants = usable.toArray(new Sound[0]);
    }

    public SoundEvent bus(Bus value) {
        bus = value;
        return this;
    }

    public SoundEvent volume(float low, float high) {
        lowVolume = low;
        highVolume = Math.max(low, high);
        return this;
    }

    public SoundEvent pitch(float low, float high) {
        lowPitch = low;
        highPitch = Math.max(low, high);
        return this;
    }

    public SoundEvent range(float near, float far) {
        this.near = near;
        this.far = far;
        return this;
    }

    public SoundEvent limit(int instances) {
        limit = Math.max(instances, 1);
        return this;
    }

    public SoundEvent priority(int value) {
        priority = value;
        return this;
    }

    public SoundEvent cooldown(float seconds) {
        cooldown = Math.max(seconds, 0.0f);
        return this;
    }

    public SoundEvent seed(long value) {
        random.setSeed(value);
        return this;
    }

    public int variants() {
        return variants.length;
    }

    public Voice play(Audio audio) {
        return play(audio, null, 1.0f);
    }

    public Voice play(Audio audio, float volume) {
        return play(audio, null, volume);
    }

    public Voice playAt(Audio audio, Vertex where) {
        return play(audio, where, 1.0f);
    }

    public Voice playAt(Audio audio, Vertex where, float volume) {
        return play(audio, where, volume);
    }

    private Voice play(Audio audio, Vertex where, float volume) {
        if (variants.length == 0) {
            return null;
        }

        long now = System.nanoTime();

        if (cooldown > 0.0f && lastPlayed != 0L && (now - lastPlayed) / 1.0e9f < cooldown) {
            return null;
        }

        alive.removeIf(voice -> !voice.playing());

        if (alive.size() >= limit) {
            alive.remove(0).stop(0.05f);
        }

        int pick = random.nextInt(variants.length);

        if (variants.length > 1 && pick == last) {
            pick = (pick + 1 + random.nextInt(variants.length - 1)) % variants.length;
        }
        last = pick;
        lastPlayed = now;

        float gain = volume * (lowVolume + (highVolume - lowVolume) * random.nextFloat());
        float tune = lowPitch + (highPitch - lowPitch) * random.nextFloat();
        Voice voice = audio.voice(variants[pick], bus, gain, false).pitch(tune).range(near, far).priority(priority);

        if (where != null) {
            voice.at(where);
        }

        audio.start(voice);
        alive.add(voice);
        return voice;
    }
}
