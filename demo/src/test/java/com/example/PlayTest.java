package com.example;

import java.util.List;

import com.example.game.Health;
import com.example.game.Inventory;
import com.example.game.Item;
import com.example.game.Mob;
import com.example.game.World;
import com.example.game.WorldFile;
import com.example.math.Vertex;
import com.example.mesh.Mesh;
import com.example.net.Multiplayer;
import com.example.net.Peer;
import com.example.scene.Material;
import com.example.scene.Node;
import com.example.scene.Scene;
import com.example.ui.Frame;
import com.example.ui.Gui;
import com.example.ui.Label;

public class PlayTest {
    public static int failures;
    static int ok, bad;

    public static void run() {
        health();
        inventory();
        attack();
        rooms();
        layout();
        worldSettings();

        System.out.printf("%n%d bestanden, %d fehlgeschlagen%n", ok, bad);
        failures = bad;
    }

    static void health() {
        int[] deaths = { 0 };
        float[] taken = { 0.0f };

        Health health = new Health(100.0f)
                .onHurt((self, amount) -> taken[0] += amount)
                .onDeath((self, amount) -> deaths[0]++);

        check("Leben: startet voll", near(health.fraction(), 1.0f), health.current + "");

        health.damage(30.0f);
        check("Leben: Schaden zieht ab", near(health.current, 70.0f), health.current + "");
        check("Leben: Schaden wird gemeldet", near(taken[0], 30.0f), taken[0] + "");
        check("Leben: Anteil stimmt", near(health.fraction(), 0.7f), health.fraction() + "");

        health.heal(1000.0f);
        check("Leben: Heilen geht nicht ueber das Maximum", near(health.current, 100.0f), health.current + "");

        health.armour(0.5f);
        health.damage(40.0f);
        check("Leben: Panzerung halbiert", near(health.current, 80.0f), health.current + "");

        health.armour(0.0f);
        health.damage(500.0f);
        check("Leben: nicht unter null", near(health.current, 0.0f), health.current + "");
        check("Leben: tot", !health.alive(), "");
        check("Leben: Tod meldet sich einmal", deaths[0] == 1, deaths[0] + "");

        health.damage(10.0f);
        check("Leben: tote nehmen keinen Schaden mehr", deaths[0] == 1, deaths[0] + "");

        Health regen = new Health(100.0f).regeneration(10.0f);
        regen.regenerationDelay = 1.0f;
        regen.damage(50.0f);

        regen.update(0.5f);
        check("Leben: heilt vor der Wartezeit nicht", near(regen.current, 50.0f), regen.current + "");

        for (int i = 0; i < 20; i++) {
            regen.update(0.1f);
        }
        check("Leben: heilt nach der Wartezeit", regen.current > 55.0f, regen.current + "");
    }

    static void inventory() {
        Scene scene = new Scene();
        World world = new World(scene);

        Node node = scene.add(Mesh.cube(), Material.matt(1, 1, 1)).name("stein");
        int[] used = { 0 };

        Item stone = world.add(new Item("Kristall", 0, 1, -2).show(node)
                .consumable(true).value(25.0f)
                .onUse((item, where) -> used[0]++));

        Inventory bag = new Inventory(2);

        check("Beutel: leer am Anfang", bag.empty() && bag.line().equals("leer"), bag.line());

        check("Beutel: aufgehoben", bag.take(world, stone), "");
        check("Beutel: aus der Welt verschwunden", world.items().isEmpty(), world.items().size() + "");
        check("Beutel: Knoten aus der Szene", scene.nodes().isEmpty(), scene.nodes().size() + "");
        check("Beutel: liegt im Beutel", bag.size() == 1 && bag.current() == stone, "");
        check("Beutel: ueber den Namen gefunden", bag.has("Kristall"), "");
        check("Beutel: dasselbe nicht zweimal", !bag.take(world, stone), "");

        Item second = world.add(new Item("Fackel", 1, 1, 0));
        Item third = world.add(new Item("Seil", 2, 1, 0));

        bag.take(world, second);
        check("Beutel: voll", bag.full(), bag.size() + "");
        check("Beutel: voller Beutel nimmt nichts mehr", !bag.take(world, third), "");

        bag.select(0);
        check("Beutel: Auswahl gesetzt", bag.current() == stone, "");
        bag.next();
        check("Beutel: naechster Platz", bag.current() == second, "");
        bag.next();
        check("Beutel: Auswahl laeuft um", bag.current() == stone, "");
        check("Beutel: Zeile zeigt die Auswahl", bag.line().startsWith("[Kristall]"), bag.line());

        bag.use(world);
        check("Beutel: benutzt loest aus", used[0] == 1, used[0] + "");
        check("Beutel: verbrauchtes ist weg", !bag.has("Kristall"), bag.line());

        Item dropped = bag.drop(world, new Vertex(5, 1, 5));

        check("Beutel: abgelegt", dropped == second, "");
        check("Beutel: liegt wieder in der Welt", world.items().contains(second), "");
        check("Beutel: am neuen Ort", near(second.position.x, 5.0f), second.position.x + "");
        check("Beutel: leer nach dem Ablegen", bag.empty(), bag.size() + "");
        check("Beutel: leerer Beutel legt nichts ab", bag.drop(world, new Vertex(0, 0, 0)) == null, "");

        bag.take(world, second);
        bag.clear();
        check("Beutel: geleert", bag.empty(), "");
    }

