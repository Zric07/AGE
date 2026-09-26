package com.example.engine.model;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.example.engine.assets.Resources;
import com.example.engine.math.Quat;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.Bitmap;
import com.example.engine.scene.Material;

final class Fbx {
    static final double SECOND = 46186158000.0;
    private static final double RATE = 30.0;

    private record Link(long id, String property) {
    }

    private record Corner(int point, float nx, float ny, float nz, float u, float v) {
    }

    private static final class Piece {
        final Map<Corner, Integer> seen = new HashMap<>();
        float[] plain = new float[8 * 256];
        int[] points = new int[256];
        int[] indices = new int[768];
        int count;
        int indexCount;

        void add(Corner corner) {
            Integer known = seen.get(corner);

            if (known == null) {
                if (count == points.length) {
                    points = Arrays.copyOf(points, count * 2);
                    plain = Arrays.copyOf(plain, count * 16);
                }

                known = count++;
                seen.put(corner, known);
                points[known] = corner.point;

                int o = known * 8;
                plain[o + 3] = corner.nx;
                plain[o + 4] = corner.ny;
                plain[o + 5] = corner.nz;
                plain[o + 6] = corner.u;
                plain[o + 7] = corner.v;
            }
            if (indexCount == indices.length) {
                indices = Arrays.copyOf(indices, indexCount * 2);
            }
            indices[indexCount++] = known;
        }
    }

    private static final class Curve {
        long[] times;
        float[] values;
        int[] flags;
        float[] slopes;

        float at(long time) {
            int last = times.length - 1;

            if (time <= times[0]) {
                return values[0];
            }
            if (time >= times[last]) {
                return values[last];
            }

            int low = 0;
            int high = last;

            while (high - low > 1) {
                int middle = (low + high) >>> 1;

                if (times[middle] <= time) {
                    low = middle;
                } else {
                    high = middle;
                }
            }

            int mode = flags[low];

            if ((mode & 0x02) != 0) {
                return values[low];
            }

            double span = times[high] - times[low];
            double f = (time - times[low]) / span;

            if ((mode & 0x08) == 0) {
                return (float) (values[low] + (values[high] - values[low]) * f);
            }

            double seconds = span / SECOND;
            double f2 = f * f;
            double f3 = f2 * f;
            return (float) ((2 * f3 - 3 * f2 + 1) * values[low] + (f3 - 2 * f2 + f) * seconds * slopes[low * 2]
                    + (-2 * f3 + 3 * f2) * values[high] + (f3 - f2) * seconds * slopes[low * 2 + 1]);
        }
    }

    private static final class Track {
        final Curve[][] curves = new Curve[3][];
    }

    private static final class Transform {
        final int order;
        final double[] before;
        final double[] after;
        final double[] pivot;
        final double[] t;
        final double[] r;
        final double[] s;

        Transform(FbxFile.Node model) {
            order = (int) prop(model, "RotationOrder", 0)[0];
            double[] rotationPivot = prop(model, "RotationPivot", 0, 0, 0);
            double[] scalingPivot = prop(model, "ScalingPivot", 0, 0, 0);

            before = multiply(multiply(translation(prop(model, "RotationOffset", 0, 0, 0)), translation(rotationPivot)),
                    euler(prop(model, "PreRotation", 0, 0, 0), 0));
            after = multiply(multiply(multiply(invert(euler(prop(model, "PostRotation", 0, 0, 0), 0)),
                    translation(negate(rotationPivot))), translation(prop(model, "ScalingOffset", 0, 0, 0))),
                    translation(scalingPivot));
            pivot = translation(negate(scalingPivot));
            t = prop(model, "Lcl Translation", 0, 0, 0);
            r = prop(model, "Lcl Rotation", 0, 0, 0);
            s = prop(model, "Lcl Scaling", 1, 1, 1);
        }

        double[] matrix(double[] tt, double[] rr, double[] ss) {
            double[] m = multiply(translation(tt), before);
            m = multiply(m, euler(rr, order));
            m = multiply(m, after);
            m = multiply(m, scaling(ss));
            return multiply(m, pivot);
        }
    }

    private final String resource;
    private final String folder;
    private final Map<Long, FbxFile.Node> objects = new HashMap<>();
    private final Map<Long, List<Link>> children = new HashMap<>();
    private final Map<Long, List<Link>> parents = new HashMap<>();
    private final Map<Long, Integer> nodeOf = new HashMap<>();
    private final Map<Long, Transform> transforms = new HashMap<>();
    private final Map<Long, Material> materials = new HashMap<>();
    private final Map<Long, int[]> shapeTargets = new HashMap<>();
    private final Map<Long, Integer> geometryGroups = new HashMap<>();
    private final Map<Model.Part, float[][]> skinning = new HashMap<>();
    private final List<Long> order = new ArrayList<>();
    private FbxFile file;

    private Fbx(String resource) {
        this.resource = resource;
        int slash = resource.lastIndexOf('/');
        this.folder = slash < 0 ? "" : resource.substring(0, slash + 1);
    }

    static Model read(String resource) {
        try {
            return new Fbx(resource).load();
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("Modell nicht ladbar: " + resource + " (" + failure.getMessage() + ")", failure);
        }
    }

    static Model parse(String resource, byte[] data) {
        try {
            return new Fbx(resource).build(data);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("Modell nicht ladbar: " + resource + " (" + failure.getMessage() + ")", failure);
        }
    }

    private Model load() throws IOException {
        byte[] data = Resources.read(resource);

        if (data == null) {
            throw new IOException("nicht gefunden: " + resource);
        }
        return build(data);
    }

