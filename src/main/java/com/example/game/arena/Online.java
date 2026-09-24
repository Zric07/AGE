package com.example.game.arena;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.example.engine.ai.Tree;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.netcode.Command;
import com.example.engine.netcode.EntityState;
import com.example.engine.netcode.NetClient;
import com.example.engine.netcode.NetPlayer;
import com.example.engine.netcode.NetServer;
import com.example.engine.netcode.Shot;
import com.example.engine.netcode.UdpTransport;
import com.example.engine.netcode.Walker;
import com.example.engine.render.Camera;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.world.Mob;
import com.example.engine.world.World;
import com.example.engine.world.WorldSolids;

final class Online implements NetServer.Events {
    static final int PORT = 7790;
    static final int PLAYER = 1;
    static final int MOB = 2;

    private static final float EYE = 1.62f;
    private static final float CROUCH_EYE = 1.05f;
    private static final float SHOT_EVERY = 0.18f;
    private static final float DAMAGE = 10.0f;
    private static final float RESPAWN = 3.0f;

    private final World world;
    private final Scene scene;
    private final Camera camera;
    private final Tree hunter;
    private final Vertex start;
    private final Material friend = Material.matt(0.2f, 0.45f, 0.9f);
    private final Material enemy = Material.matt(0.8f, 0.15f, 0.12f);
    private final Mesh playerShape = Mesh.capsule(1.6f, 0.35f, 12, 6);
    private final Mesh mobShape = Mesh.capsule(1.4f, 0.35f, 12, 6);
    private final Map<Integer, Node> shown = new HashMap<>();
    private final Map<Integer, Mob> mobs = new HashMap<>();
    private final List<String> news = new ArrayList<>();
    private final Command command = new Command();

    private NetServer server;
    private NetClient client;
    private int wave;
    private int seenWave;
    private float flash;

    Online(World world, Scene scene, Camera camera, Tree hunter, Vertex start) {
        this.world = world;
        this.scene = scene;
        this.camera = camera;
        this.hunter = hunter;
        this.start = start;
    }

    boolean host(String name) {
        UdpTransport port = UdpTransport.open(PORT);

        if (port == null) {
            return false;
        }

        WorldSolids solids = new WorldSolids(world);
        server = new NetServer(port).simulation(new Walker(solids)).solids(solids).events(this);
        server.playerKind = PLAYER;
        server.spawnX = start.x;
        server.spawnY = start.y;
        server.spawnZ = start.z;
        server.hitboxes.add(PLAYER, 0.4f, 1.8f).add(MOB, 0.4f, 1.6f);
        return join("127.0.0.1", name);
    }

    boolean join(String host, String name) {
        UdpTransport port = UdpTransport.open(0);

        if (port == null) {
            return false;
        }

        String address = host == null || host.isBlank() ? "127.0.0.1" : host.trim();
        int colon = address.lastIndexOf(':');
        int target = PORT;

        if (colon > 0) {
            try {
                target = Integer.parseInt(address.substring(colon + 1));
                address = address.substring(0, colon);
            } catch (NumberFormatException ignored) {
                target = PORT;
            }
        }

        client = new NetClient(port, new InetSocketAddress(address, target), name)
                .simulation(new Walker(new WorldSolids(world)));
        return true;
    }

    boolean hosting() {
        return server != null;
    }

    NetClient client() {
        return client;
    }

    int wave() {
        return seenWave;
    }

    float flash() {
        return flash;
    }

    List<String> news() {
        return news;
    }

    int players() {
        int count = 1;

        for (EntityState state : client.view()) {
            if (state.kind == PLAYER) {
                count++;
            }
        }
        return count;
    }

    void update(float dt, Command input) {
        if (server != null) {
            server.update(dt);
        }

        command.set(input);
        client.update(dt, command);
        flash = Math.max(flash - dt * 4.0f, 0.0f);

        String message;

        while ((message = client.takeMessage()) != null) {
            read(message);
        }

        show();
        follow();
    }

    void close() {
        if (client != null) {
            client.close();
        }
        if (server != null) {
            server.close();
        }

        for (Node node : shown.values()) {
            scene.remove(node);
        }
        for (Mob mob : mobs.values()) {
            world.remove(mob);
        }
        shown.clear();
        mobs.clear();
    }

    private void read(String message) {
        String[] part = message.split("\\|", 2);

        switch (part[0]) {
            case "treffer" -> flash = 1.0f;
            case "welle" -> seenWave = Integer.parseInt(part[1]);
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
                node = scene.add(state.kind == MOB ? mobShape : playerShape, state.kind == MOB ? enemy : friend);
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
            float eye = me.has(EntityState.CROUCHED) ? CROUCH_EYE : EYE;
            camera.position(me.x, me.y + eye, me.z);
        }
    }

    EntityState me() {
        return client.own();
    }

