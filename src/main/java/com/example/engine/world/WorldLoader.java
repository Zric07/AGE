package com.example.engine.world;

import com.example.engine.math.Vertex;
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
        target.items().addAll(stagingWorld.items());
        target.spawns().addAll(stagingWorld.spawns());

        target.scene.copySettings(staging);
        for (Vertex probe : staging.probes()) {
            target.scene.addProbe(probe.x, probe.y, probe.z);
        }
        target.physics.gravity = stagingWorld.physics.gravity;

        staging.nodes().clear();
        staging.lights().clear();
        staging.probes().clear();
        stagingWorld.colliders().clear();
        stagingWorld.emitters().clear();
        stagingWorld.items().clear();
        stagingWorld.spawns().clear();

        return true;
    }
}
