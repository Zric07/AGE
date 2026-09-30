package com.example.game.testwelt;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.math.Vertex;
import com.example.engine.sky.Weather;
import com.example.engine.ui.Button;
import com.example.engine.ui.Checkbox;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.Slider;
import com.example.engine.world.Player;

public class Testwelt extends Game {
    private static final float FAST_DAY = 120.0f;
    private static final float FLY_SPEED = 9.0f;
    private static final int[] WEATHER_KEYS = { Key.NUM_1, Key.NUM_2, Key.NUM_3, Key.NUM_4, Key.NUM_5, Key.NUM_6 };

    private final String worldName;
    private Player player;
    private Weather weather;
    private Frame panel;
    private Slider hours;
    private Label weatherLine;
    private Checkbox fast;
    private Checkbox automatic;
    private Checkbox flyBox;
    private Checkbox statsBox;
    private final Button[] weatherButtons = new Button[Weather.Kind.values().length];
    private boolean pointer;
    private boolean flying;
    private float worldDay;

    public Testwelt(String worldName) {
        super("AGEJ - Testwelt", 1600, 900);
        this.worldName = worldName;
        menusControlCursor = false;
    }

    @Override
    protected void start() {
        Language.bundle("testwelt");
        Vertex start = load(worldName);
        player = world.player(new Player(start.x, start.y, start.z));
        camera.look(-120.0f, -4.0f);

        worldDay = scene.dayLength == FAST_DAY ? 0.0f : scene.dayLength;
        weather = scene.weather;

        if (weather == null) {
            weather = new Weather(Weather.Kind.FAIR);
            scene.weather = weather;
        }

        buildPanel();
        pointer(false);
    }

    private void buildPanel() {
        panel = menus.overlay("testwelt", new Frame("").bare().colour(0.06f, 0.07f, 0.08f, 0.82f));
        panel.at(18.0f, 18.0f);
        panel.size(340.0f, 0.0f);

        panel.stack(new Label("").size(1.25f)).key("testwelt.titel");
        hours = panel.stack(new Slider("", 0.0f, 24.0f).step(0.25f));
        hours.key("testwelt.uhrzeit");
        hours.shown(value -> time(scene.time));
        hours.onChange(value -> scene.time(value));
        hours.tip(Language.text("testwelt.uhrzeit.tipp"));
        fast = panel.stack(new Checkbox(""));
        fast.key("testwelt.zeitraffer");
        fast.onChange(on -> scene.dayLength = on ? FAST_DAY : worldDay);
        fast.tip(Language.text("testwelt.zeitraffer.tipp"));

        panel.gap(6.0f);
        weatherLine = panel.stack(new Label(""));
        Panel grid = panel.stack(Panel.even(3));

        for (Weather.Kind kind : Weather.Kind.values()) {
            Button button = grid.add(new Button(""));
            button.key(kind.key());
            button.onPress(() -> weather.set(kind));
            button.tip(Language.text("testwelt.taste", kind.ordinal() + 1));
            weatherButtons[kind.ordinal()] = button;
        }

        automatic = panel.stack(new Checkbox(""));
        automatic.key("testwelt.automatik");
        automatic.onChange(on -> weather.cycle = on ? 3.0f : 0.0f);
        automatic.checked(weather.cycle > 0.0f);
        automatic.tip(Language.text("testwelt.automatik.tipp"));
        Checkbox quick = panel.stack(new Checkbox(""));
        quick.key("testwelt.schnell");
        quick.onChange(on -> weather.change = on ? 4.0f : 40.0f);
        quick.tip(Language.text("testwelt.schnell.tipp"));

        panel.gap(6.0f);
        flyBox = panel.stack(new Checkbox(""));
        flyBox.key("testwelt.fliegen");
        flyBox.onChange(this::fly);
        statsBox = panel.stack(new Checkbox(""));
        statsBox.key("testwelt.leistung");
        statsBox.onChange(this::showStats);

        Panel row = panel.stack(Panel.even(2));
        row.add(new Button("")).onPress(this::openOptions).key("testwelt.einstellungen");
        row.add(new Button("")).onPress(this::quit).key("testwelt.beenden");

        panel.gap(4.0f);
        panel.stack(new Label("").tint(gui.theme.textOff).wrap()).key("testwelt.hilfe");
        panel.fitHeight();
        menus.open("testwelt");
    }

