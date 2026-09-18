package com.example.night;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.audio.Audio;
import com.example.audio.Music;
import com.example.audio.Sound;
import com.example.game.Emitter;
import com.example.game.Mob;
import com.example.game.Player;
import com.example.game.Settings;
import com.example.game.World;
import com.example.game.WorldFile;
import com.example.game.WorldLoader;
import com.example.math.Vertex;
import com.example.mesh.Mesh;
import com.example.net.Multiplayer;
import com.example.net.Peer;
import com.example.render.Camera;
import com.example.render.Renderer;
import com.example.scene.Material;
import com.example.scene.Node;
import com.example.scene.Scene;
import com.example.ui.Gui;
import com.example.ui.Input;
import com.example.ui.Window;

import static org.lwjgl.glfw.GLFW.*;

public class NightGame implements Screens.Actions {
    private static final int PORT = 7777;
    private static final float STEP = 1.0f / 60.0f;
    private static final int MAX_STEPS = 5;
    private static final float MAX_FRAME = 0.25f;

    private static final float STATE_STEP = 0.25f;
    private static final float MONSTER_REACH = 1.9f;
    private static final float MONSTER_BLOW = 1.1f;
    private static final float MONSTER_SPEED = 1.22f;
    private static final float CLAIM_SLACK = 2.5f;

    private static final float HEAR_RANGE = 22.0f;
    private static final float FEAR_RANGE = 14.0f;

    private static final Path SETTINGS_FILE = Path.of("agej.cfg");

    public boolean monsters = true;
    public boolean daylight;

    private final Scene scene = new Scene();
    private final Camera camera = new Camera(new Vertex(0.0f, 1.8f, 4.0f));
    private final Renderer renderer = new Renderer();
    private final Gui gui = new Gui();
    private final World world = new World(scene);
    private final Audio audio = new Audio();
    private final Settings settings = new Settings();
    private final Multiplayer net = new Multiplayer();
    private final WorldLoader loader = new WorldLoader();
    private final Match match = new Match();
    private final Map<String, Node> avatars = new HashMap<>();
    private final Map<String, Vertex> lastSeen = new HashMap<>();

    private Window window;
    private Input input;
    private Screens screens;
    private Player player;
    private Mob beast;

    private Music lobbyMusic;
    private Music nightMusic;
    private Sound hit;
    private Sound step;
    private Sound heart;

    private Match.Phase lastPhase = Match.Phase.LOBBY;
    private String loadedMap = "";
    private String wantedMap = "";
    private int lastAttempt;
    private boolean inRoom;
    private boolean paused;
    private boolean pendingNight;
    private boolean wasAlive = true;
    private boolean wasOnGround = true;
    private boolean escapeWasDown;
    private boolean switchWasDown;
    private boolean statsWasDown;

    private float accumulator;
    private float stateTimer;
    private float blowTimer;
    private float flashTimer;
    private float footTimer;
    private float heartTimer;
    private int watching;

    public void run() {
        window = new Window(1280, 720, "AGEJ - Ueberlebe die Nacht");
        input = new Input(window.handle());

        registerSettings();
        settings.load(SETTINGS_FILE);

        loadNow(match.map());

        renderer.init(scene);
        gui.init(renderer.shader());
        screens = new Screens(gui, this);

        audio.start();
        hit = audio.load("/sounds/treffer.wav");
        step = audio.load("/sounds/schritt.wav");
        heart = Sound.tone(Audio.RATE, 0.26f, 52.0f, 7.0f);

        if (step == null) {
            step = Sound.noise(Audio.RATE, 0.10f, 200.0f, 80.0f, 11.0f);
        }

        lobbyMusic = new Music("/music/lobby.wav").volume(0.34f).loop(true);
        nightMusic = new Music("/music/nacht.wav").volume(0.30f).loop(true);

        net.onMessage(this::received);

        toMenu();
        loop();

        settings.save(SETTINGS_FILE);

        lobbyMusic.stop();
        nightMusic.stop();
        net.leave();
        audio.stop();
        gui.destroy();
        renderer.destroy(scene);
        window.destroy();
    }

