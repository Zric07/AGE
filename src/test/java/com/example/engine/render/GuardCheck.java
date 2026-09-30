package com.example.engine.render;

import java.nio.file.Path;

public final class GuardCheck {
    private GuardCheck() {
    }

    public static void reset(Path folder) {
        GpuGuard.reset();
        GpuGuard.folder(folder);
    }

    public static GpuGuard.Step choose(String os) {
        return GpuGuard.choose(Gpu.basic(), os);
    }

    public static boolean weak(String vendor, String renderer, String os) {
        return GpuGuard.knownWeak(vendor, renderer, os);
    }

    public static void fault(String where, String code) {
        GpuGuard.fault(where, code);
    }

    public static void heard(String message, boolean error) {
        GpuGuard.heard(message, error);
    }

    public static GpuGuard.Step review() {
        return GpuGuard.review();
    }

    public static void apply(GpuGuard.Step step) {
        GpuGuard.apply(step);
    }
}
