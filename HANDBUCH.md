# AGEJ - Handbuch

AGEJ ist eine kleine Spiel-Engine in Java mit OpenGL 3.3 (LWJGL).
Es gibt **keine Engine-Klasse**: `Main.java` baut das Fenster, die
Schleife und den Ablauf selbst. Alles andere ist eine Bibliothek,
aus der man sich bedient. Nichts passiert von allein - kein
Spielstand, keine Datenbank und kein Netzwerk wird angefasst,
solange du es nicht selbst aufrufst. Auf der Bibliothek liegt ein fertiges Spiel: **Ueberlebe die Nacht**
(Paket `com.example.night`). `Main.java` startet nur noch dieses Spiel
und ist drei Zeilen lang.

Starten: `mvn -q package` und dann die erzeugte JAR, oder direkt
`mvn exec:java -Dexec.mainClass=com.example.Main`.
Pruefen: `mvn test` (das startet `com.example.Tests`, 389 Pruefungen).

---

## 1. Der Aufbau

```
com.example            Main - startet das Spiel
com.example.night      Das Spiel: Match, Participant, Role, GameMap,
                       Screens (Oberflaeche), NightGame (Ablauf)
com.example.math       Vertex, Matrix
com.example.mesh       Mesh (Formen, OBJ laden), Rig (gewichtete Gliedmasse)
com.example.scene      Scene, Node, Material, Light
com.example.render     Renderer und alle Durchgaenge
com.example.anim       Bone, Skeleton, BoneTrack, Clip
com.example.game       World, Player, Mob, Physics, Collider, PathFinder,
                       Item, Inventory, Health, Emitter, WorldFile,
                       WorldLoader, SaveGame, Settings
com.example.database   Database, Table, Row
com.example.ui         Gui, Frame, Button, Label, Slider, Dropdown, Bar,
                       FontAtlas (Arial zur Laufzeit), Text, Theme
com.example.audio      Audio, Sound, Wav, Music
com.example.net        Multiplayer, Peer, Server, Client
```

Die Quelltexte liegen unter `src/main/java`, alles andere unter
`src/main/resources`: die Shader in `shaders/`, die Weltdateien in
`worlds/`, dazu `models/`, `sounds/` und `music/`. Damit findet Maven
alles von selbst - frueher lagen die Shader zwischen den Klassen und
brauchten einen Sonderweg in der `pom.xml`.

---

## 2. Ein Ding in die Szene stellen

Die Schattierung passiert von selbst, man gibt nur Form und Material an.

```java
Node kiste = scene.add(Mesh.roundedCube(1.0f, 0.10f, 6),
                       Material.matt(0.8f, 0.3f, 0.1f));
kiste.position(0.0f, 0.5f, 0.0f).scale(1.2f);
```

Fertige Formen: `Mesh.plane`, `cube`, `roundedCube`, `sphere`,
`capsule`, `loadObj("/models/kristall.obj")`.
Fertige Materialien: `Material.matt`, `glossy`, `metal`, `lamp`, `glass`.

---

## 3. Die Weltdatei

Eine Welt ist eine Textdatei unter `src/main/resources/worlds/`.
`WorldFile` liest sie, `WorldLoader` liest sie im Hintergrund.

```
sky       horizont r g b   zenit r g b   boden r g b
sun       richtung x y z   staerke
probe     x y z                  mehrfach erlaubt, hoechstens 4
player    x y z
gravity   wert
cascades  1..3                   Stufen der Sonnenschatten
shadows   0..4                   Punktlichter mit Schatten

material  <name> <seed> <r g b> <metallisch> <rauheit> [kacheln] [leucht r g b]
pattern   noise|plaster|stone|wood|metal|foliage|dirt|fabric
specular  <0..1>                     wie stark ein Nichtmetall spiegelt
detail    <staerke> <kacheln>        Feinnormale gegen Verschmieren
mesh      <name> plane|cube|rounded|sphere|obj <werte>
object    <form> <material> <x y z> [name]
rotate    <x y z>
scale     <wert> oder <x y z>
collider  box <hx hy hz> [versatz]   oder   sphere <radius> [versatz]
zone      <name> <x y z> <hx hy hz>
light     <x y z> <r g b> <reichweite>
particles <x y z> <richtung x y z> <streuung> <r g b> <groesse> [dauer] [rate]
item      <name> [trefferradius] [reichweite]
spawn     <x y z>                    Startpunkt, bis zu vier je Karte
probebox  <min x y z> <max x y z>    Kasten fuer die Spiegelung
reflection <wert>                    Staerke der Spiegelung
atmosphere <0..1> [truebung]         Streuung statt Farbverlauf
ssr       <0..1>                     Spiegelung im Bildraum, 0 = aus
exposure  <wert>                     Belichtung
bloom     <wert>                     Staerke des Ueberstrahlens
clearcoat <staerke> <rauheit>        auf das zuletzt genannte material
parallax  <tiefe>                    auf das zuletzt genannte material
smooth                               auf das zuletzt genannte material
glass     <brechung> <dicke> [absorb r g b]
```