    private void registerSettings() {
        settings.register("sichtfeld", value(() -> camera.fieldOfView, v -> camera.fieldOfView = v));
        settings.register("empfindlichkeit", value(() -> camera.sensitivity, v -> camera.sensitivity = v));
        settings.register("spiegelung", value(() -> scene.reflection, v -> scene.reflection = v));
        settings.register("spiegelraum", value(() -> scene.ssr, v -> scene.ssr = v));
    }

    private static Settings.FloatValue value(java.util.function.Supplier<Float> get,
                                             java.util.function.Consumer<Float> set) {
        return new Settings.FloatValue() {
            public float get() {
                return get.get();
            }

            public void set(float number) {
                set.accept(number);
            }
        };
    }

    private void loop() {
        long last = System.nanoTime();

        while (!window.shouldClose()) {
            long now = System.nanoTime();
            float frame = Math.min((now - last) / 1_000_000_000f, MAX_FRAME);
            last = now;

            perFrame(frame);

            accumulator += frame;

            for (int i = 0; i < MAX_STEPS && accumulator >= STEP; i++) {
                fixed(STEP);
                accumulator -= STEP;
            }

            if (accumulator > STEP) {
                accumulator = 0.0f;
            }

            renderer.draw(scene, camera, window.width(), window.height(), frame);
            gui.draw(window.width(), window.height());
            window.swap();
        }
    }

    private void perFrame(float dt) {
        gui.screen(window.width(), window.height());
        keys();

        boolean cursor = input.cursorFree();

        gui.update(input.mouseX(), input.mouseY(), cursor && input.mouseDown());

        if (cursor) {
            for (int i = 0; i < input.typed().length(); i++) {
                gui.type(input.typed().charAt(i));
            }
            if (input.backspacePressed()) {
                gui.backspace();
            }
        } else {
            gui.focus(null);
        }

        net.position(player.body.position);
        net.look(camera.yaw());
        net.update(dt);

        roster();
        arriveMap();
        phases(dt);
        look(dt);

        avatars();
        listen(dt);

        flashTimer = Math.max(flashTimer - dt * 2.6f, 0.0f);
        screens.flash(flashTimer);

        show();
        input.endFrame();
    }

    private void fixed(float dt) {
        if (match.phase() != Match.Phase.HUNT || paused || pendingNight) {
            return;
        }

        if (hosting()) {
            match.update(dt);
        }

        drive(dt);
        world.update(dt);
        emit(dt);
        hunt(dt);
    }

    private boolean hosting() {
        return net.hosting() || !net.running();
    }

    private Participant me() {
        return match.player(net.id());
    }

    private boolean spectating() {
        Participant me = me();
        return me != null && !me.alive && match.phase() == Match.Phase.HUNT;
    }

    private void keys() {
        boolean escape = input.key(GLFW_KEY_ESCAPE);

        if (escape && !escapeWasDown && match.phase() == Match.Phase.HUNT) {
            paused = !paused;
            input.cursorFree(paused);
        }
        escapeWasDown = escape;

        boolean space = input.key(GLFW_KEY_SPACE);

        if (space && !switchWasDown && spectating()) {
            watching++;
        }
        switchWasDown = space;

        boolean stats = input.key(GLFW_KEY_F3);

        if (stats && !statsWasDown) {
            System.out.println(renderer.report());
        }
        statsWasDown = stats;
    }

    private void roster() {
        List<String> present = new ArrayList<>();
        String myName = screens == null ? "Spieler" : screens.playerName();

        match.join(net.id(), myName);
        present.add(net.id());

        for (Peer peer : net.peers()) {
            Participant other = match.join(peer.id, peer.name);
            present.add(peer.id);

            if (other != null) {
                other.position = peer.position;
                other.yaw = peer.yaw;
            }
        }

        match.keepOnly(present);

        Participant me = me();

        if (me != null) {
            me.local = true;
            me.position = player.body.position;
            me.yaw = camera.yaw();
        }
    }