    private Model build(byte[] data) throws IOException {
        file = FbxFile.parse(data);

        if (file.version < 7000) {
            throw new IOException("nur FBX 7 und neuer wird unterstuetzt, nicht " + file.version);
        }

        FbxFile.Node list = file.root.child("Objects");

        if (list == null) {
            throw new IOException("keine Objekte in der Datei");
        }

        for (FbxFile.Node object : list.children) {
            objects.put(object.id(), object);
            order.add(object.id());
        }

        FbxFile.Node connections = file.root.child("Connections");

        if (connections != null) {
            for (FbxFile.Node c : connections.all("C")) {
                long child = ((Number) c.value(1)).longValue();
                long parent = ((Number) c.value(2)).longValue();
                String property = c.text(0).equals("OP") ? c.text(3) : null;

                children.computeIfAbsent(parent, key -> new ArrayList<>()).add(new Link(child, property));
                parents.computeIfAbsent(child, key -> new ArrayList<>()).add(new Link(parent, property));
            }
        }

        Model model = new Model(resource);
        readNodes(model);
        readParts(model);
        readMotions(model);
        measure(model);
        return model;
    }

    private void readNodes(Model model) {
        FbxFile.Node settings = file.root.child("GlobalSettings");
        Model.Joint root = new Model.Joint();
        root.name = "fbx";

        if (settings != null) {
            int up = (int) prop(settings, "UpAxis", 1)[0];
            int front = (int) prop(settings, "FrontAxis", 2)[0];
            int side = (int) prop(settings, "CoordAxis", 0)[0];
            double[] m = new double[16];

            m[side * 4] = prop(settings, "CoordAxisSign", 1)[0];
            m[up * 4 + 1] = prop(settings, "UpAxisSign", 1)[0];
            m[front * 4 + 2] = prop(settings, "FrontAxisSign", 1)[0];
            m[15] = 1.0;

            if (determinant(m) < 0.0) {
                m[front * 4 + 2] = -m[front * 4 + 2];
            }

            double unit = prop(settings, "UnitScaleFactor", 1)[0] * 0.01;
            Gltf.split(floats(m), root);
            root.s = new float[] { (float) unit, (float) unit, (float) unit };
        } else {
            root.s = new float[] { 0.01f, 0.01f, 0.01f };
        }

        model.nodes.add(root);

        for (long id : order) {
            FbxFile.Node object = objects.get(id);

            if (!object.name.equals("Model")) {
                continue;
            }

            Transform transform = new Transform(object);
            Model.Joint joint = new Model.Joint();
            joint.name = name(object);
            Gltf.split(floats(transform.matrix(transform.t, transform.r, transform.s)), joint);
            transforms.put(id, transform);
            nodeOf.put(id, model.nodes.size());
            model.nodes.add(joint);
        }

        for (Map.Entry<Long, Integer> entry : nodeOf.entrySet()) {
            Model.Joint joint = model.nodes.get(entry.getValue());
            joint.parent = 0;

            for (Link link : parents.getOrDefault(entry.getKey(), List.of())) {
                Integer parent = nodeOf.get(link.id);

                if (parent != null && link.property == null) {
                    joint.parent = parent;
                    break;
                }
            }
        }

        model.order = Gltf.order(model);
    }

    private void readParts(Model model) {
        for (long id : order) {
            FbxFile.Node object = objects.get(id);

            if (!object.name.equals("Model")) {
                continue;
            }

            List<Long> used = linked(id, "Material");

            for (long geometryId : linked(id, "Geometry")) {
                FbxFile.Node geometry = objects.get(geometryId);

                if (geometry.text(2).equals("Mesh")) {
                    readMesh(model, object, nodeOf.get(id), geometryId, geometry, used);
                }
            }
        }
    }