    @Override
    public void joined(NetServer s, NetPlayer player) {
        s.broadcast("da|" + player.name);
        s.send(player, "welle|" + wave);
    }

    @Override
    public void left(NetServer s, NetPlayer player, String reason) {
        s.broadcast("weg|" + player.name);
    }

    @Override
    public void cheat(NetServer s, NetPlayer player, String what, float score) {
        System.err.println("Verdacht bei " + player.name + ": " + what);
    }

    @Override
    public void command(NetServer s, NetPlayer player, Command c) {
        EntityState body = player.entity;

        if (body.has(EntityState.DEAD) || !c.has(Command.FIRE) || !s.ready(player, "schuss", SHOT_EVERY)) {
            return;
        }

        double yaw = Math.toRadians(c.yaw);
        double pitch = Math.toRadians(c.pitch);
        float eye = body.has(EntityState.CROUCHED) ? CROUCH_EYE : EYE;
        Shot shot = s.hitscan(player, body.x, body.y + eye, body.z,
                (float) (Math.cos(yaw) * Math.cos(pitch)), (float) Math.sin(pitch),
                (float) (Math.sin(yaw) * Math.cos(pitch)), 60.0f);

        if (!shot.hit()) {
            return;
        }

        Mob mob = mobs.get(shot.entity);

        if (mob != null) {
            mob.hurt(DAMAGE);
            s.send(player, "treffer");

            if (!mob.alive()) {
                s.broadcast("erledigt|" + player.name);
            }
        }
    }

    @Override
    public void tick(NetServer s, float dt) {
        if (mobs.isEmpty() && !s.players().isEmpty()) {
            wave++;
            s.broadcast("welle|" + wave);

            for (int i = 0; i < wave * 2 + s.players().size() - 1; i++) {
                float angle = i * 6.2832f / (wave * 2);
                spawnMob(s, (float) Math.cos(angle) * 12.0f, (float) Math.sin(angle) * 12.0f);
            }
        }

        for (Mob mob : mobs.values()) {
            EntityState target = nearest(s, mob.body.position);

            if (target != null) {
                mob.think(world, new Vertex(target.x, target.y, target.z), dt);
            }
        }

        world.update(dt);

        Iterator<Map.Entry<Integer, Mob>> all = mobs.entrySet().iterator();

        while (all.hasNext()) {
            Map.Entry<Integer, Mob> entry = all.next();
            Mob mob = entry.getValue();
            EntityState state = s.entity(entry.getKey());

            if (!mob.alive() || state == null) {
                world.remove(mob);
                s.remove(entry.getKey());
                all.remove();
                continue;
            }

            state.position(mob.body.position.x, mob.body.position.y, mob.body.position.z);
            state.vx = mob.body.velocity.x;
            state.vy = mob.body.velocity.y;
            state.vz = mob.body.velocity.z;
            state.yaw = mob.facing;
            state.health = (int) Math.ceil(mob.health);
        }

        for (NetPlayer player : s.players()) {
            EntityState body = player.entity;

            if (body.health <= 0 && !body.has(EntityState.DEAD)) {
                body.flags |= EntityState.DEAD;
                player.data = s.time() + RESPAWN;
                s.broadcast("gefallen|" + player.name);
            } else if (body.has(EntityState.DEAD) && player.data instanceof Double && s.time() >= (Double) player.data) {
                body.flags &= ~EntityState.DEAD;
                body.health = 100;
                body.position(start.x, start.y, start.z);
                body.vx = 0.0f;
                body.vy = 0.0f;
                body.vz = 0.0f;
                player.data = null;
            }
        }
    }

    private void spawnMob(NetServer s, float x, float z) {
        EntityState state = s.spawn(MOB);
        Mob mob = new Mob(x, 0.0f, z).name("Gegner");

        mob.speed = 1.5f + wave * 0.2f;
        mob.sightRange = 60.0f;
        mob.sightAngle = 360.0f;
        mob.brain(hunter);
        mob.onAttack((attacker, damage) -> {
            EntityState victim = nearest(s, attacker.body.position);

            if (victim != null) {
                victim.health = Math.max(0, victim.health - (int) damage);
            }
        });
        world.spawn(mob);
        mobs.put(state.id, mob);
        state.position(x, 0.0f, z);
        state.health = (int) mob.health;
    }

    private static EntityState nearest(NetServer s, Vertex from) {
        EntityState best = null;
        float closest = Float.MAX_VALUE;

        for (NetPlayer player : s.players()) {
            EntityState body = player.entity;

            if (body.has(EntityState.DEAD)) {
                continue;
            }

            float dx = body.x - from.x;
            float dz = body.z - from.z;
            float distance = dx * dx + dz * dz;

            if (distance < closest) {
                closest = distance;
                best = body;
            }
        }
        return best;
    }
}
