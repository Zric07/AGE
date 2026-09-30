package com.example.game.arena;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.example.engine.ai.Tree;
import com.example.engine.audio.Audio;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.netcode.Command;
import com.example.engine.netcode.EntityState;
import com.example.engine.netcode.NetClient;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.Walker;
import com.example.engine.online.Gate;
import com.example.engine.online.Identity;
import com.example.engine.online.Matchmaker;
import com.example.engine.online.NetStack;
import com.example.engine.online.OnlineConfig;
import com.example.engine.platform.Platform;
import com.example.engine.render.Camera;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.voice.VoiceChat;
import com.example.engine.voice.VoiceRelay;
import com.example.engine.world.World;
import com.example.engine.world.WorldSolids;

final class Online implements Matchmaker.Events {
    static final int PORT = 7790;
    static final String MODE = "arena";

    enum Phase { IDLE, SEARCHING, CONNECTING, PLAYING }

    private final World world;
    private final Scene scene;
    private final Camera camera;
    private final Tree hunter;
    private final Vertex start;
    private final Audio audio;
    private final String name;
    private final Identity identity;
    private final OnlineConfig config = OnlineConfig.load();
    private final Material friend = Material.matt(0.2f, 0.45f, 0.9f);
    private final Material enemy = Material.matt(0.8f, 0.15f, 0.12f);
    private final Mesh playerShape = Mesh.capsule(1.6f, 0.35f, 12, 6);
    private final Mesh mobShape = Mesh.capsule(1.4f, 0.35f, 12, 6);
    private final Map<Integer, Node> shown = new HashMap<>();
    private final List<String> news = new ArrayList<>();
    private final Command command = new Command();

    private NetStack stack;
    private NetStack home;
    private Matchmaker matchmaker;
    private NetServer server;
    private ArenaRules rules;
    private VoiceRelay relay;
    private Gate gate;
    private NetClient client;
    private VoiceChat voice;
    private Phase phase = Phase.IDLE;
    private String problem = "";
    private int seenWave;
    private float flash;
    private int kills;

    Online(World world, Scene scene, Camera camera, Tree hunter, Vertex start, Audio audio, String name) {
        this.world = world;
        this.scene = scene;
        this.camera = camera;
        this.hunter = hunter;
        this.start = start;
        this.audio = audio;
        this.name = name;
        this.identity = Identity.load(Platform.current().folder().resolve("online.key"));
    }

    boolean host() {
        stack = NetStack.open(PORT, identity);

        if (stack == null) {
            return false;
        }

        serve(null);
        connectMaster();

        if (matchmaker != null) {
            matchmaker.host(name + "s Arena", MODE, "default", 8, false, false, false, null);
        }
        joinOwn();
        return true;
    }

    boolean join(String text) {
        InetSocketAddress target = parse(text);

        if (target == null || target.isUnresolved()) {
            return false;
        }

        stack = NetStack.open(0, identity);

        if (stack == null) {
            return false;
        }

        connect(target);
        return true;
    }

    boolean quick() {
        if (!openClientStack()) {
            return false;
        }
        if (matchmaker == null) {
            problem = "keine Vermittlung eingestellt (online.cfg)";
            return false;
        }

        matchmaker.search(MODE, "", 1);
        phase = Phase.SEARCHING;
        return true;
    }

    boolean browse() {
        if (!openClientStack() || matchmaker == null) {
            problem = matchmaker == null ? "keine Vermittlung eingestellt (online.cfg)" : problem;
            return false;
        }
        matchmaker.refresh(MODE, "");
        return true;
    }

    void refresh() {
        if (matchmaker != null) {
            matchmaker.refresh(MODE, "");
        }
    }

    void join(Matchmaker.Entry entry) {
        if (matchmaker != null) {
            matchmaker.join(entry);
            phase = Phase.CONNECTING;
        }
    }

    List<Matchmaker.Entry> servers() {
        return matchmaker == null ? List.of() : matchmaker.servers();
    }

    Matchmaker matchmaker() {
        return matchmaker;
    }

    Phase phase() {
        return phase;
    }

    String problem() {
        if (!problem.isEmpty()) {
            return problem;
        }
        return matchmaker == null ? "" : matchmaker.message();
    }

    boolean hosting() {
        return server != null;
    }

    NetClient client() {
        return client;
    }

    VoiceChat voice() {
        return voice;
    }

    int wave() {
        return seenWave;
    }

    float flash() {
        return flash;
    }

    int kills() {
        return kills;
    }

    List<String> news() {
        return news;
    }

    int players() {
        int count = 1;

        if (client != null) {
            for (EntityState state : client.view()) {
                if (state.kind == ArenaRules.PLAYER) {
                    count++;
                }
            }
        }
        return count;
    }

    EntityState me() {
        return client == null ? null : client.own();
    }

