package com.example.engine.cinema;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.example.engine.assets.Resources;

public final class Sequence {
    public static final String FOLDER = "/sequences/";

    public enum Kind {
        CAMERA("camera"), MOVE("move"), ANIMATE("animate"), SOUND("sound"), SUBTITLE("subtitle"), EVENT("event"),
        FADE("fade");

        public final String word;

        Kind(String word) {
            this.word = word;
        }
    }

    public static final class Cue {
        public final Kind kind;
        public String target = "";
        public float time;
        public float length;
        public float[] values = new float[0];
        public String text = "";
        public boolean once;

        public Cue(Kind kind, float time) {
            this.kind = kind;
            this.time = time;
        }

        public String lane() {
            return kind == Kind.MOVE || kind == Kind.ANIMATE ? kind.word + " " + target : kind.word;
        }

        public float end() {
            return time + length;
        }
    }

    public final String name;
    public float length = 5.0f;
    private final List<Cue> cues = new ArrayList<>();

    public Sequence(String name) {
        this.name = name;
    }

    public static String path(String name) {
        if (name.startsWith("/")) {
            return name;
        }
        return FOLDER + name + (name.endsWith(".seq") ? "" : ".seq");
    }

    public static Sequence load(String name) {
        String path = path(name);

        try {
            return parse(shortName(name), new String(Resources.read(path), StandardCharsets.UTF_8));
        } catch (IOException missing) {
            throw new IllegalArgumentException("Sequenz nicht gefunden: " + path, missing);
        }
    }

    public static Sequence parse(String name, String text) {
        Sequence sequence = new Sequence(name);
        String[] rows = text.split("\\r?\\n");

        for (int i = 0; i < rows.length; i++) {
            String row = rows[i].trim();

            if (row.isEmpty() || row.startsWith("#")) {
                continue;
            }

            try {
                sequence.read(row);
            } catch (RuntimeException broken) {
                throw new IllegalArgumentException("Sequenz " + name + " Zeile " + (i + 1) + ": " + broken.getMessage(), broken);
            }
        }
        sequence.sort();
        return sequence;
    }

    public String text() {
        StringBuilder out = new StringBuilder();
        out.append("length ").append(format(length)).append('\n');

        for (Cue cue : cues) {
            out.append(cue.kind.word);

            if (cue.kind == Kind.MOVE || cue.kind == Kind.ANIMATE) {
                out.append(' ').append(cue.target);
            }

            out.append(' ').append(format(cue.time));

            if (cue.kind == Kind.SUBTITLE || cue.kind == Kind.FADE) {
                out.append(' ').append(format(cue.length));
            }
            for (float value : cue.values) {
                out.append(' ').append(format(value));
            }
            if (cue.kind == Kind.ANIMATE) {
                out.append(' ').append(cue.text).append(cue.once ? " once" : "");
            } else if (!cue.text.isEmpty()) {
                out.append(' ').append(cue.text);
            }
            out.append('\n');
        }
        return out.toString();
    }

    public List<Cue> cues() {
        return cues;
    }

    public Cue add(Cue cue) {
        cues.add(cue);
        sort();
        length = Math.max(length, cue.end());
        return cue;
    }

    public void remove(Cue cue) {
        cues.remove(cue);
    }

    public void sort() {
        cues.sort(Comparator.comparingDouble(cue -> cue.time));
    }

    public List<String> lanes() {
        Set<String> names = new LinkedHashSet<>();

        for (Kind kind : Kind.values()) {
            for (Cue cue : cues) {
                if (cue.kind == kind) {
                    names.add(cue.lane());
                }
            }
        }
        return new ArrayList<>(names);
    }

    public boolean camera(float time, float[] out) {
        return sample(Kind.CAMERA, null, time, out, 7);
    }

    public boolean move(String target, float time, float[] out) {
        return sample(Kind.MOVE, target, time, out, 6);
    }

    public List<String> targets(Kind kind) {
        Set<String> names = new LinkedHashSet<>();

        for (Cue cue : cues) {
            if (cue.kind == kind) {
                names.add(cue.target);
            }
        }
        return new ArrayList<>(names);
    }

    public String subtitle(float time) {
        String shown = null;

        for (Cue cue : cues) {
            if (cue.kind == Kind.SUBTITLE && time >= cue.time && time < cue.end()) {
                shown = cue.text;
            }
        }
        return shown;
    }

    public float fade(float time) {
        float black = 0.0f;

        for (Cue cue : cues) {
            if (cue.kind != Kind.FADE || time < cue.time) {
                continue;
            }

            float t = cue.length <= 0.0f ? 1.0f : Math.min((time - cue.time) / cue.length, 1.0f);
            black = cue.text.equals("in") ? 1.0f - t : t;
        }
        return black;
    }

