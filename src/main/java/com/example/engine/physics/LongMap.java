package com.example.engine.physics;

import java.util.Arrays;
import java.util.function.Predicate;

final class LongMap<V> {
    private long[] keys = new long[64];
    private Object[] values = new Object[64];
    private int size;

    int size() {
        return size;
    }

    @SuppressWarnings("unchecked")
    V get(long key) {
        int mask = values.length - 1;

        for (int i = slot(key, mask); values[i] != null; i = (i + 1) & mask) {
            if (keys[i] == key) {
                return (V) values[i];
            }
        }
        return null;
    }

    void put(long key, V value) {
        if ((size + 1) * 4 > values.length * 3) {
            grow();
        }

        int mask = values.length - 1;
        int i = slot(key, mask);

        while (values[i] != null && keys[i] != key) {
            i = (i + 1) & mask;
        }
        if (values[i] == null) {
            size++;
        }
        keys[i] = key;
        values[i] = value;
    }

    void clear() {
        Arrays.fill(values, null);
        size = 0;
    }

    @SuppressWarnings("unchecked")
    void removeIf(Predicate<V> test) {
        int i = 0;

        while (i < values.length) {
            if (values[i] != null && test.test((V) values[i])) {
                delete(i);
            } else {
                i++;
            }
        }
    }

    private void delete(int index) {
        int mask = values.length - 1;
        int gap = index;
        int j = index;

        while (true) {
            j = (j + 1) & mask;

            if (values[j] == null) {
                break;
            }

            int home = slot(keys[j], mask);
            boolean move = gap <= j ? home <= gap || home > j : home <= gap && home > j;

            if (move) {
                keys[gap] = keys[j];
                values[gap] = values[j];
                gap = j;
            }
        }

        values[gap] = null;
        size--;
    }

    @SuppressWarnings("unchecked")
    private void grow() {
        long[] oldKeys = keys;
        Object[] oldValues = values;
        keys = new long[oldKeys.length * 2];
        values = new Object[oldValues.length * 2];
        size = 0;

        for (int i = 0; i < oldValues.length; i++) {
            if (oldValues[i] != null) {
                put(oldKeys[i], (V) oldValues[i]);
            }
        }
    }

    private static int slot(long key, int mask) {
        long mixed = key * 0x9E3779B97F4A7C15L;
        return (int) (mixed ^ (mixed >>> 32)) & mask;
    }
}
