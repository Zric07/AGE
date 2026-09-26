package com.example.engine.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.scene.Material;
import com.example.engine.scene.Scene;

public class Model {
    static final class Joint {
        String name;
        int parent = -1;
        float[] t = { 0, 0, 0 };
        float[] r = { 0, 0, 0, 1 };
        float[] s = { 1, 1, 1 };
    }

    static final class Part {
        Mesh mesh;
        Material material;
        int node;
        int skin = -1;
        int morphs = -1;
    }

    static final class SkinData {
        int[] joints;
        float[] inverseBind;
    }

    static final class Channel {
        int node;
        int path;
        int interpolation;
        float[] times;
        float[] values;
    }

    static final class Motion {
        final String name;
        final List<Channel> channels = new ArrayList<>();
        float duration;

        Motion(String name) {
            this.name = name;
        }
    }

    static final int TRANSLATION = 0;
    static final int ROTATION = 1;
    static final int SCALE = 2;
    static final int WEIGHTS = 3;

    static final int LINEAR = 0;
    static final int STEP = 1;
    static final int CUBIC = 2;

    private static final Map<String, Model> LOADED = new ConcurrentHashMap<>();

    public final String source;

    final List<Joint> nodes = new ArrayList<>();
    final List<Part> parts = new ArrayList<>();
    final List<SkinData> skins = new ArrayList<>();
    final Map<String, Motion> motions = new LinkedHashMap<>();
    final List<String[]> morphNames = new ArrayList<>();
    final List<float[]> morphDefaults = new ArrayList<>();
    int[] order = new int[0];

    Vertex low = new Vertex();
    Vertex high = new Vertex();

    Model(String source) {
        this.source = source;
    }

    public static Model load(String resource) {
        return LOADED.computeIfAbsent(resource,
                name -> name.toLowerCase(java.util.Locale.ROOT).endsWith(".fbx") ? Fbx.read(name) : Gltf.read(name));
    }

    public static void forget(String resource) {
        LOADED.remove(resource);
    }

    public int adopt(Model source) {
        return Retarget.copy(source, this);
    }

    public int adopt(Model source, java.util.Map<String, String> names) {
        return Retarget.copy(source, this, names);
    }

    public List<String> bones() {
        List<String> list = new ArrayList<>();

        for (Joint joint : nodes) {
            list.add(joint.name);
        }
        return list;
    }

    public List<String> shapes() {
        List<String> list = new ArrayList<>();

        for (String[] names : morphNames) {
            for (String name : names) {
                list.add(name);
            }
        }
        return list;
    }

    public Actor spawn(Scene scene) {
        return new Actor(this, scene);
    }

    public List<String> animations() {
        return new ArrayList<>(motions.keySet());
    }

    public float duration(String animation) {
        Motion motion = motions.get(animation);
        return motion == null ? 0.0f : motion.duration;
    }

    public Vertex size() {
        return high.subtract(low);
    }

    public Vertex bottom() {
        return new Vertex((low.x + high.x) * 0.5f, low.y, (low.z + high.z) * 0.5f);
    }

    public int parts() {
        return parts.size();
    }

    public int joints() {
        return nodes.size();
    }

    public List<Material> materials() {
        List<Material> list = new ArrayList<>();

        for (Part part : parts) {
            if (!list.contains(part.material)) {
                list.add(part.material);
            }
        }
        return list;
    }

    int node(String name) {
        for (int i = 0; i < nodes.size(); i++) {
            if (name.equals(nodes.get(i).name)) {
                return i;
            }
        }
        return -1;
    }
}
