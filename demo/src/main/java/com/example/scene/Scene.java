package com.example.scene;

import java.util.ArrayList;
import java.util.List;

import com.example.math.Vertex;
import com.example.mesh.Mesh;

public class Scene {
    private final List<Node> nodes = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();

    public Vertex sun = new Vertex(-0.45f, -0.75f, -0.40f);
    public Vertex sunColor = new Vertex(3.00f, 2.85f, 2.60f);
    public Vertex probe = new Vertex(0.0f, 1.0f, 0.0f);
    private final List<Vertex> probes = new ArrayList<>();

    public Vertex skyHorizon = new Vertex(0.62f, 0.71f, 0.83f);
    public Vertex skyZenith = new Vertex(0.24f, 0.42f, 0.72f);
    public Vertex skyGround = new Vertex(0.36f, 0.34f, 0.31f);

    public float exposure = 1.0f;
    public float bloomStrength = 0.08f;
    public int cascades = 3;
    public int pointShadows = 1;
    public boolean pointShadowsMoving;

    public boolean probeBox;
    public Vertex probeMin = new Vertex(-20.0f, 0.0f, -20.0f);
    public Vertex probeMax = new Vertex(20.0f, 8.0f, 20.0f);
    public float reflection = 1.0f;
    public float ssr = 0.75f;

    public float atmosphere = 1.0f;
    public float turbidity = 2.2f;

    public boolean autoExposure = false;
    public float exposureKey = 0.28f;

    public float focusDistance = 5.0f;
    public float focusRange = 6.0f;
    public float bokeh = 0.0f;

    public Node add(Mesh mesh, Material material) {
        Node node = new Node(mesh, material);
        nodes.add(node);
        return node;
    }

    public void clear() {
        for (Node node : nodes) {
            node.material.destroy();
        }

        nodes.clear();
        lights.clear();
        probes.clear();
    }

    public void remove(Node node) {
        nodes.remove(node);
    }

    public List<Node> nodes() {
        return nodes;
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

    public List<Light> lights() {
        return lights;
    }

    public List<Vertex> probes() {
        if (probes.isEmpty()) {
            probes.add(probe);
        }
        return probes;
    }

    public Scene addProbe(float x, float y, float z) {
        probes().add(new Vertex(x, y, z));
        return this;
    }

    public Scene probeBox(Vertex min, Vertex max) {
        probeMin = min;
        probeMax = max;
        probeBox = true;
        return this;
    }

    public void sun(float x, float y, float z) {
        sun = new Vertex(x, y, z);
    }

    public void sky(Vertex horizon, Vertex zenith, Vertex ground) {
        skyHorizon = horizon;
        skyZenith = zenith;
        skyGround = ground;
    }
}

