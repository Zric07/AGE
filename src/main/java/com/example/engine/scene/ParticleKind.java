package com.example.engine.scene;

public enum ParticleKind {
    GLOW, SPARK, FIRE, SMOKE, DUST, LEAF;

    public static ParticleKind named(String word) {
        switch (word) {
            case "glut", "glow": return GLOW;
            case "funken", "spark", "sparks": return SPARK;
            case "feuer", "fire": return FIRE;
            case "rauch", "smoke": return SMOKE;
            case "staub", "dust", "schnee", "snow": return DUST;
            case "blaetter", "blatt", "leaf", "leaves": return LEAF;
            default: return null;
        }
    }
}