Der Name hinter `object` macht den Knoten auffindbar:
`scene.find("kiste")` - so muss man nie mit Indizes arbeiten.

Es liegen zwei Welten bei: `default.world` und `nacht.world`.
Die Auswahlliste "Welt" im Einstellungsfenster schaltet zwischen ihnen um.

---

## 4. Welt im Hintergrund laden

`WorldLoader` liest die Datei auf einem eigenen Faden in eine
Zwischenszene. Erst `finish(world)` haengt das Ergebnis auf dem
Hauptfaden ein - nur dort darf OpenGL angefasst werden.

```java
loader.begin("nacht");          irgendwann spaeter, jeden Frame:
if (loader.ready()) {
    loader.finish(world);
    renderer.shadowLevels(scene.cascades);
    renderer.bake(scene);
}
```

---

## 5. Das Spiel: Ueberlebe die Nacht

**Zwei Schalter zum Ausprobieren.** In `Main.java`, bevor `run()`
laeuft:

```java
NightGame game = new NightGame();

game.monsters = false;   kein Gegner - niemand jagt
game.daylight = true;    Tag statt Nacht, ueber jeder Karte

game.run();
```

`monsters = false` laesst das Monster des Rechners weg. `daylight`
ueberschreibt nach jedem Kartenwechsel Sonne, Himmel und Belichtung -
praktisch, um Formen, Materialien und Schatten ohne Dunkelheit zu
beurteilen. Beide Zeilen loeschen, und das Spiel ist wieder das alte.

**Fester Zeitschritt.** Physik, Regeln und die Jagd laufen mit
1/60 s, Eingabe und Bild mit der Bildrate. Damit springt nichts mehr,
wenn die Bildrate schwankt, und Spruenge sind reproduzierbar.

**Der Gastgeber entscheidet.** Ein Monster meldet einen Treffer nur an
(`x <kennung>`); der Gastgeber prueft Rolle, Leben und Abstand und
nimmt den Treffer erst dann in den Zustand auf. Ein Gast kann niemanden
mehr einfach so toeten.

**Mitspieler ruckeln nicht.** Ankommende Positionen werden ueber das
Sendeintervall interpoliert (`Peer.arrive` / `Peer.advance`), Winkel
ueber den kuerzeren Weg. Das Bild laeuft ein Intervall hinterher und
dafuer weich.

**Ausdauer.** Rennen kostet, Stehenbleiben fuellt nach einer kurzen
Pause wieder auf. `player.stamina`, `staminaDrain`, `staminaRegen`.

**Hoeren.** Schritte der anderen kommen ortsbezogen (`audio.playAt`),
und wenn das Monster naeher als 14 m ist, setzt ein Herzschlag ein,
der mit der Naehe schneller und lauter wird.

**Ablauf.** Ein bis vier Spieler. Wer allein spielt, wird vom Rechner
gejagt. Ab zwei Spielern wird **einer zufaellig zum Monster** - und
beim naechsten Versuch nie derselbe zweimal hintereinander. Die
anderen muessen **15 Minuten** durchhalten.

Stirbt ein Spieler, schaut er **durch die Kamera der anderen** zu;
mit der Leertaste wechselt er den Blickwinkel. Sind alle gefangen,
beginnt die Nacht von vorn - mit einem neuen Monster. Dafuer gibt es
**drei Versuche**; danach ist die Runde vorbei.

**Raeume.** Im Startbildschirm gibt man Namen, Raum und Adresse an:

| Knopf | Wirkung |
|-------|---------|
| Alleine spielen | sofort los, der Rechner jagt |
| Raum erstellen | oeffnet Port 7777 und betritt den Raum |
| Mit Gastgeber verbinden | verbindet zur Adresse |
| Raum betreten | betritt den Raum beim Gastgeber |

