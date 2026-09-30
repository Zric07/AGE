package com.example.engine.assets;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemAlreadyExistsException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

public final class Resources {
    public static final String BAKED = "/baked/";

    private static volatile Path source = detect();
    private static final List<Path> MOUNTS = new CopyOnWriteArrayList<>();

    private Resources() {
    }

    public static Path source() {
        return source;
    }

    public static void source(Path folder) {
        source = folder != null && Files.isDirectory(folder) ? folder.toAbsolutePath().normalize() : null;
    }

    public static boolean mount(Path folder) {
        if (folder == null || !Files.isDirectory(folder)) {
            return false;
        }

        Path clean = folder.toAbsolutePath().normalize();

        if (MOUNTS.contains(clean)) {
            return false;
        }
        MOUNTS.add(clean);
        return true;
    }

    public static void unmount(Path folder) {
        if (folder != null) {
            MOUNTS.remove(folder.toAbsolutePath().normalize());
        }
    }

    public static List<Path> mounts() {
        return List.copyOf(MOUNTS);
    }

    public static InputStream open(String path) {
        Path file = file(path);

        if (file != null) {
            try {
                return Files.newInputStream(file);
            } catch (IOException unreadable) {
                return Resources.class.getResourceAsStream(absolute(path));
            }
        }
        return Resources.class.getResourceAsStream(absolute(path));
    }

    public static byte[] read(String path) throws IOException {
        try (InputStream in = open(path)) {
            if (in == null) {
                throw new IOException("Datei nicht gefunden: " + path);
            }
            return in.readAllBytes();
        }
    }

    public static boolean exists(String path) {
        return file(path) != null || Resources.class.getResource(absolute(path)) != null;
    }

    public static Path file(String path) {
        if (path == null) {
            return null;
        }

        for (Path mounted : MOUNTS) {
            Path file = mounted.resolve(relative(path)).normalize();

            if (file.startsWith(mounted) && Files.isRegularFile(file)) {
                return file;
            }
        }

        Path folder = source;

        if (folder == null) {
            return null;
        }

        Path file = folder.resolve(relative(path)).normalize();
        return file.startsWith(folder) && Files.isRegularFile(file) ? file : null;
    }

    public static Path target(String path) {
        Path folder = source;
        return folder == null ? null : folder.resolve(relative(path)).normalize();
    }

    public static String name(Path file) {
        Path clean = file.toAbsolutePath().normalize();

        for (Path mounted : MOUNTS) {
            if (clean.startsWith(mounted)) {
                return "/" + mounted.relativize(clean).toString().replace('\\', '/');
            }
        }

        Path folder = source;

        if (folder == null || !file.toAbsolutePath().normalize().startsWith(folder)) {
            return null;
        }
        return "/" + folder.relativize(file.toAbsolutePath().normalize()).toString().replace('\\', '/');
    }

    public static List<String> list(String folder) {
        return scan(folder, false);
    }

    public static List<String> folders(String folder) {
        return scan(folder, true);
    }

    private static List<String> scan(String folder, boolean folders) {
        List<String> names = new ArrayList<>();

        for (Path mounted : MOUNTS) {
            Path extra = mounted.resolve(relative(folder)).normalize();

            try {
                if (extra.startsWith(mounted) && Files.isDirectory(extra)) {
                    collect(extra, names, folders);
                }
            } catch (IOException unreadable) {
                System.err.println("Ordner nicht lesbar: " + extra);
            }
        }

        Path local = source == null ? null : source.resolve(relative(folder));

        try {
            if (local != null && Files.isDirectory(local)) {
                collect(local, names, folders);
            } else {
                URL url = Resources.class.getResource(absolute(folder));

                if (url != null) {
                    URI uri = url.toURI();

                    if (uri.getScheme().equals("jar")) {
                        collect(jar(uri).getPath(absolute(folder)), names, folders);
                    } else {
                        collect(Paths.get(uri), names, folders);
                    }
                }
            }
        } catch (Exception failure) {
            System.err.println("Ordner nicht lesbar: " + folder + " (" + failure.getMessage() + ")");
        }

        List<String> unique = new ArrayList<>(new TreeSet<>(names));
        return unique;
    }

    private static FileSystem jar(URI uri) throws IOException {
        try {
            return FileSystems.newFileSystem(uri, Map.of());
        } catch (FileSystemAlreadyExistsException open) {
            return FileSystems.getFileSystem(uri);
        }
    }

    private static void collect(Path directory, List<String> names, boolean folders) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(folders ? Files::isDirectory : Files::isRegularFile)
                    .forEach(file -> names.add(file.getFileName().toString().replace("/", "")));
        }
    }

    private static String absolute(String path) {
        return path.startsWith("/") ? path : "/" + path;
    }

    private static String relative(String path) {
        return path.startsWith("/") ? path.substring(1) : path;
    }

    private static Path detect() {
        String wanted = System.getProperty("agej.quellen");

        if ("aus".equals(wanted)) {
            return null;
        }

        Path folder = Paths.get(wanted != null ? wanted : "src/main/resources");
        return Files.isDirectory(folder) ? folder.toAbsolutePath().normalize() : null;
    }
}
