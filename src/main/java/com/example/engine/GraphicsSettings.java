package com.example.engine;

import com.example.engine.render.Renderer;
import com.example.engine.ui.Window;
import com.example.engine.world.Settings;

public final class GraphicsSettings {
    public enum Quality { LOW, MEDIUM, HIGH, ULTRA, CUSTOM }

    public enum Smoothing { NONE, MSAA, TAA }

    public static final int[] FPS_LIMITS = { 0, 30, 60, 120, 144, 240 };
    public static final int[] SHADOW_SIZES = { 1024, 2048, 4096 };
    public static final int[] FRAME_TARGETS = { 0, 30, 60, 90, 120, 144 };

    public Window.Mode mode = Window.Mode.WINDOW;
    public int width = 1280;
    public int height = 720;
    public int refresh = 60;
    public boolean vsync = true;
    public int fpsLimit;
    public float uiScale = 1.0f;

    public float renderScale = 1.0f;
    public int shadowSize = 2048;
    public int cascades = 3;
    public int pointShadows = 4;
    public boolean ambientOcclusion = true;
    public boolean reflections = true;
    public boolean volumetrics = true;
    public boolean motionBlur = true;
    public Smoothing smoothing = Smoothing.TAA;
    public float viewDistance = 1.0f;
    public float detail = 1.0f;
    public float grass = 1.0f;
    public int textureBudget = 1024;
    public float lightBudget = 1.0f;
    public float contactShadows = 0.3f;
    public boolean globalIllumination = true;
    public int frameTarget;
    public int toneMapping;
    public float sharpen = 0.2f;

    public GraphicsSettings() {
        preset(Quality.HIGH);
    }

    public GraphicsSettings preset(Quality quality) {
        switch (quality) {
            case LOW:
                set(0.75f, 1024, 1, 0, false, false, false, false, Smoothing.NONE, 0.6f, 2.0f, 0.25f, 256, 0.25f, 0.0f);
                globalIllumination = false;
                break;
            case MEDIUM:
                set(1.0f, 1024, 2, 2, true, false, true, false, Smoothing.TAA, 0.8f, 1.5f, 0.5f, 512, 0.5f, 0.3f);
                globalIllumination = false;
                break;
            case ULTRA:
                set(1.0f, 4096, 4, 4, true, true, true, true, Smoothing.TAA, 1.3f, 0.5f, 1.5f, 2048, 2.0f, 0.5f);
                globalIllumination = true;
                break;
            case HIGH:
                set(1.0f, 2048, 3, 4, true, true, true, true, Smoothing.TAA, 1.0f, 1.0f, 1.0f, 1024, 1.0f, 0.3f);
                globalIllumination = true;
                break;
            default:
                break;
        }
        return this;
    }

    public Quality quality() {
        for (Quality candidate : new Quality[] { Quality.LOW, Quality.MEDIUM, Quality.HIGH, Quality.ULTRA }) {
            if (same(new GraphicsSettings().preset(candidate))) {
                return candidate;
            }
        }
        return Quality.CUSTOM;
    }

    public void apply(Renderer renderer) {
        renderer.renderScale(renderScale);
        renderer.shadowResolution(shadowSize);
        renderer.shadowCascades(cascades);
        renderer.pointShadows(pointShadows);
        renderer.ambientOcclusion(ambientOcclusion);
        renderer.screenReflections(reflections);
        renderer.volumetrics(volumetrics);
        renderer.motionBlur(motionBlur);
        renderer.temporalAntialiasing(smoothing == Smoothing.TAA);
        renderer.multisample(smoothing == Smoothing.MSAA ? 4 : 0);
        renderer.viewDistance(viewDistance);
        renderer.detail(detail);
        renderer.grassDensity(grass);
        renderer.rainAmount(0.35f + 0.65f * Math.min(grass, 1.0f));
        renderer.textureBudget(textureBudget);
        renderer.lightBudget(lightBudget);
        renderer.contactShadows(contactShadows);
        renderer.globalIllumination(globalIllumination && ambientOcclusion);
        renderer.frameBudget(frameTarget > 0 ? 1000.0f / frameTarget : 0.0f);
        renderer.toneMapping(toneMapping);
        renderer.sharpen(sharpen);
    }

    public void apply(Window window) {
        if (window.mode() != mode || mode == Window.Mode.FULLSCREEN || mode == Window.Mode.WINDOW) {
            window.display(mode, width, height, refresh);
        }
        window.vsync(vsync);
    }

