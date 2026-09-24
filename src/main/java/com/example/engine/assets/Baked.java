package com.example.engine.assets;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicLong;

public final class Baked {
    private static final AtomicLong FROM_BAKED = new AtomicLong();
    private static final AtomicLong FROM_CACHE = new AtomicLong();
    private static final AtomicLong MADE = new AtomicLong();

    private static volatile Path cache = standard();
    private static volatile Path into;

    private Baked() {
    }

    public static Path cache() {
        return cache;
    }

    public static void cache(Path folder) {
        cache = folder;
    }

    public static Path into() {
        return into;
    }

    public static void into(Path folder) {
        into = folder;
    }

    public static byte[] find(String kind, String name) {
        Path folder = into != null ? into : cache;

        if (folder != null) {
            Path file = folder.resolve(kind).resolve(name);

            if (Files.isRegularFile(file)) {
                try {
                    byte[] data = Files.readAllBytes(file);
                    FROM_CACHE.incrementAndGet();
                    return data;
                } catch (IOException unreadable) {
                    return null;
                }
            }
        }

        try (InputStream in = Resources.open(Resources.BAKED + kind + "/" + name)) {
            if (in == null) {
                return null;
            }
            byte[] data = in.readAllBytes();
            FROM_BAKED.incrementAndGet();
            return data;
        } catch (IOException unreadable) {
            return null;
        }
    }

    public static void used(boolean fromBaked) {
        (fromBaked ? FROM_BAKED : FROM_CACHE).incrementAndGet();
    }

    public static void made() {
        MADE.incrementAndGet();
    }

    public static boolean keep(String kind, String name, byte[] data) {
        Path folder = into != null ? into : cache;

        if (folder == null) {
            return false;
        }

        try {
            Path target = folder.resolve(kind);
            Files.createDirectories(target);
            Path temporary = Files.createTempFile(target, name, ".part");
            Files.write(temporary, data);
            Files.move(temporary, target.resolve(name), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            MADE.incrementAndGet();
            return true;
        } catch (IOException | RuntimeException failure) {
            return false;
        }
    }

    public static String report() {
        return String.format("%d gebacken, %d gespeichert, %d neu", FROM_BAKED.get(), FROM_CACHE.get(), MADE.get());
    }

    private static Path standard() {
        String wanted = System.getProperty("agej.speicher");

        if ("aus".equals(wanted)) {
            return null;
        }
        return wanted != null ? Paths.get(wanted) : Paths.get(System.getProperty("user.home"), ".agej");
    }
}
