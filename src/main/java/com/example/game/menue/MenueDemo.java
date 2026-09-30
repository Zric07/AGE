package com.example.game.menue;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.math.Vertex;
import com.example.engine.ui.Layout;
import com.example.engine.ui.Window;
import com.example.engine.world.Player;

public class MenueDemo extends Game {
    private static final float BAR = 388.0f;

    private Layout menu;
    private Layout hud;
    private Player player;
    private boolean playing;
    private int points;
    private float clock;

    public MenueDemo() {
        super("AGEJ - Oberflächen-Beispiel", 1600, 900);
        menusControlCursor = false;
    }

    @Override
    protected void start() {
        Vertex start = load("default");
        player = world.player(new Player(start.x, start.y, start.z));

        menu = layout("hauptmenue");
        hud = layout("anzeige").hide();

        menu.onPress("spielen", () -> play(true));
        menu.onPress("einstellungen", this::openOptions);
        menu.onPress("beenden", this::quit);
        menu.onChange("lautstaerke", audio::master);
        menu.onToggle("vollbild", on -> {
            graphics.mode = on ? Window.Mode.FULLSCREEN : Window.Mode.WINDOW;
            applyGraphics();
        });
        input.cursorFree(true);
    }

    private void play(boolean on) {
        playing = on;
        menu.visible(!on);
        hud.visible(on);
        input.cursorFree(!on);
    }

    @Override
    protected void update(float dt) {
        if (pressed(Key.TAB) || pressed(Key.ESCAPE)) {
            play(!playing);
        }
        if (!playing) {
            return;
        }

        lookAround(player);
        clock += dt;

        if (clock >= 1.0f) {
            clock -= 1.0f;
            points += 10;
            hud.text("punkte", "Punkte: " + points);
        }

        float health = 0.55f + 0.45f * (float) Math.sin(points * 0.05f);
        hud.size("leben", BAR * health, 16.0f);
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (playing) {
            walk(player);
        }
        simulate(dt);
    }
}
