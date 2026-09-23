package com.example.engine;

import java.util.HashSet;
import java.util.Set;

import com.example.engine.audio.Audio;
import com.example.engine.math.Vertex;
import com.example.engine.render.Camera;
import com.example.engine.render.Renderer;
import com.example.engine.scene.Scene;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Input;
import com.example.engine.ui.Menus;
import com.example.engine.ui.Window;
import com.example.engine.world.Emitter;
import com.example.engine.world.Player;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

public abstract class Game {
    private static final float STEP = 1.0f / 60.0f;
    private static final int MAX_STEPS = 5;
    private static final float MAX_FRAME = 0.25f;

    protected final Scene scene = new Scene();
    protected final World world = new World(scene);
    protected final Camera camera = new Camera(new Vertex(0.0f, 1.8f, 4.0f));
    protected final Renderer renderer = new Renderer();
    protected final Gui gui = new Gui();
    protected final Audio audio = new Audio();
    protected final Menus menus = new Menus(gui);

    protected Window window;
    protected Input input;

    private final String title;
    private final int width;
    private final int height;
    private final Set<Integer> held = new HashSet<>();
    private boolean mouseHeld;

    protected Game(String title, int width, int height) {
        this.title = title;
        this.width = width;
        this.height = height;
    }

    public final void run() {
        window = new Window(width, height, title);

        try {
            input = new Input(window.handle());
            renderer.init(scene);
            gui.init(renderer.shader());
            audio.start();

            start();
            bake();
            loop();
            stop();
        } finally {
            audio.stop();
            gui.destroy();
            renderer.destroy();
            window.destroy();
        }
    }

    protected abstract void start();

    protected void update(float dt) {
    }

    protected void fixedUpdate(float dt) {
    }

    protected void stop() {
    }

    public void quit() {
        window.close();
    }

    protected Vertex load(String worldName) {
        WorldFile file = new WorldFile();

        file.load(world, worldName);
        return file.playerStart();
    }

    protected void bake() {
        renderer.shadowLevels(scene.cascades);
        renderer.refreshPointShadows();
        renderer.bake(scene);
    }

    protected boolean key(int key) {
        return input.key(key);
    }

    protected boolean pressed(int key) {
        boolean down = input.key(key);
        boolean fresh = down && !held.contains(key);

        if (down) {
            held.add(key);
        } else {
            held.remove(key);
        }
        return fresh;
    }

    protected boolean clicked() {
        boolean down = input.mouseDown();
        boolean fresh = down && !mouseHeld && !input.cursorFree();
        mouseHeld = down;
        return fresh;
    }

    protected void walk(Player player) {
        boolean active = !input.cursorFree();

        player.forward = active && key(Key.W);
        player.back = active && key(Key.S);
        player.left = active && key(Key.A);
        player.right = active && key(Key.D);
        player.sprinting = active && key(Key.SHIFT);
        player.crouching = active && key(Key.CONTROL);

        if (active && key(Key.SPACE)) {
            player.jump();
        }
    }

    protected void lookAround(Player player) {
        if (!input.cursorFree()) {
            camera.rotate(input.deltaX(), input.deltaY());
            player.look(camera);
        }
        player.apply(camera);
    }

    protected void simulate(float dt) {
        world.update(dt);

        for (Emitter emitter : world.emitters()) {
            int count = emitter.due(dt);
            emitter.flicker(dt);

            if (count > 0) {
                renderer.particles().spawn(emitter.kind, emitter.position, emitter.direction, emitter.spread,
                        emitter.color, emitter.size, emitter.life, count);
            }
        }
    }

    private void loop() {
        long last = System.nanoTime();
        float accumulator = 0.0f;

        while (!window.shouldClose()) {
            long now = System.nanoTime();
            float frame = Math.min((now - last) / 1_000_000_000f, MAX_FRAME);
            last = now;

            handleGui();
            update(frame);
            followMenus();
            audio.listener(camera.position, camera.forward());
            audio.update(world, frame);
            input.endFrame();

            accumulator += frame;

            for (int i = 0; i < MAX_STEPS && accumulator >= STEP; i++) {
                fixedUpdate(STEP);
                accumulator -= STEP;
            }

            if (accumulator > STEP) {
                accumulator = 0.0f;
            }

            world.stream(camera.position);
            scene.animate(frame);
            renderer.draw(scene, camera, window.width(), window.height(), frame);
            gui.draw(window.width(), window.height());
            window.swap();
        }
    }

    private void followMenus() {
        if (menus.used() && input.cursorFree() != menus.isOpen()) {
            input.cursorFree(menus.isOpen());
        }
    }

    private void handleGui() {
        boolean cursor = input.cursorFree();

        gui.screen(window.width(), window.height());
        gui.update(input.mouseX(), input.mouseY(), cursor && input.mouseDown());

        if (!cursor) {
            gui.focus(null);
            return;
        }

        for (char typed : input.typed().toCharArray()) {
            gui.type(typed);
        }
        if (input.backspacePressed()) {
            gui.backspace();
        }
    }
}