    static void attack() {
        Scene scene = new Scene();
        World world = new World(scene);

        float[] damage = { 0.0f };

        Mob mob = world.spawn(new Mob(0, 0, 0).name("Jaeger"));
        mob.attackDelay = 1.0f;
        mob.damage = 15.0f;
        mob.onAttack((self, amount) -> damage[0] += amount);

        Vertex target = new Vertex(0, 0, -1);

        mob.think(world, target, 0.1f);
        check("Angriff: sieht und verfolgt", mob.state == Mob.State.CHASE, mob.state + "");

        mob.think(world, target, 0.1f);
        check("Angriff: geht in den Angriff", mob.state == Mob.State.ATTACK, mob.state + "");

        mob.think(world, target, 0.1f);
        check("Angriff: erster Schlag sitzt", near(damage[0], 15.0f), damage[0] + "");

        mob.think(world, target, 0.1f);
        check("Angriff: kein Schlag vor der Pause", near(damage[0], 15.0f), damage[0] + "");

        for (int i = 0; i < 12; i++) {
            mob.think(world, target, 0.1f);
        }
        check("Angriff: nach der Pause wieder", near(damage[0], 30.0f), damage[0] + "");

        mob.think(world, new Vertex(0, 0, -9), 0.1f);
        check("Angriff: bei Abstand zurueck zur Verfolgung", mob.state == Mob.State.CHASE, mob.state + "");

        mob.hurt(100.0f);
        check("Angriff: tot nach genug Schaden", mob.state == Mob.State.DEAD && !mob.alive(), "");
    }

    static void rooms() {
        Multiplayer host = new Multiplayer().name("Gastgeber").room("Halle");
        Multiplayer guest = new Multiplayer().name("Gast").room("Halle");
        Multiplayer other = new Multiplayer().name("Fremder").room("Keller");

        check("Raum: Standardname", new Multiplayer().room().equals("Lobby"), "");
        check("Raum: Leerzeichen werden ersetzt",
              new Multiplayer().room("Grosse Halle").room().equals("Grosse_Halle"), "");

        host.host(0);
        int port = host.port();

        guest.join("127.0.0.1", port);
        other.join("127.0.0.1", port);

        pump(300, host, guest, other);

        check("Raum: Gastgeber sieht nur den eigenen Raum", host.count() == 1, host.count() + "");
        check("Raum: aber kennt alle Mitspieler", host.total() == 2, host.total() + "");
        check("Raum: Gast sieht den Gastgeber", guest.count() == 1, guest.count() + "");
        check("Raum: Fremder ist allein in seinem Raum", other.count() == 0, other.count() + "");

        List<String> rooms = host.rooms();

        check("Raum: beide Raeume bekannt",
              rooms.contains("Halle") && rooms.contains("Keller"), rooms + "");

        String[] heard = { "", "" };
        host.onMessage((from, message) -> heard[0] = from.name + ": " + message);
        other.onMessage((from, message) -> heard[1] = from.name + ": " + message);

        guest.send("hier ist der Kristall");
        pump(300, host, guest, other);

        check("Raum: Nachricht bleibt im Raum", heard[0].equals("Gast: hier ist der Kristall"), heard[0]);
        check("Raum: anderer Raum hoert nichts", heard[1].isEmpty(), heard[1]);

        Peer seen = host.peers().isEmpty() ? null : host.peers().get(0);
        check("Raum: Mitspieler kennt seinen Raum",
              seen != null && seen.room.equals("Halle"), seen == null ? "-" : seen.room);

        guest.leave();
        other.leave();
        host.leave();

        check("Raum: alle weg", !host.running() && !guest.running() && !other.running(), "");
    }

