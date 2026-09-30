package com.example.engine.assets;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.example.engine.jobs.Jobs;
import com.example.engine.mesh.Mesh;
import com.example.engine.model.Model;
import com.example.engine.render.Bitmap;
import com.example.engine.render.TextureCache;
import com.example.engine.render.TextureData;
import com.example.engine.render.Textures;
import com.example.engine.scene.Material;
import com.example.engine.scene.Node;
import com.example.engine.scene.Scene;
import com.example.engine.terrain.Terrain;
import com.example.engine.world.World;
import com.example.engine.world.WorldFile;

public final class AssetBaker {
    private final Path output;
    private final List<String> problems = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private final Map<String, Wanted> textures = new LinkedHashMap<>();
    private final Set<Mesh> meshes = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Terrain> grounds = new ArrayList<>();

    private static final class Wanted {
        final String key;
        final TextureData.Kind kind;
        final Supplier<Bitmap> source;
        final String[] resources;

        Wanted(String key, TextureData.Kind kind, Supplier<Bitmap> source, String[] resources) {
            this.key = key;
            this.kind = kind;
            this.source = source;
            this.resources = resources;
        }
    }

    public AssetBaker(Path output) {
        this.output = output;
    }

    public static void main(String[] args) {
        Path output = Paths.get(args.length > 0 ? args[0] : "target/classes/baked");
        long started = System.nanoTime();
        AssetBaker baker = new AssetBaker(output);
        boolean fine = baker.run();

        System.out.printf("Backen fertig in %.1f s: %s%n", (System.nanoTime() - started) / 1e9, output.toAbsolutePath());

        if (!fine) {
            throw new IllegalStateException(baker.problems().size() + " Fehler beim Backen");
        }
    }

    public boolean run() {
        checkLanguages();

        for (String name : Resources.list("/models")) {
            checkModel("/models/" + name);
        }
        for (String name : Resources.list("/worlds")) {
            if (name.endsWith(".world")) {
                checkWorld(name.substring(0, name.length() - 6));
            }
        }

        for (String name : Resources.list("/ui")) {
            if (name.endsWith(".ui")) {
                checkLayout(name.substring(0, name.length() - 3));
            }
        }

        bakeTextures();
        bakeMeshes();
        writeManifest();

        for (String note : notes) {
            System.out.println(note);
        }
        for (String problem : problems) {
            System.err.println("Fehler: " + problem);
        }
        return problems.isEmpty();
    }

    public List<String> problems() {
        return problems;
    }

    public List<String> notes() {
        return notes;
    }

    public int textures() {
        return textures.size();
    }

    public int meshes() {
        return meshes.size();
    }

    void checkWorld(String name) {
        try {
            Scene scene = new Scene();
            World world = new World(scene);
            new WorldFile().load(world, name);
            int before = textures.size();

            for (Node node : scene.nodes()) {
                collect(node.material);

                if (node.mesh != null) {
                    meshes.add(node.mesh);
                }
            }
            if (scene.terrain != null && !scene.terrain.layers().isEmpty()) {
                grounds.add(scene.terrain);
            }
            notes.add(String.format("Welt %-12s %5d Teile, %3d neue Texturen", name, scene.nodes().size(),
                    textures.size() - before));
        } catch (RuntimeException failure) {
            problems.add("Welt " + name + ": " + failure.getMessage());
        }
    }

    void checkLayout(String name) {
        try {
            com.example.engine.ui.UiDocument document = com.example.engine.ui.UiDocument.load(name);
            notes.add(String.format("Oberfläche %-10s %4d Teile", name, document.elements.size()));
        } catch (RuntimeException failure) {
            problems.add("Oberfläche " + name + ": " + failure.getMessage());
        }
    }

    void checkModel(String resource) {
        String lower = resource.toLowerCase(java.util.Locale.ROOT);

        if (!lower.endsWith(".glb") && !lower.endsWith(".gltf") && !lower.endsWith(".obj") && !lower.endsWith(".fbx")) {
            return;
        }

        try {
            if (resource.endsWith(".obj")) {
                Mesh.loadObj(resource);
            } else {
                Model.load(resource);
            }
        } catch (RuntimeException failure) {
            problems.add("Modell " + resource + ": " + failure.getMessage());
        }
    }

