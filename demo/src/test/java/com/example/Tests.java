package com.example;

public class Tests {
    public static void main(String[] args) throws Exception {
        System.out.println("--- Physik und Strahl ---");
        PhysicsTest.run();

        System.out.println("\n--- Bedienoberflaeche ---");
        GuiTest.run();

        System.out.println("\n--- Welt, Einstellungen, Spielstand, Ton ---");
        ModuleTest.run();

        System.out.println("\n--- Regler, Liste, Animation, Mob-Zustaende ---");
        NewTest.run();

        System.out.println("\n--- Wege, Skelett, Haut, Hintergrund, Netz ---");
        LatestTest.run();

        System.out.println("\n--- Datenbank, Gegenstaende, Mehrspieler ---");
        LibraryTest.run();

        System.out.println("\n--- Leben, Beutel, Angriff, Raeume ---");
        PlayTest.run();

        System.out.println("\n--- Die Nacht: Runde, Monster, Versuche, Karten ---");
        NightTest.run();

        int failures = PhysicsTest.failures + GuiTest.failures
                + ModuleTest.failures + NewTest.failures + LatestTest.failures + LibraryTest.failures + PlayTest.failures + NightTest.failures;

        System.out.println();
        System.out.println(failures == 0 ? "Alles bestanden." : failures + " Pruefungen fehlgeschlagen.");

        if (failures > 0) {
            System.exit(1);
        }
    }
}
