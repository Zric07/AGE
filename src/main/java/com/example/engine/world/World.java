package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.audio.ReverbZone;
import com.example.engine.audio.SoundSpot;
import com.example.engine.math.Vertex;
import com.example.engine.scene.Scene;

public class World {
    public final Scene scene;
    public final Physics physics = new Physics();

    private final List<Collider> colliders = new ArrayList<>();
    private final List<Mob> mobs = new ArrayList<>();
    private final List<Emitter> emitters = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    private final List<Vertex> spawns = new ArrayList<>();
    private final List<SoundSpot> sounds = new ArrayList<>();
    private final List<ReverbZone> reverbs = new ArrayList<>();
    public ReverbZone acoustics;

    private Player player;
    private PathFinder pathFinder;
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
        mobs.clear();
        emitters.clear();
        items.clear();
        spawns.clear();
        sounds.clear();
        reverbs.clear();
        acoustics = null;
        player = null;
        pathFinder = null;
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

    public Emitter add(Emitter emitter) {
        emitters.add(emitter);
        return emitter;
    }

    public List<Emitter> emitters() {
        return emitters;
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

    public List<Collider> colliders() {
        return colliders;
    }

    public void update(float dt) {
        if (scene != null) {
            physics.terrain = scene.terrain;
            physics.waters = scene.waters();
        }

        if (player != null) {
            player.update(this, dt);
        }

        for (Mob mob : mobs) {
            mob.update(this, dt);
        }

        for (Item item : items) {
            item.follow();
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

        return nearest;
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