    private void phases(float dt) {
        if (hosting()) {
            stateTimer += dt;

            if (stateTimer >= STATE_STEP && net.running()) {
                stateTimer = 0.0f;
                net.send(match.write());
            }
        }

        if (match.phase() == Match.Phase.HUNT
                && (lastPhase != Match.Phase.HUNT || lastAttempt != match.attempt())) {
            beginNight();
        }
        if (match.phase() != Match.Phase.HUNT && lastPhase == Match.Phase.HUNT) {
            nightMusic.stop();
        }
        if (match.phase() == Match.Phase.LOBBY && lastPhase != Match.Phase.LOBBY) {
            toLobbyMusic();
        }

        Participant me = me();

        if (me != null) {
            if (wasAlive && !me.alive) {
                fall();
            }
            wasAlive = me.alive;
        }

        lastPhase = match.phase();
        lastAttempt = match.attempt();
    }

    private void received(Peer from, String message) {
        if (message.startsWith("n ")) {
            if (!hosting()) {
                match.read(message);
            }
            return;
        }

        if (message.startsWith("x ") && hosting()) {
            claim(from.id, message.substring(2).trim());
        }

        if (message.startsWith("t ") && hosting()) {
            match.kill(message.substring(2).trim());
            net.send(match.write());
        }
    }

    private void claim(String hunter, String victim) {
        Participant monster = match.player(hunter);
        Participant prey = match.player(victim);

        if (monster == null || prey == null || !match.isMonster(hunter)) {
            return;
        }
        if (prey.monster() || !prey.alive) {
            return;
        }
        if (monster.position.subtract(prey.position).length() > MONSTER_REACH + CLAIM_SLACK) {
            return;
        }

        match.kill(victim);
        net.send(match.write());
    }

    private void drive(float dt) {
        Participant me = me();

        if (me == null || !me.alive || input.cursorFree()) {
            return;
        }

        player.forward = input.key(GLFW_KEY_W);
        player.back = input.key(GLFW_KEY_S);
        player.left = input.key(GLFW_KEY_A);
        player.right = input.key(GLFW_KEY_D);
        player.sprinting = input.key(GLFW_KEY_LEFT_SHIFT);
        player.crouching = input.key(GLFW_KEY_LEFT_CONTROL);

        if (input.key(GLFW_KEY_SPACE)) {
            player.jump();
        }

        if (player.body.onGround && !wasOnGround) {
            audio.play(step, 0.45f);
        }
        wasOnGround = player.body.onGround;

        footTimer -= dt;

        float pace = player.running() ? 0.32f : player.crouching ? 0.85f : 0.48f;
        boolean walking = player.body.onGround
                && new Vertex(player.body.velocity.x, 0.0f, player.body.velocity.z).length() > 0.8f;

        if (walking && footTimer <= 0.0f) {
            footTimer = pace;
            audio.play(step, player.crouching ? 0.10f : 0.26f);
        }
    }

    private void hunt(float dt) {
        Participant me = me();

        if (me == null) {
            return;
        }

        blowTimer -= dt;

        if (me.monster() && me.alive && blowTimer <= 0.0f) {
            for (Participant other : match.survivors()) {
                if (other.id.equals(me.id) || !other.alive) {
                    continue;
                }

                if (other.position.subtract(me.position).length() < MONSTER_REACH) {
                    blowTimer = MONSTER_BLOW;

                    if (hosting()) {
                        claim(me.id, other.id);
                    } else {
                        net.send("x " + other.id);
                    }

                    audio.play(hit, 0.8f);
                    break;
                }
            }
        }

        if (beast != null && me.alive && !me.monster()) {
            beast.think(world, player.body.position, dt);
        }
    }

    private void listen(float dt) {
        if (match.phase() != Match.Phase.HUNT || spectating()) {
            return;
        }

        for (Participant other : match.players()) {
            if (other.local) {
                continue;
            }

            Vertex before = lastSeen.get(other.id);
            float moved = before == null ? 0.0f : other.position.subtract(before).length();

            lastSeen.put(other.id, other.position);

            float distance = other.position.subtract(player.body.position).length();

            if (moved > 0.04f && distance < HEAR_RANGE && Math.random() < dt * 3.0) {
                audio.playAt(step, other.position, 0.5f);
            }
        }

        Vertex danger = nearestDanger();

        if (danger == null) {
            heartTimer = 0.0f;
            return;
        }

        float distance = danger.subtract(player.body.position).length();

        if (distance > FEAR_RANGE) {
            heartTimer = 0.0f;
            return;
        }

        heartTimer -= dt;

        if (heartTimer <= 0.0f) {
            float closeness = 1.0f - distance / FEAR_RANGE;

            heartTimer = 1.05f - closeness * 0.62f;
            audio.play(heart, 0.22f + closeness * 0.55f);
        }
    }

