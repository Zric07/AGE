package com.example.game.arena;

import java.util.ArrayList;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.ui.Bar;
import com.example.engine.ui.Button;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.world.Mob;
import com.example.engine.world.Player;

public class Arena extends Game {
    private final Material red = Material.matt(0.8f, 0.15f, 0.12f);
    private Player player;
    private Vertex start;
    private Bar life;
    private Label info;
    private Label result;
    private int wave;

    public Arena() {
        super("AGEJ - Arena", 1280, 720);
    }

    @Override
    protected void start() {
        start = load("default");
        player = world.player(new Player(start.x, start.y, start.z));
        player.health.onDeath((health, amount) -> {
            result.caption = "Du hast Welle " + wave + " erreicht.";
            menus.show("verloren");
        });
        world.bakePath(20.0f, 0.5f, 0.5f);

        buildMenus();
        menus.show("start");
    }

    private void buildMenus() {
        Frame title = menus.page("start");
        title.stack(new Label("ARENA").centred(true).size(2.2f));
        title.gap(24.0f);
        title.stack(new Button("Spielen").onPress(this::newGame));
        title.stack(new Button("Steuerung").onPress(() -> menus.show("steuerung")));
        title.stack(new Button("Beenden").onPress(this::quit));

        Frame help = menus.page("steuerung");
        help.stack(new Label("Steuerung").centred(true).size(1.6f));
        help.stack(new Label("W A S D laufen, Maus umsehen"));
        help.stack(new Label("Klick schiessen, Esc Pause"));
        help.gap(24.0f);
        help.stack(new Button("Zurueck").onPress(menus::back));

        Frame pause = menus.page("pause").column(340.0f).colour(0.0f, 0.0f, 0.0f, 0.6f);
        pause.stack(new Label("PAUSE").centred(true).size(1.6f));
        pause.stack(new Button("Weiter").onPress(menus::close));
        pause.stack(new Button("Steuerung").onPress(() -> menus.show("steuerung")));
        pause.stack(new Button("Hauptmenue").onPress(() -> menus.show("start")));

        Frame over = menus.page("verloren");
        over.stack(new Label("VERLOREN").centred(true).size(2.0f));
        result = over.stack(new Label("").centred(true));
        over.gap(24.0f);
        over.stack(new Button("Nochmal").onPress(this::newGame));
        over.stack(new Button("Hauptmenue").onPress(() -> menus.show("start")));

        Frame hud = menus.overlay("hud");
        hud.at(24.0f, 24.0f);
        hud.size(320.0f, 0.0f);
        life = hud.stack(new Bar("Leben").fraction(1.0f));
        info = hud.stack(new Label(""));
        hud.fitHeight();
        menus.open("hud");
    }

    @Override
    protected void update(float dt) {
        if (pressed(Key.ESCAPE)) {
            if (!menus.isOpen()) {
                menus.show("pause");
            } else if (menus.current().equals("pause")) {
                menus.close();
            }
        }

        audio.pause(menus.isOpen());

        if (clicked()) {
            shoot();
        }

        life.fraction(player.health.fraction());
        lookAround(player);
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (menus.isOpen()) {
            return;
        }

        walk(player);
        simulate(dt);

        if (world.mobs().isEmpty()) {
            nextWave();
        }
    }

    private void newGame() {
        for (Mob mob : new ArrayList<>(world.mobs())) {
            removeEnemy(mob);
        }

        player.body.position = new Vertex(start.x, start.y, start.z);
        player.health.full();
        wave = 0;
        nextWave();
        menus.close();
    }

    private void nextWave() {
        wave++;
        info.caption = "Welle " + wave;

        for (int i = 0; i < wave * 2; i++) {
            float angle = i * 6.2832f / (wave * 2);
            spawnEnemy((float) Math.cos(angle) * 12.0f, (float) Math.sin(angle) * 12.0f);
        }
    }

    private void spawnEnemy(float x, float z) {
        Mob enemy = new Mob(x, 0.0f, z).name("Gegner");
        enemy.speed = 1.5f + wave * 0.2f;
        enemy.sightRange = 40.0f;
        enemy.sightAngle = 180.0f;
        enemy.show(scene.add(Mesh.capsule(1.4f, 0.35f, 12, 6), red));
        enemy.behaviour((mob, world, dt) -> mob.think(world, player.body.position, dt));
        enemy.onAttack((mob, damage) -> player.health.damage(damage));
        world.spawn(enemy);
    }

    private void removeEnemy(Mob mob) {
        Mesh body = mob.node.mesh;
        world.remove(mob);
        body.destroy();
    }

    private void shoot() {
        Mob target = null;
        float closest = 30.0f;

        for (Mob mob : world.mobs()) {
            Vertex toMob = mob.body.position.add(new Vertex(0.0f, 0.8f, 0.0f)).subtract(camera.position);
            float distance = toMob.length();

            if (distance < closest && toMob.normalize().dot(camera.forward()) > 0.98f) {
                closest = distance;
                target = mob;
            }
        }

        if (target != null) {
            target.hurt(5.0f);

            if (!target.alive()) {
                removeEnemy(target);
            }
        }
    }
}
