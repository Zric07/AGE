package com.example.engine.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.example.engine.math.Vertex;
import com.example.engine.platform.Platform;
import com.example.engine.platform.Saves;

public class SaveGame {
    public String world = "default";
    public Vertex position = new Vertex();
    public float yaw = -90.0f;
    public float pitch;
    public float playTime;

    public String write() {
        return "welt " + world + "\n"
                + "x " + position.x + "\n"
                + "y " + position.y + "\n"
                + "z " + position.z + "\n"
                + "gier " + yaw + "\n"
                + "neigung " + pitch + "\n"
                + "zeit " + playTime + "\n";
    }

    public void read(String text) {
        for (String row : text.split("\\R")) {
            String[] word = row.trim().split("\\s+");

            if (word.length < 2) {
                continue;
            }

            switch (word[0]) {
                case "welt": world = word[1]; break;
                case "x": position.x = value(word[1], position.x); break;
                case "y": position.y = value(word[1], position.y); break;
                case "z": position.z = value(word[1], position.z); break;
                case "gier": yaw = value(word[1], yaw); break;
                case "neigung": pitch = value(word[1], pitch); break;
                case "zeit": playTime = value(word[1], playTime); break;
                default: break;
            }
        }
    }

    public boolean save(Path file) {
        try {
            Files.writeString(file, write(), StandardCharsets.UTF_8);
            return true;
        } catch (IOException failure) {
            System.err.println("Spielstand nicht gespeichert: " + failure.getMessage());
            return false;
        }
    }

    public boolean save(String slot) {
        return Saves.write(Platform.current(), slot, write().getBytes(StandardCharsets.UTF_8));
    }

    public boolean load(String slot) {
        byte[] data = Saves.read(Platform.current(), slot);

        if (data == null) {
            return false;
        }
        read(new String(data, StandardCharsets.UTF_8));
        return true;
    }

    public boolean load(Path file) {
        if (!Files.exists(file)) {
            return false;
        }

        try {
            read(Files.readString(file, StandardCharsets.UTF_8));
            return true;
        } catch (IOException failure) {
            System.err.println("Spielstand nicht gelesen: " + failure.getMessage());
            return false;
        }
    }

    private static float value(String text, float fallback) {
        try {
            return Float.parseFloat(text);
        } catch (NumberFormatException failure) {
            return fallback;
        }
    }
}
