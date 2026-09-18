package com.example.game;

import java.util.List;

import com.example.math.Vertex;
import com.example.scene.Light;
import com.example.scene.Node;
import com.example.scene.Scene;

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

        for (Node node : staging.nodes()) {
            target.scene.nodes().add(node);
        }
        for (Light light : staging.lights()) {
            target.scene.lights().add(light);
        }
        for (Collider collider : stagingWorld.colliders()) {
            target.add(collider);
        }
        for (Emitter emitter : stagingWorld.emitters()) {
            target.add(emitter);
        }
        for (Item item : stagingWorld.items()) {
            target.add(item);
        }
        for (Vertex spawn : stagingWorld.spawns()) {
            target.addSpawn(spawn);
        }

        copySettings(target.scene);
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

    private void copySettings(Scene target) {
        target.sun = staging.sun;
        target.sunColor = staging.sunColor;

        target.skyHorizon = staging.skyHorizon;
        target.skyZenith = staging.skyZenith;
        target.skyGround = staging.skyGround;

        target.exposure = staging.exposure;
        target.bloomStrength = staging.bloomStrength;
        target.cascades = staging.cascades;
        target.pointShadows = staging.pointShadows;
        target.pointShadowsMoving = staging.pointShadowsMoving;
        target.reflection = staging.reflection;
        target.ssr = staging.ssr;
        target.atmosphere = staging.atmosphere;
        target.turbidity = staging.turbidity;
        target.probeBox = staging.probeBox;
        target.probeMin = staging.probeMin;
        target.probeMax = staging.probeMax;

        List<Vertex> probes = target.probes();

        probes.clear();
        probes.addAll(staging.probes());
    }
}
