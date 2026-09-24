package com.example.game;

import com.example.engine.editor.Editor;

public class EditorMain {
    public static void main(String[] args) {
        String world = args.length > 0 ? args[0] : "default";

        try {
            new Editor(world).run();
        } catch (Throwable failure) {
            System.err.println("Editor konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
