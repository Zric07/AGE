package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.engine.database.Database;
import com.example.engine.database.Row;
import com.example.engine.database.Table;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Scene;

import static com.example.Check.*;

public class DatabaseTest {
    public static void run() {
        database();
        databaseFile();
        names();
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
}
