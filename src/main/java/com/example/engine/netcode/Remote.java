package com.example.engine.netcode;

final class Remote {
    static final int HELD = 0;
    static final int SMOOTH = 1;
    static final int GUESSED = 2;
    static final int WAITING = 3;

    private static final int SIZE = 32;

    final int id;
    final EntityState shown = new EntityState();
    int lastTick = -1;
    int goneTick = -1;

    private final int[] ticks = new int[SIZE];
    private final EntityState[] states = new EntityState[SIZE];
    private int count;

    Remote(int id) {
        this.id = id;

        for (int i = 0; i < SIZE; i++) {
            states[i] = new EntityState();
        }
    }

    void add(int tick, EntityState state) {
        int at = count;

        while (at > 0 && ticks[at - 1] > tick) {
            at--;
        }
        if (at > 0 && ticks[at - 1] == tick) {
            return;
        }

        if (count == SIZE) {
            if (at == 0) {
                return;
            }

            EntityState spare = states[0];
            System.arraycopy(ticks, 1, ticks, 0, SIZE - 1);
            System.arraycopy(states, 1, states, 0, SIZE - 1);
            states[SIZE - 1] = spare;
            count--;
            at--;
        }

        EntityState slot = states[count];
        System.arraycopy(ticks, at, ticks, at + 1, count - at);
        System.arraycopy(states, at, states, at + 1, count - at);
        ticks[at] = tick;
        states[at] = slot.set(state);
        count++;
        lastTick = Math.max(lastTick, tick);
    }

    int sample(float renderTick, float tickRate, float maxGuess) {
        if (count == 0) {
            return WAITING;
        }

        if (renderTick <= ticks[0]) {
            shown.set(states[0]);
            return count > 1 ? SMOOTH : HELD;
        }

        for (int i = count - 1; i > 0; i--) {
            if (ticks[i - 1] <= renderTick) {
                if (renderTick >= ticks[i]) {
                    break;
                }
                blend(states[i - 1], states[i], (renderTick - ticks[i - 1]) / (ticks[i] - ticks[i - 1]),
                        (ticks[i] - ticks[i - 1]) / tickRate);
                return SMOOTH;
            }
        }

        EntityState newest = states[count - 1];
        float ahead = Math.min((renderTick - ticks[count - 1]) / tickRate, maxGuess);

        shown.set(newest);

        if (ahead <= 0.0f) {
            return HELD;
        }

        shown.x += newest.vx * ahead;
        shown.z += newest.vz * ahead;

        if (!newest.has(EntityState.GROUND)) {
            shown.y += newest.vy * ahead;
        }
        return ahead < maxGuess ? GUESSED : HELD;
    }

    private void blend(EntityState a, EntityState b, float t, float span) {
        shown.set(a);

        if (span <= 0.3f) {
            float t2 = t * t;
            float t3 = t2 * t;
            float h00 = 2 * t3 - 3 * t2 + 1;
            float h10 = t3 - 2 * t2 + t;
            float h01 = -2 * t3 + 3 * t2;
            float h11 = t3 - t2;

            shown.x = h00 * a.x + h10 * a.vx * span + h01 * b.x + h11 * b.vx * span;
            shown.y = h00 * a.y + h10 * a.vy * span + h01 * b.y + h11 * b.vy * span;
            shown.z = h00 * a.z + h10 * a.vz * span + h01 * b.z + h11 * b.vz * span;
        } else {
            shown.x = a.x + (b.x - a.x) * t;
            shown.y = a.y + (b.y - a.y) * t;
            shown.z = a.z + (b.z - a.z) * t;
        }

        shown.vx = a.vx + (b.vx - a.vx) * t;
        shown.vy = a.vy + (b.vy - a.vy) * t;
        shown.vz = a.vz + (b.vz - a.vz) * t;
        shown.yaw = turn(a.yaw, b.yaw, t);
        shown.pitch = a.pitch + (b.pitch - a.pitch) * t;
    }

    static float turn(float from, float to, float t) {
        float step = (to - from) % 360.0f;

        if (step > 180.0f) {
            step -= 360.0f;
        } else if (step < -180.0f) {
            step += 360.0f;
        }
        return from + step * t;
    }
}
