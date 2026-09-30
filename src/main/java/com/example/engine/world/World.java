package com.example.engine.world;

import com.example.engine.addon.Addon;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.audio.ReverbZone;
import com.example.engine.audio.SoundSpot;
import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;
import com.example.engine.math.Rotation;
import com.example.engine.model.Ground;
import com.example.engine.nav.NavConfig;
import com.example.engine.nav.NavInput;
import com.example.engine.nav.NavMesh;
import com.example.engine.physics.Part;
import com.example.engine.physics.PhysicsHit;
import com.example.engine.physics.Ragdoll;
import com.example.engine.physics.RigidBody;
import com.example.engine.physics.Shape;
import com.example.engine.physics.Vehicle;
import com.example.engine.scene.Scene;

public class World {
    public final Scene scene;
    public final Physics physics = new Physics();

    private final List<Collider> colliders = new ArrayList<>();
    private final List<Vehicle> vehicles = new ArrayList<>();
    private final List<Ragdoll> ragdolls = new ArrayList<>();
    private final List<Mob> mobs = new ArrayList<>();
    private final List<Emitter> emitters = new ArrayList<>();
    private final List<Addon> addons = new ArrayList<>();
    private final List<Cloth> cloths = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final List<Vertex> spawns = new ArrayList<>();
    private final List<SoundSpot> sounds = new ArrayList<>();
    private final List<ReverbZone> reverbs = new ArrayList<>();
    public ReverbZone acoustics;

    private Player player;
    private PathFinder pathFinder;
    private NavMesh navMesh;
    private Streaming streaming;

    public World(Scene scene) {
        this.scene = scene;
    }

    public void clear() {
        if (streaming != null) {
            streaming.stop(this);
            streaming = null;
        }
        scene.clear();
        colliders.clear();
        vehicles.clear();
        ragdolls.clear();
        physics.clear();
        mobs.clear();
        emitters.clear();
        addons.clear();
        cloths.clear();
        items.clear();
        spawns.clear();
        sounds.clear();
        reverbs.clear();
        acoustics = null;
        player = null;
        pathFinder = null;
        navMesh = null;
    }

    public Streaming streaming() {
        return streaming;
    }

    public void streaming(Streaming streaming) {
        this.streaming = streaming;
    }

    public void stream(Vertex eye) {
        if (streaming != null) {
            streaming.update(this, eye);
        }
    }

    public SoundSpot add(SoundSpot spot) {
        sounds.add(spot);
        return spot;
    }

    public ReverbZone add(ReverbZone zone) {
        reverbs.add(zone);
        return zone;
    }

    public List<SoundSpot> sounds() {
        return sounds;
    }

    public List<ReverbZone> reverbs() {
        return reverbs;
    }

    public Collider add(Collider collider) {
        colliders.add(collider);
        return collider;
    }

    public Collider ground(float halfWidth) {
        return add(Collider.box(new Vertex(0, -0.5f, 0),
                new Vertex(halfWidth, 0.5f, halfWidth)));
    }

    public Cloth add(Cloth cloth) {
        cloths.add(cloth);
        return cloth;
    }

    public void remove(Cloth cloth) {
        cloths.remove(cloth);
        scene.remove(cloth.node);
    }

    public List<Cloth> cloths() {
        return cloths;
    }

    public Emitter add(Emitter emitter) {
        emitters.add(emitter);
        return emitter;
    }

    public List<Emitter> emitters() {
        return emitters;
    }

    public Addon add(Addon addon) {
        addons.add(addon);
        return addon;
    }

    public List<Addon> addons() {
        return addons;
    }

    public World addSpawn(Vertex where) {
        spawns.add(where);
        return this;
    }

    public List<Vertex> spawns() {
        return spawns;
    }

    public Vertex spawn(int index, Vertex fallback) {
        if (spawns.isEmpty()) {
            return fallback;
        }
        return spawns.get(Math.floorMod(index, spawns.size()));
    }

    public Item add(Item item) {
        if (!items.contains(item)) {
            items.add(item);
        }

        if (item.node != null && !scene.nodes().contains(item.node)) {
            scene.nodes().add(item.node);
        }

        return item;
    }