Im Raum sieht man die vier Plaetze und wer schon da ist. Nur der
Gastgeber waehlt die Karte und startet.

**Karten.** `Altes Dorf`, `Verlassene Villa`, `Schwarzer Wald` -
je vier Startpunkte, eigene Materialien, Laternen bzw. Kerzen als
Punktlichter und passende Teilchen.

**Wer ist zustaendig.** `Match` kennt die Regeln und haengt an
nichts: keine Grafik, kein Netz, kein OpenGL. Darum laesst sie sich
vollstaendig pruefen - 71 der Pruefungen betreffen nur sie. Der
Gastgeber rechnet die Zeit und schickt viermal je Sekunde eine
Zustandszeile; die Gaeste lesen sie mit `Match.read`.

---

## 6. Tasten und Bedienung

Die Tastenabfrage steht in `Main.update`, nicht im Renderer.

| Taste        | Wirkung                         |
|--------------|---------------------------------|
| W A S D      | gehen                           |
| Umschalt     | rennen                          |
| Strg         | ducken                          |
| Leertaste    | springen                        |
| E            | Gegenstand aufheben             |
| Q            | ausgewaehltes benutzen          |
| F            | ausgewaehltes fallen lassen     |
| R            | naechster Platz im Beutel       |
| I            | Beutel oeffnen und schliessen   |
| Leertaste    | als Zuschauer: naechste Kamera  |
| Esc          | Pause                           |
| F3           | Zeiten je Durchgang auf die Konsole |

---

## 7. Eigene Oberflaeche

```java
Frame panel = gui.add(new Frame("Einstellungen"));
panel.at(24, 24).size(280, 420);
panel.scrollable = true;

panel.stack(new Label("bereit"));
panel.stack(new Slider("Sichtfeld", 40, 110).step(1)
        .onChange(v -> camera.fieldOfView = v));
panel.stack(new Dropdown("Schattenstufen").add("eine").add("zwei").add("drei")
        .onChange((index, text) -> renderer.shadowLevels(index + 1)));
panel.stack(new Button("Beenden").onPress(() -> window.close()));
```

Es gibt `Label`, `Button`, `TextField`, `Checkbox`, `Radio` mit
`RadioGroup`, `Slider`, `Dropdown` und `Bar` (Balken, z. B. fuer Leben).
Rahmen lassen sich ziehen und rollen.

**Bildschirmfuellende Rahmen.** Ein Menue soll nicht als Kaestchen in
der Mitte sitzen, sondern die Flaeche nutzen. Dafuer gibt es drei
Angaben:

```java
Frame menu = gui.add(new Frame("").bare());

menu.fullscreen = true;                     nimmt Fenstergroesse an
menu.colour(0.0f, 0.0f, 0.0f, 0.0f);        durchsichtig, nur Inhalt
menu.column(460.0f, 0.30f);                 Inhaltsspalte, 30% von links

Frame seite = gui.add(new Frame("Karte"));
seite.anchor(0.80f, 0.5f);                  rechts, senkrecht mittig
```

`column(breite)` legt eine Spalte fest, in der alles aus `stack` liegt,
und rueckt den Block senkrecht in die Mitte. Der zweite Wert sagt, wo
die Spalte waagerecht sitzt: 0 links, 0.5 mittig, 1 rechts. `anchor`
macht dasselbe fuer einen ganzen Rahmen. Beides wird bei jedem Bild in
`Gui.screen` nachgerechnet, also stimmt es auch, wenn das Fenster seine
Groesse aendert. Das Startmenue, die Lobby, die Pause und die
Einblendungen benutzen genau das.

**Schrift.** `FontAtlas` baut beim Start aus **Arial** eine
Zeichenkarte (AWT zeichnet die Glyphen, OpenGL bekommt die Textur).
Ist Arial nicht da, greift Liberation Sans, dann Helvetica, dann die
Systemschrift. Die Schrift ist proportional - `text.width(...)` fragt
die echten Breiten ab. `Label.size(1.2f)` macht Ueberschriften.

Zwei Rahmen richten sich selbst aus, sobald `gui.screen(breite, hoehe)`
einmal je Bild aufgerufen wird:

