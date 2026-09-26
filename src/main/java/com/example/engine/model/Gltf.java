package com.example.engine.model;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.example.engine.assets.Resources;
import com.example.engine.math.Quat;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.Bitmap;
import com.example.engine.scene.Material;

final class Gltf {
    private static final int MAGIC = 0x46546C67;
    private static final int JSON_CHUNK = 0x4E4F534A;
    private static final int BIN_CHUNK = 0x004E4942;

    private final String resource;
    private final String folder;
    private Map<String, Object> root;
    private final List<ByteBuffer> buffers = new ArrayList<>();
    private final Map<Integer, Material> materials = new HashMap<>();
    private final Map<String, Mesh> meshes = new HashMap<>();
    private ByteBuffer binary;

    private Gltf(String resource) {
        this.resource = resource;
        int slash = resource.lastIndexOf('/');
        this.folder = slash < 0 ? "" : resource.substring(0, slash + 1);
    }

    static Model read(String resource) {
        try {
            return new Gltf(resource).load();
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("Modell nicht ladbar: " + resource + " (" + failure.getMessage() + ")", failure);
        }
    }

    private Model load() throws IOException {
        byte[] file = bytes(resource);
        ByteBuffer data = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);

        if (file.length >= 12 && data.getInt(0) == MAGIC) {
            readGlb(data);
        } else {
            root = Json.object(Json.parse(new String(file, StandardCharsets.UTF_8)));
        }

        String version = Json.string(Json.object(root, "asset"), "version", "");

        if (!version.startsWith("2")) {
            throw new IOException("nur glTF 2.0 wird unterstuetzt, nicht " + version);
        }

        for (Object buffer : Json.list(root, "buffers")) {
            buffers.add(buffer(Json.object(buffer)));
        }

        Model model = new Model(resource);