    public List<Item> items() {
        return items;
    }

    public Item item(String name) {
        for (Item item : items) {
            if (item.name.equals(name)) {
                return item;
            }
        }
        return null;
    }

    public boolean remove(Item item) {
        if (item.node != null) {
            scene.remove(item.node);
        }
        return items.remove(item);
    }

    public Item look(Vertex origin, Vertex direction) {
        Vertex ray = direction.normalize();
        Item nearest = null;
        float shortest = Float.MAX_VALUE;

        for (Item item : items) {
            if (!item.usable()) {
                continue;
            }

            float distance = Ray.against(item.shape(), origin, ray, item.range);

            if (distance >= 0.0f && distance < shortest) {
                shortest = distance;
                nearest = item;
            }
        }

        return nearest;
    }

    public List<Item> itemsAround(Vertex point, float distance) {
        List<Item> found = new ArrayList<>();

        for (Item item : items) {
            if (item.active && item.position.subtract(point).length() <= distance) {
                found.add(item);
            }
        }

        return found;
    }

    public void remove(Mob mob) {
        mobs.remove(mob);

        if (mob.node != null) {
            scene.remove(mob.node);
            mob.node = null;
        }
        if (mob.actor != null) {
            mob.actor.detach();
            mob.actor = null;
        }
    }

    public List<Mob> mobs() {
        return mobs;
    }

    public Mob spawn(Mob mob) {
        mobs.add(mob);
        return mob;
    }

    public Player player(Player player) {
        this.player = player;
        return player;
    }

    public PathFinder pathFinder() {
        return pathFinder;
    }

    public PathFinder bakePath(float halfExtent, float cellSize, float height) {
        pathFinder = new PathFinder(halfExtent, cellSize);
        pathFinder.bake(colliders, height);
        return pathFinder;
    }

    public NavMesh navMesh() {
        return navMesh;
    }

    public void navMesh(NavMesh mesh) {
        navMesh = mesh;
    }

    public NavMesh bakeNav(float halfExtent) {
        return bakeNav(NavConfig.around(new Vertex(), halfExtent));
    }

    public NavMesh bakeNav(NavConfig config) {
        navMesh = NavMesh.bake(navInput(config), config);
        return navMesh;
    }

    public NavInput navInput(NavConfig config) {
        NavInput input = new NavInput();

        for (Collider collider : colliders) {
            if (!collider.solid || collider.trigger) {
                continue;
            }
            if (collider.shape == Collider.Shape.SPHERE) {
                input.sphere(collider.center, collider.radius);
            } else {
                input.box(collider.center, collider.halfSize, null);
            }
        }

        for (RigidBody body : physics.dynamics.bodies()) {
            if (body.type == RigidBody.Type.DYNAMIC || body.group == RigidBody.CHARACTER
                    || body.owner instanceof Collider) {
                continue;
            }
            for (Part part : body.parts()) {
                addPart(input, body, part);
            }
        }

        if (scene != null && scene.terrain != null) {
            input.terrain(scene.terrain.map, config);
        }
        return input;
    }

    private static void addPart(NavInput input, RigidBody body, Part part) {
        Vertex centre = body.position.add(body.rotation.rotate(part.offset));
        Rotation turn = body.rotation.times(part.turn);
        Shape shape = part.shape;

        switch (shape.kind) {
            case BOX:
                input.box(centre, shape.half, turn);
                break;
            case SPHERE:
                input.sphere(centre, shape.radius);
                break;
            case CAPSULE:
                input.capsule(centre, shape.radius, shape.halfHeight, turn);
                break;
            case MESH:
                float[] t = shape.mesh.corners();

                for (int o = 0; o + 8 < t.length; o += 9) {
                    Vertex a = centre.add(turn.rotate(new Vertex(t[o], t[o + 1], t[o + 2])));
                    Vertex b = centre.add(turn.rotate(new Vertex(t[o + 3], t[o + 4], t[o + 5])));
                    Vertex c = centre.add(turn.rotate(new Vertex(t[o + 6], t[o + 7], t[o + 8])));
                    input.triangle(a.x, a.y, a.z, b.x, b.y, b.z, c.x, c.y, c.z);
                }
                break;
            default:
                break;
        }
    }

