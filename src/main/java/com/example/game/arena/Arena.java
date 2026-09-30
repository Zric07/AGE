package com.example.game.arena;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.example.engine.Game;
import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.netcode.Command;
import com.example.engine.netcode.EntityState;
import com.example.engine.netcode.NetClient;
import com.example.engine.online.Matchmaker;
import com.example.engine.scene.Material;
import com.example.engine.ui.Bar;
import com.example.engine.ui.Button;
import com.example.engine.ui.Frame;
import com.example.engine.ui.Label;
import com.example.engine.ui.Language;
import com.example.engine.ui.Panel;
import com.example.engine.ui.TextField;
import com.example.engine.world.Mob;
import com.example.engine.world.MobTasks;
import com.example.engine.world.Player;

import static com.example.engine.ai.Tree.priority;
import static com.example.engine.ai.Tree.sequence;

public class Arena extends Game {
    private static final Tree HUNTER = new Tree(priority(
            sequence(MobTasks.inReach(), MobTasks.attack()).named("Angreifen"),
            MobTasks.chase().named("Jagen")));

    private final Material red = Material.matt(0.8f, 0.15f, 0.12f);
    private Player player;
    private Vertex start;
    private Bar life;
    private Label info;
    private Label result;
    private int wave;
    private final Command command = new Command();
    private Online online;
    private TextField address;
    private Label note;
    private Label netInfo;
    private Label news;
    private Frame cross;
    private Label talk;
    private Label serverNote;
    private Label searchNote;
    private Panel serverRows;
    private int shownServers = -1;
    private long listedAt;
    private int bestWave;
    private int countedKills;

    public Arena() {
        super("AGEJ - Arena", 1280, 720);
    }

    @Override
    protected void start() {
        start = load("default");
        player = world.player(new Player(start.x, start.y, start.z));
        player.health.onDeath((health, amount) -> {
            result.key("arena.ergebnis", wave);
            menus.show("verloren");
        });
        world.bakeNav(20.0f);

        buildMenus();
        menus.show("start");
    }

    private void buildMenus() {
        Language.bundle("arena");

        Frame title = menus.page("start").column(420.0f);
        title.stack(new Label("").centred(true).size(2.2f)).key("arena.titel");
        title.stack(new Label("").centred(true).tint(gui.theme.textOff)).key("arena.untertitel");
        title.gap(24.0f);
        button(title, "arena.spielen", this::newGame);
        title.gap(10.0f);
        button(title, "arena.online.schnell", this::quickOnline);
        button(title, "arena.online.liste", this::openServers);
        address = title.stack(new TextField().hint("arena.online.adresse").text("127.0.0.1"));
        address.prefHeight = 40.0f;
        button(title, "arena.online.eroeffnen", this::hostOnline);
        button(title, "arena.online.beitreten", this::joinOnline);
        note = title.stack(new Label("").centred(true).tint(gui.theme.textOff));
        title.gap(10.0f);
        button(title, "optionen.titel", this::openOptions);
        button(title, "arena.beenden", this::quit);

        Frame list = menus.page("server").column(560.0f);
        list.stack(new Label("").centred(true).size(1.6f)).key("arena.online.liste");
        serverNote = list.stack(new Label("").centred(true).tint(gui.theme.textOff));
        serverRows = list.stack(Panel.column());
        list.gap(12.0f);
        button(list, "arena.online.aktualisieren", this::refreshServers);
        button(list, "arena.hauptmenue", this::toMenu);

        Frame waiting = menus.page("suche").column(420.0f);
        waiting.stack(new Label("").centred(true).size(1.6f)).key("arena.online.schnell");
        searchNote = waiting.stack(new Label("").centred(true));
        waiting.gap(16.0f);
        button(waiting, "arena.online.abbrechen", this::toMenu);

        Frame pause = menus.page("pause").column(340.0f).colour(0.0f, 0.0f, 0.0f, 0.6f);
        pause.stack(new Label("").centred(true).size(1.6f)).key("arena.pause");
        pause.gap(16.0f);
        button(pause, "arena.weiter", menus::close);
        button(pause, "optionen.titel", this::openOptions);
        button(pause, "arena.hauptmenue", this::toMenu);

        Frame over = menus.page("verloren").column(420.0f);
        over.stack(new Label("").centred(true).size(2.0f)).key("arena.verloren");
        result = over.stack(new Label("").centred(true));
        over.gap(24.0f);
        button(over, "arena.nochmal", this::newGame);
        button(over, "arena.hauptmenue", () -> menus.show("start"));

        Frame hud = menus.overlay("hud");
        hud.at(24.0f, 24.0f);
        hud.size(320.0f, 0.0f);
        hud.fitHeight();
        life = hud.stack(new Bar("").fraction(1.0f));
        life.key("arena.leben");
        info = hud.stack(new Label(""));
        netInfo = hud.stack(new Label("").tint(gui.theme.textOff));
        news = hud.stack(new Label(""));
        talk = hud.stack(new Label("").tint(gui.theme.textOff).wrap());
        menus.open("hud");

        cross = menus.overlay("kreuz");
        cross.size(6.0f, 6.0f);
        cross.centred();
        cross.colour(0.92f, 0.93f, 0.95f, 0.6f);
        menus.open("kreuz");
    }

