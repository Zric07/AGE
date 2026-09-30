package com.example.engine.platform;

import java.util.List;
import java.util.function.Consumer;

public interface Achievements {
    boolean unlock(String id);

    boolean unlocked(String id);

    void clear(String id);

    void progress(String id, int current, int max);

    void stat(String name, int value);

    void stat(String name, float value);

    int statInt(String name);

    float statFloat(String name);

    default void add(String name, int delta) {
        stat(name, statInt(name) + delta);
    }

    void store();

    List<String> all();

    void onUnlock(Consumer<String> listener);
}
