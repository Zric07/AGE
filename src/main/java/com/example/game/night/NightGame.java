package com.example.game.night;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.engine.Game;
import com.example.engine.Key;
import com.example.engine.audio.Bus;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.net.LanGame;
import com.example.engine.net.Multiplayer;
import com.example.engine.net.Peer;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.world.Mob;
import com.example.engine.world.Player;
import com.example.engine.world.Settings;
import com.example.engine.world.WorldFile;
import com.example.engine.world.WorldLoader;

public class NightGame extends Game implements Screens.Actions {
    private static final int PORT = 7777;
    private static final float MONSTER_SPEED = 1.22f;
    private static final Path SETTINGS_FILE = Path.of("agej.cfg");

    public boolean monsters = true;
    public boolean daylight;

    private final Settings settings = new Settings();
    private final Multiplayer net = new Multiplayer();
    private final WorldLoader loader = new WorldLoader();
    private final Match match = new Match();
    private final Avatars avatars = new Avatars(scene);
    private final NightSounds sounds = new NightSounds(audio);
    private final Referee referee = new Referee(net, match);

    private Screens screens;
    private Player player;
    private Mob beast;

    private Match.Phase lastPhase = Match.Phase.LOBBY;
    private int lastAttempt;
    private String loadedMap = "";
    private String wantedMap = "";
    private boolean searching;
    private Light flashlight;
    private boolean paused;
    private boolean pendingNight;
    private boolean wasAlive = true;

    private float flashTimer;
    private int watching;

    public NightGame() {
        super("AGEJ - Ueberlebe die Nacht", 1280, 720);
    }

    @Override
    protected void start() {
        registerSettings();
        settings.load(SETTINGS_FILE);

        loadNow(match.map());
        screens = new Screens(menus, gui.theme, this);

        sounds.start();
        net.onMessage(referee::received);
        toMenu();
    }

    @Override
    protected void stop() {
        settings.save(SETTINGS_FILE);
        sounds.stop();
        net.leave();
    }

    private void registerSettings() {
        settings.register("sichtfeld", () -> camera.fieldOfView, v -> camera.fieldOfView = v);
        settings.register("empfindlichkeit", () -> camera.sensitivity, v -> camera.sensitivity = v);
        settings.register("spiegelung", () -> scene.reflection, v -> scene.reflection = v);
        settings.register("lautstaerke", () -> audio.master(), v -> audio.master(v));
        settings.register("musik", () -> audio.volume(Bus.MUSIC), v -> audio.volume(Bus.MUSIC, v));
        settings.register("effekte", () -> audio.volume(Bus.EFFECTS), v -> audio.volume(Bus.EFFECTS, v));
    }

    @Override
    protected void update(float dt) {
        keys();

        net.position(player.body.position);
        net.look(camera.yaw());
        net.update(dt);
        netNews();

        roster();
        arriveMap();
        phases(dt);
        look();

        avatars.update(match);
        listen(dt);

        flashTimer = Math.max(flashTimer - dt * 2.6f, 0.0f);
        screens.flash(flashTimer);

        show();
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (paused || pendingNight) {
            return;
        }

        if (referee.hosting()) {
            match.update(dt);
        }

        if (match.phase() == Match.Phase.HUNT) {
            drive(dt);
            simulate(dt);
            hunt(dt);
        }
    }

    private Participant me() {
        return match.player(net.id());
    }

    private boolean spectating() {
        Participant me = me();
        return me != null && !me.alive && match.phase() == Match.Phase.HUNT;
    }

    private void keys() {
        if (pressed(Key.ESCAPE) && match.phase() == Match.Phase.HUNT) {
            paused = !paused;
        }
        if (pressed(Key.SPACE) && spectating()) {
            watching++;
        }
        if (pressed(Key.F) && flashlight != null && match.phase() == Match.Phase.HUNT && !spectating()) {
            flashlight.enabled = !flashlight.enabled;
        }
        if (pressed(Key.F3)) {
            System.out.println(renderer.report());
        }
    }

    private void roster() {
        List<String> present = new ArrayList<>();

        match.join(net.id(), screens.playerName());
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
        referee.update(dt);

        Match.Phase phase = match.phase();

        if (phase == Match.Phase.HUNT && (lastPhase != Match.Phase.HUNT || lastAttempt != match.attempt())) {
            beginNight();
        }
        if (phase != Match.Phase.HUNT && lastPhase == Match.Phase.HUNT) {
            sounds.dawn();
            paused = false;
            pendingNight = false;
        }
        if (phase == Match.Phase.LOBBY && lastPhase != Match.Phase.LOBBY) {
            sounds.lobby();
        }

        Participant me = me();

        if (me != null) {
            if (wasAlive && !me.alive) {
                fall();
            }
            wasAlive = me.alive;
        }

        lastPhase = phase;
        lastAttempt = match.attempt();
    }