    private static void button(Frame frame, String key, Button.Action action) {
        Button made = frame.stack(new Button("").onPress(action));

        made.key(key);
        made.prefHeight = 44.0f;
    }

    protected void hostOnline() {
        Online made = prepareOnline();

        if (!made.host()) {
            failOnline(made, "arena.online.belegt");
            return;
        }
        startOnline(made);
    }

    protected void joinOnline() {
        Online made = prepareOnline();

        if (!made.join(address.text())) {
            failOnline(made, "arena.online.fehler");
            return;
        }
        startOnline(made);
    }

    private void quickOnline() {
        Online made = prepareOnline();

        if (!made.quick()) {
            note.key = null;
            note.caption = made.problem();
            made.close();
            return;
        }

        online = made;
        world.player(null);
        menus.show("suche");
    }

    private void openServers() {
        Online made = prepareOnline();

        if (!made.browse()) {
            note.key = null;
            note.caption = made.problem();
            made.close();
            return;
        }

        online = made;
        world.player(null);
        shownServers = -1;
        menus.show("server");
    }

    private void refreshServers() {
        if (online != null) {
            online.refresh();
            shownServers = -1;
        }
    }

    private Online prepareOnline() {
        leaveOnline();
        clearOffline();
        return new Online(world, scene, camera, HUNTER, start, audio, platform.user());
    }

    private void failOnline(Online made, String key) {
        note.key(key);
        made.close();
    }

    private void startOnline(Online made) {
        online = made;
        world.player(null);
        note.key = null;
        note.caption = "";
        menus.close();
        platform.achievements().unlock("ONLINE");
    }

    private void listServers() {
        List<Matchmaker.Entry> entries = online.servers();
        serverNote.caption = online.problem().equals("online") ? "" : online.problem();

        if (entries.size() == shownServers && System.nanoTime() - listedAt < 1_000_000_000L) {
            return;
        }

        shownServers = entries.size();
        listedAt = System.nanoTime();
        serverRows.clear();

        if (entries.isEmpty()) {
            serverRows.add(new Label("").centred(true).tint(gui.theme.textOff)).key("arena.online.leer");
        }

        for (Matchmaker.Entry entry : entries) {
            String ping = entry.ping() < 0.0f ? "-" : String.valueOf(Math.round(entry.ping()));
            Button row = serverRows.add(new Button(Language.text("arena.online.eintrag", entry.name, entry.players, entry.max, ping)));
            row.prefHeight = 40.0f;
            row.onPress(() -> {
                online.join(entry);
                menus.show("suche");
            });
        }
    }

    private void leaveOnline() {
        if (online != null) {
            online.close();
            online = null;
            world.player(player);
        }
        netInfo.caption = "";
        news.caption = "";
        talk.caption = "";
    }

