package com.example.engine.tools;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

public final class CrashReport {
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss");
    private static final Map<String, Supplier<String>> DETAILS = new LinkedHashMap<>();
    private static volatile Path folder = Paths.get("absturz");
    private static volatile String game = "AGEJ";
    private static volatile Path written;

    private CrashReport() {
    }

    public static void install(String name) {
        game = name;
        Log.install();
        Thread.setDefaultUncaughtExceptionHandler((thread, failure) -> {
            Path file = write(failure, "Faden " + thread.getName());
            System.err.println("Absturz in " + thread.getName() + ": " + failure
                    + (file != null ? " (Bericht: " + file.toAbsolutePath() + ")" : ""));
        });
    }

    public static void folder(Path target) {
        folder = target;
    }

    public static synchronized void detail(String name, Supplier<String> value) {
        DETAILS.put(name, value);
    }

    public static Path written() {
        return written;
    }

    public static synchronized Path write(Throwable failure, String where) {
        LocalDateTime now = LocalDateTime.now();
        StringBuilder text = new StringBuilder();

        text.append("Absturzbericht ").append(game).append('\n');
        text.append("Zeit: ").append(now).append('\n');
        text.append("Ort: ").append(where).append("\n\n");
        text.append("Fehler\n------\n").append(trace(failure)).append('\n');

        text.append("System\n------\n");
        line(text, "Java", System.getProperty("java.version") + " (" + System.getProperty("java.vendor") + ")");
        line(text, "Laufzeit", System.getProperty("java.vm.name") + " " + System.getProperty("java.vm.version"));
        line(text, "Betriebssystem", System.getProperty("os.name") + " " + System.getProperty("os.version") + " "
                + System.getProperty("os.arch"));
        line(text, "Kerne", String.valueOf(Runtime.getRuntime().availableProcessors()));
        line(text, "Speicher", (Runtime.getRuntime().totalMemory() >> 20) + " von "
                + (Runtime.getRuntime().maxMemory() >> 20) + " MB");
        line(text, "Ordner", Paths.get("").toAbsolutePath().toString());

        for (Map.Entry<String, Supplier<String>> detail : DETAILS.entrySet()) {
            String value;

            try {
                value = detail.getValue().get();
            } catch (RuntimeException broken) {
                value = "nicht lesbar (" + broken + ")";
            }
            line(text, detail.getKey(), value);
        }

        text.append("\nLetzte Meldungen\n----------------\n");

        for (String message : Log.lines()) {
            text.append(message).append('\n');
        }

        text.append("\nAlle Faeden\n-----------\n");

        for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
            text.append(thread.getKey().getName()).append(" (").append(thread.getKey().getState()).append(")\n");

            for (int i = 0; i < Math.min(thread.getValue().length, 12); i++) {
                text.append("    ").append(thread.getValue()[i]).append('\n');
            }
        }

        try {
            Files.createDirectories(folder);
            Path file = folder.resolve("absturz-" + NAME.format(now) + ".txt");
            Files.writeString(file, text.toString(), StandardCharsets.UTF_8);
            written = file;
            return file;
        } catch (IOException | RuntimeException unwritable) {
            System.err.println(text);
            return null;
        }
    }

    private static void line(StringBuilder text, String name, String value) {
        text.append(String.format("%-16s", name + ":")).append(value).append('\n');
    }

    private static String trace(Throwable failure) {
        StringWriter out = new StringWriter();
        failure.printStackTrace(new PrintWriter(out));
        return out.toString();
    }
}
