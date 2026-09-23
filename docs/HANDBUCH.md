# AGEJ - Handbuch

AGEJ ist eine kleine 3D-Engine in Java mit OpenGL (LWJGL). Sie laeuft ab
OpenGL 3.3 und nutzt bis OpenGL 4.6, was die Grafikkarte kann (Kapitel 24).
Das Projekt ist in zwei Teile getrennt:

* **Engine** (`com.example.engine`) - die Bibliothek. Fenster, Bild,
  Physik, Oberflaeche, Ton, Netz, Speichern. Sie weiss nichts von
  einem bestimmten Spiel und tut nichts von allein.
* **Spiele** (`com.example.game`) - hier entstehen die Spiele. Jedes
  Spiel ist ein eigenes Paket und benutzt nur, was es aus der Engine
  braucht.

Drei Spiele liegen schon bei:

| Spiel | Paket | zeigt |
|-------|-------|-------|
| Ueberlebe die Nacht | `game.night` | grosses Spiel: Menues, Mehrspieler, Karten, Musik |
| Kristalle sammeln | `game.collector` | kleinstes Spiel: Welt, Spieler, Gegenstaende, Anzeige |
| Arena | `game.arena` | Gegner in Wellen, Leben, Schiessen, Hauptmenue, Pause, Einblendungen |

```
mvn compile exec:java     starten (com.example.game.Main)
mvn test                  alle Pruefungen (com.example.Tests)
mvn package               lauffaehiges Jar in target/
```

---

## 1. Der Aufbau

```
AGEJ/
  pom.xml
  README.md
  docs/HANDBUCH.md
  src/main/java/com/example/
      engine/               die Engine - hier aendert ein Spiel nichts
      game/                 die Spiele
          Main.java         waehlt, welches Spiel startet
          night/            Ueberlebe die Nacht
          collector/        Kristalle sammeln
          arena/            Arena
  src/main/resources/       shaders/, worlds/, models/, sounds/, music/
  src/test/java/            Pruefungen
```

```
engine                 Game (Grundklasse fuer Spiele), Key (Tastennamen)
engine.math            Vertex, Matrix
engine.mesh            Mesh (Formen, OBJ laden), Rig (gewichtete Gliedmasse)
engine.scene           Scene, Node, Material, Light, ParticleKind
engine.render          Renderer, Camera, Cascades, ShadowMap, PointShadow,
                       Ssao, Sky, EnvMap, Particles, PostProcess, Frustum,
                       FullScreen, Shader, GlError, Profiler, Gpu, GpuCulling,
                       Modern (OpenGL 4.3+), StreamRing, ShaderCache, IrradianceVolume,
                       ProbeSchedule, SceneWatch, Reflections, AutoExposure,
                       ColorGrade, MotionBlur, Textures, TextureStreamer,
                       TextureData, TextureCache, BlockCompress, Ktx2
engine.model           Model (glTF laden), Actor (Figur in der Szene, Animationen)
engine.anim            Bone, Skeleton, BoneTrack, Clip (Skelett von Hand)
engine.world           World, WorldFile, WorldLoader, Player, Body, Physics,
                       Collider, Ray, Hit, Mob, PathFinder, Item, Inventory,
                       Health, Emitter, Animation, GameState, SaveGame,
                       Settings
engine.database        Database, Table, Row
engine.ui              Window, Input, Gui, Menus, Theme, Frame, Widget, Label,
                       Button, TextField, Checkbox, Radio, RadioGroup,
                       Slider, Dropdown, Bar, Text, FontAtlas
engine.audio           Audio, Voice, Bus, Sound, SoundEvent, Music, Wav,
                       SoundSpot, ReverbZone
engine.net             Multiplayer, GameServer, Member, Room, Peer, LanGame,
                       Lan, Client, Connection, Text
```

**Die Richtung ist fest:** `game` darf alles aus `engine` benutzen,
`engine` benutzt nie etwas aus `game`. Braucht ein Spiel etwas, das
es noch nicht gibt, schreibt man es zuerst im eigenen Spielpaket.
Erst wenn es mehrere Spiele brauchen koennten und es nichts
Spielbestimmtes mehr enthaelt, wandert es in die Engine.

**Pruefungen.** `Tests` startet alle Gruppen nacheinander:
`PhysicsTest`, `UiTest`, `WorldTest`, `GameTest`, `AnimTest`,
`RenderTest`, `NetTest`, `DatabaseTest`, `AudioTest`, `NightTest`.
Gemeinsame Hilfen (`check`, `near`, `sleep`) stehen in `Check`.

---

## 2. Ein eigenes Spiel in vier Schritten

### Schritt 1: Paket und Klasse

Neuer Ordner `src/main/java/com/example/game/meinspiel/`, darin
`MeinSpiel.java`. Die Klasse erbt von `Game`:

```java
package com.example.game.meinspiel;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.math.Vertex;
import com.example.engine.world.Player;

public class MeinSpiel extends Game {
    private Player player;

    public MeinSpiel() {
        super("Mein Spiel", 1280, 720);
    }

    @Override
    protected void start() {
        Vertex start = load("default");
        player = world.player(new Player(start.x, start.y, start.z));
        input.cursorFree(false);
    }

    @Override
    protected void update(float dt) {
        if (pressed(Key.ESCAPE)) {
            quit();
        }
        lookAround(player);
    }

    @Override
    protected void fixedUpdate(float dt) {
        walk(player);
        simulate(dt);
    }
}
```

Das ist schon ein spielbares Spiel: man laeuft mit W A S D durch die
Welt `default`, schaut mit der Maus, springt mit der Leertaste.

### Schritt 2: in `Main` eintragen

```java
public static void main(String[] args) {
    try {
        new MeinSpiel().run();
    } catch (Exception e) {
        System.err.println("AGEJ konnte nicht laufen: " + e);
    }
}
```

`Main` startet genau ein Spiel. Zum Wechseln nur die Zeile mit `new`
tauschen: `new NightGame()`, `new Collector()`, `new Arena()`.

### Schritt 3: verstehen, wann was laeuft

`run()` macht immer dasselbe:

```
Fenster oeffnen, Renderer, Oberflaeche und Ton starten
start()                  einmal: Welt laden, Dinge aufstellen, Anzeige bauen
Licht und Schatten backen
Schleife, solange das Fenster offen ist:
    update(dt)           einmal je Bild: Tasten, Maus, Kamera, Anzeige
    fixedUpdate(1/60)    0 bis 5 mal je Bild: Bewegung, Physik, Regeln
    Bild zeichnen
stop()                   einmal: speichern, Verbindungen schliessen
alles freigeben
```

**Faustregel:** Was vom Tempo abhaengt (laufen, fallen, Gegner, Zeit
herunterzaehlen) gehoert in `fixedUpdate`. Was nur einmal auf einen
Tastendruck reagiert oder nur etwas anzeigt, gehoert in `update`.
So laeuft das Spiel auf jedem Rechner gleich schnell.

### Schritt 4: was `Game` schon mitbringt

Felder, die man einfach benutzt:

| Feld | ist |
|------|-----|
| `scene` | alles Sichtbare: Formen, Lichter, Sonne, Himmel |
| `world` | alles Spielbare: Spieler, Waende, Gegner, Gegenstaende |
| `camera` | die Kamera |
| `renderer` | zeichnet die Szene, Teilchen |
| `menus` | Seiten und Einblendungen mit Navigation (Kapitel 3) |
| `gui` | Oberflaeche von Hand (Rahmen, Knoepfe, Text) |
| `audio` | Geraeusche |
| `input` | Tastatur und Maus |
| `window` | das Fenster |

Hilfen:

| Aufruf | macht |
|--------|-------|
| `load("name")` | liest `worlds/name.world`, gibt den Startpunkt zurueck |
| `bake()` | Licht und Schatten neu backen (nach Aenderungen an der Welt) |
| `key(Key.W)` | Taste gerade gedrueckt? |
| `pressed(Key.E)` | Taste in diesem Bild **neu** gedrueckt? (einmal je Druck) |
| `clicked()` | linke Maustaste neu gedrueckt (nur bei gefangenem Mauszeiger) |
| `walk(player)` | W A S D, Umschalt rennen, Strg ducken, Leertaste springen |
| `lookAround(player)` | Maus dreht die Kamera, Kamera sitzt am Kopf des Spielers |
| `simulate(dt)` | Physik, Gegner, Gegenstaende und Teilchen einen Schritt weiter |
| `quit()` | Spiel beenden |

`Key` kennt `A` bis `Z`, `NUM_0` bis `NUM_9`, `SPACE`, `ENTER`,
`ESCAPE`, `TAB`, `SHIFT`, `CONTROL`, `ALT`, die Pfeile `UP DOWN LEFT
RIGHT` und `F1` bis `F4`.

`input.cursorFree(false)` faengt den Mauszeiger fuer das Umsehen,
`input.cursorFree(true)` gibt ihn frei. Mit Seiten aus `menus` passiert
das von selbst (Kapitel 3). Solange er frei
ist, tun `walk`, `lookAround` und `clicked` nichts - so laeuft man
nicht weiter, waehrend man im Menue klickt.

Wer eine Hilfe nicht mag, ruft sie einfach nicht auf und schreibt
es selbst, z. B. eine eigene Steuerung statt `walk`.

---

## 3. Bausteine: was man wofuer nimmt

Jedes Rezept steht fuer sich und gehoert in `start`, `update` oder
`fixedUpdate` eines Spiels.

### Welt

Am einfachsten ueber eine Weltdatei (Kapitel 7): Boden, Waende,
Lichter, Himmel und Startpunkte stehen dort, `load("name")` baut
alles auf. Von Hand geht es auch:

```java
world.ground(30.0f);                                   // Boden 60 x 60 m
scene.add(Mesh.plane(1, 60.0f), Material.matt(0.4f, 0.4f, 0.4f));

world.add(Collider.box(new Vertex(0, 1, 5), new Vertex(3, 1, 0.2f)));
scene.add(Mesh.cube(), Material.matt(0.7f, 0.7f, 0.7f))
        .position(0, 1, 5).scale(6.0f, 2.0f, 0.4f);   // Wand: sichtbar + fest
```

Merke: `scene.add` macht etwas **sichtbar**, `world.add(Collider...)`
macht es **fest**. Eine Wand braucht beides.

Fuer weite Landschaften mit Bergen, Gras, Baeumen und See gibt es
`Terrain`, `Water` und `Planting` (Kapitel 25).

### Licht und Himmel

Jede Welt hat ein Hauptlicht: tagsueber die Sonne, nachts den Mond.
Beide stehen sichtbar am Himmel und werfen die grossen Schatten.

```java
scene.sun(-0.4f, -0.8f, -0.3f, 3.0f);     // Tag: Richtung, Staerke
scene.moon(-0.3f, -0.6f, -0.7f, 0.3f);    // oder Nacht: kuehles Licht, Sterne
scene.fog = 0.02f;                        // etwas Nebel fuer Tiefe
scene.sky(new Vertex(0.6f, 0.7f, 0.85f), new Vertex(0.25f, 0.45f, 0.75f),
          new Vertex(0.35f, 0.33f, 0.30f));
scene.addLight(0, 2.5f, 0, 25, 13, 5.5f, 9);        // Lampe: Ort, Farbe (hell), Reichweite
```

**Taschenlampe (Lichtkegel):**

```java
Light lampe = scene.addSpot(0, 0, 0,  0, 0, -1,  14, 13, 11,  18, 24);
                                // Ort, Richtung, Farbe, Reichweite, Oeffnungswinkel
lampe.softness = 0.45f;         // weicher Rand
```

In `update`:

```java
lampe.aim(camera.position.add(camera.right().mul(0.2f)), camera.forward());
if (pressed(Key.F)) {
    lampe.enabled = !lampe.enabled;
}
```

**Echter Himmel mit Tageszeit** statt fester Sonne (Kapitel 25):

```java
scene.time(9.5f);            // 9:30 Uhr: Sonne, Himmelsfarbe und Nebelfarbe folgen daraus
scene.dayLength = 24 * 60;   // ein ganzer Tag dauert 24 Minuten; 0 = Zeit steht
scene.clouds = 0.4f;         // Wolken 0..1
```

Lampen kann man beliebig viele aufstellen; Einzelheiten in Kapitel 23.
Bewegt man Lampen oder Taschenlampen, braucht man nichts neu zu backen.
Nach grossen Aenderungen an Waenden `bake()` aufrufen, damit das
indirekte Licht stimmt - in `start()` ist das nicht noetig.

### Spieler

```java
player = world.player(new Player(start.x, start.y, start.z));
player.walkSpeed = 3.0f;
player.sprintSpeed = 6.0f;
player.jumpHeight = 1.2f;
```

In `fixedUpdate`: `walk(player)` und `simulate(dt)`,
in `update`: `lookAround(player)`.

### Gegenstaende zum Aufheben

```java
world.add(new Item("Schluessel", 3, 0.5f, 2)
        .show(scene.add(Mesh.sphere(8, 12), Material.matt(1, 0.8f, 0.2f))
                   .position(3, 0.5f, 2).scale(0.2f)));
```

Aufheben mit Blick darauf:

```java
if (pressed(Key.E)) {
    Item seen = world.look(camera.position, camera.forward());
    if (seen != null) {
        player.inventory.take(world, seen);
    }
}
```

Abfragen: `player.inventory.has("Schluessel")`, `size()`, `full()`.
Ein Gegenstand kann auch etwas tun: `.onUse((item, w) -> ...)`.

### Leben und Schaden

```java
player.health.max(100).armour(0.2f).regeneration(2.0f);
player.health.onDeath((health, amount) -> zeigeVerloren());
player.health.damage(15);
player.health.heal(10);
```

`player.health.alive()` und `fraction()` (0 bis 1, fuer Balken).

### Figuren und Modelle

```java
Actor tuer = Model.load("/models/tuer.glb").spawn(scene).position(0, 0, -5);
tuer.play("Oeffnen", false);
```

Alles ueber Modelle, Animationen und Knochen steht in Kapitel 13.

### Gegner

```java
world.bakePath(20.0f, 0.5f, 0.5f);         // einmal: Wegenetz fuer Gegner

Mob gegner = new Mob(8, 0, 8).name("Wache");
gegner.speed = 2.5f;
gegner.show(scene.add(Mesh.capsule(1.4f, 0.35f, 12, 6), Material.matt(0.8f, 0.1f, 0.1f)));
gegner.patrol(new Vertex(8, 0, 8), new Vertex(-8, 0, 8));
gegner.behaviour((mob, w, dt) -> mob.think(w, player.body.position, dt));
gegner.onAttack((mob, schaden) -> player.health.damage(schaden));
world.spawn(gegner);
```

`think` erledigt Streife, Sehen, Verfolgen und Angreifen. Wer anderes
Verhalten will, schreibt in `behaviour` etwas eigenes, z. B.
`mob.walkTowards(ziel, dt)`. Treffen: `gegner.hurt(5)`, entfernen:
`world.remove(gegner)`. Alle Gegner: `world.mobs()`.

### Bereiche (Ziel, Falle, Schalter)

```java
Collider ziel = world.add(Collider.zone(new Vertex(0, 1, -20), new Vertex(2, 1, 2)));
ziel.name = "ziel";
```

In `fixedUpdate` abfragen:

```java
for (Collider c : world.triggersAt(player.body.position, 0.4f)) {
    if (c.name.equals("ziel")) {
        gewonnen = true;
    }
}
```

### Menues, Seiten und Einblendungen

Die Engine kennt zwei Arten von Oberflaeche. Beide baut man ueber das
Feld `menus`, das jedes Spiel von `Game` bekommt:

| Art | Aufruf | ist | Beispiele |
|-----|--------|-----|-----------|
| **Seite** | `menus.page("name")` | fuellt den Bildschirm, immer nur eine zugleich | Hauptmenue, Einstellungen, Pause, Verloren |
| **Einblendung** (Overlay) | `menus.overlay("name")` | liegt ueber dem Spiel, beliebig viele zugleich | Lebensbalken, Punkte, Fadenkreuz, roter Blitz |

**Seiten bauen.** `page` gibt einen Rahmen zurueck, der schon den
ganzen Bildschirm fuellt, deckend gefaerbt ist und eine mittige
Spalte (460 Pixel) hat. Man stapelt nur noch hinein:

```java
Frame start = menus.page("start");
start.stack(new Label("MEIN SPIEL").centred(true).size(2.2f));
start.stack(new Button("Spielen").onPress(menus::close));
start.stack(new Button("Einstellungen").onPress(() -> menus.show("optionen")));
start.stack(new Button("Beenden").onPress(this::quit));

Frame optionen = menus.page("optionen");
optionen.stack(new Slider("Sichtfeld", 40, 110).onChange(v -> camera.fieldOfView = v));
optionen.stack(new Button("Zurueck").onPress(menus::back));
```

