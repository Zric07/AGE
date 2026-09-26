package com.example.engine;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.example.engine.assets.Resources;
import com.example.engine.audio.Audio;
import com.example.engine.audio.Bus;
import com.example.engine.cinema.Cutscene;
import com.example.engine.cinema.Sequence;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.netcode.Command;
import com.example.engine.render.Camera;
import com.example.engine.render.Renderer;
import com.example.engine.scene.Scene;
import com.example.engine.tools.CrashReport;
import com.example.engine.tools.FrameStats;
import com.example.engine.tools.HotReload;
import com.example.engine.tools.StatsView;
import com.example.engine.ui.Controls;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Gamepad;
import com.example.engine.ui.Gui;
import com.example.engine.ui.Input;
import com.example.engine.ui.Language;
import com.example.engine.ui.Menus;
import com.example.engine.ui.Text;
import com.example.engine.ui.Window;
import com.example.engine.world.Emitter;
import com.example.engine.world.Player;
import com.example.engine.world.Settings;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

public abstract class Game {
    private static final float STEP = 1.0f / 60.0f;
    private static final int MAX_STEPS = 5;
    private static final float MAX_FRAME = 0.25f;
    private static final float REPEAT_DELAY = 0.40f;
    private static final float REPEAT_EVERY = 0.11f;

    protected final Scene scene = new Scene();
    protected final World world = new World(scene);
    protected final Camera camera = new Camera(new Vertex(0.0f, 1.8f, 4.0f));
    protected final Renderer renderer = new Renderer();
    protected final Gui gui = new Gui();
    protected final Audio audio = new Audio();
    protected final Menus menus = new Menus(gui);
    protected final Settings settings = new Settings();
    protected final GraphicsSettings graphics = new GraphicsSettings();
    protected final Gamepad gamepad = new Gamepad();
    protected final FrameStats stats = new FrameStats();

    protected Window window;
    protected Input input;
    protected Controls controls;
    protected Options options;

    public boolean invertLook;
    public float padLook = 900.0f;
    public String language = Language.FALLBACK;

    private final String title;
    private final int width;
    private final int height;
    private final Set<Integer> held = new HashSet<>();
    private final Map<String, Float> repeats = new HashMap<>();
    private boolean backUsed;
    private float frameTime = STEP;
    private Frame statsFrame;
    private HotReload reload;
    private Cutscene cutscene;

    protected Game(String title, int width, int height) {
        this.title = title;
        this.width = width;
        this.height = height;
    }

    public final void run() {
        CrashReport.folder(dataFolder().resolve("absturz"));
        CrashReport.install(title);
        CrashReport.detail("Grafikkarte", () -> renderer.gpu().describe());
        CrashReport.detail("Einstellungen", this::settingsText);
        CrashReport.detail("Leistung", stats::report);

        try {
            play();
        } catch (Throwable failure) {
            Path report = CrashReport.write(failure, "Hauptschleife");

            if (report != null) {
                System.err.println("Absturzbericht geschrieben: " + report.toAbsolutePath());
            }
            throw failure;
        }
    }