        readNodes(model);
        readSkins(model);
        readParts(model);
        readMotions(model);
        measure(model);
        return model;
    }

    private void readGlb(ByteBuffer data) throws IOException {
        int length = data.getInt(8);
        int at = 12;

        while (at + 8 <= length) {
            int size = data.getInt(at);
            int type = data.getInt(at + 4);
            byte[] chunk = new byte[size];

            data.position(at + 8);
            data.get(chunk);

            if (type == JSON_CHUNK) {
                root = Json.object(Json.parse(new String(chunk, StandardCharsets.UTF_8)));
            } else if (type == BIN_CHUNK && binary == null) {
                binary = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN);
            }
            at += 8 + size;
        }

        if (root == null) {
            throw new IOException("GLB ohne JSON-Teil");
        }
    }

    private ByteBuffer buffer(Map<String, Object> buffer) throws IOException {
        String uri = Json.string(buffer, "uri", null);

        if (uri == null) {
            if (binary == null) {
                throw new IOException("Puffer ohne Daten");
            }
            return binary;
        }
        return ByteBuffer.wrap(uriBytes(uri)).order(ByteOrder.LITTLE_ENDIAN);
    }

    private byte[] uriBytes(String uri) throws IOException {
        if (uri.startsWith("data:")) {
            int comma = uri.indexOf(',');
            return Base64.getDecoder().decode(uri.substring(comma + 1));
        }
        return bytes(folder + URLDecoder.decode(uri, StandardCharsets.UTF_8));
    }

    private static byte[] bytes(String resource) throws IOException {
        try (InputStream in = Resources.open(resource)) {
            if (in == null) {
                throw new IOException("nicht gefunden: " + resource);
            }
            return in.readAllBytes();
        }
    }

    private void readNodes(Model model) {
        List<Object> nodes = Json.list(root, "nodes");

        for (int i = 0; i < nodes.size(); i++) {
            Map<String, Object> node = Json.object(nodes.get(i));
            Model.Joint joint = new Model.Joint();

            joint.name = Json.string(node, "name", "knoten" + i);

            float[] matrix = Json.numbers(node, "matrix", null);

            if (matrix != null && matrix.length == 16) {
                split(matrix, joint);
            } else {
                joint.t = Json.numbers(node, "translation", joint.t);
                joint.r = Json.numbers(node, "rotation", joint.r);
                joint.s = Json.numbers(node, "scale", joint.s);
            }

            model.nodes.add(joint);
        }

        for (int i = 0; i < nodes.size(); i++) {
            for (Object child : Json.list(Json.object(nodes.get(i)), "children")) {
                model.nodes.get(((Number) child).intValue()).parent = i;
            }
        }

        model.order = order(model);
    }

    static int[] order(Model model) {
        int count = model.nodes.size();
        int[] order = new int[count];
        boolean[] placed = new boolean[count];
        int filled = 0;

        while (filled < count) {
            int before = filled;

            for (int i = 0; i < count; i++) {
                int parent = model.nodes.get(i).parent;

                if (!placed[i] && (parent < 0 || placed[parent])) {
                    placed[i] = true;
                    order[filled++] = i;
                }
            }

            if (filled == before) {
                throw new IllegalArgumentException("Knoten bilden einen Kreis");
            }
        }
        return order;
    }

    static void split(float[] m, Model.Joint joint) {
        float sx = length(m[0], m[1], m[2]);
        float sy = length(m[4], m[5], m[6]);
        float sz = length(m[8], m[9], m[10]);

        joint.t = new float[] { m[12], m[13], m[14] };
        joint.s = new float[] { sx, sy, sz };

        float r00 = m[0] / sx, r10 = m[1] / sx, r20 = m[2] / sx;
        float r01 = m[4] / sy, r11 = m[5] / sy, r21 = m[6] / sy;
        float r02 = m[8] / sz, r12 = m[9] / sz, r22 = m[10] / sz;
        float trace = r00 + r11 + r22;
        float[] q = new float[4];

        if (trace > 0) {
            float s = (float) Math.sqrt(trace + 1.0) * 2;
            q[3] = 0.25f * s;
            q[0] = (r21 - r12) / s;
            q[1] = (r02 - r20) / s;
            q[2] = (r10 - r01) / s;
        } else if (r00 > r11 && r00 > r22) {
            float s = (float) Math.sqrt(1.0 + r00 - r11 - r22) * 2;
            q[3] = (r21 - r12) / s;
            q[0] = 0.25f * s;
            q[1] = (r01 + r10) / s;
            q[2] = (r02 + r20) / s;
        } else if (r11 > r22) {
            float s = (float) Math.sqrt(1.0 + r11 - r00 - r22) * 2;
            q[3] = (r02 - r20) / s;
            q[0] = (r01 + r10) / s;
            q[1] = 0.25f * s;
            q[2] = (r12 + r21) / s;
        } else {
            float s = (float) Math.sqrt(1.0 + r22 - r00 - r11) * 2;
            q[3] = (r10 - r01) / s;
            q[0] = (r02 + r20) / s;
            q[1] = (r12 + r21) / s;
            q[2] = 0.25f * s;
        }

        Quat.normalize(q, 0);
        joint.r = q;
    }

    private static float length(float x, float y, float z) {
        float length = (float) Math.sqrt(x * x + y * y + z * z);
        return length < 1e-8f ? 1.0f : length;
    }

    private void readSkins(Model model) {
        for (Object item : Json.list(root, "skins")) {
            Map<String, Object> skin = Json.object(item);
            List<Object> joints = Json.list(skin, "joints");
            Model.SkinData data = new Model.SkinData();

            data.joints = new int[joints.size()];

            for (int i = 0; i < data.joints.length; i++) {
                data.joints[i] = ((Number) joints.get(i)).intValue();
            }

            int accessor = Json.integer(skin, "inverseBindMatrices", -1);

            if (accessor >= 0) {
                data.inverseBind = floats(accessor);
            } else {
                data.inverseBind = new float[data.joints.length * 16];

                for (int i = 0; i < data.joints.length; i++) {
                    data.inverseBind[i * 16] = data.inverseBind[i * 16 + 5] = 1.0f;
                    data.inverseBind[i * 16 + 10] = data.inverseBind[i * 16 + 15] = 1.0f;
                }
            }

            model.skins.add(data);
        }
    }

    private final Map<Integer, Integer> morphGroups = new HashMap<>();
    private final Map<Integer, Integer> nodeMorphs = new HashMap<>();

    private int morphGroup(Model model, int meshIndex, Map<String, Object> mesh) {
        Integer known = morphGroups.get(meshIndex);

        if (known != null) {
            return known;
        }

        List<Object> primitives = Json.list(mesh, "primitives");
        int targets = primitives.isEmpty() ? 0 : Json.list(Json.object(primitives.get(0)), "targets").size();

        if (targets == 0) {
            morphGroups.put(meshIndex, -1);
            return -1;
        }

        String[] names = new String[targets];
        List<Object> given = Json.list(Json.object(mesh, "extras"), "targetNames");

        for (int t = 0; t < targets; t++) {
            names[t] = t < given.size() ? String.valueOf(given.get(t)) : "form" + t;
        }

        float[] defaults = Json.numbers(mesh, "weights", new float[targets]);
        model.morphNames.add(names);
        model.morphDefaults.add(java.util.Arrays.copyOf(defaults, targets));
        int group = model.morphNames.size() - 1;
        morphGroups.put(meshIndex, group);
        return group;
    }

    private void readParts(Model model) {
        List<Object> nodes = Json.list(root, "nodes");
        List<Object> meshList = Json.list(root, "meshes");

        for (int n = 0; n < nodes.size(); n++) {
            Map<String, Object> node = Json.object(nodes.get(n));
            int meshIndex = Json.integer(node, "mesh", -1);

            if (meshIndex < 0) {
                continue;
            }

            int skin = Json.integer(node, "skin", -1);
            Map<String, Object> meshData = Json.object(meshList.get(meshIndex));
            List<Object> primitives = Json.list(meshData, "primitives");
            int group = morphGroup(model, meshIndex, meshData);
            nodeMorphs.put(n, group);

            for (int p = 0; p < primitives.size(); p++) {
                Map<String, Object> primitive = Json.object(primitives.get(p));

                if (Json.integer(primitive, "mode", 4) != 4) {
                    continue;
                }

                Model.Part part = new Model.Part();
                part.mesh = meshes.computeIfAbsent(meshIndex + "/" + p + "/" + (skin >= 0), key -> mesh(primitive, skin >= 0));
                part.material = material(Json.integer(primitive, "material", -1));
                part.node = n;
                part.skin = skin;
                part.morphs = group;
                model.parts.add(part);
            }
        }
    }

    private Mesh mesh(Map<String, Object> primitive, boolean skinned) {
        Map<String, Object> attributes = Json.object(primitive, "attributes");

        float[] position = floats(Json.integer(attributes, "POSITION", -1));
        int count = position.length / 3;

        int normalAccessor = Json.integer(attributes, "NORMAL", -1);
        int uvAccessor = Json.integer(attributes, "TEXCOORD_0", -1);

        float[] normal = normalAccessor >= 0 ? floats(normalAccessor) : null;
        float[] uv = uvAccessor >= 0 ? floats(uvAccessor) : null;
        float[] plain = new float[count * 8];

        for (int v = 0; v < count; v++) {
            int o = v * 8;

            plain[o] = position[v * 3];
            plain[o + 1] = position[v * 3 + 1];
            plain[o + 2] = position[v * 3 + 2];

            if (normal != null) {
                plain[o + 3] = normal[v * 3];
                plain[o + 4] = normal[v * 3 + 1];
                plain[o + 5] = normal[v * 3 + 2];
            }
            if (uv != null) {
                plain[o + 6] = uv[v * 2];
                plain[o + 7] = 1.0f - uv[v * 2 + 1];
            }
        }

        int indexAccessor = Json.integer(primitive, "indices", -1);
        int[] indices;

        if (indexAccessor >= 0) {
            indices = integers(indexAccessor);
        } else {
            indices = new int[count];

            for (int i = 0; i < count; i++) {
                indices[i] = i;
            }
        }

        Mesh mesh = Mesh.build(plain, indices, normal == null);

        int joints = Json.integer(attributes, "JOINTS_0", -1);
        int weights = Json.integer(attributes, "WEIGHTS_0", -1);

        if (skinned && joints >= 0 && weights >= 0) {
            mesh.skin(floats(joints), floats(weights));
        }

        List<Object> targets = Json.list(primitive, "targets");

        if (!targets.isEmpty()) {
            float[][] positions = new float[targets.size()][];
            float[][] normals = new float[targets.size()][];

            for (int t = 0; t < targets.size(); t++) {
                Map<String, Object> target = Json.object(targets.get(t));
                int p = Json.integer(target, "POSITION", -1);
                int n = Json.integer(target, "NORMAL", -1);
                positions[t] = p >= 0 ? floats(p) : new float[count * 3];
                normals[t] = n >= 0 ? floats(n) : null;
            }
            mesh.morph(null, positions, normals);
        }
        return mesh;
    }

    private Material material(int index) {
        return materials.computeIfAbsent(index, this::buildMaterial);
    }

    private Material buildMaterial(int index) {
        if (index < 0) {
            return new Material(new Vertex(1, 1, 1), 0.0f, 0.6f);
        }

        Map<String, Object> source = Json.object(Json.list(root, "materials").get(index));
        Map<String, Object> pbr = Json.object(source, "pbrMetallicRoughness");
        Map<String, Object> extensions = Json.object(source, "extensions");

        float[] base = Json.numbers(pbr, "baseColorFactor", new float[] { 1, 1, 1, 1 });
        Material material = new Material(new Vertex(gamma(base[0]), gamma(base[1]), gamma(base[2])),
                Json.number(pbr, "metallicFactor", 1.0f), Json.number(pbr, "roughnessFactor", 1.0f));

        float[] emissive = Json.numbers(source, "emissiveFactor", new float[] { 0, 0, 0 });
        float strength = Json.number(Json.object(extensions, "KHR_materials_emissive_strength"), "emissiveStrength", 1.0f);
        material.emissive = new Vertex(emissive[0] * strength, emissive[1] * strength, emissive[2] * strength);

        String mode = Json.string(source, "alphaMode", "OPAQUE");

        if (mode.equals("MASK")) {
            material.cutout = Json.number(source, "alphaCutoff", 0.5f);
        } else if (mode.equals("BLEND")) {
            material.alpha = Math.min(base[3], 0.99f);
        }

        material.doubleSided = Boolean.TRUE.equals(source.get("doubleSided"));

        int color = texture(Json.object(pbr, "baseColorTexture"));
        int surface = texture(Json.object(pbr, "metallicRoughnessTexture"));
        Map<String, Object> normalInfo = Json.object(source, "normalTexture");
        int normal = texture(normalInfo);
        int occlusion = texture(Json.object(source, "occlusionTexture"));
        int glow = texture(Json.object(source, "emissiveTexture"));

        if (color >= 0) {
            material.albedoMap = image(color);
        }
        if (normal >= 0) {
            material.normalMap = image(normal);
            material.normalStrength = Json.number(normalInfo, "scale", 1.0f);
        }
        if (glow >= 0) {
            material.emissiveMap = image(glow);
        }
        if (surface >= 0 || occlusion >= 0) {
            material.ormMap = surface == occlusion ? image(surface) : packed(occlusion, surface);
        }

        Map<String, Object> sheen = Json.object(extensions, "KHR_materials_sheen");

        if (!sheen.isEmpty()) {
            float[] shine = Json.numbers(sheen, "sheenColorFactor", new float[] { 0, 0, 0 });

            if (shine[0] + shine[1] + shine[2] > 0.0f) {
                material.sheen(new Vertex(shine[0], shine[1], shine[2]), 1.0f);
            }
        }

        Map<String, Object> transmission = Json.object(extensions, "KHR_materials_transmission");

        if (Json.number(transmission, "transmissionFactor", 0.0f) > 0.0f) {
            float ior = Json.number(Json.object(extensions, "KHR_materials_ior"), "ior", 1.5f);
            Map<String, Object> volume = Json.object(extensions, "KHR_materials_volume");
            float[] tint = Json.numbers(volume, "attenuationColor", new float[] { 1, 1, 1 });
            float distance = Json.number(volume, "attenuationDistance", 10.0f);

            material.glass(ior, Math.max(Json.number(volume, "thicknessFactor", 0.05f), 0.02f),
                    new Vertex(absorb(tint[0], distance), absorb(tint[1], distance), absorb(tint[2], distance)));
        }

        return material;
    }

    private static float absorb(float tint, float distance) {
        return (float) (-Math.log(Math.max(tint, 0.001)) / Math.max(distance, 0.001));
    }

    private static float gamma(float linear) {
        return (float) Math.pow(Math.max(linear, 0.0f), 1.0 / 2.2);
    }

    private int texture(Map<String, Object> info) {
        int index = Json.integer(info, "index", -1);

        if (index < 0) {
            return -1;
        }
        return Json.integer(Json.object(Json.list(root, "textures").get(index)), "source", -1);
    }

    private String image(int index) {
        Map<String, Object> image = Json.object(Json.list(root, "images").get(index));
        String uri = Json.string(image, "uri", null);

        if (uri != null && !uri.startsWith("data:")) {
            return folder + URLDecoder.decode(uri, StandardCharsets.UTF_8);
        }

        String key = resource + "#bild" + index;
        Bitmap.provide(key, () -> decode(index));
        return key;
    }

    private String packed(int occlusion, int surface) {
        String key = resource + "#orm" + occlusion + "-" + surface;

        Bitmap.provide(key, () -> {
            Bitmap ao = occlusion >= 0 ? Bitmap.read(image(occlusion)) : null;
            Bitmap mr = surface >= 0 ? Bitmap.read(image(surface)) : null;
            Bitmap size = mr != null ? mr : ao;
            byte[] rgba = new byte[size.width * size.height * 4];

            for (int y = 0; y < size.height; y++) {
                for (int x = 0; x < size.width; x++) {
                    int o = (y * size.width + x) * 4;

                    rgba[o] = (byte) (ao == null ? 255 : ao.channel(x * ao.width / size.width, y * ao.height / size.height, 0));
                    rgba[o + 1] = (byte) (mr == null ? 255 : mr.channel(x, y, 1));
                    rgba[o + 2] = (byte) (mr == null ? 255 : mr.channel(x, y, 2));
                    rgba[o + 3] = (byte) 255;
                }
            }
            return new Bitmap(size.width, size.height, rgba);
        });
        return key;
    }

    private Bitmap decode(int index) {
        Map<String, Object> image = Json.object(Json.list(root, "images").get(index));

        try {
            byte[] encoded;
            String uri = Json.string(image, "uri", null);

            if (uri != null) {
                encoded = uriBytes(uri);
            } else {
                ByteBuffer view = view(Json.integer(image, "bufferView", -1));
                encoded = new byte[view.remaining()];
                view.get(encoded);
            }

            return Bitmap.read(new ByteArrayInputStream(encoded));
        } catch (IOException failure) {
            throw new IllegalArgumentException("Bild " + index + " in " + resource + ": " + failure.getMessage(), failure);
        }
    }

    private void readMotions(Model model) {
        List<Object> animations = Json.list(root, "animations");

        for (int a = 0; a < animations.size(); a++) {
            Map<String, Object> animation = Json.object(animations.get(a));
            String name = Json.string(animation, "name", "animation" + a);

            while (model.motions.containsKey(name)) {
                name = name + "_";
            }

            Model.Motion motion = new Model.Motion(name);
            List<Object> samplers = Json.list(animation, "samplers");

            for (Object item : Json.list(animation, "channels")) {
                Map<String, Object> channel = Json.object(item);
                Map<String, Object> target = Json.object(channel, "target");
                String path = Json.string(target, "path", "");
                int node = Json.integer(target, "node", -1);

                boolean weights = path.equals("weights");

                if (node < 0 || !(weights || path.equals("translation") || path.equals("rotation") || path.equals("scale"))) {
                    continue;
                }
                if (weights) {
                    Integer group = nodeMorphs.get(node);

                    if (group == null || group < 0) {
                        continue;
                    }
                    node = group;
                }

                Map<String, Object> sampler = Json.object(samplers.get(Json.integer(channel, "sampler", 0)));
                Model.Channel read = new Model.Channel();

                read.node = node;
                read.path = weights ? Model.WEIGHTS : path.equals("translation") ? Model.TRANSLATION
                        : path.equals("rotation") ? Model.ROTATION : Model.SCALE;
                read.times = floats(Json.integer(sampler, "input", -1));
                read.values = floats(Json.integer(sampler, "output", -1));

                String interpolation = Json.string(sampler, "interpolation", "LINEAR");
                read.interpolation = interpolation.equals("STEP") ? Model.STEP
                        : interpolation.equals("CUBICSPLINE") ? Model.CUBIC : Model.LINEAR;

                if (read.times.length > 0) {
                    motion.duration = Math.max(motion.duration, read.times[read.times.length - 1]);
                    motion.channels.add(read);
                }
            }

            model.motions.put(name, motion);
        }
    }

    private void measure(Model model) {
        float[] world = Actor.restWorld(model);
        float[] low = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };

        for (Model.Part part : model.parts) {
            float[] v = part.mesh.verts;
            int o = part.node * 16;

            for (int i = 0; i < v.length; i += Mesh.STRIDE) {
                float x = v[i], y = v[i + 1], z = v[i + 2];

                if (part.skin < 0) {
                    float wx = world[o] * x + world[o + 4] * y + world[o + 8] * z + world[o + 12];
                    float wy = world[o + 1] * x + world[o + 5] * y + world[o + 9] * z + world[o + 13];
                    float wz = world[o + 2] * x + world[o + 6] * y + world[o + 10] * z + world[o + 14];
                    x = wx;
                    y = wy;
                    z = wz;
                }

                low[0] = Math.min(low[0], x);
                low[1] = Math.min(low[1], y);
                low[2] = Math.min(low[2], z);
                high[0] = Math.max(high[0], x);
                high[1] = Math.max(high[1], y);
                high[2] = Math.max(high[2], z);
            }
        }

        if (low[0] <= high[0]) {
            model.low = new Vertex(low[0], low[1], low[2]);
            model.high = new Vertex(high[0], high[1], high[2]);
        }
    }

    private ByteBuffer view(int index) {
        Map<String, Object> view = Json.object(Json.list(root, "bufferViews").get(index));
        ByteBuffer buffer = buffers.get(Json.integer(view, "buffer", 0)).duplicate().order(ByteOrder.LITTLE_ENDIAN);
        int offset = Json.integer(view, "byteOffset", 0);

        buffer.position(offset);
        buffer.limit(offset + Json.integer(view, "byteLength", 0));
        return buffer.slice().order(ByteOrder.LITTLE_ENDIAN);
    }

    private float[] floats(int index) {
        Map<String, Object> accessor = Json.object(Json.list(root, "accessors").get(index));
        int count = Json.integer(accessor, "count", 0);
        int width = width(Json.string(accessor, "type", "SCALAR"));
        int type = Json.integer(accessor, "componentType", 5126);
        boolean normalized = Boolean.TRUE.equals(accessor.get("normalized"));
        float[] out = new float[count * width];

        int viewIndex = Json.integer(accessor, "bufferView", -1);

        if (viewIndex >= 0) {
            ByteBuffer view = view(viewIndex);
            int stride = Json.integer(Json.object(Json.list(root, "bufferViews").get(viewIndex)), "byteStride", 0);
            int size = size(type);
            int step = stride > 0 ? stride : size * width;
            int start = Json.integer(accessor, "byteOffset", 0);

            for (int i = 0; i < count; i++) {
                for (int k = 0; k < width; k++) {
                    out[i * width + k] = component(view, start + i * step + k * size, type, normalized);
                }
            }
        }

        Map<String, Object> sparse = Json.object(accessor, "sparse");

        if (!sparse.isEmpty()) {
            int many = Json.integer(sparse, "count", 0);
            Map<String, Object> where = Json.object(sparse, "indices");
            Map<String, Object> what = Json.object(sparse, "values");
            ByteBuffer at = view(Json.integer(where, "bufferView", 0));
            ByteBuffer values = view(Json.integer(what, "bufferView", 0));
            int indexType = Json.integer(where, "componentType", 5125);
            int indexStart = Json.integer(where, "byteOffset", 0);
            int valueStart = Json.integer(what, "byteOffset", 0);

            for (int i = 0; i < many; i++) {
                int target = (int) component(at, indexStart + i * size(indexType), indexType, false);

                for (int k = 0; k < width; k++) {
                    out[target * width + k] = component(values, valueStart + (i * width + k) * size(type), type, normalized);
                }
            }
        }

        return out;
    }

    private int[] integers(int index) {
        Map<String, Object> accessor = Json.object(Json.list(root, "accessors").get(index));
        int count = Json.integer(accessor, "count", 0);
        int type = Json.integer(accessor, "componentType", 5125);
        ByteBuffer view = view(Json.integer(accessor, "bufferView", -1));
        int start = Json.integer(accessor, "byteOffset", 0);
        int size = size(type);
        int[] out = new int[count];

        for (int i = 0; i < count; i++) {
            int at = start + i * size;
            out[i] = type == 5121 ? view.get(at) & 0xFF : type == 5123 ? view.getShort(at) & 0xFFFF : view.getInt(at);
        }
        return out;
    }

    private static float component(ByteBuffer view, int at, int type, boolean normalized) {
        switch (type) {
            case 5120: {
                byte value = view.get(at);
                return normalized ? Math.max(value / 127.0f, -1.0f) : value;
            }
            case 5121: {
                int value = view.get(at) & 0xFF;
                return normalized ? value / 255.0f : value;
            }
            case 5122: {
                short value = view.getShort(at);
                return normalized ? Math.max(value / 32767.0f, -1.0f) : value;
            }
            case 5123: {
                int value = view.getShort(at) & 0xFFFF;
                return normalized ? value / 65535.0f : value;
            }
            case 5125:
                return (float) (view.getInt(at) & 0xFFFFFFFFL);
            default:
                return view.getFloat(at);
        }
    }

    private static int size(int type) {
        switch (type) {
            case 5120:
            case 5121:
                return 1;
            case 5122:
            case 5123:
                return 2;
            default:
                return 4;
        }
    }

    private static int width(String type) {
        switch (type) {
            case "VEC2": return 2;
            case "VEC3": return 3;
            case "VEC4": return 4;
            case "MAT2": return 4;
            case "MAT3": return 9;
            case "MAT4": return 16;
            default: return 1;
        }
    }
}