**Navigieren.** Mehr als diese Aufrufe braucht es nicht:

| Aufruf | macht |
|--------|-------|
| `menus.show("name")` | wechselt zu dieser Seite und merkt sich die vorige |
| `menus.back()` | eine Seite zurueck; gibt es keine, ist das Menue zu und man spielt |
| `menus.close()` | alle Seiten zu, zurueck ins Spiel |
| `menus.isOpen()` | ist gerade eine Seite offen? |
| `menus.current()` | Name der offenen Seite oder `null` |

**Mauszeiger von selbst.** Sobald ein Spiel Seiten hat, kuemmert sich
`Game` um den Zeiger: ist eine Seite offen, ist er frei zum Klicken;
ist keine offen, ist er gefangen zum Umsehen. `input.cursorFree(...)`
braucht man dann nicht mehr.

**Das Spiel anhalten.** Waehrend eine Seite offen ist, soll die Welt
meist stehen:

```java
@Override
protected void fixedUpdate(float dt) {
    if (menus.isOpen()) {
        return;
    }
    walk(player);
    simulate(dt);
}
```

**Pause mit Esc.** Eine Seite darf auch durchscheinend sein, dann sieht
man das Spiel dahinter:

```java
Frame pause = menus.page("pause").column(340).colour(0, 0, 0, 0.6f);
pause.stack(new Button("Weiter").onPress(menus::close));
pause.stack(new Button("Hauptmenue").onPress(() -> menus.show("start")));
```

```java
if (pressed(Key.ESCAPE)) {
    if (!menus.isOpen()) {
        menus.show("pause");
    } else if (menus.current().equals("pause")) {
        menus.close();
    }
}
```

**Einblendungen.** Sie bleiben, bis man sie ausschaltet. Solange eine
Seite offen ist, werden sie von selbst versteckt und danach wieder
gezeigt.

```java
Frame hud = menus.overlay("hud");
hud.at(24, 24);
hud.size(320, 0);
Bar leben = hud.stack(new Bar("Leben").fraction(1));
Label punkte = hud.stack(new Label("Punkte: 0"));
hud.fitHeight();
menus.open("hud");
```

In `update`: `leben.fraction(player.health.fraction());`,
`punkte.caption = "Punkte: " + zahl;`.

| Aufruf | macht |
|--------|-------|
| `menus.open("name")` / `hide("name")` | einschalten / ausschalten |
| `menus.toggle("name")` | umschalten, z. B. Karte auf Taste M |
| `menus.showOverlay("name", bedingung)` | an, solange die Bedingung stimmt |
| `menus.isShown("name")` | ist sie eingeschaltet? |

Ein Fadenkreuz ist eine kleine, mittige Einblendung, ein roter
Treffer-Blitz eine bildschirmfuellende, durchsichtige:

```java
Frame kreuz = menus.overlay("kreuz");
kreuz.size(5, 5);
kreuz.centred();
kreuz.colour(1, 1, 1, 0.6f);

Frame blitz = menus.overlay("blitz");
blitz.fullscreen = true;
blitz.colour(0.8f, 0.0f, 0.0f, 0.3f);
```

**Ein Fenster zu einer Seite dazu.** `menus.panel("start", rahmen)`
haengt einen weiteren Rahmen an eine Seite, z. B. eine Kartenauswahl
rechts neben dem Hauptmenue. Er erscheint und verschwindet mit ihr;
derselbe Rahmen darf an mehreren Seiten haengen.

**Gut aufteilen.** Bei vielen Seiten baut man alle in einer eigenen
Klasse im Spielordner, so wie `game/night/Screens.java`: der
Konstruktor legt alle Seiten und Einblendungen an, die Spielklasse
ruft nur noch `menus.show(...)`. `game/arena/Arena.java` zeigt alles
zusammen in einer Klasse: Hauptmenue, Steuerung mit Zurueck, Pause,
Verloren-Seite und Lebensanzeige.

Welche Bausteine in einen Rahmen passen (Schieberegler,
Auswahllisten, Textfelder, Haken) steht in Kapitel 11.

### Ton und Musik

```java
Sound sprung = audio.load("/sounds/sprung.wav");
audio.play(sprung, 0.8f);
audio.playAt(sprung, new Vertex(3, 0, 2), 1.0f);   // kommt von dort

Music musik = audio.music("/music/ruhe.wav").volume(0.4f).loop(true);
audio.playMusic(musik, 1.0f);                      // in stop(): musik.stop(0.5f)
```

Mehr in Kapitel 15: Raumklang, Hall, Varianten, Lautstaerke je Bus.

### Teilchen

```java
world.add(Emitter.fire(new Vertex(0, 0.1f, 0), 1.0f));     // Flammen
world.add(Emitter.smoke(new Vertex(0, 1.0f, 0), 1.0f));    // Rauch darueber
world.add(Emitter.sparks(new Vertex(2, 1, 0), new Vertex(1, 3, 0), 40));
```

`simulate(dt)` gibt die neuen Teilchen aus, alles Weitere rechnet die
Grafikkarte (Kapitel 14).

### Zeit, Runden, Punkte

Das sind einfache Felder im Spiel selbst:

```java
private float zeit = 60.0f;

@Override
protected void fixedUpdate(float dt) {
    zeit -= dt;
    if (zeit <= 0) {
        vorbei = true;
    }
}
```

### Speichern

```java
Settings settings = new Settings();
settings.register("sichtfeld", () -> camera.fieldOfView, v -> camera.fieldOfView = v);
settings.load(Path.of("meinspiel.cfg"));   // in start()
settings.save(Path.of("meinspiel.cfg"));   // in stop()
```

Fuer Spielstaende `SaveGame`, fuer Tabellen (Bestenliste, Freischaltungen)
`Database` - Kapitel 22 und 18.

### Mehrspieler

`Multiplayer` (Kapitel 19) fuer die Spieler, `GameServer` fuer
eigene Server. LAN mit `host` und `search`, online mit `join` auf
einen Server, Raeume mit `enter`. In `update` einmal `net.update(dt)`
aufrufen, in `stop` `net.leave()`.

---

## 4. Verschiedene Spielarten

So setzt man die Bausteine zu Spielen zusammen. Jede Zeile nennt die
Teile, die man braucht; der Rest bleibt weg.

| Spielart | Bausteine | Vorbild |
|----------|-----------|---------|
| Sammeln / Erkunden | Welt, Spieler, Gegenstaende, Einblendung | `game.collector` |
| Wellen-Kampf | Welt, Spieler, Gegner, Leben, `clicked()`, Menues mit Pause | `game.arena` |
| Horror / Verstecken | Welt bei Nacht mit Nebel, Taschenlampe (`addSpot`), Gegner mit `think`, Herzschlag ueber `audio` | `game.night` |
| Parkour / Hindernislauf | Welt, Spieler, Bereiche (`zone`) fuer Ziel und Fallen, Zeit | Rezept "Bereiche" |
| Raetsel / Escape-Room | Gegenstaende mit `onUse`, `inventory.has`, Bereiche als Tueren | Rezepte "Gegenstaende", "Bereiche" |
| Mehrspieler im LAN | `Multiplayer.host` + `search`, Raumleiter entscheidet | `game.night` |
| Online mit Raeumen | eigener `GameServer` mit `rooms(true)`, Spieler mit `join` + `enter` | `game.night.NightServer` |
| Online, eine Welt fuer alle | `GameServer` mit `rooms(false)`, Regeln im Server (`onMessage`) | Kapitel 19 |

**Parkour in kurz:**

```java
@Override
protected void start() {
    Vertex start = load("default");
    player = world.player(new Player(start.x, start.y, start.z));
    Collider ziel = world.add(Collider.zone(new Vertex(0, 1, -20), new Vertex(2, 1, 2)));
    ziel.name = "ziel";
    Collider lava = world.add(Collider.zone(new Vertex(0, -0.5f, -10), new Vertex(4, 0.5f, 2)));
    lava.name = "lava";
    input.cursorFree(false);
}

@Override
protected void fixedUpdate(float dt) {
    walk(player);
    simulate(dt);
    zeit += dt;

    for (Collider c : world.triggersAt(player.body.position, 0.4f)) {
        if (c.name.equals("lava")) {
            player.body.position = new Vertex(start.x, start.y, start.z);
        }
        if (c.name.equals("ziel")) {
            anzeige.caption = "Geschafft in " + (int) zeit + " s";
        }
    }
}
```

---

## 5. Regeln fuer sauberen Spielcode

* **Ein Spiel, ein Paket.** Alles, was nur ein Spiel braucht, liegt
  in `game/<spiel>/`. Nie in `engine/` Spielregeln schreiben.
* **Nichts in `engine/` aendern, um ein Spiel zu bauen.** Reicht die
  Engine nicht, erst im Spiel loesen; spaeter verallgemeinern.
* **Grosse Spiele aufteilen.** Die Spielklasse steuert nur den Ablauf.
  Regeln (wer gewinnt, Zeit, Punkte) in eine eigene Klasse ohne
  Grafik - dann laesst sie sich pruefen (`Match` und `NightTest`).
  Menues in eine eigene Klasse (`Screens`), Geraeusche in eine
  eigene Klasse (`NightSounds`).
* **Bewegung in `fixedUpdate`, Tasten und Anzeige in `update`.**
* **`pressed` fuer einmalige Aktionen**, `key` nur fuer Dinge, die
  laufen, solange die Taste unten ist.
* **Aufraeumen:** was man in `start` oeffnet (Musik, Netz, Dateien),
  in `stop` schliessen. Entfernte Formen mit `mesh.destroy()` freigeben,
  wenn sie nicht mehr gebraucht werden.
* **Neue Welten** als Datei unter `resources/worlds/` statt als
  langer Java-Code - das ist kuerzer und leichter zu aendern.
* **Keine eigenen Schleifen, kein eigenes Fenster.** `Game.run()`
  macht beides; ein Spiel fuellt nur `start`, `update`, `fixedUpdate`
  und `stop`.

---

## 6. Ein Ding in die Szene stellen

Die Schattierung passiert von selbst, man gibt nur Form und Material an.

```java
Node kiste = scene.add(Mesh.roundedCube(1.0f, 0.10f, 6),
                       Material.matt(0.8f, 0.3f, 0.1f));
kiste.position(0.0f, 0.5f, 0.0f).scale(1.2f);
```

Fertige Formen: `Mesh.plane(teilung, groesse)`, `cube()`,
`roundedCube(groesse, radius, teilung)`, `sphere(ringe, segmente)`,
`capsule(laenge, radius, segmente, ringe)`,
`loadObj("/models/kristall.obj")`.

**Viele gleiche Dinge: Form und Material teilen.** Dinge mit derselben
Form *und* demselben Material zeichnet die Engine in einem einzigen
Aufruf (Kapitel 24). Deshalb die Form einmal bauen und wiederverwenden,
nicht fuer jedes Ding neu:

```java
Mesh stein = Mesh.sphere(12, 16);
Material grau = Material.matt(0.4f, 0.4f, 0.42f);

for (int i = 0; i < 2000; i++) {
    scene.add(stein, grau).position(x[i], 0.1f, z[i]).scale(0.3f);   // ein Aufruf fuer alle
}
```

**Materialien aus Werten.** Ohne Texturen besteht ein Material aus
Werten:

```java
Material metall = new Material(new Vertex(0.95f, 0.93f, 0.88f), 1.0f, 0.35f);
                               // Grundfarbe, metallisch, Rauheit
metall.specular(0.5f);         // wie stark ein Nichtmetall spiegelt
metall.emissive = new Vertex(0, 0, 0);
metall.alpha = 1.0f;
```

Fertig gibt es `Material.matt(r, g, b)` (nicht metallisch,
Rauheit 0.9, `specular` 0.35). Dazu kommen `clearcoat(...)` und
`glass(...)`, siehe Kapitel 23.

### Texturen

Fuer echtes Aussehen bekommt ein Material Bilder: Farbe, Normalen
(feine Unebenheiten), Rauheit, Metall, Verdeckung (AO), Leuchten und
Deckkraft. Man legt dafuer **einen Ordner je Material** unter
`src/main/resources/textures/` an und wirft die Bilder hinein - so, wie
sie von den Seiten kommen:

```
src/main/resources/textures/
    holzboden/
        WoodFloor041_2K-JPG_Color.jpg
        WoodFloor041_2K-JPG_NormalGL.jpg
        WoodFloor041_2K-JPG_Roughness.jpg
        WoodFloor041_2K-JPG_AmbientOcclusion.jpg
        WoodFloor041_2K-JPG_Displacement.jpg      (wird uebergangen)
```

```java
Material boden = Material.textured("holzboden");
scene.add(Mesh.plane(1, 10.0f), boden.tiling(8));
```

Die Engine erkennt die Art am Dateinamen. Kostenlose Texturen ohne
Lizenzpflicht (CC0) gibt es bei **ambientCG** (ambientcg.com) und
**Poly Haven** (polyhaven.com); beide Namensweisen werden verstanden:

| Art | erkannte Namen (Ende des Dateinamens) |
|-----|------------------------------|
| Farbe | `Color`, `Albedo`, `BaseColor`, `diff`, `Diffuse` |
| Normalen | `NormalGL`, `nor_gl` (bevorzugt), `NormalDX`, `nor_dx`, `Normal` |
| Rauheit | `Roughness`, `rough` |
| Metall | `Metalness`, `Metallic`, `metal` |
| Verdeckung | `AmbientOcclusion`, `AO`, `Occlusion` |
| alles drei in einem | `arm`, `orm` (Rot = AO, Gruen = Rauheit, Blau = Metall) |
| Leuchten | `Emission`, `Emissive` |
| Deckkraft | `Opacity`, `Alpha`, `Mask` |

PNG und JPG gehen. Normalen im DirectX-Format werden beim Laden
umgerechnet. Hoehenkarten (`Displacement`, `Height`) werden nicht
genutzt.

**Werte und Bilder zusammen.** Ein Bild ersetzt den Wert nicht, es
wird mit ihm malgenommen: Farbe mal Farbbild, Rauheit mal
Rauheitsbild. `Material.textured` stellt die Werte darum auf 1.
Danach kann man nachsteuern:

```java
Material stein = Material.textured("pflaster");
stein.albedo = new Vertex(0.9f, 0.85f, 0.8f);   // etwas waermer faerben
stein.roughness = 0.8f;                          // insgesamt glatter
stein.normalStrength = 1.5f;                     // Relief staerker
```

**Kacheln.** `tiling(4)` wiederholt das Bild viermal auf der Form,
`tiling(4, 2)` getrennt in beide Richtungen.

**Weltbezogen (triplanar).** Waende und Boeden aus gestreckten Wuerfeln
verzerren das Bild. `triplanar(2.0f)` legt es stattdessen von drei
Seiten in Weltmetern auf: ein Bild deckt 2 x 2 Meter, egal wie gross die
Form ist. Ideal fuer Level aus Kisten und Platten. Bewegte Dinge
nehmen besser `tiling`, sonst wandert das Bild ueber sie.

**Ausschneiden (Blaetter, Zaeune, Gitter).** Hat ein Ordner ein
Deckkraftbild oder die Farbe einen Alphakanal, schneidet
`cutout(0.5f)` alles unter 50 % weg - auch im Schatten. Solche Formen
werden von beiden Seiten gezeichnet.

**Einzelne Bilder von Hand:**

```java
Material m = new Material(new Vertex(1, 1, 1), 0.0f, 1.0f)
        .map("farbe", "/textures/eigen/farbe.png")
        .map("normal", "/textures/eigen/normal.png")
        .map("rauheit", "/textures/eigen/rau.png");
```

Arten fuer `map`: `farbe`, `deckkraft`, `normal`, `orm`, `ao`,
`rauheit`, `metall`, `leucht`.

**Gute Groesse:** 1K (1024) fuer kleine Dinge, 2K fuer Boeden und
Waende. 4K kostet viel Speicher und bringt aus Spielerhoehe kaum
etwas. Jedes Bild wird einmal geladen und von allen Materialien
geteilt; beim Wechsel der Welt fallen nicht mehr gebrauchte Bilder weg.

---

## 7. Die Weltdatei

Eine Welt ist eine Textdatei unter `src/main/resources/worlds/`.
`WorldFile` liest sie, `WorldLoader` liest sie im Hintergrund.
Zeilen mit `#` sind Kommentare.

