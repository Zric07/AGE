package com.example.engine.world;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.physics.Joint;
import com.example.engine.physics.Ragdoll;
import com.example.engine.physics.RigidBody;
import com.example.engine.physics.Shape;
import com.example.engine.physics.Vehicle;
import com.example.engine.scene.Scene;

public class WorldLoader {
    private final Scene staging = new Scene();
    private final World stagingWorld = new World(staging);
    private final WorldFile file = new WorldFile();

    private Thread thread;
    private volatile boolean ready;
    private volatile String error;
    private String name = "";

    public void begin(String name) {
        if (thread != null) {
            return;
        }

        this.name = name;
        this.ready = false;
        this.error = null;

        thread = new Thread(() -> {
            try {
                file.load(stagingWorld, name);
            } catch (Throwable failure) {
                error = String.valueOf(failure.getMessage());
            } finally {
                ready = true;
            }
        }, "Weltladen");

        thread.setDaemon(true);
        thread.start();
    }

    public boolean loading() {
        return thread != null && !ready;
    }

    public boolean ready() {
        return thread != null && ready;
    }

    public String name() {
        return name;
    }

    public String error() {
        return error;
    }

    public Vertex playerStart() {
        return file.playerStart();
    }

    public boolean finish(World target) {
        if (!ready()) {
            return false;
        }

        thread = null;
        ready = false;

        if (error != null) {
            return false;
        }

        target.clear();

        target.scene.nodes().addAll(staging.nodes());
        target.scene.lights().addAll(staging.lights());
        target.colliders().addAll(stagingWorld.colliders());
        target.emitters().addAll(stagingWorld.emitters());
        target.addons().addAll(stagingWorld.addons());
        target.items().addAll(stagingWorld.items());
        target.spawns().addAll(stagingWorld.spawns());
        target.sounds().addAll(stagingWorld.sounds());
        target.reverbs().addAll(stagingWorld.reverbs());
        target.acoustics = stagingWorld.acoustics;

        target.scene.copySettings(staging);
        target.scene.terrain = staging.terrain;
        target.scene.waters().addAll(staging.waters());
        target.scene.decals().addAll(staging.decals());
        target.streaming(stagingWorld.streaming());
        stagingWorld.streaming(null);
        for (Vertex probe : staging.probes()) {
            target.scene.addProbe(probe.x, probe.y, probe.z);
        }
        target.physics.gravity = stagingWorld.physics.gravity;

        List<Joint> joints = new ArrayList<>(stagingWorld.physics.dynamics.joints());

        for (RigidBody body : new ArrayList<>(stagingWorld.bodies())) {
            if (!(body.owner instanceof Collider) && body.shape() != null && body.shape().kind != Shape.Kind.TERRAIN) {
                stagingWorld.remove(body);
                target.add(body);
            }
        }
        for (Joint joint : joints) {
            target.physics.dynamics.add(joint);
        }
        for (Vehicle vehicle : stagingWorld.vehicles()) {
            target.add(vehicle);
        }
        for (Ragdoll ragdoll : stagingWorld.ragdolls()) {
            target.add(ragdoll);
        }
        stagingWorld.vehicles().clear();
        stagingWorld.ragdolls().clear();
        stagingWorld.physics.clear();

        staging.nodes().clear();
        staging.lights().clear();
        staging.decals().clear();
        staging.waters().clear();
        staging.terrain = null;
        staging.probes().clear();
        stagingWorld.colliders().clear();
        stagingWorld.emitters().clear();
        stagingWorld.addons().clear();
        stagingWorld.items().clear();
        stagingWorld.spawns().clear();
        stagingWorld.sounds().clear();
        stagingWorld.reverbs().clear();
        stagingWorld.acoustics = null;

        return true;
    }
}
