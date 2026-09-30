package com.example.game;

import com.example.game.menue.MenueDemo;

public class MenueDemoMain {
    public static void main(String[] args) {
        try {
            new MenueDemo().run();
        } catch (Throwable failure) {
            System.err.println("AGEJ konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
