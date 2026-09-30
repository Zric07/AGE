package com.example.engine.platform;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;

public final class Saves {
    private Saves() {
    }

    public static Path file(Platform platform, String slot) {
        return platform.folder().resolve("spielstaende").resolve(clean(slot) + ".sav");
    }

    public static boolean write(Platform platform, String slot, byte[] data) {
        Path file = file(platform, slot);
        boolean local;

        try {
            Files.createDirectories(file.getParent());
            Path temporary = file.resolveSibling(file.getFileName() + ".neu");
            Files.write(temporary, data);
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            local = true;
        } catch (IOException failure) {
            System.err.println("Spielstand nicht gespeichert: " + failure.getMessage());
            local = false;
        }

        Cloud cloud = platform.cloud();
        boolean remote = cloud != null && cloud.enabled() && cloud.write(clean(slot) + ".sav", data);
        return local || remote;
    }

    public static byte[] read(Platform platform, String slot) {
        Path file = file(platform, slot);
        byte[] local = null;
        long localTime = 0L;

        try {
            if (Files.isRegularFile(file)) {
                local = Files.readAllBytes(file);
                localTime = Files.getLastModifiedTime(file).toMillis() / 1000L;
            }
        } catch (IOException failure) {
            local = null;
        }

        Cloud cloud = platform.cloud();
        String name = clean(slot) + ".sav";

        if (cloud == null || !cloud.enabled() || !cloud.exists(name)) {
            return local;
        }

        long cloudTime = cloud.modified(name);

        if (local != null && localTime >= cloudTime) {
            return local;
        }

        byte[] remote = cloud.read(name);

        if (remote == null) {
            return local;
        }

        try {
            Files.createDirectories(file.getParent());
            Files.write(file, remote);
            Files.setLastModifiedTime(file, FileTime.fromMillis(cloudTime * 1000L));
        } catch (IOException failure) {
            System.err.println("Spielstand aus der Cloud nicht lokal abgelegt: " + failure.getMessage());
        }
        return remote;
    }

    public static boolean exists(Platform platform, String slot) {
        Cloud cloud = platform.cloud();
        return Files.isRegularFile(file(platform, slot)) || cloud != null && cloud.enabled() && cloud.exists(clean(slot) + ".sav");
    }

    private static String clean(String slot) {
        String cleaned = slot == null ? "" : slot.replaceAll("[^A-Za-z0-9_-]", "_");
        return cleaned.isEmpty() ? "stand" : cleaned;
    }
}