```java
Frame hintergrund = gui.add(new Frame("AGEJ"));
hintergrund.fullscreen = true;      fuellt das ganze Fenster
hintergrund.draggable = false;

Frame start = gui.add(new Frame("Start"));
start.centred = true;               bleibt in der Mitte
start.size(360, 0);
```

So sieht der Startbildschirm im Beispiel aus: ein Vollbildrahmen als
Hintergrund und ein mittiger Rahmen mit den Knoepfen.

---

## 8. Gegner und Wegfinden

```java
world.bakePath(20.0f, 0.5f, 0.5f);

Mob wache = world.spawn(new Mob(6, 0, 6).name("Waechter").show(knoten));
wache.patrol(new Vertex(6, 0, 6), new Vertex(-6, 0, 6));
wache.behaviour((mob, w, dt) -> mob.think(w, spieler.body.position, dt));
```

Zustaende: `IDLE`, `PATROL`, `CHASE`, `ATTACK`, `DEAD`.
Beim Verfolgen sucht `PathFinder` (A* auf einem Gitter) alle 0,5 s
einen neuen Weg; Ecken werden nicht diagonal geschnitten.

---

## 9. Skelett und Haut

```java
Skeleton skelett = new Skeleton();
skelett.add("huefte", -1);
skelett.add("knie", 0).position = new Vertex(0, 1, 0);
skelett.bindPose();

Node bein = scene.add(Rig.limb(2.0f, 0.25f, 12, 6), Material.matt(0.7f, 0.6f, 0.5f));
bein.skeleton(skelett);

Clip gehen = new Clip("gehen");
gehen.track("knie").key(0, 0, 0, 0).key(0.5f, 0, 0, 40).key(1.0f, 0, 0, 0);
gehen.update(skelett, dt);
```

Je Ecke wirken zwei Knochen, hoechstens 32 Knochen je Skelett.
Der Vertex-Shader mischt sie ueber `uBones` und `aSkin`.

---

## 10. Teilchen

Aus der Weltdatei ueber `particles`, oder von Hand:

```java
renderer.particles().spawn(ort, new Vertex(0, 1, 0), 0.5f,
                           new Vertex(1.0f, 0.6f, 0.2f), 0.05f, 0.9f, 20);
```

`World.emitters()` liefert die Quellen aus der Weltdatei; `Main` fragt
sie jeden Frame mit `emitter.due(dt)` ab.

---

## 11. Ton und Musik

```java
audio.start();
Sound schritt = audio.load("/sounds/schritt.wav");
audio.play(schritt, 0.5f);
audio.listener(camera.position, camera.forward());

Music musik = new Music("/music/ruhe.wav").volume(0.35f).loop(true);
musik.start();
```

Kurze Geraeusche mischt `Audio` selbst (Abstand und Stereo).
`Music` streamt auf einem eigenen Faden. Es liegen drei Stuecke bei:
`/music/lobby.wav` fuer den Startbildschirm, `/music/nacht.wav` fuer
die Jagd und `/music/ruhe.wav` als ruhige Variante. `NightGame`
schaltet zwischen Lobby und Nacht um.

---

## 12. Netzwerk von Hand

Fuer eigene Protokolle gibt es `Server` und `Client` direkt. Wer nur
ein Mehrspieler-Spiel bauen will, nimmt `Multiplayer` (Kapitel 14).

```java
server.start(7777);                     Gastgeber
client.connect("localhost", 7777);      Mitspieler

client.send("hallo");
for (String zeile : server.take()) { ... }

server.stop();
client.close();
```

Beide Seiten reichen reine Textzeilen durch, jede Leitung laeuft auf
einem eigenen Faden. `take()` leert den Posteingang.

---

## 13. Gegenstaende und Strahl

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
if (vorAugen != null && taste(GLFW_KEY_E)) {
    vorAugen.use(world);
}
```

`world.look(...)` gibt den naechsten getroffenen Gegenstand zurueck,
oder `null`. `world.itemsAround(punkt, abstand)` sucht ohne Strahl.
Bewegt man `item.position`, zieht der angehaengte Knoten nach.
In der Weltdatei: `item <name> [radius] [reichweite]` hinter einem
`object`.

---

## 14. Datenbank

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

## 15. Mehrspieler

`Multiplayer` ist der einfache Weg - man muss `Server` und `Client`
nicht selbst anfassen.

```java
Multiplayer mp = new Multiplayer().name("Anna").room("Halle");

