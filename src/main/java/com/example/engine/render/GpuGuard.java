package com.example.engine.render;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class GpuGuard {
    public enum Step {
        FULL("voll"),
        SIMPLE("einfach: ohne GPU-Verdeckung, Textur-Rueckmeldung und Dauerpuffer"),
        SAFE("sicher: zusaetzlich ohne Texturkompression und Shaderspeicher"),
        BASIC("Grundstufe: alles wie OpenGL 3.3");

        public final String text;

        Step(String text) {
            this.text = text;
        }

        Step next() {
            return this == BASIC ? BASIC : values()[ordinal() + 1];
        }

        static Step named(String word) {
            for (Step step : values()) {
                if (step.name().equalsIgnoreCase(word.trim())) {
                    return step;
                }
            }
            return null;
        }
    }

    public static final String PROPERTY = "agej.grafik";
    public static final String LOG = "grafik.log";
    public static final String PROFILE = "grafik-stufe.txt";
    static final int WATCHED_FRAMES = 900;
    private static final int MOST_LINES = 400;

    private static final Set<String> heard = new LinkedHashSet<>();
    private static final List<String> fresh = new ArrayList<>();
    private static Path folder;
    private static String stage = "Start";
    private static String driver = "";
    private static Step step = Step.FULL;
    private static int lines;
    private static boolean warned;
    private static boolean planned;
    private static int settle;

    private GpuGuard() {
    }

    public static void folder(Path wanted) {
        folder = wanted;
    }

    public static synchronized Step step() {
        return step;
    }

    public static synchronized List<String> heard() {
        return new ArrayList<>(heard);
    }

    public static synchronized void stage(String name) {
        stage = name;
    }

    public static synchronized String currentStage() {
        return stage;
    }

    static synchronized void reset() {
        heard.clear();
        fresh.clear();
        stage = "Start";
        step = Step.FULL;
        lines = 0;
        warned = false;
        planned = false;
        settle = 0;
    }

    static Step choose(Gpu gpu, String os) {
        String wanted = System.getProperty(PROPERTY, "");
        Step forced = Step.named(wanted.equals("voll") ? "FULL" : wanted.equals("einfach") ? "SIMPLE"
                : wanted.equals("sicher") ? "SAFE" : wanted.equals("grund") ? "BASIC" : wanted);
        driver = gpu.driver();

        if (forced != null) {
            step = forced;
            return step;
        }

        Step stored = stored(gpu.driver());

        if (stored != null) {
            step = stored;
            return step;
        }

        step = knownWeak(gpu.vendor, gpu.renderer, os) ? Step.SIMPLE : Step.FULL;
        return step;
    }

    static boolean knownWeak(String vendor, String renderer, String os) {
        String who = (vendor + " " + renderer).toLowerCase(Locale.ROOT);
        return os.toLowerCase(Locale.ROOT).contains("win") && who.contains("intel");
    }

    static void apply(Step wanted) {
        if (wanted.ordinal() >= Step.SIMPLE.ordinal()) {
            System.setProperty(Renderer.FEEDBACK, "false");
            System.setProperty(Renderer.GPU_CULLING, "false");
            System.setProperty(Renderer.PERSISTENT, "false");
        }
        if (wanted.ordinal() >= Step.SAFE.ordinal()) {
            System.setProperty(Renderer.COMPRESSION, "false");
            System.setProperty(Renderer.SHADER_CACHE, "false");
        }
        if (wanted.ordinal() >= Step.BASIC.ordinal()) {
            System.setProperty(Gpu.FORCE, "33");
        }
    }

    static synchronized void heard(String message, boolean error) {
        String text = "[" + stage + "] " + message;

        if (heard.size() < 200 && heard.add(text)) {
            System.err.println("OpenGL meldet (" + stage + "): " + message);
            log("Meldung " + text);
        }
        if (error) {
            fresh.add(text);
        }
    }

    static synchronized void fault(String where, String code) {
        String text = "[" + where + "] " + code;

        if (heard.size() < 200 && heard.add(text)) {
            System.err.println("OpenGL-Fehler in " + where + ": " + code);
            log("Fehler " + text);
        }
        fresh.add(text);
    }

    static synchronized Step review() {
        if (settle > 0) {
            settle--;
            fresh.clear();
            return null;
        }
        if (fresh.isEmpty()) {
            return null;
        }

        String reason = fresh.get(0);
        fresh.clear();

        if (step == Step.FULL) {
            step = Step.SIMPLE;
            settle = 3;
            store(step, reason);
            System.err.println("Grafik schaltet auf Stufe \"" + step.text + "\" wegen: " + reason);
            log("Neue Stufe " + step.name() + " (" + step.text + ") wegen: " + reason);
            return step;
        }
        if (!planned && step != Step.BASIC) {
            planned = true;
            store(step.next(), reason);
            System.err.println("Grafik startet naechstes Mal in der Stufe \"" + step.next().text + "\" wegen: " + reason);
            log("Naechster Start in Stufe " + step.next().name() + " wegen: " + reason);
        } else if (!warned && step == Step.BASIC) {
            warned = true;
            log("Auch in der Grundstufe treten Fehler auf: " + reason);
        }
        return null;
    }

    static synchronized void start(Gpu gpu) {
        lines = 0;
        write(false, "AGEJ Grafikprotokoll " + LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "\n"
                + gpu.describe() + "\n"
                + "Hersteller: " + gpu.vendor + " | Version: " + gpu.version + "\n"
                + "System: " + System.getProperty("os.name") + " " + System.getProperty("os.version") + ", Java "
                + System.getProperty("java.version") + "\n"
                + "Stufe: " + step.name() + " (" + step.text + ")\n");
    }

    static synchronized void log(String line) {
        if (lines++ < MOST_LINES) {
            write(true, line + "\n");
        }
    }

    private static void write(boolean append, String text) {
        if (folder == null) {
            return;
        }
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(LOG), text, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                    append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
        } catch (IOException ignored) {
            folder = null;
        }
    }

    private static Path profile() {
        return folder == null ? null : folder.resolve("profil").resolve(PROFILE);
    }

    private static Step stored(String wantedDriver) {
        Path file = profile();

        if (file == null || !Files.isRegularFile(file)) {
            return null;
        }
        try {
            List<String> rows = Files.readAllLines(file, StandardCharsets.UTF_8);
            String savedDriver = null;
            Step saved = null;

            for (String row : rows) {
                int split = row.indexOf('=');

                if (split < 0) {
                    continue;
                }
                String key = row.substring(0, split).trim();
                String value = row.substring(split + 1).trim();

                if (key.equals("treiber")) {
                    savedDriver = value;
                } else if (key.equals("stufe")) {
                    saved = Step.named(value);
                }
            }
            return wantedDriver.equals(savedDriver) ? saved : null;
        } catch (IOException ignored) {
            return null;
        }
    }

    private static void store(Step wanted, String reason) {
        Path file = profile();

        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "treiber=" + driver + "\nstufe=" + wanted.name() + "\ngrund=" + reason.replace('\n', ' ')
                    + "\n", StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            log("Stufe nicht gespeichert: " + file);
        }
    }

    public static synchronized void forget() {
        Path file = profile();

        if (file != null) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException ignored) {
                log("Stufe nicht geloescht: " + file);
            }
        }
    }
}