    void update(float dt, Command input) {
        if (matchmaker != null) {
            matchmaker.update(dt);

            if (server != null) {
                matchmaker.players(server.players().size());
            }
        }
        if (server != null) {
            server.update(dt);
            relay.update();
        }

        flash = Math.max(flash - dt * 4.0f, 0.0f);

        if (client == null) {
            return;
        }

        command.set(input);
        client.update(dt, command);

        if (client.connected()) {
            phase = Phase.PLAYING;
        }

        String message;

        while ((message = client.takeMessage()) != null) {
            read(message);
        }

        if (voice != null) {
            voice.update(dt, id -> {
                EntityState state = client.view(id);
                return state == null ? null : new Vertex(state.x, state.y + ArenaRules.EYE, state.z);
            });
        }

        show();
        follow();
    }

    void close() {
        if (voice != null) {
            voice.close();
        }
        if (client != null) {
            client.close();
        }
        if (matchmaker != null) {
            matchmaker.cancel();
            matchmaker.unhost();
            matchmaker.update(0.02f);
        }
        if (server != null) {
            server.close();
        }
        if (home != null) {
            home.close();
        }
        if (stack != null) {
            stack.close();
        }

        for (Node node : shown.values()) {
            scene.remove(node);
        }
        shown.clear();

        if (rules != null && server != null) {
            rules.reset(server);
        }
    }

    @Override
    public void found(Matchmaker m, Matchmaker.Found found) {
        if (found.local) {
            joinOwn();
        } else {
            connect(m.connect(found));
        }
    }

    @Override
    public void hostMatch(Matchmaker m, String match, String mode, int players, int team) {
        serve(match);
        m.host(name + "s Spiel", MODE, "default", Math.max(players, 4), false, false, false, match);
    }

    @Override
    public void problem(Matchmaker m, String text) {
        problem = text;
    }

    private boolean openClientStack() {
        if (stack == null) {
            stack = NetStack.open(0, identity);

            if (stack == null) {
                problem = "kein Netzwerkanschluss frei";
                return false;
            }
        }
        connectMaster();
        return true;
    }

    private void connectMaster() {
        if (matchmaker == null && config.usable()) {
            matchmaker = new Matchmaker(stack, config, name).events(this);
            matchmaker.connect();
        }
    }

    private void serve(String match) {
        gate = new Gate(config.masterSignKey, identity);
        gate.open = match == null;
        gate.match = match;
        stack.secure.serving(true).admission(gate);
        rules = new ArenaRules(world, hunter, start);
        server = rules.attach(new NetServer(stack.game()));
        relay = new VoiceRelay(stack.voice(), server);
    }

    private void joinOwn() {
        home = NetStack.open(0, identity);

        if (home == null) {
            problem = "kein Netzwerkanschluss frei";
            return;
        }

        SocketAddress own = new InetSocketAddress("127.0.0.1", stack.port());
        home.secure.trust(own, identity.publicKey());
        startClient(home, own);
    }

    private void connect(SocketAddress address) {
        if (address != null) {
            startClient(stack, address);
        }
    }

    private void startClient(NetStack through, SocketAddress address) {
        client = new NetClient(through.game(), address, name).simulation(new Walker(new WorldSolids(world)));
        voice = new VoiceChat(through.voice(), address, audio);
        voice.start();
        phase = Phase.CONNECTING;
    }

    private void read(String message) {
        String[] part = message.split("\\|", 2);

        switch (part[0]) {
            case "treffer" -> flash = 1.0f;
            case "welle" -> seenWave = Integer.parseInt(part[1]);
            case "erledigt" -> {
                if (part.length > 1 && part[1].equals(name)) {
                    kills++;
                }
                news.add(message);
            }
            default -> news.add(message);
        }

        while (news.size() > 4) {
            news.remove(0);
        }
    }

    private void show() {
        List<Integer> alive = new ArrayList<>();

        for (EntityState state : client.view()) {
            if (state.has(EntityState.DEAD)) {
                continue;
            }

            alive.add(state.id);
            Node node = shown.get(state.id);

            if (node == null) {
                boolean mob = state.kind == ArenaRules.MOB;
                node = scene.add(mob ? mobShape : playerShape, mob ? enemy : friend);
                shown.put(state.id, node);
            }

            node.position(state.x, state.y, state.z);
        }

        Iterator<Map.Entry<Integer, Node>> all = shown.entrySet().iterator();

        while (all.hasNext()) {
            Map.Entry<Integer, Node> entry = all.next();

            if (!alive.contains(entry.getKey())) {
                scene.remove(entry.getValue());
                all.remove();
            }
        }
    }

    private void follow() {
        EntityState me = client.own();

        if (me != null) {
            float eye = me.has(EntityState.CROUCHED) ? ArenaRules.CROUCH_EYE : ArenaRules.EYE;
            camera.position(me.x, me.y + eye, me.z);
        }
    }

    private static InetSocketAddress parse(String text) {
        String address = text == null || text.isBlank() ? "127.0.0.1" : text.trim();
        int colon = address.lastIndexOf(':');
        int port = PORT;

        if (colon > 0 && address.indexOf(':') == colon) {
            try {
                port = Integer.parseInt(address.substring(colon + 1));
                address = address.substring(0, colon);
            } catch (NumberFormatException ignored) {
                port = PORT;
            }
        }

        try {
            return new InetSocketAddress(address, port);
        } catch (IllegalArgumentException bad) {
            return null;
        }
    }
}