mp.host(7777);                    Gastgeber
mp.join("192.168.0.12", 7777);    Mitspieler

mp.onMessage((von, text) -> System.out.println(von.name + ": " + text));

jeden Frame:
mp.position(spieler.body.position);
mp.update(dt);

for (Peer mit : mp.peers()) {
    knotenFuer(mit.id).position(mit.position.x, mit.position.y, mit.position.z);
}

mp.send("Kristall ist weg");
mp.leave();
```

Jeder bekommt eine eigene Kennung. Der Gastgeber reicht alle Zeilen
weiter, eigene Zeilen werden erkannt und uebersprungen. Wer 5 s
schweigt, faellt aus `peers()` heraus. `send` ist frei - schick dort
alles, was dein Spiel braucht.

**Raeume**: `mp.room("Halle")` betritt einen Raum; gibt es ihn noch
nicht, entsteht er in dem Moment. `peers()` und `onMessage` sehen nur
den eigenen Raum, `everyone()` und `total()` sehen alle.
`rooms()` listet alle Raeume, die gerade jemand benutzt - so kann man
im Startbildschirm anzeigen, wo etwas los ist.

---

## 16. Leben und Schaden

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

## 17. Beutel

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
`inventory.line()` gibt eine fertige Zeile fuer die Anzeige.

Im Beispiel gibt es dazu ein eigenes Fenster: **I** oeffnet den Beutel,
jeder Platz ist ein Knopf zum Auswaehlen, darunter "Benutzen" und
"Ablegen". Waehrend der Beutel offen ist, ist der Mauszeiger frei.

---

## 18. Spielstaende und Einstellungen

`agej.cfg` haelt die Einstellungen, `agej-<welt>.sav` den Spielstand -
je Welt eine eigene Datei ueber `SaveGame.fileFor(welt)`.
Beides passiert **nur auf Zuruf**: im Beispiel haengt es am
Haken "Beim Beenden sichern" und an den Knoepfen im Fenster.

---

## 19. Aussehen: Spiegelung, Glas, Luft

**Spiegelung.** Sie kommt aus den Sonden. Ohne Kasten liegt sie
unendlich weit weg und wandert mit; mit Kasten wird der Strahl auf den
Raum gebrochen und bleibt an seinem Platz.

```java
scene.probeBox(new Vertex(-20, 0, -20), new Vertex(20, 8, 20));
scene.reflection = 1.0f;
```

Dazu Horizontabschattung (nichts spiegelt durch die Flaeche hindurch),
eine eigene Verdeckung fuer den Glanz und **Mehrfachstreuung**: das
Split-Sum-Modell verliert Licht, rauhe Metalle sehen sonst stumpf aus.
Der Faktor gibt das fehlende Licht zurueck.

Die Umgebungskarten sind jetzt 512er Wuerfel, die Spiegelkarte 256 mit
sechs Stufen und 192 Abtastungen - das ist der Unterschied zwischen
"ungefaehr hell" und einem erkennbaren Spiegelbild. Gebacken wird nur
beim Laden.

**Klarlack.** Eine zweite, glatte Schicht ueber dem Material - Autolack,
lackiertes Holz, glasierte Keramik.

```java
material.clearcoat(0.7f, 0.06f);
```

**Relief.** Der Blickstrahl laeuft durch die Hoehenkarte, bis er unter
die Oberflaeche taucht. Fugen und Rillen bekommen dadurch echte Tiefe
statt nur Schattierung.

```java
material.parallax(0.045f);
```

**Glas.** Vor dem Zeichnen der durchsichtigen Dinge friert der Renderer
das fertige Bild ein. Das Glas liest daraus, verschoben um den
gebrochenen Strahl und je nach Rauheit unscharf; die Dicke faerbt
nach Beerschem Gesetz ein.

```java
material.glass(1.52f, 0.35f, new Vertex(0.06f, 0.03f, 0.02f));
```

**Luft.** Der Himmel rechnet Rayleigh- und Mie-Streuung statt eines
geratenen Farbverlaufs: blau ueber Kopf, warm und hell am Horizont,
rot bei tief stehender Sonne. Weil die Sonden den Himmel einfangen,
faerbt das gleich die ganze Szene.

```java
scene.atmosphere = 1.0f;   0 = flache Farbe aus der Weltdatei
scene.turbidity = 2.2f;    1 klar, 8 diesig
```

**Eine glatte Hintergrundfarbe.** Mit `atmosphere 0` und drei gleichen
Farben in `sky` bleibt der Himmel eine einzige Flaeche - kein Verlauf,
keine Sonnenscheibe. Die Weltdateien machen das so: nachts fast
schwarz, bei Tag hellblau.

```
sky         0.05 0.05 0.06   0.05 0.05 0.06   0.05 0.05 0.06
atmosphere  0.0
```
**Spiegelung im Bildraum.** Eine Sonde kann nicht zeigen, was direkt
neben einem Objekt steht - sie sieht die Welt nur von ihrem einen Punkt
aus. Dafuer laeuft der Spiegelstrahl jetzt zusaetzlich in Schritten
durch das Bild: an jedem Schritt wird gefragt, ob im Tiefenbild an
dieser Stelle etwas naeher liegt. Wenn ja, wurde etwas getroffen, und
seine Farbe steht im Bild des vorigen Durchgangs. So spiegelt die Kugel
den Wuerfel neben ihr.

```java
scene.ssr = 0.8f;    0 schaltet es ab
```

**In allen Weltdateien steht `ssr 0.0`.** Der Grund: Tiefe und Farbe
stammen aus verschiedenen Durchgaengen. Das Bild ist einen Durchgang
alt, der Tiefentest aber taufrisch, und ohne Bewegungsvektoren laesst
sich das nicht zusammenbringen. Wo der Strahl danebengreift, holt er
Schwarz - nachts ist das vorige Bild fast ueberall schwarz - und setzt
es als Fleck auf die Flaeche. Wer es trotzdem will, setzt `ssr` in der
Weltdatei hoch; die Spiegelung aus den Sonden ist stabil und braucht
das nicht.

**Glas** liest dasselbe eingefrorene Bild, aber zum richtigen
Zeitpunkt: der Renderer zeichnet erst alles Undurchsichtige und die
Teilchen, friert dann ein und zeichnet danach das Glas. So zeigt die
Scheibe, was gerade hinter ihr liegt, statt des vorigen Bildes
einschliesslich ihrer selbst. Vor dem ersten Einfrieren bleibt die
Brechung aus, sonst waere Glas im ersten Bild schwarz.

**Jedes Material hat sein eigenes Muster.** Frueher kam jede
Oberflaeche aus demselben Rauschen, nur anders eingefaerbt - darum sah
alles gleich aus. `Texture.Pattern` kennt jetzt acht Sorten mit je
eigener Hoehenfunktion, Farbmodulation und Rauheitsspanne:

| Muster | Aussehen | Rauheit |
|--------|----------|---------|
| `stone` | Kopfsteine mit Fugen | 0.70 - 0.95 |
| `plaster` | feiner Putz | 0.82 - 0.97 |
| `wood` | Jahresringe und Maserung | 0.38 - 0.66 |
| `metal` | gebuerstete Striche | 0.22 - 0.48 |
| `foliage` | Blattbueschel | 0.60 - 0.88 |
| `dirt` | Kies und Erde | 0.78 - 1.00 |
| `fabric` | Gewebe | 0.72 - 0.92 |
| `noise` | das alte Rauschen | 0.65 - 1.00 |

Das Muster setzt die Rauheitsspanne selbst; der Wert in der
`material`-Zeile ist nur noch ein Faktor darauf (meist 1.0).

**Nicht alles glaenzt.** `specular` steuert, wie stark ein Nichtmetall
ueberhaupt spiegelt: 0.5 ergibt die ueblichen vier Prozent, Putz und
Stoff liegen bei 0.15 bis 0.25, Lack und Marmor bei 0.55 bis 0.65. Das
ist der Hebel gegen "alles sieht aus wie poliert".

**Feinnormale.** `detail` liest die Normalkarte ein zweites Mal, viel
enger gekachelt. Aus der Naehe bleibt die Oberflaeche dadurch rau,
statt zu einer glatten Flaeche zu verschmieren.

**Glatte Sachen sind glatt.** Die Materialien bekommen ihre Textur aus
Rauschen - fuer Stein und Putz richtig, fuer Glas und polierte Flaechen
falsch. `material.smooth()` (oder `smooth` in der Weltdatei) nimmt
Beulen, Farbstreuung, Hohlraeume und Relief heraus. Glas macht das von
selbst.

Alle Werte lassen sich zur Laufzeit ueber die Regler im
Einstellungsfenster ziehen; auf 0 gestellt kostet keiner davon etwas.

Was Bilder spart:

* `scene.pointShadowsMoving = false` (Standard) - die Punktschatten
  werden einmal gezeichnet und danach nur noch bei
  `renderer.refreshPointShadows()`. Das sind 6 Seiten je Licht, die
  sonst jedes Bild neu entstehen wuerden.
* Der Schattenpass ueberspringt je Stufe alles, was weit weg steht.
* Der Renderer merkt sich die Uniform-Orte statt sie jedes Mal beim
  Treiber zu erfragen.

---

## 20. Bilddurchgaenge in einem Frame

1. Sonnenschatten, 1 bis 3 Stufen (`Cascades`, PCSS)
2. Punktschatten, bis zu 3 Wuerfelkarten
3. Tiefenpass und Verdeckung (SSAO)
4. Himmel
5. Szene (PBR, IBL aus bis zu 4 Sonden)
6. Teilchen
7. Nachbearbeitung: MSAA aufloesen, Ueberstrahlen, ACES, Unschaerfe

Nach jedem Durchgang prueft `GlError` auf Fehler; die Meldung nennt
den Durchgang. `F3` schreibt die Zeiten je Durchgang und die Zahl der
sichtbaren Knoten auf die Konsole.

**Die Stufen der Sonnenschatten** liegen als Kugeln um die Kamera, mit
Radien 12, 30 und 75 Metern; die Grenze einer Stufe liegt bei 85
Prozent ihres Radius, damit jeder Punkt, der ihr zugeordnet wird, auch
sicher in ihrer Karte steht. Der Mittelpunkt haengt nur an der
Kameraposition, nicht an der Blickrichtung - beim Drehen bewegt sich
also gar nichts - und rastet auf dem Texelgitter der **Lichtansicht**
ein, nicht auf den Weltachsen; in der Lichtansicht liegt das Gitter
schief zur Welt, eine Rasterung in x und z verschiebt die Karte
deshalb um Bruchteile eines Texels, und jedes Bild faellt die
Treppenkante anders aus. Das Licht steht zwei Radien ueber dem
Mittelpunkt und die Tiefe reicht ueber vier - nur so werfen auch hohe
Dinge noch Schatten. Versatz und Sicherheitsabstand wachsen mit der
Texelgroesse der jeweiligen Stufe.

---

## 21. Wenn etwas nicht geht

* **Schwarzes Bild**: `scene.autoExposure = false` (Standard) lassen und
  `scene.exposure` pruefen.
* **Schatten flimmern oder wandern beim Gehen**: `Cascades.snap` rastet
  den Mittelpunkt auf dem Texelgitter der Lichtansicht ein,
  `LatestTest.rasterung` prueft das. `scene.cascades = 1` schaltet auf
  eine einzige Stufe zurueck.
* **Schwarze Flecken auf Flaechen**: `ssr` in der Weltdatei auf 0
  (Standard). Bleiben Sprenkel neben Lampen, ist es Schattenakne der
  Punktschatten - `scene.pointShadows = 0` schaltet sie ab.
* **Meldung "OpenGL-Fehler in ..."**: der genannte Durchgang ist schuld.
* **Alles wirkt falsch beleuchtet**: `scene.atmosphere = 0` schaltet
  zurueck auf den Farbverlauf aus der Weltdatei.
* **Glas bleibt schwarz oder flackert**: das Material auf
  `refracting = false` setzen.
* **Spiegelbilder ziehen nach oder flimmern**: `scene.ssr = 0` nimmt die
  Spiegelung im Bildraum heraus, die Sonden bleiben.
* **Eine Sonde darf nicht in einem Objekt stecken.** Sie fotografiert
  von ihrem Punkt aus in alle sechs Richtungen - steht sie in der Kiste,
  spiegelt die ganze Szene das Innere der Kiste.
* **Der Shader laesst sich nicht binden**: der Fragment-Shader nutzt
  genau 16 Textureinheiten - das ist das Minimum, das OpenGL 3.3
  zusichert. Sehr alte Treiber koennen daran scheitern; dann faellt
  `uBackground` (das Glas) als erstes weg.
* **Kein Ton**: `audio.load` gibt `null` zurueck, wenn die Datei fehlt;
  `Main` weicht dann auf ein erzeugtes Geraeusch aus.
