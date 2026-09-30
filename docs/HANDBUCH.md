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

Drei Spiele, eine Testwelt und ein Oberflaechen-Beispiel liegen schon bei:

| Spiel | Paket | zeigt |
|-------|-------|-------|
| Ueberlebe die Nacht | `game.night` | grosses Spiel: Menues, Mehrspieler, Karten, Musik |
| Kristalle sammeln | `game.collector` | kleinstes Spiel: Welt, Spieler, Gegenstaende, Anzeige |
| Arena | `game.arena` | Gegner in Wellen, Leben, Schiessen, Hauptmenue, Pause, Einblendungen |
| Testwelt | `game.testwelt` | kleine Landschaft: Tageszeit, Wetter, Regen, Gewitter zum Ausprobieren |
| Oberflaechen-Beispiel | `game.menue` | Hauptmenue und Anzeige aus dem Oberflaechen-Editor, per Name im Code verbunden |

```
mvn compile exec:java     starten (com.example.game.Main)
mvn test                  alle Pruefungen (com.example.Tests)
mvn package               lauffaehiges Jar in target/
mvn package -Pbacken      dazu Texturen und Detailstufen vorab backen
mvn verify -Pinstaller    Spiel mit eigener Java-Laufzeit (Kapitel 29)
mvn compile exec:java -Dexec.mainClass=com.example.game.EditorMain -Dexec.args=dorf
                          Editor (Kapitel 29)
mvn compile exec:java -Dexec.mainClass=com.example.game.AnimationEditorMain -Dexec.args=held
                          derselbe Editor, gleich im Bereich Animation (Kapitel 32)
mvn compile exec:java -Dexec.mainClass=com.example.game.TestweltMain
                          Testwelt: Tageszeit und Wetter ausprobieren (Kapitel 34)
mvn compile exec:java -Dexec.mainClass=com.example.game.MenueDemoMain
                          Oberflaechen-Beispiel: Menue und Anzeige (Kapitel 35)
mvn compile exec:java -Dexec.mainClass=com.example.engine.online.MasterServer
                          Vermittlung: Serverliste, Spielersuche (Kapitel 33)
mvn compile exec:java -Dexec.mainClass=com.example.game.arena.ArenaServer
                          dedizierter Arena-Server (Kapitel 33)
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
          EditorMain.java   startet den Editor
          AnimationEditorMain.java  startet den Editor im Bereich Animation
          TestweltMain.java startet die Testwelt (Kapitel 34)
          MenueDemoMain.java startet das Oberflaechen-Beispiel (Kapitel 35)
          night/            Ueberlebe die Nacht
          collector/        Kristalle sammeln
          arena/            Arena
          testwelt/         Testwelt: Landschaft, Tageszeit, Wetter
          menue/            Oberflaechen-Beispiel
  src/main/resources/       shaders/, worlds/, models/, animations/, sounds/, music/, lang/, ui/
  src/test/java/            Pruefungen
```

```
engine                 Game (Grundklasse fuer Spiele), Key (Tastennamen),
                       GraphicsSettings (Grafikstufen, Anzeige), Options (Optionsseite)
engine.math            Vertex, Matrix, Rotation (Quaternion)
engine.mesh            Mesh (Formen, OBJ laden), Rig (gewichtete Gliedmasse)
engine.scene           Scene, Node, Material, Light, ParticleKind
engine.render          Renderer, Camera, Cascades, ShadowMap, PointShadow,
                       Ssao, Sky, EnvMap, Particles, PostProcess, Frustum,
                       FullScreen, Shader, GlError, Profiler, Gpu, GpuCulling,
                       Modern (OpenGL 4.3+), StreamRing, ShaderCache, IrradianceVolume,
                       ProbeSchedule, SceneWatch, Reflections, AutoExposure,
                       ColorGrade, MotionBlur, Textures, TextureStreamer,
                       TextureData, TextureCache, BlockCompress, Ktx2
engine.physics         PhysicsWorld, RigidBody, Shape, Part, TriangleMesh, Bodies,
                       Joint, Joints, Ragdoll, Vehicle, Character, PhysicsHit,
                       Controller (Kapitel 26)
engine.model           Model (glTF und FBX laden), Actor (Figur in der Szene, Animationen),
                       Animator, Motion, Pose (Mischen, Zustaende, Ebenen),
                       Face, LipSync (Gesicht), Retarget, Bones (Uebertragen),
                       Ground (Fuss-IK)
engine.anim            Bone, Skeleton, BoneTrack, Clip (Skelett von Hand)
engine.nav             NavMesh, NavConfig, NavInput, NavAgent (Navigationsnetz, Kapitel 27)
engine.ai              Tree, Brain, Blackboard, Task, Status, Sequence, Selector,
                       Priority, Parallel, Shuffle, Invert, Succeed, Repeat,
                       Cooldown, Limit, Guard, Condition, Action, Wait
                       (Verhaltensbaeume, Kapitel 27)
engine.world           World, WorldFile, WorldLoader, Player, Body, Physics,
                       Collider, Ray, Hit, Mob, MobTasks, PathFinder, Item, Inventory,
                       Health, Emitter, Animation, GameState, SaveGame,
                       Settings
engine.database        Database, Table, Row
engine.ui              Window, Input, Gamepad, Controls, Language, Gui, Menus,
                       Theme, Frame, Panel, Spacer, Tabs, Widget, Label,
                       Button, TextField, Checkbox, Radio, RadioGroup,
                       Slider, Dropdown, Bar, Menu, ValueField, Splitter,
                       Pointer, Text, FontAtlas
engine.audio           Audio, Voice, Bus, Sound, SoundEvent, Music, Wav,
                       SoundSpot, ReverbZone
engine.net             Multiplayer, GameServer, Member, Room, Peer, LanGame,
                       Lan, Client, Connection, Text (Lobby, Raeume, Nachrichten)
engine.netcode         NetServer, NetClient, NetPlayer, Command, EntityState,
                       Snapshot, Walker, Simulation, Solids, History, Hitboxes,
                       Shot, AntiCheat, Link, UdpTransport, SimulatedNetwork,
                       BitWriter, BitReader (Actionspiele, Kapitel 28)
engine.editor          Editor, EditorShell, Outline, Inspector, AnimationWorkspace,
                       WorldDocument, Lens (Editor, Kapitel 29),
                       EditorPanels, AssetBrowser, Thumbnails, MaterialBlock,
                       MaterialPanel, TerrainPanel, TimelinePanel, TimelineView
                       (Kapitel 31)
engine.cinema          Sequence, Cutscene (Zwischensequenzen, Kapitel 31)
engine.assets          Resources (Dateizugriff), Baked (Zwischenspeicher),
                       AssetBaker (Backen, Kapitel 29)
engine.tools           FrameStats, StatsView (Leistungsanzeige), CrashReport,
                       Log, HotReload (Kapitel 29)
engine.jobs            Jobs (Helfer auf mehreren Kernen, Kapitel 29)
                       Neu in engine.render: Ssgi (Streulicht), TextureFeedback,
                       GpuClock; in engine.world: Cloth (Kapitel 30)
                       Neu in engine.model: Fbx, FbxFile; in engine.terrain:
                       TerrainBrush; in engine.world: Prefab, WorldSyntax (Kapitel 31)
                       Neu in engine.model: MotionDatabase, MotionMatching,
                       AnimationGraph; in engine.editor: GraphView,
                       AnimationEditor (Kapitel 32)
engine.online          SecureTransport, NatTransport, Relay, PortMapping, Mux, NetStack,
                       Messenger, MasterServer, Matchmaker, Ticket, Gate, Rating,
                       ServerHost, Identity, Crypto, OnlineConfig (Kapitel 33)
engine.voice           VoiceChat, VoiceRelay, SpeechCodec, Microphone, VoiceInput (Kapitel 33)
engine.platform        Platform, SteamPlatform, LocalPlatform, Achievements, Cloud,
                       Workshop, Saves (Kapitel 33)
```

**Die Richtung ist fest:** `game` darf alles aus `engine` benutzen,
`engine` benutzt nie etwas aus `game`. Braucht ein Spiel etwas, das
es noch nicht gibt, schreibt man es zuerst im eigenen Spielpaket.
Erst wenn es mehrere Spiele brauchen koennten und es nichts
Spielbestimmtes mehr enthaelt, wandert es in die Engine.

**Pruefungen.** `Tests` startet alle Gruppen nacheinander:
`PhysicsTest`, `DynamicsTest`, `UiTest`, `WorldTest`, `GameTest`,
`AnimTest`, `MotionTest`, `MatchingTest`, `NavTest`, `AiTest`, `SystemsTest`, `NetcodeTest`,
`OnlineTest`, `VoiceTest`, `PlatformTest`,
`ToolsTest`, `EditingTest`, `ModelTest`, `FbxTest`, `RenderTest`, `NetTest`,
`DatabaseTest`, `AudioTest`, `NightTest` und
die Grafikgruppen.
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
| `gamepad` | das erste angeschlossene Gamepad |
| `controls` | Aktionen wie `"springen"` mit Tasten- und Gamepad-Belegung (Kapitel 27) |
| `settings` | alles, was in `agej.cfg` gespeichert wird (Kapitel 22) |
| `graphics` | Grafikstufe, Aufloesung, Vollbild, VSync (Kapitel 27) |
| `options` | die fertige Optionsseite (Kapitel 27) |
| `window` | das Fenster |

Hilfen:

| Aufruf | macht |
|--------|-------|
| `load("name")` | liest `worlds/name.world`, gibt den Startpunkt zurueck |
| `bake()` | Licht und Schatten neu backen (nach Aenderungen an der Welt) |
| `key(Key.W)` | Taste gerade gedrueckt? |
| `pressed(Key.E)` | Taste in diesem Bild **neu** gedrueckt? (einmal je Druck) |
| `pressed("benutzen")` | Aktion neu ausgeloest - Taste **oder** Gamepad, wie belegt |
| `down("rennen")` | Aktion gehalten |
| `clicked()` | Aktion `angriff` neu ausgeloest (Maus links oder RT, nur bei gefangenem Mauszeiger) |
| `walk(player)` | laufen, rennen, ducken, springen - Tastatur oder linker Stick (stufenlos) |
| `lookAround(player)` | Maus oder rechter Stick dreht die Kamera, Kamera sitzt am Kopf des Spielers |
| `openOptions()` | oeffnet die Optionsseite (Grafik, Anzeige, Steuerung, Ton, Sprache) |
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
in `update`: `lookAround(player)`. Die Figur steigt Stufen bis 35 cm
hinauf, laeuft Rampen bis 50 Grad, faehrt auf bewegten Plattformen mit
und schiebt leichte Kisten (Kapitel 26).

### Dinge, die fallen, rollen und kippen

```java
Node kiste = scene.add(Mesh.cube(), holz).position(0, 3, 0);
world.add(Bodies.box(kiste, 20));              // 20 kg, folgt jetzt der Physik

RigidBody kugel = world.add(new RigidBody(Shape.sphere(0.3f), 5).at(2, 4, 0));
kugel.show(scene.add(Mesh.sphere(16, 24), metall).scale(0.3f));
kugel.push(new Vertex(0, 0, -30));             // anschubsen
```

Tueren, Ketten, Stoffpuppen und Autos: Kapitel 26.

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
world.bakeNav(20.0f);                      // einmal: Navigationsnetz fuer Gegner

Mob gegner = new Mob(8, 0, 8).name("Wache").brain(MobTasks.hunter());
gegner.speed = 2.5f;
gegner.show(scene.add(Mesh.capsule(1.4f, 0.35f, 12, 6), Material.matt(0.8f, 0.1f, 0.1f)));
gegner.patrol(new Vertex(8, 0, 8), new Vertex(-8, 0, 8));
gegner.behaviour((mob, w, dt) -> mob.think(w, player.body.position, dt));
gegner.onAttack((mob, schaden) -> player.health.damage(schaden));
world.spawn(gegner);
```

`think` erledigt Streife, Sehen, Verfolgen, Suchen und Angreifen - mit
Gehirn nach dem Verhaltensbaum, ohne Gehirn nach dem alten einfachen
Ablauf. Eigene Baeume und das Netz: Kapitel 27. Wer ganz anderes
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
start.stack(new Button("Optionen").onPress(this::openOptions));
start.stack(new Button("Beenden").onPress(this::quit));
```