    private void play() {
        graphics.width = width;
        graphics.height = height;
        window = new Window(width, height, title);

        try {
            input = new Input(window.handle());
            controls = new Controls(input, gamepad).standard();
            renderer.init(scene);
            gui.init(renderer.shader());
            gui.paintUnder(this::drawCutscene);
            audio.start();
            Language.onChange(gui::translate);

            registerSettings();
            start();
            registerControls();
            settings.load(settingsFile());
            Language.use(language);
            options = new Options(this);
            applyGraphics();
            statsFrame = gui.add(new Frame("").bare().colour(0.0f, 0.0f, 0.0f, 0.0f).anchor(1.0f, 0.0f).fitContent());
            statsFrame.stack(new StatsView(stats, renderer));
            statsFrame.visible = false;
            watchFiles();

            bake();
            loop();
            stop();
        } finally {
            if (reload != null) {
                reload.close();
            }
            settings.save(settingsFile());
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

    protected Path settingsFile() {
        return dataFolder().resolve("agej.cfg");
    }

    public static Path dataFolder() {
        if (Boolean.getBoolean("agej.installiert")) {
            return Path.of(System.getProperty("user.home"), ".agej");
        }
        return Path.of("");
    }

    public void quit() {
        window.close();
    }

    public void openOptions() {
        if (options != null) {
            options.open();
        }
    }

    public void applyGraphics() {
        graphics.apply(renderer);

        if (window != null) {
            graphics.apply(window);
        }
        gui.userScale = graphics.uiScale;
    }

    public void saveSettings() {
        settings.save(settingsFile());
    }

    protected void worldChanged(String name) {
    }

    private void watchFiles() {
        reload = HotReload.start();

        if (reload == null) {
            return;
        }

        reload.on("/shaders/", file -> {
            int count = renderer.reloadShader(file.substring("/shaders/".length()));
            System.out.println(count > 0 ? "Neu geladen: " + file + " (" + count + " Programme)" : "Unveraendert: " + file);
        });
        reload.on("/lang/", file -> {
            Language.use(Language.current().code);
            System.out.println("Neu geladen: " + file);
        });
        reload.on("/textures/", file -> {
            int count = renderer.reloadTexture(file);
            System.out.println("Neu geladen: " + file + " (" + count + " Texturen)");
        });
        reload.on("/worlds/", file -> {
            String name = file.substring("/worlds/".length());
            worldChanged(name.endsWith(".world") ? name.substring(0, name.length() - 6) : name);
        });
        System.out.println("Neuladen aktiv: " + reload.folders() + " Ordner in " + Resources.source());
    }

    protected void settle() {
        System.gc();
        stats.quiet();
    }

    public boolean statsShown() {
        return statsFrame != null && statsFrame.visible;
    }

    public void showStats(boolean shown) {
        if (statsFrame == null || statsFrame.visible == shown) {
            return;
        }

        statsFrame.visible = shown;
        renderer.gpuTimes().enable(shown);

        if (shown) {
            System.out.println(renderer.report());
            System.out.println(stats.report());
        }
    }

    private String settingsText() {
        try {
            return "\n" + Files.readString(settingsFile());
        } catch (IOException | RuntimeException missing) {
            return "keine";
        }
    }

    protected Vertex load(String worldName) {
        WorldFile file = new WorldFile();

        file.load(world, worldName);
        return file.playerStart();
    }

    protected void bake() {
        Mesh.prepare(scene.meshes());
        renderer.shadowLevels(scene.cascades);
        renderer.refreshPointShadows();
        renderer.bake(scene);
        settle();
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
        return fresh && !(backUsed && key == Key.ESCAPE);
    }

    protected boolean pressed(String action) {
        if (backUsed && ("pause".equals(action) || "menue_zurueck".equals(action))) {
            return false;
        }
        return controls.pressed(action);
    }

    protected boolean down(String action) {
        return controls.down(action);
    }

    protected boolean clicked() {
        return !input.cursorFree() && controls.pressed("angriff");
    }

    protected void walk(Player player) {
        boolean active = !input.cursorFree();

        player.forward = false;
        player.back = false;
        player.left = false;
        player.right = false;
        player.moveForward = active ? controls.axis("zurueck", "vor") : 0.0f;
        player.moveRight = active ? controls.axis("links", "rechts") : 0.0f;
        player.sprinting = active && controls.down("rennen");
        player.crouching = active && controls.down("ducken");

        if (active && controls.down("springen")) {
            player.jump();
        }
    }

    protected void lookAround(Player player) {
        if (turnCamera()) {
            player.look(camera);
        }
        player.apply(camera);
    }

    protected boolean turnCamera() {
        if (input.cursorFree()) {
            return false;
        }

        float stickX = controls.axis("blick_links", "blick_rechts") * padLook * frameTime;
        float stickY = controls.axis("blick_hoch", "blick_runter") * padLook * frameTime;
        float flip = invertLook ? -1.0f : 1.0f;

        camera.rotate(input.deltaX() + stickX, (input.deltaY() + stickY) * flip);
        return true;
    }

    protected Command input(Command into) {
        boolean active = !input.cursorFree();

        into.forward = active ? controls.axis("zurueck", "vor") : 0.0f;
        into.right = active ? controls.axis("links", "rechts") : 0.0f;
        into.yaw = camera.yaw();
        into.pitch = camera.pitch();
        into.buttons = 0;

        if (active) {
            into.buttons |= controls.down("springen") ? Command.JUMP : 0;
            into.buttons |= controls.down("rennen") ? Command.SPRINT : 0;
            into.buttons |= controls.down("ducken") ? Command.CROUCH : 0;
            into.buttons |= controls.down("angriff") ? Command.FIRE : 0;
            into.buttons |= controls.down("zielen") ? Command.AIM : 0;
            into.buttons |= controls.down("benutzen") ? Command.USE : 0;
        }
        return into;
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

    protected Cutscene cutscene(String name) {
        cutscene = new Cutscene(Sequence.load(name), scene, camera, audio);
        return cutscene;
    }

    protected Cutscene cutscene() {
        return cutscene;
    }

    protected boolean inCutscene() {
        return cutscene != null;
    }

    protected void cutsceneEnded(Cutscene finished) {
        finished.restore();
    }

    private void runCutscene(float frame) {
        if (cutscene == null) {
            return;
        }
        if (pressed(Key.ESCAPE) || controls.pressed("menue_zurueck")) {
            cutscene.skip();
        }

        cutscene.update(frame);

        if (cutscene.finished()) {
            Cutscene finished = cutscene;
            cutscene = null;
            cutsceneEnded(finished);
        }
    }

    private void drawCutscene(Text text) {
        if (cutscene != null) {
            cutscene.draw(text, gui.screenWidth(), gui.screenHeight(), gui.theme.scale);
        }
    }

    protected void backPressed() {
        if (options != null && options.isOpen()) {
            options.close();
        } else if (menus.canGoBack()) {
            menus.back();
        } else {
            return;
        }
        backUsed = true;
    }

    private void registerSettings() {
        settings.text("sprache", () -> Language.current().code, v -> language = v.trim());
        settings.register("sichtfeld", () -> camera.fieldOfView, v -> camera.fieldOfView = v);
        settings.register("empfindlichkeit", () -> camera.sensitivity, v -> camera.sensitivity = v);
        settings.register("blick.umkehren", () -> invertLook ? 1.0f : 0.0f, v -> invertLook = v > 0.5f);
        settings.register("blick.pad", () -> padLook, v -> padLook = v);
        settings.register("lautstaerke", () -> audio.master(), v -> audio.master(v));

        for (Bus bus : Bus.values()) {
            String name = "ton." + bus.name().toLowerCase();
            settings.register(name, () -> audio.volume(bus), v -> audio.volume(bus, v));
        }
        graphics.register(settings);
    }

    private void registerControls() {
        for (Controls.Action action : controls.actions()) {
            settings.text("taste." + action.name, () -> controls.write(action), v -> controls.read(action, v));
        }
    }

    private void loop() {
        long last = System.nanoTime();
        float accumulator = 0.0f;

        while (!window.shouldClose()) {
            long now = System.nanoTime();
            float frame = Math.min((now - last) / 1_000_000_000f, MAX_FRAME);
            last = now;
            frameTime = frame;
            backUsed = false;

            stats.frameStart();
            stats.begin("Eingabe");
            gamepad.poll(frame);
            controls.update();
            handleGui(frame);

            if (controls.pressed("leistung")) {
                showStats(!statsShown());
            }
            if (reload != null) {
                reload.poll();
            }

            stats.begin("Spiel");
            update(frame);
            runCutscene(frame);
            followMenus();
            stats.begin("Ton");
            audio.listener(camera.position, camera.forward());
            audio.update(world, frame);
            input.endFrame();

            stats.begin("Physik");
            accumulator += frame;

            for (int i = 0; i < MAX_STEPS && accumulator >= STEP; i++) {
                fixedUpdate(STEP);
                accumulator -= STEP;
            }

            if (accumulator > STEP) {
                accumulator = 0.0f;
            }

            stats.begin("Welt");
            world.stream(camera.position);
            world.physics.dynamics.show(accumulator / STEP);
            stats.begin("Animation");
            scene.animate(frame);
            stats.begin("Grafik");
            renderer.draw(scene, camera, window.width(), window.height(), frame);
            stats.begin("Oberflaeche");
            gui.draw(window.width(), window.height());
            stats.begin("Anzeige");
            window.swap();
            stats.begin("Warten");
            limit(now);
            stats.frameEnd();
        }
    }

    private void limit(long began) {
        int most = graphics.fpsLimit;

        if (most <= 0 || window.vsync() && most >= 60) {
            return;
        }

        long target = began + 1_000_000_000L / most;
        long left = target - System.nanoTime();

        if (left > 2_000_000L) {
            try {
                Thread.sleep((left - 1_000_000L) / 1_000_000L);
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
        }
        while (System.nanoTime() < target) {
            Thread.onSpinWait();
        }
    }

    private void followMenus() {
        if (menus.used() && input.cursorFree() != menus.isOpen()) {
            input.cursorFree(menus.isOpen());
        }
    }

    private void handleGui(float dt) {
        boolean cursor = input.cursorFree();
        float ratio = window.pixelRatio();

        gui.userScale = graphics.uiScale;
        gui.screen(window.width(), window.height());
        gui.update(input.mouseX() * ratio, input.mouseY() * ratio, cursor && input.mouseDown());

        if (!cursor) {
            gui.focus(null);
            return;
        }

        if (options != null) {
            options.update();
        }

        if (input.scroll() != 0.0f) {
            gui.scroll(input.scroll());
        }

        for (char typed : input.typed().toCharArray()) {
            gui.type(typed);
        }
        if (input.backspacePressed()) {
            gui.backspace();
        }

        if (controls.listening() || gui.typing() != null && !controls.pressed("menue_zurueck")
                && !controls.pressed("menue_ok")) {
            return;
        }

        navigate(dt);
    }

    private void navigate(float dt) {
        if (repeat("menue_hoch", dt)) {
            gui.vertical(-1);
        }
        if (repeat("menue_runter", dt)) {
            gui.vertical(1);
        }
        if (repeat("menue_links", dt)) {
            gui.adjust(-1);
        }
        if (repeat("menue_rechts", dt)) {
            gui.adjust(1);
        }
        if (controls.pressed("menue_ok")) {
            gui.activate();
        }
        if (controls.pressed("reiter_links")) {
            gui.cycleTabs(-1);
        }
        if (controls.pressed("reiter_rechts")) {
            gui.cycleTabs(1);
        }
        if (controls.pressed("menue_zurueck")) {
            if (gui.cancel()) {
                backUsed = true;
            } else {
                backPressed();
            }
        }
    }

    private boolean repeat(String action, float dt) {
        if (controls.pressed(action)) {
            repeats.put(action, REPEAT_DELAY);
            return true;
        }
        if (!controls.down(action)) {
            repeats.remove(action);
            return false;
        }

        float left = repeats.getOrDefault(action, REPEAT_DELAY) - dt;

        if (left <= 0.0f) {
            repeats.put(action, REPEAT_EVERY);
            return true;
        }
        repeats.put(action, left);
        return false;
    }
}
