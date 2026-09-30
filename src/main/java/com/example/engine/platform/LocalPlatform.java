package com.example.engine.platform;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.example.engine.assets.Resources;

public final class LocalPlatform extends Platform {
    private final Path folder;
    private final Local achievements;
    private final Folder cloud;
    private final Mods workshop;

    public LocalPlatform(Path folder) {
        this.folder = folder;
        super.folder = folder;
        this.achievements = new Local(folder.resolve("erfolge.txt"));
        this.cloud = new Folder(folder.resolve("cloud"));
        this.workshop = new Mods(folder.resolve("mods"));
    }

    static Path defaultFolder() {
        if (Boolean.getBoolean("agej.installiert")) {
            return Paths.get(System.getProperty("user.home"), ".agej", "profil");
        }
        return Paths.get("profil");
    }

    @Override
    public String name() {
        return "Lokal";
    }

    @Override
    public String user() {
        return System.getProperty("user.name", "Spieler");
    }

    @Override
    public String userId() {
        return "lokal:" + user();
    }

    @Override
    public String language() {
        return Locale.getDefault().getLanguage();
    }

    @Override
    public Achievements achievements() {
        return achievements;
    }

    @Override
    public Cloud cloud() {
        return cloud;
    }

    @Override
    public Workshop workshop() {
        return workshop;
    }

    public Path folder() {
        return folder;
    }

    @Override
    public void update(float dt) {
        achievements.tick(dt);
    }

    @Override
    public void close() {
        achievements.store();
    }

    static final class Local implements Achievements {
        private final Path file;
        private final Map<String, String> values = new LinkedHashMap<>();
        private final Map<String, String[]> rules = new LinkedHashMap<>();
        private final List<Consumer<String>> listeners = new ArrayList<>();
        private boolean dirty;
        private float timer;

        Local(Path file) {
            this.file = file;

            try {
                if (Files.isRegularFile(file)) {
                    for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                        int space = line.indexOf(' ');

                        if (space > 0) {
                            values.put(line.substring(0, space), line.substring(space + 1).trim());
                        }
                    }
                }
                if (Resources.exists("/erfolge.cfg")) {
                    for (String line : new String(Resources.read("/erfolge.cfg"), StandardCharsets.UTF_8).split("\\R")) {
                        String[] w = line.trim().split("\\s+");

                        if (w.length >= 4 && w[0].equals("erfolg")) {
                            rules.put(w[1], new String[] { w[2], w[3] });
                        } else if (w.length >= 2 && w[0].equals("erfolg")) {
                            rules.put(w[1], null);
                        }
                    }
                }
            } catch (IOException failure) {
                System.err.println("Erfolge nicht lesbar: " + failure.getMessage());
            }
        }

        @Override
        public boolean unlock(String id) {
            if (unlocked(id)) {
                return false;
            }

            values.put("erfolg." + id, String.valueOf(System.currentTimeMillis() / 1000L));
            dirty = true;

            for (Consumer<String> listener : listeners) {
                listener.accept(id);
            }
            return true;
        }

        @Override
        public boolean unlocked(String id) {
            return values.containsKey("erfolg." + id);
        }

        @Override
        public void clear(String id) {
            if (values.remove("erfolg." + id) != null) {
                dirty = true;
            }
        }

        @Override
        public void progress(String id, int current, int max) {
            if (max > 0 && current >= max) {
                unlock(id);
            }
        }

        @Override
        public void stat(String name, int value) {
            values.put("wert." + name, String.valueOf(value));
            dirty = true;
            check(name, value);
        }

        @Override
        public void stat(String name, float value) {
            values.put("wert." + name, String.valueOf(value));
            dirty = true;
            check(name, value);
        }

        @Override
        public int statInt(String name) {
            return Math.round(statFloat(name));
        }

        @Override
        public float statFloat(String name) {
            try {
                return Float.parseFloat(values.getOrDefault("wert." + name, "0"));
            } catch (NumberFormatException broken) {
                return 0.0f;
            }
        }

        @Override
        public void store() {
            if (!dirty) {
                return;
            }

            StringBuilder text = new StringBuilder();

            for (Map.Entry<String, String> entry : values.entrySet()) {
                text.append(entry.getKey()).append(' ').append(entry.getValue()).append('\n');
            }

            try {
                Files.createDirectories(file.getParent());
                Path temporary = file.resolveSibling(file.getFileName() + ".neu");
                Files.writeString(temporary, text, StandardCharsets.UTF_8);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                dirty = false;
            } catch (IOException failure) {
                System.err.println("Erfolge nicht gespeichert: " + failure.getMessage());
            }
        }

        @Override
        public List<String> all() {
            List<String> ids = new ArrayList<>(rules.keySet());

            for (String key : values.keySet()) {
                if (key.startsWith("erfolg.") && !ids.contains(key.substring(7))) {
                    ids.add(key.substring(7));
                }
            }
            return ids;
        }

