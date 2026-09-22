package com.example.engine.scene;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;

public class Scene {
    private final List<Node> nodes = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();
    private final List<Animated> animated = new ArrayList<>();
    private final List<Decal> decals = new ArrayList<>();

    public Vertex sun = new Vertex(-0.45f, -0.75f, -0.40f);
    public Vertex sunColor = new Vertex(3.00f, 2.85f, 2.60f);
    public boolean moon;
    private final List<Vertex> probes = new ArrayList<>();

    public Vertex skyHorizon = new Vertex(0.62f, 0.71f, 0.83f);
    public Vertex skyZenith = new Vertex(0.24f, 0.42f, 0.72f);
    public Vertex skyGround = new Vertex(0.36f, 0.34f, 0.31f);

    public float exposure = 1.0f;
    public float bloomStrength = 0.08f;
    public int cascades = 3;
    public int pointShadows = 4;
    public float volumetric = 1.0f;
    public float view = 100.0f;
    public float dof;
    public float focus;

    public boolean probeBox;
    public Vertex probeMin = new Vertex(-20.0f, 0.0f, -20.0f);
    public Vertex probeMax = new Vertex(20.0f, 8.0f, 20.0f);
    public float reflection = 1.0f;

    public float fog;
    public Vertex fogColor;

    public Node add(Mesh mesh, Material material) {
        Node node = new Node(mesh, material);
        nodes.add(node);
        return node;
    }

    public void clear() {
        for (Node node : nodes) {
            if (node.mesh != null) {
                node.mesh.destroy();
            }
        }

        for (Animated one : new ArrayList<>(animated)) {
            one.detach();
        }

        nodes.clear();
        lights.clear();
        decals.clear();
        animated.clear();
        probes.clear();
    }

    public void remove(Node node) {
        nodes.remove(node);
    }

    public List<Node> nodes() {
        return nodes;
    }

    public void animate(float dt) {
        for (Animated one : new ArrayList<>(animated)) {
            one.update(dt);
        }
    }

    public List<Animated> animated() {
        return animated;
    }

    public Animated findAnimated(String name) {
        for (Animated one : animated) {
            if (one.name().equals(name)) {
                return one;
            }
        }
        return null;
    }

    public Node find(String name) {
        for (Node node : nodes) {
            if (node.name.equals(name)) {
                return node;
            }
        }
        return null;
    }

    public Light addLight(float x, float y, float z, float r, float g, float b, float range) {
        Light light = new Light(new Vertex(x, y, z), new Vertex(r, g, b), range);
        lights.add(light);
        return light;
    }

    public Light addSpot(float x, float y, float z, float dx, float dy, float dz,
                         float r, float g, float b, float range, float angle) {
        Light light = addLight(x, y, z, r, g, b, range);
        light.spot(dx, dy, dz, angle);
        return light;
    }

    public Decal addDecal(String image) {
        Decal decal = new Decal(image);
        decals.add(decal);
        return decal;
    }

    public void removeDecal(Decal decal) {
        decals.remove(decal);
    }

    public List<Decal> decals() {
        return decals;
    }

    public void removeLight(Light light) {
        lights.remove(light);
    }

    public List<Light> lights() {
        return lights;
    }

    public List<Vertex> probes() {
        if (probes.isEmpty()) {
            probes.add(new Vertex(0.0f, 1.0f, 0.0f));
        }
        return probes;
    }

    public Scene addProbe(float x, float y, float z) {
        probes.add(new Vertex(x, y, z));
        return this;
    }

    public Scene probeBox(Vertex min, Vertex max) {
        probeMin = min;
        probeMax = max;
        probeBox = true;
        return this;
    }

    public void copySettings(Scene from) {
        sun = from.sun;
        sunColor = from.sunColor;
        moon = from.moon;
        sky(from.skyHorizon, from.skyZenith, from.skyGround);

        exposure = from.exposure;
        bloomStrength = from.bloomStrength;
        cascades = from.cascades;
        pointShadows = from.pointShadows;
        volumetric = from.volumetric;
        view = from.view;
        dof = from.dof;
        focus = from.focus;
        reflection = from.reflection;
        fog = from.fog;
        fogColor = from.fogColor;
        probeBox = from.probeBox;
        probeMin = from.probeMin;
        probeMax = from.probeMax;
    }

    public void sun(float x, float y, float z) {
        sun = new Vertex(x, y, z);
    }

    public void sun(float x, float y, float z, float strength) {
        sun(x, y, z);
        sunColor = new Vertex(strength, strength * 0.95f, strength * 0.87f);
        moon = false;
    }

    public void moon(float x, float y, float z, float strength) {
        sun(x, y, z);
        sunColor = new Vertex(strength * 0.72f, strength * 0.84f, strength);
        moon = true;
    }

    public Vertex fogColor() {
        return fogColor != null ? fogColor : skyHorizon;
    }

    public void sky(Vertex horizon, Vertex zenith, Vertex ground) {
        skyHorizon = horizon;
        skyZenith = zenith;
        skyGround = ground;
    }
}

