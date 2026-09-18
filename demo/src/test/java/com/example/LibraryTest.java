package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.database.Database;
import com.example.database.Row;
import com.example.database.Table;
import com.example.game.Item;
import com.example.game.World;
import com.example.game.WorldFile;
import com.example.math.Vertex;
import com.example.mesh.Mesh;
import com.example.net.Multiplayer;
import com.example.net.Peer;
import com.example.scene.Material;
import com.example.scene.Node;
import com.example.scene.Scene;

public class LibraryTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        database();
        databaseFile();
        names();
        items();
        itemsFromWorld();
        multiplayer();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void database() {
        Database db = new Database();
        Table spieler = db.table("spieler", "name", "punkte", "lebt");

        spieler.insert("Anna", 120, true);
        spieler.insert("Ben", 80, false);
        spieler.insert("Cem", 200, true);

        check("Datenbank: Tabelle angelegt", db.has("spieler"), "");
        check("Datenbank: drei Zeilen", spieler.size() == 3, spieler.size() + "");
        check("Datenbank: dieselbe Tabelle kommt zurueck",
              db.table("spieler") == spieler, "");

        Row anna = spieler.find("name", "Anna");

        check("Datenbank: Zeile gefunden", anna != null, "");
        check("Datenbank: Zahl gelesen", anna != null && anna.whole("punkte") == 120,
              anna == null ? "-" : anna.whole("punkte") + "");
        check("Datenbank: Ja-Nein gelesen", anna != null && anna.flag("lebt"), "");
        check("Datenbank: Nein gelesen", !spieler.find("name", "Ben").flag("lebt"), "");
        check("Datenbank: nichts gefunden ist null", spieler.find("name", "Dora") == null, "");

        anna.set("punkte", 300);
        check("Datenbank: Wert geaendert", anna.whole("punkte") == 300, anna.whole("punkte") + "");

        check("Datenbank: Bester gefunden", spieler.top("punkte").is("name", "Anna"),
              spieler.top("punkte").text("name"));

        spieler.sort("punkte");
        check("Datenbank: sortiert, groesste zuerst",
              spieler.rows().get(0).is("name", "Anna") && spieler.rows().get(2).is("name", "Ben"),
              spieler.rows().get(0).text("name"));

        check("Datenbank: nach Wert geloescht", spieler.removeAll("lebt", false) == 1, "");
        check("Datenbank: zwei Zeilen uebrig", spieler.size() == 2, spieler.size() + "");

        try {
            anna.text("gibtesnicht");
            check("Datenbank: unbekannte Spalte meldet sich", false, "keine Ausnahme");
        } catch (IllegalArgumentException failure) {
            check("Datenbank: unbekannte Spalte meldet sich",
                  failure.getMessage().contains("gibtesnicht"), failure.getMessage());
        }

        db.drop("spieler");
        check("Datenbank: Tabelle entfernt", !db.has("spieler"), "");
    }

    static void databaseFile() {
        Database db = new Database();
        Table items = db.table("gegenstaende", "name", "wert");

        items.insert("Roter Kristall", 5);
        items.insert("Fackel", 1);

        Database copy = new Database();
        copy.read(db.write());

        Table back = copy.get("gegenstaende");

        check("Datenbank: Text hin und zurueck", back != null && back.size() == 2,
              back == null ? "fehlt" : back.size() + "");
        check("Datenbank: Leerzeichen im Wert bleiben",
              back.find("wert", 5).text("name").equals("Roter Kristall"),
              back.find("wert", 5).text("name"));
        check("Datenbank: Spalten bleiben",
              back.columns().equals(List.of("name", "wert")), back.columns() + "");

        try {
            Path file = Files.createTempFile("agej", ".db");

            check("Datenbank: gespeichert", db.save(file), "");

            Database loaded = new Database();

            check("Datenbank: geladen", loaded.load(file), "");
            check("Datenbank: Inhalt stimmt",
                  loaded.get("gegenstaende").find("name", "Fackel").whole("wert") == 1, "");
            check("Datenbank: fehlende Datei meldet false",
                  !new Database().load(Path.of("gibtesnicht.db")), "");

            Files.deleteIfExists(file);
        } catch (Exception failure) {
            check("Datenbank: Datei", false, failure.toString());
        }
    }

    static void names() {
        Scene scene = new Scene();

        scene.add(Mesh.cube(), Material.matt(1, 1, 1)).name("kiste");
        scene.add(Mesh.cube(), Material.matt(1, 1, 1)).name("lampe");

        check("Namen: Knoten gefunden", scene.find("lampe") != null, "");
        check("Namen: richtiger Knoten", scene.find("kiste") == scene.nodes().get(0), "");
        check("Namen: unbekannter Name ergibt null", scene.find("gibtesnicht") == null, "");
    }

    static void items() {
        Scene scene = new Scene();
        World world = new World(scene);

        Node node = scene.add(Mesh.cube(), Material.matt(1, 1, 1)).name("edelstein");
        boolean[] used = { false };

        Item stone = world.add(new Item("Kristall", 0, 1, -3).radius(0.5f).range(4.0f)
                .show(node)
                .onUse((item, where) -> used[0] = true));

        Vertex eye = new Vertex(0, 1, 0);
        Vertex ahead = new Vertex(0, 0, -1);

        check("Gegenstand: Strahl trifft", world.look(eye, ahead) == stone, "");
        check("Gegenstand: Strahl nach hinten trifft nicht",
              world.look(eye, new Vertex(0, 0, 1)) == null, "");
        check("Gegenstand: daneben trifft nicht",
              world.look(eye, new Vertex(1, 0, 0)) == null, "");

        stone.range = 2.0f;
        check("Gegenstand: ausserhalb der Reichweite trifft nicht",
              world.look(eye, ahead) == null, "");

        stone.range = 4.0f;
        stone.raycast = false;
        check("Gegenstand: Strahl abgeschaltet", world.look(eye, ahead) == null, "");

        stone.raycast = true;
        Item near = world.add(new Item("Fackel", 0, 1, -1).radius(0.5f).range(4.0f));

        check("Gegenstand: der naehere gewinnt", world.look(eye, ahead) == near, "");

        check("Gegenstand: in der Naehe gefunden",
              world.itemsAround(new Vertex(0, 1, -1), 0.6f).size() == 1, "");
        check("Gegenstand: ueber den Namen gefunden", world.item("Kristall") == stone, "");

        stone.use(world);
        check("Gegenstand: benutzt loest aus", used[0], "");

        stone.position = new Vertex(5, 1, 5);
        world.update(0.016f);
        check("Gegenstand: der Knoten folgt", near(node.position.x, 5.0f), node.position.x + "");

        world.remove(stone);
        check("Gegenstand: entfernt", world.items().size() == 1, world.items().size() + "");
        check("Gegenstand: Knoten ist aus der Szene", scene.nodes().isEmpty(), scene.nodes().size() + "");

        world.clear();
        check("Gegenstand: Leeren raeumt auf", world.items().isEmpty(), "");
    }

    static void itemsFromWorld() {
        Scene scene = new Scene();
        World world = new World(scene);

        new WorldFile().load(world, "default");

        check("Weltdatei: Knoten haben Namen", scene.find("kiste") != null, "");
        check("Weltdatei: ein Gegenstand", world.items().size() == 1, world.items().size() + "");

        Item stone = world.item("Kristall");

        check("Weltdatei: Gegenstand gefunden", stone != null, "");
        check("Weltdatei: Trefferradius gelesen", stone != null && near(stone.radius, 0.7f),
              stone == null ? "-" : stone.radius + "");
        check("Weltdatei: Reichweite gelesen", stone != null && near(stone.range, 4.0f),
              stone == null ? "-" : stone.range + "");
        check("Weltdatei: Gegenstand haengt am Knoten",
              stone != null && stone.node == scene.find("edelstein"), "");
    }

    static void multiplayer() {
        Multiplayer host = new Multiplayer().name("Gastgeber");
        Multiplayer guest = new Multiplayer().name("Gast");

        check("Mehrspieler: Server startet", host.host(0), "");

        int port = host.port();

        check("Mehrspieler: Gast verbindet sich", guest.join("127.0.0.1", port), "");
        check("Mehrspieler: beide laufen", host.running() && guest.running(), "");
        check("Mehrspieler: nur einer ist Gastgeber", host.hosting() && !guest.hosting(), "");
        check("Mehrspieler: eigene Kennung ist eindeutig", !host.id().equals(guest.id()), "");

        host.position(new Vertex(1, 2, 3));
        guest.position(new Vertex(-4, 0, 5));

        pump(host, guest, 40);

        check("Mehrspieler: Gastgeber sieht den Gast", host.count() == 1, host.count() + "");
        check("Mehrspieler: Gast sieht den Gastgeber", guest.count() == 1, guest.count() + "");

        Peer seen = guest.peers().isEmpty() ? null : guest.peers().get(0);

        check("Mehrspieler: Name kommt an", seen != null && seen.name.equals("Gastgeber"),
              seen == null ? "-" : seen.name);
        check("Mehrspieler: Ort kommt an",
              seen != null && near(seen.position.x, 1.0f) && near(seen.position.z, 3.0f),
              seen == null ? "-" : seen.position.x + " / " + seen.position.z);

        String[] heard = { "" };
        host.onMessage((from, message) -> heard[0] = from.name + ": " + message);

        guest.send("Kristall ist weg");
        pump(host, guest, 40);

        check("Mehrspieler: eigene Nachricht kommt an",
              heard[0].equals("Gast: Kristall ist weg"), heard[0]);

        guest.leave();
        check("Mehrspieler: Gast ist weg", !guest.running() && guest.count() == 0, "");

        for (int i = 0; i < 200; i++) {
            host.update(0.05f);
            sleep(2);
        }

        check("Mehrspieler: Gastgeber vergisst den Gast", host.count() == 0, host.count() + "");

        host.leave();
        check("Mehrspieler: Gastgeber ist aus", !host.running(), "");
    }

    static void pump(Multiplayer a, Multiplayer b, int rounds) {
        for (int i = 0; i < rounds; i++) {
            a.update(0.06f);
            b.update(0.06f);
            sleep(10);
        }
    }

    static void sleep(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    static boolean near(float a, float b) {
        return Math.abs(a - b) < 0.01f;
    }

    static void check(String name, boolean pass, String detail) {
        System.out.printf("  %-48s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