```
sky       horizont r g b   zenit r g b   boden r g b
sun       richtung x y z   staerke     Sonne als Hauptlicht (Tag)
moon      richtung x y z   staerke     Mond als Hauptlicht (Nacht, kuehles Licht, Sterne)
fog       dichte [r g b]               Nebel; ohne Farbe nimmt er die Horizontfarbe
probe     x y z                  mehrfach erlaubt, hoechstens 4 wirken
probebox  <min x y z> <max x y z>    Kasten fuer die Spiegelung
player    x y z
spawn     x y z                      Startpunkt, bis zu vier je Karte
gravity   wert
cascades  1..3                       Stufen der Sonnenschatten
shadows   0..4                       wie viele Lampen Schatten werfen (die naechsten)
volumetric <wert>                    Lichtstrahlen im Nebel, 0 = aus (braucht fog)
view      <meter>                    Sichtweite, Standard 100 (grosse Welten: 300 bis 1000)
dof       <staerke 0..1> [fokus]     Tiefenunschaerfe; ohne Fokus stellt sie selbst scharf
reflection <wert>                    Staerke der Spiegelung
exposure  <wert>                     Belichtung
bloom     <wert>                     Staerke des Ueberstrahlens
autoexposure [on|off] [heller dunkler]   Belichtung passt sich an wie ein Auge;
                                     Tempo je Sekunde, Standard 3 (heller) und 1 (dunkler)
grade     <saettigung> <kontrast> [waerme] [toenung]   Farbabstimmung, 1 1 0 0 = neutral
lut       <bild.png>                 Farbtabelle (Breite = Hoehe x Hoehe, etwa 1024 x 32)
motionblur <0..1>                    Bewegungsunschaerfe
rain      <0..1>                     die ganze Welt nass: dunkler, glaenzend, spiegelt

material  <name> <r g b> <metallisch> <rauheit> [leucht r g b]
specular  <0..1>                     auf das zuletzt genannte material
clearcoat <staerke> <rauheit>        auf das zuletzt genannte material
glass     <brechung> <dicke> [absorb r g b]   auf das zuletzt genannte material
texture   <ordner>                   Texturen aus textures/<ordner>/ auf das material
tiling    <u> [v]                    Wiederholungen der Texturen
triplanar <meter>                    Texturen weltbezogen, ein Bild je <meter>
cutout    <0..1>                     Ausschneiden nach Deckkraft (Blaetter, Zaeune)
wet       <0..1>                     nur dieses material nass (Pfuetze, nasse Strasse)

mesh      <name> plane <groesse> <teilung>
mesh      <name> cube
mesh      <name> rounded <groesse> <radius> <teilung>
mesh      <name> sphere <ringe> <segmente>
mesh      <name> obj <pfad>
mesh      <name> trunk|crown|rock [samen]   Baumstamm, Baumkrone oder Stein, erzeugt
model     <pfad.glb> <x y z> [name]  glTF-Modell (Kapitel 13); rotate/scale/play/collider wirken darauf
play      <animation> [einmal]       Animation des letzten model abspielen
object    <form> <material> <x y z> [name]
scatter   <form> <material> <anzahl> <x1 z1> <x2 z2> [hoehe] [groesse_min groesse_max]
                                     viele Dinge zufaellig im Rechteck, gedreht; jedes Laden gleich
rotate    <x y z>                    auf das zuletzt genannte object
scale     <wert> oder <x y z>        auf das zuletzt genannte object
collider  box <hx hy hz> [versatz]   oder   sphere <radius> [versatz]   oder   auto (nach model)
item      <name> [trefferradius] [reichweite]
zone      <name> <x y z> <hx hy hz>
decal     <bild> <x y z> <breite tiefe laenge> [drehung x y z] [deckkraft] [rauheit]   Aufkleber
                                     Boden: Drehung 0 0 0; Wand nach +z: 90 0 0, nach +x: 90 90 0
decalnormal <bild>                   Normalenbild fuer den letzten decal
light     <x y z> <r g b> <reichweite> [schattenlos]      Laterne: etwa 25 13 5.5
spot      <x y z> <richtung x y z> <r g b> <reichweite> <winkel> [schattenlos]
particles <x y z> <richtung x y z> <streuung> <r g b> <groesse> [dauer] [rate] [art]
                                     art: glut (Standard), funken, feuer, rauch
fire      <x y z> [groesse] [licht]  Feuer mit Rauch und flackerndem Licht (licht 0 = ohne)
smoke     <x y z> [groesse] [rate] [r g b]   Rauchsaeule
sparks    <x y z> [richtung x y z] [rate]    Funken, prallen an Boden und Waenden ab

time      <stunde>                   echter Himmel mit Tageszeit (statt sky/sun/moon)
daylength <minuten>                  so lange dauert ein ganzer Tag; ohne: Zeit steht
clouds    <0..1>                     Wolken
wind      <x y z>                    Wind fuer Gras, Blaetter, Wolken und Wellen (m/s)
terrain   <punkte> <abstand> <hoehe> <samen>     Gelaende erzeugen (punkte = 129, 257, 513, 1025 ...)
terrain   <bild.png> <abstand> <hoehe>           oder aus einem Graubild (16 Bit empfohlen)
terrainlayer <material> <meter> [hoehe_von hoehe_bis] [neigung_von neigung_bis]
                                     Bodenart; die erste deckt alles, jede weitere malt darueber
grass     <bodenart> <halme je m2> [hoehe] [reichweite]
grasscolor <r g b>
water     <hoehe> <x1 z1> <x2 z2> [klarheit] [wellen]  See oder Meer als Rechteck
watercolor <r g b>                   Farbe des letzten water
sway      <staerke>                  Material wiegt sich im Wind (Stamm 0.0015, Laub 0.004)
translucency <0..1>                  Licht scheint durch (Laub)
plant     <form> <material> <anzahl> <x1 z1> <x2 z2> [bodenart] [groesse_min groesse_max] [abstand] [neigung]
                                     aufs Gelaende setzen; bodenart -1 = ueberall
with      <form> <material>          an dieselben Stellen wie das letzte plant (Krone zum Stamm)
solid     <radius> <hoehe>           jedes Ding des letzten plant wird fest
stream    <ordner> <regionsgroesse> [reichweite]   Regionen nachladen (Kapitel 25)
sound     <datei.wav> <x y z> <lautstaerke> [reichweite]   Geraeusch in Schleife an einem Ort (Bach, Feuer)
ambience  <datei.wav> <lautstaerke>                     Hintergrund ueberall (Wind, Regen)
reverb    <x y z> <hx hy hz> <groesse> [daempfung] [anteil]   Hall in einem Kasten (Halle, Hoehle)
acoustics <groesse> <daempfung> <anteil>              Hall ueberall sonst (0..1)
```

Ein Material mit Texturen in der Weltdatei:

```
material  boden   1 1 1   0.0 1.0
texture   holzboden
triplanar 2.0
```

Viele Steine, Buesche oder Pilze auf einmal:

```
mesh      stein  sphere 12 16
material  fels   0.40 0.40 0.42   0.0   0.85
scatter   stein fels 3000   -150 -150   150 150   0.1   0.2 0.7
```

Eine Landschaft mit Wald und See (ganz in `worlds/landschaft.world`):

```
time      9.5
material  wiese 1 1 1  0 0.9
texture   gelaende/wiese
material  fels  1 1 1  0 0.8
texture   gelaende/fels
terrain      513 1.5 80 7
terrainlayer wiese 4
terrainlayer fels  6   -1000 1000   30 90
grass        0 110
water        5.0   -330 -400 -40 -20

material rinde 0.7 0.65 0.6  0 0.85
texture  pflanzen/rinde
sway     0.0015
material laub  1 1 1  0 0.7
texture  pflanzen/laub
cutout   0.45
sway     0.004
translucency 0.5
mesh stamm trunk 3
mesh krone crown 3
plant stamm rinde 60   40 100 170 230   0   0.8 1.3   9   28
with  krone laub
solid 0.3 5
```

Ein unbekanntes Schluesselwort bricht mit "Weltdatei Zeile n: ..." ab.
Der Name hinter `object` macht den Knoten auffindbar:
`scene.find("kiste")`.

Es liegen sechs Welten bei. `dorf`, `villa` und `wald` sind die Karten
des Spiels; `default` und `nacht` sind Beispielwelten, die die
Pruefungen laden; `landschaft` zeigt Gelaende, Wald, See, Tageszeit und
nachladende Regionen.

---

## 8. Welt im Hintergrund laden

`WorldLoader` liest die Datei auf einem eigenen Faden in eine
Zwischenwelt. Erst `finish(world)` haengt das Ergebnis auf dem
Hauptfaden ein - nur dort darf OpenGL angefasst werden.

```java
loader.begin("dorf");

// jeden Frame:
if (loader.ready()) {
    if (loader.finish(world)) {
        Vertex start = loader.playerStart();
        renderer.shadowLevels(scene.cascades);
        renderer.refreshPointShadows();
        renderer.bake(scene);
    } else {
        System.err.println(loader.error());
    }
}
```

Gelaende, Wasser, Aufkleber und Regionen (`stream`) kommen mit. Ein
Gelaende mit 1025 Punkten braucht zum Erzeugen einige Sekunden - dafuer
ist der Hintergrund da.

---

## 9. Das Spiel: Ueberlebe die Nacht

**Zwei Schalter zum Ausprobieren.** Man setzt sie in `Main` vor `run()`:

```java
NightGame game = new NightGame();

game.monsters = false;   // kein Gegner des Rechners
game.daylight = true;    // Tag statt Nacht, ueber jeder Karte

game.run();
```

Beide stehen in `Main` derzeit so. `monsters = false` laesst das
Monster des Rechners weg. `daylight` ueberschreibt nach jedem
Kartenwechsel Mond durch Sonne, Himmel (flach hellblau), Nebel,
Belichtung und Ueberstrahlen. Ohne die beiden Zeilen gelten
`monsters = true` und `daylight = false`.

**Ablauf.** Ein bis vier Spieler. Wer allein spielt, wird vom Rechner
gejagt. Ab zwei Spielern wird **einer zufaellig zum Monster**, beim
naechsten Versuch nie derselbe zweimal hintereinander; wer Monster
ist, laeuft um den Faktor 1.22 schneller. Die anderen muessen
**15 Minuten** durchhalten.

Stirbt ein Spieler, schaut er **durch die Kamera der anderen** zu;
mit der Leertaste wechselt er den Blickwinkel. Sind alle gefangen,
beginnt die Nacht nach einer kurzen Pause von vorn - mit einem neuen
Monster. Es gibt **drei Versuche**.

**Raeume.** Im Startbildschirm gibt man Namen, Raum und Adresse an:

| Knopf | Wirkung |
|-------|---------|
| Alleine spielen | sofort los, der Rechner jagt |
| Raum erstellen | ohne Verbindung: startet einen eigenen LAN-Server (Port 7777) und oeffnet den Raum; verbunden: oeffnet den Raum auf dem Server |
| Im Netzwerk suchen | findet Spiele im LAN und traegt die Adresse ein |
| Verbinden | verbindet zur Adresse, z. B. `192.168.0.12` oder `mein.server.de:7777` |
| Raum betreten | betritt den Raum auf dem Server |

Im Raum sieht man die vier Plaetze und wer schon da ist. Wer den Raum
als Erster betreten hat, leitet ihn: er waehlt die Karte, startet und
entscheidet ueber Treffer. Geht er, uebernimmt der Naechste.

**Eigener Server.** `NightServer` ist ein Server ohne Fenster, z. B.
fuer einen Rechner, der immer laeuft:

```
mvn compile exec:java -Dexec.mainClass=com.example.game.night.NightServer
mvn compile exec:java -Dexec.mainClass=com.example.game.night.NightServer -Dexec.args="7777 einraum"
```

Ohne Angaben: Port 7777 mit Raeumen. `einraum` stellt alle Spieler in
denselben Raum.

**Karten.** `Altes Dorf` (`dorf`), `Verlassene Villa` (`villa`),
`Schwarzer Wald` (`wald`) - je vier Startpunkte, eigene Materialien,
Punktlichter und Teilchen. Gestartet wird mit `dorf`.

**Wer ist zustaendig.**
* `Match` kennt die Regeln und haengt an nichts: keine Grafik, kein
  Netz, kein OpenGL. `NightTest` prueft sie vollstaendig.
* `Referee` entscheidet beim Raumleiter. Er schickt viermal je Sekunde
  eine Zustandszeile (`Match.write`), die Gaeste lesen sie mit
  `Match.read`. Ein Monster meldet einen Treffer nur an
  (`x <kennung>`); der Raumleiter prueft Rolle, Leben und Abstand und
  nimmt den Treffer erst dann auf. Den eigenen Tod meldet ein Gast
  mit `t <kennung>`.
* `Avatars` stellt die lebenden Mitspieler als Kapseln in die Szene.
* `NightSounds` spielt Schritte, Treffer, Herzschlag und Musik.

**Mitspieler ruckeln nicht.** `Peer` interpoliert ankommende
Positionen ueber das Sendeintervall (0,05 s), Winkel ueber den
kuerzeren Weg. Das Bild laeuft ein Intervall hinterher und dafuer weich.

**Ausdauer.** Rennen kostet, nach `staminaDelay` Sekunden ohne Rennen
fuellt sie sich wieder auf: `player.stamina`, `staminaMax`,
`staminaDrain`, `staminaRegen`, `staminaDelay`.

**Hoeren.** Schritte der anderen kommen ortsbezogen (`audio.playAt`,
bis 22 m). Ist das Monster naeher als 14 m, setzt ein Herzschlag ein,
der mit der Naehe schneller und lauter wird.

---

## 10. Tasten und Bedienung

Die Tastenabfrage steht in `NightGame` (`keys` und `drive`), nicht im
Renderer.

| Taste        | Wirkung                             |
|--------------|-------------------------------------|
| Maus         | umsehen                             |
| W A S D      | gehen                               |
| Umschalt     | rennen                              |
| Strg         | ducken                              |
| Leertaste    | springen                            |
| Leertaste    | als Zuschauer: naechste Kamera      |
| Esc          | Pause (nur waehrend der Jagd)       |
| F            | Taschenlampe an/aus (waehrend der Jagd) |
| F3           | Zeiten je Durchgang auf die Konsole |

---

## 11. Eigene Oberflaeche

```java
Frame panel = gui.add(new Frame("Einstellungen"));
panel.at(24, 24);
panel.size(280, 420);
panel.scrollable = true;

panel.stack(new Label("bereit"));
panel.stack(new Slider("Sichtfeld", 40, 110).step(1)
        .onChange(v -> camera.fieldOfView = v));
panel.stack(new Dropdown("Schattenstufen").add("eine").add("zwei").add("drei")
        .onChange((index, text) -> renderer.shadowLevels(index + 1)));
panel.stack(new Button("Beenden").onPress(this::quit));
```

Es gibt `Label`, `Button`, `TextField`, `Checkbox`, `Radio` mit
`RadioGroup`, `Slider`, `Dropdown` und `Bar` (Balken, z. B. fuer Leben).
Rahmen lassen sich ziehen (`draggable`) und rollen (`scrollable`).
`fitHeight()` passt die Hoehe an den gestapelten Inhalt an.

**Ausrichtung am Fenster.** Einmal je Bild `gui.screen(breite, hoehe)`
aufrufen; dort werden die folgenden Angaben nachgerechnet, sie stimmen
also auch, wenn das Fenster seine Groesse aendert.

```java
Frame menu = gui.add(new Frame("").bare());   // ohne Titelleiste

menu.fullscreen = true;                   // nimmt Fenstergroesse an
menu.colour(0.0f, 0.0f, 0.0f, 0.0f);      // durchsichtig, nur Inhalt
menu.column(460.0f, 0.30f);               // Inhaltsspalte, 30% von links

Frame seite = gui.add(new Frame("Karte"));
seite.anchor(0.80f, 0.5f);                // rechts, senkrecht mittig

Frame start = gui.add(new Frame("Start"));
start.centred();                          // gleich anchor(0.5f, 0.5f)
```

`column(breite, lage)` legt eine Spalte fest, in der alles aus `stack`
liegt, und rueckt den Block senkrecht in die Mitte. `lage` sagt, wo die
Spalte waagerecht sitzt: 0 links, 0.5 mittig, 1 rechts. `anchor`
macht dasselbe fuer einen ganzen Rahmen. Fuer Menues mit mehreren
Seiten nimmt man `menus` (Kapitel 3), das Umschalten und den
Mauszeiger dann nicht selbst regeln muss.

**Schrift.** `FontAtlas` baut beim Start aus **Arial** eine
Zeichenkarte (AWT zeichnet die Glyphen, OpenGL bekommt die Textur).
Ist Arial nicht da, greift Liberation Sans, dann Helvetica, dann die
Systemschrift. Die Schrift ist proportional - `text.width(text, groesse)`
fragt die echten Breiten ab. `Label.size(1.2f)` macht Ueberschriften.

---

## 12. Gegner und Wegfinden

