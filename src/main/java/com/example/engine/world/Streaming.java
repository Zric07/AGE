package com.example.engine.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.example.engine.audio.ReverbZone;
import com.example.engine.audio.SoundSpot;
import com.example.engine.math.Vertex;
import com.example.engine.mesh.Mesh;
import com.example.engine.render.Textures;
import com.example.engine.scene.Decal;
import com.example.engine.scene.Light;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;

public final class Streaming {
    static final class Part {
        final List<Node> nodes = new ArrayList<>();
        final List<Light> lights = new ArrayList<>();
        final List<Decal> decals = new ArrayList<>();
        final List<Collider> colliders = new ArrayList<>();
        final List<SoundSpot> sounds = new ArrayList<>();
        final List<ReverbZone> reverbs = new ArrayList<>();
        final List<Mesh> own = new ArrayList<>();
        String error;
    }

    static final class Region {
        final int x;
        final int z;
        Future<Part> loading;
        Part part;

        Region(int x, int z) {
            this.x = x;
            this.z = z;
        }
    }

    public final String folder;
    public final float size;
    public float radius;
    public int attachPerFrame = 1;

    private final Map<String, Mesh> meshes;
    private final Map<String, Material> materials;
    private final Map<Long, Region> regions = new HashMap<>();
    private final List<String> errors = new ArrayList<>();
    private ExecutorService worker;

    public Streaming(String folder, float size, float radius, Map<String, Mesh> meshes,
                     Map<String, Material> materials) {
        this.folder = folder.endsWith("/") ? folder.substring(0, folder.length() - 1) : folder;
        this.size = size;
        this.radius = radius;
        this.meshes = new HashMap<>(meshes);
        this.materials = new HashMap<>(materials);

        for (Mesh mesh : this.meshes.values()) {
            mesh.levels();
            mesh.radius();
        }
    }

    public static String file(String folder, int x, int z) {
        return folder + "/" + x + "_" + z;
    }

    public void update(World world, Vertex eye) {
        if (worker == null) {
            worker = Executors.newSingleThreadExecutor(task -> {
                Thread thread = new Thread(task, "Weltstreaming");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                return thread;
            });
        }

        int cx = (int) Math.floor(eye.x / size);
        int cz = (int) Math.floor(eye.z / size);
        int around = (int) Math.ceil(radius / size);

        for (int ring = 0; ring <= around; ring++) {
            for (int dz = -ring; dz <= ring; dz++) {
                for (int dx = -ring; dx <= ring; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }

                    int x = cx + dx;
                    int z = cz + dz;
                    long key = key(x, z);

                    if (!regions.containsKey(key) && distance(eye, x, z) <= radius) {
                        Region region = new Region(x, z);
                        Scene shared = world.scene;
                        region.loading = worker.submit(() -> load(shared, x, z));
                        regions.put(key, region);
                    }
                }
            }
        }

        int attached = 0;
        Iterator<Region> it = regions.values().iterator();

        while (it.hasNext()) {
            Region region = it.next();

            if (distance(eye, region.x, region.z) > radius + size * 0.5f) {
                if (region.part != null) {
                    detach(world, region.part);
                } else {
                    region.loading.cancel(false);
                }
                it.remove();
                continue;
            }

            if (region.part == null && region.loading.isDone() && attached < attachPerFrame) {
                region.part = collect(region);
                attach(world, region.part);
                attached++;
            }
        }
    }

    public boolean attached(int x, int z) {
        Region region = regions.get(key(x, z));
        return region != null && region.part != null;
    }

    public int regions() {
        return regions.size();
    }

    public int waiting() {
        int count = 0;

        for (Region region : regions.values()) {
            if (region.part == null) {
                count++;
            }
        }
        return count;
    }

    public List<String> errors() {
        return errors;
    }

    public void finish(World world) {
        for (Region region : regions.values()) {
            if (region.part == null) {
                try {
                    region.part = region.loading.get();
                } catch (Exception failure) {
                    region.part = new Part();
                }
                attach(world, region.part);
            }
        }
    }

    public void stop(World world) {
        for (Region region : regions.values()) {
            if (region.part != null) {
                detach(world, region.part);
            } else {
                region.loading.cancel(true);
            }
        }
        regions.clear();

        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }
    }

    private Part load(Scene shared, int x, int z) {
        Part part = new Part();
        Scene scene = new Scene();
        World temporary = new World(scene);
        scene.terrain = shared.terrain;
        scene.waters().addAll(shared.waters());

        WorldFile file = new WorldFile(meshes, materials);

        try {
            if (file.region(temporary, file(folder, x, z))) {
                file.freezeModels();
            }
        } catch (RuntimeException failure) {
            part.error = failure.getMessage();
            return part;
        }

        Set<Mesh> known = new HashSet<>(meshes.values());

        for (Node node : scene.nodes()) {
            if (node.mesh != null) {
                node.mesh.levels();
                node.mesh.radius();
            }
            if (node.material != null) {
                Textures.prefetch(node.material);
            }
        }

        for (Mesh mesh : file.createdMeshes()) {
            if (!known.contains(mesh)) {
                part.own.add(mesh);
            }
        }

        part.nodes.addAll(scene.nodes());
        part.lights.addAll(scene.lights());
        part.decals.addAll(scene.decals());
        part.colliders.addAll(temporary.colliders());
        part.sounds.addAll(temporary.sounds());
        part.reverbs.addAll(temporary.reverbs());
        return part;
    }

    private Part collect(Region region) {
        try {
            return region.loading.get();
        } catch (Exception failure) {
            Part part = new Part();
            part.error = String.valueOf(failure.getMessage());
            return part;
        }
    }

    private void attach(World world, Part part) {
        if (part.error != null) {
            errors.add(part.error);
            System.err.println("Region nicht ladbar: " + part.error);
        }

        world.scene.nodes().addAll(part.nodes);
        world.scene.lights().addAll(part.lights);
        world.scene.decals().addAll(part.decals);
        world.colliders().addAll(part.colliders);
        world.sounds().addAll(part.sounds);
        world.reverbs().addAll(part.reverbs);
    }

    private void detach(World world, Part part) {
        Set<Object> gone = new HashSet<>(part.nodes);
        gone.addAll(part.lights);
        gone.addAll(part.decals);
        gone.addAll(part.colliders);
        gone.addAll(part.sounds);
        gone.addAll(part.reverbs);

        world.scene.nodes().removeIf(gone::contains);
        world.scene.lights().removeIf(gone::contains);
        world.scene.decals().removeIf(gone::contains);
        world.colliders().removeIf(gone::contains);
        world.sounds().removeIf(gone::contains);
        world.reverbs().removeIf(gone::contains);

        for (Mesh mesh : part.own) {
            mesh.destroy();
        }
    }

    private float distance(Vertex eye, int x, int z) {
        float dx = Math.max(Math.max(x * size - eye.x, eye.x - (x + 1) * size), 0.0f);
        float dz = Math.max(Math.max(z * size - eye.z, eye.z - (z + 1) * size), 0.0f);
        return (float) Math.sqrt(dx * dx + dz * dz);
    }

    private static long key(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }
}
