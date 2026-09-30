package com.example.engine.platform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Locale;

import com.example.engine.assets.Resources;

public abstract class Platform {
    public static final String FILE = "/plattform.cfg";

    private static Platform current;

    protected Path folder = LocalPlatform.defaultFolder();

    public Path folder() {
        return folder;
    }

    public boolean ownPopups() {
        return false;
    }

    public abstract String name();

    public abstract String user();

    public abstract String userId();

    public abstract String language();

    public abstract Achievements achievements();

    public abstract Cloud cloud();

    public abstract Workshop workshop();

    public abstract void update(float dt);

    public abstract void close();

    public boolean restarting() {
        return false;
    }

    public boolean steamDeck() {
        return "1".equals(System.getenv("SteamDeck"));
    }

    public static Platform current() {
        if (current == null) {
            current = new LocalPlatform(LocalPlatform.defaultFolder());
        }
        return current;
    }

    public static Platform start(Path dataFolder) {
        if (current != null) {
            return current;
        }

        Path profile = dataFolder.resolve("profil");
        int appId = 0;
        boolean steamWanted = true;

        try {
            if (Resources.exists(FILE)) {
                for (String line : new String(Resources.read(FILE), StandardCharsets.UTF_8).split("\\R")) {
                    String[] w = line.trim().split("\\s+");

                    if (w.length >= 2 && w[0].equals("steam_app")) {
                        appId = Integer.parseInt(w[1]);
                    } else if (w.length >= 2 && w[0].equals("steam")) {
                        steamWanted = !w[1].toLowerCase(Locale.ROOT).matches("aus|nein|0|false");
                    }
                }
            }
        } catch (IOException | NumberFormatException failure) {
            System.err.println("plattform.cfg nicht lesbar: " + failure.getMessage());
        }

        String forced = System.getProperty("agej.plattform", "");

        if (steamWanted && !forced.equals("lokal") && appId > 0) {
            SteamPlatform steam = SteamPlatform.start(appId, profile);

            if (steam != null) {
                steam.folder = profile;
                current = steam;
                return current;
            }
        }

        current = new LocalPlatform(profile);
        return current;
    }

    public static void use(Platform platform) {
        current = platform;
    }
}
