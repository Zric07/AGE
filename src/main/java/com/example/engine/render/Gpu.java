package com.example.engine.render;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

import static org.lwjgl.opengl.GL33.*;

public final class Gpu {
    public static final String FORCE = "agej.gl";

    public final String vendor;
    public final String renderer;
    public final String version;
    public final int major;
    public final int minor;

    public final boolean compute;
    public final boolean indirect;
    public final boolean bufferStorage;
    public final boolean debug;
    public final boolean programBinary;
    public final boolean anisotropy;
    public final boolean compression;
    public final boolean bptc;
    public final int textureUnits;
    public final int combinedUnits;

    private Gpu(String vendor, String renderer, String version, int major, int minor, boolean compute,
                boolean indirect, boolean bufferStorage, boolean debug, boolean programBinary, boolean anisotropy,
                boolean compression, boolean bptc, int textureUnits, int combinedUnits) {
        this.vendor = vendor;
        this.renderer = renderer;
        this.version = version;
        this.major = major;
        this.minor = minor;
        this.compute = compute;
        this.indirect = indirect;
        this.bufferStorage = bufferStorage;
        this.debug = debug;
        this.programBinary = programBinary;
        this.anisotropy = anisotropy;
        this.compression = compression;
        this.bptc = bptc;
        this.textureUnits = textureUnits;
        this.combinedUnits = combinedUnits;
    }

    public static Gpu detect() {
        GLCapabilities caps = GL.getCapabilities();
        String version = text(GL_VERSION);
        int[] numbers = parse(version);
        boolean basic = "33".equals(System.getProperty(FORCE));

        boolean gl43 = caps.OpenGL43 && !basic;
        boolean gl44 = caps.OpenGL44 && !basic;
        boolean gl46 = caps.OpenGL46;

        return new Gpu(text(GL_VENDOR), text(GL_RENDERER), version, numbers[0], numbers[1],
                gl43 || !basic && caps.GL_ARB_compute_shader && caps.GL_ARB_shader_storage_buffer_object
                        && caps.GL_ARB_multi_draw_indirect,
                gl43 || !basic && caps.GL_ARB_multi_draw_indirect,
                gl44 || !basic && caps.GL_ARB_buffer_storage,
                (caps.OpenGL43 || caps.GL_KHR_debug) && !basic,
                (caps.OpenGL41 || caps.GL_ARB_get_program_binary) && !basic && glGetInteger(0x87FE) > 0,
                gl46 || caps.GL_ARB_texture_filter_anisotropic || caps.GL_EXT_texture_filter_anisotropic,
                caps.GL_EXT_texture_compression_s3tc && caps.GL_EXT_texture_sRGB,
                caps.OpenGL42 || caps.GL_ARB_texture_compression_bptc,
                integer(GL_MAX_TEXTURE_IMAGE_UNITS), integer(GL_MAX_COMBINED_TEXTURE_IMAGE_UNITS));
    }

    public static Gpu basic() {
        return new Gpu("", "", "3.3", 3, 3, false, false, false, false, false, false, false, false, 16, 48);
    }

    public String driver() {
        return vendor + "|" + renderer + "|" + version;
    }

    public boolean gpuDriven() {
        return compute && indirect;
    }

    public String tier() {
        if (gpuDriven() && bufferStorage) {
            return "voll (OpenGL 4.4 oder neuer)";
        }
        if (gpuDriven()) {
            return "GPU-Verdeckung (OpenGL 4.3)";
        }
        return "Grundstufe (OpenGL 3.3)";
    }

    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append("Grafik: ").append(renderer.isEmpty() ? "unbekannt" : renderer);
        text.append(" | OpenGL ").append(major).append('.').append(minor);
        text.append(" | Stufe: ").append(tier());
        text.append(" | Rechenshader ").append(yes(compute));
        text.append(", indirektes Zeichnen ").append(yes(indirect));
        text.append(", dauerhafte Puffer ").append(yes(bufferStorage));
        text.append(", Fehlermeldungen ").append(yes(debug));
        text.append(", Shaderspeicher ").append(yes(programBinary));
        text.append(", Texturkompression ").append(yes(compression));
        text.append(", Texturen je Shader ").append(textureUnits);
        return text.toString();
    }

    public static int[] parse(String version) {
        int major = 3;
        int minor = 3;

        if (version != null) {
            String head = version.trim().split("[ ]")[0];
            String[] parts = head.split("\\.");

            try {
                major = Integer.parseInt(parts[0]);
                minor = parts.length > 1 ? Integer.parseInt(parts[1].replaceAll("[^0-9].*", "")) : 0;
            } catch (NumberFormatException ignored) {
                major = 3;
                minor = 3;
            }
        }
        return new int[] { major, minor };
    }

    private static String yes(boolean value) {
        return value ? "ja" : "nein";
    }

    private static String text(int name) {
        String value = glGetString(name);
        return value == null ? "" : value;
    }

    private static int integer(int name) {
        int value = glGetInteger(name);
        return value <= 0 ? 16 : value;
    }
}