Die Optionsseite (`openOptions()`) bringt die Engine fertig mit: Grafik,
Anzeige, Steuerung, Ton und Sprache (Kapitel 27). Eigene Seiten baut man
genauso wie `start`. Texte kommen besser aus der Sprachdatei:
`new Button("").key("mein.spielen")` (Kapitel 27).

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
if (pressed("pause")) {                  // Esc oder Start auf dem Gamepad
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
zusammen in einer Klasse: Hauptmenue, Optionen, Pause, Verloren-Seite
und Lebensanzeige.

**Mit Tastatur und Gamepad bedienen.** Jede Seite laesst sich ohne Maus
bedienen: Pfeile, Steuerkreuz oder linker Stick waehlen, Eingabe oder A
bestaetigt, Esc oder B geht zurueck, links/rechts stellt Regler und
Listen, Bild hoch/runter oder LB/RB wechseln Reiter. Das Spiel muss
dafuer nichts tun.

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

Fuer schnelle Actionspiele (Schiessen, Rennen, Kaempfen) gibt es
`engine.netcode`: der Server entscheidet, der Client sagt voraus,
fremde Spieler gleiten, Treffer werden in der Zeit zurueckgerechnet.
Kapitel 28, Vorbild: Arena online.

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
| Online-Action (Schiessen, Koop, Wettkampf) | `NetServer` + `NetClient`, `Walker`, `hitscan` | `game.arena` (Online eroeffnen / beitreten), Kapitel 28 |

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
navmesh   <halbe breite> [zelle] [radius hoehe [stufe]]   Navigationsnetz nach dem Laden backen
reflection <wert>                    Staerke der Spiegelung
exposure  <wert>                     Belichtung
bloom     <wert>                     Staerke des Ueberstrahlens
autoexposure [on|off] [heller dunkler]   Belichtung passt sich an wie ein Auge;
                                     Tempo je Sekunde, Standard 3 (heller) und 1 (dunkler)
grade     <saettigung> <kontrast> [waerme] [toenung]   Farbabstimmung, 1 1 0 0 = neutral
lut       <bild.png>                 Farbtabelle (Breite = Hoehe x Hoehe, etwa 1024 x 32)
motionblur <0..1>                    Bewegungsunschaerfe
rain      <0..1>                     die ganze Welt nass: dunkler, glaenzend, spiegelt
                                     (fallenden Regen macht weather regen)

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
mesh      <name> tree|treeleaves [samen] [hoehe]        Laubbaum: Holz oder Blaetter (Kapitel 34)
mesh      <name> spruce|spruceneedles [samen] [hoehe]   Fichte: Holz oder Nadeln
mesh      <name> bush|bushwood [samen] [hoehe]          Busch: Blaetter oder Zweige
mesh      <name> boulder [samen]     Felsbrocken mit Bruchflaechen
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
body      <box|sphere|capsule|mesh> [masse] [reibung] [sprung]   das letzte object wird beweglich
                                     (masse 0 = fest); mesh = genaue feste Form aus Dreiecken
collider  mesh                       das letzte object als feste Form aus seinen Dreiecken
joint     hinge <a> <b|welt> <x y z> <achse x y z> [min max]   Scharnier (Tuer), Grad
joint     ball  <a> <b|welt> <x y z>          Kugelgelenk (Kette)
joint     fixed <a> <b> <x y z>               fest verbunden
joint     rope  <a> <b|welt> <x y z>          Seil vom Punkt bis zur Mitte von a
prefab    <name> <x y z> [drehung] [groesse]   Bauteil aus /prefabs/<name>.prefab (Kapitel 31)
ragdoll   <x y z> [groesse]          Stoffpuppe aus 11 Teilen (Farbe: letztes material)
vehicle   <x y z> [richtung]         Auto mit vier gefederten Raedern (Farbe: letztes material)
light     <x y z> <r g b> <reichweite> [schattenlos]      Laterne: etwa 25 13 5.5
spot      <x y z> <richtung x y z> <r g b> <reichweite> <winkel> [schattenlos]
particles <x y z> <richtung x y z> <streuung> <r g b> <groesse> [dauer] [rate] [art]
                                     art: glut (Standard), funken, feuer, rauch, staub, blaetter
fire      <x y z> [groesse] [licht]  Feuer mit Rauch und flackerndem Licht (licht 0 = ohne)
smoke     <x y z> [groesse] [rate] [r g b]   Rauchsaeule
sparks    <x y z> [richtung x y z] [rate]    Funken, prallen an Boden und Waenden ab
addon     <art> [name=wert ...]      Erweiterung am letzten object/model: streuen (Gras, Blumen,
                                     Steine, Bueschen) oder ausstossen (Rauch, Feuer, Funken, Staub,
                                     Blaetter, Glut); an=0 schaltet aus (Kapitel 35)

time      <stunde>                   echter Himmel mit Tageszeit (statt sky/sun/moon)
daylength <minuten>                  so lange dauert ein ganzer Tag; ohne: Zeit steht
clouds    <0..1>                     Wolken
weather   <art> [wechsel_min] [uebergang_s]   Wetter: klar, heiter, wolkig, bedeckt, regen,
                                     gewitter; steuert Wolken, Regen, Naesse, Wind, Blitze
                                     (Kapitel 34); wechsel_min > 0 = wechselt von selbst
wind      <x y z>                    Wind fuer Gras, Blaetter, Wolken und Wellen (m/s)
terrain   <punkte> <abstand> <hoehe> <samen> [form]  Gelaende erzeugen (punkte = 129, 257, 513, 1025 ...);
                                     form: leer, flach, huegel, berge, insel, tal, gemischt (Standard)
terrain   <bild.png> <abstand> <hoehe> [tiefste]  oder aus einem Graubild (16 Bit empfohlen)
terrainlayer <material> <meter> [hoehe_von hoehe_bis] [neigung_von neigung_bis]
                                     Bodenart; die erste deckt alles, jede weitere malt darueber
terrainpaint <bild.png>              gemalte Bodenarten (RGBA), nach den terrainlayer (Kapitel 31)
grass     <bodenart> <halme je m2> [hoehe] [reichweite]
grasscolor <r g b>
grassalso <bodenart> <anteil 0..1>  Gras auch auf einer zweiten Bodenart, duenner (Waldrand, Lichtung)
water     <hoehe> <x1 z1> <x2 z2> [klarheit] [wellen]  See oder Meer als Rechteck
watercolor <r g b>                   Farbe des letzten water
waterfoam <0..1>                     Schaum am Ufer und auf Wellen des letzten water (Standard 1)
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

Es liegen sechs Welten bei. `dorf`, `landschaft` und `wald` sind die
Karten des Spiels; `default` und `nacht` sind Beispielwelten, die die
Pruefungen laden; `landschaft` zeigt dazu Gelaende, Wald, See, Tageszeit
und nachladende Regionen; `villa` liegt weiter bei, steht aber nicht in
der Kartenwahl.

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

**Karten.** `Altes Dorf` (`dorf`), `Landschaft` (`landschaft`),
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

Alle Spiele fragen **Aktionen** ab, keine festen Tasten. Die Belegung
laesst sich in den Optionen unter "Steuerung" aendern und wird in
`agej.cfg` gespeichert (Kapitel 27).

| Aktion | Tastatur / Maus | Gamepad | Wirkung |
|--------|-----------------|---------|---------|
| `vor` `zurueck` `links` `rechts` | W S A D | linker Stick | gehen (Stick stufenlos) |
| `blick_...` | Maus | rechter Stick | umsehen |
| `rennen` | Umschalt | linker Stick druecken | rennen |
| `ducken` | Strg | B | ducken |
| `springen` | Leertaste | A | springen; als Zuschauer: naechste Kamera |
| `benutzen` | E | X | aufheben, benutzen |
| `angriff` | Maus links | RT | schiessen, schlagen |
| `zielen` | Maus rechts | LT | zielen |
| `licht` | F | Y | Taschenlampe an/aus |
| `pause` | Esc | Start | Pause |
| `menue_...` | Pfeile, Eingabe, Esc | Steuerkreuz, A, B | Menues bedienen |
| `reiter_...` | Bild hoch / runter | LB / RB | Reiter wechseln |
| `leistung` | F3 | - | Leistungsanzeige ein/aus (Kapitel 29) |

---

## 11. Eigene Oberflaeche

Oberflaeche besteht aus **Rahmen** (`Frame`) und darin **Bausteinen**.
Seit Schritt 8 ordnet ein richtiges Layout die Bausteine an: man sagt
nur noch *wie* (untereinander, nebeneinander, Raster), die Groessen
rechnet die Engine aus der Schrift aus.

```java
Frame panel = gui.add(new Frame("Einstellungen"));
panel.at(24, 24);
panel.size(420, 480);
panel.scrollable = true;

panel.stack(new Label("bereit"));
panel.stack(new Slider("Sichtfeld", 40, 110).step(1)
        .onChange(v -> camera.fieldOfView = v));
panel.stack(new Dropdown("Schattenstufen").add("eine").add("zwei").add("drei")
        .onChange((index, text) -> renderer.shadowCascades(index + 1)));
panel.stack(new Button("Beenden").onPress(this::quit));
```

Es gibt `Label` (auch mehrzeilig mit `\n`), `Button`, `TextField`,
`Checkbox`, `Radio` mit `RadioGroup`, `Slider`, `Dropdown`, `Bar`
(Balken) und `Tabs` (Reiter). `stack` legt untereinander; der Rahmen
enthaelt dafuer ein `Panel` (`frame.body`).

### Panels: untereinander, nebeneinander, Raster

```java
Panel zeile = frame.stack(Panel.row());            // nebeneinander
zeile.add(new Button("Zurueck"));
zeile.add(new Spacer(0).grow(1));                  // schiebt den Rest nach rechts
zeile.add(new Button("Weiter"));

Panel raster = frame.stack(Panel.grid(2));         // Beschriftung | Regler
raster.add(new Label("Lautstaerke"));
raster.add(new Slider("", 0, 1));

Panel knoepfe = frame.stack(Panel.even(2));        // gleich breite Spalten
knoepfe.add(new Button("Optionen"));
knoepfe.add(new Button("Beenden"));
```

| Einstellung | macht |
|-------------|-------|
| `Panel.column()` / `row()` / `grid(n)` / `even(n)` | Richtung bzw. Raster mit n Spalten (`even`: gleich breit) |
| `padding`, `spacing` | Innenabstand, Abstand zwischen Bausteinen |
| `cross` | quer zur Richtung: `START`, `CENTER`, `END`, `FILL` (Standard: fuellen) |
| `justify` | laengs: `START`, `CENTER`, `END` - wenn Platz uebrig ist |
| `baustein.grow(1)` | bekommt den uebrigen Platz (mehrere teilen nach Anteil) |
| `baustein.prefer(b, h)` | feste Wunschgroesse statt der natuerlichen |
| `baustein.minWidth` | mindestens so breit |
| `baustein.align(...)` | eigene Querausrichtung fuer diesen einen |
| `scrollable` / `scrolling()` | Inhalt rollt mit Mausrad, Rollbalken rechts, ausserhalb wird abgeschnitten |
| `background`, `outline` | Flaeche und Rand fuer Abschnitte |

Die Groessen kommen aus der Schrift: ein Knopf ist so breit wie sein
Text plus Rand, ein Label so hoch wie seine Zeilen. Zu lange Texte in
Knoepfen enden mit "…", zu breite Ueberschriften werden verkleinert.

### Reiter

```java
Tabs reiter = frame.stack(new Tabs());
Panel grafik = reiter.page("optionen.grafik");     // Schluessel aus der Sprachdatei
Panel ton = reiter.page("optionen.ton");
grafik.add(new Checkbox("Schatten"));
```

`reiter.select(1)`, `reiter.next(1)`; LB/RB bzw. Bild hoch/runter
blaettern von selbst.

### Ausrichtung am Fenster

Die Engine ruft jedes Bild `gui.screen(breite, hoehe)` auf; dort wird das
Layout nachgerechnet, es stimmt also auch, wenn das Fenster seine
Groesse aendert.

```java
Frame menu = gui.add(new Frame("").bare());   // ohne Titelleiste
menu.fullscreen = true;                   // nimmt Fenstergroesse an
menu.colour(0.0f, 0.0f, 0.0f, 0.0f);      // durchsichtig, nur Inhalt
menu.column(460.0f, 0.30f);               // Inhaltsspalte, 30% von links

Frame seite = gui.add(new Frame("Karte"));
seite.anchor(0.80f, 0.5f);                // rechts, senkrecht mittig
seite.fitHeight();                        // Hoehe folgt dem Inhalt
```

`column(breite, lage)` legt eine Spalte fest und rueckt den Block
senkrecht in die Mitte. `fitContent()` passt Breite und Hoehe an.

### Groesse und hohe Aufloesung

Die Oberflaeche rechnet in "Bildpunkten bei 1080p". Auf groesseren
Schirmen waechst sie mit (4K: doppelt), dazu kommt die eigene Groesse
aus den Optionen (`graphics.uiScale`, 75 bis 200 %). Grosse Schrift und
hohe Aufloesung nehmen automatisch eine zweite, groessere Zeichenkarte
- Ueberschriften bleiben scharf.

Werkzeuge mit vielen Feldern wirken mit etwas kleineren Bausteinen
ruhiger. `uiDensity` im eigenen `Game` verkleinert alles gemeinsam
(Schrift, Knoepfe, Abstaende), die Einstellung aus den Optionen gilt
weiter obendrauf:

```java
uiDensity = 0.7f;                 // im Konstruktor: 70 %, der Editor nutzt das
gui.theme.studio();               // dunkles, ruhiges Aussehen mit blauer Auswahl
```

### Aussehen, Leisten und Trenner

| Baustein | macht |
|----------|-------|
| `Theme` | alle Farben und Abstaende; `studio()` schaltet auf das dunkle Werkzeug-Aussehen um |
| `theme.buttonOn` | Flaeche ausgewaehlter Knoepfe (Reiter, Werkzeuge); leer = wie normale Knoepfe |
| `frame.inset(seite, oben)` | eigener Innenrand, etwa fuer schmale Menue- und Statusleisten |
| `Splitter` | Trennlinie zum Ziehen; `new Splitter(true)` aendert Breiten, `false` Hoehen, `onMove((x, y) -> ...)` meldet die Maus |
| `Pointer` | Form des Mauszeigers: Pfeil, Schreibstrich ueber Textfeldern, Doppelpfeil ueber Trennern und Reglern; `Game` stellt ihn selbst ein |
| `Box` | freier Rahmen: Kinder mit fester Lage und Anker (`place(teil, x, y, b, h, waagerecht, senkrecht)`), Farbe, Rand |
| `Picture` | Bild aus `/textures/` in der Oberflaeche, haelt das Seitenverhaeltnis |
| `Layout` | eine im Editor gebaute Oberflaeche (`/ui/<name>.ui`), siehe Kapitel 35 |
| `slider.show(wert)` | stellt den Regler still um, ohne `onChange` auszuloesen (zum Nachfuehren von aussen) |

### Wem gehoert der Mauszeiger?

Spiele mit Menueseiten (Hauptmenue, Optionen) fangen den Mauszeiger
ein, sobald keine Seite offen ist - so dreht die Maus die Kamera. Werkzeuge
und Testprogramme steuern den Zeiger lieber selbst:

```java
menusControlCursor = false;       // im Konstruktor; Editor und Testwelt tun das
```

Dann gibt `Game` den Zeiger nur frei, solange eine Menueseite (etwa die
Optionen) offen ist, und stellt danach wieder her, wie es vorher war.

### Fokus: ohne Maus bedienen

Knoepfe, Regler, Listen, Haken und Textfelder koennen den **Fokus**
haben (gelber Rahmen). `gui.navigate(dx, dy)` sucht den naechsten in
der Richtung - erst die naechste Zeile, dann den waagerecht
naechsten. `gui.activate()` drueckt, `gui.adjust(-1/+1)` stellt
Regler und Listen, `gui.cancel()` schliesst offene Listen. In einem
rollenden Panel rollt der Fokus von selbst ins Bild. `Game` verbindet
das mit den Menue-Aktionen (Kapitel 10) samt Wiederholung beim Halten.

**Schrift.** `FontAtlas` baut beim Start aus **Arial** zwei
Zeichenkarten (normal und gross). Ist Arial nicht da, greift Liberation
Sans, dann Helvetica, dann die Systemschrift. Sie kennt ASCII, deutsche
Umlaute, die ueblichen westeuropaeischen Akzente, Anfuehrungszeichen,
Gedankenstrich, Auslassungspunkte und das Euro-Zeichen.

---

## 12. Gegner und Wegfinden

```java
world.bakeNav(20.0f);                // Navigationsnetz, 40 m x 40 m um die Mitte

Mob wache = world.spawn(new Mob(6, 0, 6).name("Waechter").show(knoten));
wache.brain(MobTasks.hunter());      // Verhaltensbaum: streifen, jagen, suchen, schlagen
wache.patrol(new Vertex(6, 0, 6), new Vertex(-6, 0, 6));
wache.behaviour((mob, w, dt) -> mob.think(w, spieler.body.position, dt));
```

Zustaende: `IDLE`, `PATROL`, `CHASE`, `SEARCH`, `FLEE`, `ATTACK`,
`DEAD`. Beim Verfolgen folgt der Gegner dem Navigationsnetz; mehrere
Gegner halten Abstand zueinander. Gibt es kein Netz, nimmt er das alte
Gitter (`world.bakePath(...)`, `PathFinder`) oder laeuft geradeaus.
Alles Weitere steht in Kapitel 27.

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
| Morph-Ziele (Blend Shapes) mit Namen, animierte Gewichte | Gesichtsausdruecke, Lippen, Blinzeln |

Eine fertige Beispielfigur liegt bei: `/models/mensch.glb` mit 21
Knochen (Mixamo-Namen), den Animationen `Stehen`, `Gehen`, `Rennen`,
`SeitLinks`, `SeitRechts`, `Winken`, `Sprechen` und den
Gesichtsformen `Blinzeln`, `Mund_auf`, `Laecheln`, `O`, `E`, `M`.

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

`play` reicht fuer einfache Faelle. Fuer echte Spielfiguren gibt es den
**Animator** mit Mischfeldern, Zustaenden und Ebenen (naechste
Abschnitte). Sobald man `figur.animator()` aufruft, uebernimmt er.

### Mischen: mehrere Animationen gleichzeitig (Blend-Trees)

Eine **Mischlinie** blendet je nach einem Wert zwischen Animationen -
typisch ist das Tempo:

```java
Animator an = figur.animator();
an.state("Laufen", Motion.line("tempo")
        .add(0.0f, "Stehen")
        .add(1.4f, "Gehen")
        .add(3.6f, "Rennen"));

an.set("tempo", player.body.velocity.length());   // jedes Bild
```

Bei 2,5 wird Gehen und Rennen halb und halb gemischt. Die Schritte
bleiben dabei im Takt: alle Animationen laufen im selben Schrittzyklus,
die Fuesse setzen gemeinsam auf, nichts rutscht oder stolpert.

Ein **Mischfeld** macht dasselbe mit zwei Werten, etwa fuer Laufen in
alle Richtungen:

```java
an.state("Bewegen", Motion.plane("seite", "vor")
        .add(0, 0, "Stehen")
        .add(0, 1.4f, "Gehen")
        .add(-1.1f, 0, "SeitLinks")
        .add(1.1f, 0, "SeitRechts"));
an.set("seite", x).set("vor", z);
```

Mischlinien und -felder lassen sich ineinander stecken
(`Motion.line(...).add(0, Motion.plane(...))`).

### Zustaende (Zustandsautomat)

Jede Figur hat Zustaende und Uebergaenge mit Bedingungen; der Animator
wechselt von selbst und blendet dabei ueber:

```java
Animator.State stehen = an.state("Stehen", "Stehen");
Animator.State laufen = an.state("Laufen", Motion.line("tempo").add(1.4f, "Gehen").add(3.6f, "Rennen"));
an.state("Springen", "Springen").once()                 // einmal abspielen
        .to("Stehen", 0.2f).after(0.9f);                // bei 90 Prozent zurueck

stehen.to("Laufen", 0.25f).when("tempo", ">", 0.1f);
laufen.to("Stehen", 0.25f).when("tempo", "<=", 0.1f);
an.base().any("Springen", 0.1f).on("sprung");           // von ueberall, per Ausloeser

an.trigger("sprung");                                   // im Spiel
an.state();                                             // aktueller Zustand
```

`when("am_boden")` / `unless("am_boden")` pruefen Schalter
(`an.set("am_boden", true)`), `when(a -> ...)` beliebige Bedingungen.
`an.play("Sterben", 0.3f)` springt direkt in einen Zustand.

### Ebenen: Oberkoerper extra

Eine zweite Ebene spielt nur fuer einen Teil des Koerpers - zum Beispiel
Winken oder Zielen, waehrend die Beine weiterlaufen:

```java
Animator.Layer arm = an.layer("Arm");
arm.state("Winken", "Winken");
an.mask(arm, "RightShoulder");      // nur dieser Knochen und alles darunter
arm.weight = 1.0f;                  // 0 = aus, 0.5 = halb
```

Mit `arm.additive = true` wird die Ebene **dazugerechnet** statt
ersetzt (Atmen, Nicken, Zittern ueber jeder Bewegung). Jede Ebene hat
ihren eigenen Zustandsautomaten.

### Wurzelbewegung (Root Motion)

Viele Animationen bewegen die Huefte wirklich vorwaerts. Mit
Wurzelbewegung laeuft die Figur genau so weit, wie ihre Fuesse es
zeigen - kein Rutschen, auch beim Mischen:

```java
figur.rootMotion(true);          // die Figur bewegt sich selbst
```

Fuer Gegner soll die Figur den Koerper antreiben, damit Physik und
Waende gelten:

```java
figur.rootMotion(true, false);   // nicht selbst bewegen ...
mob.show(figur);                 // ... der Mob liest die Bewegung und laeuft
```

Als Wurzel gilt der erste Knochen, dessen Lage animiert ist (meist die
Huefte); `an.root("Hips")` legt ihn fest. Waagerecht wird die Bewegung
herausgenommen, senkrecht (Wippen) bleibt sie in der Animation.

### Fuesse auf dem Boden, Blick zum Ziel

```java
figur.feet(world.ground());      // Fuesse stehen auf Stufen, Rampen, Gelaende
figur.lookAt(player.body.eye(1.6f));   // Kopf dreht sich zum Spieler
figur.lookAt(null);              // wieder geradeaus (weich)
figur.lookLimit(70);             // hoechstens 70 Grad zur Seite
```

**Fuesse (IK):** Unter jedem Fuss wird der Boden gesucht. Steht ein Fuss
hoeher (Stufe, Hang), wird das Bein gebeugt; steht er tiefer, sinkt die
Huefte, damit er hinreicht. Der Fuss dreht sich nach der Neigung des
Bodens. Fuesse in der Luft (Schritt) bleiben, wie die Animation sie
zeigt. Die Beine werden an ihren Namen erkannt (Mixamo, Blender,
Deutsch: `LeftUpLeg`, `thigh.L`, `oberschenkel.L` ...).

**Blick:** Nacken und Kopf teilen sich die Drehung (40 : 60), weich ein-
und ausgeblendet. Liegt das Ziel hinter der Figur, dreht sie so weit,
wie es geht.

### Animationen auf andere Figuren uebertragen

Eine Animation fuer ein Skelett laeuft auch auf einem anderen - andere
Knochennamen, andere Groesse, andere Knochenachsen:

```java
Model zwerg = Model.load("/models/zwerg.glb");
zwerg.adopt(Model.load("/models/mensch.glb"));   // alle Animationen uebernehmen
zwerg.spawn(scene).play("Gehen");
```

Die Knochen werden ueber ihre Namen einander zugeordnet (Mixamo,
Blender, Unreal, Deutsch; Wirbelsaeulen mit verschieden vielen Gliedern
werden verteilt). Gerechnet wird ueber die Weltdrehung jedes Knochens
gegenueber seiner Ruhehaltung, so stoeren verschiedene Knochenachsen
nicht. Die Hueftbewegung wird mit dem Groessenverhaeltnis skaliert: ein
kleinerer Koerper macht kleinere Schritte. Heissen Knochen ganz anders:

```java
zwerg.adopt(mensch, Map.of("Bauch_01", "Spine", "Nacken", "Neck"));
```

### Gesicht

Gesichtsausdruecke kommen als **Morph-Ziele** aus der glTF-Datei
(in Blender: Shape Keys, beim Export "Formschluessel" an). Die
Grafikkarte verformt die Ecken selbst, bis zu 8 Formen gleichzeitig je
Teil.

```java
Face gesicht = figur.face();
gesicht.set("Laecheln", 1.0f);         // weich einblenden
gesicht.set("Laecheln", 0.0f);         // weich ausblenden
gesicht.now("Laecheln", 0.8f);         // sofort
gesicht.blinking = true;               // blinzelt von selbst (alle 2 bis 5 s)
gesicht.shapes();                      // alle Formen der Figur
figur.morph("Mund_auf");               // aktueller Wert
```

**Lippen zum Ton:** Aus dem Ton wird einmal vorab ausgerechnet, wann
der Mund offen ist (Vokale), rund (O, U), breit (Zischlaute) oder
geschlossen (M, B, P am Wortanfang). Beim Abspielen folgt der Mund dem
Ton genau:

```java
Voice stimme = audio.play(satz, 1.0f);
figur.face().speak(stimme);            // Lippen folgen dem Ton
figur.face().speak(0.7f);              // oder nur nach Lautstaerke (Funk, Stimme im Netz)
figur.face().quiet();
```

Erkannt werden die Formen an ihren Namen: `A`/`aa`/`jawOpen`/`Mund_auf`,
`O`/`oh`/`viseme_U`, `E`/`ee`/`viseme_I`, `M`/`mm`/`viseme_PP`, fuers
Blinzeln `Blinzeln`/`blink`/`eyeBlink`. Fehlt eine Form, nimmt der Mund
die offene. Animationen koennen die Gewichte auch selbst enthalten
(`Sprechen` in `mensch.glb`).

### Was es kostet

100 Figuren mit Mischlinie, Winken-Ebene und Gesicht brauchen im Test
etwa 1,2 ms je Bild auf dem Prozessor. Fuss-IK und Blick kosten je
Figur nur ein paar Mikrosekunden (ein Strahl je Fuss). Die Haut und die
Gesichtsformen rechnet die Grafikkarte.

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

model   /models/mensch.glb  0 0 4   wirt
play    Stehen
feet                          Fuesse auf den Boden (IK)
look    0 1.6 8               Kopf schaut dorthin
face    Laecheln 0.8          Gesichtsform
face    blinzeln aus          Blinzeln aus
adopt   mensch.glb            Animationen einer anderen Figur uebernehmen
graph   held                  Animationsgraph /animations/held.anim (Kapitel 32)
```

`rotate`, `scale`, `play`, `collider`, `feet`, `look`, `face`,
`adopt` und `graph` wirken auf das zuletzt genannte `model`. Im Code findet man die Figur mit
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
* **Gesicht:** Shape Keys mit sprechenden Namen anlegen (siehe
  "Gesicht"); sie kommen als Morph-Ziele mit.
* **Nicht unterstuetzt:** Kameras und Lichter aus der Datei,
  Draco-Kompression, KTX2-Bilder innerhalb der glTF. Solche Dateien in
  Blender ohne diese Optionen neu exportieren.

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

`Multiplayer` ist fuer Lobby, Raeume und Nachrichten gebaut: jeder
schickt seine Position, der Server leitet weiter. Fuer schnelle Spiele,
bei denen es auf Treffer und Millisekunden ankommt und niemand
schummeln soll, nimmt man `engine.netcode` (Kapitel 28).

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

`Settings` verwaltet benannte Werte: Zahlen mit `register(name, holen,
setzen)`, Texte mit `text(name, holen, setzen)`, dazu `get`, `set`,
`reset`, `save(Path)`, `load(Path)`.

`Game` kuemmert sich selbst darum: es meldet Sprache, Sichtfeld,
Empfindlichkeit, Blick umkehren, Lautstaerken (`lautstaerke`,
`ton.music`, `ton.effects`, ...), alle Grafikwerte (`grafik.*`) und die
Belegung jeder Aktion (`taste.springen taste:32 knopf:0`) an, liest
`agej.cfg` nach `start()` und schreibt sie beim Beenden und beim
Uebernehmen in den Optionen. Ein Spiel meldet eigene Werte in `start()`
im selben Feld an - `NightGame` z. B. `spiegelung`. Eine andere Datei:
`settingsFile()` ueberschreiben.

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

`F3` blendet die Leistungsanzeige ein (Kapitel 29) und misst die Zeit
je Durchgang auf der Grafikkarte; auf der Konsole stehen dazu: Zeit der
Sichtpruefung, sichtbare, verdeckte und zu kleine Dinge, Aufrufe
(`Zeichnungen`) und Dreiecke.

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

Wolken, Regen, Nebel und Gewitter steuert am bequemsten das Wetter
(`Weather`, Kapitel 34).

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
  Bewegliche Starrkoerper schwimmen nach ihrer Dichte (Kapitel 26).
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
* Deutlich echter wirken die gewachsenen Baeume aus Kapitel 34
  (`Trees`: Laubbaum, Fichte, Busch) und `Plants.boulder`.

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

## 26. Physik: Starrkoerper, Gelenke, Stoffpuppe, Fahrzeug, Spielfigur

Die Physik steckt im Paket `engine.physics`. Jede Welt hat eine:
`world.physics.dynamics` (ein `PhysicsWorld`). Sie rechnet 60 Schritte
je Sekunde, gleich schnell auf jedem Rechner; `simulate(dt)` treibt sie
an. Zwischen zwei Schritten wird das Bild weich ueberblendet, so ruckelt
nichts bei 144 Bildern je Sekunde.

Die Beispielwelt `physik` zeigt alles auf einmal: Kistenpyramide,
Kugeln auf einer Rampe, Tuer, Kette, Treppe, Stoffpuppe und Auto.

### Starrkoerper

Ein `RigidBody` hat eine Form, eine Masse, eine Lage und eine Drehung.
Er faellt, rollt, kippt, stapelt sich und bleibt liegen. Formen:

| Form | wofuer |
|------|--------|
| `Shape.sphere(r)` | Kugel, Ball, Stein |
| `Shape.box(hx, hy, hz)` | Kiste, Wand, Brett (halbe Kantenlaengen) |
| `Shape.capsule(r, laenge)` | Fass liegend, Arme und Beine, Figuren |
| `Shape.mesh(TriangleMesh)` | genaue feste Form aus Dreiecken (Rampen, Felsen, Gebaeude) |
| `Shape.terrain(map)` | Gelaende (kommt von selbst dazu) |

Mehrere Formen an einem Koerper ergeben zusammengesetzte Dinge (Tisch,
Auto): `body.add(Shape.box(...), versatz, drehung)`.

```java
RigidBody fass = new RigidBody(Shape.capsule(0.3f, 1.2f), 40).at(0, 2, 0).turned(0, 0, 90);
fass.friction = 0.7f;     // Reibung (0 = Eis, 1 = Gummi)
fass.bounce = 0.2f;       // Sprungkraft (0 = kein Aufprall, 1 = voll)
fass.show(scene.add(Mesh.capsule(0.6f, 0.3f, 16, 12), holz));
world.add(fass);
```

Am einfachsten passt man die Form an ein sichtbares Ding an:
`Bodies.box(node, masse)`, `Bodies.sphere(...)`, `Bodies.capsule(...)`
messen die Groesse, Lage und Drehung des Knotens und haengen ihn an.
`Bodies.mesh(node)` macht aus einem Knoten eine genaue feste Form aus
seinen Dreiecken.

Masse 0 heisst fest (bewegt sich nie). `RigidBody.Type.KINEMATIC` ist
fuer Dinge, die man selbst bewegt (Aufzug): sie schieben alles, was
im Weg ist, und werden selbst nicht geschoben.

**Anstossen:** `push(stoss)` in der Mitte, `push(stoss, punkt)` an einer
Stelle (dreht mit), `force(kraft)` fuer Dauerkraefte in jedem Schritt.
Einheiten: Meter, Kilogramm, Sekunden; ein Stoss von 10 an 1 kg gibt
10 m/s.

**Stapel und Ruhe.** Beruehrungen merken sich ihre Kraefte ueber mehrere
Schritte, so stehen auch acht Kisten uebereinander still. Was sich eine
halbe Sekunde kaum bewegt, schlaeft ein und kostet nichts mehr; wird es
angestossen oder beruehrt, wacht die ganze Gruppe auf.

**Kein Durchtunneln.** Schnelle Dinge (mehr als ihre halbe Dicke je
Schritt) werden auf ihrem Weg geprueft und halten vor der Wand an. Fuer
Geschosse `bullet = true` setzen: dann immer. Im Test bleibt eine 4-cm-
Kugel mit 400 m/s vor einer 10 cm dicken Wand.

**Wasser.** Koerper im Wasser (`water`) bekommen Auftrieb nach ihrem
Volumen: eine Holzkiste schwimmt, ein Amboss sinkt.

**Suchen:** `world.raycast(...)` trifft jetzt auch bewegliche Koerper
(`hit.body`, `hit.normal`). Direkt:
`world.physics.dynamics.raycast(von, richtung, weite)`.

### Gelenke

```java
Joints.Hinge tuer = world.physics.dynamics.add(
        Joints.hinge(rahmen, blatt, new Vertex(-0.6f, 1, 0), new Vertex(0, 1, 0)));
tuer.limits(-100, 0);          // nur in eine Richtung, bis 100 Grad
tuer.friction = 5;             // schwergaengig
tuer.motor(90, 200);           // oder selbst oeffnen: 90 Grad/s, Kraft 200
```

| Gelenk | wofuer |
|--------|--------|
| `Joints.hinge` | Tuer, Rad, Klappe, Knie, Ellenbogen (eine Achse, Grenzen, Motor) |
| `Joints.ball` | Kette, Lampe am Kabel, Kugelgelenk |
| `Joints.cone` | Schulter, Huefte, Hals: Kugelgelenk mit Kegel- und Drehgrenze |
| `Joints.fixed` | zwei Teile fest verbunden (zerbrechliche Verbindungen) |
| `Joints.rope` | Seil: zieht nur, wenn es straff ist |

`breakForce` laesst ein Gelenk reissen, wenn zu viel daran zieht.
Verbundene Teile stossen nicht aneinander (`collide = true` erlaubt es).

### Stoffpuppe (Ragdoll)

```java
Ragdoll puppe = world.add(Ragdoll.human(world.physics.dynamics, scene, fuesse, 1.8f, stoff));
puppe.hit(new Vertex(0, 0, -300), treffpunkt);     // Treffer schleudert sie
```

`Ragdoll.human` baut eine Figur aus 11 Teilen (Becken, Brust, Kopf,
Ober- und Unterarme, Ober- und Unterschenkel) mit echten Grenzen:
Knie und Ellenbogen knicken nur in eine Richtung, Schultern und Hueften
im Kegel.

Jede glTF-Figur kann selbst zur Stoffpuppe werden, etwa wenn ein Gegner
faellt:

```java
Ragdoll puppe = world.add(Ragdoll.of(wache, world.physics.dynamics));
puppe.push(richtung.mul(3));      // Schwung vom Laufen mitnehmen
```

Jeder Knochen bekommt eine Kapsel, verbunden durch Kegelgelenke; die
Haut folgt den Kapseln. Winzige Knochen (Finger) haengen an ihrem
Elternknochen.

### Fahrzeug

```java
Vehicle auto = world.add(Vehicle.car(world.physics.dynamics, scene, ort, 90, lack, reifen));
auto.throttle = 1;      // Gas: -1 rueckwaerts .. 1 vorwaerts
auto.steer = -0.5f;     // Lenkung: -1 links .. 1 rechts
auto.brake = 1;         // Bremse 0 .. 1
auto.handbrake = true;  // Handbremse: Heck bricht aus
auto.speed();           // m/s, vorne ist -z
```

Jedes Rad ist ein Strahl nach unten mit Feder und Daempfer; Reifen haben
Laengs- und Quergriff, die zusammen nicht mehr als die Haftung ergeben
(Reibungskreis). Schnell wird weniger stark gelenkt, der Anpressdruck
steigt mit der Geschwindigkeit. Eigene Fahrzeuge: einen `RigidBody` als
Rumpf und `vehicle.wheel(befestigung, lenkt, angetrieben)` je Rad;
Federhaerte, Weg, Radius und Griff stehen am `Wheel`.

### Spielfigur

Spieler und Gegner laufen mit einer Kapsel, die nicht der Physik folgt,
sondern genau das tut, was das Spiel will - und trotzdem sauber an allem
entlanggleitet:

* **Stufen** bis `physics.stepHeight` (35 cm) werden erstiegen, auch
  hinunter bleibt die Figur am Boden statt zu springen.
* **Rampen** bis `physics.slopeLimit` (50 Grad) sind begehbar; steilere
  Haenge rutscht man hinunter statt hinauf.
* **Bewegte Plattformen** nehmen die Figur mit: einfach den `Collider`
  verschieben (`collider.center = ...`) oder einen Koerper bewegen.
* **Kisten schieben:** leichte Kisten gehen mit, ein 2-Tonnen-Tresor
  bewegt sich kaum.
* **Von oben:** fallende Kisten landen auf dem Kopf, statt hindurch.
* Figuren stossen auch aneinander.

Die Kapsel gibt es auch einzeln (`new Character().move(...)`) fuer
eigene Spielfiguren.

### Was es kostet

Alles laeuft auf einem Kern. Gemessen (ohne Grafik):

| Szene | je Schritt |
|-------|-----------|
| 300 Koerper im Haufen, alle in Bewegung | etwa 2,5 ms |
| 500 Koerper, 1300 Beruehrungen | etwa 2,5 ms im Mittel |
| 10 fallende Stoffpuppen | unter 1 ms |
| 10 fahrende Autos | unter 0,2 ms |
| Spielfigur in der Landschaft | etwa 0,1 ms |

Was spart: schlafende Koerper, Kugeln statt Dreiecksnetzen fuer
Bewegliches, `iterations` (Standard 10) fuer einfache Szenen senken.
`world.physics.dynamics.report()` zeigt Koerper, wache Koerper,
Beruehrungen, Gelenke und die Zeit des letzten Schritts.

**Grenzen:** Bewegliche Koerper sind Kugeln, Kisten, Kapseln oder
Zusammensetzungen daraus - keine beliebigen Dreiecksnetze (die sind nur
als feste Form moeglich). Schnelle Koerper werden gegen feste Dinge
geprueft, nicht gegen andere bewegliche.

---

## 27. Spielsysteme: Navigationsnetz, Verhaltensbaeume, Gamepad, Grafikstufen, Sprachen

Sechs Dinge, die jedes groessere Spiel braucht und die die Engine jetzt
fertig mitbringt.

### Navigationsnetz (NavMesh)

Das alte Wegfinden legte ein Gitter ueber die Welt und kannte nur eine
Hoehe. Das Navigationsnetz beschreibt dagegen die **begehbare Flaeche**
selbst - mit Rampen, Treppen, Bruecken und mehreren Stockwerken.

```java
world.bakeNav(30.0f);                          // 60 m x 60 m um die Mitte

NavConfig netz = NavConfig.around(new Vertex(40, 0, 0), 50.0f)
        .agent(0.4f, 1.8f, 0.45f)              // Radius, Hoehe, Stufenhoehe
        .cells(0.25f, 0.1f);                   // Zelle waagerecht, senkrecht
world.bakeNav(netz);
```

Was dabei passiert:

1. **Rastern.** Alle festen Dinge (Collider, ruhende Koerper, Netze,
   Gelaende) werden in senkrechte Saeulen zerlegt. Kisten, Kugeln und
   Kapseln zaehlen als voll, darunter entsteht also kein Boden.
2. **Begehbar?** Oben liegende Flaechen, die flacher als `slope`
   (45 Grad) sind und ueber sich `agentHeight` Platz haben. Kleine
   Kanten bis `climb` gelten als Stufe.
3. **Abstand halten.** Der Rand wird um den Radius der Figur
   zurueckgenommen - Wege streifen nie an Waenden.
4. **Flaechen.** Zusammenhaengende Zellen werden zu Rechtecken
   (hoechstens `largest` Zellen je Seite) mit Uebergaengen dazwischen.
5. **Inseln.** Was nicht zusammenhaengt (Tischplatte, eingeschlossener
   Raum), bekommt eine eigene Insel; unerreichbare Ziele erkennt das
   Netz sofort.

Abfragen:

| Aufruf | liefert |
|--------|---------|
| `netz.find(von, nach)` | Eckpunkte des kuerzesten Weges (A* ueber die Flaechen, dann "Trichter" fuer gerade Linien) |
| `netz.find(von, nach, liste)` | dasselbe ohne neue Liste; `false`, wenn das Ziel nicht erreichbar ist (Teilweg bis zum naechsten Punkt) |
| `netz.reachable(a, b)` | gleiche Insel? |
| `netz.clear(a, b)` / `trace(a, b)` | freie Sicht am Boden? bzw. Anteil bis zum Hindernis |
| `netz.nearest(punkt, reichweite)` | naechster begehbarer Punkt |
| `netz.random(zufall)` / `random(um, radius, zufall)` | zufaelliger begehbarer Punkt (fuer Umherlaufen) |
| `netz.height(x, z, nahe)` | Bodenhoehe des Netzes |
| `netz.mesh(0.03f)` | Form zum Anzeigen (zum Pruefen: `scene.add(netz.mesh(0.03f), material)`) |
| `netz.report()` | Flaechen, Uebergaenge, Inseln, Flaeche, Backzeit |

**Figuren steuern.** `NavAgent` haelt einen Weg und liefert den
naechsten Punkt: `ziel = agent.steer(netz, position, wohin, dt)`. Er
plant alle 0,5 s neu, aber nur, wenn das Ziel sich bewegt hat, und
schneidet Ecken ab, sobald die Sicht frei ist. Jeder `Mob` hat schon
einen (`mob.agent`); `mob.chase(world, ziel, dt)` benutzt ihn.

In der Weltdatei: `navmesh 30` backt nach dem Laden ein Netz mit 30 m
halber Breite (`navmesh 30 0.2 0.5 2.0 0.4` mit Zelle, Radius, Hoehe,
Stufe).

### Verhaltensbaeume (KI)

Ein Verhaltensbaum ordnet Aufgaben nach Vorrang. Jedes Bild wird er
von oben durchlaufen; jede Aufgabe meldet `SUCCESS`, `FAILURE` oder
`RUNNING` (laeuft noch).

```java
import static com.example.engine.ai.Tree.*;

Tree waechter = new Tree(priority(
        sequence(MobTasks.inReach(), MobTasks.attack()).named("Angreifen"),
        sequence(MobTasks.hunts(), MobTasks.chase()).named("Verfolgen"),
        sequence(MobTasks.remembers(), MobTasks.search(8)).named("Suchen"),
        selector(MobTasks.patrol(),
                 sequence(limit(8, MobTasks.wander(6)), MobTasks.idle(), pause(1, 3)))));

gegner.brain(waechter);         // ein Baum fuer alle Gegner, jeder hat sein eigenes Gehirn
```

| Baustein | macht |
|----------|-------|
| `sequence(a, b, c)` | der Reihe nach; bricht beim ersten Fehlschlag ab. Bedingungen vorne werden jedes Bild neu geprueft |
| `selector(a, b)` | nimmt die erste, die klappt |
| `priority(a, b)` | wie `selector`, prueft aber jedes Bild von vorn und bricht Niedrigeres ab |
| `parallel(n, a, b)` | alle zugleich; fertig, wenn n Erfolg hatten |
| `shuffle(a, b)` | wie `selector` in zufaelliger Reihenfolge |
| `invert(x)`, `succeed(x)` | Ergebnis umdrehen, immer Erfolg |
| `repeat(n, x)`, `forever(x)`, `untilFailure(x)`, `retry(n, x)` | wiederholen |
| `cooldown(s, x)` | danach s Sekunden Pause |
| `limit(s, x)` | bricht nach s Sekunden ab |
| `guard(test, x)` | nur solange der Test stimmt |
| `condition(b -> ...)`, `action((b, dt) -> ...)`, `once(b -> ...)`, `pause(s)` | eigene Blaetter |

Das **Gehirn** (`Brain`) haelt den Zustand je Figur in kleinen Feldern
- der Baum selbst wird geteilt und nie veraendert. `brain.memory` ist
ein Merkzettel (`set`, `get`, `number`, `flag`, `vertex`), die Gegner
legen dort `ziel`, `welt` und `gesehen` ab. `brain.trace()` zeigt,
was gerade laeuft ("Priority > Verfolgen > Verfolgen") - gut fuer eine
Anzeige beim Entwickeln.

Fertige Baeume: `MobTasks.hunter()` (Streife, Jagd, Suche am letzten
Ort, Angriff) und `MobTasks.coward(abstand)` (flieht, sonst grast er).
Die Arena zeigt einen eigenen kleinen Baum: immer jagen, in Reichweite
schlagen.

### Gamepad und Tastenbelegung

Das erste angeschlossene Gamepad wird von selbst erkannt (auch
nachtraeglich eingesteckt). GLFW kennt die ueblichen Pads (Xbox,
PlayStation, Switch Pro) mit gleicher Knopfbelegung.

```java
if (pressed("benutzen")) { ... }                // E oder X
float gas = controls.value("angriff");          // 0..1, RT stufenlos
float lenken = controls.axis("links", "rechts"); // -1..1

controls.define("karte", Controls.key(Key.M), Controls.button(Gamepad.BACK));
```

* **Sticks** haben eine runde Totzone (18 %) und eine sanfte Kurve;
  die Schulterschalter liefern 0 bis 1.
* **Aktionen** fassen Tasten, Maustasten, Knoepfe und Achsen zusammen;
  der groesste Wert zaehlt. `pressed` meldet nur den neuen Druck.
* **Umbelegen**: `controls.listen("springen", false, fertig)` wartet
  auf die naechste Taste (mit `true` auf einen Knopf). Esc bricht ab.
  Danach zaehlt die Aktion erst, wenn alles losgelassen ist.
* `controls.describe("springen", pad)` gibt den Namen der Belegung in
  der aktuellen Sprache ("Leertaste", "A"). `controls.padUsed()` sagt,
  ob zuletzt das Pad benutzt wurde - so zeigt man passende Hinweise.
* `controls.reset()` stellt alles zurueck; gespeichert wird in
  `agej.cfg`.

### Grafik-Voreinstellungen, Aufloesung, Vollbild, VSync

`graphics` haelt alles, was das Bild kostet, und setzt es mit
`applyGraphics()` um:

| Wert | Niedrig | Mittel | Hoch | Ultra |
|------|---------|--------|------|-------|
| Renderaufloesung | 75 % | 100 % | 100 % | 100 % |
| Schattenkarte | 1024 | 1024 | 2048 | 4096 |
| Schattenstufen | 1 | 2 | 3 | 4 |
| Lampenschatten | 0 | 2 | 4 | 4 |
| Kantenglaettung | aus | TAA | TAA | TAA |
| Umgebungsverdeckung | aus | an | an | an |
| Spiegelungen im Bild | aus | aus | an | an |
| Lichtstrahlen | aus | an | an | an |
| Bewegungsunschaerfe | aus | aus | an | an |
| Sichtweite | 60 % | 80 % | 100 % | 130 % |
| Detailstufe (Fehler in Pixeln) | 2 | 1,5 | 1 | 0,5 |
| Gras | 25 % | 50 % | 100 % | 150 % |
| Texturspeicher | 256 MB | 512 MB | 1 GB | 2 GB |
| Budget indirektes Licht | 0,25 ms | 0,5 ms | 1 ms | 2 ms |

```java
graphics.preset(GraphicsSettings.Quality.MEDIUM);
graphics.mode = Window.Mode.BORDERLESS;     // WINDOW, BORDERLESS, FULLSCREEN
graphics.width = 1920;
graphics.height = 1080;
graphics.vsync = false;
graphics.fpsLimit = 144;                    // 0 = keine Grenze
applyGraphics();
```

Aendert man einzelne Werte, heisst die Stufe "Eigene"
(`graphics.quality()`). Die Renderaufloesung rechnet das Bild kleiner
und zieht es beim letzten Schritt auf Fenstergroesse (mit TAA
nachgeschaerft). **Randloses Vollbild** nimmt die Aufloesung des
Bildschirms, **Vollbild** die gewaehlte; `window.modes()` listet alle,
die der Bildschirm kann. Die Bildraten-Grenze wirkt nur, wenn VSync
nicht ohnehin bremst.

Der Unterschied ist deutlich: im Software-Treiber brauchte dieselbe
Szene auf Niedrig 96 ms, auf Ultra 393 ms je Bild.

### Uebersetzungen

Alle Texte der Engine und der Spiele stehen in Sprachdateien unter
`src/main/resources/lang/`:

```
sprachen.properties       de=Deutsch, en=English
engine_de.properties      Optionen, Tasten, Aktionen
engine_en.properties
nacht_de.properties       je Spiel ein eigenes Buendel
arena_de.properties ...
```

```java
Language.bundle("nacht");                       // Buendel des Spiels dazunehmen
Button b = frame.stack(new Button("")).key("nacht.alleine");
label.key("nacht.versuch", versuch, 3);         // "Versuch {0} von {1}"
String t = Language.text("nacht.glueck");
Language.use("en");                             // sofort umschalten
```

Bausteine mit `key(...)` werden beim Umschalten von selbst neu
beschriftet, ebenso Reiter, Listen mit `addKey(...)` und Platzhalter
von Textfeldern (`hint(...)`). Fehlt ein Text in einer Sprache, nimmt
die Engine den deutschen; fehlt er ganz, steht der Schluessel da -
man sieht sofort, was fehlt. `Language.load("en").missing()` listet
fehlende Uebersetzungen (die Pruefungen verlangen, dass es keine gibt).
Eine neue Sprache: Dateien `*_fr.properties` anlegen und
`fr=Français` in `sprachen.properties` eintragen - mehr nicht.

### Die Optionsseite

`openOptions()` zeigt eine fertige Seite mit fuenf Reitern:

| Reiter | Inhalt | wirkt |
|--------|--------|-------|
| Grafik | Voreinstellung und alle Werte aus der Tabelle oben | nach "Uebernehmen" |
| Anzeige | Modus, Aufloesung, VSync, Bildraten-Grenze, Oberflaechengroesse, Sichtfeld | nach "Uebernehmen" (Sichtfeld sofort) |
| Steuerung | Mausempfindlichkeit, Y umkehren, Gamepad-Blick, Belegung aller Aktionen | sofort |
| Ton | Gesamt und jeder Bus | sofort |
| Sprache | alle Sprachen aus `sprachen.properties` | sofort |

Esc bzw. B schliesst sie wieder und kehrt zur vorigen Seite zurueck.

### Was es kostet

| Messung | Zeit |
|---------|------|
| Netz backen, 60 m x 60 m mit 200 gedrehten Kisten | etwa 40 ms |
| Weg darin suchen (A* und Trichter) | 0,07 ms |
| 500 Gegner-Gehirne je Bild | 0,24 ms |
| Optionsseite messen und anordnen | 0,06 ms |

---

## 28. Mehrspieler fuer Actionspiele

`engine.netcode` ist fuer Spiele gebaut, bei denen es auf Treffer und
Reaktion ankommt. Das Grundprinzip: **der Server entscheidet alles**.
Die Spieler schicken nur, was sie druecken; der Server rechnet Bewegung,
Treffer und Schaden aus und schickt allen, wie die Welt aussieht.

```
Spieler                                   Server (60 Takte je Sekunde)
  Tasten -> Command (60/s, mehrfach) ---->  Befehle puffern, pruefen
  sofort selbst weiterrechnen              Walker bewegt, Spiel rechnet
  (Vorhersage)                             Verlauf fuer Zeitausgleich
  <---- Snapshot (30/s, nur Aenderungen)   Treffer zurueckgerechnet
  eigene Figur abgleichen
  fremde Figuren gleiten (Interpolation)
```

Alles laeuft ueber UDP (Anschluss frei waehlbar, die Arena nimmt 7790).

### Server

```java
UdpTransport port = UdpTransport.open(7790);
WorldSolids solids = new WorldSolids(world);           // Waende und Boden der Welt

NetServer server = new NetServer(port)
        .simulation(new Walker(solids))                // wie Spieler laufen
        .solids(solids)                                // Waende halten Schuesse auf
        .events(new NetServer.Events() {
            public void joined(NetServer s, NetPlayer p) { s.broadcast("da|" + p.name); }
            public void command(NetServer s, NetPlayer p, Command c) {
                if (c.has(Command.FIRE) && s.ready(p, "schuss", 0.15f)) {
                    Shot shot = s.hitscan(p, augeX, augeY, augeZ, richtungX, richtungY, richtungZ, 60);
                    if (shot.hit()) { ... Schaden an shot.entity ... }
                }
            }
            public void tick(NetServer s, float dt) { ... Gegner, Runden ... }
        });
server.hitboxes.add(1, 0.4f, 1.8f);                    // Art 1: Kapsel 0,4 m breit, 1,8 m hoch

// in jedem Bild:
server.update(dt);
```

Jeder Spieler bekommt eine **Figur** (`EntityState`: Ort, Tempo,
Blick, Leben, Merker, Art). Weitere Dinge legt das Spiel selbst an:
`server.spawn(art)` - Gegner, Kisten, Geschosse. Was man an ihnen
aendert, geht mit dem naechsten Snapshot raus. `server.remove(id)`
entfernt sie. Nachrichten, die sicher ankommen muessen (Treffer,
Punkte, Chat), gehen mit `server.send(spieler, text)` bzw.
`broadcast(text)`.

### Client

```java
NetClient client = new NetClient(UdpTransport.open(0),
        new InetSocketAddress("192.168.0.20", 7790), "Anna")
        .simulation(new Walker(new WorldSolids(world)));

// in jedem Bild:
turnCamera();
client.update(dt, input(befehl));     // input() fuellt den Befehl aus Tastatur/Gamepad und Kamera
EntityState ich = client.own();        // eigene Figur, vorhergesagt und geglaettet
for (EntityState anderer : client.view()) { ... zeichnen ... }
String nachricht = client.takeMessage();
```

`client.state()` ist `CONNECTING`, `CONNECTED`, `DENIED` (mit
`reason()`, z. B. "Server ist voll") oder `CLOSED`. Die Anzeige:
`ping()`, `loss()`, `kilobytesIn()`, `kilobytesOut()`, `delay()`.

### Vorhersage auf dem Client

Wartet man auf den Server, laeuft die Figur bei 100 ms Ping erst 100 ms
nach dem Tastendruck los. Deshalb rechnet der Client jeden Befehl
**sofort selbst** mit demselben `Walker` wie der Server und merkt sich
Befehl und Ergebnis (256 Takte). Kommt ein Snapshot, sagt der Server,
bis zu welchem Befehl er gerechnet hat:

* stimmt das Ergebnis (Ort und Tempo auf 2 mm genau), passiert nichts -
  ohne Stoerung ist das immer so (Pruefung: 0 Korrekturen);
* weicht es ab (Stoss, Explosion, Tod), nimmt der Client den
  Serverstand und rechnet alle noch offenen Befehle neu. Der Sprung
  wird nicht gezeigt, sondern in etwa 0,1 s weich eingeblendet
  (`smoothing`); ab 3 m (`snapDistance`) wird direkt gesetzt.

Damit das klappt, muessen beide gleich rechnen: Befehle und Zustaende
werden nach jedem Takt gleich gerundet (`quantize`), der `Walker`
benutzt `StrictMath`. Eine eigene Bewegung schreibt man als
`Simulation` - sie darf nur den Zustand und den Befehl benutzen.

### Fremde Spieler fluessig (Interpolation)

Snapshots kommen 30-mal je Sekunde, gezeichnet wird 60- oder 144-mal.
Der Client zeigt fremde Figuren deshalb ein kleines Stueck **in der
Vergangenheit** (zwischen 50 und 250 ms, passt sich an die
Schwankungen des Netzes an) und rechnet zwischen zwei Snapshots weich
(Hermite-Kurve mit dem Tempo). Fehlt ein Paket, rechnet er bis
0,25 s mit dem letzten Tempo weiter (`maxGuess`) und bleibt dann stehen.
Der Server nimmt Befehle mit einem kleinen Puffer (`inputBuffer`, 2
Takte) an - so bewegen sich Figuren auch bei wackeliger Leitung
gleichmaessig. In der Pruefung (100 ms Ping, 30 ms Schwankung, 5 %
Verlust) war der groesste Schritt je Bild 0,073 m bei erwarteten 0,070 m.

### Ausgleich der Verzoegerung (Lag Compensation)

Der Spieler zielt auf das, was er sieht - und das liegt ein Stueck in
der Vergangenheit. Jeder Befehl sagt dem Server, welchen Zeitpunkt der
Spieler gerade gesehen hat. Der Server merkt sich die Orte aller
Figuren mit Trefferkapsel eine Sekunde lang (`History`) und prueft den
Schuss gegen die Orte **zu diesem Zeitpunkt**:

```java
Shot shot = server.hitscan(spieler, ox, oy, oz, dx, dy, dz, reichweite);
shot.hit(); shot.entity; shot.distance; shot.x/y/z; shot.wall; shot.rewound
```

Waende (`solids`) halten Schuesse auf. Zurueckgerechnet wird hoechstens
`antiCheat.maxRewind` (0,3 s). In der Pruefung (200 ms Ping, Ziel laeuft
quer) traf der Schuss mit Ausgleich; derselbe Schuss ohne Ausgleich
(`hitscanAt(spieler, server.tick(), ...)`) ging vorbei.

### Daten sparen

* **Deltas:** Der Client bestaetigt jeden Snapshot. Der Server schickt
  danach nur, was sich gegenueber dem bestaetigten Stand geaendert hat:
  8 Merker-Bits je Figur, Orte als kleine Differenzen in 2-mm-Schritten,
  Winkel in 16 Bit. Unveraenderte Figuren kosten nichts, eine Welt ohne
  Aenderung 1 Byte. Geht ein Paket verloren, rechnet der naechste
  einfach gegen einen aelteren bestaetigten Stand.
* **Befehle** werden gerundet (Achsen 8 Bit, Winkel 16 Bit) und nur als
  Aenderung zum vorigen geschickt; jedes Paket enthaelt die letzten
  unbestaetigten Befehle (hoechstens 8), damit Verluste nichts kosten.
* **Nur was zaehlt:** `server.relevance = 60` schickt jedem nur, was
  naeher als 60 m ist.
* Zu grosse Pakete werden in Stuecke geteilt und wieder zusammengesetzt.

| Messung (Pruefung) | Wert |
|--------------------|------|
| 50 Dinge, 5 bewegt: voll / als Delta | 682 / 41 Bytes |
| 12 Spieler und 40 Kisten, Snapshot im Mittel | 58 statt 550 Bytes |
| Datenrate je Spieler (52 Dinge, 30 Snapshots/s) | 1,9 KB/s herunter, 2,3 KB/s hoch |
| Server mit 32 Spielern und 100 Dingen | 0,16 ms je Bild |
| Client je Bild | 0,01 ms |

### Schutz gegen Betrug

Weil der Server rechnet, kann niemand seinen Ort, sein Tempo oder
seine Treffer einfach behaupten. Dazu prueft `AntiCheat`:

| Schutz | wie |
|--------|-----|
| gefaelschte Pakete | jede Verbindung hat einen zufaelligen Schluessel; ein Handschlag mit Zufallszahl verhindert falsche Absender |
| Tempo-Schummeln | hoechstens ein Befehl je Takt, kurze Nachholschuebe bis `maxBurst` (12); mehr wird verworfen und verwarnt |
| unmoegliche Eingaben | NaN, zu grosse Achsen, schraege Eingaben ueber 1, unbekannte Knoepfe werden begrenzt und verwarnt |
| Zeitreise beim Zielen | Zurueckrechnen hoechstens 0,3 s; Behauptungen weit darueber werden verwarnt |
| Paketflut | mehr als 240 Pakete je Sekunde werden verworfen und verwarnt |
| kaputte Pakete | werden erkannt (jede Laenge wird geprueft), verworfen und verwarnt |
| Feuerrate | `server.ready(spieler, "schuss", 0.15f)` - der Server bestimmt, wie oft geschossen wird |

Verwarnungen zaehlen Punkte (`suspicion`), die langsam wieder sinken.
Ab 100 Punkten wird der Spieler mit Grund getrennt
("Verdacht auf Betrug (...)"). `Events.cheat` meldet jede Verwarnung,
alle Grenzen stehen in `server.antiCheat`. In der Pruefung ueberstand
der Server 2000 Muellpakete ohne Fehler.

### Testen ohne zweiten Rechner

`SimulatedNetwork` ist ein Netz im Speicher mit einstellbarem Ping,
Schwankung, Verlust und doppelten Paketen:

```java
SimulatedNetwork netz = new SimulatedNetwork(1);
netz.latency = 0.15f;  netz.jitter = 0.03f;  netz.loss = 0.05f;
Transport serverPort = netz.open("server", 1);
NetServer server = new NetServer(serverPort);
NetClient client = new NetClient(netz.open("anna", 2), serverPort.local(), "Anna");
// je Bild: netz.advance(dt); server.update(dt); client.update(dt, befehl);
```

Die Pruefungen in `NetcodeTest` laufen alle so.

### Arena online

Im Hauptmenue der Arena: **Schnelles Spiel** sucht ueber die Vermittlung
Mitspieler, **Serverliste** zeigt offene Server (Kapitel 33).
**Online eroeffnen** startet den Server im
eigenen Spiel (UDP-Anschluss 7790) und tritt selbst bei. Andere tragen
die Adresse des Rechners ein (z. B. `192.168.0.20` oder
`192.168.0.20:7790`) und waehlen **Online beitreten**. Gemeinsam
kaempft man gegen Wellen von Gegnern, die nur der Server steuert;
Schuesse werden mit Zeitausgleich geprueft, wer faellt, steht nach 3 s
wieder auf. Die Anzeige oben links zeigt Ping, Verlust, Spielerzahl und
Datenrate. Mit **V** spricht man (Sprachchat); alle Verbindungen sind
verschluesselt.

---

## 29. Werkzeuge und Produktion

Dieses Kapitel ist fuer die Arbeit *an* einem Spiel: Welten bauen,
Daten vorbereiten, schneller ausprobieren, Ruckler finden, Fehler
nachvollziehen und das fertige Spiel verteilen.

| Werkzeug | wo | wofuer |
|----------|----|--------|
| Editor | `engine.editor`, Start `game.EditorMain` | Welten, Gelaende, Animationen und Filme mit der Maus bauen |
| Testwelt | `game.testwelt`, Start `game.TestweltMain` | Landschaft, Tageszeit und Wetter ausprobieren (Kapitel 34) |
| Datenzugriff | `engine.assets.Resources` | Dateien aus dem Quellordner oder dem Jar |
| Backen | `engine.assets.AssetBaker`, `mvn package -Pbacken` | Texturen und Detailstufen vorab, Welten pruefen |
| Neuladen | `engine.tools.HotReload` | Shader, Texturen, Sprachen, Welten im laufenden Spiel |
| Leistungsanzeige | `engine.tools.FrameStats`, Taste `F3` | Zeiten, Speicher, Speicherbereinigung, Ruckler |
| Absturzbericht | `engine.tools.CrashReport` | Datei mit allem, was man zum Fehler braucht |
| Helfer | `engine.jobs.Jobs` | Arbeit auf mehrere Prozessorkerne verteilen |
| Installer | `mvn verify -Pinstaller` | Spiel mit eigener Java-Laufzeit zum Weitergeben |

### Der Editor

Welten, Gelaende, Animationen und Zwischensequenzen bearbeitet man in
**einem** Editor:

```
mvn compile exec:java -Dexec.mainClass=com.example.game.EditorMain -Dexec.args=dorf
mvn compile exec:java -Dexec.mainClass=com.example.game.AnimationEditorMain -Dexec.args=held
```

Der zweite Befehl oeffnet denselben Editor gleich im Bereich *Animation*.
Ohne Namen oeffnet er die Welt `default`. Gibt es die Welt noch nicht,
beginnt er mit Himmel, Sonne und Boden. Gestartet wird aus dem
Projektordner, dann speichert *Datei, Speichern* direkt nach
`src/main/resources/worlds/<name>.world`.

```
+------------------------------------------------------------------------+
| Datei Bearbeiten Einfuegen Ansicht Hilfe | Welt Gelaende Animation     |
|                                          | Zeitleiste  | Kamera Spielen|
+--------------+-----------------------------------------+---------------+
| Szene        | Verschieben Drehen Skalieren  Raster    | Eigenschaften |
|  - Objekte   |                                         | Name          |
|     kiste    |          die Welt, wie im Spiel         | Position X Y Z|
|  - Lichter   |                                         | Drehung X Y Z |
|     lampe    |                                         | Groesse X Y Z |
| Dateien      |                                         | Material      |
+--------------+-----------------------------------------+---------------+
| dorf *  |  Objekt kiste (1.25 0.50 0.00)                                 |
| Linksklick: auswaehlen - Ziehen: verschieben - Tab: Kamera - F1: Hilfe  |
+------------------------------------------------------------------------+
```

**Alles ist anklickbar.** Jede Funktion steht in einem Menue oder auf
einem Knopf; Tastenkuerzel sind nur eine Abkuerzung und stehen im Menue
daneben. Bleibt die Maus kurz auf einem Knopf oder Feld, erklaert ein
Hinweis, was er tut. Unten steht immer, was Maus und Tasten gerade
bewirken. *Hilfe, Erste Schritte* (oder F1) fuehrt beim ersten Start
durch den Editor.

**Leisten nach Wunsch.** Die Linien zwischen der Welt und den Leisten
(links, rechts, ueber der Zeitleiste, im Bereich Animation auch ueber
dem Graphen) lassen sich mit der Maus ziehen; der Zeiger wird dort zum
Doppelpfeil. Die Breiten merkt sich der Editor fuer den naechsten Start.
*Ansicht, Seitenleisten* blendet beide Seiten aus. Alles ist dunkel und
kompakt gehalten, die Auswahl ist blau.

**Zwei Modi, eine Taste: Tab.**

| Modus | Maus | Tasten |
|-------|------|--------|
| **Mauszeiger** (Start) | Menues, Felder und Knoepfe bedienen; in der Welt auswaehlen und ziehen | rechte Maus halten: kurz umsehen, dabei `W A S D` |
| **Kamera** (nach Tab) | umsehen ohne Taste; Klick waehlt, was im Kreuz liegt | `W A S D` fliegen, `Q E` runter/hoch, Umschalt schnell, Rad Tempo |

Oben in der Mitte steht, in welchem Modus man ist. `Tab` oder `Esc`
wechselt zurueck zum Mauszeiger; der Knopf *Kamera (Tab)* oben rechts tut
dasselbe.

**Bereiche.** Oben in der Mitte waehlt man, woran man arbeitet. Jeder
Bereich zeigt nur, was er braucht:

| Bereich | Inhalt |
|---------|--------|
| Welt | Teile setzen, verschieben, drehen, skalieren und einstellen |
| Formen | Gelaende und Objekte mit dem Pinsel formen, Gelaende bemalen (Kapitel 31 und 35) |
| Animation | Zustaende und Uebergaenge einer Figur, live ausprobieren (Kapitel 32) |
| Zeitleiste | Zwischensequenzen (Kapitel 31) |
| Oberflaeche | Menues und Anzeigen per Ziehen und Ablegen (Kapitel 35) |

**Teile bearbeiten.**

* *Einfuegen* setzt Wuerfel, Kugel, Licht, Figur oder Startpunkt vor die
  Kamera; Modelle, Bauteile und Texturen kommen aus dem Reiter *Dateien*.
* Links in der *Szene* stehen alle Teile nach Gruppen (Objekte, Figuren,
  Lichter, Effekte, Spielpunkte). Das Suchfeld filtert, ein zweiter
  Klick auf einen Eintrag faehrt die Kamera hin.
* Die Werkzeugleiste ueber der Welt waehlt, was Ziehen bewirkt:
  **Verschieben** (auf dem Boden), **Drehen** (nach links/rechts ziehen)
  oder **Skalieren** (nach oben/rechts ziehen). Die farbigen Pfeile
  wirken nur auf ihre Achse (rot X, gruen Y, blau Z).
* Rechts unter *Eigenschaften* stehen Name, Position, Drehung und Groesse
  als Zahlenfelder (Enter uebernimmt), dazu Material, *Als Bauteil
  speichern*, die *Erweiterungen* (Gras, Steine, Rauch ..., Kapitel 35) und
  bei Figuren der Animationsgraph. Unter *Erweitert:
  Textzeilen* bearbeitet man die Zeilen der Weltdatei direkt.
* Umschalt+Klick nimmt Teile dazu, Ziehen im Leeren zieht einen Rahmen.

| Kuerzel (freiwillig) | Wirkung |
|---------|---------|
| `Tab` | Mauszeiger / Kamera |
| `F1` | Erste Schritte |
| `F5` | probespielen, `F5` oder Esc zurueck |
| `F` | Kamera zur Auswahl |
| `Strg+S` / `Strg+Z` / `Strg+Y` | speichern / rueckgaengig / wiederholen (200 Schritte) |
| `Strg+D` / `Entf` / `Strg+A` | verdoppeln / loeschen / alles waehlen |
| `G` / `R` / `S`, dann `X Y Z` | verschieben / drehen / skalieren wie in Blender, nur eine Achse |
| `Strg` halten | Raster kurz umschalten (0,25 m, 15 Grad, 0,1 fach) |
| `T` | Bereich Formen an/aus |

**Datei-Menue.** *Neue Welt* und *Welt oeffnen* wechseln die Welt, ohne
den Editor zu schliessen (Ungespeichertes landet vorher in
`editor-sicherung/`). *Speichern* sichert Welt, Gelaende und Animation
zusammen.

**Wie er arbeitet.** Der Editor aendert die Weltdatei selbst, Zeile fuer
Zeile. Kommentare, Leerzeilen, Reihenfolge und Abstaende bleiben, wie
sie sind; beim Verschieben werden nur die drei Zahlen ersetzt. Deshalb
kann man jederzeit weiter von Hand in der Datei arbeiten - speichert man
sie im Texteditor, laedt der Editor sie neu.

Ein **Eintrag** ist eine platzierbare Zeile (`object`, `model`, `light`,
`spot`, `spawn`, `player`, `probe`, `zone`, `sound`, `decal`, `fire`,
`smoke`, `sparks`, `particles`, `vehicle`, `ragdoll`) mit den Zeilen,
die direkt darunter zu ihr gehoeren (`rotate`, `scale`, `collider`,
`item`, `body`, `play`, `feet`, `look`, `face`, `adopt`, `graph`, `decalnormal`).
Unter *Erweitert: Textzeilen* stehen genau diese Zeilen; aendern und
"Uebernehmen" baut die Welt neu. Ein Tippfehler zeigt sich unten mit
Zeilennummer, die alte Welt bleibt stehen, bis die Zeile stimmt.

Drehen und Skalieren gibt es fuer `object` und `model`; fehlt die
`rotate`- oder `scale`-Zeile, legt der Editor sie an. Waehrend man
zieht, bewegt er die Dinge direkt; erst Einfuegen, Loeschen, Rueckgaengig
oder "Uebernehmen" laden die Welt neu. Probespielen laedt immer frisch,
damit Koerper und Kollision stimmen.

Beim Schliessen mit ungespeicherten Aenderungen landet eine Sicherung in
`editor-sicherung/<name>.world`.

**Zu beachten:** `scatter` und `plant` streuen zufaellig, der Zufall
haengt an der Zeilennummer. Fuegt man darueber Zeilen ein, liegen die
Steine und Baeume anders. Regionen (`stream`) sind eigene Dateien, die
Formen und Stoffe der Hauptwelt benutzen; sie bearbeitet man weiter als
Text, der Editor zeigt nur die Hauptwelt.

**Eigener Editor.** `Editor` ist ein normales `Game`. Ein Spiel kann
davon erben und eigene Knoepfe oder Pruefungen ergaenzen. Die Bausteine
der Oberflaeche sind auch fuer Spiele da: `Menu` (Menue mit Eintraegen,
Kuerzel-Hinweis, gesperrten und angehakten Eintraegen), `ValueField`
(Zahlenfeld, Enter uebernimmt), `TextField.onDone(...)` und
`widget.tip("...")` fuer Hinweise beim Draufzeigen. Das
Dokument ist auch ohne Fenster nutzbar:

```java
WorldDocument doc = WorldDocument.parse(Files.readString(datei));
WorldDocument.Entry kiste = doc.entries().get(0);
doc.move(kiste, 2.0f, 0.5f, 0.0f);          // nur die Zahlen aendern sich
doc.rotate(kiste, 0.0f, 90.0f, 0.0f);       // legt "rotate" an oder aendert sie
doc.undo();
Files.writeString(datei, doc.text());
```

`WorldFile` kann Welten jetzt auch aus Text laden und meldet, welche
Zeile welches Ding erzeugt hat:

```java
new WorldFile().made((zeile, ding) -> System.out.println(zeile + ": " + ding))
        .loadText(world, text);
```

### Woher die Dateien kommen

Alle Teile der Engine lesen ueber `Resources.open("/worlds/dorf.world")`.
Startet man aus dem Projektordner, kommt die Datei aus
`src/main/resources` - so wirken Aenderungen ohne neues Bauen. Sonst
kommt sie aus dem Jar.

```
-Dagej.quellen=<ordner>   anderer Quellordner
-Dagej.quellen=aus        immer aus dem Jar lesen
```

### Backen: Daten vorab vorbereiten

Beim ersten Start komprimiert die Engine alle Texturen und rechnet
Detailstufen fuer grosse Formen. Das dauert und wird in `~/.agej`
gespeichert. Mit **Backen** passiert das beim Bauen:

```
mvn package -Pbacken
```

Der `AssetBaker` laeuft vor dem Jar und

* laedt jede Welt aus `worlds/` und jedes Modell aus `models/` -
  ein Fehler bricht das Bauen mit Zeilennummer ab,
* prueft, dass jede Sprachdatei dieselben Schluessel hat,
* komprimiert alle Texturen der Welten (BC1, BC3, BC5 mit allen
  Mip-Stufen) und die Bodenschichten nach `baked/texturen/`,
* rechnet die Detailstufen aller Formen ab 4096 Dreiecken nach
  `baked/lod/`,
* schreibt `baked/inhalt.txt` mit allen Dateien und Groessen.

Die Dateien heissen nach einem Fingerabdruck der Quelle. Aendert sich
ein Bild, passt der alte Fingerabdruck nicht mehr und die Engine rechnet
neu. Reihenfolge beim Laden: `~/.agej` -> gebacken im Jar -> neu rechnen
und in `~/.agej` ablegen. `F3` zeigt unter `Daten`, woher es kam.

```
java -cp target/classes:<klassenpfad> com.example.engine.assets.AssetBaker ziel/baked
-Dagej.speicher=<ordner>   anderer Zwischenspeicher statt ~/.agej, "aus" = keiner
```

### Neuladen im laufenden Spiel

Laeuft das Spiel aus dem Projektordner, beobachtet es
`src/main/resources`. Speichert man dort

| Datei | passiert |
|-------|----------|
| `shaders/*.vert *.frag *.comp` | betroffene Programme neu uebersetzt; bei einem Fehler bleibt das alte, die Meldung steht auf der Konsole |
| `textures/...` | Texturen mit diesem Bild neu geladen |
| `lang/*.properties` | aktuelle Sprache neu gelesen |
| `worlds/*.world` | `worldChanged(name)` im Spiel wird gerufen |

Beim Shader bleibt die Programmnummer gleich und die gesetzten Werte
bleiben erhalten, das Spiel merkt nichts. Welten laedt die Engine nicht
von selbst neu, weil nur das Spiel weiss, was dabei mit Spielern und
Punkten passieren soll:

```java
@Override
protected void worldChanged(String name) {
    if (name.equals("dorf")) {
        Vertex start = load("dorf");
        bake();
        player.body.position.set(start);
    }
}
```

`-Dagej.neuladen=aus` schaltet es ab.

### Leistungsanzeige

`F3` (Aktion `leistung`) blendet oben rechts die Anzeige ein und
schreibt dabei beide Berichte auf die Konsole.

```
+---------------------------------------------+
| ||||||||||||||||||||||| |||||||||||         |  Bildzeiten der letzten 240 Bilder
|---------------------------------------------|  Linien: 16,7 ms (60/s), 33 ms (30/s)
| 60 Bilder/s   16.4 ms   99%: 17.9   max 21  |  gruen, gelb, rot
|   Eingabe 0.2  Spiel 1.1  Physik 0.8 ...    |  Prozessorzeit je Abschnitt
| Grafikkarte  9.8 ms, 180 Aufrufe, 420 Tsd.  |
| Neu belegt   22 KB pro Bild                 |  Muell fuer die Speicherbereinigung
| Bereinigung  4 mal, 12 ms, in 4 Bildern     |
| Speicher     180 / 2048 MB, direkt 6 MB     |
| Helfer       7 Faeden, 5120 Aufteilungen    |
| Daten        31 gebacken, 0 gespeichert     |
| Ruckler      2                              |
|   48.1 ms, am laengsten Grafik mit 40 ms    |
+---------------------------------------------+
```

Die Abschnitte kommen aus der Spielschleife: `Eingabe`, `Spiel`
(`update`), `Ton`, `Physik` (`fixedUpdate`), `Welt`, `Animation`,
`Grafik` (Prozessorseite), `Oberflaeche`, `Anzeige` (Warten auf den
Bildtausch, also meist die Grafikkarte) und `Warten` (Bildratengrenze).
Eigene Abschnitte:

```java
protected void update(float dt) {
    stats.begin("KI");
    gegnerDenken(dt);
    stats.begin("Spiel");
}
```

Ein **Ruckler** ist ein Bild ab 33 ms (`stats.hitchFrom(25)` aendert
das). Jeder Ruckler merkt sich den laengsten Abschnitt und ob in diesem
Bild die Speicherbereinigung lief - so sieht man sofort, ob es die
Grafik, das Spiel oder der Muell war. Die ersten zwei Sekunden nach dem
Laden zaehlen nicht.

### Absturzberichte

Stuerzt das Spiel ab, egal in welchem Faden, entsteht
`absturz/absturz-<datum-zeit>.txt` (beim installierten Spiel unter
`~/.agej/absturz`). Darin stehen der Fehler mit allen Ursachen, Java,
Betriebssystem, Kerne, Speicher, die Grafikkarte, die Einstellungen,
die Leistungsanzeige mit den letzten Rucklern, die letzten 400
Konsolenzeilen und was jeder Faden gerade tat. Eigene Angaben:

```java
CrashReport.detail("Runde", () -> "Welle " + welle + ", " + gegner.size() + " Gegner");
```

### Helfer: mehrere Kerne nutzen

`Jobs` startet beim ersten Gebrauch einen Faden je Kern (ohne den
Hauptfaden, hoechstens 8). `parallel` teilt Arbeit in Stuecke; der
Hauptfaden rechnet mit und wartet, bis alle fertig sind:

```java
Jobs.parallel(gegner.size(), 8, (von, bis) -> {
    for (int i = von; i < bis; i++) {
        gegner.get(i).wegPlanen();          // jeder nur mit seinen eigenen Daten
    }
});
Future<Karte> karte = Jobs.later(() -> Karte.berechnen(seed));   // im Hintergrund
```

Regeln: jedes Stueck aendert nur seine eigenen Daten; keine
OpenGL-Aufrufe; nichts in die Szene oder Welt einfuegen oder entfernen.
Ein Fehler in einem Stueck kommt beim Aufrufer als Ausnahme an.

Die Engine nutzt die Helfer selbst:

| Arbeit | aufgeteilt nach |
|--------|-----------------|
| Figuren animieren (`scene.animate`) | Figur; Figuren mit Fuss-IK rechnen allein |
| Physik: Beruehrungen berechnen | Koerperpaar; Ergebnis in fester Reihenfolge, also gleich wie mit einem Kern |
| Verdeckungstest | Ding |
| Detailstufen beim Laden (`bake`) | Form |
| Umgebungslicht des Gelaendes | Zeile der Hoehenkarte |
| Backen | Textur, Boden, Form |

`-Dagej.helfer=0` rechnet alles im Hauptfaden (zum Vergleichen).

### Speicherbereinigung ohne Ruckler

Java raeumt nicht mehr gebrauchten Speicher selbst weg. Je mehr pro Bild
neu belegt wird, desto oefter muss es das tun. Die Engine belegt in der
Spielschleife kaum noch etwas neu: Uniform-Namen, Textur-Schluessel,
Beruehrungen, Szenenbeobachtung, Gras-Zellen, Lichtproben, Hochlade-
Puffer und Beschriftungen werden wiederverwendet. Gemessen mit `F3`
(`Neu belegt`): im Dorf von 43 auf 22 KB je Bild, in der Landschaft von
384 auf 246 KB - bei 60 Bildern je Sekunde laeuft die Bereinigung damit
etwa einmal pro Minute fuer wenige Millisekunden.

Nach jedem Laden (`bake()`) raeumt die Engine einmal gruendlich auf,
damit der Muell vom Laden nicht mitten im Spiel weggeraeumt wird.

Fuer eigenen Code in `update` und `fixedUpdate`:

* Listen und Felder einmal anlegen und mit `clear()` wiederverwenden.
* Keine Texte pro Bild zusammensetzen; Anzeigen nur aendern, wenn sich
  der Wert aendert.
* `Map<Integer, ...>` und `Map<Long, ...>` packen jeden Schluessel ein;
  bei vielen Zugriffen pro Bild lieber Felder oder Arrays.
* Kleine `new Vertex(...)` in kurzen Rechnungen sind in Ordnung, die
  raeumt Java fast kostenlos weg.

Startet man das Spiel selbst, helfen diese Einstellungen:

```
java -XX:+UseG1GC -XX:MaxGCPauseMillis=4 -Xms512m -jar agej.jar
java -XX:+UseZGC -XX:+ZGenerational -jar agej.jar        (Java 21, fast pausenlos)
```

Der Installer setzt die erste Zeile schon.

### Installer

```
mvn verify -Pinstaller
```

baut nach den Pruefungen und dem Backen mit `jpackage` das Spiel samt
eigener, verkleinerter Java-Laufzeit nach `target/installer/AGEJ`
(etwa 100 MB). Darin startet `bin/AGEJ` (Windows `AGEJ.exe`) das Spiel,
auch ohne installiertes Java. Einstellungen und Absturzberichte liegen
dann unter `~/.agej`.

```
-Dinstaller.typ=msi    Windows-Installer (braucht das WiX Toolset)
-Dinstaller.typ=deb    Linux-Paket, rpm geht auch
-Dinstaller.typ=dmg    macOS
-Dspiel.name=MeinSpiel anderer Name
```

`jpackage` gehoert zum JDK ab Version 17 und baut immer fuer das
System, auf dem es laeuft.

---

## 30. Moderne Grafiktechnik

Dieses Kapitel beschreibt, was die Grafik zusaetzlich zu Kapitel 23 und 24
kann: Licht, das von Flaeche zu Flaeche springt, hoeher aufgeloeste Bilder
aus weniger Bildpunkten, Texturen nur in der noetigen Groesse, und eigene
Oberflaechen fuer Haut, Haare und Stoff samt Tuch, das im Wind weht.

| Technik | Einstellung | Kosten |
|---------|-------------|--------|
| Echtzeit-Streulicht | `grafik.streulicht`, ab Stufe Hoch | halbe Aufloesung, 2 Strahlen je Punkt |
| Zeitliches Hochskalieren | `grafik.aufloesung` unter 100 % mit TAA | spart bei 67 % gut die Haelfte der Bildpunkte |
| Dynamische Aufloesung | `grafik.ziel` (30, 60, 90, 120, 144) | keine |
| Tonwerte | `grafik.tonwerte`: Film (ACES) oder AgX | keine |
| Schaerfe | `grafik.schaerfe` | ein Durchgang |
| Texturen nach Bedarf | automatisch ab OpenGL 4.3 | 16 KB je Bild zurueck |
| Haut, Haare, Stoff | Weltdatei `skin`, `hair`, `sheen` | wie normale Oberflaechen |
| Tuch | Weltdatei `cloth` | etwa 0,1 ms je Tuch mit 200 Punkten |

### Sparsam bei gleicher Qualitaet

Diese Sparmassnahmen laufen immer und veraendern das Bild nicht sichtbar:

- **Sonnenschatten:** Mit TAA dreht sich das Rauschen jedes Bild weiter. Die Zeitglaettung sammelt es, deshalb reichen 4 Such- und 8 Filterproben statt 8 und 16. Am Uebergang zweier Kaskaden wird je Punkt zufaellig eine Kaskade gewaehlt statt beide zu rechnen.
- **Gras:** Halme weiter als 35 % der Grasreichweite sind ein einzelnes Dreieck statt fuenf. In der Landschaft sind das ein Drittel weniger Dreiecke.
- **Spiegelungspuffer:** Die drei Zusatzpuffer fuer Spiegelungen werden nur beschrieben, wenn die Welt spiegelt. Ohne Kantenglaettung per MSAA faellt ihre Kopie weg, das sind etwa 18 MB bei 1280x720 und drei Kopien je Bild. Der Glanzpuffer braucht halb so viel Platz (R11G11B10F).
- **Schattenatlas fuer Lampen:** Er wird erst angelegt, wenn eine Lampe Schatten wirft. Das spart sonst 32 MB.
- **Fehlerpruefung:** Die Pruefung auf OpenGL-Fehler und die Fehlermeldungen des Treibers laufen nur in den ersten 300 Bildern, danach alle 240 Bilder. Manche Treiber bremsen sonst jedes Bild aus. Mit `-Dagej.debug=true` bleibt beides immer an.

### Echtzeit-Streulicht

Bisher kam das indirekte Licht nur aus den Lichtproben (Kapitel 23): gut,
aber grob, und es wird nur nach und nach neu gerechnet. Jetzt schickt die
Grafikkarte zusaetzlich fuer jeden zweiten Bildpunkt zwei Strahlen in die
Halbkugel ueber der Flaeche und sucht im Tiefenpuffer, was sie treffen.
Das Licht an der Trefferstelle kommt aus dem letzten Bild. So faerbt ein
roter Wuerfel den Boden neben sich rot, Ecken werden dunkler, und das
Licht springt Bild fuer Bild ein weiteres Mal.

```
Tiefe  ->  Strahlen (halbe Aufl.)  ->  ueber die Zeit sammeln  ->  zweimal glaetten
                                        (nur wo die Tiefe passt)     (nur ueber gleich tiefe Nachbarn)
```

Wo ein Strahl nichts im Bild trifft, gilt weiter die Lichtprobe. Weit weg
(ab 40 m) blendet es zur Lichtprobe aus. Es braucht die
Umgebungsverdeckung (SSAO), weil beide den Tiefenpuffer teilen.

```java
renderer.globalIllumination(true);
```

### Zeitliches Hochskalieren

Steht die Renderaufloesung unter 100 % und ist TAA an, rechnet die Engine
das Bild klein und setzt es ueber mehrere Bilder in voller Groesse
zusammen: jedes Bild ist ein wenig versetzt (bei 50 % gibt es 32
Versaetze statt 8), und die TAA sammelt die Punkte an ihrer genauen
Stelle im grossen Bild. Danach schaerft ein kontrastabhaengiger Filter
nach - flache Stellen staerker, Kanten schwaecher, ohne Saeume.

| Renderaufloesung | entspricht | Bildpunkte |
|------------------|------------|------------|
| 100 % | nativ | alle |
| 67 % | Qualitaet | 45 % |
| 58 % | Ausgewogen | 34 % |
| 50 % | Leistung | 25 % |

Unschaerfe und Tiefenunschaerfe laufen danach in voller Groesse.

**Dynamische Aufloesung.** Mit einem Ziel (z.B. 60 Bilder/s) misst die
Engine die Zeit der Grafikkarte und senkt oder hebt die Aufloesung in
Schritten von 5 % zwischen 50 % und der eingestellten Aufloesung. Die
Leistungsanzeige (`F3`) zeigt die aktuelle Aufloesung und die Zeit der
Grafikkarte.

```java
renderer.frameBudget(1000.0f / 60.0f);   // Ziel 60 Bilder/s, 0 = aus
renderer.sharpen(0.3f);
```

### Tonwerte

`Film (ACES)` ist die bisherige Kurve: kraeftig, helle Farben kippen
etwas ins Weisse. `AgX` behaelt bei sehr hellen, satten Lichtern (Feuer,
Neon, Sonnenuntergang) den Farbton und wirkt natuerlicher.

```java
renderer.toneMapping(1);   // 0 = Film, 1 = AgX
```

### Texturen nach Bedarf

Beim Zeichnen meldet die Grafikkarte fuer jeden Stoff, wie fein seine
Texturen auf dem Schirm tatsaechlich gebraucht werden (ein sechzehntel
der Bildpunkte je Bild, abwechselnd). Die Meldung kommt zwei Bilder
spaeter ohne Warten beim Prozessor an. Der Textur-Nachlader laedt dann
nur die noetigen Stufen: eine 4K-Textur an einer weit entfernten Wand
belegt nur so viel Speicher wie eine kleine. Kommt man naeher, laedt er
die feineren Stufen nach. In der Landschaft sinkt so der belegte
Texturspeicher von 1,7 MB auf 0,7 MB.

`F3` und `renderer.report()` zeigen unter `Rueckmeldung`, wie viele
Stoffe gemeldet wurden und wie viel dadurch nicht geladen ist.
`-Dagej.rueckmeldung=false` schaltet es ab. Ohne OpenGL 4.3 laedt die
Engine wie bisher alle Stufen.

### Haut, Haare und Stoff

Drei Oberflaechen verhalten sich anders als Holz oder Metall. In der
Weltdatei stehen sie direkt unter dem `material`:

```
material gesicht 0.80 0.56 0.45 0.0 0.5
skin     1.0 0.35 0.2   0.9        # Streufarbe r g b, Staerke 0..1
material zopf 0.28 0.16 0.08 0.0 0.35
hair     1.0 0.8 0.6    0.08       # Farbe des zweiten Glanzes r g b, Verschiebung
material samt 0.35 0.05 0.12 0.0 0.8
sheen    1.0 0.6 0.75   1.0        # Randglanz r g b, Staerke
```

| Oberflaeche | was passiert |
|-------------|--------------|
| `skin` | Licht dringt unter die Haut und kommt weich wieder heraus; Rot am weitesten. Die Schattengrenze wird weich und leicht roetlich statt hart. Fuer duenne Stellen (Ohren) zusaetzlich `translucency`. |
| `hair` | zwei Glanzlinien quer zur Straehne: eine weisse, eine in der Haarfarbe, leicht versetzt. Die Straehne laeuft entlang der V-Richtung der Textur (wie bei ueblichen Haarkarten). |
| `sheen` | samtiger Glanz am Rand wie bei Samt, Wolle, Baumwolle; Licht wickelt sich weicher um. |

Im Code:

```java
Material haut = new Material(new Vertex(0.8f, 0.56f, 0.45f), 0.0f, 0.5f)
        .skin(new Vertex(1.0f, 0.35f, 0.2f), 0.9f);
Material stoff = Material.matt(0.35f, 0.05f, 0.12f).sheen(new Vertex(1.0f, 0.6f, 0.75f), 1.0f);
```

glTF-Modelle mit `KHR_materials_sheen` bekommen automatisch den
Stoffglanz.

### Tuch

`Cloth` ist ein Netz aus Punkten, die mit Federn verbunden sind (laengs,
quer, schraeg und ueber zwei Punkte gegen Knicke). Schwerkraft und Wind
ziehen daran, befestigte Punkte bleiben stehen. Es stoesst an Kugeln,
Kapseln und den Boden.

```
cloth <material> <x y z> <breite> <hoehe> [spalten zeilen] [oben|ecken|links|keine]
cloth fahne -1.2 3.2 -2.0   2.4 1.6   16 11   links
```

`x y z` ist die obere linke Ecke, das Tuch haengt senkrecht nach unten.
Ohne Angabe gibt es 8 Punkte je Meter. Der Wind kommt aus `wind` in der
Weltdatei, dazu Boeen.

```java
Cloth umhang = Cloth.hanging(scene, stoff, new Vertex(-0.3f, 1.5f, 0.1f), 0.6f, 1.0f, 10, 14).pinTop();
int ruecken = umhang.capsule(new Vertex(0, 0.9f, 0), new Vertex(0, 1.5f, 0), 0.22f);
world.add(umhang);

// in update(): Befestigung mit der Figur mitfuehren, Koerper nachziehen
umhang.follow(figur.jointWorld(brust));
umhang.moveCapsule(ruecken, huefte, schulter);
```

| Feld | Bedeutung |
|------|-----------|
| `stiffness` | Zugfestigkeit (1 = fest) |
| `bending` | Widerstand gegen Knicke |
| `drag` | wie stark der Wind angreift |
| `damping` | Bremsen der Bewegung |
| `gravityScale` | Anteil der Welt-Schwerkraft (Stoff ist leicht) |
| `floor` | Hoehe des Bodens |

Mehrere Tuecher rechnen gleichzeitig auf mehreren Kernen (Kapitel 29).

---

## 31. Werkzeuge fuer Welten, Filme und gekaufte Modelle

Dieses Kapitel baut auf Kapitel 29 auf. Der Editor formt und bemalt
jetzt das Gelaende, waehlt mehrere Teile auf einmal, speichert Gruppen als
wiederverwendbare Bauteile, hat einen Materialeditor mit Vorschaukugel,
eine Dateiuebersicht mit Vorschaubildern und eine Zeitleiste fuer
Zwischensequenzen. Ausserdem liest die Engine FBX-Dateien.

| Werkzeug | Aufruf im Editor | Ergebnis in den Dateien |
|----------|------------------|-------------------------|
| Gelaende formen und bemalen | Bereich *Formen* oben | `<welt>_hoehe.png`, `<welt>_farbe.png`, `terrain`, `terrainpaint` |
| Mehrfachauswahl | Umschalt+Klick, Rahmen ziehen, `Strg+A` | - |
| Bauteile | *Als Bauteil speichern* | `/prefabs/<name>.prefab`, Zeile `prefab` |
| Materialeditor | Objekt anklicken, unten im Eigenschaftsfenster | Zeile `material` und `skin`, `hair`, `sheen`, `texture` |
| Dateiuebersicht | Reiter *Dateien* links | - |
| Zeitleiste | Bereich *Zeitleiste* oben | `/sequences/<name>.seq` |
| FBX-Import | `model /models/figur.fbx ...` | - |

### FBX-Dateien

Gekaufte Modelle und Bewegungsaufnahmen kommen meist als FBX. `Model.load`
erkennt die Endung `.fbx` und liest sie genauso wie glTF:

```java
Model held = Model.load("/models/held.fbx");
Actor actor = held.spawn(scene).position(0, 0, 0);
actor.play("Laufen", true);
```

In der Weltdatei:

```
model /models/held.fbx 0.0 0.0 0.0 held
play Laufen
```

Gelesen werden:

- **Beide Formate:** die Binaerdatei (FBX 7.0 bis 7.7, auch gepackte Felder) und die Textdatei.
- **Achsen und Einheiten:** Z nach oben wird gedreht, Zentimeter werden zu Metern. Dafuer sorgt ein eigener Wurzelknoten namens `fbx`.
- **Knotenlage:** die volle FBX-Lage mit Vor- und Nachdrehung, Drehpunkten, Drehreihenfolge und Geometrieversatz.
- **Formen:** Vielecke mit beliebig vielen Ecken, auch hohle. Sie werden in Dreiecke zerlegt. Normalen und UV gibt es je Ecke, je Punkt oder je Flaeche. Je Material entsteht ein eigener Teil.
- **Material:** Farbe, Glanz (wird zur Rauheit), Leuchten, Deckkraft sowie die Bilder fuer Farbe, Normalen und Leuchten. Eingebettete Bilder kommen direkt aus der Datei. Sonst wird neben der Datei gesucht, im Ordner `<name>.fbm` und in `textures`.
- **Haut:** vier Gewichte je Punkt, die staerksten gewinnen.
- **Formziele:** "BlendShapes", zum Beispiel fuer Gesichter, samt ihrer Animation.
- **Animationen:** Jeder Animationsstapel wird zu einer Animation. Die Kurven werden mindestens 30 Mal je Sekunde abgetastet. Stufen, gerade Stuecke und Kurven mit Steigungen werden beachtet.

Bewegungsaufnahmen ohne eigene Figur uebertraegt man wie in Kapitel 13
mit `adopt`. Namen wie `mixamorig:Hips` werden dabei erkannt:

```
model /models/held.glb 0 0 0 held
adopt /models/tanz_aufnahme.fbx
play Tanz
```

Eine FBX mit 100 000 Dreiecken, 50 Knochen und 9 Sekunden Animation laedt
in etwa 0,4 Sekunden. `mvn package -Pbacken` prueft FBX-Dateien mit.

### Gelaende formen und bemalen

Im Bereich *Formen* (oben) wird die linke Maus zum Pinsel. Er wirkt auf
das Gelaende und auf jedes Objekt unter dem Mauszeiger (Kapitel 35). Unter dem
Mauszeiger liegt ein Kreis auf dem Boden: aussen die Pinselgroesse, innen
der harte Kern.

| Pinsel | Wirkung |
|--------|---------|
| Heben / Senken | hebt oder senkt, weich zum Rand hin |
| Glaetten | mittelt mit den Nachbarn |
| Ebnen | zieht auf die Hoehe, an der der Strich begann |
| Aufrauen | legt feine Unebenheiten auf glatte Flaechen |
| Malen | deckt mit der gewaehlten Bodenart (Knoepfe tragen ihren Namen, z. B. Wiese, Kies) |

Mit Umschalt tauschen Heben und Senken, mit Umschalt+Mausrad aendert sich
die Pinselgroesse. Jeder Strich ist ein Schritt fuer `Strg+Z`.

Unter den Pinseln liegen:

- **Automatisch bemalen:** bemalt alles neu nach Hoehe und Steigung (Fels an Haengen, Kies am Ufer). Ein Schritt fuer `Strg+Z`.
- **Wasser und Gras:** Wasser hinzufuegen oder entfernen, die Wasserhoehe mit einem Regler verschieben, die Grasdichte stellen. Beides wirkt sofort, ohne die Welt neu zu bauen.
- **Alle Teile auf den Boden setzen:** stellt Objekte, Pflanzen und Lichter nach dem Formen wieder auf die neue Oberflaeche.
- **+ Neues Gelaende erzeugen:** ersetzt das Gelaende durch ein neues (siehe unten).

#### Gelaende anlegen

Hat eine Welt noch kein Gelaende, zeigt der Bereich *Formen* den Abschnitt
**Gelaende anlegen**. Voreingestellt ist eine **leere, ebene Flaeche** - die
formt man ganz selbst. Die anderen Formen sind nur Vorlagen als Start:

| Feld | Bedeutung |
|------|-----------|
| Form | Leere Flaeche (Standard), Huegelland, Gebirge, Insel, Tal mit See, Flachland, Gemischt |
| Flaeche | 128 m, 256 m, 512 m, 1 km oder 2 km im Quadrat |
| Hoechste Erhebung | passt sich der Form an (Huegel 24 m, Gebirge 140 m ...) |
| Variante | Zufallszahl; *Neu wuerfeln* gibt eine andere Landschaft gleicher Form |
| Mit Wasser / Mit Gras | See oder Meer in passender Hoehe, Gras auf der Wiese |

*Gelaende erzeugen* schreibt alle noetigen Zeilen in einem Schritt (also mit
`Strg+Z` rueckgaengig): vier Bodenarten mit eigenen Texturen
(`gelaende_wiese`, `gelaende_kies`, `gelaende_fels` und `gelaende_boden`
bzw. `gelaende_schnee` im Gebirge), die `terrain`-Zeile mit Form, Gras und
Wasser. Die Kamera schaut danach von oben schraeg auf das neue Land.
Vorhandene Teile bleiben erhalten, mit *Alle Teile auf den Boden setzen*
stehen sie wieder richtig.

In der Weltdatei sieht das so aus:

```
terrain      257 1 24 4711 huegel
terrainlayer gelaende_wiese 4
terrainlayer gelaende_boden 3   -1000 100000   24 34
terrainlayer gelaende_kies 2   -1000 1.44   0 26
terrainlayer gelaende_fels 6   -1000 100000   30 90
grass 0 100 0.45 60
```

Im eigenen Code: `Heightmap.generate(punkte, abstand, hoehe, samen, Heightmap.Shape.HILLS)`.

Warum das schnell bleibt:

- Die Grafikkarte bekommt nur das geaenderte Rechteck.
- Die Huellen fuer das Wegschneiden werden nur dort neu gerechnet.
- Das Himmelslicht in Senken wird am Ende des Strichs nur rund um die Stelle neu berechnet.
- Rueckgaengig merkt sich nur die beruehrten 32x32-Kacheln.

Beim Speichern schreibt der Editor zwei Bilder neben die Weltdatei und
passt die Zeilen an:

```
terrain      landschaft_hoehe.png 1.5 80.0 0.0
terrainlayer wiese 4
...
terrainpaint landschaft_farbe.png
```

Der vierte Wert von `terrain` ist neu: die Hoehe des dunkelsten Punkts im
Hoehenbild, damit auch Taeler unter null moeglich sind. `terrainpaint`
muss nach den `terrainlayer`-Zeilen stehen. Es ersetzt dann die
automatische Bemalung nach Hoehe und Steigung. Die Bilder sind
16-Bit-Graustufen und RGBA, man kann sie auch in einem Malprogramm
bearbeiten.

Im Spiel geht das auch, zum Beispiel fuer Krater:

```java
TerrainBrush brush = new TerrainBrush();
brush.adopt(scene.terrain);
brush.mode = TerrainBrush.Mode.LOWER;
brush.radius = 4.0f;
brush.begin(x, z);
brush.apply(x, z, 0.3f);
brush.end();
```

### Fluessig arbeiten

Der Editor baut nach einer Aenderung nicht mehr alles neu:

- **Verschieben, Drehen, Skalieren und Umbenennen** wirken direkt auf das Teil, ohne Neuaufbau.
- **Neuaufbau mit Zwischenspeicher:** Formen, Hoehenfeld, Himmelslicht und Bemalung des Gelaendes werden gemerkt (`WorldCache`). Ein Neuaufbau von `testgebiet` dauert so etwa 45 statt 300 ms.
- **Licht nur auffrischen:** Nach einem Neuaufbau wird das Licht nur aufgefrischt (`renderer.refresh`). Voll neu gebacken wird nur, wenn sich die Lichtproben geaendert haben.
- **Fluessige Vorschau** (Menue *Ansicht*, standardmaessig an): Die Aufloesung passt sich an, damit 60 Bilder je Sekunde bleiben. Globale Beleuchtung, Lichtstrahlen im Nebel und Bewegungsunschaerfe sind aus. Zum Beurteilen des fertigen Bilds ausschalten oder *Spielen* druecken.
- **Im Hintergrund:** Ist das Fenster nicht vorn, zeichnet der Editor nur 20 Bilder je Sekunde (`backgroundFps` in `Game`). Laeuft kein Ton, ruht die Tonberechnung nach 4 Sekunden.

Eigene Spiele koennen das auch nutzen:

```java
backgroundFps = 20;                                      // im Konstruktor
WorldFile datei = new WorldFile().cache(new WorldCache());
refreshScene();                                          // nach kleinen Aenderungen statt bake()
```

### Mehrfachauswahl

- **Umschalt+Klick** nimmt ein Teil dazu oder wieder weg. Das gilt in der Welt und in der Liste.
- **Rahmen:** Ziehen auf einem nicht gewaehlten Teil oder im Leeren zieht einen Rahmen auf.
- **Verschieben:** Ziehen auf einem gewaehlten Teil verschiebt die ganze Auswahl.
- **Alles waehlen:** `Strg+A`.

`G`, `R` und `S` wirken auf alle gewaehlten Teile. Beim Drehen und Skalieren
bewegen sie sich um ihre gemeinsame Mitte. Verdoppeln und Loeschen wirken
ebenfalls auf alle.

### Bauteile (Prefabs)

Eine Gruppe, etwa ein Lagerfeuer aus Steinen, Holz, Licht und Rauch, speichert
man mit *Als Bauteil speichern* unter einem Namen. Der Editor schreibt
`/prefabs/lagerfeuer.prefab` mit allen Zeilen und den gebrauchten `mesh`-
und `material`-Zeilen, bezogen auf die Mitte am Boden. Die Auswahl wird
durch eine einzige Zeile ersetzt:

```
prefab lagerfeuer 12.0 0.0 -4.5 [drehung] [groesse]
```

Das Bauteil laesst sich wie jedes Teil verschieben, drehen und skalieren und
beliebig oft verwenden. Aendert man die Datei, aendern sich alle
Vorkommen. Bauteile duerfen Bauteile enthalten, bis acht Ebenen tief.
Fehler nennen die Weltzeile und das Bauteil.

### Materialeditor

Waehlt man ein Objekt, zeigt das Eigenschaftsfenster unter den Zeilen sein
Material:

- eine Vorschaukugel,
- Regler fuer Farbe, Metall, Rauheit und Leuchten,
- die Art: Standard, Haut, Haar oder Stoff, dazu ihre Staerke.

Die Aenderung ist sofort in der Welt zu sehen, ohne dass die Welt neu
aufgebaut wird. Ein ganzer Reglerzug ist ein einziger Schritt fuer
`Strg+Z`. Eine Textur setzt man, indem man im Reiter *Dateien* auf einen
Texturordner klickt.

### Dateiuebersicht

Der Reiter *Dateien* zeigt alles mit Vorschaubild:

- Modelle aus `/models` (glb, gltf, fbx, obj),
- Bauteile aus `/prefabs`,
- Texturordner aus `/textures`,
- Filme aus `/sequences`.

Ein Klick auf ein Modell oder Bauteil setzt es vor die Kamera. Ein Klick
auf eine Textur gibt sie dem gewaehlten Material, ein Klick auf einen Film
oeffnet ihn in der Zeitleiste. Das Suchfeld filtert nach Name und Art.

Die Vorschaubilder rendert eine kleine eigene Kamera in einen Bildatlas
(2048x2048, 256 Bilder zu 128 Punkten). Das sind hoechstens zwei neue
Bilder je Bild und nur fuer sichtbare Kacheln. Wenig benutzte Bilder
fallen zuerst heraus.

### Zeitleiste und Zwischensequenzen

Eine Sequenz ist eine Textdatei in `/sequences`:

```
length   12.0
camera   0.0   0 2 8    0 1 0    60      # Zeit, Position, Blickziel, Sichtfeld
camera   4.0   6 3 2    0 1 0    45
move     tuer 2.0   1.5 0 3   0 90 0      # Name, Zeit, Lage [Drehung]
animate  held 1.0 Winken [once]
sound    2.5 /sounds/knarren.wav 0.8
subtitle 3.0 2.5 Die Tuer geht auf.
subtitle 6.0 3.0 @film.satz1              # @ = Text aus der Sprachdatei
event    5.0 tuer_offen
fade     11.0 1.0 out                     # in oder out
```

Kamera und Bewegungen gleiten ueber alle Punkte weich hindurch.
Animationen, Toene und Ereignisse starten genau einmal, wenn ihre Zeit
erreicht ist.

Im Editor:

1. Im Bereich *Zeitleiste* (oben) oeffnet sich unten das Fenster.
2. Einen Namen eingeben, dann *Laden* oder gleich eine neue Sequenz beginnen.
3. Punkte setzen:
   - *+ Kamera* merkt sich die aktuelle Editorkamera.
   - *+ Objekt* merkt sich die Lage der gewaehlten, benannten Teile.
   - *+ Animation*, *+ Untertitel*, *+ Ton* und *+ Ereignis* nehmen den Inhalt aus dem Textfeld.
   - *+ Blende* fuegt eine Abblende ein.

Im Fenster darunter:

- **Zeit waehlen:** in die Leiste klicken.
- **Punkt verschieben:** einen Punkt anklicken und ziehen, er rastet auf 0,05 s ein.
- **Punkt aendern:** Zeit und Inhalt ueber die Felder mit *Uebernehmen*.
- **Vorschau:** *Kamerasicht* zeigt die Sequenz durch ihre eigene Kamera, *Abspielen* spielt sie ab. Danach steht die Welt wieder wie vorher.

Im Spiel startet man sie mit einer Zeile:

```java
cutscene("intro").onEvent(name -> {
    if (name.equals("tuer_offen")) {
        tuer.oeffnen();
    }
});
```

Solange sie laeuft:

- `inCutscene()` ist wahr, damit das Spiel die Steuerung ruhen laesst.
- Oben und unten erscheinen schwarze Balken, Untertitel stehen unten.
- `Esc` oder die Zurueck-Taste am Gamepad springt ans Ende. Alle noch ausstehenden Ereignisse werden dann trotzdem ausgeloest, damit das Spiel im richtigen Zustand ist.

Am Ende ruft die Engine `cutsceneEnded(...)` auf. Das stellt die Kamera
wieder her; wer etwas anderes will, ueberschreibt die Methode.

---

## 32. Motion Matching und der Animationsgraph

Klassische Figuren wechseln zwischen wenigen fertigen Schleifen (Stehen,
Gehen, Rennen) und mischen dazwischen. Das sieht bei Starts, Stopps,
Kurven und Wenden schnell steif aus. **Motion Matching** macht es wie
heutige grosse Spiele: Eine lange Bewegungsaufnahme wird in einzelne
Bilder zerlegt. Zehnmal pro Sekunde sucht die Engine das Bild, dessen
Fuesse, Geschwindigkeit und kommender Weg am besten zu dem passen, was
der Spieler gerade will, und blendet weich dorthin. So entstehen echte
Anlaeufe, Abbremsen mit Nachschritt, Kurvenlage und Wenden auf der
Stelle - ohne dass jemand Uebergaenge von Hand baut.

Der **Animationsgraph** beschreibt dazu alle Zustaende, Mischungen und
Uebergaenge einer Figur in einer Textdatei `/animations/<name>.anim`.
Der Bereich **Animation** im Editor zeigt ihn als Knotenbild, spielt die Figur live
ab und speichert die Datei.

```
mvn compile exec:java -Dexec.mainClass=com.example.game.AnimationEditorMain -Dexec.args=held
```

| Baustein | Paket | macht |
|----------|-------|-------|
| `MotionDatabase` | `engine.model` | zerlegt Aufnahmen in Bilder mit Merkmalen, sucht das beste |
| `MotionMatching` | `engine.model` | eine `Motion`: steuert, sucht, blendet, bewegt die Wurzel |
| `AnimationGraph` | `engine.model` | liest und schreibt `.anim`, baut daraus den `Animator` |
| `GraphView` | `engine.editor` | Knotenbild (Zustaende, Pfeile, Live-Anzeige) |
| `AnimationWorkspace` | `engine.editor` | der Bereich Animation im Editor |

### Die Aufnahme

Beigelegt ist `/models/aufnahme.glb`: gut 80 Sekunden Bewegung mit dem
Skelett von `mensch.glb` - Anlaufen, Anhalten, Kurven, Rennen,
Seitschritte, Drehen auf der Stelle und Wenden. Eigene Aufnahmen
(meist FBX aus einem Motion-Capture-Studio) nimmt man genauso:

```java
Model mensch = Model.load("/models/mensch.glb");
mensch.adopt(Model.load("/models/aufnahme.glb"));    // Aufnahme uebernehmen
```

Gute Aufnahmen fuer Motion Matching sind **lang und abwechslungsreich**:
lieber zwei Minuten "frei herumlaufen" als zehn saubere Schleifen. Die
Figur braucht ein Becken und zwei Fuesse; Namen wie `Hips`,
`mixamorig:LeftFoot` oder `foot_r` werden erkannt.

### Motion Matching im Code

```java
MotionDatabase base = MotionDatabase.of(mensch)
        .add("Aufnahme")                  // lange Aufnahme, laeuft einmal
        .loop("Gehen").loop("Rennen")     // Schleifen: werden dreimal hintereinandergelegt
        .build();                         // 3000 Bilder in weniger als 0.2 s

MotionMatching matching = new MotionMatching(base);
Actor held = mensch.spawn(scene);
held.animator().state("Bewegung", matching);
held.rootMotion(true);                    // die Aufnahme bewegt die Figur

matching.control(0, 1.4f);                // gewuenschte Geschwindigkeit in m/s (Welt x, z)
matching.control(richtung, 90);           // oder Geschwindigkeit plus Blickrichtung in Grad
matching.stop();                          // anhalten
```

Statt `control` kann der Zustand auch Parameter des Animators lesen:
`matching.parameters("vx", "vz", "blick")` und dann jedes Bild
`an.set("vx", ...)`. So macht es der Animationsgraph.

**Wie es funktioniert:**

1. **Merkmale.** Fuer jedes Bild der Aufnahme speichert die Datenbank
   27 Zahlen: Lage und Tempo beider Fuesse, Tempo des Beckens und den
   Weg der naechsten Drittel-, Zweidrittel- und ganzen Sekunde samt
   Blickrichtung - alles aus Sicht der Figur. Jede Gruppe wird auf
   gleiche Groessenordnung gebracht und gewichtet
   (`weights(fuesse, fusstempo, becken, weg, blick)`, Standard
   0.75, 1, 1, 1, 1.5).
2. **Wunsch.** Eine gefederte Simulation macht aus dem Wunschtempo einen
   glatten Weg in die Zukunft (`speedHalfLife`, `turnHalfLife`).
3. **Suche.** Jedes Zehntel einer Sekunde (`searchInterval`) wird die
   Gegenwart (Fuesse aus der laufenden Pose) mit dem Wunsch (Weg)
   verglichen. Die Datenbank prueft Bloecke von 16 und 64 Bildern mit
   Grenzen zuerst und ueberspringt alles, was sicher schlechter ist.
   Eine Suche dauert so etwa 10 bis 70 Mikrosekunden.
4. **Weiche Wechsel (Traegheitsblende).** Beim Sprung in ein anderes
   Stueck merkt sich die Figur den Unterschied und laesst ihn in
   `blendHalfLife` Sekunden abklingen. Es wird nur eine Pose gerechnet,
   nicht zwei gemischt.
5. **Wurzel.** Die Aufnahme bewegt die Figur. Damit sie nicht vom Wunsch
   wegdriftet, wird sie sanft zur Simulation gezogen (`adjustHalfLife`,
   hoechstens `maxDrift` Meter).

Zur Anzeige und Fehlersuche: `matching.clip()`, `frame()`, `cost()`,
`searches()`, `switches()`, `searchMicros()` und `planned(i, ...)` fuer
die drei geplanten Wegpunkte.

**Was es kostet:** eine Datenbank pro Figur und Aufnahmesatz (der Graph
teilt sie zwischen allen Figuren derselben Art). Pro Figur und Bild wird
eine Pose ohne Mischen gerechnet, dazu kommen zehn Suchen pro Sekunde.

### Die Datei `.anim`

```
# held.anim
model /models/mensch.glb
adopt /models/aufnahme.glb
parameter vx number 0.0 -4.0 4.0       Name, Art, Startwert, kleinster, groesster
parameter vz number 0.0 -4.0 4.0
parameter winken trigger 0.0           Ausloeser: einmal ausloesen, dann vorbei
parameter sprechen flag 0.0            Schalter: an oder aus

layer Basis
state Bewegung matching vx vz at 280 160
use Aufnahme                           einmal durchlaufende Aufnahme
loop Stehen                            Schleife
loop Gehen
state Winken clip Winken once at 580 160
link Bewegung Winken 0.2 on winken
link Winken Bewegung 0.3 after 0.95

layer Mund additive
state Still clip - at 280 120          "-" = Ruhehaltung, aendert nichts
state Reden clip Sprechen at 580 120
link Still Reden 0.2 if sprechen
link Reden Still 0.3 ifnot sprechen
```

| Zeile | Bedeutung |
|-------|-----------|
| `model <datei>` | Figur, fuer die der Graph gedacht ist |
| `adopt <datei>` | Animationen einer anderen Datei uebernehmen (mehrfach erlaubt) |
| `parameter <name> number <wert> <min> <max>` | Zahl, zum Beispiel Tempo |
| `parameter <name> flag <0/1>` | Schalter |
| `parameter <name> trigger 0` | Ausloeser |
| `layer <name> [weight w] [additive] [mask Knochen,...]` | neue Ebene |
| `state <name> clip <animation>\|- [speed s] [once] [at x y]` | eine Animation |
| `state <name> line <parameter>` + `point <wert> <animation>` | Mischung nach einem Wert |
| `state <name> plane <px> <py>` + `point <x> <y> <animation>` | Mischung nach zwei Werten |
| `state <name> matching [<vx> <vz> [<blick>]]` + `use`/`loop` | Motion Matching |
| `link <von> <nach> <blende> [Bedingungen]` | Uebergang; `*` als von = von ueberall |

Bedingungen eines `link` (alle muessen gelten): `when tempo > 0.1`
(auch `>=`, `<`, `<=`, `==`, `!=`), `if schalter`, `ifnot schalter`,
`on ausloeser`, `after 0.9` (erst ab 90 % der Laenge). Der erste Zustand
einer Ebene ist der Start. `at x y` ist nur die Lage im Editor.

Ein Tippfehler meldet sich mit Zeile:
`Animationsgraph Zeile 3: 'zwei' ist keine Zahl`.

### Graph benutzen

```java
AnimationGraph graph = AnimationGraph.load("held");   // /animations/held.anim
Actor held = graph.spawn(scene);                      // Figur mit fertigem Animator
graph.apply(andereFigur);                             // oder auf eine vorhandene Figur

held.animator().set("vz", 1.4f);                      // Parameter wie gewohnt
held.animator().trigger("winken");
held.animator().set("sprechen", true);
```

In einer Weltdatei genuegt eine Zeile unter dem `model`:

```
model /models/mensch.glb 2 0 3 held
graph held
```

Enthaelt der Graph Motion Matching, schaltet `apply` die Wurzelbewegung
ein. Datenbanken werden je Figur und Aufnahmen nur einmal gebaut;
`AnimationGraph.forgetBases()` gibt sie frei.

### Animation im Editor

Der Bereich *Animation* im Editor (Kapitel 29) bearbeitet Animationsgraphen.
Ist in der Welt eine Figur ausgewaehlt, bearbeitet er genau diese Figur
an ihrem Platz: rechts bei der Figur *Animation bearbeiten* klicken oder
oben den Bereich *Animation* waehlen. Sonst erscheint eine Vorschaufigur.

```
+-------------------------+---------------------------+------------------+
| Figur und Parameter     |                           | Eigenschaften    |
| Jetzt: Bewegung         |       Figur (live)        | des gewaehlten   |
| [x] Figur mit WASD      |                           | Zustands/Pfeils  |
| vx ===o===  winken [>]  |                           | oder der Ebene   |
+-------------------------+---------------------------+------------------+
| Graph: held v  + Zustand  + Ebene  Ebene: Basis v  Figur zuruecksetzen |
|   [Ueberall]        [Bewegung] ----> [Winken]                          |
|                               <----                                    |
+------------------------------------------------------------------------+
```

* **Graph** (unten links) waehlt einen Animationsgraphen oder legt mit
  *+ Neuer Graph ...* einen an. *Graph mit dieser Figur verbinden* schreibt
  `graph <name>` zur Figur in die Weltdatei; rechts bei der Figur geht das
  auch ueber die Auswahlliste *Graph*.
* **Knotenbild:** Zustaende ziehen; **Umschalt+Ziehen** von einem Zustand
  zu einem anderen legt einen Uebergang an (vom Knoten *Ueberall* auch
  ohne Umschalt). Ziehen im Leeren schiebt die Ansicht, das Mausrad
  zoomt. Beim Oeffnen passt sich die Ansicht dem Graphen an. Klick auf
  einen Pfeil waehlt ihn. *Bearbeiten, Loeschen* (oder `Entf`) loescht.
* **Live:** der laufende Zustand leuchtet gruen, der gerade verlassene
  orange, ein feuernder Uebergang blinkt.
* **Eigenschaften:** Name, Art (Clip, Linie, Flaeche, Motion Matching),
  Animation, Punkte, Aufnahmen mit Haken fuer *benutzen* und *Schleife*,
  Tempo, Schleife, *Als Start*. Fuer Uebergaenge: Blendzeit,
  *Erst gegen Ende wechseln*, Ausloeser, Bedingungen, *Richtung umkehren*.
  Fuer Ebenen: Gewicht, Additiv, Maske, Figur, uebernommene Aufnahmen.
* **Parameter:** Schieber, Schalter und Knoepfe wirken sofort auf die
  Figur.
* **Selbst laufen:** `Tab` schaltet in den Kamera-Modus. Dann laeuft die
  Figur mit `W A S D` relativ zur Kamera (Umschalt rennt), die Maus
  umkreist sie - so prueft man Motion Matching direkt. `Tab` gibt den
  Mauszeiger zurueck. Im Mauszeiger-Modus umkreist die rechte Maus die
  Figur, das Mausrad aendert den Abstand.
* *Datei, Speichern* sichert den Graphen nach
  `src/main/resources/animations/` (beim Entwickeln) oder in den
  Datenordner, zusammen mit der Welt. Rueckgaengig und Wiederholen gelten
  im Bereich *Animation* fuer den Graphen.
* Beim Verlassen des Bereichs steht die Figur wieder an ihrem Platz.

### Tipps

* Blendzeiten 0.15 bis 0.3 s wirken natuerlich; Motion Matching braucht
  keine, es blendet selbst.
* Eine additive Ebene mit `clip -` als Ruhezustand eignet sich fuer
  Sprechen, Atmen oder Treffer-Zucken ueber jeder Bewegung.
* Motion Matching und klassische Zustaende lassen sich mischen:
  Bewegung per Matching, Aktionen (Winken, Springen, Sterben) als Clips.
* Rutschen die Fuesse, fehlt meist passendes Material in der Aufnahme
  (zum Beispiel kein langsames Gehen). Dann Aufnahme ergaenzen oder
  `weights` fuer den Weg erhoehen.

---

## 33. Online und Plattform

Dieses Kapitel macht aus dem Mehrspieler von Kapitel 28 einen Dienst fuer
das Internet: verschluesselte Verbindungen, eine eigene **Vermittlung**
mit Serverliste und Spielersuche, Verbindungen durch Heimrouter,
**dedizierte Server** zum Mieten, **Sprachchat** und die Anbindung an
**Steam** (Erfolge, Workshop, Cloud-Spielstaende).

| Baustein | Paket | macht |
|----------|-------|-------|
| `SecureTransport` | `engine.online` | verschluesselt jede Verbindung, prueft den Server |
| `NatTransport`, `Relay` | `engine.online` | Loecher durch Router stanzen, sonst weiterleiten |
| `PortMapping` | `engine.online` | Port im Heimrouter per UPnP freigeben |
| `Mux`, `NetStack` | `engine.online` | ein UDP-Anschluss fuer Spiel, Sprache und Vermittlung |
| `MasterServer` | `engine.online` | Vermittlung: Serverliste, Spielersuche, Wertung |
| `Matchmaker` | `engine.online` | die Seite des Spiels zur Vermittlung |
| `Ticket`, `Gate` | `engine.online` | Eintrittskarten, nur vermittelte Spieler kommen hinein |
| `ServerHost` | `engine.online` | dedizierter Server mit Konsole und Einstellungsdatei |
| `VoiceChat`, `VoiceRelay` | `engine.voice` | Sprachchat im Spiel und auf dem Server |
| `SpeechCodec` | `engine.voice` | eigener Sprachcodec, 12 bis 32 kbit/s |
| `Platform`, `SteamPlatform`, `LocalPlatform` | `engine.platform` | Steam oder lokaler Ersatz |
| `Achievements`, `Cloud`, `Workshop`, `Saves` | `engine.platform` | Erfolge, Cloud, Mods, Spielstaende |

```
Spiel:     NetClient / NetServer    VoiceChat      Matchmaker
               |                        |               |
Mux:        Kanal 0xE9              Kanal 0xA7      Kanal 0xB0
               \________________________|______________/
SecureTransport:      Handschlag, AES-256-GCM, Schutz vor Wiederholung
NatTransport:         Lochstanzen, Weiterleitung ueber die Vermittlung
UdpTransport:         ein einziger UDP-Anschluss
```

```java
NetStack stack = NetStack.open(0, Identity.load(Path.of("profil/online.key")));
NetClient client = new NetClient(stack.game(), adresse, "Anna");
VoiceChat voice = new VoiceChat(stack.voice(), adresse, audio);
```

Ein `NetStack` ersetzt den `UdpTransport` aus Kapitel 28; `NetServer`
und `NetClient` merken davon nichts.

### Verschluesselte Verbindungen

Jede Verbindung beginnt mit einem Handschlag nach dem Muster
**Noise IK**: X25519-Schluesseltausch, danach verschluesselt
**AES-256-GCM** jedes Paket. Das kostet 25 Byte je Paket und weniger als
eine Mikrosekunde Rechenzeit; ein Handschlag braucht unter einer
Millisekunde.

* **Kein Mittelsmann:** Der Spieler kennt den Schluessel des Servers
  (von der Vermittlung oder aus der Serverliste). Wer sich dazwischen
  schaltet, kann den Handschlag nicht beenden.
* **Kein Mitlesen, kein Faelschen:** Jedes Paket traegt eine Pruefsumme;
  geaenderte oder erfundene Pakete werden verworfen.
* **Keine Wiederholung:** Jedes Paket hat eine Nummer, doppelte fliegen raus.
* **Adresswechsel:** Wechselt der Router mitten im Spiel den Port, laeuft
  die Verbindung weiter.
* **Schutz vor Flut:** Handschlaege sind je Adresse und insgesamt begrenzt.
* **Identitaet:** Jeder Spieler hat einen eigenen Schluessel
  (`Identity`, Datei `profil/online.key`). Daraus entsteht seine Spieler-ID.

```java
SecureTransport secure = stack.secure;
secure.trust(adresse, serverSchluessel);   // Schluessel vorgeben (sicher)
secure.trustOnFirstUse = true;             // oder beim ersten Mal uebernehmen (direktes Beitreten)
secure.serving(true).admission(gate);      // als Server annehmen, Tuersteher pruefen lassen
```

Wer direkt ueber die Adresse beitritt, uebernimmt den Schluessel beim
ersten Kontakt. Ueber die Vermittlung ist der Schluessel immer vorher
bekannt.

### Die Vermittlung (MasterServer)

Die Vermittlung laeuft auf einem kleinen Server im Internet (ein
guenstiger Mietserver reicht) und macht drei Dinge: **Serverliste**,
**Spielersuche** und **Hilfe beim Verbinden**.

```
java -cp agej.jar com.example.engine.online.MasterServer 7800 vermittlung
mvn compile exec:java -Dexec.mainClass=com.example.engine.online.MasterServer
```

Beim ersten Start legt sie `vermittlung/vermittlung.key` an und zeigt,
was in die `online.cfg` des Spiels gehoert:

```
vermittlung spiele.example.de:7800
schluessel 02aeee06...
signatur 7804a94b...
region eu
```

Die `online.cfg` liegt in `src/main/resources/`; eine Datei gleichen
Namens im Arbeitsordner hat Vorrang (praktisch fuer Server).
`-Dagej.vermittlung=adresse:port` ueberschreibt nur die Adresse.

**Spielarten** stehen in `vermittlung/vermittlung.cfg` (Beispiel in
`docs/server/`):

```
spielart arena 1 4 mindestens 1 gastgeber      1 Team zu 4, notfalls weniger
spielart duell 2 1 gastgeber                   1 gegen 1
spielart team 2 2 gastgeber                    2 gegen 2
```

`gastgeber` heisst: Ist kein dedizierter Server frei, wird ein Spieler
selbst zum Gastgeber.

**Spielersuche:**

1. Spieler melden sich mit Spielart und Region an (auch als Gruppe:
   gleicher Gruppencode, alle landen im selben Team).
2. Jede halbe Sekunde bildet die Vermittlung Spiele. Zuerst kommt dran,
   wer am laengsten wartet. Gesucht wird in einem Wertungsfenster, das mit
   der Wartezeit waechst (100 Punkte plus 25 je Sekunde). Nach 30 s darf
   es auch eine andere Region sein.
3. Die Teams werden nach Staerke ausgeglichen.
4. Ein freier **Pool-Server** wird reserviert, sonst wird ein Spieler
   Gastgeber.
5. Jeder bekommt eine **Eintrittskarte**: von der Vermittlung
   unterschrieben, nur fuer ihn, nur fuer diesen Server, 2 Minuten gueltig.
6. Nach dem Spiel meldet der Server das Ergebnis. Die **Wertung** folgt
   dem Glicko-Verfahren: Siege gegen Staerkere zaehlen mehr, neue Spieler
   finden schnell ihre Staerke. Sie wird in `vermittlung/spieler.db`
   gespeichert.

```java
Matchmaker m = new Matchmaker(stack, OnlineConfig.load(), "Anna").events(this);
m.connect();
m.search("arena", "", 1);                 // Spielart, Gruppencode, Gruppengroesse
m.refresh("arena", "");                   // Serverliste holen, m.servers()
m.join(eintrag);                          // aus der Liste beitreten
m.host("Annas Runde", "arena", "default", 8, false, false, false, null);   // eigenes Spiel anbieten

public void found(Matchmaker m, Matchmaker.Found f) {
    SocketAddress server = m.connect(f); // Schluessel, Karte und Router-Hilfe vorbereiten
    client = new NetClient(stack.game(), server, "Anna");
}
```

Die Serverliste fragt jeden dedizierten Server zusaetzlich direkt an und
zeigt den echten Ping.

### Verbindung durch Router (NAT)

Zu Hause steckt jeder Rechner hinter einem Router, der Anfragen von
aussen abweist. Die Vermittlung hilft so:

1. Beide Seiten reden schon mit der Vermittlung; sie kennt ihre
   oeffentlichen Adressen (und die Adressen im eigenen Netz).
2. Sie stellt beide einander vor. Beide schicken gleichzeitig kleine
   Pakete an alle Adressen des anderen. Dadurch oeffnen beide Router
   den Weg (**Lochstanzen**), meist in unter einer Sekunde.
3. Klappt das nach 2,5 s nicht (manche Firmen- oder Mobilfunknetze),
   laufen die Pakete ueber die Vermittlung (**Weiterleitung**). Auch dann
   bleiben sie Ende-zu-Ende verschluesselt; die Vermittlung sieht nur
   Datensalat und begrenzt die Bandbreite je Paar.

Wer zu Hause dauerhaft einen Server anbietet, kann den Port auch direkt
im Router oeffnen lassen (UPnP):

```java
PortMapping freigabe = PortMapping.open(7790, "AGEJ Arena");
freigabe.state();             // SEARCHING, OPEN, FAILED
freigabe.externalAddress();   // z. B. 203.0.113.7:7790
freigabe.close();             // beim Beenden wieder schliessen
```

Zum Testen stellt `SimulatedNetwork` Router nach:
`netz.behindNat("192.168.1.10", 5000, "router-a", false)` (Heimrouter)
oder mit `true` einen strengen Router, bei dem nur die Weiterleitung hilft.

### Dedizierte Server

`ServerHost` macht aus Spielregeln einen Server ohne Fenster: Einstellungs-
datei, Konsole, Anmeldung bei der Vermittlung, Reservierungen,
Eintrittskarten, Sprach-Weiterleitung und auf Wunsch UPnP.

```java
public final class MeinServer implements ServerHost.Rules {
    public void start(ServerHost host, NetServer server) { ... Welt laden, Ereignisse setzen ... }
    public void reserved(ServerHost host, String spiel, String art, int spieler) { ... neue Runde ... }
    public void update(ServerHost host, float dt) { ... bei Rundenende: host.finish(punkteTeam0, punkteTeam1) ... }
}
new ServerHost(ServerHost.Config.load(Path.of("server.cfg"), args), OnlineConfig.load()).run(new MeinServer());
```

Die Arena bringt ihren Server mit:

```
java -Djava.awt.headless=true -cp agej.jar com.example.game.arena.ArenaServer --name "Arena 1" --pool ja
mvn compile exec:java -Dexec.mainClass=com.example.game.arena.ArenaServer -Dexec.args="--port 7791"
```

| Einstellung | Bedeutung |
|-------------|-----------|
| `name`, `port`, `spieler`, `spielart`, `karte`, `region` | wie sie klingen |
| `liste ja` | in der Serverliste zeigen |
| `pool ja` | nur fuer die Spielersuche, die Vermittlung teilt Spiele zu |
| `offen ja` | Beitritt auch direkt ueber die Adresse |
| `passwort <text>` | Passwort fuer direktes Beitreten (Spieler: `stack.secure.hello(adresse, passwort.getBytes(UTF_8))`) |
| `upnp ja` | Port im Heimrouter freigeben |
| `takt 60` | Takte je Sekunde |
| `schluessel server.key` | Schluesseldatei des Servers |

Konsole: `status`, `sage <text>`, `raus <name>`, `ende`. In
`docs/server/` liegen Beispiele fuer `server.cfg`, `vermittlung.cfg` und
systemd-Dienste fuer Linux-Mietserver (Server und Vermittlung starten
dann mit dem Rechner und nach einem Absturz neu). Freizugeben sind nur
die UDP-Ports (Standard 7790 fuer Spiele, 7800 fuer die Vermittlung).

### Sprachchat

```java
VoiceChat voice = new VoiceChat(stack.voice(), server, audio);
voice.start();                            // Mikrofon oeffnen
voice.mode = VoiceChat.Mode.PUSH_TO_TALK; // oder OPEN (spricht bei Stimme), OFF
voice.channel = VoiceChat.TEAM;           // ALL, TEAM oder NEAR (nur wer in der Naehe ist)
voice.push(controls.down("sprechen"));    // Taste V oder Gamepad Zurueck
voice.update(dt, id -> positionVon(id));  // Stimmen kommen aus der Richtung der Figur
voice.mute(id, true);  voice.volume(id, 0.5f);  voice.speaking();
```

Auf dem Server leitet `VoiceRelay` weiter (bei `ServerHost` automatisch):
nur an das eigene Team, nur in Hoerweite oder an alle, mit Obergrenze je
Sprecher. Der Server entpackt nichts und kostet deshalb kaum Rechenzeit.

**So klingt es gut:**

* **Eigener Codec** (`SpeechCodec`, reines Java): 16 kHz Breitband,
  Rahmen zu 16 ms, 12 bis 32 kbit/s (Standard 16). Er arbeitet mit einer
  Frequenzzerlegung (MDCT), Baendern wie das Gehoer und einem
  arithmetischen Coder. Leere Baender fuellt er mit passendem Rauschen,
  damit nichts blechern klingt. Packen und Entpacken eines Rahmens
  brauchen zusammen etwa 0,1 bis 0,2 ms.
* **Aufbereitung:** Hochpass gegen Brummen, automatische Lautstaerke,
  Erkennung von Sprache mit Nachlauf (sendet nichts in Pausen).
* **Jitterpuffer:** Pakete kommen verschieden schnell an. Der Puffer
  wartet so wenig wie moeglich und passt sich dem Netz an (2 bis 10 Rahmen).
  Fehlende Rahmen werden weich ueberbrueckt; beim Loslassen der Taste
  endet die Stimme sauber.
* Sprache laeuft ueber den Kanal **SPEECH** des Mischers und senkt die
  Musik kurz ab.
* Ein Echofilter fehlt: Mit Lautsprechern im offenen Modus hoeren die
  anderen sich selbst. Kopfhoerer oder Sprechtaste verwenden.

### Plattform: Steam und der lokale Ersatz

`Game` startet die Plattform von selbst (`platform`) und ruft sie jedes
Bild auf. Ohne Steam laeuft alles gleich weiter mit `LocalPlatform`:
Erfolge, Cloud und Mods liegen dann im Ordner `profil/`.

**Steam einschalten:**

1. In Steamworks die App anlegen, dort Erfolge und Werte eintragen
   (gleiche IDs wie in `erfolge.cfg`).
2. `src/main/resources/plattform.cfg`: `steam_app 480` (480 ist die
   Test-App "Spacewar" von Valve; spaeter die eigene App-ID).
3. Aus dem Steamworks-SDK `redistributable_bin/win64/steam_api64.dll`
   (Linux: `libsteam_api.so`, macOS: `libsteam_api.dylib`) neben das Spiel
   legen, beim Entwickeln in den Projektordner.
4. Steam starten, Spiel starten. In der Konsole steht
   `Steam verbunden: <Name>`.

Beim Entwickeln schreibt die Engine `steam_appid.txt` selbst. Im
fertigen Spiel (`agej.installiert`) startet sie das Spiel ueber Steam
neu, wenn es ohne Steam geoeffnet wurde. Die Anbindung ruft die
Steam-Bibliothek direkt ueber LWJGL auf (`libffi`); es braucht keine
weitere Java-Bibliothek. Fehlt Steam, meldet die Konsole den Grund und das
Spiel laeuft lokal weiter.

**Erfolge:**

```
# src/main/resources/erfolge.cfg
erfolg ERSTE_WELLE wellen 1        schaltet frei, sobald der Wert "wellen" 1 erreicht
erfolg JAEGER gegner 50
erfolg ONLINE                      nur von Hand
```

```java
Achievements erfolge = platform.achievements();
erfolge.add("gegner", 1);          // Wert hochzaehlen (Steam: Statistik)
erfolge.unlock("ONLINE");          // von Hand freischalten
erfolge.progress("JAEGER", 25, 50);   // Steam zeigt den Fortschritt an
```

Namen stehen in den Sprachdateien (`erfolg.ONLINE=Gemeinsam stark`).
Ohne Steam zeigt die Engine oben rechts eine Einblendung; Steam zeigt
seine eigene.

**Cloud-Spielstaende:**

```java
spielstand.save("platz1");         // lokal und in die Cloud
spielstand.load("platz1");         // der neuere Stand gewinnt
Saves.write(platform, "platz1", bytes);   Saves.read(platform, "platz1");
platform.cloud().files();
```

**Workshop:**

```java
platform.workshop().mount();       // abonnierte Inhalte einhaengen: Welten, Modelle,
                                   // Bauteile, Animationen werden wie eigene Dateien gefunden
Workshop.Publish neu = new Workshop.Publish();
neu.folder = Path.of("meinmod");  neu.title = "Wuestenkarte";  neu.tags = List.of("Karte");
Workshop.Upload upload = platform.workshop().publish(neu);   // upload.progress, upload.state
```

Ein Mod ist ein Ordner mit derselben Struktur wie `src/main/resources`
(`worlds/`, `models/`, `prefabs/` ...) und optional einer `mod.txt` (erste
Zeile = Titel). Ohne Steam liegen Mods in `profil/mods/`.

**Steam Deck:** `platform.steamDeck()` erkennt das Geraet. Beim ersten
Start waehlt die Engine dann 1280x800, Vollbild und die mittlere
Grafikstufe. Das Gamepad ist schon belegt.

### Und Konsolen?

PlayStation, Xbox und Switch lassen nur die Werkzeuge ihrer Hersteller
zu, meist C++, und das nur nach Vertrag. Eine offizielle
Java-Laufzeit gibt es dort nicht, und JIT-Compiler (wie in Java) sind in
der Regel verboten. Ein Java-Spiel muesste fuer Konsolen im Kern neu
geschrieben oder mit einem eigenen Werkzeug nach C++ uebersetzt werden.
AGEJ zielt deshalb auf **Windows, Linux und macOS** sowie auf das
**Steam Deck** und andere PC-Handhelds. Dort laeuft dasselbe Jar.

### Pruefungen

`OnlineTest` spielt alles mit `SimulatedNetwork` durch: Handschlag,
Faelschungen, falscher Serverschluessel, Abweisung, Heimrouter
(direkt), strenger Router (Weiterleitung), Spielersuche mit Gastgeber
und Wertung, Pool-Server mit zwei Teams, UPnP gegen einen nachgebauten
Router. `VoiceTest` prueft den Codec (Datenrate, Klang, Verluste), die
Spracherkennung und Teamfunk mit und ohne Paketverlust. `PlatformTest`
prueft Erfolge, Cloud, Spielstaende und Workshop. Mit
`-Dagej.steam.bibliothek=<datei>` laeuft der Steam-Teil gegen eine
nachgebaute Steam-Bibliothek.

---

## 34. Testwelt: Wetter, Regen und gewachsene Pflanzen

Die Testwelt ist eine kleine Landschaft von 256 x 256 m, nur zum
Ausprobieren: Wiese mit Kiesweg, ein See, ein Mischwald aus Fichten und
Buchen, eine Felskuppe, Buesche und Steine. Tag und Nacht, Wolken,
Regen und Gewitter lassen sich mit der Maus umschalten.

![Testwelt](testwelt.png)

*Von links oben: Kiesweg am Vormittag, See am Nachmittag, Mischwald,
Felskuppe, Regen am See, Abendsonne im Wald, Gewitter in der
Daemmerung, Sternennacht mit Mond.*

```
mvn compile exec:java -Dexec.mainClass=com.example.game.TestweltMain
mvn compile exec:java -Dexec.mainClass=com.example.game.TestweltMain -Dexec.args=landschaft
```

Ohne Angabe laedt sie `testgebiet`; jede andere Welt geht auch.

### Bedienung

Links oben steht ein Bedienfeld. **Tab** schaltet zwischen Mauszeiger
(Feld bedienen) und Umsehen (Maus dreht die Kamera) um; Esc gibt den
Mauszeiger ebenfalls frei.

| Taste | wirkt |
|-------|-------|
| W A S D | laufen, beim Fliegen in Blickrichtung |
| Leertaste / Strg | springen / ducken, beim Fliegen hoch / runter |
| Umschalt | schneller |
| 1 bis 6 | Wetter: klar, heiter, wolkig, bedeckt, Regen, Gewitter |
| Pfeiltasten | Uhrzeit eine Stunde vor oder zurueck |
| T | Zeitraffer: ein Tag in 2 Minuten |
| F | Fliegen an oder aus |
| H | Bedienfeld aus- und einblenden |

Im Feld: Schieber fuer die Uhrzeit, Knoepfe fuer das Wetter, *Wetter
wechselt von selbst*, *Schnelle Uebergaenge* (Sekunden statt knapp
einer Minute), *Fliegen*, *Leistung anzeigen*, *Einstellungen* (alle
Grafikstufen aus Kapitel 27) und *Beenden*.

### Das Wetter

```java
Weather wetter = new Weather(Weather.Kind.FAIR);
scene.weather = wetter;           // ab jetzt steuert es Wolken, Regen, Wind und Nebel

wetter.set(Weather.Kind.RAIN);    // wechselt langsam (wetter.change Sekunden, Standard 40)
wetter.now(Weather.Kind.CLEAR);   // sofort
wetter.cycle = 5;                 // alle etwa 5 Minuten ein neues, passendes Wetter; 0 = aus
wetter.kind();                    // das gewuenschte Wetter
wetter.settled();                 // true, wenn der Uebergang fertig ist
```

In der Weltdatei:

```
weather regen            Regen von Anfang an
weather heiter 6         heiter, wechselt alle etwa 6 Minuten
weather wolkig 0 10      wolkig, Uebergaenge dauern 10 Sekunden
```

| Art | Name | Wolken | grauer Himmel | Regen | Wind |
|-----|------|--------|---------------|-------|------|
| `CLEAR` | klar | kaum | nein | nein | schwach |
| `FAIR` | heiter | einzelne | nein | nein | normal |
| `CLOUDY` | wolkig | viele | etwas | nein | etwas mehr |
| `OVERCAST` | bedeckt | geschlossen | ja | nein | mehr |
| `RAIN` | regen | geschlossen | ja | kraeftig | mehr |
| `STORM` | gewitter | geschlossen, dunkel | ja | Wolkenbruch | Sturm mit Boeen, Blitze |

Was das Wetter jedes Bild veraendert (`Scene`):

* `clouds` - wie viel Himmel die Wolken bedecken.
* `overcast` - graue Wolkendecke: das Sonnenlicht wird schwach und
  weich (keine harten Glanzpunkte mehr), das Himmelslicht wird grau und
  kommt von oben, der Dunst am Horizont wird grau, Sonne, Mond und
  Sterne verschwinden hinter der Decke.
* `rain` - wie stark es gerade faellt.
* `wetness` - wie nass die Welt ist. Sie steigt im Regen in etwa einer
  Minute und trocknet danach in einigen Minuten, in der Sonne schneller.
  Nasse Flaechen werden dunkler und glaenzen; auf flachem Boden bilden
  sich Pfuetzen, die den Himmel spiegeln.
* `wind` und `fog` - Grundwerte aus der Welt, vom Wetter verstaerkt.
* `lightning` - Helligkeit eines Blitzes (Himmel, Wolken, Gelaende und
  Wasser leuchten kurz auf, mehrfach flackernd).

Der Tag laeuft dabei weiter: Regen am Abend ist dunkler als mittags,
nachts leuchten Blitze die Wolken von innen an.

### Wie Regen gezeichnet wird

* **Tropfen:** bis zu 32 000 Striche in einem Kasten von 28 x 18 x 28 m
  rund um die Kamera. Sie fallen in der Welt (nicht mit der Kamera),
  der Wind treibt sie schraeg, ferne Tropfen werden duenner und
  blasser, gegen die Sonne blitzen sie auf. Die Grafikkarte rechnet
  alles selbst aus - es gibt keine Tropfen im Speicher.
* **Spritzer:** kleine Kronen dort, wo Tropfen auf den Boden fallen
  (im hohen Gras sieht man sie kaum - wie in echt).
* **Ringe:** auf Wasser und in Pfuetzen breiten sich Ringe aus.
* **Kantenglaettung:** Regen, Teilchen und Durchsichtiges markieren
  sich fuer die Kantenglaettung (TAA) als "beweglich", damit schnelle,
  duenne Striche nicht verwischen.
* **Ton:** `sounds/regen.wav` laeuft leiser oder lauter mit dem Regen,
  Donner (`donner_nah.wav`, `donner_fern.wav`) kommt je nach Abstand
  des Blitzes mit der Schallgeschwindigkeit verspaetet. `Game` spielt
  das von selbst ab.
* Die Menge der Tropfen folgt der Grafikeinstellung *Gras*
  (`renderer.rainAmount(...)` stellt sie direkt ein).

Regen faellt ueberall - auch in Hoehlen und Haeusern. Welten mit
Innenraeumen sollten dort kein Regenwetter einstellen.

### Gewachsene Baeume

`Trees` laesst Baeume wachsen: Stamm mit Wurzelanlauf, Hauptaeste,
Seitenaeste und Zweige, dazu Blattkarten (Laubbaum, Busch) oder
Nadelzweige (Fichte). Holz und Laub sind zwei Formen, damit sie
verschiedene Materialien bekommen; gleicher Samen und gleiche Hoehe
ergeben denselben Baum.

```java
Mesh holz = Trees.wood(Trees.Kind.BROADLEAF, 3, 15.0f);      // Art, Samen, Hoehe (0 = Standard)
Mesh laub = Trees.foliage(Trees.Kind.BROADLEAF, 3, 15.0f);
Mesh fichte = Trees.wood(Trees.Kind.SPRUCE, 1, 20.0f);
Mesh nadeln = Trees.foliage(Trees.Kind.SPRUCE, 1, 20.0f);
Mesh busch = Trees.foliage(Trees.Kind.BUSH, 2, 1.8f);
Mesh brocken = Plants.boulder(4);                            // Fels mit Bruchflaechen, etwa 1,5 m
```

| Art | Standardhoehe | Aussehen |
|-----|---------------|----------|
| `BROADLEAF` | 13 m | Buche/Linde: runde Krone, 600 bis 800 Blattkarten |
| `SPRUCE` | 18 m | Fichte: Quirle, haengende Zweige, unten duerre Aeste |
| `BUSH` | 1,6 m | dichter Busch aus Zweigen und Blattkarten |

In der Weltdatei:

```
material laub   1 1 1   0.0 0.75
texture pflanzen/laub
cutout 0.4
sway 0.0012
translucency 0.35

mesh buche  tree 1 15
mesh buchel treeleaves 1 15
plant buche buchenrinde 14   -128 -128 128 20   1   0.85 1.15   7 30
with  buchel laub
solid 0.35 6
```

* Holz und Laub brauchen **dasselbe** `sway`, sonst loesen sich die
  Blaetter im Wind von den Aesten.
* Die Blattkarten tragen gerundete Normalen der ganzen Krone; so wirkt
  die Krone von weitem wie ein Ganzes und nicht wie viele Zettel.
* Viele gleiche Baeume werden gebuendelt und bekommen Detailstufen
  (Kapitel 24). Drei bis vier Samen je Art reichen fuer einen Wald.

### Texturen

Alle Texturen der Landschaft sind erzeugt (keine Fotos) und liegen mit
Farbe, Normalen, Hoehe und ORM (Verdeckung, Rauheit, Metall) in
`textures/`:

| Ordner | Inhalt |
|--------|--------|
| `gelaende/wiese` | Gras mit trockenen Stellen und Bluemchen |
| `gelaende/waldboden` | Laub, Nadeln, Zweige und Moos |
| `gelaende/kies` | runde Kiesel in Sand |
| `gelaende/fels` | Bruchflaechen, Flechten, Moos in Rissen |
| `pflanzen/rinde` | tief gefurchte Rinde (Eiche) |
| `pflanzen/rinde_buche` | glatte graue Buchenrinde |
| `pflanzen/rinde_fichte` | schuppige Fichtenrinde |
| `pflanzen/laub` | Zweig mit Blaettern, ausgeschnitten |
| `pflanzen/nadeln` | Fichtenzweig, ausgeschnitten |

### Ein eigenes Testgebiet

Die Testwelt besteht aus drei Dateien:

```
worlds/testgebiet.world          Himmel, Wetter, Materialien, Pflanzen, Toene
worlds/testgebiet/hoehe.png      Hoehenbild, 513 x 513, 16 Bit (0,5 m je Punkt, 40 m hoch)
worlds/testgebiet/farben.png     Bodenarten als RGBA: Wiese, Waldboden, Kies, Fels
```

Wer das Gelaende aendern will, malt die beiden Bilder in einem
Malprogramm um oder benutzt den Bereich *Formen* im Editor
(Kapitel 31) - `terrainpaint` uebernimmt die Farben, `plant ... <bodenart>`
setzt Baeume nur dorthin, wo die Bodenart ueberwiegt.

---

## 35. Formen, Erweiterungen und Oberflaechen-Editor

Dieses Kapitel beschreibt drei Werkzeuge des Editors:

- Der Pinsel wirkt auf das Gelaende und auf **jedes Objekt**.
- Objekte bekommen **Erweiterungen** wie Gras oder Rauch, aehnlich den Modifiern in Blender.
- Menues und Anzeigen baut man im **Oberflaechen-Editor** per Ziehen und Ablegen.

Ausserdem ist der Editor noch etwas kompakter geworden (`uiDensity 0.7`).
Fuer kleine Schrift gibt es eine dritte, feine Zeichenkarte, damit sie
scharf bleibt.

| Werkzeug | Aufruf | Ergebnis in den Dateien |
|----------|--------|-------------------------|
| Objekte formen | Bereich *Formen*, auf ein Objekt pinseln | `mesh <name> obj /worlds/<welt>_<name>.obj` und die OBJ-Datei |
| Leeres Gelaende | Bereich *Formen*, *Gelaende anlegen* | `terrain 257 1 20 <samen> leer` |
| Erweiterungen | Bereich *Welt*, Objekt waehlen, *+ Streuen* / *+ Ausstossen* | Zeile `addon ...` unter dem Objekt |
| Oberflaechen | Bereich *Oberflaeche* | `/ui/<name>.ui` |

### Objekte formen

Im Bereich *Formen* zeigt die erste Zeile rechts, worauf der Pinsel gerade
zeigt: "Pinsel auf: Gelaende" oder "Pinsel auf: Objekt kiste". Es gelten
dieselben Werkzeuge wie beim Gelaende:

| Werkzeug | Wirkung auf Objekte |
|----------|---------------------|
| Heben / Senken | drueckt die Oberflaeche entlang der Flaechenrichtung nach aussen oder innen |
| Glaetten | mittelt jeden Punkt mit seinen Nachbarn |
| Ebnen | zieht auf die Ebene, an der der Strich begann |
| Aufrauen | legt Unebenheiten auf (Stein, Rinde, Erde) |
| Malen | nur fuer das Gelaende |

Beim ersten Strich auf ein Objekt passiert Folgendes:

1. Die Form wird fein unterteilt, auf etwa 16 000 bis 50 000 Dreiecke. Die Unterteilung folgt den Rundungen, eine Kugel bleibt rund.
2. Das Objekt bekommt eine eigene Form: `mesh kugel_form obj /worlds/default_kugel_form.obj`.
3. Beim Speichern (`Strg+S`) schreibt der Editor die OBJ-Datei neben die Weltdatei.

Jeder Strich ist ein Schritt fuer `Strg+Z`. Weitere Hilfen:

- **Nur ausgewaehlte Objekte formen:** Der Pinsel trifft dann nur die im Bereich *Welt* gewaehlten Objekte, nie das Gelaende.
- **Gewaehltes Objekt feiner unterteilen:** vervierfacht die Dreiecke fuer feinere Details, hoechstens 200 000.
- **Kleine Pinsel:** Die Pinselgroesse geht bis 5 cm hinunter, `Umschalt+Mausrad` aendert sie.

Im eigenen Code geht das auch:

```java
Mesh fein = MeshBrush.refine(Mesh.sphere(16, 24));   // unterteilen
MeshBrush pinsel = new MeshBrush(fein);
TerrainBrush einstellung = new TerrainBrush();        // Werkzeug, Groesse, Staerke, Haerte
einstellung.mode = TerrainBrush.Mode.RAISE;
pinsel.begin(treffer, 0.2f, einstellung);
pinsel.apply(treffer, 0.2f, einstellung, dt);        // Punkte in Objektkoordinaten
MeshBrush.Stroke strich = pinsel.end();              // strich.undo() / strich.redo()
pinsel.writeObj(Path.of("fels.obj"));
```

### Leeres Gelaende

Neue Gelaende sind jetzt standardmaessig **leer und eben** (Form `leer`).
Man formt alles selbst mit Heben, Senken, Glaetten und Aufrauen. Kies
erscheint automatisch erst in Senken unter -0,5 m, Fels an steilen
Haengen. Die frueheren Formen (Huegelland, Gebirge, ...) stehen weiter als
Vorlagen in der Liste.

```
terrain 257 1 20 7 leer          256 x 256 m, alles auf Hoehe 0
```

### Erweiterungen (addon)

Eine Erweiterung haengt an einem Objekt (`object`) oder einer Figur
(`model`) und wird mit ihm geladen, verschoben und geloescht. Im Editor
steht sie im Eigenschaftsfenster unter **Erweiterungen**:

- **+ Streuen / + Ausstossen** fuegen eine Erweiterung hinzu.
- **►** klappt die Einstellungen auf.
- Der **Haken** schaltet sie aus, ohne die Werte zu verlieren.
- **▲ ▼** aendern die Reihenfolge, **×** entfernt sie.

Jede Aenderung ist sofort in der Welt zu sehen. Rauch und Feuer laufen
auch im Editor, nicht erst beim Spielen.

In der Weltdatei steht eine Erweiterung als Zeile mit Einstellungen der
Form `name=wert`. Nicht genannte Werte kommen aus passenden Vorgaben, zum
Beispiel hat `art=feuer` von selbst 60 Teilchen je Sekunde und Licht:

```
object huegel wiese 0 0 0 huegel
scale 3
addon streuen art=gras dichte=80 groesse=0.35 farbe=0.3,0.46,0.16
addon streuen art=steine dichte=0.5 neigung=60
object wuerfel stein 4 0.5 2 ofen
addon ausstossen art=feuer
addon ausstossen art=rauch versatz=0,0.8,0
```

Die Reihenfolge der Zeilen unter dem Objekt ist egal. Erweiterungen werden
erst gebaut, wenn `rotate` und `scale` feststehen.

**Streuen** verteilt Teile auf der Oberflaeche des Objekts, je nach Flaeche:

| Einstellung | Bedeutung | Standard |
|-------------|-----------|----------|
| `art` | `gras`, `blumen`, `steine`, `buesche`, `eigene` | gras |
| `dichte` | Gras: Halme je m², sonst Stueck je m² | je nach Art (Gras 80, Steine 0,6) |
| `groesse` | Hoehe bzw. Durchmesser in Metern | je nach Art |
| `zufall` | Streuung der Groesse, 0 bis 1 | 0,35 |
| `neigung` | nur auf Flaechen, die hoechstens so steil sind (Grad) | 35 (Steine 60) |
| `farbe` | r,g,b | je nach Art |
| `wind` | wie stark es sich im Wind wiegt | 0,5 |
| `samen` | andere Verteilung bei gleicher Einstellung | 1 |
| `form`, `material` | bei `art=eigene`: Namen aus der Weltdatei | - |

Gras und Blumen sind Bueschel mit mehreren Halmen und doppelseitigem,
durchscheinendem Material. Pro Objekt entstehen hoechstens 8000 Teile,
gleiche Formen teilen sich Speicher und Zeichenaufrufe.

**Ausstossen** laesst Teilchen aus dem Objekt kommen:

| Einstellung | Bedeutung | Standard |
|-------------|-----------|----------|
| `art` | `rauch`, `feuer`, `funken`, `staub`, `blaetter`, `glut` | rauch |
| `menge` | Teilchen je Sekunde | je nach Art |
| `tempo`, `richtung` | Anfangstempo in m/s, Richtung x,y,z | je nach Art |
| `streuung` | wie sehr die Richtung zufaellig abweicht | je nach Art |
| `groesse`, `dauer` | Groesse in Metern, Lebensdauer in Sekunden | je nach Art |
| `farbe` | r,g,b | je nach Art |
| `quelle` | `mitte`, `oben` (Oberseite) oder `oberflaeche` (ueberall) | Feuer, Rauch, Funken: oben |
| `versatz` | Verschiebung x,y,z vom Objekt | 0,0,0 |
| `licht` | 1 = wirft flackerndes Licht | Feuer: 1 |

`staub` (auch fuer Schnee) schwebt langsam und wird von Sonne und Lampen
beleuchtet. `blaetter` fallen trudelnd, drehen sich und bleiben am Boden
liegen.

#### Eigene Erweiterungen (wie ein Plugin)

Ein Spiel kann eigene Arten anmelden. Sie erscheinen dann im Editor wie
die eingebauten: mit Knopf, Reglern, Auswahllisten und Farbfeldern.

```java
public final class Wackeln implements Addon {
    public static final AddonType TYPE = new AddonType("wackeln", Wackeln::new,
            Setting.number("staerke", 0.0f, 30.0f, 8.0f).title("Stärke (Grad)"),
            Setting.number("tempo", 0.1f, 10.0f, 2.0f).title("Tempo"))
            .title("Wackeln").tip("Lässt das Objekt hin und her kippen.");

    private final Node node;
    private final float staerke;
    private final float tempo;
    private float zeit;

    private Wackeln(Place ort, Values werte) {
        node = ort.parts.get(0);
        staerke = werte.number("staerke");
        tempo = werte.number("tempo");
    }

    @Override
    public void update(float dt) {
        zeit += dt;
        node.rotation(0.0f, 0.0f, (float) Math.sin(zeit * tempo) * staerke);
    }
}

Addons.register(Wackeln.TYPE);          // einmal, z. B. im Konstruktor des Spiels oder Editors
```

| Baustein | Aufgabe |
|----------|---------|
| `AddonType(name, macher, einstellungen...)` | Art mit Wort fuer die Weltdatei; `title`, `tip`, `presets` fuer Vorgaben je nach Art |
| `Setting.number / whole / choice / color / vector / toggle / mesh / material / text` | Einstellungen; der Editor baut daraus Regler, Listen, Farbfelder und Zahlenfelder |
| `Place` | wo die Erweiterung haengt: `world`, `parts` (Teile), `position`, `surface(anzahl, samen, neigung)`, `area(neigung)`, `shape(schluessel, ...)` fuer geteilte Formen |
| `Values` | die Werte aus der Zeile: `number`, `whole`, `color`, `vector`, `on`, `choice`, `enabled()` |
| `Addon.update(dt)` | wird jedes Bild im Spiel aufgerufen (optional) |

### Oberflaechen-Editor

Der Bereich **Oberflaeche** (oben rechts neben *Zeitleiste*) ist ein
kleines Figma fuer Spiel-Oberflaechen:

- **Links:** Datei (Neu, Oeffnen, Speichern), die **Bausteine** und die **Ebenen** als Baum.
- **Mitte:** die Zeichenflaeche in Spielgroesse (Standard 1920 x 1080), dargestellt mit dem Aussehen des Spiels.
- **Rechts:** die Eigenschaften des gewaehlten Teils.

| Baustein | im Spiel | wichtige Eigenschaften |
|----------|----------|------------------------|
| Rahmen | `Box` | Flaeche, Rand, Randbreite, Inhalt abschneiden; nimmt andere Teile auf |
| Text | `Label` | Text, Schriftgroesse, Textfarbe, Ausrichtung, Zeilen umbrechen |
| Knopf | `Button` | Text, Schriftgroesse, Flaeche, Textfarbe, Rand |
| Bild | `Picture` | Pfad unter `/textures/`, Toenung, Seitenverhaeltnis halten |
| Haken | `Checkbox` | Text, angehakt |
| Regler | `Slider` | Text, Min, Max, Wert, Schritt |
| Eingabe | `TextField` | Vorgabe, Platzhalter |
| Auswahl | `Dropdown` | Text, Optionen (`Leicht|Mittel|Schwer`), Wert |

Bedienung:

| Aktion | Wirkung |
|--------|---------|
| Baustein auf die Flaeche ziehen | legt ihn dort ab, in den Rahmen unter dem Mauszeiger |
| Baustein anklicken | legt ihn in die Mitte |
| Klick / Ziehen | waehlen / verschieben |
| weisse Griffe | Groesse aendern |
| rosa Linien | Kante oder Mitte fluchtet mit Rahmen oder Nachbarn (rastet ein) |
| Mausrad / rechte Maus / Leertaste+Ziehen | zoomen / Ansicht schieben |
| Pfeiltasten (mit Umschalt) | 1 (10) Punkte schieben |
| `Strg+D`, `Strg+C`, `Strg+V`, `Entf` | verdoppeln, kopieren, einfuegen, loeschen |
| `Strg+Z`, `Strg+Y`, `Strg+S` | rueckgaengig, wiederholen, speichern |
| `Strg+0`, `Strg+1` | einpassen, 100 % |

**Anker** legen fest, was bei anderen Bildschirmgroessen passiert:

| waagerecht / senkrecht | Wirkung |
|------------------------|---------|
| Links / Oben | Abstand zum linken bzw. oberen Rand bleibt |
| Rechts / Unten | klebt am rechten bzw. unteren Rand (Punkteanzeige oben rechts) |
| Mitte | bleibt mittig (Hauptmenue) |
| Strecken | waechst mit (Leiste ueber die ganze Breite, Hintergrund) |
| Skalieren | Lage und Groesse wachsen anteilig mit |

Rechts unten steht immer die passende Zeile Code fuer das gewaehlte Teil,
zum Beispiel `ui.onPress("spielen", () -> ...);`. Ohne Auswahl stellt man
die Grundflaeche ein. Mit *Spielszene dahinter zeigen* sieht man, wie eine
Anzeige ueber der Welt wirkt.

#### Die Datei

Die Datei ist Text, eine Zeile je Teil. Die Reihenfolge ist die
Zeichenreihenfolge, ein Rahmen steht vor seinen Kindern:

```
# Oberflaeche hauptmenue
oberflaeche 1920 1080
rahmen menue 700 250 520 580 anker=mitte,mitte farbe=#14171EE6 rand=#2E3440
text titel 40 36 440 64 in=menue anker=strecken,oben text="Mein Spiel" schrift=48 ausrichtung=mitte
knopf spielen 100 176 320 56 in=menue anker=mitte,oben text=Spielen farbe=#2B5C9E textfarbe=#FFFFFF
regler lautstaerke 100 412 320 52 in=menue anker=mitte,oben text=Lautstärke min=0 max=1 wert=0.8
```

- **Aufbau:** `<art> <name> <x> <y> <breite> <hoehe>`. `x` und `y` zaehlen im Rahmen (`in=`).
- **Farben:** `#RRGGBB` oder `#RRGGBBAA`, wobei AA die Deckkraft ist.
- **Texte mit Leerzeichen** stehen in Anfuehrungszeichen.
- **Sprachschluessel:** Ein Text mit `@` vorne ist ein Schluessel, zum Beispiel `text=@menue.start`.
- **Fehler** nennen die Zeile. `mvn package -Pbacken` prueft alle Oberflaechen mit.
- **Neuladen:** Aendert man die Datei, waehrend das Spiel laeuft, laedt es sie neu. Verbundene Funktionen bleiben dabei erhalten.

#### Im Code benutzen

```java
@Override
protected void start() {
    Layout menue = layout("hauptmenue");              // laden und anzeigen
    Layout anzeige = layout("anzeige").hide();

    menue.onPress("spielen", () -> { menue.hide(); anzeige.show(); });
    menue.onPress("beenden", this::quit);
    menue.onChange("lautstaerke", audio::master);
    menue.onToggle("vollbild", an -> { graphics.mode = an ? Window.Mode.FULLSCREEN : Window.Mode.WINDOW; applyGraphics(); });
}

@Override
protected void update(float dt) {
    anzeige.text("punkte", "Punkte: " + punkte);
    anzeige.size("leben", 388 * leben, 16);          // Lebensbalken
}
```

| Methode | macht |
|---------|-------|
| `layout(name)` | laedt `/ui/<name>.ui` einmal, haengt sie an und gibt sie zurueck |
| `onPress`, `onChange`, `onToggle`, `onSelect`, `onEnter` | verbinden Knopf, Regler, Haken, Auswahl, Eingabe mit einer Funktion |
| `button(n)`, `text(n)`, `slider(n)`, `checkbox(n)`, `field(n)`, `dropdown(n)`, `box(n)`, `picture(n)` | das Teil selbst, fuer alles Weitere |
| `text(n, "...")`, `show(n, an)`, `enable(n, an)`, `move(n, x, y)`, `size(n, b, h)` | schnell aendern |
| `show()`, `hide()`, `toggle()`, `visible()` | die ganze Oberflaeche ein- und ausblenden |
| `reload()` | neu laden, Funktionen bleiben |

Ein falscher Name meldet sofort, welche Teile es gibt, zum Beispiel:
"Oberflaeche hauptmenue hat kein Teil 'start' (hintergrund, menue, titel,
...)". Leere Stellen einer Oberflaeche lassen die Maus durch. Die Kamera
dreht sich also auch dann, wenn eine Anzeige sichtbar ist.

Das Beispiel `game.menue.MenueDemo` zeigt beides zusammen:
`mvn compile exec:java -Dexec.mainClass=com.example.game.MenueDemoMain`.

---

## 36. Wenn etwas nicht geht

### Grafikwaechter: Treiberfehler abfangen

Grafiktreiber unterscheiden sich. Was auf einer Karte laeuft, kann auf
einer anderen den Fehler `GL_INVALID_OPERATION` ausloesen. Die Folge sind
dann fehlende Teile, zum Beispiel keine Baeume. Deshalb prueft die Engine
in den ersten 900 Bildern nach jedem Zeichenabschnitt, ob der Treiber
einen Fehler meldet.

| Stufe | Was abgeschaltet ist | wann |
|-------|----------------------|------|
| voll | nichts | Standard |
| einfach | GPU-Verdeckung, Textur-Rueckmeldung, Dauerpuffer | beim ersten Fehler sofort, ohne Neustart; Intel-Grafik unter Windows startet gleich hier |
| sicher | zusaetzlich Texturkompression und Shaderspeicher | wenn in "einfach" weiter Fehler kommen, ab dem naechsten Start |
| grund | alles wie OpenGL 3.3 | wenn auch "sicher" nicht reicht, ab dem naechsten Start |

Die Stufe wird pro Grafiktreiber in `profil/grafik-stufe.txt` gemerkt.
Nach einem Treiberwechsel beginnt die Engine wieder bei "voll". Ausserdem
prueft sie sich in den ersten Bildern selbst:

- **GPU-Verdeckung:** Verschwinden auf der Grafikkarte alle sichtbaren Teile, obwohl der Treiber keinen Fehler meldet, gilt das auch als Fehler.
- **Komprimierte Texturen:** Nimmt der Treiber ein Format nicht an, laedt die Engine die Textur entpackt.
- **Bodentexturen:** Nimmt der Treiber komprimierte Texturfelder nicht an, laedt die Engine sie unkomprimiert. Das geht sofort und ohne Neustart.

| Datei oder Schalter | wofuer |
|---------------------|--------|
| `grafik.log` (im Startordner, installiert `~/.agej`) | Grafikkarte, Treiber, Stufe und jede Meldung mit dem Abschnitt, in dem sie kam, zum Beispiel `[Szene] GL_INVALID_OPERATION ...` |
| `-Dagej.grafik=voll` / `einfach` / `sicher` / `grund` | Stufe erzwingen |
| `profil/grafik-stufe.txt` loeschen | gemerkte Stufe vergessen |
| `-Dagej.pruefen=true` | strenge Pruefung vor jedem Zeichenaufruf: Fehler, zwei Lesertypen auf einer Texturstelle, Schattenleser ohne Tiefenvergleich. Langsam, nur zum Suchen |
| `-Dagej.debug=true` | alle Treibermeldungen mit Aufrufstelle |

Im Absturzbericht stehen die Stufe und die Meldungen ebenfalls. Bleibt
ein Fehler, genuegt `grafik.log`, um ihn zu finden.


* **"keine Vermittlung eingestellt" / "Vermittlung antwortet nicht"**:
  In `online.cfg` fehlen `schluessel` und `signatur`, oder die
  Vermittlung laeuft nicht bzw. UDP-Port 7800 ist auf dem Server nicht
  freigegeben. Direktes Beitreten ueber die Adresse geht trotzdem.
* **"Eintrittskarte abgelaufen / ungueltig"**: Die Uhr des Servers geht
  falsch (Zeitabgleich einschalten) oder der Server kennt eine andere
  Vermittlung (`signatur` vergleichen).
* **"kein Mikrofon gefunden"**: Mikrofon in den Windows-Einstellungen
  erlauben (Datenschutz, Mikrofon, Desktop-Apps). Hoeren geht auch ohne.
* **"Steam nicht verfuegbar (...)"**: Steam laeuft nicht, die App-ID in
  `plattform.cfg` passt nicht oder das Konto besitzt die App nicht. Das
  Spiel laeuft dann lokal weiter.

* **"OpenGL meldet: GL_INVALID_OPERATION", Baeume oder andere Teile
  fehlen**: Dafuer gibt es den **Grafikwaechter** (oben in diesem Kapitel). Er merkt
  Fehler des Treibers selbst, schaltet sofort auf eine sichere Stufe und
  schreibt alles in `grafik.log`. Das Fenster fragt ausserdem nacheinander
  nach OpenGL 4.6, 4.5, 4.4, 4.3, 4.1 und 3.3, und die Stufe richtet sich
  nach der Version, die wirklich kam.
* **Streulicht rauscht oder zieht Schlieren**: es sammelt ueber die Zeit;
  nach schnellen Schnitten braucht es ein paar Bilder. Ohne TAA rauscht
  es staerker. Abschalten: `grafik.streulicht`.
* **Bild bei 50 % zu weich**: `grafik.schaerfe` erhoehen oder 67 % nehmen.
* **Tuch zappelt oder dehnt sich**: `drag` senken, `bending` erhoehen,
  mehr Punkte oder eine kleinere Welt-Schwerkraft.
* **Das Spiel ist abgestuerzt**: im Ordner `absturz/` (installiert:
  `~/.agej/absturz`) liegt ein Bericht mit Fehler, System und den
  letzten Meldungen (Kapitel 29).
* **Es ruckelt**: `F3`, unten unter `Ruckler` steht, welcher Abschnitt
  am laengsten brauchte und ob die Speicherbereinigung lief. Steigt
  `Neu belegt` stark, belegt eigener Code pro Bild zu viel (Kapitel 29).
* **Aenderung an Shader oder Bild wirkt nicht**: Neuladen gibt es nur,
  wenn das Spiel aus dem Projektordner startet. Bei Shaderfehlern bleibt
  der alte Stand, die Meldung steht auf der Konsole.
* **Der Editor speichert nicht in das Projekt**: aus dem Projektordner
  starten; sonst landet die Datei unter `welten/` im Startordner.
* **Erster Start dauert lange**: ohne Backen werden Texturen erst dann
  komprimiert. `mvn package -Pbacken` erledigt das beim Bauen.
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
* **"Animation 'x' gibt es nicht"** beim Animator: der Name im
  `state(...)` oder `Motion.line(...).add(...)` muss genau so heissen
  wie in der Datei (`model.animations()`).
* **Figur rutscht beim Laufen**: Wurzelbewegung einschalten
  (`rootMotion(true)`) oder das Tempo der Mischlinie an die echten
  Geschwindigkeiten der Animationen anpassen.
* **Figur laeuft mit Wurzelbewegung auf der Stelle**: die Animation
  bewegt die Huefte nicht (in Blender "In Place" ausgeschaltet
  exportieren) oder die Wurzel ist falsch (`an.root("Hips")`).
* **Fuss-IK tut nichts**: Beine nicht erkannt (`figur.hasFeet()`), dann
  die Knochen umbenennen oder Mixamo-Namen nutzen; oder unter der Figur
  ist kein Boden, den `world.raycast` trifft.
* **Uebertragene Animation verdreht Arme**: die Ruhehaltungen
  unterscheiden sich stark (T-Pose gegen A-Pose). Beide Modelle in
  derselben Ruhehaltung exportieren.
* **Gesicht bewegt sich nicht**: `figur.face().shapes()` zeigt die
  Formen; heisst keine wie erwartet, `set("Name", ...)` mit dem echten
  Namen nutzen.
* **Kiste zittert oder versinkt im Boden**: sehr leichte Dinge auf sehr
  schweren (1 kg unter 1000 kg) mag keine Physik; Massen naeher
  zusammen waehlen. Sehr duenne Bretter lieber etwas dicker machen.
* **Koerper fliegt beim Start weg**: er steckt schon in etwas drin -
  etwas hoeher setzen.
* **Beweglicher Koerper faellt durch das Gelaende**: er ist schneller als
  gedacht und kleiner als 2 cm - `bullet = true`.
* **Figur kommt eine Stufe nicht hinauf**: hoeher als `stepHeight`
  (35 cm) oder die Oberkante ist schraeger als `slopeLimit`.
* **Stoffpuppe zappelt**: Gelenke ohne Reibung; `friction` an den
  Gelenken erhoehen oder `angularDamping` der Teile.
* **Auto kippt in Kurven**: langsamer lenken, `downforce` erhoehen oder
  den Rumpf flacher bauen (tiefer Schwerpunkt).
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
* **Gegner laeuft gegen die Wand**: es gibt kein Netz (`world.navMesh()`
  ist `null`) - `world.bakeNav(...)` nach dem Laden aufrufen, oder die
  Wand liegt ausserhalb des gebackenen Bereichs.
* **Weg fuehrt nicht auf die Plattform**: die Stufe ist hoeher als
  `climb` oder die Rampe steiler als `slope`; `netz.mesh(...)` anzeigen
  lassen und nachsehen, wo das Netz aufhoert.
* **Netz fehlt unter niedrigen Dingen**: unter Tischen ist weniger Platz
  als `agentHeight` - gewollt.
* **Gamepad tut nichts**: erst im Spiel einstecken genuegt; wird es
  nicht erkannt, kennt GLFW es nicht als Gamepad (Steam-Eingabe
  ausschalten oder ein anderes Pad probieren). Der Reiter "Steuerung"
  zeigt, ob eines verbunden ist.
* **Taste reagiert nicht mehr**: sie wurde umbelegt - in den Optionen
  "Standardbelegung" druecken oder die Zeilen `taste.*` aus `agej.cfg`
  loeschen.
* **Text zeigt "nacht.xyz"**: der Schluessel fehlt in der Sprachdatei
  oder das Buendel wurde nicht mit `Language.bundle(...)` geladen.
* **Zeichen fehlen**: die Schrift kennt nur westeuropaeische Zeichen
  (`FontAtlas.CHARS`); andere werden ausgelassen.
* **Vollbild auf dem falschen Bildschirm**: das Fenster erst auf den
  gewuenschten Bildschirm ziehen, dann umschalten - es nimmt den, auf
  dem es gerade liegt.
* **Einstellungen vergessen**: `agej.cfg` liegt im Arbeitsordner; wer das
  Spiel aus einem anderen Ordner startet, bekommt eine neue Datei.
* **Online: "Keine Antwort vom Server"**: falsche Adresse, der Server
  laeuft nicht, oder eine Firewall sperrt UDP 7790 - auf dem
  Server-Rechner die Freigabe fuer Java erlauben.
* **Online: "Anschluss 7790 ist belegt"**: auf diesem Rechner laeuft
  schon ein Server (oder ein zweites Spiel).
* **Eigene Figur ruckelt online**: die eigene `Simulation` rechnet nicht
  wie auf dem Server - sie darf nichts ausser Zustand und Befehl
  benutzen (keine Zufallszahlen, keine Uhrzeit, keine Liste, die nur
  der Server kennt). `client.corrections()` zaehlt die Abgleiche.
* **Treffer werden nicht gezaehlt**: die Art hat keine Kapsel
  (`server.hitboxes.add(...)`), eine Wand liegt dazwischen, oder der
  Ping ist hoeher als `maxRewind` erlaubt.
* **Spieler wird "wegen Betrug" getrennt, obwohl er ehrlich ist**: sehr
  schlechte Leitung mit riesigen Paketschueben; `antiCheat.maxBurst`
  oder `kickScore` erhoehen.