    private Vertex nearestDanger() {
        Participant me = me();

        if (me == null || me.monster()) {
            return null;
        }

        if (beast != null) {
            return beast.body.position;
        }

        Participant monster = match.player(match.monsterId());

        return monster == null || monster.local ? null : monster.position;
    }

    private void fall() {
        flashTimer = 0.55f;
        watching = 0;

        audio.play(hit, 0.9f);
        renderer.particles().spawn(player.body.eye(1.2f), new Vertex(0, 1, 0), 2.4f,
                new Vertex(0.85f, 0.12f, 0.10f), 0.06f, 0.9f, 40);
    }

    private void look(float dt) {
        if (spectating()) {
            List<Participant> alive = new ArrayList<>();

            for (Participant other : match.survivors()) {
                if (other.alive) {
                    alive.add(other);
                }
            }

            if (!alive.isEmpty()) {
                Participant seen = alive.get(Math.floorMod(watching, alive.size()));

                camera.position(seen.position.x, seen.position.y + 1.62f, seen.position.z);
                camera.look(seen.yaw, -4.0f);
                audio.listener(camera.position, camera.forward());
                return;
            }
        }

        if (!input.cursorFree() && match.phase() == Match.Phase.HUNT && !paused) {
            camera.rotate(input.deltaX(), input.deltaY());
            player.look(camera);
        }

        player.apply(camera);
        audio.listener(camera.position, camera.forward());
    }

    private void emit(float dt) {
        for (Emitter emitter : world.emitters()) {
            int count = emitter.due(dt);

            if (count > 0) {
                renderer.particles().spawn(emitter.position, emitter.direction, emitter.spread,
                        emitter.color, emitter.size, emitter.life, count);
            }
        }
    }

    private void avatars() {
        for (Participant other : match.players()) {
            if (other.local || match.phase() != Match.Phase.HUNT || !other.alive) {
                continue;
            }

            Node node = avatar(other);

            node.position(other.position.x, other.position.y + 0.9f, other.position.z);
            node.rotation(0.0f, other.yaw, 0.0f);
        }

        Iterator<Map.Entry<String, Node>> walk = avatars.entrySet().iterator();

        while (walk.hasNext()) {
            Map.Entry<String, Node> entry = walk.next();
            Participant other = match.player(entry.getKey());

            if (other == null || other.local || !other.alive || match.phase() != Match.Phase.HUNT) {
                Node gone = entry.getValue();

                gone.material.destroy();
                gone.mesh.destroy();
                scene.remove(gone);
                walk.remove();
            }
        }
    }

    private Node avatar(Participant other) {
        Node node = avatars.get(other.id);

        if (node == null) {
            Material skin = other.monster()
                    ? new Material(new Vertex(0.26f, 0.03f, 0.04f), 0.0f, 1.0f)
                            .pattern(com.example.render.Texture.Pattern.FABRIC).specular(0.20f)
                    : new Material(new Vertex(0.30f, 0.36f, 0.46f), 0.0f, 1.0f)
                            .pattern(com.example.render.Texture.Pattern.FABRIC).specular(0.16f);

            skin.seed = Math.abs(other.id.hashCode() % 997);

            node = scene.add(Mesh.capsule(1.7f, 0.34f, 12, 6), skin).name(other.id);
            avatars.put(other.id, node);
        }

        return node;
    }