    private String voiceLine() {
        if (online.voice() == null) {
            return "";
        }

        StringBuilder names = new StringBuilder();

        for (int id : online.voice().speaking()) {
            EntityState someone = online.client().view(id);

            if (names.length() > 0) {
                names.append(", ");
            }
            names.append(someone == null ? "#" + id : Language.text("arena.online.spieler", id));
        }

        String own = online.voice().transmitting() ? Language.text("arena.online.sendet")
                : online.voice().microphone().running() ? Language.text("arena.online.taste") : online.voice().microphone().problem();
        return names.length() == 0 ? own : own + " | " + Language.text("arena.online.spricht", names);
    }

    private void progress(int reachedWave, int killed) {
        if (reachedWave > bestWave) {
            bestWave = reachedWave;
            platform.achievements().stat("wellen", Math.max(platform.achievements().statInt("wellen"), reachedWave));
        }
        if (killed > countedKills) {
            platform.achievements().add("gegner", killed - countedKills);
            countedKills = killed;
        }
    }

    private void toMenu() {
        leaveOnline();
        menus.show("start");
    }

    private void clearOffline() {
        for (Mob mob : new ArrayList<>(world.mobs())) {
            removeEnemy(mob);
        }
    }

    private void updateOnline(float dt) {
        if (online.phase() != Online.Phase.PLAYING && online.client() == null) {
            online.update(dt, input(command));

            if ("server".equals(menus.current())) {
                listServers();
            } else if ("suche".equals(menus.current())) {
                Matchmaker m = online.matchmaker();
                searchNote.caption = m == null ? online.problem()
                        : Language.text("arena.online.warte", m.waited(), Math.max(1, m.queued()), online.problem());
            }
            return;
        }
        if (online.client() != null && ("suche".equals(menus.current()) || "server".equals(menus.current()))) {
            menus.close();
            platform.achievements().unlock("ONLINE");
        }

        if (pressed("pause")) {
            if (!menus.isOpen()) {
                menus.show("pause");
            } else if ("pause".equals(menus.current())) {
                menus.close();
            }
        }

        turnCamera();

        if (online.voice() != null) {
            online.voice().push(controls.down("sprechen"));
        }
        online.update(dt, input(command));
        progress(online.wave(), online.kills());

        NetClient client = online.client();
        EntityState me = online.me();

        if (client.state() == NetClient.State.DENIED || client.state() == NetClient.State.CLOSED) {
            String reason = client.reason();
            leaveOnline();
            menus.show("start");
            note.key = null;
            note.caption = Language.text("arena.online.getrennt", reason);
            return;
        }

        life.fraction(me == null ? 1.0f : me.health / 100.0f);
        info.key("arena.welle", online.wave());
        netInfo.key("arena.online.info", client.ping(), Math.round(client.loss() * 100.0f), online.players(),
                String.format(Locale.ROOT, "%.1f", client.kilobytesIn()),
                String.format(Locale.ROOT, "%.1f", client.kilobytesOut()));

        StringBuilder lines = new StringBuilder();

        for (String entry : online.news()) {
            String[] part = entry.split("\\|", 2);

            if (part.length == 2) {
                if (lines.length() > 0) {
                    lines.append('\n');
                }
                lines.append(Language.text("arena.online." + part[0], part[1]));
            }
        }
        news.caption = lines.toString();
        talk.caption = voiceLine();
        cross.colour[0] = 0.92f;
        cross.colour[1] = 0.93f - online.flash() * 0.8f;
        cross.colour[2] = 0.95f - online.flash() * 0.8f;
    }

    @Override
    protected void update(float dt) {
        if (online != null) {
            updateOnline(dt);
            return;
        }

        if (pressed("pause")) {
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
    protected void stop() {
        leaveOnline();
    }

    @Override
    protected void fixedUpdate(float dt) {
        if (online != null || menus.isOpen()) {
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
        bestWave = 0;
        countedKills = 0;
        nextWave();
        menus.close();
    }

    private void nextWave() {
        wave++;
        progress(wave - 1, countedKills);
        info.key("arena.welle", wave);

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
        enemy.brain(HUNTER);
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
                progress(bestWave, countedKills + 1);
            }
        }
    }
}