    private void drive(float dt) {
        Participant me = me();

        if (me != null && me.alive) {
            walk(player);
            sounds.steps(player, dt);
        }
    }

    private void hunt(float dt) {
        Participant me = me();

        if (me == null) {
            return;
        }

        if (referee.strike(me, dt)) {
            sounds.hit(0.8f);
        }

        if (beast != null && me.alive && !me.monster()) {
            beast.think(world, player.body.position, dt);
        }
    }

    private void listen(float dt) {
        if (match.phase() != Match.Phase.HUNT || spectating()) {
            return;
        }

        sounds.others(match.players(), player.body.position, dt);
        sounds.heartbeat(nearestDanger(), player.body.position, dt);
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

        sounds.hit(0.9f);
        renderer.particles().spawn(player.body.eye(1.2f), new Vertex(0, 1, 0), 2.4f,
                new Vertex(0.85f, 0.12f, 0.10f), 0.06f, 0.9f, 40);
    }

    private Participant watched() {
        List<Participant> alive = match.alive();

        return alive.isEmpty() ? null : alive.get(Math.floorMod(watching, alive.size()));
    }

    private void look() {
        Participant seen = spectating() ? watched() : null;

        if (seen != null) {
            camera.position(seen.position.x, seen.position.y + 1.62f, seen.position.z);
            camera.look(seen.yaw, -4.0f);
        } else if (match.phase() == Match.Phase.HUNT && !paused) {
            lookAround(player);
        } else {
            player.apply(camera);
        }

        if (flashlight != null) {
            Vertex from = camera.position.add(camera.right().mul(0.18f)).add(new Vertex(0, -0.15f, 0));
            flashlight.aim(from, camera.forward());

            if (seen != null || match.phase() != Match.Phase.HUNT) {
                flashlight.enabled = false;
            }
        }
    }

    private void show() {
        String mapTitle = GameMap.byFile(match.map()).title;

        if (pendingNight) {
            screens.showLoading(mapTitle);
            return;
        }

        switch (match.phase()) {
            case LOBBY -> {
                if (net.inRoom()) {
                    screens.showLobby(match, referee.hosting(), net.room());
                } else {
                    screens.showMenu(match.map());
                }
            }
            case HUNT -> {
                Participant me = me();

                screens.showHunt(!paused && !spectating(), paused);
                screens.hunt(match.left(),
                        me == null ? Role.SURVIVOR : me.role,
                        match.attempt(),
                        match.aliveCount(),
                        player.health.fraction(),
                        player.staminaFraction(),
                        watchedName());
            }
            case WIPED -> screens.showBanner("Alle gefangen",
                    "Die Nacht beginnt von vorn  (" + (int) Math.ceil(match.pause()) + ")",
                    "Noch " + (Match.ATTEMPTS - match.attempt()) + " Versuche", false);
            case SURVIVED -> screens.showBanner("Die Nacht ist vorbei",
                    "Ihr habt 15 Minuten ueberlebt.", result(), false);
            case OVER -> screens.showBanner(match.aliveCount() > 0 ? "Ueberlebt" : "Alle Versuche verbraucht",
                    mapTitle, result(), true);
        }
    }

    private String watchedName() {
        if (!spectating()) {
            return "";
        }

        Participant seen = watched();

        return seen == null ? "niemand" : seen.name;
    }

    private String result() {
        Participant monster = match.player(match.monsterId());

        return String.format(Locale.ROOT, "Versuch %d von %d   %d von %d ueberlebt   Monster: %s",
                match.attempt(), Match.ATTEMPTS,
                match.aliveCount(), match.survivors().size(),
                monster == null ? "der Rechner" : monster.name);
    }

    private void loadNow(String name) {
        WorldFile file = new WorldFile();

        file.load(world, name);
        afterLoad(name, file.playerStart());
    }

    private void wantMap(String name) {
        if (!name.equals(loadedMap) && !name.equals(wantedMap) && !loader.loading()) {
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
            wantedMap = loadedMap;
            toMenu();
            screens.note("Karte " + name + " liess sich nicht laden.");
            return;
        }

        afterLoad(name, loader.playerStart());

        if (pendingNight) {
            pendingNight = false;
            beginNight();
        } else {
            bake();
        }
    }

    private void afterLoad(String name, Vertex start) {
        loadedMap = name;
        wantedMap = name;
        beast = null;
        avatars.forget();

        if (daylight) {
            applyDaylight();
        }

        player = world.player(new Player(start.x, start.y, start.z));
        player.health.max(100.0f).regeneration(3.0f);

        world.bakePath(30.0f, 0.6f, 0.5f);
        camera.position(start.x, start.y + 1.62f, start.z);

        flashlight = scene.addSpot(start.x, start.y + 1.5f, start.z, 0, 0, -1, 14.0f, 13.0f, 11.0f, 18.0f, 24.0f);
        flashlight.softness = 0.45f;
        flashlight.enabled = false;
    }

