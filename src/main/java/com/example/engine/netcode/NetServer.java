package com.example.engine.netcode;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class NetServer {
    public interface Events {
        default void joined(NetServer server, NetPlayer player) {
        }

        default void left(NetServer server, NetPlayer player, String reason) {
        }

        default void command(NetServer server, NetPlayer player, Command command) {
        }

        default void tick(NetServer server, float dt) {
        }

        default void message(NetServer server, NetPlayer player, String text) {
        }

        default void cheat(NetServer server, NetPlayer player, String what, float score) {
        }
    }

    private static final int MAX_PENDING = 256;
    private static final int MAX_PACKETS_PER_UPDATE = 4096;
    private static final double TIMEOUT = 6.0;

    public int tickRate = Protocol.TICK_RATE;
    public int snapshotRate = 30;
    public int maxPlayers = 16;
    public int playerKind = 1;
    public int inputBuffer = 2;
    public float relevance;
    public float spawnX;
    public float spawnY;
    public float spawnZ;
    public final Hitboxes hitboxes = new Hitboxes();
    public final AntiCheat antiCheat = new AntiCheat();
    public final History history = new History(64);

    private final Transport transport;
    private final SecureRandom dice = new SecureRandom();
    private final List<NetPlayer> players = new ArrayList<>();
    private final Map<SocketAddress, NetPlayer> byAddress = new HashMap<>();
    private final Map<SocketAddress, int[]> pending = new HashMap<>();
    private final List<EntityState> entities = new ArrayList<>();
    private final byte[] buffer = new byte[2048];
    private final SocketAddress[] from = new SocketAddress[1];
    private final BitReader reader = new BitReader();
    private final BitWriter writer = new BitWriter(2048);
    private final float[] spot = new float[3];
    private final List<NetPlayer> roster = new ArrayList<>();

    private Simulation simulation;
    private Solids solids = Solids.NONE;
    private Events events = new Events() {
    };
    private int nextId = 1;
    private double time;
    private float accumulator;
    private int tick;
    private long snapshotBytes;
    private int snapshotCount;

    public NetServer(Transport transport) {
        this.transport = transport;
    }

    public NetServer simulation(Simulation simulation) {
        this.simulation = simulation;
        return this;
    }

    public NetServer solids(Solids solids) {
        this.solids = solids == null ? Solids.NONE : solids;
        return this;
    }

    public NetServer events(Events events) {
        this.events = events;
        return this;
    }

    public int tick() {
        return tick;
    }

    public double time() {
        return time;
    }

    public float tickSeconds() {
        return 1.0f / tickRate;
    }

    public List<NetPlayer> players() {
        return players;
    }

    public List<EntityState> entities() {
        return entities;
    }

    public float averageSnapshot() {
        return snapshotCount == 0 ? 0.0f : (float) snapshotBytes / snapshotCount;
    }

    public EntityState spawn(int kind) {
        EntityState state = new EntityState();
        state.id = nextId++;
        state.kind = kind;
        entities.add(state);
        return state;
    }

    public EntityState entity(int id) {
        int low = 0;
        int high = entities.size() - 1;

        while (low <= high) {
            int middle = (low + high) >>> 1;
            int at = entities.get(middle).id;

            if (at < id) {
                low = middle + 1;
            } else if (at > id) {
                high = middle - 1;
            } else {
                return entities.get(middle);
            }
        }
        return null;
    }

    public void remove(int id) {
        EntityState found = entity(id);

        if (found != null) {
            entities.remove(found);
        }
    }

    public NetPlayer player(int id) {
        for (NetPlayer player : players) {
            if (player.id == id) {
                return player;
            }
        }
        return null;
    }

    public NetPlayer player(SocketAddress address) {
        return byAddress.get(address);
    }

    public void send(NetPlayer player, String message) {
        player.link.reliable(message.getBytes(StandardCharsets.UTF_8));
    }

    public void broadcast(String message) {
        byte[] data = message.getBytes(StandardCharsets.UTF_8);

        for (NetPlayer player : players) {
            player.link.reliable(data);
        }
    }

    public boolean ready(NetPlayer player, String action, float seconds) {
        return player.ready(action, seconds, time);
    }

    public void kick(NetPlayer player, String reason) {
        if (player.gone) {
            return;
        }

        BitWriter out = new BitWriter(64);
        Protocol.header(out, Protocol.BYE);
        out.bits(player.link.token, 32).text(reason);
        byte[] packet = out.finish();

        for (int i = 0; i < 3; i++) {
            transport.send(player.link.address, packet, packet.length);
        }
        drop(player, reason);
    }

    public void strike(NetPlayer player, String what, float score) {
        player.suspicion += score;
        player.strikes++;
        player.lastOffence = what;
        events.cheat(this, player, what, score);

        if (player.suspicion >= antiCheat.kickScore) {
            kick(player, "Verbindung getrennt: Verdacht auf Betrug (" + what + ")");
        }
    }

    public void update(float dt) {
        time += dt;
        receive();
        accumulator += dt;

        float step = tickSeconds();
        int steps = 0;

        while (accumulator >= step && steps < 8) {
            step();
            accumulator -= step;
            steps++;
        }
        if (steps == 8) {
            accumulator = 0.0f;
        }
    }

    public void close() {
        for (NetPlayer player : new ArrayList<>(players)) {
            kick(player, "Server wurde beendet");
        }
        transport.close();
    }

    public Shot hitscan(NetPlayer shooter, float ox, float oy, float oz, float dx, float dy, float dz, float range) {
        return hitscanAt(shooter, shooter == null ? tick : shooter.viewTick, ox, oy, oz, dx, dy, dz, range);
    }

    public Shot hitscanAt(NetPlayer shooter, float rewind, float ox, float oy, float oz,
                          float dx, float dy, float dz, float range) {
        Shot shot = new Shot();
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);

        if (length < 1e-6f) {
            return shot;
        }

        dx /= length;
        dy /= length;
        dz /= length;

        float best = -1.0f;
        int target = -1;

        shot.rewound = (tick - rewind) / tickRate;

        for (EntityState state : entities) {
            if (shooter != null && state.id == shooter.id || !hitboxes.has(state.kind) || state.has(EntityState.DEAD)) {
                continue;
            }

            if (!history.position(state.id, rewind, spot)) {
                spot[0] = state.x;
                spot[1] = state.y;
                spot[2] = state.z;
            }

            float t = Hitboxes.capsule(ox, oy, oz, dx, dy, dz, spot[0], spot[1], spot[2],
                    hitboxes.radius(state.kind), hitboxes.height(state.kind));

            if (t >= 0.0f && t <= range && (best < 0.0f || t < best)) {
                best = t;
                target = state.id;
            }
        }

        float wall = solids.ray(ox, oy, oz, dx, dy, dz, best >= 0.0f ? best : range);

        if (wall >= 0.0f && (best < 0.0f || wall < best)) {
            shot.wall = true;
            best = wall;
            target = -1;
        }

        if (best >= 0.0f) {
            shot.entity = target;
            shot.distance = best;
            shot.x = ox + dx * best;
            shot.y = oy + dy * best;
            shot.z = oz + dz * best;
        }
        return shot;
    }

    private void step() {
        tick++;
        float dt = tickSeconds();

        roster.clear();
        roster.addAll(players);

        for (NetPlayer player : roster) {
            if (player.gone) {
                continue;
            }

            player.budget = Math.min(player.budget + 1.0f, antiCheat.maxBurst);

            if (player.buffering && player.queue.size() >= inputBuffer) {
                player.buffering = false;
            }
            if (player.buffering) {
                continue;
            }

            int wanted = player.queue.size() > inputBuffer + 2 ? 2 : 1;

            for (int i = 0; i < wanted && player.budget >= 1.0f && !player.queue.isEmpty() && !player.gone; i++) {
                run(player, player.queue.poll(), dt);
                player.budget -= 1.0f;
            }

            if (player.queue.isEmpty()) {
                player.buffering = true;
            }
        }

        events.tick(this, dt);

        for (EntityState state : entities) {
            state.quantize();
        }

        history.record(tick, entities, hitboxes);

        int every = Math.max(1, tickRate / Math.max(1, snapshotRate));

        if (tick % every == 0) {
            for (NetPlayer player : new ArrayList<>(players)) {
                snapshot(player);
            }
        }

        for (NetPlayer player : new ArrayList<>(players)) {
            player.suspicion = Math.max(0.0f, player.suspicion - antiCheat.forgive * dt);

            if (player.link.silence(time) > TIMEOUT) {
                drop(player, "Zeitueberschreitung");
            }
        }

        pending.values().removeIf(entry -> time - entry[1] / 1000.0 > 5.0);
    }

    private void run(NetPlayer player, Command command, float dt) {
        if (!antiCheat.sanitize(command)) {
            strike(player, "ungueltige Eingabe", antiCheat.invalidInput);
            if (player.gone) {
                return;
            }
        }

        float oldest = tick - antiCheat.maxRewind * tickRate;

        if (command.viewTick <= 0.0f) {
            command.viewTick = tick;
        } else if (command.viewTick < oldest - antiCheat.rewindSlack * tickRate) {
            strike(player, "Blick zu weit zurueck", antiCheat.farRewind);
        }
        player.viewTick = Math.max(oldest, Math.min(command.viewTick, tick));

        if (simulation != null) {
            simulation.step(player.entity, command, dt);
            player.entity.quantize();
        }

        player.processed = command.sequence;
        player.last.set(command);
        events.command(this, player, command);
    }

    private void snapshot(NetPlayer player) {
        int every = Math.max(1, tickRate / Math.max(1, snapshotRate));
        Snapshot frame = player.sent[(tick / every) % NetPlayer.SENT];
        int count = 0;

        for (EntityState state : entities) {
            if (state.id == player.id || relevant(player, state)) {
                count++;
            }
        }

        frame.tick = tick;
        frame.resize(count);
        int at = 0;

        for (EntityState state : entities) {
            if (state.id == player.id || relevant(player, state)) {
                frame.entities.get(at++).set(state);
            }
        }

        Snapshot base = null;

        if (player.snapshotAck >= 0) {
            Snapshot candidate = player.sent[(player.snapshotAck / every) % NetPlayer.SENT];

            if (candidate.tick == player.snapshotAck && candidate != frame) {
                base = candidate;
            }
        }

        BitWriter out = begin(player);
        int start = out.bitLength();

        out.bits(tick, 32);
        out.varint(base == null ? 0 : tick - base.tick);
        out.signed(player.processed);
        out.varint(player.id);
        Snapshot.write(out, frame, base);

        snapshotBytes += (out.bitLength() - start + 7) / 8;
        snapshotCount++;
        deliver(player, out.finish());
    }

    private boolean relevant(NetPlayer player, EntityState state) {
        if (relevance <= 0.0f) {
            return true;
        }
        return state.distance(player.entity) <= relevance;
    }

    private BitWriter begin(NetPlayer player) {
        BitWriter out = writer.reset();
        Protocol.header(out, Protocol.DATA);
        out.bits(player.link.token, 32);
        player.link.write(out, time);
        return out;
    }

    private void deliver(NetPlayer player, byte[] packet) {
        if (packet.length <= Protocol.MTU) {
            transport.send(player.link.address, packet, packet.length);
        } else {
            for (byte[] piece : player.pieces.split(packet, player.link.token)) {
                transport.send(player.link.address, piece, piece.length);
            }
        }
        player.link.counted(packet.length, 0, time);
    }

    private void receive() {
        for (int i = 0; i < MAX_PACKETS_PER_UPDATE; i++) {
            int length = transport.receive(buffer, from);

            if (length < 0) {
                return;
            }
            handle(from[0], buffer, length);
        }
    }

    private void handle(SocketAddress address, byte[] data, int length) {
        BitReader in = reader.wrap(data, 0, length);

        if (length < 3 || in.bits(16) != Protocol.MAGIC) {
            return;
        }

        int type = in.bits(3);
        NetPlayer player = byAddress.get(address);

        switch (type) {
            case Protocol.CONNECT -> connect(address, in, player);
            case Protocol.RESPONSE -> respond(address, in, player);
            case Protocol.DATA -> data(player, in, length);
            case Protocol.PIECE -> piece(address, player, in);
            case Protocol.BYE -> {
                if (player != null && in.bits(32) == player.link.token && !in.broken()) {
                    drop(player, "verlassen");
                }
            }
            default -> {
            }
        }
    }

    private void connect(SocketAddress address, BitReader in, NetPlayer player) {
        int version = in.bits(8);

        if (in.broken()) {
            return;
        }
        if (player != null) {
            accept(player);
            return;
        }
        if (version != Protocol.VERSION) {
            deny(address, "Version passt nicht (Server " + Protocol.VERSION + ")");
            return;
        }
        if (players.size() >= maxPlayers) {
            deny(address, "Server ist voll");
            return;
        }
        if (pending.size() >= MAX_PENDING && !pending.containsKey(address)) {
            return;
        }

        int[] entry = pending.computeIfAbsent(address, key -> new int[] { dice.nextInt(), (int) (time * 1000.0) });
        BitWriter out = new BitWriter(16);

        Protocol.header(out, Protocol.CHALLENGE);
        out.bits(entry[0], 32);
        byte[] packet = out.finish();
        transport.send(address, packet, packet.length);
    }

    private void respond(SocketAddress address, BitReader in, NetPlayer player) {
        int salt = in.bits(32);
        String name = in.text();

        if (in.broken()) {
            return;
        }
        if (player != null) {
            accept(player);
            return;
        }

        int[] entry = pending.get(address);

        if (entry == null || entry[0] != salt || players.size() >= maxPlayers) {
            return;
        }

        pending.remove(address);

        EntityState body = spawn(playerKind);
        body.position(spawnX, spawnY, spawnZ);
        body.health = 100;

        Link link = new Link(address, time);
        int token;

        do {
            token = dice.nextInt();
        } while (token == 0);

        link.token = token;

        NetPlayer made = new NetPlayer(body.id, clean(name), body, link);
        made.budget = antiCheat.maxBurst * 0.5f;
        players.add(made);
        byAddress.put(address, made);
        accept(made);
        events.joined(this, made);
    }

    private void accept(NetPlayer player) {
        BitWriter out = new BitWriter(32);

        Protocol.header(out, Protocol.ACCEPT);
        out.bits(player.link.token, 32).varint(player.id).varint(tickRate).varint(snapshotRate).bits(tick, 32);
        byte[] packet = out.finish();
        transport.send(player.link.address, packet, packet.length);
    }

    private void deny(SocketAddress address, String reason) {
        BitWriter out = new BitWriter(64);

        Protocol.header(out, Protocol.DENY);
        out.text(reason);
        byte[] packet = out.finish();
        transport.send(address, packet, packet.length);
    }

    private void data(NetPlayer player, BitReader in, int length) {
        if (player == null || player.gone) {
            return;
        }

        int token = in.bits(32);

        if (token != player.link.token || in.broken()) {
            return;
        }

        if (time - player.packetWindow >= 1.0) {
            player.packetWindow = time;
            player.packets = 0;
        }

        if (++player.packets > antiCheat.maxPackets) {
            strike(player, "zu viele Pakete", antiCheat.flood);
            return;
        }

        player.link.counted(0, length, time);

        if (!player.link.read(in, time)) {
            if (in.broken()) {
                strike(player, "kaputtes Paket", antiCheat.broken);
            }
            return;
        }

        byte[] message;

        while ((message = player.link.takeMessage()) != null) {
            events.message(this, player, new String(message, StandardCharsets.UTF_8));
        }

        if (player.link.overflowed()) {
            kick(player, "zu viele Nachrichten");
            return;
        }

        int ack = in.varint() - 1;
        int count = in.bits(4);
        int newest = in.bits(32);

        if (in.broken() || count < 1 || count > 8) {
            strike(player, "kaputtes Paket", antiCheat.broken);
            return;
        }

        if (ack > player.snapshotAck && ack <= tick) {
            player.snapshotAck = ack;
        }

        Command before = null;

        for (int i = 0; i < count; i++) {
            Command command = new Command();
            command.read(in, before);
            command.sequence = newest - (count - 1 - i);
            before = command;

            if (in.broken()) {
                strike(player, "kaputtes Paket", antiCheat.broken);
                return;
            }

            if (command.sequence > player.queued) {
                if (player.queue.size() >= antiCheat.maxQueue) {
                    strike(player, "zu viele Befehle", antiCheat.overflow);
                    continue;
                }
                player.queue.add(command);
                player.queued = command.sequence;
            }
        }
    }

    private void piece(SocketAddress address, NetPlayer player, BitReader in) {
        if (player == null || in.bits(32) != player.link.token || in.broken()) {
            return;
        }

        byte[] whole = player.pieces.join(in, time);

        if (whole != null && whole.length > 3) {
            BitReader peek = new BitReader(whole, 0, whole.length);

            if (peek.bits(16) == Protocol.MAGIC && peek.bits(3) == Protocol.DATA) {
                handle(address, whole, whole.length);
            }
        }
    }

    private void drop(NetPlayer player, String reason) {
        if (player.gone) {
            return;
        }

        player.gone = true;
        players.remove(player);
        byAddress.remove(player.link.address);
        remove(player.id);
        events.left(this, player, reason);
    }

    private static String clean(String name) {
        String trimmed = name == null ? "" : name.strip().replaceAll("\\p{Cntrl}", "");

        if (trimmed.isEmpty()) {
            return "Spieler";
        }
        return trimmed.length() > 24 ? trimmed.substring(0, 24) : trimmed;
    }
}