```java
world.bakePath(20.0f, 0.5f, 0.5f);   // halbe Kantenlaenge, Zelle, Hoehe

Mob wache = world.spawn(new Mob(6, 0, 6).name("Waechter").show(knoten));
wache.patrol(new Vertex(6, 0, 6), new Vertex(-6, 0, 6));
wache.behaviour((mob, w, dt) -> mob.think(w, spieler.body.position, dt));
```

Zustaende: `IDLE`, `PATROL`, `CHASE`, `ATTACK`, `DEAD`.
Beim Verfolgen sucht `PathFinder` (A* auf einem Gitter) alle 0,5 s
einen neuen Weg; Ecken werden nicht diagonal geschnitten.

---

## 13. Modelle und Animationen (glTF)

Echte Modelle - Figuren, Moebel, Waffen, ganze Raeume - kommen als
**glTF 2.0** in die Engine. Das ist das Standardformat fuer
Spiele-Modelle: Blender speichert es direkt (Datei > Exportieren >
glTF 2.0), und fast alle Seiten bieten es an (Sketchfab, Poly Haven,
Quaternius, Kenney, Mixamo ueber Blender).

Zwei Formen werden gelesen:

* `.glb` - **eine Datei**, alles drin (empfohlen)
* `.gltf` - Text mit `.bin` und Bildern daneben

Die Datei kommt nach `src/main/resources/models/`.

### Laden und aufstellen

```java
Model wache = Model.load("/models/wache.glb");        // einmal laden
Actor figur = wache.spawn(scene)                       // in die Szene stellen
        .position(3, 0, -2)
        .rotation(0, 180, 0)
        .scale(1.0f);
```

`Model` sind die Daten, `Actor` ist eine Figur in der Szene. Aus einem
Model kann man beliebig viele Figuren machen - Formen und Bilder
liegen nur einmal im Speicher und auf der Grafikkarte. Zweimal
`Model.load` mit demselben Pfad liefert dasselbe Model.

Alles aus der Datei wird uebernommen:

| aus glTF | in der Engine |
|----------|---------------|
| Knotenbaum mit Verschiebung, Drehung, Groesse | Teile sitzen richtig zueinander |
| Materialien (PBR) | Farbe, Metall, Rauheit, Leuchten, Deckkraft |
| Bilder: Farbe, Normalen, Metall/Rauheit, Verdeckung, Leuchten | wie bei Texturen (Kapitel 6), auch in der `.glb` eingebettet |
| `alphaMode` MASK / BLEND, `doubleSided` | Ausschneiden, Durchsichtig, beidseitig |
| Glas (`KHR_materials_transmission`, `ior`, `volume`) | Glas-Material |
| Leuchtstaerke (`KHR_materials_emissive_strength`) | helleres Leuchten |
| Skelett (Skin) mit bis zu 4 Knochen je Ecke, beliebig viele Knochen | Haut bewegt sich mit |
| Animationen (LINEAR, STEP, CUBICSPLINE) | abspielbar per Name |

### Animationen

```java
figur.play("Laufen");                    // wiederholt, weich eingeblendet (0,2 s)
figur.play("Springen", false);           // einmal, bleibt am Ende stehen
figur.play("Sterben", false, 0.5f);      // einmal, 0,5 s Ueberblenden
figur.stop();                            // zurueck in die Ruhehaltung
figur.speed = 1.5f;                      // schneller

figur.playing();                         // Name der laufenden Animation
figur.finished();                        // einmal-Animation zu Ende?
wache.animations();                      // alle Namen in der Datei
```

**Ueberblenden** mischt die alte und die neue Animation weich, statt
hart zu springen - so geht Gehen fluessig in Rennen ueber. Ruft man
`play` jedes Bild mit derselben Animation auf, passiert nichts; man
kann es also einfach in `update` schreiben:

```java
figur.play(player.running() ? "Rennen" : moving ? "Gehen" : "Stehen");
```

`Game` bewegt alle Figuren von selbst einmal je Bild
(`scene.animate(dt)`), man muss dafuer nichts aufrufen.

### Dinge an Knochen haengen

```java
Node lampe = scene.add(Mesh.cube(), metall).scale(0.1f, 0.1f, 0.3f);
figur.attach(lampe, "Hand_R");           // folgt der Hand
lampe.position(0, 0.05f, 0.1f);          // Versatz relativ zur Hand

Vertex kopf = figur.point("Kopf");       // wo ist der Kopf gerade?
figur.release(lampe);                    // wieder loesen
```

Die Knochennamen stehen in der Datei (in Blender im Outliner).

### Figur als Gegner

```java
Mob wache = world.spawn(new Mob(8, 0, 8).show(Model.load("/models/wache.glb").spawn(scene)));
wache.behaviour((mob, w, dt) -> mob.think(w, player.body.position, dt));
```

Die Figur folgt dem Koerper und schaut in Laufrichtung (glTF-Modelle
schauen nach +Z). `world.remove(wache)` nimmt die Figur mit aus der
Szene.

### Groesse und Kollision

```java
Vertex groesse = figur.size();           // Breite, Hoehe, Tiefe in Metern
world.add(Collider.box(new Vertex(3, groesse.y / 2, -2), groesse.mul(0.5f)));
```

In der Weltdatei geht das mit `collider auto`.

### In der Weltdatei

```
model   /models/kiste.glb   2 0 -3   truhe
rotate  0 45 0
scale   1.2
play    Oeffnen einmal
collider auto
```

`rotate`, `scale`, `play` und `collider` wirken auf das zuletzt
genannte `model`. Im Code findet man die Figur mit
`Actor.find(scene, "truhe")`.

### Tipps fuer eigene Modelle

* **Masstab:** 1 Einheit = 1 Meter. Figuren stehen mit den Fuessen auf
  y = 0.
* **Blickrichtung:** Figuren schauen nach +Z (Blender: -Y vorne,
  der glTF-Export dreht das richtig).
* **Blender-Export:** Format `glb`, "Anwenden: Modifikatoren" an,
  Animationen an. Texturen werden mit eingepackt.
* **Groesse der Bilder:** 1K bis 2K; eine Figur braucht selten mehr.
* **Polygone:** Figuren 5 000 bis 30 000 Dreiecke, Kisten und Moebel
  weniger. Viele gleiche Dinge sind billig, weil die Daten geteilt
  werden.
* **Nicht unterstuetzt:** Morph-Ziele (Gesichtsausdruecke), Kameras
  und Lichter aus der Datei, Draco-Kompression, KTX2-Bilder. Solche
  Dateien in Blender ohne diese Optionen neu exportieren.

### Skelett von Hand

Fuer einfache, im Code gebaute Figuren gibt es weiter das kleine
Skelett ohne Datei:

```java
Skeleton skelett = new Skeleton();
skelett.add("huefte", -1);
skelett.add("knie", 0).position = new Vertex(0, 1, 0);
skelett.bindPose();

Node bein = scene.add(Rig.limb(2.0f, 0.25f, 12, 6), Material.matt(0.7f, 0.6f, 0.5f));
bein.skeleton = skelett;

Clip gehen = new Clip("gehen");
gehen.track("knie").key(0, 0, 0, 0).key(0.5f, 0, 0, 40).key(1.0f, 0, 0, 0);
gehen.update(skelett, dt);
```

Hoechstens 32 Knochen. Fuer alles Ernsthafte ist glTF der bessere Weg.

---

## 14. Teilchen

Teilchen leben ganz auf der Grafikkarte. Der Prozessor schreibt nur
neue Teilchen in einen Ring (bis 32 768 gleichzeitig); Bewegung, Licht
und Zeichnen rechnet die Grafikkarte. Das laeuft schon mit OpenGL 3.3
(Transform Feedback), also auf jeder Stufe. Sind keine Teilchen mehr
am Leben, kostet das System nichts.

| Art | Weltdatei | wie es aussieht |
|-----|-----------|-----------------|
| `GLOW` | `glut` | leuchtender Punkt, faellt leicht (wie frueher) |
| `SPARK` | `funken` | gluehender Strich in Flugrichtung, faellt, kuehlt von weiss nach rot ab, prallt an Boden und Waenden ab |
| `FIRE` | `feuer` | Flamme: steigt auf, wirbelt, Farbe von gelb ueber orange nach dunkelrot |
| `SMOKE` | `rauch` | Rauch: waechst, steigt, treibt mit dem Wind (`wind`), ist beleuchtet |

**Beleuchteter Rauch.** Jedes Rauchteilchen wird wie ein kleines
Wolkenstueck beleuchtet: Sonne mit ihrem Schatten (Rauch im Schatten
einer Wand ist dunkler), Umgebungslicht aus dem Gitter der Lichtproben
(Kapitel 23) und die Lampen in der Naehe mit ihren Schatten - ein
Lagerfeuer faerbt seinen eigenen Rauch orange. Jedes Teilchen ist eine
Kugel mit Dichte: in der Mitte dicker als am Rand, zur Sonne hin
heller, von hinten durchleuchtet. Ein Rauschbild zerfranst den Rand.

**Weich.** Wo ein Teilchen Boden oder Wand schneidet, blendet es weich
aus; direkt vor der Kamera ebenfalls; im Nebel verschwindet es wie
alles andere.

**Funken prallen ab.** Funken pruefen die Tiefe des letzten Bildes:
treffen sie eine Flaeche, springen sie mit weniger Schwung zurueck. Das
geht nur fuer Flaechen, die man sieht - hinter einer Wand fallen sie
durch den Boden, was man aber nicht sieht.

Von Hand:

```java
renderer.particles().spawn(ParticleKind.SMOKE, ort, new Vertex(0, 0.8f, 0), 0.3f,
                           new Vertex(0.35f, 0.34f, 0.33f), 0.3f, 5.0f, 4);
// art, ort, richtung, streuung, farbe, groesse, dauer, anzahl
renderer.particles().spawn(ort, richtung, 0.5f, farbe, 0.05f, 0.9f, 20);  // ohne Art: GLOW
```

Fertige Quellen fuer die Welt:

```java
world.add(Emitter.fire(ort, 1.0f));                         // Flammen
world.add(Emitter.smoke(ort.add(new Vertex(0, 0.9f, 0)), 1.0f));
world.add(Emitter.sparks(ort, new Vertex(1, 3, 0), 40));    // 40 je Sekunde

Emitter glut = new Emitter();                               // Licht, das flackert
glut.rate = 0;
glut.light = scene.addLight(0, 0.6f, 0, 1.0f, 0.5f, 0.18f, 7.0f);
glut.brightness = 3.0f;
world.add(glut);
```

`fire` in der Weltdatei legt alle drei an: Flammen, Rauch und ein
flackerndes Licht. `World.emitters()` liefert die Quellen; `Game`
fragt sie in `simulate(dt)` mit `emitter.due(dt)` ab und laesst das
Licht mit `emitter.flicker(dt)` flackern. Das Flackern ist klein genug,
dass das indirekte Licht nicht staendig neu gerechnet wird.

**Leistung.** Viele kleine Teilchen sind billig (30 000 Funken sind fuer
die Grafikkarte nichts). Teuer ist grosser Rauch direkt vor der Kamera,
weil jedes Teilchen viele Pixel bedeckt - lieber weniger, groessere
Teilchen weiter weg. Rauch wird nicht sortiert; bei aehnlich gefaerbtem
Rauch sieht man das nicht, bei sehr unterschiedlichen Farben
uebereinander kann es auffallen.

---

## 15. Ton und Musik

Der Ton laeuft ganz in Java auf einem eigenen Faden: ein Mischer mit
Raumklang, Hall, Musik ohne Aussetzer und Begrenzer. `Game` startet ihn,
setzt jedes Bild den Hoerer auf die Kamera und ruft `audio.update(world, dt)`
auf - in einem Spiel muss man nur noch abspielen.

```java
Sound schritt = audio.load("/sounds/schritt.wav");   // einmal laden, wird gemerkt
audio.play(schritt, 0.5f);                           // ueberall gleich laut
Voice tuer = audio.playAt(schritt, ort, 0.8f);       // kommt von dort
Voice motor = audio.loopAt(brummen, auto.position, 1.0f).range(4, 200);
motor.follow(autoKnoten);                            // wandert mit dem Ding mit
motor.stop(1.0f);                                    // in einer Sekunde ausblenden
```

### Was man hoert

* **Richtung:** links, rechts, vorn, hinten. Das fernere Ohr hoert
  etwas leiser, dumpfer und bis 0,66 ms spaeter - wie beim Menschen.
  Von hinten klingt es dumpfer als von vorn.
* **Entfernung:** bis `near` (Standard 1 m) volle Lautstaerke, dann
  leiser; ab drei Vierteln von `far` (Standard 60 m) blendet es aus. Ferne
  Geraeusche verlieren ihre Hoehen (Luft).
* **Doppler:** was schnell naeherkommt, klingt hoeher, was sich entfernt,
  tiefer. Die Geschwindigkeit ergibt sich aus `at(...)`; mit
  `velocity(...)` kann man sie auch direkt setzen.
* **Verdeckung:** Liegt eine Wand, ein festes Ding oder ein Berg
  zwischen Hoerer und Quelle, wird es leiser und dumpf. Geprueft wird mit
  dem Weltstrahl, 16 Quellen je Bild, weich uebergeblendet.
* **Hall:** jeder Raum klingt anders (Kapitel 7: `reverb`, `acoustics`).
  Nahe Geraeusche sind trocken, ferne haben mehr Raum.
* **Unter Wasser:** alles aus der Welt wird dumpf, Musik und Oberflaeche
  nicht.

### Busse, Pause, Ducking

Jedes Geraeusch gehoert zu einem Bus: `EFFECTS` (Standard),
`AMBIENCE` (Schleifen, Umgebung), `SPEECH`, `INTERFACE` und `MUSIC`.

```java
audio.volume(Bus.MUSIC, 0.5f);          // Regler im Einstellungsmenue
audio.mute(Bus.EFFECTS, true);
audio.master(0.8f);
audio.play(klick, Bus.INTERFACE, 0.6f);
audio.pause(menus.isOpen());            // Spielgeraeusche halten an, Menue und Musik nicht
```

Laeuft etwas auf `SPEECH`, werden Musik und Umgebung von selbst leiser
(Ducking) und kommen danach langsam zurueck.

### Musik

```java
Music ruhe = audio.music("/music/ruhe.wav").volume(0.4f).loop(true);
Music jagd = audio.music("/music/nacht.wav").volume(0.3f);
audio.playMusic(ruhe, 1.5f);            // einblenden
audio.playMusic(jagd, 2.5f);            // ruhe blendet aus, jagd ein
jagd.stop(4.0f);
```

Musik wird waehrend des Spielens von der Platte gelesen (Stereo, jede
Abtastrate), die Schleife ist nahtlos. Es liegen drei Stuecke bei:
`lobby.wav`, `nacht.wav` und `ruhe.wav`.

### Varianten statt immer gleich

```java
SoundEvent schritte = new SoundEvent(audio.load("/sounds/schritt.wav"), audio.load("/sounds/landen.wav"))
        .pitch(0.88f, 1.12f).volume(0.8f, 1.0f).limit(4).range(1.5f, 25);

schritte.play(audio, 0.3f);
schritte.playAt(audio, gegner.position);
```

Jedes Abspielen nimmt eine andere Variante mit etwas anderer Hoehe und
Lautstaerke - nie zweimal hintereinander dieselbe. `limit` begrenzt,
wie viele gleichzeitig klingen, `cooldown(sekunden)` verhindert
Dauerfeuer.

### Viele Geraeusche

Bis zu 256 Stimmen koennen gleichzeitig laufen; die 48 lautesten (mal
`priority`) werden gemischt, die anderen laufen stumm im Takt weiter und
sind sofort wieder da, wenn man naeher kommt. Kommen mehr als 256,
fliegt die schwaechste mit der niedrigsten Prioritaet heraus. Ein
Begrenzer am Ende verhindert Uebersteuern, feines Rauschen (Dither)
glaettet leise Stellen. 64 Stimmen mit Raumklang, Hall und Musik
brauchen etwa 5 % einer Prozessorkern-Zeit.

### Dateien

WAV mit 8, 16, 24 oder 32 bit, auch Gleitkomma, mono oder Stereo, jede
Abtastrate. Kurze Geraeusche werden beim Laden auf Mono und 44 100 Hz
gebracht (fuer den Raumklang), Musik bleibt Stereo. `Sound.noise(...)`
und `Sound.tone(...)` erzeugen Geraeusche ohne Datei. Unter
`sounds/` liegen auch `wind.wav`, `wasser.wav` und `voegel.wav` fuer
Landschaften.

---

## 16. Netzwerk von Hand