    private void readMesh(Model model, FbxFile.Node owner, int node, long geometryId, FbxFile.Node geometry, List<Long> used) {
        double[] source = geometry.doubles("Vertices");
        int[] polygons = geometry.ints("PolygonVertexIndex");

        if (source == null || polygons == null) {
            return;
        }

        double[] g = geometric(owner);
        double[] points = source.clone();
        double[] linear = null;

        if (g != null) {
            for (int p = 0; p < points.length; p += 3) {
                transformPoint(g, source, p, points, p, 1.0);
            }
            linear = invert(g);
        }

        FbxFile.Node normalLayer = geometry.child("LayerElementNormal");
        FbxFile.Node uvLayer = geometry.child("LayerElementUV");
        FbxFile.Node materialLayer = geometry.child("LayerElementMaterial");

        double[] normals = normalLayer == null ? null : normalLayer.doubles("Normals");
        int[] normalIndex = normalLayer == null ? null : normalLayer.ints("NormalsIndex");
        String normalMap = normalLayer == null ? "" : normalLayer.string("MappingInformationType", "");
        String normalRef = normalLayer == null ? "" : normalLayer.string("ReferenceInformationType", "");

        if (normalMap.equals("ByEdge")) {
            normals = null;
        }

        double[] uvs = uvLayer == null ? null : uvLayer.doubles("UV");
        int[] uvIndex = uvLayer == null ? null : uvLayer.ints("UVIndex");
        String uvMap = uvLayer == null ? "" : uvLayer.string("MappingInformationType", "");
        String uvRef = uvLayer == null ? "" : uvLayer.string("ReferenceInformationType", "");

        int[] materialIds = materialLayer == null ? null : materialLayer.ints("Materials");
        String materialMap = materialLayer == null ? "AllSame" : materialLayer.string("MappingInformationType", "AllSame");

        Map<Integer, Piece> pieces = new HashMap<>();
        List<Integer> slots = new ArrayList<>();
        int[] ring = new int[16];
        int[] vertexOf = new int[16];
        int[] triangles = new int[48];
        int corners = 0;
        int polygon = 0;

        for (int i = 0; i < polygons.length; i++) {
            int point = polygons[i];
            boolean end = point < 0;

            if (end) {
                point = ~point;
            }
            if (corners == ring.length) {
                ring = Arrays.copyOf(ring, corners * 2);
                vertexOf = Arrays.copyOf(vertexOf, corners * 2);
            }

            ring[corners] = point;
            vertexOf[corners] = i;
            corners++;

            if (!end) {
                continue;
            }

            if (corners >= 3) {
                int slot = 0;

                if (materialIds != null && materialIds.length > 0) {
                    slot = materialMap.equals("AllSame") ? materialIds[0]
                            : materialIds[Math.min(polygon, materialIds.length - 1)];
                }

                Piece piece = pieces.get(slot);

                if (piece == null) {
                    piece = new Piece();
                    pieces.put(slot, piece);
                    slots.add(slot);
                }

                if (triangles.length < (corners - 2) * 3) {
                    triangles = new int[(corners - 2) * 3];
                }

                int made = triangulate(points, ring, corners, triangles);

                for (int t = 0; t < made; t++) {
                    int c = triangles[t];
                    int at = vertexOf[c];
                    int cp = ring[c];
                    float nx = 0, ny = 0, nz = 0, u = 0, v = 0;

                    if (normals != null) {
                        int n = element(normalMap, normalRef, normalIndex, at, cp, polygon) * 3;

                        if (n >= 0 && n + 2 < normals.length) {
                            double[] d = { normals[n], normals[n + 1], normals[n + 2] };

                            if (linear != null) {
                                d = direction(linear, d);
                            }
                            nx = (float) d[0];
                            ny = (float) d[1];
                            nz = (float) d[2];
                        }
                    }
                    if (uvs != null) {
                        int n = element(uvMap, uvRef, uvIndex, at, cp, polygon) * 2;

                        if (n >= 0 && n + 1 < uvs.length) {
                            u = (float) uvs[n];
                            v = (float) uvs[n + 1];
                        }
                    }
                    piece.add(new Corner(cp, nx, ny, nz, u, v));
                }
            }

            corners = 0;
            polygon++;
        }

        FbxFile.Node skinDeformer = null;
        FbxFile.Node shapes = null;

        for (long id : linked(geometryId, "Deformer")) {
            FbxFile.Node deformer = objects.get(id);

            if (deformer.text(2).equals("Skin") && skinDeformer == null) {
                skinDeformer = deformer;
            } else if (deformer.text(2).equals("BlendShape") && shapes == null) {
                shapes = deformer;
            }
        }

        int skin = -1;
        int[] boneOf = null;
        float[] weightOf = null;
        int count = source.length / 3;

        if (skinDeformer != null) {
            boneOf = new int[count * 4];
            weightOf = new float[count * 4];
            skin = readSkin(model, skinDeformer, node, linear, count, boneOf, weightOf);
        }

        int group = shapes == null ? -1 : readShapes(model, geometryId, shapes);
        List<float[]> deltas = group < 0 ? null : shapeDeltas(shapes, count, linear == null ? null : g);

        for (int slot : slots) {
            Piece piece = pieces.get(slot);
            float[] plain = Arrays.copyOf(piece.plain, piece.count * 8);

            for (int vtx = 0; vtx < piece.count; vtx++) {
                int p = piece.points[vtx] * 3;

                if (p + 2 < points.length) {
                    plain[vtx * 8] = (float) points[p];
                    plain[vtx * 8 + 1] = (float) points[p + 1];
                    plain[vtx * 8 + 2] = (float) points[p + 2];
                }
            }

            Mesh mesh = Mesh.build(plain, Arrays.copyOf(piece.indices, piece.indexCount), normals == null);
            Model.Part part = new Model.Part();

            if (skin >= 0) {
                float[] bones = new float[piece.count * 4];
                float[] weights = new float[piece.count * 4];

                for (int vtx = 0; vtx < piece.count; vtx++) {
                    int p = Math.min(piece.points[vtx], count - 1) * 4;

                    for (int k = 0; k < 4; k++) {
                        bones[vtx * 4 + k] = boneOf[p + k];
                        weights[vtx * 4 + k] = weightOf[p + k];
                    }
                }
                mesh.skin(bones, weights);
                skinning.put(part, new float[][] { bones, weights });
            }

            if (deltas != null) {
                float[][] positions = new float[deltas.size()][];

                for (int t = 0; t < positions.length; t++) {
                    float[] full = deltas.get(t);
                    float[] local = new float[piece.count * 3];

                    for (int vtx = 0; vtx < piece.count; vtx++) {
                        int p = piece.points[vtx] * 3;

                        if (p + 2 < full.length) {
                            local[vtx * 3] = full[p];
                            local[vtx * 3 + 1] = full[p + 1];
                            local[vtx * 3 + 2] = full[p + 2];
                        }
                    }
                    positions[t] = local;
                }
                mesh.morph(null, positions, null);
            }

            part.mesh = mesh;
            part.material = material(slot < used.size() ? used.get(slot) : -1L);
            part.node = node;
            part.skin = skin;
            part.morphs = group;
            model.parts.add(part);
        }
    }

    private int readSkin(Model model, FbxFile.Node deformer, int meshNode, double[] unshape, int count, int[] boneOf,
            float[] weightOf) {
        List<Integer> joints = new ArrayList<>();
        List<double[]> binds = new ArrayList<>();

        for (long clusterId : linked(deformer.id(), "Deformer")) {
            FbxFile.Node cluster = objects.get(clusterId);
            List<Long> bones = linked(clusterId, "Model");

            if (bones.isEmpty() || !cluster.text(2).equals("Cluster")) {
                continue;
            }

            int joint = joints.size();
            double[] bind = cluster.doubles("Transform");

            if (bind == null || bind.length < 16) {
                double[] link = cluster.doubles("TransformLink");
                bind = invert(link == null || link.length < 16 ? identity() : link);
            }
            if (unshape != null) {
                bind = multiply(bind, unshape);
            }

            joints.add(nodeOf.get(bones.get(0)));
            binds.add(bind);

            int[] indexes = cluster.ints("Indexes");
            double[] weights = cluster.doubles("Weights");

            if (indexes == null || weights == null) {
                continue;
            }

            for (int i = 0; i < Math.min(indexes.length, weights.length); i++) {
                int point = indexes[i];
                float weight = (float) weights[i];

                if (point < 0 || point >= count || weight <= 0.0f) {
                    continue;
                }

                int weakest = 0;

                for (int k = 1; k < 4; k++) {
                    if (weightOf[point * 4 + k] < weightOf[point * 4 + weakest]) {
                        weakest = k;
                    }
                }
                if (weight > weightOf[point * 4 + weakest]) {
                    weightOf[point * 4 + weakest] = weight;
                    boneOf[point * 4 + weakest] = joint;
                }
            }
        }

        boolean loose = false;

        for (int p = 0; p < count; p++) {
            float sum = weightOf[p * 4] + weightOf[p * 4 + 1] + weightOf[p * 4 + 2] + weightOf[p * 4 + 3];

            if (sum <= 0.0f) {
                loose = true;
                boneOf[p * 4] = joints.size();
                weightOf[p * 4] = 1.0f;
            }
        }

        if (loose) {
            joints.add(meshNode);
            binds.add(identity());
        }

        Model.SkinData data = new Model.SkinData();
        data.joints = new int[joints.size()];
        data.inverseBind = new float[joints.size() * 16];

        for (int j = 0; j < data.joints.length; j++) {
            data.joints[j] = joints.get(j);
            System.arraycopy(floats(binds.get(j)), 0, data.inverseBind, j * 16, 16);
        }

        model.skins.add(data);
        return model.skins.size() - 1;
    }

