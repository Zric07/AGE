package com.example.engine.tools;

import java.lang.management.BufferPoolMXBean;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.sun.management.ThreadMXBean;

public final class FrameStats {
    public static final int FRAMES = 240;
    public static final int MOST_SECTIONS = 16;
    public static final int MOST_HITCHES = 24;

    public static final class Hitch {
        public final long when;
        public final float milliseconds;
        public final String worst;
        public final float worstMilliseconds;
        public final boolean collected;

        Hitch(long when, float milliseconds, String worst, float worstMilliseconds, boolean collected) {
            this.when = when;
            this.milliseconds = milliseconds;
            this.worst = worst;
            this.worstMilliseconds = worstMilliseconds;
            this.collected = collected;
        }

        @Override
        public String toString() {
            return String.format("%.1f ms, am laengsten %s mit %.1f ms%s", milliseconds, worst, worstMilliseconds,
                    collected ? ", Speicherbereinigung" : "");
        }
    }

    private final String[] names = new String[MOST_SECTIONS];
    private final long[] spent = new long[MOST_SECTIONS];
    private final float[] smooth = new float[MOST_SECTIONS];
    private final float[] last = new float[MOST_SECTIONS];
    private final float[] frames = new float[FRAMES];
    private final long[] allocations = new long[FRAMES];
    private final List<Hitch> hitches = new ArrayList<>();
    private final List<GarbageCollectorMXBean> collectors = ManagementFactory.getGarbageCollectorMXBeans();
    private final BufferPoolMXBean direct = directPool();
    private final ThreadMXBean threads = threads();

    private int count;
    private int open = -1;
    private long openedAt;
    private long frameStart;
    private long allocatedAtStart;
    private int cursor;
    private int filled;
    private long gcCount;
    private long gcMillis;
    private long gcCountAtStart;
    private int gcFrames;
    private long hitchCount;
    private float hitchFrom = 33.0f;
    private long started = System.nanoTime();

    public void hitchFrom(float milliseconds) {
        hitchFrom = milliseconds;
    }

    public void frameStart() {
        frameStart = System.nanoTime();
        allocatedAtStart = allocated();
        gcCountAtStart = gcCount;

        for (int i = 0; i < count; i++) {
            spent[i] = 0L;
        }
    }

    public void begin(String name) {
        long now = System.nanoTime();
        close(now);
        open = index(name);
        openedAt = now;
    }

    public void end() {
        close(System.nanoTime());
    }

    public void frameEnd() {
        long now = System.nanoTime();
        close(now);

        float milliseconds = (now - frameStart) / 1_000_000.0f;
        long bytes = allocated() - allocatedAtStart;
        readCollectors();

        frames[cursor] = milliseconds;
        allocations[cursor] = Math.max(0L, bytes);
        cursor = (cursor + 1) % FRAMES;
        filled = Math.min(filled + 1, FRAMES);

        int worst = -1;

        for (int i = 0; i < count; i++) {
            last[i] = spent[i] / 1_000_000.0f;
            smooth[i] += (last[i] - smooth[i]) * 0.05f;

            if (worst < 0 || last[i] > last[worst]) {
                worst = i;
            }
        }

        boolean collected = gcCount != gcCountAtStart;

        if (collected) {
            gcFrames++;
        }

        if (milliseconds >= hitchFrom && now - started > 2_000_000_000L) {
            hitchCount++;
            hitches.add(new Hitch(System.currentTimeMillis(), milliseconds, worst < 0 ? "-" : names[worst],
                    worst < 0 ? 0.0f : last[worst], collected));

            if (hitches.size() > MOST_HITCHES) {
                hitches.remove(0);
            }
        }
    }

    public void quiet() {
        started = System.nanoTime();
    }

    public int sections() {
        return count;
    }

    public String name(int section) {
        return names[section];
    }

    public float milliseconds(int section) {
        return smooth[section];
    }

    public float lastMilliseconds(int section) {
        return last[section];
    }

    public int filled() {
        return filled;
    }

    public float frame(int ago) {
        return frames[Math.floorMod(cursor - 1 - ago, FRAMES)];
    }

    public long allocation(int ago) {
        return allocations[Math.floorMod(cursor - 1 - ago, FRAMES)];
    }