    private void applyDaylight() {
        Vertex blue = new Vertex(0.45f, 0.62f, 0.85f);

        scene.sun(-0.35f, -0.86f, -0.38f, 3.4f);
        scene.sky(blue, blue, blue);
        scene.fog = 0.0f;
        scene.exposure = 1.0f;
        scene.bloomStrength = 0.06f;
        scene.cascades = 3;
    }

    private void beginNight() {
        if (!match.map().equals(loadedMap)) {
            pendingNight = true;
            wantMap(match.map());
            return;
        }

        bake();
        enterNight();
    }

    private void enterNight() {
        Participant me = me();
        Vertex where = world.spawn(Math.max(0, match.players().indexOf(me)), new Vertex(0, 0, 4));

        player.body.position = new Vertex(where.x, where.y, where.z);
        player.body.velocity = new Vertex(0, 0, 0);
        player.health.full();
        player.stamina = player.staminaMax;
        player.walkSpeed = 4.2f;
        player.sprintSpeed = 7.0f;

        if (me != null && me.monster()) {
            player.walkSpeed *= MONSTER_SPEED;
            player.sprintSpeed *= MONSTER_SPEED;
        }

        camera.position(where.x, where.y + 1.62f, where.z);

        if (beast != null) {
            Mesh body = beast.node.mesh;

            world.remove(beast);
            body.destroy();
            beast = null;
        }
        if (monsters && match.huntedByComputer()) {
            spawnBeast();
        }

        watching = 0;
        paused = false;
        wasAlive = true;
        sounds.night();
    }

    private void spawnBeast() {
        Material skin = new Material(new Vertex(0.24f, 0.02f, 0.03f), 0.0f, 0.82f).specular(0.18f);

        beast = world.spawn(new Mob(14.0f, 0.0f, 14.0f).name("Monster")
                .show(scene.add(Mesh.capsule(1.9f, 0.38f, 12, 6), skin)));
        beast.speed = 3.5f;
        beast.sightRange = 24.0f;
        beast.damage = 30.0f;
        beast.attackDelay = 1.2f;
        beast.patrol(new Vertex(14, 0, 14), new Vertex(-14, 0, 14),
                new Vertex(-14, 0, -14), new Vertex(14, 0, -14));
        beast.onAttack((mob, damage) -> {
            player.health.damage(damage);
            flashTimer = 0.5f;

            Participant me = me();

            if (!player.health.alive() && me != null) {
                referee.died(me);
            }
        });
    }

    private void toMenu() {
        match.toLobby();
        lastPhase = Match.Phase.LOBBY;
        paused = false;
        pendingNight = false;
        wasAlive = true;
        sounds.lobby();
    }

    @Override
    public void solo() {
        net.leave();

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

        if (!net.running() && !net.host(PORT)) {
            screens.note("Port " + PORT + " ist belegt.");
            return;
        }

        net.enter(screens.roomName());
        screens.note("Raum " + screens.roomName() + " wird geoeffnet.");
    }

    @Override
    public void connect() {
        String[] address = screens.hostName().split(":");
        int port = address.length > 1 ? parsePort(address[1]) : PORT;

        net.name(screens.playerName());

        if (net.join(address[0], port)) {
            searching = false;
            net.stopSearch();
            screens.note("Verbunden mit " + screens.hostName() + ".");
        } else {
            screens.note("Keine Verbindung zu " + screens.hostName() + ".");
        }
    }

    @Override
    public void searchLan() {
        searching = net.search();
        screens.note(searching ? "Suche Spiele im Netzwerk ..." : "Netzsuche nicht moeglich.");
    }

    @Override
    public void enterRoom() {
        if (!net.running()) {
            screens.note("Erst verbinden oder einen Raum erstellen.");
            return;
        }

        net.enter(screens.roomName());
        screens.note("Raum " + screens.roomName() + " wird betreten.");
    }

    private void netNews() {
        String notice = net.takeNotice();

        if (!notice.isEmpty()) {
            screens.note(notice + ".");
        }

        if (searching && !net.running() && !net.found().isEmpty()) {
            LanGame game = net.found().get(0);

            searching = false;
            net.stopSearch();
            screens.hostName(game.address + ":" + game.port);
            screens.note("Gefunden: " + game.name + ". Jetzt verbinden.");
        }
    }

    private static int parsePort(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException failure) {
            return PORT;
        }
    }

    @Override
    public void startNight() {
        referee.startNight();
    }

    @Override
    public void chooseMap(String file) {
        if (referee.hosting()) {
            match.map(file);
            wantMap(file);
        }
    }

    @Override
    public void leaveRoom() {
        net.leave();
        toMenu();
    }

    @Override
    public void backToMenu() {
        toMenu();
    }

    @Override
    public void resume() {
        paused = false;
    }
}
