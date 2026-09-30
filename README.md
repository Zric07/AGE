# AGEJ

3D-Engine in Java (LWJGL, OpenGL 3.3 bis 4.6). Die Engine liegt in
`com.example.engine`, die Spiele in `com.example.game`:
*Ueberlebe die Nacht*, *Kristalle sammeln* und *Arena*.
Welches Spiel startet, steht in `com.example.game.Main`.

```
mvn compile exec:java     starten
mvn test                  alle Pruefungen (com.example.Tests)
mvn package               lauffaehiges Jar in target/
mvn compile exec:java -Dexec.mainClass=com.example.game.night.NightServer
                          eigener Server ohne Fenster (Port 7777)
mvn compile exec:java -Dexec.mainClass=com.example.game.EditorMain -Dexec.args=dorf
                          Editor (Welt, Formen, Animation, Zeitleiste, Oberflaeche)
mvn compile exec:java -Dexec.mainClass=com.example.game.AnimationEditorMain -Dexec.args=held
                          derselbe Editor, gleich im Bereich Animation
mvn compile exec:java -Dexec.mainClass=com.example.game.TestweltMain
                          Testwelt: Landschaft mit Tageszeit, Wetter, Regen, Gewitter
mvn compile exec:java -Dexec.mainClass=com.example.game.MenueDemoMain
                          Oberflaechen-Beispiel: Menue und Anzeige aus dem Editor
mvn compile exec:java -Dexec.mainClass=com.example.engine.online.MasterServer
                          Vermittlung (Serverliste, Spielersuche)
mvn compile exec:java -Dexec.mainClass=com.example.game.arena.ArenaServer
                          dedizierter Arena-Server
mvn package -Pbacken      Jar mit vorab gebackenen Texturen und Detailstufen
mvn verify -Pinstaller    Spiel mit eigener Java-Laufzeit in target/installer/
```

Eigenes Spiel bauen, Aufbau, Weltdateien und alle Bausteine:
[docs/HANDBUCH.md](docs/HANDBUCH.md)

Offene Landschaften mit Gelaende, Gras, Wald, Wasser, Tageszeit und
nachladenden Regionen: Kapitel 25 im Handbuch, Beispielwelt `landschaft`.

Testwelt (Kapitel 34): eine kleine Landschaft mit See, Mischwald,
Felskuppe und Kiesweg zum Ausprobieren. Tag und Nacht, Wolken, Regen mit
Spritzern, Ringen und Pfuetzen, Gewitter mit Blitz und Donner - alles per
Maus oder Tasten 1 bis 6. Gewachsene Baeume (`Trees`), Felsbrocken und
erzeugte Texturen fuer Wiese, Waldboden, Kies, Fels und Rinde.

Spielsysteme (Kapitel 27): Navigationsnetz statt Gitter, Verhaltensbaeume
fuer Gegner, Gamepad mit frei belegbarer Steuerung, Grafikstufen von
Niedrig bis Ultra mit Aufloesung, Vollbild und VSync, Deutsch und Englisch
zum Umschalten und eine Oberflaeche mit echtem Layout, Reitern und
Bedienung ohne Maus. Alles steht in einer fertigen Optionsseite.

Mehrspieler fuer Actionspiele (Kapitel 28): der Server entscheidet, der
Client sagt die eigene Bewegung voraus, fremde Spieler gleiten
dazwischen, Treffer werden in der Zeit zurueckgerechnet, Snapshots
schicken nur Aenderungen, und der Server schuetzt sich gegen
Schummeln. Ausprobieren: Arena, "Online eroeffnen".

Werkzeuge (Kapitel 29): Editor mit Auswahl, Verschieben, Drehen,
Skalieren, Raster, Rueckgaengig und Probespielen; Backen von Texturen
und Detailstufen beim Bauen; Neuladen von Shadern, Texturen, Sprachen
und Welten im laufenden Spiel; Leistungsanzeige auf `F3` mit
Prozessor- und Grafikzeiten, Speicher und Rucklern; Absturzberichte;
Installer mit eigener Java-Laufzeit; Arbeit auf mehrere Kerne verteilt
und kaum noch Muell pro Bild.

Moderne Grafik (Kapitel 30): Echtzeit-Streulicht, zeitliches
Hochskalieren mit dynamischer Aufloesung, AgX-Tonwerte, Texturen nur in
der noetigen Groesse (Rueckmeldung der Grafikkarte), Haut, Haare und Stoff
als eigene Oberflaechen und Tuch, das im Wind weht.

Werkzeuge fuer Welten und Filme (Kapitel 31): Gelaende im Editor mit
einem Klick anlegen (Huegel, Gebirge, Insel, Tal, Flachland), formen,
aufrauen und automatisch oder von Hand bemalen, Wasser und Gras direkt
einstellen, fluessige Vorschau mit Zwischenspeicher, Mehrfachauswahl mit Rahmen, wiederverwendbare Bauteile
(Prefabs), Materialeditor mit Vorschaukugel, Dateiuebersicht mit
Vorschaubildern, Zeitleiste fuer Zwischensequenzen mit Kamera,
Bewegungen, Animationen, Toenen, Untertiteln und Ereignissen, und
FBX-Import fuer gekaufte Modelle und Bewegungsaufnahmen.

Animation (Kapitel 32): Motion Matching setzt die Bewegung aus einer
langen Aufnahme zusammen - echte Anlaeufe, Stopps, Kurven und Wenden,
weich ueberblendet und an die gewuenschte Geschwindigkeit gebunden. Der
Bereich Animation im Editor zeigt Zustaende und Uebergaenge als Knotenbild, spielt
die Figur live ab (auch mit WASD) und speichert `/animations/<name>.anim`.

Online und Plattform (Kapitel 33): verschluesselte Verbindungen,
eigene Vermittlung mit Serverliste, Spielersuche nach Wertung und
Eintrittskarten, Verbindung durch Heimrouter (Lochstanzen, sonst
Weiterleitung, UPnP), dedizierte Server mit Konsole, Sprachchat mit
eigenem Codec (Teamfunk, Naehe, Sprechtaste V) und Steam-Anbindung fuer
Erfolge, Workshop und Cloud-Spielstaende, ohne Steam mit lokalem Ersatz.

Formen, Erweiterungen und Oberflaechen (Kapitel 35): der Pinsel formt
Gelaende und jedes Objekt (Kugel, Wuerfel, OBJ), neue Gelaende starten
leer und eben, Erweiterungen wie in Blender haengen Gras, Blumen,
Steine, Bueschen, Rauch, Feuer, Funken, Staub oder Blaetter an Objekte
(eigene Arten lassen sich wie Plugins anmelden), und im
Oberflaechen-Editor baut man Menues und Anzeigen per Ziehen und Ablegen.
Im Code holt `layout("hauptmenue")` die Oberflaeche, `onPress("spielen",
...)` verbindet Knoepfe mit Funktionen.

Ein Editor fuer alles (Kapitel 29): Welt, Gelaende, Animation und
Zeitleiste als Bereiche in einem Fenster, Menues statt Tastenkombinationen,
Tab wechselt zwischen Mauszeiger und Kamera, Szene nach Gruppen mit Suche,
Eigenschaften als Zahlenfelder, Hinweise beim Draufzeigen und eine
Einfuehrung beim ersten Start.