Fuer ganz eigene Protokolle gibt es `Client`: er verbindet sich per
TCP und reicht reine Textzeilen durch. Fast immer reichen aber
`Multiplayer` und `GameServer` (Kapitel 19), die das Protokoll schon
mitbringen.

```java
Client client = new Client();
client.connect("localhost", 7777);
client.send("hallo abc123 Anna");
for (String zeile : client.take()) { ... }
client.close();
```

Jede Leitung ist eine `Connection` (paketintern) mit eigenem
Lesefaden. `take()` leert den Posteingang.

---

## 17. Gegenstaende und Strahl

Ein `Item` ist ein Punkt in der Welt mit einer Trefferkugel
(`radius`) und einer Reichweite (`range`), in der der Strahl
ausschlaegt. `raycast` schaltet ihn an und aus.

```java
Item stein = world.add(new Item("Kristall", -3.2f, 0.6f, -2.4f)
        .radius(0.7f)
        .range(4.0f)
        .show(scene.find("edelstein"))
        .onUse((item, welt) -> {
            punkte += 10;
            welt.remove(item);
        }));

Item vorAugen = world.look(camera.position, camera.forward());
if (vorAugen != null && input.key(GLFW_KEY_E)) {
    vorAugen.use(world);
}
```

`world.look(...)` gibt den naechsten getroffenen Gegenstand zurueck,
oder `null`. `world.itemsAround(punkt, abstand)` sucht ohne Strahl.
Bewegt man `item.position`, zieht `world.update` den angehaengten
Knoten nach. In der Weltdatei: `item <name> [radius] [reichweite]`
hinter einem `object`.

---

## 18. Datenbank

Eine kleine Tabellen-Datenbank ohne Fremdbibliothek. Die Tabellen
und Spalten legt der Nutzer selbst fest.

```java
Database db = new Database();
Table punkte = db.table("punkte", "spieler", "welt", "punkte", "zeit");

punkte.insert("Anna", "default", 120, 84);
punkte.sort("punkte");

Row beste = punkte.top("punkte");
int wert = beste.whole("punkte");

beste.set("punkte", wert + 10);
punkte.removeAll("welt", "nacht");

db.save(Path.of("agej.db"));
db.load(Path.of("agej.db"));
```

`Row` liest mit `text`, `number`, `whole`, `flag`. Gespeichert wird
eine lesbare Textdatei mit Tabulatoren; Leerzeichen in Werten bleiben
erhalten. Gespeichert wird nur, wenn du `save` aufrufst.

---

## 19. Mehrspieler

Es gibt immer einen **Server** und beliebig viele **Spieler**. Der
Server verteilt, was die Spieler schicken, und sortiert sie in Raeume.
Wo der Server laeuft, entscheidest du:

| Art | Server laeuft | Spieler finden ihn |
|-----|---------------|--------------------|
| **LAN** | im Spiel eines Spielers (`host`) | `search()` findet ihn im Netzwerk |
| **Online mit Raeumen** | eigenes Programm (`GameServer`), z. B. auf einem Server im Internet | Adresse eingeben, `join` |
| **Online, ein Raum** | eigenes Programm mit `rooms(false)` | Adresse eingeben, `join` |

Die Spieler-Seite ist in allen drei Faellen dieselbe Klasse:
`Multiplayer`. Ein Spiel kann also alle drei Arten zugleich anbieten.

### Spieler-Seite: `Multiplayer`

```java
Multiplayer net = new Multiplayer().name("Anna");

net.host(7777);                    // LAN: eigenen Server starten und beitreten
net.join("192.168.0.12", 7777);    // oder: zu einem Server verbinden

net.enter("Halle");                // Raum betreten, gibt es ihn nicht, entsteht er
```

In `update` des Spiels:

```java
net.position(player.body.position);
net.look(camera.yaw());
net.update(dt);

for (Peer mit : net.peers()) {
    figurVon(mit.id).position(mit.position.x, mit.position.y, mit.position.z);
}
```

`peers()` sind die anderen Spieler im eigenen Raum. Ihre Bewegung wird
weich gezeichnet (`Peer` rechnet zwischen zwei Meldungen). Wer den Raum
verlaesst, verschwindet sofort aus der Liste.

| Aufruf | macht |
|--------|-------|
| `host(port)` | eigener LAN-Server im Spiel, man ist selbst gleich verbunden |
| `join(adresse, port)` | zu einem Server verbinden |
| `leave()` | trennen; wer hostet, beendet damit auch seinen Server |
| `running()` / `hosting()` | verbunden? / eigener Server laeuft? |
| `enter("raum")` / `exit()` | Raum betreten / verlassen |
| `room()` / `inRoom()` | aktueller Raum oder `null` |
| `leader()` | bin ich der Raumleiter (wer zuerst im Raum war)? |
| `refreshRooms()` / `rooms()` | Raumliste anfragen / lesen (`Room`: `name`, `players`, `max`, `full()`) |
| `singleRoom()` | hat der Server nur einen Raum? Dann ist man sofort drin |
| `send(text)` / `onMessage(...)` | eigene Nachrichten an den Raum / empfangen |
| `takeNotice()` | letzte Absage des Servers, z. B. "Raum Halle ist voll" |
| `search()` / `found()` / `stopSearch()` | Spiele im LAN suchen (`LanGame`: `name`, `address`, `port`, `players`) |
| `server()` | der eingebaute Server, zum Einstellen vor `host` |

**Nachrichten sind frei.** Was ein Spiel braucht, schickt es als Text:

```java
net.send("tor rot");
net.onMessage((von, text) -> {
    if (text.startsWith("tor ")) {
        punkte(text.substring(4));
    }
});
```

Der Absender (`von.id`, `von.name`) wird vom Server eingetragen und
kann nicht gefaelscht werden. Nachrichten des Servers kommen mit
`von.id` gleich `"server"`.

**Wer entscheidet?** Damit nicht jeder Spieler etwas anderes glaubt,
entscheidet einer: der Raumleiter (`net.leader()`). Er zaehlt Punkte,
prueft Treffer und schickt den Stand an alle. Die anderen melden nur
und lesen den Stand. So macht es `game/night/Referee.java`.

### LAN-Spiel in kurz

```java
start.stack(new Button("Spiel eroeffnen").onPress(() -> {
    net.host(7777);
    net.enter("Spiel");
}));
start.stack(new Button("Spiel suchen").onPress(net::search));
```

```java
if (!net.running() && !net.found().isEmpty()) {
    LanGame spiel = net.found().get(0);
    net.join(spiel.address, spiel.port);
    net.stopSearch();
    net.enter("Spiel");
}
```

Die Suche nutzt UDP-Port 7778, das Spiel TCP-Port 7777. Beide muss die
Firewall im Heimnetz durchlassen.

### Eigener Server: `GameServer`

Ein Server ist ein eigenes kleines Programm im Spielordner, ohne
Fenster und ohne Grafik:

```java
package com.example.game.meinspiel;

import com.example.engine.net.GameServer;

public class MeinServer {
    public static void main(String[] args) {
        GameServer server = new GameServer("Mein Server")
                .rooms(true)          // Raeume erlaubt; false = alle in einem Raum
                .maxPlayers(8)        // je Raum
                .lan(true);           // zusaetzlich im LAN auffindbar

        server.start(7777);
        server.run();                 // laeuft, bis das Programm beendet wird
    }
}
```

Starten mit
`mvn compile exec:java -Dexec.mainClass=com.example.game.meinspiel.MeinServer`
oder aus dem Jar mit
`java -cp target/agej-1.0-SNAPSHOT.jar com.example.game.meinspiel.MeinServer`.

**Online spielen.** Laeuft der Server zu Hause, muss der Router
Port 7777 (TCP) an diesen Rechner weiterleiten; die Spieler verbinden
sich dann mit der oeffentlichen Adresse. Einfacher ist ein kleiner
Mietserver im Internet, auf dem nur `MeinServer` laeuft.

**Regeln im Server.** Ein Server kann selbst entscheiden, statt das dem
Raumleiter zu ueberlassen - z. B. fuer eine grosse gemeinsame Welt oder
gegen Schummeln:

```java
server.onJoin(spieler -> spieler.send("willkommen " + spieler.name))
      .onLeave(spieler -> System.out.println(spieler.name + " ist weg"))
      .onMessage((spieler, text) -> {
          if (text.equals("muenze")) {
              punkte.merge(spieler.id, 1, Integer::sum);
              server.send(spieler.room, "stand " + spieler.name + " " + punkte.get(spieler.id));
          }
      });
```

| Aufruf | macht |
|--------|-------|
| `start(port)` / `stop()` | oeffnen / schliessen |
| `run()` | Dauerschleife fuer ein eigenes Server-Programm |
| `update()` | einmal verteilen (wenn der Server in einem Spiel mitlaeuft) |
| `rooms(bool)` | Raumverwaltung an oder ein einziger Raum (`GameServer.ONLY_ROOM`) |
| `maxPlayers(n)` | Plaetze je Raum; ist ein Raum voll, bekommt der Spieler eine Absage |
| `lan(bool)` | im LAN ankuendigen |
| `onJoin` / `onLeave` / `onMessage` | auf Spieler reagieren (`Member`: `id`, `name`, `room`, `send`) |
| `send(raum, text)` | Nachricht an alle in einem Raum |
| `members()` / `rooms()` / `players()` | wer ist da, welche Raeume gibt es |

Alle Rueckrufe laufen in `update()` bzw. `run()` - nie gleichzeitig,
man braucht also keine Sperren.

### Was ueber die Leitung geht

Reine Textzeilen, zum Nachlesen und Pruefen:

| Richtung | Zeile |
|----------|-------|
| Spieler an Server | `hallo <id> <name>`, `rooms`, `enter <raum>`, `exit`, `name <name>`, `s x y z winkel`, `m <text>` |
| Server an Spieler | `welcome <server> <1/0>`, `rooms raum:spieler:max ...`, `joined <raum> <leiter>`, `leader <id>`, `denied <grund>`, `s <id> <name> x y z winkel`, `m <id> <text>`, `gone <id>` |

Der Server gibt Ort und Nachrichten nur an Spieler im selben Raum
weiter, setzt den echten Absender ein und wirft kaputte Zeilen weg.

---

## 20. Leben und Schaden

```java
player.health.max(100).regeneration(5).armour(0.25f)
        .onHurt((leben, menge) -> blutRot(menge))
        .onDeath((leben, menge) -> zumStartbildschirm());

player.health.damage(20);
player.health.heal(10);
float anteil = player.health.fraction();
```

`Player.update` ruft `health.update(dt)` selbst auf, die Heilung setzt
erst nach `regenerationDelay` Sekunden Ruhe ein.

Gegner schlagen zurueck:

```java
mob.damage = 14.0f;
mob.attackDelay = 1.2f;
mob.onAttack((self, menge) -> player.health.damage(menge));
mob.hurt(25.0f);
```

---

## 21. Beutel

```java
player.inventory.capacity = 6;

player.inventory.take(world, world.look(camera.position, camera.forward()));
player.inventory.use(world);
player.inventory.drop(world, player.body.eye(1.0f).add(camera.forward()));
player.inventory.next();
```

`take` nimmt den Gegenstand aus der Welt (und seinen Knoten aus der
Szene), `drop` setzt beides wieder ein. Ein `Item` mit
`consumable(true)` verschwindet nach `use` aus dem Beutel.
`inventory.line()` gibt eine fertige Zeile fuer die Anzeige. Das Spiel
selbst benutzt den Beutel nicht; er ist nur Bibliothek.

---

## 22. Einstellungen und Spielstaende

`Settings` verwaltet benannte Zahlenwerte: `register(name, wert)`,
`get`, `set`, `reset`, `save(Path)`, `load(Path)`. `NightGame` meldet
`sichtfeld`, `empfindlichkeit`, `spiegelung` sowie die
Lautstaerken `lautstaerke`, `musik` und `effekte` an, liest `agej.cfg`
beim Start und schreibt die Datei beim Beenden.

`SaveGame` haelt Welt, Position, Blickwinkel und Spielzeit und
schreibt sie mit `save(Path)` bzw. liest sie mit `load(Path)` - nur
auf Zuruf; das Spiel benutzt es nicht.

---

## 23. Aussehen: Licht, Schatten, Spiegelung, Glas, Nebel

**Sonne und Mond sind immer da.** Das Hauptlicht einer Welt ist
entweder die Sonne (`sun`) oder der Mond (`moon`). Beide werfen die
grossen Schatten, und beide stehen als Scheibe am Himmel: die Sonne
hell mit Schein, der Mond blass mit Flecken und Sternen darum. Das
Mondlicht ist kuehl blau, das Sonnenlicht warm.

```java
scene.sun(-0.4f, -0.8f, -0.3f, 3.0f);    // Richtung, Staerke
scene.moon(-0.3f, -0.6f, -0.7f, 0.3f);   // Nacht
```

Die Richtung zeigt, wohin das Licht faellt (y negativ = von oben).

**Schatten der Sonne.** Drei Stufen (`cascades`) liegen als Kugeln um
die Kamera: 8, 24 und 75 Meter, je eine 2048er Karte. Ist die Sicht
(`view`) weiter als 150 m, kommt eine vierte, ferne Stufe dazu, die bis
zur Sichtweite reicht (hoechstens 1200 m): Berge werfen dann Schatten
ueber das ganze Tal. Sie wird nur jedes achte Bild neu gezeichnet. Alle
Stufen liegen etwas nach vorn verschoben, dorthin, wo man hinschaut.
Die Kanten
werden weich, je weiter der Schatten vom Werfer entfernt ist, und
bleiben am Fuss eines Objekts scharf (kontaktabhaengig). Die
Weichheit rechnet in Metern, deshalb sieht ein Schatten in jeder Stufe
gleich aus; an der Grenze zweier Stufen wird ueberblendet. Die
Stufen springen nur in ganzen Kartenpixeln mit, so flimmern die
Schattenkanten beim Gehen nicht.

**Kontaktschatten.** Feine Schatten, fuer die jede Karte zu grob ist
(Fuss auf dem Boden, Tasse auf dem Tisch, Fugen), werden im Bild
selbst gesucht: vom Pixel aus ein kurzes Stueck zur Sonne, trifft der
Strahl etwas, ist es dort dunkler. Sie wirken bis etwa 45 m.

```java
renderer.contactShadows(0.3f);   // Suchlaenge in Metern, 0 = aus
```

**Lampen und ihre Kugel.** Steckt das Licht in einem Ding (Gluehbirne,
Laternenkugel), wirft dieses Ding keinen Schatten fuer seine eigene
Lampe - sonst bliebe das Licht darin gefangen.

### Kantenglaettung (TAA)

Treppen an Kanten, flimmernde Zaeune und funkelnde Glanzpunkte
verschwinden, ohne dass jedes Pixel mehrfach gerechnet wird: Die
Kamera wird jedes Bild um einen Bruchteil eines Pixels verschoben
(acht Stellungen), und das neue Bild wird mit den vorigen verrechnet.
Damit nichts nachzieht, wird das alte Bild dorthin geschoben, wo die
Dinge jetzt sind - aus Tiefe und Kamera, und fuer bewegte Dinge aus
ihrer eigenen Bewegung. Was nicht mehr passt (etwas taucht hinter einer
Wand auf), wird an die Farben der Nachbarpixel angeglichen. Springt die
Kamera um mehr als 3 m, beginnt die Glaettung neu. Auch die Knochen von
Figuren gehoeren dazu: ein winkender Arm schreibt seine eigene
Bewegung, deshalb zieht er keine Schlieren.

TAA ist Standard. Es ersetzt das alte vierfache MSAA und ist schneller,
weil nur ein Bild statt vier Proben je Pixel gespeichert wird. Wer lieber
MSAA will (etwa fuer Pixelkunst):

```java
renderer.temporalAntialiasing(false);   // 4-faches MSAA wie frueher
```

### Tiefenunschaerfe

Wie bei einer Kamera: scharf ist nur, was in der Fokusentfernung
liegt; davor und dahinter wird es weich, mit runder Blende. Vorn
Unscharfes legt sich weich ueber scharfe Kanten dahinter, wie im Film.
Ohne feste Entfernung stellt die Engine selbst auf das scharf, was in
der Bildmitte am naechsten ist, und gleitet dabei weich nach - wie ein
Auge.

```java
scene.dof = 0.6f;      // Staerke 0..1, 0 = aus (Standard)
scene.focus = 4.0f;    // Meter; 0 = selbst scharfstellen
```

Weltdatei: `dof 0.6` oder `dof 0.6 4.0`. Gut fuer Zwischenszenen,
Menues im Hintergrund, Fotomodus. Gerechnet wird in halber Aufloesung
mit 22 Proben je Pixel, also guenstig; ohne `dof` kostet es nichts.

### Aufkleber (Decals)