    private void show() {
        Participant me = me();

        if (pendingNight) {
            screens.showLoading(GameMap.byFile(match.map()).title);
            input.cursorFree(true);
            return;
        }

        switch (match.phase()) {
            case LOBBY:
                if (inRoom) {
                    screens.showLobby(match, hosting(), net.room());
                } else {
                    screens.showMenu(match.map());
                }
                input.cursorFree(true);
                break;

            case HUNT:
                screens.showHunt(!paused && !spectating());
                screens.showPause(paused);
                screens.hunt(match.left(),
                        me == null ? Role.SURVIVOR : me.role,
                        match.attempt(),
                        match.aliveCount(),
                        player.health.fraction(),
                        player.staminaFraction(),
                        spectating() ? watched() : "");
                break;

            case WIPED:
                screens.showBanner("Alle gefangen",
                        "Die Nacht beginnt von vorn  ("
                                + (int) Math.ceil(match.pause()) + ")",
                        "Noch " + (Match.ATTEMPTS - match.attempt()) + " Versuche", false);
                input.cursorFree(true);
                break;

            case SURVIVED:
                screens.showBanner("Die Nacht ist vorbei",
                        "Ihr habt 15 Minuten ueberlebt.",
                        result(), false);
                input.cursorFree(true);
                break;

            case OVER:
                screens.showBanner(match.aliveCount() > 0 ? "Ueberlebt" : "Alle Versuche verbraucht",
                        GameMap.byFile(match.map()).title, result(), true);
                input.cursorFree(true);
                break;

            default:
                break;
        }
    }

    private String result() {
        Participant monster = match.player(match.monsterId());

        return String.format(Locale.ROOT, "Versuch %d von %d   %d von %d ueberlebt   Monster: %s",
                match.attempt(), Match.ATTEMPTS,
                match.aliveCount(), match.survivors().size(),
                monster == null ? "der Rechner" : monster.name);
    }

    private String watched() {
        for (Participant other : match.survivors()) {
            if (other.alive) {
                return other.name;
            }
        }
        return "niemand";
    }

    private void loadNow(String name) {
        WorldFile file = new WorldFile();

        file.load(world, name);
        applyDaylight();
        loadedMap = name;
        wantedMap = name;

        afterLoad(file.playerStart());
    }

    private void applyDaylight() {
        if (!daylight) {
            return;
        }

        Vertex blue = new Vertex(0.45f, 0.62f, 0.85f);

        scene.sun(-0.35f, -0.86f, -0.38f);
        scene.sunColor = new Vertex(3.40f, 3.25f, 2.95f);
        scene.sky(blue, blue, blue);

        scene.atmosphere = 0.0f;
        scene.exposure = 1.0f;
        scene.bloomStrength = 0.06f;
        scene.cascades = 3;
    }

    private void wantMap(String name) {
        if (name.equals(loadedMap)) {
            return;
        }
        if (!loader.loading() && !name.equals(wantedMap)) {
            wantedMap = name;
            loader.begin(name);
        }
    }

    private void arriveMap() {
        if (!loader.ready()) {
            return;
        }

        String name = loader.name();

        if (!loader.finish(world)) {
            System.err.println("Karte nicht geladen: " + loader.error());
            pendingNight = false;
            wantedMap = loadedMap;
            toMenu();
            screens.note("Karte " + name + " liess sich nicht laden.");
            return;
        }

        applyDaylight();
        loadedMap = name;
        avatars.clear();
        afterLoad(loader.playerStart());

        renderer.shadowLevels(scene.cascades);
        renderer.refreshPointShadows();
        renderer.bake(scene);

        if (pendingNight) {
            pendingNight = false;
            enterNight();
        }
    }

    private void afterLoad(Vertex start) {
        player = world.player(new Player(start.x, start.y, start.z));
        player.health.max(100.0f).regeneration(3.0f);

        world.bakePath(30.0f, 0.6f, 0.5f);
        camera.position(start.x, start.y + 1.62f, start.z);
    }

    private void beginNight() {
        if (!match.map().equals(loadedMap)) {
            pendingNight = true;
            wantMap(match.map());
            return;
        }

        renderer.shadowLevels(scene.cascades);
        renderer.refreshPointShadows();
        renderer.bake(scene);
        enterNight();
    }