    public void register(Settings settings) {
        settings.register("grafik.modus", () -> (float) mode.ordinal(),
                v -> mode = Window.Mode.values()[clamp(v, Window.Mode.values().length)]);
        settings.register("grafik.breite", () -> (float) width, v -> width = Math.max(640, Math.round(v)));
        settings.register("grafik.hoehe", () -> (float) height, v -> height = Math.max(480, Math.round(v)));
        settings.register("grafik.bildrate", () -> (float) refresh, v -> refresh = Math.round(v));
        settings.register("grafik.vsync", () -> vsync ? 1.0f : 0.0f, v -> vsync = v > 0.5f);
        settings.register("grafik.grenze", () -> (float) fpsLimit, v -> fpsLimit = Math.max(0, Math.round(v)));
        settings.register("grafik.oberflaeche", () -> uiScale, v -> uiScale = Math.min(Math.max(v, 0.75f), 2.0f));
        settings.register("grafik.aufloesung", () -> renderScale, v -> renderScale = v);
        settings.register("grafik.schatten", () -> (float) shadowSize, v -> shadowSize = Math.round(v));
        settings.register("grafik.stufen", () -> (float) cascades, v -> cascades = Math.round(v));
        settings.register("grafik.lampenschatten", () -> (float) pointShadows, v -> pointShadows = Math.round(v));
        settings.register("grafik.verdeckung", () -> ambientOcclusion ? 1.0f : 0.0f, v -> ambientOcclusion = v > 0.5f);
        settings.register("grafik.spiegelung", () -> reflections ? 1.0f : 0.0f, v -> reflections = v > 0.5f);
        settings.register("grafik.lichtstrahlen", () -> volumetrics ? 1.0f : 0.0f, v -> volumetrics = v > 0.5f);
        settings.register("grafik.bewegung", () -> motionBlur ? 1.0f : 0.0f, v -> motionBlur = v > 0.5f);
        settings.register("grafik.kanten", () -> (float) smoothing.ordinal(),
                v -> smoothing = Smoothing.values()[clamp(v, Smoothing.values().length)]);
        settings.register("grafik.sichtweite", () -> viewDistance, v -> viewDistance = v);
        settings.register("grafik.detail", () -> detail, v -> detail = v);
        settings.register("grafik.gras", () -> grass, v -> grass = v);
        settings.register("grafik.texturen", () -> (float) textureBudget, v -> textureBudget = Math.round(v));
        settings.register("grafik.licht", () -> lightBudget, v -> lightBudget = v);
        settings.register("grafik.kontakt", () -> contactShadows, v -> contactShadows = v);
        settings.register("grafik.streulicht", () -> globalIllumination ? 1.0f : 0.0f, v -> globalIllumination = v > 0.5f);
        settings.register("grafik.ziel", () -> (float) frameTarget, v -> frameTarget = Math.max(0, Math.round(v)));
        settings.register("grafik.tonwerte", () -> (float) toneMapping, v -> toneMapping = v > 0.5f ? 1 : 0);
        settings.register("grafik.schaerfe", () -> sharpen, v -> sharpen = Math.min(Math.max(v, 0.0f), 1.0f));
    }

    public GraphicsSettings copy() {
        GraphicsSettings made = new GraphicsSettings();
        made.copyFrom(this);
        return made;
    }

    public void copyFrom(GraphicsSettings o) {
        mode = o.mode;
        width = o.width;
        height = o.height;
        refresh = o.refresh;
        vsync = o.vsync;
        fpsLimit = o.fpsLimit;
        uiScale = o.uiScale;
        globalIllumination = o.globalIllumination;
        frameTarget = o.frameTarget;
        toneMapping = o.toneMapping;
        sharpen = o.sharpen;
        set(o.renderScale, o.shadowSize, o.cascades, o.pointShadows, o.ambientOcclusion, o.reflections,
                o.volumetrics, o.motionBlur, o.smoothing, o.viewDistance, o.detail, o.grass, o.textureBudget,
                o.lightBudget, o.contactShadows);
    }

    private void set(float scale, int shadows, int levels, int lamps, boolean occlusion, boolean mirrors,
                     boolean shafts, boolean blur, Smoothing edges, float view, float lod, float blades,
                     int textures, float light, float contact) {
        renderScale = scale;
        shadowSize = shadows;
        cascades = levels;
        pointShadows = lamps;
        ambientOcclusion = occlusion;
        reflections = mirrors;
        volumetrics = shafts;
        motionBlur = blur;
        smoothing = edges;
        viewDistance = view;
        detail = lod;
        grass = blades;
        textureBudget = textures;
        lightBudget = light;
        contactShadows = contact;
    }

    private boolean same(GraphicsSettings o) {
        return renderScale == o.renderScale && shadowSize == o.shadowSize && cascades == o.cascades
                && pointShadows == o.pointShadows && ambientOcclusion == o.ambientOcclusion
                && reflections == o.reflections && volumetrics == o.volumetrics && motionBlur == o.motionBlur
                && smoothing == o.smoothing && viewDistance == o.viewDistance && detail == o.detail
                && grass == o.grass && textureBudget == o.textureBudget && lightBudget == o.lightBudget
                && contactShadows == o.contactShadows && globalIllumination == o.globalIllumination;
    }

    private static int clamp(float value, int count) {
        return Math.min(Math.max(Math.round(value), 0), count - 1);
    }
}