    public List<Collider> colliders() {
        return colliders;
    }

    public RigidBody add(RigidBody body) {
        return physics.dynamics.add(body);
    }

    public Vehicle add(Vehicle vehicle) {
        if (!vehicles.contains(vehicle)) {
            vehicles.add(vehicle);
        }
        physics.dynamics.add(vehicle);
        return vehicle;
    }

    public Ragdoll add(Ragdoll ragdoll) {
        if (!ragdolls.contains(ragdoll)) {
            ragdolls.add(ragdoll);
        }
        physics.dynamics.add(ragdoll);
        return ragdoll;
    }

    public List<Vehicle> vehicles() {
        return vehicles;
    }

    public Vehicle vehicle() {
        return vehicles.isEmpty() ? null : vehicles.get(0);
    }

    public List<Ragdoll> ragdolls() {
        return ragdolls;
    }

    public void remove(RigidBody body) {
        physics.dynamics.remove(body);
    }

    public List<RigidBody> bodies() {
        return physics.dynamics.bodies();
    }

    public void update(float dt) {
        if (scene != null) {
            physics.terrain = scene.terrain;
            physics.waters = scene.waters();
        }

        physics.prepare(colliders, dt);

        if (player != null) {
            player.update(this, dt);
        }

        for (Mob mob : mobs) {
            mob.update(this, dt);
        }

        physics.dynamics.update(dt);
        physics.dynamics.show(1.0f);
        physics.finish();

        for (Item item : items) {
            item.follow();
        }

        for (int i = 0; i < addons.size(); i++) {
            addons.get(i).update(dt);
        }

        if (!cloths.isEmpty()) {
            Vertex air = scene != null ? scene.wind : new Vertex();
            float fall = physics.gravity;
            Jobs.parallel(cloths.size(), 1, (from, to) -> {
                for (int i = from; i < to; i++) {
                    cloths.get(i).step(dt, air, fall);
                }
            });

            for (Cloth cloth : cloths) {
                cloth.show();
            }
        }
    }

    public Hit raycast(Vertex origin, Vertex direction, float maxDistance) {
        Vertex ray = direction.normalize();
        Hit nearest = new Hit();

        if (scene != null && scene.terrain != null) {
            float distance = scene.terrain.map.raycast(origin, ray, maxDistance);

            if (distance >= 0.0f) {
                nearest.hit = true;
                nearest.distance = distance;
                nearest.point = origin.add(ray.mul(distance));
            }
        }

        for (Collider collider : colliders) {
            if (collider.trigger) {
                continue;
            }

            float distance = Ray.against(collider, origin, ray, maxDistance);

            if (distance >= 0.0f && (!nearest.hit || distance < nearest.distance)) {
                nearest.hit = true;
                nearest.distance = distance;
                nearest.point = origin.add(ray.mul(distance));
                nearest.collider = collider;
            }
        }

        PhysicsHit solid = physics.dynamics.raycast(origin, ray, nearest.hit ? nearest.distance : maxDistance);

        if (solid.hit && !(solid.body.owner instanceof Collider) && solid.body.shape().kind != Shape.Kind.TERRAIN) {
            nearest.hit = true;
            nearest.distance = solid.distance;
            nearest.point = solid.point.copy();
            nearest.normal = solid.normal.copy();
            nearest.collider = null;
            nearest.body = solid.body;
        }

        return nearest;
    }

    public float groundBelow(float x, float y, float z) {
        Hit hit = raycast(new Vertex(x, y, z), new Vertex(0, -1, 0), 4.0f);
        return hit.hit ? hit.point.y : Float.NaN;
    }

    public Ground ground() {
        return this::groundBelow;
    }

    public List<Collider> triggersAt(Vertex point, float radius) {
        List<Collider> found = new ArrayList<>();

        for (Collider collider : colliders) {
            if (collider.trigger && collider.contains(point, radius)) {
                found.add(collider);
            }
        }

        return found;
    }
}