    private int readShapes(Model model, long geometryId, FbxFile.Node deformer) {
        Integer known = geometryGroups.get(geometryId);

        if (known != null) {
            return known;
        }

        List<Long> channels = channels(deformer);
        String[] names = new String[channels.size()];
        float[] defaults = new float[channels.size()];
        int group = model.morphNames.size();

        for (int i = 0; i < names.length; i++) {
            FbxFile.Node channel = objects.get(channels.get(i));
            names[i] = name(channel);
            FbxFile.Node percent = channel.child("DeformPercent");
            defaults[i] = (float) ((percent != null ? percent.number(0, 0) : prop(channel, "DeformPercent", 0)[0]) / 100.0);
            shapeTargets.put(channels.get(i), new int[] { group, i });
        }

        model.morphNames.add(names);
        model.morphDefaults.add(defaults);
        geometryGroups.put(geometryId, group);
        return group;
    }

    private List<Long> channels(FbxFile.Node deformer) {
        List<Long> found = new ArrayList<>();

        for (long id : linked(deformer.id(), "Deformer")) {
            if (objects.get(id).text(2).equals("BlendShapeChannel")) {
                found.add(id);
            }
        }
        return found;
    }

    private List<float[]> shapeDeltas(FbxFile.Node deformer, int count, double[] g) {
        List<float[]> list = new ArrayList<>();

        for (long channel : channels(deformer)) {
            float[] full = new float[count * 3];
            List<Long> shapes = linked(channel, "Geometry");

            if (!shapes.isEmpty()) {
                FbxFile.Node shape = objects.get(shapes.get(shapes.size() - 1));
                int[] indexes = shape.ints("Indexes");
                double[] offsets = shape.doubles("Vertices");

                for (int i = 0; indexes != null && offsets != null && i < indexes.length && i * 3 + 2 < offsets.length; i++) {
                    int p = indexes[i];

                    if (p < 0 || p >= count) {
                        continue;
                    }

                    double[] d = { offsets[i * 3], offsets[i * 3 + 1], offsets[i * 3 + 2] };

                    if (g != null) {
                        double[] moved = new double[3];
                        transformPoint(g, d, 0, moved, 0, 0.0);
                        d = moved;
                    }
                    full[p * 3] = (float) d[0];
                    full[p * 3 + 1] = (float) d[1];
                    full[p * 3 + 2] = (float) d[2];
                }
            }
            list.add(full);
        }
        return list;
    }

    private Material material(long id) {
        return materials.computeIfAbsent(id, this::buildMaterial);
    }

    private Material buildMaterial(long id) {
        FbxFile.Node source = objects.get(id);

        if (source == null) {
            return new Material(new Vertex(1, 1, 1), 0.0f, 0.6f);
        }

        double[] color = suffix(source, "base_color");

        if (color == null) {
            double[] diffuse = prop(source, "DiffuseColor", 0.8, 0.8, 0.8);
            double factor = prop(source, "DiffuseFactor", 1)[0];
            color = new double[] { diffuse[0] * factor, diffuse[1] * factor, diffuse[2] * factor };
        }

        double[] rough = suffix(source, "roughness");
        double roughness;

        if (rough != null) {
            roughness = rough[0];
        } else {
            double shininess = prop(source, "ShininessExponent", prop(source, "Shininess", 20)[0])[0];
            roughness = 1.0 - Math.sqrt(Math.max(0.0, Math.min(shininess, 100.0))) / 10.0;
        }

        double[] metal = suffix(source, "metalness");

        if (metal == null) {
            metal = suffix(source, "metallic");
        }

        Material material = new Material(new Vertex(gamma(color[0]), gamma(color[1]), gamma(color[2])),
                metal == null ? 0.0f : (float) metal[0], (float) Math.max(0.05, Math.min(roughness, 1.0)));

        double[] glow = prop(source, "EmissiveColor", 0, 0, 0);
        double glowFactor = prop(source, "EmissiveFactor", 1)[0];
        material.emissive = new Vertex((float) (glow[0] * glowFactor), (float) (glow[1] * glowFactor),
                (float) (glow[2] * glowFactor));

        double opacity = prop(source, "Opacity", 1)[0];

        if (opacity < 0.99) {
            material.alpha = (float) Math.max(opacity, 0.0);
        }

        for (Link link : children.getOrDefault(id, List.of())) {
            FbxFile.Node texture = objects.get(link.id);

            if (texture == null || !texture.name.equals("Texture") || link.property == null) {
                continue;
            }

            String slot = link.property.toLowerCase(Locale.ROOT).replace("_", "");
            String image = image(link.id, texture);

            if (image == null) {
                continue;
            }
            if (slot.contains("diffuse") || slot.contains("basecolor") || slot.contains("colormap")) {
                material.albedoMap = image;
                material.albedo = new Vertex(1, 1, 1);
            } else if (slot.contains("normal") || slot.contains("bump")) {
                material.normalMap = image;
            } else if (slot.contains("emissive")) {
                material.emissiveMap = image;

                if (glowFactor > 0.0 && glow[0] + glow[1] + glow[2] > 0.0) {
                    material.emissive = new Vertex((float) glowFactor, (float) glowFactor, (float) glowFactor);
                }
            }
        }
        return material;
    }

