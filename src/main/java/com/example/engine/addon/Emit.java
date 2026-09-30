package com.example.engine.addon;

import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.scene.ParticleKind;
import com.example.engine.world.Emitter;

public final class Emit implements Addon {
    public static final AddonType TYPE = new AddonType("ausstossen", Emit::make,
            Setting.choice("art", "rauch", "rauch", "feuer", "funken", "staub", "blaetter", "glut"),
            Setting.number("menge", 0.0f, 400.0f, 12.0f),
            Setting.number("tempo", 0.0f, 20.0f, 0.8f),
            Setting.vector("richtung", 0.0f, 1.0f, 0.0f),
            Setting.number("streuung", 0.0f, 5.0f, 0.3f),
            Setting.number("groesse", 0.005f, 3.0f, 0.3f),
            Setting.number("dauer", 0.1f, 20.0f, 5.0f),
            Setting.color("farbe", 0.35f, 0.34f, 0.33f),
            Setting.choice("quelle", "mitte", "mitte", "oben", "oberflaeche"),
            Setting.vector("versatz", 0.0f, 0.0f, 0.0f),
            Setting.toggle("licht", false));

    private final Emitter emitter;

    private Emit(Emitter emitter) {
        this.emitter = emitter;
    }

    public Emitter emitter() {
        return emitter;
    }

    private static final java.util.Map<String, String[]> PRESETS = java.util.Map.of(
            "feuer", new String[] { "quelle=oben", "menge=60", "tempo=0.6", "streuung=0.5", "groesse=0.16", "dauer=0.8",
                    "farbe=1,1,1", "licht=1" },
            "rauch", new String[] { "quelle=oben", "menge=10", "tempo=0.8", "streuung=0.3", "groesse=0.3", "dauer=5",
                    "farbe=0.35,0.34,0.33" },
            "funken", new String[] { "quelle=oben", "menge=20", "tempo=3", "streuung=3", "groesse=0.015", "dauer=1.4",
                    "farbe=1,0.8,0.5" },
            "staub", new String[] { "menge=15", "tempo=0.15", "streuung=0.4", "groesse=0.05", "dauer=6", "farbe=0.75,0.7,0.6" },
            "blaetter", new String[] { "menge=4", "tempo=0.3", "richtung=0,-1,0", "streuung=0.6", "groesse=0.06", "dauer=8",
                    "farbe=0.55,0.35,0.1" },
            "glut", new String[] { "menge=10", "tempo=0.6", "streuung=0.5", "groesse=0.03", "dauer=2", "farbe=1,0.55,0.2" });

    static {
        TYPE.presets((setting, current) -> {
            String[] preset = PRESETS.get(current.text("art"));

            if (preset == null) {
                return null;
            }
            for (String pair : preset) {
                if (pair.startsWith(setting + "=")) {
                    return pair.substring(setting.length() + 1);
                }
            }
            return null;
        });
    }

    public static Emit make(Place place, Values values) {
        String kind = values.choice("art");
        Emitter emitter = new Emitter();
        emitter.kind = switch (kind) {
            case "feuer" -> ParticleKind.FIRE;
            case "funken" -> ParticleKind.SPARK;
            case "staub" -> ParticleKind.DUST;
            case "blaetter" -> ParticleKind.LEAF;
            case "glut" -> ParticleKind.GLOW;
            default -> ParticleKind.SMOKE;
        };
        emitter.rate = values.enabled() ? Math.max(values.number("menge"), 0.0f) : 0.0f;
        emitter.size = Math.max(values.number("groesse"), 0.001f);
        emitter.life = Math.max(values.number("dauer"), 0.05f);
        emitter.spread = Math.max(values.number("streuung"), 0.0f);
        emitter.color = values.color("farbe");

        Vertex direction = values.vector("richtung");
        float length = direction.length();
        float speed = values.number("tempo");
        emitter.direction = length > 1e-5f ? direction.mul(speed / length) : new Vertex(0.0f, speed, 0.0f);
        Vertex offset = values.vector("versatz");
        emitter.position = place.position.add(offset);

        String source = values.choice("quelle");

        if (!source.equals("mitte") && !place.parts.isEmpty()) {
            List<float[]> spots = place.surface(256, 3L, source.equals("oben") ? 60.0f : 180.0f);

            if (!spots.isEmpty()) {
                float[] points = new float[spots.size() * 3];

                for (int i = 0; i < spots.size(); i++) {
                    float[] spot = spots.get(i);
                    points[i * 3] = spot[Place.X] + spot[Place.NX] * 0.02f + offset.x;
                    points[i * 3 + 1] = spot[Place.Y] + spot[Place.NY] * 0.02f + offset.y;
                    points[i * 3 + 2] = spot[Place.Z] + spot[Place.NZ] * 0.02f + offset.z;
                }
                emitter.points = points;
            }
        }

        if (values.on("licht") && values.enabled()) {
            Vertex at = emitter.position;
            boolean hot = kind.equals("feuer") || kind.equals("glut") || kind.equals("funken");
            Vertex glow = hot ? new Vertex(1.0f, 0.5f, 0.18f) : emitter.color;
            emitter.brightness = 3.0f;
            emitter.light = place.world.scene.addLight(at.x, at.y + emitter.size * 3.0f, at.z, glow.x, glow.y, glow.z,
                    Math.max(emitter.size * 40.0f, 4.0f));
            emitter.light.intensity = emitter.brightness;
        }

        place.world.add(emitter);
        return new Emit(emitter);
    }
}
