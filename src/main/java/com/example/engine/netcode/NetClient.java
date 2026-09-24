package com.example.engine.netcode;

import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class NetClient {
    public enum State { CONNECTING, CONNECTED, DENIED, CLOSED }

    private static final int RING = 256;
    private static final int SNAPSHOTS = 32;
    private static final float RETRY = 0.25f;
    private static final float GIVE_UP = 6.0f;
    private static final double TIMEOUT = 6.0;
    private static final int MAX_RECORDS = 4096;
    private static final int MOVEMENT = EntityState.GROUND | EntityState.CROUCHED | EntityState.SPRINTING;

    public int maxRedundant = 8;
    public float minDelay = 0.05f;
    public float maxDelay = 0.25f;
    public float maxGuess = 0.25f;
    public float smoothing = 12.0f;
    public float snapDistance = 3.0f;

    private final Transport transport;
    private final SocketAddress server;
    private final String name;
    private final byte[] buffer = new byte[2048];
    private final SocketAddress[] from = new SocketAddress[1];
    private final BitReader reader = new BitReader();
    private final BitWriter writer = new BitWriter(512);
    private final Pieces pieces = new Pieces();

    private final Command[] commands = new Command[RING];
    private final EntityState[] predictions = new EntityState[RING];
    private final Snapshot[] snapshots = new Snapshot[SNAPSHOTS];
    private final Map<Integer, Remote> remotes = new HashMap<>();
    private final List<EntityState> view = new ArrayList<>();
    private final EntityState predicted = new EntityState();
    private final EntityState previous = new EntityState();
    private final EntityState shownOwn = new EntityState();
    private final EntityState confirmed = new EntityState();
    private final Snapshot scratch = new Snapshot();

    private Simulation simulation;
    private State state = State.CONNECTING;
    private String reason = "";
    private Link link;
    private int salt;
    private boolean challenged;
    private float retry;
    private double started;
    private double time;
    private float accumulator;
    private int tickRate = Protocol.TICK_RATE;
    private int snapshotRate = 30;
    private int ownId = -1;
    private boolean ownKnown;
    private int sequence = -1;
    private int acknowledged = -1;
    private int newestTick = -1;
    private double newestAt;
    private int previousTick = -1;
    private double previousAt;
    private float arrivalJitter;
    private float renderTick = -1.0f;
    private float delayTicks = 6.0f;
    private float offsetX;
    private float offsetY;
    private float offsetZ;
    private int corrections;
    private int replayed;
    private int guessed;
    private int dropped;

    public NetClient(Transport transport, SocketAddress server, String name) {
        this.transport = transport;
        this.server = server;
        this.name = name == null ? "Spieler" : name;

        for (int i = 0; i < RING; i++) {
            commands[i] = new Command();
            predictions[i] = new EntityState();
        }
        for (int i = 0; i < SNAPSHOTS; i++) {
            snapshots[i] = new Snapshot();
        }
    }

    public NetClient simulation(Simulation simulation) {
        this.simulation = simulation;
        return this;
    }

    public State state() {
        return state;
    }

    public boolean connected() {
        return state == State.CONNECTED;
    }

    public String reason() {
        return reason;
    }

    public int ownId() {
        return ownId;
    }

    public int tickRate() {
        return tickRate;
    }

    public int ping() {
        return link == null ? 0 : (int) Math.round(link.rtt() * 1000.0);
    }

    public float loss() {
        return link == null ? 0.0f : link.loss();
    }

    public float kilobytesIn() {
        return link == null ? 0.0f : link.kilobytesIn();
    }

    public float kilobytesOut() {
        return link == null ? 0.0f : link.kilobytesOut();
    }

    public long bytesIn() {
        return link == null ? 0 : link.totalIn();
    }

    public long bytesOut() {
        return link == null ? 0 : link.totalOut();
    }

    public int corrections() {
        return corrections;
    }

    public int replayed() {
        return replayed;
    }

    public int guessed() {
        return guessed;
    }

    public int dropped() {
        return dropped;
    }

    public float delay() {
        return delayTicks / tickRate;
    }

    public float renderTick() {
        return renderTick;
    }

    public int serverTick() {
        return newestTick;
    }

    public int sequence() {
        return sequence;
    }

    public int acknowledged() {
        return acknowledged;
    }

    public void send(String message) {
        if (link != null) {
            link.reliable(message.getBytes(StandardCharsets.UTF_8));
        }
    }

    public String takeMessage() {
        byte[] data = link == null ? null : link.takeMessage();
        return data == null ? null : new String(data, StandardCharsets.UTF_8);
    }

    public EntityState own() {
        if (!ownKnown) {
            return null;
        }

        float alpha = Math.min(accumulator * tickRate, 1.0f);

        shownOwn.set(predicted);
        shownOwn.x = previous.x + (predicted.x - previous.x) * alpha + offsetX;
        shownOwn.y = previous.y + (predicted.y - previous.y) * alpha + offsetY;
        shownOwn.z = previous.z + (predicted.z - previous.z) * alpha + offsetZ;
        return shownOwn;
    }

    public EntityState confirmed() {
        return ownKnown ? confirmed : null;
    }

    public List<EntityState> view() {
        return view;
    }

    public EntityState view(int id) {
        Remote remote = remotes.get(id);
        return remote == null ? null : remote.shown;
    }

    public void close() {
        if (link != null && state == State.CONNECTED) {
            BitWriter out = new BitWriter(16);
            Protocol.header(out, Protocol.BYE);
            out.bits(link.token, 32);
            byte[] packet = out.finish();

            for (int i = 0; i < 3; i++) {
                transport.send(server, packet, packet.length);
            }
        }
        state = State.CLOSED;
        reason = "getrennt";
    }

    public void update(float dt, Command input) {
        time += dt;
        receive();

        if (state == State.CONNECTING) {
            handshake(dt);
            return;
        }
        if (state != State.CONNECTED) {
            return;
        }

        float step = 1.0f / tickRate;
        int steps = 0;

        accumulator += dt;

        while (accumulator >= step && steps < 5) {
            tick(input, step);
            accumulator -= step;
            steps++;
        }
        if (steps == 5) {
            accumulator = 0.0f;
        }

        clock(dt);
        interpolate();

        float fade = (float) Math.exp(-smoothing * dt);
        offsetX *= fade;
        offsetY *= fade;
        offsetZ *= fade;

        if (link.silence(time) > TIMEOUT) {
            state = State.CLOSED;
            reason = "Verbindung verloren";
        }
    }

    private void handshake(float dt) {
        retry -= dt;

        if (time - started > GIVE_UP) {
            state = State.DENIED;
            reason = "Keine Antwort vom Server";
            return;
        }
        if (retry > 0.0f) {
            return;
        }
        retry = RETRY;

        BitWriter out = writer.reset();

        if (!challenged) {
            Protocol.header(out, Protocol.CONNECT);
            out.bits(Protocol.VERSION, 8);
        } else {
            Protocol.header(out, Protocol.RESPONSE);
            out.bits(salt, 32).text(name);
        }

        byte[] packet = out.finish();
        transport.send(server, packet, packet.length);
    }

    private void tick(Command input, float step) {
        sequence++;

        Command command = commands[sequence & (RING - 1)];

        if (input != null) {
            command.set(input);
        } else {
            command.set(new Command());
        }

        command.sequence = sequence;
        command.viewTick = renderTick > 0.0f ? renderTick : 0.0f;
        command.quantize();

        previous.set(predicted);

        if (ownKnown && simulation != null) {
            simulation.step(predicted, command, step);
            predicted.quantize();
        }
        predictions[sequence & (RING - 1)].set(predicted);

        BitWriter out = writer.reset();
        Protocol.header(out, Protocol.DATA);
        out.bits(link.token, 32);
        link.write(out, time);

        int unacked = sequence - acknowledged;
        int count = Math.max(1, Math.min(Math.min(unacked, Math.min(maxRedundant, 8)), sequence + 1));

        out.varint(newestTick + 1);
        out.bits(count, 4);
        out.bits(sequence, 32);

        Command before = null;

        for (int i = count - 1; i >= 0; i--) {
            Command sent = commands[(sequence - i) & (RING - 1)];
            sent.write(out, before);
            before = sent;
        }

        byte[] packet = out.finish();
        transport.send(server, packet, packet.length);
        link.counted(packet.length, 0, time);
    }

    private void clock(float dt) {
        if (newestTick < 0) {
            return;
        }

        float interval = (float) tickRate / Math.max(snapshotRate, 1);
        float wanted = interval * 1.2f + arrivalJitter * tickRate * 2.0f + 1.0f;
        wanted = Math.max(minDelay * tickRate, Math.min(maxDelay * tickRate, wanted));
        delayTicks += (wanted - delayTicks) * Math.min(dt * 2.0f, 1.0f);

        float target = newestTick + (float) (time - newestAt) * tickRate - delayTicks;

        if (renderTick < 0.0f || Math.abs(target - renderTick) > tickRate * 0.5f) {
            renderTick = target;
            return;
        }

        float error = target - renderTick;
        float speed = 1.0f + Math.max(-0.1f, Math.min(0.1f, error * 0.05f));
        renderTick += dt * tickRate * speed;
    }

    private void interpolate() {
        view.clear();
        guessed = 0;

        Iterator<Remote> all = remotes.values().iterator();

        while (all.hasNext()) {
            Remote remote = all.next();

            if (remote.goneTick >= 0 && renderTick >= remote.goneTick) {
                all.remove();
                continue;
            }

            int mode = remote.sample(renderTick, tickRate, maxGuess);

            if (mode == Remote.WAITING) {
                continue;
            }
            if (mode == Remote.GUESSED) {
                guessed++;
            }
            view.add(remote.shown);
        }
        view.sort((a, b) -> Integer.compare(a.id, b.id));
    }

    private void receive() {
        for (int i = 0; i < 1024; i++) {
            int length = transport.receive(buffer, from);

            if (length < 0) {
                return;
            }
            if (!server.equals(from[0])) {
                continue;
            }
            handle(buffer, length);
        }
    }

    private void handle(byte[] data, int length) {
        BitReader in = reader.wrap(data, 0, length);

        if (length < 3 || in.bits(16) != Protocol.MAGIC) {
            return;
        }

        switch (in.bits(3)) {
            case Protocol.CHALLENGE -> {
                if (state == State.CONNECTING) {
                    salt = in.bits(32);
                    challenged = !in.broken();
                    retry = 0.0f;
                }
            }
            case Protocol.ACCEPT -> accepted(in);
            case Protocol.DENY -> {
                if (state == State.CONNECTING) {
                    reason = in.text();
                    state = State.DENIED;
                }
            }
            case Protocol.DATA -> data(in, length);
            case Protocol.PIECE -> {
                if (link != null && in.bits(32) == link.token) {
                    byte[] whole = pieces.join(in, time);

                    if (whole != null) {
                        BitReader peek = new BitReader(whole, 0, whole.length);

                        if (peek.bits(16) == Protocol.MAGIC && peek.bits(3) == Protocol.DATA) {
                            handle(whole, whole.length);
                        }
                    }
                }
            }
            case Protocol.BYE -> {
                if (link != null && in.bits(32) == link.token) {
                    String text = in.text();
                    state = State.CLOSED;
                    reason = text.isEmpty() ? "vom Server getrennt" : text;
                }
            }
            default -> {
            }
        }
    }

    private void accepted(BitReader in) {
        int token = in.bits(32);
        int id = in.varint();
        int rate = in.varint();
        int snaps = in.varint();
        in.bits(32);

        if (in.broken() || state != State.CONNECTING) {
            return;
        }

        link = new Link(server, time);
        link.token = token;
        ownId = id;
        tickRate = Math.max(10, Math.min(rate, 240));
        snapshotRate = Math.max(1, Math.min(snaps, tickRate));
        state = State.CONNECTED;
        reason = "";
    }

    private void data(BitReader in, int length) {
        if (link == null || in.bits(32) != link.token || in.broken()) {
            return;
        }

        link.counted(0, length, time);

        if (!link.read(in, time)) {
            return;
        }

        int tick = in.bits(32);
        int baseDelta = in.varint();
        int ack = in.signed();
        int self = in.varint();

        if (in.broken() || tick < 0) {
            return;
        }

        Snapshot base = null;

        if (baseDelta > 0) {
            Snapshot candidate = snapshots[Math.floorMod(tick - baseDelta, SNAPSHOTS)];

            if (candidate.tick != tick - baseDelta) {
                dropped++;
                return;
            }
            base = candidate;
        }

        if (tick <= newestTick - SNAPSHOTS || snapshots[Math.floorMod(tick, SNAPSHOTS)].tick == tick) {
            return;
        }

        if (!Snapshot.read(in, base, scratch, MAX_RECORDS)) {
            dropped++;
            return;
        }

        Snapshot stored = snapshots[Math.floorMod(tick, SNAPSHOTS)];
        stored.entities.clear();
        stored.entities.addAll(scratch.entities);
        stored.tick = tick;
        ownId = self;

        for (EntityState entity : stored.entities) {
            if (entity.id != ownId) {
                remotes.computeIfAbsent(entity.id, Remote::new).add(tick, entity);
            }
        }

        if (tick > newestTick) {
            arrived(tick);

            for (Remote remote : remotes.values()) {
                if (stored.find(remote.id) == null) {
                    if (remote.goneTick < 0) {
                        remote.goneTick = tick;
                    }
                } else {
                    remote.goneTick = -1;
                }
            }

            EntityState mine = stored.find(ownId);

            if (mine != null) {
                reconcile(mine, ack);
            }
        }
    }

    private void arrived(int tick) {
        if (previousTick >= 0) {
            double expected = (tick - previousTick) / (double) tickRate;
            double actual = time - previousAt;
            arrivalJitter += ((float) Math.abs(actual - expected) - arrivalJitter) * 0.1f;
        }

        previousTick = tick;
        previousAt = time;
        newestTick = tick;
        newestAt = time;
    }

    private void reconcile(EntityState server, int ack) {
        confirmed.set(server);

        if (!ownKnown || ack < 0 || sequence - ack >= RING || ack > sequence) {
            predicted.set(server);
            previous.set(server);
            ownKnown = true;
            acknowledged = Math.max(acknowledged, ack);
            return;
        }

        if (ack <= acknowledged) {
            keepServerFields(server);
            return;
        }
        acknowledged = ack;

        EntityState guess = predictions[ack & (RING - 1)];
        boolean same = EntityState.q(guess.x, EntityState.POSITION) == EntityState.q(server.x, EntityState.POSITION)
                && EntityState.q(guess.y, EntityState.POSITION) == EntityState.q(server.y, EntityState.POSITION)
                && EntityState.q(guess.z, EntityState.POSITION) == EntityState.q(server.z, EntityState.POSITION)
                && EntityState.q(guess.vx, EntityState.SPEED) == EntityState.q(server.vx, EntityState.SPEED)
                && EntityState.q(guess.vy, EntityState.SPEED) == EntityState.q(server.vy, EntityState.SPEED)
                && EntityState.q(guess.vz, EntityState.SPEED) == EntityState.q(server.vz, EntityState.SPEED)
                && (guess.flags & MOVEMENT) == (server.flags & MOVEMENT);

        if (same || simulation == null) {
            keepServerFields(server);

            if (simulation == null) {
                predicted.set(server);
            }
            return;
        }

        float alpha = Math.min(accumulator * tickRate, 1.0f);
        float beforeX = previous.x + (predicted.x - previous.x) * alpha + offsetX;
        float beforeY = previous.y + (predicted.y - previous.y) * alpha + offsetY;
        float beforeZ = previous.z + (predicted.z - previous.z) * alpha + offsetZ;
        float step = 1.0f / tickRate;

        predicted.set(server);

        for (int seq = ack + 1; seq <= sequence; seq++) {
            simulation.step(predicted, commands[seq & (RING - 1)], step);
            predicted.quantize();
            predictions[seq & (RING - 1)].set(predicted);
            replayed++;
        }

        corrections++;

        if (sequence - 1 > ack) {
            previous.set(predictions[(sequence - 1) & (RING - 1)]);
        } else {
            previous.set(server);
        }

        offsetX = beforeX - (previous.x + (predicted.x - previous.x) * alpha);
        offsetY = beforeY - (previous.y + (predicted.y - previous.y) * alpha);
        offsetZ = beforeZ - (previous.z + (predicted.z - previous.z) * alpha);

        if (offsetX * offsetX + offsetY * offsetY + offsetZ * offsetZ > snapDistance * snapDistance) {
            offsetX = 0.0f;
            offsetY = 0.0f;
            offsetZ = 0.0f;
            previous.set(predicted);
        }
    }

    private void keepServerFields(EntityState server) {
        predicted.health = server.health;
        predicted.extra = server.extra;
        predicted.kind = server.kind;
        predicted.id = server.id;
        predicted.flags = (predicted.flags & ~EntityState.DEAD) | (server.flags & EntityState.DEAD);
    }
}