    public float average() {
        float sum = 0.0f;

        for (int i = 0; i < filled; i++) {
            sum += frame(i);
        }
        return filled == 0 ? 0.0f : sum / filled;
    }

    public float worst() {
        float most = 0.0f;

        for (int i = 0; i < filled; i++) {
            most = Math.max(most, frame(i));
        }
        return most;
    }

    public float percentile(float share) {
        if (filled == 0) {
            return 0.0f;
        }

        float[] sorted = new float[filled];

        for (int i = 0; i < filled; i++) {
            sorted[i] = frame(i);
        }
        Arrays.sort(sorted);
        return sorted[Math.min(filled - 1, (int) (share * filled))];
    }

    public long averageAllocation() {
        long sum = 0L;

        for (int i = 0; i < filled; i++) {
            sum += allocation(i);
        }
        return filled == 0 ? 0L : sum / filled;
    }

    public boolean measuresAllocation() {
        return threads != null;
    }

    public long gcCount() {
        return gcCount;
    }

    public long gcMillis() {
        return gcMillis;
    }

    public int gcFrames() {
        return gcFrames;
    }

    public long heapUsed() {
        Runtime runtime = Runtime.getRuntime();
        return runtime.totalMemory() - runtime.freeMemory();
    }

    public long heapMax() {
        return Runtime.getRuntime().maxMemory();
    }

    public long directUsed() {
        return direct == null ? 0L : direct.getMemoryUsed();
    }

    public long hitchCount() {
        return hitchCount;
    }

    public List<Hitch> hitches() {
        return hitches;
    }

    public String report() {
        StringBuilder text = new StringBuilder();
        text.append(String.format("Bild          %6.2f ms im Mittel, 99%% unter %.2f ms, laengstes %.2f ms%n", average(),
                percentile(0.99f), worst()));

        for (int i = 0; i < count; i++) {
            text.append(String.format("%-13s %6.2f ms%n", names[i], smooth[i]));
        }

        text.append(String.format("Neu belegt    %6.1f KB pro Bild%n", averageAllocation() / 1024.0f));
        text.append(String.format("Bereinigung   %d mal, %d ms gesamt%n", gcCount, gcMillis));
        text.append(String.format("Speicher      %d von %d MB, direkt %d MB%n", heapUsed() >> 20, heapMax() >> 20,
                directUsed() >> 20));
        text.append(String.format("Ruckler       %d%n", hitchCount));

        for (Hitch hitch : hitches) {
            text.append("  ").append(hitch).append('\n');
        }
        return text.toString();
    }

    private void close(long now) {
        if (open >= 0) {
            spent[open] += now - openedAt;
            open = -1;
        }
    }

    private int index(String name) {
        for (int i = 0; i < count; i++) {
            if (names[i] == name || names[i].equals(name)) {
                return i;
            }
        }

        if (count == MOST_SECTIONS) {
            return -1;
        }

        names[count] = name;
        return count++;
    }

    private long allocated() {
        return threads == null ? 0L : threads.getCurrentThreadAllocatedBytes();
    }

    private void readCollectors() {
        long total = 0L;
        long millis = 0L;

        for (int i = 0; i < collectors.size(); i++) {
            GarbageCollectorMXBean collector = collectors.get(i);
            total += Math.max(0L, collector.getCollectionCount());
            millis += Math.max(0L, collector.getCollectionTime());
        }
        gcCount = total;
        gcMillis = millis;
    }

    private static ThreadMXBean threads() {
        try {
            Object bean = ManagementFactory.getThreadMXBean();

            if (bean instanceof ThreadMXBean) {
                ThreadMXBean sun = (ThreadMXBean) bean;

                if (sun.isThreadAllocatedMemorySupported()) {
                    sun.setThreadAllocatedMemoryEnabled(true);
                    return sun;
                }
            }
        } catch (RuntimeException | LinkageError unsupported) {
            return null;
        }
        return null;
    }

    private static BufferPoolMXBean directPool() {
        for (BufferPoolMXBean pool : ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class)) {
            if ("direct".equals(pool.getName())) {
                return pool;
            }
        }
        return null;
    }
}
