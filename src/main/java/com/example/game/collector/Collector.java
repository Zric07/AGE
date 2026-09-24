package com.example.game.collector;

import com.example.engine.Game;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.world.Item;
import com.example.engine.world.Player;

public class Collector extends Game {
    private Player player;
    private Label counter;
    private Label help;
    private int goal;

    public Collector() {
        super("AGEJ - Kristalle sammeln", 1280, 720);
    }

    @Override
    protected void start() {
        Vertex start = load("default");
        player = world.player(new Player(start.x, start.y, start.z));

        for (int i = 0; i < 5; i++) {
            float angle = i * 1.2566f;
            placeCrystal((float) Math.cos(angle) * 6.0f, (float) Math.sin(angle) * 6.0f);
        }

        goal = world.items().size();
        player.inventory.capacity = goal;

        Frame hud = menus.overlay("hud");
        hud.at(24.0f, 24.0f);
        hud.size(360.0f, 0.0f);
        Language.bundle("sammler");
        counter = hud.stack(new Label(""));
        help = hud.stack(new Label("").tint(gui.theme.textOff));
        hud.fitHeight();
        menus.open("hud");

        input.cursorFree(false);
        showCount();
    }

    @Override
    protected void update(float dt) {
        if (pressed("pause")) {
            quit();
        }

        boolean pad = controls.padUsed();
        help.key("sammler.hilfe", controls.describe("benutzen", pad), controls.describe("pause", pad));

        if (pressed("benutzen")) {
            Item seen = world.look(camera.position, camera.forward());

            if (seen != null && player.inventory.take(world, seen)) {
                showCount();
            }
        }

        lookAround(player);
    }

    @Override
    protected void fixedUpdate(float dt) {
        walk(player);
        simulate(dt);
    }

    private void placeCrystal(float x, float z) {
        Material glow = new Material(new Vertex(0.3f, 0.8f, 1.0f), 0.0f, 0.2f);
        glow.emissive = new Vertex(0.6f, 1.6f, 2.0f);

        world.add(new Item("Kristall", x, 0.6f, z)
                .show(scene.add(Mesh.sphere(12, 16), glow).position(x, 0.6f, z).scale(0.25f)));
    }

    private void showCount() {
        int found = player.inventory.size();

        if (found >= goal) {
            counter.key("sammler.fertig");
        } else {
            counter.key("sammler.zahl", found, goal);
        }
    }
}