    private boolean sample(Kind kind, String target, float time, float[] out, int width) {
        List<Cue> keys = new ArrayList<>();

        for (Cue cue : cues) {
            if (cue.kind == kind && (target == null || cue.target.equals(target)) && cue.values.length >= Math.min(width, 3)) {
                keys.add(cue);
            }
        }

        if (keys.isEmpty()) {
            return false;
        }

        int next = 0;

        while (next < keys.size() && keys.get(next).time <= time) {
            next++;
        }

        if (next == 0 || next == keys.size()) {
            Cue only = keys.get(next == 0 ? 0 : keys.size() - 1);
            copy(only.values, out, width);
            return true;
        }

        Cue a = keys.get(next - 1);
        Cue b = keys.get(next);
        Cue before = next >= 2 ? keys.get(next - 2) : a;
        Cue after = next + 1 < keys.size() ? keys.get(next + 1) : b;
        float span = Math.max(b.time - a.time, 1e-4f);
        float t = (time - a.time) / span;
        float smooth = t * t * (3.0f - 2.0f * t);

        for (int i = 0; i < width; i++) {
            float p1 = value(a, i, out);
            float p2 = value(b, i, out);

            if (i < 6 && (kind == Kind.CAMERA || i < 3)) {
                float p0 = value(before, i, out);
                float p3 = value(after, i, out);
                float m1 = (p2 - p0) * 0.5f * span / Math.max(b.time - before.time, 1e-4f) * 2.0f;
                float m2 = (p3 - p1) * 0.5f * span / Math.max(after.time - a.time, 1e-4f) * 2.0f;

                if (before == a) {
                    m1 = 0.0f;
                }
                if (after == b) {
                    m2 = 0.0f;
                }

                float t2 = t * t;
                float t3 = t2 * t;
                out[i] = (2 * t3 - 3 * t2 + 1) * p1 + (t3 - 2 * t2 + t) * m1 + (-2 * t3 + 3 * t2) * p2 + (t3 - t2) * m2;
            } else {
                out[i] = p1 + (p2 - p1) * smooth;
            }
        }
        return true;
    }

    private static float value(Cue cue, int index, float[] fallback) {
        if (index < cue.values.length) {
            return cue.values[index];
        }
        return index == 6 ? 60.0f : 0.0f;
    }

    private static void copy(float[] values, float[] out, int width) {
        for (int i = 0; i < width; i++) {
            out[i] = i < values.length ? values[i] : i == 6 ? 60.0f : 0.0f;
        }
    }

    private void read(String row) {
        String[] word = row.split("\\s+");

        if (word[0].equals("length")) {
            length = number(word, 1);
            return;
        }

        Kind kind = null;

        for (Kind candidate : Kind.values()) {
            if (candidate.word.equals(word[0])) {
                kind = candidate;
            }
        }
        if (kind == null) {
            throw new IllegalArgumentException("unbekanntes Schluesselwort '" + word[0] + "'");
        }

        int at = 1;
        String target = "";

        if (kind == Kind.MOVE || kind == Kind.ANIMATE) {
            need(word, 2);
            target = word[at++];
        }

        Cue cue = new Cue(kind, number(word, at++));
        cue.target = target;

        switch (kind) {
            case CAMERA -> cue.values = numbers(word, at, 6, 7);
            case MOVE -> cue.values = numbers(word, at, 3, 6);
            case ANIMATE -> {
                need(word, at + 1);
                cue.text = word[at];
                cue.once = word.length > at + 1 && (word[at + 1].equals("once") || word[at + 1].equals("einmal"));
            }
            case SOUND -> {
                need(word, at + 1);
                cue.text = word[at];
                cue.values = word.length > at + 1 ? new float[] { number(word, at + 1) } : new float[0];
            }
            case SUBTITLE -> {
                cue.length = number(word, at);
                cue.text = rest(word, at + 1);
            }
            case FADE -> {
                cue.length = number(word, at);
                cue.text = word.length > at + 1 ? word[at + 1] : "out";
            }
            default -> {
                need(word, at + 1);
                cue.text = word[at];
            }
        }

        cues.add(cue);
        length = Math.max(length, cue.end());
    }

    private static float[] numbers(String[] word, int from, int least, int most) {
        need(word, from + least);
        float[] values = new float[Math.min(word.length - from, most)];

        for (int i = 0; i < values.length; i++) {
            values[i] = number(word, from + i);
        }
        return values;
    }

    private static String rest(String[] word, int from) {
        StringBuilder text = new StringBuilder();

        for (int i = from; i < word.length; i++) {
            text.append(i > from ? " " : "").append(word[i]);
        }
        return text.toString();
    }

    private static void need(String[] word, int count) {
        if (word.length < count) {
            throw new IllegalArgumentException("zu wenige Werte");
        }
    }

    private static float number(String[] word, int at) {
        need(word, at + 1);

        try {
            return Float.parseFloat(word[at]);
        } catch (NumberFormatException broken) {
            throw new IllegalArgumentException("'" + word[at] + "' ist keine Zahl");
        }
    }

    private static String shortName(String name) {
        String plain = name.substring(name.lastIndexOf('/') + 1);
        return plain.endsWith(".seq") ? plain.substring(0, plain.length() - 4) : plain;
    }

    static String format(float value) {
        if (Math.abs(value) < 0.0005f) {
            return "0.0";
        }

        String text = String.format(Locale.ROOT, "%.3f", value);

        while (text.endsWith("0") && !text.endsWith(".0")) {
            text = text.substring(0, text.length() - 1);
        }
        return text;
    }
}
