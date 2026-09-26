package com.example.engine.tools;

import java.util.ArrayList;
import java.util.List;

import com.example.engine.assets.Baked;
import com.example.engine.jobs.Jobs;
import com.example.engine.render.Profiler;
import com.example.engine.render.Renderer;
import com.example.engine.ui.Text;
import com.example.engine.ui.Theme;
import com.example.engine.ui.Widget;

public final class StatsView extends Widget {
    private static final float GRAPH = 70.0f;
    private static final float SCALE = 0.5f;
    private static final float[] SHADE = { 0.0f, 0.0f, 0.0f, 0.72f };
    private static final float[] GOOD = { 0.30f, 0.80f, 0.40f, 1.0f };
    private static final float[] SLOW = { 0.95f, 0.80f, 0.25f, 1.0f };
    private static final float[] BAD = { 0.95f, 0.30f, 0.25f, 1.0f };
    private static final float[] LINE = { 1.0f, 1.0f, 1.0f, 0.25f };

    private final FrameStats stats;
    private final Renderer renderer;
    private final List<String> lines = new ArrayList<>();
    private long nextText;

    public StatsView(FrameStats stats, Renderer renderer) {
        this.stats = stats;
        this.renderer = renderer;
        this.width = 500.0f;
        this.height = GRAPH + 20.0f;
    }

    @Override
    protected float naturalWidth(Text text, Theme theme) {
        return width;
    }

    @Override
    protected float naturalHeight(Text text, Theme theme) {
        return GRAPH + 16.0f + Math.max(lines.size(), 14) * text.height(SCALE);
    }

    @Override
    public void draw(Text text, Theme theme) {
        refresh();

        float line = text.height(SCALE);
        text.rect(x, y, width, GRAPH + 16.0f + lines.size() * line, SHADE);

        float left = x + 8.0f;
        float bottom = y + 8.0f + GRAPH;
        float bar = 1.5f;

        for (int i = 0; i < stats.filled(); i++) {
            float ms = stats.frame(i);
            float tall = Math.min(ms / 50.0f, 1.0f) * GRAPH;
            float[] color = ms > 33.4f ? BAD : ms > 17.5f ? SLOW : GOOD;
            text.rect(left + (FrameStats.FRAMES - 1 - i) * bar, bottom - tall, bar, tall, color);
        }

        text.rect(left, bottom - GRAPH * 16.7f / 50.0f, FrameStats.FRAMES * bar, 1.0f, LINE);
        text.rect(left, bottom - GRAPH * 33.3f / 50.0f, FrameStats.FRAMES * bar, 1.0f, LINE);

        float top = bottom + 6.0f;

        for (int i = 0; i < lines.size(); i++) {
            text.draw(lines.get(i), left, top + i * line, SCALE, theme.text);
        }
    }

    private void refresh() {
        long now = System.nanoTime();

        if (now < nextText) {
            return;
        }

        nextText = now + 250_000_000L;
        lines.clear();

        float average = stats.average();
        lines.add(String.format("%.0f Bilder/s   %.2f ms   99%%: %.2f ms   max %.2f ms",
                average > 0 ? 1000.0f / average : 0, average, stats.percentile(0.99f), stats.worst()));

        for (int i = 0; i < stats.sections(); i++) {
            lines.add(String.format("  %-12s %6.2f ms", stats.name(i), stats.milliseconds(i)));
        }

        Profiler gpu = renderer.gpuTimes();
        float total = 0.0f;

        for (int i = 0; i < gpu.count(); i++) {
            total += gpu.milliseconds(i);
        }

        lines.add(String.format("Grafikkarte  %6.2f ms, %d Aufrufe, %d Tsd. Dreiecke", total, renderer.drawCalls(),
                renderer.triangles() / 1000));
        lines.add(String.format("Aufloesung     %.0f%%%s, Bildzeit Grafikkarte %.2f ms", renderer.currentScale() * 100.0f,
                renderer.frameBudget() > 0.0f ? " (dynamisch)" : "", renderer.gpuMilliseconds()));
        lines.add(stats.measuresAllocation()
                ? String.format("Neu belegt     %6.1f KB pro Bild", stats.averageAllocation() / 1024.0f)
                : "Neu belegt     nicht messbar");
        lines.add(String.format("Bereinigung    %d mal, %d ms, in %d Bildern", stats.gcCount(), stats.gcMillis(),
                stats.gcFrames()));
        lines.add(String.format("Speicher       %d / %d MB, direkt %d MB", stats.heapUsed() >> 20, stats.heapMax() >> 20,
                stats.directUsed() >> 20));
        lines.add(String.format("Helfer         %d Faeden, %d Aufteilungen", Jobs.workers(), Jobs.batches()));
        lines.add("Daten          " + Baked.report());
        lines.add(String.format("Ruckler        %d", stats.hitchCount()));

        List<FrameStats.Hitch> hitches = stats.hitches();

        for (int i = hitches.size() - 1; i >= Math.max(0, hitches.size() - 3); i--) {
            lines.add("  " + hitches.get(i));
        }
    }
}
