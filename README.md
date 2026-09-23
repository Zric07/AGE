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
```

Eigenes Spiel bauen, Aufbau, Weltdateien und alle Bausteine:
[docs/HANDBUCH.md](docs/HANDBUCH.md)

Offene Landschaften mit Gelaende, Gras, Wald, Wasser, Tageszeit und
nachladenden Regionen: Kapitel 25 im Handbuch, Beispielwelt `landschaft`.