    void checkLanguages() {
        Map<String, Map<String, Properties>> bundles = new TreeMap<>();

        for (String file : Resources.list("/lang")) {
            int split = file.lastIndexOf('_');

            if (!file.endsWith(".properties") || split < 0) {
                continue;
            }

            String bundle = file.substring(0, split);
            String code = file.substring(split + 1, file.length() - ".properties".length());
            bundles.computeIfAbsent(bundle, key -> new TreeMap<>()).put(code, properties("/lang/" + file));
        }

        for (Map.Entry<String, Map<String, Properties>> bundle : bundles.entrySet()) {
            Set<String> all = new TreeSet<>();

            for (Properties texts : bundle.getValue().values()) {
                all.addAll(texts.stringPropertyNames());
            }
            for (Map.Entry<String, Properties> language : bundle.getValue().entrySet()) {
                for (String key : all) {
                    if (!language.getValue().containsKey(key)) {
                        problems.add("Sprache " + bundle.getKey() + "_" + language.getKey() + ": es fehlt " + key);
                    }
                }
            }
            notes.add(String.format("Sprache %-10s %4d Texte in %d Sprachen", bundle.getKey(), all.size(),
                    bundle.getValue().size()));
        }
    }

    private void collect(Material material) {
        Textures.wanted(material, (key, kind, source, resources) -> {
            String fingerprint = TextureCache.fingerprint(key, kind, true, resources);
            textures.putIfAbsent(fingerprint, new Wanted(key, kind, source, resources));
        });
    }

    private void bakeTextures() {
        TextureCache cache = new TextureCache(output.resolve("texturen"));
        List<Map.Entry<String, Wanted>> jobs = new ArrayList<>(textures.entrySet());
        AtomicInteger made = new AtomicInteger();
        AtomicInteger kept = new AtomicInteger();
        List<String> failed = Collections.synchronizedList(new ArrayList<>());

        Jobs.parallel(jobs.size(), 1, (from, to) -> {
            for (int i = from; i < to; i++) {
                String fingerprint = jobs.get(i).getKey();
                Wanted wanted = jobs.get(i).getValue();

                if (Files.isRegularFile(output.resolve("texturen").resolve(fingerprint + ".tex"))) {
                    kept.incrementAndGet();
                    continue;
                }

                try {
                    TextureData data = TextureData.prepare(wanted.source.get(), wanted.kind, true);

                    if (cache.save(fingerprint, data)) {
                        made.incrementAndGet();
                    } else {
                        failed.add("Textur " + wanted.key + ": nicht speicherbar");
                    }
                } catch (RuntimeException failure) {
                    failed.add("Textur " + wanted.key + ": " + failure.getMessage());
                }
            }
        });

        Jobs.parallel(grounds.size(), 1, (from, to) -> {
            for (int i = from; i < to; i++) {
                try {
                    Textures.bakeGround(grounds.get(i), cache);
                } catch (RuntimeException failure) {
                    failed.add("Boden: " + failure.getMessage());
                }
            }
        });

        problems.addAll(failed);
        notes.add(String.format("Texturen %d neu komprimiert, %d schon aktuell, %d Boeden", made.get(), kept.get(),
                grounds.size()));
    }

    private void bakeMeshes() {
        Path saved = Baked.into();
        Baked.into(output);

        try {
            Mesh.prepare(new ArrayList<>(meshes));
        } finally {
            Baked.into(saved);
        }
        notes.add(String.format("Stufen fuer %d Netze vorbereitet", meshes.size()));
    }

    private void writeManifest() {
        StringBuilder text = new StringBuilder("# Vorgebackene Daten, erzeugt vom AssetBaker\n");

        try {
            Files.createDirectories(output);

            try (Stream<Path> files = Files.walk(output)) {
                files.filter(Files::isRegularFile).filter(file -> !file.getFileName().toString().equals("inhalt.txt"))
                        .sorted().forEach(file -> {
                            try {
                                text.append(output.relativize(file).toString().replace('\\', '/')).append(' ')
                                        .append(Files.size(file)).append('\n');
                            } catch (IOException unreadable) {
                                problems.add("Datei " + file + ": " + unreadable.getMessage());
                            }
                        });
            }
            Files.writeString(output.resolve("inhalt.txt"), text.toString(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            problems.add("Verzeichnis " + output + ": " + failure.getMessage());
        }
    }

    private Properties properties(String resource) {
        Properties texts = new Properties();

        try (InputStream in = Resources.open(resource)) {
            if (in != null) {
                texts.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException failure) {
            problems.add("Sprache " + resource + ": " + failure.getMessage());
        }
        return texts;
    }
}