    static void layout() {
        Gui gui = new Gui();

        Frame full = gui.add(new Frame("Hintergrund"));
        full.fullscreen = true;

        Frame middle = gui.add(new Frame("Start"));
        middle.centred = true;
        middle.size(360.0f, 400.0f);

        Frame fixed = gui.add(new Frame("Feste Stelle"));
        fixed.at(24.0f, 24.0f);
        fixed.size(280.0f, 200.0f);

        gui.screen(1280, 720);

        check("Aufbau: Vollbild fuellt das Fenster",
              near(full.width, 1280.0f) && near(full.height, 720.0f) && near(full.x, 0.0f),
              full.width + " x " + full.height);
        check("Aufbau: mittig steht mittig",
              near(middle.x, 460.0f) && near(middle.y, 160.0f), middle.x + " / " + middle.y);
        check("Aufbau: feste Rahmen bleiben stehen",
              near(fixed.x, 24.0f) && near(fixed.y, 24.0f), fixed.x + " / " + fixed.y);

        gui.screen(1920, 1080);

        check("Aufbau: folgt der neuen Groesse",
              near(full.width, 1920.0f) && near(middle.x, 780.0f), middle.x + "");

        Label label = middle.stack(new Label("Text"));
        check("Aufbau: gestapelt passt in den Rahmen",
              near(label.width, middle.width - 28.0f), label.width + "");
    }

    static void worldSettings() {
        Scene scene = new Scene();
        World world = new World(scene);

        new WorldFile().load(world, "default");

        check("Welt: Spiegelkasten an", scene.probeBox, "");
        check("Welt: Kasten gelesen",
              near(scene.probeMin.x, -20.0f) && near(scene.probeMax.y, 8.0f),
              scene.probeMin.x + " / " + scene.probeMax.y);
        check("Welt: Spiegelstaerke gelesen", near(scene.reflection, 1.0f), scene.reflection + "");

        check("Welt: flacher Himmel statt Streuung", near(scene.atmosphere, 0.0f), scene.atmosphere + "");
        check("Welt: Bildraumspiegelung gelesen", near(scene.ssr, 0.8f), scene.ssr + "");
        check("Welt: Truebung gelesen", near(scene.turbidity, 2.2f), scene.turbidity + "");

        Material ground = scene.find("boden").material;
        Material crate = scene.find("kiste").material;
        Material crystal = scene.find("edelstein").material;
        Material pane = scene.find("scheibe").material;

        check("Material: Relief auf dem Boden", near(ground.parallax, 0.045f), ground.parallax + "");
        check("Material: Klarlack auf der Kiste, aber dezent",
              crate.clearcoat > 0.0f && crate.clearcoat < 0.4f, crate.clearcoat + "");
        check("Material: jedes Material hat sein eigenes Muster",
              ground.pattern != crate.pattern && crate.pattern != scene.find("gegner").material.pattern,
              ground.pattern + " / " + crate.pattern);
        check("Material: Putz spiegelt schwaecher als Holz",
              ground.specular < crate.specular, ground.specular + " < " + crate.specular);
        check("Material: Metall nutzt das Metallmuster",
              scene.find("kugel").material.pattern == com.example.render.Texture.Pattern.METAL, "");
        check("Material: Kristall bricht das Licht",
              crystal.refracting && near(crystal.ior, 1.62f), crystal.ior + "");
        check("Material: Glas ist durchsichtig", pane.transparent(), pane.alpha + "");
        check("Material: Absorption gelesen", near(pane.absorption.x, 0.06f), pane.absorption.x + "");
        check("Material: Glas ist glatt",
              near(pane.normalStrength, 0.0f) && near(pane.bumpStrength, 0.0f)
              && near(pane.parallax, 0.0f) && near(pane.colorVariation, 0.0f),
              pane.normalStrength + " / " + pane.bumpStrength);
        check("Material: Kristall ist auch glatt", near(crystal.bumpStrength, 0.0f),
              crystal.bumpStrength + "");
        check("Material: der Boden bleibt uneben", ground.bumpStrength > 0.0f, ground.bumpStrength + "");
        check("Material: normales Material bricht nichts", !ground.refracting, "");

        new WorldFile().load(world, "nacht");
        check("Welt: Nacht spiegelt staerker", near(scene.reflection, 1.15f), scene.reflection + "");
        check("Welt: Nacht hat eine flache Himmelsfarbe",
              near(scene.atmosphere, 0.0f) && near(scene.skyHorizon.x, scene.skyZenith.x),
              scene.atmosphere + " / " + scene.skyHorizon.x);
        check("Welt: Nacht spiegelt im Bildraum", near(scene.ssr, 0.85f), scene.ssr + "");
    }

    static void pump(int rounds, Multiplayer... all) {
        for (int i = 0; i < rounds; i++) {
            for (Multiplayer one : all) {
                one.update(0.06f);
            }
            sleep(2);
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
        System.out.printf("  %-50s %-9s %s%n", name, pass ? "ok" : "FEHLER", detail);
        if (pass) ok++; else bad++;
    }
}
