package com.example.engine.sky;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Bus;
import com.example.engine.audio.Sound;
import com.example.engine.audio.Voice;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;

public final class Weather {
    public enum Kind {
        CLEAR(0.04f, 0.0f, 0.0f, 0.6f),
        FAIR(0.32f, 0.0f, 0.0f, 1.0f),
        CLOUDY(0.6f, 0.3f, 0.0f, 1.3f),
        OVERCAST(0.88f, 0.8f, 0.0f, 1.5f),
        RAIN(1.0f, 0.95f, 0.7f, 1.8f),
        STORM(1.0f, 1.0f, 1.0f, 3.0f);

        public final float clouds;
        public final float overcast;
        public final float rain;
        public final float wind;

        Kind(float clouds, float overcast, float rain, float wind) {
            this.clouds = clouds;
            this.overcast = overcast;
            this.rain = rain;
            this.wind = wind;
        }

        public String key() {
            return "wetter." + name().toLowerCase(Locale.ROOT);
        }

        public static Kind named(String word) {
            return switch (word.toLowerCase(Locale.ROOT)) {
                case "klar", "clear", "sonne", "sunny" -> CLEAR;
                case "heiter", "fair" -> FAIR;
                case "wolkig", "cloudy" -> CLOUDY;
                case "bedeckt", "overcast", "grau" -> OVERCAST;
                case "regen", "rain" -> RAIN;
                case "gewitter", "storm", "sturm" -> STORM;
                default -> null;
            };
        }
    }

    private static final Kind[][] NEXT = {
            { Kind.FAIR, Kind.FAIR, Kind.CLOUDY },
            { Kind.CLEAR, Kind.CLOUDY, Kind.CLOUDY },
            { Kind.FAIR, Kind.OVERCAST, Kind.RAIN },
            { Kind.CLOUDY, Kind.RAIN, Kind.RAIN },
            { Kind.OVERCAST, Kind.CLOUDY, Kind.STORM },
            { Kind.RAIN, Kind.RAIN, Kind.OVERCAST } };

    private final Random random = new Random(11L);
    private final List<float[]> thunder = new ArrayList<>();
    private final List<float[]> heard = new ArrayList<>();

    public float change = 40.0f;
    public float cycle;

    private Kind kind;
    private float clouds;
    private float overcast;
    private float rain;
    private float windScale = 1.0f;
    private Vertex baseWind;
    private float baseFog;
    private boolean started;
    private float untilChange;
    private float untilFlash = 4.0f;
    private float flashAge = 10.0f;
    private float flashStrength;
    private float clock;

    private Voice rainVoice;
    private Sound rainSound;
    private boolean soundsLoaded;

    public Weather(Kind kind) {
        this.kind = kind;
        clouds = kind.clouds;
        overcast = kind.overcast;
        rain = kind.rain;
        windScale = kind.wind;
    }

    public Kind kind() {
        return kind;
    }

    public void set(Kind next) {
        kind = next;
        untilChange = cycle * 60.0f;
    }

    public void now(Kind next) {
        set(next);
        clouds = next.clouds;
        overcast = next.overcast;
        rain = next.rain;
        windScale = next.wind;
    }

    public float rain() {
        return rain;
    }

    public float overcast() {
        return overcast;
    }

    public boolean settled() {
        return clouds == kind.clouds && overcast == kind.overcast && rain == kind.rain;
    }

