package com.example.game;

import com.example.engine.editor.Editor;

public class AnimationEditorMain {
    public static void main(String[] args) {
        String graph = args.length > 0 ? args[0] : "held";
        String world = args.length > 1 ? args[1] : "default";

        try {
            new Editor(world, graph).run();
        } catch (Throwable failure) {
            System.err.println("Editor konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
