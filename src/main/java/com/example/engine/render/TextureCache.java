package com.example.engine.render;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import com.example.engine.assets.Baked;
import com.example.engine.assets.Resources;

public final class TextureCache {
    private static final int MAGIC = 0x41475431;
    private static final int VERSION = 1;

    private final Path folder;

    public TextureCache(Path folder) {
        this.folder = folder;
    }

    public static TextureCache standard() {
        String wanted = System.getProperty("agej.texturen");
        Path base = Baked.cache();
        return new TextureCache(wanted != null ? Paths.get(wanted) : base == null ? null : base.resolve("texturen"));
    }

    public Path folder() {
        return folder;
    }

    public static String fingerprint(String key, TextureData.Kind kind, boolean compress, String... resources) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update((VERSION + "|" + kind + "|" + compress + "|" + key).getBytes(StandardCharsets.UTF_8));

            for (String resource : resources) {
                if (resource == null) {
                    continue;
                }
                digest.update(resource.getBytes(StandardCharsets.UTF_8));

                try (InputStream in = Resources.open(resource)) {
                    if (in != null) {
                        byte[] buffer = new byte[65536];
                        int read;

                        while ((read = in.read(buffer)) > 0) {
                            digest.update(buffer, 0, read);
                        }
                    }
                } catch (IOException ignored) {
                    digest.update((byte) 0);
                }
            }

            StringBuilder hex = new StringBuilder();

            for (byte b : digest.digest()) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    public TextureData load(String fingerprint) {
        Path file = folder == null ? null : folder.resolve(fingerprint + ".tex");
        boolean local = file != null && Files.isRegularFile(file);

        try (InputStream in = local ? Files.newInputStream(file)
                : Resources.open(Resources.BAKED + "texturen/" + fingerprint + ".tex")) {
            TextureData data = in == null ? null : read(in);

            if (data != null) {
                Baked.used(!local);
            }
            return data;
        } catch (IOException | RuntimeException broken) {
            return null;
        }
    }

    private static TextureData read(InputStream stream) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(stream, 1 << 16));

        if (in.readInt() != MAGIC) {
            return null;
        }

        int format = in.readInt();
        boolean srgb = in.readBoolean();
        int width = in.readInt();
        int height = in.readInt();
        int count = in.readInt();

        if (count <= 0 || count > 20 || width <= 0 || height <= 0) {
            return null;
        }

        byte[][] levels = new byte[count][];

        for (int i = 0; i < count; i++) {
            levels[i] = new byte[in.readInt()];
            in.readFully(levels[i]);
        }
        return new TextureData(format, srgb, width, height, levels);
    }

    public boolean save(String fingerprint, TextureData data) {
        if (folder == null) {
            return false;
        }

        try {
            Files.createDirectories(folder);
            Path temporary = Files.createTempFile(folder, fingerprint, ".part");

            try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(temporary), 1 << 16))) {
                out.writeInt(MAGIC);
                out.writeInt(data.format);
                out.writeBoolean(data.srgb);
                out.writeInt(data.width);
                out.writeInt(data.height);
                out.writeInt(data.levels.length);

                for (byte[] level : data.levels) {
                    out.writeInt(level.length);
                    out.write(level);
                }
            }

            Files.move(temporary, folder.resolve(fingerprint + ".tex"), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            Baked.made();
            return true;
        } catch (IOException | RuntimeException failure) {
            return false;
        }
    }
}
