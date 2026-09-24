package com.example.engine.jobs;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.LockSupport;

public final class Jobs {
    public interface Range {
        void run(int from, int to);
    }

    private static final int SPIN = 2000;
    private static final int WORKERS = count();
    private static final BlockingQueue<Batch> WAITING = new ArrayBlockingQueue<>(1024);
    private static final AtomicLong BATCHES = new AtomicLong();
    private static final AtomicLong HELPED = new AtomicLong();
    private static final ExecutorService BACKGROUND = Executors.newFixedThreadPool(Math.max(1, WORKERS),
            task -> thread(task, "Hintergrund", Thread.MIN_PRIORITY));
    private static final ThreadLocal<Boolean> WORKER = ThreadLocal.withInitial(() -> false);

    static {
        for (int i = 0; i < WORKERS; i++) {
            thread(Jobs::work, "Helfer-" + (i + 1), Thread.NORM_PRIORITY).start();
        }
    }

    private static final class Batch {
        final Range work;
        final int count;
        final int grain;
        final int chunks;
        final Thread owner = Thread.currentThread();
        final AtomicInteger next = new AtomicInteger();
        final AtomicInteger left;
        volatile Throwable failure;

        Batch(Range work, int count, int grain) {
            this.work = work;
            this.count = count;
            this.grain = grain;
            this.chunks = (count + grain - 1) / grain;
            this.left = new AtomicInteger(chunks);
        }

        void help() {
            int chunk;

            while ((chunk = next.getAndIncrement()) < chunks) {
                int from = chunk * grain;

                try {
                    if (failure == null) {
                        work.run(from, Math.min(from + grain, count));
                    }
                } catch (Throwable problem) {
                    failure = problem;
                }

                if (left.decrementAndGet() == 0) {
                    LockSupport.unpark(owner);
                }
            }
        }
    }

    private Jobs() {
    }

    public static int workers() {
        return WORKERS;
    }

    public static long batches() {
        return BATCHES.get();
    }

    public static long helped() {
        return HELPED.get();
    }

    public static boolean onWorker() {
        return WORKER.get();
    }

    public static void parallel(int count, int grain, Range work) {
        if (count <= 0) {
            return;
        }

        int size = Math.max(1, grain);

        if (WORKERS == 0 || count <= size) {
            try {
                work.run(0, count);
            } catch (RuntimeException | Error failure) {
                throw new IllegalStateException("Aufgabe fehlgeschlagen: " + failure, failure);
            }
            return;
        }

        Batch batch = new Batch(work, count, size);
        int helpers = Math.min(WORKERS, batch.chunks - 1);
        BATCHES.incrementAndGet();

        for (int i = 0; i < helpers && WAITING.offer(batch); i++) {
            HELPED.incrementAndGet();
        }

        batch.help();

        int spins = 0;

        while (batch.left.get() > 0) {
            if (spins++ < SPIN) {
                Thread.onSpinWait();
            } else {
                LockSupport.parkNanos(batch, 50_000L);
            }
        }

        if (batch.failure != null) {
            throw new IllegalStateException("Aufgabe fehlgeschlagen: " + batch.failure, batch.failure);
        }
    }

    public static void parallel(int count, Range work) {
        int pieces = Math.max(1, (WORKERS + 1) * 4);
        parallel(count, Math.max(1, (count + pieces - 1) / pieces), work);
    }

    public static <T> Future<T> later(Callable<T> task) {
        return BACKGROUND.submit(task);
    }

    public static Future<?> later(Runnable task) {
        return BACKGROUND.submit(task);
    }

    private static void work() {
        WORKER.set(true);

        while (true) {
            try {
                Batch batch = WAITING.take();

                batch.help();
            } catch (InterruptedException stop) {
                return;
            }
        }
    }

    private static Thread thread(Runnable task, String name, int priority) {
        Thread thread = new Thread(task, name);
        thread.setDaemon(true);
        thread.setPriority(priority);
        return thread;
    }

    private static int count() {
        String wanted = System.getProperty("agej.helfer");

        if (wanted != null) {
            try {
                return Math.max(0, Integer.parseInt(wanted.trim()));
            } catch (NumberFormatException ignored) {
                return 0;
            }
        }
        return Math.max(0, Math.min(Runtime.getRuntime().availableProcessors() - 1, 8));
    }
}