    private String image(long textureId, FbxFile.Node texture) {
        List<String> names = new ArrayList<>();

        for (long videoId : linked(textureId, "Video")) {
            FbxFile.Node video = objects.get(videoId);
            byte[] content = content(video.child("Content"));

            if (content != null && content.length > 0) {
                String key = resource + "#bild" + videoId;
                Bitmap.provide(key, () -> decode(content));
                return key;
            }
            names.add(video.string("RelativeFilename", ""));
            names.add(video.string("Filename", ""));
        }

        names.add(texture.string("RelativeFilename", ""));
        names.add(texture.string("FileName", ""));

        String stem = resource.substring(folder.length(), Math.max(folder.length(), resource.lastIndexOf('.')));

        for (String name : names) {
            String path = name.replace('\\', '/');

            if (path.isEmpty()) {
                continue;
            }

            String plain = path.substring(path.lastIndexOf('/') + 1);

            for (String candidate : new String[] { folder + path, folder + plain, folder + stem + ".fbm/" + plain,
                    folder + "textures/" + plain }) {
                if (!candidate.contains(":") && !candidate.startsWith(folder + "/") && Resources.exists(candidate)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private static byte[] content(FbxFile.Node node) {
        if (node == null) {
            return null;
        }

        for (Object value : node.values) {
            if (value instanceof byte[]) {
                return (byte[]) value;
            }
        }

        StringBuilder text = new StringBuilder();

        for (Object value : node.values) {
            if (value instanceof String) {
                text.append((String) value);
            }
        }

        try {
            return text.length() == 0 ? null : Base64.getMimeDecoder().decode(text.toString());
        } catch (IllegalArgumentException broken) {
            return null;
        }
    }

    private Bitmap decode(byte[] content) {
        try {
            return Bitmap.read(new ByteArrayInputStream(content));
        } catch (IOException failure) {
            throw new IllegalArgumentException("Bild in " + resource + ": " + failure.getMessage(), failure);
        }
    }

    private void readMotions(Model model) {
        for (long stackId : order) {
            FbxFile.Node stack = objects.get(stackId);

            if (!stack.name.equals("AnimationStack")) {
                continue;
            }

            Map<Long, Track> tracks = new HashMap<>();
            Map<Long, Curve> morphs = new HashMap<>();
            long first = Long.MAX_VALUE;
            long last = Long.MIN_VALUE;

            for (long layerId : linked(stackId, "AnimationLayer")) {
                for (long nodeId : linked(layerId, "AnimationCurveNode")) {
                    Curve[] curves = new Curve[3];

                    for (Link link : children.getOrDefault(nodeId, List.of())) {
                        FbxFile.Node object = objects.get(link.id);

                        if (object == null || !object.name.equals("AnimationCurve") || link.property == null) {
                            continue;
                        }

                        Curve curve = curve(object);

                        if (curve == null) {
                            continue;
                        }

                        String axis = link.property;
                        int index = axis.endsWith("Y") ? 1 : axis.endsWith("Z") ? 2 : 0;
                        curves[index] = curve;
                        first = Math.min(first, curve.times[0]);
                        last = Math.max(last, curve.times[curve.times.length - 1]);
                    }

                    for (Link target : parents.getOrDefault(nodeId, List.of())) {
                        if (target.property == null) {
                            continue;
                        }
                        if (target.property.equals("DeformPercent") && shapeTargets.containsKey(target.id) && curves[0] != null) {
                            morphs.put(target.id, curves[0]);
                            continue;
                        }

                        int path = target.property.equals("Lcl Translation") ? 0
                                : target.property.equals("Lcl Rotation") ? 1 : target.property.equals("Lcl Scaling") ? 2 : -1;

                        if (path >= 0 && nodeOf.containsKey(target.id)) {
                            tracks.computeIfAbsent(target.id, key -> new Track()).curves[path] = curves;
                        }
                    }
                }
            }

            if (tracks.isEmpty() && morphs.isEmpty()) {
                continue;
            }

            long start = (long) prop(stack, "LocalStart", 0)[0];
            long stop = (long) prop(stack, "LocalStop", 0)[0];

            if (stop <= start) {
                start = first;
                stop = last;
            }
            if (stop <= start) {
                stop = start + (long) (SECOND / RATE);
            }

            String name = name(stack);
            name = name.substring(name.lastIndexOf('|') + 1);

            if (name.isEmpty()) {
                name = "animation";
            }
            while (model.motions.containsKey(name)) {
                name = name + "_";
            }

            Model.Motion motion = new Model.Motion(name);
            motion.duration = (float) ((stop - start) / SECOND);

            for (long id : order) {
                Track track = tracks.get(id);

                if (track != null) {
                    sampleTrack(model, motion, id, track, start, stop);
                }
            }

            sampleMorphs(model, motion, morphs, start, stop);
            model.motions.put(name, motion);
        }
    }

    private void sampleTrack(Model model, Model.Motion motion, long id, Track track, long start, long stop) {
        List<Curve> all = new ArrayList<>();

        for (Curve[] curves : track.curves) {
            for (int i = 0; curves != null && i < 3; i++) {
                if (curves[i] != null) {
                    all.add(curves[i]);
                }
            }
        }

        long[] times = samples(all, start, stop);
        Transform transform = transforms.get(id);
        int node = nodeOf.get(id);
        Model.Joint rest = model.nodes.get(node);
        Model.Joint pose = new Model.Joint();
        float[] t = new float[times.length * 3];
        float[] r = new float[times.length * 4];
        float[] s = new float[times.length * 3];
        float[] seconds = new float[times.length];

        for (int i = 0; i < times.length; i++) {
            double[] tt = values(track.curves[0], transform.t, times[i]);
            double[] rr = values(track.curves[1], transform.r, times[i]);
            double[] ss = values(track.curves[2], transform.s, times[i]);

            Gltf.split(floats(transform.matrix(tt, rr, ss)), pose);
            seconds[i] = (float) ((times[i] - start) / SECOND);
            System.arraycopy(pose.t, 0, t, i * 3, 3);
            System.arraycopy(pose.s, 0, s, i * 3, 3);

            if (i > 0) {
                float dot = r[i * 4 - 4] * pose.r[0] + r[i * 4 - 3] * pose.r[1] + r[i * 4 - 2] * pose.r[2]
                        + r[i * 4 - 1] * pose.r[3];

                if (dot < 0.0f) {
                    for (int k = 0; k < 4; k++) {
                        pose.r[k] = -pose.r[k];
                    }
                }
            }
            System.arraycopy(pose.r, 0, r, i * 4, 4);
        }

        channel(motion, node, Model.TRANSLATION, seconds, t, rest.t);
        channel(motion, node, Model.ROTATION, seconds, r, rest.r);
        channel(motion, node, Model.SCALE, seconds, s, rest.s);
    }

    private void sampleMorphs(Model model, Model.Motion motion, Map<Long, Curve> morphs, long start, long stop) {
        Map<Integer, List<Curve>> groups = new HashMap<>();

        for (Map.Entry<Long, Curve> entry : morphs.entrySet()) {
            groups.computeIfAbsent(shapeTargets.get(entry.getKey())[0], key -> new ArrayList<>()).add(entry.getValue());
        }

        for (Map.Entry<Integer, List<Curve>> group : groups.entrySet()) {
            int g = group.getKey();
            float[] defaults = model.morphDefaults.get(g);
            Curve[] byTarget = new Curve[defaults.length];

            for (Map.Entry<Long, Curve> entry : morphs.entrySet()) {
                int[] target = shapeTargets.get(entry.getKey());

                if (target[0] == g) {
                    byTarget[target[1]] = entry.getValue();
                }
            }

            long[] times = samples(group.getValue(), start, stop);
            Model.Channel channel = new Model.Channel();
            channel.node = g;
            channel.path = Model.WEIGHTS;
            channel.times = new float[times.length];
            channel.values = new float[times.length * defaults.length];

            for (int i = 0; i < times.length; i++) {
                channel.times[i] = (float) ((times[i] - start) / SECOND);

                for (int k = 0; k < defaults.length; k++) {
                    channel.values[i * defaults.length + k] = byTarget[k] == null ? defaults[k]
                            : byTarget[k].at(times[i]) / 100.0f;
                }
            }
            motion.channels.add(channel);
        }
    }

    private static void channel(Model.Motion motion, int node, int path, float[] times, float[] values, float[] rest) {
        int width = rest.length;
        boolean moves = false;

        for (int i = 0; i < values.length && !moves; i++) {
            moves = Math.abs(values[i] - rest[i % width]) > 1e-5f;
        }
        if (!moves && path != Model.ROTATION) {
            return;
        }

        Model.Channel channel = new Model.Channel();
        channel.node = node;
        channel.path = path;
        channel.interpolation = Model.LINEAR;
        channel.times = times;
        channel.values = values;
        motion.channels.add(channel);
    }

    private static long[] samples(List<Curve> curves, long start, long stop) {
        int total = 2;

        for (Curve curve : curves) {
            total += curve.times.length;
        }

        long[] keys = new long[total];
        int n = 0;
        keys[n++] = start;
        keys[n++] = stop;

        for (Curve curve : curves) {
            for (long time : curve.times) {
                if (time > start && time < stop) {
                    keys[n++] = time;
                }
            }
        }

        Arrays.sort(keys, 0, n);
        long step = (long) (SECOND / RATE);
        long[] out = new long[Math.max(n * 2, 16)];
        int m = 0;

        for (int i = 0; i < n; i++) {
            if (m > 0 && keys[i] == out[m - 1]) {
                continue;
            }
            if (m > 0) {
                long gap = keys[i] - out[m - 1];
                int extra = (int) Math.min((gap - 1) / step, 100000);

                for (int k = 1; k <= extra; k++) {
                    if (m + 1 >= out.length) {
                        out = Arrays.copyOf(out, out.length * 2);
                    }
                    out[m] = out[m - 1] + gap / (extra + 1);
                    m++;
                }
            }
            if (m >= out.length) {
                out = Arrays.copyOf(out, out.length * 2);
            }
            out[m++] = keys[i];
        }
        return Arrays.copyOf(out, m);
    }

    private static double[] values(Curve[] curves, double[] rest, long time) {
        if (curves == null) {
            return rest;
        }

        double[] out = rest.clone();

        for (int i = 0; i < 3; i++) {
            if (curves[i] != null) {
                out[i] = curves[i].at(time);
            }
        }
        return out;
    }

    private static Curve curve(FbxFile.Node node) {
        long[] times = node.longs("KeyTime");
        double[] values = node.doubles("KeyValueFloat");

        if (times == null || values == null || times.length == 0 || values.length < times.length) {
            return null;
        }

        Curve curve = new Curve();
        curve.times = times;
        curve.values = new float[times.length];
        curve.flags = new int[times.length];
        curve.slopes = new float[times.length * 2];

        for (int i = 0; i < times.length; i++) {
            curve.values[i] = (float) values[i];
            curve.flags[i] = 0x04;
        }

        int[] flags = node.ints("KeyAttrFlags");
        double[] data = node.doubles("KeyAttrDataFloat");
        int[] counts = node.ints("KeyAttrRefCount");

        if (flags != null && counts != null) {
            int key = 0;

            for (int group = 0; group < Math.min(flags.length, counts.length); group++) {
                for (int k = 0; k < counts[group] && key < times.length; k++, key++) {
                    curve.flags[key] = flags[group];

                    if (data != null && group * 4 + 1 < data.length) {
                        curve.slopes[key * 2] = (float) data[group * 4];
                        curve.slopes[key * 2 + 1] = (float) data[group * 4 + 1];
                    }
                }
            }
        }
        return curve;
    }

    private void measure(Model model) {
        float[] world = Actor.restWorld(model);
        float[] low = { Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE };
        float[] high = { -Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE };
        float[] matrix = new float[16];

        for (Model.Part part : model.parts) {
            float[] v = part.mesh.verts;
            float[][] skin = skinning.get(part);
            Model.SkinData data = part.skin >= 0 ? model.skins.get(part.skin) : null;

            for (int i = 0, vertex = 0; i < v.length; i += Mesh.STRIDE, vertex++) {
                if (data != null && skin != null) {
                    int best = 0;

                    for (int k = 1; k < 4; k++) {
                        if (skin[1][vertex * 4 + k] > skin[1][vertex * 4 + best]) {
                            best = k;
                        }
                    }

                    int joint = (int) skin[0][vertex * 4 + best];
                    Quat.multiply(world, data.joints[joint] * 16, data.inverseBind, joint * 16, matrix, 0);
                } else {
                    System.arraycopy(world, part.node * 16, matrix, 0, 16);
                }

                float x = v[i], y = v[i + 1], z = v[i + 2];
                float wx = matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12];
                float wy = matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13];
                float wz = matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14];

                low[0] = Math.min(low[0], wx);
                low[1] = Math.min(low[1], wy);
                low[2] = Math.min(low[2], wz);
                high[0] = Math.max(high[0], wx);
                high[1] = Math.max(high[1], wy);
                high[2] = Math.max(high[2], wz);
            }
        }

        if (low[0] <= high[0]) {
            model.low = new Vertex(low[0], low[1], low[2]);
            model.high = new Vertex(high[0], high[1], high[2]);
        }
    }

    private List<Long> linked(long parent, String kind) {
        List<Long> found = new ArrayList<>();

        for (Link link : children.getOrDefault(parent, List.of())) {
            FbxFile.Node object = objects.get(link.id);

            if (object != null && object.name.equals(kind) && link.property == null) {
                found.add(link.id);
            }
        }
        return found;
    }

    private static int element(String mapping, String reference, int[] index, int polygonVertex, int point, int polygon) {
        int at = switch (mapping) {
            case "ByVertice", "ByVertex" -> point;
            case "ByPolygon" -> polygon;
            case "AllSame" -> 0;
            default -> polygonVertex;
        };

        if (reference.startsWith("Index") && index != null) {
            return at < index.length ? index[at] : -1;
        }
        return at;
    }

    static int triangulate(double[] points, int[] ring, int n, int[] out) {
        if (n == 3) {
            out[0] = 0;
            out[1] = 1;
            out[2] = 2;
            return 3;
        }

        double nx = 0, ny = 0, nz = 0;

        for (int i = 0; i < n; i++) {
            int a = ring[i] * 3;
            int b = ring[(i + 1) % n] * 3;
            nx += (points[a + 1] - points[b + 1]) * (points[a + 2] + points[b + 2]);
            ny += (points[a + 2] - points[b + 2]) * (points[a] + points[b]);
            nz += (points[a] - points[b]) * (points[a + 1] + points[b + 1]);
        }

        int drop = Math.abs(nx) > Math.abs(ny) ? (Math.abs(nx) > Math.abs(nz) ? 0 : 2) : (Math.abs(ny) > Math.abs(nz) ? 1 : 2);
        double sign = (drop == 0 ? nx : drop == 1 ? ny : nz) < 0 ? -1.0 : 1.0;
        int ua = (drop + 1) % 3;
        int va = (drop + 2) % 3;
        double[] u = new double[n];
        double[] v = new double[n];
        int[] left = new int[n];

        for (int i = 0; i < n; i++) {
            u[i] = points[ring[i] * 3 + ua];
            v[i] = points[ring[i] * 3 + va] * sign;
            left[i] = i;
        }

        int remaining = n;
        int made = 0;
        int guard = 0;

        while (remaining > 3 && guard++ < n * n) {
            boolean clipped = false;

            for (int i = 0; i < remaining; i++) {
                int a = left[(i + remaining - 1) % remaining];
                int b = left[i];
                int c = left[(i + 1) % remaining];
                double cross = (u[b] - u[a]) * (v[c] - v[a]) - (v[b] - v[a]) * (u[c] - u[a]);

                if (cross <= 0.0) {
                    continue;
                }

                boolean inside = false;

                for (int k = 0; k < remaining && !inside; k++) {
                    int p = left[k];

                    if (p != a && p != b && p != c) {
                        inside = side(u, v, a, b, p) >= 0 && side(u, v, b, c, p) >= 0 && side(u, v, c, a, p) >= 0;
                    }
                }
                if (inside) {
                    continue;
                }

                out[made++] = a;
                out[made++] = b;
                out[made++] = c;
                System.arraycopy(left, i + 1, left, i, remaining - i - 1);
                remaining--;
                clipped = true;
                break;
            }

            if (!clipped) {
                break;
            }
        }

        for (int i = 1; i + 1 < remaining; i++) {
            out[made++] = left[0];
            out[made++] = left[i];
            out[made++] = left[i + 1];
        }
        return made;
    }

    private static double side(double[] u, double[] v, int a, int b, int p) {
        return (u[b] - u[a]) * (v[p] - v[a]) - (v[b] - v[a]) * (u[p] - u[a]);
    }

    static String name(FbxFile.Node object) {
        String full = object.text(1);
        int split = full.indexOf("::");
        return split < 0 ? full : full.substring(split + 2);
    }

    static double[] prop(FbxFile.Node object, String name, double... fallback) {
        FbxFile.Node list = object.child("Properties70");

        if (list != null) {
            for (FbxFile.Node p : list.children) {
                if (p.text(0).equals(name)) {
                    double[] out = fallback.clone();

                    for (int i = 0; i < out.length; i++) {
                        out[i] = p.number(4 + i, fallback[i]);
                    }
                    return out;
                }
            }
        }
        return fallback.clone();
    }

    private static double[] suffix(FbxFile.Node object, String ending) {
        FbxFile.Node list = object.child("Properties70");

        if (list == null) {
            return null;
        }

        for (FbxFile.Node p : list.children) {
            String name = p.text(0).toLowerCase(Locale.ROOT);

            if (name.endsWith("|" + ending) && p.value(4) instanceof Number) {
                double[] out = new double[3];

                for (int i = 0; i < 3; i++) {
                    out[i] = p.number(4 + i, p.number(4, 0));
                }
                return out;
            }
        }
        return null;
    }

    private static double[] geometric(FbxFile.Node model) {
        double[] t = prop(model, "GeometricTranslation", 0, 0, 0);
        double[] r = prop(model, "GeometricRotation", 0, 0, 0);
        double[] s = prop(model, "GeometricScaling", 1, 1, 1);

        if (t[0] == 0 && t[1] == 0 && t[2] == 0 && r[0] == 0 && r[1] == 0 && r[2] == 0 && s[0] == 1 && s[1] == 1 && s[2] == 1) {
            return null;
        }
        return multiply(multiply(translation(t), euler(r, 0)), scaling(s));
    }

    private static float gamma(double linear) {
        return (float) Math.pow(Math.max(linear, 0.0), 1.0 / 2.2);
    }

    private static void transformPoint(double[] m, double[] in, int at, double[] out, int to, double w) {
        double x = in[at], y = in[at + 1], z = in[at + 2];
        out[to] = m[0] * x + m[4] * y + m[8] * z + m[12] * w;
        out[to + 1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w;
        out[to + 2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w;
    }

    private static double[] direction(double[] inverse, double[] d) {
        double x = inverse[0] * d[0] + inverse[1] * d[1] + inverse[2] * d[2];
        double y = inverse[4] * d[0] + inverse[5] * d[1] + inverse[6] * d[2];
        double z = inverse[8] * d[0] + inverse[9] * d[1] + inverse[10] * d[2];
        double length = Math.sqrt(x * x + y * y + z * z);
        return length < 1e-12 ? d : new double[] { x / length, y / length, z / length };
    }

    static double[] identity() {
        double[] m = new double[16];
        m[0] = m[5] = m[10] = m[15] = 1.0;
        return m;
    }

    static double[] multiply(double[] a, double[] b) {
        double[] out = new double[16];

        for (int c = 0; c < 4; c++) {
            for (int r = 0; r < 4; r++) {
                out[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
            }
        }
        return out;
    }

    private static double[] translation(double[] t) {
        double[] m = identity();
        m[12] = t[0];
        m[13] = t[1];
        m[14] = t[2];
        return m;
    }

    private static double[] scaling(double[] s) {
        double[] m = identity();
        m[0] = s[0];
        m[5] = s[1];
        m[10] = s[2];
        return m;
    }

    private static double[] negate(double[] v) {
        return new double[] { -v[0], -v[1], -v[2] };
    }

    static double[] euler(double[] degrees, int order) {
        double[] x = axis(0, degrees[0]);
        double[] y = axis(1, degrees[1]);
        double[] z = axis(2, degrees[2]);

        return switch (order) {
            case 1 -> multiply(y, multiply(z, x));
            case 2 -> multiply(x, multiply(z, y));
            case 3 -> multiply(z, multiply(x, y));
            case 4 -> multiply(y, multiply(x, z));
            case 5 -> multiply(x, multiply(y, z));
            default -> multiply(z, multiply(y, x));
        };
    }

    private static double[] axis(int axis, double degrees) {
        double[] m = identity();

        if (degrees == 0.0) {
            return m;
        }

        double c = Math.cos(Math.toRadians(degrees));
        double s = Math.sin(Math.toRadians(degrees));
        int a = (axis + 1) % 3;
        int b = (axis + 2) % 3;

        m[a * 4 + a] = c;
        m[a * 4 + b] = s;
        m[b * 4 + a] = -s;
        m[b * 4 + b] = c;
        return m;
    }

    static double[] invert(double[] m) {
        double a = m[0], b = m[4], c = m[8];
        double d = m[1], e = m[5], f = m[9];
        double g = m[2], h = m[6], i = m[10];
        double det = a * (e * i - f * h) - b * (d * i - f * g) + c * (d * h - e * g);

        if (Math.abs(det) < 1e-30) {
            return identity();
        }

        double k = 1.0 / det;
        double[] out = new double[16];

        out[0] = (e * i - f * h) * k;
        out[4] = (c * h - b * i) * k;
        out[8] = (b * f - c * e) * k;
        out[1] = (f * g - d * i) * k;
        out[5] = (a * i - c * g) * k;
        out[9] = (c * d - a * f) * k;
        out[2] = (d * h - e * g) * k;
        out[6] = (b * g - a * h) * k;
        out[10] = (a * e - b * d) * k;
        out[12] = -(out[0] * m[12] + out[4] * m[13] + out[8] * m[14]);
        out[13] = -(out[1] * m[12] + out[5] * m[13] + out[9] * m[14]);
        out[14] = -(out[2] * m[12] + out[6] * m[13] + out[10] * m[14]);
        out[15] = 1.0;
        return out;
    }

    private static double determinant(double[] m) {
        return m[0] * (m[5] * m[10] - m[9] * m[6]) - m[4] * (m[1] * m[10] - m[9] * m[2]) + m[8] * (m[1] * m[6] - m[5] * m[2]);
    }

    private static float[] floats(double[] m) {
        float[] out = new float[m.length];

        for (int i = 0; i < m.length; i++) {
            out[i] = (float) m[i];
        }
        return out;
    }
}
