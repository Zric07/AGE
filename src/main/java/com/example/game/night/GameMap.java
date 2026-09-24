package com.example.game.night;

import java.util.List;

import com.example.engine.ui.Language;

public class GameMap {
    public final String file;
    public final String title;
    public final String hint;

    private GameMap(String file, String title, String hint) {
        this.file = file;
        this.title = title;
        this.hint = hint;
    }

    public String name() {
        String key = "karte." + file;
        return Language.current().has(key) ? Language.text(key) : title;
    }

    public String description() {
        String key = "karte." + file + ".hinweis";
        return Language.current().has(key) ? Language.text(key) : hint;
    }

    public static List<GameMap> all() {
        return List.of(
                new GameMap("dorf", "Altes Dorf", "Enge Gassen, wenige Laternen."),
                new GameMap("landschaft", "Landschaft", "Saeulen, Glas, lange Flure."),
                new GameMap("wald", "Schwarzer Wald", "Weite Sicht, kein Versteck."));
    }

    public static GameMap byFile(String file) {
        for (GameMap map : all()) {
            if (map.file.equals(file)) {
                return map;
            }
        }
        return all().get(0);
    }

    @Override
    public String toString() {
        return title;
    }
}
