package com.example.engine.tools;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;

import com.example.engine.assets.Resources;

public final class HotReload implements AutoCloseable {
    private static final long QUIET_NANOS = 150_000_000L;

    private final WatchService watcher;
    private final Map<WatchKey, Path> folders = new HashMap<>();
    private final Map<String, Consumer<String>> handlers = new LinkedHashMap<>();
    private final Map<String, Long> pending = new LinkedHashMap<>();
    private final List<String> done = new ArrayList<>();

    private HotReload(WatchService watcher) {
        this.watcher = watcher;
    }

    public static HotReload start() {
        Path root = Resources.source();

        if (root == null || "aus".equals(System.getProperty("agej.neuladen"))) {
            return null;
        }

        try {
            HotReload reload = new HotReload(FileSystems.getDefault().newWatchService());
            reload.watchTree(root);
            return reload;
        } catch (IOException | RuntimeException unsupported) {
            System.err.println("Neuladen nicht moeglich: " + unsupported.getMessage());
            return null;
        }
    }

    public HotReload on(String folder, Consumer<String> handler) {
        handlers.put(folder, handler);
        return this;
    }

    public int folders() {
        return folders.size();
    }

    public List<String> poll() {
        done.clear();
        long now = System.nanoTime();
        WatchKey key;

        while ((key = watcher.poll()) != null) {
            Path folder = folders.get(key);

            for (WatchEvent<?> event : key.pollEvents()) {
                if (folder == null || event.kind() == StandardWatchEventKinds.OVERFLOW) {
                    continue;
                }

                Path file = folder.resolve((Path) event.context());

                if (Files.isDirectory(file)) {
                    if (event.kind() == StandardWatchEventKinds.ENTRY_CREATE) {
                        watchTree(file);
                    }
                    continue;
                }

                String name = Resources.name(file);

                if (name != null && !name.endsWith("~") && !name.endsWith(".part") && !name.endsWith(".tmp")) {
                    pending.put(name, now);
                }
            }

            if (!key.reset()) {
                folders.remove(key);
            }
        }

        if (pending.isEmpty()) {
            return done;
        }

        pending.entrySet().removeIf(entry -> {
            if (now - entry.getValue() < QUIET_NANOS) {
                return false;
            }
            dispatch(entry.getKey());
            return true;
        });
        return done;
    }

    private void dispatch(String resource) {
        for (Map.Entry<String, Consumer<String>> handler : handlers.entrySet()) {
            if (resource.startsWith(handler.getKey())) {
                try {
                    handler.getValue().accept(resource);
                    done.add(resource);
                } catch (RuntimeException failure) {
                    System.err.println("Neuladen fehlgeschlagen fuer " + resource + ": " + failure.getMessage());
                }
                return;
            }
        }
    }

    private void watchTree(Path root) {
        try (Stream<Path> tree = Files.walk(root)) {
            tree.filter(Files::isDirectory).forEach(this::watch);
        } catch (IOException | RuntimeException unreadable) {
            System.err.println("Ordner nicht beobachtbar: " + root);
        }
    }

    private void watch(Path folder) {
        try {
            WatchKey key = folder.register(watcher, StandardWatchEventKinds.ENTRY_CREATE,
                    StandardWatchEventKinds.ENTRY_MODIFY);
            folders.put(key, folder);
        } catch (IOException unwatchable) {
            System.err.println("Ordner nicht beobachtbar: " + folder);
        }
    }

    @Override
    public void close() {
        try {
            watcher.close();
        } catch (IOException ignored) {
            folders.clear();
        }
    }
}