Ein Aufkleber legt ein Bild auf alles, was in seinem Kasten liegt: Schmutz
auf den Boden, Einschlaege und Risse in die Wand, Pfuetzen, Strassen-
markierungen, Blut, Plakate. Er ersetzt dort die Farbe, auf Wunsch
auch die Normalen (echte Vertiefungen im Licht) und die Rauheit (nass
glaenzend). Weil er vor der Beleuchtung wirkt, werfen Lampen und Sonne
auf ihn Licht und Schatten wie auf alles andere.

```java
scene.addDecal("/textures/decals/schmutz.png")
     .position(2, 0, 3).size(2.0f, 0.4f, 2.0f).rotation(0, 30, 0);   // Boden

scene.addDecal("/textures/decals/pfuetze.png")
     .position(0, 0, 1).size(2.4f, 0.4f, 1.6f).roughness(0.05f);     // nass

scene.addDecal("/textures/decals/einschlag.png")
     .normal("/textures/decals/einschlag_normal.png")
     .onWall(1.0f, 1.5f, -3.85f, 0).size(0.8f, 0.4f, 0.8f);          // Wand
```

* `size(breite, tiefe, laenge)`: Breite und Laenge sind das Bild, die
  Tiefe ist, wie weit er in die Flaeche hinein und aus ihr heraus
  wirkt. Ohne Drehung zeigt er nach unten auf den Boden, das Bild liegt
  lesbar von Sueden (+z) her.
* `onWall(x, y, z, richtung)`: fuer Waende; `richtung` ist, wohin die
  Wand schaut (0 = +z, 90 = +x, 180 = -z, 270 = -x).
* `opacity(...)`, `color(r, g, b)`, `roughness(...)`; `enabled = false`
  blendet ihn aus, `scene.removeDecal(d)` entfernt ihn.
* Flaechen, die quer zum Aufkleber stehen, bekommen nichts ab; so malt
  eine Bodenpfuetze nicht die Beine einer Figur an. Figuren mit Skelett
  und Durchsichtiges nehmen nie Aufkleber an, ein Material mit
  `decals = false` auch nicht.
* Bilder: PNG mit Deckkraft, beliebige Groesse (werden auf 512 x 512
  gebracht). Fertig liegen unter `textures/decals/`: `schmutz`,
  `pfuetze`, `einschlag` (+ `_normal`) und `pfeil`.
* Bis zu 128 Aufkleber sind gleichzeitig sichtbar, 16 je Zelle. Sie
  stehen im selben Zellgitter wie die Lampen, also rechnet jedes Pixel
  nur die, die es wirklich trifft.

### Lampen

Es gibt zwei Arten:

| Art | anlegen | Beispiel |
|-----|---------|----------|
| Punktlicht | `scene.addLight(x, y, z, r, g, b, reichweite)` | Laterne, Gluehbirne, Feuer |
| Kegel (Spot) | `scene.addSpot(x, y, z, dx, dy, dz, r, g, b, reichweite, winkel)` | Taschenlampe, Scheinwerfer, Deckenstrahler |

Jede Lampe (`Light`) hat:

| Feld | macht |
|------|-------|
| `color`, `intensity` | Farbe und Staerke; die Farbe darf ueber 1 gehen (Laterne etwa 25 13 5.5) |
| `range` | Reichweite in Metern, danach ist sie aus |
| `enabled` | an/aus, kostet ausgeschaltet nichts |
| `shadows` | wirft sie Schatten? (Standard ja) |
| `volumetric` | sieht man sie im Nebel? (Standard ja) |
| `angle`, `softness`, `direction` | nur Kegel: halber Oeffnungswinkel, weicher Rand (0..1), Richtung |
| `aim(von, richtung)` | Kegel ausrichten, z. B. jedes Bild an die Kamera |

**Beliebig viele Lampen.** Das Bild wird in 16 x 9 x 24 kleine Zellen
geteilt (Cluster). Jede Zelle kennt nur die Lampen, die sie wirklich
erreichen - Kegel werden dabei genau als Kegel geprueft. Ein Pixel
rechnet also nur mit den Lampen in seiner Naehe, egal wie viele es in
der Welt gibt. Bis zu 256 Lampen sind gleichzeitig sichtbar, bis zu
32 wirken auf dieselbe Stelle. 40 kleine Lampen in einer Strasse
kosten kaum mehr als vier.

**Schatten der Lampen** liegen in einem gemeinsamen Schattenatlas
(4096 x 2048): Platz fuer vier Punktlichter (je sechs Seiten, 512er)
und zwei Kegel (1024er, schaerfer). Schatten bekommen die Lampen, die
der Kamera am naechsten und sichtbar sind; wie viele Punktlichter,
bestimmt `scene.pointShadows` bzw. `shadows` in der Weltdatei (0 bis 4).
Kegel wie die Taschenlampe werden jedes Bild neu gezeichnet, damit ihr
Schatten sofort mitgeht. Von den Punktlichtern wird je Bild eines
erneuert, ein neues oder bewegtes sofort. Jede Lampe behaelt ihren
Platz im Atlas, solange sie gebraucht wird.

**Lichtstrahlen im Nebel.** Mit `fog` groesser 0 streut die Luft das
Licht: Lampen bekommen einen Hof, eine Taschenlampe einen sichtbaren
Strahl, und Mond oder Sonne fallen in Strahlen durch Luecken - mit
richtigen Schatten, denn fuer jeden Schritt durch die Luft wird in den
Schattenkarten nachgesehen. Berechnet wird in halber Aufloesung mit 24
Schritten je Pixel und danach kantenerhaltend geglaettet.

```java
scene.fog = 0.03f;          // Dichte der Luft
scene.volumetric = 0.3f;    // wie deutlich die Strahlen sind, 0 = aus
light.volumetric = false;   // diese Lampe ohne Strahlen
```

### Indirektes Licht

Licht prallt ab: eine rote Wand faerbt den Boden davor rot, ein
Zimmer mit einer Lampe ist auch in den Ecken nicht ganz schwarz. Dafuer
stellt die Engine beim Backen ein Gitter aus Lichtproben auf (etwa alle
2,5 m, bis 12 x 4 x 12 = 576 Proben) - innerhalb von `probebox`, sonst
um alle Dinge herum. Jede Probe fotografiert ihre Umgebung und merkt
sich, aus welcher Richtung wie viel Licht kommt. Das geschieht zweimal,
so ist auch das Licht der zweiten Reflexion dabei. Proben, die in einer
Wand stecken, werden erkannt und durch ihre Nachbarn ersetzt; so
leuchtet nichts durch Waende.

Jedes Pixel liest das Gitter weich ueberblendet aus (keine Spruenge
zwischen Proben).

**Es bleibt lebendig.** Gebacken wird beim Laden, danach rechnet die
Engine jedes Bild einige Proben neu - so viele, wie in das Zeitbudget
passen (Standard 1 ms). Was sich aendert, kommt zuerst dran:

* Eine Lampe wird bewegt, an- oder ausgeschaltet oder heller: die
  Proben um sie herum werden sofort neu gerechnet, die naechsten
  zuerst. Ausgeschaltetes Licht verschwindet in wenigen Bildern.
* Eine Wand wird eingerissen oder neu gebaut (ein Ding kommt dazu,
  verschwindet oder bewegt sich deutlich): ebenso.
* Die Tageszeit laeuft oder die Sonne dreht sich: alle Proben werden
  nach und nach weich ueberblendet, ohne Sprung.
* Sonst wird reihum nachgerechnet, damit nichts veraltet.

Kleinigkeiten loesen nichts aus: laufende Figuren, kleine Steine,
leichtes Flackern von Feuer. Ohne `probebox` wandert das Gitter mit der
Kamera mit (12 x 4 x 12 Proben, etwa alle 3 m); Proben, die neu ins
Gitter kommen, werden zuerst gerechnet und bis dahin aus dem Himmel
geschaetzt. Mit `probebox` bleibt es fest im Kasten.

```java
renderer.lightBudget(1.0f);            // Millisekunden je Bild, 0 = nur beim Laden
renderer.lightProbesWaiting();         // wie viele noch warten
```

**Spiegelung.** Sie kommt aus den Sonden (`probe`, hoechstens 4; ohne
Angabe eine bei 0 1 0). Jedes Ding nimmt die naechste Sonde. Mit
Kasten (`probebox`) wird der Strahl auf den Raum gebrochen und bleibt
an seinem Platz. Gebacken wird in `renderer.bake(scene)`; aendert sich
in der Naehe einer Sonde etwas (Lampe, Wand), wird sie neu fotografiert.

**Spiegelung im Bild.** Glatte Flaechen - nasser Asphalt, Glasfassaden,
polierter Boden, Lack - spiegeln zusaetzlich, was gerade im Bild zu
sehen ist: Den Strahl verfolgt die Engine in halber Aufloesung durch
die Tiefe des Bildes. Wo er etwas trifft, ersetzt dieses Bild die
Sonde; wo er aus dem Bild laeuft oder hinter etwas verschwindet, blendet
er weich zur Sonde zurueck. Raue Flaechen (Rauheit ueber 0.6) spiegeln
nur ueber die Sonden.

```java
renderer.screenReflections(false);    // aus (zum Vergleichen oder fuer schwache Karten)
```

**Naesse.** `rain` macht die ganze Welt nass, `wet` nur ein Material.
Nass heisst: dunkler (Wasser in den Poren) und viel glatter - nasse
Strassen spiegeln Laternen und Himmel. Regen macht nur Flaechen nass,
die nach oben zeigen (Waende bleiben trocken), `wet` dagegen das ganze
Material. Metall wird davon nicht dunkler.

```java
scene.wetness = 0.6f;          // Regen
material.wet(0.8f);            // Pfuetze
```
Die Sonnen- und Mondscheibe kommt dabei nicht mit in die Sonden: ihr
Glanzpunkt entsteht schon direkt, sonst gaebe es ihn doppelt.

```java
scene.probeBox(new Vertex(-20, 0, -20), new Vertex(20, 8, 20));
scene.reflection = 1.0f;
```

**Nicht alles glaenzt.** `specular` steuert, wie stark ein Nichtmetall
ueberhaupt spiegelt: 0.5 ergibt die ueblichen vier Prozent, Putz und
Stoff liegen bei 0.15 bis 0.25, Lack und Marmor bei 0.55 bis 0.65.

**Klarlack.** Eine zweite, glatte Schicht ueber dem Material.

```java
material.clearcoat(0.7f, 0.06f);   // Staerke, Rauheit
```

**Glas.** Glas hat keine eigene matte Farbe mehr, es zeigt nur, was
dahinter liegt, und spiegelt am Rand staerker (Fresnel). Das Bild
dahinter wird entlang des gebrochenen Strahls um die Dicke versetzt,
Grundfarbe und Absorption faerben es ein. Nur die Vorderseite wird
gezeichnet, so gibt es keine doppelten Kanten. Normales
Durchsichtiges (nur `alpha`) zeichnet erst die Rueck-, dann die
Vorderseite.

```java
material.glass(1.52f, 0.35f, new Vertex(0.06f, 0.03f, 0.02f));
```

**Nebel.** `fog` macht ferne Dinge blasser, bis sie in der
Horizontfarbe verschwinden. Das gibt Tiefe und spart nichts ab, kostet
aber auch fast nichts. Die Nachtkarten nutzen 0.015 bis 0.035.

```java
scene.fog = 0.025f;
scene.fogColor = new Vertex(0.05f, 0.05f, 0.06f);   // null = Horizontfarbe
```

**Himmel.** Die drei Farben aus `sky` (Horizont, Zenit, Boden); sind
alle gleich, ist der Himmel eine einzige Flaeche.

**Teilchen** verblassen weich, wo sie Boden oder Wand beruehren (keine
harten Schnittkanten), und verschwinden im Nebel wie alles andere.
Rauch ist beleuchtet und liegt im Schatten wie alles andere (Kapitel 14).

### Kamera: Belichtung, Farbe, Bewegung

**Belichtungsautomatik.** Wie ein Auge: kommt man aus der Nacht ins
Licht, ist es kurz zu hell und wird dann normal; nachts wird aufgehellt,
aber nicht zum Tag - Nacht bleibt dunkel. Gemessen wird die mittlere
Helligkeit des Bildes ganz auf der Grafikkarte (kein Warten, kein
Zuruecklesen). `exposure` wirkt weiter als Feinabstimmung obendrauf.

```java
scene.autoExposure = true;
scene.adaptBrighter = 3.0f;    // wie schnell es heller wird (je Sekunde)
scene.adaptDarker = 1.0f;      // wie schnell es dunkler wird
```

**Farbabstimmung.** Saettigung, Kontrast, Waerme (orange gegen blau) und
Toenung (gruen gegen violett) werden einmal in eine kleine 3D-Tabelle
gerechnet, die jedes Pixel nur nachschlaegt - kostet nichts. Wer den
Look lieber in einem Bildprogramm baut, speichert eine Farbtabelle als
PNG (32 Felder nebeneinander, 1024 x 32) und gibt sie mit `lut` an.

```java
scene.saturation = 1.1f;
scene.contrast = 1.05f;
scene.warmth = 0.2f;
scene.lut = "/textures/abend.png";
```

**Bewegungsunschaerfe.** Schnelle Drehungen und schnelle Dinge
verwischen in Bewegungsrichtung, wie bei einer echten Kamera (12 Proben
je Pixel). Sie kennt die Bewegung von Kamera, Dingen und Figuren.
Springt die Kamera, gibt es keinen Schleier.

```java
scene.motionBlur = 0.5f;       // 0 = aus
```

### Texturen: Kompression und Nachladen

Texturen werden auf der Grafikkarte **komprimiert** gespeichert
(BC1/BC3 fuer Farbe, BC5 fuer Normalen, BC1 fuer Rauheit und Co.). Eine
4K-Farbtextur braucht so statt 85 MB nur rund 11 MB, eine 4K-Normale
21 MB - bei gleichem Aussehen (im Test kein sichtbarer Unterschied).
Die Mipstufen werden sauber im linearen Farbraum gerechnet, Normalen
bleiben auf jeder Stufe Einheitslaenge. Auch die Bodenarten des
Gelaendes werden so gespeichert.

Das Komprimieren kostet beim ersten Laden Zeit (etwa 15 ms fuer ein
512er Bild). Das Ergebnis landet deshalb in einem Zwischenspeicher
unter `~/.agej/texturen/`; ab dem zweiten Start wird es nur noch gelesen.
Aendert sich das Bild, wird neu komprimiert. Den Ordner darf man jederzeit
loeschen.

**Fertig komprimiert (KTX2).** Wer seine Texturen schon mit einem
Werkzeug (etwa `toktx` oder dem Khronos-KTX-Werkzeug) als `.ktx2`
speichert, legt sie einfach statt der PNG in den Materialordner
(`ziegel_farbe.ktx2`). Unterstuetzt: BC1, BC3, BC4, BC5, BC7 (BC7 ab
OpenGL 4.2) und unkomprimiertes RGBA - ohne Zusatzkompression
(Basis/Zstd); das meldet die Konsole klar.

**Nachladen (Streaming).** Texturen werden im Hintergrund geladen,
das Spiel wartet nicht darauf. Bis eine Textur da ist, steht ein
neutraler Platzhalter an ihrer Stelle; dann kommen die Stufen von klein
nach gross dazu (je Bild hoechstens 24 MB, damit nichts ruckelt). Beim
Laden einer Welt wartet `bake()`, bis alle Texturen der Welt da sind.
Wird der Grafikspeicher knapp (Standard 1024 MB fuer Texturen), bekommen
Texturen, die lange nicht gebraucht wurden, ihre groessten Stufen
weggenommen; schaut man wieder hin, kommen sie zurueck.

```java
renderer.textureBudget(2048);          // MB fuer Texturen
renderer.texturesCompressed();         // laeuft die Kompression?
```

Start-Schalter:

```
-Dagej.kompression=false       ohne Kompression (zum Vergleichen)
-Dagej.texturstreaming=false   alles sofort und ohne Streaming laden
-Dagej.texturen=<ordner>       anderer Ordner fuer den Zwischenspeicher
```

`F3` zeigt in der Zeile `Texturen` Anzahl, belegten Speicher, Budget,
wie viele noch laden, und ob komprimiert wird.

**Verdeckung (SSAO)** dunkelt Ecken und Fugen im Umgebungslicht ab.
Sie wird beim Glaetten nur mit Nachbarn gleicher Tiefe gemischt, so
gibt es keine dunklen Saeume um Figuren vor dem Himmel.

---

## 24. Bilddurchgaenge in einem Frame

### Grosse Welten: nur zeichnen, was man sieht

Bevor die Grafikkarte etwas tut, sortiert der Prozessor aus. Das
geschieht von selbst, man muss nichts einschalten.

