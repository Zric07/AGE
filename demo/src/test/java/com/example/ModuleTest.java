package com.example;

import com.example.game.*;

import com.example.audio.Audio;
import com.example.audio.Sound;
import com.example.audio.Wav;
import com.example.math.Vertex;
import com.example.scene.Scene;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

public class ModuleTest {
    public static int failures;
    static int ok, bad;

    public static void run() throws Exception {
        worldFile();
        settings();
        saveGame();
        audio();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void worldFile() {
        Scene scene = new Scene();
        World world = new World(scene);
        WorldFile file = new WorldFile();
        file.load(world, "default");

        check("Welt: 8 Objekte", scene.nodes().size() == 8, scene.nodes().size() + "");
        check("Welt: 4 Koerper + 1 Zone", world.colliders().size() == 5, world.colliders().size() + "");
        check("Welt: 2 Lichter", scene.lights().size() == 2, scene.lights().size() + "");
        check("Welt: Startpunkt", near(file.playerStart().z, 4.5f), file.playerStart().toString());
        check("Welt: Sonne fällt nach unten", scene.sun.y < 0, scene.sun.toString());
        check("Welt: Schwerkraft uebernommen", near(world.physics.gravity, -18.0f), world.physics.gravity + "");
        check("Welt: Zone hat Namen", world.colliders().get(4).name.equals("Torbogen"),
              world.colliders().get(4).name);
        check("Welt: Bodenkoerper versetzt", near(world.colliders().get(0).center.y, -0.5f),
              world.colliders().get(0).center.y + "");
        check("Welt: Kugel skaliert", near(scene.nodes().get(2).size.x, 0.6f),
              scene.nodes().get(2).size.x + "");
        check("Welt: Lampe leuchtet", scene.nodes().get(3).material.emissive.x > 1.0f,
              scene.nodes().get(3).material.emissive.toString());

        try {
            new WorldFile().load(new World(new Scene()), "gibtesnicht");
            check("Welt: fehlende Datei meldet sich", false, "keine Ausnahme");
        } catch (RuntimeException e) {
            check("Welt: fehlende Datei meldet sich", e.getMessage().contains("nicht gefunden"), e.getMessage());
        }
    }

    static void settings() {
        float[] fov = {60.0f};
        float[] bloom = {0.08f};

        Settings settings = new Settings()
                .register("sichtfeld", new Settings.FloatValue() {
                    public float get() { return fov[0]; }
                    public void set(float v) { fov[0] = v; }
                })
                .register("ueberstrahlen", new Settings.FloatValue() {
                    public float get() { return bloom[0]; }
                    public void set(float v) { bloom[0] = v; }
                });

        check("Einstellungen: setzen", settings.set("sichtfeld", 90.0f) && near(fov[0], 90.0f), fov[0] + "");
        check("Einstellungen: unbekannt abgelehnt", !settings.set("quatsch", 1.0f), "");

        String text = settings.write();
        check("Einstellungen: schreiben", text.contains("sichtfeld 90.0"), text.trim().replace("\n", " | "));

        fov[0] = 10.0f;
        int applied = settings.read(text);
        check("Einstellungen: lesen stellt her", near(fov[0], 90.0f) && applied == 2, fov[0] + ", " + applied);

        check("Einstellungen: Muell wird ignoriert",
              settings.read("kaputt\nsichtfeld keinezahl\n# hallo\n") == 0, "");

        settings.reset();
        check("Einstellungen: zuruecksetzen", near(fov[0], 60.0f), fov[0] + "");
    }

    static void saveGame() throws Exception {
        Path file = Files.createTempFile("agej", ".sav");

        SaveGame out = new SaveGame();
        out.world = "arena";
        out.position = new Vertex(1.5f, 2.5f, -3.5f);
        out.yaw = 45.0f;
        out.playTime = 123.5f;
        out.save(file);

        SaveGame in = new SaveGame();
        check("Spielstand: laedt", in.load(file), "");
        check("Spielstand: Welt", in.world.equals("arena"), in.world);
        check("Spielstand: Ort", near(in.position.x, 1.5f) && near(in.position.z, -3.5f), in.position.toString());
        check("Spielstand: Blick und Zeit", near(in.yaw, 45.0f) && near(in.playTime, 123.5f),
              in.yaw + ", " + in.playTime);
        check("Spielstand: fehlende Datei", !new SaveGame().load(Path.of("/gibt/es/nicht.sav")), "");

        Files.deleteIfExists(file);
    }

    static void audio() {
        Sound tone = Sound.tone(Audio.RATE, 0.25f, 440.0f, 4.0f);
        check("Ton: Laenge stimmt", near(tone.duration(Audio.RATE), 0.25f), tone.duration(Audio.RATE) + "");

        float peak = 0, last = 0;
        for (float s : tone.samples) peak = Math.max(peak, Math.abs(s));
        for (int i = tone.samples.length - 100; i < tone.samples.length; i++)
            last = Math.max(last, Math.abs(tone.samples[i]));
        check("Ton: klingt aus", peak > 0.8f && last < peak * 0.1f,
              String.format("Spitze %.2f, Ende %.3f", peak, last));

        Sound wav = Wav.decode(makeWav(22050, 2, 1000), Audio.RATE);
        check("WAV: Stereo zu Mono, neu abgetastet", Math.abs(wav.samples.length - 2000) <= 2,
              wav.samples.length + " Werte (erwartet ~2000)");

        try {
            Wav.decode(new byte[]{1,2,3,4}, Audio.RATE);
            check("WAV: Muell meldet sich", false, "keine Ausnahme");
        } catch (RuntimeException e) {
            check("WAV: Muell meldet sich", true, e.getMessage());
        }

        Audio audio = new Audio();
        audio.play(tone, 1.0f);
        audio.playAt(tone, new Vertex(0, 0, -5), 1.0f);
        check("Mischer: 2 Stimmen", audio.playing() == 2, audio.playing() + "");

        float[] block = new float[2048];
        audio.fill(block);
        float loud = 0;
        for (float s : block) loud = Math.max(loud, Math.abs(s));
        check("Mischer: erzeugt Pegel", loud > 0.1f, String.format("%.3f", loud));

        for (int i = 0; i < 20; i++) audio.fill(block);
        check("Mischer: fertige Stimmen verschwinden", audio.playing() == 0, audio.playing() + "");

        audio.loop(tone, 1.0f);
        for (int i = 0; i < 40; i++) audio.fill(block);
        check("Mischer: Schleife laeuft weiter", audio.playing() == 1, audio.playing() + "");
        audio.stopAll();
        check("Mischer: stopAll leert", audio.playing() == 0, audio.playing() + "");
    }

    static byte[] makeWav(int rate, int channels, int frames) {
        int dataSize = frames * channels * 2;
        ByteBuffer b = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x46464952).putInt(36 + dataSize).putInt(0x45564157);
        b.putInt(0x20746D66).putInt(16).putShort((short)1).putShort((short)channels);
        b.putInt(rate).putInt(rate*channels*2).putShort((short)(channels*2)).putShort((short)16);
        b.putInt(0x61746164).putInt(dataSize);
        for (int i = 0; i < frames; i++)
            for (int c = 0; c < channels; c++)
                b.putShort((short)(Math.sin(i * 0.05) * 20000));
        return b.array();
    }

    static boolean near(float a, float b) { return Math.abs(a - b) < 0.01f; }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-40s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
