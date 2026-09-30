package com.example.game;

import com.example.game.testwelt.Testwelt;

public class TestweltMain {
    public static void main(String[] args) {
        try {
            new Testwelt(args.length > 0 ? args[0] : "testgebiet").run();
        } catch (Throwable failure) {
            System.err.println("AGEJ konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