**Zellen.** Die Welt ist von oben in ein Gitter geteilt (Zellen von
mindestens 16 m, hoechstens 64 x 64). Jede Zelle kennt den Kasten um
ihre Dinge. Liegt eine Zelle ausserhalb des Blickfelds, einer
Schattenstufe oder einer Lampenreichweite, werden ihre Dinge gar nicht
erst einzeln geprueft. Nur Dinge, die sich bewegt haben, wechseln ihre
Zelle; der Rest bleibt liegen.

**Zu klein.** Was kleiner als ein halbes Pixel wuerde, faellt weg.
Schattenwerfer, die kleiner als ein Schattenpixel sind, ebenso.

**Verdeckung.** Die grossen Dinge im Bild (Haeuser, Waende, Boden)
werden auf dem Prozessor grob in ein kleines Tiefenbild (256 Pixel
breit) gezeichnet, zusammen hoechstens 6000 Dreiecke. Jeder Werfer
wird dabei um ein Pixel geschrumpft, so verdeckt er nie mehr als in
Wirklichkeit. Dann wird der Kasten jedes Dings dagegen geprueft: liegt
er ganz hinter der Wand, wird es nicht gezeichnet. Lampen hinter
Haeusern fallen genauso heraus - samt Schatten. Das Bild bleibt dabei
Pixel fuer Pixel gleich (getestet). Bei weniger als 64 Dingen im
Blickfeld lohnt sich das nicht und wird uebersprungen.

**Detailstufen (LOD).** Jede Form bekommt beim Laden bis zu vier
einfachere Fassungen, jede etwa halb so viele Dreiecke wie die davor.
Vereinfacht wird wie in grossen Engines: Punkte verschmelzen dort, wo
es die Form am wenigsten aendert; Raender und Nahtstellen der Texturen
bleiben. Jede Stufe weiss, wie weit sie hoechstens von der echten Form
abweicht. Gezeichnet wird die einfachste Stufe, deren Abweichung auf
dem Bildschirm unter einem Pixel bleibt - man sieht also keinen
Unterschied, und es gibt kein Umspringen. Kleine Formen (unter 96
Dreiecken) bleiben wie sie sind.

**Buendeln (Instancing).** Alle sichtbaren Dinge mit gleicher Form,
gleicher Stufe und gleichem Material gehen in *einem* Aufruf an die
Grafikkarte; ihre Lagen stehen in einem Puffer. 2000 Steine kosten so
einen Aufruf statt 2000. Figuren mit Skelett werden einzeln gezeichnet.

```java
renderer.detail(1.0f);             // erlaubter Fehler in Pixeln; 0 = immer volle Form
renderer.occlusionCulling(true);   // Verdeckung an (Standard)
scene.view = 400.0f;               // Sichtweite in Metern (Weltdatei: view)
```

Gemessen mit 7500 Dingen (Stadt mit 288 Haeusern, 1500 Baeume, 5000
Steine), Blick die Strasse entlang: 198 000 statt 2,9 Millionen
Dreiecke, 1776 Dinge verdeckt, 69 Aufrufe fuer das ganze Bild samt
Schatten. Die Sichtpruefung kostet den Prozessor etwa 2 ms je Bild.

### Grafikkarte: Grundstufe und moderne Stufe

Die Engine laeuft auf jeder Grafikkarte mit OpenGL 3.3. Kann die Karte
mehr, nutzt sie das von selbst - beim Start steht auf der Konsole, was
gefunden wurde:

```
Grafik: NVIDIA GeForce ... | OpenGL 4.6 | Stufe: voll (OpenGL 4.4 oder neuer) | ...
```

| Stufe | braucht | was dazukommt |
|-------|---------|---------------|
| Grundstufe | OpenGL 3.3 | alles aus diesem Kapitel, Verdeckung auf dem Prozessor, Teilchen auf der Grafikkarte |
| GPU-Verdeckung | OpenGL 4.3 | Rechenshader: Tiefenpyramide und Verdeckung auf der Grafikkarte, indirektes Zeichnen, OpenGL meldet Fehler selbst |
| voll | OpenGL 4.4 | dazu dauerhaft abgebildete Puffer: die Lagen aller Dinge werden ohne Kopie und ohne Warten hochgeladen |

Unabhaengig von der Stufe nimmt die Engine mit, was die Karte kann:

| Faehigkeit | braucht | wozu |
|------------|---------|------|
| Shaderspeicher | OpenGL 4.1 | fertig uebersetzte Shader werden gespeichert, der naechste Start ueberspringt das Uebersetzen |
| Texturkompression | S3TC (fast jede Karte) | Texturen brauchen ein Viertel bis ein Achtel des Speichers (Kapitel 23) |
| BC7 aus KTX2 | OpenGL 4.2 | beste Bildqualitaet bei fertig komprimierten Texturen |
| Namen fuer Werkzeuge | OpenGL 4.3 | Durchgaenge, Shader und Puffer tragen ihre Namen in RenderDoc und Nsight |
| Anisotrope Filterung | OpenGL 4.6 oder Erweiterung | schraege Boeden bleiben scharf |

Macs bleiben bei OpenGL 4.1 stehen: dort laeuft die Grundstufe mit
Shaderspeicher. Vulkan, DirectX 12 und Metal nutzt die Engine nicht -
dafuer muesste sie neu geschrieben werden; was die modernen Schnittstellen
schneller macht (Verdeckung und Befehle auf der Grafikkarte, Puffer ohne
Kopie), holt die volle Stufe mit OpenGL 4.4 so weit wie moeglich nach.

**Verdeckung auf der Grafikkarte.** Zuerst wird nur das Gelaende in die
Tiefe gezeichnet. Daraus baut ein Rechenshader eine Tiefenpyramide
(jede Stufe halb so gross, jedes Pixel das fernste der vier darunter).
Ein zweiter Rechenshader prueft dann jedes Ding einzeln gegen diese
Pyramide: steht es ganz hinter einem Berg, faellt es weg; die anderen
schreibt er in eine Liste, und die Grafikkarte zeichnet genau diese -
der Prozessor muss nicht warten und nichts zuruecklesen. Das ergaenzt
die Verdeckung durch grosse Dinge auf dem Prozessor (oben). Das Bild
bleibt gleich (verglichen mit und ohne). In der Beispielwelt
`landschaft` fallen je nach Blick 70 bis 890 von rund 1100 Dingen weg.

**Shaderspeicher.** Beim ersten Start uebersetzt der Treiber jeden
Shader - bei grossen Shadern kann das Sekunden dauern. Danach legt die
Engine das Ergebnis unter `~/.agej/shader/` ab und laedt es beim
naechsten Start direkt (im Test dreimal so schnell). Der Schluessel
enthaelt Quelltext, Grafikkarte und Treiberversion: nach einem
Treiber-Update oder einer Shader-Aenderung wird einfach neu uebersetzt,
eine kaputte Datei wird ignoriert. Den Ordner darf man jederzeit
loeschen.

**Namen fuer Werkzeuge.** Wer einen Frame mit RenderDoc oder Nsight
aufnimmt, sieht jeden Durchgang als benannte Gruppe (`Schatten`,
`Szene`, `Post` ...), dazu die Namen der Shader und Bildpuffer.

**Dauerhafte Puffer.** Statt jedes Bild neuen Speicher anzufordern,
liegt ein grosser Ring bereit, in den der Prozessor direkt schreibt.
Zaeune (Fences) sorgen dafuer, dass nie ueberschrieben wird, was die
Grafikkarte noch liest. Wird der Ring zu klein, waechst er von selbst.

```java
renderer.gpu().tier();          // welche Stufe laeuft
renderer.gpuCulling(false);     // Verdeckung auf der Grafikkarte aus (zum Vergleichen)
```

Start-Schalter (hinter `java`):

```
-Dagej.gl=33                Grundstufe erzwingen, auch auf neuer Karte (zum Testen)
-Dagej.debug=true           Fehlerkontext: jede OpenGL-Warnung mit der Stelle im Code
-Dagej.shaderspeicher=false Shader jedes Mal neu uebersetzen
-Dagej.shader=<ordner>      anderer Ordner fuer den Shaderspeicher
```

`F3` zeigt in der Zeile `GPU` die Stufe und wie viele Dinge die
Grafikkarte weggelassen hat, in der Zeile `Shader`, wie viele aus dem
Speicher kamen.

### Die Durchgaenge

0. Sichtpruefung auf dem Prozessor: Zellen, Blickfeld, zu klein,
   Verdeckung, Detailstufe, Buendel
0b. Licht nachfuehren: einige Lichtproben im Zeitbudget neu rechnen
   (zuerst, wo sich etwas geaendert hat), Sonden in der Naehe von
   Aenderungen neu fotografieren; Texturen nachladen (hoechstens 24 MB
   je Bild); Teilchen einen Schritt weiter (auf der Grafikkarte)
1. Sonnenschatten: die naechste Stufe jedes Bild, die mittlere jedes
   zweite, die dritte jedes vierte, die ferne jedes achte (dreht sich
   die Sonne, alle sofort)
2. Lampenschatten im Atlas: Kegel jedes Bild, ein Punktlicht je Bild,
   neue sofort; danach das Lampengitter (Cluster) aufbauen und
   hochladen
3. Tiefe vorab: nur Tiefe, ohne Farbe (mit TAA jedes Bild um einen
   Bruchteil eines Pixels versetzt); Gelaende und Gras zuerst, sie
   verdecken am meisten. Ab OpenGL 4.3 danach Tiefenpyramide und
   Verdeckung auf der Grafikkarte
4. Verdeckung (SSAO) und Kontaktschatten aus genau dieser Tiefe, in
   einem Durchgang
5. Bewegung: nur Dinge, die sich seit dem letzten Bild bewegt haben,
   schreiben ihre Verschiebung (fuer TAA); alles andere ergibt sich aus
   Tiefe und Kamera
6. Lichtstrahlen im Nebel (nur mit `fog`), halbe Aufloesung
7. Szene: jedes Pixel wird nur einmal voll beleuchtet, weil die Tiefe
   schon feststeht; Aufkleber und Lampen aus seiner Zelle, indirektes
   Licht aus dem Probengitter; Gelaende und Gras im selben Durchgang
   Nebenbei schreibt jedes Pixel Glanz, Rauheit und Richtung fuer die
   Spiegelung im Bild.
8. Himmel nur dort, wo nichts steht (mit `time`: Himmel aus einer
   kleinen Tabelle, die jedes Bild neu gerechnet wird, Wolken, Sterne)
8a. Spiegelung im Bild: Strahlen in halber Aufloesung, dann
   eingeblendet, wo sie besser sind als die Sonde
8b. Wasser: Wellen, Spiegelung, Brechung, Schaum; unter Wasser
   danach ein eigener Durchgang (Farbe, Schleier)
9. Teilchen: ein einziger Aufruf fuer alle, Licht je Teilchen (Sonne mit
   Schatten, Lichtproben, Lampen), weich an Kanten, im Nebel
10. Bildkopie fuer Glas (nur wenn Glas sichtbar ist)
11. Durchsichtiges, von hinten nach vorn
12. Nachbearbeitung: Lichtstrahlen dazu, TAA (oder MSAA aufloesen),
    Bewegungsunschaerfe (nur mit `motionblur`), Tiefenunschaerfe (nur
    mit `dof`), Helligkeit messen und Belichtung anpassen (nur mit
    `autoexposure`), Ueberstrahlen ueber fuenf Stufen, leichtes
    Nachschaerfen (nur der Helligkeit, so gibt es keine Farbsaeume),
    ACES, Gamma, Farbtabelle, feines Rauschen gegen Farbstufen in
    dunklen Flaechen

**Was Leistung spart:** Verdecktes und Winziges gar nicht erst
zeichnen, Detailstufen, gebuendelte Aufrufe, Zellen statt jedes Ding
einzeln pruefen, Tiefe vorab (keine teure Beleuchtung fuer verdeckte
Pixel), 2048er statt 4096er Schattenkarten, gestaffelte
Schattenstufen, Schattenwerfer nur im Lichtfeld, Lampenschatten nur fuer
Dinge in Reichweite, im Kegel und je Wuerfelseite, Lampen je Zelle statt je Pixel alle,
Lichtproben mit festem Zeitbudget statt alle auf einmal, komprimierte
Texturen, Teilchen ganz auf der Grafikkarte, Spiegelung im Bild in halber
Aufloesung, zwischengespeicherte Matrizen je Knoten,
Hardware-Filter fuer Schatten, keine Rueckfrage an die Grafikkarte
waehrend des Bildes. `GlError` prueft nur alle 240 Bilder.

**Neu gebaut**: Spiegelung im Bild und Belichtungsautomatik gab es schon
einmal; die alte Spiegelung machte schwarze Flecken, die alte
Automatik las die Helligkeit zurueck und hielt dabei die Grafikkarte
an. Die neue Spiegelung blendet weich zur Sonde zurueck, die neue
Automatik bleibt ganz auf der Grafikkarte. **Entfernt**: der alte
Streuungshimmel (ersetzt durch den neuen, Kapitel 25). Die alte
Tiefenunschaerfe ist durch die neue ersetzt (Kapitel 23).

`F3` startet die Zeitmessung je Durchgang; beim naechsten `F3`
stehen die Zeiten auf der Konsole, dazu: Zeit der Sichtpruefung,
sichtbare, verdeckte und zu kleine Dinge, Aufrufe (`Zeichnungen`) und
Dreiecke.

---

## 25. Landschaft: Gelaende, Himmel, Wasser, Pflanzen, Regionen

Alles in diesem Kapitel steht auch in der Weltdatei (Kapitel 7). Die
Beispielwelt `landschaft` zeigt es zusammen.

![Landschaft](landschafttest.png)

*Oben links Wiese mit Wald am Morgen, oben rechts See am Nachmittag,
unten links Sonnenuntergang mit Lichtstrahlen, unten rechts Nacht mit
Mond und Sternen.*

### Gelaende

Ein Gelaende ist ein Hoehenbild: ein Gitter aus Hoehen, ein Punkt je
`abstand` Meter. Es wird erzeugt oder aus einem Graubild gelesen.

```java
Heightmap map = Heightmap.generate(513, 1.5f, 80.0f, 7);   // Punkte, Abstand, Hoehe, Samen
Terrain terrain = new Terrain(map);

terrain.layer(Material.textured("gelaende/wiese")).size(4);                     // deckt alles
terrain.layer(Material.textured("gelaende/kies")).size(3).heights(-100, 6).slopes(0, 24);
terrain.layer(Material.textured("gelaende/fels")).size(6).slopes(30, 90);
terrain.layer(Material.textured("gelaende/schnee")).size(5).heights(55, 1000).slopes(0, 40);
terrain.paint(7);     // Bodenarten nach Hoehe und Neigung verteilen
terrain.light();      // wie viel Himmel jeder Punkt sieht (dunkle Taeler)

scene.terrain = terrain;
```

* Die Punktzahl je Seite muss 32 mal eine Zweierpotenz plus 1 sein:
  129, 257, 513, 1025, 2049.
* `generate` baut Huegel und Bergketten und laesst danach Regen darueber
  laufen (Erosion): Rinnen, Schuttkegel, weiche Taeler. Gleicher Samen,
  gleiche Landschaft.
* `Heightmap.load("/worlds/insel.png", 1.0f, 120.0f)` liest ein Graubild;
  16 Bit geben weiche Hoehen, 8 Bit Stufen.
* Hoechstens vier Bodenarten. Jede braucht einen Texturordner (Farbe,
  Normale, ORM, am besten auch Hoehe). Mit Hoehenbild mischen sich die
  Arten wie in echt: Gras waechst zuerst in die Fugen zwischen Steinen.
* Das Gelaende ist **fest**: Spieler, Gegner und Koerper stehen darauf,
  `world.raycast` trifft es, `terrain.height(x, z)` sagt die Hoehe.
* Es ist **endlos**: hinter dem Rand geht es gespiegelt weiter bis zur
  Sichtweite (`terrain.endless = false` schaltet das ab).

So wird gezeichnet: ein einziges Gitter aus 32 x 32 Feldern wird fuer
jedes Stueck wiederverwendet (ein Aufruf fuer das ganze Gelaende). Nah
sind die Stuecke klein und fein, weiter weg jeweils doppelt so gross.
Zwischen zwei Stufen gleitet das Gitter weich hinueber - es springt
nichts. Die Hoehen liegen in einer Textur, die Normalen rechnet die
Grafikkarte daraus. An steilen Hangen werden die Texturen von drei
Seiten projiziert (nicht verzerrt), in der Ferne grossflaechig
abgewandelt (keine sichtbaren Kacheln).

### Himmel und Tageszeit

