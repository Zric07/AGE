package com.example.engine.scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import com.example.engine.jobs.Jobs;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.sky.Daylight;
import com.example.engine.sky.Weather;
import com.example.engine.terrain.Terrain;
import com.example.engine.terrain.Water;

public class Scene {
    private final List<Node> nodes = new ArrayList<>();
    private final List<Light> lights = new ArrayList<>();
    private final List<Animated> animated = new ArrayList<>();
    private final Jobs.Range animateSome = this::animateSome;
    private Animated[] running = new Animated[16];
    private float animateStep;
    private final List<Decal> decals = new ArrayList<>();
    private final List<Water> waters = new ArrayList<>();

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
    public Terrain terrain;

    public boolean atmosphere;
    public float time = 12.0f;
    public float dayLength;
    public float sunHeight = 60.0f;
    public float sunStrength = 3.2f;
    public float moonStrength = 0.15f;
    public float clouds = 0.35f;
    public float wetness;
    public float rain;
    public float overcast;
    public float lightning;
    public Weather weather;
    public boolean autoExposure;
    public float adaptBrighter = 3.0f;
    public float adaptDarker = 1.0f;
    public float saturation = 1.0f;
    public float contrast = 1.0f;
    public float warmth;
    public float tint;
    public String lut;
    public float motionBlur;
    public Vertex wind = new Vertex(3.0f, 0.0f, 1.0f);
    public float clock;

    public Vertex sunDirection = new Vertex(0, 1, 0);
    public Vertex moonDirection = new Vertex(0, -1, 0);
    public Vertex sunOutside = new Vertex(3.2f, 3.2f, 3.2f);
    public Vertex sunLight = new Vertex(3.2f, 3.2f, 3.2f);
    public Vertex fogSun = new Vertex();
    public Vertex cloudLight = new Vertex(0.5f, 0.5f, 0.5f);
    public float[] skyLight;
    private float daylightTime = Float.NaN;
    private float daylightOvercast = Float.NaN;
    public float dof;
    public float focus;

    public boolean probeBox;
    public Vertex probeMin = new Vertex(-20.0f, 0.0f, -20.0f);
    public Vertex probeMax = new Vertex(20.0f, 8.0f, 20.0f);
    public float reflection = 1.0f;

    public float fog;
    public Vertex fogColor;

    public List<Mesh> meshes() {
        Set<Mesh> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        List<Mesh> list = new ArrayList<>();

        for (Node node : nodes) {
            if (node.mesh != null && seen.add(node.mesh)) {
                list.add(node.mesh);
            }
        }
        return list;
    }

    public Node add(Mesh mesh, Material material) {
        Node node = new Node(mesh, material);
        nodes.add(node);
        return node;
    }

    public void clear() {
        for (Node node : nodes) {
            if (node.mesh != null && !node.mesh.shared) {
                node.mesh.destroy();
            }
        }

        for (Animated one : new ArrayList<>(animated)) {
            one.detach();
        }

        nodes.clear();
        lights.clear();
        decals.clear();
        waters.clear();
        terrain = null;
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
        clock += dt;

        if (weather != null) {
            weather.update(this, dt);
        }

        if (atmosphere) {
            if (dayLength > 0.0f) {
                time = (time + dt * 24.0f / dayLength) % 24.0f;
            }
            daylight();
        }

        int count = animated.size();

        if (running.length < count) {
            running = new Animated[count * 2];
        }

        for (int i = 0; i < count; i++) {
            running[i] = animated.get(i);
        }

        int together = 0;

        for (int i = 0; i < count; i++) {
            Animated one = running[i];

            if (one.parallel()) {
                running[together++] = one;
            } else {
                one.update(dt);
            }
        }

        animateStep = dt;
        Jobs.parallel(together, 2, animateSome);

        for (int i = 0; i < count; i++) {
            running[i] = null;
        }
    }

    private void animateSome(int from, int to) {
        for (int i = from; i < to; i++) {
            running[i].update(animateStep);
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

    public Water addWater(float height, float x1, float z1, float x2, float z2) {
        Water water = new Water(height, x1, z1, x2, z2);
        waters.add(water);
        return water;
    }

    public List<Water> waters() {
        return waters;
    }

    public Water waterAt(Vertex point) {
        for (Water water : waters) {
            if (water.below(point)) {
                return water;
            }
        }
        return null;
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
        atmosphere = from.atmosphere;
        time = from.time;
        dayLength = from.dayLength;
        sunHeight = from.sunHeight;
        sunStrength = from.sunStrength;
        moonStrength = from.moonStrength;
        clouds = from.clouds;
        wetness = from.wetness;
        rain = from.rain;
        overcast = from.overcast;
        lightning = from.lightning;
        weather = from.weather;
        autoExposure = from.autoExposure;
        adaptBrighter = from.adaptBrighter;
        adaptDarker = from.adaptDarker;
        saturation = from.saturation;
        contrast = from.contrast;
        warmth = from.warmth;
        tint = from.tint;
        lut = from.lut;
        motionBlur = from.motionBlur;
        wind = from.wind;
        sunDirection = from.sunDirection;
        moonDirection = from.moonDirection;
        sunOutside = from.sunOutside;
        sunLight = from.sunLight;
        fogSun = from.fogSun;
        cloudLight = from.cloudLight;
        skyLight = from.skyLight;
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

    public void daylight() {
        if (atmosphere && (!(Math.abs(time - daylightTime) < 1.0f / 120.0f)
                || !(Math.abs(overcast - daylightOvercast) < 0.01f))) {
            Daylight.apply(this);
            daylightTime = time;
            daylightOvercast = overcast;
        }
    }

    public Scene time(float hours) {
        atmosphere = true;
        time = ((hours % 24.0f) + 24.0f) % 24.0f;
        daylightTime = Float.NaN;
        daylight();
        return this;
    }

    public void sun(float x, float y, float z) {
        sun = new Vertex(x, y, z);
        atmosphere = false;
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

