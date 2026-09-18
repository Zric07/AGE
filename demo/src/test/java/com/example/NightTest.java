package com.example;

import java.util.List;
import java.util.Random;

import com.example.game.World;
import com.example.game.WorldFile;
import com.example.night.GameMap;
import com.example.night.Match;
import com.example.night.Participant;
import com.example.night.Role;
import com.example.scene.Scene;

public class NightTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        roster();
        monster();
        nightAndAttempts();
        survive();
        network();
        maps();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static Match four() {
        Match match = new Match(new Random(7));

        match.join("a", "Anna");
        match.join("b", "Ben");
        match.join("c", "Cem");
        match.join("d", "Dora");

        return match;
    }

    static void roster() {
        Match match = new Match(new Random(1));

        check("Runde: startet in der Lobby", match.phase() == Match.Phase.LOBBY, match.phase() + "");
        check("Runde: leer startet nicht", !match.start(), "");

        match.join("a", "Anna");
        check("Runde: ein Spieler", match.count() == 1, match.count() + "");

        match.join("a", "Anna2");
        check("Runde: dieselbe Kennung kommt nicht doppelt", match.count() == 1, match.count() + "");
        check("Runde: Name wird aufgefrischt", match.player("a").name.equals("Anna2"), "");

        match.join("b", "Ben");
        match.join("c", "Cem");
        match.join("d", "Dora");

        check("Runde: vier Spieler passen", match.count() == 4 && match.full(), match.count() + "");
        check("Runde: der fuenfte kommt nicht rein", match.join("e", "Emil") == null, "");

        match.leave("c");
        check("Runde: verlassen macht Platz", match.count() == 3 && !match.full(), match.count() + "");

        match.keepOnly(List.of("a", "b"));
        check("Runde: keepOnly raeumt auf", match.count() == 2, match.count() + "");
    }

    static void monster() {
        Match alone = new Match(new Random(3));
        alone.join("a", "Anna");
        alone.start();

        check("Monster: allein jagt der Rechner", alone.huntedByComputer(), alone.monsterId());
        check("Monster: allein ist niemand Monster", !alone.player("a").monster(), "");

        Match match = four();
        match.start();

        check("Monster: zu viert wird einer gewaehlt", !match.huntedByComputer(), match.monsterId());

        int monsters = 0;

        for (Participant player : match.players()) {
            if (player.role == Role.MONSTER) {
                monsters++;
            }
        }

        check("Monster: genau einer", monsters == 1, monsters + "");
        check("Monster: drei Ueberlebende", match.survivors().size() == 3, match.survivors().size() + "");
        check("Monster: alle leben", match.aliveCount() == 3, match.aliveCount() + "");

        String first = match.monsterId();

        wipe(match);
        match.update(Match.PAUSE_SECONDS + 0.1f);

        check("Monster: der naechste Versuch hat ein anderes Monster",
              !match.monsterId().equals(first), first + " -> " + match.monsterId());

        java.util.Set<String> gesehen = new java.util.HashSet<>();

        for (int i = 0; i < 30; i++) {
            Match again = new Match(new Random(i * 7919L + 13L));

            again.join("a", "Anna");
            again.join("b", "Ben");
            again.join("c", "Cem");
            again.join("d", "Dora");
            again.start();

            gesehen.add(again.monsterId());
        }

        check("Monster: ueber viele Runden trifft es verschiedene",
              gesehen.size() >= 3, gesehen + "");
    }

    static void nightAndAttempts() {
        Match match = four();
        match.start();

        check("Nacht: laeuft", match.phase() == Match.Phase.HUNT, match.phase() + "");
        check("Nacht: 15 Minuten", near(match.left(), 900.0f), match.left() + "");

        match.update(60.0f);
        check("Nacht: Uhr laeuft ab", near(match.left(), 840.0f), match.left() + "");

        String monster = match.monsterId();

        match.kill(monster);
        check("Nacht: das Monster stirbt nicht", match.player(monster).alive, "");

        int killed = 0;

        for (Participant player : match.survivors()) {
            match.kill(player.id);
            killed++;

            if (killed < 3) {
                check("Nacht: laeuft noch bei " + (3 - killed) + " Ueberlebenden",
                      match.phase() == Match.Phase.HUNT, match.phase() + "");
            }
        }

        check("Nacht: alle tot beendet die Runde", match.phase() == Match.Phase.WIPED, match.phase() + "");
        check("Nacht: Versuch 1 laeuft noch", match.attempt() == 1, match.attempt() + "");

        match.update(Match.PAUSE_SECONDS + 0.1f);

        check("Nacht: es geht von vorne los", match.phase() == Match.Phase.HUNT, match.phase() + "");
        check("Nacht: zweiter Versuch", match.attempt() == 2, match.attempt() + "");
        check("Nacht: Uhr steht wieder auf 15 Minuten", near(match.left(), 900.0f), match.left() + "");
        check("Nacht: alle leben wieder", match.aliveCount() == 3, match.aliveCount() + "");

        wipe(match);
        match.update(Match.PAUSE_SECONDS + 0.1f);
        check("Nacht: dritter Versuch", match.attempt() == 3, match.attempt() + "");

        wipe(match);
        match.update(Match.PAUSE_SECONDS + 0.1f);
        check("Nacht: nach drei Versuchen ist Schluss",
              match.phase() == Match.Phase.OVER, match.phase() + "");

        match.toLobby();
        check("Nacht: zurueck in die Lobby", match.phase() == Match.Phase.LOBBY, "");
        check("Nacht: Versuche zurueckgesetzt", match.attempt() == 1, match.attempt() + "");
        check("Nacht: niemand mehr Monster", match.monsterId().isEmpty(), "");
    }

    static void wipe(Match match) {
        for (Participant player : match.survivors()) {
            match.kill(player.id);
        }
    }

    static void survive() {
        Match match = four();
        match.start();
        match.update(Match.NIGHT_SECONDS + 1.0f);

        check("Ueberlebt: Zeit abgelaufen", match.phase() == Match.Phase.SURVIVED, match.phase() + "");
        check("Ueberlebt: Uhr steht bei null", near(match.left(), 0.0f), match.left() + "");

        match.update(Match.PAUSE_SECONDS + 0.1f);
        check("Ueberlebt: danach ist die Runde vorbei",
              match.phase() == Match.Phase.OVER, match.phase() + "");
    }

    static void network() {
        Match host = four();
        host.start();
        host.update(120.0f);
        host.kill(host.survivors().get(0).id);

        Match guest = four();
        String line = host.write();

        check("Netz: Zustandszeile beginnt mit n", line.startsWith("n "), line);
        check("Netz: Gast liest die Zeile", guest.read(line), line);
        check("Netz: gleiche Phase", guest.phase() == host.phase(), guest.phase() + "");
        check("Netz: gleiche Zeit", near(guest.left(), host.left()), guest.left() + "");
        check("Netz: gleiches Monster", guest.monsterId().equals(host.monsterId()), guest.monsterId());
        check("Netz: gleicher Versuch", guest.attempt() == host.attempt(), "");
        check("Netz: gleiche Karte", guest.map().equals(host.map()), guest.map());
        check("Netz: Tote kommen an", guest.aliveCount() == host.aliveCount(),
              guest.aliveCount() + " / " + host.aliveCount());
        check("Netz: die Rolle folgt der Kennung",
              guest.player(host.monsterId()).monster(), "");
        check("Netz: kaputte Zeile wird abgelehnt", !guest.read("n kaputt"), "");
        check("Netz: fremde Zeile wird abgelehnt", !guest.read("k abc"), "");

        Match lobby = four();
        check("Netz: Karte nur in der Lobby", lobby.map("wald").map().equals("wald"), lobby.map());
        lobby.start();
        lobby.map("villa");
        check("Netz: in der Nacht bleibt die Karte", lobby.map().equals("wald"), lobby.map());
    }

    static void maps() {
        check("Karten: drei Stueck", GameMap.all().size() == 3, GameMap.all().size() + "");
        check("Karten: ueber die Datei gefunden", GameMap.byFile("wald").title.equals("Schwarzer Wald"), "");
        check("Karten: unbekannt faellt auf die erste zurueck",
              GameMap.byFile("gibtesnicht") == GameMap.all().get(0)
              || GameMap.byFile("gibtesnicht").file.equals(GameMap.all().get(0).file), "");

        for (GameMap map : GameMap.all()) {
            Scene scene = new Scene();
            World world = new World(scene);

            new WorldFile().load(world, map.file);

            check("Karte " + map.file + ": geladen", scene.nodes().size() > 5, scene.nodes().size() + " Dinge");
            check("Karte " + map.file + ": vier Startpunkte", world.spawns().size() == 4,
                  world.spawns().size() + "");
            check("Karte " + map.file + ": hoechstens vier Lichter", scene.lights().size() <= 4,
                  scene.lights().size() + "");
            check("Karte " + map.file + ": hoechstens vier Sonden", scene.probes().size() <= 4,
                  scene.probes().size() + "");
            check("Karte " + map.file + ": hat Koerper", world.colliders().size() > 1,
                  world.colliders().size() + "");
            check("Karte " + map.file + ": Spiegelkasten gesetzt", scene.probeBox, "");
        }
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.05f;
    }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-52s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