```java
scene.time(17.5f);          // Uhrzeit; schaltet den echten Himmel ein
scene.dayLength = 20 * 60;  // Sekunden fuer 24 Stunden; 0 = Zeit steht
scene.sunHeight = 60;       // Sonnenhoehe mittags in Grad
scene.clouds = 0.4f;        // 0 = klar, 1 = bedeckt
scene.wind = new Vertex(3, 0, 1);
```

Der Himmel wird wie in der Natur berechnet: Licht wird in der Luft
gestreut (blau oben, weiss am Horizont, rot und orange bei tiefer
Sonne), die Sonne selbst wird abends rot, weil ihr Licht einen langen
Weg durch die Luft hat. Daraus folgen von selbst:

* Farbe und Staerke des Sonnenlichts,
* die Farbe des Nebels (Dunst in der Ferne hat die Farbe des Himmels,
  zur Sonne hin heller),
* das Himmelslicht auf allem, was im Schatten steht,
* Wolken, die ziehen und Schatten auf den Boden werfen,
* nachts Mond und Sterne; unter etwa -4 Grad Sonnenhoehe uebernimmt der
  Mond das Hauptlicht (`scene.moonStrength`).

Aendert sich das Licht, rechnen sich Lichtproben und Spiegelungen von
selbst neu - verteilt ueber mehrere Bilder, damit nichts ruckelt.
`scene.sun(...)` oder `sky` in der Weltdatei schalten zurueck auf den
festen Himmel.

### Wasser

```java
Water see = scene.addWater(5.0f, -330, -400, -40, -20)   // Hoehe, Rechteck
        .color(0.02f, 0.09f, 0.10f)   // Farbe der Tiefe
        .clarity(4.0f)                // so viele Meter sieht man hinein
        .waves(0.25f);                // Wellenhoehe in Metern
```

* Wellen laufen mit dem Wind; kleine Kraeuselung liegt darueber.
* Das Wasser spiegelt die Szene, wo sie im Bild ist, sonst den Himmel;
  es bricht den Grund darunter und wird mit der Tiefe dunkler.
* Am Ufer und auf Wellenkaemmen bildet sich Schaum.
* Unter Wasser: eigene Farbe, Schleier, tanzende Lichtflecken auf dem
  Grund, die Oberflaeche von unten.
* Koerper treiben auf, der Spieler schwimmt (Sprungtaste = nach oben).
  `physics.buoyancy` und `physics.waterDrag` stellen das ein.

### Gras

```java
terrain.grass(0, 110);                 // auf Bodenart 0, 110 Halme je m²
terrain.grassHeight = 0.45f;
terrain.grassReach = 60;               // bis hierher sieht man Halme
terrain.grassColor = new Vertex(0.25f, 0.34f, 0.11f);
```

Die Halme kosten **keinen Speicher**: die Grafikkarte wuerfelt Ort,
Groesse und Drehung jedes Halms selbst aus (immer gleich) und liest
Hoehe und Bodenart aus dem Gelaende. Gezeichnet wird in Feldern von
16 x 16 m; verdeckte und nicht sichtbare Felder fallen weg, in der
Ferne werden die Halme duenner gesaet und dafuer breiter. Gras wiegt
sich in Boeen und weicht vor der Kamera aus. Auf steilen Hangen und
unter Wasser waechst keins.

### Baeume, Steine und Wind

```java
Mesh stamm = Plants.trunk(3);    // Stamm mit Aesten, etwa 7 m
Mesh krone = Plants.crown(3);    // Blaetterkarten rund um die Krone
Mesh stein = Plants.rock(5);     // unregelmaessiger Stein

Material rinde = Material.textured("pflanzen/rinde").wind(0.0015f);
Material laub = Material.textured("pflanzen/laub").cutout(0.45f).wind(0.004f).translucency(0.5f);

Planting wald = new Planting(scene.terrain, scene.waters())
        .area(40, 100, 170, 230).on(0).size(0.8f, 1.3f).spacing(9).steepest(28);

for (float[] stelle : wald.spots(60, 1)) {
    Planting.place(scene, stelle, stamm, rinde);
    Planting.place(scene, stelle, krone, laub);
}
```

* `wind(...)` laesst alles mit diesem Material im Wind wiegen - je
  hoeher ueber dem Fuss, desto mehr. Die Schatten wiegen mit.
* `translucency(...)` laesst Sonne durch Blaetter scheinen.
* `Planting` setzt nur auf die gewuenschte Bodenart, nicht zu steil,
  nicht ins Wasser und mit Mindestabstand. Gleicher Samen, gleicher Wald.
* Jede Stelle ist `{x, y, z, drehung, groesse}`; eigene Modelle kann man
  genauso setzen.
* Viele gleiche Baeume werden gebuendelt und bekommen Detailstufen
  (Kapitel 24) - die Beispielwelt hat rund 2000 Baeume.

### Regionen nachladen

Fuer Welten, die zu gross sind, um alles auf einmal zu laden, wird die
Welt in quadratische Regionen geteilt. Jede Region ist eine eigene
Weltdatei:

```
worlds/landschaft.world          Gelaende, Himmel, Wasser, Materialien, Formen
worlds/landschaft/0_0.world      Region x 0..128, z 0..128
worlds/landschaft/-1_0.world     Region x -128..0, z 0..128
...
```

In der Hauptdatei:

```
stream landschaft 128 320        Ordner, Regionsgroesse in m, Reichweite in m
```

* Regionen im Umkreis der Kamera werden auf einem eigenen Faden gelesen:
  Zeilen, Formen, Detailstufen und Texturbilder. Der Hauptfaden haengt
  nur noch das fertige Ergebnis ein, hoechstens eine Region je Bild -
  es gibt kein Ruckeln.
* Regionen weiter weg als Reichweite plus halbe Regionsgroesse werden
  wieder entfernt (samt Lampen, Aufklebern und festen Koerpern). Der
  Puffer verhindert staendiges Laden und Entladen an der Grenze.
* Eine Region darf `object`, `plant`/`with`/`solid`, `scatter`, `mesh`,
  `material`, `light`, `decal`, `collider` und `model` enthalten. Sie
  kennt alle Formen und Materialien der Hauptdatei. Modelle werden in
  Regionen fest (ohne Animation); Figuren gehoeren in die Hauptdatei.
* Fehlt eine Datei, bleibt die Region leer - kein Fehler. Kaputte
  Regionen stehen in `world.streaming().errors()` und auf der Konsole.
* `Game` ruft `world.stream(camera.position)` jedes Bild selbst auf.
  Fuer einen Ladebildschirm: `world.streaming().finish(world)` wartet,
  bis alle angeforderten Regionen da sind.

### Was Leistung spart

* Gelaende: ein Gitter fuer alles, ein Aufruf, feine Stuecke nur nah,
  unsichtbare Stuecke fallen weg, Normalen und Hoehen aus Texturen.
* Gras: kein Speicher, kein Hochladen, Felder mit Sichtpruefung und
  Verdeckung, ausgeduennt in der Ferne.
* Himmel: kleine Tabellen (256 x 64 und 192 x 108) statt Streuung fuer
  jedes Pixel; die Wolken kosten eine Rechnung je Himmelspixel.
* Wasser: nahe Stuecke fein, ferne grob; die Spiegelung nutzt das
  schon gezeichnete Bild.
* Proben und Spiegelungen bei Lichtwechsel verteilt: 8 Proben je Bild.
* Regionen: alles Teure im Hintergrund, eingehaengt eine je Bild.

---

## 26. Wenn etwas nicht geht

* **Zu dunkel oder zu hell**: `exposure` in der Weltdatei.
* **Schatten zu grob**: `cascades 3` verwenden; mit `cascades 1`
  deckt eine Karte alles und wird grob.
* **Schwarze Flecken**: kaputte Werte (NaN) werden jetzt vor dem
  Ueberstrahlen auf Schwarz gesetzt und koennen sich nicht mehr
  ausbreiten. Bleiben Sprenkel neben Lampen, `shadows 0` probieren.
* **Meldung "OpenGL-Fehler in ..."**: der genannte Durchgang ist schuld.
* **Dunkles Viereck unter einer Laterne**: das ist der Schatten des
  Mastes, weil das Licht knapp ueber seinem Ende sitzt. Licht und
  Leuchtkugel etwas hoeher setzen oder die Lampe `schattenlos` machen.
* **Nebel leuchtet zu stark oder gar nicht**: `volumetric` (Weltdatei)
  bzw. `scene.volumetric` anpassen; ohne `fog` gibt es keine Strahlen.
* **Lampe leuchtet nicht**: Reichweite (`range`) zu klein oder Farbe zu
  dunkel - Lampen brauchen Werte deutlich ueber 1 (etwa 25 13 5.5).
* **"Modell nicht ladbar: ..."**: Pfad beginnt mit `/models/...` und
  die Datei liegt unter `src/main/resources/models/`. Bei `.gltf`
  muessen `.bin` und Bilder daneben liegen.
* **Modell ist riesig, winzig oder liegt**: in Blender "Masstab
  anwenden" (Strg+A) und neu exportieren, oder `scale(...)` /
  `rotation(...)` am Actor.
* **"Animation 'x' gibt es nicht"**: die Meldung nennt alle vorhandenen
  Namen.
* **"Keine Texturen gefunden in ..."**: Ordner liegt nicht unter
  `src/main/resources/textures/` oder die Dateinamen enthalten keine der
  erkannten Arten (Kapitel 6). Die Form bleibt dann einfarbig.
* **"Textur nicht ladbar: ..."**: Bildformat pruefen (PNG, JPG oder
  KTX2, kein EXR/TGA). Statt des Bildes bleibt der Platzhalter stehen.
* **Oberflaeche wirkt "falsch herum" beleuchtet**: DirectX-Normalen, die
  nicht `DX` im Namen tragen - umbenennen oder `normalFlipGreen = true`.
* **Glas bleibt schwarz**: das Material auf `refracting = false` setzen;
  es wird dann nur ueber `alpha` gemischt.
* **Eine Sonde darf nicht in einem Objekt stecken.** Sie fotografiert
  von ihrem Punkt aus in alle sechs Richtungen - steht sie in der Kiste,
  spiegelt die ganze Szene das Innere der Kiste.
* **Viele gleiche Dinge sind langsam**: jedes Ding bekommt seine eigene
  Form (`Mesh.sphere(...)` in der Schleife). Form und Material einmal
  bauen und teilen, dann wird gebuendelt (Kapitel 6).
* **Etwas fehlt, das zu sehen sein muesste**: zum Vergleich
  `renderer.occlusionCulling(false)` und `renderer.detail(0)`. Aendert
  sich dann etwas, bitte melden - beides soll das Bild nicht aendern.
* **Ferne Dinge verschwinden zu frueh**: `view` bzw. `scene.view`
  erhoehen (Standard 100 m).
* **Erstes Laden dauert laenger**: die Detailstufen werden beim Backen
  einmal berechnet (eine Kugel mit 12 000 Dreiecken etwa 0,1 s).
* **Etwas zieht Schlieren**: TAA kennt die Bewegung jedes Dings und
  der Knochen jeder Figur. Zieht trotzdem etwas nach, zum Vergleich
  `renderer.temporalAntialiasing(false)`; mit `motionblur` ist ein
  leichter Schleier bei schneller Bewegung gewollt.
* **Licht aendert sich nicht, nachdem eine Lampe ausgeschaltet wurde**:
  `renderer.lightBudget(...)` steht auf 0, oder die Lampe ist schwaecher
  als die Schwelle (sehr kleine Aenderungen loesen nichts aus).
  `F3` zeigt unter `Lichtproben`, wie viele noch warten.
* **Spiegelung flackert an Bildrand oder Kanten**: das ist die Grenze
  der Spiegelung im Bild - was nicht im Bild ist, kann sie nicht zeigen.
  Dort blendet sie zur Sonde; `renderer.screenReflections(false)` zum
  Vergleich.
* **Strasse wirkt nass, soll aber trocken sein**: `rain` oder `wet`
  steht noch in der Weltdatei.
* **Bild pumpt hell und dunkel**: `autoexposure` mit kleineren Werten
  (`autoexposure on 1 0.5`) oder abschalten und `exposure` setzen.
* **Farben wirken falsch**: `grade 1 1 0 0` ist neutral; eine `lut` muss
  1024 x 32 gross sein (32 Felder nebeneinander) und aus einer neutralen
  Tabelle entstanden sein.
* **Erster Start dauert laenger als die folgenden**: die Texturen
  werden einmal komprimiert und dann aus `~/.agej/texturen/` gelesen.
* **Texturen erscheinen erst grau, dann scharf**: sie werden
  nachgeladen; bei knappem Budget auch mit kleinerer Stufe.
  `renderer.textureBudget(...)` erhoehen.
* **"KTX2 mit Zusatzkompression ... wird nicht unterstuetzt"**: die
  Datei ohne Basis/Zstd speichern (in `toktx` ohne `--encode` und ohne
  `--zcmp`), oder PNG nehmen.
* **Rauch verschwindet vor der Kamera**: gewollt - Teilchen blenden
  direkt vor der Kamera aus, damit nichts das Bild zudeckt.
* **Funken fallen durch den Boden**: nur hinter Waenden oder am
  Bildrand, wo die Tiefe fehlt; man sieht es dort nicht.
* **Aufkleber fehlt**: Kasten zu duenn (`size`-Tiefe mindestens 0.2),
  falsche Richtung (Boden: ohne Drehung, Wand: `onWall`) oder die
  Konsole meldet "Aufkleber nicht ladbar: ...".
* **Alles unscharf**: `dof` steht in der Weltdatei oder `scene.dof > 0`;
  mit `0` aus.
* **"Gelaende braucht 32*2^n+1 Punkte"**: Punktzahl auf 129, 257, 513,
  1025 oder 2049 setzen (auch beim Graubild).
* **Gelaende treppig**: Graubild mit 8 Bit - 16 Bit nehmen oder das Bild
  vorher weichzeichnen.
* **Kein Gras**: `grass` braucht eine Dichte ueber 0 und eine Bodenart,
  die dort wirklich liegt; auf steilen Hangen und unter Wasser waechst
  keins.
* **Baeume schweben oder stecken tief**: die Form muss bei y = 0 anfangen
  (Fuss). `Planting.sink(...)` versenkt den Fuss etwas.
* **Himmel bleibt wie frueher**: `time` fehlt, oder spaeter in der Datei
  steht noch `sky`/`sun`/`moon` - das schaltet zurueck.
* **Nachts alles schwarz**: `scene.moonStrength` oder `exposure` erhoehen.
* **Region fehlt**: Dateiname `x_z.world` (Regionsnummer, nicht Meter)
  im Ordner unter `worlds/`; Fehler stehen in `world.streaming().errors()`.
* **Stufe bleibt "Grundstufe", obwohl die Karte neu ist**: Treiber
  aktualisieren; Laptops mit zwei Grafikkarten starten Java oft auf der
  schwachen - in den Grafikeinstellungen von Windows `java.exe` auf
  "Hohe Leistung" stellen. `-Dagej.gl=33` darf nicht gesetzt sein.
* **Erster Start nach einem Treiber-Update dauert laenger**: die Shader
  werden einmal neu uebersetzt und gespeichert; danach geht es wieder
  schnell.
* **"Shader ... nicht gelinkt" nur auf einem Rechner**: zum Vergleich
  `-Dagej.shaderspeicher=false`; hilft das, den Ordner
  `~/.agej/shader/` loeschen.
* **Etwas fehlt nur mit moderner Stufe**: `renderer.gpuCulling(false)`
  zum Vergleich, dann `-Dagej.gl=33`; aendert sich etwas, bitte melden.
* **Kein Ton**: `audio.load` gibt `null` zurueck, wenn die Datei fehlt;
  `NightSounds` weicht beim Schritt auf ein erzeugtes Geraeusch aus.
  "Kein Tonausgang" heisst: kein Geraet gefunden - das Spiel laeuft
  trotzdem, der Mischer laeuft stumm im Takt weiter.
* **Geraeusch fehlt, obwohl es spielt**: weiter weg als `far` (Standard
  60 m, `range(near, far)`), der Bus ist leise oder stumm, oder
  `audio.pause(true)` ist noch aktiv.
* **Klingt verwaschen**: zu viel Hall - `acoustics`/`reverb` mit
  kleinerem Anteil (drittes Zahl) oder mehr Daempfung.
* **Musik setzt aus**: WAV liegt nicht unter `src/main/resources/music/`
  oder ist komprimiert (MP3/OGG wird nicht gelesen; als WAV speichern).
* **Doppler klingt komisch**: `at(...)` nur einmal je Bild aufrufen.
  Spruenge schneller als 150 m/s gelten als Versetzen und machen keinen
  Doppler.
