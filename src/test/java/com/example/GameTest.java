package com.example;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.example.engine.world.Animation;
import com.example.engine.world.Collider;
import com.example.engine.world.GameState;
import com.example.engine.world.Health;
import com.example.engine.world.Inventory;
import com.example.engine.world.Item;
import com.example.engine.world.Mob;
import com.example.engine.world.PathFinder;
import com.example.engine.world.SaveGame;
import com.example.engine.world.Settings;
import com.example.engine.world.World;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

import static com.example.Check.*;

public class GameTest {
    public static void run() throws Exception {
        health();
        inventory();
        attack();
        items();
        animation();
        mob();
        gameState();
        pathFinder();
        settings();
        saveGame();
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

    static void animation() {
        Node node = new Scene().add(null, Material.matt(1, 1, 1));

        Animation a = new Animation()
                .key(0.0f, new Vertex(0, 0, 0))
                .key(2.0f, new Vertex(0, 10, 0));
        a.loop = false;

        check("Animation: Laenge", near(a.length(), 2.0f), a.length() + "");

        a.update(node, 1.0f);
        check("Animation: Mitte ist zwischen den Punkten",
              node.position.y > 3.0f && node.position.y < 7.0f,
              String.format("y = %.2f", node.position.y));

        a.update(node, 1.5f);
        check("Animation: endet am letzten Punkt", near(node.position.y, 10.0f),
              String.format("y = %.2f", node.position.y));
        check("Animation: stoppt ohne Schleife", !a.running(), "");

        Animation loop = new Animation().key(0, new Vertex(0,0,0)).key(1, new Vertex(0,5,0));
        loop.update(node, 2.4f);
        check("Animation: Schleife laeuft weiter", loop.running() && loop.time() < 1.0f,
              String.format("t = %.2f", loop.time()));
    }

    static void mob() {
        Scene scene = new Scene();
        World world = new World(scene);
        world.ground(30);

        Mob m = world.spawn(new Mob(0, 0, 0).name("W"));
        m.sightRange = 10;
        m.sightAngle = 60;
        m.facing = 0;

        check("Mob: sieht geradeaus", m.sees(new Vertex(0, 0, -5)), "");
        check("Mob: sieht nicht nach hinten", !m.sees(new Vertex(0, 0, 5)), "");
        check("Mob: sieht nicht zu weit", !m.sees(new Vertex(0, 0, -50)), "");

        m.state = Mob.State.IDLE;
        m.think(world, new Vertex(0, 0, -5), 0.016f);
        check("Mob: wechselt zu Verfolgen", m.state == Mob.State.CHASE, m.state + "");

        m.think(world, new Vertex(0, 0, -1), 0.016f);
        check("Mob: wechselt zu Angriff", m.state == Mob.State.ATTACK, m.state + "");

        m.think(world, new Vertex(0, 0, -40), 0.016f);
        check("Mob: verliert das Ziel", m.state == Mob.State.CHASE, m.state + "");

        m.hurt(99);
        m.think(world, new Vertex(0, 0, -1), 0.016f);
        check("Mob: tot bleibt tot", m.state == Mob.State.DEAD, m.state + "");

        Mob p = world.spawn(new Mob(0, 0, 0));
        p.patrol(new Vertex(5, 0, 0), new Vertex(-5, 0, 0));
        check("Mob: Patrouille startet", p.state == Mob.State.PATROL, p.state + "");

        p.sightRange = 0.1f;
        for (int i = 0; i < 200; i++) p.think(world, new Vertex(99, 0, 99), 1f / 60f);
        check("Mob: Patrouille bewegt sich", Math.abs(p.body.velocity.x) > 0.1f,
              String.format("vx = %.2f", p.body.velocity.x));
    }

    static void gameState() {
        check("Zustand: im Spiel kein Zeiger", !GameState.PLAYING.showsCursor(), "");
        check("Zustand: Pause zeigt Zeiger", GameState.PAUSED.showsCursor(), "");
        check("Zustand: nur im Spiel laeuft die Welt",
              GameState.PLAYING.runsWorld() && !GameState.PAUSED.runsWorld()
              && !GameState.MENU.runsWorld(), "");
    }

    static void pathFinder() {
        PathFinder open = new PathFinder(10.0f, 1.0f);
        open.bake(List.of(), 0.5f);

        List<Vertex> path = open.find(new Vertex(-4, 0, -4), new Vertex(4, 0, 4), 0.5f);

        check("Weg: freies Feld ergibt einen Weg", !path.isEmpty(), path.size() + " Punkte");
        check("Weg: beginnt beim Start",
              !path.isEmpty() && near(path.get(0).x, -3.5f) && near(path.get(0).z, -3.5f),
              path.isEmpty() ? "leer" : path.get(0).x + " / " + path.get(0).z);
        check("Weg: endet beim Ziel",
              !path.isEmpty() && near(path.get(path.size() - 1).x, 4.5f)
                              && near(path.get(path.size() - 1).z, 4.5f),
              path.isEmpty() ? "leer" : path.get(path.size() - 1).x + "");
        check("Weg: diagonal ist kuerzer als ringsherum", path.size() <= 10, path.size() + " Punkte");

        PathFinder wall = new PathFinder(10.0f, 1.0f);
        wall.bake(List.of(Collider.box(new Vertex(0, 0, 0), new Vertex(0.5f, 1.0f, 6.0f))), 0.5f);

        check("Weg: Mauer ist gesperrt", wall.blocked(wall.cellX(0.0f), wall.cellZ(0.0f)), "");
        check("Weg: neben der Mauer ist frei", !wall.blocked(wall.cellX(4.0f), wall.cellZ(4.0f)), "");

        List<Vertex> around = wall.find(new Vertex(-3, 0, 0), new Vertex(3, 0, 0), 0.5f);

        check("Weg: fuehrt um die Mauer herum", around.size() > 7, around.size() + " Punkte");
        check("Weg: kreuzt die Mauer nicht", clearOf(around, wall), "");

        PathFinder box = new PathFinder(10.0f, 1.0f);
        box.bake(List.of(
                Collider.box(new Vertex(6, 0, 5), new Vertex(2.0f, 1.0f, 0.5f)),
                Collider.box(new Vertex(6, 0, 7), new Vertex(2.0f, 1.0f, 0.5f)),
                Collider.box(new Vertex(5, 0, 6), new Vertex(0.5f, 1.0f, 2.0f)),
                Collider.box(new Vertex(7, 0, 6), new Vertex(0.5f, 1.0f, 2.0f))), 0.5f);

        check("Weg: eingemauertes Ziel ergibt keinen Weg",
              box.find(new Vertex(0, 0, 0), new Vertex(6, 0, 6), 0.5f).isEmpty(), "");
        check("Weg: ausserhalb des Feldes ergibt keinen Weg",
              open.find(new Vertex(0, 0, 0), new Vertex(99, 0, 99), 0.5f).isEmpty(), "");
    }

    static boolean clearOf(List<Vertex> path, PathFinder finder) {
        for (Vertex point : path) {
            if (finder.blocked(finder.cellX(point.x), finder.cellZ(point.z))) {
                return false;
            }
        }
        return !path.isEmpty();
    }

    static void settings() {
        float[] fov = {60.0f};
        float[] bloom = {0.08f};

        Settings settings = new Settings()
                .register("sichtfeld", new Settings.FloatValue() {
                    public float get() { return fov[0]; }
                    public void set(float v) { fov[0] = v; }
                })
                .register("ueberstrahlen", new Settings.FloatValue() {
                    public float get() { return bloom[0]; }
                    public void set(float v) { bloom[0] = v; }
                });

        check("Einstellungen: setzen", settings.set("sichtfeld", 90.0f) && near(fov[0], 90.0f), fov[0] + "");
        check("Einstellungen: unbekannt abgelehnt", !settings.set("quatsch", 1.0f), "");

        String text = settings.write();
        check("Einstellungen: schreiben", text.contains("sichtfeld 90.0"), text.trim().replace("\n", " | "));

        fov[0] = 10.0f;
        int applied = settings.read(text);
        check("Einstellungen: lesen stellt her", near(fov[0], 90.0f) && applied == 2, fov[0] + ", " + applied);

        check("Einstellungen: Muell wird ignoriert",
              settings.read("kaputt\nsichtfeld keinezahl\n# hallo\n") == 0, "");

        settings.reset();
        check("Einstellungen: zuruecksetzen", near(fov[0], 60.0f), fov[0] + "");
    }

    static void saveGame() throws Exception {
        Path file = Files.createTempFile("agej", ".sav");

        SaveGame out = new SaveGame();
        out.world = "arena";
        out.position = new Vertex(1.5f, 2.5f, -3.5f);
        out.yaw = 45.0f;
        out.playTime = 123.5f;
        out.save(file);

        SaveGame in = new SaveGame();
        check("Spielstand: laedt", in.load(file), "");
        check("Spielstand: Welt", in.world.equals("arena"), in.world);
        check("Spielstand: Ort", near(in.position.x, 1.5f) && near(in.position.z, -3.5f), in.position.toString());
        check("Spielstand: Blick und Zeit", near(in.yaw, 45.0f) && near(in.playTime, 123.5f),
              in.yaw + ", " + in.playTime);
        check("Spielstand: fehlende Datei", !new SaveGame().load(Path.of("/gibt/es/nicht.sav")), "");

        Files.deleteIfExists(file);
    }
}
