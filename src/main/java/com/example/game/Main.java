package com.example.game;

import com.example.game.night.NightGame;

public class Main {
    public static void main(String[] args) {
        try {
            NightGame game = new NightGame();

            game.monsters = false;
            game.daylight = true;

            game.run();
        } catch (Throwable failure) {
            System.err.println("AGEJ konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
