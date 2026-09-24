package com.example.engine.model;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.example.engine.audio.Audio;
import com.example.engine.audio.Voice;

public final class Face {
    private static final String[][] VISEMES = {
        { "a", "aa", "viseme_aa", "mund_auf", "jawopen", "mouthopen", "open" },
        { "o", "oh", "viseme_o", "viseme_u", "ou", "u" },
        { "e", "ee", "viseme_e", "viseme_i", "ih", "i" },
        { "m", "mm", "viseme_pp", "pp", "b" }
    };
    private static final String[] BLINK = { "blinzeln", "blink", "eyeblink", "eyesclosed", "eyes_closed", "augen_zu" };

    private final Actor actor;
    private final Map<String, int[]> places = new HashMap<>();
    private final Map<String, float[]> wanted = new HashMap<>();
    private final int[][] visemes = new int[4][];
    private final float[] mouth = new float[4];
    private final int[] blink;
    private final Random random = new Random(11);

    public boolean blinking = true;
    public float blinkEvery = 3.5f;
    public float fadeSpeed = 6.0f;

    private float untilBlink = 1.5f;
    private float blinkTime = -1.0f;
    private Voice voice;
    private LipSync track;
    private float level = -1.0f;

    Face(Actor actor) {
        this.actor = actor;
        Model model = actor.model;

        for (int g = 0; g < model.morphNames.size(); g++) {
            String[] names = model.morphNames.get(g);

            for (int i = 0; i < names.length; i++) {
                places.putIfAbsent(names[i].toLowerCase(Locale.ROOT), new int[] { g, i });
            }
        }
        for (int v = 0; v < 4; v++) {
            visemes[v] = find(VISEMES[v]);
        }
        blink = find(BLINK);
    }

    private int[] find(String[] names) {
        for (String name : names) {
            int[] place = places.get(name);

            if (place != null) {
                return place;
            }
        }
        return null;
    }

    public List<String> shapes() {
        List<String> list = new ArrayList<>();

        for (String[] names : actor.model.morphNames) {
            for (String name : names) {
                list.add(name);
            }
        }
        return list;
    }

    public boolean has(String shape) {
        return places.containsKey(shape.toLowerCase(Locale.ROOT));
    }

    public Face set(String shape, float weight) {
        int[] place = places.get(shape.toLowerCase(Locale.ROOT));

        if (place == null) {
            System.err.println("Gesichtsform '" + shape + "' gibt es nicht - vorhanden: " + shapes());
            return this;
        }
        float[] state = wanted.computeIfAbsent(shape.toLowerCase(Locale.ROOT), k -> new float[2]);
        state[0] = weight;
        return this;
    }

    public Face now(String shape, float weight) {
        set(shape, weight);
        float[] state = wanted.get(shape.toLowerCase(Locale.ROOT));

        if (state != null) {
            state[1] = weight;
        }
        return this;
    }

    public Face clear() {
        for (float[] state : wanted.values()) {
            state[0] = 0.0f;
        }
        return this;
    }

    public Face speak(Voice voice) {
        this.voice = voice;
        this.track = voice == null ? null : LipSync.of(voice.sound, Audio.RATE);
        this.level = -1.0f;
        return this;
    }

    public Face speak(float loudness) {
        voice = null;
        track = null;
        level = Math.max(0.0f, Math.min(loudness, 1.0f));
        return this;
    }

    public Face quiet() {
        voice = null;
        track = null;
        level = -1.0f;
        return this;
    }

    public boolean speaking() {
        return voice != null && voice.playing() || level > 0.0f;
    }

    void apply(float dt, float[][] weights) {
        float blend = 1.0f - (float) Math.exp(-dt * fadeSpeed);

        for (Map.Entry<String, float[]> entry : wanted.entrySet()) {
            float[] state = entry.getValue();
            state[1] += (state[0] - state[1]) * blend;
            int[] place = places.get(entry.getKey());
            weights[place[0]][place[1]] = Math.max(weights[place[0]][place[1]], state[1]);
        }

        lips(dt, weights);

        if (blink != null && blinking) {
            weights[blink[0]][blink[1]] = Math.max(weights[blink[0]][blink[1]], blink(dt));
        }
    }

    private void lips(float dt, float[][] weights) {
        float[] target = new float[4];

        if (track != null && voice != null && voice.playing()) {
            float t = voice.time();

            for (int v = 0; v < 4; v++) {
                target[v] = track.weight(v, t);
            }
        } else if (level >= 0.0f) {
            float wobble = 0.75f + 0.25f * (float) Math.sin(System.nanoTime() * 1e-9 * 17.0);
            target[LipSync.A] = level * wobble;
        } else if (voice != null && !voice.playing()) {
            voice = null;
            track = null;
        }

        for (int v = 0; v < 4; v++) {
            float speed = target[v] > mouth[v] ? 30.0f : 14.0f;
            mouth[v] += (target[v] - mouth[v]) * (1.0f - (float) Math.exp(-dt * speed));

            int[] place = visemes[v];

            if (place == null && v != LipSync.A) {
                place = visemes[LipSync.A];
            }
            if (place != null && mouth[v] > 0.001f) {
                weights[place[0]][place[1]] = Math.min(1.0f, Math.max(weights[place[0]][place[1]], mouth[v]));
            }
        }
    }

    private float blink(float dt) {
        if (blinkTime >= 0.0f) {
            blinkTime += dt;
            float t = blinkTime / 0.16f;

            if (t >= 1.0f) {
                blinkTime = -1.0f;
                untilBlink = blinkEvery * (0.5f + random.nextFloat());
                return 0.0f;
            }
            return t < 0.4f ? t / 0.4f : 1.0f - (t - 0.4f) / 0.6f;
        }

        untilBlink -= dt;

        if (untilBlink <= 0.0f) {
            blinkTime = 0.0f;
        }
        return 0.0f;
    }

    public Face blinkNow() {
        blinkTime = 0.0f;
        return this;
    }
}