    @Override
    protected void update(float dt) {
        keys();
        refreshPanel();

        if (flying) {
            flyAround(dt);
        } else {
            lookAround(player);
        }
    }

    private void keys() {
        boolean typing = gui.typing() != null;
        boolean optionsOpen = options != null && options.isOpen();

        if (!typing && pressed(Key.TAB) && !optionsOpen) {
            pointer(!pointer);
        }
        if (pressed("pause") && !optionsOpen) {
            pointer(true);
        }

        input.cursorFree(pointer || optionsOpen);

        if (typing) {
            return;
        }

        for (int i = 0; i < WEATHER_KEYS.length; i++) {
            if (pressed(WEATHER_KEYS[i])) {
                weather.set(Weather.Kind.values()[i]);
            }
        }

        if (pressed(Key.T)) {
            fast.toggle();
        }
        if (pressed(Key.F)) {
            flyBox.toggle();
        }
        if (pressed(Key.H)) {
            menus.toggle("testwelt");
        }
        if (pressed(Key.UP) || pressed(Key.RIGHT)) {
            scene.time(scene.time + 1.0f);
        }
        if (pressed(Key.DOWN) || pressed(Key.LEFT)) {
            scene.time(scene.time - 1.0f);
        }
    }

    private void pointer(boolean free) {
        pointer = free;
        input.cursorFree(free);
    }

    private void refreshPanel() {
        if (!hours.dragging()) {
            hours.value(scene.time);
        }

        String now = Language.text(weather.kind().key());
        weatherLine.key(weather.settled() ? "testwelt.wetter" : "testwelt.wetter.wechsel", now);

        for (Weather.Kind kind : Weather.Kind.values()) {
            weatherButtons[kind.ordinal()].selected = weather.kind() == kind;
        }

        if (fast.checked != (scene.dayLength == FAST_DAY)) {
            fast.checked(scene.dayLength == FAST_DAY);
        }
        if (statsBox.checked != statsShown()) {
            statsBox.checked(statsShown());
        }
    }

    private static String time(float hours) {
        int minutes = Math.round(hours * 60.0f) % (24 * 60);
        return String.format("%02d:%02d", minutes / 60, minutes % 60);
    }

    private void fly(boolean on) {
        flying = on;

        if (on) {
            world.player(null);
        } else {
            float ground = scene.terrain != null ? scene.terrain.height(camera.position.x, camera.position.z) : 0.0f;
            player = world.player(new Player(camera.position.x, Math.max(camera.position.y - player.eyeHeight, ground),
                    camera.position.z));
        }
    }

    private void flyAround(float dt) {
        turnCamera();

        if (input.cursorFree()) {
            return;
        }

        float speed = FLY_SPEED * (controls.down("rennen") ? 4.0f : 1.0f) * dt;
        Vertex forward = camera.forward();
        Vertex right = camera.right();
        Vertex move = forward.mul(controls.axis("zurueck", "vor")).add(right.mul(controls.axis("links", "rechts")));

        if (controls.down("springen")) {
            move = move.add(new Vertex(0.0f, 1.0f, 0.0f));
        }
        if (controls.down("ducken")) {
            move = move.add(new Vertex(0.0f, -1.0f, 0.0f));
        }

        Vertex next = camera.position.add(move.mul(speed));

        if (scene.terrain != null) {
            next.y = Math.max(next.y, scene.terrain.height(next.x, next.z) + 0.5f);
        }
        camera.position.set(next);
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (!flying) {
            walk(player);
        }
        simulate(dt);
    }
}
