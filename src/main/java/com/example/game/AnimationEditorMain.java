package com.example.game;

import com.example.engine.editor.AnimationEditor;

public class AnimationEditorMain {
    public static void main(String[] args) {
        String graph = args.length > 0 ? args[0] : "held";

        try {
            new AnimationEditor(graph).run();
        } catch (Throwable failure) {
            System.err.println("Animationseditor konnte nicht laufen: " + failure);
            failure.printStackTrace();
            System.exit(1);
        }
    }
}
