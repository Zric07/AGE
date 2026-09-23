package com.example.engine.render;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL45C;

public final class ShaderCache {
    public static final String FOLDER = "agej.shader";
    private static final int MAGIC = 0x41475331;

    private final Path folder;
    private final String driver;
    private int hits;
    private int misses;

    public ShaderCache(Path folder, String driver) {
        this.folder = folder;
        this.driver = driver;
    }

    public static ShaderCache standard(String driver) {
        String wanted = System.getProperty(FOLDER);
        Path path = wanted != null ? Paths.get(wanted) : Paths.get(System.getProperty("user.home"), ".agej", "shader");
        return new ShaderCache(path, driver);
    }

    public String key(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(driver.getBytes(StandardCharsets.UTF_8));

            for (String part : parts) {
                digest.update((byte) 0);
                digest.update(part.getBytes(StandardCharsets.UTF_8));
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

    public static byte[] pack(int format, byte[] binary) {
        ByteBuffer out = ByteBuffer.allocate(12 + binary.length).order(ByteOrder.LITTLE_ENDIAN);
        out.putInt(MAGIC).putInt(format).putInt(binary.length).put(binary);
        return out.array();
    }

    public static int format(byte[] packed) {
        ByteBuffer in = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN);

        if (packed.length < 12 || in.getInt(0) != MAGIC || in.getInt(8) != packed.length - 12) {
            return -1;
        }
        return in.getInt(4);
    }

    int load(String key) {
        Path file = folder.resolve(key + ".bin");

        if (!Files.isRegularFile(file)) {
            misses++;
            return 0;
        }

        try {
            byte[] packed = Files.readAllBytes(file);
            int format = format(packed);

            if (format < 0) {
                misses++;
                return 0;
            }

            ByteBuffer binary = BufferUtils.createByteBuffer(packed.length - 12);
            binary.put(packed, 12, packed.length - 12).flip();
            int program = GL45C.glCreateProgram();
            GL45C.glProgramBinary(program, format, binary);

            if (GL45C.glGetProgrami(program, GL45C.GL_LINK_STATUS) == GL45C.GL_FALSE) {
                GL45C.glDeleteProgram(program);
                misses++;
                return 0;
            }
            hits++;
            return program;
        } catch (IOException failure) {
            misses++;
            return 0;
        }
    }

    static void prepare(int program) {
        GL45C.glProgramParameteri(program, GL45C.GL_PROGRAM_BINARY_RETRIEVABLE_HINT, GL45C.GL_TRUE);
    }

    void save(String key, int program) {
        int length = GL45C.glGetProgrami(program, GL45C.GL_PROGRAM_BINARY_LENGTH);

        if (length <= 0) {
            return;
        }

        ByteBuffer binary = BufferUtils.createByteBuffer(length);
        int[] written = new int[1];
        int[] format = new int[1];
        GL45C.glGetProgramBinary(program, written, format, binary);
        byte[] bytes = new byte[written[0]];
        binary.get(bytes);

        try {
            Files.createDirectories(folder);
            Path temporary = Files.createTempFile(folder, key, ".tmp");
            Files.write(temporary, pack(format[0], bytes));
            Files.move(temporary, folder.resolve(key + ".bin"), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ignored) {
            return;
        }
    }

    public int hits() {
        return hits;
    }

    public int misses() {
        return misses;
    }
}
