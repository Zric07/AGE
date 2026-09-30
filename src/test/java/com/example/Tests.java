package com.example;

public class Tests {
    public static void main(String[] args) throws Exception {
        section("Physik und Strahl", PhysicsTest::run);
        section("Physik: Starrkoerper, Gelenke, Stoffpuppe, Fahrzeug, Spielfigur", DynamicsTest::run);
        section("Bedienoberflaeche", UiTest::run);
        section("Welt und Weltdateien", WorldTest::run);
        section("Spielfiguren, Leben, Beutel, Einstellungen", GameTest::run);
        section("Skelett und Haut", AnimTest::run);
        section("Modelle (glTF)", ModelTest::run);
        section("Modelle (FBX): Binaer, Text, Achsen, Haut, Formziele, Animation", FbxTest::run);
        section("Animation: Mischen, Zustaende, IK, Wurzelbewegung, Uebertragen, Gesicht", MotionTest::run);
        section("Motion Matching und Animationsgraph", MatchingTest::run);
        section("Navigationsnetz: Backen, Wege, Trichter, Inseln, Gegner", NavTest::run);
        section("Verhaltensbaeume: Ablauf, Vorrang, Dekoratoren, Jaeger", AiTest::run);
        section("Spielsysteme: Gamepad, Belegung, Sprachen, Grafikstufen, Aufbau, Fokus, Optionen", SystemsTest::run);
        section("Schattenstufen und Texturen", RenderTest::run);
        section("Licht: Lampen, Gitter, Schattenatlas, Lichtproben", LightTest::run);
        section("Grosse Welten: Detailstufen, Buendeln, Verdeckung, Zellen", SpeedTest::run);
        section("Bildqualitaet: TAA, Tiefenunschaerfe, Aufkleber", ImageTest::run);
        section("Grafikkarte: Stufen, Tiefenpyramide, indirektes Zeichnen", GpuTest::run);
        section("Grafik: indirektes Licht, Spiegelungen, Schatten, Kamera, Texturen, Teilchen", GraphicsTest::run);
        section("Landschaft: Gelaende, Himmel, Wasser, Pflanzen, Regionen", LandTest::run);
        section("Netz und Mehrspieler", NetTest::run);
        section("Mehrspieler fuer Actionspiele: Vorhersage, Interpolation, Ausgleich, Deltas, Betrug", NetcodeTest::run);
        section("Grafiktechnik: Streulicht, Hochskalieren, Werkstoffe, Tuch", TechTest::run);
        section("Werkzeuge: Editor, Helfer, Speicher, Messung, Absturz, Neuladen, Backen", ToolsTest::run);
        section("Werkzeuge 2: Gelaende, Bauteile, Material, Dateien, Zeitleiste", EditingTest::run);
        section("Werkzeuge 3: Objekte formen, Erweiterungen, Oberflaechen", StudioTest::run);
        section("Online: Verschluesselung, Vermittlung, Spielersuche, NAT, Router", OnlineTest::run);
        section("Sprachchat: Codec, Erkennung, Jitterpuffer, Weiterleitung", VoiceTest::run);
        section("Plattform: Erfolge, Cloud, Spielstaende, Workshop, Steam", PlatformTest::run);
        section("Datenbank", DatabaseTest::run);
        section("Ton", AudioTest::run);
        section("Die Nacht: Runde, Monster, Versuche, Karten", NightTest::run);

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", Check.passed, Check.failed);
        System.out.println(Check.failed == 0 ? "Alles bestanden." : Check.failed + " Pruefungen fehlgeschlagen.");

        if (Check.failed > 0) {
            throw new AssertionError(Check.failed + " Pruefungen fehlgeschlagen");
        }
    }

    interface Suite {
        void run() throws Exception;
    }

    private static void section(String title, Suite suite) throws Exception {
        System.out.println("\n--- " + title + " ---");
        suite.run();
    }
}