    public void update(Scene scene, float dt) {
        if (!started) {
            baseWind = scene.wind;
            baseFog = scene.fog;
            untilChange = cycle * 60.0f;
            started = true;
        }

        clock += dt;
        float step = change <= 0.0f ? 1.0f : dt / change;
        clouds = toward(clouds, kind.clouds, step);
        overcast = toward(overcast, kind.overcast, step * (kind.overcast > overcast ? 1.0f : 1.3f));
        rain = toward(rain, kind.rain, step * (kind.rain > rain ? 0.8f : 1.6f));
        windScale = toward(windScale, kind.wind, step * 2.0f);

        scene.clouds = clouds;
        scene.overcast = overcast;
        scene.rain = rain;

        if (rain > 0.05f) {
            scene.wetness = Math.min(1.0f, scene.wetness + dt * rain / 45.0f);
        } else {
            float sun = Math.max(scene.sunDirection.y, 0.0f) * (1.0f - overcast);
            scene.wetness = Math.max(0.0f, scene.wetness - dt * (0.001f + sun * 0.003f));
        }

        float gust = 1.0f + (windScale - 1.0f) * 0.35f * (float) (Math.sin(clock * 0.9) * Math.sin(clock * 0.37 + 1.3));
        scene.wind = baseWind.mul(windScale * gust);
        scene.fog = baseFog + rain * 0.0025f + overcast * 0.0006f;

        lightning(scene, dt);
        automatic(dt);
    }

    private void lightning(Scene scene, float dt) {
        flashAge += dt;

        if (kind == Kind.STORM && rain > 0.6f) {
            untilFlash -= dt;

            if (untilFlash <= 0.0f) {
                float distance = 250.0f + random.nextFloat() * random.nextFloat() * 4000.0f;
                flashAge = 0.0f;
                flashStrength = Math.min(1.0f, 900.0f / distance) * 0.8f + 0.2f;
                thunder.add(new float[] { distance / 343.0f, distance < 1100.0f ? 1.0f : 0.0f,
                        Math.min(1.0f, 700.0f / distance) * 0.7f + 0.3f });
                untilFlash = 5.0f + random.nextFloat() * 16.0f;
            }
        }

        float flash = 0.0f;

        if (flashAge < 0.6f) {
            float t = flashAge;
            flash = pulse(t, 0.0f, 0.07f) + 0.35f * pulse(t, 0.1f, 0.05f) + 0.8f * pulse(t, 0.18f, 0.09f)
                    + 0.25f * pulse(t, 0.34f, 0.2f);
        }
        scene.lightning = flash * flashStrength;

        for (int i = thunder.size() - 1; i >= 0; i--) {
            float[] clap = thunder.get(i);
            clap[0] -= dt;

            if (clap[0] <= 0.0f) {
                heard.add(clap);
                thunder.remove(i);
            }
        }
    }

    private static float pulse(float t, float start, float length) {
        if (t < start || t > start + length) {
            return 0.0f;
        }
        float x = (t - start) / length;
        return (1.0f - x) * (1.0f - x);
    }

    private void automatic(float dt) {
        if (cycle <= 0.0f) {
            return;
        }

        untilChange -= dt;

        if (untilChange <= 0.0f) {
            Kind[] options = NEXT[kind.ordinal()];
            set(options[random.nextInt(options.length)]);
            untilChange = cycle * 60.0f * (0.6f + random.nextFloat() * 0.8f);
        }
    }

    public void sound(Audio audio) {
        if (!soundsLoaded) {
            rainSound = audio.load("/sounds/regen.wav");
            soundsLoaded = true;
        }

        float loud = Math.min(1.0f, rain * 1.15f) * 0.75f;

        if (rainVoice == null && loud > 0.01f && rainSound != null) {
            rainVoice = audio.start(audio.voice(rainSound, Bus.AMBIENCE, loud, true));
        }
        if (rainVoice != null) {
            rainVoice.volume(loud);
        }

        for (float[] clap : heard) {
            Sound sound = audio.load(clap[1] > 0.5f ? "/sounds/donner_nah.wav" : "/sounds/donner_fern.wav");

            if (sound != null) {
                audio.start(audio.voice(sound, Bus.AMBIENCE, clap[2], false));
            }
        }
        heard.clear();
    }

    public void silence() {
        if (rainVoice != null) {
            rainVoice.stop(1.0f);
            rainVoice = null;
        }
        heard.clear();
        thunder.clear();
    }

    private static float toward(float value, float target, float step) {
        if (value < target) {
            return Math.min(value + step, target);
        }
        return Math.max(value - step, target);
    }
}