    private void enterNight() {
        Participant me = me();
        int slot = Math.max(0, match.players().indexOf(me));

        Vertex where = world.spawn(slot, new Vertex(0, 0, 4));

        player.body.position = new Vertex(where.x, where.y, where.z);
        player.body.velocity = new Vertex(0, 0, 0);
        player.health.full();
        player.stamina = player.staminaMax;
        player.walkSpeed = 4.2f;
        player.sprintSpeed = 7.0f;

        camera.position(where.x, where.y + 1.62f, where.z);

        if (me != null && me.monster()) {
            player.walkSpeed *= MONSTER_SPEED;
            player.sprintSpeed *= MONSTER_SPEED;
        }

        if (beast != null) {
            world.remove(beast);
            beast = null;
        }

        if (monsters && match.huntedByComputer()) {
            beast = world.spawn(new Mob(14.0f, 0.0f, 14.0f).name("Monster")
                    .show(scene.add(Mesh.capsule(1.9f, 0.38f, 12, 6),
                            new Material(new Vertex(0.24f, 0.02f, 0.03f), 0.0f, 1.0f)
                                    .pattern(com.example.render.Texture.Pattern.FABRIC)
                                    .specular(0.18f))));
            beast.speed = 3.5f;
            beast.sightRange = 24.0f;
            beast.damage = 30.0f;
            beast.attackDelay = 1.2f;
            beast.patrol(new Vertex(14, 0, 14), new Vertex(-14, 0, 14),
                    new Vertex(-14, 0, -14), new Vertex(14, 0, -14));
            beast.onAttack((mob, damage) -> {
                player.health.damage(damage);
                flashTimer = 0.5f;

                if (!player.health.alive()) {
                    reportDeath();
                }
            });
        }

        watching = 0;
        paused = false;
        wasAlive = true;
        lastSeen.clear();
        input.cursorFree(false);

        lobbyMusic.stop();
        nightMusic.start();
    }

    private void reportDeath() {
        Participant me = me();

        if (me == null || !me.alive) {
            return;
        }

        if (hosting()) {
            match.kill(me.id);

            if (net.running()) {
                net.send(match.write());
            }
        } else {
            net.send("t " + me.id);
            match.kill(me.id);
        }
    }

    private void toLobbyMusic() {
        nightMusic.stop();
        lobbyMusic.start();
    }

    private void toMenu() {
        match.toLobby();
        lastPhase = Match.Phase.LOBBY;
        paused = false;
        pendingNight = false;
        wasAlive = true;
        input.cursorFree(true);
        toLobbyMusic();
        screens.showMenu(match.map());
    }

    @Override
    public void solo() {
        net.leave();
        inRoom = false;

        match.toLobby();
        match.keepOnly(List.of(net.id()));
        match.join(net.id(), screens.playerName());

        if (match.start()) {
            screens.note("Viel Glueck.");
        }
    }

    @Override
    public void createRoom() {
        net.name(screens.playerName());

        if (!net.hosting() && !net.host(PORT)) {
            screens.note("Port " + PORT + " ist belegt.");
            return;
        }

        net.room(screens.roomName());
        inRoom = true;
        screens.note("Raum " + net.room() + " geoeffnet.");
    }

    @Override
    public void connect() {
        net.name(screens.playerName());

        if (net.join(screens.hostName(), PORT)) {
            screens.note("Verbunden mit " + screens.hostName() + ".");
        } else {
            screens.note("Keine Verbindung zu " + screens.hostName() + ".");
        }
    }

    @Override
    public void enterRoom() {
        if (!net.running()) {
            screens.note("Erst verbinden oder einen Raum erstellen.");
            return;
        }

        net.room(screens.roomName());
        inRoom = true;
        screens.note("Raum " + net.room() + " betreten.");
    }

    @Override
    public void startNight() {
        if (hosting() && match.start() && net.running()) {
            net.send(match.write());
        }
    }

    @Override
    public void chooseMap(String file) {
        if (hosting()) {
            match.map(file);
            wantMap(file);
        }
    }

    @Override
    public void leaveRoom() {
        net.leave();
        inRoom = false;
        toMenu();
    }

    @Override
    public void backToMenu() {
        toMenu();
    }

    @Override
    public void resume() {
        paused = false;
        input.cursorFree(false);
    }

    @Override
    public void quit() {
        window.close();
    }
}