        @Override
        public void onUnlock(Consumer<String> listener) {
            listeners.add(listener);
        }

        void tick(float dt) {
            timer += dt;

            if (dirty && timer > 10.0f) {
                timer = 0.0f;
                store();
            }
        }

        private void check(String stat, float value) {
            for (Map.Entry<String, String[]> rule : rules.entrySet()) {
                String[] need = rule.getValue();

                if (need != null && need[0].equals(stat)) {
                    try {
                        if (value >= Float.parseFloat(need[1])) {
                            unlock(rule.getKey());
                        }
                    } catch (NumberFormatException broken) {
                        continue;
                    }
                }
            }
        }
    }

    static final class Folder implements Cloud {
        private final Path folder;

        Folder(Path folder) {
            this.folder = folder;
        }

        @Override
        public boolean enabled() {
            return true;
        }

        @Override
        public boolean write(String name, byte[] data) {
            Path file = file(name);

            if (file == null) {
                return false;
            }

            try {
                Files.createDirectories(folder);
                Path temporary = file.resolveSibling(file.getFileName() + ".neu");
                Files.write(temporary, data);
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
                return true;
            } catch (IOException failure) {
                return false;
            }
        }

        @Override
        public byte[] read(String name) {
            Path file = file(name);

            try {
                return file != null && Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
            } catch (IOException failure) {
                return null;
            }
        }

        @Override
        public boolean exists(String name) {
            Path file = file(name);
            return file != null && Files.isRegularFile(file);
        }

        @Override
        public boolean delete(String name) {
            Path file = file(name);

            try {
                return file != null && Files.deleteIfExists(file);
            } catch (IOException failure) {
                return false;
            }
        }

        @Override
        public long modified(String name) {
            Path file = file(name);

            try {
                return file != null && Files.isRegularFile(file) ? Files.getLastModifiedTime(file).toMillis() / 1000L : 0L;
            } catch (IOException failure) {
                return 0L;
            }
        }

        @Override
        public List<String> files() {
            List<String> names = new ArrayList<>();

            if (Files.isDirectory(folder)) {
                try (Stream<Path> all = Files.list(folder)) {
                    all.filter(Files::isRegularFile).map(p -> p.getFileName().toString())
                            .filter(n -> !n.endsWith(".neu")).sorted().forEach(names::add);
                } catch (IOException failure) {
                    return names;
                }
            }
            return names;
        }

        private Path file(String name) {
            if (name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")) {
                return null;
            }
            return folder.resolve(name);
        }
    }

    static final class Mods implements Workshop {
        private final Path folder;

        Mods(Path folder) {
            this.folder = folder;
        }

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public List<Item> installed() {
            List<Item> items = new ArrayList<>();

            if (!Files.isDirectory(folder)) {
                return items;
            }

            try (Stream<Path> all = Files.list(folder)) {
                all.filter(Files::isDirectory).sorted().forEach(dir -> {
                    String title = dir.getFileName().toString();
                    Path about = dir.resolve("mod.txt");

                    try {
                        if (Files.isRegularFile(about)) {
                            String first = Files.readAllLines(about, StandardCharsets.UTF_8).stream().findFirst().orElse("");
                            title = first.isBlank() ? title : first.trim();
                        }
                        items.add(new Item(Integer.toUnsignedLong(dir.getFileName().toString().hashCode()), title, dir,
                                Files.getLastModifiedTime(dir).toMillis() / 1000L));
                    } catch (IOException unreadable) {
                        return;
                    }
                });
            } catch (IOException failure) {
                return items;
            }
            return items;
        }

        @Override
        public Upload publish(Publish what) {
            Upload upload = new Upload();

            try {
                String name = what.title.replaceAll("[^A-Za-z0-9_-]+", "_");
                Path target = folder.resolve(name.isEmpty() ? "mod" : name);
                copy(what.folder, target);
                Files.writeString(target.resolve("mod.txt"), what.title + "\n" + what.description + "\n", StandardCharsets.UTF_8);
                upload.id = Integer.toUnsignedLong(target.getFileName().toString().hashCode());
                upload.progress = 1.0f;
                upload.state = Upload.State.DONE;
                upload.message = "lokal in " + target + " abgelegt";
            } catch (IOException | RuntimeException failure) {
                upload.state = Upload.State.FAILED;
                upload.message = String.valueOf(failure.getMessage());
            }
            return upload;
        }

        private static void copy(Path from, Path to) throws IOException {
            try (Stream<Path> all = Files.walk(from)) {
                for (Path source : (Iterable<Path>) all::iterator) {
                    Path target = to.resolve(from.relativize(source).toString());

                    if (Files.isDirectory(source)) {
                        Files.createDirectories(target);
                    } else {
                        Files.createDirectories(target.getParent());
                        Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }
        }
    }
}
